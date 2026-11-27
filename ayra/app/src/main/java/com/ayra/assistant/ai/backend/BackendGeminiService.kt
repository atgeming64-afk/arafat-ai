package com.ayra.assistant.ai.backend
import android.graphics.Bitmap
import com.ayra.assistant.ai.*
/** GeminiService backed by the Cloud Run backend proxy. The Android app never sees a
 *  Gemini key here: the backend selects Primary -> Backup -> Secondary Backup, applies
 *  bounded retries, exponential backoff, cooldowns and a circuit breaker, and returns
 *  text only. Images are NOT sent through this v1 proxy (backend /generate is text-only);
 *  image analysis still uses the Firebase direct path — see ChatScreen, which keeps
 *  Firebase for image messages and uses the backend for text when a backend URL is set.
 *  Streaming: the backend has no SSE streaming endpoint in v1, so this flow emits the
 *  full reply as one chunk. That is documented, not presented as live streaming. */
class BackendGeminiService(private val backendUrl: String) : GeminiService {
    private val client get() = BackendApiClient(backendUrl)
    override fun isConfigured(): Boolean = backendUrl.isNotBlank()
    override suspend fun generateText(prompt: String, systemInstruction: String, history: List<Pair<String, String>>, images: List<Bitmap>): ChatResult {
        if (images.isNotEmpty()) throw IllegalStateException("Image analysis uses the Firebase direct path in v1; the backend proxy is text-only. Remove images or clear the backend URL in Settings.")
        val fullPrompt = if (history.isEmpty()) prompt else history.joinToString("\n") { (r, t) -> "$r: $t" } + "\nuser: $prompt"
        return ChatResult.Text(client.generate(fullPrompt, systemInstruction))
    }
    override fun generateTextStream(prompt: String, systemInstruction: String, history: List<Pair<String, String>>, images: List<Bitmap>): kotlinx.coroutines.flow.Flow<String> = kotlinx.coroutines.flow.flow {
        val r = generateText(prompt, systemInstruction, history, images); emit((r as ChatResult.Text).text)
    }
    override suspend fun sendFunctionResponse(functionName: String, resultText: String, originalPrompt: String, systemInstruction: String): String = resultText
}
