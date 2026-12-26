package com.example.domain.gallery

import com.example.domain.model.BestShotMetrics
import kotlin.math.abs

/**
 * Pure technical image quality evaluator for Best-Shot burst selection.
 * Scores ONLY technical properties: sharpness (Laplacian variance),
 * exposure balance (luminance spread & clipping), and framing completeness.
 * Never evaluates people, faces, or appearance.
 */
object BestShotEvaluator {

    /**
     * Computes Laplacian variance on a grayscale luminance grid [width x height], values 0..255.
     */
    fun computeLaplacianVariance(luma: ByteArray, width: Int, height: Int): Float {
        if (width < 3 || height < 3 || luma.size < width * height) return 0f
        var sum = 0.0
        var sumSq = 0.0
        var count = 0

        for (y in 1 until height - 1) {
            val row = y * width
            for (x in 1 until width - 1) {
                val center = luma[row + x].toInt() and 0xFF
                val up = luma[row - width + x].toInt() and 0xFF
                val down = luma[row + width + x].toInt() and 0xFF
                val left = luma[row + x - 1].toInt() and 0xFF
                val right = luma[row + x + 1].toInt() and 0xFF
                val lap = (up + down + left + right - 4 * center).toDouble()
                sum += lap
                sumSq += lap * lap
                count++
            }
        }
        if (count == 0) return 0f
        val mean = sum / count
        return ((sumSq / count) - mean * mean).coerceAtLeast(0.0).toFloat()
    }

    /**
     * Scores exposure from 0..100 based on distance from target mid-tone (128)
     * and penalty for clipped darks (<10) or blown highlights (>246).
     */
    fun computeExposureScore(luma: ByteArray): Float {
        if (luma.isEmpty()) return 0f
        var sum = 0.0
        var clipped = 0
        for (b in luma) {
            val v = b.toInt() and 0xFF
            sum += v
            if (v < 10 || v > 246) clipped++
        }
        val mean = (sum / luma.size).toFloat()
        val meanScore = (100f - abs(mean - 128f) * 0.9f).coerceIn(0f, 100f)
        val clipRatio = clipped.toFloat() / luma.size.toFloat()
        val clipPenalty = (clipRatio * 120f).coerceIn(0f, 60f)
        return (meanScore - clipPenalty).coerceIn(0f, 100f)
    }

    fun evaluate(
        luma: ByteArray,
        width: Int,
        height: Int,
        framingCompleteness: Float = 0.8f
    ): BestShotMetrics {
        val rawVariance = computeLaplacianVariance(luma, width, height)
        // Map typical mobile Laplacian variance (0..1800) to 0..100 softly.
        val sharpness = (rawVariance / 12f).coerceIn(0f, 100f)
        val exposure = computeExposureScore(luma)
        val framing = (framingCompleteness * 100f).coerceIn(0f, 100f)
        val total = sharpness * 0.45f + exposure * 0.30f + framing * 0.25f

        return BestShotMetrics(
            sharpnessScore = sharpness,
            exposureScore = exposure,
            framingScore = framing,
            totalScore = total
        )
    }

    /**
     * Returns index of the highest-scoring technical shot.
     */
    fun pickBestIndex(candidates: List<BestShotMetrics>): Int {
        if (candidates.isEmpty()) return -1
        return candidates.indices.maxByOrNull { candidates[it].totalScore } ?: 0
    }
}
