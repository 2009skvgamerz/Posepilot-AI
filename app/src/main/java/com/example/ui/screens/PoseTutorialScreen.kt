package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.LandmarkIndices
import com.example.domain.model.OverlayStyle
import com.example.domain.model.PoseDefinition
import com.example.ui.components.PoseFigureCanvas

@Composable
fun PoseTutorialScreen(
    pose: PoseDefinition,
    onBack: () -> Unit,
    onStartLivePractice: () -> Unit
) {
    BackHandler(onBack = onBack)
    val steps = pose.steps.ifEmpty { listOf("Follow the guide and hold steady.") }
    var currentStep by remember { mutableIntStateOf(0) }
    val activeText = steps[currentStep]
    val progress = (currentStep + 1).toFloat() / steps.size.toFloat()

    // Highlight relevant joints based on keywords inside the current step text.
    val highlightedJoints = remember(activeText) {
        val lower = activeText.lowercase()
        buildSet {
            if ("shoulder" in lower || "torso" in lower || "chest" in lower) {
                add(LandmarkIndices.LEFT_SHOULDER); add(LandmarkIndices.RIGHT_SHOULDER)
            }
            if ("hand" in lower || "wrist" in lower || "pocket" in lower || "palm" in lower || "arm" in lower) {
                add(LandmarkIndices.LEFT_WRIST); add(LandmarkIndices.RIGHT_WRIST)
                add(LandmarkIndices.LEFT_ELBOW); add(LandmarkIndices.RIGHT_ELBOW)
            }
            if ("elbow" in lower) {
                add(LandmarkIndices.LEFT_ELBOW); add(LandmarkIndices.RIGHT_ELBOW)
            }
            if ("head" in lower || "chin" in lower || "look" in lower || "smile" in lower || "face" in lower) {
                add(LandmarkIndices.NOSE)
            }
            if ("hip" in lower || "waist" in lower || "weight" in lower) {
                add(LandmarkIndices.LEFT_HIP); add(LandmarkIndices.RIGHT_HIP)
            }
            if ("leg" in lower || "knee" in lower || "foot" in lower || "feet" in lower || "step" in lower || "ankle" in lower) {
                add(LandmarkIndices.LEFT_KNEE); add(LandmarkIndices.RIGHT_KNEE)
                add(LandmarkIndices.LEFT_ANKLE); add(LandmarkIndices.RIGHT_ANKLE)
            }
            if (isEmpty()) {
                add(LandmarkIndices.LEFT_SHOULDER); add(LandmarkIndices.RIGHT_SHOULDER)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "Step ${currentStep + 1} of ${steps.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
            )

            Text(
                text = pose.name,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                PoseFigureCanvas(
                    landmarks = pose.landmarks,
                    style = OverlayStyle.JOINT_POINT,
                    color = MaterialTheme.colorScheme.primary,
                    secondaryColor = MaterialTheme.colorScheme.onSurface,
                    highlightedJoints = highlightedJoints,
                    showSubtleGrid = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp)
                )
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "FOCUS AREA HIGHLIGHTED IN GREEN",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = activeText,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { if (currentStep > 0) currentStep-- },
                    enabled = currentStep > 0,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("tutorial_prev_button")
                ) {
                    Text("Previous")
                }
                if (currentStep < steps.lastIndex) {
                    Button(
                        onClick = { currentStep++ },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("tutorial_next_button")
                    ) {
                        Text("Next Step")
                    }
                } else {
                    Button(
                        onClick = onStartLivePractice,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("tutorial_practice_button")
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Practice Live")
                    }
                }
            }
        }
    }
}
