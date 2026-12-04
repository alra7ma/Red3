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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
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
import androidx.compose.material3.FilledTonalButton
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
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald
import com.example.util.TimeFormatter
import com.example.vip.AcceptanceStatus
import com.example.vip.AnalyzedNumber
import com.example.vip.ClassificationGroup
import com.example.vip.ClassificationRule
import com.example.vip.RegistrySortMode
import com.example.vip.SpecAnalyzer
import com.example.vip.VipAnalysisResult
import com.example.vip.VipMetricsCalculator
import com.example.vip.VipNumberMetrics

private enum class RegistryViewMode(val label: String) {
    GROUPED("المجموعات"),
    QUICK_LIST("القائمة"),
}

private enum class QuickFilter(val label: String) {
    ALL("الكل"),
    NEW_ONLY("وافد جديد"),
    MIRROR("تناظر وانعكاس"),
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
    metricsByNumber: Map<String, VipNumberMetrics> = emptyMap(),
    newlyArrivedNumbers: Set<String> = emptySet(),
    baselineRunTimestampMs: Long? = null,
    baselineRunTitle: String? = null,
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
    var sortMode by remember { mutableStateOf(RegistrySortMode.SPEC_ORDER) }
    var searchQuery by remember { mutableStateOf("") }
    val expandedGroups = remember {
        mutableStateMapOf(
            ClassificationGroup.GROUP_1 to true,
            ClassificationGroup.GROUP_2 to true,
            ClassificationGroup.GROUP_3 to true,
        )
    }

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

    val filteredAccepted = remember(analysisResult.analyzedNumbers, searchQuery, sortMode, resolvedMetricsMap) {
        val q = searchQuery.filter { it.isDigit() }
        val base = analysisResult.analyzedNumbers
            .asSequence()
            .filter { it.isAccepted && it.primaryRule != null }
            .filter { q.isEmpty() || it.number.contains(q) }
        when (sortMode) {
            RegistrySortMode.SPEC_ORDER -> base.sortedBy { it.number }.toList()
            RegistrySortMode.RAREST_FIRST -> base.sortedWith(
                compareByDescending<AnalyzedNumber> {
                    resolvedMetricsMap[it.number]?.rarityScore ?: 0
                }.thenBy { it.number }
            ).toList()
            RegistrySortMode.MOST_PHONETIC -> base.sortedWith(
                compareByDescending<AnalyzedNumber> {
                    resolvedMetricsMap[it.number]?.phoneticScore ?: 0
                }.thenBy { it.number }
            ).toList()
        }
    }

    val groupedSections = remember(filteredAccepted, sortMode, resolvedMetricsMap) {
        val rawSections = SpecAnalyzer.groupAcceptedIntoFirstThreeGroups(filteredAccepted)
        if (sortMode == RegistrySortMode.SPEC_ORDER) {
            rawSections
        } else {
            rawSections.map { section ->
                section.copy(
                    ruleBuckets = section.ruleBuckets.map { bucket ->
                        val sortedNums = when (sortMode) {
                            RegistrySortMode.RAREST_FIRST -> bucket.numbers.sortedWith(
                                compareByDescending<AnalyzedNumber> {
                                    resolvedMetricsMap[it.number]?.rarityScore ?: 0
                                }.thenBy { it.number }
                            )
                            RegistrySortMode.MOST_PHONETIC -> bucket.numbers.sortedWith(
                                compareByDescending<AnalyzedNumber> {
                                    resolvedMetricsMap[it.number]?.phoneticScore ?: 0
                                }.thenBy { it.number }
                            )
                            RegistrySortMode.SPEC_ORDER -> bucket.numbers
                        }
                        bucket.copy(numbers = sortedNums)
                    }
                )
            }
        }
    }

    val quickFiltered = remember(filteredAccepted, quickFilter, newlyArrivedNumbers, resolvedMetricsMap) {
        when (quickFilter) {
            QuickFilter.ALL -> filteredAccepted
            QuickFilter.NEW_ONLY -> filteredAccepted.filter { it.number in newlyArrivedNumbers }
            QuickFilter.MIRROR -> filteredAccepted.filter {
                resolvedMetricsMap[it.number]?.hasMirrorOrPalindrome == true
            }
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

            // #3: New-Drop Diff Radar Banner
            if (newlyArrivedNumbers.isNotEmpty()) {
                item {
                    Surface(
                        onClick = {
                            viewMode = RegistryViewMode.QUICK_LIST
                            quickFilter = QuickFilter.NEW_ONLY
                        },
                        shape = MaterialTheme.shapes.medium,
                        color = SignalEmerald.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, SignalEmerald.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("registry_new_drop_radar_banner"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = SignalEmerald,
                                    modifier = Modifier.size(18.dp),
                                )
                                Column {
                                    Text(
                                        text = "رادار الوافدات: +${newlyArrivedNumbers.size} رقم جديد الآن",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = SignalEmerald,
                                    )
                                    val sinceText = baselineRunTimestampMs?.let {
                                        "${baselineRunTitle ?: "الجولة السابقة"} • ${TimeFormatter.formatDateTime12h(it)}"
                                    } ?: (baselineRunTitle ?: "مقارنة مع آخر جولة محفوظة")
                                    Text(
                                        text = sinceText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Text(
                                text = "عرض الجديدة",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = SignalEmerald,
                            )
                        }
                    }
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

            // #8 & #47: Sort Selector Row
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(RegistrySortMode.entries) { mode ->
                        FilterChip(
                            selected = sortMode == mode,
                            onClick = { sortMode = mode },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("registry_sort_${mode.name}"),
                        )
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
                            if (chip == QuickFilter.NEW_ONLY && newlyArrivedNumbers.isEmpty()) return@forEach
                            val chipLabel = if (chip == QuickFilter.NEW_ONLY) {
                                "${chip.label} (${newlyArrivedNumbers.size})"
                            } else {
                                chip.label
                            }
                            FilterChip(
                                selected = quickFilter == chip,
                                onClick = { quickFilter = chip },
                                label = { Text(chipLabel) },
                                modifier = Modifier.testTag("registry_filter_${chip.name}"),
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
                            metrics = resolvedMetricsMap[item.number],
                            isNewDrop = item.number in newlyArrivedNumbers,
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
                                        metrics = resolvedMetricsMap[item.number],
                                        isNewDrop = item.number in newlyArrivedNumbers,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnalyzedNumberCard(
    item: AnalyzedNumber,
    metrics: VipNumberMetrics?,
    isNewDrop: Boolean,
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
        isNewDrop -> BorderStroke(1.3.dp, SignalEmerald.copy(alpha = 0.72f))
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
                    .background(if (isNewDrop) SignalEmerald else palette.content),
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
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isNewDrop) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = SignalEmerald.copy(alpha = 0.16f),
                            ) {
                                Text(
                                    text = "جديد الآن",
                                    color = SignalEmerald,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                )
                            }
                        }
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

                // #8 Rarity, #47 Phonetic, #46 Mirror Lens pills + #15 Direct Reserve button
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
                        if (metrics != null) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = SignalAmber.copy(alpha = 0.12f),
                            ) {
                                Text(
                                    text = "ندرة ${metrics.rarityScore}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = SignalAmber,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = VipColors.GeminiSapphire.copy(alpha = 0.12f),
                            ) {
                                Text(
                                    text = "نطق ${metrics.phoneticScore}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = VipColors.GeminiSapphire,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            if (metrics.hasMirrorOrPalindrome) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = VipColors.GeminiViolet.copy(alpha = 0.14f),
                                ) {
                                    Text(
                                        text = "مرآة",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = VipColors.GeminiViolet,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onToggleStar,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("registry_star_${item.number}"),
                        ) {
                            Icon(
                                imageVector = if (isStarred) Icons.Filled.Star else Icons.Filled.StarBorder,
                                contentDescription = if (isStarred) "إزالة من الخزنة ${item.number}" else "حفظ في الخزنة ${item.number}",
                                tint = if (isStarred) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        IconButton(
                            onClick = onCopy,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("registry_copy_${item.number}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "نسخ ${item.number}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        FilledTonalButton(
                            onClick = onReserve,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("registry_reserve_${item.number}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = null,
                                tint = VipColors.GeminiSapphire,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "حجز",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = VipColors.GeminiSapphire,
                            )
                        }
                    }
                }
            }
        }
    }
}
