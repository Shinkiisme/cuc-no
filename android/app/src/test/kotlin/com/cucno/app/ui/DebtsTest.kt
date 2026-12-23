package com.cucno.app.ui

import com.cucno.core.domain.engine.LedgerCalculator
import com.cucno.core.domain.model.Banks
import com.cucno.core.domain.model.CollectionSession
import com.cucno.core.domain.model.ME
import com.cucno.core.domain.model.ME_NAME
import com.cucno.core.domain.model.Obligation
import com.cucno.core.domain.model.ParsedDraftLine
import com.cucno.core.domain.model.PayTo
import com.cucno.core.domain.model.Person
import com.cucno.core.domain.model.SessionLedgerSummary
import com.cucno.core.domain.model.TextLineRole
import com.cucno.core.domain.model.TextParseResult
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DebtsTest {
    private val me = Person(ME, ME_NAME, createdAtMillis = 0)
    private val lan = Person("Lan", "Lan", createdAtMillis = 0)
    private val vy = Person("Vy", "Vy", listOf("Béo"), createdAtMillis = 0)
    private val people = listOf(me, lan, vy)

    /** Debts as who owes, how much, and to whom (null is me). */
    private fun order(id: String, at: Long, vararg debts: Triple<String, Long, String?>) = LedgerCalculator().calculate(CollectionSession(id, "Đơn $id", ME_NAME, at), people,
        debts.mapIndexed { i, (who, amount, to) -> Obligation("$id-$i", id, who, "Cơm", amount, at, creditorId = to) }, emptyList(), emptyList())

    @Test fun setsOffWhatTwoPeopleOweEachOtherOldestFirst() {
        val orders = listOf(order("c", 3, Triple("Lan", 40_000L, null)), order("a", 1, Triple("Lan", 10_000L, null)), order("b", 2, Triple(ME, 30_000L, "Lan")))
        val both = bothWays(orders, "Lan")!!
        assertEquals(50_000L, both.theyOweVnd)
        assertEquals(30_000L, both.iOweVnd)
        assertEquals(listOf("Đơn b"), both.iOweIn)
        assertEquals(listOf("a" to 10_000L, "c" to 20_000L, "b" to 30_000L), both.moves.map { it.sessionId to it.amountVnd })
        assertNull(bothWays(orders.take(2), "Lan"))
        assertNull(bothWays(orders, "Vy"))
    }

    @Test fun addsUpWhatEverybodyOwesOverAllOrders() {
        val all = balances(listOf(order("a", 1, Triple("Lan", 150_000L, null), Triple("Vy", 150_000L, null)), order("b", 2, Triple(ME, 50_000L, "Lan"), Triple("Vy", 50_000L, "Lan"))))
        assertEquals(mapOf(ME to 250_000L, "Lan" to -50_000L, "Vy" to -200_000L), all.toMap())
        assertEquals(0L, all.values.sum())
    }

    @Test fun whoeverIsFurthestBehindPaysNext() {
        val orders = listOf(order("a", 1, Triple("Lan", 40_000L, null), Triple("Vy", 90_000L, null)), order("b", 2, Triple(ME, 60_000L, "Lan")))
        assertEquals("Vy", nextPayer(orders, listOf(ME, "Lan", "Vy")))
        assertNull("Lan is ahead and I am even", nextPayer(orders, listOf("Lan")))
        assertNull(nextPayer(emptyList(), listOf(ME, "Lan")))
        assertEquals(-20_000L, owesMe(orders, "Lan"))
        assertEquals(listOf("Vy còn 90.000đ", "Tôi còn 20.000đ", "Hết nợ nhau"), listOf(restWords("Vy", 90_000), restWords("Lan", -20_000), restWords("Lan", 0)))
    }

    @Test fun usualCrowdIsWhoComesMostOften() {
        val both = arrayOf(Triple("Lan", 10_000L, null as String?), Triple("Vy", 10_000L, null))
        fun ids(vararg orders: SessionLedgerSummary) = usualCrowd(orders.toList()).map { it.id }
        assertEquals(listOf("Lan", "Vy"), ids(order("a", 1, *both), order("b", 2, *both), order("c", 3, Triple("Lan", 10_000L, null))))
        assertEquals(listOf("Lan"), ids(order("a", 1, *both), order("c", 3, Triple("Lan", 10_000L, null))))
        assertEquals(emptyList<String>(), ids())
    }

    @Test fun saysWhereAnOrderStands() {
        assertEquals("Còn 40.000đ", orderStatus(order("a", 1, Triple("Lan", 40_000L, null))))
        assertEquals("Tôi trả 30.000đ", orderStatus(order("b", 1, Triple(ME, 30_000L, "Lan"))))
        assertEquals("Xong", orderStatus(order("c", 1, Triple("Vy", 30_000L, "Lan"), Triple("Lan", 30_000L, "Vy"))))
    }

    @Test fun groupMessageHasMyAccountOnlyWhenSomebodySendsMeMoney() {
        val to = PayTo(Banks.first(), "0123456789", "NGUYEN VAN PHUC")
        val text = transferMessage(order("a", 1, Triple("Vy", 90_000L, null), Triple("Vy", 20_000L, "Lan")), to)!!
        assertTrue(text, text.contains("• Vy chuyển tôi 90.000đ") && text.contains("• Vy chuyển Lan 20.000đ") && text.contains("0123456789"))
        assertFalse(transferMessage(order("b", 1, Triple(ME, 30_000L, "Lan")), to)!!.contains("0123456789"))
        assertNull(transferMessage(order("c", 1, Triple("Lan", 40_000L, null)), to))
    }

    private fun line(clause: String, name: String?, id: String? = null, role: TextLineRole = TextLineRole.OBLIGATION) =
        ParsedDraftLine(clause, rawClause = clause, personName = name, matchedPersonId = id, description = "Cơm", amountVnd = 45_000, role = role, needsReview = false)

    @Test fun asksAboutAStrangerOnlyWhenTheOthersAreKnown() {
        val known = line("Lan 45k", "Lan", "Lan")
        val odd = line("Mập 40k", "Mập")
        assertEquals("Mập", nameToAsk(listOf(known, odd), ME_NAME, people, emptyList()))
        assertNull(nameToAsk(listOf(known, odd), ME_NAME, people, listOf("Mập")))
        assertNull(nameToAsk(listOf(known, odd, line("Hà 30k", "Hà")), ME_NAME, people, emptyList()))
        assertNull(nameToAsk(listOf(odd), ME_NAME, people, emptyList()))
        // Who paid decides who everybody owes, so that one is never skipped.
        assertEquals("Sếp", nameToAsk(listOf(odd, line("Hà 30k", "Hà")), "Sếp", people, emptyList()))
    }

    @Test fun showsEverybodyWhoSplitTheBill() {
        val read = TextParseResult(listOf(line("Huy", "Huy")), 45_000, 0, false, payerName = "vy", ownShareVnd = 30_000, payerShareVnd = 30_001)
        assertEquals(listOf(null to "Huy", ME to ME_NAME, vy.id to vy.displayName), withOwnParts(read, people).map { it.matchedPersonId to it.personName })
        assertEquals(listOf(30_000L, 30_001L), withOwnParts(read, people).drop(1).map { it.amountVnd })
        // Somebody new paid, and the message is only about the two of them.
        assertEquals(null to "Sếp", withOwnParts(read.copy(payerName = "Sếp"), people).last().let { it.matchedPersonId to it.personName })
        assertEquals(emptyList<ParsedDraftLine>(), withOwnParts(read.copy(lines = emptyList()), people))
    }

    @Test fun knowsWhatTheMessageCalledSomebody() {
        assertEquals("Béo", heardAs(line("béo 45k cơm", "Vy", "Vy"), vy))
        assertNull(heardAs(line("Vy 45k cơm", "Vy", "Vy"), vy))
    }

    @Test fun datesTheLastOrderByCalendarDay() {
        val hour = 3_600_000L
        assertEquals("Như lúc nãy", againHeading(1 * hour, 23 * hour, ZoneOffset.UTC))
        assertEquals("Như hôm qua", againHeading(23 * hour, 25 * hour, ZoneOffset.UTC))
        assertEquals("Như lần trước", againHeading(1 * hour, 49 * hour, ZoneOffset.UTC))
    }
}
