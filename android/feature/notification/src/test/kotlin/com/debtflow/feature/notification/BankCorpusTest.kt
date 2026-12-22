package com.debtflow.feature.notification

import com.debtflow.core.domain.model.NotificationParseOutcome.ParsedCredit
import org.junit.Assert.assertTrue
import org.junit.Test

/** Marks the parser against resources/bank-notifications.txt; set DEBTFLOW_BANK to mark another file. */
class BankCorpusTest {
    @Test fun readsBankNotifications() {
        val other = System.getenv("DEBTFLOW_BANK")
        val file = other?.let { java.io.File(it).readText() } ?: javaClass.getResource("/bank-notifications.txt")!!.readText()
        val wrong = mutableListOf<String>()
        var total = 0
        var bank = ""
        var title = ""
        val body = mutableListOf<String>()
        val parser = VietnameseBankNotificationParser()
        for (line in file.lines()) when {
            line.startsWith("@ ") -> line.drop(2).split(" | ", limit = 2).let { bank = it[0]; title = it[1] }
            line.startsWith("> ") -> body += line.drop(2)
            line.startsWith("= ") -> {
                total++
                val text = body.joinToString("\n")
                val got = (parser.parse("bank", title, text, null, "k", 0, setOf("bank")) as? ParsedCredit)?.credit
                val where = "[$bank] $title | ${text.replace("\n", " / ")}"
                if (line == "= ignore") {
                    if (got != null) wrong += "MONEY $where -> ${got.amountVnd}"
                } else {
                    val (amount, sender, note, code, mask) = line.drop(2).split(" | ")
                    val bad = buildList {
                        if (got?.amountVnd != amount.toLong()) add("amount=${got?.amountVnd}")
                        if (sender != "?" && !(got?.senderName ?: "-").equals(sender, true)) add("sender=${got?.senderName}")
                        if (note != "?" && got?.note?.contains(note, true) != true) add("note=${got?.note}")
                        if (code != "?" && (got?.txnCode ?: "-") != code) add("code=${got?.txnCode}")
                        if (mask != "?" && !sameTail(mask, got?.accountMask)) add("mask=${got?.accountMask}")
                    }
                    if (bad.isNotEmpty()) wrong += "${bad.joinToString()} $where"
                }
                body.clear()
            }
        }
        println("RIGHT: ${total - wrong.size}/$total\n${wrong.joinToString("\n")}")
        assertTrue(wrong.joinToString("\n"), other != null || wrong.isEmpty())
    }

    private fun sameTail(want: String, got: String?) =
        if (want == "-") got == null else got != null && got.filter(Char::isDigit).takeLast(want.count(Char::isDigit)) == want.filter(Char::isDigit)
}
