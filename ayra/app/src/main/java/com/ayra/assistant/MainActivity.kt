package com.ayra.assistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayra.assistant.data.local.LocalStore
import com.ayra.assistant.data.local.SettingsStore
import com.ayra.assistant.data.repository.AyraRepository
import com.ayra.assistant.ui.navigation.AyraNavHost
import com.ayra.assistant.ui.theme.ArafatAiAvatar
import com.ayra.assistant.ui.theme.ArafatAiTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settingsStore = SettingsStore(applicationContext)
        val repo = AyraRepository(LocalStore(applicationContext))
        setContent {
            val settings by settingsStore.settings.collectAsState(initial = com.ayra.assistant.data.model.AppSettings())
            var showSplash by remember { mutableStateOf(true) }
            LaunchedEffect(Unit) {
                delay(1400) // short logo animation, then chat. Never blocks replies.
                showSplash = false
            }
            ArafatAiTheme(darkTheme = settings.darkTheme) {
                if (showSplash) SplashScreen() else AyraNavHost(settingsStore = settingsStore, repo = repo, settings = settings)
            }
        }
    }
}

/** v3 splash: avatar scales + fades in with the name and tagline. Light and fast. */
@Composable
private fun SplashScreen() {
    var visible by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (visible) 1f else 0.7f, tween(700, easing = FastOutSlowInEasing), label = "splashScale")
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(700), label = "splashAlpha")
    LaunchedEffect(Unit) { visible = true }
    Box(
        Modifier.fillMaxSize().background(Color(0xFF120E1E)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.scale(scale).alpha(alpha)) { ArafatAiAvatar(size = 120, speaking = true) }
            Spacer(Modifier.height(20.dp))
            Text("Arafat AI", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.alpha(alpha))
            Text("Arafat AI Agent", color = Color(0xFFF5C66B), fontSize = 14.sp, modifier = Modifier.alpha(alpha).padding(top = 4.dp))
        }
    }
}
