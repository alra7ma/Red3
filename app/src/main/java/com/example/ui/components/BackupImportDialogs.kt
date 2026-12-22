package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.PendingBackupPreview
import com.example.ui.PendingBatchBackupPreview
import com.example.ui.icons.AppIcons
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald
import com.example.util.BackupImportMode
import com.example.util.BackupImportSelection
import com.example.util.CountFormatter
import com.example.util.TimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SelectiveBackupImportDialog(
    preview: PendingBackupPreview,
    onConfirm: (BackupImportSelection) -> Unit,
    onDismiss: () -> Unit,
) {
    var includeSettings by remember(preview) { mutableStateOf(true) }
    var includeSnapshotsAndStats by remember(preview) { mutableStateOf(true) }
    var includeVipData by remember(preview) { mutableStateOf(true) }
    var includeReserveUsers by remember(preview) { mutableStateOf(true) }
    var importMode by remember(preview) {
        mutableStateOf(
            if (preview.hasExistingData) BackupImportMode.MERGE else BackupImportMode.REPLACE
        )
    }
    val selection = BackupImportSelection(
        includeSettings = includeSettings,
        includeSnapshotsAndStats = includeSnapshotsAndStats,
        includeVipData = includeVipData,
        includeReserveUsers = includeReserveUsers,
        mode = if (preview.hasExistingData) importMode else BackupImportMode.REPLACE,
    )
    val summary = preview.summary
    val vipTotal = summary.vipVaultCount + summary.vipArchivedRunsCount

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "استيراد النسخة الاحتياطية",
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "حدد العناصر التي تريد استعادتها من الملف:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                BackupCategoryCheckRow(
                    title = "الإعدادات والتنبيهات والمظهر",
                    subtitle = "حالة المراقبة، النغمات، الساعات الهادئة، والمظهر",
                    checked = includeSettings,
                    onCheckedChange = { includeSettings = it },
                    testTag = "backup_cat_settings",
                )
                BackupCategoryCheckRow(
                    title = "القراءات والإحصائيات (${CountFormatter.formatCount(summary.snapshotsCount)})",
                    subtitle = "سجل التغيرات والمخطط البياني وإحصائيات ${CountFormatter.formatCount(summary.statsCountersCount)} عداد",
                    checked = includeSnapshotsAndStats,
                    onCheckedChange = { includeSnapshotsAndStats = it },
                    testTag = "backup_cat_snapshots",
                )
                BackupCategoryCheckRow(
                    title = "الأرقام المميزة VIP (${CountFormatter.formatCount(vipTotal)})",
                    subtitle = "خزنة المميز (${CountFormatter.formatCount(summary.vipVaultCount)}) وأرشيف الجولات (${CountFormatter.formatCount(summary.vipArchivedRunsCount)})",
                    checked = includeVipData,
                    onCheckedChange = { includeVipData = it },
                    testTag = "backup_cat_vip",
                )
                BackupCategoryCheckRow(
                    title = "بيانات المستخدمين (${CountFormatter.formatCount(summary.reserveUsersCount)})",
                    subtitle = if (summary.hasReserveUsersPin) {
                        "الاسم، الرقم القومي، خيار إثبات الدفع، والرقم السري"
                    } else {
                        "الاسم، الرقم القومي، وخيار إثبات الدفع"
                    },
                    checked = includeReserveUsers,
                    onCheckedChange = { includeReserveUsers = it },
                    testTag = "backup_cat_users",
                )

                if (preview.hasExistingData) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "طريقة الاستيراد (توجد بيانات حالية):",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = importMode == BackupImportMode.MERGE,
                            onClick = { importMode = BackupImportMode.MERGE },
                            label = { Text("دمج مع الموجود") },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("backup_mode_merge"),
                        )
                        FilterChip(
                            selected = importMode == BackupImportMode.REPLACE,
                            onClick = { importMode = BackupImportMode.REPLACE },
                            label = { Text("حذف الموجود والاستبدال") },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("backup_mode_replace"),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selection) },
                enabled = selection.hasAnySelected,
                modifier = Modifier.testTag("backup_confirm_import_btn"),
            ) {
                Text("استيراد المحدد")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("backup_cancel_import_btn"),
            ) {
                Text("إلغاء")
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BatchBackupImportDialog(
    preview: PendingBatchBackupPreview,
    onConfirm: (BackupImportSelection) -> Unit,
    onDismiss: () -> Unit,
) {
    var includeSettings by remember(preview) { mutableStateOf(true) }
    var includeSnapshotsAndStats by remember(preview) { mutableStateOf(true) }
    var includeVipData by remember(preview) { mutableStateOf(true) }
    var includeReserveUsers by remember(preview) { mutableStateOf(true) }
    var importMode by remember(preview) {
        mutableStateOf(
            if (preview.hasExistingData) BackupImportMode.MERGE else BackupImportMode.REPLACE
        )
    }
    val selection = BackupImportSelection(
        includeSettings = includeSettings,
        includeSnapshotsAndStats = includeSnapshotsAndStats,
        includeVipData = includeVipData,
        includeReserveUsers = includeReserveUsers,
        mode = if (preview.hasExistingData) importMode else BackupImportMode.REPLACE,
    )
    val vipTotal = preview.uniqueVipVaultCount + preview.uniqueVipRunsCount

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "استيراد ${CountFormatter.formatCount(preview.items.size)} نسخ احتياطية",
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "الملفات الصالحة (${CountFormatter.formatCount(preview.items.size)}):",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = SignalEmerald,
                        )
                        preview.items.forEachIndexed { idx, item ->
                            val dateSuffix = item.payload.exportedAtMs
                                .takeIf { it > 0L }
                                ?.let { " • ${TimeFormatter.formatArabicDayMonthTime12hSec(it)}" }
                                .orEmpty()
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = AppIcons.Filled.Backup,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "${idx + 1}. ${item.fileName} (${CountFormatter.formatCount(item.summary.snapshotsCount)} قراءة$dateSuffix)",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (preview.invalidFileNames.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "ملفات تم تجاهلها (غير صالحة: ${CountFormatter.formatCount(preview.invalidFileNames.size)}): ${preview.invalidFileNames.joinToString("، ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SignalAmber,
                            )
                        }
                    }
                }

                Text(
                    text = "سيتم دمج النسخ بالترتيب الزمني وإزالة التكرارات تلقائياً:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                BackupCategoryCheckRow(
                    title = "الإعدادات والتنبيهات والمظهر (من أحدث نسخة)",
                    subtitle = "تطبيق إعدادات أحدث ملف في الدفعة ودمج إعدادات العدادات",
                    checked = includeSettings,
                    onCheckedChange = { includeSettings = it },
                    testTag = "batch_backup_cat_settings",
                )
                BackupCategoryCheckRow(
                    title = "القراءات والإحصائيات (${CountFormatter.formatCount(preview.uniqueSnapshotsCount)} فريدة)",
                    subtitle = "تجميع كافة القراءات بدون تكرار وإعادة احتساب المخطط والإحصائيات",
                    checked = includeSnapshotsAndStats,
                    onCheckedChange = { includeSnapshotsAndStats = it },
                    testTag = "batch_backup_cat_snapshots",
                )
                BackupCategoryCheckRow(
                    title = "الأرقام المميزة VIP (${CountFormatter.formatCount(vipTotal)})",
                    subtitle = "خزنة المميز (${CountFormatter.formatCount(preview.uniqueVipVaultCount)}) وأرشيف الجولات (${CountFormatter.formatCount(preview.uniqueVipRunsCount)})",
                    checked = includeVipData,
                    onCheckedChange = { includeVipData = it },
                    testTag = "batch_backup_cat_vip",
                )
                BackupCategoryCheckRow(
                    title = "بيانات المستخدمين (${CountFormatter.formatCount(preview.uniqueReserveUsersCount)})",
                    subtitle = if (preview.hasReserveUsersPin) {
                        "تجميع المستخدمين بدون تكرار واستعادة الرقم السري من أحدث نسخة"
                    } else {
                        "تجميع المستخدمين بدون تكرار (الاسم، الرقم القومي، إثبات الدفع)"
                    },
                    checked = includeReserveUsers,
                    onCheckedChange = { includeReserveUsers = it },
                    testTag = "batch_backup_cat_users",
                )

                if (preview.hasExistingData) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "طريقة الاستيراد (توجد بيانات حالية):",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = importMode == BackupImportMode.MERGE,
                            onClick = { importMode = BackupImportMode.MERGE },
                            label = { Text("دمج مع الموجود") },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("batch_backup_mode_merge"),
                        )
                        FilterChip(
                            selected = importMode == BackupImportMode.REPLACE,
                            onClick = { importMode = BackupImportMode.REPLACE },
                            label = { Text("استبدال الموجود بالدفعة") },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("batch_backup_mode_replace"),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selection) },
                enabled = selection.hasAnySelected,
                modifier = Modifier.testTag("batch_backup_confirm_import_btn"),
            ) {
                Text("استيراد الدفعة (${CountFormatter.formatCount(preview.items.size)})")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("batch_backup_cancel_import_btn"),
            ) {
                Text("إلغاء")
            }
        },
    )
}

@Composable
private fun BackupCategoryCheckRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (checked) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        },
        border = BorderStroke(
            1.dp,
            if (checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onCheckedChange(!checked) }
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
