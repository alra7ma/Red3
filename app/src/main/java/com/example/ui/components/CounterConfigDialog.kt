package com.example.ui.components

import com.example.ui.icons.AppIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CounterConfig
import com.example.model.CounterProfile
import com.example.model.MonitorTarget

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CounterConfigDialog(
    counter: CounterProfile,
    formatInterval: (Int) -> String,
    onDismiss: () -> Unit,
    onSave: (CounterConfig) -> Unit,
) {
    val defaultInterval = MonitorTarget.AVAILABLE_INTERVALS_SECONDS.first()
    var selectedInterval by remember(counter.key) {
        val current = counter.config.intervalSecondsOverride
        mutableStateOf(
            if (current != null && current in MonitorTarget.AVAILABLE_INTERVALS_SECONDS) {
                current
            } else {
                defaultInterval
            }
        )
    }

    val fixedAccent = Color(counter.effectiveAccentColorArgb)
    val hasCustomEdits = selectedInterval != defaultInterval

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = AppIcons.Filled.Tune,
                contentDescription = null,
                tint = fixedAccent,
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
                    text = stringResource(R.string.counter_config_interval),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MonitorTarget.AVAILABLE_INTERVALS_SECONDS.forEach { sec ->
                        FilterChip(
                            selected = selectedInterval == sec,
                            onClick = { selectedInterval = sec },
                            label = {
                                Text(formatInterval(sec), style = MaterialTheme.typography.labelSmall)
                            },
                            modifier = Modifier.testTag("config_interval_$sec"),
                        )
                    }
                }
                if (hasCustomEdits) {
                    TextButton(
                        onClick = { selectedInterval = defaultInterval },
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
                    onSave(
                        CounterConfig(
                            intervalSecondsOverride = selectedInterval,
                            alertCooldownSeconds = 0,
                            accentColorArgb = null,
                        )
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = fixedAccent),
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
