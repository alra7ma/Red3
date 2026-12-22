package com.example.vip

enum class ReferenceUnitCategory(val arabicTitle: String) {
    SPECIAL("الوحدات الخاصة (البادئات)"),
    SINGLE("الآحاد (0–9)"),
    DOUBLE("الأزواج المرجعية"),
    TRIPLE("الثلاثيات المرجعية"),
    QUAD("الرباعيات المرجعية"),
    QUINT("الخماسيات المرجعية"),
    SEXTUPLE("السداسيات المرجعية"),
}

data class ReferenceUnit(
    val code: String,
    val category: ReferenceUnitCategory,
    val description: String = "",
)

data class NumberOccurrence(
    val rawFormatted: String,
    val number: String,
    val paragraphIndex: Int,
    val occurrenceIndex: Int,
)

data class MatchedParagraphRecord(
    val paragraphIndex: Int,
    val cleanText: String,
    val extractedNumbers: List<String>,
)

data class HtmlParagraphExtractionResult(
    val rawOccurrences: List<NumberOccurrence>,
    val uniqueNumbers: List<String>,
    val firstOccurrenceIndexByNumber: Map<String, Int>,
    val sourceParagraphCount: Int,
    val matchedParagraphRecords: List<MatchedParagraphRecord>,
)

data class ReferencePartition(
    val order: Int, // 3, 4, 5 (and 6, 7 for Flex)
    val units: List<ReferenceUnit>,
    val formatted: String = units.joinToString(" + ") { it.code },
)

enum class PatternId(
    val code: String,
    val title: String,
    val description: String,
) {
    PATTERN_1(
        code = "نمط 1",
        title = "010000ABCDE",
        description = "ست خانات بادئة ثابتة 010000 متبوعة بـ 5 خانات (010000ABCDE).",
    ),
    PATTERN_2(
        code = "نمط 2",
        title = "010ABCDABCD",
        description = "تكرار مقطع رباعي متطابق بعد 010 مباشرة (010ABCDABCD).",
    ),
    PATTERN_3(
        code = "نمط 3",
        title = "010ABABCDCD",
        description = "زوجان متكرران متتاليان بعد 010 (010ABABCDCD).",
    ),
    PATTERN_4(
        code = "نمط 4",
        title = "010AABBCCDD",
        description = "أربعة أزواج متماثلة متتالية بعد 010 (010AABBCCDD).",
    ),
    PATTERN_5(
        code = "نمط 5",
        title = "010ABCDDCBA",
        description = "تناظر مرآتي للخانات الثماني بعد 010 (010ABCDDCBA).",
    ),
    PATTERN_6(
        code = "نمط 6",
        title = "010ABCBA010",
        description = "إحاطة 010 بالطرفين مع تناظر خماسي بالمنتصف (010ABCBA010).",
    ),
    PATTERN_7(
        code = "نمط 7",
        title = "نهاية تصاعدية",
        description = "آخر 4 خانات تصاعدية (0123..6789) أو آخر 5 خانات تصاعدية (01234..56789).",
    ),
}

enum class AcceptanceStatus(val arabicLabel: String) {
    ACCEPTED_REFERENCE_ONLY("مرجعي فقط"),
    ACCEPTED_DUAL("مزدوج"),
    ACCEPTED_PATTERN_ONLY("نمطي فقط"),
    REJECTED("مستبعد"),
}

enum class ClassificationGroup(val code: String, val arabicName: String) {
    GROUP_1("المجموعة 1", "الأولوية العليا"),
    GROUP_2("المجموعة 2", "الأولوية الوسطى"),
    GROUP_3("المجموعة 3", "الأنماط الهيكلية"),
    GROUP_4("المجموعة 4", "العلاقات (+1 / +10)"),
    NONE("مستبعد", "خارج المواصفة"),
}

enum class ClassificationRule(
    val code: String,
    val group: ClassificationGroup,
    val priority: Int,
    val title: String,
) {
    RULE_1_1("1.1", ClassificationGroup.GROUP_1, 1, "تقسيم ثلاثي فائق"),
    RULE_1_2("1.2", ClassificationGroup.GROUP_1, 2, "تقسيم رباعي مميز"),
    RULE_1_3("1.3", ClassificationGroup.GROUP_1, 3, "أربعة أزواج متتالية 010AABBCCDD"),
    RULE_1_4("1.4", ClassificationGroup.GROUP_1, 4, "يتضمن خماسية"),
    RULE_1_5("1.5", ClassificationGroup.GROUP_1, 5, "ثلاثيتان متجاورتان"),
    RULE_1_6("1.6", ClassificationGroup.GROUP_1, 6, "نهاية رباعية"),

    RULE_2_1("2.1", ClassificationGroup.GROUP_2, 7, "يتضمن رباعية"),
    RULE_2_2("2.2", ClassificationGroup.GROUP_2, 8, "ثلاثيتان متباعدتان"),
    RULE_2_3("2.3", ClassificationGroup.GROUP_2, 9, "تقسيم خماسي عام"),
    RULE_2_4("2.4", ClassificationGroup.GROUP_2, 10, "نهاية تصاعدية"),
    RULE_2_5("2.5", ClassificationGroup.GROUP_2, 11, "بداية 010000"),

    RULE_3_1("3.1", ClassificationGroup.GROUP_3, 12, "تكرار مزدوج (ABABCDCD)"),
    RULE_3_2("3.2", ClassificationGroup.GROUP_3, 13, "تكرار رباعي متطابق (ABCDABCD)"),
    RULE_3_3("3.3", ClassificationGroup.GROUP_3, 14, "مرآة بكامل الرقم 010ABCBA010"),
    RULE_3_4("3.4", ClassificationGroup.GROUP_3, 15, "مرآة ثمانية (ABCDDCBA)"),

    RULE_2_6("2.6", ClassificationGroup.GROUP_2, 16, "تقسيم سداسي (6 وحدات)"),
    RULE_2_7("2.7", ClassificationGroup.GROUP_2, 17, "تقسيم سباعي (7 وحدات)"),
}

data class AnalyzedNumber(
    val number: String,
    val firstOccurrenceIndex: Int,
    val p3Partitions: List<ReferencePartition>,
    val p4Partitions: List<ReferencePartition>,
    val p5Partitions: List<ReferencePartition>,
    val matchedPatterns: List<PatternId>,
    val allMatchedRules: List<ClassificationRule>,
    val primaryRule: ClassificationRule?,
    val acceptanceStatus: AcceptanceStatus,
    val group4Tags: List<String> = emptyList(),
    val p6Partitions: List<ReferencePartition> = emptyList(),
    val p7Partitions: List<ReferencePartition> = emptyList(),
) {
    val isAccepted: Boolean
        get() = acceptanceStatus != AcceptanceStatus.REJECTED

    val primaryGroup: ClassificationGroup
        get() = primaryRule?.group ?: ClassificationGroup.NONE

    val bestPartition: ReferencePartition?
        get() = p3Partitions.firstOrNull()
            ?: p4Partitions.firstOrNull()
            ?: p5Partitions.firstOrNull()
            ?: p6Partitions.firstOrNull()
            ?: p7Partitions.firstOrNull()

    val allPartitions: List<ReferencePartition>
        get() = p3Partitions + p4Partitions + p5Partitions + p6Partitions + p7Partitions
}

data class Group4ConsecutiveChain(
    val numbers: List<String>,
) {
    val start: String get() = numbers.first()
    val end: String get() = numbers.last()
    val length: Int get() = numbers.size
}

data class Group4Pair(
    val first: String,
    val second: String,
)

data class Group4Step10Sequence(
    val numbers: List<String>,
) {
    val start: String get() = numbers.first()
    val end: String get() = numbers.last()
    val length: Int get() = numbers.size
}

data class StatRow20(
    val index: Int,
    val label: String,
    val count: Int,
    val note: String = "",
)

data class VipAnalysisResult(
    val extraction: HtmlParagraphExtractionResult,
    val analyzedNumbers: List<AnalyzedNumber>,
    val consecutiveChains: List<Group4ConsecutiveChain>,
    val consecutivePairs: List<Group4Pair>,
    val step10Sequences: List<Group4Step10Sequence>,
    val statsTable20: List<StatRow20>,
    val finalSummaryLine: String,
    val markdownReport: String,
    val analyzedAtMs: Long = System.currentTimeMillis(),
    val referenceOnlyCount: Int = analyzedNumbers.count { it.acceptanceStatus == AcceptanceStatus.ACCEPTED_REFERENCE_ONLY },
    val dualCount: Int = analyzedNumbers.count { it.acceptanceStatus == AcceptanceStatus.ACCEPTED_DUAL },
    val patternOnlyCount: Int = analyzedNumbers.count { it.acceptanceStatus == AcceptanceStatus.ACCEPTED_PATTERN_ONLY },
    val acceptedCount: Int = referenceOnlyCount + dualCount + patternOnlyCount,
    val rejectedCount: Int = analyzedNumbers.size - acceptedCount,
)

data class VipExtractionProgress(
    val isRunning: Boolean = false,
    val batchNumber: Int = 0,
    val scrollIndex: Int = 0,
    val stagnantCount: Int = 0,
    val stagnantLimit: Int = 10,
    val detectedCount: Int = 0,
    val targetCount: Long? = null,
    val statusText: String = "",
    val completionNotice: String? = null,
    val errorText: String? = null,
)

data class VipAnalysisTelemetry(
    val analyzedCount: Int = 0,
    val totalCount: Int = 0,
    val itemsPerSecond: Int = 0,
    val estimatedRemainingMs: Long = 0L,
) {
    val fraction: Float
        get() = if (totalCount <= 0) 0f else (analyzedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
}

enum class VipTab(val arabicTitle: String) {
    EXTRACT("الاستخراج"),
    REGISTRY("السجل"),
    FAMILIES("العائلات"),
    STATS("الإحصاءات"),
    VAULT("الخزنة"),
}

data class RegistryRuleBucket(
    val rule: ClassificationRule,
    val numbers: List<AnalyzedNumber>,
)

data class RegistryGroupSection(
    val group: ClassificationGroup,
    val ruleBuckets: List<RegistryRuleBucket>,
) {
    val totalCount: Int
        get() = ruleBuckets.sumOf { it.numbers.size }
}
