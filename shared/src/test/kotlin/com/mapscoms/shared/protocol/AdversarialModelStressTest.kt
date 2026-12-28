package com.mapscoms.shared.protocol

import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.shared.model.TransitLegPhase
import com.mapscoms.shared.parser.TransitDataParser
import kotlin.system.measureTimeMillis
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Adversarial stress harness targeting serialization, deserialization,
 * edge cases, boundary values, and parser robustness for Milestone 1.
 */
class AdversarialModelStressTest {

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    // =========================================================================
    // 1. Empty and Default Payload Stress Tests
    // =========================================================================

    @Test
    fun testEmptyJsonObjectProducesValidDefaultsAcrossAllPayloads() {
        val emptyJson = "{}"

        // AlertPayload defaults
        val alert = json.decodeFromString(AlertPayload.serializer(), emptyJson)
        assertEquals(AlertType.APPROACHING, alert.alertType)
        assertEquals(-1, alert.stops)
        assertNull(alert.message)

        // StopMonitoringPayload defaults
        val stop = json.decodeFromString(StopMonitoringPayload.serializer(), emptyJson)
        assertEquals("USER_REQUEST", stop.reason)
        assertEquals(0L, stop.timestamp)

        // RemoteLaunchPayload defaults
        val launch = json.decodeFromString(RemoteLaunchPayload.serializer(), emptyJson)
        assertEquals(0L, launch.timestamp)

        // NavigationEndedPayload defaults
        val ended = json.decodeFromString(NavigationEndedPayload.serializer(), emptyJson)
        assertEquals("NAVIGATION_ENDED", ended.type)
        assertEquals("ARRIVED", ended.reason)
        assertEquals(0L, ended.timestamp)

        // TransitData defaults
        val transit = json.decodeFromString(TransitData.serializer(), emptyJson)
        assertNull(transit.routeLine)
        assertNull(transit.currentStop)
        assertNull(transit.nextStop)
        assertNull(transit.destinationStop)
        assertEquals(-1, transit.remainingStops)
        assertNull(transit.etaMinutes)
        assertFalse(transit.isAlightWarning)
        assertEquals(NavigationStatus.IDLE, transit.status)
        assertEquals(0L, transit.timestamp)
        assertNull(transit.routeColorArgb)
        assertTrue(transit.stops.isEmpty())
        assertEquals(-1, transit.currentStopIndex)
        assertEquals(TransitLegPhase.RIDING, transit.legPhase)
        assertNull(transit.transferLine)
        assertNull(transit.transferStop)
        assertNull(transit.transferEtaMinutes)
        assertNull(transit.transferLineColorArgb)
        assertFalse(transit.isStalled)
        assertEquals(0L, transit.stalledDurationSeconds)
        assertFalse(transit.isGenericCountdown)
    }

    // =========================================================================
    // 2. Malformed JSON and Defensive Parsing
    // =========================================================================

    @Test
    fun testMalformedJsonThrowsSerializationExceptionDefensivelyCaught() {
        val syntaxErrors = listOf(
            "",
            "   ",
            "null",
            "[]",
            "{",
            "{ \"unclosed: 1",
            "{\"key\": }",
            "{ \"stops\": "
        )

        for (malformed in syntaxErrors) {
            val alertResult = runCatching {
                json.decodeFromString(AlertPayload.serializer(), malformed)
            }
            assertTrue(alertResult.isFailure, "Expected failure for malformed alert payload syntax: '$malformed'")

            val transitResult = runCatching {
                json.decodeFromString(TransitData.serializer(), malformed)
            }
            assertTrue(transitResult.isFailure, "Expected failure for malformed transit payload syntax: '$malformed'")
        }

        // Type mismatches for AlertPayload
        val alertTypeMismatches = listOf(
            "{ \"alertType\": 123 }",
            "{ \"alertType\": \"NON_EXISTENT\" }",
            "{ \"stops\": \"not_a_number\" }",
            "{ \"message\": [1, 2, 3] }"
        )
        for (mismatch in alertTypeMismatches) {
            val result = runCatching {
                json.decodeFromString(AlertPayload.serializer(), mismatch)
            }
            assertTrue(result.isFailure, "Expected failure for AlertPayload type mismatch: '$mismatch'")
            assertTrue(result.exceptionOrNull() is SerializationException || result.exceptionOrNull() is IllegalArgumentException)
        }

        // Type mismatches for TransitData
        val transitTypeMismatches = listOf(
            "{ \"remainingStops\": \"not_a_number\" }",
            "{ \"status\": 999 }",
            "{ \"status\": \"INVALID_STATUS\" }",
            "{ \"legPhase\": \"FLYING\" }",
            "{ \"isStalled\": \"not_bool\" }",
            "{ \"stalledDurationSeconds\": \"not_long\" }",
            "{ \"stops\": \"not_a_list\" }",
            "{ \"stops\": [1, 2, 3] }"
        )
        for (mismatch in transitTypeMismatches) {
            val result = runCatching {
                json.decodeFromString(TransitData.serializer(), mismatch)
            }
            assertTrue(result.isFailure, "Expected failure for TransitData type mismatch: '$mismatch'")
            assertTrue(result.exceptionOrNull() is SerializationException || result.exceptionOrNull() is IllegalArgumentException)
        }

        // Type mismatches for StopMonitoringPayload and RemoteLaunchPayload
        val stopMismatch = runCatching {
            json.decodeFromString(StopMonitoringPayload.serializer(), "{ \"timestamp\": \"not_long\" }")
        }
        assertTrue(stopMismatch.isFailure)

        val launchMismatch = runCatching {
            json.decodeFromString(RemoteLaunchPayload.serializer(), "{ \"timestamp\": false }")
        }
        assertTrue(launchMismatch.isFailure)
    }

    @Test
    fun testUnknownEnumVariantThrowsSerializationExceptionHandledByRunCatching() {
        // When a forward version defines a new enum constant not present in this version
        val unknownAlertEnum = "{\"alertType\":\"HYPER_EMERGENCY\",\"stops\":1}"
        val alertResult = runCatching {
            json.decodeFromString(AlertPayload.serializer(), unknownAlertEnum)
        }
        assertTrue(alertResult.isFailure)
        assertTrue(alertResult.exceptionOrNull() is SerializationException)

        val unknownPhaseEnum = "{\"legPhase\":\"TELEPORT\"}"
        val phaseResult = runCatching {
            json.decodeFromString(TransitData.serializer(), unknownPhaseEnum)
        }
        assertTrue(phaseResult.isFailure)
        assertTrue(phaseResult.exceptionOrNull() is SerializationException)
    }

    // =========================================================================
    // 3. Extra Fields / Forward Compatibility
    // =========================================================================

    @Test
    fun testDeeplyNestedAndComplexUnknownFieldsIgnoredCleanly() {
        val futurePayload = """
            {
                "alertType": "IMMEDIATE_EXIT",
                "stops": 1,
                "message": "Bájate ahora",
                "futureSchemaVersion": 4,
                "extraMetadata": {
                    "geoFence": {"lat": -34.6037, "lng": -58.3816},
                    "tags": ["subte", "urgent", null],
                    "rawTelemetry": [1, 2, 3, 4]
                },
                "unknownFlags": [true, false, null]
            }
        """.trimIndent()

        val decoded = json.decodeFromString(AlertPayload.serializer(), futurePayload)
        assertEquals(AlertType.IMMEDIATE_EXIT, decoded.alertType)
        assertEquals(1, decoded.stops)
        assertEquals("Bájate ahora", decoded.message)
    }

    @Test
    fun testTransitDataForwardCompatibilityWithSubsystemFields() {
        val futureTransitJson = """
            {
                "routeLine": "D",
                "legPhase": "TRANSFER",
                "transferLine": "C",
                "transferStop": "Diagonal Norte",
                "transferEtaMinutes": 3,
                "transferLineColorArgb": -16685134,
                "isStalled": true,
                "stalledDurationSeconds": 95,
                "isGenericCountdown": false,
                "crowdingLevel": "HIGH",
                "speedKmh": 42.5,
                "carriages": [{"number": 1, "ac": true}, {"number": 2, "ac": false}]
            }
        """.trimIndent()

        val decoded = json.decodeFromString(TransitData.serializer(), futureTransitJson)
        assertEquals("D", decoded.routeLine)
        assertEquals(TransitLegPhase.TRANSFER, decoded.legPhase)
        assertEquals("C", decoded.transferLine)
        assertEquals("Diagonal Norte", decoded.transferStop)
        assertEquals(3, decoded.transferEtaMinutes)
        assertEquals(-16685134, decoded.transferLineColorArgb)
        assertTrue(decoded.isStalled)
        assertEquals(95L, decoded.stalledDurationSeconds)
        assertFalse(decoded.isGenericCountdown)
    }

    // =========================================================================
    // 4. Backward Compatibility with Pre-M1 Payloads
    // =========================================================================

    @Test
    fun testPreM1TransitDataWithoutTransferOrStallFields() {
        // Pre-M1 TransitData JSON containing only the initial 13 fields
        val legacy13FieldsJson = """
            {
                "routeLine": "B",
                "currentStop": "Carlos Pellegrini",
                "nextStop": "Florida",
                "destinationStop": "Leandro N. Alem",
                "remainingStops": 2,
                "etaMinutes": 4,
                "isAlightWarning": false,
                "status": "NAVIGATING",
                "timestamp": 1700000000000,
                "routeColorArgb": -16711936,
                "stops": ["Carlos Pellegrini", "Florida", "Leandro N. Alem"],
                "currentStopIndex": 0,
                "legPhase": "RIDING"
            }
        """.trimIndent()

        val decoded = json.decodeFromString(TransitData.serializer(), legacy13FieldsJson)
        assertEquals("B", decoded.routeLine)
        assertEquals("Carlos Pellegrini", decoded.currentStop)
        assertEquals(TransitLegPhase.RIDING, decoded.legPhase)
        // All 7 new fields must populate their defaults
        assertNull(decoded.transferLine)
        assertNull(decoded.transferStop)
        assertNull(decoded.transferEtaMinutes)
        assertNull(decoded.transferLineColorArgb)
        assertFalse(decoded.isStalled)
        assertEquals(0L, decoded.stalledDurationSeconds)
        assertFalse(decoded.isGenericCountdown)
    }

    @Test
    fun testLegacyWearDataSenderAlertFormat() {
        // Legacy format sent by earlier WearDataSender: {"type":"ALERT","stops":3}
        val legacyJson = "{\"type\":\"ALERT\",\"stops\":3}"
        val decoded = json.decodeFromString(AlertPayload.serializer(), legacyJson)
        assertEquals(AlertType.APPROACHING, decoded.alertType)
        assertEquals(3, decoded.stops)
        assertNull(decoded.message)
    }

    @Test
    fun testLegacyWearDataSenderNavigationEndedFormat() {
        // Legacy format: {"type":"NAVIGATION_ENDED"}
        val legacyJson = "{\"type\":\"NAVIGATION_ENDED\"}"
        val decoded = json.decodeFromString(NavigationEndedPayload.serializer(), legacyJson)
        assertEquals("NAVIGATION_ENDED", decoded.type)
        assertEquals("ARRIVED", decoded.reason)
        assertEquals(0L, decoded.timestamp)
    }

    // =========================================================================
    // 5. Boundary Values & Extreme Numbers
    // =========================================================================

    @Test
    fun testNumericBoundariesAndExtremeIntegersInPayloads() {
        val boundaryAlert = AlertPayload(
            alertType = AlertType.TEST,
            stops = Int.MAX_VALUE,
            message = "Boundary stops max"
        )
        var encoded = json.encodeToString(AlertPayload.serializer(), boundaryAlert)
        var decoded = json.decodeFromString(AlertPayload.serializer(), encoded)
        assertEquals(Int.MAX_VALUE, decoded.stops)

        val boundaryAlertMin = AlertPayload(
            alertType = AlertType.TEST,
            stops = Int.MIN_VALUE,
            message = "Boundary stops min"
        )
        encoded = json.encodeToString(AlertPayload.serializer(), boundaryAlertMin)
        decoded = json.decodeFromString(AlertPayload.serializer(), encoded)
        assertEquals(Int.MIN_VALUE, decoded.stops)

        val boundaryTransit = TransitData(
            remainingStops = Int.MAX_VALUE,
            etaMinutes = Int.MAX_VALUE,
            timestamp = Long.MAX_VALUE,
            routeColorArgb = Int.MIN_VALUE,
            currentStopIndex = Int.MAX_VALUE,
            transferEtaMinutes = Int.MIN_VALUE,
            transferLineColorArgb = Int.MAX_VALUE,
            stalledDurationSeconds = Long.MAX_VALUE
        )
        val encodedTransit = json.encodeToString(TransitData.serializer(), boundaryTransit)
        val decodedTransit = json.decodeFromString(TransitData.serializer(), encodedTransit)
        assertEquals(boundaryTransit, decodedTransit)
        assertEquals(Long.MAX_VALUE, decodedTransit.timestamp)
        assertEquals(Long.MAX_VALUE, decodedTransit.stalledDurationSeconds)
        assertEquals(Int.MAX_VALUE, decodedTransit.remainingStops)
        assertEquals(Int.MAX_VALUE, decodedTransit.etaMinutes)
        assertEquals(Int.MIN_VALUE, decodedTransit.transferEtaMinutes)
        assertEquals(Int.MAX_VALUE, decodedTransit.transferLineColorArgb)
    }

    @Test
    fun testZeroAndNegativeDurationsAndTimestamps() {
        val payload = StopMonitoringPayload(
            reason = "",
            timestamp = -1L
        )
        val encoded = json.encodeToString(StopMonitoringPayload.serializer(), payload)
        val decoded = json.decodeFromString(StopMonitoringPayload.serializer(), encoded)
        assertEquals("", decoded.reason)
        assertEquals(-1L, decoded.timestamp)
    }

    // =========================================================================
    // 6. Unicode, Control Chars, Zero-Width Spaces, Null Bytes
    // =========================================================================

    @Test
    fun testUnicodeZeroWidthSpacesAndSpecialCharactersPreservation() {
        val specialMessage = "Transferencia a Línea \u200b\u200bC\u200b \uD83D\uDE87 en Estación Diagonal Norte \uD83C\uDFC3‍♂️ · 3 min"
        val alert = AlertPayload(
            alertType = AlertType.INFORMATIVE,
            stops = 0,
            message = specialMessage
        )
        val encoded = json.encodeToString(AlertPayload.serializer(), alert)
        val decoded = json.decodeFromString(AlertPayload.serializer(), encoded)
        assertEquals(specialMessage, decoded.message)
    }

    @Test
    fun testNullByteAndEscapeSequencesInPayloads() {
        val weirdString = "Line\u0000WithNull\nAndNewline\rAndCarriage\tAndTab\"AndQuote\\AndBackslash"
        val data = TransitData(
            routeLine = weirdString,
            transferStop = weirdString,
            transferLine = "\u200B\uFEFFZWS_BADGE"
        )
        val encoded = json.encodeToString(TransitData.serializer(), data)
        val decoded = json.decodeFromString(TransitData.serializer(), encoded)
        assertEquals(weirdString, decoded.routeLine)
        assertEquals(weirdString, decoded.transferStop)
        assertEquals("\u200B\uFEFFZWS_BADGE", decoded.transferLine)
    }

    @Test
    fun testRtlAndInternationalScriptsInTransitData() {
        val arabicStop = "محطة السادات"
        val hebrewStop = "תחנת רכבת השלום"
        val japaneseStop = "新宿駅"
        val data = TransitData(
            currentStop = arabicStop,
            nextStop = hebrewStop,
            destinationStop = japaneseStop,
            stops = listOf(arabicStop, hebrewStop, japaneseStop)
        )
        val encoded = json.encodeToString(TransitData.serializer(), data)
        val decoded = json.decodeFromString(TransitData.serializer(), encoded)
        assertEquals(data, decoded)
    }

    // =========================================================================
    // 7. Massively Sized Payloads & Scalability
    // =========================================================================

    @Test
    fun testLargeStopListScalability() {
        val largeList = (1..5000).map { "Station Number $it with long detailed descriptive name" }
        val data = TransitData(
            routeLine = "Express 100",
            stops = largeList,
            currentStopIndex = 2500
        )

        var encoded: String
        val encodeTime = measureTimeMillis {
            encoded = json.encodeToString(TransitData.serializer(), data)
        }
        assertTrue(encodeTime < 1500, "Encoding 5,000 stops took too long: ${encodeTime}ms")

        var decoded: TransitData
        val decodeTime = measureTimeMillis {
            decoded = json.decodeFromString(TransitData.serializer(), encoded)
        }
        assertTrue(decodeTime < 1500, "Decoding 5,000 stops took too long: ${decodeTime}ms")
        assertEquals(5000, decoded.stops.size)
        assertEquals("Station Number 2501 with long detailed descriptive name", decoded.stops[2500])
    }

    @Test
    fun testMassiveMessageLengthInAlertPayload() {
        val hugeMessage = "A".repeat(100_000)
        val alert = AlertPayload(
            alertType = AlertType.TEST,
            stops = 5,
            message = hugeMessage
        )
        val encoded = json.encodeToString(AlertPayload.serializer(), alert)
        val decoded = json.decodeFromString(AlertPayload.serializer(), encoded)
        assertEquals(100_000, decoded.message?.length)
    }

    // =========================================================================
    // 8. TransitDataParser Adversarial Stress Tests
    // =========================================================================

    @Test
    fun testParserWithNullAndBlankInputsNeverThrows() {
        val d1 = TransitDataParser.parse(null, null)
        assertEquals(NavigationStatus.IDLE, d1.status)
        assertEquals(TransitLegPhase.RIDING, d1.legPhase)
        assertNull(d1.routeLine)

        val d2 = TransitDataParser.parse("", "")
        assertEquals(NavigationStatus.IDLE, d2.status)

        val d3 = TransitDataParser.parse("   \n\t  ", "   ")
        assertEquals(NavigationStatus.IDLE, d3.status)
    }

    @Test
    fun testParserReDosResistanceOnPathologicalInputs() {
        // Pathological inputs designed to cause polynomial/exponential backtracking if regexes are fragile
        val pathological1 = "Transborda " + "a ".repeat(2000) + "en "
        val time1 = measureTimeMillis {
            val res = TransitDataParser.parse(pathological1)
            assertNotNull(res)
        }
        assertTrue(time1 < 300, "Regex backtracking on repeated tokens took ${time1}ms (> 300ms)")

        val pathological2 = "Transfer to " + "Line ".repeat(1000) + "at Station"
        val time2 = measureTimeMillis {
            val res = TransitDataParser.parse(pathological2)
            assertNotNull(res)
        }
        assertTrue(time2 < 300, "Regex backtracking took ${time2}ms (> 300ms)")

        val pathological3 = "a".repeat(50_000)
        val time3 = measureTimeMillis {
            val res = TransitDataParser.parse(pathological3)
            assertEquals(NavigationStatus.IDLE, res.status)
        }
        assertTrue(time3 < 500, "Large input parsing took ${time3}ms (> 500ms)")
    }

    @Test
    fun testParserHugeNumericOverflowInNotificationTokens() {
        // Numbers that exceed Long and Int bounds in stop count or ETA
        val hugeNumbers = "Línea 60 · 9999999999999999999999999999 stops · 88888888888888888888888888 min to Retiro"
        val res = TransitDataParser.parse(hugeNumbers)
        // Must not throw NumberFormatException, should fall back cleanly
        assertEquals(-1, res.remainingStops)
        assertNull(res.etaMinutes)
        assertEquals("60", res.routeLine)
        assertEquals("Retiro", res.nextStop)
    }

    @Test
    fun testParserMalformedTransferClausesDegradesGracefully() {
        val malformedCases = listOf(
            "Transborda a",
            "Transborda en",
            "Transborda a Línea C en",
            "Transborda a Línea C en ·",
            "Conexión con",
            "Cambio de tren a",
            "Transfer to at",
            "Change trains to",
            "Transborda a Línea 999999999999 en Estación 1° de Mayo"
        )

        for (text in malformedCases) {
            val parsed = TransitDataParser.parse(text)
            assertNotNull(parsed)
            // It should recognize transfer phase if transfer keywords exist
            assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
            assertEquals(NavigationStatus.NAVIGATING, parsed.status)
        }
    }

    @Test
    fun testParserEmojisAndSpecialSymbolsInTransfer() {
        val text = "Transborda a Línea D \uD83D\uDE87 en \uD83D\uDCCD 9 de Julio · 4 min"
        val parsed = TransitDataParser.parse(text)
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("D", parsed.transferLine)
        // Station should be cleanly parsed even with emoji or punctuation nearby
        assertNotNull(parsed.transferStop)
        assertTrue(parsed.transferStop!!.contains("9 de Julio"))
        assertEquals(4, parsed.transferEtaMinutes)
    }
}
