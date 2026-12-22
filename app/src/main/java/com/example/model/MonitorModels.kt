package com.example.model

object MonitorTarget {
    const val RED_URL =
        "https://eshop.vodafone.com.eg/ar/lines/red/numbers?channelId=REDPlanAR&c_id=DACS0335&c_medium=PPC&c_name=REDPlanAR&c_source=Search&c_term=REDPlanAR&c_type=Anonymous"

    const val RED_COUNTER_SELECTOR =
        "#red-panel > vf-lines-pool > div.lines-count-footer:nth-of-type(3) > div.lines-count-footer > span.lines-numbers"

    const val FLEX_URL =
        "https://eshop.vodafone.com.eg/ar/lines/flex/numbers?channelId=REDPlanAR&c_id=DACS0335&c_medium=PPC&c_name=REDPlanAR&c_source=Search&c_term=REDPlanAR&c_type=Anonymous"

    val AVAILABLE_INTERVALS_SECONDS = listOf(60, 180, 300, 900, 3600, 21_600, 86_400)
    val RED_INTERVALS_SECONDS = listOf(60, 180, 300, 900, 3600)
    val FLEX_INTERVALS_SECONDS = listOf(3600, 21_600, 86_400)
    const val INCREASE_ALERT_MIN_DELTA = 10
    const val MIN_VALID_COUNT = 50L

    fun availableIntervalsFor(counterKey: String): List<Int> =
        if (counterKey == KEY_FLEX) FLEX_INTERVALS_SECONDS else RED_INTERVALS_SECONDS

    const val KEY_RED = "VODAFONE_RED"
    const val KEY_FLEX = "VODAFONE_FLEX"
}

enum class MonitorPreset {
    VODAFONE_RED,
    VODAFONE_FLEX,
}

enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    OLED,
}

enum class AppThemePalette(
    val arabicName: String,
    val description: String,
) {
    GEMINI_SAPPHIRE("الياقوت الأزرق", "أزرق وبنفسجي عصري"),
    ROYAL_GOLD("الذهبي الملكي", "فخامة الذهب والأسود العميق"),
    CARBON_DARK("كربون زمردي", "تباين حاد ولمسة زمردية"),
    CRYSTAL_DAY("كريستال ناصع", "نقاء أزرق فائق الوضوح"),
}

enum class ChangeDirection {
    BASELINE,
    INCREASED,
    DECREASED,
    UNCHANGED,
    ERROR,
}

object CounterAccentPalette {
    const val CRIMSON_ARGB = 0xFFE60000L
    const val PURPLE_ARGB = 0xFF7C3AEDL
}

data class CounterConfig(
    val intervalSecondsOverride: Int? = null,
    val alertCooldownSeconds: Int = 0,
    val accentColorArgb: Long? = null,
) {
    val isDefault: Boolean
        get() = intervalSecondsOverride == null

    val hasAnyCustomValue: Boolean
        get() = intervalSecondsOverride != null || alertCooldownSeconds != 0 || accentColorArgb != null
}

data class CounterReading(
    val totalCount: Long,
    val rawCounterText: String,
    val extractionSource: String,
    val cssSelector: String,
    val pageUrl: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

data class CounterStats(
    val lastKnownCount: Long? = null,
    val previousCount: Long? = null,
    val lastDelta: Long = 0L,
    val lastDirection: ChangeDirection = ChangeDirection.UNCHANGED,
    val lastRawText: String = "",
    val lastExtractionSource: String = "",
    val lastCheckTimestampMs: Long? = null,
    val lastChangedTimestampMs: Long? = null,
    val lastSuddenIncreaseTimestampMs: Long? = null,
    val lastAlertTimestampMs: Long? = null,
    val lastErrorMessage: String? = null,
    val totalChecksCount: Int = 0,
    val increaseAlertsCount: Int = 0,
    val decreaseEventsCount: Int = 0,
    val minObservedCount: Long? = null,
    val maxObservedCount: Long? = null,
) {
    fun hasAnyData(): Boolean =
        lastKnownCount != null ||
            previousCount != null ||
            lastDelta != 0L ||
            lastDirection != ChangeDirection.UNCHANGED ||
            lastRawText.isNotEmpty() ||
            lastExtractionSource.isNotEmpty() ||
            lastCheckTimestampMs != null ||
            lastChangedTimestampMs != null ||
            lastSuddenIncreaseTimestampMs != null ||
            lastAlertTimestampMs != null ||
            !lastErrorMessage.isNullOrBlank() ||
            totalChecksCount > 0 ||
            increaseAlertsCount > 0 ||
            decreaseEventsCount > 0 ||
            minObservedCount != null ||
            maxObservedCount != null
}

data class CounterProfile(
    val key: String,
    val preset: MonitorPreset,
    val title: String,
    val shortTitle: String,
    val url: String,
    val cssSelector: String,
    val config: CounterConfig = CounterConfig(),
    val stats: CounterStats = CounterStats(),
    val isMonitoringEnabled: Boolean = false,
) {
    fun effectiveIntervalSeconds(globalIntervalSeconds: Int): Int {
        val raw = (config.intervalSecondsOverride ?: globalIntervalSeconds).coerceIn(
            com.example.util.IntervalDurationHelper.MIN_INTERVAL_SECONDS,
            com.example.util.IntervalDurationHelper.MAX_INTERVAL_SECONDS,
        )
        return when (preset) {
            MonitorPreset.VODAFONE_FLEX -> raw.coerceAtLeast(3600)
            MonitorPreset.VODAFONE_RED -> raw.coerceAtMost(3600)
        }
    }

    val effectiveMinAlertDelta: Long
        get() = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong()

    val effectiveCooldownSeconds: Int
        get() = 0

    val effectiveAccentColorArgb: Long
        get() = when (preset) {
            MonitorPreset.VODAFONE_RED -> CounterAccentPalette.CRIMSON_ARGB
            MonitorPreset.VODAFONE_FLEX -> CounterAccentPalette.PURPLE_ARGB
        }
}

data class QuietAlertEvent(
    val counterKey: String,
    val counterTitle: String,
    val previousCount: Long,
    val newCount: Long,
    val delta: Long,
    val direction: ChangeDirection,
    val timestampMs: Long,
)

enum class FloatingTapAction(val arabicTitle: String) {
    OPEN_APP("فتح التطبيق"),
    CHECK_NOW("فحص فوري"),
    TOGGLE_MONITORING("تشغيل / إيقاف"),
    OPEN_VIP("فرز المميز"),
    OPEN_LIVE_PAGE("الصفحة الحية"),
}

data class FloatingOverlayConfig(
    val pinnedCounterKey: String = MonitorTarget.KEY_RED,
    val showStatusDot: Boolean = true,
    val showCounterName: Boolean = false,
    val showCountValue: Boolean = true,
    val showDeltaChip: Boolean = false,
    val showVipButton: Boolean = false,
    val showRefreshButton: Boolean = false,
    val showMonitorToggleButton: Boolean = false,
    val showCloseButton: Boolean = true,
    val primaryTapAction: FloatingTapAction = FloatingTapAction.CHECK_NOW,
    val longPressAction: FloatingTapAction = FloatingTapAction.OPEN_APP,
) {
    companion object {
        val FIXED = FloatingOverlayConfig()
    }
}

data class MonitorPreferences(
    val monitorPreset: MonitorPreset = MonitorPreset.VODAFONE_RED,
    val activeCounterKey: String = MonitorTarget.KEY_RED,
    val activeCounterName: String = "أرقام فودافون ريد",
    val intervalSeconds: Int = 60,
    val notifyOnIncrease: Boolean = true,
    val notifyOnDecrease: Boolean = false,
    val flashDropAlertEnabled: Boolean = true,
    val flashDropMinDelta: Long = 10L,
    val quietHoursEnabled: Boolean = false,
    val quietStartMinutes: Int = 23 * 60,
    val quietEndMinutes: Int = 8 * 60,
    val morningSummaryEnabled: Boolean = true,
    val floatingOverlayEnabled: Boolean = false,
    val floatingOverlayConfig: FloatingOverlayConfig = FloatingOverlayConfig(),
    val hasCompletedOnboarding: Boolean = true,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val alertToneUri: String = "",
    val alertToneTitle: String = "النغمة الافتراضية",
    val needsAlertToneSelection: Boolean = false,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val themePalette: AppThemePalette = AppThemePalette.CARBON_DARK,
    val autoVipSnapshotOnDropEnabled: Boolean = true,
    val showPersistentNotification: Boolean = true,
    val isMonitoringEnabled: Boolean = false,
    val lastKnownCount: Long? = null,
    val previousCount: Long? = null,
    val lastDelta: Long = 0L,
    val lastDirection: ChangeDirection = ChangeDirection.UNCHANGED,
    val lastRawText: String = "",
    val lastExtractionSource: String = "",
    val lastCheckTimestampMs: Long? = null,
    val lastChangedTimestampMs: Long? = null,
    val lastSuddenIncreaseTimestampMs: Long? = null,
    val lastErrorMessage: String? = null,
    val totalChecksCount: Int = 0,
    val increaseAlertsCount: Int = 0,
    val decreaseEventsCount: Int = 0,
    val minObservedCount: Long? = null,
    val maxObservedCount: Long? = null,
    val anyMonitoringEnabled: Boolean = false,
) {
    val effectiveTargetUrl: String
        get() = when (monitorPreset) {
            MonitorPreset.VODAFONE_RED -> MonitorTarget.RED_URL
            MonitorPreset.VODAFONE_FLEX -> MonitorTarget.FLEX_URL
        }

    val effectiveCssSelector: String
        get() = when (monitorPreset) {
            MonitorPreset.VODAFONE_RED -> MonitorTarget.RED_COUNTER_SELECTOR
            MonitorPreset.VODAFONE_FLEX -> ""
        }
}

data class LiveMonitorRuntimeState(
    val isServiceRunning: Boolean = false,
    val isCheckingNow: Boolean = false,
    val nextCheckTimestampMs: Long? = null,
    val isPausedNoInternet: Boolean = false,
    val runningCounterKeys: Set<String> = emptySet(),
    val checkingCounterKeys: Set<String> = emptySet(),
    val nextCheckTimestampByCounter: Map<String, Long> = emptyMap(),
) {
    fun isCounterChecking(counterKey: String): Boolean =
        counterKey in checkingCounterKeys

    fun nextCheckFor(counterKey: String): Long? =
        nextCheckTimestampByCounter[counterKey]
}

sealed class FetchCounterResult {
    data class Success(val reading: CounterReading) : FetchCounterResult()
    data class Failure(val reason: String, val rawSnippet: String = "") : FetchCounterResult()
}
