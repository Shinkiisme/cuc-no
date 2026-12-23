package com.cucno.app.ui.turn

import com.cucno.app.ui.components.Pose
import com.cucno.app.ui.components.formOf
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** Somebody on the plank; [x] is dp from its middle. */
internal class Rider(val name: String, val look: Int) : Pose() {
    var owes = 0L
    var x = 0f; var vx = 0f
    /** Above the plank. */
    var up = 0f; var vUp = 0f
    var size = 0f; var full = 0f
    var soft = 0f
    val w get() = size * formOf(look).wide
    val h get() = size * formOf(look).tall
}

/**
 * Everybody who is here stands on one plank. Whoever has to pay is at its end and pulls it down, the others slide after them, and the bill lands on that head.
 * All lengths are dp, all times seconds. Drawing it is somebody else's job.
 */
internal class Seesaw {
    var riders = emptyList<Rider>(); private set
    var payer: Rider? = null; private set
    var half = 0f; private set
    /** Radians, down on the right is positive. */
    var angle = 0f; private set
    private var spin = 0f
    /** Where a finger holds the plank, -1..1. */
    var held: Float? = null
    /** How far the bill is above the head it belongs to; [Away] when there is none. */
    var bill = Away; private set
    var sway = 0f; private set
    private var wait = 0f
    var landed = false; private set
    var onLand: () -> Unit = {}

    fun resize(halfWidth: Float) { if (half != halfWidth) { half = halfWidth; measure(); riders.forEachIndexed { i, r -> r.x = slot(i); r.size = r.full } } }

    /** [people] with what they owe; [pays] is who the bill is for, null when it is nobody's turn. */
    fun show(people: List<Triple<String, Int, Long>>, pays: String?) {
        val old = riders.associateBy { it.name }
        val before = payer?.name
        val next = people.map { (name, look, owes) -> (old[name]?.takeIf { it.look == look } ?: Rider(name, look)).also { it.owes = owes } }
            .sortedWith(compareBy({ it.name == pays }, { it.owes }))
        val jumps = pays != null && next.last().let { it in riders && riders.last() !== it }
        riders = next
        payer = next.lastOrNull()?.takeIf { it.name == pays }
        measure()
        next.forEachIndexed { i, r -> if (r.name !in old) { r.x = slot(i); r.size = r.full; r.up = 60f + 24f * i } }
        if (before != pays) {
            landed = false
            if (pays != null) { bill = Away; wait = Think }
            // Over the heads of the others to the end of the plank.
            if (jumps) payer!!.vUp = 560f
        }
    }

    private fun measure() {
        val most = riders.maxOfOrNull { it.owes } ?: 0
        riders.forEach { it.full = if (most == 0L) 58f else 46f + 50f * it.owes / most }
        // Packed at one end they may take up this much of the plank, so there is something left to slide over.
        val wide = riders.sumOf { (it.full * formOf(it.look).wide + Gap).toDouble() }.toFloat()
        val k = (half * 2 * 0.76f / wide.coerceAtLeast(1f)).coerceAtMost(1f)
        riders.forEach { it.full *= k }
    }

    private fun slot(i: Int, t: Float = angle / Lean): Float {
        val widths = riders.map { it.full * formOf(it.look).wide }
        val sum = widths.sum()
        val gap = (half * 2 - sum) / (riders.size + 1)
        val before = widths.take(i).sum() + widths[i] / 2
        val level = -half + gap * (i + 1) + before
        val end = if (t > 0) half - 4f - (sum - before) - Gap * (riders.lastIndex - i) else -half + 4f + before + Gap * i
        return level + (end - level) * abs(t).coerceAtMost(1f)
    }

    fun riderAt(x: Float): Rider? = riders.filter { abs(it.x - x) < maxOf(it.w / 2, 20f) }.minByOrNull { abs(it.x - x) }

    fun poke(r: Rider) { r.soft = r.h * 6f; r.vUp = 190f }

    /** Where the plank wants to be. It waits a moment first, as if it had to think about it. */
    private val goal get() = held?.let { it * Lean } ?: if (payer != null && wait < Think * 0.55f) Lean else 0f

    val still get() = held == null && spin == 0f && angle == goal && riders.all { it.vx == 0f && it.vUp == 0f && it.up == 0f && it.soft == 0f && it.oy == 0f && it.size == it.full } && (if (payer != null) landed else bill == Away)

    /** Straight to how it ends, for people who want things to stand still. */
    fun finish() {
        wait = 0f; angle = goal; spin = 0f; bill = if (payer != null) 0f else Away; sway = 0f; landed = payer != null
        riders.forEachIndexed { i, r -> r.size = r.full; r.x = slot(i); r.vx = 0f; r.up = 0f; r.vUp = 0f; r.oy = 0f; r.soft = 0f; look(r) }
    }

    private fun look(r: Rider) {
        val p = payer
        r.lookX = if (!landed || p == null || r === p) 0f else if (p.x > r.x) 1f else -1f
        r.lookY = if (landed && r === p) -1f else 0f
    }

    fun tick(dt: Float) {
        if (half == 0f || riders.isEmpty()) return
        val p = payer
        if (wait > 0) wait -= dt
        val goal = goal
        val firm = held != null
        spin += ((goal - angle) * (if (firm) 260f else 46f) - spin * (if (firm) 28f else 6.4f)) * dt
        angle += spin * dt
        if (abs(goal - angle) < 0.0012f && abs(spin) < 0.004f) { angle = goal; spin = 0f }
        riders.forEachIndexed { i, r ->
            val to = slot(i)
            r.vx += ((to - r.x) * 58f - r.vx * 10f) * dt
            r.x += r.vx * dt
            if (abs(to - r.x) < 0.2f && abs(r.vx) < 1.5f) { r.x = to; r.vx = 0f }
            r.size += (r.full - r.size) * (1 - exp(-dt * 7f))
            if (abs(r.full - r.size) < 0.1f) r.size = r.full
            if (r.up > 0f || r.vUp != 0f) {
                r.vUp -= 1700f * dt
                r.up += r.vUp * dt
                if (r.up <= 0f) { r.up = 0f; r.soft += -r.vUp * 0.5f; spin += r.x / half * 0.35f; r.vUp = 0f }
            }
            r.soft += (-r.oy * 420f - r.soft * 13f) * dt
            r.oy += r.soft * dt
            if (abs(r.oy) < 0.15f && abs(r.soft) < 2f) { r.oy = 0f; r.soft = 0f }
            look(r)
        }
        if (p == null) { if (bill < Away) bill = (bill + 620f * dt).coerceAtMost(Away); sway *= exp(-dt * 5f) }
        else if (!landed && wait <= 0f) {
            bill -= (if (bill > 90f) 420f else 250f) * dt
            sway = sin(bill / 26f) * (bill / 90f).coerceAtMost(1f)
            if (bill <= 0f) { bill = 0f; sway = 0f; landed = true; p.soft += p.h * 5.5f; spin += 0.5f; onLand() }
        }
    }

    /** The point on screen of [x] along the plank and [y] above it, from the pivot. */
    fun point(x: Float, y: Float) = (x * cos(angle) + y * sin(angle)) to (x * sin(angle) - y * cos(angle))

    companion object {
        const val Away = 340f
        const val Lean = (13 * PI / 180).toFloat()
        private const val Gap = 5f
        private const val Think = 0.9f
    }
}
