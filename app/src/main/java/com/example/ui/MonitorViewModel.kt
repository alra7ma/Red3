package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.RedCounterApp
import com.example.data.CheckOutcome
import com.example.data.DeletedCustomCounterBackup
import com.example.data.MonitorRepository
import com.example.data.local.MonitorSnapshotEntity
import com.example.data.parser.CounterTextParser
import com.example.model.AppThemeMode
import com.example.model.AppThemePalette
import com.example.model.ChangeDirection
import com.example.model.CheckoutAutofillProfile
import com.example.model.CounterConfig
import com.example.model.CounterProfile
import com.example.model.LiveMonitorRuntimeState
import com.example.model.MonitorPreferences
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.service.FloatingCounterOverlayService
import com.example.service.RedMonitorService
import com.example.util.CountFormatter
import com.example.util.DropCadenceAnalyzer
import com.example.util.DropCadenceReport
import com.example.util.QuietHoursHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MonitorUiState(
    val prefs: MonitorPreferences = MonitorPreferences(),
    val runtime: LiveMonitorRuntimeState = LiveMonitorRuntimeState(),
    val counters: List<CounterProfile> = emptyList(),
    val history: List<MonitorSnapshotEntity> = emptyList(),
    val allHistory: List<MonitorSnapshotEntity> = emptyList(),
    val chartPoints: List<MonitorSnapshotEntity> = emptyList(),
    val isCheckoutUnlocked: Boolean = true,
    val cadenceReport: DropCadenceReport? = null,
)

class MonitorViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as RedCounterApp
    private val repository: MonitorRepository = app.container.repository

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    private val _undoDeleteEvents = MutableSharedFlow<DeletedCustomCounterBackup>(extraBufferCapacity = 4)
    val undoDeleteEvents = _undoDeleteEvents.asSharedFlow()

    @Volatile
    private var lastOpenCheckTriggerMs: Long = 0L

    private val _sessionCheckoutUnlocked = MutableStateFlow(false)

    private val baseFlow = combine(
        repository.prefsAndCountersFlow,
        repository.runtimeState,
        _sessionCheckoutUnlocked,
    ) { (prefs, counters), runtime, sessionUnlocked ->
        BaseStateBundle(prefs, runtime, counters, sessionUnlocked)
    }

    private data class BaseStateBundle(
        val prefs: MonitorPreferences,
        val runtime: LiveMonitorRuntimeState,
        val counters: List<CounterProfile>,
        val sessionUnlocked: Boolean,
    )

    private val cadenceReportFlow = repository.snapshotsFlow
        .distinctUntilChanged()
        .map { history -> DropCadenceAnalyzer.analyze(history) }
        .flowOn(Dispatchers.Default)

    val uiState: StateFlow<MonitorUiState> = combine(
        baseFlow,
        repository.snapshotsFlow,
        repository.allSnapshotsFlow,
        repository.chartSeriesFlow,
        cadenceReportFlow,
    ) { base, history, allHistory, chart, cadence ->
        val unlocked = !base.prefs.isCheckoutPatternEnabled || base.sessionUnlocked
        MonitorUiState(
            prefs = base.prefs,
            runtime = base.runtime,
            counters = base.counters,
            history = history,
            allHistory = allHistory,
            chartPoints = chart,
            isCheckoutUnlocked = unlocked,
            cadenceReport = cadence,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MonitorUiState(),
    )

    fun startMonitoring() {
        val showNotif = uiState.value.prefs.showPersistentNotification
        repository.setServiceRunning(true)
        RedMonitorService.start(app, showNotif)
        _messages.tryEmit("تم تفعيل المراقبة")
    }

    fun stopMonitoring() {
        repository.setServiceRunning(false)
        RedMonitorService.cancelWatchdog(app)
        RedMonitorService.stop(app)
        viewModelScope.launch {
            repository.setMonitoringEnabled(false)
            app.container.notificationHelper.cancelServiceStatusNotification()
        }
        _messages.tryEmit("تم إيقاف المراقبة")
    }

    fun ensureServiceRunningIfEnabled() {
        val state = uiState.value
        if (state.prefs.isMonitoringEnabled && !state.runtime.isServiceRunning) {
            RedMonitorService.start(app, state.prefs.showPersistentNotification)
        }
    }

    fun checkNow() {
        val state = uiState.value
        if (state.runtime.isServiceRunning) {
            RedMonitorService.triggerImmediateCheck(app, state.prefs.showPersistentNotification)
            _messages.tryEmit(
                if (state.prefs.parallelMonitoringEnabled) "جاري فحص العدادات المفعّلة الآن…"
                else "جاري فحص العداد الآن…"
            )
        } else {
            viewModelScope.launch {
                val outcome = repository.performCounterCheck()
                emitOutcomeMessage(outcome)
            }
        }
    }

    fun checkOnAppOpen() {
        val now = System.currentTimeMillis()
        if (now - lastOpenCheckTriggerMs < 10_000L) return
        lastOpenCheckTriggerMs = now
        viewModelScope.launch {
            val runtime = repository.runtimeState.value
            if (runtime.isCheckingNow) return@launch
            val prefs = repository.preferencesFlow.first()
            val lastCheck = prefs.lastCheckTimestampMs
            if (lastCheck != null && System.currentTimeMillis() - lastCheck < 5_000L) return@launch

            if (runtime.isServiceRunning) {
                RedMonitorService.triggerImmediateCheck(app, prefs.showPersistentNotification)
            } else {
                repository.performCounterCheck(forceSingleActiveOnly = true)
            }
        }
    }

    private fun emitOutcomeMessage(outcome: CheckOutcome) {
        val label = outcome.counterTitle.ifBlank { "العداد" }
        val curText = outcome.currentCount?.let { CountFormatter.formatCount(it) } ?: "—"
        val prevText = outcome.previousCount?.let { CountFormatter.formatCount(it) } ?: "—"
        val deltaText = CountFormatter.formatDelta(outcome.delta)
        val msg = when (outcome.direction) {
            ChangeDirection.BASELINE ->
                "تم تسجيل أول قراءة مرجعية لـ $label: $curText"
            ChangeDirection.INCREASED ->
                if (outcome.delta >= outcome.minAlertDelta) {
                    "تنبيه! ارتفع $label من $prevText إلى $curText ($deltaText)"
                } else {
                    "زاد $label بمقدار $deltaText (أقل من ${CountFormatter.formatCount(outcome.minAlertDelta)}، بدون إشعار)"
                }
            ChangeDirection.DECREASED ->
                "تناقص $label من $prevText إلى $curText ($deltaText)"
            ChangeDirection.UNCHANGED ->
                "تم الفحص: $label ثابت عند $curText"
            ChangeDirection.ERROR ->
                outcome.errorMessage ?: "تعذر قراءة $label من الصفحة"
        }
        _messages.tryEmit(msg)
    }

    fun onLivePageReading(totalCount: Long, rawText: String, source: String) {
        if (totalCount <= 0L) return
        viewModelScope.launch {
            repository.recordLivePageReading(totalCount, rawText, source)
        }
    }

    fun onCustomElementPicked(cssSelector: String, elementText: String) {
        viewModelScope.launch {
            val parsed = CounterTextParser.parseTotalCount(
                rawText = elementText,
                allowStandaloneInteger = true,
            )?.takeIf { it > 0L }
            if (parsed != null) {
                repository.updateCustomCssSelector(cssSelector)
                repository.recordLivePageReading(
                    totalCount = parsed,
                    rawText = elementText,
                    source = "CUSTOM_SELECTOR",
                )
                _messages.tryEmit("تم قفل العداد يدوياً (${CountFormatter.formatCount(parsed)}) من النص: \"$elementText\"")
            } else {
                _messages.tryEmit("العنصر المختار لا يحتوي على رقم صحيح أكبر من الصفر: \"$elementText\"")
            }
        }
    }

    fun resetToAutoDetection() {
        viewModelScope.launch {
            repository.updateCustomCssSelector("")
            _messages.tryEmit("تمت العودة إلى الاكتشاف التلقائي للعداد")
        }
    }

    fun selectCounter(counterKey: String) {
        val chosenTitle = uiState.value.counters.firstOrNull { it.key == counterKey }?.title
        viewModelScope.launch {
            repository.selectCounter(counterKey)
        }
        if (chosenTitle != null) {
            _messages.tryEmit("العداد النشط: $chosenTitle")
        }
    }

    fun setMonitorPreset(preset: MonitorPreset) {
        viewModelScope.launch {
            repository.setMonitorPreset(preset)
            val msg = when (preset) {
                MonitorPreset.VODAFONE_RED -> "تم اختيار: مراقبة أرقام فودافون ريد"
                MonitorPreset.VODAFONE_FLEX -> "تم اختيار: مراقبة أرقام فودافون فليكس"
                MonitorPreset.CUSTOM -> "تم اختيار: مراقبة عداد آخر"
            }
            _messages.tryEmit(msg)
        }
    }

    fun addCustomCounter(
        name: String,
        url: String,
        initialConfig: CounterConfig = CounterConfig(),
    ) {
        viewModelScope.launch {
            repository.addCustomCounter(
                name = name,
                url = url,
                initialConfig = initialConfig,
                selectAsActive = true,
            )
            _messages.tryEmit("تم حفظ «$name». المس العداد داخل الصفحة لتحديده")
        }
    }

    fun updateCustomCounterDetails(counterKey: String, name: String, url: String) {
        viewModelScope.launch {
            repository.updateCustomCounterDetails(counterKey, name, url)
            _messages.tryEmit("تم تحديث بيانات «$name»")
        }
    }

    fun deleteCustomCounter(counterKey: String) {
        viewModelScope.launch {
            val backup = repository.deleteCustomCounterWithBackup(counterKey)
            if (backup != null) {
                _undoDeleteEvents.tryEmit(backup)
            } else {
                _messages.tryEmit("تم حذف العداد المخصص")
            }
        }
    }

    fun undoDeleteCustomCounter(backup: DeletedCustomCounterBackup) {
        viewModelScope.launch {
            repository.restoreCustomCounterBackup(backup)
            _messages.tryEmit("تمت استعادة «${backup.entity.name}»")
        }
    }

    fun updateCounterConfig(counterKey: String, config: CounterConfig) {
        viewModelScope.launch {
            repository.setCounterConfig(counterKey, config)
            _messages.tryEmit("تم حفظ إعدادات العداد المخصص")
        }
    }

    fun setParallelMonitoringEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setParallelMonitoringEnabled(enabled)
            _messages.tryEmit(
                if (enabled) "تم تفعيل مراقبة عدة عدادات بالتوازي"
                else "تم التبديل إلى مراقبة العداد النشط فقط"
            )
        }
    }

    fun setCounterParallelEnabled(counterKey: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.setCounterParallelEnabled(counterKey, enabled)
        }
    }

    fun setFloatingOverlayEnabled(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && !FloatingCounterOverlayService.canDrawOverlays(app)) {
                _messages.tryEmit("يرجى منح إذن الظهور فوق التطبيقات أولاً")
                return@launch
            }
            repository.setFloatingOverlayEnabled(enabled)
            if (enabled) {
                FloatingCounterOverlayService.startIfPermitted(app)
                _messages.tryEmit("تم تفعيل العداد العائم فوق التطبيقات")
            } else {
                FloatingCounterOverlayService.stop(app)
                _messages.tryEmit("تم إيقاف العداد العائم")
            }
        }
    }

    fun updateFloatingOverlayConfig(config: com.example.model.FloatingOverlayConfig) {
        viewModelScope.launch {
            repository.setFloatingOverlayConfig(config)
        }
    }

    fun setCheckoutProfile(profile: CheckoutAutofillProfile) {
        viewModelScope.launch {
            repository.saveCheckoutProfile(profile, selectAsActive = true)
            _messages.tryEmit(
                if (profile.hasAnyField) "تم حفظ «${profile.profileLabel.ifBlank { "الملف" }}» محلياً"
                else "تم تحديث الملف"
            )
        }
    }

    fun selectCheckoutProfile(profileId: String) {
        viewModelScope.launch {
            repository.selectCheckoutProfile(profileId)
        }
    }

    fun deleteCheckoutProfile(profileId: String) {
        viewModelScope.launch {
            repository.deleteCheckoutProfile(profileId)
            _messages.tryEmit("تم حذف ملف البيانات")
        }
    }

    suspend fun saveCheckoutPattern(dots: List<Int>): Boolean {
        val ok = repository.setCheckoutPattern(dots)
        if (ok) {
            _sessionCheckoutUnlocked.value = true
            _messages.tryEmit("تم تفعيل قفل النقش لحماية ملفات الحجز")
        }
        return ok
    }

    suspend fun unlockCheckoutWithPattern(dots: List<Int>): Boolean {
        val ok = repository.verifyCheckoutPattern(dots)
        if (ok) {
            _sessionCheckoutUnlocked.value = true
        }
        return ok
    }

    suspend fun verifyCurrentCheckoutPattern(dots: List<Int>): Boolean {
        return repository.verifyCheckoutPattern(dots)
    }

    fun disableCheckoutPattern() {
        viewModelScope.launch {
            repository.clearCheckoutPattern()
            _sessionCheckoutUnlocked.value = false
            _messages.tryEmit("تم إلغاء قفل النقش")
        }
    }

    fun lockCheckoutSession(silent: Boolean = false) {
        _sessionCheckoutUnlocked.value = false
        if (!silent) {
            _messages.tryEmit("تم قفل ملفات البيانات الشخصية")
        }
    }

    fun setAutoLockCheckoutOnBackground(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoLockCheckoutOnBackground(enabled)
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            repository.setHasCompletedOnboarding(true)
        }
    }

    fun replayOnboarding() {
        viewModelScope.launch {
            repository.setHasCompletedOnboarding(false)
        }
    }

    suspend fun exportLocalBackupJson(): String = repository.exportLocalBackupJson()

    fun importLocalBackupJson(jsonText: String) {
        viewModelScope.launch {
            val summary = repository.importLocalBackupJsonDetailed(jsonText)
            if (summary != null) {
                val prefs = repository.preferencesFlow.first()
                _sessionCheckoutUnlocked.value = false
                QuietHoursHelper.syncMorningAlarm(
                    context = app,
                    enabled = prefs.quietHoursEnabled && prefs.morningSummaryEnabled,
                    targetMinutes = prefs.quietEndMinutes,
                )
                if (prefs.floatingOverlayEnabled && FloatingCounterOverlayService.canDrawOverlays(app)) {
                    FloatingCounterOverlayService.startIfPermitted(app)
                } else if (!prefs.floatingOverlayEnabled) {
                    FloatingCounterOverlayService.stop(app)
                }
                if (prefs.isMonitoringEnabled) {
                    if (!repository.runtimeState.value.isServiceRunning) {
                        RedMonitorService.start(app, prefs.showPersistentNotification)
                    } else {
                        RedMonitorService.syncNotificationMode(app, prefs.showPersistentNotification)
                    }
                } else if (repository.runtimeState.value.isServiceRunning) {
                    repository.setServiceRunning(false)
                    RedMonitorService.cancelWatchdog(app)
                    RedMonitorService.stop(app)
                    app.container.notificationHelper.cancelServiceStatusNotification()
                }
                val parts = buildList {
                    if (summary.snapshotsCount > 0) {
                        add("${CountFormatter.formatCount(summary.snapshotsCount)} سجل قراءة")
                    }
                    if (summary.customCountersCount > 0) {
                        add("${CountFormatter.formatCount(summary.customCountersCount)} عداد مخصص")
                    }
                    if (summary.vipVaultCount > 0) {
                        add("${CountFormatter.formatCount(summary.vipVaultCount)} رقم VIP")
                    }
                    if (summary.checkoutProfilesCount > 0) {
                        add("${CountFormatter.formatCount(summary.checkoutProfilesCount)} ملف حجز")
                    }
                }
                val detailText = if (parts.isNotEmpty()) " (${parts.joinToString(" • ")})" else ""
                _messages.tryEmit("تمت استعادة النسخة الاحتياطية بنجاح$detailText")
            } else {
                _messages.tryEmit("تعذر قراءة ملف النسخة الاحتياطية أو أنه غير صالح")
            }
        }
    }

    fun updateIntervalSeconds(seconds: Int) {
        viewModelScope.launch {
            repository.updateIntervalSeconds(seconds)
            _messages.tryEmit("تم ضبط الفحص كل ${formatIntervalArabic(seconds)}")
        }
    }

    fun setNotifyOnIncrease(enabled: Boolean) {
        viewModelScope.launch { repository.setNotifyOnIncrease(enabled) }
    }

    fun setNotifyOnDecrease(enabled: Boolean) {
        viewModelScope.launch { repository.setNotifyOnDecrease(enabled) }
    }

    fun setFlashDropAlertEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setFlashDropAlertEnabled(enabled)
            _messages.tryEmit(
                if (enabled) "تم تفعيل إنذار الضخ المفاجئ"
                else "تم إيقاف إنذار الضخ المفاجئ"
            )
        }
    }

    fun setFlashDropMinDelta(minDelta: Long) {
        viewModelScope.launch {
            repository.setFlashDropMinDelta(minDelta)
            _messages.tryEmit("حد الضخ المفاجئ: +$minDelta رقم")
        }
    }

    fun setQuietHoursEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setQuietHoursEnabled(enabled)
            val prefs = repository.preferencesFlow.first()
            QuietHoursHelper.syncMorningAlarm(
                context = app,
                enabled = enabled && prefs.morningSummaryEnabled,
                targetMinutes = prefs.quietEndMinutes,
            )
            _messages.tryEmit(
                if (enabled) "تم تفعيل كتم التنبيهات في وقت النوم مع ملخص الصباح"
                else "تم إيقاف كتم وقت النوم"
            )
        }
    }

    fun setQuietStartMinutes(minutes: Int) {
        viewModelScope.launch { repository.setQuietStartMinutes(minutes) }
    }

    fun setQuietEndMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.setQuietEndMinutes(minutes)
            val prefs = repository.preferencesFlow.first()
            QuietHoursHelper.syncMorningAlarm(
                context = app,
                enabled = prefs.quietHoursEnabled && prefs.morningSummaryEnabled,
                targetMinutes = minutes,
            )
        }
    }

    fun setMorningSummaryEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setMorningSummaryEnabled(enabled)
            val prefs = repository.preferencesFlow.first()
            QuietHoursHelper.syncMorningAlarm(
                context = app,
                enabled = prefs.quietHoursEnabled && enabled,
                targetMinutes = prefs.quietEndMinutes,
            )
        }
    }

    fun testMorningSummaryNotification() {
        viewModelScope.launch {
            repository.dispatchMorningSummaryIfDue(force = true)
            _messages.tryEmit("تم إرسال إشعار ملخص الصباح التجريبي")
        }
    }

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setSoundEnabled(enabled) }
    }

    fun setVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setVibrationEnabled(enabled) }
    }

    fun setAlertTone(uri: String, title: String) {
        viewModelScope.launch {
            repository.setAlertTone(uri, title)
            _messages.tryEmit("تم تحديد نغمة الإشعارات: $title")
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun setThemePalette(palette: AppThemePalette) {
        viewModelScope.launch {
            repository.setThemePalette(palette)
            _messages.tryEmit("تم تطبيق مظهر «${palette.arabicName}»")
        }
    }

    fun setAutoVipSnapshotOnDropEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoVipSnapshotOnDropEnabled(enabled)
            _messages.tryEmit(
                if (enabled) "تم تفعيل الفرز الخلفي التلقائي عند القفزات"
                else "تم إيقاف الفرز الخلفي التلقائي"
            )
        }
    }

    fun snoozeAlertsForMinutes(minutes: Int = 15) {
        viewModelScope.launch {
            repository.snoozeAlertsForMinutes(minutes)
            _messages.tryEmit("تم كتم التنبيهات مؤقتاً لمدة $minutes دقيقة")
        }
    }

    fun clearAlertSnooze() {
        viewModelScope.launch {
            repository.clearAlertSnooze()
            _messages.tryEmit("تم إنهاء الكتم واستعادة التنبيهات")
        }
    }

    fun setShowPersistentNotification(enabled: Boolean) {
        viewModelScope.launch {
            repository.setShowPersistentNotification(enabled)
            if (!enabled) {
                app.container.notificationHelper.cancelServiceStatusNotification()
            }
            val state = uiState.value
            if (state.prefs.isMonitoringEnabled || state.runtime.isServiceRunning) {
                RedMonitorService.syncNotificationMode(app, enabled)
            }
            _messages.tryEmit(
                if (enabled) "تم تفعيل الإشعار الدائم أثناء المراقبة"
                else "تم إيقاف الإشعار الدائم مع استمرار المراقبة"
            )
        }
    }

    fun triggerTestAlert() {
        viewModelScope.launch {
            repository.triggerTestIncreaseAlert()
            _messages.tryEmit("تم إرسال إشعار تجريبي للزيادة الفورية (+5)")
        }
    }

    fun clearHistory(preset: MonitorPreset) {
        clearHistoryByCounterKey(preset.name)
    }

    fun clearHistoryByCounterKey(counterKey: String, counterLabel: String? = null) {
        viewModelScope.launch {
            repository.clearHistoryByCounterKey(counterKey)
            val label = counterLabel ?: when (counterKey) {
                MonitorTarget.KEY_RED -> "فودافون ريد"
                MonitorTarget.KEY_FLEX -> "فودافون فليكس"
                else -> "العداد المخصص"
            }
            _messages.tryEmit("تم مسح سجل $label")
        }
    }

    fun deleteSnapshot(snapshotId: Long) {
        viewModelScope.launch {
            val deleted = repository.deleteSnapshotById(snapshotId)
            if (deleted) {
                _messages.tryEmit("تم حذف القراءة نهائياً")
            }
        }
    }

    fun formatIntervalArabic(seconds: Int): String =
        com.example.util.IntervalDurationHelper.formatArabic(seconds)
}
