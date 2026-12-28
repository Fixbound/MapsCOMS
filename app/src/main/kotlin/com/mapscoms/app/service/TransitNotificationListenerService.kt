package com.mapscoms.app.service

import android.Manifest
import android.app.Notification
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.util.Log
import androidx.core.content.ContextCompat
import com.mapscoms.app.data.NotificationCaptureRepository
import com.mapscoms.app.data.SettingsRepository
import com.mapscoms.app.data.TransitDataRepository
import com.mapscoms.app.network.WearDataSender
import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitLegPhase
import com.mapscoms.shared.model.TransitLineColors
import com.mapscoms.shared.parser.parse
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlin.text.Regex

@AndroidEntryPoint
class TransitNotificationListenerService : NotificationListenerService() {

    @Inject
    lateinit var transitDataRepository: TransitDataRepository

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var wearDataSender: WearDataSender

    @Inject
    lateinit var notificationCaptureRepository: NotificationCaptureRepository

    companion object {
        private const val TAG = "MapsCOMS/NLSS"
        private const val CAPTURE_TAG = "MapsCOMS-Capture"
        private const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"

        // Even when true, full notification text is only logged on debuggable builds.
        private const val CAPTURE_FULL_TEXT = true

        private val whitespacePattern = Regex("\\s+")

        private val captureExtraKeys = listOf(
            Notification.EXTRA_TITLE,
            Notification.EXTRA_TITLE_BIG,
            Notification.EXTRA_TEXT,
            Notification.EXTRA_BIG_TEXT,
            Notification.EXTRA_TEXT_LINES,
            Notification.EXTRA_SUMMARY_TEXT,
            Notification.EXTRA_SUB_TEXT,
            Notification.EXTRA_INFO_TEXT,
        )
    }

    override fun onListenerConnected() {
        Log.d(TAG, "NLSS connected")
    }

    override fun onListenerDisconnected() {
        Log.d(TAG, "NLSS disconnected")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        Log.d(TAG, "Notification posted: ${sbn.packageName}")
        if (sbn.packageName != GOOGLE_MAPS_PACKAGE) return

        capture(sbn)

        if (!settingsRepository.serviceEnabled.value) return
        if (transitDataRepository.isSimulating.value) return

        val extras = sbn.notification.extras
        val titleText = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val bodyText = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val rawText = listOfNotNull(titleText, bodyText)
            .filter { it.isNotBlank() }
            .joinToString("\n")
            .ifEmpty { null }
        val explicitBigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val bigText = if (!explicitBigText.isNullOrBlank()) {
            explicitBigText
        } else {
            listOfNotNull(
                extras?.getCharSequence("android.ongoingActivityNoti.primaryInfo")?.toString(),
                extras?.getCharSequence("android.ongoingActivityNoti.secondaryInfo")?.toString()
            )
                .filter { it.isNotBlank() }
                .joinToString("\n")
                .ifEmpty { null }
        }

        val currentSettings = settingsRepository.settings.value
        val baseParsed = parse(rawText, bigText)
        val extractedNotiColor = extractNotificationColorArgb(sbn.notification, baseParsed.routeLine)
        val resolvedFromBadgeOrPalette = TransitLineColors.resolveRouteColorArgb(
            baseParsed.routeLine,
            extractedNotiColor,
        )
        val routeColorArgb = if (
            extractedNotiColor == null &&
            resolvedFromBadgeOrPalette == TransitLineColors.DEFAULT_TRANSIT_COLOR_ARGB
        ) {
            val accentColor = sbn.notification.color
            if (accentColor != Notification.COLOR_DEFAULT && accentColor != 0) {
                TransitLineColors.resolveRouteColorArgb(
                    baseParsed.routeLine,
                    accentColor or 0xFF000000.toInt(),
                )
            } else {
                resolvedFromBadgeOrPalette
            }
        } else {
            resolvedFromBadgeOrPalette
        }
        val isAlightWarning = baseParsed.status == NavigationStatus.NAVIGATING &&
            baseParsed.legPhase == TransitLegPhase.RIDING &&
            currentSettings.alertEnabled &&
            currentSettings.alertThreshold > 0 &&
            baseParsed.remainingStops in 1..currentSettings.alertThreshold

        val enriched = transitDataRepository.enrichWithTimeline(
            baseParsed.copy(
                timestamp = sbn.postTime,
                isAlightWarning = isAlightWarning,
                routeColorArgb = routeColorArgb
            )
        )

        if (!transitDataRepository.hasSemanticChange(enriched)) return

        val previousStatus = transitDataRepository.transitData.value?.status
        transitDataRepository.update(enriched)
        wearDataSender.onTransitDataChanged(enriched, currentSettings)
        if (previousStatus != NavigationStatus.NAVIGATING && enriched.status == NavigationStatus.NAVIGATING) {
            wearDataSender.sendRemoteLaunch(force = false)
        }
        pingForegroundService()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        Log.d(TAG, "Notification removed: ${sbn.packageName}")
        if (sbn.packageName != GOOGLE_MAPS_PACKAGE) return
        if (transitDataRepository.isSimulating.value) return

        val previous = transitDataRepository.transitData.value
        if (previous?.status == NavigationStatus.NAVIGATING) {
            val destination = previous.destinationStop ?: previous.nextStop ?: previous.currentStop
            val arrivedData = previous.copy(
                currentStop = destination,
                destinationStop = destination,
                remainingStops = 0,
                etaMinutes = 0,
                status = NavigationStatus.ARRIVED,
                isAlightWarning = false,
                isStalled = false,
                stalledDurationSeconds = 0L,
                timestamp = System.currentTimeMillis()
            )
            transitDataRepository.update(arrivedData)
            wearDataSender.sendNavigationEnded(destinationStop = destination, reason = "ARRIVED")
            transitDataRepository.clear()
        } else {
            transitDataRepository.clear()
        }
    }

    private fun pingForegroundService() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "Skipping foreground service start: missing BLUETOOTH_CONNECT permission")
            return
        }
        try {
            ContextCompat.startForegroundService(
                this,
                Intent(this, TransitForegroundService::class.java)
            )
        } catch (e: Exception) {
            Log.w(TAG, "Unable to start foreground service from NLSS", e)
        }
    }

    private fun isDebuggableBuild(): Boolean {
        val flags = applicationInfo?.flags ?: 0
        return (flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }

    private fun capture(sbn: StatusBarNotification) {
        val notification = sbn.notification
        val rawFields = LinkedHashMap<String, String>()

        notification.tickerText?.let { rawFields["tickerText"] = it.toString() }
        notification.category?.let { rawFields["category"] = it }
        notification.channelId?.let { rawFields["channelId"] = it }
        notification.group?.let { rawFields["group"] = it }

        val extras = notification.extras
        if (extras != null) {
            for (key in extras.keySet()) {
                @Suppress("DEPRECATION")
                val value = extras.get(key)
                if (value is Array<*> && value.isArrayOf<CharSequence>()) {
                    rawFields[key] = value.joinToString(" | ") { it.toString() }
                } else if (value != null) {
                    rawFields[key] = value.toString()
                }
            }
        }

        notificationCaptureRepository.recordCapture(
            packageName = sbn.packageName,
            channelId = notification.channelId,
            category = notification.category,
            postTime = sbn.postTime,
            rawFields = rawFields,
            currentTransitData = transitDataRepository.transitData.value
        )

        val fields = textFields(notification)
        if (fields.isEmpty()) {
            Log.d(
                CAPTURE_TAG,
                "capture package=${sbn.packageName} postTime=${sbn.postTime} " +
                    "category=${notification.category} textFields=none",
            )
            return
        }

        val lengths = fields.joinToString(" ") { (name, value) -> "$name=${value.length}" }
        Log.d(
            CAPTURE_TAG,
            "capture package=${sbn.packageName} postTime=${sbn.postTime} lengths=$lengths",
        )

        if (isDebuggableBuild() && CAPTURE_FULL_TEXT) {
            for ((name, value) in fields) {
                Log.d(CAPTURE_TAG, "$name=${oneLine(value)}")
            }
        }
    }

    private fun textFields(notification: Notification): List<Pair<String, String>> {
        val candidates = listOf(
            "tickerText" to notification.tickerText?.toString(),
            "category" to notification.category,
            "channelId" to notification.channelId,
            "group" to notification.group,
        ) + extrasFields(notification)
        return candidates
            .map { (name, value) -> name to (value ?: "") }
            .filter { (_, value) -> value.isNotEmpty() }
    }

    private fun extrasFields(notification: Notification): List<Pair<String, String?>> {
        val extras = notification.extras ?: Bundle()
        return captureExtraKeys.map { key ->
            val value = if (key == Notification.EXTRA_TEXT_LINES) {
                extras.getCharSequenceArray(key)
                    ?.joinToString(" | ") { it.toString() }
            } else {
                extras.getCharSequence(key)?.toString()
            }
            key to value
        }
    }

    private fun oneLine(text: String): String = whitespacePattern.replace(text, " ")

    private fun extractNotificationColorArgb(notification: Notification, routeLine: String?): Int? {
        val extras = notification.extras
        if (extras != null) {
            extractSpannedBadgeColor(extras, routeLine)?.let { return it }

            val iconKeys = listOf(
                "android.ongoingActivityNoti.secondIcon",
                "android.ongoingActivityNoti.nowbarIcon",
            )
            for (key in iconKeys) {
                val icon = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    extras.getParcelable(key, Icon::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    extras.getParcelable(key)
                }
                val sampled = icon?.let { sampleDominantIconColor(it) }
                if (sampled != null) return sampled
            }
        }

        val largeIcon = notification.getLargeIcon()
        val sampledLargeIcon = largeIcon?.let { sampleDominantIconColor(it) }
        if (sampledLargeIcon != null) return sampledLargeIcon

        return null
    }

    private fun extractSpannedBadgeColor(extras: Bundle, routeLine: String?): Int? {
        val textKeys = listOf(
            Notification.EXTRA_TEXT,
            Notification.EXTRA_BIG_TEXT,
            Notification.EXTRA_TITLE,
            Notification.EXTRA_SUB_TEXT,
            "android.title.big",
            "android.ongoingActivityNoti.primaryInfo",
            "android.ongoingActivityNoti.secondaryInfo",
        )
        val normalizedTarget = routeLine
            ?.let { TransitLineColors.normalizeRouteLine(it) }
            ?.takeIf { it.isNotBlank() }

        for (key in textKeys) {
            val spanned = extras.getCharSequence(key) as? Spanned ?: continue
            val plain = spanned.toString()
            if (plain.isEmpty()) continue

            val candidateRanges = findRouteBadgeRanges(plain, routeLine, normalizedTarget)
            for (range in candidateRanges) {
                spanned.getSpans(range.first, range.last, BackgroundColorSpan::class.java)
                    .firstOrNull { isUsefulBadgeColor(it.backgroundColor) }
                    ?.let { return it.backgroundColor or 0xFF000000.toInt() }
            }

            spanned.getSpans(0, spanned.length, BackgroundColorSpan::class.java)
                .firstOrNull { isUsefulBadgeColor(it.backgroundColor) }
                ?.let { return it.backgroundColor or 0xFF000000.toInt() }

            for (range in candidateRanges) {
                spanned.getSpans(range.first, range.last, ForegroundColorSpan::class.java)
                    .firstOrNull { isUsefulBadgeColor(it.foregroundColor) }
                    ?.let { return it.foregroundColor or 0xFF000000.toInt() }
            }
        }
        return null
    }

    private fun findRouteBadgeRanges(
        text: String,
        rawRouteLine: String?,
        normalizedRouteLine: String?,
    ): List<IntRange> {
        val ranges = mutableListOf<IntRange>()
        val zwsRegex = Regex("""\u200b+([^\u200b\n]+)\u200b+""")
        for (match in zwsRegex.findAll(text)) {
            val group = match.groups[1] ?: continue
            ranges += group.range.first..(group.range.last + 1)
        }
        val targets = listOfNotNull(rawRouteLine, normalizedRouteLine)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
        for (target in targets) {
            var searchFrom = 0
            while (searchFrom < text.length) {
                val idx = text.indexOf(target, startIndex = searchFrom, ignoreCase = true)
                if (idx < 0) break
                ranges += idx..(idx + target.length)
                searchFrom = idx + target.length
            }
        }
        return ranges
    }

    private fun isUsefulBadgeColor(argb: Int): Boolean {
        if (Color.alpha(argb) < 128) return false
        val r = Color.red(argb)
        val g = Color.green(argb)
        val b = Color.blue(argb)
        val maxChannel = maxOf(r, g, b)
        val minChannel = minOf(r, g, b)
        // Reject neutral grays, near-black backgrounds, and washed-out white text.
        if (maxChannel - minChannel < 28) return false
        if (maxChannel < 45) return false
        if (r > 235 && g > 235 && b > 235) return false
        return true
    }

    private fun sampleDominantIconColor(icon: Icon): Int? = runCatching {
        val drawable = icon.loadDrawable(this) ?: return null
        val size = 24
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)

            var bestColor: Int? = null
            var bestScore = 0f
            val hsv = FloatArray(3)
            for (y in 0 until size) {
                for (x in 0 until size) {
                    val pixel = bitmap.getPixel(x, y)
                    val a = Color.alpha(pixel)
                    if (a <= 200) continue
                    val r = Color.red(pixel)
                    val g = Color.green(pixel)
                    val b = Color.blue(pixel)
                    if ((r > 235 && g > 235 && b > 235) || (r < 25 && g < 25 && b < 25)) continue
                    Color.RGBToHSV(r, g, b, hsv)
                    val saturation = hsv[1]
                    val value = hsv[2]
                    val score = saturation * 0.75f + value * 0.25f
                    if (saturation >= 0.2f && score > bestScore) {
                        bestScore = score
                        bestColor = pixel or 0xFF000000.toInt()
                    }
                }
            }
            bestColor
        } finally {
            bitmap.recycle()
        }
    }.getOrNull()
}
