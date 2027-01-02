package com.kcorena.gpsjoystick.location

import com.kcorena.gpsjoystick.domain.GeoPoint
import com.kcorena.gpsjoystick.domain.LocationState
import org.junit.Assert.*
import org.junit.Test

class MockProvidersTest {
    private val calls = mutableListOf<String>()
    private var access = true
    private var failEnable = false
    private var failRemove = false
    private val api = object : ProviderApi {
        override fun allowed() = access
        override fun add(name: String) { calls += "add $name" }
        override fun enable(name: String) {
            calls += "enable $name"
            if (failEnable && name == "network") error("enable")
        }
        override fun publish(name: String, sample: LocationSample) { calls += "$name ${sample.speedMetersPerSecond}" }
        override fun remove(name: String) {
            calls += "remove $name"
            if (failRemove && name == "gps") error("remove")
        }
    }
    private var pending = emptySet<String>()
    private fun session() = MockProviders(api, pending) { pending = it }
    private val sample = LocationState(GeoPoint(1.0, 2.0), running = true,
        configuredSpeedMetersPerSecond = 2.5).toLocationSample()

    @Test fun freshInstallUsesAndroidAndUpgradesKeepExistingChoice() {
        assertEquals(LocationMode.ANDROID, initialLocationMode(null, false))
        assertEquals(LocationMode.ROOT, initialLocationMode(null, true))
        assertEquals(LocationMode.ANDROID, initialLocationMode("ANDROID", true))
        assertEquals(LocationMode.ROOT, initialLocationMode("ROOT", false))
    }

    @Test fun missingPermissionNeverTouchesSystemProviders() {
        access = false
        val providers = session()
        assertThrows(SecurityException::class.java) { providers.publish(sample) }
        providers.release()
        assertTrue(calls.isEmpty())
        assertTrue(pending.isEmpty())
    }

    @Test fun pausePublishesZeroSpeedAndResetReleasesBothBeforeResuming() {
        val providers = session()
        providers.publish(sample)
        providers.publish(sample.copy(speedMetersPerSecond = 0f))
        val prepare = listOf("add gps", "enable gps", "add network", "enable network")
        assertEquals(prepare + listOf("gps 2.5", "network 2.5", "gps 0.0", "network 0.0"), calls)
        calls.clear()
        providers.release()
        providers.release()
        assertEquals(listOf("remove gps", "remove network"), calls)
        assertTrue(pending.isEmpty())
        calls.clear()
        providers.publish(sample)
        assertEquals(prepare, calls.take(4))
    }

    @Test fun partialSetupAndPartialCleanupCanBeRetriedAfterProcessDeath() {
        val providers = session()
        failEnable = true
        assertThrows(IllegalStateException::class.java) { providers.publish(sample) }
        assertEquals(setOf("gps", "network"), pending)
        failRemove = true
        assertThrows(IllegalStateException::class.java) { providers.release() }
        assertEquals(setOf("gps"), pending)
        failRemove = false
        calls.clear()
        session().release()
        assertEquals(listOf("remove gps"), calls)
        assertTrue(pending.isEmpty())
    }

    @Test fun revocationCannotLookLikeSuccessfulCleanup() {
        val providers = session()
        providers.publish(sample)
        access = false
        calls.clear()
        assertThrows(SecurityException::class.java) { providers.publish(sample) }
        assertThrows(SecurityException::class.java) { providers.release() }
        assertEquals(setOf("gps", "network"), pending)
        assertTrue(calls.isEmpty())
        access = true
        session().release()
        assertTrue(pending.isEmpty())
    }
}
