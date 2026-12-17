package com.example.ui.vip

import com.example.ui.icons.AppIcons
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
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
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.web.WebResourceBlocker
import com.example.model.MonitorTarget
import com.example.vip.AnalyzedNumber
import com.example.vip.VipNumbersViewModel
import com.example.vip.VipTab
import kotlinx.coroutines.launch

private const val VIP_MOBILE_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VipNumbersOverlay(
    initialUrl: String,
    counterTitle: String,
    autoStartOnOpen: Boolean,
    launchNonce: Long,
    expectedTargetCount: Long? = null,
    redTargetCount: Long? = null,
    flexTargetCount: Long? = null,
    isEmbeddedTab: Boolean = false,
    onClose: () -> Unit = {},
    vipViewModel: VipNumbersViewModel = viewModel(),
) {
    val context = LocalContext.current
    val uiState by vipViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var inspectedNumber by remember { mutableStateOf<AnalyzedNumber?>(null) }
    var showReferenceSheet by remember { mutableStateOf(false) }
    var showSourceAuditSheet by remember { mutableStateOf(false) }
    var webViewGeneration by remember { mutableIntStateOf(0) }
    val pageHost = remember(uiState.targetUrl) {
        runCatching { Uri.parse(uiState.targetUrl).host?.lowercase() }.getOrNull()
    }
    val starredNumbers = remember(uiState.vaultEntries) {
        uiState.vaultEntries.map { it.number }.toSet()
    }
    val toggleStar: (AnalyzedNumber) -> Unit = remember(vipViewModel) {
        { item ->
            vipViewModel.toggleVaultItem(item) { added ->
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(
                        if (added) "تم حفظ ${item.number} في الخزنة"
                        else "تمت إزالة ${item.number} من الخزنة",
                    )
                }
            }
        }
    }

    val backgroundWebView = remember(context, webViewGeneration) {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            }
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = android.view.View.OVER_SCROLL_NEVER
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
                loadsImagesAutomatically = false
                blockNetworkImage = true
                cacheMode = WebSettings.LOAD_DEFAULT
                userAgentString = VIP_MOBILE_USER_AGENT
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                mediaPlaybackRequiresUserGesture = true
                setSupportZoom(false)
                builtInZoomControls = false
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                databaseEnabled = false
                @Suppress("DEPRECATION")
                setGeolocationEnabled(false)
                allowFileAccess = false
                allowContentAccess = false
            }
            addJavascriptInterface(vipViewModel.WebExtractorJsBridge(), "VipExtractorBridge")
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    vipViewModel.onWebProgressChanged(newProgress, view?.url)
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
            webViewClient = object : WebViewClient() {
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
                    val reqUri = request?.url
                    val currentHost = pageHost ?: runCatching { Uri.parse(view?.url ?: "").host?.lowercase() }.getOrNull()
                    if (request?.isForMainFrame == false &&
                        WebResourceBlocker.shouldBlockForHeadless(reqUri, currentHost)
                    ) {
                        return WebResourceBlocker.emptyResponse()
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    if (url != "about:blank") {
                        vipViewModel.onWebPageStarted(url)
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    if (url != null && url != "about:blank") {
                        vipViewModel.onWebPageFinished(url)
                    }
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    if (request?.isForMainFrame == true) {
                        val desc = error?.description?.toString()?.takeIf { it.isNotBlank() }
                            ?: "تعذر الاتصال بالموقع"
                        vipViewModel.onWebPageError(desc)
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?,
                ): Boolean {
                    vipViewModel.detachWebView(view ?: return true)
                    vipViewModel.onWebPageError("توقف محرك الصفحة مؤقتًا، تم تجهيز محرك جديد.")
                    if (webViewGeneration < 3) {
                        webViewGeneration += 1
                    }
                    return true
                }
            }
        }
    }

    DisposableEffect(backgroundWebView) {
        vipViewModel.attachWebView(backgroundWebView)
        onDispose {
            vipViewModel.detachWebView(backgroundWebView)
            runCatching {
                backgroundWebView.removeJavascriptInterface("VipExtractorBridge")
                backgroundWebView.webViewClient = WebViewClient()
                backgroundWebView.stopLoading()
                backgroundWebView.destroy()
            }
        }
    }

    LaunchedEffect(launchNonce) {
        vipViewModel.prepareLaunchIfNeeded(
            launchNonce = launchNonce,
            initialUrl = initialUrl,
            autoStartOnOpen = autoStartOnOpen,
            targetCount = expectedTargetCount,
        )
    }

    LaunchedEffect(expectedTargetCount, redTargetCount, flexTargetCount, uiState.targetUrl) {
        val resolvedTarget = when (uiState.targetUrl) {
            MonitorTarget.RED_URL -> redTargetCount ?: expectedTargetCount
            MonitorTarget.FLEX_URL -> flexTargetCount ?: expectedTargetCount
            else -> expectedTargetCount
        }
        vipViewModel.updateExpectedTargetCount(resolvedTarget)
    }

    LaunchedEffect(uiState.targetUrl, uiState.webReloadToken, webViewGeneration) {
        if (uiState.targetUrl.startsWith("https://")) {
            backgroundWebView.onResume()
            backgroundWebView.loadUrl(uiState.targetUrl)
        }
    }

    BackHandler(enabled = !isEmbeddedTab || uiState.activeTab != VipTab.EXTRACT) {
        if (uiState.activeTab != VipTab.EXTRACT) {
            vipViewModel.setActiveTab(VipTab.EXTRACT)
        } else {
            onClose()
        }
    }

    inspectedNumber?.let { target ->
        NumberInspectorBottomSheet(
            item = target,
            metrics = uiState.metricsByNumber[target.number],
            isStarred = target.number in starredNumbers,
            onToggleStar = toggleStar,
            onDismiss = { inspectedNumber = null },
            onCopied = { msg ->
                coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
            },
        )
    }

    if (showReferenceSheet) {
        SpecReferenceBottomSheet(onDismiss = { showReferenceSheet = false })
    }

    if (showSourceAuditSheet) {
        val result = uiState.analysisResult
        SourceAuditBottomSheet(
            records = result?.extraction?.matchedParagraphRecords.orEmpty(),
            totalParagraphsScanned = result?.extraction?.sourceParagraphCount ?: 0,
            onDismiss = { showSourceAuditSheet = false },
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = !isEmbeddedTab && maxWidth >= 680.dp
        val acceptedBadge = uiState.analysisResult?.acceptedCount ?: 0
        val vaultBadge = uiState.vaultEntries.size

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .testTag("vip_numbers_overlay_screen"),
            contentWindowInsets = if (isEmbeddedTab) WindowInsets(0.dp) else WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                if (isEmbeddedTab) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    FilterChip(
                                        selected = uiState.targetUrl == MonitorTarget.RED_URL,
                                        onClick = {
                                            if (uiState.targetUrl != MonitorTarget.RED_URL) {
                                                vipViewModel.prepareLaunch(
                                                    initialUrl = MonitorTarget.RED_URL,
                                                    autoStartOnOpen = false,
                                                    targetCount = redTargetCount,
                                                )
                                            }
                                        },
                                        label = { Text("فودافون ريد", maxLines = 1) },
                                        modifier = Modifier.testTag("vip_source_red_chip"),
                                    )
                                    FilterChip(
                                        selected = uiState.targetUrl == MonitorTarget.FLEX_URL,
                                        onClick = {
                                            if (uiState.targetUrl != MonitorTarget.FLEX_URL) {
                                                vipViewModel.prepareLaunch(
                                                    initialUrl = MonitorTarget.FLEX_URL,
                                                    autoStartOnOpen = false,
                                                    targetCount = flexTargetCount,
                                                )
                                            }
                                        },
                                        label = { Text("فودافون فليكس", maxLines = 1) },
                                        modifier = Modifier.testTag("vip_source_flex_chip"),
                                    )
                                }
                                IconButton(
                                    onClick = { showReferenceSheet = true },
                                    modifier = Modifier.testTag("vip_spec_reference_button"),
                                ) {
                                    Icon(
                                        imageVector = AppIcons.AutoMirrored.Filled.MenuBook,
                                        contentDescription = "مرجع المواصفة",
                                    )
                                }
                            }

                            PrimaryTabRow(
                                selectedTabIndex = VipTab.entries.indexOf(uiState.activeTab).coerceAtLeast(0),
                                containerColor = MaterialTheme.colorScheme.surface,
                            ) {
                                VipTab.entries.forEach { tab ->
                                    val badgeCount = when (tab) {
                                        VipTab.REGISTRY -> acceptedBadge
                                        VipTab.VAULT -> vaultBadge
                                        else -> 0
                                    }
                                    Tab(
                                        selected = uiState.activeTab == tab,
                                        onClick = { vipViewModel.setActiveTab(tab) },
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Text(
                                                    text = tab.arabicTitle,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (badgeCount > 0) {
                                                    Badge {
                                                        Text(
                                                            text = if (badgeCount > 999) "999+" else badgeCount.toString(),
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        modifier = Modifier.testTag("vip_tab_${tab.name}"),
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                        }
                    }
                } else {
                    CenterAlignedTopAppBar(
                        title = {
                            Text(
                                text = counterTitle,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium,
                            )
                        },
                        navigationIcon = {
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier.testTag("vip_close_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "رجوع",
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { showReferenceSheet = true },
                                modifier = Modifier.testTag("vip_spec_reference_button"),
                            ) {
                                Icon(
                                    imageVector = AppIcons.AutoMirrored.Filled.MenuBook,
                                    contentDescription = "مرجع المواصفة",
                                )
                            }
                        },
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                    )
                }
            },
            bottomBar = {
                if (!isEmbeddedTab && !useRail) {
                    NavigationBar {
                        VipTab.entries.forEach { tab ->
                            val badgeCount = when (tab) {
                                VipTab.REGISTRY -> acceptedBadge
                                VipTab.VAULT -> vaultBadge
                                else -> 0
                            }
                            NavigationBarItem(
                                selected = uiState.activeTab == tab,
                                onClick = { vipViewModel.setActiveTab(tab) },
                                icon = {
                                    if (badgeCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge {
                                                    Text(text = if (badgeCount > 999) "999+" else badgeCount.toString())
                                                }
                                            },
                                        ) {
                                            Icon(
                                                imageVector = tab.iconVector(),
                                                contentDescription = tab.arabicTitle,
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = tab.iconVector(),
                                            contentDescription = tab.arabicTitle,
                                        )
                                    }
                                },
                                label = { Text(tab.arabicTitle, maxLines = 1) },
                                modifier = Modifier.testTag("vip_tab_${tab.name}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (!isEmbeddedTab && useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        VipTab.entries.forEach { tab ->
                            val badgeCount = when (tab) {
                                VipTab.REGISTRY -> acceptedBadge
                                VipTab.VAULT -> vaultBadge
                                else -> 0
                            }
                            NavigationRailItem(
                                selected = uiState.activeTab == tab,
                                onClick = { vipViewModel.setActiveTab(tab) },
                                icon = {
                                    if (badgeCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge {
                                                    Text(text = if (badgeCount > 999) "999+" else badgeCount.toString())
                                                }
                                            },
                                        ) {
                                            Icon(
                                                imageVector = tab.iconVector(),
                                                contentDescription = tab.arabicTitle,
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = tab.iconVector(),
                                            contentDescription = tab.arabicTitle,
                                        )
                                    }
                                },
                                label = { Text(tab.arabicTitle, maxLines = 1) },
                                modifier = Modifier.testTag("vip_tab_${tab.name}"),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    // Keep active WebView non-zero opacity behind opaque UI so Chromium runs IntersectionObserver & JS timers at full speed
                    key(webViewGeneration) {
                        AndroidView(
                            factory = { backgroundWebView },
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(0.01f),
                        )
                    }

                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        AnimatedContent(
                            targetState = uiState.activeTab,
                            transitionSpec = {
                                fadeIn(tween(60)) togetherWith fadeOut(tween(45))
                            },
                            label = "vip_tab_transition",
                        ) { current ->
                            when (current) {
                                VipTab.EXTRACT -> ExtractTabScreen(
                                    uiState = uiState,
                                    viewModel = vipViewModel,
                                    onOpenRegistry = { vipViewModel.setActiveTab(VipTab.REGISTRY) },
                                )

                                VipTab.REGISTRY -> RegistryTabScreen(
                                    analysisResult = uiState.analysisResult,
                                    metricsByNumber = uiState.metricsByNumber,
                                    newlyArrivedNumbers = uiState.newlyArrivedNumbers,
                                    baselineRunTimestampMs = uiState.baselineRunTimestampMs,
                                    baselineRunTitle = uiState.baselineRunTitle,
                                    starredNumbers = starredNumbers,
                                    onInspectNumber = { inspectedNumber = it },
                                    onToggleStar = toggleStar,
                                    onCopied = { msg ->
                                        coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                                    },
                                )

                                VipTab.VAULT -> VaultTabScreen(
                                    vaultEntries = uiState.vaultEntries,
                                    analysisResult = uiState.analysisResult,
                                    metricsByNumber = uiState.metricsByNumber,
                                    onInspectNumber = { inspectedNumber = it },
                                    onUpdateNote = vipViewModel::updateVaultNote,
                                    onRemoveEntry = { number ->
                                        vipViewModel.removeFromVault(number)
                                        coroutineScope.launch {
                                            snackbarHostState.showSnackbar("تم حذف $number من الخزنة")
                                        }
                                    },
                                    onCopied = { msg ->
                                        coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                                    },
                                )

                                VipTab.STATS -> StatsTabScreen(
                                    analysisResult = uiState.analysisResult,
                                    onOpenSourceAudit = { showSourceAuditSheet = true },
                                    onCopiedReport = { msg ->
                                        coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun VipTab.iconVector() = when (this) {
    VipTab.EXTRACT -> AppIcons.Filled.TravelExplore
    VipTab.REGISTRY -> AppIcons.AutoMirrored.Filled.ListAlt
    VipTab.VAULT -> AppIcons.Filled.Bookmarks
    VipTab.STATS -> AppIcons.Filled.Analytics
}
