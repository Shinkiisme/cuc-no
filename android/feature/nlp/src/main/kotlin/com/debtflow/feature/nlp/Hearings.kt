package com.debtflow.feature.nlp

import com.debtflow.core.domain.model.ParsedDraftLine
import com.debtflow.core.domain.model.TextParseResult
import com.debtflow.core.domain.model.foldName

/** Spoken words come out a little different each time they are listened to; a line that is not there every time becomes a question. */
fun TextParseResult.checkedBy(others: List<TextParseResult>): TextParseResult {
    fun key(l: ParsedDraftLine) = Triple(l.matchedPersonId ?: l.personName?.let(::foldName), l.amountVnd, l.role)
    val shown = lines.ifEmpty { others.firstOrNull { it.lines.isNotEmpty() }?.lines.orEmpty() }
    val more = others.any { it.lines.size > lines.size } // somebody may be missing
    val checked = shown.map { l ->
        if (!l.needsReview && (more || others.any { o -> o.lines.none { key(it) == key(l) } })) l.copy(needsReview = true, reviewReason = "Nghe chưa rõ, nhìn lại giúp") else l
    }
    return copy(lines = checked, hasUnresolvedLines = checked.any { it.needsReview })
}
