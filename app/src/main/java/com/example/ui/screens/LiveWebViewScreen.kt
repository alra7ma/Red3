package com.example.ui.screens

import com.example.ui.icons.AppIcons
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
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
import com.example.ui.theme.SignalEmerald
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
    isFullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
    onAutoPickerConsumed: () -> Unit = {},
    onLiveReadingDetected: (totalCount: Long, rawText: String, source: String) -> Unit,
    onElementPicked: (cssSelector: String, text: String) -> Unit,
    onResetToAuto: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isCustomMode = monitorPreset == MonitorPreset.CUSTOM

    var isLoading by remember { mutableStateOf(true) }
    var pickerMode by remember { mutableStateOf(false) }
    var detectedRawText by remember { mutableStateOf("") }
    var detectedCount by remember { mutableStateOf<Long?>(null) }
    var detectedSelector by remember { mutableStateOf("") }
    var lastSyncedCount by remember { mutableStateOf<Long?>(null) }
    var lastSyncAtMs by remember { mutableStateOf(0L) }
    var webViewGeneration by remember { mutableIntStateOf(0) }
    var webViewAlive by remember(webViewGeneration) { mutableStateOf(true) }
    var currentPageTrusted by remember(targetUrl, webViewGeneration) { mutableStateOf(false) }

    val expectedHost = remember(targetUrl) {
        runCatching { Uri.parse(targetUrl).host?.lowercase() }.getOrNull()
    }

    fun isTrustedTargetPageUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val parsed = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val schemeOk = parsed.scheme?.equals("https", ignoreCase = true) == true
        val host = parsed.host?.lowercase()
        val hostOk = !expectedHost.isNullOrBlank() && host == expectedHost
        return schemeOk && hostOk
    }

    LaunchedEffect(monitorPreset, targetUrl) {
        isLoading = true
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
                pickerMode = false
                runCatching {
                    webView.evaluateJavascript(VodafoneCounterScript.buildPickerModeJs(false), null)
                }
                detectedRawText = text
                detectedSelector = selector
                detectedCount = CounterTextParser.parseTotalCount(text, allowStandaloneInteger = true)
                    ?.takeIf { it > 0L }
                onElementPicked(selector, text)
            }
        }
        var pollJob: Job? = null
        val pageHost = expectedHost
        webView.onResume()
        webView.addJavascriptInterface(bridge, "AndroidCounterBridge")
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean {
                val scheme = request?.url?.scheme?.lowercase()
                return scheme != "https"
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?,
            ): WebResourceResponse? {
                if (request?.isForMainFrame == false &&
                    WebResourceBlocker.isTrackerOrFont(request.url, pageHost)
                ) {
                    return WebResourceBlocker.emptyResponse()
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                if (!webViewAlive) return
                currentPageTrusted = isTrustedTargetPageUrl(url)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (!webViewAlive) return
                isLoading = false
                val trusted = isTrustedTargetPageUrl(url)
                currentPageTrusted = trusted
                if (!trusted) {
                    pollJob?.cancel()
                    pickerMode = false
                    return
                }
                if (isCustomMode && autoEnablePickerOnLoad) {
                    pickerMode = true
                    runCatching {
                        webView.evaluateJavascript(
                            VodafoneCounterScript.buildPickerModeJs(true),
                            null,
                        )
                    }
                    onAutoPickerConsumed()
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
        Column(modifier = Modifier.fillMaxSize()) {
            if (!isFullscreen) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isCustomMode && customCssSelector.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        onResetToAuto()
                                        detectedCount = null
                                        runInspectAndHighlight("")
                                    },
                                    modifier = Modifier.height(48.dp),
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Filled.RestartAlt,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("تلقائي")
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    if (webViewAlive) {
                                        isLoading = true
                                        detectedCount = null
                                        webView.reload()
                                    } else {
                                        webViewGeneration += 1
                                    }
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("webview_reload_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = "تحديث الصفحة",
                                    modifier = Modifier.size(18.dp),
                                )
                            }

                            FilledTonalButton(
                                onClick = {
                                    runInspectAndHighlight(
                                        activeSelector = customCssSelector,
                                        forceSyncReading = true,
                                        highlightElement = true,
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("webview_autodetect_button"),
                            ) {
                                Icon(
                                    imageVector = AppIcons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.btn_auto_detect),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            if (isCustomMode) {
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
                                        .height(48.dp)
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
                            }

                            OutlinedButton(
                                onClick = onToggleFullscreen,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("webview_fullscreen_button"),
                            ) {
                                Icon(
                                    imageVector = AppIcons.Filled.Fullscreen,
                                    contentDescription = stringResource(R.string.btn_fullscreen_page),
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.btn_fullscreen_page),
                                    maxLines = 1,
                                )
                            }
                        }

                        if (isCustomMode && (pickerMode || autoEnablePickerOnLoad)) {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = SignalEmerald.copy(alpha = 0.14f),
                                ),
                                border = BorderStroke(1.dp, SignalEmerald),
                            ) {
                                Text(
                                    text = if (autoEnablePickerOnLoad && !pickerMode) {
                                        "المس العداد على الصفحة"
                                    } else {
                                        stringResource(R.string.picker_instruction)
                                    },
                                    modifier = Modifier.padding(10.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            if (isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Box(modifier = Modifier.weight(1f)) {
                AndroidView(
                    factory = { containerLayout },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (!isFullscreen) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    tonalElevation = 4.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = if (detectedRawText.isNotBlank()) {
                                    "العداد: \"$detectedRawText\""
                                } else if (isCustomMode) {
                                    "اختر «تحديد يدوي» ثم المس العداد"
                                } else {
                                    "جاري القراءة…"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (isCustomMode && detectedSelector.isNotBlank()) {
                                Text(
                                    text = detectedSelector,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isFullscreen) {
            Surface(
                onClick = onToggleFullscreen,
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                tonalElevation = 6.dp,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .height(48.dp)
                    .testTag("webview_exit_fullscreen_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = AppIcons.Filled.FullscreenExit,
                        contentDescription = stringResource(R.string.btn_exit_fullscreen_page),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.btn_exit_fullscreen_page),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
