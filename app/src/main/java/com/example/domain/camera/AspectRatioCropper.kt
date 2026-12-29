package com.example.domain.camera

import com.example.domain.model.AspectRatioOption
import kotlin.math.roundToInt

/**
 * Pixel-space crop rectangle inside an image.
 */
data class PixelCropRect(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int
) {
    val right: Int get() = left + width
    val bottom: Int get() = top + height

    fun isFullImage(imageWidth: Int, imageHeight: Int): Boolean =
        left == 0 && top == 0 && width == imageWidth && height == imageHeight
}

/**
 * Normalized [0..1] crop rectangle inside an upright frame.
 */
data class NormalizedCropRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0.001f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.001f)

    fun isFullFrame(): Boolean =
        left <= 0.001f && top <= 0.001f && right >= 0.999f && bottom >= 0.999f

    companion object {
        val FULL = NormalizedCropRect(0f, 0f, 1f, 1f)
    }
}

/**
 * Pure-Kotlin aspect ratio crop math used identically by live preview masks,
 * live framing warnings, and EXIF-safe BitmapRegionDecoder JPEG cropping.
 */
object AspectRatioCropper {

    /**
     * Target width/height ratio accounting for frame orientation:
     * in portrait (height >= width), 16:9 means a 9:16 vertical crop and 4:3 means 3:4.
     */
    fun targetAspect(frameWidth: Int, frameHeight: Int, ratio: AspectRatioOption): Float {
        val isPortrait = frameHeight >= frameWidth
        return when (ratio) {
            AspectRatioOption.RATIO_4_3 -> if (isPortrait) 3f / 4f else 4f / 3f
            AspectRatioOption.RATIO_16_9 -> if (isPortrait) 9f / 16f else 16f / 9f
            AspectRatioOption.RATIO_1_1 -> 1f
        }
    }

    /**
     * Computes a centered pixel crop rectangle inside an upright image of size [srcWidth] x [srcHeight].
     */
    fun computeUprightCropRect(
        srcWidth: Int,
        srcHeight: Int,
        ratio: AspectRatioOption
    ): PixelCropRect {
        if (srcWidth <= 0 || srcHeight <= 0) {
            return PixelCropRect(0, 0, srcWidth.coerceAtLeast(0), srcHeight.coerceAtLeast(0))
        }
        val target = targetAspect(srcWidth, srcHeight, ratio)
        val current = srcWidth.toFloat() / srcHeight.toFloat()
        return if (current > target + 0.002f) {
            val cropW = (srcHeight * target).roundToInt().coerceIn(1, srcWidth)
            val left = ((srcWidth - cropW) / 2).coerceIn(0, srcWidth - cropW)
            PixelCropRect(left = left, top = 0, width = cropW, height = srcHeight)
        } else if (current < target - 0.002f) {
            val cropH = (srcWidth / target).roundToInt().coerceIn(1, srcHeight)
            val top = ((srcHeight - cropH) / 2).coerceIn(0, srcHeight - cropH)
            PixelCropRect(left = 0, top = top, width = srcWidth, height = cropH)
        } else {
            PixelCropRect(left = 0, top = 0, width = srcWidth, height = srcHeight)
        }
    }

    /**
     * Returns the normalized [0..1] crop region inside an upright frame of size [frameWidth] x [frameHeight].
     */
    fun computeNormalizedCrop(
        frameWidth: Int,
        frameHeight: Int,
        ratio: AspectRatioOption
    ): NormalizedCropRect {
        if (frameWidth <= 0 || frameHeight <= 0) return NormalizedCropRect.FULL
        val px = computeUprightCropRect(frameWidth, frameHeight, ratio)
        val w = frameWidth.toFloat()
        val h = frameHeight.toFloat()
        return NormalizedCropRect(
            left = (px.left / w).coerceIn(0f, 1f),
            top = (px.top / h).coerceIn(0f, 1f),
            right = (px.right / w).coerceIn(0f, 1f),
            bottom = (px.bottom / h).coerceIn(0f, 1f)
        )
    }

    /**
     * Maps an upright-image crop rectangle back into raw encoded JPEG coordinates
     * so BitmapRegionDecoder can decode ONLY the needed region while keeping the
     * original EXIF orientation tag intact.
     *
     * Supports all 8 EXIF orientation constants (1..8).
     */
    fun rawCropFromUpright(
        rawWidth: Int,
        rawHeight: Int,
        uprightCrop: PixelCropRect,
        exifOrientation: Int
    ): PixelCropRect {
        if (rawWidth <= 0 || rawHeight <= 0) {
            return PixelCropRect(0, 0, rawWidth.coerceAtLeast(0), rawHeight.coerceAtLeast(0))
        }
        val u0 = uprightCrop.left
        val u1 = uprightCrop.right
        val v0 = uprightCrop.top
        val v1 = uprightCrop.bottom

        val (rLeft, rTop, rRight, rBottom) = when (exifOrientation) {
            2 -> listOf(rawWidth - u1, v0, rawWidth - u0, v1)                   // FLIP_HORIZONTAL
            3 -> listOf(rawWidth - u1, rawHeight - v1, rawWidth - u0, rawHeight - v0) // ROTATE_180
            4 -> listOf(u0, rawHeight - v1, u1, rawHeight - v0)                  // FLIP_VERTICAL
            5 -> listOf(v0, u0, v1, u1)                                          // TRANSPOSE
            6 -> listOf(v0, rawHeight - u1, v1, rawHeight - u0)                  // ROTATE_90 CW
            7 -> listOf(rawWidth - v1, rawHeight - u1, rawWidth - v0, rawHeight - u0) // TRANSVERSE
            8 -> listOf(rawWidth - v1, u0, rawWidth - v0, u1)                    // ROTATE_270 CW
            else -> listOf(u0, v0, u1, v1)                                       // NORMAL / UNDEFINED
        }

        val left = rLeft.coerceIn(0, rawWidth - 1)
        val top = rTop.coerceIn(0, rawHeight - 1)
        val right = rRight.coerceIn(left + 1, rawWidth)
        val bottom = rBottom.coerceIn(top + 1, rawHeight)
        return PixelCropRect(left = left, top = top, width = right - left, height = bottom - top)
    }

    /**
     * Remaps a coordinate value from full-frame [0..1] into crop-relative [0..1].
     */
    fun toCropRelative(value: Float, start: Float, end: Float): Float {
        val span = (end - start).coerceAtLeast(0.001f)
        return (value - start) / span
    }

    /**
     * Computes the next aspect ratio when cycling through 4:3 -> 16:9 -> 1:1 -> 4:3.
     */
    fun nextRatio(current: AspectRatioOption): AspectRatioOption = when (current) {
        AspectRatioOption.RATIO_4_3 -> AspectRatioOption.RATIO_16_9
        AspectRatioOption.RATIO_16_9 -> AspectRatioOption.RATIO_1_1
        AspectRatioOption.RATIO_1_1 -> AspectRatioOption.RATIO_4_3
    }
}
