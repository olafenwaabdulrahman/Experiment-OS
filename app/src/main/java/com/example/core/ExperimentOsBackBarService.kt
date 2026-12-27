package com.example.core

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ExternalChromeConfig(
    val appLabel: String = "",
    val showTopHandle: Boolean = true,
    val fullOsChrome: Boolean = true,
    val privacyScore: Int = 80,
    val encrypted: Boolean = true,
    val vpnRunning: Boolean = false,
    val unreadCount: Int = 0,
    val batteryPercent: Int = 100
)

/**
 * Renders Experiment OS's top utility chrome bar (matching the in-app OsStatusStrip)
 * or compact draggable Back/Shade/Home pill over third-party device apps launched from
 * Experiment OS, so external apps feel and navigate like built-in OS utilities.
 *
 * Works via SYSTEM_ALERT_WINDOW (and ExperimentOsAccessibilityService provides an identical
 * TYPE_ACCESSIBILITY_OVERLAY fallback when Accessibility is connected).
 */
class ExperimentOsBackBarService : Service() {
    companion object {
        const val ACTION_SHOW = "com.example.backbar.SHOW"
        const val ACTION_HIDE = "com.example.backbar.HIDE"
        const val EXTRA_APP_LABEL = "app_label"
        const val EXTRA_TOP_HANDLE = "show_top_handle"
        const val EXTRA_FULL_CHROME = "full_os_chrome"
        const val EXTRA_PRIVACY_SCORE = "privacy_score"
        const val EXTRA_ENCRYPTED = "encrypted"
        const val EXTRA_VPN_RUNNING = "vpn_running"
        const val EXTRA_UNREAD_COUNT = "unread_count"
        const val EXTRA_BATTERY_PERCENT = "battery_percent"
        private const val CHANNEL_ID = "experiment_os_backbar"
        private const val NOTIF_ID = 4421

        fun canDrawOverlays(context: Context): Boolean = try {
            Settings.canDrawOverlays(context)
        } catch (_: Exception) {
            false
        }

        fun openOverlaySettings(context: Context) {
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            } catch (_: Exception) {
            }
        }

        fun show(context: Context, config: ExternalChromeConfig): Boolean {
            if (canDrawOverlays(context)) {
                return try {
                    val intent = Intent(context, ExperimentOsBackBarService::class.java).apply {
                        action = ACTION_SHOW
                        putExtra(EXTRA_APP_LABEL, config.appLabel)
                        putExtra(EXTRA_TOP_HANDLE, config.showTopHandle)
                        putExtra(EXTRA_FULL_CHROME, config.fullOsChrome)
                        putExtra(EXTRA_PRIVACY_SCORE, config.privacyScore)
                        putExtra(EXTRA_ENCRYPTED, config.encrypted)
                        putExtra(EXTRA_VPN_RUNNING, config.vpnRunning)
                        putExtra(EXTRA_UNREAD_COUNT, config.unreadCount)
                        putExtra(EXTRA_BATTERY_PERCENT, config.batteryPercent)
                    }
                    ContextCompat.startForegroundService(context, intent)
                    true
                } catch (_: Exception) {
                    ExperimentOsAccessibilityService.showFloatingOverlay(config)
                }
            }
            // Fallback: TYPE_ACCESSIBILITY_OVERLAY works without separate Overlay permission
            return ExperimentOsAccessibilityService.showFloatingOverlay(config)
        }

        fun show(context: Context, appLabel: String = "", showTopHandle: Boolean = true): Boolean =
            show(context, ExternalChromeConfig(appLabel = appLabel, showTopHandle = showTopHandle))

        fun hide(context: Context) {
            ExperimentOsAccessibilityService.hideFloatingOverlay()
            try {
                val intent = Intent(context, ExperimentOsBackBarService::class.java).apply {
                    action = ACTION_HIDE
                }
                context.startService(intent)
            } catch (_: Exception) {
            }
        }

        private fun formatClockNow(): String =
            SimpleDateFormat("HH:mm", Locale.US).format(Date())

        /**
         * Full-width top status chrome bar mirroring Experiment OS's in-app OsStatusStrip
         * (Back arrow, live clock, unread badge, app chip, emerald Control Shade pull handle,
         * privacy lock/VPN/score, battery %, Home button, and 1-tap collapse-to-pill).
         */
        fun buildFullOsChromeBar(
            context: Context,
            config: ExternalChromeConfig,
            onBack: () -> Unit,
            onOpenShade: () -> Unit,
            onHome: () -> Unit,
            onCollapseToPill: () -> Unit
        ): View {
            fun dp(v: Int): Int =
                TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()

            val outer = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(
                        Color.parseColor("#F50A0E17"),
                        Color.parseColor("#EC0F172A")
                    )
                )
                elevation = dp(12).toFloat()
            }

            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4), dp(2), dp(6), dp(2))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(44)
                )
            }

            // Left cluster: Back + Clock + Unread + App label chip
            val leftCluster = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.35f)
            }

            val backBtn = TextView(context).apply {
                text = "←"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                minWidth = dp(40)
                minHeight = dp(40)
                contentDescription = "Back / History"
                setOnClickListener { onBack() }
            }

            val clockView = TextView(context).apply {
                text = formatClockNow()
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dp(2), 0, dp(4), 0)
            }

            leftCluster.addView(backBtn)
            leftCluster.addView(clockView)

            if (config.unreadCount > 0) {
                val badge = TextView(context).apply {
                    text = config.unreadCount.coerceAtMost(99).toString()
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setPadding(dp(6), dp(1), dp(6), dp(1))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#6366F1"))
                        cornerRadius = dp(20).toFloat()
                    }
                }
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(4) }
                leftCluster.addView(badge, lp)
            }

            val appChip = TextView(context).apply {
                text = config.appLabel.ifBlank { "App" }.take(10)
                setTextColor(Color.parseColor("#E2E8F0"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                maxLines = 1
                setPadding(dp(6), dp(2), dp(6), dp(2))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#243044"))
                    setStroke(dp(1), Color.parseColor("#4010B981"))
                    cornerRadius = dp(10).toFloat()
                }
                setOnClickListener { onHome() }
            }
            leftCluster.addView(appChip)

            // Center cluster: Emerald pull-down bar + chevron (tap or swipe down opens Experiment OS Shade)
            val centerHandle = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.7f)
                contentDescription = "Pull down Experiment OS Control Shade"
            }
            val bar = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(4))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#CC10B981"))
                    cornerRadius = dp(4).toFloat()
                }
            }
            val chevron = TextView(context).apply {
                text = "⌄"
                setTextColor(Color.parseColor("#10B981"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, dp(2))
                includeFontPadding = false
            }
            centerHandle.addView(bar)
            centerHandle.addView(chevron)

            var downY = 0f
            var triggered = false
            centerHandle.setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        downY = event.rawY
                        triggered = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (!triggered && event.rawY - downY > dp(18)) {
                            triggered = true
                            onOpenShade()
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!triggered) onOpenShade()
                        true
                    }
                    else -> false
                }
            }

            // Right cluster: Lock/VPN + Score + Battery + Collapse + Home
            val rightCluster = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL or Gravity.END
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.35f)
            }

            val shieldText = buildString {
                if (config.vpnRunning) append("🛡")
                if (config.encrypted) append("🔒")
                append("S${config.privacyScore}")
            }
            val statusView = TextView(context).apply {
                text = "$shieldText ${config.batteryPercent}%"
                setTextColor(Color.parseColor("#10B981"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(0, 0, dp(4), 0)
            }

            val collapseBtn = TextView(context).apply {
                text = "–"
                setTextColor(Color.parseColor("#94A3B8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                minWidth = dp(28)
                minHeight = dp(38)
                contentDescription = "Collapse to compact floating pill"
                setOnClickListener { onCollapseToPill() }
            }

            val homeBtn = TextView(context).apply {
                text = "⌂"
                setTextColor(Color.parseColor("#10B981"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                minWidth = dp(36)
                minHeight = dp(38)
                contentDescription = "Return to Experiment OS Home"
                setOnClickListener { onHome() }
            }

            rightCluster.addView(statusView)
            rightCluster.addView(collapseBtn)
            rightCluster.addView(homeBtn)

            row.addView(leftCluster)
            row.addView(centerHandle)
            row.addView(rightCluster)

            val bottomDivider = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(1)
                )
                setBackgroundColor(Color.parseColor("#5510B981"))
            }

            outer.addView(row)
            outer.addView(bottomDivider)
            return outer
        }

        fun buildBackBarPill(
            context: Context,
            appLabel: String,
            params: WindowManager.LayoutParams,
            windowManager: WindowManager,
            onBack: () -> Unit,
            onOpenShade: () -> Unit,
            onHome: () -> Unit,
            onExpandToBar: (() -> Unit)? = null
        ): Pair<LinearLayout, TextView> {
            fun dp(v: Int): Int =
                TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()

            val pill = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(6), dp(3), dp(6), dp(3))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#EB0F1420"))
                    setStroke(dp(1), Color.parseColor("#8010B981"))
                    cornerRadius = dp(28).toFloat()
                }
                elevation = dp(10).toFloat()
            }

            val backBtn = TextView(context).apply {
                text = "←"
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                minWidth = dp(38)
                minHeight = dp(36)
                contentDescription = "Back / History"
                setOnClickListener { onBack() }
            }

            val title = TextView(context).apply {
                text = appLabel.ifBlank { "OS" }.take(12)
                setTextColor(Color.parseColor("#CBD5E1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setPadding(dp(3), 0, dp(4), 0)
            }

            val shadeBtn = TextView(context).apply {
                text = "⌄"
                setTextColor(Color.parseColor("#38BDF8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                minWidth = dp(34)
                minHeight = dp(36)
                contentDescription = "Open Experiment OS Control Shade"
                setOnClickListener { onOpenShade() }
            }

            val homeBtn = TextView(context).apply {
                text = "⌂"
                setTextColor(Color.parseColor("#10B981"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                minWidth = dp(34)
                minHeight = dp(36)
                contentDescription = "Return to Experiment OS Home"
                setOnClickListener { onHome() }
            }

            pill.addView(backBtn)
            pill.addView(title)
            pill.addView(shadeBtn)
            if (onExpandToBar != null) {
                val expandBtn = TextView(context).apply {
                    text = "▢"
                    setTextColor(Color.parseColor("#CBD5E1"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    gravity = Gravity.CENTER
                    minWidth = dp(32)
                    minHeight = dp(36)
                    contentDescription = "Expand to full Experiment OS top bar"
                    setOnClickListener { onExpandToBar() }
                }
                pill.addView(expandBtn)
            }
            pill.addView(homeBtn)

            // Drag the pill by its label anywhere on screen
            var initialX = 0
            var initialY = 0
            var downX = 0f
            var downY = 0f
            title.setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        downX = event.rawX
                        downY = event.rawY
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = initialX + (event.rawX - downX).toInt()
                        params.y = initialY + (event.rawY - downY).toInt()
                        try {
                            windowManager.updateViewLayout(pill, params)
                        } catch (_: Exception) {
                        }
                        true
                    }
                    else -> false
                }
            }
            return pill to title
        }

        fun buildTopShadeHandle(
            context: Context,
            onSwipeDown: () -> Unit
        ): View {
            fun dp(v: Int): Int =
                TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()

            val container = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(24), dp(4), dp(24), dp(8))
                contentDescription = "Swipe down for Experiment OS Control Shade"
            }
            val bar = View(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(92), dp(5))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#CC10B981"))
                    cornerRadius = dp(4).toFloat()
                }
            }
            container.addView(bar)

            var downY = 0f
            var triggered = false
            container.setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        downY = event.rawY
                        triggered = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (!triggered && event.rawY - downY > dp(22)) {
                            triggered = true
                            onSwipeDown()
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!triggered) onSwipeDown()
                        true
                    }
                    else -> false
                }
            }
            return container
        }

        fun launchExperimentOs(context: Context, openShade: Boolean) {
            try {
                val intent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    putExtra(MainActivity.EXTRA_OPEN_SHADE, openShade)
                }
                context.startActivity(intent)
            } catch (_: Exception) {
            }
        }
    }

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var topHandleView: View? = null
    private var labelView: TextView? = null
    private var currentConfig = ExternalChromeConfig()
    private var expandedMode = true

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_HIDE -> {
                removeOverlays()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SHOW -> {
                if (!canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundSafe()
                currentConfig = ExternalChromeConfig(
                    appLabel = intent.getStringExtra(EXTRA_APP_LABEL).orEmpty(),
                    showTopHandle = intent.getBooleanExtra(EXTRA_TOP_HANDLE, true),
                    fullOsChrome = intent.getBooleanExtra(EXTRA_FULL_CHROME, true),
                    privacyScore = intent.getIntExtra(EXTRA_PRIVACY_SCORE, 80),
                    encrypted = intent.getBooleanExtra(EXTRA_ENCRYPTED, true),
                    vpnRunning = intent.getBooleanExtra(EXTRA_VPN_RUNNING, false),
                    unreadCount = intent.getIntExtra(EXTRA_UNREAD_COUNT, 0),
                    batteryPercent = intent.getIntExtra(EXTRA_BATTERY_PERCENT, 100)
                )
                expandedMode = currentConfig.fullOsChrome
                renderOverlays()
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundSafe() {
        try {
            val nm = getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm?.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "Experiment OS Chrome Bar",
                        NotificationManager.IMPORTANCE_LOW
                    )
                )
            }
            val notif = NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Experiment OS App Shell Active")
                .setContentText("Running device app inside Experiment OS navigation & shade bar")
                .setOngoing(true)
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIF_ID,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIF_ID, notif)
            }
        } catch (_: Exception) {
        }
    }

    private fun renderOverlays() {
        removeOverlays()
        val wm = getSystemService(WindowManager::class.java) ?: return
        windowManager = wm

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        if (expandedMode) {
            val barParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.FILL_HORIZONTAL
                x = 0
                y = 0
            }
            val bar = buildFullOsChromeBar(
                context = this,
                config = currentConfig,
                onBack = {
                    if (!ExperimentOsAccessibilityService.performBack()) {
                        openExperimentOs(openShade = false)
                    }
                },
                onOpenShade = { openExperimentOs(openShade = true) },
                onHome = { openExperimentOs(openShade = false) },
                onCollapseToPill = {
                    expandedMode = false
                    renderOverlays()
                }
            )
            try {
                wm.addView(bar, barParams)
                overlayView = bar
            } catch (_: Exception) {
                stopSelf()
            }
        } else {
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = dp(12)
                y = dp(48)
            }
            val (pill, title) = buildBackBarPill(
                context = this,
                appLabel = currentConfig.appLabel,
                params = params,
                windowManager = wm,
                onBack = {
                    if (!ExperimentOsAccessibilityService.performBack()) {
                        openExperimentOs(openShade = false)
                    }
                },
                onOpenShade = { openExperimentOs(openShade = true) },
                onHome = { openExperimentOs(openShade = false) },
                onExpandToBar = {
                    expandedMode = true
                    renderOverlays()
                }
            )
            try {
                wm.addView(pill, params)
                overlayView = pill
                labelView = title
            } catch (_: Exception) {
                stopSelf()
                return
            }
            if (currentConfig.showTopHandle) {
                val handleParams = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    overlayType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    y = dp(24)
                }
                val handle = buildTopShadeHandle(this) {
                    openExperimentOs(openShade = true)
                }
                try {
                    wm.addView(handle, handleParams)
                    topHandleView = handle
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun openExperimentOs(openShade: Boolean) {
        launchExperimentOs(this, openShade)
        removeOverlays()
        stopSelf()
    }

    private fun removeOverlays() {
        overlayView?.let { v ->
            try { windowManager?.removeView(v) } catch (_: Exception) {}
        }
        topHandleView?.let { v ->
            try { windowManager?.removeView(v) } catch (_: Exception) {}
        }
        overlayView = null
        topHandleView = null
        labelView = null
    }

    override fun onDestroy() {
        removeOverlays()
        super.onDestroy()
    }
}
