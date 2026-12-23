package com.cucno.feature.face

import com.cucno.core.domain.model.FaceRecognitionConfig

/**
 * Verified metadata for bundled on-device face detection and recognition ONNX models.
 */
data class OnnxModelAsset(
    val name: String,
    val version: String,
    val assetPath: String,
    val sha256: String,
    val expectedSizeBytes: Long
)

object ModelManifest {
    const val YUNET_VERSION = "yunet-2023mar"
    const val RECOGNIZER_VERSION = FaceRecognitionConfig.MODEL_VERSION
    /** The app module still asks for the templates by this name. */
    const val SFACE_VERSION = RECOGNIZER_VERSION

    val yunet = OnnxModelAsset(
        name = "YuNet",
        version = YUNET_VERSION,
        assetPath = "models/face_detection_yunet_2023mar.onnx",
        sha256 = "8f2383e4dd3cfbb4553ea8718107fc0423210dc964f9f4280604804ed2552fa4",
        expectedSizeBytes = 232_589L
    )

    /** InsightFace buffalo_l w600k_r50 with its weights cut to 8 bits, see CALIBRATION.md. */
    val recognizer = OnnxModelAsset(
        name = "InsightFace w600k_r50 (8-bit weights)",
        version = RECOGNIZER_VERSION,
        assetPath = "models/face_recognition_w600k_r50_w8.onnx",
        sha256 = "809249c7ea0764eaa21a40f70b1013a129e35d321dff3c5b2725f2be30ddb56e",
        expectedSizeBytes = 43_816_050L
    )

    val all: List<OnnxModelAsset> = listOf(yunet, recognizer)
}
