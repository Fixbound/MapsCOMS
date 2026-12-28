package com.mapscoms.wear.data

import com.mapscoms.shared.model.AppSettings
import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

class TransitDataRepositoryTest {

    @Test
    fun `initial state has null transitData and default AppSettings`() {
        val repository = TransitDataRepository()

        assertNull(repository.transitData.value)
        assertEquals(AppSettings(alertThreshold = 2, alertEnabled = true), repository.settings.value)
    }

    @Test
    fun `update emits new TransitData and clear resets transitData to null`() = runTest {
        val repository = TransitDataRepository()
        val sample = TransitData(
            routeLine = "C-1",
            currentStop = "Maria Zambrano",
            nextStop = "Plaza de la Amistad",
            remainingStops = 3,
            etaMinutes = 9,
            status = NavigationStatus.NAVIGATING,
            timestamp = 1234L
        )

        repository.update(sample)
        assertEquals(sample, repository.transitData.value)

        repository.clear()
        assertNull(repository.transitData.value)
    }

    @Test
    fun `updateSettings updates settings without clearing transitData`() = runTest {
        val repository = TransitDataRepository()
        val sample = TransitData(
            currentStop = "Central",
            status = NavigationStatus.NAVIGATING
        )
        val updatedSettings = AppSettings(alertThreshold = 3, alertEnabled = false)

        repository.update(sample)
        repository.updateSettings(updatedSettings)

        assertEquals(updatedSettings, repository.settings.value)
        assertEquals(sample, repository.transitData.value)

        repository.clear()
        assertNull(repository.transitData.value)
        assertEquals(updatedSettings, repository.settings.value)
    }
}
