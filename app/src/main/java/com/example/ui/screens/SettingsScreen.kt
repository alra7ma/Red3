package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.icons.AppIcons
import com.example.model.AppThemeMode
import com.example.model.AppThemePalette
import com.example.model.CounterConfig
import com.example.model.CounterProfile
import com.example.model.FloatingOverlayConfig
import com.example.model.MonitorPreferences
import com.example.ui.screens.settings.FloatingOverlayCustomizerCard
import com.example.ui.screens.settings.SettingsAlertsContent
import com.example.ui.screens.settings.SettingsAppearanceSystemContent
import com.example.ui.screens.settings.SettingsBatteryBackupContent
import com.example.ui.screens.settings.SettingsMonitoringContent
import com.example.ui.screens.settings.SettingsSectionCard
import com.example.ui.screens.settings.SettingsUsersContent
import kotlinx.coroutines.delay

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
    onOpenAppSettings: () -> Unit = {},
    isUnusedAppRestrictionsDisabled: Boolean = true,
    isUnusedAppRestrictionsSupported: Boolean = true,
    onRequestDisableUnusedAppRestrictions: () -> Unit = {},
    onFloatingOverlayChange: (Boolean) -> Unit,
    onFloatingOverlayConfigChange: (FloatingOverlayConfig) -> Unit = {},
    onRequestOverlayPermission: () -> Unit,
    onTestAlert: () -> Unit,
    onSelectCounter: (counterKey: String) -> Unit,
    onUpdateCounterConfig: (counterKey: String, config: CounterConfig) -> Unit,
    onReplayOnboarding: () -> Unit,
    onExportLocalBackup: () -> Unit,
    onImportLocalBackup: () -> Unit,
    onImportAllBackupsInFolder: (() -> Unit)? = null,
    backupFolderPath: String = com.example.util.BackupStorageHelper.BACKUP_FOLDER_DISPLAY_PATH,
    backupFolderStatusText: String? = null,
    isBackupFolderLinked: Boolean = false,
    onChangeBackupFolder: (() -> Unit)? = null,
    totalSnapshotsCount: Int = 0,
    onToggleCounterMonitoring: (counterKey: String, enabled: Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    var floatingHintToken by remember { mutableIntStateOf(0) }
    var showFloatingHint by remember { mutableStateOf(false) }

    LaunchedEffect(floatingHintToken) {
        if (floatingHintToken > 0) {
            showFloatingHint = true
            delay(3_000L)
            showFloatingHint = false
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("settings_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
        item(key = "settings_monitoring", contentType = "settings_section") {
            SettingsSectionCard(
                sectionTag = "settings_section_monitoring",
                contentPadding = PaddingValues(10.dp),
                verticalSpacing = 8.dp,
            ) {
                SettingsMonitoringContent(
                    prefs = prefs,
                    counters = counters,
                    formatInterval = formatInterval,
                    onSelectCounter = onSelectCounter,
                    onUpdateCounterConfig = onUpdateCounterConfig,
                    onToggleCounterMonitoring = onToggleCounterMonitoring,
                    onPersistentNotificationChange = onPersistentNotificationChange,
                    hasOverlayPermission = hasOverlayPermission,
                    onFloatingOverlayChange = { enabled ->
                        onFloatingOverlayChange(enabled)
                        if (enabled) {
                            floatingHintToken += 1
                        } else {
                            showFloatingHint = false
                        }
                    },
                    onRequestOverlayPermission = onRequestOverlayPermission,
                )
            }
        }

        item(key = "settings_system", contentType = "settings_section") {
            SettingsSectionCard(sectionTag = "settings_section_system") {
                SettingsAppearanceSystemContent(
                    prefs = prefs,
                    onThemeModeChange = onThemeModeChange,
                    onThemePaletteChange = onThemePaletteChange,
                )
            }
        }

        item(key = "settings_alerts", contentType = "settings_section") {
            SettingsSectionCard(sectionTag = "settings_section_alerts") {
                SettingsAlertsContent(
                    prefs = prefs,
                    onFlashDropAlertChange = onFlashDropAlertChange,
                    onAutoVipSnapshotChange = onAutoVipSnapshotChange,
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

        item(key = "settings_battery_backup", contentType = "settings_section") {
            SettingsSectionCard(sectionTag = "settings_section_battery_backup") {
                SettingsBatteryBackupContent(
                    countersCount = counters.size,
                    totalSnapshotsCount = totalSnapshotsCount,
                    isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                    isBackgroundDataUnrestricted = isBackgroundDataUnrestricted,
                    onRequestIgnoreBatteryOptimizations = onRequestIgnoreBatteryOptimizations,
                    onRequestUnrestrictedData = onRequestUnrestrictedData,
                    onOpenAppSettings = onOpenAppSettings,
                    isUnusedAppRestrictionsDisabled = isUnusedAppRestrictionsDisabled,
                    isUnusedAppRestrictionsSupported = isUnusedAppRestrictionsSupported,
                    onRequestDisableUnusedAppRestrictions = onRequestDisableUnusedAppRestrictions,
                    onExportLocalBackup = onExportLocalBackup,
                    onImportLocalBackup = onImportLocalBackup,
                    onImportAllBackupsInFolder = onImportAllBackupsInFolder,
                    backupFolderPath = backupFolderPath,
                    backupFolderStatusText = backupFolderStatusText,
                    isBackupFolderLinked = isBackupFolderLinked,
                    onChangeBackupFolder = onChangeBackupFolder,
                )
            }
        }

        item(key = "settings_users", contentType = "settings_section") {
            SettingsSectionCard(sectionTag = "settings_section_users") {
                SettingsUsersContent()
            }
        }

        item(key = "settings_replay_onboarding", contentType = "settings_action") {
            OutlinedButton(
                onClick = onReplayOnboarding,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("replay_onboarding_button"),
            ) {
                Icon(
                    imageVector = AppIcons.AutoMirrored.Filled.HelpOutline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.settings_replay_onboarding))
            }
        }
        }

        AnimatedVisibility(
            visible = showFloatingHint,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 520.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag("floating_overlay_hint_notice"),
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 8.dp,
                tonalElevation = 4.dp,
            ) {
                FloatingOverlayCustomizerCard(
                    config = prefs.floatingOverlayConfig,
                    counters = counters,
                    activeCounterKey = prefs.activeCounterKey,
                    activeCounterName = prefs.activeCounterName,
                    onConfigChange = onFloatingOverlayConfigChange,
                )
            }
        }
    }
}
