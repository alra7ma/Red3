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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SignalEmerald
import com.example.util.TimeFormatter
import com.example.util.copyPlainTextToClipboard
import com.example.vip.AnalyzedNumber
import com.example.vip.ClassificationGroup
import com.example.vip.ClassificationRule
import com.example.vip.SpecAnalyzer
import com.example.vip.VipAnalysisResult

@Composable
fun RegistryTabScreen(
    analysisResult: VipAnalysisResult?,
    newlyArrivedNumbers: Set<String> = emptySet(),
    baselineRunTimestampMs: Long? = null,
    baselineRunTitle: String? = null,
    starredNumbers: Set<String> = emptySet(),
    onToggleStar: (AnalyzedNumber) -> Unit = {},
    onAddAllToVault: (List<AnalyzedNumber>) -> Unit = {},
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
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = AppIcons.AutoMirrored.Filled.ListAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                    modifier = Modifier.size(40.dp),
                )
                Text(
                    text = "لا توجد أرقام محللة بعد",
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
    val expandedGroups = remember {
        mutableStateMapOf(
            ClassificationGroup.GROUP_1 to true,
            ClassificationGroup.GROUP_2 to true,
            ClassificationGroup.GROUP_3 to true,
        )
    }
    val expandedRules = remember {
        mutableStateMapOf<ClassificationRule, Boolean>()
    }

    val filteredAccepted = remember(analysisResult.analyzedNumbers) {
        analysisResult.analyzedNumbers
            .asSequence()
            .filter { it.isAccepted && it.primaryRule != null }
            .sortedBy { it.number }
            .toList()
    }

    val groupedSections = remember(filteredAccepted) {
        SpecAnalyzer.groupAcceptedIntoFirstThreeGroups(filteredAccepted)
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

            if (filteredAccepted.any { it.number !in starredNumbers }) {
                item(key = "registry_add_all_to_vault") {
                    FilledTonalButton(
                        onClick = { onAddAllToVault(filteredAccepted) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("registry_add_all_to_vault_button"),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Icon(
                            imageVector = AppIcons.Filled.Bookmarks,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "وضع جميع الأرقام المقبولة في الخزنة",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // #3: New-Drop Diff Radar Banner
            if (newlyArrivedNumbers.isNotEmpty()) {
                item(key = "registry_new_drop_banner") {
                    Surface(
                        onClick = {
                            ClassificationGroup.entries.forEach { group ->
                                expandedGroups[group] = true
                            }
                            groupedSections.forEach { section ->
                                section.ruleBuckets.forEach { bucket ->
                                    expandedRules[bucket.rule] = true
                                }
                            }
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
                            val isRuleExpanded = expandedRules[bucket.rule] ?: true
                            item(key = "rule_${bucket.rule.name}") {
                                RuleBucketHeader(
                                    rule = bucket.rule,
                                    count = bucket.numbers.size,
                                    expanded = isRuleExpanded,
                                    onToggle = { expandedRules[bucket.rule] = !isRuleExpanded },
                                )
                            }
                            if (isRuleExpanded) {
                                items(
                                    items = bucket.numbers,
                                    key = { "num_${bucket.rule.name}_${it.number}" },
                                ) { item ->
                                    AnalyzedNumberCard(
                                        item = item,
                                        isNewDrop = item.number in newlyArrivedNumbers,
                                        isStarred = item.number in starredNumbers,
                                        onToggleStar = { onToggleStar(item) },
                                        onCopy = {
                                            context.copyPlainTextToClipboard(item.number)
                                            onCopied("تم نسخ ${item.number}")
                                        },
                                        onReserve = { onReserveNumber(item.number) },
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


