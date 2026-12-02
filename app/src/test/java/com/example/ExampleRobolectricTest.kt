package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.MonitorRepository
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsDataStore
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
        assertEquals(3, history.size)
        db.close()
    }
}
