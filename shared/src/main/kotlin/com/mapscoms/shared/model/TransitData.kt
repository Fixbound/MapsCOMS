package com.mapscoms.shared.model

import kotlinx.serialization.Serializable

@Serializable
enum class TransitLegPhase {
    RIDING,
    WALKING,
    BOARDING,
    TRANSFER
}

@Serializable
data class TransitData(
    val routeLine: String? = null,
    val currentStop: String? = null,
    val nextStop: String? = null,
    val destinationStop: String? = null,
    val remainingStops: Int = -1,
    val etaMinutes: Int? = null,
    val isAlightWarning: Boolean = false,
    val status: NavigationStatus = NavigationStatus.IDLE,
    val timestamp: Long = 0L,
    val routeColorArgb: Int? = null,
    val stops: List<String> = emptyList(),
    val currentStopIndex: Int = -1,
    val legPhase: TransitLegPhase = TransitLegPhase.RIDING,
    val transferLine: String? = null,
    val transferStop: String? = null,
    val transferEtaMinutes: Int? = null,
    val transferLineColorArgb: Int? = null,
    val isStalled: Boolean = false,
    val stalledDurationSeconds: Long = 0L,
    val isGenericCountdown: Boolean = false
)
