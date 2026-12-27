package com.example.core

import android.content.Context
import android.util.Base64
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

data class DeltaPatchResult(
    val versionCode: Int,
    val versionName: String,
    val filesExtracted: Int,
    val docsUpdated: Boolean,
    val blocklistUpdated: Boolean,
    val summary: String
)

/**
 * Safely applies incremental delta updates to Experiment OS one version at a time
 * (oldest -> newest). Supports chunked Base64 ZIP archives (> 1 MB split across Firestore
 * subcollection documents), SHA-256 checksum verification, Zip-Slip path traversal guards,
 * atomic rollback on failure, and automatic cleanup of staging archives.
 *
 * Security note: Android prohibits dynamic execution of downloaded native .dex/.so binaries.
 * Delta ZIP patches safely deliver updated docs, Ria knowledge, tracker blocklists, feature
 * flags, and release metadata inside app-private storage.
 */
object DeltaUpdateManager {
    private const val PATCH_ROOT = "os_patches"
    private const val ACTIVE_DOCS_FILE = "latest_docs.md"
    private const val ACTIVE_BLOCKLIST_FILE = "extra_blocklist.txt"
    private const val MAX_ENTRY_BYTES = 16L * 1024L * 1024L
    private const val MAX_TOTAL_BYTES = 48L * 1024L * 1024L
    private const val MAX_ENTRIES = 250

    private val BLOCKED_EXTENSIONS = setOf("dex", "apk", "so", "jar", "odex", "vdex", "oat", "sh")

    fun patchesRoot(context: Context): File =
        File(context.filesDir, PATCH_ROOT).apply { if (!exists()) mkdirs() }

    fun activeDocsFile(context: Context): File =
        File(patchesRoot(context), ACTIVE_DOCS_FILE)

    fun activeBlocklistFile(context: Context): File =
        File(patchesRoot(context), ACTIVE_BLOCKLIST_FILE)

    /**
     * Applies one update package strictly into its versioned sandbox folder.
     * If chunked ZIP data is present, reassembles, verifies SHA-256, extracts safely,
     * merges allowed delta files (docs.md, blocklist.txt, patch_manifest.json), and
     * deletes temporary archives. Rolls back version dir cleanly on any failure.
     */
    fun applySingleDeltaPatch(
        context: Context,
        update: OsUpdateInfo,
        chunks: List<FirestoreOsUpdateChunk>
    ): Result<DeltaPatchResult> {
        val root = patchesRoot(context)
        val stageZip = File(context.cacheDir, "update_patch_${update.versionCode}.zip")
        val tempDir = File(root, "staging_v${update.versionCode}")
        val finalDir = File(root, "v${update.versionCode}")

        return try {
            if (tempDir.exists()) tempDir.deleteRecursively()
            tempDir.mkdirs()

            var extractedCount = 0
            var docsUpdated = false
            var blocklistUpdated = false

            if (update.chunkCount > 0) {
                val ordered = chunks.sortedBy { it.index }
                require(ordered.size == update.chunkCount) {
                    "Incomplete delta archive for ${update.versionName} (${ordered.size}/${update.chunkCount} chunks)."
                }

                // Reassemble Base64 chunks into temp ZIP file
                BufferedOutputStream(FileOutputStream(stageZip)).use { out ->
                    var totalZipBytes = 0L
                    ordered.forEachIndexed { idx, chunk ->
                        require(chunk.index.toInt() == idx) {
                            "Delta chunk ordering mismatch at index $idx."
                        }
                        val decoded = Base64.decode(chunk.dataBase64.trim(), Base64.DEFAULT)
                        totalZipBytes += decoded.size
                        require(totalZipBytes <= MAX_TOTAL_BYTES) {
                            "Delta archive exceeds safety size limit."
                        }
                        out.write(decoded)
                    }
                }

                // Verify integrity checksum when provided by release metadata
                if (update.sha256.isNotBlank()) {
                    val actualHash = sha256Hex(stageZip)
                    require(actualHash.equals(update.sha256.trim(), ignoreCase = true)) {
                        "Checksum mismatch for ${update.versionName} — update aborted safely."
                    }
                }

                // Safely extract ZIP entries with Zip-Slip & executable extension guards
                val canonicalTemp = tempDir.canonicalPath + File.separator
                var totalUncompressed = 0L
                ZipInputStream(BufferedInputStream(FileInputStream(stageZip))).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        extractedCount++
                        require(extractedCount <= MAX_ENTRIES) { "Too many files in delta patch." }

                        val rawName = entry.name.replace('\\', '/')
                        val target = File(tempDir, rawName)
                        require(target.canonicalPath.startsWith(canonicalTemp) || target.canonicalPath == tempDir.canonicalPath) {
                            "Blocked unsafe path inside delta patch."
                        }

                        if (entry.isDirectory) {
                            target.mkdirs()
                        } else {
                            val ext = target.extension.lowercase()
                            require(ext !in BLOCKED_EXTENSIONS) {
                                "Executable file type .$ext is not allowed in delta patches."
                            }
                            target.parentFile?.mkdirs()
                            var entryBytes = 0L
                            val buf = ByteArray(8192)
                            FileOutputStream(target).use { fos ->
                                while (true) {
                                    val read = zis.read(buf)
                                    if (read <= 0) break
                                    entryBytes += read
                                    totalUncompressed += read
                                    require(entryBytes <= MAX_ENTRY_BYTES && totalUncompressed <= MAX_TOTAL_BYTES) {
                                        "Extracted delta patch exceeds safety size limit."
                                    }
                                    fos.write(buf, 0, read)
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }

                // Promote safe recognized delta payloads into active OS locations
                val docsCandidate = File(tempDir, "docs.md").takeIf { it.isFile }
                    ?: File(tempDir, "experiment_os_docs.md").takeIf { it.isFile }
                if (docsCandidate != null) {
                    docsCandidate.copyTo(activeDocsFile(context), overwrite = true)
                    docsUpdated = true
                }

                val blocklistCandidate = File(tempDir, "blocklist.txt").takeIf { it.isFile }
                if (blocklistCandidate != null) {
                    blocklistCandidate.copyTo(activeBlocklistFile(context), overwrite = true)
                    blocklistUpdated = true
                }
            }

            // Record patch manifest metadata even for lightweight metadata-only delta updates
            val manifestJson = JSONObject().apply {
                put("versionCode", update.versionCode)
                put("versionName", update.versionName)
                put("channel", update.channel)
                put("changelog", update.changelog)
                put("baseVersionCode", update.baseVersionCode)
                put("isDelta", update.isDelta)
                put("filesExtracted", extractedCount)
                put("docsUpdated", docsUpdated)
                put("blocklistUpdated", blocklistUpdated)
                put("appliedAtMs", System.currentTimeMillis())
            }
            File(tempDir, "applied_manifest.json").writeText(manifestJson.toString(2))

            // Atomically swap staged patch dir into finalDir
            if (finalDir.exists()) finalDir.deleteRecursively()
            if (!tempDir.renameTo(finalDir)) {
                tempDir.copyRecursively(finalDir, overwrite = true)
                tempDir.deleteRecursively()
            }

            // Also append release changelog note to active docs if no full docs.md replaced it
            if (!docsUpdated && update.changelog.isNotBlank()) {
                val baseDocs = RiaDocsKnowledge.loadFullDocs(context)
                val marker = "## Applied Patch ${update.versionName} (v${update.versionCode})"
                if (!baseDocs.contains(marker)) {
                    val updated = "$baseDocs\n\n$marker\n${update.changelog.trim()}\n"
                    activeDocsFile(context).writeText(updated)
                    docsUpdated = true
                }
            }

            val summary = buildString {
                append("Applied ${update.versionName}")
                if (extractedCount > 0) append(" ($extractedCount file(s))")
                if (docsUpdated) append(" • Ria docs updated")
                if (blocklistUpdated) append(" • blocklist updated")
            }

            Result.success(
                DeltaPatchResult(
                    versionCode = update.versionCode,
                    versionName = update.versionName,
                    filesExtracted = extractedCount,
                    docsUpdated = docsUpdated,
                    blocklistUpdated = blocklistUpdated,
                    summary = summary
                )
            )
        } catch (e: Exception) {
            tempDir.deleteRecursively()
            Result.failure(e)
        } finally {
            if (stageZip.exists()) stageZip.delete()
        }
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(8192)
            while (true) {
                val read = fis.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
