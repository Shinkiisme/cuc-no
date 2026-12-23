package com.cucno.feature.nlp

import com.cucno.core.domain.model.*
import com.cucno.core.domain.model.TextLineRole.*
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

    @Test fun sharedBillKeepsWhatWasEaten() {
        val result = parser.parse("Phúc trả 240k tiền lẩu, chia đều Minh, Huy, Lan")
        assertEquals("Phúc", result.payerName)
        assertEquals(List(4) { "tiền lẩu" }, result.lines.map { it.description })
        assertEquals("chia đều Minh, Huy, Lan", result.lines.last().rawClause)
        assertEquals("Chia đều", parser.parse("240k chia đều Minh, Huy").lines.last().description)
    }

    @Test fun theWritersOwnShareIsKeptApart() {
        for (me in listOf("Tôi", "mình", "tui")) {
            val r = parser.parse("Lan trả 260k tiền lẩu. $me 45k, Minh 60k, Huy 50k")
            assertEquals(me, "Lan", r.payerName)
            assertEquals(me, 45_000L, r.ownShareVnd)
            assertEquals(me, listOf("Minh", "Huy"), r.lines.filter { it.role == OBLIGATION }.map { it.personName })
        }
        assertEquals(60_000L, parser.parse("Lan trả 240k tiền lẩu, chia đều Minh, Huy, Vy và mình").ownShareVnd)
        // Somebody else paid and is on the list too: three equal parts, one of them nobody's debt.
        for (saved in listOf(emptyList(), listOf("Huy", "Lan").map { Person(it, it, createdAtMillis = 0) }))
            for (text in listOf("chia đều tôi, Huy, Lan", "chia đều Huy, mình, Lan", "chia đều Huy, Lan, tôi", "chia đều cho tôi, Huy và Lan", "chia 3 người: tôi, Huy, Lan", "chia đều Huy, Lan và tôi")) {
                val r = parser.parse("Lan trả 90k tiền lẩu, $text", saved)
                val rows = r.lines.filter { it.role == OBLIGATION }.map { Triple(it.personName, it.amountVnd, it.description) }
                assertEquals(text, listOf(Triple("Huy", 30_000L, "tiền lẩu")), rows)
                assertEquals(text, 30_000L to 30_000L, r.ownShareVnd to r.payerShareVnd)
                assertTrue(text, r.lines.none { it.needsReview })
            }
        val without = parser.parse("Khoa trả 300k tiền ốc, chia đều Khoa, Linh, Phong")
        assertEquals(0L to 100_000L, without.ownShareVnd to without.payerShareVnd)
        assertEquals(0L, parser.parse("Lẩu 600k chia đều Huy, Lan nha, mình trả rồi").ownShareVnd)
        assertEquals(0L, parser.parse("Minh 45k, Huy 50k").ownShareVnd)
    }

    @Test fun aNameThatWentMissingDoesNotShiftTheAmounts() {
        val people = listOf("Huy", "Lan").map { Person(it, it, createdAtMillis = 0) }
        val lines = parser.parse("mi bốn mươi lăm nghìn Huy năm mươi nghìn Lan sáu mươi lăm nghìn", people).lines
        assertEquals(listOf("Mi" to 45000L, "Huy" to 50000L, "Lan" to 65000L), lines.map { it.personName to it.amountVnd })
        assertTrue(lines.first().needsReview && lines.drop(1).none { it.needsReview })
        assertEquals(listOf("Huy" to 50000L, "Lan" to 65000L), parser.parse("50k Huy 65k Lan", people).lines.map { it.personName to it.amountVnd })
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

    @Test fun relationSuggestsTheOnlyClearAmount() {
        for (clause in listOf("Huy giống Lan", "Huy như Lan vậy", "Huy bằng Lan", "Huy cũng giống như lan", "Huy giong Lan")) {
            val row = parser.parse("Lan cơm 50k, $clause.").lines.last()
            assertEquals(clause, 50000L, row.amountVnd)
            assertEquals("cơm", row.description)
            assertEquals(OBLIGATION, row.role)
            assertTrue(row.needsReview)
        }
        // The source may come later, and is matched by saved id-bearing names too.
        val people = listOf(Person("lan", "Lan", createdAtMillis = 0), Person("huy", "Huy", createdAtMillis = 0))
        val first = parser.parse("huy giống lan, lan 50k", people).lines.first()
        assertEquals("huy", first.matchedPersonId)
        assertEquals(50000L, first.amountVnd)
    }

    @Test fun unclearRelationIsLeftToTheUser() {
        for (text in listOf("Lan 50k, Lan trà 30k, Huy giống Lan", "Huy giống Lan", "Huy giống Huy", "Lan 2 ly 30k, Huy giống Lan",
            "Lan đã gửi 50k, Huy giống Lan", "Lan 50k, Huy giống Nam", "Lan 5, Huy giống Lan", "Lan 50k, Huy giống Lan thêm trà 20k")) {
            val row = parser.parse(text).lines.last()
            assertNull(text, row.amountVnd)
            assertEquals(text, UNRESOLVED_RELATION, row.role)
            assertTrue(row.needsReview)
        }
    }

    @Test fun namesFromThePhotoAreRecognised() {
        val row = parser.parse("Minh 45k, nam 50k", otherNames = listOf("Nam")).lines.last()
        assertEquals("Nam", row.personName)
        assertNull(row.matchedPersonId)
        assertFalse(row.needsReview)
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
        assertEquals(50000L, bare.amountVnd)
        assertFalse(bare.needsReview)
    }

    @Test fun paymentClaimsAreNotDebts() {
        for (clause in listOf("Minh da chuyen 20k", "Minh đã ck 20k", "Minh da ck 20k")) {
            val result = parser.parse(clause)
            assertEquals(clause, PAYMENT_CLAIM, result.lines.single().role)
            assertEquals(clause, 0L, result.totalObligationsVnd)
        }
    }

    @Test fun unsavedLowercaseNameIsNotGivenToPreviousPerson() {
        assertEquals(listOf("Minh", "Lan"), parser.parse("Minh 45k, lan 50k").lines.map { it.personName })
        val (first, second) = VietnameseTextParser(null).parse("Minh 45k, lan 50k").lines
        assertEquals("Minh", first.personName)
        assertNull(second.personName)
        assertTrue(second.needsReview)
        val items = parser.parse("Minh cơm 45k, trà sữa 30k").lines
        assertTrue(items.all { it.personName == "Minh" && !it.needsReview })
    }

    @Test(timeout = 5000) fun longHostileTextFinishesQuickly() {
        val people = List(50) { Person("$it", "N$it", createdAtMillis = 0) }
        val pieces = listOf("Minh ", "1.", "1,", "9", "một trăm ", "mỗi người 5k ship, ", "N1, ", "N2 45k ", "giống N1, ", "chia đều ", "(", "a ", "a:", "nha:a:", "ck ", "3 vé, mỗi vé 1k, ", "1k, chia đều, ")
        for (piece in pieces) parser.parse(piece.repeat(20000 / piece.length), people)
        parser.parse((0..49).joinToString { "N$it 1k" } + ", mỗi người thêm 1k".repeat(1000), people)
    }

    @Test fun randomTextNeverThrows() {
        val pieces = "Minh|và|45|k|tr|triệu|trăm|chục|rưỡi|mỗi|người|chia|đều|trả|đã|ck|còn|giống|trừ|tổng|x|ly|/|+|=|.|,|:|(|)|✅|\n| |0|999999999999999999|ơi|@|của|STK|h|ă".split("|")
        val random = java.util.Random(1)
        val people = listOf(Person("1", "Minh Anh", createdAtMillis = 0))
        val rules = VietnameseTextParser(null)
        repeat(5000) {
            val text = List(random.nextInt(30)) { pieces[random.nextInt(pieces.size)] + if (random.nextBoolean()) " " else "" }.joinToString("")
            // The model takes far longer than the rules.
            val lines = (if (it < 300) parser else rules).parse(text, people).lines
            assertEquals(text, lines.size, lines.map { it.id }.distinct().size)
            assertTrue(text, lines.all { it.rawClause in text })
        }
    }
}
