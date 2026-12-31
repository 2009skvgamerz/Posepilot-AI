package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BackHand
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.camera.CameraCapabilities
import com.example.domain.camera.AspectRatioCropper
import com.example.domain.camera.NormalizedCropRect
import com.example.domain.matching.CoordMapper
import com.example.domain.matching.PreviewScaleMode
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.OverlayStyle
import com.example.domain.model.PoseDefinition
import com.example.domain.model.PoseLandmark
import com.example.ui.components.PoseFigureCanvas
import com.example.ui.theme.AlignmentAlmost
import com.example.ui.theme.AlignmentReady
import kotlin.math.roundToInt

/**
 * Computes the on-screen pixel rectangle of the active aspect-ratio crop
 * inside a FIT_CENTER PreviewView. Falls back to native 4:3 sensor orientation
 * if camera frame dimensions have not been reported yet.
 */
internal fun computeFitCenterCropBounds(
    viewWidth: Float,
    viewHeight: Float,
    imageWidth: Int,
    imageHeight: Int,
    aspectRatio: AspectRatioOption
): Pair<Rect, NormalizedCropRect> {
    val safeW = if (imageWidth > 0) imageWidth else if (viewHeight >= viewWidth) 3 else 4
    val safeH = if (imageHeight > 0) imageHeight else if (viewHeight >= viewWidth) 4 else 3
    val cropNorm = AspectRatioCropper.computeNormalizedCrop(safeW, safeH, aspectRatio)
    val p1 = CoordMapper.mapLandmarkToView(
        PoseLandmark(cropNorm.left, cropNorm.top),
        safeW, safeH, viewWidth, viewHeight, false, PreviewScaleMode.FIT_CENTER
    )
    val p2 = CoordMapper.mapLandmarkToView(
        PoseLandmark(cropNorm.right, cropNorm.bottom),
        safeW, safeH, viewWidth, viewHeight, false, PreviewScaleMode.FIT_CENTER
    )
    return Rect(
        left = minOf(p1.x, p2.x).coerceIn(0f, viewWidth),
        top = minOf(p1.y, p2.y).coerceIn(0f, viewHeight),
        right = maxOf(p1.x, p2.x).coerceIn(0f, viewWidth),
        bottom = maxOf(p1.y, p2.y).coerceIn(0f, viewHeight)
    ) to cropNorm
}

/**
 * Darkens the areas outside the active aspect-ratio crop inside the FIT_CENTER preview frame,
 * and optionally renders the rule-of-thirds grid aligned precisely to the saved crop region.
 */
@Composable
fun AspectRatioMaskAndGridOverlay(
    aspectRatio: AspectRatioOption,
    imageWidth: Int,
    imageHeight: Int,
    showGrid: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val (cropPx, cropNorm) = computeFitCenterCropBounds(
            viewWidth = size.width,
            viewHeight = size.height,
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            aspectRatio = aspectRatio
        )

        if (!cropNorm.isFullFrame()) {
            val maskColor = Color.Black.copy(alpha = 0.72f)
            // Top bar
            if (cropPx.top > 0.5f) {
                drawRect(maskColor, Offset.Zero, Size(size.width, cropPx.top))
            }
            // Bottom bar
            if (cropPx.bottom < size.height - 0.5f) {
                drawRect(maskColor, Offset(0f, cropPx.bottom), Size(size.width, size.height - cropPx.bottom))
            }
            // Left bar
            if (cropPx.left > 0.5f) {
                drawRect(maskColor, Offset(0f, cropPx.top), Size(cropPx.left, cropPx.height))
            }
            // Right bar
            if (cropPx.right < size.width - 0.5f) {
                drawRect(
                    maskColor,
                    Offset(cropPx.right, cropPx.top),
                    Size(size.width - cropPx.right, cropPx.height)
                )
            }
            // Crisp hairline crop frame border
            drawRect(
                color = Color.White.copy(alpha = 0.45f),
                topLeft = Offset(cropPx.left, cropPx.top),
                size = Size(cropPx.width, cropPx.height),
                style = Stroke(width = 1.5f)
            )
        }

        if (showGrid) {
            val gridColor = Color.White.copy(alpha = 0.28f)
            val w = cropPx.width
            val h = cropPx.height
            drawLine(gridColor, Offset(cropPx.left + w / 3f, cropPx.top), Offset(cropPx.left + w / 3f, cropPx.bottom), 1.5f)
            drawLine(gridColor, Offset(cropPx.left + w * 2f / 3f, cropPx.top), Offset(cropPx.left + w * 2f / 3f, cropPx.bottom), 1.5f)
            drawLine(gridColor, Offset(cropPx.left, cropPx.top + h / 3f), Offset(cropPx.right, cropPx.top + h / 3f), 1.5f)
            drawLine(gridColor, Offset(cropPx.left, cropPx.top + h * 2f / 3f), Offset(cropPx.right, cropPx.top + h * 2f / 3f), 1.5f)
        }
    }
}

/**
 * Animated tap-to-focus reticle paired with a vertical exposure compensation (EV) slider
 * shown ONLY when the active camera reports exposure compensation support.
 */
@Composable
fun FocusReticleAndEvOverlay(
    focusPoint: Offset?,
    focusTriggerId: Int,
    focusSucceeded: Boolean?,
    visible: Boolean,
    capabilities: CameraCapabilities,
    exposureIndex: Int,
    exposureEvLabel: String,
    onExposureIndexChange: (Int) -> Unit,
    onDraggingChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    var animateIn by remember(focusTriggerId) { mutableStateOf(false) }

    LaunchedEffect(focusTriggerId) {
        animateIn = false
        animateIn = true
    }

    val reticleScale by animateFloatAsState(
        targetValue = if (animateIn) 1f else 1.38f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium),
        label = "focus_reticle_scale"
    )

    val reticleColor = when (focusSucceeded) {
        true -> AlignmentReady
        false -> AlignmentAlmost
        null -> MaterialTheme.colorScheme.primary
    }

    val showEvSlider = capabilities.supportsExposureCompensation &&
        capabilities.exposureMaxIndex > capabilities.exposureMinIndex

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val containerW = constraints.maxWidth.toFloat()
        val containerH = constraints.maxHeight.toFloat()
        val reticleSizePx = with(density) { 68.dp.toPx() }
        val sliderWidthPx = with(density) { 48.dp.toPx() }
        val sliderHeightPx = with(density) { 164.dp.toPx() }
        val gapPx = with(density) { 8.dp.toPx() }
        val marginPx = with(density) { 12.dp.toPx() }

        AnimatedVisibility(
            visible = visible && focusPoint != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val pt = focusPoint ?: return@AnimatedVisibility
            val rx = (pt.x - reticleSizePx / 2f).coerceIn(marginPx, (containerW - reticleSizePx - marginPx).coerceAtLeast(marginPx))
            val ry = (pt.y - reticleSizePx / 2f).coerceIn(marginPx, (containerH - reticleSizePx - marginPx).coerceAtLeast(marginPx))

            // Animated focus ring
            Canvas(
                modifier = Modifier
                    .offset { IntOffset(rx.roundToInt(), ry.roundToInt()) }
                    .size(68.dp)
            ) {
                val radius = (size.minDimension * 0.42f) * reticleScale
                val center = Offset(size.width / 2f, size.height / 2f)
                drawCircle(
                    color = reticleColor.copy(alpha = 0.92f),
                    radius = radius,
                    center = center,
                    style = Stroke(width = 2.2.dp.toPx())
                )
                // Four subtle inner calibration ticks
                val inner = radius * 0.72f
                drawLine(reticleColor, Offset(center.x, center.y - radius), Offset(center.x, center.y - inner), 2.dp.toPx())
                drawLine(reticleColor, Offset(center.x, center.y + inner), Offset(center.x, center.y + radius), 2.dp.toPx())
                drawLine(reticleColor, Offset(center.x - radius, center.y), Offset(center.x - inner, center.y), 2.dp.toPx())
                drawLine(reticleColor, Offset(center.x + inner, center.y), Offset(center.x + radius, center.y), 2.dp.toPx())
            }

            if (showEvSlider) {
                val placeRight = (rx + reticleSizePx + gapPx + sliderWidthPx + marginPx) <= containerW
                val sx = if (placeRight) {
                    rx + reticleSizePx + gapPx
                } else {
                    (rx - gapPx - sliderWidthPx).coerceAtLeast(marginPx)
                }
                val sy = (pt.y - sliderHeightPx / 2f).coerceIn(
                    marginPx + with(density) { 56.dp.toPx() },
                    (containerH - sliderHeightPx - marginPx - with(density) { 120.dp.toPx() }).coerceAtLeast(marginPx)
                )

                val minIdx = capabilities.exposureMinIndex
                val maxIdx = capabilities.exposureMaxIndex
                val span = (maxIdx - minIdx).coerceAtLeast(1)
                val normalized = ((exposureIndex - minIdx).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                var dragFraction by remember(exposureIndex) { mutableFloatStateOf(normalized) }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .offset { IntOffset(sx.roundToInt(), sy.roundToInt()) }
                        .width(56.dp)
                        .testTag("camera_ev_slider")
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.68f)
                    ) {
                        Text(
                            text = exposureEvLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (exposureIndex == 0) Color.White else AlignmentAlmost,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1
                        )
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .width(48.dp)
                            .height(136.dp)
                            .pointerInput(minIdx, maxIdx) {
                                detectVerticalDragGestures(
                                    onDragStart = { onDraggingChange(true) },
                                    onDragEnd = { onDraggingChange(false) },
                                    onDragCancel = { onDraggingChange(false) },
                                    onVerticalDrag = { change, dragAmount ->
                                        change.consume()
                                        val nextFrac = (dragFraction - dragAmount / size.height.toFloat()).coerceIn(0f, 1f)
                                        dragFraction = nextFrac
                                        val targetIdx = (minIdx + nextFrac * span).roundToInt().coerceIn(minIdx, maxIdx)
                                        if (targetIdx != exposureIndex) {
                                            if (targetIdx == 0) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            onExposureIndexChange(targetIdx)
                                        }
                                    }
                                )
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val trackX = size.width / 2f
                            val topY = 8.dp.toPx()
                            val bottomY = size.height - 8.dp.toPx()
                            val thumbY = bottomY - (dragFraction * (bottomY - topY))

                            // Track line
                            drawLine(
                                color = Color.White.copy(alpha = 0.45f),
                                start = Offset(trackX, topY),
                                end = Offset(trackX, bottomY),
                                strokeWidth = 2.dp.toPx()
                            )
                            // Center zero tick
                            val zeroFrac = ((0 - minIdx).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                            val zeroY = bottomY - (zeroFrac * (bottomY - topY))
                            drawLine(
                                color = Color.White.copy(alpha = 0.7f),
                                start = Offset(trackX - 6.dp.toPx(), zeroY),
                                end = Offset(trackX + 6.dp.toPx(), zeroY),
                                strokeWidth = 1.5.dp.toPx()
                            )
                            // Active fill from zero to thumb
                            drawLine(
                                color = AlignmentAlmost,
                                start = Offset(trackX, zeroY),
                                end = Offset(trackX, thumbY),
                                strokeWidth = 2.6.dp.toPx()
                            )
                            // Thumb circle
                            drawCircle(
                                color = Color.Black.copy(alpha = 0.6f),
                                radius = 12.dp.toPx(),
                                center = Offset(trackX, thumbY)
                            )
                            drawCircle(
                                color = AlignmentAlmost,
                                radius = 11.dp.toPx(),
                                center = Offset(trackX, thumbY),
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }
                        val iconOffsetDp = with(density) {
                            val topY = 8.dp.toPx()
                            val bottomY = 136.dp.toPx() - 8.dp.toPx()
                            val thumbY = bottomY - (dragFraction * (bottomY - topY))
                            (thumbY - 136.dp.toPx() / 2f).roundToInt()
                        }
                        Icon(
                            imageVector = Icons.Rounded.WbSunny,
                            contentDescription = "Exposure compensation",
                            tint = AlignmentAlmost,
                            modifier = Modifier
                                .offset { IntOffset(0, iconOffsetDp) }
                                .size(13.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact dark studio carousel allowing instant pose switching without rebinding CameraX.
 */
@Composable
fun QuickPoseCarousel(
    poses: List<PoseDefinition>,
    selectedPoseId: String?,
    overlayStyle: OverlayStyle,
    onSelectPose: (PoseDefinition?) -> Unit,
    modifier: Modifier = Modifier,
    completedPoseIds: Set<String> = emptySet()
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 2.dp)
    ) {
        item(key = "quick_pose_none") {
            val selected = selectedPoseId == null
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.58f),
                border = BorderStroke(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.16f)
                ),
                modifier = Modifier
                    .width(56.dp)
                    .height(68.dp)
                    .clickable { onSelectPose(null) }
                    .testTag("quick_pose_none")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Block,
                            contentDescription = "No pose overlay",
                            tint = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = "None",
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        items(poses, key = { it.id }) { pose ->
            val selected = pose.id == selectedPoseId
            val completed = pose.id in completedPoseIds
            val shortName = remember(pose.id) { pose.name.substringBefore(" ") }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = when {
                    selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                    completed -> AlignmentReady.copy(alpha = 0.16f)
                    else -> Color.Black.copy(alpha = 0.58f)
                },
                border = BorderStroke(
                    width = if (selected) 2.dp else 1.dp,
                    color = when {
                        selected -> MaterialTheme.colorScheme.primary
                        completed -> AlignmentReady.copy(alpha = 0.7f)
                        else -> Color.White.copy(alpha = 0.16f)
                    }
                ),
                modifier = Modifier
                    .width(56.dp)
                    .height(68.dp)
                    .clickable { onSelectPose(pose) }
                    .testTag("quick_pose_${pose.id}")
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 4.dp, vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        PoseFigureCanvas(
                            landmarks = pose.landmarks,
                            style = overlayStyle,
                            color = when {
                                selected -> MaterialTheme.colorScheme.primary
                                completed -> AlignmentReady
                                else -> Color.White.copy(alpha = 0.85f)
                            },
                            secondaryColor = Color.White,
                            paddingFraction = 0.04f,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                        Text(
                            text = shortName,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (completed) {
                        Surface(
                            shape = CircleShape,
                            color = AlignmentReady,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(3.dp)
                                .size(15.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Captured",
                                    tint = Color.Black,
                                    modifier = Modifier.size(10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact dark studio progress pill displayed in Camera while shooting a Shot List.
 */
@Composable
fun ShotListProgressPill(
    title: String,
    completed: Int,
    total: Int,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isComplete = total > 0 && completed >= total
    val accent = if (isComplete) AlignmentReady else MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.Black.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.75f)),
        modifier = modifier.testTag("camera_shoot_progress_pill")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(start = 12.dp, end = 2.dp)
        ) {
            Icon(
                imageVector = if (isComplete) Icons.Rounded.Check else Icons.Rounded.Checklist,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "$title • $completed / $total",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isComplete) AlignmentReady else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 190.dp)
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .clickable(onClickLabel = "Exit shoot mode", onClick = onExit)
                    .testTag("camera_shoot_exit_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Exit shoot mode",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * Compact circular progress halo rendered beside the camera status pill while
 * the user holds a wrist above eye level to trigger the hands-free countdown.
 */
@Composable
fun GestureHoldHalo(
    progress: Float,
    isHolding: Boolean,
    isCoolingDown: Boolean,
    disabledByPose: Boolean,
    modifier: Modifier = Modifier
) {
    val activeColor = when {
        disabledByPose -> Color.White.copy(alpha = 0.4f)
        isHolding -> AlignmentReady
        isCoolingDown -> AlignmentAlmost
        else -> MaterialTheme.colorScheme.primary
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.Black.copy(alpha = 0.65f),
        modifier = modifier
            .size(32.dp)
            .testTag("camera_gesture_halo")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize().padding(2.dp)) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.2f),
                    style = Stroke(width = 2.5.dp.toPx())
                )
                if (progress > 0f) {
                    drawArc(
                        color = activeColor,
                        startAngle = -90f,
                        sweepAngle = 360f * progress.coerceIn(0f, 1f),
                        useCenter = false,
                        style = Stroke(width = 2.5.dp.toPx())
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.BackHand,
                contentDescription = when {
                    disabledByPose -> "Hand trigger paused for raised-wrist pose"
                    isHolding -> "Hold hand steady to capture"
                    isCoolingDown -> "Hand trigger cooling down"
                    else -> "Hand trigger ready"
                },
                tint = activeColor,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}
