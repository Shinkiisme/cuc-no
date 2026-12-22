package com.debtflow.app.ui.create

import com.debtflow.core.domain.engine.BillSplitter
import com.debtflow.core.domain.model.BillCharge
import com.debtflow.core.domain.model.BillDraft
import com.debtflow.core.domain.model.BillItem
import com.debtflow.core.domain.model.MoneyVnd
import com.debtflow.core.domain.model.SplitAllocationLine
import com.debtflow.core.domain.model.SplitParticipant
import java.io.Serializable

/** A bill being shared out: who had each item, by item id. */
data class BillState(
    val bill: BillDraft,
    val eaters: List<String> = emptyList(),
    val owners: Map<String, List<String>> = emptyMap(),
    val chargesEqually: Boolean = false
) : Serializable {
    val left get() = bill.items.filter { owners[it.id].isNullOrEmpty() }
    val total get() = MoneyVnd.safeSumVnd(bill.items.map { it.amountVnd } + bill.charges.map { it.amountVnd })
    /** How far the lines are from what the bill says; null when it says nothing. */
    val offBy get() = bill.statedTotalVnd?.let { MoneyVnd.safeSubVnd(total, it) }

    /** What the others owe if the bill is right. Lines that are off stay off after the move, so a dish the photo missed cannot be saved unnoticed. */
    fun due(lines: List<SplitAllocationLine>, payer: String) =
        (lines.filterNot { it.displayName.equals(payer, true) }.sumOf { it.amountVnd } - (offBy ?: 0L)).coerceAtLeast(0L)

    fun toggle(itemId: String, who: List<String>): BillState {
        val now = owners[itemId].orEmpty()
        val next = if (now.containsAll(who)) now - who.toSet() else now + (who - now.toSet())
        return copy(owners = owners + (itemId to next))
    }

    fun withEater(name: String): BillState = if (eaters.any { it.equals(name, true) }) this else copy(eaters = eaters + name)
    fun withoutEater(name: String) = copy(eaters = eaters - name, owners = owners.mapValues { (_, who) -> who - name })
    fun edit(item: BillItem) = copy(bill = bill.copy(items = if (bill.items.any { it.id == item.id }) bill.items.map { if (it.id == item.id) item else it } else bill.items + item))
    fun edit(charge: BillCharge) = copy(bill = bill.copy(charges = if (bill.charges.any { it.id == charge.id }) bill.charges.map { if (it.id == charge.id) charge else it } else bill.charges + charge))
    fun remove(id: String) = copy(bill = bill.copy(items = bill.items.filterNot { it.id == id }, charges = bill.charges.filterNot { it.id == id }), owners = owners - id)

    /** Turns "4 iced teas" into four rows, for when somebody had two of them. */
    fun apart(item: BillItem): BillState {
        val n = item.quantity
        val parts = List(n) { i -> item.copy(id = "${item.id}/$i", quantity = 1, amountVnd = item.amountVnd / n + if (i < item.amountVnd % n) 1 else 0) }
        return copy(bill = bill.copy(items = bill.items.flatMap { if (it.id == item.id) parts else listOf(it) }),
            owners = owners - item.id + parts.associate { it.id to owners[item.id].orEmpty() })
    }

    /** Every person's lines. Shipping and discounts only join in once every item has somebody, or the first person would carry them all. */
    fun lines(): List<SplitAllocationLine> {
        val taken = bill.items.filter { !owners[it.id].isNullOrEmpty() }
        if (taken.isEmpty()) return emptyList()
        return BillSplitter().splitBill(bill.copy(items = taken, charges = if (left.isEmpty()) bill.charges else emptyList()),
            owners.mapValues { (_, who) -> who.map { SplitParticipant(it, it) } }, chargesEqually)
    }

    companion object {
        /** People the bill itself names come first, with their own items already theirs. */
        fun of(bill: BillDraft, payer: String, others: List<String>): BillState {
            val named = bill.items.mapNotNull { it.personName }
            val eaters = (listOf(payer) + others + named).map(String::trim).filter(String::isNotEmpty).distinctBy(String::lowercase)
            return BillState(bill, eaters, bill.items.filter { it.personName != null }.associate { item -> item.id to listOf(eaters.first { it.equals(item.personName!!.trim(), true) }) })
        }
    }
}
