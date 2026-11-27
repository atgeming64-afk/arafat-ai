package com.ayra.assistant.ai
import kotlinx.coroutines.delay
/** Live reconnect manager. A WebSocket session CANNOT change its API key mid-session —
 *  failover therefore always means: end + clean up the old session, then create a NEW
 *  authenticated session with the same selected Arafat AI voice and system instruction.
 *  Only recoverable failures are retried (quota, 503, network, server-closed/expired).
 *  Non-recoverable failures (invalid credentials in a way the backend/Firebase reports
 *  as permanent, permission errors, app bugs) stop immediately and surface a clear error.
 *  Backoff: 1s, 2s, 4s. At most 3 attempts per start() call. */
class LiveFailoverManager(private val liveService: LiveService) {
    private var handle: LiveSessionHandle? = null
    private fun isRecoverable(message: String): Boolean {
        val m = message.lowercase()
        return listOf("quota", "429", "503", "unavailable", "temporarily", "network", "closed by the server", "expired", "unable to resolve", "timeout").any { m.contains(it) }
    }
    suspend fun start(voiceName: String, systemInstruction: String, onFunctionCall: (FunctionCallRequest) -> Unit, onAttempt: (Int) -> Unit, onError: (String) -> Unit) {
        var lastError = ""
        for (attempt in 1..3) {
            onAttempt(attempt)
            try {
                handle?.stop(); handle = null
                handle = liveService.start(voiceName, systemInstruction, onFunctionCall, { /* per-attempt error swallowed here; the exception below carries the reason, and only the final failure is surfaced via onError */ })
                return // success: session is live; further failures arrive via onError, not here
            } catch (e: Exception) {
                lastError = com.ayra.assistant.data.model.friendlyError(e)
                if (!isRecoverable(e.message ?: lastError)) { onError(lastError); return }
                if (attempt < 3) delay(1000L shl (attempt - 1)) // 1s, 2s
            }
        }
        onError("Live reconnection failed after 3 attempts. Last reason: $lastError. Tap Reconnect to try again, or check Settings > API Key Manager (owner) for key health.")
    }
    fun stop() { handle?.stop(); handle = null }
}
