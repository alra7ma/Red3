package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.parser.CounterTextParser
import com.example.data.web.VodafoneCounterScript
import com.example.data.web.WebResourceBlocker
import com.example.model.MonitorPreset
import com.example.ui.icons.AppIcons
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalEmerald
import com.example.util.CountFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

private class PickerJsBridge(
    private val isTrustedOrigin: () -> Boolean,
    private val onPicked: (selector: String, text: String) -> Unit,
) {
    @JavascriptInterface
    fun onElementPicked(selector: String, text: String) {
        if (!isTrustedOrigin()) return
        onPicked(selector, text)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LiveWebViewScreen(
    monitorPreset: MonitorPreset,
    targetUrl: String,
    customCssSelector: String,
    autoEnablePickerOnLoad: Boolean = false,
    onAutoPickerConsumed: () -> Unit = {},
    onBackToApp: () -> Unit = {},
    onLiveReadingDetected: (totalCount: Long, rawText: String, source: String) -> Unit,
    onElementPicked: (cssSelector: String, text: String, onResult: (Boolean) -> Unit) -> Unit,
    onResetToAuto: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isCustomMode = monitorPreset == MonitorPreset.CUSTOM

    var isLoading by remember { mutableStateOf(true) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var pickerMode by remember { mutableStateOf(false) }
    var detectedRawText by remember { mutableStateOf("") }
    var detectedCount by remember { mutableStateOf<Long?>(null) }
    var detectedSelector by remember { mutableStateOf("") }
    var lastSyncedCount by remember { mutableStateOf<Long?>(null) }
    var lastSyncAtMs by remember { mutableStateOf(0L) }
    var mainFrameError by remember { mutableStateOf<String?>(null) }
    var webViewGeneration by remember { mutableIntStateOf(0) }
    var webViewAlive by remember(webViewGeneration) { mutableStateOf(true) }
    var currentPageTrusted by remember(targetUrl, webViewGeneration) { mutableStateOf(false) }

    val expectedHost = remember(targetUrl) {
        runCatching { Uri.parse(targetUrl).host?.lowercase() }.getOrNull()
    }
    val trustedCustomHosts = remember(targetUrl) {
        mutableSetOf<String>().apply {
            expectedHost?.let { add(it) }
        }
    }

    fun isTrustedTargetPageUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val parsed = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val schemeOk = parsed.scheme?.equals("https", ignoreCase = true) == true
        if (!schemeOk) return false
        val host = parsed.host?.lowercase() ?: return false
        if (WebResourceBlocker.isSameRegistrableDomain(host, expectedHost)) return true
        return isCustomMode && trustedCustomHosts.any { WebResourceBlocker.isSameRegistrableDomain(host, it) }
    }

    LaunchedEffect(monitorPreset, targetUrl) {
        isLoading = true
        loadProgress = 0
        mainFrameError = null
        currentPageTrusted = false
        pickerMode = false
        detectedRawText = ""
        detectedCount = null
        detectedSelector = ""
        lastSyncedCount = null
        lastSyncAtMs = 0L
    }

    val containerLayout = remember(context) {
        FrameLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
    }

    val webView = remember(context, webViewGeneration) {
        WebView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            }
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
                cacheMode = WebSettings.LOAD_DEFAULT
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                allowFileAccess = false
                allowContentAccess = false
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                @Suppress("DEPRECATION")
                setGeolocationEnabled(false)
            }
        }
    }

    fun runInspectAndHighlight(
        activeSelector: String,
        forceSyncReading: Boolean = false,
        highlightElement: Boolean = true,
    ) {
        if (!webViewAlive || !currentPageTrusted) return
        val js = VodafoneCounterScript.buildExtractCounterJs(activeSelector)
        runCatching {
            webView.evaluateJavascript(js) { rawResult ->
                if (!webViewAlive || !currentPageTrusted || rawResult == null || rawResult == "null") {
                    return@evaluateJavascript
                }
                try {
                    val unquoted = JSONObject("{\"v\":$rawResult}").getString("v")
                    val json = JSONObject(unquoted)
                    val found = json.optBoolean("found", false)
                    val text = json.optString("rawText", "")
                    val selector = json.optString("selector", "")
                    val source = json.optString("source", "DOM_BELOW_NUMBERS")
                    if (found && text.isNotBlank()) {
                        detectedRawText = text
                        if (selector.isNotBlank()) {
                            detectedSelector = selector
                        }
                        val count = CounterTextParser.parseTotalCount(
                            rawText = text,
                            allowStandaloneInteger = activeSelector.isNotBlank() ||
                                source == "VODAFONE_FOOTER_COUNTER" ||
                                source == "LIVE_CHANGING_COUNTER" ||
                                source == "LIVE_CLOCK_COUNTER",
                        )
                        val validCount = count?.takeIf { it > 0L }
                        val isFirstDetection = detectedCount == null && validCount != null
                        if (validCount != null) {
                            detectedCount = validCount
                            val now = System.currentTimeMillis()
                            val changedSinceSync = lastSyncedCount != validCount
                            val syncThrottleElapsed = now - lastSyncAtMs >= 10_000L
                            if (forceSyncReading || isFirstDetection || (changedSinceSync && syncThrottleElapsed)) {
                                lastSyncedCount = validCount
                                lastSyncAtMs = now
                                onLiveReadingDetected(validCount, text, source)
                            }
                        }
                        if (highlightElement && selector.isNotBlank() && webViewAlive) {
                            webView.evaluateJavascript(
                                VodafoneCounterScript.buildHighlightJs(selector),
                                null,
                            )
                        }
                    }
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                }
            }
        }
    }

    LaunchedEffect(isCustomMode, autoEnablePickerOnLoad, currentPageTrusted, isLoading, webViewAlive) {
        if (isCustomMode && autoEnablePickerOnLoad && webViewAlive && currentPageTrusted && !isLoading) {
            pickerMode = true
            runCatching {
                webView.evaluateJavascript(VodafoneCounterScript.buildPickerModeJs(true), null)
            }
            onAutoPickerConsumed()
        }
    }

    DisposableEffect(webView, targetUrl) {
        webViewAlive = true
        currentPageTrusted = false
        containerLayout.removeAllViews()
        containerLayout.addView(webView)

        val bridge = PickerJsBridge(
            isTrustedOrigin = { webViewAlive && currentPageTrusted },
        ) { selector, text ->
            webView.post {
                if (!webViewAlive || !currentPageTrusted) return@post
                onElementPicked(selector, text) { accepted ->
                    if (!webViewAlive) return@onElementPicked
                    if (accepted) {
                        pickerMode = false
                        detectedRawText = text
                        detectedSelector = selector
                        detectedCount = CounterTextParser.parseTotalCount(
                            rawText = text,
                            allowStandaloneInteger = true,
                        )?.takeIf { it > 0L }
                        runCatching {
                            webView.evaluateJavascript(
                                VodafoneCounterScript.buildPickerModeJs(false),
                                null,
                            )
                            if (selector.isNotBlank()) {
                                webView.evaluateJavascript(
                                    VodafoneCounterScript.buildHighlightJs(selector),
                                    null,
                                )
                            }
                        }
                    } else {
                        pickerMode = true
                    }
                }
            }
        }
        var pollJob: Job? = null
        val pageHost = expectedHost
        webView.onResume()
        webView.addJavascriptInterface(bridge, "AndroidCounterBridge")
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                loadProgress = newProgress.coerceIn(0, 100)
            }
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean {
                val uri = request?.url ?: return true
                val scheme = uri.scheme?.lowercase()
                if (scheme == "http") {
                    if (request.isForMainFrame) {
                        val upgraded = uri.buildUpon().scheme("https").build().toString()
                        uri.host?.lowercase()?.let { if (isCustomMode) trustedCustomHosts.add(it) }
                        view?.loadUrl(upgraded)
                    }
                    return true
                }
                if (scheme != "https") return true
                if (request.isForMainFrame && isCustomMode) {
                    uri.host?.lowercase()?.let { trustedCustomHosts.add(it) }
                }
                return false
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?,
            ): WebResourceResponse? {
                val activeHost = runCatching { Uri.parse(view?.url).host?.lowercase() }.getOrNull()
                    ?: pageHost
                if (request?.isForMainFrame == false &&
                    WebResourceBlocker.isTrackerOrFont(request.url, activeHost)
                ) {
                    return WebResourceBlocker.emptyResponse()
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                if (!webViewAlive) return
                mainFrameError = null
                if (isCustomMode && url?.startsWith("https://", ignoreCase = true) == true) {
                    runCatching { Uri.parse(url).host?.lowercase() }.getOrNull()?.let {
                        trustedCustomHosts.add(it)
                    }
                }
                currentPageTrusted = isTrustedTargetPageUrl(url)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (!webViewAlive) return
                isLoading = false
                loadProgress = 100
                if (isCustomMode && url?.startsWith("https://", ignoreCase = true) == true) {
                    runCatching { Uri.parse(url).host?.lowercase() }.getOrNull()?.let {
                        trustedCustomHosts.add(it)
                    }
                }
                val trusted = isTrustedTargetPageUrl(url)
                currentPageTrusted = trusted
                if (!trusted) {
                    pollJob?.cancel()
                    pickerMode = false
                    return
                }
                pollJob?.cancel()
                pollJob = scope.launch {
                    var ticks = 0
                    while (webViewAlive && currentPageTrusted) {
                        delay(1500L)
                        ticks += 1
                        if (!webViewAlive || !currentPageTrusted || pickerMode || isLoading) continue
                        val shouldPoll = detectedCount == null || isCustomMode
                        if (!shouldPoll && ticks >= 5) break
                        if (shouldPoll || ticks < 5) {
                            val selectorToWatch = customCssSelector.ifBlank { detectedSelector }
                            runInspectAndHighlight(
                                activeSelector = selectorToWatch,
                                forceSyncReading = false,
                                highlightElement = ticks == 1 || detectedCount == null,
                            )
                        }
                    }
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                if (!webViewAlive || request?.isForMainFrame != true) return
                isLoading = false
                val desc = error?.description?.toString()?.takeIf { it.isNotBlank() }
                mainFrameError = desc ?: "تعذر تحميل الصفحة"
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?,
            ): Boolean {
                webViewAlive = false
                currentPageTrusted = false
                pollJob?.cancel()
                pollJob = null
                isLoading = false
                pickerMode = false
                containerLayout.removeAllViews()
                runCatching { view?.destroy() }
                if (webViewGeneration < 3) {
                    webViewGeneration += 1
                }
                return true
            }
        }
        webView.loadUrl(targetUrl)

        onDispose {
            webViewAlive = false
            currentPageTrusted = false
            pollJob?.cancel()
            pollJob = null
            containerLayout.removeAllViews()
            runCatching {
                webView.removeJavascriptInterface("AndroidCounterBridge")
                webView.stopLoading()
                webView.onPause()
                webView.webViewClient = WebViewClient()
                webView.destroy()
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { containerLayout },
            modifier = Modifier.fillMaxSize(),
        )

        if (isLoading) {
            LinearProgressIndicator(
                progress = { if (loadProgress in 1..99) loadProgress / 100f else 0.2f },
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .statusBarsPadding(),
            )
        }

        // Top-left floating bar in RTL layout (Alignment.TopEnd = Top-Left visually)
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            tonalElevation = 6.dp,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(12.dp)
                .testTag("webview_top_left_controls"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        mainFrameError = null
                        if (webViewAlive) {
                            isLoading = true
                            detectedCount = null
                            webView.reload()
                        } else {
                            webViewGeneration += 1
                        }
                    },
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("webview_reload_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.btn_reload_page),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.btn_reload_page),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }

                Button(
                    onClick = onBackToApp,
                    shape = MaterialTheme.shapes.medium,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("webview_back_to_app_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.btn_back_to_app),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.btn_back_to_app),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }

        if (mainFrameError != null) {
            Card(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "تعذر فتح الصفحة",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = mainFrameError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            mainFrameError = null
                            isLoading = true
                            if (webViewAlive) webView.loadUrl(targetUrl) else webViewGeneration += 1
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(imageVector = Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.btn_reload_page))
                    }
                }
            }
        }

        if (isCustomMode) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                tonalElevation = 6.dp,
                shadowElevation = 6.dp,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (pickerMode) SignalEmerald else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                ),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .fillMaxWidth()
                    .testTag("webview_custom_picker_bar"),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (pickerMode || autoEnablePickerOnLoad) {
                        Text(
                            text = stringResource(R.string.picker_instruction),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = SignalEmerald,
                        )
                    } else if (detectedCount != null) {
                        Text(
                            text = "القراءة الحالية: ${CountFormatter.formatCount(detectedCount!!)}",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = SignalEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = {
                                if (!webViewAlive || !currentPageTrusted) return@Button
                                val next = !pickerMode
                                pickerMode = next
                                runCatching {
                                    webView.evaluateJavascript(
                                        VodafoneCounterScript.buildPickerModeJs(next),
                                        null,
                                    )
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("webview_pick_element_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (pickerMode) SignalEmerald
                                else MaterialTheme.colorScheme.primary,
                            ),
                        ) {
                            Icon(
                                imageVector = AppIcons.Filled.TouchApp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (pickerMode) {
                                    stringResource(R.string.btn_cancel_pick)
                                } else {
                                    stringResource(R.string.btn_pick_element)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (customCssSelector.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    onResetToAuto()
                                    detectedCount = null
                                    runInspectAndHighlight("")
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("webview_reset_auto_button"),
                            ) {
                                Icon(
                                    imageVector = AppIcons.Filled.RestartAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("تلقائي", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}
