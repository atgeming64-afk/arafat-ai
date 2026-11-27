package com.ayra.assistant.notifications
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
/** WorkManager persists queued reminders across reboot on its own. This receiver exists so a
 *  future version can re-enqueue from the local store; it deliberately does nothing else
 *  and never starts background AI work. */
class BootReceiver : BroadcastReceiver() { override fun onReceive(context: Context, intent: Intent) { /* WorkManager handles persistence. */ } }
