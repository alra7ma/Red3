package com.example

import com.example.ui.vip.VisualAnatomyBuilder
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpecEngineTest {

    @Test
    fun referenceRepositoryHasExact98UnitsIncluding12To19Doubles() {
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

        val doubleCodes = byCategory[ReferenceUnitCategory.DOUBLE]!!.map { it.code }.toSet()
        assertTrue(doubleCodes.containsAll(listOf("12", "13", "14", "15", "16", "17", "18", "19")))
        assertFalse(doubleCodes.contains("23"))
        assertFalse(doubleCodes.contains("89"))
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
    fun specAnalyzerRejectsNumbersOutsideSpecAndAcceptsExactPatternsAndPartitions() {
        // Rejected number: no P3/P4/P5 and no Pattern 1..7 (notably 23/45/67/89 are NOT in R!)
        val outsideSpec = SpecAnalyzer.analyzeSingleNumber("01023456781")!!
        assertFalse(outsideSpec.isAccepted)
        assertEquals(AcceptanceStatus.REJECTED, outsideSpec.acceptanceStatus)
        assertNull(outsideSpec.primaryRule)

        // Rejected arbitrary random number (formerly would have leaked through Group 3 heuristics)
        val nonSpecDigits = SpecAnalyzer.analyzeSingleNumber("01021232124")!!
        assertFalse(nonSpecDigits.isAccepted)
        assertEquals(AcceptanceStatus.REJECTED, nonSpecDigits.acceptanceStatus)

        // P3 + Pattern 1 -> Rule 1.1 Dual
        val topVip = SpecAnalyzer.analyzeSingleNumber("01000000000")!!
        assertTrue(topVip.p3Partitions.isNotEmpty())
        assertTrue(topVip.matchedPatterns.contains(PatternId.PATTERN_1))
        assertEquals(ClassificationRule.RULE_1_1, topVip.primaryRule)
        assertEquals(AcceptanceStatus.ACCEPTED_DUAL, topVip.acceptanceStatus)

        // Exact partition format "u1 + u2 + u3"
        val refOnlyP3 = SpecAnalyzer.analyzeSingleNumber("01001111222")!!
        assertTrue(refOnlyP3.p3Partitions.any { it.formatted == "0100 + 1111 + 222" })
        assertEquals(AcceptanceStatus.ACCEPTED_REFERENCE_ONLY, refOnlyP3.acceptanceStatus)

        // Pattern 1: 010000ABCDE (pattern-only when unpartitionable in <= 5 units) -> Rule 2.5
        val pat1 = SpecAnalyzer.analyzeSingleNumber("01000023468")!!
        assertTrue(pat1.matchedPatterns.contains(PatternId.PATTERN_1))
        assertEquals(ClassificationRule.RULE_2_5, pat1.primaryRule)
        assertEquals(AcceptanceStatus.ACCEPTED_PATTERN_ONLY, pat1.acceptanceStatus)

        // Pattern 2: 010ABCDABCD (different letters MAY be equal, e.g. 24682468) -> Rule 3.2
        val pat2 = SpecAnalyzer.analyzeSingleNumber("01024682468")!!
        assertTrue(pat2.matchedPatterns.contains(PatternId.PATTERN_2))
        assertEquals(ClassificationRule.RULE_3_2, pat2.primaryRule)

        // Pattern 3: 010ABABCDCD -> Rule 3.1
        val pat3 = SpecAnalyzer.analyzeSingleNumber("01024246868")!!
        assertTrue(pat3.matchedPatterns.contains(PatternId.PATTERN_3))
        assertEquals(ClassificationRule.RULE_3_1, pat3.primaryRule)

        // Pattern 4: 010AABBCCDD -> P5/P4 note: check Rule 1.3 vs P4; 010 + 11 + 22 + 33 + 44 is 5 units, no P3/P4 -> Rule 1.3
        val pat4 = SpecAnalyzer.analyzeSingleNumber("01011223344")!!
        assertTrue(pat4.matchedPatterns.contains(PatternId.PATTERN_4))
        assertEquals(ClassificationRule.RULE_1_3, pat4.primaryRule)

        // Pattern 5: 010ABCDDCBA -> Rule 3.4
        val pat5 = SpecAnalyzer.analyzeSingleNumber("01024688642")!!
        assertTrue(pat5.matchedPatterns.contains(PatternId.PATTERN_5))
        assertEquals(ClassificationRule.RULE_3_4, pat5.primaryRule)

        // Pattern 6: 010ABCBA010 -> Rule 3.3
        val pat6 = SpecAnalyzer.analyzeSingleNumber("01024642010")!!
        assertTrue(pat6.matchedPatterns.contains(PatternId.PATTERN_6))
        assertEquals(ClassificationRule.RULE_3_3, pat6.primaryRule)

        // Pattern 7: Ascending tail (4 or 5 digits) -> Rule 2.4
        val pat7 = SpecAnalyzer.analyzeSingleNumber("01083912345")!!
        assertTrue(pat7.matchedPatterns.contains(PatternId.PATTERN_7))
        assertEquals(ClassificationRule.RULE_2_4, pat7.primaryRule)
    }

    @Test
    fun group4RunsStrictlyOnAcceptedNumbersAndIncludesChainPairs() {
        // 01013579246/7/8 are REJECTED numbers -> must NOT form a Group 4 chain!
        // 01000012345, 01000012346, 01000012347 are ACCEPTED (Pattern 1) -> 1 chain of 3 AND 2 pairs!
        // 01000024610, 01000024620, 01000024630 are ACCEPTED (Pattern 1) -> 1 step-10 sequence of 3!
        val html = """
            <p>01013579246</p>
            <p>01013579247</p>
            <p>01013579248</p>
            <p>01000012345</p>
            <p>01000012346</p>
            <p>01000012347</p>
            <p>01000024610</p>
            <p>01000024620</p>
            <p>01000024630</p>
        """.trimIndent()

        val analysis = SpecAnalyzer.analyzeHtml(html)
        assertEquals(9, analysis.analyzedNumbers.size)
        assertEquals(6, analysis.acceptedCount)
        assertEquals(3, analysis.rejectedCount)

        // Only accepted numbers appear in Group 4
        assertEquals(1, analysis.consecutiveChains.size)
        assertEquals(listOf("01000012345", "01000012346", "01000012347"), analysis.consecutiveChains.first().numbers)

        // Spec 8.2: pairs +1 INCLUDES pairs inside a chain
        assertEquals(2, analysis.consecutivePairs.size)
        assertEquals("01000012345" to "01000012346", analysis.consecutivePairs[0].first to analysis.consecutivePairs[0].second)
        assertEquals("01000012346" to "01000012347", analysis.consecutivePairs[1].first to analysis.consecutivePairs[1].second)

        assertEquals(1, analysis.step10Sequences.size)
        assertEquals(3, analysis.step10Sequences.first().length)

        // Check exact 20-row stats table labels
        assertEquals(20, analysis.statsTable20.size)
        assertEquals("الظهورات الخام", analysis.statsTable20[0].label)
        assertEquals("الفريدة", analysis.statsTable20[1].label)
        assertEquals("المقبولون", analysis.statsTable20[2].label)
        assertEquals("المستبعدون", analysis.statsTable20[3].label)
        assertEquals("مجموعة بفارق 10", analysis.statsTable20[19].label)
        assertFalse(analysis.markdownReport.contains("<p>"))
    }

    @Test
    fun extractionScriptUsesSingleModeAnd10ScrollStagnationLimit() {
        assertEquals(listOf(ExtractionMode.BATCH28_UPWARD_SCROLL), ExtractionMode.entries)
        assertEquals(10, VipBatchScrollScript.STAGNANT_SCROLL_LIMIT)
        assertEquals(3_000L, VipBatchScrollScript.PRE_SCROLL_DELAY_MS)
        assertEquals(
            listOf("EXTRACT", "REGISTRY", "FAMILIES", "STATS", "VAULT"),
            com.example.vip.VipTab.entries.map { it.name },
        )
        val js = VipBatchScrollScript.buildBatch28ScrollJs(targetCount = 140L)
        assertTrue(js.contains("var preScrollDelayMs = 3000;"))
        assertTrue(js.contains("waitBeforeScrollDelay(preScrollDelayMs)"))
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
        val current = 10_0000_0000L
        repeat(1200) { idx ->
            val formatted = "0" + (current + idx * 7L).toString()
            sb.append("<p>").append(formatted).append("</p>\n")
        }
        val start = System.currentTimeMillis()
        val result = SpecAnalyzer.analyzeHtml(sb.toString())
        val elapsedMs = System.currentTimeMillis() - start
        assertEquals(1200, result.analyzedNumbers.size)
        assertTrue("Expected analysis under 3000ms, took ${elapsedMs}ms", elapsedMs < 3000L)
    }

    @Test
    fun registryGroupingHidesEmptyRulesAndSortsAscending() {
        val html = """
            <p>01099999999</p>
            <p>01000000000</p>
            <p>01000024680</p>
            <p>01000013579</p>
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
        assertEquals(listOf("01000013579", "01000024680"), g2Bucket.numbers.map { it.number })
    }

    @Test
    fun visualAnatomyPreservesLiteralDigitsAcrossAllPatternsAndPartitions() {
        val samples = listOf(
            "01099999999", // P3
            "01000888999", // P4
            "01000024681", // Pattern 1
            "01024682468", // Pattern 2
            "01023234545", // Pattern 3
            "01022446688", // Pattern 4
            "01024688642", // Pattern 5
            "01024642010", // Pattern 6
            "01083901234", // Pattern 7 (5-tail)
            "01083912345", // Pattern 7 (5-tail)
            "01083976789", // Pattern 7 (4-tail)
        )
        samples.forEach { raw ->
            val analyzed = SpecAnalyzer.analyzeSingleNumber(raw)!!
            val segments = VisualAnatomyBuilder.buildSegments(analyzed)
            assertTrue(segments.isNotEmpty())
            assertEquals(raw, segments.joinToString("") { it.text })
        }
    }

    @Test
    fun flexExtendedPartitionsAccept6And7UnitsWhileRedRemainsUnchanged() {
        // 010 + 12 + 13 + 14 + 6 + 8 => 6 reference units (no P3/P4/P5 and no Pattern 1..7)
        val p6Only = "01012131468"
        val p6Red = SpecAnalyzer.analyzeSingleNumber(p6Only, includeExtendedPartitions = false)!!
        assertFalse(p6Red.isAccepted)
        assertTrue(p6Red.p6Partitions.isEmpty())
        assertTrue(p6Red.p7Partitions.isEmpty())

        val p6Flex = SpecAnalyzer.analyzeSingleNumber(p6Only, includeExtendedPartitions = true)!!
        assertTrue(p6Flex.isAccepted)
        assertEquals(AcceptanceStatus.ACCEPTED_REFERENCE_ONLY, p6Flex.acceptanceStatus)
        assertTrue(p6Flex.p6Partitions.isNotEmpty())
        assertTrue(p6Flex.p6Partitions.all { it.order == 6 && it.units.size == 6 })
        assertEquals(ClassificationRule.RULE_2_6, p6Flex.primaryRule)
        assertEquals(p6Only, VisualAnatomyBuilder.buildSegments(p6Flex).joinToString("") { it.text })

        // 010 + 12 + 13 + 4 + 5 + 6 + 8 => 7 reference units (no P3..P6 and no Pattern 1..7)
        val p7Only = "01012134568"
        val p7Red = SpecAnalyzer.analyzeSingleNumber(p7Only, includeExtendedPartitions = false)!!
        assertFalse(p7Red.isAccepted)
        assertTrue(p7Red.p6Partitions.isEmpty())
        assertTrue(p7Red.p7Partitions.isEmpty())

        val p7Flex = SpecAnalyzer.analyzeSingleNumber(p7Only, includeExtendedPartitions = true)!!
        assertTrue(p7Flex.isAccepted)
        assertEquals(AcceptanceStatus.ACCEPTED_REFERENCE_ONLY, p7Flex.acceptanceStatus)
        assertTrue(p7Flex.p6Partitions.isEmpty())
        assertTrue(p7Flex.p7Partitions.isNotEmpty())
        assertTrue(p7Flex.p7Partitions.all { it.order == 7 && it.units.size == 7 })
        assertEquals(ClassificationRule.RULE_2_7, p7Flex.primaryRule)
        assertEquals(p7Only, VisualAnatomyBuilder.buildSegments(p7Flex).joinToString("") { it.text })

        // Existing Red pattern rule priority is preserved on Flex even if P7 also exists (01012461246)
        val pat2Flex = SpecAnalyzer.analyzeSingleNumber("01012461246", includeExtendedPartitions = true)!!
        assertTrue(pat2Flex.isAccepted)
        assertEquals(ClassificationRule.RULE_3_2, pat2Flex.primaryRule)
        assertEquals(AcceptanceStatus.ACCEPTED_DUAL, pat2Flex.acceptanceStatus)
        assertTrue(pat2Flex.p7Partitions.isNotEmpty())

        // Truly non-matching 8+ unit number stays rejected even in Flex
        val p8Only = "01012345689"
        val p8Flex = SpecAnalyzer.analyzeSingleNumber(p8Only, includeExtendedPartitions = true)!!
        assertFalse(p8Flex.isAccepted)
        assertTrue(p8Flex.p6Partitions.isEmpty())
        assertTrue(p8Flex.p7Partitions.isEmpty())
    }
}
