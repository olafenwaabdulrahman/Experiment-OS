package com.example.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

/**
 * Handles user-initiated APK installation via REQUEST_INSTALL_PACKAGES and scoped FileProvider.
 * Android always displays the system installation confirmation prompt for security.
 */
object ApkInstallHelper {
    private const val INSTALL_DIR = "install_apks"
    private const val MAX_APK_BYTES = 180L * 1024L * 1024L

    fun canRequestInstalls(context: Context): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else true
    } catch (_: Exception) {
        false
    }

    fun openUnknownSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            } catch (_: Exception) {
                try {
                    context.startActivity(
                        Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                } catch (_: Exception) {
                }
            }
        }
    }

    fun installApkFromUri(context: Context, uri: Uri): Result<String> {
        if (!canRequestInstalls(context)) {
            openUnknownSourcesSettings(context)
            return Result.failure(
                IllegalStateException("Allow 'Install unknown apps' for Experiment OS, then tap Install APK again.")
            )
        }

        val dir = File(context.cacheDir, INSTALL_DIR).apply { if (!exists()) mkdirs() }
        // Clean older staged APKs (> 15 min)
        val now = System.currentTimeMillis()
        dir.listFiles()?.forEach { f ->
            if (f.isFile && now - f.lastModified() > 900_000L) {
                try { f.delete() } catch (_: Exception) {}
            }
        }

        val staged = File(dir, "install_${now}.apk")
        return try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return Result.failure(IllegalStateException("Could not read selected APK file."))
            var total = 0L
            stream.use { src ->
                staged.outputStream().use { dst ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = src.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > MAX_APK_BYTES) {
                            throw IllegalArgumentException("APK exceeds safe 180 MB staging limit.")
                        }
                        dst.write(buf, 0, n)
                    }
                }
            }
            if (total < 1024L) {
                staged.delete()
                return Result.failure(IllegalArgumentException("File is too small to be a valid APK."))
            }

            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                staged
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
            Result.success("Opened Android installer for selected APK.")
        } catch (e: Exception) {
            try { staged.delete() } catch (_: Exception) {}
            Result.failure(e)
        }
    }
}
