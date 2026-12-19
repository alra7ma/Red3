package com.example.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.icons.AppIcons

@Composable
fun SettingsBatteryBackupContent(
    countersCount: Int,
    totalSnapshotsCount: Int,
    isIgnoringBatteryOptimizations: Boolean,
    isBackgroundDataUnrestricted: Boolean,
    onRequestIgnoreBatteryOptimizations: () -> Unit,
    onRequestUnrestrictedData: () -> Unit,
    onOpenAppSettings: () -> Unit = {},
    isUnusedAppRestrictionsDisabled: Boolean = true,
    isUnusedAppRestrictionsSupported: Boolean = true,
    onRequestDisableUnusedAppRestrictions: () -> Unit = {},
    onExportLocalBackup: () -> Unit,
    onImportLocalBackup: () -> Unit,
) {
    // Battery & Unrestricted Data (each button on its own full-width row)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = AppIcons.Filled.BatteryChargingFull,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.settings_background_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilledTonalButton(
            onClick = onRequestIgnoreBatteryOptimizations,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("settings_battery_button"),
        ) {
            Icon(
                imageVector = AppIcons.Filled.BatteryChargingFull,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isIgnoringBatteryOptimizations) "البطارية غير مقيدة ✓" else "استثناء البطارية",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        OutlinedButton(
            onClick = onRequestUnrestrictedData,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("settings_data_unrestricted_button"),
        ) {
            Icon(
                imageVector = AppIcons.Filled.DataSaverOff,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isBackgroundDataUnrestricted) "بيانات غير مقيدة ✓" else "بيانات غير مقيدة",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        OutlinedButton(
            onClick = onOpenAppSettings,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("settings_open_app_settings_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.settings_open_app_settings),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (isUnusedAppRestrictionsSupported) {
            OutlinedButton(
                onClick = onRequestDisableUnusedAppRestrictions,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("settings_unused_app_restrictions_button"),
            ) {
                Icon(
                    imageVector = AppIcons.Filled.WarningAmber,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(
                        if (isUnusedAppRestrictionsDisabled) {
                            R.string.settings_unused_app_restrictions_done
                        } else {
                            R.string.settings_unused_app_restrictions
                        },
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    HorizontalDivider()

    // Full Local JSON Backup (Readings, Logs, Settings, VIP & Profiles)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = AppIcons.Filled.Backup,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "النسخ الاحتياطي الشامل",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
        ) {
            Text(
                text = "المتاح حالياً: $countersCount عداد • $totalSnapshotsCount سجل قراءة",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilledTonalButton(
            onClick = onExportLocalBackup,
            modifier = Modifier
                .weight(0.9f)
                .height(48.dp)
                .testTag("export_local_backup_button"),
        ) {
            Text(text = "تصدير", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        OutlinedButton(
            onClick = onImportLocalBackup,
            modifier = Modifier
                .weight(1.3f)
                .height(48.dp)
                .testTag("import_local_backup_button"),
        ) {
            Text(text = "استيراد عدة نسخ", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
