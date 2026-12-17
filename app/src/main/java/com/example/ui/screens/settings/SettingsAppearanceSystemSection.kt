package com.example.ui.screens.settings

import com.example.ui.icons.AppIcons
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppThemeMode
import com.example.model.AppThemePalette
import com.example.model.CounterProfile
import com.example.model.FloatingOverlayConfig
import com.example.model.MonitorPreferences

@Composable
fun SettingsAppearanceSystemContent(
    prefs: MonitorPreferences,
    counters: List<CounterProfile> = emptyList(),
    totalSnapshotsCount: Int = 0,
    isIgnoringBatteryOptimizations: Boolean,
    isBackgroundDataUnrestricted: Boolean,
    hasOverlayPermission: Boolean,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onThemePaletteChange: (AppThemePalette) -> Unit,
    onRequestIgnoreBatteryOptimizations: () -> Unit,
    onRequestUnrestrictedData: () -> Unit,
    onFloatingOverlayChange: (Boolean) -> Unit,
    onFloatingOverlayConfigChange: (FloatingOverlayConfig) -> Unit = {},
    onRequestOverlayPermission: () -> Unit,
    onReplayOnboarding: () -> Unit,
    onExportLocalBackup: () -> Unit,
    onImportLocalBackup: () -> Unit,
    onImportMultipleLocalBackups: () -> Unit = {},
) {
    // Theme Selector
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = AppIcons.Filled.Palette,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "مظهر التطبيق",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = prefs.themeMode == AppThemeMode.LIGHT,
            onClick = { onThemeModeChange(AppThemeMode.LIGHT) },
            label = { Text("فاتح", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = {
                Icon(imageVector = AppIcons.Filled.LightMode, contentDescription = null, modifier = Modifier.size(18.dp))
            },
            modifier = Modifier.weight(1f).testTag("theme_light_chip"),
        )
        FilterChip(
            selected = prefs.themeMode == AppThemeMode.DARK,
            onClick = { onThemeModeChange(AppThemeMode.DARK) },
            label = { Text("داكن", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = {
                Icon(imageVector = AppIcons.Filled.DarkMode, contentDescription = null, modifier = Modifier.size(18.dp))
            },
            modifier = Modifier.weight(1f).testTag("theme_dark_chip"),
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = prefs.themeMode == AppThemeMode.OLED,
            onClick = { onThemeModeChange(AppThemeMode.OLED) },
            label = { Text("OLED أسود", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = {
                Icon(imageVector = AppIcons.Filled.Contrast, contentDescription = null, modifier = Modifier.size(18.dp))
            },
            modifier = Modifier.weight(1f).testTag("theme_oled_chip"),
        )
        FilterChip(
            selected = prefs.themeMode == AppThemeMode.SYSTEM,
            onClick = { onThemeModeChange(AppThemeMode.SYSTEM) },
            label = { Text("النظام", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = {
                Icon(imageVector = AppIcons.Filled.BrightnessAuto, contentDescription = null, modifier = Modifier.size(18.dp))
            },
            modifier = Modifier.weight(1f).testTag("theme_system_chip"),
        )
    }

    Text(
        text = "استوديو الألوان الفاخرة",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 4.dp),
    )
    val paletteRows = AppThemePalette.entries.chunked(2)
    paletteRows.forEach { rowPalettes ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            rowPalettes.forEach { palette ->
                val selected = prefs.themePalette == palette
                val (swatch1, swatch2) = when (palette) {
                    AppThemePalette.GEMINI_SAPPHIRE -> Color(0xFF1A73E8) to Color(0xFF7C4DFF)
                    AppThemePalette.ROYAL_GOLD -> Color(0xFFD99B00) to Color(0xFF1A160B)
                    AppThemePalette.CARBON_DARK -> Color(0xFF00B86B) to Color(0xFF12171D)
                    AppThemePalette.CRYSTAL_DAY -> Color(0xFF0284C7) to Color(0xFFE6EFFD)
                }
                Card(
                    onClick = { onThemePaletteChange(palette) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("theme_palette_${palette.name}"),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        },
                    ),
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(swatch1),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(swatch2),
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "مفعّل",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        Text(
                            text = palette.arabicName,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = palette.description,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    HorizontalDivider()

    // Floating Overlay + Quick Tile
    SettingSwitchRow(
        title = "العداد العائم",
        subtitle = "عرض القراءة فوق التطبيقات",
        checked = prefs.floatingOverlayEnabled && hasOverlayPermission,
        onCheckedChange = { wantEnabled ->
            if (wantEnabled && !hasOverlayPermission) {
                onRequestOverlayPermission()
            } else {
                onFloatingOverlayChange(wantEnabled)
            }
        },
        testTag = "switch_floating_overlay",
    )

    if (!hasOverlayPermission) {
        OutlinedButton(
            onClick = onRequestOverlayPermission,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("grant_overlay_permission_button"),
        ) {
            Icon(
                imageVector = AppIcons.Filled.PictureInPictureAlt,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("منح إذن العائم")
        }
    }

    FloatingOverlayCustomizerCard(
        config = prefs.floatingOverlayConfig,
        counters = counters,
        activeCounterKey = prefs.activeCounterKey,
        activeCounterName = prefs.activeCounterName,
        onConfigChange = onFloatingOverlayConfigChange,
    )

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = AppIcons.Filled.Widgets,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "أضف زر «مراقب الأرقام» لشريط الإشعارات السريع.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    HorizontalDivider()

    // Battery & Unrestricted Data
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

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilledTonalButton(
            onClick = onRequestIgnoreBatteryOptimizations,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("settings_battery_button"),
        ) {
            Icon(imageVector = AppIcons.Filled.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(18.dp))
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
                .weight(1f)
                .height(48.dp)
                .testTag("settings_data_unrestricted_button"),
        ) {
            Icon(imageVector = AppIcons.Filled.DataSaverOff, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isBackgroundDataUnrestricted) "بيانات غير مقيدة ✓" else "بيانات غير مقيدة",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    OutlinedButton(
        onClick = onReplayOnboarding,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("replay_onboarding_button"),
    ) {
        Icon(imageVector = AppIcons.AutoMirrored.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(stringResource(R.string.settings_replay_onboarding))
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
            text = "النسخ الاحتياطي الشامل (JSON)",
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
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "يشمل تصدير واستيراد كل القراءات وسجلات التاريخ، العدادات المخصصة، أرقام الخزنة وجولات VIP، وكافة الإعدادات للاستكمال فوراً بعد إعادة التثبيت.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "المتاح حالياً: ${counters.size} عداد • $totalSnapshotsCount سجل قراءة",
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
                .weight(1f)
                .height(48.dp)
                .testTag("export_local_backup_button"),
        ) {
            Icon(imageVector = AppIcons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = "تصدير الكل", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        OutlinedButton(
            onClick = onImportLocalBackup,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("import_local_backup_button"),
        ) {
            Icon(imageVector = AppIcons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = "استيراد نسخة", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    FilledTonalButton(
        onClick = onImportMultipleLocalBackups,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("import_multiple_backups_button"),
    ) {
        Icon(imageVector = AppIcons.Filled.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "استيراد عدة نسخ دفعة واحدة",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
