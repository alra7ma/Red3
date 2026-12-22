package com.example.data.parser

/**
 * Parses the total number of displayed items from Vodafone web counters (e.g., "Showing 1 - 12 of 154",
 * "1-12 of 154", "154 Numbers", "Total: 154").
 *
 * Strictly avoids mistaking Egyptian phone numbers (010xxxxxxxx) or currency amounts (EGP 500)
 * for the counter. Supports full 64-bit Long integers.
 */
object CounterTextParser {

    private const val MAX_SUPPORTED_COUNT = Long.MAX_VALUE / 2L

    private val PHONE_NUMBER_REGEX = Regex("""\b01[0125]\d{8}\b|\b01[0125][\s-]*\d{4}[\s-]*\d{4}\b""")
    private val CURRENCY_ONLY_REGEX = Regex("""(?i)\b(egp|le|usd|ج\.?م|جنيه)\b""")
    private val TIME_OR_DATE_REGEX = Regex(
        """\b\d{1,2}:\d{2}(?::\d{2})?\b|\b\d{4}[-/]\d{1,2}[-/]\d{1,2}\b|\b\d{1,2}[-/]\d{1,2}[-/]\d{2,4}\b|\b\d+(?:\.\d+)?%"""
    )

    // Highest priority: range or "of N" total patterns (excluding "Page X of Y" when standalone)
    private val RANGE_OF_TOTAL_REGEX =
        Regex("""(?i)(?:\d+\s*[-–—toإلى]+\s*\d+|\bshowing\b|\bdisplaying\b|\bعرض\b)\s*(?:of|from|out\s+of|من|/)\s*([\d,]+)""")

    private val PAGE_INDICATOR_REGEX =
        Regex("""(?i)\b(?:page|صفحة)\s*[\d,]+\s*(?:of|من|/)\s*[\d,]+\b""")

    private val OF_TOTAL_REGEX =
        Regex("""(?i)\b(?:of|out\s+of|من)\s+([\d,]+)\b""")

    private val LABELED_TOTAL_REGEX =
        Regex("""(?i)(?:\btotal\b|\bcount\b|\bresults?\b|\bnumbers?\b|\bavailable\b|\bitems?\b|إجمالي|العدد|نتيجة|أرقام|رقم)\s*[:\-]?\s*([\d,]+)""")

    private val NUMBER_BEFORE_LABEL_REGEX =
        Regex("""(?i)([\d,]+)\s*(?:\bnumbers?\b|\bresults?\b|\bavailable\b|\bitems?\b|\blines?\b|أرقام|رقم|نتيجة)""")

    private val GROUPED_THOUSANDS_REGEX = Regex("""\b\d{1,3}(?:[,\s]\d{3})+\b""")
    private val STANDALONE_INT_REGEX = Regex("""\b([\d,]+)\b""")

    fun normalizeDigits(input: String): String {
        val builder = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '٠'..'٩' -> builder.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> builder.append(('0'.code + (ch.code - '۰'.code)).toChar())
                '\u066C' -> builder.append(',') // Arabic thousands separator
                '\u2009', '\u202F' -> builder.append(' ') // Thin spaces used in live counters
                else -> builder.append(ch)
            }
        }
        return builder.toString()
    }

    fun parseTotalCount(rawText: String, allowStandaloneInteger: Boolean = false): Long? {
        val cleaned = normalizeDigits(rawText)
            .replace("\u00A0", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (cleaned.isEmpty()) return null

        // Strip out phone numbers and "Page X of Y" indicators so they are never parsed as the item total
        val withoutNoise = PAGE_INDICATOR_REGEX.replace(
            PHONE_NUMBER_REGEX.replace(cleaned, " "),
            " ",
        ).trim()
        if (withoutNoise.isEmpty()) return null

        // 1. "1 - 12 of 154" / "Showing 1-12 of 154"
        RANGE_OF_TOTAL_REGEX.find(withoutNoise)?.let { match ->
            return parseValidLong(match.groupValues[1])
        }

        // 2. "of 154" / "من 154"
        OF_TOTAL_REGEX.find(withoutNoise)?.let { match ->
            return parseValidLong(match.groupValues[1])
        }

        // 3. "Total: 154" / "Results: 154" / "إجمالي 154"
        LABELED_TOTAL_REGEX.find(withoutNoise)?.let { match ->
            return parseValidLong(match.groupValues[1])
        }

        // 4. "154 Numbers" / "154 Results" / "154 رقم"
        NUMBER_BEFORE_LABEL_REGEX.find(withoutNoise)?.let { match ->
            return parseValidLong(match.groupValues[1])
        }

        // 5. Fallback for isolated counter footer or Vodafone Red counter element
        if (allowStandaloneInteger && !CURRENCY_ONLY_REGEX.containsMatchIn(withoutNoise)) {
            val cleanedStandalone = TIME_OR_DATE_REGEX.replace(withoutNoise, " ").trim()
            if (cleanedStandalone.isNotEmpty()) {
                val groupedMatches = GROUPED_THOUSANDS_REGEX.findAll(cleanedStandalone)
                    .mapNotNull { parseValidLong(it.value) }
                    .toList()
                if (groupedMatches.size == 1) {
                    return groupedMatches.first()
                } else if (groupedMatches.size > 1) {
                    return groupedMatches.last()
                }

                val matches = STANDALONE_INT_REGEX.findAll(cleanedStandalone)
                    .mapNotNull { parseValidLong(it.groupValues[1]) }
                    .filter { it in com.example.model.MonitorTarget.MIN_VALID_COUNT..MAX_SUPPORTED_COUNT }
                    .toList()
                if (matches.size == 1) {
                    return matches.first()
                } else if (matches.size > 1) {
                    // If user selected an element like "1 - 12 / 154" or "12 / 207", last number is total
                    return matches.last()
                }
            }
        }

        return null
    }

    /**
     * Returns the parsed integer when [rawText] explicitly represents an invalid low counter value
     * strictly below [com.example.model.MonitorTarget.MIN_VALID_COUNT] (e.g., 0..49), so fetch
     * diagnostics can report the invalid reading without ever treating it as valid.
     */
    fun parseInvalidLowCount(rawText: String, allowStandaloneInteger: Boolean = false): Long? {
        if (parseTotalCount(rawText, allowStandaloneInteger) != null) return null
        val cleaned = normalizeDigits(rawText)
            .replace("\u00A0", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (cleaned.isEmpty()) return null

        val withoutNoise = PAGE_INDICATOR_REGEX.replace(
            PHONE_NUMBER_REGEX.replace(cleaned, " "),
            " ",
        ).trim()
        if (withoutNoise.isEmpty()) return null

        RANGE_OF_TOTAL_REGEX.find(withoutNoise)?.let { match ->
            return parseLowLong(match.groupValues[1])
        }
        OF_TOTAL_REGEX.find(withoutNoise)?.let { match ->
            return parseLowLong(match.groupValues[1])
        }
        LABELED_TOTAL_REGEX.find(withoutNoise)?.let { match ->
            return parseLowLong(match.groupValues[1])
        }
        NUMBER_BEFORE_LABEL_REGEX.find(withoutNoise)?.let { match ->
            return parseLowLong(match.groupValues[1])
        }

        if (allowStandaloneInteger && !CURRENCY_ONLY_REGEX.containsMatchIn(withoutNoise)) {
            val cleanedStandalone = TIME_OR_DATE_REGEX.replace(withoutNoise, " ").trim()
            if (cleanedStandalone.isNotEmpty()) {
                val matches = STANDALONE_INT_REGEX.findAll(cleanedStandalone)
                    .map { it.groupValues[1] }
                    .toList()
                if (matches.isNotEmpty()) {
                    return parseLowLong(matches.last())
                }
            }
        }
        return null
    }

    /**
     * Returns true only when [rawText] explicitly represents a zero counter value (e.g., "0",
     * "Total: 0", or "Showing 0 - 0 of 0"), so fetch diagnostics can report a temporary server zero
     * error without ever treating 0 as a valid reading.
     */
    fun isExplicitZeroCount(rawText: String, allowStandaloneInteger: Boolean = false): Boolean =
        parseInvalidLowCount(rawText, allowStandaloneInteger) == 0L

    private fun parseValidLong(token: String): Long? {
        val digitsOnly = token.replace(",", "").replace(" ", "").trim()
        val value = digitsOnly.toLongOrNull() ?: return null
        return if (value in com.example.model.MonitorTarget.MIN_VALID_COUNT..MAX_SUPPORTED_COUNT) value else null
    }

    private fun parseLowLong(token: String): Long? {
        val digitsOnly = token.replace(",", "").replace(" ", "").trim()
        val value = digitsOnly.toLongOrNull() ?: return null
        return if (value in 0L until com.example.model.MonitorTarget.MIN_VALID_COUNT) value else null
    }
}
