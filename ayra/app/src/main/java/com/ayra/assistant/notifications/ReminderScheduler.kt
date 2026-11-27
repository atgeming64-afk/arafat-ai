package com.ayra.assistant.notifications
import android.content.Context
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit
object ReminderScheduler {
    fun schedule(context: Context, title: String, triggerMs: Long): String? {
        val delay = triggerMs - System.currentTimeMillis()
        if (delay <= 0) return null
        val req = OneTimeWorkRequestBuilder<ReminderWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(Data.Builder().putString("title", title).build()).build()
        WorkManager.getInstance(context).enqueue(req)
        return req.id.toString()
    }
    fun cancel(context: Context, workId: String?) { workId?.let { runCatching { WorkManager.getInstance(context).cancelWorkById(java.util.UUID.fromString(it)) } } }
}
