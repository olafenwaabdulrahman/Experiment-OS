package com.example.core

import java.util.Locale

sealed interface RiaCommandResult {
    data class OpenApp(val appId: OsAppId, val reply: String) : RiaCommandResult
    data class OpenUrl(val url: String, val reply: String) : RiaCommandResult
    data class CreateNote(val title: String, val body: String, val reply: String) : RiaCommandResult
    data class DialContact(val label: String, val phone: String?, val reply: String) : RiaCommandResult
    data class SmsContact(val label: String, val phone: String?, val body: String, val reply: String) : RiaCommandResult
    data class SetPrivacyPreset(val preset: PrivacyPreset, val reply: String) : RiaCommandResult
    data class SetDarkMode(val dark: Boolean, val reply: String) : RiaCommandResult
    data class SetPalette(val paletteId: String, val reply: String) : RiaCommandResult
    data class ToggleEncryption(val enabled: Boolean, val reply: String) : RiaCommandResult
    data class SetVpn(val enabled: Boolean, val reply: String) : RiaCommandResult
    data class OpenNetworkPanel(val panel: String, val reply: String) : RiaCommandResult
    data class ClearRecents(val reply: String) : RiaCommandResult
    data class LockScreen(val reply: String) : RiaCommandResult
    data class RunTerminal(val command: String, val reply: String) : RiaCommandResult
    data class InstantReply(val reply: String, val badge: String) : RiaCommandResult
    data object RouteToCloudAi : RiaCommandResult
}

object RiaCommandEngine {

    fun parse(
        rawInput: String,
        contacts: List<QuickContact>,
        privacyScore: Int,
        vaultCount: Int,
        savedBytes: Long
    ): RiaCommandResult {
        val text = rawInput.trim()
        val lower = text.lowercase(Locale.US)

        if (lower.isBlank()) {
            return RiaCommandResult.InstantReply("Ask a question or give me a command like \"open settings\".", "Hint")
        }

        // Help
        if (lower in listOf("help", "commands", "what can you do", "what can you do?")) {
            return RiaCommandResult.InstantReply(
                "Offline commands I run instantly:\n" +
                    "• open settings / calculator / notes / files / sheets / docs / photo / browser / terminal\n" +
                    "• call mum (or any saved contact)\n" +
                    "• text mum <message>\n" +
                    "• new note <your text>\n" +
                    "• browse <url>\n" +
                    "• enable vpn / disable vpn\n" +
                    "• toggle wifi / bluetooth / airplane / quick settings\n" +
                    "• privacy balanced | hardened | lockdown\n" +
                    "• dark mode / light mode\n" +
                    "• theme obsidian | emerald | amber | slate | rose\n" +
                    "• calc <expression>\n" +
                    "• terminal <command>\n" +
                    "• clear recents / lock screen / status\n\n" +
                    "Any other question is answered by cloud AI (Gemma 4 31B or Firebase AI unless Offline-Only is enabled).",
                "Offline Help"
            )
        }

        // Status / privacy score
        if (lower in listOf("status", "privacy score", "show privacy score", "system status", "zip status")) {
            val savedKb = (savedBytes / 1024L).coerceAtLeast(0L)
            return RiaCommandResult.InstantReply(
                "Experiment OS is running offline-first.\nPrivacy Score: $privacyScore/100\nZIP Vault Archives: $vaultCount (~$savedKb KB saved via compression).",
                "Status"
            )
        }

        // Lock screen
        if (lower.contains("lock screen") || lower == "lock" || lower == "lock device") {
            return RiaCommandResult.LockScreen("Activating Experiment OS screen lock.")
        }

        // Clear recents
        if (lower.contains("clear recents") || lower.contains("close all apps")) {
            return RiaCommandResult.ClearRecents("Cleared unpinned recent apps from Home.")
        }

        // Dark / Light mode
        if (lower.contains("dark mode") || lower.contains("enable dark")) {
            return RiaCommandResult.SetDarkMode(true, "Switched Experiment OS to Dark mode.")
        }
        if (lower.contains("light mode") || lower.contains("enable light")) {
            return RiaCommandResult.SetDarkMode(false, "Switched Experiment OS to Light mode.")
        }

        // Theme palette switches
        if (lower.startsWith("theme ") || lower.startsWith("set theme ")) {
            val id = when {
                "emerald" in lower -> "emerald_vault"
                "amber" in lower -> "amber_sand"
                "slate" in lower || "nordic" in lower -> "nordic_slate"
                "rose" in lower -> "rose_quartz"
                else -> "obsidian_indigo"
            }
            return RiaCommandResult.SetPalette(id, "Applied Material You palette: ${id.replace('_', ' ')}.")
        }

        // Privacy preset switches
        if (lower.contains("lockdown") || lower.contains("paranoid") || lower.contains("max privacy")) {
            return RiaCommandResult.SetPrivacyPreset(PrivacyPreset.LOCKDOWN, "Enabled Lockdown privacy preset.")
        }
        if (lower.contains("hardened") || lower.contains("strict privacy")) {
            return RiaCommandResult.SetPrivacyPreset(PrivacyPreset.HARDENED, "Enabled Hardened privacy preset.")
        }
        if (lower.contains("balanced privacy") || lower == "privacy balanced") {
            return RiaCommandResult.SetPrivacyPreset(PrivacyPreset.BALANCED, "Switched to Balanced privacy preset.")
        }

        // Encryption toggles
        if (lower.contains("enable encryption") || lower == "encrypt vault") {
            return RiaCommandResult.ToggleEncryption(true, "AES-256-GCM encryption enabled for all vault items.")
        }
        if (lower.contains("disable encryption")) {
            return RiaCommandResult.ToggleEncryption(false, "Encryption disabled for newly saved items.")
        }

        // VPN toggles
        if (lower.contains("enable vpn") || lower.contains("start vpn") || lower.contains("turn on vpn") || lower == "vpn on") {
            return RiaCommandResult.SetVpn(true, "Starting Shield DNS tracker-blocking VPN.")
        }
        if (lower.contains("disable vpn") || lower.contains("stop vpn") || lower.contains("turn off vpn") || lower == "vpn off") {
            return RiaCommandResult.SetVpn(false, "Stopping Shield VPN.")
        }

        // Network panels / Quick Settings
        if (lower.contains("quick settings") || lower.contains("control panel")) {
            return RiaCommandResult.OpenNetworkPanel("quick_settings", "Opening Quick Settings controls.")
        }
        if (lower.contains("toggle wifi") || lower == "wifi" || lower == "wi-fi" || lower.contains("wifi settings")) {
            return RiaCommandResult.OpenNetworkPanel("wifi", "Opening Wi-Fi quick panel.")
        }
        if (lower.contains("toggle bluetooth") || lower == "bluetooth" || lower.contains("bluetooth settings")) {
            return RiaCommandResult.OpenNetworkPanel("bluetooth", "Opening Bluetooth controls.")
        }
        if (lower.contains("toggle airplane") || lower.contains("airplane mode") || lower.contains("flight mode")) {
            return RiaCommandResult.OpenNetworkPanel("airplane", "Opening Airplane Mode settings.")
        }
        if (lower.contains("toggle network") || lower.contains("internet panel") || lower.contains("mobile data")) {
            return RiaCommandResult.OpenNetworkPanel("internet", "Opening Internet & mobile data panel.")
        }

        // Create note
        if (lower.startsWith("new note ") || lower.startsWith("note ") || lower.startsWith("remind me ")) {
            val body = text.substringAfter(" ").let {
                if (lower.startsWith("new note ")) text.drop(9)
                else if (lower.startsWith("remind me ")) text.drop(10)
                else it
            }.trim()
            if (body.isNotBlank()) {
                val title = body.split(" ").take(5).joinToString(" ").take(42)
                return RiaCommandResult.CreateNote(title, body, "Saved encrypted note: \"$title\"")
            }
        }

        // Call contact (uses zero-permission ACTION_DIAL!)
        if (lower.startsWith("call ") || lower.startsWith("dial ")) {
            val target = text.substringAfter(" ").trim()
            val cleanTarget = target.lowercase(Locale.US)
            val phoneDigits = target.filter { it.isDigit() || it == '+' }
            val matched = contacts.firstOrNull {
                it.label.equals(target, ignoreCase = true) ||
                    cleanTarget.contains(it.label.lowercase(Locale.US))
            }
            return when {
                matched != null && matched.phone.isNotBlank() ->
                    RiaCommandResult.DialContact(matched.label, matched.phone, "Opening dialer for ${matched.label}.")
                matched != null && matched.phone.isBlank() ->
                    RiaCommandResult.DialContact(
                        matched.label,
                        null,
                        "No phone number saved for ${matched.label} yet. Add one in Settings → Quick Contacts so I can dial offline."
                    )
                phoneDigits.length >= 3 ->
                    RiaCommandResult.DialContact(phoneDigits, phoneDigits, "Opening dialer for $phoneDigits.")
                else ->
                    RiaCommandResult.DialContact(
                        target,
                        null,
                        "Contact \"$target\" isn't saved yet. Add them in Settings → Quick Contacts for offline calling."
                    )
            }
        }

        // SMS contact (uses zero-permission ACTION_SENDTO smsto:)
        if (lower.startsWith("text ") || lower.startsWith("sms ") || lower.startsWith("message ")) {
            val rest = text.substringAfter(" ").trim()
            val firstWord = rest.substringBefore(" ")
            val msgBody = rest.substringAfter(" ", "").trim()
            val matched = contacts.firstOrNull { it.label.equals(firstWord, ignoreCase = true) }
            return if (matched != null && matched.phone.isNotBlank()) {
                RiaCommandResult.SmsContact(matched.label, matched.phone, msgBody, "Opening messages for ${matched.label}.")
            } else {
                RiaCommandResult.SmsContact(firstWord, null, msgBody, "Add a phone number for \"$firstWord\" in Settings → Quick Contacts.")
            }
        }

        // Quick calculator evaluation
        if (lower.startsWith("calc ") || lower.startsWith("calculate ")) {
            val expr = text.substringAfter(" ").trim()
            val result = CalculatorEngine.evaluate(expr)
            return RiaCommandResult.InstantReply("$expr = $result", "Offline Calc")
        }

        // Terminal command pass-through
        if (lower.startsWith("terminal ") || lower.startsWith("shell ")) {
            val cmd = text.substringAfter(" ").trim()
            return RiaCommandResult.RunTerminal(cmd, "Opening OS Terminal with: $cmd")
        }

        // Browse URL in private Shield Web browser
        if (lower.startsWith("browse ") || lower.startsWith("search web ")) {
            val target = text.substringAfter(" ").trim()
            val url = if (target.startsWith("http://") || target.startsWith("https://")) {
                target
            } else if (target.contains(".") && !target.contains(" ")) {
                "https://$target"
            } else {
                "https://duckduckgo.com/?q=${java.net.URLEncoder.encode(target, "UTF-8")}"
            }
            return RiaCommandResult.OpenUrl(url, "Opening $url in Shield Web.")
        }

        // Open apps
        if (lower.startsWith("open ") || lower.startsWith("launch ") || lower.startsWith("go to ")) {
            val app = when {
                "setting" in lower || "privacy" in lower || "dashboard" in lower -> OsAppId.SETTINGS
                "calc" in lower -> OsAppId.CALCULATOR
                "note" in lower -> OsAppId.NOTES
                "file" in lower || "vault" in lower || "zip" in lower -> OsAppId.FILES
                "sheet" in lower || "excel" in lower || "spreadsheet" in lower -> OsAppId.SPREADSHEET
                "doc" in lower || "word" in lower || "writer" in lower -> OsAppId.WORD_EDITOR
                "photo" in lower || "image" in lower || "editor" in lower -> OsAppId.PHOTO_EDITOR
                "camera" in lower || "snap" in lower -> OsAppId.CAMERA
                "gallery" in lower || "album" in lower -> OsAppId.GALLERY
                "record" in lower || "voice" in lower || "audio" in lower || "mic" in lower -> OsAppId.RECORDER
                "browser" in lower || "web" in lower || "internet" in lower -> OsAppId.BROWSER
                "term" in lower || "shell" in lower || "termux" in lower -> OsAppId.TERMINAL
                else -> null
            }
            if (app != null) {
                return RiaCommandResult.OpenApp(app, "Opening ${app.title}.")
            }
        }

        // Anything else routes to Cloud AI (unless offline-only is enabled by the user)
        return RiaCommandResult.RouteToCloudAi
    }
}

object CalculatorEngine {
    fun evaluate(raw: String): String {
        val cleaned = raw.replace("×", "*").replace("÷", "/").replace("−", "-").replace(" ", "")
        if (cleaned.isBlank()) return "0"
        return try {
            val value = Parser(cleaned).parse()
            if (value.isNaN() || value.isInfinite()) return "Error"
            if (value % 1.0 == 0.0 && kotlin.math.abs(value) < 1e14) {
                value.toLong().toString()
            } else {
                String.format(Locale.US, "%.8f", value).trimEnd('0').trimEnd('.')
            }
        } catch (_: Exception) {
            "Error"
        }
    }

    private class Parser(private val s: String) {
        private var pos = -1
        private var ch = 0

        private fun nextChar() {
            ch = if (++pos < s.length) s[pos].code else -1
        }

        private fun eat(charToEat: Int): Boolean {
            while (ch == ' '.code) nextChar()
            if (ch == charToEat) {
                nextChar()
                return true
            }
            return false
        }

        fun parse(): Double {
            nextChar()
            val x = parseExpression()
            if (pos < s.length) throw IllegalArgumentException("Unexpected char")
            return x
        }

        private fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                when {
                    eat('+'.code) -> x += parseTerm()
                    eat('-'.code) -> x -= parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (true) {
                when {
                    eat('*'.code) -> x *= parseFactor()
                    eat('/'.code) -> x /= parseFactor()
                    eat('%'.code) -> x %= parseFactor()
                    else -> return x
                }
            }
        }

        private fun parseFactor(): Double {
            if (eat('+'.code)) return parseFactor()
            if (eat('-'.code)) return -parseFactor()
            var x: Double
            val startPos = pos
            when {
                eat('('.code) -> {
                    x = parseExpression()
                    eat(')'.code)
                }
                ch in '0'.code..'9'.code || ch == '.'.code -> {
                    while (ch in '0'.code..'9'.code || ch == '.'.code) nextChar()
                    x = s.substring(startPos, pos).toDouble()
                }
                ch in 'a'.code..'z'.code || ch in 'A'.code..'Z'.code -> {
                    while (ch in 'a'.code..'z'.code || ch in 'A'.code..'Z'.code) nextChar()
                    val func = s.substring(startPos, pos).lowercase(Locale.US)
                    if (func == "pi") {
                        x = Math.PI
                    } else if (func == "e") {
                        x = Math.E
                    } else {
                        x = parseFactor()
                        x = when (func) {
                            "sqrt" -> kotlin.math.sqrt(x)
                            "sin" -> kotlin.math.sin(Math.toRadians(x))
                            "cos" -> kotlin.math.cos(Math.toRadians(x))
                            "tan" -> kotlin.math.tan(Math.toRadians(x))
                            "log" -> kotlin.math.log10(x)
                            "ln" -> kotlin.math.ln(x)
                            "abs" -> kotlin.math.abs(x)
                            else -> throw IllegalArgumentException("Unknown func: $func")
                        }
                    }
                }
                else -> throw IllegalArgumentException("Unexpected char")
            }
            if (eat('^'.code)) x = Math.pow(x, parseFactor())
            return x
        }
    }
}
