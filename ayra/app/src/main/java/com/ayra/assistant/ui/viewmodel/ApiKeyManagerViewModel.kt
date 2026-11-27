package com.ayra.assistant.ui.viewmodel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ayra.assistant.ai.backend.BackendApiClient
import com.ayra.assistant.ai.backend.KeyManagerStatus
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
class ApiKeyManagerViewModel(private val backendUrl: String) : ViewModel() {
    private val _status = MutableStateFlow<KeyManagerStatus?>(null); val status = _status.asStateFlow()
    private val _loading = MutableStateFlow(false); val loading = _loading.asStateFlow()
    private val _message = MutableStateFlow<String?>(null); val message = _message.asStateFlow()
    private val _drafts = MutableStateFlow<Map<Int, String>>(emptyMap()); val drafts = _drafts.asStateFlow()
    private val _show = MutableStateFlow<Map<Int, Boolean>>(emptyMap()); val show = _show.asStateFlow()
    fun refresh() { if (backendUrl.isBlank()) return; viewModelScope.launch { _loading.value = true; runCatching { _status.value = BackendApiClient(backendUrl).getStatus() }.onFailure { _message.value = com.ayra.assistant.data.model.friendlyError(it) }; _loading.value = false } }
    fun setDraft(slot: Int, v: String) { _drafts.value = _drafts.value + (slot to v) }
    fun toggleShow(slot: Int) { _show.value = _show.value + (slot to !(_show.value[slot] ?: false)) }
    private fun clearDraft(slot: Int) { _drafts.value = _drafts.value + (slot to ""); _show.value = _show.value + (slot to false) }
    fun save(slot: Int) { val key = _drafts.value[slot] ?: ""; if (key.length < 10) { _message.value = "That key looks too short. Paste the full Gemini API key from Google AI Studio / Cloud Console."; return }; viewModelScope.launch { _loading.value = true; runCatching { BackendApiClient(backendUrl).submitKey(slot, key); clearDraft(slot); refresh(); _message.value = "Key saved for slot $slot. Only its masked identifier is shown from now on — the raw key is never displayed again." }.onFailure { _message.value = com.ayra.assistant.data.model.friendlyError(it) }; _loading.value = false } }
    fun test(slot: Int) { viewModelScope.launch { _loading.value = true; runCatching { val r = BackendApiClient(backendUrl).testKey(slot); _message.value = "Slot $slot test: ${r.optString("status", "ok")} — ${r.optString("detail", "")}"; refresh() }.onFailure { _message.value = com.ayra.assistant.data.model.friendlyError(it) }; _loading.value = false } }
    fun delete(slot: Int) { viewModelScope.launch { _loading.value = true; runCatching { BackendApiClient(backendUrl).deleteKey(slot); refresh(); _message.value = "Slot $slot deleted from Secret Manager." }.onFailure { _message.value = com.ayra.assistant.data.model.friendlyError(it) }; _loading.value = false } }
    fun setEnabled(slot: Int, enabled: Boolean) { viewModelScope.launch { runCatching { BackendApiClient(backendUrl).setEnabled(slot, enabled); refresh() }.onFailure { _message.value = com.ayra.assistant.data.model.friendlyError(it) } } }
    fun movePriority(slot: Int, up: Boolean) { val s = _status.value ?: return; val order = s.slots.sortedBy { it.priority }.map { it.slot }.toMutableList(); val i = order.indexOf(slot); val j = if (up) i - 1 else i + 1; if (i < 0 || j !in order.indices) return; val tmp = order[i]; order[i] = order[j]; order[j] = tmp; viewModelScope.launch { runCatching { BackendApiClient(backendUrl).setPriority(order); refresh() }.onFailure { _message.value = com.ayra.assistant.data.model.friendlyError(it) } } }
}
