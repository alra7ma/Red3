package com.example.vip

import android.app.Application
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.isZeroBaselineAnchor
import com.example.model.ChangeDirection
import com.example.model.MonitorTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.lang.ref.WeakReference

data class VipNumbersUiState(
    val targetUrl: String = MonitorTarget.RED_URL,
    val extractionMode: ExtractionMode = ExtractionMode.BATCH28_UPWARD_SCROLL,
    val liteExtractionMode: Boolean = true,
    val activeTab: VipTab = VipTab.EXTRACT,
    val progress: VipExtractionProgress = VipExtractionProgress(),
    val analysisTelemetry: VipAnalysisTelemetry = VipAnalysisTelemetry(),
    val pageLoadPercent: Int = 0,
    val pageParagraphCount: Int = 0,
    val pageDetectedNumbersCount: Int = 0,
    val analysisResult: VipAnalysisResult? = null,
    val newlyArrivedNumbers: Set<String> = emptySet(),
    val baselineRunTimestampMs: Long? = null,
    val baselineRunTitle: String? = null,
    val archivedRuns: List<VipArchivedRun> = emptyList(),
    val firstRunIdsAfterIncrease: Set<String> = emptySet(),
    val activeRunId: String? = null,
    val isAnalyzing: Boolean = false,
    val vaultEntries: List<VipVaultEntry> = emptyList(),
    val webReloadToken: Int = 0,
)

private data class VipSourceSession(
    val activeTab: VipTab = VipTab.EXTRACT,
    val progress: VipExtractionProgress = VipExtractionProgress(),
    val analysisTelemetry: VipAnalysisTelemetry = VipAnalysisTelemetry(),
    val pageLoadPercent: Int = 0,
    val pageParagraphCount: Int = 0,
    val pageDetectedNumbersCount: Int = 0,
    val analysisResult: VipAnalysisResult? = null,
    val newlyArrivedNumbers: Set<String> = emptySet(),
    val baselineRunTimestampMs: Long? = null,
    val baselineRunTitle: String? = null,
    val activeRunId: String? = null,
    val isAnalyzing: Boolean = false,
    val expectedTargetCount: Long? = null,
)

class VipNumbersViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val vaultStore: VipVaultStore =
        (application as? com.example.RedCounterApp)?.container?.vipVaultStore
            ?: VipVaultStore(appContext)
    private val archiveStore: VipRunArchiveStore =
        (application as? com.example.RedCounterApp)?.container?.vipRunArchiveStore
            ?: VipRunArchiveStore(appContext)
    private val specPrefsStore: VipSpecPreferencesStore =
        (application as? com.example.RedCounterApp)?.container?.vipSpecPrefsStore
            ?: VipSpecPreferencesStore(appContext)
    private val monitorRepository = (application as? com.example.RedCounterApp)?.container?.repository

    private val _uiState = MutableStateFlow(VipNumbersUiState())
    val uiState: StateFlow<VipNumbersUiState> = _uiState.asStateFlow()

    private val sessions = mutableMapOf<String, VipSourceSession>()
    private var allVaultEntries: List<VipVaultEntry> = emptyList()
    private var allArchivedRuns: List<VipArchivedRun> = emptyList()
    private var surgeTimestampsByCounterKey: Map<String, List<Long>> = emptyMap()

    private var activeWebViewRef: WeakReference<WebView>? = null
    private val activeWebView: WebView?
        get() = activeWebViewRef?.get()
    private var pendingAutoStartAfterPageLoad: Boolean = false
    private var lastAutoStartedLaunchUrl: String? = null
    private var autoStartDelayJob: Job? = null
    private var batch2WatchdogJob: Job? = null
    @Volatile
    private var watchdogRetryCount: Int = 0

    private var hasPreparedLaunch: Boolean = false
    private var lastHandledLaunchNonce: Long? = null
    private var expectedTargetCount: Long? = null
    @Volatile
    private var extractionEpoch: Long = 0L
    @Volatile
    private var activeBridgeEpoch: Long = 0L
    @Volatile
    private var activeExtractionSource: String = MonitorTarget.RED_URL
    @Volatile
    private var userStoppedManually: Boolean = false
    @Volatile
    private var activePageTrusted: Boolean = false
    @Volatile
    private var expectedHost: String? = null

    private fun vaultForSource(sourceUrl: String): List<VipVaultEntry> {
        val normalized = normalizeVipSourceUrl(sourceUrl)
        return allVaultEntries.filter { normalizeVipSourceUrl(it.sourceUrl) == normalized }
    }

    private fun runsForSource(sourceUrl: String): List<VipArchivedRun> {
        val normalized = normalizeVipSourceUrl(sourceUrl)
        return allArchivedRuns.filter { normalizeVipSourceUrl(it.sourceUrl) == normalized }
    }

    private fun counterKeyForSource(sourceUrl: String): String {
        val normalized = normalizeVipSourceUrl(sourceUrl)
        return if (normalized == normalizeVipSourceUrl(MonitorTarget.FLEX_URL)) {
            MonitorTarget.KEY_FLEX
        } else {
            MonitorTarget.KEY_RED
        }
    }

    private fun surgeTimestampsForSource(sourceUrl: String): List<Long> =
        surgeTimestampsByCounterKey[counterKeyForSource(sourceUrl)].orEmpty()

    private fun computeFirstRunIdsAfterIncrease(
        sourceUrl: String,
        sourceRuns: List<VipArchivedRun> = runsForSource(sourceUrl),
    ): Set<String> = VipRunArchiveSerializer.findFirstRunIdsAfterIncrease(
        runs = sourceRuns,
        surgeTimestampsMs = surgeTimestampsForSource(sourceUrl),
    )

    private fun snapshotSession(state: VipNumbersUiState, stopRunning: Boolean = false): VipSourceSession =
        VipSourceSession(
            activeTab = state.activeTab,
            progress = if (stopRunning && state.progress.isRunning) {
                state.progress.copy(isRunning = false)
            } else {
                state.progress
            },
            analysisTelemetry = state.analysisTelemetry,
            pageLoadPercent = state.pageLoadPercent,
            pageParagraphCount = state.pageParagraphCount,
            pageDetectedNumbersCount = state.pageDetectedNumbersCount,
            analysisResult = state.analysisResult,
            newlyArrivedNumbers = state.newlyArrivedNumbers,
            baselineRunTimestampMs = state.baselineRunTimestampMs,
            baselineRunTitle = state.baselineRunTitle,
            activeRunId = state.activeRunId,
            isAnalyzing = state.isAnalyzing,
            expectedTargetCount = expectedTargetCount,
        )

    private fun computeSourceBaseline(
        sourceUrl: String,
        activeRunId: String?,
        analysisResult: VipAnalysisResult?,
        fallbackNewDrops: Set<String> = emptySet(),
        fallbackBaselineMs: Long? = null,
        fallbackBaselineTitle: String? = null,
    ): Triple<Set<String>, Long?, String?> {
        val sourceRuns = runsForSource(sourceUrl)
        val baseline = VipRunArchiveSerializer.findComparisonBaselineRun(
            runs = sourceRuns,
            currentRunId = activeRunId,
            sourceUrl = sourceUrl,
        )
        val currentAccepted = analysisResult
            ?.analyzedNumbers
            ?.asSequence()
            ?.filter { it.isAccepted }
            ?.map { it.number }
            ?.toSet()
            .orEmpty()
        val newDrops = if (currentAccepted.isNotEmpty() && baseline != null) {
            VipRunArchiveSerializer.computeNewDropSet(
                currentAccepted = currentAccepted,
                previousAccepted = baseline.acceptedNumbers.toSet(),
            )
        } else if (baseline == null) {
            emptySet()
        } else {
            fallbackNewDrops
        }
        return Triple(
            newDrops,
            baseline?.timestampMs ?: fallbackBaselineMs,
            baseline?.sourceTitle ?: fallbackBaselineTitle,
        )
    }

    init {
        viewModelScope.launch {
            val saved = specPrefsStore.readOnce()
            val normalizedSavedUrl = normalizeVipSourceUrl(saved.targetUrl)
            _uiState.update { state ->
                val resolvedUrl = if (hasPreparedLaunch) {
                    normalizeVipSourceUrl(state.targetUrl)
                } else {
                    normalizedSavedUrl
                }
                val (newDrops, baseMs, baseTitle) = computeSourceBaseline(
                    sourceUrl = resolvedUrl,
                    activeRunId = state.activeRunId,
                    analysisResult = state.analysisResult,
                )
                val resolvedRuns = runsForSource(resolvedUrl)
                state.copy(
                    targetUrl = resolvedUrl,
                    extractionMode = saved.extractionMode,
                    liteExtractionMode = true,
                    vaultEntries = vaultForSource(resolvedUrl),
                    archivedRuns = resolvedRuns,
                    firstRunIdsAfterIncrease = computeFirstRunIdsAfterIncrease(resolvedUrl, resolvedRuns),
                    newlyArrivedNumbers = newDrops,
                    baselineRunTimestampMs = baseMs,
                    baselineRunTitle = baseTitle,
                )
            }
        }
        viewModelScope.launch {
            vaultStore.entriesFlow.collect { entries ->
                allVaultEntries = entries
                _uiState.update { state ->
                    state.copy(vaultEntries = vaultForSource(state.targetUrl))
                }
            }
        }
        viewModelScope.launch {
            archiveStore.runsFlow.collect { runs ->
                allArchivedRuns = runs
                _uiState.update { state ->
                    val activeSource = normalizeVipSourceUrl(state.targetUrl)
                    val sourceRuns = runsForSource(activeSource)
                    val (newDrops, baseMs, baseTitle) = computeSourceBaseline(
                        sourceUrl = activeSource,
                        activeRunId = state.activeRunId,
                        analysisResult = state.analysisResult,
                        fallbackNewDrops = state.newlyArrivedNumbers,
                        fallbackBaselineMs = state.baselineRunTimestampMs,
                        fallbackBaselineTitle = state.baselineRunTitle,
                    )
                    state.copy(
                        archivedRuns = sourceRuns,
                        firstRunIdsAfterIncrease = computeFirstRunIdsAfterIncrease(activeSource, sourceRuns),
                        newlyArrivedNumbers = newDrops,
                        baselineRunTimestampMs = baseMs,
                        baselineRunTitle = baseTitle,
                    )
                }
            }
        }
        monitorRepository?.let { repo ->
            viewModelScope.launch {
                combine(repo.allSnapshotsFlow, repo.countersFlow) { snapshots, counters ->
                    val map = HashMap<String, MutableSet<Long>>()
                    val postZeroByCounter = snapshots
                        .groupBy { it.counterKey }
                        .mapValues { (_, list) ->
                            com.example.data.MonitorChainAnalytics.findPostZeroReadingTimestamps(list)
                        }
                    for (snap in snapshots) {
                        if (snap.isZeroBaselineAnchor()) continue
                        val excluded = postZeroByCounter[snap.counterKey].orEmpty()
                        if (snap.timestampMs in excluded) continue
                        if (snap.direction == ChangeDirection.INCREASED &&
                            snap.delta >= MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong() &&
                            (snap.currentCount ?: 0L) >= MonitorTarget.MIN_VALID_COUNT &&
                            snap.previousCount != null &&
                            snap.previousCount >= MonitorTarget.MIN_VALID_COUNT
                        ) {
                            map.getOrPut(snap.counterKey) { LinkedHashSet() }.add(snap.timestampMs)
                        }
                    }
                    for (counter in counters) {
                        val excluded = postZeroByCounter[counter.key].orEmpty()
                        counter.stats.lastSuddenIncreaseTimestampMs
                            ?.takeIf { it !in excluded }
                            ?.let { ts ->
                                map.getOrPut(counter.key) { LinkedHashSet() }.add(ts)
                            }
                    }
                    map.mapValues { (_, set) -> set.sorted() }
                }.collect { groupedSurges ->
                    surgeTimestampsByCounterKey = groupedSurges
                    _uiState.update { state ->
                        val activeSource = normalizeVipSourceUrl(state.targetUrl)
                        state.copy(
                            firstRunIdsAfterIncrease = computeFirstRunIdsAfterIncrease(
                                sourceUrl = activeSource,
                                sourceRuns = state.archivedRuns,
                            )
                        )
                    }
                }
            }
        }
    }

    fun prepareLaunchIfNeeded(
        launchNonce: Long,
        initialUrl: String?,
        autoStartOnOpen: Boolean,
        targetCount: Long? = null,
    ) {
        if (lastHandledLaunchNonce == launchNonce) {
            updateExpectedTargetCount(targetCount)
            return
        }
        lastHandledLaunchNonce = launchNonce
        prepareLaunch(
            initialUrl = initialUrl,
            autoStartOnOpen = autoStartOnOpen,
            targetCount = targetCount,
        )
    }

    fun prepareLaunch(
        initialUrl: String?,
        autoStartOnOpen: Boolean,
        targetCount: Long? = null,
    ) {
        autoStartDelayJob?.cancel()
        batch2WatchdogJob?.cancel()
        watchdogRetryCount = 0
        extractionEpoch += 1L
        activeBridgeEpoch = extractionEpoch
        hasPreparedLaunch = true
        userStoppedManually = false
        activePageTrusted = false
        val previousState = _uiState.value
        val previousSource = normalizeVipSourceUrl(previousState.targetUrl)
        val resolvedUrl = normalizeVipSourceUrl(
            initialUrl?.takeIf { it.startsWith("https://") }
                ?: previousState.targetUrl.ifBlank { MonitorTarget.RED_URL }
        )
        val isSwitchingSource = resolvedUrl != previousSource
        if (isSwitchingSource) {
            sessions[previousSource] = snapshotSession(previousState, stopRunning = true)
            activeWebView?.post {
                activeWebView?.evaluateJavascript(VipBatchScrollScript.buildStopJs(), null)
            }
        }
        activeExtractionSource = resolvedUrl
        val destinationSession = if (isSwitchingSource) {
            sessions[resolvedUrl] ?: VipSourceSession()
        } else {
            snapshotSession(previousState)
        }
        expectedTargetCount = targetCount?.takeIf { it > 0L } ?: destinationSession.expectedTargetCount
        expectedHost = runCatching { Uri.parse(resolvedUrl).host?.lowercase() }.getOrNull()
        pendingAutoStartAfterPageLoad = autoStartOnOpen
        lastAutoStartedLaunchUrl = if (autoStartOnOpen) resolvedUrl else null

        val (newDrops, baseMs, baseTitle) = computeSourceBaseline(
            sourceUrl = resolvedUrl,
            activeRunId = destinationSession.activeRunId,
            analysisResult = destinationSession.analysisResult,
            fallbackNewDrops = destinationSession.newlyArrivedNumbers,
            fallbackBaselineMs = destinationSession.baselineRunTimestampMs,
            fallbackBaselineTitle = destinationSession.baselineRunTitle,
        )

        _uiState.update { state ->
            state.copy(
                targetUrl = resolvedUrl,
                activeTab = if (autoStartOnOpen) VipTab.EXTRACT else destinationSession.activeTab,
                pageLoadPercent = 0,
                pageParagraphCount = destinationSession.pageParagraphCount,
                pageDetectedNumbersCount = destinationSession.pageDetectedNumbersCount,
                analysisTelemetry = destinationSession.analysisTelemetry,
                analysisResult = destinationSession.analysisResult,
                newlyArrivedNumbers = newDrops,
                baselineRunTimestampMs = baseMs,
                baselineRunTitle = baseTitle,
                activeRunId = destinationSession.activeRunId,
                isAnalyzing = destinationSession.isAnalyzing,
                archivedRuns = runsForSource(resolvedUrl),
                firstRunIdsAfterIncrease = computeFirstRunIdsAfterIncrease(resolvedUrl),
                vaultEntries = vaultForSource(resolvedUrl),
                progress = if (autoStartOnOpen) {
                    VipExtractionProgress(
                        isRunning = true,
                        stagnantLimit = VipBatchScrollScript.STAGNANT_SCROLL_LIMIT,
                        targetCount = expectedTargetCount,
                        statusText = "جاري البدء تلقائيًا…",
                    )
                } else {
                    destinationSession.progress.copy(
                        targetCount = expectedTargetCount,
                        errorText = null,
                    )
                },
                webReloadToken = state.webReloadToken + 1,
            )
        }
        viewModelScope.launch {
            specPrefsStore.saveTargetAndMode(
                targetUrl = resolvedUrl,
                extractionMode = ExtractionMode.BATCH28_UPWARD_SCROLL,
            )
        }
    }

    fun updateExpectedTargetCount(targetCount: Long?) {
        val normalized = targetCount?.takeIf { it > 0L }
        if (expectedTargetCount == normalized && _uiState.value.progress.targetCount == normalized) {
            return
        }
        expectedTargetCount = normalized
        _uiState.update { state ->
            state.copy(progress = state.progress.copy(targetCount = normalized))
        }
        if (_uiState.value.progress.isRunning && activePageTrusted) {
            activeWebView?.post {
                activeWebView?.evaluateJavascript(
                    VipBatchScrollScript.buildUpdateTargetCountJs(normalized),
                    null,
                )
            }
        }
    }

    fun attachWebView(webView: WebView) {
        activeWebViewRef = WeakReference(webView)
    }

    fun detachWebView(webView: WebView) {
        if (activeWebViewRef?.get() === webView) {
            activePageTrusted = false
            activeWebViewRef?.clear()
            activeWebViewRef = null
        }
    }

    override fun onCleared() {
        autoStartDelayJob?.cancel()
        batch2WatchdogJob?.cancel()
        activePageTrusted = false
        activeWebViewRef?.clear()
        activeWebViewRef = null
        super.onCleared()
    }

    fun setActiveTab(tab: VipTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun setLiteExtractionMode(enabled: Boolean) {
        _uiState.update { it.copy(liteExtractionMode = true) }
        viewModelScope.launch {
            specPrefsStore.saveLiteExtractionMode(true)
        }
    }

    fun loadArchivedRun(run: VipArchivedRun) {
        val runSource = normalizeVipSourceUrl(run.sourceUrl)
        val isMergedAllRuns = run.id == VipRunArchiveSerializer.ALL_RUNS_MERGED_ID
        viewModelScope.launch {
            if (normalizeVipSourceUrl(_uiState.value.targetUrl) == runSource) {
                _uiState.update { it.copy(isAnalyzing = true) }
            }
            val result = withContext(Dispatchers.Default) {
                archiveStore.loadArchivedResult(run)
            }
            val (newDrops, baseMs, baseTitle) = if (isMergedAllRuns) {
                Triple<Set<String>, Long?, String?>(emptySet(), null, null)
            } else {
                computeSourceBaseline(
                    sourceUrl = runSource,
                    activeRunId = run.id,
                    analysisResult = result,
                )
            }
            val notice = if (isMergedAllRuns) {
                "تم عرض مجموع كل الجولات (${result.acceptedCount} رقم مقبول بدون تكرار)"
            } else {
                "تم استعادة جولة الأرشيف (${run.acceptedCount} رقم مقبول)"
            }
            val prevSession = sessions[runSource] ?: VipSourceSession()
            val updatedSession = prevSession.copy(
                activeTab = VipTab.REGISTRY,
                activeRunId = run.id,
                analysisResult = result,
                newlyArrivedNumbers = newDrops,
                baselineRunTimestampMs = baseMs,
                baselineRunTitle = baseTitle,
                isAnalyzing = false,
                progress = prevSession.progress.copy(
                    completionNotice = notice,
                    errorText = null,
                ),
            )
            sessions[runSource] = updatedSession
            if (normalizeVipSourceUrl(_uiState.value.targetUrl) == runSource) {
                _uiState.update { state ->
                    state.copy(
                        isAnalyzing = false,
                        activeTab = VipTab.REGISTRY,
                        activeRunId = run.id,
                        analysisResult = result,
                        newlyArrivedNumbers = newDrops,
                        baselineRunTimestampMs = baseMs,
                        baselineRunTitle = baseTitle,
                        progress = state.progress.copy(
                            completionNotice = notice,
                            errorText = null,
                        ),
                    )
                }
            }
        }
    }

    fun deleteArchivedRun(runId: String) {
        viewModelScope.launch {
            archiveStore.deleteRun(runId)
        }
    }

    fun clearArchivedRuns() {
        val activeSource = normalizeVipSourceUrl(_uiState.value.targetUrl)
        viewModelScope.launch {
            archiveStore.clearAllForSource(activeSource)
        }
    }

    fun updatePageLoadPercent(percent: Int) {
        _uiState.update { it.copy(pageLoadPercent = percent.coerceIn(0, 100)) }
    }

    fun onWebProgressChanged(percent: Int, currentUrl: String?) {
        val clamped = percent.coerceIn(0, 100)
        updatePageLoadPercent(clamped)
        if (pendingAutoStartAfterPageLoad &&
            clamped >= 95 &&
            currentUrl != null &&
            currentUrl != "about:blank" &&
            currentUrl.startsWith("https://")
        ) {
            pendingAutoStartAfterPageLoad = false
            scheduleDelayedAutoStart()
        }
    }

    private fun scheduleDelayedAutoStart() {
        if (userStoppedManually) return
        autoStartDelayJob?.cancel()
        _uiState.update { state ->
            state.copy(
                progress = state.progress.copy(
                    isRunning = true,
                    statusText = "سيبدأ الفرز تلقائياً بعد ثانية…",
                    errorText = null,
                )
            )
        }
        autoStartDelayJob = viewModelScope.launch {
            delay(1_000L)
            if (!userStoppedManually && activeWebView != null) {
                startBatchScrollExtraction(allowEarlyDomStart = true, isAutoTrigger = true)
            }
        }
    }

    private fun isTrustedVipPageUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val parsed = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        if (parsed.scheme?.equals("https", ignoreCase = true) != true) return false
        val host = parsed.host?.lowercase() ?: return false
        val configuredHost = expectedHost ?: runCatching {
            Uri.parse(_uiState.value.targetUrl).host?.lowercase()
        }.getOrNull()
        return configuredHost != null && host == configuredHost
    }

    fun reloadAndStartExtraction(resetWatchdogRetries: Boolean = true) {
        autoStartDelayJob?.cancel()
        batch2WatchdogJob?.cancel()
        if (resetWatchdogRetries) {
            watchdogRetryCount = 0
        }
        extractionEpoch += 1L
        activeBridgeEpoch = extractionEpoch
        val activeSource = normalizeVipSourceUrl(_uiState.value.targetUrl)
        activeExtractionSource = activeSource
        userStoppedManually = false
        activePageTrusted = false
        pendingAutoStartAfterPageLoad = true
        lastAutoStartedLaunchUrl = activeSource
        expectedHost = runCatching { Uri.parse(activeSource).host?.lowercase() }.getOrNull()
        activeWebView?.post {
            activeWebView?.evaluateJavascript(VipBatchScrollScript.buildStopJs(), null)
        }
        _uiState.update {
            it.copy(
                activeTab = VipTab.EXTRACT,
                pageLoadPercent = 0,
                progress = VipExtractionProgress(
                    isRunning = true,
                    stagnantLimit = VipBatchScrollScript.STAGNANT_SCROLL_LIMIT,
                    targetCount = expectedTargetCount,
                    statusText = "جاري التحديث والفرز…",
                ),
                webReloadToken = it.webReloadToken + 1,
            )
        }
    }

    fun onWebPageStarted(url: String? = null) {
        activePageTrusted = if (url != null) isTrustedVipPageUrl(url) else false
        updatePageLoadPercent(10)
    }

    fun onWebPageError(message: String) {
        autoStartDelayJob?.cancel()
        batch2WatchdogJob?.cancel()
        activePageTrusted = false
        pendingAutoStartAfterPageLoad = false
        _uiState.update { state ->
            state.copy(
                progress = state.progress.copy(
                    isRunning = false,
                    errorText = "تعذر تحميل صفحة الأرقام: $message",
                ),
            )
        }
    }

    fun onWebPageFinished(loadedUrl: String?) {
        val trusted = isTrustedVipPageUrl(loadedUrl)
        activePageTrusted = trusted
        updatePageLoadPercent(100)
        if (!trusted) {
            pendingAutoStartAfterPageLoad = false
            return
        }
        inspectParagraphCounts()
        if (pendingAutoStartAfterPageLoad) {
            pendingAutoStartAfterPageLoad = false
            scheduleDelayedAutoStart()
        }
    }

    fun inspectParagraphCounts() {
        if (!activePageTrusted) return
        val wv = activeWebView ?: return
        wv.post {
            if (!activePageTrusted) return@post
            wv.evaluateJavascript(VipBatchScrollScript.buildCountParagraphsJs()) { rawJson ->
                val clean = rawJson?.trim('"')?.replace("\\\"", "\"")?.replace("\\\\", "\\")
                    ?: return@evaluateJavascript
                runCatching {
                    val obj = JSONObject(clean)
                    val paragraphs = obj.optInt("paragraphs", 0)
                    val detected = obj.optInt("detected", 0)
                    _uiState.update {
                        it.copy(
                            pageParagraphCount = paragraphs,
                            pageDetectedNumbersCount = detected,
                        )
                    }
                }
            }
        }
    }

    fun startBatchScrollExtraction(
        allowEarlyDomStart: Boolean = true,
        isAutoTrigger: Boolean = false,
    ) {
        if (!isAutoTrigger) {
            autoStartDelayJob?.cancel()
            watchdogRetryCount = 0
        }
        val wv = activeWebView
        if (wv == null) {
            _uiState.update {
                it.copy(
                    progress = it.progress.copy(
                        isRunning = false,
                        errorText = "المحرك غير جاهز بعد، أعد المحاولة بعد لحظة.",
                    )
                )
            }
            return
        }
        val minReadyPercent = if (allowEarlyDomStart) 95 else 99
        if (_uiState.value.pageLoadPercent in 1 until minReadyPercent) {
            pendingAutoStartAfterPageLoad = true
            _uiState.update {
                it.copy(
                    progress = VipExtractionProgress(
                        isRunning = true,
                        stagnantLimit = VipBatchScrollScript.STAGNANT_SCROLL_LIMIT,
                        targetCount = expectedTargetCount,
                        statusText = "بانتظار جاهزية الصفحة…",
                    )
                )
            }
            return
        }
        pendingAutoStartAfterPageLoad = false
        userStoppedManually = false
        extractionEpoch += 1L
        activeBridgeEpoch = extractionEpoch
        activeExtractionSource = normalizeVipSourceUrl(_uiState.value.targetUrl)
        val targetSnapshot = expectedTargetCount
        _uiState.update {
            it.copy(
                progress = VipExtractionProgress(
                    isRunning = true,
                    batchNumber = 1,
                    scrollIndex = 0,
                    stagnantCount = 0,
                    stagnantLimit = VipBatchScrollScript.STAGNANT_SCROLL_LIMIT,
                    detectedCount = 0,
                    targetCount = targetSnapshot,
                    statusText = if (targetSnapshot != null) {
                        "فرز نحو $targetSnapshot…"
                    } else {
                        "جاري الفرز…"
                    },
                )
            )
        }
        wv.post {
            wv.evaluateJavascript(
                VipBatchScrollScript.buildBatch28ScrollJs(
                    targetCount = targetSnapshot,
                    liteMode = true,
                    preScrollDelayMs = if (isAutoTrigger) 0L else 400L,
                ),
                null,
            )
        }
        batch2WatchdogJob?.cancel()
        batch2WatchdogJob = viewModelScope.launch {
            delay(6_000L)
            val snap = _uiState.value
            if (snap.progress.isRunning &&
                !snap.isAnalyzing &&
                snap.progress.batchNumber < 2 &&
                !userStoppedManually &&
                watchdogRetryCount < 10
            ) {
                watchdogRetryCount += 1
                reloadAndStartExtraction(resetWatchdogRetries = false)
            }
        }
    }

    fun stopBatchScrollExtraction() {
        autoStartDelayJob?.cancel()
        batch2WatchdogJob?.cancel()
        pendingAutoStartAfterPageLoad = false
        userStoppedManually = true
        _uiState.update {
            it.copy(
                progress = it.progress.copy(
                    isRunning = false,
                    statusText = "تم إيقاف الاستخراج",
                )
            )
        }
        val wv = activeWebView ?: return
        wv.post {
            wv.evaluateJavascript(VipBatchScrollScript.buildStopJs()) { rawResult ->
                val result = rawResult?.trim('"')
                if (result == "stopped_idle") {
                    _uiState.update { state ->
                        state.copy(
                            isAnalyzing = false,
                            progress = state.progress.copy(
                                isRunning = false,
                                completionNotice = if (state.analysisResult == null) {
                                    "تم إيقاف الاستخراج"
                                } else {
                                    state.progress.completionNotice
                                },
                            ),
                        )
                    }
                }
            }
        }
    }

    fun toggleVaultItem(item: AnalyzedNumber, onToggled: (Boolean) -> Unit = {}) {
        val activeSource = normalizeVipSourceUrl(_uiState.value.targetUrl)
        viewModelScope.launch {
            val added = vaultStore.toggleNumber(
                number = item.number,
                groupCode = item.primaryGroup.code,
                ruleCode = item.primaryRule?.code.orEmpty(),
                sourceUrl = activeSource,
            )
            onToggled(added)
        }
    }

    fun updateVaultNote(number: String, note: String) {
        val activeSource = normalizeVipSourceUrl(_uiState.value.targetUrl)
        viewModelScope.launch {
            vaultStore.updateNote(number, note, sourceUrl = activeSource)
        }
    }

    fun addAllAcceptedToVault(
        items: List<AnalyzedNumber>,
        onCompleted: (Int) -> Unit = {},
    ) {
        if (items.isEmpty()) {
            onCompleted(0)
            return
        }
        val activeSource = normalizeVipSourceUrl(_uiState.value.targetUrl)
        viewModelScope.launch {
            val addedCount = vaultStore.addAll(
                items = items,
                sourceUrl = activeSource,
            )
            onCompleted(addedCount)
        }
    }

    fun removeFromVault(number: String) {
        val activeSource = normalizeVipSourceUrl(_uiState.value.targetUrl)
        viewModelScope.launch {
            vaultStore.removeNumber(number, sourceUrl = activeSource)
        }
    }

    fun clearVault() {
        val activeSource = normalizeVipSourceUrl(_uiState.value.targetUrl)
        viewModelScope.launch {
            vaultStore.clearAllForSource(activeSource)
        }
    }

    private fun runHtmlAnalysis(
        sourceUrl: String,
        html: String,
        completionNotice: String?,
        stoppedManually: Boolean,
    ) {
        val normalizedSource = normalizeVipSourceUrl(sourceUrl)
        viewModelScope.launch {
            if (normalizeVipSourceUrl(_uiState.value.targetUrl) == normalizedSource) {
                _uiState.update {
                    it.copy(
                        isAnalyzing = true,
                        analysisTelemetry = VipAnalysisTelemetry(),
                    )
                }
            }
            val result = withContext(Dispatchers.Default) {
                SpecAnalyzer.analyzeHtmlFast(
                    rawHtml = html,
                    includeExtendedPartitions = isFlexVipSource(normalizedSource),
                ) { telemetry ->
                    if (normalizeVipSourceUrl(_uiState.value.targetUrl) == normalizedSource) {
                        _uiState.update { state ->
                            if (state.analysisTelemetry.analyzedCount == telemetry.analyzedCount &&
                                state.analysisTelemetry.totalCount == telemetry.totalCount
                            ) state else state.copy(analysisTelemetry = telemetry)
                        }
                    }
                }
            }
            val hasSortedNumbers = result.analyzedNumbers.isNotEmpty()

            val savedRun = if (hasSortedNumbers && result.acceptedCount > 0) {
                val sourceTitle = vipSourceDisplayTitle(normalizedSource)
                val isFirstAfterIncrease = VipRunArchiveSerializer.shouldMarkNewRunAsFirstAfterIncrease(
                    existingRunsForSource = runsForSource(normalizedSource),
                    surgeTimestampsMs = surgeTimestampsForSource(normalizedSource),
                    newRunTimestampMs = result.analyzedAtMs,
                )
                runCatching {
                    archiveStore.saveRun(
                        result = result,
                        sourceTitle = sourceTitle,
                        sourceUrl = normalizedSource,
                        isAutoSnapshot = false,
                        isFirstAfterIncrease = isFirstAfterIncrease,
                    )
                }.getOrNull()
            } else null

            val (newDrops, baseMs, baseTitle) = computeSourceBaseline(
                sourceUrl = normalizedSource,
                activeRunId = savedRun?.id,
                analysisResult = result,
            )

            val prevSession = sessions[normalizedSource] ?: VipSourceSession()
            val updatedSession = prevSession.copy(
                isAnalyzing = false,
                activeTab = if (hasSortedNumbers) VipTab.REGISTRY else prevSession.activeTab,
                activeRunId = savedRun?.id ?: prevSession.activeRunId,
                analysisResult = if (hasSortedNumbers || prevSession.analysisResult == null) {
                    result
                } else {
                    prevSession.analysisResult
                },
                newlyArrivedNumbers = if (hasSortedNumbers) newDrops else prevSession.newlyArrivedNumbers,
                baselineRunTimestampMs = if (hasSortedNumbers) baseMs else prevSession.baselineRunTimestampMs,
                baselineRunTitle = if (hasSortedNumbers) baseTitle else prevSession.baselineRunTitle,
                pageParagraphCount = maxOf(prevSession.pageParagraphCount, result.extraction.sourceParagraphCount),
                pageDetectedNumbersCount = if (hasSortedNumbers) {
                    result.analyzedNumbers.size
                } else {
                    prevSession.pageDetectedNumbersCount
                },
                progress = prevSession.progress.copy(
                    isRunning = false,
                    completionNotice = completionNotice,
                    errorText = if (!hasSortedNumbers && !stoppedManually) {
                        "لم يتم العثور على أرقام 010xxxxxxxx."
                    } else null,
                ),
            )
            sessions[normalizedSource] = updatedSession

            if (normalizeVipSourceUrl(_uiState.value.targetUrl) == normalizedSource) {
                _uiState.update { state ->
                    state.copy(
                        isAnalyzing = false,
                        activeTab = if (hasSortedNumbers) VipTab.REGISTRY else state.activeTab,
                        activeRunId = savedRun?.id ?: state.activeRunId,
                        analysisResult = if (hasSortedNumbers || state.analysisResult == null) {
                            result
                        } else {
                            state.analysisResult
                        },
                        newlyArrivedNumbers = if (hasSortedNumbers) newDrops else state.newlyArrivedNumbers,
                        baselineRunTimestampMs = if (hasSortedNumbers) baseMs else state.baselineRunTimestampMs,
                        baselineRunTitle = if (hasSortedNumbers) baseTitle else state.baselineRunTitle,
                        pageParagraphCount = maxOf(state.pageParagraphCount, result.extraction.sourceParagraphCount),
                        pageDetectedNumbersCount = if (hasSortedNumbers) {
                            result.analyzedNumbers.size
                        } else {
                            state.pageDetectedNumbersCount
                        },
                        progress = state.progress.copy(
                            isRunning = false,
                            completionNotice = completionNotice,
                            errorText = if (!hasSortedNumbers && !stoppedManually) {
                                "لم يتم العثور على أرقام 010xxxxxxxx."
                            } else null,
                        ),
                    )
                }
            }
        }
    }

    inner class WebExtractorJsBridge {
        @JavascriptInterface
        fun onProgress(
            batch: Int,
            scrollIndex: Int,
            stagnant: Int,
            detectedCount: Int,
            paragraphCount: Int,
            message: String,
        ) {
            if (!activePageTrusted || userStoppedManually || activeBridgeEpoch != extractionEpoch) return
            if (normalizeVipSourceUrl(_uiState.value.targetUrl) != activeExtractionSource) return
            if (batch >= 2) {
                batch2WatchdogJob?.cancel()
                watchdogRetryCount = 0
            }
            _uiState.update { state ->
                state.copy(
                    pageParagraphCount = maxOf(state.pageParagraphCount, paragraphCount),
                    pageDetectedNumbersCount = detectedCount,
                    progress = state.progress.copy(
                        isRunning = true,
                        batchNumber = batch,
                        scrollIndex = scrollIndex,
                        stagnantCount = stagnant,
                        stagnantLimit = VipBatchScrollScript.STAGNANT_SCROLL_LIMIT,
                        detectedCount = detectedCount,
                        targetCount = expectedTargetCount,
                        statusText = message,
                        errorText = null,
                    ),
                )
            }
        }

        @JavascriptInterface
        fun onFinished(htmlChunks: String, detectedCount: Int, reason: String) {
            if (!activePageTrusted || activeBridgeEpoch != extractionEpoch) return
            val runSource = activeExtractionSource
            if (normalizeVipSourceUrl(_uiState.value.targetUrl) != runSource) return
            batch2WatchdogJob?.cancel()
            val wasManualStop = userStoppedManually
            _uiState.update { state ->
                state.copy(
                    progress = state.progress.copy(
                        isRunning = false,
                        detectedCount = detectedCount,
                        statusText = reason,
                    )
                )
            }
            runHtmlAnalysis(
                sourceUrl = runSource,
                html = htmlChunks,
                completionNotice = reason,
                stoppedManually = wasManualStop,
            )
        }

        @JavascriptInterface
        fun onError(errorMessage: String) {
            if (!activePageTrusted || activeBridgeEpoch != extractionEpoch) return
            if (normalizeVipSourceUrl(_uiState.value.targetUrl) != activeExtractionSource) return
            batch2WatchdogJob?.cancel()
            _uiState.update { state ->
                state.copy(
                    progress = state.progress.copy(
                        isRunning = false,
                        errorText = "تعذر السحب التلقائي: $errorMessage",
                    )
                )
            }
        }
    }
}
