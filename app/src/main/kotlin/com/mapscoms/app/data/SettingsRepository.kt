package com.mapscoms.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mapscoms.shared.model.AlertPresentationMode
import com.mapscoms.shared.model.AppSettings
import com.mapscoms.shared.model.HapticPattern
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.mapsComsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mapscoms_settings"
)

/**
 * Stores user alert and foreground-service preferences.
 *
 * Uses DataStore when constructed with an Android [Context], or operates purely in memory when
 * constructed with [initialSettings] for JVM unit testing.
 */
@Singleton
class SettingsRepository {

    private val dataStore: DataStore<Preferences>?
    private val scope: CoroutineScope?
    private val writeMutex = Mutex()

    @Volatile
    private var hasLocalWrite: Boolean = false

    private val _settings: MutableStateFlow<AppSettings>
    val settings: StateFlow<AppSettings>

    private val _serviceEnabled: MutableStateFlow<Boolean>
    val serviceEnabled: StateFlow<Boolean>

    private val _onboardingCompleted: MutableStateFlow<Boolean>
    val onboardingCompleted: StateFlow<Boolean>

    constructor(
        context: Context,
        scope: CoroutineScope
    ) {
        this.dataStore = context.mapsComsDataStore
        this.scope = scope
        this._settings = MutableStateFlow(AppSettings())
        this.settings = _settings.asStateFlow()
        this._serviceEnabled = MutableStateFlow(true)
        this.serviceEnabled = _serviceEnabled.asStateFlow()
        this._onboardingCompleted = MutableStateFlow(false)
        this.onboardingCompleted = _onboardingCompleted.asStateFlow()

        scope.launch {
            val prefs = dataStore.data
                .catch { emit(emptyPreferences()) }
                .first()
            if (!hasLocalWrite) {
                val defaultSettings = AppSettings()
                val threshold = prefs[KEY_ALERT_THRESHOLD] ?: defaultSettings.alertThreshold
                val enabled = prefs[KEY_ALERT_ENABLED] ?: defaultSettings.alertEnabled
                val serviceOn = prefs[KEY_SERVICE_ENABLED] ?: true
                val presentationMode = prefs[KEY_ALERT_PRESENTATION]
                    ?.let { runCatching { AlertPresentationMode.valueOf(it) }.getOrNull() }
                    ?: defaultSettings.alertPresentationMode
                val hapticPattern = prefs[KEY_HAPTIC_PATTERN]
                    ?.let { runCatching { HapticPattern.valueOf(it) }.getOrNull() }
                    ?: defaultSettings.hapticPattern
                val onboardingDone = prefs[KEY_ONBOARDING_COMPLETED] ?: false
                _settings.value = AppSettings(
                    alertThreshold = threshold,
                    alertEnabled = enabled,
                    alertPresentationMode = presentationMode,
                    hapticPattern = hapticPattern
                )
                _serviceEnabled.value = serviceOn
                _onboardingCompleted.value = onboardingDone
            }
        }
    }

    constructor(
        initialSettings: AppSettings = AppSettings(),
        initialServiceEnabled: Boolean = true,
        initialOnboardingCompleted: Boolean = true
    ) {
        this.dataStore = null
        this.scope = null
        this._settings = MutableStateFlow(initialSettings)
        this.settings = _settings.asStateFlow()
        this._serviceEnabled = MutableStateFlow(initialServiceEnabled)
        this.serviceEnabled = _serviceEnabled.asStateFlow()
        this._onboardingCompleted = MutableStateFlow(initialOnboardingCompleted)
        this.onboardingCompleted = _onboardingCompleted.asStateFlow()
    }

    /**
     * Updates the alert threshold. Passing 0 disables alerts; 1..3 enables alerts at that stop count.
     */
    fun setAlertThreshold(threshold: Int) {
        hasLocalWrite = true
        val current = _settings.value
        val updated = if (threshold <= 0) {
            current.copy(
                alertThreshold = 0,
                alertEnabled = false
            )
        } else {
            current.copy(
                alertThreshold = threshold.coerceIn(1, 3),
                alertEnabled = true
            )
        }
        _settings.value = updated
        persistCurrentState()
    }

    /**
     * Updates how approaching/arrival alerts are presented when the watch screen is asleep.
     */
    fun setAlertPresentationMode(mode: AlertPresentationMode) {
        hasLocalWrite = true
        _settings.value = _settings.value.copy(alertPresentationMode = mode)
        persistCurrentState()
    }

    /**
     * Updates the watch vibration waveform preset.
     */
    fun setHapticPattern(pattern: HapticPattern) {
        hasLocalWrite = true
        _settings.value = _settings.value.copy(hapticPattern = pattern)
        persistCurrentState()
    }

    /**
     * Marks the interactive onboarding tutorial as completed or requests a replay.
     */
    fun setOnboardingCompleted(completed: Boolean) {
        hasLocalWrite = true
        _onboardingCompleted.value = completed
        persistCurrentState()
    }

    /**
     * Enables or disables background transit monitoring.
     */
    fun setServiceEnabled(enabled: Boolean) {
        hasLocalWrite = true
        _serviceEnabled.value = enabled
        persistCurrentState()
    }

    private fun persistCurrentState() {
        val store = dataStore ?: return
        val coroutineScope = scope ?: return
        coroutineScope.launch {
            writeMutex.withLock {
                val currentSettings = _settings.value
                val currentService = _serviceEnabled.value
                val currentOnboarding = _onboardingCompleted.value
                store.edit { prefs ->
                    prefs[KEY_ALERT_THRESHOLD] = currentSettings.alertThreshold
                    prefs[KEY_ALERT_ENABLED] = currentSettings.alertEnabled
                    prefs[KEY_SERVICE_ENABLED] = currentService
                    prefs[KEY_ALERT_PRESENTATION] = currentSettings.alertPresentationMode.name
                    prefs[KEY_HAPTIC_PATTERN] = currentSettings.hapticPattern.name
                    prefs[KEY_ONBOARDING_COMPLETED] = currentOnboarding
                }
            }
        }
    }

    private companion object {
        val KEY_ALERT_THRESHOLD = intPreferencesKey("alert_threshold")
        val KEY_ALERT_ENABLED = booleanPreferencesKey("alert_enabled")
        val KEY_SERVICE_ENABLED = booleanPreferencesKey("service_enabled")
        val KEY_ALERT_PRESENTATION = stringPreferencesKey("alert_presentation_mode")
        val KEY_HAPTIC_PATTERN = stringPreferencesKey("haptic_pattern")
        val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }
}
