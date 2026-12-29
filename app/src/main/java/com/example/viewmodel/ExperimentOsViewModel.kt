package com.example.viewmodel

import android.app.ActivityManager
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.*
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class ExperimentOsUiState(
    val settings: OsSettings = OsSettings(),
    val notes: List<OsNote> = emptyList(),
    val docs: List<OsWordDoc> = emptyList(),
    val sheets: List<OsSheet> = emptyList(),
    val vaultEntries: List<VaultEntry> = emptyList(),
    val contacts: List<QuickContact> = emptyList(),
    val notifications: List<OsNotification> = emptyList(),
    val privacyEvents: List<PrivacyEvent> = emptyList(),
    val calcHistory: List<CalculatorEntry> = emptyList(),
    val bookmarks: List<Pair<String, String>> = emptyList(),
    val recents: List<RecentTask> = emptyList(),
    val activeApp: OsAppId? = null,
    val appHistory: List<OsAppId> = emptyList(),
    val shadeOpen: Boolean = false,
    val riaOpen: Boolean = false,
    val isLocked: Boolean = false,
    val riaMessages: List<RiaMessage> = emptyList(),
    val riaCloudState: RiaCloudState = RiaCloudState.Idle,
    val terminalLines: List<TerminalLine> = emptyList(),
    val terminalCwd: String = "/vault",
    val pendingBrowserUrl: String? = null,
    val blockedTrackersSession: Int = 0,
    val telemetry: DeviceTelemetry? = null,
    val toastMessage: String? = null,
    val signedInEmail: String? = null,
    val cloudBusy: Boolean = false,
    val cloudStatusMessage: String? = null,
    val osUpdateInfo: OsUpdateInfo = OsUpdateInfo(
        versionName = UpdateCleanupManager.CURRENT_VERSION_NAME,
        versionCode = UpdateCleanupManager.CURRENT_VERSION_CODE
    ),
    val pendingUpdates: List<OsUpdateInfo> = emptyList(),
    val deltaUpdateBusy: Boolean = false,
    val deltaUpdateProgress: String? = null,
    val keyFingerprint: String = "",
    val hardwareKeyReady: Boolean = true,
    val vpnState: VpnRuntimeState = VpnRuntimeState(),
    val accessibilityConnected: Boolean = false,
    val networkSnapshot: NetworkSnapshot = NetworkSnapshot(),
    val maxRecentsSlots: Int = 10,
    val recentsRamBudgetMb: Int = 512,
    val gemmaKeyConfigured: Boolean = false,
    val pendingVpnStartNonce: Int = 0,
    val appGroups: List<AppGroup> = emptyList(),
    val pinnedExternalApps: List<String> = emptyList(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val imeEnabled: Boolean = false,
    val imeSelected: Boolean = false,
    val cleanupReport: CleanupReport? = null,
    val lastApkMetadata: ApkMetadata? = null,
    val deviceCapabilities: DeviceCapabilityProfile = DeviceCapabilityProfile(),
    val installedWebApps: List<InstalledWebApp> = emptyList(),
    val activeWebApp: InstalledWebApp? = null,
    val pendingOverlayPromptApp: InstalledAppInfo? = null,
    val lastResetReport: ResetReport? = null,
    val globalSearchOpen: Boolean = false,
    val pendingPinTarget: PendingPinTarget? = null,
    val backupBusy: Boolean = false,
    val backupStatusMessage: String? = null,
    val analysisReport: SystemAnalysisReport? = null,
    val analyzerBusy: Boolean = false,
    val lastCrashRecord: RedactedCrashRecord? = null
) {
    val unreadNotificationCount: Int get() = notifications.count { !it.read }
    val recentsRamUsedMb: Int get() = recents.sumOf { it.estimatedRamMb }

    val totalOriginalBytes: Long get() = vaultEntries.filter { !it.isFolder }.sumOf { it.originalBytes }
    val totalCompressedBytes: Long get() = vaultEntries.filter { !it.isFolder }.sumOf { it.compressedBytes }
    val totalSavedBytes: Long get() = (totalOriginalBytes - totalCompressedBytes).coerceAtLeast(0L)
    val totalSavedPercent: Int
        get() = if (totalOriginalBytes <= 0L) 0 else ((totalSavedBytes * 100f) / totalOriginalBytes).toInt().coerceIn(0, 99)

    val privacyScore: Int
        get() {
            var score = 32
            if (settings.encryptionEnabled) {
                val activeCats = listOf(
                    settings.encryptNotes,
                    settings.encryptDocsSheets,
                    settings.encryptVaultFiles,
                    settings.encryptAudioMemos,
                    settings.encryptMediaFiles
                ).count { it }
                score += 6 + (activeCats * 2) // up to +16
            }
            if (settings.zipCompressionEnabled) score += 6
            if (settings.blockTrackers) score += 12
            if (settings.blockThirdPartyCookies) score += 8
            if (settings.browserHttpsOnly) score += 6
            if (settings.browserDntGpc) score += 4
            if (settings.screenshotProtection) score += 4
            if (settings.riaOfflineOnly) score += 4
            if (vpnState.running || settings.vpnEnabled) score += 8
            return score.coerceIn(0, 100)
        }
}

class ExperimentOsViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    val crypto = CryptoVaultManager()
    val zipVault = ZipVaultManager(appContext, crypto)
    private val store = LocalOsStore(appContext, crypto, zipVault)
    private val aiRepository = FirebaseAiRepository()
    private val gemmaRepository = GemmaApiRepository()
    private val cloudRepository = CloudSyncRepository(appContext)

    private val _state = MutableStateFlow(ExperimentOsUiState())
    val state: StateFlow<ExperimentOsUiState> = _state.asStateFlow()

    private var riaJob: Job? = null
    private var clipboardClearJob: Job? = null
    private var toastJob: Job? = null
    private var telemetryJob: Job? = null
    private var imeStatusJob: Job? = null

    init {
        val loaded = store.load()
        val telemetry = SystemProbeHelper.gatherTelemetry(appContext)
        val (maxSlots, ramBudgetMb) = computeRecentsCapacity()
        val netSnap = NetworkStatusHelper.readSnapshot(appContext)
        val startLocked = loaded.settings.lockEnabled && loaded.settings.lockPinHashHex.isNotBlank()
        _state.value = ExperimentOsUiState(
            settings = loaded.settings,
            notes = loaded.notes,
            docs = loaded.docs,
            sheets = loaded.sheets,
            vaultEntries = loaded.vaultEntries,
            contacts = loaded.contacts,
            notifications = loaded.notifications,
            privacyEvents = loaded.privacyEvents,
            calcHistory = loaded.calcHistory,
            bookmarks = loaded.bookmarks,
            appGroups = loaded.appGroups,
            pinnedExternalApps = loaded.pinnedExternalApps,
            installedWebApps = loaded.installedWebApps,
            recents = emptyList(),
            isLocked = startLocked,
            riaMessages = listOf(
                RiaMessage(
                    id = "ria_welcome",
                    fromUser = false,
                    text = "Hi, I'm Ria. Run commands offline anytime — try \"open terminal\", \"open camera\", \"open notes\", \"enable vpn\", or ask a question.",
                    modeLabel = "Offline"
                )
            ),
            terminalLines = listOf(
                TerminalLine("t0", "${UpdateCleanupManager.CURRENT_VERSION_NAME} Shell (${telemetry.arch})"),
                TerminalLine("t1", "Type 'help' for vault, storage, memory, and privacy commands.")
            ),
            telemetry = telemetry,
            signedInEmail = try { Firebase.auth.currentUser?.email } catch (_: Exception) { null },
            keyFingerprint = crypto.keyFingerprint(),
            hardwareKeyReady = crypto.isHardwareKeyReady(),
            vpnState = ExperimentOsVpnService.vpnState.value,
            accessibilityConnected = ExperimentOsAccessibilityService.connected.value,
            networkSnapshot = netSnap,
            maxRecentsSlots = maxSlots,
            recentsRamBudgetMb = ramBudgetMb,
            gemmaKeyConfigured = gemmaRepository.isApiKeyConfigured(),
            imeEnabled = ExperimentOsImeService.isImeEnabled(appContext),
            imeSelected = ExperimentOsImeService.isImeSelected(appContext),
            deviceCapabilities = DeviceCapabilities.probe(appContext),
            lastCrashRecord = OsCrashGuard.readLastRecord(appContext)
        )

        syncSystemServicePrefs(loaded.settings)

        // Load user-installed apps asynchronously
        refreshInstalledApps()

        // Run version-safe stale file cleanup on startup / upgrade
        viewModelScope.launch(Dispatchers.IO) {
            val activeArchives = loaded.vaultEntries.mapNotNull { it.archiveFileName.takeIf { n -> n.isNotBlank() } }.toSet()
            val report = UpdateCleanupManager.runStaleCleanup(appContext, activeArchives)
            _state.update { it.copy(cleanupReport = report) }
            if (loaded.settings.installedVersionCode < UpdateCleanupManager.CURRENT_VERSION_CODE) {
                updateSettings { it.copy(installedVersionCode = UpdateCleanupManager.CURRENT_VERSION_CODE) }
                postNotification(
                    "Upgraded to ${UpdateCleanupManager.CURRENT_VERSION_NAME}",
                    report.summary,
                    "SYSTEM"
                )
            }
        }

        // Optional silent Firestore update check on startup if enabled
        if (loaded.settings.autoUpdateCheck) {
            viewModelScope.launch {
                val baseVer = maxOf(loaded.settings.installedVersionCode, UpdateCleanupManager.CURRENT_VERSION_CODE)
                cloudRepository.fetchPendingOsUpdates(baseVer)
                    .onSuccess { list ->
                        val latest = list.lastOrNull()
                        if (latest != null) {
                            _state.update { it.copy(pendingUpdates = list, osUpdateInfo = latest) }
                            if (latest.versionCode > loaded.settings.updateBannerDismissedCode) {
                                val countNote = if (list.size > 1) "${list.size} sequential delta patches queued (${list.first().versionName} → ${latest.versionName})." else latest.changelog
                                postNotification("OS Update Available", "${latest.versionName}: $countNote", "SYSTEM")
                            }
                        } else {
                            _state.update {
                                it.copy(
                                    pendingUpdates = emptyList(),
                                    osUpdateInfo = OsUpdateInfo(
                                        versionName = UpdateCleanupManager.CURRENT_VERSION_NAME,
                                        versionCode = baseVer,
                                        channel = "stable",
                                        changelog = "You are running the latest Experiment OS build.",
                                        updateAvailable = false
                                    )
                                )
                            }
                        }
                    }
            }
        }

        viewModelScope.launch {
            ExperimentOsVpnService.vpnState.collect { vpn ->
                _state.update { it.copy(vpnState = vpn) }
            }
        }
        viewModelScope.launch {
            ExperimentOsAccessibilityService.connected.collect { conn ->
                _state.update { it.copy(accessibilityConnected = conn) }
            }
        }
    }

    private fun syncSystemServicePrefs(s: OsSettings) {
        ExperimentOsBootReceiver.syncPrefs(
            context = appContext,
            startAtBoot = s.startAtBoot,
            vpnAutostart = s.vpnEnabled,
            dnsIp = s.dnsProvider.ip
        )
        ExperimentOsImeService.syncPrefs(
            context = appContext,
            darkMode = s.darkTheme,
            showNumberRow = s.imeNumberRow,
            hapticsEnabled = s.imeHaptics,
            accentColorArgb = if (s.paletteId == "emerald_vault") android.graphics.Color.parseColor("#10B981")
            else if (s.paletteId == "amber_sand") android.graphics.Color.parseColor("#F59E0B")
            else if (s.paletteId == "rose_quartz") android.graphics.Color.parseColor("#EC4899")
            else if (s.paletteId == "nordic_slate") android.graphics.Color.parseColor("#38BDF8")
            else android.graphics.Color.parseColor("#6366F1")
        )
    }

    private fun computeRecentsCapacity(): Pair<Int, Int> {
        return try {
            val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mi)
            val totalMb = (mi.totalMem / (1024L * 1024L)).toInt()
            when {
                mi.lowMemory || totalMb < 2200 -> 5 to 220
                totalMb < 3500 -> 7 to 360
                totalMb < 5000 -> 9 to 480
                else -> 10 to 620
            }
        } catch (_: Exception) {
            8 to 420
        }
    }

    private fun persist() {
        val st = _state.value
        val bundle = PersistedOsBundle(
            settings = st.settings,
            notes = st.notes,
            docs = st.docs,
            sheets = st.sheets,
            vaultEntries = st.vaultEntries,
            contacts = st.contacts,
            notifications = st.notifications,
            privacyEvents = st.privacyEvents,
            calcHistory = st.calcHistory,
            bookmarks = st.bookmarks,
            appGroups = st.appGroups,
            pinnedExternalApps = st.pinnedExternalApps,
            installedWebApps = st.installedWebApps
        )
        viewModelScope.launch(Dispatchers.IO) {
            store.save(bundle)
        }
    }

    fun showToast(msg: String) {
        toastJob?.cancel()
        _state.update { it.copy(toastMessage = msg) }
        toastJob = viewModelScope.launch {
            delay(2800L)
            _state.update { it.copy(toastMessage = null) }
        }
    }

    fun refreshTelemetry() {
        telemetryJob?.cancel()
        telemetryJob = viewModelScope.launch(Dispatchers.IO) {
            val t = SystemProbeHelper.gatherTelemetry(appContext)
            val net = NetworkStatusHelper.readSnapshot(appContext)
            val (maxSlots, ramBudgetMb) = computeRecentsCapacity()
            val caps = DeviceCapabilities.probe(appContext)
            _state.update {
                it.copy(
                    telemetry = t,
                    networkSnapshot = net,
                    maxRecentsSlots = maxSlots,
                    recentsRamBudgetMb = ramBudgetMb,
                    deviceCapabilities = caps,
                    imeEnabled = caps.imeEnabled,
                    imeSelected = caps.imeSelected
                )
            }
        }
    }

    fun refreshNetworkStatus() {
        viewModelScope.launch(Dispatchers.IO) {
            val net = NetworkStatusHelper.readSnapshot(appContext)
            _state.update { it.copy(networkSnapshot = net) }
        }
    }

    fun refreshImeStatus() {
        imeStatusJob?.cancel()
        imeStatusJob = viewModelScope.launch(Dispatchers.IO) {
            val enabled = ExperimentOsImeService.isImeEnabled(appContext)
            val selected = ExperimentOsImeService.isImeSelected(appContext)
            _state.update {
                it.copy(
                    imeEnabled = enabled,
                    imeSelected = selected
                )
            }
        }
    }

    fun refreshInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val apps = InstalledAppsHelper.listLaunchableApps(appContext)
            _state.update { it.copy(installedApps = apps) }
        }
    }

    fun toggleRadio(target: RadioToggleTarget) {
        val autoOk = ExperimentOsAccessibilityService.requestAutoRadioToggle(target)
        if (autoOk) {
            showToast("Auto-toggling ${target.displayName} via Accessibility...")
            viewModelScope.launch {
                delay(1400L)
                refreshNetworkStatus()
            }
        } else {
            when (target) {
                RadioToggleTarget.WIFI -> NetworkStatusHelper.openWifiPanel(appContext)
                RadioToggleTarget.DATA -> NetworkStatusHelper.openInternetPanel(appContext)
                RadioToggleTarget.BLUETOOTH -> NetworkStatusHelper.openBluetoothSettings(appContext)
                RadioToggleTarget.AIRPLANE -> NetworkStatusHelper.openAirplaneSettings(appContext)
            }
            showToast("Enable Accessibility in Settings → Launcher & Root for automatic one-tap toggles")
        }
    }

    fun upsertAppGroup(id: String?, name: String, builtInAppIds: List<String>, externalPackages: List<String>) {
        val cleanName = name.trim().ifBlank { "Folder" }
        val group = AppGroup(
            id = id ?: UUID.randomUUID().toString(),
            name = cleanName,
            builtInAppIds = builtInAppIds.distinct(),
            externalPackages = externalPackages.distinct()
        )
        _state.update { st ->
            val updated = if (id == null) st.appGroups + group
            else st.appGroups.map { if (it.id == id) group else it }
            st.copy(appGroups = updated)
        }
        persist()
        showToast("Saved group: $cleanName")
    }

    fun deleteAppGroup(id: String) {
        _state.update { st -> st.copy(appGroups = st.appGroups.filterNot { it.id == id }) }
        persist()
        showToast("Group removed")
    }

    fun toggleExternalAppPinned(packageName: String) {
        _state.update { st ->
            val next = if (packageName in st.pinnedExternalApps) {
                st.pinnedExternalApps - packageName
            } else {
                st.pinnedExternalApps + packageName
            }
            st.copy(pinnedExternalApps = next)
        }
        persist()
    }

    fun runManualCleanup() {
        viewModelScope.launch(Dispatchers.IO) {
            val activeArchives = _state.value.vaultEntries
                .mapNotNull { it.archiveFileName.takeIf { n -> n.isNotBlank() } }
                .toSet()
            val report = UpdateCleanupManager.runStaleCleanup(appContext, activeArchives)
            _state.update { it.copy(cleanupReport = report) }
            postNotification("Storage Hygiene", report.summary, "SYSTEM")
            showToast(report.summary)
        }
    }

    fun refreshAuthUser() {
        val email = try { Firebase.auth.currentUser?.email } catch (_: Exception) { null }
        _state.update { it.copy(signedInEmail = email) }
    }

    // Shield DNS Tracker-Blocking VPN
    fun requestStartShieldVpn() {
        _state.update { it.copy(pendingVpnStartNonce = it.pendingVpnStartNonce + 1) }
    }

    fun startShieldVpnAfterPermission() {
        val dnsIp = _state.value.settings.dnsProvider.ip
        try {
            val intent = Intent(appContext, ExperimentOsVpnService::class.java).apply {
                action = ExperimentOsVpnService.ACTION_START
                putExtra(ExperimentOsVpnService.EXTRA_DNS_IP, dnsIp)
            }
            ContextCompat.startForegroundService(appContext, intent)
            updateSettings { it.copy(vpnEnabled = true) }
            logPrivacyEvent("VPN_STARTED", "Shield DNS VPN active (upstream $dnsIp)")
            postNotification("Shield VPN Active", "Blocking trackers locally via DNS ($dnsIp).", "PRIVACY")
            showToast("Shield VPN enabled")
        } catch (e: Exception) {
            Log.e("ShieldVpn", "Could not start VPN service", e)
            showToast(e.localizedMessage ?: "Failed starting VPN")
        }
    }

    fun stopShieldVpn() {
        try {
            val intent = Intent(appContext, ExperimentOsVpnService::class.java).apply {
                action = ExperimentOsVpnService.ACTION_STOP
            }
            appContext.startService(intent)
        } catch (_: Exception) {
        }
        updateSettings { it.copy(vpnEnabled = false) }
        logPrivacyEvent("VPN_STOPPED", "Shield DNS VPN paused by user")
        showToast("Shield VPN paused")
    }

    fun setDnsProvider(provider: DnsProvider) {
        updateSettings { it.copy(dnsProvider = provider) }
        if (_state.value.vpnState.running) {
            try {
                val intent = Intent(appContext, ExperimentOsVpnService::class.java).apply {
                    action = ExperimentOsVpnService.ACTION_START
                    putExtra(ExperimentOsVpnService.EXTRA_DNS_IP, provider.ip)
                }
                ContextCompat.startForegroundService(appContext, intent)
            } catch (_: Exception) {
            }
        }
        showToast("DNS switched to ${provider.label} (${provider.ip})")
    }

    // Navigation & OS Chrome (Home = Compact Icon Recents with live RAM budget & auto-eviction)
    private fun upsertRecentWithBudget(
        st: ExperimentOsUiState,
        newTask: RecentTask
    ): Triple<List<RecentTask>, List<String>, Boolean> {
        val existing = st.recents.firstOrNull { it.taskKey == newTask.taskKey }
        if (existing != null) {
            val updatedTask = existing.copy(
                summary = newTask.summary,
                label = newTask.label.ifBlank { existing.label },
                externalActivity = newTask.externalActivity.ifBlank { existing.externalActivity },
                lastOpenedMs = System.currentTimeMillis()
            )
            return Triple(
                listOf(updatedTask) + st.recents.filterNot { it.taskKey == newTask.taskKey },
                emptyList(),
                false
            )
        }

        val remaining = st.recents.toMutableList()
        val evictedNames = mutableListOf<String>()
        val neededMb = newTask.estimatedRamMb

        while (
            remaining.size >= st.maxRecentsSlots ||
            (remaining.sumOf { it.estimatedRamMb } + neededMb) > st.recentsRamBudgetMb
        ) {
            val oldestUnpinned = remaining
                .filter { !it.pinned }
                .minByOrNull { it.lastOpenedMs }
                ?: break
            remaining.remove(oldestUnpinned)
            evictedNames.add(oldestUnpinned.displayTitle)
        }

        val stillOverCap = remaining.size >= st.maxRecentsSlots ||
            (remaining.sumOf { it.estimatedRamMb } + neededMb) > st.recentsRamBudgetMb

        return if (stillOverCap) {
            Triple(remaining, evictedNames, true)
        } else {
            Triple(listOf(newTask.copy(lastOpenedMs = System.currentTimeMillis())) + remaining, evictedNames, false)
        }
    }

    fun openApp(appId: OsAppId, bypassPinGate: Boolean = false) {
        val lockKey = "app:${appId.name}"
        if (!bypassPinGate && isAppPinLocked(lockKey)) {
            _state.update {
                it.copy(
                    pendingPinTarget = PendingPinTarget.Utility(appId),
                    globalSearchOpen = false,
                    shadeOpen = false,
                    riaOpen = false
                )
            }
            return
        }
        val summary = buildRecentSummary(appId)
        var evictedNames: List<String> = emptyList()
        var rejectedDueToRam = false

        _state.update { st ->
            val candidate = RecentTask(
                appId = appId,
                summary = summary,
                pinned = false,
                lastOpenedMs = System.currentTimeMillis(),
                estimatedRamMb = appId.estimatedRamMb,
                label = appId.title
            )
            val (nextRecents, evicted, overCap) = upsertRecentWithBudget(st, candidate)
            evictedNames = evicted
            rejectedDueToRam = overCap

            val prevApp = st.activeApp
            val nextHistory = if (prevApp != null && prevApp != appId) {
                (st.appHistory + prevApp).takeLast(12)
            } else st.appHistory

            st.copy(
                activeApp = appId,
                activeWebApp = null,
                appHistory = nextHistory,
                recents = nextRecents,
                shadeOpen = false,
                riaOpen = false
            )
        }

        if (evictedNames.isNotEmpty()) {
            val label = evictedNames.joinToString(", ")
            postNotification("RAM Manager", "Removed $label from Recents to accommodate ${appId.title}.", "SYSTEM")
        }
        if (rejectedDueToRam) {
            postNotification("Low RAM Capacity", "${appId.title} (${appId.estimatedRamMb} MB) wasn't kept in Recents because pinned apps fill memory.", "SYSTEM")
            showToast("RAM full: ${appId.title} won't stay in Recents")
        }
        if (appId == OsAppId.SETTINGS || appId == OsAppId.TERMINAL) {
            refreshTelemetry()
            refreshImeStatus()
        }
    }

    fun dismissOverlayPrompt() {
        _state.update { it.copy(pendingOverlayPromptApp = null) }
    }

    fun openExternalApp(
        appInfo: InstalledAppInfo,
        skipOverlayPrompt: Boolean = false,
        bypassPinGate: Boolean = false
    ) {
        val lockKey = "ext:${appInfo.packageName}"
        if (!bypassPinGate && isAppPinLocked(lockKey)) {
            _state.update {
                it.copy(
                    pendingPinTarget = PendingPinTarget.ExternalApp(appInfo),
                    globalSearchOpen = false,
                    shadeOpen = false,
                    riaOpen = false
                )
            }
            return
        }
        val settings = _state.value.settings
        val showBar = settings.floatingBackBarEnabled
        val hasOverlayPath = ExperimentOsBackBarService.canDrawOverlays(appContext) ||
            ExperimentOsAccessibilityService.connected.value

        if (showBar && !hasOverlayPath && !skipOverlayPrompt) {
            _state.update { it.copy(pendingOverlayPromptApp = appInfo) }
            return
        }

        val stSnap = _state.value
        val chromeConfig = ExternalChromeConfig(
            appLabel = appInfo.label,
            showTopHandle = settings.topShadeHandleEnabled,
            fullOsChrome = settings.fullOsChromeForExternalApps,
            privacyScore = stSnap.privacyScore,
            encrypted = settings.encryptionEnabled,
            vpnRunning = stSnap.vpnState.running,
            unreadCount = stSnap.unreadNotificationCount,
            batteryPercent = stSnap.telemetry?.batteryPercent ?: 100
        )
        val launched = InstalledAppsHelper.launchApp(
            context = appContext,
            packageName = appInfo.packageName,
            activityName = appInfo.activityName,
            showFloatingBackBar = showBar,
            chromeConfig = chromeConfig
        )
        _state.update { it.copy(pendingOverlayPromptApp = null) }
        if (!launched) {
            showToast("Could not launch ${appInfo.label}")
            return
        }
        var evictedNames: List<String> = emptyList()
        _state.update { st ->
            val candidate = RecentTask(
                appId = null,
                summary = "Device app",
                pinned = false,
                lastOpenedMs = System.currentTimeMillis(),
                estimatedRamMb = 92,
                externalPackage = appInfo.packageName,
                externalActivity = appInfo.activityName,
                label = appInfo.label
            )
            val (nextRecents, evicted, _) = upsertRecentWithBudget(st, candidate)
            evictedNames = evicted
            st.copy(recents = nextRecents, shadeOpen = false, riaOpen = false)
        }
        if (evictedNames.isNotEmpty()) {
            postNotification("RAM Manager", "Removed ${evictedNames.joinToString(", ")} from Recents for ${appInfo.label}.", "SYSTEM")
        }
    }

    fun openWebApp(webApp: InstalledWebApp, bypassPinGate: Boolean = false) {
        val lockKey = "web:${webApp.id}"
        if (!bypassPinGate && isAppPinLocked(lockKey)) {
            _state.update {
                it.copy(
                    pendingPinTarget = PendingPinTarget.WebApp(webApp),
                    globalSearchOpen = false,
                    shadeOpen = false,
                    riaOpen = false
                )
            }
            return
        }
        var evictedNames: List<String> = emptyList()
        _state.update { st ->
            val candidate = RecentTask(
                appId = null,
                summary = webApp.techBadge,
                pinned = false,
                lastOpenedMs = System.currentTimeMillis(),
                estimatedRamMb = 76,
                webAppId = webApp.id,
                label = webApp.name
            )
            val (nextRecents, evicted, _) = upsertRecentWithBudget(st, candidate)
            evictedNames = evicted
            st.copy(
                activeApp = null,
                activeWebApp = webApp,
                recents = nextRecents,
                shadeOpen = false,
                riaOpen = false
            )
        }
        if (evictedNames.isNotEmpty()) {
            postNotification("RAM Manager", "Removed ${evictedNames.joinToString(", ")} from Recents for ${webApp.name}.", "SYSTEM")
        }
    }

    fun openRecentTask(task: RecentTask) {
        when {
            task.appId != null -> openApp(task.appId)
            task.webAppId != null -> {
                val found = _state.value.installedWebApps.firstOrNull { it.id == task.webAppId }
                if (found != null) {
                    openWebApp(found)
                } else {
                    closeRecent(task)
                    showToast("Web app is no longer installed")
                }
            }
            task.externalPackage != null -> {
                openExternalApp(
                    InstalledAppInfo(
                        packageName = task.externalPackage,
                        label = task.displayTitle,
                        activityName = task.externalActivity
                    )
                )
            }
        }
    }

    fun navigateBackHistory() {
        val st = _state.value
        when {
            st.riaOpen -> setRiaOpen(false)
            st.shadeOpen -> setShadeOpen(false)
            st.activeWebApp != null -> goHomeRecents()
            st.activeApp != null && st.appHistory.isNotEmpty() -> {
                val prev = st.appHistory.last()
                _state.update {
                    it.copy(
                        activeApp = prev,
                        appHistory = it.appHistory.dropLast(1)
                    )
                }
            }
            st.activeApp != null -> goHomeRecents()
            else -> {
                // On root Home, trigger global Back via Accessibility (works for user-installed apps too)
                if (!ExperimentOsAccessibilityService.performBack()) {
                    showToast("No prior screen • Enable Accessibility for global Back across apps")
                }
            }
        }
    }

    fun goHomeRecents() {
        _state.update { st ->
            val updatedRecents = st.recents.map { task ->
                val appId = task.appId
                if (appId != null) task.copy(summary = buildRecentSummary(appId)) else task
            }
            st.copy(
                activeApp = null,
                activeWebApp = null,
                appHistory = emptyList(),
                recents = updatedRecents,
                shadeOpen = false,
                riaOpen = false
            )
        }
        refreshTelemetry()
    }

    fun closeRecent(task: RecentTask) {
        _state.update { st ->
            st.copy(
                recents = st.recents.filterNot { it.taskKey == task.taskKey },
                activeApp = if (task.appId != null && st.activeApp == task.appId) null else st.activeApp,
                activeWebApp = if (task.webAppId != null && st.activeWebApp?.id == task.webAppId) null else st.activeWebApp
            )
        }
    }

    fun togglePinRecent(task: RecentTask) {
        var nowPinned = false
        _state.update { st ->
            st.copy(
                recents = st.recents.map {
                    if (it.taskKey == task.taskKey) {
                        nowPinned = !it.pinned
                        it.copy(pinned = nowPinned)
                    } else it
                }
            )
        }
        showToast(if (nowPinned) "Pinned ${task.displayTitle}" else "Unpinned ${task.displayTitle}")
    }

    fun clearUnpinnedRecents() {
        _state.update { st ->
            st.copy(recents = st.recents.filter { it.pinned })
        }
        postNotification("Recents Cleared", "Unpinned tasks removed from Home.", "SYSTEM")
        showToast("Cleared unpinned recent apps")
    }

    fun setShadeOpen(open: Boolean) {
        _state.update { it.copy(shadeOpen = open) }
        if (open) {
            refreshTelemetry()
            markNotificationsRead()
        }
    }

    fun setRiaOpen(open: Boolean) {
        _state.update { it.copy(riaOpen = open) }
    }

    private fun buildRecentSummary(appId: OsAppId): String {
        val st = _state.value
        return when (appId) {
            OsAppId.CALCULATOR -> st.calcHistory.firstOrNull()?.let { "${it.expression} = ${it.result}" } ?: "Ready"
            OsAppId.NOTES -> "${st.notes.size} encrypted notes"
            OsAppId.FILES -> "${st.vaultEntries.count { !it.isFolder }} ZIP archives (${st.totalSavedPercent}% saved)"
            OsAppId.SPREADSHEET -> "${st.sheets.size} workbooks"
            OsAppId.WORD_EDITOR -> "${st.docs.size} documents"
            OsAppId.CAMERA -> "Private CameraX"
            OsAppId.GALLERY -> "${st.vaultEntries.count { !it.isFolder && (it.category == "photo" || it.category == "video") }} media"
            OsAppId.PHOTO_EDITOR -> "Photo Lab • Filters"
            OsAppId.RECORDER -> "${st.vaultEntries.count { !it.isFolder && it.category == "audio" }} voice memos"
            OsAppId.BROWSER -> "${st.blockedTrackersSession} trackers blocked"
            OsAppId.TERMINAL -> st.terminalCwd
            OsAppId.SETTINGS -> "Privacy Score ${st.privacyScore}/100"
        }
    }

    // Notifications & Privacy Events
    fun postNotification(title: String, message: String, category: String = "SYSTEM") {
        val notif = OsNotification(
            id = UUID.randomUUID().toString(),
            title = title,
            message = message,
            category = category,
            timestampMs = System.currentTimeMillis(),
            read = false
        )
        _state.update { it.copy(notifications = (listOf(notif) + it.notifications).take(35)) }
        persist()
    }

    fun dismissNotification(id: String) {
        _state.update { it.copy(notifications = it.notifications.filterNot { n -> n.id == id }) }
        persist()
    }

    fun clearAllNotifications() {
        _state.update { it.copy(notifications = emptyList()) }
        persist()
    }

    private fun markNotificationsRead() {
        _state.update { st ->
            st.copy(notifications = st.notifications.map { it.copy(read = true) })
        }
        persist()
    }

    fun logPrivacyEvent(type: String, detail: String) {
        val ev = PrivacyEvent(
            id = UUID.randomUUID().toString(),
            type = type,
            detail = detail,
            timestampMs = System.currentTimeMillis()
        )
        _state.update { it.copy(privacyEvents = (listOf(ev) + it.privacyEvents).take(80)) }
        persist()
    }

    fun recordTrackerBlocked(domain: String) {
        _state.update { st ->
            val ev = PrivacyEvent(
                id = UUID.randomUUID().toString(),
                type = "TRACKER_BLOCKED",
                detail = "Blocked tracker: $domain",
                timestampMs = System.currentTimeMillis()
            )
            st.copy(
                blockedTrackersSession = st.blockedTrackersSession + 1,
                privacyEvents = (listOf(ev) + st.privacyEvents).take(80)
            )
        }
        persist()
    }

    fun clearPrivacyLog() {
        _state.update { it.copy(privacyEvents = emptyList(), blockedTrackersSession = 0) }
        persist()
        showToast("Privacy activity log cleared")
    }

    // Settings, Theme Studio & Privacy Dashboard
    fun updateSettings(transform: (OsSettings) -> OsSettings) {
        _state.update {
            val next = transform(it.settings)
            syncSystemServicePrefs(next)
            it.copy(settings = next)
        }
        persist()
    }

    fun applyPrivacyPreset(preset: PrivacyPreset) {
        updateSettings { s ->
            when (preset) {
                PrivacyPreset.BALANCED -> s.copy(
                    privacyPreset = preset,
                    encryptionEnabled = true,
                    zipCompressionEnabled = true,
                    blockTrackers = true,
                    blockThirdPartyCookies = true,
                    browserJavaScript = true,
                    browserHttpsOnly = false,
                    browserDntGpc = true,
                    screenshotProtection = false,
                    riaOfflineOnly = false,
                    clipboardClearSeconds = 60
                )
                PrivacyPreset.HARDENED -> s.copy(
                    privacyPreset = preset,
                    encryptionEnabled = true,
                    zipCompressionEnabled = true,
                    blockTrackers = true,
                    blockThirdPartyCookies = true,
                    browserJavaScript = true,
                    browserHttpsOnly = true,
                    browserDntGpc = true,
                    screenshotProtection = true,
                    riaOfflineOnly = false,
                    clipboardClearSeconds = 30
                )
                PrivacyPreset.LOCKDOWN -> s.copy(
                    privacyPreset = preset,
                    encryptionEnabled = true,
                    zipCompressionEnabled = true,
                    blockTrackers = true,
                    blockThirdPartyCookies = true,
                    browserJavaScript = false,
                    browserHttpsOnly = true,
                    browserDntGpc = true,
                    screenshotProtection = true,
                    riaOfflineOnly = true,
                    clipboardClearSeconds = 10
                )
            }
        }
        logPrivacyEvent("PRESET_CHANGED", "Privacy preset set to ${preset.label}")
        postNotification("Privacy Shield Updated", "${preset.label} mode is now active.", "PRIVACY")
        showToast("${preset.label} privacy mode active")
    }

    fun copyWithAutoClear(label: String, text: String) {
        val cb = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText(label, text))
        val delaySec = _state.value.settings.clipboardClearSeconds
        clipboardClearJob?.cancel()
        if (delaySec > 0) {
            clipboardClearJob = viewModelScope.launch {
                delay(delaySec * 1000L)
                try {
                    cb.setPrimaryClip(ClipData.newPlainText("", ""))
                    logPrivacyEvent("CLIPBOARD_WIPED", "Auto-cleared clipboard after ${delaySec}s")
                } catch (_: Exception) {
                }
            }
            showToast("Copied (auto-clears in ${delaySec}s)")
        } else {
            showToast("Copied to clipboard")
        }
    }

    // Optional Offline PIN Screen Lock
    fun enableOfflinePin(pin: String) {
        if (pin.length < 4) {
            showToast("Enter at least 4 digits")
            return
        }
        val salt = crypto.generateSaltHex()
        val hash = crypto.hashPin(pin, salt)
        updateSettings { it.copy(lockEnabled = true, lockSaltHex = salt, lockPinHashHex = hash) }
        logPrivacyEvent("LOCK_ENABLED", "Offline salted SHA-256 screen lock enabled")
        showToast("Offline screen lock enabled")
    }

    fun disableOfflinePin() {
        updateSettings { it.copy(lockEnabled = false, lockSaltHex = "", lockPinHashHex = "") }
        _state.update { it.copy(isLocked = false) }
        logPrivacyEvent("LOCK_DISABLED", "Offline screen lock disabled")
        showToast("Screen lock disabled")
    }

    fun lockNow() {
        if (_state.value.settings.lockEnabled && _state.value.settings.lockPinHashHex.isNotBlank()) {
            _state.update { it.copy(isLocked = true, shadeOpen = false, riaOpen = false) }
        } else {
            showToast("Set an optional PIN in Settings → Security first")
        }
    }

    fun tryUnlock(pin: String): Boolean {
        val s = _state.value.settings
        val ok = crypto.verifyPin(pin, s.lockSaltHex, s.lockPinHashHex)
        if (ok) {
            _state.update { it.copy(isLocked = false) }
        }
        return ok
    }

    // Quick Contacts (for Ria offline calling/SMS)
    fun saveContact(label: String, phone: String) {
        if (label.isBlank()) return
        _state.update { st ->
            val existing = st.contacts.firstOrNull { it.label.equals(label, ignoreCase = true) }
            val updated = if (existing != null) {
                st.contacts.map { if (it.id == existing.id) it.copy(label = label.trim(), phone = phone.trim()) else it }
            } else {
                st.contacts + QuickContact(UUID.randomUUID().toString(), label.trim(), phone.trim())
            }
            st.copy(contacts = updated)
        }
        persist()
        showToast("Saved contact: $label")
    }

    fun deleteContact(id: String) {
        _state.update { st -> st.copy(contacts = st.contacts.filterNot { it.id == id }) }
        persist()
    }

    // Calculator
    fun addCalcHistory(expr: String, result: String) {
        val entry = CalculatorEntry(expr, result, System.currentTimeMillis())
        _state.update { it.copy(calcHistory = (listOf(entry) + it.calcHistory).take(25)) }
        persist()
    }

    fun clearCalcHistory() {
        _state.update { it.copy(calcHistory = emptyList()) }
        persist()
    }

    // Notes
    fun upsertNote(id: String?, title: String, body: String, tags: List<String>, pinned: Boolean) {
        val s = _state.value.settings
        val encrypt = s.encryptionEnabled && s.encryptNotes
        val note = OsNote(
            id = id ?: UUID.randomUUID().toString(),
            title = title.ifBlank { "Untitled Note" },
            body = body,
            tags = tags.filter { it.isNotBlank() },
            pinned = pinned,
            encrypted = encrypt,
            updatedAtMs = System.currentTimeMillis()
        )
        _state.update { st ->
            val list = if (id == null) listOf(note) + st.notes
            else listOf(note) + st.notes.filterNot { it.id == id }
            st.copy(notes = list.sortedByDescending { it.pinned })
        }
        persist()
        if (encrypt) logPrivacyEvent("ENCRYPTED_WRITE", "Saved encrypted note: ${note.title.take(28)}")
    }

    fun deleteNote(id: String) {
        _state.update { st -> st.copy(notes = st.notes.filterNot { it.id == id }) }
        persist()
    }

    // Word Editor Docs
    fun upsertDoc(id: String?, title: String, content: String) {
        val s = _state.value.settings
        val encrypt = s.encryptionEnabled && s.encryptDocsSheets
        val doc = OsWordDoc(
            id = id ?: UUID.randomUUID().toString(),
            title = title.ifBlank { "Untitled Document" },
            content = content,
            encrypted = encrypt,
            updatedAtMs = System.currentTimeMillis()
        )
        _state.update { st ->
            val list = if (id == null) listOf(doc) + st.docs
            else listOf(doc) + st.docs.filterNot { it.id == id }
            st.copy(docs = list)
        }
        persist()
    }

    fun deleteDoc(id: String) {
        _state.update { st -> st.copy(docs = st.docs.filterNot { it.id == id }) }
        persist()
    }

    // Spreadsheets
    fun upsertSheet(sheet: OsSheet) {
        val s = _state.value.settings
        val encrypt = s.encryptionEnabled && s.encryptDocsSheets
        val updated = sheet.copy(encrypted = encrypt, updatedAtMs = System.currentTimeMillis())
        _state.update { st ->
            val exists = st.sheets.any { it.id == updated.id }
            val list = if (exists) st.sheets.map { if (it.id == updated.id) updated else it }
            else listOf(updated) + st.sheets
            st.copy(sheets = list)
        }
        persist()
    }

    fun deleteSheet(id: String) {
        _state.update { st -> st.copy(sheets = st.sheets.filterNot { it.id == id }) }
        persist()
    }

    // ZIP Vault File Manager
    fun importMediaToZipVault(uri: Uri, folder: String = "/") {
        val s = _state.value.settings
        val encrypt = s.encryptionEnabled && if (folder == "/Photos") s.encryptMediaFiles else s.encryptVaultFiles
        viewModelScope.launch(Dispatchers.IO) {
            zipVault.importFromUri(uri, encrypt)
                .onSuccess { res ->
                    val entry = VaultEntry(
                        id = UUID.randomUUID().toString(),
                        name = res.displayName,
                        folder = folder,
                        category = res.mimeCategory,
                        archiveFileName = res.archiveFileName,
                        originalBytes = res.originalBytes,
                        compressedBytes = res.compressedBytes,
                        encrypted = res.encrypted
                    )
                    _state.update { st -> st.copy(vaultEntries = listOf(entry) + st.vaultEntries) }
                    persist()
                    logPrivacyEvent(
                        "ZIP_COMPRESSED",
                        "Compressed ${res.displayName} (${entry.savedPercent}% saved)"
                    )
                    postNotification(
                        "Saved to ZIP Vault",
                        "${res.displayName} compressed (${entry.savedPercent}% smaller).",
                        "UTILITY"
                    )
                    showToast("Compressed & saved (${entry.savedPercent}% smaller)")
                }
                .onFailure { e ->
                    showToast(e.localizedMessage ?: "Failed importing file")
                }
        }
    }

    fun saveBitmapToZipVault(bitmap: Bitmap, name: String) {
        val s = _state.value.settings
        val encrypt = s.encryptionEnabled && s.encryptMediaFiles
        viewModelScope.launch(Dispatchers.IO) {
            val bos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, bos)
            zipVault.storeBytesAsZip(name, bos.toByteArray(), "photo", encrypt)
                .onSuccess { res ->
                    val entry = VaultEntry(
                        id = UUID.randomUUID().toString(),
                        name = res.displayName,
                        folder = "/Photos",
                        category = "photo",
                        archiveFileName = res.archiveFileName,
                        originalBytes = res.originalBytes,
                        compressedBytes = res.compressedBytes,
                        encrypted = res.encrypted
                    )
                    _state.update { st -> st.copy(vaultEntries = listOf(entry) + st.vaultEntries) }
                    persist()
                    logPrivacyEvent("ZIP_COMPRESSED", "Photo Lab saved $name into ZIP Vault")
                    showToast("Saved $name to ZIP Vault")
                }
                .onFailure { e ->
                    showToast(e.localizedMessage ?: "Could not save photo")
                }
        }
    }

    fun saveTextToZipVault(name: String, content: String, folder: String = "/Documents") {
        val s = _state.value.settings
        val encrypt = s.encryptionEnabled && s.encryptVaultFiles
        viewModelScope.launch(Dispatchers.IO) {
            zipVault.storeBytesAsZip(name, content.toByteArray(Charsets.UTF_8), "document", encrypt)
                .onSuccess { res ->
                    val entry = VaultEntry(
                        id = UUID.randomUUID().toString(),
                        name = res.displayName,
                        folder = folder,
                        category = "document",
                        archiveFileName = res.archiveFileName,
                        originalBytes = res.originalBytes,
                        compressedBytes = res.compressedBytes,
                        encrypted = res.encrypted
                    )
                    _state.update { st -> st.copy(vaultEntries = listOf(entry) + st.vaultEntries) }
                    persist()
                    showToast("Exported $name (${entry.savedPercent}% compressed)")
                }
        }
    }

    fun saveAudioBytesToVault(name: String, audioBytes: ByteArray) {
        if (audioBytes.size < 64) {
            showToast("Recording was empty — try recording again")
            return
        }
        val s = _state.value.settings
        val encrypt = s.encryptionEnabled && s.encryptAudioMemos
        viewModelScope.launch(Dispatchers.IO) {
            zipVault.storeBytesAsZip(name, audioBytes, "audio", encrypt)
                .onSuccess { res ->
                    val entry = VaultEntry(
                        id = UUID.randomUUID().toString(),
                        name = res.displayName,
                        folder = "/Audio",
                        category = "audio",
                        archiveFileName = res.archiveFileName,
                        originalBytes = res.originalBytes,
                        compressedBytes = res.compressedBytes,
                        encrypted = res.encrypted
                    )
                    _state.update { st ->
                        val hasAudioFolder = st.vaultEntries.any { it.isFolder && it.name == "Audio" && it.folder == "/" }
                        val audioFolderList = if (hasAudioFolder) emptyList() else listOf(
                            VaultEntry(
                                id = "fld_audio",
                                name = "Audio",
                                folder = "/",
                                category = "folder",
                                isFolder = true
                            )
                        )
                        st.copy(vaultEntries = listOf(entry) + audioFolderList + st.vaultEntries)
                    }
                    persist()
                    val encLabel = if (res.encrypted) "encrypted" else "local"
                    logPrivacyEvent("ZIP_COMPRESSED", "Saved $encLabel voice memo: $name (${res.originalBytes} B)")
                    postNotification("Voice Memo Saved", "$name saved inside /Audio vault.", "UTILITY")
                    showToast("Saved $name to /Audio Vault")
                }
                .onFailure { e ->
                    showToast(e.localizedMessage ?: "Failed saving voice memo")
                }
        }
    }

    fun installApk(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            ApkInstallHelper.installApkFromUri(appContext, uri)
                .onSuccess { msg ->
                    logPrivacyEvent("APK_INSTALL_PROMPT", "Opened Android installer prompt for selected APK")
                    showToast(msg)
                    delay(2000L)
                    refreshInstalledApps()
                }
                .onFailure { e ->
                    showToast(e.localizedMessage ?: "Could not launch APK installer")
                }
        }
    }

    fun installWebAppZip(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            WebAppManager.installFromZipUri(appContext, uri)
                .onSuccess { webApp ->
                    _state.update { st ->
                        st.copy(installedWebApps = listOf(webApp) + st.installedWebApps.filterNot { it.id == webApp.id })
                    }
                    persist()
                    logPrivacyEvent("WEBAPP_INSTALLED", "Installed sandboxed web app: ${webApp.name}")
                    postNotification("Web App Installed", "${webApp.name} (${webApp.techBadge}) is ready in All Apps.", "UTILITY")
                    showToast("Installed ${webApp.name} — ready to launch")
                }
                .onFailure { e ->
                    showToast(e.localizedMessage ?: "Could not install web app ZIP")
                }
        }
    }

    fun uninstallWebApp(webAppId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            WebAppManager.deleteWebApp(appContext, webAppId)
            _state.update { st ->
                st.copy(
                    installedWebApps = st.installedWebApps.filterNot { it.id == webAppId },
                    recents = st.recents.filterNot { it.webAppId == webAppId },
                    activeWebApp = if (st.activeWebApp?.id == webAppId) null else st.activeWebApp
                )
            }
            persist()
            showToast("Web app uninstalled")
        }
    }

    fun dismissUpdateBanner() {
        val code = _state.value.osUpdateInfo.versionCode
        if (code > 0) {
            updateSettings { it.copy(updateBannerDismissedCode = code) }
        }
    }

    fun importCompatibleDocument(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val cr = appContext.contentResolver
                val mime = cr.getType(uri).orEmpty()
                val name = uri.lastPathSegment?.substringAfterLast('/') ?: "imported_${System.currentTimeMillis()}"
                val lower = name.lowercase(Locale.US)
                when {
                    lower.endsWith(".apk") || mime == "application/vnd.android.package-archive" -> {
                        InstalledAppsHelper.inspectApkMetadata(appContext, uri)
                            .onSuccess { meta ->
                                _state.update { it.copy(lastApkMetadata = meta) }
                                showToast("Inspected ${meta.label} (${meta.versionName}) — sideload manually in Android for safety")
                            }
                            .onFailure { e ->
                                showToast(e.localizedMessage ?: "Could not inspect APK")
                            }
                    }
                    lower.endsWith(".json") -> {
                        val text = cr.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
                        val decoded = store.decodeBackupJson(text)
                        if (decoded != null) {
                            _state.update { st ->
                                st.copy(
                                    notes = (decoded.notes + st.notes).distinctBy { it.id },
                                    docs = (decoded.docs + st.docs).distinctBy { it.id },
                                    sheets = (decoded.sheets + st.sheets).distinctBy { it.id },
                                    contacts = (decoded.contacts + st.contacts).distinctBy { it.id },
                                    appGroups = (decoded.appGroups + st.appGroups).distinctBy { it.id }
                                )
                            }
                            persist()
                            showToast("Imported Experiment OS backup data")
                        } else {
                            importMediaToZipVault(uri, "/Documents")
                        }
                    }
                    lower.endsWith(".txt") || lower.endsWith(".md") -> {
                        val text = cr.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
                        upsertNote(null, name.substringBeforeLast('.'), text, listOf("imported"), pinned = false)
                        importMediaToZipVault(uri, "/Documents")
                        showToast("Imported note: $name")
                    }
                    mime.startsWith("audio/") || lower.endsWith(".m4a") || lower.endsWith(".mp3") || lower.endsWith(".wav") -> {
                        val bytes = cr.openInputStream(uri)?.readBytes() ?: return@launch
                        saveAudioBytesToVault(name, bytes)
                    }
                    else -> importMediaToZipVault(uri, if (mime.startsWith("image/") || mime.startsWith("video/")) "/Photos" else "/Documents")
                }
            } catch (e: Exception) {
                showToast(e.localizedMessage ?: "Import failed")
            }
        }
    }

    fun createVaultFolder(name: String, parentFolder: String = "/") {
        val trimmed = name.trim().replace("/", "")
        if (trimmed.isBlank()) return
        val folder = VaultEntry(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            folder = parentFolder,
            category = "folder",
            isFolder = true
        )
        _state.update { st -> st.copy(vaultEntries = listOf(folder) + st.vaultEntries) }
        persist()
    }

    fun deleteVaultEntry(entry: VaultEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            if (!entry.isFolder && entry.archiveFileName.isNotBlank()) {
                zipVault.deleteArchive(entry.archiveFileName)
            }
            _state.update { st -> st.copy(vaultEntries = st.vaultEntries.filterNot { it.id == entry.id }) }
            persist()
            showToast("Removed ${entry.name}")
        }
    }

    suspend fun decompressVaultEntry(entry: VaultEntry): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            zipVault.decompressEntry(entry.archiveFileName, entry.encrypted)
        }

    // Bookmarks
    fun addBookmark(title: String, url: String) {
        val clean = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        _state.update { st ->
            st.copy(bookmarks = (listOf(title.ifBlank { clean } to clean) + st.bookmarks.filterNot { it.second == clean }).take(20))
        }
        persist()
        showToast("Bookmarked")
    }

    fun consumePendingBrowserUrl(): String? {
        val url = _state.value.pendingBrowserUrl
        if (url != null) _state.update { it.copy(pendingBrowserUrl = null) }
        return url
    }

    // Ria Hybrid Assistant (Offline Commands + Cloud AI)
    fun sendRiaMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isBlank()) return

        val userMsg = RiaMessage(UUID.randomUUID().toString(), true, text, "You")
        _state.update { it.copy(riaMessages = it.riaMessages + userMsg) }

        val st = _state.value
        val result = RiaCommandEngine.parse(
            rawInput = text,
            contacts = st.contacts,
            privacyScore = st.privacyScore,
            vaultCount = st.vaultEntries.count { !it.isFolder },
            savedBytes = st.totalSavedBytes
        )

        when (result) {
            is RiaCommandResult.OpenApp -> {
                appendRiaBot(result.reply, "Offline", "Opened ${result.appId.title}")
                openApp(result.appId)
            }
            is RiaCommandResult.OpenUrl -> {
                _state.update { it.copy(pendingBrowserUrl = result.url) }
                appendRiaBot(result.reply, "Offline", "Shield Web")
                openApp(OsAppId.BROWSER)
            }
            is RiaCommandResult.CreateNote -> {
                upsertNote(null, result.title, result.body, listOf("ria"), pinned = false)
                appendRiaBot(result.reply, "Offline", "Encrypted Note")
                postNotification("Ria Saved a Note", result.title, "RIA")
            }
            is RiaCommandResult.DialContact -> {
                val badge = if (result.phone != null) {
                    val ok = SystemProbeHelper.dialPhone(appContext, result.phone)
                    if (ok) "Dialer Opened" else "No Dialer"
                } else "Contact Needed"
                appendRiaBot(result.reply, "Offline", badge)
            }
            is RiaCommandResult.SmsContact -> {
                val badge = if (result.phone != null) {
                    val ok = SystemProbeHelper.sendSms(appContext, result.phone, result.body)
                    if (ok) "SMS Opened" else "No SMS App"
                } else "Contact Needed"
                appendRiaBot(result.reply, "Offline", badge)
            }
            is RiaCommandResult.SetPrivacyPreset -> {
                applyPrivacyPreset(result.preset)
                appendRiaBot(result.reply, "Offline", result.preset.label)
            }
            is RiaCommandResult.SetDarkMode -> {
                updateSettings { it.copy(darkTheme = result.dark) }
                appendRiaBot(result.reply, "Offline", if (result.dark) "Dark" else "Light")
            }
            is RiaCommandResult.SetPalette -> {
                updateSettings { it.copy(paletteId = result.paletteId) }
                appendRiaBot(result.reply, "Offline", "Theme Updated")
            }
            is RiaCommandResult.ToggleEncryption -> {
                updateSettings { it.copy(encryptionEnabled = result.enabled) }
                appendRiaBot(result.reply, "Offline", if (result.enabled) "AES-256 On" else "Off")
            }
            is RiaCommandResult.SetVpn -> {
                if (result.enabled) {
                    requestStartShieldVpn()
                    appendRiaBot(result.reply, "Offline", "Shield VPN")
                } else {
                    stopShieldVpn()
                    appendRiaBot(result.reply, "Offline", "VPN Paused")
                }
            }
            is RiaCommandResult.OpenNetworkPanel -> {
                when (result.panel) {
                    "wifi" -> {
                        toggleRadio(RadioToggleTarget.WIFI)
                        appendRiaBot(result.reply, "Offline", "Wi-Fi Toggle")
                    }
                    "bluetooth" -> {
                        toggleRadio(RadioToggleTarget.BLUETOOTH)
                        appendRiaBot(result.reply, "Offline", "Bluetooth Toggle")
                    }
                    "airplane" -> {
                        toggleRadio(RadioToggleTarget.AIRPLANE)
                        appendRiaBot(result.reply, "Offline", "Airplane Toggle")
                    }
                    "internet" -> {
                        toggleRadio(RadioToggleTarget.DATA)
                        appendRiaBot(result.reply, "Offline", "Data Toggle")
                    }
                    "quick_settings" -> {
                        if (!ExperimentOsAccessibilityService.performQuickSettings()) {
                            setShadeOpen(true)
                        }
                        appendRiaBot(result.reply, "Offline", "Quick Settings")
                    }
                    else -> appendRiaBot(result.reply, "Offline", "System Panel")
                }
            }
            is RiaCommandResult.ClearRecents -> {
                clearUnpinnedRecents()
                appendRiaBot(result.reply, "Offline", "Recents Cleared")
            }
            is RiaCommandResult.LockScreen -> {
                appendRiaBot(result.reply, "Offline", "Lock")
                lockNow()
            }
            is RiaCommandResult.RunTerminal -> {
                appendRiaBot(result.reply, "Offline", "Terminal")
                openApp(OsAppId.TERMINAL)
                runTerminalCommand(result.command)
            }
            is RiaCommandResult.InstantReply -> {
                appendRiaBot(result.reply, "Offline", result.badge)
            }
            RiaCommandResult.RouteToCloudAi -> {
                if (st.settings.riaOfflineOnly) {
                    val offlineDocsAnswer = RiaDocsKnowledge.findOfflineAnswer(appContext, text)
                    if (offlineDocsAnswer != null) {
                        appendRiaBot(offlineDocsAnswer, "Offline Docs", "Experiment OS Docs")
                    } else {
                        appendRiaBot(
                            "Ria Offline-Only mode is enabled in Privacy Settings, so I kept this query off the network. Ask me about Experiment OS features/how-to guides or disable Offline-Only in Settings → Privacy Dashboard.",
                            "Blocked Offline",
                            "Privacy Gate"
                        )
                        logPrivacyEvent("RIA_OFFLINE_GATE", "Blocked cloud AI query per offline-only setting")
                    }
                    return
                }
                val useGemma = when (st.settings.riaAiEngine) {
                    RiaAiEngine.GEMMA_4_31B -> true
                    RiaAiEngine.FIREBASE_AI -> false
                    RiaAiEngine.AUTO -> gemmaRepository.isApiKeyConfigured()
                }
                val modeBadge = if (useGemma) "Gemma 4 31B" else "Firebase AI"
                val docsContext = RiaDocsKnowledge.buildSystemDocsContext(appContext)
                val offlineFallback = RiaDocsKnowledge.findOfflineAnswer(appContext, text)

                riaJob?.cancel()
                val msgId = UUID.randomUUID().toString()
                _state.update {
                    it.copy(
                        riaMessages = it.riaMessages + RiaMessage(msgId, false, "", modeBadge),
                        riaCloudState = RiaCloudState.Loading
                    )
                }
                riaJob = viewModelScope.launch {
                    try {
                        val flow = if (useGemma) {
                            gemmaRepository.generateAnswer(text, docsContext)
                        } else {
                            aiRepository.streamAnswer(text, docsContext)
                        }
                        flow.collect { cloudState ->
                            _state.update { current ->
                                when (cloudState) {
                                    RiaCloudState.Loading -> current.copy(riaCloudState = cloudState)
                                    is RiaCloudState.Streaming -> current.copy(
                                        riaCloudState = cloudState,
                                        riaMessages = current.riaMessages.map { m ->
                                            if (m.id == msgId) m.copy(text = cloudState.partialText, modeLabel = modeBadge) else m
                                        }
                                    )
                                    is RiaCloudState.Error -> current.copy(
                                        riaCloudState = cloudState,
                                        riaMessages = current.riaMessages.map { m ->
                                            if (m.id == msgId) {
                                                if (offlineFallback != null) {
                                                    m.copy(text = offlineFallback, modeLabel = "Offline Docs", actionBadge = "Docs Fallback")
                                                } else {
                                                    m.copy(text = cloudState.message, modeLabel = "Error", actionBadge = "Offline Ready")
                                                }
                                            } else m
                                        }
                                    )
                                    RiaCloudState.Idle -> current.copy(riaCloudState = cloudState)
                                }
                            }
                        }
                        _state.update { it.copy(riaCloudState = RiaCloudState.Idle) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e("Ria", "Unexpected Ria stream error", e)
                        _state.update { it.copy(riaCloudState = RiaCloudState.Error(e.localizedMessage ?: "Request failed")) }
                    }
                }
            }
        }
    }

    private fun appendRiaBot(text: String, mode: String, badge: String? = null) {
        val msg = RiaMessage(UUID.randomUUID().toString(), false, text, mode, badge)
        _state.update { it.copy(riaMessages = it.riaMessages + msg) }
    }

    fun clearRiaChat() {
        riaJob?.cancel()
        _state.update {
            it.copy(
                riaCloudState = RiaCloudState.Idle,
                riaMessages = listOf(
                    RiaMessage("ria_reset", false, "Chat cleared. Give me an offline command or ask a question.", "Offline")
                )
            )
        }
    }

    // Built-in OS Terminal (Safe sandbox + real telemetry + Termux bridge)
    fun runTerminalCommand(raw: String) {
        val cmd = raw.trim()
        if (cmd.isBlank()) return
        val echoLine = TerminalLine(UUID.randomUUID().toString(), "$ cmd", isCommand = true)
        _state.update { it.copy(terminalLines = (it.terminalLines + echoLine.copy(text = "${it.terminalCwd} $ $cmd")).takeLast(120)) }

        val parts = cmd.split(Regex("\\s+"))
        val op = parts.first().lowercase(Locale.US)
        val arg = cmd.substringAfter(" ", "").trim()

        if (op == "clear") {
            _state.update { it.copy(terminalLines = emptyList()) }
            return
        }

        val st = _state.value
        val t = SystemProbeHelper.gatherTelemetry(appContext)
        val output: Pair<String, Boolean> = when (op) {
            "help" -> (
                "Built-in OS Terminal commands:\n" +
                    "  ls                List ZIP Vault files & folders\n" +
                    "  pwd               Print current vault path\n" +
                    "  zipinfo           Show ZIP compression & space saved\n" +
                    "  meminfo           Show live JVM/OS memory usage\n" +
                    "  df                Show internal storage capacity\n" +
                    "  uname             Show device arch & Android version\n" +
                    "  date              Print current system timestamp\n" +
                    "  whoami            Show sandbox user & root probe\n" +
                    "  privacy           Print privacy score & active shields\n" +
                    "  apps              List Experiment OS built-in apps\n" +
                    "  termux-info       Check Termux & su availability\n" +
                    "  echo <text>       Print text\n" +
                    "  su                Show root safety notice & copyable recipe\n" +
                    "  clear             Clear terminal output"
                ) to false
            "pwd" -> st.terminalCwd to false
            "ls" -> {
                val items = st.vaultEntries.map { e ->
                    if (e.isFolder) "[DIR]  ${e.name}/"
                    else "[ZIP]  ${e.name}  (${e.compressedBytes / 1024}KB, -${e.savedPercent}%${if (e.encrypted) ", AES256" else ""})"
                }
                (if (items.isEmpty()) "(vault empty)" else items.joinToString("\n")) to false
            }
            "zipinfo" -> (
                "ZIP Archives: ${st.vaultEntries.count { !it.isFolder }}\n" +
                    "Original:     ${st.totalOriginalBytes / 1024} KB\n" +
                    "Compressed:   ${st.totalCompressedBytes / 1024} KB\n" +
                    "Saved:        ${st.totalSavedBytes / 1024} KB (${st.totalSavedPercent}%)"
                ) to false
            "meminfo" -> "RAM Heap Used: ${t.usedRamMb} MB / ${t.maxRamMb} MB\nBattery: ${t.batteryPercent}%${if (t.isCharging) " (Charging)" else ""}" to false
            "df" -> String.format(Locale.US, "Internal Storage: %.2f GB free / %.2f GB total\nVault Folder: %d KB", t.freeStorageGb, t.totalStorageGb, zipVault.totalArchiveBytes() / 1024) to false
            "uname" -> "${UpdateCleanupManager.CURRENT_VERSION_NAME} ${t.arch} ${t.androidVersion} (${t.deviceModel})" to false
            "date" -> SimpleDateFormat("EEE MMM dd HH:mm:ss z yyyy", Locale.US).format(Date()) to false
            "whoami" -> "experiment_os_user (sandbox)" to false
            "privacy" -> (
                "Privacy Score: ${st.privacyScore}/100 (${st.settings.privacyPreset.label})\n" +
                    "AES-256-GCM:   ${if (st.settings.encryptionEnabled) "ON" else "OFF"}\n" +
                    "ZIP Storage:   ${if (st.settings.zipCompressionEnabled) "ON" else "OFF"}\n" +
                    "Tracker Block: ${if (st.settings.blockTrackers) "ON" else "OFF"}\n" +
                    "3P Cookies:    ${if (st.settings.blockThirdPartyCookies) "BLOCKED" else "ALLOWED"}\n" +
                    "Ria Offline:   ${if (st.settings.riaOfflineOnly) "ON" else "OFF"}"
                ) to false
            "apps" -> OsAppId.entries.joinToString("\n") { "${it.name.lowercase(Locale.US).padEnd(14)} ${it.title} — ${it.subtitle}" } to false
            "termux-info" -> (
                "Termux Installed: ${if (t.termuxInstalled) "YES (tap Open Termux below)" else "NO"}\n" +
                    "Default Launcher: ${if (t.isDefaultHomeLauncher) "YES" else "NO"}\n" +
                    "Architecture:     ${t.arch}"
                ) to false
            "echo" -> arg to false
            "su" -> "Elevated root execution is disabled inside Experiment OS for device safety." to true
            else -> "Unknown command '$op'. Type 'help' for available Experiment OS commands." to true
        }

        val outLine = TerminalLine(UUID.randomUUID().toString(), output.first, isError = output.second)
        _state.update { it.copy(terminalLines = (it.terminalLines + outLine).takeLast(120), telemetry = t) }
    }

    // Optional Cloud Backup & Sequential Delta OS Updates (Firestore)
    fun checkForOsUpdates() {
        viewModelScope.launch {
            val baseVer = maxOf(_state.value.settings.installedVersionCode, UpdateCleanupManager.CURRENT_VERSION_CODE)
            _state.update { it.copy(cloudBusy = true, cloudStatusMessage = "Checking Firestore for pending delta updates...") }
            cloudRepository.fetchPendingOsUpdates(baseVer)
                .onSuccess { list ->
                    val latest = list.lastOrNull()
                    if (latest != null) {
                        val summary = if (list.size > 1) {
                            "${list.size} sequential patches ready (${list.first().versionName} → ${latest.versionName})."
                        } else {
                            "Delta update available: ${latest.versionName}"
                        }
                        _state.update {
                            it.copy(
                                cloudBusy = false,
                                pendingUpdates = list,
                                osUpdateInfo = latest,
                                cloudStatusMessage = summary
                            )
                        }
                        postNotification("OS Update Available", summary, "SYSTEM")
                    } else {
                        _state.update {
                            it.copy(
                                cloudBusy = false,
                                pendingUpdates = emptyList(),
                                osUpdateInfo = OsUpdateInfo(
                                    versionName = UpdateCleanupManager.CURRENT_VERSION_NAME,
                                    versionCode = baseVer,
                                    channel = "stable",
                                    changelog = "Experiment OS is up to date.",
                                    updateAvailable = false
                                ),
                                cloudStatusMessage = "Experiment OS is up to date."
                            )
                        }
                    }
                }
                .onFailure { e ->
                    _state.update {
                        it.copy(
                            cloudBusy = false,
                            cloudStatusMessage = "Update check unavailable offline (${e.localizedMessage ?: "no connection"})."
                        )
                    }
                }
        }
    }

    /**
     * Applies ALL queued delta updates strictly one version at a time from OLDEST to NEWEST.
     * Large patches (> 1 MB) are downloaded as chunked Base64 ZIPs, verified with SHA-256,
     * extracted safely into sandboxed storage, and cleaned up afterward.
     */
    fun applyPendingDeltaUpdates() {
        val queue = _state.value.pendingUpdates.sortedBy { it.versionCode }
        if (queue.isEmpty() || _state.value.deltaUpdateBusy) return

        viewModelScope.launch {
            _state.update {
                it.copy(
                    deltaUpdateBusy = true,
                    deltaUpdateProgress = "Preparing ${queue.size} sequential update(s)..."
                )
            }
            var appliedCount = 0
            val remaining = queue.toMutableList()
            var failureMessage: String? = null

            for ((idx, update) in queue.withIndex()) {
                _state.update {
                    it.copy(deltaUpdateProgress = "[${idx + 1}/${queue.size}] Downloading ${update.versionName}...")
                }

                val chunks = if (update.chunkCount > 0) {
                    val fetched = cloudRepository.fetchUpdateChunks(update.id, update.chunkCount)
                    if (fetched.isFailure) {
                        failureMessage = "Stopped before ${update.versionName}: failed to fetch ZIP chunks."
                        break
                    }
                    fetched.getOrThrow()
                } else {
                    emptyList()
                }

                _state.update {
                    it.copy(deltaUpdateProgress = "[${idx + 1}/${queue.size}] Applying ${update.versionName}...")
                }

                val result = withContext(Dispatchers.IO) {
                    DeltaUpdateManager.applySingleDeltaPatch(appContext, update, chunks)
                }

                if (result.isSuccess) {
                    val patch = result.getOrThrow()
                    appliedCount++
                    remaining.remove(update)
                    RiaDocsKnowledge.invalidateCache()
                    updateSettings { s ->
                        s.copy(
                            installedVersionCode = maxOf(s.installedVersionCode, update.versionCode),
                            appliedPatchVersions = (s.appliedPatchVersions + update.versionCode).distinct().sorted(),
                            updateBannerDismissedCode = 0
                        )
                    }
                    postNotification("Patch Applied", patch.summary, "SYSTEM")
                } else {
                    failureMessage = "Stopped at ${update.versionName}: ${result.exceptionOrNull()?.localizedMessage ?: "patch failed"}"
                    break
                }
            }

            if (_state.value.settings.autoCleanupOnUpdate) {
                val activeArchives = _state.value.vaultEntries.mapNotNull { it.archiveFileName.takeIf { n -> n.isNotBlank() } }.toSet()
                val report = withContext(Dispatchers.IO) { UpdateCleanupManager.runStaleCleanup(appContext, activeArchives) }
                _state.update { it.copy(cleanupReport = report) }
            }

            val latestRemaining = remaining.lastOrNull()
            val finalStatus = failureMessage
                ?: "Applied $appliedCount sequential delta update(s) cleanly. Ria docs are up to date."
            _state.update {
                it.copy(
                    deltaUpdateBusy = false,
                    deltaUpdateProgress = finalStatus,
                    pendingUpdates = remaining,
                    osUpdateInfo = latestRemaining ?: OsUpdateInfo(
                        versionName = UpdateCleanupManager.CURRENT_VERSION_NAME,
                        versionCode = it.settings.installedVersionCode,
                        channel = "stable",
                        changelog = "All delta updates applied cleanly.",
                        updateAvailable = false
                    ),
                    cloudStatusMessage = finalStatus
                )
            }
            showToast(if (failureMessage != null) failureMessage else "Applied $appliedCount update(s)!")
        }
    }

    fun uploadBackupToCloud() {
        viewModelScope.launch {
            _state.update { it.copy(cloudBusy = true, cloudStatusMessage = "Uploading encrypted backup to Firestore...") }
            val st = _state.value
            val bundle = PersistedOsBundle(
                settings = st.settings,
                notes = st.notes,
                docs = st.docs,
                sheets = st.sheets,
                vaultEntries = st.vaultEntries,
                contacts = st.contacts,
                notifications = st.notifications,
                privacyEvents = st.privacyEvents,
                calcHistory = st.calcHistory,
                bookmarks = st.bookmarks,
                appGroups = st.appGroups,
                pinnedExternalApps = st.pinnedExternalApps,
                installedWebApps = st.installedWebApps
            )
            val payloadJson = withContext(Dispatchers.IO) { store.encodeBackupJson(bundle) }
            val totalItems = st.notes.size + st.docs.size + st.sheets.size + st.contacts.size + st.vaultEntries.size
            cloudRepository.uploadBackup(payloadJson, totalItems)
                .onSuccess {
                    val now = System.currentTimeMillis()
                    updateSettings { it.copy(lastBackupAtMs = now) }
                    _state.update {
                        it.copy(
                            cloudBusy = false,
                            cloudStatusMessage = "Backed up $totalItems items securely to your Google account."
                        )
                    }
                    postNotification("Cloud Backup Complete", "$totalItems items backed up to Firestore.", "PRIVACY")
                }
                .onFailure { e ->
                    _state.update {
                        it.copy(
                            cloudBusy = false,
                            cloudStatusMessage = e.localizedMessage ?: "Backup failed."
                        )
                    }
                }
        }
    }

    fun restoreBackupFromCloud() {
        viewModelScope.launch {
            _state.update { it.copy(cloudBusy = true, cloudStatusMessage = "Downloading backup from Firestore...") }
            cloudRepository.downloadLatestBackup()
                .onSuccess { backup ->
                    val decoded = withContext(Dispatchers.IO) { store.decodeBackupJson(backup.payloadJson) }
                    if (decoded == null) {
                        _state.update { it.copy(cloudBusy = false, cloudStatusMessage = "Backup data could not be decoded.") }
                        return@onSuccess
                    }
                    _state.update { st ->
                        st.copy(
                            settings = decoded.settings.copy(
                                lockEnabled = st.settings.lockEnabled,
                                lockSaltHex = st.settings.lockSaltHex,
                                lockPinHashHex = st.settings.lockPinHashHex
                            ),
                            notes = decoded.notes,
                            docs = decoded.docs,
                            sheets = decoded.sheets,
                            contacts = decoded.contacts,
                            bookmarks = decoded.bookmarks.ifEmpty { st.bookmarks },
                            calcHistory = decoded.calcHistory,
                            appGroups = decoded.appGroups.ifEmpty { st.appGroups },
                            pinnedExternalApps = decoded.pinnedExternalApps.ifEmpty { st.pinnedExternalApps },
                            cloudBusy = false,
                            cloudStatusMessage = "Restored ${backup.itemCount} items from ${backup.deviceName}."
                        )
                    }
                    persist()
                    postNotification("Cloud Restore Complete", "Imported settings, notes, docs, sheets, and contacts.", "PRIVACY")
                }
                .onFailure { e ->
                    _state.update {
                        it.copy(
                            cloudBusy = false,
                            cloudStatusMessage = e.localizedMessage ?: "Restore failed."
                        )
                    }
                }
        }
    }

    // Revoke Services/Permissions, Factory Reset & Remove OS
    fun revokeActiveServicesAndRuntimePerms() {
        val stopped = OsResetHelper.stopAllServices(appContext)
        val revokedOnKill = OsResetHelper.revokeRuntimePermissionsOnKill(appContext)
        refreshTelemetry()
        refreshImeStatus()
        _state.update {
            it.copy(
                accessibilityConnected = ExperimentOsAccessibilityService.connected.value,
                deviceCapabilities = DeviceCapabilities.probe(appContext)
            )
        }
        val msg = buildString {
            append("Stopped $stopped active services")
            if (revokedOnKill) append(" • runtime permissions queued for revoke")
        }
        logPrivacyEvent("PERMISSIONS_REVOKED", msg)
        showToast(msg)
    }

    fun disableAccessibilityNow() {
        val disabled = ExperimentOsAccessibilityService.disableService()
        if (disabled) {
            _state.update { it.copy(accessibilityConnected = false) }
            logPrivacyEvent("PERMISSION_REVOKED", "Accessibility service disconnected via disableSelf()")
            showToast("Accessibility service disabled")
        } else {
            ExperimentOsAccessibilityService.openAccessibilitySettings(appContext)
            showToast("Toggle off Experiment OS in Accessibility Settings")
        }
    }

    fun factoryResetExperimentOs(wipeKeystore: Boolean = true, revokeRuntimePerms: Boolean = true) {
        viewModelScope.launch {
            val report = withContext(Dispatchers.IO) {
                OsResetHelper.performFactoryReset(
                    context = appContext,
                    crypto = crypto,
                    wipeKeystore = wipeKeystore,
                    revokeRuntimePerms = revokeRuntimePerms
                )
            }
            val fresh = withContext(Dispatchers.IO) { store.load() }
            val telemetry = SystemProbeHelper.gatherTelemetry(appContext)
            val (maxSlots, ramBudgetMb) = computeRecentsCapacity()
            _state.update {
                ExperimentOsUiState(
                    settings = fresh.settings,
                    notes = fresh.notes,
                    docs = fresh.docs,
                    sheets = fresh.sheets,
                    vaultEntries = fresh.vaultEntries,
                    contacts = fresh.contacts,
                    notifications = fresh.notifications,
                    privacyEvents = fresh.privacyEvents,
                    calcHistory = fresh.calcHistory,
                    bookmarks = fresh.bookmarks,
                    appGroups = fresh.appGroups,
                    pinnedExternalApps = fresh.pinnedExternalApps,
                    installedWebApps = fresh.installedWebApps,
                    recents = emptyList(),
                    telemetry = telemetry,
                    keyFingerprint = crypto.keyFingerprint(),
                    hardwareKeyReady = crypto.isHardwareKeyReady(),
                    vpnState = ExperimentOsVpnService.vpnState.value,
                    accessibilityConnected = ExperimentOsAccessibilityService.connected.value,
                    networkSnapshot = NetworkStatusHelper.readSnapshot(appContext),
                    maxRecentsSlots = maxSlots,
                    recentsRamBudgetMb = ramBudgetMb,
                    gemmaKeyConfigured = gemmaRepository.isApiKeyConfigured(),
                    imeEnabled = ExperimentOsImeService.isImeEnabled(appContext),
                    imeSelected = ExperimentOsImeService.isImeSelected(appContext),
                    deviceCapabilities = DeviceCapabilities.probe(appContext),
                    installedApps = it.installedApps,
                    lastResetReport = report,
                    toastMessage = "Factory reset complete • ${report.summary}"
                )
            }
            toastJob?.cancel()
            toastJob = viewModelScope.launch {
                delay(4000L)
                _state.update { it.copy(toastMessage = null) }
            }
        }
    }

    fun openUninstallExperimentOs() {
        val isHome = SystemProbeHelper.gatherTelemetry(appContext).isDefaultHomeLauncher
        if (isHome) {
            showToast("Switch your Default Home Launcher first, then tap Uninstall")
            SystemProbeHelper.openHomeLauncherSettings(appContext)
            return
        }
        OsResetHelper.openUninstallOs(appContext)
    }

    // Global Search
    fun setGlobalSearchOpen(open: Boolean) {
        _state.update { it.copy(globalSearchOpen = open) }
    }

    // Per-App Privacy Lock (PIN)
    fun isAppPinLocked(lockKey: String): Boolean {
        val s = _state.value.settings
        return s.lockEnabled && s.lockPinHashHex.isNotBlank() && lockKey in s.lockedAppKeys
    }

    fun toggleAppPinLock(lockKey: String, displayName: String) {
        val s = _state.value.settings
        if (!s.lockEnabled || s.lockPinHashHex.isBlank()) {
            showToast("Set an offline PIN in Settings → Security first")
            return
        }
        val already = lockKey in s.lockedAppKeys
        updateSettings { prev ->
            prev.copy(
                lockedAppKeys = if (already) prev.lockedAppKeys - lockKey else (prev.lockedAppKeys + lockKey).distinct()
            )
        }
        logPrivacyEvent("APP_LOCK", "${if (already) "Unlocked" else "Locked"} $displayName with PIN")
        showToast(if (already) "$displayName unlocked" else "$displayName locked with PIN")
    }

    fun dismissPerAppPinPrompt() {
        _state.update { it.copy(pendingPinTarget = null) }
    }

    fun verifyPerAppPin(pin: String): Boolean {
        val target = _state.value.pendingPinTarget ?: return false
        val ok = tryUnlock(pin)
        if (ok) {
            _state.update { it.copy(pendingPinTarget = null) }
            when (target) {
                is PendingPinTarget.Utility -> openApp(target.appId, bypassPinGate = true)
                is PendingPinTarget.WebApp -> openWebApp(target.webApp, bypassPinGate = true)
                is PendingPinTarget.ExternalApp -> openExternalApp(target.appInfo, bypassPinGate = true)
            }
        }
        return ok
    }

    // Encrypted Portable .eosbak.zip Backup Export / Import
    fun exportEncryptedBackupZip(destUri: Uri, passphrase: String) {
        viewModelScope.launch {
            _state.update { it.copy(backupBusy = true, backupStatusMessage = "Encrypting portable backup ZIP...") }
            val st = _state.value
            val bundle = PersistedOsBundle(
                settings = st.settings,
                notes = st.notes,
                docs = st.docs,
                sheets = st.sheets,
                vaultEntries = st.vaultEntries,
                contacts = st.contacts,
                notifications = emptyList(),
                privacyEvents = emptyList(),
                calcHistory = st.calcHistory,
                bookmarks = st.bookmarks,
                appGroups = st.appGroups,
                pinnedExternalApps = st.pinnedExternalApps,
                installedWebApps = st.installedWebApps
            )
            val itemCount = st.notes.size + st.docs.size + st.sheets.size + st.contacts.size + st.vaultEntries.count { !it.isFolder }
            val result = withContext(Dispatchers.IO) {
                val json = store.encodeBackupJson(bundle)
                BackupZipManager.exportEncryptedZip(appContext, destUri, json, passphrase, itemCount)
            }
            result.onSuccess { exp ->
                val kb = (exp.bytesWritten / 1024L).coerceAtLeast(1L)
                _state.update {
                    it.copy(
                        backupBusy = false,
                        backupStatusMessage = "Exported ${exp.itemCount} items (${kb} KB) encrypted with AES-256-GCM."
                    )
                }
                logPrivacyEvent("BACKUP_EXPORTED", "Exported encrypted ZIP backup (${exp.itemCount} items)")
                showToast("Encrypted backup exported")
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        backupBusy = false,
                        backupStatusMessage = err.localizedMessage ?: "Export failed."
                    )
                }
            }
        }
    }

    fun importEncryptedBackupZip(sourceUri: Uri, passphrase: String) {
        viewModelScope.launch {
            _state.update { it.copy(backupBusy = true, backupStatusMessage = "Decrypting backup archive...") }
            val result = withContext(Dispatchers.IO) {
                BackupZipManager.importEncryptedZip(appContext, sourceUri, passphrase).mapCatching { json ->
                    store.decodeBackupJson(json) ?: error("Backup contents could not be parsed.")
                }
            }
            result.onSuccess { decoded ->
                _state.update { st ->
                    st.copy(
                        settings = decoded.settings.copy(
                            lockEnabled = st.settings.lockEnabled,
                            lockSaltHex = st.settings.lockSaltHex,
                            lockPinHashHex = st.settings.lockPinHashHex
                        ),
                        notes = decoded.notes,
                        docs = decoded.docs,
                        sheets = decoded.sheets,
                        contacts = decoded.contacts,
                        bookmarks = decoded.bookmarks,
                        calcHistory = decoded.calcHistory,
                        appGroups = decoded.appGroups,
                        pinnedExternalApps = decoded.pinnedExternalApps,
                        backupBusy = false,
                        backupStatusMessage = "Imported ${decoded.notes.size} notes, ${decoded.docs.size} docs, ${decoded.sheets.size} sheets, and settings."
                    )
                }
                persist()
                logPrivacyEvent("BACKUP_IMPORTED", "Imported encrypted ZIP backup archive")
                showToast("Backup restored successfully")
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        backupBusy = false,
                        backupStatusMessage = err.localizedMessage ?: "Import failed."
                    )
                }
            }
        }
    }

    // Storage & Battery Usage Analyzer
    fun runSystemAnalysis() {
        viewModelScope.launch {
            _state.update { it.copy(analyzerBusy = true) }
            val report = withContext(Dispatchers.IO) {
                SystemAnalyzerHelper.scan(appContext, _state.value.vaultEntries)
            }
            _state.update { it.copy(analysisReport = report, analyzerBusy = false) }
        }
    }

    fun clearAppCacheNow() {
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                SystemAnalyzerHelper.clearAppCache(appContext)
            }
            val kb = (bytes / 1024L).coerceAtLeast(0L)
            showToast(if (kb > 0L) "Cleared ${kb} KB of cache" else "Cache is already clean")
            runSystemAnalysis()
        }
    }

    // Custom Home Wallpaper Picker
    fun setCustomWallpaper(uri: Uri) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                WallpaperManagerHelper.saveFromUri(appContext, uri)
            }
            res.onSuccess { path ->
                updateSettings { it.copy(customWallpaperPath = path) }
                showToast("Custom home wallpaper applied")
            }.onFailure { err ->
                showToast(err.localizedMessage ?: "Could not apply wallpaper")
            }
        }
    }

    fun clearCustomWallpaper() {
        viewModelScope.launch(Dispatchers.IO) {
            WallpaperManagerHelper.clear(appContext)
        }
        updateSettings { it.copy(customWallpaperPath = "") }
        showToast("Restored default wallpaper")
    }

    fun clearLastCrashRecord() {
        OsCrashGuard.clearRecord(appContext)
        _state.update { it.copy(lastCrashRecord = null) }
        showToast("Diagnostic log cleared")
    }
}

sealed interface PendingPinTarget {
    val label: String
    data class Utility(val appId: OsAppId) : PendingPinTarget {
        override val label: String get() = appId.title
    }
    data class WebApp(val webApp: InstalledWebApp) : PendingPinTarget {
        override val label: String get() = webApp.name
    }
    data class ExternalApp(val appInfo: InstalledAppInfo) : PendingPinTarget {
        override val label: String get() = appInfo.label
    }
}
