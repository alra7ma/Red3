package com.example.ui.screens.settings

import com.example.ui.icons.AppIcons
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.Role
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
import com.example.util.IntervalDurationHelper

@Composable
fun SettingsMonitoringContent(
    prefs: MonitorPreferences,
    counters: List<CounterProfile>,
    formatInterval: (Int) -> String,
    onSelectCounter: (counterKey: String) -> Unit,
    onUpdateCounterConfig: (counterKey: String, config: CounterConfig) -> Unit,
    onToggleCounterMonitoring: (counterKey: String, enabled: Boolean) -> Unit = { _, _ -> },
    onPersistentNotificationChange: (Boolean) -> Unit = {},
    hasOverlayPermission: Boolean = false,
    onFloatingOverlayChange: (Boolean) -> Unit = {},
    onRequestOverlayPermission: () -> Unit = {},
) {
    val redProfile = counters.firstOrNull { it.key == MonitorTarget.KEY_RED }
    val flexProfile = counters.firstOrNull { it.key == MonitorTarget.KEY_FLEX }
    val redAccent = Color(CounterAccentPalette.CRIMSON_ARGB)
    val flexAccent = Color(CounterAccentPalette.PURPLE_ARGB)

    redProfile?.let { profile ->
        CounterSelectorRow(
            profile = profile,
            title = "فودافون ريد",
            accent = redAccent,
            isPrimary = true,
            formatInterval = formatInterval,
            onClick = null,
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
                HorizontalDivider(
                    color = redAccent.copy(alpha = 0.16f),
                    modifier = Modifier.padding(top = 4.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.settings_persistent_notification),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                    )
                    Switch(
                        checked = prefs.showPersistentNotification,
                        onCheckedChange = onPersistentNotificationChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = redAccent,
                        ),
                        modifier = Modifier.testTag("switch_persistent_notification"),
                    )
                }
                HorizontalDivider(
                    color = redAccent.copy(alpha = 0.16f),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "العداد العائم",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                    )
                    Switch(
                        checked = prefs.floatingOverlayEnabled && hasOverlayPermission,
                        onCheckedChange = { wantEnabled ->
                            if (wantEnabled && !hasOverlayPermission) {
                                onRequestOverlayPermission()
                            } else {
                                onFloatingOverlayChange(wantEnabled)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = redAccent,
                        ),
                        modifier = Modifier.testTag("switch_floating_overlay"),
                    )
                }
            },
        )
    }

    flexProfile?.let { profile ->
        CounterSelectorRow(
            profile = profile,
            title = "فودافون فليكس",
            accent = flexAccent,
            isPrimary = false,
            formatInterval = formatInterval,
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

@Composable
private fun CounterIntervalSelectorRow(
    profile: CounterProfile,
    accent: Color,
    formatInterval: (Int) -> String,
    onSelectInterval: (Int) -> Unit,
) {
    val allowedIntervals = MonitorTarget.availableIntervalsFor(profile.key)
    val defaultInterval = allowedIntervals.first()
    val selectedInterval = profile.config.intervalSecondsOverride
        ?.takeIf { it in allowedIntervals }
        ?: defaultInterval

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
    ) {
        HorizontalDivider(color = accent.copy(alpha = 0.16f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            allowedIntervals.forEach { sec ->
                val isSelected = selectedInterval == sec
                val fullLabel = formatInterval(sec)
                val shortLabel = IntervalDurationHelper.formatCompactShort(sec)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onSelectInterval(sec) },
                        )
                        .semantics { contentDescription = fullLabel }
                        .testTag("counter_interval_${profile.key}_$sec"),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) accent.copy(alpha = 0.20f) else Color.Transparent,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) accent else accent.copy(alpha = 0.30f),
                        ),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = shortLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CounterSelectorRow(
    profile: CounterProfile,
    title: String,
    accent: Color,
    isPrimary: Boolean,
    formatInterval: (Int) -> String,
    onClick: (() -> Unit)?,
    onToggleMonitoring: (Boolean) -> Unit,
    testTag: String,
    trailingActions: (@Composable () -> Unit)? = null,
) {
    val allowedIntervals = MonitorTarget.availableIntervalsFor(profile.key)
    val selectedInterval = profile.config.intervalSecondsOverride
        ?.takeIf { it in allowedIntervals }
        ?: allowedIntervals.first()
    val intervalPrefix = stringResource(R.string.counter_config_interval)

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
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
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
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$intervalPrefix: ${formatInterval(selectedInterval)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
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
