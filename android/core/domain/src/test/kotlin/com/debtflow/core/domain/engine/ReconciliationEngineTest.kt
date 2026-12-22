package com.debtflow.core.domain.engine

import com.debtflow.core.domain.model.*
import org.junit.Assert.*
import org.junit.Test

class ReconciliationEngineTest {
    private fun find(p: Payment, rows: List<Obligation> = food, active: List<Allocation> = emptyList()) =
        ReconciliationEngine().reconcile(p, friends, rows, active)

    @Test fun combined() {
        val top = find(transfers.first()).candidates.first()
        assertTrue(top.isCombined && top.isExactMatch)
        assertEquals(listOf(45000L,30000L), top.assignments.map { it.amountVnd })
    }

    @Test fun partial() {
        val top = find(transfers[1]).candidates.first()
        assertTrue(top.isPartial)
        assertEquals(AllocationAssignment("5",30000), top.assignments.single())
    }

    @Test fun ambiguousHuyLan() {
        val result = find(transfers.last(), active = links)
        assertTrue(result.isAmbiguous)
        assertEquals(listOf("Huy","Lan"), result.candidates.filter { it.isExactMatch }.map { it.personName })
        assertTrue(result.decisionQuestion!!.contains("Huy hay Lan"))
    }

    @Test fun foodOrMovie() {
        val rows = food + item("6","Minh",75000,"Vé phim",2)
        fun suggest(note: String) = find(transfers.first().copy(note = note), rows)
        assertTrue(suggest("").isAmbiguous)
        assertNotNull(suggest("").decisionQuestion)
        assertTrue(suggest("cơm và trà").candidates.first().isCombined)
        assertFalse(suggest("vé phim").candidates.first().isCombined)
        assertNull(suggest("vé phim").decisionQuestion)
    }

    @Test fun subsetBound() {
        val rows = (1..13).map { item("o$it","Huy",10000,time = it.toLong()) }
        val result = find(transfers.last(), rows)
        assertEquals(298, result.candidates.size)
        assertTrue(result.isTruncated)
        assertEquals(listOf("Huy"), result.truncatedPersonIds)
        assertFalse(result.candidates.any { it.assignments.any { a -> a.obligationId == "o1" } })
    }

    @Test fun surplusAndNoCrossPerson() {
        val choices = find(payment("Huy",100000), food.slice(2..3)).candidates
        assertEquals(2, choices.size)
        assertTrue(choices.all { it.assignments.size == 1 && it.unallocatedRemainderVnd == 50000L })
    }

    @Test fun excludesInvalidPaymentsAndFullAllocations() {
        for (s in PaymentVerificationStatus.entries - PaymentVerificationStatus.VERIFIED_IN_SCOPE)
            assertTrue(find(transfers.first().copy(verificationStatus = s)).candidates.isEmpty())
        assertTrue(find(transfers.first(), active = links).candidates.isEmpty())
    }

    @Test fun referenceAndApprovedAliasConflict() {
        val people = friends.map { if (it.id == "Huy") it.copy(aliases = listOf("Nguyễn Huy")) else it }
        val p = payment("Nguyễn Huy",50000)
        val engine = ReconciliationEngine()
        assertEquals("Huy",engine.reconcile(p,people,food).candidates.first().personId)
        val mismatch = engine.reconcile(p.copy(note = "Mã 4"),people,food)
        assertEquals("Lan",mismatch.candidates.first().personId)
        assertTrue(mismatch.isAmbiguous)
        assertNotNull(mismatch.decisionQuestion)
    }

    @Test fun excessAfterCombinedPayment() {
        val best = find(payment("Minh",80000)).candidates.first()
        assertTrue(best.isCombined)
        assertEquals(5000L,best.unallocatedRemainderVnd)
    }

    @Test fun namesAreFolded() {
        assertEquals("le van thanh", foldName("  Lê \u00a0 VĂN\tThanh "))
        assertEquals("do duc", foldName("Đỗ Đức"))
        assertTrue(sameName("LE VAN THANH", "Lê Văn Thanh"))
        assertFalse(sameName(" ", " "))
        assertFalse(sameName(null, null))
        val people = friends.map { if (it.id == "Huy") it.copy(aliases = listOf("Lê Văn Thanh")) else it }
        val top = ReconciliationEngine().reconcile(payment("LE VAN THANH", 50000), people, food)
        assertEquals("Huy", top.candidates.first().personId)
        assertFalse(top.isAmbiguous)
    }

    @Test fun accentNamesakesAreAsked() {
        val people = listOf("Lan", "Lân").map { Person(it, it, createdAtMillis = 0) }
        fun find(second: Long) = ReconciliationEngine().reconcile(payment("LAN", 50000), people,
            listOf(item("4", "Lan", 50000), item("6", "Lân", second)))
        for (amount in listOf(50000L, 80000L)) {
            val result = find(amount)
            assertTrue(result.isAmbiguous)
            assertTrue(result.decisionQuestion!!.contains("Lan hay Lân"))
        }
        // Still asked when the namesake owes nothing right now.
        val alone = ReconciliationEngine().reconcile(payment("LAN", 50000), people, listOf(item("4", "Lan", 50000)))
        assertTrue(alone.isAmbiguous)
        assertNotNull(alone.decisionQuestion)
    }
}
