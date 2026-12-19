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
import com.example.model.MonitorTarget
import com.example.notifications.NotificationHelper
import com.example.util.CountFormatter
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

    private var statusDotView: View? = null
    private var countView: TextView? = null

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

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = densityBg
            setPadding(dp(12), dp(6), dp(6), dp(6))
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
        container.addView(
            dot,
            LinearLayout.LayoutParams(dp(9), dp(9)).apply {
                marginEnd = dp(8)
            },
        )
        statusDotView = dot

        val valueTv = TextView(this).apply {
            text = "—"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            maxLines = 1
        }
        container.addView(
            valueTv,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginEnd = dp(10)
            },
        )
        countView = valueTv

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
                openMainApp()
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
                        triggerQuickCheck()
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
                val redCounter = counters.firstOrNull { it.key == MonitorTarget.KEY_RED }
                val resolvedCount = redCounter?.stats?.lastKnownCount
                    ?: if (prefs.activeCounterKey == MonitorTarget.KEY_RED) prefs.lastKnownCount else null
                val isRunning = redCounter?.isMonitoringEnabled
                    ?: (prefs.activeCounterKey == MonitorTarget.KEY_RED && prefs.isMonitoringEnabled)
                val isCheckingNow = runtime.isCounterChecking(MonitorTarget.KEY_RED)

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
            }
        }
    }

    private fun openMainApp() {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        runCatching { startActivity(openIntent) }
    }

    private fun triggerQuickCheck() {
        val app = application as? RedCounterApp ?: return
        val repo = app.container.repository
        scope.launch {
            val prefs = repo.preferencesFlow.first()
            if (repo.runtimeState.value.isServiceRunning) {
                RedMonitorService.triggerImmediateCheck(
                    applicationContext,
                    prefs.showPersistentNotification,
                    counterKey = MonitorTarget.KEY_RED,
                )
            } else {
                repo.performCounterCheck(targetCounterKey = MonitorTarget.KEY_RED)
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
