package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.domain.model.OverlayStyle
import com.example.domain.model.PoseCategory
import com.example.domain.model.PoseFraming
import com.example.domain.model.PoseLandmark
import com.example.ui.components.PoseFigureCanvas
import com.example.ui.viewmodel.ImportPoseState

@Composable
fun CustomPoseImportDialog(
    state: ImportPoseState,
    onSave: (String, PoseCategory, PoseFraming, List<PoseLandmark>) -> Unit,
    onDismiss: () -> Unit
) {
    when (state) {
        ImportPoseState.Idle -> Unit

        ImportPoseState.Processing -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Analyzing Pose Locally") },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        CircularProgressIndicator()
                        Text("Extracting body landmarks strictly on your device. Nothing is uploaded.")
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            )
        }

        is ImportPoseState.Error -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Could Not Import Pose") },
                text = { Text(state.message) },
                confirmButton = {
                    Button(onClick = onDismiss) { Text("OK") }
                }
            )
        }

        ImportPoseState.Saved -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Custom Pose Saved") },
                text = { Text("Your new pose guide is now ready inside My Custom Poses and in the Camera Studio.") },
                confirmButton = {
                    Button(onClick = onDismiss) { Text("Done") }
                }
            )
        }

        is ImportPoseState.Preview -> {
            var name by remember { mutableStateOf(state.suggestedName) }
            var framing by remember { mutableStateOf(PoseFraming.FULL_BODY) }
            var category by remember { mutableStateOf(PoseCategory.CREATIVE) }
            val importCategories = remember {
                listOf(
                    PoseCategory.CREATIVE,
                    PoseCategory.PORTRAIT,
                    PoseCategory.FASHION,
                    PoseCategory.CASUAL,
                    PoseCategory.STANDING,
                    PoseCategory.SITTING
                )
            }

            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text("Save Custom Pose Guide") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.background,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                        ) {
                            PoseFigureCanvas(
                                landmarks = state.landmarks,
                                style = OverlayStyle.SKELETON,
                                color = MaterialTheme.colorScheme.primary,
                                secondaryColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Pose Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PoseFraming.entries.forEach { fr ->
                                FilterChip(
                                    selected = framing == fr,
                                    onClick = { framing = fr },
                                    label = { Text(fr.label) }
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            importCategories.forEach { cat ->
                                FilterChip(
                                    selected = category == cat,
                                    onClick = { category = cat },
                                    label = { Text(cat.label) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Processed offline on this device. Your original photo is never uploaded or stored inside the pose library.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                },
                confirmButton = {
                    Button(
                        onClick = { onSave(name, category, framing, state.landmarks) }
                    ) {
                        Text("Save Pose")
                    }
                }
            )
        }
    }
}
