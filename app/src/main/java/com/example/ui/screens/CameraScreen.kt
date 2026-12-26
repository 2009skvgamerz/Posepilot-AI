package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.AutoMode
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.example.domain.model.AppPreferences
import com.example.domain.model.CameraMode
import com.example.domain.model.ModelStatus
import com.example.domain.model.PoseDefinition
import com.example.domain.photography.HorizonTracker
import com.example.ui.components.AlignmentPill
import com.example.ui.components.PoseFigureCanvas
import com.example.ui.components.ReadinessRing
import com.example.ui.components.alignmentColor
import com.example.ui.theme.AlignmentAlmost
import com.example.ui.theme.AlignmentReady
import com.example.ui.theme.AlignmentWarning
import com.example.ui.viewmodel.CameraViewModel
import java.io.File
import kotlinx.coroutines.delay

@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    allPoses: List<PoseDefinition>,
    prefs: AppPreferences,
    preselectedPose: PoseDefinition?,
    onBack: () -> Unit,
    onOpenGallery: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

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

    LaunchedEffect(prefs, preselectedPose?.id) {
        viewModel.applyInitialPreferences(prefs, preselectedPose)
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
                        horizonTracker.start()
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
            horizonTracker.start()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            horizonTracker.stop()
            viewModel.cameraManager.release()
            viewModel.stopAiPipeline()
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
                context.startActivity(intent)
            },
            onBack = onBack
        )
        return
    }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    LaunchedEffect(state.useFrontCamera, prefs.imageQuality, hasCameraPermission) {
        if (!hasCameraPermission) return@LaunchedEffect
        viewModel.cameraManager.bind(
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            useFrontCamera = state.useFrontCamera,
            imageQuality = prefs.imageQuality,
            enableFlash = state.flashEnabled,
            onCapabilities = { viewModel.setCapabilities(it) },
            onFrameAnalyzed = { viewModel.onFrameAnalyzed(it) },
            onError = { viewModel.setError(it) }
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

        // 2. Rule of Thirds Grid Overlay
        if (state.showGrid) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val gridColor = Color.White.copy(alpha = 0.28f)
                drawLine(gridColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), 1.5f)
                drawLine(gridColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), 1.5f)
                drawLine(gridColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), 1.5f)
                drawLine(gridColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), 1.5f)
            }
        }

        // 3. Reference Pose Overlay (draggable!) — only in Pose Coach / Self / Group modes
        val activePose = state.activePose
        if (activePose != null && state.overlayTransform.visible && state.mode != CameraMode.PHOTOGRAPHER) {
            val warningJoints = remember(state.matchResult) {
                state.matchResult.unmatchedJoints.map { it.landmarkIndex }.toSet()
            }
            val matchedColor = if (state.matchResult.captureReady) AlignmentReady else MaterialTheme.colorScheme.primary
            PoseFigureCanvas(
                landmarks = activePose.landmarks,
                style = state.overlayTransform.style,
                color = matchedColor,
                secondaryColor = Color.White,
                transform = state.overlayTransform,
                warningJoints = if (state.guidanceEnabled && state.modelStatus is ModelStatus.Ready) warningJoints else emptySet(),
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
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
            )
        }

        // 4. Live Detected Skeleton (subtle translucent feedback using CoordMapper for exact front-mirror parity)
        if (state.guidanceEnabled && state.modelStatus is ModelStatus.Ready &&
            state.liveLandmarks.size >= 33 && state.liveImageWidth > 0 && state.mode != CameraMode.GROUP
        ) {
            PoseFigureCanvas(
                landmarks = state.liveLandmarks,
                style = com.example.domain.model.OverlayStyle.SKELETON,
                color = Color.White.copy(alpha = 0.55f),
                secondaryColor = AlignmentReady,
                isLiveMapped = true,
                imageWidth = state.liveImageWidth,
                imageHeight = state.liveImageHeight,
                isFrontCamera = state.useFrontCamera,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 5. Photographer Assistant HUD (Horizon Level + Subject Framing Box)
        if (state.mode == CameraMode.PHOTOGRAPHER) {
            PhotographerOverlay(metrics = state.composition)
        }

        // 6. Experimental Group Mode Bounding Boxes
        if (state.mode == CameraMode.GROUP && state.multiPerson.boxes.isNotEmpty()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                state.multiPerson.boxes.forEach { box ->
                    val left = if (state.useFrontCamera) (1f - box.right) * size.width else box.left * size.width
                    val right = if (state.useFrontCamera) (1f - box.left) * size.width else box.right * size.width
                    val top = box.top * size.height
                    val bottom = box.bottom * size.height
                    val edgeWarn = box.left < 0.03f || box.right > 0.97f || box.top < 0.03f || box.bottom > 0.97f
                    drawRect(
                        color = if (edgeWarn) AlignmentAlmost else AlignmentReady,
                        topLeft = Offset(left, top),
                        size = Size((right - left).coerceAtLeast(10f), (bottom - top).coerceAtLeast(10f)),
                        style = Stroke(width = 4f)
                    )
                }
            }
        }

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

            // Camera Mode Selector Pills
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 4.dp)
            ) {
                items(CameraMode.entries) { mode ->
                    val selected = state.mode == mode
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.55f),
                        modifier = Modifier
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

            // Status Row: Alignment / Model Unavailable / Thermal Warning
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                when {
                    state.modelStatus is ModelStatus.Unavailable -> {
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
                    }
                    state.mode == CameraMode.GROUP -> {
                        Surface(shape = RoundedCornerShape(999.dp), color = Color.Black.copy(alpha = 0.65f)) {
                            Text(
                                text = "Experimental • ${state.multiPerson.detectedCount}/${state.multiPerson.expectedCount} in frame",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                    state.mode == CameraMode.PHOTOGRAPHER -> {
                        Surface(shape = RoundedCornerShape(999.dp), color = Color.Black.copy(alpha = 0.65f)) {
                            Text(
                                text = "${if (state.composition.isHorizonLevel) "Level" else "${state.composition.horizonRollDeg}°"} • ${state.composition.brightnessStatus}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (state.composition.isHorizonLevel) AlignmentReady else AlignmentAlmost,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                    state.guidanceEnabled && state.activePose != null -> {
                        AlignmentPill(
                            stage = state.matchResult.stage,
                            percent = state.matchResult.alignmentPercent,
                            showPercent = prefs.showAlignmentPercent
                        )
                    }
                }
            }

            if (state.isThermallyThrottled) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = AlignmentAlmost.copy(alpha = 0.85f),
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(
                        text = "Cooling active — AI frame rate reduced",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.Black,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // 8. Center Countdown / Self-Photography Readiness Ring
        val countdown = state.activeCountdown
        if (countdown != null) {
            Box(
                modifier = Modifier.align(Alignment.Center),
                contentAlignment = Alignment.Center
            ) {
                ReadinessRing(
                    progress = 1f,
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 8.dp,
                    modifier = Modifier.size(164.dp)
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$countdown",
                        fontSize = 64.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "Tap to cancel",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { viewModel.cancelAutoOrTimer() }
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }
        } else if (state.autoCaptureArmed) {
            Box(
                modifier = Modifier.align(Alignment.Center),
                contentAlignment = Alignment.Center
            ) {
                ReadinessRing(
                    progress = state.autoCaptureProgress,
                    color = AlignmentReady,
                    strokeWidth = 8.dp,
                    modifier = Modifier.size(132.dp)
                )
                Text(
                    text = "Hold!",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    modifier = Modifier.clickable { viewModel.cancelAutoOrTimer() }
                )
            }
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
            // Error or Toast Feedback
            AnimatedVisibility(visible = state.errorBanner != null, enter = fadeIn(), exit = fadeOut()) {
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

            // Calm single-instruction coaching card
            if (state.guidanceEnabled) {
                val cue = when (state.mode) {
                    CameraMode.PHOTOGRAPHER -> state.composition.primaryTip
                    CameraMode.GROUP -> state.multiPerson.statusMessage
                    else -> state.coachInstruction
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

            // Secondary toggles bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                QuickCameraToggle(
                    icon = Icons.Rounded.Layers,
                    label = state.activePose?.name?.split(" ")?.firstOrNull() ?: "Pose",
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

                // Large Tactile Shutter Button
                val shutterBorder = if (state.matchResult.captureReady) AlignmentReady else Color.White
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .border(4.dp, shutterBorder, CircleShape)
                        .padding(7.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.isCapturing) MaterialTheme.colorScheme.primary
                            else Color.White
                        )
                        .clickable(enabled = !state.isCapturing) {
                            if (state.activeCountdown != null) viewModel.cancelAutoOrTimer()
                            else viewModel.triggerShutter()
                        }
                        .testTag("camera_shutter_button")
                ) {}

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
            onDismiss = { showOverlaySheet = false }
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
}

@Composable
private fun PhotographerOverlay(metrics: com.example.domain.model.CompositionMetrics) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val barHalf = size.width * 0.16f
        val levelColor = if (metrics.isHorizonLevel) AlignmentReady else AlignmentAlmost

        // Static horizontal reference ticks
        drawLine(Color.White.copy(alpha = 0.5f), Offset(cx - barHalf - 28f, cy), Offset(cx - barHalf - 6f, cy), 3f)
        drawLine(Color.White.copy(alpha = 0.5f), Offset(cx + barHalf + 6f, cy), Offset(cx + barHalf + 28f, cy), 3f)

        // Tilting horizon line driven by real device gravity/accelerometer sensor
        rotate(degrees = -metrics.horizonRollDeg, pivot = Offset(cx, cy)) {
            drawLine(levelColor, Offset(cx - barHalf, cy), Offset(cx + barHalf, cy), 5f)
        }

        // Detected subject framing box
        if (metrics.hasSubject) {
            val warn = metrics.feetCutOff || metrics.headCutOff
            val boxColor = if (warn) AlignmentAlmost else AlignmentReady.copy(alpha = 0.8f)
            drawRect(
                color = boxColor,
                topLeft = Offset(metrics.subjectLeft * size.width, metrics.subjectTop * size.height),
                size = Size(
                    ((metrics.subjectRight - metrics.subjectLeft) * size.width).coerceAtLeast(16f),
                    ((metrics.subjectBottom - metrics.subjectTop) * size.height).coerceAtLeast(16f)
                ),
                style = Stroke(width = 3f)
            )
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
private fun QuickCameraToggle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.88f)
        else Color.Black.copy(alpha = 0.55f),
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(16.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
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
