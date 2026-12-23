package com.cucno.feature.face

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.opencv.core.CvType
import org.opencv.core.Mat
import android.graphics.Bitmap

/**
 * The phone must make the vector the thresholds were measured with. assets/reference.txt holds the five landmarks and
 * then the vector Python (OpenCV 4.12) made from the picture drawn below.
 */
@RunWith(AndroidJUnit4::class)
class RecognizerTest {
    @Test fun sameVectorAsTheMeasurements() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val numbers = instrumentation.context.assets.open("reference.txt").bufferedReader().readLines()
            .filter { it.isNotBlank() }.map { it.toFloat() }
        val engine = OpenCvFaceEngine(instrumentation.targetContext)
        // One look at a blank frame loads OpenCV and the models.
        engine.look(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)) { false }

        val bytes = ByteArray(240 * 240 * 3)
        for (y in 0 until 240) for (x in 0 until 240) {
            val i = (y * 240 + x) * 3
            bytes[i] = (x * 3 + y * 5).toByte()
            bytes[i + 1] = (x * 7 + y).toByte()
            bytes[i + 2] = (x + y * 11).toByte()
        }
        val picture = Mat(240, 240, CvType.CV_8UC3).apply { put(0, 0, bytes) }
        val started = System.nanoTime()
        val vector = engine.embed(picture, numbers.take(10).toFloatArray()).first!!
        Log.i("RecognizerTest", "one vector: ${(System.nanoTime() - started) / 1_000_000} ms")
        picture.release()

        val expected = numbers.drop(10).toFloatArray()
        assertEquals(expected.size, vector.size)
        val same = FaceMath.cosineSimilarity(expected, vector)
        Log.i("RecognizerTest", "cosine with Python: $same")
        assertTrue("cosine $same", same > 0.999f)
    }
}
