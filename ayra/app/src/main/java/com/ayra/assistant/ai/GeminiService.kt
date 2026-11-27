package com.ayra.assistant.ai
import android.graphics.Bitmap
import com.ayra.assistant.core.UserLanguage
import kotlinx.coroutines.flow.Flow
/** Abstraction over Firebase AI Logic so ViewModels never depend on SDK types directly.
 *  A FunctionCallRequest is NEVER executed by this layer. It is returned to the UI,
 *  shown in a confirmation dialog, and only executed after the user taps Confirm. */
data class FunctionCallRequest(val name: String, val args: Map<String,String>, val displayTitle: String)
sealed interface ChatResult { data class Text(val text: String) : ChatResult; data class FunctionCall(val call: FunctionCallRequest, val partialText: String = "") : ChatResult }
interface GeminiService {
    suspend fun generateText(prompt: String, systemInstruction: String, history: List<Pair<String,String>> = emptyList(), images: List<Bitmap> = emptyList()): ChatResult
    fun generateTextStream(prompt: String, systemInstruction: String, history: List<Pair<String,String>> = emptyList(), images: List<Bitmap> = emptyList()): Flow<String>
    suspend fun sendFunctionResponse(functionName: String, resultText: String, originalPrompt: String, systemInstruction: String): String
    fun isConfigured(): Boolean
}
interface LiveSessionHandle { fun stop(); fun sendStopSignal() }
interface LiveService {
    /** Starts a Live session. onTranscript is called with live text (when the SDK provides it).
     *  onFunctionCall is queued, never auto-executed. Returns a handle to stop the session. */
    suspend fun start(voiceName: String, systemInstruction: String, onFunctionCall: (FunctionCallRequest) -> Unit, onError: (String) -> Unit): LiveSessionHandle
    fun isAvailable(): Boolean
}
