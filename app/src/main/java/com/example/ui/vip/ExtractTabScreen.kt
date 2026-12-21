package com.example.ui.vip

import com.example.ui.icons.AppIcons
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.GeminiCosmicDark
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald
import com.example.util.TimeFormatter
import com.example.vip.VipArchivedRun
import com.example.vip.VipNumbersUiState
import com.example.vip.VipNumbersViewModel
import com.example.vip.VipRunArchiveSerializer

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExtractTabScreen(
    uiState: VipNumbersUiState,
    viewModel: VipNumbersViewModel,
) {
    var pendingDeleteRun by remember { mutableStateOf<VipArchivedRun?>(null) }
    var showConfirmClearArchive by remember { mutableStateOf(false) }

    pendingDeleteRun?.let { targetRun ->
        AlertDialog(
            onDismissRequest = { pendingDeleteRun = null },
            title = { Text("حذف الجولة نهائياً", fontWeight = FontWeight.Bold) },
            text = { Text("هل تريد الحذف نهائياً؟") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteArchivedRun(targetRun.id)
                        pendingDeleteRun = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("حذف نهائي")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteRun = null }) {
                    Text("إلغاء")
                }
            },
        )
    }

    if (showConfirmClearArchive) {
        val activeSourceTitle = com.example.vip.vipSourceDisplayTitle(uiState.targetUrl)
        AlertDialog(
            onDismissRequest = { showConfirmClearArchive = false },
            title = { Text("مسح أرشيف $activeSourceTitle", fontWeight = FontWeight.Bold) },
            text = { Text("هل تريد الحذف نهائياً؟") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearArchivedRuns()
                        showConfirmClearArchive = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("مسح الكل")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClearArchive = false }) {
                    Text("إلغاء")
                }
            },
        )
    }

    val cockpitBorderBrush = remember {
        Brush.linearGradient(
            colors = listOf(
                VipColors.GeminiSapphire.copy(alpha = 0.65f),
                VipColors.GeminiViolet.copy(alpha = 0.55f),
            )
        )
    }
    val cockpitBgBrush = remember {
        Brush.linearGradient(
            colors = listOf(
                VipColors.GeminiSapphire.copy(alpha = 0.18f),
                VipColors.GeminiViolet.copy(alpha = 0.14f),
                Color(0xF00A0D16),
            )
        )
    }
    val cockpitBadgeBrush = remember {
        Brush.linearGradient(
            colors = listOf(VipColors.GeminiSapphire, VipColors.GeminiViolet)
        )
    }
    val stopActionBrush = remember {
        Brush.linearGradient(
            colors = listOf(Color(0xFFD32F2F), Color(0xFFB71C1C))
        )
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "extract_cockpit") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = GeminiCosmicDark),
                    border = BorderStroke(1.dp, cockpitBorderBrush),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(cockpitBgBrush)
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(cockpitBadgeBrush),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                Text(
                                    text = "فرز الأرقام المميزة",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                            }
                        }

                        if (uiState.pageLoadPercent in 1..99 && !uiState.progress.isRunning) {
                            LinearProgressIndicator(
                                progress = { uiState.pageLoadPercent / 100f },
                                modifier = Modifier.fillMaxWidth(),
                                color = VipColors.GeminiSapphire,
                                trackColor = Color.White.copy(alpha = 0.12f),
                            )
                        }

                        if (uiState.progress.isRunning || uiState.isAnalyzing) {
                            val telemetry = uiState.analysisTelemetry
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (uiState.isAnalyzing) {
                                            if (telemetry.totalCount > 0) {
                                                "فرز فائق السرعة (${telemetry.analyzedCount}/${telemetry.totalCount} • ${telemetry.itemsPerSecond} رقم/ث)"
                                            } else {
                                                "جاري الفرز والتصنيف…"
                                            }
                                        } else {
                                            uiState.progress.statusText.ifBlank { "جاري الفرز…" }
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (uiState.progress.isRunning) {
                                        TextButton(
                                            onClick = viewModel::stopBatchScrollExtraction,
                                            colors = ButtonDefaults.textButtonColors(
                                                contentColor = Color(0xFFFF8A80),
                                            ),
                                            modifier = Modifier.testTag("vip_banner_stop_button"),
                                        ) {
                                            Icon(
                                                imageVector = AppIcons.Filled.Stop,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("إيقاف")
                                        }
                                    }
                                }
                                val activeTarget = uiState.progress.targetCount?.takeIf { it > 0L }
                                if (uiState.isAnalyzing && telemetry.totalCount > 0) {
                                    LinearProgressIndicator(
                                        progress = { telemetry.fraction },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("vip_parallel_telemetry_progress"),
                                        color = SignalEmerald,
                                        trackColor = Color.White.copy(alpha = 0.12f),
                                    )
                                } else if (!uiState.isAnalyzing && activeTarget != null && uiState.progress.detectedCount > 0) {
                                    LinearProgressIndicator(
                                        progress = {
                                            (uiState.progress.detectedCount.toFloat() / activeTarget.toFloat())
                                                .coerceIn(0f, 1f)
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = VipColors.GeminiSapphire,
                                        trackColor = Color.White.copy(alpha = 0.12f),
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier.fillMaxWidth(),
                                        color = VipColors.GeminiSapphire,
                                        trackColor = Color.White.copy(alpha = 0.12f),
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            val detectedLabel = uiState.progress.targetCount?.takeIf { it > 0L }?.let { target ->
                                "${uiState.pageDetectedNumbersCount}/$target"
                            } ?: uiState.pageDetectedNumbersCount.toString()
                            CockpitMetricTile(
                                label = "المرصود",
                                value = detectedLabel,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                            Surface(
                                onClick = viewModel::reloadAndStartExtraction,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .heightIn(min = 64.dp)
                                    .testTag("vip_reload_and_extract_button"),
                                shape = MaterialTheme.shapes.medium,
                                color = Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "إعادة الفرز",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                if (uiState.progress.isRunning) {
                                    viewModel.stopBatchScrollExtraction()
                                } else {
                                    viewModel.startBatchScrollExtraction()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .background(
                                    if (uiState.progress.isRunning) stopActionBrush else cockpitBadgeBrush
                                )
                                .testTag("vip_start_batch_scroll_button"),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Transparent,
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(
                                imageVector = if (uiState.progress.isRunning) AppIcons.Filled.Stop else AppIcons.Filled.Bolt,
                                contentDescription = null,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (uiState.progress.isRunning) {
                                    "إيقاف الاستخراج"
                                } else {
                                    "بدء الفرز الفوري"
                                },
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            uiState.progress.errorText?.let { err ->
                item(key = "extract_error") {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            }

            if (uiState.archivedRuns.isNotEmpty()) {
                item(key = "extract_archive_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = AppIcons.Filled.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "أرشيف جولات الفرز (${uiState.archivedRuns.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        TextButton(
                            onClick = { showConfirmClearArchive = true },
                            modifier = Modifier.testTag("vip_clear_archive_button"),
                        ) {
                            Text("مسح الأرشيف")
                        }
                    }
                }

                item(key = "extract_archive_totals") {
                    val mergedSummary = remember(uiState.archivedRuns, uiState.targetUrl) {
                        VipRunArchiveSerializer.buildMergedRunSummary(
                            runs = uiState.archivedRuns,
                            sourceUrl = uiState.targetUrl,
                        )
                    }
                    if (mergedSummary != null) {
                        val mergedRun = mergedSummary.mergedRun
                        val isMergedCurrent = uiState.activeRunId == VipRunArchiveSerializer.ALL_RUNS_MERGED_ID
                        val totalsGradientBrush = remember {
                            Brush.horizontalGradient(
                                colors = listOf(Color(0xFFDBEAFE), Color(0xFFEDE9FE)),
                            )
                        }
                        Card(
                            onClick = { viewModel.loadArchivedRun(mergedRun) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vip_archive_totals_card"),
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                            border = BorderStroke(
                                width = if (isMergedCurrent) 2.dp else 1.dp,
                                color = if (isMergedCurrent) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    VipColors.GeminiSapphire.copy(alpha = 0.45f)
                                },
                            ),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(brush = totalsGradientBrush)
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "مجموع كل الجولات",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF0F172A),
                                    )
                                    if (isMergedCurrent) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color(0xFF065F46).copy(alpha = 0.14f),
                                        ) {
                                            Text(
                                                text = "معروض الآن",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF065F46),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "الفريد: ${mergedRun.uniqueCount}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF1E293B),
                                    )
                                    Text(
                                        text = "المقبول: ${mergedRun.acceptedCount}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF1E293B),
                                    )
                                }
                                if (!mergedSummary.hasCompleteUniqueLists) {
                                    Text(
                                        text = "دمج المقبول دقيق لكل الجولات • دمج الفريد يكتمل تلقائياً للجولات الجديدة",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF475569),
                                    )
                                }
                            }
                        }
                    }
                }

                items(uiState.archivedRuns, key = { it.id }) { run ->
                    val isCurrent = uiState.activeRunId == run.id
                    val isFirstAfterIncrease = run.isFirstAfterIncrease || run.id in uiState.firstRunIdsAfterIncrease
                    val hasGroup1 = run.group1Count > 0
                    val group1GradientBrush = remember {
                        Brush.horizontalGradient(
                            colors = listOf(Color(0xFFC4ECFF), Color(0xFFFCD6E8)),
                        )
                    }
                    val cardTitleColor = if (hasGroup1) Color(0xFF0F172A) else MaterialTheme.colorScheme.onSurface
                    val cardMetaColor = if (hasGroup1) Color(0xFF1E293B) else MaterialTheme.colorScheme.onSurfaceVariant
                    val autoBadgeBg = if (hasGroup1) Color(0xFF92400E).copy(alpha = 0.14f) else SignalAmber.copy(alpha = 0.16f)
                    val autoBadgeFg = if (hasGroup1) Color(0xFF92400E) else SignalAmber
                    val firstAfterIncreaseBadgeBg = if (hasGroup1) Color(0xFF1E3A8A).copy(alpha = 0.14f) else VipColors.GeminiSapphire.copy(alpha = 0.16f)
                    val firstAfterIncreaseBadgeFg = if (hasGroup1) Color(0xFF1E3A8A) else VipColors.GeminiSapphire
                    val currentBadgeBg = if (hasGroup1) Color(0xFF065F46).copy(alpha = 0.14f) else SignalEmerald.copy(alpha = 0.16f)
                    val currentBadgeFg = if (hasGroup1) Color(0xFF065F46) else SignalEmerald
                    val deleteTint = if (hasGroup1) Color(0xFFB91C1C) else MaterialTheme.colorScheme.error
                    Card(
                        onClick = { viewModel.loadArchivedRun(run) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vip_archive_card_${run.id}"),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = if (hasGroup1) Color.Transparent else MaterialTheme.colorScheme.surface,
                        ),
                        border = BorderStroke(
                            width = if (isCurrent && hasGroup1) 2.dp else 1.dp,
                            color = when {
                                isCurrent -> MaterialTheme.colorScheme.primary
                                hasGroup1 -> Color(0xFF38BDF8).copy(alpha = 0.7f)
                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                            },
                        ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (hasGroup1) Modifier.background(brush = group1GradientBrush) else Modifier,
                                )
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = "${TimeFormatter.formatArabicDayLabelOrMonth(run.timestampMs)} • ${TimeFormatter.formatTime12h(run.timestampMs)}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = cardTitleColor,
                                    )
                                    if (isFirstAfterIncrease) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = firstAfterIncreaseBadgeBg,
                                            modifier = Modifier.testTag("vip_archive_first_after_increase_${run.id}"),
                                        ) {
                                            Text(
                                                text = "أول فرز بعد الزيادة",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = firstAfterIncreaseBadgeFg,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                    if (run.isAutoSnapshot) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = autoBadgeBg,
                                        ) {
                                            Text(
                                                text = "تلقائي عند القفزة",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = autoBadgeFg,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                    if (isCurrent) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = currentBadgeBg,
                                        ) {
                                            Text(
                                                text = "معروض الآن",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = currentBadgeFg,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = { pendingDeleteRun = run },
                                    modifier = Modifier.testTag("vip_archive_delete_${run.id}"),
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Filled.DeleteOutline,
                                        contentDescription = "حذف الجولة",
                                        tint = deleteTint,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Text(
                                text = "الفريد: ${run.uniqueCount} • المقبول: ${run.acceptedCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = cardMetaColor,
                            )
                            if (hasGroup1) {
                                Text(
                                    text = "هذه الجولة تحتوي على ${run.group1Count} رقم من المجموعة 1",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF831843),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CockpitMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = Color.White.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = Color.White,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFB8C0D4),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
