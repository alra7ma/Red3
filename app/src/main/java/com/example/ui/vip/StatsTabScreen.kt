package com.example.ui.vip

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald
import com.example.vip.VipAnalysisResult
import com.example.vip.VipMetricsCalculator

private enum class StatsSubTab(val label: String) {
    TABLE_20("جدول ٢٠ بندًا"),
    GROUP_4("مستكشف العائلات"),
}

private enum class FamilyStepFilter(val label: String) {
    ALL("الكل"),
    STEP_1("+1"),
    STEP_10("+10"),
    STEP_100("+100"),
    STEP_1000("+1000"),
}

@Composable
fun StatsTabScreen(
    analysisResult: VipAnalysisResult?,
    onOpenSourceAudit: () -> Unit,
    onReserveNumber: (String) -> Unit = {},
    onCopiedReport: (String) -> Unit,
) {
    if (analysisResult == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Analytics,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                    modifier = Modifier.size(40.dp),
                )
                Text(
                    text = "لا توجد إحصاءات بعد",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "ابدأ الفرز من تبويب الاستخراج أولًا.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var subTab by remember { mutableStateOf(StatsSubTab.TABLE_20) }
    var familyStepFilter by remember { mutableStateOf(FamilyStepFilter.ALL) }

    val statsSummaryText = remember(analysisResult) {
        buildStatsSummaryText(analysisResult)
    }
    val extendedFamilies = remember(analysisResult) {
        val acceptedNums = analysisResult.analyzedNumbers
            .asSequence()
            .filter { it.isAccepted }
            .map { it.number }
            .toList()
        VipMetricsCalculator.computeExtendedFamilySequences(acceptedNums)
    }
    val step100Seqs = remember(extendedFamilies) { extendedFamilies.filter { it.step == 100L } }
    val step1000Seqs = remember(extendedFamilies) { extendedFamilies.filter { it.step == 1000L } }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Compact KPI Strip + Actions
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StatsKpiPill(
                                label = "الفريد",
                                value = analysisResult.analyzedNumbers.size.toString(),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                            )
                            StatsKpiPill(
                                label = "المقبول",
                                value = analysisResult.acceptedCount.toString(),
                                color = SignalEmerald,
                                modifier = Modifier.weight(1f),
                            )
                            StatsKpiPill(
                                label = "المستبعد",
                                value = analysisResult.rejectedCount.toString(),
                                color = SignalAmber,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = onOpenSourceAudit,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.FactCheck,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("تدقيق <p>", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            FilledTonalButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(statsSummaryText))
                                    onCopiedReport("تم نسخ ملخص الإحصاءات")
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("نسخ", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            FilledTonalButton(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, statsSummaryText.take(50_000))
                                    }
                                    runCatching {
                                        context.startActivity(
                                            Intent.createChooser(shareIntent, "مشاركة إحصاءات الأرقام")
                                        )
                                    }.onFailure {
                                        Toast.makeText(context, "تعذر فتح نافذة المشاركة", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("مشاركة", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            // 2 Sub-tabs only: Table 20 & Group 4
            item {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stats_subtab_row"),
                ) {
                    StatsSubTab.entries.forEachIndexed { idx, tab ->
                        SegmentedButton(
                            selected = subTab == tab,
                            onClick = { subTab = tab },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = idx,
                                count = StatsSubTab.entries.size,
                            ),
                            modifier = Modifier.testTag("stats_subtab_${tab.name}"),
                        ) {
                            Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            when (subTab) {
                StatsSubTab.TABLE_20 -> {
                    val totalBase = analysisResult.analyzedNumbers.size.coerceAtLeast(1)
                    items(analysisResult.statsTable20, key = { it.index }) { row ->
                        val ratio = if (row.index in 2..17) {
                            (row.count.toFloat() / totalBase.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.28f),
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                    ) {
                                        Text(
                                            text = row.index.toString().padStart(2, '0'),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = row.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (row.index <= 10 || row.index >= 18) FontWeight.Bold else FontWeight.Medium,
                                        )
                                        if (row.note.isNotBlank()) {
                                            Text(
                                                text = row.note,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                    ) {
                                        Text(
                                            text = row.count.toString(),
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                                if (ratio > 0f) {
                                    androidx.compose.material3.LinearProgressIndicator(
                                        progress = { ratio },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(3.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                StatsSubTab.GROUP_4 -> {
                    item {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(FamilyStepFilter.entries) { filter ->
                                FilterChip(
                                    selected = familyStepFilter == filter,
                                    onClick = { familyStepFilter = filter },
                                    label = { Text(filter.label) },
                                    modifier = Modifier.testTag("family_filter_${filter.name}"),
                                )
                            }
                        }
                    }

                    if (familyStepFilter == FamilyStepFilter.ALL || familyStepFilter == FamilyStepFilter.STEP_1) {
                        item {
                            Text(
                                text = "سلاسل +١ (${analysisResult.consecutiveChains.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (analysisResult.consecutiveChains.isEmpty()) {
                            item {
                                Text(
                                    text = "لا توجد سلاسل +١ بطول ٣ فأكثر.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            items(analysisResult.consecutiveChains) { chain ->
                                Group4Card(
                                    title = "سلسلة +١ (طول ${chain.length})",
                                    numbers = chain.numbers,
                                    onReserve = { num ->
                                        clipboard.setText(AnnotatedString(num))
                                        onReserveNumber(num)
                                    },
                                    onCopy = { num ->
                                        clipboard.setText(AnnotatedString(num))
                                        onCopiedReport("تم نسخ $num")
                                    },
                                )
                            }
                        }

                        item {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "أزواج +١ (${analysisResult.consecutivePairs.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (analysisResult.consecutivePairs.isEmpty()) {
                            item {
                                Text(
                                    text = "لا توجد أزواج +١.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            items(analysisResult.consecutivePairs) { pair ->
                                Group4Card(
                                    title = "زوج +١",
                                    numbers = listOf(pair.first, pair.second),
                                    onReserve = { num ->
                                        clipboard.setText(AnnotatedString(num))
                                        onReserveNumber(num)
                                    },
                                    onCopy = { num ->
                                        clipboard.setText(AnnotatedString(num))
                                        onCopiedReport("تم نسخ $num")
                                    },
                                )
                            }
                        }
                    }

                    if (familyStepFilter == FamilyStepFilter.ALL || familyStepFilter == FamilyStepFilter.STEP_10) {
                        item {
                            if (familyStepFilter == FamilyStepFilter.ALL) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                            Text(
                                text = "قفز +١٠ (${analysisResult.step10Sequences.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (analysisResult.step10Sequences.isEmpty()) {
                            item {
                                Text(
                                    text = "لا توجد متواليات +١٠.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            items(analysisResult.step10Sequences) { seq ->
                                Group4Card(
                                    title = "قفز +١٠ (طول ${seq.length})",
                                    numbers = seq.numbers,
                                    onReserve = { num ->
                                        clipboard.setText(AnnotatedString(num))
                                        onReserveNumber(num)
                                    },
                                    onCopy = { num ->
                                        clipboard.setText(AnnotatedString(num))
                                        onCopiedReport("تم نسخ $num")
                                    },
                                )
                            }
                        }
                    }

                    if (familyStepFilter == FamilyStepFilter.ALL || familyStepFilter == FamilyStepFilter.STEP_100) {
                        item {
                            if (familyStepFilter == FamilyStepFilter.ALL) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                            Text(
                                text = "عائلات +١٠٠ (${step100Seqs.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (step100Seqs.isEmpty()) {
                            item {
                                Text(
                                    text = "لا توجد متواليات +١٠٠.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            items(step100Seqs) { seq ->
                                Group4Card(
                                    title = "عائلة +١٠٠ (${seq.length} أرقام)",
                                    numbers = seq.numbers,
                                    onReserve = { num ->
                                        clipboard.setText(AnnotatedString(num))
                                        onReserveNumber(num)
                                    },
                                    onCopy = { num ->
                                        clipboard.setText(AnnotatedString(num))
                                        onCopiedReport("تم نسخ $num")
                                    },
                                )
                            }
                        }
                    }

                    if (familyStepFilter == FamilyStepFilter.ALL || familyStepFilter == FamilyStepFilter.STEP_1000) {
                        item {
                            if (familyStepFilter == FamilyStepFilter.ALL) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                            Text(
                                text = "عائلات +١٠٠٠ (${step1000Seqs.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (step1000Seqs.isEmpty()) {
                            item {
                                Text(
                                    text = "لا توجد متواليات +١٠٠٠.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            items(step1000Seqs) { seq ->
                                Group4Card(
                                    title = "عائلة +١٠٠٠ (${seq.length} أرقام)",
                                    numbers = seq.numbers,
                                    onReserve = { num ->
                                        clipboard.setText(AnnotatedString(num))
                                        onReserveNumber(num)
                                    },
                                    onCopy = { num ->
                                        clipboard.setText(AnnotatedString(num))
                                        onCopiedReport("تم نسخ $num")
                                    },
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun StatsKpiPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = color.copy(alpha = 0.12f),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                ),
                color = color,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Group4Card(
    title: String,
    numbers: List<String>,
    onReserve: (String) -> Unit,
    onCopy: (String) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    numbers.forEach { num ->
                        Surface(
                            onClick = { onCopy(num) },
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = num,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .clickable { onReserve(num) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Bolt,
                                        contentDescription = "حجز سريع $num",
                                        tint = VipColors.GeminiSapphire,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun buildStatsSummaryText(result: VipAnalysisResult): String = buildString {
    appendLine(result.finalSummaryLine)
    appendLine()
    result.statsTable20.forEach { row ->
        appendLine("${row.index}. ${row.label}: ${row.count}")
    }
}
