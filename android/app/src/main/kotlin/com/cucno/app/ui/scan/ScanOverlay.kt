package com.cucno.app.ui.scan

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.cucno.app.ui.MainUiFormatting
import com.cucno.app.ui.components.Pose
import com.cucno.app.ui.components.drawBuddy
import com.cucno.app.ui.components.drawCoin
import com.cucno.app.ui.components.formOf
import com.cucno.app.ui.components.isCalm
import com.cucno.app.ui.theme.Card
import com.cucno.app.ui.theme.FaceInk
import com.cucno.app.ui.theme.FrameAsk
import com.cucno.app.ui.theme.Ink
import com.cucno.app.ui.theme.TabularNumbers
import com.cucno.feature.face.LiveFaces
import com.cucno.feature.face.ScreenBox
import com.cucno.feature.face.onScreen
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sign

/** A lump on somebody's head: where it is in dp, how far it still has to fall, and the amount it shows. */
class Sprite(var x: Float, var y: Float, var w: Float) {
    var above = y
    var speed = 0f
    var soft = 0f
    var softSpeed = 0f
    var landed = false
    var amount = -1L
    val pose = Pose()

    /** True at the moment of landing. */
    fun step(toX: Float, toY: Float, toW: Float, target: Long, dt: Float, calm: Boolean): Boolean {
        val follow = if (calm) 1f else 1f - exp(-14f * dt)
        x += (toX - x) * follow; y += (toY - y) * follow; w += (toW - w) * follow
        val gap = target - amount
        // Counts in whole thousands, at least one a frame so it always arrives.
        amount = if (calm || amount < 0 || abs(gap) <= 1000) target
        else (amount + gap.sign * maxOf(1000L, (abs(gap) * (1f - exp(-5f * dt))).toLong())) / 1000 * 1000
        var lands = false
        if (!landed) {
            speed += 2400f * dt; above -= speed * dt
            if (calm || above <= 0f) { above = 0f; landed = true; lands = true; if (!calm) softSpeed = min(speed * 0.9f, 900f) }
        }
        // The same soft body as on the stage.
        softSpeed += (-soft * 240f - softSpeed * 8f) * dt; soft += softSpeed * dt
        pose.oy = soft
        return lands
    }
}

/** What stands on the picture right now; not state, the canvas reads it when told to draw. */
class Sprites {
    val byName = HashMap<String, Sprite>()
    var seen = emptyList<Pair<LiveFaces.Seen, ScreenBox>>()
    var touch = emptyList<Pair<Rect, LiveFaces.Seen>>()
}

@Composable
fun ScanOverlay(model: ScanModel, owed: Map<String, Long>, splitting: Boolean, looks: List<Int>, onTap: (LiveFaces.Seen) -> Unit) {
    val calm = isCalm()
    val haptics = LocalHapticFeedback.current
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge.merge(TabularNumbers)
    val sprites = model.sprites
    val now by rememberUpdatedState(owed)
    val tap by rememberUpdatedState(onTap)
    val size = remember { floatArrayOf(0f, 0f) }
    var tick by remember { mutableIntStateOf(0) }
    val lookOf = model.table.zip(looks).toMap()

    LaunchedEffect(model, calm) {
        var last = 0L
        while (true) {
            withFrameNanos { time ->
                val dt = ((time - last) / 1e9f).coerceIn(0f, 1 / 30f)
                last = time
                model.faces.forget(SystemClock.elapsedRealtime())
                val frame = model.frame?.takeIf { size[0] > 0f } ?: return@withFrameNanos
                sprites.seen = model.faces.shown().map { it to onScreen(it.box, frame.width, frame.height, frame.rotation, frame.mirrored, size[0], size[1]) }
                sprites.seen.forEach { (face, box) ->
                    val name = face.name ?: return@forEach
                    val x = box.left + box.width / 2
                    val y = box.top + box.height * 0.08f
                    val w = box.width.coerceIn(44f, 170f)
                    val sprite = sprites.byName.getOrPut(name) { Sprite(x, y, w).apply { above = y } }
                    if (sprite.step(x, y, w, now[name] ?: 0L, dt, calm)) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
                // Somebody taken out falls again if put back.
                sprites.byName.keys.retainAll(model.faces.table.toSet())
                tick++
            }
        }
    }

    Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
        detectTapGestures { at -> sprites.touch.lastOrNull { it.first.contains(at) }?.let { tap(it.second) } }
    }) {
        tick
        size[0] = this.size.width / density; size[1] = this.size.height / density
        val touch = ArrayList<Pair<Rect, LiveFaces.Seen>>()
        sprites.seen.forEach { (face, box) ->
            var area = Rect(box.left.dp.toPx(), box.top.dp.toPx(), (box.left + box.width).dp.toPx(), (box.top + box.height).dp.toPx())
            val name = face.name
            val sprite = name?.let(sprites.byName::get)
            val look = name?.let(lookOf::get)
            if (sprite != null && look != null) {
                val form = formOf(look)
                // Smaller near the top of the screen, so that face and amount stay in sight.
                val unit = minOf(sprite.w / form.wide, sprite.w * 1.05f / form.tall, (sprite.y - 124f) / form.tall).coerceAtLeast(38f)
                val bottom = sprite.y - sprite.above
                scale(density, density, Offset.Zero) { drawBuddy(look, sprite.pose, sprite.x, bottom, unit * form.wide, unit * form.tall) }
                val owes = sprite.amount
                val text = when {
                    splitting -> "$name ${MainUiFormatting.shortVnd(owes)}"
                    owes > 0 -> "$name còn ${MainUiFormatting.shortVnd(owes)}"
                    else -> "xong"
                }
                val top = bottom - unit * form.tall * (if (form.hair > 0) 1.15f else 1f)
                val pill = pill(measurer.measure(text, style.copy(color = Ink)), sprite.x.dp.toPx(), top.dp.toPx(), Card, coin = !splitting && owes <= 0)
                area = Rect(min(area.left, pill.left), min(area.top, pill.top), maxOf(area.right, pill.right), area.bottom)
            } else {
                corners(area)
                if (face.state == LiveFaces.State.STRANGER) {
                    val pill = pill(measurer.measure("Ai đây?", style.copy(color = FaceInk)), area.center.x, area.top, FrameAsk, coin = false)
                    area = Rect(min(area.left, pill.left), pill.top.coerceAtMost(area.bottom - 48.dp.toPx()), maxOf(area.right, pill.right), area.bottom)
                }
            }
            touch += area to face
        }
        sprites.touch = touch
    }
}

/** A small label whose bottom sits just above [bottom], kept on the screen. */
private fun DrawScope.pill(text: TextLayoutResult, centre: Float, bottom: Float, color: androidx.compose.ui.graphics.Color, coin: Boolean): Rect {
    val extra = if (coin) 22.dp.toPx() else 0f
    val w = text.size.width + extra + 24.dp.toPx()
    val h = text.size.height + 10.dp.toPx()
    val left = (centre - w / 2).coerceIn(0f, maxOf(0f, size.width - w))
    // Under the close button and its row.
    val top = (bottom - h - 4.dp.toPx()).coerceAtLeast(88.dp.toPx())
    drawRoundRect(color, Offset(left, top), Size(w, h), CornerRadius(h / 2))
    if (coin) drawCoin(left + 20.dp.toPx(), top + h / 2, 8.dp.toPx())
    drawText(text, topLeft = Offset(left + 12.dp.toPx() + extra, top + 5.dp.toPx()))
    return Rect(left, top, left + w, top + h)
}

/** Thin marks at the corners of a face the app is looking at. */
private fun DrawScope.corners(r: Rect) {
    val arm = r.width * 0.18f
    val pen = 2.dp.toPx()
    for ((x, dx) in listOf(r.left to arm, r.right to -arm)) for ((y, dy) in listOf(r.top to arm, r.bottom to -arm)) {
        drawLine(FrameAsk, Offset(x, y), Offset(x + dx, y), pen, StrokeCap.Round)
        drawLine(FrameAsk, Offset(x, y), Offset(x, y + dy), pen, StrokeCap.Round)
    }
}
