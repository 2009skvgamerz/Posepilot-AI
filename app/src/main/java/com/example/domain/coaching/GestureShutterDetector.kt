package com.example.domain.coaching

import com.example.domain.matching.HumanPresenceValidator
import com.example.domain.model.LandmarkIndices
import com.example.domain.model.PoseLandmark

/**
 * Pure-Kotlin state machine for hands-free raised-hand shutter triggering.
 *
 * Uses the already-running Pose Landmarker landmarks (wrist above eye level)
 * measured strictly by elapsed time so it behaves reliably across 6–24 FPS modes.
 */
class GestureShutterDetector(
    private val holdDurationMs: Long = DEFAULT_HOLD_DURATION_MS,
    private val postCaptureCooldownMs: Long = DEFAULT_COOLDOWN_MS
) {
    private var holdStartMs: Long? = null
    private var lastTriggerMs: Long = -postCaptureCooldownMs
    private var waitForHandLowered: Boolean = false

    data class TickResult(
        val progress: Float,
        val remainingSeconds: Float,
        val shouldTrigger: Boolean,
        val isHolding: Boolean,
        val isCoolingDown: Boolean,
        val disabledByPose: Boolean
    )

    fun reset() {
        holdStartMs = null
        waitForHandLowered = false
    }

    fun cancel() {
        holdStartMs = null
        waitForHandLowered = true
    }

    fun onCaptureTriggered(nowMs: Long) {
        holdStartMs = null
        lastTriggerMs = nowMs
        waitForHandLowered = true
    }

    fun tick(
        enabled: Boolean,
        poseConflict: Boolean,
        isBusy: Boolean,
        landmarks: List<PoseLandmark>?,
        nowMs: Long,
        minVisibility: Float = HumanPresenceValidator.DEFAULT_MIN_CONFIDENCE
    ): TickResult {
        if (!enabled) {
            holdStartMs = null
            waitForHandLowered = false
            return TickResult(0f, 0f, shouldTrigger = false, isHolding = false, isCoolingDown = false, disabledByPose = false)
        }

        if (poseConflict) {
            holdStartMs = null
            return TickResult(0f, 0f, shouldTrigger = false, isHolding = false, isCoolingDown = false, disabledByPose = true)
        }

        if (isBusy) {
            holdStartMs = null
            return TickResult(0f, 0f, shouldTrigger = false, isHolding = false, isCoolingDown = false, disabledByPose = false)
        }

        val coolingDown = (nowMs - lastTriggerMs) < postCaptureCooldownMs
        val raised = landmarks != null && hasRaisedWrist(landmarks, minVisibility)

        if (!raised) {
            holdStartMs = null
            waitForHandLowered = false
            return TickResult(0f, 0f, shouldTrigger = false, isHolding = false, isCoolingDown = coolingDown, disabledByPose = false)
        }

        if (coolingDown || waitForHandLowered) {
            holdStartMs = null
            return TickResult(0f, 0f, shouldTrigger = false, isHolding = false, isCoolingDown = coolingDown, disabledByPose = false)
        }

        val start = holdStartMs ?: nowMs.also { holdStartMs = it }
        val elapsed = (nowMs - start).coerceAtLeast(0L)
        val duration = holdDurationMs.coerceAtLeast(300L)
        val progress = (elapsed.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        val remaining = ((duration - elapsed).coerceAtLeast(0L) / 1000f)

        return if (elapsed >= duration) {
            holdStartMs = null
            lastTriggerMs = nowMs
            waitForHandLowered = true
            TickResult(
                progress = 1f,
                remainingSeconds = 0f,
                shouldTrigger = true,
                isHolding = false,
                isCoolingDown = true,
                disabledByPose = false
            )
        } else {
            TickResult(
                progress = progress,
                remainingSeconds = remaining,
                shouldTrigger = false,
                isHolding = true,
                isCoolingDown = false,
                disabledByPose = false
            )
        }
    }

    companion object {
        const val DEFAULT_HOLD_DURATION_MS = 1500L
        const val DEFAULT_COOLDOWN_MS = 3000L

        /**
         * Determines whether a reference pose itself asks the subject to hold a wrist
         * above eye level, based strictly on landmark geometry so custom poses are covered too.
         */
        fun isRaisedWristPose(
            referenceLandmarks: List<PoseLandmark>?,
            minVisibility: Float = HumanPresenceValidator.DEFAULT_MIN_CONFIDENCE
        ): Boolean {
            if (referenceLandmarks == null) return false
            return hasRaisedWrist(referenceLandmarks, minVisibility)
        }

        /**
         * Returns true when either wrist is confidently detected above the subject's eye line.
         * Image Y increases downward, so "above" means wrist.y < eyeLineY.
         */
        fun hasRaisedWrist(
            landmarks: List<PoseLandmark>,
            minVisibility: Float = HumanPresenceValidator.DEFAULT_MIN_CONFIDENCE
        ): Boolean {
            if (landmarks.size < 33) return false
            val eyeLineY = computeEyeLineY(landmarks, minVisibility) ?: return false

            val leftWrist = landmarks[LandmarkIndices.LEFT_WRIST]
            val rightWrist = landmarks[LandmarkIndices.RIGHT_WRIST]

            val leftRaised = HumanPresenceValidator.effectiveConfidence(leftWrist) >= minVisibility &&
                leftWrist.y < eyeLineY
            val rightRaised = HumanPresenceValidator.effectiveConfidence(rightWrist) >= minVisibility &&
                rightWrist.y < eyeLineY

            return leftRaised || rightRaised
        }

        private fun computeEyeLineY(landmarks: List<PoseLandmark>, minVisibility: Float): Float? {
            val lEye = landmarks[LandmarkIndices.LEFT_EYE]
            val rEye = landmarks[LandmarkIndices.RIGHT_EYE]
            val lEyeOk = HumanPresenceValidator.effectiveConfidence(lEye) >= minVisibility
            val rEyeOk = HumanPresenceValidator.effectiveConfidence(rEye) >= minVisibility
            return when {
                lEyeOk && rEyeOk -> (lEye.y + rEye.y) * 0.5f
                lEyeOk -> lEye.y
                rEyeOk -> rEye.y
                else -> {
                    val nose = landmarks[LandmarkIndices.NOSE]
                    if (HumanPresenceValidator.effectiveConfidence(nose) >= minVisibility) nose.y else null
                }
            }
        }
    }
}
