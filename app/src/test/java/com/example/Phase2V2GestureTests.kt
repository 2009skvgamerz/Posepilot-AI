package com.example

import com.example.data.starter.StarterPoses
import com.example.domain.coaching.GestureShutterDetector
import com.example.domain.model.AppPreferences
import com.example.domain.model.LandmarkIndices
import com.example.domain.model.PoseLandmark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase2V2GestureTests {

    private fun buildStandingPose(
        leftWristY: Float = 0.52f,
        rightWristY: Float = 0.52f,
        eyeY: Float = 0.16f,
        wristVis: Float = 0.95f,
        eyeVis: Float = 0.95f
    ): List<PoseLandmark> {
        val list = MutableList(33) { PoseLandmark(0.5f, 0.5f, visibility = 0.95f) }
        list[LandmarkIndices.NOSE] = PoseLandmark(0.5f, eyeY + 0.02f, visibility = eyeVis)
        list[LandmarkIndices.LEFT_EYE] = PoseLandmark(0.525f, eyeY, visibility = eyeVis)
        list[LandmarkIndices.RIGHT_EYE] = PoseLandmark(0.475f, eyeY, visibility = eyeVis)
        list[LandmarkIndices.LEFT_WRIST] = PoseLandmark(0.68f, leftWristY, visibility = wristVis)
        list[LandmarkIndices.RIGHT_WRIST] = PoseLandmark(0.32f, rightWristY, visibility = wristVis)
        return list
    }

    @Test
    fun gestureShutterDefaultsOff() {
        assertFalse(AppPreferences().gestureShutterEnabled)
    }

    @Test
    fun raisedWristStarterPosesAreDetectedAndNeverTrigger() {
        val requiredRaisedNames = listOf(
            "Sunbeam Reach",
            "Celebration Huddle",
            "Hand Frame Portrait",
            "Dynamic Diagonal Reach"
        )
        for (name in requiredRaisedNames) {
            val pose = StarterPoses.all.first { it.name == name }
            val conflict = GestureShutterDetector.isRaisedWristPose(pose.landmarks)
            assertTrue("Expected '$name' to be detected as a raised-wrist pose", conflict)

            val detector = GestureShutterDetector()
            var triggered = false
            for (t in 0L..3000L step 167L) {
                val tick = detector.tick(
                    enabled = true,
                    poseConflict = conflict,
                    isBusy = false,
                    landmarks = pose.landmarks,
                    nowMs = t
                )
                assertTrue(tick.disabledByPose)
                if (tick.shouldTrigger) triggered = true
            }
            assertFalse("'$name' must never trigger gesture shutter", triggered)
        }
    }

    @Test
    fun normalPoseAndCustomPoseWithoutRaisedWristAllowGesture() {
        val pocketStand = StarterPoses.all.first { it.name == "Relaxed Pocket Stand" }
        assertFalse(GestureShutterDetector.isRaisedWristPose(pocketStand.landmarks))

        val customLowered = buildStandingPose(leftWristY = 0.50f, rightWristY = 0.50f)
        assertFalse(GestureShutterDetector.isRaisedWristPose(customLowered))

        val customRaised = buildStandingPose(leftWristY = 0.11f, rightWristY = 0.50f)
        assertTrue(GestureShutterDetector.isRaisedWristPose(customRaised))
    }

    @Test
    fun quickWaveDoesNotTriggerAndResetsImmediately() {
        val detector = GestureShutterDetector()
        val raised = buildStandingPose(leftWristY = 0.08f)
        val lowered = buildStandingPose(leftWristY = 0.52f)

        // Hold for 900ms (< 1500ms)
        var tick = detector.tick(true, false, false, raised, 0L)
        assertFalse(tick.shouldTrigger)
        assertTrue(tick.isHolding)

        tick = detector.tick(true, false, false, raised, 900L)
        assertFalse(tick.shouldTrigger)
        assertTrue(tick.progress > 0.5f)

        // Drop hand -> immediate reset
        tick = detector.tick(true, false, false, lowered, 1050L)
        assertFalse(tick.shouldTrigger)
        assertFalse(tick.isHolding)
        assertEquals(0f, tick.progress, 0.001f)

        // Another quick wave
        tick = detector.tick(true, false, false, raised, 1200L)
        assertFalse(tick.shouldTrigger)
        assertEquals(0f, tick.progress, 0.001f)
    }

    @Test
    fun sustainedHoldTriggersReliablyAt6Fps() {
        val detector = GestureShutterDetector()
        val raised = buildStandingPose(rightWristY = 0.10f)

        var triggerCount = 0
        var triggerTime = -1L
        val frameStepMs = 167L // ~6 FPS
        for (i in 0..12) {
            val t = i * frameStepMs
            val tick = detector.tick(
                enabled = true,
                poseConflict = false,
                isBusy = false,
                landmarks = raised,
                nowMs = t
            )
            if (tick.shouldTrigger) {
                triggerCount++
                triggerTime = t
            }
        }
        assertEquals(1, triggerCount)
        assertTrue("Expected trigger at/after 1500ms, got $triggerTime", triggerTime >= 1500L)
        assertTrue("Expected trigger shortly after 1500ms at 6 FPS, got $triggerTime", triggerTime <= 1670L)
    }

    @Test
    fun lowConfidenceWristOrEyeIsIgnored() {
        val detector = GestureShutterDetector()
        val lowWristConf = buildStandingPose(leftWristY = 0.05f, wristVis = 0.25f)
        val lowEyeConf = buildStandingPose(leftWristY = 0.05f, eyeVis = 0.20f)

        assertFalse(GestureShutterDetector.hasRaisedWrist(lowWristConf))
        assertFalse(GestureShutterDetector.hasRaisedWrist(lowEyeConf))

        val tick1 = detector.tick(true, false, false, lowWristConf, 0L)
        val tick2 = detector.tick(true, false, false, lowWristConf, 2000L)
        assertFalse(tick1.isHolding)
        assertFalse(tick2.shouldTrigger)
    }

    @Test
    fun cooldownAndMustLowerHandPreventDoubleTriggers() {
        val detector = GestureShutterDetector()
        val raised = buildStandingPose(leftWristY = 0.09f)
        val lowered = buildStandingPose(leftWristY = 0.55f)

        detector.tick(true, false, false, raised, 0L)
        val fired = detector.tick(true, false, false, raised, 1500L)
        assertTrue(fired.shouldTrigger)

        // During 3s cooldown -> no trigger even if lowered and raised again
        detector.tick(true, false, false, lowered, 2000L)
        val duringCooldown = detector.tick(true, false, false, raised, 3500L)
        assertFalse(duringCooldown.shouldTrigger)
        assertTrue(duringCooldown.isCoolingDown)

        // Kept raised right past cooldown without lowering -> still suppressed
        val stillRaised = detector.tick(true, false, false, raised, 6500L)
        assertFalse(stillRaised.shouldTrigger)

        // Lower once, then hold again for 1.5s -> triggers cleanly
        detector.tick(true, false, false, lowered, 6700L)
        detector.tick(true, false, false, raised, 7000L)
        val secondFire = detector.tick(true, false, false, raised, 8500L)
        assertTrue(secondFire.shouldTrigger)
    }

    @Test
    fun pausesCleanlyWhileCountdownOrCaptureIsActive() {
        val detector = GestureShutterDetector()
        val raised = buildStandingPose(leftWristY = 0.08f)

        val holding = detector.tick(true, false, isBusy = false, raised, 0L)
        assertTrue(holding.isHolding)

        val busy = detector.tick(true, false, isBusy = true, raised, 1600L)
        assertFalse(busy.shouldTrigger)
        assertFalse(busy.isHolding)
        assertEquals(0f, busy.progress, 0.001f)
    }
}
