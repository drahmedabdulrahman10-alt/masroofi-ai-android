package com.example.data.preferences

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore AES-GCM encryption for storing user-supplied API keys locally.
 * - Never writes unencrypted/Base64 fallback keys to disk in production.
 * - Caches resolved keys in volatile memory to avoid synchronous Binder IPC on UI threads.
 * - Excludes keys from cloud backup & device transfer via XML backup rules.
 */
class SecureKeyStorage(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)

    private val memoryCache = ConcurrentHashMap<String, String>()
    private val volatileTestStore = ConcurrentHashMap<String, String>()

    fun saveApiKey(providerKeyId: String, rawApiKey: String): Boolean {
        val trimmed = rawApiKey.trim()
        if (trimmed.isEmpty()) {
            removeApiKey(providerKeyId)
            return true
        }
        val encryptedPayload = encryptWithKeystore(trimmed)
        if (encryptedPayload != null) {
            prefs.edit { putString(providerKeyId, encryptedPayload) }
            memoryCache[providerKeyId] = trimmed
            return true
        }
        if (isUnitTestEnvironment()) {
            // Volatile RAM-only storage strictly for headless JVM/Robolectric tests; never persisted to disk
            volatileTestStore[providerKeyId] = trimmed
            memoryCache[providerKeyId] = trimmed
            return true
        }
        return false
    }

    fun getApiKey(providerKeyId: String): String {
        memoryCache[providerKeyId]?.let { return it }

        if (isUnitTestEnvironment()) {
            volatileTestStore[providerKeyId]?.let {
                memoryCache[providerKeyId] = it
                return it
            }
        }

        val stored = prefs.getString(providerKeyId, null) ?: return ""
        if (!stored.startsWith("GCM:")) {
            // Purge any legacy or unrecognized non-GCM entry from disk
            prefs.edit { remove(providerKeyId) }
            return ""
        }

        val decrypted = decryptWithKeystore(stored)
        return if (decrypted != null) {
            memoryCache[providerKeyId] = decrypted
            decrypted
        } else {
            // Key invalidated or restored across different hardware; remove unreadable ciphertext cleanly
            prefs.edit { remove(providerKeyId) }
            ""
        }
    }

    fun removeApiKey(providerKeyId: String) {
        memoryCache.remove(providerKeyId)
        volatileTestStore.remove(providerKeyId)
        prefs.edit { remove(providerKeyId) }
    }

    fun maskApiKey(rawKey: String): String {
        val clean = rawKey.trim()
        if (clean.isEmpty()) return "غير مُعد"
        if (clean.length <= 8) return "••••••••"
        return clean.take(4) + "••••••••" + clean.takeLast(4)
    }

    private fun isUnitTestEnvironment(): Boolean {
        return Build.FINGERPRINT == null || Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
    }

    private fun getOrCreateSecretKey(): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
            if (existing != null) {
                return existing.secretKey
            }
            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                ANDROID_KEYSTORE
            )
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        } catch (_: Exception) {
            null
        }
    }

    private fun encryptWithKeystore(plainText: String): String? {
        return try {
            val secretKey = getOrCreateSecretKey() ?: return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val cipherB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
            "GCM:$ivB64:$cipherB64"
        } catch (_: Exception) {
            null
        }
    }

    private fun decryptWithKeystore(payload: String): String? {
        if (!payload.startsWith("GCM:")) return null
        val parts = payload.split(":")
        if (parts.size != 3) return null
        return try {
            val secretKey = getOrCreateSecretKey() ?: return null
            val iv = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[2], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(128, iv)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)
            val plainBytes = cipher.doFinal(cipherBytes)
            String(plainBytes, StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "masroofi_api_credentials_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREFS_FILE = "masroofi_secure_keys"

        const val KEY_GEMINI_API = "gemini_api_key"
        const val KEY_OPENROUTER_API = "openrouter_api_key"
    }
}
