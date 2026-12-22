package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.MonitorChainAnalytics
import com.example.data.local.MonitorSnapshotEntity
import com.example.data.local.isZeroBaselineAnchor
import com.example.model.ChangeDirection
import com.example.model.CounterAccentPalette
import com.example.model.MonitorTarget
import com.example.ui.MonitorUiState
import com.example.ui.components.ChartTimeWindow
import com.example.ui.components.CustomChartFilter
import com.example.ui.components.CustomChartFilterUnit
import com.example.ui.components.DropHeatmapCard
import com.example.ui.components.SnapshotCleanupCard
import com.example.ui.components.TelemetrySparklineCard
import com.example.ui.screens.dashboard.AlertTonePromptButton
import com.example.ui.screens.dashboard.BackupFolderPermissionStrip
import com.example.ui.screens.dashboard.CadenceAndStopwatchStrip
import com.example.ui.screens.dashboard.CounterSwitcherBar
import com.example.ui.screens.dashboard.HeroCounterCard
import com.example.ui.screens.dashboard.TelemetryStatsGrid
import com.example.ui.screens.dashboard.UnifiedPermissionsStrip
import com.example.util.IntervalDurationHelper
import com.example.util.QuietHoursHelper
import kotlinx.coroutines.delay

@Composable
fun DashboardScreen(
    state: MonitorUiState,
    hasNotificationPermission: Boolean,
    isIgnoringBatteryOptimizations: Boolean,
    isBackgroundDataUnrestricted: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onRequestIgnoreBatteryOptimizations: () -> Unit,
    onRequestUnrestrictedData: () -> Unit,
    isBackgroundRestricted: Boolean = false,
    onRequestBackgroundActivity: () -> Unit = {},
    isUnusedAppRestrictionsDisabled: Boolean = true,
    isUnusedAppRestrictionsSupported: Boolean = false,
    onRequestDisableUnusedAppRestrictions: () -> Unit = {},
    hasOverlayPermission: Boolean = true,
    onRequestOverlayPermission: () -> Unit = {},
    isBackupFolderLinked: Boolean = true,
    onRequestBackupFolderAccess: () -> Unit = {},
    onPickAlertTone: () -> Unit = {},
    onStartMonitoring: () -> Unit,
    onStopMonitoring: () -> Unit,
    onCheckNow: () -> Unit,
    onSelectCounter: (String) -> Unit,
    onDeleteUnchangedSnapshots: (counterKey: String, label: String) -> Unit,
    onDeleteErrorSnapshots: (counterKey: String, label: String) -> Unit,
    onDeleteSmallIncreases: (counterKey: String, label: String) -> Unit,
    onDeleteAllCleanupSnapshots: ((counterKey: String, label: String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val prefs = state.prefs
    val runtime = state.runtime
    val activeProfile = remember(state.counters, prefs.activeCounterKey) {
        state.counters.firstOrNull { it.key == prefs.activeCounterKey }
    }
    val isActive = activeProfile?.isMonitoringEnabled ?: prefs.isMonitoringEnabled
    val isActiveCheckingNow = runtime.isCounterChecking(prefs.activeCounterKey) ||
        (runtime.checkingCounterKeys.isEmpty() && runtime.isCheckingNow)
    val activeNextCheckTimestampMs = runtime.nextCheckFor(prefs.activeCounterKey)
        ?: if (isActive) runtime.nextCheckTimestampMs else null

    val effectiveLastSuddenIncreaseTimestampMs =
        prefs.lastSuddenIncreaseTimestampMs ?: state.firstValidTimestampMs
    val needSecondTicker = isActive ||
        prefs.lastChangedTimestampMs != null ||
        effectiveLastSuddenIncreaseTimestampMs != null
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(
        needSecondTicker,
        activeNextCheckTimestampMs,
        prefs.lastChangedTimestampMs,
        effectiveLastSuddenIncreaseTimestampMs,
    ) {
        while (needSecondTicker) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val remainingSeconds = activeNextCheckTimestampMs?.let {
        ((it - nowMs) / 1000L).coerceAtLeast(0L)
    }

    val activeAccentColor = remember(activeProfile?.effectiveAccentColorArgb) {
        Color(activeProfile?.effectiveAccentColorArgb ?: CounterAccentPalette.CRIMSON_ARGB)
    }
    val activeIntervalSeconds = activeProfile?.effectiveIntervalSeconds(prefs.intervalSeconds)
        ?: prefs.intervalSeconds
    val monitoringIntervalLabel = remember(activeIntervalSeconds) {
        IntervalDurationHelper.formatEveryArabic(activeIntervalSeconds)
    }
    val minAlertDelta = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong()
    var selectedChartWindowName by rememberSaveable { mutableStateOf(ChartTimeWindow.ALL.name) }
    val selectedChartWindow = remember(selectedChartWindowName) {
        runCatching { ChartTimeWindow.valueOf(selectedChartWindowName) }
            .getOrDefault(ChartTimeWindow.ALL)
    }
    var customFilterUnitName by rememberSaveable { mutableStateOf(CustomChartFilterUnit.HOURS.name) }
    var customFilterValue by rememberSaveable { mutableIntStateOf(6) }
    val customChartFilter = remember(customFilterUnitName, customFilterValue) {
        val unit = runCatching { CustomChartFilterUnit.valueOf(customFilterUnitName) }
            .getOrDefault(CustomChartFilterUnit.HOURS)
        CustomChartFilter(unit = unit, value = customFilterValue).clamped()
    }
    var hideChartDots by rememberSaveable { mutableStateOf(true) }
    var showChartDayDividers by rememberSaveable { mutableStateOf(true) }

    val excludedSurgeTimestampsMs = remember(state.history) {
        MonitorChainAnalytics.findPostZeroReadingTimestamps(state.history)
    }
    val activeHeatmapSnapshots = remember(state.history, state.chartPoints, state.firstValidTimestampMs) {
        val firstChartValidId = state.chartPoints
            .asSequence()
            .filter { !it.isZeroBaselineAnchor() && (it.currentCount ?: 0L) >= MonitorTarget.MIN_VALID_COUNT }
            .minWithOrNull(compareBy<MonitorSnapshotEntity> { it.timestampMs }.thenBy { it.id })
            ?.id
        (state.history + state.chartPoints)
            .distinctBy { it.id }
            .filter { snap ->
                !snap.isZeroBaselineAnchor() &&
                    !(snap.id == firstChartValidId &&
                        snap.direction == ChangeDirection.INCREASED &&
                        snap.timestampMs == state.firstValidTimestampMs)
            }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val needsUnifiedPermissions = !isIgnoringBatteryOptimizations ||
            isBackgroundRestricted ||
            !isBackgroundDataUnrestricted ||
            (isUnusedAppRestrictionsSupported && !isUnusedAppRestrictionsDisabled) ||
            !hasNotificationPermission ||
            !hasOverlayPermission
        if (needsUnifiedPermissions) {
            item(key = "dashboard_unified_permissions", contentType = "permissions_strip") {
                UnifiedPermissionsStrip(
                    isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                    isBackgroundRestricted = isBackgroundRestricted,
                    isBackgroundDataUnrestricted = isBackgroundDataUnrestricted,
                    isUnusedAppRestrictionsDisabled = isUnusedAppRestrictionsDisabled,
                    isUnusedAppRestrictionsSupported = isUnusedAppRestrictionsSupported,
                    hasNotificationPermission = hasNotificationPermission,
                    hasOverlayPermission = hasOverlayPermission,
                    onRequestIgnoreBatteryOptimizations = onRequestIgnoreBatteryOptimizations,
                    onRequestBackgroundActivity = onRequestBackgroundActivity,
                    onRequestUnrestrictedData = onRequestUnrestrictedData,
                    onRequestDisableUnusedAppRestrictions = onRequestDisableUnusedAppRestrictions,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    onRequestOverlayPermission = onRequestOverlayPermission,
                )
            }
        }

        if (!isBackupFolderLinked) {
            item(key = "dashboard_backup_folder_permissions", contentType = "permissions_strip") {
                BackupFolderPermissionStrip(
                    onRequestBackupFolderAccess = onRequestBackupFolderAccess,
                )
            }
        }

        if (prefs.needsAlertToneSelection) {
            item(key = "dashboard_alert_tone_prompt", contentType = "prompt_button") {
                AlertTonePromptButton(
                    onPickAlertTone = onPickAlertTone,
                )
            }
        }

        if (state.counters.isNotEmpty()) {
            item(key = "dashboard_counter_switcher", contentType = "counter_switcher") {
                CounterSwitcherBar(
                    counters = state.counters,
                    activeCounterKey = prefs.activeCounterKey,
                    onSelectCounter = onSelectCounter,
                )
            }
        }

        item(key = "dashboard_hero_counter", contentType = "hero_card") {
            val inQuietNow = prefs.quietHoursEnabled && QuietHoursHelper.isWithinQuietHours(
                nowMs = nowMs,
                startMinutes = prefs.quietStartMinutes,
                endMinutes = prefs.quietEndMinutes,
            )
            HeroCounterCard(
                accentColor = activeAccentColor,
                totalCount = prefs.lastKnownCount,
                lastDelta = prefs.lastDelta,
                lastDirection = prefs.lastDirection,
                lastError = prefs.lastErrorMessage,
                isMonitoringActive = isActive,
                monitoringIntervalLabel = monitoringIntervalLabel,
                isCheckingNow = isActiveCheckingNow,
                isPausedNoInternet = runtime.isPausedNoInternet,
                remainingSeconds = remainingSeconds,
                isQuietMutedNow = inQuietNow,
                morningTimeLabel = if (prefs.quietHoursEnabled && prefs.morningSummaryEnabled) {
                    QuietHoursHelper.formatMinutes12h(prefs.quietEndMinutes)
                } else {
                    null
                },
                onStartMonitoring = onStartMonitoring,
                onStopMonitoring = onStopMonitoring,
                onCheckNow = onCheckNow,
            )
        }

        if (prefs.lastChangedTimestampMs != null || effectiveLastSuddenIncreaseTimestampMs != null) {
            item(key = "dashboard_cadence_stopwatch", contentType = "cadence_strip") {
                CadenceAndStopwatchStrip(
                    lastChangedTimestampMs = prefs.lastChangedTimestampMs,
                    lastSuddenIncreaseTimestampMs = effectiveLastSuddenIncreaseTimestampMs,
                    nowMs = nowMs,
                    accentColor = activeAccentColor,
                )
            }
        }

        item(key = "dashboard_telemetry_stats", contentType = "stats_grid") {
            TelemetryStatsGrid(
                decreasedSinceLastSuddenIncrease = state.decreasedSinceLastSuddenIncrease,
                lastCheckMs = state.lastCompletedCheckTimestampMs,
            )
        }

        item(key = "dashboard_telemetry_sparkline", contentType = "chart_card") {
            TelemetrySparklineCard(
                points = state.chartPoints,
                lastKnownCount = prefs.lastKnownCount,
                lastCheckTimestampMs = prefs.lastCheckTimestampMs,
                accentColor = activeAccentColor,
                minAlertDelta = minAlertDelta,
                selectedWindow = selectedChartWindow,
                onSelectWindow = { selectedChartWindowName = it.name },
                customFilter = customChartFilter,
                onUpdateCustomFilter = { updated ->
                    val clamped = updated.clamped()
                    customFilterUnitName = clamped.unit.name
                    customFilterValue = clamped.value
                },
                hideDots = hideChartDots,
                onToggleHideDots = { hideChartDots = it },
                showDayDividers = showChartDayDividers,
                onToggleShowDayDividers = { showChartDayDividers = it },
                excludedSurgeTimestampsMs = excludedSurgeTimestampsMs,
            )
        }

        item(key = "dashboard_snapshot_cleanup", contentType = "cleanup_card") {
            val activeKey = activeProfile?.key ?: prefs.activeCounterKey
            val activeTitle = activeProfile?.title ?: prefs.activeCounterName
            SnapshotCleanupCard(
                counterKey = activeKey,
                counterLabel = activeTitle,
                unchangedCount = state.unchangedCount,
                errorCount = state.errorCount,
                smallIncreasesCount = state.smallIncreasesCount,
                onDeleteUnchanged = onDeleteUnchangedSnapshots,
                onDeleteErrors = onDeleteErrorSnapshots,
                onDeleteSmallIncreases = onDeleteSmallIncreases,
                onDeleteAllCleanup = onDeleteAllCleanupSnapshots,
            )
        }

        item(key = "dashboard_golden_hours_heatmap", contentType = "heatmap_card") {
            DropHeatmapCard(snapshots = activeHeatmapSnapshots)
        }
    }
}
