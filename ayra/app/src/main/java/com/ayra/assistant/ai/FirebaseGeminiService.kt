package com.ayra.assistant.ai
import android.graphics.Bitmap
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.*
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
/** Firebase AI Logic implementation. No API key is stored in code or in the APK.
 *  If google-services.json is missing, every call throws a clear setup error
 *  (caught by ViewModels and shown in Settings > Connection) — never a fake reply. */
class FirebaseGeminiService(private val textModelName: String) : GeminiService {
    override fun isConfigured(): Boolean = try { com.google.firebase.FirebaseApp.getInstance() != null } catch (e: Exception) { false }
    private fun model(systemInstruction: String, withTools: Boolean) = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
        modelName = textModelName,
        generationConfig = generationConfig { temperature = 0.7f },
        systemInstruction = content { text(systemInstruction) },
        tools = if (withTools) listOf(Tool.functionDeclarations(DeviceToolDeclarations.ALL)) else null
    )
    override suspend fun generateText(prompt: String, systemInstruction: String, history: List<Pair<String, String>>, images: List<Bitmap>): ChatResult {
        if (!isConfigured()) throw IllegalStateException("Firebase is not configured. Add google-services.json (see SETUP.md) and rebuild.")
        val chat = model(systemInstruction, withTools = images.isEmpty()).startChat(history.map { (role, text) ->
            content(role = if (role == "user") "user" else "model") { text(text) }
        })
        val promptContent = content {
            images.forEach { image(it) }
            text(prompt)
        }
        val response = chat.sendMessage(promptContent)
        val call = response.functionCalls.firstOrNull()
        if (call != null) {
            val args = call.args.mapValues { it.value.toString().trim('"') }
            return ChatResult.FunctionCall(FunctionCallRequest(call.name, args, DeviceToolDeclarations.titleFor(call.name, args)), response.text ?: "")
        }
        return ChatResult.Text(response.text ?: "Arafat AI could not generate a reply. Please try again.")
    }
    override fun generateTextStream(prompt: String, systemInstruction: String, history: List<Pair<String, String>>, images: List<Bitmap>): Flow<String> = flow {
        if (!isConfigured()) throw IllegalStateException("Firebase is not configured. Add google-services.json (see SETUP.md) and rebuild.")
        val chat = model(systemInstruction, withTools = false).startChat(history.map { (role, text) ->
            content(role = if (role == "user") "user" else "model") { text(text) }
        })
        val promptContent = content { images.forEach { image(it) }; text(prompt) }
        var emitted = false
        chat.sendMessageStream(promptContent).collect { chunk -> chunk.text?.let { emit(it); emitted = true } }
        if (!emitted) emit("Arafat AI could not generate a reply. Please try again.")
    }
    override suspend fun sendFunctionResponse(functionName: String, resultText: String, originalPrompt: String, systemInstruction: String): String {
        if (!isConfigured()) throw IllegalStateException("Firebase is not configured.")
        val chat = model(systemInstruction, withTools = true).startChat()
        val fnContent = content(role = "function") { part(FunctionResponsePart(functionName, JsonObject(mapOf("result" to JsonPrimitive(resultText))))) }
        val response = chat.sendMessage(fnContent)
        return response.text ?: resultText
    }
}
object DeviceToolDeclarations {
    val ALL = listOf(
        FunctionDeclaration("open_app", "Open an installed app the user named, from the allowlist only.", mapOf("app" to Schema.string("App key: camera, youtube, maps, chrome, gmail, whatsapp, settings"))),
        FunctionDeclaration("open_settings", "Open an Android settings screen.", mapOf("screen" to Schema.string("wifi, bluetooth, display, sound, battery, apps"))),
        FunctionDeclaration("set_flashlight", "Turn the phone flashlight on or off.", mapOf("on" to Schema.string("true or false"))),
        FunctionDeclaration("adjust_media_volume", "Raise, lower or set media volume by a small step.", mapOf("direction" to Schema.string("up, down"))),
        FunctionDeclaration("create_note", "Create a short note with a title and body.", mapOf("title" to Schema.string("Note title"), "body" to Schema.string("Note body"))),
        FunctionDeclaration("create_reminder", "Create a reminder. Date/time must already be confirmed with the user; never guess.", mapOf("title" to Schema.string("Reminder title"), "time_text" to Schema.string("Human-readable time, e.g. 2026-11-01 19:00 Asia/Dhaka")))
    )
    fun titleFor(name: String, args: Map<String,String>): String = when (name) {
        "open_app" -> "Open app: ${args["app"] ?: "?"}"
        "open_settings" -> "Open settings: ${args["screen"] ?: "?"}"
        "set_flashlight" -> "Flashlight: ${if (args["on"] == "true") "ON" else "OFF"}"
        "adjust_media_volume" -> "Media volume: ${args["direction"] ?: "?"}"
        "create_note" -> "Create note: ${args["title"] ?: "?"}"
        "create_reminder" -> "Create reminder: ${args["title"] ?: "?"}"
        else -> "Device action: $name"
    }
}
