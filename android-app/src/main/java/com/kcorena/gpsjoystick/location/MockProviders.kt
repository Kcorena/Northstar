package com.kcorena.gpsjoystick.location

import android.app.AppOpsManager
import android.content.Context
import android.location.provider.ProviderProperties
import android.location.Location
import android.location.LocationManager
import android.os.Process

internal enum class LocationMode { ANDROID, ROOT }

internal fun initialLocationMode(saved: String?, usedRoot: Boolean): LocationMode =
    LocationMode.entries.firstOrNull { it.name == saved }
        ?: if (usedRoot) LocationMode.ROOT else LocationMode.ANDROID

@Suppress("DEPRECATION")
internal fun Context.canMockLocation(): Boolean = try {
    getSystemService(AppOpsManager::class.java).checkOpNoThrow(
        AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), packageName,
    ) == AppOpsManager.MODE_ALLOWED
} catch (_: SecurityException) {
    false
}

internal interface ProviderApi {
    fun allowed(): Boolean
    fun add(name: String)
    fun enable(name: String)
    fun publish(name: String, sample: LocationSample)
    fun remove(name: String)
}

internal class AndroidProviderApi(private val context: Context) : ProviderApi {
    private val manager = context.getSystemService(LocationManager::class.java)
    override fun allowed() = context.canMockLocation()

    // These int constants inline to the same values as Criteria on Android 9–11.
    @Suppress("DEPRECATION", "InlinedApi")
    override fun add(name: String) {
        val gps = name == LocationManager.GPS_PROVIDER
        manager.addTestProvider(name, !gps, gps, false, false, true, true, true,
            if (gps) ProviderProperties.POWER_USAGE_HIGH else ProviderProperties.POWER_USAGE_LOW,
            ProviderProperties.ACCURACY_FINE)
    }

    override fun enable(name: String) = manager.setTestProviderEnabled(name, true)

    override fun publish(name: String, sample: LocationSample) {
        manager.setTestProviderLocation(name, Location(name).apply {
            latitude = sample.latitude
            longitude = sample.longitude
            altitude = sample.altitudeMeters
            accuracy = sample.horizontalAccuracyMeters
            speed = sample.speedMetersPerSecond
            bearing = sample.bearingDegrees
            time = sample.wallTimeMillis
            elapsedRealtimeNanos = sample.elapsedRealtimeNanos
        })
    }

    override fun remove(name: String) = manager.removeTestProvider(name)
}

// Remember which registrations need cleanup, including across process death.
// Android can silently ignore calls after the user changes the selected app.
internal class MockProviders(
    private val api: ProviderApi,
    pending: Set<String>,
    private val persist: (Set<String>) -> Unit,
) {
    private val names = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    private val owned = names.filterTo(mutableSetOf()) { it in pending }
    private var ready = false

    private fun checkAccess() {
        if (!api.allowed()) throw SecurityException()
    }

    @Synchronized
    fun publish(sample: LocationSample) {
        checkAccess()
        if (!ready) {
            if (owned.isNotEmpty()) release()
            for (name in names) {
                owned.add(name)
                persist(owned.toSet())
                api.add(name)
                api.enable(name)
            }
            ready = true
        }
        names.forEach { api.publish(it, sample) }
        checkAccess()
    }

    @Synchronized
    fun release() {
        ready = false
        var failure: Exception? = null
        for (name in owned.toList()) {
            try {
                checkAccess()
                api.remove(name)
                checkAccess()
                persist(owned - name)
                owned.remove(name)
            } catch (error: Exception) {
                failure = error
            }
        }
        failure?.let { throw it }
    }
}
