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
                reason = "Trong ảnh có mấy mặt giống một người"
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
        ) return result(FaceSuggestionStatus.LOW_QUALITY_OR_BLURRY, "Mặt này mờ quá")

        if (byPerson.size < config.minEnrolledPeople) {
            return result(FaceSuggestionStatus.INSUFFICIENT_PROFILES, "Nhớ mặt ít nhất ${config.minEnrolledPeople} người thì app mới đoán được")
        }

        val top = byPerson.mapNotNull { (id, ts) ->
            val best = ts.filter { it.embedding.size == emb.size }.maxOfOrNull { FaceMath.cosineSimilarity(emb, it.embedding) }
            best?.let { FaceMatchScore(id, people.getValue(id).displayName, it) }
        }.sortedByDescending { it.cosineScore }.take(3)

        val t1 = top.firstOrNull() ?: return result(FaceSuggestionStatus.BELOW_THRESHOLD, "Chưa nhớ mặt ai")
        if (t1.cosineScore < config.minScore) return result(FaceSuggestionStatus.BELOW_THRESHOLD, "Không giống ai đã nhớ", top)
        val t2 = top.getOrNull(1)
        if (t2 != null && t1.cosineScore - t2.cosineScore < config.minMargin) {
            return result(FaceSuggestionStatus.AMBIGUOUS_CLOSE_SCORES, "Giống hai người ngang nhau", top)
        }
        return result(FaceSuggestionStatus.SUGGESTED, "Chắc là ${t1.personName}", top, t1)
    }
}
