package com.ayra.assistant.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.ayra.assistant.data.local.SettingsStore
import com.ayra.assistant.data.model.AppSettings
import com.ayra.assistant.data.repository.AyraRepository
import com.ayra.assistant.ui.screens.*

object Routes {
    const val CHAT = "chat"; const val LIVE = "live"; const val CAMERA = "camera"
    const val DEVICE = "device"; const val MEMORY = "memory"; const val NOTES = "notes"
    const val HISTORY = "history"; const val VOICE = "voice"; const val SETTINGS = "settings"
    const val PRIVACY = "privacy"; const val ABOUT = "about"; const val AUTH = "auth"
    const val API_KEYS = "api_keys"; const val VOICE_RECORD = "voice_record"
}

@Composable
fun AyraNavHost(settingsStore: SettingsStore, repo: AyraRepository, settings: AppSettings) {
    val nav: NavHostController = rememberNavController()
    NavHost(nav, startDestination = Routes.CHAT) {
        composable(Routes.CHAT) { ChatScreen(nav, repo, settings) }
        composable(Routes.LIVE) { LiveScreen(nav, repo, settings) }
        composable(Routes.CAMERA) { CameraScreen(nav, repo, settings) }
        composable(Routes.DEVICE) { DeviceScreen(nav, repo) }
        composable(Routes.MEMORY) { MemoryScreen(nav, repo, settings) }
        composable(Routes.NOTES) { NotesScreen(nav, repo) }
        composable(Routes.HISTORY) { HistoryScreen(nav, repo) }
        composable(Routes.VOICE) { VoiceSettingsScreen(nav, settingsStore, settings) }
        composable(Routes.SETTINGS) { SettingsScreen(nav, settingsStore, settings, repo) }
        composable(Routes.PRIVACY) { PrivacyScreen(nav) }
        composable(Routes.ABOUT) { AboutScreen(nav) }
        composable(Routes.AUTH) { AuthScreen(nav) }
        composable(Routes.API_KEYS) { ApiKeyManagerScreen(nav, settings) }
        composable(Routes.VOICE_RECORD) { VoiceRecordScreen(nav, repo, settings) }
    }
}
