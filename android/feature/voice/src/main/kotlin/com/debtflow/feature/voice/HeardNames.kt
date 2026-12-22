package com.debtflow.feature.voice

import com.debtflow.core.domain.model.foldName

// Words that belong to amounts: "năm" sounds like "Nam", and swapping it would change the money.
private val numberWords = ("không một mốt hai ba bốn tư năm lăm nhăm sáu bảy bẩy tám chín mười mươi chục trăm nghìn ngàn triệu tỷ củ rưỡi linh lẻ " +
    "đồng k").split(" ").toSet()

/** How a name sounds with the tone ignored; i and y are the same sound, and so are d and gi. */
private fun sound(word: String) = foldName(word).replace('y', 'i').replace("gi", "d")

/**
 * What was heard, in lower case with saved names put back: "VÌ TRÀ SỮA BA MƯƠI NGHÌN" with Vy saved is "Vy trà sữa ba mươi nghìn".
 * A word that only sounds like a name is taken as one where a person is expected: at the start or right after an amount.
 */
fun putNamesBack(heard: String, names: List<String>): String {
    val words = heard.lowercase().split(' ').filter(String::isNotEmpty)
    val known = names.map { it.trim() }.filter(String::isNotEmpty).distinct().map { it to it.lowercase().split(' ') }
        .sortedByDescending { it.second.size }
    return buildList {
        var i = 0
        while (i < words.size) {
            val exact = known.firstOrNull { (_, parts) -> words.subList(i, minOf(i + parts.size, words.size)) == parts && parts.none { it in numberWords } }
            val alike = if (exact == null && words[i] !in numberWords && (i == 0 || words[i - 1] in numberWords))
                known.filter { (_, parts) -> parts.size == 1 && sound(parts[0]) == sound(words[i]) }.singleOrNull() else null
            val name = exact ?: alike
            add(name?.first ?: words[i])
            i += name?.second?.size ?: 1
        }
    }.joinToString(" ")
}
