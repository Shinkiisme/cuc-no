package com.debtflow.feature.face

import com.debtflow.core.domain.model.FaceRecognitionConfig
import com.debtflow.core.domain.model.FaceTemplateRecord
import com.debtflow.core.domain.repository.LedgerRepository

sealed interface EnrollmentResult {
    data class Success(val templates: List<FaceTemplateRecord>) : EnrollmentResult
    data class Rejected(val message: String) : EnrollmentResult
}

/** Enrolls embeddings only; raw photos are never copied or stored. All-or-nothing across the given photos. */
class FaceEnrollmentManager(
    private val extractor: FaceDetectorExtractor,
    private val repository: LedgerRepository,
    private val config: FaceRecognitionConfig = FaceRecognitionConfig()
) {
    suspend fun enroll(personId: String, imageUris: List<String>): EnrollmentResult {
        if (imageUris.size !in 1..MAX_PHOTOS) return EnrollmentResult.Rejected("Hãy chọn từ 1 đến $MAX_PHOTOS ảnh")
        val embeddings = ArrayList<FloatArray>()
        for ((i, uri) in imageUris.withIndex()) {
            val clear = extractor.detectAndExtract(uri).filter { it.confidence >= config.minConfidence }
            val n = i + 1
            when {
                clear.isEmpty() -> return EnrollmentResult.Rejected("Ảnh $n: không thấy khuôn mặt rõ nét. Hãy chụp lại gần và đủ sáng")
                clear.size > 1 -> return EnrollmentResult.Rejected("Ảnh $n: có ${clear.size} khuôn mặt. Mỗi ảnh đăng ký chỉ được có một người")
            }
            if (clear.single().blurScore < config.minBlurScore) {
                return EnrollmentResult.Rejected("Ảnh $n: khuôn mặt bị mờ. Hãy giữ chắc máy và chụp lại")
            }
            val emb = clear.single().embedding?.takeIf { it.isNotEmpty() }
                ?: return EnrollmentResult.Rejected("Ảnh $n: không trích xuất được đặc trưng khuôn mặt")
            embeddings += FaceMath.l2Normalize(emb)
        }
        return EnrollmentResult.Success(embeddings.map { repository.saveFaceTemplate(personId, ModelManifest.SFACE_VERSION, it) })
    }

    suspend fun deleteTemplates(personId: String): Int = repository.deleteFaceTemplatesForPerson(personId)

    companion object { const val MAX_PHOTOS = 3 }
}
