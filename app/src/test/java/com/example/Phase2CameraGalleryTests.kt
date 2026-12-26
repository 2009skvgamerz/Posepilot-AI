package com.example

import androidx.exifinterface.media.ExifInterface
import com.example.data.local.PhotoStorageGuards
import com.example.domain.matching.CoordMapper
import com.example.domain.matching.PreviewScaleMode
import com.example.domain.model.LandmarkIndices
import com.example.domain.model.OverlayTransform
import com.example.domain.model.PoseLandmark
import com.example.ui.viewmodel.CameraUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Phase 2 acceptance tests covering CameraX coordinate transforms,
 * rotation/mirroring/aspect-ratio crop math, and local storage path & EXIF guards.
 */
class Phase2CameraGalleryTests {

    @Test
    fun coordMapper_rotationCoversAllCardinalAndWrappedAngles() {
        val x = 0.25f
        val y = 0.10f

        val r0 = CoordMapper.rotateNormalized(x, y, 0)
        assertEquals(0.25f, r0.x, 0.0001f)
        assertEquals(0.10f, r0.y, 0.0001f)

        val r90 = CoordMapper.rotateNormalized(x, y, 90)
        assertEquals(0.90f, r90.x, 0.0001f)
        assertEquals(0.25f, r90.y, 0.0001f)

        val r180 = CoordMapper.rotateNormalized(x, y, 180)
        assertEquals(0.75f, r180.x, 0.0001f)
        assertEquals(0.90f, r180.y, 0.0001f)

        val r270 = CoordMapper.rotateNormalized(x, y, 270)
        assertEquals(0.10f, r270.x, 0.0001f)
        assertEquals(0.75f, r270.y, 0.0001f)

        // Negative & >360 wrap-around equivalence
        val rNeg90 = CoordMapper.rotateNormalized(x, y, -90)
        assertEquals(r270.x, rNeg90.x, 0.0001f)
        assertEquals(r270.y, rNeg90.y, 0.0001f)

        val r450 = CoordMapper.rotateNormalized(x, y, 450)
        assertEquals(r90.x, r450.x, 0.0001f)
        assertEquals(r90.y, r450.y, 0.0001f)

        // Upright dimensions swap on 90/270 only
        assertEquals(480 to 640, CoordMapper.uprightDimensions(640, 480, 90))
        assertEquals(480 to 640, CoordMapper.uprightDimensions(640, 480, 270))
        assertEquals(640 to 480, CoordMapper.uprightDimensions(640, 480, 0))
        assertEquals(640 to 480, CoordMapper.uprightDimensions(640, 480, 180))
    }

    @Test
    fun coordMapper_portraitAndLandscapeFillVsFitAspectCrop() {
        // 3:4 upright camera frame (480x640) shown inside a tall 1080x2400 phone preview
        val edgeLeft = PoseLandmark(0f, 0.5f)
        val edgeRight = PoseLandmark(1f, 0.5f)

        val fillLeft = CoordMapper.mapLandmarkToView(edgeLeft, 480, 640, 1080f, 2400f, false, PreviewScaleMode.FILL_CENTER)
        val fillRight = CoordMapper.mapLandmarkToView(edgeRight, 480, 640, 1080f, 2400f, false, PreviewScaleMode.FILL_CENTER)
        assertTrue("FILL_CENTER must crop width beyond left edge on tall screen", fillLeft.x < 0f)
        assertTrue("FILL_CENTER must crop width beyond right edge on tall screen", fillRight.x > 1080f)
        assertEquals(1200f, fillLeft.y, 0.5f)

        val fitLeft = CoordMapper.mapLandmarkToView(edgeLeft, 480, 640, 1080f, 2400f, false, PreviewScaleMode.FIT_CENTER)
        val fitRight = CoordMapper.mapLandmarkToView(edgeRight, 480, 640, 1080f, 2400f, false, PreviewScaleMode.FIT_CENTER)
        assertEquals(0f, fitLeft.x, 0.5f)
        assertEquals(1080f, fitRight.x, 0.5f)

        // Landscape 4:3 frame (640x480) inside wide 2400x1080 view
        val landTop = CoordMapper.mapLandmarkToView(PoseLandmark(0.5f, 0f), 640, 480, 2400f, 1080f, false, PreviewScaleMode.FILL_CENTER)
        assertTrue("FILL_CENTER crops top vertically on ultra-wide landscape screen", landTop.y < 0f)
        assertEquals(1200f, landTop.x, 0.5f)
    }

    @Test
    fun coordMapper_frontMirrorAndAnatomicalSwapStayConsistent() {
        val sample = MutableList(33) { PoseLandmark(0.5f, 0.5f) }
        sample[LandmarkIndices.LEFT_WRIST] = PoseLandmark(0.2f, 0.4f)
        sample[LandmarkIndices.RIGHT_WRIST] = PoseLandmark(0.8f, 0.6f)

        val mirrored = CoordMapper.mirrorLandmarksAnatomically(sample)
        assertEquals(0.2f, mirrored[LandmarkIndices.LEFT_WRIST].x, 0.0001f)
        assertEquals(0.6f, mirrored[LandmarkIndices.LEFT_WRIST].y, 0.0001f)
        assertEquals(0.8f, mirrored[LandmarkIndices.RIGHT_WRIST].x, 0.0001f)
        assertEquals(0.4f, mirrored[LandmarkIndices.RIGHT_WRIST].y, 0.0001f)

        val viewW = 1080f
        val rear = CoordMapper.mapLandmarkToView(sample[LandmarkIndices.LEFT_WRIST], 480, 640, viewW, 1440f, false)
        val front = CoordMapper.mapLandmarkToView(sample[LandmarkIndices.LEFT_WRIST], 480, 640, viewW, 1440f, true)
        assertEquals(viewW - rear.x, front.x, 0.5f)
    }

    @Test
    fun coordMapper_overlayMirrorScaleAndDragOffset() {
        val pt = PoseLandmark(0.25f, 0.5f)
        val normal = CoordMapper.mapReferencePoseToViewport(pt, 1000f, 1000f, OverlayTransform(mirrored = false))
        val mirrored = CoordMapper.mapReferencePoseToViewport(pt, 1000f, 1000f, OverlayTransform(mirrored = true))
        assertEquals(1000f - normal.x, mirrored.x, 0.5f)
        assertEquals(normal.y, mirrored.y, 0.5f)

        val shifted = CoordMapper.mapReferencePoseToViewport(
            pt,
            1000f,
            1000f,
            OverlayTransform(mirrored = false, offsetX = 40f, offsetY = -25f)
        )
        assertEquals(normal.x + 40f, shifted.x, 0.5f)
        assertEquals(normal.y - 25f, shifted.y, 0.5f)
    }

    @Test
    fun photoStorageGuards_blocksPathTraversalAndPrefixSpoofing() {
        val tempRoot = Files.createTempDirectory("posepilot_guard_test").toFile()
        try {
            val photosDir = File(tempRoot, "photos").apply { mkdirs() }
            val evilSibling = File(tempRoot, "photos_evil").apply { mkdirs() }

            val validPhoto = File(photosDir, "POSEPILOT_20261225_120000_000.jpg")
            val traversal = File(photosDir, "../photos_evil/leak.jpg")
            val siblingDirect = File(evilSibling, "leak.jpg")

            assertTrue(PhotoStorageGuards.isPathInsideDir(photosDir, validPhoto))
            assertFalse("Traversal via .. must be rejected", PhotoStorageGuards.isPathInsideDir(photosDir, traversal))
            assertFalse("Prefix sibling dir must be rejected", PhotoStorageGuards.isPathInsideDir(photosDir, siblingDirect))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun photoStorageGuards_exifSwapAndStorageBoundariesAndFileName() {
        assertEquals(3000 to 4000, PhotoStorageGuards.swapDimensionsForExif(4000, 3000, ExifInterface.ORIENTATION_ROTATE_90))
        assertEquals(3000 to 4000, PhotoStorageGuards.swapDimensionsForExif(4000, 3000, ExifInterface.ORIENTATION_ROTATE_270))
        assertEquals(4000 to 3000, PhotoStorageGuards.swapDimensionsForExif(4000, 3000, ExifInterface.ORIENTATION_NORMAL))
        assertEquals(4000 to 3000, PhotoStorageGuards.swapDimensionsForExif(4000, 3000, ExifInterface.ORIENTATION_ROTATE_180))
        assertEquals(0 to 0, PhotoStorageGuards.swapDimensionsForExif(-10, -5, ExifInterface.ORIENTATION_NORMAL))

        val minBytes = 25L * 1024L * 1024L
        assertFalse(PhotoStorageGuards.hasEnoughBytes(0L, minBytes))
        assertFalse(PhotoStorageGuards.hasEnoughBytes(minBytes - 1L, minBytes))
        assertTrue(PhotoStorageGuards.hasEnoughBytes(minBytes, minBytes))

        val name = PhotoStorageGuards.buildExportFileName(1_766_620_800_000L)
        assertTrue(name.startsWith("PosePilot_") && name.endsWith(".jpg"))
    }

    @Test
    fun cameraUiState_defaultsShutterDisabledUntilCameraReady() {
        val state = CameraUiState()
        assertFalse("Shutter must stay disabled until CameraX bind reports capabilities", state.cameraReady)
        assertEquals(null, state.cameraBindError)
    }
}
