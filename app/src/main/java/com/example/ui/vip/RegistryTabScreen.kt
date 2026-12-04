package com.example.ui.vip

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalOledProMode
import com.example.vip.AcceptanceStatus
import com.example.vip.AnalyzedNumber
import com.example.vip.ClassificationGroup
import com.example.vip.ClassificationRule
import com.example.vip.SpecAnalyzer
import com.example.vip.VipAnalysisResult

private enum class RegistryViewMode(val label: String) {
    GROUPED("المجموعات"),
    QUICK_LIST("القائمة"),
}

private enum class QuickFilter(val label: String) {
    ALL("الكل"),
    DUAL("مزدوج"),
    REF_ONLY("مرجعي"),
    PATTERN_ONLY("نمطي"),
    GROUP_1("م١"),
    GROUP_2("م٢"),
    GROUP_3("م٣"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RegistryTabScreen(
    analysisResult: VipAnalysisResult?,
    starredNumbers: Set<String> = emptySet(),
    onInspectNumber: (AnalyzedNumber) -> Unit,
    onToggleStar: (AnalyzedNumber) -> Unit = {},
    onReserveNumber: (String) -> Unit = {},
    onCopied: (String) -> Unit = {},
) {
    if (analysisResult == null || analysisResult.analyzedNumbers.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "لا توجد أرقام محللة بعد.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val clipboard = LocalClipboardManager.current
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

    val displayedNumbers = if (viewMode == RegistryViewMode.QUICK_LIST) quickFiltered else filteredAccepted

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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    RegistryStatPill("المقبول", analysisResult.acceptedCount.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    RegistryStatPill("مزدوج", analysisResult.dualCount.toString(), VipColors.statusPalette(AcceptanceStatus.ACCEPTED_DUAL).content, Modifier.weight(1f))
                    RegistryStatPill("مرجعي", analysisResult.referenceOnlyCount.toString(), VipColors.statusPalette(AcceptanceStatus.ACCEPTED_REFERENCE_ONLY).content, Modifier.weight(1f))
                    RegistryStatPill("نمطي", analysisResult.patternOnlyCount.toString(), VipColors.statusPalette(AcceptanceStatus.ACCEPTED_PATTERN_ONLY).content, Modifier.weight(1f))
                }
            }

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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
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
                    if (displayedNumbers.isNotEmpty()) {
                        FilledTonalIconButton(
                            onClick = {
                                val text = displayedNumbers.joinToString("\n") { it.number }
                                clipboard.setText(AnnotatedString(text))
                                onCopied("تم نسخ ${displayedNumbers.size} رقم")
                            },
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("registry_copy_all_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "نسخ جميع الأرقام",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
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
                    item { EmptyRegistryNotice() }
                } else {
                    items(quickFiltered, key = { it.number }) { item ->
                        AnalyzedNumberCard(
                            item = item,
                            isStarred = item.number in starredNumbers,
                            onClick = { onInspectNumber(item) },
                            onToggleStar = { onToggleStar(item) },
                            onReserve = {
                                clipboard.setText(AnnotatedString(item.number))
                                onReserveNumber(item.number)
                            },
                            onCopy = {
                                clipboard.setText(AnnotatedString(item.number))
                                onCopied("تم نسخ ${item.number}")
                            },
                        )
                    }
                }
            } else {
                if (groupedSections.isEmpty()) {
                    item { EmptyRegistryNotice() }
                } else {
                    groupedSections.forEach { section ->
                        val isExpanded = expandedGroups[section.group] ?: true
                        item(key = "group_${section.group.name}") {
                            CollapsibleGroupHeader(
                                title = "${section.group.code} • ${section.group.arabicName} (${section.totalCount})",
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
                                    AnalyzedNumberCard(
                                        item = item,
                                        isStarred = item.number in starredNumbers,
                                        onClick = { onInspectNumber(item) },
                                        onToggleStar = { onToggleStar(item) },
                                        onReserve = {
                                            clipboard.setText(AnnotatedString(item.number))
                                            onReserveNumber(item.number)
                                        },
                                        onCopy = {
                                            clipboard.setText(AnnotatedString(item.number))
                                            onCopied("تم نسخ ${item.number}")
                                        },
                                    )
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
private fun RegistryStatPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = color.copy(alpha = 0.11f),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(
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

@Composable
private fun EmptyRegistryNotice() {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "لا توجد أرقام مطابقة.",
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
                    text = "$count",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold,
                    ),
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
    isStarred: Boolean,
    onClick: () -> Unit,
    onToggleStar: () -> Unit,
    onReserve: () -> Unit,
    onCopy: () -> Unit,
) {
    val palette = VipColors.statusPalette(item.acceptanceStatus)
    val isOled = LocalOledProMode.current
    val isElite = item.primaryGroup == ClassificationGroup.GROUP_1
    val cardBorder = when {
        isOled && isElite -> BorderStroke(1.2.dp, palette.content.copy(alpha = 0.6f))
        isOled -> BorderStroke(1.dp, palette.content.copy(alpha = 0.38f))
        else -> BorderStroke(1.dp, palette.content.copy(alpha = 0.25f))
    }

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = cardBorder,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(palette.content),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisualNumberAnatomyRow(
                        item = item,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = palette.container,
                    ) {
                        Text(
                            text = item.acceptanceStatus.arabicLabel,
                            color = palette.content,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                }

                if (item.primaryRule != null || item.matchedPatterns.isNotEmpty() || item.group4Tags.isNotEmpty()) {
                    val summary = remember(item) {
                        buildList {
                            item.primaryRule?.let { add("${it.code}: ${it.title}") }
                            if (item.matchedPatterns.isNotEmpty()) {
                                add(item.matchedPatterns.joinToString(" + ") { it.code })
                            }
                            if (item.group4Tags.isNotEmpty()) {
                                add(item.group4Tags.first())
                            }
                        }.joinToString(" • ")
                    }
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(end = 4.dp),
            ) {
                IconButton(
                    onClick = onToggleStar,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("registry_star_${item.number}"),
                ) {
                    Icon(
                        imageVector = if (isStarred) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = if (isStarred) "إزالة من الخزنة ${item.number}" else "حفظ في الخزنة ${item.number}",
                        tint = if (isStarred) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = onReserve,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("registry_reserve_${item.number}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = "حجز سريع ${item.number}",
                        tint = VipColors.GeminiSapphire,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = onCopy,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("registry_copy_${item.number}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = "نسخ ${item.number}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
