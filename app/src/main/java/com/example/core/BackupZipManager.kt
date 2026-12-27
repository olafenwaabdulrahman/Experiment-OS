package com.example.core

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class BackupExportResult(
    val bytesWritten: Long,
    val itemCount: Int
)

/**
 * Exports and imports portable Experiment OS backups as a single passphrase-encrypted
 * `.eosbak.zip` archive using PBKDF2-HMAC-SHA256 + AES-256-GCM authenticated encryption.
 * Works 100% offline with Android's zero-permission SAF document pickers.
 */
object BackupZipManager {
    private const val ENTRY_META = "manifest.json"
    private const val ENTRY_PAYLOAD = "payload.enc"
    private const val ITERATIONS = 60_000
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val TAG_BITS = 128
    private const val MAX_BACKUP_BYTES = 32L * 1024L * 1024L

    private val random = SecureRandom()

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val keyBytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    fun exportEncryptedZip(
        context: Context,
        destUri: Uri,
        payloadJson: String,
        passphrase: String,
        itemCount: Int
    ): Result<BackupExportResult> {
        if (passphrase.length < 6) {
            return Result.failure(IllegalArgumentException("Use a backup passphrase of at least 6 characters."))
        }
        return try {
            val salt = ByteArray(SALT_LEN).also { random.nextBytes(it) }
            val iv = ByteArray(IV_LEN).also { random.nextBytes(it) }
            val key = deriveKey(passphrase, salt)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            val encryptedPayload = cipher.doFinal(payloadJson.toByteArray(Charsets.UTF_8))

            // Format: [saltLen][salt][ivLen][iv][ciphertext+tag]
            val blob = ByteArrayOutputStream().use { out ->
                out.write(salt.size)
                out.write(salt)
                out.write(iv.size)
                out.write(iv)
                out.write(encryptedPayload)
                out.toByteArray()
            }

            val manifest = JSONObject().apply {
                put("format", "experiment_os_backup")
                put("schema", 2)
                put("versionName", UpdateCleanupManager.CURRENT_VERSION_NAME)
                put("createdAtMs", System.currentTimeMillis())
                put("itemCount", itemCount)
                put("kdf", "PBKDF2WithHmacSHA256")
                put("cipher", "AES-256-GCM")
            }.toString().toByteArray(Charsets.UTF_8)

            var written = 0L
            val os = context.contentResolver.openOutputStream(destUri)
                ?: return Result.failure(IllegalStateException("Could not open destination file for writing."))

            val zipBytes = ByteArrayOutputStream().use { bos ->
                ZipOutputStream(bos).use { zos ->
                    zos.setLevel(Deflater.BEST_COMPRESSION)
                    zos.putNextEntry(ZipEntry(ENTRY_META))
                    zos.write(manifest)
                    zos.closeEntry()

                    zos.putNextEntry(ZipEntry(ENTRY_PAYLOAD))
                    zos.write(blob)
                    zos.closeEntry()
                }
                bos.toByteArray()
            }
            os.use { it.write(zipBytes) }
            written = zipBytes.size.toLong()
            Result.success(BackupExportResult(bytesWritten = written, itemCount = itemCount))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun importEncryptedZip(
        context: Context,
        sourceUri: Uri,
        passphrase: String
    ): Result<String> {
        if (passphrase.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter the backup passphrase to unlock this archive."))
        }
        return try {
            val input = context.contentResolver.openInputStream(sourceUri)
                ?: return Result.failure(IllegalStateException("Could not open selected backup file."))
            val rawZip = input.use { src ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0L
                while (true) {
                    val read = src.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_BACKUP_BYTES) {
                        return Result.failure(IllegalArgumentException("Backup file exceeds safe 32 MB import limit."))
                    }
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            }

            var payloadBlob: ByteArray? = null
            ZipInputStream(ByteArrayInputStream(rawZip)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name == ENTRY_PAYLOAD) {
                        payloadBlob = zis.readBytes()
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val blob = payloadBlob
                ?: return Result.failure(IllegalArgumentException("Selected file is not a valid Experiment OS encrypted backup (.zip)."))

            if (blob.size < 2 + SALT_LEN + IV_LEN + 16) {
                return Result.failure(IllegalArgumentException("Backup payload is corrupted or truncated."))
            }

            var idx = 0
            val saltLen = blob[idx++].toInt() and 0xFF
            if (saltLen !in 8..64 || idx + saltLen >= blob.size) {
                return Result.failure(IllegalArgumentException("Invalid backup header."))
            }
            val salt = blob.copyOfRange(idx, idx + saltLen)
            idx += saltLen

            val ivLen = blob[idx++].toInt() and 0xFF
            if (ivLen !in 12..16 || idx + ivLen >= blob.size) {
                return Result.failure(IllegalArgumentException("Invalid encryption nonce header."))
            }
            val iv = blob.copyOfRange(idx, idx + ivLen)
            idx += ivLen

            val cipherText = blob.copyOfRange(idx, blob.size)
            val key = deriveKey(passphrase, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            val plainJson = String(cipher.doFinal(cipherText), Charsets.UTF_8)
            Result.success(plainJson)
        } catch (_: javax.crypto.AEADBadTagException) {
            Result.failure(IllegalArgumentException("Wrong passphrase or modified backup archive."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
