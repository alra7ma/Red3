package com.example

import com.example.data.MonitorRepository
import com.example.data.local.MonitorSnapshotEntity
import com.example.data.web.VodafoneCounterScript
import com.example.model.AppThemePalette
import com.example.model.ChangeDirection
import com.example.model.MonitorPreferences
import com.example.model.MonitorPreset
import com.example.util.DropCadenceAnalyzer
import com.example.util.LocalBackupHelper
import com.example.vip.PatternId
import com.example.vip.SpecAnalyzer
import com.example.vip.VipArchivedRun
import com.example.vip.VipBatchScrollScript
import com.example.vip.VipMetricsCalculator
import com.example.vip.VipRunArchiveSerializer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LegendaryFeaturesTest {

    @Test
    fun `extended family sequences detect +100 and +1000 chains`() {
        val accepted = listOf(
            "01010001000",
            "01010001100",
            "01010001200",
            "01020000000",
            "01020001000",
        )
        val seqs = VipMetricsCalculator.computeExtendedFamilySequences(accepted)
        val step100 = seqs.firstOrNull { it.step == 100L }
        val step1000 = seqs.firstOrNull { it.step == 1000L }
        assertNotNull(step100)
        assertEquals(3, step100!!.length)
        assertNotNull(step1000)
        assertEquals(2, step1000!!.length)
    }

    @Test
    fun `family step buckets separate chains and pairs and exclude chain numbers from all pairs`() {
        val accepted = listOf(
            // +1 chain of 3
            "01010001001",
            "01010001002",
            "01010001003",
            // Would form a +10 pair with 01010001002 (must be excluded because 01010001002 is in a chain!)
            "01010001012",
            // Standalone +1 pair
            "01020002010",
            "01020002011",
            // Standalone +10 pair
            "01030003010",
            "01030003020",
            // +10 chain of 3
            "01040004010",
            "01040004020",
            "01040004030",
            // Would form a +100 pair with 01040004030 (must be excluded!)
            "01040004130",
            // Standalone +100 pair
            "01050005100",
            "01050005200",
            // +100 chain of 3
            "01060006100",
            "01060006200",
            "01060006300",
            // Would form a +1000 pair with 01060006300 (must be excluded!)
            "01060007300",
            // Standalone +1000 pair
            "01070000000",
            "01070001000",
            // +1000 chain of 3
            "01080000000",
            "01080001000",
            "01080002000",
        )

        val buckets = VipMetricsCalculator.computeFamilyStepBuckets(accepted)
        assertEquals(listOf(1L, 10L, 100L, 1000L), buckets.keys.toList())

        val b1 = buckets.getValue(1L)
        assertEquals(1, b1.chains.size)
        assertEquals(listOf("01010001001", "01010001002", "01010001003"), b1.chains.first().numbers)
        assertEquals(1, b1.pairs.size)
        assertEquals(listOf("01020002010", "01020002011"), b1.pairs.first().numbers)

        val b10 = buckets.getValue(10L)
        assertEquals(1, b10.chains.size)
        assertEquals(listOf("01040004010", "01040004020", "01040004030"), b10.chains.first().numbers)
        assertEquals(1, b10.pairs.size)
        assertEquals(listOf("01030003010", "01030003020"), b10.pairs.first().numbers)

        val b100 = buckets.getValue(100L)
        assertEquals(1, b100.chains.size)
        assertEquals(listOf("01060006100", "01060006200", "01060006300"), b100.chains.first().numbers)
        assertEquals(1, b100.pairs.size)
        assertEquals(listOf("01050005100", "01050005200"), b100.pairs.first().numbers)

        val b1000 = buckets.getValue(1000L)
        assertEquals(1, b1000.chains.size)
        assertEquals(listOf("01080000000", "01080001000", "01080002000"), b1000.chains.first().numbers)
        assertEquals(1, b1000.pairs.size)
        assertEquals(listOf("01070000000", "01070001000"), b1000.pairs.first().numbers)

        // Strict disjointness: NO chain number appears in ANY pair across ALL steps
        val allChainNums = buckets.values.flatMap { it.chains }.flatMap { it.numbers }.toSet()
        val allPairNums = buckets.values.flatMap { it.pairs }.flatMap { it.numbers }.toSet()
        assertTrue(allChainNums.intersect(allPairNums).isEmpty())
    }

    @Test
    fun `archive serializer round-trips runs and computes new-drop diff radar`() {
        val run1 = VipArchivedRun(
            id = "r1",
            timestampMs = 1_700_000_000_000L,
            sourceTitle = "فودافون ريد",
            sourceUrl = "https://eshop.vodafone.com.eg/en/lines/red/numbers",
            rawOccurrencesCount = 120,
            uniqueCount = 100,
            acceptedCount = 2,
            group1Count = 1,
            group2Count = 1,
            group3Count = 0,
            acceptedNumbers = listOf("01000007777", "01011223344"),
            topGroup1Numbers = listOf("01000007777"),
            isAutoSnapshot = true,
        )
        val json = VipRunArchiveSerializer.encodeList(listOf(run1))
        val decoded = VipRunArchiveSerializer.decodeList(json)
        assertEquals(1, decoded.size)
        assertEquals("r1", decoded[0].id)
        assertTrue(decoded[0].isAutoSnapshot)
        assertEquals(listOf("01000007777", "01011223344"), decoded[0].acceptedNumbers)

        val diff = VipRunArchiveSerializer.computeNewDropSet(
            currentAccepted = setOf("01000007777", "01099990000"),
            previousAccepted = decoded[0].acceptedNumbers.toSet(),
        )
        assertEquals(setOf("01099990000"), diff)
    }

    @Test
    fun `merged archive summary deduplicates accepted and unique numbers and handles legacy runs`() {
        val runA = VipArchivedRun(
            id = "a",
            timestampMs = 1_700_000_000_000L,
            sourceTitle = "فودافون ريد",
            sourceUrl = "https://eshop.vodafone.com.eg/en/lines/red/numbers",
            rawOccurrencesCount = 50,
            uniqueCount = 3,
            acceptedCount = 2,
            group1Count = 1,
            group2Count = 1,
            group3Count = 0,
            acceptedNumbers = listOf("01000007777", "01011223344"),
            topGroup1Numbers = listOf("01000007777"),
            uniqueNumbers = listOf("01000007777", "01011223344", "01012345678"),
        )
        val runB = VipArchivedRun(
            id = "b",
            timestampMs = 1_700_000_060_000L,
            sourceTitle = "فودافون ريد",
            sourceUrl = "https://eshop.vodafone.com.eg/en/lines/red/numbers",
            rawOccurrencesCount = 60,
            uniqueCount = 3,
            acceptedCount = 2,
            group1Count = 0,
            group2Count = 2,
            group3Count = 0,
            acceptedNumbers = listOf("01011223344", "01099990000"),
            topGroup1Numbers = emptyList(),
            uniqueNumbers = listOf("01011223344", "01099990000", "01087654321"),
        )

        val encoded = VipRunArchiveSerializer.encodeList(listOf(runA, runB))
        val decoded = VipRunArchiveSerializer.decodeList(encoded)
        val completeSummary = VipRunArchiveSerializer.buildMergedRunSummary(decoded)!!
        assertTrue(completeSummary.hasCompleteUniqueLists)
        assertEquals(VipRunArchiveSerializer.ALL_RUNS_MERGED_ID, completeSummary.mergedRun.id)
        assertEquals(3, completeSummary.mergedRun.acceptedCount)
        assertEquals(5, completeSummary.mergedRun.uniqueCount)
        assertEquals(
            setOf("01000007777", "01011223344", "01099990000"),
            completeSummary.mergedRun.acceptedNumbers.toSet(),
        )

        val legacyRun = runA.copy(id = "legacy", uniqueCount = 993, uniqueNumbers = emptyList())
        val mixedSummary = VipRunArchiveSerializer.buildMergedRunSummary(listOf(legacyRun, runB))!!
        assertEquals(false, mixedSummary.hasCompleteUniqueLists)
        assertEquals(3, mixedSummary.mergedRun.acceptedCount)
        assertEquals(993, mixedSummary.mergedRun.uniqueCount)
    }

    @Test
    fun `drop cadence analyzer predicts median next drop and detects recurring minutes`() {
        val baseCal = Calendar.getInstance().apply {
            set(Calendar.MINUTE, 15)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val t1 = baseCal.timeInMillis - 60 * 60_000L // :15
        val t2 = t1 + 15 * 60_000L // :30
        val t3 = t2 + 15 * 60_000L // :45
        val t4 = t3 + 15 * 60_000L // :00
        val t5 = t4 + 15 * 60_000L // :15 again

        val snapshots = listOf(t1, t2, t3, t4, t5).mapIndexed { idx, ts ->
            MonitorSnapshotEntity(
                id = idx.toLong() + 1L,
                monitorPreset = MonitorPreset.VODAFONE_RED,
                counterKey = "VODAFONE_RED",
                timestampMs = ts,
                previousCount = 100L + idx * 60L,
                currentCount = 160L + idx * 60L,
                delta = 60L,
                direction = ChangeDirection.INCREASED,
                rawCounterText = "${160 + idx * 60}",
                extractionSource = "JS",
            )
        }

        val smallOnly = listOf(1L, 2L, 3L, 4L, 5L, 9L).mapIndexed { idx, d ->
            MonitorSnapshotEntity(
                id = 100L + idx,
                monitorPreset = MonitorPreset.VODAFONE_RED,
                counterKey = "VODAFONE_RED",
                timestampMs = t1 + idx * 60_000L,
                previousCount = 100L,
                currentCount = 100L + d,
                delta = d,
                direction = ChangeDirection.INCREASED,
                rawCounterText = "${100 + d}",
                extractionSource = "JS",
            )
        }
        assertEquals(0, DropCadenceAnalyzer.analyze(smallOnly, nowMs = t5 + 60_000L).totalIncreaseDrops)

        val thresholdIncluded = listOf(
            MonitorSnapshotEntity(
                id = 200L,
                monitorPreset = MonitorPreset.VODAFONE_RED,
                counterKey = "VODAFONE_RED",
                timestampMs = t1,
                previousCount = 100L,
                currentCount = 110L,
                delta = 10L,
                direction = ChangeDirection.INCREASED,
                rawCounterText = "110",
                extractionSource = "JS",
            )
        )
        assertEquals(1, DropCadenceAnalyzer.analyze(thresholdIncluded, nowMs = t5 + 60_000L).totalIncreaseDrops)

        val report = DropCadenceAnalyzer.analyze(snapshots, nowMs = t5 + 60_000L)
        assertTrue(report.hasPrediction)
        assertEquals(15 * 60_000L, report.medianGapMs)
        assertEquals(t5 + 15 * 60_000L, report.predictedNextDropMs)
        assertEquals(15, report.topRecurringMinutes.first().minuteOfHour)
        assertEquals(2, report.topRecurringMinutes.first().count)
        assertTrue(report.confidenceScore >= 60)
    }

    @Test
    fun `parallel spec analyzer emits telemetry and matches baseline sequential results`() = runTest {
        val html = buildString {
            for (i in 0 until 60) {
                val suffix = (1000 + i).toString().padStart(4, '0')
                append("<p>0100000").append(suffix).append("</p>\n")
            }
        }
        var lastTelemetryCount = 0
        val fastResult = SpecAnalyzer.analyzeHtmlFast(html) { telemetry ->
            lastTelemetryCount = telemetry.analyzedCount
        }
        val seqResult = SpecAnalyzer.analyzeHtml(html)
        assertEquals(60, lastTelemetryCount)
        assertEquals(seqResult.acceptedCount, fastResult.acceptedCount)
        assertEquals(seqResult.analyzedNumbers.map { it.number }, fastResult.analyzedNumbers.map { it.number })
    }

    @Test
    fun `lite pool script, live highlighter js, and backup palette round-trip work`() {
        val liteJs = VipBatchScrollScript.buildBatch28ScrollJs(targetCount = 100L, liteMode = true)
        assertTrue(liteJs.contains("var isLiteMode = true"))
        assertTrue(liteJs.contains("__vip_fast_scroll_style"))
        assertTrue(liteJs.contains("img, svg, video, picture { visibility: hidden !important; }"))

        val collectJs = VodafoneCounterScript.buildCollectParagraphsForVipJs()
        assertTrue(collectJs.contains("querySelectorAll('p')"))

        val prefs = MonitorPreferences(
            themePalette = AppThemePalette.ROYAL_GOLD,
            autoVipSnapshotOnDropEnabled = true,
        )
        val json = LocalBackupHelper.serialize(
            prefs = prefs,
            counterConfigs = emptyMap(),
        )
        val parsed = LocalBackupHelper.parse(json)
        assertNotNull(parsed)
        assertEquals(AppThemePalette.CARBON_DARK, parsed!!.themePalette)
        assertTrue(parsed.autoVipSnapshotOnDropEnabled)
    }
}
