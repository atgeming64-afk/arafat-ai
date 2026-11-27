package com.ayra.assistant.ai
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.*
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
/** Live implementation following the official Android Gemini Live page:
 *  liveModel(modelName, liveGenerationConfig { responseModality=AUDIO; speechConfig=SpeechConfig(Voice(name)) }),
 *  model.connect(), session.startAudioConversation(handler).
 *  IMPORTANT documented limit (same page): "In your conversations with the model, note that it
 *  doesn't handle interruptions." Arafat AI therefore does NOT claim native interruption.
 *  The UI provides Stop (ends the session) and Restart (new session) — those are real controls.
 *  The SDK owns microphone/speaker I/O once startAudioConversation() is called; Arafat AI owns
 *  lifecycle, mute (via AudioManager), timeout and cleanup. No background listening: a session
 *  exists only while the Live screen is open and the user pressed Start. */
class FirebaseLiveService : LiveService {
    override fun isAvailable(): Boolean = try { com.google.firebase.FirebaseApp.getInstance() != null } catch (e: Exception) { false }
    override suspend fun start(voiceName: String, systemInstruction: String, onFunctionCall: (FunctionCallRequest) -> Unit, onError: (String) -> Unit): LiveSessionHandle {
        if (!isAvailable()) throw IllegalStateException("Firebase is not configured. Add google-services.json (see SETUP.md).")
        val model = Firebase.ai(backend = GenerativeBackend.googleAI()).liveModel(
            modelName = com.ayra.assistant.core.AyraConfig.LIVE_MODEL,
            generationConfig = liveGenerationConfig {
                responseModality = ResponseModality.AUDIO
                speechConfig = SpeechConfig(voice = Voice(voiceName))
            },
            systemInstruction = content { text(systemInstruction) },
            tools = listOf(Tool.functionDeclarations(DeviceToolDeclarations.ALL))
        )
        val session = model.connect()
        val handler: (FunctionCallPart) -> FunctionResponsePart = { call ->
            // NEVER auto-execute. Queue for the user to confirm in the Live UI.
            val args = call.args.mapValues { it.value.toString().trim('"') }
            onFunctionCall(FunctionCallRequest(call.name, args, DeviceToolDeclarations.titleFor(call.name, args)))
            FunctionResponsePart(call.name, JsonObject(mapOf("result" to JsonPrimitive("Awaiting user confirmation in Arafat AI. Do not assume it was executed."))))
        }
        try { session.startAudioConversation(handler) } catch (e: Exception) { onError(com.ayra.assistant.data.model.friendlyError(e)); throw e }
        return object : LiveSessionHandle {
            override fun stop() { runCatching { session.close() } }
            override fun sendStopSignal() { runCatching { session.close() } }
        }
    }
}
