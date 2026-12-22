package com.debtflow.feature.scan

import com.debtflow.core.domain.model.OcrLine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/** A recognised line as it lies in the picture: centre, size along its own direction, and that direction in radians. */
internal class Tilted(val text: String, val x: Double, val y: Double, val width: Double, val height: Double, val angle: Double)

private fun wrap(angle: Double) = angle - 2 * PI * Math.floor((angle + PI) / (2 * PI))

/** The way most of the writing runs: the median direction, long lines counting for more. */
internal fun direction(lines: List<Tilted>): Double {
    val from = lines.maxByOrNull { it.width }?.angle ?: return 0.0
    val turns = lines.map { wrap(it.angle - from) to it.width }.sortedBy { it.first }
    var half = turns.sumOf { it.second } / 2
    return wrap(from + turns.first { half -= it.second; half <= 0 }.first)
}

/**
 * Boxes as they would be with the paper held straight. Turns sideways, upside-down and tilted
 * photos upright, and evens out a slope that changes down the page (a photo taken at an angle).
 *
 * shortcut: one straight-line fit for the whole page; badly curled paper would need one per area.
 */
internal fun level(lines: List<Tilted>): List<OcrLine> {
    if (lines.isEmpty()) return emptyList()
    val turn = direction(lines)
    val u = lines.map { it.x * cos(turn) + it.y * sin(turn) }
    val v = lines.map { -it.x * sin(turn) + it.y * cos(turn) }

    // What is left over after the turn, fitted as slope = a + b·v. Short lines give poor angles.
    val long = lines.indices.filter { lines[it].width > lines[it].height * 4 && abs(wrap(lines[it].angle - turn)) < 0.2 }
    var a = 0.0
    var b = 0.0
    if (long.size >= 6) {
        val weight = long.sumOf { lines[it].width }
        val meanV = long.sumOf { v[it] * lines[it].width } / weight
        val meanR = long.sumOf { wrap(lines[it].angle - turn) * lines[it].width } / weight
        val spread = long.sumOf { (v[it] - meanV) * (v[it] - meanV) * lines[it].width }
        if (spread > 0) b = long.sumOf { (v[it] - meanV) * (wrap(lines[it].angle - turn) - meanR) * lines[it].width } / spread
        a = meanR - b * meanV
    }
    val middle = u.average()
    val flat = lines.indices.map { v[it] - tan(a + b * v[it]) * (u[it] - middle) }

    val left = lines.indices.minOf { u[it] - lines[it].width / 2 }
    val top = lines.indices.minOf { flat[it] - lines[it].height / 2 }
    return lines.indices.map {
        val line = lines[it]
        val x = u[it] - left
        val y = flat[it] - top
        OcrLine(
            line.text, (x - line.width / 2).roundToInt(), (y - line.height / 2).roundToInt(),
            (x + line.width / 2).roundToInt(), (y + line.height / 2).roundToInt()
        )
    }
}
