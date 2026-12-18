package com.example.data

import com.example.data.local.CustomCounterDao
import com.example.data.local.CustomCounterEntity
import com.example.data.local.MonitorSnapshotDao
import com.example.data.local.MonitorSnapshotEntity
import com.example.data.local.SettingsDataStore
import com.example.data.web.CounterFetcher
import com.example.model.AppThemeMode
import com.example.model.AppThemePalette
import com.example.model.ChangeDirection
import com.example.model.CounterConfig
import com.example.model.CounterProfile
import com.example.model.CounterStats
import com.example.model.FetchCounterResult
import com.example.model.LiveMonitorRuntimeState
import com.example.model.MonitorPreferences
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.model.QuietAlertEvent
import com.example.notifications.NotificationHelper
import com.example.util.BackupImportSelection
import com.example.util.BackupSummary
import com.example.util.LocalBackupHelper
import com.example.util.LocalBackupPayload
import com.example.util.QuietHoursHelper
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class CheckOutcome(
    val direction: ChangeDirection,
    val currentCount: Long?,
    val previousCount: Long?,
    val delta: Long,
    val rawText: String,
    val errorMessage: String? = null,
    val counterTitle: String = "",
    val minAlertDelta: Long = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong(),
)

data class DeletedCustomCounterBackup(
    val entity: CustomCounterEntity,
    val config: CounterConfig,
    val stats: CounterStats,
    val snapshots: List<MonitorSnapshotEntity>,
    val wasActive: Boolean,
)

data class ActiveCounterSnapshotMetrics(
    val decreasedSinceLastSuddenIncrease: Long? = null,
    val unchangedCount: Int = 0,
    val errorCount: Int = 0,
    val smallIncreasesCount: Int = 0,
)

@OptIn(ExperimentalCoroutinesApi::class)
class MonitorRepository(
    private val snapshotDao: MonitorSnapshotDao,
    private val settingsStore: SettingsDataStore,
    private val counterFetcher: CounterFetcher,
    private val notificationHelper: NotificationHelper,
    private val customCounterDao: CustomCounterDao? = null,
    private val vipRunArchiveStore: com.example.vip.VipRunArchiveStore? = null,
    private val vipVaultStore: com.example.vip.VipVaultStore? = null,
    private val vipSpecPrefsStore: com.example.vip.VipSpecPreferencesStore? = null,
    private val onStateChanged: () -> Unit = {},
) {
    private val fetchMutex = Mutex()
    private val stateWriteMutex = Mutex()

    private val _runtimeState = MutableStateFlow(LiveMonitorRuntimeState())
    val runtimeState: StateFlow<LiveMonitorRuntimeState> = _runtimeState.asStateFlow()

    private val customCountersFlow: Flow<List<CustomCounterEntity>> =
        customCounterDao?.observeAll() ?: flowOf(emptyList())

    val prefsAndCountersFlow: Flow<Pair<MonitorPreferences, List<CounterProfile>>> = combine(
        settingsStore.rawDataFlow,
        customCountersFlow,
    ) { rawPrefs, customList ->
        val base = settingsStore.toMonitorPreferences(rawPrefs)
        val profiles = buildCounterProfiles(rawPrefs, base, customList)
        val active = profiles.firstOrNull { it.key == base.activeCounterKey }
            ?: profiles.firstOrNull { it.preset == base.monitorPreset }
            ?: profiles.first()
        val stats = active.stats
        val anyMonitoring = profiles.any { it.isMonitoringEnabled }
        val resolvedPrefs = base.copy(
            monitorPreset = active.preset,
            activeCounterKey = active.key,
            activeCounterName = active.title,
            targetUrl = if (active.preset == MonitorPreset.CUSTOM) active.url else base.targetUrl,
            customCssSelector = if (active.preset == MonitorPreset.CUSTOM) active.cssSelector else base.customCssSelector,
            isMonitoringEnabled = active.isMonitoringEnabled,
            anyMonitoringEnabled = anyMonitoring,
            lastKnownCount = stats.lastKnownCount,
            previousCount = stats.previousCount,
            lastDelta = stats.lastDelta,
            lastDirection = stats.lastDirection,
            lastRawText = stats.lastRawText,
            lastExtractionSource = stats.lastExtractionSource,
            lastCheckTimestampMs = stats.lastCheckTimestampMs,
            lastChangedTimestampMs = stats.lastChangedTimestampMs,
            lastSuddenIncreaseTimestampMs = stats.lastSuddenIncreaseTimestampMs,
            lastErrorMessage = stats.lastErrorMessage,
            totalChecksCount = stats.totalChecksCount,
            increaseAlertsCount = stats.increaseAlertsCount,
            decreaseEventsCount = stats.decreaseEventsCount,
            minObservedCount = stats.minObservedCount,
            maxObservedCount = stats.maxObservedCount,
        )
        resolvedPrefs to profiles
    }.distinctUntilChanged()

    val countersFlow: Flow<List<CounterProfile>> = prefsAndCountersFlow
        .map { it.second }
        .distinctUntilChanged()

    val preferencesFlow: Flow<MonitorPreferences> = prefsAndCountersFlow
        .map { it.first }
        .distinctUntilChanged()

    val snapshotsFlow: Flow<List<MonitorSnapshotEntity>> = preferencesFlow
        .map { it.activeCounterKey }
        .distinctUntilChanged()
        .flatMapLatest { key -> snapshotDao.observeRecentByCounterKey(key) }

    val allSnapshotsFlow: Flow<List<MonitorSnapshotEntity>> = snapshotDao.observeAllSnapshots()

    val chartSeriesFlow: Flow<List<MonitorSnapshotEntity>> = preferencesFlow
        .map { it.activeCounterKey }
        .distinctUntilChanged()
        .flatMapLatest { key ->
            snapshotDao.observeChartSeriesByCounterKey(key).map { it.asReversed() }
        }

    val activeCounterMetricsFlow: Flow<ActiveCounterSnapshotMetrics> = preferencesFlow
        .map { it.activeCounterKey }
        .distinctUntilChanged()
        .flatMapLatest { key ->
            snapshotDao.observeAllByCounterKeyAsc(key).map { list ->
                computeActiveCounterMetrics(list)
            }
        }
        .distinctUntilChanged()

    private val profilesHelper by lazy {
        MonitorProfilesHelper(
            settingsStore = settingsStore,
            snapshotDao = snapshotDao,
            customCounterDao = customCounterDao,
            getPreferences = { preferencesFlow.first() },
            onStateChanged = onStateChanged,
        )
    }

    private fun buildCounterProfiles(
        rawPrefs: androidx.datastore.preferences.core.Preferences,
        prefs: MonitorPreferences,
        customList: List<CustomCounterEntity>,
    ): List<CounterProfile> = profilesHelper.buildCounterProfiles(rawPrefs, prefs, customList)

    suspend fun ensureLegacyCustomMigrated() = profilesHelper.ensureLegacyCustomMigrated()

    fun setServiceRunning(running: Boolean, nextCheckTimestampMs: Long? = null) {
        _runtimeState.update {
            it.copy(
                isServiceRunning = running,
                nextCheckTimestampMs = if (running) nextCheckTimestampMs else null,
                isPausedNoInternet = if (running) it.isPausedNoInternet else false,
                checkingCounterKeys = if (running) it.checkingCounterKeys else emptySet(),
                nextCheckTimestampByCounter = if (running) it.nextCheckTimestampByCounter else emptyMap(),
                runningCounterKeys = if (running) it.runningCounterKeys else emptySet(),
            )
        }
        onStateChanged()
    }

    fun setPausedNoInternet(paused: Boolean) {
        _runtimeState.update {
            it.copy(
                isPausedNoInternet = paused,
                isCheckingNow = if (paused) false else it.isCheckingNow,
                checkingCounterKeys = if (paused) emptySet() else it.checkingCounterKeys,
                nextCheckTimestampMs = if (paused) null else it.nextCheckTimestampMs,
                nextCheckTimestampByCounter = if (paused) emptyMap() else it.nextCheckTimestampByCounter,
            )
        }
        onStateChanged()
    }

    suspend fun getRecentSnapshotsForWidget(counterKey: String): List<MonitorSnapshotEntity> =
        snapshotDao.getRecentByCounterKeyOnce(counterKey)

    suspend fun getCountersSnapshot(): List<CounterProfile> = countersFlow.first()

    suspend fun computeNextLoopDelayMs(): Long {
        val prefs = preferencesFlow.first()
        val allCounters = countersFlow.first()
        val monitored = allCounters.filter { it.isMonitoringEnabled }
        if (monitored.isEmpty()) {
            _runtimeState.update {
                it.copy(
                    runningCounterKeys = emptySet(),
                    nextCheckTimestampByCounter = emptyMap(),
                    nextCheckTimestampMs = null,
                )
            }
            return prefs.intervalSeconds.coerceAtLeast(1) * 1000L
        }
        val now = System.currentTimeMillis()
        val nextMap = LinkedHashMap<String, Long>(monitored.size)
        var minDelayMs = Long.MAX_VALUE
        monitored.forEach { counter ->
            val intervalMs = counter.effectiveIntervalSeconds(prefs.intervalSeconds) * 1000L
            val lastCheck = counter.stats.lastCheckTimestampMs
            val delayForCounter = if (lastCheck == null) {
                1_000L
            } else {
                val elapsed = (now - lastCheck).coerceAtLeast(0L)
                (intervalMs - elapsed).coerceIn(1_000L, intervalMs)
            }
            nextMap[counter.key] = now + delayForCounter
            if (delayForCounter < minDelayMs) {
                minDelayMs = delayForCounter
            }
        }
        val resolvedMinDelay = if (minDelayMs == Long.MAX_VALUE) {
            prefs.intervalSeconds.coerceAtLeast(1) * 1000L
        } else {
            minDelayMs.coerceAtLeast(1_000L)
        }
        _runtimeState.update {
            it.copy(
                runningCounterKeys = monitored.mapTo(LinkedHashSet()) { c -> c.key },
                nextCheckTimestampByCounter = nextMap,
                nextCheckTimestampMs = nextMap[prefs.activeCounterKey] ?: (now + resolvedMinDelay),
            )
        }
        return resolvedMinDelay
    }

    suspend fun performCounterCheck(
        forceSingleActiveOnly: Boolean = false,
        respectPerCounterIntervals: Boolean = false,
        targetCounterKey: String? = null,
    ): CheckOutcome =
        fetchMutex.withLock {
            ensureLegacyCustomMigrated()
            val prefs = preferencesFlow.first()
            val allCounters = countersFlow.first()
            val activeCounter = allCounters.firstOrNull { it.key == prefs.activeCounterKey }
                ?: allCounters.first()

            val targetsToCheck: List<CounterProfile> = when {
                !targetCounterKey.isNullOrBlank() -> {
                    listOfNotNull(allCounters.firstOrNull { it.key == targetCounterKey } ?: activeCounter)
                }
                forceSingleActiveOnly || !respectPerCounterIntervals -> {
                    listOf(activeCounter)
                }
                else -> {
                    val monitored = allCounters.filter { it.isMonitoringEnabled }
                    val nowMs = System.currentTimeMillis()
                    monitored.filter { counter ->
                        val intervalMs = counter.effectiveIntervalSeconds(prefs.intervalSeconds) * 1000L
                        val lastCheck = counter.stats.lastCheckTimestampMs
                        lastCheck == null || (nowMs - lastCheck) >= (intervalMs - 500L)
                    }
                }
            }

            if (targetsToCheck.isEmpty()) {
                return@withLock CheckOutcome(
                    direction = activeCounter.stats.lastDirection,
                    currentCount = activeCounter.stats.lastKnownCount,
                    previousCount = activeCounter.stats.previousCount,
                    delta = activeCounter.stats.lastDelta,
                    rawText = activeCounter.stats.lastRawText,
                    counterTitle = activeCounter.title,
                    minAlertDelta = activeCounter.effectiveMinAlertDelta,
                )
            }

            _runtimeState.update { it.copy(isCheckingNow = true) }
            try {
                var activeOutcome: CheckOutcome? = null
                var lastOutcome: CheckOutcome? = null
                for (target in targetsToCheck) {
                    _runtimeState.update {
                        it.copy(checkingCounterKeys = it.checkingCounterKeys + target.key)
                    }
                    try {
                        val outcome = checkSingleCounter(target, prefs)
                        lastOutcome = outcome
                        if (target.key == activeCounter.key) {
                            activeOutcome = outcome
                        }
                        onStateChanged()
                    } finally {
                        _runtimeState.update {
                            it.copy(checkingCounterKeys = it.checkingCounterKeys - target.key)
                        }
                    }
                }
                activeOutcome ?: lastOutcome!!
            } finally {
                _runtimeState.update {
                    it.copy(isCheckingNow = false, checkingCounterKeys = emptySet())
                }
                onStateChanged()
            }
        }

    private suspend fun checkSingleCounter(
        target: CounterProfile,
        globalPrefs: MonitorPreferences,
    ): CheckOutcome {
        val shouldCaptureVipSnapshot = globalPrefs.autoVipSnapshotOnDropEnabled &&
            (target.preset == MonitorPreset.VODAFONE_RED || target.preset == MonitorPreset.VODAFONE_FLEX)
        val (fetchResult, capturedParagraphsHtml) = counterFetcher.fetchCounterWithSnapshotOnIncrease(
            url = target.url,
            customSelector = target.cssSelector,
            previousCount = target.stats.lastKnownCount?.takeIf { it > 0L },
            captureOnIncrease = shouldCaptureVipSnapshot,
        )
        return stateWriteMutex.withLock {
            val latestPrefs = preferencesFlow.first()
            val freshTarget = countersFlow.first().firstOrNull { it.key == target.key } ?: target
            when (fetchResult) {
                is FetchCounterResult.Success -> {
                    val reading = fetchResult.reading
                    val outcome = recordExtractedReadingLocked(
                        target = freshTarget,
                        prefs = latestPrefs,
                        totalCount = reading.totalCount,
                        rawText = reading.rawCounterText,
                        source = reading.extractionSource,
                        timestampMs = reading.timestampMs,
                        insertSnapshotOnZero = true,
                    )
                    val archiveStore = vipRunArchiveStore
                    val previousReadingWasZero = isZeroReadingFailure(freshTarget.stats.lastErrorMessage) ||
                        (freshTarget.stats.lastKnownCount != null && freshTarget.stats.lastKnownCount <= 0L)
                    if (shouldCaptureVipSnapshot &&
                        outcome.direction == ChangeDirection.INCREASED &&
                        outcome.delta >= MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong() &&
                        !previousReadingWasZero &&
                        !capturedParagraphsHtml.isNullOrBlank() &&
                        archiveStore != null
                    ) {
                        runCatching {
                            val vipResult = com.example.vip.SpecAnalyzer.analyzeHtmlFast(capturedParagraphsHtml)
                            if (vipResult.acceptedCount > 0) {
                                archiveStore.saveRun(
                                    result = vipResult,
                                    sourceTitle = "${freshTarget.title} (لقطة تلقائية)",
                                    sourceUrl = freshTarget.url,
                                    isAutoSnapshot = true,
                                )
                            }
                        }
                    }
                    outcome
                }

                is FetchCounterResult.Failure -> {
                    val nowTs = System.currentTimeMillis()
                    val validLastKnown = freshTarget.stats.lastKnownCount?.takeIf { it > 0L }
                    settingsStore.recordCheckFailure(freshTarget.key, fetchResult.reason, nowTs)
                    snapshotDao.insertSnapshot(
                        MonitorSnapshotEntity(
                            monitorPreset = freshTarget.preset,
                            counterKey = freshTarget.key,
                            timestampMs = nowTs,
                            previousCount = validLastKnown,
                            currentCount = null,
                            delta = 0L,
                            direction = ChangeDirection.ERROR,
                            rawCounterText = fetchResult.rawSnippet,
                            extractionSource = "WEBVIEW",
                            errorMessage = fetchResult.reason,
                        )
                    )
                    CheckOutcome(
                        direction = ChangeDirection.ERROR,
                        currentCount = validLastKnown,
                        previousCount = validLastKnown,
                        delta = 0L,
                        rawText = "",
                        errorMessage = fetchResult.reason,
                        counterTitle = freshTarget.title,
                        minAlertDelta = freshTarget.effectiveMinAlertDelta,
                    )
                }
            }
        }
    }

    private suspend fun recordExtractedReadingLocked(
        target: CounterProfile,
        prefs: MonitorPreferences,
        totalCount: Long,
        rawText: String,
        source: String,
        timestampMs: Long,
        insertSnapshotOnZero: Boolean,
    ): CheckOutcome {
        val latestStats = target.stats
        val validLastKnown = latestStats.lastKnownCount?.takeIf { it > 0L }
        if (totalCount <= 0L) {
            val zeroReason = if (target.preset == MonitorPreset.CUSTOM) {
                "قراءة غير صالحة (0) من الصفحة المخصصة"
            } else {
                "قراءة غير صالحة (0) — يُرجح خطأ مؤقت في خادم فودافون"
            }
            settingsStore.recordCheckFailure(target.key, zeroReason, timestampMs)
            if (insertSnapshotOnZero) {
                snapshotDao.insertSnapshot(
                    MonitorSnapshotEntity(
                        monitorPreset = target.preset,
                        counterKey = target.key,
                        timestampMs = timestampMs,
                        previousCount = validLastKnown,
                        currentCount = null,
                        delta = 0L,
                        direction = ChangeDirection.ERROR,
                        rawCounterText = rawText,
                        extractionSource = source,
                        errorMessage = zeroReason,
                    )
                )
            }
            return CheckOutcome(
                direction = ChangeDirection.ERROR,
                currentCount = validLastKnown,
                previousCount = validLastKnown,
                delta = 0L,
                rawText = rawText,
                errorMessage = zeroReason,
                counterTitle = target.title,
                minAlertDelta = target.effectiveMinAlertDelta,
            )
        }

        val previousReadingWasZero = isZeroReadingFailure(latestStats.lastErrorMessage) ||
            (latestStats.lastKnownCount != null && latestStats.lastKnownCount <= 0L)
        val direction = when {
            validLastKnown == null -> ChangeDirection.BASELINE
            totalCount > validLastKnown -> ChangeDirection.INCREASED
            totalCount < validLastKnown -> ChangeDirection.DECREASED
            else -> ChangeDirection.UNCHANGED
        }
        val delta = if (validLastKnown != null) totalCount - validLastKnown else 0L

        settingsStore.recordCheckSuccess(
            counterKey = target.key,
            newCount = totalCount,
            previousCount = validLastKnown,
            delta = delta,
            direction = direction,
            rawText = rawText,
            source = source,
            timestampMs = timestampMs,
            minAlertDelta = target.effectiveMinAlertDelta,
        )

        snapshotDao.insertSnapshot(
            MonitorSnapshotEntity(
                monitorPreset = target.preset,
                counterKey = target.key,
                timestampMs = timestampMs,
                previousCount = validLastKnown,
                currentCount = totalCount,
                delta = delta,
                direction = direction,
                rawCounterText = rawText,
                extractionSource = source,
            )
        )

        handleAlertForCounter(
            target = target,
            prefs = prefs,
            previousCount = validLastKnown,
            newCount = totalCount,
            delta = delta,
            direction = direction,
            timestampMs = timestampMs,
            previousReadingWasZero = previousReadingWasZero,
        )

        return CheckOutcome(
            direction = direction,
            currentCount = totalCount,
            previousCount = validLastKnown,
            delta = delta,
            rawText = rawText,
            counterTitle = target.title,
            minAlertDelta = target.effectiveMinAlertDelta,
        )
    }

    private suspend fun handleAlertForCounter(
        target: CounterProfile,
        prefs: MonitorPreferences,
        previousCount: Long?,
        newCount: Long,
        delta: Long,
        direction: ChangeDirection,
        timestampMs: Long,
        previousReadingWasZero: Boolean = false,
    ) {
        if (previousCount == null || previousCount <= 0L) return
        val isSuddenIncrease = shouldTriggerFlashDrop(
            prefs = prefs,
            previousCount = previousCount,
            direction = direction,
            delta = delta,
            previousReadingWasZero = previousReadingWasZero,
            minAlertDelta = target.effectiveMinAlertDelta,
        )
        if (!isSuddenIncrease) return

        val cooldownAllowed = isAlertAllowedByCooldown(
            lastAlertTimestampMs = target.stats.lastAlertTimestampMs,
            nowMs = timestampMs,
            cooldownSeconds = target.effectiveCooldownSeconds,
        )
        if (!cooldownAllowed) return

        val inQuietHours = prefs.quietHoursEnabled &&
            QuietHoursHelper.isWithinQuietHours(
                nowMs = timestampMs,
                startMinutes = prefs.quietStartMinutes,
                endMinutes = prefs.quietEndMinutes,
            )

        if (inQuietHours) {
            settingsStore.appendQuietAlertEvent(
                QuietAlertEvent(
                    counterKey = target.key,
                    counterTitle = target.title,
                    previousCount = previousCount,
                    newCount = newCount,
                    delta = delta,
                    direction = direction,
                    timestampMs = timestampMs,
                )
            )
            settingsStore.recordLastAlertTimestampMs(target.key, timestampMs)
            return
        }

        notificationHelper.showFlashDropAlert(
            counterKey = target.key,
            counterTitle = target.title,
            previousCount = previousCount,
            newCount = newCount,
            vibrationEnabled = prefs.vibrationEnabled,
            alertToneUriString = prefs.alertToneUri,
        )
        settingsStore.recordLastAlertTimestampMs(target.key, timestampMs)
    }

    suspend fun recordLivePageReading(
        totalCount: Long,
        rawText: String,
        source: String,
    ) = stateWriteMutex.withLock {
        val prefs = preferencesFlow.first()
        val active = countersFlow.first().firstOrNull { it.key == prefs.activeCounterKey }
            ?: return@withLock
        recordExtractedReadingLocked(
            target = active,
            prefs = prefs,
            totalCount = totalCount,
            rawText = rawText,
            source = source,
            timestampMs = System.currentTimeMillis(),
            insertSnapshotOnZero = false,
        )
        onStateChanged()
    }

    suspend fun dispatchMorningSummaryIfDue(force: Boolean = false) =
        MonitorMorningSummaryHelper.dispatchMorningSummaryIfDue(
            force = force,
            settingsStore = settingsStore,
            snapshotDao = snapshotDao,
            notificationHelper = notificationHelper,
            ensureLegacyCustomMigrated = ::ensureLegacyCustomMigrated,
            getCounters = { countersFlow.first() },
        )

    suspend fun triggerTestIncreaseAlert() {
        val prefs = preferencesFlow.first()
        val base = prefs.lastKnownCount ?: 120L
        val testDelta = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong()
        notificationHelper.showFlashDropAlert(
            counterKey = prefs.activeCounterKey,
            counterTitle = prefs.activeCounterName,
            previousCount = base,
            newCount = base + testDelta,
            vibrationEnabled = prefs.vibrationEnabled,
            alertToneUriString = prefs.alertToneUri,
            isTest = true,
        )
    }

    suspend fun selectCounter(counterKey: String) {
        val target = countersFlow.first().firstOrNull { it.key == counterKey } ?: return
        settingsStore.setActiveCounter(
            preset = target.preset,
            counterKey = target.key,
            targetUrl = if (target.preset == MonitorPreset.CUSTOM) target.url else null,
            customSelector = if (target.preset == MonitorPreset.CUSTOM) target.cssSelector else null,
        )
        onStateChanged()
    }

    suspend fun addCustomCounter(
        name: String,
        url: String,
        initialConfig: CounterConfig = CounterConfig(),
        selectAsActive: Boolean = true,
    ): String = profilesHelper.addCustomCounter(name, url, initialConfig, selectAsActive)

    suspend fun updateCustomCounterDetails(counterKey: String, name: String, url: String) =
        profilesHelper.updateCustomCounterDetails(counterKey, name, url)

    suspend fun deleteCustomCounter(counterKey: String) {
        deleteCustomCounterWithBackup(counterKey)
    }

    suspend fun deleteCustomCounterWithBackup(counterKey: String): DeletedCustomCounterBackup? =
        profilesHelper.deleteCustomCounterWithBackup(counterKey)

    suspend fun restoreCustomCounterBackup(backup: DeletedCustomCounterBackup) =
        profilesHelper.restoreCustomCounterBackup(backup)

    suspend fun setCounterConfig(counterKey: String, config: CounterConfig) {
        settingsStore.setCounterConfig(counterKey, config)
        onStateChanged()
    }

    suspend fun setFloatingOverlayEnabled(enabled: Boolean) {
        settingsStore.setFloatingOverlayEnabled(enabled)
        onStateChanged()
    }

    suspend fun setFloatingOverlayConfig(config: com.example.model.FloatingOverlayConfig) {
        settingsStore.setFloatingOverlayConfig(config)
        onStateChanged()
    }

    suspend fun setHasCompletedOnboarding(completed: Boolean) {
        settingsStore.setHasCompletedOnboarding(completed)
    }

    private val backupHelper by lazy {
        MonitorBackupHelper(
            snapshotDao = snapshotDao,
            settingsStore = settingsStore,
            notificationHelper = notificationHelper,
            customCounterDao = customCounterDao,
            vipRunArchiveStore = vipRunArchiveStore,
            vipVaultStore = vipVaultStore,
            vipSpecPrefsStore = vipSpecPrefsStore,
            ensureLegacyCustomMigrated = ::ensureLegacyCustomMigrated,
            getPreferences = { preferencesFlow.first() },
            getCounters = { countersFlow.first() },
            recalculateCounterChainAndStatsLocked = ::recalculateCounterChainAndStatsLocked,
            onStateChanged = onStateChanged,
        )
    }

    fun parseBackupPreview(jsonText: String): LocalBackupPayload? = LocalBackupHelper.parse(jsonText)

    suspend fun hasExistingUserData(): Boolean = backupHelper.hasExistingUserData()

    suspend fun exportLocalBackupJson(): String = backupHelper.exportLocalBackupJson()

    suspend fun importLocalBackupJsonDetailed(jsonText: String): BackupSummary? {
        val payload = parseBackupPreview(jsonText) ?: return null
        return importLocalBackupPayload(payload, BackupImportSelection())
    }

    suspend fun importLocalBackupPayload(
        payload: LocalBackupPayload,
        selection: BackupImportSelection,
    ): BackupSummary = stateWriteMutex.withLock {
        backupHelper.importLocalBackupPayloadLocked(payload, selection)
    }

    suspend fun importMultipleBackupPayloads(
        payloads: List<LocalBackupPayload>,
        selection: BackupImportSelection,
    ): BackupSummary = stateWriteMutex.withLock {
        backupHelper.importMultipleBackupPayloadsLocked(payloads, selection)
    }

    suspend fun setCounterMonitoringEnabled(counterKey: String, enabled: Boolean) {
        settingsStore.setCounterMonitoringEnabled(counterKey, enabled)
        _runtimeState.update { state ->
            val updatedRunning = if (enabled) {
                state.runningCounterKeys + counterKey
            } else {
                state.runningCounterKeys - counterKey
            }
            val updatedNext = if (enabled) {
                state.nextCheckTimestampByCounter
            } else {
                state.nextCheckTimestampByCounter - counterKey
            }
            state.copy(
                runningCounterKeys = updatedRunning,
                nextCheckTimestampByCounter = updatedNext,
            )
        }
        onStateChanged()
    }

    suspend fun setMonitoringEnabled(enabled: Boolean) {
        val activeKey = preferencesFlow.first().activeCounterKey
        setCounterMonitoringEnabled(activeKey, enabled)
    }

    suspend fun setMonitorPreset(preset: MonitorPreset) {
        when (preset) {
            MonitorPreset.VODAFONE_RED -> selectCounter(MonitorTarget.KEY_RED)
            MonitorPreset.VODAFONE_FLEX -> selectCounter(MonitorTarget.KEY_FLEX)
            MonitorPreset.CUSTOM -> {
                val firstCustom = countersFlow.first().firstOrNull { it.preset == MonitorPreset.CUSTOM }
                if (firstCustom != null) {
                    selectCounter(firstCustom.key)
                } else {
                    settingsStore.setMonitorPreset(MonitorPreset.CUSTOM)
                    onStateChanged()
                }
            }
        }
    }

    suspend fun updateCustomCssSelector(selector: String) {
        val activeKey = preferencesFlow.first().activeCounterKey
        val clean = selector.trim()
        val dao = customCounterDao
        if (dao != null && activeKey != MonitorTarget.KEY_RED && activeKey != MonitorTarget.KEY_FLEX) {
            dao.getByKey(activeKey)?.let { existing ->
                dao.update(existing.copy(cssSelector = clean))
            }
        }
        settingsStore.updateCustomCssSelector(clean)
        onStateChanged()
    }

    suspend fun setFlashDropAlertEnabled(enabled: Boolean) = settingsStore.setFlashDropAlertEnabled(enabled)
    suspend fun setQuietHoursEnabled(enabled: Boolean) = settingsStore.setQuietHoursEnabled(enabled)
    suspend fun setQuietStartMinutes(minutes: Int) = settingsStore.setQuietStartMinutes(minutes)
    suspend fun setQuietEndMinutes(minutes: Int) = settingsStore.setQuietEndMinutes(minutes)
    suspend fun setMorningSummaryEnabled(enabled: Boolean) = settingsStore.setMorningSummaryEnabled(enabled)
    suspend fun setVibrationEnabled(enabled: Boolean) = settingsStore.setVibrationEnabled(enabled)

    suspend fun setAlertTone(uri: String, title: String) {
        settingsStore.setAlertTone(uri, title)
        notificationHelper.createChannels(uri)
    }

    suspend fun setThemeMode(mode: AppThemeMode) = settingsStore.setThemeMode(mode)

    suspend fun setThemePalette(palette: AppThemePalette) = settingsStore.setThemePalette(palette)

    suspend fun setAutoVipSnapshotOnDropEnabled(enabled: Boolean) =
        settingsStore.setAutoVipSnapshotOnDropEnabled(enabled)

    suspend fun setShowPersistentNotification(enabled: Boolean) {
        settingsStore.setShowPersistentNotification(enabled)
        onStateChanged()
    }

    suspend fun clearHistoryByCounterKey(counterKey: String) {
        snapshotDao.clearByCounterKey(counterKey)
        settingsStore.resetStats(counterKey)
        onStateChanged()
    }

    suspend fun deleteUnchangedSnapshotsByCounterKey(counterKey: String): Int = stateWriteMutex.withLock {
        val rawPrefs = settingsStore.rawDataFlow.first()
        val currentStats = settingsStore.readCounterStats(rawPrefs, counterKey)
        val deletedCount = snapshotDao.deleteUnchangedByCounterKey(counterKey)
        if (deletedCount > 0) {
            recalculateCounterChainAndStatsLocked(
                counterKey = counterKey,
                currentStats = currentStats,
                deletedTimestampMs = null,
            )
            onStateChanged()
        }
        deletedCount
    }

    suspend fun deleteErrorSnapshotsByCounterKey(counterKey: String): Int = stateWriteMutex.withLock {
        val rawPrefs = settingsStore.rawDataFlow.first()
        val currentStats = settingsStore.readCounterStats(rawPrefs, counterKey)
        val deletedCount = snapshotDao.deleteErrorsByCounterKey(counterKey)
        if (deletedCount > 0) {
            recalculateCounterChainAndStatsLocked(
                counterKey = counterKey,
                currentStats = currentStats,
                deletedTimestampMs = null,
            )
            onStateChanged()
        }
        deletedCount
    }

    suspend fun deleteSmallIncreasesByCounterKey(counterKey: String): Int = stateWriteMutex.withLock {
        val rawPrefs = settingsStore.rawDataFlow.first()
        val currentStats = settingsStore.readCounterStats(rawPrefs, counterKey)
        val deletedCount = snapshotDao.deleteSmallIncreasesByCounterKey(counterKey)
        if (deletedCount > 0) {
            recalculateCounterChainAndStatsLocked(
                counterKey = counterKey,
                currentStats = currentStats,
                deletedTimestampMs = null,
            )
            onStateChanged()
        }
        deletedCount
    }

    suspend fun deleteSnapshotById(snapshotId: Long): Boolean = stateWriteMutex.withLock {
        val target = snapshotDao.getSnapshotById(snapshotId) ?: return@withLock false
        val counterKey = target.counterKey
        val rawPrefs = settingsStore.rawDataFlow.first()
        val currentStats = settingsStore.readCounterStats(rawPrefs, counterKey)

        snapshotDao.deleteSnapshotById(snapshotId)
        settingsStore.removeQuietAlertEvent(counterKey, target.timestampMs)

        recalculateCounterChainAndStatsLocked(
            counterKey = counterKey,
            currentStats = currentStats,
            deletedTimestampMs = target.timestampMs,
        )
        onStateChanged()
        true
    }

    private suspend fun recalculateCounterChainAndStatsLocked(
        counterKey: String,
        currentStats: CounterStats,
        deletedTimestampMs: Long?,
    ) = MonitorChainAnalytics.recalculateCounterChainAndStats(
        snapshotDao = snapshotDao,
        settingsStore = settingsStore,
        counterKey = counterKey,
        currentStats = currentStats,
        deletedTimestampMs = deletedTimestampMs,
    )

    companion object {
        fun computeActiveCounterMetrics(
            snapshotsAsc: List<MonitorSnapshotEntity>,
            suddenThreshold: Long = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong(),
        ): ActiveCounterSnapshotMetrics =
            MonitorChainAnalytics.computeActiveCounterMetrics(snapshotsAsc, suddenThreshold)

        fun isAlertAllowedByCooldown(
            lastAlertTimestampMs: Long?,
            nowMs: Long,
            cooldownSeconds: Int,
        ): Boolean = MonitorChainAnalytics.isAlertAllowedByCooldown(lastAlertTimestampMs, nowMs, cooldownSeconds)

        fun shouldTriggerFlashDrop(
            prefs: MonitorPreferences,
            previousCount: Long?,
            direction: ChangeDirection,
            delta: Long,
            previousReadingWasZero: Boolean = false,
            minAlertDelta: Long = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong(),
        ): Boolean = MonitorChainAnalytics.shouldTriggerFlashDrop(
            prefs = prefs,
            previousCount = previousCount,
            direction = direction,
            delta = delta,
            previousReadingWasZero = previousReadingWasZero,
            minAlertDelta = minAlertDelta,
        )

        fun isZeroReadingFailure(errorMessage: String?): Boolean =
            MonitorChainAnalytics.isZeroReadingFailure(errorMessage)
    }
}
