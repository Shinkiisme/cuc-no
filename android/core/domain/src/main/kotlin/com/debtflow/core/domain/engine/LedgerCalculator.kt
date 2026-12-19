package com.debtflow.core.domain.engine

import com.debtflow.core.domain.model.*
import com.debtflow.core.domain.model.MoneyVnd.safeAddVnd
import com.debtflow.core.domain.model.MoneyVnd.safeSubVnd
import com.debtflow.core.domain.model.MoneyVnd.safeSumVnd
import com.debtflow.core.domain.model.PersonLedgerState.*

class LedgerCalculator {
    fun calculate(
        session: CollectionSession, people: List<Person>, obligations: List<Obligation>,
        payments: List<Payment>, allocations: List<Allocation>
    ): SessionLedgerSummary {
        val items = obligations.filter { it.sessionId == session.id && !it.isVoided }.associateBy { it.id }
        val incoming = payments.filter { it.sessionId == session.id }
        val verified = incoming.filter { it.verificationStatus == PaymentVerificationStatus.VERIFIED_IN_SCOPE }
            .associateBy { it.id }
        val active = allocations.filter {
            it.status == AllocationStatus.ACTIVE && it.paymentId in verified && it.obligationId in items
        }
        val byPayment = active.groupBy { it.paymentId }
        val byPerson = balances(items.values.toList(), active).groupBy { it.obligation.personId }
        val open = byPerson.mapValues { (_, rows) -> safeSumVnd(rows.map { it.remainingVnd }) }
        val pending = mutableListOf<Payment>()
        val blocked = mutableSetOf<String>()
        val surplus = mutableMapOf<String?, Long>()
        val capacity = open.toMutableMap()
        var awaiting = 0L
        for (payment in verified.values) {
            val links = byPayment[payment.id].orEmpty()
            val rest = safeSubVnd(payment.amountVnd, safeSumVnd(links.map { it.amountVnd }))
            if (rest <= 0) continue
            val owner = links.firstOrNull()?.let { items.getValue(it.obligationId).personId } ?: payment.assignedPersonId
            // After confirmation, any leftover is held separately for the selected person.
            val credit = when {
                payment.isOverpaymentSurplus || links.isNotEmpty() -> 0L
                owner == null -> rest
                else -> minOf(rest, capacity[owner] ?: 0)
            }
            surplus[owner] = safeAddVnd(surplus[owner] ?: 0, safeSubVnd(rest, credit))
            if (credit == 0L) continue
            awaiting = safeAddVnd(awaiting, credit)
            pending += payment
            if (owner != null) {
                blocked += owner
                capacity[owner] = safeSubVnd(capacity.getValue(owner), credit)
            } else {
                val possible = open.filterValues { it >= credit }.keys
                blocked += possible.ifEmpty { open.filterValues { it > 0 }.keys }
                blocked += people.filter { it.matchesSender(payment.senderName) }.map { it.id }
            }
        }
        val summaries = people.filter { it.id in byPerson || (surplus[it.id] ?: 0) > 0 }.map { person ->
            val rows = byPerson[person.id].orEmpty()
            val remaining = open[person.id] ?: 0
            val extra = surplus[person.id] ?: 0
            val state = when {
                remaining == 0L && extra > 0 -> OVERPAID_SURPLUS
                remaining == 0L -> SETTLED
                person.id in blocked -> AMBIGUOUS_PENDING
                else -> OWING
            }
            val reason = when (state) {
                AMBIGUOUS_PENDING -> "Có tiền đã nhận chờ xác nhận người hoặc món, chưa thể nhắc riêng."
                SETTLED, OVERPAID_SURPLUS -> "Đã trả đủ."
                OWING -> null
            }
            PersonBalanceSummary(person, rows, safeSumVnd(rows.map { it.obligation.amountVnd }),
                safeSumVnd(rows.map { it.allocatedVnd }), remaining, extra, state, state == OWING, reason)
        }
        val total = safeSumVnd(items.values.map { it.amountVnd })
        val paid = safeSumVnd(active.map { it.amountVnd })
        return SessionLedgerSummary(session, total, paid, awaiting, safeSumVnd(surplus.values),
            safeSubVnd(safeSubVnd(total, paid), awaiting).coerceAtLeast(0), summaries, pending,
            incoming.filter { it.verificationStatus == PaymentVerificationStatus.PENDING_REVIEW })
    }
}
