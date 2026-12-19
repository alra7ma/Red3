package com.example.ui.screens.settings

import com.example.ui.icons.AppIcons
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CounterAccentPalette
import com.example.model.CounterConfig
import com.example.model.CounterProfile
import com.example.model.MonitorPreferences
import com.example.model.MonitorTarget
import com.example.ui.theme.SignalEmerald

@Composable
fun SettingsMonitoringContent(
    prefs: MonitorPreferences,
    counters: List<CounterProfile>,
    formatInterval: (Int) -> String,
    onSelectCounter: (counterKey: String) -> Unit,
    onUpdateCounterConfig: (counterKey: String, config: CounterConfig) -> Unit,
    onToggleCounterMonitoring: (counterKey: String, enabled: Boolean) -> Unit = { _, _ -> },
) {
    val redProfile = counters.firstOrNull { it.key == MonitorTarget.KEY_RED }
    val flexProfile = counters.firstOrNull { it.key == MonitorTarget.KEY_FLEX }
    val redAccent = Color(CounterAccentPalette.CRIMSON_ARGB)
    val flexAccent = Color(CounterAccentPalette.PURPLE_ARGB)

    redProfile?.let { profile ->
        CounterSelectorRow(
            profile = profile,
            title = "فودافون ريد",
            badgeText = "الرئيسي • نشط",
            ruleSummary = buildRuleSummary(profile, prefs.intervalSeconds, formatInterval),
            accent = redAccent,
            isPrimary = true,
            onClick = if (prefs.activeCounterKey != MonitorTarget.KEY_RED) {
                { onSelectCounter(MonitorTarget.KEY_RED) }
            } else {
                null
            },
            onToggleMonitoring = { enabled -> onToggleCounterMonitoring(profile.key, enabled) },
            testTag = "preset_red_option",
            trailingActions = {
                CounterIntervalSelectorRow(
                    profile = profile,
                    accent = redAccent,
                    formatInterval = formatInterval,
                    onSelectInterval = { sec ->
                        onUpdateCounterConfig(
                            profile.key,
                            CounterConfig(
                                intervalSecondsOverride = sec,
                                alertCooldownSeconds = 0,
                                accentColorArgb = null,
                            ),
                        )
                    },
                )
            },
        )
    }

    flexProfile?.let { profile ->
        CounterSelectorRow(
            profile = profile,
            title = "فودافون فليكس",
            badgeText = "ثانوي",
            ruleSummary = buildRuleSummary(profile, prefs.intervalSeconds, formatInterval),
            accent = flexAccent,
            isPrimary = false,
            onClick = null,
            onToggleMonitoring = { enabled -> onToggleCounterMonitoring(profile.key, enabled) },
            testTag = "preset_flex_option",
            trailingActions = {
                CounterIntervalSelectorRow(
                    profile = profile,
                    accent = flexAccent,
                    formatInterval = formatInterval,
                    onSelectInterval = { sec ->
                        onUpdateCounterConfig(
                            profile.key,
                            CounterConfig(
                                intervalSecondsOverride = sec,
                                alertCooldownSeconds = 0,
                                accentColorArgb = null,
                            ),
                        )
                    },
                )
            },
        )
    }
}

private fun buildRuleSummary(
    profile: CounterProfile,
    globalIntervalSeconds: Int,
    formatInterval: (Int) -> String,
): String {
    val intervalStr = profile.config.intervalSecondsOverride?.let { formatInterval(it) }
        ?: formatInterval(globalIntervalSeconds)
    return "كل $intervalStr"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CounterIntervalSelectorRow(
    profile: CounterProfile,
    accent: Color,
    formatInterval: (Int) -> String,
    onSelectInterval: (Int) -> Unit,
) {
    val defaultInterval = MonitorTarget.AVAILABLE_INTERVALS_SECONDS.first()
    val selectedInterval = profile.config.intervalSecondsOverride
        ?.takeIf { it in MonitorTarget.AVAILABLE_INTERVALS_SECONDS }
        ?: defaultInterval

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
    ) {
        HorizontalDivider(color = accent.copy(alpha = 0.16f))
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.counter_config_interval),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = accent,
        )
        Spacer(modifier = Modifier.height(4.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            MonitorTarget.AVAILABLE_INTERVALS_SECONDS.forEach { sec ->
                val isSelected = selectedInterval == sec
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectInterval(sec) },
                    label = {
                        Text(
                            text = formatInterval(sec),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accent.copy(alpha = 0.20f),
                        selectedLabelColor = accent,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isSelected,
                        borderColor = accent.copy(alpha = 0.30f),
                        selectedBorderColor = accent,
                    ),
                    modifier = Modifier.testTag("counter_interval_${profile.key}_$sec"),
                )
            }
        }
    }
}

@Composable
private fun CounterSelectorRow(
    profile: CounterProfile,
    title: String,
    badgeText: String,
    ruleSummary: String,
    accent: Color,
    isPrimary: Boolean,
    onClick: (() -> Unit)?,
    onToggleMonitoring: (Boolean) -> Unit,
    testTag: String,
    trailingActions: (@Composable () -> Unit)? = null,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                }
            )
            .testTag(testTag),
        shape = MaterialTheme.shapes.medium,
        color = if (isPrimary) {
            accent.copy(alpha = 0.12f)
        } else {
            accent.copy(alpha = 0.06f)
        },
        border = BorderStroke(
            width = if (isPrimary) 1.5.dp else 1.dp,
            color = if (isPrimary) accent else accent.copy(alpha = 0.45f),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isPrimary) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "العداد الرئيسي والنشط دائماً",
                        tint = accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = AppIcons.Filled.SimCard,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = accent.copy(alpha = if (isPrimary) 0.16f else 0.12f),
                        ) {
                            Text(
                                text = badgeText,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                            )
                        }
                    }
                    Text(
                        text = "$ruleSummary • ${if (profile.isMonitoringEnabled) "مراقبة نشطة" else "مراقبة متوقفة"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (profile.isMonitoringEnabled) SignalEmerald else accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(
                    checked = profile.isMonitoringEnabled,
                    onCheckedChange = onToggleMonitoring,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = accent,
                    ),
                    modifier = Modifier
                        .semantics {
                            contentDescription = "تشغيل أو إيقاف مراقبة $title"
                        }
                        .testTag("counter_monitor_switch_${profile.key}"),
                )
            }

            if (trailingActions != null) {
                trailingActions()
            }
        }
    }
}
