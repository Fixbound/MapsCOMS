package com.mapscoms.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.mapscoms.app.data.SettingsRepository
import com.mapscoms.app.network.WearDataSender
import com.mapscoms.app.service.TransitForegroundService
import com.mapscoms.app.ui.MainScreen
import com.mapscoms.app.ui.theme.MapsCOMSTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var wearDataSender: WearDataSender

    private var isNotificationAccessGranted by mutableStateOf(false)
    private var resumeTick by mutableIntStateOf(0)
    private var simulateTripTick by mutableIntStateOf(0)

    private val runtimePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        if (isNotificationAccessGranted &&
            settingsRepository.serviceEnabled.value &&
            hasBluetoothConnectPermission()
        ) {
            startTransitForegroundServiceSafely()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.action == ACTION_CLOSE_APP) {
            finishAndRemoveTask()
            return
        }
        if (intent?.action == ACTION_SIMULATE_TRIP) {
            simulateTripTick += 1
        }
        requestRuntimePermissionsIfNeeded()
        setContent {
            MapsCOMSTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainScreen(
                        isNotificationAccessGranted = isNotificationAccessGranted,
                        resumeTick = resumeTick,
                        simulateTripTick = simulateTripTick,
                        onToggleService = ::handleServiceToggle,
                        onOpenNotificationSettings = ::openNotificationListenerSettings,
                        onOpenAppNotificationSettings = ::openAppNotificationSettings,
                        onOpenBatterySettings = ::openBatteryOptimizationSettings,
                        onShareCapture = ::shareNotificationDump
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == ACTION_CLOSE_APP) {
            finishAndRemoveTask()
            return
        }
        if (intent.action == ACTION_SIMULATE_TRIP) {
            simulateTripTick += 1
        }
    }

    override fun onResume() {
        super.onResume()
        val granted = NotificationManagerCompat
            .getEnabledListenerPackages(this)
            .contains(packageName)
        isNotificationAccessGranted = granted
        resumeTick += 1

        if (granted && settingsRepository.serviceEnabled.value) {
            wearDataSender.sendRemoteLaunch(force = false)
            if (hasBluetoothConnectPermission()) {
                startTransitForegroundServiceSafely()
            } else {
                requestRuntimePermissionsIfNeeded()
            }
        }
    }

    private fun handleServiceToggle(enabled: Boolean) {
        val serviceIntent = Intent(this, TransitForegroundService::class.java)
        if (enabled) {
            if (hasBluetoothConnectPermission()) {
                startTransitForegroundServiceSafely()
            } else {
                requestRuntimePermissionsIfNeeded()
            }
        } else {
            stopService(serviceIntent)
        }
    }

    private fun startTransitForegroundServiceSafely() {
        if (!hasBluetoothConnectPermission()) {
            requestRuntimePermissionsIfNeeded()
            return
        }
        try {
            ContextCompat.startForegroundService(
                this,
                Intent(this, TransitForegroundService::class.java)
            )
        } catch (_: Exception) {
            // Ignored if background FGS restriction applies; NLSS will re-ping on next event.
        }
    }

    private fun openNotificationListenerSettings() {
        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    private fun openAppNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        }
        startActivity(intent)
    }

    private fun openBatteryOptimizationSettings() {
        val intent = try {
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        } catch (_: Exception) {
            Intent(Settings.ACTION_SETTINGS)
        }
        startActivity(intent)
    }

    private fun shareNotificationDump(dump: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, dump)
        }
        startActivity(Intent.createChooser(sendIntent, getString(R.string.capture_share_button)))
    }

    private fun hasBluetoothConnectPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED

    private fun requestRuntimePermissionsIfNeeded() {
        val toRequest = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            toRequest.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (!hasBluetoothConnectPermission()) {
            toRequest.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (toRequest.isNotEmpty()) {
            runtimePermissionLauncher.launch(toRequest.toTypedArray())
        }
    }

    companion object {
        const val ACTION_SIMULATE_TRIP = "com.mapscoms.app.action.SIMULATE_TRIP"
        const val ACTION_CLOSE_APP = "com.mapscoms.app.action.CLOSE_APP"
    }
}
