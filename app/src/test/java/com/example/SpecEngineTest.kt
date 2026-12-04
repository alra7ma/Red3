package com.example

import com.example.vip.AcceptanceStatus
import com.example.vip.ClassificationGroup
import com.example.vip.ClassificationRule
import com.example.vip.ExtractionMode
import com.example.vip.HtmlParagraphExtractor
import com.example.vip.PatternId
import com.example.vip.ReferenceRepository
import com.example.vip.ReferenceUnitCategory
import com.example.vip.SpecAnalyzer
import com.example.vip.VipBatchScrollScript
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpecEngineTest {

    @Test
    fun referenceRepositoryHasExact98UnitsAndCategories() {
        val units = ReferenceRepository.allUnits
        assertEquals(98, units.size)
        assertEquals(98, units.map { it.code }.toSet().size)

        val byCategory = units.groupBy { it.category }
        assertEquals(3, byCategory[ReferenceUnitCategory.SPECIAL]?.size)
        assertEquals(10, byCategory[ReferenceUnitCategory.SINGLE]?.size)
        assertEquals(27, byCategory[ReferenceUnitCategory.DOUBLE]?.size)
        assertEquals(19, byCategory[ReferenceUnitCategory.TRIPLE]?.size)
        assertEquals(19, byCategory[ReferenceUnitCategory.QUAD]?.size)
        assertEquals(10, byCategory[ReferenceUnitCategory.QUINT]?.size)
        assertEquals(10, byCategory[ReferenceUnitCategory.SEXTUPLE]?.size)

        val specialCodes = byCategory[ReferenceUnitCategory.SPECIAL]!!.map { it.code }
        assertTrue(specialCodes.containsAll(listOf("010", "0100", "01000")))
    }

    @Test
    fun htmlParagraphExtractorExtractsStrictlyFromParagraphsAndPreservesLeadingZeros() {
        val html = """
            <html>
              <head>
                <script>var hidden = "01099999999";</script>
                <style>.n { content: "01088888888"; }</style>
              </head>
              <body>
                <!-- <p>01077777777</p> -->
                <div id="01066666666" aria-label="01055555555" data-guid="01044444444">01033333333</div>
                <p class="num"><span>010</span>&nbsp;1111&#160;2222</p>
                <p>الرقم الأول:\u200B 010-2222-3333<br/>والمكرر: 010.1111.2222</p>
                <p>طويل 010111122229 غير صالح</p>
              </body>
            </html>
        """.trimIndent()

        val result = HtmlParagraphExtractor.extract(html)
        assertEquals(3, result.sourceParagraphCount)
        assertEquals(3, result.rawOccurrences.size)
        assertEquals(listOf("01011112222", "01022223333"), result.uniqueNumbers)
        assertTrue(result.uniqueNumbers.all { it.length == 11 && it.startsWith("010") })
        assertFalse(result.uniqueNumbers.contains("01099999999"))
        assertFalse(result.uniqueNumbers.contains("01066666666"))
        assertFalse(result.uniqueNumbers.contains("01033333333"))
    }

    @Test
    fun specAnalyzerClassifiesPartitionsPatternsRulesAndGroup4Accurately() {
        // 010-0000-0000 -> P3 (010, 0000, 0000) + Pattern 1 -> Rule 1.1 Dual
        val topVip = SpecAnalyzer.analyzeSingleNumber("01000000000")!!
        assertTrue(topVip.p3Partitions.isNotEmpty())
        assertTrue(topVip.matchedPatterns.contains(PatternId.PATTERN_1))
        assertEquals(ClassificationRule.RULE_1_1, topVip.primaryRule)
        assertEquals(AcceptanceStatus.ACCEPTED_DUAL, topVip.acceptanceStatus)

        // 01000100200 -> P3? 010-00-100-200 is 4 units (P4), let's check a clean P3 ref-only number: 0100-1111-222? Wait 0100 (4) + 1111 (4) + 222 (3) = 11 chars!
        val refOnlyP3 = SpecAnalyzer.analyzeSingleNumber("01001111222")!!
        assertTrue(refOnlyP3.p3Partitions.any { it.formatted == "0100-1111-222" })

        // Ascending pattern (Pattern 4): 01012349182 -> 1234 in s[3..6]
        val monotonic = SpecAnalyzer.analyzeSingleNumber("01012349182")!!
        assertTrue(monotonic.matchedPatterns.contains(PatternId.PATTERN_4))
        assertTrue(monotonic.isAccepted)

        // Group 4 chains (+1 len >= 3), pairs (+1), and step +10
        val html = """
            <p>01013579246</p>
            <p>01013579247</p>
            <p>01013579248</p>
            <p>01081726350</p>
            <p>01081726351</p>
            <p>01092837410</p>
            <p>01092837420</p>
            <p>01092837430</p>
        """.trimIndent()
        val analysis = SpecAnalyzer.analyzeHtml(html)
        assertEquals(1, analysis.consecutiveChains.size)
        assertEquals(3, analysis.consecutiveChains.first().length)
        assertEquals(1, analysis.consecutivePairs.size)
        assertEquals(1, analysis.step10Sequences.size)
        assertEquals(3, analysis.step10Sequences.first().length)

        assertEquals(20, analysis.statsTable20.size)
        assertEquals(
            analysis.analyzedNumbers.size,
            analysis.acceptedCount + analysis.rejectedCount,
        )
        assertEquals(
            analysis.acceptedCount,
            analysis.referenceOnlyCount + analysis.dualCount + analysis.patternOnlyCount,
        )
    }

    @Test
    fun extractionScriptUsesSingleModeAnd10ScrollStagnationLimit() {
        assertEquals(listOf(ExtractionMode.BATCH28_UPWARD_SCROLL), ExtractionMode.entries)
        assertEquals(10, VipBatchScrollScript.STAGNANT_SCROLL_LIMIT)
        val js = VipBatchScrollScript.buildBatch28ScrollJs(targetCount = 140L)
        assertTrue(js.contains("__scrollOverNumbersUpward"))
        assertTrue(js.contains("findScrollableTargets"))
        assertTrue(js.contains("MutationObserver"))
        assertTrue(js.contains("scheduleMutationCollect"))
        assertTrue(js.contains("__vip_fast_scroll_style"))
        assertTrue(js.contains("__vipNetHooked"))
        assertTrue(js.contains("detectVirtualized"))
        assertTrue(js.contains("sleepOrWake"))
        assertTrue(js.contains("waitForInitialNumbers"))
        assertTrue(js.contains("window.__vipTargetCount = 140;"))
        assertTrue(js.contains("hasReachedTarget()"))
        assertTrue(js.contains("hasTargetGoal() || stagnant < stagnantLimit"))
        assertTrue(js.contains("hasNearTargetTolerance()"))
        assertTrue(js.contains("window.__vipForceStopNow"))
        assertTrue(js.contains("var stagnantLimit = 10;"))
        assertTrue(js.contains("stagnant < stagnantLimit"))

        val stopJs = VipBatchScrollScript.buildStopJs()
        assertTrue(stopJs.contains("window.__vipForceStopNow"))

        val liveUpdateJs = VipBatchScrollScript.buildUpdateTargetCountJs(85L)
        assertTrue(liveUpdateJs.contains("window.__vipTargetCount = 85;"))
        assertTrue(liveUpdateJs.contains("window.__vipSetTargetCount(85);"))
    }

    @Test
    fun performanceStressTest1200Numbers() {
        val sb = StringBuilder()
        var current = 10_2000_0000L
        repeat(1200) { idx ->
            val formatted = "0" + (current + idx * 7L).toString()
            sb.append("<p>").append(formatted).append("</p>\n")
        }
        val start = System.currentTimeMillis()
        val result = SpecAnalyzer.analyzeHtml(sb.toString())
        val elapsedMs = System.currentTimeMillis() - start
        assertEquals(1200, result.analyzedNumbers.size)
        assertTrue("Expected analysis under 5000ms, took ${elapsedMs}ms", elapsedMs < 5000L)
    }

    @Test
    fun registryGroupingHidesEmptyRulesAndSortsAscending() {
        val html = """
            <p>01099999999</p>
            <p>01000000000</p>
            <p>01012349182</p>
            <p>01012348271</p>
            <p>01083917264</p>
        """.trimIndent()
        val analysis = SpecAnalyzer.analyzeHtml(html)
        val sections = SpecAnalyzer.groupAcceptedIntoFirstThreeGroups(analysis.analyzedNumbers)

        assertTrue(sections.all {
            it.group == ClassificationGroup.GROUP_1 ||
                it.group == ClassificationGroup.GROUP_2 ||
                it.group == ClassificationGroup.GROUP_3
        })
        assertFalse(sections.any { it.group == ClassificationGroup.GROUP_3 })
        assertTrue(sections.all { section -> section.ruleBuckets.isNotEmpty() })
        sections.forEach { section ->
            section.ruleBuckets.forEach { bucket ->
                assertTrue(bucket.numbers.isNotEmpty())
                assertTrue(bucket.numbers.all { it.isAccepted })
                val numStrings = bucket.numbers.map { it.number }
                assertEquals(numStrings.sorted(), numStrings)
            }
        }
        val g2Bucket = sections
            .first { it.group == ClassificationGroup.GROUP_2 }
            .ruleBuckets
            .first { it.rule == ClassificationRule.RULE_2_5 }
        assertEquals(listOf("01012348271", "01012349182"), g2Bucket.numbers.map { it.number })
    }
}
