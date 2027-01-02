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
import java.util.concurrent.atomic.AtomicReference

data class LivePoseDetection(
    val poses: List<List<PoseLandmark>>,
    val imageWidth: Int,
    val imageHeight: Int,
    val inferenceTimeMs: Long
)

enum class ThermalLevel {
    NORMAL,
    MODERATE,
    SEVERE
}

/**
 * Pure Kotlin frame gating logic shared between pre-decode skipping and submission.
 * Enforces target FPS, tiered thermal throttling caps, and single in-flight backpressure timeout.
 */
object FrameGate {
    const val IN_FLIGHT_TIMEOUT_MS = 2500L
    const val THERMAL_MODERATE_FPS_CAP = 10
    const val THERMAL_FPS_CAP = 6
    const val MULTI_PERSON_2_FPS_CAP = 12
    const val MULTI_PERSON_3_PLUS_FPS_CAP = 9

    fun effectiveFps(performanceMode: PerformanceMode, thermallyThrottled: Boolean): Int {
        return effectiveFps(
            performanceMode = performanceMode,
            thermalLevel = if (thermallyThrottled) ThermalLevel.SEVERE else ThermalLevel.NORMAL,
            maxPoses = 1
        )
    }

    fun effectiveFps(
        performanceMode: PerformanceMode,
        thermalLevel: ThermalLevel,
        maxPoses: Int = 1
    ): Int {
        val thermalCapped = when (thermalLevel) {
            ThermalLevel.NORMAL -> performanceMode.targetFps
            ThermalLevel.MODERATE -> minOf(performanceMode.targetFps, THERMAL_MODERATE_FPS_CAP)
            ThermalLevel.SEVERE -> minOf(performanceMode.targetFps, THERMAL_FPS_CAP)
        }
        return when {
            maxPoses >= 3 -> minOf(thermalCapped, MULTI_PERSON_3_PLUS_FPS_CAP)
            maxPoses == 2 -> minOf(thermalCapped, MULTI_PERSON_2_FPS_CAP)
            else -> thermalCapped
        }
    }

    fun minIntervalMs(performanceMode: PerformanceMode, thermallyThrottled: Boolean): Long {
        return 1000L / effectiveFps(performanceMode, thermallyThrottled).coerceAtLeast(1)
    }

    fun minIntervalMs(
        performanceMode: PerformanceMode,
        thermalLevel: ThermalLevel,
        maxPoses: Int = 1
    ): Long {
        return 1000L / effectiveFps(performanceMode, thermalLevel, maxPoses).coerceAtLeast(1)
    }

    fun canSubmitFrame(
        nowMs: Long,
        lastSubmitMs: Long,
        isInFlight: Boolean,
        lastStartUptimeMs: Long,
        performanceMode: PerformanceMode,
        thermallyThrottled: Boolean
    ): Boolean {
        return canSubmitFrame(
            nowMs = nowMs,
            lastSubmitMs = lastSubmitMs,
            isInFlight = isInFlight,
            lastStartUptimeMs = lastStartUptimeMs,
            performanceMode = performanceMode,
            thermalLevel = if (thermallyThrottled) ThermalLevel.SEVERE else ThermalLevel.NORMAL,
            maxPoses = 1
        )
    }

    fun canSubmitFrame(
        nowMs: Long,
        lastSubmitMs: Long,
        isInFlight: Boolean,
        lastStartUptimeMs: Long,
        performanceMode: PerformanceMode,
        thermalLevel: ThermalLevel,
        maxPoses: Int = 1
    ): Boolean {
        if (nowMs - lastSubmitMs < minIntervalMs(performanceMode, thermalLevel, maxPoses)) return false
        if (isInFlight && nowMs - lastStartUptimeMs <= IN_FLIGHT_TIMEOUT_MS) return false
        return true
    }

    fun confirmFramesForFps(effectiveFps: Int): Int {
        return if (effectiveFps <= 7) 2 else 3
    }
}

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

    private val pendingBitmapRelease = AtomicReference<(() -> Unit)?>(null)

    @Volatile
    var thermalLevel: ThermalLevel = ThermalLevel.NORMAL
        private set

    val isThermallyThrottled: Boolean
        get() = thermalLevel != ThermalLevel.NORMAL

    private var thermalListener: Any? = null

    @Synchronized
    fun startThermalMonitoring(onThermalLevelChanged: (ThermalLevel) -> Unit = {}) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && thermalListener == null) {
            val pm = context.getSystemService(PowerManager::class.java) ?: return
            fun mapStatus(status: Int): ThermalLevel = when {
                status >= PowerManager.THERMAL_STATUS_SEVERE -> ThermalLevel.SEVERE
                status >= PowerManager.THERMAL_STATUS_MODERATE -> ThermalLevel.MODERATE
                else -> ThermalLevel.NORMAL
            }
            val initialLevel = runCatching { mapStatus(pm.currentThermalStatus) }
                .getOrDefault(ThermalLevel.NORMAL)
            if (initialLevel != thermalLevel) {
                thermalLevel = initialLevel
            }
            onThermalLevelChanged(thermalLevel)

            val listener = PowerManager.OnThermalStatusChangedListener { status ->
                val next = mapStatus(status)
                if (next != thermalLevel) {
                    thermalLevel = next
                    onThermalLevelChanged(next)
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
                    .setMinPoseDetectionConfidence(0.70f)
                    .setMinPosePresenceConfidence(0.70f)
                    .setMinTrackingConfidence(0.65f)
                    .setResultListener { result: PoseLandmarkerResult, inputImage ->
                        try {
                            val inferenceMs = (SystemClock.uptimeMillis() - lastStartUptimeMs).coerceAtLeast(0L)
                            val poses = result.landmarks().map { list ->
                                list.map { lm ->
                                    PoseLandmark(
                                        x = lm.x(),
                                        y = lm.y(),
                                        z = lm.z(),
                                        visibility = lm.visibility().orElse(0f),
                                        presence = lm.presence().orElse(0f)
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
                            // Clear GC hold and return any pooled bitmap slot strictly after MediaPipe reads it.
                            lastBitmapRef = null
                            pendingBitmapRelease.getAndSet(null)?.invoke()
                            isProcessingFrame.set(false)
                        }
                    }
                    .setErrorListener { e ->
                        lastBitmapRef = null
                        pendingBitmapRelease.getAndSet(null)?.invoke()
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
     * Lock-free pre-check so CameraManager can drop throttled/backpressured frames
     * BEFORE allocating, converting, rotating, or analyzing any bitmap.
     */
    fun canAcceptFrame(
        performanceMode: PerformanceMode,
        nowMs: Long = SystemClock.uptimeMillis(),
        fpsOverride: Int? = null
    ): Boolean {
        if (liveLandmarker == null) return false
        val targetFps = fpsOverride?.coerceAtLeast(1)
            ?: FrameGate.effectiveFps(performanceMode, thermalLevel, activeMaxPoses)
        val minIntervalMs = 1000L / targetFps
        if (nowMs - lastFrameSubmitMs < minIntervalMs) return false
        if (isProcessingFrame.get() && nowMs - lastStartUptimeMs <= FrameGate.IN_FLIGHT_TIMEOUT_MS) return false
        return true
    }

    /**
     * Thread-safely submits a frame respecting target FPS, thermal throttling,
     * single in-flight backpressure, and strictly monotonic timestamps.
     *
     * When [onReleaseBitmap] is provided, it is guaranteed to be invoked exactly once
     * after MediaPipe finishes reading the frame (or immediately on failure/close),
     * ONLY when this function returns true.
     */
    fun detectLiveAsync(
        bitmap: Bitmap,
        performanceMode: PerformanceMode,
        nowMs: Long = SystemClock.uptimeMillis(),
        fpsOverride: Int? = null,
        onReleaseBitmap: (() -> Unit)? = null
    ): Boolean {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return false
        if (liveLandmarker == null) return false

        val targetFps = fpsOverride?.coerceAtLeast(1)
            ?: FrameGate.effectiveFps(performanceMode, thermalLevel, activeMaxPoses)
        val minIntervalMs = 1000L / targetFps
        if (nowMs - lastFrameSubmitMs < minIntervalMs) {
            return false
        }

        // Prevent native queue pile-up if previous inference is still running.
        // Failsafe reset after 2500ms in case a callback is ever dropped on teardown.
        if (!isProcessingFrame.compareAndSet(false, true)) {
            if (nowMs - lastStartUptimeMs > FrameGate.IN_FLIGHT_TIMEOUT_MS) {
                pendingBitmapRelease.getAndSet(null)?.invoke()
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
        val createdCopy = safeBitmap !== bitmap

        synchronized(nativeLock) {
            val landmarker = liveLandmarker
            if (landmarker == null) {
                isProcessingFrame.set(false)
                if (createdCopy && !safeBitmap.isRecycled) safeBitmap.recycle()
                return false
            }

            // Guarantee strictly monotonically increasing timestamps for MediaPipe LIVE_STREAM.
            val monotonicTs = maxOf(nowMs, lastFrameSubmitMs + 1L)
            lastFrameSubmitMs = monotonicTs
            lastStartUptimeMs = nowMs
            lastBitmapRef = safeBitmap
            pendingBitmapRelease.getAndSet(
                if (onReleaseBitmap != null) {
                    {
                        if (createdCopy && !safeBitmap.isRecycled) safeBitmap.recycle()
                        onReleaseBitmap()
                    }
                } else {
                    if (createdCopy) {
                        { if (!safeBitmap.isRecycled) safeBitmap.recycle() }
                    } else null
                }
            )?.invoke()

            return runCatching {
                val mpImage = BitmapImageBuilder(safeBitmap).build()
                landmarker.detectAsync(mpImage, monotonicTs)
                true
            }.getOrElse { e ->
                lastBitmapRef = null
                pendingBitmapRelease.getAndSet(null)?.invoke()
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
            val copied = safeBitmap !== bitmap

            try {
                val baseOptions = BaseOptions.builder()
                    .setModelAssetPath(AppConfig.POSE_MODEL_ASSET)
                    .setDelegate(Delegate.CPU)
                    .build()
                val options = PoseLandmarker.PoseLandmarkerOptions.builder()
                    .setBaseOptions(baseOptions)
                    .setRunningMode(RunningMode.IMAGE)
                    .setNumPoses(1)
                    .setMinPoseDetectionConfidence(0.60f)
                    .setMinPosePresenceConfidence(0.60f)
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
                            visibility = lm.visibility().orElse(0f),
                            presence = lm.presence().orElse(0f)
                        )
                    }
                }
            } finally {
                if (copied && !safeBitmap.isRecycled) safeBitmap.recycle()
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
        // Release pooled bitmap strictly AFTER landmarker.close() so native JNI cannot read freed pixels.
        pendingBitmapRelease.getAndSet(null)?.invoke()
    }
}
