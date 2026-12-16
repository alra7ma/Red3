package com.example.data.parser

/**
 * Parses the total number of displayed items from web counters (e.g., "Showing 1 - 12 of 154",
 * "1-12 of 154", "154 Numbers", "Total: 154", or live world population clocks like "8,234,567,890").
 *
 * Strictly avoids mistaking Egyptian phone numbers (010xxxxxxxx) or currency amounts (EGP 500)
 * for the counter. Supports full 64-bit Long integers for billion-scale counters.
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
            parsePositiveLong(match.groupValues[1])?.let { return it }
        }

        // 2. "of 154" / "من 154"
        OF_TOTAL_REGEX.find(withoutNoise)?.let { match ->
            parsePositiveLong(match.groupValues[1])?.let { return it }
        }

        // 3. "Total: 154" / "Results: 154" / "إجمالي 154"
        LABELED_TOTAL_REGEX.find(withoutNoise)?.let { match ->
            parsePositiveLong(match.groupValues[1])?.let { return it }
        }

        // 4. "154 Numbers" / "154 Results" / "154 رقم"
        NUMBER_BEFORE_LABEL_REGEX.find(withoutNoise)?.let { match ->
            parsePositiveLong(match.groupValues[1])?.let { return it }
        }

        // 5. Fallback for explicit user-locked selector, isolated counter badge, or live clock counters
        if (allowStandaloneInteger && !CURRENCY_ONLY_REGEX.containsMatchIn(withoutNoise)) {
            val cleanedStandalone = TIME_OR_DATE_REGEX.replace(withoutNoise, " ").trim()
            if (cleanedStandalone.isNotEmpty()) {
                val groupedMatches = GROUPED_THOUSANDS_REGEX.findAll(cleanedStandalone)
                    .mapNotNull { parsePositiveLong(it.value) }
                    .toList()
                if (groupedMatches.size == 1) {
                    return groupedMatches.first()
                } else if (groupedMatches.size > 1) {
                    return groupedMatches.last()
                }

                val matches = STANDALONE_INT_REGEX.findAll(cleanedStandalone)
                    .mapNotNull { parsePositiveLong(it.groupValues[1]) }
                    .filter { it in 1L..MAX_SUPPORTED_COUNT }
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
     * Returns true only when [rawText] explicitly represents a zero counter value (e.g., "0",
     * "Total: 0", or "Showing 0 - 0 of 0"), so fetch diagnostics can report a temporary server zero
     * error without ever treating 0 as a valid reading.
     */
    fun isExplicitZeroCount(rawText: String, allowStandaloneInteger: Boolean = false): Boolean {
        if (parseTotalCount(rawText, allowStandaloneInteger) != null) return false
        val cleaned = normalizeDigits(rawText)
            .replace("\u00A0", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (cleaned.isEmpty()) return false

        val withoutNoise = PAGE_INDICATOR_REGEX.replace(
            PHONE_NUMBER_REGEX.replace(cleaned, " "),
            " ",
        ).trim()
        if (withoutNoise.isEmpty()) return false

        RANGE_OF_TOTAL_REGEX.find(withoutNoise)?.let { match ->
            if (parseZeroToken(match.groupValues[1])) return true
        }
        OF_TOTAL_REGEX.find(withoutNoise)?.let { match ->
            if (parseZeroToken(match.groupValues[1])) return true
        }
        LABELED_TOTAL_REGEX.find(withoutNoise)?.let { match ->
            if (parseZeroToken(match.groupValues[1])) return true
        }
        NUMBER_BEFORE_LABEL_REGEX.find(withoutNoise)?.let { match ->
            if (parseZeroToken(match.groupValues[1])) return true
        }

        if (allowStandaloneInteger && !CURRENCY_ONLY_REGEX.containsMatchIn(withoutNoise)) {
            val cleanedStandalone = TIME_OR_DATE_REGEX.replace(withoutNoise, " ").trim()
            if (cleanedStandalone.isNotEmpty()) {
                val matches = STANDALONE_INT_REGEX.findAll(cleanedStandalone)
                    .map { it.groupValues[1] }
                    .toList()
                if (matches.isNotEmpty() && parseZeroToken(matches.last())) {
                    return true
                }
            }
        }
        return false
    }

    private fun parsePositiveLong(token: String): Long? {
        val digitsOnly = token.replace(",", "").replace(" ", "").trim()
        val value = digitsOnly.toLongOrNull() ?: return null
        return if (value in 1L..MAX_SUPPORTED_COUNT) value else null
    }

    private fun parseZeroToken(token: String): Boolean {
        val digitsOnly = token.replace(",", "").replace(" ", "").trim()
        return digitsOnly.toLongOrNull() == 0L
    }
}
