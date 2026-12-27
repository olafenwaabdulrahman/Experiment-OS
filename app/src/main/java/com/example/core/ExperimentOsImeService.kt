package com.example.core

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Genuine Android system InputMethodService ("Experiment Keys").
 * Zero network access, zero telemetry, zero keystroke logging.
 * Once enabled & selected in Android Keyboard Settings, it replaces Gboard system-wide.
 */
class ExperimentOsImeService : InputMethodService() {
    companion object {
        const val PREFS_NAME = "experiment_os_ime_prefs"
        const val KEY_DARK_MODE = "dark_mode"
        const val KEY_NUMBER_ROW = "number_row"
        const val KEY_HAPTICS = "haptics"
        const val KEY_ACCENT_HEX = "accent_hex"

        fun syncPrefs(
            context: Context,
            darkMode: Boolean,
            showNumberRow: Boolean,
            hapticsEnabled: Boolean,
            accentColorArgb: Int
        ) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_DARK_MODE, darkMode)
                .putBoolean(KEY_NUMBER_ROW, showNumberRow)
                .putBoolean(KEY_HAPTICS, hapticsEnabled)
                .putInt(KEY_ACCENT_HEX, accentColorArgb)
                .apply()
        }

        fun isImeEnabled(context: Context): Boolean {
            val imm = context.getSystemService(InputMethodManager::class.java) ?: return false
            return imm.enabledInputMethodList.any { it.packageName == context.packageName }
        }

        fun isImeSelected(context: Context): Boolean {
            val defaultIme = try {
                Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            } catch (_: Exception) {
                null
            }
            return defaultIme?.startsWith(context.packageName) == true
        }

        fun openImeSettings(context: Context) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Exception) {
            }
        }

        fun showImePicker(context: Context) {
            try {
                val imm = context.getSystemService(InputMethodManager::class.java)
                imm?.showInputMethodPicker()
            } catch (_: Exception) {
            }
        }
    }

    private var shiftState = 1 // 0 = off, 1 = single cap, 2 = caps lock
    private var symbolMode = false
    private lateinit var rootLayout: LinearLayout
    private val repeatHandler = Handler(Looper.getMainLooper())
    private var backspaceRepeater: Runnable? = null

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    /**
     * Never switch to full-screen extract mode on landscape phones or tablets so the app stays visible.
     */
    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (::rootLayout.isInitialized) {
            rebuildKeyboard()
        }
    }

    override fun onCreateInputView(): View {
        rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        rebuildKeyboard()
        return rootLayout
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        if (::rootLayout.isInitialized) {
            rebuildKeyboard()
        }
    }

    private fun rebuildKeyboard() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val dark = prefs.getBoolean(KEY_DARK_MODE, true)
        val showNumbers = prefs.getBoolean(KEY_NUMBER_ROW, true)
        val haptics = prefs.getBoolean(KEY_HAPTICS, true)
        val accent = prefs.getInt(KEY_ACCENT_HEX, Color.parseColor("#6366F1"))

        val cfg = resources.configuration
        val isTablet = cfg.smallestScreenWidthDp >= 600
        val isLandscape = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE
        val screenHeightDp = cfg.screenHeightDp.coerceAtLeast(320)
        val screenWidthDp = cfg.screenWidthDp.coerceAtLeast(320)

        // Adaptive sizing: keep landscape tablet keyboard sleek (<= ~32% of screen height)
        val rowHeightDp = when {
            isTablet && isLandscape -> (screenHeightDp * 0.058f).toInt().coerceIn(30, 36)
            isTablet -> 42
            isLandscape -> 30
            else -> 46
        }
        val numHeightDp = when {
            isTablet && isLandscape -> (rowHeightDp - 5).coerceAtLeast(25)
            isLandscape -> 26
            else -> 36
        }
        val rowGapDp = if (isLandscape) 3 else 5
        val sidePadDp = when {
            isTablet && isLandscape -> ((screenWidthDp * 0.12f).toInt()).coerceIn(28, 180)
            isTablet -> 28
            isLandscape -> 24
            else -> 4
        }

        val bgColor = if (dark) Color.parseColor("#0D0F17") else Color.parseColor("#E6EAF2")
        val keyBg = if (dark) Color.parseColor("#1D2233") else Color.parseColor("#FFFFFF")
        val altKeyBg = if (dark) Color.parseColor("#151926") else Color.parseColor("#D4DBE8")
        val keyText = if (dark) Color.parseColor("#F1F5F9") else Color.parseColor("#0F172A")
        val subtleText = if (dark) Color.parseColor("#94A3B8") else Color.parseColor("#475569")

        rootLayout.setBackgroundColor(bgColor)
        rootLayout.setPadding(dp(sidePadDp), dp(if (isLandscape) 3 else 6), dp(sidePadDp), dp(if (isLandscape) 5 else 10))
        rootLayout.removeAllViews()

        // Privacy Toolbar
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(1), dp(8), dp(if (isLandscape) 2 else 5))
        }
        val modeLabel = if (isTablet && isLandscape) "Tablet Compact" else if (isLandscape) "Compact" else "Offline & Private"
        val shieldBadge = TextView(this).apply {
            text = "Experiment Keys • $modeLabel"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isLandscape) 10f else 11f)
            setTextColor(Color.parseColor("#10B981"))
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val switchBtn = TextView(this).apply {
            text = "Switch"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isLandscape) 11f else 12f)
            setTextColor(subtleText)
            gravity = Gravity.CENTER
            minWidth = dp(48)
            minHeight = dp(if (isLandscape) 28 else 36)
            setPadding(dp(10), dp(4), dp(10), dp(4))
            setOnClickListener { showImePicker(this@ExperimentOsImeService) }
        }
        val hideBtn = TextView(this).apply {
            text = "Hide"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isLandscape) 11f else 12f)
            setTextColor(subtleText)
            gravity = Gravity.CENTER
            minWidth = dp(44)
            minHeight = dp(if (isLandscape) 28 else 36)
            setPadding(dp(10), dp(4), dp(8), dp(4))
            setOnClickListener { requestHideSelf(0) }
        }
        toolbar.addView(shieldBadge)
        toolbar.addView(switchBtn)
        toolbar.addView(hideBtn)
        rootLayout.addView(toolbar)

        // Optional Number Row
        if (showNumbers && !symbolMode) {
            addKeyRow(
                labels = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
                keyBg = altKeyBg,
                keyText = keyText,
                heightDp = numHeightDp,
                haptics = haptics,
                rowGapDp = rowGapDp
            ) { ch -> commitChar(ch) }
        }

        if (!symbolMode) {
            val row1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
            val row2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
            val row3 = listOf("z", "x", "c", "v", "b", "n", "m")

            addKeyRow(row1.map(::applyShift), keyBg, keyText, rowHeightDp, haptics, rowGapDp = rowGapDp) { ch ->
                commitChar(ch)
                if (shiftState == 1) {
                    shiftState = 0
                    rebuildKeyboard()
                }
            }
            addKeyRow(row2.map(::applyShift), keyBg, keyText, rowHeightDp, haptics, horizontalInsetDp = 16, rowGapDp = rowGapDp) { ch ->
                commitChar(ch)
                if (shiftState == 1) {
                    shiftState = 0
                    rebuildKeyboard()
                }
            }

            // Row 3 with Shift & Backspace
            val r3 = newRow(rowGapDp)
            r3.addView(
                makeKeyView(
                    label = if (shiftState == 2) "CAPS" else "⇧",
                    bg = if (shiftState > 0) accent else altKeyBg,
                    fg = if (shiftState > 0) Color.WHITE else keyText,
                    weight = 1.5f,
                    heightDp = rowHeightDp,
                    haptics = haptics,
                    onClick = {
                        shiftState = (shiftState + 1) % 3
                        rebuildKeyboard()
                    }
                )
            )
            row3.forEach { raw ->
                val ch = applyShift(raw)
                r3.addView(
                    makeKeyView(ch, keyBg, keyText, 1f, rowHeightDp, haptics) {
                        commitChar(ch)
                        if (shiftState == 1) {
                            shiftState = 0
                            rebuildKeyboard()
                        }
                    }
                )
            }
            r3.addView(makeBackspaceKey(altKeyBg, keyText, 1.5f, rowHeightDp, haptics))
            rootLayout.addView(r3)
        } else {
            addKeyRow(listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"), keyBg, keyText, rowHeightDp, haptics, rowGapDp = rowGapDp) { commitChar(it) }
            addKeyRow(listOf("@", "#", "$", "_", "&", "-", "+", "(", ")", "/"), keyBg, keyText, rowHeightDp, haptics, rowGapDp = rowGapDp) { commitChar(it) }
            val sym3 = newRow(rowGapDp)
            sym3.addView(makeKeyView("=", altKeyBg, keyText, 1.3f, rowHeightDp, haptics) { commitChar("=") })
            listOf("*", "\"", "'", ":", ";", "!", "?").forEach { s ->
                sym3.addView(makeKeyView(s, keyBg, keyText, 1f, rowHeightDp, haptics) { commitChar(s) })
            }
            sym3.addView(makeBackspaceKey(altKeyBg, keyText, 1.3f, rowHeightDp, haptics))
            rootLayout.addView(sym3)
        }

        // Bottom Control Row (?123, comma, Space, period, Enter)
        val bottom = newRow(rowGapDp)
        bottom.addView(
            makeKeyView(
                label = if (symbolMode) "ABC" else "?123",
                bg = altKeyBg,
                fg = keyText,
                weight = 1.6f,
                heightDp = rowHeightDp,
                haptics = haptics
            ) {
                symbolMode = !symbolMode
                rebuildKeyboard()
            }
        )
        bottom.addView(makeKeyView(",", altKeyBg, keyText, 0.9f, rowHeightDp, haptics) { commitChar(",") })
        bottom.addView(makeKeyView("Experiment Space", keyBg, subtleText, 4.0f, rowHeightDp, haptics) { commitChar(" ") })
        bottom.addView(makeKeyView(".", altKeyBg, keyText, 0.9f, rowHeightDp, haptics) { commitChar(".") })
        bottom.addView(
            makeKeyView(
                label = "↵",
                bg = accent,
                fg = Color.WHITE,
                weight = 1.6f,
                heightDp = rowHeightDp,
                haptics = haptics
            ) {
                performEnterAction()
            }
        )
        rootLayout.addView(bottom)
    }

    private fun applyShift(raw: String): String =
        if (shiftState > 0) raw.uppercase() else raw

    private fun commitChar(ch: String) {
        currentInputConnection?.commitText(ch, 1)
    }

    private fun deleteOneChar() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        if (selected.isNullOrEmpty()) {
            ic.deleteSurroundingText(1, 0)
        } else {
            ic.commitText("", 1)
        }
    }

    private fun performEnterAction() {
        val ic = currentInputConnection ?: return
        val action = currentInputEditorInfo?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_UNSPECIFIED
        if (action == EditorInfo.IME_ACTION_SEARCH ||
            action == EditorInfo.IME_ACTION_GO ||
            action == EditorInfo.IME_ACTION_SEND ||
            action == EditorInfo.IME_ACTION_DONE ||
            action == EditorInfo.IME_ACTION_NEXT
        ) {
            ic.performEditorAction(action)
        } else {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
        }
    }

    private fun makeBackspaceKey(
        bg: Int,
        fg: Int,
        weight: Float,
        heightDp: Int,
        haptics: Boolean
    ): TextView {
        val delKey = makeKeyView("⌫", bg, fg, weight, heightDp, haptics) {
            deleteOneChar()
        }
        delKey.contentDescription = "Backspace"
        delKey.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    if (haptics) v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    deleteOneChar()
                    startBackspaceRepeat()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    stopBackspaceRepeat()
                    true
                }
                else -> false
            }
        }
        return delKey
    }

    private fun startBackspaceRepeat() {
        stopBackspaceRepeat()
        val runnable = object : Runnable {
            override fun run() {
                deleteOneChar()
                repeatHandler.postDelayed(this, 65L)
            }
        }
        backspaceRepeater = runnable
        repeatHandler.postDelayed(runnable, 380L)
    }

    private fun stopBackspaceRepeat() {
        backspaceRepeater?.let { repeatHandler.removeCallbacks(it) }
        backspaceRepeater = null
    }

    private fun newRow(rowGapDp: Int = 5): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(rowGapDp) }
    }

    private fun addKeyRow(
        labels: List<String>,
        keyBg: Int,
        keyText: Int,
        heightDp: Int,
        haptics: Boolean,
        horizontalInsetDp: Int = 0,
        rowGapDp: Int = 5,
        onKey: (String) -> Unit
    ) {
        val row = newRow(rowGapDp)
        if (horizontalInsetDp > 0) {
            row.setPadding(dp(horizontalInsetDp), 0, dp(horizontalInsetDp), 0)
        }
        labels.forEach { ch ->
            row.addView(makeKeyView(ch, keyBg, keyText, 1f, heightDp, haptics) { onKey(ch) })
        }
        rootLayout.addView(row)
    }

    private fun makeKeyView(
        label: String,
        bg: Int,
        fg: Int,
        weight: Float,
        heightDp: Int,
        haptics: Boolean,
        onClick: () -> Unit
    ): TextView {
        val shape = GradientDrawable().apply {
            setColor(bg)
            cornerRadius = dp(9).toFloat()
        }
        return TextView(this).apply {
            text = label
            setTextColor(fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (label.length > 2) 12f else 17f)
            typeface = if (label.length <= 2) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            gravity = Gravity.CENTER
            background = shape
            layoutParams = LinearLayout.LayoutParams(0, dp(heightDp), weight).apply {
                leftMargin = dp(2)
                rightMargin = dp(2)
            }
            setOnClickListener {
                if (haptics) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                onClick()
            }
        }
    }

    override fun onDestroy() {
        stopBackspaceRepeat()
        super.onDestroy()
    }
}
