package com.example.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.MonitorSnapshotEntity
import com.example.data.local.isZeroBaselineAnchor
import com.example.model.ChangeDirection
import com.example.model.MonitorTarget
import com.example.ui.icons.AppIcons
import com.example.ui.theme.GeminiSapphire
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SignalEmeraldContainer
import com.example.ui.theme.SignalEmeraldDark
import com.example.ui.theme.VodafoneCrimson
import com.example.util.CountFormatter

enum class ChartTimeWindow(val label: String) {
    ALL("الكل"),
    LAST_24H("آخر 24 ساعة"),
    CUSTOM("مخصص"),
    SINCE_LAST_SURGE("آخر زيادة"),
}

private val PRIMARY_CHART_WINDOWS = listOf(
    ChartTimeWindow.ALL,
    ChartTimeWindow.LAST_24H,
    ChartTimeWindow.SINCE_LAST_SURGE,
)

enum class CustomChartFilterUnit(
    val labelRes: Int,
    val maxValue: Int,
    val presets: List<Int>,
) {
    DAYS(
        labelRes = R.string.chart_custom_unit_days,
        maxValue = 365,
        presets = listOf(1, 2, 3, 7, 14, 30),
    ),
    HOURS(
        labelRes = R.string.chart_custom_unit_hours,
        maxValue = 8760,
        presets = listOf(2, 6, 12, 36, 48, 72),
    ),
    READINGS(
        labelRes = R.string.chart_custom_unit_readings,
        maxValue = 10_000,
        presets = listOf(10, 30, 50, 100, 200, 500),
    ),
}

data class CustomChartFilter(
    val unit: CustomChartFilterUnit = CustomChartFilterUnit.HOURS,
    val value: Int = 6,
) {
    fun clamped(): CustomChartFilter = copy(value = value.coerceIn(1, unit.maxValue))

    fun formatValueUnit(): String {
        val safeVal = value.coerceIn(1, unit.maxValue)
        val numStr = CountFormatter.formatCount(safeVal.toLong())
        return when (unit) {
            CustomChartFilterUnit.DAYS -> when (safeVal) {
                1 -> "يوم"
                2 -> "يومان"
                in 3..10 -> "$numStr أيام"
                else -> "$numStr يوماً"
            }
            CustomChartFilterUnit.HOURS -> when (safeVal) {
                1 -> "ساعة"
                2 -> "ساعتان"
                in 3..10 -> "$numStr ساعات"
                else -> "$numStr ساعة"
            }
            CustomChartFilterUnit.READINGS -> when (safeVal) {
                1 -> "قراءة واحدة"
                2 -> "قراءتان"
                in 3..10 -> "$numStr قراءات"
                else -> "$numStr قراءة"
            }
        }
    }
}

internal data class ChartPoint(
    val timestampMs: Long,
    val count: Long,
    val delta: Long,
    val direction: ChangeDirection,
    val isLiveTail: Boolean = false,
    val isPostZero: Boolean = false,
)

fun computeTelemetryChartPointsCount(
    points: List<MonitorSnapshotEntity>,
    lastKnownCount: Long? = null,
    lastCheckTimestampMs: Long? = null,
    window: ChartTimeWindow = ChartTimeWindow.ALL,
    customFilter: CustomChartFilter = CustomChartFilter(),
    nowMs: Long = System.currentTimeMillis(),
    minAlertDelta: Long = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong(),
    excludedSurgeTimestampsMs: Set<Long> = emptySet(),
): Int {
    val validSnapshots = points
        .filter { (it.currentCount ?: 0L) >= MonitorTarget.MIN_VALID_COUNT }
        .sortedBy { it.timestampMs }
    return buildTelemetryChartPoints(
        validSnapshots = validSnapshots,
        lastKnownCount = lastKnownCount,
        lastCheckTimestampMs = lastCheckTimestampMs,
        window = window,
        customFilter = customFilter,
        nowMs = nowMs,
        minAlertDelta = minAlertDelta,
        excludedSurgeTimestampsMs = excludedSurgeTimestampsMs,
    ).size
}

internal fun buildTelemetryChartPoints(
    validSnapshots: List<MonitorSnapshotEntity>,
    lastKnownCount: Long?,
    lastCheckTimestampMs: Long?,
    window: ChartTimeWindow,
    customFilter: CustomChartFilter,
    nowMs: Long = System.currentTimeMillis(),
    minAlertDelta: Long = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong(),
    excludedSurgeTimestampsMs: Set<Long> = emptySet(),
): List<ChartPoint> {
    val validKnownCount = lastKnownCount?.takeIf { it >= MonitorTarget.MIN_VALID_COUNT }
    val rawWindowed = filterSnapshotsByWindow(
        sorted = validSnapshots,
        window = window,
        customFilter = customFilter,
        nowMs = nowMs,
        minAlertDelta = minAlertDelta,
        excludedSurgeTimestampsMs = excludedSurgeTimestampsMs,
    )
    val lastSnapshot = rawWindowed.lastOrNull()
    val hasLiveTail = lastSnapshot != null &&
        validKnownCount != null &&
        lastCheckTimestampMs != null &&
        lastCheckTimestampMs > lastSnapshot.timestampMs + 2_000L

    val safeCustomValue = customFilter.value.coerceIn(1, customFilter.unit.maxValue)
    val effectiveSnapshots = if (
        window == ChartTimeWindow.CUSTOM &&
        customFilter.unit == CustomChartFilterUnit.READINGS &&
        hasLiveTail &&
        safeCustomValue >= 2 &&
        rawWindowed.size >= safeCustomValue
    ) {
        rawWindowed.drop(1)
    } else {
        rawWindowed
    }

    val base = effectiveSnapshots.mapNotNull {
        val count = it.currentCount?.takeIf { c -> c >= MonitorTarget.MIN_VALID_COUNT } ?: return@mapNotNull null
        ChartPoint(
            timestampMs = it.timestampMs,
            count = count,
            delta = it.delta,
            direction = it.direction,
            isPostZero = it.timestampMs in excludedSurgeTimestampsMs,
        )
    }
    val baseLast = base.lastOrNull()
    return if (
        baseLast != null &&
        validKnownCount != null &&
        lastCheckTimestampMs != null &&
        lastCheckTimestampMs > baseLast.timestampMs + 2_000L
    ) {
        base + ChartPoint(
            timestampMs = lastCheckTimestampMs,
            count = validKnownCount,
            delta = validKnownCount - baseLast.count,
            direction = when {
                validKnownCount > baseLast.count -> ChangeDirection.INCREASED
                validKnownCount < baseLast.count -> ChangeDirection.DECREASED
                else -> ChangeDirection.UNCHANGED
            },
            isLiveTail = true,
        )
    } else {
        base
    }
}

@Composable
fun TelemetrySparklineCard(
    points: List<MonitorSnapshotEntity>,
    lastKnownCount: Long? = null,
    lastCheckTimestampMs: Long? = null,
    accentColor: Color = VodafoneCrimson,
    minAlertDelta: Long = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong(),
    selectedWindow: ChartTimeWindow? = null,
    onSelectWindow: ((ChartTimeWindow) -> Unit)? = null,
    customFilter: CustomChartFilter? = null,
    onUpdateCustomFilter: ((CustomChartFilter) -> Unit)? = null,
    hideDots: Boolean? = null,
    onToggleHideDots: ((Boolean) -> Unit)? = null,
    showDayDividers: Boolean? = null,
    onToggleShowDayDividers: ((Boolean) -> Unit)? = null,
    excludedSurgeTimestampsMs: Set<Long> = emptySet(),
    modifier: Modifier = Modifier,
) {
    var internalSelectedWindow by remember { mutableStateOf(ChartTimeWindow.ALL) }
    val activeWindow = selectedWindow ?: internalSelectedWindow
    var internalCustomFilter by remember { mutableStateOf(CustomChartFilter()) }
    val activeCustomFilter = (customFilter ?: internalCustomFilter).clamped()
    var internalHideDots by remember { mutableStateOf(true) }
    val activeHideDots = hideDots ?: internalHideDots
    var internalShowDayDividers by remember { mutableStateOf(true) }
    val activeShowDayDividers = showDayDividers ?: internalShowDayDividers
    var showCustomFilterDialog by remember { mutableStateOf(false) }

    var selectedIndex by remember { mutableStateOf<Int?>(null) }
    var zoomViewport by remember { mutableStateOf(ChartZoomViewport()) }
    var isChartExpanded by rememberSaveable { mutableStateOf(false) }

    val validSnapshots = remember(points) {
        points
            .filter { (it.currentCount ?: 0L) >= MonitorTarget.MIN_VALID_COUNT }
            .sortedBy { it.timestampMs }
    }

    val chartPoints = remember(
        validSnapshots,
        activeWindow,
        activeCustomFilter,
        lastKnownCount,
        lastCheckTimestampMs,
        minAlertDelta,
        excludedSurgeTimestampsMs,
    ) {
        buildTelemetryChartPoints(
            validSnapshots = validSnapshots,
            lastKnownCount = lastKnownCount,
            lastCheckTimestampMs = lastCheckTimestampMs,
            window = activeWindow,
            customFilter = activeCustomFilter,
            minAlertDelta = minAlertDelta,
            excludedSurgeTimestampsMs = excludedSurgeTimestampsMs,
        )
    }

    if (showCustomFilterDialog) {
        CustomChartFilterDialog(
            initialFilter = activeCustomFilter,
            validSnapshots = validSnapshots,
            lastKnownCount = lastKnownCount,
            lastCheckTimestampMs = lastCheckTimestampMs,
            accentColor = accentColor,
            onDismiss = { showCustomFilterDialog = false },
            onApply = { updatedFilter ->
                val clean = updatedFilter.clamped()
                if (onUpdateCustomFilter != null) {
                    onUpdateCustomFilter(clean)
                } else {
                    internalCustomFilter = clean
                }
                if (onSelectWindow != null) {
                    onSelectWindow(ChartTimeWindow.CUSTOM)
                } else {
                    internalSelectedWindow = ChartTimeWindow.CUSTOM
                }
                selectedIndex = null
                zoomViewport = zoomViewport.reset()
                showCustomFilterDialog = false
            },
        )
    }

    val safeSelectedIndex = selectedIndex?.takeIf { it in chartPoints.indices }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("telemetry_chart_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = AppIcons.AutoMirrored.Filled.ShowChart,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.trend_chart_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (chartPoints.isNotEmpty()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Text(
                            text = "${chartPoints.size} قراءة",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (validSnapshots.size >= 2) {
                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val isCustomActive = activeWindow == ChartTimeWindow.CUSTOM
                    val surfaceColor = MaterialTheme.colorScheme.surface
                    val isDarkSurface = remember(surfaceColor) {
                        (surfaceColor.red * 0.299f + surfaceColor.green * 0.587f + surfaceColor.blue * 0.114f) < 0.5f
                    }
                    val dayDividerContainerColor = if (isDarkSurface) {
                        SignalEmerald.copy(alpha = 0.20f)
                    } else {
                        SignalEmeraldContainer
                    }
                    val dayDividerContentColor = if (isDarkSurface) {
                        SignalEmerald
                    } else {
                        SignalEmeraldDark
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PRIMARY_CHART_WINDOWS.forEach { window ->
                            val chipWeight = when (window) {
                                ChartTimeWindow.ALL -> 0.62f
                                ChartTimeWindow.LAST_24H -> 1.28f
                                ChartTimeWindow.SINCE_LAST_SURGE -> 1.05f
                                ChartTimeWindow.CUSTOM -> 1.0f
                            }
                            CenteredChartChip(
                                selected = activeWindow == window,
                                onClick = {
                                    if (onSelectWindow != null) {
                                        onSelectWindow(window)
                                    } else {
                                        internalSelectedWindow = window
                                    }
                                    selectedIndex = null
                                    zoomViewport = zoomViewport.reset()
                                },
                                label = window.label,
                                modifier = Modifier
                                    .weight(chipWeight)
                                    .testTag("chart_window_${window.name.lowercase()}"),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val customLabel = if (isCustomActive) {
                            "${ChartTimeWindow.CUSTOM.label} (${activeCustomFilter.formatValueUnit()})"
                        } else {
                            ChartTimeWindow.CUSTOM.label
                        }
                        CenteredChartChip(
                            selected = isCustomActive,
                            onClick = { showCustomFilterDialog = true },
                            label = customLabel,
                            modifier = Modifier
                                .weight(if (isCustomActive) 1.32f else 0.78f)
                                .testTag("chart_window_custom"),
                        )
                        CenteredChartChip(
                            selected = activeHideDots,
                            onClick = {
                                val next = !activeHideDots
                                if (onToggleHideDots != null) {
                                    onToggleHideDots(next)
                                } else {
                                    internalHideDots = next
                                }
                            },
                            label = stringResource(R.string.chart_hide_dots),
                            selectedContainerColor = accentColor.copy(alpha = 0.14f),
                            selectedContentColor = accentColor,
                            modifier = Modifier
                                .weight(if (isCustomActive) 0.80f else 1.04f)
                                .testTag("chart_toggle_hide_dots"),
                        )
                        CenteredChartChip(
                            selected = activeShowDayDividers,
                            onClick = {
                                val next = !activeShowDayDividers
                                if (onToggleShowDayDividers != null) {
                                    onToggleShowDayDividers(next)
                                } else {
                                    internalShowDayDividers = next
                                }
                            },
                            label = stringResource(R.string.chart_day_dividers),
                            selectedContainerColor = dayDividerContainerColor,
                            selectedContentColor = dayDividerContentColor,
                            modifier = Modifier
                                .weight(if (isCustomActive) 0.82f else 1.12f)
                                .testTag("chart_toggle_day_dividers"),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (chartPoints.size < 2) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "يلزم قراءتان على الأقل لعرض المخطط.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                val minTimeMs = chartPoints.first().timestampMs
                val maxTimeMs = chartPoints.last().timestampMs
                val timeSpanMs = (maxTimeMs - minTimeMs).coerceAtLeast(0L)

                val (visibleScaleValues, _) = remember(
                    chartPoints,
                    zoomViewport,
                    minTimeMs,
                    timeSpanMs,
                ) {
                    computeVisibleSeriesSlice(
                        points = chartPoints.map { it.timestampMs to it.count },
                        minTimeMs = minTimeMs,
                        timeSpanMs = timeSpanMs,
                        viewport = zoomViewport,
                        isStepped = false,
                    )
                }
                val visibleMin = visibleScaleValues.minOrNull() ?: 0L
                val visibleMax = visibleScaleValues.maxOrNull() ?: 0L
                val bounds = remember(visibleMin, visibleMax) {
                    computeNiceAxisBounds(
                        minVal = visibleMin,
                        maxVal = visibleMax,
                        targetSteps = 4,
                    )
                }

                val fullscreenBounds = remember(visibleMin, visibleMax) {
                    computeNiceAxisBounds(
                        minVal = visibleMin,
                        maxVal = visibleMax,
                        exactTickCount = FULLSCREEN_Y_AXIS_ROWS,
                        maxTickCount = FULLSCREEN_Y_AXIS_MAX_ROWS,
                    )
                }

                val animatedCanvasHeight by animateDpAsState(
                    targetValue = 228.dp,
                    label = "telemetryChartHeight",
                )

                fun computeZoomFocalFraction(): Float =
                    safeSelectedIndex?.let { idx ->
                        val u = if (timeSpanMs > 0L) {
                            (chartPoints[idx].timestampMs - minTimeMs).toFloat() / timeSpanMs.toFloat()
                        } else {
                            idx.toFloat() / (chartPoints.size - 1).coerceAtLeast(1)
                        }
                        ((u - zoomViewport.startFraction) / zoomViewport.visibleSpanFraction).coerceIn(0f, 1f)
                    } ?: 0.5f

                val handleZoomIn: () -> Unit = {
                    zoomViewport = zoomViewport.zoomedBy(1.5f, focalScreenFraction = computeZoomFocalFraction())
                }
                val handleZoomOut: () -> Unit = {
                    zoomViewport = zoomViewport.zoomedBy(1f / 1.5f, focalScreenFraction = computeZoomFocalFraction())
                }
                val handleZoomInStep: () -> Unit = {
                    zoomViewport = zoomViewport.zoomedBy(1.05f, focalScreenFraction = computeZoomFocalFraction())
                }
                val handleZoomOutStep: () -> Unit = {
                    zoomViewport = zoomViewport.zoomedBy(1f / 1.05f, focalScreenFraction = computeZoomFocalFraction())
                }
                val handleResetZoom: () -> Unit = { zoomViewport = zoomViewport.reset() }
                val handlePanProgress: (Float) -> Unit = { progress ->
                    zoomViewport = zoomViewport.withPanProgress(progress)
                }

                if (isChartExpanded) {
                    FullscreenTelemetryChartDialog(
                        points = chartPoints,
                        bounds = fullscreenBounds,
                        plotStyle = ChartPlotStyle.LINEAR,
                        hideDots = activeHideDots,
                        showDayDividers = activeShowDayDividers,
                        accentColor = accentColor,
                        minAlertDelta = minAlertDelta,
                        selectedIndex = safeSelectedIndex,
                        viewport = zoomViewport,
                        onSelectIndex = { selectedIndex = it },
                        onViewportChange = { zoomViewport = it },
                        onDismiss = { isChartExpanded = false },
                    )
                }

                ChartZoomControlBar(
                    viewport = zoomViewport,
                    isExpanded = isChartExpanded,
                    accentColor = accentColor,
                    tagPrefix = "telemetry_chart",
                    onZoomIn = handleZoomIn,
                    onZoomOut = handleZoomOut,
                    onZoomInStep = handleZoomInStep,
                    onZoomOutStep = handleZoomOutStep,
                    onResetZoom = handleResetZoom,
                    onPanProgressChange = handlePanProgress,
                    onToggleExpanded = { isChartExpanded = !isChartExpanded },
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = if (zoomViewport.isZoomed) {
                        stringResource(R.string.chart_hint_zoomed)
                    } else {
                        stringResource(R.string.chart_hint_default)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(6.dp))

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    PrecisionTelemetryCanvas(
                        points = chartPoints,
                        bounds = bounds,
                        plotStyle = ChartPlotStyle.LINEAR,
                        hideDots = activeHideDots,
                        showDayDividers = activeShowDayDividers,
                        accentColor = accentColor,
                        minAlertDelta = minAlertDelta,
                        selectedIndex = safeSelectedIndex,
                        viewport = zoomViewport,
                        canvasHeight = animatedCanvasHeight,
                        xTickCount = DEFAULT_X_AXIS_COLUMNS,
                        onSelectIndex = { selectedIndex = it },
                        onViewportChange = { zoomViewport = it },
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LegendDot(color = SignalEmerald, label = "زيادة")
                    LegendDot(color = SignalAmber, label = "تناقص")
                    LegendDot(
                        color = accentColor,
                        label = stringResource(R.string.chart_sudden_increase),
                    )
                    LegendDot(color = GeminiSapphire, label = "ثابت")
                }
            }
        }
    }
}

internal fun findLastSuddenSurgeIndex(
    sorted: List<MonitorSnapshotEntity>,
    minAlertDelta: Long = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong(),
    excludedSurgeTimestampsMs: Set<Long> = emptySet(),
): Int {
    val safeThreshold = minAlertDelta.coerceAtLeast(1L)
    return sorted.indexOfLast { snap ->
        !snap.isZeroBaselineAnchor() &&
            snap.timestampMs !in excludedSurgeTimestampsMs &&
            (snap.currentCount ?: 0L) >= MonitorTarget.MIN_VALID_COUNT &&
            snap.direction == ChangeDirection.INCREASED &&
            snap.previousCount != null &&
            snap.previousCount >= MonitorTarget.MIN_VALID_COUNT &&
            snap.delta >= safeThreshold
    }
}

private fun filterSnapshotsByWindow(
    sorted: List<MonitorSnapshotEntity>,
    window: ChartTimeWindow,
    customFilter: CustomChartFilter = CustomChartFilter(),
    nowMs: Long = System.currentTimeMillis(),
    minAlertDelta: Long = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong(),
    excludedSurgeTimestampsMs: Set<Long> = emptySet(),
): List<MonitorSnapshotEntity> {
    if (sorted.isEmpty()) return emptyList()
    return when (window) {
        ChartTimeWindow.ALL -> sorted
        ChartTimeWindow.LAST_24H -> filterSinceWithAnchor(sorted, nowMs - 24L * 3600_000L)
        ChartTimeWindow.SINCE_LAST_SURGE -> {
            val lastSurgeIdx = findLastSuddenSurgeIndex(
                sorted = sorted,
                minAlertDelta = minAlertDelta,
                excludedSurgeTimestampsMs = excludedSurgeTimestampsMs,
            )
            if (lastSurgeIdx == -1) {
                sorted
            } else {
                sorted.subList(lastSurgeIdx, sorted.size)
            }
        }
        ChartTimeWindow.CUSTOM -> {
            val safeVal = customFilter.value.coerceIn(1, customFilter.unit.maxValue)
            when (customFilter.unit) {
                CustomChartFilterUnit.DAYS ->
                    filterSinceWithAnchor(sorted, nowMs - safeVal.toLong() * 24L * 3600_000L)
                CustomChartFilterUnit.HOURS ->
                    filterSinceWithAnchor(sorted, nowMs - safeVal.toLong() * 3600_000L)
                CustomChartFilterUnit.READINGS ->
                    sorted.takeLast(safeVal)
            }
        }
    }
}

private fun filterSinceWithAnchor(
    sorted: List<MonitorSnapshotEntity>,
    cutoffMs: Long,
): List<MonitorSnapshotEntity> {
    val firstInsideIdx = sorted.indexOfFirst { it.timestampMs >= cutoffMs }
    if (firstInsideIdx == -1) {
        return emptyList()
    }
    val startIdx = (firstInsideIdx - 1).coerceAtLeast(0)
    return sorted.subList(startIdx, sorted.size)
}
