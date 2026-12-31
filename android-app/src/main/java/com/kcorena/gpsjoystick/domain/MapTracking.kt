package com.kcorena.gpsjoystick.domain

internal enum class CameraStep { BROWSE, CENTER, TRACK, HOLD }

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
