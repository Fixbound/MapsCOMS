package com.mapscoms.wear.ui

import app.cash.turbine.test
import com.mapscoms.shared.model.AppSettings
import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.shared.model.TransitLegPhase
import com.mapscoms.wear.data.TransitDataRepository
import com.mapscoms.wear.haptics.HapticsDriver
import com.mapscoms.wear.haptics.VibrationAlertManager
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.test.resetMain

@OptIn(ExperimentalCoroutinesApi::class)
class NavigationViewModelStressTest {

    private val testDispatcher = StandardTestDispatcher()

    private class StubDriver : HapticsDriver {
        var testAlertCount = 0
        override fun vibrateApproaching() {}
        override fun vibrateArrival() {}
        override fun vibrateUrgentNextStop() { testAlertCount++ }
        override fun isDndActive(): Boolean = false
    }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `rapid burst of 100 transit updates updates state without leaking or crashing`() = runTest(testDispatcher) {
        val repository = TransitDataRepository()
        val viewModel = NavigationViewModel(repository)
        runCurrent()

        // Send 99 updates from 99 down to 1 stop remaining
        for (i in 1..99) {
            repository.update(
                TransitData(
                    routeLine = "Line-$i",
                    currentStop = "Stop-$i",
                    nextStop = "Stop-${i + 1}",
                    remainingStops = 100 - i,
                    etaMinutes = 100 - i,
                    legPhase = TransitLegPhase.RIDING,
                    status = NavigationStatus.NAVIGATING
                )
            )
            runCurrent()
        }

        // At i = 99, remainingStops = 1 (within default threshold 1..2) -> Alert state
        val stateAt1 = assertIs<NavigationUiState.Alert>(viewModel.uiState.value)
        assertEquals("Line-99", stateAt1.data.routeLine)
        assertEquals(1, stateAt1.data.remainingStops)

        // At i = 100, remainingStops = 0 without alight warning -> Active state
        repository.update(
            TransitData(
                routeLine = "Line-100",
                currentStop = "Stop-100",
                remainingStops = 0,
                etaMinutes = 0,
                legPhase = TransitLegPhase.RIDING,
                status = NavigationStatus.NAVIGATING
            )
        )
        runCurrent()
        val stateAt0 = assertIs<NavigationUiState.Active>(viewModel.uiState.value)
        assertEquals("Line-100", stateAt0.data.routeLine)
        assertEquals(0, stateAt0.data.remainingStops)

        // If isAlightWarning is true at 0 stops -> Alert state
        repository.update(
            TransitData(
                routeLine = "Line-100",
                currentStop = "Stop-100",
                remainingStops = 0,
                isAlightWarning = true,
                status = NavigationStatus.NAVIGATING
            )
        )
        runCurrent()
        assertIs<NavigationUiState.Alert>(viewModel.uiState.value)

        // If status transitions to ARRIVED -> DestinationReached state
        repository.update(
            TransitData(
                destinationStop = "Stop-100",
                status = NavigationStatus.ARRIVED
            )
        )
        runCurrent()
        assertIs<NavigationUiState.DestinationReached>(viewModel.uiState.value)
    }

    @Test
    fun `autoClear is renewed when a second ARRIVED update is received before timeout`() = runTest(testDispatcher) {
        val repository = TransitDataRepository()
        val viewModel = NavigationViewModel(repository)
        runCurrent()

        // Arrival 1 at t = 0
        repository.update(
            TransitData(
                currentStop = "First Terminal",
                status = NavigationStatus.ARRIVED
            )
        )
        runCurrent()
        val state1 = assertIs<NavigationUiState.DestinationReached>(viewModel.uiState.value)
        assertEquals("First Terminal", state1.destinationStop)

        // Advance 3000ms
        advanceTimeBy(3_000L)
        runCurrent()
        assertIs<NavigationUiState.DestinationReached>(viewModel.uiState.value)

        // Arrival 2 at t = 3000ms with updated stop label
        repository.update(
            TransitData(
                currentStop = "First Terminal (Verified)",
                status = NavigationStatus.ARRIVED
            )
        )
        runCurrent()
        val state2 = assertIs<NavigationUiState.DestinationReached>(viewModel.uiState.value)
        assertEquals("First Terminal (Verified)", state2.destinationStop)

        // Advance another 3000ms (t = 6000ms total, but only 3000ms since arrival 2)
        advanceTimeBy(3_000L)
        runCurrent()
        // Must NOT have cleared yet!
        val stateStillReached = assertIs<NavigationUiState.DestinationReached>(viewModel.uiState.value)
        assertEquals("First Terminal (Verified)", stateStillReached.destinationStop)

        // Advance remaining 2000ms (reaches 5000ms since arrival 2)
        advanceTimeBy(2_000L)
        runCurrent()
        // Now it must be Idle
        assertIs<NavigationUiState.Idle>(viewModel.uiState.value)
        assertNull(repository.transitData.value)
    }

    @Test
    fun `autoClear is cancelled if user starts a new journey before 5000ms expires`() = runTest(testDispatcher) {
        val repository = TransitDataRepository()
        val viewModel = NavigationViewModel(repository)
        runCurrent()

        // User arrives
        repository.update(
            TransitData(
                currentStop = "Transfer Station",
                status = NavigationStatus.ARRIVED
            )
        )
        runCurrent()
        assertIs<NavigationUiState.DestinationReached>(viewModel.uiState.value)

        // Advance 2500ms
        advanceTimeBy(2_500L)
        runCurrent()

        // User immediately starts next leg (NAVIGATING)
        val nextLeg = TransitData(
            routeLine = "Subte B",
            currentStop = "Carlos Pellegrini",
            nextStop = "Florida",
            remainingStops = 3,
            status = NavigationStatus.NAVIGATING
        )
        repository.update(nextLeg)
        runCurrent()

        val activeState = assertIs<NavigationUiState.Active>(viewModel.uiState.value)
        assertEquals("Subte B", activeState.data.routeLine)

        // Advance well beyond 5000ms (e.g. 10_000ms)
        advanceTimeBy(10_000L)
        runCurrent()

        // Invariant check: navigation must NOT be cleared!
        val maintainedState = assertIs<NavigationUiState.Active>(viewModel.uiState.value)
        assertEquals("Subte B", maintainedState.data.routeLine)
        assertEquals(nextLeg, repository.transitData.value)
    }

    @Test
    fun `alightWarning overrides alertEnabled false and alertThreshold 0`() = runTest(testDispatcher) {
        val repository = TransitDataRepository()
        val viewModel = NavigationViewModel(repository)
        runCurrent()

        // Case 1: Alerts disabled in settings, but isAlightWarning is true
        repository.updateSettings(AppSettings(alertThreshold = 2, alertEnabled = false))
        val alightData = TransitData(
            routeLine = "152",
            currentStop = "Santa Fe y Callao",
            remainingStops = 5,
            isAlightWarning = true,
            status = NavigationStatus.NAVIGATING
        )
        repository.update(alightData)
        runCurrent()

        // Invariant: isAlightWarning MUST produce NavigationUiState.Alert regardless of alertEnabled
        assertIs<NavigationUiState.Alert>(viewModel.uiState.value)

        // Case 2: alertThreshold is 0, but isAlightWarning is true
        repository.updateSettings(AppSettings(alertThreshold = 0, alertEnabled = true))
        runCurrent()
        assertIs<NavigationUiState.Alert>(viewModel.uiState.value)

        // Case 3: When isAlightWarning is false and threshold is 0 -> reverts to Active
        repository.update(alightData.copy(isAlightWarning = false))
        runCurrent()
        assertIs<NavigationUiState.Active>(viewModel.uiState.value)
    }

    @Test
    fun `flow collection via Turbine captures sequential states accurately`() = runTest(testDispatcher) {
        val repository = TransitDataRepository()
        val viewModel = NavigationViewModel(repository)

        viewModel.uiState.test {
            // Initial state
            assertIs<NavigationUiState.Idle>(awaitItem())

            // Navigating active
            repository.update(
                TransitData(
                    routeLine = "D",
                    remainingStops = 5,
                    status = NavigationStatus.NAVIGATING
                )
            )
            val item2 = assertIs<NavigationUiState.Active>(awaitItem())
            assertEquals(5, item2.data.remainingStops)

            // Alert state
            repository.update(
                TransitData(
                    routeLine = "D",
                    remainingStops = 1,
                    status = NavigationStatus.NAVIGATING
                )
            )
            val item3 = assertIs<NavigationUiState.Alert>(awaitItem())
            assertEquals(1, item3.data.remainingStops)

            // Arrived
            repository.update(
                TransitData(
                    destinationStop = "Catedral",
                    status = NavigationStatus.ARRIVED
                )
            )
            val item4 = assertIs<NavigationUiState.DestinationReached>(awaitItem())
            assertEquals("Catedral", item4.destinationStop)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `triggerTestAlert safe with null VibrationAlertManager`() = runTest(testDispatcher) {
        val repository = TransitDataRepository()
        // Instantiate without alert manager
        val viewModel = NavigationViewModel(repository, vibrationAlertManager = null)

        // Must not throw NullPointerException
        viewModel.triggerTestAlert()
    }
}
