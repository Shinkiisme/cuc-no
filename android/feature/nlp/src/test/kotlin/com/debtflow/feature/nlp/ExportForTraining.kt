package com.debtflow.feature.nlp

import com.debtflow.core.domain.model.foldName
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Writes labelled messages as the second reader sees them, one JSON object a line, for tools/second-reader/train.py. */
class ExportForTraining {
    private fun q(s: String) = "\"" + s.map { if (it == '"' || it == '\\' || it < ' ') "\\u%04x".format(it.code) else it.toString() }.joinToString("") + "\""

    @Test fun export() {
        val files = System.getenv("DEBTFLOW_EXPORT")?.split(":").orEmpty()
        assumeTrue(files.isNotEmpty())
        val parser = VietnameseTextParser(null)
        File(System.getenv("DEBTFLOW_EXPORT_TO")).printWriter().use { out ->
            for (file in files) for (case in MessageScore.read(File(file).readText())) {
                val marked = MessageScore.mark(case, parser.parse(case.text, case.people))
                val pieces = pieces(case.text, case.people).joinToString(",") { p ->
                    "{\"w\":${q(p.w)},\"c\":${p.capital},\"m\":${p.money != null},\"v\":${p.money?.vnd},\"n\":${p.who?.let { q(foldName(it.name)) }}}" }
                val want = case.rows.joinToString(",") { "[${it.name?.let(::q)},${it.amountVnd},${q(it.role.name)}]" }
                val got = marked.result.lines.joinToString(",") { l ->
                    val name = case.people.firstOrNull { it.id == l.matchedPersonId }?.displayName ?: l.personName
                    "[${name?.let { q(foldName(it)) }},${l.amountVnd},${q(l.role.name)},${l.needsReview}]" }
                out.println("{\"set\":${q(File(file).nameWithoutExtension)},\"text\":${q(case.text)},\"ask\":${case.ask},\"payer\":${case.payer?.let(::q)}," +
                    "\"outcome\":${q(marked.outcome.name)},\"pieces\":[$pieces],\"want\":[$want],\"got\":[$got]}")
            }
        }
    }
}
