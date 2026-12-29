package com.cucno.feature.nlp

import com.cucno.core.domain.model.*
import com.cucno.core.domain.model.TextLineRole.*
import java.util.UUID

private fun words(text: String) = text.split(' ').toHashSet()

private val titles = words("anh chị em bé cô chú bạn a c e chi ban")
private val connectors = words("và với va voi & + , cùng")
private val fillers = words("thôi thoi ơi oi nha nhé nhe nè ạ à luôn @ : - – • * ( ) [ ] . \"")
private val foods = words("trà cơm cà cafe bánh phở bún mì lẩu nước bia chè xôi gà bò sinh sữa kem vé ship " +
    "nướng tra com ca cf banh pho bun mi lau nuoc che xoi ve canh rau đậu trứng thịt cá tôm mực chả giò khoai ngô đá rượu")
// Lowercase first words that continue the previous person's line; any other may be an unsaved name.
private val continuation = foods + words("ăn uống thêm tiền phí đã da gửi gui chuyển chuyen trả ck còn con giống giong như bằng " +
    "x an uong them tien phi cọc coc trừ bớt giảm cộng cong tip grab xe phụ cũng y mỗi moi chưa đồ trái hoa gỏi nem ốc")
private val me = words("mình t tui tớ tao tôi")
// Unaccented spelling of one Vietnamese syllable. Such a word before an amount may be a dish or a name, so it is asked
// about; "bchau" or "tuannn" can only be a nickname.
private val syllable = Regex("(ngh|ng|nh|ch|gh|gi|kh|ph|th|tr|qu|[bcdghklmnprstvx])?[aeiouy]{1,3}(ch|ng|nh|[cmnpt])?")
private val borrowed = words("ship grab wifi taxi pizza kfc buffet karaoke shopee sting coca pepsi lipton milo sushi momo bank " +
    "total cash combo sale voucher menu topping hotpot size")
private val sending = words("ck chuyển chuyen gửi gui trả tra cho")
private val eating = words("ăn uống gọi lấy mua an uong goi lay")
private val meals = words("tô bát suất phần dĩa đĩa suat phan combo")
private val groups = words("mọi người nhà ae bạn đứa team lớp mn các mấy cả")
// "3 vé, mỗi vé 80k": things one can be charged for one by one.
private val units = countedNouns - words("người đứa bạn ng nguoi dua ae mem phút giờ h ngày tháng năm tuổi km kg")
private val heads = words("người đứa bạn ng nguoi dua")
private val totals = words("tổng tong hết bill thảy thiệt")
// What a sentence that only introduces a list talks about.
private val leadIn = foods + words("hôm nay qua mai tối sáng trưa chiều tiền ăn uống ck chuyển mọi tuần tháng ghi nợ đây nè nha nhé danh sách kèo")
private val notNames = continuation + titles + connectors + words(
    "hôm nay mai qua tối sáng trưa chiều tổng cộng chia đều cảm ơn mọi người cả nhà nhóm nhớ giúp stk vcb tcb mb acb momo " +
    "homestay phòng bill hóa hoá đơn mình tui tao tớ tôi ok oke okie dạ vâng ừ thanks thank cho của là thì nhưng mà chốt " +
    "bữa này nay kia đợt buổi chuyến quỹ tính phần món đồ khoản đóng góp thu chi gồm anh_em hehe haha nhanh lẹ deadline hạn trước sau xong giờ ai_cũng nhé_cả xin chào hello hi đây đó vậy thế rồi chưa không ko lại nợ thiếu ứng bao mời khao danh sách kèo quán tất tiệc " +
    "sinh nhật đặt mua hết ai ạ ơi nha nhé ngân hàng số tài khoản đi về ăn_uống tuần tháng thứ lần đợt " +
    "ghi thảy thiệt hại gửi_xe karaoke buffet pizza grabfood shopee note ps fyi mn ae team lớp công ty " +
    "thuê thue mua đặt gọi đổ hát góp nộp nạp gồm sân xem chơi trừ sửa nhầm à quên đội doi tụi bọn t")

internal class Who(val name: String, val ids: List<String>) {
    val key = ids.joinToString().ifEmpty { foldName(name) }
}

private class Mention(val from: Int, val to: Int, val who: Who, val explicit: Boolean)

internal class Saved(val name: String, val id: String?) {
    val parts = tokenize(name).filter { it.kind != Kind.NEWLINE }.map { it.w }
    val folded = parts.map(::foldName)
}

internal class NameIndex(people: List<Person>, otherNames: List<String>) {
    private val all = (people.flatMap { p -> (p.aliases + p.displayName).map { Saved(it.trim(), p.id) } } +
        otherNames.map { Saved(it.trim(), null) }).filter { it.parts.isNotEmpty() }
    private val byFirst = all.groupBy { it.folded[0] }
    private val byPart = all.filter { it.parts.size > 1 }.flatMap { s -> s.folded.distinct().map { it to s } }.groupBy({ it.first }, { it.second })
    private val display = people.associate { it.id to it.displayName }

    /** Unaccented typing matches any accents; accented typing must match exactly. */
    private fun same(typed: String, stored: String, folded: String) = typed == stored || typed == folded

    fun at(t: List<Token>, i: Int): Pair<Int, Who>? {
        if (t[i].kind == Kind.MARK) return null
        val first = foldName(t[i].w)
        val full = byFirst[first].orEmpty().filter { s ->
            s.parts.indices.all { k -> t.getOrNull(i + k)?.let { same(it.w, s.parts[k], s.folded[k]) } == true }
        }
        if (full.isNotEmpty()) {
            val length = full.maxOf { it.parts.size }
            var best = full.filter { it.parts.size == length }
            best.filter { s -> s.parts.indices.all { t[i + it].w == s.parts[it] } }.ifEmpty { null }?.let { best = it }
            val name = best.firstOrNull { it.id != null }?.name ?: best[0].name
            return i + length to Who(name, best.mapNotNull { it.id }.distinct())
        }
        if (t[i].kind != Kind.WORD || t[i].w in notNames) return null
        val part = byPart[first].orEmpty().filter { s -> s.parts.indices.any { same(t[i].w, s.parts[it], s.folded[it]) } }
        val ids = part.mapNotNull { it.id }.distinct()
        return when {
            part.isEmpty() -> null
            ids.size > 1 -> i + 1 to Who(t[i].text, ids)
            else -> i + 1 to Who(ids.firstOrNull()?.let(display::get) ?: part[0].name, ids)
        }
    }
}

/** A stretch of the message about one amount or one group of people. */
private class Segment(var from: Int, var to: Int, val newLine: Boolean) {
    var people = mutableListOf<Who>()
    var after = mutableListOf<Who>() // people named after "giống", "như"…
    var money = listOf<Amount>()
    var sameAs = false
    var negated = false
    var treat = false
    var discount = false
    var each = false
    var split = false
    var shares: Int? = null
    var withMe = false
    var me = false
    var extra = false
    var total = false
    var paysAt = -1
    var advance = false
    var billWords = false
    var paidAt = -1 // where the "already sent" mark is
    var claimAt = -1 // a sending verb before an amount
    var check = false
    var writerPays = false
    var weOwe = false // "mình nợ Lan": the other way round
    var food = false
    var pure = true // nothing but names
    var colon = false
    var roster = false // introduces who took part
    var ticked = false
    var excluded = listOf<Who>()
    var count: Int? = null // how many at a unit price stated earlier
    var priceList = false // "áo 130k/áo:" before who had how many
    var correction = false // "à nhầm, 40k"
    var paidAll = false // "trả hết 480k"
    var forAll = false // "trả cho cả bàn"
    var checkAt = -1
    val distributive get() = each || split
}

internal class Draft(
    var raw: String, var who: Who?, var role: TextLineRole, var value: Long?, var description: String,
    var reason: String? = null
) {
    var ambiguity: QuantityAmbiguity? = null
    var discrepancy: Long? = null
    var source: Who? = null
    var pays = false
    var advance = false
    var billContext = false
    var writer = false
    var counted = false // the amount is a unit price times a count
    var times = 1 // how many, when one was priced
    var place = IntRange.EMPTY // of [raw] in the text
    var shared = false // a share of a bill
    var paidAll = false
    var ownShare = 0L // what nobody listed owes: the writer's part, the payer's, or both
    var each = 0L // one part of the bill
}

/** Rules read the message, a small trained model reads it again, and where neither is sure the user is asked. */
class VietnameseTextParser internal constructor(private val second: SecondReader?) {
    constructor() : this(SecondReader.shipped)

    /**
     * [otherNames] are people chosen for this order (from the photo) who are not saved yet, so they have no id.
     * discrepancyVnd is computed obligations minus claims minus the stated remainder, per person.
     */
    fun parse(text: String, savedPeople: List<Person> = emptyList(), otherNames: List<String> = emptyList()): TextParseResult {
        val t = tokenize(text)
        val reader = Reader(text, t, NameIndex(savedPeople, otherNames))
        val drafts = reader.read()
        val payer = settlePayer(drafts)
        reader.selfCheck(drafts, payer)
        val own = reader.own.fold(0L) { a, b -> a + (b.vnd ?: 0).coerceAtMost(Long.MAX_VALUE / 4 - a) }
        val pieces = pieces(text, savedPeople, otherNames)
        // Without any money there is nothing to weigh up, and "Huy giống Lan" is a relation the model has no word for.
        val opinion = second?.takeIf { pieces.any { it.money != null } && !plain(pieces) && drafts.none { it.role == UNRESOLVED_RELATION } }?.read(pieces)?.let { opinion(pieces, it, text) } ?: return finish(drafts, payer, own, reader.writerShares)
        // The model never learned that "mình 45k" is nobody else's, and would hand it to whoever stands next to it.
        val mine = reader.own.map { t[it.from].start }.toSet()
        return finish(settle(drafts, Opinion(opinion.lines.filter { it.at.from !in mine }, opinion.unclear, opinion.payer), text), opinion.payer ?: payer, own, reader.writerShares ||
            pieces.any { it.w in me } && pieces.count { it.who?.name == opinion.payer || it.w == opinion.payer?.lowercase() } == 1)
    }

    /** "Phúc trả 200k" is the whole bill when other people's parts follow it, otherwise a payment. */
    private fun settlePayer(drafts: MutableList<Draft>): String? {
        var payer: String? = null
        val index = drafts.indexOfFirst { it.pays }
        drafts.forEachIndexed { i, d ->
            if (!d.pays || i == index) return@forEachIndexed
            d.role = if (d.writer) BILL_TOTAL else PAYMENT_CLAIM
        }
        if (index < 0) return null
        val d = drafts[index]
        val others = drafts.drop(index + 1).filter { it.role == OBLIGATION && (d.writer || it.who?.key != d.who?.key) }
        val sum = others.fold(0L) { a, b -> a + (b.value ?: 0).coerceAtMost(Long.MAX_VALUE / 4 - a) }
        when {
            d.writer -> d.role = BILL_TOTAL
            d.paidAll && !d.advance && others.isEmpty() -> d.role = PAYMENT_CLAIM
            d.paidAll -> { d.role = BILL_TOTAL; payer = d.who?.name }
            others.isEmpty() -> d.role = if (d.advance || d.billContext) BILL_TOTAL.also { payer = d.who?.name } else PAYMENT_CLAIM
            d.advance || d.billContext || sum == d.value -> { d.role = BILL_TOTAL; payer = d.who?.name }
            else -> {
                d.role = OBLIGATION
                (others + d).forEach { it.reason = "Ứng cả bill hay nợ phần này?" }
            }
        }
        if (d.role == BILL_TOTAL) d.who = null
        return payer
    }

    private fun finish(drafts: List<Draft>, payer: String?, ownShare: Long, writerShares: Boolean): TextParseResult {
        // "Khoa còn nợ 100k" is the debt itself when the message names no other; otherwise it is only there to compare.
        val debts = drafts.filter { it.role == OBLIGATION }.mapNotNull { it.who?.key }.toSet()
        for (d in drafts) {
            if (d.role == REMAINING_CHECK && d.who?.key !in debts) d.role = OBLIGATION
            if (d.description.lowercase() in leftOver) d.description = "Khoản nợ"
        }
        var owed = 0L
        var claimed = 0L
        val net = HashMap<String?, Long>()
        val debtors = HashSet<String?>()
        for (d in drafts) {
            val value = d.value ?: continue
            val who = d.who?.key
            try {
                val before = net[who] ?: 0L
                when (d.role) {
                    OBLIGATION -> {
                        val after = MoneyVnd.safeAddVnd(before, value)
                        owed = MoneyVnd.safeAddVnd(owed, value)
                        net[who] = after
                        debtors += who
                    }
                    PAYMENT_CLAIM -> {
                        val after = MoneyVnd.safeSubVnd(before, value)
                        claimed = MoneyVnd.safeAddVnd(claimed, value)
                        net[who] = after
                        d.reason = "Chưa chắc đã nhận tiền"
                    }
                    REMAINING_CHECK -> if (who in debtors) {
                        d.discrepancy = MoneyVnd.safeSubVnd(before, value)
                        if (d.discrepancy != 0L) d.reason = "Số còn lại chưa khớp"
                    }
                    else -> Unit
                }
            } catch (_: ArithmeticException) {
                d.reason = "Số lớn quá"
                d.value = null
            }
        }
        val total = drafts.singleOrNull { it.role == BILL_TOTAL }
        val value = total?.value
        if (total != null && value != null && total.reason == null && drafts.any { it.role == OBLIGATION } &&
            drafts.none { it.role == OBLIGATION && it.value == null }) {
            val difference = value - (total.ownShare + ownShare) - owed
            // Whoever paid it all keeps their own part.
            if (difference > 0 && !total.paidAll) total.reason = "Thiếu ${MoneyVnd.formatVnd(difference)} so với tổng"
            if (difference < 0) total.reason = "Dư ${MoneyVnd.formatVnd(-difference)} so với tổng"
        }
        suggestSameAmount(drafts)
        val lines = drafts.map { d ->
            val who = d.who
            val ids = who?.ids.orEmpty()
            if (d.role != BILL_TOTAL) {
                if (ids.size > 1) d.reason = "Trùng tên, chọn một người"
                else if (who == null && d.reason == null) d.reason = "Cần chọn người"
            }
            ParsedDraftLine(UUID.randomUUID().toString(), rawClause = d.raw, personName = who?.name,
                matchedPersonId = ids.singleOrNull(), ambiguousPersonIds = if (ids.size > 1) ids else emptyList(),
                description = d.description, amountVnd = d.value, role = d.role, needsReview = d.reason != null,
                reviewReason = d.reason, discrepancyVnd = d.discrepancy, quantityAmbiguity = d.ambiguity)
        }
        val bill = drafts.maxByOrNull { it.ownShare }?.takeIf { it.ownShare > 0 }
        val writers = if (bill == null) ownShare else ownShare + if (payer == null) bill.ownShare else if (writerShares) minOf(bill.ownShare, bill.each) else 0
        // Anything bigger than one part belongs to people the message only counted.
        val payers = if (bill == null || payer == null) 0 else (bill.ownShare - writers).takeIf { it <= bill.each + 1 } ?: 0
        return TextParseResult(lines, owed, claimed, lines.any { it.needsReview }, payer, writers, payers)
    }

    /** "Huy giống Lan": copies Lan's amount when she has exactly one clear item. Still needs the user's confirmation. */
    private fun suggestSameAmount(drafts: List<Draft>) {
        val items = drafts.filter { it.role != PAYMENT_CLAIM && it.role != REMAINING_CHECK && it.who != null }.groupBy { it.who!!.key }
        for (d in drafts) {
            if (d.role != UNRESOLVED_RELATION) continue
            val who = d.who ?: continue
            val from = d.source?.key ?: continue
            if (who.ids.size > 1 || from == who.key) continue
            val source = items[from]?.singleOrNull()?.takeIf { it.role == OBLIGATION && it.reason == null && it.value != null } ?: continue
            d.role = OBLIGATION
            d.value = source.value
            d.description = source.description
            d.reason = "Tính bằng ${source.who!!.name}, đúng không?"
        }
    }
}

private val leftOver = setOf("còn", "con", "rồi còn", "còn lại", "còn nợ", "nợ còn", "nợ")
private val reductions = words("giảm bớt trừ voucher sale")
private const val MAX_VND = 1_000_000_000_000L

private class Reader(private val text: String, private val t: List<Token>, private val names: NameIndex) {
    private val out = mutableListOf<Draft>()
    private val everyone = LinkedHashMap<String, Who>()
    private var current: Who? = null
    private var listOwner: Who? = null // "Nam: cơm 45k, canh 10k"
    // What the self-check needs: who was named, who the text leaves out, and figures that rightly give no line.
    private val named = LinkedHashMap<String, Who>()
    private val leftOut = HashSet<String>()
    private val explained = HashSet<Int>()
    private var allMoney = listOf<Amount>()
    /** "mình 45k": nobody's debt as long as the writer paid. */
    val own = mutableListOf<Amount>()
    /** The writer is one of those who split the bill. */
    var writerShares = false

    private fun w(i: Int) = t.getOrNull(i)?.w ?: ""
    private fun raw(from: Int, to: Int) = if (from < to) text.substring(t[from].start, t[to - 1].end) else ""

    fun read(): MutableList<Draft> {
        val segments = segments()
        join(segments).forEach(::emit)
        return out
    }

    private fun boundary(x: Token) = x.kind == Kind.NEWLINE || x.w.length == 1 && x.w[0] in ",.;!?|"

    private fun segments(): List<Segment> {
        allMoney = amounts(t)
        val money = allMoney.filterNot { taken(it) }.also { kept -> explained += (allMoney - kept.toSet()).map { it.from } }
        val moneyAt = money.associateBy { it.from }
        val segments = mutableListOf<Segment>()
        var start = 0
        var newLine = true
        for (i in 0..t.size) {
            // A lead-in is short, which also keeps hostile text linear.
            val lead = i < t.size && t[i].w == ":" && i - start <= 30 && (isLeadIn(start, i, moneyAt) || isTotalIntro(start, i, moneyAt))
            val priced = i < t.size && t[i].w == ":" && i - start <= 30 && (start until i).any { it in moneyAt } && countsFollow(i + 1, moneyAt)
            if (i < t.size && !boundary(t[i]) && !lead && !priced) continue
            var from = start
            // "1. Minh" / "2) Huy"
            if (newLine && t.getOrNull(from)?.kind == Kind.NUM && from !in moneyAt && w(from + 1) in listOf(".", ")")) from += 2
            if (newLine && from == i && w(i) == "." && t.getOrNull(i - 1)?.kind == Kind.NUM && w(i - 1).length <= 2 &&
                (i < 2 || t[i - 2].kind == Kind.NEWLINE)) { start = i + 1; continue }
            if (from < i) clause(from, i, newLine, moneyAt, segments)
            if (priced) segments.lastOrNull()?.priceList = true
            newLine = lead || priced || i < t.size && (t[i].kind == Kind.NEWLINE || t[i].w != ",") || newLine && from >= i
            start = i + 1
        }
        return segments
    }

    /** A figure the text takes back: "giảm 20k còn 79k" leaves only 79k; "(đã trừ 10k)" is already counted. */
    private fun taken(a: Amount): Boolean {
        if (w(a.from - 1) in reductions && w(a.from - 2) == "đã") return true
        return finals().any { last ->
            a.from < last.from && (a.from until last.from).none { w(it) == "\n" } &&
                (a.from - 2 until last.from).any { w(it) in reductions }
        }
    }

    private fun finals() = allMoney.filter { w(it.from - 1) in listOf("còn", "con") || w(it.from - 1) == "lại" && w(it.from - 2) == "còn" }

    /** "…: Minh 2, Huy 1 vé": a name, then a bare count. */
    private fun countsFollow(from: Int, moneyAt: Map<Int, Amount>): Boolean {
        var i = from
        while (w(i) == "\n") i++
        val name = i
        while (i < name + 3 && t.getOrNull(i)?.kind == Kind.WORD) i++
        return i > name && t.getOrNull(i)?.kind == Kind.NUM && i !in moneyAt && w(i).length <= 2 && w(i + 1) !in listOf(".", ")")
    }

    /** "tiền nước hôm qua: …" introduces the list; it names nobody and states no money. */
    private fun isLeadIn(from: Int, to: Int, moneyAt: Map<Int, Amount>): Boolean {
        if (to - from < 2) return false
        var cue = false
        for (i in from until to) {
            val x = w(i)
            if (i in moneyAt || x in totals || x in listOf("chia", "mỗi", "ship", "phí", "thêm", "cộng", "toán", "đơn", "tất", "gồm") || (x == "trả" || x == "ứng") && writerBefore(i)) return false
            if (x in leadIn) cue = true
        }
        return cue && mentions(from, to, moneyAt).isEmpty()
    }

    /** "ăn tối hết 450k: …" states the bill, then lists the parts. */
    private fun isTotalIntro(from: Int, to: Int, moneyAt: Map<Int, Amount>) = (from until to).any { w(it) in totals } &&
        (from until to).any { it in moneyAt } && mentions(from, to, moneyAt).isEmpty()

    /** Finds the people in one clause and cuts it where the next person's amount starts. */
    private fun clause(from: Int, to: Int, newLine: Boolean, moneyAt: Map<Int, Amount>, segments: MutableList<Segment>) {
        val mentions = mentions(from, to, moneyAt)
        val money = (from until to).mapNotNull(moneyAt::get)
        // "45k Minh 50k Huy" ends on a name. "… 45k Huy 50k Lan 65k" does not, so there the first name went missing
        // (misheard, or not known as a name) and must not push every amount on to the next person.
        val amountFirst = money.isNotEmpty() && mentions.isNotEmpty() && money[0].from < mentions[0].from && money.last().from < mentions.last().from
        val cuts = mutableListOf(from)
        var hasAmount = false
        var hasName = false
        val byStart = mentions.associateBy { it.from }
        var i = from
        while (i < to) {
            val amount = moneyAt[i]
            val mention = byStart[i]
            when {
                mention != null -> {
                    // "Hà không ăn Tùng 50k": the refusal ends where the next person starts.
                    val refused = hasName && (cuts.last() until i).any { w(it) in listOf("không", "ko", "nghỉ") } &&
                        (cuts.last() until i).none { it in moneyAt } && w(i - 1) !in connectors
                    if (refused || !amountFirst && hasAmount && !refersBack(i) && !mention.explicit) { cuts += i; hasAmount = false }
                    hasName = true
                    i = mention.to
                }
                amount != null -> {
                    if (amountFirst && hasName && w(i - 1) != "+") {
                        cuts += i
                        hasName = false
                    }
                    hasAmount = true
                    i = amount.to
                }
                else -> i++
            }
        }
        cuts += to
        for (k in 0 until cuts.size - 1) {
            val s = Segment(cuts[k], cuts[k + 1], newLine && k == 0)
            describe(s, mentions.filter { it.from >= s.from && it.from < s.to }, money.filter { it.from >= s.from && it.from < s.to })
            segments += s
        }
    }

    private fun refersBack(i: Int) = w(i - 1) in listOf("giống", "giong", "như", "bằng", "chang", "cho", "của", "với")

    private fun mentions(from: Int, to: Int, moneyAt: Map<Int, Amount>): List<Mention> {
        val found = mutableListOf<Mention>()
        var i = from
        var bracket = false
        val eachOrSplit = (from until to).any { w(it) == "chia" || w(it) == "mỗi" }
        while (i < to) {
            val amount = moneyAt[i]
            val x = t[i]
            if (x.w == "(") bracket = true
            if (x.w == ")") bracket = false
            val explicit = bracket || w(i - 1) == "của" || w(i - 1) == "cua"
            val saved = names.at(t, i)?.takeUnless { (end, _) ->
                // "Minh an 45k": the second word is "ăn", not a saved An.
                end == i + 1 && x.w in listOf("an", "com", "tra", "va", "voi", "moi", "ve", "no", "con", "bao") &&
                    (found.lastOrNull()?.to == i || w(i - 1) == "mình")
            }
            // "huy oi ck minh 85k": unaccented "mình", the writer.
            if (x.text == "minh" && found.isNotEmpty() && w(i - 1) in sending) { i++; continue }
            // "25k tien nuoc": money, not a saved Tiến.
            if (x.text == "tien" && moneyAt.values.any { it.to == i }) { i++; continue }
            // A saved "Năm" must not eat "năm chục".
            if (saved != null && (amount == null || amount.to <= saved.first || x.text[0].isUpperCase() && !explicit && amount.to == i + 1)) {
                found += Mention(i, saved.first, saved.second, explicit)
                i = saved.first
                continue
            }
            if (amount != null) { i = amount.to; continue }
            if (x.kind != Kind.WORD) { i++; continue }
            val marked = w(i - 1) == "@" || w(i + 1) in listOf("ơi", "oi")
            val titled = w(i - 1) in titles && w(i - 2) != "mỗi"
            val candidate = x.w !in titles && x.w != "mình" && (x.w !in notNames || x.w !in connectors && (marked && x.w !in groups || x.text[0].isUpperCase() &&
                    // "c Mai 20k", "Mai 20k": a name that is also an everyday word.
                    (titled || x.w in listOf("mai", "ngân") && moneyAt[i + 1] != null))) &&
                (x.text[0].isUpperCase() || marked || titled && w(i + 1).let { it != "" && it !in countedNouns })
            if (!candidate || w(i - 1) in listOf("size", "sz", "cỡ", "màu") || x.w.length == 1 && t.getOrNull(i + 1)?.let { it.kind == Kind.NUM && !it.spaced } == true) { i++; continue }
            var end = i + 1
            while (end < to && t[end].kind == Kind.WORD && (t[end].text[0].isUpperCase() || t[end].w == "trưởng") && t[end].w !in notNames &&
                moneyAt[end] == null && names.at(t, end) == null) end++
            if (eachOrSplit && end - i > 2) end = i + 1
            found += Mention(i, end, Who(raw(i, end), emptyList()), explicit)
            i = end
        }
        // "Cơm gà Hải Nam 45k (Minh)": a bracketed or "của" name is the person, the rest is the dish.
        val explicit = found.filter { it.explicit }
        return if (explicit.isEmpty()) found else explicit
    }

    private fun describe(s: Segment, mentions: List<Mention>, found: List<Amount>) {
        // "50k chứ không phải 45k": the second figure is the one being taken back.
        var money = found.filterNot { w(it.from - 1) in listOf("phải", "phai") && w(it.from - 2) in listOf("không", "ko", "khong", "k") }
        explained += (found - money.toSet()).map { it.from }
        s.money = money
        named.putAll(mentions.filter { it.who.ids.isNotEmpty() || names.at(t, it.from) != null }.map { it.who.key to it.who })
        // "quà sinh nhật Nhung", "bánh cho Nhung": bought for them, not owed by them.
        val gift = (s.from until s.to).any { w(it) in listOf("mua", "quà", "tặng", "sinh") }
        val receiving = mentions.filter { gift && (w(it.from - 1) == "nhật" || w(it.from - 1) == "cho" && w(it.from - 2) != "chia") }
        leftOut += receiving.map { it.who.key }
        @Suppress("NAME_SHADOWING") val mentions = mentions - receiving.toSet()
        val skip = HashSet<Int>()
        mentions.forEach { m -> for (i in m.from until m.to) skip += i }
        money.forEach { a -> for (i in a.from until a.to) skip += i }
        var sameAt = -1
        for (i in s.from until s.to) {
            if (i in skip) continue
            val x = w(i)
            val next = w(i + 1)
            val previous = w(i - 1)
            val amountLater = money.any { it.from > i }
            if (x !in fillers && x !in connectors && x !in titles && x !in me && x !in listOf("cả", "nữa")) s.pure = false
            when (x) {
                "giống", "giong", "như", "bằng" -> if (sameAt < 0) sameAt = i
                "tương" -> if (next == "tự" && sameAt < 0) sameAt = i
                "chang" -> if (previous == "y" && sameAt < 0) sameAt = i
                "vậy", "thế" -> if (previous == "cũng" && sameAt < 0) sameAt = i
                "không", "ko", "nghỉ", "hông" -> {
                    if (money.isEmpty()) s.negated = true
                    if (previous == "à" || previous == "a") s.correction = true
                }
                "nhầm", "nham", "lộn", "sửa" -> s.correction = true
                "free", "miễn" -> leftOut += mentions.map { it.who.key }
                "chưa", "chua" -> if (next == "đóng" || next == "dong") leftOut += mentions.map { it.who.key }
                "đúng" -> if (previous == "mới") s.correction = true
                "gồm", "gom" -> s.roster = true
                "đi" -> if (next == ":" || next == "gồm") s.roster = true
                "người", "ng", "nguoi", "đứa" -> t.getOrNull(i - 1)?.takeIf { it.kind == Kind.NUM && i - 1 !in skip }?.let {
                    s.roster = true
                    s.shares = it.text.toIntOrNull()
                }
                "/" -> if (next in listOf("người", "đứa", "ng", "bạn", "nguoi", "dua")) s.each = true
                    // "850k / 5"
                    else if (t.getOrNull(i + 1)?.kind == Kind.NUM && money.any { it.to == i } && w(i + 2) !in units) {
                        s.split = true
                        s.shares = next.toIntOrNull()
                    }
                "lo", "chịu" -> if (previous in me) s.treat = true
                "chung" -> if (previous != "nói") s.split = true
                "x", "v" -> if (previous == "[" && next == "]") s.ticked = true
                "cưa" -> if (next == "đôi") {
                    s.split = true
                    s.shares = 2
                }
                "mời", "khao", "đãi" -> s.treat = true
                "bao" -> if (next != "nhiêu" && (previous == "mình" || mentions.any { it.to == i })) s.treat = true
                "trừ", "bớt", "giảm", "voucher" -> {
                    // "trừ Trang" leaves somebody out; "trừ 10k" takes money off.
                    val left = mentions.filter { it.from == i + 1 }.map { it.who }
                    if (left.isEmpty()) s.discount = true else s.excluded = mentions.filter { it.from > i }.map { it.who }
                }
                "mỗi" -> if (next !in countedNouns || next in listOf("người", "đứa", "bạn", "ng", "ae", "mem")) s.each = true
                "moi" -> if (next in listOf("nguoi", "dua", "ng", "ban")) s.each = true
                "chia" -> if (next != "sẻ") {
                    s.split = true
                    if (next == "đôi") s.shares = 2
                    for (k in i + 1..minOf(i + 3, s.to - 1))
                        if (t[k].kind == Kind.NUM && k !in skip) { s.shares = t[k].text.toIntOrNull(); break }
                }
                "mình", "t", "tui", "tớ", "tao", "tôi" -> {
                    s.me = true
                    // "chia đều tôi, Huy, Lan": one of the names on the list.
                    val listed = (previous in listOf("đều", "deu", "cho", ",", ":") || mentions.any { it.to == i }) &&
                        (i == s.to - 1 || next in listOf(",", "và", "với", ".") || mentions.any { it.from == i + 1 })
                    if (previous in listOf("với", "và", "cả", "cùng", "thêm") || s.split && (previous == "cho" || listed)) s.withMe = true
                }
                "ship", "phí", "thêm", "cộng", "tip", "phụ", "them", "cong", "phi" -> s.extra = true
                in totals -> s.total = true
                "đơn" -> if (previous == "hóa" || previous == "hoá") s.total = true
                "cả", "mọi" -> {
                    if (previous == "tất") s.total = true
                    // "Sơn trả cho cả bàn 720k": Sơn paid the bill.
                    if (previous == "cho" && w(i - 2) in listOf("trả", "tra", "toán", "ứng")) {
                        s.forAll = true
                        s.paysAt = i - 2
                        s.writerPays = writerBefore(i - 2)
                    }
                }
                "✅", "✔", "☑" -> s.paidAt = i
                "cọc", "coc" -> if (previous != "chưa") s.paidAt = i
                "còn", "con" -> if ((next != "lại" || amountLater) && mentions.none { it.from > i } &&
                    (x == "còn" || next == "thieu" || next == "no" || money.any { it.from == i + 1 })) {
                    s.check = true
                    s.checkAt = i
                }
                "ck", "chuyển", "gửi", "trả", "bank", "chuyen", "gui", "tra", "ứng", "đóng", "nhận", "đưa" -> {
                    // Unaccented "tra"/"gui"/"chuyen" also mean tea, parking, trip.
                    val plain = x == "chuyen" || x == "gui" || x == "tra"
                    val sent = previous in listOf("đã", "da", "vừa", "mới")
                    val done = sent || (i + 1 until minOf(s.to, i + 9)).any { w(it) == "rồi" || w(it) == "roi" || w(it) == "xong" || w(it) == "r" } || next == "r"
                    val after = if (next == "khoản") w(i + 2) else next
                    // "ck cho mình 50k", "nhớ gửi t 30k": asking for money, so it is still owed.
                    val request = previous in listOf("chưa", "chua") || !done && (previous in listOf("nhớ", "hãy", "chờ", "cần", "ơi", "oi") ||
                        after in me || after in listOf("em", "giúp", "giùm", "hộ", "vào", "qua", "cho", "lại"))
                    val before = next == "trước" || next == "truoc"
                    val verb = !plain || sent || next == "khoản" || money.any { it.from == i + 1 }
                    val all = next in listOf("hết", "het", "toàn") && money.any { it.from in i + 2..i + 4 }
                    when {
                        (x == "gửi" || x == "gui") && next == "xe" -> s.food = true
                        (x == "trả" || x == "ứng") && writerBefore(i) -> {
                            s.paysAt = i
                            s.writerPays = true
                            s.advance = x == "ứng"
                        }
                        all && x in listOf("trả", "tra", "ứng") && !writerBefore(i) -> {
                            s.paysAt = i
                            s.paidAll = true
                        }
                        request || !verb || x in listOf("đóng", "nhận") && !done || x == "đưa" && !done && !before -> Unit
                        x == "nhận" -> s.claimAt = i
                        done || before && x != "ứng" -> s.paidAt = i
                        x == "trả" || x == "ứng" -> {
                            if (amountLater) { s.paysAt = i; s.advance = x == "ứng" }
                        }
                        amountLater -> s.claimAt = i
                    }
                }
                "nợ", "thiếu", "no" -> if (previous == "mình" || previous == "minh") s.weOwe = true
                // Somebody paid for the writer, or is asked for a loan: the debt may run the other way.
                "hộ", "ho" -> if (next in me || next == "minh") s.weOwe = true
                "mượn" -> if (previous == "cho") s.weOwe = true
                "đều" -> if (previous == "góp") s.split = true
                "toán" -> if (previous == "thanh") {
                    s.writerPays = writerBefore(i - 1)
                    if (next in listOf("hết", "toàn")) s.paidAll = true
                    if (amountLater || s.writerPays) s.paysAt = i
                }
            }
            if (x in foods) s.food = true
            if (x in listOf("ăn", "uống", "bill", "tiền", "lẩu", "cơm", "hóa", "hoá")) s.billWords = true
            if (x == ":") s.colon = true
        }
        s.sameAs = sameAt >= 0
        if ((s.from until s.to - 1).any { w(it) == "đã" && w(it + 1) in reductions }) s.discount = false
        leftOut += (s.excluded + if (s.negated) mentions.map { it.who } else emptyList()).map { it.key }
        // "còn 1 ly nữa" is one more, not what is left.
        if ((s.from until s.to).any { w(it) == "nữa" } && money.none { it.from == s.checkAt + 1 }) s.check = false
        if (s.people.isEmpty()) for (m in mentions) if (m.who !in s.excluded) (if (sameAt >= 0 && m.from > sameAt) s.after else s.people).add(m.who)
        s.people.removeAll { p -> s.excluded.any { it.key == p.key } }
        // "60k à không 55k"
        if (s.correction && money.size == 2) {
            explained += money[0].from
            money = listOf(money[1])
            s.money = money
        }
        // "3 ly 90k: A B C" and "6 người 1tr2" state what everything cost together.
        val only = money.singleOrNull()
        if (only != null && !s.each && !unitPriced(s)) {
            val countedThing = w(only.to) == ":" && mentions.isNotEmpty() && mentions.all { it.from > only.to } &&
                (s.from until only.from - 1).any { i ->
                    val n = if (t[i].kind == Kind.NUM) w(i).toIntOrNull() else digitWords[w(i)]
                    n != null && n in 2..99 && t[i + 1].kind == Kind.WORD && w(i - 1) !in listOf("phòng", "bàn", "tầng", "ca", "kỳ", "tháng", "t")
                }
            if (countedThing || s.roster && mentions.isEmpty()) s.split = true
        }
        // "120k gồm cả ship 15k": the second figure is already inside the first.
        if (money.size > 1) {
            money = money.filterIndexed { i, a ->
                val inside = i > 0 && (a.from - 3 until a.from).any { w(it) == "gồm" }
                if (inside) explained += a.from
                !inside
            }
            s.money = money
        }
        // What is left after a discount is what is owed, not an unpaid rest.
        if (money.any { a -> a in finals() && allMoney.any { it.from < a.from && it.from in explained } }) {
            s.discount = false
            s.check = false
        }
        // "Đặt phòng 2tr4: Quân Trang Hà": a purchase, then two or more people, is the bill they share.
        val bill = money.singleOrNull()
        if (bill != null && !s.each && !unitPriced(s)) {
            // "Đà Lạt" before the figure is part of the purchase when the sharers after it are clear.
            val sharers = mentions.filter { it.from >= bill.to }
            if (sharers.size > 1 && (mentions - sharers.toSet()).all { names.at(t, it.from) == null } &&
                (s.from until bill.from).any { t[it].kind == Kind.WORD && w(it) !in fillers }) {
                s.split = true
                s.people = sharers.mapTo(mutableListOf()) { it.who }
            }
        }
    }

    /** "mình trả", "t vừa ứng". */
    private fun writerBefore(i: Int) = w(i - 1) in me || w(i - 1) in listOf("đã", "da", "vừa", "mới") && w(i - 2) in me

    private fun unitPriced(s: Segment) = s.money.isNotEmpty() && (s.from until s.to - 1).any { w(it) in listOf("mỗi", "một", "1", "/") && w(it + 1) in units }

    private fun counted(s: Segment) = countOf(s) != null

    private fun bareCount(s: Segment): Int? = (s.from until s.to).firstNotNullOfOrNull { i ->
        val n = if (t[i].kind == Kind.NUM) w(i).toIntOrNull() else digitWords[w(i)]?.takeIf { w(i + 1) in units }
        n?.takeIf { it in 1..99 }
    }

    private fun countOf(s: Segment): Int? = (s.from until s.to - 1).firstOrNull {
        (t[it].kind == Kind.NUM || w(it) in digitWords) && w(it) != "1" && w(it) != "một" && w(it + 1) in units &&
            s.money.none { a -> it >= a.from && it < a.to }
    }?.let { w(it).toIntOrNull() ?: digitWords[w(it)] }

    /** Puts a list of names back together with the amount it is about. */
    private fun join(segments: List<Segment>): List<Segment> {
        val result = mutableListOf<Segment>()
        val pending = mutableListOf<Segment>()
        var open: Segment? = null
        var previous: Segment? = null
        var price: Segment? = null // "nước 10k/chai" before who had how many
        var correcting = false
        fun flush() {
            result += pending
            pending.clear()
        }
        for (s in segments) {
            val last = previous
            previous = s
            // "3 vé, mỗi vé 80k" and "45k một tô, 2 tô": the count and the price are one item.
            if (last != null && last.people.isEmpty() && last.money.size == 1 && s.people.isNotEmpty() && s.money.isEmpty() &&
                (last.priceList || unitPriced(last) && !counted(last) && bareCount(s) != null)) price = last
            if (s.money.isNotEmpty()) price = null
            val known = price
            if (known != null && s.people.isNotEmpty() && s.money.isEmpty()) {
                result.remove(known)
                s.money = known.money
                // Somebody listed without a count is asked about, never dropped.
                s.count = bareCount(s) ?: 0
            } else if (last != null && !s.newLine) {
                if (unitPriced(s) && !counted(s) && last.money.isEmpty() && counted(last)) {
                    result.remove(last)
                    pending.remove(last)
                    s.from = last.from
                    s.people = (last.people + s.people).toMutableList()
                } else if (unitPriced(last) && !counted(last) && s.money.isEmpty() && counted(s)) {
                    last.to = s.to
                    last.people.addAll(s.people)
                    previous = last
                    continue
                }
            }
            // "Lẩu 600k, chia đều cho …": the amount before the instruction is the bill.
            if (s.split && s.money.isEmpty() && s.paidAt < 0 && last != null && last === result.lastOrNull() && pending.isEmpty() &&
                last.money.size == 1 && last.paysAt < 0 && !last.distributive && !last.sameAs &&
                last.people.all { it.ids.isEmpty() }) {
                last.split = true
                last.shares = s.shares
                last.withMe = s.withMe
                last.extra = last.extra || s.extra
                last.people = s.people
                last.to = s.to
                open = last
                previous = last
                continue
            }
            // "A 45k, à nhầm, 40k mới đúng"
            if (s.correction && s.money.isEmpty() && s.people.isEmpty()) {
                correcting = true
                continue
            }
            if ((correcting || s.correction) && s.money.isNotEmpty()) {
                correcting = false
                val wrong = if (s.people.isEmpty()) result.lastOrNull { it.money.isNotEmpty() }
                    else result.lastOrNull { old -> old.money.size == 1 && old.people.map { it.key } == s.people.map { it.key } }
                wrong?.money?.lastOrNull()?.let { explained += it.from }
                if (wrong != null && s.people.isEmpty()) {
                    wrong.money = wrong.money.dropLast(1) + s.money.last()
                    continue
                }
                result.remove(wrong)
            }
            // "Phát chuyển rồi nha, 100k": the amount of the payment just mentioned.
            if (last != null && !s.newLine && last === result.lastOrNull() && last.paidAt >= 0 && last.money.isEmpty() &&
                last.people.isNotEmpty() && s.people.isEmpty() && s.pure && s.money.size == 1) {
                last.money = s.money
                last.to = s.to
                previous = last
                continue
            }
            // "Thuê sân 600k. Đi: A, B": the list shares the amount before it.
            if (s.roster && s.money.isEmpty() && s.people.isNotEmpty()) {
                val bill = result.lastOrNull()?.takeIf { it.money.size == 1 && it.people.isEmpty() && !it.distributive && it.paysAt < 0 }
                if (bill != null) {
                    bill.split = true
                    bill.shares = s.shares
                    bill.people = s.people
                    bill.to = s.to
                    open = bill
                    continue
                }
            }
            // "Đặt phòng Đà Lạt 2tr4: A B C": the figure is the bill of the two or more listed after it.
            if (s.money.isEmpty() && s.pure && s.people.size > 1 && s.people.all { it.ids.isNotEmpty() } && last === result.lastOrNull()) {
                val bill = last?.takeIf { it.money.size == 1 && !it.distributive && it.paysAt < 0 && !s.negated &&
                    (it.people.isEmpty() || it.colon && it.people.all { p -> p.ids.isEmpty() }) }
                if (bill != null) {
                    bill.split = true
                    bill.people = s.people
                    bill.to = s.to
                    open = bill
                    continue
                }
            }
            // "…, trừ Trang", "Trang không ăn"
            val out = s.excluded + if (s.negated && s.money.isEmpty()) s.people else emptyList()
            if (open != null && s.money.isEmpty() && out.isNotEmpty()) {
                open.people.removeAll { p -> out.any { it.key == p.key } }
                continue
            }
            val namesOnly = s.people.isNotEmpty() && s.money.isEmpty() && !s.distributive && !s.sameAs && !s.negated &&
                !s.treat && s.paidAt < 0 && !s.food
            // "…, Huy, và mình"
            if (s.me && s.pure && s.people.isEmpty() && s.money.isEmpty() && open != null) {
                open.withMe = true
                continue
            }
            if (namesOnly) {
                val target = open
                if (target != null && s.pure) {
                    target.people.addAll(s.people)
                    target.to = s.to
                    target.withMe = target.withMe || s.withMe
                }
                else if (s.pure || s.roster) pending += s
                continue
            }
            open = null
            // "Đi gồm: A, B. Hết 600k": the list came before the bill.
            if (s.total && s.people.isEmpty() && s.money.size == 1 && pending.any { it.roster }) s.split = true
            if (pending.isNotEmpty()) {
                val last = pending.last()
                val listed = s.money.isNotEmpty() || s.distributive
                val joins = listed && (s.distributive || s.people.isEmpty() && (!s.newLine || last.colon) || s.people.isNotEmpty() && !s.newLine)
                if (joins) s.people = pending.flatMapTo(mutableListOf()) { it.people }.apply { addAll(s.people) }
                if (joins) pending.clear() else flush()
            }
            result += s
            if (s.distributive || unitPriced(s) && counted(s)) open = s
        }
        flush()
        return result
    }

    private fun emit(s: Segment) {
        val people = s.people.distinctBy { it.key }
        val values = s.money
        val raw = raw(s.from, s.to)
        val description = description(s)
        fun line(who: Who?, role: TextLineRole, value: Long?, reason: String? = null) =
            Draft(raw, who, role, value, description, reason).also { out += it; if (s.from < s.to) it.place = t[s.from].start until t[s.to - 1].end }
        fun remember() = people.forEach { everyone[it.key] = it; current = it }

        if (s.treat) {
            leftOut += people.map { it.key }
            explained += values.map { it.from }
            return
        }
        if (s.negated) leftOut += people.map { it.key }
        leftOut += (s.excluded + s.after).map { it.key }
        val count = s.count
        if (count != null) {
            val price = s.money.single().vnd
            explained += s.money.single().from
            people.forEach { who ->
                val total = price?.takeIf { count > 0 && it <= Long.MAX_VALUE / 99 }?.times(count)
                line(who, OBLIGATION, total, if (total == null) "Mấy phần?" else null).counted = true
            }
            remember()
            return
        }
        if (s.roster && people.size > 1 && !s.each) s.split = true
        val owner = listOwner.takeIf { people.isEmpty() && s.from > 0 && t[s.from - 1].kind != Kind.NEWLINE }
        if (owner == null) listOwner = null

        if (s.sameAs) {
            val source = s.after.firstOrNull() ?: out.lastOrNull { it.who != null && it.who?.key != people.firstOrNull()?.key }?.who
            val targets = people.ifEmpty { listOfNotNull(current) }
            if (targets.isEmpty()) line(null, UNRESOLVED_RELATION, null, NO_SAME)
            targets.forEach { line(it, UNRESOLVED_RELATION, null, NO_SAME).source = source.takeIf { values.isEmpty() } }
            remember()
            return
        }

        if (values.isEmpty()) {
            when {
                s.negated -> Unit
                // "ứng 250k, chia 5": nobody named to share it.
                s.split && s.shares != null && people.isEmpty() -> out.lastOrNull { it.role == BILL_TOTAL || it.pays }?.reason = "Chia cho ai?"
                s.split && people.isNotEmpty() -> {
                    val total = out.lastOrNull { it.role == BILL_TOTAL || it.pays }
                    if (total?.value != null) {
                        total.billContext = true
                        // "chia đều Minh, Huy" says nothing about what was eaten; the bill before it does.
                        divide(s, people, total.value!!, total) { who, v, reason -> line(who, OBLIGATION, v, reason).also { if (description == SPLIT && total.description != DEFAULT) it.description = total.description } }
                    } else people.forEach { line(it, OBLIGATION, null, "Chưa rõ số tiền") }
                }
                s.paidAt >= 0 -> {
                    val targets = people.ifEmpty { listOfNotNull(current).takeIf { !s.newLine || w(s.paidAt).length == 1 }.orEmpty() }
                    targets.forEach { who ->
                        val owed = out.filter { it.who?.key == who.key && it.role == OBLIGATION }.singleOrNull()?.value
                        line(who, PAYMENT_CLAIM, owed, if (owed == null) "Đã gửi bao nhiêu?" else null)
                    }
                }
                w(s.from - 1) == "lại" && w(s.from - 2) == "còn" -> people.forEach { line(it, OBLIGATION, null, "Chưa có số tiền") }
                people.isNotEmpty() && s.food -> people.forEach { line(it, OBLIGATION, null, "Chưa có số tiền") }
            }
            remember()
            return
        }

        if (s.discount) {
            val targets = people.ifEmpty { listOf(current) }
            targets.forEach { line(it, OBLIGATION, null, "Có giảm giá, hãy nhập số phải trả") }
            remember()
            return
        }

        val first = values[0]
        val value = first.vnd
        if (s.writerPays && people.isNotEmpty() && value != null && !s.split) {
            // "mình trả Lan 50k": money going the other way.
            people.forEach { line(it, OBLIGATION, value, "Ai đang nợ ai?") }
            return
        }
        if (s.paysAt >= 0 && !s.each && value != null && (people.size == 1 || people.isEmpty() && (s.me || s.writerPays))) {
            line(people.firstOrNull(), OBLIGATION, value).also {
                it.pays = true
                it.writer = people.isEmpty()
                it.advance = s.advance
                it.billContext = s.split || s.billWords
                it.paidAll = s.paidAll
                if (s.forAll) {
                    it.advance = true
                    it.paidAll = true
                }
            }
            // The payer owes nothing to themselves, so they are not one of "everyone".
            current = null
            return
        }
        // "mình 45k" is the writer's own share.
        if (s.me && people.isEmpty() && !s.distributive && !s.withMe && !s.total && w(s.from) in me) {
            explained += values.map { it.from }
            own += values
            return
        }

        // "3 suất 35k/suất: A, B, C" is one each.
        if (value != null && people.size > 1 && unitPriced(s) && countOf(s) == people.size) s.each = true

        if (s.split && !s.each && value != null) {
            val sharers = people.ifEmpty { if (s.extra && out.size < MAX_LINES) everyone.values.toList() else emptyList() }
            val bill = if (s.extra && people.isEmpty()) null else line(null, BILL_TOTAL, value)
            if (sharers.isEmpty()) {
                if (bill != null) bill.reason = "Chia cho ai?"
                else { line(null, OBLIGATION, value); return }
            } else divide(s, sharers, value, bill) { who, v, reason -> line(who, OBLIGATION, v, reason) }
            if (people.isNotEmpty()) remember()
            return
        }

        if (s.each && value != null) {
            // "600k chia ra mỗi người 200k": the figure beside "mỗi" is each one's, another is the bill.
            val apiece = values.firstOrNull { a -> (a.from - 3 until a.from).any { w(it) == "mỗi" || w(it) == "moi" } } ?: first
            values.firstOrNull { it !== apiece && s.split }?.let { line(null, BILL_TOTAL, it.vnd) }
            val value = apiece.vnd ?: value
            // shortcut: repeated "everyone adds" text stops at a cap instead of growing quadratically.
            val targets = people.ifEmpty { if (out.size < MAX_LINES) everyone.values.toList() else emptyList() }
            if (targets.isEmpty()) line(null, OBLIGATION, value, "Cần chọn người")
            targets.forEach { who ->
                val row = line(who, OBLIGATION, value)
                if (countOf(s) != people.size) quantity(row, s, s.from, apiece, s.to)
                if (s.paidAt >= 0) line(who, PAYMENT_CLAIM, row.value)
            }
            if (people.isNotEmpty()) remember()
            return
        }

        if (s.total && people.isEmpty()) {
            line(null, BILL_TOTAL, value, if (value == null) "Kiểm tra lại số tiền" else null)
            return
        }

        if (people.size > 1) {
            people.forEach { line(it, OBLIGATION, null, "Mỗi người hay tổng cộng?") }
            remember()
            return
        }

        val start = w(s.from).let { if (it in listOf("-", "•", "*", "+")) w(s.from + 1) else it }
        val inherits = t[s.from].kind != Kind.WORD || start in continuation || values[0].from == s.from
        val nickname = if (people.isEmpty() && owner == null) nickname(s) else null
        val who = people.firstOrNull() ?: nickname ?: owner ?: current?.takeIf { inherits }
        if (who == null && people.isEmpty()) current = null

        // "45k+30k=75k": the sum is not another debt.
        var items = values
        var wrongSum = false
        // "50k (cơm 35k + nước 15k)": the parts of one figure.
        if (values.size > 2 && (values[0].to until values[1].from).any { w(it) == "(" } &&
            values[0].vnd == values.drop(1).sumOf { it.vnd ?: 0 }) {
            items = values.take(1)
            explained += values.drop(1).map { it.from }
        } else if (values.size > 2 || values.size == 2 && w(values[0].from - 1) != "=") {
            val last = values.last()
            if (w(last.from - 1) == "=") {
                items = values.dropLast(1)
                wrongSum = items.sumOf { it.vnd ?: 0 } != last.vnd
                explained += last.from
            }
        }
        items.forEachIndexed { k, amount ->
            val before = if (k == 0) s.from else items[k - 1].to
            val after = if (k == items.lastIndex) s.to else items[k + 1].from
            val role = when {
                // "trả trước 200k còn 150k": only what follows "còn" is left.
                s.check && (amount.from > s.checkAt || items.none { it.from > s.checkAt }) -> REMAINING_CHECK
                s.paidAt >= 0 && s.paidAt < amount.from && s.paidAt >= before -> PAYMENT_CLAIM
                s.claimAt >= 0 && s.claimAt < amount.from && s.claimAt >= before -> PAYMENT_CLAIM
                else -> OBLIGATION
            }
            val row = line(who, role, amount.vnd, when {
                amount.vnd == null -> "Kiểm tra lại số tiền"
                s.weOwe -> "Ai đang nợ ai?"
                wrongSum -> "Tổng cộng không khớp"
                else -> null
            })
            if (items.size > 1) row.description = clean(raw(amount.to, after)).ifBlank { clean(raw(before, amount.from)) }.ifBlank { DEFAULT }
            if (role == OBLIGATION) quantity(row, s, before, amount, after)
            if (role == OBLIGATION && row.value != null && (s.ticked || s.paidAt >= amount.to && s.paidAt < after)) {
                line(who, PAYMENT_CLAIM, row.value)
            }
        }
        if (who != null && people.isNotEmpty() && s.colon && s.food) listOwner = who
        else if (owner != null) listOwner = owner
        if (who != null) { everyone[who.key] = who; current = who }
    }

    /**
     * The last look, whatever the wording was: a named person or a written figure that no line accounts for, or a
     * debt as big as everyone else's together, means the message was not understood.
     */
    fun selfCheck(drafts: MutableList<Draft>, payer: String?) {
        fun doubt(reason: String) = drafts.forEach { if (it.role != PAYMENT_CLAIM && it.reason == null) it.reason = reason }
        val figures = allMoney.filter { it.from !in explained && it.vnd != null }
        val written = drafts.flatMap { d -> listOfNotNull(d.value, d.ambiguity?.rawAmountVnd) }.toMutableList()
        if (figures.any { !written.remove(it.vnd) && it.vnd !in drafts.map { d -> d.value } }) {
            doubt("Có số tiền chưa tính")
            if (drafts.isEmpty()) drafts += Draft(text, null, OBLIGATION, null, "Khoản nợ", "Có số tiền chưa tính")
        }
        // Shares of one bill while another figure belongs to nobody: probably both were to be shared.
        if (drafts.any { it.shared } && drafts.any { it.role == OBLIGATION && it.who == null && it.value != null }) doubt("Có số tiền chưa tính")
        val there = drafts.mapNotNull { it.who?.key }.toHashSet()
        val missing = named.values.filter { it.key !in there && it.key !in leftOut && !sameName(it.name, payer) }
        if (missing.isNotEmpty() && allMoney.isNotEmpty()) {
            doubt("Có người chưa được tính")
            missing.forEach { drafts += Draft(text, it, OBLIGATION, null, "Khoản nợ", "Chưa rõ số tiền") }
        }
        val debts = drafts.filter { it.role == OBLIGATION && it.who != null && it.value != null }
        // The bill is usually written first: "Sơn trả 720k, Quân 180k, …".
        debts.firstOrNull()?.takeUnless { it.counted }?.let { d ->
            val others = debts.filter { it.who!!.key != d.who!!.key }
            if (others.map { it.who!!.key }.distinct().size > 1 && d.value!! >= others.sumOf { it.value!!.coerceAtMost(MAX_VND) })
                d.reason = d.reason ?: "Phải cả bill không?"
        }
    }

    /** "bchau 40k": nobody saved, but nothing else a lowercase unaccented word before an amount could be. */
    private fun nickname(s: Segment): Who? {
        val word = t[s.from]
        val plain = word.kind == Kind.WORD && word.w.length >= 3 && word.w.all { it in 'a'..'z' } && word.w.any { it in "aeiouy" }
        if (!plain || s.money.size != 1 || s.money[0].from != s.from + 1) return null
        if (syllable.matches(word.w) || word.w in borrowed || word.w in notNames) return null
        val trailing = (s.money[0].to until s.to).all { t[it].kind != Kind.WORD || w(it) in fillers || w(it) == "thui" }
        return Who(word.text, emptyList()).takeIf { trailing }
    }

    private fun divide(s: Segment, people: List<Who>, total: Long, bill: Draft?, line: (Who, Long?, String?) -> Unit) {
        explained += s.money.map { it.from }
        val before = out.size
        val count = people.size + if (s.withMe) 1 else 0
        val mismatch = s.shares != null && s.shares != count
        val share = total / count
        val remainder = total % count
        people.forEachIndexed { i, who ->
            line(who, if (mismatch) null else share + if (i < remainder) 1 else 0,
                if (mismatch) "Chia ${s.shares} nhưng có $count người" else null)
        }
        out.drop(before).forEach { it.shared = true }
        if (s.withMe) {
            writerShares = true
            bill?.ownShare = total - people.size * share - minOf(remainder, people.size.toLong())
            bill?.each = share
        }
    }

    /** "2 ly 30k" could be each or all; "30k/ly", "x 45k" and "mỗi cái 20k" are clearly each. */
    private fun quantity(row: Draft, s: Segment, from: Int, amount: Amount, to: Int) {
        val value = amount.vnd ?: return
        var count: String? = null
        var unit = false
        var eaten = false
        for (i in from until to) {
            if (i >= amount.from && i < amount.to) continue
            val x = w(i)
            val n = if (t[i].kind == Kind.NUM) x else digitWords[x]?.toString()
            if (n != null && n != "1" && i + 1 != amount.from && w(i + 1) in units) {
                // "ăn 2 bát phở 90k": what follows the dish is the price of the whole line.
                // A meal that would cost under 20k a portion was priced each.
                val cheapMeal = w(i + 1) in meals && value / maxOf(1, n.toIntOrNull() ?: 1) < 20_000
                // "2 suất 90k": nothing but the measure between the count and the price.
                if (i < amount.from && !cheapMeal && ((i + 2 == amount.from || w(i + 1) in meals && amount.from - i <= 5) && value / maxOf(1, n.toIntOrNull() ?: 1) >= 20_000 ||
                    (from until i).any { w(it) in eating })) eaten = true
                count = n
            }
            // "x 2" counts; "2 suất x 45k" only says the price is for each.
            if ((x == "x" || x == "×") && t.getOrNull(i + 1)?.kind == Kind.NUM) {
                if (i + 1 != amount.from) count = w(i + 1)
                unit = true
            }
            if ((x == "/" || x == "mỗi" || i >= amount.to && (x == "một" || x == "1")) && w(i + 1) in countedNouns) unit = true
        }
        if (count == null || eaten && !unit) return
        try {
            val q = count.toIntOrNull()?.takeIf { it > 0 } ?: throw ArithmeticException()
            val total = MoneyVnd.safeMulVnd(value, q.toLong())
            if (unit) {
                row.value = total
                row.times = q
                explained += amount.from
            }
            else {
                row.role = AMBIGUOUS_QUANTITY
                row.ambiguity = QuantityAmbiguity(q, value, total, value)
                row.reason = "Giá mỗi phần hay tổng?"
                row.value = null
            }
        } catch (_: ArithmeticException) {
            row.reason = "Số lớn quá"
            row.value = null
        }
    }

    /** What is left of the clause once the person and the money are taken out. */
    private fun description(s: Segment): String {
        val skip = HashSet<Int>()
        s.money.forEach { a -> for (i in a.from until a.to) skip += i }
        var i = s.from
        while (i < s.to) {
            val name = names.at(t, i)
            val end = name?.first ?: if (s.people.any { it.ids.isEmpty() && it.name.startsWith(t[i].text) }) i + 1 else i
            if (end > i && i !in skip) { for (k in i until end) skip += k; i = end } else i++
        }
        if (s.paysAt >= 0) skip += s.paysAt
        // "chia 3 người: tôi, Huy và Lan" says who shares, not what they had.
        fun aboutSharing(i: Int) = w(i) in listOf("chia", "đều", "cho", "ra") || s.withMe && w(i) in me ||
            t[i].kind == Kind.NUM && w(i + 1) in heads || w(i) in heads && t.getOrNull(i - 1)?.kind == Kind.NUM
        var kept = (s.from until s.to).filter { it !in skip && w(it) !in fillers && w(it) !in titles && !(s.split && aboutSharing(it)) }
        if (s.split) kept = kept.dropWhile { w(it) in connectors }.dropLastWhile { w(it) in connectors }
        return clean(kept.joinToString(" ") { t[it].text }).ifBlank { if (s.split) SPLIT else DEFAULT }
    }

    private fun clean(part: String) = part.trim { !it.isLetterOrDigit() }.removePrefix("thêm ").trim()

    private companion object {
        const val DEFAULT = "Khoản nợ"
        const val SPLIT = "Chia đều"
        const val NO_SAME = "Chưa rõ bằng khoản nào, hãy nhập số tiền"
        const val MAX_LINES = 2000
    }
}
