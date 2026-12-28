package com.example

import android.view.Surface
import com.example.data.starter.StarterPoses
import com.example.domain.matching.HumanPresenceValidator
import com.example.domain.matching.PoseValidator
import com.example.domain.model.LandmarkIndices
import com.example.domain.model.PoseFraming
import com.example.domain.model.PoseLandmark
import com.example.domain.photography.CompositionAnalyzer
import com.example.domain.photography.HorizonMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 4 tests covering horizon flat-device & rotation math, composition analysis
 * (front-camera parity, headroom confidence guards, edge cut-offs), and custom pose
 * import framing/presence gates.
 */
class Phase4Tests {

    @Test
    fun horizonMath_detectsFlatPhoneAndComputesRotationAdjustedRoll() {
        assertTrue(HorizonMath.isFlat(0.2f, 0.3f))
        assertTrue(HorizonMath.isFlat(0f, 0f))
        assertEquals(0f, HorizonMath.computeRollDegrees(0.4f, 0.5f, Surface.ROTATION_0), 0.001f)
        assertEquals(0f, HorizonMath.computeRollDegrees(0.4f, 0.5f, Surface.ROTATION_90), 0.001f)

        assertFalse(HorizonMath.isFlat(0f, 9.81f))
        assertEquals(0f, HorizonMath.computeRollDegrees(0f, 9.81f, Surface.ROTATION_0), 0.1f)
        assertEquals(0f, HorizonMath.computeRollDegrees(9.81f, 0f, Surface.ROTATION_90), 0.1f)
        assertEquals(0f, HorizonMath.computeRollDegrees(0f, -9.81f, Surface.ROTATION_180), 0.1f)
        assertEquals(0f, HorizonMath.computeRollDegrees(-9.81f, 0f, Surface.ROTATION_270), 0.1f)

        // Wrap-around normalization keeps roll inside (-180, 180]
        assertEquals(-170f, HorizonMath.normalizeRoll(190f), 0.001f)
        assertEquals(170f, HorizonMath.normalizeRoll(-190f), 0.001f)
        assertEquals(15f, HorizonMath.normalizeRoll(375f), 0.001f)
    }

    @Test
    fun compositionAnalyzer_handlesNoSubjectAndLowConfidenceGracefully() {
        val noSub = CompositionAnalyzer.analyze(landmarks = null, meanLuminance = 55f, horizonRollDeg = 0f)
        assertFalse(noSub.hasSubject)
        assertTrue(noSub.isHorizonLevel)
        assertEquals("Low Light", noSub.brightnessStatus)

        val tooFew = List(33) { PoseLandmark(0.5f, 0.5f, visibility = 0.2f, presence = 0.2f) }
        val weak = CompositionAnalyzer.analyze(landmarks = tooFew, meanLuminance = 130f, horizonRollDeg = 8f)
        assertFalse(weak.hasSubject)
        assertFalse(weak.isHorizonLevel)
    }

    @Test
    fun compositionAnalyzer_mirrorsLeftRightCuesForFrontCamera() {
        // 1. Clipped on raw right edge (right edge on rear, left edge on mirrored front preview)
        val clipped = StarterPoses.all.first().landmarks.map { lm ->
            lm.copy(
                x = (lm.x + 0.38f).coerceAtMost(0.99f),
                visibility = 0.95f,
                presence = 0.95f
            )
        }.toMutableList()
        clipped[LandmarkIndices.NOSE] = clipped[LandmarkIndices.NOSE].copy(y = 0.20f)
        clipped[LandmarkIndices.LEFT_ANKLE] = clipped[LandmarkIndices.LEFT_ANKLE].copy(y = 0.85f)
        clipped[LandmarkIndices.RIGHT_ANKLE] = clipped[LandmarkIndices.RIGHT_ANKLE].copy(y = 0.85f)

        val rearClipped = CompositionAnalyzer.analyze(clipped, meanLuminance = 130f, horizonRollDeg = 0f, isFrontCamera = false)
        val frontClipped = CompositionAnalyzer.analyze(clipped, meanLuminance = 130f, horizonRollDeg = 0f, isFrontCamera = true)

        assertTrue("Rear clipped right should move camera right, got: ${rearClipped.primaryTip}", rearClipped.primaryTip.contains("camera slightly right", ignoreCase = true))
        assertTrue("Front mirrored clipped left should shift subject right into center, got: ${frontClipped.primaryTip}", frontClipped.primaryTip.contains("Shift slightly right", ignoreCase = true))
        assertTrue("Horizontal offset sign must mirror on front camera", rearClipped.horizontalOffset > 0f && frontClipped.horizontalOffset < 0f)
    }

    @Test
    fun compositionAnalyzer_skipsHeadroomWarningWhenNoseIsNotConfident() {
        val pose = StarterPoses.all.first().landmarks.mapIndexed { idx, lm ->
            if (idx == LandmarkIndices.NOSE) {
                // Nose very low (would trigger excessive headroom if trusted), but low confidence.
                lm.copy(y = 0.45f, visibility = 0.1f, presence = 0.1f)
            } else {
                lm.copy(visibility = 0.95f, presence = 0.95f)
            }
        }
        val comp = CompositionAnalyzer.analyze(pose, meanLuminance = 130f, horizonRollDeg = 0f)
        assertTrue(comp.hasSubject)
        assertFalse(
            "Low-confidence nose must not trigger excessive headroom warning: ${comp.primaryTip}",
            comp.primaryTip.contains("headroom", ignoreCase = true)
        )
    }

    @Test
    fun compositionAnalyzer_prioritizesLevelThenHeadThenFeetWarnings() {
        val base = StarterPoses.all.first().landmarks.map {
            it.copy(visibility = 0.95f, presence = 0.95f)
        }.toMutableList()
        base[LandmarkIndices.NOSE] = base[LandmarkIndices.NOSE].copy(y = 0.03f)
        base[LandmarkIndices.LEFT_ANKLE] = base[LandmarkIndices.LEFT_ANKLE].copy(y = 0.98f)
        base[LandmarkIndices.RIGHT_ANKLE] = base[LandmarkIndices.RIGHT_ANKLE].copy(y = 0.98f)

        val tilted = CompositionAnalyzer.analyze(base, meanLuminance = 130f, horizonRollDeg = 6.5f)
        assertTrue(tilted.primaryTip.contains("horizon", ignoreCase = true))

        val headCut = CompositionAnalyzer.analyze(base, meanLuminance = 130f, horizonRollDeg = 0f)
        assertTrue(headCut.headCutOff)
        assertTrue(headCut.feetCutOff)
        assertTrue(headCut.primaryTip.contains("headroom", ignoreCase = true))

        base[LandmarkIndices.NOSE] = base[LandmarkIndices.NOSE].copy(y = 0.18f)
        val feetCut = CompositionAnalyzer.analyze(base, meanLuminance = 130f, horizonRollDeg = 0f)
        assertFalse(feetCut.headCutOff)
        assertTrue(feetCut.feetCutOff)
        assertTrue(feetCut.primaryTip.contains("feet", ignoreCase = true))
    }

    @Test
    fun poseValidator_infersFullVsUpperBodyFraming() {
        val full = StarterPoses.all.first().landmarks.map { it.copy(visibility = 0.95f, presence = 0.95f) }
        assertEquals(PoseFraming.FULL_BODY, PoseValidator.inferFraming(full))

        val upper = full.mapIndexed { idx, lm ->
            if (idx in listOf(LandmarkIndices.LEFT_KNEE, LandmarkIndices.RIGHT_KNEE, LandmarkIndices.LEFT_ANKLE, LandmarkIndices.RIGHT_ANKLE)) {
                lm.copy(visibility = 0.15f, presence = 0.15f)
            } else {
                lm
            }
        }
        assertEquals(PoseFraming.UPPER_BODY, PoseValidator.inferFraming(upper))
        assertEquals(PoseFraming.UPPER_BODY, PoseValidator.inferFraming(emptyList()))
    }

    @Test
    fun customPoseImportGate_rejectsNonHumanLowConfidenceLandmarks() {
        val clutter = List(33) { idx ->
            PoseLandmark(
                x = 0.5f + ((idx % 4) - 1.5f) * 0.02f,
                y = 0.5f + ((idx / 4) - 4f) * 0.02f,
                visibility = 0.45f,
                presence = 0.40f
            )
        }
        assertFalse(HumanPresenceValidator.validate(clutter).isValid)
    }
}
