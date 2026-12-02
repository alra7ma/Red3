package com.example

import com.example.data.MonitorRepository
import com.example.model.CounterConfig
import com.example.model.CounterProfile
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.model.SniperRule
import com.example.util.LocalBackupHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SniperAndBackupTest {

    @Test
    fun `sniper rule disabled or empty conditions never triggers`() {
        assertFalse(SniperRule(enabled = true, targetCount = null, minJumpDelta = null).hasCondition)
        assertFalse(SniperRule(enabled = true, targetCount = 0L, minJumpDelta = -1L).hasCondition)
        assertTrue(SniperRule(enabled = true, targetCount = 100L).hasCondition)
        assertTrue(SniperRule(enabled = true, minJumpDelta = 5L).hasCondition)

        assertNull(
            MonitorRepository.evaluateSniperRule(
                rule = SniperRule(enabled = false, targetCount = 100L, minJumpDelta = 5L),
                previousCount = 90L,
                newCount = 120L,
                delta = 30L,
            )
        )
        assertNull(
            MonitorRepository.evaluateSniperRule(
                rule = SniperRule(enabled = true, targetCount = null, minJumpDelta = null),
                previousCount = 90L,
                newCount = 120L,
                delta = 30L,
            )
        )
    }

    @Test
    fun `sniper rule triggers on target threshold crossing and repeat increase only`() {
        val rule = SniperRule(enabled = true, targetCount = 200L)

        // Crossing from below 200 to >= 200
        val crossed = MonitorRepository.evaluateSniperRule(rule, previousCount = 195L, newCount = 200L, delta = 5L)
        assertNotNull(crossed)
        assertTrue(crossed!!.contains("200"))

        // Subsequent increase above target triggers
        val increasedAgain = MonitorRepository.evaluateSniperRule(rule, previousCount = 200L, newCount = 204L, delta = 4L)
        assertNotNull(increasedAgain)

        // Unchanged reading above target does NOT repeatedly ring
        val unchanged = MonitorRepository.evaluateSniperRule(rule, previousCount = 204L, newCount = 204L, delta = 0L)
        assertNull(unchanged)

        // Decrease while still above target does NOT trigger target rule
        val decreased = MonitorRepository.evaluateSniperRule(rule, previousCount = 210L, newCount = 205L, delta = -5L)
        assertNull(decreased)

        // Baseline reading already >= target triggers
        val baseline = MonitorRepository.evaluateSniperRule(rule, previousCount = null, newCount = 210L, delta = 0L)
        assertNotNull(baseline)
    }

    @Test
    fun `sniper rule supports billion scale long targets and jump deltas`() {
        val globalRule = SniperRule(enabled = true, targetCount = 8_500_000_000L, minJumpDelta = 250_000L)
        val crossed = MonitorRepository.evaluateSniperRule(
            rule = globalRule,
            previousCount = 8_499_800_000L,
            newCount = 8_500_050_000L,
            delta = 250_000L,
        )
        assertNotNull(crossed)
        assertTrue(crossed!!.contains("8,500,000,000"))
        assertTrue(crossed.contains("+250,000"))
    }

    @Test
    fun `sniper rule triggers on sudden jump delta and combines reasons`() {
        val jumpOnlyRule = SniperRule(enabled = true, minJumpDelta = 10L)

        assertNull(MonitorRepository.evaluateSniperRule(jumpOnlyRule, previousCount = null, newCount = 150L, delta = 0L))
        assertNull(MonitorRepository.evaluateSniperRule(jumpOnlyRule, previousCount = 150L, newCount = 158L, delta = 8L))

        val jumped = MonitorRepository.evaluateSniperRule(jumpOnlyRule, previousCount = 150L, newCount = 160L, delta = 10L)
        assertNotNull(jumped)
        assertTrue(jumped!!.contains("+10"))

        val combinedRule = SniperRule(enabled = true, targetCount = 155L, minJumpDelta = 10L)
        val combined = MonitorRepository.evaluateSniperRule(combinedRule, previousCount = 148L, newCount = 160L, delta = 12L)
        assertNotNull(combined)
        assertTrue(combined!!.contains("155"))
        assertTrue(combined.contains("+12"))
    }

    @Test
    fun `cooldown gating respects cooldown window and resets cleanly`() {
        assertTrue(MonitorRepository.isAlertAllowedByCooldown(lastAlertTimestampMs = null, nowMs = 50_000L, cooldownSeconds = 60))
        assertTrue(MonitorRepository.isAlertAllowedByCooldown(lastAlertTimestampMs = 49_000L, nowMs = 50_000L, cooldownSeconds = 0))
        assertFalse(MonitorRepository.isAlertAllowedByCooldown(lastAlertTimestampMs = 40_000L, nowMs = 99_999L, cooldownSeconds = 60))
        assertTrue(MonitorRepository.isAlertAllowedByCooldown(lastAlertTimestampMs = 40_000L, nowMs = 100_000L, cooldownSeconds = 60))
    }

    @Test
    fun `counter profile resolves per-counter overrides and defaults accurately`() {
        val customDefault = CounterProfile(
            key = "CUSTOM_1",
            preset = MonitorPreset.CUSTOM,
            title = "ساعة مصر",
            shortTitle = "مصر",
            url = "https://www.indexmundi.com/clocks/indicator/population/egypt",
            cssSelector = "#clock",
            isBuiltIn = false,
            includeInParallel = true,
        )
        assertEquals(60, customDefault.effectiveIntervalSeconds(60))
        assertEquals(1L, customDefault.effectiveMinAlertDelta)
        assertEquals(0, customDefault.effectiveCooldownSeconds)

        val customOverridden = customDefault.copy(
            config = CounterConfig(
                intervalSecondsOverride = 15,
                minAlertDelta = 500L,
                alertCooldownSeconds = 180,
            )
        )
        assertEquals(15, customOverridden.effectiveIntervalSeconds(60))
        assertEquals(500L, customOverridden.effectiveMinAlertDelta)
        assertEquals(180, customOverridden.effectiveCooldownSeconds)
    }

    @Test
    fun `local backup parse rejects blank input and constants remain consistent`() {
        assertNull(LocalBackupHelper.parse(""))
        assertNull(LocalBackupHelper.parse("   "))
        assertTrue(MonitorTarget.AVAILABLE_INTERVALS_SECONDS.contains(60))
        assertTrue(MonitorTarget.AVAILABLE_COOLDOWN_SECONDS.contains(180))
    }
}
