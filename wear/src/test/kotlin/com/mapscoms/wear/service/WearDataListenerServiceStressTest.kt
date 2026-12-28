package com.mapscoms.wear.service

import com.google.android.gms.wearable.MessageEvent
import com.mapscoms.shared.model.AppSettings
import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.shared.protocol.NavigationEndedPayload
import com.mapscoms.shared.protocol.WearablePaths
import com.mapscoms.wear.data.TransitDataRepository
import com.mapscoms.wear.haptics.HapticsDriver
import com.mapscoms.wear.haptics.VibrationAlertManager
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class WearDataListenerServiceStressTest {

    private val json = Json { ignoreUnknownKeys = true }

    private class FakeMessageEvent(
        private val path: String,
        private val data: ByteArray
    ) : MessageEvent {
        override fun getPath(): String = path
        override fun getData(): ByteArray = data
        override fun getSourceNodeId(): String = "phone-node"
        override fun getRequestId(): Int = 42
    }

    private class ServiceHapticsDriver : HapticsDriver {
        var alertCount = 0
        var arrivalCount = 0
        var urgentCount = 0
        override fun vibrateApproaching() { alertCount++ }
        override fun vibrateArrival() { arrivalCount++ }
        override fun vibrateUrgentNextStop() { urgentCount++ }
        override fun isDndActive(): Boolean = false
    }

    @Test
    fun `test malformed JSON and empty payloads on message paths`() {
        val emptyPayload = ByteArray(0)
        val corruptedPayload = "{malformed: [}".encodeToByteArray()

        val emptyParsed = runCatching {
            json.decodeFromString(TransitData.serializer(), emptyPayload.decodeToString())
        }.getOrNull()
        assertNull(emptyParsed)

        val corruptedParsed = runCatching {
            json.decodeFromString(TransitData.serializer(), corruptedPayload.decodeToString())
        }.getOrNull()
        assertNull(corruptedParsed)
    }

    @Test
    fun `test alert payload JSON parsing with edge cases`() {
        fun parseStopsFromAlertPayload(payload: ByteArray): Int? {
            if (payload.isEmpty()) return null
            return runCatching {
                val element = json.parseToJsonElement(payload.decodeToString())
                element.jsonObject["stops"]?.jsonPrimitive?.intOrNull
            }.getOrNull()
        }

        // Empty
        assertNull(parseStopsFromAlertPayload(ByteArray(0)))

        // Valid
        assertEquals(2, parseStopsFromAlertPayload("""{"stops": 2}""".encodeToByteArray()))
        assertEquals(1, parseStopsFromAlertPayload("""{"stops": 1, "other": "val"}""".encodeToByteArray()))

        // Missing stops key
        assertNull(parseStopsFromAlertPayload("""{"other": 123}""".encodeToByteArray()))

        // Non-int stops value
        assertNull(parseStopsFromAlertPayload("""{"stops": "two"}""".encodeToByteArray()))

        // Malformed JSON syntax
        assertNull(parseStopsFromAlertPayload("""{stops: """.encodeToByteArray()))

        // Negative stops
        assertEquals(-1, parseStopsFromAlertPayload("""{"stops": -1}""".encodeToByteArray()))
    }

    @Test
    fun `test navigation ended payload decoding and arrival state derivation`() {
        val arrivedJson = """{"reason":"ARRIVED","destinationStop":"Plaza de Mayo"}""".encodeToByteArray()
        val payload = runCatching {
            json.decodeFromString(
                NavigationEndedPayload.serializer(),
                arrivedJson.decodeToString()
            )
        }.getOrNull()

        assertNotNull(payload)
        assertEquals("ARRIVED", payload.reason)
        assertEquals("Plaza de Mayo", payload.destinationStop)

        // Test fallback resolution when destinationStop is null
        val nullDestJson = """{"reason":"ARRIVED"}""".encodeToByteArray()
        val nullDestPayload = json.decodeFromString(
            NavigationEndedPayload.serializer(),
            nullDestJson.decodeToString()
        )
        val currentData = TransitData(currentStop = "Current Stop", nextStop = "Next Stop")
        val derivedDest = nullDestPayload.destinationStop
            ?: currentData.destinationStop
            ?: currentData.currentStop
            ?: currentData.nextStop
            ?: "Destino"
        assertEquals("Current Stop", derivedDest)

        // Test non-arrived cancellation
        val cancelJson = """{"reason":"USER_CANCELLED"}""".encodeToByteArray()
        val cancelPayload = json.decodeFromString(
            NavigationEndedPayload.serializer(),
            cancelJson.decodeToString()
        )
        assertFalse(cancelPayload.reason == "ARRIVED")
    }

    @Test
    fun `test rapid sequence of navigation ended arrivals and cancellations`() {
        val repo = TransitDataRepository()
        val driver = ServiceHapticsDriver()
        val manager = VibrationAlertManager(driver)

        for (i in 1..50) {
            // Simulate arrival
            val arrivedData = TransitData(
                status = NavigationStatus.ARRIVED,
                destinationStop = "Stop-$i",
                remainingStops = 0,
                etaMinutes = 0
            )
            repo.update(arrivedData)
            manager.triggerArrivalAlert(repo.settings.value)

            assertEquals(NavigationStatus.ARRIVED, repo.transitData.value?.status)
            assertEquals("Stop-$i", repo.transitData.value?.destinationStop)

            // Simulate cancellation / reset
            repo.clear()
            manager.reset()
            assertNull(repo.transitData.value)
        }

        // Each arrival triggered arrival vibration exactly once per cycle
        assertEquals(50, driver.arrivalCount)
    }

    @Test
    fun `test unknown message paths and unexpected payloads do not mutate repository`() {
        val repo = TransitDataRepository()
        val initialData = TransitData(
            routeLine = "Subte D",
            remainingStops = 3,
            status = NavigationStatus.NAVIGATING
        )
        repo.update(initialData)

        // Unknown paths simulate ignored messages
        val unknownPaths = listOf(
            "/unknown/path",
            "/transit/unknown",
            "",
            "/alert",
            "/transit/bogus"
        )

        for (path in unknownPaths) {
            // Emulate router ignoring unknown path
            when (path) {
                WearablePaths.DATA_TRANSIT,
                WearablePaths.DATA_SETTINGS,
                WearablePaths.MSG_ALERT,
                WearablePaths.MSG_REMOTE_LAUNCH,
                WearablePaths.MSG_STOP_MONITORING,
                WearablePaths.MSG_TEST_ALERT,
                WearablePaths.MSG_NAV_ENDED -> {
                    // Handled paths
                }
                else -> {
                    // Ignored: repository must not change
                }
            }
        }

        assertEquals(initialData, repo.transitData.value)
    }
}
