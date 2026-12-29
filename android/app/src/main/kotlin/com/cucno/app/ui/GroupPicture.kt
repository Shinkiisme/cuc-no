package com.cucno.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Picture
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import com.cucno.app.AppSettingsStore
import com.cucno.app.R
import com.cucno.app.safeLaunch
import com.cucno.app.ui.components.Pose
import com.cucno.app.ui.components.dress
import com.cucno.app.ui.components.drawBuddy
import com.cucno.app.ui.components.formOf
import com.cucno.app.ui.theme.PosterInk
import com.cucno.app.ui.theme.PosterLow
import com.cucno.app.ui.theme.PosterQuiet
import com.cucno.app.ui.theme.PosterTop
import com.cucno.core.domain.model.MoneyVnd
import com.cucno.core.domain.model.PayTo
import com.cucno.core.domain.model.SessionLedgerSummary
import com.cucno.core.domain.model.payNote
import com.cucno.core.domain.model.vietQr
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.Canvas as ComposeCanvas

private class Owes(val name: String, val look: Int, val amountVnd: Long)

private const val Wide = 360f
private const val Scale = 3
private const val Body = 52f
private const val QrSide = 200f

/** Sends the order to the group chat as one picture that says everything by itself; false when nobody has anything to send. */
suspend fun sendGroupPicture(context: Context, settings: AppSettingsStore, summary: SessionLedgerSummary): Boolean {
    val payTo = settings.payTo(summary.session.payerName)
    val message = groupMessage(summary, payTo) ?: return false
    val owing = summary.personSummaries.filter { it.canRemindIndividually }.sortedByDescending { it.remainingVnd }
    val looks = dress(owing.map { it.person.id }, settings.looks)
    val people = owing.map { Owes(it.person.displayName, looks.getValue(it.person.id), it.remainingVnd) }
    val same = if (people.size > 1) people.map { it.amountVnd }.distinct().singleOrNull() else null
    // shortcut: one code for everybody, so its note names no person; money is matched by sender and amount. Personal codes are in the text.
    val qr = withContext(Dispatchers.Default) {
        payTo?.let { qrBitmap(it.vietQr(same, payNote("", summary.session.title).ifEmpty { "CUC NO" })) }
    }
    val columns = when { people.size <= 4 -> people.size; people.size in 5..6 || people.size == 9 -> 3; else -> 4 }
    val row = Body + if (same != null) 30f else 48f
    val top = if (same != null) 112f else 70f
    val below = top + (people.size + columns - 1) / columns * row
    val height = below + (if (payTo == null) 0f else (if (qr == null) 16f else QrSide + 48f) + 50f) + 12f
    val font = ResourcesCompat.getFont(context, R.font.plus_jakarta_sans)!!

    // The bodies share paths with what is on screen, so they are recorded here and only turned into pixels elsewhere.
    val drawing = Picture()
    val width = (Wide * Scale).toInt()
    val tall = (height * Scale).toInt()
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, ComposeCanvas(drawing.beginRecording(width, tall)), Size(width.toFloat(), tall.toFloat())) {
        drawRect(Brush.verticalGradient(listOf(PosterTop, PosterLow)))
        scale(Scale.toFloat(), Offset.Zero) {
            line(font, summary.session.title, Wide / 2, 46f, 28f, Wide - 32f)
            if (same != null) line(font, "Mỗi người ${MoneyVnd.formatVnd(same)}", Wide / 2, 90f, 32f, Wide - 24f)
            val cell = Wide / columns
            people.chunked(columns).forEachIndexed { r, some ->
                val ground = top + r * row + Body
                some.forEachIndexed { i, who ->
                    val x = Wide / 2 + (i - (some.size - 1) / 2f) * cell
                    val form = formOf(who.look)
                    val unit = min(Body / form.wide, Body / (form.tall * if (form.hair > 0) 1.15f else 1f))
                    drawBuddy(who.look, Pose(), x, ground, unit * form.wide, unit * form.tall, night = false)
                    line(font, who.name, x, ground + 20f, 15f, cell - 8f)
                    if (same == null) line(font, MoneyVnd.formatVnd(who.amountVnd), x, ground + 38f, 15f, cell - 6f)
                }
            }
            if (payTo != null) payment(font, payTo, qr, below)
        }
    }
    drawing.endRecording()
    val chooser = withContext(Dispatchers.IO) {
        val bitmap = createBitmap(width, tall)
        android.graphics.Canvas(bitmap).drawPicture(drawing)
        pictureChooser(context, bitmap, "Gửi vào nhóm", message)
    }
    var ok = true
    safeLaunch({ ok = false }) { context.startActivity(chooser) }
    return ok
}

private fun DrawScope.payment(font: Typeface, to: PayTo, qr: Bitmap?, from: Float) {
    var y = from + 16f
    if (qr != null) {
        val left = (Wide - QrSide) / 2
        drawRoundRect(Color.White, Offset(left - 14f, y), Size(QrSide + 28f, QrSide + 28f), CornerRadius(18f))
        drawContext.canvas.nativeCanvas.drawBitmap(qr, null, RectF(left, y + 14f, left + QrSide, y + 14f + QrSide), Paint().apply { isFilterBitmap = false })
        y += QrSide + 32f
    }
    line(font, "${to.bank.name} ${to.account}", Wide / 2, y + 22f, 18f, Wide - 32f)
    if (to.owner.isNotEmpty()) line(font, to.owner, Wide / 2, y + 42f, 14f, Wide - 32f, PosterQuiet)
}

private fun DrawScope.line(font: Typeface, text: String, x: Float, y: Float, size: Float, room: Float, color: Color = PosterInk) {
    val pen = TextPaint(TextPaint.ANTI_ALIAS_FLAG or TextPaint.LINEAR_TEXT_FLAG or TextPaint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = font
        fontVariationSettings = "'wght' 700"
        fontFeatureSettings = "tnum"
        textAlign = Paint.Align.CENTER
        textSize = size
        this.color = color.toArgb()
    }
    // Shrinks as far as it stays readable, then cuts.
    val wide = pen.measureText(text)
    if (wide > room) pen.textSize = size * (room / wide).coerceAtLeast(0.7f)
    drawContext.canvas.nativeCanvas.drawText(TextUtils.ellipsize(text, pen, room, TextUtils.TruncateAt.END).toString(), x, y, pen)
}
