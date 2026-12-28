package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppContainer
import com.example.domain.matching.CoordMapper
import com.example.domain.matching.HumanPresenceValidator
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
    data class Preview(
        val landmarks: List<PoseLandmark>,
        val suggestedName: String,
        val suggestedFraming: PoseFraming = PoseFraming.UPPER_BODY
    ) : ImportPoseState()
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
            val uprightBitmap = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = context.contentResolver
                    val maxSide = 960

                    // 1. Read EXIF orientation without loading pixels into RAM.
                    val exifOrientation = runCatching {
                        resolver.openInputStream(uri)?.use { stream ->
                            ExifInterface(stream).getAttributeInt(
                                ExifInterface.TAG_ORIENTATION,
                                ExifInterface.ORIENTATION_NORMAL
                            )
                        } ?: ExifInterface.ORIENTATION_NORMAL
                    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

                    // 2. Decode bounds first to pick a safe power-of-two inSampleSize.
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    resolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, bounds)
                    } ?: error("Could not open selected photo.")
                    val srcW = bounds.outWidth
                    val srcH = bounds.outHeight
                    if (srcW <= 0 || srcH <= 0) error("Unable to decode image.")

                    var sampleSize = 1
                    var longest = maxOf(srcW, srcH)
                    while (longest / 2 >= maxSide) {
                        sampleSize *= 2
                        longest /= 2
                    }

                    // 3. Decode downsampled bitmap and apply exact upright EXIF transform.
                    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                    val decoded = resolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, decodeOpts)
                    } ?: error("Unable to decode image.")

                    val scaled = if (maxOf(decoded.width, decoded.height) > maxSide) {
                        val ratio = maxSide.toFloat() / maxOf(decoded.width, decoded.height).toFloat()
                        Bitmap.createScaledBitmap(
                            decoded,
                            (decoded.width * ratio).toInt().coerceAtLeast(1),
                            (decoded.height * ratio).toInt().coerceAtLeast(1),
                            true
                        ).also { if (it !== decoded) decoded.recycle() }
                    } else {
                        decoded
                    }

                    val exifTransform = CoordMapper.exifOrientationToTransform(exifOrientation)
                    if (exifTransform.rotationDegrees != 0f || exifTransform.flipHorizontal) {
                        val matrix = Matrix().apply {
                            if (exifTransform.flipHorizontal) postScale(-1f, 1f)
                            if (exifTransform.rotationDegrees != 0f) postRotate(exifTransform.rotationDegrees)
                        }
                        Bitmap.createBitmap(scaled, 0, 0, scaled.width, scaled.height, matrix, true).also {
                            if (it !== scaled) scaled.recycle()
                        }
                    } else {
                        scaled
                    }
                }
            }.getOrElse { e ->
                _importState.value = ImportPoseState.Error(e.message ?: "Failed to read selected photo.")
                return@launch
            }

            val analyzedWidth = uprightBitmap.width
            val analyzedHeight = uprightBitmap.height
            val result = try {
                container.poseDetectorEngine.detectStaticImage(uprightBitmap)
            } finally {
                if (!uprightBitmap.isRecycled) uprightBitmap.recycle()
            }

            result.onSuccess { rawLandmarks ->
                val presence = HumanPresenceValidator.validate(rawLandmarks)
                if (!presence.isValid) {
                    _importState.value = ImportPoseState.Error(
                        "No clear person detected in this photo. Choose a photo showing at least your head and shoulders clearly."
                    )
                    return@onSuccess
                }
                val isotropic = CoordMapper.toIsotropic(rawLandmarks, analyzedWidth, analyzedHeight)
                val inferredFraming = PoseValidator.inferFraming(isotropic)
                val validation = PoseValidator.validateLandmarks(isotropic, inferredFraming)
                if (!validation.isValid) {
                    _importState.value = ImportPoseState.Error(
                        "Pose landmarks were incomplete (${validation.errors.firstOrNull() ?: "unclear subject"}). Try a clearer photo."
                    )
                } else {
                    _importState.value = ImportPoseState.Preview(
                        landmarks = isotropic,
                        suggestedName = "Custom Pose",
                        suggestedFraming = inferredFraming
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
