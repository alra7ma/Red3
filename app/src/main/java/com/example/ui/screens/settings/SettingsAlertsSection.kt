package com.example.ui.screens.settings

import com.example.ui.icons.AppIcons
import android.app.TimePickerDialog
import android.content.Intent
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.MonitorPreferences
import com.example.ui.theme.SignalAmber
import com.example.util.QuietHoursHelper

@Composable
fun SettingsAlertsContent(
    prefs: MonitorPreferences,
    onFlashDropAlertChange: (Boolean) -> Unit,
    onAutoVipSnapshotChange: (Boolean) -> Unit,
    onPersistentNotificationChange: (Boolean) -> Unit,
    onQuietHoursEnabledChange: (Boolean) -> Unit,
    onQuietStartMinutesChange: (Int) -> Unit,
    onQuietEndMinutesChange: (Int) -> Unit,
    onMorningSummaryEnabledChange: (Boolean) -> Unit,
    onTestMorningSummary: () -> Unit,
    onVibrationChange: (Boolean) -> Unit,
    onSelectAlertTone: (uri: String, title: String) -> Unit,
    onTestAlert: () -> Unit,
) {
    val context = LocalContext.current
    var previewRingtone by remember { mutableStateOf<Ringtone?>(null) }
    var isPreviewPlaying by remember { mutableStateOf(false) }

    LaunchedEffect(isPreviewPlaying, previewRingtone) {
        val ringtone = previewRingtone
        while (isPreviewPlaying && ringtone != null) {
            kotlinx.coroutines.delay(300L)
            if (runCatching { ringtone.isPlaying }.getOrDefault(false).not()) {
                isPreviewPlaying = false
                break
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { previewRingtone?.stop() }
            previewRingtone = null
        }
    }

    val audioFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            val previousUriString = prefs.alertToneUri
            if (previousUriString.isNotBlank() && previousUriString != uri.toString()) {
                runCatching {
                    val prevUri = Uri.parse(previousUriString)
                    if (prevUri.scheme == "content") {
                        context.contentResolver.releasePersistableUriPermission(
                            prevUri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION,
                        )
                    }
                }
            }
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val displayName = resolveAudioFileName(context, uri) ?: "ملف صوتي مخصص"
            onSelectAlertTone(uri.toString(), displayName)
        }
    }

    SettingSwitchRow(
        title = "الفرز التلقائي عند القفزات",
        checked = prefs.autoVipSnapshotOnDropEnabled,
        onCheckedChange = onAutoVipSnapshotChange,
        testTag = "switch_auto_vip_snapshot",
    )
    SettingSwitchRow(
        title = stringResource(R.string.settings_persistent_notification),
        checked = prefs.showPersistentNotification,
        onCheckedChange = onPersistentNotificationChange,
        testTag = "switch_persistent_notification",
    )

    // Quiet Sleep Hours
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = AppIcons.Filled.Bedtime,
                contentDescription = null,
                tint = if (prefs.quietHoursEnabled) SignalAmber else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "كتم التنبيهات في وقت النوم",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
        }
        Switch(
            checked = prefs.quietHoursEnabled,
            onCheckedChange = onQuietHoursEnabledChange,
            modifier = Modifier.testTag("switch_quiet_hours"),
        )
    }

    if (prefs.quietHoursEnabled) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = {
                    TimePickerDialog(
                        context,
                        { _, hour, minute -> onQuietStartMinutesChange(hour * 60 + minute) },
                        prefs.quietStartMinutes / 60,
                        prefs.quietStartMinutes % 60,
                        DateFormat.is24HourFormat(context),
                    ).show()
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("quiet_start_time_button"),
            ) {
                Icon(
                    imageVector = AppIcons.Filled.Schedule,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "من ${QuietHoursHelper.formatMinutes12h(prefs.quietStartMinutes)}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            OutlinedButton(
                onClick = {
                    TimePickerDialog(
                        context,
                        { _, hour, minute -> onQuietEndMinutesChange(hour * 60 + minute) },
                        prefs.quietEndMinutes / 60,
                        prefs.quietEndMinutes % 60,
                        DateFormat.is24HourFormat(context),
                    ).show()
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("quiet_end_time_button"),
            ) {
                Icon(
                    imageVector = AppIcons.Filled.Schedule,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "إلى ${QuietHoursHelper.formatMinutes12h(prefs.quietEndMinutes)}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        SettingSwitchRow(
            title = "ملخص ${QuietHoursHelper.formatMinutes12h(prefs.quietEndMinutes)}",
            checked = prefs.morningSummaryEnabled,
            onCheckedChange = onMorningSummaryEnabledChange,
            testTag = "switch_morning_summary",
        )

        FilledTonalButton(
            onClick = onTestMorningSummary,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("test_morning_summary_button"),
        ) {
            Text("تجربة ملخص الصباح")
        }
    }

    HorizontalDivider(
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
        modifier = Modifier.testTag("alerts_group_divider"),
    )

    SettingSwitchRow(
        title = "إنذار عند الزيادة",
        checked = prefs.flashDropAlertEnabled,
        onCheckedChange = onFlashDropAlertChange,
        testTag = "switch_flash_drop",
    )
    SettingSwitchRow(
        title = stringResource(R.string.settings_vibration),
        checked = prefs.vibrationEnabled,
        onCheckedChange = onVibrationChange,
        testTag = "switch_vibration",
    )

    // Alert Tone Selection
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = AppIcons.Filled.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.settings_tone_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
        }
        if (prefs.alertToneUri.isNotBlank()) {
            TextButton(
                onClick = {
                    runCatching { previewRingtone?.stop() }
                    isPreviewPlaying = false
                    onSelectAlertTone("", "النغمة الافتراضية")
                },
                modifier = Modifier.testTag("reset_tone_button"),
            ) {
                Text("افتراضي")
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "النغمة الحالية",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = prefs.alertToneTitle,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("selected_tone_title"),
                )
            }
            IconButton(
                onClick = {
                    if (isPreviewPlaying) {
                        runCatching { previewRingtone?.stop() }
                        isPreviewPlaying = false
                    } else {
                        runCatching { previewRingtone?.stop() }
                        val uri = runCatching {
                            if (prefs.alertToneUri.isNotBlank()) {
                                Uri.parse(prefs.alertToneUri)
                            } else {
                                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                            }
                        }.getOrNull()
                        val started = runCatching {
                            val ringtone = uri?.let { RingtoneManager.getRingtone(context, it) }
                            previewRingtone = ringtone
                            if (ringtone != null) {
                                ringtone.play()
                                true
                            } else {
                                false
                            }
                        }.getOrElse { false }
                        isPreviewPlaying = started
                        if (!started) {
                            Toast.makeText(context, "تعذر تشغيل النغمة المحددة", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier.testTag("preview_tone_button"),
            ) {
                Icon(
                    imageVector = if (isPreviewPlaying) AppIcons.Filled.Stop else Icons.Filled.PlayArrow,
                    contentDescription = if (isPreviewPlaying) "إيقاف المعاينة" else "معاينة النغمة",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }

    OutlinedButton(
        onClick = {
            runCatching { previewRingtone?.stop() }
            isPreviewPlaying = false
            runCatching {
                audioFilePickerLauncher.launch(arrayOf("audio/*"))
            }.onFailure {
                Toast.makeText(context, "تعذر فتح منتقي الملفات الصوتية", Toast.LENGTH_SHORT).show()
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("pick_audio_file_button"),
    ) {
        Icon(imageVector = AppIcons.Filled.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = "اختيار ملف صوتي", maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

    Button(
        onClick = onTestAlert,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("test_alert_button"),
        shape = MaterialTheme.shapes.medium,
    ) {
        Icon(
            imageVector = AppIcons.Filled.NotificationsActive,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = stringResource(R.string.btn_test_alert), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun resolveAudioFileName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
    }.getOrNull() ?: uri.lastPathSegment
}
