package com.cucno.app.ui.create

import com.cucno.core.domain.model.BillCharge
import com.cucno.core.domain.model.BillDraft
import com.cucno.core.domain.model.BillItem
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

    @Test fun peopleNamedOnTheBillAlreadyHaveTheirDishes() {
        val s = BillState.of(bill, "Tôi", listOf("Huy", "Lan"))
        assertEquals(listOf("Tôi", "Huy", "Lan"), s.eaters)
        assertEquals(listOf("Huy"), s.owners["pho"])
        assertEquals(listOf(tea), s.left)
        assertEquals(0L, s.offBy)
        assertEquals("fees wait until every dish has somebody", mapOf("Huy" to 60_000L), s.shares())
    }

    @Test fun tappingTwiceTakesTheDishBackAndTheSharesAddUp() {
        val s = BillState.of(bill, "Tôi", listOf("Huy", "Lan"))
        assertTrue(s.give("tea", "Lan", 3).toggle("tea", "Lan").owners["tea"]!!.isEmpty())
        val all = s.toggle("tea", "Lan").toggleAll("tea")
        assertEquals(setOf("Tôi", "Huy", "Lan"), all.owners["tea"]!!.toSet())
        assertEquals(84_001L, all.shares().values.sum())
        assertEquals(s.left, all.toggleAll("tea").left)
    }

    @Test fun theSameDishForTwoPeopleIsOneBowlEach() {
        val bowls = BillDraft(listOf(BillItem("bun", "Bún bò", 3, 135_000)), emptyList())
        val two = BillState.of(bowls, "Tôi", emptyList()).toggle("bun", "Huy").toggle("bun", "Lan")
        assertEquals(mapOf("Huy" to 45_000L, "Lan" to 45_000L), two.shares())
        assertEquals(1, two.free(bowls.items[0]))
        assertEquals(mapOf("Huy" to 90_000L, "Lan" to 45_000L), two.give("bun", "Huy").shares())
        assertEquals("the bowl nobody owns up to", mapOf("Huy" to 67_500L, "Lan" to 67_500L), two.shareRest().shares())
        assertTrue(two.shareRest().left.isEmpty())
    }

    @Test fun onePotForMorePeopleIsSplit() {
        val pot = BillDraft(listOf(BillItem("lau", "Lẩu", 1, 300_000)), emptyList())
        val s = BillState.of(pot, "Tôi", emptyList()).toggle("lau", "Huy").toggle("lau", "Lan")
        assertEquals(mapOf("Huy" to 150_000L, "Lan" to 150_000L), s.shares())
    }

    @Test fun whoeverComesLaterHadWhatTheWholeTableHad() {
        val rolls = BillDraft(listOf(BillItem("goi", "Gỏi cuốn", 10, 90_000)), emptyList())
        val s = BillState.of(rolls, "Tôi", listOf("Huy")).toggleAll("goi")
        assertTrue(s.left.isEmpty())
        assertEquals(mapOf("Tôi" to 30_000L, "Huy" to 30_000L, "Lan" to 30_000L), s.withEater("Lan").shares())
        assertEquals(mapOf("Tôi" to 45_000L, "Lan" to 45_000L), s.withEater("Lan").toggle("goi", "Huy").shares())
    }

    @Test fun aNamedLineBelongsToThatPersonWhole() {
        val s = BillState.of(BillDraft(listOf(BillItem("tra", "Trà sữa", 2, 80_000, personName = "Vy")), emptyList()), "Tôi", emptyList())
        assertEquals(mapOf("Vy" to 80_000L), s.shares())
        assertTrue(s.left.isEmpty())
    }

    @Test fun aBillThatDoesNotAddUpStillDoesNotAfterTheMove() {
        fun whole(stated: Long?) = BillState.of(bill.copy(statedTotalVnd = stated), "Tôi", listOf("Huy")).give("tea", "Huy", 4).let { it.whole(it.lines()) }
        val all = whole(null)
        assertEquals(all, whole(84_001L))
        assertEquals(all + 25_000L, whole(84_001L + 25_000L))
    }

    @Test fun survivesTheAppBeingClosedByAndroid() {
        val s = BillState.of(bill, "Tôi", listOf("Huy")).toggleAll("tea")
        val bytes = ByteArrayOutputStream().also { ObjectOutputStream(it).writeObject(s) }.toByteArray()
        assertEquals(s, ObjectInputStream(ByteArrayInputStream(bytes)).readObject())
    }
}
