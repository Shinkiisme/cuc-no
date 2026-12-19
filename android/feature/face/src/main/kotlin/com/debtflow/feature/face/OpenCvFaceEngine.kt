package com.debtflow.feature.face

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.debtflow.core.domain.model.DetectedFaceBox
import com.debtflow.core.domain.model.FaceLandmark
import com.debtflow.core.domain.model.NormalizedRect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.core.Rect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import org.opencv.objdetect.FaceDetectorYN
import org.opencv.objdetect.FaceRecognizerSF
import kotlin.math.max
import kotlin.math.roundToInt

/** YuNet detection + SFace embeddings on-device. Photos are decoded in memory only, never persisted. */
class OpenCvFaceEngine(private val context: Context) : FaceDetectorExtractor {
    private val lock = Mutex()
    private var detector: FaceDetectorYN? = null
    private var recognizer: FaceRecognizerSF? = null

    private fun ensureInitialized() {
        if (detector != null && recognizer != null) return
        check(OpenCVLoader.initLocal()) { "OpenCV native library failed to load" }
        val files = ModelAssetLoader(context).ensureModelFiles()
        detector = FaceDetectorYN.create(files.yunet.absolutePath, "", Size(320.0, 320.0), SCORE_THRESHOLD, 0.3f, 5000)
        recognizer = FaceRecognizerSF.create(files.sfaceInt8.absolutePath, "")
    }

    override suspend fun detectAndExtract(imageUri: String): List<DetectedFaceBox> =
        withContext(Dispatchers.Default) {
            lock.withLock {
                ensureInitialized()
                val bitmap = decodeUpright(context.contentResolver, Uri.parse(imageUri))
                try { run(bitmap) } finally { bitmap.recycle() }
            }
        }

    private fun run(bitmap: Bitmap): List<DetectedFaceBox> {
        val w = bitmap.width
        val h = bitmap.height
        val rgba = Mat(); val bgr = Mat(); val faces = Mat(); val gray = Mat()
        try {
            Utils.bitmapToMat(bitmap, rgba)
            Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
            Imgproc.cvtColor(bgr, gray, Imgproc.COLOR_BGR2GRAY)
            val det = detector!!
            det.setInputSize(Size(w.toDouble(), h.toDouble()))
            det.detect(bgr, faces)
            val out = ArrayList<DetectedFaceBox>()
            for (i in 0 until faces.rows()) {
                val row = FloatArray(15).also { faces.get(i, 0, it) }
                val x = row[0]; val y = row[1]; val bw = row[2]; val bh = row[3]
                val landmarks = (0 until 5).map { FaceLandmark(row[4 + it * 2] / w, row[5 + it * 2] / h) }
                out += DetectedFaceBox(
                    index = i,
                    box = NormalizedRect(
                        (x / w).coerceIn(0f, 1f), (y / h).coerceIn(0f, 1f),
                        ((x + bw) / w).coerceIn(0f, 1f), ((y + bh) / h).coerceIn(0f, 1f)
                    ),
                    confidence = row[14],
                    landmarks = landmarks,
                    embedding = embed(bgr, faces.row(i)),
                    blurScore = blurVariance(gray, x, y, bw, bh, w, h)
                )
            }
            return out
        } finally {
            rgba.release(); bgr.release(); faces.release(); gray.release()
        }
    }

    private fun embed(bgr: Mat, faceRow: Mat): FloatArray? {
        val aligned = Mat(); val feature = Mat()
        try {
            recognizer!!.alignCrop(bgr, faceRow, aligned)
            recognizer!!.feature(aligned, feature)
            val v = FloatArray(feature.total().toInt() * feature.channels())
            if (v.isEmpty()) return null
            feature.get(0, 0, v)
            return FaceMath.l2Normalize(v)
        } finally {
            aligned.release(); feature.release(); faceRow.release()
        }
    }

    /** Laplacian variance of the face crop; higher = sharper. */
    private fun blurVariance(gray: Mat, x: Float, y: Float, bw: Float, bh: Float, w: Int, h: Int): Float {
        val l = x.roundToInt().coerceIn(0, w - 1); val t = y.roundToInt().coerceIn(0, h - 1)
        val r = (x + bw).roundToInt().coerceIn(l + 1, w); val b = (y + bh).roundToInt().coerceIn(t + 1, h)
        val crop = Mat(gray, Rect(l, t, r - l, b - t)); val lap = Mat()
        val mean = MatOfDouble(); val std = MatOfDouble()
        try {
            Imgproc.Laplacian(crop, lap, CvType.CV_64F)
            Core.meanStdDev(lap, mean, std)
            val s = std.toArray()[0]
            return (s * s).toFloat()
        } finally {
            crop.release(); lap.release(); mean.release(); std.release()
        }
    }

    private fun decodeUpright(resolver: ContentResolver, uri: Uri): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_DIMENSION * 2) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val decoded = resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, opts) }
            ?: error("Cannot decode image")
        val orientation = resolver.openInputStream(uri).use {
            if (it == null) ExifInterface.ORIENTATION_NORMAL
            else ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
        }
        val scale = MAX_DIMENSION.toFloat() / max(decoded.width, decoded.height)
        if (scale < 1f) m.postScale(scale, scale)
        if (m.isIdentity) return decoded
        val out = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
        if (out !== decoded) decoded.recycle()
        return out
    }

    private companion object {
        const val MAX_DIMENSION = 1280
        const val SCORE_THRESHOLD = 0.6f
    }
}
