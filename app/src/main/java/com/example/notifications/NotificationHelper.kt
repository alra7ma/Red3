package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.service.SniperAlarmController
import com.example.util.CountFormatter
import com.example.util.InternalLaunchGuard.attachInternalToken
import com.example.util.TimeFormatter

class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_STATUS_ID = "red_monitor_status"
        private const val CHANNEL_ALERT_PREFIX = "red_counter_alert_"
        const val CHANNEL_ALERT_SILENT_ID = "red_counter_increase_silent"

        const val STATUS_NOTIFICATION_ID = 1001
        private const val ALERT_NOTIFICATION_BASE_ID = 2000
    }

    private val manager: NotificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun createChannels(alertToneUriString: String = "") {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val statusChannel = NotificationChannel(
                CHANNEL_STATUS_ID,
                context.getString(R.string.notif_channel_status_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.notif_channel_status_desc)
                setShowBadge(false)
            }

            val silentAlertChannel = NotificationChannel(
                CHANNEL_ALERT_SILENT_ID,
                "تنبيهات صامتة للعداد",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "إشعار فوري بدون صوت"
                enableVibration(true)
                setSound(null, null)
            }

            manager.createNotificationChannels(listOf(statusChannel, silentAlertChannel))
            ensureSoundAlertChannel(alertToneUriString)
        }
    }

    private fun resolveToneUri(alertToneUriString: String): Uri {
        return if (alertToneUriString.isNotBlank()) {
            runCatching { Uri.parse(alertToneUriString) }
                .getOrElse { RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) }
        } else {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }
    }

    private fun ensureSoundAlertChannel(
        alertToneUriString: String,
        vibrationEnabled: Boolean = true,
    ): String {
        val toneKey = alertToneUriString.ifBlank { "default" }.hashCode().toUInt().toString(16)
        val vibKey = if (vibrationEnabled) "v1" else "v0"
        val channelId = "${CHANNEL_ALERT_PREFIX}${toneKey}_$vibKey"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // Remove older custom alert channels only if no active notification uses them
            val activeChannelIds = runCatching {
                manager.activeNotifications.mapNotNull { it.notification.channelId }.toSet()
            }.getOrDefault(emptySet())
            manager.notificationChannels
                .filter {
                    it.id.startsWith(CHANNEL_ALERT_PREFIX) &&
                        it.id != channelId &&
                        it.id !in activeChannelIds
                }
                .forEach { old -> manager.deleteNotificationChannel(old.id) }

            val alarmSound = resolveToneUri(alertToneUriString)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val alertChannel = NotificationChannel(
                channelId,
                context.getString(R.string.notif_channel_alert_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notif_channel_alert_desc)
                enableLights(true)
                lightColor = 0xFFE60000.toInt()
                enableVibration(vibrationEnabled)
                if (vibrationEnabled) {
                    vibrationPattern = longArrayOf(0, 350, 150, 450, 150, 450)
                }
                setSound(alarmSound, audioAttrs)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(alertChannel)
        }
        return channelId
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun buildServiceStatusNotification(
        currentCount: Long?,
        lastCheckMs: Long?,
        intervalSeconds: Int,
        isCheckingNow: Boolean,
        isPausedNoInternet: Boolean = false,
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            context,
            10,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val checkNowIntent = PendingIntent.getBroadcast(
            context,
            11,
            Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_CHECK_NOW
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = PendingIntent.getBroadcast(
            context,
            12,
            Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_STOP_MONITOR
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val appTitle = context.getString(R.string.app_name)
        val title = when {
            isPausedNoInternet -> "$appTitle • المراقبة متوقفة (لا يوجد إنترنت)"
            isCheckingNow -> "$appTitle • جاري الفحص الآن…"
            currentCount != null -> "$appTitle نشط • القراءة: ${CountFormatter.formatCount(currentCount)}"
            else -> "$appTitle نشط • بانتظار أول قراءة"
        }

        val timeText = lastCheckMs?.let {
            TimeFormatter.formatTime12h(it)
        } ?: "—"
        val intervalLabel = com.example.util.IntervalDurationHelper.formatCompactShort(intervalSeconds)

        val body = if (isPausedNoInternet) {
            "المراقبة متوقفة لحين فتح بيانات الهاتف أو الواي فاي"
        } else {
            "آخر فحص: $timeText • التحديث كل $intervalLabel"
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_STATUS_ID)
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setColor(if (isPausedNoInternet) 0xFFFFA000.toInt() else 0xFFE60000.toInt())

        if (!isPausedNoInternet) {
            builder.addAction(0, context.getString(R.string.notif_action_check), checkNowIntent)
        }
        builder.addAction(0, context.getString(R.string.notif_action_stop), stopIntent)
        return builder.build()
    }

    fun updateServiceStatusNotification(
        currentCount: Long?,
        lastCheckMs: Long?,
        intervalSeconds: Int,
        isCheckingNow: Boolean,
        isPausedNoInternet: Boolean = false,
    ) {
        if (!hasNotificationPermission()) return
        val notif = buildServiceStatusNotification(
            currentCount = currentCount,
            lastCheckMs = lastCheckMs,
            intervalSeconds = intervalSeconds,
            isCheckingNow = isCheckingNow,
            isPausedNoInternet = isPausedNoInternet,
        )
        NotificationManagerCompat.from(context).notify(STATUS_NOTIFICATION_ID, notif)
    }

    fun cancelServiceStatusNotification() {
        NotificationManagerCompat.from(context).cancel(STATUS_NOTIFICATION_ID)
    }

    fun showIncreaseAlert(
        counterKey: String = "default",
        counterTitle: String = "العداد المراقب",
        previousCount: Long,
        newCount: Long,
        rawText: String,
        targetUrl: String,
        soundEnabled: Boolean,
        vibrationEnabled: Boolean,
        alertToneUriString: String,
        isTest: Boolean = false,
    ) {
        if (!hasNotificationPermission()) return

        val delta = newCount - previousCount
        val prevFormatted = CountFormatter.formatCount(previousCount)
        val newFormatted = CountFormatter.formatCount(newCount)
        val deltaFormatted = CountFormatter.formatDelta(delta)
        val title = if (isTest) {
            "اختبار التنبيه: ارتفع $counterTitle!"
        } else {
            "ارتفاع في $counterTitle!"
        }
        val body =
            "ارتفع $counterTitle من $prevFormatted إلى $newFormatted ($deltaFormatted)."

        val openAppIntent = PendingIntent.getActivity(
            context,
            20,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val resolvedPreset = resolveVipPreset(counterKey, targetUrl)
        val vipIntent = buildVipPendingIntent(
            requestCode = stableRequestCode(300, counterKey),
            resolvedPreset = resolvedPreset,
            targetUrl = targetUrl,
            counterTitle = counterTitle,
            newCount = newCount,
        )
        val turboIntent = buildTurboPendingIntent(
            requestCode = stableRequestCode(400, counterKey),
            targetUrl = targetUrl,
            counterTitle = counterTitle,
        )

        val notifId = ALERT_NOTIFICATION_BASE_ID +
            ((counterKey.hashCode() and 0x3FF)) +
            ((System.currentTimeMillis() % 100).toInt())

        val snoozeIntent = buildSnoozePendingIntent(
            requestCode = stableRequestCode(500, notifId.toString()),
            notifId = notifId,
        )

        val channelId = if (soundEnabled) {
            ensureSoundAlertChannel(alertToneUriString, vibrationEnabled)
        } else {
            CHANNEL_ALERT_SILENT_ID
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle(title)
            .setContentText("من $prevFormatted إلى $newFormatted ($deltaFormatted)")
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setColor(0xFFE60000.toInt())
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .apply {
                if (resolvedPreset != null) {
                    addAction(0, "⚡ فرز المميز", vipIntent)
                }
            }
            .addAction(0, "🚀 حجز سريع", turboIntent)
            .addAction(0, "🔕 كتم ١٥ د", snoozeIntent)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            if (vibrationEnabled) {
                builder.setVibrate(longArrayOf(0, 350, 150, 450, 150, 450))
            }
            if (soundEnabled) {
                builder.setSound(resolveToneUri(alertToneUriString))
            }
        }

        NotificationManagerCompat.from(context).notify(notifId, builder.build())
    }

    fun showFlashDropAlert(
        counterKey: String = "default",
        counterTitle: String = "العداد المراقب",
        previousCount: Long,
        newCount: Long,
        targetUrl: String,
        soundEnabled: Boolean,
        vibrationEnabled: Boolean,
        alertToneUriString: String,
    ) {
        if (!hasNotificationPermission()) return

        val delta = newCount - previousCount
        val prevFormatted = CountFormatter.formatCount(previousCount)
        val newFormatted = CountFormatter.formatCount(newCount)
        val deltaFormatted = CountFormatter.formatDelta(delta)

        val resolvedPreset = when {
            counterKey == MonitorTarget.KEY_FLEX || targetUrl.contains("/flex/", ignoreCase = true) ->
                MonitorPreset.VODAFONE_FLEX
            counterKey == MonitorTarget.KEY_RED || targetUrl.contains("/red/", ignoreCase = true) ->
                MonitorPreset.VODAFONE_RED
            else -> null
        }

        val vipIntent = PendingIntent.getActivity(
            context,
            stableRequestCode(40, counterKey),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                attachInternalToken()
                if (resolvedPreset != null) {
                    putExtra(MainActivity.EXTRA_OPEN_VIP_PRESET, resolvedPreset.name)
                    putExtra(MainActivity.EXTRA_AUTO_START_VIP, true)
                    putExtra(MainActivity.EXTRA_VIP_TARGET_COUNT, newCount)
                } else {
                    putExtra(SniperAlarmController.EXTRA_SNIPER_OPEN_URL, targetUrl)
                    putExtra(SniperAlarmController.EXTRA_SNIPER_COUNTER_TITLE, counterTitle)
                }
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val openBrowserIntent = PendingIntent.getActivity(
            context,
            stableRequestCode(60, counterKey),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                attachInternalToken()
                putExtra(SniperAlarmController.EXTRA_SNIPER_OPEN_URL, targetUrl)
                putExtra(SniperAlarmController.EXTRA_SNIPER_COUNTER_TITLE, counterTitle)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val channelId = if (soundEnabled) {
            ensureSoundAlertChannel(alertToneUriString, vibrationEnabled)
        } else {
            CHANNEL_ALERT_SILENT_ID
        }

        val title = "⚡ ضخ مفاجئ في $counterTitle ($deltaFormatted)!"
        val shortText = "قفز من $prevFormatted إلى $newFormatted • اضغط لبدء الفرز فوراً"
        val bigText = "تم رصد ضخ مفاجئ بمقدار $deltaFormatted في $counterTitle (من $prevFormatted إلى $newFormatted). افتح الفرز الفوري لاقتناص الأرقام الجديدة قبل نفادها."

        val notifId = ALERT_NOTIFICATION_BASE_ID + 1000 +
            ((counterKey.hashCode() and 0x3FF)) +
            ((System.currentTimeMillis() % 100).toInt())

        val snoozeIntent = buildSnoozePendingIntent(
            requestCode = stableRequestCode(600, notifId.toString()),
            notifId = notifId,
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle(title)
            .setContentText(shortText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setColor(0xFFFFA000.toInt())
            .setAutoCancel(true)
            .setContentIntent(vipIntent)
            .addAction(
                0,
                if (resolvedPreset != null) "⚡ فرز المميز" else "فتح واقتناص",
                vipIntent,
            )
            .addAction(0, "🚀 حجز سريع", openBrowserIntent)
            .addAction(0, "🔕 كتم ١٥ د", snoozeIntent)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            if (vibrationEnabled) {
                builder.setVibrate(longArrayOf(0, 400, 120, 400, 120, 500))
            }
            if (soundEnabled) {
                builder.setSound(resolveToneUri(alertToneUriString))
            }
        }

        NotificationManagerCompat.from(context).notify(notifId, builder.build())
    }

    fun showDecreaseAlert(
        counterKey: String = "default",
        counterTitle: String = "العداد المراقب",
        previousCount: Long,
        newCount: Long,
        targetUrl: String,
        soundEnabled: Boolean,
        vibrationEnabled: Boolean,
        alertToneUriString: String,
    ) {
        if (!hasNotificationPermission()) return

        val delta = newCount - previousCount
        val prevFormatted = CountFormatter.formatCount(previousCount)
        val newFormatted = CountFormatter.formatCount(newCount)
        val deltaFormatted = CountFormatter.formatDelta(delta)
        val title = "انخفاض في $counterTitle"
        val body = "انخفض $counterTitle من $prevFormatted إلى $newFormatted ($deltaFormatted)."

        val openAppIntent = PendingIntent.getActivity(
            context,
            22,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val openBrowserIntent = PendingIntent.getActivity(
            context,
            stableRequestCode(23, counterKey),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                attachInternalToken()
                putExtra(SniperAlarmController.EXTRA_SNIPER_OPEN_URL, targetUrl)
                putExtra(SniperAlarmController.EXTRA_SNIPER_COUNTER_TITLE, counterTitle)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val channelId = if (soundEnabled) {
            ensureSoundAlertChannel(alertToneUriString, vibrationEnabled)
        } else {
            CHANNEL_ALERT_SILENT_ID
        }

        val notifId = ALERT_NOTIFICATION_BASE_ID + 2000 +
            ((counterKey.hashCode() and 0x3FF)) +
            ((System.currentTimeMillis() % 100).toInt())
        val snoozeIntent = buildSnoozePendingIntent(
            requestCode = stableRequestCode(700, notifId.toString()),
            notifId = notifId,
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle(title)
            .setContentText("من $prevFormatted إلى $newFormatted ($deltaFormatted)")
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setColor(0xFFFF9800.toInt())
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "🚀 حجز سريع", openBrowserIntent)
            .addAction(0, "🔕 كتم ١٥ د", snoozeIntent)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            if (vibrationEnabled) {
                builder.setVibrate(longArrayOf(0, 250, 120, 250))
            }
            if (soundEnabled) {
                builder.setSound(resolveToneUri(alertToneUriString))
            }
        }

        NotificationManagerCompat.from(context).notify(notifId, builder.build())
    }

    private fun resolveVipPreset(counterKey: String, targetUrl: String): MonitorPreset? = when {
        counterKey == MonitorTarget.KEY_FLEX || targetUrl.contains("/flex/", ignoreCase = true) ->
            MonitorPreset.VODAFONE_FLEX
        counterKey == MonitorTarget.KEY_RED || targetUrl.contains("/red/", ignoreCase = true) ->
            MonitorPreset.VODAFONE_RED
        else -> null
    }

    private fun buildVipPendingIntent(
        requestCode: Int,
        resolvedPreset: MonitorPreset?,
        targetUrl: String,
        counterTitle: String,
        newCount: Long,
    ): PendingIntent = PendingIntent.getActivity(
        context,
        requestCode,
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            attachInternalToken()
            if (resolvedPreset != null) {
                putExtra(MainActivity.EXTRA_OPEN_VIP_PRESET, resolvedPreset.name)
                putExtra(MainActivity.EXTRA_AUTO_START_VIP, true)
                putExtra(MainActivity.EXTRA_VIP_TARGET_COUNT, newCount)
            } else {
                putExtra(SniperAlarmController.EXTRA_SNIPER_OPEN_URL, targetUrl)
                putExtra(SniperAlarmController.EXTRA_SNIPER_COUNTER_TITLE, counterTitle)
            }
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun buildTurboPendingIntent(
        requestCode: Int,
        targetUrl: String,
        counterTitle: String,
    ): PendingIntent = PendingIntent.getActivity(
        context,
        requestCode,
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            attachInternalToken()
            putExtra(SniperAlarmController.EXTRA_SNIPER_OPEN_URL, targetUrl)
            putExtra(SniperAlarmController.EXTRA_SNIPER_COUNTER_TITLE, counterTitle)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun buildSnoozePendingIntent(
        requestCode: Int,
        notifId: Int,
    ): PendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode,
        Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_SNOOZE_15M
            putExtra(NotificationActionReceiver.EXTRA_NOTIF_ID, notifId)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun showMorningSummaryNotification(
        title: String,
        shortSummary: String,
        detailedSummary: String,
        soundEnabled: Boolean,
        vibrationEnabled: Boolean,
        alertToneUriString: String,
    ) {
        if (!hasNotificationPermission()) return

        val openAppIntent = PendingIntent.getActivity(
            context,
            80,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val channelId = if (soundEnabled) {
            ensureSoundAlertChannel(alertToneUriString, vibrationEnabled)
        } else {
            CHANNEL_ALERT_SILENT_ID
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(shortSummary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detailedSummary))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setColor(0xFFE60000.toInt())
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            if (vibrationEnabled) {
                builder.setVibrate(longArrayOf(0, 250, 150, 300))
            }
            if (soundEnabled) {
                builder.setSound(resolveToneUri(alertToneUriString))
            }
        }

        NotificationManagerCompat.from(context).notify(3800, builder.build())
    }

    private fun stableRequestCode(namespace: Int, key: String): Int =
        ((namespace and 0xFFF) shl 20) or (key.hashCode() and 0xFFFFF)
}
