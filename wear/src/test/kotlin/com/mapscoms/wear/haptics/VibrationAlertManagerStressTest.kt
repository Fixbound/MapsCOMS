package com.mapscoms.wear.haptics

import com.mapscoms.shared.model.AppSettings
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VibrationAlertManagerStressTest {

    private class StressFakeHapticsDriver(
        @Volatile var dndActive: Boolean = false
    ) : HapticsDriver {
        val approachingCount = AtomicInteger(0)
        val urgentCount = AtomicInteger(0)
        val arrivalCount = AtomicInteger(0)
        val infoCount = AtomicInteger(0)

        override fun vibrateApproaching() {
            approachingCount.incrementAndGet()
        }

        override fun vibrateUrgentNextStop() {
            urgentCount.incrementAndGet()
        }

        override fun vibrateArrival() {
            arrivalCount.incrementAndGet()
        }

        override fun vibrateInfo() {
            infoCount.incrementAndGet()
        }

        override fun isDndActive(): Boolean = dndActive
    }

    @Test
    fun `concurrent stress test with 50 threads hammering manager`() {
        val driver = StressFakeHapticsDriver()
        val manager = VibrationAlertManager(driver)
        val pool = Executors.newFixedThreadPool(50)
        val iterationsPerThread = 200

        val settingsEnabled = AppSettings(alertThreshold = 3, alertEnabled = true)
        val settingsDisabled = AppSettings(alertThreshold = 3, alertEnabled = false)

        for (t in 0 until 50) {
            pool.submit {
                for (i in 0 until iterationsPerThread) {
                    when (i % 6) {
                        0 -> manager.triggerAlert(remainingStops = (i % 5) + 1, settings = settingsEnabled)
                        1 -> manager.triggerAlert(remainingStops = 1, settings = settingsDisabled)
                        2 -> manager.triggerArrivalAlert(settings = settingsEnabled)
                        3 -> manager.vibrateInfo(settings = settingsEnabled)
                        4 -> manager.triggerTestAlert()
                        5 -> manager.reset()
                    }
                }
            }
        }

        pool.shutdown()
        val finished = pool.awaitTermination(10, TimeUnit.SECONDS)
        assertTrue(finished, "Thread pool did not terminate in time — possible deadlock detected")

        // Assert that driver counts were recorded and are non-negative
        assertTrue(driver.approachingCount.get() > 0)
        assertTrue(driver.urgentCount.get() > 0)
        assertTrue(driver.arrivalCount.get() > 0)
        assertTrue(driver.infoCount.get() > 0)
    }

    @Test
    fun `testAlert deliberately ignores alertEnabled setting but respects DND`() {
        val driver = StressFakeHapticsDriver()
        val manager = VibrationAlertManager(driver)

        // alertEnabled = false in AppSettings should NOT affect triggerTestAlert()
        assertTrue(manager.triggerTestAlert(), "Test alert should fire even when general alerts are disabled")
        assertEquals(1, driver.urgentCount.get())

        // However, if DND is active, test alert must be suppressed
        driver.dndActive = true
        assertFalse(manager.triggerTestAlert(), "Test alert must be suppressed when DND is active")
        assertEquals(1, driver.urgentCount.get(), "Count should not increase when DND is active")

        // Resuming DND off allows it again
        driver.dndActive = false
        assertTrue(manager.triggerTestAlert())
        assertEquals(2, driver.urgentCount.get())
    }

    @Test
    fun `vibrateInfo respects both alertEnabled and DND`() {
        val driver = StressFakeHapticsDriver()
        val manager = VibrationAlertManager(driver)

        // When enabled and no DND -> fires
        assertTrue(manager.vibrateInfo(AppSettings(alertEnabled = true)))
        assertEquals(1, driver.infoCount.get())

        // When disabled -> suppressed
        assertFalse(manager.vibrateInfo(AppSettings(alertEnabled = false)))
        assertEquals(1, driver.infoCount.get())

        // When enabled but DND active -> suppressed
        driver.dndActive = true
        assertFalse(manager.vibrateInfo(AppSettings(alertEnabled = true)))
        assertEquals(1, driver.infoCount.get())
    }

    @Test
    fun `vibrateInfo and triggerTestAlert do not break stop deduplication logic`() {
        val driver = StressFakeHapticsDriver()
        val manager = VibrationAlertManager(driver)
        val settings = AppSettings(alertThreshold = 3, alertEnabled = true)

        // Trigger alert for 2 stops
        assertTrue(manager.triggerAlert(2, settings))
        assertEquals(1, driver.approachingCount.get())

        // Interleave vibrateInfo and triggerTestAlert
        assertTrue(manager.vibrateInfo(settings))
        assertTrue(manager.triggerTestAlert())
        assertEquals(1, driver.infoCount.get())
        assertEquals(1, driver.urgentCount.get())

        // Retrying triggerAlert(2) must still be deduplicated and return false!
        assertFalse(manager.triggerAlert(2, settings), "triggerAlert(2) must remain suppressed after interleaving")

        // Next stop (1 stop) must trigger urgent vibration
        assertTrue(manager.triggerAlert(1, settings))
        assertEquals(2, driver.urgentCount.get()) // 1 from testAlert + 1 from urgent stop

        // Interleave testAlert again
        assertTrue(manager.triggerTestAlert())
        assertEquals(3, driver.urgentCount.get())

        // Retrying triggerAlert(1) must still be deduplicated!
        assertFalse(manager.triggerAlert(1, settings), "triggerAlert(1) must remain suppressed after interleaving")

        // Arrival alert must trigger
        assertTrue(manager.triggerArrivalAlert(settings))
        assertEquals(1, driver.arrivalCount.get())

        // Retrying arrival must be suppressed
        assertFalse(manager.triggerArrivalAlert(settings))
        assertEquals(1, driver.arrivalCount.get())
    }

    @Test
    fun `DND state recovery allows re-alerting when DND is turned off`() {
        val driver = StressFakeHapticsDriver(dndActive = true)
        val manager = VibrationAlertManager(driver)
        val settings = AppSettings(alertThreshold = 2, alertEnabled = true)

        // Attempt alert while DND is active -> suppressed
        assertFalse(manager.triggerAlert(2, settings))
        assertEquals(0, driver.approachingCount.get())

        // User turns off DND, next polling/update arrives with same remaining stops -> must alert!
        driver.dndActive = false
        assertTrue(manager.triggerAlert(2, settings), "Should alert once DND is deactivated")
        assertEquals(1, driver.approachingCount.get())

        // Repeated call now correctly deduplicated
        assertFalse(manager.triggerAlert(2, settings))
        assertEquals(1, driver.approachingCount.get())
    }

    @Test
    fun `empirical edge case - remainingStops equal to 0 blocks subsequent triggerArrivalAlert`() {
        val driver = StressFakeHapticsDriver()
        val manager = VibrationAlertManager(driver)
        val settings = AppSettings(alertThreshold = 2, alertEnabled = true)

        // Calling triggerAlert(0) sets lastAlertedStops = 0 (which is ARRIVED_STOPS internally)
        assertTrue(manager.triggerAlert(0, settings))
        assertEquals(1, driver.approachingCount.get())

        // Now triggerArrivalAlert() is called
        // Invariant check: because lastAlertedStops is 0, triggerArrivalAlert thinks arrival already fired!
        val arrivalResult = manager.triggerArrivalAlert(settings)
        assertFalse(arrivalResult, "triggerAlert(0) collided with ARRIVED_STOPS (0)")
        assertEquals(0, driver.arrivalCount.get(), "Arrival vibration suppressed due to remainingStops=0 collision")

        // After reset(), arrival alert works again
        manager.reset()
        assertTrue(manager.triggerArrivalAlert(settings))
        assertEquals(1, driver.arrivalCount.get())
    }

    @Test
    fun `empirical edge case - negative remainingStops of minus 1 is treated as UNSET_STOPS`() {
        val driver = StressFakeHapticsDriver()
        val manager = VibrationAlertManager(driver)
        val settings = AppSettings(alertThreshold = 2, alertEnabled = true)

        // Initial lastAlertedStops is UNSET_STOPS (-1).
        // If remainingStops = -1 is passed, remainingStops == lastAlertedStops (-1 == -1) -> returns false!
        assertFalse(manager.triggerAlert(-1, settings))
        assertEquals(0, driver.approachingCount.get())

        // But passing -2 triggers vibration
        assertTrue(manager.triggerAlert(-2, settings))
        assertEquals(1, driver.approachingCount.get())
    }
}
