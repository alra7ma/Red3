package com.example.ui.screens.settings

import com.example.ui.icons.AppIcons
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.model.CounterProfile
import com.example.model.MonitorPreferences
import com.example.model.MonitorTarget

@Composable
fun SettingsMonitoringContent(
    prefs: MonitorPreferences,
    counters: List<CounterProfile>,
    customCounters: List<CounterProfile>,
    formatInterval: (Int) -> String,
    onSelectCounter: (counterKey: String) -> Unit,
    onOpenCounterConfig: (CounterProfile) -> Unit,
    onOpenLivePickerForCounter: (counterKey: String) -> Unit,
    onEditCustomCounter: (CounterProfile) -> Unit,
    onDeleteCustomCounter: (counterKey: String) -> Unit,
    onClearCustomSelector: () -> Unit,
    onAddCustomCounterClick: () -> Unit,
    onToggleCounterMonitoring: (counterKey: String, enabled: Boolean) -> Unit = { _, _ -> },
) {
    val redProfile = counters.firstOrNull { it.key == MonitorTarget.KEY_RED }
    val flexProfile = counters.firstOrNull { it.key == MonitorTarget.KEY_FLEX }

    redProfile?.let { profile ->
        CounterSelectorRow(
            profile = profile,
            title = "فودافون ريد",
            subtitle = null,
            badgeText = "الأساسي",
            ruleSummary = buildRuleSummary(profile, prefs.intervalSeconds, formatInterval),
            selected = prefs.activeCounterKey == MonitorTarget.KEY_RED,
            onClick = { onSelectCounter(MonitorTarget.KEY_RED) },
            onToggleMonitoring = { enabled -> onToggleCounterMonitoring(profile.key, enabled) },
            testTag = "preset_red_option",
            trailingActions = {
                CounterQuickActionsRow(
                    profile = profile,
                    onConfigureCounter = { onOpenCounterConfig(profile) },
                )
            },
        )
    }

    flexProfile?.let { profile ->
        CounterSelectorRow(
            profile = profile,
            title = "فودافون فليكس",
            subtitle = null,
            badgeText = null,
            ruleSummary = buildRuleSummary(profile, prefs.intervalSeconds, formatInterval),
            selected = prefs.activeCounterKey == MonitorTarget.KEY_FLEX,
            onClick = { onSelectCounter(MonitorTarget.KEY_FLEX) },
            onToggleMonitoring = { enabled -> onToggleCounterMonitoring(profile.key, enabled) },
            testTag = "preset_flex_option",
            trailingActions = {
                CounterQuickActionsRow(
                    profile = profile,
                    onConfigureCounter = { onOpenCounterConfig(profile) },
                )
            },
        )
    }

    if (customCounters.isNotEmpty()) {
        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
        Text(
            text = "العدادات المخصصة المحفوظة (${customCounters.size})",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )

        customCounters.forEach { custom ->
            val isSelected = prefs.activeCounterKey == custom.key
            val customBadge = if (custom.cssSelector.isNotBlank()) "محدد" else null
            CounterSelectorRow(
                profile = custom,
                title = custom.title,
                subtitle = if (custom.cssSelector.isNotBlank()) {
                    "محدد باللمس • ${custom.url}"
                } else {
                    "اكتشاف تلقائي • ${custom.url}"
                },
                badgeText = customBadge,
                ruleSummary = buildRuleSummary(custom, prefs.intervalSeconds, formatInterval),
                selected = isSelected,
                onClick = { onSelectCounter(custom.key) },
                onToggleMonitoring = { enabled -> onToggleCounterMonitoring(custom.key, enabled) },
                testTag = "custom_counter_option_${custom.key}",
                trailingActions = {
                    CounterQuickActionsRow(
                        profile = custom,
                        onConfigureCounter = { onOpenCounterConfig(custom) },
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { onOpenLivePickerForCounter(custom.key) },
                            modifier = Modifier
                                .weight(1.1f)
                                .height(48.dp),
                        ) {
                            Icon(
                                imageVector = AppIcons.Filled.TouchApp,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("تحديد", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { onEditCustomCounter(custom) }) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "تعديل ${custom.title}",
                            )
                        }
                        FilledTonalButton(
                            onClick = { onDeleteCustomCounter(custom.key) },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("settings_delete_custom_button_${custom.key}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "حذف ${custom.title}",
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("حذف", maxLines = 1)
                        }
                    }
                    if (isSelected && custom.cssSelector.isNotBlank()) {
                        TextButton(
                            onClick = onClearCustomSelector,
                            modifier = Modifier.testTag("clear_custom_selector_button"),
                        ) {
                            Text(stringResource(R.string.btn_reset_selector))
                        }
                    }
                },
            )
        }
    }

    Button(
        onClick = onAddCustomCounterClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("add_custom_counter_button"),
        shape = MaterialTheme.shapes.medium,
    ) {
        Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("إضافة عداد مخصص جديد")
    }
}

private fun buildRuleSummary(
    profile: CounterProfile,
    globalIntervalSeconds: Int,
    formatInterval: (Int) -> String,
): String {
    val intervalStr = profile.config.intervalSecondsOverride?.let { formatInterval(it) }
        ?: formatInterval(globalIntervalSeconds)
    val cdStr = if (profile.effectiveCooldownSeconds > 0) {
        " • تهدئة ${formatInterval(profile.effectiveCooldownSeconds)}"
    } else {
        ""
    }
    return "كل $intervalStr$cdStr"
}

@Composable
private fun CounterQuickActionsRow(
    profile: CounterProfile,
    onConfigureCounter: () -> Unit,
) {
    val accent = Color(profile.effectiveAccentColorArgb)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(
            onClick = onConfigureCounter,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("counter_config_button_${profile.key}"),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        ) {
            Icon(
                imageVector = AppIcons.Filled.Tune,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = "تخصيص",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CounterSelectorRow(
    profile: CounterProfile,
    title: String,
    subtitle: String?,
    badgeText: String?,
    ruleSummary: String,
    selected: Boolean,
    onClick: () -> Unit,
    onToggleMonitoring: (Boolean) -> Unit,
    testTag: String,
    trailingActions: (@Composable () -> Unit)? = null,
) {
    val accent = Color(profile.effectiveAccentColorArgb)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.RadioButton, onClick = onClick)
            .testTag(testTag),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) {
            accent.copy(alpha = 0.12f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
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
                RadioButton(
                    selected = selected,
                    onClick = null,
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = profile.effectiveCategory.iconVector(),
                        contentDescription = profile.effectiveCategory.label,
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
                        if (!badgeText.isNullOrBlank()) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = accent.copy(alpha = 0.14f),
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
                    }
                    if (!subtitle.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "$ruleSummary • ${if (profile.isMonitoringEnabled) "مراقبة نشطة" else "مراقبة متوقفة"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (profile.isMonitoringEnabled) com.example.ui.theme.SignalEmerald else accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(
                    checked = profile.isMonitoringEnabled,
                    onCheckedChange = onToggleMonitoring,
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
