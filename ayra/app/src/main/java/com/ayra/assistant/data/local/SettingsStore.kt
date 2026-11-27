package com.ayra.assistant.data.local
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.ayra.assistant.data.model.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
private val Context.prefs: DataStore<Preferences> by preferencesDataStore("ayra_prefs")
class SettingsStore(private val context: Context) {
    private val DARK = booleanPreferencesKey("dark"); private val LANG = stringPreferencesKey("lang")
    private val VOICE = stringPreferencesKey("voice"); private val MEM = booleanPreferencesKey("mem")
    private val NOTIF = booleanPreferencesKey("notif"); private val TMODEL = stringPreferencesKey("tmodel"); private val LMODEL = stringPreferencesKey("lmodel"); private val BACKEND = stringPreferencesKey("backend_url"); private val MOOD = stringPreferencesKey("mood")
    val settings: Flow<AppSettings> = context.prefs.data.map { p -> AppSettings(
        darkTheme = p[DARK] ?: true, languageMode = p[LANG] ?: "AUTO", voicePresetId = p[VOICE] ?: "aira",
        memoryEnabled = p[MEM] ?: true, notificationsEnabled = p[NOTIF] ?: true,
        textModel = p[TMODEL] ?: com.ayra.assistant.core.AyraConfig.TEXT_MODEL, liveModel = p[LMODEL] ?: com.ayra.assistant.core.AyraConfig.LIVE_MODEL, backendUrl = p[BACKEND] ?: "", mood = p[MOOD] ?: "romantic") }
    suspend fun update(transform: (AppSettings) -> AppSettings) {
        var current = AppSettings()
        // Read once via first value is done by callers through flow; here we edit with defaults merged by caller logic in ViewModel.
        context.prefs.edit { p ->
            val next = transform(current)
            p[DARK] = next.darkTheme; p[LANG] = next.languageMode; p[VOICE] = next.voicePresetId
            p[MEM] = next.memoryEnabled; p[NOTIF] = next.notificationsEnabled; p[TMODEL] = next.textModel; p[LMODEL] = next.liveModel; p[BACKEND] = next.backendUrl
        }
    }
    // Safer single-field setters used by ViewModels (avoids read-modify-write races).
    suspend fun setDark(v: Boolean) = context.prefs.edit { it[DARK] = v }
    suspend fun setVoice(id: String) = context.prefs.edit { it[VOICE] = id }
    suspend fun setMemory(v: Boolean) = context.prefs.edit { it[MEM] = v }
    suspend fun setNotif(v: Boolean) = context.prefs.edit { it[NOTIF] = v }
    suspend fun setLang(v: String) = context.prefs.edit { it[LANG] = v }
    suspend fun setTextModel(v: String) = context.prefs.edit { it[TMODEL] = v }
    suspend fun setLiveModel(v: String) = context.prefs.edit { it[LMODEL] = v }
    suspend fun setBackendUrl(v: String) = context.prefs.edit { it[BACKEND] = v }
    suspend fun setMood(v: String) = context.prefs.edit { it[MOOD] = v }
}
