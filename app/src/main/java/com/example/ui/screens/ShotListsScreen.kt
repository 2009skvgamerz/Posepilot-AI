package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.OverlayStyle
import com.example.domain.model.PoseDefinition
import com.example.domain.model.PoseEnvironment
import com.example.domain.model.ShotList
import com.example.domain.model.ShotListItem
import com.example.ui.components.PoseFigureCanvas
import com.example.ui.theme.AlignmentAlmost
import com.example.ui.theme.AlignmentReady
import com.example.ui.theme.AlignmentWarning
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShotListsScreen(
    shotLists: List<ShotList>,
    selectedListId: String?,
    allPoses: List<PoseDefinition>,
    existingPhotoIds: Set<Long>,
    overlayStyle: OverlayStyle,
    statusMessage: String?,
    onBack: () -> Unit,
    onOpenShotList: (String?) -> Unit,
    onCreateShotList: (String, PoseEnvironment?) -> Unit,
    onRenameShotList: (String, String, PoseEnvironment?) -> Unit,
    onDeleteShotList: (String) -> Unit,
    onAddPose: (String, String, String) -> Unit,
    onRemoveItem: (Long) -> Unit,
    onMoveItemUp: (String, Long) -> Unit,
    onMoveItemDown: (String, Long) -> Unit,
    onToggleItemCompleted: (Long, Boolean) -> Unit,
    onResetShoot: (String) -> Unit,
    onStartShoot: (ShotList, String?) -> Unit,
    onDismissStatus: () -> Unit
) {
    val posesById = remember(allPoses) { allPoses.associateBy { it.id } }
    val selectedList = remember(shotLists, selectedListId) {
        selectedListId?.let { id -> shotLists.firstOrNull { it.id == id } }
    }

    BackHandler {
        if (selectedList != null) {
            onOpenShotList(null)
        } else {
            onBack()
        }
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingList by remember { mutableStateOf<ShotList?>(null) }
    var deletingList by remember { mutableStateOf<ShotList?>(null) }
    var showAddPoseSheet by remember { mutableStateOf(false) }

    LaunchedEffect(statusMessage) {
        if (statusMessage != null) {
            delay(2200L)
            onDismissStatus()
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            if (selectedList == null) {
                ShotListsOverview(
                    shotLists = shotLists,
                    posesById = posesById,
                    overlayStyle = overlayStyle,
                    onBack = onBack,
                    onCreate = { showCreateDialog = true },
                    onOpen = { onOpenShotList(it.id) },
                    onDelete = { deletingList = it },
                    onStartShoot = { list ->
                        val nextPoseId = list.nextPendingItem(posesById.keys)?.poseId
                            ?: list.availableItems(posesById.keys).firstOrNull()?.poseId
                        onStartShoot(list, nextPoseId)
                    }
                )
            } else {
                ShotListDetail(
                    shotList = selectedList,
                    posesById = posesById,
                    existingPhotoIds = existingPhotoIds,
                    overlayStyle = overlayStyle,
                    onBack = { onOpenShotList(null) },
                    onEditMetadata = { editingList = selectedList },
                    onDeleteList = { deletingList = selectedList },
                    onResetShoot = { onResetShoot(selectedList.id) },
                    onStartShoot = {
                        val nextPoseId = selectedList.nextPendingItem(posesById.keys)?.poseId
                            ?: selectedList.availableItems(posesById.keys).firstOrNull()?.poseId
                        onStartShoot(selectedList, nextPoseId)
                    },
                    onAddPose = { showAddPoseSheet = true },
                    onToggleComplete = { item -> onToggleItemCompleted(item.id, item.completed) },
                    onMoveUp = { item -> onMoveItemUp(selectedList.id, item.id) },
                    onMoveDown = { item -> onMoveItemDown(selectedList.id, item.id) },
                    onRemoveItem = { item -> onRemoveItem(item.id) }
                )
            }
        }

        if (statusMessage != null) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = AlignmentReady.copy(alpha = 0.94f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp)
            ) {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.Black,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
    }

    if (showCreateDialog) {
        ShotListMetadataDialog(
            dialogTitle = "New Shot List",
            confirmLabel = "Create",
            initialTitle = "",
            initialEnvironment = null,
            onDismiss = { showCreateDialog = false },
            onConfirm = { title, env ->
                showCreateDialog = false
                onCreateShotList(title, env)
            }
        )
    }

    editingList?.let { target ->
        ShotListMetadataDialog(
            dialogTitle = "Edit Shot List",
            confirmLabel = "Save",
            initialTitle = target.title,
            initialEnvironment = target.environment,
            onDismiss = { editingList = null },
            onConfirm = { title, env ->
                editingList = null
                onRenameShotList(target.id, title, env)
            }
        )
    }

    deletingList?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingList = null },
            title = { Text("Delete shot list?") },
            text = {
                Text("Remove \"${target.title}\" and its ${target.totalCount} queued shots? Saved photos in Gallery will not be deleted.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletingList = null
                        onDeleteShotList(target.id)
                    },
                    modifier = Modifier.testTag("shot_list_confirm_delete_button")
                ) {
                    Text("Delete", color = AlignmentWarning)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingList = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showAddPoseSheet && selectedList != null) {
        ShotListPosePickerSheet(
            allPoses = allPoses,
            overlayStyle = overlayStyle,
            onPick = { pose ->
                onAddPose(selectedList.id, pose.id, pose.name)
            },
            onDismiss = { showAddPoseSheet = false }
        )
    }
}

@Composable
private fun ShotListsOverview(
    shotLists: List<ShotList>,
    posesById: Map<String, PoseDefinition>,
    overlayStyle: OverlayStyle,
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onOpen: (ShotList) -> Unit,
    onDelete: (ShotList) -> Unit,
    onStartShoot: (ShotList) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("shot_lists_back_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column {
                Text(
                    text = "Shot Lists",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${shotLists.size} offline shoot plan${if (shotLists.size == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Button(
            onClick = onCreate,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("shot_list_create_button")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("New")
        }
    }

    Spacer(modifier = Modifier.height(14.dp))

    if (shotLists.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Checklist,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Text(
                        text = "Plan your next shoot offline",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Queue poses in order, launch Start Shoot, and let Camera auto-check each shot as you capture it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = onCreate,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("shot_list_empty_create_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Create First Shot List")
                    }
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 20.dp)
    ) {
        items(shotLists, key = { it.id }) { list ->
            val progress = if (list.totalCount == 0) 0f else list.completedCount.toFloat() / list.totalCount
            val hasValidPoses = list.availableItems(posesById.keys).isNotEmpty()
            val accent = if (list.isComplete) AlignmentReady else MaterialTheme.colorScheme.primary

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (list.isComplete) AlignmentReady.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(list) }
                    .testTag("shot_list_card_${list.id}")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = list.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "${list.completedCount} / ${list.totalCount} shots",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (list.isComplete) AlignmentReady else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                list.environment?.let { env ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = env.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                        IconButton(
                            onClick = { onDelete(list) },
                            modifier = Modifier.testTag("shot_list_delete_${list.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete ${list.title}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { progress },
                        color = accent,
                        trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )

                    if (list.items.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(list.items.take(6), key = { it.id }) { item ->
                                val pose = posesById[item.poseId]
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.background,
                                    border = BorderStroke(
                                        1.dp,
                                        when {
                                            item.completed -> AlignmentReady.copy(alpha = 0.65f)
                                            pose == null -> AlignmentAlmost.copy(alpha = 0.65f)
                                            else -> MaterialTheme.colorScheme.outlineVariant
                                        }
                                    ),
                                    modifier = Modifier.size(52.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (pose != null) {
                                            PoseFigureCanvas(
                                                landmarks = pose.landmarks,
                                                style = overlayStyle,
                                                color = if (item.completed) AlignmentReady else MaterialTheme.colorScheme.primary,
                                                secondaryColor = MaterialTheme.colorScheme.onSurface,
                                                paddingFraction = 0.08f,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.WarningAmber,
                                                contentDescription = "Pose removed",
                                                tint = AlignmentAlmost,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = { onStartShoot(list) },
                            enabled = hasValidPoses,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (list.isComplete) AlignmentReady else MaterialTheme.colorScheme.primary,
                                contentColor = if (list.isComplete) Color.Black else Color.White
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("shot_list_start_${list.id}")
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (list.isComplete) "Reshoot" else "Start Shoot")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.ShotListDetail(
    shotList: ShotList,
    posesById: Map<String, PoseDefinition>,
    existingPhotoIds: Set<Long>,
    overlayStyle: OverlayStyle,
    onBack: () -> Unit,
    onEditMetadata: () -> Unit,
    onDeleteList: () -> Unit,
    onResetShoot: () -> Unit,
    onStartShoot: () -> Unit,
    onAddPose: () -> Unit,
    onToggleComplete: (ShotListItem) -> Unit,
    onMoveUp: (ShotListItem) -> Unit,
    onMoveDown: (ShotListItem) -> Unit,
    onRemoveItem: (ShotListItem) -> Unit
) {
    val validPoseCount = shotList.availableItems(posesById.keys).size
    val progress = if (shotList.totalCount == 0) 0f else shotList.completedCount.toFloat() / shotList.totalCount

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("shot_list_detail_back_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to shot lists")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = shotList.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val envText = shotList.environment?.label?.let { "$it • " } ?: ""
                Text(
                    text = "${envText}${shotList.completedCount} / ${shotList.totalCount} captured",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (shotList.isComplete) AlignmentReady else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Row {
            IconButton(
                onClick = onEditMetadata,
                modifier = Modifier.testTag("shot_list_edit_button")
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = "Edit shot list")
            }
            IconButton(
                onClick = onDeleteList,
                modifier = Modifier.testTag("shot_list_detail_delete_button")
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete shot list")
            }
        }
    }

    Spacer(modifier = Modifier.height(10.dp))

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LinearProgressIndicator(
                progress = { progress },
                color = if (shotList.isComplete) AlignmentReady else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onResetShoot,
                    enabled = shotList.completedCount > 0,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("shot_list_reset_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reset shoot")
                }
                Button(
                    onClick = onStartShoot,
                    enabled = validPoseCount > 0,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("shot_list_start_shoot_button")
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Start Shoot")
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(12.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "Planned Shots",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        TextButton(
            onClick = onAddPose,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("shot_list_add_pose_button")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Add Pose")
        }
    }

    if (shotList.items.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "No poses in this shoot yet.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onAddPose,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("shot_list_empty_add_pose_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Pose")
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            itemsIndexed(shotList.items, key = { _, item -> item.id }) { idx, item ->
                val pose = posesById[item.poseId]
                val photoMissing = item.completed &&
                    (item.capturedPhotoId == null || item.capturedPhotoId !in existingPhotoIds)

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        when {
                            pose == null -> AlignmentAlmost.copy(alpha = 0.55f)
                            item.completed -> AlignmentReady.copy(alpha = 0.5f)
                            else -> MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shot_list_item_${item.id}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = { onToggleComplete(item) },
                                modifier = Modifier.testTag("shot_list_item_toggle_${item.id}")
                            ) {
                                Icon(
                                    imageVector = if (item.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = if (item.completed) "Mark pending" else "Mark captured",
                                    tint = if (item.completed) AlignmentReady else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.background,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (pose != null) {
                                        PoseFigureCanvas(
                                            landmarks = pose.landmarks,
                                            style = overlayStyle,
                                            color = if (item.completed) AlignmentReady else MaterialTheme.colorScheme.primary,
                                            secondaryColor = MaterialTheme.colorScheme.onSurface,
                                            paddingFraction = 0.08f,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.WarningAmber,
                                            contentDescription = "Pose removed",
                                            tint = AlignmentAlmost,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pose?.name ?: "Pose removed",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (pose != null) MaterialTheme.colorScheme.onSurface else AlignmentAlmost,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        pose == null -> "Removed from library • tap trash to clean up"
                                        photoMissing -> "Captured • photo removed from Gallery"
                                        item.completed -> "Captured • ${pose.category.label}"
                                        else -> "${idx + 1}. ${pose.category.label} • ${pose.framing.label}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { onMoveUp(item) },
                                enabled = idx > 0,
                                modifier = Modifier.testTag("shot_list_item_up_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowUpward,
                                    contentDescription = "Move up",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onMoveDown(item) },
                                enabled = idx < shotList.items.lastIndex,
                                modifier = Modifier.testTag("shot_list_item_down_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = "Move down",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onRemoveItem(item) },
                                modifier = Modifier.testTag("shot_list_item_remove_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Remove shot",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShotListMetadataDialog(
    dialogTitle: String,
    confirmLabel: String,
    initialTitle: String,
    initialEnvironment: PoseEnvironment?,
    onDismiss: () -> Unit,
    onConfirm: (String, PoseEnvironment?) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var selectedEnv by remember { mutableStateOf(initialEnvironment) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Shoot title") },
                    placeholder = { Text("e.g., Sunset Beach Session") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shot_list_title_input")
                )
                Text(
                    text = "Environment (optional)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedEnv == null,
                            onClick = { selectedEnv = null },
                            label = { Text("Any") }
                        )
                    }
                    items(PoseEnvironment.entries, key = { it.name }) { env ->
                        FilterChip(
                            selected = selectedEnv == env,
                            onClick = { selectedEnv = env },
                            label = { Text(env.label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title.trim().ifBlank { "Untitled Shoot" }, selectedEnv) },
                modifier = Modifier.testTag("shot_list_dialog_confirm")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShotListPosePickerSheet(
    allPoses: List<PoseDefinition>,
    overlayStyle: OverlayStyle,
    onPick: (PoseDefinition) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(allPoses, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) allPoses
        else allPoses.filter {
            it.name.lowercase().contains(q) ||
                it.category.label.lowercase().contains(q) ||
                it.framing.label.lowercase().contains(q)
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Add Pose to Shot List",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search starter or custom poses…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("shot_list_picker_search")
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { pose ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(pose) }
                            .testTag("shot_list_pick_pose_${pose.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.background,
                                modifier = Modifier.size(48.dp)
                            ) {
                                PoseFigureCanvas(
                                    landmarks = pose.landmarks,
                                    style = overlayStyle,
                                    color = MaterialTheme.colorScheme.primary,
                                    secondaryColor = MaterialTheme.colorScheme.onSurface,
                                    paddingFraction = 0.08f,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pose.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${pose.category.label} • ${pose.framing.label}${if (pose.isCustom) " • Custom" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add ${pose.name}",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Done")
            }
        }
    }
}
