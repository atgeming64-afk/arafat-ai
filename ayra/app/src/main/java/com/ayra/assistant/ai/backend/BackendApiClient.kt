package com.ayra.assistant.ai.backend
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
/** Talks to the Arafat AI Cloud Run backend (see backend/ in the project root).
 *  SECURITY: this client never logs request bodies (a submit body contains a raw key),
 *  never stores a key, and never returns a key. The backend returns masked ids only.
 *  If backendUrl is blank, every call throws a setup error — the UI then shows the
 *  deployment guide instead of a fake manager. */
class BackendApiClient(private val backendUrl: String) {
    private val json = Json { ignoreUnknownKeys = true }
    private suspend fun idToken(): String {
        val user = FirebaseAuth.getInstance().currentUser ?: throw IllegalStateException("Sign in as the owner first (Settings > Sign in). The API Key Manager is owner-only.")
        return user.getIdToken(true).await().token ?: throw IllegalStateException("Could not get a fresh sign-in token. Sign out and sign in again.")
    }
    private suspend fun call(method: String, path: String, body: JSONObject? = null): JSONObject = withContext(Dispatchers.IO) {
        val url = URL(backendUrl.trimEnd('/') + path)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method; connectTimeout = 30_000; readTimeout = 60_000
            setRequestProperty("Authorization", "Bearer ${idToken()}")
            setRequestProperty("Content-Type", "application/json")
            if (body != null) { doOutput = true; outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) } }
        }
        val code = conn.responseCode
        val text = try { (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.readText() } catch (e: Exception) { null } ?: ""
        if (code !in 200..299) throw IllegalStateException("Backend error $code: ${sanitised(text)}")
        JSONObject(text)
    }
    private fun sanitised(text: String): String {
        // Never echo a body that could contain a key; only show a short, safe server message.
        return try { JSONObject(text).optString("error", text).take(300) } catch (e: Exception) { text.take(300) }
    }
    suspend fun getStatus(): KeyManagerStatus {
        val o = call("GET", "/v1/keys/status")
        val arr = o.optJSONArray("slots")
        val slots = mutableListOf<KeySlotStatus>()
        if (arr != null) for (i in 0 until arr.length()) { val s = arr.getJSONObject(i); slots += KeySlotStatus(s.optInt("slot"), s.optString("label"), s.optInt("priority"), s.optBoolean("enabled"), s.optBoolean("configured"), s.optString("maskedId"), s.optString("health"), if (s.has("lastSuccessMs") && !s.isNull("lastSuccessMs")) s.optLong("lastSuccessMs") else null, s.optString("lastFailureReason").ifBlank { null }, s.optInt("failoverCount")) }
        return KeyManagerStatus(o.optBoolean("isOwner"), if (o.has("activeSlot") && !o.isNull("activeSlot")) o.optInt("activeSlot") else null, slots, o.optInt("totalFailoverCount"), o.optString("currentModel"), o.optString("currentVoice", "Sulafat"), o.optString("liveStatus", "unknown"))
    }
    suspend fun submitKey(slot: Int, rawKey: String): String {
        val o = call("POST", "/v1/keys", JSONObject().put("slot", slot).put("key", rawKey))
        return o.optString("maskedId", "••••")
    }
    suspend fun testKey(slot: Int): JSONObject = call("POST", "/v1/keys/$slot/test", JSONObject())
    suspend fun deleteKey(slot: Int) { call("DELETE", "/v1/keys/$slot") }
    suspend fun setEnabled(slot: Int, enabled: Boolean) { call("PATCH", "/v1/keys/$slot", JSONObject().put("enabled", enabled)) }
    suspend fun setPriority(order: List<Int>) { call("PATCH", "/v1/keys/priority", JSONObject().put("order", org.json.JSONArray(order))) }
    suspend fun requestLiveTicket(voiceName: String = "Sulafat"): LiveTicket { val body = JSONObject().put("voice", voiceName); val o = call("POST", "/v1/live/session", body); return LiveTicket(o.optString("ticket"), o.optString("wsUrl"), o.optLong("expiresMs"), o.optString("mode", "relay")) }
    suspend fun generate(prompt: String, systemInstruction: String): String {
        val o = call("POST", "/v1/generate", JSONObject().put("prompt", prompt).put("systemInstruction", systemInstruction))
        return o.optString("text", "")
    }
}
