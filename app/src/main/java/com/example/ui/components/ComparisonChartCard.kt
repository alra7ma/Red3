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
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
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
import com.example.model.CounterProfile
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald
import com.example.util.CountFormatter
import com.example.util.TimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class CompareWindow(val label: String, val durationMs: Long?) {
    ALL("الكل", null),
    LAST_24H("٢٤ ساعة", 24L * 60L * 60L * 1000L),
    LAST_1H("آخر ساعة", 60L * 60L * 1000L),
}

private enum class CompareScaleMode(val label: String) {
    NORMALIZED("نسبة الحركة (%)"),
    ACTUAL("القيم الفعلية"),
}

private data class CounterSeries(
    val profile: CounterProfile,
    val color: Color,
    val points: List<MonitorSnapshotEntity>,
)

private data class SyncBurstEvent(
    val timestampMs: Long,
    val items: List<Pair<CounterProfile, Long>>,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ComparisonChartCard(
    counters: List<CounterProfile>,
    allSnapshots: List<MonitorSnapshotEntity>,
    modifier: Modifier = Modifier,
) {
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var window by remember { mutableStateOf(CompareWindow.ALL) }
    var scaleMode by remember { mutableStateOf(CompareScaleMode.ACTUAL) }
    var inspectTimestampMs by remember { mutableStateOf<Long?>(null) }
    var zoomViewport by remember { mutableStateOf(ChartZoomViewport()) }
    var isChartExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(counters, allSnapshots) {
        val validKeys = counters.map { it.key }.toSet()
        val current = selectedKeys.intersect(validKeys)
        if (current.isEmpty() && counters.isNotEmpty()) {
            val withData = counters.filter { c ->
                allSnapshots.any { it.counterKey == c.key && it.currentCount != null }
            }.map { it.key }
            selectedKeys = if (withData.size >= 2) {
                withData.take(4).toSet()
            } else {
                counters.take(3).map { it.key }.toSet()
            }
        } else if (current != selectedKeys) {
            selectedKeys = current
        }
    }

    val nowMs = remember(allSnapshots) { System.currentTimeMillis() }
    val cutoffMs = window.durationMs?.let { nowMs - it } ?: 0L

    val activeSeries = remember(counters, allSnapshots, selectedKeys, cutoffMs) {
        counters.mapNotNull { profile ->
            if (!selectedKeys.contains(profile.key)) return@mapNotNull null
            val sortedAll = allSnapshots
                .asSequence()
                .filter { it.counterKey == profile.key && it.currentCount != null }
                .sortedBy { it.timestampMs }
                .toList()
            val raw = if (cutoffMs <= 0L) {
                sortedAll
            } else {
                val firstInside = sortedAll.indexOfFirst { it.timestampMs >= cutoffMs }
                if (firstInside == -1) emptyList()
                else sortedAll.subList((firstInside - 1).coerceAtLeast(0), sortedAll.size)
            }
            val color = Color(profile.effectiveAccentColorArgb)
            CounterSeries(profile = profile, color = color, points = raw)
        }
    }

    val populatedSeries = remember(activeSeries) {
        activeSeries.filter { it.points.isNotEmpty() }
    }

    val syncBursts = remember(populatedSeries) {
        detectSynchronizedBursts(populatedSeries)
    }

    val mergedTimestamps = remember(populatedSeries) {
        populatedSeries
            .flatMap { s -> s.points.map { it.timestampMs } }
            .distinct()
            .sorted()
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("comparison_chart_card"),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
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
                            imageVector = Icons.AutoMirrored.Filled.CompareArrows,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.chart_comparison_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Text(
                            text = "${activeSeries.size} عدادات",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                            ),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.chart_comparison_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(10.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    counters.forEach { counter ->
                        val color = Color(counter.effectiveAccentColorArgb)
                        val isSelected = selectedKeys.contains(counter.key)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                val next = if (isSelected) {
                                    if (selectedKeys.size > 1) selectedKeys - counter.key else selectedKeys
                                } else {
                                    selectedKeys + counter.key
                                }
                                selectedKeys = next
                                inspectTimestampMs = null
                            },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(color),
                                )
                            },
                            label = {
                                val countSuffix = counter.stats.lastKnownCount?.let {
                                    " (${CountFormatter.formatCount(it)})"
                                }.orEmpty()
                                Text(
                                    text = "${counter.shortTitle}$countSuffix",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = color.copy(alpha = 0.14f),
                                selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                            ),
                            modifier = Modifier.testTag("compare_chip_${counter.key}"),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    CompareScaleMode.entries.forEach { mode ->
                        FilterChip(
                            selected = scaleMode == mode,
                            onClick = { scaleMode = mode },
                            label = {
                                Text(text = mode.label, style = MaterialTheme.typography.labelSmall)
                            },
                            modifier = Modifier.testTag("compare_scale_${mode.name.lowercase()}"),
                        )
                    }
                    CompareWindow.entries.forEach { w ->
                        FilterChip(
                            selected = window == w,
                            onClick = {
                                window = w
                                inspectTimestampMs = null
                                zoomViewport = zoomViewport.reset()
                            },
                            label = {
                                Text(text = w.label, style = MaterialTheme.typography.labelSmall)
                            },
                            modifier = Modifier.testTag("compare_window_${w.name.lowercase()}"),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (mergedTimestamps.size < 2) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    ) {
                        Text(
                            text = "يلزم قراءتان على الأقل لعرض المقارنة.",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    val minTs = mergedTimestamps.first()
                    val maxTs = mergedTimestamps.last().coerceAtLeast(minTs + 1L)
                    val animatedHeight by animateDpAsState(
                        targetValue = if (isChartExpanded) 360.dp else 236.dp,
                        label = "comparisonChartHeight",
                    )

                    ChartZoomControlBar(
                        viewport = zoomViewport,
                        isExpanded = isChartExpanded,
                        accentColor = MaterialTheme.colorScheme.primary,
                        tagPrefix = "comparison_chart",
                        onZoomIn = { zoomViewport = zoomViewport.zoomedBy(1.5f, focalScreenFraction = 0.5f) },
                        onZoomOut = { zoomViewport = zoomViewport.zoomedBy(1f / 1.5f, focalScreenFraction = 0.5f) },
                        onResetZoom = { zoomViewport = zoomViewport.reset() },
                        onPanProgressChange = { progress -> zoomViewport = zoomViewport.withPanProgress(progress) },
                        onToggleExpanded = { isChartExpanded = !isChartExpanded },
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    inspectTimestampMs?.let { ts ->
                        val stepIndex = mergedTimestamps.indexOfFirst { it >= ts }.let { idx ->
                            if (idx == -1) mergedTimestamps.lastIndex else idx
                        }
                        ComparisonInspectBanner(
                            timestampMs = ts,
                            series = populatedSeries,
                            canStepPrev = stepIndex > 0,
                            canStepNext = stepIndex < mergedTimestamps.lastIndex,
                            onStepPrev = {
                                if (stepIndex > 0) {
                                    inspectTimestampMs = mergedTimestamps[stepIndex - 1]
                                }
                            },
                            onStepNext = {
                                if (stepIndex < mergedTimestamps.lastIndex) {
                                    inspectTimestampMs = mergedTimestamps[stepIndex + 1]
                                }
                            },
                            onDismiss = { inspectTimestampMs = null },
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    MultiSeriesCanvas(
                        series = populatedSeries,
                        mergedTimestamps = mergedTimestamps,
                        minTs = minTs,
                        maxTs = maxTs,
                        scaleMode = scaleMode,
                        inspectTimestampMs = inspectTimestampMs,
                        viewport = zoomViewport,
                        canvasHeight = animatedHeight,
                        isExpanded = isChartExpanded,
                        onInspectTimestamp = { inspectTimestampMs = it },
                        onViewportChange = { zoomViewport = it },
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(
                1.dp,
                if (syncBursts.isNotEmpty()) SignalEmerald.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
            ),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = SignalEmerald,
                    )
                    Text(
                        text = "توقيتات الطرح المتزامنة",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }

                if (syncBursts.isEmpty()) {
                    Text(
                        text = "لا يوجد ارتفاع متزامن خلال آخر ١٠ دقائق.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "أوقات ارتفاع أكثر من عداد معاً:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    syncBursts.take(5).forEach { burst ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = SignalEmerald.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, SignalEmerald.copy(alpha = 0.25f)),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = TimeFormatter.formatDateTime12h(burst.timestampMs),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = SignalEmerald,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = burst.items.joinToString(" • ") { (profile, delta) ->
                                        "${profile.shortTitle} (${CountFormatter.formatDelta(delta)})"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (activeSeries.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "ملخص أداء العدادات المختارة",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    activeSeries.forEachIndexed { index, item ->
                        if (index > 0) HorizontalDivider()
                        val counts = item.points.mapNotNull { it.currentCount }
                        val latest = counts.lastOrNull() ?: item.profile.stats.lastKnownCount
                        val first = counts.firstOrNull()
                        val net = if (latest != null && first != null) latest - first else 0L
                        val minVal = counts.minOrNull() ?: item.profile.stats.minObservedCount
                        val maxVal = counts.maxOrNull() ?: item.profile.stats.maxObservedCount
                        val incTotal = item.points.count { it.direction == ChangeDirection.INCREASED }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(item.color),
                                )
                                Column {
                                    Text(
                                        text = item.profile.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val minLabel = minVal?.let { CountFormatter.formatCount(it) } ?: "—"
                                    val maxLabel = maxVal?.let { CountFormatter.formatCount(it) } ?: "—"
                                    Text(
                                        text = "أدنى: $minLabel • أعلى: $maxLabel • زيادات: $incTotal",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = latest?.let { CountFormatter.formatCount(it) } ?: "—",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                                if (net != 0L) {
                                    Text(
                                        text = CountFormatter.formatDelta(net),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = if (net > 0L) SignalEmerald else SignalAmber,
                                    )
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
private fun ComparisonInspectBanner(
    timestampMs: Long,
    series: List<CounterSeries>,
    canStepPrev: Boolean,
    canStepNext: Boolean,
    onStepPrev: () -> Unit,
    onStepNext: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = TimeFormatter.formatDateTime12h(timestampMs),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onStepPrev,
                        enabled = canStepPrev,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.chart_prev_point),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onStepNext,
                        enabled = canStepNext,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.chart_next_point),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "إغلاق المعاينة",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            series.forEach { s ->
                val nearest = s.points.lastOrNull { it.timestampMs <= timestampMs } ?: s.points.firstOrNull()
                val count = nearest?.currentCount
                if (count != null) {
                    val deltaTag = when {
                        nearest.delta > 0L || nearest.delta < 0L -> " (${CountFormatter.formatDelta(nearest.delta)})"
                        else -> ""
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(s.color),
                        )
                        Text(
                            text = "${s.profile.shortTitle}: ${CountFormatter.formatCount(count)}$deltaTag • ${TimeFormatter.formatTime12h(nearest.timestampMs)}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiSeriesCanvas(
    series: List<CounterSeries>,
    mergedTimestamps: List<Long>,
    minTs: Long,
    maxTs: Long,
    scaleMode: CompareScaleMode,
    inspectTimestampMs: Long?,
    viewport: ChartZoomViewport,
    canvasHeight: Dp,
    isExpanded: Boolean,
    onInspectTimestamp: (Long) -> Unit,
    onViewportChange: (ChartZoomViewport) -> Unit,
) {
    val textMeasurer = rememberTextMeasurer()
    val axisSpineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
    val minorGridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.13f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val crosshairColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val labelStyle = TextStyle(
        color = labelColor,
        fontSize = 10.sp,
        fontFamily = JetBrainsMonoFamily,
    )

    val fullSpanMs = (maxTs - minTs).coerceAtLeast(1L)
    val visMinTs = minTs + (fullSpanMs * viewport.startFraction).toLong()
    val visMaxTs = (minTs + (fullSpanMs * viewport.endFraction).toLong()).coerceAtLeast(visMinTs + 1L)
    val visSpanMs = (visMaxTs - visMinTs).coerceAtLeast(1L)
    val visSpanFloat = visSpanMs.toFloat()

    val visibleCounts = remember(series, visMinTs, visMaxTs, viewport) {
        if (!viewport.isZoomed) {
            series.flatMap { s -> s.points.mapNotNull { it.currentCount } }
        } else {
            series.flatMap { s ->
                val pts = s.points.mapNotNull { p -> p.currentCount?.let { p.timestampMs to it } }
                if (pts.isEmpty()) emptyList()
                else computeVisibleSeriesSlice(
                    points = pts,
                    minTimeMs = minTs,
                    timeSpanMs = fullSpanMs,
                    viewport = viewport,
                    isStepped = true,
                ).first
            }
        }.ifEmpty { series.flatMap { s -> s.points.mapNotNull { it.currentCount } } }
    }
    val rawMin = visibleCounts.minOrNull() ?: 0L
    val rawMax = visibleCounts.maxOrNull() ?: 1L
    val actualBounds = remember(rawMin, rawMax, isExpanded) {
        computeNiceAxisBounds(
            minVal = rawMin,
            maxVal = rawMax,
            targetSteps = if (isExpanded) 5 else 4,
        )
    }

    val yTickLayouts = remember(scaleMode, actualBounds, labelStyle) {
        if (scaleMode == CompareScaleMode.NORMALIZED) {
            val steps = 4
            (0..steps).map { i ->
                val frac = i / steps.toFloat()
                frac to textMeasurer.measure("${(frac * 100).roundToInt()}%", labelStyle)
            }
        } else {
            val span = (actualBounds.maxTick - actualBounds.minTick).coerceAtLeast(1L).toFloat()
            actualBounds.ticks.map { tick ->
                val frac = (tick - actualBounds.minTick).toFloat() / span
                frac to textMeasurer.measure(CountFormatter.formatCount(tick), labelStyle)
            }
        }
    }
    val maxLabelWidthPx = remember(yTickLayouts) {
        yTickLayouts.maxOfOrNull { it.second.size.width } ?: 44
    }

    val xTickFractions = remember(isExpanded) {
        if (isExpanded) listOf(0f, 0.25f, 0.5f, 0.75f, 1f) else listOf(0f, 0.5f, 1f)
    }
    val xTickLayouts = remember(visMinTs, visSpanMs, fullSpanMs, xTickFractions, labelStyle) {
        xTickFractions.map { frac ->
            val ts = visMinTs + (visSpanMs * frac).toLong()
            val text = formatAdaptiveAxisTime(ts, visSpanMs, fullSpanMs)
            frac to textMeasurer.measure(text, labelStyle)
        }
    }
    val gridDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }
    val carryForwardDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(4f, 6f), 0f) }
    val crosshairDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f) }
    val seriesPath = remember { Path() }

    val currentViewport by rememberUpdatedState(viewport)
    val currentOnViewportChange by rememberUpdatedState(onViewportChange)
    val currentOnInspectTimestamp by rememberUpdatedState(onInspectTimestamp)
    val currentMergedTimestamps by rememberUpdatedState(mergedTimestamps)

    fun snapTimestampForTouch(touchX: Float, leftPad: Float, plotWidth: Float): Long {
        val screenFrac = ((touchX - leftPad) / plotWidth).coerceIn(0f, 1f)
        val dataFrac = currentViewport.startFraction + screenFrac * currentViewport.visibleSpanFraction
        val rawTs = minTs + ((maxTs - minTs) * dataFrac).toLong()
        // Snap cleanly to the nearest timestamp if close, otherwise exact rawTs
        val nearest = currentMergedTimestamps.minByOrNull { abs(it - rawTs) }
        return if (nearest != null) {
            val nearestScreenX = leftPad + ((nearest - (minTs + (fullSpanMs * currentViewport.startFraction))) / visSpanFloat) * plotWidth
            if (abs(nearestScreenX - touchX) <= 24f) nearest else rawTs
        } else {
            rawTs
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(canvasHeight)
                .testTag("comparison_multi_canvas")
                .pointerInput(minTs, maxTs, maxLabelWidthPx) {
                    val leftPad = maxLabelWidthPx + 12.dp.toPx()
                    val rightPad = 14.dp.toPx()
                    detectChartZoomAndInspectGestures(
                        leftPadPx = { leftPad },
                        rightPadPx = { rightPad },
                        isZoomed = { currentViewport.isZoomed },
                        onTap = { touchX ->
                            val plotWidth = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                            currentOnInspectTimestamp(snapTimestampForTouch(touchX, leftPad, plotWidth))
                        },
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
                                currentOnInspectTimestamp(snapTimestampForTouch(touchX, leftPad, plotW))
                            }
                        },
                    )
                },
        ) {
            val leftPad = maxLabelWidthPx + 12.dp.toPx()
            val rightPad = 14.dp.toPx()
            val topPad = 14.dp.toPx()
            val bottomPad = 26.dp.toPx()
            val plotWidth = (size.width - leftPad - rightPad).coerceAtLeast(1f)
            val plotHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)

            yTickLayouts.forEachIndexed { idx, (frac, measured) ->
                val y = topPad + plotHeight * (1f - frac)
                drawLine(
                    color = gridColor,
                    start = Offset(leftPad, y),
                    end = Offset(leftPad + plotWidth, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = gridDashEffect,
                )
                drawLine(
                    color = axisSpineColor,
                    start = Offset(leftPad - 4.dp.toPx(), y),
                    end = Offset(leftPad, y),
                    strokeWidth = 1.dp.toPx(),
                )
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        x = (leftPad - measured.size.width - 7.dp.toPx()).coerceAtLeast(0f),
                        y = (y - measured.size.height / 2f).coerceIn(0f, size.height - bottomPad - measured.size.height),
                    ),
                )
                if (idx < yTickLayouts.lastIndex) {
                    val midFrac = (frac + yTickLayouts[idx + 1].first) * 0.5f
                    val midY = topPad + plotHeight * (1f - midFrac)
                    drawLine(
                        color = minorGridColor,
                        start = Offset(leftPad, midY),
                        end = Offset(leftPad + plotWidth, midY),
                        strokeWidth = 0.75.dp.toPx(),
                    )
                }
            }

            // Vertical gridlines
            xTickFractions.forEach { frac ->
                val x = leftPad + frac * plotWidth
                if (frac > 0f && frac < 1f) {
                    drawLine(
                        color = minorGridColor,
                        start = Offset(x, topPad),
                        end = Offset(x, topPad + plotHeight),
                        strokeWidth = 0.9.dp.toPx(),
                        pathEffect = gridDashEffect,
                    )
                }
                drawLine(
                    color = axisSpineColor,
                    start = Offset(x, topPad + plotHeight),
                    end = Offset(x, topPad + plotHeight + 4.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            // Axis spines
            drawLine(
                color = axisSpineColor,
                start = Offset(leftPad, topPad),
                end = Offset(leftPad, topPad + plotHeight),
                strokeWidth = 1.1.dp.toPx(),
            )
            drawLine(
                color = axisSpineColor,
                start = Offset(leftPad, topPad + plotHeight),
                end = Offset(leftPad + plotWidth, topPad + plotHeight),
                strokeWidth = 1.1.dp.toPx(),
            )

            // X-axis adaptive time labels (zero overlap)
            val axisY = topPad + plotHeight + 6.dp.toPx()
            var lastRightEdge = -Float.MAX_VALUE
            val minLabelGap = 10.dp.toPx()
            xTickLayouts.forEachIndexed { idx, (frac, measured) ->
                val rawX = when (idx) {
                    0 -> leftPad
                    xTickLayouts.lastIndex -> leftPad + plotWidth - measured.size.width
                    else -> leftPad + frac * plotWidth - measured.size.width / 2f
                }
                val clampedX = rawX.coerceIn(leftPad, (leftPad + plotWidth - measured.size.width).coerceAtLeast(leftPad))
                val isLast = idx == xTickLayouts.lastIndex
                if (isLast) {
                    if (clampedX >= lastRightEdge + 6.dp.toPx() || idx == 0) {
                        drawText(textLayoutResult = measured, topLeft = Offset(clampedX, axisY))
                    }
                } else {
                    val nextLastWidth = xTickLayouts.last().second.size.width
                    val maxAllowedRight = leftPad + plotWidth - nextLastWidth - minLabelGap
                    if (clampedX >= lastRightEdge + minLabelGap && clampedX + measured.size.width <= maxAllowedRight) {
                        drawText(textLayoutResult = measured, topLeft = Offset(clampedX, axisY))
                        lastRightEdge = clampedX + measured.size.width
                    } else if (idx == 0) {
                        drawText(textLayoutResult = measured, topLeft = Offset(clampedX, axisY))
                        lastRightEdge = clampedX + measured.size.width
                    }
                }
            }

            val lineStroke = Stroke(
                width = 2.4.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            )
            val carryStroke = Stroke(
                width = 1.6.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = carryForwardDashEffect,
            )

            val actualRange = (actualBounds.maxTick - actualBounds.minTick).coerceAtLeast(1L).toDouble()

            clipRect(
                left = leftPad,
                top = topPad - 4.dp.toPx(),
                right = leftPad + plotWidth,
                bottom = topPad + plotHeight,
            ) {
                series.forEach { s ->
                    val counts = s.points.mapNotNull { it.currentCount }
                    if (counts.isEmpty()) return@forEach
                    val localMin = counts.min().toDouble()
                    val localMax = counts.max().toDouble()

                    fun normalizeY(value: Long): Float {
                        val v = value.toDouble()
                        val norm = if (scaleMode == CompareScaleMode.NORMALIZED) {
                            if (localMax <= localMin) 0.5f else ((v - localMin) / (localMax - localMin)).toFloat()
                        } else {
                            ((v - actualBounds.minTick.toDouble()) / actualRange).toFloat()
                        }
                        return topPad + plotHeight * (1f - norm)
                    }

                    seriesPath.reset()
                    var prevX: Float? = null
                    var prevY: Float? = null

                    s.points.forEachIndexed { idx, snap ->
                        val valLong = snap.currentCount ?: return@forEachIndexed
                        val x = leftPad + ((snap.timestampMs - visMinTs) / visSpanFloat) * plotWidth
                        val y = normalizeY(valLong)
                        val xVal = prevX
                        val yVal = prevY
                        if (idx == 0 || xVal == null || yVal == null) {
                            seriesPath.moveTo(x, y)
                        } else {
                            seriesPath.lineTo(x, yVal)
                            seriesPath.lineTo(x, y)
                        }
                        prevX = x
                        prevY = y
                    }

                    drawPath(
                        path = seriesPath,
                        color = s.color,
                        style = lineStroke,
                    )

                    // Faint dashed carry-forward beyond the last actual check (honestly distinct from measured data)
                    val lastX = prevX
                    val lastY = prevY
                    if (lastX != null && lastY != null && lastX < leftPad + plotWidth - 2f) {
                        drawLine(
                            color = s.color.copy(alpha = 0.35f),
                            start = Offset(lastX.coerceAtLeast(leftPad), lastY),
                            end = Offset(leftPad + plotWidth, lastY),
                            strokeWidth = carryStroke.width,
                            pathEffect = carryForwardDashEffect,
                        )
                    }

                    s.points.forEach { snap ->
                        val valLong = snap.currentCount ?: return@forEach
                        val x = leftPad + ((snap.timestampMs - visMinTs) / visSpanFloat) * plotWidth
                        if (x < leftPad - 12f || x > leftPad + plotWidth + 12f) return@forEach
                        val y = normalizeY(valLong)
                        drawCircle(
                            color = s.color,
                            radius = 3.2.dp.toPx(),
                            center = Offset(x, y),
                        )
                        drawCircle(
                            color = surfaceColor,
                            radius = 1.3.dp.toPx(),
                            center = Offset(x, y),
                        )
                    }

                    // Highlight inspected reading on this series
                    inspectTimestampMs?.let { ts ->
                        val nearest = s.points.lastOrNull { it.timestampMs <= ts } ?: s.points.firstOrNull()
                        val valLong = nearest?.currentCount
                        if (nearest != null && valLong != null) {
                            val nx = leftPad + ((nearest.timestampMs - visMinTs) / visSpanFloat) * plotWidth
                            val ny = normalizeY(valLong)
                            if (nx in leftPad..(leftPad + plotWidth)) {
                                drawCircle(
                                    color = s.color.copy(alpha = 0.28f),
                                    radius = 8.5.dp.toPx(),
                                    center = Offset(nx, ny),
                                )
                                drawCircle(
                                    color = s.color,
                                    radius = 5.dp.toPx(),
                                    center = Offset(nx, ny),
                                )
                            }
                        }
                    }
                }

                inspectTimestampMs?.let { ts ->
                    val x = leftPad + ((ts - visMinTs) / visSpanFloat) * plotWidth
                    if (x in leftPad..(leftPad + plotWidth)) {
                        drawLine(
                            color = crosshairColor,
                            start = Offset(x, topPad),
                            end = Offset(x, topPad + plotHeight),
                            strokeWidth = 1.4.dp.toPx(),
                            pathEffect = crosshairDashEffect,
                        )
                    }
                }
            }
        }
    }
}

private fun detectSynchronizedBursts(series: List<CounterSeries>): List<SyncBurstEvent> {
    if (series.size < 2) return emptyList()
    data class RawIncrease(val profile: CounterProfile, val timestampMs: Long, val delta: Long)

    val allIncreases = series.flatMap { s ->
        s.points.filter { it.direction == ChangeDirection.INCREASED && it.delta > 0L }
            .map { RawIncrease(s.profile, it.timestampMs, it.delta) }
    }.sortedByDescending { it.timestampMs }

    val windowMs = 10L * 60L * 1000L
    val usedIndices = mutableSetOf<Int>()
    val bursts = mutableListOf<SyncBurstEvent>()

    for (i in allIncreases.indices) {
        if (i in usedIndices) continue
        val anchor = allIncreases[i]
        val group = mutableMapOf(anchor.profile.key to (anchor.profile to anchor.delta))
        val clusterIndices = mutableListOf(i)

        for (j in i + 1 until allIncreases.size) {
            if (j in usedIndices) continue
            val candidate = allIncreases[j]
            if (abs(anchor.timestampMs - candidate.timestampMs) <= windowMs &&
                !group.containsKey(candidate.profile.key)
            ) {
                group[candidate.profile.key] = candidate.profile to candidate.delta
                clusterIndices.add(j)
            }
        }

        if (group.size >= 2) {
            usedIndices.addAll(clusterIndices)
            bursts.add(
                SyncBurstEvent(
                    timestampMs = anchor.timestampMs,
                    items = group.values.toList(),
                )
            )
        }
    }
    return bursts
}
