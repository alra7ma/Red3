package com.example.util

import android.app.ActivityOptions
import android.app.AppOpsManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import com.example.MainActivity
import com.example.RedCounterApp
import com.example.service.FloatingCounterOverlayService
import com.example.ui.navigation.AppTab
import com.example.util.InternalLaunchGuard.attachInternalToken
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Watches system permission/restriction toggles (overlay, unused app restrictions,
 * battery optimization, unrestricted background data) while the user is in Android System Settings
 * and immediately returns the app to the main Dashboard screen the instant the setting is enabled.
 */
object PermissionReturnWatcher {

    private const val POLL_INTERVAL_MS = 200L
    private const val MAX_WATCH_DURATION_MS = 120_000L
    private const val RETURN_REQUEST_CODE = 9_412

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var activeWatchJob: Job? = null
    private var activeOpManager: AppOpsManager? = null
    private var activeOpListener: AppOpsManager.OnOpChangedListener? = null

    internal fun shouldTriggerReturn(wasSatisfied: Boolean, isNowSatisfied: Boolean): Boolean =
        !wasSatisfied && isNowSatisfied

    internal fun buildReturnToMainIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java).apply {
            // Avoid combining FLAG_ACTIVITY_CLEAR_TOP with FLAG_ACTIVITY_REORDER_TO_FRONT,
            // which can conflict on EMUI/MagicOS and fail to pop the Settings screen.
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )
            attachInternalToken()
            putExtra(MainActivity.EXTRA_OPEN_TAB, AppTab.DASHBOARD.name)
        }

    internal fun isOverlayPermissionGranted(context: Context): Boolean {
        if (FloatingCounterOverlayService.canDrawOverlays(context)) return true
        return isOverlayAppOpAllowed(context)
    }

    @Suppress("DEPRECATION")
    private fun isOverlayAppOpAllowed(context: Context): Boolean = runCatching {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return@runCatching false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
                Process.myUid(),
                context.packageName,
            )
        } else {
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
                Process.myUid(),
                context.packageName,
            )
        }
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    private fun unregisterActiveOpListener() {
        val listener = activeOpListener
        val mgr = activeOpManager
        activeOpListener = null
        activeOpManager = null
        if (listener != null && mgr != null) {
            runCatching { mgr.stopWatchingMode(listener) }
        }
    }

    fun cancel() {
        unregisterActiveOpListener()
        activeWatchJob?.cancel()
        activeWatchJob = null
    }

    private fun launchReturnToMain(context: Context, preferPendingIntent: Boolean = false) {
        val intent = buildReturnToMainIntent(context)
        if (!preferPendingIntent) {
            runCatching { context.startActivity(intent) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                val pendingIntent = PendingIntent.getActivity(
                    context,
                    RETURN_REQUEST_CODE,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val opts = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                    )
                    .toBundle()
                pendingIntent.send(context, 0, null, null, null, null, opts)
            }
        } else if (preferPendingIntent) {
            runCatching { context.startActivity(intent) }
        }
    }

    private suspend fun triggerReturnWithRetries(
        context: Context,
        onSatisfied: (() -> Unit)?,
    ) {
        withContext(Dispatchers.Main.immediate) {
            // Return to MainActivity before invoking callbacks (such as starting overlay FGS)
            // so nothing delays or blocks the task switch.
            launchReturnToMain(context, preferPendingIntent = false)
            onSatisfied?.invoke()
        }
        // On some OEM ROMs (EMUI/MagicOS/MIUI), AppOps finishes propagating to
        // ActivityTaskManager's BAL check a fraction of a second after the toggle flips.
        for (waitMs in longArrayOf(250L, 450L)) {
            delay(waitMs)
            if (RedCounterApp.isAppInForegroundFlow.value) break
            withContext(Dispatchers.Main.immediate) {
                launchReturnToMain(context, preferPendingIntent = true)
            }
        }
    }

    fun watchOverlayPermission(
        context: Context,
        onGranted: (() -> Unit)? = null,
    ) {
        val appContext = context.applicationContext
        if (isOverlayPermissionGranted(appContext)) return
        cancel()
        val opSignal = CompletableDeferred<Unit>()
        val appOps = runCatching {
            appContext.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
        }.getOrNull()
        val listener = AppOpsManager.OnOpChangedListener { op, packageName ->
            if (op == AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW &&
                (packageName == null || packageName == appContext.packageName) &&
                isOverlayPermissionGranted(appContext)
            ) {
                opSignal.complete(Unit)
            }
        }
        if (appOps != null) {
            val registered = runCatching {
                appOps.startWatchingMode(
                    AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
                    appContext.packageName,
                    listener,
                )
            }.isSuccess
            if (registered) {
                activeOpManager = appOps
                activeOpListener = listener
            }
        }

        activeWatchJob = scope.launch {
            try {
                val initiallySatisfied = isOverlayPermissionGranted(appContext)
                if (initiallySatisfied) return@launch
                val deadlineMs = System.currentTimeMillis() + MAX_WATCH_DURATION_MS
                while (isActive && System.currentTimeMillis() < deadlineMs) {
                    if (isOverlayPermissionGranted(appContext)) {
                        triggerReturnWithRetries(appContext, onGranted)
                        break
                    }
                    val signaled = withTimeoutOrNull(POLL_INTERVAL_MS) {
                        opSignal.await()
                        true
                    } ?: false
                    if (signaled && isOverlayPermissionGranted(appContext)) {
                        triggerReturnWithRetries(appContext, onGranted)
                        break
                    }
                }
            } finally {
                if (activeOpListener === listener) {
                    unregisterActiveOpListener()
                }
                if (activeWatchJob == coroutineContext[Job]) {
                    activeWatchJob = null
                }
            }
        }
    }

    fun watchUnusedAppRestrictions(
        context: Context,
        onDisabled: (() -> Unit)? = null,
    ) {
        val appContext = context.applicationContext
        startWatch(
            context = appContext,
            initialCheck = { SystemSettingsHelper.isUnusedAppRestrictionsDisabledSuspend(appContext) == true },
            pollCheck = { SystemSettingsHelper.isUnusedAppRestrictionsDisabledSuspend(appContext) == true },
            onSatisfied = onDisabled,
        )
    }

    fun watchBatteryOptimization(context: Context) {
        val appContext = context.applicationContext
        if (SystemSettingsHelper.isIgnoringBatteryOptimizations(appContext)) return
        startWatch(
            context = appContext,
            initialCheck = { SystemSettingsHelper.isIgnoringBatteryOptimizations(appContext) },
            pollCheck = { SystemSettingsHelper.isIgnoringBatteryOptimizations(appContext) },
            onSatisfied = null,
        )
    }

    fun watchUnrestrictedData(context: Context) {
        val appContext = context.applicationContext
        if (!SystemSettingsHelper.isBackgroundDataRestricted(appContext)) return
        startWatch(
            context = appContext,
            initialCheck = { !SystemSettingsHelper.isBackgroundDataRestricted(appContext) },
            pollCheck = { !SystemSettingsHelper.isBackgroundDataRestricted(appContext) },
            onSatisfied = null,
        )
    }

    fun watchAppDetailsSettings(context: Context) {
        val appContext = context.applicationContext
        cancel()
        activeWatchJob = scope.launch {
            try {
                val initOverlay = isOverlayPermissionGranted(appContext)
                val initBattery = SystemSettingsHelper.isIgnoringBatteryOptimizations(appContext)
                val initDataUnrestricted = !SystemSettingsHelper.isBackgroundDataRestricted(appContext)
                val initBgAllowed = !SystemSettingsHelper.isBackgroundRestricted(appContext)
                val initUnusedDisabled = SystemSettingsHelper.isUnusedAppRestrictionsDisabledSuspend(appContext)
                val deadlineMs = System.currentTimeMillis() + MAX_WATCH_DURATION_MS
                while (isActive && System.currentTimeMillis() < deadlineMs) {
                    delay(POLL_INTERVAL_MS)
                    val overlayJustGranted = shouldTriggerReturn(
                        initOverlay,
                        isOverlayPermissionGranted(appContext),
                    )
                    val batteryJustExempted = shouldTriggerReturn(
                        initBattery,
                        SystemSettingsHelper.isIgnoringBatteryOptimizations(appContext),
                    )
                    val dataJustUnrestricted = shouldTriggerReturn(
                        initDataUnrestricted,
                        !SystemSettingsHelper.isBackgroundDataRestricted(appContext),
                    )
                    val bgJustAllowed = shouldTriggerReturn(
                        initBgAllowed,
                        !SystemSettingsHelper.isBackgroundRestricted(appContext),
                    )
                    val unusedJustDisabled = initUnusedDisabled == false &&
                        SystemSettingsHelper.isUnusedAppRestrictionsDisabledSuspend(appContext) == true
                    if (overlayJustGranted || batteryJustExempted || dataJustUnrestricted || bgJustAllowed || unusedJustDisabled) {
                        triggerReturnWithRetries(appContext, onSatisfied = null)
                        break
                    }
                }
            } finally {
                if (activeWatchJob == coroutineContext[Job]) {
                    activeWatchJob = null
                }
            }
        }
    }

    private fun startWatch(
        context: Context,
        initialCheck: suspend () -> Boolean,
        pollCheck: suspend () -> Boolean,
        onSatisfied: (() -> Unit)?,
    ) {
        cancel()
        activeWatchJob = scope.launch {
            try {
                val initiallySatisfied = runCatching { initialCheck() }.getOrDefault(true)
                if (initiallySatisfied) return@launch
                val deadlineMs = System.currentTimeMillis() + MAX_WATCH_DURATION_MS
                while (isActive && System.currentTimeMillis() < deadlineMs) {
                    delay(POLL_INTERVAL_MS)
                    val nowSatisfied = runCatching { pollCheck() }.getOrDefault(false)
                    if (shouldTriggerReturn(wasSatisfied = initiallySatisfied, isNowSatisfied = nowSatisfied)) {
                        triggerReturnWithRetries(context, onSatisfied)
                        break
                    }
                }
            } finally {
                if (activeWatchJob == coroutineContext[Job]) {
                    activeWatchJob = null
                }
            }
        }
    }
}
