package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.RedCounterApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_SNOOZE_15M = "com.example.action.SNOOZE_ALERTS_15M"
        const val EXTRA_NOTIF_ID = "extra_notif_id"
        private const val SNOOZE_MINUTES = 15
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == ACTION_SNOOZE_15M) {
            val notifId = intent.getIntExtra(EXTRA_NOTIF_ID, -1)
            if (notifId != -1) {
                runCatching { NotificationManagerCompat.from(context).cancel(notifId) }
            }
            val pendingResult = goAsync()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    val app = context.applicationContext as? RedCounterApp
                    app?.container?.repository?.snoozeAlertsForMinutes(SNOOZE_MINUTES)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
