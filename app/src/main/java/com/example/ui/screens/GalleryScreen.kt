package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.model.CapturedPhoto
import com.example.ui.theme.AlignmentReady
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GalleryScreen(
    photos: List<CapturedPhoto>,
    selectedIds: Set<Long>,
    statusMessage: String?,
    onToggleSelect: (Long) -> Unit,
    onClearSelection: () -> Unit,
    onDeletePhotos: (List<Long>) -> Unit,
    onExportPhoto: (CapturedPhoto) -> Unit,
    onCreateShareIntent: (CapturedPhoto) -> android.content.Intent?,
    onOpenCamera: () -> Unit,
    onDismissStatus: () -> Unit
) {
    val context = LocalContext.current
    var previewPhoto by remember { mutableStateOf<CapturedPhoto?>(null) }
    var pendingDeleteIds by remember { mutableStateOf<List<Long>?>(null) }
    var pendingExportPhoto by remember { mutableStateOf<CapturedPhoto?>(null) }
    var localNotice by remember { mutableStateOf<String?>(null) }

    val legacyWritePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val target = pendingExportPhoto
        pendingExportPhoto = null
        if (granted && target != null) {
            onExportPhoto(target)
        } else if (!granted) {
            localNotice = "Storage permission is required to save photos to the gallery on Android 7–9."
        }
    }

    val requestExport: (CapturedPhoto) -> Unit = { photo ->
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingExportPhoto = photo
            legacyWritePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            onExportPhoto(photo)
        }
    }

    val activePreview = previewPhoto
    if (activePreview != null) {
        BackHandler { previewPhoto = null }
        PhotoFullscreenPreview(
            photo = activePreview,
            statusMessage = localNotice ?: statusMessage,
            onDismissStatus = {
                localNotice = null
                onDismissStatus()
            },
            onBack = { previewPhoto = null },
            onSave = { requestExport(activePreview) },
            onShare = {
                val intent = onCreateShareIntent(activePreview)
                if (intent != null) {
                    runCatching {
                        context.startActivity(android.content.Intent.createChooser(intent, "Share photo"))
                    }.onFailure {
                        localNotice = "No compatible share app found on this device."
                    }
                } else {
                    localNotice = "Unable to share this photo."
                }
            },
            onDelete = { pendingDeleteIds = listOf(activePreview.id) }
        )
    } else {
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
                    if (selectedIds.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onClearSelection) {
                                Icon(Icons.Rounded.Close, contentDescription = "Cancel selection")
                            }
                            Text(
                                text = "${selectedIds.size} selected",
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                        IconButton(
                            onClick = { pendingDeleteIds = selectedIds.toList() },
                            modifier = Modifier.testTag("gallery_delete_selected")
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete selected", tint = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        Column {
                            Text("Gallery", style = MaterialTheme.typography.headlineMedium)
                            Text(
                                "${photos.size} photos stored locally on device",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                val bannerMsg = localNotice ?: statusMessage
                if (bannerMsg != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(bannerMsg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.weight(1f))
                            IconButton(onClick = { localNotice = null; onDismissStatus() }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (photos.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Outlined.PhotoLibrary,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(56.dp)
                            )
                            Text("No photos yet", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Capture photos with PosePilot. All images stay strictly private on your device.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Button(onClick = onOpenCamera, shape = RoundedCornerShape(14.dp)) {
                                Text("Open Camera")
                            }
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 116.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(photos, key = { it.id }) { photo ->
                            val isSelected = photo.id in selectedIds
                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        width = if (isSelected) 3.dp else 0.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .combinedClickable(
                                        onClick = {
                                            if (selectedIds.isNotEmpty()) onToggleSelect(photo.id)
                                            else previewPhoto = photo
                                        },
                                        onLongClick = { onToggleSelect(photo.id) }
                                    )
                                    .testTag("gallery_item_${photo.id}")
                            ) {
                                AsyncImage(
                                    model = File(photo.filePath),
                                    contentDescription = photo.poseName ?: "Captured photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (photo.isBurstBest) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = AlignmentReady,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Icon(Icons.Rounded.Star, contentDescription = null, tint = Color.Black, modifier = Modifier.size(10.dp))
                                            Text("Best", style = MaterialTheme.typography.labelSmall, color = Color.Black)
                                        }
                                    }
                                }
                                if (isSelected) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .background(Color.Black, CircleShape)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteIds?.let { ids ->
        AlertDialog(
            onDismissRequest = { pendingDeleteIds = null },
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = { Text(stringResource(R.string.delete_confirm_body)) },
            dismissButton = {
                TextButton(onClick = { pendingDeleteIds = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePhotos(ids)
                        if (previewPhoto?.id in ids) previewPhoto = null
                        pendingDeleteIds = null
                    }
                ) {
                    Text(stringResource(R.string.delete))
                }
            }
        )
    }
}

@Composable
private fun PhotoFullscreenPreview(
    photo: CapturedPhoto,
    statusMessage: String?,
    onDismissStatus: () -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val formattedDate = remember(photo.timestampMs) {
        SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()).format(Date(photo.timestampMs))
    }
    val sizeMb = String.format(Locale.US, "%.2f MB", photo.fileSizeBytes / (1024.0 * 1024.0))

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AsyncImage(
            model = File(photo.filePath),
            contentDescription = photo.poseName ?: "Photo preview",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("gallery_preview_back")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Row {
                IconButton(
                    onClick = onSave,
                    modifier = Modifier.testTag("gallery_preview_save")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = "Save to gallery", tint = Color.White)
                }
                IconButton(
                    onClick = onShare,
                    modifier = Modifier.testTag("gallery_preview_share")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share photo", tint = Color.White)
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("gallery_preview_delete")
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete photo", tint = Color.White)
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.Black.copy(alpha = 0.72f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = photo.poseName ?: "Free Capture",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
                Text(
                    text = formattedDate,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f)
                )
                Text(
                    text = "Original: ${photo.width} × ${photo.height} px • $sizeMb" +
                        (photo.alignmentPercent?.let { " • Pose match $it%" } ?: ""),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.78f)
                )
                if (photo.sharpnessScore != null && photo.exposureScore != null) {
                    val framingPart = photo.framingScore?.let { " • Framing ${it.toInt()}" }.orEmpty()
                    Text(
                        text = "Technical metrics — Sharpness ${photo.sharpnessScore.toInt()} • Exposure ${photo.exposureScore.toInt()}$framingPart" +
                            (if (photo.isBurstBest) " • Best in burst" else ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = AlignmentReady
                    )
                }
                if (statusMessage != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = statusMessage,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onDismissStatus) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
