package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CompareArrows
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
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
import kotlin.math.roundToLong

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
    var scaleMode by remember { mutableStateOf(CompareScaleMode.NORMALIZED) }
    var inspectTimestampMs by remember { mutableStateOf<Long?>(null) }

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
            val raw = allSnapshots
                .asSequence()
                .filter {
                    it.counterKey == profile.key &&
                        it.currentCount != null &&
                        it.timestampMs >= cutoffMs
                }
                .sortedBy { it.timestampMs }
                .toList()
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
                            imageVector = Icons.Filled.CompareArrows,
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

                Spacer(modifier = Modifier.height(6.dp))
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
                            },
                            label = {
                                Text(text = w.label, style = MaterialTheme.typography.labelSmall)
                            },
                            modifier = Modifier.testTag("compare_window_${w.name.lowercase()}"),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                val allTimestamps = populatedSeries.flatMap { s -> s.points.map { it.timestampMs } }
                if (allTimestamps.size < 2) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    ) {
                        Text(
                            text = "قم بتشغيل المراقبة أو فحص العدادات لتجميع قراءتين على الأقل وعرض خط المقارنة.",
                            modifier = Modifier.padding(20.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    val minTs = allTimestamps.min()
                    val maxTs = allTimestamps.max().coerceAtLeast(minTs + 1L)

                    inspectTimestampMs?.let { ts ->
                        ComparisonInspectBanner(
                            timestampMs = ts,
                            series = populatedSeries,
                            onDismiss = { inspectTimestampMs = null },
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    MultiSeriesCanvas(
                        series = populatedSeries,
                        minTs = minTs,
                        maxTs = maxTs,
                        scaleMode = scaleMode,
                        inspectTimestampMs = inspectTimestampMs,
                        onInspectTimestamp = { inspectTimestampMs = it },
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
                        text = "لم يُرصد ارتفاع متزامن في أكثر من عداد خلال نفس النافذة الزمنية (١٠ دقائق) ضمن البيانات المعروضة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "أوقات ارتفع فيها عدادان أو أكثر في نفس التوقيت تقريباً:",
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
    onDismiss: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = TimeFormatter.formatDateTime12h(timestampMs),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))
                series.forEach { s ->
                    val nearest = s.points.lastOrNull { it.timestampMs <= timestampMs } ?: s.points.firstOrNull()
                    val count = nearest?.currentCount
                    if (count != null) {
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
                                text = "${s.profile.shortTitle}: ${CountFormatter.formatCount(count)}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                        }
                    }
                }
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
}

@Composable
private fun MultiSeriesCanvas(
    series: List<CounterSeries>,
    minTs: Long,
    maxTs: Long,
    scaleMode: CompareScaleMode,
    inspectTimestampMs: Long?,
    onInspectTimestamp: (Long) -> Unit,
) {
    val textMeasurer = rememberTextMeasurer()
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val crosshairColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
    val labelStyle = TextStyle(
        color = labelColor,
        fontSize = 10.sp,
        fontFamily = JetBrainsMonoFamily,
    )

    val allCounts = series.flatMap { s -> s.points.mapNotNull { it.currentCount } }
    val globalMin = (allCounts.minOrNull() ?: 0L).toDouble()
    val globalMax = (allCounts.maxOrNull() ?: 1L).toDouble().let {
        if (it <= globalMin) globalMin + 1.0 else it
    }

    val steps = 4
    val maxLabelWidthPx = remember(scaleMode, globalMin, globalMax, labelStyle) {
        (0..steps).maxOfOrNull { i ->
            val frac = i / steps.toFloat()
            val label = if (scaleMode == CompareScaleMode.NORMALIZED) {
                "${(frac * 100).roundToInt()}%"
            } else {
                val v = globalMin + (globalMax - globalMin) * frac.toDouble()
                CountFormatter.formatCount(v.roundToLong())
            }
            textMeasurer.measure(label, labelStyle).size.width
        } ?: 48
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(230.dp)
                .pointerInput(minTs, maxTs, maxLabelWidthPx) {
                    detectTapGestures { offset ->
                        val leftPad = maxLabelWidthPx + 10.dp.toPx()
                        val rightPad = 12.dp.toPx()
                        val plotWidth = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                        val fraction = ((offset.x - leftPad) / plotWidth).coerceIn(0f, 1f)
                        val ts = minTs + ((maxTs - minTs) * fraction).toLong()
                        onInspectTimestamp(ts)
                    }
                }
                .pointerInput(minTs, maxTs, maxLabelWidthPx) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val leftPad = maxLabelWidthPx + 10.dp.toPx()
                        val rightPad = 12.dp.toPx()
                        val plotWidth = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                        val fraction = ((change.position.x - leftPad) / plotWidth).coerceIn(0f, 1f)
                        val ts = minTs + ((maxTs - minTs) * fraction).toLong()
                        onInspectTimestamp(ts)
                    }
                },
        ) {
            val leftPad = maxLabelWidthPx + 10.dp.toPx()
            val rightPad = 12.dp.toPx()
            val topPad = 12.dp.toPx()
            val bottomPad = 26.dp.toPx()
            val plotWidth = (size.width - leftPad - rightPad).coerceAtLeast(1f)
            val plotHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val spanMs = (maxTs - minTs).coerceAtLeast(1L).toFloat()

            val steps = 4
            for (i in 0..steps) {
                val frac = i / steps.toFloat()
                val y = topPad + plotHeight * (1f - frac)
                drawLine(
                    color = gridColor,
                    start = Offset(leftPad, y),
                    end = Offset(leftPad + plotWidth, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f),
                )
                val label = if (scaleMode == CompareScaleMode.NORMALIZED) {
                    "${(frac * 100).roundToInt()}%"
                } else {
                    val v = globalMin + (globalMax - globalMin) * frac.toDouble()
                    CountFormatter.formatCount(v.roundToLong())
                }
                val measured = textMeasurer.measure(label, labelStyle)
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(
                        x = (leftPad - measured.size.width - 6.dp.toPx()).coerceAtLeast(0f),
                        y = (y - measured.size.height / 2f).coerceIn(0f, size.height - measured.size.height),
                    ),
                )
            }

            val xTicks = listOf(minTs, minTs + (maxTs - minTs) / 2L, maxTs)
            xTicks.forEachIndexed { idx, ts ->
                val x = leftPad + ((ts - minTs) / spanMs) * plotWidth
                val txt = TimeFormatter.formatTime12h(ts)
                val measured = textMeasurer.measure(txt, labelStyle)
                val xPos = when (idx) {
                    0 -> leftPad
                    1 -> (x - measured.size.width / 2f).coerceIn(leftPad, leftPad + plotWidth - measured.size.width)
                    else -> (leftPad + plotWidth - measured.size.width).coerceAtLeast(leftPad)
                }
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(xPos, topPad + plotHeight + 6.dp.toPx()),
                )
            }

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
                        ((v - globalMin) / (globalMax - globalMin)).toFloat()
                    }
                    return topPad + plotHeight * (1f - norm.coerceIn(0f, 1f))
                }

                val path = Path()
                var prevX: Float? = null
                var prevY: Float? = null

                s.points.forEachIndexed { idx, snap ->
                    val valLong = snap.currentCount ?: return@forEachIndexed
                    val x = leftPad + ((snap.timestampMs - minTs) / spanMs) * plotWidth
                    val y = normalizeY(valLong)
                    if (idx == 0 || prevX == null || prevY == null) {
                        path.moveTo(x, y)
                    } else {
                        path.lineTo(x, prevY!!)
                        path.lineTo(x, y)
                    }
                    prevX = x
                    prevY = y
                }
                if (prevX != null && prevY != null && prevX!! < leftPad + plotWidth) {
                    path.lineTo(leftPad + plotWidth, prevY!!)
                }

                drawPath(
                    path = path,
                    color = s.color,
                    style = Stroke(
                        width = 2.4.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )

                s.points.forEach { snap ->
                    val valLong = snap.currentCount ?: return@forEach
                    val x = leftPad + ((snap.timestampMs - minTs) / spanMs) * plotWidth
                    val y = normalizeY(valLong)
                    drawCircle(
                        color = s.color,
                        radius = 3.2.dp.toPx(),
                        center = Offset(x, y),
                    )
                }
            }

            inspectTimestampMs?.let { ts ->
                val x = leftPad + (((ts - minTs).coerceIn(0L, maxTs - minTs)) / spanMs) * plotWidth
                drawLine(
                    color = crosshairColor,
                    start = Offset(x, topPad),
                    end = Offset(x, topPad + plotHeight),
                    strokeWidth = 1.4.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f),
                )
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
