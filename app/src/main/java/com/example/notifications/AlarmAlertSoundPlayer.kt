package com.example.notifications

import android.content.Context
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
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Plays sudden-increase alert tones directly on the ALARM audio stream so they remain audible
 * even when the device is in Silent mode, Vibrate mode, or Do Not Disturb (except when the app's
 * own Sleep/Quiet Hours mode suppresses the alert before invoking this player).
 */
internal object AlarmAlertSoundPlayer {

    private const val MAX_PLAYBACK_DURATION_MS = 15_000L
    private const val WAKE_LOCK_TIMEOUT_MS = 18_000L
    private const val WAKE_LOCK_TAG = "RedCounter:AlarmAlertSound"

    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeSession: PlaybackSession? = null

    private class PlaybackSession(
        val appContext: Context,
        val audioManager: AudioManager?,
        val mediaPlayer: MediaPlayer,
        val audioFocusRequest: AudioFocusRequest?,
        val wakeLock: PowerManager.WakeLock?,
        val previousAlarmVolumeToRestore: Int?,
    ) {
        val released = AtomicBoolean(false)
        var stopRunnable: Runnable? = null

        fun cleanup() {
            if (!released.compareAndSet(false, true)) return
            stopRunnable?.let { mainHandler.removeCallbacks(it) }
            stopRunnable = null
            runCatching {
                if (mediaPlayer.isPlaying) {
                    mediaPlayer.stop()
                }
            }
            runCatching { mediaPlayer.reset() }
            runCatching { mediaPlayer.release() }
            runCatching {
                if (audioManager != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioFocusRequest != null) {
                        audioManager.abandonAudioFocusRequest(audioFocusRequest)
                    } else {
                        @Suppress("DEPRECATION")
                        audioManager.abandonAudioFocus(null)
                    }
                }
            }
            val volumeToRestore = previousAlarmVolumeToRestore
            val manager = audioManager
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

    fun play(context: Context, alertToneUriString: String) {
        val appContext = context.applicationContext
        val candidateUris = buildCandidateUris(alertToneUriString)
        if (candidateUris.isEmpty()) return

        mainHandler.post {
            stopActive()
            startSession(appContext, candidateUris)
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

    private fun startSession(appContext: Context, candidateUris: List<Uri>) {
        val alarmAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = runCatching {
            powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)?.apply {
                setReferenceCounted(false)
                acquire(WAKE_LOCK_TIMEOUT_MS)
            }
        }.getOrNull()

        var previousAlarmVolume: Int? = null
        if (audioManager != null) {
            runCatching {
                val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
                if (currentVol <= 0) {
                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                    val targetVol = ((maxVol * 0.75f).toInt()).coerceAtLeast(1)
                    if (maxVol > 0) {
                        previousAlarmVolume = currentVol
                        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, targetVol, 0)
                    }
                }
            }
        }

        val focusRequest = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && audioManager != null) {
            runCatching {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(alarmAttributes)
                    .setAcceptsDelayedFocusGain(false)
                    .build()
                audioManager.requestAudioFocus(req)
                req
            }.getOrNull()
        } else {
            if (audioManager != null) {
                runCatching {
                    @Suppress("DEPRECATION")
                    audioManager.requestAudioFocus(
                        null,
                        AudioManager.STREAM_ALARM,
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
                    )
                }
            }
            null
        }

        val player = MediaPlayer()
        val prepared = runCatching {
            player.setAudioAttributes(alarmAttributes)
            player.isLooping = false
            var loaded = false
            for (uri in candidateUris) {
                val ok = runCatching {
                    player.reset()
                    player.setAudioAttributes(alarmAttributes)
                    player.setDataSource(appContext, uri)
                    player.prepare()
                    true
                }.getOrDefault(false)
                if (ok) {
                    loaded = true
                    break
                }
            }
            loaded
        }.getOrDefault(false)

        if (!prepared) {
            runCatching { player.release() }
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
            mediaPlayer = player,
            audioFocusRequest = focusRequest,
            wakeLock = wakeLock,
            previousAlarmVolumeToRestore = previousAlarmVolume,
        )
        synchronized(lock) {
            activeSession = session
        }

        player.setOnCompletionListener { session.cleanup() }
        player.setOnErrorListener { _, _, _ ->
            session.cleanup()
            true
        }

        val timeoutRunnable = Runnable { session.cleanup() }
        session.stopRunnable = timeoutRunnable
        mainHandler.postDelayed(timeoutRunnable, MAX_PLAYBACK_DURATION_MS)

        val started = runCatching {
            player.start()
            true
        }.getOrDefault(false)
        if (!started) {
            session.cleanup()
        }
    }
}
