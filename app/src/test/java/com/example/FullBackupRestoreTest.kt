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
import com.example.data.local.MonitorSnapshotEntity
import com.example.data.local.SettingsDataStore
import com.example.data.web.CounterFetcher
import com.example.model.AppThemeMode
import com.example.model.AppThemePalette
import com.example.model.ChangeDirection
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
import com.example.util.BackupImportMode
import com.example.util.BackupImportSelection
import com.example.util.BackupSnapshot
import com.example.util.BackupVipSpecPreferences
import com.example.util.LocalBackupHelper
import com.example.vip.ExtractionMode
import com.example.vip.VipArchivedRun
import com.example.vip.VipRunArchiveStore
import com.example.vip.VipSpecPreferences
import com.example.vip.VipSpecPreferencesStore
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
    fun `v4 backup serialize and parse round trips Red and Flex state and coerces legacy custom json`() {
        assertNull(LocalBackupHelper.parse("""{"hello":"world"}"""))

        val legacyV2Json = """
            {
              "version": 2,
              "monitorPreset": "CUSTOM",
              "activeCounterKey": "CUSTOM_99",
              "intervalSeconds": 30,
              "notifyOnIncrease": true,
              "customCounters": [{"counterKey": "CUSTOM_99", "name": "قديم"}],
              "snapshots": [
                {"counterKey": "CUSTOM_99", "timestampMs": 1000, "currentCount": 50, "direction": "BASELINE"},
                {"counterKey": "VODAFONE_FLEX", "timestampMs": 2000, "currentCount": 180, "direction": "BASELINE"}
              ],
              "sniperRules": {}
            }
        """.trimIndent()
        val parsedLegacy = LocalBackupHelper.parse(legacyV2Json)
        assertNotNull(parsedLegacy)
        assertFalse(parsedLegacy!!.isFullBackup)
        assertEquals(2, parsedLegacy.version)
        assertEquals(MonitorPreset.VODAFONE_RED, parsedLegacy.monitorPreset)
        assertEquals(MonitorTarget.KEY_RED, parsedLegacy.activeCounterKey)
        assertEquals(30, parsedLegacy.intervalSeconds)
        assertEquals(listOf(MonitorTarget.KEY_FLEX), parsedLegacy.snapshots.map { it.counterKey })

        val prefs = MonitorPreferences(
            monitorPreset = MonitorPreset.VODAFONE_FLEX,
            activeCounterKey = MonitorTarget.KEY_FLEX,
            intervalSeconds = 12,
            isMonitoringEnabled = true,
            flashDropAlertEnabled = true,
            quietHoursEnabled = true,
            quietStartMinutes = 22 * 60 + 30,
            quietEndMinutes = 7 * 60 + 15,
            morningSummaryEnabled = true,
            vibrationEnabled = true,
            alertToneUri = "content://media/internal/audio/media/42",
            alertToneTitle = "نغمة مخصصة",
            showPersistentNotification = true,
            hasCompletedOnboarding = true,
            themeMode = AppThemeMode.OLED,
            themePalette = AppThemePalette.ROYAL_GOLD,
            autoVipSnapshotOnDropEnabled = true,
            floatingOverlayEnabled = true,
            floatingOverlayConfig = FloatingOverlayConfig(
                pinnedCounterKey = MonitorTarget.KEY_FLEX,
                primaryTapAction = FloatingTapAction.OPEN_VIP,
                longPressAction = FloatingTapAction.CHECK_NOW,
            ),
        )
        val counterConfigs = mapOf(
            MonitorTarget.KEY_FLEX to CounterConfig(
                intervalSecondsOverride = 5,
                alertCooldownSeconds = 30,
                accentColorArgb = 0xFF00AAFFL,
            )
        )
        val statsMap = mapOf(
            MonitorTarget.KEY_FLEX to CounterStats(
                lastKnownCount = 412L,
                previousCount = 398L,
                lastDelta = 14L,
                lastDirection = ChangeDirection.INCREASED,
                lastRawText = "412",
                lastExtractionSource = "DOM",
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
                monitorPreset = MonitorPreset.VODAFONE_FLEX,
                counterKey = MonitorTarget.KEY_FLEX,
                timestampMs = 1_700_000_050_000L,
                previousCount = null,
                currentCount = 398L,
                delta = 0L,
                direction = ChangeDirection.BASELINE,
                rawCounterText = "398",
                extractionSource = "DOM",
            ),
            BackupSnapshot(
                monitorPreset = MonitorPreset.VODAFONE_FLEX,
                counterKey = MonitorTarget.KEY_FLEX,
                timestampMs = 1_700_000_100_000L,
                previousCount = 398L,
                currentCount = 412L,
                delta = 14L,
                direction = ChangeDirection.INCREASED,
                rawCounterText = "412",
                extractionSource = "DOM",
            ),
        )
        val quietEvents = listOf(
            QuietAlertEvent(
                counterKey = MonitorTarget.KEY_FLEX,
                counterTitle = "فودافون فليكس",
                previousCount = 398L,
                newCount = 412L,
                delta = 14L,
                direction = ChangeDirection.INCREASED,
                timestampMs = 1_700_000_100_000L,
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
            counterConfigs = counterConfigs,
            counterStats = statsMap,
            snapshots = snapshots,
            quietPendingEvents = quietEvents,
            lastMorningSummaryDateKey = "2026-12-16",
            vipVaultEntries = vaultEntries,
            vipArchivedRuns = archivedRuns,
            vipSpecPreferences = specPrefs,
            monitoredCounterKeys = setOf(MonitorTarget.KEY_RED, MonitorTarget.KEY_FLEX),
        )

        val parsed = LocalBackupHelper.parse(json)
        assertNotNull(parsed)
        parsed!!
        assertTrue(parsed.isFullBackup)
        assertEquals(MonitorPreset.VODAFONE_FLEX, parsed.monitorPreset)
        assertEquals(MonitorTarget.KEY_FLEX, parsed.activeCounterKey)
        assertEquals(true, parsed.isMonitoringEnabled)
        assertEquals(true, parsed.hasCompletedOnboarding)
        assertEquals(AppThemeMode.OLED, parsed.themeMode)
        assertEquals(AppThemePalette.CARBON_DARK, parsed.themePalette)
        assertEquals(2, parsed.snapshots.size)
        assertEquals(412L, parsed.counterStats[MonitorTarget.KEY_FLEX]?.lastKnownCount)
        assertEquals(19, parsed.counterStats[MonitorTarget.KEY_FLEX]?.totalChecksCount)
        assertEquals(1, parsed.quietPendingEvents.size)
        assertEquals("2026-12-16", parsed.lastMorningSummaryDateKey)
        assertEquals(listOf("01099887766"), parsed.vipVaultEntries?.map { it.number })
        assertEquals("run-1", parsed.vipArchivedRuns?.firstOrNull()?.id)
        assertEquals(specPrefs, parsed.vipSpecPreferences)
        assertEquals(setOf(MonitorTarget.KEY_RED, MonitorTarget.KEY_FLEX), parsed.monitoredCounterKeys)

        val summary = parsed.summarize()
        assertEquals(2, summary.snapshotsCount)
        assertEquals(1, summary.statsCountersCount)
        assertEquals(1, summary.vipVaultCount)
        assertEquals(1, summary.vipArchivedRunsCount)
    }

    @Test
    fun `repository exports full state and supports replace and selective merge import`() = runTest {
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
            vipRunArchiveStore = archiveStore,
            vipVaultStore = vaultStore,
            vipSpecPrefsStore = specStore,
        )

        settings.resetStats(MonitorTarget.KEY_RED)
        sourceRepo.setHasCompletedOnboarding(true)
        sourceRepo.setMonitoringEnabled(true)
        sourceRepo.setThemeMode(AppThemeMode.DARK)
        sourceRepo.setThemePalette(AppThemePalette.CARBON_DARK)
        sourceRepo.performCounterCheck()
        sourceRepo.performCounterCheck()

        sourceRepo.setCounterConfig(
            counterKey = MonitorTarget.KEY_FLEX,
            config = CounterConfig(intervalSecondsOverride = 30),
        )
        sourceDb.monitorSnapshotDao().insertSnapshot(
            MonitorSnapshotEntity(
                monitorPreset = MonitorPreset.VODAFONE_FLEX,
                counterKey = MonitorTarget.KEY_FLEX,
                timestampMs = 1_700_000_500_000L,
                previousCount = null,
                currentCount = 777L,
                delta = 0L,
                direction = ChangeDirection.BASELINE,
                rawCounterText = "777",
                extractionSource = "DOM",
            )
        )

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

        val freshDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        settings.clearHistoryResetAndWipeForFreshInstallTest(
            resetOnboarding = true,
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
            vipRunArchiveStore = archiveStore,
            vipVaultStore = vaultStore,
            vipSpecPrefsStore = specStore,
        )

        assertFalse(freshRepo.hasExistingUserData())
        val summary = freshRepo.importLocalBackupJsonDetailed(exportedJson)
        assertNotNull(summary)
        assertEquals(3, summary!!.snapshotsCount)
        assertEquals(1, summary.vipVaultCount)
        assertEquals(1, summary.vipArchivedRunsCount)

        assertTrue(freshRepo.hasExistingUserData())
        val restoredPrefs = freshRepo.preferencesFlow.first()
        assertTrue(restoredPrefs.hasCompletedOnboarding)
        assertTrue(restoredPrefs.isMonitoringEnabled)
        assertEquals(AppThemeMode.DARK, restoredPrefs.themeMode)
        assertEquals(AppThemePalette.CARBON_DARK, restoredPrefs.themePalette)
        assertEquals(228L, restoredPrefs.lastKnownCount)
        assertEquals(210L, restoredPrefs.previousCount)
        assertEquals(2, restoredPrefs.totalChecksCount)
        assertEquals(1, restoredPrefs.increaseAlertsCount)

        val restoredSnapshots = freshDb.monitorSnapshotDao().getAllSnapshotsAscOnce()
        assertEquals(3, restoredSnapshots.size)
        assertTrue(restoredSnapshots.any { it.counterKey == MonitorTarget.KEY_FLEX && it.currentCount == 777L })

        val restoredCounters = freshRepo.countersFlow.first()
        assertEquals(setOf(MonitorTarget.KEY_RED, MonitorTarget.KEY_FLEX), restoredCounters.map { it.key }.toSet())
        val restoredFlex = restoredCounters.firstOrNull { it.key == MonitorTarget.KEY_FLEX }
        assertNotNull(restoredFlex)
        assertEquals(30, restoredFlex!!.config.intervalSecondsOverride)

        // Now test MERGE mode preserving local vault item and skipping settings
        vaultStore.replaceAll(
            listOf(VipVaultEntry(number = "01011112222", note = "محلي", groupCode = "G2", savedAtMs = 6000L))
        )
        freshRepo.setThemeMode(AppThemeMode.LIGHT)
        val payload = freshRepo.parseBackupPreview(exportedJson)!!
        freshRepo.importLocalBackupPayload(
            payload = payload,
            selection = BackupImportSelection(
                includeSettings = false,
                includeSnapshotsAndStats = false,
                includeVipData = true,
                mode = BackupImportMode.MERGE,
            ),
        )
        assertEquals(AppThemeMode.LIGHT, freshRepo.preferencesFlow.first().themeMode)
        val mergedVault = vaultStore.getAllOnce().map { it.number }.toSet()
        assertEquals(setOf("01011112222", "01077778888"), mergedVault)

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
        snapshotDao: com.example.data.local.MonitorSnapshotDao,
        vaultStore: VipVaultStore,
        archiveStore: VipRunArchiveStore,
        specStore: VipSpecPreferencesStore,
    ) {
        snapshotDao.replaceAllSnapshots(emptyList())
        vaultStore.replaceAll(emptyList())
        archiveStore.replaceAll(emptyList())
        specStore.replaceAll(VipSpecPreferences())
        resetStats(MonitorTarget.KEY_RED)
        resetStats(MonitorTarget.KEY_FLEX)
        setMonitoringEnabled(false)
        setThemeMode(AppThemeMode.SYSTEM)
        setThemePalette(AppThemePalette.GEMINI_SAPPHIRE)
        updateIntervalSeconds(60)
        consumeQuietAlertEvents()
        if (resetOnboarding) {
            setHasCompletedOnboarding(false)
        }
    }

    @Test
    fun `v5 export captures manifest, raw preferences, all stat fields, custom config fields, and over 20 vip runs`() {
        val runs = (1..25).map { idx ->
            VipArchivedRun(
                id = "run-$idx",
                timestampMs = 1_700_000_000_000L + idx * 1000L,
                sourceTitle = "جولة $idx",
                sourceUrl = MonitorTarget.RED_URL,
                rawOccurrencesCount = 10,
                uniqueCount = 10,
                acceptedCount = 1,
                group1Count = 1,
                group2Count = 0,
                group3Count = 0,
                acceptedNumbers = listOf("01012345678"),
                topGroup1Numbers = listOf("01012345678"),
            )
        }
        val rawPrefs = mapOf(
            "flag_key" to com.example.util.RawPreferenceValue.BoolVal(true),
            "int_key" to com.example.util.RawPreferenceValue.IntVal(42),
            "long_key" to com.example.util.RawPreferenceValue.LongVal(9_999_999_999L),
            "float_key" to com.example.util.RawPreferenceValue.FloatVal(1.5f),
            "double_key" to com.example.util.RawPreferenceValue.DoubleVal(2.75),
            "string_key" to com.example.util.RawPreferenceValue.StringVal("مرحبا"),
            "set_key" to com.example.util.RawPreferenceValue.StringSetVal(setOf("a", "b")),
        )
        val json = LocalBackupHelper.serialize(
            prefs = MonitorPreferences(),
            counterConfigs = mapOf(
                MonitorTarget.KEY_RED to CounterConfig(
                    intervalSecondsOverride = null,
                    alertCooldownSeconds = 15,
                    accentColorArgb = 0xFF112233L,
                ),
            ),
            counterStats = mapOf(
                MonitorTarget.KEY_FLEX to CounterStats(
                    lastSuddenIncreaseTimestampMs = 1_700_123_456_000L,
                ),
            ),
            vipVaultEntries = emptyList(),
            vipArchivedRuns = runs,
            vipSpecPreferences = BackupVipSpecPreferences(),
            rawMonitorPreferences = rawPrefs,
            appPackage = "com.aistudio.redcounter.vfnmrx",
            appVersionName = "1.0",
            appVersionCode = 1,
        )

        val root = org.json.JSONObject(json)
        assertEquals(LocalBackupHelper.BACKUP_VERSION, root.getInt("version"))
        val manifest = root.getJSONObject("exportManifest")
        assertTrue(manifest.getBoolean("includesAllMonitorSnapshots"))
        assertTrue(manifest.getBoolean("includesAllMonitorPreferences"))
        assertTrue(manifest.getBoolean("includesAllVipData"))
        assertEquals("com.aistudio.redcounter.vfnmrx", manifest.getString("appPackage"))
        val counts = manifest.getJSONObject("counts")
        assertEquals(25, counts.getInt("vipArchivedRuns"))
        assertEquals(1, counts.getInt("counterStats"))
        assertEquals(1, counts.getInt("counterConfigs"))
        assertEquals(7, counts.getInt("rawMonitorPreferences"))

        val parsed = LocalBackupHelper.parse(json)!!
        assertEquals(25, parsed.vipArchivedRuns?.size)
        assertEquals(15, parsed.counterConfigs[MonitorTarget.KEY_RED]?.alertCooldownSeconds)
        assertEquals(0xFF112233L, parsed.counterConfigs[MonitorTarget.KEY_RED]?.accentColorArgb)
        assertEquals(1_700_123_456_000L, parsed.counterStats[MonitorTarget.KEY_FLEX]?.lastSuddenIncreaseTimestampMs)
        assertEquals(rawPrefs, parsed.rawMonitorPreferences)
    }

    @Test
    fun `export embeds custom alert tone bytes and fresh install import restores playable internal file`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempAudio = java.io.File(context.cacheDir, "my_test_alarm.mp3")
        val fakeAudioBytes = ByteArray(128) { idx -> (idx * 3 + 7).toByte() }
        tempAudio.writeBytes(fakeAudioBytes)
        val sourceToneUri = android.net.Uri.fromFile(tempAudio).toString()

        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val settings = SettingsDataStore(context)
        val vaultStore = VipVaultStore(context)
        val archiveStore = VipRunArchiveStore(context)
        val specStore = VipSpecPreferencesStore(context)
        val fakeFetcher = object : CounterFetcher {
            override suspend fun fetchCounter(url: String, customSelector: String): FetchCounterResult =
                FetchCounterResult.Failure("unused")
        }
        val repo = MonitorRepository(
            snapshotDao = db.monitorSnapshotDao(),
            settingsStore = settings,
            counterFetcher = fakeFetcher,
            notificationHelper = NotificationHelper(context),
            vipRunArchiveStore = archiveStore,
            vipVaultStore = vaultStore,
            vipSpecPrefsStore = specStore,
        )

        repo.setAlertTone(sourceToneUri, "my_test_alarm.mp3")
        val savedPrefs = repo.preferencesFlow.first()
        assertTrue(com.example.util.AlertToneStorageHelper.isStoredInternalToneUri(context, savedPrefs.alertToneUri))
        assertEquals("my_test_alarm.mp3", savedPrefs.alertToneTitle)

        val exportedJson = repo.exportLocalBackupJson()
        val root = org.json.JSONObject(exportedJson)
        assertTrue(root.getJSONObject("exportManifest").getBoolean("hasEmbeddedAlertTone"))
        assertTrue(root.has("alertToneData"))

        // Simulate uninstall/reinstall: delete original external file and internal copy, reset prefs.
        tempAudio.delete()
        com.example.util.AlertToneStorageHelper.clearStoredToneFile(context)
        settings.setAlertTone("", "النغمة الافتراضية")
        assertFalse(com.example.util.AlertToneStorageHelper.canPlayToneUri(context, sourceToneUri))

        // Import backup into clean install.
        val summary = repo.importLocalBackupJsonDetailed(exportedJson)
        assertNotNull(summary)

        val restoredPrefs = repo.preferencesFlow.first()
        assertEquals("my_test_alarm.mp3", restoredPrefs.alertToneTitle)
        assertFalse(restoredPrefs.needsAlertToneSelection)
        assertTrue(com.example.util.AlertToneStorageHelper.isStoredInternalToneUri(context, restoredPrefs.alertToneUri))
        assertTrue(com.example.util.AlertToneStorageHelper.canPlayToneUri(context, restoredPrefs.alertToneUri))
        val restoredFile = com.example.util.AlertToneStorageHelper.resolveLocalFile(restoredPrefs.alertToneUri)!!
        assertTrue(fakeAudioBytes.contentEquals(restoredFile.readBytes()))

        // Batch import: older backup has embedded audio, newer backup has stale content:// URI without bytes.
        val olderPayload = LocalBackupHelper.parse(exportedJson)!!.copy(exportedAtMs = 1_000L)
        val newerPayload = olderPayload.copy(
            exportedAtMs = 2_000L,
            alertToneUri = "content://com.android.providers.media.documents/document/audio%3A99999",
            alertToneTitle = "my_test_alarm.mp3",
            alertToneData = null,
        )
        com.example.util.AlertToneStorageHelper.clearStoredToneFile(context)
        settings.setAlertTone("", "النغمة الافتراضية")

        repo.importMultipleBackupPayloads(
            payloads = listOf(olderPayload, newerPayload),
            selection = BackupImportSelection(
                mode = BackupImportMode.REPLACE,
                includeSettings = true,
                includeSnapshotsAndStats = true,
                includeVipData = true,
            ),
        )
        val batchRestored = repo.preferencesFlow.first()
        assertEquals("my_test_alarm.mp3", batchRestored.alertToneTitle)
        assertFalse(batchRestored.needsAlertToneSelection)
        assertTrue(com.example.util.AlertToneStorageHelper.canPlayToneUri(context, batchRestored.alertToneUri))
        val batchFile = com.example.util.AlertToneStorageHelper.resolveLocalFile(batchRestored.alertToneUri)!!
        assertTrue(fakeAudioBytes.contentEquals(batchFile.readBytes()))

        com.example.util.AlertToneStorageHelper.clearStoredToneFile(context)
        db.close()
    }

    @Test
    fun `reserve users and pin are preserved across backup export, replace, merge, legacy, and batch restore`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val settings = SettingsDataStore(context)
        val usersStore = com.example.util.ReserveUsersStore(context)
        context.getSharedPreferences("red3_reserve_users_secure", Context.MODE_PRIVATE).edit().clear().commit()

        val fakeFetcher = object : CounterFetcher {
            override suspend fun fetchCounter(url: String, customSelector: String): FetchCounterResult =
                FetchCounterResult.Failure("unused")
        }
        val repo = MonitorRepository(
            snapshotDao = db.monitorSnapshotDao(),
            settingsStore = settings,
            counterFetcher = fakeFetcher,
            notificationHelper = NotificationHelper(context),
            reserveUsersStore = usersStore,
        )

        val user1 = com.example.util.ReserveUserProfile(
            id = "u-1",
            nationalId = "29901011234567",
            firstName = "أحمد",
            lastName = "محمد",
            paymentProofOption = com.example.util.PaymentProofOption.DEPOSIT,
        )
        val user2 = com.example.util.ReserveUserProfile(
            id = "u-2",
            nationalId = "30002029876543",
            firstName = "سارة",
            lastName = "علي",
            paymentProofOption = com.example.util.PaymentProofOption.DOCUMENTS,
        )
        assertTrue(usersStore.setPin("4321"))
        usersStore.saveUsers(listOf(user1, user2))
        assertTrue(repo.hasExistingUserData())

        val exportedJson = repo.exportLocalBackupJson()
        val parsed = LocalBackupHelper.parse(exportedJson)!!
        assertEquals(6, parsed.version)
        assertEquals(2, parsed.summarize().reserveUsersCount)
        assertTrue(parsed.summarize().hasReserveUsersPin)

        // Wipe local users/PIN and verify full REPLACE restore brings back both users and PIN verification.
        context.getSharedPreferences("red3_reserve_users_secure", Context.MODE_PRIVATE).edit().clear().commit()
        assertFalse(usersStore.hasPin())
        assertTrue(usersStore.loadUsers().isEmpty())

        val restoredSummary = repo.importLocalBackupJsonDetailed(exportedJson)!!
        assertEquals(2, restoredSummary.reserveUsersCount)
        assertTrue(restoredSummary.hasReserveUsersPin)
        assertTrue(usersStore.hasPin())
        assertTrue(usersStore.verifyPin("4321"))
        assertFalse(usersStore.verifyPin("9999"))
        assertEquals(listOf(user1, user2), usersStore.loadUsers())

        // MERGE mode keeps existing user & existing PIN while adding new users without duplicating nationalId.
        val localUser = com.example.util.ReserveUserProfile(
            id = "u-local",
            nationalId = "29505051112223",
            firstName = "محمود",
            lastName = "حسن",
            paymentProofOption = com.example.util.PaymentProofOption.DOCUMENTS,
        )
        assertTrue(usersStore.setPin("8765"))
        usersStore.saveUsers(listOf(localUser))
        repo.importLocalBackupPayload(
            payload = parsed,
            selection = BackupImportSelection(
                includeSettings = false,
                includeSnapshotsAndStats = false,
                includeVipData = false,
                includeReserveUsers = true,
                mode = BackupImportMode.MERGE,
            ),
        )
        assertTrue(usersStore.verifyPin("8765"))
        assertEquals(3, usersStore.loadUsers().size)

        // Unchecking includeReserveUsers leaves local users untouched.
        usersStore.saveUsers(listOf(localUser))
        repo.importLocalBackupPayload(
            payload = parsed,
            selection = BackupImportSelection(
                includeSettings = false,
                includeSnapshotsAndStats = false,
                includeVipData = false,
                includeReserveUsers = false,
                mode = BackupImportMode.REPLACE,
            ),
        )
        assertEquals(listOf(localUser), usersStore.loadUsers())

        // Legacy backup without reserveUsers preserves existing local users even in REPLACE mode.
        val legacyPayload = parsed.copy(reserveUsers = null, reserveUsersPin = null)
        repo.importLocalBackupPayload(
            payload = legacyPayload,
            selection = BackupImportSelection(mode = BackupImportMode.REPLACE),
        )
        assertEquals(listOf(localUser), usersStore.loadUsers())

        // Batch import combines oldest -> newest so newer edits override older entries by id/nationalId.
        val olderBatch = parsed.copy(
            exportedAtMs = 1_000L,
            reserveUsers = listOf(user1),
            reserveUsersPin = null,
        )
        val updatedUser1 = user1.copy(paymentProofOption = com.example.util.PaymentProofOption.DOCUMENTS)
        val newerBatch = parsed.copy(
            exportedAtMs = 2_000L,
            reserveUsers = listOf(updatedUser1, user2),
        )
        context.getSharedPreferences("red3_reserve_users_secure", Context.MODE_PRIVATE).edit().clear().commit()
        val batchSummary = repo.importMultipleBackupPayloads(
            payloads = listOf(newerBatch, olderBatch),
            selection = BackupImportSelection(mode = BackupImportMode.REPLACE),
        )
        assertEquals(2, batchSummary.reserveUsersCount)
        assertTrue(batchSummary.hasReserveUsersPin)
        assertTrue(usersStore.verifyPin("4321"))
        assertEquals(
            com.example.util.PaymentProofOption.DOCUMENTS,
            usersStore.loadUsers().first { it.id == "u-1" }.paymentProofOption,
        )

        context.getSharedPreferences("red3_reserve_users_secure", Context.MODE_PRIVATE).edit().clear().commit()
        db.close()
    }
}

