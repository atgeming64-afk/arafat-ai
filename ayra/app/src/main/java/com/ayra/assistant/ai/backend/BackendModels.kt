package com.ayra.assistant.ai.backend
import kotlinx.serialization.Serializable
/** Backend key-manager models. These carry ONLY masked identifiers and health — never a raw key.
 *  Raw keys exist only in the owner's masked input field until submit, and in the backend's
 *  Secret Manager after that. They are never stored in DataStore, Firestore, logs or files. */
@Serializable data class KeySlotStatus(val slot: Int, val label: String, val priority: Int, val enabled: Boolean, val configured: Boolean, val maskedId: String, val health: String, val lastSuccessMs: Long? = null, val lastFailureReason: String? = null, val failoverCount: Int = 0)
@Serializable data class KeyManagerStatus(val isOwner: Boolean, val activeSlot: Int? = null, val slots: List<KeySlotStatus> = emptyList(), val totalFailoverCount: Int = 0, val currentModel: String = "", val currentVoice: String = "Sulafat", val liveStatus: String = "unknown", val quotaNote: String = "Different keys in the same Google Cloud project do NOT create independent quota pools. For genuine independent backup capacity, use separate Google Cloud projects per key.")
@Serializable data class LiveTicket(val ticket: String, val wsUrl: String, val expiresMs: Long, val mode: String = "relay")
object KeyHealth {
    const val ACTIVE = "active"; const val HEALTHY = "healthy"; const val RATE_LIMITED = "rate_limited"
    const val TEMP_UNAVAILABLE = "temporarily_unavailable"; const val INVALID = "invalid_credential"
    const val DISABLED = "disabled"; const val NOT_CONFIGURED = "not_configured"
}
