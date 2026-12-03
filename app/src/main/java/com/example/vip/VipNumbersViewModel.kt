package com.example.vip

import android.app.Application
import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.model.MonitorTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private val Context.specPreferencesDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "spec_preferences")

data class VipNumbersUiState(
    val targetUrl: String = MonitorTarget.RED_URL,
    val extractionMode: ExtractionMode = ExtractionMode.BATCH28_UPWARD_SCROLL,
    val activeTab: VipTab = VipTab.EXTRACT,
    val progress: VipExtractionProgress = VipExtractionProgress(),
    val pageLoadPercent: Int = 0,
    val pageParagraphCount: Int = 0,
    val pageDetectedNumbersCount: Int = 0,
    val analysisResult: VipAnalysisResult? = null,
    val isAnalyzing: Boolean = false,
    val aiState: AiAnalystUiState = AiAnalystUiState.Idle,
    val webReloadToken: Int = 0,
)

class VipNumbersViewModel(application: Application) : AndroidViewModel(application) {

    private object Keys {
        val TARGET_URL = stringPreferencesKey("target_url")
        val EXTRACTION_MODE = stringPreferencesKey("extraction_mode")
    }

    private val appContext = application.applicationContext
    private val aiRepository = VipAiAnalystRepository()

    private val _uiState = MutableStateFlow(VipNumbersUiState())
    val uiState: StateFlow<VipNumbersUiState> = _uiState.asStateFlow()

    private var activeWebView: WebView? = null
    private var aiJob: Job? = null
    private var pendingAutoStartAfterPageLoad: Boolean = false
    private var lastAutoStartedLaunchUrl: String? = null

    init {
        viewModelScope.launch {
            val prefs = appContext.specPreferencesDataStore.data.first()
            val savedUrl = prefs[Keys.TARGET_URL]?.takeIf { it.isNotBlank() } ?: MonitorTarget.RED_URL
            val savedMode = prefs[Keys.EXTRACTION_MODE]?.let { raw ->
                runCatching { ExtractionMode.valueOf(raw) }.getOrNull()
            } ?: ExtractionMode.BATCH28_UPWARD_SCROLL
            _uiState.update { state ->
                state.copy(
                    targetUrl = savedUrl,
                    extractionMode = savedMode,
                )
            }
        }
    }

    fun prepareLaunch(
        initialUrl: String?,
        autoStartOnOpen: Boolean,
    ) {
        val resolvedUrl = initialUrl?.takeIf { it.startsWith("https://") }
            ?: _uiState.value.targetUrl.ifBlank { MonitorTarget.RED_URL }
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
                        statusText = "جاري تجهيز الأرقام وبدء الفرز تلقائيًا…",
                    )
                } else {
                    state.progress.copy(errorText = null)
                },
                webReloadToken = state.webReloadToken + 1,
            )
        }
        viewModelScope.launch {
            appContext.specPreferencesDataStore.edit { prefs ->
                prefs[Keys.TARGET_URL] = resolvedUrl
                prefs[Keys.EXTRACTION_MODE] = ExtractionMode.BATCH28_UPWARD_SCROLL.name
            }
        }
    }

    fun attachWebView(webView: WebView) {
        activeWebView = webView
    }

    fun detachWebView(webView: WebView) {
        if (activeWebView === webView) {
            activeWebView = null
        }
    }

    fun setActiveTab(tab: VipTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun updatePageLoadPercent(percent: Int) {
        _uiState.update { it.copy(pageLoadPercent = percent.coerceIn(0, 100)) }
    }

    fun reloadAndStartExtraction() {
        pendingAutoStartAfterPageLoad = true
        lastAutoStartedLaunchUrl = _uiState.value.targetUrl
        _uiState.update {
            it.copy(
                pageLoadPercent = 0,
                progress = VipExtractionProgress(
                    isRunning = true,
                    stagnantLimit = VipBatchScrollScript.STAGNANT_SCROLL_LIMIT,
                    statusText = "جاري تحديث البيانات وبدء الفرز تلقائيًا…",
                ),
                webReloadToken = it.webReloadToken + 1,
            )
        }
    }

    fun onWebPageFinished(loadedUrl: String?) {
        updatePageLoadPercent(100)
        inspectParagraphCounts()
        if (pendingAutoStartAfterPageLoad && loadedUrl != null &&
            (lastAutoStartedLaunchUrl == null || loadedUrl.startsWith("https://"))
        ) {
            pendingAutoStartAfterPageLoad = false
            startBatchScrollExtraction()
        }
    }

    fun inspectParagraphCounts() {
        val wv = activeWebView ?: return
        wv.post {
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

    fun startBatchScrollExtraction() {
        val wv = activeWebView
        if (wv == null) {
            _uiState.update {
                it.copy(
                    progress = it.progress.copy(
                        isRunning = false,
                        errorText = "محرك الاستخراج غير جاهز بعد، يرجى الانتظار لحظة ثم إعادة المحاولة.",
                    )
                )
            }
            return
        }
        pendingAutoStartAfterPageLoad = false
        _uiState.update {
            it.copy(
                progress = VipExtractionProgress(
                    isRunning = true,
                    batchNumber = 1,
                    scrollIndex = 0,
                    stagnantCount = 0,
                    stagnantLimit = VipBatchScrollScript.STAGNANT_SCROLL_LIMIT,
                    detectedCount = 0,
                    statusText = "جاري بدء السحب التلقائي (توقف بعد ثبات ١٠ سحبات)…",
                )
            )
        }
        wv.post {
            wv.evaluateJavascript(VipBatchScrollScript.buildBatch28ScrollJs(), null)
        }
    }

    fun stopBatchScrollExtraction() {
        pendingAutoStartAfterPageLoad = false
        val wv = activeWebView
        if (wv == null) {
            _uiState.update { it.copy(progress = it.progress.copy(isRunning = false)) }
            return
        }
        wv.post {
            wv.evaluateJavascript(VipBatchScrollScript.buildStopJs(), null)
        }
    }

    fun askAiAnalyst(question: String) {
        val trimmed = question.trim()
        if (trimmed.isBlank()) return
        val analysis = _uiState.value.analysisResult
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _uiState.update { it.copy(aiState = AiAnalystUiState.Loading) }
            aiRepository.streamAnalysis(
                userQuestion = trimmed,
                analysisResult = analysis,
                onState = { newState ->
                    _uiState.update { it.copy(aiState = newState) }
                },
            )
        }
    }

    fun clearAiResult() {
        aiJob?.cancel()
        _uiState.update { it.copy(aiState = AiAnalystUiState.Idle) }
    }

    private fun runHtmlAnalysis(html: String, completionNotice: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzing = true) }
            val result = withContext(Dispatchers.Default) {
                SpecAnalyzer.analyzeHtml(html)
            }
            _uiState.update { state ->
                state.copy(
                    isAnalyzing = false,
                    analysisResult = result,
                    pageParagraphCount = maxOf(state.pageParagraphCount, result.extraction.sourceParagraphCount),
                    pageDetectedNumbersCount = result.analyzedNumbers.size,
                    progress = state.progress.copy(
                        isRunning = false,
                        completionNotice = completionNotice,
                        errorText = if (result.analyzedNumbers.isEmpty()) {
                            "لم يتم العثور على أرقام 010xxxxxxxx داخل وسوم <p>."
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
            message: String,
        ) {
            _uiState.update { state ->
                state.copy(
                    pageDetectedNumbersCount = detectedCount,
                    progress = state.progress.copy(
                        isRunning = true,
                        batchNumber = batch,
                        scrollIndex = scrollIndex,
                        stagnantCount = stagnant,
                        stagnantLimit = VipBatchScrollScript.STAGNANT_SCROLL_LIMIT,
                        detectedCount = detectedCount,
                        statusText = message,
                        errorText = null,
                    ),
                )
            }
        }

        @JavascriptInterface
        fun onFinished(htmlChunks: String, detectedCount: Int, reason: String) {
            _uiState.update { state ->
                state.copy(
                    progress = state.progress.copy(
                        isRunning = false,
                        detectedCount = detectedCount,
                        statusText = reason,
                    )
                )
            }
            runHtmlAnalysis(htmlChunks, completionNotice = reason)
        }

        @JavascriptInterface
        fun onError(errorMessage: String) {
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
