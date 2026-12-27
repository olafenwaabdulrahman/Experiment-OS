package com.example.core

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import java.io.File

data class ResetReport(
    val filesDeleted: Int,
    val servicesStopped: Int,
    val keystoreWiped: Boolean,
    val runtimeRevokedOnKill: Boolean
) {
    val summary: String
        get() = buildString {
            append("Deleted $filesDeleted local items")
            if (servicesStopped > 0) append(" • stopped $servicesStopped services")
            if (keystoreWiped) append(" • wiped AES key")
            if (runtimeRevokedOnKill) append(" • revoked runtime permissions")
        }
}

/**
 * Provides clean, safe Factory Reset, Permission Revocation, and Uninstall helpers so users
 * who set Experiment OS as their Default Home Launcher can easily revert permissions, wipe all
 * local data, and uninstall the OS without getting stuck.
 */
object OsResetHelper {

    fun stopAllServices(context: Context): Int {
        var count = 0
        // 1. Stop Shield DNS VPN
        try {
            val vpnStop = Intent(context, ExperimentOsVpnService::class.java).apply {
                action = ExperimentOsVpnService.ACTION_STOP
            }
            context.startService(vpnStop)
            count++
        } catch (_: Exception) {
        }
        // 2. Stop Floating Chrome / Back Bar Service & hide overlays
        try {
            ExperimentOsBackBarService.hide(context)
            count++
        } catch (_: Exception) {
        }
        // 3. Disconnect Accessibility Service via official API 24+ disableSelf()
        if (ExperimentOsAccessibilityService.disableService()) {
            count++
        }
        return count
    }

    /**
     * On Android 13+ (API 33+), revokes dangerous runtime permissions granted to Experiment OS.
     * Android applies the revocation cleanly on next process restart.
     */
    fun revokeRuntimePermissionsOnKill(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                context.revokeSelfPermissionsOnKill(
                    listOf(
                        Manifest.permission.CAMERA,
                        Manifest.permission.RECORD_AUDIO,
                        Manifest.permission.POST_NOTIFICATIONS
                    )
                )
                true
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }
    }

    /**
     * Performs a full local Factory Reset of Experiment OS:
     * stops services, disables boot auto-start, deletes state JSON, encrypted vault files,
     * installed web apps, caches, preferences, and optionally wipes the Keystore AES key.
     */
    fun performFactoryReset(
        context: Context,
        crypto: CryptoVaultManager,
        wipeKeystore: Boolean = true,
        revokeRuntimePerms: Boolean = true
    ): ResetReport {
        val servicesStopped = stopAllServices(context)

        // Disable boot auto-start in device-protected storage so reboot won't relaunch services
        try {
            ExperimentOsBootReceiver.syncPrefs(
                context = context,
                startAtBoot = false,
                vpnAutostart = false,
                dnsIp = "1.1.1.1"
            )
        } catch (_: Exception) {
        }

        var deleted = 0
        // Clear state JSON, custom wallpaper, crash log & temp files
        listOf(
            File(context.filesDir, "experiment_os_state.json"),
            File(context.filesDir, "experiment_os_state.json.tmp"),
            File(context.filesDir, "custom_wallpaper.jpg"),
            File(context.filesDir, "last_crash_summary.txt")
        ).forEach { f ->
            if (f.exists() && f.delete()) deleted++
        }

        // Wipe actual ZIP vault directory (zip_vault/) AND legacy vault/ if present
        listOf("zip_vault", "vault").forEach { dirName ->
            val vaultDir = File(context.filesDir, dirName)
            if (vaultDir.exists()) {
                deleted += deleteRecursivelyCount(vaultDir)
            }
        }

        // Wipe installed sandboxed web apps
        val webAppsDir = File(context.filesDir, "webapps")
        if (webAppsDir.exists()) {
            deleted += deleteRecursivelyCount(webAppsDir)
        }

        // Wipe cache (APK probes, temp previews)
        if (context.cacheDir.exists()) {
            context.cacheDir.listFiles()?.forEach { child ->
                deleted += deleteRecursivelyCount(child)
            }
        }

        // Clear all standard SharedPreferences used by Experiment OS
        listOf(
            "experiment_os_ime_prefs",
            "experiment_os_crash_prefs",
            ExperimentOsBootReceiver.PREFS_NAME
        ).forEach { prefName ->
            try {
                context.getSharedPreferences(prefName, Context.MODE_PRIVATE).edit().clear().apply()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    context.createDeviceProtectedStorageContext()
                        .getSharedPreferences(prefName, Context.MODE_PRIVATE)
                        .edit()
                        .clear()
                        .apply()
                }
                deleted++
            } catch (_: Exception) {
            }
        }

        val keyWiped = if (wipeKeystore) crypto.deleteMasterKey() else false
        val runtimeRevoked = if (revokeRuntimePerms) revokeRuntimePermissionsOnKill(context) else false

        return ResetReport(
            filesDeleted = deleted,
            servicesStopped = servicesStopped,
            keystoreWiped = keyWiped,
            runtimeRevokedOnKill = runtimeRevoked
        )
    }

    private fun deleteRecursivelyCount(file: File): Int {
        var count = 0
        if (file.isDirectory) {
            file.listFiles()?.forEach { count += deleteRecursivelyCount(it) }
        }
        if (file.delete()) count++
        return count
    }

    fun openAppInfoSettings(context: Context) {
        try {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
        }
    }

    fun openUninstallOs(context: Context): Boolean {
        stopAllServices(context)
        return try {
            val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:${context.packageName}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            try {
                openAppInfoSettings(context)
                true
            } catch (_: Exception) {
                false
            }
        }
    }
}
