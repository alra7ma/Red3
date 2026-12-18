package com.example.ui.screens.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.CounterProfile
import com.example.model.FloatingOverlayConfig
import com.example.model.MonitorPreferences
import com.example.ui.icons.AppIcons

@Composable
fun SettingsFloatingContent(
    prefs: MonitorPreferences,
    counters: List<CounterProfile> = emptyList(),
    hasOverlayPermission: Boolean,
    onFloatingOverlayChange: (Boolean) -> Unit,
    onFloatingOverlayConfigChange: (FloatingOverlayConfig) -> Unit = {},
    onRequestOverlayPermission: () -> Unit,
) {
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
}
