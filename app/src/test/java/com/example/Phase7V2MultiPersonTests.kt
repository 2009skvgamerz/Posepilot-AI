package com.example

import com.example.ai.FrameGate
import com.example.ai.ThermalLevel
import com.example.data.starter.StarterPoses
import com.example.domain.coaching.CoachCue
import com.example.domain.coaching.CueId
import com.example.domain.coaching.CueLocalizer
import com.example.domain.coaching.GestureShutterDetector
import com.example.domain.matching.CoordMapper
import com.example.domain.matching.MultiPersonMatcher
import com.example.domain.matching.PoseValidator
import com.example.domain.model.LandmarkIndices
import com.example.domain.model.PerformanceMode
import com.example.domain.model.PoseLandmark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class Phase7V2MultiPersonTests {

    @Test
    fun allFourAuthoredMultiPersonPosesHaveValidDistinctFigures() {
        val expectedCounts = mapOf(
            "couple_shoulder_lean" to 2,
            "couple_hand_in_hand" to 2,
            "group_staggered_line" to 3,
            "group_cheer_huddle" to 3
        )

        for ((id, expectedCount) in expectedCounts) {
            val pose = StarterPoses.all.first { it.id == id }
            assertEquals("expectedPeople mismatch for $id", expectedCount, pose.expectedPeople)
            assertEquals("allFigures size mismatch for $id", expectedCount, pose.allFigures.size)
            assertTrue("$id should be marked multi-person", pose.isMultiPersonPose)

            pose.allFigures.forEachIndexed { idx, fig ->
                assertEquals("Figure $idx of $id must have 33 landmarks", 33, fig.size)
                assertTrue(
                    "Figure $idx of $id failed PoseValidator",
                    PoseValidator.validateLandmarks(fig, pose.framing).isValid
                )
            }

            // Figures must be arranged with distinct horizontal centers.
            val centers = pose.allFigures.map { fig ->
                (fig[LandmarkIndices.LEFT_SHOULDER].x + fig[LandmarkIndices.RIGHT_SHOULDER].x) * 0.5f
            }
            for (i in 0 until centers.size - 1) {
                assertTrue(
                    "Figures $i and ${i + 1} in $id should be horizontally separated",
                    abs(centers[i + 1] - centers[i]) > 0.15f
                )
            }
        }
    }

    @Test
    fun allExpectedSubjectsAlignedTurnsCaptureReadyTrue() {
        val couple = StarterPoses.all.first { it.id == "couple_shoulder_lean" }
        val group = StarterPoses.all.first { it.id == "group_staggered_line" }
        val matcher = MultiPersonMatcher(emaAlpha = 1.0f)

        val coupleEval = matcher.evaluate(
            confirmedPoses = couple.allFigures,
            referencePose = couple,
            isFrontCamera = false
        ).result
        assertEquals(2, coupleEval.detectedCount)
        assertEquals(2, coupleEval.expectedCount)
        assertTrue(coupleEval.captureReady)
        assertTrue(coupleEval.overallPercent >= 90)
        assertEquals(CueId.MULTI_ALL_READY, coupleEval.statusCue?.id)

        val groupEval = matcher.evaluate(
            confirmedPoses = group.allFigures,
            referencePose = group,
            isFrontCamera = false
        ).result
        assertEquals(3, groupEval.detectedCount)
        assertEquals(3, groupEval.expectedCount)
        assertTrue(groupEval.captureReady)
        assertTrue(groupEval.overallPercent >= 90)
        assertEquals(CueId.MULTI_ALL_READY, groupEval.statusCue?.id)
    }

    @Test
    fun frontCameraPairingOrdersSubjectsLeftToRightOnScreen() {
        val couple = StarterPoses.all.first { it.id == "couple_shoulder_lean" }
        val matcher = MultiPersonMatcher(emaAlpha = 1.0f)

        // Mirror both raw detections so raw X is reversed, simulating the unmirrored front-camera sensor.
        val rawPersonForLeftSlot = CoordMapper.mirrorLandmarksAnatomically(couple.allFigures[0])
        val rawPersonForRightSlot = CoordMapper.mirrorLandmarksAnatomically(couple.allFigures[1])

        // Pass them in reversed list order and strongly deviate the right-slot person's arms inside frame.
        val bentRight = rawPersonForRightSlot.toMutableList().apply {
            val lSh = this[LandmarkIndices.LEFT_SHOULDER]
            val rSh = this[LandmarkIndices.RIGHT_SHOULDER]
            this[LandmarkIndices.LEFT_ELBOW] = PoseLandmark(lSh.x - 0.05f, lSh.y + 0.14f, 0f, 1f, 1f)
            this[LandmarkIndices.LEFT_WRIST] = PoseLandmark(lSh.x - 0.14f, lSh.y + 0.10f, 0f, 1f, 1f)
            this[LandmarkIndices.RIGHT_ELBOW] = PoseLandmark(rSh.x + 0.05f, rSh.y + 0.14f, 0f, 1f, 1f)
            this[LandmarkIndices.RIGHT_WRIST] = PoseLandmark(rSh.x + 0.14f, rSh.y + 0.10f, 0f, 1f, 1f)
        }

        val eval = matcher.evaluate(
            confirmedPoses = listOf(bentRight, rawPersonForLeftSlot),
            referencePose = couple,
            isFrontCamera = true
        ).result

        assertEquals(2, eval.personMatches.size)
        val p1 = eval.personMatches[0]
        val p2 = eval.personMatches[1]
        assertEquals(0, p1.slotIndex)
        assertEquals(1, p2.slotIndex)
        assertTrue("Person 1 (unmodified left slot on screen) should score higher than bent Person 2 (${p1.alignmentPercent} vs ${p2.alignmentPercent})", p1.alignmentPercent > p2.alignmentPercent)
        assertFalse("Person 2 bent pose should not be ready (score=${p2.alignmentPercent})", p2.captureReady)
        assertFalse(eval.captureReady)
        assertTrue(
            "Consolidated tip should target Person 2: '${eval.statusMessage}'",
            eval.statusMessage.startsWith("Person 2:")
        )
    }

    @Test
    fun missingPersonNeverInventsScoresAndBlocksReadiness() {
        val group = StarterPoses.all.first { it.id == "group_staggered_line" }
        val matcher = MultiPersonMatcher(emaAlpha = 1.0f)

        val partial = matcher.evaluate(
            confirmedPoses = group.allFigures.take(2),
            referencePose = group,
            isFrontCamera = false
        ).result

        assertEquals(2, partial.detectedCount)
        assertEquals(3, partial.expectedCount)
        assertEquals(2, partial.personMatches.size)
        assertEquals(0, partial.overallPercent)
        assertFalse(partial.captureReady)
        assertEquals(CueId.GROUP_COUNT_PARTIAL, partial.statusCue?.id)
        assertEquals("Detected 2 of 3 people. Move into frame.", partial.statusMessage)
    }

    @Test
    fun edgeClippingAndLowLightBlockReadiness() {
        val couple = StarterPoses.all.first { it.id == "couple_shoulder_lean" }
        val matcher = MultiPersonMatcher(emaAlpha = 1.0f)

        val clippedRight = couple.allFigures[1].map { lm -> lm.copy(x = (lm.x + 0.25f).coerceAtMost(0.995f)) }
        val clippedEval = matcher.evaluate(
            confirmedPoses = listOf(couple.allFigures[0], clippedRight),
            referencePose = couple,
            isFrontCamera = false
        ).result

        assertTrue(clippedEval.clippedCount >= 1)
        assertFalse(clippedEval.captureReady)
        assertEquals(CueId.MULTI_PERSON_EDGE, clippedEval.statusCue?.id)
        assertEquals(2, clippedEval.statusCue?.person)

        val lowLightEval = matcher.evaluate(
            confirmedPoses = couple.allFigures,
            referencePose = couple,
            lowLight = true
        ).result
        assertFalse(lowLightEval.captureReady)
        assertEquals(CueId.LOW_LIGHT_FACE_SOURCE, lowLightEval.statusCue?.id)
    }

    @Test
    fun multiPersonThermalFpsCapsAndRaisedWristSafety() {
        assertEquals(
            FrameGate.MULTI_PERSON_2_FPS_CAP,
            FrameGate.effectiveFps(PerformanceMode.PERFORMANCE, ThermalLevel.NORMAL, maxPoses = 2)
        )
        assertEquals(
            FrameGate.MULTI_PERSON_3_PLUS_FPS_CAP,
            FrameGate.effectiveFps(PerformanceMode.PERFORMANCE, ThermalLevel.NORMAL, maxPoses = 3)
        )
        assertEquals(
            FrameGate.THERMAL_FPS_CAP,
            FrameGate.effectiveFps(PerformanceMode.PERFORMANCE, ThermalLevel.SEVERE, maxPoses = 3)
        )

        val huddle = StarterPoses.all.first { it.id == "group_cheer_huddle" }
        assertTrue(huddle.allFigures.any { GestureShutterDetector.isRaisedWristPose(it) })

        val shoulderLean = StarterPoses.all.first { it.id == "couple_shoulder_lean" }
        assertFalse(shoulderLean.allFigures.any { GestureShutterDetector.isRaisedWristPose(it) })

        val handInHand = StarterPoses.all.first { it.id == "couple_hand_in_hand" }
        assertFalse(handInHand.allFigures.any { GestureShutterDetector.isRaisedWristPose(it) })

        val localizedEdge = CueLocalizer.format(CoachCue(CueId.MULTI_PERSON_EDGE, person = 2), "ta-IN")
        assertTrue(localizedEdge.contains("2"))
        assertFalse(localizedEdge.contains("{person}"))
    }
}
