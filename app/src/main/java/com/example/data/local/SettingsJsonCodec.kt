package com.example.data.local

import com.example.model.ChangeDirection
import com.example.model.CounterCategory
import com.example.model.CounterConfig
import com.example.model.FloatingOverlayConfig
import com.example.model.FloatingTapAction
import com.example.model.QuietAlertEvent
import com.example.util.IntervalDurationHelper
import org.json.JSONArray
import org.json.JSONObject

internal object SettingsJsonCodec {

    fun decodeFloatingOverlayConfig(raw: String): FloatingOverlayConfig {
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

    fun encodeFloatingOverlayConfig(config: FloatingOverlayConfig): String =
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

    fun decodeCounterConfigs(raw: String): Map<String, CounterConfig> {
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

    fun encodeCounterConfigs(configs: Map<String, CounterConfig>): String {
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

    fun encodeQuietEvents(events: List<QuietAlertEvent>): String {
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

    fun decodeQuietEvents(jsonStr: String): List<QuietAlertEvent> {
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
