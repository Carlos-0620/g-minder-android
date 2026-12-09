package com.griffith.gminder.notifications

import android.Manifest
import android.app.Service
import android.content.*
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.*
import android.os.*
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.griffith.gminder.data.local.Reminder
import com.griffith.gminder.data.local.ReminderDatabase
import com.griffith.gminder.location.*
import kotlinx.coroutines.*

class ReminderLocationService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var manager: LocationManager
    private val dao by lazy { ReminderDatabase.get(this).reminders() }
    private var listener: LocationListener? = null
    private var saved = emptyList<Reminder>()
    private var readingNanos = 0L
    private var recurrence: Job? = null
    private var lastStatus = ""
    private val settingsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "radius_metres") evaluate()
    }
    override fun onBind(intent: Intent?) = null
    override fun onCreate() {
        super.onCreate()
        manager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        ReminderNotifications.createChannels(this)
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ReminderMonitoring.restore(this)
        if (!ReminderMonitoring.enabled || !ReminderMonitoring.hasLocation(this) || !ReminderMonitoring.canNotify(this)) {
            ReminderMonitoring.stop(this); stopSelf(); return START_NOT_STICKY
        }
        try {
            val notification = ReminderNotifications.ongoing(this, "Starting location monitoring...")
            if (Build.VERSION.SDK_INT >= 29) startForeground(ReminderNotifications.ONGOING_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            else startForeground(ReminderNotifications.ONGOING_ID, notification)
        } catch (_: RuntimeException) {
            ReminderMonitoring.stop(this)
            ReminderMonitoring.status = "Monitoring could not start. Open the app and check location permission."
            stopSelf(); return START_NOT_STICKY
        }
        if (!ReminderMonitoring.running) {
            ReminderMonitoring.running = true
            ReminderMonitoring.preferences(this).registerOnSharedPreferenceChangeListener(settingsListener)
            scope.launch {
                try {
                    dao.reactivateDue(System.currentTimeMillis())
                    dao.observeAll().collect { reminders ->
                        saved.filter { old -> reminders.none { it.id == old.id && !it.completed } }.forEach { ReminderNotifications.cancel(this@ReminderLocationService, it.id) }
                        saved = reminders
                        ReminderMonitoring.targets = reminders.mapNotNull(ArrivalTarget::fromReminder)
                        recurrence?.cancel()
                        val next = reminders.filter { it.completed && it.repeatDays > 0 }.mapNotNull { it.nextActivationAt }.minOrNull()
                        if (next != null) recurrence = scope.launch {
                            delay((next - System.currentTimeMillis()).coerceAtLeast(1_000L))
                            dao.reactivateDue(System.currentTimeMillis())
                        }
                        if (ReminderMonitoring.targets.isEmpty()) {
                            stopLocation()
                            showStatus("Waiting for active reminders.")
                        } else { startLocation(); evaluate() }
                    }
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) {
                    ReminderMonitoring.stop(this@ReminderLocationService)
                    ReminderMonitoring.status = "Saved reminders could not be loaded. Open the app and try again."
                }
            }
        }
        return START_STICKY
    }
    private fun startLocation() {
        if (listener != null) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        val precise = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { it in manager.allProviders && (it != LocationManager.GPS_PROVIDER || precise) }
        val callback = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (listener !== this || location.elapsedRealtimeNanos < readingNanos) return
                val age = (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000L
                val fix = LocationFix.from(location.latitude, location.longitude, location.accuracy.takeIf { location.hasAccuracy() }, age) ?: return
                readingNanos = location.elapsedRealtimeNanos
                ReminderMonitoring.fix = fix
                evaluate()
            }
            override fun onProviderEnabled(provider: String) { showStatus("Waiting for a fresh location...") }
            override fun onProviderDisabled(provider: String) {
                ReminderMonitoring.fix = null; ReminderMonitoring.distances = emptyMap()
                showStatus("Phone location is off or unavailable.")
            }
            @Deprecated("Required for older Android versions")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        listener = callback
        var registered = false
        for (provider in providers) {
            try {
                // A foreground service keeps these updates available with the screen off.
                // A slower update interval reduces GPS work compared with the preview checks.
                manager.requestLocationUpdates(provider, 15_000L, 0f, callback, Looper.getMainLooper())
                registered = true
            } catch (_: SecurityException) { continue }
            catch (_: IllegalArgumentException) { continue }
        }
        if (!registered) {
            stopLocation(); showStatus("Location unavailable. Check location permission and phone settings.")
        } else showStatus("Waiting for a fresh location...")
    }
    private fun evaluate() {
        val fix = ReminderMonitoring.fix ?: return
        val age = (SystemClock.elapsedRealtimeNanos() - readingNanos) / 1_000_000L
        if (age !in 0L..30_000L) { showStatus("Waiting for a fresh location..."); return }
        val radius = ReminderRange.normalise(ReminderMonitoring.preferences(this).getInt("radius_metres", ReminderRange.DEFAULT_METRES))
        val targets = ReminderMonitoring.targets
        ReminderMonitoring.distances = targets.associate { it.id to ArrivalGeometry.distanceMetres(fix, it.point) }
        if (!ReminderMonitoring.canNotify(this)) {
            ReminderMonitoring.stop(this); ReminderMonitoring.status = "Notifications are blocked in Android settings."; return
        }
        showStatus(if (fix.accuracyMetres == null || fix.accuracyMetres > radius) "Waiting for a more precise location..." else "Monitoring ${targets.size} reminders within $radius m.")
        val candidates = saved.filter { !it.completed && it.notifiedAt == null }
        scope.launch {
            try { for (reminder in candidates) {
                val point = LocationFix.fromMapQuery(reminder.place) ?: continue
                val distance = ArrivalGeometry.distanceMetres(fix, point)
                if (!ArrivalGeometry.isInside(distance, fix.accuracyMetres, radius, age)) continue
                val claimTime = System.currentTimeMillis()
                if (dao.claimNotification(reminder.id, claimTime) == 1) {
                    try { ReminderNotifications.arrival(this@ReminderLocationService, reminder, kotlin.math.ceil(distance).toLong()) }
                    catch (_: SecurityException) { dao.releaseNotification(reminder.id, claimTime) }
                }
            } } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { showStatus("A reminder could not be updated. Open G-Minder to retry.") }
        }
    }
    private fun showStatus(text: String) {
        ReminderMonitoring.status = text
        if (lastStatus == text) return
        lastStatus = text
        runCatching { getSystemService(android.app.NotificationManager::class.java).notify(ReminderNotifications.ONGOING_ID, ReminderNotifications.ongoing(this, text)) }
    }
    private fun stopLocation() {
        listener?.let { runCatching { manager.removeUpdates(it) } }; listener = null
        ReminderMonitoring.fix = null; ReminderMonitoring.distances = emptyMap(); readingNanos = 0L
    }
    override fun onDestroy() {
        stopLocation()
        ReminderMonitoring.preferences(this).unregisterOnSharedPreferenceChangeListener(settingsListener)
        scope.cancel()
        ReminderMonitoring.running = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (ReminderMonitoring.enabled) ReminderMonitoring.status = "Monitoring paused. Open G-Minder to resume."
        super.onDestroy()
    }
}
