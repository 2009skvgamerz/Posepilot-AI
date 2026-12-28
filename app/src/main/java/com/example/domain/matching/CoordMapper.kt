package com.example.domain.matching

import com.example.domain.model.OverlayTransform
import com.example.domain.model.PoseLandmark
import kotlin.math.max
import kotlin.math.min

enum class PreviewScaleMode {
    FILL_CENTER,
    FIT_CENTER
}

data class MappedPoint(val x: Float, val y: Float)

/**
 * Dedicated camera coordinate transformation engine.
 * Single source of truth mapping MediaPipe normalized image coordinates [0..1]
 * through sensor rotation, front-camera mirroring, PreviewView aspect-ratio cropping,
 * and optional user overlay transforms (scale, offset, mirror).
 */
object CoordMapper {

    /**
     * Maps a normalized camera-space landmark into view pixel coordinates matching PreviewView.
     *
     * @param landmark normalized MediaPipe point [0..1] in upright image space (post-rotation)
     * @param imageWidth width of upright analyzed frame (after rotation degrees applied)
     * @param imageHeight height of upright analyzed frame (after rotation degrees applied)
     * @param viewWidth rendered PreviewView width in px
     * @param viewHeight rendered PreviewView height in px
     * @param isFrontCamera true to mirror horizontally for selfie viewfinder parity
     * @param scaleMode matches PreviewView.ScaleType (FILL_CENTER or FIT_CENTER)
     */
    fun mapLandmarkToView(
        landmark: PoseLandmark,
        imageWidth: Int,
        imageHeight: Int,
        viewWidth: Float,
        viewHeight: Float,
        isFrontCamera: Boolean,
        scaleMode: PreviewScaleMode = PreviewScaleMode.FILL_CENTER
    ): MappedPoint {
        if (imageWidth <= 0 || imageHeight <= 0 || viewWidth <= 0f || viewHeight <= 0f) {
            return MappedPoint(landmark.x * viewWidth, landmark.y * viewHeight)
        }

        val normalizedX = if (isFrontCamera) 1f - landmark.x else landmark.x
        val normalizedY = landmark.y

        val imgW = imageWidth.toFloat()
        val imgH = imageHeight.toFloat()
        val scale = when (scaleMode) {
            PreviewScaleMode.FILL_CENTER -> max(viewWidth / imgW, viewHeight / imgH)
            PreviewScaleMode.FIT_CENTER -> min(viewWidth / imgW, viewHeight / imgH)
        }

        val scaledW = imgW * scale
        val scaledH = imgH * scale
        val offsetX = (viewWidth - scaledW) * 0.5f
        val offsetY = (viewHeight - scaledH) * 0.5f

        return MappedPoint(
            x = offsetX + normalizedX * scaledW,
            y = offsetY + normalizedY * scaledH
        )
    }

    /**
     * Rotates a raw sensor-space normalized coordinate clockwise by [rotationDegrees]
     * (0, 90, 180, 270) to match upright display orientation.
     */
    fun rotateNormalized(x: Float, y: Float, rotationDegrees: Int): MappedPoint {
        val deg = ((rotationDegrees % 360) + 360) % 360
        return when (deg) {
            90 -> MappedPoint(1f - y, x)
            180 -> MappedPoint(1f - x, 1f - y)
            270 -> MappedPoint(y, 1f - x)
            else -> MappedPoint(x, y)
        }
    }

    /**
     * Computes upright image dimensions after applying camera rotation.
     */
    fun uprightDimensions(srcWidth: Int, srcHeight: Int, rotationDegrees: Int): Pair<Int, Int> {
        val deg = ((rotationDegrees % 360) + 360) % 360
        return if (deg == 90 || deg == 270) srcHeight to srcWidth else srcWidth to srcHeight
    }

    /**
     * Applies user overlay adjustments (mirror, scale around center, drag offset in px)
     * to a reference pose landmark inside a target viewport rectangle.
     */
    fun mapReferencePoseToViewport(
        landmark: PoseLandmark,
        canvasWidth: Float,
        canvasHeight: Float,
        transform: OverlayTransform = OverlayTransform(),
        paddingFraction: Float = 0.08f
    ): MappedPoint {
        val usableW = canvasWidth * (1f - paddingFraction * 2f)
        val usableH = canvasHeight * (1f - paddingFraction * 2f)
        val side = min(usableW, usableH)
        val originX = (canvasWidth - side) * 0.5f
        val originY = (canvasHeight - side) * 0.5f

        val lx = if (transform.mirrored) 1f - landmark.x else landmark.x
        val ly = landmark.y

        val cx = canvasWidth * 0.5f
        val cy = canvasHeight * 0.5f

        val rawX = originX + lx * side
        val rawY = originY + ly * side

        return MappedPoint(
            x = cx + (rawX - cx) * transform.scale + transform.offsetX,
            y = cy + (rawY - cy) * transform.scale + transform.offsetY
        )
    }

    /**
     * Horizontally mirrors a list of landmarks around x = 0.5.
     * Note: also swaps left/right anatomical indices when comparing pose symmetry.
     */
    fun mirrorLandmarksAnatomically(landmarks: List<PoseLandmark>): List<PoseLandmark> {
        if (landmarks.size < 33) return landmarks.map { it.copy(x = 1f - it.x) }
        val result = landmarks.map { it.copy(x = 1f - it.x) }.toMutableList()
        val swapPairs = listOf(
            1 to 4, 2 to 5, 3 to 6, 7 to 8, 9 to 10,
            11 to 12, 13 to 14, 15 to 16, 17 to 18, 19 to 20, 21 to 22,
            23 to 24, 25 to 26, 27 to 28, 29 to 30, 31 to 32
        )
        for ((a, b) in swapPairs) {
            val tmp = result[a]
            result[a] = result[b]
            result[b] = tmp
        }
        return result
    }

    data class ExifTransform(val rotationDegrees: Float, val flipHorizontal: Boolean)

    /**
     * Converts normalized [0..1] image-space landmarks from a rectangular frame
     * into isotropic square coordinates (1 unit X == 1 unit Y in real pixels).
     * Fixes skewed joint angles, torso ratios, and imported pose overlay shapes.
     */
    fun toIsotropic(
        landmarks: List<PoseLandmark>,
        imageWidth: Int,
        imageHeight: Int
    ): List<PoseLandmark> {
        if (landmarks.isEmpty() || imageWidth <= 0 || imageHeight <= 0 || imageWidth == imageHeight) {
            return landmarks
        }
        val maxSide = max(imageWidth, imageHeight).toFloat()
        val scaleX = imageWidth.toFloat() / maxSide
        val scaleY = imageHeight.toFloat() / maxSide
        return landmarks.map { lm ->
            lm.copy(
                x = 0.5f + (lm.x - 0.5f) * scaleX,
                y = 0.5f + (lm.y - 0.5f) * scaleY
            )
        }
    }

    /**
     * Maps an Android ExifInterface orientation constant into upright clockwise rotation
     * and optional horizontal flip flags.
     */
    fun exifOrientationToTransform(exifOrientation: Int): ExifTransform = when (exifOrientation) {
        2 -> ExifTransform(0f, true)      // ORIENTATION_FLIP_HORIZONTAL
        3 -> ExifTransform(180f, false)   // ORIENTATION_ROTATE_180
        4 -> ExifTransform(180f, true)    // ORIENTATION_FLIP_VERTICAL
        5 -> ExifTransform(90f, true)     // ORIENTATION_TRANSPOSE
        6 -> ExifTransform(90f, false)    // ORIENTATION_ROTATE_90
        7 -> ExifTransform(270f, true)    // ORIENTATION_TRANSVERSE
        8 -> ExifTransform(270f, false)   // ORIENTATION_ROTATE_270
        else -> ExifTransform(0f, false)  // ORIENTATION_NORMAL / UNDEFINED
    }
}
