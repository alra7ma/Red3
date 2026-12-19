package com.example.ui.screens.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.example.model.CounterProfile
import com.example.model.FloatingOverlayConfig
import com.example.model.MonitorPreferences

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
        Text(
            text = "إذا ظهرت القائمة العامة، اختر «عداد الأرقام» ثم فعّل «السماح بظهور التطبيق فوق التطبيقات الأخرى».",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    FloatingOverlayCustomizerCard(
        config = prefs.floatingOverlayConfig,
        counters = counters,
        activeCounterKey = prefs.activeCounterKey,
        activeCounterName = prefs.activeCounterName,
        onConfigChange = onFloatingOverlayConfigChange,
    )
}
