package com.example.vip

object HtmlParagraphExtractor {

    private val COMMENT_REGEX = Regex("<!--[\\s\\S]*?-->")
    private val STRIP_BLOCK_REGEX = Regex(
        pattern = "<(script|style|noscript|template)\\b[^>]*>[\\s\\S]*?</\\1>",
        options = setOf(RegexOption.IGNORE_CASE),
    )
    private val PARAGRAPH_REGEX = Regex(
        pattern = "<p\\b[^>]*>([\\s\\S]*?)</p>",
        options = setOf(RegexOption.IGNORE_CASE),
    )
    private val BR_REGEX = Regex("(?i)<br\\s*/?>")
    private val INNER_TAG_REGEX = Regex("<[^>]+>")
    private val DECIMAL_ENTITY_REGEX = Regex("&#(\\d+);")
    private val HEX_ENTITY_REGEX = Regex("(?i)&#x([0-9a-f]+);")
    private val INVISIBLE_CHARS_REGEX = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF\\u00AD]")
    private val COLLAPSE_SPACE_REGEX = Regex("\\s+")
    private val CANDIDATE_NUMBER_REGEX = Regex("(?<!\\d)010(?:[-.\\s]*\\d){8}(?!\\d)")

    fun extract(rawHtml: String): HtmlParagraphExtractionResult {
        if (rawHtml.isBlank()) {
            return HtmlParagraphExtractionResult(
                rawOccurrences = emptyList(),
                uniqueNumbers = emptyList(),
                firstOccurrenceIndexByNumber = emptyMap(),
                sourceParagraphCount = 0,
                matchedParagraphRecords = emptyList(),
            )
        }

        var sanitizedHtml = rawHtml
        if (sanitizedHtml.contains("<!--")) {
            sanitizedHtml = sanitizedHtml.replace(COMMENT_REGEX, " ")
        }
        if (sanitizedHtml.contains('<')) {
            val lower = sanitizedHtml.lowercase()
            if (lower.contains("<script") || lower.contains("<style") ||
                lower.contains("<noscript") || lower.contains("<template")
            ) {
                sanitizedHtml = sanitizedHtml.replace(STRIP_BLOCK_REGEX, " ")
            }
        }

        val rawOccurrences = mutableListOf<NumberOccurrence>()
        val uniqueSet = LinkedHashSet<String>()
        val firstIndexMap = LinkedHashMap<String, Int>()
        val matchedRecords = mutableListOf<MatchedParagraphRecord>()

        var paragraphCount = 0
        PARAGRAPH_REGEX.findAll(sanitizedHtml).forEach { pMatch ->
            paragraphCount++
            val innerRaw = pMatch.groupValues[1]
            if (!innerRaw.contains("010") && !innerRaw.contains("01")) return@forEach

            val cleanText = cleanParagraphInnerHtml(innerRaw)
            if (cleanText.isBlank() || !cleanText.contains("010")) return@forEach

            val numbersInParagraph = mutableListOf<String>()
            CANDIDATE_NUMBER_REGEX.findAll(cleanText).forEach { numMatch ->
                val rawFormatted = numMatch.value.trim()
                val digitsOnly = buildString(11) {
                    for (ch in rawFormatted) {
                        if (ch in '0'..'9') append(ch)
                    }
                }
                if (digitsOnly.length == 11 && digitsOnly.startsWith("010")) {
                    val occurrenceIdx = rawOccurrences.size
                    rawOccurrences += NumberOccurrence(
                        rawFormatted = rawFormatted,
                        number = digitsOnly,
                        paragraphIndex = paragraphCount,
                        occurrenceIndex = occurrenceIdx,
                    )
                    if (uniqueSet.add(digitsOnly)) {
                        firstIndexMap[digitsOnly] = occurrenceIdx
                    }
                    numbersInParagraph += digitsOnly
                }
            }

            if (numbersInParagraph.isNotEmpty() && matchedRecords.size < 400) {
                matchedRecords += MatchedParagraphRecord(
                    paragraphIndex = paragraphCount,
                    cleanText = cleanText,
                    extractedNumbers = numbersInParagraph,
                )
            }
        }

        return HtmlParagraphExtractionResult(
            rawOccurrences = rawOccurrences,
            uniqueNumbers = uniqueSet.toList(),
            firstOccurrenceIndexByNumber = firstIndexMap,
            sourceParagraphCount = paragraphCount,
            matchedParagraphRecords = matchedRecords,
        )
    }

    internal fun cleanParagraphInnerHtml(innerHtml: String): String {
        val withoutTags = if (innerHtml.contains('<')) {
            innerHtml
                .replace(BR_REGEX, " ")
                .replace(INNER_TAG_REGEX, "")
        } else {
            innerHtml
        }
        val decoded = if (withoutTags.contains('&')) {
            decodeHtmlEntities(withoutTags)
        } else {
            withoutTags
        }
        return decoded
            .replace(INVISIBLE_CHARS_REGEX, "")
            .replace(COLLAPSE_SPACE_REGEX, " ")
            .trim()
    }

    internal fun decodeHtmlEntities(input: String): String {
        if (!input.contains('&')) return input
        var result = input
            .replace("&nbsp;", " ", ignoreCase = true)
            .replace("&#160;", " ")
            .replace("&amp;", "&", ignoreCase = true)
            .replace("&lt;", "<", ignoreCase = true)
            .replace("&gt;", ">", ignoreCase = true)
            .replace("&quot;", "\"", ignoreCase = true)
            .replace("&#39;", "'")
            .replace("&apos;", "'", ignoreCase = true)
            .replace("&lrm;", "", ignoreCase = true)
            .replace("&rlm;", "", ignoreCase = true)

        if (result.contains("&#")) {
            result = DECIMAL_ENTITY_REGEX.replace(result) { match ->
                val code = match.groupValues[1].toIntOrNull()
                if (code != null && code in 1..0x10FFFF) {
                    if (code == 160) " " else String(Character.toChars(code))
                } else {
                    match.value
                }
            }
            if (result.contains("&#")) {
                result = HEX_ENTITY_REGEX.replace(result) { match ->
                    val code = match.groupValues[1].toIntOrNull(16)
                    if (code != null && code in 1..0x10FFFF) {
                        if (code == 160) " " else String(Character.toChars(code))
                    } else {
                        match.value
                    }
                }
            }
        }
        return result
    }
}
