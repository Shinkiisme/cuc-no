package com.cucno.feature.notification

import com.cucno.core.domain.model.NotificationParseOutcome
import com.cucno.core.domain.model.ParsedBankCredit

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
        // The note is the sender's own words: blank only its captured span so digits/words in the amount stay intact.
        val outside = blankNoteSpans(full, labelledNotes(full))
        if (listOf(PROMO, NO_MONEY, RANGE).any { it.containsMatchIn(outside) }) {
            return NotificationParseOutcome.IgnoredOtpOrPromo("promo")
        }

        val stripped = BALANCE.replace(tidyAmounts(outside), " ")
        // A signed amount is the transaction; unsigned ones must all agree (checked below).
        val amounts = AMOUNT.findAll(stripped).toList()
        val signed = amounts.firstOrNull { signOf(it).isNotEmpty() }
        val amount = signed ?: amounts.firstOrNull()
            ?: return NotificationParseOutcome.IgnoredMaskedOrUnknown("no_amount")
        val sign = signOf(amount)
        // Unsigned amounts that disagree, or may be a balance, say nothing for certain.
        val unclear = signed == null &&
            (LEFTOVER_BALANCE.containsMatchIn(stripped) || amounts.map(::digitsOf).distinct().size > 1)
        val vnd = digitsOf(amount).toLongOrNull()?.takeIf { it > 0L }
        val wording = NOT_CREDIT.replace(stripped, " ")
        val debitText = DEBIT_NOUN.replace(stripped, " ")
        val hasCreditMarker = sign == "+" || CREDIT_MARKER.containsMatchIn(wording) ||
            BANK_CREDIT_MARKERS[packageName]?.containsMatchIn(wording) == true
        if (sign == "-" || STRONG_DEBIT.containsMatchIn(debitText) ||
            (!hasCreditMarker && WEAK_DEBIT.containsMatchIn(stripped))
        ) return NotificationParseOutcome.IgnoredDebit("debit", vnd.takeUnless { unclear || sign == "+" || CASH.containsMatchIn(full) })
        if (!hasCreditMarker) return NotificationParseOutcome.IgnoredMaskedOrUnknown("not_credit")

        if (unclear) return NotificationParseOutcome.IgnoredMaskedOrUnknown("ambiguous_amount")
        if (vnd == null) return NotificationParseOutcome.IgnoredMaskedOrUnknown("bad_amount")

        val (sender, note) = senderAndNote(full, outside)
        return NotificationParseOutcome.ParsedCredit(
            ParsedBankCredit(
                bankPackage = packageName,
                accountMask = accountMask(full),
                txnCode = (TXN.find(full) ?: FT_CODE.find(full))?.groupValues?.get(1),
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

    /** "VND 120,000", "(+) 72,000" and "+ 2,000" all become the plain signed form. */
    private fun tidyAmounts(s: String) = SPACED_SIGN.replace(CURRENCY_FIRST.replace(s, "$1$2 VND"), "$1$2")

    private fun labelledNotes(s: String) = listOf(NOTE, REF_NOTE, PAREN_NOTE).mapNotNull { it.find(s) }

    private fun blankNoteSpans(full: String, matches: List<MatchResult>): String {
        val ranges = matches.mapNotNull { it.groups[1]?.range?.takeUnless(IntRange::isEmpty) }
            .sortedBy { it.first }
        if (ranges.isEmpty()) return full
        val merged = mutableListOf<IntRange>()
        for (r in ranges) {
            val prev = merged.lastOrNull()
            if (prev != null && r.first <= prev.last + 1) merged[merged.lastIndex] = prev.first..maxOf(prev.last, r.last)
            else merged += r
        }
        val out = StringBuilder(full)
        for (r in merged.asReversed()) out.replace(r.first, r.last + 1, " ")
        return out.toString()
    }

    /** Some banks print the note with no label at all. */
    private fun noteOf(s: String): String? = clean(
        labelledNotes(s).firstOrNull()?.groupValues?.get(1)
            ?: BARE_NOTE.findAll(s).map { it.groupValues[1] }.firstOrNull { !AMOUNT.containsMatchIn(it) }
    )

    private fun senderAndNote(full: String, outside: String): Pair<String?, String?> {
        // "Name · note" line (demo/simple format).
        full.lineSequence().map { it.trim() }
            .firstOrNull { " · " in it && !AMOUNT.containsMatchIn(it) && !TXN.containsMatchIn(it) }
            ?.let { line ->
                val (a, b) = line.split(" · ", limit = 2)
                return clean(a) to clean(b)
            }
        val note = noteOf(full)
        val sender = FROM_ACCOUNT.find(full)?.groupValues?.get(1)
            ?: SENDER.find(outside)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }
            ?: note?.let(::nameInNote)
        return clean(sender) to note
    }

    private fun nameInNote(note: String): String? {
        ORDERING_CUSTOMER.find(note)?.let { return it.groupValues[1] }
        val rest = NOTE_PREFIX.replace(note, "")
        val name = (NAME_BEFORE_VERB.find(rest) ?: CAPITALS_BEFORE_TEXT.find(rest))?.groupValues?.get(1)?.trim()
        return name?.takeIf { n -> !n.startsWith("thanh toan", true) && n.split(' ').none { it.lowercase() in NOT_NAMES } }
    }

    private fun clean(v: String?): String? =
        v?.trim()?.trim('.', ',', ';', ':', '-', '·', '"', '“', '”')?.trim()?.take(200)?.ifEmpty { null }

    private companion object {
        const val F = "(?iu)"
        const val WB_L = "(?<![\\p{L}\\d])"
        const val WB_R = "(?![\\p{L}\\d])"
        val MASKED = Regex("$F(nội dung bị ẩn|noi dung bi an|hidden content|sensitive notification content|(?<![\\d*•])\\*{3,}(?![\\d*•]))")
        val OTP = Regex("$F(${WB_L}otp$WB_R|mã xác thực|ma xac thuc|verification code|mã bảo mật|ma bao mat)")
        val PROMO = Regex("$F(ưu đãi|uu dai|khuyến mãi|khuyen mai|hoàn tiền lên đến|giảm giá|giam gia|voucher|thông báo tổng hợp)")
        val STRONG_DEBIT = Regex("$F(${WB_L}trừ$WB_R|vừa giảm|vua giam|ghi nợ|ghi no$WB_R|rút tiền|rut tien|giao dịch chi|mua hàng|biến động:\\s*-)")
        // Cash in the pocket was not spent on anybody yet.
        val CASH = Regex("$F(rút tiền|rut tien)")
        // Wording that can also appear in a credit's note, so a credit marker wins over it.
        val WEAK_DEBIT = Regex("$F(chuyển tiền|chuyen tien|thanh toán|thanh toan)")
        val CREDIT_MARKER = Regex("$F(${WB_L}nhận$WB_R|${WB_L}nhan$WB_R|ghi có|ghi co|${WB_L}cộng$WB_R|tiền vào|${WB_L}credit$WB_R|tăng|vua tang)")

        // Loans, failures, schedules, offers and card limits name a sum that has not arrived.
        // shortcut: word list, extend it when a new kind of advert gets through.
        val NO_MONEY = Regex(
            "$F$WB_L(cơ hội|co hoi|nhận ngay|nhan ngay|kích hoạt|kich hoat|lãi suất|lai suat|hạn mức|han muc|" +
                "khoản vay|khoan vay|đến hạn|den han|thất bại|that bai|không thành công|khong thanh cong|" +
                "sẽ được|se duoc|lời mời|loi moi|đang được xử lý|dang duoc xu ly|hoàn tiền đến|hoan tien den|yêu cầu hoàn|yeu cau hoan)$WB_R"
        )

        // Wording that contains a credit word but says nothing about money coming in.
        val NOT_CREDIT = Regex("$F$WB_L(người\\s+nhận|nguoi\\s+nhan|xác\\s+nhận|xac\\s+nhan|(?:tk|tài\\s+khoản|tai\\s+khoan|bên|ben)\\s+nh[ậa]n|tổng\\s+cộng|tong\\s+cong)$WB_R")
        // Mentioning a debit card/account does not make a "+200.000" credit into an outgoing debit.
        val DEBIT_NOUN = Regex("$F$WB_L(?:thẻ|the|tài\\s+khoản|tai\\s+khoan|tk)\\s+ghi\\s+n[ợo]$WB_R")

        // "từ 1,000,000 VND", "đến 500.000đ": the range in an offer, not a sum received.
        val RANGE = Regex("$F$WB_L(?:từ|đến|tới)\\s+\\d[\\d.,]*\\s*(?:vnd|vnđ|đ)$WB_R")

        // Balance labels followed by an unsigned number (so "Biến động số dư: +50.000" keeps its amount).
        const val BALANCE_LABEL = "(?<!động )(?<!dong )$WB_L(?:số dư|so du|balance|sdc|sd)$WB_R"
        val BALANCE = Regex(
            "$F$BALANCE_LABEL" +
                "(?:\\s*(?:tk|tài khoản|tai khoan)$WB_R(?:\\s*[•*xX\\d]{2,}(?!\\d|[.,]\\d))?" +
                "|\\s*(?:khả dụng|kha dung|hiện tại|hien tai|cuối|cuoi|mới nhất|moi nhat|ví|vi|vnd|vnđ|là|la)$WB_R)*" +
                "\\s*[:.]?\\s*\\d[\\d.,]*(\\s*(vnd|vnđ|đ|d)$WB_R)?"
        )
        // A balance phrasing BALANCE did not understand: unsigned amounts can't be trusted then.
        val LEFTOVER_BALANCE = Regex("$F$BALANCE_LABEL[^\\d\\n.;+-]{0,40}\\d")

        // Groups 1,2: amount with currency. Groups 3,4: signed, grouped amount without one.
        val AMOUNT = Regex(
            "$F(?<![\\p{L}\\d.,])(?:([+-])?\\s?(\\d{1,3}(?:[.,]\\d{3})+|\\d+)\\s*(?:vnd|vnđ|đ|d)$WB_R" +
                "|([+-])(\\d{1,3}(?:[.,]\\d{3})+)(?![\\p{L}\\d]|[.,]\\d))"
        )
        const val GROUPED = "\\d{1,3}(?:[.,]\\d{3})+"
        val CURRENCY_FIRST = Regex("$F(?<!\\d\\s{0,3})(?:([+-])\\s*)?(?<![\\p{L}])(?:vnd|vnđ|₫)\\s?($GROUPED)")
        val SPACED_SIGN = Regex("\\(([+-])\\)\\s*|([+-])[ \\t]+(?=$GROUPED)")

        val ACCOUNT = Regex(
            "$F(?:${WB_L}tk(?!\\p{L})|tài khoản|tai khoan|a/c|${WB_L}acc$WB_R)" +
                "(?:\\s+(?:vcb|thanh toán|thanh toan))?\\s*(?:số|so)?\\s*:?\\s*([•*xX\\d]{2,}\\d)"
        )
        val TXN = Regex("$F(?:mã\\s*gd|ma\\s*gd|mã giao dịch|ma giao dich|mã tham chiếu|${WB_L}ref$WB_R)\\s*[:.]?\\s*(MBVCB\\.\\d+|[A-Za-z0-9]{2,24})")
        val FT_CODE = Regex("$WB_L(FT\\d{8,20})$WB_R")

        // Where a note stops: a separator, the bank's own code or balance, or Vietcombank's transfer trailer.
        const val NOTE_END = "(?=\\s*(?:[·|\\n]|m[ãa]\\s*gd|\\.?\\s*CT\\s+tu\\s|" +
            "[.;,]?\\s*(?<![\\p{L}])(?:số dư|so du|sd)(?:\\s+(?:ví|vi|khả dụng|kha dung|cuối|cuoi))?\\s*:?\\s*\\d|$))"
        val NOTE = Regex(
            "$F$WB_L(?:(?:nd|nội dung|noi dung)(?:\\s+(?:gd|giao dịch|giao dich|ck))?|ghi chú|lời nhắn|diễn giải|dien giai|" +
                "mô tả|mo ta|lh|(?<!m[ãa] )gd(?!\\s*:\\s*[+-]?\\s*$GROUPED))(?:\\s*:|(?=\\s*[\"“]))\\s*([^\\n·|]+?)$NOTE_END"
        )
        val REF_NOTE = Regex("$F${WB_L}ref\\s+(?:MBVCB\\.\\d+|[A-Za-z0-9]+)\\.([^\\n|]+?)$NOTE_END")
        val PAREN_NOTE = Regex("$F\\d\\s*(?:vnd|vnđ|đ)\\s*\\(([^()\\n]*\\p{L}{2}[^()\\n]*)\\)")
        val BARE_NOTE = Regex("(?:^|\\n|\\.\\s+)([^.\\n|]*(?i:(?<![\\p{L}])(?:ck|chuyen tien|chuyển tiền|chuyen khoan|chuyển khoản)(?![\\p{L}]))(?:[^.\\n|]|\\.(?=\\S))*)")

        // "CT tu <account> <name> toi ..." is the sending account itself.
        val FROM_ACCOUNT = Regex("$F${WB_L}CT\\s+tu\\s+\\d+\\s+([\\p{L} ]{2,50}?)\\s+toi$WB_R")
        val SENDER = Regex(
            "$F$WB_L(?:(?:từ|from|người gửi)\\s*:?|tu\\s*:)\\s*(?!thuê bao)([\\p{L}][\\p{L} ]{1,40}?)" +
                "(?=\\s*(?:[,.;·|\\n-]|${WB_L}nd$WB_R|nội dung|lúc|vào|mã$WB_R|qua (?:zalopay|momo|ví|ngân hàng)|với lời|$))" +
                "|thuê bao\\s*\\d+\\s*\\(([\\p{L} ]{2,40})\\)"
        )

        // What banks glue in front of the sender's words.
        val NOTE_PREFIX = Regex("$F^(?:IBFT$WB_R|MBVCB[.\\d]+|CT\\s*DEN[:\\s]*\\d*|TKThe\\s*:\\s*\\d+,\\s*tai\\s+\\p{L}+\\.|\\d{6,}|[\\s.:-])+")
        val ORDERING_CUSTOMER = Regex("(?<![\\p{L}])BO:([\\p{Lu} ]{2,50})(?=\\.)")
        val NAME_BEFORE_VERB = Regex("^((?:\\p{Lu}\\p{L}*\\s+){1,5}?)(?=(?i:chuyen|chuyển|ck|tra|trả|gui|gửi|thanh toan|thanh toán|dong|đóng)(?![\\p{L}]))")
        val CAPITALS_BEFORE_TEXT = Regex("^((?:\\p{Lu}{2,}\\s+){1,5})(?=\\p{Ll}{2})")
        val NOT_NAMES = setOf("tien", "tiền", "ck", "chuyen", "tra", "com", "mua", "phi", "tt", "nap", "rut", "luong", "hoan", "coc", "dat", "rem", "ct")

        // Per-bank extra credit wording (all share the generic fallback above).
        val BANK_CREDIT_MARKERS: Map<String, Regex> = mapOf(
            "com.VCB" to Regex("$F(gd:\\s*\\+)"),
            "vn.com.techcombank.bb.app" to Regex("$F(ghi có|tiền vào)"),
            "com.mbmobile" to Regex("$F(gd:\\s*\\+)"),
            "com.vnpay.bidv" to Regex("$F(tăng)"),
            "mobile.acb.com.vn" to Regex("$F(ghi có)"),
            "com.vnpay.vpbankonline" to Regex("$F(nhận)"),
            "com.mservice.momotransfer" to Regex("$F(bạn đã nhận|nhận tiền)"),
            "com.cucno.app" to Regex("$F(nhận)")
        )
    }
}
