package com.cucno.feature.nlp

import com.cucno.core.domain.model.TextLineRole
import com.cucno.core.domain.model.TextLineRole.*
import com.cucno.core.domain.model.foldName
import kotlin.math.abs

/** A line as the second reader would write it, and how sure it is of that. */
internal class Guess(val who: Who?, val value: Long, val role: TextLineRole, val sure: Float, val at: Piece, val ownShare: Long = 0, val each: Long = 0)

internal class Opinion(val lines: List<Guess>, val unclear: Boolean, val payer: String?)

/** Below this the user is asked. Chosen on messages the model was not trained on; see docs/ARCHITECTURE.md. */
private const val SURE = 0.9f
private const val UNSURE = "Chưa chắc lắm, nhìn lại giúp"

private val headWords = setOf("người", "đứa", "bạn", "ng", "nguoi", "dua", "ban", "mạng", "nhà", "phòng")
private val called = setOf("anh", "chị", "em", "cô", "chú", "bác", "bạn", "bé", "ông", "bà", "thầy", "chi", "co", "chu", "bac", "ban", "be", "ong", "ba", "thay", "a", "c", "e", "ms", "mr", ".",
    "thím", "dượng", "dì", "cậu", "má", "mẹ", "ba", "bố", "sếp", "thim", "duong", "di", "cau", "ma", "me", "bo", "sep")

private val things = ("ly cái suất phần tô bát chén ổ lon chai vé cốc hộp cai suat phan giờ h kg đêm bữa món con gói trái quả cuốn hũ dĩa đĩa thùng xiên viên " +
    "cây miếng chiếc combo ký kí cân khối tiếng số tháng tuần ngày buổi tờ bó chậu lần lượt").split(' ').toHashSet()
private val one = setOf("một", "1", "mỗi", "/", "mot", "moi")
private val countWords = mapOf("một" to 1, "hai" to 2, "ba" to 3, "bốn" to 4, "năm" to 5, "sáu" to 6, "bảy" to 7, "tám" to 8, "chín" to 9,
    "mười" to 10, "mot" to 1, "bon" to 4, "nam" to 5, "sau" to 6, "bay" to 7, "tam" to 8)
private val changing = ("chia đều mỗi tổng bill hết trả ck chuyển gửi đã rồi r còn con nợ no thiếu thieu ứng ung cho giống như không ko k trừ giảm bớt với một / x × ? " +
    "chưa chua xong đóng góp nộp bao tất nhận đưa moi chuyen gui tra da roi chi phí lấy lại trước sau hay hoặc = + % thanh lì trúng ✅ ❌ ✔ ☑").split(' ').toHashSet()

/**
 * One saved person and one amount in every part, and no word that could change what they mean. The rules read these
 * right about 97 times in 100 and at once, so the model is not asked.
 */
internal fun plain(p: List<Piece>): Boolean {
    if (p.any { it.money == null && it.who == null && (it.w in changing || it.w == "#" || number(it.w) > 0) }) return false
    val parts = ArrayList<MutableList<Piece>>().apply { add(ArrayList()) }
    for (x in p) if (x.w in setOf(",", ";", "\n", ".", "|")) parts += ArrayList<Piece>() else parts.last() += x
    return parts.all { part ->
        val money = part.count { it.money != null }
        val who = part.count { it.who != null }
        money == who && money <= 1 && (money == 0 || part.size <= 8)
    }
}

private val tens = setOf("mười", "mươi", "muoi", "chục", "chuc")
private val joins = setOf(",", "và", "va", "với", "voi", "cùng", "cung", "&", "+", "\n")

private fun number(w: String) = w.toIntOrNull()?.takeIf { it in 1..99 } ?: countWords[w] ?: 0

/** Turns the model's scores into lines. compose() in tools/second-reader/check.py is the shorter version used while training. */
internal fun opinion(p: List<Piece>, read: Reading, text: String): Opinion {
    // Everybody an amount could belong to: saved people, and words that may be the name of somebody else.
    val people = LinkedHashMap<String, MutableList<Int>>()
    p.forEachIndexed { i, x ->
        if (x.who != null) people.getOrPut(x.who.key) { ArrayList() } += i
        else if (x.w.firstOrNull()?.isLetter() == true) people.getOrPut("w:" + foldName(x.w)) { ArrayList() } += i
    }
    fun best(scores: FloatArray, places: List<Int>) = places.maxOf { scores[it] }
    val payers = people.filterValues { best(read.payer, it) > 0.5f }

    fun named(scores: FloatArray, but: Set<String>): Pair<List<Pair<Who, Int>>, Float> {
        var sure = 1f
        val spans = ArrayList<IntRange>()
        for ((key, places) in people.entries.sortedBy { it.value[0] }) {
            val score = best(scores, places)
            sure = minOf(sure, maxOf(score, 1 - score))
            if (score <= 0.5f || key in but) continue
            val i = places[0]
            val last = spans.lastOrNull()
            // "Ngọc Anh", not saved: two words side by side are one name.
            if (p[i].who == null && last != null && p[last.first].who == null && last.last + 1 == i) spans[spans.lastIndex] = last.first..i
            else spans += i..i
        }
        fun title(span: IntRange) = span.all { p[it].who == null && (p[it].w in called || foldName(p[it].w) in called) }
        // "Thím Bảy": the title alone is nobody when there is a name too.
        if (spans.any { !title(it) }) spans.removeAll { title(it) }
        return spans.map { span ->
            val from = (span.first..span.last).firstOrNull { foldName(p[it].w) !in called && p[it].w !in called } ?: span.first
            (p[span.first].who ?: Who(capitals(text.substring(p[from].from, p[span.last].to)), emptyList())) to span.first
        } to sure
    }

    fun w(j: Int) = p.getOrNull(j)?.w ?: ""
    /** The count written at [j], "mười hai" and "ba mươi" too. */
    fun count(j: Int): Int {
        val n = if (w(j).isEmpty()) 0 else number(w(j))
        return when {
            w(j - 1) in tens && n in 1..9 -> 0 // part of the number before it
            n == 10 && w(j) in tens -> 10 + number(w(j + 1)).coerceAtMost(9)
            n in 1..9 && w(j + 1) in tens -> n * 10 + number(w(j + 2)).coerceAtMost(9)
            else -> n
        }
    }
    /** Where the "one" of "45k một bát" or "mỗi vé 80k" stands. */
    fun unit(i: Int) = when { w(i + 1) in one && w(i + 2) in things -> i + 1; w(i - 2) in one && w(i - 1) in things -> i - 2; else -> -1 }

    /** The figure is the price of one, and some count has no price of its own: neither "2 suất 110k" nor "3 vé" for three people. */
    fun forOne(i: Int, heads: Int) = unit(i) >= 0 && p.indices.any { j ->
        count(j) > 1 && count(j) != heads && (j + 1..j + 2).none { p.getOrNull(it)?.money != null }
    }

    fun countAt(amount: Int, person: Int?): Int {
        val counts = p.indices.filter { count(it) > 0 }.let { all -> all.filter { it != unit(amount) && w(it + 1) !in headWords }.ifEmpty { all } }
        val after = person?.let { from -> counts.firstOrNull { it > from && (from + 1 until it).none { k -> p[k].who != null } } }
        return after ?: counts.minByOrNull { abs(it - amount) } ?: -1
    }
    // "2 tiếng rưỡi" is not two.
    fun howMany(at: Int) = if (at < 0 || w(at + 1) == "rưỡi" || w(at + 2) == "rưỡi") 0 else count(at)
    val said = p.zipWithNext().maxOfOrNull { (x, y) ->
        when {
            y.w in headWords && x.w.isNotEmpty() && number(x.w) > 1 -> number(x.w)
            (x.w == "chia" || x.w == "share") && y.w.isNotEmpty() && number(y.w) > 1 -> number(y.w)
            else -> 0
        }
    } ?: 0

    class Bill(val who: List<Who>, val first: Int) { var whole = 0L; var sure = 1f }
    val bills = LinkedHashMap<List<String>, Bill>()
    val out = ArrayList<Guess>()
    for (i in p.indices) {
        if (p[i].money == null) continue
        val value = p[i].money?.vnd ?: return Opinion(emptyList(), true, null)
        val role = Role.entries[read.role[i].indices.maxBy { read.role[i][it] }]
        if (role == Role.NONE) continue
        val shared = role == Role.SHARED || role == Role.UNIT_SHARED
        val (owes, owesSure) = named(read.owes[i], if (shared) payers.keys else emptySet())
        val (paid, paidSure) = named(read.paid[i], emptySet())
        // Whoever paid the bill owes nothing.
        // "9 người, tiền xe 1tr8, có Quang, Diệu, Thư": a head count and nothing that says each of them.
        val whole = role == Role.EACH && owes.size > 1 && said > owes.size && p.none { it.w in setOf("mỗi", "moi", "/") }
        val odd = whole || (role == Role.EACH || role == Role.SHARED) && forOne(i, owes.size) || !shared && people.any { (key, at) -> key in payers && best(read.owes[i], at) > 0.5f }
        val sure = if (odd) 0f else minOf(read.role[i][role.ordinal], owesSure, paidSure)
        fun times(n: Int) = value.coerceAtMost(MOST) * n.coerceAtLeast(1)
        if (shared) {
            val count = if (role == Role.UNIT_SHARED) howMany(countAt(i, null)) else 1
            val bill = bills.getOrPut(owes.map { it.first.key }) { Bill(owes.map { it.first }, i) }
            bill.whole += times(count)
            bill.sure = minOf(bill.sure, if (count == 0) 0f else sure)
            continue
        }
        if (owes.isEmpty() && paid.isEmpty()) out += Guess(null, value, OBLIGATION, 0f, p[i])
        for ((names, kind) in listOf(owes to OBLIGATION, paid to PAYMENT_CLAIM)) for ((who, at) in names) {
            // "Hiền với Lợn, hai đứa 2 ly 25k/ly": one each.
            val oneEach = names.size > 1 && names.map { countAt(i, it.second) }.distinct().singleOrNull()?.let(::count) == names.size
            val count = if (role == Role.UNIT && !oneEach) howMany(countAt(i, at)) else 1
            out += Guess(who, times(count), kind, if (count == 0) 0f else sure, p[i])
        }
    }
    // "20k + 12k = 32k": a figure that is the sum of the same person's others is their total.
    if (bills.isEmpty()) out.firstOrNull { o ->
        val parts = out.filter { it !== o && it.role == OBLIGATION && it.who?.key == o.who?.key }
        o.role == OBLIGATION && parts.size > 1 && parts.sumOf { it.value } == o.value
    }?.let { out[out.indexOf(it)] = Guess(null, it.value, BILL_TOTAL, it.sure, it.at) }
    for (bill in bills.values) {
        val at = p[bill.first]
        val more = read.extra[bill.first].let { e -> e.indices.maxBy { e[it] } }
        val told = said > bill.who.size && bills.size == 1
        // "Khoa trả 300k, chia đều Khoa, Linh, Minh": named in the list, so one of the three, but owes nothing.
        val listed = more == 0 && payers.values.any { places -> places.size > 1 && places.drop(1).any { j ->
            fun next(step: Int) = generateSequence(j + step) { it + step }.first { w(it) !in joins }.let { p.getOrNull(it)?.who?.key }
            bill.who.any { it.key == next(1) || it.key == next(-1) }
        } }
        val parts = if (told) said else bill.who.size + if (listed) 1 else more
        val sure = if (told || listed || bill.who.isEmpty()) bill.sure else minOf(bill.sure, read.extra[bill.first][more])
        // "150k, mỗi đứa 50": the parts are already written out.
        val written = bill.who.isNotEmpty() && out.any { o -> o.role == OBLIGATION && bill.who.any { it.key == o.who?.key } && abs(o.value - bill.whole / parts) <= 1000 }
        if (bill.who.isEmpty() || written) { out += Guess(null, bill.whole, BILL_TOTAL, bill.sure, at); continue }
        val shares = bill.who.indices.map { bill.whole / parts + if (it < bill.whole % parts) 1 else 0 }
        // "Minh 45k, Huy 50k, ship 20k chia đều": less than the other debts, so on top of them and not the total.
        val others = out.filter { it.role == OBLIGATION }.sumOf { it.value }
        if (others <= bill.whole) out += Guess(null, bill.whole, BILL_TOTAL, sure, at, bill.whole - shares.sum(), bill.whole / parts)
        bill.who.forEachIndexed { k, who -> out += Guess(who, shares[k], OBLIGATION, sure, at) }
    }
    val totals = out.filter { it.role == BILL_TOTAL }
    val uneven = totals.size > 1 || totals.isNotEmpty() && out.filter { it.role != BILL_TOTAL }.sumOf { it.value } > totals[0].value + 1
    return Opinion(out, read.unclear > 0.5f || uneven, payers.values.firstOrNull()?.let { places -> p[places[0]].who?.name ?: text.substring(p[places[0]].from, p[places[0]].to) })
}

private fun capitals(name: String) = name.split(' ').joinToString(" ") { it.replaceFirstChar(Char::titlecase) }

private const val MOST = 1_000_000_000_000L

/** Puts both readings together, amount by amount: the model where it is sure, otherwise the rules with a question. */
internal fun settle(rules: List<Draft>, opinion: Opinion, text: String): List<Draft> {
    if (opinion.lines.isEmpty()) {
        if (rules.any { it.role != BILL_TOTAL } || opinion.unclear) rules.forEach { if (it.reason == null) it.reason = UNSURE }
        return rules
    }
    val left = rules.toMutableList()
    val out = ArrayList<Pair<Int, Draft>>()
    // Two people may owe the same, so the draft written at the amount itself comes first.
    fun same(g: Guess) = left.filter { d ->
        d.value == g.value && (d.role == g.role || d.role == REMAINING_CHECK && g.role == OBLIGATION) && (g.role == BILL_TOTAL || d.who?.key == g.who?.key)
    }.let { all -> all.firstOrNull { g.at.from in it.place } ?: all.firstOrNull() }

    fun take(g: Guess) {
        val draft = same(g)?.also { left -= it } ?: Draft(clause(text, g.at), g.who, g.role, g.value,
            rules.firstOrNull { it.value == g.value && it.role == g.role }?.description ?: if (g.role == BILL_TOTAL) "Tổng" else "Khoản nợ", if (g.sure < SURE) UNSURE else null)
        // "ăn 45k, gửi 20k rồi, còn 25k": what is left is only there to compare.
        val others = opinion.lines.filter { it !== g && it.who != null && it.who.key == g.who?.key }
        val owed = others.filter { it.role == OBLIGATION }
        val rest = g.role == OBLIGATION && owed.isNotEmpty() && others.size > 1 && owed.sumOf { it.value } - others.filter { it.role == PAYMENT_CLAIM }.sumOf { it.value } == g.value
        draft.role = if (rest || draft.role == REMAINING_CHECK && owed.isNotEmpty() && others.any { it.role == PAYMENT_CLAIM }) REMAINING_CHECK else g.role
        if (g.sure >= SURE && draft.ambiguity == null) draft.reason = null
        // Zero is a contradiction in the message itself; both readers can fall for it.
        if (g.sure == 0f && draft.reason == null) draft.reason = UNSURE
        if (g.role == BILL_TOTAL) { draft.who = null; draft.ownShare = g.ownShare; draft.each = g.each; if (opinion.payer != null) draft.paidAll = true }
        out += g.at.from to draft
    }

    // "cơm 40k, đã gửi 30k, còn 10k": owed, sent and left check each other, so the rules keep all three.
    val whole = rules.filter { it.role == REMAINING_CHECK }.mapNotNull { it.who?.key }.toSet().flatMap { key ->
        val mine = rules.filter { it.who?.key == key }
        val owed = mine.filter { it.role == OBLIGATION }
        val sent = mine.filter { it.role == PAYMENT_CLAIM && owed.none { o -> o.value == it.value } }
        if (owed.isEmpty() || sent.isEmpty()) emptyList() else owed + sent + mine.filter { it.role == REMAINING_CHECK }
    }
    val taken = whole.map { it.who?.key to it.value }.toSet()
    if (whole.isNotEmpty()) {
        left.removeAll { d -> whole.any { it.who?.key == d.who?.key } }
        whole.forEach { d -> out += (opinion.lines.firstOrNull { it.at.money?.vnd == d.value }?.at?.from ?: d.place.first) to d }
    }
    val groups = opinion.lines.filter { (it.who?.key to it.value) !in taken && !(it.who == null && it.role == OBLIGATION && taken.any { (_, v) -> v == it.value }) }.groupBy { it.at }
    // "Vy đã ck 30k, còn Huy 55k": who says they have paid is spelled out, so the rules decide between several.
    val claimed = groups.values.map { lines ->
        val said = rules.filter { it.role == PAYMENT_CLAIM && it.who != null && it.value == lines[0].value && lines[0].at.from in it.place }.map { it.who!!.key }
        if (said.isEmpty()) lines else lines.filter { it.role != PAYMENT_CLAIM || it.who?.key in said }.ifEmpty { lines }
    }
    val (certain, shaky) = claimed.partition { lines -> lines.all { it.sure >= SURE } }
    certain.flatten().forEach(::take)
    for (lines in shaky) {
        val at = lines[0].at
        val value = at.money?.vnd ?: 0
        val bill = lines.firstOrNull { it.role == BILL_TOTAL }?.value
        val total = left.firstOrNull { it.role == BILL_TOTAL && it.value == bill }
        val mine = left.filter { d ->
            if (bill != null) total != null && (d === total || d.shared)
            else at.from in d.place && d.role != BILL_TOTAL && !d.shared && (d.value == value || d.times > 1 && d.value == value * d.times || d.counted && value > 0 && (d.value ?: 1) % value == 0L)
        }
        val nobody = mine.none { it.who != null || it.role == BILL_TOTAL } && lines.any { it.who != null }
        if (mine.isEmpty() || nobody || lines.all { same(it) != null }) { lines.forEach(::take); continue }
        left -= mine.toSet()
        for (d in mine) { if (d.reason == null) d.reason = UNSURE; out += at.from to d }
    }
    // "Lan 50k ck rồi": the debt stays on the list until the money is seen.
    for (d in left) if (d.role == OBLIGATION) out.firstOrNull { (_, o) -> o.role == PAYMENT_CLAIM && o.value == d.value && o.who?.key == d.who?.key }?.let { out += it.first to d }
    // "còn 45k" is only there to compare; leaving it out would hide that it does not add up.
    for (d in left) if (d.role == REMAINING_CHECK && out.any { (_, o) -> o.who?.key == d.who?.key }) out += d.place.last to d
    if (opinion.unclear) out.forEach { (_, d) -> if (d.reason == null && d.role != PAYMENT_CLAIM) d.reason = UNSURE }
    return out.sortedBy { if (it.second.role == REMAINING_CHECK) Int.MAX_VALUE else it.first }.map { it.second }
}

private fun clause(text: String, at: Piece): String {
    val from = text.lastIndexOfAny(charArrayOf(',', ';', '\n'), (at.from - 1).coerceAtLeast(0)) + 1
    val to = text.indexOfAny(charArrayOf(',', ';', '\n'), at.to).takeIf { it >= 0 } ?: text.length
    return text.substring(from.coerceAtMost(at.from), to).trim()
}
