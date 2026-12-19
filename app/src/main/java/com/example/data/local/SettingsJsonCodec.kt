package com.example.data.local

import com.example.model.ChangeDirection
import com.example.model.CounterConfig
import com.example.model.FloatingOverlayConfig
import com.example.model.MonitorTarget
import com.example.model.QuietAlertEvent
import com.example.util.IntervalDurationHelper
import org.json.JSONArray
import org.json.JSONObject

internal object SettingsJsonCodec {

    @Suppress("UNUSED_PARAMETER")
    fun decodeFloatingOverlayConfig(raw: String): FloatingOverlayConfig =
        FloatingOverlayConfig.FIXED

    @Suppress("UNUSED_PARAMETER")
    fun encodeFloatingOverlayConfig(config: FloatingOverlayConfig): String {
        val fixed = FloatingOverlayConfig.FIXED
        return JSONObject().apply {
            put("pinnedCounterKey", fixed.pinnedCounterKey)
            put("showStatusDot", fixed.showStatusDot)
            put("showCounterName", fixed.showCounterName)
            put("showCountValue", fixed.showCountValue)
            put("showDeltaChip", fixed.showDeltaChip)
            put("showVipButton", fixed.showVipButton)
            put("showRefreshButton", fixed.showRefreshButton)
            put("showMonitorToggleButton", fixed.showMonitorToggleButton)
            put("showCloseButton", fixed.showCloseButton)
            put("primaryTapAction", fixed.primaryTapAction.name)
            put("longPressAction", fixed.longPressAction.name)
        }.toString()
    }

    fun decodeCounterConfigs(raw: String): Map<String, CounterConfig> {
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key != MonitorTarget.KEY_RED && key != MonitorTarget.KEY_FLEX) continue
                    val c = obj.optJSONObject(key) ?: continue
                    val intervalOverride = if (c.has("intervalSecondsOverride")) {
                        c.optInt("intervalSecondsOverride").takeIf {
                            it in IntervalDurationHelper.MIN_INTERVAL_SECONDS..IntervalDurationHelper.MAX_INTERVAL_SECONDS
                        }
                    } else null
                    val cooldown = c.optInt("alertCooldownSeconds", 0).coerceAtLeast(0)
                    val accent = if (c.has("accentColorArgb")) c.optLong("accentColorArgb") else null
                    put(
                        key,
                        CounterConfig(
                            intervalSecondsOverride = intervalOverride,
                            alertCooldownSeconds = cooldown,
                            accentColorArgb = accent,
                        ),
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun encodeCounterConfigs(configs: Map<String, CounterConfig>): String {
        val obj = JSONObject()
        configs.forEach { (key, cfg) ->
            if (key != MonitorTarget.KEY_RED && key != MonitorTarget.KEY_FLEX) return@forEach
            obj.put(
                key,
                JSONObject().apply {
                    if (cfg.intervalSecondsOverride != null) {
                        put("intervalSecondsOverride", cfg.intervalSecondsOverride)
                    }
                    put("alertCooldownSeconds", cfg.alertCooldownSeconds)
                    if (cfg.accentColorArgb != null) {
                        put("accentColorArgb", cfg.accentColorArgb)
                    }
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
