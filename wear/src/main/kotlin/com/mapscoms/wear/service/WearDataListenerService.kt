package com.mapscoms.wear.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.mapscoms.shared.model.AlertPresentationMode
import com.mapscoms.shared.model.AppSettings
import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.shared.model.TransitLegPhase
import com.mapscoms.shared.model.TransitLineColors
import com.mapscoms.shared.protocol.NavigationEndedPayload
import com.mapscoms.shared.protocol.WearablePaths
import com.mapscoms.wear.MainActivity
import com.mapscoms.wear.R
import com.mapscoms.wear.data.TransitDataRepository
import com.mapscoms.wear.haptics.VibrationAlertManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Receives transit updates, settings, and immediate alert/navigation-ended messages from the phone.
 */
@AndroidEntryPoint
class WearDataListenerService : WearableListenerService() {

    @Inject
    lateinit var transitDataRepository: TransitDataRepository

    @Inject
    lateinit var vibrationAlertManager: VibrationAlertManager

    @Inject
    lateinit var ongoingTripNotificationManager: OngoingTripNotificationManager

    private val json = Json { ignoreUnknownKeys = true }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        for (event in dataEvents) {
            if (event.type != DataEvent.TYPE_CHANGED) continue
            val dataItem: DataItem = event.dataItem
            val path = dataItem.uri.path ?: continue
            val payload = dataItem.data ?: continue
            Log.d(TAG, "onDataChanged path=$path bytes=${payload.size}")

            when (path) {
                WearablePaths.DATA_TRANSIT,
                PATH_TRANSIT_DATA_LEGACY,
                PATH_TRANSIT_STATE_LEGACY -> handleTransitData(payload)

                WearablePaths.DATA_SETTINGS -> handleSettings(payload)
            }
        }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        Log.d(TAG, "onMessageReceived path=${messageEvent.path} bytes=${messageEvent.data.size}")
        when (messageEvent.path) {
            WearablePaths.DATA_TRANSIT,
            PATH_TRANSIT_DATA_LEGACY,
            PATH_TRANSIT_STATE_LEGACY -> handleTransitData(messageEvent.data)

            WearablePaths.DATA_SETTINGS -> handleSettings(messageEvent.data)

            WearablePaths.MSG_ALERT -> {
                val stops = parseStopsFromAlertPayload(messageEvent.data)
                    ?: transitDataRepository.transitData.value?.remainingStops?.takeIf { it > 0 }
                    ?: DEFAULT_FALLBACK_STOPS
                if (vibrationAlertManager.triggerAlert(stops, transitDataRepository.settings.value)) {
                    presentAlertOnWatch(stops, isArrival = false)
                }
            }

            WearablePaths.MSG_REMOTE_LAUNCH,
            PATH_REMOTE_LAUNCH_ALT -> {
                val powerManager = getSystemService(PowerManager::class.java)
                runCatching {
                    @Suppress("DEPRECATION")
                    val wakeLock = powerManager?.newWakeLock(
                        PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                        "MapsCOMS:RemoteLaunchWake"
                    )
                    wakeLock?.acquire(MainActivity.AUTO_BACKGROUND_DELAY_MS)
                }
                val launchIntent = Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                startActivity(launchIntent)
            }

            WearablePaths.MSG_STOP_MONITORING -> {
                transitDataRepository.clear()
                vibrationAlertManager.reset()
                ongoingTripNotificationManager.clear()
                runCatching {
                    getSystemService(NotificationManager::class.java)?.cancel(ALERT_NOTIFICATION_ID)
                }
                sendBroadcast(
                    Intent(MainActivity.ACTION_CLOSE_WATCH_APP).apply {
                        setPackage(packageName)
                    }
                )
            }

            WearablePaths.MSG_TEST_ALERT -> {
                if (vibrationAlertManager.triggerTestAlert(transitDataRepository.settings.value)) {
                    presentAlertOnWatch(stops = 1, isArrival = false)
                }
            }

            WearablePaths.MSG_NAV_ENDED,
            PATH_NAV_ENDED_LEGACY -> {
                val payload = runCatching {
                    json.decodeFromString(
                        NavigationEndedPayload.serializer(),
                        messageEvent.data.decodeToString()
                    )
                }.getOrNull()

                if (payload?.reason == "ARRIVED") {
                    val current = transitDataRepository.transitData.value
                    val dest = payload.destinationStop ?: current?.destinationStop ?: current?.currentStop ?: current?.nextStop ?: "Destino"
                    val arrivedData = (current ?: TransitData()).copy(
                        status = NavigationStatus.ARRIVED,
                        destinationStop = dest,
                        remainingStops = 0,
                        etaMinutes = 0
                    )
                    transitDataRepository.update(arrivedData)
                    ongoingTripNotificationManager.update(arrivedData)
                    val currentSettings = transitDataRepository.settings.value
                    if (vibrationAlertManager.triggerArrivalAlert(currentSettings)) {
                        presentAlertOnWatch(0, isArrival = true)
                    } else if (currentSettings.alertEnabled) {
                        postOrUpdateAlertNotification(0, isArrival = true, settings = currentSettings)
                    }
                } else {
                    transitDataRepository.clear()
                    vibrationAlertManager.reset()
                    ongoingTripNotificationManager.clear()
                    runCatching {
                        getSystemService(NotificationManager::class.java)?.cancel(ALERT_NOTIFICATION_ID)
                    }
                }
            }
        }
    }

    private fun handleTransitData(payload: ByteArray) {
        val data = runCatching {
            json.decodeFromString(TransitData.serializer(), payload.decodeToString())
        }.onFailure { error ->
            Log.w(TAG, "Failed to decode TransitData payload: ${error::class.simpleName}")
        }.getOrNull() ?: return

        transitDataRepository.update(data)
        ongoingTripNotificationManager.update(data)
        val currentSettings = transitDataRepository.settings.value

        if (data.status == NavigationStatus.ARRIVED) {
            if (vibrationAlertManager.triggerArrivalAlert(currentSettings)) {
                presentAlertOnWatch(0, isArrival = true)
            }
        } else if (data.legPhase != TransitLegPhase.RIDING) {
            vibrationAlertManager.reset()
        } else if (
            data.isAlightWarning ||
            (data.remainingStops in 1..currentSettings.alertThreshold)
        ) {
            val triggered = vibrationAlertManager.triggerAlert(data.remainingStops, currentSettings)
            if (triggered) {
                presentAlertOnWatch(data.remainingStops, isArrival = false)
            } else if (currentSettings.alertEnabled && currentSettings.alertThreshold > 0) {
                postOrUpdateAlertNotification(data.remainingStops, isArrival = false, settings = currentSettings)
            }
        }
    }

    private fun presentAlertOnWatch(stops: Int, isArrival: Boolean) {
        val settings = transitDataRepository.settings.value
        if (!settings.alertEnabled) return

        postOrUpdateAlertNotification(stops, isArrival, settings)

        val powerManager = getSystemService(PowerManager::class.java)
        runCatching {
            @Suppress("DEPRECATION")
            val wakeLock = powerManager?.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "MapsCOMS:WearServiceWake"
            )
            wakeLock?.acquire(MainActivity.AUTO_BACKGROUND_DELAY_MS)
        }

        val isScreenOff = powerManager?.isInteractive == false
        if (settings.alertPresentationMode != AlertPresentationMode.NOTIFICATION_ONLY &&
            (!MainActivity.isInForeground || isScreenOff)
        ) {
            val activityIntent = buildAlertActivityIntent(settings)
            runCatching {
                startActivity(activityIntent)
            }.onFailure { error ->
                Log.w(TAG, "Unable to bring MainActivity to foreground: ${error::class.simpleName}")
            }
        }
    }

    private fun buildAlertActivityIntent(settings: AppSettings): Intent {
        val shouldAutoBackground = !MainActivity.isInForeground &&
            settings.alertPresentationMode == AlertPresentationMode.FOREGROUND_TEMP
        return Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_WAKE_ALERT, true)
            putExtra(MainActivity.EXTRA_AUTO_BACKGROUND, shouldAutoBackground)
        }
    }

    private fun postOrUpdateAlertNotification(stops: Int, isArrival: Boolean, settings: AppSettings) {
        val data = transitDataRepository.transitData.value
        val rawDest = data?.currentStop ?: data?.destinationStop ?: getString(R.string.wear_destination_fallback)
        val shortenedDest = TransitLineColors.shortenStopName(rawDest) ?: rawDest
        val rawNext = data?.nextStop ?: data?.destinationStop ?: ""
        val shortenedNext = TransitLineColors.shortenStopName(rawNext) ?: rawNext
        val title = when {
            isArrival -> getString(R.string.wear_alert_arrived_title, shortenedDest)
            stops == 1 -> getString(R.string.wear_alert_next_stop_title, shortenedNext)
            else -> getString(R.string.wear_alert_n_stops_title, stops)
        }
        val linePrefix = data?.routeLine?.takeIf { it.isNotBlank() }?.let { "[$it] " }.orEmpty()
        val rawCurrent = data?.currentStop ?: "—"
        val shortenedCurrent = if (rawCurrent != "—") TransitLineColors.shortenStopName(rawCurrent) ?: rawCurrent else rawCurrent
        val body = "${linePrefix}${getString(R.string.wear_alert_current_prefix, shortenedCurrent)}"
        val activityIntent = buildAlertActivityIntent(settings)

        runCatching {
            val nm = getSystemService(NotificationManager::class.java)
                ?: error("NotificationManager unavailable")
            nm.deleteNotificationChannel(LEGACY_ALERT_CHANNEL_ID)
            val channel = NotificationChannel(
                ALERT_CHANNEL_ID,
                getString(R.string.wear_alert_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.wear_alert_channel_desc)
                enableVibration(true)
                vibrationPattern = longArrayOf(0L, 200L, 100L, 200L)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)

            val pendingIntent = PendingIntent.getActivity(
                this,
                ALERT_NOTIFICATION_ID,
                activityIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val builder = Notification.Builder(this, ALERT_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(
                    Notification.BigTextStyle()
                        .bigText(body)
                        .setBigContentTitle(title)
                )
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOnlyAlertOnce(false)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)

            if (settings.alertPresentationMode == AlertPresentationMode.FOREGROUND_TEMP) {
                builder.setTimeoutAfter(MainActivity.AUTO_BACKGROUND_DELAY_MS)
            }
            if (settings.alertPresentationMode != AlertPresentationMode.NOTIFICATION_ONLY) {
                builder.setFullScreenIntent(pendingIntent, true)
            }

            nm.notify(ALERT_NOTIFICATION_ID, builder.build())
            Log.d(
                TAG,
                "Posted alert notification id=$ALERT_NOTIFICATION_ID stops=$stops mode=${settings.alertPresentationMode}"
            )
        }.onFailure { error ->
            Log.e(TAG, "Failed to post alert notification", error)
        }
    }

    private fun handleSettings(payload: ByteArray) {
        val settings = runCatching {
            json.decodeFromString(AppSettings.serializer(), payload.decodeToString())
        }.onFailure { error ->
            Log.w(TAG, "Failed to decode AppSettings payload: ${error::class.simpleName}")
        }.getOrNull() ?: return

        transitDataRepository.updateSettings(settings)
    }

    private fun parseStopsFromAlertPayload(payload: ByteArray): Int? {
        if (payload.isEmpty()) return null
        return runCatching {
            val element = json.parseToJsonElement(payload.decodeToString())
            element.jsonObject["stops"]?.jsonPrimitive?.intOrNull
        }.getOrNull()
    }

    companion object {
        private const val TAG = "MapsCOMS/WearDL"
        private const val PATH_TRANSIT_DATA_LEGACY = "/transit/data"
        private const val PATH_TRANSIT_STATE_LEGACY = "/transit/state"
        private const val PATH_NAV_ENDED_LEGACY = "/transit/nav_ended"
        private const val PATH_REMOTE_LAUNCH_ALT = "/transit/remote_launch"
        private const val DEFAULT_FALLBACK_STOPS = 1
        private const val ALERT_CHANNEL_ID = "mapscoms_watch_alerts_v2"
        private const val LEGACY_ALERT_CHANNEL_ID = "mapscoms_watch_alerts"
        private const val ALERT_NOTIFICATION_ID = 7001
    }
}
