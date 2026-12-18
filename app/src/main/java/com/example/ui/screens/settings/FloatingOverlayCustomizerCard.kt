package com.example.ui.screens.settings

import com.example.ui.icons.AppIcons
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CounterProfile
import com.example.model.FloatingOverlayConfig
import com.example.model.FloatingTapAction
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.CountFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FloatingOverlayCustomizerCard(
    config: FloatingOverlayConfig,
    counters: List<CounterProfile>,
    activeCounterKey: String,
    activeCounterName: String,
    onConfigChange: (FloatingOverlayConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    val previewCounter = config.pinnedCounterKey
        .takeIf { it.isNotBlank() }
        ?.let { pinned -> counters.firstOrNull { it.key == pinned } }
        ?: counters.firstOrNull { it.key == activeCounterKey }

    val previewTitle = previewCounter?.shortTitle ?: activeCounterName
    val previewCount = previewCounter?.stats?.lastKnownCount ?: 2450L
    val previewDelta = previewCounter?.stats?.lastDelta?.takeIf { it != 0L } ?: 15L
    val previewAccent = Color(previewCounter?.effectiveAccentColorArgb ?: 0xFFE60000L)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("floating_overlay_customizer_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        ),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = AppIcons.Filled.PictureInPictureAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "محتوى زر العداد العائم",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                TextButton(
                    onClick = { onConfigChange(FloatingOverlayConfig()) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("floating_config_reset_button"),
                ) {
                    Icon(
                        imageVector = AppIcons.Filled.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("افتراضي")
                }
            }

            Text(
                text = "اختر العداد والمعلومات والأزرار التي تظهر داخل العداد العائم وإجراء الضغط عليه.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Live Capsule Preview
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xFF14161D),
                    border = BorderStroke(1.dp, previewAccent.copy(alpha = 0.7f)),
                    tonalElevation = 4.dp,
                    modifier = Modifier.testTag("floating_overlay_live_preview"),
                ) {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        if (config.showStatusDot) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF00E676)),
                            )
                        }

                        val showTextGroup = config.showCounterName || config.showCountValue || config.showDeltaChip
                        if (showTextGroup) {
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                if (config.showCounterName) {
                                    Text(
                                        text = previewTitle,
                                        color = Color(0xFFB8BECC),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (config.showCountValue || config.showDeltaChip) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        if (config.showCountValue) {
                                            Text(
                                                text = CountFormatter.formatCount(previewCount),
                                                color = Color.White,
                                                fontSize = 16.sp,
                                                fontFamily = JetBrainsMonoFamily,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                        if (config.showDeltaChip) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = Color(0x2600E676),
                                            ) {
                                                Text(
                                                    text = CountFormatter.formatDelta(previewDelta),
                                                    color = Color(0xFF00E676),
                                                    fontSize = 11.sp,
                                                    fontFamily = JetBrainsMonoFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (
                            !config.showVipButton &&
                            !config.showRefreshButton &&
                            !config.showMonitorToggleButton &&
                            !config.showCloseButton
                        ) {
                            Text(
                                text = "عائم",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        if (config.showMonitorToggleButton) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF16A34A)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }

                        if (config.showVipButton) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF2563EB),
                            ) {
                                Text(
                                    text = "⚡ فرز",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }

                        if (config.showRefreshButton) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF2A2F3D)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }

                        if (config.showCloseButton) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF2A2024)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = null,
                                    tint = Color(0xFFFF8A80),
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "معاينة حية • الضغط: ${config.primaryTapAction.arabicTitle} • المطول: ${config.longPressAction.arabicTitle}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

            // 1. Pinned counter selector
            Text(
                text = "العداد المعروض",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(
                    selected = config.pinnedCounterKey.isBlank(),
                    onClick = { onConfigChange(config.copy(pinnedCounterKey = "")) },
                    label = { Text("المتابع حالياً") },
                    leadingIcon = if (config.pinnedCounterKey.isBlank()) {
                        {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else null,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("floating_counter_follow_active"),
                )
                counters.forEach { counter ->
                    val selected = config.pinnedCounterKey == counter.key
                    FilterChip(
                        selected = selected,
                        onClick = { onConfigChange(config.copy(pinnedCounterKey = counter.key)) },
                        label = {
                            Text(
                                text = counter.shortTitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = if (selected) {
                            {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        } else null,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("floating_counter_option_${counter.key}"),
                    )
                }
            }

            // 2. Display metrics inside floating bubble
            Text(
                text = "المعلومات المعروضة",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FloatingToggleChip(
                    label = "نقطة الحالة",
                    selected = config.showStatusDot,
                    onToggle = { onConfigChange(config.copy(showStatusDot = !config.showStatusDot)) },
                    testTag = "floating_toggle_status_dot",
                )
                FloatingToggleChip(
                    label = "اسم العداد",
                    selected = config.showCounterName,
                    onToggle = { onConfigChange(config.copy(showCounterName = !config.showCounterName)) },
                    testTag = "floating_toggle_counter_name",
                )
                FloatingToggleChip(
                    label = "رقم العداد",
                    selected = config.showCountValue,
                    onToggle = { onConfigChange(config.copy(showCountValue = !config.showCountValue)) },
                    testTag = "floating_toggle_count_value",
                )
                FloatingToggleChip(
                    label = "مقدار التغير (+)",
                    selected = config.showDeltaChip,
                    onToggle = { onConfigChange(config.copy(showDeltaChip = !config.showDeltaChip)) },
                    testTag = "floating_toggle_delta_chip",
                )
            }

            // 3. Quick action buttons inside floating bubble
            Text(
                text = "الأزرار داخل العداد العائم",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FloatingToggleChip(
                    label = "⚡ فرز المميز",
                    selected = config.showVipButton,
                    onToggle = { onConfigChange(config.copy(showVipButton = !config.showVipButton)) },
                    testTag = "floating_toggle_vip_button",
                )
                FloatingToggleChip(
                    label = "↻ فحص فوري",
                    selected = config.showRefreshButton,
                    onToggle = { onConfigChange(config.copy(showRefreshButton = !config.showRefreshButton)) },
                    testTag = "floating_toggle_refresh_button",
                )
                FloatingToggleChip(
                    label = "▶/⏸ تشغيل وإيقاف",
                    selected = config.showMonitorToggleButton,
                    onToggle = {
                        onConfigChange(
                            config.copy(showMonitorToggleButton = !config.showMonitorToggleButton)
                        )
                    },
                    testTag = "floating_toggle_monitor_button",
                )
                FloatingToggleChip(
                    label = "✕ زر الإغلاق",
                    selected = config.showCloseButton,
                    onToggle = { onConfigChange(config.copy(showCloseButton = !config.showCloseButton)) },
                    testTag = "floating_toggle_close_button",
                )
            }

            // 4. Tap behavior on floating bubble body
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = AppIcons.Filled.TouchApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "عند الضغط على جسم العداد العائم",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FloatingTapAction.entries.forEach { action ->
                    val selected = config.primaryTapAction == action
                    FilterChip(
                        selected = selected,
                        onClick = { onConfigChange(config.copy(primaryTapAction = action)) },
                        label = { Text(action.arabicTitle) },
                        leadingIcon = if (selected) {
                            {
                                Icon(
                                    imageVector = AppIcons.Filled.Bolt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        } else null,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("floating_tap_action_${action.name.lowercase()}"),
                    )
                }
            }

            // 5. Long press behavior on floating bubble body
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = AppIcons.Filled.TouchApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "عند الضغط مطولاً على جسم العداد العائم",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FloatingTapAction.entries.forEach { action ->
                    val selected = config.longPressAction == action
                    FilterChip(
                        selected = selected,
                        onClick = { onConfigChange(config.copy(longPressAction = action)) },
                        label = { Text(action.arabicTitle) },
                        leadingIcon = if (selected) {
                            {
                                Icon(
                                    imageVector = AppIcons.Filled.Bolt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        } else null,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("floating_long_press_action_${action.name.lowercase()}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingToggleChip(
    label: String,
    selected: Boolean,
    onToggle: () -> Unit,
    testTag: String,
) {
    FilterChip(
        selected = selected,
        onClick = onToggle,
        label = { Text(label) },
        leadingIcon = if (selected) {
            {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        } else null,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag),
    )
}
