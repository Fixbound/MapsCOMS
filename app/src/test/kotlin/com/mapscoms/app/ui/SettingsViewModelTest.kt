package com.mapscoms.app.ui

import com.mapscoms.app.data.NotificationCapture
import com.mapscoms.app.data.NotificationCaptureRepository
import com.mapscoms.app.data.SettingsRepository
import com.mapscoms.app.data.TransitDataRepository
import com.mapscoms.app.diagnostic.PhoneDiagnosticProvider
import com.mapscoms.app.network.WearDataSender
import com.mapscoms.app.network.WearTransport
import com.mapscoms.shared.model.AppSettings
import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.shared.protocol.WearablePaths
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private class StubWearTransport(
    var connectedNodes: Int = 0,
    var nodeNames: List<String> = emptyList()
) : WearTransport {
    val putDataPaths = mutableListOf<String>()
    val messages = mutableListOf<Pair<String, String>>()

    override suspend fun putDataItem(path: String, payload: ByteArray) {
        putDataPaths.add(path)
    }

    override suspend fun sendMessageToAllNodes(path: String, payload: ByteArray) {
        messages.add(path to String(payload, Charsets.UTF_8))
    }

    override suspend fun getConnectedNodesCount(): Int = connectedNodes

    override suspend fun getConnectedNodeNames(): List<String> = nodeNames
}

private class FakePhoneDiagnosticProvider(
    var listenerGranted: Boolean = false,
    var postGranted: Boolean = false,
    var batteryIgnored: Boolean = false,
    var watchNodes: List<String> = emptyList(),
    var localAlertResult: Boolean = true
) : PhoneDiagnosticProvider {
    var triggerCount = 0

    override fun isNotificationListenerGranted(): Boolean = listenerGranted
    override fun isNotificationPermissionGranted(): Boolean = postGranted
    override fun isBatteryOptimizationIgnored(): Boolean = batteryIgnored
    override suspend fun getConnectedWatchNodes(): List<String> = watchNodes
    override suspend fun triggerLocalTestAlert(): Boolean {
        triggerCount++
        return localAlertResult
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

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
    fun `threshold updates persist in repository uiState and sync to wear`() = runTest(testDispatcher) {
        val transitRepo = TransitDataRepository()
        val settingsRepo = SettingsRepository()
        val transport = StubWearTransport()
        val sender = WearDataSender(transport, backgroundScope)
        val viewModel = SettingsViewModel(transitRepo, settingsRepo, sender)

        assertEquals(AppSettings(alertThreshold = 2, alertEnabled = true), viewModel.uiState.value.settings)

        viewModel.setAlertThreshold(3)
        runCurrent()
        assertEquals(AppSettings(alertThreshold = 3, alertEnabled = true), viewModel.uiState.value.settings)
        assertEquals(listOf(WearablePaths.DATA_SETTINGS), transport.putDataPaths)

        viewModel.setAlertThreshold(0)
        runCurrent()
        assertFalse(viewModel.uiState.value.settings.alertEnabled)
        assertEquals(0, viewModel.uiState.value.settings.alertThreshold)
    }

    @Test
    fun `notification permission and service toggle update uiState`() = runTest(testDispatcher) {
        val transitRepo = TransitDataRepository()
        val settingsRepo = SettingsRepository()
        val transport = StubWearTransport()
        val sender = WearDataSender(transport, backgroundScope)
        val viewModel = SettingsViewModel(transitRepo, settingsRepo, sender)

        assertFalse(viewModel.uiState.value.isNotificationAccessGranted)
        assertTrue(viewModel.uiState.value.isServiceEnabled)

        viewModel.updateNotificationPermission(true)
        viewModel.setServiceEnabled(false)
        runCurrent()

        assertTrue(viewModel.uiState.value.isNotificationAccessGranted)
        assertFalse(viewModel.uiState.value.isServiceEnabled)
    }

    @Test
    fun `watch connection and transit data updates propagate to uiState`() = runTest(testDispatcher) {
        val transitRepo = TransitDataRepository()
        val settingsRepo = SettingsRepository()
        val transport = StubWearTransport(connectedNodes = 2)
        val sender = WearDataSender(transport, backgroundScope)
        val viewModel = SettingsViewModel(transitRepo, settingsRepo, sender)

        val transitData = TransitData(
            routeLine = "L5",
            currentStop = "Central",
            nextStop = "Market St",
            remainingStops = 2,
            etaMinutes = 6,
            status = NavigationStatus.NAVIGATING
        )

        transitRepo.update(transitData)
        viewModel.refreshWatchConnection()
        runCurrent()

        assertTrue(viewModel.uiState.value.isWatchConnected)
        assertEquals(2, viewModel.uiState.value.connectedWatchCount)
        assertEquals(transitData, viewModel.uiState.value.lastTransitData)
    }

    @Test
    fun `refreshDiagnostics updates permissions battery status and watch node names`() = runTest(testDispatcher) {
        val transitRepo = TransitDataRepository()
        val settingsRepo = SettingsRepository()
        val transport = StubWearTransport()
        val sender = WearDataSender(transport, backgroundScope)
        val diagnostics = FakePhoneDiagnosticProvider(
            listenerGranted = true,
            postGranted = true,
            batteryIgnored = true,
            watchNodes = listOf("Galaxy Watch7")
        )
        val viewModel = SettingsViewModel(
            transitDataRepository = transitRepo,
            settingsRepository = settingsRepo,
            wearDataSender = sender,
            diagnosticProvider = diagnostics
        )

        assertFalse(viewModel.uiState.value.isNotificationAccessGranted)
        assertFalse(viewModel.uiState.value.isPostNotificationsGranted)
        assertFalse(viewModel.uiState.value.isBatteryOptimizationIgnored)

        viewModel.refreshDiagnostics()
        runCurrent()

        assertTrue(viewModel.uiState.value.isNotificationAccessGranted)
        assertTrue(viewModel.uiState.value.isPostNotificationsGranted)
        assertTrue(viewModel.uiState.value.isBatteryOptimizationIgnored)
        assertTrue(viewModel.uiState.value.isWatchConnected)
        assertEquals(listOf("Galaxy Watch7"), viewModel.uiState.value.connectedWatchNodes)
        assertTrue(viewModel.uiState.value.isAllDiagnosticsPassed)
    }

    @Test
    fun `triggerDiagnosticTestAlert executes local alert and sends test alert to watch`() = runTest(testDispatcher) {
        val transitRepo = TransitDataRepository()
        val settingsRepo = SettingsRepository()
        val transport = StubWearTransport()
        val sender = WearDataSender(transport, backgroundScope)
        val diagnostics = FakePhoneDiagnosticProvider(localAlertResult = true)
        val viewModel = SettingsViewModel(
            transitDataRepository = transitRepo,
            settingsRepository = settingsRepo,
            wearDataSender = sender,
            diagnosticProvider = diagnostics
        )

        assertNull(viewModel.uiState.value.testAlertFeedback)
        viewModel.triggerDiagnosticTestAlert()
        runCurrent()

        assertEquals(1, diagnostics.triggerCount)
        assertEquals(1, transport.messages.size)
        assertEquals(WearablePaths.MSG_TEST_ALERT, transport.messages.single().first)
        assertTrue(transport.messages.single().second.contains("TEST"))
        assertNotNull(viewModel.uiState.value.testAlertFeedback)
        assertTrue(viewModel.uiState.value.testAlertFeedback!!.contains("Alerta de prueba ejecutada"))
    }

    @Test
    fun `triggerCompanionRemoteLaunch sends MSG_REMOTE_LAUNCH message`() = runTest(testDispatcher) {
        val transitRepo = TransitDataRepository()
        val settingsRepo = SettingsRepository()
        val transport = StubWearTransport()
        val sender = WearDataSender(transport, backgroundScope)
        val viewModel = SettingsViewModel(transitRepo, settingsRepo, sender)

        viewModel.triggerCompanionRemoteLaunch(force = true)
        runCurrent()

        assertEquals(1, transport.messages.size)
        assertEquals(WearablePaths.MSG_REMOTE_LAUNCH, transport.messages.single().first)
    }

    @Test
    fun `notification capture updates and clear flow through uiState`() = runTest(testDispatcher) {
        val transitRepo = TransitDataRepository()
        val settingsRepo = SettingsRepository()
        val transport = StubWearTransport()
        val sender = WearDataSender(transport, backgroundScope)
        val captureRepo = NotificationCaptureRepository()
        val viewModel = SettingsViewModel(
            transitDataRepository = transitRepo,
            settingsRepository = settingsRepo,
            wearDataSender = sender,
            captureRepository = captureRepo
        )

        assertNull(viewModel.uiState.value.latestNotificationCapture)

        captureRepo.recordCapture(
            packageName = "com.google.android.apps.maps",
            channelId = "nav",
            category = "nav",
            postTime = 1000L,
            rawFields = mapOf("android.title" to "Línea 152"),
            currentTransitData = null
        )
        runCurrent()

        assertNotNull(viewModel.uiState.value.latestNotificationCapture)
        assertEquals("com.google.android.apps.maps", viewModel.uiState.value.latestNotificationCapture?.packageName)

        viewModel.clearNotificationCapture()
        runCurrent()

        assertNull(viewModel.uiState.value.latestNotificationCapture)
    }
}
