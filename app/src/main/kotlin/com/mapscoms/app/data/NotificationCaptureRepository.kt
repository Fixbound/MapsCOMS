package com.mapscoms.app.data

import com.mapscoms.shared.model.TransitData
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Singleton
class NotificationCaptureRepository @Inject constructor() {

    private val _latestCapture = MutableStateFlow<NotificationCapture?>(null)
    val latestCapture: StateFlow<NotificationCapture?> = _latestCapture.asStateFlow()

    fun recordCapture(
        packageName: String,
        channelId: String?,
        category: String?,
        postTime: Long,
        rawFields: Map<String, String>,
        currentTransitData: TransitData?
    ) {
        var hasZws = false
        val redactedMap = LinkedHashMap<String, String>(rawFields.size)

        for ((key, value) in rawFields) {
            if (NotificationRedactor.hasZeroWidthSpaces(value)) {
                hasZws = true
            }
            redactedMap[key] = NotificationRedactor.redact(value, currentTransitData)
        }

        val dumpBuilder = StringBuilder()
        dumpBuilder.appendLine("=== MapsCOMS Redacted Notification Capture ===")
        dumpBuilder.appendLine("Timestamp: $postTime")
        dumpBuilder.appendLine("Package: $packageName")
        dumpBuilder.appendLine("Channel: ${channelId ?: "unknown"}")
        dumpBuilder.appendLine("Category: ${category ?: "unknown"}")
        dumpBuilder.appendLine("Zero-Width Spaces Detected: $hasZws")
        dumpBuilder.appendLine("--- Extracted Notification Fields ---")
        for ((key, value) in redactedMap) {
            dumpBuilder.appendLine("$key: $value")
        }
        dumpBuilder.append("=== End of Capture ===")

        _latestCapture.value = NotificationCapture(
            timestamp = postTime,
            packageName = packageName,
            channelId = channelId,
            category = category,
            rawFieldCount = rawFields.size,
            redactedFields = redactedMap,
            redactedFormattedDump = dumpBuilder.toString(),
            hasZeroWidthSpaces = hasZws
        )
    }

    fun clear() {
        _latestCapture.value = null
    }
}
