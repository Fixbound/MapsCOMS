package com.mapscoms.wear.data

import com.mapscoms.shared.model.AppSettings
import com.mapscoms.shared.model.TransitData
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Holds the latest transit navigation state and user alert settings received from the phone app.
 */
@Singleton
class TransitDataRepository @Inject constructor() {

    private val _transitData = MutableStateFlow<TransitData?>(null)
    val transitData: StateFlow<TransitData?> = _transitData.asStateFlow()

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun update(data: TransitData?) {
        _transitData.value = data
    }

    fun updateSettings(settings: AppSettings) {
        _settings.value = settings
    }

    fun clear() {
        _transitData.value = null
    }
}
