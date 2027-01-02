package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AccentOption
import com.example.domain.model.AppPreferences
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.ImageQualityOption
import com.example.domain.model.OverlayStyle
import com.example.domain.model.PerformanceMode
import com.example.domain.model.ThemeOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.posePilotDataStore: DataStore<Preferences> by preferencesDataStore(name = "posepilot_prefs")

class PreferencesStore(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val THEME = stringPreferencesKey("theme_option")
        val ACCENT = stringPreferencesKey("accent_option")
        val DEFAULT_FRONT_CAM = booleanPreferencesKey("default_front_cam")
        val GRID_VISIBLE = booleanPreferencesKey("grid_visible")
        val DEFAULT_TIMER = intPreferencesKey("default_timer")
        val CAPTURE_SOUND = booleanPreferencesKey("capture_sound")
        val IMAGE_QUALITY = stringPreferencesKey("image_quality")
        val GUIDANCE_ENABLED = booleanPreferencesKey("guidance_enabled")
        val SHOW_ALIGN_PERCENT = booleanPreferencesKey("show_align_percent")
        val OVERLAY_STYLE = stringPreferencesKey("overlay_style")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val VOICE_ENABLED = booleanPreferencesKey("voice_enabled")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val SPEECH_VOLUME = floatPreferencesKey("speech_volume")
        val SPEECH_LOCALE = stringPreferencesKey("speech_locale")
        val AUTO_CAPTURE = booleanPreferencesKey("auto_capture")
        val AUTO_STABILITY_SEC = floatPreferencesKey("auto_stability_sec")
        val AUTO_THRESHOLD = intPreferencesKey("auto_threshold")
        val PERFORMANCE_MODE = stringPreferencesKey("performance_mode")
        val ASPECT_RATIO = stringPreferencesKey("aspect_ratio")
        val GESTURE_SHUTTER = booleanPreferencesKey("gesture_shutter_enabled")
        val ADAPTIVE_PERFORMANCE = booleanPreferencesKey("adaptive_performance_enabled")
        val LITE_ANALYSIS_RES = booleanPreferencesKey("lite_analysis_resolution")
    }

    val preferencesFlow: Flow<AppPreferences> = context.posePilotDataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { p ->
        AppPreferences(
            onboardingCompleted = p[Keys.ONBOARDING_COMPLETED] ?: false,
            themeOption = enumOrDefault(p[Keys.THEME], ThemeOption.DARK),
            accentOption = enumOrDefault(p[Keys.ACCENT], AccentOption.ELECTRIC_BLUE),
            defaultUseFrontCamera = p[Keys.DEFAULT_FRONT_CAM] ?: false,
            gridVisible = p[Keys.GRID_VISIBLE] ?: true,
            defaultTimerSeconds = p[Keys.DEFAULT_TIMER] ?: 0,
            captureSoundEnabled = p[Keys.CAPTURE_SOUND] ?: true,
            imageQuality = enumOrDefault(p[Keys.IMAGE_QUALITY], ImageQualityOption.MAXIMUM),
            guidanceEnabled = p[Keys.GUIDANCE_ENABLED] ?: true,
            showAlignmentPercent = p[Keys.SHOW_ALIGN_PERCENT] ?: true,
            overlayStyle = enumOrDefault(p[Keys.OVERLAY_STYLE], OverlayStyle.SKELETON),
            overlayOpacity = (p[Keys.OVERLAY_OPACITY] ?: 0.78f).coerceIn(0.2f, 1.0f),
            voiceEnabled = p[Keys.VOICE_ENABLED] ?: false,
            speechRate = (p[Keys.SPEECH_RATE] ?: 1.0f).coerceIn(0.6f, 1.5f),
            speechVolume = (p[Keys.SPEECH_VOLUME] ?: 1.0f).coerceIn(0.1f, 1.0f),
            speechLanguageTag = p[Keys.SPEECH_LOCALE] ?: "en-US",
            autoCaptureEnabled = p[Keys.AUTO_CAPTURE] ?: false,
            autoStabilitySeconds = (p[Keys.AUTO_STABILITY_SEC] ?: 1.6f).coerceIn(0.8f, 4.0f),
            autoThresholdPercent = (p[Keys.AUTO_THRESHOLD] ?: 82).coerceIn(65, 95),
            performanceMode = enumOrDefault(p[Keys.PERFORMANCE_MODE], PerformanceMode.BALANCED),
            aspectRatio = enumOrDefault(p[Keys.ASPECT_RATIO], AspectRatioOption.RATIO_4_3),
            gestureShutterEnabled = p[Keys.GESTURE_SHUTTER] ?: false,
            adaptivePerformanceEnabled = p[Keys.ADAPTIVE_PERFORMANCE] ?: true,
            liteAnalysisResolution = p[Keys.LITE_ANALYSIS_RES] ?: false
        )
    }

    suspend fun update(transform: (AppPreferences) -> AppPreferences) {
        context.posePilotDataStore.edit { p ->
            val current = AppPreferences(
                onboardingCompleted = p[Keys.ONBOARDING_COMPLETED] ?: false,
                themeOption = enumOrDefault(p[Keys.THEME], ThemeOption.DARK),
                accentOption = enumOrDefault(p[Keys.ACCENT], AccentOption.ELECTRIC_BLUE),
                defaultUseFrontCamera = p[Keys.DEFAULT_FRONT_CAM] ?: false,
                gridVisible = p[Keys.GRID_VISIBLE] ?: true,
                defaultTimerSeconds = p[Keys.DEFAULT_TIMER] ?: 0,
                captureSoundEnabled = p[Keys.CAPTURE_SOUND] ?: true,
                imageQuality = enumOrDefault(p[Keys.IMAGE_QUALITY], ImageQualityOption.MAXIMUM),
                guidanceEnabled = p[Keys.GUIDANCE_ENABLED] ?: true,
                showAlignmentPercent = p[Keys.SHOW_ALIGN_PERCENT] ?: true,
                overlayStyle = enumOrDefault(p[Keys.OVERLAY_STYLE], OverlayStyle.SKELETON),
                overlayOpacity = p[Keys.OVERLAY_OPACITY] ?: 0.78f,
                voiceEnabled = p[Keys.VOICE_ENABLED] ?: false,
                speechRate = p[Keys.SPEECH_RATE] ?: 1.0f,
                speechVolume = p[Keys.SPEECH_VOLUME] ?: 1.0f,
                speechLanguageTag = p[Keys.SPEECH_LOCALE] ?: "en-US",
                autoCaptureEnabled = p[Keys.AUTO_CAPTURE] ?: false,
                autoStabilitySeconds = p[Keys.AUTO_STABILITY_SEC] ?: 1.6f,
                autoThresholdPercent = p[Keys.AUTO_THRESHOLD] ?: 82,
                performanceMode = enumOrDefault(p[Keys.PERFORMANCE_MODE], PerformanceMode.BALANCED),
                aspectRatio = enumOrDefault(p[Keys.ASPECT_RATIO], AspectRatioOption.RATIO_4_3),
                gestureShutterEnabled = p[Keys.GESTURE_SHUTTER] ?: false,
                adaptivePerformanceEnabled = p[Keys.ADAPTIVE_PERFORMANCE] ?: true,
                liteAnalysisResolution = p[Keys.LITE_ANALYSIS_RES] ?: false
            )
            val next = transform(current)
            p[Keys.ONBOARDING_COMPLETED] = next.onboardingCompleted
            p[Keys.THEME] = next.themeOption.name
            p[Keys.ACCENT] = next.accentOption.name
            p[Keys.DEFAULT_FRONT_CAM] = next.defaultUseFrontCamera
            p[Keys.GRID_VISIBLE] = next.gridVisible
            p[Keys.DEFAULT_TIMER] = next.defaultTimerSeconds
            p[Keys.CAPTURE_SOUND] = next.captureSoundEnabled
            p[Keys.IMAGE_QUALITY] = next.imageQuality.name
            p[Keys.GUIDANCE_ENABLED] = next.guidanceEnabled
            p[Keys.SHOW_ALIGN_PERCENT] = next.showAlignmentPercent
            p[Keys.OVERLAY_STYLE] = next.overlayStyle.name
            p[Keys.OVERLAY_OPACITY] = next.overlayOpacity
            p[Keys.VOICE_ENABLED] = next.voiceEnabled
            p[Keys.SPEECH_RATE] = next.speechRate
            p[Keys.SPEECH_VOLUME] = next.speechVolume
            p[Keys.SPEECH_LOCALE] = next.speechLanguageTag
            p[Keys.AUTO_CAPTURE] = next.autoCaptureEnabled
            p[Keys.AUTO_STABILITY_SEC] = next.autoStabilitySeconds
            p[Keys.AUTO_THRESHOLD] = next.autoThresholdPercent
            p[Keys.PERFORMANCE_MODE] = next.performanceMode.name
            p[Keys.ASPECT_RATIO] = next.aspectRatio.name
            p[Keys.GESTURE_SHUTTER] = next.gestureShutterEnabled
            p[Keys.ADAPTIVE_PERFORMANCE] = next.adaptivePerformanceEnabled
            p[Keys.LITE_ANALYSIS_RES] = next.liteAnalysisResolution
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, fallback: T): T {
        if (name == null) return fallback
        return runCatching { enumValueOf<T>(name) }.getOrDefault(fallback)
    }
}
