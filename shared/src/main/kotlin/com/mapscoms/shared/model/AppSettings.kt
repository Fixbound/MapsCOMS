package com.mapscoms.shared.model

import kotlinx.serialization.Serializable

@Serializable
enum class AlertPresentationMode {
    FOREGROUND_TEMP,
    FOREGROUND_STAY,
    NOTIFICATION_ONLY
}

@Serializable
enum class HapticPattern {
    GENTLE,
    STANDARD,
    STRONG,
    CONTINUOUS
}

@Serializable
data class AppSettings(
    val alertThreshold: Int = 2,
    val alertEnabled: Boolean = true,
    val alertPresentationMode: AlertPresentationMode = AlertPresentationMode.FOREGROUND_TEMP,
    val hapticPattern: HapticPattern = HapticPattern.STANDARD
)
