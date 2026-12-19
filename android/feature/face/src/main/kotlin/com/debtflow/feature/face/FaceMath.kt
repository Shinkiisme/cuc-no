package com.debtflow.feature.face

import kotlin.math.sqrt

object FaceMath {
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
