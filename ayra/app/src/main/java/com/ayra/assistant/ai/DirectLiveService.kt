package com.ayra.assistant.ai

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Base64
import com.ayra.assistant.core.AyraConfig
import com.ayra.assistant.data.local.ApiKeyStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Arafat AI v3 — DIRECT Live voice over the Gemini Live WebSocket API.
 *
 * This is what makes "paste a key -> fully active" true for Live calls too:
 * no Firebase, no google-services.json. It opens a WebSocket to the Gemini
 * Live endpoint (BidiGenerateContent) with the user's own API key, sends the
 * microphone as 16 kHz PCM, and plays the model's 24 kHz PCM replies.
 *
 * Protocol (Gemini Live API, JSON over WebSocket):
 *  setup { model, generation_config { response_modalities: [AUDIO],
 *  speech_config { voice_config { prebuilt_voice_config { voice_name } } } },
 *  system_instruction, tools: function_declarations }
 *  -> realtime_input { audio: { mime_type: "audio/pcm;rate=16000", data } }
 *  <- server_content { model_turn { parts: [ { inline_data: { data } } ] } }
 *  <- tool_call { function_calls: [...] } -> tool_response { function_responses }
 *
 * HONEST LIMITS (same as the Firebase path, and shown in the UI):
 * - The official Live API "doesn't handle interruptions": there is no native
 *   barge-in. The UI offers real Stop (ends the session instantly) +
 *   Reconnect. This service honours Stop immediately.
 * - Voice speed: no speed parameter exists in the documented speech config,
 *   so none is faked — short system-prompt answers keep replies fast.
 * - If the WebSocket endpoint or model name changes server-side, this throws
 *   a clear error and the Live screen offers the Firebase path instead.
 *   (FirebaseLiveService remains as the fallback when no direct key is set.)
 */
class DirectLiveService(
    private val keyStore: ApiKeyStore,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS) // long-lived session: no read timeout
        .writeTimeout(15, TimeUnit.SECONDS)
        .build(),
) : LiveService {

    override fun isAvailable(): Boolean = keyStore.hasAnyKey()

    override suspend fun start(
        voiceName: String,
        systemInstruction: String,
        onFunctionCall: (FunctionCallRequest) -> Unit,
        onError: (String) -> Unit,
    ): LiveSessionHandle {
        val key = keyStore.getKey(1) ?: keyStore.getKey(2)
            ?: throw IllegalStateException("Live call-এর জন্য API key লাগবে — Settings > API Keys-এ key বসাও।")
        val scope = CoroutineScope(Dispatchers.IO + Job())
        val session = DirectLiveSession(client, key, voiceName, systemInstruction, onFunctionCall, onError, scope)
        session.connect()
        return session
    }
}

private class DirectLiveSession(
    private val client: OkHttpClient,
    private val apiKey: String,
    private val voiceName: String,
    private val systemInstruction: String,
    private val onFunctionCall: (FunctionCallRequest) -> Unit,
    private val onError: (String) -> Unit,
    private val scope: CoroutineScope,
) : LiveSessionHandle {

    @Volatile private var active = true
    private var socket: WebSocket? = null
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var micJob: Job? = null

    fun connect() {
        val request = Request.Builder()
            .url("wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$apiKey")
            .build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                sendSetup(webSocket)
                startMicLoop(webSocket)
                startPlayback()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleServerMessage(webSocket, text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!active) return
                onError("Live connection failed: ${t.message ?: "network error"}. Tap Reconnect, or check Settings > API Keys.")
                stop()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!active) return
                onError("Live session ended by the server (code $code). Tap Reconnect to start a new session.")
                stop()
            }
        })
    }

    private fun sendSetup(ws: WebSocket) {
        val setup = JSONObject().apply {
            put("setup", JSONObject().apply {
                put("model", "models/${AyraConfig.LIVE_MODEL}")
                put("generation_config", JSONObject().apply {
                    put("response_modalities", JSONArray().put("AUDIO"))
                    put("speech_config", JSONObject().put("voice_config", JSONObject().put("prebuilt_voice_config", JSONObject().put("voice_name", voiceName))))
                })
                put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction))))
                put("tools", JSONObject().put("function_declarations", GeminiTools.functionDeclarationsJson()))
            })
        }
        ws.send(setup.toString())
    }

    private fun startPlayback() {
        val minBuf = AudioTrack.getMinBufferSize(24000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        audioTrack = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(24000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(maxOf(minBuf, 24000 * 2))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
            .also { it.play() }
    }

    private fun startMicLoop(ws: WebSocket) {
        micJob = scope.launch {
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val chunkSize = 3200 // 100 ms of 16 kHz 16-bit mono
            val record = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf, chunkSize * 2),
            )
            audioRecord = record
            try {
                record.startRecording()
                val buffer = ByteArray(chunkSize)
                while (active) {
                    val read = record.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        val data = Base64.encodeToString(buffer.copyOf(read), Base64.NO_WRAP)
                        val msg = JSONObject().put("realtime_input", JSONObject().put("audio", JSONObject().put("mime_type", "audio/pcm;rate=16000").put("data", data)))
                        if (!ws.send(msg.toString())) break
                    }
                }
            } catch (e: Exception) {
                if (active) onError("Microphone error: ${e.message}")
            } finally {
                runCatching { record.stop() }
                runCatching { record.release() }
            }
        }
    }

    private fun handleServerMessage(ws: WebSocket, text: String) {
        runCatching {
            val json = JSONObject(text)
            // Model audio -> play it.
            val serverContent = json.optJSONObject("server_content")
            val parts = serverContent?.optJSONObject("model_turn")?.optJSONArray("parts")
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val data = parts.optJSONObject(i)?.optJSONObject("inline_data")?.optString("data")
                    if (!data.isNullOrEmpty()) {
                        val pcm = Base64.decode(data, Base64.DEFAULT)
                        audioTrack?.write(pcm, 0, pcm.size)
                    }
                }
            }
            // Function call -> NEVER auto-execute: queue for user confirmation.
            val toolCall = json.optJSONObject("tool_call")
            val calls = toolCall?.optJSONArray("function_calls")
            if (calls != null) {
                val responses = JSONArray()
                for (i in 0 until calls.length()) {
                    val call = calls.optJSONObject(i) ?: continue
                    val name = call.optString("name")
                    val args = mutableMapOf<String, String>()
                    val argsJson = call.optJSONObject("args")
                    argsJson?.keys()?.forEach { k -> args[k] = argsJson.opt(k)?.toString().orEmpty() }
                    onFunctionCall(FunctionCallRequest(name, args, name))
                    responses.put(JSONObject()
                        .put("name", name)
                        .put("id", call.optString("id"))
                        .put("response", JSONObject().put("result", "Awaiting user confirmation in Arafat AI. Do not assume it was executed.")))
                }
                ws.send(JSONObject().put("tool_response", JSONObject().put("function_responses", responses)).toString())
            }
        }
    }

    override fun stop() {
        active = false
        micJob?.cancel()
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        runCatching { audioTrack?.stop() }
        runCatching { audioTrack?.release() }
        runCatching { socket?.close(1000, "Call ended") }
        socket = null
        scope.coroutineContext[Job]?.cancel()
    }

    override fun sendStopSignal() = stop()
}
