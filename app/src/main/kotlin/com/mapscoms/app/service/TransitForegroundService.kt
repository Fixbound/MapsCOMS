package com.mapscoms.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mapscoms.app.MainActivity
import com.mapscoms.app.R
import com.mapscoms.app.data.SettingsRepository
import com.mapscoms.app.data.TransitDataRepository
import com.mapscoms.app.network.WearDataSender
import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@AndroidEntryPoint
class TransitForegroundService : Service() {

    @Inject
    lateinit var transitDataRepository: TransitDataRepository

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var wearDataSender: WearDataSender

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var idleTimeoutJob: Job? = null
    private var transitDataCollectorJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        observeTransitData()
    }

    private fun observeTransitData() {
        transitDataCollectorJob?.cancel()
        transitDataCollectorJob = serviceScope.launch {
            transitDataRepository.transitData.collect { data ->
                updateOngoingNotification(data)
            }
        }
    }

    private fun updateOngoingNotification(data: TransitData?) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val notification = createNotification(data)
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "MapsCOMS Foreground",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Monitoring transit navigation"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_MONITORING || intent?.action == ACTION_STOP) {
            handleStopMonitoring()
            return START_NOT_STICKY
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "Stopping foreground service: missing BLUETOOTH_CONNECT permission")
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = createNotification(transitDataRepository.transitData.value)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Unable to enter foreground for connectedDevice service", e)
            stopSelf()
            return START_NOT_STICKY
        }

        resetIdleTimer()
        return START_STICKY
    }

    private fun handleStopMonitoring() {
        idleTimeoutJob?.cancel()
        transitDataCollectorJob?.cancel()
        settingsRepository.setServiceEnabled(false)
        transitDataRepository.clear()
        wearDataSender.sendStopMonitoring(reason = "USER_REQUEST")
        val closeIntent = Intent(this, MainActivity::class.java).apply {
            action = MainActivity.ACTION_CLOSE_APP
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
        }
        try {
            startActivity(closeIntent)
        } catch (_: Exception) {
            // Activity might not be visible or restricted by background launch limits.
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun resetIdleTimer() {
        idleTimeoutJob?.cancel()
        idleTimeoutJob = serviceScope.launch {
            delay(IDLE_TIMEOUT_MS)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun createNotification(data: TransitData? = null): Notification {
        val launchIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, TransitForegroundService::class.java).apply {
            action = ACTION_STOP_MONITORING
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title: String
        val text: String
        if (data != null && data.isStalled) {
            val minutes = (data.stalledDurationSeconds / 60L).coerceAtLeast(1)
            title = if (!data.routeLine.isNullOrBlank()) "MapsCOMS — ${data.routeLine}" else "MapsCOMS"
            text = getString(R.string.notification_tunnel_stalled, minutes)
        } else if (data != null && data.status == NavigationStatus.NAVIGATING) {
            title = if (!data.routeLine.isNullOrBlank()) "MapsCOMS — ${data.routeLine}" else "MapsCOMS"
            val stopPart = data.nextStop ?: data.currentStop ?: getString(R.string.notification_monitoring_active)
            val stopsPart = if (data.remainingStops >= 0) " • ${data.remainingStops} paradas" else ""
            val etaPart = data.etaMinutes?.let { " ($it min)" } ?: ""
            text = "$stopPart$stopsPart$etaPart"
        } else {
            title = "MapsCOMS"
            text = getString(R.string.notification_monitoring_active)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(
                R.drawable.ic_notification,
                getString(R.string.action_stop_monitoring),
                stopPendingIntent
            )
            .build()
    }

    override fun onDestroy() {
        idleTimeoutJob?.cancel()
        transitDataCollectorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "MapsCOMS/FGS"
        const val CHANNEL_ID = "mapscoms_foreground"
        const val NOTIFICATION_ID = 1
        const val IDLE_TIMEOUT_MS = 30L * 60L * 1000L
        const val ACTION_STOP = "com.mapscoms.app.action.STOP_FOREGROUND_SERVICE"
        const val ACTION_STOP_MONITORING = "com.mapscoms.app.action.STOP_MONITORING"
    }
}
