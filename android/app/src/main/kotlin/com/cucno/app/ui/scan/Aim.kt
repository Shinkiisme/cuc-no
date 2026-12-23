package com.cucno.app.ui.scan

import com.cucno.feature.face.LiveFaces
import com.cucno.feature.face.ScreenBox
import kotlin.math.hypot

/** Who the phone is pointed at: the face nearest the middle, once it has been that for a moment. */
class Aim {
    private var at: Int? = null
    private var next: Int? = null
    private var since = 0L

    fun look(seen: List<Pair<LiveFaces.Seen, ScreenBox>>, x: Float, y: Float, now: Long): LiveFaces.Seen? {
        val near = seen.map { (face, box) -> Triple(face, box, hypot(box.left + box.width / 2 - x, box.top + box.height / 2 - y)) }
            // Between two people the phone points at nobody.
            .filter { (_, box, away) -> away < box.width * REACH }.minByOrNull { it.third }?.first
        if (near?.id != next) { next = near?.id; since = now }
        if (now - since >= STEADY_MS) at = next
        return seen.firstOrNull { it.first.id == at }?.first
    }

    private companion object {
        const val REACH = 1.2f
        const val STEADY_MS = 250L
    }
}
