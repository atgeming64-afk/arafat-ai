package com.ayra.assistant.ui.components
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ayra.assistant.data.model.PendingDeviceAction
@Composable fun StatusChip(text: String, ok: Boolean) {
    AssistChip(onClick = {}, label = { Text(text) }, colors = AssistChipDefaults.assistChipColors(containerColor = if (ok) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer))
}
@Composable fun AyraButton(text: String, onClick: () -> Unit, enabled: Boolean = true) { Button(onClick, Modifier.height(52.dp), enabled = enabled, shape = RoundedCornerShape(16.dp)) { Text(text) } }
@Composable fun DeviceActionDialog(action: PendingDeviceAction, onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(onDismissRequest = onCancel, title = { Text("Confirm device action") },
        text = { Column { Text("Action: ${action.title}"); Spacer(Modifier.height(8.dp)); Text("Target: ${action.target}"); Text("Permission: ${action.permission}"); Text("Effect: ${action.effect}"); Text("Risk: ${action.risk}"); Spacer(Modifier.height(8.dp)); Text("Arafat AI will only run this after you tap Confirm. Tap Cancel to stop it.") } },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Confirm") } }, dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } })
}
@Composable fun EmptyState(title: String, body: String) { Column(Modifier.fillMaxWidth().padding(24.dp)) { Text(title, style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(8.dp)); Text(body, style = MaterialTheme.typography.bodyMedium) } }
@Composable fun ErrorBox(message: String, onRetry: (() -> Unit)? = null) { Card(Modifier.fillMaxWidth().padding(8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) { Column(Modifier.padding(16.dp)) { Text(message); if (onRetry != null) { Spacer(Modifier.height(8.dp)); TextButton(onClick = onRetry) { Text("Retry") } } } } }
