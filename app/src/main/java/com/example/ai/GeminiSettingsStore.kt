package com.example.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class GeminiSettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "atelier_user_settings", Context.MODE_PRIVATE,
    )

    private val _autoLaundryWorn = MutableStateFlow(prefs.getBoolean(KEY_AUTO_LAUNDRY_WORN, false))
    val autoLaundryWorn: StateFlow<Boolean> = _autoLaundryWorn.asStateFlow()

    init {
        // Upgrades must never fall back to keeping a plain-text secret.
        synchronized(lock) {
            if (prefs.contains(LEGACY)) {
                val old = prefs.getString(LEGACY, null)
                if (old.isNullOrBlank() || !saveApiKey(old)) prefs.edit().remove(LEGACY).apply()
            }
        }
    }

    // View models have separate store instances. Read the current preference on each request.
    fun hasApiKey(): Boolean = !com.example.LOCAL_AI_ONLY && prefs.contains(SEALED)

    fun currentApiKey(): String = synchronized(lock) {
        if(com.example.LOCAL_AI_ONLY)return ""
        val encoded = prefs.getString(SEALED, null) ?: return ""
        try {
            val data = Base64.decode(encoded, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, deviceKey(), GCMParameterSpec(128, data, 0, IV_BYTES))
            String(cipher.doFinal(data, IV_BYTES, data.size - IV_BYTES), Charsets.UTF_8)
        } catch (_: Exception) {
            error("Cannot read the saved Gemini key. Replace it in Closet settings.")
        }
    }

    fun saveApiKey(rawKey: String): Boolean = synchronized(lock) {
        val value = rawKey.trim()
        if (value.isEmpty()) return false
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, deviceKey())
            check(cipher.iv.size == IV_BYTES)
            val data = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            prefs.edit().remove(LEGACY).putString(SEALED, Base64.encodeToString(data, Base64.NO_WRAP)).commit()
        } catch (_: Exception) {
            false
        }
    }

    fun clearApiKey() = synchronized(lock) {
        prefs.edit().remove(LEGACY).remove(SEALED).apply()
    }

    private fun deviceKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(
            ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            .apply { init(spec) }.generateKey()
    }

    fun setAutoLaundryWorn(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_LAUNDRY_WORN, enabled).apply()
        _autoLaundryWorn.value = enabled
    }

    private companion object {
        val lock = Any()
        const val ALIAS = "atelier.gemini.v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val LEGACY = "user_gemini_api_key"
        const val SEALED = "gemini_sealed_v1"
        const val KEY_AUTO_LAUNDRY_WORN = "auto_laundry_worn"
    }
}
