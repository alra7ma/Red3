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
    val order: Int, // 3, 4, or 5
    val units: List<ReferenceUnit>,
    val formatted: String = units.joinToString(" + ") { it.code },
)

enum class PatternId(
    val code: String,
    val title: String,
    val description: String,
) {
    PATTERN_1(
        code = "نمط ١",
        title = "010000ABCDE",
        description = "ست خانات بادئة ثابتة 010000 متبوعة بـ ٥ خانات (010000ABCDE).",
    ),
    PATTERN_2(
        code = "نمط ٢",
        title = "010ABCDABCD",
        description = "تكرار مقطع رباعي متطابق بعد 010 مباشرة (010ABCDABCD).",
    ),
    PATTERN_3(
        code = "نمط ٣",
        title = "010ABABCDCD",
        description = "زوجان متكرران متتاليان بعد 010 (010ABABCDCD).",
    ),
    PATTERN_4(
        code = "نمط ٤",
        title = "010AABBCCDD",
        description = "أربعة أزواج متماثلة متتالية بعد 010 (010AABBCCDD).",
    ),
    PATTERN_5(
        code = "نمط ٥",
        title = "010ABCDDCBA",
        description = "تناظر مرآتي للخانات الثماني بعد 010 (010ABCDDCBA).",
    ),
    PATTERN_6(
        code = "نمط ٦",
        title = "010ABCBA010",
        description = "إحاطة 010 بالطرفين مع تناظر خماسي بالمنتصف (010ABCBA010).",
    ),
    PATTERN_7(
        code = "نمط ٧",
        title = "نهاية تصاعدية",
        description = "آخر ٤ خانات تصاعدية (0123..6789) أو آخر ٥ خانات تصاعدية (01234..56789).",
    ),
}

enum class AcceptanceStatus(val arabicLabel: String) {
    ACCEPTED_REFERENCE_ONLY("مرجعي فقط"),
    ACCEPTED_DUAL("مزدوج"),
    ACCEPTED_PATTERN_ONLY("نمطي فقط"),
    REJECTED("مستبعد"),
}

enum class ClassificationGroup(val code: String, val arabicName: String) {
    GROUP_1("المجموعة ١", "الأولوية العليا"),
    GROUP_2("المجموعة ٢", "الأولوية الوسطى"),
    GROUP_3("المجموعة ٣", "الأنماط الهيكلية"),
    GROUP_4("المجموعة ٤", "العلاقات (+١ / +١٠)"),
    NONE("مستبعد", "خارج المواصفة"),
}

enum class ClassificationRule(
    val code: String,
    val group: ClassificationGroup,
    val priority: Int,
    val title: String,
) {
    RULE_1_1("1.1", ClassificationGroup.GROUP_1, 1, "P₃(S) ≠ ∅"),
    RULE_1_2("1.2", ClassificationGroup.GROUP_1, 2, "P₄(S) ≠ ∅"),
    RULE_1_3("1.3", ClassificationGroup.GROUP_1, 3, "النمط 4: 010AABBCCDD"),
    RULE_1_4("1.4", ClassificationGroup.GROUP_1, 4, "تقسيم من 5 وحدات فيه وحدة خماسية"),
    RULE_1_5("1.5", ClassificationGroup.GROUP_1, 5, "تقسيم من 5 وحدات فيه وحدتان ثلاثيتان متجاورتان"),
    RULE_1_6("1.6", ClassificationGroup.GROUP_1, 6, "تقسيم من 5 وحدات وحدته الأخيرة رباعية"),

    RULE_2_1("2.1", ClassificationGroup.GROUP_2, 7, "تقسيم من 5 وحدات فيه وحدة رباعية"),
    RULE_2_2("2.2", ClassificationGroup.GROUP_2, 8, "تقسيم من 5 وحدات فيه وحدتان ثلاثيتان غير متجاورتين"),
    RULE_2_3("2.3", ClassificationGroup.GROUP_2, 9, "بقية من لهم P₅(S) ≠ ∅"),
    RULE_2_4("2.4", ClassificationGroup.GROUP_2, 10, "النمط 7 (نهاية تصاعدية)"),
    RULE_2_5("2.5", ClassificationGroup.GROUP_2, 11, "النمط 1: 010000ABCDE"),

    RULE_3_1("3.1", ClassificationGroup.GROUP_3, 12, "النمط 3: 010ABABCDCD"),
    RULE_3_2("3.2", ClassificationGroup.GROUP_3, 13, "النمط 2: 010ABCDABCD"),
    RULE_3_3("3.3", ClassificationGroup.GROUP_3, 14, "النمط 6: 010ABCBA010"),
    RULE_3_4("3.4", ClassificationGroup.GROUP_3, 15, "النمط 5: 010ABCDDCBA"),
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
) {
    val isAccepted: Boolean
        get() = acceptanceStatus != AcceptanceStatus.REJECTED

    val primaryGroup: ClassificationGroup
        get() = primaryRule?.group ?: ClassificationGroup.NONE

    val bestPartition: ReferencePartition?
        get() = p3Partitions.firstOrNull()
            ?: p4Partitions.firstOrNull()
            ?: p5Partitions.firstOrNull()

    val allPartitions: List<ReferencePartition>
        get() = p3Partitions + p4Partitions + p5Partitions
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
    VAULT("الخزنة"),
    STATS("الإحصاءات"),
    AI_ANALYST("المحلل"),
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
