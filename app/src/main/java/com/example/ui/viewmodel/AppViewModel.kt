package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppContainer
import com.example.domain.model.AppPreferences
import com.example.domain.model.ModelStatus
import com.example.domain.model.PoseDefinition
import com.example.domain.model.PoseEnvironment
import com.example.domain.recommendation.RecommendationEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(private val container: AppContainer) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = container.preferencesStore.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppPreferences())

    val allPoses: StateFlow<List<PoseDefinition>> = container.poseRepository.allPoses
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedEnvironment = MutableStateFlow(PoseEnvironment.STREET)
    val selectedEnvironment: StateFlow<PoseEnvironment> = _selectedEnvironment.asStateFlow()

    val recommendedPoses: StateFlow<List<PoseDefinition>> = combine(
        allPoses,
        _selectedEnvironment
    ) { poses, env ->
        RecommendationEngine.recommend(poses, env, limit = 8)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _modelStatus = MutableStateFlow<ModelStatus>(ModelStatus.Loading)
    val modelStatus: StateFlow<ModelStatus> = _modelStatus.asStateFlow()

    init {
        viewModelScope.launch {
            _modelStatus.value = container.modelVerifier.verifyBundledModel()
        }
    }

    fun selectEnvironment(env: PoseEnvironment) {
        _selectedEnvironment.value = env
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            container.preferencesStore.update { it.copy(onboardingCompleted = true) }
        }
    }

    fun toggleFavourite(poseId: String) {
        viewModelScope.launch {
            container.poseRepository.toggleFavourite(poseId)
        }
    }

    fun markPoseUsed(poseId: String) {
        viewModelScope.launch {
            container.poseRepository.markUsed(poseId)
        }
    }

    fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
        viewModelScope.launch {
            container.preferencesStore.update(transform)
        }
    }

    fun deleteCustomPose(poseId: String) {
        viewModelScope.launch {
            container.poseRepository.deleteCustomPose(poseId)
        }
    }

    fun reverifyModel() {
        viewModelScope.launch {
            _modelStatus.value = ModelStatus.Loading
            _modelStatus.value = container.modelVerifier.verifyBundledModel(forceRecheck = true)
        }
    }
}
