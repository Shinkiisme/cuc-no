package com.debtflow.feature.voice

import com.debtflow.core.domain.model.foldName

// Words that belong to amounts: "năm" sounds like "Nam", and swapping it would change the money.
private val numberWords = words("không một mốt hai ba bốn tư năm lăm nhăm sáu bảy bẩy tám chín mười mươi chục trăm nghìn ngàn triệu tỷ củ rưỡi linh lẻ đồng k ca")

// Given names common enough to be capitalised before anybody is saved. Names that are also food or numbers ("Đào", "Tư") are left out.
private val givenNames = words("an ân anh bách bảo bình châu chi chiến công cúc cường diễm diệp diệu dung dũng duy duyên dương đan đạt đăng định đông đức " +
    "gia giang hà hải hạnh hân hằng hậu hiền hiếu hiệp hoa hoàng hòa hùng huy huyền hưng hương hường khang khánh khoa khôi kiên kiệt kim lâm lan liên linh loan " +
    "long lộc lợi luân ly mai mạnh mi minh my na nam nga ngân nghĩa ngọc nguyên nguyệt nhàn nhân nhật nhi nhung như oanh phát phong phú phúc phương phước " +
    "phượng quang quân quốc quý quyên quyền quỳnh sang sơn tài tâm tân thái thanh thành thảo thắng thiện thịnh thơ thu thùy thủy thúy thư thương tiên tiến " +
    "tín toàn trang trâm trân trí trinh trọng trung trường tú tuấn tuệ tùng tuyết uyên vân vi việt vinh vũ vương vy xuân yên yến")

// Everyday words of an order, never to be taken for a name that is merely close.
private val notAName = words("tổng cộng chia đều mỗi người đứa cho còn đã chưa gửi trả chuyển ăn uống tiền phòng phí ship vé anh chị em bé cô chú bạn ờ à ừ và với thì là mình " +
    "tui tao hết bill sinh nhận cân hay gà gạo lẩu cơm phở bún mì trà cà bánh chè xôi nước bia kem sữa nợ ứng rồi nhé nha thêm cái ly suất phần tô")

private val digits = words("một mốt hai ba bốn tư năm lăm nhăm sáu bảy bẩy tám chín")
private val multipliers = words("hai ba bốn năm sáu bảy bẩy tám chín")
private val tens = words("mươi chục trăm")

private fun words(text: String) = text.split(' ').toHashSet()

/** Number words the recognizer often gets slightly wrong, put right where only a number makes sense. */
private fun repairNumbers(w: MutableList<String>, names: Set<String>) {
    for (i in w.indices) {
        if (w[i] in names) continue
        val before = w.getOrNull(i - 1)
        val after = w.getOrNull(i + 1)
        w[i] = when (w[i]) {
            "mười" -> if (before in multipliers) "mươi" else w[i]
            "người" -> if (before in multipliers && (w.getOrNull(i - 2) == "trăm" || after in setOf("nghìn", "ngàn", "lăm", "nhăm", "mốt", "ca"))) "mươi" else w[i]
            "chụp", "trực", "trục", "trụ" -> if (before in multipliers || before == "mười") "chục" else w[i]
            "làm" -> if (before in multipliers || before == "mươi") "lăm" else w[i]
            "bà", "và", "là" -> if (after in tens) "ba" else w[i]
            "bạn" -> if (after == "mươi" || after == "chục") "ba" else w[i]
            "bài" -> if (after in tens || after == "lăm") "bảy" else w[i]
            "nằm" -> if (after in tens) "năm" else w[i]
            "tháng" -> if (after in tens) "tám" else w[i]
            "hay", "hại", "hải" -> if (before == "củ" || after in tens) "hai" else w[i]
            "tự" -> if (before == "trăm" || before == "triệu") "tư" else w[i]
            "cô", "cố", "cụ" -> if (before in digits && (after in digits || after == "rưỡi" || after == "rười")) "củ" else w[i]
            "rười", "rượi", "giới", "dưỡi" -> if (before == "trăm" || before == "triệu" || before == "củ") "rưỡi" else w[i]
            "cả" -> if (before == "lăm" || before == "mươi") "ca" else w[i]
            "min", "nguyên" -> if (before in tens || before == "lăm") "nghìn" else w[i]
            "chi", "tre", "chị", "chết" -> if (after == "đều" || after == "đầu" || after == "nêu") "chia" else w[i]
            "đầu", "nêu" -> if (before == "chia") "đều" else w[i]
            else -> w[i]
        }
    }
}

/** How a name sounds with the tone ignored: i and y are one sound, and so are d, gi and r, s and x, tr and ch, n and l. */
private fun sound(word: String): String {
    val folded = foldName(word).replace('y', 'i')
    return when {
        word.startsWith("đ") -> folded
        folded.startsWith("gi") -> "d" + folded.drop(if (folded.length > 2 && folded[2] in "aeiou") 2 else 1)
        folded.startsWith("r") -> "d" + folded.drop(1)
        folded.startsWith("x") -> "s" + folded.drop(1)
        folded.startsWith("tr") -> "ch" + folded.drop(2)
        folded.startsWith("l") -> "n" + folded.drop(1)
        else -> folded
    }
}

private fun alike(heard: String, name: String) =
    // "Linh" heard with "Minh" or "Ninh" saved is another person, not a slip; only a tone or i/y may differ then.
    sound(heard) == sound(name) && (heard !in notAName || heard == "mình") && (heard !in givenNames || foldName(heard).replace('y', 'i') == foldName(name).replace('y', 'i'))

/** One letter off, for a word that is not an everyday one: "quy" for "huy", "bình" for "minh". */
private fun near(heard: String, name: String): Boolean {
    if (heard in givenNames || heard in notAName) return false
    val a = sound(heard)
    val b = sound(name)
    if (a.length < 2 || b.length < 3 || kotlin.math.abs(a.length - b.length) > 1) return false
    val start = a.commonPrefixWith(b).length
    val end = minOf(a.drop(start).commonSuffixWith(b.drop(start)).length, minOf(a.length, b.length) - start)
    return maxOf(a.length, b.length) - start - end == 1
}

/**
 * What was heard, in lower case with numbers and saved names put right: "VÌ TRÀ SỮA BA MƯỜI NGHÌN" with Vy saved is "Vy trà sữa ba mươi nghìn".
 * A word that only sounds like a name is taken as one where a person is expected: at the start or right after an amount.
 * Common given names in such a place get their capital even when nobody is saved yet.
 */
fun putNamesBack(heard: String, names: List<String>): String {
    val words = heard.lowercase().split(' ').filter(String::isNotEmpty).toMutableList()
    val known = names.map { it.trim() }.filter(String::isNotEmpty).distinct().map { it to it.lowercase().split(' ') }
        .sortedByDescending { it.second.size }
    repairNumbers(words, known.flatMapTo(HashSet()) { it.second })
    val out = mutableListOf<String>()
    var i = 0
    var afterName = false
    while (i < words.size) {
        val expected = i == 0 || afterName || words[i - 1] in numberWords || words[i - 1] == "và"
        val free = words[i] !in numberWords && (i == 0 || words[i - 1] in numberWords || words[i - 1] == "và")
        val exact = known.firstOrNull { (_, parts) -> words.subList(i, minOf(i + parts.size, words.size)) == parts && parts.none { it in numberWords } }
        // A two-word name with one word right is enough: "mỹ anh" for "Minh Anh".
        val partly = if (exact != null || !expected) null else known.filter { (_, parts) ->
            parts.size > 1 && i + parts.size <= words.size && parts.indices.any { words[i + it] == parts[it] } &&
                parts.indices.all { val w = words[i + it]; w == parts[it] || alike(w, parts[it]) || near(w, parts[it]) }
        }.singleOrNull()
        val single = known.filter { it.second.size == 1 }
        val similar = if (exact != null || partly != null || !free) null else
            single.filter { alike(words[i], it.second[0]) }.ifEmpty {
                // Only when something follows that a person could owe.
                if (i + 1 < words.size) single.filter { near(words[i], it.second[0]) } else emptyList()
            }.singleOrNull()
        val name = exact ?: partly ?: similar
        // "hai trăm linh năm" and "hai ly" count things, they call nobody.
        val counting = i > 0 && (words[i] == "linh" && words[i - 1] == "trăm" || words[i] == "ly" && words[i - 1] in digits)
        val given = name == null && expected && !counting && words[i] in givenNames && (words[i] != "anh" || afterName)
        afterName = name != null || given
        out += name?.first ?: if (given) words[i].replaceFirstChar(Char::uppercase) else words[i]
        i += name?.second?.size ?: 1
    }
    return out.joinToString(" ")
}
