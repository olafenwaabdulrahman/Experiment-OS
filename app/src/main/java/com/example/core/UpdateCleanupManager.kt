package com.example.core

import android.content.Context
import java.io.File

data class CleanupReport(
    val filesRemoved: Int = 0,
    val bytesReclaimed: Long = 0L,
    val summary: String = "Storage is clean.",
    val ranAtMs: Long = 0L
)

/**
 * Handles version-safe update hygiene: cleans orphaned temp files, stale update caches,
 * and unreferenced ZIP vault archives without touching any active user files.
 */
object UpdateCleanupManager {
    const val CURRENT_VERSION_CODE = 200
    const val CURRENT_VERSION_NAME = "Experiment OS 2.0.0"

    fun runStaleCleanup(
        context: Context,
        activeVaultArchiveNames: Set<String>
    ): CleanupReport {
        var removed = 0
        var reclaimed = 0L

        val now = System.currentTimeMillis()

        // 1. Clean obsolete temp/update/old files in filesDir root
        context.filesDir.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            val name = file.name.lowercase()
            val ageMs = now - file.lastModified()
            val isStale = (name.endsWith(".tmp") && ageMs > 60_000L) ||
                name.endsWith(".bak") ||
                name.endsWith(".old") ||
                name.endsWith(".apk") ||
                name.startsWith("update_staging_")
            if (isStale) {
                val len = file.length()
                if (file.delete()) {
                    removed++
                    reclaimed += len
                }
            }
        }

        // 2. Clean orphaned archives in zip_vault/ not tracked by the active manifest
        val vaultDir = File(context.filesDir, "zip_vault")
        if (vaultDir.exists() && vaultDir.isDirectory) {
            vaultDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name !in activeVaultArchiveNames) {
                    val len = file.length()
                    if (file.delete()) {
                        removed++
                        reclaimed += len
                    }
                }
            }
        }

        // 3. Clean stale temporary probes & old caches in cacheDir
        context.cacheDir.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            val name = file.name.lowercase()
            val ageMs = now - file.lastModified()
            val isScratch = (ageMs > 60_000L) && (
                name.startsWith("apk_probe_") ||
                name.startsWith("camera_tmp_") ||
                name.startsWith("update_tmp_") ||
                name.startsWith("update_patch_") ||
                name.endsWith(".tmp")
            )
            if (isScratch) {
                val len = file.length()
                if (file.delete()) {
                    removed++
                    reclaimed += len
                }
            }
        }

        val summary = if (removed == 0) {
            "Verified storage clean — zero outdated files found."
        } else {
            val kb = (reclaimed / 1024L).coerceAtLeast(1L)
            "Removed $removed outdated file(s) and reclaimed ~$kb KB."
        }

        return CleanupReport(
            filesRemoved = removed,
            bytesReclaimed = reclaimed,
            summary = summary,
            ranAtMs = now
        )
    }
}
