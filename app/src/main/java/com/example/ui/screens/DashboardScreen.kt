package com.example.ui.screens

import com.example.ui.icons.AppIcons
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.MonitorSnapshotEntity
import com.example.model.ChangeDirection
import com.example.model.CounterAccentPalette
import com.example.model.CounterCategory
import com.example.model.CounterProfile
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.ui.MonitorUiState
import com.example.ui.components.SnapshotRowCard
import com.example.ui.components.TelemetrySparklineCard
import com.example.ui.screens.settings.iconVector
import com.example.ui.theme.GeminiCosmicDark
import com.example.ui.theme.GeminiSapphire
import com.example.ui.theme.GeminiViolet
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald
import com.example.util.CountFormatter
import com.example.util.DropCadenceAnalyzer
import com.example.util.DropCadenceReport
import com.example.util.QuietHoursHelper
import com.example.util.TimeFormatter
import kotlinx.coroutines.delay

@Composable
fun DashboardScreen(
    state: MonitorUiState,
    hasNotificationPermission: Boolean,
    isIgnoringBatteryOptimizations: Boolean,
    isBackgroundDataUnrestricted: Boolean,
    hasOverlayPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onRequestIgnoreBatteryOptimizations: () -> Unit,
    onRequestUnrestrictedData: () -> Unit,
    onStartMonitoring: () -> Unit,
    onStopMonitoring: () -> Unit,
    onCheckNow: () -> Unit,
    onSelectCounter: (String) -> Unit,
    onDeleteCustomCounter: (String) -> Unit,
    onConfigureSniper: (CounterProfile) -> Unit,
    onToggleFloatingOverlay: (Boolean) -> Unit,
    onOpenVipNumbers: (MonitorPreset) -> Unit,
    onOpenTurboCheckout: () -> Unit,
    onOpenSettingsTab: () -> Unit,
    onOpenLivePickerTab: () -> Unit,
    onOpenHistoryTab: () -> Unit,
    onDeleteSnapshot: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val prefs = state.prefs
    val runtime = state.runtime
    val isActive = runtime.isServiceRunning || prefs.isMonitoringEnabled
    var pendingDeleteSnapshot by remember { mutableStateOf<MonitorSnapshotEntity?>(null) }

    val needSecondTicker = isActive ||
        prefs.lastChangedTimestampMs != null ||
        state.cadenceReport?.hasPrediction == true
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(needSecondTicker, runtime.nextCheckTimestampMs, prefs.lastChangedTimestampMs) {
        while (needSecondTicker) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val remainingSeconds = runtime.nextCheckTimestampMs?.let {
        ((it - nowMs) / 1000L).coerceAtLeast(0L)
    }

    val activeProfile = state.counters.firstOrNull { it.key == prefs.activeCounterKey }
    val activeAccentColor = Color(
        activeProfile?.effectiveAccentColorArgb ?: CounterAccentPalette.CRIMSON_ARGB
    )
    val minAlertDelta = activeProfile?.effectiveMinAlertDelta
        ?: MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong()
    val ratePerMinute = remember(state.chartPoints) {
        computeRatePerMinute(state.chartPoints)
    }

    pendingDeleteSnapshot?.let { target ->
        val summaryLabel = if (target.direction == ChangeDirection.ERROR) {
            target.errorMessage ?: "خطأ قراءة"
        } else {
            target.currentCount?.let { CountFormatter.formatCount(it) } ?: "—"
        }
        val timeLabel = TimeFormatter.formatDateTime12h(target.timestampMs)
        AlertDialog(
            onDismissRequest = { pendingDeleteSnapshot = null },
            title = { Text(stringResource(R.string.snapshot_delete_confirm_title)) },
            text = { Text(stringResource(R.string.snapshot_delete_confirm_body, summaryLabel, timeLabel)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteSnapshot = null
                        onDeleteSnapshot(target.id)
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("dashboard_confirm_delete_snapshot_button"),
                ) {
                    Text(stringResource(R.string.btn_delete_forever))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSnapshot = null }) {
                    Text("إلغاء")
                }
            },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (!hasNotificationPermission || !isIgnoringBatteryOptimizations || !isBackgroundDataUnrestricted) {
            item {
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
            item {
                CounterSwitcherBar(
                    counters = state.counters,
                    activeCounterKey = prefs.activeCounterKey,
                    onSelectCounter = onSelectCounter,
                    onDeleteCustomCounter = onDeleteCustomCounter,
                    onAddCustomClick = onOpenSettingsTab,
                )
            }
        }

        item {
            val parallelCount = if (prefs.parallelMonitoringEnabled) {
                state.counters.count { it.includeInParallel }.coerceAtLeast(1)
            } else {
                0
            }
            val inQuietNow = prefs.quietHoursEnabled && QuietHoursHelper.isWithinQuietHours(
                nowMs = nowMs,
                startMinutes = prefs.quietStartMinutes,
                endMinutes = prefs.quietEndMinutes,
            )
            val sniperSummary = activeProfile?.sniperRule?.takeIf { it.enabled && it.hasCondition }?.let { rule ->
                buildList {
                    rule.targetCount?.let { add("≥${CountFormatter.formatCount(it)}") }
                    rule.minJumpDelta?.let { add("+${CountFormatter.formatCount(it)}") }
                }.joinToString(" / ")
            }
            val isFloatingActive = prefs.floatingOverlayEnabled && hasOverlayPermission
            HeroCounterCard(
                counterLabel = if (prefs.monitorPreset == MonitorPreset.CUSTOM) {
                    prefs.activeCounterName
                } else {
                    stringResource(R.string.total_numbers_label)
                },
                categoryIcon = (activeProfile?.effectiveCategory ?: CounterCategory.TELECOM).iconVector(),
                accentColor = activeAccentColor,
                totalCount = prefs.lastKnownCount,
                lastDelta = prefs.lastDelta,
                ratePerMinute = ratePerMinute,
                minAlertDelta = minAlertDelta,
                lastError = prefs.lastErrorMessage,
                isMonitoringActive = isActive,
                isCheckingNow = runtime.isCheckingNow,
                isPausedNoInternet = runtime.isPausedNoInternet,
                remainingSeconds = remainingSeconds,
                isCustomMode = prefs.monitorPreset == MonitorPreset.CUSTOM,
                parallelCount = parallelCount,
                isQuietMutedNow = inQuietNow,
                morningTimeLabel = if (prefs.quietHoursEnabled && prefs.morningSummaryEnabled) {
                    QuietHoursHelper.formatMinutes12h(prefs.quietEndMinutes)
                } else {
                    null
                },
                sniperSummary = sniperSummary,
                isFloatingActive = isFloatingActive,
                onConfigureSniper = { activeProfile?.let(onConfigureSniper) },
                onToggleFloatingOverlay = { onToggleFloatingOverlay(!isFloatingActive) },
                onStartMonitoring = onStartMonitoring,
                onStopMonitoring = onStopMonitoring,
                onCheckNow = onCheckNow,
                onOpenLivePickerTab = onOpenLivePickerTab,
                onOpenVipNumbers = { onOpenVipNumbers(prefs.monitorPreset) },
                onOpenTurboCheckout = onOpenTurboCheckout,
                onOpenBrowser = {
                    val uri = runCatching { Uri.parse(prefs.effectiveTargetUrl) }.getOrNull()
                    if (uri?.scheme?.equals("https", ignoreCase = true) != true) {
                        Toast.makeText(context, "رابط الموقع غير صالح", Toast.LENGTH_SHORT).show()
                    } else {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                        }.onFailure {
                            Toast.makeText(context, "لا يوجد متصفح متاح لفتح الرابط", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
            )
        }

        if (prefs.lastChangedTimestampMs != null ||
            state.cadenceReport?.hasPrediction == true ||
            state.cadenceReport?.topRecurringMinutes?.isNotEmpty() == true
        ) {
            item {
                CadenceAndStopwatchStrip(
                    lastChangedTimestampMs = prefs.lastChangedTimestampMs,
                    cadenceReport = state.cadenceReport,
                    nowMs = nowMs,
                    accentColor = activeAccentColor,
                )
            }
        }

        item {
            TelemetryStatsGrid(
                totalChecks = prefs.totalChecksCount,
                lastCheckMs = prefs.lastCheckTimestampMs,
                minCount = prefs.minObservedCount,
                maxCount = prefs.maxObservedCount,
            )
        }

        item {
            TelemetrySparklineCard(
                points = state.chartPoints,
                lastKnownCount = prefs.lastKnownCount,
                lastCheckTimestampMs = prefs.lastCheckTimestampMs,
                accentColor = activeAccentColor,
                minAlertDelta = minAlertDelta,
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.recent_changes_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (state.history.isNotEmpty()) {
                    TextButton(
                        onClick = onOpenHistoryTab,
                        modifier = Modifier.testTag("view_all_history_button"),
                    ) {
                        Text(text = stringResource(R.string.view_all_history))
                    }
                }
            }
        }

        if (state.history.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = stringResource(R.string.empty_history_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.empty_history_tip),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(state.history.take(3), key = { it.id }) { snapshot ->
                SnapshotRowCard(
                    snapshot = snapshot,
                    minAlertDelta = minAlertDelta,
                    onDeleteClick = { pendingDeleteSnapshot = snapshot },
                )
            }
        }
    }
}

private fun computeRatePerMinute(points: List<MonitorSnapshotEntity>): Double? {
    val valid = points.filter { it.currentCount != null }.sortedBy { it.timestampMs }
    if (valid.size < 2) return null
    val recent = valid.takeLast(8)
    val first = recent.first()
    val last = recent.last()
    val elapsedMs = last.timestampMs - first.timestampMs
    if (elapsedMs < 5_000L) return null
    val diff = (last.currentCount ?: return null) - (first.currentCount ?: return null)
    val minutes = elapsedMs.toDouble() / 60_000.0
    return if (minutes > 0.0) diff.toDouble() / minutes else null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SystemPermissionsStrip(
    hasNotificationPermission: Boolean,
    isIgnoringBatteryOptimizations: Boolean,
    isBackgroundDataUnrestricted: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onRequestIgnoreBatteryOptimizations: () -> Unit,
    onRequestUnrestrictedData: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "صلاحيات مطلوبة للتشغيل السريع",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!hasNotificationPermission) {
                    Button(
                        onClick = onRequestNotificationPermission,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("grant_notifications_button"),
                    ) {
                        Icon(
                            imageVector = AppIcons.Filled.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "الإشعارات", style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (!isIgnoringBatteryOptimizations) {
                    FilledTonalButton(
                        onClick = onRequestIgnoreBatteryOptimizations,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("grant_battery_unrestricted_button"),
                    ) {
                        Icon(
                            imageVector = AppIcons.Filled.BatteryChargingFull,
                            contentDescription = null,
                            tint = SignalEmerald,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "البطارية", style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (!isBackgroundDataUnrestricted) {
                    FilledTonalButton(
                        onClick = onRequestUnrestrictedData,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("grant_data_unrestricted_button"),
                    ) {
                        Icon(
                            imageVector = AppIcons.Filled.DataSaverOff,
                            contentDescription = null,
                            tint = SignalAmber,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "البيانات", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun CounterSwitcherBar(
    counters: List<CounterProfile>,
    activeCounterKey: String,
    onSelectCounter: (String) -> Unit,
    onDeleteCustomCounter: (String) -> Unit,
    onAddCustomClick: () -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(counters, key = { it.key }) { counter ->
            val selected = counter.key == activeCounterKey
            val chipAccent = Color(counter.effectiveAccentColorArgb)
            val countText = counter.stats.lastKnownCount?.let {
                " • ${CountFormatter.formatCount(it)}"
            }.orEmpty()
            FilterChip(
                selected = selected,
                onClick = { onSelectCounter(counter.key) },
                leadingIcon = {
                    Icon(
                        imageVector = counter.effectiveCategory.iconVector(),
                        contentDescription = null,
                        tint = if (selected) chipAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                },
                trailingIcon = if (!counter.isBuiltIn) {
                    {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable { onDeleteCustomCounter(counter.key) }
                                .testTag("dashboard_delete_custom_chip_${counter.key}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "حذف ${counter.shortTitle}",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                } else null,
                label = {
                    Text(
                        text = "${counter.shortTitle}$countText",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = chipAccent.copy(alpha = 0.16f),
                    selectedLabelColor = chipAccent,
                ),
                modifier = Modifier
                    .animateItem()
                    .testTag("dashboard_counter_chip_${counter.key}"),
            )
        }
        item {
            FilterChip(
                selected = false,
                onClick = onAddCustomClick,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = { Text(stringResource(R.string.dashboard_add_counter)) },
                modifier = Modifier.testTag("dashboard_add_custom_chip"),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroCounterCard(
    counterLabel: String,
    categoryIcon: ImageVector,
    accentColor: Color,
    totalCount: Long?,
    lastDelta: Long,
    ratePerMinute: Double?,
    minAlertDelta: Long,
    lastError: String?,
    isMonitoringActive: Boolean,
    isCheckingNow: Boolean,
    isPausedNoInternet: Boolean,
    remainingSeconds: Long?,
    isCustomMode: Boolean,
    parallelCount: Int,
    isQuietMutedNow: Boolean,
    morningTimeLabel: String?,
    sniperSummary: String?,
    isFloatingActive: Boolean,
    onConfigureSniper: () -> Unit,
    onToggleFloatingOverlay: () -> Unit,
    onStartMonitoring: () -> Unit,
    onStopMonitoring: () -> Unit,
    onCheckNow: () -> Unit,
    onOpenLivePickerTab: () -> Unit,
    onOpenVipNumbers: () -> Unit,
    onOpenTurboCheckout: () -> Unit,
    onOpenBrowser: () -> Unit,
) {
    val pulseTransition = rememberInfiniteTransition(label = "radarPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulseScale",
    )
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.7f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulseAlpha",
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = GeminiCosmicDark),
        border = BorderStroke(
            width = 1.dp,
            brush = if (isMonitoringActive) {
                Brush.linearGradient(
                    colors = listOf(
                        SignalEmerald.copy(alpha = 0.7f),
                        GeminiSapphire.copy(alpha = 0.6f),
                    )
                )
            } else {
                Brush.linearGradient(
                    colors = listOf(
                        GeminiSapphire.copy(alpha = 0.42f),
                        GeminiViolet.copy(alpha = 0.36f),
                    )
                )
            },
        ),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.24f),
                            GeminiSapphire.copy(alpha = 0.16f),
                            Color(0xF00A0D16),
                        ),
                    ),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.22f),
                            Color.Transparent,
                        ),
                        center = Offset(w * 0.85f, h * 0.18f),
                        radius = w * 0.55f,
                    ),
                    center = Offset(w * 0.85f, h * 0.18f),
                    radius = w * 0.55f,
                )
                val primaryWave = Path().apply {
                    moveTo(0f, h * 0.64f)
                    cubicTo(
                        w * 0.28f, h * 0.42f,
                        w * 0.62f, h * 0.80f,
                        w, h * 0.46f,
                    )
                }
                val secondaryWave = Path().apply {
                    moveTo(0f, h * 0.76f)
                    cubicTo(
                        w * 0.34f, h * 0.90f,
                        w * 0.66f, h * 0.50f,
                        w, h * 0.68f,
                    )
                }
                drawPath(
                    path = primaryWave,
                    color = accentColor.copy(alpha = 0.22f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                )
                drawPath(
                    path = secondaryWave,
                    color = GeminiSapphire.copy(alpha = 0.18f),
                    style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
            ) {
                // Header status + next countdown
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = when {
                            isPausedNoInternet -> SignalAmber.copy(alpha = 0.22f)
                            isMonitoringActive -> SignalEmerald.copy(alpha = 0.16f)
                            else -> Color.White.copy(alpha = 0.10f)
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isMonitoringActive && !isPausedNoInternet) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .scale(pulseScale)
                                            .clip(CircleShape)
                                            .background(SignalEmerald.copy(alpha = pulseAlpha)),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isPausedNoInternet -> SignalAmber
                                                isMonitoringActive -> SignalEmerald
                                                else -> Color.Gray
                                            }
                                        ),
                                )
                            }
                            Text(
                                text = when {
                                    isPausedNoInternet -> stringResource(R.string.status_paused_no_internet)
                                    isCheckingNow -> stringResource(R.string.status_scanning_now)
                                    isMonitoringActive -> stringResource(R.string.status_monitoring_active)
                                    else -> stringResource(R.string.status_monitoring_idle)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (parallelCount > 1) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = Color.White.copy(alpha = 0.10f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Filled.Layers,
                                        contentDescription = null,
                                        tint = SignalEmerald,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = "$parallelCount",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                        if (isQuietMutedNow) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = SignalAmber.copy(alpha = 0.18f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Filled.Bedtime,
                                        contentDescription = null,
                                        tint = SignalAmber,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = morningTimeLabel ?: stringResource(R.string.hero_quiet_active_chip),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SignalAmber,
                                    )
                                }
                            }
                        }
                        if (isMonitoringActive && remainingSeconds != null && !isCheckingNow) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = Color.White.copy(alpha = 0.08f),
                            ) {
                                Text(
                                    text = stringResource(R.string.hero_next_check_chip, remainingSeconds.toString()),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                    ),
                                    color = Color(0xFFD0D5E0),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Counter Title + Category Icon
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = categoryIcon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = counterLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFB8BECC),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Main Hero Number + Rolling Vertical Animation + Delta Pill
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val formattedHeroValue = totalCount?.let { CountFormatter.formatCount(it) }
                        ?: stringResource(R.string.no_reading_yet)
                    val adaptiveHeroStyle = when {
                        formattedHeroValue.length >= 13 -> MaterialTheme.typography.displayLarge.copy(
                            fontSize = 27.sp,
                            lineHeight = 32.sp,
                        )
                        formattedHeroValue.length >= 10 -> MaterialTheme.typography.displayLarge.copy(
                            fontSize = 32.sp,
                            lineHeight = 37.sp,
                        )
                        formattedHeroValue.length >= 7 -> MaterialTheme.typography.displayLarge.copy(
                            fontSize = 39.sp,
                            lineHeight = 44.sp,
                        )
                        else -> MaterialTheme.typography.displayLarge
                    }
                    AnimatedContent(
                        targetState = formattedHeroValue,
                        transitionSpec = {
                            (slideInVertically(tween(110)) { -it / 2 } + fadeIn(tween(95)))
                                .togetherWith(slideOutVertically(tween(90)) { it / 2 } + fadeOut(tween(75)))
                        },
                        label = "counterNumberRoll",
                        modifier = Modifier.align(Alignment.CenterVertically),
                    ) { valueStr ->
                        Text(
                            text = valueStr,
                            style = adaptiveHeroStyle,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("hero_total_count"),
                        )
                    }

                    if (lastDelta != 0L && totalCount != null) {
                        val isUp = lastDelta > 0L
                        val badgeColor = if (isUp) SignalEmerald else SignalAmber
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = badgeColor.copy(alpha = 0.20f),
                            modifier = Modifier.align(Alignment.CenterVertically),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = if (isUp) AppIcons.AutoMirrored.Filled.TrendingUp
                                    else AppIcons.AutoMirrored.Filled.TrendingDown,
                                    contentDescription = null,
                                    tint = badgeColor,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = CountFormatter.formatDelta(lastDelta),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = badgeColor,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Compact Interactive Pills Row (Rate, Sniper, Floating Bubble, Threshold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (ratePerMinute != null) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = accentColor.copy(alpha = 0.16f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = AppIcons.Filled.Speed,
                                    contentDescription = stringResource(R.string.hero_rate_label),
                                    tint = accentColor,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = CountFormatter.formatRatePerMinute(ratePerMinute),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                    ),
                                    color = Color.White,
                                )
                            }
                        }
                    }

                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (sniperSummary != null) accentColor.copy(alpha = 0.25f)
                        else Color.White.copy(alpha = 0.08f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable(onClick = onConfigureSniper)
                            .testTag("hero_sniper_chip"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = AppIcons.Filled.GpsFixed,
                                contentDescription = null,
                                tint = if (sniperSummary != null) accentColor else Color(0xFFD0D5E0),
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (sniperSummary != null) {
                                    stringResource(R.string.hero_sniper_active_chip, sniperSummary)
                                } else {
                                    stringResource(R.string.hero_sniper_chip)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (sniperSummary != null) Color.White else Color(0xFFD0D5E0),
                            )
                        }
                    }

                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (isFloatingActive) SignalEmerald.copy(alpha = 0.22f)
                        else Color.White.copy(alpha = 0.08f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable(onClick = onToggleFloatingOverlay)
                            .testTag("hero_floating_chip"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = AppIcons.Filled.PictureInPictureAlt,
                                contentDescription = null,
                                tint = if (isFloatingActive) SignalEmerald else Color(0xFFD0D5E0),
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (isFloatingActive) {
                                    stringResource(R.string.hero_floating_active_chip)
                                } else {
                                    stringResource(R.string.hero_floating_chip)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isFloatingActive) SignalEmerald else Color(0xFFD0D5E0),
                            )
                        }
                    }
                }

                if (totalCount == null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.no_reading_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF9EA5B5),
                    )
                }

                if (!lastError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = Color(0x33FF5252),
                    ) {
                        Text(
                            text = lastError,
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFFFB4AB),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                val haptic = LocalHapticFeedback.current
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (isMonitoringActive) onStopMonitoring() else onStartMonitoring()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("toggle_monitoring_button"),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isMonitoringActive) Color(0xFF2D313D) else accentColor,
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(
                        imageVector = if (isMonitoringActive) AppIcons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = null,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isMonitoringActive) {
                            stringResource(R.string.btn_stop_monitoring)
                        } else {
                            stringResource(R.string.btn_start_monitoring)
                        },
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalButton(
                        onClick = onCheckNow,
                        enabled = !isCheckingNow,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("check_now_button"),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        if (isCheckingNow) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.btn_check_now),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (isCustomMode) {
                        OutlinedButton(
                            onClick = onOpenLivePickerTab,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_picker_button"),
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(
                                imageVector = AppIcons.Filled.TouchApp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "تحديد يدوي",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = onOpenTurboCheckout,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("open_turbo_checkout_button"),
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = SignalAmber,
                            ),
                        ) {
                            Icon(
                                imageVector = AppIcons.Filled.Bolt,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "الاقتناص",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    IconButtonLikeTextButton(onClick = onOpenBrowser)
                }

                if (!isCustomMode) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onOpenVipNumbers,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(GeminiSapphire, GeminiViolet)
                                )
                            )
                            .testTag("hero_vip_numbers_button"),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.Transparent,
                            contentColor = Color.White,
                        ),
                    ) {
                        Icon(
                            imageVector = AppIcons.Filled.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "فرز الأرقام المميزة",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onOpenTurboCheckout,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_turbo_checkout_button"),
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, SignalAmber.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = SignalAmber,
                        ),
                    ) {
                        Icon(
                            imageVector = AppIcons.Filled.Bolt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "متصفح الاقتناص السريع",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CadenceAndStopwatchStrip(
    lastChangedTimestampMs: Long?,
    cadenceReport: DropCadenceReport?,
    nowMs: Long,
    accentColor: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cadence_stopwatch_strip"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (lastChangedTimestampMs != null) {
            val quietMs = (nowMs - lastChangedTimestampMs).coerceAtLeast(0L)
            val quietLabel = DropCadenceAnalyzer.formatDurationCompact(quietMs)
            Card(
                modifier = Modifier
                    .weight(1f)
                    .testTag("quiet_stretch_stopwatch_card"),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.Filled.Timer,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "منذ آخر تغيّر",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = quietLabel,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = TimeFormatter.formatTime12h(lastChangedTimestampMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }

        if (cadenceReport != null && (cadenceReport.hasPrediction || cadenceReport.topRecurringMinutes.isNotEmpty())) {
            val predictedMs = cadenceReport.predictedNextDropMs
            val primaryText = if (predictedMs != null) {
                val deltaMs = predictedMs - nowMs
                if (deltaMs > 0L) {
                    "خلال ${DropCadenceAnalyzer.formatDurationCompact(deltaMs)}"
                } else {
                    "مستحق الآن"
                }
            } else {
                cadenceReport.peak5MinSlotLabel ?: "قيد التحليل"
            }
            val subText = buildList {
                if (predictedMs != null) add(TimeFormatter.formatTime12h(predictedMs))
                if (cadenceReport.topRecurringMinutes.isNotEmpty()) {
                    add(
                        cadenceReport.topRecurringMinutes.take(2)
                            .joinToString(" • ") { String.format(java.util.Locale.US, ":%02d", it.minuteOfHour) }
                    )
                }
            }.joinToString(" • ").ifBlank { cadenceReport.confidenceLabel }

            Card(
                modifier = Modifier
                    .weight(1f)
                    .testTag("next_drop_prediction_card"),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    if (predictedMs != null && predictedMs <= nowMs) SignalEmerald.copy(alpha = 0.65f)
                    else GeminiSapphire.copy(alpha = 0.45f),
                ),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.Filled.Schedule,
                            contentDescription = null,
                            tint = if (predictedMs != null && predictedMs <= nowMs) SignalEmerald else GeminiSapphire,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = if (cadenceReport.hasPrediction) "توقع الضخ القادم" else "إيقاع الدقائق",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = primaryText,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = if (predictedMs != null && predictedMs <= nowMs) SignalEmerald else GeminiSapphire,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun IconButtonLikeTextButton(onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .height(48.dp)
            .testTag("open_external_browser_button"),
        colors = ButtonDefaults.textButtonColors(
            contentColor = Color(0xFFD0D5E0),
        ),
    ) {
        Icon(
            imageVector = AppIcons.AutoMirrored.Filled.OpenInNew,
            contentDescription = "فتح في المتصفح الخارجي",
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun TelemetryStatsGrid(
    totalChecks: Int,
    lastCheckMs: Long?,
    minCount: Long?,
    maxCount: Long?,
) {
    val lastTimeLabel = lastCheckMs?.let {
        TimeFormatter.formatTime12h(it)
    } ?: "—"

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StatTile(
                title = stringResource(R.string.stat_max_reading),
                value = maxCount?.let { CountFormatter.formatCount(it) } ?: "—",
                accent = SignalEmerald,
                modifier = Modifier
                    .weight(1f)
                    .testTag("stat_max_reading_tile"),
            )
            StatTile(
                title = stringResource(R.string.stat_min_reading),
                value = minCount?.let { CountFormatter.formatCount(it) } ?: "—",
                accent = SignalAmber,
                modifier = Modifier
                    .weight(1f)
                    .testTag("stat_min_reading_tile"),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StatTile(
                title = stringResource(R.string.stat_checks),
                value = CountFormatter.formatCount(totalChecks),
                accent = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .weight(1f)
                    .testTag("stat_checks_tile"),
            )
            StatTile(
                title = stringResource(R.string.stat_last_check),
                value = lastTimeLabel,
                accent = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .weight(1f)
                    .testTag("stat_last_check_tile"),
            )
        }
    }
}

@Composable
private fun StatTile(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
