package com.example.ui.vip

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
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.icons.AppIcons
import com.example.ui.theme.SignalEmerald
import com.example.util.copyPlainTextToClipboard
import com.example.vip.VipAnalysisResult
import com.example.vip.VipMetricsCalculator

@Composable
fun FamiliesTabScreen(
    analysisResult: VipAnalysisResult?,
    onCopied: (String) -> Unit = {},
) {
    if (analysisResult == null || analysisResult.analyzedNumbers.isEmpty()) {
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
                    imageVector = AppIcons.Filled.Layers,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                    modifier = Modifier.size(40.dp),
                )
                Text(
                    text = "لا توجد عائلات بعد",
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
    var familyStepFilter by remember { mutableStateOf(FamilyStepFilter.ALL) }

    val familyBuckets = remember(analysisResult) {
        val acceptedNums = analysisResult.analyzedNumbers
            .asSequence()
            .filter { it.isAccepted }
            .map { it.number }
            .toList()
        VipMetricsCalculator.computeFamilyStepBuckets(acceptedNums)
    }

    val totalChains = remember(familyBuckets) {
        familyBuckets.values.sumOf { it.chains.size }
    }
    val totalPairs = remember(familyBuckets) {
        familyBuckets.values.sumOf { it.pairs.size }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("vip_families_tab_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "families_summary_pills") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RegistryStatPill(
                        label = "السلاسل",
                        value = totalChains.toString(),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    RegistryStatPill(
                        label = "الأزواج",
                        value = totalPairs.toString(),
                        color = SignalEmerald,
                        modifier = Modifier.weight(1f),
                    )
                    RegistryStatPill(
                        label = "+١",
                        value = (familyBuckets[1L]?.totalCount ?: 0).toString(),
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f),
                    )
                    RegistryStatPill(
                        label = "+١٠",
                        value = (familyBuckets[10L]?.totalCount ?: 0).toString(),
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            item(key = "families_rule_note") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "الأرقام الموجودة داخل أي سلسلة لا تظهر في أي زوج.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }

            familyExplorerItems(
                familyBuckets = familyBuckets,
                familyStepFilter = familyStepFilter,
                onSelectFilter = { familyStepFilter = it },
                onCopyNumber = { num ->
                    context.copyPlainTextToClipboard(num)
                    onCopied("تم نسخ $num")
                },
            )

            item(key = "families_bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
