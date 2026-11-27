package com.ayra.assistant.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.ayra.assistant.ai.DirectGeminiService
import com.ayra.assistant.ai.FirebaseGeminiService
import com.ayra.assistant.data.local.ApiKeyStore
import com.ayra.assistant.data.model.AppSettings
import com.ayra.assistant.data.repository.AyraRepository
import com.ayra.assistant.ui.components.VoiceRecordButton
import com.ayra.assistant.ui.components.WaveformBars
import com.ayra.assistant.ui.theme.ArafatAiAvatar
import com.ayra.assistant.ui.theme.GlassCard
import com.ayra.assistant.ui.viewmodel.VoiceNoteState
import com.ayra.assistant.ui.viewmodel.VoiceRecordViewModel
import com.ayra.assistant.ui.viewmodel.simpleFactory

/**
 * Arafat AI v3 — Voice Record tab (WhatsApp-style).
 * Hold the mic, speak, release to send. The transcript + Arafat AI's reply
 * appear below as a voice-note thread. Voice transcription needs online;
 * offline the screen says so and does not fake a transcript.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceRecordScreen(nav: NavController, repo: AyraRepository, settings: AppSettings) {
    val context = LocalContext.current
    val keyStore = remember { ApiKeyStore(context) }
    val service = remember {
        if (keyStore.hasAnyKey()) DirectGeminiService(keyStore)
        else FirebaseGeminiService(settings.textModel)
    }
    val vm: VoiceRecordViewModel = viewModel(factory = simpleFactory { VoiceRecordViewModel(service) })
    val notes by vm.notes.collectAsState()
    val busy by vm.busy.collectAsState()
    var hasMic by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasMic = it }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Voice Record") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } },
        )
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArafatAiAvatar(size = 56, speaking = busy)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Arafat AI-কে ভয়েস পাঠাও", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "মাইক চেপে ধরে বলো, ছেড়ে দিলে পাঠানো হবে — WhatsApp-এর মতো।",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (!keyStore.hasAnyKey()) {
                Text(
                    "Online voice-এর জন্য Settings > API Keys-এ Gemini key বসাতে হবে। Offline-এ voice transcribe করা যায় না।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            Spacer(Modifier.height(12.dp))
            if (notes.isEmpty()) {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text("এখনো কোনো voice note নেই।")
                    Text(
                        "যেমন বলতে পারো: \"আমার জন্য একটা study plan বানাও\" বা \"WhatsApp খোলো\"।",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(notes) { n ->
                        GlassCard(Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Mic, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Voice note", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                if (n.state == VoiceNoteState.TRANSCRIBING || n.state == VoiceNoteState.REPLYING) WaveformBars()
                            }
                            Spacer(Modifier.height(6.dp))
                            when (n.state) {
                                VoiceNoteState.TRANSCRIBING -> Text("Transcribing…")
                                VoiceNoteState.REPLYING -> {
                                    Text("তুমি বললে: ${n.transcript}")
                                    Text("Replying…", style = MaterialTheme.typography.bodySmall)
                                }
                                VoiceNoteState.DONE -> {
                                    Text("তুমি বললে: ${n.transcript}")
                                    Spacer(Modifier.height(4.dp))
                                    Text("Arafat AI: ${n.reply}")
                                }
                                VoiceNoteState.ERROR -> Text(n.note.ifBlank { "ভয়েসটা বোঝা যায়নি।" }, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (!hasMic) {
                    Button(onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }) {
                        Text("Allow microphone")
                    }
                } else {
                    VoiceRecordButton(
                        onSend = { file -> vm.sendVoiceNote(context, file, settings) },
                        enabled = !busy,
                    )
                }
            }
            Text(
                "Hold to record • Release to send • X = cancel",
                Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
