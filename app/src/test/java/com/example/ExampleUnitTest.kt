package com.example

import com.example.data.MonitorRepository
import com.example.data.local.MonitorSnapshotEntity
import com.example.model.ChangeDirection
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.ui.components.ChartTimeWindow
import com.example.ui.components.CustomChartFilter
import com.example.ui.components.CustomChartFilterUnit
import com.example.ui.components.computePackedAxisLabelPositions
import com.example.ui.components.computeTelemetryChartPointsCount
import org.junit.Assert.*
import org.junit.Test

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun chartPointsCount_matchesValidSnapshotsAndOptionalLiveTail() {
    val baseTime = 1_700_000_000_000L
    val snapshots = listOf(
      MonitorSnapshotEntity(
        id = 1L,
        monitorPreset = MonitorPreset.VODAFONE_RED,
        counterKey = "VODAFONE_RED",
        timestampMs = baseTime,
        previousCount = null,
        currentCount = 100L,
        delta = 0L,
        direction = ChangeDirection.BASELINE,
        rawCounterText = "100",
        extractionSource = "DOM",
      ),
      MonitorSnapshotEntity(
        id = 2L,
        monitorPreset = MonitorPreset.VODAFONE_RED,
        counterKey = "VODAFONE_RED",
        timestampMs = baseTime + 10_000L,
        previousCount = 100L,
        currentCount = null,
        delta = 0L,
        direction = ChangeDirection.ERROR,
        rawCounterText = "",
        extractionSource = "WEBVIEW",
      ),
      MonitorSnapshotEntity(
        id = 3L,
        monitorPreset = MonitorPreset.VODAFONE_RED,
        counterKey = "VODAFONE_RED",
        timestampMs = baseTime + 20_000L,
        previousCount = 100L,
        currentCount = 115L,
        delta = 15L,
        direction = ChangeDirection.INCREASED,
        rawCounterText = "115",
        extractionSource = "DOM",
      ),
    )

    assertEquals(
      2,
      computeTelemetryChartPointsCount(
        points = snapshots,
        lastKnownCount = 115L,
        lastCheckTimestampMs = baseTime + 21_000L,
        window = ChartTimeWindow.ALL,
      )
    )
    assertEquals(
      3,
      computeTelemetryChartPointsCount(
        points = snapshots,
        lastKnownCount = 115L,
        lastCheckTimestampMs = baseTime + 30_000L,
        window = ChartTimeWindow.ALL,
      )
    )
  }

  @Test
  fun chartPointsCount_excludesZeroSnapshotsAndZeroLiveTail() {
    val baseTime = 1_700_000_000_000L
    val snapshots = listOf(
      MonitorSnapshotEntity(
        id = 1L,
        monitorPreset = MonitorPreset.VODAFONE_RED,
        counterKey = "VODAFONE_RED",
        timestampMs = baseTime,
        previousCount = null,
        currentCount = 0L,
        delta = 0L,
        direction = ChangeDirection.BASELINE,
        rawCounterText = "0",
        extractionSource = "DOM",
      ),
      MonitorSnapshotEntity(
        id = 2L,
        monitorPreset = MonitorPreset.VODAFONE_RED,
        counterKey = "VODAFONE_RED",
        timestampMs = baseTime + 10_000L,
        previousCount = null,
        currentCount = 140L,
        delta = 0L,
        direction = ChangeDirection.BASELINE,
        rawCounterText = "140",
        extractionSource = "DOM",
      ),
    )

    assertEquals(
      1,
      computeTelemetryChartPointsCount(
        points = snapshots,
        lastKnownCount = 0L,
        lastCheckTimestampMs = baseTime + 20_000L,
        window = ChartTimeWindow.ALL,
      )
    )
  }

  @Test
  fun chartPointsCount_supportsCustomDaysHoursAndReadings() {
    val nowMs = 1_700_000_000_000L
    val hourMs = 3_600_000L
    val dayMs = 24L * hourMs
    val snapshots = listOf(
      MonitorSnapshotEntity(
        id = 1L,
        monitorPreset = MonitorPreset.VODAFONE_RED,
        counterKey = "VODAFONE_RED",
        timestampMs = nowMs - 5L * dayMs,
        previousCount = null,
        currentCount = 100L,
        delta = 0L,
        direction = ChangeDirection.BASELINE,
        rawCounterText = "100",
        extractionSource = "DOM",
      ),
      MonitorSnapshotEntity(
        id = 2L,
        monitorPreset = MonitorPreset.VODAFONE_RED,
        counterKey = "VODAFONE_RED",
        timestampMs = nowMs - 2L * dayMs,
        previousCount = 100L,
        currentCount = 120L,
        delta = 20L,
        direction = ChangeDirection.INCREASED,
        rawCounterText = "120",
        extractionSource = "DOM",
      ),
      MonitorSnapshotEntity(
        id = 3L,
        monitorPreset = MonitorPreset.VODAFONE_RED,
        counterKey = "VODAFONE_RED",
        timestampMs = nowMs - 5L * hourMs,
        previousCount = 120L,
        currentCount = 135L,
        delta = 15L,
        direction = ChangeDirection.INCREASED,
        rawCounterText = "135",
        extractionSource = "DOM",
      ),
      MonitorSnapshotEntity(
        id = 4L,
        monitorPreset = MonitorPreset.VODAFONE_RED,
        counterKey = "VODAFONE_RED",
        timestampMs = nowMs - 1L * hourMs,
        previousCount = 135L,
        currentCount = 150L,
        delta = 15L,
        direction = ChangeDirection.INCREASED,
        rawCounterText = "150",
        extractionSource = "DOM",
      ),
    )

    // Custom 3 days includes snapshot 2,3,4 + anchor 1 = 4
    assertEquals(
      4,
      computeTelemetryChartPointsCount(
        points = snapshots,
        window = ChartTimeWindow.CUSTOM,
        customFilter = CustomChartFilter(CustomChartFilterUnit.DAYS, 3),
        nowMs = nowMs,
      )
    )
    // Custom 3 hours includes snapshot 4 + anchor 3 = 2
    assertEquals(
      2,
      computeTelemetryChartPointsCount(
        points = snapshots,
        window = ChartTimeWindow.CUSTOM,
        customFilter = CustomChartFilter(CustomChartFilterUnit.HOURS, 3),
        nowMs = nowMs,
      )
    )
    // Custom 3 readings with live tail keeps total readings = 3
    assertEquals(
      3,
      computeTelemetryChartPointsCount(
        points = snapshots,
        lastKnownCount = 155L,
        lastCheckTimestampMs = nowMs,
        window = ChartTimeWindow.CUSTOM,
        customFilter = CustomChartFilter(CustomChartFilterUnit.READINGS, 3),
        nowMs = nowMs,
      )
    )
  }

  @Test
  fun packedAxisLabelPositions_keepsAllSixLabelsNonOverlapping() {
    val left = 40f
    val usable = 220f
    val tickXs = listOf(0f, 0.2f, 0.4f, 0.6f, 0.8f, 1f).map { left + it * usable }
    val widths = List(6) { 32f }
    val positions = computePackedAxisLabelPositions(
      tickXs = tickXs,
      widths = widths,
      leftBound = left,
      rightBound = left + usable + 6f,
      minGap = 2f,
    )

    assertEquals(6, positions.size)
    assertTrue(positions.all { it != null })
    for (i in 0 until 5) {
      val cur = positions[i]!!
      val next = positions[i + 1]!!
      assertTrue("Label $i overlaps next", cur + widths[i] + 2f <= next + 0.01f)
    }
  }

  @Test
  fun packedAxisLabelPositions_keepsAllEightLabelsNonOverlapping() {
    val left = 40f
    val usable = 230f
    val tickXs = List(8) { it / 7f }.map { left + it * usable }
    val widths = List(8) { 24f }
    val positions = computePackedAxisLabelPositions(
      tickXs = tickXs,
      widths = widths,
      leftBound = left,
      rightBound = left + usable + 6f,
      minGap = 2f,
    )

    assertEquals(8, positions.size)
    assertTrue(positions.all { it != null })
    for (i in 0 until 7) {
      val cur = positions[i]!!
      val next = positions[i + 1]!!
      assertTrue("Label $i overlaps next", cur + widths[i] + 2f <= next + 0.01f)
    }
  }

  @Test
  fun chartTimeWindows_containAllLast24hCustomAndSinceLastSurge() {
    assertEquals(
      listOf(
        ChartTimeWindow.ALL,
        ChartTimeWindow.LAST_24H,
        ChartTimeWindow.CUSTOM,
        ChartTimeWindow.SINCE_LAST_SURGE,
      ),
      ChartTimeWindow.entries,
    )
  }

  @Test
  fun sinceLastSurge_ignoresSmallIncreasesAndStartsAtLastSuddenSurgeReading() {
    val base = 1_700_000_000_000L
    fun snap(id: Long, prev: Long?, count: Long, delta: Long, dir: ChangeDirection) = MonitorSnapshotEntity(
      id = id,
      monitorPreset = MonitorPreset.VODAFONE_RED,
      counterKey = MonitorTarget.KEY_RED,
      timestampMs = base + id * 60_000L,
      previousCount = prev,
      currentCount = count,
      delta = delta,
      direction = dir,
      rawCounterText = count.toString(),
      extractionSource = "JS",
    )

    val snapshots = listOf(
      snap(1L, null, 100L, 0L, ChangeDirection.BASELINE),
      snap(2L, 100L, 90L, -10L, ChangeDirection.DECREASED),
      snap(3L, 90L, 115L, 25L, ChangeDirection.INCREASED),   // earlier sudden surge
      snap(4L, 115L, 108L, -7L, ChangeDirection.DECREASED),  // pre-surge reading (excluded!)
      snap(5L, 108L, 128L, 20L, ChangeDirection.INCREASED),  // last sudden surge (>= 10)
      snap(6L, 128L, 124L, -4L, ChangeDirection.DECREASED),
      snap(7L, 124L, 129L, 5L, ChangeDirection.INCREASED),   // small increase (must be ignored!)
      snap(8L, 129L, 120L, -9L, ChangeDirection.DECREASED),
    )

    // Expect snapshots 5, 6, 7, 8 (4 points — first reading is the high post-surge value)
    assertEquals(
      4,
      computeTelemetryChartPointsCount(
        points = snapshots,
        window = ChartTimeWindow.SINCE_LAST_SURGE,
        minAlertDelta = 10L,
      ),
    )

    val onlySmallIncreases = listOf(
      snap(1L, null, 100L, 0L, ChangeDirection.BASELINE),
      snap(2L, 100L, 104L, 4L, ChangeDirection.INCREASED),
      snap(3L, 104L, 109L, 5L, ChangeDirection.INCREASED),
      snap(4L, 109L, 105L, -4L, ChangeDirection.DECREASED),
    )
    assertEquals(
      4,
      computeTelemetryChartPointsCount(
        points = onlySmallIncreases,
        window = ChartTimeWindow.SINCE_LAST_SURGE,
        minAlertDelta = 10L,
      ),
    )
  }

  @Test
  fun computeActiveCounterMetrics_tracksDecreasesSinceLastSuddenIncrease() {
    val base = 1_700_000_000_000L
    fun snap(id: Long, prev: Long?, count: Long?, delta: Long, dir: ChangeDirection) = MonitorSnapshotEntity(
      id = id,
      monitorPreset = MonitorPreset.VODAFONE_RED,
      counterKey = MonitorTarget.KEY_RED,
      timestampMs = base + id * 1000L,
      previousCount = prev,
      currentCount = count,
      delta = delta,
      direction = dir,
      rawCounterText = count?.toString().orEmpty(),
      extractionSource = "JS",
    )

    val metrics = MonitorRepository.computeActiveCounterMetrics(
      snapshotsAsc = listOf(
        snap(1L, null, 100L, 0L, ChangeDirection.BASELINE),
        snap(2L, 100L, 92L, -8L, ChangeDirection.DECREASED),
        snap(3L, 92L, 120L, 28L, ChangeDirection.INCREASED),
        snap(4L, 120L, 117L, -3L, ChangeDirection.DECREASED),
        snap(5L, 117L, 117L, 0L, ChangeDirection.UNCHANGED),
        snap(6L, 117L, 122L, 5L, ChangeDirection.INCREASED),
        snap(7L, 122L, 116L, -6L, ChangeDirection.DECREASED),
        snap(8L, 116L, null, 0L, ChangeDirection.ERROR),
      ),
      suddenThreshold = 10L,
    )

    assertEquals(9L, metrics.decreasedSinceLastSuddenIncrease)
    assertEquals(1, metrics.unchangedCount)
    assertEquals(1, metrics.errorCount)
    assertEquals(1, metrics.smallIncreasesCount)
  }
}
