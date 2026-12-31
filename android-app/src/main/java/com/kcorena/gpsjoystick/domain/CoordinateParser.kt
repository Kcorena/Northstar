package com.kcorena.gpsjoystick.domain

object CoordinateParser {
    fun parse(value: String): GeoPoint? {
        val normalized = buildString(value.length) {
            value.forEach { character ->
                append(
                    when (character) {
                        '－', '−' -> '-'
                        '，' -> ','
                        '．' -> '.'
                        in '０'..'９' -> '0' + (character - '０')
                        else -> character
                    },
                )
            }
        }
        val parts = normalized.trim().split(Regex("[,\\s]+"))
        if (parts.size != 2) return null
        val latitude = parts[0].toDoubleOrNull() ?: return null
        val longitude = parts[1].toDoubleOrNull() ?: return null
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
        return GeoPoint(latitude, longitude)
    }
}
