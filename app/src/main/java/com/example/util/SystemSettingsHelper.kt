package com.example.util

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.PackageManagerCompat
import androidx.core.content.UnusedAppRestrictionsConstants
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume

object SystemSettingsHelper {

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun isBackgroundDataUnrestricted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        return cm.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_WHITELISTED
    }

    fun isBackgroundDataRestricted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        return cm.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
    }

    fun isBackgroundRestricted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            ?: return false
        return am.isBackgroundRestricted
    }

    fun checkUnusedAppRestrictionsDisabled(
        context: Context,
        onResult: (isDisabled: Boolean, isSupported: Boolean) -> Unit,
    ) {
        val appContext = context.applicationContext
        val future = runCatching {
            PackageManagerCompat.getUnusedAppRestrictionsStatus(appContext)
        }.getOrElse {
            onResult(true, Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
            return
        }
        runCatching {
            future.addListener(
                {
                    val status = runCatching { future.get() }
                        .getOrDefault(UnusedAppRestrictionsConstants.ERROR)
                    when (status) {
                        UnusedAppRestrictionsConstants.DISABLED ->
                            onResult(true, true)

                        UnusedAppRestrictionsConstants.API_30_BACKPORT,
                        UnusedAppRestrictionsConstants.API_30,
                        UnusedAppRestrictionsConstants.API_31 ->
                            onResult(false, true)

                        UnusedAppRestrictionsConstants.FEATURE_NOT_AVAILABLE ->
                            onResult(true, false)

                        else ->
                            onResult(true, Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                    }
                },
                ContextCompat.getMainExecutor(appContext),
            )
        }.onFailure {
            onResult(true, Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
        }
    }

    suspend fun isUnusedAppRestrictionsDisabledSuspend(context: Context): Boolean? =
        suspendCancellableCoroutine { cont ->
            val appContext = context.applicationContext
            val future = runCatching {
                PackageManagerCompat.getUnusedAppRestrictionsStatus(appContext)
            }.getOrElse {
                if (cont.isActive) cont.resume(null)
                return@suspendCancellableCoroutine
            }
            runCatching {
                future.addListener(
                    {
                        if (!cont.isActive) return@addListener
                        val status = runCatching { future.get() }
                            .getOrDefault(UnusedAppRestrictionsConstants.ERROR)
                        val disabled: Boolean? = when (status) {
                            UnusedAppRestrictionsConstants.DISABLED -> true
                            UnusedAppRestrictionsConstants.API_30_BACKPORT,
                            UnusedAppRestrictionsConstants.API_30,
                            UnusedAppRestrictionsConstants.API_31 -> false
                            else -> null
                        }
                        cont.resume(disabled)
                    },
                    ContextCompat.getMainExecutor(appContext),
                )
            }.onFailure {
                if (cont.isActive) cont.resume(null)
            }
        }

    fun requestBatteryOptimizationExemption(context: Context): Boolean {
        val directIntent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}"),
        )
        val fallbackIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        val launched = runCatching { context.startActivity(directIntent) }.isSuccess ||
            runCatching { context.startActivity(fallbackIntent) }.isSuccess
        if (launched) {
            PermissionReturnWatcher.watchBatteryOptimization(context)
        }
        return launched
    }

    fun openUnrestrictedDataSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Intent(
                Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            )
        } else {
            Intent(Settings.ACTION_WIRELESS_SETTINGS)
        }
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        val launched = runCatching { context.startActivity(intent) }.isSuccess ||
            runCatching { context.startActivity(fallback) }.isSuccess
        if (launched) {
            PermissionReturnWatcher.watchUnrestrictedData(context)
        }
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        val fallback = Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS).apply {
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        val launched = runCatching { context.startActivity(intent) }.isSuccess ||
            runCatching { context.startActivity(fallback) }.isSuccess
        if (launched) {
            PermissionReturnWatcher.watchAppDetailsSettings(context)
        }
    }

    fun openUnusedAppRestrictionsSettings(context: Context): Boolean {
        val needsNewTask = context !is android.app.Activity
        val candidates = buildList {
            runCatching {
                IntentCompat.createManageUnusedAppRestrictionsIntent(context, context.packageName)
            }.getOrNull()?.let { add(it) }
            add(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
            )
            add(Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS))
        }
        for (intent in candidates) {
            if (needsNewTask) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(intent) }.isSuccess) {
                PermissionReturnWatcher.watchUnusedAppRestrictions(context)
                return true
            }
        }
        return false
    }

    fun buildOverlayPermissionIntents(
        packageName: String,
        manufacturer: String = Build.MANUFACTURER.orEmpty(),
        appUid: Int? = null,
    ): List<Intent> {
        val packageUri = Uri.parse("package:$packageName")
        val normalizedMfr = manufacturer.lowercase(Locale.ROOT)
        val intents = mutableListOf<Intent>()
        val fragmentArgs = Bundle().apply {
            putString("package", packageName)
            putString(":settings:fragment_args_key", packageName)
            if (appUid != null && appUid > 0) {
                putInt("uid", appUid)
            }
        }

        if (normalizedMfr.contains("xiaomi") ||
            normalizedMfr.contains("redmi") ||
            normalizedMfr.contains("poco")
        ) {
            intents += Intent("miui.intent.action.APP_PERM_EDITOR").apply {
                setClassName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.permissions.PermissionsEditorActivity",
                )
                putExtra("extra_pkgname", packageName)
            }
        }

        // Direct per-app overlay details screen (succeeds on ROMs/versions that permit launching it directly)
        intents += Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri).apply {
            setClassName(
                "com.android.settings",
                "com.android.settings.Settings\$AppDrawOverlaySettingsActivity",
            )
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            putExtra(":settings:fragment_args_key", packageName)
            putExtra(":settings:show_fragment_args", Bundle(fragmentArgs))
        }

        // Direct package URI + standard Settings fragment extras (works on API < 30 and OEMs honoring them)
        intents += Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            putExtra(":settings:fragment_args_key", packageName)
            putExtra(":settings:show_fragment_args", Bundle(fragmentArgs))
        }

        intents += Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri)
        intents += Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
        intents += Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)

        return intents
    }

    fun launchOverlayPermissionSettings(
        context: Context,
        launchWithResult: (Intent) -> Unit,
    ): Boolean {
        val intents = buildOverlayPermissionIntents(
            packageName = context.packageName,
            appUid = runCatching { context.applicationInfo.uid }.getOrNull(),
        )
        for (intent in intents) {
            if (runCatching { launchWithResult(intent) }.isSuccess) {
                return true
            }
        }
        return false
    }

    fun readUriDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull() ?: uri.lastPathSegment
    }

    fun readUriUtf8Text(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            stream.bufferedReader(Charsets.UTF_8).readText()
        }
    }.getOrNull()

    fun loadBackupFilesFromUris(context: Context, uris: List<Uri>): List<Pair<String, String>> =
        uris.mapIndexedNotNull { idx, uri ->
            val name = readUriDisplayName(context, uri) ?: "backup_${idx + 1}.json"
            val json = readUriUtf8Text(context, uri)
            if (json != null) name to json else null
        }
}
