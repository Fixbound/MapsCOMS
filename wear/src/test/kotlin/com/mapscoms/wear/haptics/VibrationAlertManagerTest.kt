package com.mapscoms.wear.haptics

import com.mapscoms.shared.model.AppSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VibrationAlertManagerTest {

    private class FakeHapticsDriver(
        var dndActive: Boolean = false
    ) : HapticsDriver {
        var approachingCount: Int = 0
        var urgentCount: Int = 0
        var arrivalCount: Int = 0
        var infoCount: Int = 0

        override fun vibrateApproaching() {
            approachingCount++
        }

        override fun vibrateUrgentNextStop() {
            urgentCount++
        }

        override fun vibrateArrival() {
            arrivalCount++
        }

        override fun vibrateInfo() {
            infoCount++
        }

        override fun isDndActive(): Boolean = dndActive
    }

    @Test
    fun `triggerAlert vibrates when enabled and threshold positive`() {
        val driver = FakeHapticsDriver()
        val manager = VibrationAlertManager(driver)

        val triggered = manager.triggerAlert(
            remainingStops = 2,
            settings = AppSettings(alertThreshold = 2, alertEnabled = true)
        )

        assertTrue(triggered)
        assertEquals(1, driver.approachingCount)
        assertEquals(0, driver.arrivalCount)
    }

    @Test
    fun `triggerAlert suppresses duplicate stops and allows lower stop count`() {
        val driver = FakeHapticsDriver()
        val manager = VibrationAlertManager(driver)
        val settings = AppSettings(alertThreshold = 2, alertEnabled = true)

        assertTrue(manager.triggerAlert(2, settings))
        assertFalse(manager.triggerAlert(2, settings))
        assertTrue(manager.triggerAlert(1, settings))
        assertFalse(manager.triggerAlert(1, settings))

        assertEquals(1, driver.approachingCount)
        assertEquals(1, driver.urgentCount)
    }

    @Test
    fun `triggerAlert suppressed when alert disabled or threshold zero or DND active`() {
        val driver = FakeHapticsDriver()
        val manager = VibrationAlertManager(driver)

        assertFalse(manager.triggerAlert(2, AppSettings(alertThreshold = 2, alertEnabled = false)))
        assertFalse(manager.triggerAlert(2, AppSettings(alertThreshold = 0, alertEnabled = true)))

        driver.dndActive = true
        assertFalse(manager.triggerAlert(2, AppSettings(alertThreshold = 2, alertEnabled = true)))

        assertEquals(0, driver.approachingCount)
    }

    @Test
    fun `triggerArrivalAlert vibrates once and suppresses duplicate until reset`() {
        val driver = FakeHapticsDriver()
        val manager = VibrationAlertManager(driver)
        val settings = AppSettings(alertThreshold = 2, alertEnabled = true)

        assertTrue(manager.triggerArrivalAlert(settings))
        assertFalse(manager.triggerArrivalAlert(settings))
        assertEquals(1, driver.arrivalCount)

        manager.reset()
        assertTrue(manager.triggerArrivalAlert(settings))
        assertEquals(2, driver.arrivalCount)
    }

    @Test
    fun `triggerArrivalAlert suppressed when disabled or DND active`() {
        val driver = FakeHapticsDriver()
        val manager = VibrationAlertManager(driver)

        assertFalse(manager.triggerArrivalAlert(AppSettings(alertThreshold = 2, alertEnabled = false)))

        driver.dndActive = true
        assertFalse(manager.triggerArrivalAlert(AppSettings(alertThreshold = 2, alertEnabled = true)))

        assertEquals(0, driver.arrivalCount)
    }

    @Test
    fun `reset allows same stop count to alert again`() {
        val driver = FakeHapticsDriver()
        val manager = VibrationAlertManager(driver)
        val settings = AppSettings(alertThreshold = 2, alertEnabled = true)

        assertTrue(manager.triggerAlert(2, settings))
        assertFalse(manager.triggerAlert(2, settings))

        manager.reset()

        assertTrue(manager.triggerAlert(2, settings))
        assertEquals(2, driver.approachingCount)
        assertEquals(0, driver.urgentCount)
    }

    @Test
    fun `vibrateInfo vibrates when alertEnabled and not DND`() {
        val driver = FakeHapticsDriver()
        val manager = VibrationAlertManager(driver)

        assertTrue(manager.vibrateInfo(AppSettings(alertEnabled = true)))
        assertEquals(1, driver.infoCount)

        assertFalse(manager.vibrateInfo(AppSettings(alertEnabled = false)))
        assertEquals(1, driver.infoCount)

        driver.dndActive = true
        assertFalse(manager.vibrateInfo(AppSettings(alertEnabled = true)))
        assertEquals(1, driver.infoCount)
    }

    @Test
    fun `triggerTestAlert vibrates urgent next stop unless DND active`() {
        val driver = FakeHapticsDriver()
        val manager = VibrationAlertManager(driver)

        assertTrue(manager.triggerTestAlert())
        assertEquals(1, driver.urgentCount)

        driver.dndActive = true
        assertFalse(manager.triggerTestAlert())
        assertEquals(1, driver.urgentCount)
    }
}
