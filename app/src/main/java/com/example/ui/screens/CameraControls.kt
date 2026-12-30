package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.OverlayStyle
import com.example.domain.model.OverlayTransform
import com.example.domain.model.PoseDefinition
import com.example.ui.components.PoseFigureCanvas

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverlayControlsSheet(
    transform: OverlayTransform,
    onUpdate: ((OverlayTransform) -> OverlayTransform) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    canSavePose: Boolean = false,
    onStartSavePoseCountdown: ((Int) -> Unit)? = null
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Pose Overlay Controls", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = onReset) { Text("Center") }
            }

            Text("Guide Style", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OverlayStyle.entries.forEach { st ->
                    FilterChip(
                        selected = transform.style == st,
                        onClick = { onUpdate { it.copy(style = st, visible = true) } },
                        label = { Text(st.label) },
                        modifier = Modifier.testTag("overlay_style_${st.name.lowercase()}")
                    )
                }
            }

            Column {
                Text(
                    "Opacity: ${(transform.opacity * 100).toInt()}%",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = transform.opacity,
                    onValueChange = { v -> onUpdate { it.copy(opacity = v) } },
                    valueRange = 0.2f..1.0f,
                    modifier = Modifier.testTag("overlay_opacity_slider")
                )
            }

            Column {
                Text(
                    "Size: ${(transform.scale * 100).toInt()}%",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = transform.scale,
                    onValueChange = { v -> onUpdate { it.copy(scale = v) } },
                    valueRange = 0.6f..1.6f,
                    modifier = Modifier.testTag("overlay_scale_slider")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Mirror Pose Horizontally", style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = transform.mirrored,
                    onCheckedChange = { m -> onUpdate { it.copy(mirrored = m) } },
                    modifier = Modifier.testTag("overlay_mirror_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Show Reference Overlay", style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = transform.visible,
                    onCheckedChange = { vis -> onUpdate { it.copy(visible = vis) } },
                    modifier = Modifier.testTag("overlay_visible_switch")
                )
            }

            if (onStartSavePoseCountdown != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Save Live Pose",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (canSavePose) {
                                "Start a countdown to get into frame, then preview, name, and save your stance to My Poses."
                            } else {
                                "Live pose detection must be ready before saving a pose from the camera."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onStartSavePoseCountdown(3) },
                                enabled = canSavePose,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("overlay_save_pose_3s")
                            ) {
                                Text("Save Pose (3s)")
                            }
                            Button(
                                onClick = { onStartSavePoseCountdown(5) },
                                enabled = canSavePose,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("overlay_save_pose_5s")
                            ) {
                                Text("Save Pose (5s)")
                            }
                        }
                    }
                }
            }

            Text(
                "Tip: Drag directly on the camera preview to reposition the guide. Overlays are never saved into your photos.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Done")
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosePickerSheet(
    poses: List<PoseDefinition>,
    selectedPoseId: String?,
    overlayStyle: OverlayStyle,
    onSelect: (PoseDefinition?) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Choose Reference Pose", style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { onSelect(null) }) { Text("Clear Overlay") }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(poses, key = { it.id }) { pose ->
                    val selected = pose.id == selectedPoseId
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            if (selected) 2.dp else 1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .size(width = 132.dp, height = 166.dp)
                            .clickable { onSelect(pose) }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            PoseFigureCanvas(
                                landmarks = pose.landmarks,
                                style = overlayStyle,
                                color = MaterialTheme.colorScheme.primary,
                                secondaryColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = pose.name,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = pose.category.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerPickerSheet(
    selectedSeconds: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var customValue by remember(selectedSeconds) {
        mutableFloatStateOf(if (selectedSeconds in listOf(0, 3, 5, 10)) 7f else selectedSeconds.toFloat())
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Shutter Timer", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Off", 3 to "3s", 5 to "5s", 10 to "10s").forEach { (sec, label) ->
                    FilterChip(
                        selected = selectedSeconds == sec,
                        onClick = { onSelect(sec) },
                        label = { Text(label) },
                        modifier = Modifier.testTag("timer_preset_${sec}s")
                    )
                }
            }

            Column {
                Text("Custom Countdown: ${customValue.toInt()}s", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = customValue,
                    onValueChange = { customValue = it },
                    valueRange = 2f..30f
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Cancel") }
                Button(
                    onClick = { onSelect(customValue.toInt()) },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Use ${customValue.toInt()}s") }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
