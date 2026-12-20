package com.example.ui.vip

import com.example.ui.icons.AppIcons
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald
import com.example.vip.StatRow20
import com.example.vip.VipAnalysisResult
import com.example.vip.VipMetricsCalculator

@Composable
fun StatsTabScreen(
    analysisResult: VipAnalysisResult?,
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
                    text = "ابدأ الفرز من تبويب الاستخراج أولًا.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    val totalBase = analysisResult.analyzedNumbers.size.coerceAtLeast(1)
    val displayedRows = remember(analysisResult) {
        val orderMap = mapOf(
            2 to 0,   // الإجمالي (الفريدة)
            3 to 1,   // المقبولون
            4 to 2,   // المستبعدون
            8 to 3,   // المقبولون بحسب المجموعة ١
            9 to 4,   // المقبولون بحسب المجموعة ٢
            10 to 5,  // المقبولون بحسب المجموعة ٣
            5 to 6,   // مرجعي فقط
            6 to 7,   // نمطي فقط
            7 to 8,   // مرجعي ونمطي معا
        )
        val coreAndPatternRows = analysisResult.statsTable20
            .filter { it.label != "الظهورات الخام" && it.index <= 17 }
            .sortedBy { row -> orderMap[row.index] ?: (row.index + 100) }

        val acceptedNums = analysisResult.analyzedNumbers
            .asSequence()
            .filter { it.isAccepted }
            .map { it.number }
            .toList()
        val buckets = VipMetricsCalculator.computeFamilyStepBuckets(acceptedNums)

        val familyRows = listOf(
            1L to "١",
            10L to "١٠",
            100L to "١٠٠",
            1000L to "١٠٠٠",
        ).flatMapIndexed { pairIdx, (step, arabicStep) ->
            val bucket = buckets[step]
            val baseIdx = 18 + (pairIdx * 2)
            listOf(
                StatRow20(
                    index = baseIdx,
                    label = "سلسلة بفارق $arabicStep",
                    count = bucket?.chains?.size ?: 0,
                    note = "طول ≥ ٣",
                ),
                StatRow20(
                    index = baseIdx + 1,
                    label = "زوج بفارق $arabicStep",
                    count = bucket?.pairs?.size ?: 0,
                    note = "خارج السلاسل",
                ),
            )
        }

        coreAndPatternRows + familyRows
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

            item(key = "stats_bottom_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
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
