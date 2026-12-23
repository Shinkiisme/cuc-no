package com.cucno.core.domain.engine

import com.cucno.core.domain.model.*
import com.cucno.core.domain.model.MoneyVnd.safeAddVnd
import com.cucno.core.domain.model.MoneyVnd.safeSubVnd
import com.cucno.core.domain.model.MoneyVnd.safeSumVnd
import com.cucno.core.domain.model.PersonLedgerState.*

class LedgerCalculator {
    fun calculate(
        session: CollectionSession, people: List<Person>, obligations: List<Obligation>,
        payments: List<Payment>, allocations: List<Allocation>
    ): SessionLedgerSummary {
        val shares = obligations.filter { it.sessionId == session.id && !it.isVoided }
        if (shares.any { it.payerId != ME }) return GroupCalculator().calculate(session, people, shares, payments, allocations)
        val others = people.filter { it.id != ME }
        val items = shares.filterNot { it.isOwnShare }.associateBy { it.id }
        val incoming = payments.filter { it.sessionId == session.id && it.toId == ME && it.assignedPersonId != ME }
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
        var unknownCredit = 0L
        fun owner(payment: Payment) = byPayment[payment.id]?.firstOrNull()?.let { items.getValue(it.obligationId).personId }
            ?: payment.assignedPersonId ?: others.singleOrNull { it.matchesSender(payment.senderName) }?.id
        // Known owners claim their own debt first; unknown money can only cover what is still open after that.
        for (payment in verified.values.sortedBy { owner(it) == null }) {
            val links = byPayment[payment.id].orEmpty()
            val rest = safeSubVnd(payment.amountVnd, safeSumVnd(links.map { it.amountVnd }))
            if (rest <= 0) continue
            val owner = owner(payment)
            // Leftover beyond the owner's open debt is surplus and never offsets someone else's debt.
            val credit = when {
                payment.isOverpaymentSurplus -> 0L
                owner == null -> minOf(rest, safeSubVnd(safeSumVnd(capacity.values), unknownCredit))
                else -> minOf(rest, capacity[owner] ?: 0)
            }
            surplus[owner] = safeAddVnd(surplus[owner] ?: 0, safeSubVnd(rest, credit))
            val undecided = !payment.isOverpaymentSurplus && links.isEmpty() && payment.assignedPersonId == null
            if (credit == 0L && !undecided) continue
            awaiting = safeAddVnd(awaiting, credit)
            pending += payment
            if (owner == null) unknownCredit = safeAddVnd(unknownCredit, credit)
            else if (credit > 0) {
                blocked += owner
                capacity[owner] = safeSubVnd(capacity.getValue(owner), credit)
            }
            // Until the user decides, this money may still be for anyone it could cover: do not remind them.
            if (undecided) {
                val possible = open.filterValues { it >= rest }.keys
                blocked += possible.ifEmpty { open.filterValues { it > 0 }.keys }
                blocked += others.filter { it.matchesSender(payment.senderName) }.map { it.id }
            }
        }
        val summaries = others.filter { it.id in byPerson || (surplus[it.id] ?: 0) > 0 }.map { person ->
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
                AMBIGUOUS_PENDING -> "Có tiền chưa rõ của ai. Xem xong hãy nhắc."
                SETTLED, OVERPAID_SURPLUS -> "Trả đủ rồi."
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
