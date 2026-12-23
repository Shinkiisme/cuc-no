package com.cucno.core.domain.engine

import com.cucno.core.domain.model.*
import com.cucno.core.domain.model.MoneyVnd.safeAddVnd
import com.cucno.core.domain.model.MoneyVnd.safeSubVnd
import com.cucno.core.domain.model.MoneyVnd.safeSumVnd

/** What was bought, one entry per time something was added to the order. */
fun spendsOf(session: CollectionSession, obligations: List<Obligation>): List<Spend> =
    obligations.filterNot { it.isVoided }.groupBy { it.createdAtMillis to it.payerId }.values.map { rows ->
        val title = rows.map { it.description }.distinct().singleOrNull()?.takeIf { it !in Unnamed } ?: session.title
        Spend(title, rows.first().payerId, safeSumVnd(rows.map { it.amountVnd }), rows)
    }.sortedBy { it.createdAtMillis }

private val Unnamed = setOf("Chia đều", "Khoản nợ")

internal class GroupCalculator {
    fun calculate(
        session: CollectionSession, people: List<Person>, shares: List<Obligation>, payments: List<Payment>, allocations: List<Allocation>
    ): SessionLedgerSummary {
        val spends = spendsOf(session, shares)
        val owed = LinkedHashMap<String, Long>()
        fun move(from: String, to: String, amount: Long, books: MutableMap<String, Long>) {
            books[from] = safeAddVnd(books[from] ?: 0, amount)
            books[to] = safeSubVnd(books[to] ?: 0, amount)
        }
        // Paying for somebody and sending them money are the same thing here.
        shares.filterNot { it.isOwnShare }.forEach { move(it.payerId, it.personId, it.amountVnd, owed) }

        val debtor = shares.associate { it.id to it.personId }
        val own = payments.filter { it.sessionId == session.id }
        val links = allocations.filter { it.status == AllocationStatus.ACTIVE && it.obligationId in debtor }.groupBy { it.paymentId }
        val done = mutableListOf<DoneTransfer>()
        val unknown = mutableListOf<Payment>()
        for (p in own.filter { it.verificationStatus == PaymentVerificationStatus.VERIFIED_IN_SCOPE }) {
            // Money taken for single dishes before somebody else paid for something still counts for whoever had them.
            val parts = links[p.id].orEmpty().groupBy { debtor.getValue(it.obligationId) }.mapValues { (_, l) -> safeSumVnd(l.map { it.amountVnd }) }.toMutableMap()
            val rest = safeSubVnd(p.amountVnd, safeSumVnd(parts.values))
            if (rest > 0 && !p.isOverpaymentSurplus) {
                val from = p.assignedPersonId ?: parts.keys.firstOrNull() ?: people.singleOrNull { it.id != ME && it.matchesSender(p.senderName) }?.id
                if (from == null) unknown += p else parts[from] = safeAddVnd(parts[from] ?: 0, rest)
            }
            parts.filterKeys { it != p.toId }.forEach { (from, amount) -> done += DoneTransfer(p, from, p.toId, amount) }
        }
        val now = LinkedHashMap(owed)
        done.forEach { move(it.fromId, it.toId, it.amountVnd, now) }
        // Ticking one transfer off must not reshuffle the others, so the first plan stands for as long as everybody follows it.
        val plan = fewestTransfers(owed).toMutableList()
        val left = if (done.all { plan.remove(Transfer(it.fromId, it.toId, it.amountVnd)) }) plan else fewestTransfers(now)

        val toMe = left.filter { it.toId == ME }
        val summaries = people.mapNotNull { person ->
            val amount = toMe.firstOrNull { it.fromId == person.id }?.amountVnd ?: return@mapNotNull null
            PersonBalanceSummary(person, emptyList(), amount, 0, amount, 0,
                if (unknown.isEmpty()) PersonLedgerState.OWING else PersonLedgerState.AMBIGUOUS_PENDING, unknown.isEmpty(),
                if (unknown.isEmpty()) null else "Có tiền chưa rõ của ai. Xem xong hãy nhắc.")
        }
        return SessionLedgerSummary(session, safeSumVnd(spends.map { it.amountVnd }), safeSumVnd(done.filter { it.toId == ME }.map { it.amountVnd }),
            safeSumVnd(unknown.map { it.amountVnd }), 0, safeSumVnd(toMe.map { it.amountVnd }), summaries, unknown,
            own.filter { it.verificationStatus == PaymentVerificationStatus.PENDING_REVIEW },
            GroupLedger(people, spends, now, left, done))
    }
}

private const val ExactUpTo = 14

/**
 * The fewest transfers that bring every balance to zero. People whose balances add up to zero settle among themselves, so the more such
 * groups there are, the fewer transfers are needed; the most groups are found by trying every split.
 * shortcut: above [ExactUpTo] people only equal amounts are paired up first, which can cost a transfer or two more.
 */
fun fewestTransfers(balances: Map<String, Long>): List<Transfer> {
    val open = balances.filterValues { it != 0L }.toList()
    require(safeSumVnd(open.map { it.second }) == 0L) { "Unbalanced" }
    return (if (open.size <= ExactUpTo) evenGroups(open) else pairs(open)).flatMap(::settle)
}

private fun evenGroups(open: List<Pair<String, Long>>): List<List<Pair<String, Long>>> {
    if (open.isEmpty()) return emptyList()
    val full = (1 shl open.size) - 1
    val sum = LongArray(full + 1)
    val best = IntArray(full + 1)
    for (mask in 1..full) {
        val low = Integer.numberOfTrailingZeros(mask)
        sum[mask] = sum[mask and (mask - 1)] + open[low].second
        for (i in open.indices) if (mask and (1 shl i) != 0) best[mask] = maxOf(best[mask], best[mask xor (1 shl i)])
        if (sum[mask] == 0L) best[mask]++
    }
    val groups = mutableListOf<MutableList<Pair<String, Long>>>()
    var mask = full
    while (mask != 0) {
        if (sum[mask] == 0L) groups += mutableListOf<Pair<String, Long>>()
        val rest = best[mask] - if (sum[mask] == 0L) 1 else 0
        val i = open.indices.first { mask and (1 shl it) != 0 && best[mask xor (1 shl it)] == rest }
        groups.last() += open[i]
        mask = mask xor (1 shl i)
    }
    return groups
}

private fun pairs(open: List<Pair<String, Long>>): List<List<Pair<String, Long>>> {
    val rest = open.toMutableList()
    val equal = open.filter { it.second < 0 }.mapNotNull { d ->
        rest.firstOrNull { it.second == -d.second }?.let { c -> rest -= c; rest -= d; listOf(d, c) }
    }
    return equal + listOf(rest)
}

/** The biggest debt goes to whoever is owed most, until nothing is left. */
private fun settle(group: List<Pair<String, Long>>): List<Transfer> {
    val owes = group.filter { it.second < 0 }.sortedBy { it.second }.map { it.first to -it.second }.toMutableList()
    val gets = group.filter { it.second > 0 }.sortedByDescending { it.second }.toMutableList()
    val out = mutableListOf<Transfer>()
    while (owes.isNotEmpty() && gets.isNotEmpty()) {
        val (from, debt) = owes[0]
        val (to, credit) = gets[0]
        val amount = minOf(debt, credit)
        out += Transfer(from, to, amount)
        if (debt == amount) owes.removeAt(0) else owes[0] = from to debt - amount
        if (credit == amount) gets.removeAt(0) else gets[0] = to to credit - amount
    }
    return out
}
