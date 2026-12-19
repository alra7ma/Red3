package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.MonitorSnapshotEntity
import com.example.data.local.isZeroBaselineAnchor
import com.example.model.ChangeDirection
import com.example.model.MonitorTarget
import com.example.ui.icons.AppIcons
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalEmerald
import com.example.util.CountFormatter
import com.example.util.TimeFormatter

private val DecreaseRed = Color(0xFFEF4444)
private val UnchangedDashBg = Color(0xFF2B313E)

@Composable
fun SnapshotRowCard(
    snapshot: MonitorSnapshotEntity,
    minAlertDelta: Long = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong(),
    onDeleteClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val (accentColor, icon, contentDescLabel) = when (snapshot.direction) {
        ChangeDirection.INCREASED -> Triple(
            SignalEmerald,
            AppIcons.AutoMirrored.Filled.TrendingUp,
            stringResource(R.string.dir_increased),
        )
        ChangeDirection.DECREASED -> Triple(
            DecreaseRed,
            AppIcons.AutoMirrored.Filled.TrendingDown,
            stringResource(R.string.dir_decreased),
        )
        ChangeDirection.BASELINE -> Triple(
            MaterialTheme.colorScheme.primary,
            AppIcons.Filled.Flag,
            stringResource(R.string.dir_baseline),
        )
        ChangeDirection.ERROR -> Triple(
            MaterialTheme.colorScheme.error,
            AppIcons.Filled.WarningAmber,
            stringResource(R.string.dir_error),
        )
        ChangeDirection.UNCHANGED -> Triple(
            MaterialTheme.colorScheme.onSurfaceVariant,
            AppIcons.Filled.Flag,
            stringResource(R.string.dir_unchanged),
        )
    }

    val isZeroAnchor = snapshot.isZeroBaselineAnchor()
    val relativeTime = if (isZeroAnchor && snapshot.timestampMs == 0L) {
        "قراءة البداية (ثابتة)"
    } else {
        TimeFormatter.formatArabicRelativeTime(snapshot.timestampMs)
    }
    val arabicDateTime = if (isZeroAnchor && snapshot.timestampMs == 0L) {
        "نقطة البداية الأساسية • غير قابلة للحذف"
    } else {
        TimeFormatter.formatArabicDayMonthTime12hSec(snapshot.timestampMs)
    }
    val isAlertIncrease = snapshot.direction == ChangeDirection.INCREASED &&
        snapshot.delta >= minAlertDelta

    val cardModifier = if (onClick != null) {
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    } else {
        modifier.fillMaxWidth()
    }

    Card(
        modifier = cardModifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (isAlertIncrease) SignalEmerald.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left/Start column: direction icon + delta rate / horizontal white dash underneath
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = contentDescLabel,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp),
                    )
                }

                when {
                    snapshot.direction == ChangeDirection.INCREASED && snapshot.delta > 0L -> {
                        Text(
                            text = "+${CountFormatter.formatCount(snapshot.delta)}",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.ExtraBold,
                            ),
                            color = SignalEmerald,
                        )
                    }
                    snapshot.direction == ChangeDirection.DECREASED && snapshot.delta < 0L -> {
                        Text(
                            text = CountFormatter.formatDelta(snapshot.delta),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.ExtraBold,
                            ),
                            color = DecreaseRed,
                        )
                    }
                    snapshot.direction == ChangeDirection.UNCHANGED || snapshot.direction == ChangeDirection.BASELINE -> {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = UnchangedDashBg,
                        ) {
                            Text(
                                text = "—",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 1.dp),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                ),
                                color = Color.White,
                            )
                        }
                    }
                    snapshot.direction == ChangeDirection.ERROR -> {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = "!",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 1.dp),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // Line 1: Relative Arabic time
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = relativeTime,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isAlertIncrease) {
                        Icon(
                            imageVector = AppIcons.Filled.NotificationsActive,
                            contentDescription = "ضخ مفاجئ",
                            tint = SignalEmerald,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                // Line 2: Exact Arabic Date & Time ("٧ ديسمبر - ١٠:٤٥:١٣م")
                Text(
                    text = arabicDateTime,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                // Line 3: Previous count -> Current count (bold) or Error description
                if (snapshot.direction == ChangeDirection.ERROR) {
                    Text(
                        text = snapshot.errorMessage ?: "تعذر قراءة العداد",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    val countSummary = if (snapshot.previousCount != null && snapshot.currentCount != null) {
                        "${CountFormatter.formatCount(snapshot.previousCount)}  ←  ${CountFormatter.formatCount(snapshot.currentCount)}"
                    } else {
                        snapshot.currentCount?.let { CountFormatter.formatCount(it) } ?: "—"
                    }
                    Text(
                        text = countSummary,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (onDeleteClick != null && !isZeroAnchor) {
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier.testTag("delete_snapshot_${snapshot.id}"),
                ) {
                    Icon(
                        imageVector = AppIcons.Filled.DeleteOutline,
                        contentDescription = stringResource(R.string.snapshot_delete_cd),
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.78f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
