package com.debtflow.feature.face

import com.debtflow.core.domain.model.DetectedFaceBox

/** Detects faces in an image (content URI string) and returns L2-normalized embeddings. */
interface FaceDetectorExtractor {
    suspend fun detectAndExtract(imageUri: String): List<DetectedFaceBox>
}
