package com.debtflow.core.domain.model

enum class SplitMode {
    EQUAL,
    CUSTOM_ITEMS
}

data class SplitParticipant(
    val personId: String,
    val displayName: String,
    val isPayer: Boolean = false
)

data class SplitItemInput(
    val id: String,
    val personId: String,
    val personName: String,
    val description: String,
    val amountVnd: Long
)

data class SplitAllocationLine(
    val personId: String,
    val displayName: String,
    val isPayer: Boolean,
    val description: String,
    val amountVnd: Long
)

sealed interface SplitComputationResult {
    data class Valid(
        val lines: List<SplitAllocationLine>,
        val collectibleLines: List<SplitAllocationLine>,
        val grandTotalVnd: Long,
        val collectibleTotalVnd: Long
    ) : SplitComputationResult

    data class ValidationError(
        val reason: String,
        val diffVnd: Long? = null
    ) : SplitComputationResult
}
