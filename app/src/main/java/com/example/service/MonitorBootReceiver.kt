package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.RedCounterApp
import com.example.util.QuietHoursHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class MonitorBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (
            action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == "android.intent.action.QUICKBOOT_POWERON"
        ) {
            val pendingResult = goAsync()
            val app = context.applicationContext as? RedCounterApp
            if (app == null) {
                pendingResult.finish()
                return
            }
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    withTimeoutOrNull(7_000L) {
                        val prefs = app.container.repository.preferencesFlow.first()
                        QuietHoursHelper.syncMorningAlarm(
                            context = app,
                            enabled = prefs.quietHoursEnabled && prefs.morningSummaryEnabled,
                            targetMinutes = prefs.quietEndMinutes,
                        )
                        if (prefs.anyMonitoringEnabled) {
                            val monitoredCounters = app.container.repository.getCountersSnapshot()
                                .filter { it.isMonitoringEnabled }
                            val hasRedMonitored = monitoredCounters.any {
                                it.key == com.example.model.MonitorTarget.KEY_RED
                            }
                            val started = if (prefs.showPersistentNotification && hasRedMonitored) {
                                RedMonitorService.start(app, showPersistentNotification = true)
                            } else {
                                app.container.notificationHelper.cancelServiceStatusNotification()
                                false
                            }
                            if (!started) {
                                val minIntervalSec = monitoredCounters
                                    .minOfOrNull { it.effectiveIntervalSeconds(prefs.intervalSeconds) }
                                    ?: prefs.intervalSeconds
                                RedMonitorService.scheduleWatchdog(
                                    app,
                                    minIntervalSec.coerceAtLeast(1) * 1000L,
                                )
                            }
                        }
                    }
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
