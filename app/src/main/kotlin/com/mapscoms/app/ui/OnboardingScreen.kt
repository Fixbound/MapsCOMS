package com.mapscoms.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mapscoms.app.R
import com.mapscoms.app.ui.theme.MapsCOMSTheme
import com.mapscoms.shared.model.AppSettings
import com.mapscoms.shared.model.HapticPattern
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    uiState: SettingsUiState,
    onSelectThreshold: (Int) -> Unit,
    onSelectHapticPattern: (HapticPattern) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pagerState = rememberPagerState(pageCount = { 4 })
    val scope = rememberCoroutineScope()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(id = R.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                TextButton(onClick = onComplete) {
                    Text(text = stringResource(id = R.string.onboarding_skip))
                }
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedPageIndicator(
                    pageCount = 4,
                    currentPage = pagerState.currentPage
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (pagerState.currentPage > 0) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(text = stringResource(id = R.string.onboarding_back))
                        }
                    }

                    val isLastPage = pagerState.currentPage == 3
                    Button(
                        onClick = {
                            if (isLastPage) {
                                onComplete()
                            } else {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            }
                        },
                        modifier = Modifier.weight(if (pagerState.currentPage > 0) 1.6f else 1f)
                    ) {
                        AnimatedContent(
                            targetState = isLastPage,
                            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(180)) },
                            label = "onboardingCta"
                        ) { last ->
                            Text(
                                text = stringResource(
                                    id = if (last) R.string.onboarding_finish else R.string.onboarding_next
                                ),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) { page ->
            when (page) {
                0 -> OnboardingWelcomePage()
                1 -> OnboardingHowItWorksPage()
                2 -> OnboardingCustomizePage(
                    settings = uiState.settings,
                    onSelectThreshold = onSelectThreshold,
                    onSelectHapticPattern = onSelectHapticPattern
                )
                else -> OnboardingSetupPage(
                    isNotificationAccessGranted = uiState.isNotificationAccessGranted,
                    isBatteryOptimizationIgnored = uiState.isBatteryOptimizationIgnored,
                    onOpenNotificationSettings = onOpenNotificationSettings,
                    onOpenBatterySettings = onOpenBatterySettings
                )
            }
        }
    }
}

@Composable
private fun AnimatedPageIndicator(
    pageCount: Int,
    currentPage: Int
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(pageCount) { index ->
            val selected = index == currentPage
            val width by animateDpAsState(
                targetValue = if (selected) 28.dp else 8.dp,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "indicatorWidth"
            )
            val color by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                animationSpec = tween(250),
                label = "indicatorColor"
            )
            Box(
                modifier = Modifier
                    .height(8.dp)
                    .width(width)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

@Composable
private fun StepBadge(text: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.1.sp,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun OnboardingWelcomePage() {
    val infiniteTransition = rememberInfiniteTransition(label = "welcomeRadar")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse"
    )
    val floatOffset by infiniteTransition.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "floatOffset"
    )

    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(210.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxRadius = size.minDimension / 2f

                // Concentric expanding radar rings
                for (i in 0..1) {
                    val phase = (pulse + i * 0.5f) % 1f
                    val radius = maxRadius * (0.45f + phase * 0.52f)
                    val alpha = (1f - phase) * 0.35f
                    drawCircle(
                        color = primary.copy(alpha = alpha),
                        radius = radius,
                        center = center,
                        style = Stroke(width = 3.dp.toPx())
                    )
                }

                // Stylized smartwatch bezel
                val watchCenter = Offset(center.x, center.y + floatOffset.dp.toPx())
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF1E293B), Color(0xFF090D16)),
                        center = watchCenter,
                        radius = 58.dp.toPx()
                    ),
                    radius = 58.dp.toPx(),
                    center = watchCenter
                )
                drawCircle(
                    color = primary.copy(alpha = 0.85f),
                    radius = 58.dp.toPx(),
                    center = watchCenter,
                    style = Stroke(width = 3.5.dp.toPx())
                )

                // Route progress arc inside watch
                drawArc(
                    color = tertiary,
                    startAngle = -90f,
                    sweepAngle = 250f,
                    useCenter = false,
                    topLeft = Offset(watchCenter.x - 46.dp.toPx(), watchCenter.y - 46.dp.toPx()),
                    size = Size(92.dp.toPx(), 92.dp.toPx()),
                    style = Stroke(width = 4.dp.toPx())
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF00AEDB)
                ) {
                    Text(
                        text = "LINE A",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "2 stops",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "4 min",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        StepBadge(stringResource(id = R.string.onboarding_step_1_badge))
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = stringResource(id = R.string.onboarding_step_1_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(id = R.string.onboarding_step_1_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun OnboardingHowItWorksPage() {
    val infiniteTransition = rememberInfiniteTransition(label = "bridgeFlow")
    val progress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "signalProgress"
    )
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
        ) {
            val midY = size.height / 2f
            val leftX = size.width * 0.2f
            val rightX = size.width * 0.8f

            // Dashed local bridge line
            drawLine(
                color = primary.copy(alpha = 0.4f),
                start = Offset(leftX + 34.dp.toPx(), midY),
                end = Offset(rightX - 34.dp.toPx(), midY),
                strokeWidth = 3.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), -progress * 48f)
            )

            // Travelling glowing packet dot
            val packetX = (leftX + 34.dp.toPx()) +
                ((rightX - 34.dp.toPx()) - (leftX + 34.dp.toPx())) * progress
            drawCircle(
                color = primary.copy(alpha = 0.25f),
                radius = 12.dp.toPx(),
                center = Offset(packetX, midY)
            )
            drawCircle(
                color = primary,
                radius = 6.dp.toPx(),
                center = Offset(packetX, midY)
            )

            // Stylized phone node on the left
            drawRoundRect(
                color = surfaceVariant,
                topLeft = Offset(leftX - 28.dp.toPx(), midY - 46.dp.toPx()),
                size = Size(56.dp.toPx(), 92.dp.toPx()),
                cornerRadius = CornerRadius(12.dp.toPx())
            )
            drawRoundRect(
                color = primary,
                topLeft = Offset(leftX - 28.dp.toPx(), midY - 46.dp.toPx()),
                size = Size(56.dp.toPx(), 92.dp.toPx()),
                cornerRadius = CornerRadius(12.dp.toPx()),
                style = Stroke(width = 2.5.dp.toPx())
            )
            // Notification bar inside phone
            drawRoundRect(
                color = primary.copy(alpha = 0.8f),
                topLeft = Offset(leftX - 20.dp.toPx(), midY - 26.dp.toPx()),
                size = Size(40.dp.toPx(), 16.dp.toPx()),
                cornerRadius = CornerRadius(4.dp.toPx())
            )

            // Stylized watch node on the right
            drawCircle(
                color = surfaceVariant,
                radius = 36.dp.toPx(),
                center = Offset(rightX, midY)
            )
            drawCircle(
                color = secondary,
                radius = 36.dp.toPx(),
                center = Offset(rightX, midY),
                style = Stroke(width = 2.5.dp.toPx())
            )
            drawCircle(
                color = secondary.copy(alpha = 0.8f),
                radius = 12.dp.toPx(),
                center = Offset(rightX, midY)
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
        StepBadge(stringResource(id = R.string.onboarding_step_2_badge))
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = stringResource(id = R.string.onboarding_step_2_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(id = R.string.onboarding_step_2_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun OnboardingCustomizePage(
    settings: AppSettings,
    onSelectThreshold: (Int) -> Unit,
    onSelectHapticPattern: (HapticPattern) -> Unit
) {
    val selectedThreshold = if (!settings.alertEnabled || settings.alertThreshold <= 0) {
        0
    } else {
        settings.alertThreshold
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        HapticWaveformPreview(pattern = settings.hapticPattern)

        Spacer(modifier = Modifier.height(16.dp))
        StepBadge(stringResource(id = R.string.onboarding_step_3_badge))
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(id = R.string.onboarding_step_3_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(id = R.string.onboarding_step_3_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(16.dp))

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(id = R.string.alert_settings_subtitle),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                val thresholdOptions = listOf(
                    1 to stringResource(id = R.string.threshold_1_stop),
                    2 to stringResource(id = R.string.threshold_2_stops),
                    3 to stringResource(id = R.string.threshold_3_stops),
                    0 to stringResource(id = R.string.threshold_disabled)
                )
                thresholdOptions.chunked(2).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { (value, label) ->
                            val isSelected = selectedThreshold == value
                            if (isSelected) {
                                Button(
                                    onClick = { onSelectThreshold(value) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(text = label, maxLines = 1)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onSelectThreshold(value) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(text = label, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = stringResource(id = R.string.haptic_pattern_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                val patternOptions = listOf(
                    HapticPattern.GENTLE to stringResource(id = R.string.haptic_gentle),
                    HapticPattern.STANDARD to stringResource(id = R.string.haptic_standard),
                    HapticPattern.STRONG to stringResource(id = R.string.haptic_strong),
                    HapticPattern.CONTINUOUS to stringResource(id = R.string.haptic_continuous)
                )
                patternOptions.chunked(2).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { (pattern, label) ->
                            val isSelected = settings.hapticPattern == pattern
                            if (isSelected) {
                                Button(
                                    onClick = { onSelectHapticPattern(pattern) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(text = label, maxLines = 1)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onSelectHapticPattern(pattern) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(text = label, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HapticWaveformPreview(pattern: HapticPattern) {
    val infiniteTransition = rememberInfiniteTransition(label = "hapticWave")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (pattern) {
                    HapticPattern.GENTLE -> 1800
                    HapticPattern.STANDARD -> 1300
                    HapticPattern.STRONG -> 950
                    HapticPattern.CONTINUOUS -> 1100
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )
    val primary = MaterialTheme.colorScheme.primary
    val container = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(76.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(container),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            val barCount = 18
            val spacing = size.width / barCount
            val barWidth = spacing * 0.48f
            val midY = size.height / 2f

            for (i in 0 until barCount) {
                val normalized = i.toFloat() / (barCount - 1)
                val envelope = sin(normalized * PI).toFloat()
                val rawHeight = when (pattern) {
                    HapticPattern.GENTLE -> 0.25f + 0.35f * envelope * ((sin(phase + i * 0.45f) + 1f) / 2f)
                    HapticPattern.STANDARD -> 0.22f + 0.62f * envelope * ((sin(phase + i * 0.7f) + 1f) / 2f)
                    HapticPattern.STRONG -> 0.28f + 0.72f * ((sin(phase * 1.5f + i * 0.9f) + 1f) / 2f)
                    HapticPattern.CONTINUOUS -> 0.65f + 0.25f * sin(phase + i * 0.25f)
                }.coerceIn(0.15f, 1f)

                val barHeight = size.height * rawHeight
                val left = i * spacing + (spacing - barWidth) / 2f
                drawRoundRect(
                    color = primary.copy(alpha = 0.45f + 0.55f * rawHeight),
                    topLeft = Offset(left, midY - barHeight / 2f),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f)
                )
            }
        }
    }
}

@Composable
private fun OnboardingSetupPage(
    isNotificationAccessGranted: Boolean,
    isBatteryOptimizationIgnored: Boolean,
    onOpenNotificationSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Notifications,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        StepBadge(stringResource(id = R.string.onboarding_step_4_badge))
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(id = R.string.onboarding_step_4_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(id = R.string.onboarding_step_4_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(20.dp))

        OnboardingPermissionRow(
            title = stringResource(id = R.string.diagnostic_nlss_label),
            status = stringResource(
                id = if (isNotificationAccessGranted) R.string.permission_granted else R.string.permission_missing
            ),
            isDone = isNotificationAccessGranted,
            onConfigure = onOpenNotificationSettings
        )
        Spacer(modifier = Modifier.height(10.dp))
        OnboardingPermissionRow(
            title = stringResource(id = R.string.diagnostic_battery_label),
            status = stringResource(
                id = if (isBatteryOptimizationIgnored) {
                    R.string.diagnostic_battery_unrestricted
                } else {
                    R.string.diagnostic_battery_optimized
                }
            ),
            isDone = isBatteryOptimizationIgnored,
            onConfigure = onOpenBatterySettings
        )
    }
}

@Composable
private fun OnboardingPermissionRow(
    title: String,
    status: String,
    isDone: Boolean,
    onConfigure: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isDone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }
            if (isDone) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            } else {
                OutlinedButton(onClick = onConfigure) {
                    Text(text = stringResource(id = R.string.diagnostic_fix_button))
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OnboardingPreview() {
    MapsCOMSTheme {
        OnboardingScreen(
            uiState = SettingsUiState(isOnboardingCompleted = false),
            onSelectThreshold = {},
            onSelectHapticPattern = {},
            onOpenNotificationSettings = {},
            onOpenBatterySettings = {},
            onComplete = {}
        )
    }
}
