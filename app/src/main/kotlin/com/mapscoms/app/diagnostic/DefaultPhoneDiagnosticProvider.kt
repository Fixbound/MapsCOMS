package com.mapscoms.app.diagnostic

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.mapscoms.app.R
import com.mapscoms.app.network.WearTransport
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultPhoneDiagnosticProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val transport: WearTransport
) : PhoneDiagnosticProvider {

    override fun isNotificationListenerGranted(): Boolean {
        return try {
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to check enabled notification listener packages", e)
            false
        }
    }

    override fun isNotificationPermissionGranted(): Boolean {
        return try {
            val compatGranted = NotificationManagerCompat.from(context).areNotificationsEnabled()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                compatGranted && ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                compatGranted
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to check post notification permissions", e)
            false
        }
    }

    override fun isBatteryOptimizationIgnored(): Boolean {
        return try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        } catch (e: Exception) {
            Log.w(TAG, "Failed to check battery optimization status", e)
            false
        }
    }

    override suspend fun getConnectedWatchNodes(): List<String> {
        return try {
            transport.getConnectedNodeNames()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to query connected watch node names", e)
            emptyList()
        }
    }

    override suspend fun triggerLocalTestAlert(): Boolean {
        return runCatching {
            ensureDiagnosticChannel()

            val notification = NotificationCompat.Builder(context, CHANNEL_DIAGNOSTIC)
                .setContentTitle(context.getString(R.string.app_name) + " — " + context.getString(R.string.diagnostic_test_alert_title))
                .setContentText(context.getString(R.string.diagnostic_test_alert_body))
                .setSmallIcon(R.drawable.ic_notification)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()

            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
                try {
                    NotificationManagerCompat.from(context).notify(TEST_ALERT_NOTIFICATION_ID, notification)
                } catch (e: SecurityException) {
                    Log.w(TAG, "SecurityException posting test notification", e)
                }
            }

            vibratePhone()
            true
        }.getOrElse { error ->
            Log.w(TAG, "Failed to trigger local test alert", error)
            false
        }
    }

    private fun ensureDiagnosticChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_DIAGNOSTIC,
                context.getString(R.string.diagnostic_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.diagnostic_channel_desc)
            }
            manager?.createNotificationChannel(channel)
        }
    }

    private fun vibratePhone() {
        val pattern = longArrayOf(0, 150, 100, 150)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vibratorManager?.defaultVibrator?.vibrate(
                VibrationEffect.createWaveform(pattern, -1)
            )
        } else {
            @Suppress("DEPRECATION")
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            vibrator?.vibrate(
                VibrationEffect.createWaveform(pattern, -1)
            )
        }
    }

    companion object {
        private const val TAG = "MapsCOMS/Diagnostics"
        const val CHANNEL_DIAGNOSTIC = "mapscoms_diagnostic"
        const val TEST_ALERT_NOTIFICATION_ID = 999
    }
}
