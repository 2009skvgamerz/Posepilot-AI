package com.example

import com.example.domain.matching.CameraPoseCapture
import com.example.domain.matching.PoseMatcher
import com.example.domain.matching.PoseSnapshotResult
import com.example.domain.matching.PoseValidator
import com.example.domain.model.LandmarkIndices
import com.example.domain.model.PoseCategory
import com.example.domain.model.PoseFraming
import com.example.domain.model.PoseLandmark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 4 v2.0 tests covering live-camera custom pose snapshot conversion:
 * isotropic scaling, front-camera anatomical mirroring parity, re-match >= 80% on both
 * cameras, framing inference, and rejection of invalid/no-person snapshots.
 */
class Phase4V2SavePoseTests {

    private fun buildValidAsymmetricStandingPose(legConfidence: Float = 0.95f): List<PoseLandmark> {
        val pts = MutableList(33) { PoseLandmark(0.5f, 0.5f, 0f, 0.95f, 0.95f) }
        pts[LandmarkIndices.NOSE] = PoseLandmark(0.50f, 0.16f, -0.05f, 0.98f, 0.98f)
        pts[LandmarkIndices.LEFT_EYE] = PoseLandmark(0.53f, 0.14f, -0.04f, 0.96f, 0.96f)
        pts[LandmarkIndices.RIGHT_EYE] = PoseLandmark(0.47f, 0.14f, -0.04f, 0.96f, 0.96f)
        pts[LandmarkIndices.LEFT_EAR] = PoseLandmark(0.56f, 0.15f, 0f, 0.92f, 0.92f)
        pts[LandmarkIndices.RIGHT_EAR] = PoseLandmark(0.44f, 0.15f, 0f, 0.92f, 0.92f)

        // Viewer-left shoulder = RIGHT_SHOULDER (x < 0.5), viewer-right shoulder = LEFT_SHOULDER (x > 0.5)
        pts[LandmarkIndices.RIGHT_SHOULDER] = PoseLandmark(0.39f, 0.28f, 0f, 0.98f, 0.98f)
        pts[LandmarkIndices.LEFT_SHOULDER] = PoseLandmark(0.61f, 0.28f, 0f, 0.98f, 0.98f)

        // Asymmetric raised right arm (appears on viewer-left in unmirrored rear camera; viewer-right on mirrored front preview)
        pts[LandmarkIndices.RIGHT_ELBOW] = PoseLandmark(0.27f, 0.22f, -0.03f, 0.96f, 0.96f)
        pts[LandmarkIndices.RIGHT_WRIST] = PoseLandmark(0.23f, 0.12f, -0.05f, 0.95f, 0.95f)

        // Left arm resting slightly out at hip level
        pts[LandmarkIndices.LEFT_ELBOW] = PoseLandmark(0.70f, 0.40f, 0f, 0.96f, 0.96f)
        pts[LandmarkIndices.LEFT_WRIST] = PoseLandmark(0.72f, 0.52f, 0f, 0.95f, 0.95f)

        pts[LandmarkIndices.RIGHT_HIP] = PoseLandmark(0.43f, 0.54f, 0f, 0.97f, 0.97f)
        pts[LandmarkIndices.LEFT_HIP] = PoseLandmark(0.57f, 0.54f, 0f, 0.97f, 0.97f)

        pts[LandmarkIndices.RIGHT_KNEE] = PoseLandmark(0.42f, 0.72f, 0f, legConfidence, legConfidence)
        pts[LandmarkIndices.LEFT_KNEE] = PoseLandmark(0.58f, 0.72f, 0f, legConfidence, legConfidence)
        pts[LandmarkIndices.RIGHT_ANKLE] = PoseLandmark(0.41f, 0.90f, 0f, legConfidence, legConfidence)
        pts[LandmarkIndices.LEFT_ANKLE] = PoseLandmark(0.59f, 0.90f, 0f, legConfidence, legConfidence)
        return pts
    }

    @Test
    fun rearCamera_preservesSideAndConvertsToIsotropic() {
        val raw = buildValidAsymmetricStandingPose()
        val result = CameraPoseCapture.processSnapshot(
            rawLandmarks = raw,
            imageWidth = 480,
            imageHeight = 640,
            isFrontCamera = false
        )
        assertTrue("Expected Valid snapshot", result is PoseSnapshotResult.Valid)
        val valid = result as PoseSnapshotResult.Valid
        assertEquals(PoseFraming.FULL_BODY, valid.framing)

        // x scaled around 0.5 by 480/640 = 0.75: 0.5 + (0.23 - 0.5) * 0.75 = 0.2975
        assertEquals(0.2975f, valid.landmarks[LandmarkIndices.RIGHT_WRIST].x, 0.001f)
        assertEquals(0.12f, valid.landmarks[LandmarkIndices.RIGHT_WRIST].y, 0.001f)
    }

    @Test
    fun frontCamera_mirrorsGuideToMatchPreviewAndSwapsAnatomy() {
        val raw = buildValidAsymmetricStandingPose()
        val result = CameraPoseCapture.processSnapshot(
            rawLandmarks = raw,
            imageWidth = 480,
            imageHeight = 640,
            isFrontCamera = true
        )
        assertTrue("Expected Valid snapshot", result is PoseSnapshotResult.Valid)
        val valid = result as PoseSnapshotResult.Valid

        // Raised arm originally at x=0.23 (RIGHT_WRIST) appears on right side (x=0.77 -> isotropic 0.7025) as LEFT_WRIST.
        assertEquals(0.7025f, valid.landmarks[LandmarkIndices.LEFT_WRIST].x, 0.001f)
        assertEquals(0.12f, valid.landmarks[LandmarkIndices.LEFT_WRIST].y, 0.001f)
        assertTrue(valid.landmarks[LandmarkIndices.LEFT_WRIST].x > 0.5f)
    }

    @Test
    fun holdingSameStanceAgain_scoresAbove80PercentOnBothCameras() {
        val raw = buildValidAsymmetricStandingPose()

        for (isFront in listOf(false, true)) {
            val snapshot = CameraPoseCapture.processSnapshot(raw, 480, 640, isFrontCamera = isFront)
                as PoseSnapshotResult.Valid
            val savedPose = CameraPoseCapture.buildCustomPose(
                name = if (isFront) "Front Custom" else "Rear Custom",
                category = PoseCategory.CREATIVE,
                framing = snapshot.framing,
                landmarks = snapshot.landmarks
            )

            val matcher = PoseMatcher()
            val exactMatch = matcher.evaluate(
                detectedRaw = raw,
                referencePose = savedPose,
                imageWidth = 480,
                imageHeight = 640
            )
            assertTrue(
                "Exact stance on front=$isFront should score >= 80%, was ${exactMatch.alignmentPercent}%",
                exactMatch.alignmentPercent >= 80
            )

            // Also verify slight natural body sway still clears 80%.
            val jittered = raw.toMutableList()
            jittered[LandmarkIndices.RIGHT_WRIST] = raw[LandmarkIndices.RIGHT_WRIST].copy(x = 0.245f, y = 0.135f)
            jittered[LandmarkIndices.LEFT_WRIST] = raw[LandmarkIndices.LEFT_WRIST].copy(x = 0.705f, y = 0.51f)
            val swayMatch = PoseMatcher().evaluate(
                detectedRaw = jittered,
                referencePose = savedPose,
                imageWidth = 480,
                imageHeight = 640
            )
            assertTrue(
                "Slightly swayed stance on front=$isFront should score >= 80%, was ${swayMatch.alignmentPercent}%",
                swayMatch.alignmentPercent >= 80
            )
        }
    }

    @Test
    fun framingInference_detectsFullBodyVsUpperBody() {
        val full = CameraPoseCapture.processSnapshot(
            rawLandmarks = buildValidAsymmetricStandingPose(legConfidence = 0.92f),
            imageWidth = 480,
            imageHeight = 640,
            isFrontCamera = false
        ) as PoseSnapshotResult.Valid
        assertEquals(PoseFraming.FULL_BODY, full.framing)

        val upper = CameraPoseCapture.processSnapshot(
            rawLandmarks = buildValidAsymmetricStandingPose(legConfidence = 0.15f),
            imageWidth = 480,
            imageHeight = 640,
            isFrontCamera = false
        ) as PoseSnapshotResult.Valid
        assertEquals(PoseFraming.UPPER_BODY, upper.framing)
    }

    @Test
    fun processSnapshot_rejectsEmptyNoPersonNanAndBadGeometry() {
        assertTrue(CameraPoseCapture.processSnapshot(emptyList(), 480, 640, false) is PoseSnapshotResult.Invalid)
        assertTrue(
            CameraPoseCapture.processSnapshot(buildValidAsymmetricStandingPose(), 0, 640, false)
                is PoseSnapshotResult.Invalid
        )

        val lowConf = buildValidAsymmetricStandingPose().map { it.copy(visibility = 0.1f, presence = 0.1f) }
        assertTrue(CameraPoseCapture.processSnapshot(lowConf, 480, 640, false) is PoseSnapshotResult.Invalid)

        val withNan = buildValidAsymmetricStandingPose().toMutableList().apply {
            this[LandmarkIndices.NOSE] = this[LandmarkIndices.NOSE].copy(x = Float.NaN)
        }
        assertTrue(CameraPoseCapture.processSnapshot(withNan, 480, 640, false) is PoseSnapshotResult.Invalid)

        val collapsedTorso = buildValidAsymmetricStandingPose().toMutableList().apply {
            this[LandmarkIndices.LEFT_HIP] = this[LandmarkIndices.LEFT_SHOULDER].copy(y = 0.30f)
            this[LandmarkIndices.RIGHT_HIP] = this[LandmarkIndices.RIGHT_SHOULDER].copy(y = 0.30f)
        }
        assertTrue(CameraPoseCapture.processSnapshot(collapsedTorso, 480, 640, false) is PoseSnapshotResult.Invalid)
    }

    @Test
    fun buildCustomPose_defaultsBlankNameAndPassesPoseValidator() {
        val snapshot = CameraPoseCapture.processSnapshot(
            rawLandmarks = buildValidAsymmetricStandingPose(),
            imageWidth = 480,
            imageHeight = 640,
            isFrontCamera = false
        ) as PoseSnapshotResult.Valid

        val pose = CameraPoseCapture.buildCustomPose(
            name = "   ",
            category = PoseCategory.PORTRAIT,
            framing = snapshot.framing,
            landmarks = snapshot.landmarks
        )

        assertEquals("Custom Pose", pose.name)
        assertTrue(pose.isCustom)
        assertTrue(pose.isMirroredAllowed)
        assertTrue(PoseValidator.validatePose(pose).isValid)
    }
}
