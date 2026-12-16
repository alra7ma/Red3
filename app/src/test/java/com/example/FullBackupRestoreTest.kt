package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.MonitorRepository
import com.example.data.local.AppDatabase
import com.example.data.local.CustomCounterEntity
import com.example.data.local.MonitorSnapshotEntity
import com.example.data.local.SettingsDataStore
import com.example.data.web.CounterFetcher
import com.example.model.AppThemeMode
import com.example.model.AppThemePalette
import com.example.model.ChangeDirection
import com.example.model.CheckoutAutofillProfile
import com.example.model.CounterCategory
import com.example.model.CounterConfig
import com.example.model.CounterReading
import com.example.model.CounterStats
import com.example.model.FetchCounterResult
import com.example.model.FloatingOverlayConfig
import com.example.model.FloatingTapAction
import com.example.model.MonitorPreferences
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.model.QuietAlertEvent
import com.example.notifications.NotificationHelper
import com.example.ui.components.OnboardingDialog
import com.example.ui.theme.RedCounterTheme
import com.example.util.BackupCustomCounter
import com.example.util.BackupSnapshot
import com.example.util.BackupVipSpecPreferences
import com.example.util.LocalBackupHelper
import com.example.util.PatternLockHelper
import com.example.vip.ExtractionMode
import com.example.vip.VipArchivedRun
import com.example.vip.VipSpecPreferences
import com.example.vip.VipSpecPreferencesStore
import com.example.vip.VipRunArchiveStore
import com.example.vip.VipVaultEntry
import com.example.vip.VipVaultStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FullBackupRestoreTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `v3 backup serialize and parse round trips complete state and rejects unrelated json`() {
        assertNull(LocalBackupHelper.parse("""{"hello":"world"}"""))

        val legacyV2Json = """
            {
              "version": 2,
              "activeCounterKey": "VODAFONE_FLEX",
              "intervalSeconds": 30,
              "notifyOnIncrease": true,
              "customCounters": [],
              "sniperRules": {}
            }
        """.trimIndent()
        val parsedLegacy = LocalBackupHelper.parse(legacyV2Json)
        assertNotNull(parsedLegacy)
        assertFalse(parsedLegacy!!.isFullBackup)
        assertEquals(2, parsedLegacy.version)
        assertEquals("VODAFONE_FLEX", parsedLegacy.activeCounterKey)
        assertEquals(30, parsedLegacy.intervalSeconds)

        val patternDots = listOf(0, 1, 2, 5, 8)
        val patternHash = PatternLockHelper.hashPattern(patternDots)
        val prefs = MonitorPreferences(
            monitorPreset = MonitorPreset.CUSTOM,
            activeCounterKey = "CUSTOM_99",
            targetUrl = "https://example.com/custom-counter",
            customCssSelector = "#count-badge",
            intervalSeconds = 12,
            parallelMonitoringEnabled = true,
            parallelRedEnabled = true,
            parallelFlexEnabled = false,
            isMonitoringEnabled = true,
            notifyOnIncrease = true,
            notifyOnDecrease = true,
            flashDropAlertEnabled = true,
            flashDropMinDelta = 25L,
            quietHoursEnabled = true,
            quietStartMinutes = 22 * 60 + 30,
            quietEndMinutes = 7 * 60 + 15,
            morningSummaryEnabled = true,
            soundEnabled = false,
            vibrationEnabled = true,
            alertToneUri = "content://media/internal/audio/media/42",
            alertToneTitle = "نغمة مخصصة",
            alertsSnoozedUntilMs = 1_900_000_000_000L,
            showPersistentNotification = true,
            autoLockCheckoutOnBackground = false,
            hasCompletedOnboarding = true,
            themeMode = AppThemeMode.OLED,
            themePalette = AppThemePalette.ROYAL_GOLD,
            autoVipSnapshotOnDropEnabled = true,
            floatingOverlayEnabled = true,
            floatingOverlayConfig = FloatingOverlayConfig(
                pinnedCounterKey = "CUSTOM_99",
                showTurboCheckoutButton = true,
                primaryTapAction = FloatingTapAction.OPEN_VIP,
            ),
        )
        val customCounters = listOf(
            BackupCustomCounter(
                counterKey = "CUSTOM_99",
                name = "عداد خاص",
                url = "https://example.com/custom-counter",
                cssSelector = "#count-badge",
                includeInParallel = true,
                createdAtMs = 1_700_000_000_000L,
            )
        )
        val counterConfigs = mapOf(
            "CUSTOM_99" to CounterConfig(
                intervalSecondsOverride = 5,
                minAlertDelta = 3L,
                alertCooldownSeconds = 30,
                accentColorArgb = 0xFF00AAFFL,
                category = CounterCategory.FINANCE,
            )
        )
        val statsMap = mapOf(
            "CUSTOM_99" to CounterStats(
                lastKnownCount = 412L,
                previousCount = 398L,
                lastDelta = 14L,
                lastDirection = ChangeDirection.INCREASED,
                lastRawText = "412",
                lastExtractionSource = "CUSTOM_CSS",
                lastCheckTimestampMs = 1_700_000_100_000L,
                lastChangedTimestampMs = 1_700_000_100_000L,
                totalChecksCount = 19,
                increaseAlertsCount = 4,
                decreaseEventsCount = 1,
                minObservedCount = 350L,
                maxObservedCount = 412L,
            )
        )
        val snapshots = listOf(
            BackupSnapshot(
                monitorPreset = MonitorPreset.CUSTOM,
                counterKey = "CUSTOM_99",
                timestampMs = 1_700_000_050_000L,
                previousCount = null,
                currentCount = 398L,
                delta = 0L,
                direction = ChangeDirection.BASELINE,
                rawCounterText = "398",
                extractionSource = "CUSTOM_CSS",
            ),
            BackupSnapshot(
                monitorPreset = MonitorPreset.CUSTOM,
                counterKey = "CUSTOM_99",
                timestampMs = 1_700_000_100_000L,
                previousCount = 398L,
                currentCount = 412L,
                delta = 14L,
                direction = ChangeDirection.INCREASED,
                rawCounterText = "412",
                extractionSource = "CUSTOM_CSS",
            ),
        )
        val quietEvents = listOf(
            QuietAlertEvent(
                counterKey = "CUSTOM_99",
                counterTitle = "عداد خاص",
                previousCount = 398L,
                newCount = 412L,
                delta = 14L,
                direction = ChangeDirection.INCREASED,
                timestampMs = 1_700_000_100_000L,
            )
        )
        val profiles = listOf(
            CheckoutAutofillProfile(
                id = "p_vip",
                profileLabel = "الحساب الأساسي",
                fullName = "أحمد محمد",
                nationalId = "29901011234567",
                phoneNumber = "01012345678",
                email = "ahmed@example.com",
                notes = "احتياطي",
            )
        )
        val vaultEntries = listOf(
            VipVaultEntry(
                number = "01099887766",
                note = "رقم مميز",
                groupCode = "G1",
                ruleCode = "MIRROR",
                savedAtMs = 1_700_000_090_000L,
            )
        )
        val archivedRuns = listOf(
            VipArchivedRun(
                id = "run-1",
                timestampMs = 1_700_000_080_000L,
                sourceTitle = "جولة تجريبية",
                sourceUrl = MonitorTarget.RED_URL,
                rawOccurrencesCount = 40,
                uniqueCount = 35,
                acceptedCount = 2,
                group1Count = 1,
                group2Count = 1,
                group3Count = 0,
                acceptedNumbers = listOf("01099887766", "01055443322"),
                topGroup1Numbers = listOf("01099887766"),
                isAutoSnapshot = true,
            )
        )
        val specPrefs = BackupVipSpecPreferences(
            targetUrl = MonitorTarget.FLEX_URL,
            extractionMode = ExtractionMode.BATCH28_UPWARD_SCROLL,
            liteExtractionMode = true,
        )

        val json = LocalBackupHelper.serialize(
            prefs = prefs,
            customCounters = customCounters,
            counterConfigs = counterConfigs,
            counterStats = statsMap,
            snapshots = snapshots,
            quietPendingEvents = quietEvents,
            lastMorningSummaryDateKey = "2026-12-16",
            checkoutProfiles = profiles,
            activeCheckoutProfileId = "p_vip",
            checkoutPatternHash = patternHash,
            vipVaultEntries = vaultEntries,
            vipArchivedRuns = archivedRuns,
            vipSpecPreferences = specPrefs,
        )

        val parsed = LocalBackupHelper.parse(json)
        assertNotNull(parsed)
        parsed!!
        assertTrue(parsed.isFullBackup)
        assertEquals(MonitorPreset.CUSTOM, parsed.monitorPreset)
        assertEquals("CUSTOM_99", parsed.activeCounterKey)
        assertEquals(true, parsed.isMonitoringEnabled)
        assertEquals(true, parsed.hasCompletedOnboarding)
        assertEquals(AppThemeMode.OLED, parsed.themeMode)
        assertEquals(AppThemePalette.ROYAL_GOLD, parsed.themePalette)
        assertEquals(1, parsed.customCounters.size)
        assertEquals(2, parsed.snapshots.size)
        assertEquals(412L, parsed.counterStats["CUSTOM_99"]?.lastKnownCount)
        assertEquals(19, parsed.counterStats["CUSTOM_99"]?.totalChecksCount)
        assertEquals(1, parsed.quietPendingEvents.size)
        assertEquals("2026-12-16", parsed.lastMorningSummaryDateKey)
        assertEquals("01012345678", parsed.checkoutProfiles?.firstOrNull()?.phoneNumber)
        assertEquals("p_vip", parsed.activeCheckoutProfileId)
        assertTrue(PatternLockHelper.verifyPattern(patternDots, parsed.checkoutPatternHash.orEmpty()))
        assertEquals(listOf("01099887766"), parsed.vipVaultEntries?.map { it.number })
        assertEquals("run-1", parsed.vipArchivedRuns?.firstOrNull()?.id)
        assertEquals(specPrefs, parsed.vipSpecPreferences)

        val summary = parsed.summarize()
        assertEquals(1, summary.customCountersCount)
        assertEquals(2, summary.snapshotsCount)
        assertEquals(1, summary.statsCountersCount)
        assertEquals(1, summary.vipVaultCount)
        assertEquals(1, summary.vipArchivedRunsCount)
        assertEquals(1, summary.checkoutProfilesCount)
    }

    @Test
    fun `repository exports full state and restores cleanly on simulated fresh install`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sourceDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val settings = SettingsDataStore(context)
        val vaultStore = VipVaultStore(context)
        val archiveStore = VipRunArchiveStore(context)
        val specStore = VipSpecPreferencesStore(context)

        val readings = ArrayDeque(
            listOf(
                FetchCounterResult.Success(
                    CounterReading(210L, "1 - 12 of 210", "DOM", "#counter", MonitorTarget.RED_URL)
                ),
                FetchCounterResult.Success(
                    CounterReading(228L, "1 - 12 of 228", "DOM", "#counter", MonitorTarget.RED_URL)
                ),
            )
        )
        val fakeFetcher = object : CounterFetcher {
            override suspend fun fetchCounter(url: String, customSelector: String): FetchCounterResult =
                readings.removeFirst()
        }

        val sourceRepo = MonitorRepository(
            snapshotDao = sourceDb.monitorSnapshotDao(),
            settingsStore = settings,
            counterFetcher = fakeFetcher,
            notificationHelper = NotificationHelper(context),
            customCounterDao = sourceDb.customCounterDao(),
            vipRunArchiveStore = archiveStore,
            vipVaultStore = vaultStore,
            vipSpecPrefsStore = specStore,
        )

        // Populate rich app state across all stores
        settings.resetStats(MonitorTarget.KEY_RED)
        sourceRepo.setHasCompletedOnboarding(true)
        sourceRepo.setMonitoringEnabled(true)
        sourceRepo.updateIntervalSeconds(15)
        sourceRepo.setThemeMode(AppThemeMode.DARK)
        sourceRepo.setThemePalette(AppThemePalette.CARBON_DARK)
        sourceRepo.performCounterCheck()
        sourceRepo.performCounterCheck()

        val customKey = sourceRepo.addCustomCounter(
            name = "عداد المميز",
            url = "https://example.com/vip-counter",
            initialConfig = CounterConfig(intervalSecondsOverride = 30, minAlertDelta = 5L),
            selectAsActive = false,
        )
        sourceDb.monitorSnapshotDao().insertSnapshot(
            MonitorSnapshotEntity(
                monitorPreset = MonitorPreset.CUSTOM,
                counterKey = customKey,
                timestampMs = 1_700_000_500_000L,
                previousCount = null,
                currentCount = 777L,
                delta = 0L,
                direction = ChangeDirection.BASELINE,
                rawCounterText = "777",
                extractionSource = "DOM",
            )
        )

        val checkoutProfile = CheckoutAutofillProfile(
            id = "main_checkout",
            profileLabel = "بطاقة الحجز",
            fullName = "سارة علي",
            nationalId = "29805051234567",
            phoneNumber = "01022334455",
            email = "sara@example.com",
        )
        sourceRepo.saveCheckoutProfile(checkoutProfile, selectAsActive = true)
        val lockDots = listOf(0, 3, 6, 7, 8)
        assertTrue(sourceRepo.setCheckoutPattern(lockDots))

        vaultStore.replaceAll(
            listOf(VipVaultEntry(number = "01077778888", note = "هدف رئيسي", groupCode = "G1", savedAtMs = 5000L))
        )
        archiveStore.replaceAll(
            listOf(
                VipArchivedRun(
                    id = "archive-99",
                    timestampMs = 9000L,
                    sourceTitle = "فودافون ريد",
                    sourceUrl = MonitorTarget.RED_URL,
                    rawOccurrencesCount = 28,
                    uniqueCount = 28,
                    acceptedCount = 1,
                    group1Count = 1,
                    group2Count = 0,
                    group3Count = 0,
                    acceptedNumbers = listOf("01077778888"),
                    topGroup1Numbers = listOf("01077778888"),
                )
            )
        )
        specStore.replaceAll(
            VipSpecPreferences(
                targetUrl = MonitorTarget.FLEX_URL,
                extractionMode = ExtractionMode.BATCH28_UPWARD_SCROLL,
                liteExtractionMode = true,
            )
        )
        settings.appendQuietAlertEvent(
            QuietAlertEvent(
                counterKey = MonitorTarget.KEY_RED,
                counterTitle = "فودافون ريد",
                previousCount = 210L,
                newCount = 228L,
                delta = 18L,
                direction = ChangeDirection.INCREASED,
                timestampMs = 1_700_000_200_000L,
            )
        )

        val exportedJson = sourceRepo.exportLocalBackupJson()
        sourceDb.close()

        // Simulate fresh install: brand new empty Room DB + wiped DataStores
        val freshDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settings.clearHistoryResetAndWipeForFreshInstallTest(
            resetOnboarding = true,
            customCounterDao = freshDb.customCounterDao(),
            snapshotDao = freshDb.monitorSnapshotDao(),
            vaultStore = vaultStore,
            archiveStore = archiveStore,
            specStore = specStore,
        )

        val freshRepo = MonitorRepository(
            snapshotDao = freshDb.monitorSnapshotDao(),
            settingsStore = settings,
            counterFetcher = fakeFetcher,
            notificationHelper = NotificationHelper(context),
            customCounterDao = freshDb.customCounterDao(),
            vipRunArchiveStore = archiveStore,
            vipVaultStore = vaultStore,
            vipSpecPrefsStore = specStore,
        )

        val preRestorePrefs = freshRepo.preferencesFlow.first()
        assertFalse(preRestorePrefs.hasCompletedOnboarding)
        assertNull(preRestorePrefs.lastKnownCount)
        assertEquals(0, freshDb.monitorSnapshotDao().getAllSnapshotsAscOnce().size)

        val summary = freshRepo.importLocalBackupJsonDetailed(exportedJson)
        assertNotNull(summary)
        assertEquals(3, summary!!.snapshotsCount)
        assertEquals(1, summary.customCountersCount)
        assertEquals(1, summary.vipVaultCount)
        assertEquals(1, summary.vipArchivedRunsCount)
        assertEquals(1, summary.checkoutProfilesCount)

        val restoredPrefs = freshRepo.preferencesFlow.first()
        assertTrue(restoredPrefs.hasCompletedOnboarding)
        assertTrue(restoredPrefs.isMonitoringEnabled)
        assertEquals(15, restoredPrefs.intervalSeconds)
        assertEquals(AppThemeMode.DARK, restoredPrefs.themeMode)
        assertEquals(AppThemePalette.CARBON_DARK, restoredPrefs.themePalette)
        assertEquals(228L, restoredPrefs.lastKnownCount)
        assertEquals(210L, restoredPrefs.previousCount)
        assertEquals(2, restoredPrefs.totalChecksCount)
        assertEquals(1, restoredPrefs.increaseAlertsCount)
        assertEquals("01022334455", restoredPrefs.checkoutProfile.phoneNumber)
        assertTrue(restoredPrefs.isCheckoutPatternEnabled)
        assertTrue(freshRepo.verifyCheckoutPattern(lockDots))

        val restoredSnapshots = freshDb.monitorSnapshotDao().getAllSnapshotsAscOnce()
        assertEquals(3, restoredSnapshots.size)
        assertTrue(restoredSnapshots.any { it.counterKey == customKey && it.currentCount == 777L })

        val restoredCounters = freshRepo.countersFlow.first()
        val restoredCustom = restoredCounters.firstOrNull { it.key == customKey }
        assertNotNull(restoredCustom)
        assertEquals(30, restoredCustom!!.config.intervalSecondsOverride)

        assertEquals(listOf("01077778888"), vaultStore.getAllOnce().map { it.number })
        assertEquals(listOf("archive-99"), archiveStore.getAllOnce().map { it.id })
        val restoredSpec = specStore.readOnce()
        assertEquals(MonitorTarget.FLEX_URL, restoredSpec.targetUrl)
        assertEquals(ExtractionMode.BATCH28_UPWARD_SCROLL, restoredSpec.extractionMode)
        assertTrue(restoredSpec.liteExtractionMode)

        val restoredQuiet = settings.readQuietPendingEvents(settings.rawDataFlow.first())
        assertEquals(1, restoredQuiet.size)
        assertEquals(18L, restoredQuiet.first().delta)

        freshDb.close()
    }

    @Test
    fun `onboarding dialog exposes import backup button when callback is provided`() {
        var importClicked = false
        composeRule.setContent {
            RedCounterTheme {
                OnboardingDialog(
                    onFinish = {},
                    onImportBackupClick = { importClicked = true },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("onboarding_import_backup_button")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        assertTrue(importClicked)
    }

    private suspend fun SettingsDataStore.clearHistoryResetAndWipeForFreshInstallTest(
        resetOnboarding: Boolean,
        customCounterDao: com.example.data.local.CustomCounterDao,
        snapshotDao: com.example.data.local.MonitorSnapshotDao,
        vaultStore: VipVaultStore,
        archiveStore: VipRunArchiveStore,
        specStore: VipSpecPreferencesStore,
    ) {
        snapshotDao.replaceAllSnapshots(emptyList())
        customCounterDao.clearAll()
        vaultStore.replaceAll(emptyList())
        archiveStore.replaceAll(emptyList())
        specStore.replaceAll(VipSpecPreferences())
        resetStats(MonitorTarget.KEY_RED)
        resetStats(MonitorTarget.KEY_FLEX)
        setMonitoringEnabled(false)
        setThemeMode(AppThemeMode.SYSTEM)
        setThemePalette(AppThemePalette.GEMINI_SAPPHIRE)
        updateIntervalSeconds(60)
        setCheckoutPatternHash("")
        saveCheckoutProfileItem(CheckoutAutofillProfile(), selectAsActive = true)
        consumeQuietAlertEvents()
        if (resetOnboarding) {
            setHasCompletedOnboarding(false)
        }
    }
}
