package com.example.domain.matching

import com.example.domain.coaching.CoachCue
import com.example.domain.coaching.CueId
import com.example.domain.coaching.CueLocalizer
import com.example.domain.coaching.CueSide
import com.example.domain.model.AlignmentStage
import com.example.domain.model.JointScore
import com.example.domain.model.LandmarkIndices
import com.example.domain.model.PoseDefinition
import com.example.domain.model.PoseFraming
import com.example.domain.model.PoseLandmark
import com.example.domain.model.PoseMatchResult
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Multi-factor single-person Pose Matching Engine.
 *
 * Uses:
 * 1. Per-landmark visibility confidence gating
 * 2. Torso-centered translation invariance & shoulder/torso scale normalization
 * 3. Joint angle comparisons (elbows, shoulders, hips, knees, spine lean, head tilt)
 * 4. Relative limb/keypoint position vectors (wrists relative to shoulders/hips, stance width)
 * 5. Body orientation proxy (facing angle / shoulder twist & depth ratio)
 * 6. Optional/automatic left-right mirroring comparison
 * 7. Weighted joint differences + exponential moving average (EMA) temporal smoothing
 *
 * Evaluates pose alignment geometry ONLY — never body shape or appearance.
 */
class PoseMatcher(
    private val minVisibility: Float = HumanPresenceValidator.DEFAULT_MIN_CONFIDENCE,
    private val emaAlpha: Float = 0.30f,
    private val angleWeight: Float = 0.58f,
    private val relativePosWeight: Float = 0.28f,
    private val orientationWeight: Float = 0.14f
) {
    private var smoothedScore: Float? = null
    private var lastPoseId: String? = null

    fun resetSmoothing() {
        smoothedScore = null
        lastPoseId = null
    }

    fun evaluate(
        detectedRaw: List<PoseLandmark>,
        referencePose: PoseDefinition,
        forceMirror: Boolean = false,
        allowAutoMirror: Boolean = referencePose.isMirroredAllowed,
        lowLight: Boolean = false,
        captureThresholdPercent: Int = 80,
        imageWidth: Int = 0,
        imageHeight: Int = 0
    ): PoseMatchResult {
        if (lastPoseId != referencePose.id) {
            smoothedScore = null
            lastPoseId = referencePose.id
        }

        if (detectedRaw.size < 33 || referencePose.landmarks.size < 33) {
            val cue = CoachCue(CueId.STEP_INTO_FRAME_BODY)
            return PoseMatchResult(
                stage = AlignmentStage.NO_SUBJECT,
                recommendedCorrection = CueLocalizer.format(cue),
                correctionCue = cue,
                lowLightWarning = lowLight
            )
        }

        val required = if (referencePose.framing == PoseFraming.FULL_BODY) {
            LandmarkIndices.CORE_FULL
        } else {
            LandmarkIndices.CORE_UPPER
        }

        val missing = required.filter { HumanPresenceValidator.effectiveConfidence(detectedRaw[it]) < minVisibility }
        val avgConfidence = required.map { HumanPresenceValidator.effectiveConfidence(detectedRaw[it]) }.average().toFloat()

        // Gate inaccurate scores when too many required landmarks are missing or low-confidence.
        val maxAllowedMissing = if (referencePose.framing == PoseFraming.FULL_BODY) 2 else 1
        if (missing.size > maxAllowedMissing || avgConfidence < minVisibility * 0.85f) {
            val hintCue = when {
                lowLight -> CoachCue(CueId.LOW_LIGHT_FACE_SOURCE)
                missing.contains(LandmarkIndices.LEFT_SHOULDER) || missing.contains(LandmarkIndices.RIGHT_SHOULDER) ->
                    CoachCue(CueId.SHOW_BOTH_SHOULDERS)
                missing.contains(LandmarkIndices.LEFT_ANKLE) || missing.contains(LandmarkIndices.RIGHT_ANKLE) ->
                    CoachCue(CueId.STEP_BACK_FULL_BODY)
                missing.contains(LandmarkIndices.LEFT_WRIST) || missing.contains(LandmarkIndices.RIGHT_WRIST) ->
                    CoachCue(CueId.KEEP_HANDS_VISIBLE)
                else -> CoachCue(CueId.STEP_BACK_HOLD_STILL)
            }
            return PoseMatchResult(
                alignmentScore = (smoothedScore ?: 0f) * 0.8f,
                alignmentPercent = ((smoothedScore ?: 0f) * 80f).toInt(),
                stage = AlignmentStage.LOW_CONFIDENCE,
                detectionConfidence = avgConfidence,
                missingLandmarks = missing,
                recommendedCorrection = CueLocalizer.format(hintCue),
                correctionCue = hintCue,
                captureReady = false,
                lowLightWarning = lowLight
            )
        }

        val refNormal = if (forceMirror) {
            CoordMapper.mirrorLandmarksAnatomically(referencePose.landmarks)
        } else {
            referencePose.landmarks
        }

        val isotropicDetected = CoordMapper.toIsotropic(detectedRaw, imageWidth, imageHeight)
        val primary = scoreAgainst(isotropicDetected, refNormal, referencePose.framing, usedMirroring = forceMirror)
        val best = if (!forceMirror && allowAutoMirror) {
            val mirroredRef = CoordMapper.mirrorLandmarksAnatomically(referencePose.landmarks)
            val alt = scoreAgainst(isotropicDetected, mirroredRef, referencePose.framing, usedMirroring = true)
            if (alt.rawScore > primary.rawScore + 0.04f) alt else primary
        } else {
            primary
        }

        val smoothed = smoothedScore?.let { prev ->
            prev + emaAlpha * (best.rawScore - prev)
        } ?: best.rawScore
        smoothedScore = smoothed

        val percent = (smoothed * 100f).toInt().coerceIn(0, 100)
        val stage = when {
            percent >= captureThresholdPercent && missing.isEmpty() -> AlignmentStage.READY_TO_CAPTURE
            percent >= 72 -> AlignmentStage.GOOD_ALIGNMENT
            percent >= 52 -> AlignmentStage.ALMOST_ALIGNED
            else -> AlignmentStage.GETTING_STARTED
        }

        val topCorrectionCue: CoachCue = when {
            lowLight && percent < captureThresholdPercent ->
                CoachCue(CueId.IMPROVE_LIGHTING_TRACKING)
            stage == AlignmentStage.READY_TO_CAPTURE ->
                CoachCue(CueId.HOLD_READY_TO_CAPTURE)
            best.unmatchedJoints.isNotEmpty() ->
                best.unmatchedJoints.first().hintCue ?: CoachCue(CueId.HOLD_STILL)
            missing.isNotEmpty() ->
                CoachCue(CueId.KEEP_WHOLE_POSE_IN_FRAME)
            else -> CoachCue(CueId.HOLD_STILL)
        }

        val topCorrection = if (best.unmatchedJoints.isNotEmpty() &&
            !(lowLight && percent < captureThresholdPercent) &&
            stage != AlignmentStage.READY_TO_CAPTURE
        ) {
            best.unmatchedJoints.first().hint
        } else {
            CueLocalizer.format(topCorrectionCue)
        }

        return PoseMatchResult(
            alignmentScore = smoothed,
            alignmentPercent = percent,
            stage = stage,
            detectionConfidence = avgConfidence,
            matchedJoints = best.matchedJoints,
            unmatchedJoints = best.unmatchedJoints,
            missingLandmarks = missing,
            usedMirroring = best.usedMirroring,
            bodyOrientationScore = best.orientationScore,
            recommendedCorrection = topCorrection,
            correctionCue = topCorrectionCue,
            captureReady = stage == AlignmentStage.READY_TO_CAPTURE && !lowLight,
            lowLightWarning = lowLight
        )
    }

    private data class CandidateScore(
        val rawScore: Float,
        val orientationScore: Float,
        val matchedJoints: List<String>,
        val unmatchedJoints: List<JointScore>,
        val usedMirroring: Boolean
    )

    private fun scoreAgainst(
        detectedRaw: List<PoseLandmark>,
        referenceRaw: List<PoseLandmark>,
        framing: PoseFraming,
        usedMirroring: Boolean
    ): CandidateScore {
        val det = normalizeSkeleton(detectedRaw)
        val ref = normalizeSkeleton(referenceRaw)

        val jointSpecs = mutableListOf(
            AngleSpec("Left Elbow", LandmarkIndices.LEFT_ELBOW, LandmarkIndices.LEFT_SHOULDER, LandmarkIndices.LEFT_ELBOW, LandmarkIndices.LEFT_WRIST, 1.3f, 22f, "Adjust your left elbow angle slightly."),
            AngleSpec("Right Elbow", LandmarkIndices.RIGHT_ELBOW, LandmarkIndices.RIGHT_SHOULDER, LandmarkIndices.RIGHT_ELBOW, LandmarkIndices.RIGHT_WRIST, 1.3f, 22f, "Adjust your right elbow angle slightly."),
            AngleSpec("Left Shoulder", LandmarkIndices.LEFT_SHOULDER, LandmarkIndices.LEFT_HIP, LandmarkIndices.LEFT_SHOULDER, LandmarkIndices.LEFT_ELBOW, 1.4f, 20f, "Raise or lower your left arm to match."),
            AngleSpec("Right Shoulder", LandmarkIndices.RIGHT_SHOULDER, LandmarkIndices.RIGHT_HIP, LandmarkIndices.RIGHT_SHOULDER, LandmarkIndices.RIGHT_ELBOW, 1.4f, 20f, "Raise or lower your right arm to match.")
        )

        if (framing == PoseFraming.FULL_BODY) {
            jointSpecs += listOf(
                AngleSpec("Left Hip", LandmarkIndices.LEFT_HIP, LandmarkIndices.LEFT_SHOULDER, LandmarkIndices.LEFT_HIP, LandmarkIndices.LEFT_KNEE, 1.2f, 20f, "Shift your left leg stance slightly."),
                AngleSpec("Right Hip", LandmarkIndices.RIGHT_HIP, LandmarkIndices.RIGHT_SHOULDER, LandmarkIndices.RIGHT_HIP, LandmarkIndices.RIGHT_KNEE, 1.2f, 20f, "Shift your right leg stance slightly."),
                AngleSpec("Left Knee", LandmarkIndices.LEFT_KNEE, LandmarkIndices.LEFT_HIP, LandmarkIndices.LEFT_KNEE, LandmarkIndices.LEFT_ANKLE, 1.1f, 22f, "Bend or straighten your left knee slightly."),
                AngleSpec("Right Knee", LandmarkIndices.RIGHT_KNEE, LandmarkIndices.RIGHT_HIP, LandmarkIndices.RIGHT_KNEE, LandmarkIndices.RIGHT_ANKLE, 1.1f, 22f, "Bend or straighten your right knee slightly.")
            )
        }

        val matched = mutableListOf<String>()
        val unmatched = mutableListOf<JointScore>()
        var weightedAngleSum = 0f
        var totalAngleWeight = 0f

        for (spec in jointSpecs) {
            val detA = det[spec.a]; val detB = det[spec.b]; val detC = det[spec.c]
            if (HumanPresenceValidator.effectiveConfidence(detA) < minVisibility ||
                HumanPresenceValidator.effectiveConfidence(detB) < minVisibility ||
                HumanPresenceValidator.effectiveConfidence(detC) < minVisibility
            ) {
                continue
            }
            val detAngle = jointAngleDeg(detA, detB, detC)
            val refAngle = jointAngleDeg(ref[spec.a], ref[spec.b], ref[spec.c])
            val error = abs(detAngle - refAngle)
            val score = exp(-((error / 34f) * (error / 34f))).toFloat()

            weightedAngleSum += score * spec.weight
            totalAngleWeight += spec.weight

            val posErr = dist2D(det[spec.targetIndex], ref[spec.targetIndex])
            val isMatched = error <= spec.toleranceDeg && posErr <= 0.45f
            if (isMatched) {
                matched += spec.name
            } else {
                val hintCue = directionAwareHintCue(spec, detAngle, refAngle, det[spec.c], ref[spec.c])
                unmatched += JointScore(
                    name = spec.name,
                    landmarkIndex = spec.targetIndex,
                    angleErrorDeg = error,
                    positionError = posErr,
                    matched = false,
                    hint = CueLocalizer.format(hintCue),
                    hintCue = hintCue
                )
            }
        }

        val angleScore = if (totalAngleWeight > 0f) weightedAngleSum / totalAngleWeight else 0f

        // Relative limb position score (keypoint positions in torso-normalized space).
        val posIndices = if (framing == PoseFraming.FULL_BODY) {
            listOf(
                LandmarkIndices.NOSE,
                LandmarkIndices.LEFT_WRIST, LandmarkIndices.RIGHT_WRIST,
                LandmarkIndices.LEFT_ELBOW, LandmarkIndices.RIGHT_ELBOW,
                LandmarkIndices.LEFT_KNEE, LandmarkIndices.RIGHT_KNEE,
                LandmarkIndices.LEFT_ANKLE, LandmarkIndices.RIGHT_ANKLE
            )
        } else {
            listOf(
                LandmarkIndices.NOSE,
                LandmarkIndices.LEFT_WRIST, LandmarkIndices.RIGHT_WRIST,
                LandmarkIndices.LEFT_ELBOW, LandmarkIndices.RIGHT_ELBOW
            )
        }

        var posSum = 0f
        var posCount = 0
        for (idx in posIndices) {
            if (HumanPresenceValidator.effectiveConfidence(det[idx]) < minVisibility) continue
            val d = dist2D(det[idx], ref[idx])
            posSum += exp(-((d / 0.65f) * (d / 0.65f))).toFloat()
            posCount++
        }
        val relPosScore = if (posCount > 0) posSum / posCount else 0f

        // Body orientation proxy: spine tilt angle + normalized shoulder width ratio (facing vs side-turn).
        val detSpineTilt = spineTiltDeg(det)
        val refSpineTilt = spineTiltDeg(ref)
        val spineErr = abs(detSpineTilt - refSpineTilt)
        val spineScore = exp(-((spineErr / 22f) * (spineErr / 22f))).toFloat()

        val detShouldersToTorso = shoulderToTorsoRatio(det)
        val refShouldersToTorso = shoulderToTorsoRatio(ref)
        val yawProxyErr = abs(detShouldersToTorso - refShouldersToTorso)
        val yawScore = exp(-((yawProxyErr / 0.35f) * (yawProxyErr / 0.35f))).toFloat()

        val orientationScore = spineScore * 0.6f + yawScore * 0.4f

        if (yawProxyErr > 0.25f) {
            val yawCue = if (detShouldersToTorso > refShouldersToTorso) {
                CoachCue(CueId.TURN_SHOULDERS_SIDEWAYS)
            } else {
                CoachCue(CueId.TURN_SHOULDERS_CAMERA)
            }
            unmatched += JointScore(
                name = "Shoulder Angle",
                landmarkIndex = LandmarkIndices.LEFT_SHOULDER,
                angleErrorDeg = yawProxyErr * 90f,
                positionError = yawProxyErr,
                matched = false,
                hint = CueLocalizer.format(yawCue),
                hintCue = yawCue
            )
        }

        val combined = (angleScore * angleWeight + relPosScore * relativePosWeight + orientationScore * orientationWeight)
            .coerceIn(0f, 1f)

        val sortedUnmatched = unmatched.sortedByDescending { it.angleErrorDeg + it.positionError * 30f }

        return CandidateScore(
            rawScore = combined,
            orientationScore = orientationScore,
            matchedJoints = matched,
            unmatchedJoints = sortedUnmatched,
            usedMirroring = usedMirroring
        )
    }

    /**
     * Translates landmarks so the hip midpoint is (0, 0) and scales by torso length
     * (average distance from shoulder midpoint to hip midpoint).
     * Guarantees translation invariance and height/distance scale normalization.
     */
    fun normalizeSkeleton(landmarks: List<PoseLandmark>): List<PoseLandmark> {
        val midHipX = (landmarks[LandmarkIndices.LEFT_HIP].x + landmarks[LandmarkIndices.RIGHT_HIP].x) * 0.5f
        val midHipY = (landmarks[LandmarkIndices.LEFT_HIP].y + landmarks[LandmarkIndices.RIGHT_HIP].y) * 0.5f
        val midShoulderX = (landmarks[LandmarkIndices.LEFT_SHOULDER].x + landmarks[LandmarkIndices.RIGHT_SHOULDER].x) * 0.5f
        val midShoulderY = (landmarks[LandmarkIndices.LEFT_SHOULDER].y + landmarks[LandmarkIndices.RIGHT_SHOULDER].y) * 0.5f

        val torsoLen = max(0.05f, hypot(midShoulderX - midHipX, midShoulderY - midHipY))
        return landmarks.map { lm ->
            PoseLandmark(
                x = (lm.x - midHipX) / torsoLen,
                y = (lm.y - midHipY) / torsoLen,
                z = lm.z / torsoLen,
                visibility = lm.visibility,
                presence = lm.presence
            )
        }
    }

    fun jointAngleDeg(a: PoseLandmark, b: PoseLandmark, c: PoseLandmark): Float {
        val abX = a.x - b.x
        val abY = a.y - b.y
        val cbX = c.x - b.x
        val cbY = c.y - b.y
        val mag = max(1e-5f, hypot(abX, abY) * hypot(cbX, cbY))
        val cos = ((abX * cbX + abY * cbY) / mag).coerceIn(-1f, 1f)
        return (acos(cos.toDouble()) * (180.0 / PI)).toFloat()
    }

    private fun spineTiltDeg(norm: List<PoseLandmark>): Float {
        val sx = (norm[LandmarkIndices.LEFT_SHOULDER].x + norm[LandmarkIndices.RIGHT_SHOULDER].x) * 0.5f
        val sy = (norm[LandmarkIndices.LEFT_SHOULDER].y + norm[LandmarkIndices.RIGHT_SHOULDER].y) * 0.5f
        val dx = sx
        val dy = -sy // upward vector
        val mag = max(1e-5f, hypot(dx, dy))
        val cos = (dy / mag).coerceIn(-1f, 1f)
        val angle = (acos(cos.toDouble()) * (180.0 / PI)).toFloat()
        return if (dx < 0f) -angle else angle
    }

    private fun shoulderToTorsoRatio(norm: List<PoseLandmark>): Float {
        return dist2D(norm[LandmarkIndices.LEFT_SHOULDER], norm[LandmarkIndices.RIGHT_SHOULDER])
            .coerceIn(0.1f, 2.0f)
    }

    private fun dist2D(a: PoseLandmark, b: PoseLandmark): Float = hypot(a.x - b.x, a.y - b.y)

    private fun directionAwareHintCue(
        spec: AngleSpec,
        detAngle: Float,
        refAngle: Float,
        detTip: PoseLandmark,
        refTip: PoseLandmark
    ): CoachCue {
        val side = if (spec.name.startsWith("Left")) CueSide.LEFT else CueSide.RIGHT
        return when {
            spec.name.contains("Elbow") ->
                CoachCue(if (detAngle > refAngle) CueId.BEND_ELBOW else CueId.STRAIGHTEN_ELBOW, side = side)
            spec.name.contains("Shoulder") ->
                CoachCue(if (detTip.y > refTip.y) CueId.RAISE_HAND else CueId.LOWER_HAND, side = side)
            spec.name.contains("Knee") ->
                CoachCue(if (detAngle > refAngle) CueId.BEND_KNEE else CueId.STRAIGHTEN_KNEE, side = side)
            spec.name.contains("Hip") ->
                CoachCue(if (abs(detTip.x) < abs(refTip.x)) CueId.STEP_LEG_OUTWARD else CueId.BRING_LEG_CLOSER, side = side)
            else -> CoachCue(CueId.HOLD_STILL, side = side)
        }
    }

    private data class AngleSpec(
        val name: String,
        val targetIndex: Int,
        val a: Int,
        val b: Int,
        val c: Int,
        val weight: Float,
        val toleranceDeg: Float,
        val defaultHint: String
    )
}
