package com.cucno.core.domain.model

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

data class FaceLandmark(
    val x: Float,
    val y: Float
)

data class DetectedFaceBox(
    val index: Int,
    val box: NormalizedRect,
    val confidence: Float,
    val landmarks: List<FaceLandmark>,
    val embedding: FloatArray? = null,
    val blurScore: Float = 0f
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DetectedFaceBox) return false
        return index == other.index &&
            box == other.box &&
            confidence == other.confidence &&
            landmarks == other.landmarks &&
            ((embedding == null && other.embedding == null) ||
                (embedding != null && other.embedding != null && embedding.contentEquals(other.embedding))) &&
            blurScore == other.blurScore
    }

    override fun hashCode(): Int {
        var result = index
        result = 31 * result + box.hashCode()
        result = 31 * result + confidence.hashCode()
        result = 31 * result + landmarks.hashCode()
        result = 31 * result + (embedding?.contentHashCode() ?: 0)
        result = 31 * result + blurScore.hashCode()
        return result
    }
}

data class FaceMatchScore(
    val personId: String,
    val personName: String,
    val cosineScore: Float
)

enum class FaceSuggestionStatus {
    SUGGESTED,
    AMBIGUOUS_CLOSE_SCORES,
    AMBIGUOUS_DUPLICATE_IN_PHOTO,
    INSUFFICIENT_PROFILES,
    BELOW_THRESHOLD,
    LOW_QUALITY_OR_BLURRY
}

data class FaceSuggestion(
    val faceIndex: Int,
    val box: NormalizedRect,
    val status: FaceSuggestionStatus,
    val suggestedPersonId: String? = null,
    val suggestedPersonName: String? = null,
    val topCandidates: List<FaceMatchScore> = emptyList(),
    val reason: String
)

/**
 * Measured on LFW and CFP (not on Vietnamese faces), groups of 2-12 with 1/3 photos each: right 99 % in normal light,
 * 94 % dark, 58 % very dark; wrong names seen only on side views. See android/feature/face/CALIBRATION.md before changing.
 */
data class FaceRecognitionConfig(
    val minScore: Float = 0.42f,
    val minMargin: Float = 0.10f,
    val minEnrolledPeople: Int = 2,
    val minConfidence: Float = 0.70f,
    val minBlurScore: Float = 15f
) {
    companion object {
        /** Vectors of different recognisers cannot be compared: a person saved under another name is not learned yet. */
        const val MODEL_VERSION = "insightface-w600k-r50-w8"
    }
}
