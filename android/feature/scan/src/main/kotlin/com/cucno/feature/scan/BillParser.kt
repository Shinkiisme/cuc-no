package com.cucno.feature.scan

import com.cucno.core.domain.model.BillCharge
import com.cucno.core.domain.model.BillDraft
import com.cucno.core.domain.model.BillItem
import com.cucno.core.domain.model.OcrLine
import com.cucno.core.domain.model.Person
import com.cucno.core.domain.model.foldName
import com.cucno.core.domain.model.sameName
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.tan

/** Turns recognised lines into items, charges and the paid total. */
object BillParser {
    fun parse(lines: List<OcrLine>, people: List<Person> = emptyList()): BillDraft =
        runCatching { read(rows(lines.filter { it.text.isNotBlank() }), people) }
            .getOrDefault(BillDraft(emptyList(), emptyList()))

    private class Cell(val line: OcrLine, val y: Double, val height: Double) {
        val x = (line.left + line.right) / 2.0
    }

    /** Groups lines that sit at the same height once the photo's tilt is taken out. */
    private fun rows(lines: List<OcrLine>): List<List<Cell>> {
        if (lines.isEmpty()) return emptyList()
        val typical = lines.map { it.bottom - it.top }.sorted()[lines.size / 2].coerceAtLeast(1)
        fun level(line: OcrLine, slope: Double) =
            (line.top + line.bottom) / 2.0 - (line.left + line.right) / 2.0 * slope
        fun apart(a: OcrLine, b: OcrLine) = a.right <= b.left + typical / 2 || b.right <= a.left + typical / 2
        val pairs = lines.indices.flatMap { i ->
            (i + 1 until lines.size).map { lines[i] to lines[it] }
        }.filter { (a, b) -> apart(a, b) && abs(a.top - b.top) < typical * 6 }
        // The tilt is the angle at which the most neighbours line up; 0 is tried first so it wins ties.
        val slope = (0..32).flatMap { listOf(it * 0.25, -it * 0.25) }
            .map { tan(Math.toRadians(it)) }
            .maxBy { slope ->
                pairs.sumOf { (a, b) ->
                    val miss = abs(level(a, slope) - level(b, slope)) / (typical * 0.35)
                    if (miss < 1) 1 - miss * miss else 0.0
                    // A steeper fit must earn it: on a short bill a header lines up with the dish below by chance.
                } - abs(atan(slope)) * 4
            }
        val cells = lines.map {
            // An upright box around tilted text is taller than the text by its width times the slope.
            val height = (it.bottom - it.top - (it.right - it.left) * abs(slope)).coerceAtLeast(typical * 0.6)
            Cell(it, level(it, slope), height)
        }.sortedBy { it.y }
        val rows = mutableListOf<MutableList<Cell>>()
        for (cell in cells) {
            val row = rows.lastOrNull()?.takeIf { row ->
                row.all { apart(it.line, cell.line) } &&
                    row.minOf { abs(it.y - cell.y) } < minOf(cell.height, row.maxOf { it.height }) * 0.55
            }
            if (row != null) row += cell else rows += mutableListOf(cell)
        }
        return rows.map { row -> row.sortedBy { it.x } }
    }

    private class Num(val value: Long, val money: Boolean, val x: Double, val negative: Boolean, val times: Boolean)

    private class Row(val name: String, val nums: List<Num>, val text: String, val height: Double) {
        val folded = foldName(text)
        val label = foldName(name.lowercase().replace(lookalike, " "))
        val moneys = nums.filter { it.money }
        /** Quantity × unit price = amount: certainly something that was bought, whatever its name says. */
        val bought = nums.filter { !it.money && it.value in 1..99 }
            .any { q -> moneys.any { a -> moneys.any { u -> u !== a && u.value * q.value == a.value } } }
    }

    private val spacedThousands = Regex("(?<![\\d.,])(\\d{1,3}) (000|[05]00)(?!\\d)")
    private val looseSeparator = Regex("(?<=\\d) ?([.,]) ?(?=[\\dOoe]{3}(?![\\dOoe]))")
    private val times = Regex("(?i)(?<=\\d)\\s*[x×*]\\s*(?=[\\dOolI])")
    private val numberLike = Regex("(?i)^[-−–+(]?₫?([\\dOoIl|S][\\dOoIl|Se.,]*?)(k|[đĐd₫]{1,2}|vnd|vnđ)?\\)?$") // The reader often sees one "đ" as "dđ".
    private val grouped = Regex("\\d{1,3}([.,]\\d{3})+([.,]00)?")
    private val percent = Regex("\\d+([.,]\\d+)?\\s*%")
    private val wholeQuantity = Regex("(?<![\\d.,])(\\d{1,2})[.,]0{1,2}(?=\\s*[x×@])")
    private val at = Regex("(?<=\\d)\\s*@\\s*(?=\\d)")
    private val quantityWord = Regex("(?i)\\b(sl|số lượng)\\b\\s*[:.]?\\s*(?=\\d)")
    // Struck-through prices come out as "35-000đ" or "40.0006ể".
    private val struckDash = Regex("(?<=\\d)-(?=000[đd₫])")
    private val struckTail = Regex("(?<=\\d[.,]000)\\d\\p{L}{1,2}(?=\\s|$)")
    // Zeros of a thousands group read as brackets: "36,(00".
    private val bracketZero = Regex("(?<=\\d[.,])[()](?=00)")
    // Shops print the barcode in the name's line or on the line of numbers under it.
    private val barcode = Regex("\\d{8,}")
    // What a shop's unit column says; a row with only this and numbers belongs to the name above.
    private val unitColumn = Regex("(?i)^(gói|goi|hộp|hop|cái|cai|cha|chai|túi|tui|lon|vỉ|kg)$")
    private val sellingPrice = Regex("(?i)^\\p{L}iá bán\\b")
    // Dishes that look like money words once the accents are gone.
    private val lookalike = Regex("giấm|vắt|tổng hợp")

    private fun row(cells: List<Cell>): Row {
        val words = mutableListOf<Pair<Int, String>>()
        val found = mutableListOf<Pair<Int, Num>>()
        var position = 0
        cells.forEach { cell ->
            val text = cell.line.text.replace(percent, " ")
                .replace(sellingPrice, " ")
                .replace(bracketZero, "0")
                .replace(wholeQuantity, "$1")
                .replace(at, " x ")
                .replace(quantityWord, "x ")
                .replace(struckDash, ".")
                .replace(struckTail, "")
                .replace(looseSeparator, "$1")
                .replace(spacedThousands, "$1$2")
                .replace(Regex(" x[lI]$"), " x 1")
                .replace(times, " x ")
                // "2x Trà sữa", "x2" and "SL:2" are quantities.
                .replace(Regex("(?i)(?<![\\p{L}\\d])(\\d{1,2})\\s*[x×](?=\\s|$|\\p{Lu})"), "$1 x ")
                .replace(Regex("(?i)(?<![\\p{L}\\d])[x×]\\s*(\\d{1,2})(?![\\p{L}\\d.,])"), "x $1")
            val tokens = text.split(Regex("[\\s:=]+")).filter { it.isNotEmpty() }
            tokens.forEachIndexed { i, token ->
                val alone = tokens.size == 1 && token in listOf("l", "I", "|")
                val number = if (alone) Num(1, false, cell.x, false, false) else number(
                    token, cell.x, i > 0 && tokens[i - 1].lowercase() == "x" || tokens.getOrNull(i + 1)?.lowercase() in listOf("x", "×")
                )
                when {
                    number != null -> found += position to number
                    !barcode.matches(token) && token.lowercase() !in listOf("x", "×", "đg", "dg", "đ", "₫", "vnd", "vnđ", "-", "|", ".", "·", "•") -> words += position to token
                }
                position++
            }
        }
        // A small number between words belongs to the name: "Combo 2 người", "Bia 333 lon".
        val first = words.firstOrNull()?.first ?: Int.MAX_VALUE
        val last = words.lastOrNull()?.first ?: -1
        val inside = found.filter { (at, n) -> at in first + 1 until last && !n.money && !n.times }
        if (found.isNotEmpty()) words.removeAll { unitColumn.matches(it.second) }
        val name = (words + inside.map { it.first to it.second.value.toString() }).sortedBy { it.first }
            .joinToString(" ") { it.second }.trim(' ', '.', '-', ',', '|', '_', '*', '·', '•')
        return Row(
            name,
            found.filterNot { it in inside }.map { it.second },
            cells.joinToString(" ") { it.line.text },
            cells.maxOf { it.height }
        )
    }

    private fun number(token: String, x: Double, times: Boolean): Num? {
        // A table's border is often glued to the number beside it.
        val trimmed = token.trim('.', ',', ';').let { if (it.length > 1) it.trimEnd('|') else it }
        val match = numberLike.matchEntire(trimmed) ?: return null
        // A digit stuck to a full group is a misread "đ" or the next column; no real amount looks like that.
        val raw = match.groupValues[1].replace(Regex("([.,][\\dOo]{3})\\d$"), "$1")
        if (raw.none { it.isDigit() }) return null
        val digits = raw.map {
            when (it) {
                'O', 'o', 'e' -> '0'
                'l', 'I', '|' -> '1'
                'S' -> '5'
                else -> it
            }
        }.joinToString("")
        val suffix = match.groupValues[2].lowercase()
        val negative = trimmed.first() in "-−–("
        val plain = digits.all { it.isDigit() }
        // Blurred zeros read as "e", believable only inside a thousands group.
        if ('e' in raw.lowercase() && !grouped.matches(digits)) return null
        val value = when {
            suffix == "k" && plain && digits.length <= 6 -> digits.toLong() * 1000
            suffix == "k" -> digits.replace(',', '.').toDoubleOrNull()?.takeIf { it < 1e6 }?.let { Math.round(it * 1000) }
            grouped.matches(digits) -> digits.replace(Regex("[.,]00$"), "").filter { it.isDigit() }
                .takeIf { it.length <= 9 }?.toLong()
            // Longer runs, or ones starting with 0, are phone numbers and codes.
            plain && digits.length <= 8 && (digits == "0" || digits[0] != '0') -> digits.toLong()
            else -> null
        } ?: return null
        // "180g" read as "1809" is no price: prices typed without separators are round.
        return Num(value, value >= 500 && (value % 100 == 0L || !plain) || suffix.isNotEmpty(), x, negative, times)
    }

    private fun words(pattern: String) = Regex("\\b($pattern)\\b")

    private val ignored = words("tien mat|khach dua|khach tra|tien thua|tra lai|tien thoi|thoi lai|tong so|so luong mon|tong mon|diem tich|tich diem|tiet kiem")
    private val subtotal = words("^cong$|tam tinh|cong tien hang|tien hang|tong tien mon|tong gia mon|gia mon|tien mon|subtotal|sub total|cong tien mon")
    private val finalTotal = words("thanh toan|phai tra|phai thu|phai t\\W?toan|grand total")
    // How much was taken off altogether, already shown line by line above; and a shop's list price.
    private val summaryOnly = words("tong tien (da|a) giam|\\w?ia dang ky")
    private val total = words("tong cong|tong tien|total|tong hoa don|tong don")
    private val weakTotal = words("thanh tien|tong")
    private val fee = words(
        "phi (giao|van|ship|ap|dich|nen|dong|phuc|thanh|don|bao|khac|mua|doi|su)|ship|phu thu|phu phi|service charge|vat|thue|gtgt|tien tip"
    )
    private val discount = words("giam gia|^giam|giam|khuyen mai|voucher|chiet khau|uu dai|discount|ma km|^km|tro gia")
    private val header = listOf(
        words("ten mon|ten hang|len hang|mat hang|san pham|ten sp|dien giai"), words("sl|so luong|s\\.l"),
        words("don gia|d\\.gia|dg"), words("thanh tien|t\\.tien|tt")
    )
    private val noise = Regex(
        "\\b(dia chi|dc|dt|sdt|tel|dien thoai|hotline|mst|ma so thue|ngay|gio vao|gio ra|so hd|hoa don|phieu|so phieu|" +
            "so chung tu|so hd\\d\\w*|thu ngan|nhan vien|phuc vu boi|cam on|hen gap|quy khach|wifi|pass|password|mat khau|quet ma|qr|website|www|" +
            "khach hang|don hang|ma don|don nhom|dat nhom|chi tiet|phuong|quan \\d+|tp|thanh pho|stk|ngan hang)\\b|" +
            "\\.(com|vn)\\b|^(ban|table)\\b\\s*(so)?\\s*[:#.]?\\s*\\w{0,4}$|^ban\\b.*\\d|\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}|" +
            "\\d{1,2}:\\d{2}|^(?!\\d{8})\\d+\\S*\\s.*[a-z]{2}.*,(?![\\d(])|\\b[qp]\\.\\s?\\d|\\b(receipt|store \\d+|pos \\d+)\\b"
    )
    private val itemCount = Regex("[(·•-]?\\s*\\d+\\s*(món|mon|phần|phan)\\b\\s*\\)?", RegexOption.IGNORE_CASE)
    private val option = words("size|da|duong|topping|them|it|nhieu|khong|vua|ghi chu|note|mon|shop|quan")
    private val grouping = words("don nhom|dat nhom|group order|nhom")
    private val inThousands = Regex("\\b(nghin|ngan) dong\\b|\\bdon vi( tinh)?\\s*:?\\s*1[.,]000\\b")

    /** "45" meaning 45.000: said on the bill, or no number on it is large enough to be money. */
    private fun thousands(rows: List<Row>): List<Row> {
        // "Hai mươi nghìn đồng" spells out a total that is already written in full.
        val inFull = rows.any { row -> row.moneys.any { it.value >= 10_000 } }
        val meant = !inFull && rows.any { inThousands.containsMatchIn(it.folded) } || rows.none { it.moneys.isNotEmpty() } &&
            rows.any { (total.containsMatchIn(it.label) || weakTotal.containsMatchIn(it.label)) && it.nums.isNotEmpty() }
        if (!meant) return rows
        return rows.map { row ->
            // The first of several numbers is the quantity.
            val nums = row.nums.mapIndexed { i, n ->
                if (n.times || i == 0 && row.nums.size > 1 || n.value !in 1..999_999) n
                else Num(n.value * 1000, true, n.x, n.negative, false)
            }
            Row(row.name, nums, row.text, row.height)
        }
    }

    private fun read(cells: List<List<Cell>>, people: List<Person>): BillDraft {
        val rows = thousands(cells.map(::row))
        val items = mutableListOf<BillItem>()
        val charges = mutableListOf<BillCharge>()
        val totals = mutableListOf<Pair<Int, Long>>()
        var subtotalVnd: Long? = null
        var title: Row? = null
        var person: String? = null
        var amountColumn: Double? = null
        var hasHeader = false
        var numbered = false
        var vatIncluded = false
        var closed = false
        var waiting: ((Long) -> Unit)? = null
        val pending = mutableListOf<String>()
        // "x2" printed beside a name whose price is on a later row.
        var pendingQuantity: Long? = null
        // Items with several of them but one price: that price may be for one.
        val unitPriced = mutableSetOf<String>()

        val counted = rows.any { itemCount.containsMatchIn(it.text) && !total.containsMatchIn(it.label) && it.label.length > 6 }
        val group = counted || rows.any { grouping.containsMatchIn(it.folded) }

        fun saved(label: String): Person? = people.firstOrNull { p ->
            (p.aliases + p.displayName).any { sameName(it, label) }
        }

        fun heading(index: Int, row: Row): String? {
            val marked = itemCount.containsMatchIn(row.text)
            val bare = row.text.replace(itemCount, " ").replace(Regex("(?<![\\p{L}\\d])[\\d.,]+\\s*(đ|d|₫|k|vnd)?(?![\\p{L}\\d])"), " ")
                .replace(Regex("\\([^)]*\\)"), " ").trim(' ', '.', '-', ':', '·', '•', '|')
            if (bare.isEmpty() || bare.any { it.isDigit() }) return null
            saved(bare)?.let { if (group || row.moneys.isEmpty()) return it.displayName }
            if (!group) return null
            val shaped = bare.split(' ').size <= 4 && bare.first().isUpperCase() && ',' !in bare
            val next = rows.getOrNull(index + 1)
            // "Lan Chi 60.000đ" over "1x ..." rows: that money is the person's subtotal.
            val summed = row.nums.none { it.times } && next?.nums?.any { it.times } == true
            val named = when {
                marked || summed && !option.containsMatchIn(foldName(bare)) -> shaped
                counted -> false
                else -> shaped && row.moneys.isEmpty() && !option.containsMatchIn(foldName(bare)) &&
                    next != null && next.name.isNotEmpty() && next.moneys.isNotEmpty()
            }
            return bare.takeIf { named }
        }

        // The end of a wrapped name can sit under its own numbers, with no next item to hand it over.
        fun finishName() {
            val tail = pending.firstOrNull()
            if (tail?.first()?.isLowerCase() == true && items.isNotEmpty()) {
                val last = items.removeAt(items.lastIndex)
                items += last.copy(name = "${last.name} $tail")
            }
            pending.clear()
            pendingQuantity = null
        }

        fun requantify(quantity: Long) {
            val last = items.removeAt(items.lastIndex)
            items += last.copy(quantity = quantity.toInt())
            unitPriced += last.id
        }

        fun charge(label: String, amount: Long) {
            if (amount != 0L) charges += BillCharge("charge-${charges.size + 1}", label, amount)
        }

        rows.forEachIndexed { index, row ->
            val label = row.label
            val waited = waiting
            waiting = null
            if (waited != null && label.isEmpty() && row.moneys.isNotEmpty()) {
                waited(row.moneys.last().value)
                return@forEachIndexed
            }
            // A faint header is often down to its first column, sometimes with "Tên" read as "lên".
            if (items.isEmpty() && row.nums.isEmpty() && header[0].containsMatchIn(row.folded) && label.split(' ').size <= 2) {
                hasHeader = true
                pending.clear()
                return@forEachIndexed
            }
            if (header.count { it.containsMatchIn(row.folded) } >= 2 && row.moneys.isEmpty()) {
                hasHeader = true
                numbered = words("stt|tt").containsMatchIn(foldName(cells[index].first().line.text))
                amountColumn = cells[index].lastOrNull { header[3].containsMatchIn(foldName(it.line.text)) }?.x
                pending.clear()
                return@forEachIndexed
            }
            if (row.folded.contains("da bao gom") || row.folded.contains("da gom")) {
                if (fee.containsMatchIn(row.folded)) vatIncluded = true
                if (!total.containsMatchIn(label) && !finalTotal.containsMatchIn(label)) return@forEachIndexed
            }
            // Leaves the name above waiting for its numbers.
            if (summaryOnly.containsMatchIn(label)) return@forEachIndexed
            if (ignored.containsMatchIn(label) && !row.bought) {
                pending.clear()
                return@forEachIndexed
            }

            val rank = when {
                row.bought -> null
                subtotal.containsMatchIn(label) -> 0
                label.startsWith("phi ") || discount.containsMatchIn(label) && !finalTotal.containsMatchIn(label) &&
                    !total.containsMatchIn(label) -> null
                finalTotal.containsMatchIn(label) -> if (label.startsWith("thanh toan ") && "tong" !in label) 1 else 4
                total.containsMatchIn(label) -> 3
                weakTotal.containsMatchIn(label) && !fee.containsMatchIn(label) -> 2
                else -> null
            }
            if (rank != null) {
                // "Phiếu thanh toán" above the list is its heading, not its end.
                closed = items.isNotEmpty()
                person = null
                finishName()
                val take = { value: Long -> if (rank == 0) subtotalVnd = value else totals += rank to value }
                if (row.moneys.isNotEmpty()) take(row.moneys.last().value) else waiting = take
                return@forEachIndexed
            }

            val isDiscount = discount.containsMatchIn(label)
            val lastMoney = row.moneys.lastOrNull()
            if (!row.bought && (isDiscount || fee.containsMatchIn(label))) {
                finishName()
                person = null
                val name = row.name.trim(' ', ':', '(', ')').ifEmpty { if (isDiscount) "Giảm giá" else "Phụ thu" }
                val sign = if (isDiscount || lastMoney?.negative == true) -1 else 1
                // Vouchers show their code and value in the label, so only the right-most number is money off.
                val take = { value: Long -> charge(name, sign * value) }
                if (lastMoney != null) take(lastMoney.value) else waiting = take
                return@forEachIndexed
            }

            if (noise.containsMatchIn(row.folded) && !row.bought) {
                pending.clear()
                return@forEachIndexed
            }
            if (!closed) heading(index, row)?.let { name ->
                person = saved(name)?.displayName ?: name
                pending.clear()
                return@forEachIndexed
            }

            val letters = row.name.count { it.isLetter() }
            val marked = row.nums.firstOrNull { it.times }?.value
            if (row.moneys.isEmpty()) {
                // "Size M • SL 2" under a dish already priced.
                if (marked != null && option.containsMatchIn(label) && pending.isEmpty() && items.lastOrNull()?.quantity == 1) {
                    requantify(marked)
                    return@forEachIndexed
                }
                // Text only: a title, the first half of a wrapped name, or an option under an item.
                if (letters >= 2 && !closed && !row.name.startsWith("-") && !row.name.startsWith("+")) {
                    if (title == null && items.isEmpty() && !hasHeader && index < 4 && row.nums.isEmpty()) title = row
                    pending += row.name
                    if (marked != null) pendingQuantity = marked
                }
                return@forEachIndexed
            }
            if (closed && !row.bought) return@forEachIndexed

            val continues = row.name.firstOrNull()?.isLowerCase() == true
            // Under "Cá viên x2", "Cay vừa 30.000" is how it was ordered, not another dish.
            val under = pendingQuantity != null && pending.isNotEmpty() && (letters < 2 || option.containsMatchIn(label))
            val held = when {
                pending.isEmpty() -> ""
                under -> pending.joinToString(" ")
                letters < 2 -> if (hasHeader || items.isNotEmpty() || pending.last().first().isLowerCase())
                    pending.takeLast(2).joinToString(" ") else pending.last()
                continues -> pending.last()
                else -> ""
            }
            // "đường đen" under the previous item, not the start of this one.
            val above = pendingQuantity
            if (letters >= 2 && !continues && !under) finishName() else pending.clear()
            pendingQuantity = null
            val name = listOf(held, if (letters >= 1 && !under) row.name else "").filter { it.isNotEmpty() }.joinToString(" ")
            if (name.count { it.isLetter() } < 2) {
                // "SL 2 ĐG 55.000" under a dish that already got its 110.000.
                val last = items.lastOrNull()
                if (marked != null && last?.quantity == 1 && row.moneys.any { it.value * marked == last.amountVnd }) {
                    items[items.lastIndex] = last.copy(quantity = marked.toInt())
                }
                return@forEachIndexed
            }
            if (title?.name?.let { it in name } == true) title = null

            if (lastMoney != null && lastMoney.negative && row.moneys.size == 1 && !row.bought) {
                finishName()
                person = null
                charge(row.name.trim(' ', ':', '(', ')').ifEmpty { "Giảm giá" }, -lastMoney.value)
                return@forEachIndexed
            }
            item(row, name, numbered, amountColumn, above)?.let { (item, unit) ->
                val id = "item-${items.size + 1}"
                items += item.copy(id = id, personName = person, reviewReason = item.reviewReason ?: "Xem lại giá".takeIf { closed })
                if (unit) unitPriced += id
            }
        }

        val stated = totals.maxOfOrNull { it.first }?.let { best -> totals.last { it.first == best }.second }
            ?: subtotalVnd.takeIf { charges.isEmpty() }
        var sum = items.sumOf { it.amountVnd } + charges.sumOf { it.amountVnd }
        if (stated != null && stated != sum) {
            // Take those prices as each only when that alone makes the bill add up to what was paid.
            val doubtful = items.filter { it.id in unitPriced && it.quantity > 1 }
            fun more(item: BillItem) = item.amountVnd * (item.quantity - 1)
            val fit = doubtful.singleOrNull { sum + more(it) == stated }?.let(::listOf)
                ?: doubtful.takeIf { sum + it.sumOf(::more) == stated }.orEmpty()
            fit.forEach { items[items.indexOf(it)] = it.copy(amountVnd = it.amountVnd * it.quantity, reviewReason = null) }
            sum += fit.sumOf(::more)
        }
        // Printed VAT that the total already contains must not be added a second time.
        val tax = charges.filter { words("vat|thue|gtgt").containsMatchIn(foldName(it.label)) }
        if (tax.isNotEmpty() && (stated != null && stated != sum && stated == sum - tax.sumOf { it.amountVnd } ||
                stated == null && vatIncluded)
        ) charges.removeAll(tax)
        return BillDraft(items, charges, stated, title?.name?.let(::calm))
    }

    /** The item, and whether its only price might be for one of several. */
    private fun item(row: Row, name: String, numbered: Boolean, amountColumn: Double?, above: Long?): Pair<BillItem, Boolean>? {
        val moneys = row.moneys.filter { it.value > 0 }
        if (moneys.isEmpty()) return null
        var small = row.nums.filter { !it.money && it.value in 1..99 }
        if (numbered && small.size > 1) small = small.drop(1)
        var reason: String? = null
        var quantity = 1L
        var amount: Long? = null
        var unit = false

        // Quantity × unit price = amount picks the right numbers whatever the column order.
        for (q in small.sortedByDescending { it.times }) {
            val match = moneys.firstOrNull { a -> moneys.any { u -> u !== a && u.value * q.value == a.value } }
            if (match != null) {
                quantity = q.value
                amount = match.value
                break
            }
        }
        if (amount == null) {
            val marked = small.firstOrNull { it.times }
            val count = marked?.value ?: above ?: small.lastOrNull()?.value
            val column = amountColumn?.let { x -> moneys.minBy { abs(it.x - x) } } ?: moneys.last()
            if (moneys.size == 1) {
                quantity = count ?: 1
                // "2 x 45.000" with no line total printed: the only price is the unit price.
                val each = marked != null && row.text.contains(Regex("(?i)\\d\\s*[x×@]\\s*\\d{1,3}[.,k ]"))
                amount = if (each) moneys[0].value * quantity else moneys[0].value
                unit = !each
            } else {
                val low = moneys.minOf { it.value }
                val high = moneys.maxOf { it.value }
                // Equal unit price and total mean one. A lone number on a numbered list may be the row number.
                if (high == low || (count == null || numbered && small.size == 1) && high % low == 0L && high / low <= 50) {
                    quantity = high / low
                    amount = high
                } else {
                    quantity = count ?: 1
                    amount = column.value
                    reason = "Số lượng và giá không khớp"
                    // "x2" above a struck-through price and the real one: still the price of one.
                    unit = above != null
                }
            }
        }
        return BillItem("", name, quantity.toInt(), amount, reviewReason = reason) to unit
    }

    /** Shop names are printed in capitals, which is also where the recogniser drops marks as loose rings. */
    private fun calm(title: String): String {
        val clean = title.filterNot { it in "°º˚" }.trim()
        return if (clean.any(Char::isLowerCase)) clean else clean.lowercase().split(' ').joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
    }
}
