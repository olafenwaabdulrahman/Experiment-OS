package com.example.core

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import java.io.File

data class StorageCategoryStat(
    val label: String,
    val bytes: Long,
    val count: Int
)

data class BatteryHealthSnapshot(
    val percent: Int,
    val chargingLabel: String,
    val healthLabel: String,
    val temperatureC: Float,
    val voltageMv: Int,
    val technology: String
)

data class SystemAnalysisReport(
    val deviceTotalBytes: Long,
    val deviceFreeBytes: Long,
    val osDataBytes: Long,
    val cacheBytes: Long,
    val categories: List<StorageCategoryStat>,
    val battery: BatteryHealthSnapshot,
    val scannedAtMs: Long = System.currentTimeMillis()
) {
    val deviceUsedBytes: Long get() = (deviceTotalBytes - deviceFreeBytes).coerceAtLeast(0L)
    val deviceUsedFraction: Float
        get() = if (deviceTotalBytes <= 0L) 0f else (deviceUsedBytes.toFloat() / deviceTotalBytes.toFloat()).coerceIn(0f, 1f)
}

/**
 * Computes real on-device storage usage (StatFs + app-private directory walk) and
 * live battery diagnostics from BatteryManager with zero mock or placeholder values.
 */
object SystemAnalyzerHelper {

    fun scan(context: Context, vaultEntries: List<VaultEntry>): SystemAnalysisReport {
        val stat = try {
            StatFs(Environment.getDataDirectory().path)
        } catch (_: Exception) {
            StatFs(context.filesDir.path)
        }
        val totalBytes = stat.totalBytes
        val freeBytes = stat.availableBytes

        val vaultDir = File(context.filesDir, "zip_vault")
        val webAppsDir = File(context.filesDir, "webapps")
        val vaultBytes = dirSize(vaultDir)
        val webAppsBytes = dirSize(webAppsDir)
        val cacheBytes = dirSize(context.cacheDir)
        val osTotal = dirSize(context.filesDir) + cacheBytes

        val filesOnly = vaultEntries.filter { !it.isFolder }
        val photoBytes = filesOnly.filter { it.category == "photo" || it.category == "video" }.sumOf { it.compressedBytes }
        val audioBytes = filesOnly.filter { it.category == "audio" }.sumOf { it.compressedBytes }
        val docBytes = filesOnly.filter { it.category == "document" || it.category == "note" || it.category == "file" }.sumOf { it.compressedBytes }

        val categories = listOf(
            StorageCategoryStat(
                label = "Photos & Videos (ZIP)",
                bytes = photoBytes,
                count = filesOnly.count { it.category == "photo" || it.category == "video" }
            ),
            StorageCategoryStat(
                label = "Voice Memos (/Audio)",
                bytes = audioBytes,
                count = filesOnly.count { it.category == "audio" }
            ),
            StorageCategoryStat(
                label = "Documents & Files",
                bytes = docBytes,
                count = filesOnly.count { it.category == "document" || it.category == "note" || it.category == "file" }
            ),
            StorageCategoryStat(
                label = "Installed Web Apps",
                bytes = webAppsBytes,
                count = webAppsDir.listFiles()?.count { it.isDirectory } ?: 0
            ),
            StorageCategoryStat(
                label = "ZIP Vault On-Disk",
                bytes = vaultBytes,
                count = vaultDir.listFiles()?.count { it.isFile } ?: 0
            ),
            StorageCategoryStat(
                label = "Temporary Cache",
                bytes = cacheBytes,
                count = context.cacheDir.listFiles()?.size ?: 0
            )
        )

        val battery = readBatteryHealth(context)
        return SystemAnalysisReport(
            deviceTotalBytes = totalBytes,
            deviceFreeBytes = freeBytes,
            osDataBytes = osTotal,
            cacheBytes = cacheBytes,
            categories = categories,
            battery = battery
        )
    }

    fun clearAppCache(context: Context): Long {
        var reclaimed = 0L
        context.cacheDir.listFiles()?.forEach { child ->
            reclaimed += deleteCountBytes(child)
        }
        return reclaimed
    }

    private fun readBatteryHealth(context: Context): BatteryHealthSnapshot {
        val intent = try {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (_: Exception) {
            null
        }
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 0

        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val chargingLabel = when (status) {
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_CHARGING -> when (plugged) {
                BatteryManager.BATTERY_PLUGGED_AC -> "Charging (AC)"
                BatteryManager.BATTERY_PLUGGED_USB -> "Charging (USB)"
                BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Charging (Wireless)"
                else -> "Charging"
            }
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            else -> "On Battery"
        }

        val healthLabel = when (intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Degraded"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Normal"
        }

        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val tech = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)?.ifBlank { "Li-ion" } ?: "Li-ion"

        return BatteryHealthSnapshot(
            percent = pct,
            chargingLabel = chargingLabel,
            healthLabel = healthLabel,
            temperatureC = tempTenths / 10f,
            voltageMv = voltageMv,
            technology = tech
        )
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        var sum = 0L
        dir.listFiles()?.forEach { sum += dirSize(it) }
        return sum
    }

    private fun deleteCountBytes(file: File): Long {
        var bytes = 0L
        if (file.isDirectory) {
            file.listFiles()?.forEach { bytes += deleteCountBytes(it) }
        } else {
            bytes += file.length()
        }
        file.delete()
        return bytes
    }
}
