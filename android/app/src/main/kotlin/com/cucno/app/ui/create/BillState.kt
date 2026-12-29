package com.cucno.app.ui.create

import com.cucno.core.domain.engine.BillSplitter
import com.cucno.core.domain.model.BillCharge
import com.cucno.core.domain.model.BillDraft
import com.cucno.core.domain.model.BillItem
import com.cucno.core.domain.model.MoneyVnd
import com.cucno.core.domain.model.SplitAllocationLine
import com.cucno.core.domain.model.SplitParticipant
import java.io.Serializable

/**
 * A bill being shared out: who had each item, by item id. A name stands there once for every portion that person had, so two people
 * with the same dish pay for one bowl each. A price is only split when more people had the dish than there are portions of it.
 */
data class BillState(
    val bill: BillDraft,
    val eaters: List<String> = emptyList(),
    val owners: Map<String, List<String>> = emptyMap(),
    val chargesEqually: Boolean = false,
    /** Items the whole table had out of the middle, however many portions there were. Whoever joins later had them too. */
    val shared: Set<String> = emptySet()
) : Serializable {
    /** Items with portions nobody has taken yet. */
    val left get() = bill.items.filter { free(it) > 0 }
    val total get() = MoneyVnd.safeSumVnd(bill.items.map { it.amountVnd } + bill.charges.map { it.amountVnd })
    /** How far the lines are from what the bill says; null when it says nothing. */
    val offBy get() = bill.statedTotalVnd?.let { MoneyVnd.safeSubVnd(total, it) }

    /** What the bill comes to if it is right. Lines that are off stay off after the move, so a dish the photo missed cannot be saved unnoticed. */
    fun whole(lines: List<SplitAllocationLine>) = (lines.sumOf { it.amountVnd } - (offBy ?: 0L)).coerceAtLeast(0L)

    fun had(itemId: String, name: String) = owners[itemId].orEmpty().count { it == name }

    /** Portions of [item] still waiting for somebody. */
    fun free(item: BillItem): Int {
        val taken = owners[item.id].orEmpty().size
        return if (taken > 0 && item.id in shared) 0 else (item.quantity.coerceAtLeast(1) - taken).coerceAtLeast(0)
    }

    fun give(itemId: String, who: String, portions: Int = 1) = withEater(who).let { s ->
        s.copy(owners = s.owners + (itemId to s.owners[itemId].orEmpty() + List(portions) { s.eaters.first { it.equals(who, true) } }))
    }

    /** A portion for [who], or everything they had of it back. */
    fun toggle(itemId: String, who: String) =
        if (had(itemId, who) == 0) give(itemId, who)
        else owners[itemId].orEmpty().filter { it != who }.let { rest -> copy(owners = owners + (itemId to rest), shared = if (rest.isEmpty()) shared - itemId else shared) }

    fun toggleAll(itemId: String) =
        if (itemId in shared) copy(owners = owners - itemId, shared = shared - itemId)
        else copy(owners = owners + (itemId to eaters), shared = shared + itemId)

    /** Whoever had a dish carries the portions of it nobody took. */
    fun shareRest() = copy(bill = bill.copy(items = bill.items.map { item -> owners[item.id].orEmpty().size.let { if (it > 0 && free(item) > 0) item.copy(quantity = it) else item } }))

    fun withEater(name: String): BillState = if (eaters.any { it.equals(name, true) }) this
        else copy(eaters = eaters + name, owners = owners.mapValues { (id, who) -> if (id in shared) who + name else who })
    fun withoutEater(name: String): BillState {
        val nextOwners = owners.mapValues { (_, who) -> who.filter { it != name } }
        return copy(eaters = eaters - name, owners = nextOwners, shared = shared.filterNot { nextOwners[it].isNullOrEmpty() }.toSet())
    }
    /** The face taken for [old] was [new] all along. */
    fun instead(old: String, new: String): BillState {
        fun swap(names: List<String>) = names.map { if (it == old) eaters.firstOrNull { e -> e.equals(new, true) } ?: new else it }
        return copy(eaters = swap(eaters).distinct(), owners = owners.mapValues { (id, who) -> swap(who).let { if (id in shared) it.distinct() else it } })
    }
    fun edit(item: BillItem) = copy(bill = bill.copy(items = if (bill.items.any { it.id == item.id }) bill.items.map { if (it.id == item.id) item else it } else bill.items + item))
    fun edit(charge: BillCharge) = copy(bill = bill.copy(charges = if (bill.charges.any { it.id == charge.id }) bill.charges.map { if (it.id == charge.id) charge else it } else bill.charges + charge))
    fun remove(id: String) = copy(bill = bill.copy(items = bill.items.filterNot { it.id == id }, charges = bill.charges.filterNot { it.id == id }), owners = owners - id, shared = shared - id)

    /** Every person's lines. Shipping and discounts only join in once every portion has somebody, or the first person would carry them all. */
    fun lines(): List<SplitAllocationLine> {
        val taken = bill.items.mapNotNull { item ->
            val portions = owners[item.id].orEmpty().size
            when { portions == 0 -> null; free(item) == 0 -> item; else -> item.copy(amountVnd = item.amountVnd / item.quantity * portions) }
        }
        if (taken.isEmpty()) return emptyList()
        return BillSplitter().splitBill(bill.copy(items = taken, charges = if (left.isEmpty()) bill.charges else emptyList()),
            owners.mapValues { (_, who) -> who.map { SplitParticipant(it, it) } }, chargesEqually)
    }

    /** What each person comes to so far. */
    fun shares(): Map<String, Long> = lines().groupBy { it.personId }.mapValues { (_, l) -> MoneyVnd.safeSumVnd(l.map { it.amountVnd }) }

    companion object {
        /** People the bill itself names come first, with their own items already theirs. */
        fun of(bill: BillDraft, payer: String, others: List<String>): BillState {
            val named = bill.items.mapNotNull { it.personName }
            val eaters = (listOf(payer) + others + named).map(String::trim).filter(String::isNotEmpty).distinctBy(String::lowercase)
            return BillState(bill, eaters, bill.items.filter { it.personName != null }.associate { item ->
                item.id to List(item.quantity.coerceAtLeast(1)) { eaters.first { it.equals(item.personName!!.trim(), true) } }
            })
        }
    }
}
