package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Plays sudden-increase alert tones (and optional alarm-usage vibration) directly on the ALARM
 * stream so alerts remain audible and felt even in Silent, Vibrate, or Do Not Disturb modes
 * (except when the app's own Sleep/Quiet Hours mode suppresses the alert).
 *
 * Pressing Volume Up or Volume Down immediately stops both the ringing sound and vibration
 * whether the app is in the foreground (via [MainActivity.dispatchKeyEvent]) or background
 * (via [VOLUME_CHANGED_ACTION] broadcast listener).
 */
internal object AlarmAlertSoundPlayer {

    internal const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
    private const val MAX_PLAYBACK_DURATION_MS = 15_000L
    private const val WAKE_LOCK_TIMEOUT_MS = 18_000L
    private const val SELF_VOLUME_ADJUST_GRACE_MS = 450L
    private const val WAKE_LOCK_TAG = "RedCounter:AlarmAlertSound"
    private val ALARM_VIBRATION_PATTERN = longArrayOf(0L, 450L, 250L, 450L, 350L)

    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeSession: PlaybackSession? = null

    private class PlaybackSession(
        val appContext: Context,
        val audioManager: AudioManager?,
        val vibrator: Vibrator?,
        val mediaPlayer: MediaPlayer?,
        val audioFocusRequest: AudioFocusRequest?,
        val wakeLock: PowerManager.WakeLock?,
        val previousAlarmVolumeToRestore: Int?,
    ) {
        val released = AtomicBoolean(false)
        var stopRunnable: Runnable? = null
        var volumeReceiver: BroadcastReceiver? = null
        @Volatile var ignoreVolumeBroadcastUntilMs: Long = 0L

        fun cleanup() {
            if (!released.compareAndSet(false, true)) return
            stopRunnable?.let { mainHandler.removeCallbacks(it) }
            stopRunnable = null

            val receiverToUnregister = volumeReceiver
            volumeReceiver = null
            if (receiverToUnregister != null) {
                runCatching { appContext.unregisterReceiver(receiverToUnregister) }
            }

            val vib = vibrator
            if (vib != null) {
                runCatching { vib.cancel() }
            }

            val player = mediaPlayer
            if (player != null) {
                runCatching {
                    if (player.isPlaying) {
                        player.stop()
                    }
                }
                runCatching { player.reset() }
                runCatching { player.release() }
            }

            val manager = audioManager
            runCatching {
                if (manager != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioFocusRequest != null) {
                        manager.abandonAudioFocusRequest(audioFocusRequest)
                    } else {
                        @Suppress("DEPRECATION")
                        manager.abandonAudioFocus(null)
                    }
                }
            }
            val volumeToRestore = previousAlarmVolumeToRestore
            if (volumeToRestore != null && manager != null) {
                runCatching {
                    manager.setStreamVolume(
                        AudioManager.STREAM_ALARM,
                        volumeToRestore,
                        0,
                    )
                }
            }
            runCatching {
                if (wakeLock?.isHeld == true) {
                    wakeLock.release()
                }
            }
            synchronized(lock) {
                if (activeSession === this) {
                    activeSession = null
                }
            }
        }
    }

    fun isPlaying(): Boolean {
        val session = synchronized(lock) { activeSession }
        return session != null && !session.released.get()
    }

    internal fun isVolumeKey(keyCode: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN

    internal fun shouldStopForVolumeBroadcast(
        action: String?,
        nowElapsedMs: Long,
        ignoreUntilElapsedMs: Long,
    ): Boolean = action == VOLUME_CHANGED_ACTION && nowElapsedMs >= ignoreUntilElapsedMs

    fun play(
        context: Context,
        alertToneUriString: String,
        vibrationEnabled: Boolean = false,
    ) {
        val appContext = context.applicationContext
        val candidateUris = buildCandidateUris(alertToneUriString)
        if (candidateUris.isEmpty() && !vibrationEnabled) return

        mainHandler.post {
            stopActive()
            startSession(appContext, candidateUris, vibrationEnabled)
        }
    }

    fun stopActive() {
        val session = synchronized(lock) { activeSession }
        session?.cleanup()
    }

    internal fun buildCandidateUris(alertToneUriString: String): List<Uri> = buildList {
        if (alertToneUriString.isNotBlank()) {
            runCatching { Uri.parse(alertToneUriString) }.getOrNull()?.let { add(it) }
        }
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?.let { add(it) }
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)?.let { add(it) }
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)?.let { add(it) }
    }.distinct()

    private fun resolveVibrator(context: Context): Vibrator? {
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            }.getOrNull()
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        return vib?.takeIf { runCatching { it.hasVibrator() }.getOrDefault(false) }
    }

    private fun startAlarmVibration(vibrator: Vibrator, alarmAttributes: AudioAttributes) {
        runCatching {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                    val effect = VibrationEffect.createWaveform(ALARM_VIBRATION_PATTERN, 0)
                    val vibAttrs = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM)
                    vibrator.vibrate(effect, vibAttrs)
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                    val effect = VibrationEffect.createWaveform(ALARM_VIBRATION_PATTERN, 0)
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(effect, alarmAttributes)
                }
                else -> {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(ALARM_VIBRATION_PATTERN, 0, alarmAttributes)
                }
            }
        }
    }

    private fun startSession(
        appContext: Context,
        candidateUris: List<Uri>,
        vibrationEnabled: Boolean,
    ) {
        val alarmAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val vibrator = if (vibrationEnabled) resolveVibrator(appContext) else null
        val wakeLock = runCatching {
            powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)?.apply {
                setReferenceCounted(false)
                acquire(WAKE_LOCK_TIMEOUT_MS)
            }
        }.getOrNull()

        var previousAlarmVolume: Int? = null
        var adjustedVolume = false
        if (audioManager != null && candidateUris.isNotEmpty()) {
            runCatching {
                val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
                if (currentVol <= 0) {
                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                    val targetVol = ((maxVol * 0.75f).toInt()).coerceAtLeast(1)
                    if (maxVol > 0) {
                        previousAlarmVolume = currentVol
                        adjustedVolume = true
                        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, targetVol, 0)
                    }
                }
            }
        }

        val focusRequest = if (candidateUris.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioManager != null) {
            runCatching {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(alarmAttributes)
                    .setAcceptsDelayedFocusGain(false)
                    .build()
                audioManager.requestAudioFocus(req)
                req
            }.getOrNull()
        } else if (candidateUris.isNotEmpty() && audioManager != null) {
            runCatching {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_ALARM,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
                )
            }
            null
        } else {
            null
        }

        var player: MediaPlayer? = null
        if (candidateUris.isNotEmpty()) {
            val candidatePlayer = MediaPlayer()
            val prepared = runCatching {
                candidatePlayer.setAudioAttributes(alarmAttributes)
                candidatePlayer.isLooping = false
                var loaded = false
                for (uri in candidateUris) {
                    val ok = runCatching {
                        candidatePlayer.reset()
                        candidatePlayer.setAudioAttributes(alarmAttributes)
                        if (uri.scheme.equals("file", ignoreCase = true) && !uri.path.isNullOrBlank()) {
                            java.io.FileInputStream(uri.path!!).use { fis ->
                                candidatePlayer.setDataSource(fis.fd)
                            }
                        } else {
                            candidatePlayer.setDataSource(appContext, uri)
                        }
                        candidatePlayer.prepare()
                        true
                    }.getOrDefault(false)
                    if (ok) {
                        loaded = true
                        break
                    }
                }
                loaded
            }.getOrDefault(false)
            if (prepared) {
                player = candidatePlayer
            } else {
                runCatching { candidatePlayer.release() }
            }
        }

        if (player == null && vibrator == null) {
            if (previousAlarmVolume != null && audioManager != null) {
                runCatching {
                    audioManager.setStreamVolume(AudioManager.STREAM_ALARM, previousAlarmVolume, 0)
                }
            }
            runCatching {
                if (audioManager != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null) {
                        audioManager.abandonAudioFocusRequest(focusRequest)
                    } else {
                        @Suppress("DEPRECATION")
                        audioManager.abandonAudioFocus(null)
                    }
                }
            }
            runCatching {
                if (wakeLock?.isHeld == true) wakeLock.release()
            }
            return
        }

        val session = PlaybackSession(
            appContext = appContext,
            audioManager = audioManager,
            vibrator = vibrator,
            mediaPlayer = player,
            audioFocusRequest = focusRequest,
            wakeLock = wakeLock,
            previousAlarmVolumeToRestore = previousAlarmVolume,
        )
        session.ignoreVolumeBroadcastUntilMs = if (adjustedVolume) {
            SystemClock.elapsedRealtime() + SELF_VOLUME_ADJUST_GRACE_MS
        } else {
            0L
        }

        synchronized(lock) {
            activeSession = session
        }

        // Stop immediately on hardware Volume Up / Volume Down presses even in the background.
        val volumeReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (shouldStopForVolumeBroadcast(
                        action = intent?.action,
                        nowElapsedMs = SystemClock.elapsedRealtime(),
                        ignoreUntilElapsedMs = session.ignoreVolumeBroadcastUntilMs,
                    )
                ) {
                    session.cleanup()
                }
            }
        }
        val registered = runCatching {
            ContextCompat.registerReceiver(
                appContext,
                volumeReceiver,
                IntentFilter(VOLUME_CHANGED_ACTION),
                ContextCompat.RECEIVER_EXPORTED,
            )
            true
        }.getOrDefault(false)
        if (registered) {
            session.volumeReceiver = volumeReceiver
        }

        val timeoutRunnable = Runnable { session.cleanup() }
        session.stopRunnable = timeoutRunnable
        mainHandler.postDelayed(timeoutRunnable, MAX_PLAYBACK_DURATION_MS)

        if (vibrator != null) {
            startAlarmVibration(vibrator, alarmAttributes)
        }

        if (player != null) {
            player.setOnCompletionListener { session.cleanup() }
            player.setOnErrorListener { _, _, _ ->
                session.cleanup()
                true
            }
            val started = runCatching {
                player.start()
                true
            }.getOrDefault(false)
            if (!started && vibrator == null) {
                session.cleanup()
            }
        }
    }
}
