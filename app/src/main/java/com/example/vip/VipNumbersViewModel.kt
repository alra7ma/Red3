package com.example.vip

import android.app.Application
import android.content.Context
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.model.MonitorTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.lang.ref.WeakReference

data class VipNumbersUiState(
    val targetUrl: String = MonitorTarget.RED_URL,
    val extractionMode: ExtractionMode = ExtractionMode.BATCH28_UPWARD_SCROLL,
    val liteExtractionMode: Boolean = false,
    val activeTab: VipTab = VipTab.EXTRACT,
    val progress: VipExtractionProgress = VipExtractionProgress(),
    val analysisTelemetry: VipAnalysisTelemetry = VipAnalysisTelemetry(),
    val pageLoadPercent: Int = 0,
    val pageParagraphCount: Int = 0,
    val pageDetectedNumbersCount: Int = 0,
    val analysisResult: VipAnalysisResult? = null,
    val metricsByNumber: Map<String, VipNumberMetrics> = emptyMap(),
    val newlyArrivedNumbers: Set<String> = emptySet(),
    val baselineRunTimestampMs: Long? = null,
    val baselineRunTitle: String? = null,
    val archivedRuns: List<VipArchivedRun> = emptyList(),
    val activeRunId: String? = null,
    val isAnalyzing: Boolean = false,
    val vaultEntries: List<VipVaultEntry> = emptyList(),
    val webReloadToken: Int = 0,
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

    private val _uiState = MutableStateFlow(VipNumbersUiState())
    val uiState: StateFlow<VipNumbersUiState> = _uiState.asStateFlow()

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
    private var userStoppedManually: Boolean = false
    @Volatile
    private var activePageTrusted: Boolean = false
    @Volatile
    private var expectedHost: String? = null

    init {
        viewModelScope.launch {
            val saved = specPrefsStore.readOnce()
            _uiState.update { state ->
                state.copy(
                    targetUrl = if (hasPreparedLaunch) state.targetUrl else saved.targetUrl,
                    extractionMode = saved.extractionMode,
                    liteExtractionMode = saved.liteExtractionMode,
                )
            }
        }
        viewModelScope.launch {
            vaultStore.entriesFlow.collect { entries ->
                _uiState.update { it.copy(vaultEntries = entries) }
            }
        }
        viewModelScope.launch {
            archiveStore.runsFlow.collect { runs ->
                _uiState.update { state ->
                    val currentAccepted = state.analysisResult
                        ?.analyzedNumbers
                        ?.asSequence()
                        ?.filter { it.isAccepted }
                        ?.map { it.number }
                        ?.toSet()
                        .orEmpty()
                    val baseline = VipRunArchiveSerializer.findComparisonBaselineRun(
                        runs = runs,
                        currentRunId = state.activeRunId,
                        sourceUrl = state.targetUrl,
                    )
                    val newDrops = if (currentAccepted.isNotEmpty() && baseline != null) {
                        VipRunArchiveSerializer.computeNewDropSet(
                            currentAccepted = currentAccepted,
                            previousAccepted = baseline.acceptedNumbers.toSet(),
                        )
                    } else {
                        state.newlyArrivedNumbers
                    }
                    state.copy(
                        archivedRuns = runs,
                        newlyArrivedNumbers = newDrops,
                        baselineRunTimestampMs = baseline?.timestampMs ?: state.baselineRunTimestampMs,
                        baselineRunTitle = baseline?.sourceTitle ?: state.baselineRunTitle,
                    )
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
        hasPreparedLaunch = true
        userStoppedManually = false
        activePageTrusted = false
        expectedTargetCount = targetCount?.takeIf { it > 0L }
        val resolvedUrl = initialUrl?.takeIf { it.startsWith("https://") }
            ?: _uiState.value.targetUrl.ifBlank { MonitorTarget.RED_URL }
        expectedHost = runCatching { Uri.parse(resolvedUrl).host?.lowercase() }.getOrNull()
        pendingAutoStartAfterPageLoad = autoStartOnOpen
        lastAutoStartedLaunchUrl = if (autoStartOnOpen) resolvedUrl else null
        _uiState.update { state ->
            state.copy(
                targetUrl = resolvedUrl,
                activeTab = VipTab.EXTRACT,
                pageLoadPercent = 0,
                progress = if (autoStartOnOpen) {
                    VipExtractionProgress(
                        isRunning = true,
                        stagnantLimit = VipBatchScrollScript.STAGNANT_SCROLL_LIMIT,
                        targetCount = expectedTargetCount,
                        statusText = "جاري البدء تلقائيًا…",
                    )
                } else {
                    state.progress.copy(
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
        _uiState.update { it.copy(liteExtractionMode = enabled) }
        viewModelScope.launch {
            specPrefsStore.saveLiteExtractionMode(enabled)
        }
    }

    fun loadArchivedRun(run: VipArchivedRun) {
        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzing = true) }
            val result = withContext(Dispatchers.Default) {
                archiveStore.loadArchivedResult(run)
            }
            val metrics = withContext(Dispatchers.Default) {
                result.analyzedNumbers
                    .filter { it.isAccepted }
                    .associate { it.number to VipMetricsCalculator.computeMetrics(it) }
            }
            val baseline = VipRunArchiveSerializer.findComparisonBaselineRun(
                runs = _uiState.value.archivedRuns,
                currentRunId = run.id,
                sourceUrl = run.sourceUrl.ifBlank { _uiState.value.targetUrl },
            )
            val currentAccepted = result.analyzedNumbers.filter { it.isAccepted }.map { it.number }.toSet()
            val newDrops = if (baseline != null) {
                VipRunArchiveSerializer.computeNewDropSet(currentAccepted, baseline.acceptedNumbers.toSet())
            } else emptySet()

            _uiState.update { state ->
                state.copy(
                    isAnalyzing = false,
                    activeTab = VipTab.REGISTRY,
                    activeRunId = run.id,
                    analysisResult = result,
                    metricsByNumber = metrics,
                    newlyArrivedNumbers = newDrops,
                    baselineRunTimestampMs = baseline?.timestampMs,
                    baselineRunTitle = baseline?.sourceTitle,
                    progress = state.progress.copy(
                        completionNotice = "تم استعادة جولة الأرشيف (${run.acceptedCount} رقم مقبول)",
                        errorText = null,
                    ),
                )
            }
        }
    }

    fun deleteArchivedRun(runId: String) {
        viewModelScope.launch {
            archiveStore.deleteRun(runId)
        }
    }

    fun clearArchivedRuns() {
        viewModelScope.launch {
            archiveStore.clearAll()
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
        userStoppedManually = false
        activePageTrusted = false
        pendingAutoStartAfterPageLoad = true
        lastAutoStartedLaunchUrl = _uiState.value.targetUrl
        expectedHost = runCatching { Uri.parse(_uiState.value.targetUrl).host?.lowercase() }.getOrNull()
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
                    liteMode = _uiState.value.liteExtractionMode,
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
        viewModelScope.launch {
            val added = vaultStore.toggleNumber(
                number = item.number,
                groupCode = item.primaryGroup.code,
                ruleCode = item.primaryRule?.code.orEmpty(),
            )
            onToggled(added)
        }
    }

    fun updateVaultNote(number: String, note: String) {
        viewModelScope.launch {
            vaultStore.updateNote(number, note)
        }
    }

    fun removeFromVault(number: String) {
        viewModelScope.launch {
            vaultStore.removeNumber(number)
        }
    }

    private fun runHtmlAnalysis(
        html: String,
        completionNotice: String?,
        stoppedManually: Boolean,
    ) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAnalyzing = true,
                    analysisTelemetry = VipAnalysisTelemetry(),
                )
            }
            val result = withContext(Dispatchers.Default) {
                SpecAnalyzer.analyzeHtmlFast(html) { telemetry ->
                    _uiState.update { state ->
                        if (state.analysisTelemetry.analyzedCount == telemetry.analyzedCount &&
                            state.analysisTelemetry.totalCount == telemetry.totalCount
                        ) state else state.copy(analysisTelemetry = telemetry)
                    }
                }
            }
            val hasSortedNumbers = result.analyzedNumbers.isNotEmpty()
            val metrics = if (hasSortedNumbers) {
                withContext(Dispatchers.Default) {
                    result.analyzedNumbers
                        .asSequence()
                        .filter { it.isAccepted }
                        .associate { it.number to VipMetricsCalculator.computeMetrics(it) }
                }
            } else {
                emptyMap()
            }

            val savedRun = if (hasSortedNumbers && result.acceptedCount > 0) {
                val urlNow = _uiState.value.targetUrl
                val sourceTitle = if (urlNow.contains("/flex/", ignoreCase = true)) {
                    "فودافون فليكس"
                } else {
                    "فودافون ريد"
                }
                runCatching {
                    archiveStore.saveRun(
                        result = result,
                        sourceTitle = sourceTitle,
                        sourceUrl = urlNow,
                        isAutoSnapshot = false,
                    )
                }.getOrNull()
            } else null

            val baseline = VipRunArchiveSerializer.findComparisonBaselineRun(
                runs = _uiState.value.archivedRuns,
                currentRunId = savedRun?.id,
                sourceUrl = _uiState.value.targetUrl,
            )
            val currentAccepted = result.analyzedNumbers
                .asSequence()
                .filter { it.isAccepted }
                .map { it.number }
                .toSet()
            val newDrops = if (baseline != null && currentAccepted.isNotEmpty()) {
                VipRunArchiveSerializer.computeNewDropSet(
                    currentAccepted = currentAccepted,
                    previousAccepted = baseline.acceptedNumbers.toSet(),
                )
            } else emptySet()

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
                    metricsByNumber = if (hasSortedNumbers || state.metricsByNumber.isEmpty()) {
                        metrics
                    } else {
                        state.metricsByNumber
                    },
                    newlyArrivedNumbers = if (hasSortedNumbers) newDrops else state.newlyArrivedNumbers,
                    baselineRunTimestampMs = if (hasSortedNumbers) baseline?.timestampMs else state.baselineRunTimestampMs,
                    baselineRunTitle = if (hasSortedNumbers) baseline?.sourceTitle else state.baselineRunTitle,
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
            if (!activePageTrusted || userStoppedManually) return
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
            if (!activePageTrusted) return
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
                html = htmlChunks,
                completionNotice = reason,
                stoppedManually = wasManualStop,
            )
        }

        @JavascriptInterface
        fun onError(errorMessage: String) {
            if (!activePageTrusted) return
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
