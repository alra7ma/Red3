package com.example.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.service.MorningSummaryReceiver
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object QuietHoursHelper {

    private const val MORNING_ALARM_REQUEST_CODE = 800

    private val dateKeyFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }

    fun isWithinQuietHours(
        nowMs: Long = System.currentTimeMillis(),
        startMinutes: Int,
        endMinutes: Int,
    ): Boolean {
        if (startMinutes == endMinutes) return false
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val currentMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return if (startMinutes < endMinutes) {
            currentMinutes in startMinutes until endMinutes
        } else {
            currentMinutes >= startMinutes || currentMinutes < endMinutes
        }
    }

    fun computeNextTriggerMs(
        nowMs: Long = System.currentTimeMillis(),
        targetMinutes: Int = 8 * 60,
    ): Long {
        val hour = (targetMinutes / 60).coerceIn(0, 23)
        val minute = (targetMinutes % 60).coerceIn(0, 59)
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMs + 5_000L) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return cal.timeInMillis
    }

    fun computeQuietWindowStartMs(
        nowMs: Long = System.currentTimeMillis(),
        startMinutes: Int,
    ): Long {
        val hour = (startMinutes / 60).coerceIn(0, 23)
        val minute = (startMinutes % 60).coerceIn(0, 59)
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis > nowMs) {
                add(Calendar.DAY_OF_YEAR, -1)
            }
        }
        return cal.timeInMillis
    }

    fun todayDateKey(nowMs: Long = System.currentTimeMillis()): String =
        dateKeyFormat.get()?.format(Date(nowMs)).orEmpty()

    fun formatMinutes12h(totalMinutes: Int): String {
        val hour24 = ((totalMinutes / 60) % 24 + 24) % 24
        val minute = ((totalMinutes % 60) + 60) % 60
        val period = if (hour24 < 12) "ص" else "م"
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.ENGLISH, "%d:%02d %s", hour12, minute, period)
    }

    fun syncMorningAlarm(
        context: Context,
        enabled: Boolean,
        targetMinutes: Int = 8 * 60,
    ) {
        val appContext = context.applicationContext
        val intent = Intent(appContext, MorningSummaryReceiver::class.java)
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return

        if (!enabled) {
            val existing = PendingIntent.getBroadcast(
                appContext,
                MORNING_ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            if (existing != null) {
                alarmManager.cancel(existing)
                existing.cancel()
            }
            return
        }

        val pendingIntent = PendingIntent.getBroadcast(
            appContext,
            MORNING_ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val triggerAt = computeNextTriggerMs(System.currentTimeMillis(), targetMinutes)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        }
    }
}
