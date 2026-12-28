package com.mapscoms.wear.ui

import com.mapscoms.shared.model.AppSettings
import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.wear.data.TransitDataRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class NavigationViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `maps null and IDLE transit data to Idle state`() = runTest(testDispatcher) {
        val repository = TransitDataRepository()
        val viewModel = NavigationViewModel(repository)
        runCurrent()

        assertIs<NavigationUiState.Idle>(viewModel.uiState.value)

        repository.update(TransitData(status = NavigationStatus.IDLE))
        runCurrent()

        assertIs<NavigationUiState.Idle>(viewModel.uiState.value)
    }

    @Test
    fun `maps NAVIGATING above threshold to Active state`() = runTest(testDispatcher) {
        val repository = TransitDataRepository()
        val viewModel = NavigationViewModel(repository)
        val data = TransitData(
            routeLine = "C-1",
            currentStop = "Maria Zambrano",
            nextStop = "Plaza de la Amistad",
            remainingStops = 4,
            etaMinutes = 12,
            status = NavigationStatus.NAVIGATING
        )

        repository.update(data)
        runCurrent()

        val state = assertIs<NavigationUiState.Active>(viewModel.uiState.value)
        assertEquals(data, state.data)
    }

    @Test
    fun `maps NAVIGATING within threshold or with alightWarning to Alert state`() = runTest(testDispatcher) {
        val repository = TransitDataRepository()
        val viewModel = NavigationViewModel(repository)

        val thresholdData = TransitData(
            currentStop = "Stop A",
            nextStop = "Stop B",
            remainingStops = 2,
            etaMinutes = 5,
            status = NavigationStatus.NAVIGATING
        )
        repository.update(thresholdData)
        runCurrent()

        val thresholdState = assertIs<NavigationUiState.Alert>(viewModel.uiState.value)
        assertEquals(thresholdData, thresholdState.data)

        // When alerts are disabled, remainingStops within threshold goes to Active unless isAlightWarning is true
        repository.updateSettings(AppSettings(alertThreshold = 2, alertEnabled = false))
        runCurrent()
        assertIs<NavigationUiState.Active>(viewModel.uiState.value)

        val alightData = thresholdData.copy(remainingStops = 5, isAlightWarning = true)
        repository.update(alightData)
        runCurrent()
        val alightState = assertIs<NavigationUiState.Alert>(viewModel.uiState.value)
        assertEquals(alightData, alightState.data)
    }

    @Test
    fun `maps ARRIVED to DestinationReached and auto-clears after 5000ms`() = runTest(testDispatcher) {
        val repository = TransitDataRepository()
        val viewModel = NavigationViewModel(repository)
        val arrivedData = TransitData(
            currentStop = null,
            destinationStop = "Plaza de la Amistad",
            nextStop = "Fallback Stop",
            remainingStops = 0,
            status = NavigationStatus.ARRIVED
        )

        repository.update(arrivedData)
        runCurrent()

        val reached = assertIs<NavigationUiState.DestinationReached>(viewModel.uiState.value)
        assertEquals("Plaza de la Amistad", reached.destinationStop)

        advanceTimeBy(4_999L)
        runCurrent()
        assertIs<NavigationUiState.DestinationReached>(viewModel.uiState.value)

        advanceTimeBy(1L)
        runCurrent()
        assertIs<NavigationUiState.Idle>(viewModel.uiState.value)
    }

    @Test
    fun `ARRIVED prefers currentStop then destinationStop then nextStop`() = runTest(testDispatcher) {
        val repository = TransitDataRepository()
        val viewModel = NavigationViewModel(repository)

        repository.update(
            TransitData(
                currentStop = "Current",
                destinationStop = "Dest",
                nextStop = "Next",
                status = NavigationStatus.ARRIVED
            )
        )
        runCurrent()
        assertEquals(
            "Current",
            assertIs<NavigationUiState.DestinationReached>(viewModel.uiState.value).destinationStop
        )

        repository.update(
            TransitData(
                currentStop = null,
                destinationStop = null,
                nextStop = "Next",
                status = NavigationStatus.ARRIVED
            )
        )
        runCurrent()
        assertEquals(
            "Next",
            assertIs<NavigationUiState.DestinationReached>(viewModel.uiState.value).destinationStop
        )
    }

    @Test
    fun `dismiss clears repository back to Idle immediately`() = runTest(testDispatcher) {
        val repository = TransitDataRepository()
        val viewModel = NavigationViewModel(repository)

        repository.update(
            TransitData(
                currentStop = "Central",
                status = NavigationStatus.ARRIVED
            )
        )
        runCurrent()
        assertIs<NavigationUiState.DestinationReached>(viewModel.uiState.value)

        viewModel.dismiss()
        runCurrent()
        assertIs<NavigationUiState.Idle>(viewModel.uiState.value)
    }

    @Test
    fun `triggerTestAlert delegates to vibration alert manager`() = runTest(testDispatcher) {
        val repository = TransitDataRepository()
        var testAlertCalled = false
        val fakeDriver = object : com.mapscoms.wear.haptics.HapticsDriver {
            override fun vibrateApproaching() {}
            override fun vibrateArrival() {}
            override fun vibrateUrgentNextStop() { testAlertCalled = true }
            override fun isDndActive(): Boolean = false
        }
        val alertManager = com.mapscoms.wear.haptics.VibrationAlertManager(fakeDriver)
        val viewModel = NavigationViewModel(repository, alertManager)

        viewModel.triggerTestAlert()
        kotlin.test.assertTrue(testAlertCalled)
    }
}
