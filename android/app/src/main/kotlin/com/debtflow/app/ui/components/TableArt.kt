package com.debtflow.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.debtflow.app.ui.theme.Cobalt
import com.debtflow.app.ui.theme.Ink
import com.debtflow.app.ui.theme.Porcelain
import com.debtflow.app.ui.theme.Sun

/** The object that stands on each screen's table, half off the edge. Decoration only. */
enum class TableArt { Chopsticks, Coins, Teapot }

@Composable
fun BoxScope.TableArt(art: TableArt) {
    // Takes only the room of its visible part; the rest hangs off the edge of the screen.
    Box(Modifier.align(Alignment.TopEnd).size(114.dp, 104.dp).wrapContentSize(Alignment.TopStart, unbounded = true).offset(y = (-26).dp).size(176.dp)) {
        when (art) {
            TableArt.Chopsticks -> {
                Bowl("", null, 176.dp)
                Canvas(Modifier.fillMaxSize()) { chopsticks() }
            }
            TableArt.Coins -> {
                Bowl("", null, 176.dp)
                Canvas(Modifier.fillMaxSize()) { coins() }
            }
            TableArt.Teapot -> Canvas(Modifier.fillMaxSize()) { teapot() }
        }
    }
}

/** An old holed coin; [r] is its radius. */
fun DrawScope.drawCoin(at: Offset, r: Float) {
    drawCircle(Ink.copy(alpha = 0.2f), r, at + Offset(0f, r * 0.14f))
    drawCircle(Brush.linearGradient(listOf(lerp(Sun, Porcelain, 0.45f), Sun), at - Offset(r, r), at + Offset(r, r)), r, at)
    drawCircle(Color(0xFFB97A00), r * 0.86f, at, style = Stroke(r * 0.07f))
    val hole = r * 0.5f
    drawRoundRect(Color(0xFF7A4B00), at - Offset(hole / 2, hole / 2), Size(hole, hole), CornerRadius(hole * 0.15f))
}

private fun DrawScope.coins() {
    val r = size.width * 0.135f
    listOf(0.40f to 0.40f, 0.60f to 0.44f, 0.36f to 0.60f, 0.55f to 0.64f, 0.47f to 0.51f).forEach { (x, y) -> drawCoin(Offset(size.width * x, size.height * y), r) }
}

private fun DrawScope.chopsticks() {
    val w = size.width * 0.045f
    for (i in 0..1) rotate(-38f + i * 7f, Offset(size.width * 0.9f, size.height * 0.2f)) {
        val top = size.height * (0.42f + i * 0.1f)
        val start = -size.width * 0.12f
        drawRoundRect(Ink.copy(alpha = 0.18f), Offset(start, top + w * 0.8f), Size(size.width * 1.2f, w), CornerRadius(w))
        drawRoundRect(Color(0xFFB4502A), Offset(start, top), Size(size.width * 1.2f, w), CornerRadius(w))
        drawRoundRect(Color(0xFFE08A4E), Offset(start, top), Size(size.width * 1.2f, w * 0.35f), CornerRadius(w))
        drawRect(Sun, Offset(size.width * 0.62f, top), Size(w * 0.7f, w))
    }
}

private fun DrawScope.teapot() {
    val r = size.width * 0.38f
    val c = center
    val glaze = Brush.radialGradient(0f to Porcelain, 0.7f to Color(0xFFF1F4FF), 1f to Color(0xFFC2CEF0), center = c - Offset(r * 0.3f, r * 0.4f), radius = r * 1.6f)
    val fall = c + Offset(0f, r * 0.24f)
    drawCircle(Brush.radialGradient(0.6f to Color(0x80060A32), 1f to Color(0x00060A32), center = fall, radius = r * 1.2f), r * 1.2f, fall)
    rotate(-28f, c) {
        // Spout to the left, handle behind the lid.
        drawRoundRect(glaze, Offset(c.x - r * 1.36f, c.y - r * 0.17f), Size(r * 0.7f, r * 0.34f), CornerRadius(r * 0.12f))
        drawOval(Cobalt, Offset(c.x - r * 1.34f, c.y - r * 0.1f), Size(r * 0.1f, r * 0.2f))
    }
    drawCircle(glaze, r, c)
    drawCircle(Cobalt, r * 0.97f, c, style = Stroke(r * 0.03f))
    drawLotus(c, r * 0.58f, r * 0.9f, 14, Cobalt, r * 0.022f, Cobalt.copy(alpha = 0.14f))
    drawCircle(Ink.copy(alpha = 0.14f), r * 0.52f, c + Offset(0f, r * 0.05f))
    drawCircle(glaze, r * 0.5f, c)
    drawCircle(Cobalt, r * 0.45f, c, style = Stroke(r * 0.025f))
    drawCircle(Ink.copy(alpha = 0.22f), r * 0.17f, c + Offset(0f, r * 0.06f))
    drawCircle(Cobalt, r * 0.16f, c)
    drawCircle(Porcelain.copy(alpha = 0.8f), r * 0.04f, c - Offset(r * 0.05f, r * 0.06f))
}
