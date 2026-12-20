package com.example.vip

import kotlin.math.abs

data class VipNumberMetrics(
    val number: String,
    val rarityScore: Int,
    val phoneticScore: Int,
    val mirrorPairs: List<Pair<Int, Int>>,
    val hasMirrorOrPalindrome: Boolean,
)

data class FamilyStepSequence(
    val step: Long,
    val stepLabel: String,
    val numbers: List<String>,
) {
    val start: String get() = numbers.first()
    val end: String get() = numbers.last()
    val length: Int get() = numbers.size
}

data class FamilyStepBucket(
    val step: Long,
    val chains: List<FamilyStepSequence>,
    val pairs: List<FamilyStepSequence>,
) {
    val totalCount: Int get() = chains.size + pairs.size
}

enum class RegistrySortMode(val label: String) {
    SPEC_ORDER("ترتيب المواصفة"),
    RAREST_FIRST("الأندر أولاً"),
    MOST_PHONETIC("الأسلس نطقاً"),
}

object VipMetricsCalculator {

    fun computeMetrics(item: AnalyzedNumber): VipNumberMetrics {
        val number = item.number
        val rarity = computeRarityScore(item)
        val phonetic = computePhoneticScore(number)
        val mirror = computeMirrorLens(number, item.matchedPatterns)

        return VipNumberMetrics(
            number = number,
            rarityScore = rarity,
            phoneticScore = phonetic,
            mirrorPairs = mirror.pairs,
            hasMirrorOrPalindrome = mirror.hasSymmetry,
        )
    }

    /**
     * #8: Deterministic Rarity Score (0..100) computed purely from SpecAnalyzer output
     * and digit characteristics without touching Spec acceptance rules.
     */
    fun computeRarityScore(item: AnalyzedNumber): Int {
        if (!item.isAccepted) return 0
        val s = item.number
        var score = 0

        // Group baseline weight
        score += when (item.primaryGroup) {
            ClassificationGroup.GROUP_1 -> 44
            ClassificationGroup.GROUP_2 -> 28
            ClassificationGroup.GROUP_3 -> 22
            else -> 0
        }

        // Partition order richness
        if (item.p3Partitions.isNotEmpty()) score += 20
        else if (item.p4Partitions.isNotEmpty()) score += 13
        else if (item.p5Partitions.isNotEmpty()) score += 6

        // Dual bonus (Reference + Structural Pattern)
        if (item.acceptanceStatus == AcceptanceStatus.ACCEPTED_DUAL) score += 10

        // Longest reference unit + Special prefix bonuses
        val allUnits = item.allPartitions.asSequence().flatMap { it.units.asSequence() }.toList()
        val maxUnitLen = allUnits.maxOfOrNull { it.code.length } ?: 1
        score += when {
            maxUnitLen >= 6 -> 14
            maxUnitLen == 5 -> 10
            maxUnitLen == 4 -> 6
            maxUnitLen == 3 -> 3
            else -> 0
        }
        val maxSpecialPrefix = allUnits
            .filter { it.category == ReferenceUnitCategory.SPECIAL }
            .maxOfOrNull { it.code.length } ?: 0
        score += when {
            maxSpecialPrefix >= 6 -> 8
            maxSpecialPrefix == 5 -> 5
            maxSpecialPrefix == 4 -> 3
            else -> 0
        }

        // Pattern richness (multiple structural patterns)
        score += (item.matchedPatterns.size * 5).coerceAtMost(14)

        // Tail concentration & digit simplicity across suffix S[3..10]
        val suffix = if (s.length == 11) s.substring(3) else s
        val distinctSuffix = suffix.toSet().size
        score += when {
            distinctSuffix <= 2 -> 12
            distinctSuffix == 3 -> 8
            distinctSuffix == 4 -> 4
            else -> 0
        }

        // Group 4 cluster bonus
        if (item.group4Tags.isNotEmpty()) score += 4

        return score.coerceIn(1, 100)
    }

    /**
     * #47: Phonetic & Rhythm Memorability Score (0..100).
     */
    fun computePhoneticScore(number: String): Int {
        if (number.length != 11 || !number.startsWith("010")) return 0
        val suffix = number.substring(3) // 8 digits

        // 1) Low distinct digit count improves vocal recall
        val distinct = suffix.toSet().size
        var score = when {
            distinct <= 2 -> 42
            distinct == 3 -> 35
            distinct == 4 -> 27
            distinct == 5 -> 18
            distinct == 6 -> 10
            else -> 4
        }

        // 2) Adjacent identical digit pairs (double/triple runs)
        var equalAdjacents = 0
        var maxRun = 1
        var currentRun = 1
        for (i in 1 until suffix.length) {
            if (suffix[i] == suffix[i - 1]) {
                equalAdjacents++
                currentRun++
                if (currentRun > maxRun) maxRun = currentRun
            } else {
                currentRun = 1
            }
        }
        score += (equalAdjacents * 7).coerceAtMost(24)
        if (maxRun >= 3) score += 8

        // 3) Rhythmic 2-digit or 4-digit repeats (ABAB / ABCDABCD / pairs)
        val hasAbab = (0..4).any { i ->
            suffix[i] == suffix[i + 2] && suffix[i + 1] == suffix[i + 3]
        }
        if (hasAbab) score += 14

        val firstHalf = suffix.substring(0, 4)
        val secondHalf = suffix.substring(4, 8)
        if (firstHalf == secondHalf) score += 16
        else if (suffix.substring(0, 2) == suffix.substring(2, 4) ||
            suffix.substring(4, 6) == suffix.substring(6, 8)
        ) {
            score += 9
        }

        // 4) Smooth monotonic step ending (e.g. 1234, 6789, 5432, or trailing 00/000)
        var trailingZeros = 0
        for (i in suffix.length - 1 downTo 0) {
            if (suffix[i] == '0') trailingZeros++ else break
        }
        score += (trailingZeros * 4).coerceAtMost(12)

        val tailDiff1 = suffix[5].code - suffix[4].code
        val tailDiff2 = suffix[6].code - suffix[5].code
        val tailDiff3 = suffix[7].code - suffix[6].code
        if (abs(tailDiff1) == 1 && tailDiff1 == tailDiff2 && tailDiff2 == tailDiff3) {
            score += 10
        }

        return score.coerceIn(10, 100)
    }

    private data class MirrorAnalysis(
        val pairs: List<Pair<Int, Int>>,
        val hasSymmetry: Boolean,
    )

    /**
     * #46: Mirror & Palindrome Lens.
     * Detects Pattern 5 (010ABCDDCBA), Pattern 6 (010ABCBA010),
     * suffix palindromes (length >= 4), and 2-digit mirror blocks across indices 0..10.
     */
    private fun computeMirrorLens(
        number: String,
        matchedPatterns: List<PatternId>,
    ): MirrorAnalysis {
        if (number.length != 11) return MirrorAnalysis(emptyList(), false)

        val pairs = LinkedHashSet<Pair<Int, Int>>()

        // Full Pattern 6: 010ABCBA010
        if (PatternId.PATTERN_6 in matchedPatterns ||
            (number[8] == '0' && number[9] == '1' && number[10] == '0' &&
                number[3] == number[7] && number[4] == number[6])
        ) {
            pairs += (0 to 8)
            pairs += (1 to 9)
            pairs += (2 to 10)
            pairs += (3 to 7)
            pairs += (4 to 6)
        }

        // Full Pattern 5: 010ABCDDCBA (indices 3..10)
        if (PatternId.PATTERN_5 in matchedPatterns ||
            (number[3] == number[10] && number[4] == number[9] &&
                number[5] == number[8] && number[6] == number[7])
        ) {
            pairs += (3 to 10)
            pairs += (4 to 9)
            pairs += (5 to 8)
            pairs += (6 to 7)
        }

        // Detect longest palindrome span inside S[3..10] (length >= 4)
        var bestStart = -1
        var bestEnd = -1
        for (start in 3..7) {
            for (end in 10 downTo start + 3) {
                if ((end - start + 1) <= (bestEnd - bestStart + 1)) break
                var l = start
                var r = end
                var isPal = true
                while (l < r) {
                    if (number[l] != number[r]) {
                        isPal = false
                        break
                    }
                    l++
                    r--
                }
                if (isPal) {
                    bestStart = start
                    bestEnd = end
                }
            }
        }

        if (bestStart != -1) {
            var l = bestStart
            var r = bestEnd
            while (l < r) {
                pairs += (l to r)
                l++
                r--
            }
        }

        // Detect symmetric 2-digit swap AB...BA in suffix blocks (e.g. 12..21)
        if (pairs.isEmpty()) {
            for (i in 3..8) {
                for (j in i + 2..9) {
                    if (number[i] == number[j + 1] && number[i + 1] == number[j] && number[i] != number[i + 1]) {
                        pairs += (i to j + 1)
                        pairs += (i + 1 to j)
                        break
                    }
                }
                if (pairs.isNotEmpty()) break
            }
        }

        val list = pairs.toList()
        return MirrorAnalysis(
            pairs = list,
            hasSymmetry = list.isNotEmpty(),
        )
    }

    /**
     * #7: Computes additional arithmetic sequences (+100 / +1000) across accepted numbers
     * strictly for the visual Family Explorer without modifying StatsTable20.
     */
    fun computeExtendedFamilySequences(
        acceptedUniqueNumbers: List<String>,
        steps: List<Long> = listOf(100L, 1000L),
    ): List<FamilyStepSequence> {
        if (acceptedUniqueNumbers.size < 2) return emptyList()
        val sorted = acceptedUniqueNumbers
            .distinct()
            .mapNotNull { str -> str.toLongOrNull()?.let { str to it } }
            .sortedBy { it.second }
        if (sorted.size < 2) return emptyList()

        val valueToStr = HashMap<Long, String>(sorted.size * 2)
        for ((str, v) in sorted) valueToStr[v] = str

        val results = mutableListOf<FamilyStepSequence>()
        for (step in steps) {
            val visited = HashSet<Long>()
            val label = "+${step}"
            for ((numStr, value) in sorted) {
                if (value in visited) continue
                if (valueToStr.containsKey(value - step)) continue
                if (!valueToStr.containsKey(value + step)) continue

                val seq = mutableListOf(numStr)
                visited.add(value)
                var next = value + step
                while (valueToStr.containsKey(next)) {
                    seq += valueToStr.getValue(next)
                    visited.add(next)
                    next += step
                }
                if (seq.size >= 2) {
                    results += FamilyStepSequence(
                        step = step,
                        stepLabel = label,
                        numbers = seq,
                    )
                }
            }
        }
        return results
    }

    /**
     * Computes family buckets for steps (+1, +10, +100, +1000) separating maximal
     * chains (length >= 3) from pairs (length == 2). Any number included in ANY chain
     * across ANY step is strictly excluded from ALL pairs across ALL steps.
     */
    fun computeFamilyStepBuckets(
        acceptedUniqueNumbers: List<String>,
        steps: List<Long> = listOf(1L, 10L, 100L, 1000L),
    ): Map<Long, FamilyStepBucket> {
        if (acceptedUniqueNumbers.size < 2) {
            return steps.associateWith { step ->
                FamilyStepBucket(step = step, chains = emptyList(), pairs = emptyList())
            }
        }

        val sorted = acceptedUniqueNumbers
            .distinct()
            .mapNotNull { str -> str.toLongOrNull()?.let { str to it } }
            .sortedBy { it.second }
        if (sorted.size < 2) {
            return steps.associateWith { step ->
                FamilyStepBucket(step = step, chains = emptyList(), pairs = emptyList())
            }
        }

        val valueToStr = HashMap<Long, String>(sorted.size * 2)
        for ((str, v) in sorted) valueToStr[v] = str

        val rawChainsByStep = LinkedHashMap<Long, List<FamilyStepSequence>>(steps.size)
        val rawPairsByStep = LinkedHashMap<Long, List<FamilyStepSequence>>(steps.size)
        val allChainNumbers = HashSet<String>()

        for (step in steps) {
            val visited = HashSet<Long>(sorted.size)
            val label = "+$step"
            val stepChains = mutableListOf<FamilyStepSequence>()
            val stepPairs = mutableListOf<FamilyStepSequence>()

            for ((numStr, value) in sorted) {
                if (value in visited) continue
                if (valueToStr.containsKey(value - step)) continue
                if (!valueToStr.containsKey(value + step)) continue

                val seq = mutableListOf(numStr)
                visited.add(value)
                var next = value + step
                while (valueToStr.containsKey(next)) {
                    seq += valueToStr.getValue(next)
                    visited.add(next)
                    next += step
                }

                when {
                    seq.size >= 3 -> {
                        stepChains += FamilyStepSequence(step = step, stepLabel = label, numbers = seq)
                        allChainNumbers.addAll(seq)
                    }
                    seq.size == 2 -> {
                        stepPairs += FamilyStepSequence(step = step, stepLabel = label, numbers = seq)
                    }
                }
            }

            rawChainsByStep[step] = stepChains
            rawPairsByStep[step] = stepPairs
        }

        return steps.associateWith { step ->
            val chains = rawChainsByStep[step].orEmpty()
            val pairs = rawPairsByStep[step].orEmpty().filter { pair ->
                pair.numbers.none { it in allChainNumbers }
            }
            FamilyStepBucket(
                step = step,
                chains = chains,
                pairs = pairs,
            )
        }
    }
}
