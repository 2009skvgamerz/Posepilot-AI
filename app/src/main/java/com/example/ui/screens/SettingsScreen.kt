package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ai.SpeechLocaleOption
import com.example.ai.VoicePackAvailability
import com.example.core.AppConfig
import com.example.data.local.StorageInfo
import com.example.domain.coaching.CueLocalizer
import com.example.domain.model.AccentOption
import com.example.domain.model.AppPreferences
import com.example.domain.model.ImageQualityOption
import com.example.domain.model.ModelStatus
import com.example.domain.model.OverlayStyle
import com.example.domain.model.PerformanceMode
import com.example.domain.model.ThemeOption
import com.example.ui.theme.AlignmentReady
import com.example.ui.theme.AlignmentWarning

@Composable
fun SettingsScreen(
    prefs: AppPreferences,
    modelStatus: ModelStatus,
    storageInfo: StorageInfo?,
    availableLocales: List<Pair<String, String>>,
    statusMessage: String?,
    formatBytes: (Long) -> String,
    onRefreshStorage: () -> Unit,
    onUpdatePrefs: ((AppPreferences) -> AppPreferences) -> Unit,
    onClearCache: () -> Unit,
    onDeleteCustomPoses: () -> Unit,
    onReverifyModel: () -> Unit,
    onDismissMessage: () -> Unit,
    localeStatuses: List<SpeechLocaleOption> = CueLocalizer.supportedLocales.map {
        SpeechLocaleOption(it, VoicePackAvailability.CHECKING)
    },
    effectiveLocaleTag: String = CueLocalizer.DEFAULT_LOCALE_TAG,
    ttsReady: Boolean = true,
    onRefreshVoicePacks: () -> Unit = {},
    onApplyVoiceConfig: (AppPreferences) -> Unit = {},
    onPreviewVoice: (AppPreferences) -> Unit = {},
    onVoiceStatusMessage: (String) -> Unit = {}
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var confirmDeleteCustom by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onRefreshStorage()
        onRefreshVoicePacks()
    }

    LaunchedEffect(prefs.speechLanguageTag, prefs.speechRate, prefs.speechVolume) {
        onApplyVoiceConfig(prefs)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshVoicePacks()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column {
                Text("Settings", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Free forever • No ads • On-device processing",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (statusMessage != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismissMessage) { Text("OK") }
                    }
                }
            }

            // CAMERA
            SettingsGroup("Camera") {
                SwitchRow("Default to Front Camera", prefs.defaultUseFrontCamera) { v ->
                    onUpdatePrefs { it.copy(defaultUseFrontCamera = v) }
                }
                SwitchRow("Show Rule-of-Thirds Grid", prefs.gridVisible) { v ->
                    onUpdatePrefs { it.copy(gridVisible = v) }
                }
                SwitchRow("Shutter & Countdown Sound", prefs.captureSoundEnabled) { v ->
                    onUpdatePrefs { it.copy(captureSoundEnabled = v) }
                }
                Text("Default Timer", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0 to "Off", 3 to "3s", 5 to "5s", 10 to "10s").forEach { (sec, label) ->
                        FilterChip(
                            selected = prefs.defaultTimerSeconds == sec,
                            onClick = { onUpdatePrefs { it.copy(defaultTimerSeconds = sec) } },
                            label = { Text(label) }
                        )
                    }
                }
                Text("Preferred Image Quality", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ImageQualityOption.entries.forEach { q ->
                        FilterChip(
                            selected = prefs.imageQuality == q,
                            onClick = { onUpdatePrefs { it.copy(imageQuality = q) } },
                            label = { Text(q.label) }
                        )
                    }
                }
            }

            // AI GUIDANCE & PERFORMANCE
            SettingsGroup("AI Guidance & Performance") {
                SwitchRow("Enable Real-Time Pose Coaching", prefs.guidanceEnabled) { v ->
                    onUpdatePrefs { it.copy(guidanceEnabled = v) }
                }
                SwitchRow("Show Alignment Percentage", prefs.showAlignmentPercent) { v ->
                    onUpdatePrefs { it.copy(showAlignmentPercent = v) }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow("Automatic Photo Capture", prefs.autoCaptureEnabled) { v ->
                    onUpdatePrefs { it.copy(autoCaptureEnabled = v) }
                }
                SwitchRow("Hands-Free Hand Trigger", prefs.gestureShutterEnabled) { v ->
                    onUpdatePrefs { it.copy(gestureShutterEnabled = v) }
                }
                Text(
                    "Hold one wrist above eye level for 1.5s to start the timer. Automatically paused for raised-wrist poses.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("Stability Hold: ${String.format("%.1fs", prefs.autoStabilitySeconds)}", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = prefs.autoStabilitySeconds,
                    onValueChange = { s -> onUpdatePrefs { it.copy(autoStabilitySeconds = s) } },
                    valueRange = 0.8f..4.0f
                )
                Text("Alignment Threshold: ${prefs.autoThresholdPercent}%", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = prefs.autoThresholdPercent.toFloat(),
                    onValueChange = { t -> onUpdatePrefs { it.copy(autoThresholdPercent = t.toInt()) } },
                    valueRange = 65f..95f
                )
                Text("Default Overlay Style", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OverlayStyle.entries.forEach { st ->
                        FilterChip(
                            selected = prefs.overlayStyle == st,
                            onClick = { onUpdatePrefs { it.copy(overlayStyle = st) } },
                            label = { Text(st.label) }
                        )
                    }
                }
                Text("Overlay Opacity: ${(prefs.overlayOpacity * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = prefs.overlayOpacity,
                    onValueChange = { o -> onUpdatePrefs { it.copy(overlayOpacity = o) } },
                    valueRange = 0.25f..1.0f
                )
                Text("Inference Performance Mode", style = MaterialTheme.typography.labelLarge)
                PerformanceMode.entries.forEach { mode ->
                    FilterChip(
                        selected = prefs.performanceMode == mode,
                        onClick = { onUpdatePrefs { it.copy(performanceMode = mode) } },
                        label = { Text("${mode.label} (~${mode.targetFps} fps)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("perf_mode_${mode.name.lowercase()}")
                    )
                }
                SwitchRow("Adaptive Speed (Recommended)", prefs.adaptivePerformanceEnabled) { v ->
                    onUpdatePrefs { it.copy(adaptivePerformanceEnabled = v) }
                }
                SwitchRow("Lite Analysis Resolution (320px)", prefs.liteAnalysisResolution) { v ->
                    onUpdatePrefs { it.copy(liteAnalysisResolution = v) }
                }
                Text(
                    "Automatically lowers AI resolution and frame rate on slower or warm phones to keep the camera preview smooth.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // VOICE GUIDANCE
            VoiceGuidanceCard(
                prefs = prefs,
                localeStatuses = localeStatuses,
                effectiveLocaleTag = effectiveLocaleTag,
                ttsReady = ttsReady,
                onUpdatePrefs = onUpdatePrefs,
                onRefreshVoicePacks = onRefreshVoicePacks,
                onPreviewVoice = { onPreviewVoice(prefs) },
                onStatusMessage = onVoiceStatusMessage
            )

            // APPEARANCE
            SettingsGroup("Appearance") {
                Text("Theme", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeOption.entries.forEach { t ->
                        FilterChip(
                            selected = prefs.themeOption == t,
                            onClick = { onUpdatePrefs { it.copy(themeOption = t) } },
                            label = { Text(t.label) },
                            modifier = Modifier.testTag("theme_${t.name.lowercase()}")
                        )
                    }
                }
                Text("Accent Color", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AccentOption.entries.forEach { a ->
                        FilterChip(
                            selected = prefs.accentOption == a,
                            onClick = { onUpdatePrefs { it.copy(accentOption = a) } },
                            label = { Text(a.label) },
                            modifier = Modifier.testTag("accent_${a.name.lowercase()}")
                        )
                    }
                }
            }

            // PRIVACY & LOCAL DATA
            SettingsGroup("Privacy & Local Data") {
                Text(
                    "All camera frames, pose detection, custom pose imports, and captured photos are processed strictly on your device. PosePilot never uploads images, collects identity data, or includes tracking SDKs.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (storageInfo != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Photos: ${storageInfo.photoCount} (${formatBytes(storageInfo.photosBytes)})", style = MaterialTheme.typography.labelLarge)
                            Text("Cache: ${formatBytes(storageInfo.cacheBytes)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Device Free Space: ${formatBytes(storageInfo.freeBytes)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                // Offline Model Integrity Verification Status
                val modelLabel = when (modelStatus) {
                    is ModelStatus.Loading -> "Verifying bundled MediaPipe Lite model…"
                    is ModelStatus.Ready -> "Offline AI Model Verified (${formatBytes(modelStatus.bytesVerified)} • SHA ${modelStatus.sha256Prefix})"
                    is ModelStatus.Unavailable -> "Model Unavailable (${modelStatus.code}): ${modelStatus.reason}"
                }
                Text(
                    text = modelLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (modelStatus is ModelStatus.Ready) AlignmentReady else AlignmentWarning
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onClearCache,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_clear_cache")
                    ) { Text("Clear Cache") }
                    OutlinedButton(
                        onClick = onReverifyModel,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_verify_model")
                    ) { Text("Verify AI Model") }
                }
                OutlinedButton(
                    onClick = { confirmDeleteCustom = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_delete_custom_poses")
                ) {
                    Text("Delete Saved Custom Poses", color = MaterialTheme.colorScheme.error)
                }
            }

            // ABOUT
            SettingsGroup("About") {
                Text("${AppConfig.APP_NAME} v${AppConfig.APP_VERSION}", style = MaterialTheme.typography.titleMedium)
                Text(AppConfig.APP_TAGLINE, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "Open-source components: Jetpack Compose, Material 3, CameraX, MediaPipe Pose Landmarker Lite (on-device), Room, DataStore, Coil, Moshi, and Google Fonts (Space Grotesk & Inter).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (confirmDeleteCustom) {
        AlertDialog(
            onDismissRequest = { confirmDeleteCustom = false },
            title = { Text("Delete All Custom Poses?") },
            text = { Text("Starter poses will remain available. Imported custom poses will be permanently removed from this device.") },
            dismissButton = {
                TextButton(onClick = { confirmDeleteCustom = false }) { Text("Cancel") }
            },
            confirmButton = {
                Button(onClick = { onDeleteCustomPoses(); confirmDeleteCustom = false }) {
                    Text("Delete")
                }
            }
        )
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
