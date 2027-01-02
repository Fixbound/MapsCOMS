package com.mapscoms.wear.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CompactChip
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.shared.model.TransitLegPhase
import com.mapscoms.shared.model.TransitLineColors
import com.mapscoms.wear.R

private val PureBlack = Color(0xFF000000)
private val MutedText = Color(0xFFB0B8C1)
private val LabelText = Color(0xFF8A94A0)
private val TransitBlue = Color(0xFF38BDF8)
private val BadgeSurface = Color(0xFF1E293B)
private val AmberAlert = Color(0xFFFFB300)
private val AmberSurface = Color(0xFF2B1D00)
private val EmeraldSuccess = Color(0xFF34D399)
private val DismissSurface = Color(0xFF1F2937)

/**
 * Stateful Wear OS screen observing [NavigationViewModel].
 */
@Composable
fun NavigationScreen(
    viewModel: NavigationViewModel = viewModel(),
    isAmbient: Boolean = false,
    ambientTimeText: String = "",
    ambientBurnInTick: Int = 0,
    onCloseApp: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    MaterialTheme {
        NavigationContent(
            state = uiState,
            onDismiss = viewModel::dismiss,
            onCloseApp = onCloseApp,
            isAmbient = isAmbient,
            ambientTimeText = ambientTimeText,
            ambientBurnInTick = ambientBurnInTick,
            modifier = modifier
        )
    }
}

/**
 * Stateless Wear OS navigation view rendering all four navigation states on a pure black background.
 */
@Composable
fun NavigationContent(
    state: NavigationUiState,
    onDismiss: () -> Unit,
    onCloseApp: () -> Unit = {},
    isAmbient: Boolean = false,
    ambientTimeText: String = "",
    ambientBurnInTick: Int = 0,
    modifier: Modifier = Modifier
) {
    if (isAmbient) {
        AmbientModeContent(
            state = state,
            timeText = ambientTimeText,
            burnInTick = ambientBurnInTick
        )
        return
    }

    val scrollState = rememberScrollState()
    val containerModifier = modifier
        .fillMaxSize()
        .background(PureBlack)
        .let { base ->
            if (state is NavigationUiState.DestinationReached) {
                base.clickable(onClick = onDismiss)
            } else {
                base
            }
        }

    val activeData = when (state) {
        is NavigationUiState.Active -> state.data
        is NavigationUiState.Alert -> state.data
        else -> null
    }
    LaunchedEffect(activeData?.legPhase, activeData?.currentStopIndex, activeData?.currentStop) {
        if (activeData != null && activeData.legPhase == TransitLegPhase.RIDING && activeData.currentStopIndex > 1) {
            val targetPx = ((activeData.currentStopIndex - 1) * 52).coerceAtMost(scrollState.maxValue)
            scrollState.animateScrollTo(targetPx)
        } else {
            scrollState.scrollTo(0)
        }
    }

    Box(
        modifier = containerModifier,
        contentAlignment = Alignment.Center
    ) {
        if (activeData != null) {
            val isAlert = state is NavigationUiState.Alert
            val lineColor = remember(activeData.routeColorArgb, activeData.routeLine) {
                Color(activeData.routeColorArgb ?: TransitLineColors.resolveRouteColorArgb(activeData.routeLine))
            }
            when (activeData.legPhase) {
                TransitLegPhase.WALKING -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(horizontal = 24.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        WalkingLegContent(data = activeData, lineColor = lineColor)
                        Spacer(modifier = Modifier.height(14.dp))
                        CloseAppChip(onClick = onCloseApp)
                    }
                }
                TransitLegPhase.BOARDING -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(horizontal = 24.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        BoardingLegContent(data = activeData, lineColor = lineColor)
                        Spacer(modifier = Modifier.height(14.dp))
                        CloseAppChip(onClick = onCloseApp)
                    }
                }
                TransitLegPhase.RIDING -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                top = 16.dp,
                                bottom = 8.dp,
                                start = 18.dp,
                                end = 18.dp
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        StickyTimelineHeader(
                            data = activeData,
                            lineColor = lineColor,
                            isAlert = isAlert
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.76f)
                                .height(1.dp)
                                .background((if (isAlert) AmberAlert else lineColor).copy(alpha = 0.3f))
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(scrollState)
                                .padding(start = 12.dp, end = 8.dp, bottom = 32.dp)
                        ) {
                            TransitTimelineSection(
                                data = activeData,
                                lineColor = lineColor,
                                isAlert = isAlert
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                CloseAppChip(onClick = onCloseApp)
                            }
                        }
                    }
                }
                TransitLegPhase.TRANSFER -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(horizontal = 24.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        TransferLegContent(data = activeData, lineColor = lineColor)
                        Spacer(modifier = Modifier.height(14.dp))
                        CloseAppChip(onClick = onCloseApp)
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 24.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                when (state) {
                    is NavigationUiState.Idle -> IdleContent(onCloseApp = onCloseApp)
                    is NavigationUiState.DestinationReached -> DestinationReachedContent(
                        destinationStop = state.destinationStop,
                        onDismiss = onDismiss,
                        onCloseApp = onCloseApp
                    )
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun IdleContent(onCloseApp: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        TransitBusIcon(color = TransitBlue, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(id = R.string.wear_transit_label),
            color = TransitBlue,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
    Spacer(modifier = Modifier.height(10.dp))
    Text(
        text = stringResource(id = R.string.wear_no_navigation),
        color = Color.White,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = stringResource(id = R.string.wear_start_in_maps),
        color = MutedText,
        fontSize = 14.sp,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(12.dp))
    CloseAppChip(onClick = onCloseApp)
}

@Composable
private fun CloseAppChip(onClick: () -> Unit) {
    CompactChip(
        onClick = onClick,
        label = {
            Text(
                text = stringResource(id = R.string.wear_close_app),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White
            )
        },
        colors = ChipDefaults.secondaryChipColors(
            backgroundColor = DismissSurface,
            contentColor = Color.White
        )
    )
}

@Composable
private fun StickyTimelineHeader(
    data: TransitData,
    lineColor: Color,
    isAlert: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Line 1: [RouteBadge] · X min (narrow centered in top arc)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            data.routeLine?.takeIf { it.isNotBlank() }?.let { route ->
                RouteBadge(
                    routeLine = route,
                    backgroundColor = lineColor,
                    compact = true
                )
            } ?: TransitBusIcon(color = lineColor, modifier = Modifier.size(14.dp))

            data.etaMinutes?.let { eta ->
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "· $eta min",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }

        // Line 2: Remaining stops (centered wider lower down)
        val stopsLabel = when {
            data.remainingStops == 1 -> stringResource(id = R.string.wear_one_stop_left)
            data.remainingStops > 1 -> stringResource(id = R.string.wear_n_stops_left, data.remainingStops)
            data.remainingStops == 0 -> stringResource(id = R.string.wear_arriving)
            else -> stringResource(id = R.string.wear_in_transit)
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = stopsLabel,
            color = if (isAlert) AmberAlert else lineColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        // Stalled indicator pill
        if (data.isStalled) {
            val stalledMin = (data.stalledDurationSeconds / 60).coerceAtLeast(1)
            Spacer(modifier = Modifier.height(3.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(AmberSurface)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = stringResource(id = R.string.wear_delayed_pill, stalledMin),
                    color = AmberAlert,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Generic countdown destination subtitle
        if (data.isGenericCountdown) {
            val destName = TransitLineColors.shortenStopName(data.destinationStop ?: data.nextStop)
            if (!destName.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(id = R.string.wear_getting_off_at, destName),
                    color = LabelText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Line 3: Alert explanation pill when approaching/next stop
        if (isAlert) {
            val alertBannerText = if (data.remainingStops == 1) {
                stringResource(id = R.string.wear_alert_next_banner)
            } else {
                stringResource(id = R.string.wear_alert_prepare_banner)
            }
            Spacer(modifier = Modifier.height(3.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(AmberSurface)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = alertBannerText,
                    color = AmberAlert,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun WalkingLegContent(
    data: TransitData,
    lineColor: Color
) {
    val isWalkToDestination = data.remainingStops == 0 ||
        (!data.destinationStop.isNullOrBlank() &&
            (data.destinationStop.equals(data.nextStop, ignoreCase = true) ||
                data.destinationStop.equals(data.currentStop, ignoreCase = true)))
    val titleText = if (isWalkToDestination) {
        stringResource(id = R.string.wear_walk_to_destination)
    } else {
        stringResource(id = R.string.wear_walk_to_stop)
    }

    Text(
        text = titleText,
        color = TransitBlue,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(8.dp))
    val stopName = TransitLineColors.shortenStopName(
        data.destinationStop?.takeIf { isWalkToDestination && it.isNotBlank() }
            ?: data.nextStop?.takeIf { it.isNotBlank() }
            ?: data.currentStop?.takeIf { it.isNotBlank() }
    ) ?: if (isWalkToDestination) {
        stringResource(id = R.string.wear_destination_label)
    } else {
        stringResource(id = R.string.wear_stop_label)
    }
    Text(
        text = stopName,
        color = Color.White,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth()
    )
    if (!data.routeLine.isNullOrBlank() || data.etaMinutes != null) {
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            data.routeLine?.takeIf { it.isNotBlank() }?.let { route ->
                RouteBadge(routeLine = route, backgroundColor = lineColor)
                Spacer(modifier = Modifier.width(6.dp))
            }
            data.etaMinutes?.let { eta ->
                val walkEtaText = if (data.routeLine.isNullOrBlank() || isWalkToDestination) {
                    stringResource(id = R.string.wear_walk_min, eta)
                } else {
                    stringResource(id = R.string.wear_departs_in, eta)
                }
                Text(
                    text = walkEtaText,
                    color = lineColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun BoardingLegContent(
    data: TransitData,
    lineColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(id = R.string.wear_board_label),
            color = MutedText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
        data.routeLine?.takeIf { it.isNotBlank() }?.let { route ->
            Spacer(modifier = Modifier.width(6.dp))
            RouteBadge(routeLine = route, backgroundColor = lineColor)
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = TransitLineColors.shortenStopName(data.nextStop)?.takeIf { it.isNotBlank() }
            ?: stringResource(id = R.string.wear_at_station),
        color = Color.White,
        fontSize = 17.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth()
    )
    data.currentStop?.takeIf { it.isNotBlank() }?.let { origin ->
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(
                id = R.string.wear_from_prefix,
                TransitLineColors.shortenStopName(origin) ?: origin
            ),
            color = MutedText,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
    data.etaMinutes?.let { eta ->
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(id = R.string.wear_departs_in, eta),
            color = lineColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun TransferLegContent(
    data: TransitData,
    lineColor: Color
) {
    Text(
        text = stringResource(id = R.string.wear_transfer_generic),
        color = TransitBlue,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(6.dp))

    val transferStation = TransitLineColors.shortenStopName(
        data.transferStop?.takeIf { it.isNotBlank() }
            ?: data.currentStop?.takeIf { it.isNotBlank() }
            ?: data.nextStop?.takeIf { it.isNotBlank() }
    ) ?: stringResource(id = R.string.wear_transfer_station_fallback)

    Text(
        text = transferStation,
        color = Color.White,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth()
    )

    Spacer(modifier = Modifier.height(10.dp))

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        data.transferLine?.takeIf { it.isNotBlank() }?.let { line ->
            val transferColor = remember(data.transferLineColorArgb) {
                Color(data.transferLineColorArgb ?: TransitLineColors.resolveRouteColorArgb(line))
            }
            RouteBadge(routeLine = line, backgroundColor = transferColor)
            Spacer(modifier = Modifier.width(6.dp))
        }

        data.transferEtaMinutes?.let { eta ->
            Text(
                text = stringResource(id = R.string.wear_departs_in, eta),
                color = lineColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun AmbientModeContent(
    state: NavigationUiState,
    timeText: String = "",
    burnInTick: Int = 0
) {
    val burnInOffset = when (burnInTick % 4) {
        1 -> IntOffset(x = 3, y = 2)
        2 -> IntOffset(x = 0, y = 4)
        3 -> IntOffset(x = -3, y = 2)
        else -> IntOffset.Zero
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .offset { burnInOffset }
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (timeText.isNotBlank()) {
                Text(
                    text = timeText,
                    color = Color(0xFFD0D5DC),
                    fontSize = if (state is NavigationUiState.Idle) 28.sp else 20.sp,
                    fontWeight = FontWeight.Light,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(if (state is NavigationUiState.Idle) 8.dp else 6.dp))
            }

            when (state) {
                is NavigationUiState.Active,
                is NavigationUiState.Alert -> {
                    val data = if (state is NavigationUiState.Active) state.data else (state as NavigationUiState.Alert).data
                    val isAlert = state is NavigationUiState.Alert

                    data.routeLine?.takeIf { it.isNotBlank() }?.let { route ->
                        Text(
                            text = route,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                    }

                    val stopsLabel = when {
                        isAlert && data.remainingStops == 1 -> stringResource(id = R.string.wear_alert_next_banner)
                        isAlert -> stringResource(id = R.string.wear_alert_prepare_banner)
                        data.remainingStops == 1 -> stringResource(id = R.string.wear_one_stop_left)
                        data.remainingStops > 1 -> stringResource(id = R.string.wear_n_stops_left, data.remainingStops)
                        data.remainingStops == 0 -> stringResource(id = R.string.wear_arriving)
                        else -> stringResource(id = R.string.wear_in_transit)
                    }
                    Text(
                        text = stopsLabel,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )

                    val dest = TransitLineColors.shortenStopName(data.destinationStop ?: data.nextStop)
                    if (!dest.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = dest,
                            color = MutedText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    data.etaMinutes?.let { eta ->
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "$eta min",
                            color = LabelText,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                is NavigationUiState.DestinationReached -> {
                    Text(
                        text = stringResource(id = R.string.wear_tile_arrived),
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    val dest = TransitLineColors.shortenStopName(state.destinationStop)
                    if (!dest.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = dest,
                            color = MutedText,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                    }
                }
                is NavigationUiState.Idle -> {
                    Text(
                        text = stringResource(id = R.string.app_name),
                        color = MutedText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(id = R.string.wear_no_navigation),
                        color = LabelText,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun DestinationReachedContent(
    destinationStop: String?,
    onDismiss: () -> Unit,
    onCloseApp: () -> Unit
) {
    Text(
        text = stringResource(id = R.string.wear_arrived_title),
        color = EmeraldSuccess,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = TransitLineColors.shortenStopName(destinationStop)?.takeIf { it.isNotBlank() }
            ?: stringResource(id = R.string.wear_destination_fallback),
        color = Color.White,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = stringResource(id = R.string.wear_trip_complete),
        color = MutedText,
        fontSize = 14.sp,
        textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(10.dp))
    CloseAppChip(onClick = onCloseApp)
}

@Composable
private fun TransitTimelineSection(
    data: TransitData,
    lineColor: Color,
    isAlert: Boolean
) {
    val stops = remember(data.stops, data.currentStop, data.nextStop, data.destinationStop) {
        buildTimelineStops(data)
    }
    if (stops.isEmpty()) {
        StopSection(
            currentStop = data.currentStop,
            nextStop = data.nextStop,
            destinationStop = data.destinationStop
        )
        return
    }
    val currentIndex = remember(data.currentStopIndex, data.currentStop, stops) {
        resolveCurrentIndex(data, stops)
    }

    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        stops.forEachIndexed { index, stopName ->
            val isFirst = index == 0
            val isLast = index == stops.lastIndex
            val isPassed = index < currentIndex
            val isCurrent = index == currentIndex
            val isNext = index == currentIndex + 1

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Canvas(
                    modifier = Modifier
                        .width(24.dp)
                        .fillMaxHeight()
                ) {
                    val centerX = size.width / 2f
                    val centerY = size.height / 2f
                    val barWidth = 6.dp.toPx()
                    val upcomingRailColor = lineColor.copy(alpha = 0.25f)

                    if (!isFirst) {
                        val topColor = if (index <= currentIndex) lineColor else upcomingRailColor
                        drawRect(
                            color = topColor,
                            topLeft = Offset(centerX - barWidth / 2f, 0f),
                            size = Size(barWidth, centerY)
                        )
                    }

                    if (!isLast) {
                        val bottomColor = if (index < currentIndex) lineColor else upcomingRailColor
                        drawRect(
                            color = bottomColor,
                            topLeft = Offset(centerX - barWidth / 2f, centerY),
                            size = Size(barWidth, size.height - centerY)
                        )
                    }

                    when {
                        isCurrent -> {
                            val outerColor = if (isAlert) AmberAlert else lineColor
                            drawCircle(
                                color = outerColor,
                                radius = 7.dp.toPx(),
                                center = Offset(centerX, centerY)
                            )
                            drawCircle(
                                color = Color.White,
                                radius = 3.8.dp.toPx(),
                                center = Offset(centerX, centerY)
                            )
                        }
                        isPassed -> {
                            drawCircle(
                                color = lineColor,
                                radius = 4.5.dp.toPx(),
                                center = Offset(centerX, centerY)
                            )
                            drawCircle(
                                color = Color.White,
                                radius = 1.8.dp.toPx(),
                                center = Offset(centerX, centerY)
                            )
                        }
                        isLast -> {
                            drawCircle(
                                color = lineColor,
                                radius = 6.dp.toPx(),
                                center = Offset(centerX, centerY)
                            )
                            drawCircle(
                                color = Color.White,
                                radius = 3.dp.toPx(),
                                center = Offset(centerX, centerY)
                            )
                        }
                        else -> {
                            drawCircle(
                                color = lineColor.copy(alpha = 0.45f),
                                radius = 4.dp.toPx(),
                                center = Offset(centerX, centerY)
                            )
                            drawCircle(
                                color = PureBlack,
                                radius = 2.dp.toPx(),
                                center = Offset(centerX, centerY)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 4.dp)
                ) {
                    val textColor = when {
                        isCurrent && isLast -> EmeraldSuccess
                        isCurrent -> Color.White
                        isLast -> Color.White
                        isPassed -> MutedText.copy(alpha = 0.65f)
                        isNext -> Color.White.copy(alpha = 0.92f)
                        else -> MutedText
                    }
                    val fontSize = when {
                        isCurrent -> 16.sp
                        isLast -> 15.sp
                        isNext -> 14.sp
                        else -> 13.sp
                    }
                    val fontWeight = when {
                        isCurrent || isLast -> FontWeight.Bold
                        isNext -> FontWeight.SemiBold
                        else -> FontWeight.Normal
                    }
                    Text(
                        text = TransitLineColors.shortenStopName(stopName) ?: stopName,
                        color = textColor,
                        fontSize = fontSize,
                        fontWeight = fontWeight,
                        maxLines = if (isCurrent) 2 else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isCurrent) {
                        val subtitle = when {
                            isAlert && data.remainingStops == 1 -> {
                                val target = TransitLineColors.shortenStopName(
                                    data.nextStop ?: data.destinationStop,
                                )
                                if (!target.isNullOrBlank()) {
                                    stringResource(id = R.string.wear_alert_next_subtitle, target)
                                } else {
                                    stringResource(id = R.string.wear_alert_next_banner)
                                }
                            }
                            isAlert -> {
                                val nextPart = TransitLineColors.shortenStopName(data.nextStop)
                                    ?.takeIf { it.isNotBlank() }
                                if (nextPart != null) {
                                    stringResource(id = R.string.wear_alert_prepare_subtitle, nextPart)
                                } else {
                                    stringResource(id = R.string.wear_alert_prepare_subtitle_plain)
                                }
                            }
                            !data.nextStop.isNullOrBlank() && !isLast ->
                                stringResource(
                                    id = R.string.wear_next_prefix,
                                    TransitLineColors.shortenStopName(data.nextStop) ?: data.nextStop ?: ""
                                )
                            else -> stringResource(id = R.string.wear_current_station)
                        }
                        Text(
                            text = subtitle,
                            color = if (isAlert) AmberAlert else lineColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private fun buildTimelineStops(data: TransitData): List<String> {
    if (data.stops.isNotEmpty()) return data.stops
    return listOfNotNull(
        data.currentStop?.takeIf { it.isNotBlank() },
        data.nextStop?.takeIf { it.isNotBlank() },
        data.destinationStop?.takeIf { it.isNotBlank() }
    ).distinct()
}

private fun resolveCurrentIndex(data: TransitData, stops: List<String>): Int {
    if (data.stops.isNotEmpty() && data.currentStopIndex in stops.indices) {
        return data.currentStopIndex
    }
    val current = data.currentStop?.takeIf { it.isNotBlank() }
    if (current != null) {
        val idx = stops.indexOfFirst { it.equals(current, ignoreCase = true) }
        if (idx >= 0) return idx
    }
    return 0
}

@Composable
private fun StopSection(
    currentStop: String?,
    nextStop: String?,
    destinationStop: String? = null
) {
    val shortenedCurrent = TransitLineColors.shortenStopName(currentStop)?.takeIf { it.isNotBlank() }
    val shortenedDest = TransitLineColors.shortenStopName(destinationStop)?.takeIf { it.isNotBlank() }
    val primaryLabel = when {
        shortenedCurrent != null -> stringResource(id = R.string.wear_current_label)
        shortenedDest != null -> stringResource(id = R.string.wear_destination_colon)
        else -> stringResource(id = R.string.wear_transit_colon)
    }
    val primaryValue = shortenedCurrent ?: shortenedDest ?: stringResource(id = R.string.wear_in_transit)

    Text(
        text = primaryLabel,
        color = LabelText,
        fontSize = 14.sp,
        textAlign = TextAlign.Center
    )
    Text(
        text = primaryValue,
        color = Color.White,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth()
    )
    if (!nextStop.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(
                id = R.string.wear_next_prefix,
                TransitLineColors.shortenStopName(nextStop) ?: nextStop
            ),
            color = MutedText,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun RouteBadge(
    routeLine: String,
    backgroundColor: Color = BadgeSurface,
    compact: Boolean = false
) {
    val contentColor = if (backgroundColor.luminance() > 0.6f) Color.Black else Color.White
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(if (compact) 6.dp else 8.dp))
            .background(backgroundColor)
            .padding(
                horizontal = if (compact) 6.dp else 7.dp,
                vertical = if (compact) 1.dp else 2.dp
            )
    ) {
        Text(
            text = routeLine,
            color = contentColor,
            fontSize = if (compact) 12.sp else 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun TransitBusIcon(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Bus body
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.14f, h * 0.1f),
            size = Size(w * 0.72f, h * 0.68f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
        )
        // Windshield
        drawRoundRect(
            color = PureBlack,
            topLeft = Offset(w * 0.24f, h * 0.22f),
            size = Size(w * 0.52f, h * 0.26f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
        )
        // Headlights
        drawCircle(
            color = PureBlack,
            radius = w * 0.07f,
            center = Offset(w * 0.30f, h * 0.62f)
        )
        drawCircle(
            color = PureBlack,
            radius = w * 0.07f,
            center = Offset(w * 0.70f, h * 0.62f)
        )
        // Wheels
        drawRect(
            color = color,
            topLeft = Offset(w * 0.22f, h * 0.78f),
            size = Size(w * 0.14f, h * 0.12f)
        )
        drawRect(
            color = color,
            topLeft = Offset(w * 0.64f, h * 0.78f),
            size = Size(w * 0.14f, h * 0.12f)
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
fun NavigationIdlePreview() {
    MaterialTheme {
        NavigationContent(
            state = NavigationUiState.Idle,
            onDismiss = {}
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
fun NavigationActivePreview() {
    MaterialTheme {
        NavigationContent(
            state = NavigationUiState.Active(
                TransitData(
                    routeLine = "C-1",
                    currentStop = "María Zambrano",
                    nextStop = "Plaza de la Amistad",
                    remainingStops = 4,
                    etaMinutes = 12,
                    status = NavigationStatus.NAVIGATING
                )
            ),
            onDismiss = {}
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
fun NavigationAlertPreview() {
    MaterialTheme {
        NavigationContent(
            state = NavigationUiState.Alert(
                TransitData(
                    routeLine = "C-1",
                    currentStop = "María Zambrano",
                    nextStop = "Plaza de la Amistad",
                    remainingStops = 2,
                    etaMinutes = 5,
                    isAlightWarning = true,
                    status = NavigationStatus.NAVIGATING
                )
            ),
            onDismiss = {}
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
fun NavigationDestinationReachedPreview() {
    MaterialTheme {
        NavigationContent(
            state = NavigationUiState.DestinationReached(
                destinationStop = "Plaza de la Amistad"
            ),
            onDismiss = {}
        )
    }
}
