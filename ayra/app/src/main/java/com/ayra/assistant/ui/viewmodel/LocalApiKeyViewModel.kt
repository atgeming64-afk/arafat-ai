package com.ayra.assistant.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ayra.assistant.ai.DirectGeminiService
import com.ayra.assistant.data.local.ApiKeyStore
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/**
 * Arafat AI v3 — local API Key Manager (DIRECT mode, 2 slots).
 * Keys live ONLY in ApiKeyStore (EncryptedSharedPreferences on this phone).
 * This ViewModel never holds a raw key longer than one save/test call, and
 * the UI only ever displays the masked form (••••••••ab12).
 * The old backend-based manager (v1.1, server-side Secret Manager) is kept
 * as an optional fallback — see Settings > Backend URL — but it is NOT
 * needed for direct mode.
 */
class LocalApiKeyViewModel(private val keyStore: ApiKeyStore) : ViewModel() {
    private val _slot1Masked = MutableStateFlow(keyStore.masked(1)); val slot1Masked = _slot1Masked.asStateFlow()
    private val _slot2Masked = MutableStateFlow(keyStore.masked(2)); val slot2Masked = _slot2Masked.asStateFlow()
    private val _slot1Configured = MutableStateFlow(keyStore.hasKey(1)); val slot1Configured = _slot1Configured.asStateFlow()
    private val _slot2Configured = MutableStateFlow(keyStore.hasKey(2)); val slot2Configured = _slot2Configured.asStateFlow()
    private val _message = MutableStateFlow<String?>(null); val message = _message.asStateFlow()
    private val _testing = MutableStateFlow(false); val testing = _testing.asStateFlow()
    private val _drafts = MutableStateFlow<Map<Int, String>>(emptyMap()); val drafts = _drafts.asStateFlow()
    private val _show = MutableStateFlow<Map<Int, Boolean>>(emptyMap()); val show = _show.asStateFlow()

    fun setDraft(slot: Int, v: String) { _drafts.value = _drafts.value + (slot to v) }
    fun toggleShow(slot: Int) { _show.value = _show.value + (slot to !(_show.value[slot] ?: false)) }

    private fun refresh() {
        _slot1Masked.value = keyStore.masked(1)
        _slot2Masked.value = keyStore.masked(2)
        _slot1Configured.value = keyStore.hasKey(1)
        _slot2Configured.value = keyStore.hasKey(2)
    }

    fun save(slot: Int) {
        val key = (_drafts.value[slot] ?: "").trim()
        if (key.length < 10) {
            _message.value = "Key-টা খুব ছোট মনে হচ্ছে। Google AI Studio থেকে পুরো Gemini API key paste করো।"
            return
        }
        if (!key.startsWith("AIza")) {
            _message.value = "সতর্কতা: Gemini key সাধারণত 'AIza' দিয়ে শুরু হয়। তবুও save করা হলো — Test করে দেখো।"
        }
        keyStore.saveKey(slot, key)
        _drafts.value = _drafts.value + (slot to "")
        _show.value = _show.value + (slot to false)
        refresh()
        _message.value = "Key $slot save হয়েছে — এখন থেকে শুধু masked রূপ (••••••••${key.takeLast(4)}) দেখাবে, পুরো key আর দেখাবে না।"
    }

    fun delete(slot: Int) {
        keyStore.deleteKey(slot)
        refresh()
        _message.value = "Key $slot ফোন থেকে মুছে ফেলা হয়েছে।"
    }

    /** Real test: a tiny Gemini call with that slot's key. */
    fun test(slot: Int) {
        if (!keyStore.hasKey(slot)) {
            _message.value = "Key $slot-এ কিছু save করা নেই — আগে paste করে Save করো।"
            return
        }
        viewModelScope.launch {
            _testing.value = true
            val ok = runCatching { DirectGeminiService(keyStore).testKey(slot) }.getOrDefault(false)
            _message.value = if (ok) "Key $slot ঠিক আছে! Gemini-র সাথে connection সফল।"
            else "Key $slot দিয়ে Gemini-তে পৌঁছানো যায়নি — key ঠিক আছে কি না, আর internet আছে কি না চেক করো।"
            _testing.value = false
        }
    }
}
