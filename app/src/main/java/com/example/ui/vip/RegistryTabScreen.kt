package com.example.ui.vip

import com.example.ui.icons.AppIcons
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalEmerald
import com.example.util.TimeFormatter
import com.example.util.copyPlainTextToClipboard
import com.example.vip.AcceptanceStatus
import com.example.vip.AnalyzedNumber
import com.example.vip.ClassificationGroup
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

    val context = LocalContext.current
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
            item(key = "registry_stats_pills") {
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
                item(key = "registry_new_drop_banner") {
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
                                    imageVector = AppIcons.Filled.AutoAwesome,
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

            item(key = "registry_view_mode_toggle") {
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

            item(key = "registry_search_bar") {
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
                                context.copyPlainTextToClipboard(text)
                                onCopied("تم نسخ ${displayedNumbers.size} رقم")
                            },
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("registry_copy_all_button"),
                        ) {
                            Icon(
                                imageVector = AppIcons.Filled.ContentCopy,
                                contentDescription = "نسخ جميع الأرقام",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            item(key = "registry_sort_row") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(RegistrySortMode.entries, key = { it.name }) { mode ->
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
                item(key = "registry_quick_filter_row") {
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
                    item(key = "registry_empty_quick") { EmptyRegistryNotice() }
                } else {
                    items(quickFiltered, key = { it.number }) { item ->
                        AnalyzedNumberCard(
                            item = item,
                            metrics = resolvedMetricsMap[item.number],
                            isNewDrop = item.number in newlyArrivedNumbers,
                            isStarred = item.number in starredNumbers,
                            onClick = { onInspectNumber(item) },
                            onToggleStar = { onToggleStar(item) },
                            onCopy = {
                                context.copyPlainTextToClipboard(item.number)
                                onCopied("تم نسخ ${item.number}")
                            },
                        )
                    }
                }
            } else {
                if (groupedSections.isEmpty()) {
                    item(key = "registry_empty_grouped") { EmptyRegistryNotice() }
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
                                        onCopy = {
                                            context.copyPlainTextToClipboard(item.number)
                                            onCopied("تم نسخ ${item.number}")
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "registry_bottom_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}


