package com.debtflow.feature.nlp

import com.debtflow.core.domain.model.*
import com.debtflow.core.domain.model.TextLineRole.*
import org.junit.Assert.*
import org.junit.Test

class SecondReaderTest {
    private val people = listOf("Khoa", "Linh", "Phong", "Thảo").mapIndexed { i, n -> Person("p$i", n, createdAtMillis = 0) }
    private fun lines(text: String) = VietnameseTextParser().parse(text, people).lines.map { Triple(it.personName, it.amountVnd, it.role) }

    /** Wording the rules alone got wrong. */
    @Test fun readsWhatTheRulesMissed() {
        assertEquals(listOf(Triple("Phong", 55_000L, OBLIGATION), Triple("Khoa", 55_000L, OBLIGATION)), lines("Phong 55k với Khoa 55k chưa trả").sortedByDescending { it.first })
        assertEquals(setOf(Triple("Thảo", 40_000L, OBLIGATION), Triple("Phong", 45_000L, OBLIGATION)), lines("hôm nay Linh k ăn nên chỉ có Thảo 40k và Phong 45k thôi").toSet())
        assertTrue(lines("tiền mạng 220k, 4 người Khoa Linh Phong mình, chưa ai đóng").containsAll(listOf("Khoa", "Linh", "Phong").map { Triple(it, 55_000L, OBLIGATION) }))
    }

    @Test fun thePayerInTheListIsOneOfThoseWhoShare() {
        assertEquals(setOf(Triple("Linh", 100_000L, OBLIGATION), Triple("Phong", 100_000L, OBLIGATION), Triple(null, 300_000L, BILL_TOTAL)),
            lines("Khoa trả 300k tiền ốc, chia đều Khoa, Linh, Phong").toSet())
    }

    @Test fun countsThePiecesOnce() {
        assertEquals(listOf(Triple("Khoa", 90_000L, OBLIGATION)), lines("Khoa 45k một tô, 2 tô"))
        assertEquals(List(3) { 35_000L }, lines("3 suất cơm 35k/suất: Khoa, Linh, Phong").map { it.second })
        assertEquals(listOf(45_000L, 50_000L, 10_000L, 10_000L), lines("Khoa 45k, Linh 50k, ship 20k chia đều").map { it.second })
    }

    @Test fun owedSentAndLeftStayTogether() {
        val khoa = listOf(Triple("Khoa", 90_000L, OBLIGATION), Triple("Khoa", 50_000L, PAYMENT_CLAIM), Triple("Khoa", 40_000L, REMAINING_CHECK))
        assertEquals(khoa, lines("Khoa cơm 90k, đã gửi 50k, còn 40k"))
        assertEquals(khoa, lines("Khoa chín mươi nghìn đã gửi năm mươi nghìn còn bốn mươi nghìn"))
        assertEquals(-10_000L, VietnameseTextParser().parse("Khoa cơm 40k, đã gửi 30k, còn 20k.", people).lines.last().discrepancyVnd)
    }

    @Test fun onlyWhoSaysSoHasPaid() {
        assertEquals(listOf(Triple("Phong", 30_000L, PAYMENT_CLAIM), Triple("Khoa", 55_000L, OBLIGATION), Triple("Linh", 55_000L, OBLIGATION)),
            lines("Phong đã ck 30k rồi nha, còn Khoa 55k với Linh 55k chưa trả"))
    }

    /** The first message somebody pastes, before anybody is saved. */
    @Test fun commonNamesAreReadBeforeAnybodyIsSaved() {
        val read = VietnameseTextParser().parse("Yến trả rồi nhé, còn Ngân Hà 55k với Khoa 55k chưa trả").lines
        assertEquals(setOf("Ngân Hà" to 55_000L, "Khoa" to 55_000L), read.map { it.personName to it.amountVnd }.toSet())
        assertEquals(listOf("Bách" to 250_000L), VietnameseTextParser().parse("Anh Bách gửi em tiền đồng phục cho cháu 250k").lines.map { it.personName to it.amountVnd })
    }

    @Test fun aMessageTooLongForTheModelStillReads() {
        val long = (1..90).joinToString("\n") { "Khoa ${it}k tiền nước" }
        assertEquals(90, lines(long).size)
        assertNull(SecondReader.shipped!!.read(pieces(long, people)))
    }

    @Test fun figuresAreOnlyCompared() {
        val (a, b, sum) = SecondReader.features(listOf(20_000, 30_000, 50_000))
        assertEquals(1f, sum[2])
        assertEquals(0f, a[2])
        assertEquals(1f, sum[1])
        assertEquals(0f, b[1])
    }

    @Test(expected = IllegalArgumentException::class) fun aStrangeFileIsRefused() { SecondReader.load(ByteArray(64).inputStream()) }
}
