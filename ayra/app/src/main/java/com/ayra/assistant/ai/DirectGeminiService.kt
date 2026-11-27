package com.ayra.assistant.ai

import android.graphics.Bitmap
import android.util.Base64
import com.ayra.assistant.core.AyraConfig
import com.ayra.assistant.data.local.ApiKeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

/**
 * Arafat AI v3 — DIRECT GEMINI MODE (primary). No Firebase, no google-services.json.
 *
 * Talks straight to the Gemini REST API (generativelanguage.googleapis.com)
 * with the user's own 2 API keys, stored ONLY in [ApiKeyStore]
 * (EncryptedSharedPreferences on this phone). The key travels only inside
 * HTTPS requests to Google — it is never logged, never written to a file,
 * and never appears in any error message.
 *
 * Models: primary [AyraConfig.TEXT_MODEL_PRIMARY] (gemini-2.5-flash, fast),
 * fallback [AyraConfig.TEXT_MODEL_FALLBACK] (gemini-3.5-flash) if the primary
 * model name returns 404 for this key/project. Keys: Key 1 first, Key 2 on
 * failover-eligible errors (429/401/403/5xx/network) per [KeyFailoverPolicy].
 * 400/404 (bad request / unknown model) do NOT fail over — they are surfaced.
 *
 * Streaming: generateTextStream uses streamGenerateContent (?alt=sse) and
 * emits text deltas token-by-token so replies appear instantly.
 */
class DirectGeminiService(
    private val keyStore: ApiKeyStore,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
) : GeminiService {

    private val failover = KeyFailoverPolicy()

    override fun isConfigured(): Boolean = keyStore.hasAnyKey()

    // ---------- public API ----------

    override suspend fun generateText(
        prompt: String, systemInstruction: String,
        history: List<Pair<String, String>>, images: List<Bitmap>,
    ): ChatResult = withContext(Dispatchers.IO) {
        val imageParts = images.map { bitmapToBase64Jpeg(it) }
        val body = buildBody(prompt, systemInstruction, history, imageParts, withTools = images.isEmpty())
        val json = callWithFailover(body, model = AyraConfig.TEXT_MODEL_PRIMARY, streaming = false)
        parseChatResult(json)
    }

    override fun generateTextStream(
        prompt: String, systemInstruction: String,
        history: List<Pair<String, String>>, images: List<Bitmap>,
    ): Flow<String> = flow {
        val imageParts = images.map { bitmapToBase64Jpeg(it) }
        val body = buildBody(prompt, systemInstruction, history, imageParts, withTools = false)
        var emitted = false
        callStreamWithFailover(body) { text ->
            if (text.isNotEmpty()) { emit(text); emitted = true }
        }
        if (!emitted) emit("দুঃখিত, উত্তর তৈরি করতে পারলাম না — আবার চেষ্টা করো।")
    }

    override suspend fun sendFunctionResponse(
        functionName: String, resultText: String, originalPrompt: String, systemInstruction: String,
    ): String = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction))))
            put("contents", JSONArray().put(
                JSONObject().put("role", "user").put("parts", JSONArray().put(
                    JSONObject().put("text", "Device action '$functionName' finished. Result: $resultText. Original request: $originalPrompt. Reply briefly in the user's language."),
                )),
            ))
            put("generationConfig", JSONObject().put("temperature", 0.6).put("maxOutputTokens", 512))
        }
        val json = callWithFailover(body, model = AyraConfig.TEXT_MODEL_PRIMARY, streaming = false)
        extractText(json) ?: resultText
    }

    /** Real test call for Settings > API Keys: tiny prompt, returns true on success. */
    suspend fun testKey(slot: Int): Boolean = withContext(Dispatchers.IO) {
        val key = keyStore.getKey(slot) ?: return@withContext false
        val body = JSONObject().apply {
            put("contents", JSONArray().put(
                JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", "Reply with just the word OK."))),
            ))
            put("generationConfig", JSONObject().put("temperature", 0.0).put("maxOutputTokens", 16))
        }
        return@withContext try {
            val code = postJson(AyraConfig.TEXT_MODEL_PRIMARY, body, key, streaming = false).use { it.code }
            code in 200..299
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Voice-note transcription (ONLINE only): sends the recorded audio to Gemini
     * and returns the transcript text. Falls back to on-device SpeechRecognizer
     * via [SpeechTranscriber] when this throws.
     */
    suspend fun transcribeAudio(audioBytes: ByteArray, mimeType: String): String = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("contents", JSONArray().put(
                JSONObject().put("role", "user").put("parts", JSONArray()
                    .put(JSONObject().put("inline_data", JSONObject()
                        .put("mime_type", mimeType)
                        .put("data", Base64.encodeToString(audioBytes, Base64.NO_WRAP))))
                    .put(JSONObject().put("text", "Transcribe this voice message exactly, in the language spoken (Bengali, English or Banglish). Return only the transcription, nothing else.")),
                ),
            ))
            put("generationConfig", JSONObject().put("temperature", 0.0).put("maxOutputTokens", 1024))
        }
        val json = callWithFailover(body, model = AyraConfig.TEXT_MODEL_PRIMARY, streaming = false)
        extractText(json)?.trim().orEmpty()
    }

    // ---------- request building ----------

    private fun buildBody(
        prompt: String, systemInstruction: String,
        history: List<Pair<String, String>>, imageBase64: List<String>, withTools: Boolean,
    ): JSONObject {
        val contents = JSONArray()
        for ((role, text) in history.takeLast(20)) {
            contents.put(JSONObject().put("role", if (role == "user") "user" else "model")
                .put("parts", JSONArray().put(JSONObject().put("text", text))))
        }
        val parts = JSONArray()
        for (b64 in imageBase64) {
            parts.put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", b64)))
        }
        parts.put(JSONObject().put("text", prompt))
        contents.put(JSONObject().put("role", "user").put("parts", parts))
        return JSONObject().apply {
            put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction))))
            put("contents", contents)
            put("generationConfig", JSONObject().put("temperature", 0.7).put("maxOutputTokens", 1024))
            if (withTools) put("tools", JSONObject().put("function_declarations", functionDeclarationsJson()))
        }
    }

    /** Same tool list as FirebaseGeminiService.DeviceToolDeclarations, in REST shape. */
    private fun functionDeclarationsJson(): JSONArray = GeminiTools.functionDeclarationsJson()

    // ---------- HTTP + failover ----------

    private fun url(model: String, streaming: Boolean): String {
        val verb = if (streaming) "streamGenerateContent" else "generateContent"
        return "https://generativelanguage.googleapis.com/v1beta/models/$model:$verb"
    }

    private fun postJson(model: String, body: JSONObject, key: String, streaming: Boolean): okhttp3.Response {
        val url = url(model, streaming) + if (streaming) "?alt=sse&key=$key" else "?key=$key"
        val req = Request.Builder().url(url)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        return client.newCall(req).execute()
    }

    private class GeminiHttpException(val statusCode: Int, message: String) : Exception(message)

    /** Non-streaming call with key failover + model fallback. Throws on final failure. */
    private fun callWithFailover(body: JSONObject, model: String, streaming: Boolean): JSONObject {
        var lastError: Exception? = null
        var triedFallbackModel = false
        var currentModel = model
        // At most: slot 1, then slot 2 (each at most once per model).
        repeat(2) {
            val slot = failover.pickSlot(System.currentTimeMillis()) ?: run {
                val waitSec = (failover.millisUntilAvailable(System.currentTimeMillis()) / 1000).coerceAtLeast(1)
                throw IllegalStateException("সব key এখন cooldown-এ আছে — $waitSec সেকেন্ড পরে আবার চেষ্টা করো।")
            }
            val key = keyStore.getKey(slot) ?: return@repeat
            try {
                postJson(currentModel, body, key, streaming = false).use { resp ->
                    if (resp.isSuccessful) {
                        failover.recordSuccess(slot)
                        return JSONObject(resp.body?.string().orEmpty())
                    }
                    val errBody = resp.body?.string().orEmpty()
                    val status = resp.code
                    // Unknown model name -> try the fallback model once (same key).
                    if (status == 404 && !triedFallbackModel && currentModel == AyraConfig.TEXT_MODEL_PRIMARY) {
                        triedFallbackModel = true
                        currentModel = AyraConfig.TEXT_MODEL_FALLBACK
                        return@repeat
                    }
                    failover.recordFailure(slot, status, isNetworkError = false, System.currentTimeMillis())
                    lastError = GeminiHttpException(status, friendlyHttpError(status, errBody))
                    if (!failover.shouldFailover(status, isNetworkError = false)) throw lastError as GeminiHttpException
                }
            } catch (e: GeminiHttpException) {
                lastError = e
                if (!failover.shouldFailover(e.statusCode, isNetworkError = false)) throw e
            } catch (e: Exception) {
                // Network / IO failure.
                failover.recordFailure(slot, null, isNetworkError = true, System.currentTimeMillis())
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Gemini-তে পৌঁছানো যাচ্ছে না — internet বা key চেক করো।")
    }

    /** Streaming call with key failover. Invokes [onText] per SSE text delta. */
    private fun callStreamWithFailover(body: JSONObject, onText: (String) -> Unit) {
        var lastError: Exception? = null
        repeat(2) {
            val slot = failover.pickSlot(System.currentTimeMillis()) ?: run {
                val waitSec = (failover.millisUntilAvailable(System.currentTimeMillis()) / 1000).coerceAtLeast(1)
                throw IllegalStateException("সব key এখন cooldown-এ আছে — $waitSec সেকেন্ড পরে আবার চেষ্টা করো।")
            }
            val key = keyStore.getKey(slot) ?: return@repeat
            try {
                postJson(AyraConfig.TEXT_MODEL_PRIMARY, body, key, streaming = true).use { resp ->
                    if (!resp.isSuccessful) {
                        val errBody = resp.body?.string().orEmpty()
                        failover.recordFailure(slot, resp.code, isNetworkError = false, System.currentTimeMillis())
                        lastError = GeminiHttpException(resp.code, friendlyHttpError(resp.code, errBody))
                        if (!failover.shouldFailover(resp.code, isNetworkError = false)) throw lastError as GeminiHttpException
                        return@repeat
                    }
                    failover.recordSuccess(slot)
                    val source = resp.body?.source() ?: return
                    while (!source.exhausted()) {
                        val line = source.readUtf8Line() ?: break
                        if (!line.startsWith("data:")) continue
                        val data = line.removePrefix("data:").trim()
                        if (data.isEmpty() || data == "[DONE]") continue
                        val text = runCatching { extractText(JSONObject(data)) }.getOrNull()
                        if (!text.isNullOrEmpty()) onText(text)
                    }
                    return // streamed OK
                }
            } catch (e: GeminiHttpException) {
                lastError = e
                if (!failover.shouldFailover(e.statusCode, isNetworkError = false)) throw e
            } catch (e: Exception) {
                if (e is IllegalStateException && e.message?.contains("cooldown") == true) throw e
                failover.recordFailure(slot, null, isNetworkError = true, System.currentTimeMillis())
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Gemini-তে পৌঁছানো যাচ্ছে না — internet বা key চেক করো।")
    }

    // ---------- parsing ----------

    private fun parseChatResult(json: JSONObject): ChatResult {
        val candidate = json.optJSONArray("candidates")?.optJSONObject(0) ?: return ChatResult.Text("উত্তর পেলাম না — আবার চেষ্টা করো।")
        val parts = candidate.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            val fn = part.optJSONObject("functionCall")
            if (fn != null) {
                val args = mutableMapOf<String, String>()
                val argsJson = fn.optJSONObject("args")
                argsJson?.keys()?.forEach { k -> args[k] = argsJson.opt(k)?.toString().orEmpty() }
                val name = fn.optString("name")
                return ChatResult.FunctionCall(
                    FunctionCallRequest(name, args, functionCallTitle(name, args)),
                    extractText(json) ?: "",
                )
            }
        }
        return ChatResult.Text(extractText(json) ?: "উত্তর পেলাম না — আবার চেষ্টা করো।")
    }

    private fun functionCallTitle(name: String, args: Map<String, String>): String = when (name) {
        "open_app" -> "Open app: ${args["app"] ?: "?"}"
        "open_settings" -> "Open settings: ${args["screen"] ?: "?"}"
        "set_flashlight" -> "Flashlight: ${if (args["on"] == "true") "ON" else "OFF"}"
        "adjust_media_volume" -> "Media volume: ${args["direction"] ?: "?"}"
        "create_note" -> "Create note: ${args["title"] ?: "?"}"
        "create_reminder" -> "Create reminder: ${args["title"] ?: "?"}"
        else -> "Device action: $name"
    }

    private fun extractText(json: JSONObject): String? {
        val candidates = json.optJSONArray("candidates") ?: return null
        val sb = StringBuilder()
        for (ci in 0 until candidates.length()) {
            val parts = candidates.optJSONObject(ci)?.optJSONObject("content")?.optJSONArray("parts") ?: continue
            for (pi in 0 until parts.length()) {
                val t = parts.optJSONObject(pi)?.optString("text")
                if (!t.isNullOrEmpty()) sb.append(t)
            }
        }
        val text = sb.toString()
        return if (text.isEmpty()) null else text
    }

    private fun friendlyHttpError(status: Int, body: String): String = when (status) {
        400 -> "Gemini request-টা ঠিক হয়নি (400)।"
        401, 403 -> "API key গ্রহণ করা হয়নি ($status) — Settings > API Keys-এ key বদলাও।"
        404 -> "Model পাওয়া যায়নি (404) — Settings-এ model নাম চেক করো।"
        429 -> "Quota শেষ (429) — কিছুক্ষণ পরে আবার চেষ্টা করো, বা Key 2 ব্যবহার হবে।"
        in 500..599 -> "Gemini সার্ভারে সাময়িক সমস্যা ($status) — একটু পরে আবার চেষ্টা করো।"
        else -> "Gemini error ($status): ${body.take(200)}"
    }

    private fun bitmapToBase64Jpeg(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        val scaled = if (bitmap.width > AyraConfig.MAX_IMAGE_DIMENSION_PX || bitmap.height > AyraConfig.MAX_IMAGE_DIMENSION_PX) {
            val scale = AyraConfig.MAX_IMAGE_DIMENSION_PX.toFloat() / maxOf(bitmap.width, bitmap.height)
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
        } else bitmap
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
