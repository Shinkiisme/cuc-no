package com.cucno.app.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import com.cucno.app.R
import com.cucno.app.safeLaunch
import com.cucno.core.domain.model.MoneyVnd
import com.cucno.core.domain.model.PayTo
import com.cucno.core.domain.model.payNote
import com.cucno.core.domain.model.payCode
import com.cucno.core.domain.model.vietQr
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.objdetect.QRCodeEncoder
import org.opencv.objdetect.QRCodeEncoder_Params

/** Everything somebody needs to pay their share: scan, and the bank app has it all filled in. */
data class PayRequest(val name: String, val order: String, val amountVnd: Long, val to: PayTo, val note: String) {
    constructor(sessionId: String, order: String, personId: String, name: String, amountVnd: Long, to: PayTo) :
        this(name, order, amountVnd, to, payNote(payCode(sessionId, personId), name))
}

/** The code with one pixel per dot; null when the picture library cannot load on this phone. */
fun PayRequest.qr(): Bitmap? = qrBitmap(to.vietQr(amountVnd, note))

fun qrBitmap(content: String): Bitmap? = runCatching {
    check(OpenCVLoader.initLocal())
    val dots = Mat()
    try {
        QRCodeEncoder.create(QRCodeEncoder_Params().apply { set_correction_level(QRCodeEncoder.CORRECT_LEVEL_M) }).encode(content, dots)
        createBitmap(dots.cols(), dots.rows()).also { Utils.matToBitmap(dots, it) }
    } finally {
        dots.release()
    }
}.getOrNull()

/** The picture to send: chat apps often drop the text beside a picture, so it says everything itself. */
fun PayRequest.picture(context: Context, qr: Bitmap): Bitmap {
    val width = 900
    val out = createBitmap(width, 1240)
    val canvas = Canvas(out).apply { drawColor(Color.WHITE) }
    val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = ResourcesCompat.getFont(context, R.font.plus_jakarta_sans); fontVariationSettings = "'wght' 650"; fontFeatureSettings = "tnum"; textAlign = Paint.Align.CENTER }
    fun line(text: String, y: Float, size: Float, color: Int = Color.BLACK) {
        pen.textSize = size
        pen.color = color
        pen.measureText(text).let { if (it > width - 80) pen.textSize = size * (width - 80) / it }
        canvas.drawText(text, width / 2f, y, pen)
    }
    val grey = Color.rgb(90, 90, 90)
    line("$name · $order", 90f, 44f, grey)
    line(MoneyVnd.formatVnd(amountVnd), 190f, 96f)
    canvas.drawBitmap(qr, null, Rect(100, 230, 800, 930), Paint().apply { isFilterBitmap = false })
    line("${to.bank.name} ${to.account}", 1000f, 50f)
    if (to.owner.isNotEmpty()) line(to.owner, 1062f, 40f, grey)
    line("Nội dung: $note", 1150f, 44f)
    return out
}

/** Opens the phone's share sheet with the picture. Returns false when no share target exists. */
suspend fun PayRequest.share(context: Context, qr: Bitmap, message: String): Boolean {
    val chooser = withContext(Dispatchers.IO) { pictureChooser(context, picture(context, qr), "Gửi mã QR", message) }
    var ok = true
    safeLaunch({ ok = false }) { context.startActivity(chooser) }
    return ok
}

/** Writes [picture] to the cache, recycles it and returns the share sheet that offers it. */
fun pictureChooser(context: Context, picture: Bitmap, title: String, message: String? = null): Intent {
    val folder = File(context.cacheDir, "share").apply {
        mkdirs()
        val cutoff = System.currentTimeMillis() - 60_000L
        listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
    }
    val file = File(folder, "CucNo-${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(6)}.png")
    try {
        file.outputStream().use { check(picture.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    } finally {
        picture.recycle()
    }
    val uri: Uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    message?.let { send.putExtra(Intent.EXTRA_TEXT, it) }
    send.clipData = ClipData.newRawUri(null, uri) // Lets the share sheet show a preview.
    return Intent.createChooser(send, title)
}

fun shareText(context: Context, text: String) = safeLaunch {
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Gửi lời nhắc"))
}
