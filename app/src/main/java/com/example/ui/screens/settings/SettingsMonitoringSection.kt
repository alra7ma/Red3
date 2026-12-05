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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CounterProfile
import com.example.model.MonitorPreferences
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.model.SniperRule
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.CountFormatter
import com.example.util.IntervalDurationHelper
import com.example.util.IntervalUnit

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
    val focusManager = LocalFocusManager.current
    val initialDecomposed = remember(prefs.intervalSeconds) {
        IntervalDurationHelper.decomposeIntervalSeconds(prefs.intervalSeconds)
    }
    var customAmountText by rememberSaveable { mutableStateOf(initialDecomposed.first.toString()) }
    var selectedUnit by rememberSaveable { mutableStateOf(initialDecomposed.second) }

    LaunchedEffect(prefs.intervalSeconds) {
        val (amt, unit) = IntervalDurationHelper.decomposeIntervalSeconds(prefs.intervalSeconds)
        customAmountText = amt.toString()
        selectedUnit = unit
    }

    val parsedCustomSeconds = remember(customAmountText, selectedUnit) {
        IntervalDurationHelper.toValidatedIntervalSeconds(customAmountText, selectedUnit)
    }

    // Global Check Interval
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Text(
                text = formatInterval(prefs.intervalSeconds),
                modifier = Modifier
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("active_global_interval_badge"),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }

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

    // Custom numeric input box + seconds / minutes / hours / days unit options
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.settings_interval_custom_label),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                if (parsedCustomSeconds != null) {
                    Text(
                        text = "كل ${formatInterval(parsedCustomSeconds)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = customAmountText,
                        onValueChange = { raw ->
                            val normalized = IntervalDurationHelper.normalizeDigits(raw)
                            val digitsOnly = normalized.filter { it in '0'..'9' }.take(6)
                            customAmountText = digitsOnly
                        },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.settings_interval_number_hint),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        },
                        singleLine = true,
                        isError = customAmountText.isNotEmpty() && parsedCustomSeconds == null,
                        textStyle = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        ),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (parsedCustomSeconds != null) {
                                    focusManager.clearFocus()
                                    onSelectInterval(parsedCustomSeconds)
                                }
                            },
                        ),
                        modifier = Modifier
                            .width(88.dp)
                            .testTag("custom_interval_input"),
                    )
                }

                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IntervalUnit.entries.forEach { unit ->
                        val isSelected = selectedUnit == unit
                        Surface(
                            onClick = { selectedUnit = unit },
                            shape = MaterialTheme.shapes.small,
                            color = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("custom_interval_unit_${unit.name.lowercase()}"),
                        ) {
                            Text(
                                text = stringResource(unit.labelRes),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            if (customAmountText.isNotEmpty() && parsedCustomSeconds == null) {
                Text(
                    text = stringResource(R.string.settings_interval_invalid),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            FilledTonalButton(
                onClick = {
                    if (parsedCustomSeconds != null) {
                        focusManager.clearFocus()
                        onSelectInterval(parsedCustomSeconds)
                    }
                },
                enabled = parsedCustomSeconds != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("custom_interval_apply_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (parsedCustomSeconds != null) {
                        "${stringResource(R.string.settings_interval_apply)} (${formatInterval(parsedCustomSeconds)})"
                    } else {
                        stringResource(R.string.settings_interval_apply)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    HorizontalDivider()

    SettingSwitchRow(
        title = "مراقبة متوازية للعدادات",
        subtitle = "فحص عدة عدادات بالتوازي",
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
            title = "فودافون ريد",
            subtitle = null,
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
            title = "فودافون فليكس",
            subtitle = null,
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
        ?: formatInterval(globalIntervalSeconds)
    val minDeltaStr = CountFormatter.formatCount(profile.effectiveMinAlertDelta)
    val cdStr = if (profile.effectiveCooldownSeconds > 0) {
        " • تهدئة ${formatInterval(profile.effectiveCooldownSeconds)}"
    } else {
        ""
    }
    return "كل $intervalStr • ≥+$minDeltaStr$cdStr"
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
    subtitle: String?,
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
