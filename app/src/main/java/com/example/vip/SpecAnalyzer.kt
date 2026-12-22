package com.example.vip

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

object SpecAnalyzer {

    private val PARTITION_COMPARATOR = Comparator<ReferencePartition> { a, b ->
        val count = minOf(a.units.size, b.units.size)
        for (i in 0 until count) {
            val cmp = a.units[i].code.compareTo(b.units[i].code)
            if (cmp != 0) return@Comparator cmp
        }
        a.units.size.compareTo(b.units.size)
    }

    private const val MAX_EXTENDED_PARTITIONS_PER_ORDER = 16

    fun analyzeHtml(
        rawHtml: String,
        includeExtendedPartitions: Boolean = false,
    ): VipAnalysisResult {
        val extraction = HtmlParagraphExtractor.extract(rawHtml)
        return analyzeExtraction(
            extraction = extraction,
            includeExtendedPartitions = includeExtendedPartitions,
        )
    }

    suspend fun analyzeHtmlFast(
        rawHtml: String,
        includeExtendedPartitions: Boolean = false,
        onProgress: ((VipAnalysisTelemetry) -> Unit)? = null,
    ): VipAnalysisResult = coroutineScope {
        val startMs = System.currentTimeMillis()
        val extraction = HtmlParagraphExtractor.extract(rawHtml)
        val unique = extraction.uniqueNumbers
        val total = unique.size
        if (total == 0) {
            onProgress?.invoke(VipAnalysisTelemetry(0, 0, 0, 0L))
            return@coroutineScope analyzeExtraction(
                extraction = extraction,
                includeMarkdown = false,
                includeExtendedPartitions = includeExtendedPartitions,
            )
        }
        onProgress?.invoke(VipAnalysisTelemetry(0, total, 0, 0L))

        if (total < 48) {
            val res = analyzeExtraction(
                extraction = extraction,
                includeMarkdown = false,
                includeExtendedPartitions = includeExtendedPartitions,
            )
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val rate = ((total * 1000L) / elapsed).toInt()
            onProgress?.invoke(VipAnalysisTelemetry(total, total, rate, 0L))
            return@coroutineScope res
        }

        val workerCount = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
        val microBatchSize = (total / (workerCount * 4)).coerceIn(24, 120)
        val completed = java.util.concurrent.atomic.AtomicInteger(0)
        val chunks = unique.chunked(microBatchSize)
        val workerBuckets = List(workerCount) { mutableListOf<List<String>>() }
        chunks.forEachIndexed { idx, chunk ->
            workerBuckets[idx % workerCount].add(chunk)
        }

        val analyzedParts = workerBuckets.map { bucket ->
            async(Dispatchers.Default) {
                val out = ArrayList<AnalyzedNumber>(bucket.sumOf { it.size })
                for (subChunk in bucket) {
                    for (num in subChunk) {
                        val firstIdx = extraction.firstOccurrenceIndexByNumber[num] ?: 0
                        out.add(analyzeSingleString(num, firstIdx, includeExtendedPartitions))
                    }
                    val done = completed.addAndGet(subChunk.size).coerceAtMost(total)
                    val elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                    val itemsPerSec = ((done * 1000L) / elapsedMs).toInt()
                    val remaining = (total - done).coerceAtLeast(0)
                    val etaMs = if (itemsPerSec > 0) (remaining * 1000L) / itemsPerSec else 0L
                    onProgress?.invoke(
                        VipAnalysisTelemetry(
                            analyzedCount = done,
                            totalCount = total,
                            itemsPerSecond = itemsPerSec,
                            estimatedRemainingMs = etaMs,
                        )
                    )
                }
                out
            }
        }.awaitAll().flatten()

        // Preserve exact original encounter order by firstOccurrenceIndex
        val baseAnalyzed = analyzedParts.sortedBy { it.firstOccurrenceIndex }
        finalizeAnalysis(extraction, baseAnalyzed, includeMarkdown = false)
    }

    fun analyzeSingleNumber(
        rawInput: String,
        includeExtendedPartitions: Boolean = false,
    ): AnalyzedNumber? {
        val digits = buildString(11) {
            for (ch in rawInput) {
                if (ch in '0'..'9') append(ch)
            }
        }
        if (digits.length != 11 || !digits.startsWith("010")) return null
        return analyzeSingleString(digits, 0, includeExtendedPartitions)
    }

    fun groupAcceptedIntoFirstThreeGroups(
        numbers: List<AnalyzedNumber>,
    ): List<RegistryGroupSection> {
        val byRule = HashMap<ClassificationRule, MutableList<AnalyzedNumber>>(16)
        for (item in numbers) {
            val rule = item.primaryRule
            if (item.isAccepted && rule != null) {
                byRule.getOrPut(rule) { mutableListOf() }.add(item)
            }
        }
        val firstThreeGroups = listOf(
            ClassificationGroup.GROUP_1,
            ClassificationGroup.GROUP_2,
            ClassificationGroup.GROUP_3,
        )
        return firstThreeGroups.mapNotNull { group ->
            val nonEmptyBuckets = ClassificationRule.entries
                .asSequence()
                .filter { it.group == group }
                .sortedBy { it.priority }
                .mapNotNull { rule ->
                    val list = byRule[rule]
                    if (list.isNullOrEmpty()) {
                        null
                    } else {
                        list.sortBy { it.number }
                        RegistryRuleBucket(rule = rule, numbers = list)
                    }
                }
                .toList()
            if (nonEmptyBuckets.isEmpty()) {
                null
            } else {
                RegistryGroupSection(group = group, ruleBuckets = nonEmptyBuckets)
            }
        }
    }

    fun analyzeExtraction(
        extraction: HtmlParagraphExtractionResult,
        includeMarkdown: Boolean = true,
        includeExtendedPartitions: Boolean = false,
    ): VipAnalysisResult {
        val baseAnalyzed = extraction.uniqueNumbers.map { num ->
            val firstIdx = extraction.firstOccurrenceIndexByNumber[num] ?: 0
            analyzeSingleString(num, firstIdx, includeExtendedPartitions)
        }
        return finalizeAnalysis(extraction, baseAnalyzed, includeMarkdown = includeMarkdown)
    }

    private fun finalizeAnalysis(
        extraction: HtmlParagraphExtractionResult,
        baseAnalyzed: List<AnalyzedNumber>,
        includeMarkdown: Boolean = true,
    ): VipAnalysisResult {
        // Section 8: Group 4 applies strictly to ACCEPTED unique numbers (Groups 1–3 combined)
        val acceptedUniqueNumbers = baseAnalyzed.asSequence()
            .filter { it.isAccepted }
            .map { it.number }
            .toList()

        val (chains, pairs, step10) = computeGroup4Relations(acceptedUniqueNumbers)

        val group4TagMap = HashMap<String, LinkedHashSet<String>>()
        for (c in chains) {
            val tag = "سلسلة +1 (${c.length})"
            for (n in c.numbers) {
                group4TagMap.getOrPut(n) { LinkedHashSet(2) }.add(tag)
            }
        }
        for (p in pairs) {
            group4TagMap.getOrPut(p.first) { LinkedHashSet(2) }.add("زوج +1")
            group4TagMap.getOrPut(p.second) { LinkedHashSet(2) }.add("زوج +1")
        }
        for (s in step10) {
            val tag = "مجموعة +10 (${s.length})"
            for (n in s.numbers) {
                group4TagMap.getOrPut(n) { LinkedHashSet(2) }.add(tag)
            }
        }

        val analyzedNumbers = if (group4TagMap.isEmpty()) {
            baseAnalyzed
        } else {
            baseAnalyzed.map { item ->
                val tags = group4TagMap[item.number]
                if (tags == null) item else item.copy(group4Tags = tags.toList())
            }
        }

        // Single-pass aggregate counters for stats table + result fields
        var acceptedCount = 0
        var refOnlyCount = 0
        var dualCount = 0
        var patOnlyCount = 0
        var g1Count = 0
        var g2Count = 0
        var g3Count = 0
        var p1Count = 0
        var p2Count = 0
        var p3Count = 0
        var p4Count = 0
        var p5Count = 0
        var p6Count = 0
        var p7Count = 0

        for (item in analyzedNumbers) {
            when (item.acceptanceStatus) {
                AcceptanceStatus.ACCEPTED_REFERENCE_ONLY -> {
                    acceptedCount++
                    refOnlyCount++
                }
                AcceptanceStatus.ACCEPTED_DUAL -> {
                    acceptedCount++
                    dualCount++
                }
                AcceptanceStatus.ACCEPTED_PATTERN_ONLY -> {
                    acceptedCount++
                    patOnlyCount++
                }
                AcceptanceStatus.REJECTED -> Unit
            }
            if (item.isAccepted) {
                when (item.primaryGroup) {
                    ClassificationGroup.GROUP_1 -> g1Count++
                    ClassificationGroup.GROUP_2 -> g2Count++
                    ClassificationGroup.GROUP_3 -> g3Count++
                    else -> Unit
                }
                for (pat in item.matchedPatterns) {
                    when (pat) {
                        PatternId.PATTERN_1 -> p1Count++
                        PatternId.PATTERN_2 -> p2Count++
                        PatternId.PATTERN_3 -> p3Count++
                        PatternId.PATTERN_4 -> p4Count++
                        PatternId.PATTERN_5 -> p5Count++
                        PatternId.PATTERN_6 -> p6Count++
                        PatternId.PATTERN_7 -> p7Count++
                    }
                }
            }
        }
        val rejectedCount = analyzedNumbers.size - acceptedCount

        val statsTable20 = listOf(
            StatRow20(1, "الظهورات الخام", extraction.rawOccurrences.size, "من وسوم <p>"),
            StatRow20(2, "الفريدة", analyzedNumbers.size, "دون تكرار"),
            StatRow20(3, "المقبولون", acceptedCount, "مطابق للمواصفة"),
            StatRow20(4, "المستبعدون", rejectedCount, "خارج المواصفة"),
            StatRow20(5, "مرجعي فقط", refOnlyCount),
            StatRow20(6, "نمطي فقط", patOnlyCount),
            StatRow20(7, "مزدوج", dualCount),
            StatRow20(8, "المقبولون بحسب المجموعة 1", g1Count),
            StatRow20(9, "المقبولون بحسب المجموعة 2", g2Count),
            StatRow20(10, "المقبولون بحسب المجموعة 3", g3Count),
            StatRow20(11, "المقبولون بحسب النمط 010AABBCCDD", p4Count),
            StatRow20(12, "المقبولون بحسب النمط 010ABCDABCD", p2Count),
            StatRow20(13, "المقبولون بحسب النمط 010ABABCDCD", p3Count),
            StatRow20(14, "المقبولون بحسب النمط 010ABCBA010", p6Count),
            StatRow20(15, "المقبولون بحسب النمط 010ABCDDCBA", p5Count),
            StatRow20(16, "المقبولون بحسب النمط 010000ABCDE", p1Count),
            StatRow20(17, "المقبولون بحسب النمط نهاية تصاعدية", p7Count),
            StatRow20(18, "سلسلة بفارق 1", chains.size, "طول ≥ 3"),
            StatRow20(19, "زوج بفارق 1", pairs.size, "يشمل داخل السلاسل"),
            StatRow20(20, "مجموعة بفارق 10", step10.size, "طول ≥ 2"),
        )

        val finalSummaryLine =
            "الفريدة: ${analyzedNumbers.size} • المقبولون: $acceptedCount " +
                "(مزدوج $dualCount | مرجعي $refOnlyCount | نمطي $patOnlyCount) • " +
                "المستبعدون: $rejectedCount • المجموعة 4: ${chains.size} سلسلة، ${pairs.size} زوج، ${step10.size} بفارق 10"

        val prelim = VipAnalysisResult(
            extraction = extraction,
            analyzedNumbers = analyzedNumbers,
            consecutiveChains = chains,
            consecutivePairs = pairs,
            step10Sequences = step10,
            statsTable20 = statsTable20,
            finalSummaryLine = finalSummaryLine,
            markdownReport = "",
            referenceOnlyCount = refOnlyCount,
            dualCount = dualCount,
            patternOnlyCount = patOnlyCount,
            acceptedCount = acceptedCount,
            rejectedCount = rejectedCount,
        )
        return if (includeMarkdown) {
            prelim.copy(markdownReport = SpecReportFormatter.formatMarkdown(prelim))
        } else {
            prelim
        }
    }

    internal fun analyzeSingleString(
        number: String,
        firstOccurrenceIndex: Int,
        includeExtendedPartitions: Boolean = false,
    ): AnalyzedNumber {
        // Section 6: ALWAYS execute BOTH checks completely on every unique number
        val (p3, p4, p5) = findAllPartitions(number)
        val p6 = if (includeExtendedPartitions) findExtendedPartitions(number, targetOrder = 6) else emptyList()
        val p7 = if (includeExtendedPartitions) findExtendedPartitions(number, targetOrder = 7) else emptyList()
        val patterns = matchPatterns(number)

        val hasPartition = p3.isNotEmpty() ||
            p4.isNotEmpty() ||
            p5.isNotEmpty() ||
            (includeExtendedPartitions && (p6.isNotEmpty() || p7.isNotEmpty()))
        val hasPatterns = patterns.isNotEmpty()

        val acceptanceStatus = when {
            hasPartition && hasPatterns -> AcceptanceStatus.ACCEPTED_DUAL
            hasPartition -> AcceptanceStatus.ACCEPTED_REFERENCE_ONLY
            hasPatterns -> AcceptanceStatus.ACCEPTED_PATTERN_ONLY
            else -> AcceptanceStatus.REJECTED
        }

        if (acceptanceStatus == AcceptanceStatus.REJECTED) {
            return AnalyzedNumber(
                number = number,
                firstOccurrenceIndex = firstOccurrenceIndex,
                p3Partitions = p3,
                p4Partitions = p4,
                p5Partitions = p5,
                matchedPatterns = patterns,
                allMatchedRules = emptyList(),
                primaryRule = null,
                acceptanceStatus = AcceptanceStatus.REJECTED,
                p6Partitions = p6,
                p7Partitions = p7,
            )
        }

        val matchedRules = ArrayList<ClassificationRule>(6)
        val hasPattern1 = PatternId.PATTERN_1 in patterns
        val hasPattern2 = PatternId.PATTERN_2 in patterns
        val hasPattern3 = PatternId.PATTERN_3 in patterns
        val hasPattern4 = PatternId.PATTERN_4 in patterns
        val hasPattern5 = PatternId.PATTERN_5 in patterns
        val hasPattern6 = PatternId.PATTERN_6 in patterns
        val hasPattern7 = PatternId.PATTERN_7 in patterns

        var p5HasQuint = false
        var p5HasAdjTriple = false
        var p5HasLastQuad = false
        var p5HasQuad = false
        var p5HasNonAdjTriple = false

        for (part in p5) {
            val units = part.units
            if (units.last().category == ReferenceUnitCategory.QUAD) {
                p5HasLastQuad = true
            }
            var firstTripleIdx = -1
            for (i in units.indices) {
                val cat = units[i].category
                when (cat) {
                    ReferenceUnitCategory.QUINT -> p5HasQuint = true
                    ReferenceUnitCategory.QUAD -> p5HasQuad = true
                    ReferenceUnitCategory.TRIPLE -> {
                        if (i > 0 && units[i - 1].category == ReferenceUnitCategory.TRIPLE) {
                            p5HasAdjTriple = true
                        }
                        if (firstTripleIdx == -1) {
                            firstTripleIdx = i
                        } else if (i - firstTripleIdx >= 2) {
                            p5HasNonAdjTriple = true
                        }
                    }
                    else -> Unit
                }
            }
        }

        // Group 1 (1.1 .. 1.6)
        if (p3.isNotEmpty()) matchedRules += ClassificationRule.RULE_1_1
        if (p4.isNotEmpty()) matchedRules += ClassificationRule.RULE_1_2
        if (hasPattern4) matchedRules += ClassificationRule.RULE_1_3
        if (p5HasQuint) matchedRules += ClassificationRule.RULE_1_4
        if (p5HasAdjTriple) matchedRules += ClassificationRule.RULE_1_5
        if (p5HasLastQuad) matchedRules += ClassificationRule.RULE_1_6

        // Group 2 (2.1 .. 2.5)
        if (p5HasQuad) matchedRules += ClassificationRule.RULE_2_1
        if (p5HasNonAdjTriple) matchedRules += ClassificationRule.RULE_2_2
        if (p5.isNotEmpty()) matchedRules += ClassificationRule.RULE_2_3
        if (hasPattern7) matchedRules += ClassificationRule.RULE_2_4
        if (hasPattern1) matchedRules += ClassificationRule.RULE_2_5

        // Group 3 (3.1 .. 3.4)
        if (hasPattern3) matchedRules += ClassificationRule.RULE_3_1
        if (hasPattern2) matchedRules += ClassificationRule.RULE_3_2
        if (hasPattern6) matchedRules += ClassificationRule.RULE_3_3
        if (hasPattern5) matchedRules += ClassificationRule.RULE_3_4

        // Extended partitions for Vodafone Flex only (P6 / P7)
        if (includeExtendedPartitions) {
            if (p6.isNotEmpty()) matchedRules += ClassificationRule.RULE_2_6
            if (p7.isNotEmpty()) matchedRules += ClassificationRule.RULE_2_7
        }

        val primaryRule = matchedRules.firstOrNull()

        return AnalyzedNumber(
            number = number,
            firstOccurrenceIndex = firstOccurrenceIndex,
            p3Partitions = p3,
            p4Partitions = p4,
            p5Partitions = p5,
            matchedPatterns = patterns,
            allMatchedRules = matchedRules,
            primaryRule = primaryRule,
            acceptanceStatus = acceptanceStatus,
            p6Partitions = p6,
            p7Partitions = p7,
        )
    }

    internal fun findAllPartitions(
        number: String,
    ): Triple<List<ReferencePartition>, List<ReferencePartition>, List<ReferencePartition>> {
        if (number.length != 11) return Triple(emptyList(), emptyList(), emptyList())

        val p3 = ArrayList<ReferencePartition>(4)
        val p4 = ArrayList<ReferencePartition>(8)
        val p5 = ArrayList<ReferencePartition>(16)
        val path = arrayOfNulls<ReferenceUnit>(5)
        val digitTable = ReferenceRepository.unitsByDigitArray

        fun dfs(pos: Int, depth: Int) {
            val remainingChars = 11 - pos
            if (remainingChars == 0) {
                val units = List(depth) { idx -> path[idx] ?: return }
                when (depth) {
                    3 -> p3.add(ReferencePartition(3, units))
                    4 -> p4.add(ReferencePartition(4, units))
                    5 -> p5.add(ReferencePartition(5, units))
                }
                return
            }
            if (depth == 5) return
            val maxRemainingSlots = 5 - depth
            if (remainingChars > maxRemainingSlots * 6) return

            val digit = number[pos] - '0'
            if (digit !in 0..9) return
            val candidates = digitTable[digit]
            val exactNeededOnLastSlot = (depth == 4)

            for (unit in candidates) {
                val len = unit.code.length
                if (exactNeededOnLastSlot && len != remainingChars) continue
                if (len <= remainingChars && number.regionMatches(pos, unit.code, 0, len)) {
                    path[depth] = unit
                    dfs(pos + len, depth + 1)
                }
            }
        }

        dfs(0, 0)
        if (p3.size > 1) p3.sortWith(PARTITION_COMPARATOR)
        if (p4.size > 1) p4.sortWith(PARTITION_COMPARATOR)
        if (p5.size > 1) p5.sortWith(PARTITION_COMPARATOR)
        return Triple(p3, p4, p5)
    }

    internal fun findExtendedPartitions(
        number: String,
        targetOrder: Int,
        maxResults: Int = MAX_EXTENDED_PARTITIONS_PER_ORDER,
    ): List<ReferencePartition> {
        if (number.length != 11 || targetOrder !in 6..7 || maxResults <= 0) return emptyList()

        val results = ArrayList<ReferencePartition>(minOf(maxResults, 16))
        val path = arrayOfNulls<ReferenceUnit>(targetOrder)
        val dead = BooleanArray(12 * (targetOrder + 1))
        val digitTable = ReferenceRepository.unitsByDigitArray

        fun dfs(pos: Int, depth: Int): Boolean {
            if (results.size >= maxResults) return true
            val remainingChars = 11 - pos
            val remainingSlots = targetOrder - depth
            if (remainingSlots == 0) {
                if (remainingChars == 0) {
                    val units = List(targetOrder) { idx -> path[idx] ?: return false }
                    results.add(ReferencePartition(targetOrder, units))
                    return true
                }
                return false
            }
            if (remainingChars < remainingSlots || remainingChars > remainingSlots * 6) return false

            val stateIdx = pos * (targetOrder + 1) + depth
            if (dead[stateIdx]) return false

            val digit = number[pos] - '0'
            if (digit !in 0..9) return false
            val candidates = digitTable[digit]
            val exactNeededOnLastSlot = (remainingSlots == 1)

            var foundAny = false
            for (unit in candidates) {
                val len = unit.code.length
                if (exactNeededOnLastSlot && len != remainingChars) continue
                if (len <= remainingChars && number.regionMatches(pos, unit.code, 0, len)) {
                    path[depth] = unit
                    if (dfs(pos + len, depth + 1)) {
                        foundAny = true
                    }
                    if (results.size >= maxResults) return true
                }
            }
            if (!foundAny) {
                dead[stateIdx] = true
            }
            return foundAny
        }

        dfs(0, 0)
        if (results.size > 1) results.sortWith(PARTITION_COMPARATOR)
        return results
    }

    internal fun matchPatterns(s: String): List<PatternId> {
        if (s.length != 11 || s[0] != '0' || s[1] != '1' || s[2] != '0') return emptyList()
        val matched = ArrayList<PatternId>(3)

        // Pattern 1: 010000ABCDE
        if (s[3] == '0' && s[4] == '0' && s[5] == '0') {
            matched += PatternId.PATTERN_1
        }

        // Pattern 2: 010ABCDABCD
        if (s[3] == s[7] && s[4] == s[8] && s[5] == s[9] && s[6] == s[10]) {
            matched += PatternId.PATTERN_2
        }

        // Pattern 3: 010ABABCDCD
        if (s[3] == s[5] && s[4] == s[6] && s[7] == s[9] && s[8] == s[10]) {
            matched += PatternId.PATTERN_3
        }

        // Pattern 4: 010AABBCCDD
        if (s[3] == s[4] && s[5] == s[6] && s[7] == s[8] && s[9] == s[10]) {
            matched += PatternId.PATTERN_4
        }

        // Pattern 5: 010ABCDDCBA
        if (s[3] == s[10] && s[4] == s[9] && s[5] == s[8] && s[6] == s[7]) {
            matched += PatternId.PATTERN_5
        }

        // Pattern 6: 010ABCBA010
        if (s[8] == '0' && s[9] == '1' && s[10] == '0' && s[3] == s[7] && s[4] == s[6]) {
            matched += PatternId.PATTERN_6
        }

        // Pattern 7: Ascending tail — last 4 digits in 0123..6789 (which covers last 5 in 01234..56789)
        if (s[7].code + 1 == s[8].code &&
            s[8].code + 1 == s[9].code &&
            s[9].code + 1 == s[10].code
        ) {
            matched += PatternId.PATTERN_7
        }

        return matched
    }

    internal fun computeGroup4Relations(
        acceptedUniqueNumbers: List<String>,
    ): Triple<List<Group4ConsecutiveChain>, List<Group4Pair>, List<Group4Step10Sequence>> {
        if (acceptedUniqueNumbers.size < 2) {
            return Triple(emptyList(), emptyList(), emptyList())
        }

        val sorted = acceptedUniqueNumbers
            .map { it to it.toLong() }
            .sortedBy { it.second }

        // 1) Maximal consecutive chains (+1, k >= 3)
        // 2) Every consecutive pair (S1, S2) with V(S2) - V(S1) = 1 (including pairs inside chains)
        val chains = mutableListOf<Group4ConsecutiveChain>()
        val pairs = mutableListOf<Group4Pair>()

        for (i in 0 until sorted.size - 1) {
            if (sorted[i + 1].second - sorted[i].second == 1L) {
                pairs += Group4Pair(first = sorted[i].first, second = sorted[i + 1].first)
            }
        }

        var runStart = 0
        for (i in 1..sorted.size) {
            val continues = i < sorted.size && (sorted[i].second - sorted[i - 1].second == 1L)
            if (!continues) {
                val runLen = i - runStart
                if (runLen >= 3) {
                    chains += Group4ConsecutiveChain(
                        numbers = sorted.subList(runStart, i).map { it.first },
                    )
                }
                runStart = i
            }
        }

        // 3) Maximal arithmetic sequences of step +10 (k >= 2)
        val valueToStr = HashMap<Long, String>(sorted.size * 2)
        for ((str, value) in sorted) {
            valueToStr[value] = str
        }
        val step10List = mutableListOf<Group4Step10Sequence>()
        val visitedStep10 = HashSet<Long>(sorted.size)
        for ((numStr, value) in sorted) {
            if (value in visitedStep10) continue
            if (valueToStr.containsKey(value - 10L)) continue
            if (!valueToStr.containsKey(value + 10L)) continue

            val seq = mutableListOf(numStr)
            visitedStep10.add(value)
            var nextVal = value + 10L
            while (valueToStr.containsKey(nextVal)) {
                seq += valueToStr.getValue(nextVal)
                visitedStep10.add(nextVal)
                nextVal += 10L
            }
            if (seq.size >= 2) {
                step10List += Group4Step10Sequence(seq)
            }
        }

        return Triple(chains, pairs, step10List)
    }
}
