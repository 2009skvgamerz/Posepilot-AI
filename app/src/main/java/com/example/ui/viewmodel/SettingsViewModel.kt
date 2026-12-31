package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.SpeechLocaleOption
import com.example.core.AppContainer
import com.example.data.local.StorageInfo
import com.example.domain.model.AppPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val _storageInfo = MutableStateFlow<StorageInfo?>(null)
    val storageInfo: StateFlow<StorageInfo?> = _storageInfo.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val ttsReady: StateFlow<Boolean> = container.voiceCoach.ttsReady
    val localeStatuses: StateFlow<List<SpeechLocaleOption>> = container.voiceCoach.localeStatuses
    val effectiveLocaleTag: StateFlow<String> = container.voiceCoach.effectiveLocaleTag

    val availableLocales: List<Pair<String, String>>
        get() = container.voiceCoach.availableEnglishOrLocales()

    fun refreshVoicePacks() {
        container.voiceCoach.refreshLocaleAvailability()
    }

    fun applyVoiceConfig(prefs: AppPreferences) {
        container.voiceCoach.applyConfig(
            localeTag = prefs.speechLanguageTag,
            rate = prefs.speechRate,
            volume = prefs.speechVolume
        )
    }

    fun previewVoice(prefs: AppPreferences) {
        applyVoiceConfig(prefs)
        if (!container.voiceCoach.ttsReady.value) {
            _message.value = "Text-to-speech isn't available yet on this device."
            return
        }
        container.voiceCoach.speakSampleCue()
    }

    fun showMessage(text: String) {
        _message.value = text
    }

    fun refreshStorage() {
        viewModelScope.launch {
            _storageInfo.value = container.galleryRepository.getStorageInfo()
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            val freed = container.galleryRepository.clearCache()
            refreshStorage()
            _message.value = "Cleared ${formatBytes(freed)} of cached data."
        }
    }

    fun deleteAllCustomPoses() {
        viewModelScope.launch {
            container.poseRepository.deleteAllCustomPoses()
            _message.value = "Deleted all saved custom poses."
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    fun formatBytes(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) String.format("%.1f MB", mb) else "${bytes / 1024} KB"
    }
}
