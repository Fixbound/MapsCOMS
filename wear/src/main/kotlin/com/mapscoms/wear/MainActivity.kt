package com.mapscoms.wear

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.PowerManager
import android.text.format.DateFormat
import android.util.Log
import android.view.WindowManager
import java.util.Date
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.lifecycleScope
import androidx.wear.ambient.AmbientLifecycleObserver
import androidx.wear.compose.material.MaterialTheme
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.mapscoms.shared.model.AppSettings
import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.shared.model.TransitLegPhase
import com.mapscoms.shared.protocol.NavigationEndedPayload
import com.mapscoms.shared.protocol.WearablePaths
import com.mapscoms.wear.data.TransitDataRepository
import com.mapscoms.wear.haptics.VibrationAlertManager
import com.mapscoms.wear.service.OngoingTripNotificationManager
import com.mapscoms.wear.ui.NavigationContent
import com.mapscoms.wear.ui.NavigationScreen
import com.mapscoms.wear.ui.NavigationUiState
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

@AndroidEntryPoint
class MainActivity :
    ComponentActivity(),
    DataClient.OnDataChangedListener,
    MessageClient.OnMessageReceivedListener {

    @Inject
    lateinit var transitDataRepository: TransitDataRepository

    @Inject
    lateinit var vibrationAlertManager: VibrationAlertManager

    @Inject
    lateinit var ongoingTripNotificationManager: OngoingTripNotificationManager

    private val json = Json { ignoreUnknownKeys = true }
    private var autoBackgroundJob: Job? = null
    private var isAmbientState by mutableStateOf(false)
    private var ambientTimeText by mutableStateOf("")
    private var ambientBurnInTick by mutableStateOf(0)

    private fun refreshAmbientClock() {
        ambientTimeText = DateFormat.getTimeFormat(this).format(Date())
    }

    private fun closeAppCompletely() {
        autoBackgroundJob?.cancel()
        transitDataRepository.clear()
        vibrationAlertManager.reset()
        ongoingTripNotificationManager.clear()
        finishAndRemoveTask()
    }

    private val ambientCallback = object : AmbientLifecycleObserver.AmbientLifecycleCallback {
        override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
            refreshAmbientClock()
            isAmbientState = true
        }

        override fun onExitAmbient() {
            isAmbientState = false
        }

        override fun onUpdateAmbient() {
            refreshAmbientClock()
            ambientBurnInTick = (ambientBurnInTick + 1) % 4
        }
    }

    private val ambientObserver by lazy {
        AmbientLifecycleObserver(this, ambientCallback)
    }

    private val screenOnReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_ON) {
                isAmbientState = false
            }
        }
    }

    private val closeAppReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_CLOSE_WATCH_APP) {
                closeAppCompletely()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.action == ACTION_CLOSE_WATCH_APP) {
            closeAppCompletely()
            return
        }
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        lifecycle.addObserver(ambientObserver)
        registerReceiver(screenOnReceiver, IntentFilter(Intent.ACTION_SCREEN_ON))
        registerReceiver(
            closeAppReceiver,
            IntentFilter(ACTION_CLOSE_WATCH_APP),
            Context.RECEIVER_NOT_EXPORTED
        )
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_CODE_NOTIFICATIONS)
        }
        handleAlertIntent(intent)
        refreshAmbientClock()
        setContent {
            NavigationScreen(
                isAmbient = isAmbientState,
                ambientTimeText = ambientTimeText,
                ambientBurnInTick = ambientBurnInTick,
                onCloseApp = ::closeAppCompletely
            )
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenOnReceiver) }
        runCatching { unregisterReceiver(closeAppReceiver) }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == ACTION_CLOSE_WATCH_APP) {
            closeAppCompletely()
            return
        }
        handleAlertIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        isInForeground = true
        val dataClient = Wearable.getDataClient(this)
        val messageClient = Wearable.getMessageClient(this)
        dataClient.addListener(this)
        messageClient.addListener(this)
        dataClient.dataItems.addOnSuccessListener { buffer ->
            try {
                for (item in buffer) {
                    applyDataItem(item, triggerHaptics = false)
                }
            } finally {
                buffer.release()
            }
        }
    }

    override fun onPause() {
        isInForeground = false
        Wearable.getDataClient(this).removeListener(this)
        Wearable.getMessageClient(this).removeListener(this)
        super.onPause()
    }

    private fun handleAlertIntent(alertIntent: Intent?) {
        if (alertIntent?.getBooleanExtra(EXTRA_WAKE_ALERT, false) != true) return

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        runCatching {
            val pm = getSystemService(PowerManager::class.java)
            @Suppress("DEPRECATION")
            val wl = pm?.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "MapsCOMS:AlertScreenWake"
            )
            wl?.acquire(AUTO_BACKGROUND_DELAY_MS)
        }

        val shouldReturnToBackground = alertIntent.getBooleanExtra(EXTRA_AUTO_BACKGROUND, false)
        autoBackgroundJob?.cancel()
        autoBackgroundJob = lifecycleScope.launch {
            delay(AUTO_BACKGROUND_DELAY_MS)
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (shouldReturnToBackground) {
                moveTaskToBack(true)
            }
        }
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        for (event in dataEvents) {
            if (event.type == DataEvent.TYPE_CHANGED) {
                applyDataItem(event.dataItem, triggerHaptics = false)
            }
        }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        val payload = messageEvent.data
        Log.d(TAG, "Foreground onMessageReceived path=${messageEvent.path} bytes=${payload.size}")
        when (messageEvent.path) {
            WearablePaths.DATA_TRANSIT,
            "/transit/state" -> applyTransitPayload(payload, triggerHaptics = false)

            WearablePaths.DATA_SETTINGS -> applySettingsPayload(payload)

            WearablePaths.MSG_STOP_MONITORING -> {
                closeAppCompletely()
            }

            WearablePaths.MSG_NAV_ENDED,
            "/transit/nav_ended" -> {
                val endedPayload = runCatching {
                    json.decodeFromString(NavigationEndedPayload.serializer(), payload.decodeToString())
                }.getOrNull()
                if (endedPayload?.reason != "ARRIVED") {
                    transitDataRepository.clear()
                    vibrationAlertManager.reset()
                    ongoingTripNotificationManager.clear()
                }
            }
        }
    }

    private fun applyDataItem(item: DataItem, triggerHaptics: Boolean) {
        val path = item.uri.path ?: return
        val payload = item.data ?: return
        Log.d(TAG, "Foreground dataItem path=$path bytes=${payload.size}")
        when (path) {
            WearablePaths.DATA_TRANSIT,
            "/transit/state" -> applyTransitPayload(payload, triggerHaptics)

            WearablePaths.DATA_SETTINGS -> applySettingsPayload(payload)
        }
    }

    private fun applyTransitPayload(payload: ByteArray, triggerHaptics: Boolean) {
        val data = runCatching {
            json.decodeFromString(TransitData.serializer(), payload.decodeToString())
        }.getOrNull() ?: return
        transitDataRepository.update(data)
        ongoingTripNotificationManager.update(data)
        if (!triggerHaptics) return
        val currentSettings = transitDataRepository.settings.value
        if (data.status == NavigationStatus.ARRIVED) {
            vibrationAlertManager.triggerArrivalAlert(currentSettings)
        } else if (data.legPhase != TransitLegPhase.RIDING) {
            vibrationAlertManager.reset()
        } else if (
            data.isAlightWarning ||
            (data.remainingStops in 1..currentSettings.alertThreshold)
        ) {
            vibrationAlertManager.triggerAlert(data.remainingStops, currentSettings)
        }
    }

    private fun applySettingsPayload(payload: ByteArray) {
        val settings = runCatching {
            json.decodeFromString(AppSettings.serializer(), payload.decodeToString())
        }.getOrNull() ?: return
        transitDataRepository.updateSettings(settings)
    }

    companion object {
        private const val TAG = "MapsCOMS/WearUI"
        private const val REQUEST_CODE_NOTIFICATIONS = 1001
        const val ACTION_CLOSE_WATCH_APP = "com.mapscoms.wear.action.CLOSE_APP"
        const val EXTRA_WAKE_ALERT = "extra_wake_alert"
        const val EXTRA_AUTO_BACKGROUND = "extra_auto_background"
        const val AUTO_BACKGROUND_DELAY_MS = 8_000L

        @Volatile
        var isInForeground: Boolean = false
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
fun MainActivityPreview() {
    MaterialTheme {
        NavigationContent(
            state = NavigationUiState.Idle,
            onDismiss = {}
        )
    }
}
