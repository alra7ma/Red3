package com.example.data

import androidx.datastore.preferences.core.Preferences
import com.example.data.local.SettingsDataStore
import com.example.model.CounterConfig
import com.example.model.CounterProfile
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget

internal class MonitorProfilesHelper(
    private val settingsStore: SettingsDataStore,
) {
    fun buildCounterProfiles(rawPrefs: Preferences): List<CounterProfile> {
        val configs = settingsStore.readCounterConfigs(rawPrefs)
        val red = CounterProfile(
            key = MonitorTarget.KEY_RED,
            preset = MonitorPreset.VODAFONE_RED,
            title = "أرقام فودافون ريد",
            shortTitle = "ريد",
            url = MonitorTarget.RED_URL,
            cssSelector = MonitorTarget.RED_COUNTER_SELECTOR,
            config = configs[MonitorTarget.KEY_RED] ?: CounterConfig(),
            stats = settingsStore.readCounterStats(rawPrefs, MonitorTarget.KEY_RED),
            isMonitoringEnabled = settingsStore.isCounterMonitoringEnabled(rawPrefs, MonitorTarget.KEY_RED),
        )
        val flex = CounterProfile(
            key = MonitorTarget.KEY_FLEX,
            preset = MonitorPreset.VODAFONE_FLEX,
            title = "أرقام فودافون فليكس",
            shortTitle = "فليكس",
            url = MonitorTarget.FLEX_URL,
            cssSelector = "",
            config = configs[MonitorTarget.KEY_FLEX] ?: CounterConfig(),
            stats = settingsStore.readCounterStats(rawPrefs, MonitorTarget.KEY_FLEX),
            isMonitoringEnabled = settingsStore.isCounterMonitoringEnabled(rawPrefs, MonitorTarget.KEY_FLEX),
        )
        return listOf(red, flex)
    }
}
