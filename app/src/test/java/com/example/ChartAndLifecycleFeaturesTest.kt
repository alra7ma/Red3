package com.example

import android.app.Notification
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.MonitorRepository
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.web.CounterFetcher
import com.example.model.ChangeDirection
import com.example.model.CounterProfile
import com.example.model.CounterReading
import com.example.model.FetchCounterResult
import com.example.model.FloatingOverlayConfig
import com.example.model.FloatingTapAction
import com.example.model.MonitorPreferences
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.notifications.NotificationHelper
import com.example.ui.components.ChartZoomViewport
import com.example.ui.components.OnboardingDialog
import com.example.ui.components.computeNiceAxisBounds
import com.example.ui.components.computeVisibleSeriesSlice
import com.example.ui.components.formatAdaptiveAxisTime
import com.example.ui.components.formatElapsedDurationArabic
import com.example.ui.components.formatSignedPercentChange
import com.example.ui.screens.settings.FloatingOverlayCustomizerCard
import com.example.ui.screens.settings.SettingsMonitoringContent
import com.example.ui.theme.RedCounterTheme
import com.example.util.IntervalDurationHelper
import com.example.util.IntervalUnit
import com.example.util.LocalBackupHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ChartAndLifecycleFeaturesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `computeNiceAxisBounds always produces uniform step intervals and covers bounds`() {
        val cases = listOf(
            100L to 107L,
            11L to 14L,
            0L to 70L,
            120L to 120L,
            100_000L to 100_004L,
            512L to 2_890L,
        )
        cases.forEach { (lo, hi) ->
            val bounds = computeNiceAxisBounds(lo, hi, targetSteps = 4)
            assertTrue("minTick <= lo for ($lo,$hi)", bounds.minTick <= lo)
            assertTrue("maxTick >= hi for ($lo,$hi)", bounds.maxTick >= hi)
            assertTrue("ticks >= 2 for ($lo,$hi)", bounds.ticks.size >= 2)
            for (i in 0 until bounds.ticks.lastIndex) {
                assertEquals(
                    "Uniform step violated for ($lo,$hi): ${bounds.ticks}",
                    bounds.step,
                    bounds.ticks[i + 1] - bounds.ticks[i],
                )
            }
        }
    }

    @Test
    fun `computeVisibleSeriesSlice interpolates zoomed boundaries and scopes stats`() {
        val points = listOf(
            0L to 100L,
            10_000L to 200L,
            20_000L to 210L,
            30_000L to 300L,
        )
        // Zoom 2x centered at 0.5 -> visible [0.25, 0.75] = [7_500ms, 22_500ms]
        val zoomed = ChartZoomViewport(zoomScale = 2f, centerFraction = 0.5f)
        val (scaleVals, stats) = computeVisibleSeriesSlice(
            points = points,
            minTimeMs = 0L,
            timeSpanMs = 30_000L,
            viewport = zoomed,
            isStepped = false,
        )
        // At 7_500ms linear interp between (0,100) and (10_000,200) = 175
        // Inside points: 200, 210
        // At 22_500ms linear interp between (20_000,210) and (30_000,300) = 233 (232.5 rounded)
        assertEquals(listOf(175L, 200L, 210L, 233L), scaleVals)
        assertEquals(200L, stats.min)
        assertEquals(210L, stats.max)
        assertEquals(10L, stats.netDelta)
        assertEquals(2, stats.visiblePointCount)
    }

    @Test
    fun `adaptive time formatter includes seconds on short windows and formatting helpers work`() {
        val ts = 1_700_000_005_000L
        val shortWindow = formatAdaptiveAxisTime(ts, visibleSpanMs = 5 * 60_000L, totalSpanMs = 60 * 60_000L)
        val mediumWindow = formatAdaptiveAxisTime(ts, visibleSpanMs = 3 * 3600_000L, totalSpanMs = 6 * 3600_000L)
        // Seconds format contains two colons (h:mm:ss a), short minute format contains one colon (h:mm a)
        assertEquals(2, shortWindow.count { it == ':' })
        assertEquals(1, mediumWindow.count { it == ':' })

        assertEquals("+20.00%", formatSignedPercentChange(100L, 120L))
        assertEquals("-10.00%", formatSignedPercentChange(200L, 180L))
        assertNull(formatSignedPercentChange(0L, 50L))

        assertEquals("45ث", formatElapsedDurationArabic(45_000L))
        assertEquals("2د 15ث", formatElapsedDurationArabic(135_000L))
    }

    @Test
    fun `ChartZoomViewport handles zoom focal point, pan clamping, double tap, and reset`() {
        val initial = ChartZoomViewport()
        assertFalse(initial.isZoomed)

        val zoomed = initial.zoomedBy(2f, focalScreenFraction = 0.25f)
        assertTrue(zoomed.isZoomed)
        assertEquals(2f, zoomed.safeZoom, 0.01f)
        assertEquals(0.5f, zoomed.visibleSpanFraction, 0.01f)
        // Focal data point at 0.25 should remain at screen fraction 0.25 -> startFraction = 0.25 - 0.25*0.5 = 0.125
        assertEquals(0.125f, zoomed.startFraction, 0.01f)

        val pannedRightEdge = zoomed.withPanProgress(1f)
        assertEquals(0.5f, pannedRightEdge.startFraction, 0.001f)
        assertEquals(1f, pannedRightEdge.endFraction, 0.001f)

        val toggled = initial.toggleDoubleTap(0.5f)
        assertTrue(toggled.isZoomed)
        val toggledBack = toggled.toggleDoubleTap(0.5f)
        assertFalse(toggledBack.isZoomed)
        assertEquals(1f, toggledBack.safeZoom, 0.001f)
    }

    @Test
    fun `deleteSnapshotById re-chains neighbors and leaves zero trace in Room or Stats`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val settings = SettingsDataStore(context)
        settings.resetStats(MonitorPreset.VODAFONE_RED)

        val readings = ArrayDeque(
            listOf(
                FetchCounterResult.Success(CounterReading(100L, "100", "DOM", "#c", "https://example.com")),
                FetchCounterResult.Success(CounterReading(120L, "120", "DOM", "#c", "https://example.com")),
                FetchCounterResult.Success(CounterReading(135L, "135", "DOM", "#c", "https://example.com")),
                FetchCounterResult.Failure("Server Error 500"),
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

        repo.performCounterCheck()
        repo.performCounterCheck()
        repo.performCounterCheck()
        repo.performCounterCheck()

        val initial = repo.snapshotsFlow.first().sortedWith(compareBy({ it.timestampMs }, { it.id }))
        assertEquals(4, initial.size)
        val s1 = initial[0]
        val s2 = initial[1]
        val s3 = initial[2]
        val s4Err = initial[3]

        // 1. Delete middle snapshot (s2 = 120) -> s3 should now link directly to s1 (100 -> 135, delta=+35)
        assertTrue(repo.deleteSnapshotById(s2.id))
        val afterMidDelete = repo.snapshotsFlow.first().sortedWith(compareBy({ it.timestampMs }, { it.id }))
        assertEquals(3, afterMidDelete.size)
        val updatedS3 = afterMidDelete.first { it.id == s3.id }
        assertEquals(100L, updatedS3.previousCount)
        assertEquals(35L, updatedS3.delta)
        assertEquals(ChangeDirection.INCREASED, updatedS3.direction)

        // 2. Delete the error snapshot (s4Err) -> lastErrorMessage must clear completely
        assertTrue(repo.deleteSnapshotById(s4Err.id))
        val prefsNoErr = repo.preferencesFlow.first()
        assertNull(prefsNoErr.lastErrorMessage)
        assertEquals(135L, prefsNoErr.lastKnownCount)

        // 3. Delete latest valid snapshot (s3) -> stats revert to s1 (100) cleanly
        assertTrue(repo.deleteSnapshotById(s3.id))
        val prefsAfterLatest = repo.preferencesFlow.first()
        assertEquals(100L, prefsAfterLatest.lastKnownCount)
        assertNull(prefsAfterLatest.previousCount)
        assertEquals(100L, prefsAfterLatest.minObservedCount)
        assertEquals(100L, prefsAfterLatest.maxObservedCount)
        assertEquals(0, prefsAfterLatest.increaseAlertsCount)

        // 4. Delete sole remaining snapshot (s1) -> all stats cleanly wiped
        assertTrue(repo.deleteSnapshotById(s1.id))
        val finalHistory = repo.snapshotsFlow.first()
        val finalPrefs = repo.preferencesFlow.first()
        assertTrue(finalHistory.isEmpty())
        assertNull(finalPrefs.lastKnownCount)
        assertEquals(0, finalPrefs.totalChecksCount)
        db.close()
    }

    @Test
    fun `offline pause updates runtime state and builds persistent notification message`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val settings = SettingsDataStore(context)
        val notifHelper = NotificationHelper(context)
        val repo = MonitorRepository(
            snapshotDao = db.monitorSnapshotDao(),
            settingsStore = settings,
            counterFetcher = object : CounterFetcher {
                override suspend fun fetchCounter(url: String, customSelector: String): FetchCounterResult =
                    FetchCounterResult.Failure("offline")
            },
            notificationHelper = notifHelper,
        )

        repo.setServiceRunning(true)
        repo.setPausedNoInternet(true)
        assertTrue(repo.runtimeState.value.isServiceRunning)
        assertTrue(repo.runtimeState.value.isPausedNoInternet)

        val notif = notifHelper.buildServiceStatusNotification(
            currentCount = 240L,
            lastCheckMs = 1_700_000_000_000L,
            intervalSeconds = 10,
            isCheckingNow = false,
            isPausedNoInternet = true,
        )
        val title = notif.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = notif.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        assertTrue("Expected offline pause title, got: $title", title.contains("المراقبة متوقفة (لا يوجد إنترنت)"))
        assertTrue("Expected offline pause body, got: $text", text.contains("المراقبة متوقفة لحين فتح بيانات الهاتف أو الواي فاي"))

        repo.setPausedNoInternet(false)
        assertFalse(repo.runtimeState.value.isPausedNoInternet)

        repo.setPausedNoInternet(true)
        repo.setServiceRunning(false)
        assertFalse(repo.runtimeState.value.isPausedNoInternet)
        db.close()
    }

    @Test
    fun `DropHeatmapCalculator excludes small jumps 1 to 50 and only counts deltas above 50`() {
        val now = 1_700_000_000_000L
        val snapshots = listOf(1L, 2L, 3L, 4L, 5L, 50L).mapIndexed { idx, delta ->
            com.example.data.local.MonitorSnapshotEntity(
                id = idx.toLong() + 1L,
                monitorPreset = MonitorPreset.VODAFONE_RED,
                counterKey = "VODAFONE_RED",
                timestampMs = now + idx * 1000L,
                previousCount = 100L,
                currentCount = 100L + delta,
                delta = delta,
                direction = ChangeDirection.INCREASED,
                rawCounterText = "${100 + delta}",
                extractionSource = "JS",
            )
        }
        val excludedSummary = com.example.ui.components.DropHeatmapCalculator.compute(snapshots)
        assertEquals(0, excludedSummary.totalJumps)
        assertEquals(0L, excludedSummary.totalAdded)
        assertNull(excludedSummary.peakHourBucket)

        val bulkSnap = com.example.data.local.MonitorSnapshotEntity(
            id = 99L,
            monitorPreset = MonitorPreset.VODAFONE_RED,
            counterKey = "VODAFONE_RED",
            timestampMs = now + 10_000L,
            previousCount = 150L,
            currentCount = 201L,
            delta = 51L,
            direction = ChangeDirection.INCREASED,
            rawCounterText = "201",
            extractionSource = "JS",
        )
        val includedSummary = com.example.ui.components.DropHeatmapCalculator.compute(snapshots + bulkSnap)
        assertEquals(1, includedSummary.totalJumps)
        assertEquals(51L, includedSummary.totalAdded)
    }

    @Test
    fun `IntervalDurationHelper validates converts decomposes and formats seconds minutes hours and days`() {
        assertEquals(5, IntervalDurationHelper.toValidatedIntervalSeconds("5", IntervalUnit.SECONDS))
        assertEquals(120, IntervalDurationHelper.toValidatedIntervalSeconds("2", IntervalUnit.MINUTES))
        assertEquals(10_800, IntervalDurationHelper.toValidatedIntervalSeconds("3", IntervalUnit.HOURS))
        assertEquals(172_800, IntervalDurationHelper.toValidatedIntervalSeconds("٢", IntervalUnit.DAYS))

        assertNull(IntervalDurationHelper.toValidatedIntervalSeconds("0", IntervalUnit.SECONDS))
        assertNull(IntervalDurationHelper.toValidatedIntervalSeconds("", IntervalUnit.MINUTES))
        assertNull(IntervalDurationHelper.toValidatedIntervalSeconds("400", IntervalUnit.DAYS))

        assertEquals(2 to IntervalUnit.DAYS, IntervalDurationHelper.decomposeIntervalSeconds(172_800))
        assertEquals(3 to IntervalUnit.HOURS, IntervalDurationHelper.decomposeIntervalSeconds(10_800))
        assertEquals(5 to IntervalUnit.MINUTES, IntervalDurationHelper.decomposeIntervalSeconds(300))
        assertEquals(45 to IntervalUnit.SECONDS, IntervalDurationHelper.decomposeIntervalSeconds(45))

        assertEquals("يوم واحد", IntervalDurationHelper.formatArabic(86_400))
        assertEquals("يومان", IntervalDurationHelper.formatArabic(172_800))
        assertEquals("3 ساعات", IntervalDurationHelper.formatArabic(10_800))
        assertEquals("5 دقائق", IntervalDurationHelper.formatArabic(300))
        assertEquals("15 ثانية", IntervalDurationHelper.formatArabic(15))
        assertEquals("2 ي", IntervalDurationHelper.formatCompactShort(172_800))
        assertEquals("3 س", IntervalDurationHelper.formatCompactShort(10_800))
    }

    @Test
    fun `SettingsDataStore persists custom intervals across seconds hours and days without 15s floor`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = SettingsDataStore(context)

        settings.updateIntervalSeconds(5)
        assertEquals(5, settings.rawDataFlow.first().let { settings.toMonitorPreferences(it).intervalSeconds })

        settings.updateIntervalSeconds(172_800)
        assertEquals(172_800, settings.rawDataFlow.first().let { settings.toMonitorPreferences(it).intervalSeconds })
    }

    @Test
    fun `custom interval box and unit options submit exact seconds when applied`() {
        var appliedSeconds: Int? = null
        composeRule.setContent {
            RedCounterTheme {
                Column {
                    SettingsMonitoringContent(
                        prefs = MonitorPreferences(intervalSeconds = 60),
                        counters = emptyList(),
                        customCounters = emptyList(),
                        formatInterval = IntervalDurationHelper::formatArabic,
                        onSelectInterval = { appliedSeconds = it },
                        onParallelMonitoringChange = {},
                        onCounterParallelChange = { _, _ -> },
                        onSelectCounter = {},
                        onOpenCounterConfig = {},
                        onOpenSniperConfig = {},
                        onOpenVipNumbers = {},
                        onOpenLivePickerForCounter = {},
                        onEditCustomCounter = {},
                        onDeleteCustomCounter = {},
                        onClearCustomSelector = {},
                        onAddCustomCounterClick = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("custom_interval_input").performTextReplacement("2")
        composeRule.onNodeWithTag("custom_interval_unit_days").performClick()
        composeRule.onNodeWithTag("custom_interval_apply_button").performClick()
        composeRule.waitForIdle()

        assertEquals(172_800, appliedSeconds)
    }

    @Test
    fun `detailed onboarding tour navigates all 6 steps supports back and dots and finishes cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var finished = false
        composeRule.setContent {
            RedCounterTheme {
                OnboardingDialog(onFinish = { finished = true })
            }
        }
        composeRule.waitForIdle()

        // Step 1 shows badge, detailed feature titles, tip, and no Previous button
        composeRule.onNodeWithTag("onboarding_step_counter")
            .assertTextEquals(context.getString(R.string.onboarding_step_badge, 1, 6))
        composeRule.onNodeWithText(context.getString(R.string.onboarding_step1_title))
            .assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.onboarding_step1_p1_title))
            .assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_previous_button").assertDoesNotExist()

        // Advance to Step 2
        composeRule.onNodeWithTag("onboarding_next_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_step_counter")
            .assertTextEquals(context.getString(R.string.onboarding_step_badge, 2, 6))
        composeRule.onNodeWithText(context.getString(R.string.onboarding_step2_title))
            .assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_previous_button").assertIsDisplayed()

        // Jump via step dot to Step 5, then go back to Step 4
        composeRule.onNodeWithTag("onboarding_step_dot_4").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_step_counter")
            .assertTextEquals(context.getString(R.string.onboarding_step_badge, 5, 6))
        composeRule.onNodeWithTag("onboarding_previous_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_step_counter")
            .assertTextEquals(context.getString(R.string.onboarding_step_badge, 4, 6))

        // Jump to final Step 6 and complete tour
        composeRule.onNodeWithTag("onboarding_step_dot_5").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_step_counter")
            .assertTextEquals(context.getString(R.string.onboarding_step_badge, 6, 6))
        composeRule.onNodeWithText(context.getString(R.string.onboarding_step6_title))
            .assertIsDisplayed()
        assertFalse(finished)

        composeRule.onNodeWithTag("onboarding_finish_button").performClick()
        composeRule.waitForIdle()
        assertTrue(finished)
    }

    @Test
    fun `detailed onboarding tour skip button closes onboarding immediately`() {
        var finished = false
        composeRule.setContent {
            RedCounterTheme {
                OnboardingDialog(onFinish = { finished = true })
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("onboarding_skip_button").performClick()
        composeRule.waitForIdle()
        assertTrue(finished)
    }

    @Test
    fun `FloatingOverlayConfig persists in SettingsDataStore and round trips in LocalBackupHelper`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = SettingsDataStore(context)

        val customConfig = FloatingOverlayConfig(
            pinnedCounterKey = MonitorTarget.KEY_FLEX,
            showStatusDot = false,
            showCounterName = true,
            showCountValue = true,
            showDeltaChip = false,
            showVipButton = false,
            showRefreshButton = true,
            showMonitorToggleButton = true,
            showTurboCheckoutButton = true,
            showCloseButton = false,
            primaryTapAction = FloatingTapAction.OPEN_TURBO_CHECKOUT,
        )
        settings.setFloatingOverlayConfig(customConfig)

        val loaded = settings.toMonitorPreferences(settings.rawDataFlow.first())
        assertEquals(customConfig, loaded.floatingOverlayConfig)

        val json = LocalBackupHelper.serialize(
            prefs = loaded,
            customCounters = emptyList(),
            sniperRules = emptyMap(),
        )
        val parsed = LocalBackupHelper.parse(json)
        assertEquals(customConfig, parsed?.floatingOverlayConfig)
    }

    @Test
    fun `FloatingOverlayCustomizerCard lets user choose counter elements buttons and tap action`() {
        var currentConfig by mutableStateOf(FloatingOverlayConfig())
        val sampleCounters = listOf(
            CounterProfile(
                key = MonitorTarget.KEY_RED,
                preset = MonitorPreset.VODAFONE_RED,
                title = "فودافون ريد",
                shortTitle = "ريد",
                url = MonitorTarget.RED_URL,
                cssSelector = "",
                isBuiltIn = true,
                includeInParallel = true,
            ),
            CounterProfile(
                key = MonitorTarget.KEY_FLEX,
                preset = MonitorPreset.VODAFONE_FLEX,
                title = "فودافون فليكس",
                shortTitle = "فليكس",
                url = MonitorTarget.FLEX_URL,
                cssSelector = "",
                isBuiltIn = true,
                includeInParallel = true,
            ),
        )

        composeRule.setContent {
            RedCounterTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    FloatingOverlayCustomizerCard(
                        config = currentConfig,
                        counters = sampleCounters,
                        activeCounterKey = MonitorTarget.KEY_RED,
                        activeCounterName = "ريد",
                        onConfigChange = { currentConfig = it },
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("floating_counter_option_${MonitorTarget.KEY_FLEX}")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        assertEquals(MonitorTarget.KEY_FLEX, currentConfig.pinnedCounterKey)

        composeRule.onNodeWithTag("floating_toggle_counter_name")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        assertFalse(currentConfig.showCounterName)

        composeRule.onNodeWithTag("floating_toggle_monitor_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        assertTrue(currentConfig.showMonitorToggleButton)

        composeRule.onNodeWithTag("floating_toggle_turbo_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        assertTrue(currentConfig.showTurboCheckoutButton)

        composeRule.onNodeWithTag("floating_tap_action_open_vip")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        assertEquals(FloatingTapAction.OPEN_VIP, currentConfig.primaryTapAction)

        composeRule.onNodeWithTag("floating_config_reset_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        assertEquals(FloatingOverlayConfig(), currentConfig)
    }
}
