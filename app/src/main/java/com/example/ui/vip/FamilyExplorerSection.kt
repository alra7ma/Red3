package com.example.ui.vip

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.CenteredChartChip
import com.example.ui.icons.AppIcons
import com.example.vip.AnalyzedNumber
import com.example.vip.FamilyStepBucket
import com.example.vip.SpecAnalyzer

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
    analyzedNumbersByNumber: Map<String, AnalyzedNumber> = emptyMap(),
    newlyArrivedNumbers: Set<String> = emptySet(),
    starredNumbers: Set<String> = emptySet(),
    onToggleStar: (AnalyzedNumber) -> Unit = {},
    onReserveNumber: (String) -> Unit = {},
    includeAllNumbers: Boolean = false,
    onToggleIncludeAllNumbers: () -> Unit = {},
) {
    item(key = "family_filter_row") {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FamilyStepFilter.entries.forEach { filter ->
                    val chipWeight = when (filter) {
                        FamilyStepFilter.ALL -> 0.95f
                        FamilyStepFilter.STEP_1 -> 0.95f
                        FamilyStepFilter.STEP_10 -> 0.98f
                        FamilyStepFilter.STEP_100 -> 1.02f
                        FamilyStepFilter.STEP_1000 -> 1.10f
                    }
                    CenteredChartChip(
                        selected = familyStepFilter == filter,
                        onClick = { onSelectFilter(filter) },
                        label = filter.label,
                        modifier = Modifier
                            .weight(chipWeight)
                            .testTag("family_filter_${filter.name}"),
                    )
                }
            }
            CenteredChartChip(
                selected = includeAllNumbers,
                onClick = onToggleIncludeAllNumbers,
                label = if (includeAllNumbers) "من كل الأرقام" else "من المقبولة فقط",
                selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                selectedContentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("family_scope_toggle"),
            )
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
                text = if (bucket.chains.isEmpty()) {
                    "سلسلة بفارق $arabicStep"
                } else {
                    "سلسلة بفارق $arabicStep (${bucket.chains.size})"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        if (bucket.chains.isEmpty()) {
            item(key = "fam_s${step}_chains_empty") {
                Text(
                    text = "لا يوجد",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(
                items = bucket.chains,
                key = { "chain_${step}_${it.numbers.firstOrNull().orEmpty()}_${it.length}" },
            ) { chain ->
                val groupTag = "family_chain_${step}_${chain.numbers.firstOrNull().orEmpty()}"
                FamilyGroupCard(
                    title = "سلسلة بفارق $arabicStep",
                    numbers = chain.numbers,
                    analyzedNumbersByNumber = analyzedNumbersByNumber,
                    newlyArrivedNumbers = newlyArrivedNumbers,
                    starredNumbers = starredNumbers,
                    cardTagPrefix = groupTag,
                    onToggleStar = onToggleStar,
                    onCopy = onCopyNumber,
                    onReserve = onReserveNumber,
                )
            }
        }

        item(key = "fam_s${step}_pairs_header") {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (bucket.pairs.isEmpty()) {
                    "زوج بفارق $arabicStep"
                } else {
                    "زوج بفارق $arabicStep (${bucket.pairs.size})"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        if (bucket.pairs.isEmpty()) {
            item(key = "fam_s${step}_pairs_empty") {
                Text(
                    text = "لا يوجد",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(
                items = bucket.pairs,
                key = { "pair_${step}_${it.numbers.firstOrNull().orEmpty()}_${it.numbers.lastOrNull().orEmpty()}" },
            ) { pair ->
                val groupTag = "family_pair_${step}_${pair.numbers.firstOrNull().orEmpty()}"
                FamilyGroupCard(
                    title = "زوج بفارق $arabicStep",
                    numbers = pair.numbers,
                    analyzedNumbersByNumber = analyzedNumbersByNumber,
                    newlyArrivedNumbers = newlyArrivedNumbers,
                    starredNumbers = starredNumbers,
                    cardTagPrefix = groupTag,
                    onToggleStar = onToggleStar,
                    onCopy = onCopyNumber,
                    onReserve = onReserveNumber,
                )
            }
        }
    }
}

@Composable
internal fun FamilyGroupCard(
    title: String,
    numbers: List<String>,
    analyzedNumbersByNumber: Map<String, AnalyzedNumber>,
    newlyArrivedNumbers: Set<String>,
    starredNumbers: Set<String>,
    cardTagPrefix: String,
    onToggleStar: (AnalyzedNumber) -> Unit,
    onCopy: (String) -> Unit,
    onReserve: (String) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${cardTagPrefix}_box"),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = AppIcons.Filled.Layers,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    ) {
                        Text(
                            text = formatGroupCountLabel(numbers.size),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                }
            }
            numbers.forEach { num ->
                val analyzedItem = remember(num, analyzedNumbersByNumber) {
                    analyzedNumbersByNumber[num] ?: SpecAnalyzer.analyzeSingleNumber(rawInput = num)
                }
                if (analyzedItem != null) {
                    AnalyzedNumberCard(
                        item = analyzedItem,
                        isNewDrop = analyzedItem.number in newlyArrivedNumbers,
                        isStarred = analyzedItem.number in starredNumbers,
                        onToggleStar = { onToggleStar(analyzedItem) },
                        onCopy = { onCopy(analyzedItem.number) },
                        onReserve = { onReserve(analyzedItem.number) },
                        cardTagPrefix = cardTagPrefix,
                    )
                }
            }
        }
    }
}

private fun formatGroupCountLabel(count: Int): String = when (count) {
    1 -> "رقم واحد"
    2 -> "رقمان"
    in 3..10 -> "$count أرقام"
    else -> "$count رقم"
}
