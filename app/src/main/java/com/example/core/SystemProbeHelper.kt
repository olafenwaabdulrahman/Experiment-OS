package com.example.core

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.view.Display
import android.view.Surface
import java.io.File

data class DeviceTelemetry(
    val usedRamMb: Long,
    val maxRamMb: Long,
    val freeStorageGb: Double,
    val totalStorageGb: Double,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val arch: String,
    val androidVersion: String,
    val deviceModel: String,
    val termuxInstalled: Boolean,
    val suBinaryDetected: Boolean,
    val isDefaultHomeLauncher: Boolean,
    val rotationDegrees: Int
)

data class ShellRecipe(
    val title: String,
    val description: String,
    val command: String
)

object SystemProbeHelper {
    private const val TERMUX_PACKAGE = "com.termux"

    fun gatherTelemetry(context: Context): DeviceTelemetry {
        val rt = Runtime.getRuntime()
        val usedRamMb = ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).coerceAtLeast(1L)
        val maxRamMb = (rt.maxMemory() / (1024L * 1024L)).coerceAtLeast(usedRamMb)

        val stat = StatFs(Environment.getDataDirectory().path)
        val freeStorageGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
        val totalStorageGb = stat.totalBytes / (1024.0 * 1024.0 * 1024.0)

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else 82
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val termuxInstalled = isPackageInstalled(context, TERMUX_PACKAGE)
        val suDetected = listOf(
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/su/bin/su",
            "/data/local/su"
        ).any { File(it).exists() }

        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolvedHome = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.resolveActivity(homeIntent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        val isDefaultHome = resolvedHome?.activityInfo?.packageName == context.packageName

        val displayManager = context.getSystemService(DisplayManager::class.java)
        val rotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        val rotDeg = when (rotation) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }

        val arch = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"

        return DeviceTelemetry(
            usedRamMb = usedRamMb,
            maxRamMb = maxRamMb,
            freeStorageGb = freeStorageGb,
            totalStorageGb = totalStorageGb,
            batteryPercent = batteryPct,
            isCharging = isCharging,
            arch = arch,
            androidVersion = "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            termuxInstalled = termuxInstalled,
            suBinaryDetected = suDetected,
            isDefaultHomeLauncher = isDefaultHome,
            rotationDegrees = rotDeg
        )
    }

    fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openTermux(context: Context): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(TERMUX_PACKAGE) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openHomeLauncherSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_HOME_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
            }
        }
    }

    fun dialPhone(context: Context, phone: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun sendSms(context: Context, phone: String, body: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")).apply {
                putExtra("sms_body", body)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun shellRecipes(packageName: String): List<ShellRecipe> = listOf(
        ShellRecipe(
            title = "Set Default Home Launcher (ADB / Root)",
            description = "Assigns Experiment OS as the default home screen activity on Android 13+.",
            command = "cmd package set-home-activity $packageName/com.example.MainActivity"
        ),
        ShellRecipe(
            title = "System-Wide Immersive Bars (Root / ADB)",
            description = "Suppresses Android status and navigation bars across apps on rooted/ADB devices.",
            command = "settings put global policy_control immersive.full=*"
        ),
        ShellRecipe(
            title = "Verify Root & ARM64 Environment (Termux)",
            description = "Checks superuser status, kernel version, and architecture on rooted tablets.",
            command = "su -c 'id && uname -a && getprop ro.product.cpu.abi'"
        ),
        ShellRecipe(
            title = "Install Termux Packages",
            description = "Updates Termux environment with standard CLI utilities.",
            command = "pkg update && pkg upgrade -y && pkg install coreutils zip unzip curl nano -y"
        ),
        ShellRecipe(
            title = "Inspect Memory & Active Processes",
            description = "Reads live Android memory breakdown without modifying system partitions.",
            command = "dumpsys meminfo $packageName"
        ),
        ShellRecipe(
            title = "List User-Installed Apps",
            description = "Lists third-party packages safely from ADB or Termux with root.",
            command = "pm list packages -3"
        )
    )
}
