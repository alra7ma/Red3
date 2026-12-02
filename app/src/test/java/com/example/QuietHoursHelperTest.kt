package com.example

import com.example.util.QuietHoursHelper
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuietHoursHelperTest {

    private fun timeAt(hour: Int, minute: Int, dayOffset: Int = 0): Long =
        Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 1 + dayOffset)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun `midnight wrapping quiet hours works accurately`() {
        val start = 23 * 60 // 11:00 PM
        val end = 8 * 60    // 8:00 AM

        assertTrue(QuietHoursHelper.isWithinQuietHours(timeAt(23, 0), start, end))
        assertTrue(QuietHoursHelper.isWithinQuietHours(timeAt(23, 45), start, end))
        assertTrue(QuietHoursHelper.isWithinQuietHours(timeAt(3, 15), start, end))
        assertTrue(QuietHoursHelper.isWithinQuietHours(timeAt(7, 59), start, end))

        assertFalse(QuietHoursHelper.isWithinQuietHours(timeAt(8, 0), start, end))
        assertFalse(QuietHoursHelper.isWithinQuietHours(timeAt(14, 30), start, end))
        assertFalse(QuietHoursHelper.isWithinQuietHours(timeAt(22, 59), start, end))
    }

    @Test
    fun `same day quiet window works accurately`() {
        val start = 1 * 60 // 1:00 AM
        val end = 7 * 60   // 7:00 AM

        assertFalse(QuietHoursHelper.isWithinQuietHours(timeAt(0, 30), start, end))
        assertTrue(QuietHoursHelper.isWithinQuietHours(timeAt(1, 0), start, end))
        assertTrue(QuietHoursHelper.isWithinQuietHours(timeAt(4, 20), start, end))
        assertFalse(QuietHoursHelper.isWithinQuietHours(timeAt(7, 0), start, end))
    }

    @Test
    fun `equal start and end disables quiet hours`() {
        assertFalse(QuietHoursHelper.isWithinQuietHours(timeAt(2, 0), 8 * 60, 8 * 60))
    }

    @Test
    fun `computeNextTriggerMs targets today or tomorrow 8am`() {
        val morningBefore = timeAt(6, 30)
        val expectedToday = timeAt(8, 0)
        assertEquals(expectedToday, QuietHoursHelper.computeNextTriggerMs(morningBefore, 8 * 60))

        val morningAfter = timeAt(9, 15)
        val expectedTomorrow = timeAt(8, 0, dayOffset = 1)
        assertEquals(expectedTomorrow, QuietHoursHelper.computeNextTriggerMs(morningAfter, 8 * 60))
    }

    @Test
    fun `formatMinutes12h renders 12 hour arabic periods`() {
        assertEquals("11:00 م", QuietHoursHelper.formatMinutes12h(23 * 60))
        assertEquals("8:00 ص", QuietHoursHelper.formatMinutes12h(8 * 60))
        assertEquals("12:00 ص", QuietHoursHelper.formatMinutes12h(0))
        assertEquals("12:30 م", QuietHoursHelper.formatMinutes12h(12 * 60 + 30))
    }
}
