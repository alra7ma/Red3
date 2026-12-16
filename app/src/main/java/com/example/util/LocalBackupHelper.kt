package com.example.util

import com.example.model.AppThemeMode
import com.example.model.AppThemePalette
import com.example.model.ChangeDirection
import com.example.model.CheckoutAutofillProfile
import com.example.model.CounterCategory
import com.example.model.CounterConfig
import com.example.model.CounterStats
import com.example.model.FloatingOverlayConfig
import com.example.model.FloatingTapAction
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

data class BackupCustomCounter(
    val counterKey: String,
    val name: String,
    val url: String,
    val cssSelector: String,
    val includeInParallel: Boolean,
    val createdAtMs: Long = System.currentTimeMillis(),
)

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
    val liteExtractionMode: Boolean = false,
)

data class BackupSummary(
    val customCountersCount: Int,
    val snapshotsCount: Int,
    val statsCountersCount: Int,
    val vipVaultCount: Int,
    val vipArchivedRunsCount: Int,
    val checkoutProfilesCount: Int,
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
    val counterConfigs: Map<String, CounterConfig> = emptyMap(),
    val version: Int = LocalBackupHelper.BACKUP_VERSION,
    val exportedAtMs: Long = 0L,
    val monitorPreset: MonitorPreset = MonitorPreset.VODAFONE_RED,
    val targetUrl: String = MonitorTarget.RED_URL,
    val customCssSelector: String = "",
    val isMonitoringEnabled: Boolean = false,
    val alertToneUri: String = "",
    val alertToneTitle: String = "النغمة الافتراضية",
    val alertsSnoozedUntilMs: Long = 0L,
    val hasCompletedOnboarding: Boolean = true,
    val floatingOverlayEnabled: Boolean = false,
    val quietPendingEvents: List<QuietAlertEvent> = emptyList(),
    val lastMorningSummaryDateKey: String = "",
    val counterStats: Map<String, CounterStats> = emptyMap(),
    val snapshots: List<BackupSnapshot> = emptyList(),
    val checkoutProfiles: List<CheckoutAutofillProfile>? = null,
    val activeCheckoutProfileId: String? = null,
    val checkoutPatternHash: String? = null,
    val vipVaultEntries: List<VipVaultEntry>? = null,
    val vipArchivedRuns: List<VipArchivedRun>? = null,
    val vipSpecPreferences: BackupVipSpecPreferences? = null,
) {
    val isFullBackup: Boolean
        get() = version >= 3

    fun summarize(): BackupSummary = BackupSummary(
        customCountersCount = customCounters.size,
        snapshotsCount = snapshots.size,
        statsCountersCount = counterStats.count { (_, s) ->
            s.lastKnownCount != null || s.totalChecksCount > 0 || s.lastCheckTimestampMs != null
        },
        vipVaultCount = vipVaultEntries?.size ?: 0,
        vipArchivedRunsCount = vipArchivedRuns?.size ?: 0,
        checkoutProfilesCount = checkoutProfiles?.count { it.hasAnyField } ?: 0,
    )
}

object LocalBackupHelper {

    const val BACKUP_VERSION = 3

    fun serialize(
        prefs: MonitorPreferences,
        customCounters: List<BackupCustomCounter>,
        counterConfigs: Map<String, CounterConfig> = emptyMap(),
        counterStats: Map<String, CounterStats> = emptyMap(),
        snapshots: List<BackupSnapshot> = emptyList(),
        quietPendingEvents: List<QuietAlertEvent> = emptyList(),
        lastMorningSummaryDateKey: String = "",
        checkoutProfiles: List<CheckoutAutofillProfile>? = null,
        activeCheckoutProfileId: String? = null,
        checkoutPatternHash: String? = null,
        vipVaultEntries: List<VipVaultEntry>? = null,
        vipArchivedRuns: List<VipArchivedRun>? = null,
        vipSpecPreferences: BackupVipSpecPreferences? = null,
    ): String {
        val root = JSONObject().apply {
            put("version", BACKUP_VERSION)
            put("exportedAtMs", System.currentTimeMillis())
            put("monitorPreset", prefs.monitorPreset.name)
            put("activeCounterKey", prefs.activeCounterKey)
            put("targetUrl", prefs.targetUrl)
            put("customCssSelector", prefs.customCssSelector)
            put("intervalSeconds", prefs.intervalSeconds)
            put("parallelMonitoringEnabled", prefs.parallelMonitoringEnabled)
            put("parallelRedEnabled", prefs.parallelRedEnabled)
            put("parallelFlexEnabled", prefs.parallelFlexEnabled)
            put("isMonitoringEnabled", prefs.isMonitoringEnabled)
            put("notifyOnIncrease", prefs.notifyOnIncrease)
            put("notifyOnDecrease", prefs.notifyOnDecrease)
            put("flashDropAlertEnabled", prefs.flashDropAlertEnabled)
            put("flashDropMinDelta", prefs.flashDropMinDelta)
            put("quietHoursEnabled", prefs.quietHoursEnabled)
            put("quietStartMinutes", prefs.quietStartMinutes)
            put("quietEndMinutes", prefs.quietEndMinutes)
            put("morningSummaryEnabled", prefs.morningSummaryEnabled)
            put("lastMorningSummaryDateKey", lastMorningSummaryDateKey)
            put("soundEnabled", prefs.soundEnabled)
            put("vibrationEnabled", prefs.vibrationEnabled)
            put("alertToneUri", prefs.alertToneUri)
            put("alertToneTitle", prefs.alertToneTitle)
            put("alertsSnoozedUntilMs", prefs.alertsSnoozedUntilMs)
            put("showPersistentNotification", prefs.showPersistentNotification)
            put("autoLockCheckoutOnBackground", prefs.autoLockCheckoutOnBackground)
            put("hasCompletedOnboarding", prefs.hasCompletedOnboarding)
            put("themeMode", prefs.themeMode.name)
            put("themePalette", prefs.themePalette.name)
            put("autoVipSnapshotOnDropEnabled", prefs.autoVipSnapshotOnDropEnabled)
            put("floatingOverlayEnabled", prefs.floatingOverlayEnabled)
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

            val quietEventsArr = JSONArray()
            quietPendingEvents.forEach { e ->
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

            val countersArray = JSONArray()
            customCounters.forEach { c ->
                countersArray.put(
                    JSONObject().apply {
                        put("counterKey", c.counterKey)
                        put("name", c.name)
                        put("url", c.url)
                        put("cssSelector", c.cssSelector)
                        put("includeInParallel", c.includeInParallel)
                        put("createdAtMs", c.createdAtMs)
                    }
                )
            }
            put("customCounters", countersArray)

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

            val statsObj = JSONObject()
            counterStats.forEach { (key, s) ->
                val hasAnyData = s.lastKnownCount != null ||
                    s.previousCount != null ||
                    s.lastCheckTimestampMs != null ||
                    s.totalChecksCount > 0 ||
                    !s.lastErrorMessage.isNullOrBlank()
                if (hasAnyData) {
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
            snapshots.forEach { snap ->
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

            if (checkoutProfiles != null) {
                val profilesArr = JSONArray()
                checkoutProfiles.forEach { p ->
                    profilesArr.put(
                        JSONObject().apply {
                            put("id", p.id)
                            put("profileLabel", p.profileLabel)
                            put("fullName", p.fullName)
                            put("nationalId", p.nationalId)
                            put("phoneNumber", p.phoneNumber)
                            put("email", p.email)
                            put("notes", p.notes)
                        }
                    )
                }
                put("checkoutProfiles", profilesArr)
            }
            if (activeCheckoutProfileId != null) {
                put("activeCheckoutProfileId", activeCheckoutProfileId)
            }
            if (checkoutPatternHash != null) {
                put("checkoutPatternHash", checkoutPatternHash)
            }
            if (vipVaultEntries != null) {
                put("vipVaultEntries", JSONArray(VipVaultSerializer.serialize(vipVaultEntries)))
            }
            if (vipArchivedRuns != null) {
                put("vipArchivedRuns", JSONArray(VipRunArchiveSerializer.encodeList(vipArchivedRuns)))
            }
            if (vipSpecPreferences != null) {
                put(
                    "vipSpecPreferences",
                    JSONObject().apply {
                        put("targetUrl", vipSpecPreferences.targetUrl)
                        put("extractionMode", vipSpecPreferences.extractionMode.name)
                        put("liteExtractionMode", vipSpecPreferences.liteExtractionMode)
                    },
                )
            }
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
                root.has("customCounters") ||
                root.has("snapshots") ||
                root.has("counterStats")
            if (!hasRecognizedStructure) return null

            val version = root.optInt("version", 1).coerceAtLeast(1)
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
                            createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis()),
                        )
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
                    val intervalOverride = if (c.has("intervalSecondsOverride") && !c.isNull("intervalSecondsOverride")) {
                        c.optInt("intervalSecondsOverride").takeIf {
                            it in IntervalDurationHelper.MIN_INTERVAL_SECONDS..IntervalDurationHelper.MAX_INTERVAL_SECONDS
                        }
                    } else null
                    val minDelta = if (c.has("minAlertDelta") && !c.isNull("minAlertDelta")) {
                        c.optLong("minAlertDelta").takeIf { it >= 1L }
                    } else null
                    val cooldown = c.optInt("alertCooldownSeconds", 0).coerceAtLeast(0)
                    val accent = if (c.has("accentColorArgb") && !c.isNull("accentColorArgb")) {
                        c.optLong("accentColorArgb")
                    } else null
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

            val statsMap = mutableMapOf<String, CounterStats>()
            val statsObj = root.optJSONObject("counterStats")
            if (statsObj != null) {
                val keys = statsObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key.isBlank()) continue
                    val s = statsObj.optJSONObject(key) ?: continue
                    statsMap[key] = CounterStats(
                        lastKnownCount = optNullableLong(s, "lastKnownCount")?.takeIf { it > 0L },
                        previousCount = optNullableLong(s, "previousCount")?.takeIf { it > 0L },
                        lastDelta = s.optLong("lastDelta", 0L),
                        lastDirection = runCatching {
                            ChangeDirection.valueOf(s.optString("lastDirection", ChangeDirection.UNCHANGED.name))
                        }.getOrDefault(ChangeDirection.UNCHANGED),
                        lastRawText = s.optString("lastRawText", ""),
                        lastExtractionSource = s.optString("lastExtractionSource", ""),
                        lastCheckTimestampMs = optNullableLong(s, "lastCheckTimestampMs"),
                        lastChangedTimestampMs = optNullableLong(s, "lastChangedTimestampMs"),
                        lastAlertTimestampMs = optNullableLong(s, "lastAlertTimestampMs"),
                        lastErrorMessage = if (s.has("lastErrorMessage") && !s.isNull("lastErrorMessage")) {
                            s.optString("lastErrorMessage").takeIf { it.isNotEmpty() }
                        } else null,
                        totalChecksCount = s.optInt("totalChecksCount", 0).coerceAtLeast(0),
                        increaseAlertsCount = s.optInt("increaseAlertsCount", 0).coerceAtLeast(0),
                        decreaseEventsCount = s.optInt("decreaseEventsCount", 0).coerceAtLeast(0),
                        minObservedCount = optNullableLong(s, "minObservedCount")?.takeIf { it > 0L },
                        maxObservedCount = optNullableLong(s, "maxObservedCount")?.takeIf { it > 0L },
                    )
                }
            }

            val snapshotsArr = root.optJSONArray("snapshots") ?: JSONArray()
            val snapshots = buildList {
                for (i in 0 until snapshotsArr.length()) {
                    val o = snapshotsArr.optJSONObject(i) ?: continue
                    val key = o.optString("counterKey").trim()
                    if (key.isEmpty()) continue
                    val preset = runCatching {
                        MonitorPreset.valueOf(o.optString("monitorPreset", MonitorPreset.VODAFONE_RED.name))
                    }.getOrDefault(
                        when (key) {
                            MonitorTarget.KEY_RED -> MonitorPreset.VODAFONE_RED
                            MonitorTarget.KEY_FLEX -> MonitorPreset.VODAFONE_FLEX
                            else -> MonitorPreset.CUSTOM
                        }
                    )
                    val direction = runCatching {
                        ChangeDirection.valueOf(o.optString("direction", ChangeDirection.UNCHANGED.name))
                    }.getOrDefault(ChangeDirection.UNCHANGED)
                    val rawCurrentCount = optNullableLong(o, "currentCount")
                    val rawPrevCount = optNullableLong(o, "previousCount")?.takeIf { it > 0L }
                    val isInvalidZeroCurrent = rawCurrentCount != null && rawCurrentCount <= 0L
                    val normalizedCurrent = rawCurrentCount?.takeIf { it > 0L }
                    val normalizedDirection = when {
                        isInvalidZeroCurrent -> ChangeDirection.ERROR
                        rawPrevCount == null && normalizedCurrent != null && direction != ChangeDirection.ERROR -> ChangeDirection.BASELINE
                        else -> direction
                    }
                    val normalizedDelta = if (isInvalidZeroCurrent || rawPrevCount == null) 0L else o.optLong("delta", 0L)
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
                            errorMessage = if (isInvalidZeroCurrent) {
                                rawErr ?: "قراءة غير صالحة (0)"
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
                        if (key.isEmpty()) continue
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

            val checkoutProfiles = if (root.has("checkoutProfiles") && !root.isNull("checkoutProfiles")) {
                val arr = root.optJSONArray("checkoutProfiles") ?: JSONArray()
                buildList<CheckoutAutofillProfile> {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id").trim().ifEmpty { "profile_$i" }
                        val label = obj.optString("profileLabel").trim().ifEmpty { "ملف ${i + 1}" }
                        add(
                            CheckoutAutofillProfile(
                                id = id,
                                profileLabel = label,
                                fullName = obj.optString("fullName"),
                                nationalId = obj.optString("nationalId"),
                                phoneNumber = obj.optString("phoneNumber"),
                                email = obj.optString("email"),
                                notes = obj.optString("notes"),
                            )
                        )
                    }
                }
            } else null

            val activeCheckoutProfileId = if (root.has("activeCheckoutProfileId") && !root.isNull("activeCheckoutProfileId")) {
                root.optString("activeCheckoutProfileId").takeIf { it.isNotBlank() }
            } else null

            val checkoutPatternHash = if (root.has("checkoutPatternHash") && !root.isNull("checkoutPatternHash")) {
                root.optString("checkoutPatternHash")
            } else null

            val vipVaultEntries = if (root.has("vipVaultEntries") && !root.isNull("vipVaultEntries")) {
                val arr = root.optJSONArray("vipVaultEntries")
                if (arr != null) VipVaultSerializer.parse(arr.toString()) else emptyList()
            } else null

            val vipArchivedRuns = if (root.has("vipArchivedRuns") && !root.isNull("vipArchivedRuns")) {
                val arr = root.optJSONArray("vipArchivedRuns")
                if (arr != null) VipRunArchiveSerializer.decodeList(arr.toString()) else emptyList()
            } else null

            val vipSpecPreferences = root.optJSONObject("vipSpecPreferences")?.let { sp ->
                BackupVipSpecPreferences(
                    targetUrl = sp.optString("targetUrl", MonitorTarget.RED_URL)
                        .ifBlank { MonitorTarget.RED_URL },
                    extractionMode = runCatching {
                        ExtractionMode.valueOf(sp.optString("extractionMode", ExtractionMode.BATCH28_UPWARD_SCROLL.name))
                    }.getOrDefault(ExtractionMode.BATCH28_UPWARD_SCROLL),
                    liteExtractionMode = sp.optBoolean("liteExtractionMode", false),
                )
            }

            val theme = runCatching {
                AppThemeMode.valueOf(root.optString("themeMode", AppThemeMode.SYSTEM.name))
            }.getOrDefault(AppThemeMode.SYSTEM)
            val palette = runCatching {
                AppThemePalette.valueOf(root.optString("themePalette", AppThemePalette.GEMINI_SAPPHIRE.name))
            }.getOrDefault(AppThemePalette.GEMINI_SAPPHIRE)

            val activeKey = root.optString("activeCounterKey", MonitorTarget.KEY_RED)
                .ifBlank { MonitorTarget.KEY_RED }
            val resolvedPreset = runCatching {
                MonitorPreset.valueOf(root.optString("monitorPreset"))
            }.getOrElse {
                when (activeKey) {
                    MonitorTarget.KEY_RED -> MonitorPreset.VODAFONE_RED
                    MonitorTarget.KEY_FLEX -> MonitorPreset.VODAFONE_FLEX
                    else -> MonitorPreset.CUSTOM
                }
            }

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
                activeCounterKey = activeKey,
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
                counterConfigs = configsMap,
                version = version,
                exportedAtMs = root.optLong("exportedAtMs", 0L),
                monitorPreset = resolvedPreset,
                targetUrl = root.optString("targetUrl", MonitorTarget.RED_URL)
                    .ifBlank { MonitorTarget.RED_URL },
                customCssSelector = root.optString("customCssSelector", ""),
                isMonitoringEnabled = root.optBoolean("isMonitoringEnabled", false),
                alertToneUri = root.optString("alertToneUri", ""),
                alertToneTitle = root.optString("alertToneTitle", "النغمة الافتراضية")
                    .ifBlank { "النغمة الافتراضية" },
                alertsSnoozedUntilMs = root.optLong("alertsSnoozedUntilMs", 0L).coerceAtLeast(0L),
                hasCompletedOnboarding = root.optBoolean("hasCompletedOnboarding", true),
                floatingOverlayEnabled = root.optBoolean("floatingOverlayEnabled", false),
                quietPendingEvents = quietPendingEvents,
                lastMorningSummaryDateKey = root.optString("lastMorningSummaryDateKey", ""),
                counterStats = statsMap,
                snapshots = snapshots,
                checkoutProfiles = checkoutProfiles,
                activeCheckoutProfileId = activeCheckoutProfileId,
                checkoutPatternHash = checkoutPatternHash,
                vipVaultEntries = vipVaultEntries,
                vipArchivedRuns = vipArchivedRuns,
                vipSpecPreferences = vipSpecPreferences,
            )
        }.getOrNull()
    }

    private fun optNullableLong(obj: JSONObject, key: String): Long? {
        if (!obj.has(key) || obj.isNull(key)) return null
        return obj.optLong(key)
    }
}
