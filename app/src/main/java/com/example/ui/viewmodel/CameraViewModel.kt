package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AdaptiveFpsGovernor
import com.example.ai.FrameGate
import com.example.ai.LivePoseDetection
import com.example.ai.ThermalLevel
import com.example.camera.AnalyzedFrame
import com.example.camera.CameraCapabilities
import com.example.camera.CameraManager
import com.example.core.AppContainer
import com.example.domain.camera.AspectRatioCropper
import com.example.domain.camera.NormalizedCropRect
import com.example.domain.coaching.AutoCaptureController
import com.example.domain.coaching.CoachCue
import com.example.domain.coaching.CoachEngine
import com.example.domain.coaching.CueId
import com.example.domain.coaching.CueLocalizer
import com.example.domain.coaching.GestureShutterDetector
import com.example.domain.gallery.BestShotEvaluator
import com.example.domain.matching.CameraPoseCapture
import com.example.domain.matching.HumanPresenceTracker
import com.example.domain.matching.HumanPresenceValidator
import com.example.domain.matching.MultiPersonMatcher
import com.example.domain.matching.PoseMatcher
import com.example.domain.matching.PoseSnapshotResult
import com.example.domain.model.AlignmentStage
import com.example.domain.model.AppPreferences
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.CameraMode
import com.example.domain.model.CompositionMetrics
import com.example.domain.model.LandmarkIndices
import com.example.domain.model.ModelStatus
import com.example.domain.model.MultiPersonResult
import com.example.domain.model.NormalizedRect
import com.example.domain.model.OverlayStyle
import com.example.domain.model.OverlayTransform
import com.example.domain.model.PoseCategory
import com.example.domain.model.PoseDefinition
import com.example.domain.model.PoseFraming
import com.example.domain.model.PoseLandmark
import com.example.domain.model.PoseMatchResult
import com.example.domain.model.ShotList
import com.example.domain.photography.CompositionAnalyzer
import com.example.domain.photography.GroupFramingEvaluator
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

import androidx.compose.runtime.Immutable

enum class CountdownPurpose {
    CAPTURE_PHOTO,
    SAVE_POSE
}

@Immutable
data class CameraUiState(
    val useFrontCamera: Boolean = false,
    val flashEnabled: Boolean = false,
    val capabilities: CameraCapabilities = CameraCapabilities(),
    val mode: CameraMode = CameraMode.POSE_COACH,
    val activePose: PoseDefinition? = null,
    val overlayTransform: OverlayTransform = OverlayTransform(),
    val showGrid: Boolean = true,
    val guidanceEnabled: Boolean = true,
    val voiceEnabled: Boolean = false,
    val autoCaptureEnabled: Boolean = false,
    val gestureShutterEnabled: Boolean = false,
    val gestureDisabledByPose: Boolean = false,
    val timerSeconds: Int = 0,
    val activeCountdown: Int? = null,
    val countdownTotalSeconds: Int = 0,
    val countdownPurpose: CountdownPurpose = CountdownPurpose.CAPTURE_PHOTO,
    val isCapturing: Boolean = false,
    val cameraReady: Boolean = false,
    val cameraBindError: String? = null,
    val burstEnabled: Boolean = false,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val exposureIndex: Int = 0,
    val exposureEvLabel: String = "0.0 EV",
    val groupExpectedCount: Int = 2,
    val modelStatus: ModelStatus = ModelStatus.Loading,
    val isThermallyThrottled: Boolean = false,
    val thermalLevel: ThermalLevel = ThermalLevel.NORMAL,
    val isLiteSpeedActive: Boolean = false,
    val effectiveTargetFps: Int = 14,
    val lastCapturedPath: String? = null,
    val errorBanner: String? = null,
    val successToast: String? = null,
    val lowStorageWarning: Boolean = false
)

/**
 * Rapidly changing pose-detection, coaching, composition, and auto-capture state.
 * Collected only inside small leaf overlay/status composables to avoid full-screen recompositions.
 */
@Immutable
data class LivePoseUiState(
    val liveLandmarks: List<PoseLandmark> = emptyList(),
    val liveAllPoses: List<List<PoseLandmark>> = emptyList(),
    val liveImageWidth: Int = 0,
    val liveImageHeight: Int = 0,
    val hasValidPerson: Boolean = false,
    val lastInferenceMs: Long = 0L,
    val matchResult: PoseMatchResult = PoseMatchResult(
        recommendedCorrection = HumanPresenceValidator.NO_PERSON_MESSAGE
    ),
    val warningJointIndices: Set<Int> = emptySet(),
    val coachInstruction: String = HumanPresenceValidator.noPersonHint(
        lowLight = false,
        mode = CameraMode.POSE_COACH,
        activeFraming = null
    ),
    val composition: CompositionMetrics = CompositionMetrics(
        primaryTip = HumanPresenceValidator.noPersonHint(
            lowLight = false,
            mode = CameraMode.PHOTOGRAPHER,
            activeFraming = null
        )
    ),
    val multiPerson: MultiPersonResult = MultiPersonResult(
        statusMessage = HumanPresenceValidator.noPersonHint(
            lowLight = false,
            mode = CameraMode.GROUP,
            activeFraming = null
        )
    ),
    val autoCaptureProgress: Float = 0f,
    val autoCaptureArmed: Boolean = false,
    val gestureHoldProgress: Float = 0f,
    val gestureHolding: Boolean = false,
    val gestureCoolingDown: Boolean = false
)

class CameraViewModel(
    private val container: AppContainer,
    val cameraManager: CameraManager
) : ViewModel() {

    private val humanPresenceTracker = HumanPresenceTracker()
    private val poseMatcher = PoseMatcher()
    private val multiPersonMatcher = MultiPersonMatcher()
    private val coachEngine = CoachEngine()
    private val autoCaptureController = AutoCaptureController()
    private val adaptiveFpsGovernor = AdaptiveFpsGovernor()
    private var activeAiMaxPoses: Int = 1
    private val gestureShutterDetector = GestureShutterDetector()

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private val _liveState = MutableStateFlow(LivePoseUiState())
    val liveState: StateFlow<LivePoseUiState> = _liveState.asStateFlow()

    private val _savePoseState = MutableStateFlow<ImportPoseState>(ImportPoseState.Idle)
    val savePoseState: StateFlow<ImportPoseState> = _savePoseState.asStateFlow()

    private val _activeShotListId = MutableStateFlow<String?>(null)
    val activeShotList: StateFlow<ShotList?> = combine(
        _activeShotListId,
        container.shotListRepository.shotListsFlow
    ) { id, lists ->
        id?.let { target -> lists.firstOrNull { it.id == target } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val effectiveLocaleTag: StateFlow<String> = container.voiceCoach.effectiveLocaleTag

    @Volatile
    private var knownPosesById: Map<String, PoseDefinition> = emptyMap()

    @Volatile
    private var latestLuminance: Float = 128f

    @Volatile
    private var latestHorizonRollDeg: Float = 0f

    @Volatile
    private var latestFramingCompleteness: Float = 0.8f

    @Volatile
    private var latestCropRect: NormalizedCropRect = NormalizedCropRect.FULL

    @Volatile
    private var currentPrefs: AppPreferences = AppPreferences()

    @Volatile
    private var isAiActive = false

    private var hasAppliedInitialPrefs = false
    private var countdownJobRunning = false
    private var countdownJob: Job? = null

    fun currentFrameCropRect(frameWidth: Int = 0, frameHeight: Int = 0): NormalizedCropRect {
        val state = _uiState.value
        val w = when {
            frameWidth > 0 -> frameWidth
            state.capabilities.previewWidth > 0 -> state.capabilities.previewWidth
            _liveState.value.liveImageWidth > 0 -> _liveState.value.liveImageWidth
            else -> 0
        }
        val h = when {
            frameHeight > 0 -> frameHeight
            state.capabilities.previewHeight > 0 -> state.capabilities.previewHeight
            _liveState.value.liveImageHeight > 0 -> _liveState.value.liveImageHeight
            else -> 0
        }
        return AspectRatioCropper.computeNormalizedCrop(w, h, state.aspectRatio)
    }

    private fun formatEvLabel(index: Int, stepEv: Float): String {
        val ev = index * stepEv
        val rounded = kotlin.math.round(ev * 10f) / 10f
        return when {
            rounded > 0f -> String.format(java.util.Locale.US, "+%.1f EV", rounded)
            rounded < 0f -> String.format(java.util.Locale.US, "%.1f EV", rounded)
            else -> "0.0 EV"
        }
    }

    fun applyInitialPreferences(prefs: AppPreferences, preselectedPose: PoseDefinition?) {
        currentPrefs = prefs
        if (!hasAppliedInitialPrefs) {
            hasAppliedInitialPrefs = true
            _uiState.update { state ->
                val resolvedPose = preselectedPose ?: state.activePose
                state.copy(
                    useFrontCamera = prefs.defaultUseFrontCamera,
                    showGrid = prefs.gridVisible,
                    guidanceEnabled = prefs.guidanceEnabled,
                    voiceEnabled = prefs.voiceEnabled,
                    autoCaptureEnabled = prefs.autoCaptureEnabled,
                    gestureShutterEnabled = prefs.gestureShutterEnabled,
                    gestureDisabledByPose = GestureShutterDetector.isRaisedWristPose(resolvedPose?.landmarks),
                    timerSeconds = prefs.defaultTimerSeconds,
                    aspectRatio = prefs.aspectRatio,
                    overlayTransform = state.overlayTransform.copy(
                        style = prefs.overlayStyle,
                        opacity = prefs.overlayOpacity
                    ),
                    activePose = resolvedPose
                )
            }
            latestCropRect = currentFrameCropRect()
        } else if (preselectedPose != null && _uiState.value.activePose?.id != preselectedPose.id) {
            selectPose(preselectedPose)
        }
        container.voiceCoach.applyConfig(
            localeTag = prefs.speechLanguageTag,
            rate = prefs.speechRate,
            volume = prefs.speechVolume,
            initIfNeeded = prefs.voiceEnabled
        )
        syncAdaptiveBudget(nowMs = android.os.SystemClock.uptimeMillis())
    }

    private fun syncAdaptiveBudget(nowMs: Long = android.os.SystemClock.uptimeMillis()): Int {
        val snap = adaptiveFpsGovernor.evaluate(
            performanceMode = currentPrefs.performanceMode,
            thermalLevel = container.poseDetectorEngine.thermalLevel,
            maxPoses = activeAiMaxPoses,
            adaptiveEnabled = currentPrefs.adaptivePerformanceEnabled,
            liteResolutionRequested = currentPrefs.liteAnalysisResolution,
            nowMs = nowMs
        )
        cameraManager.updateAnalysisMaxDim(snap.recommendedMaxDim)
        val prev = _uiState.value
        if (prev.isLiteSpeedActive != snap.isLiteSpeedActive || prev.effectiveTargetFps != snap.effectiveFps) {
            _uiState.update {
                it.copy(
                    isLiteSpeedActive = snap.isLiteSpeedActive,
                    effectiveTargetFps = snap.effectiveFps
                )
            }
        }
        return snap.effectiveFps
    }

    fun updateAvailablePoses(allPoses: List<PoseDefinition>) {
        if (allPoses.isNotEmpty()) {
            knownPosesById = allPoses.associateBy { it.id }
        }
    }

    fun setActiveShotList(shotListId: String?, allPoses: List<PoseDefinition>) {
        if (allPoses.isNotEmpty()) {
            knownPosesById = allPoses.associateBy { it.id }
        }
        if (shotListId.isNullOrBlank()) {
            _activeShotListId.value = null
            return
        }
        val alreadyActive = _activeShotListId.value == shotListId
        _activeShotListId.value = shotListId
        viewModelScope.launch {
            val list = container.shotListRepository.getShotList(shotListId)
            if (list == null) {
                _activeShotListId.value = null
                _uiState.update { it.copy(successToast = "Shot list no longer exists.") }
                return@launch
            }
            val availableIds = knownPosesById.keys
            val validItems = list.availableItems(availableIds)
            if (validItems.isEmpty()) {
                _activeShotListId.value = null
                _uiState.update {
                    it.copy(successToast = "All poses in \"${list.title}\" were removed.")
                }
                return@launch
            }
            val currentPoseId = _uiState.value.activePose?.id
            val currentStillInList = currentPoseId != null && validItems.any { it.poseId == currentPoseId }
            if (!alreadyActive || !currentStillInList) {
                val targetItem = list.nextPendingItem(availableIds) ?: validItems.first()
                knownPosesById[targetItem.poseId]?.let { selectPose(it) }
            }
        }
    }

    fun clearActiveShotList() {
        _activeShotListId.value = null
    }

    private fun requiredMaxPoses(mode: CameraMode, pose: PoseDefinition?): Int {
        return when {
            pose != null && pose.isMultiPersonPose ->
                pose.allFigures.size.coerceIn(2, GroupFramingEvaluator.MAX_SUPPORTED_PEOPLE)
            mode == CameraMode.GROUP -> GroupFramingEvaluator.MAX_SUPPORTED_PEOPLE
            else -> 1
        }
    }

    fun startAiPipeline(maxPoses: Int = requiredMaxPoses(_uiState.value.mode, _uiState.value.activePose)) {
        isAiActive = true
        activeAiMaxPoses = maxPoses.coerceIn(1, GroupFramingEvaluator.MAX_SUPPORTED_PEOPLE)
        container.poseDetectorEngine.startThermalMonitoring { level ->
            _uiState.update {
                it.copy(
                    thermalLevel = level,
                    isThermallyThrottled = level != ThermalLevel.NORMAL
                )
            }
            syncAdaptiveBudget(android.os.SystemClock.uptimeMillis())
        }
        viewModelScope.launch {
            _uiState.update { it.copy(modelStatus = ModelStatus.Loading) }
            val status = container.poseDetectorEngine.initializeLive(
                maxPoses = activeAiMaxPoses,
                onDetection = ::onPoseDetected,
                onError = { msg ->
                    _uiState.update { it.copy(errorBanner = msg) }
                }
            )
            if (isAiActive) {
                _uiState.update { it.copy(modelStatus = status) }
            }
        }
    }

    fun stopAiPipeline() {
        isAiActive = false
        countdownJob?.cancel()
        countdownJob = null
        countdownJobRunning = false
        _uiState.update {
            it.copy(
                activeCountdown = null,
                countdownTotalSeconds = 0,
                countdownPurpose = CountdownPurpose.CAPTURE_PHOTO
            )
        }
        container.poseDetectorEngine.stopThermalMonitoring()
        container.poseDetectorEngine.closeLive()
        container.voiceCoach.stop()
        adaptiveFpsGovernor.reset()
        clearLiveDetection()
    }

    /**
     * Pre-decode gate called by CameraManager before converting/rotating an ImageProxy.
     */
    fun shouldAnalyzeFrame(nowMs: Long): Boolean {
        if (!isAiActive) return false
        if (_uiState.value.modelStatus !is ModelStatus.Ready) return false
        val targetFps = syncAdaptiveBudget(nowMs)
        return container.poseDetectorEngine.canAcceptFrame(
            performanceMode = currentPrefs.performanceMode,
            nowMs = nowMs,
            fpsOverride = targetFps
        )
    }

    /**
     * Receives low-cadence direct luma samples even when AI inference is skipped or unavailable.
     */
    fun onLuminanceUpdated(meanLuminance: Float) {
        latestLuminance = meanLuminance
        if (!isAiActive) return
        if (_uiState.value.modelStatus !is ModelStatus.Ready && _uiState.value.mode == CameraMode.PHOTOGRAPHER) {
            val localeTag = container.voiceCoach.effectiveLocaleTag.value
            val hintCue = HumanPresenceValidator.noPersonHintCue(
                lowLight = latestLuminance < 58f,
                mode = CameraMode.PHOTOGRAPHER,
                activeFraming = null
            )
            val comp = CompositionAnalyzer.analyze(
                landmarks = null,
                meanLuminance = latestLuminance,
                horizonRollDeg = latestHorizonRollDeg,
                localeTag = localeTag
            ).copy(
                primaryTip = CueLocalizer.format(hintCue, localeTag),
                primaryTipCue = hintCue
            )
            _liveState.update { it.copy(composition = comp) }
        }
    }

    /**
     * Submits a prepared bitmap to MediaPipe. Returns true only if MediaPipe accepted and retained it.
     */
    fun onFrameAnalyzed(frame: AnalyzedFrame): Boolean {
        latestLuminance = frame.meanLuminance
        if (!isAiActive) return false
        if (_uiState.value.modelStatus !is ModelStatus.Ready) return false
        val nowMs = android.os.SystemClock.uptimeMillis()
        val targetFps = syncAdaptiveBudget(nowMs)
        return container.poseDetectorEngine.detectLiveAsync(
            bitmap = frame.bitmap,
            performanceMode = currentPrefs.performanceMode,
            nowMs = nowMs,
            fpsOverride = targetFps,
            onReleaseBitmap = frame.release
        )
    }

    fun onHorizonRollChanged(rollDeg: Float) {
        latestHorizonRollDeg = rollDeg
        if (_uiState.value.mode == CameraMode.PHOTOGRAPHER) {
            val localeTag = container.voiceCoach.effectiveLocaleTag.value
            val live = _liveState.value
            val validLandmarks = live.liveLandmarks.takeIf { live.hasValidPerson && it.size >= 33 }
            val cropRect = currentFrameCropRect(live.liveImageWidth, live.liveImageHeight)
            latestCropRect = cropRect
            val rawComp = CompositionAnalyzer.analyze(
                landmarks = validLandmarks,
                meanLuminance = latestLuminance,
                horizonRollDeg = rollDeg,
                isFrontCamera = _uiState.value.useFrontCamera,
                cropRect = cropRect,
                localeTag = localeTag
            )
            val comp = if (validLandmarks == null) {
                val hintCue = HumanPresenceValidator.noPersonHintCue(
                    lowLight = latestLuminance < 58f,
                    mode = CameraMode.PHOTOGRAPHER,
                    activeFraming = null
                )
                rawComp.copy(
                    primaryTip = CueLocalizer.format(hintCue, localeTag),
                    primaryTipCue = hintCue
                )
            } else {
                rawComp
            }
            _liveState.update { it.copy(composition = comp) }
        }
    }

    private fun onPoseDetected(detection: LivePoseDetection) {
        if (!isAiActive) return
        val state = _uiState.value
        val nowMs = System.currentTimeMillis()
        val lowLight = latestLuminance < 58f
        val expected = state.groupExpectedCount.coerceIn(2, GroupFramingEvaluator.MAX_SUPPORTED_PEOPLE)

        // Validate every detected candidate before adaptive temporal confirmation across all camera modes.
        adaptiveFpsGovernor.recordInference(detection.inferenceTimeMs, android.os.SystemClock.uptimeMillis())
        val effectiveFps = syncAdaptiveBudget(android.os.SystemClock.uptimeMillis())
        val validPoses = HumanPresenceValidator.filterValidPoses(detection.poses)
        val confirmFrames = FrameGate.confirmFramesForFps(effectiveFps)
        val confirmedPoses = humanPresenceTracker.update(validPoses, confirmFrames)

        if (confirmedPoses.isEmpty()) {
            val localeTag = container.voiceCoach.effectiveLocaleTag.value
            val hadValidPerson = _liveState.value.hasValidPerson
            if (hadValidPerson && !countdownJobRunning) {
                container.voiceCoach.stop()
            }
            poseMatcher.resetSmoothing()
            multiPersonMatcher.resetSmoothing()
            autoCaptureController.reset()
            gestureShutterDetector.reset()
            val hintCue = HumanPresenceValidator.noPersonHintCue(
                lowLight = lowLight,
                mode = state.mode,
                activeFraming = state.activePose?.framing
            )
            val noPersonMatch = PoseMatchResult(
                stage = AlignmentStage.NO_SUBJECT,
                recommendedCorrection = CueLocalizer.format(hintCue, localeTag),
                correctionCue = hintCue,
                lowLightWarning = lowLight
            )
            val coach = coachEngine.process(noPersonMatch, nowMs, localeTag = localeTag)
            val compCue = HumanPresenceValidator.noPersonHintCue(
                lowLight = lowLight,
                mode = CameraMode.PHOTOGRAPHER,
                activeFraming = null
            )
            val noPersonComp = CompositionAnalyzer.analyze(
                landmarks = null,
                meanLuminance = latestLuminance,
                horizonRollDeg = latestHorizonRollDeg,
                localeTag = localeTag
            ).copy(
                primaryTip = CueLocalizer.format(compCue, localeTag),
                primaryTipCue = compCue
            )
            val groupCue = HumanPresenceValidator.noPersonHintCue(
                lowLight = lowLight,
                mode = CameraMode.GROUP,
                activeFraming = null
            )

            _liveState.update {
                it.copy(
                    liveLandmarks = emptyList(),
                    liveAllPoses = emptyList(),
                    liveImageWidth = 0,
                    liveImageHeight = 0,
                    hasValidPerson = false,
                    lastInferenceMs = detection.inferenceTimeMs,
                    matchResult = noPersonMatch,
                    warningJointIndices = emptySet(),
                    coachInstruction = coach.instruction,
                    composition = noPersonComp,
                    multiPerson = MultiPersonResult(
                        detectedCount = 0,
                        expectedCount = expected,
                        boxes = emptyList(),
                        clippedCount = 0,
                        statusMessage = CueLocalizer.format(groupCue, localeTag),
                        statusCue = groupCue
                    ),
                    autoCaptureProgress = 0f,
                    autoCaptureArmed = false,
                    gestureHoldProgress = 0f,
                    gestureHolding = false,
                    gestureCoolingDown = false
                )
            }
            return
        }

        val primaryPose = confirmedPoses.first()

        val cropRect = AspectRatioCropper.computeNormalizedCrop(
            frameWidth = detection.imageWidth,
            frameHeight = detection.imageHeight,
            ratio = state.aspectRatio
        )
        latestCropRect = cropRect

        val localeTag = container.voiceCoach.effectiveLocaleTag.value

        // Multi-person pose scoring path (Couple & Group poses with authored reference figures)
        val activeMultiPose = state.activePose?.takeIf { it.isMultiPersonPose }
        if (activeMultiPose != null) {
            val mpEval = multiPersonMatcher.evaluate(
                confirmedPoses = confirmedPoses,
                referencePose = activeMultiPose,
                isFrontCamera = state.useFrontCamera,
                forceMirror = state.overlayTransform.mirrored,
                lowLight = lowLight,
                captureThresholdPercent = currentPrefs.autoThresholdPercent,
                imageWidth = detection.imageWidth,
                imageHeight = detection.imageHeight,
                cropRect = cropRect,
                localeTag = localeTag
            )
            val mp = mpEval.result
            latestFramingCompleteness = mpEval.framingCompleteness

            val mpMatchForCoach = PoseMatchResult(
                alignmentScore = mp.overallPercent / 100f,
                alignmentPercent = mp.overallPercent,
                stage = when {
                    mp.captureReady -> AlignmentStage.READY_TO_CAPTURE
                    mp.detectedCount < mp.expectedCount -> AlignmentStage.LOW_CONFIDENCE
                    mp.overallPercent >= 72 -> AlignmentStage.GOOD_ALIGNMENT
                    mp.overallPercent >= 52 -> AlignmentStage.ALMOST_ALIGNED
                    else -> AlignmentStage.GETTING_STARTED
                },
                recommendedCorrection = mp.statusMessage,
                correctionCue = mp.statusCue,
                captureReady = mp.captureReady,
                lowLightWarning = lowLight
            )
            val coach = coachEngine.process(mpMatchForCoach, nowMs, localeTag = localeTag)
            if (state.voiceEnabled && state.guidanceEnabled && coach.shouldSpeak && mp.detectedCount > 0) {
                val spokenCue = if (mp.captureReady) CoachCue(CueId.VOICE_POSE_READY) else mp.statusCue
                if (spokenCue != null && mp.statusMessage == CueLocalizer.format(spokenCue, localeTag)) {
                    container.voiceCoach.speakCue(spokenCue)
                } else {
                    container.voiceCoach.speak(mp.statusMessage)
                }
            }

            val saveDialogOpen = _savePoseState.value !is ImportPoseState.Idle
            val autoTick = autoCaptureController.tick(
                enabled = state.autoCaptureEnabled && !state.isCapturing && !countdownJobRunning && !saveDialogOpen && state.mode != CameraMode.GROUP,
                captureReady = mp.captureReady,
                stabilityDurationMs = (currentPrefs.autoStabilitySeconds * 1000f).toLong(),
                nowMs = nowMs
            )

            _liveState.update {
                it.copy(
                    liveLandmarks = primaryPose,
                    liveAllPoses = confirmedPoses,
                    liveImageWidth = detection.imageWidth,
                    liveImageHeight = detection.imageHeight,
                    hasValidPerson = mp.detectedCount > 0,
                    lastInferenceMs = detection.inferenceTimeMs,
                    matchResult = mpMatchForCoach,
                    warningJointIndices = emptySet(),
                    coachInstruction = mp.statusMessage,
                    multiPerson = mp,
                    autoCaptureProgress = autoTick.progress,
                    autoCaptureArmed = autoTick.isArmed,
                    gestureHoldProgress = 0f,
                    gestureHolding = false,
                    gestureCoolingDown = false
                )
            }

            if (autoTick.shouldCapture) {
                gestureShutterDetector.onCaptureTriggered(nowMs)
                viewModelScope.launch { performCapture(triggeredByAuto = true) }
            }
            return
        }

        // Experimental multi-person tracking path (Group Mode without a multi-figure pose)
        if (state.mode == CameraMode.GROUP) {
            val groupEval = GroupFramingEvaluator.evaluate(
                confirmedPoses = confirmedPoses,
                expectedPeople = expected,
                lowLight = lowLight,
                cropRect = cropRect,
                localeTag = localeTag
            )
            latestFramingCompleteness = groupEval.framingCompleteness
            _liveState.update {
                it.copy(
                    liveLandmarks = primaryPose,
                    liveAllPoses = confirmedPoses,
                    liveImageWidth = detection.imageWidth,
                    liveImageHeight = detection.imageHeight,
                    hasValidPerson = groupEval.result.detectedCount > 0,
                    lastInferenceMs = detection.inferenceTimeMs,
                    multiPerson = groupEval.result
                )
            }
            return
        }

        // Photographer Assistant mode
        if (state.mode == CameraMode.PHOTOGRAPHER) {
            val comp = CompositionAnalyzer.analyze(
                landmarks = primaryPose,
                meanLuminance = latestLuminance,
                horizonRollDeg = latestHorizonRollDeg,
                isFrontCamera = state.useFrontCamera,
                cropRect = cropRect,
                localeTag = localeTag
            )
            latestFramingCompleteness = when {
                !comp.hasSubject -> 0.4f
                comp.headCutOff && comp.feetCutOff -> 0.45f
                comp.headCutOff || comp.feetCutOff -> 0.68f
                else -> 1.0f
            }
            _liveState.update {
                it.copy(
                    liveLandmarks = primaryPose,
                    liveAllPoses = confirmedPoses,
                    liveImageWidth = detection.imageWidth,
                    liveImageHeight = detection.imageHeight,
                    hasValidPerson = comp.hasSubject,
                    lastInferenceMs = detection.inferenceTimeMs,
                    composition = comp
                )
            }
            return
        }

        // Single-person Pose Coaching / Self-Photography mode (Priority AI path)
        val ref = state.activePose
        val match = if (ref != null) {
            poseMatcher.evaluate(
                detectedRaw = primaryPose,
                referencePose = ref,
                forceMirror = state.overlayTransform.mirrored,
                lowLight = lowLight,
                captureThresholdPercent = currentPrefs.autoThresholdPercent,
                imageWidth = detection.imageWidth,
                imageHeight = detection.imageHeight
            )
        } else {
            val realConfidence = LandmarkIndices.CORE_FULL
                .map { HumanPresenceValidator.effectiveConfidence(primaryPose[it]) }
                .average()
                .toFloat()
            val pickCue = CoachCue(CueId.PICK_POSE_GUIDE)
            PoseMatchResult(
                stage = AlignmentStage.GETTING_STARTED,
                detectionConfidence = realConfidence,
                recommendedCorrection = CueLocalizer.format(pickCue, localeTag),
                correctionCue = pickCue,
                lowLightWarning = lowLight
            )
        }

        val coach = coachEngine.process(match, nowMs, localeTag = localeTag)
        if (state.voiceEnabled && state.guidanceEnabled && coach.shouldSpeak &&
            ref != null && match.stage != AlignmentStage.NO_SUBJECT
        ) {
            val spokenCue = if (match.stage == AlignmentStage.READY_TO_CAPTURE) {
                CoachCue(CueId.VOICE_POSE_READY)
            } else {
                coach.cue
            }
            if (spokenCue != null) {
                container.voiceCoach.speakCue(spokenCue)
            } else {
                container.voiceCoach.speak(coach.instruction)
            }
        }

        val saveDialogOpen = _savePoseState.value !is ImportPoseState.Idle
        val autoTick = autoCaptureController.tick(
            enabled = state.autoCaptureEnabled && ref != null && !state.isCapturing && !countdownJobRunning && !saveDialogOpen,
            captureReady = match.captureReady,
            stabilityDurationMs = (currentPrefs.autoStabilitySeconds * 1000f).toLong(),
            nowMs = nowMs
        )

        val gestureTick = gestureShutterDetector.tick(
            enabled = state.gestureShutterEnabled && state.modelStatus is ModelStatus.Ready && !saveDialogOpen,
            poseConflict = state.gestureDisabledByPose,
            isBusy = state.isCapturing || countdownJobRunning || saveDialogOpen,
            landmarks = primaryPose,
            nowMs = nowMs
        )

        latestFramingCompleteness = if (ref == null) {
            0.85f
        } else {
            (1f - match.missingLandmarks.size * 0.12f).coerceIn(0.35f, 1.0f)
        }

        val warningJoints = if (match.unmatchedJoints.isEmpty()) {
            emptySet()
        } else {
            match.unmatchedJoints.mapTo(HashSet(match.unmatchedJoints.size)) { it.landmarkIndex }
        }

        _liveState.update {
            it.copy(
                liveLandmarks = primaryPose,
                liveAllPoses = confirmedPoses,
                liveImageWidth = detection.imageWidth,
                liveImageHeight = detection.imageHeight,
                hasValidPerson = true,
                lastInferenceMs = detection.inferenceTimeMs,
                matchResult = match,
                warningJointIndices = warningJoints,
                coachInstruction = coach.instruction,
                autoCaptureProgress = autoTick.progress,
                autoCaptureArmed = autoTick.isArmed,
                gestureHoldProgress = gestureTick.progress,
                gestureHolding = gestureTick.isHolding,
                gestureCoolingDown = gestureTick.isCoolingDown
            )
        }

        if (autoTick.shouldCapture) {
            gestureShutterDetector.onCaptureTriggered(nowMs)
            viewModelScope.launch { performCapture(triggeredByAuto = true) }
        } else if (gestureTick.shouldTrigger) {
            viewModelScope.launch { triggerGestureShutter() }
        }
    }

    private fun clearLiveDetection() {
        humanPresenceTracker.reset()
        poseMatcher.resetSmoothing()
        multiPersonMatcher.resetSmoothing()
        coachEngine.reset()
        autoCaptureController.reset()
        gestureShutterDetector.reset()
        val state = _uiState.value
        val lowLight = latestLuminance < 58f
        val expected = state.activePose?.expectedPeople?.coerceAtLeast(2) ?: 2
        val hint = HumanPresenceValidator.noPersonHint(
            lowLight = lowLight,
            mode = state.mode,
            activeFraming = state.activePose?.framing
        )
        val noPersonComp = CompositionAnalyzer.analyze(
            landmarks = null,
            meanLuminance = latestLuminance,
            horizonRollDeg = latestHorizonRollDeg
        ).copy(
            primaryTip = HumanPresenceValidator.noPersonHint(
                lowLight = lowLight,
                mode = CameraMode.PHOTOGRAPHER,
                activeFraming = null
            )
        )
        _liveState.update {
            it.copy(
                liveLandmarks = emptyList(),
                liveAllPoses = emptyList(),
                liveImageWidth = 0,
                liveImageHeight = 0,
                hasValidPerson = false,
                matchResult = PoseMatchResult(
                    stage = AlignmentStage.NO_SUBJECT,
                    recommendedCorrection = hint
                ),
                warningJointIndices = emptySet(),
                coachInstruction = hint,
                composition = noPersonComp,
                multiPerson = MultiPersonResult(
                    detectedCount = 0,
                    expectedCount = expected,
                    boxes = emptyList(),
                    clippedCount = 0,
                    statusMessage = HumanPresenceValidator.noPersonHint(
                        lowLight = lowLight,
                        mode = CameraMode.GROUP,
                        activeFraming = null
                    )
                ),
                autoCaptureProgress = 0f,
                autoCaptureArmed = false,
                gestureHoldProgress = 0f,
                gestureHolding = false,
                gestureCoolingDown = false
            )
        }
    }

    fun selectPose(pose: PoseDefinition?) {
        poseMatcher.resetSmoothing()
        multiPersonMatcher.resetSmoothing()
        coachEngine.reset()
        autoCaptureController.reset()
        gestureShutterDetector.reset()
        val poseHasRaisedWrist = pose?.allFigures?.any { GestureShutterDetector.isRaisedWristPose(it) } == true
        _uiState.update { state ->
            val nextExpected = if (pose != null && pose.expectedPeople >= 2) {
                pose.expectedPeople.coerceIn(2, GroupFramingEvaluator.MAX_SUPPORTED_PEOPLE)
            } else {
                state.groupExpectedCount
            }
            state.copy(
                activePose = pose,
                groupExpectedCount = nextExpected,
                gestureDisabledByPose = poseHasRaisedWrist
            )
        }
        val neededMaxPoses = requiredMaxPoses(_uiState.value.mode, pose)
        if (isAiActive && neededMaxPoses != activeAiMaxPoses) {
            startAiPipeline(maxPoses = neededMaxPoses)
        }
        _liveState.update {
            it.copy(
                matchResult = PoseMatchResult(
                    correctionCue = CoachCue(CueId.STEP_INTO_FRAME_BEGIN)
                ),
                warningJointIndices = emptySet(),
                autoCaptureProgress = 0f,
                autoCaptureArmed = false,
                gestureHoldProgress = 0f,
                gestureHolding = false
            )
        }
        if (pose != null) {
            viewModelScope.launch { container.poseRepository.markUsed(pose.id) }
        }
    }

    fun setGroupExpectedCount(count: Int) {
        val clamped = count.coerceIn(2, GroupFramingEvaluator.MAX_SUPPORTED_PEOPLE)
        _uiState.update { it.copy(groupExpectedCount = clamped) }
    }

    fun switchCamera() {
        val nextFront = !_uiState.value.useFrontCamera
        clearLiveDetection()
        _uiState.update {
            it.copy(
                useFrontCamera = nextFront,
                cameraReady = false,
                cameraBindError = null,
                flashEnabled = if (nextFront) false else it.flashEnabled,
                exposureIndex = 0,
                exposureEvLabel = "0.0 EV"
            )
        }
    }

    fun onCameraBindStarting() {
        _uiState.update { it.copy(cameraReady = false, cameraBindError = null) }
    }

    fun onCameraBindFailed(message: String) {
        _uiState.update {
            it.copy(
                cameraReady = false,
                cameraBindError = message,
                errorBanner = message
            )
        }
    }

    fun toggleFlash() {
        if (!_uiState.value.capabilities.hasFlash || _uiState.value.useFrontCamera) return
        val next = !_uiState.value.flashEnabled
        cameraManager.setFlashMode(next)
        _uiState.update { it.copy(flashEnabled = next) }
    }

    fun cycleAspectRatio() {
        setAspectRatio(AspectRatioCropper.nextRatio(_uiState.value.aspectRatio))
    }

    fun setAspectRatio(ratio: AspectRatioOption) {
        _uiState.update { it.copy(aspectRatio = ratio) }
        latestCropRect = currentFrameCropRect()
        viewModelScope.launch {
            container.preferencesStore.update { it.copy(aspectRatio = ratio) }
        }
    }

    fun setExposureIndex(index: Int) {
        val cap = _uiState.value.capabilities
        if (!cap.supportsExposureCompensation) return
        val clamped = index.coerceIn(cap.exposureMinIndex, cap.exposureMaxIndex)
        val label = formatEvLabel(clamped, cap.exposureStepEv)
        _uiState.update { it.copy(exposureIndex = clamped, exposureEvLabel = label) }
        cameraManager.setExposureCompensation(clamped) { applied ->
            val appliedLabel = formatEvLabel(applied, cap.exposureStepEv)
            _uiState.update { it.copy(exposureIndex = applied, exposureEvLabel = appliedLabel) }
        }
    }

    fun setCapabilities(cap: CameraCapabilities) {
        val evIndex = if (cap.supportsExposureCompensation) cap.currentExposureIndex else 0
        val evLabel = if (cap.supportsExposureCompensation) formatEvLabel(evIndex, cap.exposureStepEv) else "0.0 EV"
        _uiState.update {
            it.copy(
                capabilities = cap,
                cameraReady = true,
                cameraBindError = null,
                flashEnabled = if (!cap.hasFlash) false else it.flashEnabled,
                exposureIndex = evIndex,
                exposureEvLabel = evLabel
            )
        }
        latestCropRect = currentFrameCropRect(cap.previewWidth, cap.previewHeight)
    }

    fun setMode(mode: CameraMode) {
        clearLiveDetection()
        _uiState.update { state ->
            val nextTimer = if (mode == CameraMode.SELF && state.timerSeconds == 0) {
                currentPrefs.defaultTimerSeconds.takeIf { it > 0 } ?: 5
            } else {
                state.timerSeconds
            }
            state.copy(mode = mode, timerSeconds = nextTimer, errorBanner = null)
        }
        val neededMaxPoses = requiredMaxPoses(mode, _uiState.value.activePose)
        if (isAiActive && neededMaxPoses != activeAiMaxPoses) {
            startAiPipeline(maxPoses = neededMaxPoses)
        }
    }

    fun toggleGrid() { _uiState.update { it.copy(showGrid = !it.showGrid) } }
    fun toggleGuidance() { _uiState.update { it.copy(guidanceEnabled = !it.guidanceEnabled) } }
    fun toggleVoice() {
        val next = !_uiState.value.voiceEnabled
        if (next) {
            container.voiceCoach.applyConfig(
                localeTag = currentPrefs.speechLanguageTag,
                rate = currentPrefs.speechRate,
                volume = currentPrefs.speechVolume,
                initIfNeeded = true
            )
        }
        _uiState.update { it.copy(voiceEnabled = next) }
    }
    fun toggleAutoCapture() {
        autoCaptureController.reset()
        _uiState.update { it.copy(autoCaptureEnabled = !it.autoCaptureEnabled) }
        _liveState.update { it.copy(autoCaptureProgress = 0f, autoCaptureArmed = false) }
    }
    fun toggleGestureShutter() {
        val state = _uiState.value
        if (state.gestureDisabledByPose && !state.gestureShutterEnabled) {
            _uiState.update {
                it.copy(successToast = "Hand trigger is paused for raised-wrist poses — use the timer.")
            }
            return
        }
        val next = !state.gestureShutterEnabled
        gestureShutterDetector.reset()
        _uiState.update {
            it.copy(
                gestureShutterEnabled = next,
                successToast = if (next && it.gestureDisabledByPose) {
                    "Hand trigger on (paused for this raised-wrist pose)"
                } else {
                    it.successToast
                }
            )
        }
        _liveState.update {
            it.copy(gestureHoldProgress = 0f, gestureHolding = false, gestureCoolingDown = false)
        }
        viewModelScope.launch {
            container.preferencesStore.update { it.copy(gestureShutterEnabled = next) }
        }
    }
    fun toggleBurst() { _uiState.update { it.copy(burstEnabled = !it.burstEnabled) } }
    fun setTimerSeconds(sec: Int) { _uiState.update { it.copy(timerSeconds = sec.coerceIn(0, 30)) } }

    fun cancelAutoOrTimer() {
        autoCaptureController.cancel()
        gestureShutterDetector.cancel()
        countdownJob?.cancel()
        countdownJob = null
        countdownJobRunning = false
        container.voiceCoach.stop()
        _uiState.update {
            it.copy(
                activeCountdown = null,
                countdownTotalSeconds = 0,
                countdownPurpose = CountdownPurpose.CAPTURE_PHOTO
            )
        }
        _liveState.update {
            it.copy(
                autoCaptureProgress = 0f,
                autoCaptureArmed = false,
                gestureHoldProgress = 0f,
                gestureHolding = false
            )
        }
    }

    fun updateOverlayTransform(transform: (OverlayTransform) -> OverlayTransform) {
        _uiState.update { it.copy(overlayTransform = transform(it.overlayTransform)) }
    }

    fun setOverlayStyle(style: OverlayStyle) {
        updateOverlayTransform { it.copy(style = style, visible = true) }
    }

    fun resetOverlayPosition() {
        updateOverlayTransform { it.copy(scale = 1.0f, offsetX = 0f, offsetY = 0f) }
    }

    fun triggerShutter() {
        if (_uiState.value.isCapturing || !_uiState.value.cameraReady || countdownJobRunning) return
        if (_savePoseState.value !is ImportPoseState.Idle) return
        val now = System.currentTimeMillis()
        gestureShutterDetector.onCaptureTriggered(now)
        val timer = _uiState.value.timerSeconds
        if (timer <= 0) {
            autoCaptureController.onManualCapture(now)
            viewModelScope.launch { performCapture(triggeredByAuto = false) }
        } else {
            runCountdown(timer, CountdownPurpose.CAPTURE_PHOTO)
        }
    }

    fun startSavePoseCountdown(seconds: Int = CameraPoseCapture.DEFAULT_COUNTDOWN_SHORT_SEC) {
        val state = _uiState.value
        if (state.isCapturing || countdownJobRunning) return
        if (state.modelStatus !is ModelStatus.Ready) {
            _savePoseState.value = ImportPoseState.Error(
                "Live pose detection is not ready yet. Wait for the AI model to load and try again."
            )
            return
        }
        if (_savePoseState.value !is ImportPoseState.Idle) return
        autoCaptureController.cancel()
        gestureShutterDetector.cancel()
        val safeSec = seconds.coerceIn(1, 10)
        runCountdown(safeSec, CountdownPurpose.SAVE_POSE)
    }

    fun snapshotCurrentPoseForSave() {
        val live = _liveState.value
        val state = _uiState.value
        if (!live.hasValidPerson || live.liveLandmarks.size < 33) {
            _savePoseState.value = ImportPoseState.Error(
                "No clear person detected when the timer ended. Step into view showing at least your head and shoulders clearly and try again."
            )
            return
        }
        when (
            val result = CameraPoseCapture.processSnapshot(
                rawLandmarks = live.liveLandmarks,
                imageWidth = live.liveImageWidth,
                imageHeight = live.liveImageHeight,
                isFrontCamera = state.useFrontCamera
            )
        ) {
            is PoseSnapshotResult.Valid -> {
                if (currentPrefs.captureSoundEnabled) {
                    container.voiceCoach.playShutterSound()
                }
                _savePoseState.value = ImportPoseState.Preview(
                    landmarks = result.landmarks,
                    suggestedName = "Custom Pose",
                    suggestedFraming = result.framing
                )
            }
            is PoseSnapshotResult.Invalid -> {
                _savePoseState.value = ImportPoseState.Error(result.message)
            }
        }
    }

    fun saveCapturedPose(
        name: String,
        category: PoseCategory,
        framing: PoseFraming,
        landmarks: List<PoseLandmark>
    ) {
        viewModelScope.launch {
            val pose = CameraPoseCapture.buildCustomPose(
                name = name,
                category = category,
                framing = framing,
                landmarks = landmarks
            )
            container.poseRepository.saveCustomPose(pose)
            selectPose(pose)
            _savePoseState.value = ImportPoseState.Saved
            _uiState.update { it.copy(successToast = "Saved \"${pose.name}\" to My Poses") }
        }
    }

    fun dismissSavePoseState() {
        _savePoseState.value = ImportPoseState.Idle
    }

    private fun triggerGestureShutter() {
        if (_uiState.value.isCapturing || !_uiState.value.cameraReady || countdownJobRunning) return
        if (_savePoseState.value !is ImportPoseState.Idle) return
        val timer = _uiState.value.timerSeconds.takeIf { it > 0 } ?: 3
        runCountdown(timer, CountdownPurpose.CAPTURE_PHOTO)
    }

    private fun runCountdown(timer: Int, purpose: CountdownPurpose) {
        countdownJob?.cancel()
        countdownJobRunning = true
        _uiState.update {
            it.copy(
                countdownTotalSeconds = timer,
                activeCountdown = timer,
                countdownPurpose = purpose
            )
        }
        countdownJob = viewModelScope.launch {
            val thisJob = coroutineContext[Job]
            try {
                for (sec in timer downTo 1) {
                    if (!countdownJobRunning || !isActive) return@launch
                    _uiState.update { it.copy(activeCountdown = sec) }
                    if (currentPrefs.captureSoundEnabled) {
                        container.voiceCoach.playCountdownTick(finalTick = sec == 1)
                    }
                    if (_uiState.value.voiceEnabled && sec <= 3) {
                        container.voiceCoach.speakCue(
                            CoachCue(CueId.COUNTDOWN_NUMBER, count = sec),
                            flush = true
                        )
                    }
                    delay(1000L)
                }
                if (!countdownJobRunning || !isActive) return@launch
                countdownJobRunning = false
                countdownJob = null
                _uiState.update {
                    it.copy(
                        activeCountdown = null,
                        countdownTotalSeconds = 0,
                        countdownPurpose = CountdownPurpose.CAPTURE_PHOTO
                    )
                }
                if (purpose == CountdownPurpose.SAVE_POSE) {
                    snapshotCurrentPoseForSave()
                } else {
                    val now = System.currentTimeMillis()
                    autoCaptureController.onManualCapture(now)
                    gestureShutterDetector.onCaptureTriggered(now)
                    performCapture(triggeredByAuto = false)
                }
            } finally {
                if (countdownJob === thisJob) {
                    countdownJob = null
                    countdownJobRunning = false
                }
            }
        }
    }

    private suspend fun performCapture(triggeredByAuto: Boolean) {
        if (!container.galleryRepository.hasSufficientStorage()) {
            _uiState.update {
                it.copy(
                    lowStorageWarning = true,
                    errorBanner = "Low storage — free at least 25 MB before capturing more photos."
                )
            }
            return
        }

        _uiState.update { it.copy(isCapturing = true, lowStorageWarning = false, errorBanner = null) }
        val state = _uiState.value
        val burstCount = if (state.burstEnabled && !triggeredByAuto) 3 else 1
        val burstGroupId = if (burstCount > 1) UUID.randomUUID().toString().take(8) else null

        val capturedEntries = mutableListOf<Triple<java.io.File, com.example.domain.model.BestShotMetrics, Int?>>()
        var currentFile: java.io.File? = null
        try {
            for (i in 0 until burstCount) {
                val file = container.galleryRepository.createOutputFile(
                    suffix = if (burstCount > 1) "_b${i + 1}" else ""
                )
                currentFile = file
                cameraManager.capturePhoto(file)
                currentFile = null
                // Crop before scoring so sharpness, exposure, framing, dimensions, and burst ranking match saved output.
                container.galleryRepository.cropJpegIfNeeded(
                    file = file,
                    ratio = state.aspectRatio,
                    jpegQuality = currentPrefs.imageQuality.jpegQuality
                )
                if (currentPrefs.captureSoundEnabled) {
                    container.voiceCoach.playShutterSound()
                }
                val framing = latestFramingCompleteness
                val metrics = container.galleryRepository.evaluateSavedJpeg(file, framing)
                    ?: cameraManager.latestFrameMetrics
                    ?: BestShotEvaluator.evaluate(ByteArray(0), 0, 0, framing)
                val align = state.activePose
                    ?.takeIf { _liveState.value.hasValidPerson }
                    ?.let { _liveState.value.matchResult.alignmentPercent.takeIf { p -> p > 0 } }
                capturedEntries += Triple(file, metrics, align)
                if (i < burstCount - 1) delay(280L)
            }

            val bestIdx = if (capturedEntries.size > 1) {
                BestShotEvaluator.pickBestIndex(capturedEntries.map { it.second })
            } else -1

            var lastPath: String? = null
            val savedIds = mutableListOf<Long>()
            capturedEntries.forEachIndexed { idx, (file, metrics, align) ->
                val saved = container.galleryRepository.recordCapturedPhoto(
                    file = file,
                    poseId = state.activePose?.id,
                    poseName = state.activePose?.name,
                    alignmentPercent = align,
                    sharpnessScore = metrics.sharpnessScore,
                    exposureScore = metrics.exposureScore,
                    framingScore = metrics.framingScore,
                    isBurstBest = idx == bestIdx,
                    burstGroupId = burstGroupId
                )
                savedIds += saved.id
                lastPath = saved.filePath
            }

            val linkedPhotoId = if (bestIdx in savedIds.indices) {
                savedIds[bestIdx]
            } else {
                savedIds.lastOrNull()
            }

            var toastText = if (burstCount > 1) "Saved 3-shot burst (best frame flagged)" else "Photo saved privately"
            val activeListId = _activeShotListId.value
            val capturedPose = state.activePose
            if (activeListId != null && capturedPose != null) {
                val freshList = container.shotListRepository.getShotList(activeListId)
                val targetItem = freshList?.items?.firstOrNull { it.poseId == capturedPose.id && !it.completed }
                    ?: freshList?.items?.firstOrNull { it.poseId == capturedPose.id }
                if (freshList != null && targetItem != null) {
                    container.shotListRepository.setItemCompleted(
                        itemId = targetItem.id,
                        completed = true,
                        capturedPhotoId = linkedPhotoId
                    )
                    val updatedList = container.shotListRepository.getShotList(activeListId)
                    if (updatedList != null) {
                        val nextItem = updatedList.nextPendingItem(
                            availablePoseIds = knownPosesById.keys,
                            afterItemId = targetItem.id
                        )
                        val nextPose = nextItem?.let { knownPosesById[it.poseId] }
                        toastText = if (updatedList.isComplete) {
                            "Shoot complete! (${updatedList.completedCount}/${updatedList.totalCount})"
                        } else {
                            "Checked off ${capturedPose.name} (${updatedList.completedCount}/${updatedList.totalCount})"
                        }
                        if (nextPose != null && nextPose.id != capturedPose.id) {
                            selectPose(nextPose)
                        }
                    }
                }
            }

            if (state.voiceEnabled) {
                container.voiceCoach.speakCue(CoachCue(CueId.VOICE_PHOTO_CAPTURED))
            }

            _uiState.update {
                it.copy(
                    isCapturing = false,
                    lastCapturedPath = lastPath,
                    successToast = toastText
                )
            }
        } catch (e: Throwable) {
            // Avoid leaving orphaned unindexed burst JPEGs behind on failure.
            currentFile?.let { f -> runCatching { if (f.exists()) f.delete() } }
            capturedEntries.forEach { (f, _, _) -> runCatching { if (f.exists()) f.delete() } }
            _uiState.update {
                it.copy(
                    isCapturing = false,
                    errorBanner = e.message ?: "Unable to capture photo right now."
                )
            }
        }
    }

    fun dismissError() { _uiState.update { it.copy(errorBanner = null) } }
    fun dismissToast() { _uiState.update { it.copy(successToast = null) } }
    fun setError(message: String) { _uiState.update { it.copy(errorBanner = message) } }

    override fun onCleared() {
        super.onCleared()
        stopAiPipeline()
    }
}
