package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalAmber
import com.example.util.CountFormatter

@Composable
fun SnapshotCleanupCard(
    counterKey: String,
    counterLabel: String,
    unchangedCount: Int,
    errorCount: Int,
    smallIncreasesCount: Int,
    onDeleteUnchanged: (counterKey: String, label: String) -> Unit,
    onDeleteErrors: (counterKey: String, label: String) -> Unit,
    onDeleteSmallIncreases: (counterKey: String, label: String) -> Unit,
    onDeleteAllCleanup: ((counterKey: String, label: String) -> Unit)? = null,
    testTagPrefix: String = "dashboard",
    modifier: Modifier = Modifier,
) {
    var showConfirmUnchanged by remember { mutableStateOf(false) }
    var showConfirmErrors by remember { mutableStateOf(false) }
    var showConfirmSmallIncreases by remember { mutableStateOf(false) }
    var showConfirmDeleteAll by remember { mutableStateOf(false) }
    val allCleanupCount = unchangedCount + errorCount + smallIncreasesCount

    if (showConfirmUnchanged) {
        AlertDialog(
            onDismissRequest = { showConfirmUnchanged = false },
            title = { Text(stringResource(R.string.history_delete_unchanged_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.history_delete_unchanged_body,
                        CountFormatter.formatCount(unchangedCount),
                        counterLabel,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmUnchanged = false
                        onDeleteUnchanged(counterKey, counterLabel)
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
                TextButton(onClick = { showConfirmUnchanged = false }) {
                    Text("إلغاء")
                }
            },
        )
    }

    if (showConfirmErrors) {
        AlertDialog(
            onDismissRequest = { showConfirmErrors = false },
            title = { Text(stringResource(R.string.history_delete_errors_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.history_delete_errors_body,
                        CountFormatter.formatCount(errorCount),
                        counterLabel,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmErrors = false
                        onDeleteErrors(counterKey, counterLabel)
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
                TextButton(onClick = { showConfirmErrors = false }) {
                    Text("إلغاء")
                }
            },
        )
    }

    if (showConfirmSmallIncreases) {
        AlertDialog(
            onDismissRequest = { showConfirmSmallIncreases = false },
            title = { Text(stringResource(R.string.dashboard_delete_small_increases_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.dashboard_delete_small_increases_body,
                        CountFormatter.formatCount(smallIncreasesCount),
                        counterLabel,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmSmallIncreases = false
                        onDeleteSmallIncreases(counterKey, counterLabel)
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("confirm_delete_small_increases_button"),
                ) {
                    Text(stringResource(R.string.btn_delete_forever))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmSmallIncreases = false }) {
                    Text("إلغاء")
                }
            },
        )
    }

    if (showConfirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { showConfirmDeleteAll = false },
            title = { Text(stringResource(R.string.history_delete_all_cleanup_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.history_delete_all_cleanup_body,
                        CountFormatter.formatCount(allCleanupCount),
                        counterLabel,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmDeleteAll = false
                        if (onDeleteAllCleanup != null) {
                            onDeleteAllCleanup(counterKey, counterLabel)
                        } else {
                            if (unchangedCount > 0) onDeleteUnchanged(counterKey, counterLabel)
                            if (errorCount > 0) onDeleteErrors(counterKey, counterLabel)
                            if (smallIncreasesCount > 0) onDeleteSmallIncreases(counterKey, counterLabel)
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier.testTag("confirm_delete_all_cleanup_button"),
                ) {
                    Text(stringResource(R.string.btn_delete_forever))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDeleteAll = false }) {
                    Text("إلغاء")
                }
            },
        )
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_cleanup_card"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CleanupActionButton(
                label = stringResource(R.string.dashboard_delete_unchanged),
                count = unchangedCount,
                enabled = unchangedCount > 0,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                testTag = "${testTagPrefix}_delete_unchanged_button",
                onClick = { showConfirmUnchanged = true },
                modifier = Modifier.weight(1f),
            )
            CleanupActionButton(
                label = stringResource(R.string.dashboard_delete_errors),
                count = errorCount,
                enabled = errorCount > 0,
                tint = MaterialTheme.colorScheme.error,
                testTag = "${testTagPrefix}_delete_errors_button",
                onClick = { showConfirmErrors = true },
                modifier = Modifier.weight(1f),
            )
            CleanupActionButton(
                label = stringResource(R.string.dashboard_delete_small_increases),
                count = smallIncreasesCount,
                enabled = smallIncreasesCount > 0,
                tint = SignalAmber,
                testTag = "${testTagPrefix}_delete_small_increases_button",
                onClick = { showConfirmSmallIncreases = true },
                modifier = Modifier.weight(1f),
            )
            CleanupActionButton(
                label = stringResource(R.string.dashboard_delete_all_cleanup),
                count = allCleanupCount,
                enabled = allCleanupCount > 0,
                tint = MaterialTheme.colorScheme.error,
                testTag = "${testTagPrefix}_delete_all_cleanup_button",
                onClick = { showConfirmDeleteAll = true },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CleanupActionButton(
    label: String,
    count: Int,
    enabled: Boolean,
    tint: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = tint,
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "(${CountFormatter.formatCount(count)})",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFamily,
                ),
                maxLines = 1,
            )
        }
    }
}
