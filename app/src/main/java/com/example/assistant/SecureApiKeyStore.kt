package com.example.assistant

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Local encrypted storage for the user's optional Gemini API key.
 * Uses Android Keystore AES-256-GCM encryption stored in MODE_PRIVATE SharedPreferences
 * (excluded from cloud backup & device transfer). Never logs or hardcodes credentials.
 */
object SecureApiKeyStore {

    private const val PREFS_NAME = "kinegraph_secure_prefs"
    private const val KEY_API_CIPHERTEXT = "gemini_api_key_enc"
    private const val KEY_API_LAST4 = "gemini_api_key_last4"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "kinegraph_gemini_aes_gcm_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    fun hasKey(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return !prefs.getString(KEY_API_CIPHERTEXT, null).isNullOrBlank()
    }

    fun getMaskedKey(context: Context): String? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_API_CIPHERTEXT, null).isNullOrBlank()) return null
        val last4 = prefs.getString(KEY_API_LAST4, null).orEmpty()
        return if (last4.length == 4) "••••••••$last4" else "••••••••"
    }

    fun saveApiKey(context: Context, rawKey: String): Result<Unit> = runCatching {
        val trimmed = rawKey.trim()
        require(trimmed.length >= 16) { "API key looks too short. Paste a valid Gemini API key." }
        require(trimmed.none { it.isWhitespace() }) { "API key must not contain spaces or newlines." }

        val secretKey = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val encrypted = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))

        val payload = "${Base64.encodeToString(iv, Base64.NO_WRAP)}:${Base64.encodeToString(encrypted, Base64.NO_WRAP)}"
        val last4 = trimmed.takeLast(4)

        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_API_CIPHERTEXT, payload)
            .putString(KEY_API_LAST4, last4)
            .apply()
    }

    fun loadApiKey(context: Context): String? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val payload = prefs.getString(KEY_API_CIPHERTEXT, null) ?: return null
        val parts = payload.split(':')
        if (parts.size != 2) {
            clearApiKey(context)
            return null
        }
        return try {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val encrypted = Base64.decode(parts[1], Base64.NO_WRAP)
            val secretKey = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (_: Throwable) {
            // Keystore entry invalidated or corrupted; clear cleanly so user can re-enter
            clearApiKey(context)
            null
        }
    }

    fun clearApiKey(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove(KEY_API_CIPHERTEXT)
            .remove(KEY_API_LAST4)
            .apply()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }
}
