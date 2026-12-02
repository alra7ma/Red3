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
                    val prefs = app.container.repository.preferencesFlow.first()
                    QuietHoursHelper.syncMorningAlarm(
                        context = app,
                        enabled = prefs.quietHoursEnabled && prefs.morningSummaryEnabled,
                        targetMinutes = prefs.quietEndMinutes,
                    )
                    if (prefs.isMonitoringEnabled) {
                        if (prefs.showPersistentNotification) {
                            runCatching { RedMonitorService.start(context.applicationContext, true) }
                        } else {
                            RedMonitorService.scheduleWatchdog(
                                context.applicationContext,
                                prefs.intervalSeconds.coerceAtLeast(15) * 1000L,
                            )
                        }
                    }
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
