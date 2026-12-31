package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.OverlayStyle
import com.example.domain.model.PoseCategory
import com.example.domain.model.PoseDefinition
import com.example.domain.model.PoseDifficulty
import com.example.domain.model.PoseEnvironment
import com.example.domain.model.PoseFraming
import com.example.domain.model.PosePosture
import com.example.domain.model.PoseSetting
import com.example.ui.components.PoseFigureCanvas
import com.example.ui.viewmodel.ImportPoseState
import com.example.ui.viewmodel.LibraryFilterState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PoseLibraryScreen(
    poses: List<PoseDefinition>,
    filters: LibraryFilterState,
    overlayStyle: OverlayStyle,
    importState: ImportPoseState,
    onQueryChange: (String) -> Unit,
    onCategoryChange: (PoseCategory?) -> Unit,
    onDifficultyChange: (PoseDifficulty?) -> Unit,
    onEnvironmentChange: (PoseEnvironment?) -> Unit,
    onPostureChange: (PosePosture?) -> Unit,
    onFramingChange: (PoseFraming?) -> Unit,
    onSettingChange: (PoseSetting?) -> Unit,
    onClearFilters: () -> Unit,
    onToggleFavourite: (String) -> Unit,
    onOpenDetail: (String) -> Unit,
    onImportUri: (android.content.Context, android.net.Uri) -> Unit,
    onSaveImportedPose: (String, PoseCategory, PoseFraming, List<com.example.domain.model.PoseLandmark>) -> Unit,
    onDismissImport: () -> Unit,
    onOpenShotLists: () -> Unit = {}
) {
    val context = LocalContext.current
    var showFilterSheet by remember { mutableStateOf(false) }

    // Zero-permission Android Photo Picker per Google Play policy.
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onImportUri(context, uri)
    }

    val activeFilterCount = listOfNotNull(
        filters.difficulty,
        filters.environment,
        filters.posture,
        filters.framing,
        filters.setting
    ).size

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    val heading = when {
                        filters.onlyFavourites -> "Favourite Poses"
                        filters.onlyRecent -> "Recent Poses"
                        filters.onlyCustom -> "My Custom Poses"
                        else -> "Pose Library"
                    }
                    Text(
                        text = heading,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${poses.size} guides ready offline",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = onOpenShotLists,
                        modifier = Modifier.testTag("library_shot_lists_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Checklist,
                            contentDescription = "Shot lists",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    IconButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.testTag("import_custom_pose_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = "Import custom pose from photo",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = { showFilterSheet = true },
                        modifier = Modifier.testTag("library_filter_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FilterList,
                            contentDescription = "Filters",
                            tint = if (activeFilterCount > 0) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = filters.query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search poses, moods, or settings…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (filters.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("library_search_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = filters.category == null && !filters.onlyFavourites && !filters.onlyRecent && !filters.onlyCustom,
                        onClick = onClearFilters,
                        label = { Text("All") }
                    )
                }
                items(PoseCategory.entries) { cat ->
                    FilterChip(
                        selected = filters.category == cat,
                        onClick = { onCategoryChange(if (filters.category == cat) null else cat) },
                        label = { Text(cat.label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (poses.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "No poses match your filters",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Try clearing filters or importing your own reference photo.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        TextButton(onClick = onClearFilters) { Text("Reset Filters") }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 160.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(poses, key = { it.id }) { pose ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenDetail(pose.id) }
                                .testTag("pose_card_${pose.id}")
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(150.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.background,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        PoseFigureCanvas(
                                            landmarks = pose.landmarks,
                                            style = overlayStyle,
                                            color = MaterialTheme.colorScheme.primary,
                                            secondaryColor = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(8.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onToggleFavourite(pose.id) },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .testTag("fav_btn_${pose.id}")
                                    ) {
                                        Icon(
                                            imageVector = if (pose.isFavourite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                            contentDescription = if (pose.isFavourite) "Remove favourite" else "Add favourite",
                                            tint = if (pose.isFavourite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    if (pose.isCustom) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(6.dp)
                                        ) {
                                            Text(
                                                text = "Custom",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = pose.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${pose.category.label} • ${pose.difficulty.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        ModalBottomSheet(onDismissRequest = { showFilterSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Filter Poses", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { onClearFilters(); showFilterSheet = false }) {
                        Text("Reset All")
                    }
                }

                FilterSection("Difficulty", PoseDifficulty.entries, filters.difficulty, { it.label }, onDifficultyChange)
                FilterSection("Posture", PosePosture.entries, filters.posture, { it.label }, onPostureChange)
                FilterSection("Framing", PoseFraming.entries, filters.framing, { it.label }, onFramingChange)
                FilterSection("Setting", listOf(PoseSetting.INDOOR, PoseSetting.OUTDOOR), filters.setting, { it.label }, onSettingChange)
                FilterSection("Environment", PoseEnvironment.entries, filters.environment, { it.label }, onEnvironmentChange)

                Button(
                    onClick = { showFilterSheet = false },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Apply Filters")
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (importState !is ImportPoseState.Idle) {
        CustomPoseImportDialog(
            state = importState,
            onSave = onSaveImportedPose,
            onDismiss = onDismissImport
        )
    }
}

@Composable
private fun <T> FilterSection(
    title: String,
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    onSelect: (T?) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(options) { opt ->
                FilterChip(
                    selected = selected == opt,
                    onClick = { onSelect(if (selected == opt) null else opt) },
                    label = { Text(label(opt)) }
                )
            }
        }
    }
}
