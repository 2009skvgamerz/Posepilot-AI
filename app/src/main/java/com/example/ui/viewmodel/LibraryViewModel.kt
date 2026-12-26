package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppContainer
import com.example.domain.matching.PoseValidator
import com.example.domain.model.PoseCategory
import com.example.domain.model.PoseDefinition
import com.example.domain.model.PoseDifficulty
import com.example.domain.model.PoseEnvironment
import com.example.domain.model.PoseFraming
import com.example.domain.model.PoseLandmark
import com.example.domain.model.PoseOrientation
import com.example.domain.model.PosePosture
import com.example.domain.model.PoseSetting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class LibraryFilterState(
    val query: String = "",
    val category: PoseCategory? = null,
    val difficulty: PoseDifficulty? = null,
    val environment: PoseEnvironment? = null,
    val posture: PosePosture? = null,
    val framing: PoseFraming? = null,
    val setting: PoseSetting? = null,
    val onlyFavourites: Boolean = false,
    val onlyRecent: Boolean = false,
    val onlyCustom: Boolean = false
)

sealed class ImportPoseState {
    data object Idle : ImportPoseState()
    data object Processing : ImportPoseState()
    data class Preview(val landmarks: List<PoseLandmark>, val suggestedName: String) : ImportPoseState()
    data class Error(val message: String) : ImportPoseState()
    data object Saved : ImportPoseState()
}

class LibraryViewModel(private val container: AppContainer) : ViewModel() {

    private val _filters = MutableStateFlow(LibraryFilterState())
    val filters: StateFlow<LibraryFilterState> = _filters.asStateFlow()

    val filteredPoses: StateFlow<List<PoseDefinition>> = combine(
        container.poseRepository.allPoses,
        _filters
    ) { poses, f ->
        poses.filter { p ->
            val matchesQuery = f.query.isBlank() ||
                p.name.contains(f.query, ignoreCase = true) ||
                p.category.label.contains(f.query, ignoreCase = true) ||
                p.summary.contains(f.query, ignoreCase = true)
            val matchesCat = f.category == null || p.category == f.category
            val matchesDiff = f.difficulty == null || p.difficulty == f.difficulty
            val matchesEnv = f.environment == null || p.environments.contains(f.environment)
            val matchesPosture = f.posture == null || p.posture == f.posture
            val matchesFraming = f.framing == null || p.framing == f.framing
            val matchesSetting = f.setting == null || p.setting == f.setting || p.setting == PoseSetting.BOTH
            val matchesFav = !f.onlyFavourites || p.isFavourite
            val matchesRecent = !f.onlyRecent || p.lastUsedAt > 0L
            val matchesCustom = !f.onlyCustom || p.isCustom

            matchesQuery && matchesCat && matchesDiff && matchesEnv && matchesPosture &&
                matchesFraming && matchesSetting && matchesFav && matchesRecent && matchesCustom
        }.let { list ->
            if (f.onlyRecent) list.sortedByDescending { it.lastUsedAt } else list
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _importState = MutableStateFlow<ImportPoseState>(ImportPoseState.Idle)
    val importState: StateFlow<ImportPoseState> = _importState.asStateFlow()

    fun updateQuery(q: String) { _filters.value = _filters.value.copy(query = q) }
    fun setCategory(c: PoseCategory?) { _filters.value = _filters.value.copy(category = c, onlyFavourites = false, onlyRecent = false, onlyCustom = false) }
    fun setDifficulty(d: PoseDifficulty?) { _filters.value = _filters.value.copy(difficulty = d) }
    fun setEnvironment(e: PoseEnvironment?) { _filters.value = _filters.value.copy(environment = e) }
    fun setPosture(p: PosePosture?) { _filters.value = _filters.value.copy(posture = p) }
    fun setFraming(fr: PoseFraming?) { _filters.value = _filters.value.copy(framing = fr) }
    fun setSetting(s: PoseSetting?) { _filters.value = _filters.value.copy(setting = s) }

    fun applyQuickFilter(favs: Boolean = false, recent: Boolean = false, custom: Boolean = false) {
        _filters.value = LibraryFilterState(
            onlyFavourites = favs,
            onlyRecent = recent,
            onlyCustom = custom
        )
    }

    fun clearFilters() {
        _filters.value = LibraryFilterState()
    }

    fun importReferencePhoto(context: Context, uri: Uri) {
        viewModelScope.launch {
            _importState.value = ImportPoseState.Processing
            val bitmap = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val raw = BitmapFactory.decodeStream(stream) ?: error("Unable to decode image.")
                        val maxSide = 960
                        if (raw.width > maxSide || raw.height > maxSide) {
                            val ratio = maxSide.toFloat() / maxOf(raw.width, raw.height)
                            Bitmap.createScaledBitmap(
                                raw,
                                (raw.width * ratio).toInt().coerceAtLeast(1),
                                (raw.height * ratio).toInt().coerceAtLeast(1),
                                true
                            ).also { if (it !== raw) raw.recycle() }
                        } else raw
                    } ?: error("Could not open selected photo.")
                }
            }.getOrElse { e ->
                _importState.value = ImportPoseState.Error(e.message ?: "Failed to read selected photo.")
                return@launch
            }

            val result = container.poseDetectorEngine.detectStaticImage(bitmap)
            bitmap.recycle()

            result.onSuccess { landmarks ->
                val validation = PoseValidator.validateLandmarks(landmarks, PoseFraming.UPPER_BODY)
                if (!validation.isValid) {
                    _importState.value = ImportPoseState.Error(
                        "Pose landmarks were incomplete (${validation.errors.firstOrNull() ?: "unclear subject"}). Try a clearer photo."
                    )
                } else {
                    _importState.value = ImportPoseState.Preview(
                        landmarks = landmarks,
                        suggestedName = "Custom Pose"
                    )
                }
            }.onFailure { e ->
                _importState.value = ImportPoseState.Error(
                    e.message ?: "No suitable person detected in the selected photo."
                )
            }
        }
    }

    fun saveImportedPose(name: String, category: PoseCategory, framing: PoseFraming, landmarks: List<PoseLandmark>) {
        viewModelScope.launch {
            val cleanName = name.trim().ifBlank { "Custom Pose" }
            val pose = PoseDefinition(
                id = "custom_${UUID.randomUUID().toString().take(8)}",
                name = cleanName,
                category = category,
                difficulty = PoseDifficulty.MEDIUM,
                environments = listOf(PoseEnvironment.STUDIO, PoseEnvironment.HOME),
                orientation = PoseOrientation.PORTRAIT,
                framing = framing,
                posture = PosePosture.STANDING,
                setting = PoseSetting.BOTH,
                summary = "Custom pose extracted locally on-device from your reference photo.",
                steps = listOf(
                    "Position yourself matching the imported silhouette.",
                    "Align shoulders and hips first, then place hands.",
                    "Hold steady until PosePilot signals ready."
                ),
                landmarks = landmarks,
                isCustom = true
            )
            container.poseRepository.saveCustomPose(pose)
            _importState.value = ImportPoseState.Saved
        }
    }

    fun resetImportState() {
        _importState.value = ImportPoseState.Idle
    }
}
