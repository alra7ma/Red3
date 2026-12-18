package com.example.ui.components

import com.example.ui.icons.AppIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CounterAccentPalette
import com.example.model.CounterConfig
import com.example.model.CounterProfile
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CounterConfigDialog(
    counter: CounterProfile,
    formatInterval: (Int) -> String,
    onDismiss: () -> Unit,
    onSave: (CounterConfig) -> Unit,
) {
    fun defaultAccentFor(preset: MonitorPreset): Long = when (preset) {
        MonitorPreset.VODAFONE_RED -> CounterAccentPalette.CRIMSON_ARGB
        MonitorPreset.VODAFONE_FLEX -> CounterAccentPalette.PURPLE_ARGB
    }

    var selectedColorArgb by remember(counter.key) {
        mutableStateOf(counter.config.accentColorArgb ?: counter.effectiveAccentColorArgb)
    }
    var intervalOverride by remember(counter.key) {
        mutableStateOf(counter.config.intervalSecondsOverride)
    }
    var cooldownSeconds by remember(counter.key) {
        mutableIntStateOf(counter.effectiveCooldownSeconds)
    }

    val previewAccent = Color(selectedColorArgb)
    val expectedDefaultAccent = defaultAccentFor(counter.preset)
    val hasCustomEdits = intervalOverride != null ||
        cooldownSeconds != 0 ||
        selectedColorArgb != expectedDefaultAccent

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = AppIcons.Filled.Tune,
                contentDescription = null,
                tint = previewAccent,
            )
        },
        title = {
            Text(
                text = "${stringResource(R.string.counter_config_title)} • ${counter.shortTitle}",
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.counter_config_color),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CounterAccentPalette.PRESETS.forEach { opt ->
                        val isSelected = selectedColorArgb == opt.argb
                        val chipColor = Color(opt.argb)
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable { selectedColorArgb = opt.argb }
                                .testTag("config_color_${opt.argb}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(chipColor)
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                        } else {
                                            Modifier.border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                        }
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = opt.name,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.counter_config_interval),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = intervalOverride == null,
                        onClick = { intervalOverride = null },
                        label = {
                            Text(
                                text = stringResource(R.string.counter_config_follow_global),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        },
                        modifier = Modifier.testTag("config_interval_global"),
                    )
                    MonitorTarget.AVAILABLE_INTERVALS_SECONDS.forEach { sec ->
                        FilterChip(
                            selected = intervalOverride == sec,
                            onClick = { intervalOverride = sec },
                            label = {
                                Text(formatInterval(sec), style = MaterialTheme.typography.labelSmall)
                            },
                            modifier = Modifier.testTag("config_interval_$sec"),
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.counter_config_cooldown),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MonitorTarget.AVAILABLE_COOLDOWN_SECONDS.forEach { cd ->
                        val label = if (cd == 0) {
                            stringResource(R.string.counter_config_no_cooldown)
                        } else {
                            formatInterval(cd)
                        }
                        FilterChip(
                            selected = cooldownSeconds == cd,
                            onClick = { cooldownSeconds = cd },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("config_cooldown_$cd"),
                        )
                    }
                }
                if (hasCustomEdits) {
                    TextButton(
                        onClick = {
                            selectedColorArgb = defaultAccentFor(counter.preset)
                            intervalOverride = null
                            cooldownSeconds = 0
                        },
                        modifier = Modifier.testTag("counter_config_reset_button"),
                    ) {
                        Text(stringResource(R.string.counter_config_reset))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val normalizedAccent = if (selectedColorArgb == expectedDefaultAccent) {
                        null
                    } else {
                        selectedColorArgb
                    }
                    onSave(
                        CounterConfig(
                            intervalSecondsOverride = intervalOverride,
                            alertCooldownSeconds = cooldownSeconds,
                            accentColorArgb = normalizedAccent,
                        )
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = previewAccent),
                modifier = Modifier.testTag("counter_config_save_button"),
            ) {
                Text(stringResource(R.string.counter_config_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        },
    )
}
