package com.ayra.assistant.data.model
import kotlinx.serialization.Serializable
@Serializable data class ChatMessage(val id: String, val role: String, val text: String, val timestampMs: Long, val imageCount: Int = 0, val language: String = "ENGLISH")
@Serializable data class Conversation(val id: String, val title: String, val createdMs: Long, val updatedMs: Long, val messages: List<ChatMessage> = emptyList())
@Serializable data class MemoryItem(val id: String, val text: String, val createdMs: Long, val approved: Boolean = true)
@Serializable data class NoteItem(val id: String, val title: String, val body: String, val updatedMs: Long)
@Serializable data class ReminderItem(val id: String, val title: String, val triggerMs: Long, val done: Boolean = false, val workId: String? = null)
@Serializable data class AppSettings(val darkTheme: Boolean = true, val languageMode: String = "AUTO", val voicePresetId: String = "aira", val memoryEnabled: Boolean = true, val notificationsEnabled: Boolean = true, val textModel: String = com.ayra.assistant.core.AyraConfig.TEXT_MODEL, val liveModel: String = com.ayra.assistant.core.AyraConfig.LIVE_MODEL, val backendUrl: String = "", val mood: String = "romantic")
data class PendingDeviceAction(val id: String, val actionId: String, val title: String, val target: String, val permission: String, val effect: String, val risk: com.ayra.assistant.device.RiskLevel, val args: Map<String,String> = emptyMap())
sealed interface UiState<out T> { data object Loading : UiState<Nothing>; data class Success<T>(val data: T) : UiState<T>; data class Error(val message: String) : UiState<Nothing>; data object Idle : UiState<Nothing> }
fun friendlyError(e: Throwable): String {
    val m = e.message ?: ""
    return when {
        m.contains("429", true) || m.contains("RESOURCE_EXHAUSTED", true) || m.contains("quota", true) -> "Quota exceeded on the current API key. Arafat AI will try the next backup key (backend mode) or you can tap Retry in a few minutes. No message was lost."
        m.contains("503", true) || m.contains("UNAVAILABLE", true) -> "Temporary provider outage. The Gemini service is temporarily unavailable. Tap Retry — Arafat AI does not switch keys for this alone in Firebase mode, but the backend failover does."
        m.contains("401", true) || m.contains("API_KEY_INVALID", true) || m.contains("API key not valid", true) -> "API credential rejected. The key is invalid or revoked. Open Settings > API Key Manager (owner only) to replace it. Do not paste the key anywhere else."
        m.contains("UNAUTHENTICATED", true) || m.contains("API key", true) -> "API key not configured. Open Settings > API Key Manager (owner) or Settings > Connection and follow the setup steps — no key is stored in the app."
        m.contains("PERMISSION_DENIED", true) || m.contains("App Check", true) -> "App Check verification failed or Firebase permission denied. Check Firestore rules and App Check in the Firebase console."
        m.contains("Unable to resolve", true) || m.contains("Network", true) || m.contains("No internet", true) -> "Network disconnected. Your message is saved; tap Retry when you are back online."
        m.contains("RECORD_AUDIO", true) || m.contains("microphone", true) -> "Microphone permission missing. Allow microphone for Live voice, then try again."
        m.contains("Channel was closed", true) || m.contains("closed by the server", true) -> "Live session ended by the server (session expired or provider closed the connection). Tap Reconnect to start a new session with the same Arafat AI voice."
        else -> "Something went wrong: ${m.take(220)}"
    }
}

