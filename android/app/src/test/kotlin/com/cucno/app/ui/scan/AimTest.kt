package com.cucno.app.ui.scan

import com.cucno.core.domain.model.NormalizedRect
import com.cucno.feature.face.LiveFaces
import com.cucno.feature.face.ScreenBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AimTest {
    private fun face(id: Int, x: Float) = LiveFaces.Seen(id, NormalizedRect(0f, 0f, 0f, 0f), LiveFaces.State.KNOWN, "$id") to ScreenBox(x - 40f, 160f, 80f, 80f)
    private val table = listOf(face(1, 80f), face(2, 330f))

    @Test fun takesTheNearestFaceOnceItIsHeldStill() {
        val aim = Aim()
        assertNull("not at once", aim.look(table, 100f, 200f, 0))
        assertEquals(1, aim.look(table, 100f, 200f, 300)?.id)
        assertEquals("a glance past somebody", 1, aim.look(table, 320f, 200f, 400)?.id)
        assertEquals(1, aim.look(table, 100f, 200f, 500)?.id)
        aim.look(table, 320f, 200f, 600)
        assertEquals(2, aim.look(table, 320f, 200f, 900)?.id)
    }

    @Test fun pointsAtNobodyBetweenTwoPeople() {
        val aim = Aim()
        aim.look(table, 205f, 200f, 0)
        assertNull(aim.look(table, 205f, 200f, 300))
    }
}
