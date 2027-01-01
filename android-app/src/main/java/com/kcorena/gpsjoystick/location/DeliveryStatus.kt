package com.kcorena.gpsjoystick.location

sealed interface DeliveryStatus {
    data object Inactive : DeliveryStatus
    data object Starting : DeliveryStatus
    data object Publishing : DeliveryStatus
    data object Stopping : DeliveryStatus
    data class StopFailed(@androidx.annotation.StringRes val reason: Int, val detail: String? = null) : DeliveryStatus
    data class Error(@androidx.annotation.StringRes val reason: Int, val detail: String? = null) : DeliveryStatus
}
