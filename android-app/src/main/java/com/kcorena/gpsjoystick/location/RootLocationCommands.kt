package com.kcorena.gpsjoystick.location

import java.util.Locale

object RootLocationCommands {
    val prepare = listOf(
        "cmd location providers remove-test-provider gps",
        "cmd location providers remove-test-provider network",
        "cmd location providers add-test-provider gps --requiresSatellite --supportsAltitude --supportsSpeed --supportsBearing",
        "cmd location providers add-test-provider network --requiresNetwork --supportsAltitude --supportsSpeed --supportsBearing",
        "cmd location providers set-test-provider-enabled gps true",
        "cmd location providers set-test-provider-enabled network true",
    )

    val stop = listOf(
        "cmd location providers remove-test-provider gps",
        "cmd location providers remove-test-provider network",
    )

    fun publish(sample: LocationSample): List<String> {
        val arguments = String.format(
            Locale.US,
            "--location %.8f,%.8f --accuracy %.2f --time %d",
            sample.latitude,
            sample.longitude,
            sample.horizontalAccuracyMeters,
            sample.wallTimeMillis,
        )
        return listOf(
            "cmd location providers set-test-provider-location gps $arguments",
            "cmd location providers set-test-provider-location network $arguments",
        )
    }
}
