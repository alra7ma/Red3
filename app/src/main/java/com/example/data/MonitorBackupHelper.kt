package com.example.data

import com.example.data.local.CustomCounterDao
import com.example.data.local.CustomCounterEntity
import com.example.data.local.MonitorSnapshotDao
import com.example.data.local.MonitorSnapshotEntity
import com.example.data.local.SettingsDataStore
import com.example.model.CounterConfig
import com.example.model.CounterProfile
import com.example.model.CounterStats
import com.example.model.MonitorPreferences
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.notifications.NotificationHelper
import com.example.util.BackupCustomCounter
import com.example.util.BackupImportMode
import com.example.util.BackupImportSelection
import com.example.util.BackupSnapshot
import com.example.util.BackupSummary
import com.example.util.BackupVipSpecPreferences
import com.example.util.LocalBackupHelper
import com.example.util.LocalBackupPayload
import com.example.vip.VipRunArchiveStore
import com.example.vip.VipSpecPreferences
import com.example.vip.VipSpecPreferencesStore
import com.example.vip.VipVaultStore
import kotlinx.coroutines.flow.first

internal class MonitorBackupHelper(
    private val snapshotDao: MonitorSnapshotDao,
    private val settingsStore: SettingsDataStore,
    private val notificationHelper: NotificationHelper,
    private val customCounterDao: CustomCounterDao?,
    private val vipRunArchiveStore: VipRunArchiveStore?,
    private val vipVaultStore: VipVaultStore?,
    private val vipSpecPrefsStore: VipSpecPreferencesStore?,
    private val ensureLegacyCustomMigrated: suspend () -> Unit,
    private val getPreferences: suspend () -> MonitorPreferences,
    private val getCounters: suspend () -> List<CounterProfile>,
    private val recalculateCounterChainAndStatsLocked: suspend (
        counterKey: String,
        currentStats: CounterStats,
        deletedTimestampMs: Long?,
    ) -> Unit,
    private val onStateChanged: () -> Unit,
) {
    suspend fun hasExistingUserData(): Boolean {
        val rawPrefs = settingsStore.rawDataFlow.first()
        if (customCounterDao?.getAllOnce().orEmpty().isNotEmpty()) return true
        if (snapshotDao.getAllSnapshotsAscOnce().isNotEmpty()) return true
        if (vipVaultStore?.getAllOnce().orEmpty().isNotEmpty()) return true
        if (vipRunArchiveStore?.getAllOnce().orEmpty().isNotEmpty()) return true
        val builtInKeys = listOf(MonitorTarget.KEY_RED, MonitorTarget.KEY_FLEX, MonitorTarget.KEY_LEGACY_CUSTOM)
        return builtInKeys.any { key ->
            val s = settingsStore.readCounterStats(rawPrefs, key)
            s.lastKnownCount != null || s.totalChecksCount > 0 || s.lastCheckTimestampMs != null
        }
    }

    suspend fun exportLocalBackupJson(): String {
        ensureLegacyCustomMigrated()
        val rawPrefs = settingsStore.rawDataFlow.first()
        val prefs = getPreferences()
        val customEntities = customCounterDao?.getAllOnce().orEmpty()
        val backupCustomCounters = customEntities.map {
            BackupCustomCounter(
                counterKey = it.counterKey,
                name = it.name,
                url = it.url,
                cssSelector = it.cssSelector,
                includeInParallel = it.includeInParallel,
                createdAtMs = it.createdAtMs,
            )
        }
        val allSnapshots = snapshotDao.getAllSnapshotsAscOnce()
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

        val allCounterKeys = buildSet {
            add(MonitorTarget.KEY_RED)
            add(MonitorTarget.KEY_FLEX)
            add(MonitorTarget.KEY_LEGACY_CUSTOM)
            customEntities.forEach { add(it.counterKey) }
            allSnapshots.forEach { add(it.counterKey) }
        }
        val counterStats = buildMap {
            allCounterKeys.forEach { key ->
                val stats = settingsStore.readCounterStats(rawPrefs, key)
                val hasData = stats.lastKnownCount != null ||
                    stats.previousCount != null ||
                    stats.lastCheckTimestampMs != null ||
                    stats.totalChecksCount > 0 ||
                    !stats.lastErrorMessage.isNullOrBlank()
                if (hasData) put(key, stats)
            }
        }

        return LocalBackupHelper.serialize(
            prefs = prefs,
            customCounters = backupCustomCounters,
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
        )
    }

    suspend fun importLocalBackupPayloadLocked(
        payload: LocalBackupPayload,
        selection: BackupImportSelection,
    ): BackupSummary {
        val isMerge = selection.mode == BackupImportMode.MERGE
        val dao = customCounterDao

        if (selection.includeCustomCounters && dao != null) {
            if (!isMerge && payload.isFullBackup) {
                dao.replaceAll(payload.customCounters.map(::toCustomCounterEntity))
            } else {
                payload.customCounters.forEach { backup ->
                    val existing = dao.getByKey(backup.counterKey)
                    val entity = toCustomCounterEntity(backup)
                    if (existing == null) {
                        dao.insert(entity)
                    } else if (!isMerge) {
                        dao.update(entity)
                    }
                }
            }
        }

        if (selection.includeSnapshotsAndStats && payload.isFullBackup) {
            if (!isMerge) {
                snapshotDao.replaceAllSnapshots(payload.snapshots.map(::toSnapshotEntity))
            } else {
                val existingKeys = snapshotDao.getAllSnapshotsAscOnce().mapTo(HashSet()) { snap ->
                    "${snap.counterKey}|${snap.timestampMs}|${snap.currentCount}|${snap.direction.name}"
                }
                val touchedCounterKeys = LinkedHashSet<String>()
                for (snap in payload.snapshots) {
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
                    targetUrl = if (target.preset == MonitorPreset.CUSTOM) target.url else null,
                    customSelector = if (target.preset == MonitorPreset.CUSTOM) target.cssSelector else null,
                )
            }
        }

        if (selection.includeVipData) {
            payload.vipVaultEntries?.let { entries ->
                vipVaultStore?.let { store ->
                    if (isMerge) {
                        store.replaceAll(
                            (store.getAllOnce() + entries)
                                .distinctBy { it.number }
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
        if (payloads.isEmpty()) return BackupSummary(0, 0, 0, 0, 0)
        val sorted = payloads.sortedBy { p ->
            p.exportedAtMs.takeIf { it > 0L }
                ?: p.snapshots.maxOfOrNull { it.timestampMs }
                ?: 0L
        }
        val latest = sorted.last()
        val isMerge = selection.mode == BackupImportMode.MERGE
        val dao = customCounterDao

        val mergedCustomByKey = LinkedHashMap<String, BackupCustomCounter>()
        sorted.forEach { p -> p.customCounters.forEach { c -> mergedCustomByKey[c.counterKey] = c } }

        if (selection.includeCustomCounters && dao != null) {
            if (!isMerge && sorted.any { it.isFullBackup }) {
                dao.replaceAll(mergedCustomByKey.values.map(::toCustomCounterEntity))
            } else {
                mergedCustomByKey.values.forEach { backup ->
                    val existing = dao.getByKey(backup.counterKey)
                    val entity = toCustomCounterEntity(backup)
                    if (existing == null) dao.insert(entity) else if (!isMerge) dao.update(entity)
                }
            }
        }

        val batchUniqueSnapshots = ArrayList<BackupSnapshot>()
        val batchSnapshotKeys = HashSet<String>()
        sorted.forEach { p ->
            p.snapshots.forEach { snap ->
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
                    targetUrl = if (target.preset == MonitorPreset.CUSTOM) target.url else null,
                    customSelector = if (target.preset == MonitorPreset.CUSTOM) target.cssSelector else null,
                )
            }
        }

        val combinedVault = sorted
            .flatMap { it.vipVaultEntries.orEmpty() }
            .distinctBy { it.number }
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
                                .distinctBy { it.number }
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

        if (selection.includeSettings) {
            notificationHelper.createChannels(latest.alertToneUri)
        }
        onStateChanged()

        val allStatsKeys = sorted.flatMapTo(LinkedHashSet()) { p ->
            p.counterStats.entries
                .filter { (_, s) -> s.lastKnownCount != null || s.totalChecksCount > 0 || s.lastCheckTimestampMs != null }
                .map { it.key }
        }
        return BackupSummary(
            customCountersCount = mergedCustomByKey.size,
            snapshotsCount = batchUniqueSnapshots.size,
            statsCountersCount = allStatsKeys.size,
            vipVaultCount = combinedVault.size,
            vipArchivedRunsCount = combinedRuns.size,
        )
    }

    private fun toCustomCounterEntity(backup: BackupCustomCounter) = CustomCounterEntity(
        counterKey = backup.counterKey,
        name = backup.name,
        url = backup.url,
        cssSelector = backup.cssSelector,
        includeInParallel = backup.includeInParallel,
        createdAtMs = backup.createdAtMs,
    )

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
