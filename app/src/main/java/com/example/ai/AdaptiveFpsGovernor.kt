package com.example.ai

import com.example.domain.model.PerformanceMode

data class AdaptiveSnapshot(
    val effectiveFps: Int,
    val isLiteSpeedActive: Boolean,
    val avgInferenceMs: Float,
    val recommendedMaxDim: Int
)

/**
 * Pure-Kotlin adaptive frame-rate governor for budget Android phones.
 *
 * Uses a rolling window of real MediaPipe inference durations alongside device thermal state
 * and user PerformanceMode to keep preview rendering responsive without stalling CPU/memory.
 * Steps down quickly under sustained load and waits for a cooldown before stepping back up.
 */
class AdaptiveFpsGovernor(
    private val windowSize: Int = DEFAULT_WINDOW_SIZE
) {
    private val samples = LongArray(windowSize.coerceAtLeast(3))
    private var sampleCount = 0
    private var writeIndex = 0
    private var lastStepUpMs = 0L
    private var throttledFpsCap: Int? = null

    @Synchronized
    fun reset() {
        sampleCount = 0
        writeIndex = 0
        lastStepUpMs = 0L
        throttledFpsCap = null
    }

    @Synchronized
    fun recordInference(inferenceMs: Long, nowMs: Long = 0L) {
        val clamped = inferenceMs.coerceIn(1L, MAX_SAMPLE_MS)
        samples[writeIndex] = clamped
        writeIndex = (writeIndex + 1) % samples.size
        if (sampleCount < samples.size) sampleCount++
        if (lastStepUpMs == 0L && nowMs > 0L) {
            lastStepUpMs = nowMs
        }
    }

    @Synchronized
    fun averageInferenceMs(): Float {
        if (sampleCount == 0) return 0f
        var sum = 0L
        for (i in 0 until sampleCount) {
            sum += samples[i]
        }
        return sum.toFloat() / sampleCount.toFloat()
    }

    @Synchronized
    fun evaluate(
        performanceMode: PerformanceMode,
        thermalLevel: ThermalLevel,
        maxPoses: Int = 1,
        adaptiveEnabled: Boolean = true,
        liteResolutionRequested: Boolean = false,
        nowMs: Long = 0L
    ): AdaptiveSnapshot {
        val baseFps = FrameGate.effectiveFps(performanceMode, thermalLevel, maxPoses)
        val avgMs = averageInferenceMs()

        if (!adaptiveEnabled) {
            throttledFpsCap = null
            val useLite = liteResolutionRequested || performanceMode == PerformanceMode.BATTERY_SAVER
            return AdaptiveSnapshot(
                effectiveFps = baseFps,
                isLiteSpeedActive = useLite,
                avgInferenceMs = avgMs,
                recommendedMaxDim = if (useLite) LITE_ANALYSIS_DIM else STANDARD_ANALYSIS_DIM
            )
        }

        // Sustainable ceiling leaving ~45% CPU headroom for preview, Compose UI, and GC.
        val sustainableFps = if (sampleCount >= MIN_SAMPLES_TO_ADAPT && avgMs > 0f) {
            (CPU_BUDGET_MS_PER_SEC / avgMs).toInt().coerceIn(MIN_ADAPTIVE_FPS, baseFps)
        } else {
            baseFps
        }

        val currentCap = throttledFpsCap
        val nextCap = when {
            sampleCount < MIN_SAMPLES_TO_ADAPT -> null
            sustainableFps < (currentCap ?: baseFps) -> {
                // Step down immediately when device is falling behind.
                if (nowMs > 0L) lastStepUpMs = nowMs
                sustainableFps.takeIf { it < baseFps }
            }
            currentCap != null && sustainableFps > currentCap -> {
                // Step up only after sustained headroom and cooldown to prevent oscillation.
                val headroomReady = avgMs <= (CPU_BUDGET_MS_PER_SEC / (currentCap + 1)) * STEP_UP_HEADROOM_RATIO
                val cooldownElapsed = nowMs <= 0L || (nowMs - lastStepUpMs) >= STEP_UP_COOLDOWN_MS
                if (headroomReady && cooldownElapsed) {
                    if (nowMs > 0L) lastStepUpMs = nowMs
                    val bumped = minOf(baseFps, currentCap + STEP_UP_INCREMENT_FPS)
                    bumped.takeIf { it < baseFps }
                } else {
                    currentCap.coerceAtMost(baseFps)
                }
            }
            currentCap != null && currentCap >= baseFps -> null
            else -> currentCap
        }
        throttledFpsCap = nextCap

        val effectiveFps = nextCap ?: baseFps
        val steppedDownByInference = nextCap != null && nextCap < baseFps
        val useLite = liteResolutionRequested ||
            performanceMode == PerformanceMode.BATTERY_SAVER ||
            steppedDownByInference ||
            thermalLevel != ThermalLevel.NORMAL

        return AdaptiveSnapshot(
            effectiveFps = effectiveFps,
            isLiteSpeedActive = steppedDownByInference || liteResolutionRequested,
            avgInferenceMs = avgMs,
            recommendedMaxDim = if (useLite) LITE_ANALYSIS_DIM else STANDARD_ANALYSIS_DIM
        )
    }

    companion object {
        const val DEFAULT_WINDOW_SIZE = 8
        const val MIN_SAMPLES_TO_ADAPT = 3
        const val MIN_ADAPTIVE_FPS = 4
        const val STEP_UP_INCREMENT_FPS = 2
        const val STEP_UP_COOLDOWN_MS = 4000L
        const val CPU_BUDGET_MS_PER_SEC = 550f
        const val STEP_UP_HEADROOM_RATIO = 0.85f
        const val MAX_SAMPLE_MS = 2500L
        const val STANDARD_ANALYSIS_DIM = 480
        const val LITE_ANALYSIS_DIM = 320
    }
}

/**
 * Pure-Kotlin ownership tracker for reusable analysis bitmap slots.
 * Guarantees that a slot currently leased to native MediaPipe inference is never
 * overwritten by a subsequent camera frame and is only retired once released.
 */
class BitmapSlotTracker(private val capacity: Int = 2) {
    private val inUse = BooleanArray(capacity.coerceAtLeast(1))
    private val retirePending = BooleanArray(capacity.coerceAtLeast(1))

    init {
        require(capacity >= 1) { "Slot capacity must be at least 1." }
    }

    /**
     * Leases a free slot index, or returns -1 if every slot is still in flight.
     */
    @Synchronized
    fun acquire(): Int {
        for (i in inUse.indices) {
            if (!inUse[i] && !retirePending[i]) {
                inUse[i] = true
                return i
            }
        }
        return -1
    }

    /**
     * Releases a leased slot back to the pool.
     * Returns true if the caller should now recycle the underlying bitmap (retirement was requested while in flight).
     */
    @Synchronized
    fun release(slotIndex: Int): Boolean {
        if (slotIndex !in inUse.indices) return false
        inUse[slotIndex] = false
        if (retirePending[slotIndex]) {
            retirePending[slotIndex] = false
            return true
        }
        return false
    }

    @Synchronized
    fun isSlotInUse(slotIndex: Int): Boolean =
        slotIndex in inUse.indices && inUse[slotIndex]

    @Synchronized
    fun inUseCount(): Int = inUse.count { it }

    /**
     * Marks all slots for retirement. Returns slot indices that are idle and safe to recycle immediately;
     * busy slots will return true from release() once MediaPipe completes reading them.
     */
    @Synchronized
    fun requestRetireAll(): List<Int> {
        val recycleNow = mutableListOf<Int>()
        for (i in inUse.indices) {
            if (inUse[i]) {
                retirePending[i] = true
            } else {
                retirePending[i] = false
                recycleNow.add(i)
            }
        }
        return recycleNow
    }
}
