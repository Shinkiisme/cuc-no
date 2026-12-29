package com.cucno.app.ui.scan

import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking

/** What a camera frame looked like, for putting things found in it on the screen. */
data class Frame(val width: Int, val height: Int, val rotation: Int, val mirrored: Boolean)

/**
 * The preview, and every frame it can keep up with handed to [onFrame] upright. Frames stay in memory.
 * Bound to the screen's lifecycle: the camera stops when the screen is left or the app goes to the background.
 */
@Composable
fun ScanCamera(front: Boolean, onFront: (Boolean) -> Unit, onFrame: suspend (Bitmap, Frame) -> Unit, onBroken: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember { PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    val look by rememberUpdatedState(onFrame)
    LaunchedEffect(front, owner) {
        val executor = Executors.newSingleThreadExecutor()
        val active = AtomicBoolean(true)
        var provider: ProcessCameraProvider? = null
        var analysis: ImageAnalysis? = null
        try {
            val cameras = ProcessCameraProvider.awaitInstance(context).also { provider = it }
            onFront(cameras.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) && cameras.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA))
            // A phone with only a front camera still works.
            val selector = if (front || !cameras.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            val isFront = selector == CameraSelector.DEFAULT_FRONT_CAMERA
            // Both 4:3, so the frames show what the preview shows.
            val shape = ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            val preview = Preview.Builder().setResolutionSelector(shape.build()).build().also { it.surfaceProvider = view.surfaceProvider }
            val frames = ImageAnalysis.Builder()
                .setResolutionSelector(shape.setResolutionStrategy(ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build())
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build().also { analysis = it }
            frames.setAnalyzer(executor) { proxy ->
                proxy.use {
                    if (!active.get()) return@use
                    // Turned from one side straight to the other, the screen is not rebuilt.
                    view.display?.let { d -> frames.targetRotation = d.rotation }
                    val raw = it.toBitmap()
                    var upright: Bitmap = raw
                    try {
                        val turn = it.imageInfo.rotationDegrees
                        upright = if (turn == 0) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(turn.toFloat()) }, true)
                        runBlocking { if (active.get()) look(upright, Frame(raw.width, raw.height, turn, isFront)) }
                    } finally {
                        if (upright !== raw) upright.recycle()
                        raw.recycle()
                    }
                }
            }
            cameras.unbindAll()
            cameras.bindToLifecycle(owner, selector, preview, frames)
            awaitCancellation()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onBroken()
        } finally {
            active.set(false)
            analysis?.clearAnalyzer()
            provider?.unbindAll()
            executor.shutdown()
        }
    }
    AndroidView({ view }, modifier)
}
