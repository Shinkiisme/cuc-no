package com.debtflow.app.ui.components

import android.graphics.Paint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.debtflow.app.ui.DebtFlowViewModel
import com.debtflow.app.ui.MainUiFormatting
import com.debtflow.app.ui.theme.FaceInk
import com.debtflow.app.ui.theme.Night
import com.debtflow.app.ui.theme.Outline
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/** The look of every saved person, by id. */
val LocalLooks = compositionLocalOf<Map<String, Int>> { emptyMap() }

private class Piece(val path: Path, val color: Color)
private class Figure(val behind: List<Piece>, val body: Piece, val front: List<Piece>)

private val figures = HashMap<Int, Figure>()

/** Paths are cut to the body once, here, so that drawing a frame is nothing but filling them. */
private fun figureOf(look: Int): Figure = figures.getOrPut(look) {
    val form = formOf(look)
    val body = parse(form.body)
    fun piece(p: Part, cut: Boolean): Piece {
        val path = if (p.line == 0f) parse(p.path) else AndroidPath().also { outline ->
            Paint().apply { style = Paint.Style.STROKE; strokeWidth = p.line; strokeCap = Paint.Cap.ROUND }.getFillPath(parse(p.path).asAndroidPath(), outline)
        }.asComposePath()
        return Piece(if (cut) Path.combine(PathOperation.Intersect, body, path) else path, shade(p.color, look))
    }
    Figure(form.behind.map { piece(it, false) }, Piece(body, shade(form.color, look)), form.front.map { piece(it, !form.spill) })
}

internal fun parse(path: String) = PathParser().parsePathString(path).toPath()

/** A second person with the same form gets it in another colour. */
private fun shade(color: Long, look: Int): Color {
    val turn = look / Forms.size
    if (turn == 0) return Color(color)
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(color.toInt(), hsv)
    hsv[0] = (hsv[0] + turn * 137f) % 360f
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** Everything about a body that can be pushed around. Lengths are dp of the size it is drawn at; the face takes no notice. */
open class Pose {
    /** The top: down by [oy], sideways by [ox]. */
    var ox = 0f; var oy = 0f
    /** Where the eyes point, -1..1. */
    var lookX = 0f; var lookY = 0f
    var angle = 0f
    var melt = 0f
    /** 1 is its back to you. */
    var turned = 0f
    var hair = 1f
    var shut = false
}

private val Still = Pose()
private val matrix = Matrix()
private val scratch = Path()
val CoinRim = Color(0xFFE9A51B)
val CoinFace = Color(0xFFFFCB45)

/** The height a body of [h] has right now. */
fun Pose.heightOf(h: Float) = max(h - oy, h * 0.22f)

/** One person standing at ([x], [y]). The caller has already scaled the canvas to dp. */
fun DrawScope.drawBuddy(look: Int, pose: Pose, x: Float, y: Float, w: Float, h: Float, paid: Boolean = false, k: Float = 1f) {
    val form = formOf(look)
    val figure = figureOf(look)
    val tall = max(h * (1f - pose.melt * 0.62f) - pose.oy * k, h * 0.22f)
    val wide = w * sqrt(h / tall).coerceIn(0.6f, 1.34f) * (1f + pose.melt * 0.12f)
    val lean = pose.ox * k
    withTransform({
        translate(x, y)
        if (pose.angle != 0f) {
            // Tips over its own corner, and comes to rest over its own name.
            val c = sign(pose.angle) * wide * 0.42f
            translate(c - (c + sign(pose.angle) * tall * 0.46f) * abs(sin(pose.angle)), 0f)
            rotate(Math.toDegrees(pose.angle.toDouble()).toFloat(), Offset.Zero)
            translate(-c, 0f)
        }
    }) {
        repeat(form.hair) {
            if (pose.hair > 0.03f) {
                val l = pose.hair
                scratch.rewind()
                scratch.moveTo(lean, -tall + h * 0.03f)
                scratch.quadraticTo(lean, -tall - h * 0.1f * l, lean + (w * 0.06f - lean * 0.25f) * l, -tall - h * 0.15f * l)
                drawPath(scratch, if (Night) Color(0xFFAAB6D6) else FaceInk, style = Stroke(max(1.6f, w * 0.022f), cap = StrokeCap.Round))
            }
        }
        matrix.reset()
        matrix[0, 0] = wide / 100f; matrix[1, 0] = -lean / 100f; matrix[1, 1] = tall / 100f
        withTransform({ transform(matrix) }) {
            figure.behind.forEach { drawPath(it.path, it.color) }
            drawPath(figure.body.path, figure.body.color)
            figure.front.forEach { drawPath(it.path, it.color) }
            if (pose.turned in 0.01f..0.99f) clipPath(figure.body.path) {
                withTransform({ matrix.invert(); transform(matrix) }) { drawFace(form, pose, w, wide, tall, lean) }
            }
        }
        if (pose.turned < 0.01f) drawFace(form, pose, w, wide, tall, lean)
        if (paid) drawCoin(lean, -tall - w * 0.08f, w * 0.15f)
    }
}

private fun DrawScope.drawFace(form: Form, pose: Pose, w: Float, wide: Float, tall: Float, lean: Float) {
    val y = -tall * form.eyes + pose.lookY * tall * 0.035f
    val x = lean * form.eyes * 0.9f + pose.lookX * w * 0.06f + pose.turned * wide * 1.05f
    val e = max(w * 0.03f, 1.5f)
    val pen = e * 0.95f
    fun line(x0: Float, y0: Float, x1: Float, y1: Float, width: Float = pen, color: Color = FaceInk) = drawLine(color, Offset(x0, y0), Offset(x1, y1), width, StrokeCap.Round)
    fun dot(cx: Float, cy: Float, rx: Float, ry: Float, color: Color = FaceInk) = drawOval(color, Offset(cx - rx, cy - ry), Size(rx * 2, ry * 2))
    fun curve(width: Float, build: Path.() -> Unit) { scratch.rewind(); scratch.build(); drawPath(scratch, FaceInk, style = Stroke(width, cap = StrokeCap.Round)) }
    for (side in -1..1 step 2) {
        val at = x + side * form.gap * wide * 0.92f
        if (pose.shut) line(at - e * 1.3f, y, at + e * 1.3f, y) else {
            dot(at, y, e, e * 1.12f)
            if (form.sleepy) line(at - e * 1.9f, y - e * 1.05f, at + e * 1.9f, y - e * 1.05f)
        }
    }
    val my = y + w * 0.075f * form.mouthDrop
    val mw = w * 0.034f
    val lip = e * 0.85f
    when (form.mouth) {
        Mouth.Flat -> line(x - mw, my, x + mw, my, lip)
        Mouth.Dot -> dot(x, my, e * 0.55f, e * 0.5f)
        Mouth.Round -> dot(x, my, e * 0.95f, e * 1.15f)
        Mouth.Smile -> curve(lip) { moveTo(x - mw, my - mw * 0.2f); quadraticTo(x, my + mw * 0.9f, x + mw, my - mw * 0.2f) }
        Mouth.Wide -> curve(lip) { moveTo(x - w * 0.2f, my); quadraticTo(x, my + w * 0.02f, x + w * 0.2f, my) }
        Mouth.Cat -> {
            curve(lip) { moveTo(x - mw * 1.5f, my - mw * 0.2f); quadraticTo(x - mw * 0.75f, my + mw, x, my - mw * 0.3f); quadraticTo(x + mw * 0.75f, my + mw, x + mw * 1.5f, my - mw * 0.2f) }
            for (i in -1..1 step 2) for (j in -1..1 step 2) line(x + i * w * 0.24f, my - mw * 0.2f + j * w * 0.012f, x + i * w * 0.34f, my - mw * 0.2f + j * w * 0.032f, e * 0.5f)
        }
        Mouth.Beak -> { dot(x, my - w * 0.012f, w * 0.075f, w * 0.038f, Color(0xFFFF9F3F)); line(x - w * 0.055f, my - w * 0.01f, x + w * 0.055f, my - w * 0.01f, e * 0.5f, Color(0xFFD9771E)) }
        Mouth.Peck -> {
            scratch.rewind(); scratch.moveTo(x - w * 0.035f, my - w * 0.035f); scratch.lineTo(x + w * 0.035f, my - w * 0.035f); scratch.lineTo(x, my + w * 0.03f); scratch.close()
            drawPath(scratch, Color(0xFFF2A93B))
        }
        Mouth.Muzzle -> {
            drawRoundRect(Color(0xFFA67B52), Offset(x - w * 0.15f, my - w * 0.055f), Size(w * 0.3f, w * 0.2f), CornerRadius(w * 0.085f))
            dot(x - w * 0.045f, my + w * 0.01f, e * 0.62f, e * 0.8f); dot(x + w * 0.045f, my + w * 0.01f, e * 0.62f, e * 0.8f)
            line(x - mw, my + w * 0.085f, x + mw, my + w * 0.085f, lip)
        }
    }
}

fun DrawScope.drawCoin(x: Float, y: Float, r: Float) {
    drawCircle(CoinRim, r, Offset(x, y + r * 0.1f))
    drawCircle(CoinFace, r, Offset(x, y))
    // Large enough to look empty without one.
    if (r > 26f) drawCircle(CoinRim, r * 0.76f, Offset(x, y), style = Stroke(r * 0.045f))
}

/** The soft spot under whoever stands on the floor. */
fun DrawScope.drawGround(x: Float, y: Float, rx: Float, ry: Float) = scale(1f, ry / rx, Offset(x, y)) {
    val c = if (Night) Color(0xFF00020E) else Color(0xFF263E68)
    drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.2f), c.copy(alpha = 0f)), Offset(x, y), rx), rx, Offset(x, y))
}

/** Someone standing still, as large as fits. Decoration: the name is always next to it. */
@Composable
fun Buddy(look: Int, size: Dp, modifier: Modifier = Modifier, paid: Boolean = false) {
    Box(modifier.size(size).clearAndSetSemantics {}.drawBehind {
        val form = formOf(look)
        val side = this.size.minDimension / density
        val unit = min(side * 0.94f / form.wide, side * (if (paid) 0.94f else 0.92f) / (form.tall * (if (form.hair > 0) 1.15f else 1f) + if (paid) 0.24f * form.wide else 0f))
        scale(density, density, Offset.Zero) { drawBuddy(look, Still, side / 2, side * 0.96f, unit * form.wide, unit * form.tall, paid) }
    })
}

/** The look of a person we know by [id] or [name]; null when nobody is called that. */
@Composable
fun lookOf(id: String?, name: String?): Int? {
    val looks = LocalLooks.current
    return looks[id] ?: LocalPeople.current.firstOrNull { MainUiFormatting.nameMatches(it, name) }?.let { looks[it.id] }
}

/** Looks for names being typed in: known people keep theirs, the others get the ones they will have once saved. */
@Composable
fun looksFor(names: List<String>): List<Int> {
    val taken = LocalLooks.current.values.toMutableList()
    // Whoever fronted the money is not saved as somebody who owes, so they must not use up a look the others will get.
    return names.map { name -> lookOf(null, name) ?: if (name == DebtFlowViewModel.WRITER) Queue.last() else freeLook(taken).also(taken::add) }
}

@Composable
fun PersonBuddy(name: String?, id: String? = null, size: Dp = 48.dp, modifier: Modifier = Modifier, paid: Boolean = false) {
    lookOf(id, name)?.let { Buddy(it, size, modifier, paid) } ?: Nobody(size, modifier)
}

/** Whoever sent the money: them when we know them, the coin when we do not. */
@Composable
fun SenderPicture(name: String?, size: Dp = 48.dp) {
    lookOf(null, name)?.let { Buddy(it, size) } ?: Box(Modifier.size(size).clearAndSetSemantics {}.drawBehind { val c = this.size.minDimension / density / 2; scale(density, density, Offset.Zero) { drawCoin(c, c, c * 0.8f) } })
}

/** A place nobody has been put in yet. */
@Composable
private fun Nobody(size: Dp, modifier: Modifier) {
    Box(modifier.size(size).clearAndSetSemantics {}.drawBehind { drawCircle(Outline, this.size.minDimension * 0.38f, style = Stroke(1.5.dp.toPx(), pathEffect = Dashes)) })
}

private val Dashes = PathEffect.dashPathEffect(floatArrayOf(9f, 9f))
