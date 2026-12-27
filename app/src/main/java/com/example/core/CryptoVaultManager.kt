package com.example.core

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class CryptoVaultManager {
    companion object {
        private const val TAG = "CryptoVaultManager"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "experiment_os_vault_aes256_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val IV_PREFIX = "ENC:v1:"
    }

    private val random = SecureRandom()

    private fun getOrCreateKey(): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return existing

            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
            keyGen.init(spec)
            keyGen.generateKey()
        } catch (e: Exception) {
            Log.e(TAG, "Keystore unavailable", e)
            null
        }
    }

    fun isHardwareKeyReady(): Boolean = getOrCreateKey() != null

    fun tryEncryptBytes(plainBytes: ByteArray): Pair<ByteArray, Boolean> {
        val key = getOrCreateKey() ?: return plainBytes to false
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val cipherText = cipher.doFinal(plainBytes)
            // Format: [1 byte ivLen][iv][ciphertext+tag]
            val out = ByteArray(1 + iv.size + cipherText.size)
            out[0] = iv.size.toByte()
            System.arraycopy(iv, 0, out, 1, iv.size)
            System.arraycopy(cipherText, 0, out, 1 + iv.size, cipherText.size)
            out to true
        } catch (e: Exception) {
            Log.e(TAG, "Byte encryption failed", e)
            plainBytes to false
        }
    }

    fun encryptBytes(plainBytes: ByteArray): ByteArray = tryEncryptBytes(plainBytes).first

    fun decryptBytes(payload: ByteArray): ByteArray {
        if (payload.size < 14) return payload
        val key = getOrCreateKey() ?: return payload
        return try {
            val ivLen = payload[0].toInt() and 0xFF
            if (ivLen !in 12..16 || payload.size <= 1 + ivLen) return payload
            val iv = payload.copyOfRange(1, 1 + ivLen)
            val cipherText = payload.copyOfRange(1 + ivLen, payload.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(cipherText)
        } catch (e: Exception) {
            Log.e(TAG, "Byte decryption failed", e)
            payload
        }
    }

    fun encryptString(plainText: String): String {
        if (plainText.startsWith(IV_PREFIX)) return plainText
        val key = getOrCreateKey() ?: return plainText
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val cipherText = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + cipherText.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(cipherText, 0, combined, 1 + iv.size, cipherText.size)
            IV_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (e: Exception) {
            Log.e(TAG, "String encryption failed", e)
            plainText
        }
    }

    fun decryptString(storedText: String): String {
        if (!storedText.startsWith(IV_PREFIX)) return storedText
        val key = getOrCreateKey() ?: return storedText
        return try {
            val combined = Base64.decode(storedText.removePrefix(IV_PREFIX), Base64.NO_WRAP)
            val decrypted = decryptBytes(combined)
            String(decrypted, Charsets.UTF_8)
        } catch (e: Exception) {
            Log.e(TAG, "String decryption failed", e)
            storedText
        }
    }

    fun generateSaltHex(bytes: Int = 16): String {
        val buf = ByteArray(bytes)
        random.nextBytes(buf)
        return buf.joinToString("") { "%02x".format(it) }
    }

    fun hashPin(pin: String, saltHex: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest("$saltHex:$pin:experiment_os".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifyPin(pin: String, saltHex: String, expectedHashHex: String): Boolean {
        if (saltHex.isBlank() || expectedHashHex.isBlank()) return false
        val actual = hashPin(pin, saltHex)
        return MessageDigest.isEqual(
            actual.toByteArray(Charsets.UTF_8),
            expectedHashHex.toByteArray(Charsets.UTF_8)
        )
    }

    fun keyFingerprint(): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest("$KEY_ALIAS:${isHardwareKeyReady()}".toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString(":") { "%02X".format(it) }
    }

    fun deleteMasterKey(): Boolean {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS)
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete master Keystore key", e)
            false
        }
    }
}
