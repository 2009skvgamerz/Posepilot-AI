package com.example.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Size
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
import java.util.concurrent.atomic.AtomicBoolean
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
 * and decoupled, crash-safe ImageAnalysis feeding MediaPipe Pose Landmarker.
 */
class CameraManager(private val context: Context) {

    private var cameraProvider: ProcessCameraProvider? = null
    private var activeCamera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var analysisExecutor: ExecutorService? = null
    private val isReleased = AtomicBoolean(false)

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
        isReleased.set(false)
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (isReleased.get()) return@addListener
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

                // Keep analysis lightweight (~480x640) for fast, cool AI inference and low memory.
                val analysisResolutionSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(640, 480),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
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
                    .setResolutionSelector(analysisResolutionSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                imageAnalysis = analysis

                if (analysisExecutor == null || analysisExecutor?.isShutdown == true) {
                    analysisExecutor = Executors.newSingleThreadExecutor { runnable ->
                        Thread(runnable, "posepilot-analysis").apply { isDaemon = true }
                    }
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

    /**
     * Converts RGBA_8888 ImageProxy to an ARGB_8888 Bitmap safely in pure Kotlin/Java
     * (handling arbitrary rowStride padding without relying on native YUV converter libs).
     */
    private fun rgbaProxyToBitmap(proxy: ImageProxy): Bitmap? {
        val plane = proxy.planes.firstOrNull() ?: return null
        val buffer = plane.buffer.duplicate()
        buffer.rewind()

        val width = proxy.width
        val height = proxy.height
        if (width <= 0 || height <= 0) return null

        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        if (pixelStride <= 0 || rowStride < width * pixelStride) return null

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        if (rowStride == width * pixelStride && pixelStride == 4) {
            if (buffer.remaining() < width * height * 4) {
                bitmap.recycle()
                return null
            }
            bitmap.copyPixelsFromBuffer(buffer)
        } else {
            val rowData = ByteArray(rowStride)
            val pixels = IntArray(width)
            for (y in 0 until height) {
                if (buffer.remaining() < width * pixelStride) break
                val bytesToRead = minOf(rowStride, buffer.remaining())
                buffer.get(rowData, 0, bytesToRead)
                var src = 0
                var dst = 0
                for (x in 0 until width) {
                    if (src + 3 < bytesToRead) {
                        val r = rowData[src].toInt() and 0xFF
                        val g = rowData[src + 1].toInt() and 0xFF
                        val b = rowData[src + 2].toInt() and 0xFF
                        val a = rowData[src + 3].toInt() and 0xFF
                        pixels[x] = (a shl 24) or (r shl 16) or (g shl 8) or b
                    }
                    src += pixelStride
                    dst += 4
                }
                bitmap.setPixels(pixels, 0, width, 0, y, width, 1)
            }
        }
        return bitmap
    }

    private fun processImageProxy(
        proxy: ImageProxy,
        onFrameAnalyzed: (AnalyzedFrame) -> Unit
    ) {
        if (isReleased.get()) {
            proxy.close()
            return
        }
        try {
            val rawBitmap = rgbaProxyToBitmap(proxy) ?: return
            val rotation = proxy.imageInfo.rotationDegrees

            // Cap analysis bitmap at max 480px so MediaPipe inference stays fast & safe on emulators/budget phones.
            val maxDim = 480
            val scale = if (rawBitmap.width > maxDim || rawBitmap.height > maxDim) {
                maxDim.toFloat() / maxOf(rawBitmap.width, rawBitmap.height).toFloat()
            } else 1f

            val upright = if (rotation != 0 || scale < 1f) {
                val matrix = Matrix().apply {
                    if (scale < 1f) postScale(scale, scale)
                    if (rotation != 0) postRotate(rotation.toFloat())
                }
                Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true).also {
                    if (it !== rawBitmap) rawBitmap.recycle()
                }
            } else {
                rawBitmap
            }

            if (isReleased.get()) {
                upright.recycle()
                return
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

            if (!isReleased.get()) {
                onFrameAnalyzed(
                    AnalyzedFrame(
                        bitmap = upright,
                        meanLuminance = mean,
                        lumaGrid = luma,
                        lumaWidth = gridW,
                        lumaHeight = gridH
                    )
                )
            }
        } catch (_: Throwable) {
            // Skip malformed frame safely without crashing the preview pipeline.
        } finally {
            proxy.close()
        }
    }

    fun release() {
        isReleased.set(true)
        runCatching { imageAnalysis?.clearAnalyzer() }
        imageAnalysis = null
        runCatching { cameraProvider?.unbindAll() }
        activeCamera = null
        imageCapture = null
        // Use graceful shutdown() instead of shutdownNow() so native JNI calls never get interrupted mid-flight.
        analysisExecutor?.shutdown()
        analysisExecutor = null
    }
}
