package com.debtflow.feature.nlp

import com.debtflow.core.domain.model.Person
import com.debtflow.core.domain.model.foldName
import com.debtflow.core.domain.model.givenNames
import java.io.DataInputStream
import java.io.InputStream
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * What the second reader sees of a message: words, with every amount and every saved person taken out as one piece.
 * It never sees names or figures, only where they stand. [from] and [to] are places in the text.
 */
internal class Piece(val w: String, val capital: Boolean, val from: Int, val to: Int, val money: Amount? = null, val who: Who? = null)

internal fun pieces(text: String, people: List<Person>, otherNames: List<String> = emptyList()): List<Piece> {
    val t = tokenize(text)
    val names = NameIndex(people, otherNames)
    val moneyAt = amounts(t).associateBy { it.from }
    val found = ArrayList<Piece>()
    // The model reads saved people far better than bare words, so "Lan" in a message counts as one before anybody is saved.
    fun given(i: Int) = i in t.indices && i !in moneyAt && t[i].kind == Kind.WORD && t[i].text[0].isUpperCase() && t[i].w in givenNames && names.at(t, i) == null
    fun stranger(i: Int): Pair<Int, Who>? {
        if (!given(i) || t[i].w == "anh" && i + 1 !in moneyAt) return null // "Anh Bách", but "Anh 45k"
        // "Ngân Hà" is one person, "Khoa Linh Phong" are three.
        val end = if (given(i + 1) && !given(i + 2) && !given(i - 1)) i + 2 else i + 1
        return end to Who(text.substring(t[i].start, t[end - 1].end), emptyList())
    }
    var i = 0
    while (i < t.size) {
        val money = moneyAt[i]
        val person = if (money == null) names.at(t, i) ?: stranger(i) else null
        val end = money?.to ?: person?.first ?: (i + 1)
        val x = t[i]
        // Two digits may be a count; longer numbers are only noise to the model.
        val w = when {
            money != null || person != null -> ""
            x.kind == Kind.NEWLINE -> "\n"
            x.kind == Kind.NUM && x.w.length > 2 -> "#"
            else -> x.w
        }
        found += Piece(w, person != null || money == null && x.text[0].isUpperCase(), x.start, t[end - 1].end, money, person?.second)
        i = end
    }
    return found
}

/** What the model says about one message. Scores are from 0 to 1; places count pieces from 0. */
internal class Reading(
    val role: Array<FloatArray>,  // [piece][Role], only for amounts
    val owes: Array<FloatArray>,  // [piece][piece]: the person there owes this amount, or a part of it
    val paid: Array<FloatArray>,  // [piece][piece]: the person there says it is already sent
    val unclear: Float,
    val payer: FloatArray,        // [piece]
    val extra: Array<FloatArray>  // [piece][0..3]: parts of a shared bill that are nobody's debt
)

/** The order is the model's. EACH: what each of its people pays. SHARED: a bill they split. UNIT…: the same, but a price for one of several. */
internal enum class Role { NONE, EACH, SHARED, UNIT, UNIT_SHARED }

/**
 * A small text encoder trained for this one task (tools/second-reader), run in plain Kotlin on the phone.
 * Weights are stored as bytes with one scale per row, so it takes about as much memory as its file.
 */
internal class SecondReader private constructor(input: DataInputStream) {
    /** [rows] × [cols] weights and what to add to each result. */
    private class Table(val rows: Int, val cols: Int, val scale: FloatArray, val w: ByteArray, val plus: FloatArray?) {
        fun row(r: Int, into: FloatArray) { for (c in 0 until cols) into[c] += w[r * cols + c] * scale[r] }

        fun times(x: FloatArray): FloatArray = FloatArray(rows) { r ->
            var a = 0f; var b = 0f; var d = 0f; var e = 0f
            var at = r * cols
            var c = 0
            while (c + 3 < cols) {
                a += w[at] * x[c]; b += w[at + 1] * x[c + 1]; d += w[at + 2] * x[c + 2]; e += w[at + 3] * x[c + 3]
                at += 4; c += 4
            }
            while (c < cols) a += w[at++] * x[c++]
            (a + b + d + e) * scale[r] + (plus?.get(r) ?: 0f)
        }
    }

    private class Norm(val scale: FloatArray, val plus: FloatArray) {
        operator fun invoke(x: FloatArray) {
            val mean = x.sum() / x.size
            var spread = 0f
            for (v in x) spread += (v - mean) * (v - mean)
            val by = 1 / sqrt(spread / x.size + 1e-5f)
            for (i in x.indices) x[i] = (x[i] - mean) * by * scale[i] + plus[i]
        }
    }

    private class Layer(val q: Table, val k: Table, val v: Table, val o: Table, val n1: Norm, val f1: Table, val f2: Table, val n2: Norm)

    private val heads = run {
        require(input.readInt() == MAGIC) { "Not a second-reader model" }
        input.readInt()
    }
    private val layerCount = input.readInt()
    private val vocab = HashMap<String, Int>().also { v -> repeat(input.readInt()) { v[input.readUTF()] = it + SPECIAL } }
    private val words = table(input)
    private val places = table(input)
    private val figure = table(input)
    private val capital = floats(input)
    private val norm = norm(input)
    private val layers = List(layerCount) {
        Layer(table(input), table(input), table(input), table(input), norm(input), table(input), table(input), norm(input))
    }
    private val role = table(input)
    private val a = table(input)
    private val b = table(input)
    private val gap = floats(input)
    private val ask = table(input)
    private val payer = table(input)
    private val extra = table(input)

    private fun floats(input: DataInputStream) = FloatArray(input.readInt()) { input.readFloat() }
    private fun norm(input: DataInputStream) = Norm(floats(input), floats(input))
    private fun table(input: DataInputStream): Table {
        val rows = input.readInt()
        val cols = input.readInt()
        val scale = FloatArray(rows) { input.readFloat() }
        val w = ByteArray(rows * cols).also(input::readFully)
        return Table(rows, cols, scale, w, if (input.readBoolean()) FloatArray(rows) { input.readFloat() } else null)
    }

    /** [pieces] longer than the model can hold give null. */
    fun read(pieces: List<Piece>): Reading? {
        val n = pieces.size + 1
        if (n > places.rows) return null
        val figures = features(pieces.mapNotNull { it.money }.map { it.vnd ?: 0L }).iterator()
        val x = Array(n) { i ->
            FloatArray(words.cols).also { v ->
                val p = pieces.getOrNull(i - 1)
                val id = when {
                    p == null -> START
                    p.money != null -> MONEY
                    p.who != null -> PERSON
                    else -> vocab[p.w] ?: vocab[foldName(p.w)] ?: UNKNOWN
                }
                words.row(id, v)
                places.row(i, v)
                if (p?.capital == true) for (c in v.indices) v[c] += capital[c]
                if (p?.money != null) figure.times(figures.next()).forEachIndexed { c, f -> v[c] += f }
                norm(v)
            }
        }
        layers.forEach { layer(it, x) }

        val money = pieces.indices.filter { pieces[it].money != null }
        val none = FloatArray(0)
        val to = Array(pieces.size) { if (pieces[it].money == null) b.times(x[it + 1]) else none }
        val from = Array(pieces.size) { if (it in money) a.times(x[it + 1]) else none }
        fun link(channel: Int) = Array(pieces.size) { i ->
            if (i !in money) none else FloatArray(pieces.size) { j ->
                if (to[j].isEmpty()) return@FloatArray 0f
                var s = 0f
                for (c in to[j].indices) s += from[i][channel * b.rows + c] * to[j][c]
                sigmoid(s / sqrt(b.rows.toFloat()) + gap[((j - i).coerceIn(-16, 16) + 16) * 2 + channel])
            }
        }
        return Reading(
            role = Array(pieces.size) { if (it in money) softmax(role.times(x[it + 1])) else none },
            owes = link(0),
            paid = link(1),
            unclear = sigmoid(ask.times(x[0])[0]),
            payer = FloatArray(pieces.size) { sigmoid(payer.times(x[it + 1])[0]) },
            extra = Array(pieces.size) { if (it in money) softmax(extra.times(x[it + 1])) else none }
        )
    }

    private fun layer(l: Layer, x: Array<FloatArray>) {
        val dim = words.cols
        val size = dim / heads
        val by = 1 / sqrt(size.toFloat())
        val q = Array(x.size) { l.q.times(x[it]) }
        val k = Array(x.size) { l.k.times(x[it]) }
        val v = Array(x.size) { l.v.times(x[it]) }
        for (i in x.indices) {
            val seen = FloatArray(dim)
            for (h in 0 until heads) {
                val from = h * size
                val weight = softmax(FloatArray(x.size) { j ->
                    var s = 0f
                    for (c in from until from + size) s += q[i][c] * k[j][c]
                    s * by
                })
                for (j in x.indices) { val w = weight[j]; for (c in from until from + size) seen[c] += w * v[j][c] }
            }
            val out = l.o.times(seen)
            for (c in 0 until dim) x[i][c] += out[c]
            l.n1(x[i])
            val wide = l.f1.times(x[i])
            for (c in wide.indices) wide[c] = gelu(wide[c])
            val narrow = l.f2.times(wide)
            for (c in 0 until dim) x[i][c] += narrow[c]
            l.n2(x[i])
        }
    }

    companion object {
        private const val MAGIC = 0x43554e4f
        private const val SPECIAL = 5
        private const val UNKNOWN = 1
        private const val MONEY = 2
        private const val PERSON = 3
        private const val START = 4

        /** The model shipped with the app, or null when it is missing or damaged: the rules then work alone. */
        val shipped: SecondReader? by lazy {
            try {
                SecondReader::class.java.getResourceAsStream("/second-reader.bin")?.let(::load)
            } catch (_: Exception) {
                null
            }
        }

        fun load(input: InputStream): SecondReader = DataInputStream(input.buffered(1 shl 16)).use(::SecondReader)

        private fun sigmoid(v: Float) = 1 / (1 + exp(-v))
        private fun gelu(v: Float) = 0.5f * v * (1 + tanh(0.7978846f * (v + 0.044715f * v * v * v)))
        private fun softmax(v: FloatArray): FloatArray {
            val top = v.max()
            var sum = 0f
            for (i in v.indices) { v[i] = exp(v[i] - top); sum += v[i] }
            for (i in v.indices) v[i] /= sum
            return v
        }

        /** How each amount compares with the others: all the model is told about figures. The same as features() in model.py. */
        fun features(values: List<Long>): List<FloatArray> = values.mapIndexed { i, v ->
            val others = values.filterIndexed { j, _ -> j != i }
            val sum = others.fold(0.0) { a, b -> a + b }
            fun yes(b: Boolean) = if (b) 1f else 0f
            floatArrayOf(
                (log10(v + 1.0) / 7).toFloat(), yes(values.size > 1 && v >= values.max()), yes(others.size > 1 && v.toDouble() == sum),
                yes(v in others), yes(v > 0 && others.any { it > 0 && v % it == 0L && v / it in 2..30 }),
                yes(v > 0 && others.any { it > 0 && it % v == 0L && it / v in 2..30 }), yes(values.size == 1), yes(others.size > 1 && v > sum)
            )
        }
    }
}
