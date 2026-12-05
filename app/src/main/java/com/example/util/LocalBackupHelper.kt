package com.example.util

import com.example.model.AppThemeMode
import com.example.model.AppThemePalette
import com.example.model.CounterCategory
import com.example.model.CounterConfig
import com.example.model.FloatingOverlayConfig
import com.example.model.FloatingTapAction
import com.example.model.MonitorPreferences
import com.example.model.MonitorTarget
import com.example.model.SniperRule
import org.json.JSONArray
import org.json.JSONObject

data class BackupCustomCounter(
    val counterKey: String,
    val name: String,
    val url: String,
    val cssSelector: String,
    val includeInParallel: Boolean,
)

data class LocalBackupPayload(
    val activeCounterKey: String,
    val intervalSeconds: Int,
    val parallelMonitoringEnabled: Boolean,
    val parallelRedEnabled: Boolean,
    val parallelFlexEnabled: Boolean,
    val notifyOnIncrease: Boolean,
    val notifyOnDecrease: Boolean,
    val flashDropAlertEnabled: Boolean = true,
    val flashDropMinDelta: Long = 15L,
    val quietHoursEnabled: Boolean,
    val quietStartMinutes: Int,
    val quietEndMinutes: Int,
    val morningSummaryEnabled: Boolean,
    val soundEnabled: Boolean,
    val vibrationEnabled: Boolean,
    val showPersistentNotification: Boolean,
    val autoLockCheckoutOnBackground: Boolean = true,
    val themeMode: AppThemeMode,
    val themePalette: AppThemePalette = AppThemePalette.GEMINI_SAPPHIRE,
    val autoVipSnapshotOnDropEnabled: Boolean = false,
    val floatingOverlayConfig: FloatingOverlayConfig = FloatingOverlayConfig(),
    val customCounters: List<BackupCustomCounter>,
    val sniperRules: Map<String, SniperRule>,
    val counterConfigs: Map<String, CounterConfig> = emptyMap(),
)

object LocalBackupHelper {

    private const val BACKUP_VERSION = 2

    fun serialize(
        prefs: MonitorPreferences,
        customCounters: List<BackupCustomCounter>,
        sniperRules: Map<String, SniperRule>,
        counterConfigs: Map<String, CounterConfig> = emptyMap(),
    ): String {
        val root = JSONObject().apply {
            put("version", BACKUP_VERSION)
            put("exportedAtMs", System.currentTimeMillis())
            put("activeCounterKey", prefs.activeCounterKey)
            put("intervalSeconds", prefs.intervalSeconds)
            put("parallelMonitoringEnabled", prefs.parallelMonitoringEnabled)
            put("parallelRedEnabled", prefs.parallelRedEnabled)
            put("parallelFlexEnabled", prefs.parallelFlexEnabled)
            put("notifyOnIncrease", prefs.notifyOnIncrease)
            put("notifyOnDecrease", prefs.notifyOnDecrease)
            put("flashDropAlertEnabled", prefs.flashDropAlertEnabled)
            put("flashDropMinDelta", prefs.flashDropMinDelta)
            put("quietHoursEnabled", prefs.quietHoursEnabled)
            put("quietStartMinutes", prefs.quietStartMinutes)
            put("quietEndMinutes", prefs.quietEndMinutes)
            put("morningSummaryEnabled", prefs.morningSummaryEnabled)
            put("soundEnabled", prefs.soundEnabled)
            put("vibrationEnabled", prefs.vibrationEnabled)
            put("showPersistentNotification", prefs.showPersistentNotification)
            put("autoLockCheckoutOnBackground", prefs.autoLockCheckoutOnBackground)
            put("themeMode", prefs.themeMode.name)
            put("themePalette", prefs.themePalette.name)
            put("autoVipSnapshotOnDropEnabled", prefs.autoVipSnapshotOnDropEnabled)
            put("floatingOverlayConfig", JSONObject().apply {
                val fc = prefs.floatingOverlayConfig
                put("pinnedCounterKey", fc.pinnedCounterKey)
                put("showStatusDot", fc.showStatusDot)
                put("showCounterName", fc.showCounterName)
                put("showCountValue", fc.showCountValue)
                put("showDeltaChip", fc.showDeltaChip)
                put("showVipButton", fc.showVipButton)
                put("showRefreshButton", fc.showRefreshButton)
                put("showMonitorToggleButton", fc.showMonitorToggleButton)
                put("showTurboCheckoutButton", fc.showTurboCheckoutButton)
                put("showCloseButton", fc.showCloseButton)
                put("primaryTapAction", fc.primaryTapAction.name)
            })

            val countersArray = JSONArray()
            customCounters.forEach { c ->
                countersArray.put(
                    JSONObject().apply {
                        put("counterKey", c.counterKey)
                        put("name", c.name)
                        put("url", c.url)
                        put("cssSelector", c.cssSelector)
                        put("includeInParallel", c.includeInParallel)
                    }
                )
            }
            put("customCounters", countersArray)

            val sniperObj = JSONObject()
            sniperRules.forEach { (key, rule) ->
                sniperObj.put(
                    key,
                    JSONObject().apply {
                        put("enabled", rule.enabled)
                        if (rule.targetCount != null) put("targetCount", rule.targetCount)
                        if (rule.minJumpDelta != null) put("minJumpDelta", rule.minJumpDelta)
                        put("bypassSilent", rule.bypassSilent)
                    },
                )
            }
            put("sniperRules", sniperObj)

            val configsObj = JSONObject()
            counterConfigs.forEach { (key, cfg) ->
                if (!cfg.isDefault) {
                    configsObj.put(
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
            }
            put("counterConfigs", configsObj)
        }
        return root.toString(2)
    }

    fun parse(jsonText: String): LocalBackupPayload? {
        if (jsonText.isBlank()) return null
        return runCatching {
            val root = JSONObject(jsonText)
            val countersArr = root.optJSONArray("customCounters") ?: JSONArray()
            val customCounters = buildList {
                for (i in 0 until countersArr.length()) {
                    val o = countersArr.optJSONObject(i) ?: continue
                    val key = o.optString("counterKey").trim()
                    val url = o.optString("url").trim()
                    if (key.isEmpty() || !url.startsWith("https://")) continue
                    add(
                        BackupCustomCounter(
                            counterKey = key,
                            name = o.optString("name").ifBlank { "عداد مخصص" },
                            url = url,
                            cssSelector = o.optString("cssSelector"),
                            includeInParallel = o.optBoolean("includeInParallel", true),
                        )
                    )
                }
            }

            val sniperMap = mutableMapOf<String, SniperRule>()
            val sniperObj = root.optJSONObject("sniperRules")
            if (sniperObj != null) {
                val keys = sniperObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val r = sniperObj.optJSONObject(key) ?: continue
                    val target = if (r.has("targetCount")) r.optLong("targetCount").takeIf { it > 0L } else null
                    val jump = if (r.has("minJumpDelta")) r.optLong("minJumpDelta").takeIf { it > 0L } else null
                    sniperMap[key] = SniperRule(
                        enabled = r.optBoolean("enabled", false),
                        targetCount = target,
                        minJumpDelta = jump,
                        bypassSilent = r.optBoolean("bypassSilent", true),
                    )
                }
            }

            val configsMap = mutableMapOf<String, CounterConfig>()
            val configsObj = root.optJSONObject("counterConfigs")
            if (configsObj != null) {
                val keys = configsObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val c = configsObj.optJSONObject(key) ?: continue
                    val intervalOverride = if (c.has("intervalSecondsOverride")) {
                        c.optInt("intervalSecondsOverride").takeIf {
                            it in IntervalDurationHelper.MIN_INTERVAL_SECONDS..IntervalDurationHelper.MAX_INTERVAL_SECONDS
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
                    configsMap[key] = CounterConfig(
                        intervalSecondsOverride = intervalOverride,
                        minAlertDelta = minDelta,
                        alertCooldownSeconds = cooldown,
                        accentColorArgb = accent,
                        category = category,
                    )
                }
            }

            val theme = runCatching {
                AppThemeMode.valueOf(root.optString("themeMode", AppThemeMode.SYSTEM.name))
            }.getOrDefault(AppThemeMode.SYSTEM)
            val palette = runCatching {
                AppThemePalette.valueOf(root.optString("themePalette", AppThemePalette.GEMINI_SAPPHIRE.name))
            }.getOrDefault(AppThemePalette.GEMINI_SAPPHIRE)

            val floatingCfg = root.optJSONObject("floatingOverlayConfig")?.let { f ->
                FloatingOverlayConfig(
                    pinnedCounterKey = f.optString("pinnedCounterKey", ""),
                    showStatusDot = f.optBoolean("showStatusDot", true),
                    showCounterName = f.optBoolean("showCounterName", true),
                    showCountValue = f.optBoolean("showCountValue", true),
                    showDeltaChip = f.optBoolean("showDeltaChip", true),
                    showVipButton = f.optBoolean("showVipButton", true),
                    showRefreshButton = f.optBoolean("showRefreshButton", true),
                    showMonitorToggleButton = f.optBoolean("showMonitorToggleButton", false),
                    showTurboCheckoutButton = f.optBoolean("showTurboCheckoutButton", false),
                    showCloseButton = f.optBoolean("showCloseButton", true),
                    primaryTapAction = runCatching {
                        FloatingTapAction.valueOf(f.optString("primaryTapAction", FloatingTapAction.OPEN_APP.name))
                    }.getOrDefault(FloatingTapAction.OPEN_APP),
                )
            } ?: FloatingOverlayConfig()

            LocalBackupPayload(
                activeCounterKey = root.optString("activeCounterKey", MonitorTarget.KEY_RED)
                    .ifBlank { MonitorTarget.KEY_RED },
                intervalSeconds = root.optInt("intervalSeconds", 60).coerceIn(
                    IntervalDurationHelper.MIN_INTERVAL_SECONDS,
                    IntervalDurationHelper.MAX_INTERVAL_SECONDS,
                ),
                parallelMonitoringEnabled = root.optBoolean("parallelMonitoringEnabled", false),
                parallelRedEnabled = root.optBoolean("parallelRedEnabled", true),
                parallelFlexEnabled = root.optBoolean("parallelFlexEnabled", true),
                notifyOnIncrease = root.optBoolean("notifyOnIncrease", true),
                notifyOnDecrease = root.optBoolean("notifyOnDecrease", false),
                flashDropAlertEnabled = root.optBoolean("flashDropAlertEnabled", true),
                flashDropMinDelta = root.optLong("flashDropMinDelta", 15L).coerceAtLeast(1L),
                quietHoursEnabled = root.optBoolean("quietHoursEnabled", false),
                quietStartMinutes = root.optInt("quietStartMinutes", 23 * 60).coerceIn(0, 23 * 60 + 59),
                quietEndMinutes = root.optInt("quietEndMinutes", 8 * 60).coerceIn(0, 23 * 60 + 59),
                morningSummaryEnabled = root.optBoolean("morningSummaryEnabled", true),
                soundEnabled = root.optBoolean("soundEnabled", true),
                vibrationEnabled = root.optBoolean("vibrationEnabled", true),
                showPersistentNotification = root.optBoolean("showPersistentNotification", true),
                autoLockCheckoutOnBackground = root.optBoolean("autoLockCheckoutOnBackground", true),
                themeMode = theme,
                themePalette = palette,
                autoVipSnapshotOnDropEnabled = root.optBoolean("autoVipSnapshotOnDropEnabled", false),
                floatingOverlayConfig = floatingCfg,
                customCounters = customCounters,
                sniperRules = sniperMap,
                counterConfigs = configsMap,
            )
        }.getOrNull()
    }
}
