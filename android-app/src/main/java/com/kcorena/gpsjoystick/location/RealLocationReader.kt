package com.kcorena.gpsjoystick.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import com.kcorena.gpsjoystick.domain.GeoPoint
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

class RealLocationReader(context: Context) {
    private val locationManager = context.getSystemService(LocationManager::class.java)

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    suspend fun read(timeoutMillis: Long = 15_000L): GeoPoint {
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, "fused")
            .filter { it in locationManager.allProviders }
        require(providers.isNotEmpty()) { "设备没有可用的真实定位源" }

        val fresh = withTimeoutOrNull(timeoutMillis) {
            suspendCancellableCoroutine { continuation ->
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        if (!location.isRealLocation()) return
                        if (continuation.isActive) continuation.resume(location.toGeoPoint())
                        locationManager.removeUpdates(this)
                    }

                    @Deprecated("Deprecated in Android")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                }
                continuation.invokeOnCancellation { locationManager.removeUpdates(listener) }
                providers.forEach { provider ->
                    try {
                        locationManager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                    } catch (_: IllegalArgumentException) {
                        // Provider disappeared while virtual providers were being removed.
                    } catch (_: SecurityException) {
                        // Another provider can still succeed with the granted precision level.
                    }
                }
            }
        }
        if (fresh != null) return fresh

        val fallback = providers
            .mapNotNull { provider -> runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull() }
            .filter { it.isRealLocation() }
            .maxByOrNull { it.time }
            ?: error("未能取得新的真实定位，请到室外或确认系统定位已开启")
        return fallback.toGeoPoint()
    }

    private fun Location.isRealLocation(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        !isMock
    } else {
        @Suppress("DEPRECATION")
        !isFromMockProvider
    }

    private fun Location.toGeoPoint() = GeoPoint(latitude, longitude)
}
