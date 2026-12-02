package com.example.util

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

object CountFormatter {

    fun formatCount(value: Long): String {
        val formatter = NumberFormat.getIntegerInstance(Locale.US)
        return formatter.format(value)
    }

    fun formatCount(value: Int): String = formatCount(value.toLong())

    fun formatDelta(delta: Long): String {
        return when {
            delta > 0L -> "+${formatCount(delta)}"
            delta < 0L -> "-${formatCount(abs(delta))}"
            else -> "0"
        }
    }

    fun formatDelta(delta: Int): String = formatDelta(delta.toLong())

    fun formatRatePerMinute(ratePerMin: Double): String {
        val absRate = abs(ratePerMin)
        if (absRate < 0.05) return "0.0 / د"
        val sign = when {
            ratePerMin > 0.0 -> "+"
            ratePerMin < 0.0 -> "-"
            else -> ""
        }
        return when {
            absRate >= 1000.0 -> "$sign${formatCount(absRate.toLong())} / د"
            absRate >= 10.0 -> String.format(Locale.US, "%s%.0f / د", sign, absRate)
            else -> String.format(Locale.US, "%s%.1f / د", sign, absRate)
        }
    }
}
