package com.kcorena.gpsjoystick.location

import com.kcorena.gpsjoystick.domain.GeoPoint
import com.kcorena.gpsjoystick.domain.LocationState
import java.util.Locale
import com.kcorena.gpsjoystick.domain.WalkMode
import com.kcorena.gpsjoystick.domain.WalkPlan
import com.kcorena.gpsjoystick.domain.WalkStatus

data class DaemonControl(
    val generation: Long,
    val enabled: Boolean,
    val running: Boolean,
    val bearingDegrees: Double,
    val speedMetersPerSecond: Double,
) {
    fun encode(): String = String.format(
        Locale.US,
        "%d|%b|%b|%.8f|%.8f",
        generation,
        enabled,
        running,
        bearingDegrees,
        speedMetersPerSecond,
    )

    companion object {
        fun decode(value: String): DaemonControl? = runCatching {
            val parts = value.trim().split('|')
            DaemonControl(
                generation = parts[0].toLong(),
                enabled = parts[1].toBooleanStrict(),
                running = parts[2].toBooleanStrict(),
                bearingDegrees = parts[3].toDouble(),
                speedMetersPerSecond = parts[4].toDouble(),
            )
        }.getOrNull()
    }
}

data class DaemonReposition(
    val generation: Long,
    val point: GeoPoint,
) {
    fun encode(): String = String.format(
        Locale.US,
        "%d|%.10f|%.10f",
        generation,
        point.latitude,
        point.longitude,
    )

    companion object {
        fun decode(value: String): DaemonReposition? = runCatching {
            val parts = value.trim().split('|')
            DaemonReposition(
                generation = parts[0].toLong(),
                point = GeoPoint(parts[1].toDouble(), parts[2].toDouble()),
            )
        }.getOrNull()
    }
}

data class DaemonRoute(
    val generation: Long,
    val active: Boolean,
    val waypoints: List<GeoPoint>,
    val origin: GeoPoint? = null,
    val plan: WalkPlan = WalkPlan(),
) {
    fun encode(): String = buildString {
        append(generation)
        append('|')
        append(active)
        if (origin != null) append("|@${origin.latitude},${origin.longitude},${plan.mode},${plan.count}")
        waypoints.forEach { point ->
            append('|')
            append(String.format(Locale.US, "%.10f,%.10f", point.latitude, point.longitude))
        }
    }

    companion object {
        fun decode(value: String): DaemonRoute? = runCatching {
            val parts = value.trim().split('|')
            require(parts.size >= 2)
            val meta = parts.getOrNull(2)?.takeIf { it.startsWith("@") }?.drop(1)?.split(',')
            DaemonRoute(
                origin = meta?.let { GeoPoint(it[0].toDouble(), it[1].toDouble()) },
                plan = meta?.let { WalkPlan(WalkMode.valueOf(it[2]), it[3].toInt()) } ?: WalkPlan(),
                generation = parts[0].toLong(),
                active = parts[1].toBooleanStrict(),
                waypoints = parts.drop(if (meta == null) 2 else 3).filter(String::isNotBlank).map { encoded ->
                    val coordinate = encoded.split(',')
                    require(coordinate.size == 2)
                    GeoPoint(coordinate[0].toDouble(), coordinate[1].toDouble())
                },
            )
        }.getOrNull()
    }
}

data class DaemonSnapshot(
    val point: GeoPoint,
    val altitudeMeters: Double,
    val accuracyMeters: Float,
    val bearingDegrees: Double,
    val speedMetersPerSecond: Double,
    val running: Boolean,
    val enabled: Boolean,
    val wallTimeMillis: Long,
    val elapsedRealtimeNanos: Long,
    val stateGeneration: Long,
    val appliedControlGeneration: Long,
    val completedRoute: Long = 0L,
    val currentRoute: Long = 0L,
    val walkStatus: WalkStatus = WalkStatus(),
) {
    fun includesTeleport(fence: Long): Boolean = appliedControlGeneration >= fence

    fun encode(): String = String.format(
        Locale.US,
        "1|%.10f|%.10f|%.3f|%.3f|%.8f|%.8f|%b|%b|%d|%d|%d|%d|%d",
        point.latitude,
        point.longitude,
        altitudeMeters,
        accuracyMeters,
        bearingDegrees,
        speedMetersPerSecond,
        running,
        enabled,
        wallTimeMillis,
        elapsedRealtimeNanos,
        stateGeneration,
        appliedControlGeneration,
        completedRoute,
    ) + if (currentRoute == 0L) "" else "|$currentRoute|${walkStatus.trip}|${walkStatus.returning}"

    fun toLocationState(): LocationState = LocationState(
        point = point,
        altitudeMeters = altitudeMeters,
        horizontalAccuracyMeters = accuracyMeters,
        bearingDegrees = bearingDegrees,
        configuredSpeedMetersPerSecond = speedMetersPerSecond,
        running = running,
        simulationEnabled = enabled,
        wallTimeMillis = wallTimeMillis,
        elapsedRealtimeNanos = elapsedRealtimeNanos,
        generation = stateGeneration,
    )

    companion object {
        fun from(state: LocationState, appliedControlGeneration: Long = 0L) = DaemonSnapshot(
            point = state.point,
            altitudeMeters = state.altitudeMeters,
            accuracyMeters = state.horizontalAccuracyMeters,
            bearingDegrees = state.bearingDegrees,
            speedMetersPerSecond = state.configuredSpeedMetersPerSecond,
            running = state.running,
            enabled = state.simulationEnabled,
            wallTimeMillis = state.wallTimeMillis,
            elapsedRealtimeNanos = state.elapsedRealtimeNanos,
            stateGeneration = state.generation,
            appliedControlGeneration = appliedControlGeneration,
        )

        fun decode(value: String): DaemonSnapshot? = runCatching {
            val parts = value.trim().split('|')
            require(parts[0] == "1")
            DaemonSnapshot(
                point = GeoPoint(parts[1].toDouble(), parts[2].toDouble()),
                altitudeMeters = parts[3].toDouble(),
                accuracyMeters = parts[4].toFloat(),
                bearingDegrees = parts[5].toDouble(),
                speedMetersPerSecond = parts[6].toDouble(),
                running = parts[7].toBooleanStrict(),
                enabled = parts[8].toBooleanStrict(),
                wallTimeMillis = parts[9].toLong(),
                elapsedRealtimeNanos = parts[10].toLong(),
                stateGeneration = parts[11].toLong(),
                appliedControlGeneration = parts[12].toLong(),
                completedRoute = parts.getOrNull(13)?.toLong() ?: 0L,
                currentRoute = parts.getOrNull(14)?.toLong() ?: 0L,
                walkStatus = WalkStatus(parts.getOrNull(15)?.toInt() ?: 1, parts.getOrNull(16)?.toBooleanStrict() ?: false),
            )
        }.getOrNull()
    }
}
