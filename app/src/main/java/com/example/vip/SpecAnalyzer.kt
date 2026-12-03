package com.example.vip

object SpecAnalyzer {

    fun analyzeHtml(rawHtml: String): VipAnalysisResult {
        val extraction = HtmlParagraphExtractor.extract(rawHtml)
        return analyzeExtraction(extraction)
    }

    fun analyzeSingleNumber(rawInput: String): AnalyzedNumber? {
        val digits = rawInput.filter { it.isDigit() }
        if (digits.length != 11 || !digits.startsWith("010")) return null
        return analyzeSingleString(digits, 0)
    }

    fun groupAcceptedIntoFirstThreeGroups(
        numbers: List<AnalyzedNumber>,
    ): List<RegistryGroupSection> {
        val acceptedWithRule = numbers.filter { it.isAccepted && it.primaryRule != null }
        val firstThreeGroups = listOf(
            ClassificationGroup.GROUP_1,
            ClassificationGroup.GROUP_2,
            ClassificationGroup.GROUP_3,
        )
        return firstThreeGroups.mapNotNull { group ->
            val groupRules = ClassificationRule.entries
                .filter { it.group == group }
                .sortedBy { it.priority }
            val nonEmptyBuckets = groupRules.mapNotNull { rule ->
                val sortedNumbers = acceptedWithRule
                    .filter { it.primaryRule == rule }
                    .sortedBy { it.number }
                if (sortedNumbers.isEmpty()) {
                    null
                } else {
                    RegistryRuleBucket(rule = rule, numbers = sortedNumbers)
                }
            }
            if (nonEmptyBuckets.isEmpty()) {
                null
            } else {
                RegistryGroupSection(group = group, ruleBuckets = nonEmptyBuckets)
            }
        }
    }

    fun analyzeExtraction(extraction: HtmlParagraphExtractionResult): VipAnalysisResult {
        val baseAnalyzed = extraction.uniqueNumbers.map { num ->
            val firstIdx = extraction.firstOccurrenceIndexByNumber[num] ?: 0
            analyzeSingleString(num, firstIdx)
        }

        val (chains, pairs, step10) = computeGroup4Relations(extraction.uniqueNumbers)
        val group4TagMap = buildMap<String, MutableList<String>> {
            chains.forEach { c ->
                c.numbers.forEach { n ->
                    getOrPut(n) { mutableListOf() }.add("سلسلة +١ (${c.length})")
                }
            }
            pairs.forEach { p ->
                getOrPut(p.first) { mutableListOf() }.add("زوج +١")
                getOrPut(p.second) { mutableListOf() }.add("زوج +١")
            }
            step10.forEach { s ->
                s.numbers.forEach { n ->
                    getOrPut(n) { mutableListOf() }.add("تتابع +١٠ (${s.length})")
                }
            }
        }

        val analyzedNumbers = baseAnalyzed.map { item ->
            val tags = group4TagMap[item.number]?.distinct().orEmpty()
            if (tags.isEmpty()) item else item.copy(group4Tags = tags)
        }

        val statsTable20 = build20RowStatsTable(
            extraction = extraction,
            analyzedNumbers = analyzedNumbers,
            chains = chains,
            pairs = pairs,
            step10 = step10,
        )

        val acceptedCount = analyzedNumbers.count { it.isAccepted }
        val rejectedCount = analyzedNumbers.size - acceptedCount
        val dualCount = analyzedNumbers.count { it.acceptanceStatus == AcceptanceStatus.ACCEPTED_DUAL }
        val refOnlyCount = analyzedNumbers.count { it.acceptanceStatus == AcceptanceStatus.ACCEPTED_REFERENCE_ONLY }
        val patOnlyCount = analyzedNumbers.count { it.acceptanceStatus == AcceptanceStatus.ACCEPTED_PATTERN_ONLY }

        val finalSummaryLine =
            "الإجمالي الفريد: ${analyzedNumbers.size} • مقبول: $acceptedCount " +
                "(مزدوج $dualCount | مرجعي $refOnlyCount | نمطي $patOnlyCount) • " +
                "مستبعد: $rejectedCount • المجموعة ٤: ${chains.size} سلسلة، ${pairs.size} زوج، ${step10.size} قفز(+١٠)"

        val prelim = VipAnalysisResult(
            extraction = extraction,
            analyzedNumbers = analyzedNumbers,
            consecutiveChains = chains,
            consecutivePairs = pairs,
            step10Sequences = step10,
            statsTable20 = statsTable20,
            finalSummaryLine = finalSummaryLine,
            markdownReport = "",
        )
        return prelim.copy(markdownReport = SpecReportFormatter.formatMarkdown(prelim))
    }

    internal fun analyzeSingleString(number: String, firstOccurrenceIndex: Int): AnalyzedNumber {
        val p3 = findPartitions(number, targetOrder = 3)
        val p4 = findPartitions(number, targetOrder = 4)
        val p5 = findPartitions(number, targetOrder = 5)

        val patterns = matchPatterns(number)
        val hasPatterns = patterns.isNotEmpty()
        val matchedRules = mutableListOf<ClassificationRule>()

        // Group 1 rules (1.1..1.6)
        if (p3.isNotEmpty()) {
            if (hasPatterns) matchedRules += ClassificationRule.RULE_1_1
            else matchedRules += ClassificationRule.RULE_1_2
        }
        if (p4.isNotEmpty()) {
            if (hasPatterns) matchedRules += ClassificationRule.RULE_1_3
            else matchedRules += ClassificationRule.RULE_1_4
        }
        if (p5.isNotEmpty()) {
            if (hasPatterns) matchedRules += ClassificationRule.RULE_1_5
            else matchedRules += ClassificationRule.RULE_1_6
        }

        // Group 2 rules (2.1..2.5)
        if (patterns.size >= 3) {
            matchedRules += ClassificationRule.RULE_2_1
        } else if (patterns.size == 2) {
            matchedRules += ClassificationRule.RULE_2_2
        }
        if (patterns.any { it == PatternId.PATTERN_1 || it == PatternId.PATTERN_3 || it == PatternId.PATTERN_5 }) {
            matchedRules += ClassificationRule.RULE_2_3
        }
        if (patterns.any { it == PatternId.PATTERN_2 || it == PatternId.PATTERN_6 }) {
            matchedRules += ClassificationRule.RULE_2_4
        }
        if (patterns.any { it == PatternId.PATTERN_4 || it == PatternId.PATTERN_7 }) {
            matchedRules += ClassificationRule.RULE_2_5
        }

        // Group 3 rules (3.1..3.4)
        val tail = number.substring(3) // 8 digits s[3..10]
        val distinctTailDigits = tail.toSet().size
        val maxTailDigitFreq = tail.groupingBy { it }.eachCount().values.maxOrNull() ?: 0
        val isFourPairsInTail = tail[0] == tail[1] && tail[2] == tail[3] && tail[4] == tail[5] && tail[6] == tail[7]
        val hasSymmetricEnd = (number.endsWith("00") && (0..6 step 2).any { tail[it] == tail[it + 1] }) ||
            (tail[4] == tail[6] && tail[5] == tail[7] && tail[4] != tail[5]) ||
            (tail[4] == tail[7] && tail[5] == tail[6] && tail[4] != tail[5])

        if (distinctTailDigits <= 3) matchedRules += ClassificationRule.RULE_3_1
        if (maxTailDigitFreq >= 5) matchedRules += ClassificationRule.RULE_3_2
        if (isFourPairsInTail) matchedRules += ClassificationRule.RULE_3_3
        if (hasSymmetricEnd) matchedRules += ClassificationRule.RULE_3_4

        val sortedRules = matchedRules.distinct().sortedBy { it.priority }
        val primaryRule = sortedRules.firstOrNull()

        val hasPartition = p3.isNotEmpty() || p4.isNotEmpty() || p5.isNotEmpty()
        val acceptanceStatus = when {
            hasPartition && hasPatterns -> AcceptanceStatus.ACCEPTED_DUAL
            hasPartition -> AcceptanceStatus.ACCEPTED_REFERENCE_ONLY
            hasPatterns || primaryRule != null -> AcceptanceStatus.ACCEPTED_PATTERN_ONLY
            else -> AcceptanceStatus.REJECTED
        }

        return AnalyzedNumber(
            number = number,
            firstOccurrenceIndex = firstOccurrenceIndex,
            p3Partitions = p3,
            p4Partitions = p4,
            p5Partitions = p5,
            matchedPatterns = patterns,
            allMatchedRules = sortedRules,
            primaryRule = primaryRule,
            acceptanceStatus = acceptanceStatus,
        )
    }

    internal fun findPartitions(number: String, targetOrder: Int): List<ReferencePartition> {
        val results = LinkedHashMap<String, ReferencePartition>()
        val path = ArrayList<ReferenceUnit>(targetOrder)

        fun dfs(pos: Int) {
            val remainingUnits = targetOrder - path.size
            val remainingChars = number.length - pos
            if (remainingUnits == 0) {
                if (pos == number.length) {
                    val partition = ReferencePartition(order = targetOrder, units = path.toList())
                    results.putIfAbsent(partition.formatted, partition)
                }
                return
            }
            if (remainingChars < remainingUnits || remainingChars > remainingUnits * 6) return

            val candidates = ReferenceRepository.unitsByFirstChar[number[pos]].orEmpty()
            for (unit in candidates) {
                val len = unit.code.length
                if (pos + len <= number.length && number.regionMatches(pos, unit.code, 0, len)) {
                    path.add(unit)
                    dfs(pos + len)
                    path.removeAt(path.lastIndex)
                }
            }
        }

        dfs(0)
        return results.values.sortedBy { it.formatted }
    }

    internal fun matchPatterns(s: String): List<PatternId> {
        if (s.length != 11) return emptyList()
        val tail = s.substring(3) // s[3..10]
        val matched = mutableListOf<PatternId>()

        // Pattern 1: 5+ identical consecutive digits in s[0..10]
        if (hasConsecutiveIdenticalRun(s, minLen = 5)) {
            matched += PatternId.PATTERN_1
        }

        // Pattern 2: 3+ consecutive repeated-digit pairs (AA BB CC) in s[0..10]
        if (hasThreeConsecutivePairs(s)) {
            matched += PatternId.PATTERN_2
        }

        // Pattern 3: Repeating blocks ABABAB, ABCABC, or ABCDABCD in s[0..10]
        if (hasRepeatingBlockPattern(s)) {
            matched += PatternId.PATTERN_3
        }

        // Pattern 4: 4+ consecutive ascending or descending digits (step +1 or -1) in s[0..10]
        if (hasMonotonicSequence(s, minLen = 4)) {
            matched += PatternId.PATTERN_4
        }

        // Pattern 5: Palindrome substring of length >= 6 in s[0..10]
        if (hasPalindromeSubstring(s, minLen = 6)) {
            matched += PatternId.PATTERN_5
        }

        // Pattern 6: 4 identical consecutive digits OR enclosing identical 3-digit wings in tail
        if (hasConsecutiveIdenticalRun(s, minLen = 4) ||
            (tail.substring(0, 3) == tail.substring(5, 8)) ||
            (tail.substring(0, 2) == tail.substring(6, 8) && tail[0] == tail[1])
        ) {
            matched += PatternId.PATTERN_6
        }

        // Pattern 7: Adjacent triplets (AAABBB) OR ends with 000+
        if (hasAdjacentTriplets(s) || s.endsWith("000")) {
            matched += PatternId.PATTERN_7
        }

        return matched
    }

    private fun hasConsecutiveIdenticalRun(s: String, minLen: Int): Boolean {
        var run = 1
        for (i in 1 until s.length) {
            if (s[i] == s[i - 1]) {
                run++
                if (run >= minLen) return true
            } else {
                run = 1
            }
        }
        return false
    }

    private fun hasThreeConsecutivePairs(s: String): Boolean {
        for (i in 0..(s.length - 6)) {
            if (s[i] == s[i + 1] && s[i + 2] == s[i + 3] && s[i + 4] == s[i + 5]) {
                return true
            }
        }
        return false
    }

    private fun hasRepeatingBlockPattern(s: String): Boolean {
        // ABABAB (6 chars)
        for (i in 0..(s.length - 6)) {
            val ab = s.substring(i, i + 2)
            if (s.substring(i + 2, i + 4) == ab && s.substring(i + 4, i + 6) == ab && ab[0] != ab[1]) {
                return true
            }
        }
        // ABCABC (6 chars)
        for (i in 0..(s.length - 6)) {
            val abc = s.substring(i, i + 3)
            if (s.substring(i + 3, i + 6) == abc && abc.toSet().size > 1) {
                return true
            }
        }
        // ABCDABCD (8 chars)
        for (i in 0..(s.length - 8)) {
            val abcd = s.substring(i, i + 4)
            if (s.substring(i + 4, i + 8) == abcd && abcd.toSet().size > 1) {
                return true
            }
        }
        return false
    }

    private fun hasMonotonicSequence(s: String, minLen: Int): Boolean {
        var asc = 1
        var desc = 1
        for (i in 1 until s.length) {
            val diff = s[i] - s[i - 1]
            asc = if (diff == 1) asc + 1 else 1
            desc = if (diff == -1) desc + 1 else 1
            if (asc >= minLen || desc >= minLen) return true
        }
        return false
    }

    private fun hasPalindromeSubstring(s: String, minLen: Int): Boolean {
        for (start in 0..(s.length - minLen)) {
            for (end in (start + minLen)..s.length) {
                val sub = s.substring(start, end)
                if (sub == sub.reversed() && sub.toSet().size >= 2) {
                    return true
                }
            }
        }
        return false
    }

    private fun hasAdjacentTriplets(s: String): Boolean {
        for (i in 0..(s.length - 6)) {
            if (s[i] == s[i + 1] && s[i + 1] == s[i + 2] &&
                s[i + 3] == s[i + 4] && s[i + 4] == s[i + 5]
            ) {
                return true
            }
        }
        return false
    }

    internal fun computeGroup4Relations(
        uniqueNumbers: List<String>,
    ): Triple<List<Group4ConsecutiveChain>, List<Group4Pair>, List<Group4Step10Sequence>> {
        if (uniqueNumbers.size < 2) {
            return Triple(emptyList(), emptyList(), emptyList())
        }

        val sorted = uniqueNumbers
            .map { it to it.toLong() }
            .sortedBy { it.second }

        val chains = mutableListOf<Group4ConsecutiveChain>()
        val pairs = mutableListOf<Group4Pair>()

        var runStart = 0
        for (i in 1..sorted.size) {
            val continues = i < sorted.size && (sorted[i].second - sorted[i - 1].second == 1L)
            if (!continues) {
                val runLen = i - runStart
                if (runLen >= 3) {
                    chains += Group4ConsecutiveChain(
                        numbers = sorted.subList(runStart, i).map { it.first },
                    )
                } else if (runLen == 2) {
                    pairs += Group4Pair(
                        first = sorted[runStart].first,
                        second = sorted[runStart + 1].first,
                    )
                }
                runStart = i
            }
        }

        // Maximal arithmetic chains of step +10
        val valueToStr = sorted.associate { it.second to it.first }
        val step10List = mutableListOf<Group4Step10Sequence>()
        val visitedStep10 = HashSet<Long>()
        for ((numStr, value) in sorted) {
            if (value in visitedStep10) continue
            // Only start from sequence head (value - 10 not present)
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

    private fun build20RowStatsTable(
        extraction: HtmlParagraphExtractionResult,
        analyzedNumbers: List<AnalyzedNumber>,
        chains: List<Group4ConsecutiveChain>,
        pairs: List<Group4Pair>,
        step10: List<Group4Step10Sequence>,
    ): List<StatRow20> {
        val accepted = analyzedNumbers.count { it.isAccepted }
        val rejected = analyzedNumbers.size - accepted
        val refOnly = analyzedNumbers.count { it.acceptanceStatus == AcceptanceStatus.ACCEPTED_REFERENCE_ONLY }
        val dual = analyzedNumbers.count { it.acceptanceStatus == AcceptanceStatus.ACCEPTED_DUAL }
        val patOnly = analyzedNumbers.count { it.acceptanceStatus == AcceptanceStatus.ACCEPTED_PATTERN_ONLY }

        fun ruleCount(rule: ClassificationRule): Int =
            analyzedNumbers.count { it.primaryRule == rule }

        val g1Count = analyzedNumbers.count { it.primaryGroup == ClassificationGroup.GROUP_1 }
        val g2Count = analyzedNumbers.count { it.primaryGroup == ClassificationGroup.GROUP_2 }
        val g3Count = analyzedNumbers.count { it.primaryGroup == ClassificationGroup.GROUP_3 }

        return listOf(
            StatRow20(1, "إجمالي الظهورات الخام في <p>", extraction.rawOccurrences.size, "بما في ذلك التكرارات"),
            StatRow20(2, "إجمالي الأرقام الفريدة (010)", analyzedNumbers.size, "بعد إزالة التكرار"),
            StatRow20(3, "إجمالي الأرقام المقبولة", accepted, "مطابقة للتقسيم أو الأنماط"),
            StatRow20(4, "إجمالي الأرقام المستبعدة", rejected, "خارج القواعد المعتمدة"),
            StatRow20(5, "مقبول مرجعيًا فقط", refOnly, "تقسيم مرجعي بدون نمط"),
            StatRow20(6, "مقبول مزدوج (مرجعي + نمطي)", dual, "أعلى أولوية تصنيف"),
            StatRow20(7, "مقبول نمطيًا فقط", patOnly, "نمط أو معيار مساعد بدون تقسيم"),
            StatRow20(8, "المجموعة ١ — التصنيف المرجعي الكامل", g1Count, "القواعد ١.١ إلى ١.٦"),
            StatRow20(9, "  └ القاعدة ١.١ (P₃ + نمط)", ruleCount(ClassificationRule.RULE_1_1)),
            StatRow20(10, "  └ القاعدة ١.٢ (P₃ مرجعي فقط)", ruleCount(ClassificationRule.RULE_1_2)),
            StatRow20(11, "  └ القاعدة ١.٣ (P₄ + نمط)", ruleCount(ClassificationRule.RULE_1_3)),
            StatRow20(12, "  └ القاعدة ١.٤ (P₄ مرجعي فقط)", ruleCount(ClassificationRule.RULE_1_4)),
            StatRow20(13, "  └ القاعدة ١.٥ (P₅ + نمط)", ruleCount(ClassificationRule.RULE_1_5)),
            StatRow20(14, "  └ القاعدة ١.٦ (P₅ مرجعي فقط)", ruleCount(ClassificationRule.RULE_1_6)),
            StatRow20(15, "المجموعة ٢ — الأنماط الهيكلية", g2Count, "القواعد ٢.١ إلى ٢.٥"),
            StatRow20(16, "المجموعة ٣ — المعايير المساعدة", g3Count, "القواعد ٣.١ إلى ٣.٤"),
            StatRow20(17, "المجموعة ٤ — سلاسل متتالية (+١، طول ≥ ٣)", chains.size),
            StatRow20(18, "المجموعة ٤ — أزواج متتالية (+١)", pairs.size),
            StatRow20(19, "المجموعة ٤ — متواليات قفز (+١٠)", step10.size),
            StatRow20(20, "عدد وسوم <p> المفحوصة", extraction.sourceParagraphCount),
        )
    }
}
