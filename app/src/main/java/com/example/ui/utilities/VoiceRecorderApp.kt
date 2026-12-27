package com.example.ui.utilities

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.core.OsAppId
import com.example.core.VaultEntry
import com.example.ui.components.OsAppHeader
import com.example.ui.components.formatBytes
import com.example.ui.components.formatRelative
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PrivacyEmerald
import com.example.ui.theme.ThreatCrimson
import com.example.viewmodel.ExperimentOsViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VoiceRecorderApp(viewModel: ExperimentOsViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val st by viewModel.state.collectAsState()

    var hasAudioPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    var isRecording by remember { mutableStateOf(false) }
    var isPaused by remember { mutableStateOf(false) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var amplitudeBars by remember { mutableStateOf(List(24) { 0.1f }) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var currentFile by remember { mutableStateOf<File?>(null) }

    var playingEntryId by remember { mutableStateOf<String?>(null) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var playbackTempFile by remember { mutableStateOf<File?>(null) }

    val audioEntries = remember(st.vaultEntries) {
        st.vaultEntries.filter { !it.isFolder && it.category == "audio" }
    }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPerm = granted
        if (!granted) viewModel.showToast("Microphone permission required to record audio")
    }

    fun releasePlayer() {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        playingEntryId = null
        playbackTempFile?.delete()
        playbackTempFile = null
    }

    fun stopAndSaveRecording() {
        val file = currentFile
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        isRecording = false
        isPaused = false
        elapsedSec = 0
        amplitudeBars = List(24) { 0.1f }

        if (file != null && file.exists() && file.length() > 128L) {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val bytes = try { file.readBytes() } catch (_: Exception) { ByteArray(0) }
            if (bytes.size > 128) {
                viewModel.saveAudioBytesToVault("Memo_$stamp.m4a", bytes)
            } else {
                viewModel.showToast("Could not read recorded audio bytes")
            }
        } else if (file != null) {
            viewModel.showToast("Recording too short or mic returned empty audio")
        }
        try { file?.delete() } catch (_: Exception) {}
        currentFile = null
    }

    DisposableEffect(Unit) {
        onDispose {
            try { recorder?.release() } catch (_: Exception) {}
            currentFile?.delete()
            releasePlayer()
        }
    }

    LaunchedEffect(isRecording, isPaused) {
        if (isRecording && !isPaused) {
            var tick = 0
            while (isRecording && !isPaused) {
                delay(120L)
                tick++
                if (tick % 8 == 0) elapsedSec++
                val amp = try {
                    ((recorder?.maxAmplitude ?: 0) / 32767f).coerceIn(0.08f, 1f)
                } catch (_: Exception) {
                    0.1f
                }
                amplitudeBars = (amplitudeBars.drop(1) + amp)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OsAppHeader(
            appId = OsAppId.RECORDER,
            subtitle = "${audioEntries.size} encrypted recording(s)",
            onHomeRecents = viewModel::navigateBackHistory
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Recorder Deck
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    if (isRecording) ThreatCrimson.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val mins = elapsedSec / 60
                    val secs = elapsedSec % 60
                    Text(
                        text = String.format(Locale.US, "%02d:%02d", mins, secs),
                        style = MaterialTheme.typography.displaySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = if (isRecording && !isPaused) ThreatCrimson else MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = when {
                            isRecording && isPaused -> "Paused"
                            isRecording -> "Recording offline (AAC .m4a)..."
                            else -> "Tap Record to capture encrypted voice memo"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Live Waveform Bars
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally)
                    ) {
                        amplitudeBars.forEach { level ->
                            Box(
                                modifier = Modifier
                                    .width(5.dp)
                                    .height((level * 48f).dp.coerceAtLeast(6.dp))
                                    .clip(RoundedCornerShape(50))
                                    .background(if (isRecording) ThreatCrimson else PrivacyEmerald.copy(alpha = 0.55f))
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isRecording) {
                            FilledTonalIconButton(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                                        try {
                                            if (isPaused) {
                                                recorder?.resume()
                                                isPaused = false
                                            } else {
                                                recorder?.pause()
                                                isPaused = true
                                            }
                                        } catch (e: Exception) {
                                            viewModel.showToast("Could not toggle pause: ${e.localizedMessage ?: "error"}")
                                        }
                                    }
                                },
                                modifier = Modifier.size(52.dp).testTag("recorder_pause_button")
                            ) {
                                Icon(
                                    imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = if (isPaused) "Resume recording" else "Pause recording"
                                )
                            }
                        }

                        FilledIconButton(
                            onClick = {
                                if (!hasAudioPerm) {
                                    permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    return@FilledIconButton
                                }
                                if (isRecording) {
                                    stopAndSaveRecording()
                                } else {
                                    releasePlayer()
                                    val outFile = File(context.cacheDir, "rec_tmp_${System.currentTimeMillis()}.m4a")
                                    val startedRecorder = startAdaptiveMediaRecorder(context, outFile)
                                    if (startedRecorder != null) {
                                        currentFile = outFile
                                        recorder = startedRecorder
                                        elapsedSec = 0
                                        isPaused = false
                                        isRecording = true
                                    } else {
                                        try { outFile.delete() } catch (_: Exception) {}
                                        viewModel.showToast("Microphone unavailable or codec unsupported on this device")
                                    }
                                }
                            },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = if (isRecording) ThreatCrimson else MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.size(66.dp).testTag("recorder_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = if (isRecording) "Stop and save recording" else "Start recording",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }
            }

            Text(
                "Saved Voice Memos (${audioEntries.size})",
                style = MaterialTheme.typography.titleMedium
            )

            if (audioEntries.isEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Recordings are automatically compressed & encrypted into your offline ZIP Vault.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(audioEntries, key = { it.id }) { entry ->
                        val isPlaying = playingEntryId == entry.id
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                if (isPlaying) PrivacyEmerald else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        if (isPlaying) {
                                            releasePlayer()
                                        } else {
                                            releasePlayer()
                                            scope.launch {
                                                viewModel.decompressVaultEntry(entry)
                                                    .onSuccess { bytes ->
                                                        try {
                                                            val tmp = File(context.cacheDir, "play_tmp_${entry.id}.m4a")
                                                            tmp.writeBytes(bytes)
                                                            playbackTempFile = tmp
                                                            val mp = MediaPlayer().apply {
                                                                setDataSource(tmp.absolutePath)
                                                                setOnCompletionListener { releasePlayer() }
                                                                prepare()
                                                                start()
                                                            }
                                                            mediaPlayer = mp
                                                            playingEntryId = entry.id
                                                        } catch (e: Exception) {
                                                            viewModel.showToast("Playback error: ${e.localizedMessage ?: "error"}")
                                                            releasePlayer()
                                                        }
                                                    }
                                                    .onFailure {
                                                        viewModel.showToast("Could not decrypt audio memo")
                                                    }
                                            }
                                        }
                                    }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(PrivacyEmerald.copy(alpha = 0.18f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                            contentDescription = if (isPlaying) "Stop playback" else "Play recording",
                                            tint = PrivacyEmerald
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                                    Text(
                                        entry.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${formatBytes(entry.compressedBytes)} • ${formatRelative(entry.createdAtMs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (isPlaying) releasePlayer()
                                        viewModel.deleteVaultEntry(entry)
                                    }
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete recording", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun startAdaptiveMediaRecorder(context: android.content.Context, outFile: File): MediaRecorder? {
    val configs = listOf(
        Triple(MediaRecorder.AudioSource.MIC, 44100, 96000),
        Triple(MediaRecorder.AudioSource.MIC, 16000, 64000),
        Triple(MediaRecorder.AudioSource.DEFAULT, 16000, 32000)
    )
    for ((source, sampleRate, bitRate) in configs) {
        var candidate: MediaRecorder? = null
        try {
            candidate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            candidate.apply {
                setAudioSource(source)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(sampleRate)
                setAudioEncodingBitRate(bitRate)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            return candidate
        } catch (_: Exception) {
            try { candidate?.release() } catch (_: Exception) {}
        }
    }
    return null
}
