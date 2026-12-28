package com.mapscoms.app.network

import com.mapscoms.shared.model.AppSettings
import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.shared.protocol.WearablePaths
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json

private class FakeWearTransport : WearTransport {
    val dataItems = mutableListOf<Pair<String, String>>()
    val messages = mutableListOf<Pair<String, String>>()
    var nodesCount: Int = 1
    var nodeNames: List<String> = listOf("Galaxy Watch7")

    override suspend fun putDataItem(path: String, payload: ByteArray) {
        dataItems.add(path to String(payload, Charsets.UTF_8))
    }

    override suspend fun sendMessageToAllNodes(path: String, payload: ByteArray) {
        messages.add(path to String(payload, Charsets.UTF_8))
    }

    override suspend fun getConnectedNodesCount(): Int = nodesCount

    override suspend fun getConnectedNodeNames(): List<String> = nodeNames
}

@OptIn(ExperimentalCoroutinesApi::class)
class WearDataSenderTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `rapid transit updates coalesce within 2000ms and deliver trailing state`() = runTest {
        val transport = FakeWearTransport()
        val sender = WearDataSender(transport, backgroundScope)
        val settings = AppSettings(alertThreshold = 2, alertEnabled = true)

        sender.onTransitDataChanged(
            TransitData(remainingStops = 5, status = NavigationStatus.NAVIGATING),
            settings
        )
        advanceTimeBy(500L)
        runCurrent()
        assertTrue(transport.dataItems.isEmpty())

        sender.onTransitDataChanged(
            TransitData(remainingStops = 4, status = NavigationStatus.NAVIGATING),
            settings
        )
        advanceTimeBy(1999L)
        runCurrent()
        assertTrue(transport.dataItems.isEmpty())

        advanceTimeBy(1L)
        runCurrent()

        assertEquals(1, transport.dataItems.size)
        val (path, payload) = transport.dataItems.single()
        assertEquals(WearablePaths.DATA_TRANSIT, path)
        val decoded = json.decodeFromString(TransitData.serializer(), payload)
        assertEquals(4, decoded.remainingStops)
    }

    @Test
    fun `threshold alert sends immediately without 2000ms debounce`() = runTest {
        val transport = FakeWearTransport()
        val sender = WearDataSender(transport, backgroundScope)
        val settings = AppSettings(alertThreshold = 2, alertEnabled = true)

        sender.onTransitDataChanged(
            TransitData(remainingStops = 2, status = NavigationStatus.NAVIGATING),
            settings
        )
        runCurrent()

        assertEquals(1, transport.messages.size)
        val (path, payload) = transport.messages.single()
        assertEquals(WearablePaths.MSG_ALERT, path)
        assertTrue(payload.contains("\"stops\":2"))
        assertTrue(transport.dataItems.isEmpty())

        advanceTimeBy(2000L)
        runCurrent()
        assertEquals(1, transport.dataItems.size)
    }

    @Test
    fun `duplicate remaining stops suppresses repeat alert until stops drop`() = runTest {
        val transport = FakeWearTransport()
        val sender = WearDataSender(transport, backgroundScope)
        val settings = AppSettings(alertThreshold = 2, alertEnabled = true)

        sender.onTransitDataChanged(
            TransitData(remainingStops = 2, status = NavigationStatus.NAVIGATING),
            settings
        )
        runCurrent()
        sender.onTransitDataChanged(
            TransitData(remainingStops = 2, etaMinutes = 6, status = NavigationStatus.NAVIGATING),
            settings
        )
        runCurrent()
        assertEquals(1, transport.messages.size)

        sender.onTransitDataChanged(
            TransitData(remainingStops = 1, etaMinutes = 3, status = NavigationStatus.NAVIGATING),
            settings
        )
        runCurrent()
        assertEquals(2, transport.messages.size)
        assertTrue(transport.messages.last().second.contains("\"stops\":1"))
    }

    @Test
    fun `disabled alert setting suppresses threshold alert`() = runTest {
        val transport = FakeWearTransport()
        val sender = WearDataSender(transport, backgroundScope)
        val settings = AppSettings(alertThreshold = 0, alertEnabled = false)

        sender.onTransitDataChanged(
            TransitData(remainingStops = 1, status = NavigationStatus.NAVIGATING),
            settings
        )
        runCurrent()

        assertTrue(transport.messages.isEmpty())
    }

    @Test
    fun `arrived status sends navigation ended immediately and resets duplicate suppression`() = runTest {
        val transport = FakeWearTransport()
        val sender = WearDataSender(transport, backgroundScope)
        val settings = AppSettings(alertThreshold = 2, alertEnabled = true)

        sender.onTransitDataChanged(
            TransitData(remainingStops = 2, status = NavigationStatus.NAVIGATING),
            settings
        )
        runCurrent()
        assertEquals(1, transport.messages.size)

        sender.onTransitDataChanged(
            TransitData(remainingStops = 0, status = NavigationStatus.ARRIVED),
            settings
        )
        runCurrent()
        assertEquals(2, transport.messages.size)
        assertEquals(WearablePaths.MSG_NAV_ENDED, transport.messages.last().first)

        sender.onTransitDataChanged(
            TransitData(remainingStops = 2, status = NavigationStatus.NAVIGATING),
            settings
        )
        runCurrent()
        assertEquals(3, transport.messages.size)
        assertEquals(WearablePaths.MSG_ALERT, transport.messages.last().first)
    }

    @Test
    fun `sendNavigationEnded cancels pending debounced data and sends end message`() = runTest {
        val transport = FakeWearTransport()
        val sender = WearDataSender(transport, backgroundScope)
        val settings = AppSettings(alertThreshold = 2, alertEnabled = true)

        sender.onTransitDataChanged(
            TransitData(remainingStops = 4, status = NavigationStatus.NAVIGATING),
            settings
        )
        advanceTimeBy(500L)
        runCurrent()

        sender.sendNavigationEnded()
        runCurrent()

        assertEquals(1, transport.messages.size)
        assertEquals(WearablePaths.MSG_NAV_ENDED, transport.messages.single().first)

        advanceTimeBy(3000L)
        runCurrent()
        assertTrue(transport.dataItems.isEmpty())
    }

    @Test
    fun `onSettingsChanged puts settings data item`() = runTest {
        val transport = FakeWearTransport()
        val sender = WearDataSender(transport, backgroundScope)

        sender.onSettingsChanged(AppSettings(alertThreshold = 3, alertEnabled = true))
        runCurrent()

        assertEquals(1, transport.dataItems.size)
        val (path, payload) = transport.dataItems.single()
        assertEquals(WearablePaths.DATA_SETTINGS, path)
        val decoded = json.decodeFromString(AppSettings.serializer(), payload)
        assertEquals(AppSettings(alertThreshold = 3, alertEnabled = true), decoded)
    }

    @Test
    fun `sendStopMonitoring dispatches message and cancels pending debounced data`() = runTest {
        val transport = FakeWearTransport()
        val sender = WearDataSender(transport, backgroundScope)
        val settings = AppSettings()

        sender.onTransitDataChanged(
            TransitData(remainingStops = 4, status = NavigationStatus.NAVIGATING),
            settings
        )
        advanceTimeBy(500L)
        runCurrent()

        sender.sendStopMonitoring(reason = "USER_REQUEST")
        runCurrent()

        assertEquals(1, transport.messages.size)
        val (path, payload) = transport.messages.single()
        assertEquals(WearablePaths.MSG_STOP_MONITORING, path)
        assertTrue(payload.contains("USER_REQUEST"))

        advanceTimeBy(3000L)
        runCurrent()
        assertTrue(transport.dataItems.isEmpty())
    }

    @Test
    fun `sendTestAlert transmits MSG_TEST_ALERT immediately without debounce`() = runTest {
        val transport = FakeWearTransport()
        val sender = WearDataSender(transport, backgroundScope)

        sender.sendTestAlert(stops = 1, message = "Alerta de prueba")
        runCurrent()

        assertEquals(1, transport.messages.size)
        val (path, payload) = transport.messages.single()
        assertEquals(WearablePaths.MSG_TEST_ALERT, path)
        assertTrue(payload.contains("TEST"))
        assertTrue(payload.contains("Alerta de prueba"))
    }

    @Test
    fun `sendRemoteLaunch transmits MSG_REMOTE_LAUNCH and respects cooldown unless forced`() = runTest {
        val transport = FakeWearTransport()
        val sender = WearDataSender(transport, backgroundScope)

        sender.sendRemoteLaunch(force = false)
        runCurrent()
        assertEquals(1, transport.messages.size)
        assertEquals(WearablePaths.MSG_REMOTE_LAUNCH, transport.messages.single().first)

        // Rapid duplicate call within 5000ms should be suppressed
        sender.sendRemoteLaunch(force = false)
        runCurrent()
        assertEquals(1, transport.messages.size)

        // Force = true bypasses cooldown
        sender.sendRemoteLaunch(force = true)
        runCurrent()
        assertEquals(2, transport.messages.size)
        assertEquals(WearablePaths.MSG_REMOTE_LAUNCH, transport.messages.last().first)
    }

    @Test
    fun `getConnectedNodeNames returns node names from transport`() = runTest {
        val transport = FakeWearTransport()
        transport.nodeNames = listOf("Galaxy Watch7", "Pixel Watch 3")
        val sender = WearDataSender(transport, backgroundScope)

        val names = sender.getConnectedNodeNames()
        assertEquals(listOf("Galaxy Watch7", "Pixel Watch 3"), names)
    }
}
