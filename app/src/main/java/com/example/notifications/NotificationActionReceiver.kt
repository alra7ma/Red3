package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.RedCounterApp
import com.example.service.RedMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class NotificationActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_CHECK_NOW = "com.example.action.NOTIF_CHECK_NOW"
        const val ACTION_STOP_MONITOR = "com.example.action.NOTIF_STOP_MONITOR"
        const val EXTRA_COUNTER_KEY = "extra_counter_key"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val app = context.applicationContext as? RedCounterApp ?: return
        val targetCounterKey = intent.getStringExtra(EXTRA_COUNTER_KEY)?.takeIf { it.isNotBlank() }
        when (action) {
            ACTION_CHECK_NOW -> {
                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        withTimeoutOrNull(8_500L) {
                            val repo = app.container.repository
                            val prefs = repo.preferencesFlow.first()
                            val triggered = if (repo.runtimeState.value.isServiceRunning) {
                                RedMonitorService.triggerImmediateCheck(
                                    app,
                                    showPersistentNotification = prefs.showPersistentNotification,
                                    counterKey = targetCounterKey,
                                )
                            } else {
                                false
                            }
                            if (!triggered) {
                                val job = app.runBackgroundWork("RedCounter::NotifCheck") {
                                    runCatching {
                                        repo.performCounterCheck(targetCounterKey = targetCounterKey)
                                    }
                                    val postPrefs = repo.preferencesFlow.first()
                                    val monitored = repo.getCountersSnapshot().filter { it.isMonitoringEnabled }
                                    if (postPrefs.showPersistentNotification && monitored.isNotEmpty()) {
                                        app.container.notificationHelper.updatePerCounterStatusNotifications(
                                            counters = monitored,
                                            globalIntervalSeconds = postPrefs.intervalSeconds,
                                            isPausedNoInternet = false,
                                        )
                                    }
                                }
                                job.join()
                            }
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
            ACTION_STOP_MONITOR -> {
                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        withTimeoutOrNull(7_000L) {
                            val repo = app.container.repository
                            if (targetCounterKey != null) {
                                repo.setCounterMonitoringEnabled(targetCounterKey, false)
                                val remaining = repo.getCountersSnapshot().filter { it.isMonitoringEnabled }
                                if (remaining.isEmpty()) {
                                    repo.setServiceRunning(false)
                                    RedMonitorService.cancelWatchdog(app)
                                    RedMonitorService.stop(app)
                                    app.container.notificationHelper.cancelServiceStatusNotification()
                                } else {
                                    val prefs = repo.preferencesFlow.first()
                                    if (repo.runtimeState.value.isServiceRunning) {
                                        RedMonitorService.stopCounter(
                                            context = app,
                                            counterKey = targetCounterKey,
                                            showPersistentNotification = prefs.showPersistentNotification,
                                        )
                                    } else {
                                        app.container.notificationHelper.cancelCounterStatusNotification(targetCounterKey)
                                    }
                                }
                            } else {
                                repo.setMonitoringEnabled(false)
                                val remaining = repo.getCountersSnapshot().filter { it.isMonitoringEnabled }
                                if (remaining.isEmpty()) {
                                    repo.setServiceRunning(false)
                                    RedMonitorService.cancelWatchdog(app)
                                    RedMonitorService.stop(app)
                                    app.container.notificationHelper.cancelServiceStatusNotification()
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
}
