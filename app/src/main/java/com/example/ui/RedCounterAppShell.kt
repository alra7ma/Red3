package com.example.ui

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.model.CounterAccentPalette
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.service.FloatingCounterOverlayService
import com.example.ui.components.BatchBackupImportDialog
import com.example.ui.components.OnboardingDialog
import com.example.ui.components.SelectiveBackupImportDialog
import com.example.ui.navigation.AppTab
import com.example.ui.navigation.VipNumbersLaunch
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.LiveWebViewScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald
import com.example.ui.vip.VipNumbersOverlay
import com.example.util.CountFormatter
import com.example.util.LocalBackupHelper
import com.example.util.SystemSettingsHelper
import com.example.vip.VipNumbersViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    var isUnusedAppRestrictionsDisabled by remember { mutableStateOf(true) }
    var isUnusedAppRestrictionsSupported by remember { mutableStateOf(false) }
    var showUnusedAppRestrictionsDialog by remember { mutableStateOf(false) }

    fun refreshUnusedAppRestrictionsStatus() {
        SystemSettingsHelper.checkUnusedAppRestrictionsDisabled(context) { disabled, supported ->
            isUnusedAppRestrictionsDisabled = disabled
            isUnusedAppRestrictionsSupported = supported
        }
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
                    refreshUnusedAppRestrictionsStatus()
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
                LocalBackupHelper.parse(json)?.summarize()
            }
            val summary = result.getOrNull()
            snackbarHostState.showSnackbar(
                if (result.isSuccess && summary != null) {
                    "تم تصدير كل بيانات التطبيق (${CountFormatter.formatCount(summary.snapshotsCount)} قراءة • ${CountFormatter.formatCount(summary.vipVaultCount)} مميز • ${CountFormatter.formatCount(summary.vipArchivedRunsCount)} جولة)"
                } else if (result.isSuccess) {
                    "تم تصدير كل بيانات التطبيق بنجاح"
                } else {
                    "تعذر تصدير النسخة الاحتياطية"
                }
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

    fun requestOverlayPermission() {
        pendingOverlayEnableAfterGrant = true
        val launched = SystemSettingsHelper.launchOverlayPermissionSettings(context) { intent ->
            overlayPermissionLauncher.launch(intent)
        }
        if (!launched) {
            pendingOverlayEnableAfterGrant = false
        }
    }

    LaunchedEffect(Unit) {
        refreshUnusedAppRestrictionsStatus()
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
    val fullscreenChartController = remember { com.example.ui.components.FullscreenChartHostController() }

    BackHandler(enabled = currentTab != AppTab.DASHBOARD) {
        currentTab = AppTab.DASHBOARD
    }

    CompositionLocalProvider(
        com.example.ui.components.LocalFullscreenChartHost provides fullscreenChartController,
    ) {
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
                                isUnusedAppRestrictionsDisabled = isUnusedAppRestrictionsDisabled,
                                isUnusedAppRestrictionsSupported = isUnusedAppRestrictionsSupported,
                                onRequestDisableUnusedAppRestrictions = {
                                    showUnusedAppRestrictionsDialog = true
                                },
                                onStartMonitoring = { viewModel.startMonitoring() },
                                onStopMonitoring = { viewModel.stopMonitoring() },
                                onCheckNow = viewModel::checkNow,
                                onSelectCounter = viewModel::selectCounter,
                                onDeleteUnchangedSnapshots = viewModel::deleteUnchangedSnapshots,
                                onDeleteErrorSnapshots = viewModel::deleteErrorSnapshots,
                                onDeleteSmallIncreases = viewModel::deleteSmallIncreases,
                            )

                            AppTab.LIVE_PAGE -> LiveWebViewScreen(
                                monitorPreset = state.prefs.monitorPreset,
                                targetUrl = state.prefs.effectiveTargetUrl,
                                counterSelector = state.prefs.effectiveCssSelector,
                                onLiveReadingDetected = viewModel::onLivePageReading,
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
                                onOpenAppSettings = {
                                    SystemSettingsHelper.openAppDetailsSettings(context)
                                },
                                isUnusedAppRestrictionsDisabled = isUnusedAppRestrictionsDisabled,
                                isUnusedAppRestrictionsSupported = isUnusedAppRestrictionsSupported,
                                onRequestDisableUnusedAppRestrictions = {
                                    showUnusedAppRestrictionsDialog = true
                                },
                                onFloatingOverlayChange = viewModel::setFloatingOverlayEnabled,
                                onFloatingOverlayConfigChange = viewModel::updateFloatingOverlayConfig,
                                onRequestOverlayPermission = ::requestOverlayPermission,
                                onTestAlert = viewModel::triggerTestAlert,
                                onSelectCounter = viewModel::selectCounter,
                                onUpdateCounterConfig = viewModel::updateCounterConfig,
                                onReplayOnboarding = viewModel::replayOnboarding,
                                onExportLocalBackup = {
                                    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)
                                        .format(Date())
                                    exportBackupLauncher.launch("red_counter_backup_$stamp.json")
                                },
                                onImportLocalBackup = {
                                    importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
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

        if (showUnusedAppRestrictionsDialog) {
            AlertDialog(
                onDismissRequest = { showUnusedAppRestrictionsDialog = false },
                title = {
                    Text(
                        text = stringResource(R.string.unused_app_restrictions_dialog_title),
                        fontWeight = FontWeight.Bold,
                    )
                },
                text = {
                    Text(text = stringResource(R.string.unused_app_restrictions_dialog_message))
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showUnusedAppRestrictionsDialog = false
                            SystemSettingsHelper.openUnusedAppRestrictionsSettings(context)
                        },
                        modifier = Modifier.testTag("unused_app_restrictions_dialog_confirm"),
                    ) {
                        Text(text = stringResource(R.string.unused_app_restrictions_dialog_confirm))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showUnusedAppRestrictionsDialog = false },
                        modifier = Modifier.testTag("unused_app_restrictions_dialog_cancel"),
                    ) {
                        Text(text = stringResource(R.string.unused_app_restrictions_dialog_cancel))
                    }
                },
            )
        }

        com.example.ui.components.FullscreenChartOverlaySlot(fullscreenChartController)
    }
    }
}
