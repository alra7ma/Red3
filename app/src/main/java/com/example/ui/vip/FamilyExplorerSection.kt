package com.example.ui.vip

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.vip.FamilyStepSequence
import com.example.vip.VipAnalysisResult

enum class FamilyStepFilter(val label: String) {
    ALL("الكل"),
    STEP_1("+1"),
    STEP_10("+10"),
    STEP_100("+100"),
    STEP_1000("+1000"),
}

fun LazyListScope.familyExplorerItems(
    analysisResult: VipAnalysisResult,
    familyStepFilter: FamilyStepFilter,
    onSelectFilter: (FamilyStepFilter) -> Unit,
    step100Seqs: List<FamilyStepSequence>,
    step1000Seqs: List<FamilyStepSequence>,
    onCopyNumber: (String) -> Unit,
) {
    item(key = "family_filter_row") {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(FamilyStepFilter.entries, key = { it.name }) { filter ->
                FilterChip(
                    selected = familyStepFilter == filter,
                    onClick = { onSelectFilter(filter) },
                    label = { Text(filter.label) },
                    modifier = Modifier.testTag("family_filter_${filter.name}"),
                )
            }
        }
    }

    if (familyStepFilter == FamilyStepFilter.ALL || familyStepFilter == FamilyStepFilter.STEP_1) {
        item(key = "g4_chains_header") {
            Text(
                text = "سلاسل +١ (${analysisResult.consecutiveChains.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
        }
        if (analysisResult.consecutiveChains.isEmpty()) {
            item(key = "g4_chains_empty") {
                Text(
                    text = "لا توجد سلاسل +١ بطول ٣ فأكثر.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(
                items = analysisResult.consecutiveChains,
                key = { "chain_${it.numbers.firstOrNull().orEmpty()}_${it.length}" },
            ) { chain ->
                Group4Card(
                    title = "سلسلة +١ (طول ${chain.length})",
                    numbers = chain.numbers,
                    onCopy = onCopyNumber,
                )
            }
        }

        item(key = "g4_pairs_header") {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "أزواج +١ (${analysisResult.consecutivePairs.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
        }
        if (analysisResult.consecutivePairs.isEmpty()) {
            item(key = "g4_pairs_empty") {
                Text(
                    text = "لا توجد أزواج +١.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(
                items = analysisResult.consecutivePairs,
                key = { "pair_${it.first}_${it.second}" },
            ) { pair ->
                Group4Card(
                    title = "زوج +١",
                    numbers = listOf(pair.first, pair.second),
                    onCopy = onCopyNumber,
                )
            }
        }
    }

    if (familyStepFilter == FamilyStepFilter.ALL || familyStepFilter == FamilyStepFilter.STEP_10) {
        item(key = "g4_step10_header") {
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
            item(key = "g4_step10_empty") {
                Text(
                    text = "لا توجد متواليات +١٠.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(
                items = analysisResult.step10Sequences,
                key = { "s10_${it.numbers.firstOrNull().orEmpty()}_${it.length}" },
            ) { seq ->
                Group4Card(
                    title = "قفز +١٠ (طول ${seq.length})",
                    numbers = seq.numbers,
                    onCopy = onCopyNumber,
                )
            }
        }
    }

    if (familyStepFilter == FamilyStepFilter.ALL || familyStepFilter == FamilyStepFilter.STEP_100) {
        item(key = "g4_step100_header") {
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
            item(key = "g4_step100_empty") {
                Text(
                    text = "لا توجد متواليات +١٠٠.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(
                items = step100Seqs,
                key = { "s100_${it.numbers.firstOrNull().orEmpty()}_${it.length}" },
            ) { seq ->
                Group4Card(
                    title = "عائلة +١٠٠ (${seq.length} أرقام)",
                    numbers = seq.numbers,
                    onCopy = onCopyNumber,
                )
            }
        }
    }

    if (familyStepFilter == FamilyStepFilter.ALL || familyStepFilter == FamilyStepFilter.STEP_1000) {
        item(key = "g4_step1000_header") {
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
            item(key = "g4_step1000_empty") {
                Text(
                    text = "لا توجد متواليات +١٠٠٠.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(
                items = step1000Seqs,
                key = { "s1000_${it.numbers.firstOrNull().orEmpty()}_${it.length}" },
            ) { seq ->
                Group4Card(
                    title = "عائلة +١٠٠٠ (${seq.length} أرقام)",
                    numbers = seq.numbers,
                    onCopy = onCopyNumber,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Group4Card(
    title: String,
    numbers: List<String>,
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
                            Text(
                                text = num,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
