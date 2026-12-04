package com.example.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.example.MainActivity
import com.example.RedCounterApp
import com.example.model.MonitorPreset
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
        fun canDrawOverlays(context: Context): Boolean =
            Settings.canDrawOverlays(context)

        fun startIfPermitted(context: Context) {
            if (!canDrawOverlays(context)) return
            runCatching {
                context.startService(Intent(context, FloatingCounterOverlayService::class.java))
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, FloatingCounterOverlayService::class.java))
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowManager: WindowManager? = null
    private var rootView: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var bubbleBgDrawable: GradientDrawable? = null
    private var statusDotView: View? = null
    private var titleView: TextView? = null
    private var countView: TextView? = null
    private var deltaView: TextView? = null

    @Volatile
    private var currentPreset: MonitorPreset = MonitorPreset.VODAFONE_RED

    @Volatile
    private var currentKnownCount: Long? = null

    override fun onCreate() {
        super.onCreate()
        if (!canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        attachBubbleView()
        observeState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!canDrawOverlays(this)) {
            stopSelf()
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

        val deltaTv = TextView(this).apply {
            text = ""
            visibility = View.GONE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(dp(6), dp(2), dp(6), dp(2))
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
        container.addView(textColumn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            marginEnd = dp(10)
        })

        val vipBtn = TextView(this).apply {
            text = "⚡ فرز"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(9), 0, dp(9), 0)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(15).toFloat()
                setColor(Color.parseColor("#2563EB"))
            }
            contentDescription = "فرز الأرقام المميزة"
            setOnClickListener { launchVipFromBubble() }
        }
        container.addView(vipBtn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            dp(30),
        ).apply {
            marginEnd = dp(6)
        })

        val refreshBtn = TextView(this).apply {
            text = "↻"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#2A2F3D"))
            }
            contentDescription = "فحص فوري"
            setOnClickListener { triggerQuickCheck() }
        }
        container.addView(refreshBtn, LinearLayout.LayoutParams(dp(30), dp(30)).apply {
            marginEnd = dp(6)
        })

        val closeBtn = TextView(this).apply {
            text = "✕"
            setTextColor(Color.parseColor("#FF8A80"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#2A2024"))
            }
            setOnClickListener { dismissOverlayFromBubble() }
        }
        container.addView(closeBtn, LinearLayout.LayoutParams(dp(28), dp(28)))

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

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var moved = false

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    params.x = initialX + dx
                    params.y = initialY + dy
                    runCatching { windowManager?.updateViewLayout(container, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val openIntent = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        runCatching { startActivity(openIntent) }
                    }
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
                val activeCounter = counters.firstOrNull { it.key == prefs.activeCounterKey }
                currentPreset = if (prefs.monitorPreset == MonitorPreset.VODAFONE_FLEX) {
                    MonitorPreset.VODAFONE_FLEX
                } else {
                    MonitorPreset.VODAFONE_RED
                }
                currentKnownCount = prefs.lastKnownCount
                val shortLabel = activeCounter?.shortTitle ?: prefs.activeCounterName
                val isRunning = runtime.isServiceRunning || prefs.isMonitoringEnabled

                val accentArgb = activeCounter?.effectiveAccentColorArgb ?: 0xFFE60000L
                val borderArgb = (accentArgb.toInt() and 0x00FFFFFF) or 0xAA000000.toInt()
                bubbleBgDrawable?.setStroke(dp(1), borderArgb)

                titleView?.text = if (runtime.isCheckingNow) "$shortLabel • جاري الفحص…" else shortLabel
                val countFormatted = prefs.lastKnownCount?.let { CountFormatter.formatCount(it) } ?: "—"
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
                        runtime.isCheckingNow -> Color.parseColor("#FFB300")
                        isRunning -> Color.parseColor("#00E676")
                        else -> Color.parseColor("#8A909E")
                    }
                )

                val d = prefs.lastDelta
                val deltaTv = deltaView
                if (deltaTv != null && d != 0L && prefs.lastKnownCount != null) {
                    deltaTv.visibility = View.VISIBLE
                    deltaTv.text = CountFormatter.formatDelta(d)
                    val isUp = d > 0L
                    deltaTv.setTextColor(
                        Color.parseColor(if (isUp) "#00E676" else "#FFB300")
                    )
                    deltaTv.background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(8).toFloat()
                        setColor(Color.parseColor(if (isUp) "#2600E676" else "#26FFB300"))
                    }
                } else {
                    deltaTv?.visibility = View.GONE
                }
            }
        }
    }

    private fun launchVipFromBubble() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_VIP_PRESET, currentPreset.name)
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
        scope.launch {
            val prefs = repo.preferencesFlow.first()
            if (repo.runtimeState.value.isServiceRunning) {
                RedMonitorService.triggerImmediateCheck(applicationContext, prefs.showPersistentNotification)
            } else {
                repo.performCounterCheck()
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
        scope.cancel()
        rootView?.let { view ->
            runCatching { windowManager?.removeView(view) }
        }
        rootView = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
