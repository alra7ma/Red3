package com.example.ui.components

import com.example.ui.icons.AppIcons
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.GeminiSapphire
import com.example.ui.theme.GeminiViolet
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald

private data class OnboardingFeaturePoint(
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
    val icon: ImageVector,
)

private data class OnboardingStep(
    @StringRes val tagRes: Int,
    @StringRes val titleRes: Int,
    @StringRes val summaryRes: Int,
    @StringRes val tipRes: Int,
    val heroIcon: ImageVector,
    val accent: Color,
    val points: List<OnboardingFeaturePoint>,
)

@Composable
fun OnboardingDialog(
    onFinish: () -> Unit,
    onImportBackupClick: (() -> Unit)? = null,
) {
    val primaryAccent = MaterialTheme.colorScheme.primary
    val steps = remember(primaryAccent) {
        listOf(
            OnboardingStep(
                tagRes = R.string.onboarding_step1_tag,
                titleRes = R.string.onboarding_step1_title,
                summaryRes = R.string.onboarding_step1_summary,
                tipRes = R.string.onboarding_step1_tip,
                heroIcon = AppIcons.Filled.Radar,
                accent = primaryAccent,
                points = listOf(
                    OnboardingFeaturePoint(
                        titleRes = R.string.onboarding_step1_p1_title,
                        descriptionRes = R.string.onboarding_step1_p1_desc,
                        icon = AppIcons.Filled.Schedule,
                    ),
                    OnboardingFeaturePoint(
                        titleRes = R.string.onboarding_step1_p2_title,
                        descriptionRes = R.string.onboarding_step1_p2_desc,
                        icon = AppIcons.Filled.Layers,
                    ),
                    OnboardingFeaturePoint(
                        titleRes = R.string.onboarding_step1_p3_title,
                        descriptionRes = R.string.onboarding_step1_p3_desc,
                        icon = AppIcons.Filled.WifiOff,
                    ),
                ),
            ),
            OnboardingStep(
                tagRes = R.string.onboarding_step2_tag,
                titleRes = R.string.onboarding_step2_title,
                summaryRes = R.string.onboarding_step2_summary,
                tipRes = R.string.onboarding_step2_tip,
                heroIcon = AppIcons.Filled.TouchApp,
                accent = GeminiSapphire,
                points = listOf(
                    OnboardingFeaturePoint(
                        titleRes = R.string.onboarding_step2_p1_title,
                        descriptionRes = R.string.onboarding_step2_p1_desc,
                        icon = AppIcons.Filled.TouchApp,
                    ),
                    OnboardingFeaturePoint(
                        titleRes = R.string.onboarding_step2_p2_title,
                        descriptionRes = R.string.onboarding_step2_p2_desc,
                        icon = AppIcons.Filled.AddCircleOutline,
                    ),
                    OnboardingFeaturePoint(
                        titleRes = R.string.onboarding_step2_p3_title,
                        descriptionRes = R.string.onboarding_step2_p3_desc,
                        icon = AppIcons.Filled.Fullscreen,
                    ),
                ),
            ),
            OnboardingStep(
                tagRes = R.string.onboarding_step3_tag,
                titleRes = R.string.onboarding_step3_title,
                summaryRes = R.string.onboarding_step3_summary,
                tipRes = R.string.onboarding_step3_tip,
                heroIcon = AppIcons.AutoMirrored.Filled.ShowChart,
                accent = Color(0xFF0D9488),
                points = listOf(
                    OnboardingFeaturePoint(
                        titleRes = R.string.onboarding_step3_p1_title,
                        descriptionRes = R.string.onboarding_step3_p1_desc,
                        icon = AppIcons.AutoMirrored.Filled.ShowChart,
                    ),
                    OnboardingFeaturePoint(
                        titleRes = R.string.onboarding_step3_p2_title,
                        descriptionRes = R.string.onboarding_step3_p2_desc,
                        icon = AppIcons.Filled.Bolt,
                    ),
                    OnboardingFeaturePoint(
                        titleRes = R.string.onboarding_step3_p3_title,
                        descriptionRes = R.string.onboarding_step3_p3_desc,
                        icon = AppIcons.Filled.DeleteSweep,
                    ),
                ),
            ),
            OnboardingStep(
                tagRes = R.string.onboarding_step4_tag,
                titleRes = R.string.onboarding_step4_title,
                summaryRes = R.string.onboarding_step4_summary,
                tipRes = R.string.onboarding_step4_tip,
                heroIcon = AppIcons.Filled.AutoAwesome,
                accent = SignalAmber,
                points = listOf(
                    OnboardingFeaturePoint(
                        titleRes = R.string.onboarding_step4_p1_title,
                        descriptionRes = R.string.onboarding_step4_p1_desc,
                        icon = AppIcons.Filled.AutoAwesome,
                    ),
                    OnboardingFeaturePoint(
                        titleRes = R.string.onboarding_step4_p2_title,
                        descriptionRes = R.string.onboarding_step4_p2_desc,
                        icon = AppIcons.AutoMirrored.Filled.CompareArrows,
                    ),
                    OnboardingFeaturePoint(
                        titleRes = R.string.onboarding_step4_p3_title,
                        descriptionRes = R.string.onboarding_step4_p3_desc,
                        icon = AppIcons.Filled.History,
                    ),
                ),
            ),
            OnboardingStep(
                tagRes = R.string.onboarding_step5_tag,
                titleRes = R.string.onboarding_step5_title,
                summaryRes = R.string.onboarding_step5_summary,
                tipRes = R.string.onboarding_step5_tip,
                heroIcon = AppIcons.Filled.NotificationsActive,
                accent = GeminiViolet,
                points = listOf(
                    OnboardingFeaturePoint(
                        titleRes = R.string.onboarding_step5_p1_title,
                        descriptionRes = R.string.onboarding_step5_p1_desc,
                        icon = AppIcons.Filled.Tune,
                    ),
                    OnboardingFeaturePoint(
                        titleRes = R.string.onboarding_step5_p2_title,
                        descriptionRes = R.string.onboarding_step5_p2_desc,
                        icon = AppIcons.Filled.NotificationsActive,
                    ),
                    OnboardingFeaturePoint(
                        titleRes = R.string.onboarding_step5_p3_title,
                        descriptionRes = R.string.onboarding_step5_p3_desc,
                        icon = AppIcons.Filled.Bedtime,
                    ),
                ),
            ),
            OnboardingStep(
                tagRes = R.string.onboarding_step6_tag,
                titleRes = R.string.onboarding_step6_title,
                summaryRes = R.string.onboarding_step6_summary,
                tipRes = R.string.onboarding_step6_tip,
                heroIcon = Icons.Filled.Lock,
                accent = SignalEmerald,
                points = listOf(
                    OnboardingFeaturePoint(
                        titleRes = R.string.onboarding_step6_p1_title,
                        descriptionRes = R.string.onboarding_step6_p1_desc,
                        icon = AppIcons.Filled.PersonSearch,
                    ),
                    OnboardingFeaturePoint(
                        titleRes = R.string.onboarding_step6_p2_title,
                        descriptionRes = R.string.onboarding_step6_p2_desc,
                        icon = AppIcons.Filled.VerifiedUser,
                    ),
                    OnboardingFeaturePoint(
                        titleRes = R.string.onboarding_step6_p3_title,
                        descriptionRes = R.string.onboarding_step6_p3_desc,
                        icon = AppIcons.Filled.Backup,
                    ),
                ),
            ),
        )
    }

    var currentIndex by rememberSaveable { mutableIntStateOf(0) }
    val step = steps[currentIndex]
    val scrollState = rememberScrollState()

    LaunchedEffect(currentIndex) {
        scrollState.scrollTo(0)
    }

    BackHandler(enabled = currentIndex > 0) {
        currentIndex = (currentIndex - 1).coerceAtLeast(0)
    }

    val animatedAccent by animateColorAsState(
        targetValue = step.accent,
        animationSpec = tween(durationMillis = 180),
        label = "onboarding_accent",
    )
    val progressRatio by animateFloatAsState(
        targetValue = (currentIndex + 1).toFloat() / steps.size.toFloat(),
        animationSpec = tween(durationMillis = 200),
        label = "onboarding_progress",
    )

    Dialog(
        onDismissRequest = onFinish,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .heightIn(max = 760.dp)
                .testTag("onboarding_dialog"),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(
                1.dp,
                animatedAccent.copy(alpha = 0.22f),
            ),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Top atmospheric header band
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    animatedAccent.copy(alpha = 0.14f),
                                    animatedAccent.copy(alpha = 0.03f),
                                ),
                            ),
                        )
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = animatedAccent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, animatedAccent.copy(alpha = 0.28f)),
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.onboarding_step_badge,
                                    currentIndex + 1,
                                    steps.size,
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = animatedAccent,
                                modifier = Modifier
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .testTag("onboarding_step_counter"),
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (onImportBackupClick != null) {
                                TextButton(
                                    onClick = onImportBackupClick,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("onboarding_import_backup_button"),
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Filled.FileDownload,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "استيراد نسخة",
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            TextButton(
                                onClick = onFinish,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("onboarding_skip_button"),
                            ) {
                                Text(
                                    text = stringResource(R.string.onboarding_skip),
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    LinearProgressIndicator(
                        progress = { progressRatio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = animatedAccent,
                        trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f),
                        strokeCap = StrokeCap.Round,
                    )
                }

                // Scrollable detailed body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                        .testTag("onboarding_scroll_body"),
                ) {
                    AnimatedContent(
                        targetState = currentIndex,
                        transitionSpec = {
                            fadeIn(tween(150)) togetherWith fadeOut(tween(110))
                        },
                        label = "onboarding_step_content",
                    ) { idx ->
                        val activeStep = steps[idx]
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            // Hero medallion + tag
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.radialGradient(
                                                colors = listOf(
                                                    activeStep.accent.copy(alpha = 0.24f),
                                                    activeStep.accent.copy(alpha = 0.08f),
                                                ),
                                            ),
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = activeStep.heroIcon,
                                        contentDescription = null,
                                        tint = activeStep.accent,
                                        modifier = Modifier.size(30.dp),
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = activeStep.accent.copy(alpha = 0.12f),
                                    ) {
                                        Text(
                                            text = stringResource(activeStep.tagRes),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = activeStep.accent,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = stringResource(activeStep.titleRes),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = stringResource(activeStep.summaryRes),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            // Detailed feature cards
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                activeStep.points.forEach { point ->
                                    OnboardingFeatureCard(
                                        point = point,
                                        accent = activeStep.accent,
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Practical pro-tip callout
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                color = activeStep.accent.copy(alpha = 0.09f),
                                border = BorderStroke(
                                    1.dp,
                                    activeStep.accent.copy(alpha = 0.24f),
                                ),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Filled.Lightbulb,
                                        contentDescription = null,
                                        tint = activeStep.accent,
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(18.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.onboarding_tip_label),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = activeStep.accent,
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = stringResource(activeStep.tipRes),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f),
                )

                // Footer: interactive dots + Previous / Next / Finish buttons
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 288.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        steps.forEachIndexed { idx, stepItem ->
                            val active = idx == currentIndex
                            val dotWidth by animateDpAsState(
                                targetValue = if (active) 24.dp else 8.dp,
                                animationSpec = tween(durationMillis = 160),
                                label = "dot_width_$idx",
                            )
                            val dotLabel = stringResource(stepItem.tagRes)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Tab) { currentIndex = idx }
                                    .semantics {
                                        contentDescription = dotLabel
                                    }
                                    .testTag("onboarding_step_dot_$idx"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .height(8.dp)
                                        .width(dotWidth)
                                        .clip(CircleShape)
                                        .background(
                                            if (active) animatedAccent
                                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.38f),
                                        ),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (currentIndex > 0) {
                            OutlinedButton(
                                onClick = { currentIndex -= 1 },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("onboarding_previous_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.onboarding_previous),
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }

                        if (currentIndex < steps.lastIndex) {
                            Button(
                                onClick = { currentIndex += 1 },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = animatedAccent,
                                    contentColor = Color.White,
                                ),
                                modifier = Modifier
                                    .weight(if (currentIndex > 0) 1.35f else 1f)
                                    .height(48.dp)
                                    .testTag("onboarding_next_button"),
                            ) {
                                Text(
                                    text = stringResource(R.string.onboarding_next),
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            Button(
                                onClick = onFinish,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = animatedAccent,
                                    contentColor = Color.White,
                                ),
                                modifier = Modifier
                                    .weight(1.35f)
                                    .height(48.dp)
                                    .testTag("onboarding_finish_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.onboarding_finish),
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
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
private fun OnboardingFeatureCard(
    point: OnboardingFeaturePoint,
    accent: Color,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = point.icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(point.titleRes),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(point.descriptionRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
