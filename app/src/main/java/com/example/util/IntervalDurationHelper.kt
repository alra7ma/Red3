package com.example.util

import androidx.annotation.StringRes
import com.example.R

enum class IntervalUnit(
    @StringRes val labelRes: Int,
    val arabicLabel: String,
    val multiplierSeconds: Long,
) {
    SECONDS(R.string.interval_unit_second, "ثانية", 1L),
    MINUTES(R.string.interval_unit_minute, "دقيقة", 60L),
    HOURS(R.string.interval_unit_hour, "ساعة", 3_600L),
    DAYS(R.string.interval_unit_day, "يوم", 86_400L),
}

object IntervalDurationHelper {
    const val MIN_INTERVAL_SECONDS = 1
    const val MAX_INTERVAL_SECONDS = 365 * 86_400 // 31,536,000 seconds (365 days)

    fun normalizeDigits(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun toValidatedIntervalSeconds(amountText: String, unit: IntervalUnit): Int? {
        val normalized = normalizeDigits(amountText).trim()
        if (normalized.isEmpty()) return null
        val amount = normalized.toLongOrNull() ?: return null
        if (amount <= 0L) return null
        if (amount > MAX_INTERVAL_SECONDS.toLong() / unit.multiplierSeconds) return null
        val total = amount * unit.multiplierSeconds
        if (total < MIN_INTERVAL_SECONDS || total > MAX_INTERVAL_SECONDS) return null
        return total.toInt()
    }

    fun decomposeIntervalSeconds(totalSeconds: Int): Pair<Int, IntervalUnit> {
        val safe = totalSeconds.coerceIn(MIN_INTERVAL_SECONDS, MAX_INTERVAL_SECONDS)
        return when {
            safe >= 86_400 && safe % 86_400 == 0 -> (safe / 86_400) to IntervalUnit.DAYS
            safe >= 3_600 && safe % 3_600 == 0 -> (safe / 3_600) to IntervalUnit.HOURS
            safe >= 60 && safe % 60 == 0 -> (safe / 60) to IntervalUnit.MINUTES
            else -> safe to IntervalUnit.SECONDS
        }
    }

    fun formatArabic(seconds: Int): String {
        val safe = seconds.coerceAtLeast(1)
        val days = safe / 86_400
        val remAfterDays = safe % 86_400
        val hours = remAfterDays / 3_600
        val remAfterHours = remAfterDays % 3_600
        val minutes = remAfterHours / 60
        val secs = remAfterHours % 60

        // Exact single units for clean natural Arabic reading
        if (days > 0 && remAfterDays == 0) {
            return when (days) {
                1 -> "يوم واحد"
                2 -> "يومان"
                in 3..10 -> "$days أيام"
                else -> "$days يوماً"
            }
        }
        if (days == 0 && hours > 0 && remAfterHours == 0) {
            return when (hours) {
                1 -> "ساعة واحدة"
                2 -> "ساعتان"
                in 3..10 -> "$hours ساعات"
                else -> "$hours ساعة"
            }
        }
        if (days == 0 && hours == 0 && minutes > 0 && secs == 0) {
            return when (minutes) {
                1 -> "دقيقة واحدة"
                2 -> "دقيقتان"
                in 3..10 -> "$minutes دقائق"
                else -> "$minutes دقيقة"
            }
        }
        if (days == 0 && hours == 0 && minutes == 0) {
            return when (secs) {
                1 -> "ثانية واحدة"
                2 -> "ثانيتان"
                in 3..10 -> "$secs ثوانٍ"
                else -> "$secs ثانية"
            }
        }

        // Compound readable duration
        val parts = mutableListOf<String>()
        if (days > 0) parts += "${days}ي"
        if (hours > 0) parts += "${hours}س"
        if (minutes > 0) parts += "${minutes}د"
        if (secs > 0) parts += "${secs}ث"
        return parts.joinToString(" ")
    }

    fun formatEveryArabic(seconds: Int): String {
        val safe = seconds.coerceAtLeast(1)
        val days = safe / 86_400
        val remAfterDays = safe % 86_400
        val hours = remAfterDays / 3_600
        val remAfterHours = remAfterDays % 3_600
        val minutes = remAfterHours / 60
        val secs = remAfterHours % 60

        val durationText = when {
            days > 0 && remAfterDays == 0 -> when (days) {
                1 -> "يوم"
                2 -> "يومين"
                in 3..10 -> "$days أيام"
                else -> "$days يوماً"
            }
            days == 0 && hours > 0 && remAfterHours == 0 -> when (hours) {
                1 -> "ساعة"
                2 -> "ساعتين"
                in 3..10 -> "$hours ساعات"
                else -> "$hours ساعة"
            }
            days == 0 && hours == 0 && minutes > 0 && secs == 0 -> when (minutes) {
                1 -> "دقيقة"
                2 -> "دقيقتين"
                in 3..10 -> "$minutes دقائق"
                else -> "$minutes دقيقة"
            }
            days == 0 && hours == 0 && minutes == 0 -> when (secs) {
                1 -> "ثانية"
                2 -> "ثانيتين"
                in 3..10 -> "$secs ثوانٍ"
                else -> "$secs ثانية"
            }
            else -> formatArabic(safe)
        }
        return "يفحص كل $durationText"
    }

    fun formatCompactShort(seconds: Int): String {
        val safe = seconds.coerceAtLeast(1)
        return when {
            safe >= 86_400 && safe % 86_400 == 0 -> "${safe / 86_400} ي"
            safe >= 3_600 && safe % 3_600 == 0 -> "${safe / 3_600} س"
            safe >= 60 && safe % 60 == 0 -> "${safe / 60} د"
            safe >= 60 -> formatArabic(safe)
            else -> "$safe ث"
        }
    }

    fun formatCountdownArabic(remainingSeconds: Long): String {
        val safe = remainingSeconds.coerceAtLeast(0L)
        val hours = safe / 3_600L
        val minutes = (safe % 3_600L) / 60L
        val secs = safe % 60L
        return when {
            hours > 0L -> "$hours س و $minutes د و $secs ث"
            minutes > 0L -> "$minutes د و $secs ث"
            else -> "$secs ث"
        }
    }
}
