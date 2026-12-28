package com.mapscoms.shared.protocol

import kotlinx.serialization.Serializable

/**
 * Message payload transmitted over [WearablePaths.MSG_NAV_ENDED].
 * Replaces the legacy private class in WearDataSender with a shared model.
 *
 * @property type Retained as "NAVIGATION_ENDED" for backward compatibility with existing tests.
 * @property reason Reason navigation ended (e.g. "ARRIVED", "CLEARED").
 * @property timestamp Epoch millisecond timestamp when navigation ended.
 */
@Serializable
data class NavigationEndedPayload(
    val type: String = "NAVIGATION_ENDED",
    val reason: String = "ARRIVED",
    val destinationStop: String? = null,
    val timestamp: Long = 0L
)
