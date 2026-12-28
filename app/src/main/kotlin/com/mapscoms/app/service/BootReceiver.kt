package com.mapscoms.app.service

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                Log.w(TAG, "Skipping foreground service start on boot: missing BLUETOOTH_CONNECT")
                return
            }
            Log.d(TAG, "Boot completed - starting foreground service")
            try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, TransitForegroundService::class.java)
                )
            } catch (e: Exception) {
                Log.w(TAG, "Unable to start foreground service after boot", e)
            }
        }
    }

    companion object {
        private const val TAG = "MapsCOMS/Boot"
    }
}
