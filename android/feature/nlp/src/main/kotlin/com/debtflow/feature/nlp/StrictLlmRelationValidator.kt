package com.debtflow.feature.nlp

import com.debtflow.core.domain.model.*
import kotlinx.serialization.json.*

data class ValidatedRelation(val suggestion: LlmRelationSuggestion, val amountVnd: Long?)

class StrictLlmRelationValidator {
    private val json = Json { ignoreUnknownKeys = false }

    /** Existing edges use temporary person codes. Even a valid result still requires human approval. */
    fun validate(
        response: String, payload: SanitizedRelationPayload, lines: List<ParsedDraftLine>,
        existingRelations: Map<String, String> = emptyMap()
    ): ValidatedRelation? {
        val suggestion = try {
            val fields = json.parseToJsonElement(response).jsonObject
            if (fields["needs_review"]?.jsonPrimitive?.isString != false) return null
            json.decodeFromString<LlmRelationSuggestion>(response)
        } catch (_: IllegalArgumentException) {
            return null
        }
        if (suggestion.relation !in setOf("same_amount", "unknown")) return null
        val target = payload.personCodeToIdOrName[suggestion.target] ?: return null
        val source = payload.personCodeToIdOrName[suggestion.source] ?: return null
        if (target == source) return null
        val seen = mutableSetOf(suggestion.target)
        var cursor = suggestion.source
        while (true) {
            if (!seen.add(cursor)) return null
            cursor = existingRelations[cursor] ?: break
        }
        val row = lines.singleOrNull {
            (it.matchedPersonId ?: it.personName) == source && it.role == TextLineRole.OBLIGATION &&
                it.amountVnd != null && it.ambiguousPersonIds.isEmpty()
        } ?: return null
        val amount = row.amountVnd ?: return null
        if (amount <= 0 || amount !in payload.amountCodeToVnd.values) return null
        return ValidatedRelation(suggestion, amount.takeIf { suggestion.relation == "same_amount" })
    }
}
