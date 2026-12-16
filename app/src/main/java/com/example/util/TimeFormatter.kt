package com.example.util

import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TimeFormatter {
    private val arabicAmPmSymbols = DateFormatSymbols(Locale.ENGLISH).apply {
        amPmStrings = arrayOf("ص", "م")
    }

    private fun threadLocalFormat(pattern: String) = ThreadLocal.withInitial {
        SimpleDateFormat(pattern, arabicAmPmSymbols)
    }

    private val time12hFormat = threadLocalFormat("h:mm:ss a")
    private val shortTime12hFormat = threadLocalFormat("h:mm a")
    private val compactTime12hFormat = threadLocalFormat("h:mma")
    private val shortDateFormat = threadLocalFormat("dd/MM")
    private val dateTime12hFormat = threadLocalFormat("dd/MM h:mm:ss a")
    private val dateShortTime12hFormat = threadLocalFormat("dd/MM h:mm a")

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
}
