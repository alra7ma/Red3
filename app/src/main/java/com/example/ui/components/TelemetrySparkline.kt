package com.example.ui.components

import com.example.ui.icons.AppIcons
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.MonitorSnapshotEntity
import com.example.model.ChangeDirection
import com.example.model.MonitorTarget
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.VodafoneCrimson
import com.example.util.CountFormatter
import com.example.util.TimeFormatter
import kotlin.math.abs

enum class ChartTimeWindow(val label: String) {
    ALL("الكل"),
    LAST_24H("آخر ٢٤ ساعة"),
    CUSTOM("مخصص"),
}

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

private enum class ChartPlotStyle(val labelRes: Int) {
    LINEAR(R.string.chart_style_line),
    SMOOTH(R.string.chart_style_smooth),
}

private data class ChartPoint(
    val timestampMs: Long,
    val count: Long,
    val delta: Long,
    val direction: ChangeDirection,
    val isLiveTail: Boolean = false,
)

fun computeTelemetryChartPointsCount(
    points: List<MonitorSnapshotEntity>,
    lastKnownCount: Long? = null,
    lastCheckTimestampMs: Long? = null,
    window: ChartTimeWindow = ChartTimeWindow.ALL,
    customFilter: CustomChartFilter = CustomChartFilter(),
    nowMs: Long = System.currentTimeMillis(),
): Int {
    val validSnapshots = points.filter { (it.currentCount ?: 0L) > 0L }.sortedBy { it.timestampMs }
    return buildTelemetryChartPoints(
        validSnapshots = validSnapshots,
        lastKnownCount = lastKnownCount,
        lastCheckTimestampMs = lastCheckTimestampMs,
        window = window,
        customFilter = customFilter,
        nowMs = nowMs,
    ).size
}

private fun buildTelemetryChartPoints(
    validSnapshots: List<MonitorSnapshotEntity>,
    lastKnownCount: Long?,
    lastCheckTimestampMs: Long?,
    window: ChartTimeWindow,
    customFilter: CustomChartFilter,
    nowMs: Long = System.currentTimeMillis(),
): List<ChartPoint> {
    val validKnownCount = lastKnownCount?.takeIf { it > 0L }
    val rawWindowed = filterSnapshotsByWindow(validSnapshots, window, customFilter, nowMs)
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
        val count = it.currentCount?.takeIf { c -> c > 0L } ?: return@mapNotNull null
        ChartPoint(
            timestampMs = it.timestampMs,
            count = count,
            delta = it.delta,
            direction = it.direction,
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

@OptIn(ExperimentalLayoutApi::class)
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
    modifier: Modifier = Modifier,
) {
    var internalSelectedWindow by remember { mutableStateOf(ChartTimeWindow.ALL) }
    val activeWindow = selectedWindow ?: internalSelectedWindow
    var internalCustomFilter by remember { mutableStateOf(CustomChartFilter()) }
    val activeCustomFilter = (customFilter ?: internalCustomFilter).clamped()
    var internalHideDots by remember { mutableStateOf(false) }
    val activeHideDots = hideDots ?: internalHideDots
    var showCustomFilterDialog by remember { mutableStateOf(false) }

    var plotStyle by remember { mutableStateOf(ChartPlotStyle.LINEAR) }
    var selectedIndex by remember { mutableStateOf<Int?>(null) }
    var zoomViewport by remember { mutableStateOf(ChartZoomViewport()) }
    var isChartExpanded by remember { mutableStateOf(false) }

    val validSnapshots = remember(points) {
        points.filter { (it.currentCount ?: 0L) > 0L }.sortedBy { it.timestampMs }
    }

    val chartPoints = remember(
        validSnapshots,
        activeWindow,
        activeCustomFilter,
        lastKnownCount,
        lastCheckTimestampMs,
    ) {
        buildTelemetryChartPoints(
            validSnapshots = validSnapshots,
            lastKnownCount = lastKnownCount,
            lastCheckTimestampMs = lastCheckTimestampMs,
            window = activeWindow,
            customFilter = activeCustomFilter,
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
    val inspectedPoint = safeSelectedIndex?.let { chartPoints[it] }
    val previousInspectedPoint = safeSelectedIndex?.takeIf { it > 0 }?.let { chartPoints[it - 1] }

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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ChartTimeWindow.entries.forEach { window ->
                            val isCustomChip = window == ChartTimeWindow.CUSTOM
                            val chipLabel = if (isCustomChip && activeWindow == ChartTimeWindow.CUSTOM) {
                                "${window.label} (${activeCustomFilter.formatValueUnit()})"
                            } else {
                                window.label
                            }
                            val chipWeight = when {
                                window == ChartTimeWindow.ALL -> 0.65f
                                isCustomChip && activeWindow == ChartTimeWindow.CUSTOM -> 1.40f
                                isCustomChip -> 1.20f
                                else -> 1.10f
                            }
                            FilterChip(
                                selected = activeWindow == window,
                                onClick = {
                                    if (isCustomChip) {
                                        showCustomFilterDialog = true
                                    } else {
                                        if (onSelectWindow != null) {
                                            onSelectWindow(window)
                                        } else {
                                            internalSelectedWindow = window
                                        }
                                        selectedIndex = null
                                        zoomViewport = zoomViewport.reset()
                                    }
                                },
                                leadingIcon = if (isCustomChip) {
                                    {
                                        Icon(
                                            imageVector = AppIcons.Filled.Tune,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                } else {
                                    null
                                },
                                label = {
                                    Text(
                                        text = chipLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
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
                        ChartPlotStyle.entries.forEach { style ->
                            FilterChip(
                                selected = plotStyle == style,
                                onClick = { plotStyle = style },
                                label = {
                                    Text(
                                        text = stringResource(style.labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier
                                    .weight(0.9f)
                                    .testTag("chart_style_${style.name.lowercase()}"),
                            )
                        }
                        FilterChip(
                            selected = activeHideDots,
                            onClick = {
                                val next = !activeHideDots
                                if (onToggleHideDots != null) {
                                    onToggleHideDots(next)
                                } else {
                                    internalHideDots = next
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = AppIcons.AutoMirrored.Filled.ShowChart,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(R.string.chart_hide_dots),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accentColor.copy(alpha = 0.14f),
                                selectedLabelColor = accentColor,
                                selectedLeadingIconColor = accentColor,
                            ),
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("chart_toggle_hide_dots"),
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
                    plotStyle,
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
                val bounds = remember(visibleMin, visibleMax, isChartExpanded) {
                    computeNiceAxisBounds(
                        minVal = visibleMin,
                        maxVal = visibleMax,
                        targetSteps = if (isChartExpanded) 5 else 4,
                    )
                }

                val animatedCanvasHeight by animateDpAsState(
                    targetValue = if (isChartExpanded) 352.dp else 228.dp,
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

                ChartZoomControlBar(
                    viewport = zoomViewport,
                    isExpanded = isChartExpanded,
                    accentColor = accentColor,
                    tagPrefix = "telemetry_chart",
                    onZoomIn = {
                        zoomViewport = zoomViewport.zoomedBy(1.5f, focalScreenFraction = computeZoomFocalFraction())
                    },
                    onZoomOut = {
                        zoomViewport = zoomViewport.zoomedBy(1f / 1.5f, focalScreenFraction = computeZoomFocalFraction())
                    },
                    onZoomInStep = {
                        zoomViewport = zoomViewport.zoomedBy(1.05f, focalScreenFraction = computeZoomFocalFraction())
                    },
                    onZoomOutStep = {
                        zoomViewport = zoomViewport.zoomedBy(1f / 1.05f, focalScreenFraction = computeZoomFocalFraction())
                    },
                    onResetZoom = { zoomViewport = zoomViewport.reset() },
                    onPanProgressChange = { progress -> zoomViewport = zoomViewport.withPanProgress(progress) },
                    onToggleExpanded = { isChartExpanded = !isChartExpanded },
                )

                Spacer(modifier = Modifier.height(6.dp))

                val currentIdx = safeSelectedIndex
                if (inspectedPoint != null && currentIdx != null) {
                    PointInspectorBanner(
                        point = inspectedPoint,
                        previousPoint = previousInspectedPoint,
                        pointIndex = currentIdx,
                        totalPoints = chartPoints.size,
                        accentColor = accentColor,
                        minAlertDelta = minAlertDelta,
                        onPrevious = {
                            if (currentIdx > 0) {
                                val nextIdx = currentIdx - 1
                                selectedIndex = nextIdx
                                zoomViewport = ensureIndexVisible(
                                    chartPoints = chartPoints,
                                    index = nextIdx,
                                    minTimeMs = minTimeMs,
                                    timeSpanMs = timeSpanMs,
                                    viewport = zoomViewport,
                                )
                            }
                        },
                        onNext = {
                            if (currentIdx < chartPoints.lastIndex) {
                                val nextIdx = currentIdx + 1
                                selectedIndex = nextIdx
                                zoomViewport = ensureIndexVisible(
                                    chartPoints = chartPoints,
                                    index = nextIdx,
                                    minTimeMs = minTimeMs,
                                    timeSpanMs = timeSpanMs,
                                    viewport = zoomViewport,
                                )
                            }
                        },
                        onDismiss = { selectedIndex = null },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                } else {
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
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    PrecisionTelemetryCanvas(
                        points = chartPoints,
                        bounds = bounds,
                        plotStyle = plotStyle,
                        hideDots = activeHideDots,
                        accentColor = accentColor,
                        minAlertDelta = minAlertDelta,
                        selectedIndex = safeSelectedIndex,
                        viewport = zoomViewport,
                        canvasHeight = animatedCanvasHeight,
                        isExpanded = isChartExpanded,
                        onSelectIndex = { selectedIndex = it },
                        onViewportChange = { zoomViewport = it },
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LegendDot(color = SignalEmerald, label = "زيادة")
                    LegendDot(color = SignalAmber, label = "تناقص")
                    LegendDot(
                        color = accentColor,
                        label = stringResource(R.string.chart_sudden_increase),
                    )
                }
            }
        }
    }
}

private fun ensureIndexVisible(
    chartPoints: List<ChartPoint>,
    index: Int,
    minTimeMs: Long,
    timeSpanMs: Long,
    viewport: ChartZoomViewport,
): ChartZoomViewport {
    if (!viewport.isZoomed || index !in chartPoints.indices) return viewport
    val u = if (timeSpanMs > 0L) {
        (chartPoints[index].timestampMs - minTimeMs).toFloat() / timeSpanMs.toFloat()
    } else {
        index.toFloat() / (chartPoints.size - 1).coerceAtLeast(1)
    }
    if (u in viewport.startFraction..viewport.endFraction) return viewport
    return viewport.copy(centerFraction = u).clamped()
}

@Composable
private fun PrecisionTelemetryCanvas(
    points: List<ChartPoint>,
    bounds: ChartAxisBounds,
    plotStyle: ChartPlotStyle,
    hideDots: Boolean,
    accentColor: Color,
    minAlertDelta: Long,
    selectedIndex: Int?,
    viewport: ChartZoomViewport,
    canvasHeight: Dp,
    isExpanded: Boolean,
    onSelectIndex: (Int?) -> Unit,
    onViewportChange: (ChartZoomViewport) -> Unit,
) {
    val textMeasurer = rememberTextMeasurer()
    val axisLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val axisSpineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    val majorGridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.34f)
    val minorGridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary
    val crosshairColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.52f)
    val tooltipBgColor = MaterialTheme.colorScheme.surfaceVariant
    val tooltipTextColor = MaterialTheme.colorScheme.onSurface

    val axisTextStyle = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        color = axisLabelColor,
    )
    val xDateTextStyle = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontSize = 6.5.sp,
        fontWeight = FontWeight.SemiBold,
        color = axisLabelColor,
    )
    val xTimeTextStyle = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontSize = 6.5.sp,
        fontWeight = FontWeight.Medium,
        color = axisLabelColor.copy(alpha = 0.85f),
    )
    val yPillTextStyle = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontSize = 9.5.sp,
        fontWeight = FontWeight.Bold,
        color = onPrimaryColor,
    )
    val tooltipTextStyle = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        color = tooltipTextColor,
    )

    val tickLayouts = remember(bounds, axisTextStyle) {
        bounds.ticks.map { tick ->
            tick to textMeasurer.measure(CountFormatter.formatCount(tick), axisTextStyle)
        }
    }
    val maxLabelWidthPx = remember(tickLayouts) {
        tickLayouts.maxOfOrNull { it.second.size.width } ?: 32
    }

    val minTimeMs = points.first().timestampMs
    val maxTimeMs = points.last().timestampMs
    val timeSpanMs = (maxTimeMs - minTimeMs).coerceAtLeast(0L)
    val visStartMs = minTimeMs + (timeSpanMs * viewport.startFraction).toLong()
    val visEndMs = minTimeMs + (timeSpanMs * viewport.endFraction).toLong()
    val visSpanMs = (visEndMs - visStartMs).coerceAtLeast(0L)

    val xTickFractions = remember {
        List(8) { index -> index / 7f }
    }
    val xAxisLayouts = remember(visStartMs, visSpanMs, xTickFractions, xDateTextStyle, xTimeTextStyle) {
        xTickFractions.map { frac ->
            val ts = visStartMs + (visSpanMs * frac).toLong()
            Triple(
                frac,
                textMeasurer.measure(TimeFormatter.formatShortDate(ts), xDateTextStyle),
                textMeasurer.measure(TimeFormatter.formatCompactTime12h(ts), xTimeTextStyle),
            )
        }
    }

    val selectedPoint = selectedIndex?.takeIf { it in points.indices }?.let { points[it] }
    val selectedYBadgeLayout = remember(selectedPoint, yPillTextStyle) {
        selectedPoint?.let { textMeasurer.measure(CountFormatter.formatCount(it.count), yPillTextStyle) }
    }
    val selectedTooltipLayout = remember(selectedPoint, visSpanMs, timeSpanMs, tooltipTextStyle) {
        selectedPoint?.let { pt ->
            val deltaStr = if (pt.delta != 0L) " (${CountFormatter.formatDelta(pt.delta)})" else ""
            val tStr = formatAdaptiveAxisTime(pt.timestampMs, visSpanMs.coerceAtMost(45L * 60_000L), timeSpanMs)
            textMeasurer.measure("${CountFormatter.formatCount(pt.count)}$deltaStr • $tStr", tooltipTextStyle)
        }
    }

    val gridDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(7f, 6f), 0f) }
    val crosshairDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f) }
    val fillPath = remember { Path() }
    val segPath = remember { Path() }

    var cachedCoords by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var cachedPlotBounds by remember { mutableStateOf(0f to 1f) }
    val currentViewport by rememberUpdatedState(viewport)
    val currentOnViewportChange by rememberUpdatedState(onViewportChange)
    val currentOnSelectIndex by rememberUpdatedState(onSelectIndex)

    fun selectNearest(touchX: Float) {
        if (cachedCoords.isEmpty()) return
        val (plotLeft, plotRight) = cachedPlotBounds
        var bestIdx = -1
        var bestDist = Float.MAX_VALUE
        cachedCoords.forEachIndexed { idx, offset ->
            if (offset.x in (plotLeft - 24f)..(plotRight + 24f)) {
                val d = abs(offset.x - touchX)
                if (d < bestDist) {
                    bestDist = d
                    bestIdx = idx
                }
            }
        }
        if (bestIdx >= 0) {
            currentOnSelectIndex(bestIdx)
        }
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(canvasHeight)
            .testTag("telemetry_precision_canvas")
            .pointerInput(points, maxLabelWidthPx) {
                val leftPad = maxLabelWidthPx + 10.dp.toPx()
                val rightPad = 14.dp.toPx()
                detectChartZoomAndInspectGestures(
                    leftPadPx = { leftPad },
                    rightPadPx = { rightPad },
                    isZoomed = { currentViewport.isZoomed },
                    onTap = { touchX -> selectNearest(touchX) },
                    onDoubleTap = { focalFrac ->
                        currentOnViewportChange(currentViewport.toggleDoubleTap(focalFrac))
                    },
                    onPinchZoomAndPan = { zoomChange, panDx, focalFrac, plotW ->
                        val next = currentViewport
                            .zoomedBy(zoomChange, focalScreenFraction = focalFrac)
                            .pannedByScreenDelta(panDx, plotW)
                        currentOnViewportChange(next)
                    },
                    onHorizontalDrag = { touchX, deltaX, plotW ->
                        if (currentViewport.isZoomed) {
                            currentOnViewportChange(currentViewport.pannedByScreenDelta(deltaX, plotW))
                        } else {
                            selectNearest(touchX)
                        }
                    },
                )
            },
    ) {
        val leftPad = maxLabelWidthPx + 10.dp.toPx()
        val rightPad = 14.dp.toPx()
        val topPad = 14.dp.toPx()
        val bottomPad = 36.dp.toPx()

        val usableW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
        val usableH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
        cachedPlotBounds = leftPad to (leftPad + usableW)
        val range = (bounds.maxTick.toDouble() - bounds.minTick.toDouble()).coerceAtLeast(1.0)

        fun yForValue(v: Double): Float {
            val norm = ((v - bounds.minTick.toDouble()) / range).toFloat()
            return topPad + (1f - norm) * usableH
        }

        // 1. Horizontal minor + major grid lines + Y-axis tick marks & labels
        tickLayouts.forEachIndexed { idx, (tick, layout) ->
            val y = yForValue(tick.toDouble())
            drawLine(
                color = majorGridColor,
                start = Offset(leftPad, y),
                end = Offset(leftPad + usableW, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = gridDashEffect,
            )
            // Small axis tick mark
            drawLine(
                color = axisSpineColor,
                start = Offset(leftPad - 4.dp.toPx(), y),
                end = Offset(leftPad, y),
                strokeWidth = 1.dp.toPx(),
            )
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(
                    x = (leftPad - layout.size.width - 7.dp.toPx()).coerceAtLeast(0f),
                    y = (y - layout.size.height / 2f).coerceIn(0f, size.height - bottomPad - layout.size.height),
                ),
            )
            // Minor half-step horizontal gridline
            if (idx < tickLayouts.lastIndex) {
                val nextTick = tickLayouts[idx + 1].first
                val midVal = (tick + nextTick) / 2.0
                val midY = yForValue(midVal)
                drawLine(
                    color = minorGridColor,
                    start = Offset(leftPad, midY),
                    end = Offset(leftPad + usableW, midY),
                    strokeWidth = 0.75.dp.toPx(),
                )
            }
        }

        // Vertical time gridlines (8 lines total: solid left Y-axis spine + 7 dashed vertical lines)
        xTickFractions.forEach { frac ->
            val x = leftPad + frac * usableW
            if (frac > 0f) {
                drawLine(
                    color = majorGridColor,
                    start = Offset(x, topPad),
                    end = Offset(x, topPad + usableH),
                    strokeWidth = 0.9.dp.toPx(),
                    pathEffect = gridDashEffect,
                )
            }
            drawLine(
                color = axisSpineColor,
                start = Offset(x, topPad + usableH),
                end = Offset(x, topPad + usableH + 4.dp.toPx()),
                strokeWidth = 1.dp.toPx(),
            )
        }

        // Axis spines (Y left spine and X bottom spine)
        drawLine(
            color = axisSpineColor,
            start = Offset(leftPad, topPad),
            end = Offset(leftPad, topPad + usableH),
            strokeWidth = 1.1.dp.toPx(),
        )
        drawLine(
            color = axisSpineColor,
            start = Offset(leftPad, topPad + usableH),
            end = Offset(leftPad + usableW, topPad + usableH),
            strokeWidth = 1.1.dp.toPx(),
        )

        // 2. Time-proportional coordinates mapped to zoomed viewport (unclamped Y inside clipRect)
        val visStart = viewport.startFraction
        val visSpan = viewport.visibleSpanFraction.coerceAtLeast(0.001f)
        val coords = points.mapIndexed { idx, pt ->
            val u = if (timeSpanMs > 0L) {
                (pt.timestampMs - minTimeMs).toFloat() / timeSpanMs.toFloat()
            } else {
                idx.toFloat() / (points.size - 1).coerceAtLeast(1)
            }
            val zoomedNormX = (u - visStart) / visSpan
            Offset(
                x = leftPad + zoomedNormX * usableW,
                y = yForValue(pt.count.toDouble()),
            )
        }
        cachedCoords = coords

        clipRect(
            left = leftPad,
            top = topPad - 4.dp.toPx(),
            right = leftPad + usableW,
            bottom = topPad + usableH,
        ) {
            // 4. Area fill under curve
            fillPath.reset()
            coords.forEachIndexed { idx, pt ->
                if (idx == 0) {
                    fillPath.moveTo(pt.x, pt.y)
                } else {
                    val prev = coords[idx - 1]
                    when (plotStyle) {
                        ChartPlotStyle.LINEAR -> {
                            fillPath.lineTo(pt.x, pt.y)
                        }
                        ChartPlotStyle.SMOOTH -> {
                            val midX = (prev.x + pt.x) * 0.5f
                            fillPath.cubicTo(midX, prev.y, midX, pt.y, pt.x, pt.y)
                        }
                    }
                }
            }
            fillPath.lineTo(coords.last().x, topPad + usableH)
            fillPath.lineTo(coords.first().x, topPad + usableH)
            fillPath.close()
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.24f),
                        accentColor.copy(alpha = 0.02f),
                    ),
                    startY = topPad,
                    endY = topPad + usableH,
                ),
            )

            // 5. Color-coded segments for trend precision
            val strokeWidth = 2.6.dp.toPx()
            val lineStroke = Stroke(
                width = strokeWidth,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            )
            for (i in 0 until coords.lastIndex) {
                val a = coords[i]
                val b = coords[i + 1]
                if (b.x < leftPad - 4f || a.x > leftPad + usableW + 4f) continue
                val nextPt = points[i + 1]
                val segColor = when {
                    nextPt.count > points[i].count && nextPt.delta >= minAlertDelta -> accentColor
                    nextPt.count > points[i].count -> SignalEmerald
                    nextPt.count < points[i].count -> SignalAmber
                    else -> accentColor.copy(alpha = 0.65f)
                }
                segPath.reset()
                segPath.moveTo(a.x, a.y)
                when (plotStyle) {
                    ChartPlotStyle.LINEAR -> {
                        segPath.lineTo(b.x, b.y)
                    }
                    ChartPlotStyle.SMOOTH -> {
                        val midX = (a.x + b.x) * 0.5f
                        segPath.cubicTo(midX, a.y, midX, b.y, b.x, b.y)
                    }
                }
                drawPath(
                    path = segPath,
                    color = segColor,
                    style = lineStroke,
                )
            }

            // 6. Dual crosshairs (vertical + horizontal) for selected reading
            if (selectedIndex != null && selectedIndex in coords.indices) {
                val selPt = coords[selectedIndex]
                drawLine(
                    color = crosshairColor,
                    start = Offset(selPt.x, topPad),
                    end = Offset(selPt.x, topPad + usableH),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = crosshairDashEffect,
                )
                drawLine(
                    color = crosshairColor,
                    start = Offset(leftPad, selPt.y),
                    end = Offset(leftPad + usableW, selPt.y),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = crosshairDashEffect,
                )
            }

            // 7. Data point markers inside visible region (hidden when continuous line mode is enabled)
            if (!hideDots) {
                val visibleDotsCount = coords.count { it.x in (leftPad - 8f)..(leftPad + usableW + 8f) }
                val denseMode = visibleDotsCount > 45
                coords.forEachIndexed { idx, pt ->
                    if (pt.x < leftPad - 12f || pt.x > leftPad + usableW + 12f) return@forEachIndexed
                    val item = points[idx]
                    val isSelected = idx == selectedIndex
                    val isImportant = isSelected ||
                        idx == 0 ||
                        idx == coords.lastIndex ||
                        item.delta >= minAlertDelta ||
                        item.direction == ChangeDirection.DECREASED

                    if (!denseMode || isImportant) {
                        val dotColor = when {
                            item.isLiveTail -> accentColor
                            item.delta >= minAlertDelta -> accentColor
                            item.direction == ChangeDirection.INCREASED -> SignalEmerald
                            item.direction == ChangeDirection.DECREASED -> SignalAmber
                            else -> accentColor
                        }

                        if (isSelected || item.delta >= minAlertDelta) {
                            drawCircle(
                                color = dotColor.copy(alpha = if (isSelected) 0.30f else 0.20f),
                                radius = if (isSelected) 10.dp.toPx() else 7.5.dp.toPx(),
                                center = pt,
                            )
                        }

                        val baseRadius = when {
                            isSelected -> 5.5.dp.toPx()
                            denseMode -> 2.8.dp.toPx()
                            else -> 3.8.dp.toPx()
                        }
                        drawCircle(
                            color = dotColor,
                            radius = baseRadius,
                            center = pt,
                        )
                        drawCircle(
                            color = surfaceColor,
                            radius = (baseRadius * 0.45f),
                            center = pt,
                        )
                    }
                }
            }

            // Floating exact value tooltip bubble on Canvas when a point is selected
            if (selectedIndex != null && selectedIndex in coords.indices && selectedTooltipLayout != null) {
                val selPt = coords[selectedIndex]
                if (selPt.x in leftPad..(leftPad + usableW)) {
                    val padH = 7.dp.toPx()
                    val padV = 4.dp.toPx()
                    val boxW = selectedTooltipLayout.size.width + padH * 2f
                    val boxH = selectedTooltipLayout.size.height + padV * 2f
                    val boxX = (selPt.x - boxW / 2f).coerceIn(leftPad + 4.dp.toPx(), (leftPad + usableW - boxW - 4.dp.toPx()).coerceAtLeast(leftPad + 4.dp.toPx()))
                    val boxY = if (selPt.y - boxH - 12.dp.toPx() >= topPad) {
                        selPt.y - boxH - 12.dp.toPx()
                    } else {
                        (selPt.y + 12.dp.toPx()).coerceAtMost((topPad + usableH - boxH - 2.dp.toPx()).coerceAtLeast(topPad))
                    }
                    drawRoundRect(
                        color = tooltipBgColor.copy(alpha = 0.94f),
                        topLeft = Offset(boxX, boxY),
                        size = Size(boxW, boxH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    )
                    drawRoundRect(
                        color = accentColor.copy(alpha = 0.65f),
                        topLeft = Offset(boxX, boxY),
                        size = Size(boxW, boxH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    drawText(
                        textLayoutResult = selectedTooltipLayout,
                        topLeft = Offset(boxX + padH, boxY + padV),
                    )
                }
            }
        }

        // Highlighted Y-axis value pill for selected crosshair
        if (selectedIndex != null && selectedIndex in coords.indices && selectedYBadgeLayout != null) {
            val selY = coords[selectedIndex].y
            if (selY in topPad..(topPad + usableH)) {
                val padH = 4.dp.toPx()
                val padV = 2.dp.toPx()
                val pillW = selectedYBadgeLayout.size.width + padH * 2f
                val pillH = selectedYBadgeLayout.size.height + padV * 2f
                val pillX = (leftPad - pillW - 4.dp.toPx()).coerceAtLeast(0f)
                val pillY = (selY - pillH / 2f).coerceIn(topPad, (topPad + usableH - pillH).coerceAtLeast(topPad))
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(pillX, pillY),
                    size = Size(pillW, pillH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                )
                drawText(
                    textLayoutResult = selectedYBadgeLayout,
                    topLeft = Offset(pillX + padH, pillY + padV),
                )
            }
        }

        // 8. X-axis stacked Date (top) + Time (bottom) under every vertical line
        val dateY = topPad + usableH + 5.dp.toPx()
        val lineGapPx = 1.dp.toPx()
        val minLabelGap = 2.dp.toPx()
        val pairWidths = xAxisLayouts.map { (_, dateLayout, timeLayout) ->
            maxOf(dateLayout.size.width, timeLayout.size.width).toFloat()
        }
        val tickXs = xAxisLayouts.map { (frac, _, _) -> leftPad + frac * usableW }
        val packedPositions = computePackedAxisLabelPositions(
            tickXs = tickXs,
            widths = pairWidths,
            leftBound = leftPad,
            rightBound = (leftPad + usableW + 6.dp.toPx()).coerceAtMost(size.width - 2.dp.toPx()),
            minGap = minLabelGap,
        )
        xAxisLayouts.forEachIndexed { idx, (_, dateLayout, timeLayout) ->
            val pairX = packedPositions[idx] ?: return@forEachIndexed
            val pairWidth = pairWidths[idx]
            val dateX = pairX + (pairWidth - dateLayout.size.width) / 2f
            val timeX = pairX + (pairWidth - timeLayout.size.width) / 2f
            val timeY = dateY + dateLayout.size.height + lineGapPx
            drawText(textLayoutResult = dateLayout, topLeft = Offset(dateX, dateY))
            drawText(textLayoutResult = timeLayout, topLeft = Offset(timeX, timeY))
        }
    }
}

@Composable
private fun PointInspectorBanner(
    point: ChartPoint,
    previousPoint: ChartPoint?,
    pointIndex: Int,
    totalPoints: Int,
    accentColor: Color,
    minAlertDelta: Long,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onDismiss: () -> Unit,
) {
    val deltaText = when {
        point.isLiveTail && point.delta == 0L -> "آخر فحص (ثابت)"
        point.direction == ChangeDirection.BASELINE -> "قراءة مرجعية"
        point.delta > 0L || point.delta < 0L -> CountFormatter.formatDelta(point.delta)
        else -> "ثابت"
    }
    val pctText = previousPoint?.let { prev ->
        if (point.delta != 0L) formatSignedPercentChange(prev.count, point.count) else null
    }
    val elapsedText = previousPoint?.let { prev ->
        val dt = (point.timestampMs - prev.timestampMs).coerceAtLeast(0L)
        if (dt > 0L) "بعد ${formatElapsedDurationArabic(dt)} من السابقة" else null
    }
    val deltaColor = when {
        point.delta >= minAlertDelta -> accentColor
        point.delta > 0L -> SignalEmerald
        point.delta < 0L -> SignalAmber
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chart_point_inspector"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, deltaColor.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = CountFormatter.formatCount(point.count),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = deltaColor.copy(alpha = 0.16f),
                    ) {
                        val badgeLabel = if (pctText != null) "$deltaText ($pctText)" else deltaText
                        Text(
                            text = badgeLabel,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = deltaColor,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onPrevious,
                        enabled = pointIndex > 0,
                        modifier = Modifier.testTag("chart_inspect_prev"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.chart_prev_point),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Text(
                        text = "${pointIndex + 1}/$totalPoints",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    IconButton(
                        onClick = onNext,
                        enabled = pointIndex < totalPoints - 1,
                        modifier = Modifier.testTag("chart_inspect_next"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.chart_next_point),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "إغلاق المعاينة",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            val detailLine = buildString {
                append(TimeFormatter.formatDateTime12h(point.timestampMs))
                if (previousPoint != null) {
                    append(" • من ")
                    append(CountFormatter.formatCount(previousPoint.count))
                    append(" ← ")
                    append(CountFormatter.formatCount(point.count))
                }
                if (elapsedText != null) {
                    append(" • ")
                    append(elapsedText)
                }
            }
            Text(
                text = detailLine,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomChartFilterDialog(
    initialFilter: CustomChartFilter,
    validSnapshots: List<MonitorSnapshotEntity>,
    lastKnownCount: Long?,
    lastCheckTimestampMs: Long?,
    accentColor: Color,
    onDismiss: () -> Unit,
    onApply: (CustomChartFilter) -> Unit,
) {
    var selectedUnit by remember { mutableStateOf(initialFilter.unit) }
    var valueInput by remember {
        mutableStateOf(initialFilter.value.coerceIn(1, initialFilter.unit.maxValue).toString())
    }

    val parsedValue = valueInput.trim().toIntOrNull()
    val isValidValue = parsedValue != null && parsedValue in 1..selectedUnit.maxValue
    val previewCount = remember(selectedUnit, parsedValue, isValidValue, validSnapshots, lastKnownCount, lastCheckTimestampMs) {
        if (!isValidValue || parsedValue == null) {
            null
        } else {
            buildTelemetryChartPoints(
                validSnapshots = validSnapshots,
                lastKnownCount = lastKnownCount,
                lastCheckTimestampMs = lastCheckTimestampMs,
                window = ChartTimeWindow.CUSTOM,
                customFilter = CustomChartFilter(unit = selectedUnit, value = parsedValue),
            ).size
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = AppIcons.Filled.Tune,
                    contentDescription = null,
                    tint = accentColor,
                )
                Text(
                    text = stringResource(R.string.chart_custom_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.chart_custom_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CustomChartFilterUnit.entries.forEach { unit ->
                        FilterChip(
                            selected = selectedUnit == unit,
                            onClick = {
                                selectedUnit = unit
                                val currentNum = valueInput.trim().toIntOrNull()
                                if (currentNum == null || currentNum !in 1..unit.maxValue) {
                                    valueInput = unit.presets.first().toString()
                                }
                            },
                            label = {
                                Text(
                                    text = stringResource(unit.labelRes),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accentColor.copy(alpha = 0.14f),
                                selectedLabelColor = accentColor,
                            ),
                            modifier = Modifier.testTag("custom_chart_unit_${unit.name.lowercase()}"),
                        )
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    selectedUnit.presets.forEach { preset ->
                        val isPresetSelected = parsedValue == preset
                        FilterChip(
                            selected = isPresetSelected,
                            onClick = { valueInput = preset.toString() },
                            label = {
                                Text(
                                    text = CustomChartFilter(selectedUnit, preset).formatValueUnit(),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                            modifier = Modifier.testTag("custom_chart_preset_$preset"),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            val next = ((parsedValue ?: 1) - 1).coerceAtLeast(1)
                            valueInput = next.toString()
                        },
                        enabled = (parsedValue ?: 1) > 1,
                        modifier = Modifier.testTag("custom_chart_decrement"),
                    ) {
                        Text(
                            text = "−",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    OutlinedTextField(
                        value = valueInput,
                        onValueChange = { raw ->
                            valueInput = raw.filter { it.isDigit() }.take(5)
                        },
                        label = { Text(stringResource(R.string.chart_custom_value_label)) },
                        suffix = { Text(stringResource(selectedUnit.labelRes)) },
                        singleLine = true,
                        isError = valueInput.isNotEmpty() && !isValidValue,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_chart_value_input"),
                    )

                    FilledTonalIconButton(
                        onClick = {
                            val next = ((parsedValue ?: 0) + 1).coerceAtMost(selectedUnit.maxValue)
                            valueInput = next.toString()
                        },
                        enabled = (parsedValue ?: 0) < selectedUnit.maxValue,
                        modifier = Modifier.testTag("custom_chart_increment"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "زيادة",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                if (valueInput.isNotEmpty() && !isValidValue) {
                    Text(
                        text = stringResource(
                            R.string.chart_custom_invalid,
                            CountFormatter.formatCount(selectedUnit.maxValue.toLong()),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                if (previewCount != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.chart_custom_preview,
                                CountFormatter.formatCount(previewCount.toLong()),
                            ),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val v = parsedValue ?: return@Button
                    onApply(CustomChartFilter(unit = selectedUnit, value = v))
                },
                enabled = isValidValue,
                modifier = Modifier.testTag("custom_chart_apply_button"),
            ) {
                Text(stringResource(R.string.chart_custom_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.chart_custom_cancel))
            }
        },
    )
}

private fun filterSnapshotsByWindow(
    sorted: List<MonitorSnapshotEntity>,
    window: ChartTimeWindow,
    customFilter: CustomChartFilter = CustomChartFilter(),
    nowMs: Long = System.currentTimeMillis(),
): List<MonitorSnapshotEntity> {
    if (sorted.isEmpty()) return emptyList()
    return when (window) {
        ChartTimeWindow.ALL -> sorted
        ChartTimeWindow.LAST_24H -> filterSinceWithAnchor(sorted, nowMs - 24L * 3600_000L)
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

