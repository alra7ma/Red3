package com.example.ui.components

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.MonitorSnapshotEntity
import com.example.model.ChangeDirection
import com.example.model.MonitorTarget
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald
import com.example.util.CountFormatter
import com.example.util.TimeFormatter

@Composable
fun SnapshotRowCard(
    snapshot: MonitorSnapshotEntity,
    minAlertDelta: Long = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong(),
    onDeleteClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val (accentColor, icon, label) = when (snapshot.direction) {
        ChangeDirection.INCREASED -> Triple(
            SignalEmerald,
            Icons.AutoMirrored.Filled.TrendingUp,
            stringResource(R.string.dir_increased),
        )
        ChangeDirection.DECREASED -> Triple(
            SignalAmber,
            Icons.AutoMirrored.Filled.TrendingDown,
            stringResource(R.string.dir_decreased),
        )
        ChangeDirection.BASELINE -> Triple(
            MaterialTheme.colorScheme.primary,
            Icons.Filled.Flag,
            stringResource(R.string.dir_baseline),
        )
        ChangeDirection.ERROR -> Triple(
            MaterialTheme.colorScheme.error,
            Icons.Filled.WarningAmber,
            stringResource(R.string.dir_error),
        )
        ChangeDirection.UNCHANGED -> Triple(
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Filled.Flag,
            stringResource(R.string.dir_unchanged),
        )
    }

    val absoluteTime = TimeFormatter.formatDateTime12h(snapshot.timestampMs)
    val relativeTime = DateUtils.getRelativeTimeSpanString(
        snapshot.timestampMs,
        System.currentTimeMillis(),
        DateUtils.MINUTE_IN_MILLIS,
        DateUtils.FORMAT_ABBREV_RELATIVE,
    ).toString()
    val isAlertIncrease = snapshot.direction == ChangeDirection.INCREASED &&
        snapshot.delta >= minAlertDelta

    Card(
        modifier = modifier.fillMaxWidth(),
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
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp),
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (isAlertIncrease) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = "تنبيه زيادة",
                                tint = SignalEmerald,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    Text(
                        text = "$relativeTime • $absoluteTime",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                if (snapshot.direction == ChangeDirection.ERROR) {
                    Text(
                        text = snapshot.errorMessage ?: "تعذر قراءة العداد",
                        style = MaterialTheme.typography.bodyMedium,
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

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = countSummary,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (snapshot.delta != 0L) {
                            val deltaStr = CountFormatter.formatDelta(snapshot.delta)
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = accentColor.copy(alpha = 0.16f),
                            ) {
                                Text(
                                    text = deltaStr,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = accentColor,
                                )
                            }
                        }
                    }

                    if (snapshot.rawCounterText.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "«${snapshot.rawCounterText}»",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (onDeleteClick != null) {
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .testTag("delete_snapshot_${snapshot.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = stringResource(R.string.snapshot_delete_cd),
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.78f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
