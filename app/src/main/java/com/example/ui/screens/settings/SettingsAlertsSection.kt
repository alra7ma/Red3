package com.example.ui.screens.settings

import com.example.ui.icons.AppIcons
import android.app.TimePickerDialog
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import java.io.FileInputStream
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.util.QuietHoursHelper

@Composable
fun SettingsAlertsContent(
    prefs: MonitorPreferences,
    onFlashDropAlertChange: (Boolean) -> Unit,
    onAutoVipSnapshotChange: (Boolean) -> Unit,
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
    var previewMediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPreviewPlaying by remember { mutableStateOf(false) }

    fun stopTonePreview() {
        runCatching { previewRingtone?.stop() }
        previewRingtone = null
        previewMediaPlayer?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.reset() }
            runCatching { mp.release() }
        }
        previewMediaPlayer = null
        isPreviewPlaying = false
    }

    LaunchedEffect(isPreviewPlaying, previewRingtone, previewMediaPlayer) {
        val ringtone = previewRingtone
        val mp = previewMediaPlayer
        while (isPreviewPlaying && (ringtone != null || mp != null)) {
            kotlinx.coroutines.delay(300L)
            val stillPlaying = (ringtone != null && runCatching { ringtone.isPlaying }.getOrDefault(false)) ||
                (mp != null && runCatching { mp.isPlaying }.getOrDefault(false))
            if (!stillPlaying) {
                isPreviewPlaying = false
                break
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopTonePreview()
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

    // Quiet Sleep Hours
    SettingSwitchRow(
        title = "كتم التنبيهات في وقت النوم",
        checked = prefs.quietHoursEnabled,
        onCheckedChange = onQuietHoursEnabledChange,
        testTag = "switch_quiet_hours",
    )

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
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("quiet_start_time_button"),
            ) {
                Icon(
                    imageVector = AppIcons.Filled.Schedule,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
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
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("quiet_end_time_button"),
            ) {
                Icon(
                    imageVector = AppIcons.Filled.Schedule,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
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
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("test_morning_summary_button"),
        ) {
            Text("تجربة ملخص الصباح")
        }
    }

    SettingsSubtleDivider(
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
        SettingsSectionHeader(
            icon = AppIcons.Filled.MusicNote,
            title = stringResource(R.string.settings_tone_title),
        )
        if (prefs.alertToneUri.isNotBlank()) {
            TextButton(
                onClick = {
                    stopTonePreview()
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
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        ),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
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
                        stopTonePreview()
                    } else {
                        stopTonePreview()
                        val rawUri = prefs.alertToneUri
                        val uri = runCatching {
                            if (rawUri.isNotBlank()) {
                                Uri.parse(rawUri)
                            } else {
                                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                            }
                        }.getOrNull()
                        val started = if (uri != null && uri.scheme.equals("file", ignoreCase = true) && !uri.path.isNullOrBlank()) {
                            runCatching {
                                val mp = MediaPlayer().apply {
                                    setAudioAttributes(
                                        AudioAttributes.Builder()
                                            .setUsage(AudioAttributes.USAGE_ALARM)
                                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                            .build(),
                                    )
                                    FileInputStream(uri.path!!).use { fis ->
                                        setDataSource(fis.fd)
                                    }
                                    setOnCompletionListener {
                                        stopTonePreview()
                                    }
                                    setOnErrorListener { _, _, _ ->
                                        stopTonePreview()
                                        true
                                    }
                                    prepare()
                                    start()
                                }
                                previewMediaPlayer = mp
                                true
                            }.getOrElse {
                                stopTonePreview()
                                false
                            }
                        } else {
                            runCatching {
                                val ringtone = uri?.let { RingtoneManager.getRingtone(context, it) }
                                previewRingtone = ringtone
                                if (ringtone != null) {
                                    ringtone.play()
                                    true
                                } else {
                                    false
                                }
                            }.getOrElse { false }
                        }
                        isPreviewPlaying = started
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
            stopTonePreview()
            runCatching {
                audioFilePickerLauncher.launch(arrayOf("audio/*"))
            }
        },
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("pick_audio_file_button"),
    ) {
        Icon(imageVector = AppIcons.Filled.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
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
        Spacer(modifier = Modifier.width(8.dp))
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
