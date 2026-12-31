package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppContainer
import com.example.domain.model.PoseEnvironment
import com.example.domain.model.ShotList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ShotListViewModel(
    private val container: AppContainer
) : ViewModel() {

    val shotLists: StateFlow<List<ShotList>> = container.shotListRepository.shotListsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedListId = MutableStateFlow<String?>(null)
    val selectedListId: StateFlow<String?> = _selectedListId.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun openShotList(id: String?) {
        _selectedListId.value = id
    }

    fun createShotList(
        title: String,
        environment: PoseEnvironment?,
        openAfterCreate: Boolean = true
    ) {
        viewModelScope.launch {
            val created = container.shotListRepository.createShotList(
                title = title,
                environment = environment
            )
            if (openAfterCreate) _selectedListId.value = created.id
            _statusMessage.value = "Created \"${created.title}\"."
        }
    }

    fun renameShotList(id: String, title: String, environment: PoseEnvironment?) {
        viewModelScope.launch {
            container.shotListRepository.renameShotList(id, title, environment)
            _statusMessage.value = "Updated shot list."
        }
    }

    fun deleteShotList(id: String) {
        viewModelScope.launch {
            container.shotListRepository.deleteShotList(id)
            if (_selectedListId.value == id) _selectedListId.value = null
            _statusMessage.value = "Shot list deleted."
        }
    }

    fun addPose(shotListId: String, poseId: String, poseName: String) {
        viewModelScope.launch {
            container.shotListRepository.addPose(shotListId, poseId)
            _statusMessage.value = "Added $poseName."
        }
    }

    fun removeItem(itemId: Long) {
        viewModelScope.launch {
            container.shotListRepository.removeItem(itemId)
        }
    }

    fun moveItemUp(shotListId: String, itemId: Long) {
        viewModelScope.launch {
            container.shotListRepository.moveItem(shotListId, itemId, delta = -1)
        }
    }

    fun moveItemDown(shotListId: String, itemId: Long) {
        viewModelScope.launch {
            container.shotListRepository.moveItem(shotListId, itemId, delta = 1)
        }
    }

    fun toggleItemCompleted(itemId: Long, currentlyCompleted: Boolean) {
        viewModelScope.launch {
            container.shotListRepository.setItemCompleted(
                itemId = itemId,
                completed = !currentlyCompleted,
                capturedPhotoId = null
            )
        }
    }

    fun resetShoot(shotListId: String) {
        viewModelScope.launch {
            container.shotListRepository.resetShoot(shotListId)
            _statusMessage.value = "Shoot progress reset."
        }
    }

    fun clearStatus() {
        _statusMessage.value = null
    }
}
