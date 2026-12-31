package com.kcorena.gpsjoystick.location

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VirtualLocationFingerprintTest {
    @Test
    fun recognizesCurrentAndLegacyPublishedAccuracy() {
        assertTrue(VirtualLocationFingerprint.matchesAccuracy(3.14f))
        assertTrue(VirtualLocationFingerprint.matchesAccuracy(4.0f))
        assertFalse(VirtualLocationFingerprint.matchesAccuracy(3.2f))
        assertFalse(VirtualLocationFingerprint.matchesAccuracy(18.0f))
    }
}
