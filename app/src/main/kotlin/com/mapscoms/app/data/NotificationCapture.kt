package com.mapscoms.app.data

/**
 * Anonymized, redacted snapshot of a Google Maps public transport notification.
 * Safe to log, inspect, copy to clipboard, or share for debugging without exposing PII.
 */
data class NotificationCapture(
    val timestamp: Long,
    val packageName: String,
    val channelId: String?,
    val category: String?,
    val rawFieldCount: Int,
    val redactedFields: Map<String, String>,
    val redactedFormattedDump: String,
    val hasZeroWidthSpaces: Boolean
)
