package com.cucno.feature.face

import android.content.Context
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

data class ModelFiles(val yunet: File, val recognizer: File)

/** Copies bundled ONNX assets to filesDir/models (OpenCV needs real paths), verifying SHA-256. */
class ModelAssetLoader(private val context: Context) {

    fun ensureModelFiles(): ModelFiles {
        val dir = File(context.filesDir, "models").apply { mkdirs() }
        // The model of an earlier version would otherwise stay on the phone for ever.
        val current = ModelManifest.all.map { it.assetPath.substringAfterLast('/') }
        dir.listFiles()?.filter { it.name !in current }?.forEach { it.delete() }
        return ModelFiles(ensure(dir, ModelManifest.yunet), ensure(dir, ModelManifest.recognizer))
    }

    private fun ensure(dir: File, m: OnnxModelAsset): File {
        val target = File(dir, m.assetPath.substringAfterLast('/'))
        if (target.length() == m.expectedSizeBytes && sha256(target) == m.sha256) return target
        val tmp = File(dir, target.name + ".tmp")
        try {
            val md = MessageDigest.getInstance("SHA-256")
            context.assets.open(m.assetPath).use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        md.update(buf, 0, n); out.write(buf, 0, n)
                    }
                }
            }
            if (toHex(md.digest()) != m.sha256 || tmp.length() != m.expectedSizeBytes) {
                throw IOException("Model ${m.name} failed integrity check")
            }
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            tmp.delete()
        }
        return target
    }

    companion object {
        fun verifySha256(bytes: ByteArray, expectedHex: String): Boolean =
            toHex(MessageDigest.getInstance("SHA-256").digest(bytes)).equals(expectedHex, ignoreCase = true)

        fun sha256(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { i -> val b = ByteArray(64 * 1024); while (true) { val n = i.read(b); if (n < 0) break; md.update(b, 0, n) } }
            return toHex(md.digest())
        }

        private fun toHex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    }
}
