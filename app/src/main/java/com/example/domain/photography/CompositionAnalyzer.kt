package com.example.domain.photography

import com.example.domain.matching.HumanPresenceValidator
import com.example.domain.model.CompositionMetrics
import com.example.domain.model.LandmarkIndices
import com.example.domain.model.PoseLandmark
import kotlin.math.abs

/**
 * Computes real composition feedback for AI Photographer Assistant mode
 * strictly from actual detected landmark positions, sensor horizon roll, and frame luminance.
 */
object CompositionAnalyzer {

    fun analyze(
        landmarks: List<PoseLandmark>?,
        meanLuminance: Float,
        horizonRollDeg: Float,
        minVisibility: Float = HumanPresenceValidator.DEFAULT_MIN_CONFIDENCE
    ): CompositionMetrics {
        val brightnessStatus = when {
            meanLuminance < 48f -> "Very Dark"
            meanLuminance < 82f -> "Low Light"
            meanLuminance > 215f -> "Overexposed"
            meanLuminance > 188f -> "Very Bright"
            else -> "Balanced"
        }
        val isLevel = abs(horizonRollDeg) <= 2.5f

        if (landmarks == null || landmarks.size < 33) {
            val tip = when {
                !isLevel -> levelTip(horizonRollDeg)
                meanLuminance < 65f -> "Lighting is dim — move toward a light source."
                meanLuminance > 215f -> "Highlights look bright — avoid direct glare."
                else -> "Point the camera so your subject fits inside the frame."
            }
            return CompositionMetrics(
                hasSubject = false,
                meanLuminance = meanLuminance,
                brightnessStatus = brightnessStatus,
                horizonRollDeg = horizonRollDeg,
                isHorizonLevel = isLevel,
                primaryTip = tip
            )
        }

        val visible = landmarks.filterIndexed { idx, lm ->
            idx in LandmarkIndices.CORE_FULL && HumanPresenceValidator.effectiveConfidence(lm) >= minVisibility
        }
        if (visible.size < 4) {
            return CompositionMetrics(
                hasSubject = false,
                meanLuminance = meanLuminance,
                brightnessStatus = brightnessStatus,
                horizonRollDeg = horizonRollDeg,
                isHorizonLevel = isLevel,
                primaryTip = "Step back slightly so the full subject is visible."
            )
        }

        val left = visible.minOf { it.x }.coerceIn(0f, 1f)
        val right = visible.maxOf { it.x }.coerceIn(0f, 1f)
        val top = visible.minOf { it.y }.coerceIn(0f, 1f)
        val bottom = visible.maxOf { it.y }.coerceIn(0f, 1f)

        val headY = (landmarks[LandmarkIndices.NOSE].y - 0.06f).coerceAtLeast(0f)
        val headroom = headY
        val centerX = (left + right) * 0.5f
        val horizontalOffset = centerX - 0.5f

        val headCutOff = HumanPresenceValidator.effectiveConfidence(landmarks[LandmarkIndices.NOSE]) >= minVisibility &&
            landmarks[LandmarkIndices.NOSE].y < 0.055f

        val lAnkleConf = HumanPresenceValidator.effectiveConfidence(landmarks[LandmarkIndices.LEFT_ANKLE])
        val rAnkleConf = HumanPresenceValidator.effectiveConfidence(landmarks[LandmarkIndices.RIGHT_ANKLE])
        val feetVisible = lAnkleConf >= minVisibility || rAnkleConf >= minVisibility
        val feetBottom = maxOf(
            if (lAnkleConf >= minVisibility) landmarks[LandmarkIndices.LEFT_ANKLE].y else 0f,
            if (rAnkleConf >= minVisibility) landmarks[LandmarkIndices.RIGHT_ANKLE].y else 0f
        )
        val feetCutOff = feetVisible && feetBottom > 0.945f

        val subjectHeight = (bottom - top).coerceIn(0f, 1f)

        val tip = when {
            !isLevel -> levelTip(horizonRollDeg)
            headCutOff -> "Tilt slightly up — leave a little headroom."
            feetCutOff -> "Avoid cutting off the feet — step back slightly."
            headroom > 0.28f -> "Reduce excessive headroom above the subject."
            subjectHeight < 0.36f -> "Move closer to fill more of the frame."
            left < 0.05f -> "Move the camera slightly left."
            right > 0.95f -> "Move the camera slightly right."
            abs(horizontalOffset) > 0.22f ->
                if (horizontalOffset > 0f) "Pan slightly right to balance framing." else "Pan slightly left to balance framing."
            meanLuminance < 62f -> "Low light detected — face your subject toward light."
            meanLuminance > 215f -> "Scene is very bright — tap to lower exposure."
            else -> "Composition looks balanced — ready to shoot."
        }

        return CompositionMetrics(
            hasSubject = true,
            subjectLeft = left,
            subjectTop = top,
            subjectRight = right,
            subjectBottom = bottom,
            headroomRatio = headroom,
            feetCutOff = feetCutOff,
            headCutOff = headCutOff,
            horizontalOffset = horizontalOffset,
            meanLuminance = meanLuminance,
            brightnessStatus = brightnessStatus,
            horizonRollDeg = horizonRollDeg,
            isHorizonLevel = isLevel,
            primaryTip = tip
        )
    }

    private fun levelTip(rollDeg: Float): String =
        if (rollDeg > 0f) "Level horizon — tilt camera slightly left."
        else "Level horizon — tilt camera slightly right."
}
