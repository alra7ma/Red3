package com.example

import android.app.Application
import android.content.Context
import android.os.PowerManager
import com.example.data.MonitorRepository
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.web.WebViewCounterFetcher
import com.example.notifications.NotificationHelper
import com.example.service.FloatingCounterOverlayService
import com.example.service.MonitorQuickTileService
import com.example.service.RedMonitorService
import com.example.util.QuietHoursHelper
import com.example.widget.CounterWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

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

    val repository: MonitorRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        MonitorRepository(
            snapshotDao = database.monitorSnapshotDao(),
            settingsStore = settingsDataStore,
            counterFetcher = counterFetcher,
            notificationHelper = notificationHelper,
            customCounterDao = database.customCounterDao(),
            vipRunArchiveStore = vipRunArchiveStore,
            vipVaultStore = vipVaultStore,
            vipSpecPrefsStore = vipSpecPrefsStore,
            onStateChanged = {
                CounterWidgetUpdater.enqueueRefresh(appContext)
                MonitorQuickTileService.requestRefresh(appContext)
            },
        )
    }
}

class RedCounterApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun runBackgroundWork(
        tag: String = "RedCounter::BackgroundWork",
        timeoutMs: Long = 110_000L,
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
        container = AppContainer(this)

        appScope.launch {
            container.repository.ensureLegacyCustomMigrated()
            val prefs = container.repository.preferencesFlow.first()
            container.notificationHelper.createChannels(prefs.alertToneUri)
            QuietHoursHelper.syncMorningAlarm(
                context = this@RedCounterApp,
                enabled = prefs.quietHoursEnabled && prefs.morningSummaryEnabled,
                targetMinutes = prefs.quietEndMinutes,
            )
            if (prefs.isMonitoringEnabled) {
                val started = if (prefs.showPersistentNotification) {
                    RedMonitorService.start(
                        this@RedCounterApp,
                        showPersistentNotification = true,
                    )
                } else {
                    false
                }
                if (!started || !prefs.showPersistentNotification) {
                    val delayMs = prefs.intervalSeconds.coerceAtLeast(1) * 1000L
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
