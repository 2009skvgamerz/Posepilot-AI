package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.domain.matching.CoordMapper
import com.example.domain.matching.HumanPresenceValidator
import com.example.domain.matching.MappedPoint
import com.example.domain.matching.PreviewScaleMode
import com.example.domain.model.LandmarkIndices
import com.example.domain.model.OverlayStyle
import com.example.domain.model.OverlayTransform
import com.example.domain.model.PoseLandmark
import com.example.ui.theme.AlignmentAlmost
import com.example.ui.theme.AlignmentReady
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

private data class LimbSpec(val a: Int, val b: Int, val thicknessFactor: Float)
private data class ArcSpec(val a: Int, val b: Int, val c: Int)

private val SILHOUETTE_LIMB_SPECS = listOf(
    LimbSpec(LandmarkIndices.LEFT_SHOULDER, LandmarkIndices.LEFT_ELBOW, 0.92f),
    LimbSpec(LandmarkIndices.LEFT_ELBOW, LandmarkIndices.LEFT_WRIST, 0.72f),
    LimbSpec(LandmarkIndices.RIGHT_SHOULDER, LandmarkIndices.RIGHT_ELBOW, 0.92f),
    LimbSpec(LandmarkIndices.RIGHT_ELBOW, LandmarkIndices.RIGHT_WRIST, 0.72f),
    LimbSpec(LandmarkIndices.LEFT_HIP, LandmarkIndices.LEFT_KNEE, 1.18f),
    LimbSpec(LandmarkIndices.LEFT_KNEE, LandmarkIndices.LEFT_ANKLE, 0.90f),
    LimbSpec(LandmarkIndices.RIGHT_HIP, LandmarkIndices.RIGHT_KNEE, 1.18f),
    LimbSpec(LandmarkIndices.RIGHT_KNEE, LandmarkIndices.RIGHT_ANKLE, 0.90f)
)

private val JOINT_ARC_SPECS = listOf(
    ArcSpec(LandmarkIndices.LEFT_SHOULDER, LandmarkIndices.LEFT_ELBOW, LandmarkIndices.LEFT_WRIST),
    ArcSpec(LandmarkIndices.RIGHT_SHOULDER, LandmarkIndices.RIGHT_ELBOW, LandmarkIndices.RIGHT_WRIST),
    ArcSpec(LandmarkIndices.LEFT_HIP, LandmarkIndices.LEFT_KNEE, LandmarkIndices.LEFT_ANKLE),
    ArcSpec(LandmarkIndices.RIGHT_HIP, LandmarkIndices.RIGHT_KNEE, LandmarkIndices.RIGHT_ANKLE)
)

/**
 * Renders a validated pose reference or live detected skeleton in one of
 * three genuinely distinct minimalist vector styles:
 *  1. SKELETON: crisp connected structural bone segments + head ring
 *  2. SILHOUETTE: anatomically proportioned tapered limb capsules + filled torso contour
 *  3. JOINT_POINT: minimalist floating joint rings, target cores, and subtle angle arcs
 */
@Composable
fun PoseFigureCanvas(
    landmarks: List<PoseLandmark>,
    modifier: Modifier = Modifier,
    style: OverlayStyle = OverlayStyle.SKELETON,
    color: Color = MaterialTheme.colorScheme.primary,
    secondaryColor: Color = Color.White,
    transform: OverlayTransform = OverlayTransform(),
    highlightedJoints: Set<Int> = emptySet(),
    warningJoints: Set<Int> = emptySet(),
    showSubtleGrid: Boolean = false,
    paddingFraction: Float = 0.08f,
    isLiveMapped: Boolean = false,
    imageWidth: Int = 0,
    imageHeight: Int = 0,
    isFrontCamera: Boolean = false,
    minVisibility: Float = HumanPresenceValidator.DEFAULT_MIN_CONFIDENCE,
    scaleMode: PreviewScaleMode = PreviewScaleMode.FIT_CENTER,
    extraFigures: List<List<PoseLandmark>> = emptyList()
) {
    val torsoPath = remember { Path() }
    Canvas(modifier = modifier) {
        if (showSubtleGrid) {
            val gridColor = Color.White.copy(alpha = 0.05f)
            drawLine(gridColor, Offset(size.width * 0.5f, 0f), Offset(size.width * 0.5f, size.height), 1f)
            drawLine(gridColor, Offset(0f, size.height * 0.33f), Offset(size.width, size.height * 0.33f), 1f)
            drawLine(gridColor, Offset(0f, size.height * 0.66f), Offset(size.width, size.height * 0.66f), 1f)
        }

        if (landmarks.size < 33) return@Canvas
        val alpha = transform.opacity.coerceIn(0.15f, 1f)

        val mapPt: (Int) -> MappedPoint? = { idx ->
            val lm = landmarks[idx]
            if (isLiveMapped && HumanPresenceValidator.effectiveConfidence(lm) < minVisibility) {
                null
            } else if (isLiveMapped) {
                CoordMapper.mapLandmarkToView(
                    landmark = lm,
                    imageWidth = imageWidth,
                    imageHeight = imageHeight,
                    viewWidth = size.width,
                    viewHeight = size.height,
                    isFrontCamera = isFrontCamera,
                    scaleMode = scaleMode
                )
            } else {
                CoordMapper.mapReferencePoseToViewport(
                    landmark = lm,
                    canvasWidth = size.width,
                    canvasHeight = size.height,
                    transform = transform,
                    paddingFraction = paddingFraction
                )
            }
        }

        val scaleUnit = min(size.width, size.height) * if (isLiveMapped) 1f else transform.scale.coerceIn(0.5f, 2f)

        val allFigures = if (extraFigures.isEmpty()) {
            listOf(landmarks)
        } else {
            listOf(landmarks) + extraFigures
        }

        allFigures.forEachIndexed { figIndex, figLandmarks ->
            if (figLandmarks.size < 33) return@forEachIndexed
            val figMapPt: (Int) -> MappedPoint? = { idx ->
                val lm = figLandmarks[idx]
                if (isLiveMapped && HumanPresenceValidator.effectiveConfidence(lm) < minVisibility) {
                    null
                } else if (isLiveMapped) {
                    CoordMapper.mapLandmarkToView(
                        landmark = lm,
                        imageWidth = imageWidth,
                        imageHeight = imageHeight,
                        viewWidth = size.width,
                        viewHeight = size.height,
                        isFrontCamera = isFrontCamera,
                        scaleMode = scaleMode
                    )
                } else {
                    CoordMapper.mapReferencePoseToViewport(
                        landmark = lm,
                        canvasWidth = size.width,
                        canvasHeight = size.height,
                        transform = transform,
                        paddingFraction = paddingFraction
                    )
                }
            }
            val figAlpha = if (figIndex == 0) alpha else (alpha * 0.9f)
            val figColor = color.copy(alpha = figAlpha)
            val figSecondary = secondaryColor.copy(alpha = figAlpha)
            val figHi = if (figIndex == 0) highlightedJoints else emptySet()
            val figWarn = if (figIndex == 0) warningJoints else emptySet()

            when (style) {
                OverlayStyle.SKELETON -> drawSkeletonStyle(
                    mapPt = figMapPt,
                    color = figColor,
                    jointColor = figSecondary,
                    scaleUnit = scaleUnit,
                    highlightedJoints = figHi,
                    warningJoints = figWarn
                )

                OverlayStyle.SILHOUETTE -> drawSilhouetteStyle(
                    mapPt = figMapPt,
                    fillColor = color.copy(alpha = figAlpha * 0.28f),
                    strokeColor = color.copy(alpha = figAlpha * 0.92f),
                    scaleUnit = scaleUnit,
                    highlightedJoints = figHi,
                    warningJoints = figWarn,
                    torsoPath = torsoPath
                )

                OverlayStyle.JOINT_POINT -> drawJointPointStyle(
                    mapPt = figMapPt,
                    color = figColor,
                    coreColor = figSecondary,
                    scaleUnit = scaleUnit,
                    highlightedJoints = figHi,
                    warningJoints = figWarn
                )
            }
        }
    }
}

private fun DrawScope.drawSkeletonStyle(
    mapPt: (Int) -> MappedPoint?,
    color: Color,
    jointColor: Color,
    scaleUnit: Float,
    highlightedJoints: Set<Int>,
    warningJoints: Set<Int>
) {
    val boneWidth = (scaleUnit * 0.022f).coerceIn(2.5f, 12f)
    val lSh = mapPt(LandmarkIndices.LEFT_SHOULDER)
    val rSh = mapPt(LandmarkIndices.RIGHT_SHOULDER)
    val nose = mapPt(LandmarkIndices.NOSE)

    // Head circle + neck connector
    if (nose != null && lSh != null && rSh != null) {
        val midSh = Offset((lSh.x + rSh.x) * 0.5f, (lSh.y + rSh.y) * 0.5f)
        val shDist = hypot(lSh.x - rSh.x, lSh.y - rSh.y)
        val headRadius = (shDist * 0.30f).coerceIn(6f, scaleUnit * 0.095f)
        drawLine(color, midSh, Offset(nose.x, nose.y + headRadius * 0.65f), boneWidth, StrokeCap.Round)
        drawCircle(color, headRadius, Offset(nose.x, nose.y), style = Stroke(width = boneWidth * 0.9f))
    }

    // Core skeleton bones
    LandmarkIndices.SKELETON_BONES.forEach { (a, b) ->
        val pA = mapPt(a)
        val pB = mapPt(b)
        if (pA != null && pB != null) {
            val isWarn = a in warningJoints || b in warningJoints
            val segColor = if (isWarn) AlignmentAlmost else color
            drawLine(
                color = segColor,
                start = Offset(pA.x, pA.y),
                end = Offset(pB.x, pB.y),
                strokeWidth = boneWidth,
                cap = StrokeCap.Round
            )
        }
    }

    // Crisp joint caps
    LandmarkIndices.CORE_FULL.forEach { idx ->
        if (idx == LandmarkIndices.NOSE) return@forEach
        val p = mapPt(idx) ?: return@forEach
        val isHi = idx in highlightedJoints
        val isWarn = idx in warningJoints
        val r = (boneWidth * if (isHi || isWarn) 1.15f else 0.72f)
        val dotColor = when {
            isWarn -> AlignmentAlmost
            isHi -> AlignmentReady
            else -> jointColor
        }
        drawCircle(dotColor, r, Offset(p.x, p.y))
    }
}

private fun DrawScope.drawSilhouetteStyle(
    mapPt: (Int) -> MappedPoint?,
    fillColor: Color,
    strokeColor: Color,
    scaleUnit: Float,
    highlightedJoints: Set<Int>,
    warningJoints: Set<Int>,
    torsoPath: Path
) {
    val lSh = mapPt(LandmarkIndices.LEFT_SHOULDER)
    val rSh = mapPt(LandmarkIndices.RIGHT_SHOULDER)
    val lHip = mapPt(LandmarkIndices.LEFT_HIP)
    val rHip = mapPt(LandmarkIndices.RIGHT_HIP)
    val nose = mapPt(LandmarkIndices.NOSE)

    val shDist = if (lSh != null && rSh != null) {
        hypot(lSh.x - rSh.x, lSh.y - rSh.y)
    } else scaleUnit * 0.20f

    val limbThick = (shDist * 0.28f).coerceIn(7f, scaleUnit * 0.085f)
    val contour = (scaleUnit * 0.011f).coerceIn(1.5f, 4.5f)

    // Limbs drawn as soft anatomical capsules (outer stroke + inner translucent fill)
    SILHOUETTE_LIMB_SPECS.forEach { spec ->
        val pA = mapPt(spec.a) ?: return@forEach
        val pB = mapPt(spec.b) ?: return@forEach
        val w = limbThick * spec.thicknessFactor
        val isWarn = spec.a in warningJoints || spec.b in warningJoints
        val lineStroke = if (isWarn) AlignmentAlmost.copy(alpha = strokeColor.alpha) else strokeColor
        drawLine(lineStroke, Offset(pA.x, pA.y), Offset(pB.x, pB.y), w + contour * 2f, StrokeCap.Round)
        drawLine(fillColor, Offset(pA.x, pA.y), Offset(pB.x, pB.y), w, StrokeCap.Round)
    }

    // Filled torso polygon connecting shoulders and hips
    if (lSh != null && rSh != null && lHip != null && rHip != null) {
        torsoPath.reset()
        torsoPath.moveTo(lSh.x, lSh.y)
        torsoPath.lineTo(rSh.x, rSh.y)
        torsoPath.lineTo(rHip.x, rHip.y)
        torsoPath.lineTo(lHip.x, lHip.y)
        torsoPath.close()
        drawPath(torsoPath, fillColor)
        drawPath(torsoPath, strokeColor, style = Stroke(width = contour * 1.8f, join = StrokeJoin.Round))
    }

    // Anatomical head oval + subtle neck
    if (nose != null && lSh != null && rSh != null) {
        val midSh = Offset((lSh.x + rSh.x) * 0.5f, (lSh.y + rSh.y) * 0.5f)
        drawLine(fillColor, midSh, Offset(nose.x, nose.y), limbThick * 0.72f, StrokeCap.Round)
        val rx = (shDist * 0.30f).coerceIn(7f, scaleUnit * 0.082f)
        val ry = rx * 1.24f
        drawOval(
            color = fillColor,
            topLeft = Offset(nose.x - rx, nose.y - ry),
            size = Size(rx * 2f, ry * 2f)
        )
        drawOval(
            color = strokeColor,
            topLeft = Offset(nose.x - rx, nose.y - ry),
            size = Size(rx * 2f, ry * 2f),
            style = Stroke(width = contour * 1.8f)
        )
    }

    // Tutorial highlight rings
    highlightedJoints.forEach { idx ->
        val p = mapPt(idx) ?: return@forEach
        drawCircle(AlignmentReady.copy(alpha = 0.85f), limbThick * 0.55f, Offset(p.x, p.y), style = Stroke(contour * 2f))
    }
}

private fun DrawScope.drawJointPointStyle(
    mapPt: (Int) -> MappedPoint?,
    color: Color,
    coreColor: Color,
    scaleUnit: Float,
    highlightedJoints: Set<Int>,
    warningJoints: Set<Int>
) {
    val ringRadius = (scaleUnit * 0.026f).coerceIn(5f, 15f)
    val ringStroke = (scaleUnit * 0.009f).coerceIn(1.5f, 4f)

    // Delicate dashed/hairline guide lines so posture reads clearly without heavy skeleton bars
    val guideColor = color.copy(alpha = color.alpha * 0.35f)
    LandmarkIndices.SKELETON_BONES.forEach { (a, b) ->
        val pA = mapPt(a) ?: return@forEach
        val pB = mapPt(b) ?: return@forEach
        drawLine(guideColor, Offset(pA.x, pA.y), Offset(pB.x, pB.y), ringStroke * 0.7f, StrokeCap.Round)
    }

    // Subtle angle arcs at elbows and knees
    JOINT_ARC_SPECS.forEach { spec ->
        val pA = mapPt(spec.a) ?: return@forEach
        val pB = mapPt(spec.b) ?: return@forEach
        val pC = mapPt(spec.c) ?: return@forEach
        val angA = atan2((pA.y - pB.y).toDouble(), (pA.x - pB.x).toDouble()) * (180.0 / PI)
        val angC = atan2((pC.y - pB.y).toDouble(), (pC.x - pB.x).toDouble()) * (180.0 / PI)
        val sweep = ((angC - angA + 540.0) % 360.0) - 180.0
        val arcR = ringRadius * 1.9f
        val arcColor = if (spec.b in warningJoints) AlignmentAlmost.copy(alpha = 0.8f) else color.copy(alpha = 0.55f)
        drawArc(
            color = arcColor,
            startAngle = angA.toFloat(),
            sweepAngle = sweep.toFloat(),
            useCenter = false,
            topLeft = Offset(pB.x - arcR, pB.y - arcR),
            size = Size(arcR * 2f, arcR * 2f),
            style = Stroke(width = ringStroke * 0.9f, cap = StrokeCap.Round)
        )
    }

    // Floating target rings for all core landmarks
    LandmarkIndices.CORE_FULL.forEach { idx ->
        val p = mapPt(idx) ?: return@forEach
        val isWarn = idx in warningJoints
        val isHi = idx in highlightedJoints
        val outerColor = when {
            isWarn -> AlignmentAlmost
            isHi -> AlignmentReady
            else -> color
        }
        val r = if (idx == LandmarkIndices.NOSE) ringRadius * 1.45f else if (isHi || isWarn) ringRadius * 1.25f else ringRadius
        drawCircle(outerColor.copy(alpha = outerColor.alpha * 0.2f), r * 1.35f, Offset(p.x, p.y))
        drawCircle(outerColor, r, Offset(p.x, p.y), style = Stroke(width = ringStroke * 1.15f))
        drawCircle(coreColor, r * 0.38f, Offset(p.x, p.y))
    }
}
