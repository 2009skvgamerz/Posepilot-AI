package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ai.SpeechLocaleOption
import com.example.ai.VoicePackAvailability
import com.example.domain.coaching.CueLocalizer
import com.example.domain.model.AppPreferences
import com.example.ui.theme.AlignmentAlmost
import com.example.ui.theme.AlignmentReady

/**
 * Clean, scannable Voice Guidance card with a single-row language picker sheet,
 * direct offline voice-pack download launcher, voice preview button, and
 * collapsible speed/volume controls.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceGuidanceCard(
    prefs: AppPreferences,
    localeStatuses: List<SpeechLocaleOption>,
    effectiveLocaleTag: String,
    ttsReady: Boolean,
    onUpdatePrefs: ((AppPreferences) -> AppPreferences) -> Unit,
    onRefreshVoicePacks: () -> Unit,
    onPreviewVoice: () -> Unit,
    onStatusMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var showLanguageSheet by remember { mutableStateOf(false) }
    var showTuning by remember { mutableStateOf(false) }

    val selectedOption = localeStatuses.firstOrNull { it.locale.tag == prefs.speechLanguageTag }
        ?: localeStatuses.firstOrNull()
    val needsPack = selectedOption?.availability == VoicePackAvailability.PACK_NEEDED
    val isReady = selectedOption?.availability == VoicePackAvailability.INSTALLED

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Voice Guidance",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )

            // Main enable toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Spoken Coaching",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        text = "Pose tips and countdowns, 100% offline",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = prefs.voiceEnabled,
                    onCheckedChange = { enabled ->
                        onUpdatePrefs { it.copy(voiceEnabled = enabled) }
                    },
                    modifier = Modifier.testTag("settings_voice_toggle")
                )
            }

            AnimatedVisibility(
                visible = prefs.voiceEnabled,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!ttsReady) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = AlignmentAlmost.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, AlignmentAlmost.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Speech engine isn't ready on this phone.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Button(
                                    onClick = {
                                        if (!launchVoiceDownload(context)) {
                                            onStatusMessage("Open Android Settings → Text-to-speech to set up voices.")
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_open_tts_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Set Up Speech Engine")
                                }
                            }
                        }
                    }

                    // Single clean Language row opening a vertical picker sheet
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { showLanguageSheet = true }
                            .testTag("settings_voice_language_row")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Language",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = selectedOption?.locale?.displayName ?: "English (US)",
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                VoiceAvailabilityBadge(
                                    availability = selectedOption?.availability ?: VoicePackAvailability.CHECKING
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "Choose language",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // Show download CTA only when the chosen offline voice isn't installed
                    if (needsPack && ttsReady) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = AlignmentAlmost.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, AlignmentAlmost.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val fallbackLabel = CueLocalizer.supportedLocales
                                    .firstOrNull { it.tag == effectiveLocaleTag }
                                    ?.displayName ?: "English"
                                Text(
                                    text = "Not downloaded yet. Using $fallbackLabel for now.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Button(
                                    onClick = {
                                        if (!launchVoiceDownload(context)) {
                                            onStatusMessage("Open Android Settings → Text-to-speech to download offline voices.")
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_open_tts_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Download Voice Pack")
                                }
                            }
                        }
                    }

                    // Simple test + refresh row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onPreviewVoice,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_test_voice_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isReady || needsPack) "Test Voice" else "Test")
                        }
                        IconButton(
                            onClick = onRefreshVoicePacks,
                            modifier = Modifier.testTag("settings_refresh_tts_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh voice packs",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Collapsible Speed & Volume controls to keep the section calm
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showTuning = !showTuning }
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Speed & volume",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${String.format("%.1f×", prefs.speechRate)} • ${(prefs.speechVolume * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = if (showTuning) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (showTuning) "Hide speed and volume" else "Adjust speed and volume",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    AnimatedVisibility(visible = showTuning) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Speed", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    String.format("%.1f×", prefs.speechRate),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Slider(
                                value = prefs.speechRate,
                                onValueChange = { r -> onUpdatePrefs { it.copy(speechRate = r) } },
                                valueRange = 0.6f..1.5f
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Volume", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    "${(prefs.speechVolume * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Slider(
                                value = prefs.speechVolume,
                                onValueChange = { v -> onUpdatePrefs { it.copy(speechVolume = v) } },
                                valueRange = 0.2f..1.0f
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLanguageSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showLanguageSheet = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Coaching Language",
                        style = MaterialTheme.typography.titleLarge
                    )
                    TextButton(
                        onClick = {
                            if (!launchVoiceDownload(context)) {
                                onStatusMessage("Open Android Settings → Text-to-speech to download offline voices.")
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("sheet_download_voices_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Get Voices")
                    }
                }
                Text(
                    text = "Only offline voices are used so coaching works in Airplane Mode.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))

                localeStatuses.forEach { option ->
                    val selected = prefs.speechLanguageTag == option.locale.tag
                    val installed = option.availability == VoicePackAvailability.INSTALLED
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = if (selected) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                        } else {
                            null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onUpdatePrefs { it.copy(speechLanguageTag = option.locale.tag) }
                                showLanguageSheet = false
                            }
                            .testTag("speech_locale_${option.locale.tag.lowercase().replace('-', '_')}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = option.locale.displayName,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    text = when (option.availability) {
                                        VoicePackAvailability.INSTALLED -> "Ready offline"
                                        VoicePackAvailability.PACK_NEEDED -> "Not downloaded • uses English"
                                        VoicePackAvailability.CHECKING -> "Checking…"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (installed) AlignmentReady else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else if (option.availability == VoicePackAvailability.PACK_NEEDED) {
                                TextButton(
                                    onClick = {
                                        if (!launchVoiceDownload(context)) {
                                            onStatusMessage("Open Android Settings → Text-to-speech to download offline voices.")
                                        }
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Download")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceAvailabilityBadge(availability: VoicePackAvailability) {
    val label: String
    val bgColor = when (availability) {
        VoicePackAvailability.INSTALLED -> {
            label = "Ready"
            AlignmentReady.copy(alpha = 0.16f)
        }
        VoicePackAvailability.PACK_NEEDED -> {
            label = "Download"
            AlignmentAlmost.copy(alpha = 0.18f)
        }
        VoicePackAvailability.CHECKING -> {
            label = "Checking"
            MaterialTheme.colorScheme.surfaceVariant
        }
    }
    val fgColor = when (availability) {
        VoicePackAvailability.INSTALLED -> AlignmentReady
        VoicePackAvailability.PACK_NEEDED -> AlignmentAlmost
        VoicePackAvailability.CHECKING -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bgColor
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fgColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/**
 * Opens Android's built-in TTS voice download screen first, falling back to
 * general TTS settings if the device doesn't expose ACTION_INSTALL_TTS_DATA.
 */
internal fun launchVoiceDownload(context: Context): Boolean {
    val downloadIntent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (runCatching { context.startActivity(downloadIntent) }.isSuccess) {
        return true
    }
    val settingsIntent = Intent("com.android.settings.TTS_SETTINGS").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching { context.startActivity(settingsIntent) }.isSuccess
}
