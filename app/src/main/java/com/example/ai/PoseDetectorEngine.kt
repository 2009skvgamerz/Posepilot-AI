package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import com.example.core.AppConfig
import com.example.domain.model.ModelStatus
import com.example.domain.model.PerformanceMode
import com.example.domain.model.PoseLandmark
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

data class LivePoseDetection(
    val poses: List<List<PoseLandmark>>,
    val imageWidth: Int,
    val imageHeight: Int,
    val inferenceTimeMs: Long
)

/**
 * Thread-safe on-device MediaPipe Pose Landmarker wrapper with:
 * - Explicit CPU delegate to prevent GPU/OpenGL crashes on emulators and older drivers
 * - Dedicated lock synchronizing initializeLive(), detectLiveAsync(), and closeLive()
 *   so native JNI handles are never accessed after close (fixes SIGSEGV use-after-free)
 * - In-flight backpressure flag so frames never pile up inside the native queue
 * - Strictly monotonic timestamps required by MediaPipe LIVE_STREAM mode
 * - Thermal-aware frame rate throttling via PowerManager (API 29+)
 */
class PoseDetectorEngine(
    private val context: Context,
    private val modelVerifier: ModelVerifier
) {
    private val nativeLock = Any()

    @Volatile
    private var liveLandmarker: PoseLandmarker? = null

    @Volatile
    private var activeMaxPoses: Int = 1

    @Volatile
    private var lastFrameSubmitMs: Long = 0L

    @Volatile
    private var lastStartUptimeMs: Long = 0L

    @Volatile
    private var onDetectionCallback: ((LivePoseDetection) -> Unit)? = null

    @Volatile
    private var onErrorCallback: ((String) -> Unit)? = null

    private val isProcessingFrame = AtomicBoolean(false)

    @Volatile
    private var lastBitmapRef: Bitmap? = null

    @Volatile
    var isThermallyThrottled: Boolean = false
        private set

    private var thermalListener: Any? = null

    @Synchronized
    fun startThermalMonitoring(onThrottledChanged: (Boolean) -> Unit = {}) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && thermalListener == null) {
            val pm = context.getSystemService(PowerManager::class.java) ?: return
            val listener = PowerManager.OnThermalStatusChangedListener { status ->
                val throttled = status >= PowerManager.THERMAL_STATUS_MODERATE
                if (throttled != isThermallyThrottled) {
                    isThermallyThrottled = throttled
                    onThrottledChanged(throttled)
                }
            }
            runCatching {
                pm.addThermalStatusListener(listener)
                thermalListener = listener
            }
        }
    }

    @Synchronized
    fun stopThermalMonitoring() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = context.getSystemService(PowerManager::class.java)
            val listener = thermalListener as? PowerManager.OnThermalStatusChangedListener
            if (pm != null && listener != null) {
                runCatching { pm.removeThermalStatusListener(listener) }
            }
            thermalListener = null
        }
    }

    suspend fun initializeLive(
        maxPoses: Int = 1,
        onDetection: (LivePoseDetection) -> Unit,
        onError: (String) -> Unit
    ): ModelStatus = withContext(Dispatchers.Default) {
        val integrity = modelVerifier.verifyBundledModel()
        if (integrity !is ModelStatus.Ready) {
            return@withContext integrity
        }

        val clampedMaxPoses = maxPoses.coerceIn(1, 4)

        synchronized(nativeLock) {
            if (liveLandmarker != null && activeMaxPoses == clampedMaxPoses) {
                onDetectionCallback = onDetection
                onErrorCallback = onError
                return@withContext integrity
            }

            closeLiveLocked()
            onDetectionCallback = onDetection
            onErrorCallback = onError
            activeMaxPoses = clampedMaxPoses

            runCatching {
                val baseOptions = BaseOptions.builder()
                    .setModelAssetPath(AppConfig.POSE_MODEL_ASSET)
                    .setDelegate(Delegate.CPU)
                    .build()

                val options = PoseLandmarker.PoseLandmarkerOptions.builder()
                    .setBaseOptions(baseOptions)
                    .setRunningMode(RunningMode.LIVE_STREAM)
                    .setNumPoses(activeMaxPoses)
                    .setMinPoseDetectionConfidence(0.50f)
                    .setMinPosePresenceConfidence(0.50f)
                    .setMinTrackingConfidence(0.50f)
                    .setResultListener { result: PoseLandmarkerResult, inputImage ->
                        try {
                            val inferenceMs = (SystemClock.uptimeMillis() - lastStartUptimeMs).coerceAtLeast(0L)
                            val poses = result.landmarks().map { list ->
                                list.map { lm ->
                                    PoseLandmark(
                                        x = lm.x(),
                                        y = lm.y(),
                                        z = lm.z(),
                                        visibility = lm.visibility().orElse(1f)
                                    )
                                }
                            }
                            onDetectionCallback?.invoke(
                                LivePoseDetection(
                                    poses = poses,
                                    imageWidth = inputImage.width,
                                    imageHeight = inputImage.height,
                                    inferenceTimeMs = inferenceMs
                                )
                            )
                        } finally {
                            // Clear GC hold and allow next frame only after MediaPipe completes this one.
                            lastBitmapRef = null
                            isProcessingFrame.set(false)
                        }
                    }
                    .setErrorListener { e ->
                        lastBitmapRef = null
                        isProcessingFrame.set(false)
                        onErrorCallback?.invoke(e.message ?: "Pose detection frame error")
                    }
                    .build()

                liveLandmarker = PoseLandmarker.createFromOptions(context, options)
                integrity
            }.getOrElse { e ->
                closeLiveLocked()
                ModelStatus.Unavailable(
                    reason = "Could not initialize on-device pose engine: ${e.message ?: "unknown error"}",
                    code = "MODEL_INIT_FAILED"
                )
            }
        }
    }

    /**
     * Thread-safely submits a frame respecting target FPS, thermal throttling,
     * single in-flight backpressure, and strictly monotonic timestamps.
     */
    fun detectLiveAsync(
        bitmap: Bitmap,
        performanceMode: PerformanceMode,
        nowMs: Long = SystemClock.uptimeMillis()
    ): Boolean {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return false
        if (liveLandmarker == null) return false

        val effectiveFps = if (isThermallyThrottled) {
            minOf(performanceMode.targetFps, 6)
        } else {
            performanceMode.targetFps
        }
        val minIntervalMs = (1000L / effectiveFps.coerceAtLeast(1))
        if (nowMs - lastFrameSubmitMs < minIntervalMs) {
            return false
        }

        // Prevent native queue pile-up if previous inference is still running.
        // Failsafe reset after 2500ms in case a callback is ever dropped on teardown.
        if (!isProcessingFrame.compareAndSet(false, true)) {
            if (nowMs - lastStartUptimeMs > 2500L) {
                isProcessingFrame.set(false)
            }
            return false
        }

        // Ensure ARGB_8888 software bitmap that stays alive until resultListener fires.
        val safeBitmap = if (bitmap.config == Bitmap.Config.ARGB_8888) {
            bitmap
        } else {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        } ?: run {
            isProcessingFrame.set(false)
            return false
        }

        synchronized(nativeLock) {
            val landmarker = liveLandmarker
            if (landmarker == null) {
                isProcessingFrame.set(false)
                return false
            }

            // Guarantee strictly monotonically increasing timestamps for MediaPipe LIVE_STREAM.
            val monotonicTs = maxOf(nowMs, lastFrameSubmitMs + 1L)
            lastFrameSubmitMs = monotonicTs
            lastStartUptimeMs = nowMs
            lastBitmapRef = safeBitmap

            return runCatching {
                val mpImage = BitmapImageBuilder(safeBitmap).build()
                landmarker.detectAsync(mpImage, monotonicTs)
                true
            }.getOrElse { e ->
                lastBitmapRef = null
                isProcessingFrame.set(false)
                onErrorCallback?.invoke(e.message ?: "Unable to analyze frame")
                false
            }
        }
    }

    /**
     * Runs one-shot static image pose detection strictly on-device for Custom Pose Import.
     */
    suspend fun detectStaticImage(bitmap: Bitmap): Result<List<PoseLandmark>> = withContext(Dispatchers.Default) {
        val integrity = modelVerifier.verifyBundledModel()
        if (integrity is ModelStatus.Unavailable) {
            return@withContext Result.failure(IllegalStateException(integrity.reason))
        }

        runCatching {
            val safeBitmap = if (bitmap.config == Bitmap.Config.ARGB_8888) {
                bitmap
            } else {
                bitmap.copy(Bitmap.Config.ARGB_8888, false)
                    ?: error("Unable to prepare image format for pose analysis.")
            }

            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(AppConfig.POSE_MODEL_ASSET)
                .setDelegate(Delegate.CPU)
                .build()
            val options = PoseLandmarker.PoseLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.IMAGE)
                .setNumPoses(1)
                .setMinPoseDetectionConfidence(0.45f)
                .setMinPosePresenceConfidence(0.45f)
                .build()

            PoseLandmarker.createFromOptions(context, options).use { detector ->
                val mpImage = BitmapImageBuilder(safeBitmap).build()
                val res = detector.detect(mpImage)
                val first = res.landmarks().firstOrNull()
                    ?: error("No person detected in this photo. Try a clearer full-body or upper-body shot.")
                first.map { lm ->
                    PoseLandmark(
                        x = lm.x(),
                        y = lm.y(),
                        z = lm.z(),
                        visibility = lm.visibility().orElse(1f)
                    )
                }
            }
        }
    }

    fun closeLive() {
        synchronized(nativeLock) {
            closeLiveLocked()
        }
    }

    private fun closeLiveLocked() {
        onDetectionCallback = null
        onErrorCallback = null
        lastBitmapRef = null
        isProcessingFrame.set(false)
        val old = liveLandmarker
        liveLandmarker = null
        if (old != null) {
            runCatching { old.close() }
        }
    }
}
