package com.example.data

import com.example.BuildConfig
import com.example.data.local.MonitorSnapshotDao
import com.example.data.local.MonitorSnapshotEntity
import com.example.data.local.SettingsDataStore
import com.example.model.CounterConfig
import com.example.model.CounterProfile
import com.example.model.CounterStats
import com.example.model.MonitorPreferences
import com.example.model.MonitorTarget
import com.example.notifications.NotificationHelper
import com.example.util.BackupImportMode
import com.example.util.BackupImportSelection
import com.example.util.BackupSnapshot
import com.example.util.BackupSummary
import com.example.util.BackupVipSpecPreferences
import com.example.util.LocalBackupHelper
import com.example.util.LocalBackupPayload
import com.example.util.RawPreferenceValue
import com.example.vip.VipRunArchiveStore
import com.example.vip.VipSpecPreferences
import com.example.vip.VipSpecPreferencesStore
import com.example.vip.VipVaultStore
import kotlinx.coroutines.flow.first

internal class MonitorBackupHelper(
    private val snapshotDao: MonitorSnapshotDao,
    private val settingsStore: SettingsDataStore,
    private val notificationHelper: NotificationHelper,
    private val vipRunArchiveStore: VipRunArchiveStore?,
    private val vipVaultStore: VipVaultStore?,
    private val vipSpecPrefsStore: VipSpecPreferencesStore?,
    private val getPreferences: suspend () -> MonitorPreferences,
    private val getCounters: suspend () -> List<CounterProfile>,
    private val recalculateCounterChainAndStatsLocked: suspend (
        counterKey: String,
        currentStats: CounterStats,
        deletedTimestampMs: Long?,
    ) -> Unit,
    private val onStateChanged: () -> Unit,
) {
    private val supportedKeys = listOf(MonitorTarget.KEY_RED, MonitorTarget.KEY_FLEX)

    suspend fun hasExistingUserData(): Boolean {
        val rawPrefs = settingsStore.rawDataFlow.first()
        if (snapshotDao.getAllSnapshotsAscOnce().isNotEmpty()) return true
        if (vipVaultStore?.getAllOnce().orEmpty().isNotEmpty()) return true
        if (vipRunArchiveStore?.getAllOnce().orEmpty().isNotEmpty()) return true
        return supportedKeys.any { key ->
            settingsStore.readCounterStats(rawPrefs, key).hasAnyData()
        }
    }

    suspend fun exportLocalBackupJson(): String {
        val rawPrefs = settingsStore.rawDataFlow.first()
        val prefs = getPreferences()
        val allSnapshots = snapshotDao.getAllSnapshotsAscOnce()
            .filter { it.counterKey == MonitorTarget.KEY_RED || it.counterKey == MonitorTarget.KEY_FLEX }
        val backupSnapshots = allSnapshots.map { snap ->
            BackupSnapshot(
                monitorPreset = snap.monitorPreset,
                counterKey = snap.counterKey,
                timestampMs = snap.timestampMs,
                previousCount = snap.previousCount,
                currentCount = snap.currentCount,
                delta = snap.delta,
                direction = snap.direction,
                rawCounterText = snap.rawCounterText,
                extractionSource = snap.extractionSource,
                errorMessage = snap.errorMessage,
            )
        }

        val counterStats = buildMap {
            supportedKeys.forEach { key ->
                val stats = settingsStore.readCounterStats(rawPrefs, key)
                if (stats.hasAnyData()) put(key, stats)
            }
        }

        val rawMonitorPrefs = buildMap<String, RawPreferenceValue> {
            rawPrefs.asMap().forEach { (key, rawValue) ->
                val wrapped = when (rawValue) {
                    is Boolean -> RawPreferenceValue.BoolVal(rawValue)
                    is Int -> RawPreferenceValue.IntVal(rawValue)
                    is Long -> RawPreferenceValue.LongVal(rawValue)
                    is Float -> RawPreferenceValue.FloatVal(rawValue)
                    is Double -> RawPreferenceValue.DoubleVal(rawValue)
                    is String -> RawPreferenceValue.StringVal(rawValue)
                    is Set<*> -> RawPreferenceValue.StringSetVal(
                        rawValue.mapNotNull { it as? String }.toSet(),
                    )
                    else -> null
                }
                if (wrapped != null) put(key.name, wrapped)
            }
        }

        return LocalBackupHelper.serialize(
            prefs = prefs,
            counterConfigs = settingsStore.readCounterConfigs(rawPrefs),
            counterStats = counterStats,
            snapshots = backupSnapshots,
            quietPendingEvents = settingsStore.readQuietPendingEvents(rawPrefs),
            lastMorningSummaryDateKey = settingsStore.getLastMorningSummaryDateKey(rawPrefs),
            vipVaultEntries = vipVaultStore?.getAllOnce(),
            vipArchivedRuns = vipRunArchiveStore?.getAllOnce(),
            vipSpecPreferences = vipSpecPrefsStore?.readOnce()?.let { sp ->
                BackupVipSpecPreferences(
                    targetUrl = sp.targetUrl,
                    extractionMode = sp.extractionMode,
                    liteExtractionMode = sp.liteExtractionMode,
                )
            },
            monitoredCounterKeys = settingsStore.readMonitoredCounterKeys(rawPrefs),
            rawMonitorPreferences = rawMonitorPrefs,
            appPackage = BuildConfig.APPLICATION_ID,
            appVersionName = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE,
        )
    }

    suspend fun importLocalBackupPayloadLocked(
        payload: LocalBackupPayload,
        selection: BackupImportSelection,
    ): BackupSummary {
        val isMerge = selection.mode == BackupImportMode.MERGE
        val supportedSnapshots = payload.snapshots.filter {
            it.counterKey == MonitorTarget.KEY_RED || it.counterKey == MonitorTarget.KEY_FLEX
        }

        if (selection.includeSnapshotsAndStats && payload.isFullBackup) {
            if (!isMerge) {
                snapshotDao.replaceAllSnapshots(supportedSnapshots.map(::toSnapshotEntity))
            } else {
                val existingKeys = snapshotDao.getAllSnapshotsAscOnce().mapTo(HashSet()) { snap ->
                    "${snap.counterKey}|${snap.timestampMs}|${snap.currentCount}|${snap.direction.name}"
                }
                val touchedCounterKeys = LinkedHashSet<String>()
                for (snap in supportedSnapshots) {
                    val dedupeKey = "${snap.counterKey}|${snap.timestampMs}|${snap.currentCount}|${snap.direction.name}"
                    if (existingKeys.add(dedupeKey)) {
                        snapshotDao.insertSnapshot(toSnapshotEntity(snap))
                        touchedCounterKeys += snap.counterKey
                    }
                }
                settingsStore.applyRestoredSettings(
                    payload = payload,
                    restoreSettings = selection.includeSettings,
                    restoreStats = true,
                    mergeMode = true,
                )
                val rawAfter = settingsStore.rawDataFlow.first()
                touchedCounterKeys.forEach { key ->
                    recalculateCounterChainAndStatsLocked(
                        key,
                        settingsStore.readCounterStats(rawAfter, key),
                        null,
                    )
                }
            }
        }

        if (!(selection.includeSnapshotsAndStats && payload.isFullBackup && isMerge)) {
            settingsStore.applyRestoredSettings(
                payload = payload,
                restoreSettings = selection.includeSettings,
                restoreStats = selection.includeSnapshotsAndStats,
                mergeMode = isMerge,
            )
        }

        if (selection.includeSettings && !payload.isFullBackup) {
            val target = getCounters().firstOrNull { it.key == payload.activeCounterKey }
            if (target != null) {
                settingsStore.setActiveCounter(
                    preset = target.preset,
                    counterKey = target.key,
                )
            }
        }

        if (selection.includeVipData) {
            payload.vipVaultEntries?.let { entries ->
                vipVaultStore?.let { store ->
                    if (isMerge) {
                        store.replaceAll(
                            (store.getAllOnce() + entries)
                                .distinctBy { com.example.vip.normalizeVipSourceUrl(it.sourceUrl) to it.number }
                                .sortedByDescending { it.savedAtMs }
                        )
                    } else {
                        store.replaceAll(entries)
                    }
                }
            }
            payload.vipArchivedRuns?.let { runs ->
                vipRunArchiveStore?.let { store ->
                    if (isMerge) {
                        store.replaceAll(
                            (store.getAllOnce() + runs)
                                .distinctBy { it.id }
                                .sortedByDescending { it.timestampMs }
                        )
                    } else {
                        store.replaceAll(runs)
                    }
                }
            }
            payload.vipSpecPreferences?.let { sp ->
                vipSpecPrefsStore?.replaceAll(
                    VipSpecPreferences(
                        targetUrl = sp.targetUrl,
                        extractionMode = sp.extractionMode,
                        liteExtractionMode = sp.liteExtractionMode,
                    )
                )
            }
        }

        settingsStore.setNeedsAlertToneSelection(true)
        if (selection.includeSettings) {
            notificationHelper.createChannels(payload.alertToneUri)
        }
        onStateChanged()
        return payload.summarize()
    }

    suspend fun importMultipleBackupPayloadsLocked(
        payloads: List<LocalBackupPayload>,
        selection: BackupImportSelection,
    ): BackupSummary {
        if (payloads.isEmpty()) return BackupSummary(0, 0, 0, 0)
        val sorted = payloads.sortedBy { p ->
            p.exportedAtMs.takeIf { it > 0L }
                ?: p.snapshots.maxOfOrNull { it.timestampMs }
                ?: 0L
        }
        val latest = sorted.last()
        val isMerge = selection.mode == BackupImportMode.MERGE

        val batchUniqueSnapshots = ArrayList<BackupSnapshot>()
        val batchSnapshotKeys = HashSet<String>()
        sorted.forEach { p ->
            p.snapshots
                .filter { it.counterKey == MonitorTarget.KEY_RED || it.counterKey == MonitorTarget.KEY_FLEX }
                .forEach { snap ->
                    val dedupeKey = "${snap.counterKey}|${snap.timestampMs}|${snap.currentCount}|${snap.direction.name}"
                    if (batchSnapshotKeys.add(dedupeKey)) batchUniqueSnapshots += snap
                }
        }
        batchUniqueSnapshots.sortBy { it.timestampMs }

        val mergedCounterConfigs = LinkedHashMap<String, CounterConfig>()
        sorted.forEach { p -> p.counterConfigs.forEach { (k, cfg) -> mergedCounterConfigs[k] = cfg } }
        val latestWithMergedConfigs = latest.copy(counterConfigs = mergedCounterConfigs)

        val anyFullBackup = sorted.any { it.isFullBackup }
        if (selection.includeSnapshotsAndStats && anyFullBackup) {
            val touchedCounterKeys = LinkedHashSet<String>()
            if (!isMerge) {
                val entities = batchUniqueSnapshots.map { snap ->
                    touchedCounterKeys += snap.counterKey
                    toSnapshotEntity(snap)
                }
                snapshotDao.replaceAllSnapshots(entities)
                settingsStore.applyRestoredSettings(
                    payload = latestWithMergedConfigs,
                    restoreSettings = selection.includeSettings,
                    restoreStats = true,
                    mergeMode = false,
                )
            } else {
                val existingKeys = snapshotDao.getAllSnapshotsAscOnce().mapTo(HashSet()) { snap ->
                    "${snap.counterKey}|${snap.timestampMs}|${snap.currentCount}|${snap.direction.name}"
                }
                val toInsert = ArrayList<MonitorSnapshotEntity>()
                for (snap in batchUniqueSnapshots) {
                    val dedupeKey = "${snap.counterKey}|${snap.timestampMs}|${snap.currentCount}|${snap.direction.name}"
                    if (existingKeys.add(dedupeKey)) {
                        toInsert += toSnapshotEntity(snap)
                        touchedCounterKeys += snap.counterKey
                    }
                }
                if (toInsert.isNotEmpty()) {
                    toInsert.chunked(500).forEach { snapshotDao.insertSnapshots(it) }
                }
                sorted.forEach { p ->
                    settingsStore.applyRestoredSettings(
                        payload = p,
                        restoreSettings = false,
                        restoreStats = true,
                        mergeMode = true,
                    )
                }
                if (selection.includeSettings) {
                    settingsStore.applyRestoredSettings(
                        payload = latestWithMergedConfigs,
                        restoreSettings = true,
                        restoreStats = false,
                        mergeMode = true,
                    )
                }
            }

            val rawAfter = settingsStore.rawDataFlow.first()
            touchedCounterKeys.forEach { key ->
                recalculateCounterChainAndStatsLocked(
                    key,
                    settingsStore.readCounterStats(rawAfter, key),
                    null,
                )
            }
        } else {
            if (isMerge && selection.includeSnapshotsAndStats) {
                sorted.forEach { p ->
                    settingsStore.applyRestoredSettings(
                        payload = p,
                        restoreSettings = false,
                        restoreStats = true,
                        mergeMode = true,
                    )
                }
            }
            if (selection.includeSettings || (!isMerge && selection.includeSnapshotsAndStats)) {
                settingsStore.applyRestoredSettings(
                    payload = latestWithMergedConfigs,
                    restoreSettings = selection.includeSettings,
                    restoreStats = selection.includeSnapshotsAndStats && !isMerge,
                    mergeMode = isMerge,
                )
            }
        }

        if (selection.includeSettings && !latest.isFullBackup) {
            val target = getCounters().firstOrNull { it.key == latest.activeCounterKey }
            if (target != null) {
                settingsStore.setActiveCounter(
                    preset = target.preset,
                    counterKey = target.key,
                )
            }
        }

        val combinedVault = sorted
            .flatMap { it.vipVaultEntries.orEmpty() }
            .distinctBy { com.example.vip.normalizeVipSourceUrl(it.sourceUrl) to it.number }
            .sortedByDescending { it.savedAtMs }
        val combinedRuns = sorted
            .flatMap { it.vipArchivedRuns.orEmpty() }
            .distinctBy { it.id }
            .sortedByDescending { it.timestampMs }

        if (selection.includeVipData) {
            vipVaultStore?.let { store ->
                if (combinedVault.isNotEmpty() || (!isMerge && sorted.any { it.vipVaultEntries != null })) {
                    if (isMerge) {
                        store.replaceAll(
                            (store.getAllOnce() + combinedVault)
                                .distinctBy { com.example.vip.normalizeVipSourceUrl(it.sourceUrl) to it.number }
                                .sortedByDescending { it.savedAtMs }
                        )
                    } else {
                        store.replaceAll(combinedVault)
                    }
                }
            }
            vipRunArchiveStore?.let { store ->
                if (combinedRuns.isNotEmpty() || (!isMerge && sorted.any { it.vipArchivedRuns != null })) {
                    if (isMerge) {
                        store.replaceAll(
                            (store.getAllOnce() + combinedRuns)
                                .distinctBy { it.id }
                                .sortedByDescending { it.timestampMs }
                        )
                    } else {
                        store.replaceAll(combinedRuns)
                    }
                }
            }
            sorted.asReversed().firstNotNullOfOrNull { it.vipSpecPreferences }?.let { sp ->
                vipSpecPrefsStore?.replaceAll(
                    VipSpecPreferences(
                        targetUrl = sp.targetUrl,
                        extractionMode = sp.extractionMode,
                        liteExtractionMode = sp.liteExtractionMode,
                    )
                )
            }
        }

        settingsStore.setNeedsAlertToneSelection(true)
        if (selection.includeSettings) {
            notificationHelper.createChannels(latest.alertToneUri)
        }
        onStateChanged()

        val allStatsKeys = sorted.flatMapTo(LinkedHashSet()) { p ->
            p.counterStats.entries
                .filter { (_, s) -> s.hasAnyData() }
                .map { it.key }
        }
        return BackupSummary(
            snapshotsCount = batchUniqueSnapshots.size,
            statsCountersCount = allStatsKeys.size,
            vipVaultCount = combinedVault.size,
            vipArchivedRunsCount = combinedRuns.size,
        )
    }

    private fun toSnapshotEntity(snap: BackupSnapshot) = MonitorSnapshotEntity(
        monitorPreset = snap.monitorPreset,
        counterKey = snap.counterKey,
        timestampMs = snap.timestampMs,
        previousCount = snap.previousCount,
        currentCount = snap.currentCount,
        delta = snap.delta,
        direction = snap.direction,
        rawCounterText = snap.rawCounterText,
        extractionSource = snap.extractionSource,
        errorMessage = snap.errorMessage,
    )
}
