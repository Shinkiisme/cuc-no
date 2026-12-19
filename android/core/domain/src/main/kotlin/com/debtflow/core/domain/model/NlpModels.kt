package com.debtflow.core.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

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
)

data class ParsedDraftLine(
    val id: String,
    val rowVersion: Long = 0L,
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
)

data class TextParseResult(
    val lines: List<ParsedDraftLine>,
    val totalObligationsVnd: Long,
    val totalClaimedPaymentsVnd: Long,
    val hasUnresolvedLines: Boolean
)

data class SanitizedRelationPayload(
    val sanitizedText: String,
    val personCodeToIdOrName: Map<String, String>,
    val amountCodeToVnd: Map<String, Long>
)

@Serializable
data class LlmRelationSuggestion(
    val target: String,
    val relation: String,
    val source: String,
    @SerialName("needs_review")
    val needsReview: Boolean
)
