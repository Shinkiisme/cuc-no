package com.cucno.feature.face

import kotlin.math.sqrt

object FaceMath {
    /** Where the eyes, nose and mouth corners sit in the 112x112 face the recogniser was trained on. */
    private val TEMPLATE = floatArrayOf(
        38.2946f, 51.6963f, 73.5318f, 51.5014f, 56.0252f, 71.7366f, 41.5493f, 92.3655f, 70.7299f, 92.2041f
    )

    /** The turn, scale and shift (a 2x3 matrix by rows) that brings five landmarks closest to [TEMPLATE]. */
    fun alignment(points: FloatArray): DoubleArray {
        require(points.size == TEMPLATE.size) { "Five landmarks are needed" }
        fun mean(v: FloatArray, from: Int) = (from until v.size step 2).sumOf { v[it].toDouble() } / 5
        val px = mean(points, 0); val py = mean(points, 1); val qx = mean(TEMPLATE, 0); val qy = mean(TEMPLATE, 1)
        var dot = 0.0; var cross = 0.0; var size = 0.0
        for (i in points.indices step 2) {
            val x = points[i] - px; val y = points[i + 1] - py
            val u = TEMPLATE[i] - qx; val v = TEMPLATE[i + 1] - qy
            dot += x * u + y * v; cross += x * v - y * u; size += x * x + y * y
        }
        val a = if (size == 0.0) 0.0 else dot / size
        val b = if (size == 0.0) 0.0 else cross / size
        return doubleArrayOf(a, -b, qx - a * px + b * py, b, a, qy - b * px - a * py)
    }

    /** Unit-norm copy; a zero vector is returned unchanged (copy). */
    fun l2Normalize(vector: FloatArray): FloatArray {
        var sum = 0.0
        for (v in vector) sum += v.toDouble() * v
        if (sum == 0.0) return vector.copyOf()
        val n = sqrt(sum).toFloat()
        return FloatArray(vector.size) { vector[it] / n }
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        require(a.isNotEmpty() && a.size == b.size) { "Embeddings must have equal, non-zero length" }
        var dot = 0.0; var na = 0.0; var nb = 0.0
        for (i in a.indices) { dot += a[i].toDouble() * b[i]; na += a[i].toDouble() * a[i]; nb += b[i].toDouble() * b[i] }
        if (na == 0.0 || nb == 0.0) return 0f
        return (dot / (sqrt(na) * sqrt(nb))).toFloat()
    }
}
