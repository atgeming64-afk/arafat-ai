package com.ayra.assistant.ui.screens
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.ayra.assistant.data.model.AppSettings
import com.ayra.assistant.data.repository.AyraRepository
import com.ayra.assistant.notifications.ReminderScheduler
import com.ayra.assistant.ui.components.EmptyState
import com.ayra.assistant.ui.viewmodel.MemoryViewModel
import com.ayra.assistant.ui.viewmodel.simpleFactory
import com.ayra.assistant.ui.viewmodel.NotesViewModel
import java.text.SimpleDateFormat
import java.util.*
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun MemoryScreen(nav: NavController, repo: AyraRepository, settings: AppSettings) {
    val vm: MemoryViewModel = viewModel(factory = simpleFactory { MemoryViewModel(repo) }); val items by vm.items.collectAsState(); var text by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.refresh() }
    Scaffold(topBar = { TopAppBar(title = { Text("Personal Memory") }, navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } }) }) { pad ->
        Column(Modifier.padding(pad).padding(12.dp)) {
            Text("Arafat AI stores only memories you approve here. No passwords or secrets, ever. Turn memory off in Settings to stop using it in chats."); Spacer(Modifier.height(8.dp))
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Add an approved memory, e.g. 'I prefer Banglish replies'") })
            Button(onClick = { if (text.isNotBlank()) { vm.add(text); text = "" } }, Modifier.padding(top = 8.dp)) { Text("Save memory") }
            TextButton(onClick = { vm.clear() }) { Text("Clear all memories") }
            LazyColumn { items(items) { m -> Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) { Row(Modifier.padding(12.dp)) { Text(m.text, Modifier.weight(1f)); IconButton(onClick = { vm.delete(m.id) }) { Icon(Icons.Default.Delete, "Delete") } } } } }
            if (items.isEmpty()) EmptyState("No memories yet", "Approved preferences, recurring instructions and project context will appear here.")
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun NotesScreen(nav: NavController, repo: AyraRepository) {
    val context = LocalContext.current; val vm: NotesViewModel = viewModel(factory = simpleFactory { NotesViewModel(repo) })
    val notes by vm.notes.collectAsState(); val rems by vm.reminders.collectAsState()
    var title by remember { mutableStateOf("") }; var body by remember { mutableStateOf("") }; var remTitle by remember { mutableStateOf("") }; var remMinutes by remember { mutableStateOf("60") }
    LaunchedEffect(Unit) { vm.refresh() }
    Scaffold(topBar = { TopAppBar(title = { Text("Notes & Reminders") }, navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } }) }) { pad ->
        LazyColumn(Modifier.padding(pad).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Text("Reminders: if a spoken time is ambiguous, Arafat AI asks you to clarify before scheduling — it never guesses a date."); OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Note title") }); OutlinedTextField(body, { body = it }, Modifier.fillMaxWidth(), label = { Text("Note body") }); Button(onClick = { if (title.isNotBlank()) { vm.saveNote(title, body); title = ""; body = "" } }) { Text("Save note") } }
            items(notes) { n -> Card(Modifier.fillMaxWidth()) { Row(Modifier.padding(12.dp)) { Column(Modifier.weight(1f)) { Text(n.title, style = MaterialTheme.typography.titleMedium); Text(n.body) }; IconButton(onClick = { vm.deleteNote(n.id) }) { Icon(Icons.Default.Delete, "Delete") } } } }
            item { Divider(); Text("New reminder (minutes from now — pick an exact time in a future version's date picker; v1 uses a clear minutes field so nothing is guessed)"); OutlinedTextField(remTitle, { remTitle = it }, Modifier.fillMaxWidth(), label = { Text("Reminder title") }); OutlinedTextField(remMinutes, { remMinutes = it }, Modifier.fillMaxWidth(), label = { Text("Minutes from now") }); Button(onClick = { val mins = remMinutes.toLongOrNull() ?: 60L; val trigger = System.currentTimeMillis() + mins * 60_000; val workId = ReminderScheduler.schedule(context, remTitle, trigger); vm.saveReminder(remTitle, trigger, workId); remTitle = "" }) { Text("Schedule reminder") } }
            items(rems) { r -> Card(Modifier.fillMaxWidth()) { Row(Modifier.padding(12.dp)) { Column(Modifier.weight(1f)) { Text(r.title); Text(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(r.triggerMs)) + if (r.done) " • Done" else "") }; Checkbox(checked = r.done, onCheckedChange = { vm.toggleReminder(r) }); IconButton(onClick = { vm.deleteReminder(r.id) }) { Icon(Icons.Default.Delete, "Delete") } } } }
        }
    }
}
