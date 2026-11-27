package com.ayra.assistant.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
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
import com.ayra.assistant.ai.LiveServiceFactory
import com.ayra.assistant.data.model.AppSettings
import com.ayra.assistant.data.repository.AyraRepository
import com.ayra.assistant.service.FloatingBubbleService
import com.ayra.assistant.service.LiveCallService
import com.ayra.assistant.ui.components.DeviceActionDialog
import com.ayra.assistant.ui.components.ErrorBox
import com.ayra.assistant.ui.navigation.Routes
import com.ayra.assistant.ui.theme.ArafatAiAvatar
import com.ayra.assistant.ui.viewmodel.LiveState
import com.ayra.assistant.ui.viewmodel.LiveViewModel
import com.ayra.assistant.ui.viewmodel.simpleFactory

/**
 * Arafat AI v3 — Live Call.
 * Pulsing avatar orb while speaking/listening, Stop button (real barge-in:
 * ends the session immediately — the official Live SDK has no native
 * interruption, so Stop + Reconnect is the honest control), background call
 * via foreground service when minimised, and an optional floating bubble
 * (tap = mute, double-tap = reopen app, long-press = end call).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveScreen(nav: NavController, repo: AyraRepository, settings: AppSettings) {
    val context = LocalContext.current
    val vm: LiveViewModel = viewModel(factory = simpleFactory { LiveViewModel(LiveServiceFactory.create(context)) })
    val state by vm.state.collectAsState(); val seconds by vm.seconds.collectAsState(); val muted by vm.muted.collectAsState(); val error by vm.error.collectAsState(); val pending by vm.pending.collectAsState()
    var hasMic by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasMic = it }
    var bubbleOn by remember { mutableStateOf(false) }

    fun startCall() {
        if (!hasMic) { micLauncher.launch(Manifest.permission.RECORD_AUDIO); return }
        vm.start(context, settings.voicePresetId, settings)
        LiveCallService.start(context)
        if (bubbleOn && FloatingBubbleService.canDrawOverlays(context)) FloatingBubbleService.start(context)
    }
    fun endCall() {
        vm.stop()
        LiveCallService.stop(context)
        FloatingBubbleService.stop(context)
    }
    DisposableEffect(Unit) { onDispose { endCall() } }
    pending?.let { DeviceActionDialog(it, onConfirm = { vm.confirmPending(context) }, onCancel = { vm.cancelPending() }) }

    Scaffold(topBar = { TopAppBar(title = { Text("Live Call — Arafat AI") }, navigationIcon = { IconButton(onClick = { endCall(); nav.popBackStack() }) { Icon(Icons.Default.Close, "Back to chat") } }) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            ArafatAiAvatar(size = 180, speaking = state == LiveState.LIVE)
            Spacer(Modifier.height(20.dp))
            Text(when (state) {
                LiveState.LIVE -> if (muted) "Muted — Arafat AI cannot hear you" else "Listening… speak naturally"
                LiveState.CONNECTING -> "Connecting…"
                LiveState.ENDED -> "Call ended"
                LiveState.ERROR -> "Call error"
                else -> "Tap Start to talk live with Arafat AI"
            }, style = MaterialTheme.typography.titleMedium)
            Text("Voice: ${com.ayra.assistant.core.VoicePresets.byId(settings.voicePresetId).label}  •  ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}", style = MaterialTheme.typography.bodySmall)
            Text("Microphone is ON only during this call. No background listening.", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(16.dp))
            error?.let { ErrorBox(it) }
            if (state == LiveState.IDLE || state == LiveState.ENDED || state == LiveState.ERROR) {
                Button(onClick = { startCall() }, Modifier.height(52.dp).fillMaxWidth()) { Text(if (hasMic) "Start Live Call" else "Allow microphone, then Start") }
                TextButton(onClick = { nav.navigate(Routes.VOICE) }) { Text("Change voice (Aira / Ahir)") }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Text("Floating bubble when minimised", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = bubbleOn, onCheckedChange = { on ->
                        if (on && !FloatingBubbleService.canDrawOverlays(context)) {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                        } else bubbleOn = on
                    })
                }
                Text("Bubble: tap = mute, double-tap = reopen app, long-press = end call.", style = MaterialTheme.typography.bodySmall)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { vm.toggleMute(context) }) { Text(if (muted) "Unmute" else "Mute") }
                    OutlinedButton(onClick = { endCall() }) { Text("Stop / End") }
                    OutlinedButton(onClick = { endCall(); startCall() }) { Text("Reconnect") }
                }
                Text("Note: the official Live SDK does not handle interruptions — Stop ends the call instantly (that's the real barge-in), then Start again for a new turn. Minimise the app and the call keeps running in the background.", style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = { endCall(); nav.navigate(Routes.CAMERA) }) { Text("Open camera (snapshot to chat)") }
            TextButton(onClick = { endCall(); nav.popBackStack() }) { Text("Return to text chat") }
        }
    }
}
