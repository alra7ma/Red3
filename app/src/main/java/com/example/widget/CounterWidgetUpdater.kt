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
import com.example.model.CounterProfile
import com.example.model.MonitorPreferences
import com.example.model.MonitorPreset
import com.example.util.CountFormatter
import com.example.util.InternalLaunchGuard.attachInternalToken
import com.example.util.TimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

object CounterWidgetUpdater {

    private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshLock = Any()
    private var pendingRefreshJob: Job? = null
    private var queuedCheckingOverride: Boolean? = null

    fun enqueueRefresh(context: Context, isCheckingOverride: Boolean? = null) {
        val appContext = context.applicationContext
        synchronized(refreshLock) {
            if (isCheckingOverride != null) {
                queuedCheckingOverride = isCheckingOverride
            }
            pendingRefreshJob?.cancel()
            pendingRefreshJob = widgetScope.launch {
                delay(90L)
                val effectiveOverride = synchronized(refreshLock) {
                    val v = queuedCheckingOverride
                    queuedCheckingOverride = null
                    v
                }
                runCatching {
                    refreshAll(appContext, effectiveOverride)
                }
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
        val rateIds = manager.getAppWidgetIds(
            ComponentName(app, CounterRateWidgetProvider::class.java),
        )
        val multiBoardIds = manager.getAppWidgetIds(
            ComponentName(app, CounterMultiBoardWidgetProvider::class.java),
        )
        val sniperVipIds = manager.getAppWidgetIds(
            ComponentName(app, CounterSniperVipWidgetProvider::class.java),
        )

        if (compactIds.isEmpty() &&
            largeIds.isEmpty() &&
            xlargeIds.isEmpty() &&
            rateIds.isEmpty() &&
            multiBoardIds.isEmpty() &&
            sniperVipIds.isEmpty()
        ) {
            return
        }

        val repo = app.container.repository
        val prefs = repo.preferencesFlow.first()
        val runtime = repo.runtimeState.value
        val isChecking = isCheckingOverride ?: runtime.isCheckingNow
        val isMonitoringActive = prefs.isMonitoringEnabled || runtime.isServiceRunning
        val needSnapshots = xlargeIds.isNotEmpty() || rateIds.isNotEmpty()
        val recentSnapshots = if (needSnapshots) {
            repo.getRecentSnapshotsForWidget(prefs.activeCounterKey)
        } else {
            emptyList()
        }
        val allProfiles = repo.countersFlow.first()

        if (compactIds.isNotEmpty()) {
            val views = buildCompactViews(app, prefs, isMonitoringActive, isChecking, allProfiles)
            manager.updateAppWidget(compactIds, views)
        }
        if (largeIds.isNotEmpty()) {
            val views = buildLargeViews(app, prefs, isMonitoringActive, isChecking, allProfiles)
            manager.updateAppWidget(largeIds, views)
        }
        if (xlargeIds.isNotEmpty()) {
            val views = buildXLargeViews(app, prefs, isMonitoringActive, isChecking, recentSnapshots, allProfiles)
            manager.updateAppWidget(xlargeIds, views)
        }
        if (rateIds.isNotEmpty()) {
            val views = buildRateViews(app, prefs, isMonitoringActive, isChecking, recentSnapshots, allProfiles)
            manager.updateAppWidget(rateIds, views)
        }
        if (multiBoardIds.isNotEmpty()) {
            val views = buildMultiBoardViews(app, prefs, isMonitoringActive, isChecking, allProfiles)
            manager.updateAppWidget(multiBoardIds, views)
        }
        if (sniperVipIds.isNotEmpty()) {
            val views = buildSniperVipViews(app, prefs, isMonitoringActive, isChecking, allProfiles)
            manager.updateAppWidget(sniperVipIds, views)
        }
    }

    private fun resolveVipTarget(
        prefs: MonitorPreferences,
        profiles: List<CounterProfile>,
    ): Pair<MonitorPreset?, Long?> {
        val vipPreset = when (prefs.monitorPreset) {
            MonitorPreset.VODAFONE_FLEX -> MonitorPreset.VODAFONE_FLEX
            MonitorPreset.VODAFONE_RED -> MonitorPreset.VODAFONE_RED
            MonitorPreset.CUSTOM -> return null to null
        }
        val vipTargetCount = profiles
            .firstOrNull { it.preset == vipPreset }
            ?.stats
            ?.lastKnownCount
            ?.takeIf { it > 0L }
            ?: prefs.lastKnownCount?.takeIf { it > 0L && prefs.monitorPreset == vipPreset }
        return vipPreset to vipTargetCount
    }

    private fun bindVipButton(
        context: Context,
        views: RemoteViews,
        vipPreset: MonitorPreset?,
        vipTargetCount: Long?,
        requestCode: Int,
    ) {
        if (vipPreset == null) {
            views.setViewVisibility(R.id.widget_btn_vip, View.GONE)
        } else {
            views.setViewVisibility(R.id.widget_btn_vip, View.VISIBLE)
            views.setOnClickPendingIntent(
                R.id.widget_btn_vip,
                openVipPendingIntent(context, vipPreset, vipTargetCount, requestCode),
            )
        }
    }

    private fun buildCompactViews(
        context: Context,
        prefs: MonitorPreferences,
        isMonitoringActive: Boolean,
        isChecking: Boolean,
        profiles: List<CounterProfile>,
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
        val (vipPreset, vipTargetCount) = resolveVipTarget(prefs, profiles)
        views.setOnClickPendingIntent(R.id.widget_btn_check, actionPendingIntent(context, WidgetActionReceiver.ACTION_CHECK_NOW, 101))
        views.setOnClickPendingIntent(R.id.widget_btn_toggle, actionPendingIntent(context, WidgetActionReceiver.ACTION_TOGGLE_MONITORING, 102))
        bindVipButton(context, views, vipPreset, vipTargetCount, 103)
        return views
    }

    private fun buildLargeViews(
        context: Context,
        prefs: MonitorPreferences,
        isMonitoringActive: Boolean,
        isChecking: Boolean,
        profiles: List<CounterProfile>,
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
        views.setTextViewTextSize(R.id.widget_stat_max, TypedValue.COMPLEX_UNIT_SP, if (maxText.length >= 10) 11.5f else 14f)
        views.setTextViewTextSize(R.id.widget_stat_min, TypedValue.COMPLEX_UNIT_SP, if (minText.length >= 10) 11.5f else 14f)
        views.setTextViewText(
            R.id.widget_btn_check,
            if (isChecking) "يفحص…" else "فحص الآن",
        )
        views.setTextViewText(
            R.id.widget_btn_toggle,
            if (isMonitoringActive) "إيقاف" else "تشغيل",
        )
        val (vipPreset, vipTargetCount) = resolveVipTarget(prefs, profiles)
        views.setOnClickPendingIntent(R.id.widget_btn_check, actionPendingIntent(context, WidgetActionReceiver.ACTION_CHECK_NOW, 201))
        views.setOnClickPendingIntent(R.id.widget_btn_toggle, actionPendingIntent(context, WidgetActionReceiver.ACTION_TOGGLE_MONITORING, 202))
        views.setOnClickPendingIntent(R.id.widget_btn_switch, actionPendingIntent(context, WidgetActionReceiver.ACTION_CYCLE_PRESET, 203))
        bindVipButton(context, views, vipPreset, vipTargetCount, 204)
        return views
    }

    private fun buildXLargeViews(
        context: Context,
        prefs: MonitorPreferences,
        isMonitoringActive: Boolean,
        isChecking: Boolean,
        recentSnapshots: List<MonitorSnapshotEntity>,
        profiles: List<CounterProfile>,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_counter_xlarge)
        bindCommonHeaderAndHero(context, views, prefs, isMonitoringActive, isChecking)
        views.setTextViewText(
            R.id.widget_last_time,
            prefs.lastCheckTimestampMs?.let { TimeFormatter.formatTime12h(it) } ?: "—",
        )
        val maxText = prefs.maxObservedCount?.let { CountFormatter.formatCount(it) } ?: "—"
        val minText = prefs.minObservedCount?.let { CountFormatter.formatCount(it) } ?: "—"
        val checksText = CountFormatter.formatCount(prefs.totalChecksCount)
        views.setTextViewText(R.id.widget_stat_max, maxText)
        views.setTextViewText(R.id.widget_stat_min, minText)
        views.setTextViewText(R.id.widget_stat_checks, checksText)
        views.setTextViewTextSize(R.id.widget_stat_max, TypedValue.COMPLEX_UNIT_SP, if (maxText.length >= 10) 11.5f else 14f)
        views.setTextViewTextSize(R.id.widget_stat_min, TypedValue.COMPLEX_UNIT_SP, if (minText.length >= 10) 11.5f else 14f)
        views.setTextViewTextSize(R.id.widget_stat_checks, TypedValue.COMPLEX_UNIT_SP, if (checksText.length >= 8) 11.5f else 14f)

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
            if (isChecking) "جاري الفحص…" else "فحص فوري",
        )
        views.setTextViewText(
            R.id.widget_btn_toggle,
            if (isMonitoringActive) "إيقاف المراقبة" else "بدء المراقبة",
        )
        val (vipPreset, vipTargetCount) = resolveVipTarget(prefs, profiles)
        views.setOnClickPendingIntent(R.id.widget_btn_check, actionPendingIntent(context, WidgetActionReceiver.ACTION_CHECK_NOW, 304))
        views.setOnClickPendingIntent(R.id.widget_btn_toggle, actionPendingIntent(context, WidgetActionReceiver.ACTION_TOGGLE_MONITORING, 305))
        bindVipButton(context, views, vipPreset, vipTargetCount, 306)

        return views
    }

    private fun buildRateViews(
        context: Context,
        prefs: MonitorPreferences,
        isMonitoringActive: Boolean,
        isChecking: Boolean,
        recentSnapshots: List<MonitorSnapshotEntity>,
        profiles: List<CounterProfile>,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_counter_rate)
        bindCommonHeaderAndHero(context, views, prefs, isMonitoringActive, isChecking)
        views.setTextViewText(
            R.id.widget_last_time,
            prefs.lastCheckTimestampMs?.let { TimeFormatter.formatTime12h(it) } ?: "—",
        )

        val rate = computeRatePerMinute(recentSnapshots)
        val (rateText, rateColor) = when {
            rate == null -> "—" to 0xFFA9B0C2.toInt()
            abs(rate) < 0.05 -> "0/د" to 0xFFD0D5E2.toInt()
            rate > 0 -> "+${String.format(java.util.Locale.US, "%.1f", rate)}/د" to 0xFF00E676.toInt()
            else -> "${String.format(java.util.Locale.US, "%.1f", rate)}/د" to 0xFFFFB300.toInt()
        }
        views.setTextViewText(R.id.widget_stat_rate, rateText)
        views.setTextColor(R.id.widget_stat_rate, rateColor)
        views.setTextViewTextSize(R.id.widget_stat_rate, TypedValue.COMPLEX_UNIT_SP, if (rateText.length >= 8) 11f else 13.5f)

        val maxVal = prefs.maxObservedCount
        val minVal = prefs.minObservedCount
        val rangeText = if (maxVal != null && minVal != null) {
            CountFormatter.formatCount((maxVal - minVal).coerceAtLeast(0L))
        } else {
            CountFormatter.formatCount(prefs.totalChecksCount)
        }
        views.setTextViewText(R.id.widget_stat_range, rangeText)
        views.setTextViewTextSize(R.id.widget_stat_range, TypedValue.COMPLEX_UNIT_SP, if (rangeText.length >= 9) 11f else 13.5f)

        val (vipPreset, vipTargetCount) = resolveVipTarget(prefs, profiles)
        views.setTextViewText(
            R.id.widget_btn_check,
            if (isChecking) "يفحص…" else "فحص الآن",
        )
        views.setOnClickPendingIntent(R.id.widget_btn_check, actionPendingIntent(context, WidgetActionReceiver.ACTION_CHECK_NOW, 401))
        views.setOnClickPendingIntent(R.id.widget_btn_open, openAppPendingIntent(context))
        bindVipButton(context, views, vipPreset, vipTargetCount, 402)
        return views
    }

    private fun buildMultiBoardViews(
        context: Context,
        prefs: MonitorPreferences,
        isMonitoringActive: Boolean,
        isChecking: Boolean,
        profiles: List<CounterProfile>,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_counter_multiboard)
        views.setTextViewText(R.id.widget_preset_title, "لوحة العدادات المباشرة")
        views.setTextViewText(
            R.id.widget_last_time,
            prefs.lastCheckTimestampMs?.let { TimeFormatter.formatTime12h(it) } ?: "—",
        )
        bindStatusBadge(views, isMonitoringActive, isChecking)

        val displayList = selectBoardProfiles(profiles, prefs.activeCounterKey)
        val rowSpecs = listOf(
            BoardRowSpec(R.id.widget_board_row_1, R.id.widget_board_title_1, R.id.widget_board_delta_1, R.id.widget_board_count_1, 511),
            BoardRowSpec(R.id.widget_board_row_2, R.id.widget_board_title_2, R.id.widget_board_delta_2, R.id.widget_board_count_2, 512),
            BoardRowSpec(R.id.widget_board_row_3, R.id.widget_board_title_3, R.id.widget_board_delta_3, R.id.widget_board_count_3, 513),
        )

        rowSpecs.forEachIndexed { index, spec ->
            val profile = displayList.getOrNull(index)
            if (profile == null) {
                views.setViewVisibility(spec.rowId, View.GONE)
            } else {
                views.setViewVisibility(spec.rowId, View.VISIBLE)
                val isSelected = profile.key == prefs.activeCounterKey
                val label = if (isSelected) "● ${profile.shortTitle}" else profile.shortTitle
                views.setTextViewText(spec.titleId, label)
                views.setTextColor(spec.titleId, if (isSelected) 0xFFFFFFFF.toInt() else 0xFFD0D5E2.toInt())

                val countStr = profile.stats.lastKnownCount?.let { CountFormatter.formatCount(it) } ?: "—"
                views.setTextViewText(spec.countId, countStr)
                views.setTextViewTextSize(
                    spec.countId,
                    TypedValue.COMPLEX_UNIT_SP,
                    when {
                        countStr.length >= 11 -> 12f
                        countStr.length >= 8 -> 13.5f
                        else -> 15f
                    },
                )

                val stats = profile.stats
                when {
                    stats.lastErrorMessage != null && stats.lastDirection == ChangeDirection.ERROR -> {
                        views.setTextViewText(spec.deltaId, "تعذر")
                        views.setInt(spec.deltaId, "setBackgroundResource", R.drawable.widget_pill_amber)
                        views.setTextColor(spec.deltaId, 0xFFFFD54F.toInt())
                    }
                    stats.lastDelta > 0 -> {
                        views.setTextViewText(spec.deltaId, CountFormatter.formatDelta(stats.lastDelta))
                        views.setInt(spec.deltaId, "setBackgroundResource", R.drawable.widget_pill_emerald)
                        views.setTextColor(spec.deltaId, 0xFF00E676.toInt())
                    }
                    stats.lastDelta < 0 -> {
                        views.setTextViewText(spec.deltaId, CountFormatter.formatDelta(stats.lastDelta))
                        views.setInt(spec.deltaId, "setBackgroundResource", R.drawable.widget_pill_amber)
                        views.setTextColor(spec.deltaId, 0xFFFFD54F.toInt())
                    }
                    stats.lastKnownCount != null -> {
                        views.setTextViewText(spec.deltaId, "ثابت")
                        views.setInt(spec.deltaId, "setBackgroundResource", R.drawable.widget_pill_neutral)
                        views.setTextColor(spec.deltaId, 0xFFD0D5E2.toInt())
                    }
                    else -> {
                        views.setTextViewText(spec.deltaId, "—")
                        views.setInt(spec.deltaId, "setBackgroundResource", R.drawable.widget_pill_neutral)
                        views.setTextColor(spec.deltaId, 0xFFD0D5E2.toInt())
                    }
                }

                views.setOnClickPendingIntent(
                    spec.rowId,
                    selectCounterKeyPendingIntent(context, profile.key, spec.reqCode),
                )
            }
        }

        val (vipPreset, vipTargetCount) = resolveVipTarget(prefs, profiles)
        views.setTextViewText(
            R.id.widget_btn_check,
            if (isChecking) "يفحص…" else "فحص الآن",
        )
        views.setTextViewText(
            R.id.widget_btn_toggle,
            if (isMonitoringActive) "إيقاف" else "تشغيل",
        )
        views.setOnClickPendingIntent(R.id.widget_btn_check, actionPendingIntent(context, WidgetActionReceiver.ACTION_CHECK_NOW, 501))
        views.setOnClickPendingIntent(R.id.widget_btn_toggle, actionPendingIntent(context, WidgetActionReceiver.ACTION_TOGGLE_MONITORING, 502))
        bindVipButton(context, views, vipPreset, vipTargetCount, 503)
        views.setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent(context))
        return views
    }

    private fun buildSniperVipViews(
        context: Context,
        prefs: MonitorPreferences,
        isMonitoringActive: Boolean,
        isChecking: Boolean,
        profiles: List<CounterProfile>,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_counter_sniper_vip)
        bindCommonHeaderAndHero(context, views, prefs, isMonitoringActive, isChecking)

        val (vipPreset, vipTargetCount) = resolveVipTarget(prefs, profiles)
        val activeProfile = profiles.firstOrNull { it.key == prefs.activeCounterKey }
        val sniperRule = activeProfile?.sniperRule
        val sniperActive = sniperRule != null && sniperRule.enabled && sniperRule.hasCondition
        if (sniperActive && sniperRule != null) {
            views.setTextViewText(R.id.widget_sniper_badge, "قناص مفعل")
            views.setInt(R.id.widget_sniper_badge, "setBackgroundResource", R.drawable.widget_pill_emerald)
            views.setTextColor(R.id.widget_sniper_badge, 0xFF00E676.toInt())

            val summary = buildString {
                sniperRule.targetCount?.takeIf { it > 0L }?.let {
                    append("≥ ${CountFormatter.formatCount(it)}")
                }
                sniperRule.minJumpDelta?.takeIf { it > 0L }?.let {
                    if (isNotEmpty()) append(" • ")
                    append("+${CountFormatter.formatCount(it)}")
                }
            }.ifBlank { "القناص جاهز" }
            views.setTextViewText(R.id.widget_sniper_summary, summary)
            views.setTextColor(R.id.widget_sniper_summary, 0xFF00E676.toInt())
        } else {
            views.setTextViewText(R.id.widget_sniper_badge, "قناص متوقف")
            views.setInt(R.id.widget_sniper_badge, "setBackgroundResource", R.drawable.widget_pill_neutral)
            views.setTextColor(R.id.widget_sniper_badge, 0xFFD0D5E2.toInt())
            views.setTextViewText(
                R.id.widget_sniper_summary,
                if (vipPreset != null) "اضغط لفرز المميزة" else "مراقبة مخصصة",
            )
            views.setTextColor(R.id.widget_sniper_summary, 0xFFFFD54F.toInt())
        }

        views.setTextViewText(
            R.id.widget_btn_check,
            if (isChecking) "يفحص…" else "فحص الآن",
        )
        bindVipButton(context, views, vipPreset, vipTargetCount, 601)
        views.setOnClickPendingIntent(R.id.widget_btn_check, actionPendingIntent(context, WidgetActionReceiver.ACTION_CHECK_NOW, 602))
        return views
    }

    private fun selectBoardProfiles(
        profiles: List<CounterProfile>,
        activeKey: String,
    ): List<CounterProfile> {
        if (profiles.size <= 3) return profiles
        val active = profiles.firstOrNull { it.key == activeKey }
        val base = profiles.take(3).toMutableList()
        if (active != null && base.none { it.key == active.key }) {
            base[2] = active
        }
        return base
    }

    private fun computeRatePerMinute(points: List<MonitorSnapshotEntity>): Double? {
        val valid = points.filter { it.currentCount != null }.sortedBy { it.timestampMs }
        if (valid.size < 2) return null
        val recent = valid.takeLast(8)
        val first = recent.first()
        val last = recent.last()
        val elapsedMs = last.timestampMs - first.timestampMs
        if (elapsedMs < 5_000L) return null
        val diff = (last.currentCount ?: return null) - (first.currentCount ?: return null)
        val minutes = elapsedMs.toDouble() / 60_000.0
        return if (minutes > 0.0) diff.toDouble() / minutes else null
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
            countText.length >= 13 -> 16f
            countText.length >= 10 -> 19f
            countText.length >= 7 -> 22f
            else -> 26f
        }
        views.setTextViewTextSize(R.id.widget_count_value, TypedValue.COMPLEX_UNIT_SP, heroSp)

        bindStatusBadge(views, isMonitoringActive, isChecking)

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

    private fun bindStatusBadge(
        views: RemoteViews,
        isMonitoringActive: Boolean,
        isChecking: Boolean,
    ) {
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

    private fun openVipPendingIntent(
        context: Context,
        preset: MonitorPreset,
        targetCount: Long?,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            attachInternalToken()
            putExtra(MainActivity.EXTRA_OPEN_VIP_PRESET, preset.name)
            putExtra(MainActivity.EXTRA_AUTO_START_VIP, true)
            if (targetCount != null && targetCount > 0L) {
                putExtra(MainActivity.EXTRA_VIP_TARGET_COUNT, targetCount)
            }
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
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

    private fun selectCounterKeyPendingIntent(
        context: Context,
        counterKey: String,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, WidgetActionReceiver::class.java).apply {
            action = WidgetActionReceiver.ACTION_SELECT_COUNTER_KEY
            putExtra(WidgetActionReceiver.EXTRA_COUNTER_KEY, counterKey)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private data class BoardRowSpec(
        val rowId: Int,
        val titleId: Int,
        val deltaId: Int,
        val countId: Int,
        val reqCode: Int,
    )
}
