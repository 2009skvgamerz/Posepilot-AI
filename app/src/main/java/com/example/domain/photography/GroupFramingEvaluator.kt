package com.example.domain.photography

import com.example.domain.camera.NormalizedCropRect
import com.example.domain.matching.HumanPresenceValidator
import com.example.domain.model.CameraMode
import com.example.domain.model.MultiPersonResult
import com.example.domain.model.NormalizedRect
import com.example.domain.model.PoseLandmark

data class GroupFramingEvaluation(
    val result: MultiPersonResult,
    val framingCompleteness: Float
)

/**
 * Pure-Kotlin evaluator for Experimental Group Mode (2-4 subjects).
 * Never fabricates detections: counts only validated poses and computes
 * edge-clipping warnings and technical framing completeness for burst ranking.
 */
object GroupFramingEvaluator {
    const val MAX_SUPPORTED_PEOPLE = 4
    private const val EDGE_MARGIN = 0.03f

    fun evaluate(
        confirmedPoses: List<List<PoseLandmark>>,
        expectedPeople: Int,
        lowLight: Boolean = false,
        cropRect: NormalizedCropRect = NormalizedCropRect.FULL
    ): GroupFramingEvaluation {
        val expected = expectedPeople.coerceIn(2, MAX_SUPPORTED_PEOPLE)
        if (confirmedPoses.isEmpty()) {
            return GroupFramingEvaluation(
                result = MultiPersonResult(
                    detectedCount = 0,
                    expectedCount = expected,
                    boxes = emptyList(),
                    clippedCount = 0,
                    statusMessage = HumanPresenceValidator.noPersonHint(
                        lowLight = lowLight,
                        mode = CameraMode.GROUP,
                        activeFraming = null
                    )
                ),
                framingCompleteness = 0.25f
            )
        }

        val cappedPoses = confirmedPoses.take(MAX_SUPPORTED_PEOPLE)
        val boxes = cappedPoses.mapNotNull { person ->
            val anchors = HumanPresenceValidator.boxAnchorLandmarks(person)
            if (anchors.size < 4) return@mapNotNull null
            NormalizedRect(
                left = anchors.minOf { it.x }.coerceIn(0f, 1f),
                top = anchors.minOf { it.y }.coerceIn(0f, 1f),
                right = anchors.maxOf { it.x }.coerceIn(0f, 1f),
                bottom = anchors.maxOf { it.y }.coerceIn(0f, 1f)
            )
        }

        if (boxes.isEmpty()) {
            return GroupFramingEvaluation(
                result = MultiPersonResult(
                    detectedCount = 0,
                    expectedCount = expected,
                    boxes = emptyList(),
                    clippedCount = 0,
                    statusMessage = HumanPresenceValidator.NO_PERSON_MESSAGE
                ),
                framingCompleteness = 0.25f
            )
        }

        val clippedCount = boxes.count { isClipped(it, cropRect) }
        val coverage = (boxes.size.toFloat() / expected.toFloat()).coerceIn(0f, 1f)
        val clipPenalty = (clippedCount.toFloat() / boxes.size.toFloat()) * 0.35f
        val completeness = (coverage * 0.85f + 0.15f - clipPenalty).coerceIn(0.2f, 1f)

        val statusMsg = when {
            clippedCount > 0 -> "Someone is close to the frame edge — step back slightly."
            lowLight && boxes.size < expected -> "Low light — detected ${boxes.size} of $expected people. Add light or step closer."
            boxes.size < expected -> "Detected ${boxes.size} of $expected people. Move into frame."
            else -> "All ${boxes.size} people framed clearly."
        }

        return GroupFramingEvaluation(
            result = MultiPersonResult(
                detectedCount = boxes.size,
                expectedCount = expected,
                boxes = boxes,
                clippedCount = clippedCount,
                statusMessage = statusMsg
            ),
            framingCompleteness = completeness
        )
    }

    fun isClipped(
        rect: NormalizedRect,
        cropRect: NormalizedCropRect = NormalizedCropRect.FULL
    ): Boolean {
        val marginX = cropRect.width * EDGE_MARGIN
        val marginY = cropRect.height * EDGE_MARGIN
        return rect.left < cropRect.left + marginX ||
            rect.right > cropRect.right - marginX ||
            rect.top < cropRect.top + marginY ||
            rect.bottom > cropRect.bottom - marginY
    }
}
