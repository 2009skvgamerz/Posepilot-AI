package com.example

import android.view.Surface
import com.example.ai.ModelIntegrity
import com.example.data.local.LandmarkSerializer
import com.example.data.starter.StarterPoses
import com.example.domain.coaching.AutoCaptureController
import com.example.domain.coaching.CoachCue
import com.example.domain.coaching.CoachEngine
import com.example.domain.coaching.CueId
import com.example.domain.coaching.CueSide
import com.example.domain.gallery.BestShotEvaluator
import com.example.domain.matching.CoordMapper
import com.example.domain.matching.PoseMatcher
import com.example.domain.matching.PoseValidator
import com.example.domain.matching.PreviewScaleMode
import com.example.domain.model.AlignmentStage
import com.example.domain.model.LandmarkIndices
import com.example.domain.model.ModelStatus
import com.example.domain.model.OverlayTransform
import com.example.domain.model.PoseCategory
import com.example.domain.model.PoseEnvironment
import com.example.domain.model.PoseFraming
import com.example.domain.model.PoseLandmark
import com.example.domain.photography.CompositionAnalyzer
import com.example.domain.photography.HorizonMath
import com.example.domain.recommendation.RecommendationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class PosePilotDomainTests {

    @Test
    fun starterPoses_hasAtLeast36ValidDistinctPosesAcrossAll18Categories() {
        val poses = StarterPoses.all
        assertTrue("Expected at least 30 starter poses, got ${poses.size}", poses.size >= 36)
        val issues = PoseValidator.validateCollection(poses)
        assertTrue("Starter pose validation errors: ${issues.joinToString("\n")}", issues.isEmpty())

        val coveredCategories = poses.map { it.category }.toSet()
        assertEquals("All 18 categories must be represented", PoseCategory.entries.size, coveredCategories.size)
    }

    @Test
    fun poseValidator_rejectsCollapsedOrNanLandmarks() {
        val valid = StarterPoses.all.first().landmarks.toMutableList()
        valid[LandmarkIndices.LEFT_ELBOW] = PoseLandmark(Float.NaN, 0.4f)
        val result = PoseValidator.validateLandmarks(valid, PoseFraming.FULL_BODY)
        assertFalse(result.isValid)
        assertTrue(result.errors.isNotEmpty())
    }

    @Test
    fun coordMapper_handlesFrontMirroringAndFillCenterCrop() {
        val center = PoseLandmark(0.5f, 0.5f)
        val leftEdge = PoseLandmark(0.2f, 0.5f)

        val rearPt = CoordMapper.mapLandmarkToView(leftEdge, 1000, 1000, 500f, 1000f, isFrontCamera = false, PreviewScaleMode.FILL_CENTER)
        val frontPt = CoordMapper.mapLandmarkToView(leftEdge, 1000, 1000, 500f, 1000f, isFrontCamera = true, PreviewScaleMode.FILL_CENTER)
        val centerPt = CoordMapper.mapLandmarkToView(center, 1000, 1000, 500f, 1000f, isFrontCamera = false, PreviewScaleMode.FILL_CENTER)

        assertEquals(250f, centerPt.x, 0.5f)
        assertEquals(500f, centerPt.y, 0.5f)
        // Front camera mirrors around horizontal center (250px)
        assertEquals(500f - rearPt.x, frontPt.x, 0.5f)

        // FIT_CENTER leaves pillar/letterbox instead of cropping
        val fit = CoordMapper.mapLandmarkToView(PoseLandmark(0f, 0.5f), 1000, 1000, 500f, 1000f, false, PreviewScaleMode.FIT_CENTER)
        assertEquals(0f, fit.x, 0.5f)
        assertEquals(500f, fit.y, 0.5f)
    }

    @Test
    fun coordMapper_rotationAndOverlayTransforms() {
        val rotated90 = CoordMapper.rotateNormalized(0.2f, 0.3f, 90)
        assertEquals(0.7f, rotated90.x, 0.001f)
        assertEquals(0.2f, rotated90.y, 0.001f)

        val (w, h) = CoordMapper.uprightDimensions(1920, 1080, 90)
        assertEquals(1080, w)
        assertEquals(1920, h)

        val refCenter = CoordMapper.mapReferencePoseToViewport(
            PoseLandmark(0.5f, 0.5f), 1000f, 1000f,
            OverlayTransform(scale = 1.4f, offsetX = 50f, offsetY = -30f)
        )
        assertEquals(550f, refCenter.x, 0.5f)
        assertEquals(470f, refCenter.y, 0.5f)
    }

    @Test
    fun poseMatcher_isTranslationAndScaleInvariantAndSupportsMirroring() {
        val pose = StarterPoses.all.first { it.framing == PoseFraming.FULL_BODY }
        val matcher = PoseMatcher(emaAlpha = 1.0f)

        val exact = matcher.evaluate(pose.landmarks, pose, captureThresholdPercent = 80)
        assertTrue("Exact match should be >= 95%, was ${exact.alignmentPercent}", exact.alignmentPercent >= 95)
        assertTrue(exact.captureReady)

        // Shift and scale detected person differently
        val transformed = pose.landmarks.map { lm ->
            PoseLandmark(
                x = (lm.x - 0.5f) * 0.65f + 0.32f,
                y = (lm.y - 0.5f) * 0.65f + 0.58f,
                z = lm.z * 0.65f,
                visibility = 1f
            )
        }
        val invResult = matcher.evaluate(transformed, pose, captureThresholdPercent = 80)
        assertTrue("Translation+scale shifted match should stay >= 90%, was ${invResult.alignmentPercent}", invResult.alignmentPercent >= 90)

        // Mirrored pose should still match well when auto-mirror enabled
        val mirrored = CoordMapper.mirrorLandmarksAnatomically(pose.landmarks)
        val mirrorRes = matcher.evaluate(mirrored, pose, allowAutoMirror = true, captureThresholdPercent = 80)
        assertTrue("Mirrored match should succeed >= 90%, was ${mirrorRes.alignmentPercent}", mirrorRes.alignmentPercent >= 90)
        assertTrue(mirrorRes.usedMirroring)
    }

    @Test
    fun poseMatcher_detectsAngleErrorsAndGatesMissingLandmarks() {
        val pose = StarterPoses.all.first { it.framing == PoseFraming.FULL_BODY }
        val matcher = PoseMatcher(emaAlpha = 1.0f)

        val modified = pose.landmarks.toMutableList()
        // Raise left wrist dramatically away from pocket
        modified[LandmarkIndices.LEFT_ELBOW] = PoseLandmark(0.75f, 0.22f)
        modified[LandmarkIndices.LEFT_WRIST] = PoseLandmark(0.82f, 0.08f)

        val res = matcher.evaluate(modified, pose)
        assertTrue("Significant arm mismatch must lower score below 90, was ${res.alignmentPercent}", res.alignmentPercent < 90)
        assertTrue("Should report unmatched joints", res.unmatchedJoints.isNotEmpty())

        // Missing ankles + low confidence should return LOW_CONFIDENCE stage instead of bogus score
        val cropped = pose.landmarks.mapIndexed { idx, lm ->
            if (idx >= LandmarkIndices.LEFT_KNEE) lm.copy(visibility = 0.1f) else lm
        }
        val lowRes = matcher.evaluate(cropped, pose)
        assertEquals(AlignmentStage.LOW_CONFIDENCE, lowRes.stage)
        assertFalse(lowRes.captureReady)
    }

    @Test
    fun coachEngine_enforcesCooldownAndSingleCue() {
        val coach = CoachEngine(instructionCooldownMs = 2000L, repeatSpeechCooldownMs = 5000L)
        val pose = StarterPoses.all.first()
        val matcher = PoseMatcher(emaAlpha = 1.0f)
        val base = matcher.evaluate(pose.landmarks, pose).copy(
            stage = AlignmentStage.GETTING_STARTED,
            recommendedCorrection = "Raise your right hand slightly.",
            correctionCue = CoachCue(CueId.RAISE_HAND, side = CueSide.RIGHT)
        )
        val first = coach.process(base, 1000L)
        assertEquals("Raise your right hand slightly.", first.instruction)

        val changedSoon = base.copy(
            recommendedCorrection = "Bend your left elbow slightly.",
            correctionCue = CoachCue(CueId.BEND_ELBOW, side = CueSide.LEFT)
        )
        val suppressed = coach.process(changedSoon, 1500L)
        assertEquals("Cooldown should prevent rapid flicker", "Raise your right hand slightly.", suppressed.instruction)

        val afterCooldown = coach.process(changedSoon, 3200L)
        assertEquals("Bend your left elbow slightly.", afterCooldown.instruction)
    }

    @Test
    fun autoCaptureController_armsTriggersCancelsAndLocksDuplicates() {
        val ctrl = AutoCaptureController(postCaptureCooldownMs = 3000L)
        val t1 = ctrl.tick(enabled = true, captureReady = true, stabilityDurationMs = 1500L, nowMs = 1000L)
        assertTrue(t1.isArmed)
        assertFalse(t1.shouldCapture)

        val t2 = ctrl.tick(enabled = true, captureReady = true, stabilityDurationMs = 1500L, nowMs = 2600L)
        assertTrue(t2.shouldCapture)

        // Immediately after capture, duplicate lockout blocks firing again
        val t3 = ctrl.tick(enabled = true, captureReady = true, stabilityDurationMs = 1500L, nowMs = 3500L)
        assertFalse(t3.shouldCapture)
        assertFalse(t3.isArmed)

        // After cooldown, manual cancel prevents auto trigger until user resets/exits ready
        val t4 = ctrl.tick(enabled = true, captureReady = true, stabilityDurationMs = 1500L, nowMs = 6000L)
        assertTrue(t4.isArmed)
        ctrl.cancel()
        val t5 = ctrl.tick(enabled = true, captureReady = true, stabilityDurationMs = 1500L, nowMs = 9000L)
        assertFalse(t5.shouldCapture)
    }

    @Test
    fun recommendations_composition_horizon_bestShot_and_serialization() {
        val beachRecs = RecommendationEngine.recommend(StarterPoses.all, PoseEnvironment.BEACH, limit = 5)
        assertTrue(beachRecs.isNotEmpty())
        assertTrue(beachRecs.first().environments.contains(PoseEnvironment.BEACH))

        val roll = HorizonMath.computeRollDegrees(0f, 9.8f, Surface.ROTATION_0)
        assertEquals(0f, roll, 0.1f)

        val comp = CompositionAnalyzer.analyze(StarterPoses.all.first().landmarks, meanLuminance = 128f, horizonRollDeg = 8f)
        assertTrue(comp.hasSubject)
        assertFalse(comp.isHorizonLevel)

        // Synthetic sharp checkerboard beats flat gray frame in Laplacian variance
        val size = 16
        val flat = ByteArray(size * size) { 128.toByte() }
        val sharp = ByteArray(size * size) { idx ->
            val x = idx % size; val y = idx / size
            if ((x + y) % 2 == 0) 210.toByte() else 50.toByte()
        }
        val flatScore = BestShotEvaluator.evaluate(flat, size, size)
        val sharpScore = BestShotEvaluator.evaluate(sharp, size, size)
        assertTrue(sharpScore.sharpnessScore > flatScore.sharpnessScore)
        assertEquals(1, BestShotEvaluator.pickBestIndex(listOf(flatScore, sharpScore)))

        // Landmark serialization round-trip
        val original = StarterPoses.all.first().landmarks
        val json = LandmarkSerializer.toJson(original)
        val decoded = LandmarkSerializer.fromJson(json)
        assertEquals(33, decoded.size)
        assertEquals(original[0].x, decoded[0].x, 0.0001f)

        // Model integrity verifier logic
        val sample = "posepilot-model".toByteArray()
        val (len, sha) = ModelIntegrity.computeSha256Hex(ByteArrayInputStream(sample))
        assertTrue(ModelIntegrity.verifyDigest(len, sha, len, sha) is ModelStatus.Ready)
        assertTrue(ModelIntegrity.verifyDigest(len + 1, sha, len, sha) is ModelStatus.Unavailable)
        assertTrue(ModelIntegrity.verifyDigest(len, "deadbeef", len, sha) is ModelStatus.Unavailable)
    }
}
