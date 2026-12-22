package com.debtflow.core.domain.model

data class AllocationAssignment(
    val obligationId: String,
    val amountVnd: Long
)

data class ReconciliationCandidate(
    val id: String,
    val personId: String,
    val personName: String,
    val assignments: List<AllocationAssignment>,
    val totalAllocatedVnd: Long,
    val unallocatedRemainderVnd: Long,
    val evidenceReasons: List<String>,
    val score: Int,
    val isExactMatch: Boolean,
    val isPartial: Boolean,
    val isCombined: Boolean,
    /** The transfer itself points at this person: their name or their code, not only a fitting amount. */
    val knownPayer: Boolean = false
)

data class ReconciliationResult(
    val paymentId: String,
    val candidates: List<ReconciliationCandidate>,
    val isAmbiguous: Boolean,
    val decisionQuestion: String? = null,
    val isTruncated: Boolean = false,
    val truncatedPersonIds: List<String> = emptyList(),
    /** Several people one transfer may clear together, when no single one explains it. */
    val groups: List<ReconciliationCandidate> = emptyList()
)
