package com.example.ui.screens.settings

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CounterProfile
import com.example.model.MonitorPreferences
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.model.SniperRule
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.CountFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsMonitoringContent(
    prefs: MonitorPreferences,
    counters: List<CounterProfile>,
    customCounters: List<CounterProfile>,
    formatInterval: (Int) -> String,
    onSelectInterval: (Int) -> Unit,
    onParallelMonitoringChange: (Boolean) -> Unit,
    onCounterParallelChange: (counterKey: String, enabled: Boolean) -> Unit,
    onSelectCounter: (counterKey: String) -> Unit,
    onOpenCounterConfig: (CounterProfile) -> Unit,
    onOpenSniperConfig: (CounterProfile) -> Unit,
    onOpenVipNumbers: (MonitorPreset) -> Unit,
    onOpenLivePickerForCounter: (counterKey: String) -> Unit,
    onEditCustomCounter: (CounterProfile) -> Unit,
    onDeleteCustomCounter: (counterKey: String) -> Unit,
    onClearCustomSelector: () -> Unit,
    onAddCustomCounterClick: () -> Unit,
) {
    // Global Check Interval
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Filled.Timer,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.settings_interval_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
    }
    Text(
        text = "الفترة الافتراضية للفحص التلقائي ما لم يحدد العداد فترة خاصة به.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MonitorTarget.AVAILABLE_INTERVALS_SECONDS.forEach { seconds ->
            FilterChip(
                selected = prefs.intervalSeconds == seconds,
                onClick = { onSelectInterval(seconds) },
                label = { Text(formatInterval(seconds)) },
                modifier = Modifier.testTag("interval_chip_$seconds"),
            )
        }
    }

    HorizontalDivider()

    SettingSwitchRow(
        title = "مراقبة عدة عدادات في نفس الوقت",
        subtitle = "فحص العدادات المحددة بالتوازي في الخلفية مع احترام فترة الفحص المستقلة لكل عداد",
        checked = prefs.parallelMonitoringEnabled,
        onCheckedChange = onParallelMonitoringChange,
        testTag = "switch_parallel_monitoring",
    )

    HorizontalDivider()

    val redProfile = counters.firstOrNull { it.key == MonitorTarget.KEY_RED }
    val flexProfile = counters.firstOrNull { it.key == MonitorTarget.KEY_FLEX }

    redProfile?.let { profile ->
        CounterSelectorRow(
            profile = profile,
            title = "مراقبة أرقام فودافون ريد",
            subtitle = "فحص عداد أرقام ريد تلقائياً",
            badgeText = sniperBadgeText(profile.sniperRule) ?: "الأساسي",
            countBadge = profile.stats.lastKnownCount?.let { CountFormatter.formatCount(it) },
            ruleSummary = buildRuleSummary(profile, prefs.intervalSeconds, formatInterval),
            selected = prefs.activeCounterKey == MonitorTarget.KEY_RED,
            showParallelCheckbox = prefs.parallelMonitoringEnabled,
            includedInParallel = profile.includeInParallel,
            onParallelToggle = { onCounterParallelChange(MonitorTarget.KEY_RED, it) },
            onClick = { onSelectCounter(MonitorTarget.KEY_RED) },
            testTag = "preset_red_option",
            trailingActions = {
                CounterQuickActionsRow(
                    profile = profile,
                    onConfigureCounter = { onOpenCounterConfig(profile) },
                    onConfigureSniper = { onOpenSniperConfig(profile) },
                )
                Spacer(modifier = Modifier.height(6.dp))
                FilledTonalButton(
                    onClick = { onOpenVipNumbers(MonitorPreset.VODAFONE_RED) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .testTag("settings_red_vip_numbers_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("الأرقام المميزة (ريد)")
                }
            },
        )
    }

    flexProfile?.let { profile ->
        CounterSelectorRow(
            profile = profile,
            title = "مراقبة أرقام فودافون فليكس",
            subtitle = "فحص عداد أرقام فليكس تلقائياً",
            badgeText = sniperBadgeText(profile.sniperRule),
            countBadge = profile.stats.lastKnownCount?.let { CountFormatter.formatCount(it) },
            ruleSummary = buildRuleSummary(profile, prefs.intervalSeconds, formatInterval),
            selected = prefs.activeCounterKey == MonitorTarget.KEY_FLEX,
            showParallelCheckbox = prefs.parallelMonitoringEnabled,
            includedInParallel = profile.includeInParallel,
            onParallelToggle = { onCounterParallelChange(MonitorTarget.KEY_FLEX, it) },
            onClick = { onSelectCounter(MonitorTarget.KEY_FLEX) },
            testTag = "preset_flex_option",
            trailingActions = {
                CounterQuickActionsRow(
                    profile = profile,
                    onConfigureCounter = { onOpenCounterConfig(profile) },
                    onConfigureSniper = { onOpenSniperConfig(profile) },
                )
                Spacer(modifier = Modifier.height(6.dp))
                FilledTonalButton(
                    onClick = { onOpenVipNumbers(MonitorPreset.VODAFONE_FLEX) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .testTag("settings_flex_vip_numbers_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("الأرقام المميزة (فليكس)")
                }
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
            val customBadge = sniperBadgeText(custom.sniperRule)
                ?: if (custom.cssSelector.isNotBlank()) "محدد" else null
            CounterSelectorRow(
                profile = custom,
                title = custom.title,
                subtitle = if (custom.cssSelector.isNotBlank()) {
                    "محدد باللمس • ${custom.url}"
                } else {
                    "اكتشاف تلقائي • ${custom.url}"
                },
                badgeText = customBadge,
                countBadge = custom.stats.lastKnownCount?.let { CountFormatter.formatCount(it) },
                ruleSummary = buildRuleSummary(custom, prefs.intervalSeconds, formatInterval),
                selected = isSelected,
                showParallelCheckbox = prefs.parallelMonitoringEnabled,
                includedInParallel = custom.includeInParallel,
                onParallelToggle = { onCounterParallelChange(custom.key, it) },
                onClick = { onSelectCounter(custom.key) },
                testTag = "custom_counter_option_${custom.key}",
                trailingActions = {
                    CounterQuickActionsRow(
                        profile = custom,
                        onConfigureCounter = { onOpenCounterConfig(custom) },
                        onConfigureSniper = { onOpenSniperConfig(custom) },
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
                                .height(42.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.TouchApp,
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
                                .height(42.dp)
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
        ?: "${formatInterval(globalIntervalSeconds)} (عام)"
    val minDeltaStr = CountFormatter.formatCount(profile.effectiveMinAlertDelta)
    val cdStr = if (profile.effectiveCooldownSeconds > 0) {
        " • تهدئة ${formatInterval(profile.effectiveCooldownSeconds)}"
    } else {
        ""
    }
    return "الفحص: $intervalStr • تنبيه ≥ +$minDeltaStr$cdStr"
}

private fun sniperBadgeText(rule: SniperRule?): String? {
    if (rule == null || !rule.enabled || !rule.hasCondition) return null
    val parts = buildList {
        rule.targetCount?.let { add("≥${CountFormatter.formatCount(it)}") }
        rule.minJumpDelta?.let { add("+${CountFormatter.formatCount(it)}") }
    }.joinToString(" • ")
    return "قناص $parts"
}

@Composable
private fun CounterQuickActionsRow(
    profile: CounterProfile,
    onConfigureCounter: () -> Unit,
    onConfigureSniper: () -> Unit,
) {
    val accent = Color(profile.effectiveAccentColorArgb)
    val sniperActive = profile.sniperRule.enabled && profile.sniperRule.hasCondition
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
                .weight(1f)
                .height(40.dp)
                .testTag("counter_config_button_${profile.key}"),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        ) {
            Icon(
                imageVector = Icons.Filled.Tune,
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

        OutlinedButton(
            onClick = onConfigureSniper,
            modifier = Modifier
                .weight(1f)
                .height(40.dp)
                .testTag("sniper_rule_button_${profile.key}"),
            border = BorderStroke(
                1.dp,
                if (sniperActive) accent.copy(alpha = 0.8f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
            ),
        ) {
            Icon(
                imageVector = Icons.Filled.GpsFixed,
                contentDescription = null,
                tint = if (sniperActive) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = if (sniperActive) "قناص مفعل" else "القناص",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (sniperActive) accent else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun CounterSelectorRow(
    profile: CounterProfile,
    title: String,
    subtitle: String,
    badgeText: String?,
    countBadge: String?,
    ruleSummary: String,
    selected: Boolean,
    showParallelCheckbox: Boolean,
    includedInParallel: Boolean,
    onParallelToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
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
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = ruleSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (!countBadge.isNullOrBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        Text(
                            text = countBadge,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }

                if (showParallelCheckbox) {
                    Checkbox(
                        checked = includedInParallel,
                        onCheckedChange = onParallelToggle,
                    )
                }
            }

            if (trailingActions != null) {
                trailingActions()
            }
        }
    }
}
