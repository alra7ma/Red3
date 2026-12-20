package com.example.ui.vip

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.vip.FamilyStepBucket

enum class FamilyStepFilter(
    val label: String,
    val step: Long?,
    val arabicStep: String,
) {
    ALL("الكل", null, ""),
    STEP_1("+1", 1L, "1"),
    STEP_10("+10", 10L, "10"),
    STEP_100("+100", 100L, "100"),
    STEP_1000("+1000", 1000L, "1000"),
}

fun LazyListScope.familyExplorerItems(
    familyBuckets: Map<Long, FamilyStepBucket>,
    familyStepFilter: FamilyStepFilter,
    onSelectFilter: (FamilyStepFilter) -> Unit,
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
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("family_filter_${filter.name}"),
                )
            }
        }
    }

    val visibleFilters = if (familyStepFilter == FamilyStepFilter.ALL) {
        listOf(
            FamilyStepFilter.STEP_1,
            FamilyStepFilter.STEP_10,
            FamilyStepFilter.STEP_100,
            FamilyStepFilter.STEP_1000,
        )
    } else {
        listOf(familyStepFilter)
    }

    visibleFilters.forEachIndexed { index, stepFilter ->
        val step = stepFilter.step ?: return@forEachIndexed
        val arabicStep = stepFilter.arabicStep
        val bucket = familyBuckets[step] ?: FamilyStepBucket(step, emptyList(), emptyList())

        item(key = "fam_s${step}_chains_header") {
            if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                Spacer(modifier = Modifier.height(6.dp))
            }
            Text(
                text = "سلسلة بفارق $arabicStep (${bucket.chains.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
        }

        if (bucket.chains.isEmpty()) {
            item(key = "fam_s${step}_chains_empty") {
                Text(
                    text = "لا توجد سلاسل بفارق $arabicStep (بطول 3 فأكثر).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(
                items = bucket.chains,
                key = { "chain_${step}_${it.numbers.firstOrNull().orEmpty()}_${it.length}" },
            ) { chain ->
                FamilyGroupCard(
                    title = "سلسلة بفارق $arabicStep (طول ${chain.length})",
                    numbers = chain.numbers,
                    onCopy = onCopyNumber,
                )
            }
        }

        item(key = "fam_s${step}_pairs_header") {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "زوج بفارق $arabicStep (${bucket.pairs.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
        }

        if (bucket.pairs.isEmpty()) {
            item(key = "fam_s${step}_pairs_empty") {
                Text(
                    text = "لا توجد أزواج بفارق $arabicStep.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(
                items = bucket.pairs,
                key = { "pair_${step}_${it.numbers.firstOrNull().orEmpty()}_${it.numbers.lastOrNull().orEmpty()}" },
            ) { pair ->
                FamilyGroupCard(
                    title = "زوج بفارق $arabicStep",
                    numbers = pair.numbers,
                    onCopy = onCopyNumber,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FamilyGroupCard(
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
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = num,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
