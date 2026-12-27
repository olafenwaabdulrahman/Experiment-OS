package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.example.R
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

class LocalOsStore(
    private val context: Context,
    private val crypto: CryptoVaultManager,
    private val zipVault: ZipVaultManager
) {
    companion object {
        private const val TAG = "LocalOsStore"
        private const val STATE_FILE = "experiment_os_state.json"
    }

    private val stateFile: File
        get() = File(context.filesDir, STATE_FILE)

    fun load(): PersistedOsBundle {
        return try {
            if (!stateFile.exists()) {
                val seeded = createInitialBundle()
                save(seeded)
                return seeded
            }
            val raw = stateFile.readText(Charsets.UTF_8)
            val decoded = decodeBundle(raw)
            val hasAudioFolder = decoded.vaultEntries.any {
                it.isFolder && it.folder == "/" && it.name.equals("Audio", ignoreCase = true)
            }
            if (!hasAudioFolder) {
                val migrated = decoded.copy(
                    vaultEntries = listOf(
                        VaultEntry(
                            id = "folder_audio",
                            name = "Audio",
                            folder = "/",
                            category = "folder",
                            isFolder = true
                        )
                    ) + decoded.vaultEntries
                )
                save(migrated)
                migrated
            } else {
                decoded
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load local OS state; recreating defaults", e)
            createInitialBundle()
        }
    }

    fun save(bundle: PersistedOsBundle) {
        try {
            val encoded = encodeBundle(bundle)
            val tmp = File(context.filesDir, "$STATE_FILE.tmp")
            tmp.writeText(encoded, Charsets.UTF_8)
            if (!tmp.renameTo(stateFile)) {
                stateFile.writeText(encoded, Charsets.UTF_8)
                tmp.delete()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed saving local OS state", e)
        }
    }

    fun encodeBackupJson(bundle: PersistedOsBundle): String {
        val copy = bundle.copy(
            settings = bundle.settings.copy(lockSaltHex = "", lockPinHashHex = "")
        )
        return encodeBundle(copy)
    }

    fun decodeBackupJson(json: String): PersistedOsBundle? {
        return try {
            decodeBundle(json)
        } catch (e: Exception) {
            Log.e(TAG, "Failed decoding backup JSON", e)
            null
        }
    }

    private fun encodeBundle(bundle: PersistedOsBundle): String {
        val s = bundle.settings
        val encryptContent = s.encryptionEnabled
        val root = JSONObject()

        root.put(
            "settings",
            JSONObject().apply {
                put("paletteId", s.paletteId)
                put("darkTheme", s.darkTheme)
                put("cornerStyleId", s.cornerStyleId)
                put("privacyPreset", s.privacyPreset.name)
                put("encryptionEnabled", s.encryptionEnabled)
                put("zipCompressionEnabled", s.zipCompressionEnabled)
                put("blockTrackers", s.blockTrackers)
                put("blockThirdPartyCookies", s.blockThirdPartyCookies)
                put("browserJavaScript", s.browserJavaScript)
                put("browserHttpsOnly", s.browserHttpsOnly)
                put("browserDntGpc", s.browserDntGpc)
                put("screenshotProtection", s.screenshotProtection)
                put("riaOfflineOnly", s.riaOfflineOnly)
                put("riaAiEngine", s.riaAiEngine.name)
                put("vpnEnabled", s.vpnEnabled)
                put("dnsProvider", s.dnsProvider.name)
                put("immersiveBarsHidden", s.immersiveBarsHidden)
                put("clipboardClearSeconds", s.clipboardClearSeconds)
                put("lockEnabled", s.lockEnabled)
                put("lockSaltHex", s.lockSaltHex)
                put("lockPinHashHex", s.lockPinHashHex)
                put("startAtBoot", s.startAtBoot)
                put("imeNumberRow", s.imeNumberRow)
                put("imeHaptics", s.imeHaptics)
                put("autoUpdateCheck", s.autoUpdateCheck)
                put("autoCleanupOnUpdate", s.autoCleanupOnUpdate)
                put("floatingBackBarEnabled", s.floatingBackBarEnabled)
                put("topShadeHandleEnabled", s.topShadeHandleEnabled)
                put("fullOsChromeForExternalApps", s.fullOsChromeForExternalApps)
                put("encryptNotes", s.encryptNotes)
                put("encryptDocsSheets", s.encryptDocsSheets)
                put("encryptVaultFiles", s.encryptVaultFiles)
                put("encryptAudioMemos", s.encryptAudioMemos)
                put("encryptMediaFiles", s.encryptMediaFiles)
                put("updateBannerDismissedCode", s.updateBannerDismissedCode)
                put("lastSchemaVersion", s.lastSchemaVersion)
                put("lastBackupAtMs", s.lastBackupAtMs)
                put("installedVersionCode", s.installedVersionCode)
            }
        )

        root.put(
            "notes",
            JSONArray().apply {
                bundle.notes.forEach { n ->
                    val storedBody = if (encryptContent && s.encryptNotes && n.encrypted) crypto.encryptString(n.body) else n.body
                    put(
                        JSONObject().apply {
                            put("id", n.id)
                            put("title", n.title)
                            put("body", storedBody)
                            put("tags", JSONArray(n.tags))
                            put("pinned", n.pinned)
                            put("encrypted", n.encrypted)
                            put("updatedAtMs", n.updatedAtMs)
                        }
                    )
                }
            }
        )

        root.put(
            "docs",
            JSONArray().apply {
                bundle.docs.forEach { d ->
                    val stored = if (encryptContent && s.encryptDocsSheets && d.encrypted) crypto.encryptString(d.content) else d.content
                    put(
                        JSONObject().apply {
                            put("id", d.id)
                            put("title", d.title)
                            put("content", stored)
                            put("encrypted", d.encrypted)
                            put("updatedAtMs", d.updatedAtMs)
                        }
                    )
                }
            }
        )

        root.put(
            "sheets",
            JSONArray().apply {
                bundle.sheets.forEach { sh ->
                    val cellsObj = JSONObject()
                    sh.cells.forEach { (k, v) -> cellsObj.put(k, v) }
                    val rawCells = cellsObj.toString()
                    val stored = if (encryptContent && s.encryptDocsSheets && sh.encrypted) crypto.encryptString(rawCells) else rawCells
                    put(
                        JSONObject().apply {
                            put("id", sh.id)
                            put("title", sh.title)
                            put("rows", sh.rows)
                            put("cols", sh.cols)
                            put("cells", stored)
                            put("encrypted", sh.encrypted)
                            put("updatedAtMs", sh.updatedAtMs)
                        }
                    )
                }
            }
        )

        root.put(
            "vaultEntries",
            JSONArray().apply {
                bundle.vaultEntries.forEach { v ->
                    put(
                        JSONObject().apply {
                            put("id", v.id)
                            put("name", v.name)
                            put("folder", v.folder)
                            put("category", v.category)
                            put("archiveFileName", v.archiveFileName)
                            put("originalBytes", v.originalBytes)
                            put("compressedBytes", v.compressedBytes)
                            put("encrypted", v.encrypted)
                            put("isFolder", v.isFolder)
                            put("createdAtMs", v.createdAtMs)
                        }
                    )
                }
            }
        )

        root.put(
            "contacts",
            JSONArray().apply {
                bundle.contacts.forEach { c ->
                    put(
                        JSONObject().apply {
                            put("id", c.id)
                            put("label", c.label)
                            put("phone", c.phone)
                            put("favorite", c.favorite)
                        }
                    )
                }
            }
        )

        root.put(
            "notifications",
            JSONArray().apply {
                bundle.notifications.take(40).forEach { notif ->
                    put(
                        JSONObject().apply {
                            put("id", notif.id)
                            put("title", notif.title)
                            put("message", notif.message)
                            put("category", notif.category)
                            put("timestampMs", notif.timestampMs)
                            put("read", notif.read)
                        }
                    )
                }
            }
        )

        root.put(
            "privacyEvents",
            JSONArray().apply {
                bundle.privacyEvents.take(80).forEach { ev ->
                    put(
                        JSONObject().apply {
                            put("id", ev.id)
                            put("type", ev.type)
                            put("detail", ev.detail)
                            put("timestampMs", ev.timestampMs)
                        }
                    )
                }
            }
        )

        root.put(
            "calcHistory",
            JSONArray().apply {
                bundle.calcHistory.take(30).forEach { h ->
                    put(
                        JSONObject().apply {
                            put("expression", h.expression)
                            put("result", h.result)
                            put("timestampMs", h.timestampMs)
                        }
                    )
                }
            }
        )

        root.put(
            "bookmarks",
            JSONArray().apply {
                bundle.bookmarks.forEach { (title, url) ->
                    put(
                        JSONObject().apply {
                            put("title", title)
                            put("url", url)
                        }
                    )
                }
            }
        )

        root.put(
            "appGroups",
            JSONArray().apply {
                bundle.appGroups.forEach { g ->
                    put(
                        JSONObject().apply {
                            put("id", g.id)
                            put("name", g.name)
                            put("builtInAppIds", JSONArray(g.builtInAppIds))
                            put("externalPackages", JSONArray(g.externalPackages))
                        }
                    )
                }
            }
        )

        root.put("pinnedExternalApps", JSONArray(bundle.pinnedExternalApps))

        root.put(
            "installedWebApps",
            JSONArray().apply {
                bundle.installedWebApps.forEach { w ->
                    put(
                        JSONObject().apply {
                            put("id", w.id)
                            put("name", w.name)
                            put("entryRelativePath", w.entryRelativePath)
                            put("baseDirRelative", w.baseDirRelative)
                            put("sizeBytes", w.sizeBytes)
                            put("fileCount", w.fileCount)
                            put("techBadge", w.techBadge)
                            put("installedAtMs", w.installedAtMs)
                        }
                    )
                }
            }
        )

        return root.toString()
    }

    private fun decodeBundle(jsonText: String): PersistedOsBundle {
        val root = JSONObject(jsonText)
        val sObj = root.optJSONObject("settings") ?: JSONObject()
        val settings = OsSettings(
            paletteId = sObj.optString("paletteId", "obsidian_indigo"),
            darkTheme = sObj.optBoolean("darkTheme", true),
            cornerStyleId = sObj.optString("cornerStyleId", "balanced"),
            privacyPreset = PrivacyPreset.fromName(sObj.optString("privacyPreset", "HARDENED")),
            encryptionEnabled = sObj.optBoolean("encryptionEnabled", true),
            zipCompressionEnabled = sObj.optBoolean("zipCompressionEnabled", true),
            blockTrackers = sObj.optBoolean("blockTrackers", true),
            blockThirdPartyCookies = sObj.optBoolean("blockThirdPartyCookies", true),
            browserJavaScript = sObj.optBoolean("browserJavaScript", true),
            browserHttpsOnly = sObj.optBoolean("browserHttpsOnly", true),
            browserDntGpc = sObj.optBoolean("browserDntGpc", true),
            screenshotProtection = sObj.optBoolean("screenshotProtection", false),
            riaOfflineOnly = sObj.optBoolean("riaOfflineOnly", false),
            riaAiEngine = RiaAiEngine.fromName(sObj.optString("riaAiEngine", RiaAiEngine.AUTO.name)),
            vpnEnabled = sObj.optBoolean("vpnEnabled", true),
            dnsProvider = DnsProvider.fromName(sObj.optString("dnsProvider", DnsProvider.CLOUDFLARE.name)),
            immersiveBarsHidden = sObj.optBoolean("immersiveBarsHidden", true),
            clipboardClearSeconds = sObj.optInt("clipboardClearSeconds", 30),
            lockEnabled = sObj.optBoolean("lockEnabled", false),
            lockSaltHex = sObj.optString("lockSaltHex", ""),
            lockPinHashHex = sObj.optString("lockPinHashHex", ""),
            startAtBoot = sObj.optBoolean("startAtBoot", true),
            imeNumberRow = sObj.optBoolean("imeNumberRow", true),
            imeHaptics = sObj.optBoolean("imeHaptics", true),
            autoUpdateCheck = sObj.optBoolean("autoUpdateCheck", true),
            autoCleanupOnUpdate = sObj.optBoolean("autoCleanupOnUpdate", true),
            floatingBackBarEnabled = sObj.optBoolean("floatingBackBarEnabled", true),
            topShadeHandleEnabled = sObj.optBoolean("topShadeHandleEnabled", true),
            fullOsChromeForExternalApps = sObj.optBoolean("fullOsChromeForExternalApps", true),
            encryptNotes = sObj.optBoolean("encryptNotes", true),
            encryptDocsSheets = sObj.optBoolean("encryptDocsSheets", true),
            encryptVaultFiles = sObj.optBoolean("encryptVaultFiles", true),
            encryptAudioMemos = sObj.optBoolean("encryptAudioMemos", true),
            encryptMediaFiles = sObj.optBoolean("encryptMediaFiles", true),
            updateBannerDismissedCode = sObj.optInt("updateBannerDismissedCode", 0),
            lastSchemaVersion = sObj.optInt("lastSchemaVersion", 4),
            lastBackupAtMs = sObj.optLong("lastBackupAtMs", 0L),
            installedVersionCode = sObj.optInt("installedVersionCode", UpdateCleanupManager.CURRENT_VERSION_CODE)
        )

        val notesArr = root.optJSONArray("notes") ?: JSONArray()
        val notes = (0 until notesArr.length()).map { i ->
            val o = notesArr.getJSONObject(i)
            val tagsArr = o.optJSONArray("tags") ?: JSONArray()
            val tags = (0 until tagsArr.length()).map { tagsArr.getString(it) }
            OsNote(
                id = o.optString("id", UUID.randomUUID().toString()),
                title = o.optString("title", ""),
                body = crypto.decryptString(o.optString("body", "")),
                tags = tags,
                pinned = o.optBoolean("pinned", false),
                encrypted = o.optBoolean("encrypted", true),
                updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis())
            )
        }

        val docsArr = root.optJSONArray("docs") ?: JSONArray()
        val docs = (0 until docsArr.length()).map { i ->
            val o = docsArr.getJSONObject(i)
            OsWordDoc(
                id = o.optString("id", UUID.randomUUID().toString()),
                title = o.optString("title", "Untitled Doc"),
                content = crypto.decryptString(o.optString("content", "")),
                encrypted = o.optBoolean("encrypted", true),
                updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis())
            )
        }

        val sheetsArr = root.optJSONArray("sheets") ?: JSONArray()
        val sheets = (0 until sheetsArr.length()).map { i ->
            val o = sheetsArr.getJSONObject(i)
            val decryptedCellsJson = crypto.decryptString(o.optString("cells", "{}"))
            val cObj = try { JSONObject(decryptedCellsJson) } catch (_: Exception) { JSONObject() }
            val cellMap = mutableMapOf<String, String>()
            cObj.keys().forEach { key -> cellMap[key] = cObj.optString(key, "") }
            OsSheet(
                id = o.optString("id", UUID.randomUUID().toString()),
                title = o.optString("title", "Sheet"),
                rows = o.optInt("rows", 10),
                cols = o.optInt("cols", 5),
                cells = cellMap,
                encrypted = o.optBoolean("encrypted", true),
                updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis())
            )
        }

        val vaultArr = root.optJSONArray("vaultEntries") ?: JSONArray()
        val vaultEntries = (0 until vaultArr.length()).map { i ->
            val o = vaultArr.getJSONObject(i)
            VaultEntry(
                id = o.optString("id", UUID.randomUUID().toString()),
                name = o.optString("name", "file"),
                folder = o.optString("folder", "/"),
                category = o.optString("category", "file"),
                archiveFileName = o.optString("archiveFileName", ""),
                originalBytes = o.optLong("originalBytes", 0L),
                compressedBytes = o.optLong("compressedBytes", 0L),
                encrypted = o.optBoolean("encrypted", true),
                isFolder = o.optBoolean("isFolder", false),
                createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis())
            )
        }

        val contactsArr = root.optJSONArray("contacts") ?: JSONArray()
        val contacts = (0 until contactsArr.length()).map { i ->
            val o = contactsArr.getJSONObject(i)
            QuickContact(
                id = o.optString("id", UUID.randomUUID().toString()),
                label = o.optString("label", ""),
                phone = o.optString("phone", ""),
                favorite = o.optBoolean("favorite", true)
            )
        }

        val notifArr = root.optJSONArray("notifications") ?: JSONArray()
        val notifications = (0 until notifArr.length()).map { i ->
            val o = notifArr.getJSONObject(i)
            OsNotification(
                id = o.optString("id", UUID.randomUUID().toString()),
                title = o.optString("title", ""),
                message = o.optString("message", ""),
                category = o.optString("category", "SYSTEM"),
                timestampMs = o.optLong("timestampMs", System.currentTimeMillis()),
                read = o.optBoolean("read", false)
            )
        }

        val evArr = root.optJSONArray("privacyEvents") ?: JSONArray()
        val privacyEvents = (0 until evArr.length()).map { i ->
            val o = evArr.getJSONObject(i)
            PrivacyEvent(
                id = o.optString("id", UUID.randomUUID().toString()),
                type = o.optString("type", "SYSTEM"),
                detail = o.optString("detail", ""),
                timestampMs = o.optLong("timestampMs", System.currentTimeMillis())
            )
        }

        val histArr = root.optJSONArray("calcHistory") ?: JSONArray()
        val calcHistory = (0 until histArr.length()).map { i ->
            val o = histArr.getJSONObject(i)
            CalculatorEntry(
                expression = o.optString("expression", ""),
                result = o.optString("result", ""),
                timestampMs = o.optLong("timestampMs", System.currentTimeMillis())
            )
        }

        val bmArr = root.optJSONArray("bookmarks") ?: JSONArray()
        val bookmarks = (0 until bmArr.length()).map { i ->
            val o = bmArr.getJSONObject(i)
            o.optString("title", "") to o.optString("url", "")
        }.filter { it.second.isNotBlank() }

        val grpArr = root.optJSONArray("appGroups") ?: JSONArray()
        val appGroups = (0 until grpArr.length()).map { i ->
            val o = grpArr.getJSONObject(i)
            val bArr = o.optJSONArray("builtInAppIds") ?: JSONArray()
            val eArr = o.optJSONArray("externalPackages") ?: JSONArray()
            AppGroup(
                id = o.optString("id", UUID.randomUUID().toString()),
                name = o.optString("name", "Folder"),
                builtInAppIds = (0 until bArr.length()).map { bArr.getString(it) },
                externalPackages = (0 until eArr.length()).map { eArr.getString(it) }
            )
        }

        val extArr = root.optJSONArray("pinnedExternalApps") ?: JSONArray()
        val pinnedExternalApps = (0 until extArr.length()).map { extArr.getString(it) }

        val webArr = root.optJSONArray("installedWebApps") ?: JSONArray()
        val installedWebApps = (0 until webArr.length()).map { i ->
            val o = webArr.getJSONObject(i)
            InstalledWebApp(
                id = o.optString("id", UUID.randomUUID().toString()),
                name = o.optString("name", "Web App"),
                entryRelativePath = o.optString("entryRelativePath", "index.html"),
                baseDirRelative = o.optString("baseDirRelative", ""),
                sizeBytes = o.optLong("sizeBytes", 0L),
                fileCount = o.optInt("fileCount", 1),
                techBadge = o.optString("techBadge", "Web App"),
                installedAtMs = o.optLong("installedAtMs", System.currentTimeMillis())
            )
        }

        return PersistedOsBundle(
            settings = settings,
            notes = notes,
            docs = docs,
            sheets = sheets,
            vaultEntries = vaultEntries,
            contacts = contacts,
            notifications = notifications,
            privacyEvents = privacyEvents,
            calcHistory = calcHistory,
            bookmarks = bookmarks,
            appGroups = appGroups,
            pinnedExternalApps = pinnedExternalApps,
            installedWebApps = installedWebApps
        )
    }

    private fun createInitialBundle(): PersistedOsBundle {
        val vaultEntries = mutableListOf<VaultEntry>(
            VaultEntry(
                id = "folder_photos",
                name = "Photos",
                folder = "/",
                category = "folder",
                isFolder = true
            ),
            VaultEntry(
                id = "folder_docs",
                name = "Documents",
                folder = "/",
                category = "folder",
                isFolder = true
            ),
            VaultEntry(
                id = "folder_audio",
                name = "Audio",
                folder = "/",
                category = "folder",
                isFolder = true
            )
        )

        // Seed a compressed text readme into the real ZIP Vault so compression stats work immediately
        val readmeBytes = (
            "Experiment OS Privacy Vault\n" +
                "All imported photos, videos, documents, and exports are compressed using DEFLATE ZIP\n" +
                "and optionally wrapped with AES-256-GCM hardware-backed Android Keystore encryption.\n" +
                "Everything runs locally offline by default. Optional Google backup is available in Settings.\n"
            ).repeat(6).toByteArray(Charsets.UTF_8)
        zipVault.storeBytesAsZip("vault_readme.txt", readmeBytes, "document", encrypt = true)
            .onSuccess { res ->
                vaultEntries.add(
                    VaultEntry(
                        id = "seed_readme",
                        name = res.displayName,
                        folder = "/Documents",
                        category = res.mimeCategory,
                        archiveFileName = res.archiveFileName,
                        originalBytes = res.originalBytes,
                        compressedBytes = res.compressedBytes,
                        encrypted = res.encrypted
                    )
                )
            }

        // Seed the alpine sample photo compressed into ZIP vault
        try {
            val bmp = BitmapFactory.decodeResource(context.resources, R.drawable.img_sample_alpine_1798329879111)
            if (bmp != null) {
                val bos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, bos)
                zipVault.storeBytesAsZip("alpine_twilight.jpg", bos.toByteArray(), "photo", encrypt = true)
                    .onSuccess { res ->
                        vaultEntries.add(
                            VaultEntry(
                                id = "seed_alpine",
                                name = res.displayName,
                                folder = "/Photos",
                                category = res.mimeCategory,
                                archiveFileName = res.archiveFileName,
                                originalBytes = res.originalBytes,
                                compressedBytes = res.compressedBytes,
                                encrypted = res.encrypted
                            )
                        )
                    }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Skipped seeding alpine photo", e)
        }

        val now = System.currentTimeMillis()
        return PersistedOsBundle(
            settings = OsSettings(),
            notes = listOf(
                OsNote(
                    id = "note_welcome",
                    title = "Welcome to Experiment OS",
                    body = "Swipe down for your custom notification shade and quick privacy toggles.\n\nSwipe left from Home (Recents) to open All Apps.\n\nTap the glowing Ria orb to run offline commands like \"open settings\", \"new note Buy tea\", or ask research questions.",
                    tags = listOf("guide", "privacy"),
                    pinned = true,
                    encrypted = true,
                    updatedAtMs = now
                ),
                OsNote(
                    id = "note_security",
                    title = "Offline ZIP Vault Tips",
                    body = "Every photo, video, or file imported into File Vault is compressed into a .zip archive and encrypted with AES-256-GCM to save storage.\n\nOptional cloud backup is inside Settings -> Backup & Updates.",
                    tags = listOf("vault"),
                    pinned = false,
                    encrypted = true,
                    updatedAtMs = now - 3600_000L
                )
            ),
            docs = listOf(
                OsWordDoc(
                    id = "doc_privacy_charter",
                    title = "Personal Privacy Charter",
                    content = "# My Privacy Charter\n\n- Keep core notes and files offline inside the encrypted ZIP vault.\n- Browse with tracker and third-party cookie blocking enabled.\n- Review Privacy Dashboard weekly to monitor blocked domains.\n- Use optional cloud backup only when migrating devices.",
                    encrypted = true,
                    updatedAtMs = now
                )
            ),
            sheets = listOf(
                OsSheet(
                    id = "sheet_budget",
                    title = "Monthly Budget",
                    rows = 8,
                    cols = 4,
                    cells = mapOf(
                        "A1" to "Category", "B1" to "Planned", "C1" to "Actual", "D1" to "Delta",
                        "A2" to "Groceries", "B2" to "420", "C2" to "385", "D2" to "=B2-C2",
                        "A3" to "Utilities", "B3" to "160", "C3" to "148", "D3" to "=B3-C3",
                        "A4" to "Transit", "B4" to "95", "C4" to "90", "D4" to "=B4-C4",
                        "A5" to "Savings", "B5" to "300", "C5" to "300", "D5" to "=B5-C5",
                        "A6" to "Total", "B6" to "=SUM(B2:B5)", "C6" to "=SUM(C2:C5)", "D6" to "=SUM(D2:D5)"
                    ),
                    encrypted = true,
                    updatedAtMs = now
                )
            ),
            vaultEntries = vaultEntries,
            contacts = listOf(
                QuickContact(
                    id = "contact_mum",
                    label = "Mum",
                    phone = "",
                    favorite = true
                )
            ),
            notifications = listOf(
                OsNotification(
                    id = "notif_shield",
                    title = "Privacy Shield Active",
                    message = "Hardened protection preset is on with AES-256-GCM Keystore encryption.",
                    category = "PRIVACY",
                    timestampMs = now - 120_000L
                ),
                OsNotification(
                    id = "notif_zip",
                    title = "ZIP Vault Ready",
                    message = "Files imported into File Vault are automatically compressed to save storage.",
                    category = "SYSTEM",
                    timestampMs = now - 600_000L
                )
            ),
            privacyEvents = listOf(
                PrivacyEvent(
                    id = "ev_keystore",
                    type = "ENCRYPTED_WRITE",
                    detail = "Android Keystore AES-256-GCM vault initialized offline.",
                    timestampMs = now - 180_000L
                ),
                PrivacyEvent(
                    id = "ev_zip_init",
                    type = "ZIP_COMPRESSED",
                    detail = "Starter vault assets compressed into local .zip archives.",
                    timestampMs = now - 150_000L
                )
            ),
            calcHistory = listOf(
                CalculatorEntry("256 * 8", "2048", now - 900_000L)
            ),
            bookmarks = listOf(
                "DuckDuckGo" to "https://duckduckgo.com",
                "Wikipedia" to "https://en.m.wikipedia.org",
                "EFF Privacy" to "https://www.eff.org",
                "Brave Search" to "https://search.brave.com"
            ),
            appGroups = listOf(
                AppGroup(
                    id = "group_media",
                    name = "Media Studio",
                    builtInAppIds = listOf(OsAppId.CAMERA.name, OsAppId.GALLERY.name, OsAppId.PHOTO_EDITOR.name, OsAppId.RECORDER.name)
                ),
                AppGroup(
                    id = "group_office",
                    name = "Office",
                    builtInAppIds = listOf(OsAppId.NOTES.name, OsAppId.WORD_EDITOR.name, OsAppId.SPREADSHEET.name, OsAppId.CALCULATOR.name)
                )
            )
        )
    }
}
