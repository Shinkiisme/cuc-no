package com.cucno.core.domain.engine

import com.cucno.core.domain.model.*

/** Everything the recap needs to know about one order. */
class RecapOrder(val summary: SessionLedgerSummary, val obligations: List<Obligation>, val payments: List<Payment>, val allocations: List<Allocation>)

/** Who owed most, who paid back quickest and who took longest; null when nobody owed anything. The phone's owner is left out: the picture is about the others. */
fun monthRecap(orders: List<RecapOrder>, nowMillis: Long): MonthRecap? {
    class Debt(val person: Person, val amountVnd: Long, val millis: Long?, val open: Boolean)
    val debts = orders.flatMap { order ->
        val start = order.summary.session.createdAtMillis
        val paidAt = order.payments.associate { it.id to (it.occurredAtMillis ?: it.receivedAtMillis) }
        val group = order.summary.group
        val people = (group?.people ?: order.summary.personSummaries.map { it.person }).associateBy { it.id }
        order.obligations.filter { !it.isVoided && !it.isOwnShare && it.personId != ME }.groupBy { it.personId }.mapNotNull { (id, rows) ->
            val ids = rows.map { it.id }
            val open = if (group != null) group.transfers.any { it.fromId == id } else order.summary.personSummaries.any { it.person.id == id && it.remainingVnd > 0 }
            val last = if (group != null) group.done.filter { it.fromId == id }.mapNotNull { paidAt[it.payment.id] }.maxOrNull()
                else order.allocations.filter { it.status == AllocationStatus.ACTIVE && it.obligationId in ids }.mapNotNull { paidAt[it.paymentId] }.maxOrNull()
            // Somebody whose own payments made up for it never had to send anything, so they were neither quick nor slow.
            Debt(people[id] ?: return@mapNotNull null, MoneyVnd.safeSumVnd(rows.map { it.amountVnd }), (if (open) nowMillis else last)?.let { (it - start).coerceAtLeast(0) }, open)
        }
    }
    val biggest = debts.groupBy { it.person.id }.values
        .map { d -> RecapPerson(d[0].person, MoneyVnd.safeSumVnd(d.map { it.amountVnd }), d.size) }.maxByOrNull { it.amountVnd } ?: return null
    fun Debt.toRecap() = RecapPerson(person, amountVnd, millis = millis ?: 0)
    val quick = debts.filter { !it.open && it.millis != null }.minByOrNull { it.millis!! }
    val slow = debts.filter { it.millis != null }.maxByOrNull { it.millis!! }?.takeIf { it !== quick && it.millis != quick?.millis }
    return MonthRecap(orders.size, biggest, quick?.toRecap(), slow?.toRecap())
}
