package com.cucno.feature.nlp

import java.text.Normalizer

/** One word, number or mark of the message. [w] is the lowercase composed form used for matching. */
internal class Token(val text: String, val w: String, val start: Int, val end: Int, val kind: Kind, val spaced: Boolean)

internal enum class Kind { WORD, NUM, MARK, NEWLINE }

// Hand-written so that hostile input stays linear and can't overflow a regex stack.
internal fun tokenize(text: String): List<Token> {
    val tokens = ArrayList<Token>()
    var i = 0
    var spaced = true
    fun letter(c: Char) = c.isLetter() || Character.getType(c) == Character.NON_SPACING_MARK.toInt()
    while (i < text.length) {
        val c = text[i]
        if (c != '\n' && c.isWhitespace()) { spaced = true; i++; continue }
        var end = i + 1
        val kind = when {
            c == '\n' -> Kind.NEWLINE
            c in '0'..'9' -> {
                while (end < text.length && (text[end] in '0'..'9' ||
                        (text[end] in ".,/:" && end + 1 < text.length && text[end + 1] in '0'..'9'))) end++
                Kind.NUM
            }
            letter(c) -> { while (end < text.length && letter(text[end])) end++; Kind.WORD }
            else -> Kind.MARK
        }
        val part = text.substring(i, end)
        val lower = if (kind == Kind.WORD) Normalizer.normalize(part, Normalizer.Form.NFC).lowercase() else part
        tokens += Token(part, lower, i, end, kind, spaced)
        spaced = kind == Kind.NEWLINE
        i = end
    }
    return tokens
}

/** An amount of money found at tokens [from] until [to]; [vnd] is null when it is too large to hold. */
internal class Amount(val from: Int, val to: Int, val vnd: Long?)

private fun words(text: String) = text.split(' ').toHashSet()
private val thousandsMark = Regex("[1-9]\\d{0,2}([.,]\\d{3})+")
private val placeWords = words("số so phòng bàn tầng nhà ngõ hẻm quận lúc ngày tháng năm kỳ ky ca")

internal val digitWords = mapOf(
    "một" to 1, "mốt" to 1, "mot" to 1, "hai" to 2, "ba" to 3, "bốn" to 4, "bon" to 4, "tư" to 4, "tu" to 4,
    "năm" to 5, "nam" to 5, "lăm" to 5, "lam" to 5, "nhăm" to 5, "sáu" to 6, "sau" to 6, "bảy" to 7, "bẩy" to 7,
    "bay" to 7, "tám" to 8, "tam" to 8, "chín" to 9, "chin" to 9)
private val tenWords = words("mười muoi")
private val tensWords = words("mươi muoi")
private val dozenWords = words("chục chuc")
private val hundredWords = words("trăm tram")
private val thousandWords = words("k nghìn ngàn nghin ngan")
private val millionWords = words("tr triệu trieu củ")
private val dongWords = words("đ ₫ vnd vnđ đồng")
private val halfWords = words("rưỡi ruoi")
// "1 lít" is slang for 100k, unless it is a litre of one of these.
private val liquids = words("xăng xang dầu dau nước nuoc sữa sua bia rượu ruou mắm mam mật mat tương nhớt cồn")

internal val countedNouns = words("ly cái suất phần tô bát chén ổ lon chai vé cốc hộp người đứa bạn ng nguoi dua cai suat phan " +
    "phút giờ h ngày tháng năm tuổi km kg đêm lần bữa món con gói trái quả cuốn hũ bịch dĩa đĩa thùng xiên viên ae mem que cây miếng chiếc combo")
private val notMoneyBefore = words("stk sdt sđt tk vcb tcb acb vietcombank techcombank mbbank momo " +
    "mã số so phòng bàn tầng nhà ngõ hẻm quận lúc ngày tháng năm kỳ ky ca wifi khẩu khau pass")

internal fun amounts(t: List<Token>): List<Amount> {
    val found = ArrayList<Amount>()
    var i = 0
    while (i < t.size) {
        val skip = notMoney(t, i)
        if (skip > i) { i = skip; continue }
        val amount = amountAt(t, i)
        if (amount == null) i++ else { found += amount; i = amount.to }
    }
    return found
}

/** Dates, times, phone and account numbers: returns where they end, or [i] when this is none of those. */
private fun notMoney(t: List<Token>, i: Int): Int {
    val x = t[i]
    if (x.kind != Kind.NUM) return i
    if ('/' in x.text || ':' in x.text) return i + 1
    val next = t.getOrNull(i + 1)
    if (next != null && !next.spaced && next.w in listOf("h", "g")) {
        val minutes = t.getOrNull(i + 2)
        return if (minutes?.kind == Kind.NUM && !minutes.spaced) i + 3 else i + 2
    }
    if (hasUnit(t, i + 1)) return i
    // "T12" is a month.
    if (!x.spaced && t.getOrNull(i - 1)?.w == "t") return i + 1
    var before = i - 1
    while (before >= 0 && (t[before].kind == Kind.MARK || t[before].w in listOf("mình", "tui", "t", "của", "là"))) before--
    val label = t.getOrNull(before)?.w
    // "T12" is a month.
    // "phòng 302" is a room, "phòng 2.000.000" is its rent.
    val written = thousandsMark.matches(x.text)
    val account = label in notMoneyBefore && !(written && label in placeWords) || label == "đơn" && t.getOrNull(before - 1)?.w == "mã" ||
        (label == "khoản" || label == "khoan") && t.getOrNull(before - 1)?.w in listOf("tài", "tai") ||
        label in listOf("thoại", "thoai") && t.getOrNull(before - 1)?.w in listOf("điện", "dien")
    // "9704 2222 3333": money is never written as a row of bare groups.
    val grouped = (i..i + 2).all { k -> t.getOrNull(k)?.let { it.kind == Kind.NUM && it.text.length in 3..4 } == true && !hasUnit(t, k + 1) }
    if (!account && !grouped && !(x.text.length > 1 && x.text[0] == '0')) return i
    var end = i + 1
    while (end < t.size && (t[end].kind == Kind.NUM || t[end].w == "." || t[end].w == "-") && !hasUnit(t, end + 1)) end++
    return end
}

private fun hasUnit(t: List<Token>, i: Int): Boolean {
    val w = t.getOrNull(i)?.w ?: return false
    return w in thousandWords || w in millionWords || w in dongWords || w in dozenWords || w in hundredWords
}

/** A number below a hundred written in words; returns the value, the end and whether only a number reads like that. */
private fun tens(t: List<Token>, i: Int): Triple<Long, Int, Boolean>? {
    val w = t.getOrNull(i)?.w ?: return null
    fun unit(at: Int) = t.getOrNull(at)?.w?.let(digitWords::get)
    if (w in tenWords) return unit(i + 1)?.let { Triple(10L + it, i + 2, true) } ?: Triple(10L, i + 1, true)
    val d = digitWords[w] ?: return null
    val next = t.getOrNull(i + 1)?.w
    if (next != null && (next in tensWords || next in dozenWords))
        return unit(i + 2)?.let { Triple(d * 10L + it, i + 3, true) } ?: Triple(d * 10L, i + 2, true)
    val second = next?.let(digitWords::get)
    // "bốn lăm", "bốn hai nghìn"
    if (second != null && (next == "lăm" || next == "nhăm" || t.getOrNull(i + 2)?.w in thousandWords))
        return Triple(d * 10L + second, i + 2, true)
    return Triple(d.toLong(), i + 1, false)
}

private fun hundreds(t: List<Token>, i: Int): Triple<Long, Int, Boolean>? {
    val w = t.getOrNull(i)?.w ?: return null
    val at = when {
        // A bare hundred needs its accent or "rưỡi": "tram" is also the name Trâm.
        w in hundredWords && (w == "trăm" || t.getOrNull(i + 1)?.w in halfWords) -> i
        digitWords[w] != null && t.getOrNull(i + 1)?.w in hundredWords -> i + 1
        else -> return tens(t, i)
    }
    val base = (if (at == i) 1L else digitWords.getValue(w).toLong()) * 100
    val next = t.getOrNull(at + 1)?.w
    if (next in halfWords) return Triple(base + 50, at + 2, true)
    if (next in listOf("linh", "lẻ")) digitWords[t.getOrNull(at + 2)?.w]?.let { return Triple(base + it, at + 3, true) }
    val rest = tens(t, at + 1) ?: return Triple(base, at + 1, true)
    return Triple(base + if (rest.first < 10) rest.first * 10 else rest.first, rest.second, true)
}

/** "1.2M" is millions; a small or separate "m" is not. */
private fun unitAt(t: List<Token>, i: Int): String? = t.getOrNull(i)?.let { if (it.text == "M" && !it.spaced) "tr" else it.w }

private val vagueCounts = words("mấy vài may vai nửa bao nhiêu")
/** Whether the number before place [i] counts things ("2 ly") instead of being money. */
private fun counts(t: List<Token>, i: Int) = t.getOrNull(i)?.w.let { it in countedNouns || it in thousandWords || it in millionWords || it == "%" }

private fun amountAt(t: List<Token>, i: Int): Amount? {
    val first = t[i]
    var number: java.math.BigDecimal
    var end: Int
    var structured = false
    var spelled = false
    if (first.kind == Kind.NUM) {
        val parts = first.text.split('.', ',')
        val next = unitAt(t, i + 1)
        val scaled = next != null && (next in thousandWords || next in millionWords)
        // "1.200k" groups thousands; "1.250tr" is a decimal.
        val grouped = parts.drop(1).all { it.length == 3 } && next !in millionWords
        val text = when {
            parts.size == 1 -> first.text
            grouped -> parts.joinToString("")
            scaled && parts.size == 2 && parts[1].length <= 3 -> "${parts[0]}.${parts[1]}"
            else -> return null
        }
        if (text.length > 15) return Amount(i, i + 1, null)
        number = text.toBigDecimal()
        end = i + 1
    } else if (first.kind == Kind.WORD) {
        val unit = t.getOrNull(i + 1)?.w
        // "nửa củ", "triệu tám", "chục ngàn"
        if ((first.w == "nửa" || first.w == "nua") && unit in millionWords) return Amount(i, i + 2, 500_000)
        if (first.w in dozenWords && unit in thousandWords) return Amount(i, i + 2, 10_000)
        if (first.w == "triệu" || first.w == "củ") {
            val tail = if (unit in halfWords) 5 else unit?.let(digitWords::get)
            return if (tail == null || counts(t, i + 2) || i > 0 && t[i - 1].w in vagueCounts) null else Amount(i, i + 2, 1_000_000L + tail * 100_000)
        }
        val read = hundreds(t, i) ?: return null
        number = read.first.toBigDecimal()
        end = read.second
        structured = read.third
        spelled = true
    } else return null

    var scale = 1
    var unit = t.getOrNull(end)?.w
    if (unit != null && unit in dozenWords) { number *= 10.toBigDecimal(); end++; structured = true }
    else if (unit != null && unit in hundredWords) {
        number *= 100.toBigDecimal(); end++; structured = true
        val tail = t.getOrNull(end)
        if (tail?.w in halfWords) { number += 50.toBigDecimal(); end++ }
        // "1 trăm 2", "1 trăm lẻ 8 ngàn", "2 trăm 50k"
        else if (tail?.kind == Kind.NUM && tail.text.length <= 2 && t.getOrNull(end + 1)?.w.let { it !in countedNouns && it !in millionWords && it != "%" && it !in dongWords }) {
            number += (if (tail.text.length == 1) tail.text.toInt() * 10 else tail.text.toInt()).toBigDecimal(); end++
        } else if (tail?.w in listOf("lẻ", "le") && t.getOrNull(end + 1)?.let { it.kind == Kind.NUM && it.text.length == 1 } == true) {
            number += t[end + 1].text.toBigDecimal(); end += 2
        }
    }
    unit = unitAt(t, end)
    var extra = 0L
    when {
        unit == null -> Unit
        unit == "xị" || unit == "lít" -> {
            val next = t.getOrNull(end + 1)
            if (unit == "lít" && next?.w in liquids) return null
            scale = 100_000
            end++
            if (next?.w in halfWords) { extra = 50_000; end++ }
            // "1 lít 2" is 120k.
            else if (next?.kind == Kind.NUM && next.text.length == 1 && !counts(t, end + 1)) { extra = next.text.toLong() * 10_000; end++ }
        }
        unit in thousandWords -> {
            scale = 1_000
            end++
            val tail = t.getOrNull(end)
            if (tail?.w in halfWords) { extra = 500; end++ }
            else if (tail != null && !tail.spaced && tail.kind == Kind.NUM && tail.text.length == 1) { extra = tail.text.toLong() * 100; end++ }
            // "hai trăm mười hai nghìn năm trăm"
            else if (spelled && t.getOrNull(end + 1)?.w in hundredWords) digitWords[tail?.w]?.let { extra = it * 100L; end += 2 }
        }
        unit in millionWords -> {
            scale = 1_000_000
            end++
            val tail = t.getOrNull(end)
            val after = t.getOrNull(end + 1)
            if (tail?.w in halfWords) { extra = 500_000; end++ }
            else if (tail?.kind == Kind.NUM && tail.text.length <= 3 && tail.text.all { it in '0'..'9' }) {
                val n = tail.text.toLong()
                if (after?.w in thousandWords) { extra = n * 1_000; end += 2 }
                else if (after?.w !in countedNouns && (!tail.spaced || tail.text.length == 1)) {
                    extra = n * if (tail.text.length == 1) 100_000 else if (tail.text.length == 2) 10_000 else 1_000
                    end++
                }
            } else if (tail?.kind == Kind.WORD) hundreds(t, end)?.let { (n, to, _) ->
                extra = if (n < 10) n * 100_000 else n * 1_000
                end = if (t.getOrNull(to)?.w in thousandWords) to + 1 else to
            }
        }
        unit in dongWords || unit == "d" && !t[end].spaced -> { scale = -1; end++ }
    }
    val value = if (scale > 0) number * scale.toBigDecimal() else number
    if (scale == 1) {
        if (spelled && !structured) return null
        if (value < 1000.toBigDecimal()) {
            val next = t.getOrNull(end)?.w
            val day = next == "bữa" && t.getOrNull(end + 1)?.w in listOf("hổm", "trước", "nay", "qua", "đó", "hôm", "kia")
            if (value < 10.toBigDecimal() || next != null && !day && (next in countedNouns || next == "%")) return null
        }
    }
    var vnd = value + extra.toBigDecimal()
    if (scale == 1 && vnd < 1000.toBigDecimal()) vnd *= 1000.toBigDecimal()
    if (vnd.signum() == 0) return Amount(i, end, null)
    return Amount(i, end, try { vnd.longValueExact() } catch (_: ArithmeticException) { null })
}
