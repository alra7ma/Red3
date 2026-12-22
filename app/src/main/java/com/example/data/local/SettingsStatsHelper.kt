package com.example.data.local

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.model.ChangeDirection
import com.example.model.CounterStats
import com.example.model.MonitorTarget

internal object SettingsStatsHelper {

    // Legacy global stat keys (migrated lazily as fallback for VODAFONE_RED)
    private object LegacyRedKeys {
        val LAST_KNOWN_COUNT = intPreferencesKey("last_known_count")
        val PREVIOUS_COUNT = intPreferencesKey("previous_count")
        val LAST_DELTA = intPreferencesKey("last_delta")
        val LAST_DIRECTION = stringPreferencesKey("last_direction")
        val LAST_RAW_TEXT = stringPreferencesKey("last_raw_text")
        val LAST_SOURCE = stringPreferencesKey("last_source")
        val LAST_CHECK_MS = longPreferencesKey("last_check_ms")
        val LAST_ERROR = stringPreferencesKey("last_error")
        val TOTAL_CHECKS = intPreferencesKey("total_checks")
        val INCREASE_ALERTS = intPreferencesKey("increase_alerts")
        val DECREASE_EVENTS = intPreferencesKey("decrease_events")
        val MIN_OBSERVED = intPreferencesKey("min_observed")
        val MAX_OBSERVED = intPreferencesKey("max_observed")
    }

    private val statSuffixes = listOf(
        "_last_known_count_l",
        "_previous_count_l",
        "_last_delta_l",
        "_min_observed_l",
        "_max_observed_l",
        "_last_known_count",
        "_previous_count",
        "_last_delta",
        "_last_direction",
        "_last_raw_text",
        "_last_source",
        "_last_check_ms",
        "_last_changed_ms",
        "_last_sudden_increase_ms",
        "_last_alert_ms",
        "_last_error",
        "_total_checks",
        "_increase_alerts",
        "_decrease_events",
        "_min_observed",
        "_max_observed",
    )

    private fun intStatKey(counterKey: String, name: String) =
        intPreferencesKey("${counterKey}_$name")

    // Suffixed with "_l" to avoid ClassCastException when legacy Int keys already exist on disk
    private fun longCountStatKey(counterKey: String, name: String) =
        longPreferencesKey("${counterKey}_${name}_l")

    private fun longStatKey(counterKey: String, name: String) =
        longPreferencesKey("${counterKey}_$name")

    private fun stringStatKey(counterKey: String, name: String) =
        stringPreferencesKey("${counterKey}_$name")

    private fun readFlexLongStat(
        prefs: Preferences,
        counterKey: String,
        name: String,
        legacyRedKey: Preferences.Key<Int>?,
    ): Long? {
        return prefs[longCountStatKey(counterKey, name)]
            ?: prefs[intStatKey(counterKey, name)]?.toLong()
            ?: if (counterKey == MonitorTarget.KEY_RED && legacyRedKey != null) {
                prefs[legacyRedKey]?.toLong()
            } else {
                null
            }
    }

    fun readCounterStats(prefs: Preferences, counterKey: String): CounterStats {
        val isRed = counterKey == MonitorTarget.KEY_RED
        val validLastKnown = readFlexLongStat(prefs, counterKey, "last_known_count", LegacyRedKeys.LAST_KNOWN_COUNT)
            ?.takeIf { it >= MonitorTarget.MIN_VALID_COUNT }
        val validPrevCount = readFlexLongStat(prefs, counterKey, "previous_count", LegacyRedKeys.PREVIOUS_COUNT)
            ?.takeIf { it >= MonitorTarget.MIN_VALID_COUNT }
        val validMin = readFlexLongStat(prefs, counterKey, "min_observed", LegacyRedKeys.MIN_OBSERVED)
            ?.takeIf { it >= MonitorTarget.MIN_VALID_COUNT }
        val validMax = readFlexLongStat(prefs, counterKey, "max_observed", LegacyRedKeys.MAX_OBSERVED)
            ?.takeIf { it >= MonitorTarget.MIN_VALID_COUNT }
        return CounterStats(
            lastKnownCount = validLastKnown,
            previousCount = validPrevCount,
            lastDelta = readFlexLongStat(prefs, counterKey, "last_delta", LegacyRedKeys.LAST_DELTA) ?: 0L,
            lastDirection = (
                prefs[stringStatKey(counterKey, "last_direction")]
                    ?: if (isRed) prefs[LegacyRedKeys.LAST_DIRECTION] else null
                )?.let {
                    runCatching { ChangeDirection.valueOf(it) }.getOrNull()
                } ?: ChangeDirection.UNCHANGED,
            lastRawText = prefs[stringStatKey(counterKey, "last_raw_text")]
                ?: if (isRed) (prefs[LegacyRedKeys.LAST_RAW_TEXT] ?: "") else "",
            lastExtractionSource = prefs[stringStatKey(counterKey, "last_source")]
                ?: if (isRed) (prefs[LegacyRedKeys.LAST_SOURCE] ?: "") else "",
            lastCheckTimestampMs = prefs[longStatKey(counterKey, "last_check_ms")]
                ?: if (isRed) prefs[LegacyRedKeys.LAST_CHECK_MS] else null,
            lastChangedTimestampMs = prefs[longStatKey(counterKey, "last_changed_ms")]
                ?: prefs[longStatKey(counterKey, "last_check_ms")]
                ?: if (isRed) prefs[LegacyRedKeys.LAST_CHECK_MS] else null,
            lastSuddenIncreaseTimestampMs = prefs[longStatKey(counterKey, "last_sudden_increase_ms")],
            lastAlertTimestampMs = prefs[longStatKey(counterKey, "last_alert_ms")],
            lastErrorMessage = prefs[stringStatKey(counterKey, "last_error")]
                ?: if (isRed) prefs[LegacyRedKeys.LAST_ERROR] else null,
            totalChecksCount = prefs[intStatKey(counterKey, "total_checks")]
                ?: if (isRed) (prefs[LegacyRedKeys.TOTAL_CHECKS] ?: 0) else 0,
            increaseAlertsCount = prefs[intStatKey(counterKey, "increase_alerts")]
                ?: if (isRed) (prefs[LegacyRedKeys.INCREASE_ALERTS] ?: 0) else 0,
            decreaseEventsCount = prefs[intStatKey(counterKey, "decrease_events")]
                ?: if (isRed) (prefs[LegacyRedKeys.DECREASE_EVENTS] ?: 0) else 0,
            minObservedCount = validMin,
            maxObservedCount = validMax,
        )
    }

    fun recordLastAlertTimestampMs(prefs: MutablePreferences, counterKey: String, timestampMs: Long) {
        prefs[longStatKey(counterKey, "last_alert_ms")] = timestampMs
    }

    fun recordCheckSuccess(
        prefs: MutablePreferences,
        counterKey: String,
        newCount: Long,
        previousCount: Long?,
        delta: Long,
        direction: ChangeDirection,
        rawText: String,
        source: String,
        timestampMs: Long,
        minAlertDelta: Long,
        previousReadingWasZero: Boolean = false,
    ) {
        val isRed = counterKey == MonitorTarget.KEY_RED
        val totalKey = intStatKey(counterKey, "total_checks")
        val incKey = intStatKey(counterKey, "increase_alerts")
        val decKey = intStatKey(counterKey, "decrease_events")

        val prevTotal = prefs[totalKey] ?: if (isRed) (prefs[LegacyRedKeys.TOTAL_CHECKS] ?: 0) else 0
        val prevInc = prefs[incKey] ?: if (isRed) (prefs[LegacyRedKeys.INCREASE_ALERTS] ?: 0) else 0
        val prevDec = prefs[decKey] ?: if (isRed) (prefs[LegacyRedKeys.DECREASE_EVENTS] ?: 0) else 0
        val prevMin = readFlexLongStat(prefs, counterKey, "min_observed", LegacyRedKeys.MIN_OBSERVED)?.takeIf { it >= MonitorTarget.MIN_VALID_COUNT }
        val prevMax = readFlexLongStat(prefs, counterKey, "max_observed", LegacyRedKeys.MAX_OBSERVED)?.takeIf { it >= MonitorTarget.MIN_VALID_COUNT }

        prefs[longCountStatKey(counterKey, "last_known_count")] = newCount
        prefs.remove(intStatKey(counterKey, "last_known_count"))
        val validPrev = previousCount?.takeIf { it >= MonitorTarget.MIN_VALID_COUNT }
        if (validPrev != null) {
            prefs[longCountStatKey(counterKey, "previous_count")] = validPrev
            prefs.remove(intStatKey(counterKey, "previous_count"))
        }
        prefs[longCountStatKey(counterKey, "last_delta")] = delta
        prefs.remove(intStatKey(counterKey, "last_delta"))

        prefs[stringStatKey(counterKey, "last_direction")] = direction.name
        prefs[stringStatKey(counterKey, "last_raw_text")] = rawText
        prefs[stringStatKey(counterKey, "last_source")] = source
        prefs[longStatKey(counterKey, "last_check_ms")] = timestampMs
        if (direction != ChangeDirection.UNCHANGED ||
            prefs[longStatKey(counterKey, "last_changed_ms")] == null
        ) {
            prefs[longStatKey(counterKey, "last_changed_ms")] = timestampMs
        }
        val effectiveThreshold = minAlertDelta.coerceAtLeast(1L)
        if (!previousReadingWasZero &&
            direction == ChangeDirection.INCREASED &&
            validPrev != null &&
            (newCount - validPrev) >= effectiveThreshold
        ) {
            prefs[longStatKey(counterKey, "last_sudden_increase_ms")] = timestampMs
        }
        prefs.remove(stringStatKey(counterKey, "last_error"))
        prefs[totalKey] = prevTotal + 1
        if (direction == ChangeDirection.INCREASED) {
            prefs[incKey] = prevInc + 1
        } else if (direction == ChangeDirection.DECREASED) {
            prefs[decKey] = prevDec + 1
        }
        if (prevMin == null || newCount < prevMin) {
            prefs[longCountStatKey(counterKey, "min_observed")] = newCount
            prefs.remove(intStatKey(counterKey, "min_observed"))
        }
        if (prevMax == null || newCount > prevMax) {
            prefs[longCountStatKey(counterKey, "max_observed")] = newCount
            prefs.remove(intStatKey(counterKey, "max_observed"))
        }
    }

    fun recordCheckFailure(
        prefs: MutablePreferences,
        counterKey: String,
        errorMessage: String,
        timestampMs: Long,
    ) {
        val isRed = counterKey == MonitorTarget.KEY_RED
        val totalKey = intStatKey(counterKey, "total_checks")
        val prevTotal = prefs[totalKey] ?: if (isRed) (prefs[LegacyRedKeys.TOTAL_CHECKS] ?: 0) else 0
        prefs[longStatKey(counterKey, "last_check_ms")] = timestampMs
        prefs[stringStatKey(counterKey, "last_error")] = errorMessage
        prefs[totalKey] = prevTotal + 1
    }

    fun writeCounterStats(
        prefs: MutablePreferences,
        counterKey: String,
        stats: CounterStats,
    ) {
        stats.lastKnownCount?.takeIf { it >= MonitorTarget.MIN_VALID_COUNT }?.let { prefs[longCountStatKey(counterKey, "last_known_count")] = it }
        stats.previousCount?.takeIf { it >= MonitorTarget.MIN_VALID_COUNT }?.let { prefs[longCountStatKey(counterKey, "previous_count")] = it }
        prefs[longCountStatKey(counterKey, "last_delta")] = stats.lastDelta
        prefs[stringStatKey(counterKey, "last_direction")] = stats.lastDirection.name
        prefs[stringStatKey(counterKey, "last_raw_text")] = stats.lastRawText
        prefs[stringStatKey(counterKey, "last_source")] = stats.lastExtractionSource
        stats.lastCheckTimestampMs?.let { prefs[longStatKey(counterKey, "last_check_ms")] = it }
        stats.lastChangedTimestampMs?.let { prefs[longStatKey(counterKey, "last_changed_ms")] = it }
        stats.lastSuddenIncreaseTimestampMs?.let { prefs[longStatKey(counterKey, "last_sudden_increase_ms")] = it }
        stats.lastAlertTimestampMs?.let { prefs[longStatKey(counterKey, "last_alert_ms")] = it }
        stats.lastErrorMessage?.let { prefs[stringStatKey(counterKey, "last_error")] = it }
        prefs[intStatKey(counterKey, "total_checks")] = stats.totalChecksCount
        prefs[intStatKey(counterKey, "increase_alerts")] = stats.increaseAlertsCount
        prefs[intStatKey(counterKey, "decrease_events")] = stats.decreaseEventsCount
        stats.minObservedCount?.takeIf { it >= MonitorTarget.MIN_VALID_COUNT }?.let { prefs[longCountStatKey(counterKey, "min_observed")] = it }
        stats.maxObservedCount?.takeIf { it >= MonitorTarget.MIN_VALID_COUNT }?.let { prefs[longCountStatKey(counterKey, "max_observed")] = it }
    }

    fun clearCounterStats(prefs: MutablePreferences, counterKey: String) {
        prefs.remove(longCountStatKey(counterKey, "last_known_count"))
        prefs.remove(longCountStatKey(counterKey, "previous_count"))
        prefs.remove(longCountStatKey(counterKey, "last_delta"))
        prefs.remove(longCountStatKey(counterKey, "min_observed"))
        prefs.remove(longCountStatKey(counterKey, "max_observed"))

        prefs.remove(intStatKey(counterKey, "last_known_count"))
        prefs.remove(intStatKey(counterKey, "previous_count"))
        prefs.remove(intStatKey(counterKey, "last_delta"))
        prefs.remove(stringStatKey(counterKey, "last_direction"))
        prefs.remove(stringStatKey(counterKey, "last_raw_text"))
        prefs.remove(stringStatKey(counterKey, "last_source"))
        prefs.remove(longStatKey(counterKey, "last_check_ms"))
        prefs.remove(longStatKey(counterKey, "last_changed_ms"))
        prefs.remove(longStatKey(counterKey, "last_sudden_increase_ms"))
        prefs.remove(longStatKey(counterKey, "last_alert_ms"))
        prefs.remove(stringStatKey(counterKey, "last_error"))
        prefs.remove(intStatKey(counterKey, "total_checks"))
        prefs.remove(intStatKey(counterKey, "increase_alerts"))
        prefs.remove(intStatKey(counterKey, "decrease_events"))
        prefs.remove(intStatKey(counterKey, "min_observed"))
        prefs.remove(intStatKey(counterKey, "max_observed"))

        if (counterKey == MonitorTarget.KEY_RED) {
            prefs.remove(LegacyRedKeys.LAST_KNOWN_COUNT)
            prefs.remove(LegacyRedKeys.PREVIOUS_COUNT)
            prefs.remove(LegacyRedKeys.LAST_DELTA)
            prefs.remove(LegacyRedKeys.LAST_DIRECTION)
            prefs.remove(LegacyRedKeys.LAST_RAW_TEXT)
            prefs.remove(LegacyRedKeys.LAST_SOURCE)
            prefs.remove(LegacyRedKeys.LAST_CHECK_MS)
            prefs.remove(LegacyRedKeys.LAST_ERROR)
            prefs.remove(LegacyRedKeys.TOTAL_CHECKS)
            prefs.remove(LegacyRedKeys.INCREASE_ALERTS)
            prefs.remove(LegacyRedKeys.DECREASE_EVENTS)
            prefs.remove(LegacyRedKeys.MIN_OBSERVED)
            prefs.remove(LegacyRedKeys.MAX_OBSERVED)
        }
    }

    fun isCounterStatKeyName(keyName: String): Boolean =
        statSuffixes.any { suffix -> keyName.endsWith(suffix) }

    fun clearAllCounterStats(prefs: MutablePreferences) {
        prefs.asMap().keys.toList().forEach { key ->
            if (isCounterStatKeyName(key.name)) {
                prefs.remove(key)
            }
        }
        clearCounterStats(prefs, MonitorTarget.KEY_RED)
        clearCounterStats(prefs, MonitorTarget.KEY_FLEX)
    }
}
