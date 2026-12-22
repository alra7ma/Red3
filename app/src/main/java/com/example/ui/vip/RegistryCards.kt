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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.icons.AppIcons
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalOledProMode
import com.example.ui.theme.SignalEmerald
import com.example.vip.AcceptanceStatus
import com.example.vip.AnalyzedNumber
import com.example.vip.ClassificationGroup
import com.example.vip.ClassificationRule

@Composable
internal fun RegistryStatPill(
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
internal fun EmptyRegistryNotice() {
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
internal fun RuleBucketHeader(
    rule: ClassificationRule,
    count: Int,
    expanded: Boolean = true,
    onToggle: (() -> Unit)? = null,
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onToggle != null) {
                    Modifier.clickable(onClick = onToggle)
                } else {
                    Modifier
                },
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${rule.title} ($count)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
            )
            if (onToggle != null) {
                IconButton(
                    onClick = onToggle,
                    modifier = Modifier.testTag("registry_rule_toggle_${rule.name}"),
                ) {
                    Icon(
                        imageVector = if (expanded) AppIcons.Filled.ExpandLess else AppIcons.Filled.ExpandMore,
                        contentDescription = if (expanded) "طي أرقام بند ${rule.code}" else "فتح أرقام بند ${rule.code}",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
internal fun CollapsibleGroupHeader(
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
                imageVector = if (expanded) AppIcons.Filled.ExpandLess else AppIcons.Filled.ExpandMore,
                contentDescription = if (expanded) "طي المجموعة" else "توسيع المجموعة",
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AnalyzedNumberCard(
    item: AnalyzedNumber,
    isNewDrop: Boolean,
    isStarred: Boolean,
    onToggleStar: () -> Unit,
    onCopy: () -> Unit,
    onReserve: (() -> Unit)? = null,
    showReserveButton: Boolean = onReserve != null,
    cardTagPrefix: String = "registry",
) {
    val palette = VipColors.statusPalette(item.acceptanceStatus)
    val isOled = LocalOledProMode.current
    val isElite = item.primaryGroup == ClassificationGroup.GROUP_1
    val isDual = item.acceptanceStatus == AcceptanceStatus.ACCEPTED_DUAL
    val cardBorder = when {
        isNewDrop -> BorderStroke(1.3.dp, SignalEmerald.copy(alpha = 0.72f))
        isOled && isElite -> BorderStroke(1.2.dp, palette.content.copy(alpha = 0.6f))
        isOled -> BorderStroke(1.dp, palette.content.copy(alpha = 0.38f))
        else -> BorderStroke(1.dp, palette.content.copy(alpha = 0.25f))
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${cardTagPrefix}_card_${item.number}"),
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
                    .padding(start = 8.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VisualNumberAnatomyRow(
                        item = item,
                        compact = true,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (showReserveButton && onReserve != null) {
                            ReserveNumberChipButton(
                                number = item.number,
                                onClick = onReserve,
                                tag = "${cardTagPrefix}_reserve_${item.number}",
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(32.dp)
                                .height(48.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClick = onToggleStar)
                                .testTag("${cardTagPrefix}_star_${item.number}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isStarred) Icons.Filled.Star else AppIcons.Filled.StarBorder,
                                contentDescription = if (isStarred) "إزالة من الخزنة ${item.number}" else "حفظ في الخزنة ${item.number}",
                                tint = if (isStarred) Color(0xFFFFB300) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(32.dp)
                                .height(48.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClick = onCopy)
                                .testTag("${cardTagPrefix}_copy_${item.number}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = AppIcons.Filled.ContentCopy,
                                contentDescription = "نسخ ${item.number}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }

                if (isDual || isNewDrop) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(bottom = 4.dp),
                    ) {
                        if (isDual) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = palette.container,
                            ) {
                                Text(
                                    text = "مرجعي ونمطي معاً",
                                    color = palette.content,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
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
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReserveNumberChipButton(
    number: String,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .widthIn(min = 48.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "حجز $number" }
            .padding(horizontal = 2.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        ) {
            Text(
                text = "حجز",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            )
        }
    }
}
