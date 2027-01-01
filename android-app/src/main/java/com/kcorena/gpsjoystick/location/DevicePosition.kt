package com.kcorena.gpsjoystick.location

import com.kcorena.gpsjoystick.R
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.location.OnNmeaMessageListener
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.location.LocationCompat
import androidx.core.location.LocationListenerCompat
import com.kcorena.gpsjoystick.domain.GeoPoint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

internal const val FIX_WINDOW_MS = 20_000L

internal fun waitingForDevice(deadline: String, now: Long): Boolean {
    val until = deadline.toLongOrNull() ?: return false
    return until > now && until <= now + FIX_WINDOW_MS
}

internal data class DevicePosition(
    val point: GeoPoint? = null,
    val bearing: Float? = null,
    @androidx.annotation.StringRes val message: Int = R.string.waiting_for_fix,
    val receivedAt: Long = 0L,
    val preciseSource: Boolean = false,
) {
    fun currentPoint(now: Long) = point?.takeIf { receivedAt > 0 && now - receivedAt in 0L..8_000L }
}

internal fun isFreshFix(mock: Boolean, measured: Long, since: Long, now: Long): Boolean =
    !mock && measured >= since && now - measured in 0L..15_000_000_000L

/** Foreground only. Starting or moving a simulation requires an explicit action. */
internal class DeviceLocator(private val context: Context) {
    private val manager = context.getSystemService(LocationManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var active: LocationListenerCompat? = null
    private var satellite: OnNmeaMessageListener? = null
    private var expiry: Runnable? = null

    private fun allowed(permission: String) =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    fun permitted() = allowed(Manifest.permission.ACCESS_COARSE_LOCATION) ||
        allowed(Manifest.permission.ACCESS_FINE_LOCATION)

    fun available() = permitted() && manager.isLocationEnabled

    suspend fun acquire(previous: GeoPoint): GeoPoint? {
        val precise = CompletableDeferred<GeoPoint>()
        val anyFix = CompletableDeferred<Unit>()
        var latest: DevicePosition? = null
        try {
            listen(previous) { fix ->
                if (fix.point != null) {
                    latest = fix
                    anyFix.complete(Unit)
                    if (fix.preciseSource) precise.complete(fix.point)
                }
            }
            if (allowed(Manifest.permission.ACCESS_FINE_LOCATION)) {
                withTimeoutOrNull(7_000L) { precise.await() }?.let { return it }
            }
            withTimeoutOrNull(8_000L) { anyFix.await() }
            return latest?.currentPoint(SystemClock.elapsedRealtime())
        } finally {
            clear()
        }
    }

    fun clear() {
        expiry?.let { handler.removeCallbacks(it) }
        expiry = null
        active?.let { manager.removeUpdates(it) }
        active = null
        satellite?.let { manager.removeNmeaListener(it) }
        satellite = null
    }

    @SuppressLint("MissingPermission")
    fun listen(lastVirtual: GeoPoint, report: (DevicePosition) -> Unit) {
        clear()
        if (!permitted()) return report(DevicePosition(message = R.string.permission_missing))
        if (!manager.isLocationEnabled) return report(DevicePosition(message = R.string.provider_off))
        val since = SystemClock.elapsedRealtimeNanos()
        val sinceWall = System.currentTimeMillis()
        var lastFix = 0L
        var lastGps = 0L
        var lastSatellite = 0L
        var repeated = false
        val timeout = Runnable {
            report(DevicePosition(message = if (repeated) R.string.stale_fix else R.string.no_fix))
        }
        fun accept(position: DevicePosition) {
            repeated = false
            report(position.copy(receivedAt = SystemClock.elapsedRealtime()))
            handler.removeCallbacks(timeout)
            handler.postDelayed(timeout, 30_000L)
        }
        expiry = timeout
        val listener = object : LocationListenerCompat {
            override fun onLocationChanged(location: Location) {
                if (active !== this) return
                val stamp = location.elapsedRealtimeNanos
                val now = SystemClock.elapsedRealtimeNanos()
                if (!isFreshFix(LocationCompat.isMock(location), stamp, since, now) || stamp <= lastFix) return
                if (lastSatellite != 0L && now - lastSatellite < 8_000_000_000L) return
                val point = runCatching { GeoPoint(location.latitude, location.longitude) }.getOrNull() ?: return
                if (repeatsSimulation(point, lastVirtual, location.accuracy)) {
                    if (!repeated && lastFix == 0L && lastSatellite == 0L) {
                        report(DevicePosition(message = R.string.filtered))
                    }
                    repeated = true
                    return
                }
                if (location.provider == LocationManager.GPS_PROVIDER) lastGps = stamp
                else if (lastGps != 0L && stamp - lastGps < 8_000_000_000L) return
                lastFix = stamp
                val course = location.bearing.takeIf {
                    location.hasBearing() && it.isFinite() && (!location.hasSpeed() || location.speed > .4f)
                }
                accept(DevicePosition(point, course, R.string.system_fix, preciseSource = location.provider == LocationManager.GPS_PROVIDER))
            }

            override fun onProviderDisabled(provider: String) {
                if (active === this && !manager.isLocationEnabled) {
                    handler.removeCallbacks(timeout)
                    report(DevicePosition(message = R.string.provider_off))
                }
            }
        }
        active = listener
        val sources = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        var listening = false
        for (source in sources) {
            if (source == LocationManager.GPS_PROVIDER && !allowed(Manifest.permission.ACCESS_FINE_LOCATION)) continue
            if (!manager.isProviderEnabled(source)) continue
            try {
                manager.requestLocationUpdates(source, 1500L, 0f, listener, Looper.getMainLooper())
                listening = true
            } catch (_: SecurityException) {
                continue
            } catch (_: IllegalArgumentException) {
                continue
            }
        }
        if (!listening) {
            clear()
            return report(DevicePosition(message = R.string.no_provider))
        }
        if (allowed(Manifest.permission.ACCESS_FINE_LOCATION)) {
            val nmea = OnNmeaMessageListener { message, timestamp ->
                if (active !== listener || !freshSatelliteTime(timestamp, sinceWall, System.currentTimeMillis())) {
                    return@OnNmeaMessageListener
                }
                val fix = satelliteFix(message) ?: return@OnNmeaMessageListener
                // A real RMC fix may coincide with an origin the user just chose.
                lastSatellite = SystemClock.elapsedRealtimeNanos()
                accept(fix.copy(preciseSource = true))
            }
            try {
                if (manager.addNmeaListener(nmea, handler)) satellite = nmea
            } catch (_: SecurityException) {
                // GPS and network callbacks can still work with reduced permissions.
            }
        }
        report(DevicePosition())
        handler.postDelayed(timeout, 25_000L)
    }
}
