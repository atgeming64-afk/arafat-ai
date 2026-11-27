package com.ayra.assistant.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.ayra.assistant.data.local.ApiKeyStore
import com.ayra.assistant.data.model.AppSettings
import com.ayra.assistant.ui.navigation.Routes
import com.ayra.assistant.ui.viewmodel.LocalApiKeyViewModel
import com.ayra.assistant.ui.viewmodel.simpleFactory

/**
 * Arafat AI v3 — API Keys (DIRECT mode, 2 slots, on-device only).
 * Paste your Gemini key from Google AI Studio here. Keys are stored ONLY in
 * EncryptedSharedPreferences on this phone — never in chat, logs, files or
 * the APK. The screen shows only the masked form (••••••••ab12).
 * No Firebase google-services.json is needed for direct mode.
 * (The old v1.1 backend key manager still exists for the Cloud Run backend
 * when a backend URL is set in Settings — it is optional, not required.)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApiKeyManagerScreen(nav: NavController, settings: AppSettings) {
    val context = LocalContext.current
    val vm: LocalApiKeyViewModel = viewModel(factory = simpleFactory { LocalApiKeyViewModel(ApiKeyStore(context)) })
    val slot1Masked by vm.slot1Masked.collectAsState()
    val slot2Masked by vm.slot2Masked.collectAsState()
    val slot1Configured by vm.slot1Configured.collectAsState()
    val slot2Configured by vm.slot2Configured.collectAsState()
    val message by vm.message.collectAsState()
    val testing by vm.testing.collectAsState()
    val drafts by vm.drafts.collectAsState()
    val show by vm.show.collectAsState()

    Scaffold(topBar = {
        TopAppBar(title = { Text("API Keys — Direct Mode") }, navigationIcon = {
            IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") }
        })
    }) { pad ->
        LazyColumn(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Text("তোমার Gemini API key", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Google AI Studio (aistudio.google.com) থেকে key নিয়ে এখানে বসাও। Key 1 main, Key 2 backup — একটা fail করলে (quota/invalid) অন্যটা automatically ব্যবহার হবে। Key শুধু তোমার ফোনে encrypted থাকে, চ্যাটে বা কোথাও পাঠানো হয় না।",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "কীভাবে key নেবে: aistudio.google.com → Get API key → Create API key → copy → এখানে paste → Save → Test।",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (testing) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp)) }
            }
            for (slot in 1..2) {
                val masked = if (slot == 1) slot1Masked else slot2Masked
                val configured = if (slot == 1) slot1Configured else slot2Configured
                val draft = drafts[slot] ?: ""
                item {
                    Card(Modifier.fillMaxWidth(), shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Key ${if (slot == 1) "1 — Main" else "2 — Backup"}", style = MaterialTheme.typography.titleMedium)
                            Text("Saved: $masked  •  ${if (configured) "Configured" else "Not configured"}", style = MaterialTheme.typography.bodySmall)
                            OutlinedTextField(
                                value = draft,
                                onValueChange = { vm.setDraft(slot, it) },
                                Modifier.fillMaxWidth().padding(top = 8.dp),
                                label = { Text("Paste Gemini API key (Key $slot)") },
                                visualTransformation = if (show[slot] == true) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { vm.toggleShow(slot) }) {
                                        Icon(if (show[slot] == true) Icons.Default.VisibilityOff else Icons.Default.Visibility, "Show/hide")
                                    }
                                },
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                                Button(onClick = { vm.save(slot) }, enabled = !testing) { Text(if (configured) "Replace" else "Save") }
                                OutlinedButton(onClick = { vm.test(slot) }, enabled = !testing && configured) { Text("Test") }
                                OutlinedButton(onClick = { vm.delete(slot) }, enabled = !testing && configured) { Text("Delete") }
                            }
                            Text("Save করার পর এই field খালি হয়ে যাবে — শুধু masked রূপই দেখাবে।", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            item {
                Text(
                    "Firebase / backend mode (optional): key ছাড়া Firebase mode ব্যবহার করতে চাইলে google-services.json লাগে (SETUP.md)। Backend URL Settings-এ বসালে পুরনো server-side key manager ব্যবহার হবে — direct mode-এর জন্য এটা লাগে না।",
                    style = MaterialTheme.typography.bodySmall,
                )
                Button(onClick = { nav.navigate(Routes.SETTINGS) }, Modifier.padding(top = 8.dp)) { Text("Open Settings") }
            }
        }
    }
}
