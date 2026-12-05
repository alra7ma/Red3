package com.example.ui.components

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

private enum class ChartTimeWindow(val label: String) {
    ALL("الكل"),
    LAST_24H("٢٤ ساعة"),
    LAST_1H("آخر ساعة"),
    LAST_20("آخر ٢٠"),
}

private enum class ChartPlotStyle(val labelRes: Int) {
    LINEAR(R.string.chart_style_line),
    STEPPED(R.string.chart_style_stepped),
    SMOOTH(R.string.chart_style_smooth),
}

private data class ChartPoint(
    val timestampMs: Long,
    val count: Long,
    val delta: Long,
    val direction: ChangeDirection,
    val isLiveTail: Boolean = false,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelemetrySparklineCard(
    points: List<MonitorSnapshotEntity>,
    lastKnownCount: Long? = null,
    lastCheckTimestampMs: Long? = null,
    accentColor: Color = VodafoneCrimson,
    minAlertDelta: Long = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong(),
    modifier: Modifier = Modifier,
) {
    var selectedWindow by remember { mutableStateOf(ChartTimeWindow.ALL) }
    var plotStyle by remember { mutableStateOf(ChartPlotStyle.LINEAR) }
    var selectedIndex by remember { mutableStateOf<Int?>(null) }
    var zoomViewport by remember { mutableStateOf(ChartZoomViewport()) }
    var isChartExpanded by remember { mutableStateOf(false) }

    val validSnapshots = remember(points) {
        points.filter { it.currentCount != null }.sortedBy { it.timestampMs }
    }

    val chartPoints = remember(validSnapshots, selectedWindow, lastKnownCount, lastCheckTimestampMs) {
        val windowed = filterSnapshotsByWindow(validSnapshots, selectedWindow)
        val base = windowed.map {
            ChartPoint(
                timestampMs = it.timestampMs,
                count = it.currentCount ?: 0L,
                delta = it.delta,
                direction = it.direction,
            )
        }
        val last = base.lastOrNull()
        if (
            last != null &&
            lastKnownCount != null &&
            lastCheckTimestampMs != null &&
            lastCheckTimestampMs > last.timestampMs + 2_000L
        ) {
            base + ChartPoint(
                timestampMs = lastCheckTimestampMs,
                count = lastKnownCount,
                delta = lastKnownCount - last.count,
                direction = when {
                    lastKnownCount > last.count -> ChangeDirection.INCREASED
                    lastKnownCount < last.count -> ChangeDirection.DECREASED
                    else -> ChangeDirection.UNCHANGED
                },
                isLiveTail = true,
            )
        } else {
            base
        }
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
                        imageVector = Icons.AutoMirrored.Filled.ShowChart,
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

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ChartTimeWindow.entries.forEach { window ->
                        FilterChip(
                            selected = selectedWindow == window,
                            onClick = {
                                selectedWindow = window
                                selectedIndex = null
                                zoomViewport = zoomViewport.reset()
                            },
                            label = {
                                Text(
                                    text = window.label,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                            modifier = Modifier.testTag("chart_window_${window.name.lowercase()}"),
                        )
                    }
                    ChartPlotStyle.entries.forEach { style ->
                        FilterChip(
                            selected = plotStyle == style,
                            onClick = { plotStyle = style },
                            label = {
                                Text(
                                    text = stringResource(style.labelRes),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                            modifier = Modifier.testTag("chart_style_${style.name.lowercase()}"),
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

                val (visibleScaleValues, visibleStats) = remember(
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
                        isStepped = plotStyle == ChartPlotStyle.STEPPED,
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
                    targetValue = if (isChartExpanded) 340.dp else 214.dp,
                    label = "telemetryChartHeight",
                )

                ChartZoomControlBar(
                    viewport = zoomViewport,
                    isExpanded = isChartExpanded,
                    accentColor = accentColor,
                    tagPrefix = "telemetry_chart",
                    onZoomIn = {
                        val focal = safeSelectedIndex?.let { idx ->
                            val u = if (timeSpanMs > 0L) {
                                (chartPoints[idx].timestampMs - minTimeMs).toFloat() / timeSpanMs.toFloat()
                            } else {
                                idx.toFloat() / (chartPoints.size - 1).coerceAtLeast(1)
                            }
                            ((u - zoomViewport.startFraction) / zoomViewport.visibleSpanFraction).coerceIn(0f, 1f)
                        } ?: 0.5f
                        zoomViewport = zoomViewport.zoomedBy(1.5f, focalScreenFraction = focal)
                    },
                    onZoomOut = { zoomViewport = zoomViewport.zoomedBy(1f / 1.5f, focalScreenFraction = 0.5f) },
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
                        avg = visibleStats.avg,
                        plotStyle = plotStyle,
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
                        label = "تنبيه (≥${CountFormatter.formatCount(minAlertDelta)})",
                    )
                    LegendDot(color = MaterialTheme.colorScheme.primary, label = stringResource(R.string.chart_average))
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (zoomViewport.isZoomed) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.chart_visible_stats_tag),
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "${visibleStats.visiblePointCount} / ${chartPoints.size} قراءة",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                val avgFormatted = if (visibleStats.avg % 1.0 == 0.0) {
                    CountFormatter.formatCount(visibleStats.avg.roundToLong())
                } else {
                    String.format(Locale.US, "%,.1f", visibleStats.avg)
                }
                val netDelta = visibleStats.netDelta
                val netStr = when {
                    netDelta > 0L || netDelta < 0L -> CountFormatter.formatDelta(netDelta)
                    else -> "0"
                }
                val netColor = when {
                    netDelta > 0L -> SignalEmerald
                    netDelta < 0L -> SignalAmber
                    else -> MaterialTheme.colorScheme.onSurface
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ChartSummaryPill(
                        label = "الأعلى",
                        value = CountFormatter.formatCount(visibleStats.max),
                        valueColor = SignalEmerald,
                        modifier = Modifier.weight(1f),
                    )
                    ChartSummaryPill(
                        label = "الأدنى",
                        value = CountFormatter.formatCount(visibleStats.min),
                        valueColor = SignalAmber,
                        modifier = Modifier.weight(1f),
                    )
                    ChartSummaryPill(
                        label = stringResource(R.string.chart_average),
                        value = avgFormatted,
                        valueColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    ChartSummaryPill(
                        label = stringResource(R.string.chart_net_change),
                        value = netStr,
                        valueColor = netColor,
                        modifier = Modifier.weight(1f),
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
    avg: Double,
    plotStyle: ChartPlotStyle,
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
    val avgLineColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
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
    val avgBadgeStyle = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        color = avgLineColor,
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

    val avgLabel = remember(avg) {
        if (avg % 1.0 == 0.0) CountFormatter.formatCount(avg.roundToLong())
        else String.format(Locale.US, "%,.1f", avg)
    }
    val avgLayout = remember(avgLabel, avgBadgeStyle) {
        textMeasurer.measure("μ $avgLabel", avgBadgeStyle)
    }

    val xTickFractions = remember(isExpanded, visSpanMs) {
        if (visSpanMs <= 0L) listOf(0f, 1f)
        else if (isExpanded) listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        else listOf(0f, 0.5f, 1f)
    }
    val xAxisLayouts = remember(visStartMs, visSpanMs, timeSpanMs, xTickFractions, axisTextStyle) {
        xTickFractions.map { frac ->
            val ts = visStartMs + (visSpanMs * frac).toLong()
            val formatted = formatAdaptiveAxisTime(ts, visSpanMs, timeSpanMs)
            frac to textMeasurer.measure(formatted, axisTextStyle)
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
    val avgDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 7f), 0f) }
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
                val leftPad = maxLabelWidthPx + 12.dp.toPx()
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
        val leftPad = maxLabelWidthPx + 12.dp.toPx()
        val rightPad = 14.dp.toPx()
        val topPad = 14.dp.toPx()
        val bottomPad = 26.dp.toPx()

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

        // Vertical time gridlines
        xTickFractions.forEach { frac ->
            val x = leftPad + frac * usableW
            if (frac > 0f && frac < 1f) {
                drawLine(
                    color = minorGridColor,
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

        // 2. Average horizontal reference line
        if (avg in bounds.minTick.toDouble()..bounds.maxTick.toDouble()) {
            val avgY = yForValue(avg)
            drawLine(
                color = avgLineColor,
                start = Offset(leftPad, avgY),
                end = Offset(leftPad + usableW, avgY),
                strokeWidth = 1.25.dp.toPx(),
                pathEffect = avgDashEffect,
            )
            drawText(
                textLayoutResult = avgLayout,
                topLeft = Offset(
                    x = (leftPad + usableW - avgLayout.size.width - 3.dp.toPx()).coerceAtLeast(leftPad),
                    y = (avgY - avgLayout.size.height - 2.dp.toPx()).coerceAtLeast(0f),
                ),
            )
        }

        // 3. Time-proportional coordinates mapped to zoomed viewport (unclamped Y inside clipRect)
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
                        ChartPlotStyle.STEPPED -> {
                            fillPath.lineTo(pt.x, prev.y)
                            fillPath.lineTo(pt.x, pt.y)
                        }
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
                    ChartPlotStyle.STEPPED -> {
                        segPath.lineTo(b.x, a.y)
                        segPath.lineTo(b.x, b.y)
                    }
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

            // 7. Data point markers inside visible region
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

        // 8. X-axis adaptive time labels (zero overlap)
        val axisY = topPad + usableH + 6.dp.toPx()
        var lastRightEdge = -Float.MAX_VALUE
        val minLabelGap = 10.dp.toPx()
        xAxisLayouts.forEachIndexed { idx, (frac, layout) ->
            val rawX = when (idx) {
                0 -> leftPad
                xAxisLayouts.lastIndex -> leftPad + usableW - layout.size.width
                else -> leftPad + frac * usableW - layout.size.width / 2f
            }
            val clampedX = rawX.coerceIn(leftPad, (leftPad + usableW - layout.size.width).coerceAtLeast(leftPad))
            val isLast = idx == xAxisLayouts.lastIndex
            if (isLast) {
                if (clampedX >= lastRightEdge + 6.dp.toPx() || idx == 0) {
                    drawText(textLayoutResult = layout, topLeft = Offset(clampedX, axisY))
                }
            } else {
                val nextLastWidth = xAxisLayouts.last().second.size.width
                val maxAllowedRight = leftPad + usableW - nextLastWidth - minLabelGap
                if (clampedX >= lastRightEdge + minLabelGap && clampedX + layout.size.width <= maxAllowedRight) {
                    drawText(textLayoutResult = layout, topLeft = Offset(clampedX, axisY))
                    lastRightEdge = clampedX + layout.size.width
                } else if (idx == 0) {
                    drawText(textLayoutResult = layout, topLeft = Offset(clampedX, axisY))
                    lastRightEdge = clampedX + layout.size.width
                }
            }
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
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(36.dp)
                            .testTag("chart_inspect_prev"),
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
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(36.dp)
                            .testTag("chart_inspect_next"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.chart_next_point),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(36.dp),
                    ) {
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

@Composable
private fun ChartSummaryPill(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun filterSnapshotsByWindow(
    sorted: List<MonitorSnapshotEntity>,
    window: ChartTimeWindow,
): List<MonitorSnapshotEntity> {
    if (sorted.isEmpty()) return emptyList()
    val now = System.currentTimeMillis()
    return when (window) {
        ChartTimeWindow.ALL -> sorted
        ChartTimeWindow.LAST_20 -> sorted.takeLast(20)
        ChartTimeWindow.LAST_24H -> filterSinceWithAnchor(sorted, now - 24 * 3600_000L)
        ChartTimeWindow.LAST_1H -> filterSinceWithAnchor(sorted, now - 3600_000L)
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
