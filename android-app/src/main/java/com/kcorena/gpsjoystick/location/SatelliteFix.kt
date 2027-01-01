package com.kcorena.gpsjoystick.location

import com.kcorena.gpsjoystick.R
import com.kcorena.gpsjoystick.domain.GeoPoint
import com.kcorena.gpsjoystick.domain.Geodesy

// Some phones continue reporting the simulated coordinate with a new timestamp
// and no mock flag. Compare against the stopped session, not just the clock.
internal fun repeatsSimulation(point: GeoPoint, previous: GeoPoint, accuracy: Float?): Boolean {
    val meters = Geodesy.distanceMeters(previous, point)
    return meters < 1.0 || (meters < 40.0 && accuracy != null &&
        VirtualLocationFingerprint.matchesAccuracy(accuracy))
}

internal fun freshSatelliteTime(measured: Long, since: Long, now: Long) =
    measured >= since && measured in (now - 10_000L)..(now + 2_000L)

// Read only active, checksummed RMC sentences. Never log or store raw NMEA.
internal fun satelliteFix(message: String): DevicePosition? {
    val line = message.trimEnd()
    if (!line.startsWith("\$GPRMC,") && !line.startsWith("\$GNRMC,")) return null
    val star = line.indexOf('*')
    if (star < 7 || star + 3 != line.length) return null
    val body = line.substring(1, star)
    val checksum = body.fold(0) { sum, char -> sum xor char.code }
    if (checksum != line.substring(star + 1).toIntOrNull(16)) return null
    val parts = body.split(',')
    if (parts.size < 10 || parts[2] != "A" ||
        parts.getOrNull(12) !in listOf(null, "", "A", "D", "F", "R", "P")) return null
    val lat = coordinate(parts[3], parts[4], "N", "S", 90) ?: return null
    val lon = coordinate(parts[5], parts[6], "E", "W", 180) ?: return null
    val speed = parts[7].toFloatOrNull() ?: 0f
    val course = parts[8].toFloatOrNull()?.takeIf { it >= 0 && it < 360 && speed > .8f }
    return DevicePosition(GeoPoint(lat, lon), course, R.string.satellite_fix)
}

private fun coordinate(value: String, side: String, pos: String, neg: String, limit: Int): Double? {
    val digits = if (limit == 90) 2 else 3
    if (value.substringBefore('.').length != digits + 2 || value.any { !it.isDigit() && it != '.' }) return null
    val degrees = value.take(digits).toIntOrNull() ?: return null
    val minutes = value.drop(digits).toDoubleOrNull() ?: return null
    val result = degrees + minutes / 60.0
    if (minutes >= 60 || result > limit) return null
    return when (side) {
        pos -> result
        neg -> -result
        else -> null
    }
}
