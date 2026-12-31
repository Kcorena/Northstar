package com.kcorena.gpsjoystick.domain

import kotlin.math.roundToInt

data class LocationState(
    val point: GeoPoint,
    val altitudeMeters: Double = 0.0,
    val horizontalAccuracyMeters: Float = 4.0f,
    val bearingDegrees: Double = 0.0,
    val configuredSpeedMetersPerSecond: Double = 1.4,
    val running: Boolean = false,
    val simulationEnabled: Boolean = true,
    val wallTimeMillis: Long = 0L,
    val elapsedRealtimeNanos: Long = 0L,
    val generation: Long = 0L,
) {
    val reportedSpeedMetersPerSecond: Double
        get() = if (simulationEnabled && running) configuredSpeedMetersPerSecond else 0.0

    fun withBearing(value: Double): LocationState = copy(
        bearingDegrees = normalizeBearing(value),
        generation = generation + 1,
    )

    fun withRunning(value: Boolean): LocationState = copy(
        running = simulationEnabled && value,
        generation = generation + 1,
    )

    fun withConfiguredSpeed(value: Double): LocationState = copy(
        configuredSpeedMetersPerSecond = (value * 2.0).roundToInt().coerceIn(1, 10) / 2.0,
        generation = generation + 1,
    )

    fun withSimulationEnabled(value: Boolean): LocationState = copy(
        simulationEnabled = value,
        running = if (value) running else false,
        generation = generation + 1,
    )

    companion object {
        fun normalizeBearing(value: Double): Double = ((value % 360.0) + 360.0) % 360.0
    }
}
