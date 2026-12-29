package com.example.ui.utilities

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.credentials.CredentialManager
import com.example.core.*
import com.example.ui.components.OsAppHeader
import com.example.ui.components.formatBytes
import com.example.ui.components.formatRelative
import com.example.ui.theme.*
import com.example.viewmodel.ExperimentOsUiState
import com.example.viewmodel.ExperimentOsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SettingsTab(val label: String) {
    PRIVACY("Privacy"),
    THEME("Theme"),
    SECURITY("Security"),
    STORAGE("Storage & Battery"),
    SYSTEM("Launcher & Root"),
    IMPORT("Import"),
    CLOUD("Updates & Backup")
}

@Composable
fun SettingsApp(viewModel: ExperimentOsViewModel) {
    val st by viewModel.state.collectAsState()
    var activeTab by remember { mutableStateOf(SettingsTab.PRIVACY) }

    LaunchedEffect(activeTab) {
        when (activeTab) {
            SettingsTab.SYSTEM -> viewModel.refreshTelemetry()
            SettingsTab.IMPORT -> viewModel.refreshInstalledApps()
            else -> Unit
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OsAppHeader(
            appId = OsAppId.SETTINGS,
            subtitle = "Shield ${st.privacyScore}/100 • ${st.settings.privacyPreset.label}",
            onHomeRecents = viewModel::goHomeRecents
        )

        // Horizontal Settings Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SettingsTab.entries.forEach { tab ->
                FilterChip(
                    selected = activeTab == tab,
                    onClick = { activeTab = tab },
                    label = { Text(tab.label) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("settings_tab_${tab.name.lowercase(Locale.US)}")
                )
            }
        }

        if (st.telemetry?.isDefaultHomeLauncher == true && activeTab != SettingsTab.SYSTEM) {
            Surface(
                color = ThreatCrimson.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, ThreatCrimson.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp)
                    .minimumInteractiveComponentSize()
                    .clickable { activeTab = SettingsTab.SYSTEM }
                    .testTag("home_launcher_safe_exit_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Home, contentDescription = null, tint = ThreatCrimson, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Active Default Home Launcher", style = MaterialTheme.typography.labelMedium, color = ThreatCrimson)
                        Text(
                            "Tap here to revoke permissions, factory reset, or remove Experiment OS.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = ThreatCrimson, modifier = Modifier.size(18.dp))
                }
            }
        }

        when (activeTab) {
            SettingsTab.PRIVACY -> PrivacyDashboardScreen(st, viewModel)
            SettingsTab.THEME -> ThemeStudioTab(st, viewModel)
            SettingsTab.SECURITY -> SecurityContactsTab(st, viewModel)
            SettingsTab.STORAGE -> StorageBatteryAnalyzerTab(st, viewModel)
            SettingsTab.SYSTEM -> SystemLauncherRootTab(st, viewModel)
            SettingsTab.IMPORT -> ImportCenterTab(st, viewModel)
            SettingsTab.CLOUD -> CloudUpdatesBackupTab(st, viewModel)
        }
    }
}

@Composable
private fun ThemeStudioTab(st: ExperimentOsUiState, viewModel: ExperimentOsViewModel) {
    val wallpaperPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.setCustomWallpaper(uri)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SettingsCard("Appearance Posture") {
                ToggleRow(
                    title = "Dark Mode",
                    subtitle = "Obsidian atmospheric wallpaper & low-glare surfaces",
                    checked = st.settings.darkTheme,
                    onCheckedChange = { viewModel.updateSettings { s -> s.copy(darkTheme = it) } }
                )
            }
        }
        item {
            SettingsCard("Custom Home Wallpaper") {
                val hasCustom = st.settings.customWallpaperPath.isNotBlank()
                Text(
                    if (hasCustom) "Using your selected gallery photo as the Home Screen wallpaper."
                    else "Pick any photo from your gallery using Android's zero-permission Photo Picker.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            wallpaperPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pick_custom_wallpaper_button")
                    ) {
                        Icon(Icons.Rounded.Wallpaper, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (hasCustom) "Change Photo" else "Pick Wallpaper")
                    }
                    if (hasCustom) {
                        OutlinedButton(
                            onClick = viewModel::clearCustomWallpaper,
                            modifier = Modifier.testTag("reset_wallpaper_button")
                        ) { Text("Reset") }
                    }
                }
                if (hasCustom) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        "Backdrop Dim (${(st.settings.wallpaperDimAlpha * 100).toInt()}%)",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = st.settings.wallpaperDimAlpha,
                        onValueChange = { a -> viewModel.updateSettings { s -> s.copy(wallpaperDimAlpha = a) } },
                        valueRange = 0.15f..0.90f
                    )
                }
            }
        }
        item {
            SettingsCard("Live Home Screen Widgets") {
                ToggleRow(
                    title = "Shield VPN Quick Widget",
                    subtitle = "Shows live VPN state and DNS blocked count on Home",
                    checked = st.settings.showWidgetVpn,
                    onCheckedChange = { viewModel.updateSettings { s -> s.copy(showWidgetVpn = it) } }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                ToggleRow(
                    title = "Terminal & Vault Shortcut Widget",
                    subtitle = "Quick launcher chip for Terminal with live notes & vault totals",
                    checked = st.settings.showWidgetQuickActions,
                    onCheckedChange = { viewModel.updateSettings { s -> s.copy(showWidgetQuickActions = it) } }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                ToggleRow(
                    title = "Live RAM Capacity Bar",
                    subtitle = "Displays active Recents memory usage below the icon grid",
                    checked = st.settings.showWidgetRam,
                    onCheckedChange = { viewModel.updateSettings { s -> s.copy(showWidgetRam = it) } }
                )
            }
        }
        item {
            SettingsCard("Material You Color Palette") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OsThemePalette.entries.forEach { palette ->
                        val selected = st.settings.paletteId == palette.id
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { viewModel.updateSettings { s -> s.copy(paletteId = palette.id) } }
                                .testTag("palette_${palette.id}"),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                if (selected) 1.5.dp else 1.dp,
                                if (selected) palette.swatch else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                            ),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(palette.swatch)
                                            .border(2.dp, palette.secondarySwatch, CircleShape)
                                    )
                                    Text(palette.displayName, style = MaterialTheme.typography.titleSmall)
                                }
                                if (selected) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = palette.swatch)
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            SettingsCard("Corner Roundness") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OsCornerStyle.entries.forEach { style ->
                        FilterChip(
                            selected = st.settings.cornerStyleId == style.id,
                            onClick = { viewModel.updateSettings { s -> s.copy(cornerStyleId = style.id) } },
                            label = { Text(style.label) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SecurityContactsTab(st: ExperimentOsUiState, viewModel: ExperimentOsViewModel) {
    var pinInput by remember { mutableStateOf("") }
    var contactLabel by remember { mutableStateOf("") }
    var contactPhone by remember { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SettingsCard("Optional Offline Screen Lock") {
                Text(
                    if (st.settings.lockEnabled) "Offline salted SHA-256 PIN lock is enabled."
                    else "Screen lock is currently disabled so Experiment OS opens immediately offline.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.all { ch -> ch.isDigit() } && it.length <= 8) pinInput = it },
                    label = { Text("New PIN (4–8 digits)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            viewModel.enableOfflinePin(pinInput)
                            pinInput = ""
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(if (st.settings.lockEnabled) "Update PIN" else "Enable Lock") }
                    if (st.settings.lockEnabled) {
                        OutlinedButton(onClick = viewModel::lockNow) { Text("Lock Now") }
                        TextButton(onClick = viewModel::disableOfflinePin) { Text("Off") }
                    }
                }
            }
        }

        item {
            SettingsCard("Per-App Privacy Lock (PIN)") {
                Text(
                    if (st.settings.lockEnabled) "Lock individual utilities, web apps, or device apps behind your offline PIN."
                    else "Enable an offline PIN above first to protect individual apps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                OsAppId.entries.forEach { app ->
                    val lockKey = "app:${app.name}"
                    val locked = lockKey in st.settings.lockedAppKeys
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(app.title, style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = locked,
                            enabled = st.settings.lockEnabled,
                            onCheckedChange = { viewModel.toggleAppPinLock(lockKey, app.title) },
                            modifier = Modifier.testTag("lock_switch_${app.name.lowercase(Locale.US)}")
                        )
                    }
                }
            }
        }

        item {
            SettingsCard("Quick Contacts for Ria (Offline Dial / SMS)") {
                Text(
                    "Save contacts here so offline commands like \"call Home\" or \"text Home On my way\" open the system dialer/SMS app without requesting call log or SMS permissions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = contactLabel,
                        onValueChange = { contactLabel = it },
                        label = { Text("Name (e.g. Home)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = contactPhone,
                        onValueChange = { contactPhone = it },
                        label = { Text("Phone") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        viewModel.saveContact(contactLabel, contactPhone)
                        contactLabel = ""
                        contactPhone = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save Quick Contact") }

                Spacer(modifier = Modifier.height(10.dp))
                st.contacts.forEach { contact ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(contact.label, style = MaterialTheme.typography.titleSmall)
                            Text(
                                contact.phone.ifBlank { "No number set yet — tap edit below" },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (contact.phone.isBlank()) AlertAmber else PrivacyEmerald
                            )
                        }
                        IconButton(onClick = {
                            contactLabel = contact.label
                            contactPhone = contact.phone
                        }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit ${contact.label}", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { viewModel.deleteContact(contact.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete ${contact.label}", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemLauncherRootTab(st: ExperimentOsUiState, viewModel: ExperimentOsViewModel) {
    val context = LocalContext.current
    val t = st.telemetry
    val recipes = remember { SystemProbeHelper.shellRecipes(context.packageName) }

    var showFactoryResetDialog by remember { mutableStateOf(false) }
    var showUninstallDialog by remember { mutableStateOf(false) }
    var wipeKeystoreChecked by remember { mutableStateOf(true) }
    var revokeRuntimeChecked by remember { mutableStateOf(true) }
    val isDefaultHome = t?.isDefaultHomeLauncher == true

    if (showFactoryResetDialog) {
        AlertDialog(
            onDismissRequest = { showFactoryResetDialog = false },
            icon = { Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = ThreatCrimson) },
            title = { Text("Factory Reset Experiment OS?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "This permanently wipes all local Experiment OS notes, docs, spreadsheets, encrypted ZIP vault archives, audio memos, installed web apps, app groups, settings, and caches. Your other Android apps are NOT affected.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(checked = wipeKeystoreChecked, onCheckedChange = { wipeKeystoreChecked = it })
                        Text("Wipe Android Keystore AES-256 key", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(checked = revokeRuntimeChecked, onCheckedChange = { revokeRuntimeChecked = it })
                        Text("Revoke Camera, Mic & Notification permissions", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showFactoryResetDialog = false
                        viewModel.factoryResetExperimentOs(
                            wipeKeystore = wipeKeystoreChecked,
                            revokeRuntimePerms = revokeRuntimeChecked
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ThreatCrimson),
                    modifier = Modifier.testTag("confirm_factory_reset_button")
                ) { Text("Reset Everything") }
            },
            dismissButton = {
                TextButton(onClick = { showFactoryResetDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showUninstallDialog) {
        AlertDialog(
            onDismissRequest = { showUninstallDialog = false },
            icon = { Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = ThreatCrimson) },
            title = { Text("Remove / Uninstall Experiment OS?") },
            text = {
                Text(
                    if (isDefaultHome) {
                        "Experiment OS is currently your Default Home Launcher. First tap \"Switch Home Launcher\" to restore your device's normal launcher, revoke services/permissions below if desired, then uninstall cleanly."
                    } else {
                        "Stops Shield VPN, floating chrome bar, and Accessibility service, then opens Android's official uninstall dialog to completely remove Experiment OS."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUninstallDialog = false
                        if (isDefaultHome) {
                            SystemProbeHelper.openHomeLauncherSettings(context)
                        } else {
                            viewModel.openUninstallExperimentOs()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ThreatCrimson),
                    modifier = Modifier.testTag("confirm_uninstall_os_button")
                ) { Text(if (isDefaultHome) "Switch Home Launcher" else "Uninstall OS") }
            },
            dismissButton = {
                TextButton(onClick = { showUninstallDialog = false }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SettingsCard("Home Screen Launcher Role") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isDefaultHome) "Active Default Launcher" else "Secondary App Mode",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Surface(
                        color = if (isDefaultHome) PrivacyEmerald.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            if (isDefaultHome) "Home Set" else "Not Default",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isDefaultHome) PrivacyEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    if (isDefaultHome) "Experiment OS is currently your default Android Home Launcher. Use the Reset & Remove OS card below anytime to clear permissions, switch back to your original launcher, factory reset, or uninstall."
                    else "Set Experiment OS as your default Android Home Screen Launcher without needing root.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { SystemProbeHelper.openHomeLauncherSettings(context) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("set_default_launcher_button")
                ) {
                    Icon(Icons.Rounded.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isDefaultHome) "Switch / Manage Home Launcher" else "Choose Default Home Launcher")
                }
            }
        }

        // Prominently highlighted whenever Experiment OS is set as Home Screen Launcher
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = if (isDefaultHome) ThreatCrimson.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    width = if (isDefaultHome) 1.5.dp else 1.dp,
                    color = if (isDefaultHome) ThreatCrimson.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                ),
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
                            Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = ThreatCrimson, modifier = Modifier.size(20.dp))
                            Text("Factory Reset & Remove OS", style = MaterialTheme.typography.titleMedium)
                        }
                        if (isDefaultHome) {
                            Surface(
                                color = ThreatCrimson.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    "Safe Exit",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ThreatCrimson,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Cleanly revoke elevated permissions, stop background services, wipe all local Experiment OS data, restore your default launcher, or uninstall the OS completely.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    // Step-by-step live permission & service revoke checklist
                    RevokeChecklistRow(
                        title = "Default Home Launcher",
                        active = isDefaultHome,
                        actionLabel = if (isDefaultHome) "Switch Off" else "Cleared",
                        onClick = { SystemProbeHelper.openHomeLauncherSettings(context) }
                    )
                    RevokeChecklistRow(
                        title = "Accessibility Service",
                        active = st.accessibilityConnected,
                        actionLabel = if (st.accessibilityConnected) "Disable Now" else "Off",
                        onClick = { viewModel.disableAccessibilityNow() }
                    )
                    RevokeChecklistRow(
                        title = "Shield DNS VPN",
                        active = st.vpnState.running,
                        actionLabel = if (st.vpnState.running) "Stop VPN" else "Off",
                        onClick = { if (st.vpnState.running) viewModel.stopShieldVpn() }
                    )
                    RevokeChecklistRow(
                        title = "Display Over Other Apps",
                        active = st.deviceCapabilities.canDrawOverlays,
                        actionLabel = if (st.deviceCapabilities.canDrawOverlays) "Revoke" else "Off",
                        onClick = { ExperimentOsBackBarService.openOverlaySettings(context) }
                    )
                    RevokeChecklistRow(
                        title = "Experiment Keys IME",
                        active = st.imeEnabled || st.imeSelected,
                        actionLabel = if (st.imeSelected) "Switch IME" else if (st.imeEnabled) "Disable" else "Off",
                        onClick = {
                            if (st.imeSelected) ExperimentOsImeService.showImePicker(context)
                            else ExperimentOsImeService.openImeSettings(context)
                        }
                    )
                    RevokeChecklistRow(
                        title = "Install Unknown Apps",
                        active = st.deviceCapabilities.canInstallPackages,
                        actionLabel = if (st.deviceCapabilities.canInstallPackages) "Revoke" else "Off",
                        onClick = { ApkInstallHelper.openUnknownSourcesSettings(context) }
                    )
                    RevokeChecklistRow(
                        title = "Camera / Mic / Notifications",
                        active = true,
                        actionLabel = "App Info",
                        onClick = { OsResetHelper.openAppInfoSettings(context) }
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    FilledTonalButton(
                        onClick = viewModel::revokeActiveServicesAndRuntimePerms,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("revoke_all_permissions_button")
                    ) {
                        Icon(Icons.Rounded.NoEncryption, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Stop Services & Revoke Runtime Perms")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showFactoryResetDialog = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ThreatCrimson),
                            border = BorderStroke(1.dp, ThreatCrimson.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("factory_reset_os_button")
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Factory Reset")
                        }
                        Button(
                            onClick = { showUninstallDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = ThreatCrimson),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("uninstall_os_button")
                        ) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Remove OS")
                        }
                    }

                    st.lastResetReport?.let { report ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Last reset: ${report.summary}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = PrivacyEmerald
                        )
                    }
                }
            }
        }

        item {
            SettingsCard("Full-Screen System Bar Immersion") {
                ToggleRow(
                    title = "Hide Android Status & Navigation Bars",
                    subtitle = "Runs Experiment OS in sticky immersive full-screen mode so custom OS bars replace Android chrome.",
                    checked = st.settings.immersiveBarsHidden,
                    onCheckedChange = { viewModel.updateSettings { s -> s.copy(immersiveBarsHidden = it) } }
                )
            }
        }

        item {
            SettingsCard("Run at Boot (Power-On Launch)") {
                ToggleRow(
                    title = "Start Experiment OS at Device Boot",
                    subtitle = "Restores Shield DNS VPN (if already granted) and posts an instant ready notification on BOOT_COMPLETED. Set as Default Home Launcher above to boot straight into the OS desktop.",
                    checked = st.settings.startAtBoot,
                    onCheckedChange = { viewModel.updateSettings { s -> s.copy(startAtBoot = it) } }
                )
            }
        }

        item {
            SettingsCard("Experiment Keys (Custom System Keyboard)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = if (st.imeEnabled) PrivacyEmerald.copy(alpha = 0.18f) else AlertAmber.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            if (st.imeEnabled) "Enabled" else "Not Enabled",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (st.imeEnabled) PrivacyEmerald else AlertAmber,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        color = if (st.imeSelected) PrivacyEmerald.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            if (st.imeSelected) "Active Default" else "Not Selected",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (st.imeSelected) PrivacyEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(onClick = viewModel::refreshImeStatus) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh keyboard status", modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Genuine offline Android InputMethodService with zero telemetry or keystroke logging. Enable Experiment Keys and select it to replace Gboard system-wide.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { ExperimentOsImeService.openImeSettings(context) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_ime_settings_button")
                    ) { Text("Enable Keyboard") }
                    OutlinedButton(
                        onClick = { ExperimentOsImeService.showImePicker(context) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("show_ime_picker_button")
                    ) { Text("Switch Picker") }
                }
                Spacer(modifier = Modifier.height(8.dp))
                ToggleRow(
                    title = "Show Number Row",
                    subtitle = "Displays digits 1–0 above the QWERTY row",
                    checked = st.settings.imeNumberRow,
                    onCheckedChange = { viewModel.updateSettings { s -> s.copy(imeNumberRow = it) } }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                ToggleRow(
                    title = "Key Haptic Feedback",
                    subtitle = "Subtle vibration tick on keypresses",
                    checked = st.settings.imeHaptics,
                    onCheckedChange = { viewModel.updateSettings { s -> s.copy(imeHaptics = it) } }
                )
            }
        }

        item {
            SettingsCard("Floating Back/History & Control Shade Bar") {
                val canOverlay = st.deviceCapabilities.canDrawOverlays
                val a11yReady = st.accessibilityConnected
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Floating Bar Status", style = MaterialTheme.typography.labelLarge)
                    Surface(
                        color = if (canOverlay || a11yReady) PrivacyEmerald.copy(alpha = 0.18f) else AlertAmber.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            when {
                                canOverlay -> "Overlay Active"
                                a11yReady -> "Accessibility Active"
                                else -> "Permission Needed"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (canOverlay || a11yReady) PrivacyEmerald else AlertAmber,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                ToggleRow(
                    title = "Full Experiment OS Chrome Bar on device apps",
                    subtitle = "Wraps launched Android apps inside the exact Experiment OS top bar (Back arrow, clock, app chip, emerald Shade handle, privacy score, battery %, and Home button) with 1-tap collapse to compact pill.",
                    checked = st.settings.fullOsChromeForExternalApps,
                    onCheckedChange = { viewModel.updateSettings { s -> s.copy(fullOsChromeForExternalApps = it) } }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                ToggleRow(
                    title = "Show Experiment OS bar over device apps",
                    subtitle = "Displays the OS navigation bar or compact floating pill over launched device apps (like Messages). Works via Display Over Apps OR Accessibility.",
                    checked = st.settings.floatingBackBarEnabled,
                    onCheckedChange = { viewModel.updateSettings { s -> s.copy(floatingBackBarEnabled = it) } }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                ToggleRow(
                    title = "Top pull-down handle in compact pill mode",
                    subtitle = "Adds a slim emerald swipe bar near the top center when the full OS bar is collapsed to pill mode.",
                    checked = st.settings.topShadeHandleEnabled,
                    onCheckedChange = { viewModel.updateSettings { s -> s.copy(topShadeHandleEnabled = it) } }
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Note: Unrooted stock Android isolates third-party app windows from custom launchers, so Experiment OS renders its full top status chrome seamlessly over them via Overlay or Accessibility.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(
                        onClick = { ExperimentOsBackBarService.openOverlaySettings(context) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_overlay_settings_button")
                    ) {
                        Text(if (canOverlay) "Overlay Settings" else "Grant Overlay")
                    }
                    OutlinedButton(
                        onClick = { ExperimentOsAccessibilityService.openAccessibilitySettings(context) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (a11yReady) "Accessibility On" else "Accessibility")
                    }
                }
            }
        }

        item {
            SettingsCard("Adaptive Device Profile") {
                val c = st.deviceCapabilities
                TelemetryRow("Form Factor", c.formFactorLabel)
                TelemetryRow("Camera Hardware", if (c.hasCamera) "Available" else "Limited / Absent")
                TelemetryRow("Microphone", if (c.hasMicrophone) "Available" else "Limited / Absent")
                TelemetryRow("RAM Mode", if (c.isLowRamDevice) "Low-RAM Optimized" else "Standard")
                TelemetryRow("Install APKs", if (c.canInstallPackages) "Allowed" else "Needs Consent")
                TelemetryRow("Floating Overlay", if (c.canDrawOverlays) "Granted" else "Not Granted")
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Experiment OS automatically detects device capabilities and screen size (phones vs landscape tablets) so missing hardware or permissions degrade safely without crashes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            SettingsCard("Accessibility Automation & Global Back") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Service Status", style = MaterialTheme.typography.labelLarge)
                    Surface(
                        color = if (st.accessibilityConnected) PrivacyEmerald.copy(alpha = 0.18f) else AlertAmber.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            if (st.accessibilityConnected) "Connected" else "Disabled",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (st.accessibilityConnected) PrivacyEmerald else AlertAmber,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Optional opt-in service enabling automatic one-tap radio toggles (Wi-Fi, Data, Bluetooth, Airplane) via Quick Settings, global top-left Back across user-installed apps, and Ria quick actions. Note: Accessibility, QUERY_ALL_PACKAGES, REQUEST_INSTALL_PACKAGES, and SYSTEM_ALERT_WINDOW mean this APK is built for personal/sideloaded launcher use rather than Google Play Creator Program distribution.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = AlertAmber.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, AlertAmber.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.LockOpen,
                                contentDescription = null,
                                tint = AlertAmber,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                "Seeing \"Restricted setting\" on Android 13+?",
                                style = MaterialTheme.typography.labelLarge,
                                color = AlertAmber
                            )
                        }
                        Text(
                            "Android locks Accessibility for sideloaded APKs by default. To unlock it:\n1. Tap Open App Info below\n2. Tap ⋮ (top-right corner) → Allow restricted settings\n3. Enter your PIN/pattern, return to Accessibility, and turn Experiment OS ON.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Tip: Display Over Apps (Overlay) above is NOT restricted and works immediately for the OS chrome bar.",
                            style = MaterialTheme.typography.labelSmall,
                            color = PrivacyEmerald
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { OsResetHelper.openAppInfoSettings(context) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_app_info_restricted_button")
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open App Info")
                    }
                    FilledTonalButton(
                        onClick = { ExperimentOsAccessibilityService.openAccessibilitySettings(context) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_accessibility_settings_button")
                    ) {
                        Icon(Icons.Rounded.AccessibilityNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Accessibility")
                    }
                }
            }
        }

        item {
            SettingsCard("Device Telemetry & Root/Termux Probe") {
                if (t != null) {
                    TelemetryRow("Device", t.deviceModel)
                    TelemetryRow("OS / ABI", "${t.androidVersion} • ${t.arch}")
                    TelemetryRow("Memory Heap", "${t.usedRamMb} MB / ${t.maxRamMb} MB")
                    TelemetryRow("Storage Free", String.format(Locale.US, "%.2f GB / %.2f GB", t.freeStorageGb, t.totalStorageGb))
                    TelemetryRow("ZIP Vault", "${st.vaultEntries.count { !it.isFolder }} files • ${formatBytes(st.totalCompressedBytes)} (${st.totalSavedPercent}% saved)")
                    TelemetryRow("Termux App", if (t.termuxInstalled) "Installed" else "Not installed")
                    TelemetryRow("Root su Binary", if (t.suBinaryDetected) "Detected (read-only probe)" else "Not detected")
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { viewModel.openApp(OsAppId.TERMINAL) },
                        modifier = Modifier.weight(1f)
                    ) { Text("Built-in Terminal") }
                    OutlinedButton(
                        onClick = {
                            if (!SystemProbeHelper.openTermux(context)) {
                                viewModel.showToast("Install Termux for full GNU/apt packages")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Open Termux") }
                }
            }
        }

        item {
            SettingsCard("Copyable Termux / ADB / Root Recipes") {
                Text(
                    "For safety, Experiment OS never silently executes privileged su commands. Copy any recipe below to run manually in Termux or ADB on rooted ARM64 tablets.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                recipes.forEach { recipe ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(recipe.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                IconButton(onClick = { viewModel.copyWithAutoClear(recipe.title, recipe.command) }) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy command", modifier = Modifier.size(18.dp))
                                }
                            }
                            Text(recipe.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                recipe.command,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = PrivacyEmerald
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportCenterTab(st: ExperimentOsUiState, viewModel: ExperimentOsViewModel) {
    val context = LocalContext.current

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12)
    ) { uris ->
        uris.forEach { uri -> viewModel.importMediaToZipVault(uri, "/Photos") }
    }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importCompatibleDocument(uri)
    }

    val apkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importCompatibleDocument(uri)
    }

    val apkInstallPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.installApk(uri)
    }

    val webAppZipPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.installWebAppZip(uri)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SettingsCard("Import Media (Zero-Permission Picker)") {
                Text(
                    "Import photos and videos from your device directly into the encrypted AES-256 ZIP Vault without granting broad storage permissions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        mediaPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_media_button")
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Import Photos & Videos")
                }
            }
        }

        item {
            SettingsCard("Import Files, Notes, Audio & Backups") {
                Text(
                    "Compatible formats: .txt / .md (imported into Notes + Vault), .m4a / .mp3 / .wav (Audio Vault), Experiment OS .json backups, and general documents.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                FilledTonalButton(
                    onClick = { docPicker.launch(arrayOf("*/*")) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_document_button")
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Choose Compatible File")
                }
            }
        }

        item {
            SettingsCard("Install Web App (.zip)") {
                Text(
                    "Automatically unpacks and installs a ZIP containing index.html, CSS, JS, and framework builds (React, Vite, Vue, etc.) into an isolated sandbox served via a secure local HTTPS origin.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        webAppZipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*"))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("install_webapp_zip_button")
                ) {
                    Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Install Web App (.zip)")
                }
                if (st.installedWebApps.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    st.installedWebApps.forEach { webApp ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(webApp.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${webApp.techBadge} • ${formatBytes(webApp.sizeBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PrivacyEmerald
                                )
                            }
                            TextButton(onClick = { viewModel.openWebApp(webApp) }) { Text("Launch") }
                            IconButton(onClick = { viewModel.uninstallWebApp(webApp.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Uninstall ${webApp.name}", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        item {
            SettingsCard("Install or Inspect APK Package") {
                val canInstall = ApkInstallHelper.canRequestInstalls(context)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Unknown Sources", style = MaterialTheme.typography.labelLarge)
                    Surface(
                        color = if (canInstall) PrivacyEmerald.copy(alpha = 0.18f) else AlertAmber.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            if (canInstall) "Allowed" else "Consent Required",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (canInstall) PrivacyEmerald else AlertAmber,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Uses REQUEST_INSTALL_PACKAGES with scoped FileProvider to launch the official Android installer prompt for user-selected APKs. Android always requires your explicit tap to confirm installation.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { apkInstallPicker.launch(arrayOf("application/vnd.android.package-archive")) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("install_apk_button")
                    ) {
                        Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Install APK")
                    }
                    OutlinedButton(
                        onClick = { apkPicker.launch(arrayOf("application/vnd.android.package-archive")) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("inspect_apk_button")
                    ) {
                        Icon(Icons.Rounded.Android, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Inspect")
                    }
                }
                st.lastApkMetadata?.let { meta ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(meta.label, style = MaterialTheme.typography.titleSmall)
                            TelemetryRow("Package", meta.packageName)
                            TelemetryRow("Version", meta.versionName)
                            TelemetryRow("Size", formatBytes(meta.sizeBytes))
                        }
                    }
                }
            }
        }

        item {
            SettingsCard("Installed Device Apps (${st.installedApps.size})") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Launch any app directly into the unified Recents bar or group it in All Apps.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = viewModel::refreshInstalledApps) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh apps", modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (st.installedApps.isEmpty()) {
                    Text(
                        "No external launchable apps detected.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    st.installedApps.take(50).forEach { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SettingsInstalledAppIcon(app.packageName, app.label)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(app.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        app.packageName,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            TextButton(onClick = { viewModel.openExternalApp(app) }) { Text("Open") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudUpdatesBackupTab(st: ExperimentOsUiState, viewModel: ExperimentOsViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var authBusy by remember { mutableStateOf(false) }
    var backupPassphrase by remember { mutableStateOf("") }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            viewModel.exportEncryptedBackupZip(uri, backupPassphrase)
        }
    }
    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importEncryptedBackupZip(uri, backupPassphrase)
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SettingsCard("Portable Encrypted Backup (.zip)") {
                Text(
                    "Export or restore your settings, notes, docs, spreadsheets, bookmarks, contacts, and app groups as a single passphrase-encrypted AES-256-GCM .zip file offline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = backupPassphrase,
                    onValueChange = { backupPassphrase = it },
                    label = { Text("Backup Passphrase (6+ chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("backup_zip_passphrase_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            if (backupPassphrase.length < 6) {
                                viewModel.showToast("Enter a passphrase of at least 6 characters")
                            } else {
                                exportBackupLauncher.launch("experiment_os_backup.eosbak.zip")
                            }
                        },
                        enabled = !st.backupBusy,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_encrypted_zip_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export ZIP")
                    }
                    OutlinedButton(
                        onClick = {
                            if (backupPassphrase.isBlank()) {
                                viewModel.showToast("Enter the archive passphrase first")
                            } else {
                                importBackupLauncher.launch(arrayOf("application/zip", "*/*"))
                            }
                        },
                        enabled = !st.backupBusy,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_encrypted_zip_button")
                    ) {
                        Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import ZIP")
                    }
                }
                st.backupStatusMessage?.let { msg ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(msg, style = MaterialTheme.typography.labelSmall, color = PrivacyEmerald)
                }
            }
        }
        item {
            SettingsCard("Sequential Delta Updates (Firestore)") {
                Text(
                    "${st.osUpdateInfo.versionName} (${st.osUpdateInfo.channel})",
                    style = MaterialTheme.typography.titleMedium,
                    color = PrivacyEmerald
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(st.osUpdateInfo.changelog, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Installed patch level v${maxOf(st.settings.installedVersionCode, UpdateCleanupManager.CURRENT_VERSION_CODE)}. Skipping versions applies each delta patch strictly oldest → newest. Large patches (> 1 MB) download as verified chunked ZIPs. Full native APK changes still require installing a rebuilt APK.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (st.pendingUpdates.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        "Queued Delta Patches (oldest → newest):",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    st.pendingUpdates.sortedBy { it.versionCode }.forEachIndexed { idx, patch ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "${idx + 1}.",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = PrivacyEmerald
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${patch.versionName} (v${patch.versionCode})",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Text(
                                        buildString {
                                            append(if (patch.chunkCount > 0) "Chunked ZIP (${patch.chunkCount} chunks)" else "Metadata/Docs delta")
                                            if (patch.payloadSizeBytes > 0L) {
                                                append(" • ${(patch.payloadSizeBytes / 1024L).coerceAtLeast(1L)} KB")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = viewModel::applyPendingDeltaUpdates,
                        enabled = !st.deltaUpdateBusy && !st.cloudBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("install_delta_updates_button")
                    ) {
                        if (st.deltaUpdateBusy) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Applying Patches...")
                        } else {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Install Delta Updates (${st.pendingUpdates.size})")
                        }
                    }
                }

                st.deltaUpdateProgress?.let { msg ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        msg,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = PrivacyEmerald
                    )
                }

                if (st.settings.appliedPatchVersions.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Applied patches: ${st.settings.appliedPatchVersions.joinToString(" → ") { "v$it" }}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                ToggleRow(
                    title = "Optional auto-check for updates on startup",
                    subtitle = "Shows a dismissible banner when newer delta patches exist without forcing upgrades",
                    checked = st.settings.autoUpdateCheck,
                    onCheckedChange = { viewModel.updateSettings { s -> s.copy(autoUpdateCheck = it) } }
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                ToggleRow(
                    title = "Auto-clean outdated files on update",
                    subtitle = "Deletes stale .tmp, .bak, .old, .apk, patch ZIP staging files, and orphaned archives while keeping active vault items safe",
                    checked = st.settings.autoCleanupOnUpdate,
                    onCheckedChange = { viewModel.updateSettings { s -> s.copy(autoCleanupOnUpdate = it) } }
                )
                st.cleanupReport?.let { report ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Last cleanup: ${report.summary}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = PrivacyEmerald
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = viewModel::checkForOsUpdates,
                        enabled = !st.cloudBusy && !st.deltaUpdateBusy,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("check_updates_button")
                    ) {
                        if (st.cloudBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Check Updates")
                        }
                    }
                    OutlinedButton(
                        onClick = viewModel::runManualCleanup,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("clean_outdated_files_button")
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Clean Stale")
                    }
                }
            }
        }

        item {
            SettingsCard("Optional Cloud Backup & Cross-Device Restore") {
                Text(
                    "Experiment OS works 100% offline with zero login. Sign in with Google only if you want to back up your settings, notes, docs, spreadsheets, contacts, and vault manifest to Firestore and restore them on another device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))

                if (st.signedInEmail == null) {
                    Button(
                        onClick = {
                            authBusy = true
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = CredentialManager.create(context),
                                scope = scope,
                                onAuthSuccess = {
                                    authBusy = false
                                    viewModel.refreshAuthUser()
                                    viewModel.showToast("Signed in for optional cloud backup")
                                },
                                onAuthError = { msg ->
                                    authBusy = false
                                    viewModel.showToast(msg)
                                },
                                onAuthCancelled = { authBusy = false }
                            )
                        },
                        enabled = !authBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("optional_google_signin_button")
                    ) {
                        if (authBusy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sign in with Google for Backup")
                        }
                    }
                } else {
                    Surface(
                        color = PrivacyEmerald.copy(alpha = 0.14f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Connected Account", style = MaterialTheme.typography.labelSmall, color = PrivacyEmerald)
                            Text(st.signedInEmail, style = MaterialTheme.typography.titleSmall)
                            if (st.settings.lastBackupAtMs > 0L) {
                                val dateStr = SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(st.settings.lastBackupAtMs))
                                Text("Last backup: $dateStr", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = viewModel::uploadBackupToCloud,
                            enabled = !st.cloudBusy,
                            modifier = Modifier.weight(1f)
                        ) { Text("Backup Now") }
                        OutlinedButton(
                            onClick = viewModel::restoreBackupFromCloud,
                            enabled = !st.cloudBusy,
                            modifier = Modifier.weight(1f)
                        ) { Text("Restore") }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = {
                            signOutGoogle(CredentialManager.create(context), scope) {
                                viewModel.refreshAuthUser()
                                viewModel.showToast("Signed out — offline OS unaffected")
                            }
                        }
                    ) { Text("Sign out of Google Backup") }
                }

                st.cloudStatusMessage?.let { status ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(status, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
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
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun TelemetryRow(label: String, value: String) {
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

@Composable
private fun SettingsInstalledAppIcon(packageName: String, label: String) {
    val context = LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, packageName) {
        value = withContext(Dispatchers.IO) {
            InstalledAppsHelper.loadAppIconBitmap(context, packageName)
        }
    }
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = label.take(2).uppercase(Locale.US),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun RevokeChecklistRow(
    title: String,
    active: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (active) AlertAmber else PrivacyEmerald)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        TextButton(
            onClick = onClick,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) ThreatCrimson else PrivacyEmerald
            )
        }
    }
}
