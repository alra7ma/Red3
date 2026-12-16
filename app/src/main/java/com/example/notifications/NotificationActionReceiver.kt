package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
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
        const val ACTION_SNOOZE_15M = "com.example.action.SNOOZE_ALERTS_15M"
        const val ACTION_CHECK_NOW = "com.example.action.NOTIF_CHECK_NOW"
        const val ACTION_STOP_MONITOR = "com.example.action.NOTIF_STOP_MONITOR"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
        private const val SNOOZE_MINUTES = 15
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val app = context.applicationContext as? RedCounterApp ?: return
        when (action) {
            ACTION_SNOOZE_15M -> {
                val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, -1)
                if (notifId != -1) {
                    runCatching { NotificationManagerCompat.from(context).cancel(notifId) }
                }
                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        withTimeoutOrNull(7_000L) {
                            app.container.repository.snoozeAlertsForMinutes(SNOOZE_MINUTES)
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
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
                                )
                            } else {
                                false
                            }
                            if (!triggered) {
                                val job = app.runBackgroundWork("RedCounter::NotifCheck") {
                                    runCatching { repo.performCounterCheck() }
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
                            app.container.repository.setMonitoringEnabled(false)
                            RedMonitorService.cancelWatchdog(app)
                            RedMonitorService.stop(app)
                            app.container.notificationHelper.cancelServiceStatusNotification()
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }
}
