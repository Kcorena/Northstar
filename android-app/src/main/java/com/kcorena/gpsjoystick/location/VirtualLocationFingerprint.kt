package com.kcorena.gpsjoystick.location

import kotlin.math.abs

object VirtualLocationFingerprint {
    const val CURRENT_ACCURACY_METERS = 3.14f
    private const val LEGACY_ACCURACY_METERS = 4.0f
    private const val TOLERANCE_METERS = 0.005f

    fun matchesAccuracy(accuracyMeters: Float): Boolean =
        abs(accuracyMeters - CURRENT_ACCURACY_METERS) < TOLERANCE_METERS ||
            abs(accuracyMeters - LEGACY_ACCURACY_METERS) < TOLERANCE_METERS
}
