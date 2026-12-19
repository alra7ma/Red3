package com.example

import com.example.data.MonitorRepository
import com.example.model.AppThemeMode
import com.example.model.ChangeDirection
import com.example.model.CounterConfig
import com.example.model.CounterProfile
import com.example.model.CounterStats
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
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
        val flexDefault = CounterProfile(
            key = MonitorTarget.KEY_FLEX,
            preset = MonitorPreset.VODAFONE_FLEX,
            title = "فودافون فليكس",
            shortTitle = "فليكس",
            url = MonitorTarget.FLEX_URL,
            cssSelector = "",
        )
        assertEquals(3600, flexDefault.effectiveIntervalSeconds(60))
        assertEquals(MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong(), flexDefault.effectiveMinAlertDelta)
        assertEquals(0, flexDefault.effectiveCooldownSeconds)

        val flexOverridden = flexDefault.copy(
            config = CounterConfig(
                intervalSecondsOverride = 15,
                alertCooldownSeconds = 180,
            )
        )
        assertEquals(3600, flexOverridden.effectiveIntervalSeconds(60))
        assertEquals(MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong(), flexOverridden.effectiveMinAlertDelta)
        assertEquals(0, flexOverridden.effectiveCooldownSeconds)

        val redOverridden = flexDefault.copy(
            key = MonitorTarget.KEY_RED,
            preset = MonitorPreset.VODAFONE_RED,
            config = CounterConfig(intervalSecondsOverride = 21_600),
        )
        assertEquals(3600, redOverridden.effectiveIntervalSeconds(60))
    }

    @Test
    fun `local backup parse rejects blank input and constants remain consistent`() {
        assertNull(LocalBackupHelper.parse(""))
        assertNull(LocalBackupHelper.parse("   "))
        assertEquals(listOf(60, 180, 300, 900, 3600, 21_600, 86_400), MonitorTarget.AVAILABLE_INTERVALS_SECONDS)
        assertEquals(listOf(60, 180, 300, 900, 3600), MonitorTarget.RED_INTERVALS_SECONDS)
        assertEquals(listOf(3600, 21_600, 86_400), MonitorTarget.FLEX_INTERVALS_SECONDS)
    }

    @Test
    fun `local backup payload distinguishes legacy vs full v3 and summarizes counts accurately`() {
        val basePayload = LocalBackupPayload(
            activeCounterKey = MonitorTarget.KEY_RED,
            intervalSeconds = 60,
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
            vipVaultEntries = listOf(VipVaultEntry(number = "01099998888")),
            vipArchivedRuns = listOf(
                VipArchivedRun(
                    id = "r1",
                    timestampMs = 2000L,
                    sourceTitle = "t",
                    sourceUrl = MonitorTarget.RED_URL,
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
            version = LocalBackupHelper.BACKUP_VERSION,
        )

        assertTrue(basePayload.isFullBackup)
        assertTrue(basePayload.copy(version = 3).isFullBackup)
        assertFalse(basePayload.copy(version = 2).isFullBackup)
        assertFalse(basePayload.copy(version = 1).isFullBackup)

        val summary = basePayload.summarize()
        assertEquals(1, summary.snapshotsCount)
        assertEquals(1, summary.statsCountersCount)
        assertEquals(1, summary.vipVaultCount)
        assertEquals(1, summary.vipArchivedRunsCount)
    }
}
