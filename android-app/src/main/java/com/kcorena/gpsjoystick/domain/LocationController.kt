package com.kcorena.gpsjoystick.domain

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class LocationController(
    private val scope: CoroutineScope,
    initialState: LocationState = LocationState(
        point = GeoPoint(latitude = -36.8485, longitude = 174.7633),
        running = false,
        simulationEnabled = false,
    ),
) {
    private val mutableState = MutableStateFlow(initialState)
    val state: StateFlow<LocationState> = mutableState.asStateFlow()

    private var ticker: Job? = null
    @Volatile
    private var externalAuthority = false

    fun start() {
        if (ticker?.isActive == true) return
        ticker = scope.launch {
            while (isActive) {
                if (!externalAuthority) {
                    mutableState.update {
                        MovementEngine.advance(
                            previous = it,
                            nowElapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos(),
                            nowWallTimeMillis = System.currentTimeMillis(),
                        )
                    }
                }
                delay(200L)
            }
        }
    }

    fun setBearing(bearingDegrees: Double) {
        mutableState.update { it.withBearing(bearingDegrees) }
    }

    fun toggleRunning() {
        mutableState.update { it.withRunning(!it.running) }
    }

    fun setSpeedMetersPerSecond(value: Double) {
        mutableState.update { it.withConfiguredSpeed(value) }
    }

    fun setPoint(point: GeoPoint) {
        mutableState.update {
            it.copy(point = point, generation = it.generation + 1)
        }
    }

    fun setHorizontalAccuracyMeters(value: Float) {
        mutableState.update {
            it.copy(horizontalAccuracyMeters = value, generation = it.generation + 1)
        }
    }

    fun setRunning(value: Boolean) {
        mutableState.update { it.withRunning(value) }
    }

    fun setSimulationEnabled(value: Boolean) {
        mutableState.update { it.withSimulationEnabled(value) }
    }

    fun setExternalAuthority(value: Boolean) {
        externalAuthority = value
    }

    fun applyTick(snapshot: LocationState, routeActive: Boolean, acknowledged: Boolean) {
        mutableState.update { current ->
            val followRoute = routeActive && acknowledged
            snapshot.copy(
                bearingDegrees = if (followRoute) snapshot.bearingDegrees else current.bearingDegrees,
                running = if (followRoute) snapshot.running else current.running,
                configuredSpeedMetersPerSecond = current.configuredSpeedMetersPerSecond,
                simulationEnabled = current.simulationEnabled,
            )
        }
    }

    fun applyAuthoritativeState(
        authoritative: LocationState,
        includeControls: Boolean,
    ) {
        mutableState.update { current ->
            if (includeControls) {
                authoritative
            } else {
                authoritative.copy(
                    bearingDegrees = current.bearingDegrees,
                    configuredSpeedMetersPerSecond = current.configuredSpeedMetersPerSecond,
                    running = current.running,
                    simulationEnabled = current.simulationEnabled,
                )
            }
        }
    }
}
