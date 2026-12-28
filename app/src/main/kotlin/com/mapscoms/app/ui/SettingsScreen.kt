package com.mapscoms.app.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mapscoms.app.BuildConfig
import com.mapscoms.app.R
import com.mapscoms.app.data.NotificationCapture
import com.mapscoms.app.diagnostic.CrashLogManager
import com.mapscoms.app.ui.theme.MapsCOMSTheme
import com.mapscoms.shared.model.AlertPresentationMode
import com.mapscoms.shared.model.AppSettings
import com.mapscoms.shared.model.HapticPattern
import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onToggleService: (Boolean) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenAppNotificationSettings: () -> Unit = {},
    onOpenBatterySettings: () -> Unit = {},
    onShareCapture: (String) -> Unit = {},
    onReplayTutorial: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    SettingsContent(
        uiState = uiState,
        onToggleService = { enabled ->
            viewModel.setServiceEnabled(enabled)
            onToggleService(enabled)
        },
        onSelectThreshold = viewModel::setAlertThreshold,
        onSelectPresentationMode = viewModel::setAlertPresentationMode,
        onSelectHapticPattern = viewModel::setHapticPattern,
        onOpenNotificationSettings = onOpenNotificationSettings,
        onOpenAppNotificationSettings = onOpenAppNotificationSettings,
        onOpenBatterySettings = onOpenBatterySettings,
        onRefreshWatch = viewModel::refreshWatchConnection,
        onTriggerTestAlert = viewModel::triggerDiagnosticTestAlert,
        onCopyCapture = { dump ->
            clipboardManager.setText(AnnotatedString(dump))
            Toast.makeText(context, R.string.capture_copied_toast, Toast.LENGTH_SHORT).show()
        },
        onShareCapture = onShareCapture,
        onClearCapture = viewModel::clearNotificationCapture,
        onSimulateTrip = {
            if (uiState.isSimulatingTrip) {
                viewModel.stopSimulation()
            } else {
                viewModel.simulateTrip()
            }
        },
        onReplayTutorial = onReplayTutorial,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsContent(
    uiState: SettingsUiState,
    onToggleService: (Boolean) -> Unit,
    onSelectThreshold: (Int) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onRefreshWatch: () -> Unit,
    onOpenAppNotificationSettings: () -> Unit = {},
    onOpenBatterySettings: () -> Unit = {},
    onTriggerTestAlert: () -> Unit = {},
    onCopyCapture: (String) -> Unit = {},
    onShareCapture: (String) -> Unit = {},
    onClearCapture: () -> Unit = {},
    onSimulateTrip: () -> Unit = {},
    onSelectPresentationMode: (AlertPresentationMode) -> Unit = {},
    onSelectHapticPattern: (HapticPattern) -> Unit = {},
    onReplayTutorial: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var latestCrashLog by remember {
        mutableStateOf(CrashLogManager.readLatestCrashLog(context))
    }
    var showAdvancedDiagnostics by remember {
        mutableStateOf(BuildConfig.DEBUG)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(id = R.string.settings_title),
                        fontWeight = FontWeight.SemiBold
                    )
                },
                actions = {
                    TextButton(onClick = onReplayTutorial) {
                        Text(text = stringResource(id = R.string.tutorial_replay_button))
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!uiState.isNotificationAccessGranted) {
                PermissionBannerCard(onOpenNotificationSettings = onOpenNotificationSettings)
            }

            DiagnosticAssistantCard(
                uiState = uiState,
                onOpenNotificationSettings = onOpenNotificationSettings,
                onOpenAppNotificationSettings = onOpenAppNotificationSettings,
                onOpenBatterySettings = onOpenBatterySettings,
                onRefreshWatch = onRefreshWatch
            )

            ServiceStatusCard(
                uiState = uiState,
                onToggleService = onToggleService,
                onRefreshWatch = onRefreshWatch
            )

            AlertSettingsCard(
                settings = uiState.settings,
                onSelectThreshold = onSelectThreshold,
                onSelectHapticPattern = onSelectHapticPattern,
                onSelectPresentationMode = onSelectPresentationMode
            )

            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(id = R.string.advanced_diagnostics_toggle),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(id = R.string.advanced_diagnostics_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = showAdvancedDiagnostics,
                        onCheckedChange = { showAdvancedDiagnostics = it }
                    )
                }
            }

            AnimatedVisibility(visible = showAdvancedDiagnostics) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    NotificationCaptureCard(
                        capture = uiState.latestNotificationCapture,
                        onCopyCapture = onCopyCapture,
                        onShareCapture = onShareCapture,
                        onClearCapture = onClearCapture
                    )

                    DebugInfoCard(
                        transitData = uiState.lastTransitData,
                        isSimulatingTrip = uiState.isSimulatingTrip,
                        isTriggeringTestAlert = uiState.isTriggeringTestAlert,
                        testAlertFeedback = uiState.testAlertFeedback,
                        latestCrashLog = latestCrashLog,
                        onSimulateTrip = onSimulateTrip,
                        onTriggerTestAlert = onTriggerTestAlert,
                        onCopyCrashLog = { log ->
                            clipboard.setText(AnnotatedString(log))
                            Toast.makeText(
                                context,
                                context.getString(R.string.crash_log_copied_toast),
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onShareCrashLog = { log -> onShareCapture(log) },
                        onClearCrashLog = {
                            CrashLogManager.clearCrashLogs(context)
                            latestCrashLog = null
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticAssistantCard(
    uiState: SettingsUiState,
    onOpenNotificationSettings: () -> Unit,
    onOpenAppNotificationSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onRefreshWatch: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(id = R.string.diagnostic_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (uiState.isAllDiagnosticsPassed) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // 1. Notification Listener (NLSS)
            DiagnosticItemRow(
                title = stringResource(id = R.string.diagnostic_nlss_label),
                isGranted = uiState.isNotificationAccessGranted,
                actionLabel = if (!uiState.isNotificationAccessGranted) stringResource(id = R.string.diagnostic_fix_button) else null,
                onAction = onOpenNotificationSettings
            )

            // 2. Phone Notifications (POST_NOTIFICATIONS)
            DiagnosticItemRow(
                title = stringResource(id = R.string.diagnostic_post_notif_label),
                isGranted = uiState.isPostNotificationsGranted,
                actionLabel = if (!uiState.isPostNotificationsGranted) stringResource(id = R.string.diagnostic_fix_button) else null,
                onAction = onOpenAppNotificationSettings
            )

            // 3. Battery Optimization
            DiagnosticItemRow(
                title = stringResource(id = R.string.diagnostic_battery_label),
                isGranted = uiState.isBatteryOptimizationIgnored,
                statusText = if (uiState.isBatteryOptimizationIgnored) {
                    stringResource(id = R.string.diagnostic_battery_unrestricted)
                } else {
                    stringResource(id = R.string.diagnostic_battery_optimized)
                },
                actionLabel = if (!uiState.isBatteryOptimizationIgnored) stringResource(id = R.string.diagnostic_fix_button) else null,
                onAction = onOpenBatterySettings
            )

            // 4. Wear OS Connection
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(id = R.string.watch_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val watchDesc = if (uiState.isWatchConnected) {
                        val nodeNames = uiState.connectedWatchNodes.joinToString(", ")
                        if (nodeNames.isNotBlank()) {
                            "${stringResource(id = R.string.watch_connected, uiState.connectedWatchCount)} ($nodeNames)"
                        } else {
                            stringResource(id = R.string.watch_connected, uiState.connectedWatchCount)
                        }
                    } else {
                        stringResource(id = R.string.watch_disconnected)
                    }
                    Text(
                        text = watchDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = if (uiState.isWatchConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
                IconButton(onClick = onRefreshWatch) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = stringResource(id = R.string.refresh_watch_cd)
                    )
                }
            }

            var showBatteryGuide by remember { mutableStateOf(false) }
            HorizontalDivider()
            TextButton(
                onClick = { showBatteryGuide = !showBatteryGuide },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = stringResource(id = R.string.samsung_battery_guide_toggle))
            }
            AnimatedVisibility(visible = showBatteryGuide) {
                Text(
                    text = stringResource(id = R.string.samsung_battery_guide_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DiagnosticItemRow(
    title: String,
    isGranted: Boolean,
    statusText: String? = null,
    actionLabel: String? = null,
    onAction: () -> Unit = {}
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = statusText ?: if (isGranted) {
                    stringResource(id = R.string.permission_granted)
                } else {
                    stringResource(id = R.string.permission_missing)
                },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (isGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }
        if (actionLabel != null) {
            OutlinedButton(
                onClick = onAction,
                contentPadding = ButtonDefaults.TextButtonContentPadding
            ) {
                Text(text = actionLabel, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun NotificationCaptureCard(
    capture: NotificationCapture?,
    onCopyCapture: (String) -> Unit,
    onShareCapture: (String) -> Unit,
    onClearCapture: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(id = R.string.capture_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (capture != null) {
                    TextButton(onClick = onClearCapture) {
                        Text(text = stringResource(id = R.string.capture_clear_button))
                    }
                }
            }

            if (capture == null) {
                Text(
                    text = stringResource(id = R.string.capture_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "Campos: ${capture.rawFieldCount} • ZWS: ${if (capture.hasZeroWidthSpaces) "Detectado" else "No"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                SelectionContainer {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .background(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(8.dp)
                            )
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp)
                    ) {
                        Text(
                            text = capture.redactedFormattedDump,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onCopyCapture(capture.redactedFormattedDump) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(text = stringResource(id = R.string.capture_copy_button))
                    }
                    OutlinedButton(
                        onClick = { onShareCapture(capture.redactedFormattedDump) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(text = stringResource(id = R.string.capture_share_button))
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionBannerCard(
    onOpenNotificationSettings: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = null
                )
                Text(
                    text = stringResource(id = R.string.permission_banner_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = stringResource(id = R.string.permission_banner_body),
                style = MaterialTheme.typography.bodyMedium
            )
            Button(
                onClick = onOpenNotificationSettings,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = stringResource(id = R.string.open_notification_settings))
            }
        }
    }
}

@Composable
private fun ServiceStatusCard(
    uiState: SettingsUiState,
    onToggleService: (Boolean) -> Unit,
    onRefreshWatch: () -> Unit
) {
    val serviceStatusLabel = when {
        !uiState.isServiceEnabled -> stringResource(id = R.string.service_stopped)
        uiState.lastTransitData?.status == NavigationStatus.NAVIGATING ->
            stringResource(id = R.string.service_running)
        uiState.isNotificationAccessGranted -> stringResource(id = R.string.service_running)
        else -> stringResource(id = R.string.service_idle)
    }

    val serviceStatusColor = if (uiState.isServiceEnabled && uiState.isNotificationAccessGranted) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(id = R.string.service_status_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = serviceStatusLabel,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = serviceStatusColor
                    )
                    Text(
                        text = stringResource(id = R.string.service_toggle_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = uiState.isServiceEnabled,
                    onCheckedChange = onToggleService
                )
            }
        }
    }
}

@Composable
private fun AlertSettingsCard(
    settings: AppSettings,
    onSelectThreshold: (Int) -> Unit,
    onSelectHapticPattern: (HapticPattern) -> Unit,
    onSelectPresentationMode: (AlertPresentationMode) -> Unit
) {
    val selectedOption = if (!settings.alertEnabled || settings.alertThreshold <= 0) {
        0
    } else {
        settings.alertThreshold
    }

    val options = listOf(
        1 to stringResource(id = R.string.threshold_1_stop),
        2 to stringResource(id = R.string.threshold_2_stops),
        3 to stringResource(id = R.string.threshold_3_stops),
        0 to stringResource(id = R.string.threshold_disabled)
    )

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(id = R.string.alert_settings_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(id = R.string.alert_settings_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.chunked(2).forEach { rowOptions ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowOptions.forEach { (value, label) ->
                            val isSelected = selectedOption == value
                            if (isSelected) {
                                Button(
                                    onClick = { onSelectThreshold(value) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(text = label)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onSelectThreshold(value) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(text = label)
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            Text(
                text = stringResource(id = R.string.haptic_pattern_label),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val hapticOptions = listOf(
                HapticPattern.GENTLE to stringResource(id = R.string.haptic_gentle),
                HapticPattern.STANDARD to stringResource(id = R.string.haptic_standard),
                HapticPattern.STRONG to stringResource(id = R.string.haptic_strong),
                HapticPattern.CONTINUOUS to stringResource(id = R.string.haptic_continuous)
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                hapticOptions.chunked(2).forEach { rowOptions ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowOptions.forEach { (pattern, label) ->
                            val isSelected = settings.hapticPattern == pattern
                            if (isSelected) {
                                Button(
                                    onClick = { onSelectHapticPattern(pattern) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(text = label)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onSelectHapticPattern(pattern) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(text = label)
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            Text(
                text = stringResource(id = R.string.presentation_mode_label),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val presentationOptions = listOf(
                AlertPresentationMode.FOREGROUND_TEMP to stringResource(id = R.string.presentation_foreground_temp),
                AlertPresentationMode.FOREGROUND_STAY to stringResource(id = R.string.presentation_foreground_stay),
                AlertPresentationMode.NOTIFICATION_ONLY to stringResource(id = R.string.presentation_notification_only)
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                presentationOptions.forEach { (mode, label) ->
                    val isSelected = settings.alertPresentationMode == mode
                    if (isSelected) {
                        Button(
                            onClick = { onSelectPresentationMode(mode) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(text = label)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onSelectPresentationMode(mode) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(text = label)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DebugInfoCard(
    transitData: TransitData?,
    isSimulatingTrip: Boolean,
    isTriggeringTestAlert: Boolean,
    testAlertFeedback: String?,
    latestCrashLog: String? = null,
    onSimulateTrip: () -> Unit,
    onTriggerTestAlert: () -> Unit,
    onCopyCrashLog: (String) -> Unit = {},
    onShareCrashLog: (String) -> Unit = {},
    onClearCrashLog: () -> Unit = {}
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = stringResource(id = R.string.debug_info_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            if (transitData == null) {
                Text(
                    text = stringResource(id = R.string.debug_no_data),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                DebugLine("Status", transitData.status.name)
                DebugLine("Route", transitData.routeLine ?: "-")
                DebugLine("Current stop", transitData.currentStop ?: "-")
                DebugLine("Next stop", transitData.nextStop ?: "-")
                DebugLine(
                    "Remaining stops",
                    if (transitData.remainingStops >= 0) transitData.remainingStops.toString() else "-"
                )
                DebugLine("ETA", transitData.etaMinutes?.let { "$it min" } ?: "-")
                DebugLine("Stalled / Tunnel", if (transitData.isStalled) "${transitData.stalledDurationSeconds}s" else "No")
                DebugLine("Generic Countdown", transitData.isGenericCountdown.toString())
                DebugLine("Alight warning", transitData.isAlightWarning.toString())
            }
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = onSimulateTrip,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(
                        id = if (isSimulatingTrip) R.string.stop_simulation else R.string.simulate_trip
                    )
                )
            }
            OutlinedButton(
                onClick = onTriggerTestAlert,
                enabled = !isTriggeringTestAlert,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Filled.Notifications,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(text = stringResource(id = R.string.diagnostic_test_alert_button))
            }
            if (!testAlertFeedback.isNullOrBlank()) {
                Text(
                    text = testAlertFeedback,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text(
                text = stringResource(id = R.string.crash_log_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            if (latestCrashLog.isNullOrBlank()) {
                Text(
                    text = stringResource(id = R.string.crash_log_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = latestCrashLog.lines().take(8).joinToString("\n"),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 8
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onCopyCrashLog(latestCrashLog) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(text = stringResource(id = R.string.crash_log_copy))
                    }
                    OutlinedButton(
                        onClick = { onShareCrashLog(latestCrashLog) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(text = stringResource(id = R.string.capture_share_button))
                    }
                    TextButton(onClick = onClearCrashLog) {
                        Text(text = stringResource(id = R.string.crash_log_clear))
                    }
                }
            }
            Text(
                text = stringResource(id = R.string.crash_report_saved_path),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DebugLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsContentPermissionMissingPreview() {
    MapsCOMSTheme {
        SettingsContent(
            uiState = SettingsUiState(
                settings = AppSettings(alertThreshold = 2, alertEnabled = true),
                isServiceEnabled = true,
                isNotificationAccessGranted = false,
                isPostNotificationsGranted = false,
                isBatteryOptimizationIgnored = false,
                isWatchConnected = false,
                lastTransitData = null
            ),
            onToggleService = {},
            onSelectThreshold = {},
            onOpenNotificationSettings = {},
            onRefreshWatch = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsContentActivePreview() {
    MapsCOMSTheme {
        SettingsContent(
            uiState = SettingsUiState(
                settings = AppSettings(alertThreshold = 2, alertEnabled = true),
                isServiceEnabled = true,
                isNotificationAccessGranted = true,
                isPostNotificationsGranted = true,
                isBatteryOptimizationIgnored = true,
                isWatchConnected = true,
                connectedWatchCount = 1,
                connectedWatchNodes = listOf("Galaxy Watch7"),
                lastTransitData = TransitData(
                    routeLine = "C-1",
                    currentStop = "María Zambrano",
                    nextStop = "Plaza de la Amistad",
                    remainingStops = 2,
                    etaMinutes = 8,
                    isAlightWarning = true,
                    status = NavigationStatus.NAVIGATING,
                    timestamp = 1_700_000_000_000L
                ),
                latestNotificationCapture = NotificationCapture(
                    timestamp = 1_700_000_000_000L,
                    packageName = "com.google.android.apps.maps",
                    channelId = "navigation",
                    category = "navigation",
                    rawFieldCount = 4,
                    redactedFields = mapOf("android.title" to "Línea 152 hacia [DESTINATION]"),
                    redactedFormattedDump = "android.title: Línea 152 hacia [DESTINATION]",
                    hasZeroWidthSpaces = false
                )
            ),
            onToggleService = {},
            onSelectThreshold = {},
            onOpenNotificationSettings = {},
            onRefreshWatch = {}
        )
    }
}
