package com.example

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.os.PowerManager
import com.example.data.MonitorRepository
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.web.WebViewCounterFetcher
import com.example.notifications.NotificationHelper
import com.example.service.FloatingCounterOverlayService
import com.example.service.MonitorQuickTileService
import com.example.service.RedMonitorService
import com.example.util.BackupImportMode
import com.example.util.BackupImportSelection
import com.example.util.BackupStorageHelper
import com.example.util.LocalBackupHelper
import com.example.util.QuietHoursHelper
import com.example.widget.CounterWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val database: AppDatabase by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        AppDatabase.build(appContext)
    }
    private val settingsDataStore: SettingsDataStore by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        SettingsDataStore(appContext)
    }
    val notificationHelper: NotificationHelper by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        NotificationHelper(appContext)
    }
    val counterFetcher: WebViewCounterFetcher by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        WebViewCounterFetcher(appContext)
    }

    val vipRunArchiveStore: com.example.vip.VipRunArchiveStore by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        com.example.vip.VipRunArchiveStore(appContext)
    }

    val vipVaultStore: com.example.vip.VipVaultStore by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        com.example.vip.VipVaultStore(appContext)
    }

    val vipSpecPrefsStore: com.example.vip.VipSpecPreferencesStore by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        com.example.vip.VipSpecPreferencesStore(appContext)
    }

    val reserveUsersStore: com.example.util.ReserveUsersStore by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        com.example.util.ReserveUsersStore(appContext)
    }

    val repository: MonitorRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        MonitorRepository(
            snapshotDao = database.monitorSnapshotDao(),
            settingsStore = settingsDataStore,
            counterFetcher = counterFetcher,
            notificationHelper = notificationHelper,
            vipRunArchiveStore = vipRunArchiveStore,
            vipVaultStore = vipVaultStore,
            vipSpecPrefsStore = vipSpecPrefsStore,
            reserveUsersStore = reserveUsersStore,
            onStateChanged = {
                CounterWidgetUpdater.enqueueRefresh(appContext)
                MonitorQuickTileService.requestRefresh(appContext)
                (appContext as? RedCounterApp)?.scheduleAutoBackup(immediate = false)
            },
        )
    }
}

/**
 * نقطة الدخول الرئيسية لتطبيق «عداد الأرقام» (RedCounterMonitor).
 *
 * قاعدة صيانة وتوثيق إلزامية:
 * عند إجراء أي تغيير في ملفات التطبيق (ميزة، تعديل واجهة، إصلاح خطأ، إعداد بناء، أو ملاحظة/تحذير صغير)،
 * يجب إثبات ذلك وتوثيقه مباشرة في ملف `README.md` (مع تحديث سجل التغييرات والتفاصيل المتأثرة).
 *
 * ولضمان تثبيت كل نسخة جديدة فوق النسخة القديمة بدون حذفها أو فقدان البيانات:
 * - حافظ على ثبات `applicationId = "com.aistudio.redcounter.vfnmrx"`.
 * - حافظ على ملف `debug.keystore.base64` وإعدادات `signingConfigs` في `app/build.gradle.kts` دون تعديل أو حذف.
 * - راجع البصمات الموثقة (SHA-1 / SHA-256) والشروط الكاملة داخل `README.md` و`AGENTS.md`.
 */
class RedCounterApp : Application() {
    companion object {
        private const val AUTO_BACKUP_INTERNAL_FILE_NAME = "auto_backup_snapshot.json"
        private const val AUTO_BACKUP_DEBOUNCE_MS = 10_000L
        private val _isAppInForegroundFlow = MutableStateFlow(false)
        val isAppInForegroundFlow: StateFlow<Boolean> = _isAppInForegroundFlow.asStateFlow()
    }

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val autoBackupMutex = Mutex()
    private var autoBackupJob: Job? = null
    private var hasCompletedInitialRestoreCheck = false
    private val _initialAutoRestoreCompleted = MutableStateFlow(false)
    val initialAutoRestoreCompleted: StateFlow<Boolean> = _initialAutoRestoreCompleted.asStateFlow()
    private var startedActivityCount = 0

    fun scheduleAutoBackup(immediate: Boolean = false) {
        if (!::container.isInitialized || !hasCompletedInitialRestoreCheck) return
        autoBackupJob?.cancel()
        autoBackupJob = appScope.launch {
            if (!immediate) {
                delay(AUTO_BACKUP_DEBOUNCE_MS)
            }
            persistAutoBackupSnapshotLocked()
        }
    }

    private suspend fun persistAutoBackupSnapshotLocked() {
        autoBackupMutex.withLock {
            runCatching {
                if (!container.repository.hasExistingUserData()) return@withLock
                val json = container.repository.exportLocalBackupJson()
                if (json.isBlank()) return@withLock
                val internalFile = File(filesDir, AUTO_BACKUP_INTERNAL_FILE_NAME)
                val tmpFile = File(filesDir, "$AUTO_BACKUP_INTERNAL_FILE_NAME.tmp")
                tmpFile.writeText(json, Charsets.UTF_8)
                if (!tmpFile.renameTo(internalFile)) {
                    internalFile.writeText(json, Charsets.UTF_8)
                    tmpFile.delete()
                }
                BackupStorageHelper.saveRollingAutoBackup(this@RedCounterApp, json)
            }
        }
    }

    private suspend fun attemptAutoRestoreOnLaunch() {
        runCatching {
            val hasData = container.repository.hasExistingUserData()
            val internalFile = File(filesDir, AUTO_BACKUP_INTERNAL_FILE_NAME)
            val internalJson = internalFile
                .takeIf { it.isFile && it.canRead() && it.length() > 0L }
                ?.readText(Charsets.UTF_8)

            if (!hasData) {
                val folderFiles = BackupStorageHelper.loadAllBackupFilesFromFolder(this@RedCounterApp)
                val parsedPayloads = ArrayList<com.example.util.LocalBackupPayload>()
                folderFiles.forEach { (_, jsonText) ->
                    LocalBackupHelper.parse(jsonText)?.let { parsedPayloads += it }
                }
                if (!internalJson.isNullOrBlank()) {
                    val internalPayload = LocalBackupHelper.parse(internalJson)
                    if (internalPayload != null && parsedPayloads.none {
                            it.exportedAtMs > 0L && it.exportedAtMs == internalPayload.exportedAtMs
                        }
                    ) {
                        parsedPayloads += internalPayload
                    }
                }
                if (parsedPayloads.isNotEmpty()) {
                    container.repository.importMultipleBackupPayloads(
                        payloads = parsedPayloads,
                        selection = BackupImportSelection(
                            mode = BackupImportMode.REPLACE,
                            includeSettings = true,
                            includeSnapshotsAndStats = true,
                            includeVipData = true,
                            includeReserveUsers = true,
                        ),
                    )
                }
                BackupStorageHelper.markVipAutoRestoreHandled(this@RedCounterApp)
            } else if (!BackupStorageHelper.hasHandledVipAutoRestore(this@RedCounterApp)) {
                val vipEmpty = container.vipVaultStore.getAllOnce().isEmpty() &&
                    container.vipRunArchiveStore.getAllOnce().isEmpty()
                if (vipEmpty && !internalJson.isNullOrBlank()) {
                    val payload = LocalBackupHelper.parse(internalJson)
                    val hasVipInSnapshot = payload != null && (
                        !payload.vipVaultEntries.isNullOrEmpty() ||
                            !payload.vipArchivedRuns.isNullOrEmpty()
                        )
                    if (payload != null && hasVipInSnapshot) {
                        container.repository.importLocalBackupPayload(
                            payload = payload,
                            selection = BackupImportSelection(
                                mode = BackupImportMode.REPLACE,
                                includeSettings = false,
                                includeSnapshotsAndStats = false,
                                includeVipData = true,
                                includeReserveUsers = false,
                            ),
                        )
                    }
                }
                BackupStorageHelper.markVipAutoRestoreHandled(this@RedCounterApp)
            }
        }
        hasCompletedInitialRestoreCheck = true
        _initialAutoRestoreCompleted.value = true
    }

    fun runBackgroundWork(
        tag: String = "RedCounter::BackgroundWork",
        timeoutMs: Long = 220_000L,
        block: suspend () -> Unit,
    ): kotlinx.coroutines.Job {
        val wakeLock = runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, tag)?.apply {
                setReferenceCounted(false)
                acquire(timeoutMs + 3_000L)
            }
        }.getOrNull()
        return appScope.launch {
            try {
                withTimeoutOrNull(timeoutMs) {
                    block()
                }
            } finally {
                runCatching {
                    if (wakeLock?.isHeld == true) wakeLock.release()
                }
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (::container.isInitialized &&
            (level >= TRIM_MEMORY_BACKGROUND || level == TRIM_MEMORY_UI_HIDDEN)
        ) {
            container.counterFetcher.releaseIdleWebView()
        }
    }

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {
                startedActivityCount += 1
                if (startedActivityCount > 0) {
                    _isAppInForegroundFlow.value = true
                }
            }

            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {
                startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
                if (startedActivityCount == 0) {
                    _isAppInForegroundFlow.value = false
                    scheduleAutoBackup(immediate = true)
                }
            }

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
        container = AppContainer(this)

        appScope.launch {
            attemptAutoRestoreOnLaunch()
            val prefs = container.repository.preferencesFlow.first()
            container.notificationHelper.createChannels(prefs.alertToneUri)
            QuietHoursHelper.syncMorningAlarm(
                context = this@RedCounterApp,
                enabled = prefs.quietHoursEnabled && prefs.morningSummaryEnabled,
                targetMinutes = prefs.quietEndMinutes,
            )
            if (prefs.anyMonitoringEnabled) {
                val monitoredCounters = container.repository.getCountersSnapshot()
                    .filter { it.isMonitoringEnabled }
                val hasRedMonitored = monitoredCounters.any {
                    it.key == com.example.model.MonitorTarget.KEY_RED
                }
                val usePersistent = prefs.showPersistentNotification && hasRedMonitored
                val started = if (usePersistent) {
                    RedMonitorService.start(
                        this@RedCounterApp,
                        showPersistentNotification = true,
                    )
                } else {
                    container.notificationHelper.cancelServiceStatusNotification()
                    false
                }
                if (!started || !usePersistent) {
                    val minIntervalSec = monitoredCounters
                        .minOfOrNull { it.effectiveIntervalSeconds(prefs.intervalSeconds) }
                        ?: prefs.intervalSeconds
                    val delayMs = minIntervalSec.coerceAtLeast(1) * 1000L
                    RedMonitorService.scheduleWatchdog(this@RedCounterApp, delayMs)
                }
            }
            if (prefs.floatingOverlayEnabled) {
                FloatingCounterOverlayService.startIfPermitted(this@RedCounterApp)
            }
            CounterWidgetUpdater.refreshAll(this@RedCounterApp)
            MonitorQuickTileService.requestRefresh(this@RedCounterApp)
        }
    }
}
