package com.ayra.assistant.ui.viewmodel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ayra.assistant.data.model.*
import com.ayra.assistant.data.repository.AyraRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID
class MemoryViewModel(private val repo: AyraRepository) : ViewModel() {
    private val _items = MutableStateFlow<List<MemoryItem>>(emptyList()); val items = _items.asStateFlow()
    fun refresh() { viewModelScope.launch { _items.value = repo.getMemories() } }
    fun add(text: String) { viewModelScope.launch { repo.addMemory(MemoryItem(UUID.randomUUID().toString(), text, System.currentTimeMillis())); refresh() } }
    fun delete(id: String) { viewModelScope.launch { repo.deleteMemory(id); refresh() } }
    fun clear() { viewModelScope.launch { repo.clearMemories(); refresh() } }
}
class NotesViewModel(private val repo: AyraRepository) : ViewModel() {
    private val _notes = MutableStateFlow<List<NoteItem>>(emptyList()); val notes = _notes.asStateFlow()
    private val _rems = MutableStateFlow<List<ReminderItem>>(emptyList()); val reminders = _rems.asStateFlow()
    fun refresh() { viewModelScope.launch { _notes.value = repo.getNotes(); _rems.value = repo.getReminders() } }
    fun saveNote(title: String, body: String) { viewModelScope.launch { repo.saveNote(NoteItem(UUID.randomUUID().toString(), title, body, System.currentTimeMillis())); refresh() } }
    fun deleteNote(id: String) { viewModelScope.launch { repo.deleteNote(id); refresh() } }
    fun saveReminder(title: String, triggerMs: Long, workId: String? = null) { viewModelScope.launch { repo.saveReminder(ReminderItem(UUID.randomUUID().toString(), title, triggerMs, false, workId)); refresh() } }
    fun toggleReminder(r: ReminderItem) { viewModelScope.launch { repo.saveReminder(r.copy(done = !r.done)); refresh() } }
    fun deleteReminder(id: String) { viewModelScope.launch { repo.deleteReminder(id); refresh() } }
}
class HistoryViewModel(private val repo: AyraRepository) : ViewModel() {
    private val _items = MutableStateFlow<List<Conversation>>(emptyList()); val items = _items.asStateFlow()
    private val _query = MutableStateFlow(""); val query = _query.asStateFlow()
    fun refresh() { viewModelScope.launch { _items.value = repo.getConversations() } }
    fun setQuery(q: String) { _query.value = q }
    fun delete(id: String) { viewModelScope.launch { repo.deleteConversation(id); refresh() } }
    fun rename(id: String, title: String) { viewModelScope.launch { val c = repo.getConversations().firstOrNull { it.id == id } ?: return@launch; repo.upsertConversation(c.copy(title = title)); refresh() } }
}
