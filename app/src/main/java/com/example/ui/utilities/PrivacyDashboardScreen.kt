package com.example.ui.utilities

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.*
import com.example.ui.components.formatBytes
import com.example.ui.components.formatRelative
import com.example.ui.theme.AlertAmber
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PrivacyEmerald
import com.example.ui.theme.ThreatCrimson
import com.example.viewmodel.ExperimentOsUiState
import com.example.viewmodel.ExperimentOsViewModel
import java.util.Locale

private enum class PrivacySection(val label: String, val icon: ImageVector) {
    OVERVIEW("All", Icons.Rounded.Shield),
    ENCRYPTION("Encryption", Icons.Rounded.Lock),
    TRACKERS("Trackers", Icons.Rounded.Radar),
    AUDIT("Audit Log", Icons.Rounded.FactCheck)
}

private enum class AuditFilter(val label: String) {
    ALL("All"),
    ENCRYPTION("Encryption"),
    TRACKERS("Trackers"),
    VPN("VPN"),
    PERMISSIONS("Permissions"),
    SYSTEM("System")
}

@Composable
fun PrivacyDashboardScreen(
    st: ExperimentOsUiState,
    viewModel: ExperimentOsViewModel
) {
    val context = LocalContext.current
    var section by remember { mutableStateOf(PrivacySection.OVERVIEW) }
    var auditFilter by remember { mutableStateOf(AuditFilter.ALL) }

    val permissionItems = remember(
        st.vpnState.running,
        st.accessibilityConnected,
        st.deviceCapabilities,
        st.imeEnabled,
        st.imeSelected
    ) {
        PermissionAuditHelper.probe(context, st.vpnState.running)
    }

    val filteredEvents = remember(st.privacyEvents, auditFilter) {
        when (auditFilter) {
            AuditFilter.ALL -> st.privacyEvents
            AuditFilter.ENCRYPTION -> st.privacyEvents.filter {
                it.type.contains("ENCRYPT", true) || it.type.contains("ZIP", true) || it.type.contains("LOCK", true)
            }
            AuditFilter.TRACKERS -> st.privacyEvents.filter {
                it.type.contains("TRACKER", true) || it.type.contains("OFFLINE", true) || it.type.contains("CLIPBOARD", true)
            }
            AuditFilter.VPN -> st.privacyEvents.filter { it.type.contains("VPN", true) }
            AuditFilter.PERMISSIONS -> st.privacyEvents.filter {
                it.type.contains("PERM", true) || it.type.contains("OVERLAY", true) || it.type.contains("ACCESS", true)
            }
            AuditFilter.SYSTEM -> st.privacyEvents.filter {
                it.type.contains("PRESET", true) || it.type.contains("WEBAPP", true) || it.type.contains("APK", true)
            }
        }
    }

    val grantedCount = permissionItems.count { it.granted }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("privacy_dashboard_screen")
    ) {
        // Material You Animated Shield Score Hero Card
        item {
            PrivacyHeroGaugeCard(
                score = st.privacyScore,
                preset = st.settings.privacyPreset,
                hardwareReady = st.hardwareKeyReady,
                keyFingerprint = st.keyFingerprint,
                vpnRunning = st.vpnState.running,
                blockedCount = st.blockedTrackersSession + st.vpnState.trackersBlocked,
                grantedPermissions = grantedCount,
                totalPermissions = permissionItems.size,
                onSelectPreset = viewModel::applyPrivacyPreset
            )
        }

        // Sleek Pill Section Switcher
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PrivacySection.entries.forEach { s ->
                    val selected = section == s
                    FilterChip(
                        selected = selected,
                        onClick = {
                            section = s
                            viewModel.refreshTelemetry()
                        },
                        leadingIcon = {
                            Icon(
                                s.icon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(s.label) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("privacy_section_${s.name.lowercase(Locale.US)}")
                    )
                }
            }
        }

        // Quick readiness banner if Floating Back/Shade Pill cannot show over other apps yet
        if (!st.deviceCapabilities.canDrawOverlays && !st.accessibilityConnected) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = AlertAmber.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, AlertAmber.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Layers,
                                contentDescription = null,
                                tint = AlertAmber,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                "Enable Floating Back & Shade Bar",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Grant Display Over Apps or enable Accessibility so Experiment OS keeps its floating Back/History arrow and Control Shade handle visible over third-party apps.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = {
                                    viewModel.logPrivacyEvent("PERMISSION_PROMPT", "Opened Display Over Apps settings")
                                    ExperimentOsBackBarService.openOverlaySettings(context)
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Grant Overlay") }
                            OutlinedButton(
                                onClick = {
                                    viewModel.logPrivacyEvent("PERMISSION_PROMPT", "Opened Accessibility settings")
                                    ExperimentOsAccessibilityService.openAccessibilitySettings(context)
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Accessibility") }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Blocked by \"Restricted setting\"? Open App Info → ⋮ → Allow restricted settings.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { OsResetHelper.openAppInfoSettings(context) },
                                modifier = Modifier.testTag("privacy_open_app_info_button")
                            ) {
                                Text("App Info")
                            }
                        }
                    }
                }
            }
        }

        // Granular Data Encryption Section
        if (section == PrivacySection.OVERVIEW || section == PrivacySection.ENCRYPTION) {
            item {
                DashboardCard(
                    title = "Granular Data Encryption",
                    subtitle = "Hardware-backed AES-256-GCM controls per data category",
                    icon = Icons.Rounded.EnhancedEncryption,
                    accent = PrivacyEmerald
                ) {
                    DashboardSwitchRow(
                        title = "Master AES-256-GCM Vault",
                        subtitle = if (st.settings.encryptionEnabled) "All enabled categories are sealed with your Keystore key" else "Warning: Local encryption paused",
                        checked = st.settings.encryptionEnabled,
                        onCheckedChange = { enabled ->
                            viewModel.updateSettings { s -> s.copy(encryptionEnabled = enabled) }
                            viewModel.logPrivacyEvent(
                                "ENCRYPTED_TOGGLE",
                                "Master AES-256 encryption turned ${if (enabled) "ON" else "OFF"}"
                            )
                        },
                        testTag = "privacy_master_encryption_switch"
                    )

                    AnimatedVisibility(visible = st.settings.encryptionEnabled) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            DashboardSwitchRow(
                                title = "Notes & Journal",
                                subtitle = "${st.notes.size} notes encrypted at rest",
                                checked = st.settings.encryptNotes,
                                onCheckedChange = { v ->
                                    viewModel.updateSettings { s -> s.copy(encryptNotes = v) }
                                    viewModel.logPrivacyEvent("ENCRYPTED_POLICY", "Notes encryption set to ${if (v) "ON" else "OFF"}")
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            DashboardSwitchRow(
                                title = "Docs & Spreadsheets",
                                subtitle = "${st.docs.size} docs • ${st.sheets.size} workbooks",
                                checked = st.settings.encryptDocsSheets,
                                onCheckedChange = { v ->
                                    viewModel.updateSettings { s -> s.copy(encryptDocsSheets = v) }
                                    viewModel.logPrivacyEvent("ENCRYPTED_POLICY", "Docs & Sheets encryption set to ${if (v) "ON" else "OFF"}")
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            DashboardSwitchRow(
                                title = "ZIP File Vault",
                                subtitle = "${st.vaultEntries.count { !it.isFolder }} archived files",
                                checked = st.settings.encryptVaultFiles,
                                onCheckedChange = { v ->
                                    viewModel.updateSettings { s -> s.copy(encryptVaultFiles = v) }
                                    viewModel.logPrivacyEvent("ENCRYPTED_POLICY", "File Vault encryption set to ${if (v) "ON" else "OFF"}")
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            DashboardSwitchRow(
                                title = "Voice Memos & Audio",
                                subtitle = "${st.vaultEntries.count { !it.isFolder && it.category == "audio" }} memos inside /Audio",
                                checked = st.settings.encryptAudioMemos,
                                onCheckedChange = { v ->
                                    viewModel.updateSettings { s -> s.copy(encryptAudioMemos = v) }
                                    viewModel.logPrivacyEvent("ENCRYPTED_POLICY", "Voice Memo encryption set to ${if (v) "ON" else "OFF"}")
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            DashboardSwitchRow(
                                title = "Photos & Gallery Media",
                                subtitle = "${st.vaultEntries.count { !it.isFolder && (it.category == "photo" || it.category == "video") }} media items",
                                checked = st.settings.encryptMediaFiles,
                                onCheckedChange = { v ->
                                    viewModel.updateSettings { s -> s.copy(encryptMediaFiles = v) }
                                    viewModel.logPrivacyEvent("ENCRYPTED_POLICY", "Media encryption set to ${if (v) "ON" else "OFF"}")
                                }
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    DashboardSwitchRow(
                        title = "ZIP Deflate Compression",
                        subtitle = "Saved ${formatBytes(st.totalSavedBytes)} (${st.totalSavedPercent}%) locally",
                        checked = st.settings.zipCompressionEnabled,
                        onCheckedChange = { viewModel.updateSettings { s -> s.copy(zipCompressionEnabled = it) } }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    DashboardSwitchRow(
                        title = "Screenshot & Recents Blur (FLAG_SECURE)",
                        subtitle = "Blocks screenshots & screen capture of Experiment OS",
                        checked = st.settings.screenshotProtection,
                        onCheckedChange = { v ->
                            viewModel.updateSettings { s -> s.copy(screenshotProtection = v) }
                            viewModel.logPrivacyEvent("PERMISSION_POLICY", "Screenshot protection ${if (v) "enabled" else "disabled"}")
                        }
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Clipboard Auto-Clear Timer", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Off", 10 to "10s", 30 to "30s", 60 to "60s").forEach { (sec, label) ->
                            FilterChip(
                                selected = st.settings.clipboardClearSeconds == sec,
                                onClick = { viewModel.updateSettings { s -> s.copy(clipboardClearSeconds = sec) } },
                                label = { Text(label) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }
                }
            }
        }

        // Real-Time User Tracking Protection Section
        if (section == PrivacySection.OVERVIEW || section == PrivacySection.TRACKERS) {
            item {
                DashboardCard(
                    title = "Real-Time Tracking Protection",
                    subtitle = "On-device DNS filtering & web anti-tracking shields",
                    icon = Icons.Rounded.Radar,
                    accent = MaterialTheme.colorScheme.primary
                ) {
                    // Shield DNS VPN Header Block
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (st.vpnState.running) PrivacyEmerald.copy(alpha = 0.14f)
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            1.dp,
                            if (st.vpnState.running) PrivacyEmerald.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            DashboardSwitchRow(
                                title = if (st.vpnState.running) "Shield DNS VPN Active" else "Shield DNS VPN Paused",
                                subtitle = "Inspected: ${st.vpnState.dnsQueriesInspected} • Blocked: ${st.vpnState.trackersBlocked}",
                                checked = st.vpnState.running,
                                onCheckedChange = { enable ->
                                    if (enable) viewModel.requestStartShieldVpn()
                                    else viewModel.stopShieldVpn()
                                },
                                testTag = "privacy_vpn_switch"
                            )
                            st.vpnState.lastBlockedDomain?.let { last ->
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "Last blocked: $last",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = PrivacyEmerald,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                DnsProvider.entries.forEach { provider ->
                                    FilterChip(
                                        selected = st.settings.dnsProvider == provider,
                                        onClick = { viewModel.setDnsProvider(provider) },
                                        label = { Text("${provider.label} (${provider.ip})") },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("dns_chip_${provider.name.lowercase(Locale.US)}")
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Live Activity Sparkline Bar Chart
                    TrackerActivityChart(
                        events = st.privacyEvents,
                        totalBlocked = st.blockedTrackersSession + st.vpnState.trackersBlocked
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    DashboardSwitchRow(
                        title = "Block Web Trackers",
                        subtitle = "Stops known ad & analytics domains (${st.blockedTrackersSession} blocked in browser)",
                        checked = st.settings.blockTrackers,
                        onCheckedChange = { v ->
                            viewModel.updateSettings { s -> s.copy(blockTrackers = v) }
                            viewModel.logPrivacyEvent("TRACKER_POLICY", "Web tracker blocker ${if (v) "enabled" else "paused"}")
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    DashboardSwitchRow(
                        title = "Block 3rd-Party Cookies",
                        subtitle = "Isolates cross-site tracking cookies inside Shield Web",
                        checked = st.settings.blockThirdPartyCookies,
                        onCheckedChange = { viewModel.updateSettings { s -> s.copy(blockThirdPartyCookies = it) } }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    DashboardSwitchRow(
                        title = "HTTPS-Only Upgrade",
                        subtitle = "Forces encrypted HTTPS connections automatically",
                        checked = st.settings.browserHttpsOnly,
                        onCheckedChange = { viewModel.updateSettings { s -> s.copy(browserHttpsOnly = it) } }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    DashboardSwitchRow(
                        title = "Send DNT & Global Privacy Control",
                        subtitle = "Attaches DNT: 1 and Sec-GPC: 1 headers",
                        checked = st.settings.browserDntGpc,
                        onCheckedChange = { viewModel.updateSettings { s -> s.copy(browserDntGpc = it) } }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    DashboardSwitchRow(
                        title = "Allow Browser JavaScript",
                        subtitle = "Disable for maximum anti-fingerprinting hardening",
                        checked = st.settings.browserJavaScript,
                        onCheckedChange = { viewModel.updateSettings { s -> s.copy(browserJavaScript = it) } }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    DashboardSwitchRow(
                        title = "Ria Offline-Only Gate",
                        subtitle = "Keeps all assistant queries 100% local on-device",
                        checked = st.settings.riaOfflineOnly,
                        onCheckedChange = { v ->
                            viewModel.updateSettings { s -> s.copy(riaOfflineOnly = v) }
                            viewModel.logPrivacyEvent("RIA_OFFLINE_GATE", "Ria offline gate ${if (v) "enabled" else "disabled"}")
                        }
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Ria Cloud AI Engine", style = MaterialTheme.typography.labelLarge)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        RiaAiEngine.entries.forEach { engine ->
                            FilterChip(
                                selected = st.settings.riaAiEngine == engine,
                                onClick = { viewModel.updateSettings { s -> s.copy(riaAiEngine = engine) } },
                                label = { Text(engine.label) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("ria_engine_${engine.name.lowercase(Locale.US)}")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        if (st.gemmaKeyConfigured) {
                            "GEMINI_API_KEY configured via Secrets panel for Gemma 4 31B. Firebase AI Logic remains keyless."
                        } else {
                            "Firebase AI Logic runs keyless. To enable Gemma 4 31B, set GEMINI_API_KEY in AI Studio Secrets (never in source code)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (st.gemmaKeyConfigured) PrivacyEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Permission Audit Matrix & Chronological Timeline
        if (section == PrivacySection.OVERVIEW || section == PrivacySection.AUDIT) {
            item {
                DashboardCard(
                    title = "Permission Audit Matrix",
                    subtitle = "$grantedCount of ${permissionItems.size} permissions active • Live Android probe",
                    icon = Icons.Rounded.AdminPanelSettings,
                    accent = AlertAmber
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        permissionItems.forEach { perm ->
                            PermissionAuditRow(
                                item = perm,
                                onAction = {
                                    viewModel.logPrivacyEvent(
                                        "PERMISSION_MANAGE",
                                        "Opened settings for ${perm.permissionKey}"
                                    )
                                    if (perm.actionType == PermissionActionType.VPN_REQUEST) {
                                        if (st.vpnState.running) viewModel.stopShieldVpn()
                                        else viewModel.requestStartShieldVpn()
                                    } else {
                                        PermissionAuditHelper.openAction(context, perm.actionType)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Audit Timeline (${filteredEvents.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row {
                        if (filteredEvents.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    val report = filteredEvents.take(40).joinToString("\n") {
                                        "[${it.type}] ${it.detail} (${formatRelative(it.timestampMs)})"
                                    }
                                    viewModel.copyWithAutoClear("Privacy Audit Log", report)
                                }
                            ) { Text("Export") }
                            TextButton(onClick = viewModel::clearPrivacyLog) { Text("Clear") }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AuditFilter.entries.forEach { f ->
                        FilterChip(
                            selected = auditFilter == f,
                            onClick = { auditFilter = f },
                            label = { Text(f.label) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                    }
                }
            }

            if (filteredEvents.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = PrivacyEmerald,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("No audit entries match this filter", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Encryption writes, blocked trackers, VPN toggles, and permission changes appear here in real time.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredEvents.take(35), key = { it.id }) { ev ->
                    val badgeTint = when {
                        ev.type.contains("TRACKER") -> MaterialTheme.colorScheme.primary
                        ev.type.contains("VPN") -> PrivacyEmerald
                        ev.type.contains("ENCRYPT") || ev.type.contains("ZIP") -> PrivacyEmerald
                        ev.type.contains("PERM") -> AlertAmber
                        else -> MaterialTheme.colorScheme.secondary
                    }
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(badgeTint)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ev.detail, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    ev.type,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = badgeTint
                                )
                            }
                            Text(
                                formatRelative(ev.timestampMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(20.dp)) }
    }
}

@Composable
private fun PrivacyHeroGaugeCard(
    score: Int,
    preset: PrivacyPreset,
    hardwareReady: Boolean,
    keyFingerprint: String,
    vpnRunning: Boolean,
    blockedCount: Int,
    grantedPermissions: Int,
    totalPermissions: Int,
    onSelectPreset: (PrivacyPreset) -> Unit
) {
    val animatedProgress by animateFloatAsState(
        targetValue = (score / 100f).coerceIn(0f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "privacy_score_arc"
    )
    val scoreColor = when {
        score >= 85 -> PrivacyEmerald
        score >= 65 -> MaterialTheme.colorScheme.primary
        else -> AlertAmber
    }
    val primaryColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, scoreColor.copy(alpha = 0.45f)),
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            scoreColor.copy(alpha = 0.16f),
                            Color.Transparent
                        ),
                        radius = 480f
                    )
                )
                .padding(18.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Animated Canvas Ring Gauge
                    Box(
                        modifier = Modifier.size(92.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 9.dp.toPx()
                            val inset = stroke / 2f
                            val arcSize = Size(size.width - stroke, size.height - stroke)
                            drawArc(
                                color = trackColor,
                                startAngle = 135f,
                                sweepAngle = 270f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                            drawArc(
                                brush = Brush.sweepGradient(listOf(primaryColor, scoreColor, PrivacyEmerald)),
                                startAngle = 135f,
                                sweepAngle = 270f * animatedProgress,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$score",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = scoreColor
                            )
                            Text(
                                text = "SHIELD",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Privacy Dashboard",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (hardwareReady) "Keystore AES-256 • $keyFingerprint" else "Local AES-256 • $keyFingerprint",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = PrivacyEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MiniHeroPill(if (vpnRunning) "VPN On" else "VPN Off", if (vpnRunning) PrivacyEmerald else AlertAmber)
                            MiniHeroPill("$blockedCount blocked", MaterialTheme.colorScheme.primary)
                            MiniHeroPill("$grantedPermissions/$totalPermissions perms", MaterialTheme.colorScheme.secondary)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Segmented Protection Preset Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PrivacyPreset.entries.forEach { p ->
                        val selected = preset == p
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .clickable { onSelectPreset(p) }
                                .testTag("preset_${p.name.lowercase(Locale.US)}"),
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            shape = RoundedCornerShape(50)
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    p.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    preset.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MiniHeroPill(label: String, tint: Color) {
    Surface(
        color = tint.copy(alpha = 0.16f),
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = tint,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun TrackerActivityChart(events: List<PrivacyEvent>, totalBlocked: Int) {
    val buckets = remember(events) {
        val now = System.currentTimeMillis()
        val counts = IntArray(6)
        val bucketMs = 10 * 60_000L
        events.forEach { ev ->
            val isBlock = ev.type.contains("TRACKER") || ev.type.contains("VPN") || ev.type.contains("OFFLINE")
            if (isBlock) {
                val age = (now - ev.timestampMs).coerceAtLeast(0L)
                val idx = (5 - (age / bucketMs).toInt()).coerceIn(0, 5)
                counts[idx]++
            }
        }
        counts.toList()
    }
    val maxVal = (buckets.maxOrNull() ?: 0).coerceAtLeast(1)
    val barColor = MaterialTheme.colorScheme.primary
    val bgTrack = MaterialTheme.colorScheme.surfaceContainerHighest

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Live Protection Activity", style = MaterialTheme.typography.labelLarge)
                Text(
                    "$totalBlocked blocked",
                    style = MaterialTheme.typography.labelSmall,
                    color = PrivacyEmerald,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
            ) {
                val gap = 10.dp.toPx()
                val barWidth = (size.width - gap * 5) / 6f
                buckets.forEachIndexed { idx, value ->
                    val x = idx * (barWidth + gap)
                    drawRoundRect(
                        color = bgTrack,
                        topLeft = Offset(x, 0f),
                        size = Size(barWidth, size.height),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                    val fraction = (value.toFloat() / maxVal.toFloat()).coerceIn(0.12f, 1f)
                    val barH = if (value == 0) 5.dp.toPx() else size.height * fraction
                    drawRoundRect(
                        color = if (value == 0) barColor.copy(alpha = 0.25f) else PrivacyEmerald,
                        topLeft = Offset(x, size.height - barH),
                        size = Size(barWidth, barH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("-50m", "-40m", "-30m", "-20m", "-10m", "Now").forEach { label ->
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionAuditRow(
    item: PermissionAuditItem,
    onAction: () -> Unit
) {
    val riskColor = when (item.risk) {
        PermissionRisk.HIGH -> ThreatCrimson
        PermissionRisk.MEDIUM -> AlertAmber
        PermissionRisk.LOW -> PrivacyEmerald
    }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        color = riskColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            item.risk.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = riskColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
                Text(
                    item.permissionKey,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    item.rationale,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Surface(
                    color = if (item.granted) PrivacyEmerald.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        item.statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.granted) PrivacyEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                TextButton(
                    onClick = onAction,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(if (item.granted) "Manage" else "Allow")
                }
            }
        }
    }
}

@Composable
private fun DashboardCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.36f)),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                }
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun DashboardSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }
}
