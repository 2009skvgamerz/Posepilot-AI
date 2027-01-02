package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.provider.Settings
import android.view.Display
import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.BackHand
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.GridOff
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.ai.FrameGate
import com.example.ai.ThermalLevel
import com.example.domain.camera.AspectRatioCropper
import com.example.domain.coaching.CueId
import com.example.domain.coaching.CueLocalizer
import com.example.domain.matching.CoordMapper
import com.example.domain.matching.HumanPresenceValidator
import com.example.domain.matching.PreviewScaleMode
import com.example.domain.model.AlignmentStage
import com.example.domain.model.AppPreferences
import com.example.domain.model.AspectRatioOption
import com.example.domain.model.CameraMode
import com.example.domain.model.ModelStatus
import com.example.domain.model.OverlayStyle
import com.example.domain.model.OverlayTransform
import com.example.domain.model.PerformanceMode
import com.example.domain.model.PoseDefinition
import com.example.domain.model.PoseLandmark
import com.example.domain.photography.GroupFramingEvaluator
import com.example.domain.photography.HorizonTracker
import com.example.ui.components.AlignmentPill
import com.example.ui.components.PoseFigureCanvas
import com.example.ui.components.ReadinessRing
import com.example.ui.components.alignmentColor
import com.example.ui.theme.AlignmentAlmost
import com.example.ui.theme.AlignmentReady
import com.example.ui.theme.AlignmentWarning
import com.example.ui.viewmodel.CameraViewModel
import com.example.ui.viewmodel.CountdownPurpose
import com.example.ui.viewmodel.ImportPoseState
import java.io.File
import kotlinx.coroutines.delay

@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    allPoses: List<PoseDefinition>,
    prefs: AppPreferences,
    preselectedPose: PoseDefinition?,
    onBack: () -> Unit,
    onOpenGallery: () -> Unit,
    shotListId: String? = null
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val savePoseState by viewModel.savePoseState.collectAsStateWithLifecycle()
    val activeShotList by viewModel.activeShotList.collectAsStateWithLifecycle()
    val effectiveLocaleTag by viewModel.effectiveLocaleTag.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDeniedOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) permissionDeniedOnce = true
    }

    var showOverlaySheet by remember { mutableStateOf(false) }
    var showPosePicker by remember { mutableStateOf(false) }
    var showTimerSheet by remember { mutableStateOf(false) }
    var bindAttempt by remember { mutableIntStateOf(0) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var focusTriggerId by remember { mutableIntStateOf(0) }
    var focusSucceeded by remember { mutableStateOf<Boolean?>(null) }
    var focusReticleVisible by remember { mutableStateOf(false) }
    var isDraggingEv by remember { mutableStateOf(false) }

    LaunchedEffect(focusTriggerId, isDraggingEv) {
        if (focusTriggerId > 0 && !isDraggingEv) {
            delay(2500L)
            focusReticleVisible = false
        }
    }

    LaunchedEffect(state.useFrontCamera) {
        focusReticleVisible = false
    }

    LaunchedEffect(prefs, preselectedPose?.id) {
        viewModel.applyInitialPreferences(prefs, preselectedPose)
    }

    LaunchedEffect(allPoses) {
        viewModel.updateAvailablePoses(allPoses)
    }

    LaunchedEffect(shotListId, allPoses.size) {
        if (shotListId == null || allPoses.isNotEmpty()) {
            viewModel.setActiveShotList(shotListId, allPoses)
        }
    }

    LaunchedEffect(state.successToast) {
        if (state.successToast != null) {
            delay(2200L)
            viewModel.dismissToast()
        }
    }

    // Request permission only when opening Camera Studio.
    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Lifecycle-aware AI pipeline & sensor horizon tracking.
    val horizonTracker = remember {
        HorizonTracker(context) { roll -> viewModel.onHorizonRollChanged(roll) }
    }

    DisposableEffect(lifecycleOwner, hasCameraPermission) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    val granted = ContextCompat.checkSelfPermission(
                        context, Manifest.permission.CAMERA
                    ) == PackageManager.PERMISSION_GRANTED
                    hasCameraPermission = granted
                    if (granted) {
                        viewModel.startAiPipeline()
                        if (state.mode == CameraMode.PHOTOGRAPHER) horizonTracker.start()
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    horizonTracker.stop()
                    viewModel.cameraManager.release()
                    viewModel.stopAiPipeline()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (hasCameraPermission && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.startAiPipeline()
            if (state.mode == CameraMode.PHOTOGRAPHER) horizonTracker.start()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            horizonTracker.stop()
            viewModel.cameraManager.release()
            viewModel.stopAiPipeline()
        }
    }

    // Run gravity/horizon sensor only while Photographer mode is active.
    DisposableEffect(state.mode, hasCameraPermission) {
        if (hasCameraPermission && state.mode == CameraMode.PHOTOGRAPHER) {
            horizonTracker.start()
        } else {
            horizonTracker.stop()
        }
        onDispose {
            if (state.mode != CameraMode.PHOTOGRAPHER) {
                horizonTracker.stop()
            }
        }
    }

    if (!hasCameraPermission) {
        CameraPermissionScreen(
            permanentlyDenied = permissionDeniedOnce,
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            onOpenSettings = {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
                runCatching { context.startActivity(intent) }
            },
            onBack = onBack
        )
        return
    }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            // PERFORMANCE uses SurfaceView (zero-copy overlay, lower latency/thermals).
            // CameraX automatically falls back to TextureView on unsupported legacy drivers.
            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
        }
    }

    // Keep CameraX ImageCapture / ImageAnalysis rotation synced with DisplayManager.
    DisposableEffect(context) {
        val displayManager = context.getSystemService(DisplayManager::class.java)
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                if (displayId == Display.DEFAULT_DISPLAY) {
                    val rot = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
                    viewModel.cameraManager.updateTargetRotation(rot)
                }
            }
        }
        displayManager?.registerDisplayListener(listener, null)
        onDispose {
            displayManager?.unregisterDisplayListener(listener)
        }
    }

    val useLiteAnalysis = prefs.liteAnalysisResolution || prefs.performanceMode == PerformanceMode.BATTERY_SAVER
    LaunchedEffect(state.useFrontCamera, prefs.imageQuality, useLiteAnalysis, hasCameraPermission, bindAttempt) {
        if (!hasCameraPermission) return@LaunchedEffect
        viewModel.onCameraBindStarting()
        viewModel.cameraManager.bind(
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            useFrontCamera = state.useFrontCamera,
            imageQuality = prefs.imageQuality,
            enableFlash = state.flashEnabled,
            shouldAnalyzeFrame = viewModel::shouldAnalyzeFrame,
            onCapabilities = viewModel::setCapabilities,
            onFrameAnalyzed = viewModel::onFrameAnalyzed,
            onLuminanceUpdated = viewModel::onLuminanceUpdated,
            onError = viewModel::onCameraBindFailed,
            useLiteAnalysis = useLiteAnalysis
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 1. Live CameraX Preview (STRICTLY separated from overlay layer — overlays never burned into photo)
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Aspect-ratio letterbox mask & rule-of-thirds grid aligned to FIT_CENTER frame
        AspectRatioMaskLayer(
            viewModel = viewModel,
            aspectRatio = state.aspectRatio,
            previewWidth = state.capabilities.previewWidth,
            previewHeight = state.capabilities.previewHeight,
            showGrid = state.showGrid
        )

        // 3. Reference Pose Overlay — isolated leaf collects liveState
        val activePose = state.activePose
        val overlayDraggable = activePose != null && state.overlayTransform.visible && state.mode != CameraMode.PHOTOGRAPHER
        if (overlayDraggable && activePose != null) {
            ReferencePoseOverlayLayer(
                viewModel = viewModel,
                activePose = activePose,
                transform = state.overlayTransform,
                showWarnings = state.guidanceEnabled && state.modelStatus is ModelStatus.Ready
            )
        }

        // 4. Live Detected Skeleton — single-person poses only (multi-person uses clean corner brackets + pills)
        val isMultiPose = activePose?.isMultiPersonPose == true
        if (state.guidanceEnabled && state.modelStatus is ModelStatus.Ready && state.mode != CameraMode.GROUP && !isMultiPose) {
            LiveSkeletonOverlayLayer(
                viewModel = viewModel,
                isFrontCamera = state.useFrontCamera
            )
        }

        // 5. Photographer Assistant HUD — isolated leaf collects liveState
        if (state.mode == CameraMode.PHOTOGRAPHER) {
            PhotographerOverlayLayer(
                viewModel = viewModel,
                isFrontCamera = state.useFrontCamera,
                aspectRatio = state.aspectRatio,
                previewWidth = state.capabilities.previewWidth,
                previewHeight = state.capabilities.previewHeight
            )
        }

        // 6. Multi-Person & Group Bounding Boxes + Score Pills — isolated leaf collects liveState
        if (state.mode == CameraMode.GROUP || isMultiPose) {
            GroupBoxesOverlayLayer(
                viewModel = viewModel,
                isFrontCamera = state.useFrontCamera,
                aspectRatio = state.aspectRatio,
                showScorePills = isMultiPose && state.guidanceEnabled
            )
        }

        // 6b. Unified Viewfinder Gesture Surface (tap-to-focus + drag overlay without blocking each other)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(state.cameraReady, state.useFrontCamera) {
                    detectTapGestures { offset ->
                        if (state.cameraReady) {
                            focusPoint = offset
                            focusSucceeded = null
                            focusReticleVisible = true
                            focusTriggerId++
                            viewModel.cameraManager.focusAndMeter(previewView, offset.x, offset.y) { ok ->
                                focusSucceeded = ok
                            }
                        }
                    }
                }
                .then(
                    if (overlayDraggable) {
                        Modifier.pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                viewModel.updateOverlayTransform { t ->
                                    t.copy(
                                        offsetX = (t.offsetX + dragAmount.x).coerceIn(-400f, 400f),
                                        offsetY = (t.offsetY + dragAmount.y).coerceIn(-500f, 500f)
                                    )
                                }
                            }
                        }
                    } else {
                        Modifier
                    }
                )
        )

        // 6c. Tap-to-Focus Reticle + Conditional Exposure Compensation (EV) Slider
        FocusReticleAndEvOverlay(
            focusPoint = focusPoint,
            focusTriggerId = focusTriggerId,
            focusSucceeded = focusSucceeded,
            visible = focusReticleVisible,
            capabilities = state.capabilities,
            exposureIndex = state.exposureIndex,
            exposureEvLabel = state.exposureEvLabel,
            onExposureIndexChange = viewModel::setExposureIndex,
            onDraggingChange = { isDraggingEv = it }
        )

        // 7. Top Floating Control Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                CameraTopIcon(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                    tag = "camera_back_button"
                )

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    CameraTopIcon(
                        icon = if (state.flashEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                        contentDescription = if (state.capabilities.hasFlash && !state.useFrontCamera) "Flash" else "Flash unavailable",
                        active = state.flashEnabled,
                        enabled = state.capabilities.hasFlash && !state.useFrontCamera,
                        onClick = { viewModel.toggleFlash() },
                        tag = "camera_flash_button"
                    )
                    CameraTopIcon(
                        icon = Icons.Rounded.Timer,
                        contentDescription = "Timer",
                        active = state.timerSeconds > 0,
                        onClick = { showTimerSheet = true },
                        tag = "camera_timer_button"
                    )
                    CameraTopIcon(
                        icon = if (state.showGrid) Icons.Rounded.GridOn else Icons.Rounded.GridOff,
                        contentDescription = "Grid overlay",
                        active = state.showGrid,
                        onClick = { viewModel.toggleGrid() },
                        tag = "camera_grid_button"
                    )
                    CameraTopIcon(
                        icon = if (state.voiceEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = "Voice guidance",
                        active = state.voiceEnabled,
                        onClick = { viewModel.toggleVoice() },
                        tag = "camera_voice_button"
                    )
                    CameraTopIcon(
                        icon = Icons.Rounded.Tune,
                        contentDescription = "Overlay controls",
                        onClick = { showOverlaySheet = true },
                        tag = "camera_overlay_controls_button"
                    )
                }
            }

            // Camera Mode Selector Pills + Aspect Ratio Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp)
                ) {
                    items(CameraMode.entries) { mode ->
                        val selected = state.mode == mode
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.55f),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { viewModel.setMode(mode) }
                                .testTag("camera_mode_${mode.name.lowercase()}")
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .clickable { viewModel.cycleAspectRatio() }
                        .testTag("camera_aspect_ratio_button")
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (state.aspectRatio != AspectRatioOption.RATIO_4_3) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.88f)
                        } else {
                            Color.Black.copy(alpha = 0.62f)
                        },
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
                    ) {
                        Text(
                            text = state.aspectRatio.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            // Status Row: Alignment / Model Unavailable / Thermal Warning + Gesture Halo
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CameraLiveStatusBadge(
                    viewModel = viewModel,
                    mode = state.mode,
                    modelStatus = state.modelStatus,
                    guidanceEnabled = state.guidanceEnabled,
                    hasActivePose = state.activePose != null,
                    isMultiPose = state.activePose?.isMultiPersonPose == true,
                    showAlignmentPercent = prefs.showAlignmentPercent
                )
                if (state.gestureShutterEnabled &&
                    (state.mode == CameraMode.POSE_COACH || state.mode == CameraMode.SELF) &&
                    state.modelStatus is ModelStatus.Ready
                ) {
                    GestureHoldHaloLayer(
                        viewModel = viewModel,
                        disabledByPose = state.gestureDisabledByPose
                    )
                }
            }

            activeShotList?.let { shoot ->
                ShotListProgressPill(
                    title = shoot.title,
                    completed = shoot.completedCount,
                    total = shoot.totalCount,
                    onExit = viewModel::clearActiveShotList,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }

            if (state.mode == CameraMode.GROUP && state.activePose?.isMultiPersonPose != true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.6f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "People:",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.padding(start = 6.dp, end = 2.dp)
                            )
                            (2..GroupFramingEvaluator.MAX_SUPPORTED_PEOPLE).forEach { count ->
                                val selected = state.groupExpectedCount == count
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { viewModel.setGroupExpectedCount(count) }
                                        .testTag("group_count_$count")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                    ) {
                                        Text(
                                            text = "$count",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (state.isThermallyThrottled) {
                val thermalText = if (state.thermalLevel == ThermalLevel.MODERATE) {
                    "Warm device — AI tuned to ${FrameGate.THERMAL_MODERATE_FPS_CAP} fps"
                } else {
                    "Cooling active — AI frame rate reduced"
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = AlignmentAlmost.copy(alpha = 0.85f),
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(
                        text = thermalText,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.Black,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            } else if (state.isLiteSpeedActive && state.modelStatus is ModelStatus.Ready) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.62f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .testTag("camera_lite_speed_pill")
                ) {
                    Text(
                        text = "Lite speed • ${state.effectiveTargetFps} fps",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // 8. Center Countdown / Self-Photography Readiness Ring
        val countdown = state.activeCountdown
        if (countdown != null) {
            val total = state.countdownTotalSeconds.coerceAtLeast(countdown).coerceAtLeast(1)
            val progress = countdown.toFloat() / total.toFloat()
            val ringColor = if (countdown <= 2) AlignmentReady else MaterialTheme.colorScheme.primary
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(196.dp)
                    .clip(CircleShape)
                    .clickable(onClickLabel = "Cancel countdown") { viewModel.cancelAutoOrTimer() }
                    .testTag("camera_countdown_cancel"),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.62f),
                    modifier = Modifier.size(188.dp)
                ) {}
                ReadinessRing(
                    progress = progress,
                    color = ringColor,
                    strokeWidth = 10.dp,
                    modifier = Modifier.size(184.dp)
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val isSavePoseCountdown = state.countdownPurpose == CountdownPurpose.SAVE_POSE
                    Text(
                        text = "$countdown",
                        fontSize = 68.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        lineHeight = 72.sp
                    )
                    Text(
                        text = when {
                            isSavePoseCountdown && countdown <= 2 -> CueLocalizer.format(CueId.HOLD_YOUR_POSE, effectiveLocaleTag)
                            isSavePoseCountdown -> CueLocalizer.format(CueId.SAVE_POSE_IN, effectiveLocaleTag)
                            countdown <= 2 -> CueLocalizer.format(CueId.HOLD_STEADY, effectiveLocaleTag)
                            else -> CueLocalizer.format(CueId.GET_READY, effectiveLocaleTag)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = ringColor
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = AlignmentWarning.copy(alpha = 0.9f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cancel countdown",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Cancel",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        } else {
            AutoCaptureRingLayer(
                viewModel = viewModel,
                onCancel = viewModel::cancelAutoOrTimer,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // 9. Bottom Coaching Banner + Camera Control Deck
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 14.dp, start = 16.dp, end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Camera Unavailable Recovery Card (Retry + Lens Fallback)
            AnimatedVisibility(visible = state.cameraBindError != null, enter = fadeIn(), exit = fadeOut()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = 0.86f),
                    border = BorderStroke(1.dp, AlignmentWarning.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = state.cameraBindError ?: "Camera is temporarily unavailable.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { bindAttempt++ },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("camera_retry_button")
                            ) {
                                Text("Retry")
                            }
                            if (state.capabilities.hasFrontCamera && state.capabilities.hasRearCamera) {
                                OutlinedButton(
                                    onClick = { viewModel.switchCamera() },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("camera_fallback_lens_button")
                                ) {
                                    Text("Switch Lens", color = Color.White)
                                }
                            }
                        }
                    }
                }
            }

            // Error or Toast Feedback
            AnimatedVisibility(
                visible = state.errorBanner != null && state.cameraBindError == null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AlignmentWarning.copy(alpha = 0.90f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = state.errorBanner.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                        if (state.lowStorageWarning) {
                            OutlinedButton(
                                onClick = onOpenGallery,
                                border = BorderStroke(1.dp, Color.White),
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .heightIn(min = 48.dp)
                                    .testTag("camera_low_storage_gallery_button")
                            ) {
                                Text("Gallery", color = Color.White)
                            }
                        }
                        IconButton(onClick = { viewModel.dismissError() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = Color.White)
                        }
                    }
                }
            }

            AnimatedVisibility(visible = state.successToast != null, enter = fadeIn(), exit = fadeOut()) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = AlignmentReady.copy(alpha = 0.92f)
                ) {
                    Text(
                        text = state.successToast.orEmpty(),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.Black,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                    )
                }
            }

            // Calm single-instruction coaching card — isolated leaf collects liveState
            if (state.guidanceEnabled) {
                CoachingCueBanner(
                    viewModel = viewModel,
                    mode = state.mode,
                    isMultiPose = state.activePose?.isMultiPersonPose == true
                )
            }

            // Quick Pose Carousel — scoped to active Shot List when shooting, otherwise full library
            val carouselPoses = remember(activeShotList, allPoses) {
                val shoot = activeShotList
                if (shoot == null) {
                    allPoses
                } else {
                    val byId = allPoses.associateBy { it.id }
                    shoot.items.mapNotNull { byId[it.poseId] }.distinctBy { it.id }
                }
            }
            val completedPoseIds = remember(activeShotList) {
                val shoot = activeShotList ?: return@remember emptySet()
                shoot.items.filter { it.completed }.mapTo(HashSet()) { it.poseId }
            }
            if ((state.mode == CameraMode.POSE_COACH || state.mode == CameraMode.SELF) && carouselPoses.isNotEmpty()) {
                QuickPoseCarousel(
                    poses = carouselPoses,
                    selectedPoseId = state.activePose?.id,
                    overlayStyle = state.overlayTransform.style,
                    onSelectPose = viewModel::selectPose,
                    completedPoseIds = completedPoseIds
                )
            }

            // Secondary toggles bar
            val poseShortLabel = remember(state.activePose?.id) {
                state.activePose?.name?.substringBefore(" ") ?: "Pose"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                QuickCameraToggle(
                    icon = Icons.Rounded.Layers,
                    label = poseShortLabel,
                    active = state.activePose != null,
                    onClick = { showPosePicker = true },
                    tag = "camera_pose_picker_button"
                )
                QuickCameraToggle(
                    icon = Icons.Rounded.Psychology,
                    label = "Coach",
                    active = state.guidanceEnabled,
                    onClick = { viewModel.toggleGuidance() },
                    tag = "camera_guidance_toggle"
                )
                if (state.mode == CameraMode.POSE_COACH || state.mode == CameraMode.SELF) {
                    QuickCameraToggle(
                        icon = Icons.Rounded.BackHand,
                        label = if (state.gestureDisabledByPose) "Hand Off" else "Hand",
                        active = state.gestureShutterEnabled && !state.gestureDisabledByPose,
                        muted = state.gestureDisabledByPose,
                        onClick = { viewModel.toggleGestureShutter() },
                        tag = "camera_gesture_toggle"
                    )
                }
                QuickCameraToggle(
                    icon = Icons.Rounded.AutoMode,
                    label = "Auto",
                    active = state.autoCaptureEnabled,
                    onClick = { viewModel.toggleAutoCapture() },
                    tag = "camera_auto_capture_toggle"
                )
                QuickCameraToggle(
                    icon = Icons.Rounded.BurstMode,
                    label = if (state.burstEnabled) "Burst 3x" else "Single",
                    active = state.burstEnabled,
                    onClick = { viewModel.toggleBurst() },
                    tag = "camera_burst_toggle"
                )
            }

            // Primary Shutter Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                // Gallery Thumbnail Shortcut
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black.copy(alpha = 0.6f),
                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .size(54.dp)
                        .clickable(onClick = onOpenGallery)
                        .testTag("camera_gallery_button")
                ) {
                    val last = state.lastCapturedPath
                    if (last != null && File(last).exists()) {
                        AsyncImage(
                            model = File(last),
                            contentDescription = "Open gallery",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Outlined.PhotoLibrary,
                                contentDescription = "Open gallery",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Large Tactile Shutter Button — isolated leaf collects liveState only for ready border
                ShutterButtonWithLiveBorder(
                    viewModel = viewModel,
                    isCapturing = state.isCapturing,
                    isCameraReady = state.cameraReady,
                    hasActiveCountdown = state.activeCountdown != null,
                    onCancel = viewModel::cancelAutoOrTimer,
                    onTrigger = viewModel::triggerShutter
                )

                // Front / Rear Switch
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.6f),
                    modifier = Modifier
                        .size(54.dp)
                        .clickable(
                            enabled = state.capabilities.hasFrontCamera && state.capabilities.hasRearCamera
                        ) { viewModel.switchCamera() }
                        .testTag("camera_switch_lens_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Cameraswitch,
                            contentDescription = "Switch front or rear camera",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }

    if (showOverlaySheet) {
        OverlayControlsSheet(
            transform = state.overlayTransform,
            onUpdate = viewModel::updateOverlayTransform,
            onReset = viewModel::resetOverlayPosition,
            onDismiss = { showOverlaySheet = false },
            canSavePose = state.modelStatus is ModelStatus.Ready &&
                !state.isCapturing &&
                state.activeCountdown == null &&
                savePoseState is ImportPoseState.Idle,
            onStartSavePoseCountdown = { seconds ->
                showOverlaySheet = false
                viewModel.startSavePoseCountdown(seconds)
            }
        )
    }
    if (showPosePicker) {
        PosePickerSheet(
            poses = allPoses,
            selectedPoseId = state.activePose?.id,
            overlayStyle = state.overlayTransform.style,
            onSelect = { pose ->
                viewModel.selectPose(pose)
                showPosePicker = false
            },
            onDismiss = { showPosePicker = false }
        )
    }
    if (showTimerSheet) {
        TimerPickerSheet(
            selectedSeconds = state.timerSeconds,
            onSelect = { sec ->
                viewModel.setTimerSeconds(sec)
                showTimerSheet = false
            },
            onDismiss = { showTimerSheet = false }
        )
    }
    if (savePoseState !is ImportPoseState.Idle) {
        CustomPoseImportDialog(
            state = savePoseState,
            onSave = viewModel::saveCapturedPose,
            onDismiss = viewModel::dismissSavePoseState,
            errorTitle = "Could Not Save Pose",
            savedBody = "Your live pose guide is saved to My Custom Poses and selected on the camera.",
            privacyNote = "Captured offline from your live camera preview. No photo is saved or uploaded."
        )
    }
}

@Composable
private fun AspectRatioMaskLayer(
    viewModel: CameraViewModel,
    aspectRatio: AspectRatioOption,
    previewWidth: Int,
    previewHeight: Int,
    showGrid: Boolean
) {
    val live by viewModel.liveState.collectAsStateWithLifecycle()
    val imgW = if (previewWidth > 0) previewWidth else live.liveImageWidth
    val imgH = if (previewHeight > 0) previewHeight else live.liveImageHeight
    AspectRatioMaskAndGridOverlay(
        aspectRatio = aspectRatio,
        imageWidth = imgW,
        imageHeight = imgH,
        showGrid = showGrid
    )
}

@Composable
private fun ReferencePoseOverlayLayer(
    viewModel: CameraViewModel,
    activePose: PoseDefinition,
    transform: OverlayTransform,
    showWarnings: Boolean
) {
    val live by viewModel.liveState.collectAsStateWithLifecycle()
    val isReady = if (activePose.isMultiPersonPose) live.multiPerson.captureReady else live.matchResult.captureReady
    val matchedColor = if (isReady) AlignmentReady else MaterialTheme.colorScheme.primary
    PoseFigureCanvas(
        landmarks = activePose.landmarks,
        extraFigures = activePose.extraFigures,
        style = transform.style,
        color = matchedColor,
        secondaryColor = Color.White,
        transform = transform,
        warningJoints = if (showWarnings && !activePose.isMultiPersonPose) live.warningJointIndices else emptySet(),
        modifier = Modifier.fillMaxSize()
    )
}

@Composable
private fun LiveSkeletonOverlayLayer(
    viewModel: CameraViewModel,
    isFrontCamera: Boolean
) {
    val live by viewModel.liveState.collectAsStateWithLifecycle()
    if (live.hasValidPerson && live.liveLandmarks.size >= 33 && live.liveImageWidth > 0) {
        PoseFigureCanvas(
            landmarks = live.liveLandmarks,
            style = OverlayStyle.SKELETON,
            color = Color.White.copy(alpha = 0.55f),
            secondaryColor = AlignmentReady,
            isLiveMapped = true,
            imageWidth = live.liveImageWidth,
            imageHeight = live.liveImageHeight,
            isFrontCamera = isFrontCamera,
            minVisibility = HumanPresenceValidator.DEFAULT_MIN_CONFIDENCE,
            scaleMode = PreviewScaleMode.FIT_CENTER,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun PhotographerOverlayLayer(
    viewModel: CameraViewModel,
    isFrontCamera: Boolean,
    aspectRatio: AspectRatioOption,
    previewWidth: Int,
    previewHeight: Int
) {
    val live by viewModel.liveState.collectAsStateWithLifecycle()
    PhotographerOverlay(
        metrics = live.composition,
        showSubjectBox = live.hasValidPerson && live.composition.hasSubject && live.liveImageWidth > 0,
        imageWidth = if (live.liveImageWidth > 0) live.liveImageWidth else previewWidth,
        imageHeight = if (live.liveImageHeight > 0) live.liveImageHeight else previewHeight,
        isFrontCamera = isFrontCamera,
        aspectRatio = aspectRatio
    )
}

@Composable
private fun GroupBoxesOverlayLayer(
    viewModel: CameraViewModel,
    isFrontCamera: Boolean,
    aspectRatio: AspectRatioOption,
    showScorePills: Boolean = false
) {
    val live by viewModel.liveState.collectAsStateWithLifecycle()
    val mp = live.multiPerson
    val boxes = mp.boxes
    if (!live.hasValidPerson || boxes.isEmpty() || live.liveImageWidth <= 0) return
    val imgW = live.liveImageWidth
    val imgH = live.liveImageHeight
    val cropRect = AspectRatioCropper.computeNormalizedCrop(imgW, imgH, aspectRatio)
    val matchBySlot = mp.personMatches.associateBy { it.slotIndex }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val viewW = constraints.maxWidth.toFloat()
        val viewH = constraints.maxHeight.toFloat()

        Canvas(modifier = Modifier.fillMaxSize()) {
            boxes.forEachIndexed { idx, box ->
                val p1 = CoordMapper.mapLandmarkToView(
                    PoseLandmark(box.left, box.top), imgW, imgH, size.width, size.height, isFrontCamera, PreviewScaleMode.FIT_CENTER
                )
                val p2 = CoordMapper.mapLandmarkToView(
                    PoseLandmark(box.right, box.bottom), imgW, imgH, size.width, size.height, isFrontCamera, PreviewScaleMode.FIT_CENTER
                )
                val left = minOf(p1.x, p2.x)
                val right = maxOf(p1.x, p2.x)
                val top = minOf(p1.y, p2.y)
                val bottom = maxOf(p1.y, p2.y)
                val entry = matchBySlot[idx]
                val edgeWarn = entry?.isClipped ?: GroupFramingEvaluator.isClipped(box, cropRect)
                val boxColor = when {
                    edgeWarn -> AlignmentWarning
                    entry != null && entry.captureReady -> AlignmentReady
                    entry != null -> AlignmentAlmost
                    else -> AlignmentReady
                }
                val width = (right - left).coerceAtLeast(16f)
                val height = (bottom - top).coerceAtLeast(16f)
                drawRect(
                    color = boxColor.copy(alpha = 0.40f),
                    topLeft = Offset(left, top),
                    size = Size(width, height),
                    style = Stroke(width = 2.5f)
                )
                val corner = minOf(26f, width * 0.25f, height * 0.15f)
                val stroke = 5.5f
                drawLine(boxColor, Offset(left, top), Offset(left + corner, top), stroke)
                drawLine(boxColor, Offset(left, top), Offset(left, top + corner), stroke)
                drawLine(boxColor, Offset(right - corner, top), Offset(right, top), stroke)
                drawLine(boxColor, Offset(right, top), Offset(right, top + corner), stroke)
                drawLine(boxColor, Offset(left, bottom), Offset(left + corner, bottom), stroke)
                drawLine(boxColor, Offset(left, bottom - corner), Offset(left, bottom), stroke)
                drawLine(boxColor, Offset(right - corner, bottom), Offset(right, bottom), stroke)
                drawLine(boxColor, Offset(right, bottom - corner), Offset(right, bottom), stroke)
            }
        }

        if (showScorePills && viewW > 0f && viewH > 0f) {
            mp.personMatches.forEach { entry ->
                val p1 = CoordMapper.mapLandmarkToView(
                    PoseLandmark(entry.box.left, entry.box.top), imgW, imgH, viewW, viewH, isFrontCamera, PreviewScaleMode.FIT_CENTER
                )
                val p2 = CoordMapper.mapLandmarkToView(
                    PoseLandmark(entry.box.right, entry.box.bottom), imgW, imgH, viewW, viewH, isFrontCamera, PreviewScaleMode.FIT_CENTER
                )
                val boxLeft = minOf(p1.x, p2.x)
                val boxTop = minOf(p1.y, p2.y)
                val pillColor = when {
                    entry.isClipped -> AlignmentWarning
                    entry.captureReady -> AlignmentReady
                    else -> AlignmentAlmost
                }
                val xPx = boxLeft.roundToInt().coerceIn(8, (viewW.roundToInt() - 120).coerceAtLeast(8))
                val yPx = (boxTop.roundToInt() - 42).coerceAtLeast(16)
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, pillColor.copy(alpha = 0.85f)),
                    modifier = Modifier
                        .offset { IntOffset(xPx, yPx) }
                        .testTag("person_score_pill_${entry.slotIndex + 1}")
                ) {
                    Text(
                        text = "P${entry.slotIndex + 1} ${entry.alignmentPercent}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = pillColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraLiveStatusBadge(
    viewModel: CameraViewModel,
    mode: CameraMode,
    modelStatus: ModelStatus,
    guidanceEnabled: Boolean,
    hasActivePose: Boolean,
    isMultiPose: Boolean,
    showAlignmentPercent: Boolean
) {
    if (modelStatus is ModelStatus.Unavailable) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = AlignmentWarning.copy(alpha = 0.85f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                Text(
                    text = "Live AI unavailable — manual mode active",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
        }
        return
    }

    val live by viewModel.liveState.collectAsStateWithLifecycle()
    when {
        isMultiPose -> {
            val mp = live.multiPerson
            val badgeColor = when {
                mp.captureReady -> AlignmentReady
                mp.detectedCount < mp.expectedCount -> AlignmentAlmost
                else -> Color.White
            }
            val label = when {
                !live.hasValidPerson -> "0/${mp.expectedCount} in frame"
                mp.detectedCount < mp.expectedCount -> "${mp.detectedCount}/${mp.expectedCount} in frame"
                showAlignmentPercent -> "${mp.detectedCount}/${mp.expectedCount} • ${mp.overallPercent}%"
                else -> if (mp.captureReady) "Ready to Capture" else "${mp.detectedCount}/${mp.expectedCount} aligned"
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.68f),
                border = BorderStroke(1.dp, badgeColor.copy(alpha = if (mp.captureReady) 0.9f else 0.35f))
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }
        mode == CameraMode.GROUP -> {
            Surface(shape = RoundedCornerShape(999.dp), color = Color.Black.copy(alpha = 0.65f)) {
                Text(
                    text = if (live.hasValidPerson) {
                        "Experimental • ${live.multiPerson.detectedCount}/${live.multiPerson.expectedCount} in frame"
                    } else {
                        "Experimental • ${HumanPresenceValidator.NO_PERSON_MESSAGE}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }
        mode == CameraMode.PHOTOGRAPHER -> {
            Surface(shape = RoundedCornerShape(999.dp), color = Color.Black.copy(alpha = 0.65f)) {
                Text(
                    text = if (live.hasValidPerson) {
                        "${if (live.composition.isHorizonLevel) "Level" else "${live.composition.horizonRollDeg}°"} • ${live.composition.brightnessStatus}"
                    } else {
                        "${HumanPresenceValidator.NO_PERSON_MESSAGE} • ${if (live.composition.isHorizonLevel) "Level" else "${live.composition.horizonRollDeg}°"}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (live.hasValidPerson && live.composition.isHorizonLevel) AlignmentReady else AlignmentAlmost,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }
        guidanceEnabled && !live.hasValidPerson -> {
            AlignmentPill(
                stage = AlignmentStage.NO_SUBJECT,
                percent = 0,
                showPercent = false
            )
        }
        guidanceEnabled && hasActivePose -> {
            AlignmentPill(
                stage = live.matchResult.stage,
                percent = live.matchResult.alignmentPercent,
                showPercent = showAlignmentPercent
            )
        }
    }
}

@Composable
private fun AutoCaptureRingLayer(
    viewModel: CameraViewModel,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val live by viewModel.liveState.collectAsStateWithLifecycle()
    if (!live.hasValidPerson || !live.autoCaptureArmed) return
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        ReadinessRing(
            progress = live.autoCaptureProgress,
            color = AlignmentReady,
            strokeWidth = 8.dp,
            modifier = Modifier.size(132.dp)
        )
        Text(
            text = "Hold!",
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White,
            modifier = Modifier.clickable(onClick = onCancel)
        )
    }
}

@Composable
private fun CoachingCueBanner(
    viewModel: CameraViewModel,
    mode: CameraMode,
    isMultiPose: Boolean = false
) {
    val live by viewModel.liveState.collectAsStateWithLifecycle()
    val cue = when {
        isMultiPose -> live.multiPerson.statusMessage
        mode == CameraMode.PHOTOGRAPHER -> live.composition.primaryTip
        mode == CameraMode.GROUP -> live.multiPerson.statusMessage
        else -> live.coachInstruction
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.Black.copy(alpha = 0.68f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = cue,
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun ShutterButtonWithLiveBorder(
    viewModel: CameraViewModel,
    isCapturing: Boolean,
    isCameraReady: Boolean,
    hasActiveCountdown: Boolean,
    onCancel: () -> Unit,
    onTrigger: () -> Unit
) {
    val live by viewModel.liveState.collectAsStateWithLifecycle()
    val enabled = hasActiveCountdown || (!isCapturing && isCameraReady)
    val shutterBorder = when {
        hasActiveCountdown -> AlignmentWarning
        !isCameraReady -> Color.White.copy(alpha = 0.4f)
        live.hasValidPerson && live.matchResult.captureReady -> AlignmentReady
        else -> Color.White
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(80.dp)
            .clip(CircleShape)
            .border(4.dp, shutterBorder, CircleShape)
            .padding(7.dp)
            .clip(CircleShape)
            .background(
                when {
                    hasActiveCountdown -> AlignmentWarning
                    isCapturing -> MaterialTheme.colorScheme.primary
                    !isCameraReady -> Color.White.copy(alpha = 0.35f)
                    else -> Color.White
                }
            )
            .clickable(
                enabled = enabled,
                onClickLabel = if (hasActiveCountdown) "Cancel countdown" else "Capture photo"
            ) {
                if (hasActiveCountdown) onCancel()
                else onTrigger()
            }
            .testTag("camera_shutter_button")
    ) {
        if (hasActiveCountdown) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Cancel countdown",
                tint = Color.White,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

@Composable
private fun PhotographerOverlay(
    metrics: com.example.domain.model.CompositionMetrics,
    showSubjectBox: Boolean,
    imageWidth: Int,
    imageHeight: Int,
    isFrontCamera: Boolean,
    aspectRatio: AspectRatioOption
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val (cropPx, _) = computeFitCenterCropBounds(
            viewWidth = size.width,
            viewHeight = size.height,
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            aspectRatio = aspectRatio
        )
        val cx = cropPx.center.x
        val cy = cropPx.center.y
        val barHalf = cropPx.width * 0.16f
        val levelColor = if (metrics.isHorizonLevel) AlignmentReady else AlignmentAlmost

        // Static horizontal reference ticks and center bubble dot when level
        drawLine(Color.White.copy(alpha = 0.55f), Offset(cx - barHalf - 28f, cy), Offset(cx - barHalf - 6f, cy), 3f)
        drawLine(Color.White.copy(alpha = 0.55f), Offset(cx + barHalf + 6f, cy), Offset(cx + barHalf + 28f, cy), 3f)
        if (metrics.isHorizonLevel) {
            drawCircle(levelColor, radius = 6f, center = Offset(cx, cy))
        }

        // Tilting horizon line driven by real device gravity/accelerometer sensor
        rotate(degrees = -metrics.horizonRollDeg, pivot = Offset(cx, cy)) {
            drawLine(levelColor, Offset(cx - barHalf, cy), Offset(cx + barHalf, cy), 5f)
        }

        // Detected subject framing box mapped through CoordMapper for exact FIT_CENTER parity
        if (showSubjectBox) {
            val p1 = CoordMapper.mapLandmarkToView(
                PoseLandmark(metrics.subjectLeft, metrics.subjectTop),
                imageWidth, imageHeight, size.width, size.height, isFrontCamera, PreviewScaleMode.FIT_CENTER
            )
            val p2 = CoordMapper.mapLandmarkToView(
                PoseLandmark(metrics.subjectRight, metrics.subjectBottom),
                imageWidth, imageHeight, size.width, size.height, isFrontCamera, PreviewScaleMode.FIT_CENTER
            )
            val left = minOf(p1.x, p2.x).coerceIn(0f, size.width)
            val right = maxOf(p1.x, p2.x).coerceIn(0f, size.width)
            val top = minOf(p1.y, p2.y).coerceIn(0f, size.height)
            val bottom = maxOf(p1.y, p2.y).coerceIn(0f, size.height)
            val width = (right - left).coerceAtLeast(16f)
            val height = (bottom - top).coerceAtLeast(16f)
            val warn = metrics.feetCutOff || metrics.headCutOff
            val boxColor = if (warn) AlignmentAlmost else AlignmentReady.copy(alpha = 0.85f)
            drawRect(
                color = boxColor.copy(alpha = 0.45f),
                topLeft = Offset(left, top),
                size = Size(width, height),
                style = Stroke(width = 2.5f)
            )
            // Crisp corner brackets
            val corner = minOf(28f, width * 0.25f, height * 0.15f)
            val stroke = 5f
            drawLine(boxColor, Offset(left, top), Offset(left + corner, top), stroke)
            drawLine(boxColor, Offset(left, top), Offset(left, top + corner), stroke)
            drawLine(boxColor, Offset(right - corner, top), Offset(right, top), stroke)
            drawLine(boxColor, Offset(right, top), Offset(right, top + corner), stroke)
            drawLine(boxColor, Offset(left, bottom), Offset(left + corner, bottom), stroke)
            drawLine(boxColor, Offset(left, bottom - corner), Offset(left, bottom), stroke)
            drawLine(boxColor, Offset(right - corner, bottom), Offset(right, bottom), stroke)
            drawLine(boxColor, Offset(right, bottom - corner), Offset(right, bottom), stroke)

            // Edge warning accents aligned to the active crop boundary
            if (metrics.headCutOff) {
                val warnY = (cropPx.top + 6f).coerceIn(6f, size.height - 6f)
                drawLine(AlignmentWarning, Offset(maxOf(left, cropPx.left), warnY), Offset(minOf(right, cropPx.right), warnY), 8f)
            }
            if (metrics.feetCutOff) {
                val warnY = (cropPx.bottom - 6f).coerceIn(6f, size.height - 6f)
                drawLine(AlignmentWarning, Offset(maxOf(left, cropPx.left), warnY), Offset(minOf(right, cropPx.right), warnY), 8f)
            }
        }
    }
}

@Composable
private fun CameraTopIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
    tag: String
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.testTag(tag)
    ) {
        Surface(
            shape = CircleShape,
            color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.88f)
            else Color.Black.copy(alpha = 0.46f),
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (enabled) Color.White else Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun GestureHoldHaloLayer(
    viewModel: CameraViewModel,
    disabledByPose: Boolean
) {
    val live by viewModel.liveState.collectAsStateWithLifecycle()
    GestureHoldHalo(
        progress = if (disabledByPose) 0f else live.gestureHoldProgress,
        isHolding = !disabledByPose && live.gestureHolding,
        isCoolingDown = !disabledByPose && live.gestureCoolingDown,
        disabledByPose = disabledByPose
    )
}

@Composable
private fun QuickCameraToggle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    muted: Boolean = false,
    onClick: () -> Unit,
    tag: String
) {
    val contentTint = if (muted) Color.White.copy(alpha = 0.45f) else Color.White
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = when {
            muted -> Color.Black.copy(alpha = 0.42f)
            active -> MaterialTheme.colorScheme.primary.copy(alpha = 0.88f)
            else -> Color.Black.copy(alpha = 0.55f)
        },
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = label, tint = contentTint, modifier = Modifier.size(16.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentTint,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CameraPermissionScreen(
    permanentlyDenied: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onBack: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.VideocamOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            Text(
                text = stringResource(R.string.camera_permission_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.camera_permission_body),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = if (permanentlyDenied) onOpenSettings else onRequestPermission,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    stringResource(
                        if (permanentlyDenied) R.string.camera_permission_settings
                        else R.string.camera_permission_grant
                    )
                )
            }
            OutlinedButton(
                onClick = onBack,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Return Home")
            }
        }
    }
}
