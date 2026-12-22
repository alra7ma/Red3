package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.MonitorRepository
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.local.isZeroBaselineAnchor
import com.example.data.web.CounterFetcher
import com.example.model.ChangeDirection
import com.example.model.CounterReading
import com.example.model.FetchCounterResult
import com.example.model.MonitorPreset
import com.example.notifications.NotificationHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("عداد الأرقام", appName)
    }

    @Test
    fun `repository tracks baseline decrease and increase accurately`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val settings = SettingsDataStore(context)
        settings.resetStats(MonitorPreset.VODAFONE_RED)

        val readings = ArrayDeque(
            listOf(
                FetchCounterResult.Success(
                    CounterReading(120L, "1 - 12 of 120", "DOM_BELOW_NUMBERS", "#counter", "https://example.com")
                ),
                FetchCounterResult.Success(
                    CounterReading(115L, "1 - 12 of 115", "DOM_BELOW_NUMBERS", "#counter", "https://example.com")
                ),
                FetchCounterResult.Success(
                    CounterReading(124L, "1 - 12 of 124", "DOM_BELOW_NUMBERS", "#counter", "https://example.com")
                ),
            )
        )

        val fakeFetcher = object : CounterFetcher {
            override suspend fun fetchCounter(url: String, customSelector: String): FetchCounterResult =
                readings.removeFirst()
        }

        val repo = MonitorRepository(
            snapshotDao = db.monitorSnapshotDao(),
            settingsStore = settings,
            counterFetcher = fakeFetcher,
            notificationHelper = NotificationHelper(context),
        )

        val first = repo.performCounterCheck()
        assertEquals(ChangeDirection.BASELINE, first.direction)
        assertEquals(120L, first.currentCount)

        val second = repo.performCounterCheck()
        assertEquals(ChangeDirection.DECREASED, second.direction)
        assertEquals(-5L, second.delta)

        val third = repo.performCounterCheck()
        assertEquals(ChangeDirection.INCREASED, third.direction)
        assertEquals(9L, third.delta)

        val prefs = repo.preferencesFlow.first()
        assertEquals(124L, prefs.lastKnownCount)
        assertEquals(1, prefs.increaseAlertsCount)
        assertEquals(1, prefs.decreaseEventsCount)

        val history = repo.snapshotsFlow.first()
        assertEquals(4, history.size)
        assertEquals(3, history.count { !it.isZeroBaselineAnchor() })
        db.close()
    }

    @Test
    fun `zero count reading is treated as server error and recovery does not trigger false drop`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val settings = SettingsDataStore(context)
        settings.resetStats(MonitorPreset.VODAFONE_RED)

        val readings = ArrayDeque(
            listOf(
                FetchCounterResult.Success(
                    CounterReading(150L, "1 - 12 of 150", "DOM_BELOW_NUMBERS", "#counter", "https://example.com")
                ),
                FetchCounterResult.Success(
                    CounterReading(0L, "0", "VODAFONE_FOOTER_COUNTER", "#counter", "https://example.com")
                ),
                FetchCounterResult.Success(
                    CounterReading(150L, "1 - 12 of 150", "DOM_BELOW_NUMBERS", "#counter", "https://example.com")
                ),
            )
        )

        val fakeFetcher = object : CounterFetcher {
            override suspend fun fetchCounter(url: String, customSelector: String): FetchCounterResult =
                readings.removeFirst()
        }

        val repo = MonitorRepository(
            snapshotDao = db.monitorSnapshotDao(),
            settingsStore = settings,
            counterFetcher = fakeFetcher,
            notificationHelper = NotificationHelper(context),
        )

        val baseline = repo.performCounterCheck()
        assertEquals(ChangeDirection.BASELINE, baseline.direction)
        assertEquals(150L, baseline.currentCount)

        val zeroCheck = repo.performCounterCheck()
        assertEquals(ChangeDirection.ERROR, zeroCheck.direction)
        assertEquals(150L, zeroCheck.currentCount)

        val recovery = repo.performCounterCheck()
        assertEquals(ChangeDirection.UNCHANGED, recovery.direction)
        assertEquals(0L, recovery.delta)
        assertEquals(150L, recovery.currentCount)

        val prefs = repo.preferencesFlow.first()
        assertEquals(150L, prefs.lastKnownCount)
        assertEquals(0, prefs.increaseAlertsCount)
        assertEquals(0, prefs.decreaseEventsCount)
        db.close()
    }

    @Test
    fun `fetcher uses 300s staged retry schedule scaled by interval and rejects zero readings`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fetcher = com.example.data.web.WebViewCounterFetcher(context)
        assertEquals(300_000L, com.example.data.web.WebViewCounterFetcher.TOTAL_TIMEOUT_MS)
        assertEquals(407, com.example.data.web.WebViewCounterFetcher.MAX_POLL_ATTEMPTS)
        assertEquals(
            listOf(30_000L, 30_000L, 60_000L, 60_000L, 120_000L),
            com.example.data.web.WebViewCounterFetcher.FULL_RETRY_STAGE_TIMEOUTS_MS,
        )
        assertEquals(
            listOf(30_000L, 30_000L, 60_000L, 60_000L, 120_000L),
            com.example.data.web.WebViewCounterFetcher.retryStageTimeoutsMsForInterval(300),
        )
        assertEquals(
            listOf(30_000L, 30_000L, 60_000L, 60_000L, 120_000L),
            com.example.data.web.WebViewCounterFetcher.retryStageTimeoutsMsForInterval(3600),
        )
        assertEquals(
            listOf(30_000L, 30_000L, 60_000L, 60_000L),
            com.example.data.web.WebViewCounterFetcher.retryStageTimeoutsMsForInterval(180),
        )
        assertEquals(
            listOf(30_000L, 30_000L),
            com.example.data.web.WebViewCounterFetcher.retryStageTimeoutsMsForInterval(60),
        )

        val zeroJson = """{"found":true,"rawText":"0","source":"VODAFONE_FOOTER_COUNTER","selector":"#s"}"""
        val quoted = org.json.JSONObject.quote(zeroJson)
        val parsed = fetcher.parseJsEvaluationResult(quoted, "https://example.com", isCustomSelector = false)
        org.junit.Assert.assertTrue(parsed is FetchCounterResult.Failure)
    }

    @Test
    fun `post zero reading across intervening timeout does not set lastSuddenIncreaseTimestampMs`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val settings = SettingsDataStore(context)
        settings.resetStats(MonitorPreset.VODAFONE_RED)

        val readings = ArrayDeque(
            listOf(
                FetchCounterResult.Success(
                    CounterReading(100L, "1 - 12 of 100", "DOM_BELOW_NUMBERS", "#counter", "https://example.com")
                ),
                FetchCounterResult.Failure(
                    reason = "أظهر الموقع القيمة (0) — لم تُحتسب كقراءة صحيحة",
                    rawSnippet = "ZERO_COUNT",
                ),
                FetchCounterResult.Failure(
                    reason = "تعذر العثور على قراءة صحيحة بعد 5 محاولات بإجمالي مهلة 300 ثانية",
                    rawSnippet = "",
                ),
                FetchCounterResult.Success(
                    CounterReading(120L, "1 - 12 of 120", "DOM_BELOW_NUMBERS", "#counter", "https://example.com")
                ),
            )
        )

        val observedIntervals = mutableListOf<Int>()
        val fakeFetcher = object : CounterFetcher {
            override suspend fun fetchCounter(url: String, customSelector: String): FetchCounterResult =
                readings.removeFirst()

            override suspend fun fetchCounterWithSnapshotOnIncrease(
                url: String,
                customSelector: String,
                previousCount: Long?,
                captureOnIncrease: Boolean,
                scanIntervalSeconds: Int,
            ): Pair<FetchCounterResult, String?> {
                observedIntervals += scanIntervalSeconds
                return readings.removeFirst() to null
            }
        }

        val repo = MonitorRepository(
            snapshotDao = db.monitorSnapshotDao(),
            settingsStore = settings,
            counterFetcher = fakeFetcher,
            notificationHelper = NotificationHelper(context),
        )

        repo.performCounterCheck() // 100 baseline
        repo.performCounterCheck() // 0 error
        repo.performCounterCheck() // timeout error
        val recovery = repo.performCounterCheck() // 120 recovery

        assertEquals(4, observedIntervals.size)
        assertEquals(120L, recovery.currentCount)
        assertEquals(20L, recovery.delta)
        val prefs = repo.preferencesFlow.first()
        org.junit.Assert.assertNull(prefs.lastSuddenIncreaseTimestampMs)
        db.close()
    }

    @Test
    fun `zero anchor and post zero readings are excluded from chart and surge analytics`() {
        val t0 = 1_700_000_000_000L
        val zeroAnchor = com.example.data.local.buildZeroBaselineSnapshot(
            counterKey = com.example.model.MonitorTarget.KEY_RED,
            earliestTimestampMs = null,
            baselineCount = 0L,
        )
        val s1 = com.example.data.local.MonitorSnapshotEntity(
            id = 1L,
            monitorPreset = MonitorPreset.VODAFONE_RED,
            counterKey = com.example.model.MonitorTarget.KEY_RED,
            timestampMs = t0,
            previousCount = null,
            currentCount = 100L,
            delta = 0L,
            direction = ChangeDirection.BASELINE,
            rawCounterText = "100",
            extractionSource = "DOM",
        )
        val sZero = com.example.data.local.MonitorSnapshotEntity(
            id = 2L,
            monitorPreset = MonitorPreset.VODAFONE_RED,
            counterKey = com.example.model.MonitorTarget.KEY_RED,
            timestampMs = t0 + 60_000L,
            previousCount = 100L,
            currentCount = null,
            delta = 0L,
            direction = ChangeDirection.ERROR,
            rawCounterText = "ZERO_COUNT",
            extractionSource = "WEBVIEW",
            errorMessage = "أظهر الموقع القيمة (0)",
        )
        val sPostZero = com.example.data.local.MonitorSnapshotEntity(
            id = 3L,
            monitorPreset = MonitorPreset.VODAFONE_RED,
            counterKey = com.example.model.MonitorTarget.KEY_RED,
            timestampMs = t0 + 120_000L,
            previousCount = 100L,
            currentCount = 120L,
            delta = 20L,
            direction = ChangeDirection.INCREASED,
            rawCounterText = "120",
            extractionSource = "DOM",
        )
        val sDrop = com.example.data.local.MonitorSnapshotEntity(
            id = 4L,
            monitorPreset = MonitorPreset.VODAFONE_RED,
            counterKey = com.example.model.MonitorTarget.KEY_RED,
            timestampMs = t0 + 180_000L,
            previousCount = 120L,
            currentCount = 115L,
            delta = -5L,
            direction = ChangeDirection.DECREASED,
            rawCounterText = "115",
            extractionSource = "DOM",
        )

        val all = listOf(zeroAnchor, s1, sZero, sPostZero, sDrop)
        val postZero = com.example.data.MonitorChainAnalytics.findPostZeroReadingTimestamps(all)
        assertEquals(setOf(sPostZero.timestampMs), postZero)

        val chartPoints = com.example.ui.components.buildTelemetryChartPoints(
            validSnapshots = listOf(zeroAnchor, s1, sPostZero, sDrop),
            lastKnownCount = 115L,
            lastCheckTimestampMs = sDrop.timestampMs,
            window = com.example.ui.components.ChartTimeWindow.ALL,
            customFilter = com.example.ui.components.CustomChartFilter(),
            excludedSurgeTimestampsMs = postZero,
        )
        assertEquals(3, chartPoints.size)
        org.junit.Assert.assertTrue(chartPoints.all { it.count > 0L })
        org.junit.Assert.assertTrue(chartPoints[1].isPostZero)
        assertEquals(
            -1,
            com.example.ui.components.findLastSuddenSurgeIndex(
                sorted = listOf(s1, sPostZero, sDrop),
                excludedSurgeTimestampsMs = postZero,
            ),
        )
        assertEquals(
            0,
            com.example.ui.components.DropHeatmapCalculator.compute(all).totalJumps,
        )
        assertEquals(
            0,
            com.example.util.DropCadenceAnalyzer.analyze(all, nowMs = t0 + 200_000L).totalIncreaseDrops,
        )
    }

    @Test
    fun `readings below 50 are rejected as invalid, excluded from chart, and post-low recovery is not a surge`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fetcher = com.example.data.web.WebViewCounterFetcher(context)

        val lowJson = org.json.JSONObject.quote(
            """{"found":true,"rawText":"49","source":"VODAFONE_FOOTER_COUNTER","selector":"#s"}"""
        )
        val parsedLow = fetcher.parseJsEvaluationResult(lowJson, "https://example.com", isCustomSelector = false)
        org.junit.Assert.assertTrue(parsedLow is FetchCounterResult.Failure)
        assertEquals("LOW_COUNT:49", (parsedLow as FetchCounterResult.Failure).rawSnippet)

        val valid50Json = org.json.JSONObject.quote(
            """{"found":true,"rawText":"50","source":"VODAFONE_FOOTER_COUNTER","selector":"#s"}"""
        )
        val parsed50 = fetcher.parseJsEvaluationResult(valid50Json, "https://example.com", isCustomSelector = false)
        org.junit.Assert.assertTrue(parsed50 is FetchCounterResult.Success)
        assertEquals(50L, (parsed50 as FetchCounterResult.Success).reading.totalCount)

        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val settings = SettingsDataStore(context)
        settings.resetStats(MonitorPreset.VODAFONE_RED)

        val readings = ArrayDeque(
            listOf(
                FetchCounterResult.Success(
                    CounterReading(100L, "1 - 12 of 100", "DOM_BELOW_NUMBERS", "#counter", "https://example.com")
                ),
                FetchCounterResult.Success(
                    CounterReading(35L, "1 - 12 of 35", "DOM_BELOW_NUMBERS", "#counter", "https://example.com")
                ),
                FetchCounterResult.Failure(
                    reason = "تعذر العثور على قراءة صحيحة بعد 5 محاولات",
                    rawSnippet = "",
                ),
                FetchCounterResult.Success(
                    CounterReading(125L, "1 - 12 of 125", "DOM_BELOW_NUMBERS", "#counter", "https://example.com")
                ),
            )
        )
        val fakeFetcher = object : CounterFetcher {
            override suspend fun fetchCounter(url: String, customSelector: String): FetchCounterResult =
                readings.removeFirst()

            override suspend fun fetchCounterWithSnapshotOnIncrease(
                url: String,
                customSelector: String,
                previousCount: Long?,
                captureOnIncrease: Boolean,
                scanIntervalSeconds: Int,
            ): Pair<FetchCounterResult, String?> = readings.removeFirst() to null
        }

        val repo = MonitorRepository(
            snapshotDao = db.monitorSnapshotDao(),
            settingsStore = settings,
            counterFetcher = fakeFetcher,
            notificationHelper = NotificationHelper(context),
        )

        repo.performCounterCheck() // 100 baseline
        val lowOutcome = repo.performCounterCheck() // 35 invalid (< 50)
        assertEquals(ChangeDirection.ERROR, lowOutcome.direction)
        assertEquals(100L, lowOutcome.currentCount)
        repo.performCounterCheck() // timeout error
        val recovery = repo.performCounterCheck() // 125 recovery

        assertEquals(125L, recovery.currentCount)
        assertEquals(25L, recovery.delta)
        val prefs = repo.preferencesFlow.first()
        org.junit.Assert.assertNull(prefs.lastSuddenIncreaseTimestampMs)

        val storedAsc = db.monitorSnapshotDao().getAllByCounterKeyAscOnce(com.example.model.MonitorTarget.KEY_RED)
        val postInvalid = com.example.data.MonitorChainAnalytics.findPostZeroReadingTimestamps(storedAsc)
        org.junit.Assert.assertTrue(postInvalid.isNotEmpty())
        assertEquals(
            0,
            com.example.ui.components.DropHeatmapCalculator.compute(storedAsc).totalJumps,
        )
        assertEquals(
            0,
            com.example.util.DropCadenceAnalyzer.analyze(storedAsc, nowMs = storedAsc.last().timestampMs + 10_000L).totalIncreaseDrops,
        )

        val t0 = 1_700_000_000_000L
        val legacyLow = com.example.data.local.MonitorSnapshotEntity(
            id = 91L,
            monitorPreset = MonitorPreset.VODAFONE_RED,
            counterKey = com.example.model.MonitorTarget.KEY_RED,
            timestampMs = t0,
            previousCount = 100L,
            currentCount = 49L,
            delta = -51L,
            direction = ChangeDirection.DECREASED,
            rawCounterText = "49",
            extractionSource = "DOM",
        )
        val validSnap = com.example.data.local.MonitorSnapshotEntity(
            id = 92L,
            monitorPreset = MonitorPreset.VODAFONE_RED,
            counterKey = com.example.model.MonitorTarget.KEY_RED,
            timestampMs = t0 + 60_000L,
            previousCount = 100L,
            currentCount = 50L,
            delta = -50L,
            direction = ChangeDirection.DECREASED,
            rawCounterText = "50",
            extractionSource = "DOM",
        )
        assertEquals(
            1,
            com.example.ui.components.computeTelemetryChartPointsCount(
                points = listOf(legacyLow, validSnap),
                lastKnownCount = 45L,
                lastCheckTimestampMs = t0 + 120_000L,
            ),
        )

        val backupJson = """
            {
              "version": 5,
              "activeCounterKey": "VODAFONE_RED",
              "snapshots": [
                {"counterKey":"VODAFONE_RED","timestampMs":1000,"currentCount":100,"delta":0,"direction":"BASELINE","rawCounterText":"100","extractionSource":"DOM"},
                {"counterKey":"VODAFONE_RED","timestampMs":2000,"previousCount":100,"currentCount":30,"delta":-70,"direction":"DECREASED","rawCounterText":"30","extractionSource":"DOM"},
                {"counterKey":"VODAFONE_RED","timestampMs":3000,"previousCount":30,"currentCount":120,"delta":90,"direction":"INCREASED","rawCounterText":"120","extractionSource":"DOM"}
              ]
            }
        """.trimIndent()
        val parsedBackup = com.example.util.LocalBackupHelper.parse(backupJson)!!
        assertEquals(ChangeDirection.ERROR, parsedBackup.snapshots[1].direction)
        org.junit.Assert.assertNull(parsedBackup.snapshots[1].currentCount)
        org.junit.Assert.assertNull(parsedBackup.snapshots[2].previousCount)

        db.close()
    }
}
