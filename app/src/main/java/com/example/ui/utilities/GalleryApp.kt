package com.example.ui.utilities

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.OsAppId
import com.example.core.VaultEntry
import com.example.ui.components.OsAppHeader
import com.example.ui.components.formatBytes
import com.example.ui.theme.PrivacyEmerald
import com.example.ui.theme.ThreatCrimson
import com.example.viewmodel.ExperimentOsViewModel

@Composable
fun GalleryApp(viewModel: ExperimentOsViewModel) {
    val st by viewModel.state.collectAsState()
    var selectedItem by remember { mutableStateOf<VaultEntry?>(null) }

    val mediaItems = remember(st.vaultEntries) {
        st.vaultEntries.filter { !it.isFolder && (it.category == "photo" || it.category == "video") }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        uris.forEach { uri ->
            viewModel.importMediaToZipVault(uri, folder = "/Photos")
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OsAppHeader(
            appId = OsAppId.GALLERY,
            subtitle = "${mediaItems.size} private media item(s)",
            onHomeRecents = viewModel::navigateBackHistory,
            actions = {
                IconButton(
                    onClick = { viewModel.openApp(OsAppId.CAMERA) },
                    modifier = Modifier.testTag("gallery_open_camera_button")
                ) {
                    Icon(Icons.Rounded.PhotoCamera, contentDescription = "Open Camera")
                }
                IconButton(
                    onClick = {
                        mediaPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    modifier = Modifier.testTag("gallery_import_media_button")
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = "Import media")
                }
            }
        )

        if (mediaItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(42.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Your Private Gallery is Empty", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Capture photos with Camera or import media using the zero-permission Android Photo Picker.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { viewModel.openApp(OsAppId.CAMERA) }) {
                                Text("Camera")
                            }
                            OutlinedButton(
                                onClick = {
                                    mediaPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    )
                                }
                            ) {
                                Text("Import")
                            }
                        }
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 112.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(mediaItems, key = { it.id }) { entry ->
                    VaultMediaTile(
                        entry = entry,
                        viewModel = viewModel,
                        onClick = { selectedItem = entry }
                    )
                }
            }
        }
    }

    selectedItem?.let { entry ->
        GalleryPreviewDialog(
            entry = entry,
            viewModel = viewModel,
            onDismiss = { selectedItem = null },
            onDelete = {
                viewModel.deleteVaultEntry(entry)
                selectedItem = null
            }
        )
    }
}

@Composable
private fun VaultMediaTile(
    entry: VaultEntry,
    viewModel: ExperimentOsViewModel,
    onClick: () -> Unit
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, entry.id) {
        if (entry.category == "photo") {
            val res = viewModel.decompressVaultEntry(entry)
            res.onSuccess { bytes ->
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                value = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            }
        }
    }

    Surface(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("gallery_item_${entry.id}"),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        shape = MaterialTheme.shapes.medium
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val bmp = bitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = entry.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = if (entry.category == "video") Icons.Rounded.Videocam else Icons.Rounded.Image,
                        contentDescription = entry.name,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                    Text(
                        entry.name,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                }
            }

            if (entry.encrypted) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(4.dp)
                ) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = "Encrypted",
                        tint = PrivacyEmerald,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun GalleryPreviewDialog(
    entry: VaultEntry,
    viewModel: ExperimentOsViewModel,
    onDismiss: () -> Unit,
    onDelete: () -> Unit
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, entry.id) {
        if (entry.category == "photo") {
            viewModel.decompressVaultEntry(entry).onSuccess { bytes ->
                value = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val bmp = bitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = entry.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                            .clip(MaterialTheme.shapes.medium)
                    )
                }
                Text(
                    "Stored: ${formatBytes(entry.compressedBytes)} (from ${formatBytes(entry.originalBytes)}, -${entry.savedPercent}%)\n" +
                        "Protection: ${if (entry.encrypted) "AES-256-GCM Encrypted" else "ZIP Compressed"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        dismissButton = {
            TextButton(onClick = onDelete) {
                Text("Delete", color = ThreatCrimson)
            }
        }
    )
}
