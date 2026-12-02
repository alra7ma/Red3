package com.example

import android.app.Application
import android.content.Context
import com.example.data.MonitorRepository
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.web.WebViewCounterFetcher
import com.example.notifications.NotificationHelper
import com.example.service.FloatingCounterOverlayService
import com.example.service.MonitorQuickTileService
import com.example.service.RedMonitorService
import com.example.service.SniperAlarmController
import com.example.util.QuietHoursHelper
import com.example.widget.CounterWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    private val database: AppDatabase = AppDatabase.build(context)
    private val settingsDataStore = SettingsDataStore(context)
    val notificationHelper = NotificationHelper(context)
    val sniperAlarmController = SniperAlarmController(context)
    private val counterFetcher = WebViewCounterFetcher(context)

    val repository = MonitorRepository(
        snapshotDao = database.monitorSnapshotDao(),
        settingsStore = settingsDataStore,
        counterFetcher = counterFetcher,
        notificationHelper = notificationHelper,
        customCounterDao = database.customCounterDao(),
        sniperAlarmController = sniperAlarmController,
        onStateChanged = {
            CounterWidgetUpdater.enqueueRefresh(context)
            MonitorQuickTileService.requestRefresh(context)
        },
    )
}

class RedCounterApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notificationHelper.createChannels()
        container.sniperAlarmController.ensureChannel()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            container.repository.ensureLegacyCustomMigrated()
            val prefs = container.repository.preferencesFlow.first()
            container.notificationHelper.createChannels(prefs.alertToneUri)
            QuietHoursHelper.syncMorningAlarm(
                context = this@RedCounterApp,
                enabled = prefs.quietHoursEnabled && prefs.morningSummaryEnabled,
                targetMinutes = prefs.quietEndMinutes,
            )
            if (prefs.isMonitoringEnabled) {
                val started = runCatching {
                    RedMonitorService.start(this@RedCounterApp, prefs.showPersistentNotification)
                    true
                }.getOrDefault(false)
                if (!started || !prefs.showPersistentNotification) {
                    val delayMs = prefs.intervalSeconds.coerceAtLeast(15) * 1000L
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
