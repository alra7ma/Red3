package com.example.ui.screens

import com.example.ui.icons.AppIcons
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppThemeMode
import com.example.model.AppThemePalette
import com.example.model.CounterAccentPalette
import com.example.model.CounterCategory
import com.example.model.CounterConfig
import com.example.model.CounterProfile
import com.example.model.FloatingOverlayConfig
import com.example.model.MonitorPreferences
import com.example.ui.components.CounterConfigDialog
import com.example.ui.screens.settings.SettingsAccordionCard
import com.example.ui.screens.settings.SettingsAlertsContent
import com.example.ui.screens.settings.SettingsAppearanceSystemContent
import com.example.ui.screens.settings.SettingsMonitoringContent
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalAmber

private enum class SettingsAccordionSection {
    MONITORING,
    ALERTS,
    SYSTEM,
}

@Composable
fun SettingsScreen(
    prefs: MonitorPreferences,
    counters: List<CounterProfile>,
    isIgnoringBatteryOptimizations: Boolean,
    isBackgroundDataUnrestricted: Boolean,
    hasOverlayPermission: Boolean,
    formatInterval: (Int) -> String,
    onFlashDropAlertChange: (Boolean) -> Unit,
    onAutoVipSnapshotChange: (Boolean) -> Unit,
    onPersistentNotificationChange: (Boolean) -> Unit,
    onQuietHoursEnabledChange: (Boolean) -> Unit,
    onQuietStartMinutesChange: (Int) -> Unit,
    onQuietEndMinutesChange: (Int) -> Unit,
    onMorningSummaryEnabledChange: (Boolean) -> Unit,
    onTestMorningSummary: () -> Unit,
    onVibrationChange: (Boolean) -> Unit,
    onSelectAlertTone: (uri: String, title: String) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onThemePaletteChange: (AppThemePalette) -> Unit,
    onRequestIgnoreBatteryOptimizations: () -> Unit,
    onRequestUnrestrictedData: () -> Unit,
    onFloatingOverlayChange: (Boolean) -> Unit,
    onFloatingOverlayConfigChange: (FloatingOverlayConfig) -> Unit = {},
    onRequestOverlayPermission: () -> Unit,
    onTestAlert: () -> Unit,
    onSelectCounter: (counterKey: String) -> Unit,
    onUpdateCounterConfig: (counterKey: String, config: CounterConfig) -> Unit,
    onAddCustomCounter: (name: String, url: String, initialConfig: CounterConfig) -> Unit,
    onUpdateCustomCounter: (counterKey: String, name: String, url: String) -> Unit,
    onDeleteCustomCounter: (counterKey: String) -> Unit,
    onOpenLivePickerForCounter: (counterKey: String) -> Unit,
    onClearCustomSelector: () -> Unit,
    onReplayOnboarding: () -> Unit,
    onExportLocalBackup: () -> Unit,
    onImportLocalBackup: () -> Unit,
    onImportMultipleLocalBackups: () -> Unit = {},
    totalSnapshotsCount: Int = 0,
    modifier: Modifier = Modifier,
) {
    var expandedSections by remember {
        mutableStateOf(setOf(SettingsAccordionSection.MONITORING))
    }

    fun toggleSection(section: SettingsAccordionSection) {
        expandedSections = if (section in expandedSections) {
            expandedSections - section
        } else {
            expandedSections + section
        }
    }

    var showAddCustomDialog by remember { mutableStateOf(false) }
    var editingCounter by remember { mutableStateOf<CounterProfile?>(null) }
    var configDialogCounter by remember { mutableStateOf<CounterProfile?>(null) }
    var dialogNameInput by remember { mutableStateOf("") }
    var dialogUrlInput by remember { mutableStateOf("") }
    var dialogError by remember { mutableStateOf<String?>(null) }

    val customCounters = remember(counters) { counters.filter { !it.isBuiltIn } }

    configDialogCounter?.let { targetCounter ->
        CounterConfigDialog(
            counter = targetCounter,
            formatInterval = formatInterval,
            onDismiss = { configDialogCounter = null },
            onSave = { updatedConfig -> onUpdateCounterConfig(targetCounter.key, updatedConfig) },
        )
    }

    if (showAddCustomDialog || editingCounter != null) {
        val isEditing = editingCounter != null
        AlertDialog(
            onDismissRequest = {
                showAddCustomDialog = false
                editingCounter = null
            },
            title = {
                Text(
                    text = if (isEditing) "تعديل العداد المخصص" else "إضافة عداد مخصص جديد",
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isEditing) {
                            "تعديل الاسم أو الرابط"
                        } else {
                            "أدخل اسم العداد ورابط الصفحة"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!isEditing) {
                        FilterChip(
                            selected = dialogUrlInput.trim() == "https://www.indexmundi.com/clocks/indicator/population/egypt",
                            onClick = {
                                dialogNameInput = "الساعة السكانية - مصر"
                                dialogUrlInput = "https://www.indexmundi.com/clocks/indicator/population/egypt"
                                dialogError = null
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = AppIcons.Filled.Bolt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = { Text("الساعة السكانية - مصر (IndexMundi)") },
                            modifier = Modifier.testTag("custom_preset_egypt_population_chip"),
                        )
                    }
                    OutlinedTextField(
                        value = dialogNameInput,
                        onValueChange = {
                            dialogNameInput = it
                            dialogError = null
                        },
                        label = { Text("اسم العداد") },
                        placeholder = { Text("مثلاً: الساعة السكانية - مصر") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_setup_name_input"),
                    )
                    OutlinedTextField(
                        value = dialogUrlInput,
                        onValueChange = {
                            dialogUrlInput = it
                            dialogError = null
                        },
                        label = { Text("رابط الصفحة") },
                        placeholder = { Text("https://www.indexmundi.com/clocks/indicator/population/egypt") },
                        isError = dialogError != null,
                        supportingText = dialogError?.let { err -> { Text(err) } },
                        singleLine = false,
                        maxLines = 4,
                        textStyle = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_setup_url_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val normalized = normalizeCustomHttpsUrl(dialogUrlInput)
                        val cleanName = dialogNameInput.trim()
                        if (cleanName.isEmpty()) {
                            dialogError = "يرجى إدخال اسم واضح للعداد"
                        } else if (normalized == null) {
                            dialogError = "يرجى إدخال رابط صحيح يبدأ بـ https://"
                        } else {
                            val targetEdit = editingCounter
                            showAddCustomDialog = false
                            editingCounter = null
                            if (targetEdit != null) {
                                onUpdateCustomCounter(targetEdit.key, cleanName, normalized)
                            } else {
                                val isPopulationClock = normalized.contains("indexmundi.com/clocks", ignoreCase = true) ||
                                    normalized.contains("population", ignoreCase = true)
                                val initialConfig = if (isPopulationClock) {
                                    CounterConfig(
                                        intervalSecondsOverride = 15,
                                        minAlertDelta = 1L,
                                        alertCooldownSeconds = 30,
                                        accentColorArgb = CounterAccentPalette.TEAL_ARGB,
                                        category = CounterCategory.POPULATION,
                                    )
                                } else {
                                    CounterConfig()
                                }
                                onAddCustomCounter(cleanName, normalized, initialConfig)
                            }
                        }
                    },
                    modifier = Modifier.testTag("custom_setup_next_button"),
                ) {
                    Text(if (isEditing) "حفظ التعديلات" else "التالي: تحديد العداد")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAddCustomDialog = false
                        editingCounter = null
                    },
                    modifier = Modifier.testTag("custom_setup_cancel_button"),
                ) {
                    Text("إلغاء")
                }
            },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SettingsAccordionCard(
                title = stringResource(R.string.settings_section_monitoring_title),
                subtitle = stringResource(R.string.settings_section_monitoring_sub),
                icon = AppIcons.Filled.Layers,
                expanded = SettingsAccordionSection.MONITORING in expandedSections,
                onToggleExpand = { toggleSection(SettingsAccordionSection.MONITORING) },
                sectionTag = "settings_section_monitoring",
                badgeText = "${counters.size} عدادات",
            ) {
                SettingsMonitoringContent(
                    prefs = prefs,
                    counters = counters,
                    customCounters = customCounters,
                    formatInterval = formatInterval,
                    onSelectCounter = onSelectCounter,
                    onOpenCounterConfig = { configDialogCounter = it },
                    onOpenLivePickerForCounter = onOpenLivePickerForCounter,
                    onEditCustomCounter = { custom ->
                        editingCounter = custom
                        dialogNameInput = custom.title
                        dialogUrlInput = custom.url
                        dialogError = null
                    },
                    onDeleteCustomCounter = onDeleteCustomCounter,
                    onClearCustomSelector = onClearCustomSelector,
                    onAddCustomCounterClick = {
                        editingCounter = null
                        dialogNameInput = "عداد مخصص ${customCounters.size + 1}"
                        dialogUrlInput = ""
                        dialogError = null
                        showAddCustomDialog = true
                    },
                )
            }
        }

        item {
            val alertsBadge = if (prefs.quietHoursEnabled) "كتم النوم" else null
            SettingsAccordionCard(
                title = stringResource(R.string.settings_section_alerts_title),
                subtitle = stringResource(R.string.settings_section_alerts_sub),
                icon = AppIcons.Filled.NotificationsActive,
                expanded = SettingsAccordionSection.ALERTS in expandedSections,
                onToggleExpand = { toggleSection(SettingsAccordionSection.ALERTS) },
                sectionTag = "settings_section_alerts",
                badgeText = alertsBadge,
                accentColor = if (prefs.quietHoursEnabled) SignalAmber else MaterialTheme.colorScheme.primary,
            ) {
                SettingsAlertsContent(
                    prefs = prefs,
                    onFlashDropAlertChange = onFlashDropAlertChange,
                    onAutoVipSnapshotChange = onAutoVipSnapshotChange,
                    onPersistentNotificationChange = onPersistentNotificationChange,
                    onQuietHoursEnabledChange = onQuietHoursEnabledChange,
                    onQuietStartMinutesChange = onQuietStartMinutesChange,
                    onQuietEndMinutesChange = onQuietEndMinutesChange,
                    onMorningSummaryEnabledChange = onMorningSummaryEnabledChange,
                    onTestMorningSummary = onTestMorningSummary,
                    onVibrationChange = onVibrationChange,
                    onSelectAlertTone = onSelectAlertTone,
                    onTestAlert = onTestAlert,
                )
            }
        }

        item {
            SettingsAccordionCard(
                title = stringResource(R.string.settings_section_system_title),
                subtitle = stringResource(R.string.settings_section_system_sub),
                icon = AppIcons.Filled.Tune,
                expanded = SettingsAccordionSection.SYSTEM in expandedSections,
                onToggleExpand = { toggleSection(SettingsAccordionSection.SYSTEM) },
                sectionTag = "settings_section_system",
                badgeText = if (prefs.floatingOverlayEnabled && hasOverlayPermission) "عائم نشط" else null,
            ) {
                SettingsAppearanceSystemContent(
                    prefs = prefs,
                    counters = counters,
                    totalSnapshotsCount = totalSnapshotsCount,
                    isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                    isBackgroundDataUnrestricted = isBackgroundDataUnrestricted,
                    hasOverlayPermission = hasOverlayPermission,
                    onThemeModeChange = onThemeModeChange,
                    onThemePaletteChange = onThemePaletteChange,
                    onRequestIgnoreBatteryOptimizations = onRequestIgnoreBatteryOptimizations,
                    onRequestUnrestrictedData = onRequestUnrestrictedData,
                    onFloatingOverlayChange = onFloatingOverlayChange,
                    onFloatingOverlayConfigChange = onFloatingOverlayConfigChange,
                    onRequestOverlayPermission = onRequestOverlayPermission,
                    onReplayOnboarding = onReplayOnboarding,
                    onExportLocalBackup = onExportLocalBackup,
                    onImportLocalBackup = onImportLocalBackup,
                    onImportMultipleLocalBackups = onImportMultipleLocalBackups,
                )
            }
        }
    }
}

private fun normalizeCustomHttpsUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val candidate = if (trimmed.contains("://")) trimmed else "https://$trimmed"
    if (!candidate.startsWith("https://")) return null
    val host = runCatching { Uri.parse(candidate).host }.getOrNull()
    return if (!host.isNullOrBlank() && host.contains('.')) candidate else null
}
