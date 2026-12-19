package com.debtflow.feature.nlp

import com.debtflow.core.domain.model.*
import com.debtflow.core.domain.model.TextLineRole.*
import java.util.UUID

internal val moneyToken = Regex(
    """(?<![\p{L}\d.,+-])(\d+(?:[.,]\d+)*)\s*(triệu|tr|k|đ|vnd)?(?![\p{L}\d])""",
    RegexOption.IGNORE_CASE
)

internal fun amount(token: MatchResult): Long? {
    val digits = token.groupValues[1]
    val zeros = when (token.groupValues[2].lowercase()) {
        "k" -> 3
        "tr", "triệu" -> 6
        else -> 0
    }
    val parts = digits.split('.', ',')
    val vnd = when {
        parts.size == 1 -> digits + "0".repeat(zeros)
        zeros > 0 && parts.size == 2 && parts[1].length <= zeros ->
            parts[0] + parts[1].padEnd(zeros, '0')
        zeros == 0 && parts.drop(1).all { it.length == 3 } -> parts.joinToString("")
        else -> return null
    }
    return vnd.toLongOrNull()?.takeIf { it > 0 }
}

class VietnameseTextParser {
    private val separator = Regex("""[;\n!?]|(?<!\d)[.,]|[.,](?!\d)""")
    private val relation = Regex("""(?<![\p{L}\d])(giống|như|bằng)(?![\p{L}\d])""", RegexOption.IGNORE_CASE)
    private val claim = Regex("""(?<![\p{L}\d])(đã\s+)?(gửi|chuyển|trả)(?![\p{L}\d])""", RegexOption.IGNORE_CASE)
    private val check = Regex("""(?<![\p{L}\d])còn(?![\p{L}\d])""", RegexOption.IGNORE_CASE)
    private val quantity = Regex("""(?<![\p{L}\d])(\d+)\s*(ly|cái|suất)(?![\p{L}\d])""", RegexOption.IGNORE_CASE)
    private val multiplier = Regex("""[x×]\s*(\d+)(?![\p{L}\d])""", RegexOption.IGNORE_CASE)
    private val unit = Regex("""/\s*(ly|cái|suất)(?![\p{L}\d])""", RegexOption.IGNORE_CASE)
    private val capitalized = Regex("""^\p{Lu}\p{L}*(?:\s+\p{Lu}\p{L}*)*""")

    /** discrepancyVnd is computed obligations minus claims minus the stated remainder, per person. */
    fun parse(text: String, savedPeople: List<Person> = emptyList()): TextParseResult {
        val names = savedPeople.flatMap { p -> (p.aliases + p.displayName).map { it.trim() to p.id } }
            .filter { it.first.isNotEmpty() }.sortedByDescending { it.first.length }
        var currentName: String? = null
        var owed = 0L
        var claimed = 0L
        val net = mutableMapOf<String?, Long>()
        val lines = text.split(separator).map(String::trim).filter(String::isNotEmpty).map { raw ->
            val known = names.firstOrNull { (name, _) ->
                raw.startsWith(name, true) && raw.getOrNull(name.length)?.isLetter() != true
            }?.first
            val name = known ?: capitalized.find(raw)?.value?.takeUnless {
                claim.containsMatchIn(it) || check.containsMatchIn(it) || it.lowercase() in
                    listOf("trà", "cơm", "ăn", "thêm", "đã", "vé")
            }
            if (name != null) currentName = name
            val ids = names.filter { it.first.equals(currentName, true) }.map { it.second }.distinct()
            val who = ids.singleOrNull() ?: currentName?.lowercase()
            val body = raw.drop(name?.length ?: 0).trim()
            val count = quantity.find(body)
            val times = multiplier.find(body)
            val tokens = moneyToken.findAll(body).filter {
                it.range.first != count?.range?.first && times?.range?.contains(it.range.first) != true
            }.toList()
            val token = tokens.singleOrNull()
            var value = token?.let(::amount)
            var role = when {
                relation.containsMatchIn(body) -> UNRESOLVED_RELATION
                check.containsMatchIn(body) -> REMAINING_CHECK
                claim.containsMatchIn(body) -> PAYMENT_CLAIM
                else -> OBLIGATION
            }
            var reason: String? = null
            var discrepancy: Long? = null
            var ambiguity: QuantityAmbiguity? = null
            try {
                if (role == UNRESOLVED_RELATION) {
                    value = null
                    reason = "Cần xác nhận khoản tham chiếu"
                } else if (value == null) {
                    reason = "Kiểm tra lại số tiền"
                } else if (role == OBLIGATION && (count != null || times != null)) {
                    val q = (times ?: count)!!.groupValues[1].toIntOrNull()?.takeIf { it > 0 }
                        ?: throw ArithmeticException()
                    val total = MoneyVnd.safeMulVnd(value, q.toLong())
                    if (times != null || unit.containsMatchIn(body)) value = total
                    else {
                        role = AMBIGUOUS_QUANTITY
                        ambiguity = QuantityAmbiguity(q, value, total, value)
                        reason = "Giá mỗi phần hay tổng?"
                        value = null
                    }
                }
                if (value != null) {
                    val before = net[who] ?: 0L
                    when (role) {
                        OBLIGATION -> {
                            val after = MoneyVnd.safeAddVnd(before, value)
                            owed = MoneyVnd.safeAddVnd(owed, value)
                            net[who] = after
                        }
                        PAYMENT_CLAIM -> {
                            val after = MoneyVnd.safeSubVnd(before, value)
                            claimed = MoneyVnd.safeAddVnd(claimed, value)
                            net[who] = after
                            reason = "Chưa xác minh đã nhận tiền"
                        }
                        REMAINING_CHECK -> {
                            discrepancy = MoneyVnd.safeSubVnd(before, value)
                            if (discrepancy != 0L) reason = "Số còn lại chưa khớp"
                        }
                        else -> Unit
                    }
                }
            } catch (_: ArithmeticException) {
                reason = "Số tiền hoặc số lượng vượt giới hạn"
                value = null
            }
            if (ids.size > 1) reason = "Trùng tên, cần chọn người"
            if (currentName == null && reason == null) reason = "Cần chọn người"
            val description = token?.let { body.removeRange(it.range).trim() }.orEmpty().removePrefix("thêm ").trim()
            ParsedDraftLine(UUID.randomUUID().toString(), rawClause = raw, personName = currentName,
                matchedPersonId = ids.singleOrNull(), ambiguousPersonIds = ids.filter { ids.size > 1 },
                description = description.ifBlank { if (token == null) body else "Khoản phải thu" }, amountVnd = value, role = role,
                needsReview = reason != null, reviewReason = reason, discrepancyVnd = discrepancy, quantityAmbiguity = ambiguity)
        }
        return TextParseResult(lines, owed, claimed, lines.any { it.needsReview })
    }
}
