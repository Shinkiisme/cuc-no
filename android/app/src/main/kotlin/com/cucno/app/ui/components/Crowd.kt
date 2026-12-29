package com.cucno.app.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/** Someone on the stage and what they still owe. [amount] is that as it is written below them; whoever has [paid] carries a coin. */
data class Seat(val id: String, val name: String, val look: Int, val owesVnd: Long, val amount: String, val paid: Boolean = owesVnd <= 0, val description: String = name)

/** Money that has arrived and belongs to nobody yet; it lies on the stage as a coin. */
data class LooseMoney(val id: String, val amount: String)

/** A knock the phone can answer with a short buzz. */
enum class Bump { Light, Firm }

/** One person on the stage. Lengths are dp, y grows downwards, and ([x], [y]) is where the feet are. */
class Mate(var seat: Seat, private val order: Int) : Pose() {
    val name get() = seat.name
    val form get() = formOf(seat.look)
    val paid get() = seat.paid

    // The place and size this person returns to.
    var homeX = 0f; var homeY = 0f; var homeW = 0f; var homeH = 0f; var row = 0
    var x = 0f; var y = 0f; var w = 0f; var h = 0f
    // The soft body swings back to its shape.
    var softX = 0f; var softY = 0f
    var state = Standing
    var vx = 0f; var vy = 0f
    var slide = 0f
    var on: Mate? = null; var onX = 0f
    /** Let go of by the finger, so it may land on somebody's head; otherwise it only wants to go home. */
    var dropped = false
    var pause = 0f
    var fallTo = 0; var fallen = 0f; var staysDown = false
    var blinkUntil = 0f; var upUntil = 0f
    var hairBack = 0f
    var back = false; var two = false; var split = 0f

    val tallNow get() = heightOf(h)
    val topX get() = x + ox
    val topY get() = y - tallNow - if (paid) w * 0.2f else 0f
    val level: Int get() = on?.let { it.level + 1 } ?: 0
    fun above(other: Mate): Boolean = on != null && (on === other || on!!.above(other))

    fun blinks(t: Float) { shut = blinkUntil > t || (t + order * 1.37f) % (5f + order * 0.7f) < 0.13f }
}

private const val Standing = 0
private const val Held = 1
private const val Flying = 2

/** How many stand in each row, the front row (who owes most) first. */
fun rowsFor(n: Int): List<Int> = when (n) {
    0 -> emptyList(); 1 -> listOf(1); 2 -> listOf(2); 3 -> listOf(1, 2); 4 -> listOf(2, 2); 5 -> listOf(2, 3); 6 -> listOf(3, 3)
    7 -> listOf(2, 3, 2); 8 -> listOf(2, 3, 3); 9 -> listOf(3, 3, 3); 10 -> listOf(3, 3, 4); 11 -> listOf(3, 4, 4); else -> listOf(4, 4, 4)
}

const val MaxOnStage = 12

/** Between a head and the names above it. */
private const val Gap = 10f

/**
 * The group as a crowd of people who do not care. Everybody has a place; you may pull, throw, stack, press and knock them over, and they go back to it.
 * Nothing in here can change what anybody owes. In [closeUp] there is one person, who can be poked but not carried off.
 */
class Crowd(private val closeUp: Boolean = false, private val dice: Random = Random.Default) {
    var mates = listOf<Mate>(); private set
    /** One dry remark about what just happened. */
    var line by mutableStateOf(""); private set
    var onBump: (Bump) -> Unit = {}
    /** Everybody stands still and only opens when tapped. */
    var calm = false
    var coin: Coin? = null; private set
    val strands = mutableListOf<Strand>()
    var width = 0f; private set
    var height = 0f; private set

    class Coin(val money: LooseMoney, var x: Float, var y: Float, val r: Float = 22f) { var vx = 0f; var vy = 0f; var held = false; var thrown = false; var met = false }
    class Strand(var x: Float, var y: Float, val floor: Float) { var angle = 0f; var v = 0f; var life = 3f; var held = true }
    private class Drag(val mate: Mate?, val coin: Coin?, val hair: Boolean, val x: Float, val y: Float, val at: Float) { var moved = false; var off = false; var press = 0f; var strand: Strand? = null }
    private class Visit(val who: Mate, val x: Float?, val until: Float)

    private var t = 0f
    private var drag: Drag? = null
    private var fingerX = 0f; private var fingerY = 0f; private var fingerAt = -9f
    private var tilt = 0f
    /** Degrees the phone is leaning right now, right side down positive. */
    var tiltTo = 0f
    private var saidAt = 0f
    private var nextGag = 7f
    private var visit: Visit? = null
    private var pokes = 0
    private var idleSince = 0f
    private var restAt = -1f
    private var labelRoom = 0f
    private var changed = false
    private var floors = FloatArray(0)

    /** True while nobody is moving: then only a blink or a glance needs drawing, and the phone can rest in between. */
    val still get() = drag == null && strands.isEmpty() && tilt == 0f && coin.let { it == null || it.met && !it.thrown && abs(it.vy) < 60f } &&
        mates.all { it.state == Standing && (it.fallTo == 0 || it.staysDown && it.fallen > 1.2f) && abs(it.oy) < 2f && abs(it.softY) < 12f && abs(it.softX) < 12f && it.on == null && abs(it.x - it.homeX) < 1f && abs(it.w - it.homeW) < 0.5f }

    fun show(seats: List<Seat>, money: LooseMoney?) {
        val old = mates.associateBy { it.seat.id }
        val first = mates.isEmpty()
        mates = seats.take(MaxOnStage).mapIndexed { i, s ->
            old[s.id]?.also { m ->
                if (m.seat.owesVnd > s.owesVnd) { m.softY += 480f; m.blinkUntil = t + 0.2f; m.upUntil = t + 1.5f }
                if (m.seat.look != s.look) { m.softY += 560f; m.blinkUntil = t + 0.3f; m.hair = 1f; m.two = false; m.back = false; pokes = 0; idleSince = t; say("${s.name} giờ là ${formOf(s.look).name}.") }
                m.seat = s
            } ?: Mate(s, i)
        }
        for (m in mates) if (m.on != null && m.on !in mates) loose(m)
        if (coin?.money?.id != money?.id) coin = money?.let { Coin(it, 0f, -200f) }
        restAt = if (mates.isNotEmpty() && mates.all { it.paid } && !closeUp) t + 2.3f else -1f
        // Somebody owes again: whoever was lying down for good gets up.
        if (restAt < 0f) for (m in mates) if (m.staysDown) { m.staysDown = false; m.fallen = 3.4f }
        arrange()
        for (m in mates) if (m.w == 0f) { m.x = m.homeX; m.y = if (first) m.homeY else -40f; m.w = m.homeW; m.h = m.homeH; if (!first && width > 0) loose(m) }
        if (first) calmDown()
    }

    fun resize(w: Float, h: Float, labels: Float) {
        if (w == width && h == height && labels == labelRoom) return
        val first = width == 0f
        width = w; height = h; labelRoom = labels
        arrange()
        if (first) for (m in mates) { m.x = m.homeX; m.y = m.homeY; m.w = m.homeW; m.h = m.homeH }
    }

    /** Everybody walks in from the sides, one row from each. */
    fun enter() { for (m in mates) m.x += if (m.row % 2 == 0) width else -width }

    /** Works out every home: the more somebody owes, the bigger and the closer they stand. */
    private fun arrange() {
        if (width <= 0f || mates.isEmpty()) return
        val sorted = mates.sortedByDescending { it.seat.owesVnd }
        val rows = rowsFor(sorted.size)
        val most = sorted.first().seat.owesVnd.coerceAtLeast(1).toDouble()
        fun share(m: Mate) = when { closeUp -> 1f; m.paid -> 0.53f; else -> (m.seat.owesVnd / most).pow(0.35).toFloat().coerceAtLeast(0.44f) }
        // Hair and coins need room too, or they would touch the names above.
        fun reach(m: Mate) = m.form.tall * (if (m.form.hair > 0 && !m.paid) 1.17f else 1f) + if (m.paid) 0.27f * m.form.wide else 0f
        var from = 0
        val groups = rows.map { n -> sorted.subList(from, from + n).also { from += n } }
        // The coin has a strip of its own; without one the names still keep off the sheet.
        val strip = if (coin != null) 50f else 10f
        val room = height - 6f - strip - rows.size * (labelRoom + Gap)
        val unit = min(room / groups.sumOf { row -> row.maxOf { share(it) * reach(it) }.toDouble() }.toFloat(), if (closeUp) 230f else 190f).coerceAtLeast(20f)
        var y = height - strip - labelRoom
        floors = FloatArray(rows.size)
        groups.forEachIndexed { r, row ->
            val cell = width * when (row.size) { 1 -> if (closeUp) 0.62f else 0.7f; 2 -> 0.43f; 3 -> 0.315f; else -> 0.238f }
            floors[r] = y
            row.forEachIndexed { i, m ->
                val size = min(unit * share(m), cell * (if (row.size == 1) 1f else 0.97f) / m.form.wide)
                // The biggest of three stands in the middle.
                val place = if (row.size == 3) intArrayOf(1, 0, 2)[i] else i
                m.row = r
                m.homeX = width / 2 + (place - (row.size - 1) / 2f) * cell
                m.homeY = y; m.homeW = size * m.form.wide; m.homeH = size * m.form.tall
            }
            y -= row.maxOf { min(unit * share(it), cell * 0.97f / it.form.wide) * reach(it) } + labelRoom + Gap
        }
    }

    // ---------------- Remarks ----------------

    fun say(text: String) { line = text; saidAt = t }
    private fun calmDown() {
        val m = mates.maxByOrNull { it.seat.owesVnd } ?: return
        val n = m.name
        say(when {
            closeUp -> "$n là ${m.form.name}."
            m.paid -> "Không ai nói gì."
            else -> listOf("$n tỏ ra không biết gì.", "$n đang nhìn vào hư không.", "$n vẫn là $n.", "Vẫn chưa có gì xảy ra.", "$n có vẻ ổn.", "Không ai nhúc nhích.").random(dice)
        })
    }

    // ---------------- What the hand and the phone do ----------------

    private fun loose(m: Mate, vx: Float = 0f, vy: Float = 0f) { m.on = null; m.state = Flying; m.dropped = false; m.vx = vx; m.vy = vy; m.pause = 0f; m.slide = 0f }

    private fun tip(m: Mate, way: Int, stays: Boolean = false): Boolean {
        if (m.fallTo != 0 || m.state != Standing || m.on != null || way == 0) return false
        m.fallTo = way; m.fallen = 0f; m.staysDown = stays
        for (r in mates) if (r.on === m) loose(r, way * 170f, -120f)
        return true
    }

    private fun find(x: Float, y: Float): Mate? = mates.sortedWith(compareByDescending<Mate> { it.level }.thenByDescending { it.y }).firstOrNull { m ->
        m.state != Flying && if (m.fallTo != 0) abs(m.x - x) < m.h * 0.6f && y in (m.y - m.w)..(m.y + 12f)
        else abs(m.x - x) < max(m.w * 0.55f, if (m.on != null) 0f else 28f) && y > m.topY - 6f && y < m.y + if (m.on != null) 0f else labelRoom
    }

    /** A finger comes down. True when it is on something, which then follows it. */
    fun press(x: Float, y: Float): Boolean {
        fingerX = x; fingerY = y; fingerAt = t; idleSince = t
        val c = coin?.takeIf { hypot(it.x - x, it.y - y) < it.r + 14f }
        val bald = if (c != null || calm) null else mates.firstOrNull { m ->
            m.form.hair > 0 && m.hair > 0.6f && !m.paid && m.fallTo == 0 && m.state == Standing && abs(m.topX - x) < 16f && y < m.y - m.tallNow + 1f && y > m.y - m.tallNow - m.h * 0.15f - 14f
        }
        val m = bald ?: if (c == null) find(x, y) else null
        if (c == null && m == null) return false
        drag = Drag(m, c, bald != null, x, y, t)
        c?.apply { held = true; thrown = false }
        if (m != null && bald == null && !calm) m.softY += 200f
        return true
    }

    fun move(x: Float, y: Float) {
        fingerX = x; fingerY = y; fingerAt = t; idleSince = t
        val d = drag ?: return
        if (d.press == 0f && hypot(x - d.x, y - d.y) > 9f) d.moved = true
        val m = d.mate
        if (!d.hair || m == null) return
        val far = hypot(x - d.x, y - d.y)
        val s = d.strand
        if (s != null) { s.x = x; s.y = y; return }
        m.oy = -min(far * 0.35f, m.h * 0.4f); m.softY = 0f
        if (far > 58f) {
            m.hair = 0f; m.hairBack = t + 4f; m.softY = 300f; m.blinkUntil = t + 0.3f
            d.strand = Strand(x, y, m.homeY - 2f).also(strands::add)
            onBump(Bump.Firm); say("${m.name} mất sợi tóc duy nhất. ${m.name} chưa biết.")
        }
    }

    /** The finger leaves. What was tapped, if this was a tap: a person or the coin, which was also what it was dropped on. */
    fun release(): Any? {
        val d = drag ?: return null
        drag = null; idleSince = t
        d.strand?.let { it.held = false; return null }
        d.coin?.let { c ->
            c.held = false
            if (!d.moved) return c.money
            if (hypot(c.vx, c.vy) > 650f && !calm) { c.thrown = true; c.met = true; return null }
            c.vx = 0f
            return if (find(fingerX, fingerY) != null) c.money else null
        }
        val m = d.mate ?: return null
        when {
            d.hair -> Unit
            d.off -> { m.state = Flying; m.dropped = true; m.vx = m.vx.coerceIn(-1100f, 1100f); m.vy = m.vy.coerceIn(-1200f, 900f) }
            d.press > 0f -> if (d.press > 0.25f) {
                m.oy = m.h * 0.3f; m.softY = -500f
                if (!closeUp) loose(m, 0f, -300f - d.press * 620f)
                onBump(Bump.Light); say("${m.name} bật lên. Rồi lại xuống.")
            }
            d.moved -> { m.blinkUntil = t + 0.3f; if (closeUp) say("${m.name} bật về. Mặt không đổi.") }
            closeUp -> poke(m, fingerX)
            else -> return m.seat
        }
        return null
    }

    fun cancel() { val d = drag ?: return; drag = null; d.strand?.held = false; d.coin?.held = false; if (d.off) d.mate?.state = Flying }

    /** A swipe across the floor knocks over whoever is in its way. */
    fun sweep(fromX: Float, toX: Float, y: Float) {
        fingerX = toX; fingerY = y; fingerAt = t
        if (calm || abs(toX - fromX) < 2f) return
        for (m in mates) if (y > m.y - m.h && y < m.y + 6f && m.x > min(fromX, toX) - m.w * 0.3f && m.x < max(fromX, toX) + m.w * 0.3f && tip(m, sign(toX - fromX).toInt())) {
            onBump(Bump.Light)
            val n = mates.count { it.fallTo != 0 }
            say(if (n > 1) "$n bạn nằm. Không ai bị sao." else "${m.name} nằm.")
        }
    }

    fun shake() {
        if (calm || closeUp) return
        for (m in mates) { m.fallTo = 0; m.angle = 0f; loose(m, (dice.nextFloat() - 0.5f) * 900f, -420f - dice.nextFloat() * 620f) }
        onBump(Bump.Firm); say("Cả nhóm bị lắc. Không ai hỏi vì sao.")
    }

    private fun poke(m: Mate, x: Float) {
        pokes++
        val side = ((x - m.x) / (m.w * 0.5f)).coerceIn(-1f, 1f)
        if (!calm) { m.softX -= side * m.w * 5f; m.softY += m.h * 5f }
        m.blinkUntil = t + 0.12f
        onBump(Bump.Light)
        val n = m.name
        say(when (pokes) {
            5 -> "Đã chọc 5 lần. Không có gì xảy ra."
            8 -> { m.back = true; "$n quay lưng lại." }
            12 -> { m.back = false; "$n quay lại. Mặt vẫn vậy." }
            17 -> { m.two = true; "$n tách làm hai. " + if (m.seat.owesVnd > 0) "Vẫn còn ${m.seat.amount}." else "Vẫn không nợ gì." }
            21 -> { m.two = false; "$n gộp lại. Coi như chưa có gì." }
            30 -> "Đã chọc 30 lần. Bạn ổn không?"
            else -> "Đã chọc $pokes lần."
        })
    }

    // ---------------- Time ----------------

    /** The share of the way to go this frame, for something that covers [part] of it in a 60th of a second. */
    private fun ease(part: Float, dt: Float) = 1f - (1f - part).pow(dt * 60f)

    /** Moves everything on by [dt] seconds; false when it still looks the same. */
    fun tick(dt: Float): Boolean {
        if (width <= 0f || dt <= 0f) return false
        t += dt
        changed = !still
        tilt += ((if (calm) 0f else tiltTo) - tilt) * ease(0.1f, dt)
        if (abs(tilt) < 0.3f && abs(tiltTo) < 0.3f) tilt = 0f
        for (m in mates.sortedBy { it.level }) {
            m.w += (m.homeW - m.w) * ease(0.12f, dt); m.h += (m.homeH - m.h) * ease(0.12f, dt)
            soft(m, dt)
            stand(m, dt)
            mood(m, dt)
        }
        if (abs(tilt) > 3f) pileUp()
        if (abs(tilt) > 26f && dice.nextFloat() < dt * 2f && mates.isNotEmpty()) tip(mates.random(dice), sign(tilt).toInt())
        for (s in strands) if (!s.held) {
            if (s.y < s.floor) { s.v = min(s.v + 500f * dt, 150f); s.y += s.v * dt; s.x += sin(t * 5f) * 54f * dt; s.angle += dt * 2f } else s.life -= dt
        }
        strands.removeAll { it.life <= 0f }
        coin?.let { roll(it, dt) }
        if (!calm) idle()
        return changed || !still
    }

    private fun soft(m: Mate, dt: Float) {
        val d = drag?.takeIf { it.mate === m && !it.hair && !calm }
        if (d != null && d.moved && !d.off) {
            val want = (m.y - fingerY).coerceIn(m.h * 0.3f, m.h * if (closeUp) 1.75f else 4f)
            m.oy += (m.h - want - m.oy) * ease(0.35f, dt)
            m.ox += ((fingerX - m.x).coerceIn(-130f, 130f) - m.ox) * ease(0.35f, dt)
            m.softX = 0f; m.softY = 0f
            val k = m.tallNow / m.h
            if (k > 1.35f) say("${m.name} dài gấp ${(k * 10).toInt() / 10},${(k * 10).toInt() % 10} lần bình thường.")
            // Either stretched too thin or pulled further than an arm is long, whichever comes first.
            if (!closeUp && (k > 2.9f || hypot(fingerX - d.x, fingerY - d.y) > 180f)) { d.off = true; m.state = Held; m.on = null; m.fallTo = 0; m.softY = 900f; onBump(Bump.Firm); say("Bựt. ${m.name} rời mặt đất.") }
        } else if (d != null && !d.moved && t - d.at > 0.28f) {
            d.press = min((t - d.at - 0.28f) / 1.5f, 1f).coerceAtLeast(0.01f)
            m.oy += (m.h * 0.74f * d.press - m.oy) * ease(0.3f, dt); m.ox *= 1f - ease(0.2f, dt); m.softX = 0f; m.softY = 0f
            say(if (d.press < 1f) "Đang ấn ${m.name} xuống." else "${m.name} dẹp lép." + if (m.seat.owesVnd > 0) " Vẫn còn ${m.seat.amount}." else "")
        } else {
            val lean = if (abs(tilt) > 3f) sin(tilt * 0.0175f) * m.h * 1.1f else 0f
            m.softY += (-m.oy * 240f - m.softY * 8f) * dt; m.oy += m.softY * dt
            m.softX += ((lean - m.ox) * 190f - m.softX * 7f) * dt; m.ox += m.softX * dt
        }
    }

    private fun stand(m: Mate, dt: Float) {
        val under = m.on
        when {
            m.state == Held -> {
                val nx = fingerX - m.ox * 0.6f
                val ny = fingerY + m.tallNow * 0.86f
                m.vx += ((nx - m.x) / dt - m.vx) * 0.3f; m.vy += ((ny - m.y) / dt - m.vy) * 0.3f
                m.softX -= m.vx * 4f * dt
                m.x = nx; m.y = ny
                m.angle += ((-m.vx * 0.0007f).coerceIn(-0.7f, 0.7f) - m.angle) * ease(0.2f, dt)
            }
            m.state == Flying -> fly(m, dt)
            under != null -> {
                val sway = sin(t * 2.2f + under.row) * m.level
                m.x += (under.topX + m.onX + sway * 1.6f - m.x) * ease(0.45f, dt)
                m.y = under.topY + under.h * 0.07f
                m.angle += (under.ox / under.h * 0.35f + sway * 0.025f - m.angle) * ease(0.2f, dt)
            }
            else -> {
                if (abs(tilt) > 3f) { m.slide += (sin(tilt * 0.0175f) * 2600f - m.slide * 1.4f) * dt; m.x += m.slide * dt; m.pause = t + 0.5f }
                else {
                    m.slide = 0f
                    if (t > m.pause && !(drag?.mate === m && drag!!.moved)) {
                        val goal = visit?.takeIf { it.who === m }?.x ?: m.homeX
                        // From the wings everybody hurries.
                        val pace = if (m.x < 0f || m.x > width) 900f else 430f
                        m.x += (goal - m.x).coerceIn(-pace * dt, pace * dt)
                        m.y += (m.homeY - m.y).coerceIn(-260f * dt, 260f * dt)
                    }
                }
                lie(m, dt)
            }
        }
    }

    private fun fly(m: Mate, dt: Float) {
        val before = m.y
        m.vy += 2000f * dt; m.x += m.vx * dt; m.y += m.vy * dt
        m.angle += ((m.vx * 0.0011f).coerceIn(-0.8f, 0.8f) - m.angle) * ease(0.15f, dt)
        val edge = m.w * 0.45f
        if (m.x < edge || m.x > width - edge) { m.x = m.x.coerceIn(edge, max(edge, width - edge)); m.softX += m.vx * 0.6f; m.vx *= -0.55f; m.blinkUntil = t + 0.2f }
        // Dropped by hand it falls on the nearest head below; shaken loose it goes back to its own row.
        fun head(q: Mate) = q.topY + q.h * 0.07f
        val aim = if (m.dropped && m.vy > 0) mates.filter { q -> q !== m && q.state == Standing && q.fallTo == 0 && !q.above(m) && abs(m.topX - q.topX) < q.w * 0.5f && head(q) >= before - 3f }.minByOrNull(::head) else null
        if (aim != null) { if (m.y >= head(aim)) { m.y = head(aim); m.angle = 0f; land(m, aim) } }
        for (q in mates) if (q !== m && q !== aim && abs(m.vx) > 300f && abs(q.x - m.x) < (m.w + q.w) * 0.4f && abs((q.y - q.h / 2) - (m.y - m.h / 2)) < (q.h + m.h) * 0.4f && !q.above(m) && tip(q, sign(m.vx).toInt())) {
            m.vx *= 0.82f; onBump(Bump.Light)
            val n = mates.count { it.fallTo != 0 } + 1
            say(if (n > 2) "$n bạn nằm. Trúng hết." else "${m.name} tông ${q.name}. ${q.name} nằm.")
        }
        if (aim != null || m.state != Flying) return
        val floor = if (m.dropped) floors.filter { it >= before - 6f }.minOrNull() ?: floors.firstOrNull() ?: m.homeY else m.homeY
        if (m.y >= floor && m.vy >= 0f) {
            m.y = floor; m.softY += min(m.vy * 0.9f, 900f)
            if (m.vy > 420f) { m.vy *= -0.28f; m.vx *= 0.6f; if (m.dropped) onBump(Bump.Light) } else { m.state = Standing; m.vx = 0f; m.vy = 0f; m.pause = t + 1.3f }
        }
    }

    private fun land(m: Mate, q: Mate) {
        m.on = q; m.state = Standing; m.onX = (m.x - q.topX).coerceIn(-q.w * 0.16f, q.w * 0.16f)
        q.softY += min(m.vy * 0.8f, 620f); m.softY += min(m.vy * 0.6f, 420f); q.blinkUntil = t + 0.25f
        onBump(Bump.Light)
        var foot = q
        while (true) foot = foot.on ?: break
        val n = mates.count { it.above(foot) } + 1
        if (n > 5) { falls = foot; fallsAt = t + 1f; say("Tháp $n bạn. Hơi nghiêng.") }
        else say(if (n > 2) "Tháp $n bạn. Chưa rõ để làm gì." else "${m.name} đứng trên đầu ${q.name}. ${q.name} không ý kiến.")
    }

    private var falls: Mate? = null
    private var fallsAt = 0f

    private fun lie(m: Mate, dt: Float) {
        if (m.fallTo == 0) { m.angle *= 1f - ease(0.2f, dt); return }
        m.fallen += dt
        val f = m.fallen
        val k = when {
            f < 0.6f -> (f / 0.6f).pow(3)
            f < 1.15f -> 1f - abs(sin((f - 0.6f) / 0.55f * PI.toFloat() * 2f)) * 0.1f * (1.15f - f) / 0.55f
            m.staysDown || f < 3.4f -> 1f
            else -> { val u = min((f - 3.4f) / 1.1f, 1f); if (u >= 1f) { m.fallTo = 0; m.angle = 0f; return }; 1f - u * u * (3f - 2f * u) }
        }
        m.angle = m.angleDown() * k
    }
    private fun Mate.angleDown() = fallTo * PI.toFloat() / 2f * 0.97f

    /** Slow things: eyes, hair growing back, turning round, melting when nobody does anything. */
    private fun mood(m: Mate, dt: Float) {
        val melting = closeUp && !calm && !m.two && t - idleSince > 4f
        m.melt += ((if (melting) 1f else 0f) - m.melt) * ease(if (melting) 0.006f else 0.2f, dt)
        m.turned += ((if (m.back) 1f else 0f) - m.turned) * ease(0.09f, dt)
        m.split += ((if (m.two) 1f else 0f) - m.split) * ease(0.1f, dt)
        if (m.hair < 1f && t > m.hairBack) m.hair = min(1f, m.hair + dt / 4f)
        val open = !m.shut
        if (calm) m.shut = m.blinkUntil > t else m.blinks(t)
        if (m.shut == open) changed = true
        var tx = 0f; var ty = 0f
        fun at(x: Float, y: Float) { tx = ((x - m.x) / 150f).coerceIn(-1f, 1f); ty = ((y - m.y) / 150f).coerceIn(-1f, 1f) }
        val c = coin
        val stared = visit?.takeIf { it.x == null }?.who
        when {
            m.upUntil > t -> ty = -1.6f
            c != null && c.y > -40f && (!c.met || c.held || c.thrown) -> at(c.x, c.y)
            stared != null && stared !== m -> at(stared.x, stared.y)
            t - fingerAt < 3f && !closeUp -> at(fingerX, fingerY)
        }
        if (abs(tx - m.lookX) + abs(ty - m.lookY) > 0.02f || melting && m.melt < 0.98f) changed = true
        m.lookX += (tx - m.lookX) * ease(0.045f, dt); m.lookY += (ty - m.lookY) * ease(0.045f, dt)
    }

    /** On a tilted phone each row slides to one side and packs against the wall. */
    private fun pileUp() = floors.indices.forEach { r ->
        val row = mates.filter { it.row == r && it.state == Standing && it.on == null }.sortedBy { it.x }
        repeat(4) {
            for (m in row) { val e = m.w * 0.46f + 4f; if (m.x < e || m.x > width - e) { m.x = m.x.coerceIn(e, max(e, width - e)); m.slide *= -0.2f } }
            for (i in 1 until row.size) {
                val a = row[i - 1]; val b = row[i]
                val over = (a.w + b.w) * 0.44f - (b.x - a.x)
                if (over > 0f) { b.x += over / 2; a.x -= over / 2; val v = (a.slide + b.slide) / 2; a.slide = v; b.slide = v }
            }
        }
    }

    private fun roll(c: Coin, dt: Float) {
        if (c.held) { c.vx += ((fingerX - c.x) / dt - c.vx) * ease(0.35f, dt); c.vy += ((fingerY - c.y) / dt - c.vy) * ease(0.35f, dt); c.x = fingerX; c.y = fingerY; return }
        val floor = height - c.r - 4f
        val rest = width - c.r - 6f
        if (c.y < -150f) c.x = mates.maxByOrNull { it.homeW }?.homeX ?: rest
        if (calm) { c.x = rest; c.y = floor; c.met = true; c.vy = 0f; return }
        c.vy += 1500f * dt; c.y += c.vy * dt
        val head = mates.maxByOrNull { it.homeW }
        if (!c.met && head != null && head.fallTo == 0 && c.y > head.topY - c.r * 0.8f) { c.met = true; c.vy = -430f; head.softY += 560f; head.blinkUntil = t + 0.35f; onBump(Bump.Light) }
        if (c.thrown) {
            c.x += c.vx * dt
            if (c.x < c.r || c.x > width - c.r) {
                val lo = minOf(c.r, width - c.r)
                val hi = maxOf(c.r, width - c.r)
                c.x = c.x.coerceIn(lo, hi)
                c.vx *= -0.7f
            }
            for (m in mates) if (abs(m.x - c.x) < m.w * 0.45f + c.r * 0.6f && c.y > m.topY && c.y < m.y && tip(m, sign(c.vx).toInt())) { c.vx *= 0.7f; onBump(Bump.Light) }
        }
        if (c.y > floor) { c.met = true; c.thrown = false; c.y = floor; c.vy = if (c.vy > 120f) -c.vy * 0.3f else 0f }
        if (c.met && !c.thrown) c.x += (rest - c.x) * ease(0.05f, dt)
    }

    private fun idle() {
        falls?.takeIf { t > fallsAt }?.let { foot ->
            falls = null
            for (m in mates) if (m.above(foot)) loose(m, (dice.nextFloat() - 0.4f) * 520f, -180f - dice.nextFloat() * 200f)
            onBump(Bump.Firm); say("Đổ rồi. Không ai trách ai.")
        }
        if (closeUp || drag != null) return
        if (restAt in 0f..t) {
            // Everybody has paid. After a long silence they lie down, one after another.
            val next = mates.sortedWith(compareByDescending<Mate> { it.row }.thenBy { it.homeX }).firstOrNull { it.fallTo == 0 && it.state == Standing && it.on == null }
            if (next == null) restAt = -1f else { tip(next, if (next.homeX > width * 0.64f) -1 else 1, stays = true); restAt = t + 0.16f }
            return
        }
        if (t - saidAt > 6f && mates.none { it.state == Flying || it.staysDown }) calmDown()
        if (visit?.let { t > it.until } == true) visit = null
        if (tilt != 0f || t < nextGag || mates.size < 2 || mates.any { it.staysDown }) return
        nextGag = t + 5f + dice.nextFloat() * 3f
        val m = mates.filter { it.row > 0 || mates.size < 3 || dice.nextInt(4) == 0 }.randomOrNull(dice)?.takeIf { it.state == Standing && it.on == null && it.fallTo == 0 } ?: return
        val roll = dice.nextFloat()
        val beside = mates.filter { it !== m && it.row == m.row }.randomOrNull(dice)
        if (roll < 0.45f) { tip(m, if (m.homeX > width * 0.64f) -1 else 1); say("${m.name} nằm. Không rõ lý do.") }
        else if (roll < 0.75f && beside != null) { visit = Visit(m, beside.homeX + sign(m.homeX - beside.homeX) * (beside.w + m.w) * 0.42f, t + 4f); say("${m.name} sang đứng cạnh ${beside.name}. Không nói gì.") }
        else { visit = Visit(m, null, t + 4f); say("Mọi người nhìn ${m.name}.") }
    }
}
