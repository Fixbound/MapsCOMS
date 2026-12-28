package com.mapscoms.wear.tile

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.LayoutElementBuilders.Box
import androidx.wear.protolayout.LayoutElementBuilders.Column
import androidx.wear.protolayout.LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER
import androidx.wear.protolayout.ModifiersBuilders.Clickable
import androidx.wear.protolayout.ModifiersBuilders.Modifiers
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material.Text
import androidx.wear.protolayout.material.Typography
import androidx.wear.protolayout.material.layouts.PrimaryLayout
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.shared.model.TransitLegPhase
import com.mapscoms.shared.model.TransitLineColors
import com.mapscoms.wear.MainActivity
import com.mapscoms.wear.data.TransitDataRepository
import dagger.hilt.android.AndroidEntryPoint
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Glanceable Wear OS Tile showing active transit progress on the watch carousel.
 */
@AndroidEntryPoint
class TransitTileService : TileService() {

    @Inject
    lateinit var transitDataRepository: TransitDataRepository

    override fun onTileRequest(
        requestParams: RequestBuilders.TileRequest
    ): ListenableFuture<TileBuilders.Tile> {
        val data = transitDataRepository.transitData.value
        val summary = buildTileSummary(data)

        val openAppAction = ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(packageName)
                    .setClassName(MainActivity::class.java.name)
                    .build()
            )
            .build()

        val rootClickable = Clickable.Builder()
            .setId("open_mapscoms")
            .setOnClick(openAppAction)
            .build()

        val accentColor = summary.accentColorArgb
        val layoutContent = Column.Builder()
            .setHorizontalAlignment(HORIZONTAL_ALIGN_CENTER)
            .addContent(
                Text.Builder(this, summary.headline)
                    .setTypography(Typography.TYPOGRAPHY_TITLE2)
                    .setColor(argb(COLOR_WHITE))
                    .setMaxLines(2)
                    .build()
            )
            .apply {
                summary.subtitle?.let { sub ->
                    addContent(
                        Text.Builder(this@TransitTileService, sub)
                            .setTypography(Typography.TYPOGRAPHY_BODY2)
                            .setColor(argb(COLOR_MUTED))
                            .setMaxLines(2)
                            .build()
                    )
                }
            }
            .build()

        val primaryLayout = PrimaryLayout.Builder(requestParams.deviceConfiguration)
            .setResponsiveContentInsetEnabled(true)
            .setPrimaryLabelTextContent(
                Text.Builder(this, summary.topLabel)
                    .setTypography(Typography.TYPOGRAPHY_CAPTION1)
                    .setColor(argb(accentColor))
                    .setMaxLines(1)
                    .build()
            )
            .setContent(layoutContent)
            .setSecondaryLabelTextContent(
                Text.Builder(this, summary.bottomLabel)
                    .setTypography(Typography.TYPOGRAPHY_CAPTION2)
                    .setColor(argb(COLOR_MUTED))
                    .setMaxLines(1)
                    .build()
            )
            .build()

        val clickableRoot = Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setModifiers(
                Modifiers.Builder()
                    .setClickable(rootClickable)
                    .build()
            )
            .addContent(primaryLayout)
            .build()

        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion(RESOURCES_VERSION)
            .setFreshnessIntervalMillis(TILE_FRESHNESS_MS)
            .setTileTimeline(
                TimelineBuilders.Timeline.Builder()
                    .addTimelineEntry(
                        TimelineBuilders.TimelineEntry.Builder()
                            .setLayout(
                                LayoutElementBuilders.Layout.Builder()
                                    .setRoot(clickableRoot)
                                    .build()
                            )
                            .build()
                    )
                    .build()
            )
            .build()

        return ImmediateListenableFuture(tile)
    }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest
    ): ListenableFuture<ResourceBuilders.Resources> = ImmediateListenableFuture(
        ResourceBuilders.Resources.Builder()
            .setVersion(RESOURCES_VERSION)
            .build()
    )

    private class ImmediateListenableFuture<T>(private val value: T) : ListenableFuture<T> {
        override fun cancel(mayInterruptIfRunning: Boolean): Boolean = false
        override fun isCancelled(): Boolean = false
        override fun isDone(): Boolean = true
        override fun get(): T = value
        override fun get(timeout: Long, unit: TimeUnit): T = value
        override fun addListener(listener: Runnable, executor: Executor) {
            executor.execute(listener)
        }
    }

    data class TileSummary(
        val topLabel: String,
        val headline: String,
        val subtitle: String?,
        val bottomLabel: String,
        val accentColorArgb: Int
    )

    companion object {
        private const val RESOURCES_VERSION = "1"
        private const val TILE_FRESHNESS_MS = 60_000L
        private const val COLOR_WHITE = 0xFFFFFFFF.toInt()
        private const val COLOR_MUTED = 0xFFBDBDBD.toInt()
        private const val COLOR_TRANSIT_BLUE = 0xFF4285F4.toInt()
        private const val COLOR_GREEN = 0xFF34A853.toInt()

        fun buildTileSummary(data: TransitData?): TileSummary {
            if (data == null || data.status == NavigationStatus.IDLE) {
                return TileSummary(
                    topLabel = "MapsCOMS",
                    headline = "Sin viaje activo",
                    subtitle = "Iniciá una ruta en Maps",
                    bottomLabel = "Tocar para abrir",
                    accentColorArgb = COLOR_TRANSIT_BLUE
                )
            }

            if (data.status == NavigationStatus.ARRIVED) {
                val dest = TransitLineColors.shortenStopName(
                    data.currentStop ?: data.destinationStop ?: data.nextStop
                ) ?: "Destino"
                return TileSummary(
                    topLabel = "MapsCOMS",
                    headline = "Llegaste",
                    subtitle = dest,
                    bottomLabel = "Viaje finalizado",
                    accentColorArgb = COLOR_GREEN
                )
            }

            val lineColor = data.routeColorArgb.takeIf { it != 0 } ?: COLOR_TRANSIT_BLUE
            val lineLabel = data.routeLine?.takeIf { it.isNotBlank() } ?: "En viaje"
            val stopLabel = TransitLineColors.shortenStopName(
                data.nextStop ?: data.destinationStop ?: data.currentStop
            )
            val etaLabel = data.etaMinutes?.let { "ETA $it min" } ?: "Tocar para abrir"

            val headline = when (data.legPhase) {
                TransitLegPhase.WALKING -> data.etaMinutes?.let { "$it min a pie" } ?: "Caminando"
                TransitLegPhase.BOARDING -> "Subí a $lineLabel"
                TransitLegPhase.TRANSFER -> data.transferLine?.let { "Combiná: $it" } ?: "Combinación"
                TransitLegPhase.RIDING -> when {
                    data.remainingStops == 1 -> "Falta 1 parada"
                    data.remainingStops > 1 -> "Faltan ${data.remainingStops} paradas"
                    data.remainingStops == 0 -> "Llegando"
                    else -> "En viaje"
                }
            }

            return TileSummary(
                topLabel = lineLabel,
                headline = headline,
                subtitle = stopLabel,
                bottomLabel = etaLabel,
                accentColorArgb = lineColor
            )
        }
    }
}
