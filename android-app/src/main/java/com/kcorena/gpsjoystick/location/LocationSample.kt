package com.kcorena.gpsjoystick.location

import com.kcorena.gpsjoystick.domain.LocationState

data class LocationSample(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double,
    val horizontalAccuracyMeters: Float,
    val bearingDegrees: Float,
    val speedMetersPerSecond: Float,
    val wallTimeMillis: Long,
    val elapsedRealtimeNanos: Long,
)

fun LocationState.toLocationSample(): LocationSample = LocationSample(
    latitude = point.latitude,
    longitude = point.longitude,
    altitudeMeters = altitudeMeters,
    horizontalAccuracyMeters = horizontalAccuracyMeters,
    bearingDegrees = bearingDegrees.toFloat(),
    speedMetersPerSecond = reportedSpeedMetersPerSecond.toFloat(),
    wallTimeMillis = wallTimeMillis,
    elapsedRealtimeNanos = elapsedRealtimeNanos,
)
