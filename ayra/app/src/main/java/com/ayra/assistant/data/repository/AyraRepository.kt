package com.ayra.assistant.data.repository
import com.ayra.assistant.data.local.LocalStore
import com.ayra.assistant.data.model.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
/** Local-first repository. Firestore sync is best-effort and never overwrites local data on failure.
 *  Firestore paths (see firestore.rules): users/{uid}/conversations/{id}, memories, notes, reminders.
 *  If the user is not signed in, everything works locally and sync is skipped silently. */
class AyraRepository(private val local: LocalStore) {
    private val auth get() = FirebaseAuth.getInstance()
    private val db get() = FirebaseFirestore.getInstance()
    private val uid get() = auth.currentUser?.uid
    suspend fun getConversations() = local.conversations()
    suspend fun upsertConversation(c: Conversation) {
        val all = local.conversations().toMutableList(); val i = all.indexOfFirst { it.id == c.id }
        if (i >= 0) all[i] = c else all.add(0, c)
        local.saveConversations(all.sortedByDescending { it.updatedMs })
        sync("conversations", c.id, mapOf("title" to c.title, "updatedMs" to c.updatedMs, "messageCount" to c.messages.size))
    }
    suspend fun deleteConversation(id: String) {
        local.saveConversations(local.conversations().filterNot { it.id == id })
        runCatching { uid?.let { db.collection("users").document(it).collection("conversations").document(id).delete().await() } }
    }
    suspend fun getMemories() = local.memories()
    suspend fun addMemory(m: MemoryItem) { local.saveMemories(local.memories() + m); sync("memories", m.id, mapOf("text" to m.text)) }
    suspend fun deleteMemory(id: String) { local.saveMemories(local.memories().filterNot { it.id == id }); runCatching { uid?.let { db.collection("users").document(it).collection("memories").document(id).delete().await() } } }
    suspend fun clearMemories() { local.saveMemories(emptyList()); runCatching { uid?.let { u -> local.memories() } } }
    suspend fun getNotes() = local.notes()
    suspend fun saveNote(n: NoteItem) { val all = local.notes().toMutableList(); val i = all.indexOfFirst { it.id == n.id }; if (i >= 0) all[i] = n else all.add(0, n); local.saveNotes(all); sync("notes", n.id, mapOf("title" to n.title, "body" to n.body)) }
    suspend fun deleteNote(id: String) { local.saveNotes(local.notes().filterNot { it.id == id }) }
    suspend fun getReminders() = local.reminders()
    suspend fun saveReminder(r: ReminderItem) { val all = local.reminders().toMutableList(); val i = all.indexOfFirst { it.id == r.id }; if (i >= 0) all[i] = r else all.add(r); local.saveReminders(all.sortedBy { it.triggerMs }); sync("reminders", r.id, mapOf("title" to r.title, "triggerMs" to r.triggerMs, "done" to r.done)) }
    suspend fun deleteReminder(id: String) { local.saveReminders(local.reminders().filterNot { it.id == id }) }
    /** v3 offline queue (LocalStore-backed). */
    suspend fun getQueuedMessages() = local.queuedMessages()
    suspend fun queueMessage(text: String) { local.saveQueuedMessages(local.queuedMessages() + text) }
    suspend fun clearQueuedMessages() { local.saveQueuedMessages(emptyList()) }
    private suspend fun sync(collection: String, id: String, data: Map<String, Any?>) {
        val u = uid ?: return
        runCatching { db.collection("users").document(u).collection(collection).document(id).set(data, SetOptions.merge()).await() }
    }
}
