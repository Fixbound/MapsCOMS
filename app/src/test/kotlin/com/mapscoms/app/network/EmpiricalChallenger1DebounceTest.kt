package com.mapscoms.app.network

import com.mapscoms.shared.model.AppSettings
import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.shared.model.TransitLegPhase
import com.mapscoms.shared.protocol.WearablePaths
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json

private class AdversarialFakeTransport : WearTransport {
    val dataItems = mutableListOf<Pair<String, String>>()
    val messages = mutableListOf<Pair<String, String>>()

    override suspend fun putDataItem(path: String, payload: ByteArray) {
        dataItems.add(path to String(payload, Charsets.UTF_8))
    }

    override suspend fun sendMessageToAllNodes(path: String, payload: ByteArray) {
        messages.add(path to String(payload, Charsets.UTF_8))
    }

    override suspend fun getConnectedNodesCount(): Int = 1
}

@OptIn(ExperimentalCoroutinesApi::class)
class EmpiricalChallenger1DebounceTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val defaultSettings = AppSettings(alertThreshold = 2, alertEnabled = true)

    @Test
    fun testImmediateAlertDoesNotBypassCoalescingOfDataItems() {
        runTest {
            val transport = AdversarialFakeTransport()
            val sender = WearDataSender(transport, backgroundScope, debounceMs = 2000L)

            // Step 1: User is riding, 5 stops remaining
            sender.onTransitDataChanged(
                TransitData(
                    routeLine = "D",
                    remainingStops = 5,
                    legPhase = TransitLegPhase.RIDING,
                    status = NavigationStatus.NAVIGATING
                ),
                defaultSettings
            )
            runCurrent()
            advanceTimeBy(500L)
            runCurrent()

            // At 500ms, no data items or messages sent yet
            assertTrue(transport.dataItems.isEmpty(), "Data item should be waiting in debounce")
            assertTrue(transport.messages.isEmpty(), "No alert yet for 5 stops")

            // Step 2: Sudden drop to 2 stops (crosses threshold)
            sender.onTransitDataChanged(
                TransitData(
                    routeLine = "D",
                    remainingStops = 2,
                    legPhase = TransitLegPhase.RIDING,
                    status = NavigationStatus.NAVIGATING
                ),
                defaultSettings
            )
            runCurrent()

            // Crucial verification: Alert message dispatched immediately
            assertEquals(1, transport.messages.size, "MSG_ALERT must be sent immediately")
            assertEquals(WearablePaths.MSG_ALERT, transport.messages.first().first)
            assertTrue(transport.messages.first().second.contains("\"stops\":2"))

            // Crucial verification: DATA_TRANSIT is NOT bypassed! It must still be coalesced/debounced!
            assertTrue(transport.dataItems.isEmpty(), "Immediate alert must NOT flush DATA_TRANSIT early")

            // Step 3: Advance 1999ms (total 2499ms, only 1999ms since last change)
            advanceTimeBy(1999L)
            runCurrent()
            assertTrue(transport.dataItems.isEmpty(), "Still debouncing until full 2000ms passes")

            // Step 4: Advance last 1ms to reach 2000ms debounce
            advanceTimeBy(1L)
            runCurrent()

            assertEquals(1, transport.dataItems.size, "Exactly one coalesced DATA_TRANSIT item delivered")
            val delivered = json.decodeFromString(TransitData.serializer(), transport.dataItems.single().second)
            assertEquals(2, delivered.remainingStops)
        }
    }

    @Test
    fun testRapidBurstOfUpdatesCoalesceIntoSingleTrailingDelivery() {
        runTest {
            val transport = AdversarialFakeTransport()
            val sender = WearDataSender(transport, backgroundScope, debounceMs = 2000L)

            // Emit 10 rapid updates 200ms apart (total 1800ms)
            for (i in 1..10) {
                sender.onTransitDataChanged(
                    TransitData(
                        routeLine = "60",
                        remainingStops = 15 - i,
                        etaMinutes = 30 - i,
                        legPhase = TransitLegPhase.RIDING,
                        status = NavigationStatus.NAVIGATING
                    ),
                    defaultSettings
                )
                runCurrent()
                advanceTimeBy(200L)
                runCurrent()
            }

            // During rapid barrage, no data items must be flushed
            assertTrue(transport.dataItems.isEmpty(), "No data items should be sent during rapid burst")

            // Wait remaining debounce window (2000ms after 10th update)
            advanceTimeBy(2000L)
            runCurrent()

            assertEquals(1, transport.dataItems.size, "Only exactly one coalesced data item emitted")
            val finalData = json.decodeFromString(TransitData.serializer(), transport.dataItems.single().second)
            assertEquals(5, finalData.remainingStops, "Must deliver final trailing state (15 - 10 = 5 stops)")
            assertEquals(20, finalData.etaMinutes, "Must deliver final trailing ETA (30 - 10 = 20 min)")
        }
    }

    @Test
    fun testPhaseChangeFlushesDataImmediatelyWithoutWaitingDebounce() {
        runTest {
            val transport = AdversarialFakeTransport()
            val sender = WearDataSender(transport, backgroundScope, debounceMs = 2000L)

            // Step 1: Initial Walking state
            sender.onTransitDataChanged(
                TransitData(
                    legPhase = TransitLegPhase.WALKING,
                    etaMinutes = 5,
                    status = NavigationStatus.NAVIGATING
                ),
                defaultSettings
            )
            runCurrent()
            advanceTimeBy(2000L)
            runCurrent()
            assertEquals(1, transport.dataItems.size)

            // Step 2: Transition from WALKING to RIDING
            sender.onTransitDataChanged(
                TransitData(
                    routeLine = "D",
                    remainingStops = 4,
                    legPhase = TransitLegPhase.RIDING,
                    status = NavigationStatus.NAVIGATING
                ),
                defaultSettings
            )
            runCurrent()

            // Must flush immediately without 2000ms delay because legPhase changed
            assertEquals(2, transport.dataItems.size, "Phase change must flush data item immediately")
            val flushed = json.decodeFromString(TransitData.serializer(), transport.dataItems.last().second)
            assertEquals(TransitLegPhase.RIDING, flushed.legPhase)
            assertEquals(4, flushed.remainingStops)
        }
    }

    @Test
    fun testArrivedStatusFlushesImmediatelyAndSendsNavEnded() {
        runTest {
            val transport = AdversarialFakeTransport()
            val sender = WearDataSender(transport, backgroundScope, debounceMs = 2000L)

            sender.onTransitDataChanged(
                TransitData(
                    routeLine = "B",
                    remainingStops = 0,
                    destinationStop = "Leandro N. Alem",
                    status = NavigationStatus.ARRIVED
                ),
                defaultSettings
            )
            runCurrent()

            assertEquals(1, transport.dataItems.size, "ARRIVED must flush data item immediately")
            assertEquals(1, transport.messages.size, "ARRIVED must send MSG_NAV_ENDED immediately")
            assertEquals(WearablePaths.MSG_NAV_ENDED, transport.messages.single().first)
            assertTrue(transport.messages.single().second.contains("ARRIVED"))
            assertTrue(transport.messages.single().second.contains("Leandro N. Alem"))
        }
    }

    @Test
    fun testRouteLineTransferResetsAlertSuppression() {
        runTest {
            val transport = AdversarialFakeTransport()
            val sender = WearDataSender(transport, backgroundScope, debounceMs = 2000L)

            // Line D approaching: 2 stops remaining -> alerts
            sender.onTransitDataChanged(
                TransitData(
                    routeLine = "D",
                    remainingStops = 2,
                    legPhase = TransitLegPhase.RIDING,
                    status = NavigationStatus.NAVIGATING
                ),
                defaultSettings
            )
            runCurrent()
            assertEquals(1, transport.messages.size)

            // Transfer to Line H
            sender.onTransitDataChanged(
                TransitData(
                    routeLine = "H",
                    remainingStops = 2,
                    legPhase = TransitLegPhase.RIDING,
                    status = NavigationStatus.NAVIGATING
                ),
                defaultSettings
            )
            runCurrent()

            // Even though remainingStops is still 2, routeLine changed from D to H -> must alert!
            assertEquals(2, transport.messages.size, "Route line switch must re-arm alert suppression")
            assertEquals(WearablePaths.MSG_ALERT, transport.messages.last().first)
        }
    }
}
