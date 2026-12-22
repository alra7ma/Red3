package com.example.ui.screens.settings

import androidx.compose.runtime.Composable
import com.example.model.CounterProfile
import com.example.model.FloatingOverlayConfig
import com.example.model.MonitorPreferences

@Composable
fun SettingsFloatingContent(
    prefs: MonitorPreferences,
    counters: List<CounterProfile> = emptyList(),
    onFloatingOverlayConfigChange: (FloatingOverlayConfig) -> Unit = {},
) {
    FloatingOverlayCustomizerCard(
        config = prefs.floatingOverlayConfig,
        counters = counters,
        activeCounterKey = prefs.activeCounterKey,
        activeCounterName = prefs.activeCounterName,
        onConfigChange = onFloatingOverlayConfigChange,
    )
}
