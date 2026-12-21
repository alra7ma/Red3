package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.RedCounterApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class ServiceWatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        val app = context.applicationContext as? RedCounterApp
        if (app == null) {
            pendingResult.finish()
            return
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(8_500L) {
                    val prefs = app.container.repository.preferencesFlow.first()
                    if (prefs.anyMonitoringEnabled) {
                        val monitoredCounters = app.container.repository.getCountersSnapshot()
                            .filter { it.isMonitoringEnabled }
                        val minIntervalSec = monitoredCounters
                            .minOfOrNull { it.effectiveIntervalSeconds(prefs.intervalSeconds) }
                            ?: prefs.intervalSeconds
                        val delayMs = minIntervalSec.coerceAtLeast(1) * 1000L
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
                            RedMonitorService.scheduleWatchdog(app, delayMs)
                            val job = app.runBackgroundWork("RedCounter::WatchdogCheck") {
                                runCatching {
                                    app.container.repository.performCounterCheck(
                                        respectPerCounterIntervals = true,
                                    )
                                }
                            }
                            job.join()
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
