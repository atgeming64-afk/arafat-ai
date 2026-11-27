package com.ayra.assistant.ui.components

import android.content.Context
import android.media.MediaRecorder
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.abs
import kotlin.math.sin

/**
 * Arafat AI v3 — WhatsApp-style voice recorder.
 * Hold the mic button to record (AAC, .m4a in the app cache), release to send.
 * While recording: live timer + animated waveform bars. Tap the X to cancel
 * (the file is deleted, nothing is sent). The caller transcribes + replies.
 */
class VoiceRecorder {
    private var recorder: MediaRecorder? = null
    private var file: File? = null

    fun start(context: Context): File {
        val f = File(context.cacheDir, "voice_note_${System.currentTimeMillis()}.m4a")
        @Suppress("DEPRECATION")
        val rec = MediaRecorder().apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(128_000)
            setAudioSamplingRate(44_100)
            setOutputFile(f.absolutePath)
            prepare()
            start()
        }
        recorder = rec
        file = f
        return f
    }

    /** Stop and return the recorded file (null if recording never started). */
    fun stop(): File? {
        val f = file
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        file = null
        return f?.takeIf { it.exists() && it.length() > 0 }
    }

    fun cancel() {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        file?.delete()
        file = null
    }
}

@Composable
fun VoiceRecordButton(
    onSend: (File) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var recording by remember { mutableStateOf(false) }
    var seconds by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    val recorder = remember { VoiceRecorder() }
    val context = androidx.compose.ui.platform.LocalContext.current

    LaunchedEffect(recording) {
        if (!recording) return@LaunchedEffect
        seconds = 0
        while (recording) {
            delay(1000)
            seconds += 1
        }
    }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (recording) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "🎙️ Recording ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')} — ছেড়ে দিলে পাঠানো হবে",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                WaveformBars()
                IconButton(onClick = { recorder.cancel(); recording = false }) {
                    Icon(Icons.Default.Close, "Cancel recording")
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        IconButton(
            onClick = {},
            enabled = enabled,
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(
                    if (recording) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary,
                )
                .pointerInput(enabled) {
                    detectTapGestures(
                        onPress = {
                            if (!enabled) return@detectTapGestures
                            error = null
                            try {
                                recorder.start(context)
                                recording = true
                            } catch (e: Exception) {
                                error = "মাইক চালু করা যায়নি — microphone permission দাও।"
                                return@detectTapGestures
                            }
                            val released = tryAwaitRelease()
                            recording = false
                            if (released) {
                                recorder.stop()?.let { onSend(it) }
                            } else {
                                recorder.cancel()
                            }
                        },
                    )
                },
        ) {
            Icon(Icons.Default.Mic, "Hold to record voice message", tint = Color.White)
        }
    }
}

/** Animated waveform bars shown while recording (visual only, light animation). */
@Composable
fun WaveformBars() {
    val infinite = rememberInfiniteTransition(label = "waveform")
    val t by infinite.animateFloat(
        initialValue = 0f, targetValue = 6.28f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
        label = "waveTime",
    )
    Row(
        Modifier.height(28.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for (i in 0 until 18) {
            val h = (6 + 18 * abs(sin(t + i * 0.6))).dp
            Box(
                Modifier.width(3.dp).height(h)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.secondary),
            )
        }
    }
}
