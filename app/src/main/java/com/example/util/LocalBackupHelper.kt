package com.example.util

import com.example.model.AppThemeMode
import com.example.model.AppThemePalette
import com.example.model.ChangeDirection
import com.example.model.CounterConfig
import com.example.model.CounterStats
import com.example.model.FloatingOverlayConfig
import com.example.model.MonitorPreferences
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.model.QuietAlertEvent
import com.example.vip.ExtractionMode
import com.example.vip.VipArchivedRun
import com.example.vip.VipRunArchiveSerializer
import com.example.vip.VipVaultEntry
import com.example.vip.VipVaultSerializer
import org.json.JSONArray
import org.json.JSONObject

data class BackupSnapshot(
    val monitorPreset: MonitorPreset,
    val counterKey: String,
    val timestampMs: Long,
    val previousCount: Long?,
    val currentCount: Long?,
    val delta: Long,
    val direction: ChangeDirection,
    val rawCounterText: String,
    val extractionSource: String,
    val errorMessage: String? = null,
)

data class BackupVipSpecPreferences(
    val targetUrl: String = MonitorTarget.RED_URL,
    val extractionMode: ExtractionMode = ExtractionMode.BATCH28_UPWARD_SCROLL,
    val liteExtractionMode: Boolean = true,
)

data class BackupSummary(
    val snapshotsCount: Int,
    val statsCountersCount: Int,
    val vipVaultCount: Int,
    val vipArchivedRunsCount: Int,
    val reserveUsersCount: Int = 0,
    val hasReserveUsersPin: Boolean = false,
)

sealed class RawPreferenceValue {
    data class BoolVal(val value: Boolean) : RawPreferenceValue()
    data class IntVal(val value: Int) : RawPreferenceValue()
    data class LongVal(val value: Long) : RawPreferenceValue()
    data class FloatVal(val value: Float) : RawPreferenceValue()
    data class DoubleVal(val value: Double) : RawPreferenceValue()
    data class StringVal(val value: String) : RawPreferenceValue()
    data class StringSetVal(val value: Set<String>) : RawPreferenceValue()
}

enum class BackupImportMode {
    MERGE,
    REPLACE,
}

data class BackupImportSelection(
    val includeSettings: Boolean = true,
    val includeSnapshotsAndStats: Boolean = true,
    val includeVipData: Boolean = true,
    val includeReserveUsers: Boolean = true,
    val mode: BackupImportMode = BackupImportMode.REPLACE,
) {
    val hasAnySelected: Boolean
        get() = includeSettings || includeSnapshotsAndStats || includeVipData || includeReserveUsers
}

data class LocalBackupPayload(
    val activeCounterKey: String,
    val intervalSeconds: Int,
    val notifyOnIncrease: Boolean,
    val notifyOnDecrease: Boolean,
    val flashDropAlertEnabled: Boolean = true,
    val flashDropMinDelta: Long = 10L,
    val quietHoursEnabled: Boolean,
    val quietStartMinutes: Int,
    val quietEndMinutes: Int,
    val morningSummaryEnabled: Boolean,
    val soundEnabled: Boolean,
    val vibrationEnabled: Boolean,
    val showPersistentNotification: Boolean,
    val themeMode: AppThemeMode,
    val themePalette: AppThemePalette = AppThemePalette.CARBON_DARK,
    val autoVipSnapshotOnDropEnabled: Boolean = true,
    val floatingOverlayConfig: FloatingOverlayConfig = FloatingOverlayConfig(),
    val counterConfigs: Map<String, CounterConfig> = emptyMap(),
    val version: Int = LocalBackupHelper.BACKUP_VERSION,
    val exportedAtMs: Long = 0L,
    val monitorPreset: MonitorPreset = MonitorPreset.VODAFONE_RED,
    val isMonitoringEnabled: Boolean = false,
    val alertToneUri: String = "",
    val alertToneTitle: String = "النغمة الافتراضية",
    val hasCompletedOnboarding: Boolean = true,
    val floatingOverlayEnabled: Boolean = true,
    val quietPendingEvents: List<QuietAlertEvent> = emptyList(),
    val lastMorningSummaryDateKey: String = "",
    val counterStats: Map<String, CounterStats> = emptyMap(),
    val snapshots: List<BackupSnapshot> = emptyList(),
    val vipVaultEntries: List<VipVaultEntry>? = null,
    val vipArchivedRuns: List<VipArchivedRun>? = null,
    val vipSpecPreferences: BackupVipSpecPreferences? = null,
    val monitoredCounterKeys: Set<String> = emptySet(),
    val rawMonitorPreferences: Map<String, RawPreferenceValue> = emptyMap(),
    val alertToneData: BackupAlertToneData? = null,
    val reserveUsers: List<ReserveUserProfile>? = null,
    val reserveUsersPin: ReserveUsersPinBackup? = null,
) {
    val isFullBackup: Boolean
        get() = version >= 3

    fun summarize(): BackupSummary = BackupSummary(
        snapshotsCount = snapshots.size,
        statsCountersCount = counterStats.count { (_, s) -> s.hasAnyData() },
        vipVaultCount = vipVaultEntries?.size ?: 0,
        vipArchivedRunsCount = vipArchivedRuns?.size ?: 0,
        reserveUsersCount = reserveUsers?.size ?: 0,
        hasReserveUsersPin = reserveUsersPin != null,
    )
}

object LocalBackupHelper {

    const val BACKUP_VERSION = 6

    private fun isSupportedCounterKey(key: String): Boolean =
        key == MonitorTarget.KEY_RED || key == MonitorTarget.KEY_FLEX

    fun serialize(
        prefs: MonitorPreferences,
        counterConfigs: Map<String, CounterConfig> = emptyMap(),
        counterStats: Map<String, CounterStats> = emptyMap(),
        snapshots: List<BackupSnapshot> = emptyList(),
        quietPendingEvents: List<QuietAlertEvent> = emptyList(),
        lastMorningSummaryDateKey: String = "",
        vipVaultEntries: List<VipVaultEntry>? = null,
        vipArchivedRuns: List<VipArchivedRun>? = null,
        vipSpecPreferences: BackupVipSpecPreferences? = null,
        monitoredCounterKeys: Set<String> = emptySet(),
        rawMonitorPreferences: Map<String, RawPreferenceValue> = emptyMap(),
        appPackage: String = "",
        appVersionName: String = "",
        appVersionCode: Int = 0,
        alertToneData: BackupAlertToneData? = null,
        reserveUsers: List<ReserveUserProfile>? = null,
        reserveUsersPin: ReserveUsersPinBackup? = null,
    ): String {
        val safeActiveKey = if (prefs.activeCounterKey == MonitorTarget.KEY_FLEX) {
            MonitorTarget.KEY_FLEX
        } else {
            MonitorTarget.KEY_RED
        }
        val safePreset = if (safeActiveKey == MonitorTarget.KEY_FLEX) {
            MonitorPreset.VODAFONE_FLEX
        } else {
            MonitorPreset.VODAFONE_RED
        }
        val root = JSONObject().apply {
            put("version", BACKUP_VERSION)
            put("exportedAtMs", System.currentTimeMillis())
            put("monitorPreset", safePreset.name)
            put("activeCounterKey", safeActiveKey)
            put("intervalSeconds", prefs.intervalSeconds)
            put("isMonitoringEnabled", prefs.isMonitoringEnabled)
            put("monitoredCounterKeys", JSONArray().apply {
                monitoredCounterKeys.filter(::isSupportedCounterKey).forEach { put(it) }
            })
            put("notifyOnIncrease", true)
            put("notifyOnDecrease", false)
            put("flashDropAlertEnabled", prefs.flashDropAlertEnabled)
            put("flashDropMinDelta", MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong())
            put("quietHoursEnabled", prefs.quietHoursEnabled)
            put("quietStartMinutes", prefs.quietStartMinutes)
            put("quietEndMinutes", prefs.quietEndMinutes)
            put("morningSummaryEnabled", prefs.morningSummaryEnabled)
            put("lastMorningSummaryDateKey", lastMorningSummaryDateKey)
            put("soundEnabled", true)
            put("vibrationEnabled", prefs.vibrationEnabled)
            put("alertToneUri", prefs.alertToneUri)
            put("alertToneTitle", prefs.alertToneTitle)
            if (alertToneData != null && alertToneData.base64Data.isNotBlank()) {
                put(
                    "alertToneData",
                    JSONObject().apply {
                        put("fileName", alertToneData.fileName)
                        put("mimeType", alertToneData.mimeType)
                        put("base64Data", alertToneData.base64Data)
                    },
                )
            }
            put("showPersistentNotification", prefs.showPersistentNotification)
            put("hasCompletedOnboarding", prefs.hasCompletedOnboarding)
            put("themeMode", prefs.themeMode.name)
            put("themePalette", AppThemePalette.CARBON_DARK.name)
            put("autoVipSnapshotOnDropEnabled", prefs.autoVipSnapshotOnDropEnabled)
            put("floatingOverlayEnabled", prefs.floatingOverlayEnabled)
            put("floatingOverlayConfig", JSONObject().apply {
                val fc = FloatingOverlayConfig.FIXED
                put("pinnedCounterKey", fc.pinnedCounterKey)
                put("showStatusDot", fc.showStatusDot)
                put("showCounterName", fc.showCounterName)
                put("showCountValue", fc.showCountValue)
                put("showDeltaChip", fc.showDeltaChip)
                put("showVipButton", fc.showVipButton)
                put("showRefreshButton", fc.showRefreshButton)
                put("showMonitorToggleButton", fc.showMonitorToggleButton)
                put("showCloseButton", fc.showCloseButton)
                put("primaryTapAction", fc.primaryTapAction.name)
                put("longPressAction", fc.longPressAction.name)
            })

            val quietEventsArr = JSONArray()
            quietPendingEvents.filter { isSupportedCounterKey(it.counterKey) }.forEach { e ->
                quietEventsArr.put(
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
            put("quietPendingEvents", quietEventsArr)

            val configsObj = JSONObject()
            counterConfigs.forEach { (key, cfg) ->
                if (isSupportedCounterKey(key) && cfg.hasAnyCustomValue) {
                    configsObj.put(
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
            }
            put("counterConfigs", configsObj)

            val statsObj = JSONObject()
            counterStats.forEach { (key, s) ->
                if (!isSupportedCounterKey(key)) return@forEach
                if (s.hasAnyData()) {
                    statsObj.put(
                        key,
                        JSONObject().apply {
                            if (s.lastKnownCount != null) put("lastKnownCount", s.lastKnownCount)
                            if (s.previousCount != null) put("previousCount", s.previousCount)
                            put("lastDelta", s.lastDelta)
                            put("lastDirection", s.lastDirection.name)
                            put("lastRawText", s.lastRawText)
                            put("lastExtractionSource", s.lastExtractionSource)
                            if (s.lastCheckTimestampMs != null) put("lastCheckTimestampMs", s.lastCheckTimestampMs)
                            if (s.lastChangedTimestampMs != null) put("lastChangedTimestampMs", s.lastChangedTimestampMs)
                            if (s.lastSuddenIncreaseTimestampMs != null) put("lastSuddenIncreaseTimestampMs", s.lastSuddenIncreaseTimestampMs)
                            if (s.lastAlertTimestampMs != null) put("lastAlertTimestampMs", s.lastAlertTimestampMs)
                            if (s.lastErrorMessage != null) put("lastErrorMessage", s.lastErrorMessage)
                            put("totalChecksCount", s.totalChecksCount)
                            put("increaseAlertsCount", s.increaseAlertsCount)
                            put("decreaseEventsCount", s.decreaseEventsCount)
                            if (s.minObservedCount != null) put("minObservedCount", s.minObservedCount)
                            if (s.maxObservedCount != null) put("maxObservedCount", s.maxObservedCount)
                        },
                    )
                }
            }
            put("counterStats", statsObj)

            val snapshotsArr = JSONArray()
            snapshots.filter { isSupportedCounterKey(it.counterKey) }.forEach { snap ->
                snapshotsArr.put(
                    JSONObject().apply {
                        put("monitorPreset", snap.monitorPreset.name)
                        put("counterKey", snap.counterKey)
                        put("timestampMs", snap.timestampMs)
                        if (snap.previousCount != null) put("previousCount", snap.previousCount)
                        if (snap.currentCount != null) put("currentCount", snap.currentCount)
                        put("delta", snap.delta)
                        put("direction", snap.direction.name)
                        put("rawCounterText", snap.rawCounterText)
                        put("extractionSource", snap.extractionSource)
                        if (snap.errorMessage != null) put("errorMessage", snap.errorMessage)
                    }
                )
            }
            put("snapshots", snapshotsArr)

            if (vipVaultEntries != null) {
                put("vipVaultEntries", JSONArray(VipVaultSerializer.serialize(vipVaultEntries)))
            }
            if (vipArchivedRuns != null) {
                put("vipArchivedRuns", JSONArray(VipRunArchiveSerializer.encodeList(vipArchivedRuns, maxCount = null)))
            }
            if (vipSpecPreferences != null) {
                put(
                    "vipSpecPreferences",
                    JSONObject().apply {
                        val safeVipUrl = if (vipSpecPreferences.targetUrl == MonitorTarget.FLEX_URL) {
                            MonitorTarget.FLEX_URL
                        } else {
                            MonitorTarget.RED_URL
                        }
                        put("targetUrl", safeVipUrl)
                        put("extractionMode", vipSpecPreferences.extractionMode.name)
                        put("liteExtractionMode", vipSpecPreferences.liteExtractionMode)
                    },
                )
            }

            if (reserveUsers != null) {
                val usersArr = JSONArray()
                reserveUsers.forEach { user ->
                    val cleanId = user.nationalId.filter { it.isDigit() }
                    val cleanFirst = user.firstName.trim()
                    val cleanLast = user.lastName.trim()
                    if (cleanId.isNotEmpty() && (cleanFirst.isNotEmpty() || cleanLast.isNotEmpty())) {
                        usersArr.put(
                            JSONObject()
                                .put("id", user.id)
                                .put("nationalId", cleanId)
                                .put("firstName", cleanFirst)
                                .put("lastName", cleanLast)
                                .put("paymentProofOption", user.paymentProofOption.name),
                        )
                    }
                }
                put("reserveUsers", usersArr)
            }
            if (reserveUsersPin != null &&
                reserveUsersPin.saltBase64.isNotBlank() &&
                reserveUsersPin.hashBase64.isNotBlank()
            ) {
                put(
                    "reserveUsersPin",
                    JSONObject()
                        .put("saltBase64", reserveUsersPin.saltBase64)
                        .put("hashBase64", reserveUsersPin.hashBase64),
                )
            }

            if (rawMonitorPreferences.isNotEmpty()) {
                val rawPrefsObj = JSONObject()
                rawMonitorPreferences.toSortedMap().forEach { (k, v) ->
                    rawPrefsObj.put(k, encodeRawPreferenceValue(v))
                }
                put("rawMonitorPreferences", rawPrefsObj)
            }

            put(
                "exportManifest",
                JSONObject().apply {
                    put("backupVersion", BACKUP_VERSION)
                    if (appPackage.isNotBlank()) put("appPackage", appPackage)
                    if (appVersionName.isNotBlank()) put("appVersionName", appVersionName)
                    if (appVersionCode > 0) put("appVersionCode", appVersionCode)
                    put("includesAllMonitorSnapshots", true)
                    put("includesAllMonitorPreferences", true)
                    put("includesAllVipData", vipVaultEntries != null && vipArchivedRuns != null && vipSpecPreferences != null)
                    put("includesReserveUsers", reserveUsers != null)
                    put("hasReserveUsersPin", reserveUsersPin != null)
                    put("hasEmbeddedAlertTone", alertToneData != null && alertToneData.base64Data.isNotBlank())
                    put(
                        "counts",
                        JSONObject().apply {
                            put("snapshots", snapshotsArr.length())
                            put("counterStats", statsObj.length())
                            put("counterConfigs", configsObj.length())
                            put("quietPendingEvents", quietEventsArr.length())
                            put("monitoredCounterKeys", monitoredCounterKeys.count(::isSupportedCounterKey))
                            put("vipVaultEntries", vipVaultEntries?.size ?: 0)
                            put("vipArchivedRuns", vipArchivedRuns?.size ?: 0)
                            put("reserveUsers", reserveUsers?.size ?: 0)
                            put("rawMonitorPreferences", rawMonitorPreferences.size)
                        },
                    )
                },
            )
        }
        return root.toString(2)
    }

    fun parse(jsonText: String): LocalBackupPayload? {
        if (jsonText.isBlank()) return null
        return runCatching {
            val root = JSONObject(jsonText)
            val hasRecognizedStructure = root.has("version") ||
                root.has("activeCounterKey") ||
                root.has("intervalSeconds") ||
                root.has("snapshots") ||
                root.has("counterStats") ||
                root.has("reserveUsers")
            if (!hasRecognizedStructure) return null

            val version = root.optInt("version", 1).coerceAtLeast(1)

            val configsMap = mutableMapOf<String, CounterConfig>()
            val configsObj = root.optJSONObject("counterConfigs")
            if (configsObj != null) {
                val keys = configsObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (!isSupportedCounterKey(key)) continue
                    val c = configsObj.optJSONObject(key) ?: continue
                    val intervalOverride = if (c.has("intervalSecondsOverride") && !c.isNull("intervalSecondsOverride")) {
                        c.optInt("intervalSecondsOverride").takeIf {
                            it in IntervalDurationHelper.MIN_INTERVAL_SECONDS..IntervalDurationHelper.MAX_INTERVAL_SECONDS
                        }
                    } else null
                    val cooldown = c.optInt("alertCooldownSeconds", 0).coerceAtLeast(0)
                    val accent = if (c.has("accentColorArgb") && !c.isNull("accentColorArgb")) {
                        c.optLong("accentColorArgb")
                    } else null
                    configsMap[key] = CounterConfig(
                        intervalSecondsOverride = intervalOverride,
                        alertCooldownSeconds = cooldown,
                        accentColorArgb = accent,
                    )
                }
            }

            val statsMap = mutableMapOf<String, CounterStats>()
            val statsObj = root.optJSONObject("counterStats")
            if (statsObj != null) {
                val keys = statsObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (!isSupportedCounterKey(key)) continue
                    val s = statsObj.optJSONObject(key) ?: continue
                    statsMap[key] = CounterStats(
                        lastKnownCount = optNullableLong(s, "lastKnownCount")?.takeIf { it >= MonitorTarget.MIN_VALID_COUNT },
                        previousCount = optNullableLong(s, "previousCount")?.takeIf { it >= MonitorTarget.MIN_VALID_COUNT },
                        lastDelta = s.optLong("lastDelta", 0L),
                        lastDirection = runCatching {
                            ChangeDirection.valueOf(s.optString("lastDirection", ChangeDirection.UNCHANGED.name))
                        }.getOrDefault(ChangeDirection.UNCHANGED),
                        lastRawText = s.optString("lastRawText", ""),
                        lastExtractionSource = s.optString("lastExtractionSource", ""),
                        lastCheckTimestampMs = optNullableLong(s, "lastCheckTimestampMs"),
                        lastChangedTimestampMs = optNullableLong(s, "lastChangedTimestampMs"),
                        lastSuddenIncreaseTimestampMs = optNullableLong(s, "lastSuddenIncreaseTimestampMs"),
                        lastAlertTimestampMs = optNullableLong(s, "lastAlertTimestampMs"),
                        lastErrorMessage = if (s.has("lastErrorMessage") && !s.isNull("lastErrorMessage")) {
                            s.optString("lastErrorMessage").takeIf { it.isNotEmpty() }
                        } else null,
                        totalChecksCount = s.optInt("totalChecksCount", 0).coerceAtLeast(0),
                        increaseAlertsCount = s.optInt("increaseAlertsCount", 0).coerceAtLeast(0),
                        decreaseEventsCount = s.optInt("decreaseEventsCount", 0).coerceAtLeast(0),
                        minObservedCount = optNullableLong(s, "minObservedCount")?.takeIf { it >= MonitorTarget.MIN_VALID_COUNT },
                        maxObservedCount = optNullableLong(s, "maxObservedCount")?.takeIf { it >= MonitorTarget.MIN_VALID_COUNT },
                    )
                }
            }

            val snapshotsArr = root.optJSONArray("snapshots") ?: JSONArray()
            val snapshots = buildList {
                for (i in 0 until snapshotsArr.length()) {
                    val o = snapshotsArr.optJSONObject(i) ?: continue
                    val key = o.optString("counterKey").trim()
                    if (!isSupportedCounterKey(key)) continue
                    val preset = if (key == MonitorTarget.KEY_FLEX) {
                        MonitorPreset.VODAFONE_FLEX
                    } else {
                        MonitorPreset.VODAFONE_RED
                    }
                    val direction = runCatching {
                        ChangeDirection.valueOf(o.optString("direction", ChangeDirection.UNCHANGED.name))
                    }.getOrDefault(ChangeDirection.UNCHANGED)
                    val rawCurrentCount = optNullableLong(o, "currentCount")
                    val rawPrevCount = optNullableLong(o, "previousCount")?.takeIf { it >= MonitorTarget.MIN_VALID_COUNT }
                    val isInvalidLowCurrent = rawCurrentCount != null && rawCurrentCount < MonitorTarget.MIN_VALID_COUNT
                    val normalizedCurrent = rawCurrentCount?.takeIf { it >= MonitorTarget.MIN_VALID_COUNT }
                    val normalizedDirection = when {
                        isInvalidLowCurrent -> ChangeDirection.ERROR
                        rawPrevCount == null && normalizedCurrent != null && direction != ChangeDirection.ERROR -> ChangeDirection.BASELINE
                        else -> direction
                    }
                    val normalizedDelta = if (isInvalidLowCurrent || rawPrevCount == null) 0L else o.optLong("delta", 0L)
                    val rawErr = if (o.has("errorMessage") && !o.isNull("errorMessage")) {
                        o.optString("errorMessage").takeIf { it.isNotEmpty() }
                    } else null
                    add(
                        BackupSnapshot(
                            monitorPreset = preset,
                            counterKey = key,
                            timestampMs = o.optLong("timestampMs", 0L),
                            previousCount = rawPrevCount,
                            currentCount = normalizedCurrent,
                            delta = normalizedDelta,
                            direction = normalizedDirection,
                            rawCounterText = o.optString("rawCounterText", ""),
                            extractionSource = o.optString("extractionSource", ""),
                            errorMessage = if (isInvalidLowCurrent) {
                                rawErr ?: if (rawCurrentCount <= 0L) {
                                    "قراءة غير صالحة (0)"
                                } else {
                                    "قراءة غير صالحة ($rawCurrentCount) — أقل من ${MonitorTarget.MIN_VALID_COUNT}"
                                }
                            } else {
                                rawErr
                            },
                        )
                    )
                }
            }.sortedBy { it.timestampMs }

            val quietEventsArr = root.optJSONArray("quietPendingEvents")
            val quietPendingEvents = if (quietEventsArr != null) {
                buildList {
                    for (i in 0 until quietEventsArr.length()) {
                        val o = quietEventsArr.optJSONObject(i) ?: continue
                        val key = o.optString("counterKey").trim()
                        if (!isSupportedCounterKey(key)) continue
                        add(
                            QuietAlertEvent(
                                counterKey = key,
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
            } else {
                emptyList()
            }

            val vipVaultEntries = if (root.has("vipVaultEntries") && !root.isNull("vipVaultEntries")) {
                val arr = root.optJSONArray("vipVaultEntries")
                if (arr != null) VipVaultSerializer.parse(arr.toString()) else emptyList()
            } else null

            val vipArchivedRuns = if (root.has("vipArchivedRuns") && !root.isNull("vipArchivedRuns")) {
                val arr = root.optJSONArray("vipArchivedRuns")
                if (arr != null) VipRunArchiveSerializer.decodeList(arr.toString()) else emptyList()
            } else null

            val vipSpecPreferences = root.optJSONObject("vipSpecPreferences")?.let { sp ->
                val rawVipUrl = sp.optString("targetUrl", MonitorTarget.RED_URL)
                BackupVipSpecPreferences(
                    targetUrl = if (rawVipUrl == MonitorTarget.FLEX_URL) MonitorTarget.FLEX_URL else MonitorTarget.RED_URL,
                    extractionMode = runCatching {
                        ExtractionMode.valueOf(sp.optString("extractionMode", ExtractionMode.BATCH28_UPWARD_SCROLL.name))
                    }.getOrDefault(ExtractionMode.BATCH28_UPWARD_SCROLL),
                    liteExtractionMode = sp.optBoolean("liteExtractionMode", true),
                )
            }

            val reserveUsers = if (root.has("reserveUsers") && !root.isNull("reserveUsers")) {
                val arr = root.optJSONArray("reserveUsers")
                if (arr != null) {
                    buildList<ReserveUserProfile> {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val nationalId = obj.optString("nationalId").filter { it.isDigit() }
                            val firstName = obj.optString("firstName").trim()
                            val lastName = obj.optString("lastName").trim()
                            if (nationalId.isNotEmpty() && (firstName.isNotEmpty() || lastName.isNotEmpty())) {
                                add(
                                    ReserveUserProfile(
                                        id = obj.optString("id").ifBlank { java.util.UUID.randomUUID().toString() },
                                        nationalId = nationalId,
                                        firstName = firstName,
                                        lastName = lastName,
                                        paymentProofOption = PaymentProofOption.fromStored(
                                            obj.optString("paymentProofOption"),
                                        ),
                                    ),
                                )
                            }
                        }
                    }
                } else {
                    emptyList()
                }
            } else {
                null
            }

            val reserveUsersPin = root.optJSONObject("reserveUsersPin")?.let { obj ->
                val salt = obj.optString("saltBase64", "").trim()
                val hash = obj.optString("hashBase64", "").trim()
                if (salt.isNotEmpty() && hash.isNotEmpty()) {
                    ReserveUsersPinBackup(saltBase64 = salt, hashBase64 = hash)
                } else {
                    null
                }
            }

            val theme = runCatching {
                AppThemeMode.valueOf(root.optString("themeMode", AppThemeMode.SYSTEM.name))
            }.getOrDefault(AppThemeMode.SYSTEM)
            val palette = AppThemePalette.CARBON_DARK

            val rawActiveKey = root.optString("activeCounterKey", MonitorTarget.KEY_RED)
            val activeKey = if (rawActiveKey == MonitorTarget.KEY_FLEX ||
                root.optString("monitorPreset") == MonitorPreset.VODAFONE_FLEX.name
            ) {
                MonitorTarget.KEY_FLEX
            } else {
                MonitorTarget.KEY_RED
            }
            val resolvedPreset = if (activeKey == MonitorTarget.KEY_FLEX) {
                MonitorPreset.VODAFONE_FLEX
            } else {
                MonitorPreset.VODAFONE_RED
            }

            val floatingCfg = FloatingOverlayConfig.FIXED

            val monitoredArr = root.optJSONArray("monitoredCounterKeys")
            val monitoredCounterKeys = if (monitoredArr != null) {
                buildSet {
                    for (i in 0 until monitoredArr.length()) {
                        val k = monitoredArr.optString(i).trim()
                        if (isSupportedCounterKey(k)) add(k)
                    }
                }
            } else {
                emptySet()
            }

            val rawMonitorPrefsMap = mutableMapOf<String, RawPreferenceValue>()
            val rawPrefsObj = root.optJSONObject("rawMonitorPreferences")
            if (rawPrefsObj != null) {
                val keys = rawPrefsObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val entry = rawPrefsObj.optJSONObject(key) ?: continue
                    decodeRawPreferenceValue(entry)?.let { rawMonitorPrefsMap[key] = it }
                }
            }

            LocalBackupPayload(
                activeCounterKey = activeKey,
                intervalSeconds = root.optInt("intervalSeconds", 60).coerceIn(
                    IntervalDurationHelper.MIN_INTERVAL_SECONDS,
                    IntervalDurationHelper.MAX_INTERVAL_SECONDS,
                ),
                notifyOnIncrease = true,
                notifyOnDecrease = false,
                flashDropAlertEnabled = root.optBoolean("flashDropAlertEnabled", true),
                flashDropMinDelta = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong(),
                quietHoursEnabled = root.optBoolean("quietHoursEnabled", false),
                quietStartMinutes = root.optInt("quietStartMinutes", 23 * 60).coerceIn(0, 23 * 60 + 59),
                quietEndMinutes = root.optInt("quietEndMinutes", 8 * 60).coerceIn(0, 23 * 60 + 59),
                morningSummaryEnabled = root.optBoolean("morningSummaryEnabled", true),
                soundEnabled = true,
                vibrationEnabled = root.optBoolean("vibrationEnabled", true),
                showPersistentNotification = root.optBoolean("showPersistentNotification", true),
                themeMode = theme,
                themePalette = palette,
                autoVipSnapshotOnDropEnabled = root.optBoolean("autoVipSnapshotOnDropEnabled", true),
                floatingOverlayConfig = floatingCfg,
                counterConfigs = configsMap,
                version = version,
                exportedAtMs = root.optLong("exportedAtMs", 0L),
                monitorPreset = resolvedPreset,
                isMonitoringEnabled = root.optBoolean("isMonitoringEnabled", false),
                alertToneUri = root.optString("alertToneUri", ""),
                alertToneTitle = root.optString("alertToneTitle", "النغمة الافتراضية")
                    .ifBlank { "النغمة الافتراضية" },
                hasCompletedOnboarding = root.optBoolean("hasCompletedOnboarding", true),
                floatingOverlayEnabled = root.optBoolean("floatingOverlayEnabled", true),
                quietPendingEvents = quietPendingEvents,
                lastMorningSummaryDateKey = root.optString("lastMorningSummaryDateKey", ""),
                counterStats = statsMap,
                snapshots = snapshots,
                vipVaultEntries = vipVaultEntries,
                vipArchivedRuns = vipArchivedRuns,
                vipSpecPreferences = vipSpecPreferences,
                monitoredCounterKeys = monitoredCounterKeys,
                rawMonitorPreferences = rawMonitorPrefsMap,
                alertToneData = root.optJSONObject("alertToneData")?.let { obj ->
                    val b64 = obj.optString("base64Data", "")
                    if (b64.isBlank()) null
                    else BackupAlertToneData(
                        fileName = obj.optString("fileName", "alert_tone.mp3"),
                        mimeType = obj.optString("mimeType", "audio/mpeg"),
                        base64Data = b64,
                    )
                },
                reserveUsers = reserveUsers,
                reserveUsersPin = reserveUsersPin,
            )
        }.getOrNull()
    }

    private fun encodeRawPreferenceValue(value: RawPreferenceValue): JSONObject = JSONObject().apply {
        when (value) {
            is RawPreferenceValue.BoolVal -> {
                put("type", "boolean")
                put("value", value.value)
            }
            is RawPreferenceValue.IntVal -> {
                put("type", "int")
                put("value", value.value)
            }
            is RawPreferenceValue.LongVal -> {
                put("type", "long")
                put("value", value.value)
            }
            is RawPreferenceValue.FloatVal -> {
                put("type", "float")
                put("value", value.value.toDouble())
            }
            is RawPreferenceValue.DoubleVal -> {
                put("type", "double")
                put("value", value.value)
            }
            is RawPreferenceValue.StringVal -> {
                put("type", "string")
                put("value", value.value)
            }
            is RawPreferenceValue.StringSetVal -> {
                put("type", "stringSet")
                put("value", JSONArray().apply { value.value.forEach(::put) })
            }
        }
    }

    private fun decodeRawPreferenceValue(obj: JSONObject): RawPreferenceValue? {
        if (!obj.has("value") || obj.isNull("value")) return null
        return when (obj.optString("type")) {
            "boolean" -> RawPreferenceValue.BoolVal(obj.optBoolean("value"))
            "int" -> RawPreferenceValue.IntVal(obj.optInt("value"))
            "long" -> RawPreferenceValue.LongVal(obj.optLong("value"))
            "float" -> RawPreferenceValue.FloatVal(obj.optDouble("value").toFloat())
            "double" -> RawPreferenceValue.DoubleVal(obj.optDouble("value"))
            "string" -> RawPreferenceValue.StringVal(obj.optString("value"))
            "stringSet" -> {
                val arr = obj.optJSONArray("value") ?: return null
                RawPreferenceValue.StringSetVal(
                    buildSet {
                        for (i in 0 until arr.length()) add(arr.optString(i))
                    },
                )
            }
            else -> null
        }
    }

    private fun optNullableLong(obj: JSONObject, key: String): Long? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return obj.optLong(key)
    }
}
