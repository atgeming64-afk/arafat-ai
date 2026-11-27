package com.ayra.assistant.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.ayra.assistant.MainActivity
import com.ayra.assistant.R

/**
 * Arafat AI v3 — foreground service that keeps a Live call alive when the app is
 * minimised (background call, like the PC v2.1 behaviour).
 *
 * HONEST SCOPE: this service owns the notification + the process priority, NOT
 * the Live audio session itself — the Gemini Live SDK owns mic/speaker I/O
 * while the Live screen's session is active. If Android kills the session,
 * the Live screen shows Reconnect. There is NO background listening: the
 * service only runs while a Live session the user started is active, and
 * stops the moment the call ends. The notification has a visible End button.
 */
class LiveCallService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_END) {
            stopSelf()
            return START_NOT_STICKY
        }
        createChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_STICKY
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID, "Arafat AI Live call", NotificationManager.IMPORTANCE_LOW,
        ).apply { description = "Shows while a Live voice call is active." }
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val endIntent = PendingIntent.getService(
            this, 1, Intent(this, LiveCallService::class.java).setAction(ACTION_END),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Arafat AI — Live call")
            .setContentText("Listening… tap to return to the call.")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(openIntent)
            .addAction(NotificationCompat.Action.Builder(null, "End call", endIntent).build())
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    companion object {
        const val CHANNEL_ID = "arafat_ai_live_call"
        const val NOTIFICATION_ID = 1001
        const val ACTION_END = "com.ayra.assistant.END_LIVE_CALL"

        fun start(context: Context) {
            val intent = Intent(context, LiveCallService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
            else context.startService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, LiveCallService::class.java))
        }
    }
}
