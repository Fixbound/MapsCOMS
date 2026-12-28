package com.mapscoms.app.diagnostic

/**
 * Aggregated diagnostic report of phone permissions, power management, and watch connectivity.
 */
data class PhoneDiagnosticReport(
    val isNotificationListenerGranted: Boolean = false,
    val isNotificationPermissionGranted: Boolean = false,
    val isBatteryOptimizationIgnored: Boolean = false,
    val isWatchConnected: Boolean = false,
    val connectedWatchCount: Int = 0,
    val connectedWatchNodes: List<String> = emptyList()
) {
    val isAllPassed: Boolean
        get() = isNotificationListenerGranted &&
            isNotificationPermissionGranted &&
            isBatteryOptimizationIgnored &&
            isWatchConnected
}

/**
 * Abstraction for querying phone system permissions and triggering diagnostic alerts.
 * Enables clean JVM unit testing of [SettingsViewModel] with test doubles.
 */
interface PhoneDiagnosticProvider {
    fun isNotificationListenerGranted(): Boolean
    fun isNotificationPermissionGranted(): Boolean
    fun isBatteryOptimizationIgnored(): Boolean
    suspend fun getConnectedWatchNodes(): List<String>
    suspend fun triggerLocalTestAlert(): Boolean
}
