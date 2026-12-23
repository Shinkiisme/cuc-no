package com.cucno.app.ui.month

import org.junit.Assert.assertEquals
import org.junit.Test

class DurationTest {
    @Test
    fun wordsUseTheLargestWholeUnit() {
        val minute = 60_000L
        val day = 24 * 60 * minute
        assertEquals("dưới 1 phút", durationWords(0))
        assertEquals("dưới 1 phút", durationWords(minute - 1))
        assertEquals("5 phút", durationWords(5 * minute))
        assertEquals("59 phút", durationWords(60 * minute - 1))
        assertEquals("3 giờ", durationWords(3 * 60 * minute))
        assertEquals("23 giờ", durationWords(day - 1))
        assertEquals("1 ngày", durationWords(day))
        assertEquals("12 ngày", durationWords(12 * day))
    }
}
