package com.example

import com.example.data.starter.StarterPoses
import com.example.domain.coaching.AutoCaptureController
import com.example.domain.coaching.CoachEngine
import com.example.domain.matching.HumanPresenceTracker
import com.example.domain.matching.HumanPresenceValidator
import com.example.domain.matching.PoseMatcher
import com.example.domain.model.AlignmentStage
import com.example.domain.model.LandmarkIndices
import com.example.domain.model.PoseFraming
import com.example.domain.model.PoseLandmark
import com.example.domain.model.PoseMatchResult
import com.example.domain.photography.CompositionAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HumanPresenceTests {

    private fun validFullBodyPose(
        offsetX: Float = 0f,
        visibility: Float = 0.9f,
        presence: Float = 0.9f
    ): List<PoseLandmark> {
        val base = StarterPoses.all.first { it.framing == PoseFraming.FULL_BODY }.landmarks
        return base.map { lm ->
            lm.copy(
                x = lm.x + offsetX,
                visibility = visibility,
                presence = presence
            )
        }
    }

    @Test
    fun validator_acceptsAllStarterPoses() {
        StarterPoses.all.forEach { pose ->
            val result = HumanPresenceValidator.validate(pose.landmarks)
            assertTrue(
                "Starter pose ${pose.id} should pass validation, failed: ${result.reason}",
                result.isValid
            )
        }
    }

    @Test
    fun validator_acceptsUpperBodyPartialVisibilityAndRearView() {
        // Upper-body / waist-up: hips, knees, ankles hidden
        val upperBody = validFullBodyPose().mapIndexed { idx, lm ->
            if (idx >= LandmarkIndices.LEFT_HIP) lm.copy(visibility = 0.1f, presence = 0.1f) else lm
        }
        assertTrue(
            "Upper-body partial pose must be accepted",
            HumanPresenceValidator.validate(upperBody).isValid
        )

        // Rear-view: face hidden, shoulders + hips + limbs clearly present
        val rearView = validFullBodyPose().mapIndexed { idx, lm ->
            if (idx <= LandmarkIndices.MOUTH_RIGHT) lm.copy(visibility = 0.05f, presence = 0.05f) else lm
        }
        assertTrue(
            "Rear-view pose with clear torso and limbs must be accepted",
            HumanPresenceValidator.validate(rearView).isValid
        )
    }

    @Test
    fun validator_rejectsLowPresenceLowVisibilityAndNonFinite() {
        assertFalse(HumanPresenceValidator.validate(emptyList()).isValid)

        val lowPresence = validFullBodyPose(visibility = 0.95f, presence = 0.30f)
        assertFalse(
            "High visibility with low presence must be rejected",
            HumanPresenceValidator.validate(lowPresence).isValid
        )

        val lowVisibility = validFullBodyPose(visibility = 0.30f, presence = 0.95f)
        assertFalse(
            "High presence with low visibility must be rejected",
            HumanPresenceValidator.validate(lowVisibility).isValid
        )

        val borderlineLowMean = validFullBodyPose(visibility = 0.56f, presence = 0.56f)
        assertFalse(
            "Mean confidence below minimum must be rejected",
            HumanPresenceValidator.validate(borderlineLowMean).isValid
        )

        val withNan = validFullBodyPose().toMutableList()
        withNan[LandmarkIndices.LEFT_WRIST] = PoseLandmark(Float.NaN, 0.5f, 0f, 0.9f, 0.9f)
        assertFalse(HumanPresenceValidator.validate(withNan).isValid)

        val withInfPresence = validFullBodyPose().toMutableList()
        withInfPresence[LandmarkIndices.NOSE] = withInfPresence[LandmarkIndices.NOSE].copy(presence = Float.POSITIVE_INFINITY)
        assertFalse(HumanPresenceValidator.validate(withInfPresence).isValid)
    }

    @Test
    fun validator_rejectsBlanketTwistFoldedHeadEdgeClusterTinyBlobAndLongLimb() {
        // Folded/crumpled torso: head folded down between hips (blanket artifact)
        val folded = validFullBodyPose().toMutableList()
        val midHipY = (folded[LandmarkIndices.LEFT_HIP].y + folded[LandmarkIndices.RIGHT_HIP].y) * 0.5f
        folded[LandmarkIndices.NOSE] = PoseLandmark(0.50f, midHipY + 0.05f, 0f, 0.9f, 0.9f)
        assertFalse("Folded head into torso must be rejected", HumanPresenceValidator.validate(folded).isValid)

        // Bow-tie twisted torso: hips reversed horizontally relative to shoulders
        val twisted = validFullBodyPose().toMutableList()
        val lHip = twisted[LandmarkIndices.LEFT_HIP]
        val rHip = twisted[LandmarkIndices.RIGHT_HIP]
        twisted[LandmarkIndices.LEFT_HIP] = lHip.copy(x = rHip.x)
        twisted[LandmarkIndices.RIGHT_HIP] = rHip.copy(x = lHip.x)
        assertFalse("Twisted/crossed torso must be rejected", HumanPresenceValidator.validate(twisted).isValid)

        // Tiny noise blob
        val tiny = validFullBodyPose().map { lm ->
            lm.copy(x = 0.5f + (lm.x - 0.5f) * 0.1f, y = 0.5f + (lm.y - 0.5f) * 0.1f)
        }
        assertFalse("Tiny noise blob must be rejected", HumanPresenceValidator.validate(tiny).isValid)

        // Edge-jammed cluster (books/sheets along right border)
        val edge = validFullBodyPose().map { lm ->
            lm.copy(x = 0.955f + (lm.x - 0.5f) * 0.06f)
        }
        assertFalse("Edge-jammed cluster must be rejected", HumanPresenceValidator.validate(edge).isValid)

        // Absurdly stretched arm segment
        val longArm = validFullBodyPose().toMutableList()
        val lSh = longArm[LandmarkIndices.LEFT_SHOULDER]
        longArm[LandmarkIndices.LEFT_ELBOW] = PoseLandmark(lSh.x + 0.45f, lSh.y + 0.35f, 0f, 0.9f, 0.9f)
        assertFalse("Stretched arm segment must be rejected", HumanPresenceValidator.validate(longArm).isValid)
    }

    @Test
    fun tracker_requiresConsecutiveValidFramesAndHidesImmediatelyOnLoss() {
        val tracker = HumanPresenceTracker(requiredConfirmFrames = 3)
        val valid = listOf(validFullBodyPose())

        // Alternating valid/invalid detections must never confirm.
        assertTrue(tracker.update(valid).isEmpty())
        assertTrue(tracker.update(emptyList()).isEmpty())
        assertTrue(tracker.update(valid).isEmpty())
        assertTrue(tracker.update(valid).isEmpty())
        assertTrue(tracker.update(emptyList()).isEmpty())
        assertFalse(tracker.isConfirmed)

        // Three consecutive valid frames confirm the skeleton.
        assertTrue(tracker.update(valid).isEmpty())
        assertTrue(tracker.update(valid).isEmpty())
        val confirmed = tracker.update(valid)
        assertEquals(1, confirmed.size)
        assertTrue(tracker.isConfirmed)

        // Single invalid frame hides immediately (zero stale frames) and resets streak.
        assertTrue(tracker.update(emptyList()).isEmpty())
        assertFalse(tracker.isConfirmed)
        assertEquals(0, tracker.consecutiveValidFrames)
        assertTrue(tracker.update(valid).isEmpty())
        assertTrue(tracker.update(valid).isEmpty())
        assertEquals(1, tracker.update(valid).size)
    }

    @Test
    fun multiPerson_filtersOutFalsePositivesAndKeepsValidPeople() {
        val personA = validFullBodyPose(offsetX = -0.20f)
        val personB = validFullBodyPose(offsetX = 0.20f)
        val blanket = validFullBodyPose(visibility = 0.9f, presence = 0.25f)

        val filtered = HumanPresenceValidator.filterValidPoses(listOf(personA, blanket, personB))
        assertEquals(2, filtered.size)

        val tracker = HumanPresenceTracker(requiredConfirmFrames = 3)
        assertTrue(tracker.update(filtered).isEmpty())
        assertTrue(tracker.update(filtered).isEmpty())
        assertEquals(2, tracker.update(filtered).size)

        // Losing one person updates immediately without keeping a ghost box.
        assertEquals(1, tracker.update(listOf(personA)).size)
        // Losing all clears immediately.
        assertTrue(tracker.update(emptyList()).isEmpty())
    }

    @Test
    fun coachEngine_noSubjectBypassesCooldownAndNeverSpeaks() {
        val coach = CoachEngine(instructionCooldownMs = 3000L, repeatSpeechCooldownMs = 5000L)
        val active = PoseMatchResult(
            stage = AlignmentStage.GETTING_STARTED,
            recommendedCorrection = "Raise your right hand slightly."
        )
        assertEquals("Raise your right hand slightly.", coach.process(active, 1000L).instruction)

        val lost = PoseMatchResult(
            stage = AlignmentStage.NO_SUBJECT,
            recommendedCorrection = HumanPresenceValidator.NO_PERSON_MESSAGE
        )
        val out = coach.process(lost, 1200L)
        assertEquals(HumanPresenceValidator.NO_PERSON_MESSAGE, out.instruction)
        assertFalse("Voice coach must stay silent when no person is detected", out.shouldSpeak)
    }

    @Test
    fun autoCapture_resetsImmediatelyWhenTrackingIsLost() {
        val ctrl = AutoCaptureController(postCaptureCooldownMs = 3000L)
        assertTrue(ctrl.tick(enabled = true, captureReady = true, stabilityDurationMs = 1500L, nowMs = 1000L).isArmed)
        ctrl.reset()
        val afterLoss = ctrl.tick(enabled = true, captureReady = false, stabilityDurationMs = 1500L, nowMs = 1500L)
        assertFalse(afterLoss.isArmed)
        assertFalse(afterLoss.shouldCapture)
        assertEquals(0f, afterLoss.progress, 0.001f)
    }

    @Test
    fun poseMatcherAndComposition_respectPresenceConfidence() {
        val pose = StarterPoses.all.first { it.framing == PoseFraming.FULL_BODY }
        val highVisLowPresence = validFullBodyPose(visibility = 0.95f, presence = 0.2f)

        val match = PoseMatcher(emaAlpha = 1.0f).evaluate(highVisLowPresence, pose)
        assertEquals(AlignmentStage.LOW_CONFIDENCE, match.stage)
        assertFalse(match.captureReady)

        val comp = CompositionAnalyzer.analyze(highVisLowPresence, meanLuminance = 128f, horizonRollDeg = 0f)
        assertFalse(comp.hasSubject)
    }

    private fun closeUpSelfiePose(
        confidence: Float = 0.88f,
        sideways: Boolean = false
    ): List<PoseLandmark> {
        val hidden = PoseLandmark(0.5f, 0.5f, 0f, visibility = 0.05f, presence = 0.05f)
        val pts = MutableList(33) { hidden }
        if (!sideways) {
            pts[LandmarkIndices.NOSE] = PoseLandmark(0.50f, 0.44f, 0f, confidence, confidence)
            pts[LandmarkIndices.LEFT_EYE] = PoseLandmark(0.57f, 0.36f, 0f, confidence, confidence)
            pts[LandmarkIndices.RIGHT_EYE] = PoseLandmark(0.43f, 0.36f, 0f, confidence, confidence)
            pts[LandmarkIndices.LEFT_EAR] = PoseLandmark(0.66f, 0.40f, 0f, confidence, confidence)
            pts[LandmarkIndices.RIGHT_EAR] = PoseLandmark(0.34f, 0.40f, 0f, confidence, confidence)
            pts[LandmarkIndices.LEFT_SHOULDER] = PoseLandmark(0.88f, 0.92f, 0f, confidence, confidence)
            pts[LandmarkIndices.RIGHT_SHOULDER] = PoseLandmark(0.12f, 0.92f, 0f, confidence, confidence)
        } else {
            // Rotated ~90 degrees sideways (head left, shoulders right)
            pts[LandmarkIndices.NOSE] = PoseLandmark(0.40f, 0.50f, 0f, confidence, confidence)
            pts[LandmarkIndices.LEFT_EYE] = PoseLandmark(0.32f, 0.43f, 0f, confidence, confidence)
            pts[LandmarkIndices.RIGHT_EYE] = PoseLandmark(0.32f, 0.57f, 0f, confidence, confidence)
            pts[LandmarkIndices.LEFT_EAR] = PoseLandmark(0.36f, 0.34f, 0f, confidence, confidence)
            pts[LandmarkIndices.RIGHT_EAR] = PoseLandmark(0.36f, 0.66f, 0f, confidence, confidence)
            pts[LandmarkIndices.LEFT_SHOULDER] = PoseLandmark(0.85f, 0.14f, 0f, confidence, confidence)
            pts[LandmarkIndices.RIGHT_SHOULDER] = PoseLandmark(0.85f, 0.86f, 0f, confidence, confidence)
        }
        return pts
    }

    @Test
    fun validator_acceptsUprightAndSidewaysCloseUpSelfies() {
        val upright = closeUpSelfiePose()
        val uprightRes = HumanPresenceValidator.validate(upright)
        assertTrue("Upright close-up selfie should be accepted: ${uprightRes.reason}", uprightRes.isValid)
        assertTrue(uprightRes.isCloseUpUpperBody)
        assertTrue(HumanPresenceValidator.isUpperBodyOnly(upright))
        assertTrue(HumanPresenceValidator.boxAnchorLandmarks(upright).size >= 5)

        val sideways = closeUpSelfiePose(sideways = true)
        val sidewaysRes = HumanPresenceValidator.validate(sideways)
        assertTrue("Sideways close-up selfie should be accepted: ${sidewaysRes.reason}", sidewaysRes.isValid)
        assertTrue(sidewaysRes.isCloseUpUpperBody)
    }

    @Test
    fun validator_rejectsLowConfidenceOrMalformedCloseUps() {
        // Below close-up confidence floor (0.68)
        assertFalse(HumanPresenceValidator.validate(closeUpSelfiePose(confidence = 0.60f)).isValid)

        // Missing secondary face anchors (only nose + shoulders)
        val noseOnly = closeUpSelfiePose().toMutableList()
        noseOnly[LandmarkIndices.LEFT_EYE] = PoseLandmark(0.5f, 0.5f, 0f, 0.1f, 0.1f)
        noseOnly[LandmarkIndices.RIGHT_EYE] = PoseLandmark(0.5f, 0.5f, 0f, 0.1f, 0.1f)
        noseOnly[LandmarkIndices.LEFT_EAR] = PoseLandmark(0.5f, 0.5f, 0f, 0.1f, 0.1f)
        noseOnly[LandmarkIndices.RIGHT_EAR] = PoseLandmark(0.5f, 0.5f, 0f, 0.1f, 0.1f)
        assertFalse(HumanPresenceValidator.validate(noseOnly).isValid)

        // Inverted eyes (placed below nose toward shoulders)
        val invertedEyes = closeUpSelfiePose().toMutableList()
        invertedEyes[LandmarkIndices.LEFT_EYE] = PoseLandmark(0.57f, 0.65f, 0f, 0.9f, 0.9f)
        invertedEyes[LandmarkIndices.RIGHT_EYE] = PoseLandmark(0.43f, 0.65f, 0f, 0.9f, 0.9f)
        assertFalse(HumanPresenceValidator.validate(invertedEyes).isValid)

        // Edge-jammed close-up face
        val edgeFace = closeUpSelfiePose().map { lm ->
            lm.copy(x = (lm.x + 0.48f).coerceAtMost(1.05f))
        }
        assertFalse(HumanPresenceValidator.validate(edgeFace).isValid)
    }

    @Test
    fun frameGate_supportsTieredThermalsAndAdaptiveConfirmFrames() {
        assertEquals(24, com.example.ai.FrameGate.effectiveFps(com.example.domain.model.PerformanceMode.PERFORMANCE, com.example.ai.ThermalLevel.NORMAL))
        assertEquals(10, com.example.ai.FrameGate.effectiveFps(com.example.domain.model.PerformanceMode.PERFORMANCE, com.example.ai.ThermalLevel.MODERATE))
        assertEquals(6, com.example.ai.FrameGate.effectiveFps(com.example.domain.model.PerformanceMode.PERFORMANCE, com.example.ai.ThermalLevel.SEVERE))
        assertEquals(7, com.example.ai.FrameGate.effectiveFps(com.example.domain.model.PerformanceMode.BATTERY_SAVER, com.example.ai.ThermalLevel.MODERATE))

        assertEquals(2, com.example.ai.FrameGate.confirmFramesForFps(6))
        assertEquals(2, com.example.ai.FrameGate.confirmFramesForFps(7))
        assertEquals(3, com.example.ai.FrameGate.confirmFramesForFps(10))
        assertEquals(3, com.example.ai.FrameGate.confirmFramesForFps(14))

        val tracker = HumanPresenceTracker()
        val valid = listOf(closeUpSelfiePose())
        assertTrue(tracker.update(valid, confirmThreshold = 2).isEmpty())
        assertEquals(1, tracker.update(valid, confirmThreshold = 2).size)
        assertTrue(tracker.update(emptyList(), confirmThreshold = 2).isEmpty())
    }

    @Test
    fun noPersonHint_isActionableAndNeverDuplicatesTopPill() {
        val modes = com.example.domain.model.CameraMode.entries
        for (mode in modes) {
            val normal = HumanPresenceValidator.noPersonHint(lowLight = false, mode = mode, activeFraming = PoseFraming.FULL_BODY)
            val dim = HumanPresenceValidator.noPersonHint(lowLight = true, mode = mode, activeFraming = PoseFraming.UPPER_BODY)
            assertTrue(normal.isNotBlank() && normal != HumanPresenceValidator.NO_PERSON_MESSAGE)
            assertTrue(dim.contains("light", ignoreCase = true))
        }
    }
}
