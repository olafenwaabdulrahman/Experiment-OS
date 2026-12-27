package com.example.core

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class RadioToggleTarget(val displayName: String, val keywords: List<String>) {
    WIFI("Wi-Fi", listOf("wi-fi", "wifi", "wlan")),
    DATA("Mobile Data", listOf("mobile data", "cellular data", "cellular", "data connection", "internet")),
    BLUETOOTH("Bluetooth", listOf("bluetooth")),
    AIRPLANE("Airplane Mode", listOf("airplane", "flight mode", "aeroplane"))
}

class ExperimentOsAccessibilityService : AccessibilityService() {
    companion object {
        private var activeInstance: ExperimentOsAccessibilityService? = null
        private val _connected = MutableStateFlow(false)
        val connected: StateFlow<Boolean> = _connected.asStateFlow()

        private val mainHandler = Handler(Looper.getMainLooper())
        @Volatile
        private var pendingTarget: RadioToggleTarget? = null
        @Volatile
        private var pendingExpiryMs: Long = 0L

        fun performQuickSettings(): Boolean =
            activeInstance?.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS) ?: false

        fun performNotifications(): Boolean =
            activeInstance?.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) ?: false

        fun performHome(): Boolean =
            activeInstance?.performGlobalAction(GLOBAL_ACTION_HOME) ?: false

        fun performRecents(): Boolean =
            activeInstance?.performGlobalAction(GLOBAL_ACTION_RECENTS) ?: false

        fun performBack(): Boolean =
            activeInstance?.performGlobalAction(GLOBAL_ACTION_BACK) ?: false

        fun performLockScreen(): Boolean =
            activeInstance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) ?: false

        /**
         * Cleanly disconnects and revokes this Accessibility Service via official API 24+ disableSelf().
         */
        fun disableService(): Boolean {
            val svc = activeInstance ?: return false
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    svc.removeAccessibilityOverlays()
                    svc.disableSelf()
                    true
                } else {
                    false
                }
            } catch (_: Exception) {
                false
            }
        }

        /**
         * Attempts an automatic radio toggle strictly in response to an explicit user tap.
         */
        fun requestAutoRadioToggle(target: RadioToggleTarget): Boolean {
            val svc = activeInstance ?: return false
            pendingTarget = target
            pendingExpiryMs = System.currentTimeMillis() + 4500L
            val opened = svc.performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
            if (opened) {
                mainHandler.postDelayed({
                    if (pendingTarget == target && System.currentTimeMillis() <= pendingExpiryMs) {
                        svc.attemptClickTargetTile(target)
                    }
                }, 420L)
                mainHandler.postDelayed({
                    if (pendingTarget == target && System.currentTimeMillis() <= pendingExpiryMs) {
                        svc.attemptClickTargetTile(target)
                    }
                }, 950L)
                mainHandler.postDelayed({
                    if (pendingTarget == target) {
                        pendingTarget = null
                        pendingExpiryMs = 0L
                    }
                }, 4600L)
            } else {
                pendingTarget = null
                pendingExpiryMs = 0L
            }
            return opened
        }

        fun openAccessibilitySettings(context: Context) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Exception) {
            }
        }

        /**
         * Shows the full-width Experiment OS chrome bar (or compact pill) via TYPE_ACCESSIBILITY_OVERLAY
         * so launched device apps match built-in utilities even without SYSTEM_ALERT_WINDOW.
         */
        fun showFloatingOverlay(config: ExternalChromeConfig): Boolean {
            val svc = activeInstance ?: return false
            mainHandler.post { svc.attachAccessibilityOverlays(config, config.fullOsChrome) }
            return true
        }

        fun showFloatingOverlay(appLabel: String, showTopHandle: Boolean = true): Boolean =
            showFloatingOverlay(ExternalChromeConfig(appLabel = appLabel, showTopHandle = showTopHandle))

        fun hideFloatingOverlay() {
            val svc = activeInstance ?: return
            mainHandler.post { svc.removeAccessibilityOverlays() }
        }
    }

    private var a11yWindowManager: WindowManager? = null
    private var a11yChromeView: View? = null
    private var a11yTopHandleView: View? = null
    private var a11yLabelView: TextView? = null
    private var lastConfig: ExternalChromeConfig = ExternalChromeConfig()

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun attachAccessibilityOverlays(config: ExternalChromeConfig, expandedMode: Boolean) {
        removeAccessibilityOverlays()
        lastConfig = config
        val wm = getSystemService(WindowManager::class.java) ?: return
        a11yWindowManager = wm

        if (expandedMode) {
            val barParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.FILL_HORIZONTAL
                x = 0
                y = 0
            }
            val bar = ExperimentOsBackBarService.buildFullOsChromeBar(
                context = this,
                config = config,
                onBack = { performGlobalAction(GLOBAL_ACTION_BACK) },
                onOpenShade = {
                    removeAccessibilityOverlays()
                    ExperimentOsBackBarService.launchExperimentOs(this, openShade = true)
                },
                onHome = {
                    removeAccessibilityOverlays()
                    ExperimentOsBackBarService.launchExperimentOs(this, openShade = false)
                },
                onCollapseToPill = {
                    attachAccessibilityOverlays(lastConfig, expandedMode = false)
                }
            )
            try {
                wm.addView(bar, barParams)
                a11yChromeView = bar
            } catch (_: Exception) {
            }
        } else {
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = dp(12)
                y = dp(48)
            }
            val (pill, title) = ExperimentOsBackBarService.buildBackBarPill(
                context = this,
                appLabel = config.appLabel,
                params = params,
                windowManager = wm,
                onBack = { performGlobalAction(GLOBAL_ACTION_BACK) },
                onOpenShade = {
                    removeAccessibilityOverlays()
                    ExperimentOsBackBarService.launchExperimentOs(this, openShade = true)
                },
                onHome = {
                    removeAccessibilityOverlays()
                    ExperimentOsBackBarService.launchExperimentOs(this, openShade = false)
                },
                onExpandToBar = {
                    attachAccessibilityOverlays(lastConfig, expandedMode = true)
                }
            )
            try {
                wm.addView(pill, params)
                a11yChromeView = pill
                a11yLabelView = title
            } catch (_: Exception) {
            }

            if (config.showTopHandle) {
                val handleParams = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    y = dp(24)
                }
                val handle = ExperimentOsBackBarService.buildTopShadeHandle(this) {
                    removeAccessibilityOverlays()
                    ExperimentOsBackBarService.launchExperimentOs(this, openShade = true)
                }
                try {
                    wm.addView(handle, handleParams)
                    a11yTopHandleView = handle
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun removeAccessibilityOverlays() {
        a11yChromeView?.let { v ->
            try { a11yWindowManager?.removeView(v) } catch (_: Exception) {}
        }
        a11yTopHandleView?.let { v ->
            try { a11yWindowManager?.removeView(v) } catch (_: Exception) {}
        }
        a11yChromeView = null
        a11yTopHandleView = null
        a11yLabelView = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
        _connected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val target = pendingTarget ?: return
        if (System.currentTimeMillis() > pendingExpiryMs) {
            pendingTarget = null
            return
        }
        attemptClickTargetTile(target)
    }

    private fun attemptClickTargetTile(target: RadioToggleTarget): Boolean {
        val root = try { rootInActiveWindow } catch (_: Exception) { null } ?: return false
        val matched = findMatchingTile(root, target.keywords, depth = 0) ?: return false
        val clicked = clickNodeOrParent(matched)
        if (clicked) {
            pendingTarget = null
            pendingExpiryMs = 0L
            mainHandler.postDelayed({
                performGlobalAction(GLOBAL_ACTION_BACK)
            }, 600L)
        }
        return clicked
    }

    private fun findMatchingTile(
        node: AccessibilityNodeInfo,
        keywords: List<String>,
        depth: Int
    ): AccessibilityNodeInfo? {
        if (depth > 14) return null
        val text = node.text?.toString()?.lowercase(Locale.US).orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase(Locale.US).orEmpty()
        val combined = "$text $desc"

        val hitsKeyword = keywords.any { kw -> combined.contains(kw) }
        if (hitsKeyword && (node.isClickable || node.parent?.isClickable == true)) {
            if (text.length < 48 && desc.length < 80) {
                return node
            }
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val hit = findMatchingTile(child, keywords, depth + 1)
            if (hit != null) return hit
        }
        return null
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        var hops = 0
        while (cur != null && hops < 4) {
            if (cur.isClickable) {
                return cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            cur = cur.parent
            hops++
        }
        return false
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        removeAccessibilityOverlays()
        activeInstance = null
        _connected.value = false
        pendingTarget = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        removeAccessibilityOverlays()
        activeInstance = null
        _connected.value = false
        pendingTarget = null
        super.onDestroy()
    }
}
