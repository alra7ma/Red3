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
import com.example.model.CheckoutAutofillProfile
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
import com.example.util.BackupSnapshot
import com.example.util.BackupSummary
import com.example.util.BackupVipSpecPreferences
import com.example.util.CountFormatter
import com.example.util.LocalBackupHelper
import com.example.util.PatternLockHelper
import com.example.util.QuietHoursHelper
import com.example.util.TimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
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
        val resolvedPrefs = base.copy(
            monitorPreset = active.preset,
            activeCounterKey = active.key,
            activeCounterName = active.title,
            targetUrl = if (active.preset == MonitorPreset.CUSTOM) active.url else base.targetUrl,
            customCssSelector = if (active.preset == MonitorPreset.CUSTOM) active.cssSelector else base.customCssSelector,
            lastKnownCount = stats.lastKnownCount,
            previousCount = stats.previousCount,
            lastDelta = stats.lastDelta,
            lastDirection = stats.lastDirection,
            lastRawText = stats.lastRawText,
            lastExtractionSource = stats.lastExtractionSource,
            lastCheckTimestampMs = stats.lastCheckTimestampMs,
            lastChangedTimestampMs = stats.lastChangedTimestampMs,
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
            includeInParallel = prefs.parallelRedEnabled,
            config = configs[MonitorTarget.KEY_RED] ?: CounterConfig(),
            stats = settingsStore.readCounterStats(rawPrefs, MonitorTarget.KEY_RED),
        )
        val flex = CounterProfile(
            key = MonitorTarget.KEY_FLEX,
            preset = MonitorPreset.VODAFONE_FLEX,
            title = "أرقام فودافون فليكس",
            shortTitle = "فليكس",
            url = MonitorTarget.FLEX_URL,
            cssSelector = "",
            isBuiltIn = true,
            includeInParallel = prefs.parallelFlexEnabled,
            config = configs[MonitorTarget.KEY_FLEX] ?: CounterConfig(),
            stats = settingsStore.readCounterStats(rawPrefs, MonitorTarget.KEY_FLEX),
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
                    includeInParallel = entity.includeInParallel,
                    config = configs[entity.counterKey] ?: CounterConfig(),
                    stats = settingsStore.readCounterStats(rawPrefs, entity.counterKey),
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
            )
        }
        onStateChanged()
    }

    fun setPausedNoInternet(paused: Boolean) {
        _runtimeState.update {
            it.copy(
                isPausedNoInternet = paused,
                isCheckingNow = if (paused) false else it.isCheckingNow,
                nextCheckTimestampMs = if (paused) null else it.nextCheckTimestampMs,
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

    /**
     * Computes the earliest delay (in ms) until any monitored counter is next due,
     * respecting per-counter interval overrides when enabled.
     */
    suspend fun computeNextLoopDelayMs(): Long {
        val prefs = preferencesFlow.first()
        val allCounters = countersFlow.first()
        val activeCounter = allCounters.firstOrNull { it.key == prefs.activeCounterKey }
            ?: allCounters.firstOrNull()
        val targets = if (prefs.parallelMonitoringEnabled && activeCounter != null) {
            val parallelList = allCounters.filter { it.includeInParallel }
            buildList {
                add(activeCounter)
                parallelList.forEach { if (it.key != activeCounter.key) add(it) }
            }
        } else {
            listOfNotNull(activeCounter)
        }
        if (targets.isEmpty()) return prefs.intervalSeconds.coerceAtLeast(1) * 1000L

        val now = System.currentTimeMillis()
        return targets.minOf { target ->
            val intervalMs = target.effectiveIntervalSeconds(prefs.intervalSeconds) * 1000L
            val lastCheck = target.stats.lastCheckTimestampMs
            if (lastCheck == null) {
                intervalMs
            } else {
                val elapsed = (now - lastCheck).coerceAtLeast(0L)
                (intervalMs - elapsed).coerceIn(1_000L, intervalMs)
            }
        }.coerceAtLeast(1_000L)
    }

    suspend fun getEffectiveActiveIntervalSeconds(): Int {
        val prefs = preferencesFlow.first()
        val active = countersFlow.first().firstOrNull { it.key == prefs.activeCounterKey }
        return active?.effectiveIntervalSeconds(prefs.intervalSeconds)
            ?: prefs.intervalSeconds.coerceAtLeast(1)
    }

    /**
     * Checks the active counter, or all parallel-enabled counters when parallelMonitoringEnabled
     * is active and [forceSingleActiveOnly] is false.
     */
    suspend fun performCounterCheck(
        forceSingleActiveOnly: Boolean = false,
        respectPerCounterIntervals: Boolean = false,
    ): CheckOutcome =
        fetchMutex.withLock {
            ensureLegacyCustomMigrated()
            val prefs = preferencesFlow.first()
            val allCounters = countersFlow.first()
            val activeCounter = allCounters.firstOrNull { it.key == prefs.activeCounterKey }
                ?: allCounters.first()

            val candidateTargets = if (!forceSingleActiveOnly && prefs.parallelMonitoringEnabled) {
                val parallelList = allCounters.filter { it.includeInParallel }
                buildList {
                    add(activeCounter)
                    parallelList.forEach { if (it.key != activeCounter.key) add(it) }
                }
            } else {
                listOf(activeCounter)
            }

            val now = System.currentTimeMillis()
            val targets = if (respectPerCounterIntervals && candidateTargets.size > 1) {
                candidateTargets.filter { target ->
                    val intervalMs = target.effectiveIntervalSeconds(prefs.intervalSeconds) * 1000L
                    val lastCheck = target.stats.lastCheckTimestampMs
                    lastCheck == null || (now - lastCheck) >= (intervalMs - 1_500L)
                }
            } else {
                candidateTargets
            }

            if (targets.isEmpty()) {
                return@withLock CheckOutcome(
                    direction = ChangeDirection.UNCHANGED,
                    currentCount = activeCounter.stats.lastKnownCount,
                    previousCount = activeCounter.stats.lastKnownCount,
                    delta = 0L,
                    rawText = activeCounter.stats.lastRawText,
                    counterTitle = activeCounter.title,
                    minAlertDelta = activeCounter.effectiveMinAlertDelta,
                )
            }

            _runtimeState.update { it.copy(isCheckingNow = true) }
            try {
                var activeOutcome: CheckOutcome? = null
                for (target in targets) {
                    val outcome = checkSingleCounter(target, prefs)
                    if (target.key == activeCounter.key) {
                        activeOutcome = outcome
                    }
                    onStateChanged()
                }
                activeOutcome ?: CheckOutcome(
                    direction = ChangeDirection.UNCHANGED,
                    currentCount = activeCounter.stats.lastKnownCount,
                    previousCount = activeCounter.stats.lastKnownCount,
                    delta = 0L,
                    rawText = activeCounter.stats.lastRawText,
                    counterTitle = activeCounter.title,
                    minAlertDelta = activeCounter.effectiveMinAlertDelta,
                )
            } finally {
                _runtimeState.update { it.copy(isCheckingNow = false) }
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
                        val zeroReason = "قراءة غير صالحة (0) — يُرجح خطأ مؤقت في خادم فودافون"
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
                    )

                    if (direction != ChangeDirection.UNCHANGED) {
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
                    }

                    val archiveStore = vipRunArchiveStore
                    if (shouldCaptureVipSnapshot &&
                        direction == ChangeDirection.INCREASED &&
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
                        rawText = reading.rawCounterText,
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
        rawText: String,
        timestampMs: Long,
        previousReadingWasZero: Boolean = false,
    ) {
        if (previousCount == null || previousCount <= 0L) return
        val minAlertDelta = target.effectiveMinAlertDelta
        val isFlashDrop = shouldTriggerFlashDrop(
            prefs = prefs,
            previousCount = previousCount,
            direction = direction,
            delta = delta,
            previousReadingWasZero = previousReadingWasZero,
        )
        val shouldNotifyIncrease = direction == ChangeDirection.INCREASED &&
            prefs.notifyOnIncrease &&
            (delta >= minAlertDelta || isFlashDrop)
        val shouldNotifyDecrease = direction == ChangeDirection.DECREASED &&
            prefs.notifyOnDecrease

        if (!shouldNotifyIncrease && !shouldNotifyDecrease) return

        if (isAlertSnoozed(prefs.alertsSnoozedUntilMs, timestampMs)) return

        // Enforce per-counter cooldown window to avoid notification floods on live-ticking counters
        val cooldownAllowed = isFlashDrop || isAlertAllowedByCooldown(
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

        if (shouldNotifyIncrease) {
            if (isFlashDrop) {
                notificationHelper.showFlashDropAlert(
                    counterKey = target.key,
                    counterTitle = target.title,
                    previousCount = previousCount,
                    newCount = newCount,
                    targetUrl = target.url,
                    soundEnabled = prefs.soundEnabled,
                    vibrationEnabled = prefs.vibrationEnabled,
                    alertToneUriString = prefs.alertToneUri,
                )
            } else {
                notificationHelper.showIncreaseAlert(
                    counterKey = target.key,
                    counterTitle = target.title,
                    previousCount = previousCount,
                    newCount = newCount,
                    rawText = rawText,
                    targetUrl = target.url,
                    soundEnabled = prefs.soundEnabled,
                    vibrationEnabled = prefs.vibrationEnabled,
                    alertToneUriString = prefs.alertToneUri,
                )
            }
            settingsStore.recordLastAlertTimestampMs(target.key, timestampMs)
        } else if (shouldNotifyDecrease) {
            notificationHelper.showDecreaseAlert(
                counterKey = target.key,
                counterTitle = target.title,
                previousCount = previousCount,
                newCount = newCount,
                targetUrl = target.url,
                soundEnabled = prefs.soundEnabled,
                vibrationEnabled = prefs.vibrationEnabled,
                alertToneUriString = prefs.alertToneUri,
            )
            settingsStore.recordLastAlertTimestampMs(target.key, timestampMs)
        }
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
            settingsStore.recordCheckFailure(
                counterKey = active.key,
                errorMessage = "قراءة غير صالحة (0) — يُرجح خطأ مؤقت في خادم فودافون",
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
        )

        if (direction != ChangeDirection.UNCHANGED) {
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
        }

        handleAlertForCounter(
            target = active,
            prefs = prefs,
            previousCount = prev,
            newCount = totalCount,
            delta = delta,
            direction = direction,
            rawText = rawText,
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
            "قراءة ${active.title} الآن: $formattedActive • ${TimeFormatter.formatTime12h(System.currentTimeMillis())}"
        }

        val detailedSummary = if (lines.isEmpty()) shortSummary else lines.joinToString("\n")

        notificationHelper.showMorningSummaryNotification(
            title = title,
            shortSummary = shortSummary,
            detailedSummary = detailedSummary,
            soundEnabled = prefs.soundEnabled,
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
        notificationHelper.showIncreaseAlert(
            counterKey = prefs.activeCounterKey,
            counterTitle = prefs.activeCounterName,
            previousCount = base,
            newCount = base + 5L,
            rawText = "Showing 1 - 12 of ${base + 5L}",
            targetUrl = prefs.effectiveTargetUrl,
            soundEnabled = prefs.soundEnabled,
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

    suspend fun saveCheckoutProfile(profile: CheckoutAutofillProfile, selectAsActive: Boolean = true) {
        settingsStore.saveCheckoutProfileItem(profile, selectAsActive)
    }

    suspend fun deleteCheckoutProfile(profileId: String) {
        settingsStore.deleteCheckoutProfileItem(profileId)
    }

    suspend fun selectCheckoutProfile(profileId: String) {
        settingsStore.setActiveCheckoutProfileId(profileId)
    }

    suspend fun setCheckoutPattern(dots: List<Int>): Boolean {
        val normalized = PatternLockHelper.normalizeDots(dots)
        if (normalized.size < PatternLockHelper.MIN_PATTERN_DOTS) return false
        val hash = withContext(Dispatchers.Default) {
            PatternLockHelper.hashPattern(normalized)
        }
        settingsStore.setCheckoutPatternHash(hash)
        return true
    }

    suspend fun verifyCheckoutPattern(dots: List<Int>): Boolean {
        val rawPrefs = settingsStore.rawDataFlow.first()
        val prefs = settingsStore.toMonitorPreferences(rawPrefs)
        val now = System.currentTimeMillis()
        if (now < prefs.patternLockoutUntilMs) {
            return false
        }
        val storedHash = settingsStore.readCheckoutPatternHash(rawPrefs)
        if (storedHash.isBlank()) return true
        val valid = withContext(Dispatchers.Default) {
            PatternLockHelper.verifyPattern(dots, storedHash)
        }
        settingsStore.recordPatternVerificationAttempt(success = valid, nowMs = now)
        return valid
    }

    suspend fun clearCheckoutPattern() {
        settingsStore.setCheckoutPatternHash("")
    }

    suspend fun setAutoLockCheckoutOnBackground(enabled: Boolean) {
        settingsStore.setAutoLockCheckoutOnBackground(enabled)
    }

    suspend fun setHasCompletedOnboarding(completed: Boolean) {
        settingsStore.setHasCompletedOnboarding(completed)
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

        val decryptionFailed = settingsStore.isCheckoutProfilesDecryptionFailed(rawPrefs)
        val checkoutProfiles = if (!decryptionFailed) {
            settingsStore.readCheckoutProfiles(rawPrefs)
        } else {
            null
        }
        val activeCheckoutProfileId = if (!decryptionFailed) {
            prefs.activeCheckoutProfileId
        } else {
            null
        }
        val checkoutPatternHash = settingsStore.readCheckoutPatternHash(rawPrefs)

        val vipVaultEntries = vipVaultStore?.getAllOnce()
        val vipArchivedRuns = vipRunArchiveStore?.getAllOnce()
        val vipSpecPrefs = vipSpecPrefsStore?.readOnce()?.let { sp ->
            BackupVipSpecPreferences(
                targetUrl = sp.targetUrl,
                extractionMode = sp.extractionMode,
                liteExtractionMode = sp.liteExtractionMode,
            )
        }

        return LocalBackupHelper.serialize(
            prefs = prefs,
            customCounters = backupCustomCounters,
            counterConfigs = configs,
            counterStats = counterStats,
            snapshots = backupSnapshots,
            quietPendingEvents = quietPendingEvents,
            lastMorningSummaryDateKey = lastMorningSummaryDateKey,
            checkoutProfiles = checkoutProfiles,
            activeCheckoutProfileId = activeCheckoutProfileId,
            checkoutPatternHash = checkoutPatternHash,
            vipVaultEntries = vipVaultEntries,
            vipArchivedRuns = vipArchivedRuns,
            vipSpecPreferences = vipSpecPrefs,
        )
    }

    suspend fun importLocalBackupJson(jsonText: String): Boolean =
        importLocalBackupJsonDetailed(jsonText) != null

    suspend fun importLocalBackupJsonDetailed(jsonText: String): BackupSummary? =
        stateWriteMutex.withLock {
            val payload = LocalBackupHelper.parse(jsonText) ?: return@withLock null
            val dao = customCounterDao
            if (dao != null) {
                if (payload.isFullBackup) {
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
                        if (existing == null) dao.insert(entity) else dao.update(entity)
                    }
                }
            }

            if (payload.isFullBackup) {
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
            }

            settingsStore.applyRestoredSettings(payload)

            if (!payload.isFullBackup) {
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

            payload.vipVaultEntries?.let { entries ->
                vipVaultStore?.replaceAll(entries)
            }
            payload.vipArchivedRuns?.let { runs ->
                vipRunArchiveStore?.replaceAll(runs)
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

            notificationHelper.createChannels(payload.alertToneUri)
            onStateChanged()
            payload.summarize()
        }

    suspend fun setCounterParallelEnabled(counterKey: String, enabled: Boolean) {
        when (counterKey) {
            MonitorTarget.KEY_RED -> settingsStore.setBuiltInParallelEnabled(MonitorPreset.VODAFONE_RED, enabled)
            MonitorTarget.KEY_FLEX -> settingsStore.setBuiltInParallelEnabled(MonitorPreset.VODAFONE_FLEX, enabled)
            else -> {
                val dao = customCounterDao ?: return
                val existing = dao.getByKey(counterKey) ?: return
                dao.update(existing.copy(includeInParallel = enabled))
            }
        }
        onStateChanged()
    }

    suspend fun setParallelMonitoringEnabled(enabled: Boolean) {
        settingsStore.setParallelMonitoringEnabled(enabled)
        onStateChanged()
    }

    suspend fun setMonitoringEnabled(enabled: Boolean) {
        settingsStore.setMonitoringEnabled(enabled)
        onStateChanged()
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

    suspend fun updateIntervalSeconds(seconds: Int) = settingsStore.updateIntervalSeconds(seconds)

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

    suspend fun setNotifyOnIncrease(enabled: Boolean) = settingsStore.setNotifyOnIncrease(enabled)
    suspend fun setNotifyOnDecrease(enabled: Boolean) = settingsStore.setNotifyOnDecrease(enabled)
    suspend fun setFlashDropAlertEnabled(enabled: Boolean) = settingsStore.setFlashDropAlertEnabled(enabled)
    suspend fun setFlashDropMinDelta(minDelta: Long) = settingsStore.setFlashDropMinDelta(minDelta)
    suspend fun setQuietHoursEnabled(enabled: Boolean) = settingsStore.setQuietHoursEnabled(enabled)
    suspend fun setQuietStartMinutes(minutes: Int) = settingsStore.setQuietStartMinutes(minutes)
    suspend fun setQuietEndMinutes(minutes: Int) = settingsStore.setQuietEndMinutes(minutes)
    suspend fun setMorningSummaryEnabled(enabled: Boolean) = settingsStore.setMorningSummaryEnabled(enabled)
    suspend fun setSoundEnabled(enabled: Boolean) = settingsStore.setSoundEnabled(enabled)
    suspend fun setVibrationEnabled(enabled: Boolean) = settingsStore.setVibrationEnabled(enabled)

    suspend fun setAlertTone(uri: String, title: String) {
        settingsStore.setAlertTone(uri, title)
        notificationHelper.createChannels(uri)
    }

    suspend fun setThemeMode(mode: AppThemeMode) = settingsStore.setThemeMode(mode)

    suspend fun setThemePalette(palette: AppThemePalette) = settingsStore.setThemePalette(palette)

    suspend fun setAutoVipSnapshotOnDropEnabled(enabled: Boolean) =
        settingsStore.setAutoVipSnapshotOnDropEnabled(enabled)

    suspend fun snoozeAlertsForMinutes(minutes: Int, nowMs: Long = System.currentTimeMillis()) {
        val until = nowMs + (minutes.coerceAtLeast(1).toLong() * 60_000L)
        settingsStore.setAlertsSnoozedUntilMs(until)
        onStateChanged()
    }

    suspend fun clearAlertSnooze() {
        settingsStore.setAlertsSnoozedUntilMs(0L)
        onStateChanged()
    }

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

    /**
     * Permanently deletes a single snapshot record and recalculates the chain of
     * remaining snapshots plus the counter's cached stats so the deleted reading
     * leaves no trace in history, charts, dashboard KPIs, or home widgets.
     */
    suspend fun deleteSnapshotById(snapshotId: Long): Boolean = stateWriteMutex.withLock {
        val target = snapshotDao.getSnapshotById(snapshotId) ?: return@withLock false
        val counterKey = target.counterKey
        val rawPrefs = settingsStore.rawDataFlow.first()
        val currentStats = settingsStore.readCounterStats(rawPrefs, counterKey)

        snapshotDao.deleteSnapshotById(snapshotId)
        settingsStore.removeQuietAlertEvent(counterKey, target.timestampMs)

        val remaining = snapshotDao.getAllByCounterKeyAscOnce(counterKey)
        if (remaining.isEmpty()) {
            settingsStore.resetStats(counterKey)
            onStateChanged()
            return@withLock true
        }

        var prevValidCount: Long? = null
        var minObserved: Long? = null
        var maxObserved: Long? = null
        var increaseCount = 0
        var decreaseCount = 0
        var lastChangedMs: Long? = null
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
                lastAlertTimestampMs = currentStats.lastAlertTimestampMs,
                lastErrorMessage = latestAny.errorMessage,
                totalChecksCount = remaining.size,
                increaseAlertsCount = 0,
                decreaseEventsCount = 0,
                minObservedCount = null,
                maxObservedCount = null,
            )
        } else {
            val hadLaterUnchangedCheck = currentStats.lastCheckTimestampMs != null &&
                currentStats.lastCheckTimestampMs > latestAny.timestampMs &&
                target.timestampMs < currentStats.lastCheckTimestampMs &&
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
                lastAlertTimestampMs = currentStats.lastAlertTimestampMs,
                lastErrorMessage = resolvedError,
                totalChecksCount = maxOf(
                    remaining.size,
                    (currentStats.totalChecksCount - 1).coerceAtLeast(remaining.size),
                ),
                increaseAlertsCount = increaseCount,
                decreaseEventsCount = decreaseCount,
                minObservedCount = minObserved,
                maxObservedCount = maxObserved,
            )
        }

        settingsStore.replaceCounterStats(counterKey, rebuiltStats)
        onStateChanged()
        true
    }

    companion object {
        fun isAlertSnoozed(
            snoozedUntilMs: Long,
            nowMs: Long = System.currentTimeMillis(),
        ): Boolean = snoozedUntilMs > 0L && nowMs < snoozedUntilMs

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
        ): Boolean {
            if (!prefs.flashDropAlertEnabled || previousCount == null || previousCount <= 0L) return false
            if (previousReadingWasZero) return false
            if (direction != ChangeDirection.INCREASED) return false
            return delta >= prefs.flashDropMinDelta.coerceAtLeast(1L)
        }

        fun isZeroReadingFailure(errorMessage: String?): Boolean {
            if (errorMessage.isNullOrBlank()) return false
            return errorMessage.contains("(0)") || errorMessage.contains("ZERO_COUNT")
        }
    }
}
