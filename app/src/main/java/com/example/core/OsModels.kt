package com.example.core

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import androidx.annotation.Keep

enum class OsAppId(
    val title: String,
    val subtitle: String,
    val category: AppCategory,
    val estimatedRamMb: Int
) {
    CALCULATOR("Calculator", "Standard & scientific", AppCategory.PRODUCTIVITY, 28),
    NOTES("Notes", "AES-256 encrypted notes", AppCategory.PRODUCTIVITY, 38),
    FILES("File Vault", "ZIP-compressed storage", AppCategory.PRIVACY, 64),
    SPREADSHEET("Sheets", "Formulas & CSV export", AppCategory.PRODUCTIVITY, 56),
    WORD_EDITOR("Docs", "Distraction-free writer", AppCategory.PRODUCTIVITY, 52),
    CAMERA("Camera", "Private CameraX capture", AppCategory.MEDIA, 78),
    GALLERY("Gallery", "Encrypted media viewer", AppCategory.MEDIA, 72),
    PHOTO_EDITOR("Photo Lab", "Filters & ZIP export", AppCategory.MEDIA, 96),
    RECORDER("Voice Memo", "Audio recorder & vault", AppCategory.MEDIA, 34),
    BROWSER("Shield Web", "Private tracker-blocking browser", AppCategory.PRIVACY, 128),
    TERMINAL("Terminal", "OS shell & Termux bridge", AppCategory.SYSTEM, 42),
    SETTINGS("Settings", "Privacy, Theme & Updates", AppCategory.SYSTEM, 44)
}

enum class AppCategory(val label: String) {
    ALL("All"),
    PRODUCTIVITY("Productivity"),
    MEDIA("Media"),
    PRIVACY("Privacy"),
    SYSTEM("System")
}

enum class PrivacyPreset(
    val label: String,
    val summary: String,
    val scoreBonus: Int
) {
    BALANCED("Balanced", "Core tracker blocking and encrypted vault storage.", 78),
    HARDENED("Hardened", "Blocks trackers, 3rd-party cookies, and screenshots.", 91),
    LOCKDOWN("Lockdown", "Disables JS by default, offline Ria, strict clipboard wipe.", 99);

    companion object {
        fun fromName(name: String): PrivacyPreset =
            entries.firstOrNull { it.name == name } ?: HARDENED
    }
}

enum class RiaAiEngine(val label: String) {
    AUTO("Auto"),
    GEMMA_4_31B("Gemma 4 31B"),
    FIREBASE_AI("Firebase AI");

    companion object {
        fun fromName(name: String): RiaAiEngine =
            entries.firstOrNull { it.name == name } ?: AUTO
    }
}

enum class DnsProvider(val label: String, val ip: String) {
    CLOUDFLARE("Cloudflare", "1.1.1.1"),
    QUAD9("Quad9", "9.9.9.9"),
    ADGUARD("AdGuard", "94.140.14.14");

    companion object {
        fun fromName(name: String): DnsProvider =
            entries.firstOrNull { it.name == name } ?: CLOUDFLARE
    }
}

data class OsSettings(
    val paletteId: String = "obsidian_indigo",
    val darkTheme: Boolean = true,
    val cornerStyleId: String = "balanced",
    val privacyPreset: PrivacyPreset = PrivacyPreset.HARDENED,
    val encryptionEnabled: Boolean = true,
    val zipCompressionEnabled: Boolean = true,
    val blockTrackers: Boolean = true,
    val blockThirdPartyCookies: Boolean = true,
    val browserJavaScript: Boolean = true,
    val browserHttpsOnly: Boolean = true,
    val browserDntGpc: Boolean = true,
    val screenshotProtection: Boolean = false,
    val riaOfflineOnly: Boolean = false,
    val riaAiEngine: RiaAiEngine = RiaAiEngine.AUTO,
    val vpnEnabled: Boolean = true,
    val dnsProvider: DnsProvider = DnsProvider.CLOUDFLARE,
    val immersiveBarsHidden: Boolean = true,
    val clipboardClearSeconds: Int = 30,
    val lockEnabled: Boolean = false,
    val lockSaltHex: String = "",
    val lockPinHashHex: String = "",
    val startAtBoot: Boolean = true,
    val imeNumberRow: Boolean = true,
    val imeHaptics: Boolean = true,
    val autoUpdateCheck: Boolean = true,
    val autoCleanupOnUpdate: Boolean = true,
    val floatingBackBarEnabled: Boolean = true,
    val topShadeHandleEnabled: Boolean = true,
    val fullOsChromeForExternalApps: Boolean = true,
    val encryptNotes: Boolean = true,
    val encryptDocsSheets: Boolean = true,
    val encryptVaultFiles: Boolean = true,
    val encryptAudioMemos: Boolean = true,
    val encryptMediaFiles: Boolean = true,
    val lockedAppKeys: List<String> = emptyList(),
    val customWallpaperPath: String = "",
    val wallpaperDimAlpha: Float = 0.55f,
    val showWidgetRam: Boolean = true,
    val showWidgetVpn: Boolean = true,
    val showWidgetQuickActions: Boolean = true,
    val updateBannerDismissedCode: Int = 0,
    val lastSchemaVersion: Int = 5,
    val lastBackupAtMs: Long = 0L,
    val installedVersionCode: Int = 200,
    val appliedPatchVersions: List<Int> = emptyList()
)

data class InstalledWebApp(
    val id: String,
    val name: String,
    val entryRelativePath: String = "index.html",
    val baseDirRelative: String = "",
    val sizeBytes: Long = 0L,
    val fileCount: Int = 1,
    val techBadge: String = "Web App",
    val installedAtMs: Long = System.currentTimeMillis()
)

data class AppGroup(
    val id: String,
    val name: String,
    val builtInAppIds: List<String> = emptyList(),
    val externalPackages: List<String> = emptyList()
)

data class OsNote(
    val id: String,
    val title: String,
    val body: String,
    val tags: List<String> = emptyList(),
    val pinned: Boolean = false,
    val encrypted: Boolean = true,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class OsWordDoc(
    val id: String,
    val title: String,
    val content: String,
    val encrypted: Boolean = true,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class OsSheet(
    val id: String,
    val title: String,
    val rows: Int,
    val cols: Int,
    val cells: Map<String, String>,
    val encrypted: Boolean = true,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class VaultEntry(
    val id: String,
    val name: String,
    val folder: String = "/",
    val category: String = "file",
    val archiveFileName: String = "",
    val originalBytes: Long = 0L,
    val compressedBytes: Long = 0L,
    val encrypted: Boolean = true,
    val isFolder: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    val savedPercent: Int
        get() {
            if (originalBytes <= 0L || compressedBytes >= originalBytes) return 0
            return (((originalBytes - compressedBytes) * 100f) / originalBytes).toInt().coerceIn(0, 99)
        }
}

data class QuickContact(
    val id: String,
    val label: String,
    val phone: String,
    val favorite: Boolean = true
)

data class OsNotification(
    val id: String,
    val title: String,
    val message: String,
    val category: String = "SYSTEM",
    val timestampMs: Long = System.currentTimeMillis(),
    val read: Boolean = false
)

data class PrivacyEvent(
    val id: String,
    val type: String,
    val detail: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class RecentTask(
    val appId: OsAppId? = null,
    val summary: String,
    val pinned: Boolean = false,
    val lastOpenedMs: Long = System.currentTimeMillis(),
    val estimatedRamMb: Int = appId?.estimatedRamMb ?: 64,
    val externalPackage: String? = null,
    val externalActivity: String = "",
    val webAppId: String? = null,
    val label: String = appId?.title ?: ""
) {
    val taskKey: String
        get() = when {
            appId != null -> "os:${appId.name}"
            webAppId != null -> "web:$webAppId"
            externalPackage != null -> "ext:$externalPackage"
            else -> "task:$label"
        }

    val displayTitle: String
        get() = label.ifBlank { appId?.title ?: externalPackage?.substringAfterLast('.') ?: "App" }
}

data class CalculatorEntry(
    val expression: String,
    val result: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class TerminalLine(
    val id: String,
    val text: String,
    val isCommand: Boolean = false,
    val isError: Boolean = false
)

data class RiaMessage(
    val id: String,
    val fromUser: Boolean,
    val text: String,
    val modeLabel: String = "Offline",
    val actionBadge: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

sealed interface RiaCloudState {
    data object Idle : RiaCloudState
    data object Loading : RiaCloudState
    data class Streaming(val partialText: String) : RiaCloudState
    data class Error(val message: String) : RiaCloudState
}

data class OsUpdateInfo(
    val id: String = "",
    val versionName: String = "Experiment OS 2.0.0",
    val versionCode: Int = 200,
    val channel: String = "stable",
    val changelog: String = "You are running the latest built-in Experiment OS privacy build.",
    val updateAvailable: Boolean = false,
    val isDelta: Boolean = true,
    val baseVersionCode: Int = 0,
    val isZipped: Boolean = false,
    val chunkCount: Int = 0,
    val payloadSizeBytes: Long = 0L,
    val sha256: String = "",
    val downloadUrl: String = ""
)

@Keep
@IgnoreExtraProperties
data class FirestoreUserBackup(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val appVersion: String = "",
    val payloadJson: String = "",
    val itemCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreOsUpdate(
    @DocumentId val id: String = "",
    val versionName: String = "",
    val versionCode: Long = 0L,
    val channel: String = "stable",
    val changelog: String = "",
    val isDelta: Boolean = true,
    val baseVersionCode: Long = 0L,
    val isZipped: Boolean = false,
    val chunkCount: Long = 0L,
    val payloadSizeBytes: Long = 0L,
    val sha256: String = "",
    val downloadUrl: String = ""
)

@Keep
@IgnoreExtraProperties
data class FirestoreOsUpdateChunk(
    @DocumentId val id: String = "",
    val index: Long = 0L,
    val totalChunks: Long = 0L,
    val dataBase64: String = ""
)

data class PersistedOsBundle(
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
    val appGroups: List<AppGroup> = emptyList(),
    val pinnedExternalApps: List<String> = emptyList(),
    val installedWebApps: List<InstalledWebApp> = emptyList()
)
