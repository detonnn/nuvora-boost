package com.nuvora.boost.data.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.nuvora.boost.domain.ai.AiAssistantCapability
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Android Keystore-backed AES-256-GCM encrypted store for an optional user-provided Groq API key.
 *
 * SECURITY NOTES:
 * - No API key is ever hardcoded in source code, BuildConfig, resources, or APK assets.
 * - Raw keys are never logged or returned to UI state.
 * - Users can remove their stored key at any time.
 */
class SecureAiKeyStore(appContext: Context) {

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "nuvora_boost_groq_key_v1"
        private const val PREFS_NAME = "nuvora_ai_secure_prefs"
        private const val PREF_CIPHERTEXT = "groq_key_ct"
        private const val PREF_IV = "groq_key_iv"
        private const val PREF_MODEL = "groq_model"
        private const val PREF_PROXY_URL = "groq_proxy_url"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
    }

    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun hasApiKey(): Boolean {
        return !prefs.getString(PREF_CIPHERTEXT, null).isNullOrBlank() &&
            !prefs.getString(PREF_IV, null).isNullOrBlank()
    }

    fun saveApiKey(rawKey: String?) {
        val trimmed = rawKey?.trim()
        if (trimmed.isNullOrEmpty()) {
            removeApiKey()
            return
        }
        runCatching {
            val secretKey = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
            prefs.edit()
                .putString(PREF_CIPHERTEXT, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
                .putString(PREF_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                .apply()
        }
    }

    fun readApiKey(): String? {
        val ctB64 = prefs.getString(PREF_CIPHERTEXT, null) ?: return null
        val ivB64 = prefs.getString(PREF_IV, null) ?: return null
        return runCatching {
            val secretKey = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val ct = Base64.decode(ctB64, Base64.NO_WRAP)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrNull()
    }

    fun removeApiKey() {
        prefs.edit()
            .remove(PREF_CIPHERTEXT)
            .remove(PREF_IV)
            .apply()
    }

    fun getSelectedModel(): String {
        return prefs.getString(PREF_MODEL, AiAssistantCapability.DEFAULT_GROQ_MODEL)
            ?.takeIf { it.isNotBlank() }
            ?: AiAssistantCapability.DEFAULT_GROQ_MODEL
    }

    fun setSelectedModel(model: String) {
        val sanitized = model.trim().ifBlank { AiAssistantCapability.DEFAULT_GROQ_MODEL }
        prefs.edit().putString(PREF_MODEL, sanitized).apply()
    }

    fun getProxyEndpoint(): String? {
        return prefs.getString(PREF_PROXY_URL, null)?.takeIf { it.startsWith("https://") }
    }

    private fun getOrCreateSecretKey(): SecretKey {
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
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }
}
