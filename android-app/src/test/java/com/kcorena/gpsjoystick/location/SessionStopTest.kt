package com.kcorena.gpsjoystick.location

import org.junit.Assert.*
import org.junit.Test
import com.kcorena.gpsjoystick.domain.GeoPoint

class SessionStopTest {
    @Test fun resetWaitsForTheMatchingReleaseEvenOnRapidRetries() {
        val temp = java.nio.file.Files.createTempDirectory("fix-handoff").toFile()
        try {
            val storage = RootDaemonStorage(temp)
            val ready = java.io.File(storage.directory, "device-fix-ready")
            storage.setFixDeadline(11000)
            assertFalse(storage.releasedFor(11000))
            ready.writeText("11000")
            assertTrue(storage.releasedFor(11000))
            storage.setFixDeadline(12000)
            assertFalse(storage.releasedFor(11000))
            ready.writeText("11000")
            assertFalse(storage.releasedFor(12000))
            ready.writeText("12000")
            assertTrue(storage.releasedFor(12000))
        } finally {
            temp.deleteRecursively()
        }
    }

    @Test fun startRequiresAnUnexpiredReading() {
        val here = GeoPoint(10.0, 20.0)
        val fix = DevicePosition(here, receivedAt = 100L)
        assertEquals(here, fix.currentPoint(200))
        assertNull(fix.currentPoint(99))
        assertNull(fix.currentPoint(8101))
        assertNull(DevicePosition().currentPoint(100))
    }

    @Test fun providerBreakIsBoundedAndFailsClosedOnStaleRequests() {
        assertTrue(waitingForDevice("20100", 100))
        assertFalse(waitingForDevice("20100", 20100))
        assertFalse(waitingForDevice("20100", 99))
        assertFalse(waitingForDevice("0", 10))
        assertFalse(waitingForDevice("invalid", 10))
    }

    @Test fun copiedFixMustNotTurnTheLastPinBlue() {
        val pin = GeoPoint(10.0, 20.0)
        assertTrue(repeatsSimulation(pin, pin, 8f))
        assertTrue(repeatsSimulation(GeoPoint(10.0001, 20.0), pin, 3.14f))
        assertFalse(repeatsSimulation(GeoPoint(11.0, 20.0), pin, 4f))
        assertFalse(repeatsSimulation(GeoPoint(10.0001, 20.0), pin, 6f))
    }

    @Test fun satelliteFallbackRequiresFreshValidData() {
        fun sentence(body: String) = "\$$body*" + "%02X".format(body.fold(0) { a, c -> a xor c.code })
        val valid = "GNRMC,124530.0,A,1230.00,S,01215.00,W,2.1,47.5,010125,,,A"
        val fix = satelliteFix(sentence(valid))!!
        assertEquals(GeoPoint(-12.5, -12.25), fix.point)
        assertEquals(47.5f, fix.bearing)
        assertNull(satelliteFix(sentence(valid.replace("2.1,", "0.0,")))!!.bearing)
        assertNull(satelliteFix(sentence(valid).replace("47.5", "48.5")))
        assertNull(satelliteFix(sentence(valid.replace(",A,", ",V,"))))
        assertNull(satelliteFix(sentence(valid.dropLast(1) + "S")))
        assertNull(satelliteFix(sentence(valid.replace("1230", "1260"))))
        assertFalse(freshSatelliteTime(10L, 15L, 20L))
        assertFalse(freshSatelliteTime(20L, 15L, 12000L))
        assertTrue(freshSatelliteTime(20L, 15L, 25L))
    }

    @Test fun confirmedStopDoesNotRemoveOtherProviders() {
        val calls = mutableListOf<String>()
        verifyProviders({
            calls += it
            RootCommandResult(0, "  gps provider:\n    network provider:")
        }, {})
        assertEquals(listOf(PROVIDER_HEADERS), calls)
    }

    @Test fun retryTargetsOnlyPendingSourcesAndReadsBack() {
        var polls = 0
        val calls = mutableListOf<String>()
        verifyProviders({
            if (it == PROVIDER_HEADERS) {
                polls++
                RootCommandResult(0, if (polls < 3) "gps provider:\nnetwork provider [mock]:" else "gps provider:\nnetwork provider:")
            } else {
                calls += it
                RootCommandResult(if (polls == 1) 1 else 0, "")
            }
        }, {})
        assertEquals(3, polls)
        assertEquals(List(2) { "cmd location providers remove-test-provider network" }, calls)
    }

    @Test fun missingEvidenceAndPersistentMocksAreNotSuccess() {
        for (dump in listOf("", "network provider:", "gps provider [mock]:\nnetwork provider [mock]:")) {
            assertThrows(RootCommandException::class.java) {
                verifyProviders({ RootCommandResult(0, dump) }, {})
            }
        }
    }

    @Test fun deviceFixMustBeNewAndNotMocked() {
        assertFalse(isFreshFix(true, 150L, 100L, 200L))
        assertFalse(isFreshFix(false, 99L, 100L, 200L))
        assertFalse(isFreshFix(false, 210L, 100L, 200L))
        assertFalse(isFreshFix(false, 150L, 100L, 30_000_000_000L))
        assertTrue(isFreshFix(false, 150L, 100L, 200L))
    }
}
