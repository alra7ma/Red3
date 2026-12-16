package com.example.ui.components

import com.example.ui.icons.AppIcons
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.data.local.MonitorSnapshotEntity
import com.example.model.ChangeDirection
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

data class HourDropBucket(
    val hour: Int,
    val jumpCount: Int,
    val totalDelta: Long,
) {
    val label12h: String
        get() = when {
            hour == 0 -> "12ص"
            hour < 12 -> "${hour}ص"
            hour == 12 -> "12م"
            else -> "${hour - 12}م"
        }

    val label24h: String
        get() = String.format(Locale.US, "%02d", hour)
}

data class DropHeatmapSummary(
    val buckets: List<HourDropBucket>,
    val peakHourBucket: HourDropBucket?,
    val maxTotalDelta: Long,
    val totalJumps: Int,
    val totalAdded: Long,
)

object DropHeatmapCalculator {
    const val MIN_BULK_DROP_DELTA_EXCLUSIVE = 50L

    fun compute(
        snapshots: List<MonitorSnapshotEntity>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        minDeltaExclusive: Long = MIN_BULK_DROP_DELTA_EXCLUSIVE,
    ): DropHeatmapSummary {
        val counts = IntArray(24)
        val deltas = LongArray(24)
        var totalJumps = 0
        var totalAdded = 0L

        snapshots.forEach { snap ->
            if (snap.direction == ChangeDirection.INCREASED &&
                snap.delta > minDeltaExclusive &&
                (snap.currentCount ?: 0L) > 0L &&
                (snap.previousCount == null || snap.previousCount > 0L)
            ) {
                val hour = Instant.ofEpochMilli(snap.timestampMs)
                    .atZone(zoneId)
                    .hour
                    .coerceIn(0, 23)
                counts[hour] += 1
                deltas[hour] += snap.delta
                totalJumps += 1
                totalAdded += snap.delta
            }
        }

        val buckets = (0..23).map { hour ->
            HourDropBucket(
                hour = hour,
                jumpCount = counts[hour],
                totalDelta = deltas[hour],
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
                ) {
                    Icon(
                        imageVector = AppIcons.Filled.Schedule,
                        contentDescription = null,
                        tint = SignalAmber,
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text(
                            text = "خريطة الساعات الذهبية (٢٤ ساعة)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (summary.totalJumps > 0) {
                                "${CountFormatter.formatCount(summary.totalJumps)} ضخ (>50) • +${CountFormatter.formatCount(summary.totalAdded)} رقم"
                            } else {
                                "تتجمع تلقائياً عند رصد ضخ كبير يتخطى 50 رقماً"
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

            // 4 rows x 6 hours compact heatmap grid (LTR hour progression 00..23)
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
                                        .height(42.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(cellBg)
                                        .border(
                                            width = if (isPeak) 1.4.dp else 0.7.dp,
                                            color = cellBorder,
                                            shape = RoundedCornerShape(8.dp),
                                        ),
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
