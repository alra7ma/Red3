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
import android.webkit.JsResult
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.data.parser.CounterTextParser
import com.example.model.CounterReading
import com.example.model.FetchCounterResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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

    fun isTrackerOrFont(uri: Uri?, pageHost: String?): Boolean {
        val host = uri?.host?.lowercase() ?: return false
        if (!pageHost.isNullOrBlank() && (host == pageHost || host.endsWith(".$pageHost"))) {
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

/**
 * Uses a single reusable headless Android WebView on the main thread so JavaScript-rendered
 * Angular/React content on eshop.vodafone.com.eg executes reliably without repeatedly spawning
 * and tearing down Chromium renderer processes on every monitoring cycle.
 */
class WebViewCounterFetcher(private val context: Context) : CounterFetcher {

    companion object {
        private const val MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        internal const val TOTAL_TIMEOUT_MS = 96_000L
        internal const val MAX_POLL_ATTEMPTS = 136

        private fun adaptivePollDelayMs(attempt: Int): Long = when {
            attempt < 6 -> 120L
            attempt < 16 -> 240L
            attempt < 32 -> 420L
            attempt < 68 -> 650L
            else -> 800L
        }
    }

    private val fetchMutex = Mutex()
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
    ): Pair<FetchCounterResult, String?> {
        if (!hasNetworkConnection()) {
            return FetchCounterResult.Failure("لا يوجد اتصال بالإنترنت حالياً") to null
        }

        return fetchMutex.withLock {
            withContext(Dispatchers.Main) {
                val webView = obtainOrCreateWebView()
                try {
                    val outcome = withTimeoutOrNull(TOTAL_TIMEOUT_MS) {
                        executeOnWebView(
                            webView = webView,
                            url = url,
                            customSelector = customSelector,
                            previousCount = previousCount,
                            captureOnIncrease = captureOnIncrease,
                        )
                    }
                    outcome ?: (FetchCounterResult.Failure("انتهت مهلة تحميل الصفحة والعداد من الموقع") to null)
                } finally {
                    progressListener = null
                    parkWebViewIdle(webView)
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
            // Compact mobile viewport dimensions without forcing heavyweight software bitmaps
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

    private suspend fun executeOnWebView(
        webView: WebView,
        url: String,
        customSelector: String,
        previousCount: Long?,
        captureOnIncrease: Boolean,
    ): Pair<FetchCounterResult, String?> {
        var rendererGone = false
        val pageHost = runCatching { Uri.parse(url).host?.lowercase() }.getOrNull()

        runCatching { webView.onResume() }

        val pageLoadError = awaitPageLoad(
            webView = webView,
            url = url,
            pageHost = pageHost,
            onRendererGone = { deadView ->
                rendererGone = true
                destroyWebViewReference(deadView)
            },
        )
        if (rendererGone) {
            return FetchCounterResult.Failure("أعاد محرك المتصفح التشغيل أثناء التحميل، سيتم المحاولة تلقائياً") to null
        }
        if (pageLoadError != null) {
            return FetchCounterResult.Failure(pageLoadError) to null
        }

        val script = VodafoneCounterScript.buildExtractCounterJs(
            customSelector = customSelector,
            waitForLiveMutation = true,
        )
        var lastDiagSource = ""

        for (attempt in 0 until MAX_POLL_ATTEMPTS) {
            if (rendererGone || reusableWebView !== webView) {
                return FetchCounterResult.Failure("أعاد محرك المتصفح التشغيل أثناء الفحص، سيتم المحاولة مجدداً") to null
            }
            val rawJson = evaluateJs(webView, script)
            if (rawJson != null) {
                val parsed = parseJsEvaluationResult(rawJson, url, customSelector.isNotBlank())
                if (parsed is FetchCounterResult.Success) {
                    val snapshotHtml = if (
                        captureOnIncrease &&
                        previousCount != null &&
                        parsed.reading.totalCount > previousCount
                    ) {
                        val rawSnap = evaluateJs(
                            webView,
                            """
                            (function(){
                              var list = document.querySelectorAll('p');
                              var out = [];
                              for (var i = 0; i < list.length; i++) {
                                var txt = list[i].textContent || '';
                                if (txt.indexOf('010') !== -1 || txt.indexOf('01') !== -1) {
                                  out.push(list[i].outerHTML);
                                }
                              }
                              return out.join('\n');
                            })();
                            """.trimIndent()
                        )
                        rawSnap?.let { unquoteJsString(it) }?.takeIf { it.isNotBlank() }
                    } else null
                    return parsed to snapshotHtml
                }
                if (parsed is FetchCounterResult.Failure && parsed.rawSnippet.isNotBlank()) {
                    lastDiagSource = parsed.rawSnippet
                }
            }
            delay(adaptivePollDelayMs(attempt))
        }

        val hint = if (lastDiagSource == "ZERO_COUNT") {
            "أظهر الموقع القيمة (0) ويُرجح أنه خطأ مؤقت في خادم فودافون — لم تُحتسب كقراءة صحيحة."
        } else if (customSelector.isNotBlank()) {
            "تعذر العثور على عداد الأرقام في الصفحة حالياً. تأكد من اكتمال تحميل الصفحة ثم أعد المحاولة."
        } else if (lastDiagSource == "NUMBERS_LOADED_NO_COUNTER") {
            "تم تحميل الصفحة لكن تعذر قراءة نص العداد."
        } else {
            "لم يظهر عداد الأرقام في الصفحة خلال المهلة، سيتم إعادة المحاولة تلقائياً."
        }
        return FetchCounterResult.Failure(hint) to null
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

            val allowStandalone = isCustomSelector ||
                source == "VODAFONE_FOOTER_COUNTER" ||
                source == "LIVE_CHANGING_COUNTER" ||
                source == "LIVE_CLOCK_COUNTER"
            val parsedCount = CounterTextParser.parseTotalCount(
                rawText = rawText,
                allowStandaloneInteger = allowStandalone,
            )

            if (parsedCount != null && parsedCount > 0L) {
                FetchCounterResult.Success(
                    CounterReading(
                        totalCount = parsedCount,
                        rawCounterText = rawText,
                        extractionSource = source,
                        cssSelector = selector,
                        pageUrl = url,
                    )
                )
            } else if (CounterTextParser.isExplicitZeroCount(rawText, allowStandaloneInteger = allowStandalone)) {
                FetchCounterResult.Failure(
                    reason = "أظهر الموقع القيمة (0) ويُرجح أنه خطأ مؤقت في الخادم — لم تُحتسب كقراءة صحيحة",
                    rawSnippet = "ZERO_COUNT",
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
