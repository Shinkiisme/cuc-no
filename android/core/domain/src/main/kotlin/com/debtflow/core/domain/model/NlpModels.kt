package com.debtflow.core.domain.model

import java.io.Serializable

enum class TextLineRole {
    OBLIGATION,
    PAYMENT_CLAIM,
    REMAINING_CHECK,
    AMBIGUOUS_QUANTITY,
    UNRESOLVED_RELATION
}

data class QuantityAmbiguity(
    val quantity: Int,
    val rawAmountVnd: Long,
    val unitTotalVnd: Long,
    val flatTotalVnd: Long
) : Serializable

data class ParsedDraftLine(
    val id: String,
    val rawClause: String,
    val personName: String? = null,
    val matchedPersonId: String? = null,
    val ambiguousPersonIds: List<String> = emptyList(),
    val description: String,
    val amountVnd: Long? = null,
    val role: TextLineRole,
    val needsReview: Boolean,
    val reviewReason: String? = null,
    val discrepancyVnd: Long? = null,
    val quantityAmbiguity: QuantityAmbiguity? = null
) : Serializable

data class TextParseResult(
    val lines: List<ParsedDraftLine>,
    val totalObligationsVnd: Long,
    val totalClaimedPaymentsVnd: Long,
    val hasUnresolvedLines: Boolean
)
