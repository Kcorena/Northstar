package com.kcorena.gpsjoystick.location

sealed interface DeliveryStatus {
    data object Inactive : DeliveryStatus
    data object Starting : DeliveryStatus
    data object Publishing : DeliveryStatus
    data class Error(val message: String) : DeliveryStatus
}
