package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.RedCounterApp
import com.example.data.ActiveCounterSnapshotMetrics
import com.example.data.CheckOutcome
import com.example.data.DeletedCustomCounterBackup
import com.example.data.MonitorRepository
import com.example.data.local.MonitorSnapshotEntity
import com.example.data.parser.CounterTextParser
import com.example.model.AppThemeMode
import com.example.model.AppThemePalette
import com.example.model.ChangeDirection
import com.example.model.CounterConfig
import com.example.model.CounterProfile
import com.example.model.LiveMonitorRuntimeState
import com.example.model.MonitorPreferences
import com.example.model.MonitorPreset
import com.example.model.MonitorTarget
import com.example.service.FloatingCounterOverlayService
import com.example.service.RedMonitorService
import com.example.util.BackupImportSelection
import com.example.util.BackupSummary
import com.example.util.CountFormatter
import com.example.util.DropCadenceAnalyzer
import com.example.util.DropCadenceReport
import com.example.util.LocalBackupPayload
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

data class PendingBackupPreview(
    val payload: LocalBackupPayload,
    val summary: BackupSummary,
    val hasExistingData: Boolean,
)

data class PendingBatchBackupItem(
    val fileName: String,
    val payload: LocalBackupPayload,
    val summary: BackupSummary,
)

data class PendingBatchBackupPreview(
    val items: List<PendingBatchBackupItem>,
    val invalidFileNames: List<String>,
    val uniqueSnapshotsCount: Int,
    val uniqueCustomCountersCount: Int,
    val uniqueVipVaultCount: Int,
    val uniqueVipRunsCount: Int,
    val hasExistingData: Boolean,
)

data class MonitorUiState(
    val prefs: MonitorPreferences = MonitorPreferences(),
    val runtime: LiveMonitorRuntimeState = LiveMonitorRuntimeState(),
    val counters: List<CounterProfile> = emptyList(),
    val history: List<MonitorSnapshotEntity> = emptyList(),
    val allHistory: List<MonitorSnapshotEntity> = emptyList(),
    val chartPoints: List<MonitorSnapshotEntity> = emptyList(),
    val cadenceReport: DropCadenceReport? = null,
    val decreasedSinceLastSuddenIncrease: Long? = null,
    val unchangedCount: Int = 0,
    val errorCount: Int = 0,
    val smallIncreasesCount: Int = 0,
    val pendingBackupPreview: PendingBackupPreview? = null,
    val pendingBatchBackupPreview: PendingBatchBackupPreview? = null,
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

    private val _pendingBackupPreview = MutableStateFlow<PendingBackupPreview?>(null)
    private val _pendingBatchBackupPreview = MutableStateFlow<PendingBatchBackupPreview?>(null)

    private val baseFlow = combine(
        repository.prefsAndCountersFlow,
        repository.runtimeState,
        _pendingBackupPreview,
        _pendingBatchBackupPreview,
    ) { (prefs, counters), runtime, pendingBackup, pendingBatchBackup ->
        BaseStateBundle(prefs, runtime, counters, pendingBackup, pendingBatchBackup)
    }

    private data class BaseStateBundle(
        val prefs: MonitorPreferences,
        val runtime: LiveMonitorRuntimeState,
        val counters: List<CounterProfile>,
        val pendingBackupPreview: PendingBackupPreview?,
        val pendingBatchBackupPreview: PendingBatchBackupPreview?,
    )

    private val cadenceReportFlow = repository.snapshotsFlow
        .distinctUntilChanged()
        .map { history -> DropCadenceAnalyzer.analyze(history) }
        .flowOn(Dispatchers.Default)

    private val cadenceAndMetricsFlow = combine(
        cadenceReportFlow,
        repository.activeCounterMetricsFlow,
    ) { cadence, metrics ->
        cadence to metrics
    }

    val uiState: StateFlow<MonitorUiState> = combine(
        baseFlow,
        repository.snapshotsFlow,
        repository.allSnapshotsFlow,
        repository.chartSeriesFlow,
        cadenceAndMetricsFlow,
    ) { base, history, allHistory, chart, (cadence, metrics) ->
        MonitorUiState(
            prefs = base.prefs,
            runtime = base.runtime,
            counters = base.counters,
            history = history,
            allHistory = allHistory,
            chartPoints = chart,
            cadenceReport = cadence,
            decreasedSinceLastSuddenIncrease = metrics.decreasedSinceLastSuddenIncrease,
            unchangedCount = metrics.unchangedCount,
            errorCount = metrics.errorCount,
            smallIncreasesCount = metrics.smallIncreasesCount,
            pendingBackupPreview = base.pendingBackupPreview,
            pendingBatchBackupPreview = base.pendingBatchBackupPreview,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MonitorUiState(),
    )

    fun startMonitoring(counterKey: String? = null) {
        val state = uiState.value
        val targetKey = counterKey ?: state.prefs.activeCounterKey
        val targetTitle = state.counters.firstOrNull { it.key == targetKey }?.title
        viewModelScope.launch {
            repository.setCounterMonitoringEnabled(targetKey, true)
            repository.setServiceRunning(true)
            RedMonitorService.start(
                context = app,
                showPersistentNotification = state.prefs.showPersistentNotification,
                counterKey = targetKey,
            )
        }
        _messages.tryEmit(
            if (targetTitle != null) "تم تفعيل مراقبة $targetTitle" else "تم تفعيل المراقبة"
        )
    }

    fun stopMonitoring(counterKey: String? = null) {
        val state = uiState.value
        val targetKey = counterKey ?: state.prefs.activeCounterKey
        val targetTitle = state.counters.firstOrNull { it.key == targetKey }?.title
        viewModelScope.launch {
            repository.setCounterMonitoringEnabled(targetKey, false)
            val remaining = repository.getCountersSnapshot().filter { it.isMonitoringEnabled }
            if (remaining.isEmpty()) {
                repository.setServiceRunning(false)
                RedMonitorService.cancelWatchdog(app)
                RedMonitorService.stop(app)
                app.container.notificationHelper.cancelServiceStatusNotification()
            } else {
                val prefs = repository.preferencesFlow.first()
                if (repository.runtimeState.value.isServiceRunning) {
                    RedMonitorService.stopCounter(
                        context = app,
                        counterKey = targetKey,
                        showPersistentNotification = prefs.showPersistentNotification,
                    )
                } else {
                    app.container.notificationHelper.cancelCounterStatusNotification(targetKey)
                }
            }
        }
        _messages.tryEmit(
            if (targetTitle != null) "تم إيقاف مراقبة $targetTitle" else "تم إيقاف المراقبة"
        )
    }

    fun setCounterMonitoringEnabled(counterKey: String, enabled: Boolean) {
        if (enabled) {
            startMonitoring(counterKey)
        } else {
            stopMonitoring(counterKey)
        }
    }

    fun ensureServiceRunningIfEnabled() {
        val state = uiState.value
        val anyEnabled = state.prefs.anyMonitoringEnabled || state.counters.any { it.isMonitoringEnabled }
        if (anyEnabled && !state.runtime.isServiceRunning) {
            RedMonitorService.start(app, state.prefs.showPersistentNotification)
        }
    }

    fun checkNow() {
        val state = uiState.value
        val targetKey = state.prefs.activeCounterKey
        if (state.runtime.isServiceRunning) {
            RedMonitorService.triggerImmediateCheck(
                context = app,
                showPersistentNotification = state.prefs.showPersistentNotification,
                counterKey = targetKey,
            )
            _messages.tryEmit("جاري فحص العداد الآن…")
        } else {
            viewModelScope.launch {
                val outcome = repository.performCounterCheck(targetCounterKey = targetKey)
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
            val prefs = repository.preferencesFlow.first()
            if (runtime.isCounterChecking(prefs.activeCounterKey) || runtime.isCheckingNow) return@launch
            val lastCheck = prefs.lastCheckTimestampMs
            if (lastCheck != null && System.currentTimeMillis() - lastCheck < 5_000L) return@launch

            if (runtime.isServiceRunning) {
                RedMonitorService.triggerImmediateCheck(
                    context = app,
                    showPersistentNotification = prefs.showPersistentNotification,
                    counterKey = prefs.activeCounterKey,
                )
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
                    "زاد $label بمقدار $deltaText"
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

    fun onCustomElementPicked(
        cssSelector: String,
        elementText: String,
        onResult: (Boolean) -> Unit = {},
    ) {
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
                onResult(true)
            } else {
                val preview = elementText.trim().take(28).ifEmpty { "عنصر فارغ" }
                _messages.tryEmit("العنصر المختار لا يحتوي على رقم صحيح أكبر من الصفر: \"$preview\" — المس الرقم مباشرة")
                onResult(false)
            }
        }
    }

    fun resetToAutoDetection() {
        viewModelScope.launch {
            repository.updateCustomCssSelector("")
            _messages.tryEmit("تمت العودة إلى الاكتشاف التلقائي للعداد")
        }
    }

    fun selectCounter(counterKey: String, onSelected: () -> Unit = {}) {
        val chosenTitle = uiState.value.counters.firstOrNull { it.key == counterKey }?.title
        viewModelScope.launch {
            repository.selectCounter(counterKey)
            if (chosenTitle != null) {
                _messages.tryEmit("العداد النشط: $chosenTitle")
            }
            onSelected()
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
        onCreated: (String) -> Unit = {},
    ) {
        viewModelScope.launch {
            val createdKey = repository.addCustomCounter(
                name = name,
                url = url,
                initialConfig = initialConfig,
                selectAsActive = true,
            )
            _messages.tryEmit("تم حفظ «${name.trim().ifEmpty { "عداد مخصص" }}». المس العداد داخل الصفحة لتحديده")
            onCreated(createdKey)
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
            app.container.notificationHelper.cancelCounterStatusNotification(counterKey)
            val remaining = repository.getCountersSnapshot().filter { it.isMonitoringEnabled }
            val prefs = repository.preferencesFlow.first()
            if (remaining.isEmpty() && repository.runtimeState.value.isServiceRunning) {
                repository.setServiceRunning(false)
                RedMonitorService.cancelWatchdog(app)
                RedMonitorService.stop(app)
                app.container.notificationHelper.cancelServiceStatusNotification()
            } else if (repository.runtimeState.value.isServiceRunning) {
                RedMonitorService.syncNotificationMode(app, prefs.showPersistentNotification)
            }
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

    fun prepareBackupImport(jsonText: String) {
        viewModelScope.launch {
            val payload = repository.parseBackupPreview(jsonText)
            if (payload == null) {
                _messages.tryEmit("تعذر قراءة ملف النسخة الاحتياطية أو أنه غير صالح")
                return@launch
            }
            val hasExisting = repository.hasExistingUserData()
            _pendingBackupPreview.value = PendingBackupPreview(
                payload = payload,
                summary = payload.summarize(),
                hasExistingData = hasExisting,
            )
        }
    }

    fun dismissBackupImport() {
        _pendingBackupPreview.value = null
    }

    fun confirmBackupImport(selection: BackupImportSelection) {
        val preview = _pendingBackupPreview.value ?: return
        if (!selection.hasAnySelected) return
        _pendingBackupPreview.value = null
        viewModelScope.launch {
            val summary = repository.importLocalBackupPayload(preview.payload, selection)
            syncPostBackupImportServices()
            val parts = buildList {
                if (selection.includeSettings) {
                    add("الإعدادات")
                }
                if (selection.includeSnapshotsAndStats && summary.snapshotsCount > 0) {
                    add("${CountFormatter.formatCount(summary.snapshotsCount)} سجل قراءة")
                }
                if (selection.includeCustomCounters && summary.customCountersCount > 0) {
                    add("${CountFormatter.formatCount(summary.customCountersCount)} عداد مخصص")
                }
                if (selection.includeVipData && summary.vipVaultCount > 0) {
                    add("${CountFormatter.formatCount(summary.vipVaultCount)} رقم VIP")
                }
            }
            val detailText = if (parts.isNotEmpty()) " (${parts.joinToString(" • ")})" else ""
            _messages.tryEmit("تمت استعادة النسخة الاحتياطية بنجاح$detailText")
        }
    }

    fun prepareMultipleBackupImports(files: List<Pair<String, String>>) {
        if (files.isEmpty()) return
        viewModelScope.launch {
            val validItems = ArrayList<PendingBatchBackupItem>()
            val invalidNames = ArrayList<String>()
            files.forEachIndexed { index, (fileName, jsonText) ->
                val cleanName = fileName.ifBlank { "ملف ${index + 1}" }
                val payload = repository.parseBackupPreview(jsonText)
                if (payload == null) {
                    invalidNames += cleanName
                } else {
                    validItems += PendingBatchBackupItem(
                        fileName = cleanName,
                        payload = payload,
                        summary = payload.summarize(),
                    )
                }
            }
            if (validItems.isEmpty()) {
                _messages.tryEmit("تعذر قراءة الملفات المختارة أو أنها ليست نسخاً احتياطية صالحة")
                return@launch
            }
            val hasExisting = repository.hasExistingUserData()
            if (validItems.size == 1 && invalidNames.isEmpty()) {
                val single = validItems.first()
                _pendingBackupPreview.value = PendingBackupPreview(
                    payload = single.payload,
                    summary = single.summary,
                    hasExistingData = hasExisting,
                )
                return@launch
            }
            val sortedItems = validItems.sortedBy { item ->
                item.payload.exportedAtMs.takeIf { it > 0L }
                    ?: item.payload.snapshots.maxOfOrNull { it.timestampMs }
                    ?: 0L
            }
            val uniqueSnapshotKeys = HashSet<String>()
            val uniqueCounterKeys = HashSet<String>()
            val uniqueVaultNumbers = HashSet<String>()
            val uniqueRunIds = HashSet<String>()
            sortedItems.forEach { item ->
                val p = item.payload
                p.snapshots.forEach { s ->
                    uniqueSnapshotKeys += "${s.counterKey}|${s.timestampMs}|${s.currentCount}|${s.direction.name}"
                }
                p.customCounters.forEach { c -> uniqueCounterKeys += c.counterKey }
                p.vipVaultEntries?.forEach { v -> uniqueVaultNumbers += v.number }
                p.vipArchivedRuns?.forEach { r -> uniqueRunIds += r.id }
            }
            _pendingBatchBackupPreview.value = PendingBatchBackupPreview(
                items = sortedItems,
                invalidFileNames = invalidNames,
                uniqueSnapshotsCount = uniqueSnapshotKeys.size,
                uniqueCustomCountersCount = uniqueCounterKeys.size,
                uniqueVipVaultCount = uniqueVaultNumbers.size,
                uniqueVipRunsCount = uniqueRunIds.size,
                hasExistingData = hasExisting,
            )
        }
    }

    fun dismissBatchBackupImport() {
        _pendingBatchBackupPreview.value = null
    }

    fun confirmBatchBackupImport(selection: BackupImportSelection) {
        val batch = _pendingBatchBackupPreview.value ?: return
        if (!selection.hasAnySelected || batch.items.isEmpty()) return
        _pendingBatchBackupPreview.value = null
        viewModelScope.launch {
            val summary = repository.importMultipleBackupPayloads(
                payloads = batch.items.map { it.payload },
                selection = selection,
            )
            syncPostBackupImportServices()
            val parts = buildList {
                if (selection.includeSettings) {
                    add("الإعدادات")
                }
                if (selection.includeSnapshotsAndStats && summary.snapshotsCount > 0) {
                    add("${CountFormatter.formatCount(summary.snapshotsCount)} سجل قراءة")
                }
                if (selection.includeCustomCounters && summary.customCountersCount > 0) {
                    add("${CountFormatter.formatCount(summary.customCountersCount)} عداد مخصص")
                }
                if (selection.includeVipData && summary.vipVaultCount > 0) {
                    add("${CountFormatter.formatCount(summary.vipVaultCount)} رقم VIP")
                }
            }
            val detailText = if (parts.isNotEmpty()) " (${parts.joinToString(" • ")})" else ""
            _messages.tryEmit(
                "تم استيراد ${CountFormatter.formatCount(batch.items.size)} نسخ احتياطية بنجاح$detailText"
            )
        }
    }

    private suspend fun syncPostBackupImportServices() {
        val prefs = repository.preferencesFlow.first()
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
        if (prefs.anyMonitoringEnabled) {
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
    }

    fun setFlashDropAlertEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setFlashDropAlertEnabled(enabled)
            _messages.tryEmit(
                if (enabled) "تم تفعيل إنذار عند الزيادة"
                else "تم إيقاف إنذار عند الزيادة"
            )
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

    fun setShowPersistentNotification(enabled: Boolean) {
        viewModelScope.launch {
            repository.setShowPersistentNotification(enabled)
            if (!enabled) {
                app.container.notificationHelper.cancelServiceStatusNotification()
            }
            val state = uiState.value
            if (state.prefs.anyMonitoringEnabled || state.runtime.isServiceRunning) {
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
            _messages.tryEmit("تم إرسال إشعار تجريبي للزيادة المفاجئة")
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

    fun deleteUnchangedSnapshots(counterKey: String, counterLabel: String? = null) {
        viewModelScope.launch {
            val deletedCount = repository.deleteUnchangedSnapshotsByCounterKey(counterKey)
            val label = counterLabel ?: "العداد"
            _messages.tryEmit(
                if (deletedCount > 0) "تم حذف $deletedCount قراءة ثابتة من سجل $label"
                else "لا توجد قراءات ثابتة لحذفها في سجل $label"
            )
        }
    }

    fun deleteErrorSnapshots(counterKey: String, counterLabel: String? = null) {
        viewModelScope.launch {
            val deletedCount = repository.deleteErrorSnapshotsByCounterKey(counterKey)
            val label = counterLabel ?: "العداد"
            _messages.tryEmit(
                if (deletedCount > 0) "تم حذف $deletedCount قراءة خطأ من سجل $label"
                else "لا توجد قراءات خطأ لحذفها في سجل $label"
            )
        }
    }

    fun deleteSmallIncreases(counterKey: String, counterLabel: String? = null) {
        viewModelScope.launch {
            val deletedCount = repository.deleteSmallIncreasesByCounterKey(counterKey)
            val label = counterLabel ?: "العداد"
            _messages.tryEmit(
                if (deletedCount > 0) "تم حذف $deletedCount زيادة بسيطة (١–٩) من سجل $label"
                else "لا توجد زيادات بسيطة (١–٩) لحذفها في سجل $label"
            )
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
