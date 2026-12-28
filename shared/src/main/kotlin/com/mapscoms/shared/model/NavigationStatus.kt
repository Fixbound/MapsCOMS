package com.mapscoms.shared.model

import kotlinx.serialization.Serializable

@Serializable
enum class NavigationStatus {
    IDLE,
    NAVIGATING,
    ARRIVED
}
