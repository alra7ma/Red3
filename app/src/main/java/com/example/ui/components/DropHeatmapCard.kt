package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.local.MonitorSnapshotEntity
import com.example.model.ChangeDirection
import com.example.model.MonitorTarget
import com.example.ui.icons.AppIcons
import com.example.ui.theme.GeminiSapphire
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald
import com.example.util.CountFormatter
import com.example.util.DropCadenceAnalyzer
import com.example.util.TimeFormatter
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToLong

data class HourDropBucket(
    val hour: Int,
    val jumpCount: Int,
    val totalDelta: Long,
    val events: List<MonitorSnapshotEntity> = emptyList(),
) {
    val label12h: String
        get() = formatHour12h(hour)

    val nextHourLabel12h: String
        get() = formatHour12h((hour + 1) % 24)

    val label24h: String
        get() = String.format(Locale.US, "%02d", hour)

    companion object {
        fun formatHour12h(h: Int): String = when {
            h == 0 -> "12ص"
            h < 12 -> "${h}ص"
            h == 12 -> "12م"
            else -> "${h - 12}م"
        }
    }
}

data class DropHeatmapSummary(
    val buckets: List<HourDropBucket>,
    val peakHourBucket: HourDropBucket?,
    val maxTotalDelta: Long,
    val totalJumps: Int,
    val totalAdded: Long,
)

object DropHeatmapCalculator {
    const val MIN_SUDDEN_INCREASE_DELTA = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong()

    fun compute(
        snapshots: List<MonitorSnapshotEntity>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        minDelta: Long = MIN_SUDDEN_INCREASE_DELTA,
    ): DropHeatmapSummary {
        val counts = IntArray(24)
        val deltas = LongArray(24)
        val hourEvents = Array(24) { mutableListOf<MonitorSnapshotEntity>() }
        var totalJumps = 0
        var totalAdded = 0L
        val postZeroTimestamps = com.example.data.MonitorChainAnalytics.findPostZeroReadingTimestamps(snapshots)

        snapshots.forEach { snap ->
            if (snap.timestampMs !in postZeroTimestamps &&
                snap.direction == ChangeDirection.INCREASED &&
                snap.delta >= minDelta &&
                (snap.currentCount ?: 0L) >= MonitorTarget.MIN_VALID_COUNT &&
                snap.previousCount != null &&
                snap.previousCount >= MonitorTarget.MIN_VALID_COUNT
            ) {
                val hour = Instant.ofEpochMilli(snap.timestampMs)
                    .atZone(zoneId)
                    .hour
                    .coerceIn(0, 23)
                counts[hour] += 1
                deltas[hour] += snap.delta
                hourEvents[hour].add(snap)
                totalJumps += 1
                totalAdded += snap.delta
            }
        }

        val buckets = (0..23).map { hour ->
            HourDropBucket(
                hour = hour,
                jumpCount = counts[hour],
                totalDelta = deltas[hour],
                events = hourEvents[hour].sortedByDescending { it.timestampMs },
            )
        }

        val peak = buckets
            .filter { it.jumpCount > 0 }
            .maxWithOrNull(compareBy<HourDropBucket> { it.totalDelta }.thenBy { it.jumpCount })

        val maxDelta = buckets.maxOfOrNull { it.totalDelta } ?: 0L

        return DropHeatmapSummary(
            buckets = buckets,
            peakHourBucket = peak,
            maxTotalDelta = maxDelta,
            totalJumps = totalJumps,
            totalAdded = totalAdded,
        )
    }
}

@Composable
fun DropHeatmapCard(
    snapshots: List<MonitorSnapshotEntity>,
    modifier: Modifier = Modifier,
) {
    val summary = remember(snapshots) { DropHeatmapCalculator.compute(snapshots) }
    val cadence = remember(snapshots) { DropCadenceAnalyzer.analyze(snapshots) }
    val peak = summary.peakHourBucket
    var selectedBucketHour by remember { mutableStateOf<Int?>(null) }

    selectedBucketHour?.let { hourIdx ->
        val bucket = summary.buckets.getOrNull(hourIdx)
        if (bucket != null) {
            HourBreakdownDialog(
                bucket = bucket,
                isPeak = peak?.hour == bucket.hour,
                onDismiss = { selectedBucketHour = null },
            )
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("drop_heatmap_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (peak != null) SignalAmber.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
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
                    Icon(
                        imageVector = AppIcons.Filled.Schedule,
                        contentDescription = null,
                        tint = SignalAmber,
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text(
                            text = "خريطة الساعات الذهبية (24 ساعة)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (summary.totalJumps > 0) {
                                "${CountFormatter.formatCount(summary.totalJumps)} ضخ مفاجئ • +${CountFormatter.formatCount(summary.totalAdded)} رقم (اضغط لأي ساعة للتفاصيل)"
                            } else {
                                "تتجمع تلقائياً عند رصد أي ضخ مفاجئ • اضغط أي ساعة للتفاصيل"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (peak != null) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = SignalAmber.copy(alpha = 0.16f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = AppIcons.Filled.LocalFireDepartment,
                                contentDescription = null,
                                tint = SignalAmber,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "الذروة ${peak.label12h}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = SignalAmber,
                            )
                        }
                    }
                }
            }

            // 4 rows x 6 hours interactive heatmap grid (LTR hour progression 00..23)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (rowIndex in 0 until 4) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (colIndex in 0 until 6) {
                                val hourIndex = rowIndex * 6 + colIndex
                                val bucket = summary.buckets[hourIndex]
                                val intensity = if (summary.maxTotalDelta > 0L && bucket.totalDelta > 0L) {
                                    (bucket.totalDelta.toFloat() / summary.maxTotalDelta.toFloat()).coerceIn(0.18f, 1f)
                                } else {
                                    0f
                                }
                                val isPeak = peak != null && peak.hour == bucket.hour
                                val cellBg = when {
                                    isPeak -> SignalAmber.copy(alpha = 0.28f)
                                    intensity > 0f -> SignalEmerald.copy(alpha = 0.12f + intensity * 0.42f)
                                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                }
                                val cellBorder = when {
                                    isPeak -> SignalAmber
                                    intensity > 0f -> SignalEmerald.copy(alpha = 0.55f)
                                    else -> Color.Transparent
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(cellBg)
                                        .border(
                                            width = if (isPeak) 1.4.dp else 0.7.dp,
                                            color = cellBorder,
                                            shape = RoundedCornerShape(8.dp),
                                        )
                                        .clickable(
                                            role = Role.Button,
                                            onClickLabel = "تفاصيل الساعة ${bucket.label12h}",
                                        ) {
                                            selectedBucketHour = hourIndex
                                        }
                                        .testTag("heatmap_hour_$hourIndex"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = bucket.label24h,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = if (isPeak || intensity > 0f) FontWeight.Bold else FontWeight.Medium,
                                            ),
                                            color = if (isPeak) SignalAmber
                                            else MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = if (bucket.totalDelta > 0L) "+${bucket.totalDelta}" else "—",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFamily,
                                            ),
                                            color = if (bucket.totalDelta > 0L) {
                                                if (isPeak) SignalAmber else SignalEmerald
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                            },
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (peak != null) {
                Text(
                    text = "أقوى ساعة للضخ: ${peak.label12h} (${peak.jumpCount} مرات بإجمالي +${CountFormatter.formatCount(peak.totalDelta)} رقم)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Spacer(modifier = Modifier.height(0.dp))
            }

            if (cadence.hasPrediction || cadence.topRecurringMinutes.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (cadence.hasPrediction && cadence.predictedNextDropMs != null && cadence.medianGapMs != null) {
                        val windowText = if (cadence.windowStartMs != null && cadence.windowEndMs != null) {
                            "${TimeFormatter.formatTime12h(cadence.windowStartMs)} – ${TimeFormatter.formatTime12h(cadence.windowEndMs)}"
                        } else {
                            TimeFormatter.formatTime12h(cadence.predictedNextDropMs)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "الضخ المتوقع: $windowText",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = GeminiSapphire,
                                modifier = Modifier.weight(1f),
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = GeminiSapphire.copy(alpha = 0.14f),
                            ) {
                                Text(
                                    text = "${cadence.confidenceLabel} (${cadence.confidenceScore}%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GeminiSapphire,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                )
                            }
                        }
                        Text(
                            text = "متوسط الفاصل الزمني: ${DropCadenceAnalyzer.formatDurationCompact(cadence.medianGapMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (cadence.topRecurringMinutes.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "الدقائق الذهبية: ${DropCadenceAnalyzer.formatMinutesList(cadence.topRecurringMinutes)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = SignalEmerald,
                                modifier = Modifier.weight(1f),
                            )
                            cadence.peak5MinSlotLabel?.let { slot ->
                                Text(
                                    text = "نطاق $slot (${cadence.peak5MinSharePercent}%)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HourBreakdownDialog(
    bucket: HourDropBucket,
    isPeak: Boolean,
    onDismiss: () -> Unit,
) {
    val events = bucket.events
    val minDelta = events.minOfOrNull { it.delta } ?: 0L
    val maxDelta = events.maxOfOrNull { it.delta } ?: 0L
    val avgDelta = if (events.isNotEmpty()) {
        (bucket.totalDelta.toDouble() / events.size.toDouble()).roundToLong()
    } else {
        0L
    }
    val topEvent = events.maxByOrNull { it.delta }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (isPeak) AppIcons.Filled.LocalFireDepartment else AppIcons.Filled.Schedule,
                    contentDescription = null,
                    tint = if (isPeak) SignalAmber else SignalEmerald,
                )
                Column {
                    Text(
                        text = "الساعة ${bucket.label12h} – ${bucket.nextHourLabel12h}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${bucket.label24h}:00 – ${bucket.label24h}:59",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (events.isEmpty()) {
                    Text(
                        text = "لم يتم رصد أي ضخ مفاجئ في هذه الساعة بعد.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HourMetricChip(
                            label = "مرات الضخ",
                            value = CountFormatter.formatCount(bucket.jumpCount),
                            accent = SignalEmerald,
                            modifier = Modifier.weight(1f),
                        )
                        HourMetricChip(
                            label = "إجمالي المضاف",
                            value = "+${CountFormatter.formatCount(bucket.totalDelta)}",
                            accent = SignalAmber,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HourMetricChip(
                            label = "الأدنى / الأقصى",
                            value = "+${CountFormatter.formatCount(minDelta)} / +${CountFormatter.formatCount(maxDelta)}",
                            accent = GeminiSapphire,
                            modifier = Modifier.weight(1f),
                        )
                        HourMetricChip(
                            label = "متوسط الضخة",
                            value = "+${CountFormatter.formatCount(avgDelta)}",
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    topEvent?.let { peakEvt ->
                        Text(
                            text = "أقوى ضخة في الساعة: +${CountFormatter.formatCount(peakEvt.delta)} عند ${TimeFormatter.formatArabicTime12hSec(peakEvt.timestampMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = SignalAmber,
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Text(
                        text = "سجل أحداث هذه الساعة (${CountFormatter.formatCount(events.size)})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )

                    events.forEach { snap ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = TimeFormatter.formatArabicDayMonthTime12hSec(snap.timestampMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    val rangeStr = if (snap.previousCount != null && snap.currentCount != null) {
                                        "${CountFormatter.formatCount(snap.previousCount)} ← ${CountFormatter.formatCount(snap.currentCount)}"
                                    } else {
                                        snap.currentCount?.let { CountFormatter.formatCount(it) } ?: "—"
                                    }
                                    Text(
                                        text = rangeStr,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Text(
                                    text = "+${CountFormatter.formatCount(snap.delta)}",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                    ),
                                    color = SignalEmerald,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("إغلاق")
            }
        },
    )
}

@Composable
private fun HourMetricChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = accent.copy(alpha = 0.12f),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = accent,
                maxLines = 1,
            )
        }
    }
}
