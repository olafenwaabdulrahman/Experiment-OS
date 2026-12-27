package com.example.core

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.provider.Settings

data class DeviceCapabilityProfile(
    val isTablet: Boolean = false,
    val isLandscape: Boolean = false,
    val smallestWidthDp: Int = 360,
    val hasCamera: Boolean = true,
    val hasMicrophone: Boolean = true,
    val isLowRamDevice: Boolean = false,
    val canDrawOverlays: Boolean = false,
    val canInstallPackages: Boolean = false,
    val accessibilityEnabled: Boolean = false,
    val imeEnabled: Boolean = false,
    val imeSelected: Boolean = false,
    val formFactorLabel: String = "Phone"
)

/**
 * Probes device hardware and OS capabilities safely so Experiment OS adapts cleanly
 * across phones, foldables, ARM64 tablets, and low-RAM devices without throwing errors.
 */
object DeviceCapabilities {
    fun probe(context: Context): DeviceCapabilityProfile {
        val cfg = context.resources.configuration
        val sw = cfg.smallestScreenWidthDp
        val isTablet = sw >= 600
        val isLandscape = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE
        val pm = context.packageManager

        val hasCamera = try {
            pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
        } catch (_: Exception) {
            false
        }
        val hasMic = try {
            pm.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
        } catch (_: Exception) {
            false
        }
        val isLowRam = try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            am?.isLowRamDevice == true
        } catch (_: Exception) {
            false
        }
        val canOverlay = try {
            Settings.canDrawOverlays(context)
        } catch (_: Exception) {
            false
        }
        val canInstall = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                pm.canRequestPackageInstalls()
            } else true
        } catch (_: Exception) {
            false
        }

        val formFactor = when {
            sw >= 840 -> "Large Tablet (${sw}dp)"
            sw >= 600 -> "Tablet (${sw}dp)"
            else -> "Phone (${sw}dp)"
        } + if (isLandscape) " • Landscape" else " • Portrait"

        return DeviceCapabilityProfile(
            isTablet = isTablet,
            isLandscape = isLandscape,
            smallestWidthDp = sw,
            hasCamera = hasCamera,
            hasMicrophone = hasMic,
            isLowRamDevice = isLowRam,
            canDrawOverlays = canOverlay,
            canInstallPackages = canInstall,
            accessibilityEnabled = ExperimentOsAccessibilityService.connected.value,
            imeEnabled = ExperimentOsImeService.isImeEnabled(context),
            imeSelected = ExperimentOsImeService.isImeSelected(context),
            formFactorLabel = formFactor
        )
    }
}
