package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.RedCounterApp
import com.example.model.ActiveSniperAlarm
import com.example.notifications.NotificationHelper
import com.example.util.CountFormatter
import com.example.util.InternalLaunchGuard.attachInternalToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SniperAlarmController(private val context: Context) {

    companion object {
        const val CHANNEL_SNIPER_ID = "red_counter_sniper_alarm"
        const val SNIPER_NOTIFICATION_ID = 3900
        const val ACTION_STOP_ALARM = "com.example.action.STOP_SNIPER_ALARM"
        const val EXTRA_SNIPER_OPEN_URL = "extra_sniper_open_url"
        const val EXTRA_SNIPER_COUNTER_TITLE = "extra_sniper_counter_title"
        const val EXTRA_STOP_SNIPER = "extra_stop_sniper"
        private const val AUTO_STOP_TIMEOUT_MS = 90_000L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lock = Any()
    private var mediaPlayer: MediaPlayer? = null
    private var timeoutJob: Job? = null

    private val _activeAlarm = MutableStateFlow<ActiveSniperAlarm?>(null)
    val activeAlarm: StateFlow<ActiveSniperAlarm?> = _activeAlarm.asStateFlow()

    fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_SNIPER_ID,
                "إنذار القناص الحرج",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "جرس إنذار متواصل عند تحقق شروط القناص في العدادات"
                enableLights(true)
                lightColor = 0xFFE60000.toInt()
                setSound(null, null) // MediaPlayer handles continuous looping alarm sound
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun triggerAlarm(
        alarm: ActiveSniperAlarm,
        bypassSilent: Boolean,
        vibrationEnabled: Boolean,
        alertToneUriString: String = "",
    ) {
        ensureChannel()
        synchronized(lock) {
            stopAudioAndVibrationLocked()
            _activeAlarm.value = alarm
            startAlarmAudioLocked(bypassSilent, alertToneUriString)
            if (vibrationEnabled) {
                startLoopingVibrationLocked(bypassSilent)
            }
            timeoutJob?.cancel()
            timeoutJob = scope.launch {
                delay(AUTO_STOP_TIMEOUT_MS)
                stopAudioAndVibrationOnly()
            }
        }
        postSniperNotification(alarm)
    }

    fun stopAlarm(cancelNotification: Boolean = true) {
        synchronized(lock) {
            timeoutJob?.cancel()
            timeoutJob = null
            stopAudioAndVibrationLocked()
            _activeAlarm.value = null
        }
        if (cancelNotification) {
            NotificationManagerCompat.from(context).cancel(SNIPER_NOTIFICATION_ID)
        }
    }

    private fun stopAudioAndVibrationOnly() {
        synchronized(lock) {
            stopAudioAndVibrationLocked()
        }
    }

    private fun stopAudioAndVibrationLocked() {
        runCatching {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        mediaPlayer = null
        runCatching { getVibrator()?.cancel() }
    }

    private fun startAlarmAudioLocked(
        bypassSilent: Boolean,
        alertToneUriString: String,
        candidateIndex: Int = 0,
    ) {
        val primaryUri = if (alertToneUriString.isNotBlank()) {
            runCatching { Uri.parse(alertToneUriString) }.getOrNull()
        } else {
            null
        }
        val candidates = listOfNotNull(
            primaryUri,
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
        )
        if (candidateIndex >= candidates.size) return

        val usage = if (bypassSilent) {
            AudioAttributes.USAGE_ALARM
        } else {
            AudioAttributes.USAGE_NOTIFICATION_EVENT
        }

        val attrs = AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        for (idx in candidateIndex until candidates.size) {
            val uri = candidates[idx]
            var tempPlayer: MediaPlayer? = null
            val prepared = runCatching {
                val player = MediaPlayer()
                tempPlayer = player
                player.setAudioAttributes(attrs)
                player.setDataSource(context, uri)
                player.isLooping = true
                player.setOnPreparedListener { mp ->
                    synchronized(lock) {
                        if (mediaPlayer === mp) {
                            runCatching { mp.start() }
                        } else {
                            runCatching { mp.release() }
                        }
                    }
                }
                player.setOnErrorListener { mp, _, _ ->
                    synchronized(lock) {
                        if (mediaPlayer === mp) {
                            mediaPlayer = null
                            runCatching { mp.release() }
                            if (_activeAlarm.value != null) {
                                startAlarmAudioLocked(bypassSilent, alertToneUriString, idx + 1)
                            }
                        } else {
                            runCatching { mp.release() }
                        }
                    }
                    true
                }
                mediaPlayer = player
                player.prepareAsync()
                true
            }.getOrElse {
                mediaPlayer = null
                runCatching { tempPlayer?.release() }
                false
            }
            if (prepared) break
        }
    }

    @Suppress("DEPRECATION")
    private fun getVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    @Suppress("DEPRECATION")
    private fun startLoopingVibrationLocked(bypassSilent: Boolean) {
        val vibrator = getVibrator() ?: return
        if (!vibrator.hasVibrator()) return
        val pattern = longArrayOf(0, 650, 250, 650, 350)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val effect = VibrationEffect.createWaveform(pattern, 0)
            val attrs = AudioAttributes.Builder()
                .setUsage(
                    if (bypassSilent) AudioAttributes.USAGE_ALARM
                    else AudioAttributes.USAGE_NOTIFICATION_EVENT
                )
                .build()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val vibUsage = if (bypassSilent) {
                    android.os.VibrationAttributes.USAGE_ALARM
                } else {
                    android.os.VibrationAttributes.USAGE_NOTIFICATION
                }
                vibrator.vibrate(
                    effect,
                    android.os.VibrationAttributes.Builder().setUsage(vibUsage).build(),
                )
            } else {
                vibrator.vibrate(effect, attrs)
            }
        } else {
            vibrator.vibrate(pattern, 0)
        }
    }

    private fun postSniperNotification(alarm: ActiveSniperAlarm) {
        if (!NotificationHelper(context).hasNotificationPermission()) return

        val openAppIntent = PendingIntent.getActivity(
            context,
            901,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val openSiteIntent = PendingIntent.getActivity(
            context,
            902,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                attachInternalToken()
                putExtra(EXTRA_SNIPER_OPEN_URL, alarm.targetUrl)
                putExtra(EXTRA_SNIPER_COUNTER_TITLE, alarm.counterTitle)
                putExtra(EXTRA_STOP_SNIPER, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = PendingIntent.getBroadcast(
            context,
            903,
            Intent(context, SniperAlarmReceiver::class.java).apply {
                action = ACTION_STOP_ALARM
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val deltaText = when {
            alarm.delta > 0L -> CountFormatter.formatDelta(alarm.delta)
            alarm.delta < 0L -> CountFormatter.formatDelta(alarm.delta)
            else -> "ثابت"
        }
        val countText = CountFormatter.formatCount(alarm.newCount)
        val body = "${alarm.counterTitle}: وصل إلى $countText ($deltaText) • ${alarm.reasonText}"

        val notification = NotificationCompat.Builder(context, CHANNEL_SNIPER_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("قناص الأرقام! تحقق الشرط في ${alarm.counterTitle}")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setColor(0xFFE60000.toInt())
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(openAppIntent)
            .setDeleteIntent(stopIntent)
            .addAction(0, "فتح واقتناص الآن", openSiteIntent)
            .addAction(0, "إيقاف الجرس", stopIntent)
            .build()

        NotificationManagerCompat.from(context).notify(SNIPER_NOTIFICATION_ID, notification)
    }
}

class SniperAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val app = context.applicationContext as? RedCounterApp ?: return
        app.container.sniperAlarmController.stopAlarm(cancelNotification = true)
    }
}
