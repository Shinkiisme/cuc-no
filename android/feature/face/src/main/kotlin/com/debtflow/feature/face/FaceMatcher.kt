package com.debtflow.feature.face

import com.debtflow.core.domain.model.DetectedFaceBox
import com.debtflow.core.domain.model.FaceMatchScore
import com.debtflow.core.domain.model.FaceRecognitionConfig
import com.debtflow.core.domain.model.FaceSuggestion
import com.debtflow.core.domain.model.FaceSuggestionStatus
import com.debtflow.core.domain.model.FaceTemplateRecord
import com.debtflow.core.domain.model.Person

object FaceMatcher {
    fun match(
        detectedFaces: List<DetectedFaceBox>,
        templates: List<FaceTemplateRecord>,
        people: Map<String, Person>,
        config: FaceRecognitionConfig = FaceRecognitionConfig()
    ): List<FaceSuggestion> {
        val byPerson = templates.filter { it.personId in people }.groupBy { it.personId }
        val provisional = detectedFaces.map { face -> matchOne(face, byPerson, people, config) }

        // Two+ faces suggesting the same person: assign none of them.
        val colliding = provisional.filter { it.status == FaceSuggestionStatus.SUGGESTED }
            .groupBy { it.suggestedPersonId }.filterValues { it.size > 1 }.keys
        return provisional.map {
            if (it.status == FaceSuggestionStatus.SUGGESTED && it.suggestedPersonId in colliding) it.copy(
                status = FaceSuggestionStatus.AMBIGUOUS_DUPLICATE_IN_PHOTO,
                suggestedPersonId = null,
                suggestedPersonName = null,
                reason = "Nhiều khuôn mặt trong ảnh giống cùng một người, vui lòng chọn thủ công"
            ) else it
        }
    }

    private fun matchOne(
        face: DetectedFaceBox,
        byPerson: Map<String, List<FaceTemplateRecord>>,
        people: Map<String, Person>,
        config: FaceRecognitionConfig
    ): FaceSuggestion {
        fun result(status: FaceSuggestionStatus, reason: String, top: List<FaceMatchScore> = emptyList(), pick: FaceMatchScore? = null) =
            FaceSuggestion(face.index, face.box, status, pick?.personId, pick?.personName, top, reason)

        val emb = face.embedding
        if (face.confidence < config.minConfidence ||
            (config.minBlurScore > 0f && face.blurScore < config.minBlurScore) ||
            emb == null || emb.isEmpty()
        ) return result(FaceSuggestionStatus.LOW_QUALITY_OR_BLURRY, "Ảnh khuôn mặt mờ hoặc chưa đủ rõ")

        if (byPerson.size < config.minEnrolledPeople) {
            return result(FaceSuggestionStatus.INSUFFICIENT_PROFILES, "Cần đăng ký khuôn mặt cho ít nhất ${config.minEnrolledPeople} người")
        }

        val top = byPerson.mapNotNull { (id, ts) ->
            val best = ts.filter { it.embedding.size == emb.size }.maxOfOrNull { FaceMath.cosineSimilarity(emb, it.embedding) }
            best?.let { FaceMatchScore(id, people.getValue(id).displayName, it) }
        }.sortedByDescending { it.cosineScore }.take(3)

        val t1 = top.firstOrNull() ?: return result(FaceSuggestionStatus.BELOW_THRESHOLD, "Không có mẫu khuôn mặt tương thích")
        if (t1.cosineScore < config.minScore) return result(FaceSuggestionStatus.BELOW_THRESHOLD, "Độ giống chưa đủ để gợi ý", top)
        val t2 = top.getOrNull(1)
        if (t2 != null && t1.cosineScore - t2.cosineScore < config.minMargin) {
            return result(FaceSuggestionStatus.AMBIGUOUS_CLOSE_SCORES, "Hai người có độ giống quá gần nhau", top)
        }
        return result(FaceSuggestionStatus.SUGGESTED, "Gợi ý ${t1.personName}, cần bạn xác nhận", top, t1)
    }
}
