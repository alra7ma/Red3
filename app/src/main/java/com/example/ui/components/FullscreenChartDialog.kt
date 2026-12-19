package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.R
import com.example.ui.icons.AppIcons
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.SignalEmerald

@Composable
internal fun FullscreenTelemetryChartDialog(
    points: List<ChartPoint>,
    bounds: ChartAxisBounds,
    plotStyle: ChartPlotStyle,
    hideDots: Boolean,
    accentColor: Color,
    minAlertDelta: Long,
    selectedIndex: Int?,
    viewport: ChartZoomViewport,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onZoomInStep: () -> Unit,
    onZoomOutStep: () -> Unit,
    onResetZoom: () -> Unit,
    onPanProgressChange: (Float) -> Unit,
    onSelectIndex: (Int?) -> Unit,
    onViewportChange: (ChartZoomViewport) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current

    // Lock screen to sensor landscape while fullscreen chart is open and restore on exit.
    DisposableEffect(context) {
        val activity = context.findActivity()
        val previousOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val activityWindow = activity?.window
        val activityInsetsController = activityWindow?.let { w ->
            WindowCompat.getInsetsController(w, w.decorView)
        }
        activityInsetsController?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        activityInsetsController?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            activityInsetsController?.show(WindowInsetsCompat.Type.systemBars())
            if (activity != null) {
                val restoreOrientation = if (previousOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) {
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                } else {
                    previousOrientation
                }
                activity.requestedOrientation = restoreOrientation
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        BackHandler(onBack = onDismiss)

        val dialogView = LocalView.current
        DisposableEffect(dialogView) {
            val dialogWindow = (dialogView.parent as? DialogWindowProvider)?.window
            dialogWindow?.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            val controller = dialogWindow?.let { w ->
                WindowCompat.getInsetsController(w, dialogView)
            }
            controller?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())

            onDispose {
                controller?.show(WindowInsetsCompat.Type.systemBars())
            }
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
                    .testTag("telemetry_chart_fullscreen_dialog"),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .displayCutoutPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = AppIcons.AutoMirrored.Filled.ShowChart,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.trend_chart_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (points.isNotEmpty()) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                ) {
                                    Text(
                                        text = "${points.size} قراءة",
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFamily,
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        ChartZoomControlBar(
                            viewport = viewport,
                            isExpanded = true,
                            accentColor = accentColor,
                            tagPrefix = "telemetry_chart_fullscreen",
                            onZoomIn = onZoomIn,
                            onZoomOut = onZoomOut,
                            onZoomInStep = onZoomInStep,
                            onZoomOutStep = onZoomOutStep,
                            onResetZoom = onResetZoom,
                            onPanProgressChange = onPanProgressChange,
                            onToggleExpanded = onDismiss,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        PrecisionTelemetryCanvas(
                            points = points,
                            bounds = bounds,
                            plotStyle = plotStyle,
                            hideDots = hideDots,
                            accentColor = accentColor,
                            minAlertDelta = minAlertDelta,
                            selectedIndex = selectedIndex,
                            viewport = viewport,
                            canvasHeight = null,
                            xTickCount = FULLSCREEN_X_AXIS_COLUMNS,
                            canvasTestTag = "telemetry_fullscreen_precision_canvas",
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            onSelectIndex = onSelectIndex,
                            onViewportChange = onViewportChange,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LegendDot(color = SignalEmerald, label = "زيادة")
                            LegendDot(color = SignalAmber, label = "تناقص")
                            LegendDot(
                                color = accentColor,
                                label = stringResource(R.string.chart_sudden_increase),
                            )
                        }
                        Text(
                            text = if (viewport.isZoomed) {
                                stringResource(R.string.chart_hint_zoomed)
                            } else {
                                stringResource(R.string.chart_hint_default)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
