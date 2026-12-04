package com.example.ui.vip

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.vip.AcceptanceStatus
import com.example.vip.AnalyzedNumber
import com.example.vip.ClassificationGroup
import com.example.vip.ClassificationRule
import com.example.vip.SpecAnalyzer
import com.example.vip.VipAnalysisResult

private enum class RegistryViewMode(val label: String) {
    GROUPED("منظّم بالمجموعات"),
    QUICK_LIST("قائمة سريعة"),
}

private enum class QuickFilter(val label: String) {
    ALL("كل المقبول"),
    DUAL("مزدوج"),
    REF_ONLY("مرجعي فقط"),
    PATTERN_ONLY("نمطي فقط"),
    GROUP_1("المجموعة ١"),
    GROUP_2("المجموعة ٢"),
    GROUP_3("المجموعة ٣"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RegistryTabScreen(
    analysisResult: VipAnalysisResult?,
    onInspectNumber: (AnalyzedNumber) -> Unit,
) {
    if (analysisResult == null || analysisResult.analyzedNumbers.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "لا توجد أرقام محللة بعد. انتقل إلى «الاستخراج» لبدء سحب وفرز الأرقام.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    var viewMode by remember { mutableStateOf(RegistryViewMode.GROUPED) }
    var quickFilter by remember { mutableStateOf(QuickFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    val expandedGroups = remember {
        mutableStateMapOf(
            ClassificationGroup.GROUP_1 to true,
            ClassificationGroup.GROUP_2 to true,
            ClassificationGroup.GROUP_3 to true,
        )
    }

    val filteredAccepted = remember(analysisResult.analyzedNumbers, searchQuery) {
        val q = searchQuery.filter { it.isDigit() }
        analysisResult.analyzedNumbers
            .asSequence()
            .filter { it.isAccepted && it.primaryRule != null }
            .filter { q.isEmpty() || it.number.contains(q) }
            .sortedBy { it.number }
            .toList()
    }

    val groupedSections = remember(filteredAccepted) {
        SpecAnalyzer.groupAcceptedIntoFirstThreeGroups(filteredAccepted)
    }

    val quickFiltered = remember(filteredAccepted, quickFilter) {
        when (quickFilter) {
            QuickFilter.ALL -> filteredAccepted
            QuickFilter.DUAL -> filteredAccepted.filter { it.acceptanceStatus == AcceptanceStatus.ACCEPTED_DUAL }
            QuickFilter.REF_ONLY -> filteredAccepted.filter { it.acceptanceStatus == AcceptanceStatus.ACCEPTED_REFERENCE_ONLY }
            QuickFilter.PATTERN_ONLY -> filteredAccepted.filter { it.acceptanceStatus == AcceptanceStatus.ACCEPTED_PATTERN_ONLY }
            QuickFilter.GROUP_1 -> filteredAccepted.filter { it.primaryGroup == ClassificationGroup.GROUP_1 }
            QuickFilter.GROUP_2 -> filteredAccepted.filter { it.primaryGroup == ClassificationGroup.GROUP_2 }
            QuickFilter.GROUP_3 -> filteredAccepted.filter { it.primaryGroup == ClassificationGroup.GROUP_3 }
        }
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
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    RegistryViewMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = viewMode == mode,
                            onClick = { viewMode = mode },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = RegistryViewMode.entries.size,
                            ),
                        ) {
                            Text(mode.label)
                        }
                    }
                }
            }

            item {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it.filter { ch -> ch.isDigit() }.take(11) },
                        placeholder = { Text("010...") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "مسح البحث")
                                }
                            }
                        },
                        textStyle = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (viewMode == RegistryViewMode.QUICK_LIST) {
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        QuickFilter.entries.forEach { chip ->
                            FilterChip(
                                selected = quickFilter == chip,
                                onClick = { quickFilter = chip },
                                label = { Text(chip.label) },
                            )
                        }
                    }
                }

                if (quickFiltered.isEmpty()) {
                    item {
                        EmptyRegistryNotice()
                    }
                } else {
                    items(quickFiltered, key = { it.number }) { item ->
                        AnalyzedNumberCard(item = item, onClick = { onInspectNumber(item) })
                    }
                }
            } else {
                if (groupedSections.isEmpty()) {
                    item {
                        EmptyRegistryNotice()
                    }
                } else {
                    groupedSections.forEach { section ->
                        val isExpanded = expandedGroups[section.group] ?: true
                        item(key = "group_${section.group.name}") {
                            CollapsibleGroupHeader(
                                title = "${section.group.code} — ${section.group.arabicName} (${section.totalCount})",
                                expanded = isExpanded,
                                onToggle = { expandedGroups[section.group] = !isExpanded },
                            )
                        }
                        if (isExpanded) {
                            section.ruleBuckets.forEach { bucket ->
                                item(key = "rule_${bucket.rule.name}") {
                                    RuleBucketHeader(
                                        rule = bucket.rule,
                                        count = bucket.numbers.size,
                                    )
                                }
                                items(
                                    items = bucket.numbers,
                                    key = { "num_${bucket.rule.name}_${it.number}" },
                                ) { item ->
                                    AnalyzedNumberCard(item = item, onClick = { onInspectNumber(item) })
                                }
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
private fun EmptyRegistryNotice() {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "لا توجد أرقام مقبولة مطابقة ضمن المجموعات الثلاث الأولى.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun RuleBucketHeader(
    rule: ClassificationRule,
    count: Int,
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "بند ${rule.code} — ${rule.title}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
            )
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
            ) {
                Text(
                    text = "$count رقم",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun CollapsibleGroupHeader(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
            )
        }
    }
}

@Composable
private fun AnalyzedNumberCard(
    item: AnalyzedNumber,
    onClick: () -> Unit,
) {
    val palette = VipColors.statusPalette(item.acceptanceStatus)
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, palette.content.copy(alpha = 0.25f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = item.number,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = palette.container,
                ) {
                    Text(
                        text = item.acceptanceStatus.arabicLabel,
                        color = palette.content,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            item.bestPartition?.let { part ->
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = "P${part.order}: ${part.formatted}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (item.primaryRule != null || item.matchedPatterns.isNotEmpty() || item.group4Tags.isNotEmpty()) {
                val desc = remember(item) {
                    buildList {
                        item.primaryRule?.let { add("قاعدة ${it.code}: ${it.title}") }
                        if (item.matchedPatterns.isNotEmpty()) {
                            add(item.matchedPatterns.joinToString(" + ") { it.title })
                        }
                        if (item.group4Tags.isNotEmpty()) {
                            add(item.group4Tags.joinToString(" • "))
                        }
                    }.joinToString(" | ")
                }
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
