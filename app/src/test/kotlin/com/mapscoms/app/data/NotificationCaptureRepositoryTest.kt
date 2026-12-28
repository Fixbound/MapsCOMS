package com.mapscoms.app.data

import com.mapscoms.shared.model.TransitData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotificationCaptureRepositoryTest {

    @Test
    fun `initial state is null and recordCapture updates latestCapture`() {
        val repo = NotificationCaptureRepository()
        assertNull(repo.latestCapture.value)

        val rawFields = mapOf(
            "android.title" to "Línea 152 hacia Retiro",
            "android.text" to "Quedan 3 paradas (8 min)",
            "android.bigText" to "Bajate en Santa Fe y Callao"
        )
        val transitData = TransitData(
            routeLine = "152",
            nextStop = "Santa Fe y Callao",
            destinationStop = "Retiro"
        )

        repo.recordCapture(
            packageName = "com.google.android.apps.maps",
            channelId = "navigation_channel",
            category = "navigation",
            postTime = 1_700_000_000_000L,
            rawFields = rawFields,
            currentTransitData = transitData
        )

        val capture = repo.latestCapture.value
        assertNotNull(capture)
        assertEquals(1_700_000_000_000L, capture.timestamp)
        assertEquals("com.google.android.apps.maps", capture.packageName)
        assertEquals("navigation_channel", capture.channelId)
        assertEquals("navigation", capture.category)
        assertEquals(3, capture.rawFieldCount)

        // Verifies PII redaction inside capture
        assertEquals("Línea 152 hacia [DESTINATION_STOP]", capture.redactedFields["android.title"])
        assertEquals("Bajate en [NEXT_STOP]", capture.redactedFields["android.bigText"])
        assertEquals("Quedan 3 paradas (8 min)", capture.redactedFields["android.text"])

        // Verifies formatted dump
        assertTrue(capture.redactedFormattedDump.contains("=== MapsCOMS Redacted Notification Capture ==="))
        assertTrue(capture.redactedFormattedDump.contains("android.title: Línea 152 hacia [DESTINATION_STOP]"))
        assertTrue(capture.redactedFormattedDump.contains("=== End of Capture ==="))
    }

    @Test
    fun `clear resets latestCapture to null`() {
        val repo = NotificationCaptureRepository()
        repo.recordCapture(
            packageName = "com.google.android.apps.maps",
            channelId = "nav",
            category = "nav",
            postTime = 123L,
            rawFields = mapOf("android.title" to "Test"),
            currentTransitData = null
        )
        assertNotNull(repo.latestCapture.value)

        repo.clear()
        assertNull(repo.latestCapture.value)
    }
}
