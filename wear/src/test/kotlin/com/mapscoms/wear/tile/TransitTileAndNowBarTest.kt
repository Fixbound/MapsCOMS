package com.mapscoms.wear.tile

import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.shared.model.TransitLegPhase
import com.mapscoms.wear.service.OngoingTripNotificationManager
import org.junit.Assert.assertEquals
import org.junit.Test

class TransitTileAndNowBarTest {

    @Test
    fun `formatNowBarPillText renders compact stops and eta for riding`() {
        val threeStops = TransitData(
            status = NavigationStatus.NAVIGATING,
            legPhase = TransitLegPhase.RIDING,
            remainingStops = 3,
            etaMinutes = 5
        )
        assertEquals("3 par · 5m", OngoingTripNotificationManager.formatNowBarPillText(threeStops))

        val oneStop = threeStops.copy(remainingStops = 1, etaMinutes = 1)
        assertEquals("1 par · 1m", OngoingTripNotificationManager.formatNowBarPillText(oneStop))
    }

    @Test
    fun `formatNowBarPillText handles walking and transfer phases`() {
        val walking = TransitData(
            status = NavigationStatus.NAVIGATING,
            legPhase = TransitLegPhase.WALKING,
            etaMinutes = 4
        )
        assertEquals("A pie 4m", OngoingTripNotificationManager.formatNowBarPillText(walking))

        val transfer = TransitData(
            status = NavigationStatus.NAVIGATING,
            legPhase = TransitLegPhase.TRANSFER,
            transferEtaMinutes = 2
        )
        assertEquals("Comb 2m", OngoingTripNotificationManager.formatNowBarPillText(transfer))
    }

    @Test
    fun `buildTileSummary renders idle, riding, and arrived states`() {
        val idle = TransitTileService.buildTileSummary(null)
        assertEquals("Sin viaje activo", idle.headline)

        val riding = TransitTileService.buildTileSummary(
            TransitData(
                status = NavigationStatus.NAVIGATING,
                legPhase = TransitLegPhase.RIDING,
                routeLine = "Línea A",
                nextStop = "Primera Junta",
                remainingStops = 2,
                etaMinutes = 3
            )
        )
        assertEquals("Línea A", riding.topLabel)
        assertEquals("Faltan 2 paradas", riding.headline)
        assertEquals("Primera Junta", riding.subtitle)
        assertEquals("ETA 3 min", riding.bottomLabel)

        val arrived = TransitTileService.buildTileSummary(
            TransitData(
                status = NavigationStatus.ARRIVED,
                destinationStop = "Plaza de Mayo"
            )
        )
        assertEquals("Llegaste", arrived.headline)
        assertEquals("Plaza de Mayo", arrived.subtitle)
    }
}
