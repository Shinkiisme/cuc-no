package com.cucno.core.domain.engine

import com.cucno.core.domain.model.*
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class GroupCalculatorTest {
    private val me = Person(ME, ME_NAME, createdAtMillis = 0)
    private val all = friends + me
    private fun spend(what: String, by: String?, amount: Long, to: List<String>, time: Long) = to.mapIndexed { i, who ->
        Obligation("$what$i", "s", who, what, amount / to.size, time, creditorId = by)
    }
    private val everyone = all.map { it.id }
    private val hotel = spend("Khách sạn", null, 1_200_000, listOf("Minh", "Huy", "Lan", "Vy", ME), 1)
    private val dinner = spend("Lẩu", "Lan", 600_000, listOf("Minh", "Huy", "Lan", "Vy", ME), 2)
    private fun sent(from: String, to: String, amount: Long, id: String = "$from-$to") = Payment(id, "s", amount, PaymentSource.MANUAL, senderName = from,
        receivedAtMillis = 5, verificationStatus = PaymentVerificationStatus.VERIFIED_IN_SCOPE, assignedPersonId = from, receiverId = to.takeIf { it != ME })
    private fun calculate(items: List<Obligation>, payments: List<Payment> = emptyList(), allocations: List<Allocation> = emptyList()) =
        LedgerCalculator().calculate(session, all, items, payments, allocations)

    @Test fun ownPartOfTheOnlyPayerIsNotADebt() {
        val plain = calculate(food)
        val withOwn = calculate(food + Obligation("own", "s", ME, "Cơm", 45_000, 0))
        assertNull(withOwn.group)
        assertEquals(plain, withOwn)
    }

    @Test fun secondPayerTurnsDishesIntoTransfers() {
        val s = calculate(hotel + dinner)
        val g = s.group!!
        assertEquals(1_800_000, g.totalVnd)
        assertEquals(listOf("Khách sạn", "Lẩu"), g.spends.map { it.title })
        // 360k each; I paid 1.2M and Lan 600k.
        assertEquals(mapOf(ME to 840_000L, "Lan" to 240_000L, "Minh" to -360_000L, "Huy" to -360_000L, "Vy" to -360_000L), g.balances)
        assertEquals(4, g.transfers.size)
        assertEquals(840_000, s.groupRemainingVnd)
        assertEquals(840_000, s.personSummaries.sumOf { it.remainingVnd })
    }

    @Test fun iOweWhoeverPaid() {
        val s = calculate(spend("Lẩu", "Lan", 90_000, listOf("Lan", ME), 1))
        assertEquals(listOf(Transfer(ME, "Lan", 45_000)), s.group!!.transfers)
        assertEquals(0, s.groupRemainingVnd)
        assertTrue(s.personSummaries.isEmpty())
        val paid = calculate(spend("Lẩu", "Lan", 90_000, listOf("Lan", ME), 1), listOf(sent(ME, "Lan", 45_000)))
        assertTrue(paid.group!!.transfers.isEmpty())
        assertEquals(1, paid.group!!.done.size)
    }

    @Test fun tickingOneOffLeavesTheOthersAlone() {
        val plan = calculate(hotel + dinner).group!!.transfers
        for (t in plan) {
            val left = calculate(hotel + dinner, listOf(sent(t.fromId, t.toId, t.amountVnd))).group!!.transfers
            assertEquals(plan - t, left)
        }
        // Somebody who sent something else than planned still ends up even.
        val odd = calculate(hotel + dinner, listOf(sent("Minh", ME, 100_000))).group!!
        assertEquals(260_000, odd.transfers.filter { it.fromId == "Minh" }.sumOf { it.amountVnd })
        assertEquals(odd.balances.filterValues { it > 0 }, odd.transfers.groupBy { it.toId }.mapValues { (_, l) -> l.sumOf { it.amountVnd } })
    }

    @Test fun moneyTakenForDishesStillCounts() {
        val s = calculate(hotel + dinner, listOf(payment("Minh", 240_000)), listOf(paid("Minh", "Khách sạn0", 240_000)))
        assertEquals(-120_000L, s.group!!.balances["Minh"])
        // A stranger's money stops reminders until somebody says whose it is.
        val odd = calculate(hotel + dinner, listOf(payment("Thanh", 50_000)))
        assertEquals("Thanh", odd.unassignedInScopePayments.single().id)
        assertTrue(odd.personSummaries.isNotEmpty() && odd.personSummaries.none { it.canRemindIndividually })
    }

    @Test fun fewestTransfersAreEvenAndFew() {
        assertTrue(fewestTransfers(mapOf("a" to 0L)).isEmpty())
        // Two pairs that cancel out; paying the biggest first would take three.
        assertEquals(3, fewestTransfers(mapOf("a" to -5L, "b" to -4L, "c" to 5L, "d" to 3L, "e" to 1L)).size)
        val dice = Random(7)
        repeat(300) {
            val n = 2 + dice.nextInt(if (it < 280) 8 else 20)
            val books = (0 until n).associate { "p$it" to dice.nextLong(-9, 10) * 10_000 }.toMutableMap()
            books["p0"] = books.getValue("p0") - books.values.sum()
            val moves = fewestTransfers(books)
            val end = books.toMutableMap()
            moves.forEach { t ->
                assertTrue(t.amountVnd > 0 && t.fromId != t.toId)
                end[t.fromId] = end.getValue(t.fromId) + t.amountVnd
                end[t.toId] = end.getValue(t.toId) - t.amountVnd
            }
            assertTrue(end.values.all { it == 0L })
            assertTrue(moves.size <= maxOf(0, books.count { it.value != 0L } - 1))
        }
    }

    @Test fun recapNamesTheMonth() {
        val hour = 3_600_000L
        fun order(items: List<Obligation>, payments: List<Payment>, links: List<Allocation>) = RecapOrder(calculate(items, payments, links), items, payments, links)
        // Vy paid 30k of 40k within a millisecond, Minh everything; Huy and Lan nothing.
        val plain = order(food, transfers, links)
        val group = order(hotel + dinner, listOf(sent("Huy", ME, 360_000).copy(receivedAtMillis = 3 * hour)), emptyList())
        val r = monthRecap(listOf(plain, group), 10 * hour)!!
        assertEquals(2, r.orders)
        assertEquals(RecapPerson(friends[0], 435_000, 2), r.biggest)
        assertEquals("Minh", r.fastest!!.person.id)
        assertEquals(10 * hour, r.slowest!!.millis)
        assertNull(monthRecap(listOf(order(emptyList(), emptyList(), emptyList())), hour))
    }
}
