package com.debtflow.feature.face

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
    const val SFACE_VERSION = "sface-2021dec-int8"

    val yunet = OnnxModelAsset(
        name = "YuNet",
        version = YUNET_VERSION,
        assetPath = "models/face_detection_yunet_2023mar.onnx",
        sha256 = "8f2383e4dd3cfbb4553ea8718107fc0423210dc964f9f4280604804ed2552fa4",
        expectedSizeBytes = 232_589L
    )

    val sfaceInt8 = OnnxModelAsset(
        name = "SFace INT8",
        version = SFACE_VERSION,
        assetPath = "models/face_recognition_sface_2021dec_int8.onnx",
        sha256 = "2b0e941e6f16cc048c20aee0c8e31f569118f65d702914540f7bfdc14048d78a",
        expectedSizeBytes = 9_896_933L
    )

    val all: List<OnnxModelAsset> = listOf(yunet, sfaceInt8)
}
