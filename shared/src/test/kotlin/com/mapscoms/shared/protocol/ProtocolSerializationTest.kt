package com.mapscoms.shared.protocol

import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.shared.model.TransitLegPhase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

class ProtocolSerializationTest {

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    @Test
    fun testWearablePathsConstants() {
        val paths = listOf(
            WearablePaths.DATA_TRANSIT,
            WearablePaths.DATA_TRANSIT_STATE,
            WearablePaths.DATA_SETTINGS,
            WearablePaths.MSG_ALERT,
            WearablePaths.MSG_NAV_ENDED,
            WearablePaths.MSG_REMOTE_LAUNCH,
            WearablePaths.MSG_STOP_MONITORING,
            WearablePaths.MSG_TEST_ALERT
        )

        for (path in paths) {
            assertTrue(path.startsWith("/"), "Path must start with '/': $path")
            assertTrue(path.length > 1, "Path must not be empty or root only: $path")
        }

        assertEquals("/app/remote_launch", WearablePaths.MSG_REMOTE_LAUNCH)
        assertEquals("/transit/stop_monitoring", WearablePaths.MSG_STOP_MONITORING)
        assertEquals("/transit/test_alert", WearablePaths.MSG_TEST_ALERT)
    }

    @Test
    fun testAlertPayloadRoundTrip() {
        val payload = AlertPayload(
            alertType = AlertType.IMMEDIATE_EXIT,
            stops = 1,
            message = "Próxima estación: Callao"
        )

        val encoded = json.encodeToString(AlertPayload.serializer(), payload)
        assertTrue(encoded.contains("\"alertType\":\"IMMEDIATE_EXIT\""))
        assertTrue(encoded.contains("\"stops\":1"))
        assertTrue(encoded.contains("\"message\":\"Próxima estación: Callao\""))

        val decoded = json.decodeFromString(AlertPayload.serializer(), encoded)
        assertEquals(AlertType.IMMEDIATE_EXIT, decoded.alertType)
        assertEquals(1, decoded.stops)
        assertEquals("Próxima estación: Callao", decoded.message)
    }

    @Test
    fun testAlertPayloadDefaults() {
        val payload = AlertPayload(stops = 2)
        val encoded = json.encodeToString(AlertPayload.serializer(), payload)

        assertTrue(encoded.contains("\"alertType\":\"APPROACHING\""))
        assertTrue(encoded.contains("\"stops\":2"))

        val decoded = json.decodeFromString(AlertPayload.serializer(), encoded)
        assertEquals(AlertType.APPROACHING, decoded.alertType)
        assertEquals(2, decoded.stops)
        assertNull(decoded.message)
    }

    @Test
    fun testAlertPayloadBackwardCompatibilityWithLegacyJson() {
        // Legacy payload emitted by earlier WearDataSender: {"type":"ALERT","stops":2}
        val legacyJson = "{\"type\":\"ALERT\",\"stops\":2}"
        val decoded = json.decodeFromString(AlertPayload.serializer(), legacyJson)

        assertEquals(AlertType.APPROACHING, decoded.alertType)
        assertEquals(2, decoded.stops)
        assertNull(decoded.message)
    }

    @Test
    fun testStopMonitoringPayloadRoundTrip() {
        val payload = StopMonitoringPayload(
            reason = "USER_REQUEST",
            timestamp = 1700000000123L
        )

        val encoded = json.encodeToString(StopMonitoringPayload.serializer(), payload)
        assertTrue(encoded.contains("\"reason\":\"USER_REQUEST\""))
        assertTrue(encoded.contains("\"timestamp\":1700000000123"))

        val decoded = json.decodeFromString(StopMonitoringPayload.serializer(), encoded)
        assertEquals("USER_REQUEST", decoded.reason)
        assertEquals(1700000000123L, decoded.timestamp)
    }

    @Test
    fun testRemoteLaunchPayloadRoundTrip() {
        val payload = RemoteLaunchPayload(timestamp = 1700000000456L)
        val encoded = json.encodeToString(RemoteLaunchPayload.serializer(), payload)

        assertTrue(encoded.contains("\"timestamp\":1700000000456"))

        val decoded = json.decodeFromString(RemoteLaunchPayload.serializer(), encoded)
        assertEquals(1700000000456L, decoded.timestamp)
    }

    @Test
    fun testNavigationEndedPayloadRoundTrip() {
        val payload = NavigationEndedPayload(timestamp = 1700000000789L)
        val encoded = json.encodeToString(NavigationEndedPayload.serializer(), payload)

        assertTrue(encoded.contains("\"type\":\"NAVIGATION_ENDED\""))
        assertTrue(encoded.contains("\"timestamp\":1700000000789"))

        val decoded = json.decodeFromString(NavigationEndedPayload.serializer(), encoded)
        assertEquals("NAVIGATION_ENDED", decoded.type)
        assertEquals("ARRIVED", decoded.reason)
        assertEquals(1700000000789L, decoded.timestamp)
    }

    @Test
    fun testForwardCompatibilityWithUnknownKeys() {
        val futureJson = "{\"alertType\":\"TEST\",\"stops\":0,\"message\":\"hello\",\"futureField\":12345,\"nested\":{\"x\":true}}"
        val decoded = json.decodeFromString(AlertPayload.serializer(), futureJson)

        assertEquals(AlertType.TEST, decoded.alertType)
        assertEquals(0, decoded.stops)
        assertEquals("hello", decoded.message)
    }

    @Test
    fun testTransitDataDefaultsAndSerialization() {
        val defaultData = TransitData()
        assertEquals(TransitLegPhase.RIDING, defaultData.legPhase)
        assertNull(defaultData.transferLine)
        assertNull(defaultData.transferStop)
        assertNull(defaultData.transferEtaMinutes)
        assertNull(defaultData.transferLineColorArgb)
        assertFalse(defaultData.isStalled)
        assertEquals(0L, defaultData.stalledDurationSeconds)
        assertFalse(defaultData.isGenericCountdown)

        val transferData = TransitData(
            routeLine = "D",
            legPhase = TransitLegPhase.TRANSFER,
            transferLine = "C",
            transferStop = "Diagonal Norte",
            transferEtaMinutes = 3,
            transferLineColorArgb = 0xFF0167B2.toInt(),
            isStalled = true,
            stalledDurationSeconds = 120L,
            isGenericCountdown = true
        )
        val encoded = json.encodeToString(TransitData.serializer(), transferData)
        val decoded = json.decodeFromString(TransitData.serializer(), encoded)
        assertEquals(transferData, decoded)
    }
}
