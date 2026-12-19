package com.example.ui.components

import com.example.util.TimeFormatter
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToLong

data class ChartAxisBounds(
    val minTick: Long,
    val maxTick: Long,
    val step: Long,
    val ticks: List<Long>,
)

data class VisibleSeriesStats(
    val min: Long,
    val max: Long,
    val avg: Double,
    val netDelta: Long,
    val visiblePointCount: Int,
)

fun computeNiceAxisBounds(
    minVal: Long,
    maxVal: Long,
    targetSteps: Int = 4,
    exactTickCount: Int? = null,
    maxTickCount: Int? = null,
): ChartAxisBounds {
    val lo = minOf(minVal, maxVal)
    val hi = maxOf(minVal, maxVal)

    if (exactTickCount != null && exactTickCount >= 2) {
        val minIntervals = exactTickCount - 1
        val maxIntervals = (maxTickCount ?: exactTickCount).coerceAtLeast(exactTickCount) - 1
        if (lo == hi) {
            val halfSpan = max(minIntervals.toLong(), abs(lo) / 100L).coerceAtMost(minIntervals.toLong())
            val step = max(1L, ceil(halfSpan.toDouble() / minIntervals.toDouble()).toLong())
            val lowSteps = minIntervals / 2
            val axisMin = (lo - step * lowSteps).let { if (lo >= 0L) it.coerceAtLeast(0L) else it }
            val ticks = (0..minIntervals).map { axisMin + it * step }
            return ChartAxisBounds(
                minTick = ticks.first(),
                maxTick = ticks.last(),
                step = step,
                ticks = ticks,
            )
        }

        if (maxIntervals > minIntervals) {
            val rawSpan = (hi - lo).toDouble().coerceAtLeast(1.0)
            val baseMag = 10.0.pow(floor(log10(rawSpan / maxIntervals.toDouble())))
            val primaryFactors = listOf(1.0, 2.0, 2.5, 5.0, 10.0, 20.0, 25.0, 50.0, 100.0)
            val secondaryFactors = listOf(1.5, 3.0, 4.0, 6.0, 7.5, 8.0, 12.5, 15.0, 30.0, 40.0, 75.0)

            fun pickAdaptiveCandidate(factors: List<Double>): Pair<ChartAxisBounds, Double>? {
                val matches = mutableListOf<Pair<ChartAxisBounds, Double>>()
                for (factor in factors) {
                    val stepDouble = factor * baseMag
                    val stepLong = stepDouble.roundToLong().coerceAtLeast(1L)
                    if (abs(stepDouble - stepLong.toDouble()) > 0.001) continue
                    val aMin = (floor(lo.toDouble() / stepLong) * stepLong).toLong().let {
                        if (lo >= 0L) it.coerceAtLeast(0L) else it
                    }
                    val aMax = (ceil(hi.toDouble() / stepLong) * stepLong).toLong()
                        .coerceAtLeast(aMin + stepLong)
                    val usedIntervals = ((aMax - aMin) / stepLong).toInt()
                    if (usedIntervals in minIntervals..maxIntervals) {
                        val ticks = (0..usedIntervals).map { i -> aMin + i * stepLong }
                        val fillRatio = (hi - lo).toDouble() / (aMax - aMin).toDouble().coerceAtLeast(1.0)
                        matches += ChartAxisBounds(
                            minTick = ticks.first(),
                            maxTick = ticks.last(),
                            step = stepLong,
                            ticks = ticks,
                        ) to fillRatio
                    }
                }
                if (matches.isEmpty()) return null
                // Prefer the fewest horizontal lines among clean candidates that already fill >= 85% of the height
                val efficient = matches.filter { it.second >= 0.85 }
                return if (efficient.isNotEmpty()) {
                    efficient.minWithOrNull(
                        compareBy<Pair<ChartAxisBounds, Double>> { it.first.ticks.size }
                            .thenByDescending { it.second },
                    )
                } else {
                    matches.maxByOrNull { it.second }
                }
            }

            val bestPrimary = pickAdaptiveCandidate(primaryFactors)
            if (bestPrimary != null && bestPrimary.second >= 0.85) return bestPrimary.first
            val bestSecondary = pickAdaptiveCandidate(secondaryFactors)
            when {
                bestPrimary != null && bestSecondary != null ->
                    return if (bestSecondary.second > bestPrimary.second + 0.02) {
                        bestSecondary.first
                    } else {
                        bestPrimary.first
                    }
                bestPrimary != null -> return bestPrimary.first
                bestSecondary != null -> return bestSecondary.first
            }
        }

        val intervalsTarget = minIntervals
        val rawSpan = (hi - lo).toDouble().coerceAtLeast(1.0)
        val rawStep = rawSpan / intervalsTarget.toDouble()
        val baseMag = 10.0.pow(floor(log10(rawStep)))
        val baseMagLong = baseMag.roundToLong().coerceAtLeast(1L)
        val candidateFactors = listOf(
            1.0, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 7.5, 8.0,
            10.0, 12.5, 15.0, 20.0, 25.0, 30.0, 40.0, 50.0, 75.0, 100.0,
        )

        var cleanMatch: ChartAxisBounds? = null
        var tightAlignedMatch: ChartAxisBounds? = null

        for (factor in candidateFactors) {
            val stepDouble = factor * baseMag
            val stepLong = stepDouble.roundToLong().coerceAtLeast(1L)
            if (abs(stepDouble - stepLong.toDouble()) > 0.001) continue

            val maxSpan = intervalsTarget.toLong() * stepLong
            if (maxSpan < hi - lo) continue

            if (tightAlignedMatch == null && baseMagLong >= 1L) {
                val excess = maxSpan - (hi - lo)
                val targetMin = (lo - excess / 2L).let { if (lo >= 0L) it.coerceAtLeast(0L) else it }
                val alignedMin = (floor(targetMin.toDouble() / baseMagLong) * baseMagLong).toLong().let {
                    if (lo >= 0L) it.coerceAtLeast(0L) else it
                }
                val candidateMin = if (alignedMin + maxSpan >= hi && alignedMin <= lo) {
                    alignedMin
                } else {
                    (hi - maxSpan).let { if (lo >= 0L) it.coerceAtLeast(0L) else it }
                }
                if (candidateMin <= lo && candidateMin + maxSpan >= hi) {
                    val ticks = (0..intervalsTarget).map { i -> candidateMin + i * stepLong }
                    tightAlignedMatch = ChartAxisBounds(
                        minTick = ticks.first(),
                        maxTick = ticks.last(),
                        step = stepLong,
                        ticks = ticks,
                    )
                }
            }

            var aMin = (floor(lo.toDouble() / stepLong) * stepLong).toLong().let {
                if (lo >= 0L) it.coerceAtLeast(0L) else it
            }
            var aMax = (ceil(hi.toDouble() / stepLong) * stepLong).toLong()
                .coerceAtLeast(aMin + stepLong)
            var usedIntervals = ((aMax - aMin) / stepLong).toInt()
            if (usedIntervals <= intervalsTarget) {
                while (usedIntervals < intervalsTarget) {
                    val bottomMargin = lo - aMin
                    val topMargin = aMax - hi
                    val canAddBottom = !(lo >= 0L && aMin - stepLong < 0L)
                    if (canAddBottom && bottomMargin < topMargin) {
                        aMin -= stepLong
                    } else {
                        aMax += stepLong
                    }
                    usedIntervals++
                }
                val ticks = (0..intervalsTarget).map { i -> aMin + i * stepLong }
                cleanMatch = ChartAxisBounds(
                    minTick = ticks.first(),
                    maxTick = ticks.last(),
                    step = stepLong,
                    ticks = ticks,
                )
                break
            }
        }

        if (cleanMatch != null && tightAlignedMatch != null &&
            cleanMatch.step.toDouble() > tightAlignedMatch.step.toDouble() * 1.2
        ) {
            return tightAlignedMatch
        }
        if (cleanMatch != null) return cleanMatch
        if (tightAlignedMatch != null) return tightAlignedMatch

        var fallbackStep = ceil(rawSpan / intervalsTarget.toDouble()).toLong().coerceAtLeast(1L)
        var aMin = (floor(lo.toDouble() / fallbackStep) * fallbackStep).toLong().let {
            if (lo >= 0L) it.coerceAtLeast(0L) else it
        }
        while (aMin + intervalsTarget.toLong() * fallbackStep < hi) {
            fallbackStep += 1L
            aMin = (floor(lo.toDouble() / fallbackStep) * fallbackStep).toLong().let {
                if (lo >= 0L) it.coerceAtLeast(0L) else it
            }
        }
        val ticks = (0..intervalsTarget).map { i -> aMin + i * fallbackStep }
        return ChartAxisBounds(
            minTick = ticks.first(),
            maxTick = ticks.last(),
            step = fallbackStep,
            ticks = ticks,
        )
    }

    if (lo == hi) {
        val pad = max(2L, abs(lo) / 100L).coerceAtMost(10L)
        val axisMin = (lo - pad).let { if (lo >= 0L) it.coerceAtLeast(0L) else it }
        val step = max(1L, pad / 2L)
        val ticks = (0L..4L).map { axisMin + it * step }
        return ChartAxisBounds(
            minTick = ticks.first(),
            maxTick = ticks.last(),
            step = step,
            ticks = ticks,
        )
    }

    val rawSpan = (hi - lo).toDouble().coerceAtLeast(1.0)
    val steps = targetSteps.coerceIn(3, 6).toDouble()
    val rawStep = rawSpan / steps
    val baseMag = 10.0.pow(floor(log10(rawStep)))

    val candidateFactors = listOf(
        1.0, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 7.5, 8.0,
        10.0, 12.5, 15.0, 20.0, 25.0, 30.0, 40.0, 50.0, 75.0, 100.0,
    )
    var chosenMin = lo
    var chosenMax = hi
    var chosenStep = 1L
    var found = false

    for (factor in candidateFactors) {
        val stepDouble = factor * baseMag
        val stepLong = stepDouble.roundToLong().coerceAtLeast(1L)
        if (abs(stepDouble - stepLong.toDouble()) > 0.001) continue

        val aMin = (floor(lo.toDouble() / stepLong) * stepLong).toLong().let {
            if (lo >= 0L) it.coerceAtLeast(0L) else it
        }
        val aMax = (ceil(hi.toDouble() / stepLong) * stepLong).toLong()
            .coerceAtLeast(aMin + stepLong)
        val intervals = ((aMax - aMin) / stepLong).toInt()
        if (intervals in 2..6) {
            chosenMin = aMin
            chosenMax = aMax
            chosenStep = stepLong
            found = true
            break
        }
    }

    if (!found) {
        val fallbackStep = ceil(rawSpan / 5.0).toLong().coerceAtLeast(1L)
        val aMin = (floor(lo.toDouble() / fallbackStep) * fallbackStep).toLong().let {
            if (lo >= 0L) it.coerceAtLeast(0L) else it
        }
        val aMax = (ceil(hi.toDouble() / fallbackStep) * fallbackStep).toLong()
            .coerceAtLeast(aMin + fallbackStep)
        chosenMin = aMin
        chosenMax = aMax
        chosenStep = fallbackStep
    }

    val intervals = ((chosenMax - chosenMin) / chosenStep).toInt().coerceAtLeast(1)
    val ticks = (0..intervals).map { i -> chosenMin + i * chosenStep }
    return ChartAxisBounds(
        minTick = ticks.first(),
        maxTick = ticks.last(),
        step = chosenStep,
        ticks = ticks,
    )
}

fun formatAdaptiveAxisTime(
    timestampMs: Long,
    visibleSpanMs: Long,
    totalSpanMs: Long,
): String {
    return when {
        visibleSpanMs > 24L * 3600_000L || (totalSpanMs > 36L * 3600_000L && visibleSpanMs > 6L * 3600_000L) ->
            TimeFormatter.formatDateShortTime12h(timestampMs)
        visibleSpanMs <= 45L * 60_000L ->
            TimeFormatter.formatTime12h(timestampMs)
        else ->
            TimeFormatter.formatShortTime12h(timestampMs)
    }
}

fun computeVisibleSeriesSlice(
    points: List<Pair<Long, Long>>,
    minTimeMs: Long,
    timeSpanMs: Long,
    viewport: ChartZoomViewport,
    isStepped: Boolean,
): Pair<List<Long>, VisibleSeriesStats> {
    if (points.isEmpty()) {
        return emptyList<Long>() to VisibleSeriesStats(0L, 0L, 0.0, 0L, 0)
    }
    if (points.size == 1) {
        val v = points.first().second
        return listOf(v) to VisibleSeriesStats(v, v, v.toDouble(), 0L, 1)
    }

    if (!viewport.isZoomed) {
        val allVals = points.map { it.second }
        val min = allVals.min()
        val max = allVals.max()
        val avg = allVals.map { it.toDouble() }.average()
        val net = allVals.last() - allVals.first()
        return allVals to VisibleSeriesStats(min, max, avg, net, points.size)
    }

    val visStartMs = minTimeMs + (timeSpanMs * viewport.startFraction).toLong()
    val visEndMs = minTimeMs + (timeSpanMs * viewport.endFraction).toLong()

    val n = points.size
    val pointU: (Int) -> Float = { idx ->
        if (timeSpanMs > 0L) {
            (points[idx].first - minTimeMs).toFloat() / timeSpanMs.toFloat()
        } else {
            idx.toFloat() / (n - 1).coerceAtLeast(1)
        }
    }

    val insideIndices = points.indices.filter { idx ->
        val u = pointU(idx)
        u in viewport.startFraction..viewport.endFraction
    }

    val scaleValues = mutableListOf<Long>()
    val firstInside = insideIndices.firstOrNull()
    val lastInside = insideIndices.lastOrNull()

    if (firstInside != null && firstInside > 0) {
        val prev = points[firstInside - 1]
        val curr = points[firstInside]
        val dt = (curr.first - prev.first).coerceAtLeast(1L)
        val t = ((visStartMs - prev.first).toDouble() / dt.toDouble()).coerceIn(0.0, 1.0)
        val boundaryVal = if (isStepped) prev.second else (prev.second + (curr.second - prev.second) * t).roundToLong()
        scaleValues += boundaryVal
    }

    insideIndices.forEach { idx ->
        scaleValues += points[idx].second
    }

    if (lastInside != null && lastInside < points.lastIndex) {
        val curr = points[lastInside]
        val next = points[lastInside + 1]
        val dt = (next.first - curr.first).coerceAtLeast(1L)
        val t = ((visEndMs - curr.first).toDouble() / dt.toDouble()).coerceIn(0.0, 1.0)
        val boundaryVal = if (isStepped) curr.second else (curr.second + (next.second - curr.second) * t).roundToLong()
        scaleValues += boundaryVal
    }

    if (scaleValues.isEmpty()) {
        // Zoomed completely between two consecutive points — interpolate both edges
        val spanIdx = points.indices.lastOrNull { idx ->
            pointU(idx) <= viewport.startFraction
        }?.coerceIn(0, (points.lastIndex - 1).coerceAtLeast(0)) ?: 0
        val a = points[spanIdx]
        val b = points[(spanIdx + 1).coerceAtMost(points.lastIndex)]
        val dt = (b.first - a.first).coerceAtLeast(1L)
        val tStart = ((visStartMs - a.first).toDouble() / dt.toDouble()).coerceIn(0.0, 1.0)
        val tEnd = ((visEndMs - a.first).toDouble() / dt.toDouble()).coerceIn(0.0, 1.0)
        val vStart = if (isStepped) a.second else (a.second + (b.second - a.second) * tStart).roundToLong()
        val vEnd = if (isStepped) a.second else (a.second + (b.second - a.second) * tEnd).roundToLong()
        scaleValues += vStart
        scaleValues += vEnd
    }

    val insideCounts = insideIndices.map { points[it].second }
    val statsSource = insideCounts.ifEmpty { scaleValues }
    val stats = VisibleSeriesStats(
        min = statsSource.min(),
        max = statsSource.max(),
        avg = statsSource.map { it.toDouble() }.average(),
        netDelta = statsSource.last() - statsSource.first(),
        visiblePointCount = insideIndices.size,
    )
    return scaleValues to stats
}

fun formatSignedPercentChange(previous: Long, current: Long): String? {
    if (previous <= 0L) return null
    val pct = ((current - previous).toDouble() / previous.toDouble()) * 100.0
    val sign = if (pct > 0.0) "+" else ""
    return String.format(Locale.US, "%s%.2f%%", sign, pct)
}

fun formatElapsedDurationArabic(deltaMs: Long): String {
    val safe = deltaMs.coerceAtLeast(0L)
    val seconds = safe / 1000L
    return when {
        seconds < 60L -> "${seconds}ث"
        seconds < 3600L -> {
            val mins = seconds / 60L
            val remSec = seconds % 60L
            if (remSec == 0L) "${mins}د" else "${mins}د ${remSec}ث"
        }
        seconds < 86_400L -> {
            val hrs = seconds / 3600L
            val remMin = (seconds % 3600L) / 60L
            if (remMin == 0L) "${hrs}س" else "${hrs}س ${remMin}د"
        }
        else -> {
            val days = seconds / 86_400L
            val remHr = (seconds % 86_400L) / 3600L
            if (remHr == 0L) "${days}ي" else "${days}ي ${remHr}س"
        }
    }
}

/**
 * Computes non-overlapping left X positions for stacked X-axis labels aligned to vertical gridlines.
 * Returns `null` at an index only if the total combined label width physically exceeds the available span.
 */
fun computePackedAxisLabelPositions(
    tickXs: List<Float>,
    widths: List<Float>,
    leftBound: Float,
    rightBound: Float,
    minGap: Float,
): List<Float?> {
    val n = tickXs.size
    if (n == 0 || widths.size != n) return emptyList()
    if (n == 1) {
        val w = widths[0]
        return listOf(leftBound.coerceAtMost((rightBound - w).coerceAtLeast(leftBound)))
    }

    val totalRequired = widths.sum() + (n - 1) * minGap
    val availableSpan = (rightBound - leftBound).coerceAtLeast(0f)
    if (totalRequired <= availableSpan + 0.5f) {
        val positions = FloatArray(n)
        positions[0] = leftBound
        positions[n - 1] = (rightBound - widths[n - 1]).coerceAtLeast(leftBound)
        for (i in 1 until n - 1) {
            positions[i] = tickXs[i] - widths[i] * 0.5f
        }
        for (i in 1 until n - 1) {
            positions[i] = maxOf(positions[i], positions[i - 1] + widths[i - 1] + minGap)
        }
        for (i in (n - 2) downTo 1) {
            positions[i] = minOf(positions[i], positions[i + 1] - widths[i] - minGap)
        }
        return positions.map { it }
    }

    // Fallback when extreme font scaling prevents fitting all labels simultaneously
    val result = arrayOfNulls<Float>(n)
    val firstX = leftBound
    val lastX = (rightBound - widths[n - 1]).coerceAtLeast(leftBound)
    result[0] = firstX
    var lastRight = firstX + widths[0]
    val maxAllowedRight = lastX - minGap
    for (i in 1 until n - 1) {
        val candidate = (tickXs[i] - widths[i] * 0.5f).coerceIn(leftBound, rightBound - widths[i])
        if (candidate >= lastRight + minGap && candidate + widths[i] <= maxAllowedRight) {
            result[i] = candidate
            lastRight = candidate + widths[i]
        }
    }
    if (lastX >= lastRight + minGap) {
        result[n - 1] = lastX
    }
    return result.toList()
}

/**
 * Returns every local midnight (00:00:00.000) timestamp strictly within [startMs, endMs].
 */
fun computeMidnightTimestampsInRange(
    startMs: Long,
    endMs: Long,
    timeZone: TimeZone = TimeZone.getDefault(),
): List<Long> {
    if (endMs <= startMs) return emptyList()
    val cal = Calendar.getInstance(timeZone)
    cal.timeInMillis = startMs
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    if (cal.timeInMillis < startMs) {
        cal.add(Calendar.DAY_OF_MONTH, 1)
    }
    val midnights = mutableListOf<Long>()
    while (cal.timeInMillis <= endMs && midnights.size <= 366) {
        midnights += cal.timeInMillis
        cal.add(Calendar.DAY_OF_MONTH, 1)
    }
    return midnights
}
