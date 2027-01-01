package com.kcorena.gpsjoystick.domain

internal enum class CameraStep { BROWSE, CENTER, TRACK, HOLD }

// MapLibre uses physical pixels for camera padding. Keep the pin tip, the
// heading overlay and the gesture focus on the very same map coordinate.
internal fun mapBottomInset(height: Int) = height * .25
internal fun mapFocusY(height: Int) = ((height - mapBottomInset(height)) / 2).toFloat()

// At the renderer's maximum a single street or building can fill the screen.
// Stop the automatic move at street scale. Keep a closer manual zoom intact.
internal const val MAX_MAP_ZOOM = 19.0
internal data class LandingZoom(val approach: Double, val finish: Double)

// A pin can be on a different continent from the old dot. Its landing should
// depend only on the street scale and the user's current zoom.
internal fun teleportZoom(current: Double, maximum: Double): LandingZoom {
    val finish = maxOf(current, 17.5).coerceAtMost(maximum)
    return LandingZoom(minOf(current, finish - .65).coerceAtLeast(0.0), finish)
}

// A preview overlays the current session. Closing it reveals the latest
// active route or the unfinished draft, not a snapshot from when it opened.
internal fun visibleRoute(
    preview: List<GeoPoint>?,
    draft: List<GeoPoint>,
    active: List<GeoPoint>,
): List<GeoPoint> = preview ?: draft.ifEmpty { active }

internal fun cameraStep(previous: LocationState?, current: LocationState, previewing: Boolean, centered: Boolean): CameraStep {
    if (previewing) return CameraStep.BROWSE
    if (previous == null) return CameraStep.CENTER
    if (current.running) {
        if (!centered || !previous.running) return CameraStep.CENTER
        return if (previous.point != current.point) CameraStep.TRACK else CameraStep.HOLD
    }
    // A daemon round-trip rounds coordinates to ten decimals. Do not cancel
    // an in-flight camera move for a sub-centimeter change in a paused point.
    val moved = previous.point != current.point && Geodesy.distanceMeters(previous.point, current.point) >= .01
    if (previous.running || previous.bearingDegrees != current.bearingDegrees || moved) {
        return CameraStep.CENTER
    }
    return CameraStep.BROWSE
}

// Give nearby streets a short pan and distant destinations a bounded flight.
internal fun searchDuration(meters: Double): Int =
    (420 + 110 * kotlin.math.ln(1.0 + meters.coerceAtLeast(0.0) / 150.0)).toInt().coerceIn(420, 1050)
