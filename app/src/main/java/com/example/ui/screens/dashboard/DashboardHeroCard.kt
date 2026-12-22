package com.example.ui.screens.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ChangeDirection
import com.example.ui.icons.AppIcons
import com.example.ui.theme.GeminiCosmicDark
import com.example.ui.theme.GeminiSapphire
import com.example.ui.theme.GeminiViolet
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.SignalSteady
import com.example.util.CountFormatter
import com.example.util.IntervalDurationHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HeroCounterCard(
    accentColor: Color,
    totalCount: Long?,
    lastDelta: Long,
    lastDirection: ChangeDirection = ChangeDirection.UNCHANGED,
    lastError: String?,
    isMonitoringActive: Boolean,
    monitoringIntervalLabel: String,
    isCheckingNow: Boolean,
    isPausedNoInternet: Boolean,
    remainingSeconds: Long?,
    isQuietMutedNow: Boolean,
    morningTimeLabel: String?,
    onStartMonitoring: () -> Unit,
    onStopMonitoring: () -> Unit,
    onCheckNow: () -> Unit,
) {
    val shouldPulse = isMonitoringActive && !isPausedNoInternet
    val pulseScale: Float
    val pulseAlpha: Float
    if (shouldPulse) {
        val pulseTransition = rememberInfiniteTransition(label = "radarPulse")
        val animatedScale by pulseTransition.animateFloat(
            initialValue = 1f,
            targetValue = 1.45f,
            animationSpec = infiniteRepeatable(
                animation = tween(1100),
                repeatMode = RepeatMode.Restart,
            ),
            label = "pulseScale",
        )
        val animatedAlpha by pulseTransition.animateFloat(
            initialValue = 0.7f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(1100),
                repeatMode = RepeatMode.Restart,
            ),
            label = "pulseAlpha",
        )
        pulseScale = animatedScale
        pulseAlpha = animatedAlpha
    } else {
        pulseScale = 1f
        pulseAlpha = 0f
    }

    val cardBorderBrush = remember(isMonitoringActive) {
        if (isMonitoringActive) {
            Brush.linearGradient(
                colors = listOf(
                    SignalEmerald.copy(alpha = 0.7f),
                    GeminiSapphire.copy(alpha = 0.6f),
                )
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    GeminiSapphire.copy(alpha = 0.42f),
                    GeminiViolet.copy(alpha = 0.36f),
                )
            )
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = GeminiCosmicDark),
        border = BorderStroke(width = 1.dp, brush = cardBorderBrush),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val bgBrush = Brush.linearGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.24f),
                            GeminiSapphire.copy(alpha = 0.16f),
                            Color(0xF00A0D16),
                        ),
                    )
                    val glowCenter = Offset(w * 0.85f, h * 0.18f)
                    val glowRadius = (w * 0.55f).coerceAtLeast(1f)
                    val glowBrush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.22f),
                            Color.Transparent,
                        ),
                        center = glowCenter,
                        radius = glowRadius,
                    )
                    val primaryWave = Path().apply {
                        moveTo(0f, h * 0.64f)
                        cubicTo(
                            w * 0.28f, h * 0.42f,
                            w * 0.62f, h * 0.80f,
                            w, h * 0.46f,
                        )
                    }
                    val secondaryWave = Path().apply {
                        moveTo(0f, h * 0.76f)
                        cubicTo(
                            w * 0.34f, h * 0.90f,
                            w * 0.66f, h * 0.50f,
                            w, h * 0.68f,
                        )
                    }
                    val primaryStroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    val secondaryStroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                    val primaryColor = accentColor.copy(alpha = 0.22f)
                    val secondaryColor = GeminiSapphire.copy(alpha = 0.18f)

                    onDrawBehind {
                        drawRect(brush = bgBrush)
                        drawCircle(brush = glowBrush, center = glowCenter, radius = glowRadius)
                        drawPath(path = primaryWave, color = primaryColor, style = primaryStroke)
                        drawPath(path = secondaryWave, color = secondaryColor, style = secondaryStroke)
                    }
                },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = when {
                            isPausedNoInternet -> SignalAmber.copy(alpha = 0.22f)
                            isMonitoringActive -> SignalEmerald.copy(alpha = 0.16f)
                            else -> Color.White.copy(alpha = 0.10f)
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isMonitoringActive && !isPausedNoInternet) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .scale(pulseScale)
                                            .clip(CircleShape)
                                            .background(SignalEmerald.copy(alpha = pulseAlpha)),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isPausedNoInternet -> SignalAmber
                                                isMonitoringActive -> SignalEmerald
                                                else -> Color.Gray
                                            }
                                        ),
                                )
                            }
                            Text(
                                text = when {
                                    isPausedNoInternet -> stringResource(R.string.status_paused_no_internet)
                                    isCheckingNow -> stringResource(R.string.status_scanning_now)
                                    isMonitoringActive -> monitoringIntervalLabel
                                    else -> stringResource(R.string.status_monitoring_idle)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isQuietMutedNow) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = SignalAmber.copy(alpha = 0.18f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Filled.Bedtime,
                                        contentDescription = null,
                                        tint = SignalAmber,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = morningTimeLabel ?: stringResource(R.string.hero_quiet_active_chip),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SignalAmber,
                                    )
                                }
                            }
                        }
                        if (isMonitoringActive && remainingSeconds != null && !isCheckingNow) {
                            val formattedRemaining = IntervalDurationHelper.formatCountdownArabic(remainingSeconds)
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = Color.White.copy(alpha = 0.08f),
                            ) {
                                Text(
                                    text = stringResource(R.string.hero_next_check_chip, formattedRemaining),
                                    modifier = Modifier
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                        .testTag("hero_next_check_chip"),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                    ),
                                    color = Color.White.copy(alpha = 0.84f),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val formattedHeroValue = totalCount?.let { CountFormatter.formatCount(it) }
                        ?: stringResource(R.string.no_reading_yet)
                    val adaptiveHeroStyle = when {
                        formattedHeroValue.length >= 13 -> MaterialTheme.typography.displayLarge.copy(
                            fontSize = 27.sp,
                            lineHeight = 32.sp,
                        )
                        formattedHeroValue.length >= 10 -> MaterialTheme.typography.displayLarge.copy(
                            fontSize = 32.sp,
                            lineHeight = 37.sp,
                        )
                        formattedHeroValue.length >= 7 -> MaterialTheme.typography.displayLarge.copy(
                            fontSize = 39.sp,
                            lineHeight = 44.sp,
                        )
                        else -> MaterialTheme.typography.displayLarge
                    }
                    AnimatedContent(
                        targetState = formattedHeroValue,
                        transitionSpec = {
                            (slideInVertically(tween(110)) { -it / 2 } + fadeIn(tween(95)))
                                .togetherWith(slideOutVertically(tween(90)) { it / 2 } + fadeOut(tween(75)))
                        },
                        label = "counterNumberRoll",
                        modifier = Modifier.align(Alignment.CenterVertically),
                    ) { valueStr ->
                        Text(
                            text = valueStr,
                            style = adaptiveHeroStyle,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("hero_total_count"),
                        )
                    }

                    if (totalCount != null && lastDelta != 0L) {
                        val isUp = lastDelta > 0L
                        val badgeColor = if (isUp) SignalEmerald else SignalAmber
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = badgeColor.copy(alpha = 0.20f),
                            modifier = Modifier
                                .align(Alignment.CenterVertically)
                                .testTag("hero_delta_badge"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = if (isUp) AppIcons.AutoMirrored.Filled.TrendingUp
                                    else AppIcons.AutoMirrored.Filled.TrendingDown,
                                    contentDescription = null,
                                    tint = badgeColor,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = CountFormatter.formatDelta(lastDelta),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = badgeColor,
                                )
                            }
                        }
                    } else if (totalCount != null && lastDirection == ChangeDirection.UNCHANGED) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = SignalSteady.copy(alpha = 0.20f),
                            modifier = Modifier
                                .align(Alignment.CenterVertically)
                                .testTag("hero_unchanged_badge"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = AppIcons.AutoMirrored.Filled.TrendingFlat,
                                    contentDescription = null,
                                    tint = SignalSteady,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(R.string.dir_unchanged),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = SignalSteady,
                                )
                            }
                        }
                    }
                }

                if (totalCount == null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.no_reading_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.68f),
                    )
                }

                if (!lastError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = Color(0x33FF5252),
                    ) {
                        Text(
                            text = lastError,
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFFFB4AB),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                val haptic = LocalHapticFeedback.current
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (isMonitoringActive) onStopMonitoring() else onStartMonitoring()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("toggle_monitoring_button"),
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isMonitoringActive) Color(0xFF2D313D) else accentColor,
                            contentColor = Color.White,
                        ),
                    ) {
                        Icon(
                            imageVector = if (isMonitoringActive) AppIcons.Filled.Stop else Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isMonitoringActive) {
                                stringResource(R.string.btn_stop_monitoring)
                            } else {
                                stringResource(R.string.btn_start_monitoring)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    FilledTonalButton(
                        onClick = onCheckNow,
                        enabled = !isCheckingNow,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("check_now_button"),
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    ) {
                        if (isCheckingNow) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.btn_check_now),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
