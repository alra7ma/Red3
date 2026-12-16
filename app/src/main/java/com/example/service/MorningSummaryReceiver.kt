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

class MorningSummaryReceiver : BroadcastReceiver() {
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
                    val repo = app.container.repository
                    val prefs = repo.preferencesFlow.first()
                    if (prefs.quietHoursEnabled && prefs.morningSummaryEnabled) {
                        repo.dispatchMorningSummaryIfDue(force = true)
                        QuietHoursHelper.syncMorningAlarm(
                            context = app,
                            enabled = true,
                            targetMinutes = prefs.quietEndMinutes,
                        )
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
