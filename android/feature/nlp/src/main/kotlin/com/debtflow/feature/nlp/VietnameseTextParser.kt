package com.debtflow.feature.nlp

import com.debtflow.core.domain.model.*
import com.debtflow.core.domain.model.TextLineRole.*
import java.util.UUID

internal val moneyToken = Regex(
    """(?<![\p{L}\d.,+-])(\d+(?:[.,]\d+)*)\s*(triệu|tr|nghìn|ngàn|nghin|ngan|k|đ|vnd)?(?![\p{L}\d])""",
    RegexOption.IGNORE_CASE
)

internal fun amount(token: MatchResult): Long? {
    val digits = token.groupValues[1]
    val zeros = when (token.groupValues[2].lowercase()) {
        "k", "nghìn", "ngàn", "nghin", "ngan" -> 3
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
    // A unitless number under 1000 ("Huy 50") almost surely means thousands: don't guess.
    return vnd.toLongOrNull()?.takeIf { it >= 1000 || (it > 0 && token.groupValues[2].isNotEmpty()) }
}

class VietnameseTextParser {
    private val separator = Regex("""[;\n!?]|(?<!\d)[.,]|[.,](?!\d)""")
    private val relation = Regex("""(?<![\p{L}\d])(giống|giong|như|bằng)(?![\p{L}\d])""", RegexOption.IGNORE_CASE)
    private val relationSource = Regex("""(?:giống|giong|như|bằng)\s+(?:như\s+)?(.+?)(?:\s+(?:vậy|luôn|nha|nhé))?$""", RegexOption.IGNORE_CASE)
    // Unaccented "tra"/"gui"/"chuyen" also mean tea, parking, trip: they need "da" or an amount after.
    private val claim = Regex("""(?<![\p{L}\d])(gửi|chuyển|trả|ck|(đã|da)\s+(gui|chuyen|tra|ck)|(gui|chuyen)(?=\s+(khoan(?![\p{L}\d])|\d)))(?![\p{L}\d])""", RegexOption.IGNORE_CASE)
    private val check = Regex("""(?<![\p{L}\d])còn(?![\p{L}\d])""", RegexOption.IGNORE_CASE)
    private val quantity = Regex("""(?<![\p{L}\d])(\d+)\s*(ly|cái|suất)(?![\p{L}\d])""", RegexOption.IGNORE_CASE)
    private val multiplier = Regex("""[x×]\s*(\d+)(?![\p{L}\d])""", RegexOption.IGNORE_CASE)
    private val unit = Regex("""/\s*(ly|cái|suất)(?![\p{L}\d])""", RegexOption.IGNORE_CASE)
    private val capitalized = Regex("""^\p{Lu}\p{L}*(?:\s+\p{Lu}\p{L}*)*""")

    // Lowercase first words that continue the previous person's clause; any other may be an unsaved name.
    private val continuation = ("trà cơm ăn uống nước cà cafe bánh phở bún mì vé thêm tiền phí ship " +
        "tra com an uong nuoc ca banh pho bun mi ve them tien phi " +
        "đã da gửi gui chuyển chuyen trả ck còn con giống giong như bằng x").split(" ").toSet()
    private val firstWord = Regex("""^\p{L}+""")

    /**
     * [otherNames] are people chosen for this order (from the photo) who are not saved yet, so they have no id.
     * discrepancyVnd is computed obligations minus claims minus the stated remainder, per person.
     */
    fun parse(text: String, savedPeople: List<Person> = emptyList(), otherNames: List<String> = emptyList()): TextParseResult {
        val names = (savedPeople.flatMap { p -> (p.aliases + p.displayName).map { it.trim() to p.id } } + otherNames.map { it.trim() to null })
            .filter { it.first.isNotEmpty() }.sortedByDescending { it.first.length }
        var currentName: String? = null
        var owed = 0L
        var claimed = 0L
        val net = mutableMapOf<String?, Long>()
        val parsed = text.split(separator).map(String::trim).filter(String::isNotEmpty).map { raw ->
            val known = names.firstOrNull { (name, _) ->
                raw.startsWith(name, true) && raw.getOrNull(name.length)?.isLetter() != true
            }?.first
            val name = known ?: capitalized.find(raw)?.value?.takeUnless {
                claim.containsMatchIn(it) || check.containsMatchIn(it) || it.lowercase() in
                    listOf("trà", "cơm", "ăn", "thêm", "đã", "da", "vé")
            }
            val unknownStart = name == null && currentName != null &&
                firstWord.find(raw)?.value?.let { it.lowercase() !in continuation } == true
            if (name != null) currentName = name else if (unknownStart) currentName = null
            val ids = names.filter { it.first.equals(currentName, true) }.mapNotNull { it.second }.distinct()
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
                    reason = "Chưa rõ bằng khoản nào, hãy nhập số tiền"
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
            if (currentName == null && (reason == null || unknownStart)) reason = "Cần chọn người"
            val description = token?.let { body.removeRange(it.range).trim() }.orEmpty().removePrefix("thêm ").trim()
            ParsedDraftLine(UUID.randomUUID().toString(), rawClause = raw, personName = currentName,
                matchedPersonId = ids.singleOrNull(), ambiguousPersonIds = ids.filter { ids.size > 1 },
                description = description.ifBlank { if (token == null) body else "Khoản phải thu" }, amountVnd = value, role = role,
                needsReview = reason != null, reviewReason = reason, discrepancyVnd = discrepancy, quantityAmbiguity = ambiguity)
        }
        val lines = parsed.map { suggestSameAmount(it, parsed) }
        return TextParseResult(lines, owed, claimed, lines.any { it.needsReview })
    }

    /** "Huy giống Lan": copies Lan's amount when she has exactly one clear item. Still needs the user's confirmation. */
    private fun suggestSameAmount(row: ParsedDraftLine, rows: List<ParsedDraftLine>): ParsedDraftLine {
        if (row.role != UNRESOLVED_RELATION || row.personName == null || row.ambiguousPersonIds.isNotEmpty()) return row
        val name = relationSource.find(row.rawClause)?.groupValues?.get(1) ?: return row
        val source = rows.filter { it.personName.equals(name, true) && it.role != PAYMENT_CLAIM && it.role != REMAINING_CHECK }
            .singleOrNull()?.takeIf { it.role == OBLIGATION && !it.needsReview && !it.personName.equals(row.personName, true) } ?: return row
        return row.copy(role = OBLIGATION, amountVnd = source.amountVnd, description = source.description,
            reviewReason = "Bằng khoản của ${source.personName}, cần bạn xác nhận")
    }
}
