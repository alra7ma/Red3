package com.example.util

import android.content.Context
import android.content.Intent
import com.example.MainActivity
import com.example.service.FloatingCounterOverlayService
import com.example.ui.navigation.AppTab
import com.example.util.InternalLaunchGuard.attachInternalToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Watches system permission/restriction toggles (overlay, unused app restrictions,
 * battery optimization, unrestricted background data) while the user is in Android System Settings
 * and immediately returns the app to the main Dashboard screen the instant the setting is enabled.
 */
object PermissionReturnWatcher {

    private const val POLL_INTERVAL_MS = 250L
    private const val MAX_WATCH_DURATION_MS = 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var activeWatchJob: Job? = null

    internal fun shouldTriggerReturn(wasSatisfied: Boolean, isNowSatisfied: Boolean): Boolean =
        !wasSatisfied && isNowSatisfied

    internal fun buildReturnToMainIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT,
            )
            attachInternalToken()
            putExtra(MainActivity.EXTRA_OPEN_TAB, AppTab.DASHBOARD.name)
        }

    fun cancel() {
        activeWatchJob?.cancel()
        activeWatchJob = null
    }

    fun watchOverlayPermission(
        context: Context,
        onGranted: (() -> Unit)? = null,
    ) {
        val appContext = context.applicationContext
        if (FloatingCounterOverlayService.canDrawOverlays(appContext)) return
        startWatch(
            context = appContext,
            initialCheck = { FloatingCounterOverlayService.canDrawOverlays(appContext) },
            pollCheck = { FloatingCounterOverlayService.canDrawOverlays(appContext) },
            onSatisfied = onGranted,
        )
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
            val initOverlay = FloatingCounterOverlayService.canDrawOverlays(appContext)
            val initBattery = SystemSettingsHelper.isIgnoringBatteryOptimizations(appContext)
            val initDataUnrestricted = !SystemSettingsHelper.isBackgroundDataRestricted(appContext)
            val initBgAllowed = !SystemSettingsHelper.isBackgroundRestricted(appContext)
            val initUnusedDisabled = SystemSettingsHelper.isUnusedAppRestrictionsDisabledSuspend(appContext)
            val deadlineMs = System.currentTimeMillis() + MAX_WATCH_DURATION_MS
            while (isActive && System.currentTimeMillis() < deadlineMs) {
                delay(POLL_INTERVAL_MS)
                val overlayJustGranted = shouldTriggerReturn(
                    initOverlay,
                    FloatingCounterOverlayService.canDrawOverlays(appContext),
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
                    withContext(Dispatchers.Main.immediate) {
                        runCatching { appContext.startActivity(buildReturnToMainIntent(appContext)) }
                    }
                    break
                }
            }
            if (activeWatchJob == coroutineContext[Job]) {
                activeWatchJob = null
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
            val initiallySatisfied = runCatching { initialCheck() }.getOrDefault(true)
            if (initiallySatisfied) return@launch
            val deadlineMs = System.currentTimeMillis() + MAX_WATCH_DURATION_MS
            while (isActive && System.currentTimeMillis() < deadlineMs) {
                delay(POLL_INTERVAL_MS)
                val nowSatisfied = runCatching { pollCheck() }.getOrDefault(false)
                if (shouldTriggerReturn(wasSatisfied = initiallySatisfied, isNowSatisfied = nowSatisfied)) {
                    withContext(Dispatchers.Main.immediate) {
                        onSatisfied?.invoke()
                        runCatching { context.startActivity(buildReturnToMainIntent(context)) }
                    }
                    break
                }
            }
            if (activeWatchJob == coroutineContext[Job]) {
                activeWatchJob = null
            }
        }
    }
}
