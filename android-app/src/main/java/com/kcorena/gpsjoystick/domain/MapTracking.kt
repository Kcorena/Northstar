package com.kcorena.gpsjoystick.domain

internal enum class CameraStep { BROWSE, CENTER, TRACK, HOLD }

// MapLibre uses physical pixels for camera padding. Keep the pin tip, the
// heading overlay and the gesture focus on the very same map coordinate.
internal fun mapBottomInset(height: Int) = height * .25
internal fun mapFocusY(height: Int) = ((height - mapBottomInset(height)) / 2).toFloat()

// At the renderer's maximum a single street or building can fill the screen.
// Stop the automatic move at street scale. Keep a closer manual zoom intact.
internal const val MAX_MAP_ZOOM = 19.0
internal fun teleportZoom(current: Double, maximum: Double, bothVisible: Boolean) =
    if (bothVisible) maxOf(current, minOf(17.5, maximum)) else current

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
    if (previous.running || previous.bearingDegrees != current.bearingDegrees || previous.point != current.point) {
        return CameraStep.CENTER
    }
    return CameraStep.BROWSE
}

// Give nearby streets a short pan and distant destinations a bounded flight.
internal fun searchDuration(meters: Double): Int =
    (420 + 110 * kotlin.math.ln(1.0 + meters.coerceAtLeast(0.0) / 150.0)).toInt().coerceIn(420, 1050)
