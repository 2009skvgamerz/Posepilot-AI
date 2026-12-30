package com.example.ui.viewmodel

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppContainer
import com.example.domain.model.CapturedPhoto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GalleryViewModel(private val container: AppContainer) : ViewModel() {

    val photos: StateFlow<List<CapturedPhoto>> = container.galleryRepository.photosFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedIds: StateFlow<Set<Long>> = _selectedIds.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun toggleSelection(id: Long) {
        val current = _selectedIds.value
        _selectedIds.value = if (id in current) current - id else current + id
    }

    fun clearSelection() {
        _selectedIds.value = emptySet()
    }

    fun deletePhotos(ids: List<Long>) {
        viewModelScope.launch {
            container.galleryRepository.deletePhotos(ids)
            _selectedIds.value = _selectedIds.value - ids.toSet()
            _statusMessage.value = if (ids.size == 1) "Photo deleted." else "${ids.size} photos deleted."
        }
    }

    fun markBurstBest(burstGroupId: String, photoId: Long) {
        viewModelScope.launch {
            container.galleryRepository.markBurstBest(burstGroupId, photoId)
            _statusMessage.value = "Marked as best shot."
        }
    }

    fun exportPhoto(photo: CapturedPhoto) {
        viewModelScope.launch {
            container.galleryRepository.exportToDeviceGallery(photo)
                .onSuccess { _statusMessage.value = "Saved to Pictures/PosePilot." }
                .onFailure { _statusMessage.value = it.message ?: "Unable to export photo." }
        }
    }

    fun createShareIntent(photo: CapturedPhoto): Intent? =
        container.galleryRepository.createShareIntent(photo)

    fun clearStatus() {
        _statusMessage.value = null
    }
}
