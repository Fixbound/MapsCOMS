package com.mapscoms.shared.parser

import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitLegPhase
import com.mapscoms.shared.model.TransitLineColors
import junit.framework.TestCase
import kotlin.test.assertEquals

/**
 * Unit tests for [parse] and [TransitDataParser.parse].
 *
 * The Gradle JVM test framework in this module is JUnit 4, so each test is a
 * method named `test*` inside a [TestCase] subclass.
 */
class TransitDataParserTest : TestCase() {

    fun testEnglishNotificationWithAllFields() {
        val parsed = parse(
            rawText = "Maps navigation",
            bigText = "You are now arriving at María Zambrano. Next: Plaza de la Amistad. 3 stops, 12 min. Route 7",
        )
        assertEquals("7", parsed.routeLine)
        assertEquals("María Zambrano", parsed.currentStop)
        assertEquals("Plaza de la Amistad", parsed.nextStop)
        assertEquals(3, parsed.remainingStops)
        assertEquals(12, parsed.etaMinutes)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
        assertEquals(false, parsed.isAlightWarning)
        assertEquals(0L, parsed.timestamp)
    }

    fun testSpanishNotificationWithAllFields() {
        val parsed = parse(
            rawText = "Maps navigation",
            bigText = "Line 7 to Plaza de la Amistad. Siguiente: María Zambrano. 3 paradas, 12 min",
        )
        assertEquals("7", parsed.routeLine)
        assertEquals("Plaza de la Amistad", parsed.currentStop)
        assertEquals("María Zambrano", parsed.nextStop)
        assertEquals(3, parsed.remainingStops)
        assertEquals(12, parsed.etaMinutes)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
    }

    fun testArrivalNotificationSetsArrivedStatus() {
        val parsed = parse(
            rawText = "Maps navigation",
            bigText = "You have arrived at your destination. Plaza de la Amistad",
        )
        assertEquals(NavigationStatus.ARRIVED, parsed.status)
        assertEquals("Plaza de la Amistad", parsed.currentStop)
        assertEquals(null, parsed.nextStop)
        assertEquals(-1, parsed.remainingStops)
        assertEquals(null, parsed.etaMinutes)
    }

    fun testSpanishArrivalNotificationSetsArrivedStatus() {
        val parsed = parse(
            rawText = "Maps navigation",
            bigText = "Has llegado a tu destino. María Zambrano",
        )
        assertEquals(NavigationStatus.ARRIVED, parsed.status)
        assertEquals("María Zambrano", parsed.currentStop)
        assertEquals(null, parsed.nextStop)
    }

    fun testArrivedAtSpecificStopSetsArrivedStatus() {
        val parsed = parse(
            rawText = null,
            bigText = "Arrived at 5 Av & E 42 St",
        )
        assertEquals(NavigationStatus.ARRIVED, parsed.status)
        assertEquals("5 Av & E 42 St", parsed.currentStop)
        assertEquals(null, parsed.nextStop)
    }

    fun testSpanishLlegadoASetsArrivedStatus() {
        val parsed = parse(
            rawText = null,
            bigText = "Llegado a Pitt St - Camp St",
        )
        assertEquals(NavigationStatus.ARRIVED, parsed.status)
        assertEquals("Pitt St - Camp St", parsed.currentStop)
    }

    fun testProceedToDestinationInStopsIsNavigating() {
        val parsed = parse(
            rawText = null,
            bigText = "Proceed to your destination in 3 stops",
        )
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
        assertEquals(3, parsed.remainingStops)
        assertEquals(null, parsed.currentStop)
        assertEquals(null, parsed.nextStop)
    }

    fun testNowArrivingAtIsNavigatingNotArrived() {
        val parsed = parse(
            rawText = null,
            bigText = "You are now arriving at 5 Av",
        )
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
        assertEquals("5 Av", parsed.currentStop)
    }

    fun testArrowDelimitedNotification() {
        val parsed = parse(
            rawText = null,
            bigText = "María Zambrano \u2192 Plaza de la Amistad, 2 stops",
        )
        assertEquals("María Zambrano", parsed.currentStop)
        assertEquals("Plaza de la Amistad", parsed.nextStop)
        assertEquals(2, parsed.remainingStops)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
    }

    fun testAsciiArrowDelimitedStopsWithAmpersandAndHyphen() {
        val parsed = parse(
            rawText = null,
            bigText = "5 Av & E 42 St -> Pitt St - Camp St, 2 stops, 6 min",
        )
        assertEquals("5 Av & E 42 St", parsed.currentStop)
        assertEquals("Pitt St - Camp St", parsed.nextStop)
        assertEquals(2, parsed.remainingStops)
        assertEquals(6, parsed.etaMinutes)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
    }

    fun testMultiTokenHyphenatedRouteLine() {
        val parsed = parse(
            rawText = null,
            bigText = "Line C-1 to Plaza de la Amistad. Next: María Zambrano",
        )
        assertEquals("C-1", parsed.routeLine)
        assertEquals("Plaza de la Amistad", parsed.currentStop)
        assertEquals("María Zambrano", parsed.nextStop)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
    }

    fun testAlphanumericRouteLineL5AndNumericRoute() {
        val parsed = parse(
            rawText = null,
            bigText = "Línea L5 · Next: STOP_A",
        )
        assertEquals("L5", parsed.routeLine)
        assertEquals("STOP_A", parsed.nextStop)
        assertEquals(null, parsed.currentStop)
    }

    fun testRouteFalseMatchLowercasePhraseReturnsNull() {
        val parsed = parse(
            rawText = null,
            bigText = "Follow the route to the library",
        )
        assertEquals(null, parsed.routeLine)
        assertEquals(NavigationStatus.IDLE, parsed.status)
    }

    fun testRouteFalseMatchSubstringAirlineReturnsNull() {
        val parsed = parse(
            rawText = null,
            bigText = "Airline 5 terminal",
        )
        assertEquals(null, parsed.routeLine)
    }

    fun testRouteFalseMatchCapitalizedPrepositionToReturnsNull() {
        val parsed = parse(
            rawText = null,
            bigText = "Route To Downtown",
        )
        assertEquals(null, parsed.routeLine)
    }

    fun testMiddleDotSummaryFormat() {
        val parsed = parse(
            rawText = null,
            bigText = "Line C-1 · 3 stops · 8 min to 5 Av",
        )
        assertEquals("C-1", parsed.routeLine)
        assertEquals(3, parsed.remainingStops)
        assertEquals(8, parsed.etaMinutes)
        assertEquals("5 Av", parsed.nextStop)
        assertEquals(null, parsed.currentStop)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
    }

    fun testMiddleDotSummaryWithTitleAndAmpersandStop() {
        val parsed = parse(
            rawText = "Next stop",
            bigText = "Line C-1 · 2 stops · 5 min to 5 Av & E 42 St",
        )
        assertEquals("C-1", parsed.routeLine)
        assertEquals(2, parsed.remainingStops)
        assertEquals(5, parsed.etaMinutes)
        assertEquals("5 Av & E 42 St", parsed.nextStop)
        assertEquals(null, parsed.currentStop)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
    }

    fun testRedactedPlaceholderStopsWithUnderscore() {
        val parsed = parse(
            rawText = null,
            bigText = "STOP_A -> STOP_B, 4 paradas, 10 min",
        )
        assertEquals("STOP_A", parsed.currentStop)
        assertEquals("STOP_B", parsed.nextStop)
        assertEquals(4, parsed.remainingStops)
        assertEquals(10, parsed.etaMinutes)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
    }

    fun testStopNameWithApostropheAndAbbreviationPeriod() {
        val parsed = parse(
            rawText = null,
            bigText = "St. Patrick’s -> O'Connor St, 1 stop, 3 min",
        )
        assertEquals("St. Patrick’s", parsed.currentStop)
        assertEquals("O'Connor St", parsed.nextStop)
        assertEquals(1, parsed.remainingStops)
        assertEquals(3, parsed.etaMinutes)
    }

    fun testEtaInMinutesWordForm() {
        val parsed = parse(
            rawText = null,
            bigText = "Next: María Zambrano, 15 minutes",
        )
        assertEquals("María Zambrano", parsed.nextStop)
        assertEquals(15, parsed.etaMinutes)
        assertEquals(-1, parsed.remainingStops)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
    }

    fun testNotificationWithoutDelimitersKeepsDefaults() {
        val parsed = parse(rawText = null, bigText = "15 minutes left")
        assertEquals(null, parsed.currentStop)
        assertEquals(null, parsed.nextStop)
        assertEquals(-1, parsed.remainingStops)
        assertEquals(15, parsed.etaMinutes)
        assertEquals(NavigationStatus.IDLE, parsed.status)
    }

    fun testMissingFieldsFallBackToDefaults() {
        val parsed = parse(
            rawText = null,
            bigText = "Next: Plaza de la Amistad",
        )
        assertEquals("Plaza de la Amistad", parsed.nextStop)
        assertEquals(-1, parsed.remainingStops)
        assertEquals(null, parsed.etaMinutes)
        assertEquals(null, parsed.routeLine)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
    }

    fun testEmptyAndNullSourcesReturnTransitDataDefaults() {
        val fromNulls = parse(rawText = null, bigText = null)
        assertEquals(null, fromNulls.routeLine)
        assertEquals(null, fromNulls.currentStop)
        assertEquals(null, fromNulls.nextStop)
        assertEquals(-1, fromNulls.remainingStops)
        assertEquals(null, fromNulls.etaMinutes)
        assertEquals(NavigationStatus.IDLE, fromNulls.status)

        val fromBlanks = parse(rawText = "", bigText = "   ")
        assertEquals(fromNulls.status, fromBlanks.status)
        assertEquals(fromNulls.remainingStops, fromBlanks.remainingStops)
        assertEquals(fromNulls.currentStop, fromBlanks.currentStop)
        assertEquals(fromNulls.nextStop, fromBlanks.nextStop)
    }

    fun testUnusualFormatNeverThrows() {
        val parsed = parse(rawText = "###", bigText = "??? !!!")
        assertEquals(null, parsed.routeLine)
        assertEquals(null, parsed.currentStop)
        assertEquals(null, parsed.nextStop)
        assertEquals(-1, parsed.remainingStops)
        assertEquals(null, parsed.etaMinutes)
        assertEquals(NavigationStatus.IDLE, parsed.status)
    }

    fun testObjectTransitDataParserDelegatesToTopLevelParse() {
        val text = "Line C-1 · 3 stops · 8 min to 5 Av"
        assertEquals(parse(text), TransitDataParser.parse(text))
        assertEquals(
            parse(rawText = "Maps navigation", bigText = "Next: STOP_A"),
            TransitDataParser.parse(rawText = "Maps navigation", bigText = "Next: STOP_A"),
        )
    }

    fun testRealCapturedSpanishWalkToBusNotification() {
        val parsed = parse(
            rawText = "Camina a Avenida Belgrano Y Avenida Castro Barros\n\u200b\u200b103\u200b sale en 5 min, y 8 min",
            bigText = null,
        )
        assertEquals("103", parsed.routeLine)
        assertEquals(null, parsed.currentStop)
        assertEquals("Avenida Belgrano Y Avenida Castro Barros", parsed.nextStop)
        assertEquals(5, parsed.etaMinutes)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
        assertEquals(TransitLegPhase.WALKING, parsed.legPhase)
    }

    fun testRealCapturedSpanishSubwayBoardingNotification() {
        val parsed = parse(
            rawText = "Sube en \u200b\u200bA\u200b Plaza de Mayo\nen 1 min, y 4 min · desde Castro Barros",
            bigText = null,
        )
        assertEquals("A", parsed.routeLine)
        assertEquals("Castro Barros", parsed.currentStop)
        assertEquals("Plaza de Mayo", parsed.nextStop)
        assertEquals(1, parsed.etaMinutes)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
        assertEquals(TransitLegPhase.BOARDING, parsed.legPhase)
    }

    fun testResolveSubteCWithAbbreviatedAvenida() {
        val stops = TransitLineColors.resolveSubteStops("C", "Constitución", "Av. de Mayo")
        assertEquals(
            listOf("Constitución", "San Juan", "Independencia", "Moreno", "Avenida de Mayo"),
            stops,
        )
    }

    fun testResolveTrenSarmientoAndAmbaTrains() {
        val sarmientoStops = TransitLineColors.resolveSubteStops(
            "Sarmiento",
            "Flores Plataforma 1",
            "Ramos Mejía Plataforma 3",
        )
        assertEquals(
            listOf("Flores", "Floresta", "Villa Luro", "Liniers", "Ciudadela", "Ramos Mejía"),
            sarmientoStops,
        )

        val sanMartinStops = TransitLineColors.resolveSubteStops(
            "Tren San Martín",
            "Palermo",
            "Devoto",
        )
        assertEquals(
            listOf("Palermo", "Villa Crespo", "La Paternal", "Villa del Parque", "Devoto"),
            sanMartinStops,
        )

        val costaStops = TransitLineColors.resolveSubteStops(
            "Tren de la Costa",
            "Av. Maipú",
            "Anchorena",
        )
        assertEquals(
            listOf("Avenida Maipú", "Borges", "Libertador", "Anchorena"),
            costaStops,
        )
    }

    fun testShortenStopNameNormalizesArgentineStreetsAndCodes() {
        assertEquals(
            "Av. H. Yrigoyen y Av. Castro Barros",
            TransitLineColors.shortenStopName("Avenida Hipólito Yrigoyen y Avenida Castro Barros (8 - 86)"),
        )
        assertEquals(
            "Bv. Buenos Aires y Av. Gral. San Martín",
            TransitLineColors.shortenStopName("Boulebard Buenos Aires y Avenida General San Martín"),
        )
        assertEquals(
            "Bv. Marítimo y Pres. Perón",
            TransitLineColors.shortenStopName("Boulevard Marítimo y Presidente Perón"),
        )
        assertEquals(
            "Bv. Artigas y Tte. Gral. Richieri",
            TransitLineColors.shortenStopName("Bulevar Artigas y Teniente General Richieri"),
        )
        assertEquals(
            "Flores",
            TransitLineColors.shortenStopName("Flores Plataforma 1"),
        )
    }

    fun testFindMatchingStopIndexPrefersExactAndNormalizedMatch() {
        val stops = listOf("Once", "Caballito", "Flores", "Floresta", "Ramos Mejía")
        assertEquals(2, TransitLineColors.findMatchingStopIndex(stops, "Flores Plataforma 1"))
        assertEquals(3, TransitLineColors.findMatchingStopIndex(stops, "Floresta"))
        assertEquals(
            0,
            TransitLineColors.findMatchingStopIndex(listOf("Avenida de Mayo"), "Av. de Mayo"),
        )
    }

    fun testParseMultiWordAndAccentedTrainBadgesAndAbbreviations() {
        val sarmiento = parse(
            rawText = "Sube en \u200b\u200bSarmiento\u200b Moreno\nen 3 min · desde Flores",
            bigText = null,
        )
        assertEquals("Sarmiento", sarmiento.routeLine)
        assertEquals("Flores", sarmiento.currentStop)
        assertEquals("Moreno", sarmiento.nextStop)
        assertEquals(3, sarmiento.etaMinutes)
        assertEquals(TransitLegPhase.BOARDING, sarmiento.legPhase)

        val sanMartin = parse(
            rawText = "Sube en \u200b\u200bSan Martín\u200b Pilar\nen 5 min · desde Palermo",
            bigText = null,
        )
        assertEquals("San Martín", sanMartin.routeLine)
        assertEquals("Palermo", sanMartin.currentStop)
        assertEquals("Pilar", sanMartin.nextStop)

        val busWithPresArrow = parse(
            rawText = "\u200b\u200b197\u200b · 2 paradas restantes · 4 min\nAv. Pres. Perón -> Est. Ramos Mejía",
            bigText = null,
        )
        assertEquals("197", busWithPresArrow.routeLine)
        assertEquals("Av. Pres. Perón", busWithPresArrow.currentStop)
        assertEquals("Est. Ramos Mejía", busWithPresArrow.nextStop)

        val busWithPresBoarding = parse(
            rawText = "Sube en \u200b\u200b197\u200b Av. Pres. Perón\nen 4 min · desde Bv. San Martín",
            bigText = null,
        )
        assertEquals("197", busWithPresBoarding.routeLine)
        assertEquals("Bv. San Martín", busWithPresBoarding.currentStop)
        assertEquals("Av. Pres. Perón", busWithPresBoarding.nextStop)
    }

    fun testResolveRouteColorPriority() {
        val subteCColor = TransitLineColors.resolveRouteColorArgb("C", 0xFFFFD100.toInt())
        assertEquals(0xFF0167B2.toInt(), subteCColor)

        val liveTrainOverride = TransitLineColors.resolveRouteColorArgb("Sarmiento", 0xFFFF6D00.toInt())
        assertEquals(0xFFFF6D00.toInt(), liveTrainOverride)

        val fallbackTrainColor = TransitLineColors.resolveRouteColorArgb("Sarmiento", null)
        assertEquals(0xFF0099DB.toInt(), fallbackTrainColor)
    }

    fun testSpanishSubteTransferWithLineAndStop() {
        val parsed = parse(
            rawText = "Transborda a Línea C en Av. de Mayo · 3 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("C", parsed.transferLine)
        assertEquals("Av. de Mayo", parsed.transferStop)
        assertEquals(3, parsed.transferEtaMinutes)
        assertEquals(0xFF0167B2.toInt(), parsed.transferLineColorArgb)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
    }

    fun testSpanishTransferWithTransbordoNounAndDestination() {
        val parsed = parse(
            rawText = "Transbordo en Carlos Pellegrini a Línea B · 4 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("B", parsed.transferLine)
        assertEquals("Carlos Pellegrini", parsed.transferStop)
        assertEquals(4, parsed.transferEtaMinutes)
        assertEquals(0xFFEE1B2E.toInt(), parsed.transferLineColorArgb)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
    }

    fun testSpanishTransferWithZwsRouteBadge() {
        val parsed = parse(
            rawText = "Transborda a \u200b\u200bC\u200b en Plaza Miserere\nconexión en 2 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("C", parsed.transferLine)
        assertEquals("Plaza Miserere", parsed.transferStop)
        assertEquals(2, parsed.transferEtaMinutes)
    }

    fun testSpanishBusTransferNumericLine() {
        val parsed = parse(
            rawText = "Transborda a 152 en Santa Fe · 5 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("152", parsed.transferLine)
        assertEquals("Santa Fe", parsed.transferStop)
        assertEquals(5, parsed.transferEtaMinutes)
        assertEquals(0xFFE53935.toInt(), parsed.transferLineColorArgb)
    }

    fun testSpanishTrainTransferCambioDeTren() {
        val parsed = parse(
            rawText = "Cambio de tren en Retiro a Tren Mitre · 6 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("Mitre", parsed.transferLine)
        assertEquals("Retiro", parsed.transferStop)
        assertEquals(6, parsed.transferEtaMinutes)
        assertEquals(0xFF0072CE.toInt(), parsed.transferLineColorArgb)
    }

    fun testSpanishTransferConexionCon() {
        val parsed = parse(
            rawText = "Conexión con Línea H en Humberto 1° · 3 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("H", parsed.transferLine)
        assertEquals("Humberto 1°", parsed.transferStop)
        assertEquals(3, parsed.transferEtaMinutes)
        assertEquals(0xFFFFD100.toInt(), parsed.transferLineColorArgb)
    }

    fun testSpanishTransfiereASubte() {
        val parsed = parse(
            rawText = "Transfiere a Línea D en 9 de Julio · 2 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("D", parsed.transferLine)
        assertEquals("9 de Julio", parsed.transferStop)
        assertEquals(2, parsed.transferEtaMinutes)
        assertEquals(0xFF008067.toInt(), parsed.transferLineColorArgb)
    }

    fun testEnglishTransferWithLineAndStop() {
        val parsed = parse(
            rawText = "Transfer to Line C at 5 Av & E 42 St · 4 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("C", parsed.transferLine)
        assertEquals("5 Av & E 42 St", parsed.transferStop)
        assertEquals(4, parsed.transferEtaMinutes)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
    }

    fun testEnglishTransferAtStopToLine() {
        val parsed = parse(
            rawText = "Transfer at Times Square to Line 1 · 3 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("1", parsed.transferLine)
        assertEquals("Times Square", parsed.transferStop)
        assertEquals(3, parsed.transferEtaMinutes)
    }

    fun testEnglishTransferToBusRoute() {
        val parsed = parse(
            rawText = "Transfer to M15 at 42 St · 5 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("M15", parsed.transferLine)
        assertEquals("42 St", parsed.transferStop)
        assertEquals(5, parsed.transferEtaMinutes)
    }

    fun testEnglishConnectToSubway() {
        val parsed = parse(
            rawText = "Connect to Subway N at Queensboro Plaza · 2 min",
            bigText = null,
        )
        assertEquals(TransitLegPhase.TRANSFER, parsed.legPhase)
        assertEquals("N", parsed.transferLine)
        assertEquals("Queensboro Plaza", parsed.transferStop)
        assertEquals(2, parsed.transferEtaMinutes)
    }

    fun testEnglishTwoStageNotificationWithCurrentAndTransferLine() {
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

    // =========================================================================
    // Regression Tests from LiveTestPhotos (Buenos Aires Subte & Colectivo)
    // =========================================================================

    fun testRealCapturedWalkingLegWithDurationAndDistanceInTitle() {
        val parsed = parse(
            rawText = "Camina 3 min (250 m)",
            bigText = "Rosario Y Avenida José María Moreno (26 - 132) · Salida: 4:01 p.m.",
        )
        assertEquals(TransitLegPhase.WALKING, parsed.legPhase)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
        assertEquals(3, parsed.etaMinutes)
        assertEquals("26", parsed.routeLine)
        val stop = parsed.destinationStop ?: parsed.nextStop
        assertEquals("Rosario Y Avenida José María Moreno", stop)
    }

    fun testRealCapturedFinalDestinationWalkingLegCasa() {
        val parsed = parse(
            rawText = "Llegarás en 2 min (210 m)",
            bigText = "Casa",
        )
        assertEquals(TransitLegPhase.WALKING, parsed.legPhase)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
        assertEquals(2, parsed.etaMinutes)
        assertEquals("Casa", parsed.destinationStop)
    }

    fun testRealCapturedBusRideViajaHastaWithCountdown() {
        val parsed = parse(
            rawText = "Viaja hasta 3840 Yrigoyen Hipolito Av.",
            bigText = "6 paradas · 6 min",
        )
        assertEquals(TransitLegPhase.RIDING, parsed.legPhase)
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
        assertEquals(6, parsed.remainingStops)
        assertEquals(6, parsed.etaMinutes)
        assertEquals("3840 Yrigoyen Hipolito Av", parsed.destinationStop)
    }

    fun testRealCapturedAlightNotificationWithEnglishNextStopBody() {
        val parsed = parse(
            rawText = "Bájate en 3840 Yrigoyen Hipolito Av.",
            bigText = "Next stop · 1 min",
        )
        assertEquals(NavigationStatus.NAVIGATING, parsed.status)
        assertEquals(true, parsed.isAlightWarning)
        assertEquals(1, parsed.remainingStops)
        assertEquals(1, parsed.etaMinutes)
        assertEquals("3840 Yrigoyen Hipolito Av", parsed.destinationStop)
    }

    fun testShortenStopNameWithInvertedAddressWithoutPeriodAndBareRouteNumbers() {
        val shortenedBusAddress = TransitLineColors.shortenStopName("3840 Yrigoyen Hipolito Av")
        assertEquals("Av. H. Yrigoyen 3840", shortenedBusAddress)

        val shortenedWithBareRoutes = TransitLineColors.shortenStopName("Rosario Y Av. José María Moreno 26 - 132")
        assertEquals("Rosario y Av. J. M. Moreno", shortenedWithBareRoutes)
    }
}
