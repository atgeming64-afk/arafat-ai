package com.ayra.assistant.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Arafat AI v3 — DIRECT MODE key storage (2 Gemini API key slots).
 *
 * Keys live ONLY in EncryptedSharedPreferences on THIS phone (AES-256-GCM,
 * key backed by the Android Keystore). They are NEVER written to DataStore,
 * Firestore, files, logs, the APK, BuildConfig or chat — and never leave the
 * device except inside an HTTPS request to generativelanguage.googleapis.com.
 * No Firebase google-services.json is needed for direct mode.
 *
 * The UI only ever shows a masked form: "••••••••ab12" (last 4 chars).
 */
class ApiKeyStore(context: Context) {
    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context.applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context.applicationContext,
            "ayra_api_keys",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    fun getKey(slot: Int): String? = prefs.getString(keyName(slot), null)?.takeIf { it.isNotBlank() }
    fun hasKey(slot: Int): Boolean = getKey(slot) != null
    fun hasAnyKey(): Boolean = hasKey(1) || hasKey(2)
    fun configuredSlots(): List<Int> = listOf(1, 2).filter { hasKey(it) }

    fun saveKey(slot: Int, key: String) {
        require(slot in 1..2) { "slot must be 1 or 2" }
        prefs.edit().putString(keyName(slot), key.trim()).apply()
    }

    fun deleteKey(slot: Int) {
        prefs.edit().remove(keyName(slot)).apply()
    }

    /** Masked display only — never the raw key. */
    fun masked(slot: Int): String {
        val k = getKey(slot) ?: return "Not configured"
        val tail = k.takeLast(4)
        return "••••••••$tail"
    }

    private fun keyName(slot: Int) = "gemini_key_$slot"

    companion object {
        /** Mask a key for display without ever storing the raw value elsewhere. */
        fun mask(key: String): String = if (key.length <= 4) "••••" else "••••••••${key.takeLast(4)}"
    }
}
