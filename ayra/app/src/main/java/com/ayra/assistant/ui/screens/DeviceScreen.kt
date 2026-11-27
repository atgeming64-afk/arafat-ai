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
import androidx.navigation.NavController
import com.ayra.assistant.data.model.PendingDeviceAction
import com.ayra.assistant.data.repository.AyraRepository
import com.ayra.assistant.device.DeviceActionExecutor
import com.ayra.assistant.device.DeviceActionPolicy
import com.ayra.assistant.ui.components.DeviceActionDialog
import java.util.UUID
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun DeviceScreen(nav: NavController, repo: AyraRepository) {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<PendingDeviceAction?>(null) }; var result by remember { mutableStateOf<String?>(null) }
    val actions = listOf(
        Triple("open_app", "Open WhatsApp", mapOf("app" to "whatsapp")), Triple("open_app", "Open Facebook", mapOf("app" to "facebook")),
        Triple("open_app", "Open Instagram", mapOf("app" to "instagram")), Triple("open_app", "Open YouTube", mapOf("app" to "youtube")),
        Triple("open_app", "Open Camera", mapOf("app" to "camera")), Triple("open_app", "Open Contacts", mapOf("app" to "contacts")),
        Triple("open_settings", "Open Wi-Fi settings", mapOf("screen" to "wifi")), Triple("open_settings", "Open Bluetooth settings", mapOf("screen" to "bluetooth")),
        Triple("open_settings", "Open Display settings", mapOf("screen" to "display")), Triple("open_settings", "Open Sound settings", mapOf("screen" to "sound")),
        Triple("set_flashlight", "Flashlight ON", mapOf("on" to "true")), Triple("set_flashlight", "Flashlight OFF", mapOf("on" to "false")),
        Triple("adjust_media_volume", "Media volume up", mapOf("direction" to "up")), Triple("adjust_media_volume", "Media volume down", mapOf("direction" to "down")),
    )
    pending?.let { DeviceActionDialog(it, onConfirm = { val p = it; pending = null; result = DeviceActionExecutor.execute(context, p.actionId, p.args).getOrElse { e -> "Failed: ${e.message}" }.toString() }, onCancel = { pending = null; result = "Cancelled. Nothing was run." }) }
    Scaffold(topBar = { TopAppBar(title = { Text("Device Control Center") }, navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } }) }) { pad ->
        LazyColumn(Modifier.padding(pad).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Text("Safe allowlist only. Every tap below shows a confirmation dialog first. Calls, WhatsApp and SMS are allowed too — but only after you confirm, and WhatsApp/SMS open pre-filled: YOU tap Send in that app, nothing is sent silently. Arafat AI never deletes files, moves money, buys anything, or changes passwords/security settings."); result?.let { Text(it, style = MaterialTheme.typography.bodyMedium) } }
            items(actions) { (id, label, args) ->
                Card(Modifier.fillMaxWidth(), onClick = { pending = PendingDeviceAction(UUID.randomUUID().toString(), id, label, args.values.joinToString(", "), DeviceActionPolicy.permissionText(id), "Runs only after you confirm.", DeviceActionPolicy.classify(id), args) }) {
                    Column(Modifier.padding(16.dp)) { Text(label, style = MaterialTheme.typography.titleMedium); Text("Risk: ${DeviceActionPolicy.classify(id)} • ${DeviceActionPolicy.permissionText(id)}", style = MaterialTheme.typography.bodySmall) }
                }
            }
            item { Text("AccessibilityService is deliberately NOT used in Arafat AI v1: every action above is possible with ordinary Android APIs/intents. Adding it later would need a Play-policy review, prominent disclosure and a separate disable switch (see SETUP.md).", style = MaterialTheme.typography.bodySmall) }
        }
    }
}
