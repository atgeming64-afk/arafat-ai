package com.ayra.assistant.ui.screens
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.google.firebase.auth.FirebaseAuth
import com.ayra.assistant.core.VoicePresets
import com.ayra.assistant.data.local.SettingsStore
import com.ayra.assistant.data.model.AppSettings
import com.ayra.assistant.data.repository.AyraRepository
import com.ayra.assistant.ui.components.EmptyState
import com.ayra.assistant.ui.navigation.Routes
import com.ayra.assistant.ui.viewmodel.HistoryViewModel
import com.ayra.assistant.ui.viewmodel.simpleFactory
import kotlinx.coroutines.launch
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun HistoryScreen(nav: NavController, repo: AyraRepository) {
    val vm: HistoryViewModel = viewModel(factory = simpleFactory { HistoryViewModel(repo) }); val items by vm.items.collectAsState(); val query by vm.query.collectAsState()
    var renaming by remember { mutableStateOf<com.ayra.assistant.data.model.Conversation?>(null) }; var newTitle by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.refresh() }
    Scaffold(topBar = { TopAppBar(title = { Text("Chat History") }, navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } }) }) { pad ->
        Column(Modifier.padding(pad).padding(12.dp)) {
            OutlinedTextField(query, { vm.setQuery(it) }, Modifier.fillMaxWidth(), label = { Text("Search conversations") }, leadingIcon = { Icon(Icons.Default.Search, null) })
            LazyColumn { items(items.filter { it.title.contains(query, ignoreCase = true) || it.messages.any { m -> m.text.contains(query, ignoreCase = true) } }) { c ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp), onClick = { nav.navigate(Routes.CHAT) }) { Row(Modifier.padding(12.dp)) { Column(Modifier.weight(1f)) { Text(c.title, style = MaterialTheme.typography.titleMedium); Text("${c.messages.size} messages") }; IconButton(onClick = { renaming = c; newTitle = c.title }) { Icon(Icons.Default.Edit, "Rename") }; IconButton(onClick = { vm.delete(c.id) }) { Icon(Icons.Default.Delete, "Delete") } } }
            } }
            renaming?.let { c -> AlertDialog(onDismissRequest = { renaming = null }, title = { Text("Rename conversation") }, text = { OutlinedTextField(newTitle, { newTitle = it }, Modifier.fillMaxWidth()) }, confirmButton = { TextButton(onClick = { if (newTitle.isNotBlank()) vm.rename(c.id, newTitle); renaming = null }) { Text("Save") } }, dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } }) }
            if (items.isEmpty()) EmptyState("No conversations yet", "Your chats will appear here. Rename and delete are on each card.")
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun VoiceSettingsScreen(nav: NavController, store: SettingsStore, settings: AppSettings) {
    // Arafat AI v3: TWO selectable soft voices — Aira (আইরা, Sulafat, Warm) and Ahir (আহির, Algieba, Deep).
    // Tap a voice to select it (saved in SettingsStore), then Preview to hear it in a
    // short Live session. Tap Disconnect to end the preview. The persona is identical
    // for both voices — only the audio timbre changes.
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vm: com.ayra.assistant.ui.viewmodel.LiveViewModel = viewModel(factory = simpleFactory { com.ayra.assistant.ui.viewmodel.LiveViewModel(com.ayra.assistant.ai.LiveServiceFactory.create(context)) })
    val state by vm.state.collectAsState(); val error by vm.error.collectAsState()
    var hasMic by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasMic = it }
    DisposableEffect(Unit) { onDispose { vm.stop() } }
    Scaffold(topBar = { TopAppBar(title = { Text("Arafat AI Voice") }, navigationIcon = { IconButton(onClick = { vm.stop(); nav.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } }) }) { pad ->
        LazyColumn(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text("Choose Arafat AI's voice", style = MaterialTheme.typography.titleMedium); Text("Two soft voices — pick the one that feels right, and switch anytime. Both use the same sweet, soft, caring Arafat AI persona in text chat, Live voice, spoken replies and voice reminders.") }
            items(VoicePresets.ALL) { preset ->
                val selected = settings.voicePresetId == preset.id
                Card(Modifier.fillMaxWidth(), onClick = { scope.launch { store.setVoice(preset.id) } }) {
                    Row(Modifier.padding(16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        RadioButton(selected = selected, onClick = { scope.launch { store.setVoice(preset.id) } })
                        Column(Modifier.padding(start = 8.dp)) {
                            Text(preset.label, style = MaterialTheme.typography.titleMedium)
                            Text("Tone: ${preset.tone} — soft, sweet, warm and gentle.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            item { Text("Honest note: Google/Firebase publish these voices with tone words only (Warm, Deep...) — they do not publish a gender label for any voice. Arafat AI does not claim Google guarantees a gender for either option. Preview each voice below and confirm it sounds soft, sweet, warm and gentle to you. A synthetic voice cannot be guaranteed indistinguishable from a real human.", style = MaterialTheme.typography.bodySmall) }
            item { Text("Persona: sweet, soft, warm, gentle, caring — like a loving companion who is always there for you. Gentle pace, natural pauses, soft intonation. Clear Bengali, fluent English, natural Banglish. Never robotic, harsh or exaggerated; no childish tone and no artificial breath effects. Sweet and caring, never sexual.", style = MaterialTheme.typography.bodySmall) }
            item {
                if (state == com.ayra.assistant.ui.viewmodel.LiveState.LIVE || state == com.ayra.assistant.ui.viewmodel.LiveState.CONNECTING) {
                    Text("Preview is live (${VoicePresets.byId(settings.voicePresetId).label}) — speak, listen to Arafat AI's voice, then tap Disconnect.")
                    Button(onClick = { vm.stop() }, Modifier.padding(top = 8.dp)) { Text("Disconnect preview") }
                } else {
                    Button(onClick = { if (hasMic) vm.start(context, settings.voicePresetId, settings) else micLauncher.launch(Manifest.permission.RECORD_AUDIO) }) { Text(if (hasMic) "Preview selected voice" else "Allow microphone, then Preview") }
                }
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            item { Text("Custom Voice Design: no official Live parameter for custom Voice Design was found in the Firebase Live docs checked, so Arafat AI does not invent one. The persona description is sent as system instruction with the selected voice. If a future model officially supports custom Voice Design, it will be added as a named, documented parameter — not a silent change.", style = MaterialTheme.typography.bodySmall) }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun SettingsScreen(nav: NavController, store: SettingsStore, settings: AppSettings, repo: AyraRepository) {
    val scope = rememberCoroutineScope(); val user = FirebaseAuth.getInstance().currentUser
    Scaffold(topBar = { TopAppBar(title = { Text("Settings") }, navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } }) }) { pad ->
        LazyColumn(Modifier.padding(pad).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text("Connection", style = MaterialTheme.typography.titleMedium); Text("Direct mode (recommended): Settings > API Keys-এ Gemini key বসালেই chat, voice note, image আর Live call — সব চলবে। Firebase লাগে না। Firebase configure করা থাকলে সেটা fallback হিসেবে কাজ করে।"); Text("Signed in as: ${user?.email ?: "Not signed in (local mode — notes, memory and device actions still work)"}") }
            item { Text("Mood", style = MaterialTheme.typography.titleMedium); Text("Arafat AI-র mood বদলাও — persona একই মিষ্টি থাকবে, শুধু focus বদলাবে।", style = MaterialTheme.typography.bodySmall); Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) { com.ayra.assistant.core.SystemPrompt.Mood.entries.forEach { mood -> OutlinedButton(onClick = { scope.launch { store.setMood(mood.id) } }, modifier = Modifier.fillMaxWidth()) { Text("${if (settings.mood == mood.id) "✓ " else ""}${mood.label}") } } } }
            item { Row { Text("Dark theme", Modifier.weight(1f)); Switch(checked = settings.darkTheme, onCheckedChange = { scope.launch { store.setDark(it) } }) } }
            item { Row { Text("Memory enabled", Modifier.weight(1f)); Switch(checked = settings.memoryEnabled, onCheckedChange = { scope.launch { store.setMemory(it) } }) } }
            item { Row { Text("Notifications", Modifier.weight(1f)); Switch(checked = settings.notificationsEnabled, onCheckedChange = { scope.launch { store.setNotif(it) } }) } }
            item { OutlinedTextField(settings.textModel, { scope.launch { store.setTextModel(it) } }, Modifier.fillMaxWidth(), label = { Text("Text model (change only if Firebase Console lists a newer one)") }) }
            item { OutlinedTextField(settings.liveModel, { scope.launch { store.setLiveModel(it) } }, Modifier.fillMaxWidth(), label = { Text("Live model") }) }
            item { OutlinedTextField(settings.backendUrl, { scope.launch { store.setBackendUrl(it) } }, Modifier.fillMaxWidth(), label = { Text("Backend URL (optional Cloud Run) — leave blank for Direct mode") }); Text("This URL is not a secret and is not a key. When set, text chat can use the backend proxy with 3-key failover as a fallback. When blank, Arafat AI uses Direct Gemini mode with your 2 keys.", style = MaterialTheme.typography.bodySmall) }
            item { Button(onClick = { nav.navigate(Routes.API_KEYS) }) { Text("API Keys — Direct Mode (Key 1 / Key 2)") } }
            item { Button(onClick = { nav.navigate(Routes.VOICE) }) { Text("Voice preferences") }; Spacer(Modifier.height(8.dp)); Button(onClick = { nav.navigate(Routes.MEMORY) }) { Text("Personal memory") }; Spacer(Modifier.height(8.dp)); Button(onClick = { nav.navigate(Routes.PRIVACY) }) { Text("Privacy & permissions") }; Spacer(Modifier.height(8.dp)); Button(onClick = { nav.navigate(Routes.ABOUT) }) { Text("About Arafat AI") }; Spacer(Modifier.height(8.dp)); OutlinedButton(onClick = { FirebaseAuth.getInstance().signOut() }) { Text("Sign out") } }
            item { Text("Account deletion: sign out first, then in the Firebase console delete the user, or email the developer address in the Privacy Policy. Arafat AI v1 does not auto-delete server data without a backend — see SETUP.md for the Cloud Function option. Local data can be cleared from Android Settings > Apps > Arafat AI > Storage.", style = MaterialTheme.typography.bodySmall) }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun PrivacyScreen(nav: NavController) {
    Scaffold(topBar = { TopAppBar(title = { Text("Privacy & Permissions") }, navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } }) }) { pad ->
        LazyColumn(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text("What Arafat AI asks for, and why", style = MaterialTheme.typography.titleMedium); Text("Camera — only when you open Camera and tap Start Camera. Microphone — only during a Live session or voice recording you started. Notifications — only for reminders you scheduled. Internet — to reach Gemini in Direct mode. Phone / Contacts / SMS — only when YOU ask Arafat AI to call, WhatsApp or SMS someone, and only after you tap Confirm. Arafat AI never listens or records in the background.") }
            item { Text("Cloud processing", style = MaterialTheme.typography.titleMedium); Text("Chat text, voice notes and images you explicitly send are processed by Gemini in the cloud (Direct mode, with your own API key). They are not sent anywhere else by Arafat AI. Your API keys stay encrypted on this phone only. Firestore stores your conversations, memories, notes and reminder metadata only when you are signed in (Firebase mode).") }
            item { Text("Your controls", style = MaterialTheme.typography.titleMedium); Text("Delete a conversation in History, delete a memory in Personal Memory, delete notes/reminders in Notes, delete an API key in Settings > API Keys, turn memory off in Settings, sign out in Settings. No passwords are ever stored by Arafat AI.") }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun AboutScreen(nav: NavController) {
    Scaffold(topBar = { TopAppBar(title = { Text("About Arafat AI") }, navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } }) }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp)) { Text("Arafat AI — Your Personal AI Companion", style = MaterialTheme.typography.headlineSmall); Spacer(Modifier.height(8.dp)); Text("Version 3.0.0 • Package com.ayra.assistant • Single-activity Kotlin + Jetpack Compose + Material 3 + Direct Gemini (2 keys, no Firebase needed)."); Spacer(Modifier.height(8.dp)); Text("Arafat AI v3: sweet, soft, caring companion persona; two soft voices — Aira (আইরা, Sulafat) and Ahir (আহির, Algieba) — in Voice preferences; 4 moods; offline chat + offline phone control; Live call with background mode and floating bubble; WhatsApp-style voice notes; image understanding (online). Arafat AI is a personal assistant, not a medical, legal or financial professional. Verify important facts before acting on them.") }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun AuthScreen(nav: NavController) {
    Scaffold(topBar = { TopAppBar(title = { Text("Sign in") }, navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } }) }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp)) { Text("Google Sign-In is configured in code via Firebase Auth + Google Sign-In, but it requires a Web client ID from your Firebase project (SETUP.md step 4). Until you add that ID, Arafat AI runs in local mode and every local feature works. Do not paste any client secret into the app."); Spacer(Modifier.height(8.dp)); Button(onClick = { nav.popBackStack() }) { Text("Continue in local mode") } }
    }
}
