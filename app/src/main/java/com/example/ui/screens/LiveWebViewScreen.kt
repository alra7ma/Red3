package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.parser.CounterTextParser
import com.example.data.web.VodafoneCounterScript
import com.example.data.web.VodafoneReserveScript
import com.example.data.web.WebResourceBlocker
import com.example.data.web.WebViewThemeScript
import com.example.data.web.WebViewThemeSpec
import com.example.model.MonitorPreset
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalOledProMode
import com.example.util.ReserveUserProfile
import com.example.util.ReserveUsersStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LiveWebViewScreen(
    monitorPreset: MonitorPreset,
    targetUrl: String,
    counterSelector: String,
    onLiveReadingDetected: (totalCount: Long, rawText: String, source: String) -> Unit,
    pendingReserveNumber: String? = null,
    reserveRequestNonce: Long = 0L,
    onReserveHandled: () -> Unit = {},
    isReserveFlowActive: Boolean = false,
    onExitReserveFlow: () -> Unit = {},
    loadReserveUsers: (() -> List<ReserveUserProfile>)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val usersStore = remember(context) { ReserveUsersStore(context.applicationContext) }
    val isDarkTheme = LocalIsDarkTheme.current
    val isOledMode = LocalOledProMode.current
    val colorScheme = MaterialTheme.colorScheme
    val themeSpec = remember(
        isDarkTheme,
        isOledMode,
        colorScheme.background,
        colorScheme.surface,
        colorScheme.surfaceVariant,
        colorScheme.outline,
        colorScheme.onBackground,
        colorScheme.onSurfaceVariant,
        colorScheme.primary,
    ) {
        WebViewThemeSpec.from(
            isDark = isDarkTheme,
            isOled = isOledMode,
            background = colorScheme.background,
            surface = colorScheme.surface,
            surfaceVariant = colorScheme.surfaceVariant,
            outline = colorScheme.outline,
            onBackground = colorScheme.onBackground,
            onSurfaceVariant = colorScheme.onSurfaceVariant,
            primary = colorScheme.primary,
        )
    }
    val currentThemeSpec by rememberUpdatedState(themeSpec)

    var isLoading by remember { mutableStateOf(true) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var detectedCount by remember { mutableStateOf<Long?>(null) }
    var detectedSelector by remember { mutableStateOf("") }
    var lastSyncedCount by remember { mutableStateOf<Long?>(null) }
    var lastSyncAtMs by remember { mutableStateOf(0L) }
    var mainFrameError by remember { mutableStateOf<String?>(null) }
    var webViewGeneration by remember { mutableIntStateOf(0) }
    var webViewAlive by remember(webViewGeneration) { mutableStateOf(true) }
    var currentPageTrusted by remember(targetUrl, webViewGeneration) { mutableStateOf(false) }
    var reserveStatusText by remember { mutableStateOf<String?>(null) }
    var reserveClearToken by remember { mutableIntStateOf(0) }
    var lastHandledReserveNonce by remember { mutableStateOf(0L) }
    var showChooseMyselfPrompt by remember { mutableStateOf(false) }
    var pickerUsers by remember { mutableStateOf<List<ReserveUserProfile>?>(null) }
    var fillDetailsJob by remember { mutableStateOf<Job?>(null) }

    val expectedHost = remember(targetUrl) {
        runCatching { Uri.parse(targetUrl).host?.lowercase() }.getOrNull()
    }

    fun isTrustedTargetPageUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val parsed = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val schemeOk = parsed.scheme?.equals("https", ignoreCase = true) == true
        if (!schemeOk) return false
        val host = parsed.host?.lowercase() ?: return false
        return WebResourceBlocker.isSameRegistrableDomain(host, expectedHost)
    }

    LaunchedEffect(monitorPreset, targetUrl) {
        isLoading = true
        loadProgress = 0
        mainFrameError = null
        currentPageTrusted = false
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
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    isAlgorithmicDarkeningAllowed = false
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    @Suppress("DEPRECATION")
                    forceDark = WebSettings.FORCE_DARK_OFF
                }
                @Suppress("DEPRECATION")
                setGeolocationEnabled(false)
            }
            setBackgroundColor(currentThemeSpec.backgroundArgb)
        }
    }

    LaunchedEffect(containerLayout, webView, webViewAlive, themeSpec) {
        containerLayout.setBackgroundColor(themeSpec.backgroundArgb)
        if (webViewAlive) {
            webView.setBackgroundColor(themeSpec.backgroundArgb)
            runCatching {
                webView.evaluateJavascript(WebViewThemeScript.buildApplyThemeJs(themeSpec), null)
            }
        }
    }

    val isReserveBackInterceptActive = isReserveFlowActive ||
        (reserveRequestNonce > 0L && !pendingReserveNumber.isNullOrBlank())
    BackHandler(enabled = isReserveBackInterceptActive && webViewAlive) {
        when (
            resolveReserveBackAction(
                isReserveFlowActive = isReserveBackInterceptActive,
                isUserPickerOpen = pickerUsers != null,
                canWebViewGoBack = runCatching { webView.canGoBack() }.getOrDefault(false),
            )
        ) {
            ReserveBackAction.DISMISS_USER_PICKER -> {
                pickerUsers = null
            }
            ReserveBackAction.WEBVIEW_GO_BACK -> {
                fillDetailsJob?.cancel()
                fillDetailsJob = null
                showChooseMyselfPrompt = false
                reserveStatusText = null
                runCatching { webView.goBack() }
            }
            ReserveBackAction.EXIT_TO_APP -> {
                fillDetailsJob?.cancel()
                fillDetailsJob = null
                showChooseMyselfPrompt = false
                onExitReserveFlow()
            }
        }
    }

    LaunchedEffect(reserveRequestNonce, pendingReserveNumber, webViewAlive, currentPageTrusted, isLoading) {
        val numberToReserve = pendingReserveNumber?.filter { it.isDigit() }.orEmpty()
        if (reserveRequestNonce <= 0L || numberToReserve.isBlank() || reserveRequestNonce == lastHandledReserveNonce) {
            return@LaunchedEffect
        }
        reserveStatusText = "تم نسخ $numberToReserve • جاري فتح خانة الحجز…"
        if (!webViewAlive || !currentPageTrusted || isLoading) {
            return@LaunchedEffect
        }

        var finished = false
        var inputEverFilled = false
        var cardEverClicked = false
        var lineButtonClicked = false
        var planEverClicked = false
        var whoDropdownOpened = false
        var resumeStage = VodafoneReserveScript.STAGE_START
        var attempt = 0
        while (attempt < 90 && !finished && webViewAlive && currentPageTrusted) {
            attempt += 1
            val js = VodafoneReserveScript.buildReserveNumberJs(
                phoneNumber = numberToReserve,
                attemptNonce = reserveRequestNonce,
                resumeStage = resumeStage,
            )
            val rawResult = kotlinx.coroutines.suspendCancellableCoroutine<String?> { cont ->
                runCatching {
                    webView.evaluateJavascript(js) { res ->
                        if (cont.isActive) cont.resumeWith(Result.success(res))
                    }
                }.onFailure {
                    if (cont.isActive) cont.resumeWith(Result.success(null))
                }
            }
            var nextDelayMs = 600L
            if (rawResult != null && rawResult != "null") {
                val parsed = runCatching {
                    val unquoted = JSONObject("{\"v\":$rawResult}").getString("v")
                    JSONObject(unquoted)
                }.getOrNull()
                val status = parsed?.optString("status").orEmpty()
                val remainingMs = parsed?.optLong("remainingMs", 0L) ?: 0L
                if (parsed?.optBoolean("inputFilled") == true) {
                    inputEverFilled = true
                }
                if (parsed?.optBoolean("cardClicked") == true) {
                    cardEverClicked = true
                }
                if (parsed?.optBoolean("buttonClicked") == true) {
                    lineButtonClicked = true
                    if (resumeStage == VodafoneReserveScript.STAGE_START) {
                        resumeStage = VodafoneReserveScript.STAGE_AFTER_LINE_CHOSEN
                    }
                }
                if (parsed?.optBoolean("planClicked") == true) {
                    planEverClicked = true
                    resumeStage = VodafoneReserveScript.STAGE_AFTER_PLAN_CHOSEN
                }
                if (parsed?.optBoolean("whoDropdownClicked") == true) {
                    whoDropdownOpened = true
                }
                when (status) {
                    "INPUT_FILLED_WAITING_CARD" -> {
                        reserveStatusText = "تم لصق $numberToReserve • جاري الضغط على الخط أعلى العداد…"
                        nextDelayMs = 650L
                    }
                    "CARD_CLICKED_WAITING_DELAY" -> {
                        reserveStatusText = "تم اختيار الخط $numberToReserve • انتظار ثانيتين…"
                        nextDelayMs = remainingMs.coerceIn(100L, VodafoneReserveScript.POST_CARD_CLICK_DELAY_MS) + 60L
                    }
                    "WAITING_BOTTOM_BUTTON" -> {
                        reserveStatusText = "جاري الضغط على «إختر هذا الخط» أسفل الصفحة…"
                        nextDelayMs = 450L
                    }
                    "LINE_CHOSEN_WAITING_PLAN", "WAITING_PLAN_BUTTON" -> {
                        reserveStatusText = "تم اختيار الخط $numberToReserve • بانتظار زر «إختار باقة»…"
                        nextDelayMs = 650L
                    }
                    "PLAN_CLICKED_WAITING_SUMMARY", "WAITING_BUYING_FOR_WHO" -> {
                        reserveStatusText = "تم اختيار الباقة • جاري الوصول إلى «بتشتري لمين؟»…"
                        nextDelayMs = 650L
                    }
                    "WAITING_USER_MYSELF" -> {
                        finished = true
                        whoDropdownOpened = true
                        reserveStatusText = null
                        showChooseMyselfPrompt = true
                        break
                    }
                    "DONE" -> {
                        finished = true
                        reserveStatusText = "تم تجهيز $numberToReserve"
                        break
                    }
                }
                if (parsed?.optBoolean("whoDropdownClicked") == true && status == "WAITING_USER_MYSELF") {
                    finished = true
                    showChooseMyselfPrompt = true
                    break
                }
            }
            delay(nextDelayMs)
        }

        lastHandledReserveNonce = reserveRequestNonce
        if (!finished) {
            reserveStatusText = when {
                whoDropdownOpened -> {
                    showChooseMyselfPrompt = true
                    null
                }
                planEverClicked -> {
                    showChooseMyselfPrompt = true
                    "تم اختيار الباقة • انزل إلى «بتشتري لمين؟» واختر «لنفسي» ثم اضغط «إتمام العملية»"
                }
                lineButtonClicked -> "تم اختيار $numberToReserve • اضغط «إختار باقة» عند ظهورها"
                cardEverClicked -> "تم اختيار الخط $numberToReserve • اضغط «إختر هذا الخط» أسفل الصفحة"
                inputEverFilled -> "تم لصق $numberToReserve • اختر الخط أعلى العداد ثم اضغط «إختر هذا الخط»"
                else -> "تم نسخ $numberToReserve • الصقه في خانة البحث إن لم تظهر تلقائياً"
            }
        }
        reserveClearToken += 1
        onReserveHandled()
    }

    fun startFillingUserDetails(user: ReserveUserProfile) {
        if (!webViewAlive || !currentPageTrusted) {
            reserveStatusText = "تعذر إدخال البيانات لأن الصفحة غير جاهزة"
            reserveClearToken += 1
            return
        }
        fillDetailsJob?.cancel()
        fillDetailsJob = scope.launch {
            reserveStatusText = "جاري إدخال بيانات ${user.fullName}…"
            val attemptNonce = System.currentTimeMillis()
            val js = VodafoneReserveScript.buildFillUserDetailsJs(
                nationalId = user.nationalId,
                firstName = user.firstName,
                lastName = user.lastName,
                paymentProofOption = user.paymentProofOption.name,
                attemptNonce = attemptNonce,
            )
            var nidDone = false
            var firstDone = false
            var lastDone = false
            var allDone = false
            var nextDone = false
            var paymentDone = false
            var consentDone = false
            var goToPaymentDone = false
            var attempt = 0
            while (attempt < 60 && !goToPaymentDone && webViewAlive && currentPageTrusted) {
                attempt += 1
                val rawResult = kotlinx.coroutines.suspendCancellableCoroutine<String?> { cont ->
                    runCatching {
                        webView.evaluateJavascript(js) { res ->
                            if (cont.isActive) cont.resumeWith(Result.success(res))
                        }
                    }.onFailure {
                        if (cont.isActive) cont.resumeWith(Result.success(null))
                    }
                }
                if (rawResult != null && rawResult != "null") {
                    val parsed = runCatching {
                        val unquoted = JSONObject("{\"v\":$rawResult}").getString("v")
                        JSONObject(unquoted)
                    }.getOrNull()
                    nidDone = parsed?.optBoolean("nationalIdFilled") == true || nidDone
                    firstDone = parsed?.optBoolean("firstNameFilled") == true || firstDone
                    lastDone = parsed?.optBoolean("lastNameFilled") == true || lastDone
                    allDone = parsed?.optBoolean("allFilled") == true || allDone
                    nextDone = parsed?.optBoolean("nextClicked") == true || nextDone
                    paymentDone = parsed?.optBoolean("paymentSelected") == true || paymentDone
                    consentDone = parsed?.optBoolean("consentChecked") == true || consentDone
                    goToPaymentDone = parsed?.optBoolean("goToPaymentClicked") == true
                    when (parsed?.optString("status").orEmpty()) {
                        "WAITING_FIELDS" -> {
                            reserveStatusText = "جاري إدخال بيانات ${user.fullName}…"
                        }
                        "FIELDS_FILLED_WAITING_NEXT" -> {
                            reserveStatusText = "تم إدخال بيانات ${user.fullName} • انتظار لحظة ثم الضغط على «التالي»…"
                        }
                        "NEXT_CLICKED_WAITING_PAYMENT", "WAITING_PAYMENT_SECTION" -> {
                            reserveStatusText = "تم الضغط على «التالي» • بانتظار «بيانات دعم الدفع»…"
                        }
                        "VERIFYING_PAYMENT_OPTION" -> {
                            reserveStatusText = "جاري اختيار «${user.paymentProofOption.label}»…"
                        }
                        "WAITING_CONSENT_CHECKBOX" -> {
                            reserveStatusText = "تم اختيار «${user.paymentProofOption.label}» • جاري تحديد مربع الموافقة…"
                        }
                        "VERIFYING_CONSENT_CHECKBOX" -> {
                            reserveStatusText = "جاري التحقق من تحديد مربع الموافقة…"
                        }
                        "WAITING_GO_TO_PAYMENT" -> {
                            reserveStatusText = "تمت الموافقة • جاري الضغط على «الذهاب للدفع»…"
                        }
                        "DONE" -> {
                            goToPaymentDone = true
                            break
                        }
                    }
                }
                delay(600L)
            }
            reserveStatusText = when {
                goToPaymentDone -> "تم إدخال بيانات ${user.fullName} والضغط على «الذهاب للدفع»"
                consentDone -> "تم تحديد مربع الموافقة • اضغط «الذهاب للدفع» للمتابعة"
                paymentDone -> "تم اختيار «${user.paymentProofOption.label}» • حدّد مربع الموافقة ثم اضغط «الذهاب للدفع»"
                nextDone -> "تم الضغط على «التالي» • تحقق من اختيار «${user.paymentProofOption.label}»"
                allDone -> "تم إدخال بيانات ${user.fullName} • اضغط «التالي» للمتابعة"
                nidDone || firstDone || lastDone -> "تم إدخال جزء من بيانات ${user.fullName} • تحقق من باقي الحقول"
                else -> "لم يتم العثور على حقول البيانات • تأكد من اختيار «لنفسي» ثم حاول مجدداً"
            }
            reserveClearToken += 1
        }
    }

    LaunchedEffect(reserveClearToken) {
        if (reserveClearToken > 0) {
            delay(3_500L)
            reserveStatusText = null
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
                        if (selector.isNotBlank()) {
                            detectedSelector = selector
                        }
                        val count = CounterTextParser.parseTotalCount(
                            rawText = text,
                            allowStandaloneInteger = activeSelector.isNotBlank() ||
                                source == "VODAFONE_FOOTER_COUNTER",
                        )
                        val validCount = count?.takeIf { it >= com.example.model.MonitorTarget.MIN_VALID_COUNT }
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

        var pollJob: Job? = null
        val pageHost = expectedHost
        webView.onResume()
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
                        view?.loadUrl(upgraded)
                    }
                    return true
                }
                if (scheme != "https") return true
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
                currentPageTrusted = isTrustedTargetPageUrl(url)
                view?.setBackgroundColor(currentThemeSpec.backgroundArgb)
                runCatching {
                    view?.evaluateJavascript(WebViewThemeScript.buildApplyThemeJs(currentThemeSpec), null)
                }
            }

            override fun onPageCommitVisible(view: WebView?, url: String?) {
                if (!webViewAlive) return
                runCatching {
                    view?.evaluateJavascript(WebViewThemeScript.buildApplyThemeJs(currentThemeSpec), null)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (!webViewAlive) return
                isLoading = false
                loadProgress = 100
                runCatching {
                    view?.evaluateJavascript(WebViewThemeScript.buildApplyThemeJs(currentThemeSpec), null)
                }
                val trusted = isTrustedTargetPageUrl(url)
                currentPageTrusted = trusted
                if (!trusted) {
                    pollJob?.cancel()
                    return
                }
                pollJob?.cancel()
                pollJob = scope.launch {
                    var ticks = 0
                    while (webViewAlive && currentPageTrusted) {
                        delay(1500L)
                        ticks += 1
                        if (!webViewAlive || !currentPageTrusted || isLoading) continue
                        val shouldPoll = detectedCount == null
                        if (!shouldPoll && ticks >= 5) break
                        if (shouldPoll || ticks < 5) {
                            val selectorToWatch = counterSelector.ifBlank { detectedSelector }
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
            fillDetailsJob?.cancel()
            fillDetailsJob = null
            containerLayout.removeAllViews()
            runCatching {
                webView.stopLoading()
                webView.onPause()
                webView.webViewClient = WebViewClient()
                webView.destroy()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.background),
    ) {
        AndroidView(
            factory = { containerLayout },
            modifier = Modifier
                .fillMaxSize()
                .background(colorScheme.background),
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

        if (showChooseMyselfPrompt) {
            Card(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 12.dp, start = 16.dp, end = 16.dp)
                    .testTag("choose_myself_prompt_card"),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = colorScheme.surface.copy(alpha = 0.98f)),
                border = BorderStroke(1.5.dp, colorScheme.primary),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "اختر «لنفسي» ثم اضغط هنا",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { showChooseMyselfPrompt = false },
                            modifier = Modifier.testTag("dismiss_choose_myself_prompt_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "إغلاق",
                                tint = colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Button(
                        onClick = {
                            val users = loadReserveUsers?.invoke() ?: usersStore.loadUsers()
                            showChooseMyselfPrompt = false
                            when {
                                users.isEmpty() -> {
                                    reserveStatusText = "لا يوجد مستخدمون محفوظون • أضف مستخدماً من الإعدادات ← المستخدمون"
                                    reserveClearToken += 1
                                }
                                users.size == 1 -> {
                                    startFillingUserDetails(users.first())
                                }
                                else -> {
                                    pickerUsers = users
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("complete_reserve_process_button"),
                    ) {
                        Text(
                            text = "إتمام العملية",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        } else {
            reserveStatusText?.let { statusMsg ->
                Card(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 12.dp, start = 16.dp, end = 16.dp),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = colorScheme.surface.copy(alpha = 0.96f)),
                    border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.45f)),
                ) {
                    Text(
                        text = statusMsg,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }

        pickerUsers?.let { candidates ->
            AlertDialog(
                onDismissRequest = { pickerUsers = null },
                title = { Text("اختر المستخدم لشراء الخط") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        candidates.forEach { user ->
                            Surface(
                                onClick = {
                                    pickerUsers = null
                                    startFillingUserDetails(user)
                                },
                                shape = MaterialTheme.shapes.medium,
                                color = colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("reserve_picker_user_${user.id}"),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Person,
                                        contentDescription = null,
                                        tint = colorScheme.primary,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = user.fullName,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = colorScheme.onSurface,
                                        )
                                        Text(
                                            text = user.maskedNationalId(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = user.paymentProofOption.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(
                        onClick = { pickerUsers = null },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("إلغاء")
                    }
                },
                modifier = Modifier.testTag("reserve_user_picker_dialog"),
            )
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
    }
}

internal enum class ReserveBackAction {
    EXIT_TO_APP,
    DISMISS_USER_PICKER,
    WEBVIEW_GO_BACK,
}

internal fun resolveReserveBackAction(
    isReserveFlowActive: Boolean,
    isUserPickerOpen: Boolean,
    canWebViewGoBack: Boolean,
): ReserveBackAction = when {
    !isReserveFlowActive -> ReserveBackAction.EXIT_TO_APP
    isUserPickerOpen -> ReserveBackAction.DISMISS_USER_PICKER
    canWebViewGoBack -> ReserveBackAction.WEBVIEW_GO_BACK
    else -> ReserveBackAction.EXIT_TO_APP
}
