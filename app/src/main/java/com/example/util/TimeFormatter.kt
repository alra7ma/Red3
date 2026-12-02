package com.example.util

import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TimeFormatter {
    private val arabicAmPmSymbols = DateFormatSymbols(Locale.ENGLISH).apply {
        amPmStrings = arrayOf("ص", "م")
    }

    fun formatTime12h(timestampMs: Long): String =
        SimpleDateFormat("h:mm:ss a", arabicAmPmSymbols).format(Date(timestampMs))

    fun formatShortTime12h(timestampMs: Long): String =
        SimpleDateFormat("h:mm a", arabicAmPmSymbols).format(Date(timestampMs))

    fun formatDateTime12h(timestampMs: Long): String =
        SimpleDateFormat("dd/MM h:mm:ss a", arabicAmPmSymbols).format(Date(timestampMs))

    fun formatDateShortTime12h(timestampMs: Long): String =
        SimpleDateFormat("dd/MM h:mm a", arabicAmPmSymbols).format(Date(timestampMs))
}
