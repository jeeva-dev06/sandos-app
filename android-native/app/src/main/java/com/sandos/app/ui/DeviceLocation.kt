package com.sandos.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat

sealed interface LocationOutcome {
    data class Found(val lat: Double, val lng: Double) : LocationOutcome
    data object LocationOff : LocationOutcome
    data object Unavailable : LocationOutcome
}

private const val MAX_LAST_KNOWN_AGE_MS = 2 * 60 * 1000L
private const val LOCATION_TIMEOUT_MS = 6_000L

fun hasLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

/**
 * Captures device coordinates using Android's native [LocationManager]:
 * checks enabled providers' last-known fix first (returned immediately when fresh) and otherwise
 * requests a single fresh fix with a short timeout, falling back to any older last-known fix.
 */
@SuppressLint("MissingPermission")
fun fetchCurrentLocation(context: Context, onResult: (LocationOutcome) -> Unit): () -> Unit {
    val manager = context.getSystemService(LocationManager::class.java)
    if (manager == null || !LocationManagerCompat.isLocationEnabled(manager)) {
        onResult(LocationOutcome.LocationOff)
        return {}
    }

    val providers = manager.getProviders(true)
    val lastKnown = providers
        .mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }

    val now = System.currentTimeMillis()
    if (lastKnown != null && (now - lastKnown.time) <= MAX_LAST_KNOWN_AGE_MS) {
        onResult(LocationOutcome.Found(lastKnown.latitude, lastKnown.longitude))
        return {}
    }

    val liveProvider = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
        add(LocationManager.GPS_PROVIDER)
    }.firstOrNull { it in providers }
        ?: providers.firstOrNull { it != LocationManager.PASSIVE_PROVIDER }

    if (liveProvider == null) {
        onResult(
            if (lastKnown != null) LocationOutcome.Found(lastKnown.latitude, lastKnown.longitude)
            else LocationOutcome.LocationOff,
        )
        return {}
    }

    val handler = Handler(Looper.getMainLooper())
    var settled = false
    fun finish(location: Location?) {
        if (settled) return
        settled = true
        val chosen = location ?: lastKnown
        onResult(
            if (chosen != null) LocationOutcome.Found(chosen.latitude, chosen.longitude)
            else LocationOutcome.Unavailable,
        )
    }

    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val signal = CancellationSignal()
        val timeout = Runnable {
            signal.cancel()
            finish(null)
        }
        handler.postDelayed(timeout, LOCATION_TIMEOUT_MS)
        try {
            manager.getCurrentLocation(liveProvider, signal, ContextCompat.getMainExecutor(context)) { loc ->
                handler.removeCallbacks(timeout)
                finish(loc)
            }
        } catch (_: SecurityException) {
            handler.removeCallbacks(timeout)
            finish(null)
        }
        {
            settled = true
            handler.removeCallbacks(timeout)
            signal.cancel()
        }
    } else {
        var listenerRef: LocationListener? = null
        val timeout = Runnable {
            listenerRef?.let { runCatching { manager.removeUpdates(it) } }
            finish(null)
        }
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                handler.removeCallbacks(timeout)
                runCatching { manager.removeUpdates(this) }
                finish(location)
            }

            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        listenerRef = listener
        handler.postDelayed(timeout, LOCATION_TIMEOUT_MS)
        try {
            @Suppress("DEPRECATION")
            manager.requestSingleUpdate(liveProvider, listener, Looper.getMainLooper())
        } catch (_: SecurityException) {
            handler.removeCallbacks(timeout)
            finish(null)
        }
        {
            settled = true
            handler.removeCallbacks(timeout)
            runCatching { manager.removeUpdates(listener) }
        }
    }
}
