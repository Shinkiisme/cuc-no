package com.cucno.feature.face

import com.cucno.core.domain.model.DetectedFaceBox
import com.cucno.core.domain.model.FaceSuggestion
import com.cucno.core.domain.model.FaceSuggestionStatus
import com.cucno.core.domain.model.NormalizedRect
import com.cucno.feature.face.LiveFaces.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveFacesTest {
    private val left = NormalizedRect(0.1f, 0.3f, 0.3f, 0.6f)
    private val right = NormalizedRect(0.6f, 0.3f, 0.8f, 0.6f)
    private val faces = LiveFaces()
    private var now = 0L

    /** One frame; each face is a box and the name the matcher suggests for it. */
    private fun frame(vararg seen: Pair<NormalizedRect, String?>) {
        now += 100
        val boxes = seen.mapIndexed { i, (box, _) -> DetectedFaceBox(i, box, 0.9f, emptyList(), floatArrayOf(1f, i.toFloat()), 100f) }
        faces.update(boxes, seen.mapIndexed { i, (box, name) ->
            FaceSuggestion(i, box, if (name == null) FaceSuggestionStatus.BELOW_THRESHOLD else FaceSuggestionStatus.SUGGESTED, name, name, emptyList(), "")
        }, now)
    }

    @Test fun knownAfterThreeFramesAndKeptThroughAShortGap() {
        repeat(2) { frame(left to "Huy") }
        assertEquals(State.LOOKING, faces.shown().single().state)
        frame(left to "Huy")
        assertEquals("Huy", faces.shown().single().name)
        assertFalse(faces.wants(left, now))
        assertTrue(faces.wants(left, now + 2_000))
        now += 800; frame()
        frame(left to null)
        assertEquals("Huy", faces.shown().single().name)
        now += 5_000; faces.forget(now)
        assertTrue(faces.shown().isEmpty())
        assertEquals(listOf("Huy"), faces.table)
    }

    @Test fun theFacePointedAtIsLookedAtFirst() {
        frame(left to null, right to null)
        val first = faces.shown().first { it.box == left }.id
        assertTrue(faces.wants(left, now, first))
        assertFalse(faces.wants(right, now, first))
        repeat(3) { frame(left to "Huy", right to null) }
        assertTrue("known now, so the others get their turn", faces.wants(right, now, first))
    }

    @Test fun theNextPersonInTheSamePlaceDoesNotInheritTheName() {
        fun look(vararg vector: Float) = faces.update(listOf(DetectedFaceBox(0, left, 0.9f, emptyList(), vector, 100f)),
            listOf(FaceSuggestion(0, left, FaceSuggestionStatus.BELOW_THRESHOLD, null, null, emptyList(), "")), now)
        look(1f, 0f)
        val first = faces.shown().single()
        faces.name(first, "Huy")
        now += 500
        assertTrue("the one pointed at is checked often", faces.wants(left, now, first.id))
        look(1f, 0.1f)
        assertEquals("the same face turned a little", "Huy", faces.shown().single().name)
        now += 100
        assertTrue("moved far", faces.wants(NormalizedRect(0.2f, 0.3f, 0.4f, 0.6f), now, first.id))
        look(0f, 1f)
        assertEquals(null, faces.shown().single().name)
        assertTrue("typing a name must not hit the wrong face", faces.shown().single().id != first.id)
        assertEquals(listOf("Huy"), faces.table)
        repeat(3) { now += 100; look(1f, 0f) }
        assertEquals("Huy again when the phone comes back", "Huy", faces.shown().single().name)
    }

    @Test fun slowFramesStillKnowAFace() {
        repeat(3) { now += 1_500; faces.forget(now); frame(left to "Huy") }
        assertEquals("Huy", faces.shown().single().name)
    }

    @Test fun flickerNeverBecomesKnown() {
        repeat(20) { frame(left to if (it % 2 == 0) "Huy" else "Lan") }
        assertTrue(faces.table.isEmpty())
        assertEquals(State.STRANGER, faces.shown().single().state)
    }

    @Test fun strangerIsAskedAboutAndCanBeNamed() {
        repeat(7) { frame(left to null) }
        assertEquals(State.LOOKING, faces.shown().single().state)
        frame(left to null)
        val asked = faces.shown().single()
        assertEquals(State.STRANGER, asked.state)
        faces.name(asked, "Vy")
        assertEquals("Vy", faces.shown().single().name)
        assertEquals(setOf("Vy"), faces.learnable.keys)
        faces.remove("Vy")
        assertEquals(State.LOOKING, faces.shown().single().state)
    }

    @Test fun twoFacesNeverGetTheSamePerson() {
        repeat(3) { frame(left to "Huy") }
        repeat(5) { frame(left to "Huy", right to "Huy") }
        assertEquals(listOf("Huy", null), faces.shown().map { it.name })
    }

    @Test fun takenOutStaysOut() {
        repeat(3) { frame(left to "Huy") }
        faces.remove("Huy")
        now += 1_500
        repeat(3) { frame(left to "Huy") }
        assertTrue(faces.table.isEmpty())
    }
}
