package com.debtflow.core.domain.engine

import com.debtflow.core.domain.model.*
import com.debtflow.core.domain.model.SplitComputationResult.*
import org.junit.Assert.*
import org.junit.Test

class BillSplitterTest {
    private val splitter = BillSplitter()
    private val people = listOf(SplitParticipant("p", "Phúc", true), SplitParticipant("m", "Minh"), SplitParticipant("v", "Vy"))
    private val items = food.map { SplitItemInput(it.id, it.personId, it.personId, it.description, it.amountVnd) }

    @Test fun displayOrder() {
        val result = splitter.splitEqual(100000, people) as Valid
        assertEquals(listOf(33334L, 33333L, 33333L), result.lines.map { it.amountVnd })
        assertEquals(66666L, result.collectibleTotalVnd)
        assertEquals(result.lines.drop(1), result.collectibleLines)
    }

    @Test fun invalidInput() {
        for (bad in listOf(emptyList(), people.drop(1), people + people.first().copy(personId = "b")))
            assertTrue(splitter.splitEqual(1, bad) is ValidationError)
        assertTrue(splitter.splitEqual(0, people) is ValidationError)
        assertTrue(splitter.splitCustom(items + items.first().copy(amountVnd = 0), 215000) is ValidationError)
    }

    @Test fun customBothScopes() {
        val friends = splitter.splitCustom(items, 215000, "p") as Valid
        assertEquals(215000L, friends.collectibleTotalVnd)
        assertEquals(2, friends.lines.count { it.personId == "Minh" })
        val all = splitter.splitCustom(items + SplitItemInput("6","p","Phúc","Cơm",50000),
            payerPersonId = "p", expectedGrandTotalVnd = 265000) as Valid
        assertEquals(friends.collectibleLines, all.collectibleLines)
    }

    @Test fun aTotalIsOnlyComparedWhenGiven() {
        assertEquals(215000L, (splitter.splitCustom(items, payerPersonId = "p") as Valid).collectibleTotalVnd)
        assertTrue(splitter.splitCustom(items + items.first().copy(amountVnd = Long.MAX_VALUE)) is ValidationError)
    }

    @Test fun missingTea() {
        assertEquals(-30000L, (splitter.splitCustom(items.filter { it.id != "2" }, 215000) as ValidationError).diffVnd)
    }

    @Test fun overflow() {
        assertTrue(splitter.splitCustom(items + items.first().copy(amountVnd = Long.MAX_VALUE), 1) is ValidationError)
    }

    private val who = people.associateBy { it.personId }
    private fun own(vararg ids: String) = ids.map { who.getValue(it) }
    private fun item(id: String, amount: Long) = BillItem(id, "món $id", 1, amount)

    @Test fun billOddDongRotates() {
        val bill = BillDraft((1..3).map { item("$it", 100) }, emptyList())
        val lines = splitter.splitBill(bill, bill.items.associate { it.id to own("p", "m", "v") })
        assertEquals(listOf(100L, 100L, 100L), who.keys.map { id -> lines.filter { it.personId == id }.sumOf { it.amountVnd } })
        assertEquals(34L, lines.first().amountVnd)
    }

    @Test fun billDiscountAndFees() {
        val bill = BillDraft(listOf(item("a", 60000), item("b", 30000)),
            listOf(BillCharge("s", "Phí ship", 15000), BillCharge("d", "Giảm giá", -9000)))
        val owners = mapOf("a" to own("p"), "b" to own("m"))
        val lines = splitter.splitBill(bill, owners)
        assertEquals(listOf(54000L, 27000L, 10000L, 5000L), lines.map { it.amountVnd })
        assertEquals("Phí ship", lines.last().description)
        assertEquals(listOf(7500L, 7500L), splitter.splitBill(bill, owners, true).takeLast(2).map { it.amountVnd })
    }

    @Test fun billAlwaysAddsUp() {
        val random = java.util.Random(1)
        repeat(2000) {
            val items = (0..random.nextInt(6)).map { item("$it", random.nextInt(100000).toLong()) }
            val fee = random.nextInt(30000).toLong()
            val discount = random.nextInt((items.sumOf { it.amountVnd } + fee + 1).toInt()).toLong()
            val bill = BillDraft(items, listOf(BillCharge("f", "Phí", fee), BillCharge("d", "Giảm", -discount)))
            val owners = items.associate { it.id to people.shuffled(random).take(1 + random.nextInt(3)) }
            val lines = splitter.splitBill(bill, owners, random.nextBoolean())
            assertEquals(items.sumOf { it.amountVnd } + fee - discount, lines.sumOf { it.amountVnd })
            assertTrue(lines.all { it.amountVnd > 0 })
        }
    }

    @Test fun billRejects() {
        val bill = BillDraft(listOf(item("a", 1000)), emptyList())
        assertThrows(IllegalArgumentException::class.java) { splitter.splitBill(bill, emptyMap()) }
        assertThrows(IllegalArgumentException::class.java) {
            splitter.splitBill(bill.copy(charges = listOf(BillCharge("d", "Giảm", -1001))), mapOf("a" to own("p")))
        }
    }
}
