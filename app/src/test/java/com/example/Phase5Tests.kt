package com.example

import com.example.data.starter.StarterPoses
import com.example.domain.gallery.BestShotEvaluator
import com.example.domain.model.NormalizedRect
import com.example.domain.photography.GroupFramingEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 5 tests covering experimental multi-person framing evaluation
 * and technical-only best-shot burst ranking.
 */
class Phase5Tests {

    private fun solidFrame(width: Int, height: Int, lumaValue: Int): ByteArray =
        ByteArray(width * height) { lumaValue.toByte() }

    private fun checkerboardFrame(width: Int, height: Int, dark: Int, light: Int): ByteArray {
        val data = ByteArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                data[y * width + x] = (if ((x + y) % 2 == 0) dark else light).toByte()
            }
        }
        return data
    }

    @Test
    fun bestShotEvaluator_ranksSharpBalancedFrameAboveBlurredAndClippedFrames() {
        val w = 32
        val h = 32
        val sharpBalanced = BestShotEvaluator.evaluate(checkerboardFrame(w, h, 90, 166), w, h, framingCompleteness = 1.0f)
        val uniformFlat = BestShotEvaluator.evaluate(solidFrame(w, h, 128), w, h, framingCompleteness = 1.0f)
        val blownWhite = BestShotEvaluator.evaluate(solidFrame(w, h, 255), w, h, framingCompleteness = 1.0f)
        val pitchBlack = BestShotEvaluator.evaluate(solidFrame(w, h, 0), w, h, framingCompleteness = 1.0f)

        assertTrue("Sharp frame must have higher sharpness than flat frame", sharpBalanced.sharpnessScore > uniformFlat.sharpnessScore)
        assertTrue("Mid-tone frame must beat blown highlights", sharpBalanced.exposureScore > blownWhite.exposureScore)
        assertTrue("Mid-tone frame must beat crushed blacks", sharpBalanced.exposureScore > pitchBlack.exposureScore)
        assertEquals(0, BestShotEvaluator.pickBestIndex(listOf(sharpBalanced, uniformFlat, blownWhite, pitchBlack)))
    }

    @Test
    fun bestShotEvaluator_framingCompletenessAffectsTotalAndHandlesInvalidInputs() {
        val w = 16
        val h = 16
        val frame = checkerboardFrame(w, h, 100, 156)
        val complete = BestShotEvaluator.evaluate(frame, w, h, framingCompleteness = 1.0f)
        val clipped = BestShotEvaluator.evaluate(frame, w, h, framingCompleteness = 0.3f)

        assertTrue(complete.totalScore > clipped.totalScore)
        assertEquals(-1, BestShotEvaluator.pickBestIndex(emptyList()))
        assertEquals(0f, BestShotEvaluator.computeLaplacianVariance(ByteArray(4), 2, 2), 0.001f)
        assertEquals(0f, BestShotEvaluator.computeExposureScore(ByteArray(0)), 0.001f)
    }

    @Test
    fun groupFramingEvaluator_handlesZeroPeopleHonestlyWithoutFabricatingBoxes() {
        val eval = GroupFramingEvaluator.evaluate(emptyList(), expectedPeople = 3, lowLight = false)
        assertEquals(0, eval.result.detectedCount)
        assertEquals(3, eval.result.expectedCount)
        assertTrue(eval.result.boxes.isEmpty())
        assertEquals(0, eval.result.clippedCount)
        assertTrue(eval.result.statusMessage.isNotBlank())
        assertTrue(eval.framingCompleteness < 0.5f)
    }

    @Test
    fun groupFramingEvaluator_reportsMissingAndAllFramedAndCapsAtFour() {
        val validPerson = StarterPoses.all.first().landmarks.map {
            it.copy(
                x = 0.5f + (it.x - 0.5f) * 0.5f,
                y = 0.5f + (it.y - 0.5f) * 0.6f,
                visibility = 0.95f,
                presence = 0.95f
            )
        }

        val partial = GroupFramingEvaluator.evaluate(listOf(validPerson, validPerson), expectedPeople = 3)
        assertEquals(2, partial.result.detectedCount)
        assertEquals(3, partial.result.expectedCount)
        assertTrue(partial.result.statusMessage.contains("2 of 3"))
        assertTrue(partial.framingCompleteness < 1.0f)

        val full = GroupFramingEvaluator.evaluate(List(5) { validPerson }, expectedPeople = 9)
        assertEquals(GroupFramingEvaluator.MAX_SUPPORTED_PEOPLE, full.result.expectedCount)
        assertEquals(GroupFramingEvaluator.MAX_SUPPORTED_PEOPLE, full.result.detectedCount)
        assertEquals(0, full.result.clippedCount)
        assertTrue(full.result.statusMessage.contains("All 4 people"))
        assertEquals(1.0f, full.framingCompleteness, 0.001f)
    }

    @Test
    fun groupFramingEvaluator_detectsEdgeClippedSubjectsAndPenalizesCompleteness() {
        val centered = StarterPoses.all.first().landmarks.map {
            it.copy(
                x = 0.5f + (it.x - 0.5f) * 0.5f,
                y = 0.5f + (it.y - 0.5f) * 0.6f,
                visibility = 0.95f,
                presence = 0.95f
            )
        }
        val clippedEdge = centered.map { it.copy(x = (it.x + 0.45f).coerceAtMost(0.995f)) }

        val cleanEval = GroupFramingEvaluator.evaluate(listOf(centered, centered), expectedPeople = 2)
        val clippedEval = GroupFramingEvaluator.evaluate(listOf(centered, clippedEdge), expectedPeople = 2)

        assertEquals(0, cleanEval.result.clippedCount)
        assertEquals(1, clippedEval.result.clippedCount)
        assertTrue(clippedEval.result.statusMessage.contains("frame edge", ignoreCase = true))
        assertTrue(clippedEval.framingCompleteness < cleanEval.framingCompleteness)

        assertTrue(GroupFramingEvaluator.isClipped(NormalizedRect(0.01f, 0.2f, 0.4f, 0.8f)))
        assertFalse(GroupFramingEvaluator.isClipped(NormalizedRect(0.2f, 0.2f, 0.8f, 0.8f)))
    }
}
