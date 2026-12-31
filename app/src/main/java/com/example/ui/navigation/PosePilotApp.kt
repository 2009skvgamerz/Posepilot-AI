package com.example.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.camera.CameraManager
import com.example.core.AppContainer
import com.example.ui.screens.CameraScreen
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PoseDetailScreen
import com.example.ui.screens.PoseLibraryScreen
import com.example.ui.screens.PoseTutorialScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ShotListsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.viewmodel.AppViewModel
import com.example.ui.viewmodel.CameraViewModel
import com.example.ui.viewmodel.GalleryViewModel
import com.example.ui.viewmodel.LibraryViewModel
import com.example.ui.viewmodel.SettingsViewModel
import com.example.ui.viewmodel.ShotListViewModel

object Routes {
    const val HOME = "home"
    const val LIBRARY = "library"
    const val CAMERA = "camera"
    const val CAMERA_WITH_POSE = "camera?poseId={poseId}&shotListId={shotListId}"
    const val GALLERY = "gallery"
    const val SETTINGS = "settings"
    const val SHOT_LISTS = "shot_lists"
    const val POSE_DETAIL = "pose_detail/{poseId}"
    const val POSE_TUTORIAL = "pose_tutorial/{poseId}"

    fun cameraRoute(poseId: String? = null, shotListId: String? = null): String {
        val params = buildList {
            if (poseId != null) add("poseId=$poseId")
            if (shotListId != null) add("shotListId=$shotListId")
        }
        return if (params.isEmpty()) CAMERA else "$CAMERA?${params.joinToString("&")}"
    }

    fun detailRoute(poseId: String) = "pose_detail/$poseId"
    fun tutorialRoute(poseId: String) = "pose_tutorial/$poseId"
}

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val isCamera: Boolean = false
)

@Composable
fun PosePilotApp(
    container: AppContainer,
    appViewModel: AppViewModel
) {
    val context = LocalContext.current
    val prefs by appViewModel.preferences.collectAsStateWithLifecycle()
    val allPoses by appViewModel.allPoses.collectAsStateWithLifecycle()
    val recommended by appViewModel.recommendedPoses.collectAsStateWithLifecycle()
    val selectedEnv by appViewModel.selectedEnvironment.collectAsStateWithLifecycle()
    val modelStatus by appViewModel.modelStatus.collectAsStateWithLifecycle()

    val libraryViewModel = remember { LibraryViewModel(container) }
    val galleryViewModel = remember { GalleryViewModel(container) }
    val shotListViewModel = remember { ShotListViewModel(container) }
    val settingsViewModel = remember { SettingsViewModel(container) }
    val cameraManager = remember { CameraManager(context) }
    val cameraViewModel = remember { CameraViewModel(container, cameraManager) }

    var showSplash by remember { mutableStateOf(true) }

    if (showSplash) {
        SplashScreen(onFinished = { showSplash = false })
        return
    }

    if (!prefs.onboardingCompleted) {
        OnboardingScreen(onComplete = { appViewModel.completeOnboarding() })
        return
    }

    val navController = rememberNavController()
    val navBackStack by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStack?.destination?.route ?: Routes.HOME

    val isFullScreenCamera = currentRoute.startsWith(Routes.CAMERA)
    val showChrome = !isFullScreenCamera &&
        currentRoute != Routes.SHOT_LISTS &&
        !currentRoute.startsWith("pose_detail/") &&
        !currentRoute.startsWith("pose_tutorial/")

    val tabs = remember {
        listOf(
            NavTab(Routes.HOME, R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home),
            NavTab(Routes.LIBRARY, R.string.nav_library, Icons.Rounded.Style, Icons.Outlined.Style),
            NavTab(Routes.CAMERA, R.string.nav_camera, Icons.Rounded.CameraAlt, Icons.Rounded.CameraAlt, isCamera = true),
            NavTab(Routes.GALLERY, R.string.nav_gallery, Icons.Rounded.PhotoLibrary, Icons.Outlined.PhotoLibrary),
            NavTab(Routes.SETTINGS, R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings)
        )
    }

    val navigateTab: (String) -> Unit = { target ->
        if (target == Routes.CAMERA) {
            navController.navigate(Routes.cameraRoute()) { launchSingleTop = true }
        } else {
            navController.navigate(target) {
                popUpTo(Routes.HOME) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (showChrome && !useRail) {
                    PosePilotBottomBar(
                        tabs = tabs,
                        currentRoute = currentRoute,
                        onSelectTab = navigateTab
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showChrome && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    if (tab.isCamera) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(tab.selectedIcon, contentDescription = stringResource(tab.labelRes), tint = Color.White)
                                            }
                                        }
                                    } else {
                                        Icon(
                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(tab.labelRes)) }
                            )
                        }
                    }
                }

                val contentModifier = if (isFullScreenCamera) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                }

                Box(modifier = contentModifier) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.HOME
                    ) {
                        composable(Routes.HOME) {
                            val shotLists by shotListViewModel.shotLists.collectAsStateWithLifecycle()
                            HomeScreen(
                                allPoses = allPoses,
                                recommendedPoses = recommended,
                                selectedEnvironment = selectedEnv,
                                overlayStyle = prefs.overlayStyle,
                                modelStatus = modelStatus,
                                onSelectEnvironment = appViewModel::selectEnvironment,
                                onOpenCamera = { navigateTab(Routes.CAMERA) },
                                onOpenSettings = { navigateTab(Routes.SETTINGS) },
                                onOpenPoseDetail = { id -> navController.navigate(Routes.detailRoute(id)) },
                                onOpenCategory = { cat ->
                                    libraryViewModel.setCategory(cat)
                                    navigateTab(Routes.LIBRARY)
                                },
                                onOpenFavourites = {
                                    libraryViewModel.applyQuickFilter(favs = true)
                                    navigateTab(Routes.LIBRARY)
                                },
                                onOpenRecent = {
                                    libraryViewModel.applyQuickFilter(recent = true)
                                    navigateTab(Routes.LIBRARY)
                                },
                                onOpenCustom = {
                                    libraryViewModel.applyQuickFilter(custom = true)
                                    navigateTab(Routes.LIBRARY)
                                },
                                onOpenGallery = { navigateTab(Routes.GALLERY) },
                                shotListCount = shotLists.size,
                                onOpenShotLists = {
                                    shotListViewModel.openShotList(null)
                                    navController.navigate(Routes.SHOT_LISTS) { launchSingleTop = true }
                                }
                            )
                        }

                        composable(Routes.LIBRARY) {
                            val filtered by libraryViewModel.filteredPoses.collectAsStateWithLifecycle()
                            val filters by libraryViewModel.filters.collectAsStateWithLifecycle()
                            val importState by libraryViewModel.importState.collectAsStateWithLifecycle()

                            PoseLibraryScreen(
                                poses = filtered,
                                filters = filters,
                                overlayStyle = prefs.overlayStyle,
                                importState = importState,
                                onQueryChange = libraryViewModel::updateQuery,
                                onCategoryChange = libraryViewModel::setCategory,
                                onDifficultyChange = libraryViewModel::setDifficulty,
                                onEnvironmentChange = libraryViewModel::setEnvironment,
                                onPostureChange = libraryViewModel::setPosture,
                                onFramingChange = libraryViewModel::setFraming,
                                onSettingChange = libraryViewModel::setSetting,
                                onClearFilters = libraryViewModel::clearFilters,
                                onToggleFavourite = appViewModel::toggleFavourite,
                                onOpenDetail = { id -> navController.navigate(Routes.detailRoute(id)) },
                                onImportUri = libraryViewModel::importReferencePhoto,
                                onSaveImportedPose = libraryViewModel::saveImportedPose,
                                onDismissImport = libraryViewModel::resetImportState,
                                onOpenShotLists = {
                                    shotListViewModel.openShotList(null)
                                    navController.navigate(Routes.SHOT_LISTS) { launchSingleTop = true }
                                }
                            )
                        }

                        composable(Routes.SHOT_LISTS) {
                            val shotLists by shotListViewModel.shotLists.collectAsStateWithLifecycle()
                            val selectedListId by shotListViewModel.selectedListId.collectAsStateWithLifecycle()
                            val statusMsg by shotListViewModel.statusMessage.collectAsStateWithLifecycle()
                            val photos by galleryViewModel.photos.collectAsStateWithLifecycle()
                            val existingPhotoIds = remember(photos) { photos.mapTo(HashSet(photos.size)) { it.id } }

                            ShotListsScreen(
                                shotLists = shotLists,
                                selectedListId = selectedListId,
                                allPoses = allPoses,
                                existingPhotoIds = existingPhotoIds,
                                overlayStyle = prefs.overlayStyle,
                                statusMessage = statusMsg,
                                onBack = { navController.popBackStack() },
                                onOpenShotList = shotListViewModel::openShotList,
                                onCreateShotList = { title, env ->
                                    shotListViewModel.createShotList(title, env, openAfterCreate = true)
                                },
                                onRenameShotList = shotListViewModel::renameShotList,
                                onDeleteShotList = shotListViewModel::deleteShotList,
                                onAddPose = shotListViewModel::addPose,
                                onRemoveItem = shotListViewModel::removeItem,
                                onMoveItemUp = shotListViewModel::moveItemUp,
                                onMoveItemDown = shotListViewModel::moveItemDown,
                                onToggleItemCompleted = shotListViewModel::toggleItemCompleted,
                                onResetShoot = shotListViewModel::resetShoot,
                                onStartShoot = { list, firstPoseId ->
                                    navController.navigate(
                                        Routes.cameraRoute(poseId = firstPoseId, shotListId = list.id)
                                    ) {
                                        launchSingleTop = true
                                    }
                                },
                                onDismissStatus = shotListViewModel::clearStatus
                            )
                        }

                        composable(
                            route = Routes.POSE_DETAIL,
                            arguments = listOf(navArgument("poseId") { type = NavType.StringType })
                        ) { backStack ->
                            val id = backStack.arguments?.getString("poseId")
                            val pose = allPoses.firstOrNull { it.id == id }
                            if (pose != null) {
                                PoseDetailScreen(
                                    pose = pose,
                                    defaultOverlayStyle = prefs.overlayStyle,
                                    onBack = { navController.popBackStack() },
                                    onToggleFavourite = { appViewModel.toggleFavourite(pose.id) },
                                    onStartTutorial = { navController.navigate(Routes.tutorialRoute(pose.id)) },
                                    onTryThisPose = {
                                        appViewModel.markPoseUsed(pose.id)
                                        navController.navigate(Routes.cameraRoute(pose.id))
                                    },
                                    onDeleteCustom = { appViewModel.deleteCustomPose(pose.id) }
                                )
                            } else if (allPoses.isNotEmpty()) {
                                LaunchedEffect(id) {
                                    navController.popBackStack()
                                }
                            }
                        }

                        composable(
                            route = Routes.POSE_TUTORIAL,
                            arguments = listOf(navArgument("poseId") { type = NavType.StringType })
                        ) { backStack ->
                            val id = backStack.arguments?.getString("poseId")
                            val pose = allPoses.firstOrNull { it.id == id }
                            if (pose != null) {
                                PoseTutorialScreen(
                                    pose = pose,
                                    onBack = { navController.popBackStack() },
                                    onStartLivePractice = {
                                        appViewModel.markPoseUsed(pose.id)
                                        navController.navigate(Routes.cameraRoute(pose.id))
                                    }
                                )
                            } else if (allPoses.isNotEmpty()) {
                                LaunchedEffect(id) {
                                    navController.popBackStack()
                                }
                            }
                        }

                        composable(
                            route = Routes.CAMERA_WITH_POSE,
                            arguments = listOf(
                                navArgument("poseId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                },
                                navArgument("shotListId") {
                                    type = NavType.StringType
                                    nullable = true
                                    defaultValue = null
                                }
                            )
                        ) { backStack ->
                            val poseId = backStack.arguments?.getString("poseId")
                            val shotListId = backStack.arguments?.getString("shotListId")
                            val preselected = poseId?.let { id -> allPoses.firstOrNull { it.id == id } }
                            CameraScreen(
                                viewModel = cameraViewModel,
                                allPoses = allPoses,
                                prefs = prefs,
                                preselectedPose = preselected,
                                shotListId = shotListId,
                                onBack = { navController.popBackStack() },
                                onOpenGallery = {
                                    navController.navigate(Routes.GALLERY) {
                                        popUpTo(Routes.HOME) { saveState = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable(Routes.GALLERY) {
                            val photos by galleryViewModel.photos.collectAsStateWithLifecycle()
                            val selected by galleryViewModel.selectedIds.collectAsStateWithLifecycle()
                            val status by galleryViewModel.statusMessage.collectAsStateWithLifecycle()

                            GalleryScreen(
                                photos = photos,
                                allPoses = allPoses,
                                selectedIds = selected,
                                statusMessage = status,
                                onToggleSelect = galleryViewModel::toggleSelection,
                                onClearSelection = galleryViewModel::clearSelection,
                                onDeletePhotos = galleryViewModel::deletePhotos,
                                onMarkBurstBest = galleryViewModel::markBurstBest,
                                onExportPhoto = galleryViewModel::exportPhoto,
                                onCreateShareIntent = galleryViewModel::createShareIntent,
                                onOpenCamera = { navigateTab(Routes.CAMERA) },
                                onDismissStatus = galleryViewModel::clearStatus
                            )
                        }

                        composable(Routes.SETTINGS) {
                            val storage by settingsViewModel.storageInfo.collectAsStateWithLifecycle()
                            val msg by settingsViewModel.message.collectAsStateWithLifecycle()
                            val localeStatuses by settingsViewModel.localeStatuses.collectAsStateWithLifecycle()
                            val effectiveLocaleTag by settingsViewModel.effectiveLocaleTag.collectAsStateWithLifecycle()
                            val ttsReady by settingsViewModel.ttsReady.collectAsStateWithLifecycle()

                            SettingsScreen(
                                prefs = prefs,
                                modelStatus = modelStatus,
                                storageInfo = storage,
                                availableLocales = settingsViewModel.availableLocales,
                                statusMessage = msg,
                                formatBytes = settingsViewModel::formatBytes,
                                onRefreshStorage = settingsViewModel::refreshStorage,
                                onUpdatePrefs = appViewModel::updatePreferences,
                                onClearCache = settingsViewModel::clearCache,
                                onDeleteCustomPoses = settingsViewModel::deleteAllCustomPoses,
                                onReverifyModel = appViewModel::reverifyModel,
                                onDismissMessage = settingsViewModel::clearMessage,
                                localeStatuses = localeStatuses,
                                effectiveLocaleTag = effectiveLocaleTag,
                                ttsReady = ttsReady,
                                onRefreshVoicePacks = settingsViewModel::refreshVoicePacks,
                                onApplyVoiceConfig = settingsViewModel::applyVoiceConfig,
                                onPreviewVoice = settingsViewModel::previewVoice,
                                onVoiceStatusMessage = settingsViewModel::showMessage
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PosePilotBottomBar(
    tabs: List<NavTab>,
    currentRoute: String,
    onSelectTab: (String) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            tabs.forEach { tab ->
                val selected = currentRoute == tab.route
                val label = stringResource(tab.labelRes)
                if (tab.isCamera) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .clickable { onSelectTab(tab.route) }
                            .testTag("nav_camera_prominent")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = tab.selectedIcon,
                                contentDescription = label,
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                } else {
                    val tint = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectTab(tab.route) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("nav_${tab.route}")
                    ) {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = label,
                            tint = tint,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = tint
                        )
                    }
                }
            }
        }
    }
}
