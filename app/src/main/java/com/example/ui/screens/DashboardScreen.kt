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
import com.example.model.CounterAccentPalette
import com.example.model.CounterCategory
import com.example.model.CounterConfig
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.ui.MonitorUiState
import com.example.ui.components.ChartTimeWindow
import com.example.ui.components.CustomChartFilter
import com.example.ui.components.CustomChartFilterUnit
import com.example.ui.components.CustomCounterEditDialog
import com.example.ui.components.DropHeatmapCard
import com.example.ui.components.SnapshotCleanupCard
import com.example.ui.components.TelemetrySparklineCard
import com.example.ui.screens.dashboard.CadenceAndStopwatchStrip
import com.example.ui.screens.dashboard.CounterSwitcherBar
import com.example.ui.screens.dashboard.HeroCounterCard
import com.example.ui.screens.dashboard.SystemPermissionsStrip
import com.example.ui.screens.dashboard.TelemetryStatsGrid
import com.example.ui.screens.settings.iconVector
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
    onStartMonitoring: () -> Unit,
    onStopMonitoring: () -> Unit,
    onCheckNow: () -> Unit,
    onSelectCounter: (String) -> Unit,
    onAddCustomCounter: (name: String, url: String, initialConfig: CounterConfig) -> Unit,
    onDeleteUnchangedSnapshots: (counterKey: String, label: String) -> Unit,
    onDeleteErrorSnapshots: (counterKey: String, label: String) -> Unit,
    onDeleteSmallIncreases: (counterKey: String, label: String) -> Unit,
    onOpenLivePickerTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val prefs = state.prefs
    val runtime = state.runtime
    val activeProfile = state.counters.firstOrNull { it.key == prefs.activeCounterKey }
    val isActive = activeProfile?.isMonitoringEnabled ?: prefs.isMonitoringEnabled
    val isActiveCheckingNow = runtime.isCounterChecking(prefs.activeCounterKey) ||
        (runtime.checkingCounterKeys.isEmpty() && runtime.isCheckingNow)
    val activeNextCheckTimestampMs = runtime.nextCheckFor(prefs.activeCounterKey)
        ?: if (isActive) runtime.nextCheckTimestampMs else null

    val needSecondTicker = isActive ||
        prefs.lastChangedTimestampMs != null ||
        prefs.lastSuddenIncreaseTimestampMs != null
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(
        needSecondTicker,
        activeNextCheckTimestampMs,
        prefs.lastChangedTimestampMs,
        prefs.lastSuddenIncreaseTimestampMs,
    ) {
        while (needSecondTicker) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val remainingSeconds = activeNextCheckTimestampMs?.let {
        ((it - nowMs) / 1000L).coerceAtLeast(0L)
    }

    val activeAccentColor = Color(
        activeProfile?.effectiveAccentColorArgb ?: CounterAccentPalette.CRIMSON_ARGB
    )
    val activeIntervalSeconds = activeProfile?.effectiveIntervalSeconds(prefs.intervalSeconds)
        ?: prefs.intervalSeconds
    val monitoringIntervalLabel = remember(activeIntervalSeconds) {
        IntervalDurationHelper.formatEveryArabic(activeIntervalSeconds)
    }
    val minAlertDelta = if (activeProfile?.preset == MonitorPreset.CUSTOM) {
        activeProfile.effectiveMinAlertDelta
    } else {
        MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong()
    }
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
    var hideChartDots by rememberSaveable { mutableStateOf(false) }
    var showAddCustomDialog by remember { mutableStateOf(false) }

    if (showAddCustomDialog) {
        CustomCounterEditDialog(
            isEditing = false,
            initialName = "",
            initialUrl = "",
            onDismiss = { showAddCustomDialog = false },
            onConfirm = { name, url, initialConfig ->
                showAddCustomDialog = false
                onAddCustomCounter(name, url, initialConfig)
            },
        )
    }

    val activeHeatmapSnapshots = remember(state.chartPoints, state.history) {
        if (state.chartPoints.isEmpty()) {
            state.history
        } else {
            (state.chartPoints + state.history).distinctBy { it.id }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (!hasNotificationPermission || !isIgnoringBatteryOptimizations || !isBackgroundDataUnrestricted) {
            item(key = "dashboard_system_permissions") {
                SystemPermissionsStrip(
                    hasNotificationPermission = hasNotificationPermission,
                    isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                    isBackgroundDataUnrestricted = isBackgroundDataUnrestricted,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    onRequestIgnoreBatteryOptimizations = onRequestIgnoreBatteryOptimizations,
                    onRequestUnrestrictedData = onRequestUnrestrictedData,
                )
            }
        }

        if (state.counters.isNotEmpty()) {
            item(key = "dashboard_counter_switcher") {
                CounterSwitcherBar(
                    counters = state.counters,
                    activeCounterKey = prefs.activeCounterKey,
                    onSelectCounter = onSelectCounter,
                    onAddCustomClick = { showAddCustomDialog = true },
                )
            }
        }

        item(key = "dashboard_hero_counter") {
            val inQuietNow = prefs.quietHoursEnabled && QuietHoursHelper.isWithinQuietHours(
                nowMs = nowMs,
                startMinutes = prefs.quietStartMinutes,
                endMinutes = prefs.quietEndMinutes,
            )
            HeroCounterCard(
                counterLabel = if (prefs.monitorPreset == MonitorPreset.CUSTOM) {
                    prefs.activeCounterName
                } else {
                    null
                },
                categoryIcon = (activeProfile?.effectiveCategory ?: CounterCategory.TELECOM).iconVector(),
                accentColor = activeAccentColor,
                totalCount = prefs.lastKnownCount,
                lastDelta = prefs.lastDelta,
                lastError = prefs.lastErrorMessage,
                isMonitoringActive = isActive,
                monitoringIntervalLabel = monitoringIntervalLabel,
                isCheckingNow = isActiveCheckingNow,
                isPausedNoInternet = runtime.isPausedNoInternet,
                remainingSeconds = remainingSeconds,
                isCustomMode = prefs.monitorPreset == MonitorPreset.CUSTOM,
                isQuietMutedNow = inQuietNow,
                morningTimeLabel = if (prefs.quietHoursEnabled && prefs.morningSummaryEnabled) {
                    QuietHoursHelper.formatMinutes12h(prefs.quietEndMinutes)
                } else {
                    null
                },
                onStartMonitoring = onStartMonitoring,
                onStopMonitoring = onStopMonitoring,
                onCheckNow = onCheckNow,
                onOpenLivePickerTab = onOpenLivePickerTab,
            )
        }

        if (prefs.lastChangedTimestampMs != null || prefs.lastSuddenIncreaseTimestampMs != null) {
            item(key = "dashboard_cadence_stopwatch") {
                CadenceAndStopwatchStrip(
                    lastChangedTimestampMs = prefs.lastChangedTimestampMs,
                    lastSuddenIncreaseTimestampMs = prefs.lastSuddenIncreaseTimestampMs,
                    nowMs = nowMs,
                    accentColor = activeAccentColor,
                )
            }
        }

        item(key = "dashboard_telemetry_stats") {
            TelemetryStatsGrid(
                decreasedSinceLastSuddenIncrease = state.decreasedSinceLastSuddenIncrease,
                lastCheckMs = prefs.lastCheckTimestampMs,
            )
        }

        item(key = "dashboard_telemetry_sparkline") {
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
            )
        }

        item(key = "dashboard_snapshot_cleanup") {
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
            )
        }

        item(key = "dashboard_golden_hours_heatmap") {
            DropHeatmapCard(snapshots = activeHeatmapSnapshots)
        }
    }
}
