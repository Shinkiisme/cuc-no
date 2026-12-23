package com.cucno.app.ui.month

import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.cucno.app.ui.components.Pose
import com.cucno.app.ui.components.drawBuddy
import com.cucno.app.ui.components.formOf
import kotlin.math.min

/** Somebody on the poster: their name and the lines under it. */
class PosterPerson(val name: String, val look: Int, val lines: List<String>, val amount: String? = null) {
    val words get() = (listOf("$name ${lines.joinToString(" ")}") + listOfNotNull(amount)).joinToString(", ")
}

class Poster(val title: String, val foot: String, val biggest: PosterPerson, val fastest: PosterPerson?, val slowest: PosterPerson?) {
    /** Everything on it, for TalkBack. */
    val words get() = (listOf(title, biggest.words) + listOfNotNull(fastest?.words, slowest?.words) + foot).joinToString(". ")
}

private const val Wide = 360f
private const val Tall = 450f
const val PosterRatio = Wide / Tall

// The poster is a picture that leaves the phone: the same by day and by night.
private val SkyTop = Color(0xFFCFE2FA)
private val SkyLow = Color(0xFF9EC4F3)
private val Words = Color(0xFF16233F)
private val Quiet = Color(0xFF34466B)

private const val Ground = 268f

/** The whole poster, as wide as the canvas: the screen and the picture that is sent are both this. */
fun DrawScope.drawPoster(poster: Poster, font: Typeface) {
    drawRect(Brush.verticalGradient(listOf(SkyTop, SkyLow)))
    scale(size.width / Wide, Offset.Zero) {
        fun line(text: String, x: Float, y: Float, size: Float, room: Float, weight: Int = 640, color: Color = Words) {
            val pen = TextPaint(TextPaint.ANTI_ALIAS_FLAG or TextPaint.LINEAR_TEXT_FLAG or TextPaint.SUBPIXEL_TEXT_FLAG).apply {
                typeface = font
                fontVariationSettings = "'wght' $weight, 'opsz' ${if (size > 24f) 40 else 15}"
                textAlign = Paint.Align.CENTER
                textSize = size
                this.color = color.toArgb()
            }
            // Shrinks as far as it stays readable, then cuts.
            val width = pen.measureText(text)
            if (width > room) pen.textSize = size * (room / width).coerceAtLeast(0.7f)
            drawContext.canvas.nativeCanvas.drawText(TextUtils.ellipsize(text, pen, room, TextUtils.TruncateAt.END).toString(), x, y, pen)
        }
        fun person(who: PosterPerson, x: Float, body: Float, room: Float) {
            val form = formOf(who.look)
            val unit = min(body / form.wide, body / (form.tall * if (form.hair > 0) 1.15f else 1f))
            drawBuddy(who.look, Pose(), x, Ground, unit * form.wide, unit * form.tall, night = false)
            line(who.name, x, Ground + 32f, 18f, room, 740)
            who.lines.forEachIndexed { i, text -> line(text, x, Ground + 54f + i * 18f, 14f, room, color = Quiet) }
            who.amount?.let { line(it, x, Ground + 56f + who.lines.size * 18f + 6f, 19f, room, 740) }
        }
        line(poster.title, Wide / 2, 56f, 30f, Wide - 32f, 740)
        // With somebody on one side only, the pair stands in the middle.
        val shift = 40f * ((if (poster.slowest == null) 1 else 0) - (if (poster.fastest == null) 1 else 0))
        person(poster.biggest, Wide / 2 + shift, 164f, 132f)
        poster.fastest?.let { person(it, 56f + shift, 76f, 100f) }
        poster.slowest?.let { person(it, Wide - 56f + shift, 76f, 100f) }
        line(poster.foot, Wide / 2, Tall - 24f, 14f, Wide - 32f, 740, Quiet)
    }
}
