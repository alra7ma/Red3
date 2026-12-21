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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.MonitorSnapshotEntity
import com.example.data.local.isZeroBaselineAnchor
import com.example.model.ChangeDirection
import com.example.model.CounterProfile
import com.example.model.MonitorTarget
import com.example.ui.components.CenteredChartChip
import com.example.ui.components.SnapshotCleanupCard
import com.example.ui.components.SnapshotRowCard
import com.example.ui.icons.AppIcons
import com.example.util.CountFormatter
import com.example.util.TimeFormatter

private enum class HistoryFilter(val labelRes: Int, val testTag: String, val weight: Float) {
    ALL(R.string.filter_all, "filter_all_chip", 0.62f),
    INCREASE(R.string.filter_increase, "filter_increase_chip", 0.86f),
    DECREASE(R.string.filter_decrease, "filter_decrease_chip", 0.86f),
    ERROR(R.string.filter_error, "filter_error_chip", 1.66f),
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
    onDeleteAllCleanupSnapshots: ((counterKey: String, label: String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var selectedFilter by remember { mutableStateOf(HistoryFilter.ALL) }
    var showConfirmClear by remember { mutableStateOf(false) }
    var pendingDeleteSnapshot by remember { mutableStateOf<MonitorSnapshotEntity?>(null) }

    val selectedCounter = counters.firstOrNull { it.key == activeCounterKey }
    val selectedCounterLabel = selectedCounter?.title ?: when (activeCounterKey) {
        MonitorTarget.KEY_FLEX -> "أرقام فليكس"
        else -> "أرقام ريد"
    }
    val headingCounterLabel = selectedCounterLabel.replace("فودافون ", "")
    val minAlertDelta = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong()

    val counterSnapshots = remember(allSnapshots, activeCounterKey) {
        allSnapshots.filter { it.counterKey == activeCounterKey }
    }
    val realSnapshots = remember(counterSnapshots) {
        counterSnapshots.filterNot { it.isZeroBaselineAnchor() }
    }
    val latestRealSnapshotId = remember(realSnapshots) {
        realSnapshots.maxWithOrNull(
            compareBy<MonitorSnapshotEntity> { it.timestampMs }.thenBy { it.id }
        )?.id
    }

    val unchangedCount = activeUnchangedCount
    val errorCount = activeErrorCount
    val smallIncreasesCount = activeSmallIncreasesCount

    val filtered = remember(counterSnapshots, selectedFilter) {
        when (selectedFilter) {
            HistoryFilter.ALL -> counterSnapshots
            HistoryFilter.INCREASE -> counterSnapshots.filter { it.direction == ChangeDirection.INCREASED }
            HistoryFilter.DECREASE -> counterSnapshots.filter { it.direction == ChangeDirection.DECREASED }
            HistoryFilter.ERROR -> counterSnapshots.filter {
                it.direction == ChangeDirection.ERROR || it.direction == ChangeDirection.UNCHANGED
            }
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
                        onClearHistory(activeCounterKey, selectedCounterLabel)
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

    Column(modifier = modifier.fillMaxSize()) {
        // Pinned compact header: 4 filter chips synced to Home's active counter
        Surface(
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 1.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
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
                            text = "سجل $headingCounterLabel (${CountFormatter.formatCount(filtered.size)})",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        if (realSnapshots.size > 1) {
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
                    counterKey = activeCounterKey,
                    counterLabel = selectedCounterLabel,
                    unchangedCount = unchangedCount,
                    errorCount = errorCount,
                    smallIncreasesCount = smallIncreasesCount,
                    onDeleteUnchanged = onDeleteUnchangedSnapshots,
                    onDeleteErrors = onDeleteErrorSnapshots,
                    onDeleteSmallIncreases = onDeleteSmallIncreases,
                    onDeleteAllCleanup = onDeleteAllCleanupSnapshots,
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
                    val isZeroAnchor = snapshot.isZeroBaselineAnchor()
                    val isLatestReal = snapshot.id == latestRealSnapshotId
                    SnapshotRowCard(
                        snapshot = snapshot,
                        minAlertDelta = minAlertDelta,
                        onDeleteClick = if (isZeroAnchor || isLatestReal) null else ({ pendingDeleteSnapshot = snapshot }),
                    )
                }
            }
        }
    }
}
