package com.example

import com.example.data.parser.CounterTextParser
import com.example.util.CountFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CounterTextParserTest {

    @Test
    fun `parses showing range of total pattern`() {
        assertEquals(154L, CounterTextParser.parseTotalCount("Showing 1 - 12 of 154"))
        assertEquals(1240L, CounterTextParser.parseTotalCount("1-12 of 1,240 numbers"))
        assertEquals(89L, CounterTextParser.parseTotalCount("عرض 1 - 12 من 89"))
    }

    @Test
    fun `parses arabic indic digits in bottom counter`() {
        assertEquals(185L, CounterTextParser.parseTotalCount("عرض ١ - ١٢ من ١٨٥"))
        assertEquals(50L, CounterTextParser.parseTotalCount("إجمالي: ٥٠ رقم"))
    }

    @Test
    fun `parses labeled total and results counts`() {
        assertEquals(310L, CounterTextParser.parseTotalCount("310 Numbers available"))
        assertEquals(95L, CounterTextParser.parseTotalCount("Total: 95"))
        assertEquals(64L, CounterTextParser.parseTotalCount("64 Results"))
    }

    @Test
    fun `ignores phone numbers and currency amounts`() {
        assertNull(CounterTextParser.parseTotalCount("01012345678"))
        assertNull(CounterTextParser.parseTotalCount("010 1234 5678"))
        assertNull(CounterTextParser.parseTotalCount("EGP 500", allowStandaloneInteger = true))
    }

    @Test
    fun `ignores standalone page of total unless allowed`() {
        assertNull(CounterTextParser.parseTotalCount("Page 1 of 12"))
        assertEquals(144L, CounterTextParser.parseTotalCount("Page 1 of 12 - 144 numbers"))
    }

    @Test
    fun `parses standalone integer when custom selector locked`() {
        assertEquals(207L, CounterTextParser.parseTotalCount("207", allowStandaloneInteger = true))
        assertEquals(207L, CounterTextParser.parseTotalCount("12 / 207", allowStandaloneInteger = true))
    }

    @Test
    fun `parses large live population clock integers with commas spaces and arabic digits`() {
        assertEquals(
            114_535_123L,
            CounterTextParser.parseTotalCount("114,535,123", allowStandaloneInteger = true),
        )
        assertEquals(
            114_535_124L,
            CounterTextParser.parseTotalCount("114 535 124", allowStandaloneInteger = true),
        )
        assertEquals(
            114_535_125L,
            CounterTextParser.parseTotalCount("١١٤٬٥٣٥٬١٢٥", allowStandaloneInteger = true),
        )
    }

    @Test
    fun `parses billion and world scale long counters accurately`() {
        assertEquals(
            1_234_567L,
            CounterTextParser.parseTotalCount("1,234,567", allowStandaloneInteger = true),
        )
        assertEquals(
            8_215_432_109L,
            CounterTextParser.parseTotalCount("8,215,432,109", allowStandaloneInteger = true),
        )
        assertEquals(
            108_234_567_890L,
            CounterTextParser.parseTotalCount("108,234,567,890", allowStandaloneInteger = true),
        )
    }

    @Test
    fun `ignores standalone time date and percentage noise on clock pages`() {
        assertNull(CounterTextParser.parseTotalCount("12:45:30", allowStandaloneInteger = true))
        assertNull(CounterTextParser.parseTotalCount("2026-12-01", allowStandaloneInteger = true))
        assertNull(CounterTextParser.parseTotalCount("01/12/2026", allowStandaloneInteger = true))
        assertNull(CounterTextParser.parseTotalCount("2.5%", allowStandaloneInteger = true))
    }

    @Test
    fun `count formatter formats large numbers deltas and rates cleanly`() {
        assertEquals("154", CountFormatter.formatCount(154L))
        assertEquals("114,535,123", CountFormatter.formatCount(114_535_123L))
        assertEquals("108,234,567,890", CountFormatter.formatCount(108_234_567_890L))
        assertEquals("+1", CountFormatter.formatDelta(1L))
        assertEquals("+1,240", CountFormatter.formatDelta(1240L))
        assertEquals("+8,215,432,109", CountFormatter.formatDelta(8_215_432_109L))
        assertEquals("-15", CountFormatter.formatDelta(-15L))
        assertEquals("0", CountFormatter.formatDelta(0L))
        assertEquals("+2.5 / د", CountFormatter.formatRatePerMinute(2.5))
        assertEquals("-12 / د", CountFormatter.formatRatePerMinute(-12.0))
        assertEquals("+1,250 / د", CountFormatter.formatRatePerMinute(1250.0))
        assertEquals("0.0 / د", CountFormatter.formatRatePerMinute(0.01))
        assertEquals("0.0 / د", CountFormatter.formatRatePerMinute(-0.02))
    }

    @Test
    fun `rejects zero as invalid reading across all parser patterns`() {
        assertNull(CounterTextParser.parseTotalCount("0"))
        assertNull(CounterTextParser.parseTotalCount("0", allowStandaloneInteger = true))
        assertNull(CounterTextParser.parseTotalCount("٠", allowStandaloneInteger = true))
        assertNull(CounterTextParser.parseTotalCount("Total: 0"))
        assertNull(CounterTextParser.parseTotalCount("Showing 1 - 12 of 0"))
        assertNull(CounterTextParser.parseTotalCount("0 Numbers available"))
        assertNull(CounterTextParser.parseTotalCount("إجمالي: ٠ رقم"))

        org.junit.Assert.assertTrue(CounterTextParser.isExplicitZeroCount("0", allowStandaloneInteger = true))
        org.junit.Assert.assertTrue(CounterTextParser.isExplicitZeroCount("Total: 0"))
        org.junit.Assert.assertTrue(CounterTextParser.isExplicitZeroCount("Showing 0 - 0 of 0"))
        org.junit.Assert.assertFalse(CounterTextParser.isExplicitZeroCount("Showing 1 - 12 of 15"))
    }

    @Test
    fun `rejects readings below 50 as invalid and accepts 50`() {
        assertNull(CounterTextParser.parseTotalCount("1", allowStandaloneInteger = true))
        assertNull(CounterTextParser.parseTotalCount("49", allowStandaloneInteger = true))
        assertNull(CounterTextParser.parseTotalCount("إجمالي: ٤٢ رقم"))
        assertNull(CounterTextParser.parseTotalCount("Showing 1 - 12 of 35"))
        assertNull(CounterTextParser.parseTotalCount("12 / 49", allowStandaloneInteger = true))

        assertEquals(0L, CounterTextParser.parseInvalidLowCount("0", allowStandaloneInteger = true))
        assertEquals(42L, CounterTextParser.parseInvalidLowCount("إجمالي: ٤٢ رقم"))
        assertEquals(35L, CounterTextParser.parseInvalidLowCount("Showing 1 - 12 of 35"))
        assertEquals(49L, CounterTextParser.parseInvalidLowCount("12 / 49", allowStandaloneInteger = true))

        assertEquals(50L, CounterTextParser.parseTotalCount("50", allowStandaloneInteger = true))
        assertEquals(50L, CounterTextParser.parseTotalCount("Showing 1 - 12 of 50"))
        assertNull(CounterTextParser.parseInvalidLowCount("50", allowStandaloneInteger = true))
    }
}
