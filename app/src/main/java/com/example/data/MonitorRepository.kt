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
import com.example.util.BackupCustomCounter
import com.example.util.BackupImportMode
import com.example.util.BackupImportSelection
import com.example.util.BackupSnapshot
import com.example.util.BackupSummary
import com.example.util.BackupVipSpecPreferences
import com.example.util.CountFormatter
import com.example.util.LocalBackupHelper
import com.example.util.LocalBackupPayload
import com.example.util.QuietHoursHelper
import com.example.util.TimeFormatter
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

    private fun buildCounterProfiles(
        rawPrefs: androidx.datastore.preferences.core.Preferences,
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
                        isMonitoringEnabled = settingsStore.isCounterMonitoringEnabled(rawPrefs, MonitorTarget.KEY_LEGACY_CUSTOM),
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

    fun updateNextCheckTimestamp(nextCheckTimestampMs: Long?) {
        _runtimeState.update { it.copy(nextCheckTimestampMs = nextCheckTimestampMs) }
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

    suspend fun getEffectiveActiveIntervalSeconds(): Int {
        val prefs = preferencesFlow.first()
        val active = countersFlow.first().firstOrNull { it.key == prefs.activeCounterKey }
        return active?.effectiveIntervalSeconds(prefs.intervalSeconds)
            ?: prefs.intervalSeconds.coerceAtLeast(1)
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
                    val latestStats = freshTarget.stats
                    val validLastKnown = latestStats.lastKnownCount?.takeIf { it > 0L }
                    if (reading.totalCount <= 0L) {
                        val zeroReason = if (freshTarget.preset == MonitorPreset.CUSTOM) {
                            "قراءة غير صالحة (0) من الصفحة المخصصة"
                        } else {
                            "قراءة غير صالحة (0) — يُرجح خطأ مؤقت في خادم فودافون"
                        }
                        settingsStore.recordCheckFailure(freshTarget.key, zeroReason, reading.timestampMs)
                        snapshotDao.insertSnapshot(
                            MonitorSnapshotEntity(
                                monitorPreset = freshTarget.preset,
                                counterKey = freshTarget.key,
                                timestampMs = reading.timestampMs,
                                previousCount = validLastKnown,
                                currentCount = null,
                                delta = 0L,
                                direction = ChangeDirection.ERROR,
                                rawCounterText = reading.rawCounterText,
                                extractionSource = reading.extractionSource,
                                errorMessage = zeroReason,
                            )
                        )
                        return@withLock CheckOutcome(
                            direction = ChangeDirection.ERROR,
                            currentCount = validLastKnown,
                            previousCount = validLastKnown,
                            delta = 0L,
                            rawText = reading.rawCounterText,
                            errorMessage = zeroReason,
                            counterTitle = freshTarget.title,
                            minAlertDelta = freshTarget.effectiveMinAlertDelta,
                        )
                    }
                    val prev = validLastKnown
                    val previousReadingWasZero = isZeroReadingFailure(latestStats.lastErrorMessage) ||
                        (latestStats.lastKnownCount != null && latestStats.lastKnownCount <= 0L)
                    val direction = when {
                        prev == null -> ChangeDirection.BASELINE
                        reading.totalCount > prev -> ChangeDirection.INCREASED
                        reading.totalCount < prev -> ChangeDirection.DECREASED
                        else -> ChangeDirection.UNCHANGED
                    }
                    val delta = if (prev != null) reading.totalCount - prev else 0L

                    settingsStore.recordCheckSuccess(
                        counterKey = freshTarget.key,
                        newCount = reading.totalCount,
                        previousCount = prev,
                        delta = delta,
                        direction = direction,
                        rawText = reading.rawCounterText,
                        source = reading.extractionSource,
                        timestampMs = reading.timestampMs,
                        minAlertDelta = freshTarget.effectiveMinAlertDelta,
                    )

                    snapshotDao.insertSnapshot(
                        MonitorSnapshotEntity(
                            monitorPreset = freshTarget.preset,
                            counterKey = freshTarget.key,
                            timestampMs = reading.timestampMs,
                            previousCount = prev,
                            currentCount = reading.totalCount,
                            delta = delta,
                            direction = direction,
                            rawCounterText = reading.rawCounterText,
                            extractionSource = reading.extractionSource,
                        )
                    )

                    val archiveStore = vipRunArchiveStore
                    if (shouldCaptureVipSnapshot &&
                        direction == ChangeDirection.INCREASED &&
                        delta >= MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong() &&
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

                    handleAlertForCounter(
                        target = freshTarget.copy(stats = latestStats),
                        prefs = latestPrefs,
                        previousCount = prev,
                        newCount = reading.totalCount,
                        delta = delta,
                        direction = direction,
                        timestampMs = reading.timestampMs,
                        previousReadingWasZero = previousReadingWasZero,
                    )

                    CheckOutcome(
                        direction = direction,
                        currentCount = reading.totalCount,
                        previousCount = prev,
                        delta = delta,
                        rawText = reading.rawCounterText,
                        counterTitle = freshTarget.title,
                        minAlertDelta = freshTarget.effectiveMinAlertDelta,
                    )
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
        if (totalCount <= 0L) {
            val zeroReason = if (active.preset == MonitorPreset.CUSTOM) {
                "قراءة غير صالحة (0) من الصفحة المخصصة"
            } else {
                "قراءة غير صالحة (0) — يُرجح خطأ مؤقت في خادم فودافون"
            }
            settingsStore.recordCheckFailure(
                counterKey = active.key,
                errorMessage = zeroReason,
                timestampMs = System.currentTimeMillis(),
            )
            return@withLock
        }
        val prev = active.stats.lastKnownCount?.takeIf { it > 0L }
        val previousReadingWasZero = isZeroReadingFailure(active.stats.lastErrorMessage) ||
            (active.stats.lastKnownCount != null && active.stats.lastKnownCount <= 0L)
        val direction = when {
            prev == null -> ChangeDirection.BASELINE
            totalCount > prev -> ChangeDirection.INCREASED
            totalCount < prev -> ChangeDirection.DECREASED
            else -> ChangeDirection.UNCHANGED
        }
        val delta = if (prev != null) totalCount - prev else 0L
        val now = System.currentTimeMillis()

        settingsStore.recordCheckSuccess(
            counterKey = active.key,
            newCount = totalCount,
            previousCount = prev,
            delta = delta,
            direction = direction,
            rawText = rawText,
            source = source,
            timestampMs = now,
            minAlertDelta = active.effectiveMinAlertDelta,
        )

        snapshotDao.insertSnapshot(
            MonitorSnapshotEntity(
                monitorPreset = active.preset,
                counterKey = active.key,
                timestampMs = now,
                previousCount = prev,
                currentCount = totalCount,
                delta = delta,
                direction = direction,
                rawCounterText = rawText,
                extractionSource = source,
            )
        )

        handleAlertForCounter(
            target = active,
            prefs = prefs,
            previousCount = prev,
            newCount = totalCount,
            delta = delta,
            direction = direction,
            timestampMs = now,
            previousReadingWasZero = previousReadingWasZero,
        )
        onStateChanged()
    }

    suspend fun dispatchMorningSummaryIfDue(force: Boolean = false) {
        ensureLegacyCustomMigrated()
        val rawPrefs = settingsStore.rawDataFlow.first()
        val prefs = settingsStore.toMonitorPreferences(rawPrefs)
        if (!force && (!prefs.quietHoursEnabled || !prefs.morningSummaryEnabled)) return

        val today = QuietHoursHelper.todayDateKey()
        if (!force && settingsStore.getLastMorningSummaryDateKey(rawPrefs) == today) return

        val queuedEvents = settingsStore.consumeQuietAlertEvents()
        val windowStartMs = QuietHoursHelper.computeQuietWindowStartMs(
            startMinutes = prefs.quietStartMinutes,
        )
        val nightSnapshots = snapshotDao.getSnapshotsSinceOnce(windowStartMs)
            .filter { (it.currentCount ?: 0L) > 0L && it.direction != ChangeDirection.ERROR }
        val allCounters = countersFlow.first()

        val timeText = QuietHoursHelper.formatMinutes12h(prefs.quietEndMinutes)
        val title = "ملخص الصباح ($timeText) • عداد الأرقام"

        val lines = mutableListOf<String>()
        if (queuedEvents.isNotEmpty()) {
            val grouped = queuedEvents.groupBy { it.counterTitle }
            grouped.forEach { (counterName, events) ->
                val latest = events.maxByOrNull { it.timestampMs } ?: events.last()
                val totalIncrease = events.filter { it.delta > 0L }.sumOf { it.delta }
                val totalDecrease = events.filter { it.delta < 0L }.sumOf { it.delta }
                val changeParts = buildList {
                    if (totalIncrease > 0L) add(CountFormatter.formatDelta(totalIncrease))
                    if (totalDecrease < 0L) add(CountFormatter.formatDelta(totalDecrease))
                }.joinToString(" / ")
                lines += "• $counterName: وصل إلى ${CountFormatter.formatCount(latest.newCount)} ($changeParts أثناء النوم)"
            }
        } else {
            val changesDuringSleep = nightSnapshots.groupBy { it.counterKey }
            allCounters.forEach { counter ->
                val countNow = counter.stats.lastKnownCount
                val counterEvents = changesDuringSleep[counter.key].orEmpty()
                val incCount = counterEvents.count { it.direction == ChangeDirection.INCREASED }
                val decCount = counterEvents.count { it.direction == ChangeDirection.DECREASED }
                val readingStr = countNow?.let { CountFormatter.formatCount(it) } ?: "—"
                val summaryPart = when {
                    incCount > 0 || decCount > 0 -> "(زيادة $incCount • تناقص $decCount)"
                    else -> "(مستقر)"
                }
                lines += "• ${counter.title}: $readingStr $summaryPart"
            }
        }

        val shortSummary = if (queuedEvents.isNotEmpty()) {
            "تم تسجيل ${queuedEvents.size} تنبيهات مؤجلة أثناء وقت النوم"
        } else {
            val active = allCounters.firstOrNull { it.key == prefs.activeCounterKey } ?: allCounters.first()
            val formattedActive = active.stats.lastKnownCount?.let { CountFormatter.formatCount(it) } ?: "—"
            "قراءة ${active.title} الآن: $formattedActive • ${TimeFormatter.formatArabicTime12hSec(System.currentTimeMillis())}"
        }

        val detailedSummary = if (lines.isEmpty()) shortSummary else lines.joinToString("\n")

        notificationHelper.showMorningSummaryNotification(
            title = title,
            shortSummary = shortSummary,
            detailedSummary = detailedSummary,
            vibrationEnabled = prefs.vibrationEnabled,
            alertToneUriString = prefs.alertToneUri,
        )
        if (!force) {
            settingsStore.setLastMorningSummaryDateKey(today)
        }
    }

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
        if (preferencesFlow.first().activeCounterKey == counterKey) {
            settingsStore.setActiveCounter(
                preset = MonitorPreset.CUSTOM,
                counterKey = counterKey,
                targetUrl = updated.url,
                customSelector = updated.cssSelector,
            )
        }
        onStateChanged()
    }

    suspend fun deleteCustomCounter(counterKey: String) {
        deleteCustomCounterWithBackup(counterKey)
    }

    suspend fun deleteCustomCounterWithBackup(counterKey: String): DeletedCustomCounterBackup? {
        val dao = customCounterDao ?: return null
        val entity = dao.getByKey(counterKey) ?: return null
        val rawPrefs = settingsStore.rawDataFlow.first()
        val activeKey = preferencesFlow.first().activeCounterKey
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

    fun parseBackupPreview(jsonText: String): LocalBackupPayload? = LocalBackupHelper.parse(jsonText)

    suspend fun hasExistingUserData(): Boolean {
        val rawPrefs = settingsStore.rawDataFlow.first()
        val hasCustomCounters = customCounterDao?.getAllOnce().orEmpty().isNotEmpty()
        if (hasCustomCounters) return true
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
        val prefs = preferencesFlow.first()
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
                if (hasData) {
                    put(key, stats)
                }
            }
        }

        val configs = settingsStore.readCounterConfigs(rawPrefs)
        val quietPendingEvents = settingsStore.readQuietPendingEvents(rawPrefs)
        val lastMorningSummaryDateKey = settingsStore.getLastMorningSummaryDateKey(rawPrefs)

        val vipVaultEntries = vipVaultStore?.getAllOnce()
        val vipArchivedRuns = vipRunArchiveStore?.getAllOnce()
        val vipSpecPrefs = vipSpecPrefsStore?.readOnce()?.let { sp ->
            BackupVipSpecPreferences(
                targetUrl = sp.targetUrl,
                extractionMode = sp.extractionMode,
                liteExtractionMode = sp.liteExtractionMode,
            )
        }

        val monitoredKeys = settingsStore.readMonitoredCounterKeys(rawPrefs)

        return LocalBackupHelper.serialize(
            prefs = prefs,
            customCounters = backupCustomCounters,
            counterConfigs = configs,
            counterStats = counterStats,
            snapshots = backupSnapshots,
            quietPendingEvents = quietPendingEvents,
            lastMorningSummaryDateKey = lastMorningSummaryDateKey,
            vipVaultEntries = vipVaultEntries,
            vipArchivedRuns = vipArchivedRuns,
            vipSpecPreferences = vipSpecPrefs,
            monitoredCounterKeys = monitoredKeys,
        )
    }

    suspend fun importLocalBackupJson(jsonText: String): Boolean =
        importLocalBackupJsonDetailed(jsonText) != null

    suspend fun importLocalBackupJsonDetailed(jsonText: String): BackupSummary? {
        val payload = parseBackupPreview(jsonText) ?: return null
        return importLocalBackupPayload(payload, BackupImportSelection())
    }

    suspend fun importLocalBackupPayload(
        payload: LocalBackupPayload,
        selection: BackupImportSelection,
    ): BackupSummary = stateWriteMutex.withLock {
        val isMerge = selection.mode == BackupImportMode.MERGE
        val dao = customCounterDao

        if (selection.includeCustomCounters && dao != null) {
            if (!isMerge && payload.isFullBackup) {
                dao.replaceAll(
                    payload.customCounters.map { backup ->
                        CustomCounterEntity(
                            counterKey = backup.counterKey,
                            name = backup.name,
                            url = backup.url,
                            cssSelector = backup.cssSelector,
                            includeInParallel = backup.includeInParallel,
                            createdAtMs = backup.createdAtMs,
                        )
                    }
                )
            } else {
                payload.customCounters.forEach { backup ->
                    val existing = dao.getByKey(backup.counterKey)
                    val entity = CustomCounterEntity(
                        counterKey = backup.counterKey,
                        name = backup.name,
                        url = backup.url,
                        cssSelector = backup.cssSelector,
                        includeInParallel = backup.includeInParallel,
                        createdAtMs = backup.createdAtMs,
                    )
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
                snapshotDao.replaceAllSnapshots(
                    payload.snapshots.map { snap ->
                        MonitorSnapshotEntity(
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
                )
            } else {
                val existingAll = snapshotDao.getAllSnapshotsAscOnce()
                val existingKeys = existingAll.mapTo(HashSet()) { snap ->
                    "${snap.counterKey}|${snap.timestampMs}|${snap.currentCount}|${snap.direction.name}"
                }
                val touchedCounterKeys = LinkedHashSet<String>()
                for (snap in payload.snapshots) {
                    val dedupeKey = "${snap.counterKey}|${snap.timestampMs}|${snap.currentCount}|${snap.direction.name}"
                    if (existingKeys.add(dedupeKey)) {
                        snapshotDao.insertSnapshot(
                            MonitorSnapshotEntity(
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
                        )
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
                    val stats = settingsStore.readCounterStats(rawAfter, key)
                    recalculateCounterChainAndStatsLocked(
                        counterKey = key,
                        currentStats = stats,
                        deletedTimestampMs = null,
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
            val target = countersFlow.first().firstOrNull { it.key == payload.activeCounterKey }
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
                val store = vipVaultStore
                if (store != null) {
                    if (isMerge) {
                        val merged = (store.getAllOnce() + entries)
                            .distinctBy { it.number }
                            .sortedByDescending { it.savedAtMs }
                        store.replaceAll(merged)
                    } else {
                        store.replaceAll(entries)
                    }
                }
            }
            payload.vipArchivedRuns?.let { runs ->
                val store = vipRunArchiveStore
                if (store != null) {
                    if (isMerge) {
                        val merged = (store.getAllOnce() + runs)
                            .distinctBy { it.id }
                            .sortedByDescending { it.timestampMs }
                        store.replaceAll(merged)
                    } else {
                        store.replaceAll(runs)
                    }
                }
            }
            payload.vipSpecPreferences?.let { sp ->
                vipSpecPrefsStore?.replaceAll(
                    com.example.vip.VipSpecPreferences(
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
        payload.summarize()
    }

    suspend fun importMultipleBackupPayloads(
        payloads: List<LocalBackupPayload>,
        selection: BackupImportSelection,
    ): BackupSummary = stateWriteMutex.withLock {
        if (payloads.isEmpty()) {
            return@withLock BackupSummary(0, 0, 0, 0, 0)
        }
        val sorted = payloads.sortedBy { p ->
            p.exportedAtMs.takeIf { it > 0L }
                ?: p.snapshots.maxOfOrNull { it.timestampMs }
                ?: 0L
        }
        val latest = sorted.last()
        val isMerge = selection.mode == BackupImportMode.MERGE
        val dao = customCounterDao

        val mergedCustomByKey = LinkedHashMap<String, BackupCustomCounter>()
        sorted.forEach { p ->
            p.customCounters.forEach { c ->
                mergedCustomByKey[c.counterKey] = c
            }
        }

        if (selection.includeCustomCounters && dao != null) {
            if (!isMerge && sorted.any { it.isFullBackup }) {
                dao.replaceAll(
                    mergedCustomByKey.values.map { backup ->
                        CustomCounterEntity(
                            counterKey = backup.counterKey,
                            name = backup.name,
                            url = backup.url,
                            cssSelector = backup.cssSelector,
                            includeInParallel = backup.includeInParallel,
                            createdAtMs = backup.createdAtMs,
                        )
                    }
                )
            } else {
                mergedCustomByKey.values.forEach { backup ->
                    val existing = dao.getByKey(backup.counterKey)
                    val entity = CustomCounterEntity(
                        counterKey = backup.counterKey,
                        name = backup.name,
                        url = backup.url,
                        cssSelector = backup.cssSelector,
                        includeInParallel = backup.includeInParallel,
                        createdAtMs = backup.createdAtMs,
                    )
                    if (existing == null) {
                        dao.insert(entity)
                    } else if (!isMerge) {
                        dao.update(entity)
                    }
                }
            }
        }

        val batchUniqueSnapshots = ArrayList<BackupSnapshot>()
        val batchSnapshotKeys = HashSet<String>()
        sorted.forEach { p ->
            p.snapshots.forEach { snap ->
                val dedupeKey = "${snap.counterKey}|${snap.timestampMs}|${snap.currentCount}|${snap.direction.name}"
                if (batchSnapshotKeys.add(dedupeKey)) {
                    batchUniqueSnapshots += snap
                }
            }
        }
        batchUniqueSnapshots.sortBy { it.timestampMs }

        val mergedCounterConfigs = LinkedHashMap<String, CounterConfig>()
        sorted.forEach { p ->
            p.counterConfigs.forEach { (k, cfg) ->
                mergedCounterConfigs[k] = cfg
            }
        }
        val latestWithMergedConfigs = latest.copy(counterConfigs = mergedCounterConfigs)

        val anyFullBackup = sorted.any { it.isFullBackup }
        if (selection.includeSnapshotsAndStats && anyFullBackup) {
            val touchedCounterKeys = LinkedHashSet<String>()
            if (!isMerge) {
                val entities = batchUniqueSnapshots.map { snap ->
                    touchedCounterKeys += snap.counterKey
                    MonitorSnapshotEntity(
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
                snapshotDao.replaceAllSnapshots(entities)
                settingsStore.applyRestoredSettings(
                    payload = latestWithMergedConfigs,
                    restoreSettings = selection.includeSettings,
                    restoreStats = true,
                    mergeMode = false,
                )
            } else {
                val existingAll = snapshotDao.getAllSnapshotsAscOnce()
                val existingKeys = existingAll.mapTo(HashSet()) { snap ->
                    "${snap.counterKey}|${snap.timestampMs}|${snap.currentCount}|${snap.direction.name}"
                }
                val toInsert = ArrayList<MonitorSnapshotEntity>()
                for (snap in batchUniqueSnapshots) {
                    val dedupeKey = "${snap.counterKey}|${snap.timestampMs}|${snap.currentCount}|${snap.direction.name}"
                    if (existingKeys.add(dedupeKey)) {
                        toInsert += MonitorSnapshotEntity(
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
                        touchedCounterKeys += snap.counterKey
                    }
                }
                if (toInsert.isNotEmpty()) {
                    toInsert.chunked(500).forEach { chunk ->
                        snapshotDao.insertSnapshots(chunk)
                    }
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
                val stats = settingsStore.readCounterStats(rawAfter, key)
                recalculateCounterChainAndStatsLocked(
                    counterKey = key,
                    currentStats = stats,
                    deletedTimestampMs = null,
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
            val target = countersFlow.first().firstOrNull { it.key == latest.activeCounterKey }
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
            val vaultStore = vipVaultStore
            if (vaultStore != null && (combinedVault.isNotEmpty() || (!isMerge && sorted.any { it.vipVaultEntries != null }))) {
                if (isMerge) {
                    val merged = (vaultStore.getAllOnce() + combinedVault)
                        .distinctBy { it.number }
                        .sortedByDescending { it.savedAtMs }
                    vaultStore.replaceAll(merged)
                } else {
                    vaultStore.replaceAll(combinedVault)
                }
            }
            val runStore = vipRunArchiveStore
            if (runStore != null && (combinedRuns.isNotEmpty() || (!isMerge && sorted.any { it.vipArchivedRuns != null }))) {
                if (isMerge) {
                    val merged = (runStore.getAllOnce() + combinedRuns)
                        .distinctBy { it.id }
                        .sortedByDescending { it.timestampMs }
                    runStore.replaceAll(merged)
                } else {
                    runStore.replaceAll(combinedRuns)
                }
            }
            sorted.asReversed().firstNotNullOfOrNull { it.vipSpecPreferences }?.let { sp ->
                vipSpecPrefsStore?.replaceAll(
                    com.example.vip.VipSpecPreferences(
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
        BackupSummary(
            customCountersCount = mergedCustomByKey.size,
            snapshotsCount = batchUniqueSnapshots.size,
            statsCountersCount = allStatsKeys.size,
            vipVaultCount = combinedVault.size,
            vipArchivedRunsCount = combinedRuns.size,
        )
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

    suspend fun clearHistory(preset: MonitorPreset) {
        clearHistoryByCounterKey(preset.name)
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
    ) {
        val remaining = snapshotDao.getAllByCounterKeyAscOnce(counterKey)
        if (remaining.isEmpty()) {
            settingsStore.resetStats(counterKey)
            return
        }

        var prevValidCount: Long? = null
        var minObserved: Long? = null
        var maxObserved: Long? = null
        var increaseCount = 0
        var decreaseCount = 0
        var lastChangedMs: Long? = null
        var lastSuddenIncreaseMs: Long? = null
        var lastValidSnap: MonitorSnapshotEntity? = null
        val toUpdate = mutableListOf<MonitorSnapshotEntity>()

        for (snap in remaining) {
            if (snap.direction == ChangeDirection.ERROR || snap.currentCount == null || snap.currentCount <= 0L) {
                val isLegacyZero = snap.currentCount != null && snap.currentCount <= 0L
                if (isLegacyZero || snap.previousCount != prevValidCount) {
                    toUpdate += snap.copy(
                        previousCount = prevValidCount,
                        currentCount = null,
                        delta = 0L,
                        direction = ChangeDirection.ERROR,
                        errorMessage = snap.errorMessage ?: if (isLegacyZero) "قراءة غير صالحة (0)" else null,
                    )
                }
            } else {
                val cur = snap.currentCount
                val newPrev = prevValidCount
                val newDir = when {
                    newPrev == null -> ChangeDirection.BASELINE
                    cur > newPrev -> ChangeDirection.INCREASED
                    cur < newPrev -> ChangeDirection.DECREASED
                    else -> ChangeDirection.UNCHANGED
                }
                val newDelta = if (newPrev != null) cur - newPrev else 0L
                val updated = if (
                    newPrev != snap.previousCount ||
                    newDelta != snap.delta ||
                    newDir != snap.direction
                ) {
                    val copy = snap.copy(
                        previousCount = newPrev,
                        delta = newDelta,
                        direction = newDir,
                    )
                    toUpdate += copy
                    copy
                } else {
                    snap
                }

                prevValidCount = cur
                if (minObserved == null || cur < minObserved) minObserved = cur
                if (maxObserved == null || cur > maxObserved) maxObserved = cur
                if (newDir == ChangeDirection.INCREASED) increaseCount++
                if (newDir == ChangeDirection.DECREASED) decreaseCount++
                if (newDir != ChangeDirection.UNCHANGED) {
                    lastChangedMs = updated.timestampMs
                }
                if (newDir == ChangeDirection.INCREASED &&
                    newPrev != null &&
                    newPrev > 0L &&
                    newDelta >= MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong()
                ) {
                    lastSuddenIncreaseMs = updated.timestampMs
                }
                lastValidSnap = updated
            }
        }

        if (toUpdate.isNotEmpty()) {
            snapshotDao.updateSnapshots(toUpdate)
        }

        val latestAny = remaining.last()
        val rebuiltStats = if (lastValidSnap == null) {
            CounterStats(
                lastKnownCount = null,
                previousCount = null,
                lastDelta = 0L,
                lastDirection = ChangeDirection.ERROR,
                lastRawText = latestAny.rawCounterText,
                lastExtractionSource = latestAny.extractionSource,
                lastCheckTimestampMs = latestAny.timestampMs,
                lastChangedTimestampMs = null,
                lastSuddenIncreaseTimestampMs = null,
                lastAlertTimestampMs = currentStats.lastAlertTimestampMs,
                lastErrorMessage = latestAny.errorMessage,
                totalChecksCount = remaining.size,
                increaseAlertsCount = 0,
                decreaseEventsCount = 0,
                minObservedCount = null,
                maxObservedCount = null,
            )
        } else {
            val hadLaterUnchangedCheck = deletedTimestampMs != null &&
                currentStats.lastCheckTimestampMs != null &&
                currentStats.lastCheckTimestampMs > latestAny.timestampMs &&
                deletedTimestampMs < currentStats.lastCheckTimestampMs &&
                lastValidSnap.currentCount == currentStats.lastKnownCount

            val resolvedLastCheckMs = if (hadLaterUnchangedCheck) {
                currentStats.lastCheckTimestampMs
            } else {
                latestAny.timestampMs
            }

            val resolvedError = if (latestAny.direction == ChangeDirection.ERROR && !hadLaterUnchangedCheck) {
                latestAny.errorMessage
            } else {
                null
            }

            val resolvedDirection = if (latestAny.direction == ChangeDirection.ERROR && !hadLaterUnchangedCheck) {
                ChangeDirection.ERROR
            } else {
                lastValidSnap.direction
            }

            CounterStats(
                lastKnownCount = lastValidSnap.currentCount,
                previousCount = lastValidSnap.previousCount,
                lastDelta = lastValidSnap.delta,
                lastDirection = resolvedDirection,
                lastRawText = lastValidSnap.rawCounterText,
                lastExtractionSource = lastValidSnap.extractionSource,
                lastCheckTimestampMs = resolvedLastCheckMs,
                lastChangedTimestampMs = lastChangedMs ?: lastValidSnap.timestampMs,
                lastSuddenIncreaseTimestampMs = lastSuddenIncreaseMs,
                lastAlertTimestampMs = currentStats.lastAlertTimestampMs,
                lastErrorMessage = resolvedError,
                totalChecksCount = remaining.size,
                increaseAlertsCount = increaseCount,
                decreaseEventsCount = decreaseCount,
                minObservedCount = minObserved,
                maxObservedCount = maxObserved,
            )
        }

        settingsStore.replaceCounterStats(counterKey, rebuiltStats)
    }

    companion object {
        fun computeActiveCounterMetrics(
            snapshotsAsc: List<MonitorSnapshotEntity>,
            suddenThreshold: Long = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong(),
        ): ActiveCounterSnapshotMetrics {
            val safeThreshold = suddenThreshold.coerceAtLeast(1L)
            var unchangedCount = 0
            var errorCount = 0
            var smallIncreasesCount = 0
            var hasSuddenIncrease = false
            var decreasedAfterSudden = 0L

            for (snap in snapshotsAsc) {
                when (snap.direction) {
                    ChangeDirection.UNCHANGED -> unchangedCount++
                    ChangeDirection.ERROR -> errorCount++
                    ChangeDirection.INCREASED -> if (snap.delta in 1L..9L) {
                        smallIncreasesCount++
                    }
                    else -> Unit
                }
                if (snap.direction == ChangeDirection.ERROR ||
                    snap.currentCount == null ||
                    snap.currentCount <= 0L
                ) {
                    continue
                }
                val isSudden = snap.direction == ChangeDirection.INCREASED &&
                    (snap.previousCount == null || snap.previousCount > 0L) &&
                    snap.delta >= safeThreshold
                if (isSudden) {
                    hasSuddenIncrease = true
                    decreasedAfterSudden = 0L
                } else if (hasSuddenIncrease &&
                    snap.direction == ChangeDirection.DECREASED &&
                    snap.delta < 0L
                ) {
                    decreasedAfterSudden += kotlin.math.abs(snap.delta)
                }
            }

            return ActiveCounterSnapshotMetrics(
                decreasedSinceLastSuddenIncrease = if (hasSuddenIncrease) decreasedAfterSudden else null,
                unchangedCount = unchangedCount,
                errorCount = errorCount,
                smallIncreasesCount = smallIncreasesCount,
            )
        }

        fun isAlertAllowedByCooldown(
            lastAlertTimestampMs: Long?,
            nowMs: Long,
            cooldownSeconds: Int,
        ): Boolean {
            if (cooldownSeconds <= 0 || lastAlertTimestampMs == null) return true
            val cooldownMs = cooldownSeconds.toLong() * 1000L
            return (nowMs - lastAlertTimestampMs) >= cooldownMs
        }

        fun shouldTriggerFlashDrop(
            prefs: MonitorPreferences,
            previousCount: Long?,
            direction: ChangeDirection,
            delta: Long,
            previousReadingWasZero: Boolean = false,
            minAlertDelta: Long = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong(),
        ): Boolean {
            if (!prefs.flashDropAlertEnabled || previousCount == null || previousCount <= 0L) return false
            if (previousReadingWasZero) return false
            if (direction != ChangeDirection.INCREASED) return false
            return delta >= minAlertDelta.coerceAtLeast(1L)
        }

        fun isZeroReadingFailure(errorMessage: String?): Boolean {
            if (errorMessage.isNullOrBlank()) return false
            return errorMessage.contains("(0)") || errorMessage.contains("ZERO_COUNT")
        }
    }
}
