package com.debtflow.core.domain.engine

import com.debtflow.core.domain.model.*
import com.debtflow.core.domain.model.SplitComputationResult.ValidationError
import java.math.BigInteger

class BillSplitter {
    fun splitEqual(grandTotalVnd: Long, participants: List<SplitParticipant>): SplitComputationResult {
        if (grandTotalVnd <= 0 || participants.isEmpty()) return ValidationError("Kiểm tra tổng và người tham gia")
        if (participants.count { it.isPayer } != 1) return ValidationError("Chọn đúng một người ứng")
        if (participants.distinctBy { it.personId }.size != participants.size) return ValidationError("Trùng người tham gia")
        val share = grandTotalVnd / participants.size
        val remainder = grandTotalVnd % participants.size
        val lines = participants.mapIndexed { index, p ->
            SplitAllocationLine(p.personId, p.displayName, p.isPayer, "Chia đều",
                if (index < remainder) MoneyVnd.safeAddVnd(share, 1) else share)
        }
        return totals(lines, grandTotalVnd, null)
    }

    fun splitCustom(
        items: List<SplitItemInput>,
        expectedCollectibleTotalVnd: Long? = null,
        payerPersonId: String? = null,
        expectedGrandTotalVnd: Long? = null
    ): SplitComputationResult {
        if (items.isEmpty() || items.any { it.amountVnd <= 0 }) return ValidationError("Cần món có giá dương")
        if (expectedCollectibleTotalVnd == null && expectedGrandTotalVnd == null)
            return ValidationError("Nhập tổng cần kiểm tra")
        return totals(items.map {
            SplitAllocationLine(it.personId, it.personName, it.personId == payerPersonId, it.description, it.amountVnd)
        }, expectedGrandTotalVnd, expectedCollectibleTotalVnd)
    }

    /**
     * Turns a bill into what each person owes: their items (less their share of any discount), then one line per
     * positive charge. The lines add up to items + charges exactly; 0 đ lines are left out.
     *
     * [owners] maps item id to the people sharing it. Charges cannot be shared out fairly while part of the bill
     * belongs to nobody, so every item needs an owner.
     *
     * @throws IllegalArgumentException when an item has no owner, an item amount is negative, the discount exceeds
     * the whole bill, or there are charges but no items.
     */
    fun splitBill(
        bill: BillDraft,
        owners: Map<String, List<SplitParticipant>>,
        chargesEqually: Boolean = false
    ): List<SplitAllocationLine> {
        val sharers = bill.items.map { item ->
            require(item.amountVnd >= 0) { "Negative item ${item.id}" }
            owners[item.id].orEmpty().distinctBy { it.personId }
                .also { require(it.isNotEmpty()) { "Item ${item.id} has no owner" } }
        }
        val extras = mutableMapOf<String, Int>()
        val shares = bill.items.zip(sharers).flatMap { (item, people) ->
            val parts = apportion(item.amountVnd, List(people.size) { 1L }, people.map { it.personId }, extras)
            people.zip(parts) { person, part -> Share(person, item.name, part) }
        }
        val ordered = shares.map { it.amount }
        val (discounts, fees) = bill.charges.partition { it.amountVnd < 0 }
        val discount = MoneyVnd.safeSubVnd(0, MoneyVnd.safeSumVnd(discounts.map { it.amountVnd }))
        val itemTotal = MoneyVnd.safeSumVnd(ordered)
        val feeTotal = MoneyVnd.safeSumVnd(fees.map { it.amountVnd })
        require(discount <= MoneyVnd.safeAddVnd(itemTotal, feeTotal)) { "Discount exceeds the bill" }
        require(shares.isNotEmpty() || feeTotal == 0L) { "Charges without items" }

        val cuts = apportion(minOf(discount, itemTotal), ordered, shares.map { it.person.personId }, extras)
        val lines = shares.zip(cuts) { share, cut -> share.line(share.description, share.amount - cut) }.toMutableList()

        val people = shares.groupBy { it.person.personId }.values.toList()
        val ids = people.map { it.first().person.personId }
        val spent = people.map { own -> own.sumOf { it.amount } }
        val weights = if (chargesEqually || itemTotal == 0L) List(people.size) { 1L } else spent
        // A discount bigger than the food also eats into the fees.
        val feeCuts = apportion(discount - minOf(discount, itemTotal), fees.map { it.amountVnd }, fees.map { it.id }, mutableMapOf())
        fees.zip(feeCuts).forEach { (fee, cut) ->
            apportion(fee.amountVnd - cut, weights, ids, extras).forEachIndexed { i, part ->
                lines += people[i].first().line(fee.label, part)
            }
        }
        return lines.filter { it.amountVnd != 0L }
    }

    private class Share(val person: SplitParticipant, val description: String, val amount: Long) {
        fun line(label: String, amountVnd: Long) =
            SplitAllocationLine(person.personId, person.displayName, person.isPayer, label, amountVnd)
    }

    /** Splits [total] by [weights]; leftover đồng go to the largest fractions, then to whoever has had the fewest. */
    private fun apportion(total: Long, weights: List<Long>, keys: List<String>, extras: MutableMap<String, Int>): List<Long> {
        if (total == 0L) return List(weights.size) { 0L }
        val sum = BigInteger.valueOf(MoneyVnd.safeSumVnd(weights))
        val exact = weights.map { BigInteger.valueOf(total).multiply(BigInteger.valueOf(it)).divideAndRemainder(sum) }
        val parts = exact.map { it[0].toLong() }.toMutableList()
        val order = weights.indices.sortedWith(
            compareByDescending<Int> { exact[it][1] }.thenBy { extras[keys[it]] ?: 0 }.thenBy { it }
        )
        order.take((total - parts.sum()).toInt()).forEach {
            parts[it]++
            extras.merge(keys[it], 1, Int::plus)
        }
        return parts
    }

    private fun totals(lines: List<SplitAllocationLine>, grand: Long?, collectible: Long?): SplitComputationResult {
        val friends = lines.filterNot { it.isPayer }
        return try {
            val total = MoneyVnd.safeSumVnd(lines.map { it.amountVnd })
            val due = MoneyVnd.safeSumVnd(friends.map { it.amountVnd })
            for ((actual, expected) in listOf(total to grand, due to collectible)) {
                if (expected != null && expected != actual)
                    return ValidationError("Tổng chưa khớp", MoneyVnd.safeSubVnd(actual, expected))
            }
            SplitComputationResult.Valid(lines, friends, total, due)
        } catch (_: ArithmeticException) {
            ValidationError("Số tiền vượt giới hạn")
        }
    }
}
