package com.example

import android.content.Context
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.MonitorRepository
import com.example.data.local.AppDatabase
import com.example.data.local.MonitorSnapshotEntity
import com.example.data.local.SettingsDataStore
import com.example.data.web.CounterFetcher
import com.example.model.ChangeDirection
import com.example.model.CounterProfile
import com.example.model.CounterReading
import com.example.model.CounterStats
import com.example.model.FetchCounterResult
import com.example.model.FloatingOverlayConfig
import com.example.model.FloatingTapAction
import com.example.model.MonitorPreferences
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.notifications.NotificationHelper
import com.example.ui.components.ChartZoomControlBar
import com.example.ui.components.ChartZoomViewport
import com.example.ui.components.OnboardingDialog
import com.example.ui.components.TelemetrySparklineCard
import com.example.ui.components.computeNiceAxisBounds
import com.example.ui.components.computeVisibleSeriesSlice
import com.example.ui.components.formatAdaptiveAxisTime
import com.example.ui.components.formatElapsedDurationArabic
import com.example.ui.components.formatSignedPercentChange
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.settings.FloatingOverlayCustomizerCard
import com.example.ui.screens.settings.SettingsMonitoringContent
import com.example.ui.theme.RedCounterTheme
import com.example.ui.vip.ExtractTabScreen
import com.example.ui.vip.VipEmbeddedTopHeader
import com.example.util.IntervalDurationHelper
import com.example.util.IntervalUnit
import com.example.util.LocalBackupHelper
import com.example.vip.VipNumbersUiState
import com.example.vip.VipNumbersViewModel
import com.example.vip.VipSpecPreferences
import com.example.vip.VipSpecPreferencesStore
import com.example.vip.VipTab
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
        assertEquals(5, initial.size)
        val zeroAnchor = initial[0]
        assertEquals(90L, zeroAnchor.currentCount)
        assertFalse(repo.deleteSnapshotById(zeroAnchor.id))
        val s1 = initial[1]
        assertNull(s1.previousCount)
        assertEquals(0L, s1.delta)
        assertEquals(ChangeDirection.BASELINE, s1.direction)
        // Chart series projects the first valid reading as +10 above the permanent baseline anchor
        val chartInitial = repo.chartSeriesFlow.first()
        assertEquals(90L, chartInitial[0].currentCount)
        assertEquals(90L, chartInitial[1].previousCount)
        assertEquals(10L, chartInitial[1].delta)
        assertEquals(ChangeDirection.INCREASED, chartInitial[1].direction)
        val s2 = initial[2]
        val s3 = initial[3]
        val s4Err = initial[4]

        // 1. Delete middle snapshot (s2 = 120) -> s3 should now link directly to s1 (100 -> 135, delta=+35)
        assertTrue(repo.deleteSnapshotById(s2.id))
        val afterMidDelete = repo.snapshotsFlow.first().sortedWith(compareBy({ it.timestampMs }, { it.id }))
        assertEquals(4, afterMidDelete.size)
        val updatedS3 = afterMidDelete.first { it.id == s3.id }
        assertEquals(100L, updatedS3.previousCount)
        assertEquals(35L, updatedS3.delta)
        assertEquals(ChangeDirection.INCREASED, updatedS3.direction)

        // 2. Latest snapshot (s4Err) is protected and cannot be deleted
        assertFalse(repo.deleteSnapshotById(s4Err.id))
        assertTrue(repo.snapshotsFlow.first().any { it.id == s4Err.id })

        // 3. Delete earlier valid snapshot (s3) -> allowed, s4Err still protected and links to s1 (100)
        assertTrue(repo.deleteSnapshotById(s3.id))
        val afterS3Delete = repo.snapshotsFlow.first().sortedWith(compareBy({ it.timestampMs }, { it.id }))
        assertEquals(3, afterS3Delete.size)
        val prefsAfterS3 = repo.preferencesFlow.first()
        assertEquals(100L, prefsAfterS3.lastKnownCount)
        assertNull(prefsAfterS3.previousCount)
        assertEquals(100L, prefsAfterS3.minObservedCount)
        assertEquals(100L, prefsAfterS3.maxObservedCount)
        assertEquals(0, prefsAfterS3.increaseAlertsCount)

        // 4. Clear history keeps the latest real snapshot (s4Err) and the baseline anchor
        repo.clearHistoryByCounterKey(MonitorTarget.KEY_RED)
        val finalHistory = repo.snapshotsFlow.first().filterNot { it.currentCount == 0L }
        assertEquals(listOf(s4Err.id), finalHistory.map { it.id })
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

        val sampleCounter = CounterProfile(
            key = MonitorTarget.KEY_RED,
            preset = MonitorPreset.VODAFONE_RED,
            title = "فودافون ريد",
            shortTitle = "ريد",
            url = MonitorTarget.RED_URL,
            cssSelector = "",
            stats = CounterStats(
                lastKnownCount = 240L,
                lastCheckTimestampMs = 1_700_000_000_000L,
            ),
        )
        val notif = notifHelper.buildCounterStatusNotification(
            counter = sampleCounter,
            globalIntervalSeconds = 10,
            isPausedNoInternet = true,
        )
        @Suppress("DEPRECATION")
        val remoteView = notif.contentView ?: error("Expected custom RemoteViews on counter status notification")
        val appliedView = remoteView.apply(context, FrameLayout(context))
        val countText = appliedView.findViewById<TextView>(R.id.notif_count_text).text?.toString().orEmpty()
        val intervalText = appliedView.findViewById<TextView>(R.id.notif_interval_text).text?.toString().orEmpty()
        val subtitleText = appliedView.findViewById<TextView>(R.id.notif_subtitle_text).text?.toString().orEmpty()
        assertEquals("240", countText)
        assertTrue("Expected paused label, got: $intervalText", intervalText.contains("متوقف مؤقتاً"))
        assertTrue("Expected offline subtitle, got: $subtitleText", subtitleText.contains("بانتظار الإنترنت"))

        repo.setPausedNoInternet(false)
        assertFalse(repo.runtimeState.value.isPausedNoInternet)

        repo.setPausedNoInternet(true)
        repo.setServiceRunning(false)
        assertFalse(repo.runtimeState.value.isPausedNoInternet)
        db.close()
    }

    @Test
    fun `DropHeatmapCalculator excludes small jumps 1 to 9 and counts deltas 10 or more`() {
        val now = 1_700_000_000_000L
        val snapshots = listOf(1L, 2L, 3L, 4L, 5L, 9L).mapIndexed { idx, delta ->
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
            currentCount = 160L,
            delta = 10L,
            direction = ChangeDirection.INCREASED,
            rawCounterText = "160",
            extractionSource = "JS",
        )
        val includedSummary = com.example.ui.components.DropHeatmapCalculator.compute(snapshots + bulkSnap)
        assertEquals(1, includedSummary.totalJumps)
        assertEquals(10L, includedSummary.totalAdded)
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
    fun `settings monitoring section lets user select counters and open counter config`() {
        var selectedCounterKey: String? = null
        var updatedCounterKey: String? = null
        var updatedConfig: com.example.model.CounterConfig? = null
        val sampleCounters = listOf(
            CounterProfile(
                key = MonitorTarget.KEY_RED,
                preset = MonitorPreset.VODAFONE_RED,
                title = "فودافون ريد",
                shortTitle = "ريد",
                url = MonitorTarget.RED_URL,
                cssSelector = "",
                config = com.example.model.CounterConfig(accentColorArgb = 0xFF00AAFFL),
            ),
            CounterProfile(
                key = MonitorTarget.KEY_FLEX,
                preset = MonitorPreset.VODAFONE_FLEX,
                title = "فودافون فليكس",
                shortTitle = "فليكس",
                url = MonitorTarget.FLEX_URL,
                cssSelector = "",
                config = com.example.model.CounterConfig(accentColorArgb = 0xFF00FF00L),
            ),
        )
        assertEquals(
            com.example.model.CounterAccentPalette.CRIMSON_ARGB,
            sampleCounters[0].effectiveAccentColorArgb,
        )
        assertEquals(
            com.example.model.CounterAccentPalette.PURPLE_ARGB,
            sampleCounters[1].effectiveAccentColorArgb,
        )

        composeRule.setContent {
            RedCounterTheme {
                Column {
                    SettingsMonitoringContent(
                        prefs = MonitorPreferences(
                            activeCounterKey = MonitorTarget.KEY_FLEX,
                            intervalSeconds = 60,
                        ),
                        counters = sampleCounters,
                        formatInterval = IntervalDurationHelper::formatArabic,
                        onSelectCounter = { selectedCounterKey = it },
                        onUpdateCounterConfig = { key, config ->
                            updatedCounterKey = key
                            updatedConfig = config
                        },
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("الرئيسي • نشط").assertDoesNotExist()
        composeRule.onNodeWithText("ثانوي").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("العداد الرئيسي والنشط دائماً").assertDoesNotExist()
        composeRule.onNodeWithTag("counter_config_button_${MonitorTarget.KEY_RED}").assertDoesNotExist()
        composeRule.onNodeWithTag("counter_config_button_${MonitorTarget.KEY_FLEX}").assertDoesNotExist()

        composeRule.onNodeWithTag("preset_flex_option").performClick()
        composeRule.waitForIdle()
        assertEquals(null, selectedCounterKey)

        composeRule.onNodeWithTag("preset_red_option").performClick()
        composeRule.onNodeWithTag("counter_interval_${MonitorTarget.KEY_FLEX}_900").assertDoesNotExist()
        composeRule.onNodeWithTag("counter_interval_${MonitorTarget.KEY_FLEX}_21600").performClick()
        composeRule.waitForIdle()

        assertEquals(null, selectedCounterKey)
        assertEquals(MonitorTarget.KEY_FLEX, updatedCounterKey)
        assertEquals(21_600, updatedConfig?.intervalSecondsOverride)
        assertEquals(0, updatedConfig?.alertCooldownSeconds)
        assertEquals(null, updatedConfig?.accentColorArgb)
    }

    @Test
    fun `detailed onboarding tour navigates all 5 steps supports back and dots and finishes cleanly`() {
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
            .assertTextEquals(context.getString(R.string.onboarding_step_badge, 1, 5))
        composeRule.onNodeWithText(context.getString(R.string.onboarding_step1_title))
            .assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.onboarding_step1_p1_title))
            .assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_previous_button").assertDoesNotExist()

        // Advance to Step 2
        composeRule.onNodeWithTag("onboarding_next_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_step_counter")
            .assertTextEquals(context.getString(R.string.onboarding_step_badge, 2, 5))
        composeRule.onNodeWithText(context.getString(R.string.onboarding_step2_title))
            .assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding_previous_button").assertIsDisplayed()

        // Jump via step dot to Step 4, then go back to Step 3
        composeRule.onNodeWithTag("onboarding_step_dot_3").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_step_counter")
            .assertTextEquals(context.getString(R.string.onboarding_step_badge, 4, 5))
        composeRule.onNodeWithTag("onboarding_previous_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_step_counter")
            .assertTextEquals(context.getString(R.string.onboarding_step_badge, 3, 5))

        // Jump to final Step 5 and complete tour
        composeRule.onNodeWithTag("onboarding_step_dot_4").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_step_counter")
            .assertTextEquals(context.getString(R.string.onboarding_step_badge, 5, 5))
        composeRule.onNodeWithText(context.getString(R.string.onboarding_step5_title))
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
    fun `FloatingOverlayConfig always resolves to fixed Red minimal config in DataStore and backup`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = SettingsDataStore(context)

        val customConfig = FloatingOverlayConfig(
            pinnedCounterKey = MonitorTarget.KEY_FLEX,
            showStatusDot = false,
            showCounterName = true,
            showCountValue = true,
            showDeltaChip = false,
            showVipButton = true,
            showRefreshButton = true,
            showMonitorToggleButton = true,
            showCloseButton = false,
            primaryTapAction = FloatingTapAction.OPEN_VIP,
            longPressAction = FloatingTapAction.OPEN_LIVE_PAGE,
        )
        settings.setFloatingOverlayConfig(customConfig)

        val expectedFixed = FloatingOverlayConfig.FIXED
        val loaded = settings.toMonitorPreferences(settings.rawDataFlow.first())
        assertEquals(expectedFixed, loaded.floatingOverlayConfig)
        assertEquals(MonitorTarget.KEY_RED, loaded.floatingOverlayConfig.pinnedCounterKey)
        assertTrue(loaded.floatingOverlayConfig.showStatusDot)
        assertFalse(loaded.floatingOverlayConfig.showCounterName)
        assertTrue(loaded.floatingOverlayConfig.showCountValue)
        assertFalse(loaded.floatingOverlayConfig.showDeltaChip)
        assertFalse(loaded.floatingOverlayConfig.showVipButton)
        assertFalse(loaded.floatingOverlayConfig.showRefreshButton)
        assertFalse(loaded.floatingOverlayConfig.showMonitorToggleButton)
        assertTrue(loaded.floatingOverlayConfig.showCloseButton)
        assertEquals(FloatingTapAction.CHECK_NOW, loaded.floatingOverlayConfig.primaryTapAction)
        assertEquals(FloatingTapAction.OPEN_APP, loaded.floatingOverlayConfig.longPressAction)

        val json = LocalBackupHelper.serialize(prefs = loaded)
        val parsed = LocalBackupHelper.parse(json)
        assertEquals(expectedFixed, parsed?.floatingOverlayConfig)
    }

    @Test
    fun `FloatingOverlayCustomizerCard shows fixed Red preview and removes customization controls`() {
        val sampleCounters = listOf(
            CounterProfile(
                key = MonitorTarget.KEY_RED,
                preset = MonitorPreset.VODAFONE_RED,
                title = "فودافون ريد",
                shortTitle = "ريد",
                url = MonitorTarget.RED_URL,
                cssSelector = "",
                stats = CounterStats(lastKnownCount = 1337L),
            ),
            CounterProfile(
                key = MonitorTarget.KEY_FLEX,
                preset = MonitorPreset.VODAFONE_FLEX,
                title = "فودافون فليكس",
                shortTitle = "فليكس",
                url = MonitorTarget.FLEX_URL,
                cssSelector = "",
                stats = CounterStats(lastKnownCount = 999L),
            ),
        )

        composeRule.setContent {
            RedCounterTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    FloatingOverlayCustomizerCard(
                        config = FloatingOverlayConfig.FIXED,
                        counters = sampleCounters,
                        activeCounterKey = MonitorTarget.KEY_FLEX,
                        activeCounterName = "فليكس",
                        onConfigChange = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("floating_overlay_live_preview").assertExists()
        composeRule.onNodeWithTag("floating_config_reset_button").assertDoesNotExist()
        composeRule.onNodeWithTag("floating_counter_follow_active").assertDoesNotExist()
        composeRule.onNodeWithTag("floating_counter_option_${MonitorTarget.KEY_FLEX}").assertDoesNotExist()
        composeRule.onNodeWithTag("floating_toggle_counter_name").assertDoesNotExist()
        composeRule.onNodeWithTag("floating_toggle_delta_chip").assertDoesNotExist()
        composeRule.onNodeWithTag("floating_toggle_vip_button").assertDoesNotExist()
        composeRule.onNodeWithTag("floating_toggle_refresh_button").assertDoesNotExist()
        composeRule.onNodeWithTag("floating_toggle_monitor_button").assertDoesNotExist()
        composeRule.onNodeWithTag("floating_toggle_close_button").assertDoesNotExist()
        composeRule.onNodeWithTag("floating_tap_action_open_vip").assertDoesNotExist()
        composeRule.onNodeWithTag("floating_long_press_action_toggle_monitoring").assertDoesNotExist()
        composeRule.onNodeWithText("محتوى زر العداد العائم").assertDoesNotExist()
        composeRule.onNodeWithText("العداد المعروض").assertDoesNotExist()
        composeRule.onNodeWithText("فودافون ريد").assertDoesNotExist()
        composeRule.onNodeWithText("المعلومات المعروضة").assertDoesNotExist()
        composeRule.onNodeWithText("نقطة الحالة ورقم العداد").assertDoesNotExist()
        composeRule.onNodeWithText("فحص فوري").assertExists()
        composeRule.onNodeWithText("فتح التطبيق").assertExists()
        composeRule.onNodeWithText("الزر داخل العداد").assertDoesNotExist()
        composeRule.onNodeWithText("زر الإغلاق فقط").assertDoesNotExist()
    }

    @Test
    fun `SettingsScreen hides floating preview card and shows it for 3 seconds on enable`() {
        val sampleCounters = listOf(
            CounterProfile(
                key = MonitorTarget.KEY_RED,
                preset = MonitorPreset.VODAFONE_RED,
                title = "فودافون ريد",
                shortTitle = "ريد",
                url = MonitorTarget.RED_URL,
                cssSelector = "",
                stats = CounterStats(lastKnownCount = 921L),
            ),
        )
        var enabledState = false
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            RedCounterTheme {
                SettingsScreen(
                    prefs = MonitorPreferences(floatingOverlayEnabled = enabledState),
                    counters = sampleCounters,
                    isIgnoringBatteryOptimizations = true,
                    isBackgroundDataUnrestricted = true,
                    hasOverlayPermission = true,
                    formatInterval = { "$it ث" },
                    onFlashDropAlertChange = {},
                    onAutoVipSnapshotChange = {},
                    onPersistentNotificationChange = {},
                    onQuietHoursEnabledChange = {},
                    onQuietStartMinutesChange = {},
                    onQuietEndMinutesChange = {},
                    onMorningSummaryEnabledChange = {},
                    onTestMorningSummary = {},
                    onVibrationChange = {},
                    onSelectAlertTone = { _, _ -> },
                    onThemeModeChange = {},
                    onThemePaletteChange = {},
                    onRequestIgnoreBatteryOptimizations = {},
                    onRequestUnrestrictedData = {},
                    onFloatingOverlayChange = { enabledState = it },
                    onRequestOverlayPermission = {},
                    onTestAlert = {},
                    onSelectCounter = {},
                    onUpdateCounterConfig = { _, _ -> },
                    onReplayOnboarding = {},
                    onExportLocalBackup = {},
                    onImportLocalBackup = {},
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(100L)
        composeRule.onNodeWithTag("floating_overlay_hint_notice").assertDoesNotExist()
        composeRule.onNodeWithTag("floating_overlay_customizer_card").assertDoesNotExist()

        composeRule.onNodeWithTag("switch_floating_overlay").performClick()
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.onNodeWithTag("floating_overlay_hint_notice").assertExists()
        composeRule.onNodeWithTag("floating_overlay_customizer_card").assertExists()
        composeRule.onNodeWithText("الضغط على جسم العداد").assertExists()
        composeRule.onNodeWithText("فحص فوري").assertExists()
        composeRule.onNodeWithText("الضغط مطولاً").assertExists()
        composeRule.onNodeWithText("فتح التطبيق").assertExists()

        composeRule.mainClock.advanceTimeBy(3_500L)
        composeRule.onNodeWithTag("floating_overlay_hint_notice").assertDoesNotExist()
        composeRule.onNodeWithTag("floating_overlay_customizer_card").assertDoesNotExist()
    }

    @Test
    fun `deleteSmallIncreasesByCounterKey deletes only 1 to 9 increases and preserves sudden jumps`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val settings = SettingsDataStore(context)
        settings.resetStats(MonitorPreset.VODAFONE_RED)

        // Sequence: 100 (baseline) -> 101 (+1, small) -> 111 (+10, sudden boundary) -> 106 (-5, decrease) -> 115 (+9, small) -> 140 (+25, sudden)
        val readings = ArrayDeque(
            listOf(
                FetchCounterResult.Success(CounterReading(100L, "100", "DOM", "#c", "https://example.com")),
                FetchCounterResult.Success(CounterReading(101L, "101", "DOM", "#c", "https://example.com")),
                FetchCounterResult.Success(CounterReading(111L, "111", "DOM", "#c", "https://example.com")),
                FetchCounterResult.Success(CounterReading(106L, "106", "DOM", "#c", "https://example.com")),
                FetchCounterResult.Success(CounterReading(115L, "115", "DOM", "#c", "https://example.com")),
                FetchCounterResult.Success(CounterReading(140L, "140", "DOM", "#c", "https://example.com")),
            )
        )
        val repo = MonitorRepository(
            snapshotDao = db.monitorSnapshotDao(),
            settingsStore = settings,
            counterFetcher = object : CounterFetcher {
                override suspend fun fetchCounter(url: String, customSelector: String): FetchCounterResult =
                    readings.removeFirst()
            },
            notificationHelper = NotificationHelper(context),
        )

        repeat(6) { repo.performCounterCheck() }

        val deletedCount = repo.deleteSmallIncreasesByCounterKey(MonitorTarget.KEY_RED)
        assertEquals(2, deletedCount)

        val remaining = repo.snapshotsFlow.first().sortedWith(compareBy({ it.timestampMs }, { it.id }))
        assertEquals(listOf(90L, 100L, 111L, 106L, 140L), remaining.map { it.currentCount })
        // History keeps the first real reading as BASELINE (synthetic +10 is chart-only)
        assertNull(remaining[1].previousCount)
        assertEquals(0L, remaining[1].delta)
        assertEquals(ChangeDirection.BASELINE, remaining[1].direction)
        // Chart series projects the first real reading as +10 from the baseline anchor
        val chartRemaining = repo.chartSeriesFlow.first()
        assertEquals(90L, chartRemaining[1].previousCount)
        assertEquals(10L, chartRemaining[1].delta)
        assertEquals(ChangeDirection.INCREASED, chartRemaining[1].direction)
        // Sudden jump boundary 100 -> 111 (+11) is preserved
        assertEquals(11L, remaining[2].delta)
        assertEquals(ChangeDirection.INCREASED, remaining[2].direction)
        // Subsequent decrease 111 -> 106 (-5) is preserved
        assertEquals(-5L, remaining[3].delta)
        assertEquals(ChangeDirection.DECREASED, remaining[3].direction)
        // Large sudden jump 106 -> 140 (+34) is preserved
        assertEquals(34L, remaining[4].delta)
        assertEquals(ChangeDirection.INCREASED, remaining[4].direction)

        db.close()
    }

    @Test
    fun `computeActiveCounterMetrics counts decreases only since last sudden increase`() {
        val baseTime = 1_700_000_000_000L
        fun snap(id: Long, prev: Long?, count: Long?, delta: Long, dir: ChangeDirection) =
            com.example.data.local.MonitorSnapshotEntity(
                id = id,
                monitorPreset = MonitorPreset.VODAFONE_RED,
                counterKey = MonitorTarget.KEY_RED,
                timestampMs = baseTime + id * 1000L,
                previousCount = prev,
                currentCount = count,
                delta = delta,
                direction = dir,
                rawCounterText = count?.toString().orEmpty(),
                extractionSource = "JS",
            )

        val snapshots = listOf(
            snap(1L, null, 100L, 0L, ChangeDirection.BASELINE),
            snap(2L, 100L, 90L, -10L, ChangeDirection.DECREASED), // before sudden jump -> ignored
            snap(3L, 90L, 120L, 30L, ChangeDirection.INCREASED),  // last sudden jump (>= 10)
            snap(4L, 120L, 117L, -3L, ChangeDirection.DECREASED), // -3
            snap(5L, 117L, 117L, 0L, ChangeDirection.UNCHANGED),
            snap(6L, 117L, 121L, 4L, ChangeDirection.INCREASED),  // small increase (+4)
            snap(7L, 121L, 115L, -6L, ChangeDirection.DECREASED), // -6
            snap(8L, 115L, null, 0L, ChangeDirection.ERROR),
        )

        val metrics = MonitorRepository.computeActiveCounterMetrics(
            snapshotsAsc = snapshots,
            suddenThreshold = 10L,
        )
        assertEquals(9L, metrics.decreasedSinceLastSuddenIncrease)
        assertEquals(1, metrics.unchangedCount)
        assertEquals(0, metrics.errorCount) // latest reading (id=8, ERROR) is protected from cleanup
        assertEquals(1, metrics.smallIncreasesCount)
    }

    @Test
    fun `SettingsScreen renders flattened stacked sections with stacked battery buttons and renamed backup actions`() {
        var overlayPermissionRequests = 0
        var appSettingsOpens = 0
        var unusedAppRestrictionsRequests = 0
        val sampleCounters = listOf(
            CounterProfile(
                key = MonitorTarget.KEY_RED,
                preset = MonitorPreset.VODAFONE_RED,
                title = "فودافون ريد",
                shortTitle = "ريد",
                url = MonitorTarget.RED_URL,
                cssSelector = "",
            ),
            CounterProfile(
                key = MonitorTarget.KEY_FLEX,
                preset = MonitorPreset.VODAFONE_FLEX,
                title = "فودافون فليكس",
                shortTitle = "فليكس",
                url = MonitorTarget.FLEX_URL,
                cssSelector = "",
            ),
        )
        composeRule.setContent {
            RedCounterTheme {
                SettingsScreen(
                    prefs = MonitorPreferences(),
                    counters = sampleCounters,
                    isIgnoringBatteryOptimizations = true,
                    isBackgroundDataUnrestricted = true,
                    hasOverlayPermission = false,
                    formatInterval = { "${it}ث" },
                    onFlashDropAlertChange = {},
                    onAutoVipSnapshotChange = {},
                    onPersistentNotificationChange = {},
                    onQuietHoursEnabledChange = {},
                    onQuietStartMinutesChange = {},
                    onQuietEndMinutesChange = {},
                    onMorningSummaryEnabledChange = {},
                    onTestMorningSummary = {},
                    onVibrationChange = {},
                    onSelectAlertTone = { _, _ -> },
                    onThemeModeChange = {},
                    onThemePaletteChange = {},
                    onRequestIgnoreBatteryOptimizations = {},
                    onRequestUnrestrictedData = {},
                    onOpenAppSettings = { appSettingsOpens++ },
                    isUnusedAppRestrictionsDisabled = true,
                    isUnusedAppRestrictionsSupported = true,
                    onRequestDisableUnusedAppRestrictions = { unusedAppRestrictionsRequests++ },
                    onFloatingOverlayChange = {},
                    onFloatingOverlayConfigChange = {},
                    onRequestOverlayPermission = { overlayPermissionRequests++ },
                    onTestAlert = {},
                    onSelectCounter = {},
                    onUpdateCounterConfig = { _, _ -> },
                    onReplayOnboarding = {},
                    onExportLocalBackup = {},
                    onImportLocalBackup = {},
                    onImportAllBackupsInFolder = {},
                    isBackupFolderLinked = true,
                    onChangeBackupFolder = {},
                )
            }
        }
        composeRule.waitForIdle()

        // No collapsible accordion headers should remain.
        composeRule.onNodeWithTag("settings_section_monitoring_header").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_section_alerts_header").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_section_floating_header").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_section_system_header").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_section_battery_backup_header").assertDoesNotExist()

        // Per-counter interval chips: Red excludes 6h; Flex keeps only 1h and 6h.
        composeRule.onNodeWithTag("counter_interval_${MonitorTarget.KEY_RED}_60").assertExists()
        composeRule.onNodeWithTag("counter_interval_${MonitorTarget.KEY_RED}_180").assertExists()
        composeRule.onNodeWithTag("counter_interval_${MonitorTarget.KEY_RED}_300").assertExists()
        composeRule.onNodeWithTag("counter_interval_${MonitorTarget.KEY_RED}_900").assertExists()
        composeRule.onNodeWithTag("counter_interval_${MonitorTarget.KEY_RED}_3600").assertExists()
        composeRule.onNodeWithTag("counter_interval_${MonitorTarget.KEY_RED}_21600").assertDoesNotExist()
        composeRule.onNodeWithTag("counter_interval_${MonitorTarget.KEY_RED}_86400").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("counter_interval_${MonitorTarget.KEY_FLEX}_3600"))
        composeRule.onNodeWithTag("counter_interval_${MonitorTarget.KEY_FLEX}_60").assertDoesNotExist()
        composeRule.onNodeWithTag("counter_interval_${MonitorTarget.KEY_FLEX}_180").assertDoesNotExist()
        composeRule.onNodeWithTag("counter_interval_${MonitorTarget.KEY_FLEX}_300").assertDoesNotExist()
        composeRule.onNodeWithTag("counter_interval_${MonitorTarget.KEY_FLEX}_900").assertDoesNotExist()
        composeRule.onNodeWithTag("counter_interval_${MonitorTarget.KEY_FLEX}_3600").assertExists()
        composeRule.onNodeWithTag("counter_interval_${MonitorTarget.KEY_FLEX}_21600").assertExists()
        composeRule.onNodeWithTag("counter_interval_${MonitorTarget.KEY_FLEX}_86400").assertExists()

        fun unclippedRange(tag: String): Pair<Float, Float> {
            val node = composeRule.onNodeWithTag(tag).fetchSemanticsNode()
            val top = node.positionInRoot.y
            return top to (top + node.size.height)
        }

        // Persistent notification and floating counter toggles now live inside the Vodafone Red card at the top,
        // with floating counter placed at the very bottom below persistent notification.
        val (redTop, redBottom) = unclippedRange("preset_red_option")
        val (persistentTop, persistentBottom) = unclippedRange("switch_persistent_notification")
        val (floatingSwitchTop, floatingSwitchBottom) = unclippedRange("switch_floating_overlay")
        assertTrue(
            "Expected switch_persistent_notification ($persistentTop..$persistentBottom) inside preset_red_option ($redTop..$redBottom)",
            persistentTop >= redTop && persistentBottom <= redBottom,
        )
        assertTrue(
            "Expected switch_floating_overlay ($floatingSwitchTop..$floatingSwitchBottom) inside preset_red_option ($redTop..$redBottom)",
            floatingSwitchTop >= redTop && floatingSwitchBottom <= redBottom,
        )
        assertTrue(
            "Expected switch_floating_overlay.top ($floatingSwitchTop) >= switch_persistent_notification.bottom ($persistentBottom)",
            floatingSwitchTop >= persistentBottom,
        )
        composeRule.onNodeWithTag("switch_floating_overlay").performClick()
        composeRule.waitForIdle()
        assertEquals(1, overlayPermissionRequests)

        // Reordered items between Flex and Floating Counter:
        // auto VIP -> quiet hours -> thin divider -> flash drop -> vibration -> tone -> test alert.
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("switch_auto_vip_snapshot"))
        composeRule.onNodeWithTag("switch_quiet_hours").assertExists()
        composeRule.onNodeWithText("وضع النوم الصامت").assertDoesNotExist()

        val orderedTags = listOf(
            "switch_auto_vip_snapshot",
            "switch_quiet_hours",
            "alerts_group_divider",
            "switch_flash_drop",
            "switch_vibration",
            "pick_audio_file_button",
            "test_alert_button",
        )
        orderedTags.zipWithNext { upperTag, lowerTag ->
            val (_, upperBottom) = unclippedRange(upperTag)
            val (lowerTop, _) = unclippedRange(lowerTag)
            assertTrue(
                "Expected $lowerTag.top ($lowerTop) >= $upperTag.bottom ($upperBottom)",
                lowerTop >= upperBottom,
            )
        }

        // Appearance controls sit above Floating Counter; removed palette studio & tip are absent.
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("theme_light_chip"))
        composeRule.onNodeWithTag("theme_light_chip").assertExists()
        composeRule.onNodeWithText("أسود").assertExists()
        composeRule.onNodeWithText("OLED أسود").assertDoesNotExist()
        composeRule.onNodeWithText("المظهر والواجهة").assertDoesNotExist()
        composeRule.onNodeWithText("الثيم، الألوان، وجولة التعريف").assertDoesNotExist()
        composeRule.onNodeWithText("استوديو الألوان الفاخرة").assertDoesNotExist()
        composeRule.onNodeWithTag("theme_palette_GEMINI_SAPPHIRE").assertDoesNotExist()
        composeRule.onNodeWithTag("theme_palette_ROYAL_GOLD").assertDoesNotExist()
        composeRule.onNodeWithTag("theme_palette_CARBON_DARK").assertDoesNotExist()
        composeRule.onNodeWithTag("theme_palette_CRYSTAL_DAY").assertDoesNotExist()
        composeRule.onNodeWithText("أضف زر «مراقب الأرقام» لشريط الإشعارات السريع.").assertDoesNotExist()

        // Floating preview card is removed from Settings and only shown as a 3s notice on enable.
        composeRule.onNodeWithTag("settings_section_floating").assertDoesNotExist()
        composeRule.onNodeWithTag("floating_overlay_customizer_card").assertDoesNotExist()
        composeRule.onNodeWithTag("grant_overlay_permission_button").assertDoesNotExist()
        composeRule.onNodeWithText("إذا ظهرت القائمة العامة، اختر «عداد الأرقام» ثم فعّل «السماح بظهور التطبيق فوق التطبيقات الأخرى».")
            .assertDoesNotExist()

        // Battery & Data buttons are stacked on separate rows; backup buttons renamed & batch import removed.
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("settings_battery_button"))
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("settings_data_unrestricted_button"))
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("settings_unused_app_restrictions_button"))
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("settings_open_app_settings_button"))
        val batteryBounds = composeRule.onNodeWithTag("settings_battery_button").fetchSemanticsNode().boundsInRoot
        val dataBounds = composeRule.onNodeWithTag("settings_data_unrestricted_button").fetchSemanticsNode().boundsInRoot
        val unusedRestrictionsBounds = composeRule.onNodeWithTag("settings_unused_app_restrictions_button").fetchSemanticsNode().boundsInRoot
        val appSettingsBounds = composeRule.onNodeWithTag("settings_open_app_settings_button").fetchSemanticsNode().boundsInRoot
        assertTrue(dataBounds.top >= batteryBounds.bottom)
        assertTrue(unusedRestrictionsBounds.top >= dataBounds.bottom)
        assertTrue(appSettingsBounds.top >= unusedRestrictionsBounds.bottom)
        composeRule.onNodeWithText("فتح إعدادات التطبيق").assertExists()
        composeRule.onNodeWithText("منع إيقاف النشاط ✓").assertExists()
        composeRule.onNodeWithTag("settings_open_app_settings_button").performClick()
        composeRule.onNodeWithTag("settings_unused_app_restrictions_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, appSettingsOpens)
        assertEquals(1, unusedAppRestrictionsRequests)

        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        com.example.util.SystemSettingsHelper.openAppDetailsSettings(ctx)
        val launched = org.robolectric.Shadows.shadowOf(ctx).nextStartedActivity
        assertEquals(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, launched.action)
        assertEquals("package:${ctx.packageName}", launched.dataString)

        val openedUnused = com.example.util.SystemSettingsHelper.openUnusedAppRestrictionsSettings(ctx)
        assertTrue(openedUnused)
        val launchedUnused = org.robolectric.Shadows.shadowOf(ctx).nextStartedActivity
        assertTrue(
            launchedUnused.action == android.content.Intent.ACTION_AUTO_REVOKE_PERMISSIONS ||
                launchedUnused.action == android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS ||
                launchedUnused.action == android.provider.Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS,
        )
        if (launchedUnused.action != android.provider.Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS) {
            assertEquals("package:${ctx.packageName}", launchedUnused.dataString)
        }

        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("export_local_backup_button"))
        composeRule.onNodeWithText("بيانات غير مقيدة").assertExists()
        composeRule.onNodeWithText("بيانات غير مقيدة ✓").assertDoesNotExist()
        composeRule.onNodeWithText("النسخ الاحتياطي الشامل").assertExists()
        composeRule.onNodeWithText("النسخ الاحتياطي الشامل (JSON)").assertDoesNotExist()
        composeRule.onNodeWithTag("export_local_backup_button").assertExists()
        composeRule.onNodeWithTag("import_local_backup_button").assertExists()
        composeRule.onNodeWithTag("import_multiple_backups_button").assertDoesNotExist()
        composeRule.onNodeWithText("يشمل تصدير واستيراد كل القراءات وسجلات التاريخ، أرقام الخزنة وجولات VIP، وكافة الإعدادات للاستكمال فوراً بعد إعادة التثبيت.")
            .assertDoesNotExist()
        composeRule.onNodeWithText("تصدير").assertExists()
        composeRule.onNodeWithText("تصدير الكل").assertDoesNotExist()
        composeRule.onNodeWithText("استيراد").assertExists()
        composeRule.onNodeWithText("استيراد عدة نسخ").assertDoesNotExist()
        composeRule.onNodeWithText("استيراد نسخة").assertDoesNotExist()
        composeRule.onNodeWithText("استيراد عدة نسخ دفعة واحدة").assertDoesNotExist()
        composeRule.onNodeWithTag("change_backup_folder_button").assertDoesNotExist()
        composeRule.onNodeWithText("فتح مجلد النسخ الاحتياطية").assertDoesNotExist()

        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("import_all_folder_backups_button"))
        composeRule.onNodeWithTag("import_all_folder_backups_button").assertExists()
        composeRule.onNodeWithText("استيراد كل النسخ في المجلد").assertExists()

        // Replay onboarding button sits at the very bottom below backup actions.
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("replay_onboarding_button"))
        val exportBounds = composeRule.onNodeWithTag("export_local_backup_button").fetchSemanticsNode().boundsInRoot
        val importAllBounds = composeRule.onNodeWithTag("import_all_folder_backups_button").fetchSemanticsNode().boundsInRoot
        val replayBounds = composeRule.onNodeWithTag("replay_onboarding_button").fetchSemanticsNode().boundsInRoot
        assertTrue(importAllBounds.top >= exportBounds.bottom)
        assertTrue(replayBounds.top >= importAllBounds.bottom)
    }

    @Test
    fun `VIP light extraction is always enabled and toggle, book icon, and registry badge are removed`() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val store = VipSpecPreferencesStore(context)
        store.saveLiteExtractionMode(false)
        assertTrue(store.readOnce().liteExtractionMode)
        store.replaceAll(VipSpecPreferences(liteExtractionMode = false))
        assertTrue(store.readOnce().liteExtractionMode)

        val vipVm = VipNumbersViewModel(context)
        assertTrue(vipVm.uiState.value.liteExtractionMode)
        vipVm.setLiteExtractionMode(false)
        assertTrue(vipVm.uiState.value.liteExtractionMode)

        composeRule.setContent {
            RedCounterTheme {
                Column {
                    VipEmbeddedTopHeader(
                        activeTab = VipTab.EXTRACT,
                        vaultBadge = 0,
                        onSelectTab = {},
                    )
                    ExtractTabScreen(
                        uiState = VipNumbersUiState(liteExtractionMode = true),
                        viewModel = vipVm,
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("vip_spec_reference_button").assertDoesNotExist()
        composeRule.onNodeWithTag("vip_lite_mode_chip").assertDoesNotExist()
        composeRule.onNodeWithText("تفعيل السحب الخفيف").assertDoesNotExist()
        composeRule.onNodeWithTag("vip_reload_and_extract_button").assertIsDisplayed()
        composeRule.onNodeWithText("إعادة الفرز").assertIsDisplayed()
        composeRule.onNodeWithText("تحديث وإعادة الفرز").assertDoesNotExist()
        composeRule.onNodeWithText("الإحصاءات").assertIsDisplayed()
        composeRule.onNodeWithTag("vip_tab_REGISTRY").assertExists()
        composeRule.onNodeWithText("35").assertDoesNotExist()
    }

    @Test
    fun `ChartZoomControlBar expands zoom pill to fill space before toggle button`() {
        var viewport by mutableStateOf(ChartZoomViewport())
        composeRule.setContent {
            RedCounterTheme {
                Box(modifier = Modifier.width(360.dp)) {
                    ChartZoomControlBar(
                        viewport = viewport,
                        isExpanded = false,
                        accentColor = Color(0xFF2E7D32),
                        tagPrefix = "telemetry_chart",
                        onZoomIn = {},
                        onZoomOut = {},
                        onResetZoom = {},
                        onPanProgressChange = {},
                        onToggleExpanded = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val pillBounds = composeRule.onNodeWithTag("telemetry_chart_zoom_pill").getUnclippedBoundsInRoot()
        val toggleBounds = composeRule.onNodeWithTag("telemetry_chart_toggle_size").getUnclippedBoundsInRoot()
        // Zoom pill should expand beyond minimal wrap width (~136dp) to fill available space (~250dp+).
        assertTrue(
            "Expected zoom pill width >= 200.dp, got ${pillBounds.width}",
            pillBounds.width >= 200.dp,
        )
        // Gap between zoom pill and toggle button should match 8.dp spacing (tolerance for density rounding).
        val gap = minOf(
            kotlin.math.abs((toggleBounds.left - pillBounds.right).value),
            kotlin.math.abs((pillBounds.left - toggleBounds.right).value),
        )
        assertTrue("Expected ~8dp gap between zoom pill and toggle button, got $gap", gap <= 12f)

        composeRule.onNodeWithTag("telemetry_chart_zoom_out").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_chart_zoom_reset").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_chart_zoom_in").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_chart_toggle_size").assertIsDisplayed()

        // Switch to zoomed state and verify reset text button is hidden while pan slider remains visible.
        composeRule.runOnIdle {
            viewport = ChartZoomViewport(zoomScale = 2.5f, centerFraction = 0.5f)
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("telemetry_chart_zoom_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_chart_zoom_reset_text").assertDoesNotExist()
        composeRule.onNodeWithTag("telemetry_chart_toggle_size").assertIsDisplayed()
        composeRule.onNodeWithTag("telemetry_chart_pan_slider").assertExists()
    }

    @Test
    fun `TelemetrySparklineCard chips display complete centered labels without clipping`() {
        val now = System.currentTimeMillis()
        val snapshots = listOf(
            MonitorSnapshotEntity(
                timestampMs = now - 3_600_000L,
                previousCount = 995L,
                currentCount = 1000L,
                delta = 5L,
                direction = ChangeDirection.INCREASED,
                rawCounterText = "1000",
                extractionSource = "test",
            ),
            MonitorSnapshotEntity(
                timestampMs = now - 1_800_000L,
                previousCount = 1000L,
                currentCount = 1010L,
                delta = 10L,
                direction = ChangeDirection.INCREASED,
                rawCounterText = "1010",
                extractionSource = "test",
            ),
            MonitorSnapshotEntity(
                timestampMs = now - 60_000L,
                previousCount = 1010L,
                currentCount = 1025L,
                delta = 15L,
                direction = ChangeDirection.INCREASED,
                rawCounterText = "1025",
                extractionSource = "test",
            ),
        )

        var hostActivity: android.app.Activity? = null
        composeRule.setContent {
            var ctx = androidx.compose.ui.platform.LocalContext.current
            while (ctx is android.content.ContextWrapper && ctx !is android.app.Activity) {
                ctx = ctx.baseContext
            }
            hostActivity = ctx as? android.app.Activity
            val fullscreenController = androidx.compose.runtime.remember {
                com.example.ui.components.FullscreenChartHostController()
            }
            RedCounterTheme {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.example.ui.components.LocalFullscreenChartHost provides fullscreenController,
                ) {
                    Box(modifier = Modifier.width(360.dp)) {
                        TelemetrySparklineCard(points = snapshots)
                        com.example.ui.components.FullscreenChartOverlaySlot(fullscreenController)
                    }
                }
            }
        }
        composeRule.waitForIdle()

        listOf(
            "chart_window_all",
            "chart_window_last_24h",
            "chart_window_since_last_surge",
            "chart_window_custom",
            "chart_toggle_hide_dots",
            "chart_toggle_day_dividers",
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag).assertIsDisplayed()
        }

        composeRule.onNodeWithTag("chart_style_linear").assertDoesNotExist()
        composeRule.onNodeWithTag("chart_style_smooth").assertDoesNotExist()

        listOf("الكل", "آخر 24 ساعة", "آخر زيادة", "مخصص", "بدون نقاط", "فواصل الأيام").forEach { label ->
            composeRule.onNodeWithText(label).assertIsDisplayed()
        }
        composeRule.onNodeWithText("منذ آخر زيادة").assertDoesNotExist()
        composeRule.onNodeWithText("خط").assertDoesNotExist()
        composeRule.onNodeWithText("منحني").assertDoesNotExist()

        val allBounds = composeRule.onNodeWithTag("chart_window_all").getUnclippedBoundsInRoot()
        val last24Bounds = composeRule.onNodeWithTag("chart_window_last_24h").getUnclippedBoundsInRoot()
        val sinceSurgeBounds = composeRule.onNodeWithTag("chart_window_since_last_surge").getUnclippedBoundsInRoot()
        val customBounds = composeRule.onNodeWithTag("chart_window_custom").getUnclippedBoundsInRoot()
        val hideDotsBounds = composeRule.onNodeWithTag("chart_toggle_hide_dots").getUnclippedBoundsInRoot()
        val dayDividersBounds = composeRule.onNodeWithTag("chart_toggle_day_dividers").getUnclippedBoundsInRoot()

        assertTrue("Expected since_last_surge on row 1 with all/last_24h", sinceSurgeBounds.top == allBounds.top && sinceSurgeBounds.top == last24Bounds.top)
        assertTrue("Expected custom on row 2 below row 1", customBounds.top >= last24Bounds.bottom)
        assertTrue("Expected hide_dots and day_dividers on row 2 with custom", hideDotsBounds.top == customBounds.top && dayDividersBounds.top == customBounds.top)

        assertTrue("Expected last_24h chip width >= 100.dp, got ${last24Bounds.width}", last24Bounds.width >= 100.dp)
        assertTrue("Expected since_last_surge chip width >= 85.dp, got ${sinceSurgeBounds.width}", sinceSurgeBounds.width >= 85.dp)
        assertTrue("Expected custom chip width >= 65.dp, got ${customBounds.width}", customBounds.width >= 65.dp)
        assertTrue("Expected hide_dots chip width >= 85.dp, got ${hideDotsBounds.width}", hideDotsBounds.width >= 85.dp)
        assertTrue("Expected day_dividers chip width >= 90.dp, got ${dayDividersBounds.width}", dayDividersBounds.width >= 90.dp)

        composeRule.onNodeWithTag("chart_toggle_hide_dots").assertIsSelected()
        composeRule.onNodeWithTag("chart_toggle_day_dividers").assertIsSelected()
        composeRule.onNodeWithTag("chart_window_since_last_surge").performClick()
        composeRule.onNodeWithTag("chart_toggle_hide_dots").performClick()
        composeRule.onNodeWithTag("chart_toggle_day_dividers").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("chart_window_since_last_surge").assertIsSelected()
        composeRule.onNodeWithTag("chart_toggle_hide_dots").assertIsNotSelected()
        composeRule.onNodeWithTag("chart_toggle_day_dividers").assertIsNotSelected()

        composeRule.onNodeWithTag("chart_toggle_day_dividers").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chart_toggle_day_dividers").assertIsSelected()

        composeRule.onNodeWithTag("chart_window_last_24h").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chart_window_last_24h").assertIsSelected()

        // Verify fullscreen X-axis has 20 columns and Y-axis has 9 horizontal lines.
        val defaultTicks = com.example.ui.components.computeXTickFractions(
            com.example.ui.components.DEFAULT_X_AXIS_COLUMNS,
        )
        val fullscreenTicks = com.example.ui.components.computeXTickFractions(
            com.example.ui.components.FULLSCREEN_X_AXIS_COLUMNS,
        )
        assertEquals(8, defaultTicks.size)
        assertEquals(20, fullscreenTicks.size)
        assertEquals(0f, fullscreenTicks.first(), 0.0001f)
        assertEquals(1f, fullscreenTicks.last(), 0.0001f)

        val bounds9 = com.example.ui.components.computeNiceAxisBounds(
            minVal = 922L,
            maxVal = 1098L,
            exactTickCount = com.example.ui.components.FULLSCREEN_Y_AXIS_ROWS,
        )
        assertEquals(listOf(900L, 925L, 950L, 975L, 1000L, 1025L, 1050L, 1075L, 1100L), bounds9.ticks)
        val tightBounds9 = com.example.ui.components.computeNiceAxisBounds(
            minVal = 895L,
            maxVal = 1100L,
            exactTickCount = com.example.ui.components.FULLSCREEN_Y_AXIS_ROWS,
        )
        assertEquals(listOf(870L, 900L, 930L, 960L, 990L, 1020L, 1050L, 1080L, 1110L), tightBounds9.ticks)
        val adaptive10 = com.example.ui.components.computeNiceAxisBounds(
            minVal = 895L,
            maxVal = 1100L,
            exactTickCount = com.example.ui.components.FULLSCREEN_Y_AXIS_ROWS,
            maxTickCount = com.example.ui.components.FULLSCREEN_Y_AXIS_MAX_ROWS,
        )
        assertEquals(listOf(875L, 900L, 925L, 950L, 975L, 1000L, 1025L, 1050L, 1075L, 1100L), adaptive10.ticks)
        val adaptive11 = com.example.ui.components.computeNiceAxisBounds(
            minVal = 855L,
            maxVal = 1100L,
            exactTickCount = com.example.ui.components.FULLSCREEN_Y_AXIS_ROWS,
            maxTickCount = com.example.ui.components.FULLSCREEN_Y_AXIS_MAX_ROWS,
        )
        assertEquals(11, adaptive11.ticks.size)
        assertEquals(850L, adaptive11.minTick)
        assertEquals(1100L, adaptive11.maxTick)
        val adaptive15 = com.example.ui.components.computeNiceAxisBounds(
            minVal = 755L,
            maxVal = 1100L,
            exactTickCount = com.example.ui.components.FULLSCREEN_Y_AXIS_ROWS,
            maxTickCount = com.example.ui.components.FULLSCREEN_Y_AXIS_MAX_ROWS,
        )
        assertEquals(15, adaptive15.ticks.size)
        assertEquals(750L, adaptive15.minTick)
        assertEquals(1100L, adaptive15.maxTick)
        assertEquals(
            9,
            com.example.ui.components.computeNiceAxisBounds(1000L, 1000L, exactTickCount = 9).ticks.size,
        )
        assertEquals(
            9,
            com.example.ui.components.computeNiceAxisBounds(1000L, 1025L, exactTickCount = 9).ticks.size,
        )
        val lightLineColors = (0 until 15).map { com.example.ui.components.yAxisHorizontalLineColor(it, isDark = false) }
        val darkLineColors = (0 until 15).map { com.example.ui.components.yAxisHorizontalLineColor(it, isDark = true) }
        assertEquals(15, lightLineColors.toSet().size)
        assertEquals(15, darkLineColors.toSet().size)
        assertTrue(lightLineColors.all { it.alpha >= 0.6f })
        assertTrue(darkLineColors.all { it.alpha >= 0.6f })

        // Verify midnight marker timestamps match local 00:00 boundaries across multiple days.
        val utc = java.util.TimeZone.getTimeZone("UTC")
        val dayStart = java.util.Calendar.getInstance(utc).apply {
            clear()
            set(2026, java.util.Calendar.DECEMBER, 17, 10, 0, 0)
        }.timeInMillis
        val dayEnd = java.util.Calendar.getInstance(utc).apply {
            clear()
            set(2026, java.util.Calendar.DECEMBER, 19, 12, 0, 0)
        }.timeInMillis
        val midnights = com.example.ui.components.computeMidnightTimestampsInRange(dayStart, dayEnd, utc)
        assertEquals(2, midnights.size)
        val expected18 = java.util.Calendar.getInstance(utc).apply {
            clear()
            set(2026, java.util.Calendar.DECEMBER, 18, 0, 0, 0)
        }.timeInMillis
        val expected19 = java.util.Calendar.getInstance(utc).apply {
            clear()
            set(2026, java.util.Calendar.DECEMBER, 19, 0, 0, 0)
        }.timeInMillis
        assertEquals(listOf(expected18, expected19), midnights)

        // Expand button opens pure barless fullscreen landscape chart and restores orientation on back press.
        val initialOrientation = hostActivity?.requestedOrientation
        composeRule.onNodeWithTag("telemetry_chart_toggle_size").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("telemetry_chart_fullscreen_dialog").assertExists()
        composeRule.onNodeWithTag("telemetry_fullscreen_precision_canvas").assertExists()
        composeRule.onNodeWithTag("telemetry_chart_fullscreen_toggle_size").assertDoesNotExist()
        assertEquals(
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            hostActivity?.requestedOrientation,
        )

        composeRule.runOnIdle {
            (hostActivity as? androidx.activity.ComponentActivity)
                ?.onBackPressedDispatcher
                ?.onBackPressed()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("telemetry_chart_fullscreen_dialog").assertDoesNotExist()
        assertEquals(initialOrientation, hostActivity?.requestedOrientation)
    }

    @Test
    fun `registry accepted number card does not open detail inspector sheet on click`() {
        val analysis = com.example.vip.SpecAnalyzer.analyzeHtml("<p>01043333506</p>")
        composeRule.setContent {
            RedCounterTheme {
                com.example.ui.vip.RegistryTabScreen(
                    analysisResult = analysis,
                )
            }
        }
        composeRule.waitForIdle()

        val cardNode = composeRule.onNodeWithTag("registry_card_01043333506")
        cardNode.performScrollTo()
        cardNode.assertIsDisplayed()
        cardNode.assertHasNoClickAction()
        cardNode.performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("التشريح البصري للتكوين").assertDoesNotExist()
        composeRule.onNodeWithText("مؤشر الندرة").assertDoesNotExist()
        composeRule.onNodeWithText("الإيقاع الصوتي").assertDoesNotExist()
        composeRule.onNodeWithTag("inspector_star_button").assertDoesNotExist()
    }

    @Test
    fun `permission return watcher triggers only on false-to-true transition and targets dashboard`() {
        assertTrue(com.example.util.PermissionReturnWatcher.shouldTriggerReturn(wasSatisfied = false, isNowSatisfied = true))
        assertFalse(com.example.util.PermissionReturnWatcher.shouldTriggerReturn(wasSatisfied = false, isNowSatisfied = false))
        assertFalse(com.example.util.PermissionReturnWatcher.shouldTriggerReturn(wasSatisfied = true, isNowSatisfied = true))
        assertFalse(com.example.util.PermissionReturnWatcher.shouldTriggerReturn(wasSatisfied = true, isNowSatisfied = false))

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val returnIntent = com.example.util.PermissionReturnWatcher.buildReturnToMainIntent(context)
        assertEquals(com.example.ui.navigation.AppTab.DASHBOARD.name, returnIntent.getStringExtra(com.example.MainActivity.EXTRA_OPEN_TAB))
        assertTrue(com.example.util.InternalLaunchGuard.hasValidInternalToken(returnIntent))
        assertTrue((returnIntent.flags and android.content.Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
        assertTrue((returnIntent.flags and android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP) != 0)
        assertTrue((returnIntent.flags and android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP) != 0)
        assertFalse((returnIntent.flags and android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT) != 0)
    }

    @Test
    fun `unified permissions strip groups overlay battery background and unused restrictions and floating defaults true`() {
        assertTrue(MonitorPreferences().floatingOverlayEnabled)

        var overlayClicks = 0
        var batteryClicks = 0
        var backgroundClicks = 0
        var unusedClicks = 0

        composeRule.setContent {
            RedCounterTheme {
                com.example.ui.screens.dashboard.UnifiedPermissionsStrip(
                    isIgnoringBatteryOptimizations = false,
                    isBackgroundRestricted = true,
                    isBackgroundDataUnrestricted = true,
                    isUnusedAppRestrictionsDisabled = false,
                    isUnusedAppRestrictionsSupported = true,
                    hasNotificationPermission = true,
                    hasOverlayPermission = false,
                    onRequestIgnoreBatteryOptimizations = { batteryClicks++ },
                    onRequestBackgroundActivity = { backgroundClicks++ },
                    onRequestUnrestrictedData = {},
                    onRequestDisableUnusedAppRestrictions = { unusedClicks++ },
                    onRequestNotificationPermission = {},
                    onRequestOverlayPermission = { overlayClicks++ },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("unified_permissions_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("background_permissions_strip").assertDoesNotExist()
        composeRule.onNodeWithTag("notifications_overlay_permissions_strip").assertDoesNotExist()

        composeRule.onNodeWithTag("grant_overlay_permission_button").performClick()
        composeRule.onNodeWithTag("grant_battery_unrestricted_button").performClick()
        composeRule.onNodeWithTag("grant_background_activity_button").performClick()
        composeRule.onNodeWithTag("grant_unused_app_restrictions_button").performClick()

        assertEquals(1, overlayClicks)
        assertEquals(1, batteryClicks)
        assertEquals(1, backgroundClicks)
        assertEquals(1, unusedClicks)
    }

    @Test
    fun `startup permission flow sequences battery overlay then unused restrictions without repeating`() {
        val step1 = com.example.util.StartupPermissionFlow.nextStep(
            isIgnoringBatteryOptimizations = false,
            hasOverlayPermission = false,
            isUnusedAppRestrictionsSupported = true,
            isUnusedAppRestrictionsDisabled = false,
            alreadyPrompted = emptySet(),
        )
        assertEquals(com.example.util.StartupPermissionStep.BATTERY, step1)

        val step2 = com.example.util.StartupPermissionFlow.nextStep(
            isIgnoringBatteryOptimizations = false,
            hasOverlayPermission = false,
            isUnusedAppRestrictionsSupported = true,
            isUnusedAppRestrictionsDisabled = false,
            alreadyPrompted = setOf(com.example.util.StartupPermissionStep.BATTERY),
        )
        assertEquals(com.example.util.StartupPermissionStep.OVERLAY, step2)

        val step3 = com.example.util.StartupPermissionFlow.nextStep(
            isIgnoringBatteryOptimizations = false,
            hasOverlayPermission = false,
            isUnusedAppRestrictionsSupported = true,
            isUnusedAppRestrictionsDisabled = false,
            alreadyPrompted = setOf(
                com.example.util.StartupPermissionStep.BATTERY,
                com.example.util.StartupPermissionStep.OVERLAY,
            ),
        )
        assertEquals(com.example.util.StartupPermissionStep.UNUSED_RESTRICTIONS, step3)

        val stepDone = com.example.util.StartupPermissionFlow.nextStep(
            isIgnoringBatteryOptimizations = false,
            hasOverlayPermission = false,
            isUnusedAppRestrictionsSupported = true,
            isUnusedAppRestrictionsDisabled = false,
            alreadyPrompted = setOf(
                com.example.util.StartupPermissionStep.BATTERY,
                com.example.util.StartupPermissionStep.OVERLAY,
                com.example.util.StartupPermissionStep.UNUSED_RESTRICTIONS,
            ),
        )
        assertEquals(null, stepDone)

        val stepSkipGranted = com.example.util.StartupPermissionFlow.nextStep(
            isIgnoringBatteryOptimizations = true,
            hasOverlayPermission = true,
            isUnusedAppRestrictionsSupported = true,
            isUnusedAppRestrictionsDisabled = false,
            alreadyPrompted = emptySet(),
        )
        assertEquals(com.example.util.StartupPermissionStep.UNUSED_RESTRICTIONS, stepSkipGranted)
    }

    @Test
    fun `onboarding waits until backup access check, folder picker, and all backup imports finish`() {
        assertFalse(
            com.example.util.StartupPermissionFlow.shouldShowOnboardingDialog(
                initialAutoRestoreCompleted = true,
                checkedDirectBackupAccess = false,
                freshInstallImportCheckCompleted = false,
                showBackupFolderSetupDialog = false,
                pendingFolderPickerForImport = false,
                pendingImportAllAfterFolderPick = false,
                isImportingAllBackups = false,
                hasPendingBackupPreview = false,
                hasCompletedOnboarding = false,
            ),
        )
        assertFalse(
            com.example.util.StartupPermissionFlow.shouldShowOnboardingDialog(
                initialAutoRestoreCompleted = true,
                checkedDirectBackupAccess = true,
                freshInstallImportCheckCompleted = false,
                showBackupFolderSetupDialog = false,
                pendingFolderPickerForImport = false,
                pendingImportAllAfterFolderPick = false,
                isImportingAllBackups = false,
                hasPendingBackupPreview = false,
                hasCompletedOnboarding = false,
            ),
        )
        assertFalse(
            com.example.util.StartupPermissionFlow.shouldShowOnboardingDialog(
                initialAutoRestoreCompleted = true,
                checkedDirectBackupAccess = true,
                freshInstallImportCheckCompleted = true,
                showBackupFolderSetupDialog = false,
                pendingFolderPickerForImport = true,
                pendingImportAllAfterFolderPick = true,
                isImportingAllBackups = false,
                hasPendingBackupPreview = false,
                hasCompletedOnboarding = false,
            ),
        )
        assertFalse(
            com.example.util.StartupPermissionFlow.shouldShowOnboardingDialog(
                initialAutoRestoreCompleted = true,
                checkedDirectBackupAccess = true,
                freshInstallImportCheckCompleted = true,
                showBackupFolderSetupDialog = false,
                pendingFolderPickerForImport = false,
                pendingImportAllAfterFolderPick = false,
                isImportingAllBackups = true,
                hasPendingBackupPreview = false,
                hasCompletedOnboarding = false,
            ),
        )
        assertTrue(
            com.example.util.StartupPermissionFlow.shouldShowOnboardingDialog(
                initialAutoRestoreCompleted = true,
                checkedDirectBackupAccess = true,
                freshInstallImportCheckCompleted = true,
                showBackupFolderSetupDialog = false,
                pendingFolderPickerForImport = false,
                pendingImportAllAfterFolderPick = false,
                isImportingAllBackups = false,
                hasPendingBackupPreview = false,
                hasCompletedOnboarding = false,
            ),
        )
        assertFalse(
            com.example.util.StartupPermissionFlow.shouldShowOnboardingDialog(
                initialAutoRestoreCompleted = true,
                checkedDirectBackupAccess = true,
                freshInstallImportCheckCompleted = true,
                showBackupFolderSetupDialog = false,
                pendingFolderPickerForImport = false,
                pendingImportAllAfterFolderPick = false,
                isImportingAllBackups = false,
                hasPendingBackupPreview = false,
                hasCompletedOnboarding = true,
            ),
        )
    }
}
