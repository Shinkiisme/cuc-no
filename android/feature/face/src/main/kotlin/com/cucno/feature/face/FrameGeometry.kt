package com.cucno.feature.face

import com.cucno.core.domain.model.NormalizedRect
import kotlin.math.max

data class ScreenBox(val left: Float, val top: Float, val width: Float, val height: Float)

/**
 * Where a face sits on the screen. [box] is in the frame turned upright; the camera delivers [bufferWidth] by
 * [bufferHeight] and needs [rotation] degrees to get there. The preview fills the view, cutting off what does not fit,
 * and the front camera's is a mirror.
 */
fun onScreen(box: NormalizedRect, bufferWidth: Int, bufferHeight: Int, rotation: Int, mirrored: Boolean, viewWidth: Float, viewHeight: Float): ScreenBox {
    val turned = rotation % 180 != 0
    val w = (if (turned) bufferHeight else bufferWidth).toFloat()
    val h = (if (turned) bufferWidth else bufferHeight).toFloat()
    val scale = max(viewWidth / w, viewHeight / h)
    val width = (box.right - box.left) * w * scale
    val left = (viewWidth - w * scale) / 2 + box.left * w * scale
    return ScreenBox(if (mirrored) viewWidth - left - width else left, (viewHeight - h * scale) / 2 + box.top * h * scale,
        width, (box.bottom - box.top) * h * scale)
}
