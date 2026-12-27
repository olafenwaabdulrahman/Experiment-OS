package com.example.core

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ZipStoreResult(
    val archiveFileName: String,
    val displayName: String,
    val originalBytes: Long,
    val compressedBytes: Long,
    val mimeCategory: String,
    val encrypted: Boolean
)

class ZipVaultManager(
    private val context: Context,
    private val crypto: CryptoVaultManager
) {
    companion object {
        private const val TAG = "ZipVaultManager"
        private const val VAULT_DIR = "zip_vault"
        private const val MAX_IMPORT_BYTES = 24L * 1024L * 1024L
    }

    val vaultDir: File
        get() = File(context.filesDir, VAULT_DIR).apply { if (!exists()) mkdirs() }

    fun storeBytesAsZip(
        displayName: String,
        rawBytes: ByteArray,
        mimeCategory: String,
        encrypt: Boolean
    ): Result<ZipStoreResult> {
        return try {
            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(64)
            val archiveId = "${UUID.randomUUID().toString().take(8)}_${safeName}.zip"
            val zipOutBytes = ByteArrayOutputStream()
            ZipOutputStream(zipOutBytes).use { zos ->
                zos.setLevel(Deflater.BEST_COMPRESSION)
                zos.putNextEntry(ZipEntry(safeName))
                zos.write(rawBytes)
                zos.closeEntry()
            }
            val zippedBytes = zipOutBytes.toByteArray()
            val (finalBytes, actuallyEncrypted) = if (encrypt) {
                crypto.tryEncryptBytes(zippedBytes)
            } else {
                zippedBytes to false
            }
            val targetFile = File(vaultDir, archiveId)
            targetFile.writeBytes(finalBytes)

            Result.success(
                ZipStoreResult(
                    archiveFileName = archiveId,
                    displayName = displayName,
                    originalBytes = rawBytes.size.toLong(),
                    compressedBytes = finalBytes.size.toLong(),
                    mimeCategory = mimeCategory,
                    encrypted = actuallyEncrypted
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed compressing $displayName into ZIP vault", e)
            Result.failure(e)
        }
    }

    fun importFromUri(uri: Uri, encrypt: Boolean): Result<ZipStoreResult> {
        return try {
            val resolver = context.contentResolver
            var displayName = "imported_media"
            var sizeHint = -1L
            resolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst()) {
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0) sizeHint = cursor.getLong(sizeIdx)
                }
            }
            if (sizeHint > MAX_IMPORT_BYTES) {
                return Result.failure(IllegalArgumentException("File exceeds 24 MB inline vault limit."))
            }
            val mime = resolver.getType(uri).orEmpty()
            val category = when {
                mime.startsWith("image/") -> "photo"
                mime.startsWith("video/") -> "video"
                mime.startsWith("audio/") -> "audio"
                mime.contains("pdf") || mime.startsWith("text/") -> "document"
                else -> "file"
            }
            val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return Result.failure(IllegalStateException("Unable to read selected file."))
            storeBytesAsZip(displayName, rawBytes, category, encrypt)
        } catch (e: Exception) {
            Log.e(TAG, "Failed importing URI into ZIP vault", e)
            Result.failure(e)
        }
    }

    fun decompressEntry(archiveFileName: String, encrypted: Boolean): Result<ByteArray> {
        return try {
            val file = File(vaultDir, archiveFileName)
            if (!file.exists()) {
                return Result.failure(IllegalStateException("Archive missing from local ZIP vault."))
            }
            val stored = file.readBytes()
            val zipBytes = if (encrypted) crypto.decryptBytes(stored) else stored
            val out = ByteArrayOutputStream()
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                val entry = zis.nextEntry ?: return Result.failure(IllegalStateException("ZIP archive is empty."))
                if (entry.name.contains("..")) {
                    return Result.failure(SecurityException("Unsafe ZIP entry path rejected."))
                }
                val buffer = ByteArray(8192)
                var totalRead = 0L
                while (true) {
                    val count = zis.read(buffer)
                    if (count <= 0) break
                    totalRead += count
                    if (totalRead > MAX_IMPORT_BYTES * 2) {
                        return Result.failure(IllegalStateException("ZIP expansion exceeded safe limit."))
                    }
                    out.write(buffer, 0, count)
                }
                zis.closeEntry()
            }
            Result.success(out.toByteArray())
        } catch (e: Exception) {
            Log.e(TAG, "Failed decompressing $archiveFileName", e)
            Result.failure(e)
        }
    }

    fun deleteArchive(archiveFileName: String): Boolean {
        val file = File(vaultDir, archiveFileName)
        return if (file.exists()) file.delete() else false
    }

    fun totalArchiveBytes(): Long {
        return vaultDir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    fun archiveCount(): Int = vaultDir.listFiles()?.size ?: 0
}
