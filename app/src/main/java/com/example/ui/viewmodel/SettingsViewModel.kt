package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppContainer
import com.example.data.local.StorageInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val _storageInfo = MutableStateFlow<StorageInfo?>(null)
    val storageInfo: StateFlow<StorageInfo?> = _storageInfo.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val availableLocales: List<Pair<String, String>>
        get() = container.voiceCoach.availableEnglishOrLocales()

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
