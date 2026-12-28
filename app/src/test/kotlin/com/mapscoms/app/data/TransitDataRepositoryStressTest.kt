package com.mapscoms.app.data

import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.shared.model.TransitLegPhase
import com.mapscoms.shared.model.TransitLineColors
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest

class TransitDataRepositoryStressTest {

    // =========================================================================
    // 1. Boundary Threshold Testing (89_999ms, 90_000ms, 90_001ms)
    // =========================================================================

    @Test
    fun `stall boundary exact threshold analysis at 89999ms, 90000ms, and 90001ms`() {
        val baseTime = 1_000_000L
        var simulatedTime = baseTime
        val repository = TransitDataRepository(timeProvider = { simulatedTime })

        val initialData = TransitData(
            routeLine = "Subte D",
            currentStop = "Catedral",
            status = NavigationStatus.NAVIGATING,
            timestamp = baseTime
        )
        repository.update(initialData)

        // Threshold - 1ms: 89_999ms elapsed
        simulatedTime = baseTime + 89_999L
        val stalledAt89999 = repository.checkStall(simulatedTime)
        assertFalse(stalledAt89999, "At 89_999ms elapsed, checkStall must return false")
        val dataAt89999 = repository.transitData.value
        assertNotNull(dataAt89999)
        assertFalse(dataAt89999.isStalled, "isStalled must be false at 89_999ms")
        assertEquals(0L, dataAt89999.stalledDurationSeconds)

        // Exact Threshold: 90_000ms elapsed
        // Note: Contract specifies elapsed > STALL_THRESHOLD_MS (90_000ms)
        simulatedTime = baseTime + 90_000L
        val stalledAt90000 = repository.checkStall(simulatedTime)
        assertFalse(stalledAt90000, "At exactly 90_000ms elapsed, checkStall must return false (strictly > 90s required)")
        val dataAt90000 = repository.transitData.value
        assertNotNull(dataAt90000)
        assertFalse(dataAt90000.isStalled, "isStalled must be false at exactly 90_000ms")
        assertEquals(0L, dataAt90000.stalledDurationSeconds)

        // Threshold + 1ms: 90_001ms elapsed
        simulatedTime = baseTime + 90_001L
        val stalledAt90001 = repository.checkStall(simulatedTime)
        assertTrue(stalledAt90001, "At 90_001ms elapsed, checkStall must return true")
        val dataAt90001 = repository.transitData.value
        assertNotNull(dataAt90001)
        assertTrue(dataAt90001.isStalled, "isStalled must be true at 90_001ms")
        assertEquals(90L, dataAt90001.stalledDurationSeconds, "90_001ms / 1000 = 90s")
    }

    @Test
    fun `stall status toggles dynamically when time oscillates around boundary`() {
        val baseTime = 5_000_000L
        val repository = TransitDataRepository(timeProvider = { baseTime })

        repository.update(
            TransitData(
                routeLine = "152",
                status = NavigationStatus.NAVIGATING,
                timestamp = baseTime
            )
        )

        // 1. Move to stalled
        assertTrue(repository.checkStall(baseTime + 90_500L))
        assertTrue(repository.transitData.value?.isStalled == true)

        // 2. Oscillate back below threshold (e.g. system clock correction or fresh base reset)
        assertFalse(repository.checkStall(baseTime + 85_000L))
        assertFalse(repository.transitData.value?.isStalled == true)
        assertEquals(0L, repository.transitData.value?.stalledDurationSeconds)

        // 3. Move back above threshold
        assertTrue(repository.checkStall(baseTime + 91_000L))
        assertTrue(repository.transitData.value?.isStalled == true)
        assertEquals(91L, repository.transitData.value?.stalledDurationSeconds)
    }

    // =========================================================================
    // 2. Premature Trip Completion Guard & Status Invariance
    // =========================================================================

    @Test
    fun `extreme stall durations NEVER trigger premature trip completion or change status`() {
        val baseTime = 10_000_000L
        val repository = TransitDataRepository(timeProvider = { baseTime })

        val navigatingData = TransitData(
            routeLine = "Subte H",
            currentStop = "Hospitales",
            destinationStop = "Facultad de Derecho",
            remainingStops = 11,
            status = NavigationStatus.NAVIGATING,
            timestamp = baseTime
        )
        repository.update(navigatingData)

        val testDurations = listOf(
            90_001L to 90L,             // 1.5 minutes
            300_000L to 300L,           // 5 minutes
            900_000L to 900L,           // 15 minutes
            3_600_000L to 3600L,        // 1 hour
            86_400_000L to 86400L,      // 24 hours
            604_800_000L to 604800L     // 7 days in tunnel / lost signal
        )

        for ((elapsedMs, expectedSec) in testDurations) {
            val checkTime = baseTime + elapsedMs
            val isStalled = repository.checkStall(checkTime)
            assertTrue(isStalled, "Should report stall at $elapsedMs ms")

            val currentData = repository.transitData.value
            assertNotNull(currentData)
            assertTrue(currentData.isStalled)
            assertEquals(expectedSec, currentData.stalledDurationSeconds)

            // CRITICAL GUARD: status must ALWAYS remain NAVIGATING, never IDLE or ARRIVED
            assertEquals(NavigationStatus.NAVIGATING, currentData.status,
                "Navigation status must strictly remain NAVIGATING even after $expectedSec seconds of stall")
        }
    }

    @Test
    fun `checkStall ignores non-navigating statuses`() {
        val baseTime = 20_000_000L
        val repository = TransitDataRepository(timeProvider = { baseTime })

        // 1. IDLE status
        repository.update(
            TransitData(
                status = NavigationStatus.IDLE,
                timestamp = baseTime
            )
        )
        assertFalse(repository.checkStall(baseTime + 200_000L), "IDLE status should never stall")
        assertFalse(repository.transitData.value?.isStalled == true)

        // 2. ARRIVED status
        repository.update(
            TransitData(
                status = NavigationStatus.ARRIVED,
                timestamp = baseTime
            )
        )
        assertFalse(repository.checkStall(baseTime + 200_000L), "ARRIVED status should never stall")
        assertFalse(repository.transitData.value?.isStalled == true)

        // 3. Null data
        repository.clear()
        assertFalse(repository.checkStall(baseTime + 200_000L), "Null data should never stall")
    }

    // =========================================================================
    // 3. Multi-Stage Transitions & Clean Visited Stops Reset
    // =========================================================================

    @Test
    fun `multi-stage transit cycle cleans visited stops across RIDING, TRANSFER, RIDING, WALKING`() {
        val repository = TransitDataRepository()

        // Stage 1: RIDING Line 152 (stops A -> B -> C)
        val leg1Stop1 = repository.enrichWithTimeline(
            TransitData(
                routeLine = "152",
                currentStop = "Olivos",
                nextStop = "Vicente López",
                destinationStop = "Retiro",
                remainingStops = 5,
                legPhase = TransitLegPhase.RIDING,
                status = NavigationStatus.NAVIGATING
            )
        )
        assertEquals("Olivos", leg1Stop1.stops.first())

        val leg1Stop2 = repository.enrichWithTimeline(
            TransitData(
                routeLine = "152",
                currentStop = "Vicente López",
                nextStop = "Puente Saavedra",
                destinationStop = "Retiro",
                remainingStops = 4,
                legPhase = TransitLegPhase.RIDING,
                status = NavigationStatus.NAVIGATING
            )
        )
        assertTrue(leg1Stop2.stops.contains("Olivos") || leg1Stop2.isGenericCountdown)

        // Stage 2: TRANSFER to Subte D at Congreso de Tucumán
        val transferPhase = repository.enrichWithTimeline(
            TransitData(
                routeLine = "152",
                transferLine = "D",
                transferStop = "Congreso de Tucumán",
                legPhase = TransitLegPhase.TRANSFER,
                status = NavigationStatus.NAVIGATING
            )
        )
        // Must be completely clean: stops empty, currentStopIndex = -1, isGenericCountdown = false
        assertTrue(transferPhase.stops.isEmpty(), "Stops must be empty during TRANSFER")
        assertEquals(-1, transferPhase.currentStopIndex, "currentStopIndex must be -1 during TRANSFER")
        assertFalse(transferPhase.isGenericCountdown, "isGenericCountdown must be false during TRANSFER")
        assertEquals(TransitLineColors.resolveRouteColorArgb("D"), transferPhase.transferLineColorArgb)

        // Stage 3: RIDING Subte D (Congreso de Tucumán to Catedral)
        val leg2Stop1 = repository.enrichWithTimeline(
            TransitData(
                routeLine = "D",
                currentStop = "Congreso de Tucumán",
                destinationStop = "Catedral",
                remainingStops = 15,
                legPhase = TransitLegPhase.RIDING,
                status = NavigationStatus.NAVIGATING
            )
        )
        // Verify: Subte D stations resolved, and ZERO stations from Line 152 ("Olivos", "Vicente López")
        assertFalse(leg2Stop1.stops.contains("Olivos"), "Lingering stop 'Olivos' from Line 152 must not exist in Subte D")
        assertFalse(leg2Stop1.stops.contains("Vicente López"), "Lingering stop 'Vicente López' must not exist in Subte D")
        assertTrue(leg2Stop1.stops.contains("Congreso de Tucumán"))
        assertTrue(leg2Stop1.stops.contains("Juramento"))
        assertEquals(16, leg2Stop1.stops.size)
        assertEquals(0, leg2Stop1.currentStopIndex)

        // Stage 4: WALKING to final destination
        val walkingPhase = repository.enrichWithTimeline(
            TransitData(
                routeLine = "D",
                currentStop = "Catedral",
                destinationStop = "Plaza de Mayo",
                remainingStops = 0,
                legPhase = TransitLegPhase.WALKING,
                status = NavigationStatus.NAVIGATING
            )
        )
        assertTrue(walkingPhase.stops.isEmpty(), "Stops must be empty during WALKING")
        assertEquals(-1, walkingPhase.currentStopIndex, "currentStopIndex must be -1 during WALKING")
        assertFalse(walkingPhase.isGenericCountdown, "isGenericCountdown must be false during WALKING")

        // Stage 5: BOARDING next vehicle (e.g. Line 64)
        val boardingPhase = repository.enrichWithTimeline(
            TransitData(
                routeLine = "64",
                currentStop = "Plaza de Mayo",
                legPhase = TransitLegPhase.BOARDING,
                status = NavigationStatus.NAVIGATING
            )
        )
        assertTrue(boardingPhase.stops.isEmpty(), "Stops must be empty during BOARDING")
        assertEquals(-1, boardingPhase.currentStopIndex, "currentStopIndex must be -1 during BOARDING")
    }

    @Test
    fun `direct routeLine change flushes visited stops without explicit transfer phase`() {
        val repository = TransitDataRepository()

        // Ride Bus 60
        repository.enrichWithTimeline(
            TransitData(
                routeLine = "60",
                currentStop = "Parada 60-A",
                nextStop = "Parada 60-B",
                destinationStop = "Constitución",
                remainingStops = 3,
                legPhase = TransitLegPhase.RIDING,
                status = NavigationStatus.NAVIGATING
            )
        )

        // Change to Bus 152 directly
        val bus152 = repository.enrichWithTimeline(
            TransitData(
                routeLine = "152",
                currentStop = "Parada 152-A",
                nextStop = "Parada 152-B",
                destinationStop = "La Boca",
                remainingStops = 2,
                legPhase = TransitLegPhase.RIDING,
                status = NavigationStatus.NAVIGATING
            )
        )

        assertFalse(bus152.stops.contains("Parada 60-A"), "Stops from line 60 must be flushed on line change")
    }

    // =========================================================================
    // 4. Generic Countdown Timeline Boundary Stop Counts (0, 1, 2, 10)
    // =========================================================================

    @Test
    fun `generic countdown timeline boundary stop counts analysis`() {
        val repository = TransitDataRepository()

        // --- Boundary 1: remainingStops = 0 ---
        val data0 = repository.enrichWithTimeline(
            TransitData(
                routeLine = "CustomBus",
                currentStop = "Stop Start",
                nextStop = "Stop Next",
                destinationStop = "Stop End",
                remainingStops = 0,
                legPhase = TransitLegPhase.RIDING,
                status = NavigationStatus.NAVIGATING
            )
        )
        assertFalse(data0.isGenericCountdown, "At 0 remaining stops, isGenericCountdown must be false")

        // --- Boundary 2: remainingStops = 1 (nextStop != destinationStop) ---
        val data1Distinct = repository.enrichWithTimeline(
            TransitData(
                routeLine = "CustomBus",
                currentStop = "Origin",
                nextStop = "Intermediate",
                destinationStop = "Terminal",
                remainingStops = 1,
                legPhase = TransitLegPhase.RIDING,
                status = NavigationStatus.NAVIGATING
            )
        )
        assertTrue(data1Distinct.isGenericCountdown, "At 1 remaining stop, isGenericCountdown must be true")
        assertEquals(listOf("Origin", "Intermediate", "Terminal"), data1Distinct.stops)
        assertEquals(0, data1Distinct.currentStopIndex)

        // --- Boundary 2b: remainingStops = 1 (nextStop == destinationStop) ---
        val data1Same = repository.enrichWithTimeline(
            TransitData(
                routeLine = "CustomBus",
                currentStop = "Origin",
                nextStop = "Terminal",
                destinationStop = "Terminal",
                remainingStops = 1,
                legPhase = TransitLegPhase.RIDING,
                status = NavigationStatus.NAVIGATING
            )
        )
        assertTrue(data1Same.isGenericCountdown)
        assertEquals(listOf("Origin", "Terminal"), data1Same.stops, "Should avoid duplicate when next equals destination")
        assertEquals(0, data1Same.currentStopIndex)

        // --- Boundary 3: remainingStops = 2 ---
        val data2 = repository.enrichWithTimeline(
            TransitData(
                routeLine = "CustomBus",
                currentStop = "Station A",
                nextStop = "Station B",
                destinationStop = "Station C",
                remainingStops = 2,
                legPhase = TransitLegPhase.RIDING,
                status = NavigationStatus.NAVIGATING
            )
        )
        assertTrue(data2.isGenericCountdown, "At 2 remaining stops, isGenericCountdown must be true")
        assertEquals(listOf("Station A", "Station B", "Station C"), data2.stops)
        assertEquals(0, data2.currentStopIndex)

        // --- Boundary 4: remainingStops = 10 ---
        val data10 = repository.enrichWithTimeline(
            TransitData(
                routeLine = "CustomBus",
                currentStop = "Station Start",
                nextStop = "Station Next",
                destinationStop = "Station Final",
                remainingStops = 10,
                legPhase = TransitLegPhase.RIDING,
                status = NavigationStatus.NAVIGATING
            )
        )
        assertTrue(data10.isGenericCountdown, "At 10 remaining stops, isGenericCountdown must be true")
        assertEquals(0, data10.currentStopIndex)
        // Expected list:
        // Index 0: Station Start
        // Index 1: Station Next
        // Index 2..9: "En 2 paradas" .. "En 9 paradas" (8 items)
        // Index 10: Station Final
        val expected10 = listOf(
            "Station Start",
            "Station Next",
            "En 2 paradas",
            "En 3 paradas",
            "En 4 paradas",
            "En 5 paradas",
            "En 6 paradas",
            "En 7 paradas",
            "En 8 paradas",
            "En 9 paradas",
            "Station Final"
        )
        assertEquals(expected10, data10.stops)
        assertEquals(11, data10.stops.size)
    }

    @Test
    fun `generic countdown timeline handles missing and blank labels gracefully`() {
        val repository = TransitDataRepository()

        val dataWithNulls = repository.enrichWithTimeline(
            TransitData(
                routeLine = "UnknownLine",
                currentStop = null,
                nextStop = "",
                destinationStop = null,
                remainingStops = 3,
                legPhase = TransitLegPhase.RIDING,
                status = NavigationStatus.NAVIGATING
            )
        )

        assertTrue(dataWithNulls.isGenericCountdown)
        assertEquals("En viaje", dataWithNulls.stops[0])
        assertEquals("Próxima parada", dataWithNulls.stops[1])
        assertEquals("En 2 paradas", dataWithNulls.stops[2])
        assertEquals("Destino final", dataWithNulls.stops[3])
    }

    // =========================================================================
    // 5. Concurrency and Thread Safety
    // =========================================================================

    @Test
    fun `concurrent enrichWithTimeline and checkStall calls do not throw exceptions`() {
        runBlocking {
            val repository = TransitDataRepository()
            val baseData = TransitData(
                routeLine = "Subte A",
                currentStop = "Plaza de Mayo",
                destinationStop = "San Pedrito",
                remainingStops = 5,
                status = NavigationStatus.NAVIGATING,
                timestamp = 100_000L
            )
            repository.update(baseData)

            val deferreds = (1..50).map { i ->
                async(Dispatchers.Default) {
                    if (i % 2 == 0) {
                        repository.enrichWithTimeline(
                            baseData.copy(
                                currentStop = if (i % 4 == 0) "Perú" else "Lima",
                                remainingStops = i % 10
                            )
                        )
                    } else {
                        repository.checkStall(100_000L + i * 2_000L)
                    }
                }
            }

            deferreds.awaitAll()
            assertNotNull(repository.transitData.value)
        }
    }
}
