package com.mapscoms.wear.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mapscoms.shared.model.AppSettings
import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.wear.data.TransitDataRepository
import com.mapscoms.wear.haptics.VibrationAlertManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * UI state for the Wear OS transit navigation display.
 */
sealed interface NavigationUiState {
    data object Idle : NavigationUiState
    data class Active(val data: TransitData) : NavigationUiState
    data class Alert(val data: TransitData) : NavigationUiState
    data class DestinationReached(val destinationStop: String?) : NavigationUiState
}

/**
 * Maps live transit updates and alert settings into [NavigationUiState] and auto-clears arrival state.
 */
@HiltViewModel
class NavigationViewModel @Inject constructor(
    private val repository: TransitDataRepository,
    private val vibrationAlertManager: VibrationAlertManager? = null
) : ViewModel() {

    private var autoClearJob: Job? = null

    val uiState: StateFlow<NavigationUiState> = combine(
        repository.transitData,
        repository.settings
    ) { data, settings ->
        mapToUiState(data, settings)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = mapToUiState(repository.transitData.value, repository.settings.value)
    )

    init {
        viewModelScope.launch {
            repository.transitData.collect { data ->
                if (data?.status == NavigationStatus.ARRIVED) {
                    scheduleAutoClear()
                } else {
                    cancelAutoClear()
                }
            }
        }
    }

    fun dismiss() {
        cancelAutoClear()
        repository.clear()
    }

    fun triggerTestAlert() {
        vibrationAlertManager?.triggerTestAlert()
    }

    private fun scheduleAutoClear() {
        autoClearJob?.cancel()
        autoClearJob = viewModelScope.launch {
            delay(ARRIVED_AUTO_CLEAR_MILLIS)
            repository.clear()
        }
    }

    private fun cancelAutoClear() {
        autoClearJob?.cancel()
        autoClearJob = null
    }

    private fun mapToUiState(data: TransitData?, settings: AppSettings): NavigationUiState {
        if (data == null || data.status == NavigationStatus.IDLE) {
            return NavigationUiState.Idle
        }
        return when (data.status) {
            NavigationStatus.IDLE -> NavigationUiState.Idle
            NavigationStatus.ARRIVED -> NavigationUiState.DestinationReached(
                destinationStop = data.currentStop ?: data.destinationStop ?: data.nextStop
            )
            NavigationStatus.NAVIGATING -> {
                val isThresholdAlert = settings.alertEnabled &&
                    settings.alertThreshold > 0 &&
                    data.remainingStops in 1..settings.alertThreshold
                if (data.isAlightWarning || isThresholdAlert) {
                    NavigationUiState.Alert(data)
                } else {
                    NavigationUiState.Active(data)
                }
            }
        }
    }

    companion object {
        const val ARRIVED_AUTO_CLEAR_MILLIS = 5_000L
    }
}
