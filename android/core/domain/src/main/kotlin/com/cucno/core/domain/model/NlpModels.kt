package com.cucno.core.domain.model

import java.io.Serializable

enum class TextLineRole {
    OBLIGATION,
    PAYMENT_CLAIM,
    REMAINING_CHECK,
    AMBIGUOUS_QUANTITY,
    UNRESOLVED_RELATION,
    /** What the whole bill came to. Never a debt; only checked against the other lines. */
    BILL_TOTAL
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
    val hasUnresolvedLines: Boolean,
    /** Who the message says paid the bill ("Phúc trả 200k ăn tối"); null when it does not say. */
    val payerName: String? = null,
    /** What the writer had themselves ("mình 45k"); only a debt when somebody else paid. */
    val ownShareVnd: Long = 0L,
    /** The payer's own part of a split bill, which nobody owes. Left at 0 when the message does not tell. */
    val payerShareVnd: Long = 0L
)
