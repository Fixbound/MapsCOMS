package com.mapscoms.shared.protocol

import kotlinx.serialization.Serializable

/**
 * Message payload transmitted over [WearablePaths.MSG_REMOTE_LAUNCH].
 * Dispatched when the companion phone app opens/resumes to prepare or wake the watch companion app.
 *
 * @property timestamp Epoch millisecond timestamp when the launch signal was initiated.
 */
@Serializable
data class RemoteLaunchPayload(
    val timestamp: Long = 0L
)
