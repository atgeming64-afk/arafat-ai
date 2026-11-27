package com.ayra.assistant.ui.viewmodel
import android.content.Context
import android.media.AudioManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ayra.assistant.ai.*
import com.ayra.assistant.core.SystemPrompt
import com.ayra.assistant.core.VoicePresets
import com.ayra.assistant.data.model.*
import com.ayra.assistant.device.DeviceActionPolicy
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
enum class LiveState { IDLE, CONNECTING, LIVE, PAUSED, ERROR, ENDED }
class LiveViewModel(private val liveService: LiveService) : ViewModel() {
    private val _state = MutableStateFlow(LiveState.IDLE); val state = _state.asStateFlow()
    private val _seconds = MutableStateFlow(0); val seconds = _seconds.asStateFlow()
    private val _muted = MutableStateFlow(false); val muted = _muted.asStateFlow()
    private val _error = MutableStateFlow<String?>(null); val error = _error.asStateFlow()
    private val _pending = MutableStateFlow<PendingDeviceAction?>(null); val pending = _pending.asStateFlow()
    private val failover = LiveFailoverManager(liveService); private var timer: Job? = null
    fun start(context: Context, voiceId: String, settings: AppSettings) {
        if (!liveService.isAvailable()) { _error.value = "Live call-এর জন্য API key লাগবে — Settings > API Keys-এ Gemini key বসাও (Direct mode), অথবা Firebase configure করো (SETUP.md)।"; _state.value = LiveState.ERROR; return }
        _state.value = LiveState.CONNECTING; _error.value = null
        viewModelScope.launch {
            // The voice the user picked in Voice settings (Sulafat or Fenrir).
            // Unknown/stale stored ids migrate to the default via byId().
            val voice = VoicePresets.byId(voiceId).firebaseVoiceName
            failover.start(voice, SystemPrompt.forLive(com.ayra.assistant.core.LanguageDetector.detect("hello")),
                onFunctionCall = { call -> _pending.value = PendingDeviceAction(call.name, call.name, call.displayTitle, call.args.values.joinToString(", "), DeviceActionPolicy.permissionText(call.name), "Live action — needs your tap to run.", DeviceActionPolicy.classify(call.name), call.args) },
                onAttempt = { attempt -> if (attempt > 1) _error.value = "Live session failed — reconnecting (attempt $attempt of 3) with the same Arafat AI voice…" },
                onError = { _error.value = it; _state.value = LiveState.ERROR })
            // If start() returned without an error state, the session is live. The failover
            // manager reports permanent failures via onError; a successful start means LIVE.
            if (_state.value != LiveState.ERROR) {
                _state.value = LiveState.LIVE
                timer = launch { while (true) { delay(1000); _seconds.value += 1; if (_seconds.value * 1000L >= com.ayra.assistant.core.AyraConfig.LIVE_SESSION_TIMEOUT_MS) { stop(); break } } }
            }
        }
    }
    fun toggleMute(context: Context) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val next = !_muted.value; am.isMicrophoneMute = next; _muted.value = next
    }
    fun confirmPending(context: Context) { val p = _pending.value ?: return; _pending.value = null; viewModelScope.launch { com.ayra.assistant.device.DeviceActionExecutor.execute(context, p.actionId, p.args) } }
    fun cancelPending() { _pending.value = null }
    fun stop() { timer?.cancel(); failover.stop(); _state.value = LiveState.ENDED }
    override fun onCleared() { stop(); super.onCleared() }
}
