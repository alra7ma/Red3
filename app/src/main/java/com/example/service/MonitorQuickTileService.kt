package com.example.service

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.example.RedCounterApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@RequiresApi(Build.VERSION_CODES.N)
class MonitorQuickTileService : TileService() {

    companion object {
        fun requestRefresh(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                runCatching {
                    val appContext = context.applicationContext
                    requestListeningState(
                        appContext,
                        ComponentName(appContext, MonitorQuickTileService::class.java),
                    )
                }
            }
        }
    }

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        refreshTileState()
    }

    override fun onClick() {
        super.onClick()
        val app = application as? RedCounterApp ?: return
        val repo = app.container.repository
        tileScope.launch {
            val prefs = repo.preferencesFlow.first()
            val counters = repo.countersFlow.first()
            val targetKey = prefs.activeCounterKey
            val activeCounter = counters.firstOrNull { it.key == targetKey }
            val currentlyActive = activeCounter?.isMonitoringEnabled ?: prefs.isMonitoringEnabled
            if (currentlyActive) {
                repo.setCounterMonitoringEnabled(targetKey, false)
                val remaining = repo.getCountersSnapshot().filter { it.isMonitoringEnabled }
                if (remaining.isEmpty()) {
                    RedMonitorService.cancelWatchdog(applicationContext)
                    RedMonitorService.stop(applicationContext)
                    app.container.notificationHelper.cancelServiceStatusNotification()
                } else {
                    RedMonitorService.stopCounter(
                        applicationContext,
                        targetKey,
                        prefs.showPersistentNotification,
                    )
                    app.container.notificationHelper.cancelCounterStatusNotification(targetKey)
                }
            } else {
                repo.setCounterMonitoringEnabled(targetKey, true)
                val started = runCatching {
                    RedMonitorService.start(
                        applicationContext,
                        prefs.showPersistentNotification,
                        counterKey = targetKey,
                    )
                }.getOrDefault(false)
                if (!started) {
                    val intervalSec = activeCounter?.effectiveIntervalSeconds(prefs.intervalSeconds)
                        ?: prefs.intervalSeconds
                    RedMonitorService.scheduleWatchdog(
                        applicationContext,
                        intervalSec.coerceAtLeast(1) * 1000L,
                    )
                }
            }
            refreshTileState()
        }
    }

    private fun refreshTileState() {
        val tile = qsTile ?: return
        val app = application as? RedCounterApp ?: return
        val repo = app.container.repository
        tileScope.launch {
            val prefs = repo.preferencesFlow.first()
            val counters = repo.countersFlow.first()
            val activeCounter = counters.firstOrNull { it.key == prefs.activeCounterKey }
            val active = activeCounter?.isMonitoringEnabled ?: prefs.isMonitoringEnabled
            val countValue = activeCounter?.stats?.lastKnownCount ?: prefs.lastKnownCount
            val countStr = countValue?.toString() ?: "—"
            val shortName = activeCounter?.shortTitle ?: "العداد"

            tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.label = if (active) "مراقبة نشطة ($countStr)" else "مراقب الأرقام"
                tile.subtitle = "$shortName • ${if (active) "يعمل" else "متوقف"}"
            } else {
                tile.label = if (active) "$shortName: $countStr" else "مراقب الأرقام (متوقف)"
            }
            tile.updateTile()
        }
    }

    override fun onDestroy() {
        tileScope.cancel()
        super.onDestroy()
    }
}
