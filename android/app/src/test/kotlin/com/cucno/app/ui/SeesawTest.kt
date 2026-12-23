package com.cucno.app.ui

import com.cucno.app.ui.turn.Seesaw
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeesawTest {
    private val people = listOf(Triple("Tôi", 0, 0L), Triple("Huy", 2, 150_000L), Triple("Lan", 5, 40_000L), Triple("Vy", 1, 0L))

    private fun Seesaw.run(seconds: Float) { var t = 0f; while (t < seconds && !still) { tick(1 / 120f); t += 1 / 120f } }

    @Test fun whoeverOwesMostSlidesToTheEndAndGetsTheBill() {
        var landings = 0
        val saw = Seesaw().apply { resize(160f); onLand = { landings++ }; show(people, "Huy") }
        saw.run(12f)
        assertTrue("comes to rest", saw.still)
        assertEquals("Huy", saw.riders.last().name)
        assertTrue(saw.angle > 0 && saw.landed && saw.bill == 0f)
        assertTrue("on the plank, side by side", saw.riders.all { it.x - it.w / 2 >= -161f && it.x + it.w / 2 <= 161f } && saw.riders.zipWithNext().all { (a, b) -> a.x + a.w / 2 <= b.x - b.w / 2 })
        assertEquals(1, landings)
        // Pushed the other way they all slide over, and come back.
        val atEnd = saw.riders.last().x
        saw.held = -1f
        repeat(240) { saw.tick(1 / 120f) }
        assertTrue("x ${saw.riders.last().x} from $atEnd, angle ${saw.angle}", saw.angle < 0 && saw.riders.last().x < atEnd - 30f && saw.riders.first().x < -100f)
        saw.held = null
        saw.run(12f)
        assertTrue(saw.angle > 0 && saw.still && landings == 1)
        // Paid: level again, no bill.
        saw.show(people.map { it.copy(third = 0) }, null)
        saw.run(12f)
        assertTrue(saw.still && saw.angle == 0f && saw.bill == Seesaw.Away)
        assertNull(saw.payer)
    }

    @Test fun drawnOutOfTheMiddleTheyJumpToTheEnd() {
        val saw = Seesaw().apply { resize(160f); show(people.map { it.copy(third = 0) }, null) }
        saw.run(12f)
        saw.show(people.map { it.copy(third = 0) }, "Tôi")
        saw.run(12f)
        assertTrue(saw.still && saw.riders.last().name == "Tôi")
        val calm = Seesaw().apply { resize(160f); show(people, "Huy"); finish() }
        assertTrue(calm.still && calm.landed)
    }
}
