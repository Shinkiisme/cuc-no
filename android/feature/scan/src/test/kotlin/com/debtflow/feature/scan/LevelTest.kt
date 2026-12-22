package com.debtflow.feature.scan

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Test

class LevelTest {
    @Test fun anyTurnComesOutUpright() {
        for (degrees in listOf(0, 12, -7, 90, 180, 270)) {
            val turn = degrees * PI / 180
            fun at(text: String, x: Double, y: Double) =
                Tilted(text, x * cos(turn) - y * sin(turn), x * sin(turn) + y * cos(turn), 200.0, 30.0, turn)
            val lines = level(listOf(at("Phở", 100.0, 100.0), at("55.000", 600.0, 100.0), at("Trà đá", 100.0, 160.0)))
            assertEquals("$degrees", listOf(0, 500, 0), lines.map { it.left })
            assertEquals("$degrees", listOf(0, 0, 60), lines.map { it.top })
        }
    }
}
