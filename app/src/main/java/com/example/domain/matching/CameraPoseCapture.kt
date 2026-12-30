package com.example.domain.matching

import com.example.domain.model.PoseCategory
import com.example.domain.model.PoseDefinition
import com.example.domain.model.PoseDifficulty
import com.example.domain.model.PoseEnvironment
import com.example.domain.model.PoseFraming
import com.example.domain.model.PoseLandmark
import com.example.domain.model.PoseOrientation
import com.example.domain.model.PosePosture
import com.example.domain.model.PoseSetting
import java.util.UUID

sealed class PoseSnapshotResult {
    data class Valid(
        val landmarks: List<PoseLandmark>,
        val framing: PoseFraming,
        val confidence: Float
    ) : PoseSnapshotResult()

    data class Invalid(val message: String) : PoseSnapshotResult()
}

/**
 * Pure-Kotlin live-camera custom pose capture pipeline.
 * Applies the exact same presence, isotropic aspect-ratio conversion, framing inference,
 * and geometry validation as photo import, plus front-camera anatomical mirroring so saved
 * guides match the live mirrored selfie preview and score consistently on re-test.
 */
object CameraPoseCapture {

    const val DEFAULT_COUNTDOWN_SHORT_SEC = 3
    const val DEFAULT_COUNTDOWN_LONG_SEC = 5

    fun processSnapshot(
        rawLandmarks: List<PoseLandmark>,
        imageWidth: Int,
        imageHeight: Int,
        isFrontCamera: Boolean
    ): PoseSnapshotResult {
        if (rawLandmarks.size < 33 || imageWidth <= 0 || imageHeight <= 0) {
            return PoseSnapshotResult.Invalid(
                "No clear person detected when the timer ended. Step into view showing your head and shoulders clearly."
            )
        }

        val presence = HumanPresenceValidator.validate(rawLandmarks)
        if (!presence.isValid) {
            return PoseSnapshotResult.Invalid(
                "No clear person detected. Make sure at least your head and shoulders are clearly visible and try again."
            )
        }

        // Front preview is horizontally mirrored, so mirror landmarks & swap left/right anatomy
        // to make the saved guide match what the user saw on screen.
        val oriented = if (isFrontCamera) {
            CoordMapper.mirrorLandmarksAnatomically(rawLandmarks)
        } else {
            rawLandmarks
        }

        val isotropic = CoordMapper.toIsotropic(oriented, imageWidth, imageHeight)
        val inferredFraming = PoseValidator.inferFraming(isotropic)
        val validation = PoseValidator.validateLandmarks(isotropic, inferredFraming)
        if (!validation.isValid) {
            val detail = validation.errors.firstOrNull() ?: "unclear subject"
            return PoseSnapshotResult.Invalid(
                "Pose landmarks were incomplete ($detail). Step slightly back, hold steady, and try again."
            )
        }

        return PoseSnapshotResult.Valid(
            landmarks = isotropic,
            framing = inferredFraming,
            confidence = presence.confidence
        )
    }

    fun buildCustomPose(
        name: String,
        category: PoseCategory,
        framing: PoseFraming,
        landmarks: List<PoseLandmark>,
        id: String = "custom_${UUID.randomUUID().toString().take(8)}"
    ): PoseDefinition {
        val cleanName = name.trim().ifBlank { "Custom Pose" }
        return PoseDefinition(
            id = id,
            name = cleanName,
            category = category,
            difficulty = PoseDifficulty.MEDIUM,
            environments = listOf(PoseEnvironment.STUDIO, PoseEnvironment.HOME),
            orientation = PoseOrientation.PORTRAIT,
            framing = framing,
            posture = PosePosture.STANDING,
            setting = PoseSetting.BOTH,
            summary = "Custom pose captured locally from the live camera preview.",
            steps = listOf(
                "Position yourself matching the saved pose guide.",
                "Align shoulders and hips first, then match your hands.",
                "Hold steady until PosePilot signals ready."
            ),
            landmarks = landmarks,
            isCustom = true,
            isMirroredAllowed = true
        )
    }
}
