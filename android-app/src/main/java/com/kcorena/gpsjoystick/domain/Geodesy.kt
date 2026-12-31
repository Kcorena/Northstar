package com.kcorena.gpsjoystick.domain

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sqrt
import kotlin.math.sin

object Geodesy {
    private const val EarthRadiusMeters = 6_371_008.8

    fun destination(
        start: GeoPoint,
        bearingDegrees: Double,
        distanceMeters: Double,
    ): GeoPoint {
        if (distanceMeters == 0.0) return start

        val angularDistance = distanceMeters / EarthRadiusMeters
        val bearing = Math.toRadians(LocationState.normalizeBearing(bearingDegrees))
        val latitude = Math.toRadians(start.latitude)
        val longitude = Math.toRadians(start.longitude)

        val destinationLatitude = asin(
            sin(latitude) * cos(angularDistance) +
                cos(latitude) * sin(angularDistance) * cos(bearing),
        )
        val destinationLongitude = longitude + atan2(
            sin(bearing) * sin(angularDistance) * cos(latitude),
            cos(angularDistance) - sin(latitude) * sin(destinationLatitude),
        )

        val normalizedLongitude =
            ((Math.toDegrees(destinationLongitude) + 540.0) % 360.0) - 180.0

        return GeoPoint(
            latitude = Math.toDegrees(destinationLatitude),
            longitude = normalizedLongitude,
        )
    }

    fun distanceMeters(from: GeoPoint, to: GeoPoint): Double {
        val latitudeDelta = Math.toRadians(to.latitude - from.latitude)
        val longitudeDelta = Math.toRadians(to.longitude - from.longitude)
        val fromLatitude = Math.toRadians(from.latitude)
        val toLatitude = Math.toRadians(to.latitude)
        val a = sin(latitudeDelta / 2.0) * sin(latitudeDelta / 2.0) +
            cos(fromLatitude) * cos(toLatitude) *
            sin(longitudeDelta / 2.0) * sin(longitudeDelta / 2.0)
        return 2.0 * EarthRadiusMeters * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    fun initialBearingDegrees(from: GeoPoint, to: GeoPoint): Double {
        val fromLatitude = Math.toRadians(from.latitude)
        val toLatitude = Math.toRadians(to.latitude)
        val longitudeDelta = Math.toRadians(to.longitude - from.longitude)
        val y = sin(longitudeDelta) * cos(toLatitude)
        val x = cos(fromLatitude) * sin(toLatitude) -
            sin(fromLatitude) * cos(toLatitude) * cos(longitudeDelta)
        return LocationState.normalizeBearing(Math.toDegrees(atan2(y, x)))
    }
}
