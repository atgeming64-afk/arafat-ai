package com.ayra.assistant.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ayra.assistant.ai.DirectGeminiService
import com.ayra.assistant.ai.GeminiService
import com.ayra.assistant.ai.SpeechTranscriber
import com.ayra.assistant.core.NetworkMonitor
import com.ayra.assistant.core.SystemPrompt
import com.ayra.assistant.data.model.AppSettings
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class VoiceNoteState { TRANSCRIBING, REPLYING, DONE, ERROR }

data class VoiceNoteItem(
    val id: String,
    val filePath: String,
    val transcript: String,
    val reply: String,
    val state: VoiceNoteState,
    val note: String = "",
)

/**
 * Arafat AI v3 — Voice Record tab (WhatsApp-style voice notes).
 * Release the mic -> transcribe -> reply. Transcription: Gemini audio
 * (online, primary) -> Android SpeechRecognizer (fallback, best-effort).
 * Offline: voice notes cannot be transcribed — the UI says so honestly.
 */
class VoiceRecordViewModel(private val service: GeminiService) : ViewModel() {
    private val _notes = MutableStateFlow<List<VoiceNoteItem>>(emptyList()); val notes = _notes.asStateFlow()
    private val _busy = MutableStateFlow(false); val busy = _busy.asStateFlow()

    fun sendVoiceNote(context: Context, file: File, settings: AppSettings) {
        val id = UUID.randomUUID().toString()
        val item = VoiceNoteItem(id, file.absolutePath, "", "", VoiceNoteState.TRANSCRIBING, "Transcribing…")
        _notes.value = listOf(item) + _notes.value
        _busy.value = true
        viewModelScope.launch {
            try {
                val transcript = transcribe(context, file)
                if (transcript.isNullOrBlank()) {
                    update(id) { it.copy(state = VoiceNoteState.ERROR, note = "ভয়েসটা বোঝা যায়নি — আবার চেষ্টা করো।") }
                    return@launch
                }
                update(id) { it.copy(transcript = transcript, state = VoiceNoteState.REPLYING, note = "Replying…") }
                val system = SystemPrompt.forChat(
                    com.ayra.assistant.core.LanguageDetector.detect(transcript), emptyList(), settings.mood,
                )
                var reply = ""
                service.generateTextStream(transcript, system, emptyList(), emptyList()).collect { reply += it }
                update(id) { it.copy(reply = reply.ifBlank { "উত্তর পেলাম না — আবার চেষ্টা করো।" }, state = VoiceNoteState.DONE, note = "") }
            } catch (e: Exception) {
                update(id) { it.copy(state = VoiceNoteState.ERROR, note = com.ayra.assistant.data.model.friendlyError(e)) }
            } finally {
                _busy.value = false
            }
        }
    }

    private suspend fun transcribe(context: Context, file: File): String? {
        val online = NetworkMonitor.isOnline(context)
        if (online && service is DirectGeminiService) {
            val bytes = file.readBytes()
            val mime = if (file.name.endsWith(".m4a")) "audio/mp4" else "audio/mpeg"
            val text = runCatching { service.transcribeAudio(bytes, mime) }.getOrNull()
            if (!text.isNullOrBlank()) return text
        }
        // Fallback: on-device SpeechRecognizer (best-effort; usually needs internet too).
        return SpeechTranscriber.transcribe(context, "bn-BD")
            ?: SpeechTranscriber.transcribe(context, "en-US")
    }

    private fun update(id: String, f: (VoiceNoteItem) -> VoiceNoteItem) {
        _notes.value = _notes.value.map { if (it.id == id) f(it) else it }
    }
}
