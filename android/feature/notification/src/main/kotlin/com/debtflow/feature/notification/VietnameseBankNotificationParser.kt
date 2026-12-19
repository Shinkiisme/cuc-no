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
        if (body.isBlank() || MASKED.containsMatchIn(body) || MASKED.containsMatchIn(title.orEmpty())) {
            return NotificationParseOutcome.IgnoredMaskedOrUnknown("masked")
        }
        val full = "${title.orEmpty()}\n$body"
        if (OTP.containsMatchIn(full)) return NotificationParseOutcome.IgnoredOtpOrPromo("otp")
        if (PROMO.containsMatchIn(full)) return NotificationParseOutcome.IgnoredOtpOrPromo("promo")

        val stripped = BALANCE.replace(full, " ")
        val amount = AMOUNT.find(stripped)
            ?: return NotificationParseOutcome.IgnoredMaskedOrUnknown("no_amount")
        val sign = amount.groupValues[1]
        val hasCreditMarker = sign == "+" || CREDIT_MARKER.containsMatchIn(stripped) ||
            BANK_CREDIT_MARKERS[packageName]?.containsMatchIn(stripped) == true
        if (sign == "-" || STRONG_DEBIT.containsMatchIn(stripped) ||
            (!hasCreditMarker && WEAK_DEBIT.containsMatchIn(stripped))
        ) return NotificationParseOutcome.IgnoredDebit("debit")
        if (!hasCreditMarker) return NotificationParseOutcome.IgnoredMaskedOrUnknown("not_credit")

        val vnd = amount.groupValues[2].replace(".", "").replace(",", "").toLongOrNull()
        if (vnd == null || vnd <= 0L) return NotificationParseOutcome.IgnoredMaskedOrUnknown("bad_amount")

        val (sender, note) = senderAndNote(stripped)
        return NotificationParseOutcome.ParsedCredit(
            ParsedBankCredit(
                bankPackage = packageName,
                accountMask = accountMask(stripped),
                txnCode = TXN.find(stripped)?.groupValues?.get(1),
                amountVnd = vnd,
                senderName = sender,
                note = note,
                receivedAtMillis = postedAtMillis,
                notificationKey = notificationKey
            )
        )
    }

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
        const val F = "(?iuU)"
        const val NOT_WORD = "(?<![\\p{L}\\d])"
        val MASKED = Regex("$F(nội dung bị ẩn|noi dung bi an|hidden content|sensitive notification content|(?<![\\d*•])\\*{3,}(?![\\d*•]))")
        val OTP = Regex("$F(\\botp\\b|mã xác thực|ma xac thuc|verification code|mã bảo mật|ma bao mat)")
        val PROMO = Regex("$F(ưu đãi|uu dai|khuyến mãi|khuyen mai|hoàn tiền lên đến|giảm giá|giam gia|voucher|thông báo tổng hợp)")
        val STRONG_DEBIT = Regex("$F(\\btrừ\\b|rút tiền|rut tien|giao dịch chi|mua hàng|biến động:\\s*-)")
        // Wording that can also appear in a credit's note, so a credit marker wins over it.
        val WEAK_DEBIT = Regex("$F(chuyển tiền|chuyen tien|thanh toán|thanh toan)")
        val CREDIT_MARKER = Regex("$F(\\bnhận\\b|\\bnhan\\b|ghi có|ghi co|\\bcộng\\b|tiền vào|\\bcredit\\b|tăng)")

        // Balance labels followed by an unsigned number (so "Biến động số dư: +50.000" keeps its amount).
        val BALANCE = Regex(
            "$F(?<!động )$NOT_WORD(số dư khả dụng|so du kha dung|số dư cuối|sd cuối|sd cuoi|số dư|so du|balance|sd)\\b\\s*[:.]?\\s*\\d[\\d.,]*(\\s*(vnd|vnđ|đ|d)(?![\\p{L}\\d]))?"
        )
        val AMOUNT = Regex("$F(?<![\\p{L}\\d.,])([+-])?\\s?(\\d{1,3}(?:[.,]\\d{3})+|\\d+)\\s*(?:vnd|vnđ|đ|d)(?![\\p{L}\\d])")
        val ACCOUNT = Regex("$F(?:\\btk\\b|tài khoản|tai khoan|a/c|\\bacc\\b)\\s*(?:số|so)?\\s*:?\\s*([•*xX\\d]{2,}\\d)")
        val TXN = Regex("$F(?:mã\\s*gd|ma\\s*gd|mã giao dịch|ma giao dich|mã tham chiếu|\\bref\\b)\\s*[:.]?\\s*([A-Za-z0-9]{2,24})")
        val SENDER = Regex("$F\\b(?:từ|from|người gửi)\\s+([\\p{L}][\\p{L} ]{1,40}?)(?=\\s*(?:[,.;·|\\n]|\\bnd\\b|nội dung|lúc|vào|mã\\b|$))")
        val NOTE = Regex("$F\\b(?:nd|nội dung|noi dung|ghi chú|lời nhắn)\\s*:\\s*([^\\n·|]+?)(?=\\s*(?:[·|\\n]|mã\\s*gd|$))")

        // Per-bank extra credit wording (all share the generic fallback above).
        val BANK_CREDIT_MARKERS: Map<String, Regex> = mapOf(
            "com.VCB" to Regex("$F(gd:\\s*\\+)"),
            "vn.com.techcombank.bb.app" to Regex("$F(ghi có|tiền vào)"),
            "com.mbmobile" to Regex("$F(gd:\\s*\\+|\\btk\\b.*\\+)"),
            "com.vnpay.bidv" to Regex("$F(tăng|\\+)"),
            "mobile.acb.com.vn" to Regex("$F(ghi có|\\+)"),
            "com.vnpay.vpbankonline" to Regex("$F(\\+|nhận)"),
            "com.mservice.momotransfer" to Regex("$F(bạn đã nhận|nhận tiền)"),
            "com.debtflow.app" to Regex("$F(nhận)")
        )
    }
}
