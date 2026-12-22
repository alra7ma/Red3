package com.example.data.web

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.JsResult
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.RedCounterApp
import com.example.data.parser.CounterTextParser
import com.example.model.CounterReading
import com.example.model.FetchCounterResult
import com.example.model.MonitorTarget
import com.example.vip.VipBatchScrollScript
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.ByteArrayInputStream
import kotlin.coroutines.resume

interface CounterFetcher {
    suspend fun fetchCounter(url: String, customSelector: String): FetchCounterResult

    suspend fun fetchCounterWithSnapshotOnIncrease(
        url: String,
        customSelector: String,
        previousCount: Long?,
        captureOnIncrease: Boolean,
        scanIntervalSeconds: Int = WebViewCounterFetcher.DEFAULT_SCAN_INTERVAL_SECONDS,
    ): Pair<FetchCounterResult, String?> = fetchCounter(url, customSelector) to null

    fun releaseIdleWebView() {}
}

internal object WebResourceBlocker {
    private val blockedTrackerDomains = hashSetOf(
        "googletagmanager.com",
        "google-analytics.com",
        "analytics.google.com",
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "app-measurement.com",
        "connect.facebook.net",
        "facebook.com",
        "hotjar.com",
        "clarity.ms",
        "newrelic.com",
        "nr-data.net",
        "sentry.io",
        "datadoghq.com",
        "tiktok.com",
        "snapchat.com",
        "sc-static.net",
        "criteo.com",
        "taboola.com",
        "outbrain.com",
        "bat.bing.com",
        "qualtrics.com",
        "zendesk.com",
        "zdassets.com",
        "intercom.io",
        "intercomcdn.com",
        "liveperson.net",
        "sprinklr.com",
        "use.typekit.net",
        "useinsider.com",
        "insider.com",
        "braze.com",
        "onesignal.com",
        "amplitude.com",
        "segment.com",
        "tealiumiq.com",
        "tiqcdn.com",
        "demdex.net",
        "omtrdc.net",
        "dynatrace.com",
        "appdynamics.com",
        "cloudflareinsights.com",
        "branch.io",
        "adjust.com",
        "appsflyer.com",
        "youtube.com",
        "youtu.be",
        "vimeo.com",
        "maps.googleapis.com",
        "fonts.googleapis.com",
        "fonts.gstatic.com",
    )

    private val headlessOnlyExtensions = hashSetOf(
        "png", "jpg", "jpeg", "gif", "webp", "bmp", "ico", "avif", "svg",
        "woff", "woff2", "ttf", "otf", "eot",
        "mp4", "webm", "ogg", "mp3", "wav", "m4a", "m3u8", "ts",
        "map",
    )

    private fun hostMatchesBlocked(host: String): Boolean {
        var cur = host
        while (true) {
            if (cur in blockedTrackerDomains) return true
            val dot = cur.indexOf('.')
            if (dot < 0 || dot + 1 >= cur.length) return false
            cur = cur.substring(dot + 1)
        }
    }

    fun isSameRegistrableDomain(hostA: String?, hostB: String?): Boolean {
        val a = hostA?.trim()?.lowercase()?.removePrefix("www.") ?: return false
        val b = hostB?.trim()?.lowercase()?.removePrefix("www.") ?: return false
        if (a == b) return true
        val rootA = registrableDomain(a)
        val rootB = registrableDomain(b)
        return rootA.isNotEmpty() && rootA == rootB
    }

    private fun registrableDomain(host: String): String {
        val parts = host.split('.').filter { it.isNotEmpty() }
        if (parts.size <= 2) return host
        val secondLast = parts[parts.size - 2]
        val take = if (secondLast in setOf("co", "com", "org", "net", "edu", "gov") && parts.size >= 3) 3 else 2
        return parts.takeLast(take).joinToString(".")
    }

    fun isTrackerOrFont(uri: Uri?, pageHost: String?): Boolean {
        val host = uri?.host?.lowercase() ?: return false
        if (isSameRegistrableDomain(host, pageHost)) {
            return false
        }
        return hostMatchesBlocked(host)
    }

    fun shouldBlockForHeadless(uri: Uri?, pageHost: String?): Boolean {
        if (uri == null) return false
        if (isTrackerOrFont(uri, pageHost)) return true
        val path = uri.path ?: return false
        val lastDot = path.lastIndexOf('.')
        if (lastDot >= 0 && lastDot + 1 < path.length) {
            val slash = path.lastIndexOf('/')
            if (lastDot > slash) {
                val ext = path.substring(lastDot + 1).lowercase()
                if (ext in headlessOnlyExtensions) return true
            }
        }
        return false
    }

    fun emptyResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
}

private class BackgroundVipJsBridge(
    private val isTrustedOrigin: () -> Boolean,
    private val onDone: (htmlChunks: String?) -> Unit,
) {
    @JavascriptInterface
    fun onProgress(
        batch: Int,
        scrollIndex: Int,
        stagnant: Int,
        detectedCount: Int,
        paragraphCount: Int,
        message: String,
    ) {
        // Silent background extraction
    }

    @JavascriptInterface
    fun onFinished(htmlChunks: String, detectedCount: Int, reason: String) {
        if (!isTrustedOrigin()) {
            onDone(null)
            return
        }
        onDone(htmlChunks.takeIf { it.isNotBlank() })
    }

    @JavascriptInterface
    fun onError(errorMessage: String) {
        onDone(null)
    }
}

/**
 * Uses a single reusable headless Android WebView on the main thread so JavaScript-rendered
 * Angular/React content on eshop.vodafone.com.eg executes reliably without repeatedly spawning
 * and tearing down Chromium renderer processes on every monitoring cycle.
 */
class WebViewCounterFetcher(private val context: Context) : CounterFetcher {

    companion object {
        private const val MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        internal const val TOTAL_TIMEOUT_MS = 300_000L
        internal const val DEFAULT_SCAN_INTERVAL_SECONDS = 300
        internal const val VIP_CAPTURE_MAX_WAIT_MS = 1_800_000L
        internal const val MAX_POLL_ATTEMPTS = 407
        internal val FULL_RETRY_STAGE_TIMEOUTS_MS = listOf(
            30_000L,
            30_000L,
            60_000L,
            60_000L,
            120_000L,
        )

        internal fun retryStageTimeoutsMsForInterval(intervalSeconds: Int): List<Long> = when {
            intervalSeconds >= 300 -> FULL_RETRY_STAGE_TIMEOUTS_MS
            intervalSeconds >= 180 -> FULL_RETRY_STAGE_TIMEOUTS_MS.take(4)
            else -> FULL_RETRY_STAGE_TIMEOUTS_MS.take(2)
        }

        private fun adaptivePollDelayMs(attempt: Int): Long = when {
            attempt < 6 -> 120L
            attempt < 16 -> 240L
            attempt < 32 -> 420L
            attempt < 68 -> 650L
            else -> 800L
        }
    }

    private val fetchMutex = Mutex()
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var reusableWebView: WebView? = null
    @Volatile
    private var progressListener: ((Int, String?) -> Unit)? = null

    private val idleWebViewClient = object : WebViewClient() {
        override fun onRenderProcessGone(
            view: WebView?,
            detail: RenderProcessGoneDetail?,
        ): Boolean {
            destroyWebViewReference(view)
            return true
        }
    }

    override suspend fun fetchCounter(url: String, customSelector: String): FetchCounterResult {
        return fetchCounterWithSnapshotOnIncrease(
            url = url,
            customSelector = customSelector,
            previousCount = null,
            captureOnIncrease = false,
        ).first
    }

    override suspend fun fetchCounterWithSnapshotOnIncrease(
        url: String,
        customSelector: String,
        previousCount: Long?,
        captureOnIncrease: Boolean,
        scanIntervalSeconds: Int,
    ): Pair<FetchCounterResult, String?> {
        if (!hasNetworkConnection()) {
            return FetchCounterResult.Failure("لا يوجد اتصال بالإنترنت حالياً") to null
        }

        val stageTimeouts = retryStageTimeoutsMsForInterval(scanIntervalSeconds)
        val totalTimeoutSec = stageTimeouts.sum() / 1000L

        return fetchMutex.withLock {
            withContext(Dispatchers.Main) {
                var activeWebView = obtainOrCreateWebView()
                val pageHost = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull()
                var rendererGone = false
                try {
                    var readResult: FetchCounterResult.Success? = null
                    var lastFailure: FetchCounterResult.Failure? = null
                    var sawZeroCount = false
                    var sawLowCount: Long? = null

                    for ((stageIndex, stageTimeoutMs) in stageTimeouts.withIndex()) {
                        if (!hasNetworkConnection()) {
                            return@withContext FetchCounterResult.Failure("لا يوجد اتصال بالإنترنت حالياً") to null
                        }
                        if (stageIndex > 0) {
                            parkWebViewIdle(activeWebView)
                            activeWebView = obtainOrCreateWebView()
                            rendererGone = false
                        }

                        var stageLastDiagSource = ""
                        val stageResult = withTimeoutOrNull(stageTimeoutMs) {
                            executeReadOnWebView(
                                webView = activeWebView,
                                url = url,
                                customSelector = customSelector,
                                pageHost = pageHost,
                                onRendererGone = { rendererGone = true },
                                onLastDiagSource = { stageLastDiagSource = it },
                            )
                        }

                        if (stageResult is FetchCounterResult.Success) {
                            readResult = stageResult
                            break
                        }

                        val stageSec = stageTimeoutMs / 1000L
                        val failureSnippet = (stageResult as? FetchCounterResult.Failure)?.rawSnippet.orEmpty()
                        val stageSawZero = stageLastDiagSource == "ZERO_COUNT" || failureSnippet == "ZERO_COUNT"
                        val lowSnippet = when {
                            failureSnippet.startsWith("LOW_COUNT:") -> failureSnippet
                            stageLastDiagSource.startsWith("LOW_COUNT:") -> stageLastDiagSource
                            else -> null
                        }
                        val stageLowVal = lowSnippet?.removePrefix("LOW_COUNT:")?.toLongOrNull()
                        if (stageSawZero) {
                            sawZeroCount = true
                        } else if (stageLowVal != null) {
                            sawLowCount = stageLowVal
                        }
                        lastFailure = when {
                            stageResult is FetchCounterResult.Failure -> stageResult
                            stageSawZero -> FetchCounterResult.Failure(
                                reason = "أظهر الموقع القيمة (0) ويُرجح أنه خطأ مؤقت في خادم فودافون — لم تُحتسب كقراءة صحيحة",
                                rawSnippet = "ZERO_COUNT",
                            )
                            stageLowVal != null -> FetchCounterResult.Failure(
                                reason = "أظهر الموقع القيمة ($stageLowVal) وهي أقل من ${MonitorTarget.MIN_VALID_COUNT} — لم تُحتسب كقراءة صحيحة",
                                rawSnippet = "LOW_COUNT:$stageLowVal",
                            )
                            else -> FetchCounterResult.Failure(
                                reason = "انتهت مهلة المرحلة ${stageIndex + 1} (${stageSec} ثانية)",
                                rawSnippet = stageLastDiagSource,
                            )
                        }
                    }

                    if (readResult == null) {
                        val lastReason = lastFailure?.reason?.takeIf { it.isNotBlank() }
                        val resolvedRawSnippet = when {
                            sawZeroCount -> "ZERO_COUNT"
                            sawLowCount != null -> "LOW_COUNT:$sawLowCount"
                            else -> lastFailure?.rawSnippet.orEmpty()
                        }
                        val finalReason = buildString {
                            when {
                                sawZeroCount -> append("أظهر الموقع القيمة (0) ولم تُحتسب كقراءة صحيحة بعد ")
                                sawLowCount != null -> append("أظهر الموقع القيمة ($sawLowCount) وهي أقل من ${MonitorTarget.MIN_VALID_COUNT} ولم تُحتسب كقراءة صحيحة بعد ")
                                else -> append("تعذر العثور على قراءة صحيحة بعد ")
                            }
                            append("${stageTimeouts.size} محاولات بإجمالي مهلة $totalTimeoutSec ثانية")
                            val skipDuplicate = (sawZeroCount && lastReason?.contains("(0)") == true) ||
                                (sawLowCount != null && lastReason?.contains("($sawLowCount)") == true)
                            if (lastReason != null && !skipDuplicate) {
                                append(" — ")
                                append(lastReason)
                            }
                        }
                        return@withContext FetchCounterResult.Failure(
                            reason = finalReason,
                            rawSnippet = resolvedRawSnippet,
                        ) to null
                    }

                    val delta = if (previousCount != null && previousCount >= MonitorTarget.MIN_VALID_COUNT) {
                        readResult.reading.totalCount - previousCount
                    } else {
                        0L
                    }
                    val shouldRunFullVipSort = captureOnIncrease &&
                        !rendererGone &&
                        reusableWebView === activeWebView &&
                        delta >= MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong() &&
                        !RedCounterApp.isAppInForegroundFlow.value

                    val snapshotHtml = if (shouldRunFullVipSort) {
                        withTimeoutOrNull(VIP_CAPTURE_MAX_WAIT_MS) {
                            runBackgroundVipBatchCapture(
                                webView = activeWebView,
                                pageHost = pageHost,
                                targetCount = readResult.reading.totalCount,
                            )
                        }
                    } else {
                        null
                    }

                    readResult to snapshotHtml
                } finally {
                    progressListener = null
                    parkWebViewIdle(activeWebView)
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun obtainOrCreateWebView(): WebView {
        reusableWebView?.let { existing ->
            return existing
        }

        return WebView(context.applicationContext).apply {
            measure(
                View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(640, View.MeasureSpec.EXACTLY),
            )
            layout(0, 0, 360, 640)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            }

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                loadsImagesAutomatically = false
                blockNetworkImage = true
                cacheMode = WebSettings.LOAD_DEFAULT
                userAgentString = MOBILE_USER_AGENT
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                setSupportZoom(false)
                builtInZoomControls = false
                mediaPlaybackRequiresUserGesture = true
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                databaseEnabled = false
                @Suppress("DEPRECATION")
                setGeolocationEnabled(false)
                allowFileAccess = false
                allowContentAccess = false
            }

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    progressListener?.invoke(newProgress, view?.url)
                }

                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean = true
                override fun onJsAlert(
                    view: WebView?,
                    url: String?,
                    message: String?,
                    result: JsResult?,
                ): Boolean {
                    result?.cancel()
                    return true
                }

                override fun onJsConfirm(
                    view: WebView?,
                    url: String?,
                    message: String?,
                    result: JsResult?,
                ): Boolean {
                    result?.cancel()
                    return true
                }
            }

            webViewClient = idleWebViewClient
            reusableWebView = this
        }
    }

    private fun parkWebViewIdle(webView: WebView) {
        if (reusableWebView !== webView) return
        runCatching {
            webView.removeJavascriptInterface("VipExtractorBridge")
            webView.stopLoading()
            webView.webViewClient = idleWebViewClient
            webView.loadUrl("about:blank")
            webView.onPause()
        }
    }

    private fun destroyWebViewReference(deadView: WebView?) {
        if (deadView != null && reusableWebView === deadView) {
            reusableWebView = null
        } else if (deadView == null) {
            reusableWebView = null
        }
        runCatching {
            deadView?.removeJavascriptInterface("VipExtractorBridge")
            deadView?.stopLoading()
            deadView?.webViewClient = WebViewClient()
            deadView?.removeAllViews()
            deadView?.destroy()
        }
    }

    override fun releaseIdleWebView() {
        Handler(Looper.getMainLooper()).post {
            if (!fetchMutex.isLocked) {
                reusableWebView?.let { destroyWebViewReference(it) }
            }
        }
    }

    private suspend fun executeReadOnWebView(
        webView: WebView,
        url: String,
        customSelector: String,
        pageHost: String?,
        onRendererGone: () -> Unit,
        onLastDiagSource: (String) -> Unit = {},
    ): FetchCounterResult {
        var localRendererGone = false

        runCatching { webView.onResume() }

        val pageLoadError = awaitPageLoad(
            webView = webView,
            url = url,
            pageHost = pageHost,
            onRendererGone = { deadView ->
                localRendererGone = true
                onRendererGone()
                destroyWebViewReference(deadView)
            },
        )
        if (localRendererGone) {
            return FetchCounterResult.Failure("أعاد محرك المتصفح التشغيل أثناء التحميل، سيتم المحاولة تلقائياً")
        }
        if (pageLoadError != null) {
            return FetchCounterResult.Failure(pageLoadError)
        }

        val script = VodafoneCounterScript.buildExtractCounterJs(customSelector = customSelector)
        var lastDiagSource = ""

        for (attempt in 0 until MAX_POLL_ATTEMPTS) {
            if (localRendererGone || reusableWebView !== webView) {
                return FetchCounterResult.Failure("أعاد محرك المتصفح التشغيل أثناء الفحص، سيتم المحاولة مجدداً")
            }
            val rawJson = evaluateJs(webView, script)
            if (rawJson != null) {
                val parsed = parseJsEvaluationResult(rawJson, url, customSelector.isNotBlank())
                if (parsed is FetchCounterResult.Success) {
                    return parsed
                }
                if (parsed is FetchCounterResult.Failure && parsed.rawSnippet.isNotBlank()) {
                    lastDiagSource = parsed.rawSnippet
                    onLastDiagSource(lastDiagSource)
                }
            }
            delay(adaptivePollDelayMs(attempt))
        }

        val hint = if (lastDiagSource == "ZERO_COUNT") {
            "أظهر الموقع القيمة (0) ويُرجح أنه خطأ مؤقت في خادم فودافون — لم تُحتسب كقراءة صحيحة."
        } else if (lastDiagSource.startsWith("LOW_COUNT:")) {
            val lowVal = lastDiagSource.removePrefix("LOW_COUNT:").toLongOrNull()
            "أظهر الموقع القيمة (${lowVal ?: lastDiagSource}) وهي أقل من ${MonitorTarget.MIN_VALID_COUNT} — لم تُحتسب كقراءة صحيحة."
        } else if (customSelector.isNotBlank()) {
            "تعذر العثور على عداد أرقام فودافون ريد في الصفحة حالياً."
        } else if (lastDiagSource == "NUMBERS_LOADED_NO_COUNTER") {
            "تم تحميل الصفحة لكن تعذر قراءة نص العداد."
        } else {
            "لم يظهر عداد الأرقام في الصفحة خلال المهلة، سيتم إعادة المحاولة تلقائياً."
        }
        return FetchCounterResult.Failure(
            reason = hint,
            rawSnippet = lastDiagSource,
        )
    }

    private suspend fun runBackgroundVipBatchCapture(
        webView: WebView,
        pageHost: String?,
        targetCount: Long,
    ): String? = suspendCancellableCoroutine { cont ->
        if (RedCounterApp.isAppInForegroundFlow.value) {
            cont.resume(null)
            return@suspendCancellableCoroutine
        }

        var completed = false
        var foregroundWatchJob: Job? = null

        fun finish(result: String?) {
            if (completed) return
            completed = true
            foregroundWatchJob?.cancel()
            runCatching { webView.removeJavascriptInterface("VipExtractorBridge") }
            if (cont.isActive) {
                cont.resume(result)
            }
        }

        val bridge = BackgroundVipJsBridge(
            isTrustedOrigin = {
                val currentHost = runCatching {
                    webView.url?.let { Uri.parse(it).host?.lowercase() }
                }.getOrNull()
                !pageHost.isNullOrBlank() && currentHost == pageHost
            },
            onDone = { html ->
                Handler(Looper.getMainLooper()).post {
                    finish(html)
                }
            },
        )

        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?,
            ): WebResourceResponse? {
                val reqUri = request?.url
                if (request?.isForMainFrame == false &&
                    WebResourceBlocker.shouldBlockForHeadless(reqUri, pageHost)
                ) {
                    return WebResourceBlocker.emptyResponse()
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?,
            ): Boolean {
                destroyWebViewReference(view)
                finish(null)
                return true
            }
        }

        webView.removeJavascriptInterface("VipExtractorBridge")
        webView.addJavascriptInterface(bridge, "VipExtractorBridge")

        foregroundWatchJob = mainScope.launch {
            RedCounterApp.isAppInForegroundFlow.first { it }
            if (!completed) {
                runCatching {
                    webView.evaluateJavascript(VipBatchScrollScript.buildStopJs(), null)
                }
                delay(250L)
                finish(null)
            }
        }

        cont.invokeOnCancellation {
            foregroundWatchJob?.cancel()
            Handler(Looper.getMainLooper()).post {
                runCatching {
                    webView.evaluateJavascript(VipBatchScrollScript.buildStopJs(), null)
                    webView.removeJavascriptInterface("VipExtractorBridge")
                }
            }
        }

        runCatching {
            webView.evaluateJavascript(
                VipBatchScrollScript.buildBatch28ScrollJs(
                    targetCount = targetCount,
                    liteMode = true,
                    preScrollDelayMs = 1_500L,
                ),
                null,
            )
        }.onFailure {
            finish(null)
        }
    }

    private suspend fun awaitPageLoad(
        webView: WebView,
        url: String,
        pageHost: String?,
        onRendererGone: (WebView?) -> Unit,
    ): String? = suspendCancellableCoroutine { cont ->
        var resumed = false
        progressListener = { newProgress, currentUrl ->
            if (!resumed && newProgress >= 85 && currentUrl != null && currentUrl != "about:blank") {
                resumed = true
                progressListener = null
                cont.resume(null)
            }
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?,
            ): WebResourceResponse? {
                val reqUri = request?.url
                if (request?.isForMainFrame == false &&
                    WebResourceBlocker.shouldBlockForHeadless(reqUri, pageHost)
                ) {
                    return WebResourceBlocker.emptyResponse()
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                if (!resumed && finishedUrl != null && finishedUrl != "about:blank") {
                    resumed = true
                    progressListener = null
                    cont.resume(null)
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                if (!resumed && request?.isForMainFrame == true) {
                    resumed = true
                    progressListener = null
                    val desc = error?.description?.toString() ?: "خطأ في الاتصال بالموقع"
                    cont.resume("تعذر فتح الموقع: $desc")
                }
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?,
            ): Boolean {
                onRendererGone(view)
                if (!resumed) {
                    resumed = true
                    progressListener = null
                    cont.resume("توقف محرك الصفحة مؤقتاً وتم التعامل معه بأمان")
                }
                return true
            }
        }
        cont.invokeOnCancellation {
            progressListener = null
            runCatching { webView.stopLoading() }
        }
        webView.loadUrl(url)
    }

    private suspend fun evaluateJs(webView: WebView, script: String): String? =
        suspendCancellableCoroutine { cont ->
            runCatching {
                webView.evaluateJavascript(script) { value ->
                    if (cont.isActive) {
                        cont.resume(value)
                    }
                }
            }.onFailure {
                if (cont.isActive) {
                    cont.resume(null)
                }
            }
        }

    internal fun parseJsEvaluationResult(
        rawJsResult: String,
        url: String,
        isCustomSelector: Boolean,
    ): FetchCounterResult {
        val unquoted = unquoteJsString(rawJsResult) ?: return FetchCounterResult.Failure("استجابة غير صالحة")
        return try {
            val json = JSONObject(unquoted)
            val found = json.optBoolean("found", false)
            val rawText = json.optString("rawText", "").trim()
            val source = json.optString("source", "DOM_BELOW_NUMBERS")
            val selector = json.optString("selector", "")

            if (!found || rawText.isBlank()) {
                return FetchCounterResult.Failure("قيد التحميل", rawSnippet = source)
            }

            val allowStandalone = isCustomSelector || source == "VODAFONE_FOOTER_COUNTER"
            val parsedCount = CounterTextParser.parseTotalCount(
                rawText = rawText,
                allowStandaloneInteger = allowStandalone,
            )

            val invalidLow = if (parsedCount == null) {
                CounterTextParser.parseInvalidLowCount(rawText, allowStandaloneInteger = allowStandalone)
            } else {
                null
            }
            if (parsedCount != null && parsedCount >= MonitorTarget.MIN_VALID_COUNT) {
                FetchCounterResult.Success(
                    CounterReading(
                        totalCount = parsedCount,
                        rawCounterText = rawText,
                        extractionSource = source,
                        cssSelector = selector,
                        pageUrl = url,
                    )
                )
            } else if (invalidLow == 0L) {
                FetchCounterResult.Failure(
                    reason = "أظهر الموقع القيمة (0) ويُرجح أنه خطأ مؤقت في الخادم — لم تُحتسب كقراءة صحيحة",
                    rawSnippet = "ZERO_COUNT",
                )
            } else if (invalidLow != null) {
                FetchCounterResult.Failure(
                    reason = "أظهر الموقع القيمة ($invalidLow) وهي أقل من ${MonitorTarget.MIN_VALID_COUNT} — لم تُحتسب كقراءة صحيحة",
                    rawSnippet = "LOW_COUNT:$invalidLow",
                )
            } else {
                FetchCounterResult.Failure(
                    reason = "تم العثور على نص ($rawText) لكن تعذر استخراج الرقم الإجمالي منه",
                    rawSnippet = rawText,
                )
            }
        } catch (e: Exception) {
            FetchCounterResult.Failure("تعذر تحليل نتيجة الصفحة")
        }
    }

    private fun unquoteJsString(raw: String): String? {
        if (raw.isBlank() || raw == "null") return null
        return runCatching {
            JSONObject("{\"v\":$raw}").getString("v")
        }.getOrElse {
            raw.trim().removeSurrounding("\"")
        }
    }

    private fun hasNetworkConnection(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
