package com.example.data

import com.example.data.local.MonitorSnapshotDao
import com.example.data.local.SettingsDataStore
import com.example.model.ChangeDirection
import com.example.model.CounterProfile
import com.example.notifications.NotificationHelper
import com.example.util.CountFormatter
import com.example.util.QuietHoursHelper
import com.example.util.TimeFormatter
import kotlinx.coroutines.flow.first

internal object MonitorMorningSummaryHelper {

    suspend fun dispatchMorningSummaryIfDue(
        force: Boolean,
        settingsStore: SettingsDataStore,
        snapshotDao: MonitorSnapshotDao,
        notificationHelper: NotificationHelper,
        ensureLegacyCustomMigrated: suspend () -> Unit,
        getCounters: suspend () -> List<CounterProfile>,
    ) {
        ensureLegacyCustomMigrated()
        val rawPrefs = settingsStore.rawDataFlow.first()
        val prefs = settingsStore.toMonitorPreferences(rawPrefs)
        if (!force && (!prefs.quietHoursEnabled || !prefs.morningSummaryEnabled)) return

        val today = QuietHoursHelper.todayDateKey()
        if (!force && settingsStore.getLastMorningSummaryDateKey(rawPrefs) == today) return

        val queuedEvents = settingsStore.consumeQuietAlertEvents()
        val windowStartMs = QuietHoursHelper.computeQuietWindowStartMs(
            startMinutes = prefs.quietStartMinutes,
        )
        val nightSnapshots = snapshotDao.getSnapshotsSinceOnce(windowStartMs)
            .filter { (it.currentCount ?: 0L) > 0L && it.direction != ChangeDirection.ERROR }
        val allCounters = getCounters()

        val timeText = QuietHoursHelper.formatMinutes12h(prefs.quietEndMinutes)
        val title = "ملخص الصباح ($timeText) • عداد الأرقام"

        val lines = mutableListOf<String>()
        if (queuedEvents.isNotEmpty()) {
            val grouped = queuedEvents.groupBy { it.counterTitle }
            grouped.forEach { (counterName, events) ->
                val latest = events.maxByOrNull { it.timestampMs } ?: events.last()
                val totalIncrease = events.filter { it.delta > 0L }.sumOf { it.delta }
                val totalDecrease = events.filter { it.delta < 0L }.sumOf { it.delta }
                val changeParts = buildList {
                    if (totalIncrease > 0L) add(CountFormatter.formatDelta(totalIncrease))
                    if (totalDecrease < 0L) add(CountFormatter.formatDelta(totalDecrease))
                }.joinToString(" / ")
                lines += "• $counterName: وصل إلى ${CountFormatter.formatCount(latest.newCount)} ($changeParts أثناء النوم)"
            }
        } else {
            val changesDuringSleep = nightSnapshots.groupBy { it.counterKey }
            allCounters.forEach { counter ->
                val countNow = counter.stats.lastKnownCount
                val counterEvents = changesDuringSleep[counter.key].orEmpty()
                val incCount = counterEvents.count { it.direction == ChangeDirection.INCREASED }
                val decCount = counterEvents.count { it.direction == ChangeDirection.DECREASED }
                val readingStr = countNow?.let { CountFormatter.formatCount(it) } ?: "—"
                val summaryPart = when {
                    incCount > 0 || decCount > 0 -> "(زيادة $incCount • تناقص $decCount)"
                    else -> "(مستقر)"
                }
                lines += "• ${counter.title}: $readingStr $summaryPart"
            }
        }

        val shortSummary = if (queuedEvents.isNotEmpty()) {
            "تم تسجيل ${queuedEvents.size} تنبيهات مؤجلة أثناء وقت النوم"
        } else {
            val active = allCounters.firstOrNull { it.key == prefs.activeCounterKey } ?: allCounters.first()
            val formattedActive = active.stats.lastKnownCount?.let { CountFormatter.formatCount(it) } ?: "—"
            "قراءة ${active.title} الآن: $formattedActive • ${TimeFormatter.formatArabicTime12hSec(System.currentTimeMillis())}"
        }

        val detailedSummary = if (lines.isEmpty()) shortSummary else lines.joinToString("\n")

        notificationHelper.showMorningSummaryNotification(
            title = title,
            shortSummary = shortSummary,
            detailedSummary = detailedSummary,
            vibrationEnabled = prefs.vibrationEnabled,
            alertToneUriString = prefs.alertToneUri,
        )
        if (!force) {
            settingsStore.setLastMorningSummaryDateKey(today)
        }
    }
}
