package com.example

import com.example.data.MonitorRepository
import com.example.data.local.MonitorSnapshotEntity
import com.example.model.ChangeDirection
import com.example.model.MonitorPreferences
import com.example.model.MonitorPreset
import com.example.ui.components.DropHeatmapCalculator
import com.example.vip.VipBatchScrollScript
import com.example.vip.VipTab
import com.example.vip.VipVaultEntry
import com.example.vip.VipVaultSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class SmartFeaturesTest {

    @Test
    fun `drop heatmap groups positive jumps by hour and selects peak golden hour`() {
        val zone = ZoneId.of("Africa/Cairo")
        val h14 = ZonedDateTime.of(2026, 12, 4, 14, 15, 0, 0, zone).toInstant().toEpochMilli()
        val h14b = ZonedDateTime.of(2026, 12, 4, 14, 45, 0, 0, zone).toInstant().toEpochMilli()
        val h09 = ZonedDateTime.of(2026, 12, 4, 9, 10, 0, 0, zone).toInstant().toEpochMilli()
        val h22 = ZonedDateTime.of(2026, 12, 4, 22, 5, 0, 0, zone).toInstant().toEpochMilli()

        val snapshots = listOf(
            MonitorSnapshotEntity(
                id = 1,
                monitorPreset = MonitorPreset.VODAFONE_RED,
                counterKey = "VODAFONE_RED",
                timestampMs = h14,
                previousCount = 100,
                currentCount = 120,
                delta = 20,
                direction = ChangeDirection.INCREASED,
                rawCounterText = "120",
                extractionSource = "JS",
            ),
            MonitorSnapshotEntity(
                id = 2,
                monitorPreset = MonitorPreset.VODAFONE_RED,
                counterKey = "VODAFONE_RED",
                timestampMs = h14b,
                previousCount = 120,
                currentCount = 135,
                delta = 15,
                direction = ChangeDirection.INCREASED,
                rawCounterText = "135",
                extractionSource = "JS",
            ),
            MonitorSnapshotEntity(
                id = 3,
                monitorPreset = MonitorPreset.VODAFONE_RED,
                counterKey = "VODAFONE_RED",
                timestampMs = h09,
                previousCount = 90,
                currentCount = 100,
                delta = 10,
                direction = ChangeDirection.INCREASED,
                rawCounterText = "100",
                extractionSource = "JS",
            ),
            // Decreased and unchanged snapshots must be excluded from drop heatmap
            MonitorSnapshotEntity(
                id = 4,
                monitorPreset = MonitorPreset.VODAFONE_RED,
                counterKey = "VODAFONE_RED",
                timestampMs = h22,
                previousCount = 150,
                currentCount = 100,
                delta = -50,
                direction = ChangeDirection.DECREASED,
                rawCounterText = "100",
                extractionSource = "JS",
            ),
        )

        val summary = DropHeatmapCalculator.compute(snapshots, zoneId = zone)
        assertEquals(24, summary.buckets.size)
        assertEquals(3, summary.totalJumps)
        assertEquals(45L, summary.totalAdded)
        assertEquals(35L, summary.maxTotalDelta)

        val peak = requireNotNull(summary.peakHourBucket)
        assertEquals(14, peak.hour)
        assertEquals(2, peak.jumpCount)
        assertEquals(35L, peak.totalDelta)
        assertEquals("2م", peak.label12h)
        assertEquals("14", peak.label24h)
        assertEquals(0, summary.buckets[22].jumpCount)
    }

    @Test
    fun `drop heatmap returns null peak when no positive jumps exist`() {
        val summary = DropHeatmapCalculator.compute(emptyList())
        assertEquals(24, summary.buckets.size)
        assertEquals(0, summary.totalJumps)
        assertEquals(0L, summary.totalAdded)
        assertNull(summary.peakHourBucket)
    }

    @Test
    fun `flash drop rule enforces enabled state increase direction and min delta threshold`() {
        val enabledPrefs = MonitorPreferences(flashDropAlertEnabled = true, flashDropMinDelta = 15L)
        val disabledPrefs = MonitorPreferences(flashDropAlertEnabled = false, flashDropMinDelta = 15L)

        assertFalse(MonitorRepository.shouldTriggerFlashDrop(enabledPrefs, previousCount = null, direction = ChangeDirection.INCREASED, delta = 30L))
        assertFalse(MonitorRepository.shouldTriggerFlashDrop(enabledPrefs, previousCount = 100L, direction = ChangeDirection.DECREASED, delta = 30L))
        assertFalse(MonitorRepository.shouldTriggerFlashDrop(enabledPrefs, previousCount = 100L, direction = ChangeDirection.INCREASED, delta = 14L))
        assertTrue(MonitorRepository.shouldTriggerFlashDrop(enabledPrefs, previousCount = 100L, direction = ChangeDirection.INCREASED, delta = 15L))
        assertTrue(MonitorRepository.shouldTriggerFlashDrop(enabledPrefs, previousCount = 100L, direction = ChangeDirection.INCREASED, delta = 42L))
        assertFalse(MonitorRepository.shouldTriggerFlashDrop(disabledPrefs, previousCount = 100L, direction = ChangeDirection.INCREASED, delta = 42L))
    }

    @Test
    fun `adaptive turbo scroll script includes dynamic throttle and speed telemetry`() {
        val js = VipBatchScrollScript.buildBatch28ScrollJs(targetCount = 280L)
        assertTrue(js.contains("computeAdaptiveThrottleMs"))
        assertTrue(js.contains("updateSpeedMetrics"))
        assertTrue(js.contains("rollingLatencyMs"))
        assertTrue(js.contains("window.__vipTargetCount = 280"))
    }

    @Test
    fun `vip tab enum includes permanent vault and serializer rejects empty payload safely`() {
        assertTrue(VipTab.entries.contains(VipTab.VAULT))
        assertEquals("الخزنة", VipTab.VAULT.arabicTitle)
        assertTrue(VipVaultSerializer.parse("").isEmpty())
        assertTrue(VipVaultSerializer.parse("   ").isEmpty())
        val entry = VipVaultEntry(number = "01000012345", note = "عميل VIP")
        assertEquals("01000012345", entry.number)
    }
}
