package com.mapscoms.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mapscoms.app.ui.theme.MapsCOMSTheme

@Composable
fun MainScreen(
    isNotificationAccessGranted: Boolean,
    resumeTick: Int,
    simulateTripTick: Int = 0,
    onToggleService: (Boolean) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenAppNotificationSettings: () -> Unit = {},
    onOpenBatterySettings: () -> Unit = {},
    onShareCapture: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(isNotificationAccessGranted, resumeTick) {
        viewModel.updateNotificationPermission(isNotificationAccessGranted)
        viewModel.refreshDiagnostics()
        viewModel.triggerCompanionRemoteLaunch()
    }

    LaunchedEffect(simulateTripTick) {
        if (simulateTripTick > 0) {
            viewModel.simulateTrip()
        }
    }

    AnimatedContent(
        targetState = uiState.isOnboardingCompleted,
        transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(220)) },
        label = "mainOnboardingTransition"
    ) { completed ->
        if (!completed) {
            OnboardingScreen(
                uiState = uiState,
                onSelectThreshold = viewModel::setAlertThreshold,
                onSelectHapticPattern = viewModel::setHapticPattern,
                onOpenNotificationSettings = onOpenNotificationSettings,
                onOpenBatterySettings = onOpenBatterySettings,
                onComplete = viewModel::completeOnboarding,
                modifier = modifier
            )
        } else {
            SettingsScreen(
                viewModel = viewModel,
                onToggleService = onToggleService,
                onOpenNotificationSettings = onOpenNotificationSettings,
                onOpenAppNotificationSettings = onOpenAppNotificationSettings,
                onOpenBatterySettings = onOpenBatterySettings,
                onShareCapture = onShareCapture,
                onReplayTutorial = viewModel::replayOnboarding,
                modifier = modifier
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun MainScreenPreview() {
    MapsCOMSTheme {
        SettingsContent(
            uiState = SettingsUiState(
                isServiceEnabled = true,
                isNotificationAccessGranted = true,
                isPostNotificationsGranted = true,
                isBatteryOptimizationIgnored = true,
                isWatchConnected = true,
                connectedWatchCount = 1,
                connectedWatchNodes = listOf("Galaxy Watch7")
            ),
            onToggleService = {},
            onSelectThreshold = {},
            onOpenNotificationSettings = {},
            onOpenAppNotificationSettings = {},
            onOpenBatterySettings = {},
            onRefreshWatch = {},
            onTriggerTestAlert = {},
            onCopyCapture = {},
            onShareCapture = {}
        )
    }
}
