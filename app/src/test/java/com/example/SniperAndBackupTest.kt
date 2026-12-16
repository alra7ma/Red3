package com.example

import com.example.data.MonitorRepository
import com.example.model.AppThemeMode
import com.example.model.ChangeDirection
import com.example.model.CheckoutAutofillProfile
import com.example.model.CounterConfig
import com.example.model.CounterProfile
import com.example.model.CounterStats
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.util.BackupCustomCounter
import com.example.util.BackupSnapshot
import com.example.util.LocalBackupHelper
import com.example.util.LocalBackupPayload
import com.example.vip.VipArchivedRun
import com.example.vip.VipVaultEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SniperAndBackupTest {

    @Test
    fun `cooldown gating respects cooldown window and resets cleanly`() {
        assertTrue(MonitorRepository.isAlertAllowedByCooldown(lastAlertTimestampMs = null, nowMs = 50_000L, cooldownSeconds = 60))
        assertTrue(MonitorRepository.isAlertAllowedByCooldown(lastAlertTimestampMs = 49_000L, nowMs = 50_000L, cooldownSeconds = 0))
        assertFalse(MonitorRepository.isAlertAllowedByCooldown(lastAlertTimestampMs = 40_000L, nowMs = 99_999L, cooldownSeconds = 60))
        assertTrue(MonitorRepository.isAlertAllowedByCooldown(lastAlertTimestampMs = 40_000L, nowMs = 100_000L, cooldownSeconds = 60))
    }

    @Test
    fun `counter profile resolves per-counter overrides and defaults accurately`() {
        val customDefault = CounterProfile(
            key = "CUSTOM_1",
            preset = MonitorPreset.CUSTOM,
            title = "ساعة مصر",
            shortTitle = "مصر",
            url = "https://www.indexmundi.com/clocks/indicator/population/egypt",
            cssSelector = "#clock",
            isBuiltIn = false,
            includeInParallel = true,
        )
        assertEquals(60, customDefault.effectiveIntervalSeconds(60))
        assertEquals(1L, customDefault.effectiveMinAlertDelta)
        assertEquals(0, customDefault.effectiveCooldownSeconds)

        val customOverridden = customDefault.copy(
            config = CounterConfig(
                intervalSecondsOverride = 15,
                minAlertDelta = 500L,
                alertCooldownSeconds = 180,
            )
        )
        assertEquals(15, customOverridden.effectiveIntervalSeconds(60))
        assertEquals(500L, customOverridden.effectiveMinAlertDelta)
        assertEquals(180, customOverridden.effectiveCooldownSeconds)
    }

    @Test
    fun `local backup parse rejects blank input and constants remain consistent`() {
        assertNull(LocalBackupHelper.parse(""))
        assertNull(LocalBackupHelper.parse("   "))
        assertTrue(MonitorTarget.AVAILABLE_INTERVALS_SECONDS.contains(60))
        assertTrue(MonitorTarget.AVAILABLE_COOLDOWN_SECONDS.contains(180))
    }

    @Test
    fun `local backup payload distinguishes legacy vs full v3 and summarizes counts accurately`() {
        val basePayload = LocalBackupPayload(
            activeCounterKey = MonitorTarget.KEY_RED,
            intervalSeconds = 60,
            parallelMonitoringEnabled = false,
            parallelRedEnabled = true,
            parallelFlexEnabled = true,
            notifyOnIncrease = true,
            notifyOnDecrease = false,
            quietHoursEnabled = false,
            quietStartMinutes = 23 * 60,
            quietEndMinutes = 8 * 60,
            morningSummaryEnabled = true,
            soundEnabled = true,
            vibrationEnabled = true,
            showPersistentNotification = true,
            themeMode = AppThemeMode.SYSTEM,
            customCounters = listOf(
                BackupCustomCounter(
                    counterKey = "CUSTOM_1",
                    name = "مخصص",
                    url = "https://example.com",
                    cssSelector = "#c",
                    includeInParallel = true,
                )
            ),
            counterStats = mapOf(
                MonitorTarget.KEY_RED to CounterStats(lastKnownCount = 120L, totalChecksCount = 3),
                MonitorTarget.KEY_FLEX to CounterStats(),
            ),
            snapshots = listOf(
                BackupSnapshot(
                    monitorPreset = MonitorPreset.VODAFONE_RED,
                    counterKey = MonitorTarget.KEY_RED,
                    timestampMs = 1000L,
                    previousCount = null,
                    currentCount = 120L,
                    delta = 0L,
                    direction = ChangeDirection.BASELINE,
                    rawCounterText = "120",
                    extractionSource = "DOM",
                )
            ),
            checkoutProfiles = listOf(
                CheckoutAutofillProfile(id = "a", phoneNumber = "01012345678"),
                CheckoutAutofillProfile(id = "empty"),
            ),
            vipVaultEntries = listOf(VipVaultEntry(number = "01099998888")),
            vipArchivedRuns = listOf(
                VipArchivedRun(
                    id = "r1",
                    timestampMs = 2000L,
                    sourceTitle = "t",
                    sourceUrl = "https://example.com",
                    rawOccurrencesCount = 28,
                    uniqueCount = 28,
                    acceptedCount = 1,
                    group1Count = 1,
                    group2Count = 0,
                    group3Count = 0,
                    acceptedNumbers = listOf("01099998888"),
                    topGroup1Numbers = listOf("01099998888"),
                )
            ),
            version = 3,
        )

        assertTrue(basePayload.isFullBackup)
        assertFalse(basePayload.copy(version = 2).isFullBackup)
        assertFalse(basePayload.copy(version = 1).isFullBackup)

        val summary = basePayload.summarize()
        assertEquals(1, summary.customCountersCount)
        assertEquals(1, summary.snapshotsCount)
        assertEquals(1, summary.statsCountersCount)
        assertEquals(1, summary.vipVaultCount)
        assertEquals(1, summary.vipArchivedRunsCount)
        assertEquals(1, summary.checkoutProfilesCount)
    }
}
