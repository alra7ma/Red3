package com.example.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.RedCounterApp
import com.example.model.FloatingOverlayConfig
import com.example.model.FloatingTapAction
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.notifications.NotificationHelper
import com.example.util.CountFormatter
import com.example.util.InternalLaunchGuard.attachInternalToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

class FloatingCounterOverlayService : Service() {

    companion object {
        private const val OVERLAY_NOTIFICATION_ID = 1002

        fun canDrawOverlays(context: Context): Boolean =
            Settings.canDrawOverlays(context)

        fun startIfPermitted(context: Context) {
            if (!canDrawOverlays(context)) return
            val intent = Intent(context, FloatingCounterOverlayService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, FloatingCounterOverlayService::class.java))
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var activeLongPressRunnable: Runnable? = null
    private var windowManager: WindowManager? = null
    private var rootView: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var bubbleBgDrawable: GradientDrawable? = null
    private var deltaBgDrawable: GradientDrawable? = null
    private var monitorToggleBgDrawable: GradientDrawable? = null
    private var statusDotView: View? = null
    private var textColumnView: LinearLayout? = null
    private var titleView: TextView? = null
    private var countView: TextView? = null
    private var deltaView: TextView? = null
    private var fallbackBadgeView: TextView? = null
    private var vipBtnView: TextView? = null
    private var refreshBtnView: TextView? = null
    private var monitorToggleBtnView: TextView? = null
    private var closeBtnView: TextView? = null

    @Volatile
    private var currentPreset: MonitorPreset? = MonitorPreset.VODAFONE_RED

    @Volatile
    private var currentKnownCount: Long? = null

    @Volatile
    private var currentTargetUrl: String = MonitorTarget.RED_URL

    @Volatile
    private var currentCounterTitle: String = "عداد الأرقام"

    @Volatile
    private var currentConfig: FloatingOverlayConfig = FloatingOverlayConfig()

    @Volatile
    private var currentIsMonitoringRunning: Boolean = false

    @Volatile
    private var currentCounterKey: String = MonitorTarget.KEY_RED

    private fun ensureForegroundOverlayNotification() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val app = application as? RedCounterApp
        app?.container?.notificationHelper?.createChannels()
        val notif = NotificationCompat.Builder(this, NotificationHelper.CHANNEL_STATUS_ID)
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("العداد العائم نشط على الشاشة")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                OVERLAY_NOTIFICATION_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(OVERLAY_NOTIFICATION_ID, notif)
        }
    }

    override fun onCreate() {
        super.onCreate()
        ensureForegroundOverlayNotification()
        if (!canDrawOverlays(this)) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        attachBubbleView()
        observeState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureForegroundOverlayNotification()
        if (!canDrawOverlays(this)) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (rootView == null) {
            attachBubbleView()
            observeState()
        }
        return START_STICKY
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        resources.displayMetrics,
    ).toInt()

    @SuppressLint("ClickableViewAccessibility")
    private fun attachBubbleView() {
        val densityBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(22).toFloat()
            setColor(Color.parseColor("#EE14161D"))
            setStroke(dp(1), Color.parseColor("#AAE60000"))
        }
        bubbleBgDrawable = densityBg

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = densityBg
            setPadding(dp(12), dp(8), dp(10), dp(8))
            elevation = dp(8).toFloat()
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        val dotBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#8A909E"))
        }
        val dot = View(this).apply {
            background = dotBg
        }
        container.addView(dot, LinearLayout.LayoutParams(dp(9), dp(9)).apply {
            marginEnd = dp(8)
        })
        statusDotView = dot

        val fallbackBadge = TextView(this).apply {
            text = "عائم"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            visibility = View.GONE
        }
        container.addView(
            fallbackBadge,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginEnd = dp(6)
            },
        )
        fallbackBadgeView = fallbackBadge

        val textColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
        }

        val labelTv = TextView(this).apply {
            text = "عداد الأرقام"
            setTextColor(Color.parseColor("#B8BECC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        textColumn.addView(labelTv)
        titleView = labelTv

        val numbersRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val valueTv = TextView(this).apply {
            text = "—"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        numbersRow.addView(valueTv)
        countView = valueTv

        val deltaBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(8).toFloat()
            setColor(Color.parseColor("#2600E676"))
        }
        deltaBgDrawable = deltaBg
        val deltaTv = TextView(this).apply {
            text = ""
            visibility = View.GONE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(dp(6), dp(2), dp(6), dp(2))
            background = deltaBg
        }
        numbersRow.addView(
            deltaTv,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginStart = dp(6)
            },
        )
        deltaView = deltaTv

        textColumn.addView(numbersRow)
        container.addView(
            textColumn,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginEnd = dp(10)
            },
        )
        textColumnView = textColumn

        val monitorToggleBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#16A34A"))
        }
        monitorToggleBgDrawable = monitorToggleBg
        val monitorToggleBtn = TextView(this).apply {
            text = "▶"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = monitorToggleBg
            contentDescription = "تشغيل أو إيقاف المراقبة"
            visibility = View.GONE
            setOnClickListener { toggleMonitoringFromBubble() }
        }
        container.addView(
            monitorToggleBtn,
            LinearLayout.LayoutParams(dp(48), dp(48)).apply {
                marginEnd = dp(6)
            },
        )
        monitorToggleBtnView = monitorToggleBtn

        val vipBtn = TextView(this).apply {
            text = "⚡ فرز"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            minWidth = dp(48)
            setPadding(dp(12), 0, dp(12), 0)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(Color.parseColor("#2563EB"))
            }
            contentDescription = "فرز الأرقام المميزة"
            setOnClickListener { launchVipFromBubble() }
        }
        container.addView(
            vipBtn,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(48),
            ).apply {
                marginEnd = dp(6)
            },
        )
        vipBtnView = vipBtn

        val refreshBtn = TextView(this).apply {
            text = "↻"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#2A2F3D"))
            }
            contentDescription = "فحص فوري"
            setOnClickListener { triggerQuickCheck() }
        }
        container.addView(
            refreshBtn,
            LinearLayout.LayoutParams(dp(48), dp(48)).apply {
                marginEnd = dp(6)
            },
        )
        refreshBtnView = refreshBtn

        val closeBtn = TextView(this).apply {
            text = "✕"
            setTextColor(Color.parseColor("#FF8A80"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#2A2024"))
            }
            contentDescription = "إغلاق العداد العائم"
            setOnClickListener { dismissOverlayFromBubble() }
        }
        container.addView(closeBtn, LinearLayout.LayoutParams(dp(48), dp(48)))
        closeBtnView = closeBtn

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(120)
        }

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        val longPressTimeoutMs = ViewConfiguration.getLongPressTimeout().toLong()
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false
        var longPressTriggered = false
        val longPressRunnable = Runnable {
            if (!moved) {
                longPressTriggered = true
                container.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                executeBubbleAction(currentConfig.longPressAction)
            }
        }
        activeLongPressRunnable = longPressRunnable

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    longPressTriggered = false
                    mainHandler.removeCallbacks(longPressRunnable)
                    mainHandler.postDelayed(longPressRunnable, longPressTimeoutMs)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                        moved = true
                        mainHandler.removeCallbacks(longPressRunnable)
                    }
                    if (!longPressTriggered) {
                        val dm = resources.displayMetrics
                        val maxX = (dm.widthPixels - container.width.coerceAtLeast(dp(64))).coerceAtLeast(0)
                        val maxY = (dm.heightPixels - container.height.coerceAtLeast(dp(48))).coerceAtLeast(0)
                        params.x = (initialX + dx).coerceIn(0, maxX)
                        params.y = (initialY + dy).coerceIn(0, maxY)
                        runCatching { windowManager?.updateViewLayout(container, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    if (!moved && !longPressTriggered) {
                        executeBubbleAction(currentConfig.primaryTapAction)
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    true
                }
                else -> false
            }
        }

        rootView = container
        layoutParams = params
        runCatching { windowManager?.addView(container, params) }
            .onFailure { stopSelf() }
    }

    private fun observeState() {
        val app = application as? RedCounterApp ?: return
        val repo = app.container.repository
        scope.launch {
            combine(
                repo.preferencesFlow,
                repo.runtimeState,
                repo.countersFlow,
            ) { prefs, runtime, counters ->
                Triple(prefs, runtime, counters)
            }.collect { (prefs, runtime, counters) ->
                if (!prefs.floatingOverlayEnabled) {
                    stopSelf()
                    return@collect
                }
                val config = prefs.floatingOverlayConfig
                currentConfig = config

                val displayCounter = config.pinnedCounterKey
                    .takeIf { it.isNotBlank() }
                    ?.let { key -> counters.firstOrNull { it.key == key } }
                    ?: counters.firstOrNull { it.key == prefs.activeCounterKey }

                val resolvedPreset = displayCounter?.preset ?: prefs.monitorPreset
                currentPreset = when (resolvedPreset) {
                    MonitorPreset.VODAFONE_FLEX -> MonitorPreset.VODAFONE_FLEX
                    MonitorPreset.VODAFONE_RED -> MonitorPreset.VODAFONE_RED
                    MonitorPreset.CUSTOM -> null
                }
                currentTargetUrl = displayCounter?.url ?: prefs.effectiveTargetUrl
                val shortLabel = displayCounter?.shortTitle ?: prefs.activeCounterName
                currentCounterTitle = displayCounter?.title ?: prefs.activeCounterName

                val resolvedCount = displayCounter?.stats?.lastKnownCount
                    ?: if (config.pinnedCounterKey.isBlank()) prefs.lastKnownCount else null
                val resolvedDelta = displayCounter?.stats?.lastDelta
                    ?: if (config.pinnedCounterKey.isBlank()) prefs.lastDelta else 0L
                currentKnownCount = resolvedCount

                val targetKey = displayCounter?.key ?: prefs.activeCounterKey
                currentCounterKey = targetKey
                val isRunning = displayCounter?.isMonitoringEnabled ?: prefs.isMonitoringEnabled
                val isCheckingNow = runtime.isCounterChecking(targetKey)
                currentIsMonitoringRunning = isRunning

                val accentArgb = displayCounter?.effectiveAccentColorArgb ?: 0xFFE60000L
                val borderArgb = (accentArgb.toInt() and 0x00FFFFFF) or 0xAA000000.toInt()
                bubbleBgDrawable?.setStroke(dp(1), borderArgb)

                // Visibility of elements per user customization
                statusDotView?.visibility = if (config.showStatusDot) View.VISIBLE else View.GONE
                titleView?.visibility = if (config.showCounterName) View.VISIBLE else View.GONE
                countView?.visibility = if (config.showCountValue) View.VISIBLE else View.GONE

                titleView?.text = if (isCheckingNow) "$shortLabel • جاري الفحص…" else shortLabel
                val countFormatted = resolvedCount?.let { CountFormatter.formatCount(it) } ?: "—"
                countView?.let { cv ->
                    cv.text = countFormatted
                    val spSize = when {
                        countFormatted.length >= 13 -> 13f
                        countFormatted.length >= 10 -> 15f
                        else -> 18f
                    }
                    cv.setTextSize(TypedValue.COMPLEX_UNIT_SP, spSize)
                }

                val dotDrawable = statusDotView?.background as? GradientDrawable
                dotDrawable?.setColor(
                    when {
                        isCheckingNow -> Color.parseColor("#FFB300")
                        isRunning -> Color.parseColor("#00E676")
                        else -> Color.parseColor("#8A909E")
                    }
                )

                val deltaTv = deltaView
                val shouldShowDelta = config.showDeltaChip && resolvedDelta != 0L && resolvedCount != null
                if (deltaTv != null && shouldShowDelta) {
                    deltaTv.visibility = View.VISIBLE
                    deltaTv.text = CountFormatter.formatDelta(resolvedDelta)
                    val isUp = resolvedDelta > 0L
                    deltaTv.setTextColor(
                        Color.parseColor(if (isUp) "#00E676" else "#FFB300")
                    )
                    deltaBgDrawable?.setColor(
                        Color.parseColor(if (isUp) "#2600E676" else "#26FFB300")
                    )
                } else {
                    deltaTv?.visibility = View.GONE
                }

                val showTextColumn = config.showCounterName || config.showCountValue || shouldShowDelta
                textColumnView?.visibility = if (showTextColumn) View.VISIBLE else View.GONE

                val showVipForCounter = config.showVipButton && currentPreset != null
                vipBtnView?.visibility = if (showVipForCounter) View.VISIBLE else View.GONE
                refreshBtnView?.visibility = if (config.showRefreshButton) View.VISIBLE else View.GONE
                closeBtnView?.visibility = if (config.showCloseButton) View.VISIBLE else View.GONE

                monitorToggleBtnView?.let { btn ->
                    btn.visibility = if (config.showMonitorToggleButton) View.VISIBLE else View.GONE
                    btn.text = if (isRunning) "⏸" else "▶"
                    monitorToggleBgDrawable?.setColor(
                        Color.parseColor(if (isRunning) "#D97706" else "#16A34A")
                    )
                }

                val hasAnyMainContent = showTextColumn ||
                    showVipForCounter ||
                    config.showRefreshButton ||
                    config.showMonitorToggleButton ||
                    config.showCloseButton
                fallbackBadgeView?.visibility = if (!hasAnyMainContent) View.VISIBLE else View.GONE
            }
        }
    }

    private fun executeBubbleAction(action: FloatingTapAction) {
        when (action) {
            FloatingTapAction.OPEN_APP -> openMainApp()
            FloatingTapAction.CHECK_NOW -> triggerQuickCheck()
            FloatingTapAction.TOGGLE_MONITORING -> toggleMonitoringFromBubble()
            FloatingTapAction.OPEN_VIP -> launchVipFromBubble()
            FloatingTapAction.OPEN_LIVE_PAGE -> openLivePageFromBubble()
        }
    }

    private fun openMainApp() {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        runCatching { startActivity(openIntent) }
    }

    private fun openLivePageFromBubble() {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            attachInternalToken()
            putExtra(MainActivity.EXTRA_OPEN_TAB, "LIVE_PAGE")
        }
        runCatching { startActivity(openIntent) }
    }

    private fun launchVipFromBubble() {
        val preset = currentPreset ?: run {
            openLivePageFromBubble()
            return
        }
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            attachInternalToken()
            putExtra(MainActivity.EXTRA_OPEN_VIP_PRESET, preset.name)
            putExtra(MainActivity.EXTRA_AUTO_START_VIP, true)
            currentKnownCount?.takeIf { it > 0L }?.let { count ->
                putExtra(MainActivity.EXTRA_VIP_TARGET_COUNT, count)
            }
        }
        runCatching { startActivity(intent) }
    }

    private fun triggerQuickCheck() {
        val app = application as? RedCounterApp ?: return
        val repo = app.container.repository
        val targetKey = currentCounterKey
        scope.launch {
            val prefs = repo.preferencesFlow.first()
            if (repo.runtimeState.value.isServiceRunning) {
                RedMonitorService.triggerImmediateCheck(
                    applicationContext,
                    prefs.showPersistentNotification,
                    counterKey = targetKey,
                )
            } else {
                repo.performCounterCheck(targetCounterKey = targetKey)
            }
        }
    }

    private fun toggleMonitoringFromBubble() {
        val app = application as? RedCounterApp ?: return
        val repo = app.container.repository
        val targetKey = currentCounterKey
        scope.launch {
            val prefs = repo.preferencesFlow.first()
            val counters = repo.countersFlow.first()
            val targetCounter = counters.firstOrNull { it.key == targetKey }
            val isActive = targetCounter?.isMonitoringEnabled ?: prefs.isMonitoringEnabled
            if (isActive) {
                repo.setCounterMonitoringEnabled(targetKey, false)
                val remaining = repo.getCountersSnapshot().filter { it.isMonitoringEnabled }
                if (remaining.isEmpty()) {
                    repo.setServiceRunning(false)
                    RedMonitorService.cancelWatchdog(applicationContext)
                    RedMonitorService.stop(applicationContext)
                    app.container.notificationHelper.cancelServiceStatusNotification()
                } else {
                    RedMonitorService.stopCounter(
                        applicationContext,
                        targetKey,
                        prefs.showPersistentNotification,
                    )
                    app.container.notificationHelper.cancelCounterStatusNotification(targetKey)
                }
            } else {
                repo.setCounterMonitoringEnabled(targetKey, true)
                repo.setServiceRunning(true)
                RedMonitorService.start(
                    applicationContext,
                    prefs.showPersistentNotification,
                    counterKey = targetKey,
                )
            }
        }
    }

    private fun dismissOverlayFromBubble() {
        val app = application as? RedCounterApp
        scope.launch {
            app?.container?.repository?.setFloatingOverlayEnabled(false)
            stopSelf()
        }
    }

    override fun onDestroy() {
        activeLongPressRunnable?.let { mainHandler.removeCallbacks(it) }
        activeLongPressRunnable = null
        scope.cancel()
        rootView?.let { view ->
            runCatching { windowManager?.removeView(view) }
        }
        rootView = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
