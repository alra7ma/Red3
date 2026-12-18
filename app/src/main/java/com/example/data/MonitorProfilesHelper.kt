package com.example.data

import androidx.datastore.preferences.core.Preferences
import com.example.data.local.CustomCounterDao
import com.example.data.local.CustomCounterEntity
import com.example.data.local.MonitorSnapshotDao
import com.example.data.local.SettingsDataStore
import com.example.model.CounterConfig
import com.example.model.CounterProfile
import com.example.model.MonitorPreferences
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import kotlinx.coroutines.flow.first

internal class MonitorProfilesHelper(
    private val settingsStore: SettingsDataStore,
    private val snapshotDao: MonitorSnapshotDao,
    private val customCounterDao: CustomCounterDao?,
    private val getPreferences: suspend () -> MonitorPreferences,
    private val onStateChanged: () -> Unit,
) {
    fun buildCounterProfiles(
        rawPrefs: Preferences,
        prefs: MonitorPreferences,
        customList: List<CustomCounterEntity>,
    ): List<CounterProfile> {
        val configs = settingsStore.readCounterConfigs(rawPrefs)
        val red = CounterProfile(
            key = MonitorTarget.KEY_RED,
            preset = MonitorPreset.VODAFONE_RED,
            title = "أرقام فودافون ريد",
            shortTitle = "ريد",
            url = MonitorTarget.RED_URL,
            cssSelector = MonitorTarget.RED_COUNTER_SELECTOR,
            isBuiltIn = true,
            includeInParallel = true,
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
            isBuiltIn = true,
            includeInParallel = true,
            config = configs[MonitorTarget.KEY_FLEX] ?: CounterConfig(),
            stats = settingsStore.readCounterStats(rawPrefs, MonitorTarget.KEY_FLEX),
            isMonitoringEnabled = settingsStore.isCounterMonitoringEnabled(rawPrefs, MonitorTarget.KEY_FLEX),
        )
        val customs = if (customList.isNotEmpty()) {
            customList.map { entity ->
                CounterProfile(
                    key = entity.counterKey,
                    preset = MonitorPreset.CUSTOM,
                    title = entity.name,
                    shortTitle = entity.name,
                    url = entity.url,
                    cssSelector = entity.cssSelector,
                    isBuiltIn = false,
                    includeInParallel = true,
                    config = configs[entity.counterKey] ?: CounterConfig(),
                    stats = settingsStore.readCounterStats(rawPrefs, entity.counterKey),
                    isMonitoringEnabled = settingsStore.isCounterMonitoringEnabled(rawPrefs, entity.counterKey),
                )
            }
        } else {
            val legacy = settingsStore.readLegacyCustomTarget(rawPrefs)
            if (legacy != null || prefs.monitorPreset == MonitorPreset.CUSTOM) {
                listOf(
                    CounterProfile(
                        key = MonitorTarget.KEY_LEGACY_CUSTOM,
                        preset = MonitorPreset.CUSTOM,
                        title = "عداد مخصص",
                        shortTitle = "مخصص",
                        url = legacy?.first ?: MonitorTarget.RED_URL,
                        cssSelector = legacy?.second.orEmpty(),
                        isBuiltIn = false,
                        includeInParallel = true,
                        config = configs[MonitorTarget.KEY_LEGACY_CUSTOM] ?: CounterConfig(),
                        stats = settingsStore.readCounterStats(rawPrefs, MonitorTarget.KEY_LEGACY_CUSTOM),
                        isMonitoringEnabled = settingsStore.isCounterMonitoringEnabled(
                            rawPrefs,
                            MonitorTarget.KEY_LEGACY_CUSTOM,
                        ),
                    )
                )
            } else {
                emptyList()
            }
        }
        return listOf(red, flex) + customs
    }

    suspend fun ensureLegacyCustomMigrated() {
        val dao = customCounterDao ?: return
        val rawPrefs = settingsStore.rawDataFlow.first()
        if (settingsStore.isLegacyCustomMigrated(rawPrefs)) return
        if (dao.getAllOnce().isEmpty()) {
            val legacy = settingsStore.readLegacyCustomTarget(rawPrefs)
            if (legacy != null) {
                dao.insert(
                    CustomCounterEntity(
                        counterKey = MonitorTarget.KEY_LEGACY_CUSTOM,
                        name = "عداد مخصص",
                        url = legacy.first,
                        cssSelector = legacy.second,
                        includeInParallel = true,
                    )
                )
            }
        }
        settingsStore.markLegacyCustomMigrated()
    }

    suspend fun addCustomCounter(
        name: String,
        url: String,
        initialConfig: CounterConfig,
        selectAsActive: Boolean,
    ): String {
        val dao = customCounterDao
        val cleanName = name.trim().ifEmpty { "عداد مخصص" }
        val cleanUrl = url.trim()
        val newKey = "CUSTOM_${System.currentTimeMillis()}"
        if (!initialConfig.isDefault) {
            settingsStore.setCounterConfig(newKey, initialConfig)
        }
        if (dao != null) {
            dao.insert(
                CustomCounterEntity(
                    counterKey = newKey,
                    name = cleanName,
                    url = cleanUrl,
                    cssSelector = "",
                    includeInParallel = true,
                )
            )
            if (selectAsActive) {
                settingsStore.setActiveCounter(
                    preset = MonitorPreset.CUSTOM,
                    counterKey = newKey,
                    targetUrl = cleanUrl,
                    customSelector = "",
                )
            }
        } else {
            settingsStore.configureCustomTarget(cleanUrl, clearSelector = true)
        }
        onStateChanged()
        return newKey
    }

    suspend fun updateCustomCounterDetails(counterKey: String, name: String, url: String) {
        val dao = customCounterDao ?: return
        val existing = dao.getByKey(counterKey) ?: return
        val cleanName = name.trim().ifEmpty { existing.name }
        val cleanUrl = url.trim().ifEmpty { existing.url }
        val urlChanged = cleanUrl != existing.url
        val updated = existing.copy(
            name = cleanName,
            url = cleanUrl,
            cssSelector = if (urlChanged) "" else existing.cssSelector,
        )
        dao.update(updated)
        if (getPreferences().activeCounterKey == counterKey) {
            settingsStore.setActiveCounter(
                preset = MonitorPreset.CUSTOM,
                counterKey = counterKey,
                targetUrl = updated.url,
                customSelector = updated.cssSelector,
            )
        }
        onStateChanged()
    }

    suspend fun deleteCustomCounterWithBackup(counterKey: String): DeletedCustomCounterBackup? {
        val dao = customCounterDao ?: return null
        val entity = dao.getByKey(counterKey) ?: return null
        val rawPrefs = settingsStore.rawDataFlow.first()
        val activeKey = getPreferences().activeCounterKey
        val backup = DeletedCustomCounterBackup(
            entity = entity,
            config = settingsStore.readCounterConfigs(rawPrefs)[counterKey] ?: CounterConfig(),
            stats = settingsStore.readCounterStats(rawPrefs, counterKey),
            snapshots = snapshotDao.getAllByCounterKeyOnce(counterKey),
            wasActive = activeKey == counterKey,
        )

        dao.deleteByKey(counterKey)
        snapshotDao.clearByCounterKey(counterKey)
        settingsStore.resetStats(counterKey)
        settingsStore.removeCounterConfig(counterKey)
        if (activeKey == counterKey) {
            settingsStore.setActiveCounter(
                preset = MonitorPreset.VODAFONE_RED,
                counterKey = MonitorTarget.KEY_RED,
            )
        }
        onStateChanged()
        return backup
    }

    suspend fun restoreCustomCounterBackup(backup: DeletedCustomCounterBackup) {
        val dao = customCounterDao ?: return
        dao.insert(backup.entity)
        if (!backup.config.isDefault) {
            settingsStore.setCounterConfig(backup.entity.counterKey, backup.config)
        }
        settingsStore.restoreCounterStats(backup.entity.counterKey, backup.stats)
        backup.snapshots.forEach { snap ->
            snapshotDao.insertSnapshot(snap.copy(id = 0L))
        }
        if (backup.wasActive) {
            settingsStore.setActiveCounter(
                preset = MonitorPreset.CUSTOM,
                counterKey = backup.entity.counterKey,
                targetUrl = backup.entity.url,
                customSelector = backup.entity.cssSelector,
            )
        }
        onStateChanged()
    }
}
