package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.MonitorSnapshotEntity
import com.example.model.ChangeDirection
import com.example.model.CounterProfile
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.ui.components.DropHeatmapCard
import com.example.ui.components.SnapshotRowCard
import com.example.ui.icons.AppIcons
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalEmerald
import com.example.util.CountFormatter
import com.example.util.TimeFormatter

private enum class HistoryFilter {
    ALL,
    INCREASE,
    DECREASE,
    ERROR,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(
    allSnapshots: List<MonitorSnapshotEntity>,
    counters: List<CounterProfile>,
    activeCounterKey: String,
    onClearHistory: (counterKey: String, label: String) -> Unit,
    onDeleteUnchangedSnapshots: (counterKey: String, label: String) -> Unit,
    onDeleteErrorSnapshots: (counterKey: String, label: String) -> Unit,
    onDeleteSnapshot: (snapshotId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedCounterKey by remember { mutableStateOf(activeCounterKey) }
    var selectedFilter by remember { mutableStateOf(HistoryFilter.ALL) }
    var showConfirmClear by remember { mutableStateOf(false) }
    var showConfirmDeleteUnchanged by remember { mutableStateOf(false) }
    var showConfirmDeleteErrors by remember { mutableStateOf(false) }
    var pendingDeleteSnapshot by remember { mutableStateOf<MonitorSnapshotEntity?>(null) }

    LaunchedEffect(activeCounterKey, counters) {
        if (counters.none { it.key == selectedCounterKey } || selectedCounterKey != activeCounterKey) {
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

    val increaseEvents = remember(counterSnapshots) {
        counterSnapshots.filter { it.direction == ChangeDirection.INCREASED }
    }
    val unchangedCount = remember(counterSnapshots) {
        counterSnapshots.count { it.direction == ChangeDirection.UNCHANGED }
    }
    val errorCount = remember(counterSnapshots) {
        counterSnapshots.count { it.direction == ChangeDirection.ERROR }
    }
    val lastIncrease = increaseEvents.firstOrNull()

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

    if (showConfirmDeleteUnchanged) {
        AlertDialog(
            onDismissRequest = { showConfirmDeleteUnchanged = false },
            title = { Text(stringResource(R.string.history_delete_unchanged_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.history_delete_unchanged_body,
                        CountFormatter.formatCount(unchangedCount),
                        selectedCounterLabel,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmDeleteUnchanged = false
                        onDeleteUnchangedSnapshots(selectedCounterKey, selectedCounterLabel)
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("confirm_delete_unchanged_button"),
                ) {
                    Text(stringResource(R.string.btn_delete_forever))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDeleteUnchanged = false }) {
                    Text("إلغاء")
                }
            },
        )
    }

    if (showConfirmDeleteErrors) {
        AlertDialog(
            onDismissRequest = { showConfirmDeleteErrors = false },
            title = { Text(stringResource(R.string.history_delete_errors_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.history_delete_errors_body,
                        CountFormatter.formatCount(errorCount),
                        selectedCounterLabel,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmDeleteErrors = false
                        onDeleteErrorSnapshots(selectedCounterKey, selectedCounterLabel)
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("confirm_delete_errors_button"),
                ) {
                    Text(stringResource(R.string.btn_delete_forever))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDeleteErrors = false }) {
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
                    .padding(top = 8.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(counters, key = { it.key }) { counter ->
                        val count = snapshotCountByCounter[counter.key] ?: 0
                        FilterChip(
                            selected = selectedCounterKey == counter.key,
                            onClick = { selectedCounterKey = counter.key },
                            label = { Text("${counter.shortTitle} (${CountFormatter.formatCount(count)})") },
                            modifier = Modifier.testTag("history_counter_${counter.key}"),
                        )
                    }
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        FilterChip(
                            selected = selectedFilter == HistoryFilter.ALL,
                            onClick = { selectedFilter = HistoryFilter.ALL },
                            label = { Text(stringResource(R.string.filter_all)) },
                            modifier = Modifier.testTag("filter_all_chip"),
                        )
                    }
                    item {
                        FilterChip(
                            selected = selectedFilter == HistoryFilter.INCREASE,
                            onClick = { selectedFilter = HistoryFilter.INCREASE },
                            label = { Text(stringResource(R.string.filter_increase)) },
                            modifier = Modifier.testTag("filter_increase_chip"),
                        )
                    }
                    item {
                        FilterChip(
                            selected = selectedFilter == HistoryFilter.DECREASE,
                            onClick = { selectedFilter = HistoryFilter.DECREASE },
                            label = { Text(stringResource(R.string.filter_decrease)) },
                            modifier = Modifier.testTag("filter_decrease_chip"),
                        )
                    }
                    item {
                        FilterChip(
                            selected = selectedFilter == HistoryFilter.ERROR,
                            onClick = { selectedFilter = HistoryFilter.ERROR },
                            label = { Text(stringResource(R.string.filter_error)) },
                            modifier = Modifier.testTag("filter_error_chip"),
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

                    if (unchangedCount > 0 || errorCount > 0) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (unchangedCount > 0) {
                                OutlinedButton(
                                    onClick = { showConfirmDeleteUnchanged = true },
                                    modifier = Modifier.testTag("delete_unchanged_history_button"),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Filled.DeleteOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("حذف الثابت (${CountFormatter.formatCount(unchangedCount)})")
                                }
                            }
                            if (errorCount > 0) {
                                OutlinedButton(
                                    onClick = { showConfirmDeleteErrors = true },
                                    modifier = Modifier.testTag("delete_errors_history_button"),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error,
                                    ),
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Filled.DeleteOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("حذف الأخطاء (${CountFormatter.formatCount(errorCount)})")
                                }
                            }
                        }
                    }
                }
            }

            item(key = "history_summary_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, SignalEmerald.copy(alpha = 0.35f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = AppIcons.AutoMirrored.Filled.TrendingUp,
                                contentDescription = null,
                                tint = SignalEmerald,
                            )
                            Column {
                                Text(
                                    text = "إجمالي الزيادات: ${CountFormatter.formatCount(increaseEvents.size)} • القراءات الثابتة: ${CountFormatter.formatCount(unchangedCount)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                val lastIncreaseLabel = lastIncrease?.let {
                                    val t = TimeFormatter.formatArabicDayMonthTime12hSec(it.timestampMs)
                                    "آخر زيادة: $t (${CountFormatter.formatDelta(it.delta)})"
                                } ?: "لا توجد زيادات بعد"
                                Text(
                                    text = lastIncreaseLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "drop_heatmap_header") {
                DropHeatmapCard(snapshots = counterSnapshots)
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
                            Icon(
                                imageVector = AppIcons.Filled.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp),
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (counterSnapshots.isEmpty()) {
                                    stringResource(R.string.empty_history_title)
                                } else {
                                    stringResource(R.string.history_empty_for_filter)
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.empty_history_tip),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
