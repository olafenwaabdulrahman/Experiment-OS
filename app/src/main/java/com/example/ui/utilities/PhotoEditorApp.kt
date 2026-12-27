package com.example.ui.utilities

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorMatrix as AndroidColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.OsAppId
import com.example.ui.components.OsAppHeader
import com.example.ui.theme.PrivacyEmerald
import com.example.viewmodel.ExperimentOsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class PhotoPreset(val label: String, val brightness: Float, val contrast: Float, val saturation: Float) {
    ORIGINAL("Original", 0f, 1f, 1f),
    VIVID("Vivid", 10f, 1.18f, 1.45f),
    NOIR("Noir", -10f, 1.35f, 0f),
    FADE("Fade", 20f, 0.88f, 0.72f),
    CRISP("Crisp", 5f, 1.25f, 1.12f)
}

@Composable
fun PhotoEditorApp(viewModel: ExperimentOsViewModel) {
    val context = LocalContext.current
    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(1f) }
    var saturation by remember { mutableFloatStateOf(1f) }
    var rotationDeg by remember { mutableFloatStateOf(0f) }
    var selectedPreset by remember { mutableStateOf(PhotoPreset.ORIGINAL) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)?.let {
                        sourceBitmap = it
                        rotationDeg = 0f
                    }
                }
            } catch (_: Exception) {
                viewModel.showToast("Could not load selected photo")
            }
        }
    }

    val colorMatrixArray = remember(brightness, contrast, saturation) {
        buildFilterArray(brightness, contrast, saturation)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OsAppHeader(
            appId = OsAppId.PHOTO_EDITOR,
            subtitle = "Offline Editor • Exports to ZIP Vault",
            onHomeRecents = viewModel::goHomeRecents
        ) {
            IconButton(
                onClick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.testTag("photo_pick_button")
            ) {
                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = "Pick photo")
            }
            IconButton(onClick = { rotationDeg = (rotationDeg + 90f) % 360f }) {
                Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = "Rotate 90 degrees")
            }
            IconButton(onClick = {
                brightness = 0f
                contrast = 1f
                saturation = 1f
                rotationDeg = 0f
                selectedPreset = PhotoPreset.ORIGINAL
            }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reset adjustments")
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live Preview Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                contentAlignment = Alignment.Center
            ) {
                val bmp = sourceBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Photo preview",
                        contentScale = ContentScale.Fit,
                        colorFilter = ColorFilter.colorMatrix(ColorMatrix(colorMatrixArray)),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { rotationZ = rotationDeg }
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            Icons.Rounded.AddPhotoAlternate,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "No photo loaded yet",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "Pick an image from your device to edit offline and export to your encrypted vault.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(
                            onClick = {
                                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.testTag("photo_empty_pick_button")
                        ) {
                            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Choose Photo")
                        }
                    }
                }
            }

            // Filter presets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PhotoPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = selectedPreset == preset,
                        onClick = {
                            selectedPreset = preset
                            brightness = preset.brightness
                            contrast = preset.contrast
                            saturation = preset.saturation
                        },
                        label = { Text(preset.label) }
                    )
                }
            }

            // Sliders Card
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Brightness (${brightness.toInt()})", style = MaterialTheme.typography.labelLarge)
                    Slider(value = brightness, onValueChange = { brightness = it }, valueRange = -80f..80f)

                    Text("Contrast (${String.format(Locale.US, "%.2f", contrast)})", style = MaterialTheme.typography.labelLarge)
                    Slider(value = contrast, onValueChange = { contrast = it }, valueRange = 0.5f..1.8f)

                    Text("Saturation (${String.format(Locale.US, "%.2f", saturation)})", style = MaterialTheme.typography.labelLarge)
                    Slider(value = saturation, onValueChange = { saturation = it }, valueRange = 0f..2f)
                }
            }

            Button(
                onClick = {
                    val bmp = sourceBitmap ?: return@Button
                    val edited = renderEditedBitmap(bmp, colorMatrixArray, rotationDeg)
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    viewModel.saveBitmapToZipVault(edited, "edited_$stamp.jpg")
                },
                enabled = sourceBitmap != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("photo_save_zip_button"),
                colors = ButtonDefaults.buttonColors(containerColor = PrivacyEmerald, contentColor = MaterialTheme.colorScheme.onSecondary)
            ) {
                Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Compress & Save to ZIP Vault")
            }
        }
    }
}

private fun buildFilterArray(brightness: Float, contrast: Float, saturation: Float): FloatArray {
    val satMatrix = AndroidColorMatrix().apply { setSaturation(saturation) }
    val scale = contrast
    val translate = (-0.5f * scale + 0.5f) * 255f + brightness
    val bcMatrix = AndroidColorMatrix(
        floatArrayOf(
            scale, 0f, 0f, 0f, translate,
            0f, scale, 0f, 0f, translate,
            0f, 0f, scale, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        )
    )
    satMatrix.postConcat(bcMatrix)
    return satMatrix.array
}

private fun renderEditedBitmap(source: Bitmap, matrixArray: FloatArray, rotationDeg: Float): Bitmap {
    val maxDim = 1280f
    val ratio = minOf(1f, maxDim / maxOf(source.width, source.height))
    val scaledW = (source.width * ratio).toInt().coerceAtLeast(1)
    val scaledH = (source.height * ratio).toInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(source, scaledW, scaledH, true)

    val filtered = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(filtered)
    val paint = Paint().apply {
        colorFilter = ColorMatrixColorFilter(AndroidColorMatrix(matrixArray))
    }
    canvas.drawBitmap(scaled, 0f, 0f, paint)

    if (rotationDeg % 360f == 0f) return filtered
    val rotMatrix = Matrix().apply { postRotate(rotationDeg) }
    return Bitmap.createBitmap(filtered, 0, 0, filtered.width, filtered.height, rotMatrix, true)
}
