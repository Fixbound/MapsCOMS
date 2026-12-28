package com.mapscoms.shared.protocol

import kotlinx.serialization.Serializable

/**
 * Categorizes transit alert urgency and intent across the phone-watch communication channel.
 */
@Serializable
enum class AlertType {
    /** Informative notification (stage transition, line connection) */
    INFORMATIVE,

    /** Approaching destination or transfer station within threshold (e.g. 2 stops remaining) */
    APPROACHING,

    /** Immediate exit required (1 stop remaining, alight warning) */
    IMMEDIATE_EXIT,

    /** Arrival at destination */
    ARRIVAL,

    /** Diagnostic / manual test alert triggered on demand from settings or diagnostic screen */
    TEST
}

/**
 * Message payload transmitted over [WearablePaths.MSG_ALERT] and [WearablePaths.MSG_TEST_ALERT].
 *
 * @property alertType Urgency and category of alert. Defaults to [AlertType.APPROACHING].
 * @property stops Remaining stop count when applicable, or -1 if not applicable.
 * @property message Optional descriptive text or stop name associated with the alert.
 */
@Serializable
data class AlertPayload(
    val alertType: AlertType = AlertType.APPROACHING,
    val stops: Int = -1,
    val message: String? = null
)
