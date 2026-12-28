package com.mapscoms.shared.protocol

import kotlinx.serialization.Serializable

/**
 * Message payload transmitted over [WearablePaths.MSG_STOP_MONITORING].
 * Instructs the recipient to terminate active transit monitoring, clear state, and dismiss the UI.
 *
 * @property reason Reason for stopping (e.g., "USER_REQUEST", "TIMEOUT", "NOTIFICATION_REMOVED").
 * @property timestamp Epoch millisecond timestamp when the stop command was issued.
 */
@Serializable
data class StopMonitoringPayload(
    val reason: String = "USER_REQUEST",
    val timestamp: Long = 0L
)
