package com.griffith.gminder.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.griffith.gminder.data.local.ReminderDatabase
import com.griffith.gminder.reminders.WeeklySchedule
import kotlinx.coroutines.*

class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == STOP) { ReminderMonitoring.stop(context); return }
        if (intent.action != COMPLETE) return
        val id = intent.getStringExtra("id") ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = ReminderDatabase.get(context).reminders()
                val reminder = dao.find(id)
                if (reminder != null && !reminder.completed) {
                    val next = if (reminder.repeatDays > 0) WeeklySchedule.nextActivation(reminder.repeatDays, System.currentTimeMillis()) else null
                    dao.completeFromNotification(id, next)
                }
                ReminderNotifications.cancel(context, id)
            } catch (_: Exception) {
                // Leave the notification available so a failed database write can be retried.
            } finally { pending.finish() }
        }
    }
    companion object {
        const val STOP = "com.griffith.gminder.STOP_MONITORING"
        const val COMPLETE = "com.griffith.gminder.COMPLETE_REMINDER"
    }
}
