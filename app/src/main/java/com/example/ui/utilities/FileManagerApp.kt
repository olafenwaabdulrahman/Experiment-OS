package com.example.ui.utilities

import android.graphics.BitmapFactory
import android.media.MediaPlayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.OsAppId
import com.example.core.VaultEntry
import com.example.ui.components.OsAppHeader
import com.example.ui.components.formatBytes
import com.example.ui.theme.AlertAmber
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PrivacyEmerald
import com.example.viewmodel.ExperimentOsViewModel
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun FileManagerApp(viewModel: ExperimentOsViewModel) {
    val context = LocalContext.current
    val st by viewModel.state.collectAsState()
    val scope = rememberCoroutineScope()
    var currentFolder by remember { mutableStateOf("/") }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var previewEntry by remember { mutableStateOf<VaultEntry?>(null) }
    var previewBytes by remember { mutableStateOf<ByteArray?>(null) }
    var previewError by remember { mutableStateOf<String?>(null) }
    var audioPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var audioTmpFile by remember { mutableStateOf<File?>(null) }
    var isAudioPlaying by remember { mutableStateOf(false) }

    fun releaseAudioPlayer() {
        try {
            audioPlayer?.stop()
            audioPlayer?.release()
        } catch (_: Exception) {}
        audioPlayer = null
        isAudioPlaying = false
        try { audioTmpFile?.delete() } catch (_: Exception) {}
        audioTmpFile = null
    }

    DisposableEffect(Unit) {
        onDispose { releaseAudioPlayer() }
    }

    // Zero-permission Android Photo & Video Picker -> compresses directly into ZIP Vault!
    val mediaPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importMediaToZipVault(uri, currentFolder)
        }
    }

    // Document picker via zero-permission Storage Access Framework
    val docPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importMediaToZipVault(uri, currentFolder)
        }
    }

    val visibleEntries = remember(st.vaultEntries, currentFolder) {
        st.vaultEntries.filter { it.folder == currentFolder }
            .sortedWith(compareByDescending<VaultEntry> { it.isFolder }.thenByDescending { it.createdAtMs })
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("New Vault Folder") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Folder name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.createVaultFolder(newFolderName, currentFolder)
                    newFolderName = ""
                    showNewFolderDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") }
            }
        )
    }

    previewEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = {
                releaseAudioPlayer()
                previewEntry = null
                previewBytes = null
                previewError = null
            },
            title = { Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Decompressed on demand from .zip\nOriginal: ${formatBytes(entry.originalBytes)} → ZIP: ${formatBytes(entry.compressedBytes)} (-${entry.savedPercent}%)",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = PrivacyEmerald
                    )
                    when {
                        previewError != null -> Text(previewError!!, color = MaterialTheme.colorScheme.error)
                        previewBytes == null -> CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        entry.category == "photo" -> {
                            val bmp = remember(previewBytes) {
                                BitmapFactory.decodeByteArray(previewBytes!!, 0, previewBytes!!.size)
                            }
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = entry.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(210.dp)
                                        .clip(MaterialTheme.shapes.medium)
                                )
                            } else {
                                Text("Preview unavailable for this image format.")
                            }
                        }
                        entry.category == "audio" -> {
                            FilledTonalButton(
                                onClick = {
                                    if (isAudioPlaying) {
                                        releaseAudioPlayer()
                                    } else {
                                        try {
                                            releaseAudioPlayer()
                                            val tmp = File(context.cacheDir, "vault_play_${entry.id}.m4a")
                                            tmp.writeBytes(previewBytes!!)
                                            audioTmpFile = tmp
                                            val mp = MediaPlayer().apply {
                                                setDataSource(tmp.absolutePath)
                                                setOnCompletionListener { releaseAudioPlayer() }
                                                prepare()
                                                start()
                                            }
                                            audioPlayer = mp
                                            isAudioPlaying = true
                                        } catch (e: Exception) {
                                            previewError = "Audio playback error: ${e.localizedMessage ?: "unsupported format"}"
                                            releaseAudioPlayer()
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = if (isAudioPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isAudioPlaying) "Stop playback" else "Play audio"
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isAudioPlaying) "Stop Playback" else "Play Voice Memo")
                            }
                        }
                        entry.category == "document" -> {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Text(
                                    String(previewBytes!!, Charsets.UTF_8).take(1200),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                        else -> Text("Decompressed ${formatBytes(previewBytes!!.size.toLong())} safely in memory.")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    releaseAudioPlayer()
                    previewEntry = null
                    previewBytes = null
                    previewError = null
                }) { Text("Close") }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OsAppHeader(
            appId = OsAppId.FILES,
            subtitle = "ZIP Storage • Path: $currentFolder",
            onHomeRecents = {
                if (currentFolder != "/") currentFolder = "/" else viewModel.goHomeRecents()
            }
        ) {
            IconButton(onClick = { showNewFolderDialog = true }) {
                Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New folder")
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            // ZIP Compression Savings Hero Card
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, PrivacyEmerald.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("ZIP Vault Storage", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${formatBytes(st.totalCompressedBytes)} stored (was ${formatBytes(st.totalOriginalBytes)})",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(color = PrivacyEmerald.copy(alpha = 0.18f), shape = RoundedCornerShape(50)) {
                            Text(
                                "${st.totalSavedPercent}% Saved",
                                style = MaterialTheme.typography.labelMedium,
                                color = PrivacyEmerald,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = {
                            if (st.totalOriginalBytes <= 0L) 0f
                            else (st.totalCompressedBytes.toFloat() / st.totalOriginalBytes.toFloat()).coerceIn(0f, 1f)
                        },
                        color = PrivacyEmerald,
                        trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(50))
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilledTonalButton(
                            onClick = {
                                mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("vault_import_media_button")
                        ) {
                            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Photo/Video")
                        }
                        OutlinedButton(
                            onClick = { docPicker.launch(arrayOf("*/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("vault_import_file_button")
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Any File")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (currentFolder != "/") {
                TextButton(onClick = { currentFolder = "/" }) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Back to / (Root Vault)")
                }
            }

            if (visibleEntries.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.FolderZip, contentDescription = null, tint = PrivacyEmerald, modifier = Modifier.size(34.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("This vault folder is empty", style = MaterialTheme.typography.titleMedium)
                        Text("Import photos, videos, or files — they're zipped automatically.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(visibleEntries, key = { it.id }) { entry ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable {
                                    if (entry.isFolder) {
                                        currentFolder = if (currentFolder == "/") "/${entry.name}" else "$currentFolder/${entry.name}"
                                    } else {
                                        previewEntry = entry
                                        previewBytes = null
                                        previewError = null
                                        scope.launch {
                                            viewModel.decompressVaultEntry(entry)
                                                .onSuccess { previewBytes = it }
                                                .onFailure { previewError = it.localizedMessage ?: "Decompression failed" }
                                        }
                                    }
                                },
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val icon = when {
                                    entry.isFolder -> Icons.Rounded.Folder
                                    entry.category == "photo" -> Icons.Rounded.Image
                                    entry.category == "video" -> Icons.Rounded.Videocam
                                    entry.category == "audio" -> Icons.Rounded.GraphicEq
                                    entry.category == "document" -> Icons.Rounded.Description
                                    else -> Icons.Rounded.FolderZip
                                }
                                val tint = if (entry.isFolder) AlertAmber else PrivacyEmerald
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(tint.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(icon, contentDescription = entry.category, tint = tint, modifier = Modifier.size(21.dp))
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        if (entry.isFolder) "Vault folder"
                                        else "${formatBytes(entry.compressedBytes)} zip • -${entry.savedPercent}%${if (entry.encrypted) " • AES-256" else ""}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { viewModel.deleteVaultEntry(entry) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete ${entry.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
