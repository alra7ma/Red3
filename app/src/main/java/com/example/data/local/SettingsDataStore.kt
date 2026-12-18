package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppThemeMode
import com.example.model.AppThemePalette
import com.example.model.ChangeDirection
import com.example.model.CounterCategory
import com.example.model.CounterConfig
import com.example.model.CounterStats
import com.example.model.FloatingOverlayConfig
import com.example.model.FloatingTapAction
import com.example.model.MonitorPreferences
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.model.QuietAlertEvent
import com.example.util.LocalBackupPayload
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

internal val Context.monitorDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "red_monitor_prefs")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val MONITOR_PRESET = stringPreferencesKey("monitor_preset")
        val ACTIVE_COUNTER_KEY = stringPreferencesKey("active_counter_key")
        val TARGET_URL = stringPreferencesKey("target_url")
        val INTERVAL_SECONDS = intPreferencesKey("interval_seconds")
        val CUSTOM_CSS_SELECTOR = stringPreferencesKey("custom_css_selector")
        val PARALLEL_MONITORING = booleanPreferencesKey("parallel_monitoring")
        val PARALLEL_RED_ENABLED = booleanPreferencesKey("parallel_red_enabled")
        val PARALLEL_FLEX_ENABLED = booleanPreferencesKey("parallel_flex_enabled")
        val NOTIFY_ON_INCREASE = booleanPreferencesKey("notify_on_increase")
        val NOTIFY_ON_DECREASE = booleanPreferencesKey("notify_on_decrease")
        val FLASH_DROP_ALERT_ENABLED = booleanPreferencesKey("flash_drop_alert_enabled")
        val FLASH_DROP_MIN_DELTA = longPreferencesKey("flash_drop_min_delta")
        val QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        val QUIET_START_MINUTES = intPreferencesKey("quiet_start_minutes")
        val QUIET_END_MINUTES = intPreferencesKey("quiet_end_minutes")
        val MORNING_SUMMARY_ENABLED = booleanPreferencesKey("morning_summary_enabled")
        val QUIET_PENDING_EVENTS_JSON = stringPreferencesKey("quiet_pending_events_json")
        val LAST_MORNING_SUMMARY_DATE = stringPreferencesKey("last_morning_summary_date")
        val FLOATING_OVERLAY_ENABLED = booleanPreferencesKey("floating_overlay_enabled")
        val FLOATING_OVERLAY_CONFIG_JSON = stringPreferencesKey("floating_overlay_config_json")
        val COUNTER_CONFIGS_JSON = stringPreferencesKey("counter_configs_json")
        val HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("has_completed_onboarding")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        val ALERT_TONE_URI = stringPreferencesKey("alert_tone_uri")
        val ALERT_TONE_TITLE = stringPreferencesKey("alert_tone_title")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val THEME_PALETTE = stringPreferencesKey("theme_palette")
        val AUTO_VIP_SNAPSHOT_ON_DROP = booleanPreferencesKey("auto_vip_snapshot_on_drop")
        val SHOW_PERSISTENT_NOTIFICATION = booleanPreferencesKey("show_persistent_notification")
        val MONITORING_ENABLED = booleanPreferencesKey("monitoring_enabled")
        val LEGACY_CUSTOM_MIGRATED = booleanPreferencesKey("legacy_custom_migrated")

        // Legacy global stat keys (migrated lazily as fallback for VODAFONE_RED)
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

    private fun intStatKey(counterKey: String, name: String) =
        intPreferencesKey("${counterKey}_$name")

    // Suffixed with "_l" to avoid ClassCastException when legacy Int keys already exist on disk
    private fun longCountStatKey(counterKey: String, name: String) =
        longPreferencesKey("${counterKey}_${name}_l")

    private fun longStatKey(counterKey: String, name: String) =
        longPreferencesKey("${counterKey}_$name")

    private fun stringStatKey(counterKey: String, name: String) =
        stringPreferencesKey("${counterKey}_$name")

    val rawDataFlow: Flow<Preferences> = context.monitorDataStore.data

    val preferencesFlow: Flow<MonitorPreferences> =
        context.monitorDataStore.data.map { prefs ->
            toMonitorPreferences(prefs)
        }

    private fun monitoringEnabledKey(counterKey: String) =
        booleanPreferencesKey("${counterKey}_monitoring_enabled")

    private fun resolvedActiveCounterKey(prefs: Preferences): String {
        val activePreset = prefs[Keys.MONITOR_PRESET]?.let {
            runCatching { MonitorPreset.valueOf(it) }.getOrNull()
        } ?: MonitorPreset.VODAFONE_RED
        return prefs[Keys.ACTIVE_COUNTER_KEY]?.takeIf { it.isNotBlank() }
            ?: activePreset.name
    }

    private fun migrateLegacyMonitoringIfNeeded(prefs: MutablePreferences) {
        val legacy = prefs[Keys.MONITORING_ENABLED] ?: return
        val prevActive = resolvedActiveCounterKey(prefs)
        if (prefs[monitoringEnabledKey(prevActive)] == null) {
            prefs[monitoringEnabledKey(prevActive)] = legacy
        }
        prefs.remove(Keys.MONITORING_ENABLED)
    }

    fun isCounterMonitoringEnabled(prefs: Preferences, counterKey: String): Boolean {
        val explicit = prefs[monitoringEnabledKey(counterKey)]
        if (explicit != null) return explicit
        val hasAnyPerCounterFlag = prefs.asMap().keys.any { it.name.endsWith("_monitoring_enabled") }
        if (hasAnyPerCounterFlag) return false
        return (prefs[Keys.MONITORING_ENABLED] == true) && (counterKey == resolvedActiveCounterKey(prefs))
    }

    fun readMonitoredCounterKeys(prefs: Preferences): Set<String> {
        val explicit = prefs.asMap().entries.mapNotNullTo(LinkedHashSet()) { (k, v) ->
            if (k.name.endsWith("_monitoring_enabled") && (v as? Boolean == true)) {
                k.name.removeSuffix("_monitoring_enabled")
            } else {
                null
            }
        }
        if (explicit.isNotEmpty()) return explicit
        if (prefs.asMap().keys.none { it.name.endsWith("_monitoring_enabled") } &&
            prefs[Keys.MONITORING_ENABLED] == true
        ) {
            return setOf(resolvedActiveCounterKey(prefs))
        }
        return emptySet()
    }

    fun toMonitorPreferences(prefs: Preferences): MonitorPreferences {
        val activePreset = prefs[Keys.MONITOR_PRESET]?.let {
            runCatching { MonitorPreset.valueOf(it) }.getOrNull()
        } ?: MonitorPreset.VODAFONE_RED
        val activeKey = prefs[Keys.ACTIVE_COUNTER_KEY]?.takeIf { it.isNotBlank() }
            ?: activePreset.name
        val stats = readCounterStats(prefs, activeKey)
        val defaultName = when (activePreset) {
            MonitorPreset.VODAFONE_RED -> "أرقام فودافون ريد"
            MonitorPreset.VODAFONE_FLEX -> "أرقام فودافون فليكس"
            MonitorPreset.CUSTOM -> "عداد مخصص"
        }
        val activeMonitoring = isCounterMonitoringEnabled(prefs, activeKey)
        val anyMonitoring = readMonitoredCounterKeys(prefs).isNotEmpty()

        return MonitorPreferences(
            monitorPreset = activePreset,
            activeCounterKey = activeKey,
            activeCounterName = defaultName,
            targetUrl = prefs[Keys.TARGET_URL] ?: MonitorTarget.DEFAULT_URL,
            intervalSeconds = prefs[Keys.INTERVAL_SECONDS] ?: 60,
            customCssSelector = prefs[Keys.CUSTOM_CSS_SELECTOR] ?: "",
            parallelMonitoringEnabled = false,
            parallelRedEnabled = prefs[Keys.PARALLEL_RED_ENABLED] ?: true,
            parallelFlexEnabled = prefs[Keys.PARALLEL_FLEX_ENABLED] ?: true,
            notifyOnIncrease = true,
            notifyOnDecrease = false,
            flashDropAlertEnabled = prefs[Keys.FLASH_DROP_ALERT_ENABLED] ?: true,
            flashDropMinDelta = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong(),
            quietHoursEnabled = prefs[Keys.QUIET_HOURS_ENABLED] ?: false,
            quietStartMinutes = prefs[Keys.QUIET_START_MINUTES] ?: (23 * 60),
            quietEndMinutes = prefs[Keys.QUIET_END_MINUTES] ?: (8 * 60),
            morningSummaryEnabled = prefs[Keys.MORNING_SUMMARY_ENABLED] ?: true,
            floatingOverlayEnabled = prefs[Keys.FLOATING_OVERLAY_ENABLED] ?: false,
            floatingOverlayConfig = readFloatingOverlayConfig(prefs),
            hasCompletedOnboarding = prefs[Keys.HAS_COMPLETED_ONBOARDING] ?: false,
            soundEnabled = true,
            vibrationEnabled = prefs[Keys.VIBRATION_ENABLED] ?: true,
            alertToneUri = prefs[Keys.ALERT_TONE_URI] ?: "",
            alertToneTitle = prefs[Keys.ALERT_TONE_TITLE] ?: "النغمة الافتراضية",
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { AppThemeMode.valueOf(it) }.getOrNull()
            } ?: AppThemeMode.SYSTEM,
            themePalette = prefs[Keys.THEME_PALETTE]?.let {
                runCatching { AppThemePalette.valueOf(it) }.getOrNull()
            } ?: AppThemePalette.GEMINI_SAPPHIRE,
            autoVipSnapshotOnDropEnabled = prefs[Keys.AUTO_VIP_SNAPSHOT_ON_DROP] ?: false,
            showPersistentNotification = prefs[Keys.SHOW_PERSISTENT_NOTIFICATION] ?: true,
            isMonitoringEnabled = activeMonitoring,
            lastKnownCount = stats.lastKnownCount,
            previousCount = stats.previousCount,
            lastDelta = stats.lastDelta,
            lastDirection = stats.lastDirection,
            lastRawText = stats.lastRawText,
            lastExtractionSource = stats.lastExtractionSource,
            lastCheckTimestampMs = stats.lastCheckTimestampMs,
            lastChangedTimestampMs = stats.lastChangedTimestampMs,
            lastSuddenIncreaseTimestampMs = stats.lastSuddenIncreaseTimestampMs,
            lastErrorMessage = stats.lastErrorMessage,
            totalChecksCount = stats.totalChecksCount,
            increaseAlertsCount = stats.increaseAlertsCount,
            decreaseEventsCount = stats.decreaseEventsCount,
            minObservedCount = stats.minObservedCount,
            maxObservedCount = stats.maxObservedCount,
            anyMonitoringEnabled = anyMonitoring,
        )
    }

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
        val validLastKnown = readFlexLongStat(prefs, counterKey, "last_known_count", Keys.LAST_KNOWN_COUNT)
            ?.takeIf { it > 0L }
        val validPrevCount = readFlexLongStat(prefs, counterKey, "previous_count", Keys.PREVIOUS_COUNT)
            ?.takeIf { it > 0L }
        val validMin = readFlexLongStat(prefs, counterKey, "min_observed", Keys.MIN_OBSERVED)
            ?.takeIf { it > 0L }
        val validMax = readFlexLongStat(prefs, counterKey, "max_observed", Keys.MAX_OBSERVED)
            ?.takeIf { it > 0L }
        return CounterStats(
            lastKnownCount = validLastKnown,
            previousCount = validPrevCount,
            lastDelta = readFlexLongStat(prefs, counterKey, "last_delta", Keys.LAST_DELTA) ?: 0L,
            lastDirection = (
                prefs[stringStatKey(counterKey, "last_direction")]
                    ?: if (isRed) prefs[Keys.LAST_DIRECTION] else null
                )?.let {
                    runCatching { ChangeDirection.valueOf(it) }.getOrNull()
                } ?: ChangeDirection.UNCHANGED,
            lastRawText = prefs[stringStatKey(counterKey, "last_raw_text")]
                ?: if (isRed) (prefs[Keys.LAST_RAW_TEXT] ?: "") else "",
            lastExtractionSource = prefs[stringStatKey(counterKey, "last_source")]
                ?: if (isRed) (prefs[Keys.LAST_SOURCE] ?: "") else "",
            lastCheckTimestampMs = prefs[longStatKey(counterKey, "last_check_ms")]
                ?: if (isRed) prefs[Keys.LAST_CHECK_MS] else null,
            lastChangedTimestampMs = prefs[longStatKey(counterKey, "last_changed_ms")]
                ?: prefs[longStatKey(counterKey, "last_check_ms")]
                ?: if (isRed) prefs[Keys.LAST_CHECK_MS] else null,
            lastSuddenIncreaseTimestampMs = prefs[longStatKey(counterKey, "last_sudden_increase_ms")],
            lastAlertTimestampMs = prefs[longStatKey(counterKey, "last_alert_ms")],
            lastErrorMessage = prefs[stringStatKey(counterKey, "last_error")]
                ?: if (isRed) prefs[Keys.LAST_ERROR] else null,
            totalChecksCount = prefs[intStatKey(counterKey, "total_checks")]
                ?: if (isRed) (prefs[Keys.TOTAL_CHECKS] ?: 0) else 0,
            increaseAlertsCount = prefs[intStatKey(counterKey, "increase_alerts")]
                ?: if (isRed) (prefs[Keys.INCREASE_ALERTS] ?: 0) else 0,
            decreaseEventsCount = prefs[intStatKey(counterKey, "decrease_events")]
                ?: if (isRed) (prefs[Keys.DECREASE_EVENTS] ?: 0) else 0,
            minObservedCount = validMin,
            maxObservedCount = validMax,
        )
    }

    fun isLegacyCustomMigrated(prefs: Preferences): Boolean =
        prefs[Keys.LEGACY_CUSTOM_MIGRATED] ?: false

    suspend fun markLegacyCustomMigrated() {
        context.monitorDataStore.edit { it[Keys.LEGACY_CUSTOM_MIGRATED] = true }
    }

    fun readLegacyCustomTarget(prefs: Preferences): Pair<String, String>? {
        val url = prefs[Keys.TARGET_URL]?.trim().orEmpty()
        val selector = prefs[Keys.CUSTOM_CSS_SELECTOR]?.trim().orEmpty()
        val hasCustomUrl = url.isNotBlank() &&
            url != MonitorTarget.RED_URL &&
            url != MonitorTarget.FLEX_URL
        return if (hasCustomUrl || selector.isNotBlank()) {
            url.ifBlank { MonitorTarget.RED_URL } to selector
        } else {
            null
        }
    }

    suspend fun setActiveCounter(
        preset: MonitorPreset,
        counterKey: String,
        targetUrl: String? = null,
        customSelector: String? = null,
    ) {
        context.monitorDataStore.edit { prefs ->
            migrateLegacyMonitoringIfNeeded(prefs)
            prefs[Keys.MONITOR_PRESET] = preset.name
            prefs[Keys.ACTIVE_COUNTER_KEY] = counterKey
            if (targetUrl != null) {
                prefs[Keys.TARGET_URL] = targetUrl
            }
            if (customSelector != null) {
                prefs[Keys.CUSTOM_CSS_SELECTOR] = customSelector
            }
        }
    }

    suspend fun updateIntervalSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(
            com.example.util.IntervalDurationHelper.MIN_INTERVAL_SECONDS,
            com.example.util.IntervalDurationHelper.MAX_INTERVAL_SECONDS,
        )
        context.monitorDataStore.edit { it[Keys.INTERVAL_SECONDS] = clamped }
    }

    suspend fun updateCustomCssSelector(selector: String) {
        context.monitorDataStore.edit { it[Keys.CUSTOM_CSS_SELECTOR] = selector.trim() }
    }

    suspend fun configureCustomTarget(url: String, clearSelector: Boolean) {
        val clean = url.trim()
        context.monitorDataStore.edit { prefs ->
            migrateLegacyMonitoringIfNeeded(prefs)
            prefs[Keys.MONITOR_PRESET] = MonitorPreset.CUSTOM.name
            prefs[Keys.ACTIVE_COUNTER_KEY] = MonitorPreset.CUSTOM.name
            if (clean.isNotEmpty()) {
                prefs[Keys.TARGET_URL] = clean
            }
            if (clearSelector) {
                prefs.remove(Keys.CUSTOM_CSS_SELECTOR)
                clearCounterStats(prefs, MonitorPreset.CUSTOM.name)
            }
        }
    }

    suspend fun setParallelMonitoringEnabled(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.PARALLEL_MONITORING] = enabled }
    }

    suspend fun setBuiltInParallelEnabled(preset: MonitorPreset, enabled: Boolean) {
        context.monitorDataStore.edit { prefs ->
            when (preset) {
                MonitorPreset.VODAFONE_RED -> prefs[Keys.PARALLEL_RED_ENABLED] = enabled
                MonitorPreset.VODAFONE_FLEX -> prefs[Keys.PARALLEL_FLEX_ENABLED] = enabled
                MonitorPreset.CUSTOM -> Unit
            }
        }
    }

    suspend fun setNotifyOnIncrease(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.NOTIFY_ON_INCREASE] = enabled }
    }

    suspend fun setNotifyOnDecrease(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.NOTIFY_ON_DECREASE] = enabled }
    }

    suspend fun setFlashDropAlertEnabled(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.FLASH_DROP_ALERT_ENABLED] = enabled }
    }

    suspend fun setFlashDropMinDelta(minDelta: Long) {
        context.monitorDataStore.edit { it[Keys.FLASH_DROP_MIN_DELTA] = minDelta.coerceAtLeast(1L) }
    }

    suspend fun setQuietHoursEnabled(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.QUIET_HOURS_ENABLED] = enabled }
    }

    suspend fun setQuietStartMinutes(minutes: Int) {
        context.monitorDataStore.edit {
            it[Keys.QUIET_START_MINUTES] = minutes.coerceIn(0, 23 * 60 + 59)
        }
    }

    suspend fun setQuietEndMinutes(minutes: Int) {
        context.monitorDataStore.edit {
            it[Keys.QUIET_END_MINUTES] = minutes.coerceIn(0, 23 * 60 + 59)
        }
    }

    suspend fun setMorningSummaryEnabled(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.MORNING_SUMMARY_ENABLED] = enabled }
    }

    suspend fun appendQuietAlertEvent(event: QuietAlertEvent) {
        context.monitorDataStore.edit { prefs ->
            val current = parseQuietEvents(prefs[Keys.QUIET_PENDING_EVENTS_JSON].orEmpty())
                .takeLast(39)
                .toMutableList()
            current.add(event)
            prefs[Keys.QUIET_PENDING_EVENTS_JSON] = serializeQuietEvents(current)
        }
    }

    suspend fun consumeQuietAlertEvents(): List<QuietAlertEvent> {
        var result: List<QuietAlertEvent> = emptyList()
        context.monitorDataStore.edit { prefs ->
            result = parseQuietEvents(prefs[Keys.QUIET_PENDING_EVENTS_JSON].orEmpty())
            prefs.remove(Keys.QUIET_PENDING_EVENTS_JSON)
        }
        return result
    }

    suspend fun removeQuietAlertEvent(counterKey: String, timestampMs: Long) {
        context.monitorDataStore.edit { prefs ->
            val current = parseQuietEvents(prefs[Keys.QUIET_PENDING_EVENTS_JSON].orEmpty())
            if (current.isEmpty()) return@edit
            val filtered = current.filterNot {
                it.counterKey == counterKey && it.timestampMs == timestampMs
            }
            if (filtered.size != current.size) {
                if (filtered.isEmpty()) {
                    prefs.remove(Keys.QUIET_PENDING_EVENTS_JSON)
                } else {
                    prefs[Keys.QUIET_PENDING_EVENTS_JSON] = serializeQuietEvents(filtered)
                }
            }
        }
    }

    fun readQuietPendingEvents(prefs: Preferences): List<QuietAlertEvent> =
        parseQuietEvents(prefs[Keys.QUIET_PENDING_EVENTS_JSON].orEmpty())

    fun getLastMorningSummaryDateKey(prefs: Preferences): String =
        prefs[Keys.LAST_MORNING_SUMMARY_DATE].orEmpty()

    suspend fun setLastMorningSummaryDateKey(dateKey: String) {
        context.monitorDataStore.edit { it[Keys.LAST_MORNING_SUMMARY_DATE] = dateKey }
    }

    suspend fun setFloatingOverlayEnabled(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.FLOATING_OVERLAY_ENABLED] = enabled }
    }

    suspend fun setFloatingOverlayConfig(config: FloatingOverlayConfig) {
        context.monitorDataStore.edit {
            it[Keys.FLOATING_OVERLAY_CONFIG_JSON] = serializeFloatingOverlayConfig(config)
        }
    }

    private fun readFloatingOverlayConfig(prefs: Preferences): FloatingOverlayConfig {
        val raw = prefs[Keys.FLOATING_OVERLAY_CONFIG_JSON].orEmpty()
        if (raw.isBlank()) return FloatingOverlayConfig()
        return runCatching {
            val obj = JSONObject(raw)
            val defaults = FloatingOverlayConfig()
            FloatingOverlayConfig(
                pinnedCounterKey = obj.optString("pinnedCounterKey", defaults.pinnedCounterKey),
                showStatusDot = obj.optBoolean("showStatusDot", defaults.showStatusDot),
                showCounterName = obj.optBoolean("showCounterName", defaults.showCounterName),
                showCountValue = obj.optBoolean("showCountValue", defaults.showCountValue),
                showDeltaChip = obj.optBoolean("showDeltaChip", defaults.showDeltaChip),
                showVipButton = obj.optBoolean("showVipButton", defaults.showVipButton),
                showRefreshButton = obj.optBoolean("showRefreshButton", defaults.showRefreshButton),
                showMonitorToggleButton = obj.optBoolean("showMonitorToggleButton", defaults.showMonitorToggleButton),
                showCloseButton = obj.optBoolean("showCloseButton", defaults.showCloseButton),
                primaryTapAction = runCatching {
                    FloatingTapAction.valueOf(
                        obj.optString("primaryTapAction", defaults.primaryTapAction.name)
                    )
                }.getOrDefault(defaults.primaryTapAction),
                longPressAction = runCatching {
                    FloatingTapAction.valueOf(
                        obj.optString("longPressAction", defaults.longPressAction.name)
                    )
                }.getOrDefault(defaults.longPressAction),
            )
        }.getOrDefault(FloatingOverlayConfig())
    }

    private fun serializeFloatingOverlayConfig(config: FloatingOverlayConfig): String =
        JSONObject().apply {
            put("pinnedCounterKey", config.pinnedCounterKey)
            put("showStatusDot", config.showStatusDot)
            put("showCounterName", config.showCounterName)
            put("showCountValue", config.showCountValue)
            put("showDeltaChip", config.showDeltaChip)
            put("showVipButton", config.showVipButton)
            put("showRefreshButton", config.showRefreshButton)
            put("showMonitorToggleButton", config.showMonitorToggleButton)
            put("showCloseButton", config.showCloseButton)
            put("primaryTapAction", config.primaryTapAction.name)
            put("longPressAction", config.longPressAction.name)
        }.toString()

    suspend fun setHasCompletedOnboarding(completed: Boolean) {
        context.monitorDataStore.edit { it[Keys.HAS_COMPLETED_ONBOARDING] = completed }
    }

    fun readCounterConfigs(prefs: Preferences): Map<String, CounterConfig> {
        val raw = prefs[Keys.COUNTER_CONFIGS_JSON].orEmpty()
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val c = obj.optJSONObject(key) ?: continue
                    val intervalOverride = if (c.has("intervalSecondsOverride")) {
                        c.optInt("intervalSecondsOverride").takeIf {
                            it in com.example.util.IntervalDurationHelper.MIN_INTERVAL_SECONDS..com.example.util.IntervalDurationHelper.MAX_INTERVAL_SECONDS
                        }
                    } else null
                    val minDelta = if (c.has("minAlertDelta")) {
                        c.optLong("minAlertDelta").takeIf { it >= 1L }
                    } else null
                    val cooldown = c.optInt("alertCooldownSeconds", 0).coerceAtLeast(0)
                    val accent = if (c.has("accentColorArgb")) c.optLong("accentColorArgb") else null
                    val category = runCatching {
                        CounterCategory.valueOf(c.optString("category", CounterCategory.CUSTOM.name))
                    }.getOrDefault(CounterCategory.CUSTOM)
                    put(
                        key,
                        CounterConfig(
                            intervalSecondsOverride = intervalOverride,
                            minAlertDelta = minDelta,
                            alertCooldownSeconds = cooldown,
                            accentColorArgb = accent,
                            category = category,
                        ),
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    suspend fun setCounterConfig(counterKey: String, config: CounterConfig) {
        context.monitorDataStore.edit { prefs ->
            val map = readCounterConfigs(prefs).toMutableMap()
            if (config.isDefault) {
                map.remove(counterKey)
            } else {
                map[counterKey] = config
            }
            prefs[Keys.COUNTER_CONFIGS_JSON] = serializeCounterConfigs(map)
        }
    }

    suspend fun removeCounterConfig(counterKey: String) {
        context.monitorDataStore.edit { prefs ->
            val map = readCounterConfigs(prefs).toMutableMap()
            if (map.remove(counterKey) != null) {
                prefs[Keys.COUNTER_CONFIGS_JSON] = serializeCounterConfigs(map)
            }
            prefs.remove(monitoringEnabledKey(counterKey))
        }
    }

    private fun serializeCounterConfigs(configs: Map<String, CounterConfig>): String {
        val obj = JSONObject()
        configs.forEach { (key, cfg) ->
            obj.put(
                key,
                JSONObject().apply {
                    if (cfg.intervalSecondsOverride != null) {
                        put("intervalSecondsOverride", cfg.intervalSecondsOverride)
                    }
                    if (cfg.minAlertDelta != null) {
                        put("minAlertDelta", cfg.minAlertDelta)
                    }
                    put("alertCooldownSeconds", cfg.alertCooldownSeconds)
                    if (cfg.accentColorArgb != null) {
                        put("accentColorArgb", cfg.accentColorArgb)
                    }
                    put("category", cfg.category.name)
                },
            )
        }
        return obj.toString()
    }

    suspend fun applyRestoredSettings(
        payload: LocalBackupPayload,
        restoreSettings: Boolean = true,
        restoreStats: Boolean = true,
        mergeMode: Boolean = false,
    ) {
        context.monitorDataStore.edit { prefs ->
            if (restoreSettings) {
                prefs[Keys.INTERVAL_SECONDS] = payload.intervalSeconds.coerceIn(
                    com.example.util.IntervalDurationHelper.MIN_INTERVAL_SECONDS,
                    com.example.util.IntervalDurationHelper.MAX_INTERVAL_SECONDS,
                )
                prefs[Keys.PARALLEL_MONITORING] = false
                prefs[Keys.PARALLEL_RED_ENABLED] = payload.parallelRedEnabled
                prefs[Keys.PARALLEL_FLEX_ENABLED] = payload.parallelFlexEnabled
                prefs[Keys.NOTIFY_ON_INCREASE] = true
                prefs[Keys.NOTIFY_ON_DECREASE] = false
                prefs[Keys.FLASH_DROP_ALERT_ENABLED] = payload.flashDropAlertEnabled
                prefs[Keys.FLASH_DROP_MIN_DELTA] = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong()
                prefs[Keys.QUIET_HOURS_ENABLED] = payload.quietHoursEnabled
                prefs[Keys.QUIET_START_MINUTES] = payload.quietStartMinutes.coerceIn(0, 23 * 60 + 59)
                prefs[Keys.QUIET_END_MINUTES] = payload.quietEndMinutes.coerceIn(0, 23 * 60 + 59)
                prefs[Keys.MORNING_SUMMARY_ENABLED] = payload.morningSummaryEnabled
                prefs[Keys.SOUND_ENABLED] = true
                prefs[Keys.VIBRATION_ENABLED] = payload.vibrationEnabled
                prefs[Keys.SHOW_PERSISTENT_NOTIFICATION] = payload.showPersistentNotification
                prefs[Keys.THEME_MODE] = payload.themeMode.name
                prefs[Keys.THEME_PALETTE] = payload.themePalette.name
                prefs[Keys.AUTO_VIP_SNAPSHOT_ON_DROP] = payload.autoVipSnapshotOnDropEnabled
                prefs[Keys.FLOATING_OVERLAY_CONFIG_JSON] =
                    serializeFloatingOverlayConfig(payload.floatingOverlayConfig)

                if (payload.isFullBackup) {
                    prefs[Keys.MONITOR_PRESET] = payload.monitorPreset.name
                    prefs[Keys.ACTIVE_COUNTER_KEY] = payload.activeCounterKey
                    prefs[Keys.TARGET_URL] = payload.targetUrl
                    prefs[Keys.CUSTOM_CSS_SELECTOR] = payload.customCssSelector
                    prefs.remove(Keys.MONITORING_ENABLED)
                    if (!mergeMode) {
                        prefs.asMap().keys.toList()
                            .filter { it.name.endsWith("_monitoring_enabled") }
                            .forEach { prefs.remove(it) }
                    }
                    if (payload.monitoredCounterKeys.isNotEmpty()) {
                        payload.monitoredCounterKeys.forEach { key ->
                            prefs[monitoringEnabledKey(key)] = true
                        }
                    } else if (payload.isMonitoringEnabled) {
                        prefs[monitoringEnabledKey(payload.activeCounterKey)] = true
                    }
                    prefs[Keys.ALERT_TONE_URI] = payload.alertToneUri
                    prefs[Keys.ALERT_TONE_TITLE] = payload.alertToneTitle
                    prefs[Keys.HAS_COMPLETED_ONBOARDING] = payload.hasCompletedOnboarding
                    prefs[Keys.FLOATING_OVERLAY_ENABLED] = payload.floatingOverlayEnabled
                    prefs[Keys.LEGACY_CUSTOM_MIGRATED] = true

                    if (mergeMode) {
                        if (payload.counterConfigs.isNotEmpty()) {
                            val mergedConfigs = readCounterConfigs(prefs).toMutableMap()
                            payload.counterConfigs.forEach { (k, cfg) ->
                                mergedConfigs.putIfAbsent(k, cfg)
                            }
                            prefs[Keys.COUNTER_CONFIGS_JSON] = serializeCounterConfigs(mergedConfigs)
                        }
                    } else {
                        if (payload.counterConfigs.isEmpty()) {
                            prefs.remove(Keys.COUNTER_CONFIGS_JSON)
                        } else {
                            prefs[Keys.COUNTER_CONFIGS_JSON] = serializeCounterConfigs(payload.counterConfigs)
                        }
                    }
                } else {
                    if (payload.counterConfigs.isNotEmpty()) {
                        val mergedConfigs = readCounterConfigs(prefs).toMutableMap()
                        mergedConfigs.putAll(payload.counterConfigs)
                        prefs[Keys.COUNTER_CONFIGS_JSON] = serializeCounterConfigs(mergedConfigs)
                    }
                }
            }

            if (restoreStats && payload.isFullBackup) {
                if (mergeMode) {
                    val existingQuiet = parseQuietEvents(prefs[Keys.QUIET_PENDING_EVENTS_JSON].orEmpty())
                    val mergedQuiet = (existingQuiet + payload.quietPendingEvents)
                        .distinctBy { "${it.counterKey}|${it.timestampMs}" }
                        .sortedBy { it.timestampMs }
                        .takeLast(40)
                    if (mergedQuiet.isEmpty()) {
                        prefs.remove(Keys.QUIET_PENDING_EVENTS_JSON)
                    } else {
                        prefs[Keys.QUIET_PENDING_EVENTS_JSON] = serializeQuietEvents(mergedQuiet)
                    }
                    if (prefs[Keys.LAST_MORNING_SUMMARY_DATE].isNullOrBlank() &&
                        payload.lastMorningSummaryDateKey.isNotBlank()
                    ) {
                        prefs[Keys.LAST_MORNING_SUMMARY_DATE] = payload.lastMorningSummaryDateKey
                    }
                    payload.counterStats.forEach { (counterKey, incomingStats) ->
                        val existing = readCounterStats(prefs, counterKey)
                        val existingHasData = existing.lastKnownCount != null ||
                            existing.totalChecksCount > 0 ||
                            existing.lastCheckTimestampMs != null
                        if (!existingHasData) {
                            writeCounterStats(prefs, counterKey, incomingStats)
                        }
                    }
                } else {
                    if (payload.quietPendingEvents.isEmpty()) {
                        prefs.remove(Keys.QUIET_PENDING_EVENTS_JSON)
                    } else {
                        prefs[Keys.QUIET_PENDING_EVENTS_JSON] =
                            serializeQuietEvents(payload.quietPendingEvents)
                    }
                    if (payload.lastMorningSummaryDateKey.isBlank()) {
                        prefs.remove(Keys.LAST_MORNING_SUMMARY_DATE)
                    } else {
                        prefs[Keys.LAST_MORNING_SUMMARY_DATE] = payload.lastMorningSummaryDateKey
                    }

                    clearAllCounterStats(prefs)
                    payload.counterStats.forEach { (counterKey, stats) ->
                        writeCounterStats(prefs, counterKey, stats)
                    }
                }
            }
        }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.SOUND_ENABLED] = true }
    }

    suspend fun setVibrationEnabled(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.VIBRATION_ENABLED] = enabled }
    }

    suspend fun setAlertTone(uri: String, title: String) {
        context.monitorDataStore.edit { prefs ->
            prefs[Keys.ALERT_TONE_URI] = uri.trim()
            prefs[Keys.ALERT_TONE_TITLE] = title.trim().ifEmpty { "النغمة الافتراضية" }
        }
    }

    suspend fun setMonitorPreset(preset: MonitorPreset) {
        context.monitorDataStore.edit { prefs ->
            migrateLegacyMonitoringIfNeeded(prefs)
            prefs[Keys.MONITOR_PRESET] = preset.name
            prefs[Keys.ACTIVE_COUNTER_KEY] = preset.name
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.monitorDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setThemePalette(palette: AppThemePalette) {
        context.monitorDataStore.edit { it[Keys.THEME_PALETTE] = palette.name }
    }

    suspend fun setAutoVipSnapshotOnDropEnabled(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.AUTO_VIP_SNAPSHOT_ON_DROP] = enabled }
    }

    suspend fun setShowPersistentNotification(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.SHOW_PERSISTENT_NOTIFICATION] = enabled }
    }

    suspend fun setCounterMonitoringEnabled(counterKey: String, enabled: Boolean) {
        context.monitorDataStore.edit { prefs ->
            migrateLegacyMonitoringIfNeeded(prefs)
            prefs[monitoringEnabledKey(counterKey)] = enabled
        }
    }

    suspend fun setMonitoringEnabled(enabled: Boolean) {
        context.monitorDataStore.edit { prefs ->
            val activeKey = resolvedActiveCounterKey(prefs)
            prefs.remove(Keys.MONITORING_ENABLED)
            prefs[monitoringEnabledKey(activeKey)] = enabled
        }
    }

    suspend fun recordLastAlertTimestampMs(counterKey: String, timestampMs: Long) {
        context.monitorDataStore.edit { prefs ->
            prefs[longStatKey(counterKey, "last_alert_ms")] = timestampMs
        }
    }

    suspend fun recordCheckSuccess(
        counterKey: String,
        newCount: Long,
        previousCount: Long?,
        delta: Long,
        direction: ChangeDirection,
        rawText: String,
        source: String,
        timestampMs: Long,
        minAlertDelta: Long = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong(),
    ) {
        if (newCount <= 0L) return
        context.monitorDataStore.edit { prefs ->
            val isRed = counterKey == MonitorTarget.KEY_RED
            val totalKey = intStatKey(counterKey, "total_checks")
            val incKey = intStatKey(counterKey, "increase_alerts")
            val decKey = intStatKey(counterKey, "decrease_events")

            val prevTotal = prefs[totalKey] ?: if (isRed) (prefs[Keys.TOTAL_CHECKS] ?: 0) else 0
            val prevInc = prefs[incKey] ?: if (isRed) (prefs[Keys.INCREASE_ALERTS] ?: 0) else 0
            val prevDec = prefs[decKey] ?: if (isRed) (prefs[Keys.DECREASE_EVENTS] ?: 0) else 0
            val prevMin = readFlexLongStat(prefs, counterKey, "min_observed", Keys.MIN_OBSERVED)?.takeIf { it > 0L }
            val prevMax = readFlexLongStat(prefs, counterKey, "max_observed", Keys.MAX_OBSERVED)?.takeIf { it > 0L }

            prefs[longCountStatKey(counterKey, "last_known_count")] = newCount
            prefs.remove(intStatKey(counterKey, "last_known_count"))
            val validPrev = previousCount?.takeIf { it > 0L }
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
            if (direction == ChangeDirection.INCREASED &&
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
    }

    suspend fun recordCheckFailure(
        counterKey: String,
        errorMessage: String,
        timestampMs: Long,
    ) {
        context.monitorDataStore.edit { prefs ->
            val isRed = counterKey == MonitorTarget.KEY_RED
            val totalKey = intStatKey(counterKey, "total_checks")
            val prevTotal = prefs[totalKey] ?: if (isRed) (prefs[Keys.TOTAL_CHECKS] ?: 0) else 0
            prefs[longStatKey(counterKey, "last_check_ms")] = timestampMs
            prefs[stringStatKey(counterKey, "last_error")] = errorMessage
            prefs[totalKey] = prevTotal + 1
        }
    }

    suspend fun resetStats(preset: MonitorPreset) = resetStats(preset.name)

    suspend fun resetStats(counterKey: String) {
        context.monitorDataStore.edit { prefs ->
            clearCounterStats(prefs, counterKey)
        }
    }

    suspend fun restoreCounterStats(counterKey: String, stats: CounterStats) {
        context.monitorDataStore.edit { prefs ->
            writeCounterStats(prefs, counterKey, stats)
        }
    }

    suspend fun replaceCounterStats(counterKey: String, stats: CounterStats) {
        context.monitorDataStore.edit { prefs ->
            clearCounterStats(prefs, counterKey)
            writeCounterStats(prefs, counterKey, stats)
        }
    }

    private fun writeCounterStats(
        prefs: MutablePreferences,
        counterKey: String,
        stats: CounterStats,
    ) {
        stats.lastKnownCount?.takeIf { it > 0L }?.let { prefs[longCountStatKey(counterKey, "last_known_count")] = it }
        stats.previousCount?.takeIf { it > 0L }?.let { prefs[longCountStatKey(counterKey, "previous_count")] = it }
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
        stats.minObservedCount?.takeIf { it > 0L }?.let { prefs[longCountStatKey(counterKey, "min_observed")] = it }
        stats.maxObservedCount?.takeIf { it > 0L }?.let { prefs[longCountStatKey(counterKey, "max_observed")] = it }
    }

    private fun clearCounterStats(prefs: MutablePreferences, counterKey: String) {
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
            prefs.remove(Keys.LAST_KNOWN_COUNT)
            prefs.remove(Keys.PREVIOUS_COUNT)
            prefs.remove(Keys.LAST_DELTA)
            prefs.remove(Keys.LAST_DIRECTION)
            prefs.remove(Keys.LAST_RAW_TEXT)
            prefs.remove(Keys.LAST_SOURCE)
            prefs.remove(Keys.LAST_CHECK_MS)
            prefs.remove(Keys.LAST_ERROR)
            prefs.remove(Keys.TOTAL_CHECKS)
            prefs.remove(Keys.INCREASE_ALERTS)
            prefs.remove(Keys.DECREASE_EVENTS)
            prefs.remove(Keys.MIN_OBSERVED)
            prefs.remove(Keys.MAX_OBSERVED)
        }
    }

    private fun clearAllCounterStats(prefs: MutablePreferences) {
        val statSuffixes = listOf(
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
        prefs.asMap().keys.toList().forEach { key ->
            if (statSuffixes.any { suffix -> key.name.endsWith(suffix) }) {
                prefs.remove(key)
            }
        }
        clearCounterStats(prefs, MonitorTarget.KEY_RED)
        clearCounterStats(prefs, MonitorTarget.KEY_FLEX)
        clearCounterStats(prefs, MonitorTarget.KEY_LEGACY_CUSTOM)
    }

    private fun serializeQuietEvents(events: List<QuietAlertEvent>): String {
        val arr = JSONArray()
        events.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("counterKey", e.counterKey)
                    put("counterTitle", e.counterTitle)
                    put("previousCount", e.previousCount)
                    put("newCount", e.newCount)
                    put("delta", e.delta)
                    put("direction", e.direction.name)
                    put("timestampMs", e.timestampMs)
                }
            )
        }
        return arr.toString()
    }

    private fun parseQuietEvents(jsonStr: String): List<QuietAlertEvent> {
        if (jsonStr.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(jsonStr)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        QuietAlertEvent(
                            counterKey = o.optString("counterKey"),
                            counterTitle = o.optString("counterTitle"),
                            previousCount = o.optLong("previousCount"),
                            newCount = o.optLong("newCount"),
                            delta = o.optLong("delta"),
                            direction = runCatching {
                                ChangeDirection.valueOf(o.optString("direction"))
                            }.getOrDefault(ChangeDirection.INCREASED),
                            timestampMs = o.optLong("timestampMs"),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
