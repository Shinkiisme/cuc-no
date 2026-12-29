package com.cucno.feature.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.cucno.core.domain.model.BillDraft
import com.cucno.core.domain.model.OcrLine
import com.cucno.core.domain.model.Person
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.IOException
import java.io.InputStream
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class BillPhotoReader(context: Context) {
    private val resolver = context.applicationContext.contentResolver
    private val accents = AccentReader(context)

    /** Boxes are in pixels of the straightened, possibly scaled-down picture. Throws when the photo cannot be read. */
    suspend fun read(uri: Uri): List<OcrLine> = withPicture(uri) { bitmap, recognizer ->
        level(accented(bitmap, recognize(recognizer, bitmap)))
    }

    /**
     * Reads the bill, and when what was read does not add up to the printed total, reads it once more
     * from a closer, upright copy of the writing and keeps whichever came out better.
     */
    suspend fun readBill(uri: Uri, people: List<Person>): BillDraft = withPicture(uri) { bitmap, recognizer ->
        val lines = recognize(recognizer, bitmap)
        val first = BillParser.parse(level(lines), people)
        var closer: Bitmap? = null
        try {
            var best = Triple(first, bitmap, lines)
            if (!first.addsUp() && lines.isNotEmpty()) {
                ensureActive()
                closer = try {
                    closer(bitmap, lines)
                } catch (_: OutOfMemoryError) {
                    null
                }
                closer?.let { picture ->
                    val again = recognize(recognizer, picture)
                    val second = BillParser.parse(level(again), people)
                    // The first reading wins a tie.
                    if (better(first, second) === second) best = Triple(second, picture, again)
                }
            }
            // Accents last, once, on the reading that won.
            val (draft, picture, read) = best
            runCatching { better(BillParser.parse(level(accented(picture, read)), people), draft) }.getOrDefault(draft)
        } finally {
            closer?.recycle()
        }
    }

    private fun better(a: BillDraft, b: BillDraft) = maxOf(
        a, b, compareBy<BillDraft>({ it.addsUp() }, { it.statedTotalVnd != null }, { it.items.size })
            .thenByDescending { draft -> draft.items.count { it.reviewReason != null } }
    )

    private fun CoroutineScope.accented(picture: Bitmap, lines: List<Tilted>) = lines.map {
        ensureActive()
        Tilted(accents.reread(picture, it), it.x, it.y, it.width, it.height, it.angle)
    }

    private suspend fun <T> withPicture(uri: Uri, use: CoroutineScope.(Bitmap, TextRecognizer) -> T): T =
        withContext(Dispatchers.IO) {
            val bitmap = load(uri)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            try {
                use(bitmap, recognizer)
            } finally {
                recognizer.close()
                bitmap.recycle()
            }
        }

    private fun BillDraft.addsUp() = items.isNotEmpty() && statedTotalVnd != null &&
        items.sumOf { it.amountVnd } + charges.sumOf { it.amountVnd } == statedTotalVnd

    /** Cut down to the writing, turned upright, and resized to the letter height that reads best. */
    private fun closer(source: Bitmap, lines: List<Tilted>): Bitmap {
        val matrix = Matrix().apply { setRotate(Math.toDegrees(-direction(lines)).toFloat()) }
        val ends = lines.flatMap { line ->
            val dx = line.width / 2 * cos(line.angle)
            val dy = line.width / 2 * sin(line.angle)
            listOf(line.x - dx, line.y - dy, line.x + dx, line.y + dy)
        }.map { it.toFloat() }.toFloatArray()
        matrix.mapPoints(ends)
        val xs = ends.filterIndexed { i, _ -> i % 2 == 0 }
        val ys = ends.filterIndexed { i, _ -> i % 2 == 1 }
        val letter = lines.map { it.height }.sorted()[lines.size / 2].toFloat().coerceAtLeast(4f)
        val left = xs.min() - letter * 3
        val top = ys.min() - letter * 3
        val width = xs.max() + letter * 3 - left
        val height = ys.max() + letter * 3 - top
        val scale = minOf((LETTER_PIXELS / letter).coerceIn(0.5f, 3f), sqrt(RETRY_PIXELS / (width * height)))
        matrix.postTranslate(-left, -top)
        matrix.postScale(scale, scale)
        val out = Bitmap.createBitmap(
            (width * scale).toInt().coerceAtLeast(1), (height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888
        )
        Canvas(out).apply {
            drawColor(Color.WHITE)
            drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return out
    }

    private fun recognize(recognizer: TextRecognizer, bitmap: Bitmap): List<Tilted> =
        Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)))
            .textBlocks.flatMap { it.lines }
            .mapNotNull { line ->
                val c = line.cornerPoints?.takeIf { it.size == 4 } ?: return@mapNotNull null
                val along = (c[1].x - c[0].x).toDouble() to (c[1].y - c[0].y).toDouble()
                val down = (c[3].x - c[0].x).toDouble() to (c[3].y - c[0].y).toDouble()
                Tilted(
                    line.text, c.sumOf { it.x } / 4.0, c.sumOf { it.y } / 4.0,
                    hypot(along.first, along.second), hypot(down.first, down.second), atan2(along.second, along.first)
                )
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
        return try {
            val exif = open(uri) { ExifInterface(it) }
            val scale = minOf(1f, sqrt(MAX_PIXELS.toFloat() / (decoded.width.toLong() * decoded.height)))
            val matrix = Matrix().apply {
                setScale(scale, scale)
                postRotate(exif.rotationDegrees.toFloat())
                if (exif.isFlipped) postScale(-1f, 1f)
            }
            val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (upright !== decoded) decoded.recycle()
            upright
        } catch (t: Throwable) {
            decoded.recycle()
            throw t
        }
    }

    private fun <T> open(uri: Uri, use: (InputStream) -> T): T =
        (resolver.openInputStream(uri) ?: throw IOException("Cannot open image")).use(use)

    private companion object {
        const val MAX_PIXELS = 8_000_000
        const val RETRY_PIXELS = 4_000_000
        const val LETTER_PIXELS = 24f
    }
}
