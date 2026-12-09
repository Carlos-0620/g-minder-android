package com.griffith.gminder.location

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat

class CurrentLocationCapture(private val activity: Activity) {
    private val manager = activity.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val handler = Handler(Looper.getMainLooper())
    private var listener: LocationListener? = null
    var loading by mutableStateOf(false)
        private set
    var fix by mutableStateOf<LocationFix?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private val timeout = Runnable {
        cancel()
        error = "Location not found. Try again or search for a place."
    }

    fun hasPermission(): Boolean = granted(Manifest.permission.ACCESS_COARSE_LOCATION) || granted(Manifest.permission.ACCESS_FINE_LOCATION)

    private fun granted(permission: String) = ContextCompat.checkSelfPermission(activity, permission) == PackageManager.PERMISSION_GRANTED

    fun permissionDenied() {
        cancel()
        error = "Allow location access in Android settings, or search for a place."
    }

    fun start() {
        cancel()
        fix = null
        error = null
        if (!hasPermission()) {
            permissionDenied()
            return
        }
        val providers = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).filter {
            (it != LocationManager.GPS_PROVIDER || granted(Manifest.permission.ACCESS_FINE_LOCATION)) &&
                runCatching { manager.isProviderEnabled(it) }.getOrDefault(false)
        }
        if (providers.isEmpty()) {
            error = "Turn on phone location, or search for a place."
            return
        }
        loading = true
        val request = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (listener !== this || !loading) return
                val ageMillis = (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000L
                val fresh = LocationFix.from(location.latitude, location.longitude, location.accuracy.takeIf { location.hasAccuracy() }, ageMillis) ?: return
                fix = fresh
                cancel()
                error = null
            }

            override fun onProviderDisabled(provider: String) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            @Deprecated("Required for older Android versions")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        listener = request
        var registered = false
        for (provider in providers) {
            try {
                manager.requestLocationUpdates(provider, 1_000L, 0f, request, Looper.getMainLooper())
                registered = true
            } catch (_: SecurityException) {
                // Another provider may still be available with approximate permission.
            } catch (_: IllegalArgumentException) {
                // A provider may disappear after checking availability.
            }
        }
        if (registered) handler.postDelayed(timeout, 20_000L) else {
            cancel()
            error = "Could not get your location. Check location access and try again."
        }
    }

    fun cancel() {
        handler.removeCallbacks(timeout)
        listener?.let { current -> runCatching { manager.removeUpdates(current) } }
        listener = null
        loading = false
    }
}
