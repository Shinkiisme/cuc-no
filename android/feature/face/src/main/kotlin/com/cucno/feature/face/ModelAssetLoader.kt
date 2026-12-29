package com.cucno.feature.face

import android.content.Context
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfByte
import java.io.IOException
import java.security.MessageDigest

/** Reads bundled ONNX models straight from the app, verifying SHA-256. Needs OpenCV loaded. */
class ModelAssetLoader(private val context: Context) {

    fun load(m: OnnxModelAsset): MatOfByte {
        val model = Mat(m.expectedSizeBytes.toInt(), 1, CvType.CV_8UC1)
        try {
            val md = MessageDigest.getInstance("SHA-256")
            var size = 0
            context.assets.open(m.assetPath).use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    if (size + n <= m.expectedSizeBytes) model.put(size, 0, buf, 0, n)
                    md.update(buf, 0, n)
                    size += n
                }
            }
            if (toHex(md.digest()) != m.sha256) throw IOException("Model ${m.name} failed integrity check")
            return MatOfByte(model)
        } finally {
            model.release()
        }
    }

    companion object {
        fun verifySha256(bytes: ByteArray, expectedHex: String): Boolean =
            toHex(MessageDigest.getInstance("SHA-256").digest(bytes)).equals(expectedHex, ignoreCase = true)

        private fun toHex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    }
}
