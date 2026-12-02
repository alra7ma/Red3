package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.RedCounterApp
import com.example.data.local.MonitorSnapshotEntity
import com.example.model.ChangeDirection
import com.example.model.MonitorPreferences
import com.example.model.MonitorPreset
import com.example.util.CountFormatter
import com.example.util.TimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object CounterWidgetUpdater {

    private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun enqueueRefresh(context: Context, isCheckingOverride: Boolean? = null) {
        val appContext = context.applicationContext
        widgetScope.launch {
            runCatching {
                refreshAll(appContext, isCheckingOverride)
            }
        }
    }

    suspend fun refreshAll(context: Context, isCheckingOverride: Boolean? = null) {
        val app = context.applicationContext as? RedCounterApp ?: return
        val manager = AppWidgetManager.getInstance(app) ?: return

        val compactIds = manager.getAppWidgetIds(
            ComponentName(app, CounterCompactWidgetProvider::class.java),
        )
        val largeIds = manager.getAppWidgetIds(
            ComponentName(app, CounterLargeWidgetProvider::class.java),
        )
        val xlargeIds = manager.getAppWidgetIds(
            ComponentName(app, CounterExtraLargeWidgetProvider::class.java),
        )

        if (compactIds.isEmpty() && largeIds.isEmpty() && xlargeIds.isEmpty()) return

        val repo = app.container.repository
        val prefs = repo.preferencesFlow.first()
        val runtime = repo.runtimeState.value
        val isChecking = isCheckingOverride ?: runtime.isCheckingNow
        val isMonitoringActive = prefs.isMonitoringEnabled || runtime.isServiceRunning
        val recentSnapshots = if (xlargeIds.isNotEmpty()) {
            repo.getRecentSnapshotsForWidget(prefs.activeCounterKey)
        } else {
            emptyList()
        }

        if (compactIds.isNotEmpty()) {
            val views = buildCompactViews(app, prefs, isMonitoringActive, isChecking)
            manager.updateAppWidget(compactIds, views)
        }
        if (largeIds.isNotEmpty()) {
            val views = buildLargeViews(app, prefs, isMonitoringActive, isChecking)
            manager.updateAppWidget(largeIds, views)
        }
        if (xlargeIds.isNotEmpty()) {
            val views = buildXLargeViews(app, prefs, isMonitoringActive, isChecking, recentSnapshots)
            manager.updateAppWidget(xlargeIds, views)
        }
    }

    private fun buildCompactViews(
        context: Context,
        prefs: MonitorPreferences,
        isMonitoringActive: Boolean,
        isChecking: Boolean,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_counter_compact)
        bindCommonHeaderAndHero(context, views, prefs, isMonitoringActive, isChecking)
        views.setTextViewText(
            R.id.widget_last_time,
            prefs.lastCheckTimestampMs?.let { "آخر فحص: ${TimeFormatter.formatTime12h(it)}" }
                ?: "آخر فحص: —",
        )
        views.setTextViewText(
            R.id.widget_btn_check,
            if (isChecking) "يفحص…" else "فحص",
        )
        views.setTextViewText(
            R.id.widget_btn_toggle,
            if (isMonitoringActive) "إيقاف" else "تشغيل",
        )
        views.setOnClickPendingIntent(R.id.widget_btn_check, actionPendingIntent(context, WidgetActionReceiver.ACTION_CHECK_NOW, 101))
        views.setOnClickPendingIntent(R.id.widget_btn_toggle, actionPendingIntent(context, WidgetActionReceiver.ACTION_TOGGLE_MONITORING, 102))
        return views
    }

    private fun buildLargeViews(
        context: Context,
        prefs: MonitorPreferences,
        isMonitoringActive: Boolean,
        isChecking: Boolean,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_counter_large)
        bindCommonHeaderAndHero(context, views, prefs, isMonitoringActive, isChecking)
        views.setTextViewText(
            R.id.widget_last_time,
            prefs.lastCheckTimestampMs?.let { TimeFormatter.formatTime12h(it) } ?: "—",
        )
        val maxText = prefs.maxObservedCount?.let { CountFormatter.formatCount(it) } ?: "—"
        val minText = prefs.minObservedCount?.let { CountFormatter.formatCount(it) } ?: "—"
        views.setTextViewText(R.id.widget_stat_max, maxText)
        views.setTextViewText(R.id.widget_stat_min, minText)
        views.setTextViewTextSize(R.id.widget_stat_max, TypedValue.COMPLEX_UNIT_SP, if (maxText.length >= 10) 11.5f else 15f)
        views.setTextViewTextSize(R.id.widget_stat_min, TypedValue.COMPLEX_UNIT_SP, if (minText.length >= 10) 11.5f else 15f)
        views.setTextViewText(
            R.id.widget_btn_check,
            if (isChecking) "يفحص…" else "فحص الآن",
        )
        views.setTextViewText(
            R.id.widget_btn_toggle,
            if (isMonitoringActive) "إيقاف" else "تشغيل",
        )
        views.setOnClickPendingIntent(R.id.widget_btn_check, actionPendingIntent(context, WidgetActionReceiver.ACTION_CHECK_NOW, 201))
        views.setOnClickPendingIntent(R.id.widget_btn_toggle, actionPendingIntent(context, WidgetActionReceiver.ACTION_TOGGLE_MONITORING, 202))
        views.setOnClickPendingIntent(R.id.widget_btn_switch, actionPendingIntent(context, WidgetActionReceiver.ACTION_CYCLE_PRESET, 203))
        return views
    }

    private fun buildXLargeViews(
        context: Context,
        prefs: MonitorPreferences,
        isMonitoringActive: Boolean,
        isChecking: Boolean,
        recentSnapshots: List<MonitorSnapshotEntity>,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_counter_xlarge)
        bindCommonHeaderAndHero(context, views, prefs, isMonitoringActive, isChecking)
        views.setTextViewText(
            R.id.widget_last_time,
            prefs.lastCheckTimestampMs?.let { TimeFormatter.formatTime12h(it) } ?: "—",
        )
        val maxText = prefs.maxObservedCount?.let { CountFormatter.formatCount(it) } ?: "—"
        val minText = prefs.minObservedCount?.let { CountFormatter.formatCount(it) } ?: "—"
        views.setTextViewText(R.id.widget_stat_max, maxText)
        views.setTextViewText(R.id.widget_stat_min, minText)
        views.setTextViewTextSize(R.id.widget_stat_max, TypedValue.COMPLEX_UNIT_SP, if (maxText.length >= 10) 12f else 15f)
        views.setTextViewTextSize(R.id.widget_stat_min, TypedValue.COMPLEX_UNIT_SP, if (minText.length >= 10) 12f else 15f)
        views.setTextViewText(R.id.widget_stat_checks, CountFormatter.formatCount(prefs.totalChecksCount))

        // Preset tabs highlighting
        bindTabStyle(views, R.id.widget_tab_red, prefs.monitorPreset == MonitorPreset.VODAFONE_RED)
        bindTabStyle(views, R.id.widget_tab_flex, prefs.monitorPreset == MonitorPreset.VODAFONE_FLEX)
        bindTabStyle(views, R.id.widget_tab_custom, prefs.monitorPreset == MonitorPreset.CUSTOM)

        views.setTextViewText(
            R.id.widget_tab_custom,
            if (prefs.monitorPreset == MonitorPreset.CUSTOM && prefs.activeCounterName.isNotBlank()) {
                prefs.activeCounterName
            } else {
                "آخر"
            },
        )

        views.setOnClickPendingIntent(
            R.id.widget_tab_red,
            selectPresetPendingIntent(context, MonitorPreset.VODAFONE_RED, 301),
        )
        views.setOnClickPendingIntent(
            R.id.widget_tab_flex,
            selectPresetPendingIntent(context, MonitorPreset.VODAFONE_FLEX, 302),
        )
        views.setOnClickPendingIntent(
            R.id.widget_tab_custom,
            selectPresetPendingIntent(context, MonitorPreset.CUSTOM, 303),
        )

        // History rows
        val rows = listOf(
            Triple(R.id.widget_history_row_1, R.id.widget_history_label_1, Pair(R.id.widget_history_delta_1, R.id.widget_history_time_1)),
            Triple(R.id.widget_history_row_2, R.id.widget_history_label_2, Pair(R.id.widget_history_delta_2, R.id.widget_history_time_2)),
            Triple(R.id.widget_history_row_3, R.id.widget_history_label_3, Pair(R.id.widget_history_delta_3, R.id.widget_history_time_3)),
        )
        if (recentSnapshots.isEmpty()) {
            views.setViewVisibility(R.id.widget_history_empty, View.VISIBLE)
            rows.forEach { (rowId, _, _) -> views.setViewVisibility(rowId, View.GONE) }
        } else {
            views.setViewVisibility(R.id.widget_history_empty, View.GONE)
            rows.forEachIndexed { index, (rowId, labelId, deltaTimeIds) ->
                val item = recentSnapshots.getOrNull(index)
                if (item == null) {
                    views.setViewVisibility(rowId, View.GONE)
                } else {
                    views.setViewVisibility(rowId, View.VISIBLE)
                    val dirLabel = when (item.direction) {
                        ChangeDirection.INCREASED -> "زيادة"
                        ChangeDirection.DECREASED -> "تناقص"
                        ChangeDirection.BASELINE -> "مرجعية"
                        ChangeDirection.UNCHANGED -> "ثبات"
                        ChangeDirection.ERROR -> "تعذر"
                    }
                    val countPart = item.currentCount?.let { CountFormatter.formatCount(it) } ?: "—"
                    views.setTextViewText(labelId, "$dirLabel • $countPart")

                    val (deltaText, deltaColor) = when {
                        item.direction == ChangeDirection.ERROR -> "خطأ" to 0xFFFFB300.toInt()
                        item.delta > 0L -> CountFormatter.formatDelta(item.delta) to 0xFF00E676.toInt()
                        item.delta < 0L -> CountFormatter.formatDelta(item.delta) to 0xFFFFB300.toInt()
                        else -> "0" to 0xFFD0D5E2.toInt()
                    }
                    views.setTextViewText(deltaTimeIds.first, deltaText)
                    views.setTextColor(deltaTimeIds.first, deltaColor)
                    views.setTextViewText(deltaTimeIds.second, TimeFormatter.formatTime12h(item.timestampMs))
                }
            }
        }

        views.setTextViewText(
            R.id.widget_btn_check,
            if (isChecking) "جاري الفحص…" else "فحص فوري الآن",
        )
        views.setTextViewText(
            R.id.widget_btn_toggle,
            if (isMonitoringActive) "إيقاف المراقبة" else "بدء المراقبة",
        )
        views.setOnClickPendingIntent(R.id.widget_btn_check, actionPendingIntent(context, WidgetActionReceiver.ACTION_CHECK_NOW, 304))
        views.setOnClickPendingIntent(R.id.widget_btn_toggle, actionPendingIntent(context, WidgetActionReceiver.ACTION_TOGGLE_MONITORING, 305))

        return views
    }

    private fun bindCommonHeaderAndHero(
        context: Context,
        views: RemoteViews,
        prefs: MonitorPreferences,
        isMonitoringActive: Boolean,
        isChecking: Boolean,
    ) {
        val presetTitle = when (prefs.monitorPreset) {
            MonitorPreset.VODAFONE_RED -> "عداد أرقام ريد"
            MonitorPreset.VODAFONE_FLEX -> "عداد أرقام فليكس"
            MonitorPreset.CUSTOM -> prefs.activeCounterName.ifBlank { "عداد الأرقام" }
        }
        views.setTextViewText(R.id.widget_preset_title, presetTitle)
        val countText = prefs.lastKnownCount?.let { CountFormatter.formatCount(it) } ?: "—"
        views.setTextViewText(R.id.widget_count_value, countText)
        val heroSp = when {
            countText.length >= 13 -> 17f
            countText.length >= 10 -> 20f
            countText.length >= 7 -> 24f
            else -> 28f
        }
        views.setTextViewTextSize(R.id.widget_count_value, TypedValue.COMPLEX_UNIT_SP, heroSp)

        // Status badge
        when {
            isChecking -> {
                views.setTextViewText(R.id.widget_status_badge, "يفحص…")
                views.setInt(R.id.widget_status_badge, "setBackgroundResource", R.drawable.widget_pill_amber)
                views.setTextColor(R.id.widget_status_badge, 0xFFFFD54F.toInt())
            }
            isMonitoringActive -> {
                views.setTextViewText(R.id.widget_status_badge, "نشط")
                views.setInt(R.id.widget_status_badge, "setBackgroundResource", R.drawable.widget_pill_emerald)
                views.setTextColor(R.id.widget_status_badge, 0xFF00E676.toInt())
            }
            else -> {
                views.setTextViewText(R.id.widget_status_badge, "متوقف")
                views.setInt(R.id.widget_status_badge, "setBackgroundResource", R.drawable.widget_pill_neutral)
                views.setTextColor(R.id.widget_status_badge, 0xFFD0D5E2.toInt())
            }
        }

        // Delta badge
        when {
            prefs.lastErrorMessage != null && prefs.lastDirection == ChangeDirection.ERROR -> {
                views.setTextViewText(R.id.widget_delta_badge, "تعذر")
                views.setInt(R.id.widget_delta_badge, "setBackgroundResource", R.drawable.widget_pill_amber)
                views.setTextColor(R.id.widget_delta_badge, 0xFFFFD54F.toInt())
            }
            prefs.lastDelta > 0 -> {
                views.setTextViewText(R.id.widget_delta_badge, CountFormatter.formatDelta(prefs.lastDelta))
                views.setInt(R.id.widget_delta_badge, "setBackgroundResource", R.drawable.widget_pill_emerald)
                views.setTextColor(R.id.widget_delta_badge, 0xFF00E676.toInt())
            }
            prefs.lastDelta < 0 -> {
                views.setTextViewText(R.id.widget_delta_badge, CountFormatter.formatDelta(prefs.lastDelta))
                views.setInt(R.id.widget_delta_badge, "setBackgroundResource", R.drawable.widget_pill_amber)
                views.setTextColor(R.id.widget_delta_badge, 0xFFFFD54F.toInt())
            }
            prefs.lastKnownCount != null -> {
                views.setTextViewText(R.id.widget_delta_badge, "ثابت")
                views.setInt(R.id.widget_delta_badge, "setBackgroundResource", R.drawable.widget_pill_neutral)
                views.setTextColor(R.id.widget_delta_badge, 0xFFD0D5E2.toInt())
            }
            else -> {
                views.setTextViewText(R.id.widget_delta_badge, "—")
                views.setInt(R.id.widget_delta_badge, "setBackgroundResource", R.drawable.widget_pill_neutral)
                views.setTextColor(R.id.widget_delta_badge, 0xFFD0D5E2.toInt())
            }
        }

        views.setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent(context))
    }

    private fun bindTabStyle(views: RemoteViews, viewId: Int, selected: Boolean) {
        views.setInt(
            viewId,
            "setBackgroundResource",
            if (selected) R.drawable.widget_btn_crimson else R.drawable.widget_btn_tonal,
        )
        views.setTextColor(
            viewId,
            if (selected) 0xFFFFFFFF.toInt() else 0xFFD0D5E2.toInt(),
        )
    }

    private fun openAppPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            90,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun actionPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, WidgetActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun selectPresetPendingIntent(
        context: Context,
        preset: MonitorPreset,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, WidgetActionReceiver::class.java).apply {
            action = WidgetActionReceiver.ACTION_SELECT_PRESET
            putExtra(WidgetActionReceiver.EXTRA_PRESET, preset.name)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
