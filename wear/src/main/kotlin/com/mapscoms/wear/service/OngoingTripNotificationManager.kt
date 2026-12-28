package com.mapscoms.wear.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import androidx.wear.tiles.TileService
import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.shared.model.TransitLegPhase
import com.mapscoms.shared.model.TransitLineColors
import com.mapscoms.wear.MainActivity
import com.mapscoms.wear.R
import com.mapscoms.wear.tile.TransitTileService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Publishes an ongoing notification with a Wear OS OngoingActivity status pill
 * (surfaced in Samsung One UI Watch Now Bar) and triggers Wear Tile refreshes.
 */
@Singleton
class OngoingTripNotificationManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun update(data: TransitData?) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (data == null || data.status != NavigationStatus.NAVIGATING) {
            runCatching { manager?.cancel(ONGOING_NOTIFICATION_ID) }
            requestTileRefresh()
            return
        }

        if (manager != null) {
            ensureChannel(manager)
            val touchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                REQUEST_CODE_OPEN_APP,
                touchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val pillText = formatNowBarPillText(data)
            val title = buildContentTitle(data)
            val body = buildContentBody(data)

            val builder = NotificationCompat.Builder(context, ONGOING_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setOngoing(true)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(pendingIntent)

            val ongoingActivity = OngoingActivity.Builder(
                context,
                ONGOING_NOTIFICATION_ID,
                builder
            )
                .setStaticIcon(R.drawable.ic_notification)
                .setTouchIntent(pendingIntent)
                .setStatus(
                    Status.Builder()
                        .addPart(STATUS_PART_TRANSIT, Status.TextPart(pillText))
                        .build()
                )
                .build()

            ongoingActivity.apply(context)
            runCatching {
                manager.notify(ONGOING_NOTIFICATION_ID, builder.build())
            }
        }

        requestTileRefresh()
    }

    fun clear() {
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.cancel(ONGOING_NOTIFICATION_ID)
        }
        requestTileRefresh()
    }

    private fun requestTileRefresh() {
        runCatching {
            TileService.getUpdater(context).requestUpdate(TransitTileService::class.java)
        }
    }

    private fun ensureChannel(manager: NotificationManager) {
        if (manager.getNotificationChannel(ONGOING_CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            ONGOING_CHANNEL_ID,
            context.getString(R.string.wear_ongoing_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.wear_ongoing_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val ONGOING_CHANNEL_ID = "mapscoms_ongoing_trip"
        const val ONGOING_NOTIFICATION_ID = 2002
        private const val REQUEST_CODE_OPEN_APP = 2003
        private const val STATUS_PART_TRANSIT = "transit"

        /**
         * Builds a compact pill label suitable for the Wear OS / One UI Watch Now Bar.
         */
        fun formatNowBarPillText(data: TransitData): String {
            val etaSuffix = data.etaMinutes?.let { " · ${it}m" } ?: ""
            return when (data.legPhase) {
                TransitLegPhase.WALKING -> data.etaMinutes?.let { "A pie ${it}m" } ?: "A pie"
                TransitLegPhase.BOARDING -> data.etaMinutes?.let { "Subí ${it}m" } ?: "Subí"
                TransitLegPhase.TRANSFER -> data.transferEtaMinutes?.let { "Comb ${it}m" } ?: "Combiná"
                TransitLegPhase.RIDING -> {
                    val stopsText = when {
                        data.remainingStops == 1 -> "1 par"
                        data.remainingStops > 1 -> "${data.remainingStops} par"
                        data.remainingStops == 0 -> "Llegando"
                        else -> "Viaje"
                    }
                    "$stopsText$etaSuffix"
                }
            }
        }

        private fun buildContentTitle(data: TransitData): String {
            val line = data.routeLine?.takeIf { it.isNotBlank() }
            return if (line != null) "MapsCOMS · $line" else "MapsCOMS"
        }

        private fun buildContentBody(data: TransitData): String {
            val stop = TransitLineColors.shortenStopName(
                data.nextStop ?: data.destinationStop ?: data.currentStop
            )
            val pill = formatNowBarPillText(data)
            return if (!stop.isNullOrBlank()) "$pill · $stop" else pill
        }
    }
}
