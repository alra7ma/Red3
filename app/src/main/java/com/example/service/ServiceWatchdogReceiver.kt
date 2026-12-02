package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.RedCounterApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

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
                val prefs = app.container.repository.preferencesFlow.first()
                if (prefs.isMonitoringEnabled) {
                    val delayMs = prefs.intervalSeconds.coerceAtLeast(15) * 1000L
                    if (prefs.showPersistentNotification) {
                        val started = runCatching {
                            RedMonitorService.start(app, showPersistentNotification = true)
                            true
                        }.getOrDefault(false)

                        if (!started) {
                            runCatching { app.container.repository.performCounterCheck() }
                            RedMonitorService.scheduleWatchdog(app, delayMs)
                        }
                    } else {
                        app.container.notificationHelper.cancelServiceStatusNotification()
                        runCatching { app.container.repository.performCounterCheck() }
                        RedMonitorService.scheduleWatchdog(app, delayMs)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
