package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.MonitorSnapshotEntity
import com.example.ui.icons.AppIcons
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.CountFormatter

@Composable
internal fun CenteredChartChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    selectedContainerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    selectedContentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
) {
    val containerColor = if (selected) selectedContainerColor else Color.Transparent
    val contentColor = if (selected) selectedContentColor else MaterialTheme.colorScheme.onSurfaceVariant
    val iconColor = if (selected) selectedContentColor else MaterialTheme.colorScheme.primary
    val border = if (selected) {
        null
    } else {
        BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        )
    }

    Surface(
        selected = selected,
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        color = containerColor,
        contentColor = contentColor,
        border = border,
        modifier = modifier.minimumInteractiveComponentSize(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CustomChartFilterDialog(
    initialFilter: CustomChartFilter,
    validSnapshots: List<MonitorSnapshotEntity>,
    lastKnownCount: Long?,
    lastCheckTimestampMs: Long?,
    accentColor: Color,
    onDismiss: () -> Unit,
    onApply: (CustomChartFilter) -> Unit,
) {
    var selectedUnit by remember { mutableStateOf(initialFilter.unit) }
    var valueInput by remember {
        mutableStateOf(initialFilter.value.coerceIn(1, initialFilter.unit.maxValue).toString())
    }

    val parsedValue = valueInput.trim().toIntOrNull()
    val isValidValue = parsedValue != null && parsedValue in 1..selectedUnit.maxValue
    val previewCount = remember(selectedUnit, parsedValue, isValidValue, validSnapshots, lastKnownCount, lastCheckTimestampMs) {
        if (parsedValue == null || parsedValue !in 1..selectedUnit.maxValue) {
            null
        } else {
            buildTelemetryChartPoints(
                validSnapshots = validSnapshots,
                lastKnownCount = lastKnownCount,
                lastCheckTimestampMs = lastCheckTimestampMs,
                window = ChartTimeWindow.CUSTOM,
                customFilter = CustomChartFilter(unit = selectedUnit, value = parsedValue),
            ).size
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = AppIcons.Filled.Tune,
                    contentDescription = null,
                    tint = accentColor,
                )
                Text(
                    text = stringResource(R.string.chart_custom_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.chart_custom_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CustomChartFilterUnit.entries.forEach { unit ->
                        FilterChip(
                            selected = selectedUnit == unit,
                            onClick = {
                                selectedUnit = unit
                                val currentNum = valueInput.trim().toIntOrNull()
                                if (currentNum == null || currentNum !in 1..unit.maxValue) {
                                    valueInput = unit.presets.first().toString()
                                }
                            },
                            label = {
                                Text(
                                    text = stringResource(unit.labelRes),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accentColor.copy(alpha = 0.14f),
                                selectedLabelColor = accentColor,
                            ),
                            modifier = Modifier.testTag("custom_chart_unit_${unit.name.lowercase()}"),
                        )
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    selectedUnit.presets.forEach { preset ->
                        val isPresetSelected = parsedValue == preset
                        FilterChip(
                            selected = isPresetSelected,
                            onClick = { valueInput = preset.toString() },
                            label = {
                                Text(
                                    text = CustomChartFilter(selectedUnit, preset).formatValueUnit(),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                            modifier = Modifier.testTag("custom_chart_preset_$preset"),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            val next = ((parsedValue ?: 1) - 1).coerceAtLeast(1)
                            valueInput = next.toString()
                        },
                        enabled = (parsedValue ?: 1) > 1,
                        modifier = Modifier.testTag("custom_chart_decrement"),
                    ) {
                        Text(
                            text = "−",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    OutlinedTextField(
                        value = valueInput,
                        onValueChange = { raw ->
                            valueInput = raw.filter { it.isDigit() }.take(5)
                        },
                        label = { Text(stringResource(R.string.chart_custom_value_label)) },
                        suffix = { Text(stringResource(selectedUnit.labelRes)) },
                        singleLine = true,
                        isError = valueInput.isNotEmpty() && !isValidValue,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_chart_value_input"),
                    )

                    FilledTonalIconButton(
                        onClick = {
                            val next = ((parsedValue ?: 0) + 1).coerceAtMost(selectedUnit.maxValue)
                            valueInput = next.toString()
                        },
                        enabled = (parsedValue ?: 0) < selectedUnit.maxValue,
                        modifier = Modifier.testTag("custom_chart_increment"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "زيادة",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                if (valueInput.isNotEmpty() && !isValidValue) {
                    Text(
                        text = stringResource(
                            R.string.chart_custom_invalid,
                            CountFormatter.formatCount(selectedUnit.maxValue.toLong()),
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                if (previewCount != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.chart_custom_preview,
                                CountFormatter.formatCount(previewCount.toLong()),
                            ),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val v = parsedValue ?: return@Button
                    onApply(CustomChartFilter(unit = selectedUnit, value = v))
                },
                enabled = isValidValue,
                modifier = Modifier.testTag("custom_chart_apply_button"),
            ) {
                Text(stringResource(R.string.chart_custom_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.chart_custom_cancel))
            }
        },
    )
}
