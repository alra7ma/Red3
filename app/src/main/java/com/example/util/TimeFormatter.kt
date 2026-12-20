package com.example.util

import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object TimeFormatter {
    private val arabicAmPmSymbols = DateFormatSymbols(Locale.ENGLISH).apply {
        amPmStrings = arrayOf("ص", "م")
    }

    private val arabicMonths = arrayOf(
        "يناير",
        "فبراير",
        "مارس",
        "أبريل",
        "مايو",
        "يونيو",
        "يوليو",
        "أغسطس",
        "سبتمبر",
        "أكتوبر",
        "نوفمبر",
        "ديسمبر",
    )

    private fun threadLocalFormat(pattern: String) = ThreadLocal.withInitial {
        SimpleDateFormat(pattern, arabicAmPmSymbols)
    }

    private val time12hFormat = threadLocalFormat("h:mm:ss a")
    private val shortTime12hFormat = threadLocalFormat("h:mm a")
    private val compactTime12hFormat = threadLocalFormat("h:mma")
    private val shortDateFormat = threadLocalFormat("dd/MM")
    private val dateTime12hFormat = threadLocalFormat("dd/MM h:mm:ss a")
    private val dateShortTime12hFormat = threadLocalFormat("dd/MM h:mm a")
    private val compactAttachedTime12hFormat = threadLocalFormat("h:mm:ssa")

    fun toArabicDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') {
                sb.append(('٠'.code + (ch - '0')).toChar())
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun formatArabicNumber(value: Long): String = toArabicDigits(value.toString())

    fun formatTime12h(timestampMs: Long): String =
        time12hFormat.get()?.format(Date(timestampMs)).orEmpty()

    fun formatShortTime12h(timestampMs: Long): String =
        shortTime12hFormat.get()?.format(Date(timestampMs)).orEmpty()

    fun formatCompactTime12h(timestampMs: Long): String =
        compactTime12hFormat.get()?.format(Date(timestampMs)).orEmpty()

    fun formatShortDate(timestampMs: Long): String =
        shortDateFormat.get()?.format(Date(timestampMs)).orEmpty()

    fun formatDateTime12h(timestampMs: Long): String =
        dateTime12hFormat.get()?.format(Date(timestampMs)).orEmpty()

    fun formatDateShortTime12h(timestampMs: Long): String =
        dateShortTime12hFormat.get()?.format(Date(timestampMs)).orEmpty()

    /**
     * Format e.g. "١٢:٤٣:٢٣ص"
     */
    fun formatArabicTime12hSec(timestampMs: Long): String {
        val raw = compactAttachedTime12hFormat.get()?.format(Date(timestampMs)).orEmpty()
        return toArabicDigits(raw)
    }

    /**
     * Formatted as e.g. "١٩ ديسمبر"
     */
    fun formatArabicDayMonth(timestampMs: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = timestampMs }
        val day = formatArabicNumber(cal.get(Calendar.DAY_OF_MONTH).toLong())
        val monthIdx = cal.get(Calendar.MONTH).coerceIn(0, arabicMonths.lastIndex)
        val month = arabicMonths[monthIdx]
        return "$day $month"
    }

    private fun calendarDayEpoch(timestampMs: Long): Long {
        val local = Calendar.getInstance().apply { timeInMillis = timestampMs }
        val utc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(
                local.get(Calendar.YEAR),
                local.get(Calendar.MONTH),
                local.get(Calendar.DAY_OF_MONTH),
            )
        }
        return utc.timeInMillis / 86_400_000L
    }

    /**
     * Formatted as:
     * - "اليوم" for today
     * - "أمس" for yesterday
     * - "أول أمس" for two days ago
     * - otherwise [formatArabicDayMonth] (e.g. "١٩ ديسمبر")
     */
    fun formatArabicDayLabelOrMonth(
        timestampMs: Long,
        nowMs: Long = System.currentTimeMillis(),
    ): String {
        val daysAgo = calendarDayEpoch(nowMs) - calendarDayEpoch(timestampMs)
        return when (daysAgo) {
            0L -> "اليوم"
            1L -> "أمس"
            2L -> "أول أمس"
            else -> formatArabicDayMonth(timestampMs)
        }
    }

    /**
     * Strictly formatted as e.g. "٧ ديسمبر - ١٠:٤٥:١٣م"
     */
    fun formatArabicDayMonthTime12hSec(timestampMs: Long): String {
        val date = formatArabicDayMonth(timestampMs)
        val time = formatArabicTime12hSec(timestampMs)
        return "$date - $time"
    }

    /**
     * Compact single-line format e.g. "٥/٣١ - ١٢:٣٤:٥٦م"
     */
    fun formatArabicNumericMonthDayTime12hSec(timestampMs: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = timestampMs }
        val month = formatArabicNumber((cal.get(Calendar.MONTH) + 1).toLong())
        val day = formatArabicNumber(cal.get(Calendar.DAY_OF_MONTH).toLong())
        val time = formatArabicTime12hSec(timestampMs)
        return "$month/$day - $time"
    }

    /**
     * Relative time matching:
     * - "الآن" (< 1 min)
     * - "منذ ١ دقيقة" .. "منذ ٥ دقائق" .. "منذ ٥٩ دقيقة"
     * - "منذ ١ ساعة" .. "منذ ٣ ساعات" .. "منذ ٢٣ ساعة"
     * - "منذ ١ يوم" .. "منذ ٣٠ يوم"
     * - "منذ شهر" .. "منذ ١١ شهر"
     * - "منذ سنة" ..
     */
    fun formatArabicRelativeTime(
        timestampMs: Long,
        nowMs: Long = System.currentTimeMillis(),
    ): String {
        val diffMs = (nowMs - timestampMs).coerceAtLeast(0L)
        val mins = diffMs / 60_000L
        if (mins < 1L) return "الآن"

        val hours = diffMs / 3_600_000L
        if (hours < 1L) {
            return when {
                mins == 1L -> "منذ ١ دقيقة"
                mins in 2L..10L -> "منذ ${formatArabicNumber(mins)} دقائق"
                else -> "منذ ${formatArabicNumber(mins)} دقيقة"
            }
        }

        val days = diffMs / 86_400_000L
        if (days < 1L) {
            return when {
                hours == 1L -> "منذ ١ ساعة"
                hours in 2L..10L -> "منذ ${formatArabicNumber(hours)} ساعات"
                else -> "منذ ${formatArabicNumber(hours)} ساعة"
            }
        }

        if (days <= 30L) {
            return when {
                days == 1L -> "منذ ١ يوم"
                days in 2L..10L -> "منذ ${formatArabicNumber(days)} أيام"
                else -> "منذ ${formatArabicNumber(days)} يوم"
            }
        }

        if (days < 365L) {
            val months = (days / 30L).coerceIn(1L, 11L)
            return when {
                months == 1L -> "منذ شهر"
                months == 2L -> "منذ شهرين"
                months in 3L..10L -> "منذ ${formatArabicNumber(months)} أشهر"
                else -> "منذ ١١ شهر"
            }
        }

        val years = (days / 365L).coerceAtLeast(1L)
        return when {
            years == 1L -> "منذ سنة"
            years == 2L -> "منذ سنتين"
            years in 3L..10L -> "منذ ${formatArabicNumber(years)} سنوات"
            else -> "منذ ${formatArabicNumber(years)} سنة"
        }
    }
}
