package com.example.ui.screens

import com.example.ui.icons.AppIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppThemeMode
import com.example.model.AppThemePalette
import com.example.model.CounterConfig
import com.example.model.CounterProfile
import com.example.model.FloatingOverlayConfig
import com.example.model.MonitorPreferences
import com.example.ui.components.CounterConfigDialog
import com.example.ui.components.CustomCounterEditDialog
import com.example.ui.screens.settings.SettingsAccordionCard
import com.example.ui.screens.settings.SettingsAlertsContent
import com.example.ui.screens.settings.SettingsAppearanceSystemContent
import com.example.ui.screens.settings.SettingsBatteryBackupContent
import com.example.ui.screens.settings.SettingsFloatingContent
import com.example.ui.screens.settings.SettingsMonitoringContent
import com.example.ui.theme.SignalAmber

private enum class SettingsAccordionSection {
    MONITORING,
    ALERTS,
    FLOATING,
    SYSTEM,
    BATTERY_BACKUP,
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
    onToggleCounterMonitoring: (counterKey: String, enabled: Boolean) -> Unit = { _, _ -> },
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
        val targetEdit = editingCounter
        CustomCounterEditDialog(
            isEditing = targetEdit != null,
            initialName = targetEdit?.title ?: "عداد مخصص ${customCounters.size + 1}",
            initialUrl = targetEdit?.url ?: "",
            onDismiss = {
                showAddCustomDialog = false
                editingCounter = null
            },
            onConfirm = { cleanName, normalizedUrl, initialConfig ->
                showAddCustomDialog = false
                editingCounter = null
                if (targetEdit != null) {
                    onUpdateCustomCounter(targetEdit.key, cleanName, normalizedUrl)
                } else {
                    onAddCustomCounter(cleanName, normalizedUrl, initialConfig)
                }
            },
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "settings_monitoring") {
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
                    },
                    onDeleteCustomCounter = onDeleteCustomCounter,
                    onClearCustomSelector = onClearCustomSelector,
                    onAddCustomCounterClick = {
                        editingCounter = null
                        showAddCustomDialog = true
                    },
                    onToggleCounterMonitoring = onToggleCounterMonitoring,
                )
            }
        }

        item(key = "settings_alerts") {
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

        item(key = "settings_floating") {
            val floatingActive = prefs.floatingOverlayEnabled && hasOverlayPermission
            SettingsAccordionCard(
                title = stringResource(R.string.settings_section_floating_title),
                subtitle = stringResource(R.string.settings_section_floating_sub),
                icon = AppIcons.Filled.PictureInPictureAlt,
                expanded = SettingsAccordionSection.FLOATING in expandedSections,
                onToggleExpand = { toggleSection(SettingsAccordionSection.FLOATING) },
                sectionTag = "settings_section_floating",
                badgeText = if (floatingActive) "نشط" else null,
            ) {
                SettingsFloatingContent(
                    prefs = prefs,
                    counters = counters,
                    hasOverlayPermission = hasOverlayPermission,
                    onFloatingOverlayChange = onFloatingOverlayChange,
                    onFloatingOverlayConfigChange = onFloatingOverlayConfigChange,
                    onRequestOverlayPermission = onRequestOverlayPermission,
                )
            }
        }

        item(key = "settings_system") {
            SettingsAccordionCard(
                title = stringResource(R.string.settings_section_system_title),
                subtitle = stringResource(R.string.settings_section_system_sub),
                icon = AppIcons.Filled.Palette,
                expanded = SettingsAccordionSection.SYSTEM in expandedSections,
                onToggleExpand = { toggleSection(SettingsAccordionSection.SYSTEM) },
                sectionTag = "settings_section_system",
            ) {
                SettingsAppearanceSystemContent(
                    prefs = prefs,
                    onThemeModeChange = onThemeModeChange,
                    onThemePaletteChange = onThemePaletteChange,
                    onReplayOnboarding = onReplayOnboarding,
                )
            }
        }

        item(key = "settings_battery_backup") {
            SettingsAccordionCard(
                title = stringResource(R.string.settings_section_battery_backup_title),
                subtitle = stringResource(R.string.settings_section_battery_backup_sub),
                icon = AppIcons.Filled.Backup,
                expanded = SettingsAccordionSection.BATTERY_BACKUP in expandedSections,
                onToggleExpand = { toggleSection(SettingsAccordionSection.BATTERY_BACKUP) },
                sectionTag = "settings_section_battery_backup",
            ) {
                SettingsBatteryBackupContent(
                    countersCount = counters.size,
                    totalSnapshotsCount = totalSnapshotsCount,
                    isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                    isBackgroundDataUnrestricted = isBackgroundDataUnrestricted,
                    onRequestIgnoreBatteryOptimizations = onRequestIgnoreBatteryOptimizations,
                    onRequestUnrestrictedData = onRequestUnrestrictedData,
                    onExportLocalBackup = onExportLocalBackup,
                    onImportLocalBackup = onImportLocalBackup,
                    onImportMultipleLocalBackups = onImportMultipleLocalBackups,
                )
            }
        }
    }
}
