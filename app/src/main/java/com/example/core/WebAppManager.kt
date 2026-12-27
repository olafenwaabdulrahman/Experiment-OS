package com.example.core

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * Installs user-selected Web Apps (.zip containing index.html, CSS, JS, and framework assets)
 * safely inside app-private storage with strict zip-slip protection and size caps.
 */
object WebAppManager {
    private const val WEB_APPS_DIR = "web_apps"
    private const val MAX_EXTRACTED_BYTES = 48L * 1024L * 1024L
    private const val MAX_FILES = 1500

    fun getAppDir(context: Context, webAppId: String): File =
        File(File(context.filesDir, WEB_APPS_DIR), webAppId)

    fun installFromZipUri(context: Context, uri: Uri): Result<InstalledWebApp> {
        val resolver = context.contentResolver
        var rawTitle = "Web App"
        resolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (c.moveToFirst() && idx >= 0) {
                rawTitle = c.getString(idx)?.substringBeforeLast('.')?.trim().orEmpty().ifBlank { rawTitle }
            }
        }

        val appId = "web_${UUID.randomUUID().toString().take(8)}"
        val targetRoot = getAppDir(context, appId).apply { mkdirs() }
        val canonicalRoot = targetRoot.canonicalPath

        return try {
            val input = resolver.openInputStream(uri)
                ?: return Result.failure(IllegalStateException("Unable to read selected ZIP archive."))

            var totalBytes = 0L
            var fileCount = 0
            val discoveredEntries = mutableListOf<String>()

            input.use { stream ->
                ZipInputStream(stream).use { zis ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        val normalizedName = entry.name.replace('\\', '/').trimStart('/')
                        if (normalizedName.isBlank() || normalizedName.startsWith("__MACOSX/")) {
                            zis.closeEntry()
                            continue
                        }
                        if (normalizedName.contains("..")) {
                            throw SecurityException("Rejected unsafe ZIP entry path: $normalizedName")
                        }

                        val outFile = File(targetRoot, normalizedName)
                        if (!outFile.canonicalPath.startsWith("$canonicalRoot${File.separator}") &&
                            outFile.canonicalPath != canonicalRoot
                        ) {
                            throw SecurityException("Rejected ZIP path escaping app sandbox.")
                        }

                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            fileCount++
                            if (fileCount > MAX_FILES) {
                                throw IllegalStateException("ZIP contains too many files (limit $MAX_FILES).")
                            }
                            outFile.parentFile?.mkdirs()
                            outFile.outputStream().use { fos ->
                                while (true) {
                                    val count = zis.read(buffer)
                                    if (count <= 0) break
                                    totalBytes += count
                                    if (totalBytes > MAX_EXTRACTED_BYTES) {
                                        throw IllegalStateException("Extracted web app exceeds 48 MB limit.")
                                    }
                                    fos.write(buffer, 0, count)
                                }
                            }
                            discoveredEntries.add(normalizedName)
                        }
                        zis.closeEntry()
                    }
                }
            }

            // Locate index.html at root OR inside a single top-level wrapper directory (common in Vite/React/ZIP exports)
            val entryPath = discoveredEntries
                .filter { it.lowercase(Locale.US).endsWith("index.html") }
                .minByOrNull { it.count { ch -> ch == '/' } }
                ?: run {
                    targetRoot.deleteRecursively()
                    return Result.failure(
                        IllegalArgumentException("No index.html found in this ZIP archive. Include index.html at the root or top folder.")
                    )
                }

            val baseDir = entryPath.substringBeforeLast('/', missingDelimiterValue = "")
            val hasCss = discoveredEntries.any { it.lowercase(Locale.US).endsWith(".css") }
            val hasJs = discoveredEntries.any {
                val l = it.lowercase(Locale.US)
                l.endsWith(".js") || l.endsWith(".mjs")
            }

            val summary = buildList {
                if (hasCss) add("CSS")
                if (hasJs) add("JS")
                add("$fileCount files")
            }.joinToString(" • ")

            // Derive human-friendly title from <title> tag if present
            val detectedTitle = try {
                val htmlSnippet = File(targetRoot, entryPath).readText(Charsets.UTF_8).take(4096)
                Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                    .find(htmlSnippet)?.groupValues?.getOrNull(1)?.trim()
                    ?.takeIf { it.isNotBlank() && it.length <= 42 }
            } catch (_: Exception) {
                null
            } ?: rawTitle.replace('_', ' ').replace('-', ' ')

            Result.success(
                InstalledWebApp(
                    id = appId,
                    name = detectedTitle,
                    entryRelativePath = entryPath,
                    baseDirRelative = baseDir,
                    sizeBytes = totalBytes,
                    fileCount = fileCount,
                    techBadge = summary,
                    installedAtMs = System.currentTimeMillis()
                )
            )
        } catch (e: Exception) {
            try { targetRoot.deleteRecursively() } catch (_: Exception) {}
            Result.failure(e)
        }
    }

    fun deleteWebApp(context: Context, webAppId: String): Boolean {
        return try {
            getAppDir(context, webAppId).deleteRecursively()
        } catch (_: Exception) {
            false
        }
    }

    fun mimeTypeForPath(path: String): String {
        val ext = path.substringAfterLast('.', "").lowercase(Locale.US)
        return when (ext) {
            "html", "htm" -> "text/html"
            "css" -> "text/css"
            "js", "mjs" -> "application/javascript"
            "json", "map" -> "application/json"
            "svg" -> "image/svg+xml"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "ico" -> "image/x-icon"
            "woff" -> "font/woff"
            "woff2" -> "font/woff2"
            "ttf" -> "font/ttf"
            "otf" -> "font/otf"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "m4a" -> "audio/mp4"
            "mp4", "webm" -> "video/$ext"
            "wasm" -> "application/wasm"
            "txt", "md" -> "text/plain"
            else -> "application/octet-stream"
        }
    }
}
