package com.debtflow.feature.voice

import com.debtflow.core.domain.model.foldName

// Words that belong to amounts: "năm" sounds like "Nam", and swapping it would change the money.
private val numberWords = ("không một mốt hai ba bốn tư năm lăm nhăm sáu bảy bẩy tám chín mười mươi chục trăm nghìn ngàn triệu tỷ củ rưỡi linh lẻ " +
    "đồng k").split(" ").toSet()

// Given names common enough to be capitalised before anybody is saved. Names that are also food or numbers ("Đào", "Tư") are left out.
private val givenNames = ("an ân bách bảo bình châu chi chiến công cúc cường diễm diệp diệu dung dũng duy duyên dương đan đạt đăng định đông đức " +
    "giang hà hải hạnh hân hậu hiền hiếu hiệp hoa hoàng hòa hùng huy huyền hưng hương hường khang khánh khoa khôi kiên kiệt kim lan lâm liên linh loan " +
    "long lộc lợi luân ly mai mạnh minh my nam nga ngân nghĩa ngọc nguyên nguyệt nhân nhật nhi nhung như oanh phát phong phú phúc phương phước " +
    "phượng quang quân quốc quyên quyền quỳnh sang sơn tài tâm tân thái thanh thành thảo thắng thiện thịnh thơ thu thủy thúy thư thương tiến " +
    "tín toàn trang trâm trân trí trinh trọng trung trường tú tuấn tùng tuyết uyên vân việt vinh vũ vy xuân yến").split(" ").toSet()

/** How a name sounds with the tone ignored; i and y are the same sound, and so are d and gi. */
private fun sound(word: String) = foldName(word).replace('y', 'i').replace("gi", "d")

/**
 * What was heard, in lower case with saved names put back: "VÌ TRÀ SỮA BA MƯƠI NGHÌN" with Vy saved is "Vy trà sữa ba mươi nghìn".
 * A word that only sounds like a name is taken as one where a person is expected: at the start or right after an amount.
 * Common given names in such a place get their capital even when nobody is saved yet.
 */
fun putNamesBack(heard: String, names: List<String>): String {
    val words = heard.lowercase().split(' ').filter(String::isNotEmpty)
    val known = names.map { it.trim() }.filter(String::isNotEmpty).distinct().map { it to it.lowercase().split(' ') }
        .sortedByDescending { it.second.size }
    return buildList {
        var i = 0
        var afterName = false
        while (i < words.size) {
            val exact = known.firstOrNull { (_, parts) -> words.subList(i, minOf(i + parts.size, words.size)) == parts && parts.none { it in numberWords } }
            val alike = if (exact == null && words[i] !in numberWords && (i == 0 || words[i - 1] in numberWords))
                known.filter { (_, parts) -> parts.size == 1 && sound(parts[0]) == sound(words[i]) }.singleOrNull() else null
            val name = exact ?: alike
            val expected = i == 0 || afterName || words[i - 1] in numberWords || words[i - 1] == "và"
            val given = name == null && expected && (words[i] in givenNames || afterName && words[i] == "anh")
            afterName = name != null || given
            add(name?.first ?: if (given) words[i].replaceFirstChar(Char::uppercase) else words[i])
            i += name?.second?.size ?: 1
        }
    }.joinToString(" ")
}
