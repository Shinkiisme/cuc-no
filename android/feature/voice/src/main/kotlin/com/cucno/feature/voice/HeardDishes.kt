package com.cucno.feature.voice

import com.cucno.core.domain.model.foldName
import com.cucno.core.domain.model.givenNames
import java.text.Normalizer

/** [sure]: index of the dish on the bill -> portions, safe to write down without asking. [maybe]: dishes to ask about, likeliest first, at most 4. */
data class HeardDishes(val sure: Map<Int, Int>, val maybe: List<Int>, val everybody: Boolean)

private val numbers = listOf("một", "hai", "ba", "bốn", "năm", "sáu", "bảy", "tám", "chín", "mười").withIndex().associate { it.value to it.index + 1 } + mapOf("bẩy" to 7)
// What a portion is counted in: these stand between the number and the dish.
private val counters = "tô ly chai lon cốc phần dĩa đĩa chén bát suất cái con ổ hộp miếng trái quả cuốn".split(' ').toHashSet()
private val smallWords = counters + ("cho ăn uống với và thêm nha nhé nhen nè đó đấy á ạ à ờ ừ thì là của có còn cũng nữa thôi rồi luôn gọi kêu lấy dùng món " +
    "tao tui tôi mình em anh chị bạn nó ổng bả").split(' ')
private val negations = "không hông hổng chẳng chả đừng khỏi trừ bỏ".split(' ').toHashSet()
private val togetherPhrases = listOf("cả bàn", "cả nhóm", "cả đám", "mọi người", "ăn chung", "chung").map { it.split(' ') }
// Words people add to a name that mean nothing for which dish it is.
private val shortened = mapOf("db" to listOf("đặc", "biệt"), "đb" to listOf("đặc", "biệt"))

private fun tokens(text: String) = text.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter(String::isNotEmpty)

private fun nameWords(dish: String) = tokens(dish.replace(Regex("\\([^)]*\\)?"), " ")).flatMap { shortened[it] ?: listOf(it) }

/** One stretch of words naming a dish: the dishes it fits, likeliest first. [clear] when there is only one and nothing about it is a guess. */
private class Mention(val dishes: List<Int>, val clear: Boolean, val portions: Int, val length: Int)

/** [doubt]: there was a word nobody can place. */
private class Order(val mentions: List<Mention>, val doubt: Boolean, val not: Boolean, val everybody: Boolean)

/** How the first [length] words fit a name: [misses] words only nearly, [gaps] words of the name left out in between. */
private class Fit(val dish: Int, val length: Int, val misses: Int, val start: Int, val gaps: Int, val whole: Boolean)

/** One letter apart, for a misread letter on the bill or a slip of the recognizer; short words are too alike for that. */
private fun almost(a: String, b: String): Boolean {
    if (a.length < 3 || b.length < 3 || kotlin.math.abs(a.length - b.length) > 1) return false
    val start = a.commonPrefixWith(b).length
    val end = minOf(a.drop(start).commonSuffixWith(b.drop(start)).length, minOf(a.length, b.length) - start)
    return maxOf(a.length, b.length) - start - end == 1
}

/** [exactOnly]: the heard words that may not count unless they are exact, being words with a use of their own. */
private fun fit(heard: List<String>, exactOnly: List<Boolean>, from: Int, dish: Int, name: List<String>): Fit? {
    var at = 0
    var length = 0
    var misses = 0
    var start = 0
    var gaps = 0
    while (from + length < heard.size) {
        val word = heard[from + length]
        var found = (at until name.size).firstOrNull { name[it] == word }
        if (found == null) {
            found = (if (length == 0 && exactOnly[from]) null else (at until name.size).firstOrNull { almost(name[it], word) }) ?: break
            misses++
        }
        if (length == 0) start = found else gaps += found - at
        at = found + 1
        length++
    }
    // One short word that only nearly fits is no sign of anything.
    return if (length == 0 || length == misses && (length == 1 && heard[from].length < 4)) null else Fit(dish, length, misses, start, gaps, length == name.size)
}

private fun order(text: String, names: List<List<String>>): Order {
    val words = tokens(text)
    val sounds = words.map(::sound)
    val exactOnly = words.map { it in smallWords || it in negations || it in numbers }
    val mentions = mutableListOf<Mention>()
    var doubt = false
    var everybody = false
    var not = false
    var portions: Int? = null
    var i = 0
    var named = -1
    // Where a lone word that fits several dishes, or the inside of one, has just ended.
    var loose = -1
    while (i < words.size) {
        val word = words[i]
        val fits = names.indices.mapNotNull { fit(sounds, exactOnly, i, it, names[it]) }
        val longest = fits.maxOfOrNull { it.length } ?: 0
        val together = togetherPhrases.firstOrNull { words.subList(i, minOf(i + it.size, words.size)) == it }
        val number = numbers[word] ?: word.toIntOrNull()
        // A number, a filler or a "no" on its own is never a dish, though a name may hold one.
        if (longest > 1 || longest == 1 && together == null && number == null && word !in smallWords && word !in negations) {
            var best = fits.filter { it.length == longest }
            val fewest = best.minOf { it.misses }
            best = best.filter { it.misses == fewest }.sortedWith(compareBy({ !it.whole }, { it.gaps }, { it.start }))
            // "trà đá" is all of "Trà đá" and only bits of "Trà sữa đá".
            if (best[0].whole && best.drop(1).all { it.gaps > 0 }) best = best.take(1)
            val only = best.singleOrNull()
            val clear = only != null && fewest == 0 && (longest > 1 || only.start == 0)
            // Such a word may be a stray one, "đã" sounding like the "đá" of a tea, or a number misheard: "bún chả giò" for "bốn chả giò".
            mentions += Mention(best.map { it.dish }, clear && loose != i, portions ?: 1, longest)
            if (!clear && longest == 1) {
                loose = i + 1
                if (best.all { it.start > 0 }) doubt = true
            }
            portions = null
            i += longest
            named = i
            continue
        }
        when {
            together != null -> { everybody = true; i += together.size; continue }
            number != null -> {
                if (portions != null || number !in 1..10) doubt = true
                portions = number
            }
            word in negations -> not = true
            // Somebody's name is no doubt, except right after a dish, where "đào" is more likely the rest of a "trà đào".
            word !in smallWords && (word !in givenNames || named == i) -> doubt = true
        }
        if (number == null && word !in counters) {
            if (portions != null) doubt = true
            portions = null
        }
        i++
    }
    return Order(mentions, doubt || portions != null, not, everybody)
}

/**
 * The dishes of one bill named in [speech]. [dishes] are the names as printed; people say a part of one, so any words of a name
 * in their order will do, and what fits several dishes is asked about.
 */
fun dishesIn(speech: Speech, dishes: List<String>): HeardDishes {
    val names = dishes.map { dish -> nameWords(dish).map(::sound) }
    val first = order(speech.text, names)
    val others = speech.otherwise.map { order(it, names) }
    val sure = LinkedHashMap<Int, Int>()
    if (!first.not && others.none { it.not }) {
        for (mention in first.mentions) {
            val dish = mention.dishes[0]
            val agreeing = others.filter { other -> other.mentions.any { it.clear && it.dishes[0] == dish && it.portions == mention.portions } }
            // The second model often hears nothing usable in a short order, so two words or more may stand without it, but not
            // against it: another number for the dish, or a dish the first model never heard.
            val contradicted = others.any { other -> other.mentions.any { m ->
                m.clear && if (m.dishes[0] == dish) m.portions != mention.portions else first.mentions.none { it.dishes[0] == m.dishes[0] }
            } }
            val alone = !first.doubt && (others.isEmpty() || mention.length > 1 && !contradicted)
            // One model's stray word is forgiven when the other made sense of everything; a lone word gets no such help,
            // as the stray one may be the rest of its name: "trà chanh" is not the "Trà đá" of a bill.
            val understood = alone || agreeing.any { !first.doubt || !it.doubt && mention.length > 1 }
            // The same dish named twice may be more of it or only said again.
            if (mention.clear && understood && first.mentions.count { dish in it.dishes } == 1) sure[dish] = mention.portions
        }
    }
    val mentions = first.mentions + others.flatMap { it.mentions }
    // The likeliest dish of every mention before anybody's second.
    val maybe = (0 until (mentions.maxOfOrNull { it.dishes.size } ?: 0)).flatMap { n -> mentions.mapNotNull { it.dishes.getOrNull(n) } }
        .distinct().filter { it !in sure }.take(4)
    return HeardDishes(sure, maybe, first.everybody && mentions.isNotEmpty())
}

// Dish words with their accents, for bills printed without them; only spellings that can hardly mean anything else.
private val accented = ("bún bò,bún bò huế,bún riêu,bún chả,bún đậu,bún mắm,bún thịt nướng,bánh canh,bánh mì,bánh cuốn,bánh xèo,bánh flan,bánh su kem,phở bò,phở gà,phở tái,phở chín,nạm,gầu,gân," +
    "hủ tiếu,mì quảng,mì xào,miến gà,cháo lòng,xôi gà,cơm tấm,cơm gà,cơm chiên,cơm sườn,cơm bò,lúc lắc,sườn bì chả,dương châu,xối mỡ,chả giò,gỏi cuốn,nem nướng," +
    "canh chua,cá lóc,cá kho,kho tộ,rau muống,xào tỏi,trứng chiên,khoai tây chiên,đậu hũ,lẩu thái,lẩu bò,hải sản,mực nướng,sa tế,tôm hấp,tôm nướng,ốc hương,rang muối,nghêu hấp,chân gà,sả tắc," +
    "trà đá,trà tắc,trà chanh,trà đào,trà vải,trà sữa,hồng trà,trân châu,đường đen,cam sả,cà phê,cà phê sữa đá,cà phê đen,bạc xỉu,sinh tố,sinh tố bơ,xoài,nước mía,nước suối,nước ngọt,nước sâm,nước dừa,nước ép,nước cam," +
    "sữa chua,sữa đậu nành,rau má,khăn lạnh,đặc biệt,bia,tiger,sài gòn,heineken,coca,pepsi,sting,huế,nam vang,hà nội,mắm tôm,cuốn,cua,cam,ken,thêm,lớn,nhỏ")
    .split(',').map { it.split(' ') }.associateBy { words -> words.map(::foldName) }
private val listed = accented.values.flatten().toHashSet()
// Combining marks: the five tones, then breve, circumflex and horn.
private const val tones = "\u0300\u0301\u0303\u0309\u0323"
private const val hats = "\u0302\u0306\u031B"

/** The words as the list spells them, longest run first; a run shorter than [shortest] or not in it stays as printed. */
private fun respelled(words: List<String>, shortest: Int): List<String> {
    val out = mutableListOf<String>()
    while (out.size < words.size) {
        val rest = words.subList(out.size, words.size)
        out += (rest.size downTo shortest).firstNotNullOfOrNull { accented[rest.take(it).map(::foldName)] } ?: rest.take(1)
    }
    return out
}

/** The bill reader can move accents: "lâủ" has its tone on one vowel and its hat on another, which no Vietnamese word does. */
private fun misspelled(word: String): Boolean {
    val letters = Normalizer.normalize(word, Normalizer.Form.NFD).split(Regex("(?=\\P{M})"))
    val tone = letters.firstOrNull { letter -> letter.any { it in tones } } ?: return false
    return letters.any { letter -> letter.any { it in hats } } && tone.none { it in hats }
}

/** The ways the dishes of a bill are likely to be said, for the recognizer to listen for. */
internal fun dishForms(dishes: List<String>): List<String> = dishes.flatMap { dish ->
    val printed = nameWords(dish)
    val plain = printed.all { word -> word.all { it.code < 128 } }
    // Without accents any word of the list will do, and one it lacks means no hint; with them only a phrase is sure enough to overrule the print.
    val words = respelled(printed, if (plain) 1 else 2)
    if (plain && words.any { it !in listed }) return@flatMap emptyList<List<String>>()
    listOf(words, words.take(2), words.take(3), if (words.size > 2) words.drop(1) else words.takeLast(1))
}.filter { form -> form.isNotEmpty() && form.all { word -> word.all(Char::isLetter) && !misspelled(word) } }.map { it.joinToString(" ") }.distinct()
