package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MonitorRepository
import com.example.data.local.MonitorSnapshotEntity
import com.example.model.ChangeDirection
import com.example.model.CounterProfile
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.ui.components.CenteredChartChip
import com.example.ui.components.SnapshotCleanupCard
import com.example.ui.components.SnapshotRowCard
import com.example.ui.icons.AppIcons
import com.example.ui.screens.settings.iconVector
import com.example.ui.theme.SignalEmerald
import com.example.util.CountFormatter
import com.example.util.TimeFormatter

private enum class HistoryFilter(val labelRes: Int, val testTag: String, val weight: Float) {
    ALL(R.string.filter_all, "filter_all_chip", 0.72f),
    INCREASE(R.string.filter_increase, "filter_increase_chip", 1.0f),
    DECREASE(R.string.filter_decrease, "filter_decrease_chip", 1.0f),
    ERROR(R.string.filter_error, "filter_error_chip", 0.96f),
}

@Composable
fun HistoryScreen(
    allSnapshots: List<MonitorSnapshotEntity>,
    counters: List<CounterProfile>,
    activeCounterKey: String,
    activeUnchangedCount: Int = 0,
    activeErrorCount: Int = 0,
    activeSmallIncreasesCount: Int = 0,
    onClearHistory: (counterKey: String, label: String) -> Unit,
    onDeleteSnapshot: (snapshotId: Long) -> Unit,
    onDeleteUnchangedSnapshots: (counterKey: String, label: String) -> Unit = { _, _ -> },
    onDeleteErrorSnapshots: (counterKey: String, label: String) -> Unit = { _, _ -> },
    onDeleteSmallIncreases: (counterKey: String, label: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    var selectedCounterKey by remember { mutableStateOf(activeCounterKey) }
    var selectedFilter by remember { mutableStateOf(HistoryFilter.ALL) }
    var showConfirmClear by remember { mutableStateOf(false) }
    var pendingDeleteSnapshot by remember { mutableStateOf<MonitorSnapshotEntity?>(null) }

    LaunchedEffect(activeCounterKey) {
        selectedCounterKey = activeCounterKey
    }

    LaunchedEffect(counters) {
        if (counters.isNotEmpty() && counters.none { it.key == selectedCounterKey }) {
            selectedCounterKey = activeCounterKey
        }
    }

    val selectedCounter = counters.firstOrNull { it.key == selectedCounterKey }
    val selectedCounterLabel = selectedCounter?.title ?: when (selectedCounterKey) {
        MonitorTarget.KEY_RED -> "فودافون ريد"
        MonitorTarget.KEY_FLEX -> "فودافون فليكس"
        else -> "العداد المخصص"
    }
    val minAlertDelta = if (selectedCounter?.preset == MonitorPreset.CUSTOM) {
        selectedCounter.effectiveMinAlertDelta
    } else {
        MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong()
    }

    val counterSnapshots = remember(allSnapshots, selectedCounterKey) {
        allSnapshots.filter { it.counterKey == selectedCounterKey }
    }

    val (unchangedCount, errorCount, smallIncreasesCount) = remember(
        selectedCounterKey,
        activeCounterKey,
        activeUnchangedCount,
        activeErrorCount,
        activeSmallIncreasesCount,
        counterSnapshots,
    ) {
        if (selectedCounterKey == activeCounterKey) {
            Triple(activeUnchangedCount, activeErrorCount, activeSmallIncreasesCount)
        } else {
            val metrics = MonitorRepository.computeActiveCounterMetrics(counterSnapshots)
            Triple(metrics.unchangedCount, metrics.errorCount, metrics.smallIncreasesCount)
        }
    }

    val filtered = remember(counterSnapshots, selectedFilter) {
        when (selectedFilter) {
            HistoryFilter.ALL -> counterSnapshots
            HistoryFilter.INCREASE -> counterSnapshots.filter { it.direction == ChangeDirection.INCREASED }
            HistoryFilter.DECREASE -> counterSnapshots.filter { it.direction == ChangeDirection.DECREASED }
            HistoryFilter.ERROR -> counterSnapshots.filter { it.direction == ChangeDirection.ERROR }
        }
    }

    if (showConfirmClear) {
        AlertDialog(
            onDismissRequest = { showConfirmClear = false },
            title = { Text(stringResource(R.string.history_clear_confirm_title)) },
            text = { Text(stringResource(R.string.history_clear_confirm_body, selectedCounterLabel)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmClear = false
                        onClearHistory(selectedCounterKey, selectedCounterLabel)
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(stringResource(R.string.btn_clear_history))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClear = false }) {
                    Text("إلغاء")
                }
            },
        )
    }

    pendingDeleteSnapshot?.let { target ->
        val summaryLabel = if (target.direction == ChangeDirection.ERROR) {
            target.errorMessage ?: "خطأ قراءة"
        } else {
            target.currentCount?.let { CountFormatter.formatCount(it) } ?: "—"
        }
        val timeLabel = TimeFormatter.formatArabicDayMonthTime12hSec(target.timestampMs)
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
                    modifier = Modifier.testTag("confirm_delete_snapshot_button"),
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

    val snapshotCountByCounter = remember(allSnapshots) {
        allSnapshots.groupingBy { it.counterKey }.eachCount()
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Pinned compact header: ONLY counter selector strip + 4 filter chips
        Surface(
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 1.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(counters, key = { it.key }) { counter ->
                        val count = snapshotCountByCounter[counter.key] ?: 0
                        val selected = selectedCounterKey == counter.key
                        val chipAccent = Color(counter.effectiveAccentColorArgb)
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCounterKey = counter.key },
                            leadingIcon = {
                                Icon(
                                    imageVector = counter.effectiveCategory.iconVector(),
                                    contentDescription = null,
                                    tint = if (selected) chipAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    if (counter.isMonitoringEnabled) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(SignalEmerald),
                                        )
                                    }
                                    Text(
                                        text = "${counter.shortTitle} (${CountFormatter.formatCount(count)})",
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = chipAccent.copy(alpha = 0.16f),
                                selectedLabelColor = chipAccent,
                            ),
                            modifier = Modifier.testTag("history_counter_${counter.key}"),
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HistoryFilter.entries.forEach { filter ->
                        CenteredChartChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = stringResource(filter.labelRes),
                            modifier = Modifier
                                .weight(filter.weight)
                                .testTag(filter.testTag),
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "history_title_and_actions") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "سجل $selectedCounterLabel (${CountFormatter.formatCount(filtered.size)})",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        if (counterSnapshots.isNotEmpty()) {
                            TextButton(
                                onClick = { showConfirmClear = true },
                                modifier = Modifier.testTag("clear_history_button"),
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error,
                                ),
                            ) {
                                Icon(
                                    imageVector = AppIcons.Filled.DeleteSweep,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(text = stringResource(R.string.btn_clear_history))
                            }
                        }
                    }
                }
            }

            item(key = "history_snapshot_cleanup") {
                SnapshotCleanupCard(
                    counterKey = selectedCounterKey,
                    counterLabel = selectedCounterLabel,
                    unchangedCount = unchangedCount,
                    errorCount = errorCount,
                    smallIncreasesCount = smallIncreasesCount,
                    onDeleteUnchanged = onDeleteUnchangedSnapshots,
                    onDeleteErrors = onDeleteErrorSnapshots,
                    onDeleteSmallIncreases = onDeleteSmallIncreases,
                    testTagPrefix = "history",
                )
            }

            if (filtered.isEmpty()) {
                item(key = "empty_history_notice") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = AppIcons.Filled.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = if (counterSnapshots.isEmpty()) {
                                    stringResource(R.string.empty_history_title)
                                } else {
                                    stringResource(R.string.history_empty_for_filter)
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.empty_history_tip),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            } else {
                items(filtered, key = { it.id }) { snapshot ->
                    SnapshotRowCard(
                        snapshot = snapshot,
                        minAlertDelta = minAlertDelta,
                        onDeleteClick = { pendingDeleteSnapshot = snapshot },
                    )
                }
            }
        }
    }
}
