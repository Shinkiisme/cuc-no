package com.debtflow.feature.scan

import com.debtflow.core.domain.model.OcrLine
import com.debtflow.core.domain.model.foldName
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/** Recognised text of invented bills, read from pictures by the on-device recogniser. */
class OcrFixtureTest {
    private val dir = File(javaClass.getResource("/bills")!!.toURI())

    @Test fun everyPicture() {
        val problems = mutableListOf<String>()
        for (file in dir.listFiles { f -> f.extension == "tsv" }!!.sorted()) {
            val name = file.nameWithoutExtension
            val expected = File(dir, "$name.expected").readLines()
            val draft = BillParser.parse(file.readLines().map {
                val (l, t, r, b, text) = it.split('\t')
                OcrLine(text, l.toInt(), t.toInt(), r.toInt(), b.toInt())
            })
            val wanted = expected.drop(1).map { it.split('\t') }
            // Accents are the recogniser's business; quantity, money and owner must be exact.
            val want = wanted.map { listOf(it[1], it[2], it.getOrNull(3)?.let(::foldName)) }
            val got = draft.items.map { listOf("${it.quantity}", "${it.amountVnd}", it.personName?.let(::foldName)) }
            val found = want.toMutableList().let { left -> got.count { left.remove(it) } }
            val totalRight = draft.statedTotalVnd == expected[0].toLong()
            val balanced = draft.items.sumOf { it.amountVnd } + draft.charges.sumOf { it.amountVnd } == draft.statedTotalVnd
            println("$name: items $found/${want.size}, read ${got.size}, total ${if (totalRight) "ok" else draft.statedTotalVnd}, balanced $balanced")
            if (got != want || !totalRight || !balanced) {
                problems += name
                println("  title=${draft.title} charges=${draft.charges.map { it.label to it.amountVnd }}")
                draft.items.forEach { println("  $it") }
            }
        }
        // In the noisy JPEG the recogniser itself reads 70,000 as "70, 600"; the item is flagged for review.
        assertEquals(listOf("16_jpeg_noise"), problems)
    }
}
