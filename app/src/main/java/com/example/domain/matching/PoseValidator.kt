package com.example.domain.matching

import com.example.domain.model.LandmarkIndices
import com.example.domain.model.PoseDefinition
import com.example.domain.model.PoseFraming
import com.example.domain.model.PoseLandmark
import kotlin.math.hypot

data class PoseValidationResult(
    val isValid: Boolean,
    val errors: List<String>
)

/**
 * Pure-Kotlin geometry validator for both starter poses and user-imported custom poses.
 * Prevents NaN coordinates, inverted anatomy, collapsed skeletons, or duplicate starter definitions.
 */
object PoseValidator {

    fun validateLandmarks(
        landmarks: List<PoseLandmark>,
        framing: PoseFraming = PoseFraming.FULL_BODY
    ): PoseValidationResult {
        val errors = mutableListOf<String>()
        if (landmarks.size < 33) {
            return PoseValidationResult(false, listOf("Expected 33 MediaPipe landmarks, found ${landmarks.size}"))
        }

        val required = if (framing == PoseFraming.FULL_BODY) LandmarkIndices.CORE_FULL else LandmarkIndices.CORE_UPPER
        required.forEach { idx ->
            val lm = landmarks[idx]
            if (!lm.x.isFinite() || !lm.y.isFinite() || !lm.z.isFinite() || !lm.visibility.isFinite()) {
                errors += "Landmark $idx contains non-finite coordinates"
            } else if (lm.x < -0.25f || lm.x > 1.25f || lm.y < -0.25f || lm.y > 1.25f) {
                errors += "Landmark $idx out of safe normalized bounds (${lm.x}, ${lm.y})"
            }
        }
        if (errors.isNotEmpty()) return PoseValidationResult(false, errors)

        val lShoulder = landmarks[LandmarkIndices.LEFT_SHOULDER]
        val rShoulder = landmarks[LandmarkIndices.RIGHT_SHOULDER]
        val lHip = landmarks[LandmarkIndices.LEFT_HIP]
        val rHip = landmarks[LandmarkIndices.RIGHT_HIP]
        val nose = landmarks[LandmarkIndices.NOSE]

        val midShoulderY = (lShoulder.y + rShoulder.y) * 0.5f
        val midHipY = (lHip.y + rHip.y) * 0.5f
        val shoulderWidth = dist(lShoulder, rShoulder)
        val torsoHeight = midHipY - midShoulderY

        if (shoulderWidth < 0.03f) {
            errors += "Shoulder span too narrow ($shoulderWidth)"
        }
        if (torsoHeight < 0.06f) {
            errors += "Torso height inverted or collapsed ($torsoHeight)"
        }
        if (nose.y > midHipY) {
            errors += "Head landmark lies below hips"
        }

        if (framing == PoseFraming.FULL_BODY) {
            val lKnee = landmarks[LandmarkIndices.LEFT_KNEE]
            val rKnee = landmarks[LandmarkIndices.RIGHT_KNEE]
            val lAnkle = landmarks[LandmarkIndices.LEFT_ANKLE]
            val rAnkle = landmarks[LandmarkIndices.RIGHT_ANKLE]

            if (lAnkle.y <= midShoulderY || rAnkle.y <= midShoulderY) {
                errors += "Ankles must be below shoulders"
            }
            val leftUpperLeg = dist(lHip, lKnee)
            val leftLowerLeg = dist(lKnee, lAnkle)
            val rightUpperLeg = dist(rHip, rKnee)
            val rightLowerLeg = dist(rKnee, rAnkle)

            if (leftUpperLeg < 0.03f || leftLowerLeg < 0.03f || rightUpperLeg < 0.03f || rightLowerLeg < 0.03f) {
                errors += "Collapsed leg segment detected"
            }
        }

        return PoseValidationResult(errors.isEmpty(), errors)
    }

    fun validatePose(pose: PoseDefinition): PoseValidationResult {
        val base = validateLandmarks(pose.landmarks, pose.framing)
        val errors = base.errors.toMutableList()
        if (pose.id.isBlank()) errors += "Pose ID cannot be blank"
        if (pose.name.isBlank()) errors += "Pose name cannot be blank"
        if (pose.steps.size < 2) errors += "Pose '${pose.name}' needs at least 2 tutorial steps"
        if (pose.environments.isEmpty()) errors += "Pose '${pose.name}' needs at least 1 environment tag"
        return PoseValidationResult(errors.isEmpty(), errors)
    }

    fun validateCollection(poses: List<PoseDefinition>): List<String> {
        val issues = mutableListOf<String>()
        val ids = mutableSetOf<String>()
        poses.forEach { pose ->
            if (!ids.add(pose.id)) {
                issues += "Duplicate pose ID: ${pose.id}"
            }
            val res = validatePose(pose)
            if (!res.isValid) {
                issues += "${pose.id}: ${res.errors.joinToString("; ")}"
            }
        }
        return issues
    }

    /**
     * Infers whether an imported pose represents a full-body or upper-body shot
     * based on knee and ankle landmark confidence.
     */
    fun inferFraming(
        landmarks: List<PoseLandmark>,
        minConfidence: Float = HumanPresenceValidator.DEFAULT_MIN_CONFIDENCE
    ): PoseFraming {
        if (landmarks.size < 33) return PoseFraming.UPPER_BODY
        val legIndices = intArrayOf(
            LandmarkIndices.LEFT_KNEE,
            LandmarkIndices.RIGHT_KNEE,
            LandmarkIndices.LEFT_ANKLE,
            LandmarkIndices.RIGHT_ANKLE
        )
        val visibleLegs = legIndices.count { idx ->
            HumanPresenceValidator.effectiveConfidence(landmarks[idx]) >= minConfidence
        }
        return if (visibleLegs >= 3) PoseFraming.FULL_BODY else PoseFraming.UPPER_BODY
    }

    private fun dist(a: PoseLandmark, b: PoseLandmark): Float = hypot(a.x - b.x, a.y - b.y)
}
