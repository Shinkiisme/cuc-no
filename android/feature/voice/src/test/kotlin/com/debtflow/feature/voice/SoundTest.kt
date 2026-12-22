package com.debtflow.feature.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

class SoundTest {
    private fun tone(seconds: Double) = FloatArray((16000 * seconds).toInt()) { 0.05f * sin(it * 0.5f) }

    @Test fun longSilencesAreCutAndQuietSpeechIsRaised() {
        val out = tidy(tone(1.0) + FloatArray(16000 * 5) + tone(1.0))
        assertTrue("${out.size}", out.size in 16000 * 2..16000 * 3)
        assertEquals(0.9f, out.maxOf { abs(it) }, 0.01f)
    }

    @Test fun fasterIsShorterAndSoundsTheSame() {
        assertEquals(1000, faster(FloatArray(2000) { it.toFloat() }, 2f).size)
        assertEquals(30f, faster(FloatArray(100) { it.toFloat() }, 1.5f)[20], 0.01f)
        assertEquals(107, faster(FloatArray(100) { 0.5f }, 0.93f).count { it == 0.5f })
        assertEquals(0, faster(FloatArray(0), 0.93f).size)
    }

    @Test fun nothingAndPureSilenceStayAsTheyAre() {
        assertEquals(0, tidy(FloatArray(0)).size)
        assertEquals(100, tidy(FloatArray(100)).size)
        assertEquals(16000, tidy(FloatArray(16000)).size)
    }
}
