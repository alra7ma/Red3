package com.example.ui.vip

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.icons.AppIcons
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald
import com.example.util.copyPlainTextToClipboard
import com.example.vip.AcceptanceStatus
import com.example.vip.AnalyzedNumber
import com.example.vip.ClassificationGroup
import com.example.vip.PatternId
import com.example.vip.StatRow20
import com.example.vip.VipAnalysisResult
import com.example.vip.VipMetricsCalculator
import com.example.vip.VipNumberMetrics

private data class SelectedStatNumbers(
    val title: String,
    val numbers: List<AnalyzedNumber>,
)

@Composable
fun StatsTabScreen(
    analysisResult: VipAnalysisResult?,
    metricsByNumber: Map<String, VipNumberMetrics> = emptyMap(),
    newlyArrivedNumbers: Set<String> = emptySet(),
    starredNumbers: Set<String> = emptySet(),
    onToggleStar: (AnalyzedNumber) -> Unit = {},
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
                    imageVector = AppIcons.Filled.Analytics,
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
                    text = "ابدأ الفرز من تبويب الاستخراج أولاً.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    val context = LocalContext.current
    var selectedStat by remember(analysisResult) { mutableStateOf<SelectedStatNumbers?>(null) }

    val resolvedMetricsMap = remember(analysisResult.analyzedNumbers, metricsByNumber) {
        if (metricsByNumber.isNotEmpty()) {
            metricsByNumber
        } else {
            analysisResult.analyzedNumbers
                .asSequence()
                .filter { it.isAccepted }
                .associate { it.number to VipMetricsCalculator.computeMetrics(it) }
        }
    }

    val uniqueSorted = remember(analysisResult.analyzedNumbers) {
        analysisResult.analyzedNumbers.sortedBy { it.number }
    }
    val acceptedSorted = remember(uniqueSorted) {
        uniqueSorted.filter { it.isAccepted }
    }
    val rejectedSorted = remember(uniqueSorted) {
        uniqueSorted.filter { !it.isAccepted }
    }

    val totalBase = analysisResult.analyzedNumbers.size.coerceAtLeast(1)
    val (displayedRows, numbersByRowIndex) = remember(analysisResult, acceptedSorted) {
        val orderMap = mapOf(
            8 to 0,   // المقبولون بحسب المجموعة 1
            9 to 1,   // المقبولون بحسب المجموعة 2
            10 to 2,  // المقبولون بحسب المجموعة 3
            5 to 3,   // مرجعي فقط
            6 to 4,   // نمطي فقط
            7 to 5,   // مرجعي ونمطي معا
        )
        val coreAndPatternRows = analysisResult.statsTable20
            .filter { it.index in 5..17 }
            .sortedBy { row -> orderMap[row.index] ?: (row.index + 100) }

        val acceptedNums = acceptedSorted.map { it.number }
        val acceptedByNumber = acceptedSorted.associateBy { it.number }
        val buckets = VipMetricsCalculator.computeFamilyStepBuckets(acceptedNums)

        val numbersMap = HashMap<Int, List<AnalyzedNumber>>()
        numbersMap[5] = acceptedSorted.filter { it.acceptanceStatus == AcceptanceStatus.ACCEPTED_REFERENCE_ONLY }
        numbersMap[6] = acceptedSorted.filter { it.acceptanceStatus == AcceptanceStatus.ACCEPTED_PATTERN_ONLY }
        numbersMap[7] = acceptedSorted.filter { it.acceptanceStatus == AcceptanceStatus.ACCEPTED_DUAL }
        numbersMap[8] = acceptedSorted.filter { it.primaryGroup == ClassificationGroup.GROUP_1 }
        numbersMap[9] = acceptedSorted.filter { it.primaryGroup == ClassificationGroup.GROUP_2 }
        numbersMap[10] = acceptedSorted.filter { it.primaryGroup == ClassificationGroup.GROUP_3 }
        numbersMap[11] = acceptedSorted.filter { PatternId.PATTERN_4 in it.matchedPatterns }
        numbersMap[12] = acceptedSorted.filter { PatternId.PATTERN_2 in it.matchedPatterns }
        numbersMap[13] = acceptedSorted.filter { PatternId.PATTERN_3 in it.matchedPatterns }
        numbersMap[14] = acceptedSorted.filter { PatternId.PATTERN_6 in it.matchedPatterns }
        numbersMap[15] = acceptedSorted.filter { PatternId.PATTERN_5 in it.matchedPatterns }
        numbersMap[16] = acceptedSorted.filter { PatternId.PATTERN_1 in it.matchedPatterns }
        numbersMap[17] = acceptedSorted.filter { PatternId.PATTERN_7 in it.matchedPatterns }

        val familyRows = listOf(
            1L to "1",
            10L to "10",
            100L to "100",
            1000L to "1000",
        ).flatMapIndexed { pairIdx, (step, arabicStep) ->
            val bucket = buckets[step]
            val baseIdx = 18 + (pairIdx * 2)
            val chainNumbers = bucket?.chains
                ?.flatMap { it.numbers }
                ?.distinct()
                ?.mapNotNull { acceptedByNumber[it] }
                ?.sortedBy { it.number }
                .orEmpty()
            val pairNumbers = bucket?.pairs
                ?.flatMap { it.numbers }
                ?.distinct()
                ?.mapNotNull { acceptedByNumber[it] }
                ?.sortedBy { it.number }
                .orEmpty()
            numbersMap[baseIdx] = chainNumbers
            numbersMap[baseIdx + 1] = pairNumbers
            listOf(
                StatRow20(
                    index = baseIdx,
                    label = "سلسلة بفارق $arabicStep",
                    count = bucket?.chains?.size ?: 0,
                    note = "طول ≥ 3",
                ),
                StatRow20(
                    index = baseIdx + 1,
                    label = "زوج بفارق $arabicStep",
                    count = bucket?.pairs?.size ?: 0,
                    note = "خارج السلاسل",
                ),
            )
        }

        (coreAndPatternRows + familyRows) to numbersMap
    }

    val activeDetail = selectedStat
    if (activeDetail != null) {
        BackHandler { selectedStat = null }
        StatsNumbersDetailView(
            detail = activeDetail,
            metricsByNumber = resolvedMetricsMap,
            newlyArrivedNumbers = newlyArrivedNumbers,
            starredNumbers = starredNumbers,
            onBack = { selectedStat = null },
            onToggleStar = onToggleStar,
            onCopyNumber = { number ->
                context.copyPlainTextToClipboard(number)
                onCopiedReport("تم نسخ $number")
            },
        )
        return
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "stats_kpi_card") {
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
                                value = uniqueSorted.size.toString(),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("stats_kpi_unique"),
                                enabled = uniqueSorted.isNotEmpty(),
                                onClick = {
                                    selectedStat = SelectedStatNumbers("الفريد", uniqueSorted)
                                },
                            )
                            StatsKpiPill(
                                label = "المقبول",
                                value = acceptedSorted.size.toString(),
                                color = SignalEmerald,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("stats_kpi_accepted"),
                                enabled = acceptedSorted.isNotEmpty(),
                                onClick = {
                                    selectedStat = SelectedStatNumbers("المقبول", acceptedSorted)
                                },
                            )
                            StatsKpiPill(
                                label = "المستبعد",
                                value = rejectedSorted.size.toString(),
                                color = SignalAmber,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("stats_kpi_rejected"),
                                enabled = rejectedSorted.isNotEmpty(),
                                onClick = {
                                    selectedStat = SelectedStatNumbers("المستبعد", rejectedSorted)
                                },
                            )
                        }
                    }
                }
            }

            itemsIndexed(displayedRows, key = { _, row -> row.index }) { idx, row ->
                val displayIndex = idx + 1
                val displayLabel = when (row.label) {
                    "الفريدة" -> "الإجمالي"
                    "مزدوج" -> "مرجعي ونمطي معا"
                    else -> row.label
                }
                val rowNumbers = numbersByRowIndex[row.index].orEmpty()
                val isClickable = rowNumbers.isNotEmpty()
                val ratio = if (row.index in 2..17) {
                    (row.count.toFloat() / totalBase.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                Surface(
                    onClick = {
                        if (isClickable) {
                            selectedStat = SelectedStatNumbers(displayLabel, rowNumbers)
                        }
                    },
                    enabled = isClickable,
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.28f),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("stats_row_${row.index}"),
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
                                    text = displayIndex.toString().padStart(2, '0'),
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
                                    text = displayLabel,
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
                            LinearProgressIndicator(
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

            item(key = "stats_bottom_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun StatsNumbersDetailView(
    detail: SelectedStatNumbers,
    metricsByNumber: Map<String, VipNumberMetrics>,
    newlyArrivedNumbers: Set<String>,
    starredNumbers: Set<String>,
    onBack: () -> Unit,
    onToggleStar: (AnalyzedNumber) -> Unit,
    onCopyNumber: (String) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("stats_detail_list_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "stats_detail_header") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("stats_detail_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "رجوع إلى الإحصاءات",
                            )
                        }
                        Text(
                            text = detail.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        ) {
                            Text(
                                text = detail.numbers.size.toString(),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                        Spacer(modifier = Modifier.size(4.dp))
                    }
                }
            }

            items(detail.numbers, key = { it.number }) { item ->
                AnalyzedNumberCard(
                    item = item,
                    metrics = metricsByNumber[item.number],
                    isNewDrop = item.number in newlyArrivedNumbers,
                    isStarred = item.number in starredNumbers,
                    onToggleStar = { onToggleStar(item) },
                    onCopy = { onCopyNumber(item.number) },
                )
            }

            item(key = "stats_detail_bottom_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun StatsKpiPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = false,
    onClick: () -> Unit = {},
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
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
