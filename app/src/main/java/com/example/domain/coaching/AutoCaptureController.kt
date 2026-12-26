package com.example.domain.coaching

/**
 * Pure-Kotlin state machine governing hands-free automatic photo capture.
 * Arms only while subject remains capture-ready for [stabilityDurationMs],
 * cancels immediately if alignment drops, and locks out duplicate shots after trigger.
 */
class AutoCaptureController(
    private val postCaptureCooldownMs: Long = 3500L
) {
    private var readySinceMs: Long? = null
    private var lastCaptureMs: Long = -postCaptureCooldownMs
    private var manuallyCancelled: Boolean = false

    data class TickResult(
        val progress: Float,
        val remainingSeconds: Float,
        val shouldCapture: Boolean,
        val isArmed: Boolean
    )

    fun cancel() {
        readySinceMs = null
        manuallyCancelled = true
    }

    fun reset() {
        readySinceMs = null
        manuallyCancelled = false
    }

    fun onManualCapture(nowMs: Long) {
        readySinceMs = null
        lastCaptureMs = nowMs
    }

    fun tick(
        enabled: Boolean,
        captureReady: Boolean,
        stabilityDurationMs: Long,
        nowMs: Long
    ): TickResult {
        if (!enabled) {
            readySinceMs = null
            manuallyCancelled = false
            return TickResult(0f, 0f, false, false)
        }

        if (nowMs - lastCaptureMs < postCaptureCooldownMs) {
            readySinceMs = null
            return TickResult(0f, 0f, false, false)
        }

        if (!captureReady) {
            readySinceMs = null
            manuallyCancelled = false
            return TickResult(0f, 0f, false, false)
        }

        if (manuallyCancelled) {
            return TickResult(0f, 0f, false, false)
        }

        val start = readySinceMs ?: nowMs.also { readySinceMs = it }
        val elapsed = (nowMs - start).coerceAtLeast(0L)
        val duration = stabilityDurationMs.coerceAtLeast(500L)
        val progress = (elapsed.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        val remaining = ((duration - elapsed).coerceAtLeast(0L) / 1000f)

        return if (elapsed >= duration) {
            readySinceMs = null
            lastCaptureMs = nowMs
            TickResult(1f, 0f, shouldCapture = true, isArmed = false)
        } else {
            TickResult(progress, remaining, shouldCapture = false, isArmed = true)
        }
    }
}
