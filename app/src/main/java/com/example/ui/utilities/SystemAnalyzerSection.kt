package com.example.ui.utilities

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.formatBytes
import com.example.ui.theme.AlertAmber
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PrivacyEmerald
import com.example.ui.theme.ThreatCrimson
import com.example.viewmodel.ExperimentOsUiState
import com.example.viewmodel.ExperimentOsViewModel
import java.util.Locale

@Composable
fun StorageBatteryAnalyzerTab(st: ExperimentOsUiState, viewModel: ExperimentOsViewModel) {
    LaunchedEffect(Unit) {
        viewModel.runSystemAnalysis()
    }

    val report = st.analysisReport

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Storage, contentDescription = null, tint = PrivacyEmerald, modifier = Modifier.size(20.dp))
                            Text("Storage Analyzer", style = MaterialTheme.typography.titleMedium)
                        }
                        IconButton(
                            onClick = viewModel::runSystemAnalysis,
                            modifier = Modifier.testTag("refresh_storage_analysis_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Rescan storage", modifier = Modifier.size(18.dp))
                        }
                    }

                    if (st.analyzerBusy && report == null) {
                        Spacer(modifier = Modifier.height(14.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else if (report != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val pct = (report.deviceUsedFraction * 100f).toInt()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "${formatBytes(report.deviceUsedBytes)} used ($pct%)",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                "${formatBytes(report.deviceFreeBytes)} free",
                                style = MaterialTheme.typography.labelMedium,
                                color = PrivacyEmerald
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(report.deviceUsedFraction.coerceIn(0.02f, 1f))
                                    .clip(RoundedCornerShape(50))
                                    .background(if (pct > 88) ThreatCrimson else if (pct > 75) AlertAmber else PrivacyEmerald)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            "Experiment OS Footprint: ${formatBytes(report.osDataBytes)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        report.categories.forEach { cat ->
                            val frac = if (report.osDataBytes <= 0L) 0f else (cat.bytes.toFloat() / report.osDataBytes.toFloat()).coerceIn(0f, 1f)
                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${cat.label} (${cat.count})", style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        formatBytes(cat.bytes),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                ) {
                                    if (frac > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth(frac.coerceAtLeast(0.03f))
                                                .clip(RoundedCornerShape(50))
                                                .background(MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        FilledTonalButton(
                            onClick = viewModel::clearAppCacheNow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("clear_app_cache_button")
                        ) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Clear Temporary Cache (${formatBytes(report.cacheBytes)})")
                        }
                    }
                }
            }
        }

        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = PrivacyEmerald, modifier = Modifier.size(20.dp))
                        Text("Battery Diagnostics", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    if (report == null) {
                        Text("Scanning battery telemetry...", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        val b = report.battery
                        AnalyzerStatRow("Charge Level", "${b.percent}%")
                        AnalyzerStatRow("Power State", b.chargingLabel)
                        AnalyzerStatRow("Battery Health", b.healthLabel)
                        AnalyzerStatRow("Temperature", String.format(Locale.US, "%.1f °C", b.temperatureC))
                        AnalyzerStatRow("Voltage", if (b.voltageMv > 0) "${b.voltageMv} mV" else "Unavailable")
                        AnalyzerStatRow("Chemistry", b.technology)
                    }
                }
            }
        }

        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.HealthAndSafety, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Text("Stability & Diagnostics", style = MaterialTheme.typography.titleMedium)
                        }
                        if (st.lastCrashRecord != null) {
                            TextButton(onClick = viewModel::clearLastCrashRecord) { Text("Clear") }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    val crash = st.lastCrashRecord
                    if (crash == null) {
                        Text(
                            "Clean session — no local runtime errors recorded.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PrivacyEmerald
                        )
                    } else {
                        Text(
                            crash.summary,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = AlertAmber
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyzerStatRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
