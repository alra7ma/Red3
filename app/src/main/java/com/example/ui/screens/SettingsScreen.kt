package com.example.ui.screens

import com.example.ui.icons.AppIcons
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppThemeMode
import com.example.model.AppThemePalette
import com.example.model.CheckoutAutofillProfile
import com.example.model.CounterAccentPalette
import com.example.model.CounterCategory
import com.example.model.CounterConfig
import com.example.model.CounterProfile
import com.example.model.FloatingOverlayConfig
import com.example.model.MonitorPreferences
import com.example.model.MonitorPreset
import com.example.model.SniperRule
import com.example.ui.components.CheckoutProfileDialog
import com.example.ui.components.CounterConfigDialog
import com.example.ui.components.PatternDialogMode
import com.example.ui.components.PatternLockDialog
import com.example.ui.components.SniperRuleDialog
import com.example.ui.screens.settings.SettingsAccordionCard
import com.example.ui.screens.settings.SettingsAlertsContent
import com.example.ui.screens.settings.SettingsAppearanceSystemContent
import com.example.ui.screens.settings.SettingsMonitoringContent
import com.example.ui.screens.settings.SettingsSniperSecurityContent
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald

private enum class SettingsAccordionSection {
    MONITORING,
    ALERTS,
    SECURITY,
    SYSTEM,
}

private enum class SettingsPatternAction {
    CREATE_NEW,
    VERIFY_UNLOCK,
    VERIFY_BEFORE_CHANGE,
    VERIFY_BEFORE_DISABLE,
}

@Composable
fun SettingsScreen(
    prefs: MonitorPreferences,
    counters: List<CounterProfile>,
    isIgnoringBatteryOptimizations: Boolean,
    isBackgroundDataUnrestricted: Boolean,
    hasOverlayPermission: Boolean,
    isCheckoutUnlocked: Boolean,
    formatInterval: (Int) -> String,
    onSelectInterval: (Int) -> Unit,
    onNotifyIncreaseChange: (Boolean) -> Unit,
    onNotifyDecreaseChange: (Boolean) -> Unit,
    onFlashDropAlertChange: (Boolean) -> Unit,
    onFlashDropMinDeltaChange: (Long) -> Unit,
    onAutoVipSnapshotChange: (Boolean) -> Unit,
    onPersistentNotificationChange: (Boolean) -> Unit,
    onSnoozeAlerts: (Int) -> Unit,
    onClearAlertSnooze: () -> Unit,
    onQuietHoursEnabledChange: (Boolean) -> Unit,
    onQuietStartMinutesChange: (Int) -> Unit,
    onQuietEndMinutesChange: (Int) -> Unit,
    onMorningSummaryEnabledChange: (Boolean) -> Unit,
    onTestMorningSummary: () -> Unit,
    onSoundChange: (Boolean) -> Unit,
    onVibrationChange: (Boolean) -> Unit,
    onSelectAlertTone: (uri: String, title: String) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onThemePaletteChange: (AppThemePalette) -> Unit,
    onRequestIgnoreBatteryOptimizations: () -> Unit,
    onRequestUnrestrictedData: () -> Unit,
    onFloatingOverlayChange: (Boolean) -> Unit,
    onFloatingOverlayConfigChange: (FloatingOverlayConfig) -> Unit = {},
    onRequestOverlayPermission: () -> Unit,
    onTestAlert: () -> Unit,
    onParallelMonitoringChange: (Boolean) -> Unit,
    onCounterParallelChange: (counterKey: String, enabled: Boolean) -> Unit,
    onSelectCounter: (counterKey: String) -> Unit,
    onUpdateCounterConfig: (counterKey: String, config: CounterConfig) -> Unit,
    onUpdateSniperRule: (counterKey: String, rule: SniperRule) -> Unit,
    onTestSniperAlarm: () -> Unit,
    onOpenVipNumbers: (MonitorPreset) -> Unit,
    onAddCustomCounter: (name: String, url: String, initialConfig: CounterConfig) -> Unit,
    onUpdateCustomCounter: (counterKey: String, name: String, url: String) -> Unit,
    onDeleteCustomCounter: (counterKey: String) -> Unit,
    onOpenLivePickerForCounter: (counterKey: String) -> Unit,
    onClearCustomSelector: () -> Unit,
    onSaveCheckoutProfile: (CheckoutAutofillProfile) -> Unit,
    onSelectCheckoutProfile: (profileId: String) -> Unit,
    onDeleteCheckoutProfile: (profileId: String) -> Unit,
    onSaveCheckoutPattern: suspend (List<Int>) -> Boolean,
    onUnlockCheckoutPattern: suspend (List<Int>) -> Boolean,
    onVerifyCurrentPattern: suspend (List<Int>) -> Boolean,
    onDisableCheckoutPattern: () -> Unit,
    onLockCheckoutSession: () -> Unit,
    onAutoLockBackgroundChange: (Boolean) -> Unit,
    onOpenTurboCheckout: () -> Unit,
    onReplayOnboarding: () -> Unit,
    onExportLocalBackup: () -> Unit,
    onImportLocalBackup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expandedSections by remember {
        mutableStateOf(setOf(SettingsAccordionSection.MONITORING))
    }

    fun toggleSection(section: SettingsAccordionSection) {
        expandedSections = if (section in expandedSections) {
            expandedSections - section
        } else {
            expandedSections + section
        }
    }

    var showAddCustomDialog by remember { mutableStateOf(false) }
    var editingCounter by remember { mutableStateOf<CounterProfile?>(null) }
    var configDialogCounter by remember { mutableStateOf<CounterProfile?>(null) }
    var sniperDialogCounter by remember { mutableStateOf<CounterProfile?>(null) }
    var editingCheckoutProfile by remember { mutableStateOf<CheckoutAutofillProfile?>(null) }
    var isCreatingNewCheckoutProfile by remember { mutableStateOf(false) }
    var patternFlowRequest by remember { mutableStateOf<SettingsPatternAction?>(null) }
    var pendingUnlockedProfileAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var dialogNameInput by remember { mutableStateOf("") }
    var dialogUrlInput by remember { mutableStateOf("") }
    var dialogError by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val sensitiveProfilesVisible = editingCheckoutProfile != null ||
        ((SettingsAccordionSection.SECURITY in expandedSections) && (!prefs.isCheckoutPatternEnabled || isCheckoutUnlocked))
    DisposableEffect(context, sensitiveProfilesVisible) {
        val window = context.findActivityOrNull()?.window
        if (sensitiveProfilesVisible) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            onDispose {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        } else {
            onDispose {}
        }
    }

    val customCounters = remember(counters) { counters.filter { !it.isBuiltIn } }

    fun runWithPatternUnlockCheck(action: () -> Unit) {
        if (!prefs.isCheckoutPatternEnabled || isCheckoutUnlocked) {
            action()
        } else {
            pendingUnlockedProfileAction = action
            patternFlowRequest = SettingsPatternAction.VERIFY_UNLOCK
        }
    }

    editingCheckoutProfile?.let { targetProfile ->
        CheckoutProfileDialog(
            initialProfile = targetProfile,
            isNewProfile = isCreatingNewCheckoutProfile,
            onDismiss = {
                editingCheckoutProfile = null
                isCreatingNewCheckoutProfile = false
            },
            onSave = onSaveCheckoutProfile,
        )
    }

    patternFlowRequest?.let { flow ->
        when (flow) {
            SettingsPatternAction.CREATE_NEW -> {
                PatternLockDialog(
                    mode = PatternDialogMode.CREATE,
                    title = "إعداد قفل النقش للبيانات",
                    subtitle = "ارسم النقش (٤ نقاط على الأقل)",
                    onDismiss = { patternFlowRequest = null },
                    onPatternConfirmed = { dots -> onSaveCheckoutPattern(dots) },
                )
            }
            SettingsPatternAction.VERIFY_UNLOCK -> {
                PatternLockDialog(
                    mode = PatternDialogMode.VERIFY,
                    title = "فك قفل بيانات الحجز",
                    subtitle = "ارسم النقش المحفوظ لعرض أو تعديل بيانات الأشخاص",
                    persistedFailedAttempts = prefs.patternFailedAttempts,
                    persistedLockoutUntilMs = prefs.patternLockoutUntilMs,
                    onDismiss = {
                        patternFlowRequest = null
                        pendingUnlockedProfileAction = null
                    },
                    onVerifyPattern = onUnlockCheckoutPattern,
                    onPatternConfirmed = {
                        pendingUnlockedProfileAction?.invoke()
                        pendingUnlockedProfileAction = null
                    },
                )
            }
            SettingsPatternAction.VERIFY_BEFORE_CHANGE -> {
                PatternLockDialog(
                    mode = PatternDialogMode.VERIFY,
                    title = "تأكيد النقش الحالي",
                    subtitle = "ارسم النقش الحالي أولاً قبل تغييره",
                    persistedFailedAttempts = prefs.patternFailedAttempts,
                    persistedLockoutUntilMs = prefs.patternLockoutUntilMs,
                    onDismiss = { patternFlowRequest = null },
                    onVerifyPattern = onVerifyCurrentPattern,
                    onPatternConfirmed = {
                        patternFlowRequest = SettingsPatternAction.CREATE_NEW
                    },
                )
            }
            SettingsPatternAction.VERIFY_BEFORE_DISABLE -> {
                PatternLockDialog(
                    mode = PatternDialogMode.VERIFY,
                    title = "تأكيد إلغاء قفل النقش",
                    subtitle = "ارسم النقش الحالي لإلغاء الحماية",
                    persistedFailedAttempts = prefs.patternFailedAttempts,
                    persistedLockoutUntilMs = prefs.patternLockoutUntilMs,
                    onDismiss = { patternFlowRequest = null },
                    onVerifyPattern = onVerifyCurrentPattern,
                    onPatternConfirmed = { onDisableCheckoutPattern() },
                )
            }
        }
    }

    configDialogCounter?.let { targetCounter ->
        CounterConfigDialog(
            counter = targetCounter,
            formatInterval = formatInterval,
            onDismiss = { configDialogCounter = null },
            onSave = { updatedConfig -> onUpdateCounterConfig(targetCounter.key, updatedConfig) },
        )
    }

    sniperDialogCounter?.let { targetCounter ->
        SniperRuleDialog(
            counter = targetCounter,
            onDismiss = { sniperDialogCounter = null },
            onSaveRule = { rule -> onUpdateSniperRule(targetCounter.key, rule) },
            onTestAlarm = onTestSniperAlarm,
        )
    }

    if (showAddCustomDialog || editingCounter != null) {
        val isEditing = editingCounter != null
        AlertDialog(
            onDismissRequest = {
                showAddCustomDialog = false
                editingCounter = null
            },
            title = {
                Text(
                    text = if (isEditing) "تعديل العداد المخصص" else "إضافة عداد مخصص جديد",
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isEditing) {
                            "تعديل الاسم أو الرابط"
                        } else {
                            "أدخل اسم العداد ورابط الصفحة"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!isEditing) {
                        FilterChip(
                            selected = dialogUrlInput.trim() == "https://www.indexmundi.com/clocks/indicator/population/egypt",
                            onClick = {
                                dialogNameInput = "الساعة السكانية - مصر"
                                dialogUrlInput = "https://www.indexmundi.com/clocks/indicator/population/egypt"
                                dialogError = null
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = AppIcons.Filled.Bolt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = { Text("الساعة السكانية - مصر (IndexMundi)") },
                            modifier = Modifier.testTag("custom_preset_egypt_population_chip"),
                        )
                    }
                    OutlinedTextField(
                        value = dialogNameInput,
                        onValueChange = {
                            dialogNameInput = it
                            dialogError = null
                        },
                        label = { Text("اسم العداد") },
                        placeholder = { Text("مثلاً: الساعة السكانية - مصر") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_setup_name_input"),
                    )
                    OutlinedTextField(
                        value = dialogUrlInput,
                        onValueChange = {
                            dialogUrlInput = it
                            dialogError = null
                        },
                        label = { Text("رابط الصفحة") },
                        placeholder = { Text("https://www.indexmundi.com/clocks/indicator/population/egypt") },
                        isError = dialogError != null,
                        supportingText = dialogError?.let { err -> { Text(err) } },
                        singleLine = false,
                        maxLines = 4,
                        textStyle = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_setup_url_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val normalized = normalizeCustomHttpsUrl(dialogUrlInput)
                        val cleanName = dialogNameInput.trim()
                        if (cleanName.isEmpty()) {
                            dialogError = "يرجى إدخال اسم واضح للعداد"
                        } else if (normalized == null) {
                            dialogError = "يرجى إدخال رابط صحيح يبدأ بـ https://"
                        } else {
                            val targetEdit = editingCounter
                            showAddCustomDialog = false
                            editingCounter = null
                            if (targetEdit != null) {
                                onUpdateCustomCounter(targetEdit.key, cleanName, normalized)
                            } else {
                                val isPopulationClock = normalized.contains("indexmundi.com/clocks", ignoreCase = true) ||
                                    normalized.contains("population", ignoreCase = true)
                                val initialConfig = if (isPopulationClock) {
                                    CounterConfig(
                                        intervalSecondsOverride = 15,
                                        minAlertDelta = 1L,
                                        alertCooldownSeconds = 30,
                                        accentColorArgb = CounterAccentPalette.TEAL_ARGB,
                                        category = CounterCategory.POPULATION,
                                    )
                                } else {
                                    CounterConfig()
                                }
                                onAddCustomCounter(cleanName, normalized, initialConfig)
                            }
                        }
                    },
                    modifier = Modifier.testTag("custom_setup_next_button"),
                ) {
                    Text(if (isEditing) "حفظ التعديلات" else "التالي: تحديد العداد")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAddCustomDialog = false
                        editingCounter = null
                    },
                    modifier = Modifier.testTag("custom_setup_cancel_button"),
                ) {
                    Text("إلغاء")
                }
            },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SettingsAccordionCard(
                title = stringResource(R.string.settings_section_monitoring_title),
                subtitle = stringResource(R.string.settings_section_monitoring_sub),
                icon = AppIcons.Filled.Layers,
                expanded = SettingsAccordionSection.MONITORING in expandedSections,
                onToggleExpand = { toggleSection(SettingsAccordionSection.MONITORING) },
                sectionTag = "settings_section_monitoring",
                badgeText = "${counters.size} عدادات",
            ) {
                SettingsMonitoringContent(
                    prefs = prefs,
                    counters = counters,
                    customCounters = customCounters,
                    formatInterval = formatInterval,
                    onSelectInterval = onSelectInterval,
                    onParallelMonitoringChange = onParallelMonitoringChange,
                    onCounterParallelChange = onCounterParallelChange,
                    onSelectCounter = onSelectCounter,
                    onOpenCounterConfig = { configDialogCounter = it },
                    onOpenSniperConfig = { sniperDialogCounter = it },
                    onOpenVipNumbers = onOpenVipNumbers,
                    onOpenLivePickerForCounter = onOpenLivePickerForCounter,
                    onEditCustomCounter = { custom ->
                        editingCounter = custom
                        dialogNameInput = custom.title
                        dialogUrlInput = custom.url
                        dialogError = null
                    },
                    onDeleteCustomCounter = onDeleteCustomCounter,
                    onClearCustomSelector = onClearCustomSelector,
                    onAddCustomCounterClick = {
                        editingCounter = null
                        dialogNameInput = "عداد مخصص ${customCounters.size + 1}"
                        dialogUrlInput = ""
                        dialogError = null
                        showAddCustomDialog = true
                    },
                )
            }
        }

        item {
            val alertsBadge = if (prefs.quietHoursEnabled) "كتم النوم" else null
            SettingsAccordionCard(
                title = stringResource(R.string.settings_section_alerts_title),
                subtitle = stringResource(R.string.settings_section_alerts_sub),
                icon = AppIcons.Filled.NotificationsActive,
                expanded = SettingsAccordionSection.ALERTS in expandedSections,
                onToggleExpand = { toggleSection(SettingsAccordionSection.ALERTS) },
                sectionTag = "settings_section_alerts",
                badgeText = alertsBadge,
                accentColor = if (prefs.quietHoursEnabled) SignalAmber else MaterialTheme.colorScheme.primary,
            ) {
                SettingsAlertsContent(
                    prefs = prefs,
                    onNotifyIncreaseChange = onNotifyIncreaseChange,
                    onNotifyDecreaseChange = onNotifyDecreaseChange,
                    onFlashDropAlertChange = onFlashDropAlertChange,
                    onFlashDropMinDeltaChange = onFlashDropMinDeltaChange,
                    onAutoVipSnapshotChange = onAutoVipSnapshotChange,
                    onPersistentNotificationChange = onPersistentNotificationChange,
                    onSnoozeAlerts = onSnoozeAlerts,
                    onClearAlertSnooze = onClearAlertSnooze,
                    onQuietHoursEnabledChange = onQuietHoursEnabledChange,
                    onQuietStartMinutesChange = onQuietStartMinutesChange,
                    onQuietEndMinutesChange = onQuietEndMinutesChange,
                    onMorningSummaryEnabledChange = onMorningSummaryEnabledChange,
                    onTestMorningSummary = onTestMorningSummary,
                    onSoundChange = onSoundChange,
                    onVibrationChange = onVibrationChange,
                    onSelectAlertTone = onSelectAlertTone,
                    onTestAlert = onTestAlert,
                )
            }
        }

        item {
            val lockedOut = prefs.isCheckoutPatternEnabled && !isCheckoutUnlocked
            val secBadge = when {
                lockedOut -> "مقفل"
                prefs.isCheckoutPatternEnabled -> "محمي"
                else -> "${prefs.checkoutProfiles.size} ملف"
            }
            SettingsAccordionCard(
                title = stringResource(R.string.settings_section_security_title),
                subtitle = stringResource(R.string.settings_section_security_sub),
                icon = Icons.Filled.Lock,
                expanded = SettingsAccordionSection.SECURITY in expandedSections,
                onToggleExpand = { toggleSection(SettingsAccordionSection.SECURITY) },
                sectionTag = "settings_section_security",
                badgeText = secBadge,
                accentColor = if (prefs.isCheckoutPatternEnabled) SignalAmber else SignalEmerald,
            ) {
                SettingsSniperSecurityContent(
                    prefs = prefs,
                    isCheckoutUnlocked = isCheckoutUnlocked,
                    onEnablePatternClick = { patternFlowRequest = SettingsPatternAction.CREATE_NEW },
                    onDisablePatternClick = { patternFlowRequest = SettingsPatternAction.VERIFY_BEFORE_DISABLE },
                    onChangePatternClick = { patternFlowRequest = SettingsPatternAction.VERIFY_BEFORE_CHANGE },
                    onUnlockProfilesClick = {
                        pendingUnlockedProfileAction = null
                        patternFlowRequest = SettingsPatternAction.VERIFY_UNLOCK
                    },
                    onLockSessionClick = onLockCheckoutSession,
                    onAutoLockBackgroundChange = onAutoLockBackgroundChange,
                    onSelectCheckoutProfile = onSelectCheckoutProfile,
                    onEditCheckoutProfile = { profileItem ->
                        runWithPatternUnlockCheck {
                            isCreatingNewCheckoutProfile = false
                            editingCheckoutProfile = profileItem
                        }
                    },
                    onDeleteCheckoutProfile = { profileId ->
                        runWithPatternUnlockCheck { onDeleteCheckoutProfile(profileId) }
                    },
                    onAddCheckoutProfileClick = {
                        runWithPatternUnlockCheck {
                            isCreatingNewCheckoutProfile = true
                            editingCheckoutProfile = CheckoutAutofillProfile()
                        }
                    },
                    onOpenTurboCheckout = onOpenTurboCheckout,
                )
            }
        }

        item {
            SettingsAccordionCard(
                title = stringResource(R.string.settings_section_system_title),
                subtitle = stringResource(R.string.settings_section_system_sub),
                icon = AppIcons.Filled.Tune,
                expanded = SettingsAccordionSection.SYSTEM in expandedSections,
                onToggleExpand = { toggleSection(SettingsAccordionSection.SYSTEM) },
                sectionTag = "settings_section_system",
                badgeText = if (prefs.floatingOverlayEnabled && hasOverlayPermission) "عائم نشط" else null,
            ) {
                SettingsAppearanceSystemContent(
                    prefs = prefs,
                    counters = counters,
                    isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                    isBackgroundDataUnrestricted = isBackgroundDataUnrestricted,
                    hasOverlayPermission = hasOverlayPermission,
                    onThemeModeChange = onThemeModeChange,
                    onThemePaletteChange = onThemePaletteChange,
                    onRequestIgnoreBatteryOptimizations = onRequestIgnoreBatteryOptimizations,
                    onRequestUnrestrictedData = onRequestUnrestrictedData,
                    onFloatingOverlayChange = onFloatingOverlayChange,
                    onFloatingOverlayConfigChange = onFloatingOverlayConfigChange,
                    onRequestOverlayPermission = onRequestOverlayPermission,
                    onReplayOnboarding = onReplayOnboarding,
                    onExportLocalBackup = onExportLocalBackup,
                    onImportLocalBackup = onImportLocalBackup,
                )
            }
        }
    }
}

private fun normalizeCustomHttpsUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val candidate = if (trimmed.contains("://")) trimmed else "https://$trimmed"
    if (!candidate.startsWith("https://")) return null
    val host = runCatching { Uri.parse(candidate).host }.getOrNull()
    return if (!host.isNullOrBlank() && host.contains('.')) candidate else null
}

private tailrec fun Context.findActivityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}
