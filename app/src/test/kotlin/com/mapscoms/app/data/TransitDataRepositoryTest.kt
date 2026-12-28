package com.mapscoms.app.data

import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.shared.model.TransitLegPhase
import com.mapscoms.shared.model.TransitLineColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class TransitDataRepositoryTest {

    @Test
    fun `initial state is null`() = runTest {
        val repository = TransitDataRepository()
        assertNull(repository.transitData.value)
    }

    @Test
    fun `update emits new transit data`() = runTest {
        val repository = TransitDataRepository()
        val data = TransitData(
            routeLine = "C-1",
            currentStop = "María Zambrano",
            nextStop = "Plaza de la Amistad",
            remainingStops = 3,
            etaMinutes = 12,
            status = NavigationStatus.NAVIGATING,
            timestamp = 1_000L
        )

        repository.update(data)

        assertEquals(data, repository.transitData.value)
    }

    @Test
    fun `clear resets transit data to null`() = runTest {
        val repository = TransitDataRepository()
        repository.update(
            TransitData(
                currentStop = "Stop A",
                remainingStops = 2,
                status = NavigationStatus.NAVIGATING
            )
        )

        repository.clear()

        assertNull(repository.transitData.value)
    }

    @Test
    fun `multiple updates retain latest state`() = runTest {
        val repository = TransitDataRepository()
        val first = TransitData(remainingStops = 4, status = NavigationStatus.NAVIGATING)
        val second = TransitData(remainingStops = 1, isAlightWarning = true, status = NavigationStatus.NAVIGATING)

        repository.update(first)
        repository.update(second)

        assertEquals(second, repository.transitData.value)
    }

    @Test
    fun `tunnel stall detected after 90 seconds without premature trip completion`() {
        var currentTime = 100_000L
        val repository = TransitDataRepository(timeProvider = { currentTime })

        val initialData = TransitData(
            routeLine = "Subte D",
            currentStop = "Catedral",
            nextStop = "9 de Julio",
            remainingStops = 4,
            status = NavigationStatus.NAVIGATING,
            timestamp = currentTime
        )
        repository.update(initialData)

        // Advance 80 seconds: below 90s threshold
        currentTime += 80_000L
        assertFalse(repository.checkStall(currentTime))
        assertFalse(repository.transitData.value?.isStalled ?: true)

        // Advance past 90 seconds (95 seconds total)
        currentTime += 15_000L
        assertTrue(repository.checkStall(currentTime))
        val stalledData = repository.transitData.value
        assertNotNull(stalledData)
        assertTrue(stalledData.isStalled)
        assertEquals(95L, stalledData.stalledDurationSeconds)

        // CRITICAL: Navigation status MUST strictly remain NAVIGATING
        assertEquals(NavigationStatus.NAVIGATING, stalledData.status)

        // Advance even further (e.g. 5 minutes in subway tunnel)
        currentTime += 205_000L
        repository.checkStall(currentTime)
        val deepTunnelData = repository.transitData.value
        assertNotNull(deepTunnelData)
        assertTrue(deepTunnelData.isStalled)
        assertEquals(300L, deepTunnelData.stalledDurationSeconds)
        assertEquals(NavigationStatus.NAVIGATING, deepTunnelData.status)
    }

    @Test
    fun `stall recovers cleanly when fresh notification update arrives`() {
        var currentTime = 200_000L
        val repository = TransitDataRepository(timeProvider = { currentTime })

        val initialData = TransitData(
            routeLine = "Subte B",
            currentStop = "Leandro N. Alem",
            status = NavigationStatus.NAVIGATING,
            timestamp = currentTime
        )
        repository.update(initialData)

        // Stall
        currentTime += 120_000L
        repository.checkStall(currentTime)
        assertTrue(repository.transitData.value?.isStalled ?: false)

        // Fresh notification upon leaving tunnel
        currentTime += 10_000L
        val freshData = TransitData(
            routeLine = "Subte B",
            currentStop = "Florida",
            nextStop = "Carlos Pellegrini",
            remainingStops = 3,
            status = NavigationStatus.NAVIGATING,
            timestamp = currentTime
        )
        repository.update(freshData)

        val recoveredData = repository.transitData.value
        assertNotNull(recoveredData)
        assertFalse(recoveredData.isStalled)
        assertEquals(0L, recoveredData.stalledDurationSeconds)
        assertEquals(NavigationStatus.NAVIGATING, recoveredData.status)
    }

    @Test
    fun `visited stops reset and transfer color resolved on transfer phase`() {
        val repository = TransitDataRepository()

        // Phase 1: Ride Line C
        val rideData1 = repository.enrichWithTimeline(
            TransitData(
                routeLine = "C",
                currentStop = "Retiro",
                destinationStop = "Constitución",
                status = NavigationStatus.NAVIGATING,
                legPhase = TransitLegPhase.RIDING
            )
        )
        assertTrue(rideData1.stops.isNotEmpty())
        assertEquals(9, rideData1.stops.size)

        // Phase 2: Enter Transfer stage to Line D
        val transferData = repository.enrichWithTimeline(
            TransitData(
                routeLine = "C",
                transferLine = "D",
                transferStop = "Diagonal Norte",
                status = NavigationStatus.NAVIGATING,
                legPhase = TransitLegPhase.TRANSFER
            )
        )

        assertTrue(transferData.stops.isEmpty())
        assertEquals(-1, transferData.currentStopIndex)
        assertFalse(transferData.isGenericCountdown)
        assertEquals(TransitLineColors.resolveRouteColorArgb("D"), transferData.transferLineColorArgb)
    }

    @Test
    fun `visited stops reset on stage transitions to walking and boarding`() {
        val repository = TransitDataRepository()

        repository.enrichWithTimeline(
            TransitData(
                routeLine = "60",
                currentStop = "Stop 1",
                status = NavigationStatus.NAVIGATING,
                legPhase = TransitLegPhase.RIDING
            )
        )

        val walking = repository.enrichWithTimeline(
            TransitData(
                routeLine = "60",
                status = NavigationStatus.NAVIGATING,
                legPhase = TransitLegPhase.WALKING
            )
        )
        assertTrue(walking.stops.isEmpty())
        assertEquals(-1, walking.currentStopIndex)

        val boarding = repository.enrichWithTimeline(
            TransitData(
                routeLine = "152",
                status = NavigationStatus.NAVIGATING,
                legPhase = TransitLegPhase.BOARDING
            )
        )
        assertTrue(boarding.stops.isEmpty())
        assertEquals(-1, boarding.currentStopIndex)
    }

    @Test
    fun `generic countdown timeline generated when station list is unavailable`() {
        val repository = TransitDataRepository()

        val busData = TransitData(
            routeLine = "152",
            currentStop = "Santa Fe y Callao",
            nextStop = "Facultad de Medicina",
            destinationStop = "Retiro",
            remainingStops = 4,
            status = NavigationStatus.NAVIGATING,
            legPhase = TransitLegPhase.RIDING
        )

        val enriched = repository.enrichWithTimeline(busData)

        assertTrue(enriched.isGenericCountdown)
        assertTrue(enriched.stops.isNotEmpty())
        assertEquals("Santa Fe y Callao", enriched.stops[0])
        assertEquals("Facultad de Medicina", enriched.stops[1])
        assertTrue(enriched.stops.contains("Retiro"))
        assertEquals(0, enriched.currentStopIndex)
    }

    @Test
    fun `generic countdown flag is false for subte routes with known stops`() {
        val repository = TransitDataRepository()

        val subteData = TransitData(
            routeLine = "A",
            currentStop = "Plaza de Mayo",
            destinationStop = "San Pedrito",
            remainingStops = 15,
            status = NavigationStatus.NAVIGATING,
            legPhase = TransitLegPhase.RIDING
        )

        val enriched = repository.enrichWithTimeline(subteData)

        assertFalse(enriched.isGenericCountdown)
        assertTrue(enriched.stops.contains("Plaza de Mayo"))
        assertTrue(enriched.stops.contains("Perú"))
    }
}
