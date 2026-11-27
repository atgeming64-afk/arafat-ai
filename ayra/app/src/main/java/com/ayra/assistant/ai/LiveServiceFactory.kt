package com.ayra.assistant.ai

import android.content.Context
import com.ayra.assistant.data.local.ApiKeyStore

/**
 * Picks the Live voice service: DIRECT WebSocket Live (user's own Gemini key)
 * when a key is saved, otherwise the Firebase Live SDK (needs
 * google-services.json). Both honour the same rules: no native interruption
 * (Stop + Reconnect instead), function calls only after user confirmation.
 */
object LiveServiceFactory {
    fun create(context: Context): LiveService {
        val keyStore = ApiKeyStore(context)
        return if (keyStore.hasAnyKey()) DirectLiveService(keyStore) else FirebaseLiveService()
    }
}
