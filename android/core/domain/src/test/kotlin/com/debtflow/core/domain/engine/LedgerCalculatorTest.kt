package com.debtflow.core.domain.engine

import com.debtflow.core.domain.model.*
import com.debtflow.core.domain.model.PersonLedgerState.*
import org.junit.Assert.*
import org.junit.Test

class LedgerCalculatorTest {
    private fun summary(extra: List<Allocation> = emptyList(), payments: List<Payment> = transfers,
                        items: List<Obligation> = food) =
        LedgerCalculator().calculate(session, friends, items, payments, links + extra)

    @Test fun thanhFlow() {
        val huy = paid("Thanh", "3", 50000)
        val lan = paid("Thanh", "4", 50000)
        val before = summary()
        assertEquals(215000L, before.totalObligationsVnd)
        assertEquals(105000L, before.allocatedTotalVnd)
        assertEquals(50000L, before.pendingScopeUnallocatedVnd)
        assertEquals(60000L, before.groupRemainingVnd)
        assertEquals(listOf(SETTLED, AMBIGUOUS_PENDING, AMBIGUOUS_PENDING, OWING), before.personSummaries.map { it.state })
        assertEquals(listOf("Vy"), before.personSummaries.filter { it.canRemindIndividually }.map { it.person.id })
        val reversed = huy.copy(status = AllocationStatus.REVERSED)
        val first = summary(listOf(huy))
        val second = summary(listOf(reversed, lan))
        assertEquals(60000L, first.groupRemainingVnd)
        assertEquals(60000L, second.groupRemainingVnd)
        assertEquals(listOf(0L,0L,50000L,10000L), first.personSummaries.map { it.remainingVnd })
        assertEquals(listOf(0L,50000L,0L,10000L), second.personSummaries.map { it.remainingVnd })
        assertEquals(before, summary(listOf(reversed, lan.copy(status = AllocationStatus.REVERSED))))
    }

    @Test fun surplus() {
        for (payment in listOf(transfers.first().copy(amountVnd = 85000),
            transfers.first().copy(amountVnd = 85000, assignedPersonId = "Minh", isOverpaymentSurplus = true))) {
            val result = summary(payments = listOf(payment, transfers[1]))
            assertEquals(110000L, result.groupRemainingVnd)
            assertEquals(10000L, result.overpaymentSurplusVnd)
            assertEquals(10000L, result.personSummaries.first().surplusVnd)
            assertEquals(OVERPAID_SURPLUS, result.personSummaries.first().state)
        }
    }

    @Test fun ignoresVoidsAndReversed() {
        val reversed = paid("Thanh", "4", 50000).copy(status = AllocationStatus.REVERSED)
        assertEquals(summary(), summary(listOf(reversed), items = food + item("void", "Vy", 10000).copy(isVoided = true)))
    }

    @Test fun ambiguousItems() {
        val result = LedgerCalculator().calculate(session, friends, food + item("6","Minh",75000,"Vé"),
            transfers.take(1), emptyList())
        assertEquals(AMBIGUOUS_PENDING, result.personSummaries.first().state)
        assertFalse(result.personSummaries.first().canRemindIndividually)
    }

    @Test fun settledSendersExtraNeverOffsetsOthers() {
        val result = summary(payments = transfers.take(2) + payment("Minh", 75000).copy(id = "again"))
        assertEquals(110000L, result.groupRemainingVnd)
        assertEquals(75000L, result.overpaymentSurplusVnd)
        assertEquals(listOf("again"), result.unassignedInScopePayments.map { it.id })
        assertFalse(result.personSummaries.single { it.person.id == "Huy" }.canRemindIndividually)
    }

    @Test fun unknownMoneyIsCappedByOpenDebt() {
        val result = summary(payments = transfers.take(2) + payment("Lạ", 1000000))
        assertEquals(0L, result.groupRemainingVnd)
        assertEquals(110000L, result.pendingScopeUnallocatedVnd)
        assertEquals(890000L, result.overpaymentSurplusVnd)
        assertTrue(result.personSummaries.none { it.canRemindIndividually })
    }

    @Test fun leftoverStaysPendingWhileOwnerStillOwes() {
        val result = LedgerCalculator().calculate(session, friends, food, transfers.take(2), links.filter { it.obligationId != "2" })
        val minh = result.personSummaries.first()
        assertEquals(30000L, minh.remainingVnd)
        assertEquals(0L, minh.surplusVnd)
        assertEquals(AMBIGUOUS_PENDING, minh.state)
        assertEquals(110000L, result.groupRemainingVnd)
    }
}
