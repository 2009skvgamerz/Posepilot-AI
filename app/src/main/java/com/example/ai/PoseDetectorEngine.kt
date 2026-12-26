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
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LivePoseDetection(
    val poses: List<List<PoseLandmark>>,
    val imageWidth: Int,
    val imageHeight: Int,
    val inferenceTimeMs: Long
)

/**
 * On-device MediaPipe Pose Landmarker wrapper with:
 * - Single-person priority (numPoses = 1)
 * - Experimental multi-person support (numPoses = 4) when requested in Group Mode
 * - Static image mode for offline Custom Pose Import
 * - Adaptive frame throttling + Android PowerManager thermal monitoring (API 29+)
 * - Honest error reporting (never simulates detections when model fails to initialize)
 */
class PoseDetectorEngine(
    private val context: Context,
    private val modelVerifier: ModelVerifier
) {
    private var liveLandmarker: PoseLandmarker? = null
    private var activeMaxPoses: Int = 1
    private var lastFrameSubmitMs: Long = 0L
    private var lastSubmitImageW: Int = 0
    private var lastSubmitImageH: Int = 0
    private var lastStartNanoMs: Long = 0L
    private var onDetectionCallback: ((LivePoseDetection) -> Unit)? = null
    private var onErrorCallback: ((String) -> Unit)? = null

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

    /**
     * Initializes the live MediaPipe PoseLandmarker after verifying bundled model integrity.
     */
    suspend fun initializeLive(
        maxPoses: Int = 1,
        onDetection: (LivePoseDetection) -> Unit,
        onError: (String) -> Unit
    ): ModelStatus = withContext(Dispatchers.Default) {
        val integrity = modelVerifier.verifyBundledModel()
        if (integrity !is ModelStatus.Ready) {
            return@withContext integrity
        }

        if (liveLandmarker != null && activeMaxPoses == maxPoses) {
            onDetectionCallback = onDetection
            onErrorCallback = onError
            return@withContext integrity
        }

        closeLive()
        onDetectionCallback = onDetection
        onErrorCallback = onError
        activeMaxPoses = maxPoses.coerceIn(1, 4)

        runCatching {
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(AppConfig.POSE_MODEL_ASSET)
                .build()

            val options = PoseLandmarker.PoseLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumPoses(activeMaxPoses)
                .setMinPoseDetectionConfidence(0.50f)
                .setMinPosePresenceConfidence(0.50f)
                .setMinTrackingConfidence(0.50f)
                .setResultListener { result: PoseLandmarkerResult, _ ->
                    val inferenceMs = (SystemClock.uptimeMillis() - lastStartNanoMs).coerceAtLeast(0L)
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
                            imageWidth = lastSubmitImageW,
                            imageHeight = lastSubmitImageH,
                            inferenceTimeMs = inferenceMs
                        )
                    )
                }
                .setErrorListener { e ->
                    onErrorCallback?.invoke(e.message ?: "Pose detection frame error")
                }
                .build()

            liveLandmarker = PoseLandmarker.createFromOptions(context, options)
            integrity
        }.getOrElse { e ->
            closeLive()
            ModelStatus.Unavailable(
                reason = "Could not initialize on-device pose engine: ${e.message ?: "unknown error"}",
                code = "MODEL_INIT_FAILED"
            )
        }
    }

    /**
     * Submits a bitmap frame respecting target FPS and thermal throttling.
     * Returns true if frame was dispatched to MediaPipe.
     */
    fun detectLiveAsync(
        bitmap: Bitmap,
        performanceMode: PerformanceMode,
        nowMs: Long = SystemClock.uptimeMillis()
    ): Boolean {
        val landmarker = liveLandmarker ?: return false
        val effectiveFps = if (isThermallyThrottled) {
            minOf(performanceMode.targetFps, 6)
        } else {
            performanceMode.targetFps
        }
        val minIntervalMs = (1000L / effectiveFps.coerceAtLeast(1))
        if (nowMs - lastFrameSubmitMs < minIntervalMs) {
            return false
        }

        lastFrameSubmitMs = nowMs
        lastStartNanoMs = nowMs
        lastSubmitImageW = bitmap.width
        lastSubmitImageH = bitmap.height

        return runCatching {
            val mpImage = BitmapImageBuilder(bitmap).build()
            landmarker.detectAsync(mpImage, nowMs)
            true
        }.getOrElse { e ->
            onErrorCallback?.invoke(e.message ?: "Unable to analyze frame")
            false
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
            val baseOptions = BaseOptions.builder()
                .setModelAssetPath(AppConfig.POSE_MODEL_ASSET)
                .build()
            val options = PoseLandmarker.PoseLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.IMAGE)
                .setNumPoses(1)
                .setMinPoseDetectionConfidence(0.45f)
                .setMinPosePresenceConfidence(0.45f)
                .build()

            PoseLandmarker.createFromOptions(context, options).use { detector ->
                val mpImage = BitmapImageBuilder(bitmap).build()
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

    @Synchronized
    fun closeLive() {
        runCatching { liveLandmarker?.close() }
        liveLandmarker = null
        onDetectionCallback = null
        onErrorCallback = null
    }
}
