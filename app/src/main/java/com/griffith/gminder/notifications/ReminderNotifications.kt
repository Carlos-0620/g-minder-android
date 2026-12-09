package com.griffith.gminder.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.griffith.gminder.MainActivity
import com.griffith.gminder.R
import com.griffith.gminder.data.local.Reminder
import com.griffith.gminder.ui.reminders.ReminderDetailsActivity

internal object ReminderNotifications {
    const val ARRIVALS = "nearby_arrivals"
    const val MONITORING = "nearby_monitoring"
    const val ONGOING_ID = 101
    private const val ARRIVAL_ID = 102
    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(ARRIVALS, "Nearby reminders", NotificationManager.IMPORTANCE_HIGH))
            manager.createNotificationChannel(NotificationChannel(MONITORING, "Location monitoring", NotificationManager.IMPORTANCE_LOW))
        }
    }
    private fun action(context: Context, action: String, id: String = ""): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, ReminderActionReceiver::class.java).setAction(action)
            .setData(Uri.Builder().scheme("gminder").authority("reminder").appendPath(id).build()).putExtra("id", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun ongoing(context: Context, text: String): Notification {
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(context, MONITORING).setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle("G-Minder nearby reminders").setContentText(text).setContentIntent(open)
            .setOngoing(true).setOnlyAlertOnce(true).setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, "Stop monitoring", action(context, ReminderActionReceiver.STOP)).build()
    }
    fun arrival(context: Context, reminder: Reminder, distance: Long) {
        if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) throw SecurityException("Notification permission was revoked")
        val open = Intent(context, ReminderDetailsActivity::class.java).putExtra("id", reminder.id)
            .setData(Uri.Builder().scheme("gminder").authority("details").appendPath(reminder.id).build())
        val content = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val text = "${reminder.displayPlace} - about $distance metres away"
        val notification = NotificationCompat.Builder(context, ARRIVALS).setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(reminder.title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(content).setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .addAction(0, "Mark completed", action(context, ReminderActionReceiver.COMPLETE, reminder.id)).build()
        context.getSystemService(NotificationManager::class.java).notify(reminder.id, ARRIVAL_ID, notification)
    }
    fun cancel(context: Context, id: String) = context.getSystemService(NotificationManager::class.java).cancel(id, ARRIVAL_ID)
}
