package com.example.domain.photography

import com.example.domain.camera.AspectRatioCropper
import com.example.domain.camera.NormalizedCropRect
import com.example.domain.coaching.CoachCue
import com.example.domain.coaching.CueId
import com.example.domain.coaching.CueLocalizer
import com.example.domain.coaching.CueSide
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
        minVisibility: Float = HumanPresenceValidator.DEFAULT_MIN_CONFIDENCE,
        isFrontCamera: Boolean = false,
        cropRect: NormalizedCropRect = NormalizedCropRect.FULL,
        localeTag: String = CueLocalizer.DEFAULT_LOCALE_TAG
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
            val tipCue = when {
                !isLevel -> levelTipCue(horizonRollDeg)
                meanLuminance < 65f -> CoachCue(CueId.COMP_DIM_LIGHT)
                meanLuminance > 215f -> CoachCue(CueId.COMP_BRIGHT_HIGHLIGHTS)
                else -> CoachCue(CueId.COMP_POINT_AT_SUBJECT)
            }
            return CompositionMetrics(
                hasSubject = false,
                meanLuminance = meanLuminance,
                brightnessStatus = brightnessStatus,
                horizonRollDeg = horizonRollDeg,
                isHorizonLevel = isLevel,
                primaryTip = CueLocalizer.format(tipCue, localeTag),
                primaryTipCue = tipCue
            )
        }

        val visible = landmarks.filterIndexed { idx, lm ->
            idx in LandmarkIndices.CORE_FULL && HumanPresenceValidator.effectiveConfidence(lm) >= minVisibility
        }
        if (visible.size < 4) {
            val cue = CoachCue(CueId.COMP_STEP_BACK_SUBJECT)
            return CompositionMetrics(
                hasSubject = false,
                meanLuminance = meanLuminance,
                brightnessStatus = brightnessStatus,
                horizonRollDeg = horizonRollDeg,
                isHorizonLevel = isLevel,
                primaryTip = CueLocalizer.format(cue, localeTag),
                primaryTipCue = cue
            )
        }

        val rawLeft = visible.minOf { it.x }.coerceIn(0f, 1f)
        val rawRight = visible.maxOf { it.x }.coerceIn(0f, 1f)
        val top = visible.minOf { it.y }.coerceIn(0f, 1f)
        val bottom = visible.maxOf { it.y }.coerceIn(0f, 1f)

        // Remap horizontal bounds into display-space (mirrored for front camera)
        // and then into crop-relative [0..1] space so warnings match the final saved photo.
        val cropLeft = cropRect.left
        val cropRight = cropRect.right
        val cropTop = cropRect.top
        val cropBottom = cropRect.bottom

        val rawDisplayLeft = if (isFrontCamera) 1f - rawRight else rawLeft
        val rawDisplayRight = if (isFrontCamera) 1f - rawLeft else rawRight

        val relLeft = AspectRatioCropper.toCropRelative(rawDisplayLeft, cropLeft, cropRight)
        val relRight = AspectRatioCropper.toCropRelative(rawDisplayRight, cropLeft, cropRight)
        val relTop = AspectRatioCropper.toCropRelative(top, cropTop, cropBottom)
        val relBottom = AspectRatioCropper.toCropRelative(bottom, cropTop, cropBottom)

        val nose = landmarks[LandmarkIndices.NOSE]
        val noseVisible = HumanPresenceValidator.effectiveConfidence(nose) >= minVisibility
        val relNoseY = AspectRatioCropper.toCropRelative(nose.y, cropTop, cropBottom)
        val headroom = if (noseVisible) {
            (relNoseY - 0.06f).coerceAtLeast(0f)
        } else {
            relTop.coerceAtLeast(0f)
        }
        val centerX = (relLeft + relRight) * 0.5f
        val horizontalOffset = (centerX - 0.5f).coerceIn(-0.5f, 0.5f)

        val headCutOff = noseVisible && relNoseY < 0.055f

        val lAnkleConf = HumanPresenceValidator.effectiveConfidence(landmarks[LandmarkIndices.LEFT_ANKLE])
        val rAnkleConf = HumanPresenceValidator.effectiveConfidence(landmarks[LandmarkIndices.RIGHT_ANKLE])
        val feetVisible = lAnkleConf >= minVisibility || rAnkleConf >= minVisibility
        val feetBottom = maxOf(
            if (lAnkleConf >= minVisibility) landmarks[LandmarkIndices.LEFT_ANKLE].y else 0f,
            if (rAnkleConf >= minVisibility) landmarks[LandmarkIndices.RIGHT_ANKLE].y else 0f
        )
        val relFeetBottom = AspectRatioCropper.toCropRelative(feetBottom, cropTop, cropBottom)
        val feetCutOff = feetVisible && relFeetBottom > 0.945f

        val subjectHeight = (relBottom - relTop).coerceIn(0f, 1.5f)

        val tipCue = when {
            !isLevel -> levelTipCue(horizonRollDeg)
            headCutOff -> CoachCue(CueId.COMP_TILT_UP_HEADROOM)
            feetCutOff -> CoachCue(CueId.COMP_FEET_CUT_OFF)
            noseVisible && headroom > 0.28f -> CoachCue(CueId.COMP_EXCESSIVE_HEADROOM)
            subjectHeight < 0.36f -> CoachCue(CueId.COMP_MOVE_CLOSER)
            relLeft < 0.05f -> if (isFrontCamera) CoachCue(CueId.COMP_SHIFT_IN_FRAME, CueSide.RIGHT) else CoachCue(CueId.COMP_MOVE_CAMERA, CueSide.LEFT)
            relRight > 0.95f -> if (isFrontCamera) CoachCue(CueId.COMP_SHIFT_IN_FRAME, CueSide.LEFT) else CoachCue(CueId.COMP_MOVE_CAMERA, CueSide.RIGHT)
            abs(horizontalOffset) > 0.22f -> when {
                isFrontCamera && horizontalOffset > 0f -> CoachCue(CueId.COMP_STEP_BALANCE, CueSide.LEFT)
                isFrontCamera -> CoachCue(CueId.COMP_STEP_BALANCE, CueSide.RIGHT)
                horizontalOffset > 0f -> CoachCue(CueId.COMP_PAN_BALANCE, CueSide.RIGHT)
                else -> CoachCue(CueId.COMP_PAN_BALANCE, CueSide.LEFT)
            }
            meanLuminance < 62f -> CoachCue(CueId.COMP_LOW_LIGHT_FACE)
            meanLuminance > 215f -> CoachCue(CueId.COMP_VERY_BRIGHT_EXPOSURE)
            else -> CoachCue(CueId.COMP_BALANCED_READY)
        }

        // Keep subjectLeft/Top/Right/Bottom in full-frame coordinates so FIT_CENTER overlay aligns accurately.
        return CompositionMetrics(
            hasSubject = true,
            subjectLeft = rawLeft,
            subjectTop = top,
            subjectRight = rawRight,
            subjectBottom = bottom,
            headroomRatio = headroom,
            feetCutOff = feetCutOff,
            headCutOff = headCutOff,
            horizontalOffset = horizontalOffset,
            meanLuminance = meanLuminance,
            brightnessStatus = brightnessStatus,
            horizonRollDeg = horizonRollDeg,
            isHorizonLevel = isLevel,
            primaryTip = CueLocalizer.format(tipCue, localeTag),
            primaryTipCue = tipCue
        )
    }

    private fun levelTipCue(rollDeg: Float): CoachCue =
        CoachCue(CueId.COMP_LEVEL_HORIZON, if (rollDeg > 0f) CueSide.LEFT else CueSide.RIGHT)
}
