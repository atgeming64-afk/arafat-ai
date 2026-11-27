package com.ayra.assistant.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.ayra.assistant.ai.DirectGeminiService
import com.ayra.assistant.ai.FirebaseGeminiService
import com.ayra.assistant.ai.SpeechTranscriber
import com.ayra.assistant.ai.backend.BackendGeminiService
import com.ayra.assistant.core.NetworkMonitor
import com.ayra.assistant.core.SystemPrompt
import com.ayra.assistant.data.local.ApiKeyStore
import com.ayra.assistant.data.model.AppSettings
import com.ayra.assistant.data.repository.AyraRepository
import com.ayra.assistant.ui.components.*
import com.ayra.assistant.ui.navigation.Routes
import com.ayra.assistant.ui.theme.ArafatAiAvatar
import com.ayra.assistant.ui.theme.ArafatAiWordmark
import com.ayra.assistant.ui.viewmodel.ChatViewModel
import com.ayra.assistant.ui.viewmodel.simpleFactory
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

/**
 * Arafat AI v3 — Chat (home).
 * WhatsApp-like bubbles, streaming replies (no "thinking…" wait — the first
 * token appears immediately), offline banner + queue, quick-action chips,
 * hold-to-record voice button, image modes (Describe / OCR / Scene).
 * Service priority: Direct Gemini (2 keys) > Backend URL > Firebase.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(nav: NavController, repo: AyraRepository, settings: AppSettings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyStore = remember { ApiKeyStore(context) }
    // Service key: recreates the ViewModel when the connection mode changes
    // (e.g. after the user saves a key and comes back from API Keys).
    val serviceKey = when {
        keyStore.hasAnyKey() -> "direct"
        settings.backendUrl.isNotBlank() -> "backend"
        else -> "firebase"
    }
    val service = remember(serviceKey) {
        when (serviceKey) {
            "direct" -> DirectGeminiService(keyStore)
            "backend" -> BackendGeminiService(settings.backendUrl)
            else -> FirebaseGeminiService(settings.textModel)
        }
    }
    val vm: ChatViewModel = viewModel(key = serviceKey, factory = simpleFactory { ChatViewModel(repo, service) })
    val conv by vm.conversation.collectAsState()
    val generating by vm.isGenerating.collectAsState()
    val error by vm.error.collectAsState()
    val pending by vm.pending.collectAsState()
    val isOffline by vm.isOffline.collectAsState()
    val queuedCount by vm.queuedCount.collectAsState()
    var input by remember { mutableStateOf("") }
    var attached by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var imageMode by remember { mutableStateOf("describe") }
    var speakReplies by remember { mutableStateOf(false) }
    var transcribing by remember { mutableStateOf(false) }
    val tts = remember { com.ayra.assistant.ai.TtsFallback(context) }
    DisposableEffect(Unit) { onDispose { tts.shutdown() } }
    val lastModelText = conv?.messages?.lastOrNull { it.role == "model" }?.text
    LaunchedEffect(lastModelText) { if (speakReplies && lastModelText != null) tts.speak(lastModelText, lastModelText.any { it in 'ঀ'..'৿' }) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(4)) { uris -> attached = uris }
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(Unit) {
        if (conv == null) vm.newChat()
        vm.checkConnectivityAndFlush(context, settings)
    }
    pending?.let { DeviceActionDialog(it, onConfirm = { vm.confirmPending(context) }, onCancel = { vm.cancelPending() }) }

    fun sendCurrent() {
        val modePrefix = when (imageMode) {
            "ocr" -> "Read all text visible in this image (OCR), exactly as written. "
            "scene" -> "Describe the scene, people, objects and mood in this image. "
            else -> "Describe this image in detail. "
        }
        val text = if (attached.isNotEmpty() && input.isBlank()) modePrefix.trim() else if (attached.isNotEmpty()) "$modePrefix$input" else input
        val bitmaps = attached.mapNotNull { uri -> context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } }
        vm.send(context, text, bitmaps, settings)
        input = ""; attached = emptyList()
    }

    fun sendVoiceFile(file: File) {
        transcribing = true
        scope.launch {
            val transcript = runCatching {
                if (service is DirectGeminiService && NetworkMonitor.isOnline(context)) {
                    service.transcribeAudio(file.readBytes(), "audio/mp4")
                } else {
                    SpeechTranscriber.transcribe(context, "bn-BD") ?: SpeechTranscriber.transcribe(context, "en-US")
                }
            }.getOrNull()?.trim()
            transcribing = false
            if (!transcript.isNullOrBlank()) vm.sendTranscribed(context, transcript, settings)
        }
    }

    Scaffold(topBar = {
        TopAppBar(title = { ArafatAiWordmark(speaking = generating) }, actions = {
            IconButton(onClick = { nav.navigate(Routes.VOICE_RECORD) }) { Icon(Icons.Default.Mic, "Voice Record") }
            IconButton(onClick = { nav.navigate(Routes.HISTORY) }) { Icon(Icons.Default.History, "History") }
            IconButton(onClick = { vm.newChat() }) { Icon(Icons.Default.Add, "New chat") }
            IconButton(onClick = { nav.navigate(Routes.SETTINGS) }) { Icon(Icons.Default.Settings, "Settings") }
        })
    }, floatingActionButton = {
        ExtendedFloatingActionButton(onClick = { nav.navigate(Routes.LIVE) }, icon = { Icon(Icons.Default.Call, null) }, text = { Text("Live Call") })
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (isOffline) {
                Card(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        "📴 Offline mode — chat only (অঙ্ক, সময়, note, ফোন control)।" +
                            if (queuedCount > 0) " $queuedCount টা মেসেজ queue-তে আছে — internet ফিরলে পাঠানো হবে।" else " Live call, ছবি বোঝা আর advanced কাজের জন্য online লাগবে।",
                        Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusChip(if (generating) "Replying…" else if (isOffline) "Offline — chat only" else "Arafat AI ready", !isOffline)
                AssistChip(onClick = { nav.navigate(Routes.CAMERA) }, label = { Text("Camera") })
                AssistChip(onClick = { nav.navigate(Routes.DEVICE) }, label = { Text("Device") })
                AssistChip(onClick = { nav.navigate(Routes.SETTINGS) }, label = { Text("Mood: ${SystemPrompt.moodById(settings.mood).label}") })
                AssistChip(onClick = { speakReplies = !speakReplies }, label = { Text(if (speakReplies) "TTS: ON" else "TTS: OFF") })
            }
            val messages = conv?.messages ?: emptyList()
            if (messages.isEmpty()) {
                Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    ArafatAiAvatar(size = 96, speaking = false)
                    Spacer(Modifier.height(16.dp))
                    Text("Hi Arafat, আমি আছি তো", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "বাংলা, English বা Banglish — যেভাবে বলো, সেভাবেই উত্তর দেবো। Live call, voice note, ছবি — সব পারি।",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(onClick = { vm.send(context, "WhatsApp kholo", emptyList(), settings) }, label = { Text("WhatsApp kholo") })
                        AssistChip(onClick = { vm.send(context, "Aaj ki bar?", emptyList(), settings) }, label = { Text("Aaj ki bar?") })
                        AssistChip(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, label = { Text("Image bujhao") })
                    }
                }
            } else {
                val listState = rememberLazyListState()
                LaunchedEffect(messages.size) { if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1) }
                LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp), state = listState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(messages, key = { it.id }) { m ->
                        val isUser = m.role == "user"
                        Row(
                            Modifier.fillMaxWidth().animateItemPlacement(),
                            horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
                            verticalAlignment = Alignment.Top,
                        ) {
                            if (!isUser) { ArafatAiAvatar(size = 32); Spacer(Modifier.width(6.dp)) }
                            Card(
                                shape = RoundedCornerShape(18.dp, 18.dp, if (isUser) 4.dp else 18.dp, if (isUser) 18.dp else 4.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                ),
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(m.text)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(m.timestampMs)), style = MaterialTheme.typography.labelSmall)
                                        if (!isUser) { TextButton(onClick = { clipboard.setText(AnnotatedString(m.text)) }) { Text("Copy") } }
                                    }
                                }
                            }
                        }
                    }
                    if (transcribing) item { Text("🎙️ Voice শুনছি…", style = MaterialTheme.typography.bodySmall) }
                }
            }
            error?.let { ErrorBox(it) { val last = conv?.messages?.lastOrNull { m -> m.role == "user" }; if (last != null) vm.send(context, last.text, emptyList(), settings) } }
            if (attached.isNotEmpty()) {
                Column(Modifier.padding(horizontal = 12.dp)) {
                    Text("${attached.size} image(s) attached — Send চাপলেই পাঠানো হবে।", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        for ((mode, label) in listOf("describe" to "বর্ণনা", "ocr" to "OCR (লেখা পড়ো)", "scene" to "দৃশ্য")) {
                            FilterChip(selected = imageMode == mode, onClick = { imageMode = mode }, label = { Text(label) })
                        }
                        TextButton(onClick = { attached = emptyList() }) { Text("Remove") }
                    }
                    Text("ছবি বোঝার জন্য online লাগবে।", style = MaterialTheme.typography.labelSmall)
                }
            }
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Icon(Icons.Default.Image, "Gallery") }
                IconButton(onClick = { nav.navigate(Routes.CAMERA) }) { Icon(Icons.Default.CameraAlt, "Camera") }
                OutlinedTextField(value = input, onValueChange = { input = it }, modifier = Modifier.weight(1f), placeholder = { Text("Message Arafat AI…") }, shape = RoundedCornerShape(24.dp), minLines = 1, maxLines = 4)
                Spacer(Modifier.width(4.dp))
                if (generating) IconButton(onClick = { vm.stop() }) { Icon(Icons.Default.Stop, "Stop") }
                else IconButton(onClick = { sendCurrent() }) { Icon(Icons.Default.Send, "Send") }
                VoiceRecordButton(onSend = { sendVoiceFile(it) }, modifier = Modifier.padding(start = 2.dp))
            }
            Text(
                if (serviceKey == "direct") "Direct Gemini mode — key শুধু তোমার ফোনে encrypted থাকে।"
                else if (serviceKey == "backend") "Backend mode — Settings > API Keys থেকে Direct mode-এ যাও।"
                else "Firebase mode — Settings > API Keys-এ key বসিয়ে Direct mode চালু করো (google-services.json ছাড়াই চলবে)।",
                Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.labelSmall,
            )
            if (speakReplies) Text("Device TTS fallback is ON: replies are spoken by your phone's built-in voice, NOT by Arafat AI's Live voice. Turn it off to read replies silently.", Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.labelSmall)
        }
    }
}
