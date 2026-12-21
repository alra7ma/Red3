package com.example.vip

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

object VipMetricsCalculator {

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
