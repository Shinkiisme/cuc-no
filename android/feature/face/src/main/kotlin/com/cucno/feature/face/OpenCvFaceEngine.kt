package com.cucno.feature.face

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.cucno.core.domain.model.DetectedFaceBox
import com.cucno.core.domain.model.FaceLandmark
import com.cucno.core.domain.model.FaceRecognitionConfig
import com.cucno.core.domain.model.NormalizedRect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfByte
import org.opencv.core.MatOfDouble
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.dnn.Dnn
import org.opencv.dnn.Net
import org.opencv.imgproc.Imgproc
import org.opencv.objdetect.FaceDetectorYN
import java.io.File
import kotlin.math.max

/** YuNet detection + ArcFace ResNet-50 embeddings on-device. Photos are decoded in memory only, never persisted. */
class OpenCvFaceEngine(private val context: Context) : FaceDetectorExtractor {
    private val lock = Mutex()
    private var detector: FaceDetectorYN? = null
    private var recognizer: Net? = null
    private var idle: Job? = null

    private fun ensureInitialized() {
        if (detector != null && recognizer != null) return
        check(OpenCVLoader.initLocal()) { "OpenCV native library failed to load" }
        // Earlier versions kept a copy of the models here.
        File(context.filesDir, "models").deleteRecursively()
        val models = ModelAssetLoader(context)
        if (detector == null) {
            val yunet = models.load(ModelManifest.yunet)
            val empty = MatOfByte()
            try {
                detector = FaceDetectorYN.create("onnx", yunet, empty, Size(320.0, 320.0), SCORE_THRESHOLD, 0.3f, 5000)
            } finally {
                yunet.release()
                empty.release()
            }
        }
        if (recognizer == null) {
            val arcface = models.load(ModelManifest.recognizer)
            try {
                // Winograd is faster but keeps about 800 MB instead of 350: Android starts killing apps.
                recognizer = Dnn.readNetFromONNX(arcface).apply { enableWinograd(false) }
            } finally {
                arcface.release()
            }
        }
    }

    override suspend fun detectAndExtract(imageUri: String): List<DetectedFaceBox> =
        withModels {
            val bitmap = decodeUpright(context.contentResolver, Uri.parse(imageUri))
            try { run(bitmap) } finally { bitmap.recycle() }
        }

    /**
     * The faces of one camera frame, already upright, about 640 px. Nothing is kept. A vector, the slow part, is only
     * made for the faces [wanted] asks for.
     */
    suspend fun look(frame: Bitmap, wanted: (NormalizedRect) -> Boolean): List<DetectedFaceBox> =
        withModels { run(frame, wanted) }

    private suspend fun <T> withModels(use: () -> T): T = withContext(Dispatchers.Default) {
        lock.withLock {
            idle?.cancel()
            try {
                ensureInitialized()
                use()
            } finally {
                // The recogniser takes about 360 MB. OpenCV only frees a net when Java collects it.
                idle = CoroutineScope(Dispatchers.Default).launch {
                    delay(KEEP_MILLIS)
                    lock.withLock { recognizer = null }
                    Runtime.getRuntime().gc()
                }
            }
        }
    }

    private fun run(bitmap: Bitmap, wanted: (NormalizedRect) -> Boolean = { true }): List<DetectedFaceBox> {
        val w = bitmap.width
        val h = bitmap.height
        val rgba = Mat(); val bgr = Mat(); val faces = Mat()
        try {
            Utils.bitmapToMat(bitmap, rgba)
            Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
            detect(bgr, faces)
            val out = ArrayList<DetectedFaceBox>()
            for (i in 0 until faces.rows()) {
                val row = FloatArray(15).also { faces.get(i, 0, it) }
                val x = row[0]; val y = row[1]; val bw = row[2]; val bh = row[3]
                val landmarks = (0 until 5).map { FaceLandmark(row[4 + it * 2] / w, row[5 + it * 2] / h) }
                val box = NormalizedRect(
                    (x / w).coerceIn(0f, 1f), (y / h).coerceIn(0f, 1f),
                    ((x + bw) / w).coerceIn(0f, 1f), ((y + bh) / h).coerceIn(0f, 1f)
                )
                val (embedding, blurScore) = if (wanted(box)) embed(bgr, row.copyOfRange(4, 14)) else null to 0f
                out += DetectedFaceBox(
                    index = i,
                    box = box,
                    confidence = row[14],
                    landmarks = landmarks,
                    embedding = embedding,
                    blurScore = blurScore
                )
            }
            // The detector sorts by certainty; people count faces from the left.
            return out.sortedBy { it.box.left }.mapIndexed { i, face -> face.copy(index = i) }
        } finally {
            rgba.release(); bgr.release(); faces.release()
        }
    }

    /** The detector misses a face that fills the photo, as in a close-up selfie: without a clear face, look again at half size. */
    // shortcut: a huge face next to small clear ones stays missed; merge both passes if group selfies lose the front person.
    private fun detect(bgr: Mat, faces: Mat) {
        val det = detector!!
        det.setInputSize(bgr.size())
        det.detect(bgr, faces)
        if (hasClear(faces) || bgr.cols() < 2 || bgr.rows() < 2) return
        val small = Mat(); val again = Mat(); var place: Mat? = null
        try {
            Imgproc.resize(bgr, small, Size(bgr.cols() / 2.0, bgr.rows() / 2.0), 0.0, 0.0, Imgproc.INTER_AREA)
            det.setInputSize(small.size())
            det.detect(small, again)
            if (!hasClear(again)) return
            // Everything but the last column (the certainty) is a position in the small copy.
            place = again.colRange(0, 14)
            Core.multiply(place, Scalar(2.0), place)
            again.copyTo(faces)
        } finally {
            place?.release(); small.release(); again.release()
        }
    }

    private fun hasClear(faces: Mat) = (0 until faces.rows()).any { faces.get(it, 14)[0] >= FaceRecognitionConfig().minConfidence }

    /**
     * Embedding and blur score, both from the aligned 112x112 face so the score does not grow as faces shrink.
     * [points] are the five landmarks in pixels, x and y in turn.
     */
    internal fun embed(bgr: Mat, points: FloatArray): Pair<FloatArray?, Float> {
        ensureInitialized()
        val place = Mat(2, 3, CvType.CV_64F); val aligned = Mat()
        var blob: Mat? = null; var feature: Mat? = null
        try {
            place.put(0, 0, *FaceMath.alignment(points))
            Imgproc.warpAffine(bgr, aligned, place, Size(FACE_SIZE, FACE_SIZE))
            val blur = blurVariance(aligned)
            blob = Dnn.blobFromImage(aligned, 1 / 127.5, Size(FACE_SIZE, FACE_SIZE), Scalar(127.5, 127.5, 127.5), true)
            recognizer!!.setInput(blob)
            feature = recognizer!!.forward()
            val v = FloatArray(feature.total().toInt())
            if (v.isEmpty()) return null to blur
            feature.get(intArrayOf(0, 0), v)
            return FaceMath.l2Normalize(v) to blur
        } finally {
            place.release(); aligned.release(); blob?.release(); feature?.release()
        }
    }

    /** Laplacian variance; higher = sharper. */
    private fun blurVariance(face: Mat): Float {
        val gray = Mat(); val lap = Mat()
        val mean = MatOfDouble(); val std = MatOfDouble()
        try {
            Imgproc.cvtColor(face, gray, Imgproc.COLOR_BGR2GRAY)
            Imgproc.Laplacian(gray, lap, CvType.CV_64F)
            Core.meanStdDev(lap, mean, std)
            val s = std.toArray()[0]
            return (s * s).toFloat()
        } finally {
            gray.release(); lap.release(); mean.release(); std.release()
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
        return try {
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
            out
        } catch (t: Throwable) {
            decoded.recycle()
            throw t
        }
    }

    private companion object {
        const val MAX_DIMENSION = 1280
        const val SCORE_THRESHOLD = 0.6f
        const val FACE_SIZE = 112.0
        const val KEEP_MILLIS = 30_000L
    }
}
