package com.mapscoms.shared.parser

import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitLegPhase
import junit.framework.TestCase
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Empirical challenger test suite for [TransitDataParser].
 * Evaluates transfer parsing robustness, edge cases, ambiguous word boundaries,
 * and crash resistance under hostile inputs.
 */
class TransitDataParserChallengerTest : TestCase() {

    // -------------------------------------------------------------------------
    // 1. Ambiguous Words & False Positives
    // -------------------------------------------------------------------------

    fun testEntreRiosStationDoesNotTriggerTransfer() {
        val parsed = parse(
            rawText = "Línea E a Entre Ríos",
            bigText = "Siguiente: Entre Ríos · 3 paradas · 8 min",
        )
        assertFalse(parsed.legPhase == TransitLegPhase.TRANSFER, "Entre Ríos should not trigger TRANSFER phase")
        assertEquals(TransitLegPhase.RIDING, parsed.legPhase)
        assertEquals("E", parsed.routeLine)
        assertEquals(3, parsed.remainingStops)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
        assertNull(parsed.transferLine)
        assertNull(parsed.transferStop)
    }

    fun testTrenKeywordInRidingNotificationDoesNotTriggerTransfer() {
        val parsed = parse(
            rawText = "\u200b\u200bSarmiento\u200b tren to Once",
            bigText = "Next: Morón · 5 stops · 12 min",
        )
        assertEquals(TransitLegPhase.RIDING, parsed.legPhase)
        assertEquals("Sarmiento", parsed.routeLine)
        assertEquals(5, parsed.remainingStops)
        assertEquals(12, parsed.etaMinutes)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
        assertNull(parsed.transferLine)
        assertNull(parsed.transferStop)
    }

    fun testSinConexionDoesNotTriggerTransferOrNavigatingStatus() {
        val parsed = parse(
            rawText = "Google Maps",
            bigText = "Sin conexión",
        )
        // A toast or status message indicating lost data connection should not be classified
        // as an active NAVIGATING transfer leg.
        assertFalse(parsed.legPhase == TransitLegPhase.TRANSFER, "Sin conexión should not resolve to TRANSFER")
        assertEquals(NavigationStatus.IDLE, parsed.status)
    }

    fun testCentroDeTransferenciaWithRemainingStopsDoesNotTriggerTransfer() {
        val parsed = parse(
            rawText = "Línea 132 a Centro de Transferencia Flores",
            bigText = "Siguiente: Plaza Flores · 3 paradas · 8 min",
        )
        // User is actively riding with 3 stops remaining. The presence of the word "Transferencia"
        // in a station/terminal name should not hijack legPhase into TRANSFER.
        assertEquals(TransitLegPhase.RIDING, parsed.legPhase)
        assertEquals("132", parsed.routeLine)
        assertEquals(3, parsed.remainingStops)
        assertNull(parsed.transferLine)
    }

    fun testTransferCenterInEnglishWithRemainingStopsDoesNotTriggerTransfer() {
        val parsed = parse(
            rawText = "Line M15 to Staten Island Transfer Center",
            bigText = "Next: South Ferry · 4 stops · 10 min",
        )
        assertEquals(TransitLegPhase.RIDING, parsed.legPhase)
        assertEquals("M15", parsed.routeLine)
        assertEquals(4, parsed.remainingStops)
        assertNull(parsed.transferLine)
    }

    fun testAtentoWordDoesNotTriggerTransfer() {
        val parsed = parse(
            rawText = "Atento al próximo tren",
            bigText = "Next: Liniers · 2 stops · 4 min",
        )
        assertEquals(TransitLegPhase.RIDING, parsed.legPhase)
        assertEquals(2, parsed.remainingStops)
        assertEquals("Liniers", parsed.nextStop)
        assertNull(parsed.transferLine)
    }

    fun testCentroStationDoesNotTriggerTransfer() {
        val parsed = parse(
            rawText = "Línea 60 a Centro",
            bigText = "Next: Plaza Italia · 4 paradas · 10 min",
        )
        assertEquals(TransitLegPhase.RIDING, parsed.legPhase)
        assertEquals(4, parsed.remainingStops)
        assertNull(parsed.transferLine)
    }

    fun testDestinationWithToDoesNotTriggerTransfer() {
        val parsed = parse(
            rawText = "Line 7 to 5 Av",
            bigText = "Next: Grand Central · 2 stops · 5 min",
        )
        assertEquals(TransitLegPhase.RIDING, parsed.legPhase)
        assertEquals("7", parsed.routeLine)
        assertNull(parsed.transferLine)
        assertNull(parsed.transferStop)
    }

    fun testSpanishDestinationHaciaDoesNotTriggerTransfer() {
        val parsed = parse(
            rawText = "Línea 152 hacia Puente Saavedra",
            bigText = "Siguiente: Santa Fe · 3 paradas · 6 min",
        )
        assertEquals(TransitLegPhase.RIDING, parsed.legPhase)
        assertEquals("152", parsed.routeLine)
        assertNull(parsed.transferLine)
        assertNull(parsed.transferStop)
    }

    // -------------------------------------------------------------------------
    // 2. Transfer Notifications: Complex & Edge-Case Station Names
    // -------------------------------------------------------------------------

    fun testTransferWithPresidenteAbbreviation() {
        val parsed = parse(
            rawText = "Transborda a Línea D en Av. Pres. Perón · 4 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("D", parsed.transferLine)
        assertEquals("Av. Pres. Perón", parsed.transferStop)
        assertEquals(4, parsed.transferEtaMinutes)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
    }

    fun testTransferWithTenienteGeneralAbbreviation() {
        val parsed = parse(
            rawText = "Transborda a Línea E en Tte. Gral. Richieri · 5 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("E", parsed.transferLine)
        assertEquals("Tte. Gral. Richieri", parsed.transferStop)
        assertEquals(5, parsed.transferEtaMinutes)
    }

    fun testTransferWithOrdinalNumberDegreeSymbol() {
        val parsedDegree = parse(
            rawText = "Transborda a Línea H en Humberto 1° · 3 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsedDegree.legPhase)
        assertEquals("H", parsedDegree.transferLine)
        assertEquals("Humberto 1°", parsedDegree.transferStop)

        val parsedMasculineOrdinal = parse(
            rawText = "Transborda a Línea H en Humberto 1º · 3 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsedMasculineOrdinal.legPhase)
        assertEquals("H", parsedMasculineOrdinal.transferLine)
        assertEquals("Humberto 1º", parsedMasculineOrdinal.transferStop)
    }

    fun testTransferWithDoctorAvenidaHonorioPueyrredon() {
        val parsed = parse(
            rawText = "Transborda a Tren San Martín en Av. Dr. Honorio Pueyrredón · 5 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("San Martín", parsed.transferLine)
        assertEquals("Av. Dr. Honorio Pueyrredón", parsed.transferStop)
        assertEquals(5, parsed.transferEtaMinutes)
    }

    fun testTransferWithBoulevardAbbreviation() {
        val parsed = parse(
            rawText = "Transborda a 152 en Bv. San Martín · 2 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("152", parsed.transferLine)
        assertEquals("Bv. San Martín", parsed.transferStop)
        assertEquals(2, parsed.transferEtaMinutes)
    }

    fun testEnglishTransferWithApostropheAndCathedral() {
        val parsed = parse(
            rawText = "Transfer to Line 1 at St. Patrick’s Cathedral · 4 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("1", parsed.transferLine)
        assertEquals("St. Patrick’s Cathedral", parsed.transferStop)
        assertEquals(4, parsed.transferEtaMinutes)
    }

    fun testEnglishTransferWithHyphenatedSquare() {
        val parsed = parse(
            rawText = "Transfer to Line Q at 14 St - Union Sq · 3 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("Q", parsed.transferLine)
        assertEquals("14 St - Union Sq", parsed.transferStop)
        assertEquals(3, parsed.transferEtaMinutes)
    }

    fun testEnglishTransferAtStopLeadingFormat() {
        val parsed = parse(
            rawText = "Transfer at O'Connor St to Line 2 · 5 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("2", parsed.transferLine)
        assertEquals("O'Connor St", parsed.transferStop)
        assertEquals(5, parsed.transferEtaMinutes)
    }

    // -------------------------------------------------------------------------
    // 3. Multi-line Notifications (rawText + bigText combinations)
    // -------------------------------------------------------------------------

    fun testTransferSplitAcrossRawTextAndBigText() {
        val parsed = parse(
            rawText = "Transborda a Línea A",
            bigText = "En Plaza Miserere · 3 min",
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("A", parsed.transferLine)
        // Verify whether transferStop is correctly extracted across line split
        assertEquals("Plaza Miserere", parsed.transferStop)
        assertEquals(3, parsed.transferEtaMinutes)
    }

    fun testEnglishTransferSplitAcrossRawTextAndBigText() {
        val parsed = parse(
            rawText = "Transfer to Line C",
            bigText = "At 5 Av & E 42 St · 4 min",
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("C", parsed.transferLine)
        assertEquals("5 Av & E 42 St", parsed.transferStop)
        assertEquals(4, parsed.transferEtaMinutes)
    }

    fun testTwoStageNotificationRetainsCurrentRouteAndExtractsTransfer() {
        val parsed = parse(
            rawText = "Line 7 to 5 Av",
            bigText = "Transfer to Line C at 5 Av · 4 min",
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("7", parsed.routeLine)
        assertEquals("C", parsed.transferLine)
        assertEquals("5 Av", parsed.transferStop)
        assertEquals(4, parsed.transferEtaMinutes)
    }

    // -------------------------------------------------------------------------
    // 4. Zero-Width Spaces, Special Delimiters, & Emojis
    // -------------------------------------------------------------------------

    fun testTransferWithUnicodeBulletDelimiter() {
        val parsed = parse(
            rawText = "Transborda a Línea C en Av. de Mayo • 3 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("C", parsed.transferLine)
        assertEquals("Av. de Mayo", parsed.transferStop)
        assertEquals(3, parsed.transferEtaMinutes)
    }

    fun testTransferWithPipeDelimiter() {
        val parsed = parse(
            rawText = "Transborda a Línea C en Av. de Mayo | 3 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("C", parsed.transferLine)
        assertEquals("Av. de Mayo", parsed.transferStop)
        assertEquals(3, parsed.transferEtaMinutes)
    }

    fun testTransferSurroundedByZeroWidthSpaces() {
        val parsed = parse(
            rawText = "\u200bTransborda a \u200b\u200bC\u200b en \u200b\u200bAv. de Mayo\u200b · 3 min\u200b",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("C", parsed.transferLine)
        assertEquals("Av. de Mayo", parsed.transferStop)
        assertEquals(3, parsed.transferEtaMinutes)
    }

    fun testTransferWithTransitEmojis() {
        val parsed = parse(
            rawText = "🚇 Transborda a Línea C en Av. de Mayo · 3 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("C", parsed.transferLine)
        assertEquals("Av. de Mayo", parsed.transferStop)
        assertEquals(3, parsed.transferEtaMinutes)
    }

    // -------------------------------------------------------------------------
    // 5. Partial & Degraded Transfer Formats (No Crash, Graceful Defaults)
    // -------------------------------------------------------------------------

    fun testTransferWithNoStationGracefulDefaults() {
        val parsed = parse(
            rawText = "Transborda a Línea C",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("C", parsed.transferLine)
        assertNull(parsed.transferStop)
        assertNull(parsed.transferEtaMinutes)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
    }

    fun testTransferWithNoLineGracefulDefaults() {
        val parsed = parse(
            rawText = "Transborda en Carlos Pellegrini · 4 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertNull(parsed.transferLine)
        assertEquals("Carlos Pellegrini", parsed.transferStop)
        assertEquals(4, parsed.transferEtaMinutes)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
    }

    fun testTransferWithNoEtaGracefulDefaults() {
        val parsed = parse(
            rawText = "Transborda a Línea C en Av. de Mayo",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("C", parsed.transferLine)
        assertEquals("Av. de Mayo", parsed.transferStop)
        assertNull(parsed.transferEtaMinutes)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
    }

    fun testBareTransferKeywordDefaults() {
        val parsed = parse(
            rawText = "Transbordo",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertNull(parsed.transferLine)
        assertNull(parsed.transferStop)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
    }

    // -------------------------------------------------------------------------
    // 6. Hostile, Malformed & Overflow Inputs (Stress & Crash Resistance)
    // -------------------------------------------------------------------------

    fun testExtremelyLongInputDoesNotCauseReDoSOrCrash() {
        val longPadding = "a ".repeat(5000)
        val input = "Transborda $longPadding a Línea C en Av. de Mayo · 3 min"
        val start = System.currentTimeMillis()
        val parsed = parse(input)
        val elapsed = System.currentTimeMillis() - start
        assertTrue(elapsed < 2000, "Parsing took too long (${elapsed}ms), potential ReDoS")
        assertNotNull(parsed)
    }

    fun testPunctuationAndMetacharactersInputDoesNotThrow() {
        val weird = "!@#$%^&*()_+{}[]:;\"'|<>,.?/~` \u0000 \uFFFF \\ // ^^ $$"
        val parsed = parse(rawText = weird, bigText = weird)
        assertNotNull(parsed)
        assertEquals(NavigationStatus.IDLE, parsed.status)
    }

    fun testMassiveNumbersDoNotCauseIntegerOverflowException() {
        val massiveEta = "Transborda a Línea C en Av. de Mayo · 9999999999999999999999999999999 min"
        val parsed = parse(massiveEta)
        assertNotNull(parsed)
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        // Overflows Int.MAX_VALUE, so toIntOrNull returns null
        assertNull(parsed.etaMinutes)
        assertNull(parsed.transferEtaMinutes)
    }

    fun testWhitespaceAndControlCharactersDoNotCrash() {
        val controlChars = "\t\n\r   \u000B \u000C  "
        val parsed = parse(rawText = controlChars, bigText = controlChars)
        assertNotNull(parsed)
        assertEquals(NavigationStatus.IDLE, parsed.status)
    }
}
