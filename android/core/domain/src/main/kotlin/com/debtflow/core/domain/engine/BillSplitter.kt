package com.debtflow.core.domain.engine

import com.debtflow.core.domain.model.*
import com.debtflow.core.domain.model.SplitComputationResult.ValidationError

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
