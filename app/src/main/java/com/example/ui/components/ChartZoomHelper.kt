package com.example.ui.components

import com.example.ui.icons.AppIcons
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.JetBrainsMonoFamily
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ChartZoomViewport(
    val zoomScale: Float = MIN_ZOOM,
    val centerFraction: Float = 0.5f,
) {
    val safeZoom: Float
        get() = zoomScale.coerceIn(MIN_ZOOM, MAX_ZOOM)

    val isZoomed: Boolean
        get() = safeZoom > 1.02f

    val visibleSpanFraction: Float
        get() = (1f / safeZoom).coerceIn(1f / MAX_ZOOM, 1f)

    val startFraction: Float
        get() = (centerFraction - visibleSpanFraction / 2f).coerceIn(0f, (1f - visibleSpanFraction).coerceAtLeast(0f))

    val endFraction: Float
        get() = (startFraction + visibleSpanFraction).coerceIn(0f, 1f)

    val panProgress: Float
        get() {
            val maxStart = 1f - visibleSpanFraction
            return if (maxStart <= 0.0001f) 0f else (startFraction / maxStart).coerceIn(0f, 1f)
        }

    fun clamped(): ChartZoomViewport {
        val z = if (zoomScale <= 1.02f) MIN_ZOOM else safeZoom
        val span = 1f / z
        val half = span / 2f
        val c = centerFraction.coerceIn(half, (1f - half).coerceAtLeast(half))
        return ChartZoomViewport(zoomScale = z, centerFraction = c)
    }

    fun zoomedBy(factor: Float, focalScreenFraction: Float = 0.5f): ChartZoomViewport {
        if (!factor.isFinite() || factor <= 0f) return this
        val clampedFocal = focalScreenFraction.coerceIn(0f, 1f)
        val focalDataU = startFraction + clampedFocal * visibleSpanFraction
        val rawNextZoom = (safeZoom * factor).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val nextZoom = if (factor < 1f && rawNextZoom <= 1.04f) {
            MIN_ZOOM
        } else if (rawNextZoom <= 1.02f) {
            MIN_ZOOM
        } else {
            rawNextZoom
        }
        if (nextZoom == MIN_ZOOM) {
            return ChartZoomViewport(zoomScale = MIN_ZOOM, centerFraction = 0.5f)
        }
        val nextSpan = 1f / nextZoom
        val nextStart = (focalDataU - clampedFocal * nextSpan).coerceIn(0f, 1f - nextSpan)
        return ChartZoomViewport(
            zoomScale = nextZoom,
            centerFraction = nextStart + nextSpan / 2f,
        ).clamped()
    }

    fun pannedByScreenDelta(deltaPx: Float, plotWidthPx: Float): ChartZoomViewport {
        if (!isZoomed || plotWidthPx <= 1f) return this
        val dataDelta = -(deltaPx / plotWidthPx) * visibleSpanFraction
        return copy(centerFraction = centerFraction + dataDelta).clamped()
    }

    fun withPanProgress(progress: Float): ChartZoomViewport {
        if (!isZoomed) return this
        val maxStart = (1f - visibleSpanFraction).coerceAtLeast(0f)
        val nextStart = progress.coerceIn(0f, 1f) * maxStart
        return copy(centerFraction = nextStart + visibleSpanFraction / 2f).clamped()
    }

    fun toggleDoubleTap(focalScreenFraction: Float = 0.5f): ChartZoomViewport =
        if (isZoomed) reset() else zoomedBy(2.5f, focalScreenFraction)

    fun reset(): ChartZoomViewport = ChartZoomViewport(zoomScale = MIN_ZOOM, centerFraction = 0.5f)

    fun formattedScale(): String {
        val z = safeZoom
        return if (abs(z - z.toInt()) < 0.08f) {
            "${z.toInt()}×"
        } else {
            String.format(Locale.US, "%.1f×", z)
        }
    }

    companion object {
        const val MIN_ZOOM = 1f
        const val MAX_ZOOM = 1000f
    }
}

suspend fun PointerInputScope.detectChartZoomAndInspectGestures(
    leftPadPx: () -> Float,
    rightPadPx: () -> Float,
    isZoomed: () -> Boolean,
    onTap: (touchX: Float) -> Unit,
    onDoubleTap: (focalFraction: Float) -> Unit,
    onPinchZoomAndPan: (zoomChange: Float, panDeltaX: Float, focalFraction: Float, plotWidthPx: Float) -> Unit,
    onHorizontalDrag: (touchX: Float, deltaX: Float, plotWidthPx: Float) -> Unit,
) {
    var lastTapTimeMs = 0L
    var lastTapPos = Offset.Zero

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val touchSlop = viewConfiguration.touchSlop
        var pastSlop = false
        var lockedHorizontal = false
        var lockedVertical = false
        var hadMultiTouch = false

        while (true) {
            val event = awaitPointerEvent()
            val pressed = event.changes.filter { it.pressed }
            val leftPad = leftPadPx()
            val rightPad = rightPadPx()
            val plotWidth = (size.width - leftPad - rightPad).coerceAtLeast(1f)

            if (pressed.isEmpty()) {
                if (!pastSlop && !hadMultiTouch) {
                    val now = System.currentTimeMillis()
                    val focalFrac = ((down.position.x - leftPad) / plotWidth).coerceIn(0f, 1f)
                    onTap(down.position.x)
                    val isDouble = (now - lastTapTimeMs) <= 280L &&
                        (down.position - lastTapPos).getDistance() <= touchSlop * 3.5f
                    if (isDouble) {
                        onDoubleTap(focalFrac)
                        lastTapTimeMs = 0L
                    } else {
                        lastTapTimeMs = now
                        lastTapPos = down.position
                    }
                }
                break
            }

            if (pressed.size >= 2) {
                hadMultiTouch = true
                val zoomChange = event.calculateZoom()
                val panChange = event.calculatePan()
                val centroid = event.calculateCentroid(useCurrent = true)
                if (abs(zoomChange - 1f) > 0.002f || abs(panChange.x) > 0.5f) {
                    val focalFrac = ((centroid.x - leftPad) / plotWidth).coerceIn(0f, 1f)
                    onPinchZoomAndPan(zoomChange, panChange.x, focalFrac, plotWidth)
                }
                event.changes.forEach { if (it.positionChanged()) it.consume() }
            } else if (!hadMultiTouch) {
                val change = pressed.first()
                val totalDelta = change.position - down.position
                if (!pastSlop) {
                    if (totalDelta.getDistance() > touchSlop) {
                        pastSlop = true
                        if (abs(totalDelta.x) >= abs(totalDelta.y)) {
                            lockedHorizontal = true
                            val dx = change.positionChange().x
                            change.consume()
                            onHorizontalDrag(change.position.x, dx, plotWidth)
                        } else {
                            lockedVertical = true
                            // Do not consume vertical scroll so LazyColumn scrolls naturally
                        }
                    }
                } else if (lockedHorizontal) {
                    val dx = change.positionChange().x
                    change.consume()
                    onHorizontalDrag(change.position.x, dx, plotWidth)
                } else if (lockedVertical && isZoomed()) {
                    // Preserve LazyColumn vertical scroll
                }
            }
        }
    }
}

@Composable
fun ChartZoomControlBar(
    viewport: ChartZoomViewport,
    isExpanded: Boolean,
    accentColor: Color,
    tagPrefix: String,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onResetZoom: () -> Unit,
    onPanProgressChange: (Float) -> Unit,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier,
    onZoomInStep: () -> Unit = onZoomIn,
    onZoomOutStep: () -> Unit = onZoomOut,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (viewport.isZoomed) accentColor.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${tagPrefix}_zoom_pill"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                    ) {
                        HoldRepeatableZoomButton(
                            enabled = viewport.isZoomed,
                            onTap = onZoomOut,
                            onHoldStep = onZoomOutStep,
                            contentDescription = stringResource(R.string.chart_zoom_out),
                            testTag = "${tagPrefix}_zoom_out",
                            icon = AppIcons.Filled.ZoomOut,
                        )

                        Text(
                            text = viewport.formattedScale(),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = if (viewport.isZoomed) accentColor
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable(enabled = viewport.isZoomed) { onResetZoom() }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("${tagPrefix}_zoom_reset"),
                        )

                        HoldRepeatableZoomButton(
                            enabled = viewport.safeZoom < ChartZoomViewport.MAX_ZOOM - 0.05f,
                            onTap = onZoomIn,
                            onHoldStep = onZoomInStep,
                            contentDescription = stringResource(R.string.chart_zoom_in),
                            testTag = "${tagPrefix}_zoom_in",
                            icon = AppIcons.Filled.ZoomIn,
                        )
                    }
                }

                if (viewport.isZoomed) {
                    Text(
                        text = stringResource(R.string.chart_zoom_reset),
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { onResetZoom() }
                            .padding(horizontal = 6.dp, vertical = 8.dp)
                            .testTag("${tagPrefix}_zoom_reset_text"),
                    )
                }
            }

            Surface(
                onClick = onToggleExpanded,
                shape = MaterialTheme.shapes.small,
                color = if (isExpanded) accentColor.copy(alpha = 0.14f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isExpanded) accentColor.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("${tagPrefix}_toggle_size"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = if (isExpanded) AppIcons.Filled.CloseFullscreen else AppIcons.Filled.OpenInFull,
                        contentDescription = stringResource(
                            if (isExpanded) R.string.chart_shrink_size else R.string.chart_expand_size
                        ),
                        tint = if (isExpanded) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = stringResource(
                            if (isExpanded) R.string.chart_shrink_short else R.string.chart_expand_short
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        color = if (isExpanded) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (viewport.isZoomed) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Slider(
                    value = viewport.panProgress,
                    onValueChange = onPanProgressChange,
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = accentColor,
                        activeTrackColor = accentColor.copy(alpha = 0.7f),
                        inactiveTrackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("${tagPrefix}_pan_slider"),
                )
            }
        }
    }
}

@Composable
private fun HoldRepeatableZoomButton(
    enabled: Boolean,
    onTap: () -> Unit,
    onHoldStep: () -> Unit,
    contentDescription: String,
    testTag: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnHoldStep by rememberUpdatedState(onHoldStep)
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val contentColor = if (enabled) {
        LocalContentColor.current
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clip(CircleShape)
            .indication(interactionSource, ripple(bounded = false, radius = 24.dp))
            .semantics(mergeDescendants = true) {
                role = Role.Button
                this.contentDescription = contentDescription
                if (!enabled) {
                    disabled()
                }
                onClick(label = contentDescription) {
                    if (currentEnabled) {
                        currentOnTap()
                        true
                    } else {
                        false
                    }
                }
            }
            .testTag(testTag)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!currentEnabled) return@awaitEachGesture
                    val press = PressInteraction.Press(down.position)
                    scope.launch { interactionSource.emit(press) }

                    var didRepeat = false
                    val repeatJob = scope.launch {
                        delay(220L)
                        if (!currentEnabled) return@launch
                        didRepeat = true
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        while (isActive && currentEnabled) {
                            currentOnHoldStep()
                            delay(35L)
                        }
                    }

                    val upOrCancel = waitForUpOrCancellation()
                    repeatJob.cancel()
                    scope.launch {
                        if (upOrCancel != null) {
                            interactionSource.emit(PressInteraction.Release(press))
                        } else {
                            interactionSource.emit(PressInteraction.Cancel(press))
                        }
                    }

                    if (upOrCancel != null && !didRepeat && currentEnabled) {
                        upOrCancel.consume()
                        currentOnTap()
                    }
                }
            },
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(18.dp),
        )
    }
}
