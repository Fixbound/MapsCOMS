package com.mapscoms.shared

import com.mapscoms.shared.model.AppSettings
import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.shared.model.TransitLegPhase
import com.mapscoms.shared.model.TransitLineColors
import com.mapscoms.shared.parser.TransitDataParser
import com.mapscoms.shared.protocol.AlertPayload
import com.mapscoms.shared.protocol.AlertType
import com.mapscoms.shared.protocol.NavigationEndedPayload
import com.mapscoms.shared.protocol.RemoteLaunchPayload
import com.mapscoms.shared.protocol.StopMonitoringPayload
import kotlin.system.measureTimeMillis
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

/**
 * Empirical Adversarial Challenger 1 Test Suite for MapsCOMS:
 * - Shared models & extreme serialization boundary stress
 * - Convoluted strings, weird Unicode, ReDoS resistance
 * - Bilingual notifications (English / Spanish mixes)
 * - Stop name shortening edge cases & inverted addresses
 * - Subte line resolution & candidate branch isolation
 */
class EmpiricalChallenger1SharedTest {

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    // =========================================================================
    // 1. Stop Name Shortening & Inverted Addresses
    // =========================================================================

    @Test
    fun testShortenStopNameInvertedAddresses() {
        assertEquals("Av. Corrientes 1234", TransitLineColors.shortenStopName("1234 Corrientes, Av"))
        assertEquals("Av. Rivadavia 500", TransitLineColors.shortenStopName("500 Rivadavia Av."))
        assertEquals("Av. Santa Fe 1000", TransitLineColors.shortenStopName("1000 Santa Fe, Avenida"))
        assertEquals("Calle Cabildo 450", TransitLineColors.shortenStopName("450 Cabildo Calle"))
        assertEquals("Bv. San Juan 800", TransitLineColors.shortenStopName("800 San Juan Boulevard"))
        assertEquals("Diag. Norte 300", TransitLineColors.shortenStopName("300 Norte Diagonal"))
        assertEquals("Pje. La Piedad 12", TransitLineColors.shortenStopName("12 La Piedad Pasaje"))
    }

    @Test
    fun testShortenStopNameNumberedStreetsWithDe() {
        // "25 de Mayo, Av" should not invert 25 as a house number
        val shortened = TransitLineColors.shortenStopName("25 de Mayo, Av")
        assertTrue(shortened?.startsWith("25 de Mayo") == true || shortened?.startsWith("25 de Mayo, Av") == true)
        assertFalse(shortened?.contains("Av. 25 de Mayo") == true)
    }

    @Test
    fun testShortenStopNameDisplayAbbreviations() {
        assertEquals("J. M. Moreno", TransitLineColors.shortenStopName("José María Moreno"))
        assertEquals("H. Yrigoyen", TransitLineColors.shortenStopName("Hipólito Yrigoyen"))
        assertEquals("H. Yrigoyen", TransitLineColors.shortenStopName("Yrigoyen, Hipólito"))
        assertEquals("Tte. Gral. Juan Domingo Perón", TransitLineColors.shortenStopName("Teniente General Juan Domingo Perón"))
        assertEquals("Pres. Perón", TransitLineColors.shortenStopName("Presidente Juan Domingo Perón"))
        assertEquals("Ntra. Sra. del Huerto", TransitLineColors.shortenStopName("Nuestra Señora del Huerto"))
        assertEquals("Av. San Juan y Av. Boedo", TransitLineColors.shortenStopName("Avenida San Juan Y Avenida Boedo"))
    }

    @Test
    fun testShortenStopNameTrailingCodesAndPlatforms() {
        assertEquals("Constitución", TransitLineColors.shortenStopName("Constitución (152, 68, 39)"))
        assertEquals("Retiro", TransitLineColors.shortenStopName("Retiro 152 - 68"))
        assertEquals("Retiro", TransitLineColors.shortenStopName("Retiro - Plataforma 2"))
        assertEquals("Plaza Miserere", TransitLineColors.shortenStopName("Plaza Miserere - Andén 1"))
        assertEquals("Once", TransitLineColors.shortenStopName("Once · Anden B"))
    }

    @Test
    fun testShortenStopNameHostileAndBoundaryInputs() {
        assertNull(TransitLineColors.shortenStopName(null))
        assertEquals("", TransitLineColors.shortenStopName(""))
        assertEquals("   ", TransitLineColors.shortenStopName("   "))
        assertEquals(".", TransitLineColors.shortenStopName("......"))
        val withEmoji = TransitLineColors.shortenStopName("🚏 1234 Corrientes Av")
        assertNotNull(withEmoji)
        assertTrue(withEmoji.contains("Corrientes"))
    }

    // =========================================================================
    // 2. Subte Route Line & Branch Isolation
    // =========================================================================

    @Test
    fun testSubteStopsByRemainingCountRejectsNonSubteBuses() {
        // Colectivo 152 ending in Retiro must NOT resolve to Subte C!
        val busResult = TransitLineColors.resolveSubteStopsByRemainingCount(
            routeLine = "152",
            originStop = null,
            destinationStop = "Retiro",
            remainingStops = 3,
        )
        assertNull(busResult, "Bus 152 with destination Retiro must not match Subte Line C")

        val busWithPrefix = TransitLineColors.resolveSubteStopsByRemainingCount(
            routeLine = "Línea 60",
            originStop = null,
            destinationStop = "Constitución",
            remainingStops = 2,
        )
        assertNull(busWithPrefix, "Bus 60 with destination Constitución must not match Subte Line C")
    }

    @Test
    fun testSubteLineDResolutionExactSlice() {
        val resolved = TransitLineColors.resolveSubteStopsByRemainingCount(
            routeLine = "D",
            originStop = null,
            destinationStop = "Congreso de Tucumán",
            remainingStops = 3,
        )
        assertNotNull(resolved)
        assertEquals("D", resolved.first)
        assertEquals(
            listOf("Olleros", "José Hernández", "Juramento", "Congreso de Tucumán"),
            resolved.second
        )
    }

    @Test
    fun testSubteLineAOneWayStationFiltering() {
        // Line A heading toward Plaza de Mayo skips Alberti
        val towardPlazaDeMayo = TransitLineColors.resolveSubteStops(
            routeLine = "A",
            fromStop = "Plaza Miserere",
            toStop = "Plaza de Mayo"
        )
        assertFalse(towardPlazaDeMayo.contains("Alberti"), "Toward Plaza de Mayo must skip Alberti")
        assertTrue(towardPlazaDeMayo.contains("Pasco"), "Toward Plaza de Mayo must include Pasco")

        // Line A heading toward San Pedrito skips Pasco
        val towardSanPedrito = TransitLineColors.resolveSubteStops(
            routeLine = "A",
            fromStop = "Plaza de Mayo",
            toStop = "San Pedrito"
        )
        assertFalse(towardSanPedrito.contains("Pasco"), "Toward San Pedrito must skip Pasco")
        assertTrue(towardSanPedrito.contains("Alberti"), "Toward San Pedrito must include Alberti")
    }

    @Test
    fun testSubteStopsByRemainingCountExtremeValues() {
        // remainingStops = 0 returns just destination stop
        val zeroStops = TransitLineColors.resolveSubteStopsByRemainingCount(
            routeLine = "C",
            originStop = null,
            destinationStop = "Retiro",
            remainingStops = 0,
        )
        assertNotNull(zeroStops)
        assertEquals(listOf("Retiro"), zeroStops.second)

        // remainingStops = negative returns empty list
        val negativeStops = TransitLineColors.resolveSubteStopsByRemainingCount(
            routeLine = "C",
            originStop = null,
            destinationStop = "Retiro",
            remainingStops = -1,
        )
        assertNotNull(negativeStops)
        assertTrue(negativeStops.second.isEmpty())

        // remainingStops > total stations returns empty list gracefully without index out of bounds
        val excessiveStops = TransitLineColors.resolveSubteStopsByRemainingCount(
            routeLine = "C",
            originStop = null,
            destinationStop = "Retiro",
            remainingStops = 100,
        )
        assertNotNull(excessiveStops)
        assertTrue(excessiveStops.second.isEmpty())
    }

    // =========================================================================
    // 3. Convoluted Strings, Weird Unicode, Bilingual & ReDoS
    // =========================================================================

    @Test
    fun testBilingualNotificationEnglishOnSpanishTransit() {
        val parsed = TransitDataParser.parse(
            rawText = "Get off at Scalabrini Ortiz · 1 stop · 2 min",
            bigText = "Line D to Congreso de Tucumán"
        )
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
        assertEquals(TransitLegPhase.RIDING, parsed.legPhase)
        assertEquals(1, parsed.remainingStops)
        assertEquals("D", parsed.routeLine)
        assertTrue(parsed.isAlightWarning, "Should flag alight warning on 1 stop remaining with get off at")
    }

    @Test
    fun testBilingualNotificationSpanishAlightWithEnglishBody() {
        val parsed = TransitDataParser.parse(
            rawText = "Prepárate para bajar",
            bigText = "Next stop: 14 St - Union Sq · 1 min"
        )
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
        assertEquals(1, parsed.remainingStops)
        assertTrue(parsed.isAlightWarning)
    }

    @Test
    fun testWeirdUnicodeAndRtlMarksDoNotCrash() {
        val hostileUnicode = "\u200F\u200E\u202A\u202C Línea \u200B152\u200B a Retiro · 2 paradas \uD83D\uDE8C \u00A0 \u2028 4 min"
        val parsed = TransitDataParser.parse(rawText = hostileUnicode, bigText = null)
        assertNotNull(parsed)
        assertEquals("152", parsed.routeLine)
        assertEquals(2, parsed.remainingStops)
        assertEquals(4, parsed.etaMinutes)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
    }

    @Test
    fun testCatastrophicReDosResistance() {
        val evilRepeatedString = "camina ".repeat(3000) + " a Estación Central · 5 min"
        val elapsed = measureTimeMillis {
            val parsed = TransitDataParser.parse(evilRepeatedString)
            assertNotNull(parsed)
        }
        assertTrue(elapsed < 1000L, "Parser should finish hostile string in < 1000ms, took ${elapsed}ms")
    }

    @Test
    fun testWalkingLegToDestinationCasa() {
        val parsed = TransitDataParser.parse(
            rawText = "Llegarás en 15 min a Casa",
            bigText = "Camina a pie 1.2 km"
        )
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
        assertEquals(TransitLegPhase.WALKING, parsed.legPhase)
        assertEquals(15, parsed.etaMinutes)
        assertEquals("Casa", parsed.nextStop)
        assertEquals("Casa", parsed.destinationStop)
    }

    // =========================================================================
    // 4. Shared Models & Protocol Payloads Serialization Roundtrip
    // =========================================================================

    @Test
    fun testTransitDataExtremeValuesSerialization() {
        val extremeData = TransitData(
            routeLine = "152-A".repeat(50),
            currentStop = "Estación \u0000 Con Caracteres Especiales \uD83D\uDE87",
            nextStop = "Parada con comillas \" y barras \\ /",
            destinationStop = "Destino con saltos\nde\nlínea\r\ny tabs\t",
            remainingStops = Int.MAX_VALUE,
            etaMinutes = Int.MAX_VALUE,
            isAlightWarning = true,
            status = NavigationStatus.NAVIGATING,
            timestamp = Long.MAX_VALUE,
            routeColorArgb = 0x7FFFFFFF,
            stops = (1..50).map { "Stop $it" },
            currentStopIndex = 25,
            legPhase = TransitLegPhase.TRANSFER,
            transferLine = "Línea H",
            transferStop = "Santa Fe",
            transferEtaMinutes = 3,
            transferLineColorArgb = 0xFFFFD100.toInt(),
            isStalled = true,
            stalledDurationSeconds = 600L,
            isGenericCountdown = true,
        )

        val serialized = json.encodeToString(TransitData.serializer(), extremeData)
        val deserialized = json.decodeFromString(TransitData.serializer(), serialized)
        assertEquals(extremeData, deserialized)
    }

    @Test
    fun testProtocolPayloadsJsonRoundtrip() {
        // AlertPayload
        val alert = AlertPayload(alertType = AlertType.IMMEDIATE_EXIT, stops = 1, message = "Bájate ya!")
        val alertJson = json.encodeToString(AlertPayload.serializer(), alert)
        assertEquals(alert, json.decodeFromString(AlertPayload.serializer(), alertJson))

        // NavigationEndedPayload
        val ended = NavigationEndedPayload(reason = "ARRIVED", destinationStop = "Retiro", timestamp = 123456789L)
        val endedJson = json.encodeToString(NavigationEndedPayload.serializer(), ended)
        assertEquals(ended, json.decodeFromString(NavigationEndedPayload.serializer(), endedJson))

        // StopMonitoringPayload
        val stop = StopMonitoringPayload(reason = "USER_REQUEST", timestamp = 987654321L)
        val stopJson = json.encodeToString(StopMonitoringPayload.serializer(), stop)
        assertEquals(stop, json.decodeFromString(StopMonitoringPayload.serializer(), stopJson))

        // RemoteLaunchPayload
        val launch = RemoteLaunchPayload(timestamp = 555555L)
        val launchJson = json.encodeToString(RemoteLaunchPayload.serializer(), launch)
        assertEquals(launch, json.decodeFromString(RemoteLaunchPayload.serializer(), launchJson))

        // AppSettings
        val settings = AppSettings(
            alertThreshold = 3,
            alertEnabled = true,
            alertPresentationMode = com.mapscoms.shared.model.AlertPresentationMode.FOREGROUND_STAY
        )
        val settingsJson = json.encodeToString(AppSettings.serializer(), settings)
        assertEquals(settings, json.decodeFromString(AppSettings.serializer(), settingsJson))
    }
}
