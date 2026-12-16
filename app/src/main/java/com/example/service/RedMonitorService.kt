package com.example.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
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
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RedMonitorService : Service() {

    companion object {
        const val ACTION_START = "com.example.action.START_MONITOR"
        const val ACTION_STOP = "com.example.action.STOP_MONITOR"
        const val ACTION_CHECK_NOW = "com.example.action.CHECK_NOW"
        const val ACTION_SYNC_NOTIFICATION = "com.example.action.SYNC_NOTIFICATION"
        private const val EXTRA_USE_FOREGROUND = "extra_use_foreground"
        private const val WATCHDOG_REQUEST_CODE = 404
        private const val CYCLE_LOCK_TIMEOUT_MS = 130_000L

        @Volatile
        private var intentionalStopRequested: Boolean = false

        fun hasActiveNetwork(context: Context): Boolean {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            val hasTransport = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            return hasTransport && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }

        fun start(context: Context, showPersistentNotification: Boolean = true): Boolean {
            intentionalStopRequested = false
            val intent = Intent(context, RedMonitorService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_USE_FOREGROUND, showPersistentNotification)
            }
            return runCatching {
                if (showPersistentNotification && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            }.getOrDefault(false)
        }

        fun syncNotificationMode(context: Context, showPersistentNotification: Boolean): Boolean {
            intentionalStopRequested = false
            val intent = Intent(context, RedMonitorService::class.java).apply {
                action = ACTION_SYNC_NOTIFICATION
                putExtra(EXTRA_USE_FOREGROUND, showPersistentNotification)
            }
            return runCatching {
                if (showPersistentNotification && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            }.getOrDefault(false)
        }

        fun stop(context: Context) {
            intentionalStopRequested = true
            cancelWatchdog(context.applicationContext)
            runCatching {
                context.stopService(Intent(context, RedMonitorService::class.java))
            }
        }

        fun triggerImmediateCheck(context: Context, showPersistentNotification: Boolean = true): Boolean {
            intentionalStopRequested = false
            val intent = Intent(context, RedMonitorService::class.java).apply {
                action = ACTION_CHECK_NOW
                putExtra(EXTRA_USE_FOREGROUND, showPersistentNotification)
            }
            return runCatching {
                if (showPersistentNotification && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            }.getOrDefault(false)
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
    private var isPausedForNoInternet: Boolean = false

    @Volatile
    private var latestStartId: Int = 0

    private val networkAvailableFlow = MutableStateFlow(true)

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
        networkAvailableFlow.value = hasActiveNetwork(this)
        registerNetworkRecoveryCallback()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        val startedAsForeground = intent?.getBooleanExtra(EXTRA_USE_FOREGROUND, false) == true
        when (intent?.action) {
            ACTION_STOP -> {
                stopMonitoring()
                return START_NOT_STICKY
            }
            ACTION_SYNC_NOTIFICATION -> {
                intentionalStopRequested = false
                keepRunning = true
                val online = hasActiveNetwork(this)
                networkAvailableFlow.value = online
                isPausedForNoInternet = !online
                repository.setPausedNoInternet(!online)
                if (startedAsForeground) {
                    ensureForegroundStarted(isPausedNoInternet = !online)
                }
                if (!online) releaseLocks()
                serviceScope.launch {
                    val prefs = repository.preferencesFlow.first()
                    val effectiveInterval = repository.getEffectiveActiveIntervalSeconds()
                    if (prefs.showPersistentNotification) {
                        ensureForegroundStarted(isPausedNoInternet = isPausedForNoInternet)
                        notificationHelper.updateServiceStatusNotification(
                            currentCount = prefs.lastKnownCount,
                            lastCheckMs = prefs.lastCheckTimestampMs,
                            intervalSeconds = effectiveInterval,
                            isCheckingNow = !isPausedForNoInternet && repository.runtimeState.value.isCheckingNow,
                            isPausedNoInternet = isPausedForNoInternet,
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
                intentionalStopRequested = false
                keepRunning = true
                val online = hasActiveNetwork(this)
                networkAvailableFlow.value = online
                if (!online) {
                    if (startedAsForeground) {
                        ensureForegroundStarted(isPausedNoInternet = true)
                    }
                    serviceScope.launch { enterOfflinePauseState() }
                    if (monitorLoopJob?.isActive != true) {
                        startMonitoringLoop()
                    }
                    return START_STICKY
                }
                isPausedForNoInternet = false
                repository.setPausedNoInternet(false)
                if (startedAsForeground) {
                    ensureForegroundStarted(isPausedNoInternet = false)
                }
                if (monitorLoopJob?.isActive == true) {
                    serviceScope.launch {
                        runSingleCycleSafely(respectPerCounterIntervals = false)
                        if (!isPausedForNoInternet) {
                            val delayMs = repository.computeNextLoopDelayMs()
                            repository.updateNextCheckTimestamp(System.currentTimeMillis() + delayMs)
                        }
                    }
                } else {
                    startMonitoringLoop()
                }
            }
            else -> {
                // Covers ACTION_START and null intent when OS restarts START_STICKY service
                intentionalStopRequested = false
                keepRunning = true
                val online = hasActiveNetwork(this)
                networkAvailableFlow.value = online
                isPausedForNoInternet = !online
                if (startedAsForeground) {
                    ensureForegroundStarted(isPausedNoInternet = !online)
                }
                if (!online) releaseLocks()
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
        // Do not aggressively loop FGS restarts every 2s; schedule a deferred fallback watchdog
        // and stop cleanly so the OS never raises a ForegroundServiceDidNotStopInTimeException.
        val shouldScheduleFallback = keepRunning
        keepRunning = false
        monitorLoopJob?.cancel()
        monitorLoopJob = null
        releaseLocks()
        repository.setServiceRunning(false)
        if (shouldScheduleFallback) {
            scheduleWatchdog(applicationContext, 60_000L)
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    private fun registerNetworkRecoveryCallback() {
        runCatching {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    handleConnectivityTransition()
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities,
                ) {
                    handleConnectivityTransition()
                }

                override fun onLost(network: Network) {
                    handleConnectivityTransition()
                }
            }
            cm.registerDefaultNetworkCallback(callback)
            networkCallback = callback
        }
    }

    private fun handleConnectivityTransition() {
        if (!keepRunning) return
        val online = hasActiveNetwork(this@RedMonitorService)
        networkAvailableFlow.value = online
        serviceScope.launch {
            if (!keepRunning) return@launch
            if (!online) {
                if (!isPausedForNoInternet) {
                    enterOfflinePauseState()
                }
            } else if (isPausedForNoInternet) {
                isPausedForNoInternet = false
                repository.setPausedNoInternet(false)
                // Restart loop so monitoring resumes immediately without waiting for any leftover sleep
                monitorLoopJob?.cancel()
                monitorLoopJob = null
                startMonitoringLoop()
            }
        }
    }

    private suspend fun enterOfflinePauseState() {
        isPausedForNoInternet = true
        networkAvailableFlow.value = false
        repository.setPausedNoInternet(true)
        releaseLocks()
        val prefs = repository.preferencesFlow.first()
        val interval = repository.getEffectiveActiveIntervalSeconds()
        if (prefs.showPersistentNotification) {
            ensureForegroundStarted(isPausedNoInternet = true)
            notificationHelper.updateServiceStatusNotification(
                currentCount = prefs.lastKnownCount,
                lastCheckMs = prefs.lastCheckTimestampMs,
                intervalSeconds = interval,
                isCheckingNow = false,
                isPausedNoInternet = true,
            )
        } else {
            stopForeground(STOP_FOREGROUND_REMOVE)
            notificationHelper.cancelServiceStatusNotification()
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

    private fun acquireLocks(timeoutMs: Long = CYCLE_LOCK_TIMEOUT_MS) {
        runCatching {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = pm.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "RedCounter::MonitorWakeLock",
                ).apply { setReferenceCounted(false) }
            }
            wakeLock?.acquire(timeoutMs)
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

    private fun ensureForegroundStarted(isPausedNoInternet: Boolean = false) {
        val notification = notificationHelper.buildServiceStatusNotification(
            currentCount = null,
            lastCheckMs = null,
            intervalSeconds = 60,
            isCheckingNow = !isPausedNoInternet,
            isPausedNoInternet = isPausedNoInternet,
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
                if (!hasActiveNetwork(this@RedMonitorService)) {
                    enterOfflinePauseState()
                    networkAvailableFlow.first { it }
                    if (!keepRunning) break
                    isPausedForNoInternet = false
                    repository.setPausedNoInternet(false)
                }

                runSingleCycleSafely(respectPerCounterIntervals = true)

                if (isPausedForNoInternet || !hasActiveNetwork(this@RedMonitorService)) {
                    enterOfflinePauseState()
                    networkAvailableFlow.first { it }
                    continue
                }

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
        acquireLocks(CYCLE_LOCK_TIMEOUT_MS)
        try {
            if (!hasActiveNetwork(this)) {
                enterOfflinePauseState()
                return
            }

            val prePrefs = repository.preferencesFlow.first()
            val preInterval = repository.getEffectiveActiveIntervalSeconds()
            if (prePrefs.showPersistentNotification) {
                ensureForegroundStarted(isPausedNoInternet = false)
                notificationHelper.updateServiceStatusNotification(
                    currentCount = prePrefs.lastKnownCount,
                    lastCheckMs = prePrefs.lastCheckTimestampMs,
                    intervalSeconds = preInterval,
                    isCheckingNow = true,
                    isPausedNoInternet = false,
                )
            } else {
                stopForeground(STOP_FOREGROUND_REMOVE)
                notificationHelper.cancelServiceStatusNotification()
            }

            repository.performCounterCheck(respectPerCounterIntervals = respectPerCounterIntervals)

            if (!hasActiveNetwork(this)) {
                enterOfflinePauseState()
                return
            }

            val postPrefs = repository.preferencesFlow.first()
            val postInterval = repository.getEffectiveActiveIntervalSeconds()
            if (postPrefs.showPersistentNotification) {
                notificationHelper.updateServiceStatusNotification(
                    currentCount = postPrefs.lastKnownCount,
                    lastCheckMs = postPrefs.lastCheckTimestampMs,
                    intervalSeconds = postInterval,
                    isCheckingNow = false,
                    isPausedNoInternet = false,
                )
            } else {
                stopForeground(STOP_FOREGROUND_REMOVE)
                notificationHelper.cancelServiceStatusNotification()
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            if (!hasActiveNetwork(this)) {
                runCatching { enterOfflinePauseState() }
            }
        } finally {
            releaseLocks()
        }
    }

    private fun stopMonitoring() {
        intentionalStopRequested = true
        keepRunning = false
        isPausedForNoInternet = false
        cancelWatchdog(applicationContext)
        unregisterNetworkRecoveryCallback()
        monitorLoopJob?.cancel()
        monitorLoopJob = null
        releaseLocks()
        serviceScope.launch {
            withContext(NonCancellable) {
                repository.setPausedNoInternet(false)
                repository.setMonitoringEnabled(false)
                repository.setServiceRunning(false)
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            notificationHelper.cancelServiceStatusNotification()
            val id = latestStartId
            if (id > 0) stopSelf(id) else stopSelf()
        }
    }

    override fun onDestroy() {
        val restartNeeded = keepRunning && !intentionalStopRequested
        keepRunning = false
        monitorLoopJob?.cancel()
        unregisterNetworkRecoveryCallback()
        releaseLocks()
        repository.setPausedNoInternet(false)
        repository.setServiceRunning(false)
        notificationHelper.cancelServiceStatusNotification()
        serviceScope.cancel()
        if (restartNeeded) {
            scheduleWatchdog(applicationContext, 1_500L)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
