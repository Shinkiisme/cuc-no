package com.debtflow.app.ui.create

import com.debtflow.core.domain.model.BillCharge
import com.debtflow.core.domain.model.BillDraft
import com.debtflow.core.domain.model.BillItem
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BillStateTest {
    private val tea = BillItem("tea", "Trà đá", 4, 20_001)
    private val pho = BillItem("pho", "Phở", 1, 60_000, personName = "huy")
    private val bill = BillDraft(listOf(tea, pho), listOf(BillCharge("ship", "Phí giao hàng", 8_000), BillCharge("off", "Giảm giá", -4_000)), 84_001)
    private fun shares(s: BillState) = s.lines().groupBy { it.personId }.mapValues { (_, l) -> l.sumOf { it.amountVnd } }

    @Test fun peopleNamedOnTheBillAlreadyHaveTheirDishes() {
        val s = BillState.of(bill, "Tôi", listOf("Huy", "Lan"))
        assertEquals(listOf("Tôi", "Huy", "Lan"), s.eaters)
        assertEquals(listOf("Huy"), s.owners["pho"])
        assertEquals(listOf(tea), s.left)
        assertEquals(0L, s.offBy)
        assertEquals("fees wait until every dish has somebody", mapOf("Huy" to 60_000L), shares(s))
    }

    @Test fun tappingTwiceTakesTheDishBackAndTheSharesAddUp() {
        val s = BillState.of(bill, "Tôi", listOf("Huy", "Lan"))
        assertTrue(s.toggle("tea", listOf("Lan")).toggle("tea", listOf("Lan")).owners["tea"]!!.isEmpty())
        val all = s.toggle("tea", listOf("Lan")).toggle("tea", s.eaters)
        assertEquals(setOf("Tôi", "Huy", "Lan"), all.owners["tea"]!!.toSet())
        assertEquals(84_001L, shares(all).values.sum())
    }

    @Test fun portionsComeApartWithoutLosingMoneyOrOwners() {
        val s = BillState.of(bill, "Tôi", listOf("Huy", "Lan")).toggle("tea", listOf("Lan")).apart(tea)
        assertEquals(5, s.bill.items.size)
        assertEquals(84_001L, s.total)
        assertTrue(s.left.isEmpty())
        val moved = s.toggle("tea/0", listOf("Lan")).toggle("tea/0", listOf("Tôi"))
        assertEquals(84_001L, shares(moved).values.sum())
    }

    @Test fun aBillThatDoesNotAddUpStillDoesNotAfterTheMove() {
        fun due(stated: Long?) = BillState.of(bill.copy(statedTotalVnd = stated), "Tôi", listOf("Huy")).let { s -> s.toggle("tea", listOf("Huy")).let { it.due(it.lines(), "Tôi") } }
        val huy = due(null)
        assertEquals(huy, due(84_001L))
        assertEquals(huy + 25_000L, due(84_001L + 25_000L))
    }

    @Test fun survivesTheAppBeingClosedByAndroid() {
        val s = BillState.of(bill, "Tôi", listOf("Huy")).toggle("tea", listOf("Huy", "Tôi"))
        val bytes = ByteArrayOutputStream().also { ObjectOutputStream(it).writeObject(s) }.toByteArray()
        assertEquals(s, ObjectInputStream(ByteArrayInputStream(bytes)).readObject())
    }
}
