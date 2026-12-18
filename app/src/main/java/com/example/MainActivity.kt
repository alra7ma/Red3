package com.example

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AppThemeMode
import com.example.model.CounterAccentPalette
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.service.FloatingCounterOverlayService
import com.example.ui.MonitorViewModel
import com.example.ui.components.BatchBackupImportDialog
import com.example.ui.components.OnboardingDialog
import com.example.ui.components.SelectiveBackupImportDialog
import com.example.ui.navigation.AppTab
import com.example.ui.navigation.VipNumbersLaunch
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.LiveWebViewScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.RedCounterTheme
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald
import com.example.ui.vip.VipNumbersOverlay
import com.example.util.InternalLaunchGuard
import com.example.util.SystemSettingsHelper
import com.example.vip.VipNumbersViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_OPEN_VIP_PRESET = "extra_open_vip_preset"
        const val EXTRA_AUTO_START_VIP = "extra_auto_start_vip"
        const val EXTRA_VIP_TARGET_COUNT = "extra_vip_target_count"
        const val EXTRA_OPEN_TAB = "extra_open_tab"
        const val EXTRA_SELECT_COUNTER_KEY = "extra_select_counter_key"

        const val ACTION_SHORTCUT_VIP_RED = "com.example.action.SHORTCUT_VIP_RED"
        const val ACTION_SHORTCUT_VIP_FLEX = "com.example.action.SHORTCUT_VIP_FLEX"
    }

    private val pendingVipLaunch = MutableStateFlow<VipNumbersLaunch?>(null)
    private val pendingRequestedTab = MutableStateFlow<AppTab?>(null)
    private val pendingSelectedCounterKey = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)
        setContent {
            val viewModel: MonitorViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val useDarkTheme = when (state.prefs.themeMode) {
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK, AppThemeMode.OLED -> true
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            val activeCounter = state.counters.firstOrNull { it.key == state.prefs.activeCounterKey }
            val activeAccentColor = Color(
                activeCounter?.effectiveAccentColorArgb ?: CounterAccentPalette.CRIMSON_ARGB
            )
            RedCounterTheme(
                darkTheme = useDarkTheme,
                oledMode = state.prefs.themeMode == AppThemeMode.OLED,
                accentColor = activeAccentColor,
                themePalette = state.prefs.themePalette,
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    RedCounterMonitorRoot(
                        viewModel = viewModel,
                        pendingVipLaunch = pendingVipLaunch,
                        onClearPendingVipLaunch = { pendingVipLaunch.value = null },
                        pendingRequestedTab = pendingRequestedTab,
                        onClearPendingRequestedTab = { pendingRequestedTab.value = null },
                        pendingSelectedCounterKey = pendingSelectedCounterKey,
                        onClearPendingSelectedCounterKey = { pendingSelectedCounterKey.value = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(incoming: Intent?) {
        handleVipLaunchIntent(incoming)
        handleShortcutIntent(incoming)
        handleFloatingOverlayExtras(incoming)
    }

    private fun handleShortcutIntent(incoming: Intent?) {
        val action = incoming?.action ?: return
        val hasToken = InternalLaunchGuard.hasValidInternalToken(incoming)
        when (action) {
            ACTION_SHORTCUT_VIP_RED -> {
                incoming.action = null
                pendingVipLaunch.value = VipNumbersLaunch(
                    url = MonitorTarget.RED_URL,
                    title = "فودافون ريد",
                    preset = MonitorPreset.VODAFONE_RED,
                    autoStartOnOpen = hasToken,
                )
            }
            ACTION_SHORTCUT_VIP_FLEX -> {
                incoming.action = null
                pendingVipLaunch.value = VipNumbersLaunch(
                    url = MonitorTarget.FLEX_URL,
                    title = "فودافون فليكس",
                    preset = MonitorPreset.VODAFONE_FLEX,
                    autoStartOnOpen = hasToken,
                )
            }
        }
    }

    private fun handleVipLaunchIntent(incoming: Intent?) {
        if (incoming == null) return
        val presetName = incoming.getStringExtra(EXTRA_OPEN_VIP_PRESET) ?: return
        val autoStart = incoming.getBooleanExtra(EXTRA_AUTO_START_VIP, true)
        val extraTargetCount = incoming.getLongExtra(EXTRA_VIP_TARGET_COUNT, -1L).takeIf { it > 0L }
        incoming.removeExtra(EXTRA_OPEN_VIP_PRESET)
        incoming.removeExtra(EXTRA_AUTO_START_VIP)
        incoming.removeExtra(EXTRA_VIP_TARGET_COUNT)
        if (!InternalLaunchGuard.hasValidInternalToken(incoming)) return
        val preset = runCatching { MonitorPreset.valueOf(presetName) }.getOrNull()
            ?: MonitorPreset.VODAFONE_RED
        val (url, title) = when (preset) {
            MonitorPreset.VODAFONE_FLEX -> MonitorTarget.FLEX_URL to "فودافون فليكس"
            else -> MonitorTarget.RED_URL to "فودافون ريد"
        }
        pendingVipLaunch.value = VipNumbersLaunch(
            url = url,
            title = title,
            preset = preset,
            targetCount = extraTargetCount,
            autoStartOnOpen = autoStart,
        )
    }

    private fun handleFloatingOverlayExtras(incoming: Intent?) {
        if (incoming == null) return
        val hasToken = InternalLaunchGuard.hasValidInternalToken(incoming)
        incoming.getStringExtra(EXTRA_OPEN_TAB)?.takeIf { it.isNotBlank() }?.let { tabName ->
            incoming.removeExtra(EXTRA_OPEN_TAB)
            if (hasToken) {
                runCatching { AppTab.valueOf(tabName) }.getOrNull()?.let { tab ->
                    pendingRequestedTab.value = tab
                }
            }
        }
        incoming.getStringExtra(EXTRA_SELECT_COUNTER_KEY)?.takeIf { it.isNotBlank() }?.let { key ->
            incoming.removeExtra(EXTRA_SELECT_COUNTER_KEY)
            if (hasToken) {
                pendingSelectedCounterKey.value = key
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RedCounterMonitorRoot(
    viewModel: MonitorViewModel = viewModel(),
    pendingVipLaunch: MutableStateFlow<VipNumbersLaunch?>? = null,
    onClearPendingVipLaunch: () -> Unit = {},
    pendingRequestedTab: MutableStateFlow<AppTab?>? = null,
    onClearPendingRequestedTab: () -> Unit = {},
    pendingSelectedCounterKey: MutableStateFlow<String?>? = null,
    onClearPendingSelectedCounterKey: () -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val vipViewModel: VipNumbersViewModel = viewModel()
    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by rememberSaveable { mutableStateOf(AppTab.DASHBOARD) }
    var autoEnablePickerForCustom by rememberSaveable { mutableStateOf(false) }
    var pendingOverlayEnableAfterGrant by remember { mutableStateOf(false) }
    var vipTabLaunch by remember {
        mutableStateOf(
            VipNumbersLaunch(
                url = MonitorTarget.RED_URL,
                title = "فودافون ريد",
                preset = MonitorPreset.VODAFONE_RED,
                autoStartOnOpen = false,
                launchNonce = 0L,
            )
        )
    }

    val activeCounter = state.counters.firstOrNull { it.key == state.prefs.activeCounterKey }
    val activeAccent = Color(
        activeCounter?.effectiveAccentColorArgb ?: CounterAccentPalette.CRIMSON_ARGB
    )

    if (pendingVipLaunch != null) {
        val incomingVip by pendingVipLaunch.collectAsStateWithLifecycle()
        LaunchedEffect(incomingVip) {
            incomingVip?.let { req ->
                vipTabLaunch = req
                currentTab = AppTab.VIP
                onClearPendingVipLaunch()
            }
        }
    }

    if (pendingRequestedTab != null) {
        val requestedTab by pendingRequestedTab.collectAsStateWithLifecycle()
        LaunchedEffect(requestedTab) {
            requestedTab?.let { tab ->
                currentTab = tab
                onClearPendingRequestedTab()
            }
        }
    }

    if (pendingSelectedCounterKey != null) {
        val selectedCounterKey by pendingSelectedCounterKey.collectAsStateWithLifecycle()
        LaunchedEffect(selectedCounterKey) {
            selectedCounterKey?.takeIf { it.isNotBlank() }?.let { key ->
                viewModel.selectCounter(key)
                currentTab = AppTab.DASHBOARD
                onClearPendingSelectedCounterKey()
            }
        }
    }

    var hasNotificationPermission by remember {
        mutableStateOf(SystemSettingsHelper.hasNotificationPermission(context))
    }
    var isIgnoringBatteryOptimizations by remember {
        mutableStateOf(SystemSettingsHelper.isIgnoringBatteryOptimizations(context))
    }
    var isBackgroundDataUnrestricted by remember {
        mutableStateOf(SystemSettingsHelper.isBackgroundDataUnrestricted(context))
    }
    var hasOverlayPermission by remember {
        mutableStateOf(FloatingCounterOverlayService.canDrawOverlays(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.checkOnAppOpen()
                Lifecycle.Event.ON_RESUME -> {
                    isIgnoringBatteryOptimizations =
                        SystemSettingsHelper.isIgnoringBatteryOptimizations(context)
                    isBackgroundDataUnrestricted =
                        SystemSettingsHelper.isBackgroundDataUnrestricted(context)
                    hasOverlayPermission = FloatingCounterOverlayService.canDrawOverlays(context)
                    hasNotificationPermission = SystemSettingsHelper.hasNotificationPermission(context)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotificationPermission = granted
    }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        val granted = FloatingCounterOverlayService.canDrawOverlays(context)
        hasOverlayPermission = granted
        if (granted && pendingOverlayEnableAfterGrant) {
            viewModel.setFloatingOverlayEnabled(true)
        }
        pendingOverlayEnableAfterGrant = false
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val result = runCatching {
                val json = viewModel.exportLocalBackupJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("تعذر فتح ملف التصدير")
                }
            }
            snackbarHostState.showSnackbar(
                if (result.isSuccess) "تم تصدير النسخة الاحتياطية المحلية بنجاح"
                else "تعذر تصدير النسخة الاحتياطية"
            )
        }
    }

    fun handleBackupUris(uris: List<Uri>, preferSinglePreview: Boolean) {
        if (uris.isEmpty()) return
        coroutineScope.launch {
            if (preferSinglePreview && uris.size == 1) {
                val jsonText = withContext(Dispatchers.IO) {
                    SystemSettingsHelper.readUriUtf8Text(context, uris.first())
                }
                if (jsonText != null) {
                    viewModel.prepareBackupImport(jsonText)
                } else {
                    snackbarHostState.showSnackbar("تعذر قراءة الملف المختار")
                }
            } else {
                val loaded = withContext(Dispatchers.IO) {
                    SystemSettingsHelper.loadBackupFilesFromUris(context, uris)
                }
                if (loaded.isNotEmpty()) {
                    viewModel.prepareMultipleBackupImports(loaded)
                } else {
                    snackbarHostState.showSnackbar("تعذر قراءة الملفات المختارة")
                }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> handleBackupUris(uris, preferSinglePreview = true) }

    val importMultipleBackupsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> handleBackupUris(uris, preferSinglePreview = false) }

    fun requestOverlayPermission() {
        pendingOverlayEnableAfterGrant = true
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        )
        runCatching { overlayPermissionLauncher.launch(intent) }
            .onFailure {
                pendingOverlayEnableAfterGrant = false
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
                }
            }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(state.prefs.anyMonitoringEnabled) {
        viewModel.ensureServiceRunningIfEnabled()
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.undoDeleteEvents.collect { backup ->
            val res = snackbarHostState.showSnackbar(
                message = "تم حذف «${backup.entity.name}»",
                actionLabel = "تراجع",
                duration = SnackbarDuration.Long,
            )
            if (res == SnackbarResult.ActionPerformed) {
                viewModel.undoDeleteCustomCounter(backup)
            }
        }
    }

    if (!state.prefs.hasCompletedOnboarding &&
        state.pendingBackupPreview == null &&
        state.pendingBatchBackupPreview == null
    ) {
        OnboardingDialog(
            onFinish = viewModel::completeOnboarding,
            onImportBackupClick = {
                importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            },
        )
    }

    val isLiveFullscreenActive = currentTab == AppTab.LIVE_PAGE

    BackHandler(enabled = currentTab != AppTab.DASHBOARD) {
        currentTab = AppTab.DASHBOARD
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                if (!isLiveFullscreenActive) {
                    val topBarTitle = when (state.prefs.monitorPreset) {
                        MonitorPreset.VODAFONE_RED -> "عداد أرقام ريد"
                        MonitorPreset.VODAFONE_FLEX -> "عداد أرقام فليكس"
                        MonitorPreset.CUSTOM -> activeCounter?.shortTitle ?: stringResource(R.string.app_name)
                    }
                    val isLive = activeCounter?.isMonitoringEnabled ?: state.prefs.isMonitoringEnabled
                    Column {
                        CenterAlignedTopAppBar(
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    state.runtime.isPausedNoInternet -> SignalAmber
                                                    isLive -> SignalEmerald
                                                    else -> activeAccent
                                                }
                                            ),
                                    )
                                    Text(
                                        text = topBarTitle,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("top_bar_title"),
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background,
                            ),
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                        )
                    }
                }
            },
            bottomBar = {
                if (!useRail && !isLiveFullscreenActive) {
                    NavigationBar(tonalElevation = 2.dp) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.titleRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.titleRes),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier.testTag(tab.testTag),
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
                if (useRail && !isLiveFullscreenActive) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.titleRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.titleRes),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val contentWidthModifier = if (currentTab == AppTab.LIVE_PAGE) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                    }
                    Crossfade(
                        targetState = currentTab,
                        animationSpec = tween(durationMillis = 85),
                        label = "tab_crossfade",
                        modifier = contentWidthModifier,
                    ) { tab ->
                        when (tab) {
                            AppTab.DASHBOARD -> DashboardScreen(
                                state = state,
                                hasNotificationPermission = hasNotificationPermission,
                                isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                                isBackgroundDataUnrestricted = isBackgroundDataUnrestricted,
                                onRequestNotificationPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationPermissionLauncher.launch(
                                            Manifest.permission.POST_NOTIFICATIONS
                                        )
                                    }
                                },
                                onRequestIgnoreBatteryOptimizations = {
                                    SystemSettingsHelper.requestBatteryOptimizationExemption(context)
                                },
                                onRequestUnrestrictedData = {
                                    SystemSettingsHelper.openUnrestrictedDataSettings(context)
                                },
                                onStartMonitoring = { viewModel.startMonitoring() },
                                onStopMonitoring = { viewModel.stopMonitoring() },
                                onCheckNow = viewModel::checkNow,
                                onSelectCounter = viewModel::selectCounter,
                                onAddCustomCounter = { name, url, initialConfig ->
                                    viewModel.addCustomCounter(name, url, initialConfig) {
                                        autoEnablePickerForCustom = true
                                        currentTab = AppTab.LIVE_PAGE
                                    }
                                },
                                onDeleteUnchangedSnapshots = viewModel::deleteUnchangedSnapshots,
                                onDeleteErrorSnapshots = viewModel::deleteErrorSnapshots,
                                onDeleteSmallIncreases = viewModel::deleteSmallIncreases,
                                onOpenLivePickerTab = {
                                    autoEnablePickerForCustom = true
                                    currentTab = AppTab.LIVE_PAGE
                                },
                            )

                            AppTab.LIVE_PAGE -> LiveWebViewScreen(
                                monitorPreset = state.prefs.monitorPreset,
                                targetUrl = state.prefs.effectiveTargetUrl,
                                customCssSelector = state.prefs.effectiveCssSelector,
                                autoEnablePickerOnLoad = autoEnablePickerForCustom,
                                onAutoPickerConsumed = { autoEnablePickerForCustom = false },
                                onLiveReadingDetected = viewModel::onLivePageReading,
                                onElementPicked = viewModel::onCustomElementPicked,
                                onResetToAuto = viewModel::resetToAutoDetection,
                            )

                            AppTab.VIP -> {
                                val redTargetCount = state.counters
                                    .firstOrNull { it.key == MonitorTarget.KEY_RED }
                                    ?.stats
                                    ?.lastKnownCount
                                    ?.takeIf { it > 0L }
                                val flexTargetCount = state.counters
                                    .firstOrNull { it.key == MonitorTarget.KEY_FLEX }
                                    ?.stats
                                    ?.lastKnownCount
                                    ?.takeIf { it > 0L }
                                val preferredUrl = when {
                                    vipTabLaunch.launchNonce > 0L -> vipTabLaunch.url
                                    state.prefs.monitorPreset == MonitorPreset.VODAFONE_FLEX -> MonitorTarget.FLEX_URL
                                    else -> MonitorTarget.RED_URL
                                }
                                val preferredTitle = if (preferredUrl == MonitorTarget.FLEX_URL) {
                                    "فودافون فليكس"
                                } else {
                                    "فودافون ريد"
                                }
                                val preferredTarget = if (preferredUrl == MonitorTarget.FLEX_URL) {
                                    flexTargetCount ?: vipTabLaunch.targetCount
                                } else {
                                    redTargetCount ?: vipTabLaunch.targetCount
                                }
                                VipNumbersOverlay(
                                    initialUrl = preferredUrl,
                                    counterTitle = preferredTitle,
                                    autoStartOnOpen = vipTabLaunch.autoStartOnOpen,
                                    launchNonce = vipTabLaunch.launchNonce,
                                    expectedTargetCount = preferredTarget,
                                    redTargetCount = redTargetCount,
                                    flexTargetCount = flexTargetCount,
                                    isEmbeddedTab = true,
                                    vipViewModel = vipViewModel,
                                )
                            }

                            AppTab.HISTORY -> HistoryScreen(
                                allSnapshots = state.allHistory,
                                counters = state.counters,
                                activeCounterKey = state.prefs.activeCounterKey,
                                activeUnchangedCount = state.unchangedCount,
                                activeErrorCount = state.errorCount,
                                activeSmallIncreasesCount = state.smallIncreasesCount,
                                onClearHistory = viewModel::clearHistoryByCounterKey,
                                onDeleteSnapshot = viewModel::deleteSnapshot,
                                onDeleteUnchangedSnapshots = viewModel::deleteUnchangedSnapshots,
                                onDeleteErrorSnapshots = viewModel::deleteErrorSnapshots,
                                onDeleteSmallIncreases = viewModel::deleteSmallIncreases,
                            )

                            AppTab.SETTINGS -> SettingsScreen(
                                prefs = state.prefs,
                                counters = state.counters,
                                isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                                isBackgroundDataUnrestricted = isBackgroundDataUnrestricted,
                                hasOverlayPermission = hasOverlayPermission,
                                formatInterval = viewModel::formatIntervalArabic,
                                onFlashDropAlertChange = viewModel::setFlashDropAlertEnabled,
                                onAutoVipSnapshotChange = viewModel::setAutoVipSnapshotOnDropEnabled,
                                onPersistentNotificationChange = viewModel::setShowPersistentNotification,
                                onQuietHoursEnabledChange = viewModel::setQuietHoursEnabled,
                                onQuietStartMinutesChange = viewModel::setQuietStartMinutes,
                                onQuietEndMinutesChange = viewModel::setQuietEndMinutes,
                                onMorningSummaryEnabledChange = viewModel::setMorningSummaryEnabled,
                                onTestMorningSummary = viewModel::testMorningSummaryNotification,
                                onVibrationChange = viewModel::setVibrationEnabled,
                                onSelectAlertTone = viewModel::setAlertTone,
                                onThemeModeChange = viewModel::setThemeMode,
                                onThemePaletteChange = viewModel::setThemePalette,
                                onRequestIgnoreBatteryOptimizations = {
                                    SystemSettingsHelper.requestBatteryOptimizationExemption(context)
                                },
                                onRequestUnrestrictedData = {
                                    SystemSettingsHelper.openUnrestrictedDataSettings(context)
                                },
                                onFloatingOverlayChange = viewModel::setFloatingOverlayEnabled,
                                onFloatingOverlayConfigChange = viewModel::updateFloatingOverlayConfig,
                                onRequestOverlayPermission = ::requestOverlayPermission,
                                onTestAlert = viewModel::triggerTestAlert,
                                onSelectCounter = viewModel::selectCounter,
                                onUpdateCounterConfig = viewModel::updateCounterConfig,
                                onAddCustomCounter = { name, url, initialConfig ->
                                    viewModel.addCustomCounter(name, url, initialConfig) {
                                        autoEnablePickerForCustom = true
                                        currentTab = AppTab.LIVE_PAGE
                                    }
                                },
                                onUpdateCustomCounter = viewModel::updateCustomCounterDetails,
                                onDeleteCustomCounter = viewModel::deleteCustomCounter,
                                onOpenLivePickerForCounter = { key ->
                                    viewModel.selectCounter(key) {
                                        autoEnablePickerForCustom = true
                                        currentTab = AppTab.LIVE_PAGE
                                    }
                                },
                                onClearCustomSelector = viewModel::resetToAutoDetection,
                                onReplayOnboarding = viewModel::replayOnboarding,
                                onExportLocalBackup = {
                                    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)
                                        .format(Date())
                                    exportBackupLauncher.launch("red_counter_backup_$stamp.json")
                                },
                                onImportLocalBackup = {
                                    importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                onImportMultipleLocalBackups = {
                                    importMultipleBackupsLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                totalSnapshotsCount = state.allHistory.size,
                                onToggleCounterMonitoring = viewModel::setCounterMonitoringEnabled,
                            )
                        }
                    }
                }
            }
        }

        state.pendingBackupPreview?.let { preview ->
            SelectiveBackupImportDialog(
                preview = preview,
                onConfirm = viewModel::confirmBackupImport,
                onDismiss = viewModel::dismissBackupImport,
            )
        }

        state.pendingBatchBackupPreview?.let { batchPreview ->
            BatchBackupImportDialog(
                preview = batchPreview,
                onConfirm = viewModel::confirmBatchBackupImport,
                onDismiss = viewModel::dismissBatchBackupImport,
            )
        }
    }
}
