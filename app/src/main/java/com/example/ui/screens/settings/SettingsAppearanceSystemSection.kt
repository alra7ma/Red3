package com.example.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.model.AppThemeMode
import com.example.model.AppThemePalette
import com.example.model.MonitorPreferences
import com.example.ui.icons.AppIcons

@Composable
fun SettingsAppearanceSystemContent(
    prefs: MonitorPreferences,
    onThemeModeChange: (AppThemeMode) -> Unit,
    @Suppress("UNUSED_PARAMETER") onThemePaletteChange: (AppThemePalette) -> Unit,
    onReplayOnboarding: () -> Unit,
) {
    // Theme Selector (palette is always locked to CARBON_DARK)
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

    HorizontalDivider()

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
}
