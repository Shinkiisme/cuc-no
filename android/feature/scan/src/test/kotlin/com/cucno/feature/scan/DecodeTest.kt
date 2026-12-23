package com.cucno.feature.scan

import org.junit.Assert.assertEquals
import org.junit.Test

class DecodeTest {
    @Test fun repeatsMergeAndBlanksSeparate() {
        val classes = listOf("", "p", "h", "ở")
        val steps = listOf(1, 1, 0, 2, 3, 3, 0, 3)
        val scores = FloatArray(steps.size * classes.size) { if (it % classes.size == steps[it / classes.size]) 1f else 0f }

        assertEquals("phởở", decode(scores, classes))
    }
}
