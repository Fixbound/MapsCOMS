package com.mapscoms.app.network

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.mapscoms.shared.model.AppSettings
import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.shared.model.TransitLegPhase
import com.mapscoms.shared.protocol.AlertPayload
import com.mapscoms.shared.protocol.AlertType
import com.mapscoms.shared.protocol.NavigationEndedPayload
import com.mapscoms.shared.protocol.RemoteLaunchPayload
import com.mapscoms.shared.protocol.StopMonitoringPayload
import com.mapscoms.shared.protocol.WearablePaths
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Abstraction over the Wearable Data Layer API so [WearDataSender] can be tested on the JVM.
 */
interface WearTransport {
    suspend fun putDataItem(path: String, payload: ByteArray)
    suspend fun sendMessageToAllNodes(path: String, payload: ByteArray)
    suspend fun getConnectedNodesCount(): Int
    suspend fun getConnectedNodeNames(): List<String> = emptyList()
}

/**
 * Google Play Services implementation of [WearTransport].
 */
class PlayServicesWearTransport(context: Context) : WearTransport {

    private val dataClient = Wearable.getDataClient(context)
    private val messageClient = Wearable.getMessageClient(context)
    private val nodeClient = Wearable.getNodeClient(context)

    override suspend fun putDataItem(path: String, payload: ByteArray) {
        val request = PutDataRequest.create(path).apply {
            data = payload
            setUrgent()
        }
        dataClient.putDataItem(request).await()
        Log.d(TAG, "putDataItem path=$path bytes=${payload.size}")
        sendMessageToAllNodes(path, payload)
    }

    override suspend fun sendMessageToAllNodes(path: String, payload: ByteArray) {
        val nodes = nodeClient.connectedNodes.await()
        Log.d(TAG, "sendMessage path=$path nodes=${nodes.map { it.id }}")
        for (node in nodes) {
            messageClient.sendMessage(node.id, path, payload).await()
        }
    }

    companion object {
        private const val TAG = "MapsCOMS/WearSender"
    }

    override suspend fun getConnectedNodesCount(): Int {
        return nodeClient.connectedNodes.await().size
    }

    override suspend fun getConnectedNodeNames(): List<String> {
        return nodeClient.connectedNodes.await().map { it.displayName.ifBlank { it.id } }
    }
}

/**
 * Coordinates Wearable Data Layer sync from phone to watch.
 *
 * State updates on `/transit/data` are debounced by [debounceMs] so rapid Google Maps updates
 * coalesce while the trailing state is always delivered. Threshold alerts and navigation-ended
 * signals are sent immediately via the Message API with no debounce.
 */
@Singleton
class WearDataSender(
    private val transport: WearTransport,
    private val scope: CoroutineScope,
    private val debounceMs: Long = DEFAULT_DEBOUNCE_MS
) {
    private val stateLock = Any()
    private var debounceJob: Job? = null
    private var lastAlertedStops: Int = -1
    private var lastAlertedRouteLine: String? = null
    private var lastQueuedSemanticData: TransitData? = null
    private var lastSentLegPhase: TransitLegPhase? = null
    private var lastRemoteLaunchTime: Long = 0L

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun onTransitDataChanged(data: TransitData, settings: AppSettings) {
        val transitBytes = json.encodeToString(TransitData.serializer(), data)
            .toByteArray(Charsets.UTF_8)
        val semanticData = data.copy(timestamp = 0L)

        var immediatePath: String? = null
        var immediatePayload: ByteArray? = null

        synchronized(stateLock) {
            if (
                data.legPhase != TransitLegPhase.RIDING ||
                (data.routeLine != null && !data.routeLine.equals(lastAlertedRouteLine, ignoreCase = true))
            ) {
                lastAlertedStops = -1
                lastAlertedRouteLine = data.routeLine
            }

            if (data.status == NavigationStatus.ARRIVED) {
                lastAlertedStops = -1
                lastAlertedRouteLine = null
                immediatePath = WearablePaths.MSG_NAV_ENDED
                immediatePayload = json.encodeToString(
                    NavigationEndedPayload.serializer(),
                    NavigationEndedPayload(
                        reason = "ARRIVED",
                        destinationStop = data.destinationStop ?: data.currentStop ?: data.nextStop,
                        timestamp = System.currentTimeMillis()
                    )
                ).toByteArray(Charsets.UTF_8)
            } else if (
                data.status == NavigationStatus.NAVIGATING &&
                data.legPhase == TransitLegPhase.RIDING &&
                settings.alertEnabled &&
                settings.alertThreshold > 0 &&
                data.remainingStops in 1..settings.alertThreshold &&
                data.remainingStops != lastAlertedStops
            ) {
                lastAlertedStops = data.remainingStops
                lastAlertedRouteLine = data.routeLine
                val alertType = if (data.remainingStops == 1) AlertType.IMMEDIATE_EXIT else AlertType.APPROACHING
                immediatePath = WearablePaths.MSG_ALERT
                immediatePayload = json.encodeToString(
                    AlertPayload.serializer(),
                    AlertPayload(
                        alertType = alertType,
                        stops = data.remainingStops,
                        message = data.nextStop ?: data.destinationStop
                    )
                ).toByteArray(Charsets.UTF_8)
            } else if (data.status == NavigationStatus.IDLE) {
                lastAlertedStops = -1
                lastAlertedRouteLine = null
            }

            val phaseChanged = lastSentLegPhase != null && data.legPhase != lastSentLegPhase
            lastSentLegPhase = data.legPhase
            val shouldFlushDataImmediately = data.status == NavigationStatus.ARRIVED || phaseChanged

            if (shouldFlushDataImmediately) {
                lastQueuedSemanticData = semanticData
                debounceJob?.cancel()
                debounceJob = null
            } else if (debounceJob?.isActive != true || semanticData != lastQueuedSemanticData) {
                lastQueuedSemanticData = semanticData
                debounceJob?.cancel()
                debounceJob = scope.launch {
                    delay(debounceMs)
                    safePutDataItem(WearablePaths.DATA_TRANSIT, transitBytes)
                }
            }
        }

        val path = immediatePath
        val payload = immediatePayload
        val sendDataNow = debounceJob == null
        if (sendDataNow || (path != null && payload != null)) {
            scope.launch {
                if (sendDataNow) {
                    safePutDataItem(WearablePaths.DATA_TRANSIT, transitBytes)
                }
                if (path != null && payload != null) {
                    safeSendMessage(path, payload)
                }
            }
        }
    }

    fun sendImmediateTransitData(data: TransitData, settings: AppSettings) {
        val transitBytes = json.encodeToString(TransitData.serializer(), data)
            .toByteArray(Charsets.UTF_8)

        var alertPayload: ByteArray? = null

        synchronized(stateLock) {
            debounceJob?.cancel()
            debounceJob = null
            lastQueuedSemanticData = null

            if (
                data.legPhase != TransitLegPhase.RIDING ||
                (data.routeLine != null && !data.routeLine.equals(lastAlertedRouteLine, ignoreCase = true))
            ) {
                lastAlertedStops = -1
                lastAlertedRouteLine = data.routeLine
            }

            if (data.status == NavigationStatus.ARRIVED || data.status == NavigationStatus.IDLE) {
                lastAlertedStops = -1
                lastAlertedRouteLine = null
            } else if (
                data.status == NavigationStatus.NAVIGATING &&
                data.legPhase == TransitLegPhase.RIDING &&
                settings.alertEnabled &&
                settings.alertThreshold > 0 &&
                data.remainingStops in 1..settings.alertThreshold &&
                data.remainingStops != lastAlertedStops
            ) {
                lastAlertedStops = data.remainingStops
                lastAlertedRouteLine = data.routeLine
                val alertType = if (data.remainingStops == 1) AlertType.IMMEDIATE_EXIT else AlertType.APPROACHING
                alertPayload = json.encodeToString(
                    AlertPayload.serializer(),
                    AlertPayload(
                        alertType = alertType,
                        stops = data.remainingStops,
                        message = data.nextStop ?: data.destinationStop
                    )
                ).toByteArray(Charsets.UTF_8)
            }
        }

        scope.launch {
            safePutDataItem(WearablePaths.DATA_TRANSIT, transitBytes)
        }

        val payload = alertPayload
        if (payload != null) {
            scope.launch {
                safeSendMessage(WearablePaths.MSG_ALERT, payload)
            }
        }
    }

    fun sendNavigationEnded(destinationStop: String? = null, reason: String = "ARRIVED") {
        synchronized(stateLock) {
            debounceJob?.cancel()
            debounceJob = null
            lastQueuedSemanticData = null
            lastSentLegPhase = null
            lastAlertedStops = -1
            lastAlertedRouteLine = null
        }
        val payload = json.encodeToString(
            NavigationEndedPayload.serializer(),
            NavigationEndedPayload(
                reason = reason,
                destinationStop = destinationStop,
                timestamp = System.currentTimeMillis()
            )
        ).toByteArray(Charsets.UTF_8)
        scope.launch {
            safeSendMessage(WearablePaths.MSG_NAV_ENDED, payload)
        }
    }

    fun sendStopMonitoring(reason: String = "USER_REQUEST") {
        synchronized(stateLock) {
            debounceJob?.cancel()
            debounceJob = null
            lastQueuedSemanticData = null
            lastAlertedStops = -1
            lastAlertedRouteLine = null
        }
        val payload = json.encodeToString(
            StopMonitoringPayload.serializer(),
            StopMonitoringPayload(reason = reason, timestamp = System.currentTimeMillis())
        ).toByteArray(Charsets.UTF_8)
        scope.launch {
            safeSendMessage(WearablePaths.MSG_STOP_MONITORING, payload)
        }
    }

    fun sendTestAlert(stops: Int = 1, message: String = "Alerta de prueba MapsCOMS") {
        val payload = json.encodeToString(
            AlertPayload.serializer(),
            AlertPayload(
                alertType = AlertType.TEST,
                stops = stops,
                message = message
            )
        ).toByteArray(Charsets.UTF_8)
        scope.launch {
            safeSendMessage(WearablePaths.MSG_TEST_ALERT, payload)
        }
    }

    fun sendRemoteLaunch(force: Boolean = false) {
        val now = System.currentTimeMillis()
        synchronized(stateLock) {
            if (!force && now - lastRemoteLaunchTime < REMOTE_LAUNCH_COOLDOWN_MS) {
                return
            }
            lastRemoteLaunchTime = now
        }
        val payload = json.encodeToString(
            RemoteLaunchPayload.serializer(),
            RemoteLaunchPayload(timestamp = now)
        ).toByteArray(Charsets.UTF_8)
        scope.launch {
            safeSendMessage(WearablePaths.MSG_REMOTE_LAUNCH, payload)
        }
    }

    fun onSettingsChanged(settings: AppSettings) {
        val payload = json.encodeToString(AppSettings.serializer(), settings)
            .toByteArray(Charsets.UTF_8)
        scope.launch {
            safePutDataItem(WearablePaths.DATA_SETTINGS, payload)
        }
    }

    suspend fun getConnectedNodesCount(): Int {
        return try {
            transport.getConnectedNodesCount()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logWarning("Failed to query connected watch nodes", e)
            0
        }
    }

    suspend fun getConnectedNodeNames(): List<String> {
        return try {
            transport.getConnectedNodeNames()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logWarning("Failed to query connected watch node names", e)
            emptyList()
        }
    }

    private suspend fun safePutDataItem(path: String, payload: ByteArray) {
        try {
            transport.putDataItem(path, payload)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logWarning("Failed to put data item for $path", e)
        }
    }

    private suspend fun safeSendMessage(path: String, payload: ByteArray) {
        try {
            transport.sendMessageToAllNodes(path, payload)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logWarning("Failed to send message for $path", e)
        }
    }

    private fun logWarning(message: String, error: Throwable) {
        runCatching { Log.w(TAG, message, error) }
    }

    companion object {
        const val DEFAULT_DEBOUNCE_MS = 2000L
        const val REMOTE_LAUNCH_COOLDOWN_MS = 5000L
        private const val TAG = "MapsCOMS/WearSender"
    }
}
