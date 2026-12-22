package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.RedCounterApp
import com.example.data.MonitorRepository
import com.example.data.local.MonitorSnapshotEntity
import com.example.model.AppThemeMode
import com.example.model.AppThemePalette
import com.example.model.CounterConfig
import com.example.model.CounterProfile
import com.example.model.LiveMonitorRuntimeState
import com.example.model.MonitorPreferences
import com.example.model.MonitorTarget
import com.example.service.FloatingCounterOverlayService
import com.example.service.RedMonitorService
import com.example.util.BackupImportMode
import com.example.util.BackupImportSelection
import com.example.util.BackupSummary
import com.example.util.LocalBackupHelper
import com.example.util.LocalBackupPayload
import com.example.util.QuietHoursHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PendingBackupPreview(
    val payload: LocalBackupPayload,
    val summary: BackupSummary,
    val hasExistingData: Boolean,
)

data class PendingBatchBackupItem(
    val fileName: String,
    val payload: LocalBackupPayload,
    val summary: BackupSummary,
)

data class PendingBatchBackupPreview(
    val items: List<PendingBatchBackupItem>,
    val invalidFileNames: List<String>,
    val uniqueSnapshotsCount: Int,
    val uniqueVipVaultCount: Int,
    val uniqueVipRunsCount: Int,
    val uniqueReserveUsersCount: Int = 0,
    val hasReserveUsersPin: Boolean = false,
    val hasExistingData: Boolean,
)

data class MonitorUiState(
    val prefs: MonitorPreferences = MonitorPreferences(),
    val runtime: LiveMonitorRuntimeState = LiveMonitorRuntimeState(),
    val counters: List<CounterProfile> = emptyList(),
    val history: List<MonitorSnapshotEntity> = emptyList(),
    val allHistory: List<MonitorSnapshotEntity> = emptyList(),
    val chartPoints: List<MonitorSnapshotEntity> = emptyList(),
    val decreasedSinceLastSuddenIncrease: Long? = null,
    val unchangedCount: Int = 0,
    val errorCount: Int = 0,
    val smallIncreasesCount: Int = 0,
    val firstValidTimestampMs: Long? = null,
    val lastCompletedCheckTimestampMs: Long? = null,
    val pendingBackupPreview: PendingBackupPreview? = null,
    val pendingBatchBackupPreview: PendingBatchBackupPreview? = null,
)

class MonitorViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as RedCounterApp
    private val repository: MonitorRepository = app.container.repository

    @Volatile
    private var lastOpenCheckTriggerMs: Long = 0L

    private val _pendingBackupPreview = MutableStateFlow<PendingBackupPreview?>(null)
    private val _pendingBatchBackupPreview = MutableStateFlow<PendingBatchBackupPreview?>(null)

    private val baseFlow = combine(
        repository.prefsAndCountersFlow,
        repository.runtimeState,
        _pendingBackupPreview,
        _pendingBatchBackupPreview,
    ) { (prefs, counters), runtime, pendingBackup, pendingBatchBackup ->
        BaseStateBundle(prefs, runtime, counters, pendingBackup, pendingBatchBackup)
    }

    private data class BaseStateBundle(
        val prefs: MonitorPreferences,
        val runtime: LiveMonitorRuntimeState,
        val counters: List<CounterProfile>,
        val pendingBackupPreview: PendingBackupPreview?,
        val pendingBatchBackupPreview: PendingBatchBackupPreview?,
    )

    val uiState: StateFlow<MonitorUiState> = combine(
        baseFlow,
        repository.snapshotsFlow,
        repository.allSnapshotsFlow,
        repository.chartSeriesFlow,
        repository.activeCounterMetricsFlow,
    ) { base, history, allHistory, chart, metrics ->
        MonitorUiState(
            prefs = base.prefs,
            runtime = base.runtime,
            counters = base.counters,
            history = history,
            allHistory = allHistory,
            chartPoints = chart,
            decreasedSinceLastSuddenIncrease = metrics.decreasedSinceLastSuddenIncrease,
            unchangedCount = metrics.unchangedCount,
            errorCount = metrics.errorCount,
            smallIncreasesCount = metrics.smallIncreasesCount,
            firstValidTimestampMs = metrics.firstValidTimestampMs,
            lastCompletedCheckTimestampMs = metrics.lastCompletedCheckTimestampMs,
            pendingBackupPreview = base.pendingBackupPreview,
            pendingBatchBackupPreview = base.pendingBatchBackupPreview,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MonitorUiState(),
    )

    fun startMonitoring(counterKey: String? = null) {
        val state = uiState.value
        val targetKey = counterKey ?: state.prefs.activeCounterKey
        viewModelScope.launch {
            repository.setCounterMonitoringEnabled(targetKey, true)
            repository.setServiceRunning(true)
            RedMonitorService.start(
                context = app,
                showPersistentNotification = state.prefs.showPersistentNotification,
                counterKey = targetKey,
            )
        }
    }

    fun stopMonitoring(counterKey: String? = null) {
        val state = uiState.value
        val targetKey = counterKey ?: state.prefs.activeCounterKey
        viewModelScope.launch {
            repository.setCounterMonitoringEnabled(targetKey, false)
            val remaining = repository.getCountersSnapshot().filter { it.isMonitoringEnabled }
            if (remaining.isEmpty()) {
                repository.setServiceRunning(false)
                RedMonitorService.cancelWatchdog(app)
                RedMonitorService.stop(app)
                app.container.notificationHelper.cancelServiceStatusNotification()
            } else {
                val prefs = repository.preferencesFlow.first()
                if (repository.runtimeState.value.isServiceRunning) {
                    RedMonitorService.stopCounter(
                        context = app,
                        counterKey = targetKey,
                        showPersistentNotification = prefs.showPersistentNotification,
                    )
                } else {
                    app.container.notificationHelper.cancelCounterStatusNotification(targetKey)
                }
            }
        }
    }

    fun setCounterMonitoringEnabled(counterKey: String, enabled: Boolean) {
        if (enabled) {
            startMonitoring(counterKey)
        } else {
            stopMonitoring(counterKey)
        }
    }

    fun ensureServiceRunningIfEnabled() {
        val state = uiState.value
        val anyEnabled = state.prefs.anyMonitoringEnabled || state.counters.any { it.isMonitoringEnabled }
        val redEnabled = state.counters.any {
            it.isMonitoringEnabled && it.key == com.example.model.MonitorTarget.KEY_RED
        }
        if (anyEnabled && !state.runtime.isServiceRunning) {
            RedMonitorService.start(app, state.prefs.showPersistentNotification && redEnabled)
        }
    }

    fun checkNow() {
        val state = uiState.value
        val targetKey = state.prefs.activeCounterKey
        if (state.runtime.isServiceRunning) {
            RedMonitorService.triggerImmediateCheck(
                context = app,
                showPersistentNotification = state.prefs.showPersistentNotification,
                counterKey = targetKey,
            )
        } else {
            viewModelScope.launch {
                repository.performCounterCheck(targetCounterKey = targetKey)
            }
        }
    }

    fun checkOnAppOpen() {
        val now = System.currentTimeMillis()
        if (now - lastOpenCheckTriggerMs < 10_000L) return
        lastOpenCheckTriggerMs = now
        viewModelScope.launch {
            val runtime = repository.runtimeState.value
            val prefs = repository.preferencesFlow.first()
            if (prefs.floatingOverlayEnabled && FloatingCounterOverlayService.canDrawOverlays(app)) {
                FloatingCounterOverlayService.startIfPermitted(app)
            }
            if (runtime.isCounterChecking(prefs.activeCounterKey) || runtime.isCheckingNow) return@launch
            val lastCheck = prefs.lastCheckTimestampMs
            if (lastCheck != null && System.currentTimeMillis() - lastCheck < 5_000L) return@launch

            if (runtime.isServiceRunning) {
                RedMonitorService.triggerImmediateCheck(
                    context = app,
                    showPersistentNotification = prefs.showPersistentNotification,
                    counterKey = prefs.activeCounterKey,
                )
            } else {
                repository.performCounterCheck(forceSingleActiveOnly = true)
            }
        }
    }

    fun onLivePageReading(totalCount: Long, rawText: String, source: String) {
        if (totalCount <= 0L) return
        viewModelScope.launch {
            repository.recordLivePageReading(totalCount, rawText, source)
        }
    }

    fun selectCounter(counterKey: String, onSelected: () -> Unit = {}) {
        viewModelScope.launch {
            repository.selectCounter(counterKey)
            onSelected()
        }
    }

    fun updateCounterConfig(counterKey: String, config: CounterConfig) {
        viewModelScope.launch {
            repository.setCounterConfig(counterKey, config)
        }
    }

    fun setFloatingOverlayEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && !FloatingCounterOverlayService.canDrawOverlays(app)) {
                return@launch
            }
            repository.setFloatingOverlayEnabled(enabled)
            if (enabled) {
                FloatingCounterOverlayService.startIfPermitted(app)
            } else {
                FloatingCounterOverlayService.stop(app)
            }
        }
    }

    fun updateFloatingOverlayConfig(config: com.example.model.FloatingOverlayConfig) {
        viewModelScope.launch {
            repository.setFloatingOverlayConfig(config)
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            repository.setHasCompletedOnboarding(true)
        }
    }

    fun replayOnboarding() {
        viewModelScope.launch {
            repository.setHasCompletedOnboarding(false)
        }
    }

    suspend fun exportLocalBackupJson(): String = repository.exportLocalBackupJson()

    suspend fun hasExistingUserData(): Boolean = repository.hasExistingUserData()

    suspend fun tryAutoRestoreFromJson(jsonText: String): Boolean {
        val payload = LocalBackupHelper.parse(jsonText) ?: return false
        return runCatching {
            repository.importLocalBackupPayload(
                payload = payload,
                selection = BackupImportSelection(
                    mode = BackupImportMode.REPLACE,
                    includeSettings = true,
                    includeSnapshotsAndStats = true,
                    includeVipData = true,
                    includeReserveUsers = true,
                ),
            )
            syncPostBackupImportServices()
            true
        }.getOrDefault(false)
    }

    fun prepareBackupImport(jsonText: String) {
        viewModelScope.launch {
            val payload = repository.parseBackupPreview(jsonText)
            if (payload == null) {
                return@launch
            }
            val hasExisting = repository.hasExistingUserData()
            _pendingBackupPreview.value = PendingBackupPreview(
                payload = payload,
                summary = payload.summarize(),
                hasExistingData = hasExisting,
            )
        }
    }

    fun dismissBackupImport() {
        _pendingBackupPreview.value = null
    }

    fun confirmBackupImport(selection: BackupImportSelection) {
        val preview = _pendingBackupPreview.value ?: return
        if (!selection.hasAnySelected) return
        _pendingBackupPreview.value = null
        viewModelScope.launch {
            repository.importLocalBackupPayload(preview.payload, selection)
            syncPostBackupImportServices()
        }
    }

    fun prepareMultipleBackupImports(
        files: List<Pair<String, String>>,
        onNoValidFiles: (() -> Unit)? = null,
    ) {
        if (files.isEmpty()) {
            onNoValidFiles?.invoke()
            return
        }
        viewModelScope.launch {
            val validItems = ArrayList<PendingBatchBackupItem>()
            val invalidNames = ArrayList<String>()
            files.forEachIndexed { index, (fileName, jsonText) ->
                val cleanName = fileName.ifBlank { "ملف ${index + 1}" }
                val payload = repository.parseBackupPreview(jsonText)
                if (payload == null) {
                    invalidNames += cleanName
                } else {
                    validItems += PendingBatchBackupItem(
                        fileName = cleanName,
                        payload = payload,
                        summary = payload.summarize(),
                    )
                }
            }
            if (validItems.isEmpty()) {
                onNoValidFiles?.invoke()
                return@launch
            }
            val hasExisting = repository.hasExistingUserData()
            if (validItems.size == 1 && invalidNames.isEmpty()) {
                val single = validItems.first()
                _pendingBackupPreview.value = PendingBackupPreview(
                    payload = single.payload,
                    summary = single.summary,
                    hasExistingData = hasExisting,
                )
                return@launch
            }
            val sortedItems = validItems.sortedBy { item ->
                item.payload.exportedAtMs.takeIf { it > 0L }
                    ?: item.payload.snapshots.maxOfOrNull { it.timestampMs }
                    ?: 0L
            }
            val uniqueSnapshotKeys = HashSet<String>()
            val uniqueVipNumbers = HashSet<String>()
            val uniqueRunIds = HashSet<String>()
            sortedItems.forEach { item ->
                val p = item.payload
                p.snapshots.forEach { s ->
                    uniqueSnapshotKeys += "${s.counterKey}|${s.timestampMs}|${s.currentCount}|${s.direction.name}"
                }
                p.vipVaultEntries?.forEach { v -> uniqueVipNumbers += v.number }
                p.vipArchivedRuns?.forEach { r -> uniqueRunIds += r.id }
            }
            val combinedReserveUsers = com.example.util.ReserveUsersStore.combineBatchUsers(
                sortedItems.map { it.payload.reserveUsers.orEmpty() },
            )
            val hasReserveUsersPin = sortedItems.any { it.payload.reserveUsersPin != null }
            _pendingBatchBackupPreview.value = PendingBatchBackupPreview(
                items = sortedItems,
                invalidFileNames = invalidNames,
                uniqueSnapshotsCount = uniqueSnapshotKeys.size,
                uniqueVipVaultCount = uniqueVipNumbers.size,
                uniqueVipRunsCount = uniqueRunIds.size,
                uniqueReserveUsersCount = combinedReserveUsers.size,
                hasReserveUsersPin = hasReserveUsersPin,
                hasExistingData = hasExisting,
            )
        }
    }

    fun dismissBatchBackupImport() {
        _pendingBatchBackupPreview.value = null
    }

    fun confirmBatchBackupImport(selection: BackupImportSelection) {
        val batch = _pendingBatchBackupPreview.value ?: return
        if (!selection.hasAnySelected || batch.items.isEmpty()) return
        _pendingBatchBackupPreview.value = null
        viewModelScope.launch {
            repository.importMultipleBackupPayloads(
                payloads = batch.items.map { it.payload },
                selection = selection,
            )
            syncPostBackupImportServices()
        }
    }

    fun mergeMultipleBackupImportsDirectly(
        files: List<Pair<String, String>>,
        replaceExisting: Boolean = false,
        onComplete: (importedFilesCount: Int, invalidFilesCount: Int, uniqueSnapshotsCount: Int) -> Unit,
    ) {
        if (files.isEmpty()) {
            onComplete(0, 0, 0)
            return
        }
        viewModelScope.launch {
            val validPayloads = ArrayList<com.example.util.LocalBackupPayload>()
            var invalidCount = 0
            files.forEach { (_, jsonText) ->
                val payload = repository.parseBackupPreview(jsonText)
                if (payload == null) {
                    invalidCount++
                } else {
                    validPayloads += payload
                }
            }
            if (validPayloads.isEmpty()) {
                onComplete(0, invalidCount, 0)
                return@launch
            }
            val sortedPayloads = validPayloads.sortedBy { payload ->
                payload.exportedAtMs.takeIf { it > 0L }
                    ?: payload.snapshots.maxOfOrNull { it.timestampMs }
                    ?: 0L
            }
            val uniqueSnapshotKeys = HashSet<String>()
            sortedPayloads.forEach { p ->
                p.snapshots.forEach { s ->
                    uniqueSnapshotKeys += "${s.counterKey}|${s.timestampMs}|${s.currentCount}|${s.direction.name}"
                }
            }
            repository.importMultipleBackupPayloads(
                payloads = sortedPayloads,
                selection = BackupImportSelection(
                    includeSettings = true,
                    includeSnapshotsAndStats = true,
                    includeVipData = true,
                    includeReserveUsers = true,
                    mode = if (replaceExisting) BackupImportMode.REPLACE else BackupImportMode.MERGE,
                ),
            )
            syncPostBackupImportServices()
            onComplete(sortedPayloads.size, invalidCount, uniqueSnapshotKeys.size)
        }
    }

    private suspend fun syncPostBackupImportServices() {
        val prefs = repository.preferencesFlow.first()
        QuietHoursHelper.syncMorningAlarm(
            context = app,
            enabled = prefs.quietHoursEnabled && prefs.morningSummaryEnabled,
            targetMinutes = prefs.quietEndMinutes,
        )
        if (prefs.floatingOverlayEnabled && FloatingCounterOverlayService.canDrawOverlays(app)) {
            FloatingCounterOverlayService.startIfPermitted(app)
        } else if (!prefs.floatingOverlayEnabled) {
            FloatingCounterOverlayService.stop(app)
        }
        if (prefs.anyMonitoringEnabled) {
            val hasRedMonitored = repository.getCountersSnapshot().any {
                it.isMonitoringEnabled && it.key == com.example.model.MonitorTarget.KEY_RED
            }
            val usePersistent = prefs.showPersistentNotification && hasRedMonitored
            if (!repository.runtimeState.value.isServiceRunning) {
                RedMonitorService.start(app, usePersistent)
            } else {
                RedMonitorService.syncNotificationMode(app, usePersistent)
            }
        } else if (repository.runtimeState.value.isServiceRunning) {
            repository.setServiceRunning(false)
            RedMonitorService.cancelWatchdog(app)
            RedMonitorService.stop(app)
            app.container.notificationHelper.cancelServiceStatusNotification()
        }
    }

    fun setFlashDropAlertEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setFlashDropAlertEnabled(enabled)
        }
    }

    fun setQuietHoursEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setQuietHoursEnabled(enabled)
            val prefs = repository.preferencesFlow.first()
            QuietHoursHelper.syncMorningAlarm(
                context = app,
                enabled = enabled && prefs.morningSummaryEnabled,
                targetMinutes = prefs.quietEndMinutes,
            )
        }
    }

    fun setQuietStartMinutes(minutes: Int) {
        viewModelScope.launch { repository.setQuietStartMinutes(minutes) }
    }

    fun setQuietEndMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.setQuietEndMinutes(minutes)
            val prefs = repository.preferencesFlow.first()
            QuietHoursHelper.syncMorningAlarm(
                context = app,
                enabled = prefs.quietHoursEnabled && prefs.morningSummaryEnabled,
                targetMinutes = minutes,
            )
        }
    }

    fun setMorningSummaryEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setMorningSummaryEnabled(enabled)
            val prefs = repository.preferencesFlow.first()
            QuietHoursHelper.syncMorningAlarm(
                context = app,
                enabled = prefs.quietHoursEnabled && enabled,
                targetMinutes = prefs.quietEndMinutes,
            )
        }
    }

    fun testMorningSummaryNotification() {
        viewModelScope.launch {
            repository.dispatchMorningSummaryIfDue(force = true)
        }
    }

    fun setVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setVibrationEnabled(enabled) }
    }

    fun setAlertTone(uri: String, title: String) {
        viewModelScope.launch {
            repository.setAlertTone(uri, title)
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun setThemePalette(palette: AppThemePalette) {
        viewModelScope.launch {
            repository.setThemePalette(palette)
        }
    }

    fun setAutoVipSnapshotOnDropEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoVipSnapshotOnDropEnabled(enabled)
        }
    }

    fun setShowPersistentNotification(enabled: Boolean) {
        viewModelScope.launch {
            repository.setShowPersistentNotification(enabled)
            val hasRedMonitored = repository.getCountersSnapshot().any {
                it.isMonitoringEnabled && it.key == com.example.model.MonitorTarget.KEY_RED
            }
            val usePersistent = enabled && hasRedMonitored
            if (!usePersistent) {
                app.container.notificationHelper.cancelServiceStatusNotification()
            }
            val state = uiState.value
            if (state.prefs.anyMonitoringEnabled || state.runtime.isServiceRunning) {
                RedMonitorService.syncNotificationMode(app, usePersistent)
            }
        }
    }

    fun triggerTestAlert() {
        viewModelScope.launch {
            repository.triggerTestIncreaseAlert()
        }
    }

    fun clearHistoryByCounterKey(counterKey: String, counterLabel: String? = null) {
        viewModelScope.launch {
            repository.clearHistoryByCounterKey(counterKey)
        }
    }

    fun deleteUnchangedSnapshots(counterKey: String, counterLabel: String? = null) {
        viewModelScope.launch {
            repository.deleteUnchangedSnapshotsByCounterKey(counterKey)
        }
    }

    fun deleteErrorSnapshots(counterKey: String, counterLabel: String? = null) {
        viewModelScope.launch {
            repository.deleteErrorSnapshotsByCounterKey(counterKey)
        }
    }

    fun deleteSmallIncreases(counterKey: String, counterLabel: String? = null) {
        viewModelScope.launch {
            repository.deleteSmallIncreasesByCounterKey(counterKey)
        }
    }

    fun deleteAllCleanupSnapshots(counterKey: String, counterLabel: String? = null) {
        viewModelScope.launch {
            repository.deleteAllCleanupSnapshotsByCounterKey(counterKey)
        }
    }

    fun deleteSnapshot(snapshotId: Long) {
        viewModelScope.launch {
            repository.deleteSnapshotById(snapshotId)
        }
    }

    fun formatIntervalArabic(seconds: Int): String =
        com.example.util.IntervalDurationHelper.formatArabic(seconds)
}
