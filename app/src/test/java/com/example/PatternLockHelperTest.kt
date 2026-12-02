package com.example

import com.example.util.PatternLockHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PatternLockHelperTest {

    @Test
    fun `intermediateDot detects horizontal vertical and diagonal midpoints`() {
        assertEquals(1, PatternLockHelper.intermediateDot(0, 2))
        assertEquals(3, PatternLockHelper.intermediateDot(0, 6))
        assertEquals(4, PatternLockHelper.intermediateDot(0, 8))
        assertEquals(4, PatternLockHelper.intermediateDot(2, 6))
        assertNull(PatternLockHelper.intermediateDot(0, 5)) // knight move
        assertNull(PatternLockHelper.intermediateDot(0, 1)) // adjacent
        assertNull(PatternLockHelper.intermediateDot(-1, 2))
    }

    @Test
    fun `normalizeDots bridges skipped midpoints and filters invalid or duplicate indices`() {
        assertEquals(listOf(0, 1, 2, 5, 8), PatternLockHelper.normalizeDots(listOf(0, 2, 8)))
        assertEquals(listOf(2, 4, 6, 7), PatternLockHelper.normalizeDots(listOf(2, 6, 4, 9, -1, 7, 2)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `hashPattern rejects fewer than minimum required dots`() {
        PatternLockHelper.hashPattern(listOf(0, 1, 2))
    }

    @Test
    fun `hashPattern uses random salt and verifies matching normalized patterns`() {
        val pattern = listOf(0, 2, 4, 6) // normalizes to [0, 1, 2, 4, 6]
        val hashA = PatternLockHelper.hashPattern(pattern)
        val hashB = PatternLockHelper.hashPattern(pattern)

        assertNotEquals(hashA, hashB)
        assertTrue(hashA.contains(":"))
        assertTrue(PatternLockHelper.verifyPattern(listOf(0, 1, 2, 4, 6), hashA))
        assertTrue(PatternLockHelper.verifyPattern(pattern, hashB))
    }

    @Test
    fun `verifyPattern rejects wrong pattern short pattern and malformed hashes`() {
        val hash = PatternLockHelper.hashPattern(listOf(0, 1, 4, 7, 8))

        assertFalse(PatternLockHelper.verifyPattern(listOf(0, 1, 4, 7, 6), hash))
        assertFalse(PatternLockHelper.verifyPattern(listOf(0, 1, 4), hash))
        assertFalse(PatternLockHelper.verifyPattern(listOf(0, 1, 4, 7, 8), ""))
        assertFalse(PatternLockHelper.verifyPattern(listOf(0, 1, 4, 7, 8), "invalid_format"))
        assertFalse(PatternLockHelper.verifyPattern(listOf(0, 1, 4, 7, 8), "zzzz:1234"))
    }
}
