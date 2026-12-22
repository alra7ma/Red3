package com.example

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AppThemeMode
import com.example.model.CounterAccentPalette
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.notifications.AlarmAlertSoundPlayer
import com.example.ui.MonitorViewModel
import com.example.ui.RedCounterMonitorRoot
import com.example.ui.navigation.AppTab
import com.example.ui.navigation.VipNumbersLaunch
import com.example.ui.theme.RedCounterTheme
import com.example.util.InternalLaunchGuard
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_OPEN_VIP_PRESET = "extra_open_vip_preset"
        const val EXTRA_AUTO_START_VIP = "extra_auto_start_vip"
        const val EXTRA_VIP_TARGET_COUNT = "extra_vip_target_count"
        const val EXTRA_OPEN_TAB = "extra_open_tab"
        const val EXTRA_SELECT_COUNTER_KEY = "extra_select_counter_key"

        const val ACTION_SHORTCUT_VIP_RED = "com.example.action.SHORTCUT_VIP_RED"
        const val ACTION_SHORTCUT_EXPORT_BACKUP = "com.example.action.SHORTCUT_EXPORT_BACKUP"
    }

    private val pendingVipLaunch = MutableStateFlow<VipNumbersLaunch?>(null)
    private val pendingRequestedTab = MutableStateFlow<AppTab?>(null)
    private val pendingSelectedCounterKey = MutableStateFlow<String?>(null)
    private val pendingExportBackup = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        allowScreenshots()
        enableEdgeToEdge()
        handleIncomingIntent(intent)
        setContent {
            val viewModel: MonitorViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val useDarkTheme = when (state.prefs.themeMode) {
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK, AppThemeMode.OLED -> true
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !useDarkTheme
                    controller.isAppearanceLightNavigationBars = !useDarkTheme
                }
            }
            val activeCounter = state.counters.firstOrNull { it.key == state.prefs.activeCounterKey }
            val activeAccentColor = Color(
                activeCounter?.effectiveAccentColorArgb ?: CounterAccentPalette.CRIMSON_ARGB
            )
            RedCounterTheme(
                darkTheme = useDarkTheme,
                oledMode = state.prefs.themeMode == AppThemeMode.OLED,
                accentColor = activeAccentColor,
                themePalette = state.prefs.themePalette,
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    RedCounterMonitorRoot(
                        viewModel = viewModel,
                        pendingVipLaunch = pendingVipLaunch,
                        onClearPendingVipLaunch = { pendingVipLaunch.value = null },
                        pendingRequestedTab = pendingRequestedTab,
                        onClearPendingRequestedTab = { pendingRequestedTab.value = null },
                        pendingSelectedCounterKey = pendingSelectedCounterKey,
                        onClearPendingSelectedCounterKey = { pendingSelectedCounterKey.value = null },
                        pendingExportBackup = pendingExportBackup,
                        onClearPendingExportBackup = { pendingExportBackup.value = false },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        allowScreenshots()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun allowScreenshots() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(true)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN &&
            AlarmAlertSoundPlayer.isVolumeKey(event.keyCode) &&
            AlarmAlertSoundPlayer.isPlaying()
        ) {
            AlarmAlertSoundPlayer.stopActive()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun handleIncomingIntent(incoming: Intent?) {
        handleVipLaunchIntent(incoming)
        handleShortcutIntent(incoming)
        handleFloatingOverlayExtras(incoming)
    }

    private fun handleShortcutIntent(incoming: Intent?) {
        val action = incoming?.action ?: return
        val hasToken = InternalLaunchGuard.hasValidInternalToken(incoming)
        when (action) {
            ACTION_SHORTCUT_VIP_RED -> {
                incoming.action = null
                pendingVipLaunch.value = VipNumbersLaunch(
                    url = MonitorTarget.RED_URL,
                    title = "فودافون ريد",
                    preset = MonitorPreset.VODAFONE_RED,
                    autoStartOnOpen = hasToken,
                )
            }
            ACTION_SHORTCUT_EXPORT_BACKUP -> {
                incoming.action = null
                pendingExportBackup.value = true
            }
        }
    }

    private fun handleVipLaunchIntent(incoming: Intent?) {
        if (incoming == null) return
        val presetName = incoming.getStringExtra(EXTRA_OPEN_VIP_PRESET) ?: return
        val autoStart = incoming.getBooleanExtra(EXTRA_AUTO_START_VIP, true)
        val extraTargetCount = incoming.getLongExtra(EXTRA_VIP_TARGET_COUNT, -1L).takeIf { it > 0L }
        incoming.removeExtra(EXTRA_OPEN_VIP_PRESET)
        incoming.removeExtra(EXTRA_AUTO_START_VIP)
        incoming.removeExtra(EXTRA_VIP_TARGET_COUNT)
        if (!InternalLaunchGuard.hasValidInternalToken(incoming)) return
        val preset = runCatching { MonitorPreset.valueOf(presetName) }.getOrNull()
            ?: MonitorPreset.VODAFONE_RED
        val (url, title) = when (preset) {
            MonitorPreset.VODAFONE_FLEX -> MonitorTarget.FLEX_URL to "فودافون فليكس"
            else -> MonitorTarget.RED_URL to "فودافون ريد"
        }
        pendingVipLaunch.value = VipNumbersLaunch(
            url = url,
            title = title,
            preset = preset,
            targetCount = extraTargetCount,
            autoStartOnOpen = autoStart,
        )
    }

    private fun handleFloatingOverlayExtras(incoming: Intent?) {
        if (incoming == null) return
        val hasToken = InternalLaunchGuard.hasValidInternalToken(incoming)
        incoming.getStringExtra(EXTRA_OPEN_TAB)?.takeIf { it.isNotBlank() }?.let { tabName ->
            incoming.removeExtra(EXTRA_OPEN_TAB)
            if (hasToken) {
                runCatching { AppTab.valueOf(tabName) }.getOrNull()?.let { tab ->
                    pendingRequestedTab.value = tab
                }
            }
        }
        incoming.getStringExtra(EXTRA_SELECT_COUNTER_KEY)?.takeIf { it.isNotBlank() }?.let { key ->
            incoming.removeExtra(EXTRA_SELECT_COUNTER_KEY)
            if (hasToken) {
                pendingSelectedCounterKey.value = key
            }
        }
    }
}
