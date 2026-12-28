package com.mapscoms.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mapscoms.app.data.NotificationCapture
import com.mapscoms.app.data.NotificationCaptureRepository
import com.mapscoms.app.data.SettingsRepository
import com.mapscoms.app.data.TransitDataRepository
import com.mapscoms.app.diagnostic.PhoneDiagnosticProvider
import com.mapscoms.app.network.WearDataSender
import com.mapscoms.shared.model.AlertPresentationMode
import com.mapscoms.shared.model.AppSettings
import com.mapscoms.shared.model.HapticPattern
import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.shared.model.TransitLegPhase
import com.mapscoms.shared.model.TransitLineColors
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val isServiceEnabled: Boolean = true,
    val isNotificationAccessGranted: Boolean = false,
    val isPostNotificationsGranted: Boolean = false,
    val isBatteryOptimizationIgnored: Boolean = false,
    val isWatchConnected: Boolean = false,
    val connectedWatchCount: Int = 0,
    val connectedWatchNodes: List<String> = emptyList(),
    val lastTransitData: TransitData? = null,
    val isSimulatingTrip: Boolean = false,
    val testAlertFeedback: String? = null,
    val isTriggeringTestAlert: Boolean = false,
    val latestNotificationCapture: NotificationCapture? = null,
    val isOnboardingCompleted: Boolean = true
) {
    val isAllDiagnosticsPassed: Boolean
        get() = isNotificationAccessGranted &&
            isPostNotificationsGranted &&
            isBatteryOptimizationIgnored &&
            isWatchConnected
}

private object DefaultNoOpDiagnosticProvider : PhoneDiagnosticProvider {
    override fun isNotificationListenerGranted(): Boolean = false
    override fun isNotificationPermissionGranted(): Boolean = false
    override fun isBatteryOptimizationIgnored(): Boolean = false
    override suspend fun getConnectedWatchNodes(): List<String> = emptyList()
    override suspend fun triggerLocalTestAlert(): Boolean = true
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val transitDataRepository: TransitDataRepository,
    private val settingsRepository: SettingsRepository,
    private val wearDataSender: WearDataSender,
    private val diagnosticProvider: PhoneDiagnosticProvider = DefaultNoOpDiagnosticProvider,
    private val captureRepository: NotificationCaptureRepository = NotificationCaptureRepository()
) : ViewModel() {

    constructor(
        transitDataRepository: TransitDataRepository,
        settingsRepository: SettingsRepository,
        wearDataSender: WearDataSender
    ) : this(
        transitDataRepository = transitDataRepository,
        settingsRepository = settingsRepository,
        wearDataSender = wearDataSender,
        diagnosticProvider = DefaultNoOpDiagnosticProvider,
        captureRepository = NotificationCaptureRepository()
    )

    private val _isNotificationAccessGranted = MutableStateFlow(false)
    private val _isPostNotificationsGranted = MutableStateFlow(false)
    private val _isBatteryOptimizationIgnored = MutableStateFlow(false)
    private val _connectedWatchCount = MutableStateFlow(0)
    private val _connectedWatchNodes = MutableStateFlow<List<String>>(emptyList())
    private val _testAlertFeedback = MutableStateFlow<String?>(null)
    private val _isTriggeringTestAlert = MutableStateFlow(false)
    private val _isSimulatingTrip = MutableStateFlow(false)
    private var simulationJob: Job? = null

    private data class DiagnosticSnapshot(
        val nlss: Boolean,
        val post: Boolean,
        val battery: Boolean,
        val count: Int,
        val nodes: List<String>
    )

    private val diagnosticState = combine(
        _isNotificationAccessGranted,
        _isPostNotificationsGranted,
        _isBatteryOptimizationIgnored,
        _connectedWatchCount,
        _connectedWatchNodes
    ) { nlss, post, battery, count, nodes ->
        DiagnosticSnapshot(nlss, post, battery, count, nodes)
    }

    private val testAlertState = combine(
        _testAlertFeedback,
        _isTriggeringTestAlert
    ) { feedback, triggering ->
        feedback to triggering
    }

    private data class SettingsControlSnapshot(
        val settings: AppSettings,
        val serviceEnabled: Boolean,
        val simulating: Boolean,
        val onboardingCompleted: Boolean
    )

    private val settingsAndSimulationState = combine(
        settingsRepository.settings,
        settingsRepository.serviceEnabled,
        _isSimulatingTrip,
        settingsRepository.onboardingCompleted
    ) { settings, enabled, simulating, onboardingDone ->
        SettingsControlSnapshot(settings, enabled, simulating, onboardingDone)
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsAndSimulationState,
        transitDataRepository.transitData,
        captureRepository.latestCapture,
        diagnosticState,
        testAlertState
    ) { control, transitData, capture, diag, alert ->
        val (feedback, triggering) = alert

        SettingsUiState(
            settings = control.settings,
            isServiceEnabled = control.serviceEnabled,
            isNotificationAccessGranted = diag.nlss,
            isPostNotificationsGranted = diag.post,
            isBatteryOptimizationIgnored = diag.battery,
            isWatchConnected = diag.count > 0,
            connectedWatchCount = diag.count,
            connectedWatchNodes = diag.nodes,
            lastTransitData = transitData,
            isSimulatingTrip = control.simulating,
            testAlertFeedback = feedback,
            isTriggeringTestAlert = triggering,
            latestNotificationCapture = capture,
            isOnboardingCompleted = control.onboardingCompleted
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SettingsUiState(
            settings = settingsRepository.settings.value,
            isServiceEnabled = settingsRepository.serviceEnabled.value,
            lastTransitData = transitDataRepository.transitData.value,
            latestNotificationCapture = captureRepository.latestCapture.value,
            isOnboardingCompleted = settingsRepository.onboardingCompleted.value
        )
    )

    fun refreshDiagnostics() {
        _isNotificationAccessGranted.value = diagnosticProvider.isNotificationListenerGranted()
        _isPostNotificationsGranted.value = diagnosticProvider.isNotificationPermissionGranted()
        _isBatteryOptimizationIgnored.value = diagnosticProvider.isBatteryOptimizationIgnored()
        viewModelScope.launch {
            val nodes = diagnosticProvider.getConnectedWatchNodes()
            _connectedWatchNodes.value = nodes
            _connectedWatchCount.value = if (nodes.isNotEmpty()) nodes.size else wearDataSender.getConnectedNodesCount()
        }
    }

    fun updateNotificationPermission(granted: Boolean) {
        _isNotificationAccessGranted.value = granted
    }

    fun refreshWatchConnection() {
        viewModelScope.launch {
            val nodes = diagnosticProvider.getConnectedWatchNodes()
            _connectedWatchNodes.value = nodes
            _connectedWatchCount.value = if (nodes.isNotEmpty()) nodes.size else wearDataSender.getConnectedNodesCount()
        }
    }

    fun triggerDiagnosticTestAlert() {
        if (_isTriggeringTestAlert.value) return
        _isTriggeringTestAlert.value = true
        _testAlertFeedback.value = null
        viewModelScope.launch {
            try {
                val localSuccess = diagnosticProvider.triggerLocalTestAlert()
                wearDataSender.sendTestAlert(stops = 1, message = "Alerta de prueba MapsCOMS")
                _testAlertFeedback.value = if (localSuccess) {
                    "Alerta de prueba ejecutada en teléfono y enviada al reloj"
                } else {
                    "Alerta enviada al reloj (notificación de teléfono restringida)"
                }
            } catch (e: Exception) {
                _testAlertFeedback.value = "Error al ejecutar alerta de prueba: ${e.message}"
            } finally {
                _isTriggeringTestAlert.value = false
            }
        }
    }

    fun triggerCompanionRemoteLaunch(force: Boolean = false) {
        wearDataSender.sendRemoteLaunch(force = force)
    }

    fun clearNotificationCapture() {
        captureRepository.clear()
    }

    fun setAlertThreshold(threshold: Int) {
        settingsRepository.setAlertThreshold(threshold)
        wearDataSender.onSettingsChanged(settingsRepository.settings.value)
    }

    fun setAlertPresentationMode(mode: AlertPresentationMode) {
        settingsRepository.setAlertPresentationMode(mode)
        wearDataSender.onSettingsChanged(settingsRepository.settings.value)
    }

    fun setHapticPattern(pattern: HapticPattern) {
        settingsRepository.setHapticPattern(pattern)
        wearDataSender.onSettingsChanged(settingsRepository.settings.value)
    }

    fun completeOnboarding() {
        settingsRepository.setOnboardingCompleted(true)
    }

    fun replayOnboarding() {
        settingsRepository.setOnboardingCompleted(false)
    }

    fun setServiceEnabled(enabled: Boolean) {
        settingsRepository.setServiceEnabled(enabled)
    }

    fun simulateTrip() {
        simulationJob?.cancel()
        _isSimulatingTrip.value = true
        transitDataRepository.setSimulating(true)
        simulationJob = viewModelScope.launch {
            try {
                val color8 = TransitLineColors.resolveRouteColorArgb("8")
                val stops8 = listOf(
                    "Av. H. Yrigoyen y Av. Castro Barros",
                    "Av. H. Yrigoyen y Av. Boedo",
                    "Av. H. Yrigoyen y Sánchez de Loria",
                    "Av. H. Yrigoyen y Urquiza",
                    "Av. H. Yrigoyen y Av. Jujuy"
                )
                val color197 = TransitLineColors.resolveRouteColorArgb("197")
                val stops197 = listOf(
                    "Av. Jujuy e Hipólito Yrigoyen",
                    "Plaza De La Manzana 66",
                    "Av. Jujuy y Av. Independencia",
                    "Av. Jujuy y Carlos Calvo",
                    "Av. San Juan y Av. Jujuy",
                    "Av. San Juan y Pichincha",
                    "Av. San Juan y Sarandí",
                    "Av. San Juan y Av. Entre Ríos",
                    "Plazoleta Storni",
                    "Av. San Juan y Sgo. del Estero"
                )
                val eta197 = listOf(8, 7, 6, 5, 4, 3, 3, 2, 1)

                val steps = buildList {
                    // Stage 1: Walk 5 min to bus 8 stop
                    add(
                        TransitData(
                            routeLine = "8",
                            nextStop = "Av. H. Yrigoyen y Av. Castro Barros",
                            etaMinutes = 5,
                            status = NavigationStatus.NAVIGATING,
                            routeColorArgb = color8,
                            legPhase = TransitLegPhase.WALKING
                        )
                    )
                    // Stage 2: Board bus 8
                    add(
                        TransitData(
                            routeLine = "8",
                            currentStop = "Av. H. Yrigoyen y Av. Castro Barros",
                            nextStop = "Mercado Central - H. Argerich",
                            etaMinutes = 1,
                            status = NavigationStatus.NAVIGATING,
                            routeColorArgb = color8,
                            legPhase = TransitLegPhase.BOARDING
                        )
                    )
                    // Stage 3: Ride bus 8 (4 stops)
                    for (idx in 0..3) {
                        add(
                            TransitData(
                                routeLine = "8",
                                currentStop = stops8[idx],
                                nextStop = stops8[idx + 1],
                                destinationStop = stops8.last(),
                                remainingStops = 4 - idx,
                                etaMinutes = 4 - idx,
                                status = NavigationStatus.NAVIGATING,
                                routeColorArgb = color8,
                                stops = stops8,
                                currentStopIndex = idx,
                                legPhase = TransitLegPhase.RIDING
                            )
                        )
                    }
                    // Stage 4: Transfer walk to 197
                    add(
                        TransitData(
                            routeLine = "197",
                            nextStop = "Av. Jujuy e Hipólito Yrigoyen",
                            etaMinutes = 6,
                            status = NavigationStatus.NAVIGATING,
                            routeColorArgb = color197,
                            legPhase = TransitLegPhase.WALKING
                        )
                    )
                    // Stage 5: Board bus 197
                    add(
                        TransitData(
                            routeLine = "197",
                            currentStop = "Av. Jujuy e Hipólito Yrigoyen",
                            nextStop = "P. Alpargatas x Autopista",
                            etaMinutes = 1,
                            status = NavigationStatus.NAVIGATING,
                            routeColorArgb = color197,
                            legPhase = TransitLegPhase.BOARDING
                        )
                    )
                    // Stage 6: Ride bus 197 (9 stops)
                    for (idx in 0..8) {
                        add(
                            TransitData(
                                routeLine = "197",
                                currentStop = stops197[idx],
                                nextStop = stops197[idx + 1],
                                destinationStop = stops197.last(),
                                remainingStops = 9 - idx,
                                etaMinutes = eta197[idx],
                                status = NavigationStatus.NAVIGATING,
                                routeColorArgb = color197,
                                stops = stops197,
                                currentStopIndex = idx,
                                legPhase = TransitLegPhase.RIDING
                            )
                        )
                    }
                    // Stage 7: Final walk to San José
                    add(
                        TransitData(
                            routeLine = null,
                            nextStop = "San José",
                            etaMinutes = 2,
                            status = NavigationStatus.NAVIGATING,
                            routeColorArgb = TransitLineColors.DEFAULT_TRANSIT_COLOR_ARGB,
                            legPhase = TransitLegPhase.WALKING
                        )
                    )
                    // Stage 8: Arrived at San José
                    add(
                        TransitData(
                            routeLine = null,
                            currentStop = "San José",
                            nextStop = "San José",
                            destinationStop = "San José",
                            remainingStops = 0,
                            etaMinutes = 0,
                            status = NavigationStatus.ARRIVED,
                            routeColorArgb = TransitLineColors.DEFAULT_TRANSIT_COLOR_ARGB,
                            legPhase = TransitLegPhase.RIDING
                        )
                    )
                }

                for ((index, baseStep) in steps.withIndex()) {
                    val currentSettings = settingsRepository.settings.value
                    val isWarning = baseStep.status == NavigationStatus.NAVIGATING &&
                        baseStep.legPhase == TransitLegPhase.RIDING &&
                        currentSettings.alertEnabled &&
                        currentSettings.alertThreshold > 0 &&
                        baseStep.remainingStops in 1..currentSettings.alertThreshold
                    val step = baseStep.copy(
                        isAlightWarning = isWarning,
                        timestamp = System.currentTimeMillis()
                    )
                    transitDataRepository.update(step)
                    wearDataSender.sendImmediateTransitData(step, currentSettings)
                    if (index < steps.lastIndex) {
                        delay(3_000L)
                    }
                }
            } finally {
                _isSimulatingTrip.value = false
                transitDataRepository.setSimulating(false)
            }
        }
    }

    fun stopSimulation() {
        simulationJob?.cancel()
        simulationJob = null
        _isSimulatingTrip.value = false
        transitDataRepository.setSimulating(false)
        transitDataRepository.clear()
        wearDataSender.sendNavigationEnded()
    }
}
