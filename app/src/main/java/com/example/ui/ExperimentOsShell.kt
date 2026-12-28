package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import kotlin.math.roundToInt
import com.example.R
import com.example.core.*
import com.example.ui.components.*
import com.example.ui.theme.AlertAmber
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PrivacyEmerald
import com.example.ui.theme.ThreatCrimson
import com.example.ui.utilities.*
import com.example.viewmodel.ExperimentOsUiState
import com.example.viewmodel.ExperimentOsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ExperimentOsShell(viewModel: ExperimentOsViewModel) {
    val st by viewModel.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })

    // Live clock string
    var currentTime by remember { mutableStateOf(formatTimeNow()) }
    var currentDate by remember { mutableStateOf(formatDateNow()) }
    LaunchedEffect(Unit) {
        while (true) {
            currentTime = formatTimeNow()
            currentDate = formatDateNow()
            delay(15_000L)
        }
    }

    // Intercept system back button so OS chrome never accidentally dumps user out
    BackHandler(enabled = st.pendingPinTarget != null || st.globalSearchOpen || st.riaOpen || st.shadeOpen || st.activeApp != null || st.activeWebApp != null || pagerState.currentPage != 0) {
        when {
            st.pendingPinTarget != null -> viewModel.dismissPerAppPinPrompt()
            st.globalSearchOpen -> viewModel.setGlobalSearchOpen(false)
            st.riaOpen -> viewModel.setRiaOpen(false)
            st.shadeOpen -> viewModel.setShadeOpen(false)
            st.activeWebApp != null -> viewModel.goHomeRecents()
            st.activeApp != null -> viewModel.goHomeRecents()
            pagerState.currentPage != 0 -> scope.launch { pagerState.animateScrollToPage(0) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Wallpaper backdrop (supports user-picked gallery image with adjustable dim alpha)
        val customWallPath = st.settings.customWallpaperPath
        val customWallFile = remember(customWallPath) {
            customWallPath.takeIf { it.isNotBlank() }?.let { java.io.File(it) }?.takeIf { it.exists() }
        }
        if (customWallFile != null) {
            AsyncImage(
                model = customWallFile,
                contentDescription = "Custom Experiment OS Wallpaper",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        MaterialTheme.colorScheme.background.copy(
                            alpha = st.settings.wallpaperDimAlpha.coerceIn(0.15f, 0.90f)
                        )
                    )
            )
        } else if (st.settings.darkTheme) {
            val previewPainter = if (LocalInspectionMode.current) {
                painterResource(R.drawable.img_os_wallpaper_dark_1798329878278)
            } else null
            AsyncImage(
                model = R.drawable.img_os_wallpaper_dark_1798329878278,
                contentDescription = "Experiment OS Wallpaper",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                alpha = 0.72f,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.background.copy(alpha = 0.45f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.85f)
                            )
                        )
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                MaterialTheme.colorScheme.background,
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.08f)
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
        ) {
            // Custom OS Status Strip — Persistent Back/History + Pull/tap for Notification Shade
            OsStatusStrip(
                timeText = currentTime,
                privacyScore = st.privacyScore,
                encrypted = st.settings.encryptionEnabled,
                vpnRunning = st.vpnState.running,
                unreadCount = st.unreadNotificationCount,
                batteryPercent = st.telemetry?.batteryPercent ?: 82,
                onBackHistory = viewModel::navigateBackHistory,
                onToggleShade = { viewModel.setShadeOpen(!st.shadeOpen) },
                onPullDown = { viewModel.setShadeOpen(true) }
            )

            // Main Canvas: either active Utility app OR Desktop Pager (Home=Recents <-> All Apps)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AnimatedContent(
                    targetState = Pair(st.activeApp, st.activeWebApp),
                    transitionSpec = {
                        (fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
                            slideInVertically { it / 16 })
                            .togetherWith(fadeOut(spring(stiffness = Spring.StiffnessMedium)))
                    },
                    label = "os_app_switcher"
                ) { (active, activeWeb) ->
                    when {
                        activeWeb != null -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.background)
                            ) {
                                WebAppRunnerView(
                                    webApp = activeWeb,
                                    onBack = viewModel::navigateBackHistory,
                                    onUninstall = { viewModel.uninstallWebApp(activeWeb.id) }
                                )
                            }
                        }
                        active == null -> {
                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier.fillMaxSize()
                            ) { page ->
                                if (page == 0) {
                                    HomeRecentsScreen(
                                        state = st,
                                        timeText = currentTime,
                                        dateText = currentDate,
                                        onOpenApp = { viewModel.openApp(it) },
                                        onOpenRecentTask = viewModel::openRecentTask,
                                        onCloseRecent = viewModel::closeRecent,
                                        onTogglePinRecent = viewModel::togglePinRecent,
                                        onClearRecents = viewModel::clearUnpinnedRecents,
                                        onDismissUpdateBanner = viewModel::dismissUpdateBanner,
                                        onSwipeToAllApps = { scope.launch { pagerState.animateScrollToPage(1) } },
                                        onOpenShade = { viewModel.setShadeOpen(true) },
                                        onOpenRia = { viewModel.setRiaOpen(true) },
                                        onOpenGlobalSearch = { viewModel.setGlobalSearchOpen(true) },
                                        onToggleVpn = {
                                            if (st.vpnState.running) viewModel.stopShieldVpn()
                                            else viewModel.requestStartShieldVpn()
                                        }
                                    )
                                } else {
                                    AllAppsDrawerScreen(
                                        state = st,
                                        onOpenApp = viewModel::openApp,
                                        onOpenWebApp = viewModel::openWebApp,
                                        onOpenTermux = {
                                            if (!SystemProbeHelper.openTermux(context)) {
                                                viewModel.showToast("Termux app not installed — opening built-in Terminal")
                                                viewModel.openApp(OsAppId.TERMINAL)
                                            }
                                        },
                                        onLaunchExternalApp = viewModel::openExternalApp,
                                        onUpsertGroup = viewModel::upsertAppGroup,
                                        onDeleteGroup = viewModel::deleteAppGroup,
                                        onRefreshInstalledApps = viewModel::refreshInstalledApps,
                                        onBackToRecents = { scope.launch { pagerState.animateScrollToPage(0) } }
                                    )
                                }
                            }
                        }
                        else -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.background)
                            ) {
                                when (active) {
                                    OsAppId.CALCULATOR -> CalculatorApp(viewModel)
                                    OsAppId.NOTES -> NotesApp(viewModel)
                                    OsAppId.FILES -> FileManagerApp(viewModel)
                                    OsAppId.SPREADSHEET -> SpreadsheetApp(viewModel)
                                    OsAppId.WORD_EDITOR -> WordEditorApp(viewModel)
                                    OsAppId.PHOTO_EDITOR -> PhotoEditorApp(viewModel)
                                    OsAppId.CAMERA -> CameraApp(viewModel)
                                    OsAppId.GALLERY -> GalleryApp(viewModel)
                                    OsAppId.RECORDER -> VoiceRecorderApp(viewModel)
                                    OsAppId.BROWSER -> SecureBrowserApp(viewModel)
                                    OsAppId.TERMINAL -> TerminalApp(viewModel)
                                    OsAppId.SETTINGS -> SettingsApp(viewModel)
                                }
                            }
                        }
                    }
                }
            }

            // Minimal Chrome Dock: NO 3-button navigation, NO gesture bar — only Ria Orb & Home/Shade pill
            if (st.activeApp == null && st.activeWebApp == null) {
                HomeAnchorDock(
                    currentPage = pagerState.currentPage,
                    unreadCount = st.unreadNotificationCount,
                    onGoRecents = { scope.launch { pagerState.animateScrollToPage(0) } },
                    onGoAllApps = { scope.launch { pagerState.animateScrollToPage(1) } },
                    onOpenShade = { viewModel.setShadeOpen(true) },
                    onOpenRia = { viewModel.setRiaOpen(true) }
                )
            } else {
                // Respect bottom safe area even when utility is open
                Spacer(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars))
            }
        }

        // Custom Notification & Quick Controls Shade Overlay
        AnimatedVisibility(
            visible = st.shadeOpen,
            enter = slideInVertically(initialOffsetY = { -it }, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut()
        ) {
            NotificationShadeOverlay(
                state = st,
                onDismiss = { viewModel.setShadeOpen(false) },
                onToggleVpn = {
                    if (st.vpnState.running) viewModel.stopShieldVpn()
                    else viewModel.requestStartShieldVpn()
                },
                onOpenWifiPanel = { viewModel.toggleRadio(RadioToggleTarget.WIFI) },
                onOpenInternetPanel = { viewModel.toggleRadio(RadioToggleTarget.DATA) },
                onOpenBluetooth = { viewModel.toggleRadio(RadioToggleTarget.BLUETOOTH) },
                onOpenAirplane = { viewModel.toggleRadio(RadioToggleTarget.AIRPLANE) },
                onOpenVolume = { NetworkStatusHelper.openVolumePanel(context) },
                onToggleTrackers = { viewModel.updateSettings { it.copy(blockTrackers = !it.blockTrackers) } },
                onToggleEncryption = { viewModel.updateSettings { it.copy(encryptionEnabled = !it.encryptionEnabled) } },
                onToggleHttps = { viewModel.updateSettings { it.copy(browserHttpsOnly = !it.browserHttpsOnly) } },
                onToggleRiaOffline = { viewModel.updateSettings { it.copy(riaOfflineOnly = !it.riaOfflineOnly) } },
                onToggleDark = { viewModel.updateSettings { it.copy(darkTheme = !it.darkTheme) } },
                onToggleScreenshot = { viewModel.updateSettings { it.copy(screenshotProtection = !it.screenshotProtection) } },
                onLock = { viewModel.lockNow() },
                onOpenSettings = { viewModel.openApp(OsAppId.SETTINGS) },
                onDismissNotification = viewModel::dismissNotification,
                onClearAll = viewModel::clearAllNotifications
            )
        }

        // Ria Hybrid Assistant Overlay Sheet
        AnimatedVisibility(
            visible = st.riaOpen,
            enter = slideInVertically(initialOffsetY = { it / 2 }, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut()
        ) {
            RiaAssistantOverlay(
                state = st,
                onDismiss = { viewModel.setRiaOpen(false) },
                onSend = viewModel::sendRiaMessage,
                onClearChat = viewModel::clearRiaChat
            )
        }

        // Global Search Overlay (Apps, Utilities, Notes, Docs, Sheets, Vault)
        AnimatedVisibility(
            visible = st.globalSearchOpen,
            enter = fadeIn() + slideInVertically { -it / 4 },
            exit = fadeOut() + slideOutVertically { -it / 4 }
        ) {
            GlobalSearchOverlay(
                state = st,
                onDismiss = { viewModel.setGlobalSearchOpen(false) },
                onOpenUtility = { viewModel.openApp(it) },
                onOpenDeviceApp = { viewModel.openExternalApp(it) },
                onOpenWebApp = { viewModel.openWebApp(it) }
            )
        }

        // Per-App Privacy Lock PIN Gate Dialog
        st.pendingPinTarget?.let { target ->
            var pinAttempt by remember(target) { mutableStateOf("") }
            var pinError by remember(target) { mutableStateOf(false) }
            AlertDialog(
                onDismissRequest = viewModel::dismissPerAppPinPrompt,
                icon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = PrivacyEmerald) },
                title = { Text("Unlock ${target.label}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Enter your offline Experiment OS PIN to open ${target.label}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = pinAttempt,
                            onValueChange = {
                                pinAttempt = it.filter { ch -> ch.isDigit() }.take(8)
                                pinError = false
                            },
                            label = { Text("PIN") },
                            isError = pinError,
                            supportingText = if (pinError) {{ Text("Incorrect PIN — try again") }} else null,
                            singleLine = true,
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("per_app_pin_input")
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (!viewModel.verifyPerAppPin(pinAttempt)) {
                                pinError = true
                                pinAttempt = ""
                            }
                        },
                        modifier = Modifier.testTag("per_app_pin_unlock_button")
                    ) { Text("Unlock") }
                },
                dismissButton = {
                    TextButton(onClick = viewModel::dismissPerAppPinPrompt) { Text("Cancel") }
                }
            )
        }

        // Optional Offline PIN Screen Lock Overlay
        if (st.isLocked) {
            OfflineLockScreen(
                timeText = currentTime,
                dateText = currentDate,
                privacyScore = st.privacyScore,
                onVerifyPin = viewModel::tryUnlock
            )
        }

        // Crisp Toast Banner
        AnimatedVisibility(
            visible = st.toastMessage != null,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 96.dp, start = 24.dp, end = 24.dp)
        ) {
            st.toastMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.inverseSurface,
                    shadowElevation = 6.dp
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // One-tap prompt explaining why Android hides the floating Back/Shade bar until granted
        st.pendingOverlayPromptApp?.let { targetApp ->
            AlertDialog(
                onDismissRequest = viewModel::dismissOverlayPrompt,
                icon = {
                    Icon(
                        Icons.Rounded.Layers,
                        contentDescription = null,
                        tint = PrivacyEmerald
                    )
                },
                title = { Text("Run Apps Inside Experiment OS") },
                text = {
                    Text(
                        "To wrap ${targetApp.label} inside Experiment OS's top utility bar (← Back, clock, emerald Shade handle, privacy score, battery %, and ⌂ Home), Android requires either Display Over Apps or Accessibility permission.\n\nEnable one now, or open ${targetApp.label} without the OS bar."
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.logPrivacyEvent("PERMISSION_PROMPT", "Opened Overlay permission from app launch")
                            viewModel.dismissOverlayPrompt()
                            ExperimentOsBackBarService.openOverlaySettings(context)
                        },
                        modifier = Modifier.testTag("overlay_prompt_grant_button")
                    ) { Text("Grant Overlay") }
                },
                dismissButton = {
                    Row {
                        TextButton(
                            onClick = {
                                viewModel.logPrivacyEvent("PERMISSION_PROMPT", "Opened Accessibility from app launch")
                                viewModel.dismissOverlayPrompt()
                                ExperimentOsAccessibilityService.openAccessibilitySettings(context)
                            }
                        ) { Text("Accessibility") }
                        TextButton(
                            onClick = { viewModel.openExternalApp(targetApp, skipOverlayPrompt = true) }
                        ) { Text("Open Anyway") }
                    }
                }
            )
        }
    }
}

@Composable
private fun OsStatusStrip(
    timeText: String,
    privacyScore: Int,
    encrypted: Boolean,
    vpnRunning: Boolean,
    unreadCount: Int,
    batteryPercent: Int,
    onBackHistory: () -> Unit,
    onToggleShade: () -> Unit,
    onPullDown: () -> Unit
) {
    var dragAccum by remember { mutableFloatStateOf(0f) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { dragAccum = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        dragAccum += dragAmount
                        if (dragAccum > 36f) {
                            dragAccum = 0f
                            onPullDown()
                        }
                    }
                )
            }
            .clickable(onClick = onToggleShade)
            .padding(start = 6.dp, end = 18.dp, top = 2.dp, bottom = 2.dp)
            .testTag("status_strip"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            IconButton(
                onClick = onBackHistory,
                modifier = Modifier.testTag("status_back_history_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back / History",
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = timeText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold
            )
            if (unreadCount > 0) {
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = CircleShape
                ) {
                    Text(
                        text = "$unreadCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // Prominent pull-down handle signaling Experiment OS Control Shade (below Android's top edge)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(50.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(PrivacyEmerald.copy(alpha = 0.72f))
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Pull down Experiment OS Shade",
                tint = PrivacyEmerald.copy(alpha = 0.8f),
                modifier = Modifier.size(14.dp)
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (vpnRunning) {
                Icon(
                    imageVector = Icons.Rounded.VpnKey,
                    contentDescription = "Shield VPN Active",
                    tint = PrivacyEmerald,
                    modifier = Modifier.size(14.dp)
                )
            }
            if (encrypted) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "AES-256 Encrypted",
                    tint = PrivacyEmerald,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = "S$privacyScore",
                style = MaterialTheme.typography.labelSmall,
                color = PrivacyEmerald,
                fontWeight = FontWeight.Bold
            )
            Icon(
                imageVector = Icons.Rounded.BatteryStd,
                contentDescription = "Battery",
                tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "$batteryPercent%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun HomeRecentsScreen(
    state: ExperimentOsUiState,
    timeText: String,
    dateText: String,
    onOpenApp: (OsAppId) -> Unit,
    onOpenRecentTask: (RecentTask) -> Unit,
    onCloseRecent: (RecentTask) -> Unit,
    onTogglePinRecent: (RecentTask) -> Unit,
    onClearRecents: () -> Unit,
    onDismissUpdateBanner: () -> Unit,
    onSwipeToAllApps: () -> Unit,
    onOpenShade: () -> Unit,
    onOpenRia: () -> Unit,
    onOpenGlobalSearch: () -> Unit,
    onToggleVpn: () -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val recentsColumns = when {
            maxWidth >= 820.dp -> 8
            maxWidth >= 600.dp -> 7
            maxWidth >= 480.dp -> 6
            else -> 5
        }
        val horizontalPad = if (maxWidth >= 700.dp) 32.dp else 20.dp
        val showUpdateBanner = state.osUpdateInfo.updateAvailable &&
            state.osUpdateInfo.versionCode > state.settings.updateBannerDismissedCode

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = horizontalPad),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
        // Ambient Hero Header (dragging down anywhere here opens Experiment OS Control Shade instead of Android's)
        var headerDragY by remember { mutableFloatStateOf(0f) }
        Column(
            modifier = Modifier
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { headerDragY = 0f },
                        onVerticalDrag = { _, dragAmount ->
                            if (dragAmount > 0f) {
                                headerDragY += dragAmount
                                if (headerDragY > 42f) {
                                    headerDragY = 0f
                                    onOpenShade()
                                }
                            } else {
                                headerDragY = 0f
                            }
                        }
                    )
                }
                .padding(top = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column {
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = dateText,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = CircleShape,
                            color = PrivacyEmerald.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, PrivacyEmerald.copy(alpha = 0.55f)),
                            modifier = Modifier.testTag("home_version_badge")
                        ) {
                            Text(
                                text = "v${UpdateCleanupManager.CURRENT_VERSION_NAME.substringAfterLast(' ')}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = PrivacyEmerald,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                PrivacyScorePill(
                    score = state.privacyScore,
                    onClick = { onOpenApp(OsAppId.SETTINGS) }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Quick Telemetry Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TelemetryChip(
                    icon = Icons.Rounded.FolderZip,
                    label = "ZIP Saved",
                    value = "${state.totalSavedPercent}%",
                    tint = PrivacyEmerald,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenApp(OsAppId.FILES) }
                )
                TelemetryChip(
                    icon = Icons.Rounded.Shield,
                    label = "Blocked",
                    value = "${state.blockedTrackersSession}",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenApp(OsAppId.BROWSER) }
                )
                TelemetryChip(
                    icon = Icons.Rounded.Memory,
                    label = "RAM",
                    value = "${state.telemetry?.usedRamMb ?: 0} MB",
                    tint = AlertAmber,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenApp(OsAppId.TERMINAL) }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Ria quick prompt pill
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onOpenRia)
                    .testTag("home_ria_prompt_bar"),
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(50)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Ask Ria",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (state.settings.riaOfflineOnly)
                            "Ask Ria (Offline commands active)..."
                        else
                            "Command Ria or ask anything...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(
                        onClick = onOpenGlobalSearch,
                        modifier = Modifier.testTag("home_global_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Global Search",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenShade,
                        modifier = Modifier.testTag("home_shade_icon_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Notifications,
                            contentDescription = "Notification shade",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Live System Widgets Strip (toggleable in Settings -> Theme)
            if (state.settings.showWidgetVpn || state.settings.showWidgetQuickActions) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.settings.showWidgetVpn) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (state.vpnState.running) PrivacyEmerald.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f),
                            border = BorderStroke(
                                1.dp,
                                if (state.vpnState.running) PrivacyEmerald.copy(alpha = 0.6f)
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable(onClick = onToggleVpn)
                                .testTag("widget_vpn_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.VpnKey,
                                    contentDescription = "Shield VPN widget",
                                    tint = if (state.vpnState.running) PrivacyEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        if (state.vpnState.running) "VPN Active" else "VPN Off",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (state.vpnState.running) PrivacyEmerald else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        "${state.vpnState.trackersBlocked} DNS blocked",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    if (state.settings.showWidgetQuickActions) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onOpenApp(OsAppId.TERMINAL) }
                                .testTag("widget_terminal_shortcut")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Terminal,
                                    contentDescription = "Open Terminal",
                                    tint = PrivacyEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Terminal", style = MaterialTheme.typography.labelMedium)
                                    Text(
                                        "${state.notes.size} notes • ${state.vaultEntries.count { !it.isFolder }} vault",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showUpdateBanner) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("optional_update_banner"),
                    shape = MaterialTheme.shapes.medium,
                    color = PrivacyEmerald.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, PrivacyEmerald.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.SystemUpdate,
                            contentDescription = "Update available",
                            tint = PrivacyEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Update available: ${state.osUpdateInfo.versionName}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "Optional — you can keep using your current version.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        TextButton(onClick = { onOpenApp(OsAppId.SETTINGS) }) {
                            Text("View")
                        }
                        TextButton(onClick = onDismissUpdateBanner) {
                            Text("Later")
                        }
                    }
                }
            }
        }

        // Middle Recents Workspace: fills the space between the Ria bar and Live RAM bar
        var selectedRecentForMenu by remember { mutableStateOf<RecentTask?>(null) }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(top = 14.dp, bottom = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recents (${state.recents.size}/${state.maxRecentsSlots})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.recents.any { !it.pinned }) {
                        TextButton(
                            onClick = onClearRecents,
                            modifier = Modifier.testTag("clear_recents_button")
                        ) {
                            Text("Clear", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    TextButton(
                        onClick = onSwipeToAllApps,
                        modifier = Modifier.testTag("swipe_all_apps_hint")
                    ) {
                        Text("All Apps", style = MaterialTheme.typography.labelLarge)
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (state.recents.isEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.68f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Rounded.RocketLaunch,
                            contentDescription = null,
                            tint = PrivacyEmerald,
                            modifier = Modifier.size(30.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Ready for your first workspace",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "No recent apps yet. Start with a quick action below or swipe left for All Apps.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = { onOpenApp(OsAppId.TERMINAL) },
                                modifier = Modifier.testTag("first_run_terminal_hint")
                            ) {
                                Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Terminal")
                            }
                            FilledTonalButton(
                                onClick = { onOpenApp(OsAppId.NOTES) },
                                modifier = Modifier.testTag("first_run_notes_hint")
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Notes")
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(onClick = onSwipeToAllApps) {
                                Icon(Icons.Rounded.GridView, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("All Apps")
                            }
                            OutlinedButton(onClick = onToggleVpn) {
                                Icon(Icons.Rounded.VpnKey, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (state.vpnState.running) "VPN On" else "Enable VPN")
                            }
                        }
                    }
                }
            } else {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.62f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    shape = MaterialTheme.shapes.large
                ) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(recentsColumns),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(state.recents, key = { it.taskKey }) { task ->
                            RecentIconTile(
                                task = task,
                                onClick = { onOpenRecentTask(task) },
                                onLongClick = { selectedRecentForMenu = task },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // Bottom Live RAM capacity bar (anchored directly below the icons, above the dock)
        val ramUsed = state.recentsRamUsedMb
        val ramBudget = state.recentsRamBudgetMb.coerceAtLeast(1)
        val ramFraction = (ramUsed.toFloat() / ramBudget.toFloat()).coerceIn(0f, 1f)
        val ramTint = when {
            ramFraction >= 0.90f -> ThreatCrimson
            ramFraction >= 0.70f -> AlertAmber
            else -> PrivacyEmerald
        }
        if (state.settings.showWidgetRam) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 10.dp)
                    .testTag("recents_ram_bar"),
                color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.80f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Live RAM • $ramUsed / $ramBudget MB",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${(ramFraction * 100).toInt()}% • Long-press icon",
                            style = MaterialTheme.typography.labelSmall,
                            color = ramTint
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { ramFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50)),
                        color = ramTint,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                }
            }
        }

        selectedRecentForMenu?.let { task ->
            val taskAppId = task.appId
            val dialogAccent = when {
                taskAppId != null -> osAppAccent(taskAppId)
                task.webAppId != null -> PrivacyEmerald
                else -> MaterialTheme.colorScheme.secondary
            }
            AlertDialog(
                onDismissRequest = { selectedRecentForMenu = null },
                icon = {
                    when {
                        taskAppId != null -> Icon(
                            imageVector = osAppIcon(taskAppId),
                            contentDescription = task.displayTitle,
                            tint = dialogAccent
                        )
                        task.webAppId != null -> Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = task.displayTitle,
                            tint = dialogAccent
                        )
                        task.externalPackage != null -> InstalledAppIcon(
                            packageName = task.externalPackage,
                            label = task.displayTitle,
                            size = 32.dp,
                            cornerRadius = 10.dp
                        )
                    }
                },
                title = { Text(task.displayTitle) },
                text = {
                    Text(
                        "${task.summary}\nMemory footprint: ~${task.estimatedRamMb} MB\n\nChoose whether to ${if (task.pinned) "unpin" else "pin"} this app in Recents or remove it to free memory."
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onTogglePinRecent(task)
                            selectedRecentForMenu = null
                        },
                        modifier = Modifier.testTag("recent_dialog_pin_button")
                    ) {
                        Text(if (task.pinned) "Unpin" else "Pin")
                    }
                },
                dismissButton = {
                    Row {
                        TextButton(
                            onClick = {
                                onCloseRecent(task)
                                selectedRecentForMenu = null
                            },
                            modifier = Modifier.testTag("recent_dialog_remove_button")
                        ) {
                            Text("Remove", color = ThreatCrimson)
                        }
                        TextButton(onClick = { selectedRecentForMenu = null }) {
                            Text("Cancel")
                        }
                    }
                }
            )
        }
        }
    }
}

@Composable
private fun TelemetryChip(
    icon: ImageVector,
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(14.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun InstalledAppIcon(
    packageName: String,
    label: String,
    size: Dp = 48.dp,
    cornerRadius: Dp = 14.dp
) {
    val context = LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, packageName) {
        value = withContext(Dispatchers.IO) {
            InstalledAppsHelper.loadAppIconBitmap(context, packageName)
        }
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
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
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentIconTile(
    task: RecentTask,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appId = task.appId
    val accent = when {
        appId != null -> osAppAccent(appId)
        task.webAppId != null -> PrivacyEmerald
        else -> MaterialTheme.colorScheme.secondary
    }
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("recent_icon_${task.taskKey.replace(':', '_').lowercase(Locale.US)}"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(if (task.externalPackage != null) Color.Transparent else accent.copy(alpha = 0.20f))
                    .border(
                        width = if (task.pinned) 1.5.dp else 1.dp,
                        color = if (task.pinned) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(15.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                when {
                    appId != null -> Icon(
                        imageVector = osAppIcon(appId),
                        contentDescription = "${task.displayTitle} (${task.estimatedRamMb} MB)",
                        tint = accent,
                        modifier = Modifier.size(23.dp)
                    )
                    task.webAppId != null -> Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = "${task.displayTitle} (Web App)",
                        tint = PrivacyEmerald,
                        modifier = Modifier.size(23.dp)
                    )
                    task.externalPackage != null -> InstalledAppIcon(
                        packageName = task.externalPackage,
                        label = task.displayTitle,
                        size = 46.dp,
                        cornerRadius = 14.dp
                    )
                }
            }
            if (task.pinned) {
                Box(
                    modifier = Modifier
                        .offset(x = 3.dp, y = (-3).dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Pinned",
                        tint = Color.White,
                        modifier = Modifier.size(10.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = task.displayTitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = "${task.estimatedRamMb}M",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun AllAppsDrawerScreen(
    state: ExperimentOsUiState,
    onOpenApp: (OsAppId) -> Unit,
    onOpenWebApp: (InstalledWebApp) -> Unit,
    onOpenTermux: () -> Unit,
    onLaunchExternalApp: (InstalledAppInfo) -> Unit,
    onUpsertGroup: (id: String?, name: String, builtInAppIds: List<String>, externalPackages: List<String>) -> Unit,
    onDeleteGroup: (String) -> Unit,
    onRefreshInstalledApps: () -> Unit,
    onBackToRecents: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(AppCategory.ALL) }
    var openedGroup by remember { mutableStateOf<AppGroup?>(null) }
    var editingGroup by remember { mutableStateOf<AppGroup?>(null) }
    var showGroupEditor by remember { mutableStateOf(false) }

    val filteredApps = remember(query, selectedCategory) {
        OsAppId.entries.filter { app ->
            val matchesCat = selectedCategory == AppCategory.ALL || app.category == selectedCategory
            val matchesQuery = query.isBlank() ||
                app.title.contains(query, ignoreCase = true) ||
                app.subtitle.contains(query, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    val filteredInstalled = remember(query, state.installedApps) {
        if (query.isBlank()) state.installedApps
        else state.installedApps.filter {
            it.label.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "All Apps",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = {
                        editingGroup = null
                        showGroupEditor = true
                    },
                    modifier = Modifier.testTag("add_app_group_button")
                ) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Group")
                }
                TextButton(onClick = onBackToRecents) {
                    Text("Recents")
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search apps, folders & installed...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("app_drawer_search")
        )

        Spacer(modifier = Modifier.height(10.dp))

        // App Groups / Folders horizontal strip
        if (state.appGroups.isNotEmpty() && selectedCategory == AppCategory.ALL && query.isBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Groups (${state.appGroups.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(state.appGroups, key = { it.id }) { group ->
                    val builtInMembers = group.builtInAppIds.mapNotNull { id ->
                        OsAppId.entries.firstOrNull { it.name == id }
                    }
                    val totalCount = builtInMembers.size + group.externalPackages.size
                    Surface(
                        modifier = Modifier
                            .width(126.dp)
                            .clip(MaterialTheme.shapes.large)
                            .clickable { openedGroup = group }
                            .testTag("app_group_card_${group.id}"),
                        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // 2x2 mini icon preview grid inside folder
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .padding(6.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        MiniFolderDot(builtInMembers.getOrNull(0))
                                        MiniFolderDot(builtInMembers.getOrNull(1))
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        MiniFolderDot(builtInMembers.getOrNull(2))
                                        MiniFolderDot(builtInMembers.getOrNull(3))
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = group.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$totalCount apps",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AppCategory.entries) { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat.label) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 102.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 12.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(filteredApps, key = { it.name }) { app ->
                val accent = osAppAccent(app)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                        .clickable { onOpenApp(app) }
                        .testTag("drawer_app_${app.name.lowercase(Locale.US)}"),
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(accent.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = osAppIcon(app),
                                contentDescription = app.title,
                                tint = accent,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = app.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = app.category.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            if (selectedCategory == AppCategory.ALL || selectedCategory == AppCategory.SYSTEM) {
                item(key = "external_termux") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .clickable(onClick = onOpenTermux)
                            .testTag("drawer_app_termux"),
                        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, PrivacyEmerald.copy(alpha = 0.45f)),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(PrivacyEmerald.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Code,
                                    contentDescription = "Launch Termux",
                                    tint = PrivacyEmerald,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Termux",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Text(
                                text = if (state.telemetry?.termuxInstalled == true) "Installed" else "Bridge",
                                style = MaterialTheme.typography.labelSmall,
                                color = PrivacyEmerald,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (selectedCategory == AppCategory.ALL && state.installedWebApps.isNotEmpty()) {
                item(
                    key = "webapps_header",
                    span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }
                ) {
                    Text(
                        text = "Installed Web Apps (${state.installedWebApps.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = PrivacyEmerald,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
                items(
                    state.installedWebApps.filter {
                        query.isBlank() || it.name.contains(query, ignoreCase = true)
                    },
                    key = { "web_${it.id}" }
                ) { webApp ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .clickable { onOpenWebApp(webApp) }
                            .testTag("drawer_web_${webApp.id}"),
                        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.82f),
                        border = BorderStroke(1.dp, PrivacyEmerald.copy(alpha = 0.35f)),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(PrivacyEmerald.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Public,
                                    contentDescription = webApp.name,
                                    tint = PrivacyEmerald,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = webApp.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Web App",
                                style = MaterialTheme.typography.labelSmall,
                                color = PrivacyEmerald,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (selectedCategory == AppCategory.ALL && filteredInstalled.isNotEmpty()) {
                item(
                    key = "installed_header",
                    span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Installed Device Apps (${filteredInstalled.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = onRefreshInstalledApps) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh installed apps", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Refresh")
                        }
                    }
                }
                items(filteredInstalled, key = { "ext_${it.packageName}" }) { extApp ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .clickable { onLaunchExternalApp(extApp) }
                            .testTag("drawer_ext_${extApp.packageName}"),
                        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            InstalledAppIcon(
                                packageName = extApp.packageName,
                                label = extApp.label,
                                size = 48.dp,
                                cornerRadius = 14.dp
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = extApp.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Device App",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    // Folder expanded view dialog
    openedGroup?.let { group ->
        val builtIns = group.builtInAppIds.mapNotNull { id -> OsAppId.entries.firstOrNull { it.name == id } }
        val externals = group.externalPackages.mapNotNull { pkg ->
            state.installedApps.firstOrNull { it.packageName == pkg } ?: InstalledAppInfo(pkg, pkg.substringAfterLast('.'))
        }
        AlertDialog(
            onDismissRequest = { openedGroup = null },
            icon = { Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(group.name) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (builtIns.isEmpty() && externals.isEmpty()) {
                        Text("No apps in this group yet. Tap Edit to add apps.", style = MaterialTheme.typography.bodySmall)
                    }
                    builtIns.forEach { app ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable {
                                    openedGroup = null
                                    onOpenApp(app)
                                },
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(osAppIcon(app), contentDescription = app.title, tint = osAppAccent(app), modifier = Modifier.size(20.dp))
                                Text(app.title, style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                    externals.forEach { ext ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable {
                                    openedGroup = null
                                    onLaunchExternalApp(ext)
                                },
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                InstalledAppIcon(
                                    packageName = ext.packageName,
                                    label = ext.label,
                                    size = 24.dp,
                                    cornerRadius = 7.dp
                                )
                                Text(ext.label, style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        editingGroup = group
                        openedGroup = null
                        showGroupEditor = true
                    }
                ) { Text("Edit") }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            onDeleteGroup(group.id)
                            openedGroup = null
                        }
                    ) { Text("Delete", color = ThreatCrimson) }
                    TextButton(onClick = { openedGroup = null }) { Text("Close") }
                }
            }
        )
    }

    // Group creation / editor dialog
    if (showGroupEditor) {
        AppGroupEditorDialog(
            initial = editingGroup,
            installedApps = state.installedApps,
            onDismiss = { showGroupEditor = false },
            onSave = { name, builtIns, externals ->
                onUpsertGroup(editingGroup?.id, name, builtIns, externals)
                showGroupEditor = false
            }
        )
    }
}

@Composable
private fun MiniFolderDot(app: OsAppId?) {
    Box(
        modifier = Modifier
            .size(18.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(
                if (app != null) osAppAccent(app).copy(alpha = 0.25f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)
            ),
        contentAlignment = Alignment.Center
    ) {
        if (app != null) {
            Icon(
                imageVector = osAppIcon(app),
                contentDescription = null,
                tint = osAppAccent(app),
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

@Composable
private fun AppGroupEditorDialog(
    initial: AppGroup?,
    installedApps: List<InstalledAppInfo>,
    onDismiss: () -> Unit,
    onSave: (name: String, builtInIds: List<String>, externalPackages: List<String>) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    val selectedBuiltIns = remember {
        mutableStateListOf<String>().apply { addAll(initial?.builtInAppIds ?: emptyList()) }
    }
    val selectedExternals = remember {
        mutableStateListOf<String>().apply { addAll(initial?.externalPackages ?: emptyList()) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New App Group" else "Edit App Group") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("group_name_input")
                )
                Text("Experiment OS Utilities", style = MaterialTheme.typography.labelLarge)
                OsAppId.entries.forEach { app ->
                    val checked = app.name in selectedBuiltIns
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable {
                                if (checked) selectedBuiltIns.remove(app.name)
                                else selectedBuiltIns.add(app.name)
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = {
                                if (it && !checked) selectedBuiltIns.add(app.name)
                                else if (!it && checked) selectedBuiltIns.remove(app.name)
                            }
                        )
                        Icon(osAppIcon(app), contentDescription = null, tint = osAppAccent(app), modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(app.title, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (installedApps.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Installed Device Apps", style = MaterialTheme.typography.labelLarge)
                    installedApps.take(60).forEach { ext ->
                        val checked = ext.packageName in selectedExternals
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable {
                                    if (checked) selectedExternals.remove(ext.packageName)
                                    else selectedExternals.add(ext.packageName)
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    if (it && !checked) selectedExternals.add(ext.packageName)
                                    else if (!it && checked) selectedExternals.remove(ext.packageName)
                                }
                            )
                            InstalledAppIcon(
                                packageName = ext.packageName,
                                label = ext.label,
                                size = 22.dp,
                                cornerRadius = 6.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(ext.label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.ifBlank { "Folder" }, selectedBuiltIns.toList(), selectedExternals.toList()) },
                modifier = Modifier.testTag("save_group_button")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun HomeAnchorDock(
    currentPage: Int,
    unreadCount: Int,
    onGoRecents: () -> Unit,
    onGoAllApps: () -> Unit,
    onOpenShade: () -> Unit,
    onOpenRia: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Page indicator pill (Home Recents <-> All Apps)
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.86f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onGoRecents,
                    modifier = Modifier.testTag("dock_recents_button")
                ) {
                    Icon(
                        Icons.Rounded.ViewCarousel,
                        contentDescription = "Home Recents",
                        tint = if (currentPage == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onGoAllApps,
                    modifier = Modifier.testTag("dock_all_apps_button")
                ) {
                    Icon(
                        Icons.Rounded.Apps,
                        contentDescription = "All Apps",
                        tint = if (currentPage == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onOpenShade,
                    modifier = Modifier.testTag("dock_shade_button")
                ) {
                    BadgedBox(
                        badge = {
                            if (unreadCount > 0) {
                                Badge { Text("$unreadCount") }
                            }
                        }
                    ) {
                        Icon(
                            Icons.Rounded.Notifications,
                            contentDescription = "Notifications Shade",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Glowing Ria Orb
        Surface(
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .clickable(onClick = onOpenRia)
                .testTag("ria_orb_button"),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            shadowElevation = 8.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                PrivacyEmerald
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = "Open Ria Assistant",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
private fun NotificationShadeOverlay(
    state: ExperimentOsUiState,
    onDismiss: () -> Unit,
    onToggleVpn: () -> Unit,
    onOpenWifiPanel: () -> Unit,
    onOpenInternetPanel: () -> Unit,
    onOpenBluetooth: () -> Unit,
    onOpenAirplane: () -> Unit,
    onOpenVolume: () -> Unit,
    onToggleTrackers: () -> Unit,
    onToggleEncryption: () -> Unit,
    onToggleHttps: () -> Unit,
    onToggleRiaOffline: () -> Unit,
    onToggleDark: () -> Unit,
    onToggleScreenshot: () -> Unit,
    onLock: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismissNotification: (String) -> Unit,
    onClearAll: () -> Unit
) {
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, dragOffsetY.roundToInt()) }
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.97f))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onVerticalDrag = { _, dragAmount ->
                        val next = (dragOffsetY + dragAmount).coerceAtMost(0f)
                        dragOffsetY = next
                    },
                    onDragEnd = {
                        if (dragOffsetY < -140f) {
                            dragOffsetY = 0f
                            onDismiss()
                        } else {
                            dragOffsetY = 0f
                        }
                    },
                    onDragCancel = {
                        dragOffsetY = 0f
                    }
                )
            }
            .testTag("notification_shade_overlay")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            // Header — strictly NO close button ("Only upward drag no buttons")
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Control Shade",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    "Shield ${state.privacyScore}/100 • ${state.settings.privacyPreset.label}" +
                        if (state.vpnState.running) " • VPN On" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = PrivacyEmerald
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Live Connectivity & VPN Toggles Row (3x2 compact grid)
            val net = state.networkSnapshot
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MiniToggleTile(
                    label = "Wi-Fi",
                    active = net.wifiEnabled || net.wifiConnected,
                    icon = Icons.Rounded.Wifi,
                    onClick = onOpenWifiPanel,
                    modifier = Modifier.weight(1f).testTag("shade_tile_wifi")
                )
                MiniToggleTile(
                    label = "Data",
                    active = net.cellularConnected,
                    icon = Icons.Rounded.SignalCellularAlt,
                    onClick = onOpenInternetPanel,
                    modifier = Modifier.weight(1f).testTag("shade_tile_data")
                )
                MiniToggleTile(
                    label = "Bluetooth",
                    active = net.bluetoothEnabled,
                    icon = Icons.Rounded.Bluetooth,
                    onClick = onOpenBluetooth,
                    modifier = Modifier.weight(1f).testTag("shade_tile_bluetooth")
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MiniToggleTile(
                    label = "Airplane",
                    active = net.airplaneModeOn,
                    icon = Icons.Rounded.AirplanemodeActive,
                    onClick = onOpenAirplane,
                    modifier = Modifier.weight(1f).testTag("shade_tile_airplane")
                )
                MiniToggleTile(
                    label = "Shield VPN",
                    active = state.vpnState.running,
                    icon = Icons.Rounded.VpnKey,
                    onClick = onToggleVpn,
                    modifier = Modifier.weight(1f).testTag("shade_tile_vpn")
                )
                MiniToggleTile(
                    label = "Volume",
                    active = false,
                    icon = Icons.Rounded.VolumeUp,
                    onClick = onOpenVolume,
                    modifier = Modifier.weight(1f).testTag("shade_tile_volume")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Quick Privacy & OS Controls 2x4 Grid
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                QuickTile("Trackers", state.settings.blockTrackers, Icons.Rounded.Block, onToggleTrackers, Modifier.weight(1f))
                QuickTile("AES-256", state.settings.encryptionEnabled, Icons.Rounded.Lock, onToggleEncryption, Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                QuickTile("HTTPS Only", state.settings.browserHttpsOnly, Icons.Rounded.Https, onToggleHttps, Modifier.weight(1f))
                QuickTile("Ria Offline", state.settings.riaOfflineOnly, Icons.Rounded.CloudOff, onToggleRiaOffline, Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                QuickTile(if (state.settings.darkTheme) "Dark UI" else "Light UI", state.settings.darkTheme, Icons.Rounded.DarkMode, onToggleDark, Modifier.weight(1f))
                QuickTile("No Capture", state.settings.screenshotProtection, Icons.Rounded.NoPhotography, onToggleScreenshot, Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                QuickTile("Lock Now", state.settings.lockEnabled, Icons.Rounded.PhonelinkLock, onLock, Modifier.weight(1f))
                QuickTile("Settings", false, Icons.Rounded.Tune, onOpenSettings, Modifier.weight(1f))
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Notifications (${state.notifications.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (state.notifications.isNotEmpty()) {
                    TextButton(onClick = onClearAll) { Text("Clear all") }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (state.notifications.isEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Text(
                        "All quiet — no pending privacy or system alerts.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp),
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(state.notifications, key = { it.id }) { notif ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val badgeColor = when (notif.category) {
                                    "PRIVACY" -> PrivacyEmerald
                                    "RIA" -> MaterialTheme.colorScheme.primary
                                    else -> AlertAmber
                                }
                                StatusDotBadge(badgeColor)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(notif.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                    Text(notif.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        "${notif.category} • ${formatRelative(notif.timestampMs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = badgeColor
                                    )
                                }
                                IconButton(onClick = { onDismissNotification(notif.id) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss notification", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            // Bottom drag handle indicator (non-button, swipe upward to dismiss)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .width(56.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f))
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Swipe up to return Home",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MiniToggleTile(
    label: String,
    active: Boolean,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(54.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        color = if (active) PrivacyEmerald.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (active) PrivacyEmerald.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        ),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) PrivacyEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickTile(
    label: String,
    active: Boolean,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(58.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    label,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    if (active) "On" else "Off",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun RiaAssistantOverlay(
    state: ExperimentOsUiState,
    onDismiss: () -> Unit,
    onSend: (String) -> Unit,
    onClearChat: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(state.riaMessages.size) {
        if (state.riaMessages.isNotEmpty()) {
            listState.animateScrollToItem(state.riaMessages.lastIndex)
        }
    }

    val quickChips = listOf(
        "open settings",
        "enable vpn",
        "toggle wifi",
        "open terminal",
        "status",
        "new note Check backups",
        "privacy lockdown"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(onClick = onDismiss)
    ) {
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.78f)
                .clickable(enabled = false, onClick = {}),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, PrivacyEmerald))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Column {
                            Text("Ria Assistant", style = MaterialTheme.typography.titleLarge)
                            val engineSummary = when {
                                state.settings.riaOfflineOnly -> "Offline-Only Privacy Mode"
                                state.settings.riaAiEngine == RiaAiEngine.GEMMA_4_31B -> "Offline + Gemma 4 31B"
                                state.settings.riaAiEngine == RiaAiEngine.FIREBASE_AI -> "Offline + Firebase AI"
                                state.gemmaKeyConfigured -> "Auto • Gemma 4 31B"
                                else -> "Auto • Firebase AI (Keyless)"
                            }
                            Text(
                                engineSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = PrivacyEmerald
                            )
                        }
                    }
                    Row {
                        IconButton(onClick = onClearChat) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear Ria chat")
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_ria_button")) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close Ria")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(quickChips) { chip ->
                        SuggestionChip(
                            onClick = { onSend(chip) },
                            label = { Text(chip, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.riaMessages, key = { it.id }) { msg ->
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = if (msg.fromUser) Alignment.End else Alignment.Start
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (msg.fromUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.widthIn(max = 310.dp)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                    Text(
                                        text = msg.text.ifBlank { "Thinking..." },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (msg.fromUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                    )
                                    if (!msg.fromUser) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = listOfNotNull(msg.modeLabel, msg.actionBadge).joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (msg.modeLabel == "Error") ThreatCrimson else PrivacyEmerald
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text("Command or question...") },
                        singleLine = true,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ria_input_field")
                    )
                    FilledIconButton(
                        onClick = {
                            if (input.isNotBlank()) {
                                onSend(input)
                                input = ""
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("ria_send_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send to Ria")
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineLockScreen(
    timeText: String,
    dateText: String,
    privacyScore: Int,
    onVerifyPin: (String) -> Boolean
) {
    var entered by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Rounded.Lock, contentDescription = "Locked", tint = PrivacyEmerald, modifier = Modifier.size(34.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Text(timeText, style = MaterialTheme.typography.displayLarge)
            Text(dateText, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(6.dp))
            Text("Offline Encrypted Lock • Shield $privacyScore", style = MaterialTheme.typography.labelSmall, color = PrivacyEmerald)
            Spacer(modifier = Modifier.height(24.dp))

            // PIN dots
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(4.coerceAtLeast(entered.length.coerceAtMost(8))) { idx ->
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(if (idx < entered.length) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                    )
                }
            }
            if (errorMsg != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(errorMsg!!, style = MaterialTheme.typography.labelMedium, color = ThreatCrimson)
            }
            Spacer(modifier = Modifier.height(24.dp))

            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("C", "0", "OK")
            )
            rows.forEach { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(vertical = 6.dp)
                ) {
                    row.forEach { key ->
                        Surface(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .clickable {
                                    errorMsg = null
                                    when (key) {
                                        "C" -> entered = ""
                                        "OK" -> {
                                            if (onVerifyPin(entered)) {
                                                entered = ""
                                            } else {
                                                errorMsg = "Incorrect PIN"
                                                entered = ""
                                            }
                                        }
                                        else -> if (entered.length < 8) entered += key
                                    }
                                },
                            color = if (key == "OK") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                            shape = CircleShape
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    key,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = if (key == "OK") MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    fontSize = if (key == "OK") 16.sp else 22.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatTimeNow(): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

private fun formatDateNow(): String =
    SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(Date())
