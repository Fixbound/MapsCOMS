package com.mapscoms.wear.haptics

import android.app.NotificationManager
import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.mapscoms.shared.model.AppSettings
import com.mapscoms.shared.model.HapticPattern
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Abstracts platform vibration and Do Not Disturb checks for unit testing.
 */
interface HapticsDriver {
    fun vibrateApproaching()
    fun vibrateApproaching(pattern: HapticPattern) = vibrateApproaching()
    fun vibrateUrgentNextStop() = vibrateApproaching()
    fun vibrateUrgentNextStop(pattern: HapticPattern) = vibrateUrgentNextStop()
    fun vibrateArrival()
    fun vibrateArrival(pattern: HapticPattern) = vibrateArrival()
    fun vibrateInfo() = vibrateApproaching()
    fun isDndActive(): Boolean
}

/**
 * Android Watch implementation backed by [VibratorManager] and [NotificationManager].
 */
class AndroidHapticsDriver(
    private val context: Context
) : HapticsDriver {

    private val vibrator: Vibrator?
        get() = context.getSystemService(VibratorManager::class.java)?.defaultVibrator

    override fun vibrateApproaching() = vibrateApproaching(HapticPattern.STANDARD)

    override fun vibrateApproaching(pattern: HapticPattern) {
        val timings = when (pattern) {
            HapticPattern.GENTLE -> GENTLE_APPROACHING_PATTERN
            HapticPattern.STANDARD -> APPROACHING_PATTERN
            HapticPattern.STRONG -> STRONG_APPROACHING_PATTERN
            HapticPattern.CONTINUOUS -> CONTINUOUS_APPROACHING_PATTERN
        }
        vibrateWaveform(timings)
    }

    override fun vibrateUrgentNextStop() = vibrateUrgentNextStop(HapticPattern.STANDARD)

    override fun vibrateUrgentNextStop(pattern: HapticPattern) {
        val timings = when (pattern) {
            HapticPattern.GENTLE -> GENTLE_URGENT_PATTERN
            HapticPattern.STANDARD -> URGENT_NEXT_STOP_PATTERN
            HapticPattern.STRONG -> STRONG_URGENT_PATTERN
            HapticPattern.CONTINUOUS -> CONTINUOUS_URGENT_PATTERN
        }
        vibrateWaveform(timings)
    }

    override fun vibrateArrival() = vibrateArrival(HapticPattern.STANDARD)

    override fun vibrateArrival(pattern: HapticPattern) {
        val timings = when (pattern) {
            HapticPattern.GENTLE -> GENTLE_ARRIVAL_PATTERN
            HapticPattern.STANDARD -> ARRIVAL_PATTERN
            HapticPattern.STRONG -> STRONG_ARRIVAL_PATTERN
            HapticPattern.CONTINUOUS -> CONTINUOUS_ARRIVAL_PATTERN
        }
        vibrateWaveform(timings)
    }

    override fun vibrateInfo() {
        vibrateWaveform(INFO_PATTERN)
    }

    private fun vibrateWaveform(timings: LongArray) {
        val activeVibrator = vibrator ?: return
        if (!activeVibrator.hasVibrator()) return
        val effect = VibrationEffect.createWaveform(timings, -1)
        activeVibrator.vibrate(effect)
    }

    override fun isDndActive(): Boolean {
        val notificationManager = context.getSystemService(NotificationManager::class.java) ?: return false
        return when (notificationManager.currentInterruptionFilter) {
            NotificationManager.INTERRUPTION_FILTER_NONE,
            NotificationManager.INTERRUPTION_FILTER_PRIORITY,
            NotificationManager.INTERRUPTION_FILTER_ALARMS -> true
            else -> false
        }
    }

    companion object {
        private val GENTLE_APPROACHING_PATTERN = longArrayOf(0L, 90L, 90L, 90L)
        private val APPROACHING_PATTERN = longArrayOf(0L, 140L, 110L, 140L)
        private val STRONG_APPROACHING_PATTERN = longArrayOf(0L, 260L, 100L, 260L, 100L, 260L)
        private val CONTINUOUS_APPROACHING_PATTERN = longArrayOf(0L, 650L)

        private val GENTLE_URGENT_PATTERN = longArrayOf(0L, 160L, 100L, 160L, 100L, 220L)
        private val URGENT_NEXT_STOP_PATTERN = longArrayOf(0L, 380L, 120L, 380L, 120L, 550L)
        private val STRONG_URGENT_PATTERN = longArrayOf(0L, 480L, 100L, 480L, 100L, 700L)
        private val CONTINUOUS_URGENT_PATTERN = longArrayOf(0L, 1200L)

        private val GENTLE_ARRIVAL_PATTERN = longArrayOf(0L, 120L, 80L, 120L, 80L, 260L)
        private val ARRIVAL_PATTERN = longArrayOf(0L, 160L, 80L, 160L, 80L, 160L, 100L, 600L)
        private val STRONG_ARRIVAL_PATTERN = longArrayOf(0L, 240L, 80L, 240L, 80L, 240L, 100L, 800L)
        private val CONTINUOUS_ARRIVAL_PATTERN = longArrayOf(0L, 1400L)

        private val INFO_PATTERN = longArrayOf(0L, 80L, 60L, 80L)
    }
}

/**
 * Coordinates approaching and arrival haptic alerts while suppressing duplicates and respecting DND.
 */
@Singleton
class VibrationAlertManager @Inject constructor(
    private val driver: HapticsDriver
) {

    private var lastAlertedStops: Int = UNSET_STOPS

    @Synchronized
    fun triggerAlert(remainingStops: Int, settings: AppSettings = AppSettings()): Boolean {
        if (!settings.alertEnabled || settings.alertThreshold <= 0 || driver.isDndActive()) {
            return false
        }
        if (remainingStops == lastAlertedStops) {
            return false
        }
        lastAlertedStops = remainingStops
        if (remainingStops == 1) {
            driver.vibrateUrgentNextStop(settings.hapticPattern)
        } else {
            driver.vibrateApproaching(settings.hapticPattern)
        }
        return true
    }

    @Synchronized
    fun triggerArrivalAlert(settings: AppSettings = AppSettings()): Boolean {
        if (!settings.alertEnabled || driver.isDndActive()) {
            return false
        }
        if (lastAlertedStops == ARRIVED_STOPS) {
            return false
        }
        lastAlertedStops = ARRIVED_STOPS
        driver.vibrateArrival(settings.hapticPattern)
        return true
    }

    @Synchronized
    fun vibrateInfo(settings: AppSettings = AppSettings()): Boolean {
        if (!settings.alertEnabled || driver.isDndActive()) {
            return false
        }
        driver.vibrateInfo()
        return true
    }

    @Synchronized
    fun triggerTestAlert(settings: AppSettings = AppSettings()): Boolean {
        if (driver.isDndActive()) {
            return false
        }
        driver.vibrateUrgentNextStop(settings.hapticPattern)
        return true
    }

    @Synchronized
    fun reset() {
        lastAlertedStops = UNSET_STOPS
    }

    companion object {
        private const val UNSET_STOPS = -1
        private const val ARRIVED_STOPS = 0
    }
}
