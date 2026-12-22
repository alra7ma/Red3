package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ChangeDirection
import com.example.ui.theme.ChartYAxisPaletteDark
import com.example.ui.theme.ChartYAxisPaletteLight
import com.example.ui.theme.GeminiSapphire
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald
import com.example.util.CountFormatter
import com.example.util.TimeFormatter
import kotlin.math.abs

internal const val DEFAULT_X_AXIS_COLUMNS = 8
internal const val FULLSCREEN_X_AXIS_COLUMNS = 20
internal const val FULLSCREEN_Y_AXIS_ROWS = 9
internal const val FULLSCREEN_Y_AXIS_MAX_ROWS = 15

internal fun computeXTickFractions(tickCount: Int): List<Float> {
    val safeCount = tickCount.coerceAtLeast(2)
    val lastIndex = (safeCount - 1).toFloat()
    return List(safeCount) { index -> index / lastIndex }
}

internal fun yAxisHorizontalLineColor(index: Int, isDark: Boolean): Color {
    val palette = if (isDark) ChartYAxisPaletteDark else ChartYAxisPaletteLight
    val base = palette[index.mod(palette.size)]
    return base.copy(alpha = if (isDark) 0.70f else 0.62f)
}

internal enum class ChartPlotStyle(val labelRes: Int) {
    LINEAR(R.string.chart_style_line),
    SMOOTH(R.string.chart_style_smooth),
}

@Composable
internal fun PrecisionTelemetryCanvas(
    points: List<ChartPoint>,
    bounds: ChartAxisBounds,
    plotStyle: ChartPlotStyle,
    hideDots: Boolean,
    showDayDividers: Boolean = true,
    accentColor: Color,
    minAlertDelta: Long,
    selectedIndex: Int?,
    viewport: ChartZoomViewport,
    canvasHeight: Dp? = 228.dp,
    xTickCount: Int = DEFAULT_X_AXIS_COLUMNS,
    showMinorGrid: Boolean = true,
    canvasTestTag: String = "telemetry_precision_canvas",
    modifier: Modifier = Modifier,
    onSelectIndex: (Int?) -> Unit,
    onViewportChange: (ChartZoomViewport) -> Unit,
) {
    val textMeasurer = rememberTextMeasurer()
    val axisLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val axisSpineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    val majorGridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.34f)
    val minorGridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val isDarkSurface = remember(surfaceColor) {
        (surfaceColor.red * 0.299f + surfaceColor.green * 0.587f + surfaceColor.blue * 0.114f) < 0.5f
    }
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary
    val crosshairColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.52f)
    val tooltipBgColor = MaterialTheme.colorScheme.surfaceVariant
    val tooltipTextColor = MaterialTheme.colorScheme.onSurface

    val axisTextStyle = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        color = axisLabelColor,
    )
    val xLabelFontSize = if (xTickCount >= 16) 6.sp else 6.5.sp
    val xDateTextStyle = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontSize = xLabelFontSize,
        fontWeight = FontWeight.SemiBold,
        color = axisLabelColor,
    )
    val xTimeTextStyle = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontSize = xLabelFontSize,
        fontWeight = FontWeight.Medium,
        color = axisLabelColor.copy(alpha = 0.85f),
    )
    val yPillTextStyle = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontSize = 9.5.sp,
        fontWeight = FontWeight.Bold,
        color = onPrimaryColor,
    )
    val tooltipTextStyle = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        color = tooltipTextColor,
    )

    val tickLayouts = remember(bounds, axisTextStyle) {
        bounds.ticks.map { tick ->
            tick to textMeasurer.measure(CountFormatter.formatCount(tick), axisTextStyle)
        }
    }
    val maxLabelWidthPx = remember(tickLayouts) {
        tickLayouts.maxOfOrNull { it.second.size.width } ?: 32
    }

    val minTimeMs = points.first().timestampMs
    val maxTimeMs = points.last().timestampMs
    val timeSpanMs = (maxTimeMs - minTimeMs).coerceAtLeast(0L)
    val visStartMs = minTimeMs + (timeSpanMs * viewport.startFraction).toLong()
    val visEndMs = minTimeMs + (timeSpanMs * viewport.endFraction).toLong()
    val visSpanMs = (visEndMs - visStartMs).coerceAtLeast(0L)

    val midnightColor = SignalEmerald.copy(alpha = 0.85f)
    val midnightTimestamps = remember(visStartMs, visEndMs) {
        computeMidnightTimestampsInRange(visStartMs, visEndMs)
    }

    val xTickFractions = remember(xTickCount) {
        computeXTickFractions(xTickCount)
    }
    val xAxisLayouts = remember(visStartMs, visSpanMs, xTickFractions, xDateTextStyle, xTimeTextStyle) {
        xTickFractions.map { frac ->
            val ts = visStartMs + (visSpanMs * frac).toLong()
            Triple(
                frac,
                textMeasurer.measure(TimeFormatter.formatShortDate(ts), xDateTextStyle),
                textMeasurer.measure(TimeFormatter.formatCompactTime12h(ts), xTimeTextStyle),
            )
        }
    }

    val selectedPoint = selectedIndex?.takeIf { it in points.indices }?.let { points[it] }
    val selectedYBadgeLayout = remember(selectedPoint, yPillTextStyle) {
        selectedPoint?.let { textMeasurer.measure(CountFormatter.formatCount(it.count), yPillTextStyle) }
    }
    val selectedTooltipLayout = remember(selectedPoint, visSpanMs, timeSpanMs, tooltipTextStyle) {
        selectedPoint?.let { pt ->
            val deltaStr = if (pt.delta != 0L) " (${CountFormatter.formatDelta(pt.delta)})" else ""
            val tStr = formatAdaptiveAxisTime(pt.timestampMs, visSpanMs.coerceAtMost(45L * 60_000L), timeSpanMs)
            textMeasurer.measure("${CountFormatter.formatCount(pt.count)}$deltaStr • $tStr", tooltipTextStyle)
        }
    }

    val gridDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(7f, 6f), 0f) }
    val crosshairDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f) }
    val fillPath = remember { Path() }
    val segPath = remember { Path() }
    val areaGradientColors = remember(accentColor) {
        listOf(accentColor.copy(alpha = 0.24f), accentColor.copy(alpha = 0.02f))
    }

    var cachedCoords by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var cachedPlotBounds by remember { mutableStateOf(0f to 1f) }
    val currentViewport by rememberUpdatedState(viewport)
    val currentOnViewportChange by rememberUpdatedState(onViewportChange)
    val currentOnSelectIndex by rememberUpdatedState(onSelectIndex)
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)

    fun selectNearest(touchX: Float, toggleIfSame: Boolean = false) {
        if (cachedCoords.isEmpty()) return
        val (plotLeft, plotRight) = cachedPlotBounds
        var bestIdx = -1
        var bestDist = Float.MAX_VALUE
        cachedCoords.forEachIndexed { idx, offset ->
            if (offset.x in (plotLeft - 24f)..(plotRight + 24f)) {
                val d = abs(offset.x - touchX)
                if (d < bestDist) {
                    bestDist = d
                    bestIdx = idx
                }
            }
        }
        if (bestIdx >= 0) {
            if (toggleIfSame && bestIdx == currentSelectedIndex) {
                currentOnSelectIndex(null)
            } else {
                currentOnSelectIndex(bestIdx)
            }
        }
    }

    val sizeModifier = if (canvasHeight != null) {
        modifier
            .fillMaxWidth()
            .height(canvasHeight)
    } else {
        modifier.fillMaxSize()
    }

    Canvas(
        modifier = sizeModifier
            .testTag(canvasTestTag)
            .pointerInput(points, maxLabelWidthPx) {
                val leftPad = maxLabelWidthPx + 10.dp.toPx()
                val rightPad = 14.dp.toPx()
                detectChartZoomAndInspectGestures(
                    leftPadPx = { leftPad },
                    rightPadPx = { rightPad },
                    isZoomed = { currentViewport.isZoomed },
                    onTap = { touchX -> selectNearest(touchX, toggleIfSame = true) },
                    onDoubleTap = { focalFrac ->
                        currentOnViewportChange(currentViewport.toggleDoubleTap(focalFrac))
                    },
                    onPinchZoomAndPan = { zoomChange, panDx, focalFrac, plotW ->
                        val next = currentViewport
                            .zoomedBy(zoomChange, focalScreenFraction = focalFrac)
                            .pannedByScreenDelta(panDx, plotW)
                        currentOnViewportChange(next)
                    },
                    onHorizontalDrag = { touchX, deltaX, plotW ->
                        if (currentViewport.isZoomed) {
                            currentOnViewportChange(currentViewport.pannedByScreenDelta(deltaX, plotW))
                        } else {
                            selectNearest(touchX, toggleIfSame = false)
                        }
                    },
                )
            },
    ) {
        val leftPad = maxLabelWidthPx + 10.dp.toPx()
        val rightPad = 14.dp.toPx()
        val topPad = 14.dp.toPx()
        val bottomPad = 36.dp.toPx()

        val usableW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
        val usableH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
        cachedPlotBounds = leftPad to (leftPad + usableW)
        val range = (bounds.maxTick.toDouble() - bounds.minTick.toDouble()).coerceAtLeast(1.0)

        fun yForValue(v: Double): Float {
            val norm = ((v - bounds.minTick.toDouble()) / range).toFloat()
            return topPad + (1f - norm) * usableH
        }

        // 1. Horizontal minor + major grid lines + Y-axis tick marks & labels
        tickLayouts.forEachIndexed { idx, (tick, layout) ->
            val y = yForValue(tick.toDouble())
            val lineColor = yAxisHorizontalLineColor(idx, isDarkSurface)
            drawLine(
                color = lineColor,
                start = Offset(leftPad, y),
                end = Offset(leftPad + usableW, y),
                strokeWidth = 1.25.dp.toPx(),
            )
            drawLine(
                color = lineColor,
                start = Offset(leftPad - 4.5.dp.toPx(), y),
                end = Offset(leftPad, y),
                strokeWidth = 1.4.dp.toPx(),
            )
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(
                    x = (leftPad - layout.size.width - 7.dp.toPx()).coerceAtLeast(0f),
                    y = (y - layout.size.height / 2f).coerceIn(0f, size.height - bottomPad - layout.size.height),
                ),
            )
            if (showMinorGrid && idx < tickLayouts.lastIndex) {
                val nextTick = tickLayouts[idx + 1].first
                val midY = yForValue((tick + nextTick) / 2.0)
                drawLine(
                    color = minorGridColor,
                    start = Offset(leftPad, midY),
                    end = Offset(leftPad + usableW, midY),
                    strokeWidth = 0.75.dp.toPx(),
                )
            }
        }

        // Vertical time gridlines
        xTickFractions.forEach { frac ->
            val x = leftPad + frac * usableW
            if (frac > 0f) {
                drawLine(
                    color = majorGridColor,
                    start = Offset(x, topPad),
                    end = Offset(x, topPad + usableH),
                    strokeWidth = 0.9.dp.toPx(),
                    pathEffect = gridDashEffect,
                )
            }
            drawLine(
                color = axisSpineColor,
                start = Offset(x, topPad + usableH),
                end = Offset(x, topPad + usableH + 4.dp.toPx()),
                strokeWidth = 1.dp.toPx(),
            )
        }

        // Green vertical marker at local midnight (00:00) of every day in the visible span
        if (showDayDividers && visSpanMs > 0L && midnightTimestamps.size <= 120) {
            val midnightStrokePx = 1.5.dp.toPx()
            midnightTimestamps.forEach { midnightMs ->
                val frac = (midnightMs - visStartMs).toFloat() / visSpanMs.toFloat()
                if (frac in 0f..1f) {
                    val mx = leftPad + frac * usableW
                    drawLine(
                        color = midnightColor,
                        start = Offset(mx, topPad),
                        end = Offset(mx, topPad + usableH),
                        strokeWidth = midnightStrokePx,
                    )
                }
            }
        }

        // Axis spines
        drawLine(
            color = axisSpineColor,
            start = Offset(leftPad, topPad),
            end = Offset(leftPad, topPad + usableH),
            strokeWidth = 1.1.dp.toPx(),
        )
        drawLine(
            color = axisSpineColor,
            start = Offset(leftPad, topPad + usableH),
            end = Offset(leftPad + usableW, topPad + usableH),
            strokeWidth = 1.1.dp.toPx(),
        )

        // 2. Time-proportional coordinates mapped to zoomed viewport
        val visStart = viewport.startFraction
        val visSpan = viewport.visibleSpanFraction.coerceAtLeast(1f / ChartZoomViewport.MAX_ZOOM)
        val coords = points.mapIndexed { idx, pt ->
            val u = if (timeSpanMs > 0L) {
                (pt.timestampMs - minTimeMs).toFloat() / timeSpanMs.toFloat()
            } else {
                idx.toFloat() / (points.size - 1).coerceAtLeast(1)
            }
            val zoomedNormX = (u - visStart) / visSpan
            Offset(
                x = leftPad + zoomedNormX * usableW,
                y = yForValue(pt.count.toDouble()),
            )
        }
        cachedCoords = coords

        clipRect(
            left = leftPad,
            top = topPad - 4.dp.toPx(),
            right = leftPad + usableW,
            bottom = topPad + usableH,
        ) {
            fillPath.reset()
            coords.forEachIndexed { idx, pt ->
                if (idx == 0) {
                    fillPath.moveTo(pt.x, pt.y)
                } else {
                    val prev = coords[idx - 1]
                    when (plotStyle) {
                        ChartPlotStyle.LINEAR -> fillPath.lineTo(pt.x, pt.y)
                        ChartPlotStyle.SMOOTH -> {
                            val midX = (prev.x + pt.x) * 0.5f
                            fillPath.cubicTo(midX, prev.y, midX, pt.y, pt.x, pt.y)
                        }
                    }
                }
            }
            fillPath.lineTo(coords.last().x, topPad + usableH)
            fillPath.lineTo(coords.first().x, topPad + usableH)
            fillPath.close()
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = areaGradientColors,
                    startY = topPad,
                    endY = topPad + usableH,
                ),
            )

            val strokeWidth = 2.6.dp.toPx()
            val lineStroke = Stroke(
                width = strokeWidth,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            )
            for (i in 0 until coords.lastIndex) {
                val a = coords[i]
                val b = coords[i + 1]
                if (b.x < leftPad - 4f || a.x > leftPad + usableW + 4f) continue
                val nextPt = points[i + 1]
                val segColor = when {
                    nextPt.count > points[i].count && !nextPt.isPostZero && nextPt.delta >= minAlertDelta -> accentColor
                    nextPt.count > points[i].count -> SignalEmerald
                    nextPt.count < points[i].count -> SignalAmber
                    else -> GeminiSapphire
                }
                segPath.reset()
                segPath.moveTo(a.x, a.y)
                when (plotStyle) {
                    ChartPlotStyle.LINEAR -> segPath.lineTo(b.x, b.y)
                    ChartPlotStyle.SMOOTH -> {
                        val midX = (a.x + b.x) * 0.5f
                        segPath.cubicTo(midX, a.y, midX, b.y, b.x, b.y)
                    }
                }
                drawPath(
                    path = segPath,
                    color = segColor,
                    style = lineStroke,
                )
            }

            if (selectedIndex != null && selectedIndex in coords.indices) {
                val selPt = coords[selectedIndex]
                drawLine(
                    color = crosshairColor,
                    start = Offset(selPt.x, topPad),
                    end = Offset(selPt.x, topPad + usableH),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = crosshairDashEffect,
                )
                drawLine(
                    color = crosshairColor,
                    start = Offset(leftPad, selPt.y),
                    end = Offset(leftPad + usableW, selPt.y),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = crosshairDashEffect,
                )
            }

            if (!hideDots) {
                val visibleDotsCount = coords.count { it.x in (leftPad - 8f)..(leftPad + usableW + 8f) }
                val denseMode = visibleDotsCount > 45
                coords.forEachIndexed { idx, pt ->
                    if (pt.x < leftPad - 12f || pt.x > leftPad + usableW + 12f) return@forEachIndexed
                    val item = points[idx]
                    val isSelected = idx == selectedIndex
                    val isSuddenSurge = !item.isPostZero && item.delta >= minAlertDelta
                    val isImportant = isSelected ||
                        idx == 0 ||
                        idx == coords.lastIndex ||
                        isSuddenSurge ||
                        item.direction == ChangeDirection.DECREASED

                    if (!denseMode || isImportant) {
                        val dotColor = when {
                            item.isLiveTail -> accentColor
                            isSuddenSurge -> accentColor
                            item.direction == ChangeDirection.INCREASED -> SignalEmerald
                            item.direction == ChangeDirection.DECREASED -> SignalAmber
                            item.direction == ChangeDirection.UNCHANGED -> GeminiSapphire
                            else -> accentColor
                        }

                        if (isSelected || isSuddenSurge) {
                            drawCircle(
                                color = dotColor.copy(alpha = if (isSelected) 0.30f else 0.20f),
                                radius = if (isSelected) 10.dp.toPx() else 7.5.dp.toPx(),
                                center = pt,
                            )
                        }

                        val baseRadius = when {
                            isSelected -> 5.5.dp.toPx()
                            denseMode -> 2.8.dp.toPx()
                            else -> 3.8.dp.toPx()
                        }
                        drawCircle(color = dotColor, radius = baseRadius, center = pt)
                        drawCircle(color = surfaceColor, radius = (baseRadius * 0.45f), center = pt)
                    }
                }
            }

            if (selectedIndex != null && selectedIndex in coords.indices && selectedTooltipLayout != null) {
                val selPt = coords[selectedIndex]
                if (selPt.x in leftPad..(leftPad + usableW)) {
                    val padH = 7.dp.toPx()
                    val padV = 4.dp.toPx()
                    val boxW = selectedTooltipLayout.size.width + padH * 2f
                    val boxH = selectedTooltipLayout.size.height + padV * 2f
                    val boxX = (selPt.x - boxW / 2f).coerceIn(
                        leftPad + 4.dp.toPx(),
                        (leftPad + usableW - boxW - 4.dp.toPx()).coerceAtLeast(leftPad + 4.dp.toPx()),
                    )
                    val boxY = if (selPt.y - boxH - 12.dp.toPx() >= topPad) {
                        selPt.y - boxH - 12.dp.toPx()
                    } else {
                        (selPt.y + 12.dp.toPx()).coerceAtMost(
                            (topPad + usableH - boxH - 2.dp.toPx()).coerceAtLeast(topPad)
                        )
                    }
                    drawRoundRect(
                        color = tooltipBgColor.copy(alpha = 0.94f),
                        topLeft = Offset(boxX, boxY),
                        size = Size(boxW, boxH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    )
                    drawRoundRect(
                        color = accentColor.copy(alpha = 0.65f),
                        topLeft = Offset(boxX, boxY),
                        size = Size(boxW, boxH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    drawText(
                        textLayoutResult = selectedTooltipLayout,
                        topLeft = Offset(boxX + padH, boxY + padV),
                    )
                }
            }
        }

        if (selectedIndex != null && selectedIndex in coords.indices && selectedYBadgeLayout != null) {
            val selY = coords[selectedIndex].y
            if (selY in topPad..(topPad + usableH)) {
                val padH = 4.dp.toPx()
                val padV = 2.dp.toPx()
                val pillW = selectedYBadgeLayout.size.width + padH * 2f
                val pillH = selectedYBadgeLayout.size.height + padV * 2f
                val pillX = (leftPad - pillW - 4.dp.toPx()).coerceAtLeast(0f)
                val pillY = (selY - pillH / 2f).coerceIn(
                    topPad,
                    (topPad + usableH - pillH).coerceAtLeast(topPad),
                )
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(pillX, pillY),
                    size = Size(pillW, pillH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                )
                drawText(
                    textLayoutResult = selectedYBadgeLayout,
                    topLeft = Offset(pillX + padH, pillY + padV),
                )
            }
        }

        // 8. X-axis stacked Date (top) + Time (bottom)
        val dateY = topPad + usableH + 5.dp.toPx()
        val lineGapPx = 1.dp.toPx()
        val minLabelGap = 2.dp.toPx()
        val pairWidths = xAxisLayouts.map { (_, dateLayout, timeLayout) ->
            maxOf(dateLayout.size.width, timeLayout.size.width).toFloat()
        }
        val tickXs = xAxisLayouts.map { (frac, _, _) -> leftPad + frac * usableW }
        val packedPositions = computePackedAxisLabelPositions(
            tickXs = tickXs,
            widths = pairWidths,
            leftBound = leftPad,
            rightBound = (leftPad + usableW + 6.dp.toPx()).coerceAtMost(size.width - 2.dp.toPx()),
            minGap = minLabelGap,
        )
        xAxisLayouts.forEachIndexed { idx, (_, dateLayout, timeLayout) ->
            val pairX = packedPositions[idx] ?: return@forEachIndexed
            val pairWidth = pairWidths[idx]
            val dateX = pairX + (pairWidth - dateLayout.size.width) / 2f
            val timeX = pairX + (pairWidth - timeLayout.size.width) / 2f
            val timeY = dateY + dateLayout.size.height + lineGapPx
            drawText(textLayoutResult = dateLayout, topLeft = Offset(dateX, dateY))
            drawText(textLayoutResult = timeLayout, topLeft = Offset(timeX, timeY))
        }
    }
}

@Composable
internal fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
