package com.example.core

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.util.LruCache
import java.io.File

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val activityName: String = ""
)

data class ApkMetadata(
    val label: String,
    val packageName: String,
    val versionName: String,
    val sizeBytes: Long
)

object InstalledAppsHelper {
    private val iconCache = object : LruCache<String, Bitmap>(96) {}

    fun listLaunchableApps(context: Context): List<InstalledAppInfo> {
        return try {
            val pm = context.packageManager
            val queryIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    queryIntent,
                    PackageManager.ResolveInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(queryIntent, 0)
            }
            resolved
                .mapNotNull { info ->
                    val ai = info.activityInfo ?: return@mapNotNull null
                    val pkg = ai.packageName ?: return@mapNotNull null
                    if (pkg == context.packageName) return@mapNotNull null
                    val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
                    InstalledAppInfo(
                        packageName = pkg,
                        label = label,
                        activityName = ai.name.orEmpty()
                    )
                }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun loadAppIconBitmap(context: Context, packageName: String, sizePx: Int = 128): Bitmap? {
        iconCache.get(packageName)?.let { return it }
        return try {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            val bmp = drawableToBitmap(drawable, sizePx)
            iconCache.put(packageName, bmp)
            bmp
        } catch (_: Exception) {
            null
        }
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap
        }
        val w = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth.coerceAtMost(sizePx) else sizePx
        val h = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight.coerceAtMost(sizePx) else sizePx
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    fun launchApp(
        context: Context,
        packageName: String,
        activityName: String = "",
        showFloatingBackBar: Boolean = false,
        chromeConfig: ExternalChromeConfig = ExternalChromeConfig(appLabel = packageName.substringAfterLast('.'))
    ): Boolean {
        val pm = context.packageManager
        val intent = if (activityName.isNotBlank()) {
            Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = ComponentName(packageName, activityName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
        } else {
            pm.getLaunchIntentForPackage(packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
        }

        val launched = try {
            if (intent != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            try {
                val fallback = pm.getLaunchIntentForPackage(packageName)
                if (fallback != null) {
                    fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(fallback)
                    true
                } else false
            } catch (_: Exception) {
                false
            }
        }

        if (launched && showFloatingBackBar) {
            ExperimentOsBackBarService.show(
                context = context,
                config = chromeConfig.copy(
                    appLabel = chromeConfig.appLabel.ifBlank { packageName.substringAfterLast('.') }
                )
            )
        }
        return launched
    }

    /**
     * Safely inspects a user-picked APK's metadata and immediately removes its temporary probe copy.
     */
    fun inspectApkMetadata(context: Context, uri: Uri): Result<ApkMetadata> {
        val tempFile = File(context.cacheDir, "apk_probe_${System.currentTimeMillis()}.apk")
        return try {
            val input = context.contentResolver.openInputStream(uri)
                ?: return Result.failure(IllegalStateException("Could not read selected file."))
            input.use { src -> tempFile.outputStream().use { dst -> src.copyTo(dst) } }
            val pm = context.packageManager
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(tempFile.absolutePath, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(tempFile.absolutePath, 0)
            } ?: return Result.failure(IllegalStateException("File is not a valid Android APK package."))

            val appInfo = pkgInfo.applicationInfo
            val label = if (appInfo != null) {
                appInfo.sourceDir = tempFile.absolutePath
                appInfo.publicSourceDir = tempFile.absolutePath
                pm.getApplicationLabel(appInfo).toString()
            } else pkgInfo.packageName

            Result.success(
                ApkMetadata(
                    label = label.ifBlank { pkgInfo.packageName },
                    packageName = pkgInfo.packageName,
                    versionName = pkgInfo.versionName ?: "1.0",
                    sizeBytes = tempFile.length()
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            try { tempFile.delete() } catch (_: Exception) {}
        }
    }
}
