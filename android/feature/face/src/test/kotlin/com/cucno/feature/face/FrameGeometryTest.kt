package com.cucno.feature.face

import com.cucno.core.domain.model.NormalizedRect
import org.junit.Assert.assertEquals
import org.junit.Test

class FrameGeometryTest {
    private val box = NormalizedRect(0.25f, 0.25f, 0.5f, 0.5f)

    @Test fun turnedFrameFillsATallViewAndLosesItsSides() {
        // 640x480 turned is 480x640; filling 300x600 scales by 0.9375 and cuts 75 off each side.
        assertEquals(ScreenBox(37.5f, 150f, 112.5f, 150f), onScreen(box, 640, 480, 90, false, 300f, 600f))
        assertEquals(ScreenBox(150f, 150f, 112.5f, 150f), onScreen(box, 640, 480, 270, true, 300f, 600f))
    }

    @Test fun uprightFrameIsCutAtTopAndBottom() {
        assertEquals(ScreenBox(160f, 40f, 160f, 120f), onScreen(box, 640, 480, 0, false, 640f, 320f))
    }
}
