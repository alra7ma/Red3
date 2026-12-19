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
    fun `fetcher doubles timeout to 192s and rejects zero readings at parser boundary`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fetcher = com.example.data.web.WebViewCounterFetcher(context)
        assertEquals(192_000L, com.example.data.web.WebViewCounterFetcher.TOTAL_TIMEOUT_MS)
        assertEquals(272, com.example.data.web.WebViewCounterFetcher.MAX_POLL_ATTEMPTS)

        val zeroJson = """{"found":true,"rawText":"0","source":"VODAFONE_FOOTER_COUNTER","selector":"#s"}"""
        val quoted = org.json.JSONObject.quote(zeroJson)
        val parsed = fetcher.parseJsEvaluationResult(quoted, "https://example.com", isCustomSelector = false)
        org.junit.Assert.assertTrue(parsed is FetchCounterResult.Failure)
    }
}
