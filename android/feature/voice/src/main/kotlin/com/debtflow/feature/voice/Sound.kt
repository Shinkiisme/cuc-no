package com.debtflow.feature.voice

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

private const val Frame = 320 // 20 ms at 16 kHz
private const val Pause = 30 // frames: a silence this long is cut out
private const val Keep = 10 // frames of silence left on each side of speech

/** Quiet speech is made louder and long silences are cut out: both lose words, silences also make some up. */
internal fun tidy(sound: FloatArray): FloatArray {
    val peak = sound.maxOfOrNull { abs(it) } ?: return sound
    val gain = if (peak > 0f && peak < 0.9f) 0.9f / peak else 1f
    val loud = FloatArray(sound.size) { sound[it] * gain }
    val frames = loud.size / Frame
    if (frames == 0) return loud
    // Measured on sample-to-sample differences, where mains hum hardly shows.
    val energy = FloatArray(frames) { f ->
        var sum = 0f
        for (i in f * Frame until (f + 1) * Frame) { val d = loud[i] - if (i == 0) 0f else loud[i - 1]; sum += d * d }
        sqrt(sum / Frame)
    }
    val sorted = energy.sortedArray()
    val threshold = max(sorted[(frames - 1) / 10] * 2f, sorted[(frames - 1) * 95 / 100] * 0.1f)
    val spans = mutableListOf<IntArray>()
    for (f in 0 until frames) {
        if (energy[f] <= threshold) continue
        val last = spans.lastOrNull()
        if (last != null && f - last[1] < Pause) last[1] = f + 1 else spans += intArrayOf(f, f + 1)
    }
    if (spans.isEmpty()) return loud
    val cuts = spans.map { max(0, it[0] - Keep) * Frame to min(frames, it[1] + Keep) * Frame }
    val out = FloatArray(cuts.sumOf { it.second - it.first })
    var at = 0
    for ((from, to) in cuts) { loud.copyInto(out, at, from, to); at += to - from }
    return out
}

/** The same sound played [by] times as fast. */
internal fun faster(sound: FloatArray, by: Float) = FloatArray((sound.size / by).toInt()) { i ->
    val at = i * by
    val from = at.toInt().coerceAtMost(sound.size - 1)
    sound[from] + (sound[min(from + 1, sound.size - 1)] - sound[from]) * (at - from)
}
