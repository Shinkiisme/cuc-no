package com.cucno.feature.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.MatOfByte
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.dnn.Dnn
import org.opencv.dnn.Net
import org.opencv.imgproc.Imgproc

/**
 * ML Kit drops many Vietnamese tone marks. This reads a line it found once more with a recogniser that
 * knows them: PP-OCRv5 mobile, fine-tuned by dekthedev (Apache-2.0). OpenCV cannot take it at any width, so
 * there is one copy fixed at 320, for most lines, and one at 640, twice as slow, for the long ones.
 * Both are `ppocrv5_vi_rec.onnx` (sha256 7b024adc…) from dekthedev/PP-OCRv5-mobile-rec-vi-synth-RK3588,
 * simplified with onnxsim and `overwrite_input_shapes={"x": [1, 3, 48, width]}`. The weights are the same in both, so
 * they are stored once (tools/split_onnx.py): put in front of either copy, they make a whole model again.
 */
internal class AccentReader(context: Context) {
    private val assets = context.applicationContext.assets

    private val short by lazy { load(SHORT) }
    private val long by lazy { load(LONG) }

    private fun load(width: Int): Net {
        check(OpenCVLoader.initLocal()) { "OpenCV native library failed to load" }
        val (weights, rest) = listOf("weights", "$width").map { part -> assets.open("bill/vi_rec_$part.onnx").use { it.readBytes() } }
        val buffer = MatOfByte(*weights, *rest)
        return try {
            Dnn.readNetFromONNX(buffer)
        } finally {
            buffer.release()
        }
    }

    // Class 0 is the CTC blank and the last one the space.
    private val classes by lazy {
        listOf("") + assets.open("bill/vi_dict.txt").bufferedReader().use { it.readText() }.removeSuffix("\n").split('\n') + " "
    }

    /** The line's text, or what ML Kit read when it is mostly figures: ML Kit reads those well. */
    @Synchronized
    fun reread(picture: Bitmap, line: Tilted): String {
        val letters = line.text.count { it.isLetter() }
        if (letters < 2 || letters <= line.text.count { it.isDigit() }) return line.text

        // A little room on every side, more at the ends: the first letter is easily cut off.
        val width = (line.width + line.height * 0.6).toFloat().coerceAtLeast(1f)
        val height = (line.height * 1.2).toFloat().coerceAtLeast(1f)
        val wanted = (HEIGHT * width / height).toInt().coerceAtLeast(8)
        val size = if (wanted <= SHORT) SHORT else LONG
        val used = wanted.coerceAtMost(size) // A longer line is squeezed.
        val place = Matrix().apply {
            setTranslate(-line.x.toFloat(), -line.y.toFloat())
            postRotate(Math.toDegrees(-line.angle).toFloat())
            postTranslate(width / 2, height / 2)
            postScale(used / width, HEIGHT / height)
        }
        val crop = Bitmap.createBitmap(size, HEIGHT, Bitmap.Config.ARGB_8888)
        val model: Net
        try {
            Canvas(crop).apply {
                drawColor(Color.rgb(128, 128, 128)) // Padding the model reads as nothing.
                clipRect(0, 0, used, HEIGHT)
                drawColor(Color.WHITE)
                drawBitmap(picture, place, Paint(Paint.FILTER_BITMAP_FLAG))
            }
            model = if (size == SHORT) short else long // Loads OpenCV, before the first Mat.
        } catch (t: Throwable) {
            crop.recycle()
            throw t
        }
        val rgba = Mat()
        val bgr = Mat()
        var input: Mat? = null
        var output: Mat? = null
        var steps: Mat? = null
        val scores: FloatArray
        try {
            try {
                Utils.bitmapToMat(crop, rgba)
            } finally {
                crop.recycle()
            }
            Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
            input = Dnn.blobFromImage(bgr, 1 / 127.5, Size(), Scalar(127.5, 127.5, 127.5))
            model.setInput(input)
            output = model.forward()
            steps = output.reshape(1, output.size(1))
            scores = FloatArray(steps.rows() * steps.cols())
            steps.get(0, 0, scores)
        } finally {
            rgba.release()
            bgr.release()
            input?.release()
            output?.release()
            steps?.release()
        }
        return decode(scores, classes).trim().ifEmpty { line.text }
    }

    private companion object {
        const val SHORT = 320
        const val LONG = 640
        const val HEIGHT = 48
    }
}

/** CTC: the likeliest class at each step, repeats merged and blanks (class 0) dropped. */
internal fun decode(scores: FloatArray, classes: List<String>): String = buildString {
    var last = 0
    for (start in scores.indices step classes.size) {
        var best = 0
        for (i in 1 until classes.size) if (scores[start + i] > scores[start + best]) best = i
        if (best != 0 && best != last) append(classes[best])
        last = best
    }
}
