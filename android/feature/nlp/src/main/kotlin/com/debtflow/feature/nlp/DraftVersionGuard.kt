package com.debtflow.feature.nlp

import com.debtflow.core.domain.model.ParsedDraftLine
import com.debtflow.core.domain.model.TextLineRole

class DraftVersionGuard(lines: List<ParsedDraftLine>) {
    private val rows = lines.associateBy { it.id }.toMutableMap()

    @Synchronized fun snapshot() = rows.values.toList()

    @Synchronized fun userEdit(lineId: String, amountVnd: Long?) =
        userEdit(lineId) { it.copy(amountVnd = amountVnd) }

    @Synchronized fun userEdit(lineId: String, edit: (ParsedDraftLine) -> ParsedDraftLine): Boolean {
        val row = rows[lineId] ?: return false
        rows[lineId] = edit(row).copy(id = lineId, rowVersion = Math.incrementExact(row.rowVersion))
        return true
    }

    @Synchronized fun applySuggestionIfFresh(
        lineId: String, expectedRowVersion: Long, suggestedAmountVnd: Long, reason: String
    ): Boolean {
        if (rows[lineId]?.rowVersion != expectedRowVersion || suggestedAmountVnd <= 0) return false
        return userEdit(lineId) {
            it.copy(amountVnd = suggestedAmountVnd, needsReview = true, reviewReason = reason,
                role = if (it.role == TextLineRole.UNRESOLVED_RELATION) TextLineRole.OBLIGATION else it.role)
        }
    }
}
