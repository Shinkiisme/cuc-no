package com.cucno.feature.face

import com.cucno.core.domain.model.DetectedFaceBox

/** Detects faces in an image (content URI string) and returns L2-normalized embeddings. */
interface FaceDetectorExtractor {
    suspend fun detectAndExtract(imageUri: String): List<DetectedFaceBox>
}
