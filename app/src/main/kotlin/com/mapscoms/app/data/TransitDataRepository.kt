package com.mapscoms.app.data

import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.shared.model.TransitLegPhase
import com.mapscoms.shared.model.TransitLineColors
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Singleton
class TransitDataRepository(
    private val scope: CoroutineScope? = null,
    private val timeProvider: () -> Long = { System.currentTimeMillis() }
) {
    @Inject
    constructor() : this(scope = null, timeProvider = { System.currentTimeMillis() })

    private val _transitData = MutableStateFlow<TransitData?>(null)
    val transitData: StateFlow<TransitData?> = _transitData.asStateFlow()

    private val _isSimulating = MutableStateFlow(false)
    val isSimulating: StateFlow<Boolean> = _isSimulating.asStateFlow()

    private val timelineLock = Any()
    private var activeRouteLine: String? = null
    private var activeRouteColorArgb: Int? = null
    private var boardingOriginStop: String? = null
    private var lastLegPhase: TransitLegPhase? = null
    private val visitedStops = mutableListOf<String>()

    private var lastNotificationTimestamp: Long = 0L
    private var stallTickerJob: Job? = null

    fun setSimulating(simulating: Boolean) {
        _isSimulating.value = simulating
    }

    fun hasSemanticChange(newData: TransitData): Boolean {
        val current = _transitData.value ?: return true
        return newData.copy(timestamp = 0L, isStalled = false, stalledDurationSeconds = 0L) !=
            current.copy(timestamp = 0L, isStalled = false, stalledDurationSeconds = 0L)
    }

    fun enrichWithTimeline(newData: TransitData): TransitData = synchronized(timelineLock) {
        val color = newData.routeColorArgb
            ?: TransitLineColors.resolveRouteColorArgb(newData.routeLine)

        val transferColor = newData.transferLineColorArgb
            ?: newData.transferLine?.let { TransitLineColors.resolveRouteColorArgb(it) }

        if (newData.stops.isNotEmpty()) {
            val idx = if (newData.currentStopIndex in newData.stops.indices) {
                newData.currentStopIndex
            } else {
                TransitLineColors.findMatchingStopIndex(newData.stops, newData.currentStop)
                    .coerceAtLeast(0)
            }
            return@synchronized newData.copy(
                routeColorArgb = color,
                transferLineColorArgb = transferColor,
                currentStopIndex = idx,
                isGenericCountdown = false
            )
        }

        if (newData.status != NavigationStatus.NAVIGATING && newData.status != NavigationStatus.ARRIVED) {
            return@synchronized newData.copy(
                routeColorArgb = color,
                transferLineColorArgb = transferColor
            )
        }

        if (newData.status == NavigationStatus.IDLE || newData.status == NavigationStatus.ARRIVED) {
            visitedStops.clear()
            activeRouteLine = null
            activeRouteColorArgb = null
            boardingOriginStop = null
            lastLegPhase = null
            return@synchronized newData.copy(
                routeColorArgb = color,
                transferLineColorArgb = transferColor,
            )
        }

        // Clean reset of visited stops when transitioning between stages (TRANSFER, WALKING, BOARDING)
        if (newData.legPhase in setOf(TransitLegPhase.TRANSFER, TransitLegPhase.WALKING, TransitLegPhase.BOARDING)) {
            visitedStops.clear()
            val explicitLine = (newData.routeLine ?: newData.transferLine)?.takeIf { it.isNotBlank() }
            if (explicitLine != null) {
                activeRouteLine = explicitLine
                activeRouteColorArgb = color ?: transferColor ?: TransitLineColors.resolveRouteColorArgb(explicitLine)
            } else if (lastLegPhase == TransitLegPhase.RIDING || newData.destinationStop != null) {
                activeRouteLine = null
                activeRouteColorArgb = null
            }
            boardingOriginStop = if (newData.destinationStop == null) {
                (newData.transferStop ?: newData.nextStop)?.takeIf { it.isNotBlank() }
                    ?: boardingOriginStop
            } else {
                null
            }
            lastLegPhase = newData.legPhase
            return@synchronized newData.copy(
                routeColorArgb = color,
                transferLineColorArgb = transferColor,
                stops = emptyList(),
                currentStopIndex = -1,
                isGenericCountdown = false
            )
        }

        val incomingLine = newData.routeLine?.takeIf { it.isNotBlank() }
        if (incomingLine != null && !incomingLine.equals(activeRouteLine, ignoreCase = true)) {
            visitedStops.clear()
            activeRouteLine = incomingLine
            activeRouteColorArgb = color ?: TransitLineColors.resolveRouteColorArgb(incomingLine)
        } else if (incomingLine != null && color != null) {
            activeRouteColorArgb = color
        }
        lastLegPhase = newData.legPhase

        val currentStop = newData.currentStop?.takeIf { it.isNotBlank() }
        if (currentStop != null && !visitedStops.lastOrNull().equals(currentStop, ignoreCase = true)) {
            visitedStops.add(currentStop)
        }

        val originStop = visitedStops.firstOrNull() ?: currentStop ?: boardingOriginStop
        val targetDest = newData.destinationStop ?: newData.nextStop
        val resolvedSubte = TransitLineColors.resolveSubteStopsByRemainingCount(
            routeLine = activeRouteLine,
            originStop = originStop,
            destinationStop = targetDest,
            remainingStops = newData.remainingStops,
        )
        val effectiveRouteLine = resolvedSubte?.first ?: activeRouteLine ?: newData.routeLine
        val subteStops = resolvedSubte?.second.orEmpty()
        val effectiveColor = color
            ?: resolvedSubte?.first?.let(TransitLineColors::resolveRouteColorArgb)
            ?: activeRouteColorArgb
        if (effectiveRouteLine != null) {
            activeRouteLine = effectiveRouteLine
            if (effectiveColor != null) {
                activeRouteColorArgb = effectiveColor
            }
        }

        if (subteStops.isNotEmpty()) {
            val idx = when {
                currentStop != null ->
                    TransitLineColors.findMatchingStopIndex(subteStops, currentStop)
                        .coerceAtLeast(0)
                newData.remainingStops >= 0 ->
                    (subteStops.lastIndex - newData.remainingStops)
                        .coerceIn(0, subteStops.lastIndex)
                else -> 0
            }
            val inferredCurrent = currentStop ?: subteStops[idx]
            val inferredNext = if (currentStop != null) {
                newData.nextStop ?: subteStops.getOrNull(idx + 1)
            } else {
                subteStops.getOrNull(idx + 1) ?: newData.nextStop
            }
            val resolvedDest = newData.destinationStop ?: subteStops.lastOrNull()
            return@synchronized newData.copy(
                routeLine = effectiveRouteLine,
                currentStop = inferredCurrent,
                nextStop = inferredNext,
                destinationStop = resolvedDest,
                routeColorArgb = effectiveColor,
                transferLineColorArgb = transferColor,
                stops = subteStops,
                currentStopIndex = idx,
                isGenericCountdown = false
            )
        }

        // Generic countdown timeline fallback when explicit station lists are unavailable
        if (newData.remainingStops > 0) {
            val countdown = mutableListOf<String>()
            val startLabel = currentStop ?: visitedStops.firstOrNull() ?: "En viaje"
            countdown.add(startLabel)

            val rawNext = newData.nextStop?.takeIf { it.isNotBlank() }
            val dest = newData.destinationStop?.takeIf { it.isNotBlank() }
                ?: rawNext
                ?: "Destino final"
            val hasDistinctNextStop = rawNext != null && !rawNext.equals(dest, ignoreCase = true)

            if (newData.remainingStops == 1) {
                val nextLabel = rawNext ?: dest
                countdown.add(nextLabel)
                if (!nextLabel.equals(dest, ignoreCase = true)) {
                    countdown.add(dest)
                }
            } else {
                val nextLabel = rawNext ?: "Próxima parada"
                countdown.add(nextLabel)
                for (i in 2 until newData.remainingStops) {
                    countdown.add("En $i paradas")
                }
                countdown.add(dest)
            }

            val sanitizedNext = when {
                hasDistinctNextStop -> rawNext
                newData.remainingStops == 1 -> dest
                else -> null
            }

            return@synchronized newData.copy(
                routeLine = effectiveRouteLine,
                currentStop = currentStop,
                nextStop = sanitizedNext,
                destinationStop = dest,
                routeColorArgb = effectiveColor,
                transferLineColorArgb = transferColor,
                stops = countdown,
                currentStopIndex = 0,
                isGenericCountdown = true
            )
        }

        val timeline = mutableListOf<String>()
        timeline.addAll(visitedStops)
        val currentIdx = (timeline.size - 1).coerceAtLeast(0)

        val next = newData.nextStop?.takeIf { it.isNotBlank() }
        val dest = newData.destinationStop?.takeIf { it.isNotBlank() }
        if (next != null && !next.equals(dest, ignoreCase = true) && !timeline.lastOrNull().equals(next, ignoreCase = true)) {
            timeline.add(next)
        }
        if (dest != null && !timeline.lastOrNull().equals(dest, ignoreCase = true)) {
            val extraStops = (newData.remainingStops - 2).coerceIn(0, 6)
            repeat(extraStops) {
                timeline.add("...")
            }
            timeline.add(dest)
        }

        newData.copy(
            routeLine = effectiveRouteLine,
            routeColorArgb = effectiveColor,
            transferLineColorArgb = transferColor,
            stops = timeline,
            currentStopIndex = if (timeline.isEmpty()) -1 else currentIdx,
            isGenericCountdown = false
        )
    }

    fun update(data: TransitData?) {
        if (data == null) {
            lastNotificationTimestamp = 0L
            stallTickerJob?.cancel()
            stallTickerJob = null
            _transitData.value = null
            return
        }

        lastNotificationTimestamp = if (data.timestamp > 0) data.timestamp else timeProvider()
        _transitData.value = data.copy(isStalled = false, stalledDurationSeconds = 0L)

        if (data.status == NavigationStatus.NAVIGATING) {
            startStallTickerIfNeeded()
        } else {
            stallTickerJob?.cancel()
            stallTickerJob = null
        }
    }

    /**
     * Checks if active navigation updates have stalled (e.g. in subway tunnels).
     * If [currentTime] - [lastNotificationTimestamp] exceeds [STALL_THRESHOLD_MS],
     * marks [isStalled] = true and records elapsed time WITHOUT ending the trip.
     */
    fun checkStall(currentTime: Long = timeProvider()): Boolean {
        val current = _transitData.value ?: return false
        if (current.status != NavigationStatus.NAVIGATING) return false
        if (lastNotificationTimestamp <= 0L) return false

        val elapsed = currentTime - lastNotificationTimestamp
        if (elapsed > STALL_THRESHOLD_MS) {
            val durationSec = elapsed / 1000L
            if (!current.isStalled || current.stalledDurationSeconds != durationSec) {
                _transitData.value = current.copy(
                    isStalled = true,
                    stalledDurationSeconds = durationSec
                )
            }
            return true
        } else if (current.isStalled) {
            _transitData.value = current.copy(
                isStalled = false,
                stalledDurationSeconds = 0L
            )
        }
        return false
    }

    private fun startStallTickerIfNeeded() {
        if (scope == null) return
        if (stallTickerJob?.isActive == true) return

        stallTickerJob = scope.launch {
            while (isActive) {
                delay(STALL_TICK_INTERVAL_MS)
                checkStall()
            }
        }
    }

    fun clear() {
        synchronized(timelineLock) {
            activeRouteLine = null
            activeRouteColorArgb = null
            boardingOriginStop = null
            lastLegPhase = null
            visitedStops.clear()
        }
        stallTickerJob?.cancel()
        stallTickerJob = null
        lastNotificationTimestamp = 0L
        _transitData.value = null
    }

    companion object {
        const val STALL_THRESHOLD_MS = 90_000L
        private const val STALL_TICK_INTERVAL_MS = 10_000L
    }
}
