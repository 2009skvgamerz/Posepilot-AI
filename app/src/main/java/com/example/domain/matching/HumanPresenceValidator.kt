package com.example.domain.matching

import com.example.domain.model.LandmarkIndices
import com.example.domain.model.PoseLandmark
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Result of validating a single detected skeleton as a plausible human figure.
 */
data class HumanValidationResult(
    val isValid: Boolean,
    val confidence: Float = 0f,
    val reason: String? = null
)

/**
 * Pure-Kotlin human-presence and anatomical plausibility validator applied to live MediaPipe
 * detections before any skeleton rendering, pose scoring, voice coaching, or auto-capture.
 *
 * Rejects common BlazePose false positives on blankets, furniture, books, papers, and frame-edge
 * clutter while preserving support for:
 * - Upper-body / waist-up / seated partial framing (hips & legs optional)
 * - Rear-view poses (face optional when torso + limbs are clear)
 * - Dynamic / tilted / angled poses
 * - Multi-person frames (each candidate pose validated independently)
 */
object HumanPresenceValidator {
    const val NO_PERSON_MESSAGE = "No person detected"
    const val DEFAULT_MIN_CONFIDENCE = 0.55f
    const val DEFAULT_MIN_MEAN_CONFIDENCE = 0.62f
    const val DEFAULT_CONFIRM_FRAMES = 3

    private val FACE_SECONDARY_INDICES = intArrayOf(
        LandmarkIndices.LEFT_EYE,
        LandmarkIndices.RIGHT_EYE,
        LandmarkIndices.LEFT_EAR,
        LandmarkIndices.RIGHT_EAR
    )

    private val ARM_SEGMENTS = arrayOf(
        LandmarkIndices.LEFT_SHOULDER to LandmarkIndices.LEFT_ELBOW,
        LandmarkIndices.LEFT_ELBOW to LandmarkIndices.LEFT_WRIST,
        LandmarkIndices.RIGHT_SHOULDER to LandmarkIndices.RIGHT_ELBOW,
        LandmarkIndices.RIGHT_ELBOW to LandmarkIndices.RIGHT_WRIST
    )

    private val LEG_SEGMENTS = arrayOf(
        LandmarkIndices.LEFT_HIP to LandmarkIndices.LEFT_KNEE,
        LandmarkIndices.LEFT_KNEE to LandmarkIndices.LEFT_ANKLE,
        LandmarkIndices.RIGHT_HIP to LandmarkIndices.RIGHT_KNEE,
        LandmarkIndices.RIGHT_KNEE to LandmarkIndices.RIGHT_ANKLE
    )

    private val EXTREMITY_INDICES = intArrayOf(
        LandmarkIndices.LEFT_ELBOW,
        LandmarkIndices.RIGHT_ELBOW,
        LandmarkIndices.LEFT_WRIST,
        LandmarkIndices.RIGHT_WRIST,
        LandmarkIndices.LEFT_KNEE,
        LandmarkIndices.RIGHT_KNEE
    )

    /**
     * Combines MediaPipe's landmark visibility and presence scores conservatively.
     * Non-finite values always map to 0f.
     */
    fun effectiveConfidence(landmark: PoseLandmark): Float {
        if (!landmark.visibility.isFinite() || !landmark.presence.isFinite()) return 0f
        return min(landmark.visibility, landmark.presence).coerceIn(0f, 1f)
    }

    fun isLandmarkUsable(
        landmark: PoseLandmark,
        minConfidence: Float = DEFAULT_MIN_CONFIDENCE
    ): Boolean {
        if (!landmark.x.isFinite() || !landmark.y.isFinite() || !landmark.z.isFinite()) return false
        if (effectiveConfidence(landmark) < minConfidence) return false
        return landmark.x in -0.18f..1.18f && landmark.y in -0.18f..1.18f
    }

    fun validate(
        landmarks: List<PoseLandmark>,
        minConfidence: Float = DEFAULT_MIN_CONFIDENCE,
        minMeanConfidence: Float = DEFAULT_MIN_MEAN_CONFIDENCE
    ): HumanValidationResult {
        if (landmarks.size < 33) {
            return HumanValidationResult(false, reason = "Insufficient landmarks (${landmarks.size})")
        }

        // Reject any NaN/Infinity inside core body landmarks immediately.
        for (idx in LandmarkIndices.CORE_FULL) {
            val lm = landmarks[idx]
            if (!lm.x.isFinite() || !lm.y.isFinite() || !lm.z.isFinite() ||
                !lm.visibility.isFinite() || !lm.presence.isFinite()
            ) {
                return HumanValidationResult(false, reason = "Non-finite landmark at index $idx")
            }
        }

        val confidentCore = ArrayList<PoseLandmark>(LandmarkIndices.CORE_FULL.size)
        var confSum = 0f
        var interiorCount = 0
        for (idx in LandmarkIndices.CORE_FULL) {
            val lm = landmarks[idx]
            if (isLandmarkUsable(lm, minConfidence)) {
                confidentCore += lm
                confSum += effectiveConfidence(lm)
                if (lm.x in 0.04f..0.96f && lm.y in 0.04f..0.96f) {
                    interiorCount++
                }
            }
        }

        if (confidentCore.size < 5) {
            return HumanValidationResult(false, reason = "Too few confident landmarks (${confidentCore.size})")
        }

        val meanConf = confSum / confidentCore.size.toFloat()
        if (meanConf < minMeanConfidence) {
            return HumanValidationResult(false, meanConf, "Low average confidence ($meanConf)")
        }

        // Both shoulders must be clearly present to anchor any human torso / upper body.
        val lSh = landmarks[LandmarkIndices.LEFT_SHOULDER]
        val rSh = landmarks[LandmarkIndices.RIGHT_SHOULDER]
        if (!isLandmarkUsable(lSh, minConfidence) || !isLandmarkUsable(rSh, minConfidence)) {
            return HumanValidationResult(false, meanConf, "Shoulders not reliably visible")
        }

        val nose = landmarks[LandmarkIndices.NOSE]
        val noseUsable = isLandmarkUsable(nose, minConfidence)
        val secondaryFaceCount = FACE_SECONDARY_INDICES.count { isLandmarkUsable(landmarks[it], minConfidence) }
        val hasFaceAnchor = noseUsable || secondaryFaceCount >= 2

        val lHip = landmarks[LandmarkIndices.LEFT_HIP]
        val rHip = landmarks[LandmarkIndices.RIGHT_HIP]
        val bothHipsUsable = isLandmarkUsable(lHip, minConfidence) && isLandmarkUsable(rHip, minConfidence)
        val hasLimbSupport = EXTREMITY_INDICES.any { isLandmarkUsable(landmarks[it], minConfidence) }

        if (!hasFaceAnchor && !(bothHipsUsable && hasLimbSupport)) {
            return HumanValidationResult(false, meanConf, "Missing head/torso anchor")
        }

        // Bounding-box scale & anti-edge-cluster guard (rejects tiny blobs & border artifacts).
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var sumX = 0f
        var sumY = 0f
        for (lm in confidentCore) {
            if (lm.x < minX) minX = lm.x
            if (lm.x > maxX) maxX = lm.x
            if (lm.y < minY) minY = lm.y
            if (lm.y > maxY) maxY = lm.y
            sumX += lm.x
            sumY += lm.y
        }
        val boxW = maxX - minX
        val boxH = maxY - minY
        if (max(boxW, boxH) < 0.16f || boxW < 0.045f || boxH < 0.08f) {
            return HumanValidationResult(false, meanConf, "Detected span too small")
        }

        val avgX = sumX / confidentCore.size.toFloat()
        val avgY = sumY / confidentCore.size.toFloat()
        if (interiorCount < 3 || avgX !in 0.06f..0.94f || avgY !in 0.06f..0.94f) {
            return HumanValidationResult(false, meanConf, "Cluster jammed against frame edge")
        }

        // Shoulder span sanity.
        val shoulderWidth = dist(lSh, rSh)
        if (shoulderWidth < 0.055f || shoulderWidth > 0.90f) {
            return HumanValidationResult(false, meanConf, "Implausible shoulder width ($shoulderWidth)")
        }

        val midShX = (lSh.x + rSh.x) * 0.5f
        val midShY = (lSh.y + rSh.y) * 0.5f

        // Torso proportion and twist checks when both hips are visible.
        var torsoLen: Float? = null
        if (bothHipsUsable) {
            val midHipX = (lHip.x + rHip.x) * 0.5f
            val midHipY = (lHip.y + rHip.y) * 0.5f
            val computedTorsoLen = hypot(midHipX - midShX, midHipY - midShY)
            if (computedTorsoLen < 0.07f) {
                return HumanValidationResult(false, meanConf, "Collapsed torso")
            }

            val shToTorso = shoulderWidth / computedTorsoLen
            if (shToTorso < 0.20f || shToTorso > 1.65f) {
                return HumanValidationResult(false, meanConf, "Implausible shoulder-to-torso ratio ($shToTorso)")
            }

            val hipWidth = dist(lHip, rHip)
            if (hipWidth < 0.020f || hipWidth > shoulderWidth * 2.2f) {
                return HumanValidationResult(false, meanConf, "Implausible hip width ($hipWidth)")
            }

            // Reject bow-tie twisted torsos where shoulders and hips point in opposite directions.
            if (shoulderWidth >= 0.08f && hipWidth >= 0.06f) {
                val shVecX = rSh.x - lSh.x
                val shVecY = rSh.y - lSh.y
                val hipVecX = rHip.x - lHip.x
                val hipVecY = rHip.y - lHip.y
                val dot = shVecX * hipVecX + shVecY * hipVecY
                if (dot < -0.20f * shoulderWidth * hipWidth) {
                    return HumanValidationResult(false, meanConf, "Twisted/crossed torso geometry")
                }
            }

            torsoLen = computedTorsoLen

            // Head must not fold down into the torso or detach far away.
            if (noseUsable) {
                val noseDx = nose.x - midShX
                val noseDy = nose.y - midShY
                val torsoDx = midHipX - midShX
                val torsoDy = midHipY - midShY
                val headAlongTorso = noseDx * torsoDx + noseDy * torsoDy
                if (headAlongTorso > 0.15f * computedTorsoLen * computedTorsoLen) {
                    return HumanValidationResult(false, meanConf, "Head folded into torso")
                }
                val noseDist = hypot(noseDx, noseDy)
                if (noseDist < 0.03f || noseDist > computedTorsoLen * 1.15f) {
                    return HumanValidationResult(false, meanConf, "Implausible head-to-shoulder distance")
                }
            }
        } else if (noseUsable) {
            // Upper-body / waist-up check when hips are not visible.
            val noseDist = hypot(nose.x - midShX, nose.y - midShY)
            if (noseDist < 0.03f || noseDist > shoulderWidth * 2.0f) {
                return HumanValidationResult(false, meanConf, "Implausible upper-body head distance")
            }
        }

        // Limb segment proportion sanity for any visible limb pair.
        val refScale = torsoLen ?: max(shoulderWidth * 1.45f, 0.14f)
        for ((a, b) in ARM_SEGMENTS) {
            val lmA = landmarks[a]
            val lmB = landmarks[b]
            if (isLandmarkUsable(lmA, minConfidence) && isLandmarkUsable(lmB, minConfidence)) {
                val len = dist(lmA, lmB)
                if (len < 0.025f || len > refScale * 1.65f) {
                    return HumanValidationResult(false, meanConf, "Implausible arm segment ($len)")
                }
            }
        }
        for ((a, b) in LEG_SEGMENTS) {
            val lmA = landmarks[a]
            val lmB = landmarks[b]
            if (isLandmarkUsable(lmA, minConfidence) && isLandmarkUsable(lmB, minConfidence)) {
                val len = dist(lmA, lmB)
                if (len < 0.030f || len > refScale * 2.15f) {
                    return HumanValidationResult(false, meanConf, "Implausible leg segment ($len)")
                }
            }
        }

        return HumanValidationResult(isValid = true, confidence = meanConf)
    }

    /**
     * Filters a multi-pose detection list so only anatomically valid human figures survive.
     */
    fun filterValidPoses(
        poses: List<List<PoseLandmark>>,
        minConfidence: Float = DEFAULT_MIN_CONFIDENCE,
        minMeanConfidence: Float = DEFAULT_MIN_MEAN_CONFIDENCE
    ): List<List<PoseLandmark>> {
        if (poses.isEmpty()) return emptyList()
        return poses.filter { validate(it, minConfidence, minMeanConfidence).isValid }
    }

    private fun dist(a: PoseLandmark, b: PoseLandmark): Float = hypot(a.x - b.x, a.y - b.y)
}

/**
 * Temporal confirmation gate requiring a short streak of consecutive valid frames before
 * exposing any skeleton, and hiding immediately (zero grace frames) on tracking loss so
 * stale landmarks are never displayed.
 */
class HumanPresenceTracker(
    private val requiredConfirmFrames: Int = HumanPresenceValidator.DEFAULT_CONFIRM_FRAMES
) {
    private val threshold = requiredConfirmFrames.coerceAtLeast(1)

    var consecutiveValidFrames: Int = 0
        private set

    var isConfirmed: Boolean = false
        private set

    fun update(validPoses: List<List<PoseLandmark>>): List<List<PoseLandmark>> {
        if (validPoses.isEmpty()) {
            reset()
            return emptyList()
        }
        consecutiveValidFrames = (consecutiveValidFrames + 1).coerceAtMost(threshold)
        return if (consecutiveValidFrames >= threshold) {
            isConfirmed = true
            validPoses
        } else {
            emptyList()
        }
    }

    fun reset() {
        consecutiveValidFrames = 0
        isConfirmed = false
    }
}
