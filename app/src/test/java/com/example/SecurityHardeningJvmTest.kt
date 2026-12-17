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
    fun `unified sudden increase threshold is 10 and max chart zoom is 1000x`() {
        assertEquals(10, MonitorTarget.INCREASE_ALERT_MIN_DELTA)
        assertEquals(1000f, ChartZoomViewport.MAX_ZOOM, 0.001f)
        val maxZoomed = ChartZoomViewport().zoomedBy(5000f, 0.5f)
        assertEquals(1000f, maxZoomed.safeZoom, 0.01f)
        assertEquals("1000×", maxZoomed.formattedScale())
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
        assertEquals("منذ الآن", TimeFormatter.formatArabicRelativeTime(now - 20_000L, now))
        assertEquals("منذ ٥ دقائق", TimeFormatter.formatArabicRelativeTime(now - 5 * 60_000L, now))
        assertEquals("منذ ٣ ساعات", TimeFormatter.formatArabicRelativeTime(now - 3 * 3_600_000L, now))
        assertEquals("منذ ١ يوم", TimeFormatter.formatArabicRelativeTime(now - 1 * 86_400_000L, now))
        assertEquals("منذ ٣٠ يوم", TimeFormatter.formatArabicRelativeTime(now - 30 * 86_400_000L, now))
        assertEquals("منذ شهر", TimeFormatter.formatArabicRelativeTime(now - 31 * 86_400_000L, now))
        assertEquals("منذ ١١ شهر", TimeFormatter.formatArabicRelativeTime(now - 335 * 86_400_000L, now))
        assertEquals("منذ سنة", TimeFormatter.formatArabicRelativeTime(now - 370 * 86_400_000L, now))

        val dayMonthTime = TimeFormatter.formatArabicDayMonthTime12hSec(now)
        assertTrue(dayMonthTime.contains(" - "))
        assertTrue(dayMonthTime.endsWith("ص") || dayMonthTime.endsWith("م"))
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
            includeCustomCounters = false,
            includeSnapshotsAndStats = false,
            includeVipData = false,
            mode = BackupImportMode.MERGE,
        )
        assertFalse(emptySelection.hasAnySelected)
        assertTrue(BackupImportSelection().hasAnySelected)
    }
}
