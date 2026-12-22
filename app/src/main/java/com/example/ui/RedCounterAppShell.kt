package com.example.ui

import android.Manifest
import android.net.Uri
import android.os.Build
import android.widget.Toast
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
import androidx.compose.material3.Button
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.example.util.BackupStorageHelper
import com.example.util.StartupPermissionFlow
import com.example.util.StartupPermissionStep
import com.example.util.SystemSettingsHelper
import com.example.util.copyPlainTextToClipboard
import com.example.vip.VipNumbersViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    pendingExportBackup: MutableStateFlow<Boolean>? = null,
    onClearPendingExportBackup: () -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val vipViewModel: VipNumbersViewModel = viewModel()
    var currentTab by rememberSaveable { mutableStateOf(AppTab.DASHBOARD) }
    var tabBeforeVip by rememberSaveable { mutableStateOf(AppTab.DASHBOARD) }
    var pendingOverlayEnableAfterGrant by remember { mutableStateOf(false) }
    var pendingReserveNumber by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingReserveNonce by rememberSaveable { mutableLongStateOf(0L) }
    var isReserveSessionActive by rememberSaveable { mutableStateOf(false) }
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

    fun handleReserveNumber(number: String, sourceUrl: String) {
        val cleanNumber = number.filter { it.isDigit() }
        if (cleanNumber.isBlank()) return
        context.copyPlainTextToClipboard(cleanNumber)
        val targetCounterKey = if (com.example.vip.isFlexVipSource(sourceUrl)) {
            MonitorTarget.KEY_FLEX
        } else {
            MonitorTarget.KEY_RED
        }
        if (state.prefs.activeCounterKey != targetCounterKey) {
            viewModel.selectCounter(targetCounterKey)
        }
        pendingReserveNumber = cleanNumber
        pendingReserveNonce += 1L
        isReserveSessionActive = true
        currentTab = AppTab.LIVE_PAGE
        Toast.makeText(
            context,
            "تم نسخ $cleanNumber وفتح الصفحة الحية للحجز",
            Toast.LENGTH_SHORT,
        ).show()
    }

    if (pendingVipLaunch != null) {
        val incomingVip by pendingVipLaunch.collectAsStateWithLifecycle()
        LaunchedEffect(incomingVip) {
            incomingVip?.let { req ->
                val targetKey = if (req.url == MonitorTarget.FLEX_URL) {
                    MonitorTarget.KEY_FLEX
                } else {
                    MonitorTarget.KEY_RED
                }
                if (state.prefs.activeCounterKey != targetKey) {
                    viewModel.selectCounter(targetKey)
                }
                vipTabLaunch = req
                if (currentTab != AppTab.VIP) {
                    tabBeforeVip = currentTab
                }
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
    var isBackgroundDataRestricted by remember {
        mutableStateOf(SystemSettingsHelper.isBackgroundDataRestricted(context))
    }
    var isBackgroundRestricted by remember {
        mutableStateOf(SystemSettingsHelper.isBackgroundRestricted(context))
    }
    var hasOverlayPermission by remember {
        mutableStateOf(FloatingCounterOverlayService.canDrawOverlays(context))
    }
    var isUnusedAppRestrictionsDisabled by remember { mutableStateOf(true) }
    var isUnusedAppRestrictionsSupported by remember { mutableStateOf(false) }
    var unusedRestrictionsChecked by remember { mutableStateOf(false) }
    var showUnusedAppRestrictionsDialog by remember { mutableStateOf(false) }
    var promptedStartupSteps by rememberSaveable { mutableStateOf(setOf<String>()) }
    var waitingForSystemPromptReturn by rememberSaveable { mutableStateOf(false) }
    var waitingForNotificationPrompt by remember { mutableStateOf(false) }
    var autoPromptResumeTick by remember { mutableLongStateOf(0L) }

    fun refreshUnusedAppRestrictionsStatus() {
        SystemSettingsHelper.checkUnusedAppRestrictionsDisabled(context) { disabled, supported ->
            isUnusedAppRestrictionsDisabled = disabled
            isUnusedAppRestrictionsSupported = supported
            unusedRestrictionsChecked = true
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.checkOnAppOpen()
                Lifecycle.Event.ON_RESUME -> {
                    com.example.util.PermissionReturnWatcher.cancel()
                    isIgnoringBatteryOptimizations =
                        SystemSettingsHelper.isIgnoringBatteryOptimizations(context)
                    isBackgroundDataUnrestricted =
                        SystemSettingsHelper.isBackgroundDataUnrestricted(context)
                    isBackgroundDataRestricted =
                        SystemSettingsHelper.isBackgroundDataRestricted(context)
                    val wasBgRestricted = isBackgroundRestricted
                    val nowBgRestricted = SystemSettingsHelper.isBackgroundRestricted(context)
                    isBackgroundRestricted = nowBgRestricted
                    if (wasBgRestricted && !nowBgRestricted) {
                        currentTab = AppTab.DASHBOARD
                    }
                    val wasOverlayGranted = hasOverlayPermission
                    val nowOverlayGranted = FloatingCounterOverlayService.canDrawOverlays(context)
                    hasOverlayPermission = nowOverlayGranted
                    if (!wasOverlayGranted && nowOverlayGranted) {
                        viewModel.setFloatingOverlayEnabled(true)
                        currentTab = AppTab.DASHBOARD
                    }
                    hasNotificationPermission = SystemSettingsHelper.hasNotificationPermission(context)
                    val wasUnusedDisabled = isUnusedAppRestrictionsDisabled
                    SystemSettingsHelper.checkUnusedAppRestrictionsDisabled(context) { disabled, supported ->
                        isUnusedAppRestrictionsDisabled = disabled
                        isUnusedAppRestrictionsSupported = supported
                        unusedRestrictionsChecked = true
                        if (!wasUnusedDisabled && disabled) {
                            currentTab = AppTab.DASHBOARD
                        }
                    }
                    waitingForSystemPromptReturn = false
                    autoPromptResumeTick += 1L
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            com.example.util.PermissionReturnWatcher.cancel()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotificationPermission = granted
        waitingForNotificationPrompt = false
    }

    val alertTonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            val previousUriString = state.prefs.alertToneUri
            if (previousUriString.isNotBlank() && previousUriString != uri.toString()) {
                runCatching {
                    val prevUri = Uri.parse(previousUriString)
                    if (prevUri.scheme == "content") {
                        context.contentResolver.releasePersistableUriPermission(
                            prevUri,
                            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                    }
                }
            }
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val displayName = SystemSettingsHelper.readUriDisplayName(context, uri)
                ?: uri.lastPathSegment
                ?: "ملف صوتي مخصص"
            viewModel.setAlertTone(uri.toString(), displayName)
        }
    }

    var backupTreeUri by remember { mutableStateOf(BackupStorageHelper.readBackupTreeUri(context)) }
    var canWriteBackupDirectly by remember { mutableStateOf(false) }
    var checkedDirectBackupAccess by remember { mutableStateOf(false) }
    var freshInstallImportCheckCompleted by remember { mutableStateOf(false) }
    var pendingFolderPickerForImport by remember { mutableStateOf(false) }
    var isImportingAllBackups by remember { mutableStateOf(false) }
    var showBackupFolderSetupDialog by remember { mutableStateOf(false) }
    var triggerExportOnBackupDialogConfirm by remember { mutableStateOf(false) }
    var triggerImportAllOnBackupDialogConfirm by remember { mutableStateOf(false) }
    val appInstance = context.applicationContext as? com.example.RedCounterApp
    val initialAutoRestoreCompleted by (appInstance?.initialAutoRestoreCompleted
        ?: remember { MutableStateFlow(true) }).collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        val writable = withContext(Dispatchers.IO) {
            BackupStorageHelper.canWriteDirectlyToInternalRoot()
        }
        canWriteBackupDirectly = writable
        checkedDirectBackupAccess = true
    }
    LaunchedEffect(initialAutoRestoreCompleted, checkedDirectBackupAccess, backupTreeUri, canWriteBackupDirectly) {
        if (!initialAutoRestoreCompleted || !checkedDirectBackupAccess) return@LaunchedEffect
        if (backupTreeUri != null || canWriteBackupDirectly || BackupStorageHelper.hasPromptedFreshInstallImport(context)) {
            freshInstallImportCheckCompleted = true
            return@LaunchedEffect
        }
        val hasData = viewModel.hasExistingUserData()
        if (!hasData) {
            BackupStorageHelper.markFreshInstallImportPrompted(context)
            triggerExportOnBackupDialogConfirm = false
            triggerImportAllOnBackupDialogConfirm = true
            showBackupFolderSetupDialog = true
        }
        freshInstallImportCheckCompleted = true
    }
    var backupFolderStatusText by remember {
        val lastMeta = BackupStorageHelper.readLastBackupMeta(context)
        mutableStateOf(
            when {
                lastMeta != null -> "آخر نسخة: ${lastMeta.first}"
                backupTreeUri != null -> "المجلد التلقائي جاهز للحفظ المباشر"
                else -> "يُحفظ تلقائياً داخل «${BackupStorageHelper.BACKUP_FOLDER_NAME}» بعد ربطه مرة واحدة"
            },
        )
    }
    var pendingExportAfterFolderPick by remember { mutableStateOf(false) }
    var pendingImportAllAfterFolderPick by remember { mutableStateOf(false) }

    lateinit var pickBackupFolderLauncher: androidx.activity.result.ActivityResultLauncher<Uri?>

    fun saveBackupToTree(treeUri: Uri) {
        coroutineScope.launch {
            backupFolderStatusText = "جاري حفظ النسخة الاحتياطية…"
            val json = viewModel.exportLocalBackupJson()
            val fileName = BackupStorageHelper.buildBackupFileName()
            val result = withContext(Dispatchers.IO) {
                BackupStorageHelper.saveJsonBackupToTree(
                    context = context,
                    treeUri = treeUri,
                    fileName = fileName,
                    jsonContent = json,
                )
            }
            if (result.success) {
                backupTreeUri = treeUri
                backupFolderStatusText = "تم الحفظ: ${result.fileName}"
            } else {
                BackupStorageHelper.clearBackupTreeUri(context)
                backupTreeUri = null
                backupFolderStatusText = result.errorMessage ?: "أعد اختيار مجلد «${BackupStorageHelper.BACKUP_FOLDER_NAME}»"
                pendingExportAfterFolderPick = true
                pickBackupFolderLauncher.launch(BackupStorageHelper.buildInitialBackupFolderUri())
            }
        }
    }

    fun prepareFolderBackupsPreview(
        files: List<Pair<String, String>>,
        replaceExisting: Boolean = false,
    ) {
        isImportingAllBackups = true
        backupFolderStatusText = "جاري استيراد ${files.size} نسخ احتياطية…"
        viewModel.mergeMultipleBackupImportsDirectly(
            files = files,
            replaceExisting = replaceExisting,
        ) { importedCount, invalidCount, uniqueSnapshotsCount ->
            if (importedCount == 0) {
                backupFolderStatusText = "لا توجد ملفات نسخ احتياطية صالحة في المجلد"
                Toast.makeText(
                    context,
                    "لا توجد ملفات نسخ احتياطية صالحة في المجلد",
                    Toast.LENGTH_SHORT,
                ).show()
            } else {
                val skippedSuffix = if (invalidCount > 0) " (تم تجاهل $invalidCount غير صالحة)" else ""
                val msg = "تم استيراد $importedCount نسخ ($uniqueSnapshotsCount قراءة)$skippedSuffix"
                backupFolderStatusText = msg
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
            isImportingAllBackups = false
        }
    }

    fun importAllBackupsFromTree(treeUri: Uri) {
        isImportingAllBackups = true
        coroutineScope.launch {
            backupFolderStatusText = "جاري قراءة جميع النسخ من المجلد…"
            val hasData = viewModel.hasExistingUserData()
            val files = withContext(Dispatchers.IO) {
                BackupStorageHelper.readAllBackupJsonFilesFromTree(context, treeUri)
            }
            if (files.isEmpty()) {
                backupFolderStatusText = "لا توجد ملفات نسخ احتياطية في المجلد"
                Toast.makeText(
                    context,
                    "لا توجد نسخ احتياطية في المجلد حالياً",
                    Toast.LENGTH_SHORT,
                ).show()
                isImportingAllBackups = false
            } else {
                prepareFolderBackupsPreview(files, replaceExisting = !hasData)
            }
        }
    }

    pickBackupFolderLauncher = rememberLauncherForActivityResult(
        contract = BackupStorageHelper.OpenBackupFolderContract(),
    ) { uri ->
        pendingFolderPickerForImport = false
        if (uri == null) {
            pendingExportAfterFolderPick = false
            pendingImportAllAfterFolderPick = false
            isImportingAllBackups = false
            return@rememberLauncherForActivityResult
        }
        BackupStorageHelper.saveBackupTreeUri(context, uri)
        backupTreeUri = uri
        if (pendingExportAfterFolderPick) {
            pendingExportAfterFolderPick = false
            pendingImportAllAfterFolderPick = false
            saveBackupToTree(uri)
        } else if (pendingImportAllAfterFolderPick) {
            pendingImportAllAfterFolderPick = false
            importAllBackupsFromTree(uri)
        } else {
            isImportingAllBackups = true
            coroutineScope.launch {
                val hasData = viewModel.hasExistingUserData()
                if (!hasData) {
                    val allFiles = withContext(Dispatchers.IO) {
                        BackupStorageHelper.readAllBackupJsonFilesFromTree(context, uri)
                    }
                    if (allFiles.isNotEmpty()) {
                        prepareFolderBackupsPreview(allFiles, replaceExisting = true)
                        return@launch
                    }
                } else {
                    (context.applicationContext as? com.example.RedCounterApp)
                        ?.scheduleAutoBackup(immediate = true)
                }
                backupFolderStatusText = "المجلد مرتبط وجاهز للحفظ المباشر"
                isImportingAllBackups = false
            }
        }
    }

    fun triggerExportBackup() {
        val currentUri = BackupStorageHelper.readBackupTreeUri(context)
        if (currentUri != null) {
            saveBackupToTree(currentUri)
            return
        }
        coroutineScope.launch {
            backupFolderStatusText = "جاري حفظ النسخة الاحتياطية…"
            val json = viewModel.exportLocalBackupJson()
            val fileName = BackupStorageHelper.buildBackupFileName()
            val directResult = withContext(Dispatchers.IO) {
                BackupStorageHelper.trySaveDirectlyToInternalRoot(
                    context = context,
                    fileName = fileName,
                    jsonContent = json,
                )
            }
            if (directResult != null && directResult.success) {
                backupFolderStatusText = "تم الحفظ تلقائياً: ${directResult.fileName}"
            } else {
                backupFolderStatusText = "يلزم ربط مجلد «${BackupStorageHelper.BACKUP_FOLDER_NAME}» مرة واحدة"
                triggerExportOnBackupDialogConfirm = true
                triggerImportAllOnBackupDialogConfirm = false
                showBackupFolderSetupDialog = true
            }
        }
    }

    fun triggerImportAllBackupsFromFolder() {
        isImportingAllBackups = true
        coroutineScope.launch {
            backupFolderStatusText = "جاري البحث عن النسخ الاحتياطية في المجلد…"
            val hasData = viewModel.hasExistingUserData()
            val files = withContext(Dispatchers.IO) {
                BackupStorageHelper.loadAllBackupFilesFromFolder(context)
            }
            if (files.isNotEmpty()) {
                prepareFolderBackupsPreview(files, replaceExisting = !hasData)
            } else if (BackupStorageHelper.readBackupTreeUri(context) != null || canWriteBackupDirectly) {
                backupFolderStatusText = "لا توجد ملفات نسخ احتياطية في المجلد"
                Toast.makeText(
                    context,
                    "لا توجد نسخ احتياطية في المجلد حالياً",
                    Toast.LENGTH_SHORT,
                ).show()
                isImportingAllBackups = false
            } else {
                backupFolderStatusText = "يلزم ربط مجلد «${BackupStorageHelper.BACKUP_FOLDER_NAME}» مرة واحدة"
                triggerExportOnBackupDialogConfirm = false
                triggerImportAllOnBackupDialogConfirm = true
                showBackupFolderSetupDialog = true
                isImportingAllBackups = false
            }
        }
    }

    if (pendingExportBackup != null) {
        val shouldExportBackup by pendingExportBackup.collectAsStateWithLifecycle()
        LaunchedEffect(shouldExportBackup) {
            if (shouldExportBackup) {
                onClearPendingExportBackup()
                triggerExportBackup()
            }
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
                }
            } else {
                val loaded = withContext(Dispatchers.IO) {
                    SystemSettingsHelper.loadBackupFilesFromUris(context, uris)
                }
                if (loaded.isNotEmpty()) {
                    viewModel.prepareMultipleBackupImports(loaded)
                }
            }
        }
    }

    val importBackupContract = remember(context) {
        BackupStorageHelper.OpenBackupFilesContract {
            BackupStorageHelper.buildImportInitialUri(context)
        }
    }
    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = importBackupContract,
    ) { uris -> handleBackupUris(uris, preferSinglePreview = true) }

    fun requestOverlayPermission(): Boolean {
        pendingOverlayEnableAfterGrant = true
        val launched = SystemSettingsHelper.launchOverlayPermissionSettings(context) { intent ->
            if (context !is android.app.Activity) {
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
        if (launched) {
            com.example.util.PermissionReturnWatcher.watchOverlayPermission(context) {
                if (pendingOverlayEnableAfterGrant) {
                    viewModel.setFloatingOverlayEnabled(true)
                    pendingOverlayEnableAfterGrant = false
                }
                hasOverlayPermission = true
                currentTab = AppTab.DASHBOARD
            }
        } else {
            pendingOverlayEnableAfterGrant = false
        }
        return launched
    }

    LaunchedEffect(Unit) {
        refreshUnusedAppRestrictionsStatus()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            waitingForNotificationPrompt = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(
        initialAutoRestoreCompleted,
        checkedDirectBackupAccess,
        freshInstallImportCheckCompleted,
        showBackupFolderSetupDialog,
        pendingFolderPickerForImport,
        pendingImportAllAfterFolderPick,
        isImportingAllBackups,
        state.prefs.hasCompletedOnboarding,
        state.pendingBackupPreview,
        state.pendingBatchBackupPreview,
        unusedRestrictionsChecked,
        waitingForNotificationPrompt,
        waitingForSystemPromptReturn,
        showUnusedAppRestrictionsDialog,
        isIgnoringBatteryOptimizations,
        hasOverlayPermission,
        isUnusedAppRestrictionsSupported,
        isUnusedAppRestrictionsDisabled,
        autoPromptResumeTick,
        promptedStartupSteps,
    ) {
        if (!initialAutoRestoreCompleted ||
            !checkedDirectBackupAccess ||
            !freshInstallImportCheckCompleted ||
            showBackupFolderSetupDialog ||
            pendingFolderPickerForImport ||
            pendingImportAllAfterFolderPick ||
            isImportingAllBackups ||
            !state.prefs.hasCompletedOnboarding ||
            state.pendingBackupPreview != null ||
            state.pendingBatchBackupPreview != null ||
            !unusedRestrictionsChecked ||
            waitingForNotificationPrompt ||
            waitingForSystemPromptReturn ||
            showUnusedAppRestrictionsDialog
        ) {
            return@LaunchedEffect
        }
        val alreadyPrompted = promptedStartupSteps.mapNotNull { raw ->
            runCatching { StartupPermissionStep.valueOf(raw) }.getOrNull()
        }.toSet()
        val nextStep = StartupPermissionFlow.nextStep(
            isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
            hasOverlayPermission = hasOverlayPermission,
            isUnusedAppRestrictionsSupported = isUnusedAppRestrictionsSupported,
            isUnusedAppRestrictionsDisabled = isUnusedAppRestrictionsDisabled,
            alreadyPrompted = alreadyPrompted,
        ) ?: return@LaunchedEffect

        kotlinx.coroutines.delay(450L)
        if (waitingForSystemPromptReturn || waitingForNotificationPrompt || showUnusedAppRestrictionsDialog) {
            return@LaunchedEffect
        }
        promptedStartupSteps = promptedStartupSteps + nextStep.name
        when (nextStep) {
            StartupPermissionStep.BATTERY -> {
                val launched = SystemSettingsHelper.requestBatteryOptimizationExemption(context)
                if (launched) waitingForSystemPromptReturn = true
            }
            StartupPermissionStep.OVERLAY -> {
                val launched = requestOverlayPermission()
                if (launched) waitingForSystemPromptReturn = true
            }
            StartupPermissionStep.UNUSED_RESTRICTIONS -> {
                showUnusedAppRestrictionsDialog = true
            }
        }
    }

    LaunchedEffect(state.prefs.anyMonitoringEnabled) {
        viewModel.ensureServiceRunningIfEnabled()
    }

    if (StartupPermissionFlow.shouldShowOnboardingDialog(
            initialAutoRestoreCompleted = initialAutoRestoreCompleted,
            checkedDirectBackupAccess = checkedDirectBackupAccess,
            freshInstallImportCheckCompleted = freshInstallImportCheckCompleted,
            showBackupFolderSetupDialog = showBackupFolderSetupDialog,
            pendingFolderPickerForImport = pendingFolderPickerForImport,
            pendingImportAllAfterFolderPick = pendingImportAllAfterFolderPick,
            isImportingAllBackups = isImportingAllBackups,
            hasPendingBackupPreview = state.pendingBackupPreview != null ||
                state.pendingBatchBackupPreview != null,
            hasCompletedOnboarding = state.prefs.hasCompletedOnboarding,
        )
    ) {
        OnboardingDialog(
            onFinish = viewModel::completeOnboarding,
            onImportBackupClick = {
                importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            },
        )
    }

    val isLiveFullscreenActive = currentTab == AppTab.LIVE_PAGE
    val isVipStandaloneActive = currentTab == AppTab.VIP
    val hideMainChrome = isLiveFullscreenActive || isVipStandaloneActive
    val selectTab: (AppTab) -> Unit = { tab ->
        if (tab == AppTab.VIP && currentTab != AppTab.VIP) {
            tabBeforeVip = currentTab
        }
        isReserveSessionActive = false
        currentTab = tab
    }
    val fullscreenChartController = remember { com.example.ui.components.FullscreenChartHostController() }

    BackHandler(enabled = currentTab != AppTab.DASHBOARD && !isVipStandaloneActive) {
        isReserveSessionActive = false
        currentTab = AppTab.DASHBOARD
    }

    CompositionLocalProvider(
        com.example.ui.components.LocalFullscreenChartHost provides fullscreenChartController,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = if (isVipStandaloneActive) WindowInsets(0.dp) else WindowInsets.safeDrawing,
            topBar = {
                if (!hideMainChrome) {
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
                if (!useRail && !hideMainChrome) {
                    NavigationBar(tonalElevation = 2.dp) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.titleRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.titleRes),
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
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
                if (useRail && !hideMainChrome) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.titleRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.titleRes),
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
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
                    val contentWidthModifier = if (hideMainChrome) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                    }
                    Crossfade(
                        targetState = currentTab,
                        animationSpec = tween(durationMillis = 140),
                        label = "tab_crossfade",
                        modifier = contentWidthModifier,
                    ) { tab ->
                        when (tab) {
                            AppTab.DASHBOARD -> DashboardScreen(
                                state = state,
                                hasNotificationPermission = hasNotificationPermission,
                                isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                                isBackgroundDataUnrestricted = !isBackgroundDataRestricted,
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
                                isBackgroundRestricted = isBackgroundRestricted,
                                onRequestBackgroundActivity = {
                                    SystemSettingsHelper.openAppDetailsSettings(context)
                                },
                                isUnusedAppRestrictionsDisabled = isUnusedAppRestrictionsDisabled,
                                isUnusedAppRestrictionsSupported = isUnusedAppRestrictionsSupported,
                                onRequestDisableUnusedAppRestrictions = {
                                    showUnusedAppRestrictionsDialog = true
                                },
                                hasOverlayPermission = hasOverlayPermission,
                                onRequestOverlayPermission = ::requestOverlayPermission,
                                isBackupFolderLinked = backupTreeUri != null || canWriteBackupDirectly,
                                onRequestBackupFolderAccess = {
                                    triggerExportOnBackupDialogConfirm = false
                                    showBackupFolderSetupDialog = true
                                },
                                onPickAlertTone = {
                                    runCatching {
                                        alertTonePickerLauncher.launch(arrayOf("audio/*"))
                                    }
                                },
                                onStartMonitoring = { viewModel.startMonitoring() },
                                onStopMonitoring = { viewModel.stopMonitoring() },
                                onCheckNow = viewModel::checkNow,
                                onSelectCounter = viewModel::selectCounter,
                                onDeleteUnchangedSnapshots = viewModel::deleteUnchangedSnapshots,
                                onDeleteErrorSnapshots = viewModel::deleteErrorSnapshots,
                                onDeleteSmallIncreases = viewModel::deleteSmallIncreases,
                                onDeleteAllCleanupSnapshots = viewModel::deleteAllCleanupSnapshots,
                            )

                            AppTab.LIVE_PAGE -> LiveWebViewScreen(
                                monitorPreset = state.prefs.monitorPreset,
                                targetUrl = state.prefs.effectiveTargetUrl,
                                counterSelector = state.prefs.effectiveCssSelector,
                                onLiveReadingDetected = viewModel::onLivePageReading,
                                pendingReserveNumber = pendingReserveNumber,
                                reserveRequestNonce = pendingReserveNonce,
                                onReserveHandled = { pendingReserveNumber = null },
                                isReserveFlowActive = isReserveSessionActive,
                                onExitReserveFlow = {
                                    isReserveSessionActive = false
                                    currentTab = AppTab.DASHBOARD
                                },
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
                                val preferredUrl = if (state.prefs.activeCounterKey == MonitorTarget.KEY_FLEX) {
                                    MonitorTarget.FLEX_URL
                                } else {
                                    MonitorTarget.RED_URL
                                }
                                val preferredTitle = if (preferredUrl == MonitorTarget.FLEX_URL) {
                                    "فودافون فليكس"
                                } else {
                                    "فودافون ريد"
                                }
                                val matchingLaunch = vipTabLaunch.takeIf { it.url == preferredUrl }
                                val preferredTarget = if (preferredUrl == MonitorTarget.FLEX_URL) {
                                    flexTargetCount ?: matchingLaunch?.targetCount
                                } else {
                                    redTargetCount ?: matchingLaunch?.targetCount
                                }
                                VipNumbersOverlay(
                                    initialUrl = preferredUrl,
                                    counterTitle = preferredTitle,
                                    autoStartOnOpen = vipTabLaunch.autoStartOnOpen,
                                    launchNonce = vipTabLaunch.launchNonce,
                                    expectedTargetCount = preferredTarget,
                                    redTargetCount = redTargetCount,
                                    flexTargetCount = flexTargetCount,
                                    isEmbeddedTab = false,
                                    onClose = { currentTab = tabBeforeVip },
                                    onReserveNumber = ::handleReserveNumber,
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
                                onDeleteAllCleanupSnapshots = viewModel::deleteAllCleanupSnapshots,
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
                                onExportLocalBackup = ::triggerExportBackup,
                                onImportLocalBackup = {
                                    importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                onImportAllBackupsInFolder = ::triggerImportAllBackupsFromFolder,
                                backupFolderPath = remember(backupTreeUri) {
                                    BackupStorageHelper.formatTreeDisplayPath(context, backupTreeUri)
                                },
                                backupFolderStatusText = backupFolderStatusText,
                                isBackupFolderLinked = backupTreeUri != null || canWriteBackupDirectly,
                                onChangeBackupFolder = {
                                    triggerExportOnBackupDialogConfirm = false
                                    triggerImportAllOnBackupDialogConfirm = true
                                    showBackupFolderSetupDialog = true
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

        if (showBackupFolderSetupDialog) {
            AlertDialog(
                onDismissRequest = { showBackupFolderSetupDialog = false },
                title = {
                    Text(
                        text = "مجلد النسخ الاحتياطي التلقائي",
                        fontWeight = FontWeight.Bold,
                    )
                },
                text = {
                    Text(
                        text = if (triggerImportAllOnBackupDialogConfirm) {
                            "لاستيراد جميع النسخ الاحتياطية تلقائياً من مجلد «${BackupStorageHelper.BACKUP_FOLDER_NAME}» بعد التثبيت، اضغط «متابعة» ثم اختر مجلد «${BackupStorageHelper.BACKUP_FOLDER_NAME}» واضغط «استخدام هذا المجلد» مرة واحدة فقط."
                        } else {
                            "سيتم حفظ جميع النسخ تلقائياً داخل مجلد «${BackupStorageHelper.BACKUP_FOLDER_NAME}» في جذر الذاكرة الداخلية. " +
                                "بسبب قيود أندرويد للوصول إلى جذر الذاكرة، اضغط «متابعة» ثم أنشئ أو اختر مجلد «${BackupStorageHelper.BACKUP_FOLDER_NAME}» واضغط «استخدام هذا المجلد» مرة واحدة فقط."
                        },
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val isImportFlow = triggerImportAllOnBackupDialogConfirm
                            showBackupFolderSetupDialog = false
                            pendingExportAfterFolderPick = triggerExportOnBackupDialogConfirm
                            pendingImportAllAfterFolderPick = isImportFlow
                            pendingFolderPickerForImport = isImportFlow
                            triggerExportOnBackupDialogConfirm = false
                            triggerImportAllOnBackupDialogConfirm = false
                            pickBackupFolderLauncher.launch(BackupStorageHelper.buildInitialBackupFolderUri())
                        },
                    ) {
                        Text("متابعة")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showBackupFolderSetupDialog = false }) {
                        Text("إلغاء")
                    }
                },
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
                            val opened = SystemSettingsHelper.openUnusedAppRestrictionsSettings(context)
                            if (opened) {
                                waitingForSystemPromptReturn = true
                            }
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
