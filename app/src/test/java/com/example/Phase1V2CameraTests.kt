package com.example

import com.example.domain.camera.AspectRatioCropper
import com.example.domain.camera.NormalizedCropRect
import com.example.domain.camera.PixelCropRect
import com.example.domain.matching.CoordMapper
import com.example.domain.matching.PreviewScaleMode
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.LandmarkIndices
import com.example.domain.model.NormalizedRect
import com.example.domain.model.PoseLandmark
import com.example.domain.photography.CompositionAnalyzer
import com.example.domain.photography.GroupFramingEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase1V2CameraTests {

    @Test
    fun aspectRatioCycleWrapsCleanly() {
        assertEquals(AspectRatioOption.RATIO_16_9, AspectRatioCropper.nextRatio(AspectRatioOption.RATIO_4_3))
        assertEquals(AspectRatioOption.RATIO_1_1, AspectRatioCropper.nextRatio(AspectRatioOption.RATIO_16_9))
        assertEquals(AspectRatioOption.RATIO_4_3, AspectRatioCropper.nextRatio(AspectRatioOption.RATIO_1_1))
    }

    @Test
    fun portraitCropTreats16By9AsVertical9By16() {
        val full = AspectRatioCropper.computeUprightCropRect(3000, 4000, AspectRatioOption.RATIO_4_3)
        assertTrue(full.isFullImage(3000, 4000))

        val portrait169 = AspectRatioCropper.computeUprightCropRect(3000, 4000, AspectRatioOption.RATIO_16_9)
        assertEquals(4000, portrait169.height)
        assertEquals(2250, portrait169.width)
        assertEquals(375, portrait169.left)
        assertEquals(0, portrait169.top)

        val square = AspectRatioCropper.computeUprightCropRect(3000, 4000, AspectRatioOption.RATIO_1_1)
        assertEquals(3000, square.width)
        assertEquals(3000, square.height)
        assertEquals(0, square.left)
        assertEquals(500, square.top)
    }

    @Test
    fun landscapeCropUsesHorizontal16By9AndCenteredSquare() {
        val full = AspectRatioCropper.computeUprightCropRect(4000, 3000, AspectRatioOption.RATIO_4_3)
        assertTrue(full.isFullImage(4000, 3000))

        val wide = AspectRatioCropper.computeUprightCropRect(4000, 3000, AspectRatioOption.RATIO_16_9)
        assertEquals(4000, wide.width)
        assertEquals(2250, wide.height)
        assertEquals(0, wide.left)
        assertEquals(375, wide.top)

        val square = AspectRatioCropper.computeUprightCropRect(4000, 3000, AspectRatioOption.RATIO_1_1)
        assertEquals(3000, square.width)
        assertEquals(3000, square.height)
        assertEquals(500, square.left)
        assertEquals(0, square.top)
    }

    @Test
    fun normalizedCropAndToCropRelativeMatchExpectedBounds() {
        val norm = AspectRatioCropper.computeNormalizedCrop(3000, 4000, AspectRatioOption.RATIO_1_1)
        assertEquals(0f, norm.left, 0.001f)
        assertEquals(0.125f, norm.top, 0.001f)
        assertEquals(1f, norm.right, 0.001f)
        assertEquals(0.875f, norm.bottom, 0.001f)

        assertEquals(0f, AspectRatioCropper.toCropRelative(0.125f, norm.top, norm.bottom), 0.001f)
        assertEquals(0.5f, AspectRatioCropper.toCropRelative(0.5f, norm.top, norm.bottom), 0.001f)
        assertEquals(1f, AspectRatioCropper.toCropRelative(0.875f, norm.top, norm.bottom), 0.001f)
    }

    @Test
    fun rawCropFromUprightStaysInBoundsAndMatchesAll8ExifOrientations() {
        for (orientation in 1..8) {
            val swapsAxes = orientation in 5..8
            val rawW = if (swapsAxes) 4000 else 3000
            val rawH = if (swapsAxes) 3000 else 4000
            val uprightCrop = PixelCropRect(left = 375, top = 0, width = 2250, height = 4000)

            val raw = AspectRatioCropper.rawCropFromUpright(rawW, rawH, uprightCrop, orientation)
            assertTrue("orientation $orientation left>=0", raw.left >= 0)
            assertTrue("orientation $orientation top>=0", raw.top >= 0)
            assertTrue("orientation $orientation right<=rawW", raw.right <= rawW)
            assertTrue("orientation $orientation bottom<=rawH", raw.bottom <= rawH)

            if (swapsAxes) {
                assertEquals("orientation $orientation width", 4000, raw.width)
                assertEquals("orientation $orientation height", 2250, raw.height)
            } else {
                assertEquals("orientation $orientation width", 2250, raw.width)
                assertEquals("orientation $orientation height", 4000, raw.height)
            }
        }

        // Verify exact asymmetric mapping for ROTATE_90 (orientation 6)
        val raw6 = AspectRatioCropper.rawCropFromUpright(
            rawWidth = 4000,
            rawHeight = 3000,
            uprightCrop = PixelCropRect(left = 100, top = 200, width = 1000, height = 1500),
            exifOrientation = 6
        )
        assertEquals(200, raw6.left)
        assertEquals(1900, raw6.top)
        assertEquals(1500, raw6.width)
        assertEquals(1000, raw6.height)

        // Verify exact asymmetric mapping for ROTATE_270 (orientation 8)
        val raw8 = AspectRatioCropper.rawCropFromUpright(
            rawWidth = 4000,
            rawHeight = 3000,
            uprightCrop = PixelCropRect(left = 100, top = 200, width = 1000, height = 1500),
            exifOrientation = 8
        )
        assertEquals(2300, raw8.left)
        assertEquals(100, raw8.top)
        assertEquals(1500, raw8.width)
        assertEquals(1000, raw8.height)
    }

    @Test
    fun coordMapperFitCenterFitsFullFrameInsideTallView() {
        val topLeft = CoordMapper.mapLandmarkToView(
            PoseLandmark(0f, 0f),
            imageWidth = 3000,
            imageHeight = 4000,
            viewWidth = 1080f,
            viewHeight = 2400f,
            isFrontCamera = false,
            scaleMode = PreviewScaleMode.FIT_CENTER
        )
        val bottomRight = CoordMapper.mapLandmarkToView(
            PoseLandmark(1f, 1f),
            imageWidth = 3000,
            imageHeight = 4000,
            viewWidth = 1080f,
            viewHeight = 2400f,
            isFrontCamera = false,
            scaleMode = PreviewScaleMode.FIT_CENTER
        )
        assertEquals(0f, topLeft.x, 0.5f)
        assertEquals(1080f, bottomRight.x, 0.5f)
        // 1080 * 4/3 = 1440px tall centered in 2400px -> (2400 - 1440) / 2 = 480px letterbox
        assertEquals(480f, topLeft.y, 0.5f)
        assertEquals(1920f, bottomRight.y, 0.5f)
    }

    @Test
    fun compositionAnalyzerUsesCropRectForEdgeWarningsWhileKeepingFullFrameBox() {
        val landmarks = MutableList(33) { PoseLandmark(0.5f, 0.5f, visibility = 0.95f) }
        // Subject nose at y=0.14 is fine in full 3:4 frame, but clipped in 1:1 crop [0.125..0.875]
        // crop-relative nose = (0.14 - 0.125) / 0.75 = 0.02 < 0.055 -> headCutOff!
        landmarks[LandmarkIndices.NOSE] = PoseLandmark(0.5f, 0.14f, visibility = 0.95f)
        landmarks[LandmarkIndices.LEFT_SHOULDER] = PoseLandmark(0.4f, 0.30f, visibility = 0.95f)
        landmarks[LandmarkIndices.RIGHT_SHOULDER] = PoseLandmark(0.6f, 0.30f, visibility = 0.95f)
        landmarks[LandmarkIndices.LEFT_HIP] = PoseLandmark(0.42f, 0.60f, visibility = 0.95f)
        landmarks[LandmarkIndices.RIGHT_HIP] = PoseLandmark(0.58f, 0.60f, visibility = 0.95f)
        landmarks[LandmarkIndices.LEFT_ANKLE] = PoseLandmark(0.42f, 0.80f, visibility = 0.95f)
        landmarks[LandmarkIndices.RIGHT_ANKLE] = PoseLandmark(0.58f, 0.80f, visibility = 0.95f)

        val fullMetrics = CompositionAnalyzer.analyze(
            landmarks = landmarks,
            meanLuminance = 128f,
            horizonRollDeg = 0f,
            cropRect = NormalizedCropRect.FULL
        )
        assertFalse(fullMetrics.headCutOff)

        val squareCrop = AspectRatioCropper.computeNormalizedCrop(3000, 4000, AspectRatioOption.RATIO_1_1)
        val croppedMetrics = CompositionAnalyzer.analyze(
            landmarks = landmarks,
            meanLuminance = 128f,
            horizonRollDeg = 0f,
            cropRect = squareCrop
        )
        assertTrue(croppedMetrics.headCutOff)
        // Subject bounding box remains in full-frame coordinates for FIT_CENTER overlay parity.
        assertEquals(fullMetrics.subjectTop, croppedMetrics.subjectTop, 0.001f)
        assertEquals(fullMetrics.subjectBottom, croppedMetrics.subjectBottom, 0.001f)
    }

    @Test
    fun groupFramingEvaluatorDetectsClippingAgainstActiveCrop() {
        val box = NormalizedRect(left = 0.25f, top = 0.08f, right = 0.55f, bottom = 0.72f)
        assertFalse(GroupFramingEvaluator.isClipped(box, NormalizedCropRect.FULL))

        val squareCrop = AspectRatioCropper.computeNormalizedCrop(3000, 4000, AspectRatioOption.RATIO_1_1)
        assertTrue(GroupFramingEvaluator.isClipped(box, squareCrop))

        val person = MutableList(33) { PoseLandmark(0.4f, 0.4f, visibility = 0.95f) }
        person[LandmarkIndices.NOSE] = PoseLandmark(0.4f, 0.08f, visibility = 0.95f)
        person[LandmarkIndices.LEFT_SHOULDER] = PoseLandmark(0.3f, 0.22f, visibility = 0.95f)
        person[LandmarkIndices.RIGHT_SHOULDER] = PoseLandmark(0.5f, 0.22f, visibility = 0.95f)
        person[LandmarkIndices.LEFT_HIP] = PoseLandmark(0.32f, 0.48f, visibility = 0.95f)
        person[LandmarkIndices.RIGHT_HIP] = PoseLandmark(0.48f, 0.48f, visibility = 0.95f)
        person[LandmarkIndices.LEFT_ANKLE] = PoseLandmark(0.32f, 0.70f, visibility = 0.95f)
        person[LandmarkIndices.RIGHT_ANKLE] = PoseLandmark(0.48f, 0.70f, visibility = 0.95f)

        val eval = GroupFramingEvaluator.evaluate(
            confirmedPoses = listOf(person),
            expectedPeople = 2,
            cropRect = squareCrop
        )
        assertEquals(1, eval.result.clippedCount)
    }
}
