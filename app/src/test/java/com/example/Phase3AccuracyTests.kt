package com.example

import androidx.exifinterface.media.ExifInterface
import com.example.data.starter.StarterPoses
import com.example.domain.matching.CoordMapper
import com.example.domain.matching.PoseMatcher
import com.example.domain.model.PoseLandmark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Phase 3 tests covering isotropic aspect-ratio normalization,
 * EXIF orientation transform mapping, and aspect-corrected pose matching.
 */
class Phase3AccuracyTests {

    @Test
    fun toIsotropic_leavesSquareInvalidAndEmptyInputsUnchanged() {
        val sample = listOf(PoseLandmark(0.2f, 0.8f), PoseLandmark(0.75f, 0.35f))
        assertSame(sample, CoordMapper.toIsotropic(sample, 500, 500))
        assertSame(sample, CoordMapper.toIsotropic(sample, 0, 640))
        assertSame(sample, CoordMapper.toIsotropic(sample, 480, 0))
        assertSame(sample, CoordMapper.toIsotropic(sample, -480, 640))

        val empty = emptyList<PoseLandmark>()
        assertSame(empty, CoordMapper.toIsotropic(empty, 480, 640))
    }

    @Test
    fun toIsotropic_preservesDiagonalRightAngleOnPortraitFrames() {
        val matcher = PoseMatcher()
        val frames = listOf(480 to 640, 1080 to 1920)

        for ((width, height) in frames) {
            val scaleX = width.toFloat() / maxOf(width, height).toFloat()
            val scaleY = height.toFloat() / maxOf(width, height).toFloat()

            // True 90-degree diagonal angle in isotropic space centered at (0.5, 0.5).
            val rawA = PoseLandmark(0.5f + 0.1f / scaleX, 0.5f - 0.1f / scaleY)
            val rawB = PoseLandmark(0.5f, 0.5f)
            val rawC = PoseLandmark(0.5f + 0.1f / scaleX, 0.5f + 0.1f / scaleY)

            val rawAngle = matcher.jointAngleDeg(rawA, rawB, rawC)
            assertTrue(
                "Expected raw angle on ${width}x$height to be distorted away from 90°, got $rawAngle",
                abs(rawAngle - 90f) > 10f
            )

            val corrected = CoordMapper.toIsotropic(listOf(rawA, rawB, rawC), width, height)
            val correctedAngle = matcher.jointAngleDeg(corrected[0], corrected[1], corrected[2])
            assertEquals("Isotropic conversion should restore 90° angle on ${width}x$height", 90f, correctedAngle, 0.1f)

            // Center point must remain invariant, and pixel-proportional spacing must match.
            assertEquals(0.5f, corrected[1].x, 0.0001f)
            assertEquals(0.5f, corrected[1].y, 0.0001f)
            val dAB = hypot(corrected[0].x - corrected[1].x, corrected[0].y - corrected[1].y)
            val dBC = hypot(corrected[2].x - corrected[1].x, corrected[2].y - corrected[1].y)
            assertEquals(dAB, dBC, 0.0001f)
        }
    }

    @Test
    fun toIsotropic_scalesLandscapeYAxisCorrectly() {
        val raw = listOf(
            PoseLandmark(0.1f, 0.5f),
            PoseLandmark(0.9f, 0.5f),
            PoseLandmark(0.5f, 0.1f),
            PoseLandmark(0.5f, 0.9f)
        )
        // 4:3 landscape (800x600): scaleX = 1.0, scaleY = 0.75
        val iso = CoordMapper.toIsotropic(raw, 800, 600)
        assertEquals(0.1f, iso[0].x, 0.0001f)
        assertEquals(0.9f, iso[1].x, 0.0001f)
        assertEquals(0.2f, iso[2].y, 0.0001f)
        assertEquals(0.8f, iso[3].y, 0.0001f)
    }

    @Test
    fun exifOrientationToTransform_coversAllExifConstants() {
        val expected = mapOf(
            ExifInterface.ORIENTATION_UNDEFINED to (0f to false),
            ExifInterface.ORIENTATION_NORMAL to (0f to false),
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL to (0f to true),
            ExifInterface.ORIENTATION_ROTATE_180 to (180f to false),
            ExifInterface.ORIENTATION_FLIP_VERTICAL to (180f to true),
            ExifInterface.ORIENTATION_TRANSPOSE to (90f to true),
            ExifInterface.ORIENTATION_ROTATE_90 to (90f to false),
            ExifInterface.ORIENTATION_TRANSVERSE to (270f to true),
            ExifInterface.ORIENTATION_ROTATE_270 to (270f to false),
            99 to (0f to false)
        )

        expected.forEach { (orientation, pair) ->
            val transform = CoordMapper.exifOrientationToTransform(orientation)
            assertEquals("Rotation mismatch for EXIF $orientation", pair.first, transform.rotationDegrees, 0.001f)
            assertEquals("Flip mismatch for EXIF $orientation", pair.second, transform.flipHorizontal)
        }
        assertFalse(CoordMapper.exifOrientationToTransform(ExifInterface.ORIENTATION_NORMAL).flipHorizontal)
    }

    @Test
    fun poseMatcher_withFrameDimensionsRestoresExactScoreOnRectangularFrame() {
        val reference = StarterPoses.all.first()
        val width = 1080
        val height = 1920
        val maxSide = maxOf(width, height).toFloat()
        val scaleX = width / maxSide
        val scaleY = height / maxSide

        // Project the isotropic reference pose into a real 9:16 portrait camera frame.
        val projectedDetected = reference.landmarks.map { lm ->
            lm.copy(
                x = 0.5f + (lm.x - 0.5f) * (1f / scaleX),
                y = 0.5f + (lm.y - 0.5f) * (1f / scaleY),
                visibility = 0.95f,
                presence = 0.95f
            )
        }

        val correctedMatcher = PoseMatcher()
        val correctedResult = correctedMatcher.evaluate(
            detectedRaw = projectedDetected,
            referencePose = reference,
            allowAutoMirror = false,
            imageWidth = width,
            imageHeight = height
        )

        val uncorrectedMatcher = PoseMatcher()
        val uncorrectedResult = uncorrectedMatcher.evaluate(
            detectedRaw = projectedDetected,
            referencePose = reference,
            allowAutoMirror = false,
            imageWidth = 0,
            imageHeight = 0
        )

        assertTrue(
            "Aspect-corrected match should score near 100%, got ${correctedResult.alignmentPercent}%",
            correctedResult.alignmentPercent >= 98
        )
        assertTrue(
            "Aspect-corrected score (${correctedResult.alignmentScore}) should beat skewed score (${uncorrectedResult.alignmentScore})",
            correctedResult.alignmentScore > uncorrectedResult.alignmentScore + 0.05f
        )
    }
}
