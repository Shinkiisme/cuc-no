package com.cucno.feature.voice

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

private const val Frame = 320 // 20 ms at 16 kHz
private const val Pause = 50 // frames (1.0 s): only a silence this long is cut out
private const val Keep = 15 // frames (0.3 s) of silence left on each side of speech

/** Quiet speech is made louder and long true silences are cut out; noisy audio is left whole so quiet syllables are not lost. */
internal fun tidy(sound: FloatArray): FloatArray {
    val peak = sound.maxOfOrNull { abs(it) } ?: return sound
    val gain = if (peak > 0f && peak < 0.9f) 0.9f / peak else 1f
    val loud = FloatArray(sound.size) { sound[it] * gain }
    val frames = loud.size / Frame
    if (frames <= Pause) return loud
    // Per-frame DC-removed RMS keeps low-frequency voiced initials and vowels strong.
    val energy = FloatArray(frames) { f ->
        val start = f * Frame
        var mean = 0f
        for (i in start until start + Frame) mean += loud[i]
        mean /= Frame
        var sum = 0f
        for (i in start until start + Frame) { val d = loud[i] - mean; sum += d * d }
        sqrt(sum / Frame)
    }
    val sorted = energy.sortedArray()
    val floor = sorted[(frames - 1) / 10]
    val high = sorted[(frames - 1) * 95 / 100]
    // Continuous background noise or continuous speech has no quiet floor to trim safely.
    if (high <= 0f || floor >= high * 0.15f) return loud
    val threshold = min(high * 0.06f, max(floor * 2f, 0.005f))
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
