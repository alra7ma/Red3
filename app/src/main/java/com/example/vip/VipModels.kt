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
) {
    val formatted: String
        get() = units.joinToString("-") { it.code }
}

enum class PatternId(
    val code: String,
    val title: String,
    val description: String,
) {
    PATTERN_1(
        code = "نمط ١",
        title = "تكرار خماسي/سداسي متجاور",
        description = "تكرار ٥ أو ٦ خانات متطابقة متجاورة مثل 11111 أو 000000.",
    ),
    PATTERN_2(
        code = "نمط ٢",
        title = "أزواج متماثلة متتالية (٣+)",
        description = "ثلاثة أزواج متتالية أو أكثر مثل AABBCC أو AABBCCDD.",
    ),
    PATTERN_3(
        code = "نمط ٣",
        title = "تكرار كتلي متطابق",
        description = "تكرار مقطع ثنائي أو ثلاثي أو رباعي مثل ABABAB أو ABCABC أو ABCDABCD.",
    ),
    PATTERN_4(
        code = "نمط ٤",
        title = "تسلسل رقمي متصاعد/متنازل",
        description = "٤ خانات متتابعة صعودًا أو هبوطًا بمقدار ١ مثل 1234 أو 9876.",
    ),
    PATTERN_5(
        code = "نمط ٥",
        title = "تناظر مرآتي (Palindrome)",
        description = "مقطع متناظر مرآتيًا بطول ٦ خانات فأكثر مثل 123321 أو ABCDDCBA.",
    ),
    PATTERN_6(
        code = "نمط ٦",
        title = "تكرار رباعي أو إحاطة طرفية",
        description = "٤ خانات متطابقة متجاورة مثل 5555 أو تطابق الأطراف الثلاثية.",
    ),
    PATTERN_7(
        code = "نمط ٧",
        title = "ثلاثيات متجاورة أو نهاية صفرية",
        description = "ثلاثيتان متجاورتان (AAABBB) أو نهاية بثلاثة أصفار (000) فأكثر.",
    ),
}

enum class AcceptanceStatus(val arabicLabel: String) {
    ACCEPTED_REFERENCE_ONLY("مقبول مرجعيًا فقط"),
    ACCEPTED_DUAL("مقبول مزدوج"),
    ACCEPTED_PATTERN_ONLY("مقبول نمطيًا فقط"),
    REJECTED("مستبعد"),
}

enum class ClassificationGroup(val code: String, val arabicName: String) {
    GROUP_1("المجموعة ١", "التصنيف المرجعي الكامل (P₃ / P₄ / P₅)"),
    GROUP_2("المجموعة ٢", "التصنيف النمطي الهيكلي (الأنماط السبعة)"),
    GROUP_3("المجموعة ٣", "المعايير المساعدة والتركيبات المتنوعة"),
    GROUP_4("المجموعة ٤", "العلاقات التتابعية والقفز (+١ و+١٠)"),
    NONE("مستبعد", "خارج المعايير المعتمدة"),
}

enum class ClassificationRule(
    val code: String,
    val group: ClassificationGroup,
    val priority: Int,
    val title: String,
) {
    RULE_1_1("1.1", ClassificationGroup.GROUP_1, 1, "تقسيم ثلاثي P₃ + نمط هيكلي"),
    RULE_1_2("1.2", ClassificationGroup.GROUP_1, 2, "تقسيم ثلاثي P₃ مرجعي فقط"),
    RULE_1_3("1.3", ClassificationGroup.GROUP_1, 3, "تقسيم رباعي P₄ + نمط هيكلي"),
    RULE_1_4("1.4", ClassificationGroup.GROUP_1, 4, "تقسيم رباعي P₄ مرجعي فقط"),
    RULE_1_5("1.5", ClassificationGroup.GROUP_1, 5, "تقسيم خماسي P₅ + نمط هيكلي"),
    RULE_1_6("1.6", ClassificationGroup.GROUP_1, 6, "تقسيم خماسي P₅ مرجعي فقط"),

    RULE_2_1("2.1", ClassificationGroup.GROUP_2, 7, "تطابق ٣ أنماط هيكلية فأكثر"),
    RULE_2_2("2.2", ClassificationGroup.GROUP_2, 8, "تطابق نمطين هيكليين"),
    RULE_2_3("2.3", ClassificationGroup.GROUP_2, 9, "نمط كثيف (خماسي/كتلي/مرآتي)"),
    RULE_2_4("2.4", ClassificationGroup.GROUP_2, 10, "نمط متوازن (أزواج متتالية/رباعي/إحاطة)"),
    RULE_2_5("2.5", ClassificationGroup.GROUP_2, 11, "نمط قياسي (تسلسل/ثلاثيات/نهاية 000)"),

    RULE_3_1("3.1", ClassificationGroup.GROUP_3, 12, "تركيز الخانات الفريدة بالذيل (≤ ٣ أرقام)"),
    RULE_3_2("3.2", ClassificationGroup.GROUP_3, 13, "سيطرة رقم واحد بالذيل (≥ ٥ خانات)"),
    RULE_3_3("3.3", ClassificationGroup.GROUP_3, 14, "تركيبة زوجية صافية بالذيل (٤ أزواج)"),
    RULE_3_4("3.4", ClassificationGroup.GROUP_3, 15, "نهاية مزدوجة متناسقة أو ABAB/ABBA"),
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
) {
    val acceptedCount: Int
        get() = analyzedNumbers.count { it.isAccepted }

    val rejectedCount: Int
        get() = analyzedNumbers.count { !it.isAccepted }

    val referenceOnlyCount: Int
        get() = analyzedNumbers.count { it.acceptanceStatus == AcceptanceStatus.ACCEPTED_REFERENCE_ONLY }

    val dualCount: Int
        get() = analyzedNumbers.count { it.acceptanceStatus == AcceptanceStatus.ACCEPTED_DUAL }

    val patternOnlyCount: Int
        get() = analyzedNumbers.count { it.acceptanceStatus == AcceptanceStatus.ACCEPTED_PATTERN_ONLY }
}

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

enum class VipTab(val arabicTitle: String) {
    EXTRACT("الاستخراج"),
    REGISTRY("السجل"),
    STATS("الإحصاءات"),
    AI_ANALYST("المحلل الذكي"),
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
