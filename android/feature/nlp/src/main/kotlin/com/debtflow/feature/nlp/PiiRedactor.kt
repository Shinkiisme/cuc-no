package com.debtflow.feature.nlp

import com.debtflow.core.domain.model.Person
import com.debtflow.core.domain.model.SanitizedRelationPayload

class PiiRedactor {
    private val sensitive = Regex(
        """@|(?:\d[\s.()-]*){8}|\b(otp|sd|balance|số\s*dư|so\s*du|mã\s*xác\s*thực|[PA]\d+)\b""",
        RegexOption.IGNORE_CASE
    )

    fun redact(text: String, knownPeople: List<Person>): SanitizedRelationPayload? {
        if (sensitive.containsMatchIn(text)) return null
        val names = knownPeople.flatMap { p -> (p.aliases + p.displayName).map { it.trim().lowercase() to p.id } }
            .filter { it.first.isNotBlank() }.groupBy({ it.first }, { it.second })
        if (names.isEmpty()) return null
        val pattern = names.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
        val nameToken = Regex("""(?<![\p{L}\d])($pattern)(?![\p{L}\d])""", RegexOption.IGNORE_CASE)
        val people = mutableMapOf<String, String>()
        val amounts = mutableMapOf<String, Long>()
        val result = StringBuilder()
        var start = 0
        for (match in nameToken.findAll(text)) {
            val id = names[match.value.lowercase()]?.distinct()?.singleOrNull() ?: return null
            val code = people.getOrPut(id) { "P" + (people.size + 1) }
            result.append(text, start, match.range.first).append(code)
            start = match.range.last + 1
        }
        result.append(text, start, text.length)
        val sanitized = moneyToken.replace(result) {
            val value = amount(it) ?: return@replace "!"
            val code = "A" + (amounts.size + 1)
            amounts[code] = value
            code
        }
        return SanitizedRelationPayload(sanitized, people.entries.associate { it.value to it.key }, amounts)
            .takeIf { it.isSafe() }
    }
}

// Re-check at the network boundary even when callers construct the public payload directly.
internal fun SanitizedRelationPayload.isSafe(): Boolean {
    if (sanitizedText.isBlank() || sanitizedText.length > 2048) return false
    val tokens = sanitizedText.split(Regex("""[\s.,;:?]+""")).filter { it.isNotBlank() }
    return tokens.all {
        when {
            it.matches(Regex("P[1-9][0-9]{0,3}")) -> it in personCodeToIdOrName
            it.matches(Regex("A[1-9][0-9]{0,3}")) -> it in amountCodeToVnd
            else -> it in setOf("giống", "như", "bằng", "và", "cũng", "vậy")
        }
    }
}
