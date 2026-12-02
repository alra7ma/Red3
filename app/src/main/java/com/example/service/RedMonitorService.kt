package com.example.service

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import com.example.RedCounterApp
import com.example.data.MonitorRepository
import com.example.notifications.NotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class RedMonitorService : Service() {

    companion object {
        const val ACTION_START = "com.example.action.START_MONITOR"
        const val ACTION_STOP = "com.example.action.STOP_MONITOR"
        const val ACTION_CHECK_NOW = "com.example.action.CHECK_NOW"
        const val ACTION_SYNC_NOTIFICATION = "com.example.action.SYNC_NOTIFICATION"
        private const val EXTRA_USE_FOREGROUND = "extra_use_foreground"
        private const val WATCHDOG_REQUEST_CODE = 404

        fun start(context: Context, showPersistentNotification: Boolean = true) {
            val intent = Intent(context, RedMonitorService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_USE_FOREGROUND, showPersistentNotification)
            }
            if (showPersistentNotification && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun syncNotificationMode(context: Context, showPersistentNotification: Boolean) {
            val intent = Intent(context, RedMonitorService::class.java).apply {
                action = ACTION_SYNC_NOTIFICATION
                putExtra(EXTRA_USE_FOREGROUND, showPersistentNotification)
            }
            if (showPersistentNotification && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                runCatching { context.startService(intent) }
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, RedMonitorService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }

        fun triggerImmediateCheck(context: Context, showPersistentNotification: Boolean = true) {
            val intent = Intent(context, RedMonitorService::class.java).apply {
                action = ACTION_CHECK_NOW
                putExtra(EXTRA_USE_FOREGROUND, showPersistentNotification)
            }
            if (showPersistentNotification && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun scheduleWatchdog(context: Context, delayMs: Long) {
            runCatching {
                val appContext = context.applicationContext
                val restartIntent = Intent(appContext, ServiceWatchdogReceiver::class.java)
                val pendingIntent = PendingIntent.getBroadcast(
                    appContext,
                    WATCHDOG_REQUEST_CODE,
                    restartIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val alarmManager =
                    appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
                val triggerAt = SystemClock.elapsedRealtime() + delayMs.coerceAtLeast(1_500L)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.ELAPSED_REALTIME_WAKEUP,
                        triggerAt,
                        pendingIntent,
                    )
                } else {
                    alarmManager.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pendingIntent)
                }
            }
        }

        fun cancelWatchdog(context: Context) {
            runCatching {
                val appContext = context.applicationContext
                val restartIntent = Intent(appContext, ServiceWatchdogReceiver::class.java)
                val pendingIntent = PendingIntent.getBroadcast(
                    appContext,
                    WATCHDOG_REQUEST_CODE,
                    restartIntent,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
                ) ?: return
                val alarmManager =
                    appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorLoopJob: Job? = null

    @Volatile
    private var keepRunning: Boolean = false

    @Volatile
    private var wasNetworkUnavailable: Boolean = false

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private lateinit var repository: MonitorRepository
    private lateinit var notificationHelper: NotificationHelper

    override fun onCreate() {
        super.onCreate()
        val app = application as RedCounterApp
        repository = app.container.repository
        notificationHelper = app.container.notificationHelper
        notificationHelper.createChannels()
        registerNetworkRecoveryCallback()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val startedAsForeground = intent?.getBooleanExtra(EXTRA_USE_FOREGROUND, false) == true
        when (intent?.action) {
            ACTION_STOP -> {
                stopMonitoring()
                return START_NOT_STICKY
            }
            ACTION_SYNC_NOTIFICATION -> {
                keepRunning = true
                if (startedAsForeground) {
                    ensureForegroundStarted()
                }
                acquireLocks()
                serviceScope.launch {
                    val prefs = repository.preferencesFlow.first()
                    val effectiveInterval = repository.getEffectiveActiveIntervalSeconds()
                    if (prefs.showPersistentNotification) {
                        ensureForegroundStarted()
                        notificationHelper.updateServiceStatusNotification(
                            currentCount = prefs.lastKnownCount,
                            lastCheckMs = prefs.lastCheckTimestampMs,
                            intervalSeconds = effectiveInterval,
                            isCheckingNow = repository.runtimeState.value.isCheckingNow,
                        )
                    } else {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        notificationHelper.cancelServiceStatusNotification()
                    }
                    if (monitorLoopJob?.isActive != true) {
                        startMonitoringLoop()
                    }
                }
            }
            ACTION_CHECK_NOW -> {
                keepRunning = true
                if (startedAsForeground) {
                    ensureForegroundStarted()
                }
                acquireLocks()
                if (monitorLoopJob?.isActive == true) {
                    serviceScope.launch {
                        runSingleCycleSafely(respectPerCounterIntervals = false)
                        val delayMs = repository.computeNextLoopDelayMs()
                        repository.updateNextCheckTimestamp(System.currentTimeMillis() + delayMs)
                    }
                } else {
                    startMonitoringLoop()
                }
            }
            else -> {
                // Covers ACTION_START and null intent when OS restarts START_STICKY service
                keepRunning = true
                if (startedAsForeground) {
                    ensureForegroundStarted()
                }
                acquireLocks()
                startMonitoringLoop()
            }
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (keepRunning) {
            scheduleWatchdog(applicationContext, 1_500L)
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Android 15+ enforces a rolling runtime limit on dataSync foreground services.
        // Schedule immediate self-restart via watchdog before stopping cleanly to avoid OS crash.
        if (keepRunning) {
            scheduleWatchdog(applicationContext, 2_000L)
        }
        monitorLoopJob?.cancel()
        monitorLoopJob = null
        releaseLocks()
        stopSelf(startId)
    }

    private fun registerNetworkRecoveryCallback() {
        runCatching {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (keepRunning && wasNetworkUnavailable) {
                        wasNetworkUnavailable = false
                        serviceScope.launch {
                            runSingleCycleSafely(respectPerCounterIntervals = false)
                        }
                    }
                }

                override fun onLost(network: Network) {
                    wasNetworkUnavailable = true
                }
            }
            cm.registerDefaultNetworkCallback(callback)
            networkCallback = callback
        }
    }

    private fun unregisterNetworkRecoveryCallback() {
        runCatching {
            val cb = networkCallback ?: return
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            cm.unregisterNetworkCallback(cb)
            networkCallback = null
        }
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireLocks() {
        runCatching {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = pm.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "RedCounter::MonitorWakeLock",
                ).apply { setReferenceCounted(false) }
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire()
            }
        }
        runCatching {
            if (wifiLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm.createWifiLock(mode, "RedCounter::MonitorWifiLock")
                    .apply { setReferenceCounted(false) }
            }
            if (wifiLock?.isHeld == false) {
                wifiLock?.acquire()
            }
        }
    }

    private fun releaseLocks() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
    }

    private fun ensureForegroundStarted() {
        val notification = notificationHelper.buildServiceStatusNotification(
            currentCount = null,
            lastCheckMs = null,
            intervalSeconds = 60,
            isCheckingNow = true,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NotificationHelper.STATUS_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NotificationHelper.STATUS_NOTIFICATION_ID, notification)
        }
    }

    private fun startMonitoringLoop() {
        if (monitorLoopJob?.isActive == true) return
        repository.setServiceRunning(true)

        monitorLoopJob = serviceScope.launch {
            repository.setMonitoringEnabled(true)
            while (keepRunning) {
                acquireLocks()
                runSingleCycleSafely(respectPerCounterIntervals = true)
                val delayMs = repository.computeNextLoopDelayMs()
                val nextCheckAt = System.currentTimeMillis() + delayMs
                repository.updateNextCheckTimestamp(nextCheckAt)
                // Keep a rolling self-healing watchdog alarm in case OS kills/suspends the service
                scheduleWatchdog(applicationContext, delayMs + 45_000L)
                delay(delayMs)
            }
        }
    }

    private suspend fun runSingleCycleSafely(respectPerCounterIntervals: Boolean = false) {
        try {
            val prePrefs = repository.preferencesFlow.first()
            val preInterval = repository.getEffectiveActiveIntervalSeconds()
            if (prePrefs.showPersistentNotification) {
                ensureForegroundStarted()
                notificationHelper.updateServiceStatusNotification(
                    currentCount = prePrefs.lastKnownCount,
                    lastCheckMs = prePrefs.lastCheckTimestampMs,
                    intervalSeconds = preInterval,
                    isCheckingNow = true,
                )
            } else {
                stopForeground(STOP_FOREGROUND_REMOVE)
                notificationHelper.cancelServiceStatusNotification()
            }

            repository.performCounterCheck(respectPerCounterIntervals = respectPerCounterIntervals)

            val postPrefs = repository.preferencesFlow.first()
            val postInterval = repository.getEffectiveActiveIntervalSeconds()
            if (postPrefs.showPersistentNotification) {
                notificationHelper.updateServiceStatusNotification(
                    currentCount = postPrefs.lastKnownCount,
                    lastCheckMs = postPrefs.lastCheckTimestampMs,
                    intervalSeconds = postInterval,
                    isCheckingNow = false,
                )
            } else {
                stopForeground(STOP_FOREGROUND_REMOVE)
                notificationHelper.cancelServiceStatusNotification()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Keep monitoring loop alive across transient errors
        }
    }

    private fun stopMonitoring() {
        keepRunning = false
        cancelWatchdog(applicationContext)
        unregisterNetworkRecoveryCallback()
        monitorLoopJob?.cancel()
        monitorLoopJob = null
        releaseLocks()
        serviceScope.launch {
            repository.setMonitoringEnabled(false)
            repository.setServiceRunning(false)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onDestroy() {
        val restartNeeded = keepRunning
        monitorLoopJob?.cancel()
        unregisterNetworkRecoveryCallback()
        releaseLocks()
        repository.setServiceRunning(false)
        serviceScope.cancel()
        if (restartNeeded) {
            scheduleWatchdog(applicationContext, 1_500L)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
