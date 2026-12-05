package com.example.model

object MonitorTarget {
    const val RED_URL =
        "https://eshop.vodafone.com.eg/en/lines/red/numbers?channelId=REDPlanAR&c_id=DACS0335&c_medium=PPC&c_name=REDPlanAR&c_source=Search&c_term=REDPlanAR&c_type=Anonymous"

    const val RED_COUNTER_SELECTOR =
        "#red-panel > vf-lines-pool > div.lines-count-footer:nth-of-type(3) > div.lines-count-footer > span.lines-numbers"

    const val FLEX_URL =
        "https://eshop.vodafone.com.eg/en/lines/flex/numbers?channelId=REDPlanAR&c_id=DACS0335&c_medium=PPC&c_name=REDPlanAR&c_source=Search&c_term=REDPlanAR&c_type=Anonymous"

    const val DEFAULT_URL = RED_URL

    val AVAILABLE_INTERVALS_SECONDS = listOf(15, 30, 60, 180, 300, 900)
    val AVAILABLE_COOLDOWN_SECONDS = listOf(0, 30, 60, 180, 300, 900)
    const val INCREASE_ALERT_MIN_DELTA = 4 // strictly more than 3 (> 3)

    const val KEY_RED = "VODAFONE_RED"
    const val KEY_FLEX = "VODAFONE_FLEX"
    const val KEY_LEGACY_CUSTOM = "CUSTOM"
}

enum class MonitorPreset {
    VODAFONE_RED,
    VODAFONE_FLEX,
    CUSTOM,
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

enum class CounterCategory(val label: String) {
    TELECOM("اتصالات وأرقام"),
    POPULATION("ساعة سكانية"),
    FINANCE("أسعار وعملات"),
    COMMERCE("متاجر وتوافر"),
    CUSTOM("عداد عام"),
}

data class CounterAccentOption(
    val name: String,
    val argb: Long,
)

object CounterAccentPalette {
    const val CRIMSON_ARGB = 0xFFE60000L
    const val EMERALD_ARGB = 0xFF059669L
    const val ROYAL_BLUE_ARGB = 0xFF2563EBL
    const val AMBER_ARGB = 0xFFD97706L
    const val PURPLE_ARGB = 0xFF7C3AEDL
    const val TEAL_ARGB = 0xFF0D9488L

    val PRESETS = listOf(
        CounterAccentOption("أحمر", CRIMSON_ARGB),
        CounterAccentOption("زمردي", EMERALD_ARGB),
        CounterAccentOption("أزرق", ROYAL_BLUE_ARGB),
        CounterAccentOption("كهرماني", AMBER_ARGB),
        CounterAccentOption("بنفسجي", PURPLE_ARGB),
        CounterAccentOption("فيروزي", TEAL_ARGB),
    )
}

data class CounterConfig(
    val intervalSecondsOverride: Int? = null,
    val minAlertDelta: Long? = null,
    val alertCooldownSeconds: Int = 0,
    val accentColorArgb: Long? = null,
    val category: CounterCategory = CounterCategory.CUSTOM,
) {
    val isDefault: Boolean
        get() = intervalSecondsOverride == null &&
            minAlertDelta == null &&
            alertCooldownSeconds == 0 &&
            accentColorArgb == null &&
            category == CounterCategory.CUSTOM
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
    val lastAlertTimestampMs: Long? = null,
    val lastErrorMessage: String? = null,
    val totalChecksCount: Int = 0,
    val increaseAlertsCount: Int = 0,
    val decreaseEventsCount: Int = 0,
    val minObservedCount: Long? = null,
    val maxObservedCount: Long? = null,
)

data class SniperRule(
    val enabled: Boolean = false,
    val targetCount: Long? = null,
    val minJumpDelta: Long? = null,
    val bypassSilent: Boolean = true,
) {
    val hasCondition: Boolean
        get() = (targetCount != null && targetCount > 0L) || (minJumpDelta != null && minJumpDelta > 0L)
}

data class ActiveSniperAlarm(
    val counterKey: String,
    val counterTitle: String,
    val previousCount: Long?,
    val newCount: Long,
    val delta: Long,
    val reasonText: String,
    val targetUrl: String,
    val triggeredAtMs: Long = System.currentTimeMillis(),
)

data class CounterProfile(
    val key: String,
    val preset: MonitorPreset,
    val title: String,
    val shortTitle: String,
    val url: String,
    val cssSelector: String,
    val isBuiltIn: Boolean,
    val includeInParallel: Boolean,
    val sniperRule: SniperRule = SniperRule(),
    val config: CounterConfig = CounterConfig(),
    val stats: CounterStats = CounterStats(),
) {
    fun effectiveIntervalSeconds(globalIntervalSeconds: Int): Int =
        (config.intervalSecondsOverride ?: globalIntervalSeconds).coerceIn(
            com.example.util.IntervalDurationHelper.MIN_INTERVAL_SECONDS,
            com.example.util.IntervalDurationHelper.MAX_INTERVAL_SECONDS,
        )

    val effectiveMinAlertDelta: Long
        get() = (
            config.minAlertDelta ?: if (preset == MonitorPreset.CUSTOM) {
                1L
            } else {
                MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong()
            }
            ).coerceAtLeast(1L)

    val effectiveCooldownSeconds: Int
        get() = config.alertCooldownSeconds.coerceAtLeast(0)

    val effectiveCategory: CounterCategory
        get() = when (preset) {
            MonitorPreset.VODAFONE_RED, MonitorPreset.VODAFONE_FLEX -> CounterCategory.TELECOM
            MonitorPreset.CUSTOM -> config.category
        }

    val effectiveAccentColorArgb: Long
        get() = config.accentColorArgb ?: when (preset) {
            MonitorPreset.VODAFONE_RED -> CounterAccentPalette.CRIMSON_ARGB
            MonitorPreset.VODAFONE_FLEX -> CounterAccentPalette.PURPLE_ARGB
            MonitorPreset.CUSTOM -> when (config.category) {
                CounterCategory.POPULATION -> CounterAccentPalette.TEAL_ARGB
                CounterCategory.FINANCE -> CounterAccentPalette.AMBER_ARGB
                CounterCategory.COMMERCE -> CounterAccentPalette.ROYAL_BLUE_ARGB
                CounterCategory.TELECOM -> CounterAccentPalette.CRIMSON_ARGB
                CounterCategory.CUSTOM -> CounterAccentPalette.ROYAL_BLUE_ARGB
            }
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

data class CheckoutAutofillProfile(
    val id: String = "default",
    val profileLabel: String = "الملف الرئيسي",
    val fullName: String = "",
    val nationalId: String = "",
    val phoneNumber: String = "",
    val email: String = "",
    val notes: String = "",
) {
    val configuredFieldCount: Int
        get() = listOf(fullName, nationalId, phoneNumber, email, notes).count { it.isNotBlank() }

    val hasAnyField: Boolean
        get() = configuredFieldCount > 0
}

enum class FloatingTapAction(val arabicTitle: String) {
    OPEN_APP("فتح التطبيق"),
    CHECK_NOW("فحص فوري"),
    TOGGLE_MONITORING("تشغيل / إيقاف"),
    OPEN_VIP("فرز المميز"),
    OPEN_LIVE_PAGE("الصفحة الحية"),
    OPEN_TURBO_CHECKOUT("الحجز السريع"),
}

data class FloatingOverlayConfig(
    val pinnedCounterKey: String = "",
    val showStatusDot: Boolean = true,
    val showCounterName: Boolean = true,
    val showCountValue: Boolean = true,
    val showDeltaChip: Boolean = true,
    val showVipButton: Boolean = true,
    val showRefreshButton: Boolean = true,
    val showMonitorToggleButton: Boolean = false,
    val showTurboCheckoutButton: Boolean = false,
    val showCloseButton: Boolean = true,
    val primaryTapAction: FloatingTapAction = FloatingTapAction.OPEN_APP,
) {
    fun hasAnyContent(): Boolean =
        showStatusDot || showCounterName || showCountValue || showDeltaChip ||
            showVipButton || showRefreshButton || showMonitorToggleButton ||
            showTurboCheckoutButton || showCloseButton
}

data class MonitorPreferences(
    val monitorPreset: MonitorPreset = MonitorPreset.VODAFONE_RED,
    val activeCounterKey: String = MonitorTarget.KEY_RED,
    val activeCounterName: String = "أرقام فودافون ريد",
    val targetUrl: String = MonitorTarget.RED_URL,
    val intervalSeconds: Int = 60,
    val customCssSelector: String = "",
    val parallelMonitoringEnabled: Boolean = false,
    val parallelRedEnabled: Boolean = true,
    val parallelFlexEnabled: Boolean = true,
    val notifyOnIncrease: Boolean = true,
    val notifyOnDecrease: Boolean = false,
    val flashDropAlertEnabled: Boolean = true,
    val flashDropMinDelta: Long = 15L,
    val quietHoursEnabled: Boolean = false,
    val quietStartMinutes: Int = 23 * 60,
    val quietEndMinutes: Int = 8 * 60,
    val morningSummaryEnabled: Boolean = true,
    val floatingOverlayEnabled: Boolean = false,
    val floatingOverlayConfig: FloatingOverlayConfig = FloatingOverlayConfig(),
    val checkoutProfile: CheckoutAutofillProfile = CheckoutAutofillProfile(),
    val checkoutProfiles: List<CheckoutAutofillProfile> = listOf(CheckoutAutofillProfile()),
    val activeCheckoutProfileId: String = "default",
    val isCheckoutPatternEnabled: Boolean = false,
    val patternFailedAttempts: Int = 0,
    val patternLockoutUntilMs: Long = 0L,
    val autoLockCheckoutOnBackground: Boolean = true,
    val hasCompletedOnboarding: Boolean = true,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val alertToneUri: String = "",
    val alertToneTitle: String = "النغمة الافتراضية",
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val themePalette: AppThemePalette = AppThemePalette.GEMINI_SAPPHIRE,
    val autoVipSnapshotOnDropEnabled: Boolean = false,
    val alertsSnoozedUntilMs: Long = 0L,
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
    val lastErrorMessage: String? = null,
    val totalChecksCount: Int = 0,
    val increaseAlertsCount: Int = 0,
    val decreaseEventsCount: Int = 0,
    val minObservedCount: Long? = null,
    val maxObservedCount: Long? = null,
) {
    val effectiveTargetUrl: String
        get() = when (monitorPreset) {
            MonitorPreset.VODAFONE_RED -> MonitorTarget.RED_URL
            MonitorPreset.VODAFONE_FLEX -> MonitorTarget.FLEX_URL
            MonitorPreset.CUSTOM -> targetUrl.ifBlank { MonitorTarget.RED_URL }
        }

    val effectiveCssSelector: String
        get() = when (monitorPreset) {
            MonitorPreset.VODAFONE_RED -> MonitorTarget.RED_COUNTER_SELECTOR
            MonitorPreset.VODAFONE_FLEX -> ""
            MonitorPreset.CUSTOM -> customCssSelector
        }
}

data class LiveMonitorRuntimeState(
    val isServiceRunning: Boolean = false,
    val isCheckingNow: Boolean = false,
    val nextCheckTimestampMs: Long? = null,
    val isPausedNoInternet: Boolean = false,
)

sealed class FetchCounterResult {
    data class Success(val reading: CounterReading) : FetchCounterResult()
    data class Failure(val reason: String, val rawSnippet: String = "") : FetchCounterResult()
}
