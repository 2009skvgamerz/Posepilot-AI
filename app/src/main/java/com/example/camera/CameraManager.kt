package com.example.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.hardware.display.DisplayManager
import android.os.SystemClock
import android.util.Size
import android.view.Display
import android.view.Surface
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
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
import com.example.ai.AdaptiveFpsGovernor
import com.example.ai.BitmapSlotTracker
import com.example.domain.gallery.BestShotEvaluator
import com.example.domain.matching.CoordMapper
import com.example.domain.model.BestShotMetrics
import com.example.domain.model.ImageQualityOption
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

data class CameraCapabilities(
    val hasFrontCamera: Boolean = true,
    val hasRearCamera: Boolean = true,
    val hasFlash: Boolean = false,
    val supportsExposureCompensation: Boolean = false,
    val exposureMinIndex: Int = 0,
    val exposureMaxIndex: Int = 0,
    val exposureStepEv: Float = 0f,
    val currentExposureIndex: Int = 0,
    val previewWidth: Int = 0,
    val previewHeight: Int = 0
)

data class AnalyzedFrame(
    val bitmap: Bitmap,
    val meanLuminance: Float,
    val release: () -> Unit = {}
)

data class FramePipelineStats(
    val receivedFrames: Long = 0L,
    val analyzedFrames: Long = 0L,
    val skippedFrames: Long = 0L,
    val lumaOnlyFrames: Long = 0L,
    val lastProcessTimeMs: Float = 0f,
    val avgProcessTimeMs: Float = 0f,
    val bitmapAllocations: Long = 0L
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

    // Pre-allocated scratch buffers owned strictly by the single-threaded analysisExecutor.
    private val rotateMatrix = Matrix()
    private val drawPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val transformCanvas = Canvas()
    private var rawScratchBitmap: Bitmap? = null
    private var rowDataScratch: ByteArray = ByteArray(0)
    private var rowPixelsScratch: IntArray = IntArray(0)
    private val lumaGridWidth = 64
    private val lumaGridHeight = 64
    private val lumaGridScratch = ByteArray(lumaGridWidth * lumaGridHeight)
    private var lastLumaSampleMs: Long = 0L

    // Double-buffered upright bitmap pool guarded by BitmapSlotTracker so a bitmap
    // currently leased to MediaPipe is never overwritten or recycled early.
    private val poolLock = Any()
    private val slotTracker = BitmapSlotTracker(capacity = 2)
    private val uprightPool = arrayOfNulls<Bitmap>(2)

    @Volatile
    private var analysisMaxDim: Int = AdaptiveFpsGovernor.STANDARD_ANALYSIS_DIM

    // Lightweight frame pipeline telemetry (primitives only — zero per-frame allocations).
    @Volatile private var receivedFrames: Long = 0L
    @Volatile private var analyzedFrames: Long = 0L
    @Volatile private var skippedFrames: Long = 0L
    @Volatile private var lumaOnlyFrames: Long = 0L
    @Volatile private var bitmapAllocations: Long = 0L
    @Volatile private var lastProcessTimeMs: Float = 0f
    @Volatile private var totalProcessTimeMs: Double = 0.0
    @Volatile private var measuredFrameCount: Long = 0L

    @Volatile
    var latestFrameMetrics: BestShotMetrics? = null
        private set

    @Volatile
    var latestMeanLuminance: Float = 128f
        private set

    fun updateAnalysisMaxDim(maxDim: Int) {
        analysisMaxDim = maxDim.coerceIn(AdaptiveFpsGovernor.LITE_ANALYSIS_DIM, AdaptiveFpsGovernor.STANDARD_ANALYSIS_DIM)
    }

    fun getPipelineStats(): FramePipelineStats {
        val count = measuredFrameCount
        return FramePipelineStats(
            receivedFrames = receivedFrames,
            analyzedFrames = analyzedFrames,
            skippedFrames = skippedFrames,
            lumaOnlyFrames = lumaOnlyFrames,
            lastProcessTimeMs = lastProcessTimeMs,
            avgProcessTimeMs = if (count > 0L) (totalProcessTimeMs / count).toFloat() else 0f,
            bitmapAllocations = bitmapAllocations
        )
    }

    fun bind(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        useFrontCamera: Boolean,
        imageQuality: ImageQualityOption,
        enableFlash: Boolean,
        shouldAnalyzeFrame: (nowMs: Long) -> Boolean,
        onCapabilities: (CameraCapabilities) -> Unit,
        onFrameAnalyzed: (AnalyzedFrame) -> Boolean,
        onLuminanceUpdated: (Float) -> Unit,
        onError: (String) -> Unit,
        useLiteAnalysis: Boolean = false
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

                // Prefer native 4:3 sensor aspect ratio for maximum captured photo quality.
                val photoResolutionSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                    .build()

                // Cap Preview resolution separately so budget phones configure Camera2 faster
                // and avoid allocating multi-megapixel preview buffers they cannot display.
                val previewResolutionSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(1440, 1080),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()

                // Keep analysis lightweight (~480x640 standard, ~320x240 lite) for fast, cool AI inference.
                val targetAnalysisSize = if (useLiteAnalysis) Size(320, 240) else Size(640, 480)
                val analysisResolutionSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            targetAnalysisSize,
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()

                val preview = Preview.Builder()
                    .setResolutionSelector(previewResolutionSelector)
                    .build()
                    .also { it.surfaceProvider = previewView.surfaceProvider }

                val rotation = currentDisplayRotation()

                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .setJpegQuality(imageQuality.jpegQuality)
                    .setResolutionSelector(photoResolutionSelector)
                    .setTargetRotation(rotation)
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
                    .setTargetRotation(rotation)
                    .build()
                imageAnalysis = analysis

                val executor = analysisExecutor?.takeUnless { it.isShutdown }
                    ?: Executors.newSingleThreadExecutor { runnable ->
                        Thread(runnable, "posepilot-analysis").apply { isDaemon = true }
                    }.also { analysisExecutor = it }

                analysis.setAnalyzer(executor) { proxy ->
                    processImageProxy(
                        proxy = proxy,
                        shouldAnalyzeFrame = shouldAnalyzeFrame,
                        onFrameAnalyzed = onFrameAnalyzed,
                        onLuminanceUpdated = onLuminanceUpdated
                    )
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
                val expState = camera.cameraInfo.exposureState
                val expRange = expState.exposureCompensationRange
                val supportsEv = expState.isExposureCompensationSupported &&
                    expRange.upper > expRange.lower &&
                    expState.exposureCompensationStep.toFloat() > 0f
                val resInfo = preview.resolutionInfo ?: capture.resolutionInfo
                val (uprightW, uprightH) = if (resInfo != null) {
                    CoordMapper.uprightDimensions(
                        resInfo.resolution.width,
                        resInfo.resolution.height,
                        resInfo.rotationDegrees
                    )
                } else {
                    0 to 0
                }
                onCapabilities(
                    CameraCapabilities(
                        hasFrontCamera = hasFront,
                        hasRearCamera = hasRear,
                        hasFlash = camera.cameraInfo.hasFlashUnit(),
                        supportsExposureCompensation = supportsEv,
                        exposureMinIndex = if (supportsEv) expRange.lower else 0,
                        exposureMaxIndex = if (supportsEv) expRange.upper else 0,
                        exposureStepEv = if (supportsEv) expState.exposureCompensationStep.toFloat() else 0f,
                        currentExposureIndex = if (supportsEv) expState.exposureCompensationIndex else 0,
                        previewWidth = uprightW,
                        previewHeight = uprightH
                    )
                )
            }.onFailure { e ->
                onError(e.message ?: "Unable to start camera preview.")
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun updateTargetRotation(rotation: Int) {
        imageCapture?.targetRotation = rotation
        imageAnalysis?.targetRotation = rotation
    }

    private fun currentDisplayRotation(): Int {
        val displayManager = context.getSystemService(DisplayManager::class.java)
        return displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
    }

    fun setFlashMode(enabled: Boolean) {
        val capture = imageCapture ?: return
        val hasFlash = activeCamera?.cameraInfo?.hasFlashUnit() == true
        capture.flashMode = if (enabled && hasFlash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
    }

    fun focusAndMeter(
        previewView: PreviewView,
        viewX: Float,
        viewY: Float,
        onResult: (Boolean) -> Unit = {}
    ) {
        val camera = activeCamera ?: return
        if (previewView.width <= 0 || previewView.height <= 0) return
        runCatching {
            val point = previewView.meteringPointFactory.createPoint(viewX, viewY)
            val action = FocusMeteringAction.Builder(
                point,
                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
            )
                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                .build()
            val future = camera.cameraControl.startFocusAndMetering(action)
            future.addListener({
                val ok = runCatching { future.get().isFocusSuccessful }.getOrDefault(false)
                onResult(ok)
            }, ContextCompat.getMainExecutor(context))
        }.onFailure {
            onResult(false)
        }
    }

    fun setExposureCompensation(index: Int, onApplied: (Int) -> Unit = {}) {
        val camera = activeCamera ?: return
        val expState = camera.cameraInfo.exposureState
        if (!expState.isExposureCompensationSupported) return
        val range = expState.exposureCompensationRange
        val clamped = index.coerceIn(range.lower, range.upper)
        runCatching {
            val future = camera.cameraControl.setExposureCompensationIndex(clamped)
            future.addListener({
                val applied = runCatching { future.get() }.getOrDefault(clamped)
                onApplied(applied)
            }, ContextCompat.getMainExecutor(context))
        }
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
     * Copies an RGBA_8888 ImageProxy into [target] bitmap safely in pure Kotlin/Java
     * (handling arbitrary rowStride padding without relying on native YUV converter libs).
     * Reuses single-thread scratch arrays to avoid per-frame GC churn.
     */
    private fun copyRgbaProxyIntoBitmap(proxy: ImageProxy, target: Bitmap): Boolean {
        val plane = proxy.planes.firstOrNull() ?: return false
        val buffer = plane.buffer.duplicate()
        buffer.rewind()

        val width = proxy.width
        val height = proxy.height
        if (width <= 0 || height <= 0 || target.isRecycled || target.width != width || target.height != height) {
            return false
        }

        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        if (pixelStride <= 0 || rowStride < width * pixelStride) return false

        if (rowStride == width * pixelStride && pixelStride == 4) {
            if (buffer.remaining() < width * height * 4) return false
            target.copyPixelsFromBuffer(buffer)
        } else {
            if (rowDataScratch.size < rowStride) {
                rowDataScratch = ByteArray(rowStride)
            }
            if (rowPixelsScratch.size < width) {
                rowPixelsScratch = IntArray(width)
            }
            val rowData = rowDataScratch
            val pixels = rowPixelsScratch
            for (y in 0 until height) {
                if (buffer.remaining() < width * pixelStride) break
                val bytesToRead = minOf(rowStride, buffer.remaining())
                buffer.get(rowData, 0, bytesToRead)
                var src = 0
                for (x in 0 until width) {
                    if (src + 3 < bytesToRead) {
                        val r = rowData[src].toInt() and 0xFF
                        val g = rowData[src + 1].toInt() and 0xFF
                        val b = rowData[src + 2].toInt() and 0xFF
                        val a = rowData[src + 3].toInt() and 0xFF
                        pixels[x] = (a shl 24) or (r shl 16) or (g shl 8) or b
                    }
                    src += pixelStride
                }
                target.setPixels(pixels, 0, width, 0, y, width, 1)
            }
        }
        return true
    }

    private fun ensureRawScratchBitmap(width: Int, height: Int): Bitmap {
        val current = rawScratchBitmap
        if (current != null && !current.isRecycled && current.width == width && current.height == height) {
            return current
        }
        if (current != null && !current.isRecycled) {
            current.recycle()
        }
        bitmapAllocations++
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            rawScratchBitmap = it
        }
    }

    private fun acquireUprightBuffer(width: Int, height: Int): Pair<Int, Bitmap>? {
        val slot = slotTracker.acquire()
        if (slot < 0) return null
        val bitmap = synchronized(poolLock) {
            val existing = uprightPool[slot]
            if (existing != null && !existing.isRecycled && existing.width == width && existing.height == height) {
                existing
            } else {
                if (existing != null && !existing.isRecycled) {
                    existing.recycle()
                }
                bitmapAllocations++
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                    uprightPool[slot] = it
                }
            }
        }
        return slot to bitmap
    }

    private fun releaseUprightSlot(slot: Int) {
        val shouldRecycle = slotTracker.release(slot)
        if (shouldRecycle) {
            synchronized(poolLock) {
                val bmp = uprightPool[slot]
                uprightPool[slot] = null
                if (bmp != null && !bmp.isRecycled) {
                    bmp.recycle()
                }
            }
        }
    }

    /**
     * Zero-bitmap strided 64x64 luma sampling directly from the RGBA_8888 ImageProxy buffer.
     * Both mean luminance and 4-neighbor Laplacian sharpness are rotation-invariant.
     */
    private fun sampleLumaFromProxy(proxy: ImageProxy): Float? {
        val plane = proxy.planes.firstOrNull() ?: return null
        val width = proxy.width
        val height = proxy.height
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        if (width <= 0 || height <= 0 || pixelStride < 3 || rowStride < width * pixelStride) {
            return null
        }

        val buffer = plane.buffer.duplicate()
        val limit = buffer.limit()
        var sum = 0L
        var idx = 0
        for (gy in 0 until lumaGridHeight) {
            val srcY = (gy * height) / lumaGridHeight
            val rowOffset = srcY * rowStride
            for (gx in 0 until lumaGridWidth) {
                val srcX = (gx * width) / lumaGridWidth
                val pos = rowOffset + srcX * pixelStride
                if (pos + 2 < limit) {
                    val r = buffer.get(pos).toInt() and 0xFF
                    val g = buffer.get(pos + 1).toInt() and 0xFF
                    val b = buffer.get(pos + 2).toInt() and 0xFF
                    val y = ((r * 77 + g * 150 + b * 29) shr 8).coerceIn(0, 255)
                    lumaGridScratch[idx] = y.toByte()
                    sum += y
                } else {
                    lumaGridScratch[idx] = 0
                }
                idx++
            }
        }
        val mean = sum.toFloat() / idx.toFloat()
        latestMeanLuminance = mean
        latestFrameMetrics = BestShotEvaluator.evaluate(lumaGridScratch, lumaGridWidth, lumaGridHeight)
        return mean
    }

    private fun processImageProxy(
        proxy: ImageProxy,
        shouldAnalyzeFrame: (nowMs: Long) -> Boolean,
        onFrameAnalyzed: (AnalyzedFrame) -> Boolean,
        onLuminanceUpdated: (Float) -> Unit
    ) {
        if (isReleased.get()) {
            proxy.close()
            return
        }
        receivedFrames++
        val nowMs = SystemClock.uptimeMillis()
        val runAi = shouldAnalyzeFrame(nowMs)
        val runLuma = (nowMs - lastLumaSampleMs) >= LUMA_SAMPLE_INTERVAL_MS

        // Fast-path drop: zero bitmap allocation, zero rotation, zero pixel scan.
        if (!runAi && !runLuma) {
            skippedFrames++
            proxy.close()
            return
        }

        val startNanos = SystemClock.elapsedRealtimeNanos()
        try {
            var meanLuma = latestMeanLuminance
            if (runLuma) {
                lastLumaSampleMs = nowMs
                sampleLumaFromProxy(proxy)?.let { sampled ->
                    meanLuma = sampled
                    if (!isReleased.get()) {
                        onLuminanceUpdated(sampled)
                    }
                }
            }

            // If only periodic brightness/sharpness sampling was needed, avoid bitmap decode entirely.
            if (!runAi) {
                lumaOnlyFrames++
                return
            }

            val srcW = proxy.width
            val srcH = proxy.height
            if (srcW <= 0 || srcH <= 0) return

            val rotation = proxy.imageInfo.rotationDegrees
            val maxDim = analysisMaxDim
            val scale = if (srcW > maxDim || srcH > maxDim) {
                maxDim.toFloat() / maxOf(srcW, srcH).toFloat()
            } else 1f

            val scaledW = (srcW * scale).toInt().coerceAtLeast(1)
            val scaledH = (srcH * scale).toInt().coerceAtLeast(1)
            val swapsAxes = rotation == 90 || rotation == 270
            val outW = if (swapsAxes) scaledH else scaledW
            val outH = if (swapsAxes) scaledW else scaledH

            val leased = acquireUprightBuffer(outW, outH) ?: run {
                skippedFrames++
                return
            }
            val slot = leased.first
            val upright = leased.second
            var handedOff = false
            try {
                if (rotation == 0 && scale >= 1f) {
                    // Single-buffer zero-copy path when frame is already upright and within target size.
                    if (!copyRgbaProxyIntoBitmap(proxy, upright)) {
                        return
                    }
                } else {
                    val rawScratch = ensureRawScratchBitmap(srcW, srcH)
                    if (!copyRgbaProxyIntoBitmap(proxy, rawScratch)) {
                        return
                    }
                    rotateMatrix.reset()
                    rotateMatrix.postTranslate(-srcW * 0.5f, -srcH * 0.5f)
                    if (scale < 1f) rotateMatrix.postScale(scale, scale)
                    if (rotation != 0) rotateMatrix.postRotate(rotation.toFloat())
                    rotateMatrix.postTranslate(outW * 0.5f, outH * 0.5f)

                    transformCanvas.setBitmap(upright)
                    transformCanvas.drawColor(Color.BLACK)
                    transformCanvas.drawBitmap(rawScratch, rotateMatrix, drawPaint)
                    transformCanvas.setBitmap(null)
                }

                if (isReleased.get()) {
                    return
                }

                analyzedFrames++
                handedOff = onFrameAnalyzed(
                    AnalyzedFrame(
                        bitmap = upright,
                        meanLuminance = meanLuma,
                        release = { releaseUprightSlot(slot) }
                    )
                )
            } finally {
                // Return slot immediately ONLY if MediaPipe did not retain the bitmap reference.
                if (!handedOff) {
                    releaseUprightSlot(slot)
                }
            }
        } catch (_: Throwable) {
            // Skip malformed frame safely without crashing the preview pipeline.
        } finally {
            val elapsedMs = (SystemClock.elapsedRealtimeNanos() - startNanos) / 1_000_000f
            lastProcessTimeMs = elapsedMs
            totalProcessTimeMs += elapsedMs
            measuredFrameCount++
            proxy.close()
        }
    }

    fun release() {
        isReleased.set(true)
        lastLumaSampleMs = 0L
        runCatching { imageAnalysis?.clearAnalyzer() }
        imageAnalysis = null
        runCatching { cameraProvider?.unbindAll() }
        activeCamera = null
        imageCapture = null
        // Use graceful shutdown() instead of shutdownNow() so native JNI calls never get interrupted mid-flight.
        val executor = analysisExecutor
        analysisExecutor = null
        if (executor != null && !executor.isShutdown) {
            runCatching {
                executor.execute {
                    val raw = rawScratchBitmap
                    rawScratchBitmap = null
                    if (raw != null && !raw.isRecycled) raw.recycle()
                }
            }
            executor.shutdown()
        }

        // Recycle only idle pool slots now; any in-flight slot recycles safely in releaseUprightSlot().
        val recycleNow = slotTracker.requestRetireAll()
        synchronized(poolLock) {
            for (slot in recycleNow) {
                val bmp = uprightPool[slot]
                uprightPool[slot] = null
                if (bmp != null && !bmp.isRecycled) {
                    bmp.recycle()
                }
            }
        }
    }

    private companion object {
        const val LUMA_SAMPLE_INTERVAL_MS = 300L
    }
}
