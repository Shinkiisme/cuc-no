package com.debtflow.feature.notification

import com.debtflow.core.domain.model.NotificationParseOutcome
import com.debtflow.core.domain.model.ParsedBankCredit

/**
 * Parses bank credit notifications. Never logs or retains raw text; only a minimal
 * [ParsedBankCredit] leaves this class. Account balances are stripped before the amount is chosen.
 */
class VietnameseBankNotificationParser {

    fun parse(
        packageName: String,
        title: String?,
        text: String?,
        bigText: String?,
        notificationKey: String,
        postedAtMillis: Long,
        allowedPackages: Set<String>
    ): NotificationParseOutcome {
        // Gate first: never inspect text of a non-allowlisted package.
        if (packageName !in allowedPackages) return NotificationParseOutcome.IgnoredUnallowedPackage

        val body = bigText?.takeIf { it.isNotBlank() } ?: text.orEmpty()
        return parseContent(packageName, title, body, notificationKey, postedAtMillis)
    }

    /** A transaction line pasted by hand: same rules as [parse], with no package or notification key. */
    fun parsePasted(text: String, receivedAtMillis: Long): NotificationParseOutcome =
        parseContent("", null, text, "", receivedAtMillis)

    private fun parseContent(
        packageName: String,
        title: String?,
        body: String,
        notificationKey: String,
        postedAtMillis: Long
    ): NotificationParseOutcome {
        if (body.isBlank() || MASKED.containsMatchIn(body) || MASKED.containsMatchIn(title.orEmpty())) {
            return NotificationParseOutcome.IgnoredMaskedOrUnknown("masked")
        }
        val full = "${title.orEmpty()}\n$body"
        if (OTP.containsMatchIn(full)) return NotificationParseOutcome.IgnoredOtpOrPromo("otp")
        if (PROMO.containsMatchIn(full)) return NotificationParseOutcome.IgnoredOtpOrPromo("promo")

        val stripped = BALANCE.replace(full, " ")
        // A signed amount is the transaction; unsigned ones must all agree (checked below).
        val amounts = AMOUNT.findAll(NOTE.replace(stripped, " ")).toList()
        val signed = amounts.firstOrNull { signOf(it).isNotEmpty() }
        val amount = signed ?: amounts.firstOrNull()
            ?: return NotificationParseOutcome.IgnoredMaskedOrUnknown("no_amount")
        val sign = signOf(amount)
        val wording = NOT_CREDIT.replace(stripped, " ")
        val hasCreditMarker = sign == "+" || CREDIT_MARKER.containsMatchIn(wording) ||
            BANK_CREDIT_MARKERS[packageName]?.containsMatchIn(wording) == true
        if (sign == "-" || STRONG_DEBIT.containsMatchIn(stripped) ||
            (!hasCreditMarker && WEAK_DEBIT.containsMatchIn(stripped))
        ) return NotificationParseOutcome.IgnoredDebit("debit")
        if (!hasCreditMarker) return NotificationParseOutcome.IgnoredMaskedOrUnknown("not_credit")

        if (signed == null &&
            (LEFTOVER_BALANCE.containsMatchIn(stripped) || amounts.map(::digitsOf).distinct().size > 1)
        ) return NotificationParseOutcome.IgnoredMaskedOrUnknown("ambiguous_amount")

        val vnd = digitsOf(amount).toLongOrNull()
        if (vnd == null || vnd <= 0L) return NotificationParseOutcome.IgnoredMaskedOrUnknown("bad_amount")

        val (sender, note) = senderAndNote(stripped)
        return NotificationParseOutcome.ParsedCredit(
            ParsedBankCredit(
                bankPackage = packageName,
                accountMask = accountMask(full),
                txnCode = TXN.find(stripped)?.groupValues?.get(1),
                amountVnd = vnd,
                senderName = sender,
                note = note,
                receivedAtMillis = postedAtMillis,
                notificationKey = notificationKey
            )
        )
    }

    private fun signOf(m: MatchResult) = m.groupValues[1] + m.groupValues[3]

    private fun digitsOf(m: MatchResult) =
        (m.groupValues[2] + m.groupValues[4]).replace(".", "").replace(",", "")

    private fun accountMask(s: String): String? {
        val raw = ACCOUNT.find(s)?.groupValues?.get(1) ?: return null
        return if (raw.any { !it.isDigit() }) raw else "••" + raw.takeLast(4)
    }

    private fun senderAndNote(s: String): Pair<String?, String?> {
        // "Name · note" line (demo/simple format).
        s.lineSequence().map { it.trim() }
            .firstOrNull { " · " in it && !AMOUNT.containsMatchIn(it) && !TXN.containsMatchIn(it) }
            ?.let { line ->
                val (a, b) = line.split(" · ", limit = 2)
                return clean(a) to clean(b)
            }
        val sender = clean(SENDER.find(s)?.groupValues?.get(1))
        val note = clean(NOTE.find(s)?.groupValues?.get(1))
        return sender to note
    }

    private fun clean(v: String?): String? =
        v?.trim()?.trim('.', ',', ';', ':', '-', '·')?.trim()?.take(80)?.ifEmpty { null }

    private companion object {
        const val F = "(?iu)"
        const val WB_L = "(?<![\\p{L}\\d])"
        const val WB_R = "(?![\\p{L}\\d])"
        val MASKED = Regex("$F(nội dung bị ẩn|noi dung bi an|hidden content|sensitive notification content|(?<![\\d*•])\\*{3,}(?![\\d*•]))")
        val OTP = Regex("$F(${WB_L}otp$WB_R|mã xác thực|ma xac thuc|verification code|mã bảo mật|ma bao mat)")
        val PROMO = Regex("$F(ưu đãi|uu dai|khuyến mãi|khuyen mai|hoàn tiền lên đến|giảm giá|giam gia|voucher|thông báo tổng hợp)")
        val STRONG_DEBIT = Regex("$F(${WB_L}trừ$WB_R|rút tiền|rut tien|giao dịch chi|mua hàng|biến động:\\s*-)")
        // Wording that can also appear in a credit's note, so a credit marker wins over it.
        val WEAK_DEBIT = Regex("$F(chuyển tiền|chuyen tien|thanh toán|thanh toan)")
        val CREDIT_MARKER = Regex("$F(${WB_L}nhận$WB_R|${WB_L}nhan$WB_R|ghi có|ghi co|${WB_L}cộng$WB_R|tiền vào|${WB_L}credit$WB_R|tăng)")

        // Wording that contains a credit word but says nothing about money coming in.
        val NOT_CREDIT = Regex("$F$WB_L(người\\s+nhận|nguoi\\s+nhan|tổng\\s+cộng|tong\\s+cong)$WB_R")

        // Balance labels followed by an unsigned number (so "Biến động số dư: +50.000" keeps its amount).
        const val BALANCE_LABEL = "(?<!động )(?<!dong )$WB_L(?:số dư|so du|balance|sd)$WB_R"
        val BALANCE = Regex(
            "$F$BALANCE_LABEL" +
                "(?:\\s*(?:tk|tài khoản|tai khoan)$WB_R(?:\\s*[•*xX\\d]{2,}(?!\\d|[.,]\\d))?" +
                "|\\s*(?:khả dụng|kha dung|hiện tại|hien tai|cuối|cuoi|ví|vi|là|la)$WB_R)*" +
                "\\s*[:.]?\\s*\\d[\\d.,]*(\\s*(vnd|vnđ|đ|d)$WB_R)?"
        )
        // A balance phrasing BALANCE did not understand: unsigned amounts can't be trusted then.
        val LEFTOVER_BALANCE = Regex("$F$BALANCE_LABEL[^\\d\\n.;+-]{0,40}\\d")

        // Groups 1,2: amount with currency. Groups 3,4: signed, grouped amount without one.
        val AMOUNT = Regex(
            "$F(?<![\\p{L}\\d.,])(?:([+-])?\\s?(\\d{1,3}(?:[.,]\\d{3})+|\\d+)\\s*(?:vnd|vnđ|đ|d)$WB_R" +
                "|([+-])(\\d{1,3}(?:[.,]\\d{3})+)(?![\\p{L}\\d]|[.,]\\d))"
        )
        val ACCOUNT = Regex("$F(?:${WB_L}tk$WB_R|tài khoản|tai khoan|a/c|${WB_L}acc$WB_R)\\s*(?:số|so)?\\s*:?\\s*([•*xX\\d]{2,}\\d)")
        val TXN = Regex("$F(?:mã\\s*gd|ma\\s*gd|mã giao dịch|ma giao dich|mã tham chiếu|${WB_L}ref$WB_R)\\s*[:.]?\\s*([A-Za-z0-9]{2,24})")
        val SENDER = Regex("$F$WB_L(?:từ|from|người gửi)\\s+([\\p{L}][\\p{L} ]{1,40}?)(?=\\s*(?:[,.;·|\\n]|${WB_L}nd$WB_R|nội dung|lúc|vào|mã$WB_R|$))")
        val NOTE = Regex("$F$WB_L(?:nd|nội dung|noi dung|ghi chú|lời nhắn)\\s*:\\s*([^\\n·|]+?)(?=\\s*(?:[·|\\n]|m[ãa]\\s*gd|$))")

        // Per-bank extra credit wording (all share the generic fallback above).
        val BANK_CREDIT_MARKERS: Map<String, Regex> = mapOf(
            "com.VCB" to Regex("$F(gd:\\s*\\+)"),
            "vn.com.techcombank.bb.app" to Regex("$F(ghi có|tiền vào)"),
            "com.mbmobile" to Regex("$F(gd:\\s*\\+|${WB_L}tk$WB_R.*\\+)"),
            "com.vnpay.bidv" to Regex("$F(tăng|\\+)"),
            "mobile.acb.com.vn" to Regex("$F(ghi có|\\+)"),
            "com.vnpay.vpbankonline" to Regex("$F(\\+|nhận)"),
            "com.mservice.momotransfer" to Regex("$F(bạn đã nhận|nhận tiền)"),
            "com.debtflow.app" to Regex("$F(nhận)")
        )
    }
}
