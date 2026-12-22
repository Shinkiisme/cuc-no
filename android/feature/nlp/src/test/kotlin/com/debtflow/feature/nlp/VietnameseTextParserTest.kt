package com.debtflow.feature.nlp

import com.debtflow.core.domain.model.*
import com.debtflow.core.domain.model.TextLineRole.*
import org.junit.Assert.*
import org.junit.Test

class VietnameseTextParserTest {
    private val parser = VietnameseTextParser()

    @Test fun order() {
        val result = parser.parse("Minh 45k, Huy 50k, Lan 50k, Vy 40k. Minh thêm trà sữa 30k.")
        assertEquals(215000L, result.totalObligationsVnd)
        assertEquals(listOf("Minh","Huy","Lan","Vy","Minh"), result.lines.map { it.personName })
        assertTrue(result.lines.all { it.role == OBLIGATION })
        assertEquals("trà sữa", result.lines.last().description)
    }

    @Test fun moneyFormats() {
        val result = parser.parse("Minh 45k; Vy 45K\nLan 45.000đ, Minh 45,000 VND. Huy 45000; Anh 1.5tr, Hà 1,5 triệu")
        assertEquals(List(5) { 45000L } + listOf(1500000L,1500000L),result.lines.map { it.amountVnd })
        assertNull(parser.parse("Lan 9223372036854775808").lines.single().amountVnd)
    }

    @Test fun roles() {
        val result = parser.parse("Minh ăn 45k, trà 30k, đã gửi 20k, còn 55k.")
        assertEquals(listOf(OBLIGATION, OBLIGATION, PAYMENT_CLAIM, REMAINING_CHECK), result.lines.map { it.role })
        assertTrue(result.lines.all { it.personName == "Minh" })
        assertEquals(75000L,result.totalObligationsVnd)
        assertEquals(20000L,result.totalClaimedPaymentsVnd)
        assertTrue(result.lines[2].needsReview)
        assertEquals(0L,result.lines.last().discrepancyVnd)
        val wrong = parser.parse("Minh ăn 45k, trà 30k, đã gửi 20k, còn 45k.").lines.last()
        assertEquals(10000L, wrong.discrepancyVnd)
        assertTrue(wrong.needsReview)
    }

    @Test fun quantity() {
        for (clause in listOf("2 ly 30k/ly","2 cái 30k/cái","2 suất 30k/suất","30k x 2"))
            assertEquals(60000L, parser.parse(clause).totalObligationsVnd)
        val row = parser.parse("2 ly 30k").lines.single()
        assertEquals(QuantityAmbiguity(2,30000,60000,30000),row.quantityAmbiguity)
        assertEquals(AMBIGUOUS_QUANTITY,row.role)
        assertNull(row.amountVnd)
        assertTrue(row.needsReview)
    }

    @Test fun relations() {
        for (word in listOf("giống","như","bằng")) {
            val row = parser.parse("Lan 50k, Huy $word Lan.").lines.last()
            assertNull(row.amountVnd)
            assertEquals(UNRESOLVED_RELATION, row.role)
            assertTrue(row.needsReview)
        }
    }

    @Test fun knownAndAmbiguousNames() {
        val people = listOf(Person("1","Hà", createdAtMillis = 0), Person("2","Nguyễn Hà",listOf("Hà"),0))
        val rows = parser.parse("Nguyễn Hà 30k, Hà 20k",people).lines
        assertEquals("2",rows.first().matchedPersonId)
        assertEquals("Hà", rows.last().personName)
        assertEquals(listOf("1","2"),rows.last().ambiguousPersonIds)
        assertNull(rows.last().matchedPersonId)
        assertTrue(rows.last().needsReview)
    }

    @Test fun thousandWordsAndBareNumbers() {
        for (clause in listOf("Minh 50 nghìn", "Minh 50 ngàn", "Minh 50 nghin", "Minh 50 ngan"))
            assertEquals(clause, 50000L, parser.parse(clause).lines.single().amountVnd)
        val bare = parser.parse("Huy 50").lines.single()
        assertNull(bare.amountVnd)
        assertTrue(bare.needsReview)
    }

    @Test fun paymentClaimsAreNotDebts() {
        for (clause in listOf("Minh da chuyen 20k", "Minh đã ck 20k", "Minh da ck 20k")) {
            val result = parser.parse(clause)
            assertEquals(clause, PAYMENT_CLAIM, result.lines.single().role)
            assertEquals(clause, 0L, result.totalObligationsVnd)
        }
    }

    @Test fun unsavedLowercaseNameIsNotGivenToPreviousPerson() {
        val (first, second) = parser.parse("Minh 45k, lan 50k").lines
        assertEquals("Minh", first.personName)
        assertNull(second.personName)
        assertTrue(second.needsReview)
        val items = parser.parse("Minh cơm 45k, trà sữa 30k").lines
        assertTrue(items.all { it.personName == "Minh" && !it.needsReview })
    }

    @Test fun versionGuard() {
        val row = parser.parse("Huy 50k").lines.single()
        val guard = DraftVersionGuard(listOf(row))
        assertTrue(guard.userEdit(row.id, 45000L))
        assertFalse(guard.applySuggestionIfFresh(row.id, 0, 50000, "Bằng Lan"))
        assertEquals(45000L, guard.snapshot().single().amountVnd)
        assertTrue(guard.applySuggestionIfFresh(row.id, 1, 40000, "Bằng Lan"))
        assertEquals(2L, guard.snapshot().single().rowVersion)
    }
}
