package com.cucno.core.domain.model

/** The person holding the phone. They are saved like anybody else once they owe something or have a share of their own. */
const val ME = "me"
const val ME_NAME = "Tôi"

/** Who paid for it. */
val Obligation.payerId get() = creditorId ?: ME
/** Whose pocket the money went into. */
val Payment.toId get() = receiverId ?: ME
/** A payer's own part is kept so the bill adds up, but nobody owes it. */
val Obligation.isOwnShare get() = personId == payerId

/** One thing somebody paid for. Older orders do not know what the payer had, so there [amountVnd] is only what the others had. */
data class Spend(val title: String, val payerId: String, val amountVnd: Long, val obligations: List<Obligation>) {
    val createdAtMillis get() = obligations.first().createdAtMillis
    val sharers get() = obligations.map { it.personId }.distinct()
}

data class Transfer(val fromId: String, val toId: String, val amountVnd: Long)

/** Money that has already changed hands. */
data class DoneTransfer(val payment: Payment, val fromId: String, val toId: String, val amountVnd: Long)

/** An order in which somebody other than the phone's owner paid. What counts is who still has to send whom how much, not single dishes. */
data class GroupLedger(
    val people: List<Person>,
    val spends: List<Spend>,
    /** What everybody is owed right now; below zero they owe it. */
    val balances: Map<String, Long>,
    /** The fewest transfers that make it even. */
    val transfers: List<Transfer>,
    val done: List<DoneTransfer>
) {
    val payers get() = spends.map { it.payerId }.distinct()
    val totalVnd get() = MoneyVnd.safeSumVnd(spends.map { it.amountVnd })
    val withMe get() = ME in people.map { it.id }
    fun name(id: String) = if (id == ME) ME_NAME else people.firstOrNull { it.id == id }?.displayName ?: "?"
}

/** One debt settled by the user's word, in one order. */
data class Settlement(val sessionId: String, val fromId: String, val toId: String, val amountVnd: Long)

/** Payments the user ticked off themselves; the ones of one tap share what is before the last colon, so they are undone together. */
const val TICKED = "settled:"
/** The same, but no money moved: two debts were set off against each other. */
const val NETTED = "settled:net-"

data class RecapPerson(val person: Person, val amountVnd: Long, val times: Int = 1, val millis: Long = 0)

/** A month in the group's life. */
data class MonthRecap(val orders: Int, val biggest: RecapPerson, val fastest: RecapPerson?, val slowest: RecapPerson?)
