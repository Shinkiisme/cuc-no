package com.debtflow.feature.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.debtflow.core.domain.model.OcrLine
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.IOException
import java.io.InputStream
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class BillPhotoReader(context: Context) {
    private val resolver = context.applicationContext.contentResolver

    /** Boxes are in pixels of the upright, possibly scaled-down image. Throws when the photo cannot be read. */
    suspend fun read(uri: Uri): List<OcrLine> = withContext(Dispatchers.IO) {
        val bitmap = load(uri)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)))
                .textBlocks.flatMap { it.lines }
                .mapNotNull { line -> line.boundingBox?.let { OcrLine(line.text, it.left, it.top, it.right, it.bottom) } }
        } finally {
            recognizer.close()
            bitmap.recycle()
        }
    }

    private fun load(uri: Uri): Bitmap {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(uri) { BitmapFactory.decodeStream(it, null, options) }
        val pixels = options.outWidth.toLong() * options.outHeight
        if (options.outWidth <= 0 || pixels <= 0) throw IOException("Not an image")
        // Limit the area, not the long side: a tall screenshot must keep its letters readable.
        var sample = 1
        while (pixels / (sample * sample * 4) >= MAX_PIXELS) sample *= 2
        options.inJustDecodeBounds = false
        options.inSampleSize = sample
        val decoded = open(uri) { BitmapFactory.decodeStream(it, null, options) } ?: throw IOException("Cannot decode image")
        val exif = open(uri) { ExifInterface(it) }
        val scale = minOf(1f, sqrt(MAX_PIXELS.toFloat() / (decoded.width.toLong() * decoded.height)))
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postRotate(exif.rotationDegrees.toFloat())
            if (exif.isFlipped) postScale(-1f, 1f)
        }
        val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (upright !== decoded) decoded.recycle()
        return upright
    }

    private fun <T> open(uri: Uri, use: (InputStream) -> T): T =
        (resolver.openInputStream(uri) ?: throw IOException("Cannot open image")).use(use)

    private companion object {
        const val MAX_PIXELS = 8_000_000
    }
}
