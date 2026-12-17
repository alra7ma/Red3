package com.example

import com.example.ui.icons.AppIcons
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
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
import com.example.ui.PendingBackupPreview
import com.example.ui.components.OnboardingDialog
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.LiveWebViewScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.RedCounterTheme
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald
import com.example.ui.vip.VipNumbersOverlay
import com.example.util.BackupImportMode
import com.example.util.BackupImportSelection
import com.example.util.CountFormatter
import com.example.util.InternalLaunchGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppTab(
    val titleRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    DASHBOARD(
        titleRes = R.string.nav_dashboard,
        selectedIcon = AppIcons.Filled.Radar,
        unselectedIcon = AppIcons.Outlined.Radar,
        testTag = "nav_tab_dashboard",
    ),
    LIVE_PAGE(
        titleRes = R.string.nav_live_page,
        selectedIcon = AppIcons.Filled.Public,
        unselectedIcon = AppIcons.Outlined.Public,
        testTag = "nav_tab_live_page",
    ),
    HISTORY(
        titleRes = R.string.nav_history,
        selectedIcon = AppIcons.Filled.History,
        unselectedIcon = AppIcons.Outlined.History,
        testTag = "nav_tab_history",
    ),
    SETTINGS(
        titleRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_tab_settings",
    ),
}

data class VipNumbersLaunch(
    val url: String,
    val title: String,
    val preset: MonitorPreset = MonitorPreset.VODAFONE_RED,
    val targetCount: Long? = null,
    val autoStartOnOpen: Boolean = true,
    val launchNonce: Long = System.currentTimeMillis(),
)

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_OPEN_VIP_PRESET = "extra_open_vip_preset"
        const val EXTRA_AUTO_START_VIP = "extra_auto_start_vip"
        const val EXTRA_VIP_TARGET_COUNT = "extra_vip_target_count"
        const val EXTRA_OPEN_TAB = "extra_open_tab"

        const val ACTION_SHORTCUT_VIP_RED = "com.example.action.SHORTCUT_VIP_RED"
        const val ACTION_SHORTCUT_VIP_FLEX = "com.example.action.SHORTCUT_VIP_FLEX"
    }

    private val pendingVipLaunch = MutableStateFlow<VipNumbersLaunch?>(null)
    private val pendingRequestedTab = MutableStateFlow<AppTab?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleVipLaunchIntent(intent)
        handleShortcutIntent(intent)
        handleFloatingOverlayExtras(intent)
        setContent {
            val viewModel: MonitorViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val useDarkTheme = when (state.prefs.themeMode) {
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK, AppThemeMode.OLED -> true
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            val useOledMode = state.prefs.themeMode == AppThemeMode.OLED
            val activeCounter = state.counters.firstOrNull { it.key == state.prefs.activeCounterKey }
            val activeAccentColor = Color(
                activeCounter?.effectiveAccentColorArgb ?: CounterAccentPalette.CRIMSON_ARGB
            )
            RedCounterTheme(
                darkTheme = useDarkTheme,
                oledMode = useOledMode,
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
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleVipLaunchIntent(intent)
        handleShortcutIntent(intent)
        handleFloatingOverlayExtras(intent)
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
        if (!InternalLaunchGuard.hasValidInternalToken(incoming)) {
            return
        }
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
        val tabName = incoming.getStringExtra(EXTRA_OPEN_TAB)
        if (!tabName.isNullOrBlank()) {
            incoming.removeExtra(EXTRA_OPEN_TAB)
            if (hasToken) {
                runCatching { AppTab.valueOf(tabName) }.getOrNull()?.let { tab ->
                    pendingRequestedTab.value = tab
                }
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
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by rememberSaveable { mutableStateOf(AppTab.DASHBOARD) }
    var autoEnablePickerForCustom by rememberSaveable { mutableStateOf(false) }
    var isLivePageFullscreen by rememberSaveable { mutableStateOf(false) }
    var pendingOverlayEnableAfterGrant by remember { mutableStateOf(false) }
    var activeVipLaunch by remember { mutableStateOf<VipNumbersLaunch?>(null) }
    val survivalGuidePrefs = remember(context) {
        context.getSharedPreferences("survival_guide_prefs", Context.MODE_PRIVATE)
    }
    var hasAcknowledgedSurvivalGuide by remember {
        mutableStateOf(survivalGuidePrefs.getBoolean("acknowledged_v1", false))
    }
    var showBackgroundSurvivalDialog by remember { mutableStateOf(false) }

    val activeCounter = state.counters.firstOrNull { it.key == state.prefs.activeCounterKey }
    val activeAccent = Color(
        activeCounter?.effectiveAccentColorArgb ?: CounterAccentPalette.CRIMSON_ARGB
    )

    if (pendingVipLaunch != null) {
        val incomingVip by pendingVipLaunch.collectAsStateWithLifecycle()
        LaunchedEffect(incomingVip) {
            incomingVip?.let { req ->
                activeVipLaunch = req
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

    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    fun checkIgnoringBattery(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun checkUnrestrictedData(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return true
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        return cm.restrictBackgroundStatus != ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
    }

    var isIgnoringBatteryOptimizations by remember {
        mutableStateOf(checkIgnoringBattery())
    }
    var isBackgroundDataUnrestricted by remember {
        mutableStateOf(checkUnrestrictedData())
    }
    var hasOverlayPermission by remember {
        mutableStateOf(FloatingCounterOverlayService.canDrawOverlays(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                viewModel.checkOnAppOpen()
            }
            if (event == Lifecycle.Event.ON_RESUME) {
                isIgnoringBatteryOptimizations = checkIgnoringBattery()
                isBackgroundDataUnrestricted = checkUnrestrictedData()
                hasOverlayPermission = FloatingCounterOverlayService.canDrawOverlays(context)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    hasNotificationPermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) == PackageManager.PERMISSION_GRANTED
                }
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
            pendingOverlayEnableAfterGrant = false
            viewModel.setFloatingOverlayEnabled(true)
        } else {
            pendingOverlayEnableAfterGrant = false
        }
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

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        coroutineScope.launch {
            val jsonText = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.bufferedReader(Charsets.UTF_8).readText()
                    }
                }
            }.getOrNull()
            if (jsonText != null) {
                viewModel.prepareBackupImport(jsonText)
            } else {
                snackbarHostState.showSnackbar("تعذر قراءة الملف المختار")
            }
        }
    }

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

    fun requestBatteryOptimizationExemption() {
        val directIntent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}"),
        )
        val fallbackIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        runCatching { context.startActivity(directIntent) }
            .onFailure { runCatching { context.startActivity(fallbackIntent) } }
    }

    fun openUnrestrictedDataSettings() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Intent(
                Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            )
        } else {
            Intent(Settings.ACTION_WIRELESS_SETTINGS)
        }
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        runCatching { context.startActivity(intent) }
            .onFailure { runCatching { context.startActivity(fallback) } }
    }

    fun openAppDetailsSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        )
        runCatching { context.startActivity(intent) }
    }

    fun openVipNumbersFor(preset: MonitorPreset) {
        val (vipUrl, vipTitle) = when (preset) {
            MonitorPreset.VODAFONE_FLEX -> MonitorTarget.FLEX_URL to "فودافون فليكس"
            else -> MonitorTarget.RED_URL to "فودافون ريد"
        }
        val counterTarget = state.counters
            .firstOrNull { it.preset == preset }
            ?.stats
            ?.lastKnownCount
            ?.takeIf { it > 0L }
            ?: state.prefs.lastKnownCount?.takeIf {
                it > 0L && state.prefs.monitorPreset == preset
            }
        activeVipLaunch = VipNumbersLaunch(
            url = vipUrl,
            title = vipTitle,
            preset = preset,
            targetCount = counterTarget,
            autoStartOnOpen = true,
        )
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(state.prefs.isMonitoringEnabled) {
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

    // Detailed First-Launch Onboarding
    if (!state.prefs.hasCompletedOnboarding && state.pendingBackupPreview == null) {
        OnboardingDialog(
            onFinish = viewModel::completeOnboarding,
            onImportBackupClick = {
                importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            },
        )
    }

    var previousTab by rememberSaveable { mutableStateOf(AppTab.DASHBOARD) }
    LaunchedEffect(currentTab) {
        if (currentTab == AppTab.LIVE_PAGE && previousTab != AppTab.LIVE_PAGE) {
            isLivePageFullscreen = !autoEnablePickerForCustom
        } else if (currentTab != AppTab.LIVE_PAGE && isLivePageFullscreen) {
            isLivePageFullscreen = false
        }
        previousTab = currentTab
    }

    val isLiveFullscreenActive = currentTab == AppTab.LIVE_PAGE && isLivePageFullscreen

    BackHandler(enabled = isLiveFullscreenActive) {
        isLivePageFullscreen = false
    }

    BackHandler(enabled = currentTab != AppTab.DASHBOARD && !isLiveFullscreenActive) {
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
                val isLive = state.runtime.isServiceRunning || state.prefs.isMonitoringEnabled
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
                                            state.runtime.isPausedNoInternet -> com.example.ui.theme.SignalAmber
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
                }
            },
            bottomBar = {
                if (!useRail && !isLiveFullscreenActive) {
                    NavigationBar {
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
                                label = { Text(stringResource(tab.titleRes)) },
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
                                label = { Text(stringResource(tab.titleRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.weight(1f).fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val contentWidthModifier = if (currentTab == AppTab.LIVE_PAGE) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier.fillMaxSize().widthIn(max = 760.dp)
                    }
                    Crossfade(
                        targetState = currentTab,
                        animationSpec = tween(durationMillis = 65),
                        label = "tab_crossfade",
                        modifier = contentWidthModifier,
                    ) { tab ->
                        when (tab) {
                            AppTab.DASHBOARD -> DashboardScreen(
                                state = state,
                                hasNotificationPermission = hasNotificationPermission,
                                isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                                isBackgroundDataUnrestricted = isBackgroundDataUnrestricted,
                                hasOverlayPermission = hasOverlayPermission,
                                onRequestNotificationPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationPermissionLauncher.launch(
                                            Manifest.permission.POST_NOTIFICATIONS
                                        )
                                    }
                                },
                                onRequestIgnoreBatteryOptimizations = ::requestBatteryOptimizationExemption,
                                onRequestUnrestrictedData = ::openUnrestrictedDataSettings,
                                onStartMonitoring = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !hasNotificationPermission
                                    ) {
                                        notificationPermissionLauncher.launch(
                                            Manifest.permission.POST_NOTIFICATIONS
                                        )
                                    }
                                    isIgnoringBatteryOptimizations = checkIgnoringBattery()
                                    isBackgroundDataUnrestricted = checkUnrestrictedData()
                                    viewModel.startMonitoring()
                                    if (!isIgnoringBatteryOptimizations) {
                                        requestBatteryOptimizationExemption()
                                    }
                                    if (!hasAcknowledgedSurvivalGuide ||
                                        !hasNotificationPermission ||
                                        !isIgnoringBatteryOptimizations ||
                                        !isBackgroundDataUnrestricted
                                    ) {
                                        showBackgroundSurvivalDialog = true
                                    }
                                },
                                onStopMonitoring = viewModel::stopMonitoring,
                                onCheckNow = viewModel::checkNow,
                                onSelectCounter = viewModel::selectCounter,
                                onDeleteCustomCounter = viewModel::deleteCustomCounter,
                                onToggleFloatingOverlay = { wantEnabled ->
                                    if (wantEnabled && !hasOverlayPermission) {
                                        requestOverlayPermission()
                                    } else {
                                        viewModel.setFloatingOverlayEnabled(wantEnabled)
                                    }
                                },
                                onOpenVipNumbers = ::openVipNumbersFor,
                                onOpenSettingsTab = { currentTab = AppTab.SETTINGS },
                                onOpenLivePickerTab = { currentTab = AppTab.LIVE_PAGE },
                                onOpenHistoryTab = { currentTab = AppTab.HISTORY },
                                onDeleteSnapshot = viewModel::deleteSnapshot,
                            )

                            AppTab.LIVE_PAGE -> LiveWebViewScreen(
                                monitorPreset = state.prefs.monitorPreset,
                                targetUrl = state.prefs.effectiveTargetUrl,
                                customCssSelector = state.prefs.effectiveCssSelector,
                                autoEnablePickerOnLoad = autoEnablePickerForCustom,
                                isFullscreen = isLivePageFullscreen,
                                onToggleFullscreen = { isLivePageFullscreen = !isLivePageFullscreen },
                                onAutoPickerConsumed = { autoEnablePickerForCustom = false },
                                onLiveReadingDetected = viewModel::onLivePageReading,
                                onElementPicked = viewModel::onCustomElementPicked,
                                onResetToAuto = viewModel::resetToAutoDetection,
                            )

                            AppTab.HISTORY -> HistoryScreen(
                                allSnapshots = state.allHistory,
                                counters = state.counters,
                                activeCounterKey = state.prefs.activeCounterKey,
                                onClearHistory = viewModel::clearHistoryByCounterKey,
                                onDeleteUnchangedSnapshots = viewModel::deleteUnchangedSnapshots,
                                onDeleteErrorSnapshots = viewModel::deleteErrorSnapshots,
                                onDeleteSnapshot = viewModel::deleteSnapshot,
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
                                onRequestIgnoreBatteryOptimizations = ::requestBatteryOptimizationExemption,
                                onRequestUnrestrictedData = ::openUnrestrictedDataSettings,
                                onFloatingOverlayChange = viewModel::setFloatingOverlayEnabled,
                                onFloatingOverlayConfigChange = viewModel::updateFloatingOverlayConfig,
                                onRequestOverlayPermission = ::requestOverlayPermission,
                                onTestAlert = viewModel::triggerTestAlert,
                                onSelectCounter = viewModel::selectCounter,
                                onUpdateCounterConfig = viewModel::updateCounterConfig,
                                onAddCustomCounter = { name, url, initialConfig ->
                                    viewModel.addCustomCounter(name, url, initialConfig)
                                    autoEnablePickerForCustom = true
                                    currentTab = AppTab.LIVE_PAGE
                                },
                                onUpdateCustomCounter = viewModel::updateCustomCounterDetails,
                                onDeleteCustomCounter = viewModel::deleteCustomCounter,
                                onOpenLivePickerForCounter = { key ->
                                    viewModel.selectCounter(key)
                                    autoEnablePickerForCustom = true
                                    currentTab = AppTab.LIVE_PAGE
                                },
                                onClearCustomSelector = viewModel::resetToAutoDetection,
                                onReplayOnboarding = viewModel::replayOnboarding,
                                onExportLocalBackup = {
                                    val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmm", java.util.Locale.US)
                                        .format(java.util.Date())
                                    exportBackupLauncher.launch("red_counter_backup_$stamp.json")
                                },
                                onImportLocalBackup = {
                                    importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                totalSnapshotsCount = state.allHistory.size,
                            )
                        }
                    }
                }
            }
        }

        // Full-screen VIP Numbers Extraction & Classification window
        activeVipLaunch?.let { vip ->
            val liveCounterTarget = state.counters
                .firstOrNull { it.preset == vip.preset }
                ?.stats
                ?.lastKnownCount
                ?.takeIf { it > 0L }
                ?: state.prefs.lastKnownCount?.takeIf {
                    it > 0L && state.prefs.monitorPreset == vip.preset
                }
                ?: vip.targetCount
            VipNumbersOverlay(
                initialUrl = vip.url,
                counterTitle = vip.title,
                autoStartOnOpen = vip.autoStartOnOpen,
                launchNonce = vip.launchNonce,
                expectedTargetCount = liveCounterTarget,
                onClose = { activeVipLaunch = null },
            )
        }

        if (showBackgroundSurvivalDialog) {
            BackgroundSurvivalDialog(
                hasNotificationPermission = hasNotificationPermission,
                isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                isBackgroundDataUnrestricted = isBackgroundDataUnrestricted,
                onRequestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                onRequestBatteryExemption = ::requestBatteryOptimizationExemption,
                onRequestUnrestrictedData = ::openUnrestrictedDataSettings,
                onOpenAppDetails = ::openAppDetailsSettings,
                onDismiss = {
                    hasAcknowledgedSurvivalGuide = true
                    survivalGuidePrefs.edit().putBoolean("acknowledged_v1", true).apply()
                    showBackgroundSurvivalDialog = false
                },
            )
        }

        state.pendingBackupPreview?.let { preview ->
            SelectiveBackupImportDialog(
                preview = preview,
                onConfirm = viewModel::confirmBackupImport,
                onDismiss = viewModel::dismissBackupImport,
            )
        }
    }
}

@Composable
private fun BackgroundSurvivalDialog(
    hasNotificationPermission: Boolean,
    isIgnoringBatteryOptimizations: Boolean,
    isBackgroundDataUnrestricted: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onRequestUnrestrictedData: () -> Unit,
    onOpenAppDetails: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "استمرار المراقبة في الخلفية",
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "لضمان عدم توقف المراقبة عند إغلاق التطبيق أو إطفاء الشاشة، تأكد من تفعيل الخيارات التالية:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SurvivalActionRow(
                    title = "١. الإزالة من تحسين البطارية",
                    subtitle = if (isIgnoringBatteryOptimizations) "مفعّل: مستثنى من القيود" else "مطلوب لمنع النظام من إيقاف التطبيق",
                    isDone = isIgnoringBatteryOptimizations,
                    actionLabel = if (isIgnoringBatteryOptimizations) "تم" else "تفعيل",
                    testTag = "survival_battery_btn",
                    onClick = onRequestBatteryExemption,
                )
                SurvivalActionRow(
                    title = "٢ و ٣. بيانات الجوال في الخلفية والاستخدام غير المقيد",
                    subtitle = if (isBackgroundDataUnrestricted) "الاستخدام غير المقيد متاح (تأكد من إعدادات بيانات التطبيق)" else "مقيّد — افتح إعدادات بيانات الجوال لتفعيل البيانات بالخلفية والبيانات غير المقيدة",
                    isDone = isBackgroundDataUnrestricted,
                    actionLabel = "إعدادات البيانات",
                    testTag = "survival_data_btn",
                    onClick = onRequestUnrestrictedData,
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    SurvivalActionRow(
                        title = "إذن الإشعارات",
                        subtitle = if (hasNotificationPermission) "مفعّل لعرض التنبيهات" else "مطلوب لتلقي إشعارات الزيادة",
                        isDone = hasNotificationPermission,
                        actionLabel = if (hasNotificationPermission) "تم" else "سماح",
                        testTag = "survival_notif_btn",
                        onClick = onRequestNotificationPermission,
                    )
                }
                SurvivalActionRow(
                    title = "٤. التشغيل التلقائي والعمل أثناء إطفاء الشاشة",
                    subtitle = "افتح معلومات التطبيق ← البطارية (غير مقيد) وبيانات الجوال (السماح بالخلفية والاستخدام غير المقيد) والتشغيل التلقائي.",
                    isDone = false,
                    actionLabel = "معلومات التطبيق",
                    testTag = "survival_app_details_btn",
                    onClick = onOpenAppDetails,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("survival_done_btn"),
            ) {
                Text("تم")
            }
        },
    )
}

@Composable
private fun SurvivalActionRow(
    title: String,
    subtitle: String,
    isDone: Boolean,
    actionLabel: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(
            1.dp,
            if (isDone) SignalEmerald.copy(alpha = 0.5f) else SignalAmber.copy(alpha = 0.45f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (isDone) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                contentDescription = null,
                tint = if (isDone) SignalEmerald else SignalAmber,
                modifier = Modifier.size(20.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                onClick = onClick,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(testTag),
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectiveBackupImportDialog(
    preview: PendingBackupPreview,
    onConfirm: (BackupImportSelection) -> Unit,
    onDismiss: () -> Unit,
) {
    var includeSettings by remember(preview) { mutableStateOf(true) }
    var includeCustomCounters by remember(preview) { mutableStateOf(true) }
    var includeSnapshotsAndStats by remember(preview) { mutableStateOf(true) }
    var includeVipData by remember(preview) { mutableStateOf(true) }
    var importMode by remember(preview) {
        mutableStateOf(
            if (preview.hasExistingData) BackupImportMode.MERGE else BackupImportMode.REPLACE
        )
    }
    val selection = BackupImportSelection(
        includeSettings = includeSettings,
        includeCustomCounters = includeCustomCounters,
        includeSnapshotsAndStats = includeSnapshotsAndStats,
        includeVipData = includeVipData,
        mode = if (preview.hasExistingData) importMode else BackupImportMode.REPLACE,
    )
    val summary = preview.summary
    val vipTotal = summary.vipVaultCount + summary.vipArchivedRunsCount

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "استيراد النسخة الاحتياطية",
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "حدد العناصر التي تريد استعادتها من الملف:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BackupCategoryCheckRow(
                    title = "الإعدادات والتنبيهات والمظهر",
                    subtitle = "حالة المراقبة، النغمات، الساعات الهادئة، والمظهر",
                    checked = includeSettings,
                    onCheckedChange = { includeSettings = it },
                    testTag = "backup_cat_settings",
                )
                BackupCategoryCheckRow(
                    title = "العدادات المخصصة (${CountFormatter.formatCount(summary.customCountersCount)})",
                    subtitle = "روابط وأدوات التحديد اليدوي للعدادات المضافة",
                    checked = includeCustomCounters,
                    onCheckedChange = { includeCustomCounters = it },
                    testTag = "backup_cat_counters",
                )
                BackupCategoryCheckRow(
                    title = "القراءات والإحصائيات (${CountFormatter.formatCount(summary.snapshotsCount)})",
                    subtitle = "سجل التغيرات والمخطط البياني وإحصائيات ${CountFormatter.formatCount(summary.statsCountersCount)} عداد",
                    checked = includeSnapshotsAndStats,
                    onCheckedChange = { includeSnapshotsAndStats = it },
                    testTag = "backup_cat_snapshots",
                )
                BackupCategoryCheckRow(
                    title = "الأرقام المميزة VIP (${CountFormatter.formatCount(vipTotal)})",
                    subtitle = "خزنة المميز (${CountFormatter.formatCount(summary.vipVaultCount)}) وأرشيف الجولات (${CountFormatter.formatCount(summary.vipArchivedRunsCount)})",
                    checked = includeVipData,
                    onCheckedChange = { includeVipData = it },
                    testTag = "backup_cat_vip",
                )

                if (preview.hasExistingData) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "طريقة الاستيراد (توجد بيانات حالية):",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = importMode == BackupImportMode.MERGE,
                            onClick = { importMode = BackupImportMode.MERGE },
                            label = { Text("دمج مع الموجود") },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("backup_mode_merge"),
                        )
                        FilterChip(
                            selected = importMode == BackupImportMode.REPLACE,
                            onClick = { importMode = BackupImportMode.REPLACE },
                            label = { Text("حذف الموجود والاستبدال") },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("backup_mode_replace"),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selection) },
                enabled = selection.hasAnySelected,
                modifier = Modifier.testTag("backup_confirm_import_btn"),
            ) {
                Text("استيراد المحدد")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("backup_cancel_import_btn"),
            ) {
                Text("إلغاء")
            }
        },
    )
}

@Composable
private fun BackupCategoryCheckRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (checked) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        },
        border = BorderStroke(
            1.dp,
            if (checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onCheckedChange(!checked) }
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

