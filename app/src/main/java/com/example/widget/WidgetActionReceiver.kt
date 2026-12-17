package com.example.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.RedCounterApp
import com.example.model.MonitorPreset
import com.example.service.RedMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class WidgetActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_CHECK_NOW = "com.example.widget.ACTION_CHECK_NOW"
        const val ACTION_TOGGLE_MONITORING = "com.example.widget.ACTION_TOGGLE_MONITORING"
        const val ACTION_CYCLE_PRESET = "com.example.widget.ACTION_CYCLE_PRESET"
        const val ACTION_SELECT_PRESET = "com.example.widget.ACTION_SELECT_PRESET"
        const val ACTION_SELECT_COUNTER_KEY = "com.example.widget.ACTION_SELECT_COUNTER_KEY"
        const val EXTRA_PRESET = "extra_preset"
        const val EXTRA_COUNTER_KEY = "extra_counter_key"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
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
                    when (action) {
                        ACTION_CHECK_NOW -> {
                            CounterWidgetUpdater.refreshAll(app, isCheckingOverride = true)
                            val prefs = repo.preferencesFlow.first()
                            val activeKey = prefs.activeCounterKey
                            val triggeredViaService = if (repo.runtimeState.value.isServiceRunning) {
                                RedMonitorService.triggerImmediateCheck(
                                    app,
                                    showPersistentNotification = prefs.showPersistentNotification,
                                    counterKey = activeKey,
                                )
                            } else {
                                false
                            }
                            if (!triggeredViaService) {
                                val job = app.runBackgroundWork("RedCounter::WidgetCheck") {
                                    runCatching { repo.performCounterCheck(targetCounterKey = activeKey) }
                                    val postPrefs = repo.preferencesFlow.first()
                                    if (postPrefs.anyMonitoringEnabled) {
                                        if (postPrefs.showPersistentNotification) {
                                            val monitored = repo.getCountersSnapshot().filter { it.isMonitoringEnabled }
                                            app.container.notificationHelper.updatePerCounterStatusNotifications(
                                                counters = monitored,
                                                globalIntervalSeconds = postPrefs.intervalSeconds,
                                                isPausedNoInternet = false,
                                            )
                                        } else {
                                            app.container.notificationHelper.cancelServiceStatusNotification()
                                        }
                                    }
                                    CounterWidgetUpdater.refreshAll(app, isCheckingOverride = false)
                                }
                                job.join()
                            }
                        }

                        ACTION_TOGGLE_MONITORING -> {
                            val prefs = repo.preferencesFlow.first()
                            val counters = repo.getCountersSnapshot()
                            val activeKey = prefs.activeCounterKey
                            val activeProfile = counters.firstOrNull { it.key == activeKey }
                            val currentlyActive = activeProfile?.isMonitoringEnabled ?: prefs.isMonitoringEnabled
                            if (currentlyActive) {
                                repo.setCounterMonitoringEnabled(activeKey, false)
                                val remaining = repo.getCountersSnapshot().filter { it.isMonitoringEnabled }
                                if (remaining.isEmpty()) {
                                    RedMonitorService.cancelWatchdog(app)
                                    RedMonitorService.stop(app)
                                    app.container.notificationHelper.cancelServiceStatusNotification()
                                } else {
                                    RedMonitorService.stopCounter(
                                        app,
                                        activeKey,
                                        prefs.showPersistentNotification,
                                    )
                                    app.container.notificationHelper.cancelCounterStatusNotification(activeKey)
                                }
                            } else {
                                repo.setCounterMonitoringEnabled(activeKey, true)
                                val started = RedMonitorService.start(
                                    app,
                                    prefs.showPersistentNotification,
                                    counterKey = activeKey,
                                )
                                if (!started || !prefs.showPersistentNotification) {
                                    val intervalSec = activeProfile?.effectiveIntervalSeconds(prefs.intervalSeconds)
                                        ?: prefs.intervalSeconds
                                    val delayMs = intervalSec.coerceAtLeast(1) * 1000L
                                    RedMonitorService.scheduleWatchdog(app, delayMs)
                                }
                            }
                            CounterWidgetUpdater.refreshAll(app)
                        }

                        ACTION_CYCLE_PRESET -> {
                            val counters = repo.getCountersSnapshot()
                            val currentKey = repo.preferencesFlow.first().activeCounterKey
                            if (counters.isNotEmpty()) {
                                val idx = counters.indexOfFirst { it.key == currentKey }
                                val next = counters[(idx + 1) % counters.size]
                                repo.selectCounter(next.key)
                            }
                            CounterWidgetUpdater.refreshAll(app)
                        }

                        ACTION_SELECT_PRESET -> {
                            val presetName = intent.getStringExtra(EXTRA_PRESET)
                            val preset = presetName?.let {
                                runCatching { MonitorPreset.valueOf(it) }.getOrNull()
                            }
                            if (preset != null) {
                                if (preset == MonitorPreset.CUSTOM) {
                                    val counters = repo.getCountersSnapshot()
                                    val customs = counters.filter { it.preset == MonitorPreset.CUSTOM }
                                    val currentKey = repo.preferencesFlow.first().activeCounterKey
                                    if (customs.isNotEmpty()) {
                                        val curCustomIdx = customs.indexOfFirst { it.key == currentKey }
                                        val nextCustom = if (curCustomIdx >= 0) {
                                            customs[(curCustomIdx + 1) % customs.size]
                                        } else {
                                            customs.first()
                                        }
                                        repo.selectCounter(nextCustom.key)
                                    } else {
                                        repo.setMonitorPreset(MonitorPreset.CUSTOM)
                                    }
                                } else {
                                    repo.setMonitorPreset(preset)
                                }
                                CounterWidgetUpdater.refreshAll(app)
                            }
                        }

                        ACTION_SELECT_COUNTER_KEY -> {
                            val targetKey = intent.getStringExtra(EXTRA_COUNTER_KEY)
                            if (!targetKey.isNullOrBlank()) {
                                repo.selectCounter(targetKey)
                                CounterWidgetUpdater.refreshAll(app)
                            }
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
