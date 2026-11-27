package com.ayra.assistant.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ayra.assistant.ai.*
import com.ayra.assistant.core.*
import com.ayra.assistant.data.model.*
import com.ayra.assistant.data.repository.AyraRepository
import com.ayra.assistant.device.DeviceActionExecutor
import com.ayra.assistant.device.DeviceActionPolicy
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Arafat AI v3 ChatViewModel.
 *
 * Flow: (1) voice/device command? -> Confirm dialog, runs OFFLINE via Intents.
 * (2) offline? -> OfflineEngine (maths, date/time, conversions, notes).
 *     Unanswerable offline messages are QUEUED and sent when back online.
 * (3) online? -> Gemini streaming, token-by-token, SHORT direct answers.
 * No "thinking…" indicator: the first streamed token appears immediately.
 */
class ChatViewModel(
    private val repo: AyraRepository,
    private val service: GeminiService,
    private val offlineEngine: OfflineEngine = OfflineEngine(),
) : ViewModel() {
    private val _conversation = MutableStateFlow<Conversation?>(null); val conversation = _conversation.asStateFlow()
    private val _isGenerating = MutableStateFlow(false); val isGenerating = _isGenerating.asStateFlow()
    private val _error = MutableStateFlow<String?>(null); val error = _error.asStateFlow()
    private val _pending = MutableStateFlow<PendingDeviceAction?>(null); val pending = _pending.asStateFlow()
    private val _isOffline = MutableStateFlow(false); val isOffline = _isOffline.asStateFlow()
    private val _queuedCount = MutableStateFlow(0); val queuedCount = _queuedCount.asStateFlow()
    private var streamJob: Job? = null
    private var pendingCall: FunctionCallRequest? = null
    private var lastPrompt = ""; private var lastSystem = ""

    fun newChat() { _conversation.value = Conversation(UUID.randomUUID().toString(), "New chat", System.currentTimeMillis(), System.currentTimeMillis()) }
    fun load(id: String) { viewModelScope.launch { _conversation.value = repo.getConversations().firstOrNull { it.id == id } } }

    /** Called when the chat screen opens: refresh connectivity + flush queued messages. */
    fun checkConnectivityAndFlush(context: Context, settings: AppSettings) {
        viewModelScope.launch {
            val online = NetworkMonitor.isOnline(context)
            _isOffline.value = !online
            _queuedCount.value = repo.getQueuedMessages().size
            if (online) flushQueue(context, settings)
        }
    }

    fun send(context: Context, text: String, images: List<Bitmap>, settings: AppSettings) {
        if (text.isBlank() && images.isEmpty()) return
        val conv = _conversation.value ?: Conversation(UUID.randomUUID().toString(), text.take(40).ifBlank { "Image chat" }, System.currentTimeMillis(), System.currentTimeMillis()).also { _conversation.value = it }
        val lang = LanguageDetector.detect(text)
        val userMsg = ChatMessage(UUID.randomUUID().toString(), "user", text, System.currentTimeMillis(), images.size, lang.name)
        val withUser = conv.copy(messages = conv.messages + userMsg, updatedMs = System.currentTimeMillis(), title = if (conv.messages.isEmpty()) text.take(40) else conv.title)
        _conversation.value = withUser; _error.value = null
        viewModelScope.launch { repo.upsertConversation(withUser) }

        // (1) Voice / device command — works ONLINE and OFFLINE, no LLM needed.
        if (images.isEmpty() && text.isNotBlank()) {
            val command = VoiceCommandParser.parse(text)
            if (command != VoiceCommand.Unknown) {
                showCommandConfirm(command)
                viewModelScope.launch { repo.upsertConversation(_conversation.value ?: withUser) }
                return
            }
        }

        val online = NetworkMonitor.isOnline(context)
        _isOffline.value = !online
        if (!online) {
            handleOffline(text, settings)
            return
        }
        // Online: flush anything queued while offline, then stream the reply.
        viewModelScope.launch { flushQueue(context, settings) }
        streamOnline(context, text, images, settings, lang)
    }

    /** Transcribed voice note -> normal chat send. */
    fun sendTranscribed(context: Context, transcript: String, settings: AppSettings) {
        send(context, transcript, emptyList(), settings)
    }

    private fun handleOffline(text: String, settings: AppSettings) {
        viewModelScope.launch {
            val notes = repo.getNotes()
            val result = offlineEngine.answer(text, notes)
            if (result != null) {
                result.noteToSave?.let { repo.saveNote(it) }
                result.reminderToSave?.let { repo.saveReminder(it) }
                appendAi("📴 Offline — ${result.reply}")
            } else {
                // Not answerable offline: queue it for when internet returns.
                repo.queueMessage(text)
                _queuedCount.value = repo.getQueuedMessages().size
                appendAi(
                    "📴 Offline আছি — এই প্রশ্নের উত্তর offline দিতে পারবো না।\n" +
                        "মেসেজটা save করে রাখলাম, internet ফিরলেই automatically পাঠিয়ে উত্তর দেবো।\n" +
                        "Offline-এ যা পারি: অঙ্ক, সময়/তারিখ, unit convert, note/reminder, আর ফোন control (WhatsApp খোলা, কল করা, অ্যাপ খোলা)।",
                )
            }
            _conversation.value?.let { repo.upsertConversation(it) }
        }
    }

    private suspend fun flushQueue(context: Context, settings: AppSettings) {
        val queued = repo.getQueuedMessages()
        if (queued.isEmpty()) return
        repo.clearQueuedMessages()
        _queuedCount.value = 0
        for (q in queued) {
            runCatching {
                val memories = if (settings.memoryEnabled) repo.getMemories().map { it.text } else emptyList()
                val system = SystemPrompt.forChat(LanguageDetector.detect(q), memories, settings.mood)
                var full = ""
                service.generateTextStream(q, system, emptyList(), emptyList()).collect { chunk -> full += chunk }
                appendAi(full.ifBlank { "উত্তর পেলাম না — আবার চেষ্টা করো।" })
            }.onFailure { appendAi("Queued মেসেজ \"$q\" পাঠাতে পারলাম না: ${friendlyError(it)}") }
        }
        _conversation.value?.let { repo.upsertConversation(it) }
    }

    private fun streamOnline(context: Context, text: String, images: List<Bitmap>, settings: AppSettings, lang: UserLanguage) {
        _isGenerating.value = true
        val conv = _conversation.value ?: return
        streamJob = viewModelScope.launch {
            runCatching {
                val memories = if (settings.memoryEnabled) repo.getMemories().map { it.text } else emptyList()
                val system = SystemPrompt.forChat(lang, memories, settings.mood)
                lastPrompt = text; lastSystem = system
                val history = conv.messages.dropLast(1).takeLast(20).map { it.role to it.text }
                val prompt = if (text.isBlank()) "Describe this image in detail, including any text visible in it (OCR)." else text
                // Create the empty model message first, then fill it token-by-token.
                val modelId = UUID.randomUUID().toString()
                appendAiWithId(modelId, "")
                var full = ""
                service.generateTextStream(prompt, system, history, images).collect { chunk ->
                    full += chunk
                    updateModelMessage(modelId, full)
                }
                if (full.isBlank()) updateModelMessage(modelId, "উত্তর পেলাম না — আবার চেষ্টা করো।")
            }.onFailure { e ->
                _error.value = friendlyError(e)
            }
            _isGenerating.value = false
            _conversation.value?.let { repo.upsertConversation(it) }
        }
    }

    private fun showCommandConfirm(command: VoiceCommand) {
        val (actionId, title, target, args) = when (command) {
            is VoiceCommand.OpenApp -> Quadruple("open_app", "Open app: ${command.appName}", command.appName, mapOf("app" to command.appName))
            is VoiceCommand.CallContact -> Quadruple("place_call", "Call: ${command.name}", command.name, mapOf("name" to command.name))
            is VoiceCommand.CallNumber -> Quadruple("place_call", "Call: ${command.number}", command.number, mapOf("number" to command.number))
            is VoiceCommand.WhatsAppMessage -> {
                val isNumber = command.target.replace(Regex("[^0-9]"), "").length >= 7
                Quadruple("send_whatsapp", "WhatsApp to ${command.target}", "${command.target}: ${command.message}",
                    if (isNumber) mapOf("number" to command.target, "message" to command.message)
                    else mapOf("name" to command.target, "message" to command.message))
            }
            is VoiceCommand.SendSms -> {
                val isNumber = command.target.replace(Regex("[^0-9]"), "").length >= 7
                Quadruple("send_sms", "SMS to ${command.target}", "${command.target}: ${command.message}",
                    if (isNumber) mapOf("number" to command.target, "message" to command.message)
                    else mapOf("name" to command.target, "message" to command.message))
            }
            is VoiceCommand.OpenSettings -> Quadruple("open_settings", "Open settings: ${command.screen}", command.screen, mapOf("screen" to command.screen))
            is VoiceCommand.Flashlight -> Quadruple("set_flashlight", "Flashlight: ${if (command.on) "ON" else "OFF"}", "", mapOf("on" to command.on.toString()))
            is VoiceCommand.OpenContact -> Quadruple("open_contact", "Open contact: ${command.name}", command.name, mapOf("name" to command.name))
            VoiceCommand.Unknown -> return
        }
        pendingCall = FunctionCallRequest(actionId, args, title)
        _pending.value = PendingDeviceAction(
            UUID.randomUUID().toString(), actionId, title, target,
            DeviceActionPolicy.permissionText(actionId),
            "Runs only after you tap Confirm. WhatsApp/SMS open pre-filled — you tap Send there.",
            DeviceActionPolicy.classify(actionId), args,
        )
    }

    private data class Quadruple(val a: String, val b: String, val c: String, val d: Map<String, String>)

    fun confirmPending(context: Context) {
        val p = _pending.value ?: return; val call = pendingCall ?: return
        _pending.value = null; _isGenerating.value = true
        viewModelScope.launch {
            val resultText = when (call.name) {
                "create_note" -> { repo.saveNote(NoteItem(UUID.randomUUID().toString(), call.args["title"] ?: "Note", call.args["body"] ?: "", System.currentTimeMillis())); "Note created." }
                "create_reminder" -> "Reminder details were not auto-scheduled: please confirm the exact date/time in Notes > Reminders before Arafat AI schedules it. Arafat AI never guesses dates."
                else -> DeviceActionExecutor.execute(context, call.name, call.args).getOrElse { "Failed: ${it.message}" }.toString()
            }
            runCatching { appendAi(service.sendFunctionResponse(call.name, resultText, lastPrompt, lastSystem)) }.onFailure { appendAi(resultText) }
            _isGenerating.value = false; _conversation.value?.let { repo.upsertConversation(it) }
        }
    }
    fun cancelPending() { _pending.value = null; pendingCall = null; viewModelScope.launch { appendAi("Cancelled. That device action was not run.") } }
    fun retry(context: Context, settings: AppSettings) { val lastUser = _conversation.value?.messages?.lastOrNull { it.role == "user" } ?: return; send(context, lastUser.text, emptyList(), settings) }
    fun stop() { streamJob?.cancel(); _isGenerating.value = false }

    private fun appendAi(text: String) {
        val c = _conversation.value ?: return
        _conversation.value = c.copy(messages = c.messages + ChatMessage(UUID.randomUUID().toString(), "model", text, System.currentTimeMillis()), updatedMs = System.currentTimeMillis())
    }
    private fun appendAiWithId(id: String, text: String) {
        val c = _conversation.value ?: return
        _conversation.value = c.copy(messages = c.messages + ChatMessage(id, "model", text, System.currentTimeMillis()), updatedMs = System.currentTimeMillis())
    }
    private fun updateModelMessage(id: String, text: String) {
        val c = _conversation.value ?: return
        _conversation.value = c.copy(messages = c.messages.map { if (it.id == id) it.copy(text = text) else it }, updatedMs = System.currentTimeMillis())
    }
}
