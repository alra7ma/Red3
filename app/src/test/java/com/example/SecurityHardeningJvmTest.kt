package com.example

import com.example.data.local.MonitorSnapshotEntity
import com.example.model.ChangeDirection
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.ui.components.ChartTimeWindow
import com.example.ui.components.ChartZoomViewport
import com.example.ui.components.CustomChartFilter
import com.example.ui.components.CustomChartFilterUnit
import com.example.ui.components.computeTelemetryChartPointsCount
import com.example.util.BackupImportMode
import com.example.util.BackupImportSelection
import com.example.util.SecurePrefsCrypto
import com.example.util.TimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityHardeningJvmTest {

    @Test
    fun `secure prefs crypto safely handles blanks legacy json and corrupted ciphertext`() {
        assertEquals("", SecurePrefsCrypto.encrypt(""))
        assertEquals("", SecurePrefsCrypto.decrypt(""))
        assertEquals(SecurePrefsCrypto.DecryptResult.Empty, SecurePrefsCrypto.decryptDetailed(""))
        assertEquals(SecurePrefsCrypto.DecryptResult.Empty, SecurePrefsCrypto.decryptDetailed("   "))

        val legacyJson = """[{"id":"default","fullName":"Ali"}]"""
        assertEquals(legacyJson, SecurePrefsCrypto.decrypt(legacyJson))
        assertEquals(
            SecurePrefsCrypto.DecryptResult.LegacyPlaintext(legacyJson),
            SecurePrefsCrypto.decryptDetailed(legacyJson),
        )

        assertEquals("", SecurePrefsCrypto.decrypt("enc_gcm_v1:not_valid_base64!!!"))
        assertEquals(
            SecurePrefsCrypto.DecryptResult.Failure,
            SecurePrefsCrypto.decryptDetailed("enc_gcm_v1:not_valid_base64!!!"),
        )
        assertEquals(
            SecurePrefsCrypto.DecryptResult.Failure,
            SecurePrefsCrypto.decryptDetailed("enc_gcm_v1:AAAA"),
        )
    }

    @Test
    fun `unified sudden increase threshold is 10 and max chart zoom is 100000x`() {
        assertEquals(10, MonitorTarget.INCREASE_ALERT_MIN_DELTA)
        assertEquals(100000f, ChartZoomViewport.MAX_ZOOM, 0.001f)
        val maxZoomed = ChartZoomViewport().zoomedBy(500000f, 0.5f)
        assertEquals(100000f, maxZoomed.safeZoom, 0.01f)
        assertEquals("100000×", maxZoomed.formattedScale())
    }

    @Test
    fun `gradual zoom steps smoothly increase from 1x and return cleanly to 1x`() {
        var viewport = ChartZoomViewport()
        assertFalse(viewport.isZoomed)

        repeat(15) {
            val prev = viewport.safeZoom
            viewport = viewport.zoomedBy(1.05f, 0.5f)
            assertTrue(viewport.safeZoom > prev)
        }
        assertTrue(viewport.isZoomed)
        assertTrue(viewport.safeZoom > 2.0f)

        repeat(20) {
            viewport = viewport.zoomedBy(1f / 1.05f, 0.5f)
        }
        assertFalse(viewport.isZoomed)
        assertEquals(ChartZoomViewport.MIN_ZOOM, viewport.safeZoom, 0.001f)
    }

    @Test
    fun `arabic relative time and snapshot timestamp formatting follow exact rules`() {
        val now = 1_700_000_000_000L
        assertEquals("الآن", TimeFormatter.formatArabicRelativeTime(now - 20_000L, now))
        assertEquals("منذ 5 دقائق", TimeFormatter.formatArabicRelativeTime(now - 5 * 60_000L, now))
        assertEquals("منذ 3 ساعات", TimeFormatter.formatArabicRelativeTime(now - 3 * 3_600_000L, now))
        assertEquals("منذ 1 يوم", TimeFormatter.formatArabicRelativeTime(now - 1 * 86_400_000L, now))
        assertEquals("منذ 30 يوم", TimeFormatter.formatArabicRelativeTime(now - 30 * 86_400_000L, now))
        assertEquals("منذ شهر", TimeFormatter.formatArabicRelativeTime(now - 31 * 86_400_000L, now))
        assertEquals("منذ 11 شهر", TimeFormatter.formatArabicRelativeTime(now - 335 * 86_400_000L, now))
        assertEquals("منذ سنة", TimeFormatter.formatArabicRelativeTime(now - 370 * 86_400_000L, now))

        val dayMonthTime = TimeFormatter.formatArabicDayMonthTime12hSec(now)
        assertTrue(dayMonthTime.contains(" - "))
        assertTrue(dayMonthTime.endsWith("ص") || dayMonthTime.endsWith("م"))

        val calPm = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.MAY, 31, 12, 34, 56)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        assertEquals(
            "5/31 - 12:34:56م",
            TimeFormatter.formatArabicNumericMonthDayTime12hSec(calPm.timeInMillis),
        )
        val calAm = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.MAY, 31, 0, 55, 32)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        assertEquals(
            "12:55:32ص",
            TimeFormatter.formatArabicTime12hSec(calAm.timeInMillis),
        )

        val jan1 = java.util.Calendar.getInstance().apply {
            set(2027, java.util.Calendar.JANUARY, 1, 0, 5, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val dec31 = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 31, 23, 55, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val dec30 = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 30, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val dec29 = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 29, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        assertEquals("اليوم", TimeFormatter.formatArabicDayLabelOrMonth(jan1.timeInMillis, jan1.timeInMillis))
        assertEquals("أمس", TimeFormatter.formatArabicDayLabelOrMonth(dec31.timeInMillis, jan1.timeInMillis))
        assertEquals("أول أمس", TimeFormatter.formatArabicDayLabelOrMonth(dec30.timeInMillis, jan1.timeInMillis))
        assertEquals("29 ديسمبر", TimeFormatter.formatArabicDayLabelOrMonth(dec29.timeInMillis, jan1.timeInMillis))
    }

    @Test
    fun `custom chart filter counts valid non zero points across days hours and readings`() {
        val base = 1_700_000_000_000L
        val snapshots = listOf(
            MonitorSnapshotEntity(
                id = 1,
                monitorPreset = MonitorPreset.VODAFONE_RED,
                counterKey = MonitorTarget.KEY_RED,
                timestampMs = base - 50 * 3_600_000L,
                previousCount = null,
                currentCount = 100L,
                delta = 0L,
                direction = ChangeDirection.BASELINE,
                rawCounterText = "100",
                extractionSource = "DOM",
            ),
            MonitorSnapshotEntity(
                id = 2,
                monitorPreset = MonitorPreset.VODAFONE_RED,
                counterKey = MonitorTarget.KEY_RED,
                timestampMs = base - 3 * 3_600_000L,
                previousCount = 100L,
                currentCount = 0L, // zero readings excluded from chart
                delta = 0L,
                direction = ChangeDirection.ERROR,
                rawCounterText = "0",
                extractionSource = "DOM",
            ),
            MonitorSnapshotEntity(
                id = 3,
                monitorPreset = MonitorPreset.VODAFONE_RED,
                counterKey = MonitorTarget.KEY_RED,
                timestampMs = base - 2 * 3_600_000L,
                previousCount = 100L,
                currentCount = 120L,
                delta = 20L,
                direction = ChangeDirection.INCREASED,
                rawCounterText = "120",
                extractionSource = "DOM",
            ),
            MonitorSnapshotEntity(
                id = 4,
                monitorPreset = MonitorPreset.VODAFONE_RED,
                counterKey = MonitorTarget.KEY_RED,
                timestampMs = base - 1 * 3_600_000L,
                previousCount = 120L,
                currentCount = 115L,
                delta = -5L,
                direction = ChangeDirection.DECREASED,
                rawCounterText = "115",
                extractionSource = "DOM",
            ),
        )

        assertEquals(
            3,
            computeTelemetryChartPointsCount(
                points = snapshots,
                window = ChartTimeWindow.ALL,
                nowMs = base,
            ),
        )
        assertEquals(
            2,
            computeTelemetryChartPointsCount(
                points = snapshots,
                window = ChartTimeWindow.CUSTOM,
                customFilter = CustomChartFilter(CustomChartFilterUnit.READINGS, 2),
                nowMs = base,
            ),
        )
        assertEquals(
            3,
            computeTelemetryChartPointsCount(
                points = snapshots,
                window = ChartTimeWindow.CUSTOM,
                customFilter = CustomChartFilter(CustomChartFilterUnit.DAYS, 1),
                nowMs = base,
            ),
        )

        val emptySelection = BackupImportSelection(
            includeSettings = false,
            includeSnapshotsAndStats = false,
            includeVipData = false,
            includeReserveUsers = false,
            mode = BackupImportMode.MERGE,
        )
        assertFalse(emptySelection.hasAnySelected)
        assertTrue(emptySelection.copy(includeReserveUsers = true).hasAnySelected)
        assertTrue(BackupImportSelection().hasAnySelected)
    }

    @Test
    fun `status notification ids are isolated and deterministic per counter key`() {
        val redId = com.example.notifications.NotificationHelper.statusNotificationIdFor(MonitorTarget.KEY_RED)
        val flexId = com.example.notifications.NotificationHelper.statusNotificationIdFor(MonitorTarget.KEY_FLEX)

        assertEquals(1010, redId)
        assertEquals(1011, flexId)
        assertTrue(redId != flexId)
        assertTrue(
            com.example.notifications.NotificationHelper.STATUS_NOTIFICATION_ID !in
                setOf(redId, flexId)
        )
    }

    @Test
    fun `runtime state tracks per counter checking and next check timestamps independently`() {
        val runtime = com.example.model.LiveMonitorRuntimeState(
            isServiceRunning = true,
            runningCounterKeys = setOf(MonitorTarget.KEY_RED, MonitorTarget.KEY_FLEX),
            checkingCounterKeys = setOf(MonitorTarget.KEY_FLEX),
            nextCheckTimestampByCounter = mapOf(
                MonitorTarget.KEY_RED to 1_700_000_120_000L,
                MonitorTarget.KEY_FLEX to 1_700_000_060_000L,
            ),
        )
        assertFalse(runtime.isCounterChecking(MonitorTarget.KEY_RED))
        assertTrue(runtime.isCounterChecking(MonitorTarget.KEY_FLEX))
        assertEquals(1_700_000_120_000L, runtime.nextCheckFor(MonitorTarget.KEY_RED))
        assertEquals(1_700_000_060_000L, runtime.nextCheckFor(MonitorTarget.KEY_FLEX))
        assertEquals(null, runtime.nextCheckFor("UNKNOWN"))
    }

    @Test
    fun `counter profiles and preferences track monitoring state independently per counter`() {
        val redProfile = com.example.model.CounterProfile(
            key = MonitorTarget.KEY_RED,
            preset = MonitorPreset.VODAFONE_RED,
            title = "فودافون ريد",
            shortTitle = "ريد",
            url = MonitorTarget.RED_URL,
            cssSelector = MonitorTarget.RED_COUNTER_SELECTOR,
            isMonitoringEnabled = false,
        )
        val flexProfile = com.example.model.CounterProfile(
            key = MonitorTarget.KEY_FLEX,
            preset = MonitorPreset.VODAFONE_FLEX,
            title = "فودافون فليكس",
            shortTitle = "فليكس",
            url = MonitorTarget.FLEX_URL,
            cssSelector = "",
            isMonitoringEnabled = true,
        )
        val prefs = com.example.model.MonitorPreferences(
            activeCounterKey = MonitorTarget.KEY_RED,
            isMonitoringEnabled = redProfile.isMonitoringEnabled,
            anyMonitoringEnabled = redProfile.isMonitoringEnabled || flexProfile.isMonitoringEnabled,
        )
        assertFalse(redProfile.isMonitoringEnabled)
        assertTrue(flexProfile.isMonitoringEnabled)
        assertFalse(prefs.isMonitoringEnabled)
        assertTrue(prefs.anyMonitoringEnabled)
    }
}
