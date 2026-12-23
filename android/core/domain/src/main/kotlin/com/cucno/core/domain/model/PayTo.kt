package com.cucno.core.domain.model

import java.security.MessageDigest

data class Bank(val bin: String, val name: String)

/** Where the one who paid for the group wants the money. */
data class PayTo(val bank: Bank, val account: String, val owner: String) {
    override fun toString() = "PayTo(${bank.name})" // Account numbers stay out of logs.
}

/** Banks that take VietQR transfers, the common ones first. Numbers from api.vietqr.io, December 2026. */
val Banks = listOf(
    "970436" to "Vietcombank", "970422" to "MB", "970407" to "Techcombank", "970418" to "BIDV", "970415" to "VietinBank", "970405" to "Agribank",
    "970416" to "ACB", "970432" to "VPBank", "970423" to "TPBank", "970403" to "Sacombank", "970441" to "VIB", "970443" to "SHB", "970437" to "HDBank",
    "970448" to "OCB", "970426" to "MSB", "970449" to "LPBank", "970440" to "SeABank", "970431" to "Eximbank", "546034" to "Cake", "963388" to "Timo",
    "546035" to "Ubank", "970425" to "ABBANK", "970409" to "BacABank", "970438" to "BaoVietBank", "970454" to "BVBank", "422589" to "CIMB",
    "970446" to "Co-opBank", "970434" to "IndovinaBank", "668888" to "KBank", "970452" to "KienlongBank", "970414" to "MBV", "970428" to "NamABank",
    "970419" to "NCB", "970430" to "PGBank", "970412" to "PVcomBank", "970400" to "SaigonBank", "970429" to "SCB", "970424" to "ShinhanBank",
    "970427" to "VietABank", "970433" to "VietBank", "970457" to "Woori"
).map { (bin, name) -> Bank(bin, name) }

private val AccountNumber = Regex("[A-Z0-9]{4,19}")

/** The account number as banks write it, or null when it cannot be one. */
fun accountNumber(typed: String): String? = typed.uppercase().filterNot { it in " .-" }.takeIf(AccountNumber::matches)

// No 0/O, 1/I: people may have to type it.
private const val CodeLetters = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"

/** What this person writes in the transfer note for this order, so the money can be told apart when it arrives. Always the same for the same two. */
fun payCode(sessionId: String, personId: String): String {
    val hash = MessageDigest.getInstance("SHA-256").digest("$sessionId|$personId".toByteArray())
    return "CN" + (0 until 5).joinToString("") { CodeLetters[(hash[it].toInt() and 0xFF) % CodeLetters.length].toString() }
}

/** Banks strip accents and cut long notes; the code goes first so that it survives. */
fun payNote(code: String, name: String): String =
    "$code ${foldName(name).uppercase().filter { it in 'A'..'Z' || it in '0'..'9' || it == ' ' }}".trim().take(25).trim()

/** The text inside a VietQR code (EMVCo tags: id, two-digit length, value). Without an amount, whoever scans types it. */
fun PayTo.vietQr(amountVnd: Long?, note: String): String {
    fun tag(id: String, value: String) = id + value.length.toString().padStart(2, '0') + value
    val to = tag("00", "A000000727") + tag("01", tag("00", bank.bin) + tag("01", account)) + tag("02", "QRIBFTTA")
    val body = tag("00", "01") + tag("01", if (amountVnd == null) "11" else "12") + tag("38", to) + tag("53", "704") + amountVnd?.let { tag("54", it.toString()) }.orEmpty() +
        tag("58", "VN") + tag("62", tag("08", note)) + "6304"
    return body + checksum(body)
}

/** CRC-16/CCITT-FALSE, as the QR standard asks. */
internal fun checksum(text: String): String {
    var crc = 0xFFFF
    for (c in text) {
        crc = crc xor (c.code shl 8)
        repeat(8) { crc = (if (crc and 0x8000 != 0) (crc shl 1) xor 0x1021 else crc shl 1) and 0xFFFF }
    }
    return "%04X".format(crc)
}
