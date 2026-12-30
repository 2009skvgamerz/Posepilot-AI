package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.gallery.BurstGrouping
import com.example.domain.model.CapturedPhoto
import com.example.domain.model.OverlayStyle
import com.example.domain.model.PoseDefinition
import com.example.ui.components.PoseFigureCanvas
import com.example.ui.theme.AlignmentAlmost
import com.example.ui.theme.AlignmentGood
import com.example.ui.theme.AlignmentReady
import com.example.ui.theme.AlignmentWarning
import com.example.ui.theme.StudioHairline
import com.example.ui.theme.StudioSlate
import java.io.File

@Composable
fun BurstPickerScreen(
    burstGroupId: String,
    photos: List<CapturedPhoto>,
    allPoses: List<PoseDefinition>,
    statusMessage: String?,
    onDismissStatus: () -> Unit,
    onBack: () -> Unit,
    onMarkBest: (String, Long) -> Unit,
    onSave: (CapturedPhoto) -> Unit,
    onShare: (CapturedPhoto) -> Unit,
    onDeleteSingle: (Long) -> Unit,
    onDeleteOthers: (List<Long>) -> Unit
) {
    BackHandler(onBack = onBack)
    if (photos.isEmpty()) return

    var focusedPhotoId by remember(burstGroupId) {
        mutableLongStateOf((photos.firstOrNull { it.isBurstBest } ?: photos.first()).id)
    }
    var showCompare by remember(burstGroupId) { mutableStateOf(false) }

    val focusedIndex = photos.indexOfFirst { it.id == focusedPhotoId }.takeIf { it >= 0 } ?: 0
    val focusedPhoto = photos[focusedIndex]

    val linkedPose = remember(focusedPhoto.poseId, allPoses) {
        focusedPhoto.poseId?.let { id -> allPoses.firstOrNull { it.id == id } }
    }
    val isComparing = showCompare && linkedPose != null
    val runnerUpIds = remember(photos, focusedPhoto.id) {
        BurstGrouping.runnerUpIds(photos, focusedPhoto.id)
    }
    val overallScore = remember(focusedPhoto) {
        BurstGrouping.overallScore(focusedPhoto)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("burst_picker_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to gallery",
                        tint = Color.White
                    )
                }
                Column {
                    Text(
                        text = "Burst • ${photos.size} shots",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (focusedPhoto.isBurstBest) {
                            "Frame ${focusedIndex + 1} of ${photos.size} • Best"
                        } else {
                            "Frame ${focusedIndex + 1} of ${photos.size}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (focusedPhoto.isBurstBest) AlignmentReady else Color.White.copy(alpha = 0.7f)
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (linkedPose != null) {
                    IconButton(
                        onClick = { showCompare = !showCompare },
                        modifier = Modifier.testTag("burst_compare_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Compare,
                            contentDescription = stringResource(R.string.compare_pose),
                            tint = if (isComparing) MaterialTheme.colorScheme.primary else Color.White
                        )
                    }
                }
                IconButton(
                    onClick = { onSave(focusedPhoto) },
                    modifier = Modifier.testTag("burst_save_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = "Save to gallery", tint = Color.White)
                }
                IconButton(
                    onClick = { onShare(focusedPhoto) },
                    modifier = Modifier.testTag("burst_share_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share photo", tint = Color.White)
                }
                IconButton(
                    onClick = { onDeleteSingle(focusedPhoto.id) },
                    modifier = Modifier.testTag("burst_delete_button")
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete frame", tint = Color.White)
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Crossfade(
                targetState = focusedPhoto.id to isComparing,
                label = "burst_viewer_crossfade",
                modifier = Modifier.fillMaxSize()
            ) { (photoId, compareMode) ->
                val displayPhoto = photos.firstOrNull { it.id == photoId } ?: focusedPhoto
                val displayPose = displayPhoto.poseId?.let { id -> allPoses.firstOrNull { it.id == id } }
                if (compareMode && displayPose != null) {
                    PoseCompareSplitView(
                        photo = displayPhoto,
                        pose = displayPose,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    AsyncImage(
                        model = File(displayPhoto.filePath),
                        contentDescription = displayPhoto.poseName ?: "Burst photo frame",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            if (statusMessage != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissStatus) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        Surface(
            color = Color(0xFF0C0F14),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(top = 14.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (overallScore != null || focusedPhoto.alignmentPercent != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            overallScore?.let { score ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = scoreColor(score.toFloat()).copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "Score $score",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = scoreColor(score.toFloat()),
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            focusedPhoto.alignmentPercent?.let { pct ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = AlignmentGood.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "Pose match $pct%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AlignmentGood,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetricBar(
                            label = "Sharpness",
                            value = focusedPhoto.sharpnessScore,
                            modifier = Modifier.weight(1f)
                        )
                        MetricBar(
                            label = "Exposure",
                            value = focusedPhoto.exposureScore,
                            modifier = Modifier.weight(1f)
                        )
                        MetricBar(
                            label = "Framing",
                            value = focusedPhoto.framingScore,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                if (!focusedPhoto.isBurstBest) {
                                    onMarkBest(burstGroupId, focusedPhoto.id)
                                }
                            },
                            enabled = !focusedPhoto.isBurstBest,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                disabledContainerColor = AlignmentReady.copy(alpha = 0.2f),
                                disabledContentColor = AlignmentReady
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("burst_mark_best_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    if (focusedPhoto.isBurstBest) R.string.burst_best_shot else R.string.burst_mark_best
                                ),
                                maxLines = 1
                            )
                        }

                        OutlinedButton(
                            onClick = { onDeleteOthers(runnerUpIds) },
                            enabled = runnerUpIds.isNotEmpty(),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("burst_delete_others_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.burst_delete_others),
                                maxLines = 1
                            )
                        }
                    }
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(photos, key = { _, item -> item.id }) { index, photo ->
                        val isFocused = photo.id == focusedPhoto.id
                        val thumbScore = BurstGrouping.overallScore(photo)
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    width = if (isFocused) 2.5.dp else 1.dp,
                                    color = if (isFocused) MaterialTheme.colorScheme.primary else StudioHairline,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { focusedPhotoId = photo.id }
                                .testTag("burst_thumb_${photo.id}")
                        ) {
                            AsyncImage(
                                model = File(photo.filePath),
                                contentDescription = "Burst frame ${index + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (photo.isBurstBest) {
                                Surface(
                                    shape = CircleShape,
                                    color = AlignmentReady,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(20.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Star,
                                            contentDescription = "Best frame",
                                            tint = Color.Black,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.Black.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 4.dp)
                            ) {
                                Text(
                                    text = thumbScore?.toString() ?: "#${index + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PoseCompareSplitView(
    photo: CapturedPhoto,
    pose: PoseDefinition,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .background(Color.Black)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(14.dp))
                .background(StudioSlate)
                .border(1.dp, StudioHairline, RoundedCornerShape(14.dp))
        ) {
            AsyncImage(
                model = File(photo.filePath),
                contentDescription = photo.poseName ?: "Captured photo",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.Black.copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Text(
                    text = "Captured",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            photo.alignmentPercent?.let { pct ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = scoreColor(pct.toFloat()).copy(alpha = 0.88f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "$pct% match",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.Black,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(StudioHairline)
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(14.dp))
                .background(StudioSlate)
                .border(1.dp, StudioHairline, RoundedCornerShape(14.dp))
        ) {
            PoseFigureCanvas(
                landmarks = pose.landmarks,
                style = OverlayStyle.SKELETON,
                color = MaterialTheme.colorScheme.primary,
                secondaryColor = Color.White,
                showSubtleGrid = true,
                paddingFraction = 0.1f,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp)
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.Black.copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                Text(
                    text = "Guide",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(8.dp)
            ) {
                Text(
                    text = pose.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun MetricBar(
    label: String,
    value: Float?,
    modifier: Modifier = Modifier
) {
    val clamped = value?.coerceIn(0f, 100f)
    val progress = (clamped ?: 0f) / 100f
    val barColor = clamped?.let { scoreColor(it) } ?: StudioHairline

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = clamped?.toInt()?.toString() ?: "—",
                style = MaterialTheme.typography.labelSmall,
                color = if (clamped != null) barColor else Color.White.copy(alpha = 0.45f),
                fontWeight = FontWeight.SemiBold
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            color = barColor,
            trackColor = Color.White.copy(alpha = 0.14f),
            strokeCap = StrokeCap.Round,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
        )
    }
}

private fun scoreColor(score: Float): Color = when {
    score >= 75f -> AlignmentReady
    score >= 50f -> AlignmentAlmost
    else -> AlignmentWarning
}
