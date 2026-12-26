package com.example.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.example.domain.gallery.BestShotEvaluator
import com.example.domain.model.BestShotMetrics
import com.example.domain.model.ImageQualityOption
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

data class CameraCapabilities(
    val hasFrontCamera: Boolean = true,
    val hasRearCamera: Boolean = true,
    val hasFlash: Boolean = false
)

data class AnalyzedFrame(
    val bitmap: Bitmap,
    val meanLuminance: Float,
    val lumaGrid: ByteArray,
    val lumaWidth: Int,
    val lumaHeight: Int
)

/**
 * Manages CameraX Preview, Max-Quality ImageCapture (without overlays burned in),
 * and decoupled ImageAnalysis feeding MediaPipe Pose Landmarker.
 */
class CameraManager(private val context: Context) {

    private var cameraProvider: ProcessCameraProvider? = null
    private var activeCamera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var analysisExecutor: ExecutorService? = null

    @Volatile
    var latestFrameMetrics: BestShotMetrics? = null
        private set

    @Volatile
    var latestMeanLuminance: Float = 128f
        private set

    fun bind(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        useFrontCamera: Boolean,
        imageQuality: ImageQualityOption,
        enableFlash: Boolean,
        onCapabilities: (CameraCapabilities) -> Unit,
        onFrameAnalyzed: (AnalyzedFrame) -> Unit,
        onError: (String) -> Unit
    ) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            runCatching {
                val provider = future.get()
                cameraProvider = provider

                val hasFront = provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                val hasRear = provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                val selector = when {
                    useFrontCamera && hasFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                    !useFrontCamera && hasRear -> CameraSelector.DEFAULT_BACK_CAMERA
                    hasFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                    hasRear -> CameraSelector.DEFAULT_BACK_CAMERA
                    else -> error("No compatible camera was found on this device.")
                }

                // Prefer native 4:3 sensor aspect ratio for maximum photographic quality.
                val photoResolutionSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                    .build()

                val preview = Preview.Builder()
                    .setResolutionSelector(photoResolutionSelector)
                    .build()
                    .also { it.surfaceProvider = previewView.surfaceProvider }

                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .setJpegQuality(imageQuality.jpegQuality)
                    .setResolutionSelector(photoResolutionSelector)
                    .setFlashMode(
                        if (enableFlash && !useFrontCamera) ImageCapture.FLASH_MODE_ON
                        else ImageCapture.FLASH_MODE_OFF
                    )
                    .build()
                imageCapture = capture

                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()

                if (analysisExecutor == null || analysisExecutor?.isShutdown == true) {
                    analysisExecutor = Executors.newSingleThreadExecutor()
                }
                val executor = analysisExecutor!!

                analysis.setAnalyzer(executor) { proxy ->
                    processImageProxy(proxy, onFrameAnalyzed)
                }

                provider.unbindAll()
                val camera = provider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    capture,
                    analysis
                )
                activeCamera = camera
                onCapabilities(
                    CameraCapabilities(
                        hasFrontCamera = hasFront,
                        hasRearCamera = hasRear,
                        hasFlash = camera.cameraInfo.hasFlashUnit()
                    )
                )
            }.onFailure { e ->
                onError(e.message ?: "Unable to start camera preview.")
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun setFlashMode(enabled: Boolean) {
        val capture = imageCapture ?: return
        val hasFlash = activeCamera?.cameraInfo?.hasFlashUnit() == true
        capture.flashMode = if (enabled && hasFlash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
    }

    suspend fun capturePhoto(outputFile: File): File = suspendCancellableCoroutine { cont ->
        val capture = imageCapture
        if (capture == null) {
            cont.resumeWithException(IllegalStateException("Camera is not ready yet."))
            return@suspendCancellableCoroutine
        }
        val opts = ImageCapture.OutputFileOptions.Builder(outputFile).build()
        capture.takePicture(
            opts,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    if (cont.isActive) cont.resume(outputFile)
                }

                override fun onError(exception: ImageCaptureException) {
                    if (cont.isActive) cont.resumeWithException(exception)
                }
            }
        )
    }

    private fun processImageProxy(
        proxy: ImageProxy,
        onFrameAnalyzed: (AnalyzedFrame) -> Unit
    ) {
        try {
            val bitmap = proxy.toBitmap()
            val rotation = proxy.imageInfo.rotationDegrees
            val upright = if (rotation != 0) {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
                    if (it !== bitmap) bitmap.recycle()
                }
            } else {
                bitmap
            }

            // Downsample to a lightweight 64x64 luma grid for fast brightness + sharpness checks.
            val gridW = 64
            val gridH = 64
            val scaled = Bitmap.createScaledBitmap(upright, gridW, gridH, false)
            val pixels = IntArray(gridW * gridH)
            scaled.getPixels(pixels, 0, gridW, 0, 0, gridW, gridH)
            if (scaled !== upright) scaled.recycle()

            val luma = ByteArray(gridW * gridH)
            var sum = 0L
            for (i in pixels.indices) {
                val p = pixels[i]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val y = ((r * 77 + g * 150 + b * 29) shr 8).coerceIn(0, 255)
                luma[i] = y.toByte()
                sum += y
            }
            val mean = sum.toFloat() / pixels.size.toFloat()
            latestMeanLuminance = mean
            latestFrameMetrics = BestShotEvaluator.evaluate(luma, gridW, gridH)

            onFrameAnalyzed(
                AnalyzedFrame(
                    bitmap = upright,
                    meanLuminance = mean,
                    lumaGrid = luma,
                    lumaWidth = gridW,
                    lumaHeight = gridH
                )
            )
        } catch (_: Throwable) {
            // Skip malformed frame safely without crashing the preview pipeline.
        } finally {
            proxy.close()
        }
    }

    fun release() {
        runCatching { cameraProvider?.unbindAll() }
        activeCamera = null
        imageCapture = null
        analysisExecutor?.shutdownNow()
        analysisExecutor = null
    }
}
