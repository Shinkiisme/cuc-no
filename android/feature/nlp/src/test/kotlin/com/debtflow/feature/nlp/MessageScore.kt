package com.debtflow.feature.nlp

import com.debtflow.core.domain.model.*
import com.debtflow.core.domain.model.TextLineRole.*
import java.io.File

/** Marks the parser against messages with known answers; the format is described in messages-dev.txt. */
object MessageScore {
    enum class Outcome { RIGHT, ASKED, SILENTLY_WRONG }
    data class Row(val name: String?, val amountVnd: Long, val role: TextLineRole)
    data class Case(val people: List<Person>, val text: String, val rows: List<Row>, val ask: Boolean, val payer: String?)
    data class Marked(val case: Case, val result: TextParseResult, val outcome: Outcome)

    fun read(text: String): List<Case> {
        var people = emptyList<Person>()
        val message = mutableListOf<String>()
        val cases = mutableListOf<Case>()
        for (line in text.lines()) when {
            line.startsWith("# saved:") -> people = line.removePrefix("# saved:").split(",").mapIndexed { i, n -> Person("p$i", n.trim(), createdAtMillis = 0) }
            line.startsWith("> ") -> message += line.drop(2)
            line.startsWith("= ") -> {
                val parts = line.drop(2).split("|").map(String::trim)
                val rows = parts.filter { it != "ask" && it != "none" && !it.startsWith("payer ") }.map { part ->
                    val words = part.split(" ")
                    val role = when (words.last()) { "paid" -> PAYMENT_CLAIM; "left" -> REMAINING_CHECK; else -> OBLIGATION }
                    val rest = if (role == OBLIGATION) words else words.dropLast(1)
                    val name = rest.dropLast(1).joinToString(" ")
                    if (name == "total") Row(null, rest.last().toLong(), BILL_TOTAL) else Row(foldName(name), rest.last().toLong(), role)
                }
                cases += Case(people, message.joinToString("\n"), rows, "ask" in parts, parts.firstOrNull { it.startsWith("payer ") }?.removePrefix("payer "))
                message.clear()
            }
        }
        return cases
    }

    fun mark(case: Case, result: TextParseResult): Marked {
        fun row(l: ParsedDraftLine): Row? {
            val name = if (l.role == BILL_TOTAL) null else foldName(case.people.firstOrNull { it.id == l.matchedPersonId }?.displayName ?: l.personName ?: return null)
            return Row(name, l.amountVnd ?: return null, l.role)
        }
        // A claim always waits for the user to check the money, so it only counts as a question when its amount is missing.
        val asked = result.lines.any { it.needsReview && (it.role != PAYMENT_CLAIM || it.amountVnd == null) }
        // "50k ck rồi" may be read as sent only, or as owed and sent: the user sees the same.
        fun same(rows: List<Row>) = rows.filterNot { r -> r.role == OBLIGATION && rows.any { it.role == PAYMENT_CLAIM && it.name == r.name && it.amountVnd == r.amountVnd } }
        val all = result.lines.mapNotNull(::row).filter { it.role in setOf(OBLIGATION, PAYMENT_CLAIM, REMAINING_CHECK, BILL_TOTAL) }
        val sure = result.lines.filter { !it.needsReview || it.role == PAYMENT_CLAIM }.mapNotNull(::row)
        val want = same(case.rows)
        val falselySure = same(sure).minusEach(want).isNotEmpty()
        val missing = want.minusEach(same(all)).isNotEmpty()
        val payerRight = case.payer == null || sameName(case.payer, result.payerName)
        return Marked(case, result, when {
            falselySure || (missing && !asked) || (case.ask && !asked) -> Outcome.SILENTLY_WRONG
            missing || asked != case.ask || !payerRight || same(all).minusEach(want).isNotEmpty() -> Outcome.ASKED
            else -> Outcome.RIGHT
        })
    }

    private fun List<Row>.minusEach(other: List<Row>): List<Row> = toMutableList().also { left -> other.forEach(left::remove) }

    fun run(text: String): List<Marked> {
        val parser = VietnameseTextParser()
        return read(text).map { mark(it, parser.parse(it.text, it.people)) }
    }

    fun report(marked: List<Marked>): String = buildString {
        Outcome.entries.forEach { o -> appendLine("$o: ${marked.count { it.outcome == o }}/${marked.size}") }
        marked.filter { it.outcome != Outcome.RIGHT }.forEach { m ->
            appendLine("\n[${m.outcome}] ${m.case.text.replace("\n", " ⏎ ")}")
            appendLine("   want: ${m.case.rows.joinToString { "${it.name} ${it.amountVnd} ${it.role}" }}${if (m.case.ask) " + ask" else ""}${m.case.payer?.let { " payer $it" }.orEmpty()}")
            appendLine("   got:  ${m.result.lines.joinToString { "${it.personName} ${it.amountVnd} ${it.role}${if (it.needsReview) "?" else ""}" }} payer ${m.result.payerName}")
        }
    }

    fun resource(name: String): String = javaClass.getResource("/$name")!!.readText()
    fun file(path: String): String = File(path).readText()
}
