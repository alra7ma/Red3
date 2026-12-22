package com.example.util

import com.example.data.local.MonitorSnapshotEntity
import com.example.model.ChangeDirection
import java.util.Calendar
import kotlin.math.abs

data class MinuteCluster(
    val minuteOfHour: Int,
    val count: Int,
)

data class DropCadenceReport(
    val totalIncreaseDrops: Int,
    val medianGapMs: Long?,
    val lastDropTimestampMs: Long?,
    val predictedNextDropMs: Long?,
    val windowStartMs: Long?,
    val windowEndMs: Long?,
    val confidenceLabel: String,
    val confidenceScore: Int, // 0..100
    val topRecurringMinutes: List<MinuteCluster>,
    val peak5MinSlotLabel: String?,
    val peak5MinSharePercent: Int,
) {
    val hasPrediction: Boolean
        get() = predictedNextDropMs != null && medianGapMs != null
}

object DropCadenceAnalyzer {

    const val MIN_SUDDEN_INCREASE_DELTA = com.example.model.MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong()
    private const val MIN_VALID_GAP_MS = 15_000L
    private const val MAX_VALID_GAP_MS = 12L * 60L * 60L * 1000L // Ignore >12h idle breaks
    private const val SEVEN_DAYS_MS = 7L * 24L * 60L * 60L * 1000L

    fun analyze(
        snapshots: List<MonitorSnapshotEntity>,
        nowMs: Long = System.currentTimeMillis(),
        minDelta: Long = MIN_SUDDEN_INCREASE_DELTA,
    ): DropCadenceReport {
        val cutoff = nowMs - SEVEN_DAYS_MS
        val postZeroTimestamps = com.example.data.MonitorChainAnalytics.findPostZeroReadingTimestamps(snapshots)
        val dropTimestamps = snapshots
            .asSequence()
            .filter { snap ->
                snap.timestampMs >= cutoff &&
                    snap.timestampMs !in postZeroTimestamps &&
                    snap.direction == ChangeDirection.INCREASED &&
                    snap.delta >= minDelta &&
                    (snap.currentCount ?: 0L) >= com.example.model.MonitorTarget.MIN_VALID_COUNT &&
                    snap.previousCount != null &&
                    snap.previousCount >= com.example.model.MonitorTarget.MIN_VALID_COUNT
            }
            .map { it.timestampMs }
            .sorted()
            .toList()

        if (dropTimestamps.isEmpty()) {
            return DropCadenceReport(
                totalIncreaseDrops = 0,
                medianGapMs = null,
                lastDropTimestampMs = null,
                predictedNextDropMs = null,
                windowStartMs = null,
                windowEndMs = null,
                confidenceLabel = "بانتظار قفزات",
                confidenceScore = 0,
                topRecurringMinutes = emptyList(),
                peak5MinSlotLabel = null,
                peak5MinSharePercent = 0,
            )
        }

        // 1) Minute-of-hour & 5-minute rhythm buckets (#39)
        val minuteCounts = IntArray(60)
        val slot5Counts = IntArray(12)
        val cal = Calendar.getInstance()
        for (ts in dropTimestamps) {
            cal.timeInMillis = ts
            val min = cal.get(Calendar.MINUTE).coerceIn(0, 59)
            minuteCounts[min]++
            slot5Counts[min / 5]++
        }

        val topMinutes = (0..59)
            .asSequence()
            .filter { minuteCounts[it] > 0 }
            .map { MinuteCluster(minuteOfHour = it, count = minuteCounts[it]) }
            .sortedWith(compareByDescending<MinuteCluster> { it.count }.thenBy { it.minuteOfHour })
            .take(3)
            .toList()

        var bestSlotIdx = 0
        var bestSlotCount = 0
        for (idx in slot5Counts.indices) {
            if (slot5Counts[idx] > bestSlotCount) {
                bestSlotCount = slot5Counts[idx]
                bestSlotIdx = idx
            }
        }
        val peakSlotLabel = if (bestSlotCount > 0) {
            val startMin = bestSlotIdx * 5
            val endMin = startMin + 4
            String.format(java.util.Locale.US, ":%02d–:%02d", startMin, endMin)
        } else null
        val peakShare = if (dropTimestamps.isNotEmpty() && bestSlotCount > 0) {
            ((bestSlotCount * 100) / dropTimestamps.size).coerceIn(0, 100)
        } else 0

        // 2) Inter-drop gaps -> Median & Prediction (#11)
        val lastDropMs = dropTimestamps.last()
        val gaps = buildList {
            for (i in 1 until dropTimestamps.size) {
                val gap = dropTimestamps[i] - dropTimestamps[i - 1]
                if (gap in MIN_VALID_GAP_MS..MAX_VALID_GAP_MS) {
                    add(gap)
                }
            }
        }.sorted()

        if (gaps.isEmpty()) {
            return DropCadenceReport(
                totalIncreaseDrops = dropTimestamps.size,
                medianGapMs = null,
                lastDropTimestampMs = lastDropMs,
                predictedNextDropMs = null,
                windowStartMs = null,
                windowEndMs = null,
                confidenceLabel = "بيانات أوّلية",
                confidenceScore = 15,
                topRecurringMinutes = topMinutes,
                peak5MinSlotLabel = peakSlotLabel,
                peak5MinSharePercent = peakShare,
            )
        }

        val medianGap = if (gaps.size % 2 == 1) {
            gaps[gaps.size / 2]
        } else {
            (gaps[gaps.size / 2 - 1] + gaps[gaps.size / 2]) / 2L
        }

        // Advance predicted center by multiples of medianGap only up to reasonable horizon if overdue
        val predictedCenter = lastDropMs + medianGap
        val deviations = gaps.map { abs(it - medianGap) }.sorted()
        val mad = deviations[deviations.size / 2]
        val halfWindow = maxOf(60_000L, minOf(medianGap / 2L, maxOf(mad, medianGap / 5L)))

        val stabilityRatio = if (medianGap > 0L) {
            (1.0 - (mad.toDouble() / medianGap.toDouble())).coerceIn(0.0, 1.0)
        } else 0.0
        val sampleBonus = (gaps.size * 10).coerceAtMost(40)
        val confidenceScore = ((stabilityRatio * 60.0).toInt() + sampleBonus).coerceIn(20, 98)
        val confidenceLabel = when {
            gaps.size >= 4 && confidenceScore >= 72 -> "دقة عالية"
            gaps.size >= 2 && confidenceScore >= 45 -> "دقة متوسطة"
            else -> "تقدير أوّلي"
        }

        return DropCadenceReport(
            totalIncreaseDrops = dropTimestamps.size,
            medianGapMs = medianGap,
            lastDropTimestampMs = lastDropMs,
            predictedNextDropMs = predictedCenter,
            windowStartMs = predictedCenter - halfWindow,
            windowEndMs = predictedCenter + halfWindow,
            confidenceLabel = confidenceLabel,
            confidenceScore = confidenceScore,
            topRecurringMinutes = topMinutes,
            peak5MinSlotLabel = peakSlotLabel,
            peak5MinSharePercent = peakShare,
        )
    }

    fun formatDurationCompact(ms: Long): String {
        val absSec = (abs(ms) / 1000L).coerceAtLeast(0L)
        val hours = absSec / 3600L
        val mins = (absSec % 3600L) / 60L
        val secs = absSec % 60L
        return when {
            hours > 0L -> "${hours}س ${mins}د"
            mins > 0L -> String.format(java.util.Locale.US, "%02dد %02dث", mins, secs)
            else -> "${secs}ث"
        }
    }

    fun formatMinutesList(clusters: List<MinuteCluster>): String {
        if (clusters.isEmpty()) return "—"
        return clusters.joinToString(" • ") {
            String.format(java.util.Locale.US, ":%02d (%d×)", it.minuteOfHour, it.count)
        }
    }
}
