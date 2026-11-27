package com.ayra.assistant.data.local
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.ayra.assistant.data.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
private val Context.store: DataStore<Preferences> by preferencesDataStore("ayra_data")
private val json = Json { ignoreUnknownKeys = true }
class LocalStore(private val context: Context) {
    private val CONV = stringPreferencesKey("conversations"); private val MEMS = stringPreferencesKey("memories")
    private val NOTES = stringPreferencesKey("notes"); private val REMS = stringPreferencesKey("reminders")
    private val QUEUED = stringPreferencesKey("queued_messages")
    private suspend fun get(key: Preferences.Key<String>): String? = context.store.data.first()[key]
    private suspend fun set(key: Preferences.Key<String>, v: String) = context.store.edit { it[key] = v }
    suspend fun conversations(): List<Conversation> = get(CONV)?.let { runCatching { json.decodeFromString<List<Conversation>>(it) }.getOrDefault(emptyList()) } ?: emptyList()
    suspend fun saveConversations(v: List<Conversation>) = set(CONV, json.encodeToString(v))
    suspend fun memories(): List<MemoryItem> = get(MEMS)?.let { runCatching { json.decodeFromString<List<MemoryItem>>(it) }.getOrDefault(emptyList()) } ?: emptyList()
    suspend fun saveMemories(v: List<MemoryItem>) = set(MEMS, json.encodeToString(v))
    suspend fun notes(): List<NoteItem> = get(NOTES)?.let { runCatching { json.decodeFromString<List<NoteItem>>(it) }.getOrDefault(emptyList()) } ?: emptyList()
    suspend fun saveNotes(v: List<NoteItem>) = set(NOTES, json.encodeToString(v))
    suspend fun reminders(): List<ReminderItem> = get(REMS)?.let { runCatching { json.decodeFromString<List<ReminderItem>>(it) }.getOrDefault(emptyList()) } ?: emptyList()
    suspend fun saveReminders(v: List<ReminderItem>) = set(REMS, json.encodeToString(v))
    /** v3: messages typed while offline that the offline engine could not answer.
     *  Sent automatically when internet returns. Plain text only, local only. */
    suspend fun queuedMessages(): List<String> = get(QUEUED)?.let { runCatching { json.decodeFromString<List<String>>(it) }.getOrDefault(emptyList()) } ?: emptyList()
    suspend fun saveQueuedMessages(v: List<String>) = set(QUEUED, json.encodeToString(v))
    fun conversationsFlow(): Flow<List<Conversation>> = context.store.data.map { p -> p[CONV]?.let { runCatching { json.decodeFromString<List<Conversation>>(it) }.getOrDefault(emptyList()) } ?: emptyList() }
}
