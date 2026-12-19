package com.example.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppThemeMode
import com.example.model.AppThemePalette
import com.example.model.MonitorPreferences
import com.example.ui.icons.AppIcons

@Composable
fun SettingsAppearanceSystemContent(
    prefs: MonitorPreferences,
    onThemeModeChange: (AppThemeMode) -> Unit,
    @Suppress("UNUSED_PARAMETER") onThemePaletteChange: (AppThemePalette) -> Unit,
) {
    // Theme Selector (palette is always locked to CARBON_DARK)
    SettingsSectionHeader(
        icon = AppIcons.Filled.Palette,
        title = "مظهر التطبيق",
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = prefs.themeMode == AppThemeMode.LIGHT,
                onClick = { onThemeModeChange(AppThemeMode.LIGHT) },
                shape = MaterialTheme.shapes.small,
                label = { Text("فاتح", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = {
                    Icon(
                        imageVector = AppIcons.Filled.LightMode,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("theme_light_chip"),
            )
            FilterChip(
                selected = prefs.themeMode == AppThemeMode.DARK,
                onClick = { onThemeModeChange(AppThemeMode.DARK) },
                shape = MaterialTheme.shapes.small,
                label = { Text("داكن", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = {
                    Icon(
                        imageVector = AppIcons.Filled.DarkMode,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("theme_dark_chip"),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = prefs.themeMode == AppThemeMode.OLED,
                onClick = { onThemeModeChange(AppThemeMode.OLED) },
                shape = MaterialTheme.shapes.small,
                label = { Text("أسود", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = {
                    Icon(
                        imageVector = AppIcons.Filled.Contrast,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("theme_oled_chip"),
            )
            FilterChip(
                selected = prefs.themeMode == AppThemeMode.SYSTEM,
                onClick = { onThemeModeChange(AppThemeMode.SYSTEM) },
                shape = MaterialTheme.shapes.small,
                label = { Text("النظام", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = {
                    Icon(
                        imageVector = AppIcons.Filled.BrightnessAuto,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("theme_system_chip"),
            )
        }
    }
}
