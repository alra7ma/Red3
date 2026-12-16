package com.example.ui.components

import com.example.ui.icons.AppIcons
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.SignalEmerald
import com.example.util.PatternLockHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot

enum class PatternDialogMode {
    CREATE,
    VERIFY,
}

@Composable
fun PatternLockDialog(
    mode: PatternDialogMode,
    title: String,
    subtitle: String,
    persistedFailedAttempts: Int = 0,
    persistedLockoutUntilMs: Long = 0L,
    onDismiss: () -> Unit,
    onVerifyPattern: suspend (List<Int>) -> Boolean = { false },
    onPatternConfirmed: suspend (List<Int>) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var createStageFirstPattern by remember { mutableStateOf<List<Int>?>(null) }
    var isErrorState by remember { mutableStateOf(false) }
    var isSuccessState by remember { mutableStateOf(false) }
    var feedbackText by remember { mutableStateOf<String?>(null) }
    var failedAttempts by remember { mutableIntStateOf(persistedFailedAttempts) }
    var lockoutDeadlineMs by remember {
        mutableStateOf(persistedLockoutUntilMs)
    }
    var lockoutSecondsLeft by remember {
        val rem = ((persistedLockoutUntilMs - System.currentTimeMillis() + 999L) / 1000L)
            .toInt()
            .coerceAtLeast(0)
        mutableIntStateOf(rem)
    }
    var isChecking by remember { mutableStateOf(false) }

    LaunchedEffect(persistedFailedAttempts, persistedLockoutUntilMs) {
        if (mode == PatternDialogMode.VERIFY) {
            failedAttempts = persistedFailedAttempts
            if (persistedLockoutUntilMs > lockoutDeadlineMs) {
                lockoutDeadlineMs = persistedLockoutUntilMs
            } else if (persistedLockoutUntilMs <= System.currentTimeMillis()) {
                lockoutDeadlineMs = persistedLockoutUntilMs
            }
        }
    }

    val activeDots = remember { mutableStateListOf<Int>() }
    var currentFingerOffset by remember { mutableStateOf<Offset?>(null) }
    var gridSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(lockoutDeadlineMs) {
        while (true) {
            val remainingMs = lockoutDeadlineMs - System.currentTimeMillis()
            if (remainingMs <= 0L) {
                lockoutSecondsLeft = 0
                break
            }
            lockoutSecondsLeft = ((remainingMs + 999L) / 1000L).toInt().coerceAtLeast(1)
            delay(500L)
        }
    }

    LaunchedEffect(isErrorState) {
        if (isErrorState) {
            delay(850L)
            activeDots.clear()
            currentFingerOffset = null
            isErrorState = false
        }
    }

    val currentFeedback = feedbackText
    val promptText = when {
        lockoutSecondsLeft > 0 -> stringResource(R.string.pattern_lockout_message, lockoutSecondsLeft)
        currentFeedback != null -> currentFeedback
        mode == PatternDialogMode.CREATE && createStageFirstPattern == null ->
            "ارسم النقش الجديد (٤ نقاط على الأقل)"
        mode == PatternDialogMode.CREATE ->
            "أعد رسم نفس النقش للتأكيد"
        else -> subtitle
    }

    fun dotCenter(index: Int, width: Float, height: Float): Offset {
        val col = index % 3
        val row = index / 3
        val cellW = width / 3f
        val cellH = height / 3f
        return Offset(
            x = cellW * (col + 0.5f),
            y = cellH * (row + 0.5f),
        )
    }

    fun hitTestDot(pos: Offset, width: Float, height: Float): Int? {
        if (width <= 0f || height <= 0f) return null
        val threshold = minOf(width, height) / 3f * 0.36f
        for (i in 0..8) {
            val center = dotCenter(i, width, height)
            if (hypot(pos.x - center.x, pos.y - center.y) <= threshold) {
                return i
            }
        }
        return null
    }

    fun appendDotWithIntermediate(dot: Int) {
        if (activeDots.contains(dot)) return
        val last = activeDots.lastOrNull()
        if (last != null) {
            val mid = PatternLockHelper.intermediateDot(last, dot)
            if (mid != null && !activeDots.contains(mid)) {
                activeDots.add(mid)
            }
        }
        activeDots.add(dot)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun handlePatternComplete() {
        val drawn = activeDots.toList()
        currentFingerOffset = null
        if (drawn.isEmpty()) return

        if (drawn.size < PatternLockHelper.MIN_PATTERN_DOTS) {
            isErrorState = true
            feedbackText = "اربط ٤ نقاط على الأقل"
            return
        }

        if (mode == PatternDialogMode.CREATE) {
            val first = createStageFirstPattern
            if (first == null) {
                createStageFirstPattern = drawn
                activeDots.clear()
                isErrorState = false
                feedbackText = null
            } else if (first == drawn) {
                isSuccessState = true
                isChecking = true
                scope.launch {
                    onPatternConfirmed(drawn)
                    isChecking = false
                    onDismiss()
                }
            } else {
                isErrorState = true
                feedbackText = "النقشان غير متطابقين، أعد المحاولة"
            }
        } else {
            if (lockoutSecondsLeft > 0 || isChecking) {
                activeDots.clear()
                return
            }
            isChecking = true
            scope.launch {
                val valid = onVerifyPattern(drawn)
                isChecking = false
                if (valid) {
                    isSuccessState = true
                    onPatternConfirmed(drawn)
                    onDismiss()
                } else {
                    failedAttempts += 1
                    isErrorState = true
                    if (failedAttempts >= 5) {
                        failedAttempts = 0
                        val candidateEnd = System.currentTimeMillis() + 30_000L
                        lockoutDeadlineMs = maxOf(persistedLockoutUntilMs, candidateEnd)
                    } else {
                        val remaining = (5 - failedAttempts).coerceAtLeast(1)
                        feedbackText = context.getString(R.string.pattern_attempts_left, remaining)
                    }
                }
            }
        }
    }

    val primaryAccent = MaterialTheme.colorScheme.primary
    val lineColor = when {
        isErrorState -> MaterialTheme.colorScheme.error
        isSuccessState -> SignalEmerald
        else -> primaryAccent
    }
    val inactiveDotColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
    val surfaceRingColor = MaterialTheme.colorScheme.surfaceVariant

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (isSuccessState) AppIcons.Filled.LockOpen else Icons.Filled.Lock,
                contentDescription = null,
                tint = if (isSuccessState) SignalEmerald else primaryAccent,
                modifier = Modifier.size(30.dp),
            )
        },
        title = {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = promptText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isErrorState || lockoutSecondsLeft > 0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("pattern_lock_prompt_text"),
                )

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.86f)
                            .aspectRatio(1f)
                            .padding(4.dp)
                            .onSizeChanged { gridSize = it }
                            .pointerInput(lockoutSecondsLeft, isChecking, mode, createStageFirstPattern) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    if (lockoutSecondsLeft > 0 || isChecking) return@awaitEachGesture
                                    isErrorState = false
                                    feedbackText = null
                                    activeDots.clear()
                                    val w = gridSize.width.toFloat()
                                    val h = gridSize.height.toFloat()
                                    hitTestDot(down.position, w, h)?.let(::appendDotWithIntermediate)
                                    currentFingerOffset = down.position

                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull() ?: break
                                        if (!change.pressed) {
                                            break
                                        }
                                        change.consume()
                                        currentFingerOffset = change.position
                                        hitTestDot(change.position, w, h)?.let(::appendDotWithIntermediate)
                                    }
                                    handlePatternComplete()
                                }
                            }
                            .testTag("pattern_lock_grid"),
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height

                            // Connected path lines
                            if (activeDots.isNotEmpty()) {
                                val path = Path()
                                activeDots.forEachIndexed { idx, dotIndex ->
                                    val c = dotCenter(dotIndex, w, h)
                                    if (idx == 0) path.moveTo(c.x, c.y) else path.lineTo(c.x, c.y)
                                }
                                currentFingerOffset?.let { finger ->
                                    path.lineTo(finger.x, finger.y)
                                }
                                drawPath(
                                    path = path,
                                    color = lineColor.copy(alpha = 0.78f),
                                    style = Stroke(
                                        width = 6.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round,
                                    ),
                                )
                            }

                            // 3x3 Dots
                            for (i in 0..8) {
                                val center = dotCenter(i, w, h)
                                val selected = activeDots.contains(i)
                                if (selected) {
                                    drawCircle(
                                        color = lineColor.copy(alpha = 0.18f),
                                        radius = 22.dp.toPx(),
                                        center = center,
                                    )
                                    drawCircle(
                                        color = lineColor,
                                        radius = 22.dp.toPx(),
                                        center = center,
                                        style = Stroke(width = 2.dp.toPx()),
                                    )
                                    drawCircle(
                                        color = lineColor,
                                        radius = 8.dp.toPx(),
                                        center = center,
                                    )
                                } else {
                                    drawCircle(
                                        color = surfaceRingColor,
                                        radius = 16.dp.toPx(),
                                        center = center,
                                    )
                                    drawCircle(
                                        color = inactiveDotColor,
                                        radius = 6.dp.toPx(),
                                        center = center,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (mode == PatternDialogMode.CREATE && createStageFirstPattern != null) {
                TextButton(
                    onClick = {
                        createStageFirstPattern = null
                        activeDots.clear()
                        currentFingerOffset = null
                        isErrorState = false
                        feedbackText = null
                    },
                    modifier = Modifier.testTag("pattern_reset_first_stage_button"),
                ) {
                    Text("رسم نقش آخر")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("pattern_cancel_button"),
            ) {
                Text("إلغاء")
            }
        },
    )
}
