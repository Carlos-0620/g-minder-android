package com.griffith.gminder.notifications

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.compose.runtime.*
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.griffith.gminder.location.ArrivalTarget
import com.griffith.gminder.location.LocationFix

object ReminderMonitoring {
    var enabled by mutableStateOf(false); private set
    var running by mutableStateOf(false); internal set
    var status by mutableStateOf("Reminder notifications are off."); internal set
    var targets by mutableStateOf<List<ArrivalTarget>>(emptyList()); internal set
    var fix by mutableStateOf<LocationFix?>(null); internal set
    var distances by mutableStateOf<Map<String, Double>>(emptyMap()); internal set

    fun preferences(context: Context) = context.getSharedPreferences("reminder_settings", Context.MODE_PRIVATE)
    fun restore(context: Context) { enabled = preferences(context).getBoolean("notifications_enabled", false) }
    fun hasLocation(context: Context) = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    fun canNotify(context: Context): Boolean {
        val permission = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val manager = context.getSystemService(android.app.NotificationManager::class.java)
        return permission && NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 26 || manager.getNotificationChannel(ReminderNotifications.ARRIVALS)?.importance != android.app.NotificationManager.IMPORTANCE_NONE)
    }
    fun start(context: Context) {
        ReminderNotifications.createChannels(context)
        if (!hasLocation(context)) { stop(context); status = "Location permission is needed."; return }
        if (!canNotify(context)) { stop(context); status = "Allow reminder notifications in Android settings."; return }
        if (!LocationManagerCompat.isLocationEnabled(context.getSystemService(Context.LOCATION_SERVICE) as LocationManager)) {
            stop(context)
            status = "Turn on phone location, then enable reminder notifications."; return
        }
        preferences(context).edit().putBoolean("notifications_enabled", true).apply()
        enabled = true
        status = "Starting nearby monitoring..."
        try { ContextCompat.startForegroundService(context, Intent(context, ReminderLocationService::class.java)) }
        catch (_: RuntimeException) { stop(context); status = "Monitoring could not start. Open G-Minder and try again." }
    }
    fun stop(context: Context) {
        preferences(context).edit().putBoolean("notifications_enabled", false).apply()
        enabled = false
        context.stopService(Intent(context, ReminderLocationService::class.java))
        status = "Reminder notifications are off."
    }
}
