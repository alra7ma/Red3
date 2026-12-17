package com.example.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Bundled subset of the 75 Material vector icons outside material-icons-core,
 * keeping APK size small while preserving crisp Material vector geometry.
 */
object AppIcons {

    private fun icon(
        name: String,
        autoMirror: Boolean = false,
        block: ImageVector.Builder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = autoMirror,
    ).apply(block).build()

    private fun ImageVector.Builder.fillPath(
        evenOdd: Boolean = false,
        block: PathBuilder.() -> Unit,
    ) {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = if (evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
        ) {
            block()
        }
    }

    object Filled {
        private var _addCircleOutline: ImageVector? = null
        val AddCircleOutline: ImageVector
            get() = _addCircleOutline ?: icon("AddCircleOutline") {
                fillPath() {
                    moveTo(13.0f, 7.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(4.0f)
                    lineTo(7.0f, 11.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(4.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-4.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(-4.0f)
                    lineTo(13.0f, 7.0f)
                    close()
                    moveTo(12.0f, 2.0f)
                    curveTo(6.48f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
                    reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
                    reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
                    reflectiveCurveTo(17.52f, 2.0f, 12.0f, 2.0f)
                    close()
                    moveTo(12.0f, 20.0f)
                    curveToRelative(-4.41f, 0.0f, -8.0f, -3.59f, -8.0f, -8.0f)
                    reflectiveCurveToRelative(3.59f, -8.0f, 8.0f, -8.0f)
                    reflectiveCurveToRelative(8.0f, 3.59f, 8.0f, 8.0f)
                    reflectiveCurveToRelative(-3.59f, 8.0f, -8.0f, 8.0f)
                    close()
                }
            }.also { _addCircleOutline = it }

        private var _analytics: ImageVector? = null
        val Analytics: ImageVector
            get() = _analytics ?: icon("Analytics") {
                fillPath() {
                    moveTo(19.0f, 3.0f)
                    lineTo(5.0f, 3.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(14.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(14.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    lineTo(21.0f, 5.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(9.0f, 17.0f)
                    lineTo(7.0f, 17.0f)
                    verticalLineToRelative(-5.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(5.0f)
                    close()
                    moveTo(13.0f, 17.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-3.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(3.0f)
                    close()
                    moveTo(13.0f, 12.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(17.0f, 17.0f)
                    horizontalLineToRelative(-2.0f)
                    lineTo(15.0f, 7.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(10.0f)
                    close()
                }
            }.also { _analytics = it }

        private var _attachMoney: ImageVector? = null
        val AttachMoney: ImageVector
            get() = _attachMoney ?: icon("AttachMoney") {
                fillPath() {
                    moveTo(11.8f, 10.9f)
                    curveToRelative(-2.27f, -0.59f, -3.0f, -1.2f, -3.0f, -2.15f)
                    curveToRelative(0.0f, -1.09f, 1.01f, -1.85f, 2.7f, -1.85f)
                    curveToRelative(1.78f, 0.0f, 2.44f, 0.85f, 2.5f, 2.1f)
                    horizontalLineToRelative(2.21f)
                    curveToRelative(-0.07f, -1.72f, -1.12f, -3.3f, -3.21f, -3.81f)
                    verticalLineTo(3.0f)
                    horizontalLineToRelative(-3.0f)
                    verticalLineToRelative(2.16f)
                    curveToRelative(-1.94f, 0.42f, -3.5f, 1.68f, -3.5f, 3.61f)
                    curveToRelative(0.0f, 2.31f, 1.91f, 3.46f, 4.7f, 4.13f)
                    curveToRelative(2.5f, 0.6f, 3.0f, 1.48f, 3.0f, 2.41f)
                    curveToRelative(0.0f, 0.69f, -0.49f, 1.79f, -2.7f, 1.79f)
                    curveToRelative(-2.06f, 0.0f, -2.87f, -0.92f, -2.98f, -2.1f)
                    horizontalLineToRelative(-2.2f)
                    curveToRelative(0.12f, 2.19f, 1.76f, 3.42f, 3.68f, 3.83f)
                    verticalLineTo(21.0f)
                    horizontalLineToRelative(3.0f)
                    verticalLineToRelative(-2.15f)
                    curveToRelative(1.95f, -0.37f, 3.5f, -1.5f, 3.5f, -3.55f)
                    curveToRelative(0.0f, -2.84f, -2.43f, -3.81f, -4.7f, -4.4f)
                    close()
                }
            }.also { _attachMoney = it }

        private var _audioFile: ImageVector? = null
        val AudioFile: ImageVector
            get() = _audioFile ?: icon("AudioFile") {
                fillPath() {
                    moveTo(14.0f, 2.0f)
                    horizontalLineTo(6.0f)
                    curveTo(4.9f, 2.0f, 4.01f, 2.9f, 4.01f, 4.0f)
                    lineTo(4.0f, 20.0f)
                    curveToRelative(0.0f, 1.1f, 0.89f, 2.0f, 1.99f, 2.0f)
                    horizontalLineTo(18.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineTo(8.0f)
                    lineTo(14.0f, 2.0f)
                    close()
                    moveTo(16.0f, 13.0f)
                    horizontalLineToRelative(-3.0f)
                    verticalLineToRelative(3.75f)
                    curveToRelative(0.0f, 1.24f, -1.01f, 2.25f, -2.25f, 2.25f)
                    reflectiveCurveTo(8.5f, 17.99f, 8.5f, 16.75f)
                    curveToRelative(0.0f, -1.24f, 1.01f, -2.25f, 2.25f, -2.25f)
                    curveToRelative(0.46f, 0.0f, 0.89f, 0.14f, 1.25f, 0.38f)
                    verticalLineTo(11.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineTo(13.0f)
                    close()
                    moveTo(13.0f, 9.0f)
                    verticalLineTo(3.5f)
                    lineTo(18.5f, 9.0f)
                    horizontalLineTo(13.0f)
                    close()
                }
            }.also { _audioFile = it }

        private var _autoAwesome: ImageVector? = null
        val AutoAwesome: ImageVector
            get() = _autoAwesome ?: icon("AutoAwesome") {
                fillPath() {
                    moveTo(19.0f, 9.0f)
                    lineToRelative(1.25f, -2.75f)
                    lineTo(23.0f, 5.0f)
                    lineToRelative(-2.75f, -1.25f)
                    lineTo(19.0f, 1.0f)
                    lineToRelative(-1.25f, 2.75f)
                    lineTo(15.0f, 5.0f)
                    lineToRelative(2.75f, 1.25f)
                    lineTo(19.0f, 9.0f)
                    close()
                    moveTo(11.5f, 9.5f)
                    lineTo(9.0f, 4.0f)
                    lineTo(6.5f, 9.5f)
                    lineTo(1.0f, 12.0f)
                    lineToRelative(5.5f, 2.5f)
                    lineTo(9.0f, 20.0f)
                    lineToRelative(2.5f, -5.5f)
                    lineTo(17.0f, 12.0f)
                    lineToRelative(-5.5f, -2.5f)
                    close()
                    moveTo(19.0f, 15.0f)
                    lineToRelative(-1.25f, 2.75f)
                    lineTo(15.0f, 19.0f)
                    lineToRelative(2.75f, 1.25f)
                    lineTo(19.0f, 23.0f)
                    lineToRelative(1.25f, -2.75f)
                    lineTo(23.0f, 19.0f)
                    lineToRelative(-2.75f, -1.25f)
                    lineTo(19.0f, 15.0f)
                    close()
                }
            }.also { _autoAwesome = it }

        private var _backup: ImageVector? = null
        val Backup: ImageVector
            get() = _backup ?: icon("Backup") {
                fillPath() {
                    moveTo(19.35f, 10.04f)
                    curveTo(18.67f, 6.59f, 15.64f, 4.0f, 12.0f, 4.0f)
                    curveTo(9.11f, 4.0f, 6.6f, 5.64f, 5.35f, 8.04f)
                    curveTo(2.34f, 8.36f, 0.0f, 10.91f, 0.0f, 14.0f)
                    curveToRelative(0.0f, 3.31f, 2.69f, 6.0f, 6.0f, 6.0f)
                    horizontalLineToRelative(13.0f)
                    curveToRelative(2.76f, 0.0f, 5.0f, -2.24f, 5.0f, -5.0f)
                    curveToRelative(0.0f, -2.64f, -2.05f, -4.78f, -4.65f, -4.96f)
                    close()
                    moveTo(14.0f, 13.0f)
                    verticalLineToRelative(4.0f)
                    horizontalLineToRelative(-4.0f)
                    verticalLineToRelative(-4.0f)
                    horizontalLineTo(7.0f)
                    lineToRelative(5.0f, -5.0f)
                    lineToRelative(5.0f, 5.0f)
                    horizontalLineToRelative(-3.0f)
                    close()
                }
            }.also { _backup = it }

        private var _badge: ImageVector? = null
        val Badge: ImageVector
            get() = _badge ?: icon("Badge") {
                fillPath() {
                    moveTo(20.0f, 7.0f)
                    horizontalLineToRelative(-5.0f)
                    verticalLineTo(4.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    horizontalLineToRelative(-2.0f)
                    curveTo(9.9f, 2.0f, 9.0f, 2.9f, 9.0f, 4.0f)
                    verticalLineToRelative(3.0f)
                    horizontalLineTo(4.0f)
                    curveTo(2.9f, 7.0f, 2.0f, 7.9f, 2.0f, 9.0f)
                    verticalLineToRelative(11.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(16.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineTo(9.0f)
                    curveTo(22.0f, 7.9f, 21.1f, 7.0f, 20.0f, 7.0f)
                    close()
                    moveTo(9.0f, 12.0f)
                    curveToRelative(0.83f, 0.0f, 1.5f, 0.67f, 1.5f, 1.5f)
                    reflectiveCurveTo(9.83f, 15.0f, 9.0f, 15.0f)
                    reflectiveCurveToRelative(-1.5f, -0.67f, -1.5f, -1.5f)
                    reflectiveCurveTo(8.17f, 12.0f, 9.0f, 12.0f)
                    close()
                    moveTo(12.0f, 18.0f)
                    horizontalLineTo(6.0f)
                    verticalLineToRelative(-0.75f)
                    curveToRelative(0.0f, -1.0f, 2.0f, -1.5f, 3.0f, -1.5f)
                    reflectiveCurveToRelative(3.0f, 0.5f, 3.0f, 1.5f)
                    verticalLineTo(18.0f)
                    close()
                    moveTo(13.0f, 9.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineTo(4.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineTo(9.0f)
                    close()
                    moveTo(18.0f, 16.5f)
                    horizontalLineToRelative(-4.0f)
                    verticalLineTo(15.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineTo(16.5f)
                    close()
                    moveTo(18.0f, 13.5f)
                    horizontalLineToRelative(-4.0f)
                    verticalLineTo(12.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineTo(13.5f)
                    close()
                }
            }.also { _badge = it }

        private var _batteryChargingFull: ImageVector? = null
        val BatteryChargingFull: ImageVector
            get() = _batteryChargingFull ?: icon("BatteryChargingFull") {
                fillPath() {
                    moveTo(15.67f, 4.0f)
                    horizontalLineTo(14.0f)
                    verticalLineTo(2.0f)
                    horizontalLineToRelative(-4.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineTo(8.33f)
                    curveTo(7.6f, 4.0f, 7.0f, 4.6f, 7.0f, 5.33f)
                    verticalLineToRelative(15.33f)
                    curveTo(7.0f, 21.4f, 7.6f, 22.0f, 8.33f, 22.0f)
                    horizontalLineToRelative(7.33f)
                    curveToRelative(0.74f, 0.0f, 1.34f, -0.6f, 1.34f, -1.33f)
                    verticalLineTo(5.33f)
                    curveTo(17.0f, 4.6f, 16.4f, 4.0f, 15.67f, 4.0f)
                    close()
                    moveTo(11.0f, 20.0f)
                    verticalLineToRelative(-5.5f)
                    horizontalLineTo(9.0f)
                    lineTo(13.0f, 7.0f)
                    verticalLineToRelative(5.5f)
                    horizontalLineToRelative(2.0f)
                    lineTo(11.0f, 20.0f)
                    close()
                }
            }.also { _batteryChargingFull = it }

        private var _bedtime: ImageVector? = null
        val Bedtime: ImageVector
            get() = _bedtime ?: icon("Bedtime") {
                fillPath() {
                    moveTo(12.34f, 2.02f)
                    curveTo(6.59f, 1.82f, 2.0f, 6.42f, 2.0f, 12.0f)
                    curveToRelative(0.0f, 5.52f, 4.48f, 10.0f, 10.0f, 10.0f)
                    curveToRelative(3.71f, 0.0f, 6.93f, -2.02f, 8.66f, -5.02f)
                    curveTo(13.15f, 16.73f, 8.57f, 8.55f, 12.34f, 2.02f)
                    close()
                }
            }.also { _bedtime = it }

        private var _bolt: ImageVector? = null
        val Bolt: ImageVector
            get() = _bolt ?: icon("Bolt") {
                fillPath() {
                    moveTo(11.0f, 21.0f)
                    horizontalLineToRelative(-1.0f)
                    lineToRelative(1.0f, -7.0f)
                    horizontalLineTo(7.5f)
                    curveToRelative(-0.58f, 0.0f, -0.57f, -0.32f, -0.38f, -0.66f)
                    curveToRelative(0.19f, -0.34f, 0.05f, -0.08f, 0.07f, -0.12f)
                    curveTo(8.48f, 10.94f, 10.42f, 7.54f, 13.0f, 3.0f)
                    horizontalLineToRelative(1.0f)
                    lineToRelative(-1.0f, 7.0f)
                    horizontalLineToRelative(3.5f)
                    curveToRelative(0.49f, 0.0f, 0.56f, 0.33f, 0.47f, 0.51f)
                    lineToRelative(-0.07f, 0.15f)
                    curveTo(12.96f, 17.55f, 11.0f, 21.0f, 11.0f, 21.0f)
                    close()
                }
            }.also { _bolt = it }

        private var _bookmarkAdded: ImageVector? = null
        val BookmarkAdded: ImageVector
            get() = _bookmarkAdded ?: icon("BookmarkAdded") {
                fillPath() {
                    moveTo(19.0f, 21.0f)
                    lineToRelative(-7.0f, -3.0f)
                    lineToRelative(-7.0f, 3.0f)
                    verticalLineTo(5.0f)
                    curveToRelative(0.0f, -1.1f, 0.9f, -2.0f, 2.0f, -2.0f)
                    lineToRelative(7.0f, 0.0f)
                    curveToRelative(-0.63f, 0.84f, -1.0f, 1.87f, -1.0f, 3.0f)
                    curveToRelative(0.0f, 2.76f, 2.24f, 5.0f, 5.0f, 5.0f)
                    curveToRelative(0.34f, 0.0f, 0.68f, -0.03f, 1.0f, -0.1f)
                    verticalLineTo(21.0f)
                    close()
                    moveTo(17.83f, 9.0f)
                    lineTo(15.0f, 6.17f)
                    lineToRelative(1.41f, -1.41f)
                    lineToRelative(1.41f, 1.41f)
                    lineToRelative(3.54f, -3.54f)
                    lineToRelative(1.41f, 1.41f)
                    lineTo(17.83f, 9.0f)
                    close()
                }
            }.also { _bookmarkAdded = it }

        private var _bookmarks: ImageVector? = null
        val Bookmarks: ImageVector
            get() = _bookmarks ?: icon("Bookmarks") {
                fillPath() {
                    moveTo(19.0f, 18.0f)
                    lineToRelative(2.0f, 1.0f)
                    verticalLineTo(3.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    horizontalLineTo(8.99f)
                    curveTo(7.89f, 1.0f, 7.0f, 1.9f, 7.0f, 3.0f)
                    horizontalLineToRelative(10.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, 0.9f, 2.0f, 2.0f)
                    verticalLineToRelative(13.0f)
                    close()
                    moveTo(15.0f, 5.0f)
                    horizontalLineTo(5.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(16.0f)
                    lineToRelative(7.0f, -3.0f)
                    lineToRelative(7.0f, 3.0f)
                    verticalLineTo(7.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                }
            }.also { _bookmarks = it }

        private var _brightnessAuto: ImageVector? = null
        val BrightnessAuto: ImageVector
            get() = _brightnessAuto ?: icon("BrightnessAuto") {
                fillPath() {
                    moveTo(10.85f, 12.65f)
                    horizontalLineToRelative(2.3f)
                    lineTo(12.0f, 9.0f)
                    lineToRelative(-1.15f, 3.65f)
                    close()
                    moveTo(20.0f, 8.69f)
                    verticalLineTo(4.0f)
                    horizontalLineToRelative(-4.69f)
                    lineTo(12.0f, 0.69f)
                    lineTo(8.69f, 4.0f)
                    horizontalLineTo(4.0f)
                    verticalLineToRelative(4.69f)
                    lineTo(0.69f, 12.0f)
                    lineTo(4.0f, 15.31f)
                    verticalLineTo(20.0f)
                    horizontalLineToRelative(4.69f)
                    lineTo(12.0f, 23.31f)
                    lineTo(15.31f, 20.0f)
                    horizontalLineTo(20.0f)
                    verticalLineToRelative(-4.69f)
                    lineTo(23.31f, 12.0f)
                    lineTo(20.0f, 8.69f)
                    close()
                    moveTo(14.3f, 16.0f)
                    lineToRelative(-0.7f, -2.0f)
                    horizontalLineToRelative(-3.2f)
                    lineToRelative(-0.7f, 2.0f)
                    horizontalLineTo(7.8f)
                    lineTo(11.0f, 7.0f)
                    horizontalLineToRelative(2.0f)
                    lineToRelative(3.2f, 9.0f)
                    horizontalLineToRelative(-1.9f)
                    close()
                }
            }.also { _brightnessAuto = it }

        private var _closeFullscreen: ImageVector? = null
        val CloseFullscreen: ImageVector
            get() = _closeFullscreen ?: icon("CloseFullscreen") {
                fillPath() {
                    moveTo(22.0f, 3.41f)
                    lineToRelative(-5.29f, 5.29f)
                    lineTo(20.0f, 12.0f)
                    horizontalLineToRelative(-8.0f)
                    verticalLineTo(4.0f)
                    lineToRelative(3.29f, 3.29f)
                    lineTo(20.59f, 2.0f)
                    lineTo(22.0f, 3.41f)
                    close()
                    moveTo(3.41f, 22.0f)
                    lineToRelative(5.29f, -5.29f)
                    lineTo(12.0f, 20.0f)
                    verticalLineToRelative(-8.0f)
                    horizontalLineTo(4.0f)
                    lineToRelative(3.29f, 3.29f)
                    lineTo(2.0f, 20.59f)
                    lineTo(3.41f, 22.0f)
                    close()
                }
            }.also { _closeFullscreen = it }

        private var _contentCopy: ImageVector? = null
        val ContentCopy: ImageVector
            get() = _contentCopy ?: icon("ContentCopy") {
                fillPath() {
                    moveTo(16.0f, 1.0f)
                    lineTo(4.0f, 1.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(14.0f)
                    horizontalLineToRelative(2.0f)
                    lineTo(4.0f, 3.0f)
                    horizontalLineToRelative(12.0f)
                    lineTo(16.0f, 1.0f)
                    close()
                    moveTo(19.0f, 5.0f)
                    lineTo(8.0f, 5.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(14.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(11.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    lineTo(21.0f, 7.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(19.0f, 21.0f)
                    lineTo(8.0f, 21.0f)
                    lineTo(8.0f, 7.0f)
                    horizontalLineToRelative(11.0f)
                    verticalLineToRelative(14.0f)
                    close()
                }
            }.also { _contentCopy = it }

        private var _contentPasteGo: ImageVector? = null
        val ContentPasteGo: ImageVector
            get() = _contentPasteGo ?: icon("ContentPasteGo") {
                fillPath() {
                    moveTo(5.0f, 5.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(3.0f)
                    horizontalLineToRelative(10.0f)
                    verticalLineTo(5.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineTo(5.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    horizontalLineToRelative(-4.18f)
                    curveTo(14.4f, 1.84f, 13.3f, 1.0f, 12.0f, 1.0f)
                    reflectiveCurveTo(9.6f, 1.84f, 9.18f, 3.0f)
                    horizontalLineTo(5.0f)
                    curveTo(3.9f, 3.0f, 3.0f, 3.9f, 3.0f, 5.0f)
                    verticalLineToRelative(14.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(5.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineTo(5.0f)
                    verticalLineTo(5.0f)
                    close()
                    moveTo(12.0f, 3.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, 0.45f, 1.0f, 1.0f)
                    reflectiveCurveToRelative(-0.45f, 1.0f, -1.0f, 1.0f)
                    reflectiveCurveToRelative(-1.0f, -0.45f, -1.0f, -1.0f)
                    reflectiveCurveTo(11.45f, 3.0f, 12.0f, 3.0f)
                    close()
                }
                fillPath() {
                    moveTo(18.01f, 13.0f)
                    lineToRelative(-1.42f, 1.41f)
                    lineToRelative(1.58f, 1.58f)
                    lineToRelative(-6.17f, 0.0f)
                    lineToRelative(0.0f, 2.0f)
                    lineToRelative(6.17f, 0.0f)
                    lineToRelative(-1.58f, 1.59f)
                    lineToRelative(1.42f, 1.41f)
                    lineToRelative(3.99f, -4.0f)
                    close()
                }
            }.also { _contentPasteGo = it }

        private var _contrast: ImageVector? = null
        val Contrast: ImageVector
            get() = _contrast ?: icon("Contrast") {
                fillPath() {
                    moveTo(12.0f, 22.0f)
                    curveToRelative(5.52f, 0.0f, 10.0f, -4.48f, 10.0f, -10.0f)
                    reflectiveCurveTo(17.52f, 2.0f, 12.0f, 2.0f)
                    reflectiveCurveTo(2.0f, 6.48f, 2.0f, 12.0f)
                    reflectiveCurveTo(6.48f, 22.0f, 12.0f, 22.0f)
                    close()
                    moveTo(13.0f, 4.07f)
                    curveToRelative(3.94f, 0.49f, 7.0f, 3.85f, 7.0f, 7.93f)
                    reflectiveCurveToRelative(-3.05f, 7.44f, -7.0f, 7.93f)
                    verticalLineTo(4.07f)
                    close()
                }
            }.also { _contrast = it }

        private var _darkMode: ImageVector? = null
        val DarkMode: ImageVector
            get() = _darkMode ?: icon("DarkMode") {
                fillPath() {
                    moveTo(12.0f, 3.0f)
                    curveToRelative(-4.97f, 0.0f, -9.0f, 4.03f, -9.0f, 9.0f)
                    reflectiveCurveToRelative(4.03f, 9.0f, 9.0f, 9.0f)
                    reflectiveCurveToRelative(9.0f, -4.03f, 9.0f, -9.0f)
                    curveToRelative(0.0f, -0.46f, -0.04f, -0.92f, -0.1f, -1.36f)
                    curveToRelative(-0.98f, 1.37f, -2.58f, 2.26f, -4.4f, 2.26f)
                    curveToRelative(-2.98f, 0.0f, -5.4f, -2.42f, -5.4f, -5.4f)
                    curveToRelative(0.0f, -1.81f, 0.89f, -3.42f, 2.26f, -4.4f)
                    curveTo(12.92f, 3.04f, 12.46f, 3.0f, 12.0f, 3.0f)
                    lineTo(12.0f, 3.0f)
                    close()
                }
            }.also { _darkMode = it }

        private var _dataSaverOff: ImageVector? = null
        val DataSaverOff: ImageVector
            get() = _dataSaverOff ?: icon("DataSaverOff") {
                fillPath() {
                    moveTo(13.0f, 2.05f)
                    verticalLineToRelative(3.03f)
                    curveToRelative(3.39f, 0.49f, 6.0f, 3.39f, 6.0f, 6.92f)
                    curveToRelative(0.0f, 0.9f, -0.18f, 1.75f, -0.48f, 2.54f)
                    lineToRelative(2.6f, 1.53f)
                    curveTo(21.68f, 14.83f, 22.0f, 13.45f, 22.0f, 12.0f)
                    curveTo(22.0f, 6.82f, 18.05f, 2.55f, 13.0f, 2.05f)
                    close()
                    moveTo(12.0f, 19.0f)
                    curveToRelative(-3.87f, 0.0f, -7.0f, -3.13f, -7.0f, -7.0f)
                    curveToRelative(0.0f, -3.53f, 2.61f, -6.43f, 6.0f, -6.92f)
                    verticalLineTo(2.05f)
                    curveTo(5.94f, 2.55f, 2.0f, 6.81f, 2.0f, 12.0f)
                    curveToRelative(0.0f, 5.52f, 4.47f, 10.0f, 9.99f, 10.0f)
                    curveToRelative(3.31f, 0.0f, 6.24f, -1.61f, 8.06f, -4.09f)
                    lineToRelative(-2.6f, -1.53f)
                    curveTo(16.17f, 17.98f, 14.21f, 19.0f, 12.0f, 19.0f)
                    close()
                }
            }.also { _dataSaverOff = it }

        private var _deleteOutline: ImageVector? = null
        val DeleteOutline: ImageVector
            get() = _deleteOutline ?: icon("DeleteOutline") {
                fillPath() {
                    moveTo(6.0f, 19.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(8.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    lineTo(18.0f, 7.0f)
                    lineTo(6.0f, 7.0f)
                    verticalLineToRelative(12.0f)
                    close()
                    moveTo(8.0f, 9.0f)
                    horizontalLineToRelative(8.0f)
                    verticalLineToRelative(10.0f)
                    lineTo(8.0f, 19.0f)
                    lineTo(8.0f, 9.0f)
                    close()
                    moveTo(15.5f, 4.0f)
                    lineToRelative(-1.0f, -1.0f)
                    horizontalLineToRelative(-5.0f)
                    lineToRelative(-1.0f, 1.0f)
                    lineTo(5.0f, 4.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(14.0f)
                    lineTo(19.0f, 4.0f)
                    close()
                }
            }.also { _deleteOutline = it }

        private var _deleteSweep: ImageVector? = null
        val DeleteSweep: ImageVector
            get() = _deleteSweep ?: icon("DeleteSweep") {
                fillPath() {
                    moveTo(15.0f, 16.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(-4.0f)
                    close()
                    moveTo(15.0f, 8.0f)
                    horizontalLineToRelative(7.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(-7.0f)
                    close()
                    moveTo(15.0f, 12.0f)
                    horizontalLineToRelative(6.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(-6.0f)
                    close()
                    moveTo(3.0f, 18.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(6.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    lineTo(13.0f, 8.0f)
                    lineTo(3.0f, 8.0f)
                    verticalLineToRelative(10.0f)
                    close()
                    moveTo(14.0f, 5.0f)
                    horizontalLineToRelative(-3.0f)
                    lineToRelative(-1.0f, -1.0f)
                    lineTo(6.0f, 4.0f)
                    lineTo(5.0f, 5.0f)
                    lineTo(2.0f, 5.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(12.0f)
                    close()
                }
            }.also { _deleteSweep = it }

        private var _editNote: ImageVector? = null
        val EditNote: ImageVector
            get() = _editNote ?: icon("EditNote") {
                fillPath() {
                    moveTo(3.0f, 10.0f)
                    horizontalLineToRelative(11.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineTo(3.0f)
                    verticalLineTo(10.0f)
                    close()
                    moveTo(3.0f, 8.0f)
                    horizontalLineToRelative(11.0f)
                    verticalLineTo(6.0f)
                    horizontalLineTo(3.0f)
                    verticalLineTo(8.0f)
                    close()
                    moveTo(3.0f, 16.0f)
                    horizontalLineToRelative(7.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineTo(3.0f)
                    verticalLineTo(16.0f)
                    close()
                    moveTo(18.01f, 12.87f)
                    lineToRelative(0.71f, -0.71f)
                    curveToRelative(0.39f, -0.39f, 1.02f, -0.39f, 1.41f, 0.0f)
                    lineToRelative(0.71f, 0.71f)
                    curveToRelative(0.39f, 0.39f, 0.39f, 1.02f, 0.0f, 1.41f)
                    lineToRelative(-0.71f, 0.71f)
                    lineTo(18.01f, 12.87f)
                    close()
                    moveTo(17.3f, 13.58f)
                    lineToRelative(-5.3f, 5.3f)
                    verticalLineTo(21.0f)
                    horizontalLineToRelative(2.12f)
                    lineToRelative(5.3f, -5.3f)
                    lineTo(17.3f, 13.58f)
                    close()
                }
            }.also { _editNote = it }

        private var _expandLess: ImageVector? = null
        val ExpandLess: ImageVector
            get() = _expandLess ?: icon("ExpandLess") {
                fillPath() {
                    moveTo(12.0f, 8.0f)
                    lineToRelative(-6.0f, 6.0f)
                    lineToRelative(1.41f, 1.41f)
                    lineTo(12.0f, 10.83f)
                    lineToRelative(4.59f, 4.58f)
                    lineTo(18.0f, 14.0f)
                    close()
                }
            }.also { _expandLess = it }

        private var _expandMore: ImageVector? = null
        val ExpandMore: ImageVector
            get() = _expandMore ?: icon("ExpandMore") {
                fillPath() {
                    moveTo(16.59f, 8.59f)
                    lineTo(12.0f, 13.17f)
                    lineTo(7.41f, 8.59f)
                    lineTo(6.0f, 10.0f)
                    lineToRelative(6.0f, 6.0f)
                    lineToRelative(6.0f, -6.0f)
                    close()
                }
            }.also { _expandMore = it }

        private var _fileDownload: ImageVector? = null
        val FileDownload: ImageVector
            get() = _fileDownload ?: icon("FileDownload") {
                fillPath() {
                    moveTo(19.0f, 9.0f)
                    horizontalLineToRelative(-4.0f)
                    verticalLineTo(3.0f)
                    horizontalLineTo(9.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineTo(5.0f)
                    lineToRelative(7.0f, 7.0f)
                    lineToRelative(7.0f, -7.0f)
                    close()
                    moveTo(5.0f, 18.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(14.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineTo(5.0f)
                    close()
                }
            }.also { _fileDownload = it }

        private var _fileUpload: ImageVector? = null
        val FileUpload: ImageVector
            get() = _fileUpload ?: icon("FileUpload") {
                fillPath() {
                    moveTo(9.0f, 16.0f)
                    horizontalLineToRelative(6.0f)
                    verticalLineToRelative(-6.0f)
                    horizontalLineToRelative(4.0f)
                    lineToRelative(-7.0f, -7.0f)
                    lineToRelative(-7.0f, 7.0f)
                    horizontalLineToRelative(4.0f)
                    close()
                    moveTo(5.0f, 18.0f)
                    horizontalLineToRelative(14.0f)
                    verticalLineToRelative(2.0f)
                    lineTo(5.0f, 20.0f)
                    close()
                }
            }.also { _fileUpload = it }

        private var _flag: ImageVector? = null
        val Flag: ImageVector
            get() = _flag ?: icon("Flag") {
                fillPath() {
                    moveTo(14.4f, 6.0f)
                    lineTo(14.0f, 4.0f)
                    horizontalLineTo(5.0f)
                    verticalLineToRelative(17.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-7.0f)
                    horizontalLineToRelative(5.6f)
                    lineToRelative(0.4f, 2.0f)
                    horizontalLineToRelative(7.0f)
                    verticalLineTo(6.0f)
                    close()
                }
            }.also { _flag = it }

        private var _fullscreen: ImageVector? = null
        val Fullscreen: ImageVector
            get() = _fullscreen ?: icon("Fullscreen") {
                fillPath() {
                    moveTo(7.0f, 14.0f)
                    lineTo(5.0f, 14.0f)
                    verticalLineToRelative(5.0f)
                    horizontalLineToRelative(5.0f)
                    verticalLineToRelative(-2.0f)
                    lineTo(7.0f, 17.0f)
                    verticalLineToRelative(-3.0f)
                    close()
                    moveTo(5.0f, 10.0f)
                    horizontalLineToRelative(2.0f)
                    lineTo(7.0f, 7.0f)
                    horizontalLineToRelative(3.0f)
                    lineTo(10.0f, 5.0f)
                    lineTo(5.0f, 5.0f)
                    verticalLineToRelative(5.0f)
                    close()
                    moveTo(17.0f, 17.0f)
                    horizontalLineToRelative(-3.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(5.0f)
                    verticalLineToRelative(-5.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(3.0f)
                    close()
                    moveTo(14.0f, 5.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(3.0f)
                    verticalLineToRelative(3.0f)
                    horizontalLineToRelative(2.0f)
                    lineTo(19.0f, 5.0f)
                    horizontalLineToRelative(-5.0f)
                    close()
                }
            }.also { _fullscreen = it }

        private var _fullscreenExit: ImageVector? = null
        val FullscreenExit: ImageVector
            get() = _fullscreenExit ?: icon("FullscreenExit") {
                fillPath() {
                    moveTo(5.0f, 16.0f)
                    horizontalLineToRelative(3.0f)
                    verticalLineToRelative(3.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-5.0f)
                    lineTo(5.0f, 14.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(8.0f, 8.0f)
                    lineTo(5.0f, 8.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(5.0f)
                    lineTo(10.0f, 5.0f)
                    lineTo(8.0f, 5.0f)
                    verticalLineToRelative(3.0f)
                    close()
                    moveTo(14.0f, 19.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-3.0f)
                    horizontalLineToRelative(3.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(-5.0f)
                    verticalLineToRelative(5.0f)
                    close()
                    moveTo(16.0f, 8.0f)
                    lineTo(16.0f, 5.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(5.0f)
                    horizontalLineToRelative(5.0f)
                    lineTo(19.0f, 8.0f)
                    horizontalLineToRelative(-3.0f)
                    close()
                }
            }.also { _fullscreenExit = it }

        private var _gpsFixed: ImageVector? = null
        val GpsFixed: ImageVector
            get() = _gpsFixed ?: icon("GpsFixed") {
                fillPath() {
                    moveTo(12.0f, 8.0f)
                    curveToRelative(-2.21f, 0.0f, -4.0f, 1.79f, -4.0f, 4.0f)
                    reflectiveCurveToRelative(1.79f, 4.0f, 4.0f, 4.0f)
                    reflectiveCurveToRelative(4.0f, -1.79f, 4.0f, -4.0f)
                    reflectiveCurveToRelative(-1.79f, -4.0f, -4.0f, -4.0f)
                    close()
                    moveTo(20.94f, 11.0f)
                    curveToRelative(-0.46f, -4.17f, -3.77f, -7.48f, -7.94f, -7.94f)
                    lineTo(13.0f, 1.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(2.06f)
                    curveTo(6.83f, 3.52f, 3.52f, 6.83f, 3.06f, 11.0f)
                    lineTo(1.0f, 11.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(2.06f)
                    curveToRelative(0.46f, 4.17f, 3.77f, 7.48f, 7.94f, 7.94f)
                    lineTo(11.0f, 23.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-2.06f)
                    curveToRelative(4.17f, -0.46f, 7.48f, -3.77f, 7.94f, -7.94f)
                    lineTo(23.0f, 13.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(-2.06f)
                    close()
                    moveTo(12.0f, 19.0f)
                    curveToRelative(-3.87f, 0.0f, -7.0f, -3.13f, -7.0f, -7.0f)
                    reflectiveCurveToRelative(3.13f, -7.0f, 7.0f, -7.0f)
                    reflectiveCurveToRelative(7.0f, 3.13f, 7.0f, 7.0f)
                    reflectiveCurveToRelative(-3.13f, 7.0f, -7.0f, 7.0f)
                    close()
                }
            }.also { _gpsFixed = it }

        private var _history: ImageVector? = null
        val History: ImageVector
            get() = _history ?: icon("History") {
                fillPath() {
                    moveTo(13.0f, 3.0f)
                    curveToRelative(-4.97f, 0.0f, -9.0f, 4.03f, -9.0f, 9.0f)
                    lineTo(1.0f, 12.0f)
                    lineToRelative(3.89f, 3.89f)
                    lineToRelative(0.07f, 0.14f)
                    lineTo(9.0f, 12.0f)
                    lineTo(6.0f, 12.0f)
                    curveToRelative(0.0f, -3.87f, 3.13f, -7.0f, 7.0f, -7.0f)
                    reflectiveCurveToRelative(7.0f, 3.13f, 7.0f, 7.0f)
                    reflectiveCurveToRelative(-3.13f, 7.0f, -7.0f, 7.0f)
                    curveToRelative(-1.93f, 0.0f, -3.68f, -0.79f, -4.94f, -2.06f)
                    lineToRelative(-1.42f, 1.42f)
                    curveTo(8.27f, 19.99f, 10.51f, 21.0f, 13.0f, 21.0f)
                    curveToRelative(4.97f, 0.0f, 9.0f, -4.03f, 9.0f, -9.0f)
                    reflectiveCurveToRelative(-4.03f, -9.0f, -9.0f, -9.0f)
                    close()
                    moveTo(12.0f, 8.0f)
                    verticalLineToRelative(5.0f)
                    lineToRelative(4.28f, 2.54f)
                    lineToRelative(0.72f, -1.21f)
                    lineToRelative(-3.5f, -2.08f)
                    lineTo(13.5f, 8.0f)
                    lineTo(12.0f, 8.0f)
                    close()
                }
            }.also { _history = it }

        private var _layers: ImageVector? = null
        val Layers: ImageVector
            get() = _layers ?: icon("Layers") {
                fillPath() {
                    moveTo(11.99f, 18.54f)
                    lineToRelative(-7.37f, -5.73f)
                    lineTo(3.0f, 14.07f)
                    lineToRelative(9.0f, 7.0f)
                    lineToRelative(9.0f, -7.0f)
                    lineToRelative(-1.63f, -1.27f)
                    lineToRelative(-7.38f, 5.74f)
                    close()
                    moveTo(12.0f, 16.0f)
                    lineToRelative(7.36f, -5.73f)
                    lineTo(21.0f, 9.0f)
                    lineToRelative(-9.0f, -7.0f)
                    lineToRelative(-9.0f, 7.0f)
                    lineToRelative(1.63f, 1.27f)
                    lineTo(12.0f, 16.0f)
                    close()
                }
            }.also { _layers = it }

        private var _lightMode: ImageVector? = null
        val LightMode: ImageVector
            get() = _lightMode ?: icon("LightMode") {
                fillPath() {
                    moveTo(12.0f, 7.0f)
                    curveToRelative(-2.76f, 0.0f, -5.0f, 2.24f, -5.0f, 5.0f)
                    reflectiveCurveToRelative(2.24f, 5.0f, 5.0f, 5.0f)
                    reflectiveCurveToRelative(5.0f, -2.24f, 5.0f, -5.0f)
                    reflectiveCurveTo(14.76f, 7.0f, 12.0f, 7.0f)
                    lineTo(12.0f, 7.0f)
                    close()
                    moveTo(2.0f, 13.0f)
                    lineToRelative(2.0f, 0.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    lineToRelative(-2.0f, 0.0f)
                    curveToRelative(-0.55f, 0.0f, -1.0f, 0.45f, -1.0f, 1.0f)
                    reflectiveCurveTo(1.45f, 13.0f, 2.0f, 13.0f)
                    close()
                    moveTo(20.0f, 13.0f)
                    lineToRelative(2.0f, 0.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    lineToRelative(-2.0f, 0.0f)
                    curveToRelative(-0.55f, 0.0f, -1.0f, 0.45f, -1.0f, 1.0f)
                    reflectiveCurveTo(19.45f, 13.0f, 20.0f, 13.0f)
                    close()
                    moveTo(11.0f, 2.0f)
                    verticalLineToRelative(2.0f)
                    curveToRelative(0.0f, 0.55f, 0.45f, 1.0f, 1.0f, 1.0f)
                    reflectiveCurveToRelative(1.0f, -0.45f, 1.0f, -1.0f)
                    verticalLineTo(2.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveTo(11.0f, 1.45f, 11.0f, 2.0f)
                    close()
                    moveTo(11.0f, 20.0f)
                    verticalLineToRelative(2.0f)
                    curveToRelative(0.0f, 0.55f, 0.45f, 1.0f, 1.0f, 1.0f)
                    reflectiveCurveToRelative(1.0f, -0.45f, 1.0f, -1.0f)
                    verticalLineToRelative(-2.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    curveTo(11.45f, 19.0f, 11.0f, 19.45f, 11.0f, 20.0f)
                    close()
                    moveTo(5.99f, 4.58f)
                    curveToRelative(-0.39f, -0.39f, -1.03f, -0.39f, -1.41f, 0.0f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.03f, 0.0f, 1.41f)
                    lineToRelative(1.06f, 1.06f)
                    curveToRelative(0.39f, 0.39f, 1.03f, 0.39f, 1.41f, 0.0f)
                    reflectiveCurveToRelative(0.39f, -1.03f, 0.0f, -1.41f)
                    lineTo(5.99f, 4.58f)
                    close()
                    moveTo(18.36f, 16.95f)
                    curveToRelative(-0.39f, -0.39f, -1.03f, -0.39f, -1.41f, 0.0f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.03f, 0.0f, 1.41f)
                    lineToRelative(1.06f, 1.06f)
                    curveToRelative(0.39f, 0.39f, 1.03f, 0.39f, 1.41f, 0.0f)
                    curveToRelative(0.39f, -0.39f, 0.39f, -1.03f, 0.0f, -1.41f)
                    lineTo(18.36f, 16.95f)
                    close()
                    moveTo(19.42f, 5.99f)
                    curveToRelative(0.39f, -0.39f, 0.39f, -1.03f, 0.0f, -1.41f)
                    curveToRelative(-0.39f, -0.39f, -1.03f, -0.39f, -1.41f, 0.0f)
                    lineToRelative(-1.06f, 1.06f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.03f, 0.0f, 1.41f)
                    reflectiveCurveToRelative(1.03f, 0.39f, 1.41f, 0.0f)
                    lineTo(19.42f, 5.99f)
                    close()
                    moveTo(7.05f, 18.36f)
                    curveToRelative(0.39f, -0.39f, 0.39f, -1.03f, 0.0f, -1.41f)
                    curveToRelative(-0.39f, -0.39f, -1.03f, -0.39f, -1.41f, 0.0f)
                    lineToRelative(-1.06f, 1.06f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.03f, 0.0f, 1.41f)
                    reflectiveCurveToRelative(1.03f, 0.39f, 1.41f, 0.0f)
                    lineTo(7.05f, 18.36f)
                    close()
                }
            }.also { _lightMode = it }

        private var _lightbulb: ImageVector? = null
        val Lightbulb: ImageVector
            get() = _lightbulb ?: icon("Lightbulb") {
                fillPath() {
                    moveTo(9.0f, 21.0f)
                    curveToRelative(0.0f, 0.5f, 0.4f, 1.0f, 1.0f, 1.0f)
                    horizontalLineToRelative(4.0f)
                    curveToRelative(0.6f, 0.0f, 1.0f, -0.5f, 1.0f, -1.0f)
                    verticalLineToRelative(-1.0f)
                    lineTo(9.0f, 20.0f)
                    verticalLineToRelative(1.0f)
                    close()
                    moveTo(12.0f, 2.0f)
                    curveTo(8.1f, 2.0f, 5.0f, 5.1f, 5.0f, 9.0f)
                    curveToRelative(0.0f, 2.4f, 1.2f, 4.5f, 3.0f, 5.7f)
                    lineTo(8.0f, 17.0f)
                    curveToRelative(0.0f, 0.5f, 0.4f, 1.0f, 1.0f, 1.0f)
                    horizontalLineToRelative(6.0f)
                    curveToRelative(0.6f, 0.0f, 1.0f, -0.5f, 1.0f, -1.0f)
                    verticalLineToRelative(-2.3f)
                    curveToRelative(1.8f, -1.3f, 3.0f, -3.4f, 3.0f, -5.7f)
                    curveToRelative(0.0f, -3.9f, -3.1f, -7.0f, -7.0f, -7.0f)
                    close()
                }
            }.also { _lightbulb = it }

        private var _localFireDepartment: ImageVector? = null
        val LocalFireDepartment: ImageVector
            get() = _localFireDepartment ?: icon("LocalFireDepartment") {
                fillPath() {
                    moveTo(12.0f, 12.9f)
                    lineToRelative(-2.13f, 2.09f)
                    curveTo(9.31f, 15.55f, 9.0f, 16.28f, 9.0f, 17.06f)
                    curveTo(9.0f, 18.68f, 10.35f, 20.0f, 12.0f, 20.0f)
                    reflectiveCurveToRelative(3.0f, -1.32f, 3.0f, -2.94f)
                    curveToRelative(0.0f, -0.78f, -0.31f, -1.52f, -0.87f, -2.07f)
                    lineTo(12.0f, 12.9f)
                    close()
                }
                fillPath() {
                    moveTo(16.0f, 6.0f)
                    lineToRelative(-0.44f, 0.55f)
                    curveTo(14.38f, 8.02f, 12.0f, 7.19f, 12.0f, 5.3f)
                    verticalLineTo(2.0f)
                    curveToRelative(0.0f, 0.0f, -8.0f, 4.0f, -8.0f, 11.0f)
                    curveToRelative(0.0f, 2.92f, 1.56f, 5.47f, 3.89f, 6.86f)
                    curveTo(7.33f, 19.07f, 7.0f, 18.1f, 7.0f, 17.06f)
                    curveToRelative(0.0f, -1.32f, 0.52f, -2.56f, 1.47f, -3.5f)
                    lineTo(12.0f, 10.1f)
                    lineToRelative(3.53f, 3.47f)
                    curveToRelative(0.95f, 0.93f, 1.47f, 2.17f, 1.47f, 3.5f)
                    curveToRelative(0.0f, 1.02f, -0.31f, 1.96f, -0.85f, 2.75f)
                    curveToRelative(1.89f, -1.15f, 3.29f, -3.06f, 3.71f, -5.3f)
                    curveTo(20.52f, 10.97f, 18.79f, 7.62f, 16.0f, 6.0f)
                    close()
                }
            }.also { _localFireDepartment = it }

        private var _lockOpen: ImageVector? = null
        val LockOpen: ImageVector
            get() = _lockOpen ?: icon("LockOpen") {
                fillPath() {
                    moveTo(12.0f, 17.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
                    reflectiveCurveToRelative(-2.0f, 0.9f, -2.0f, 2.0f)
                    reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
                    close()
                    moveTo(18.0f, 8.0f)
                    horizontalLineToRelative(-1.0f)
                    lineTo(17.0f, 6.0f)
                    curveToRelative(0.0f, -2.76f, -2.24f, -5.0f, -5.0f, -5.0f)
                    reflectiveCurveTo(7.0f, 3.24f, 7.0f, 6.0f)
                    horizontalLineToRelative(1.9f)
                    curveToRelative(0.0f, -1.71f, 1.39f, -3.1f, 3.1f, -3.1f)
                    curveToRelative(1.71f, 0.0f, 3.1f, 1.39f, 3.1f, 3.1f)
                    verticalLineToRelative(2.0f)
                    lineTo(6.0f, 8.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(10.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(12.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    lineTo(20.0f, 10.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(18.0f, 20.0f)
                    lineTo(6.0f, 20.0f)
                    lineTo(6.0f, 10.0f)
                    horizontalLineToRelative(12.0f)
                    verticalLineToRelative(10.0f)
                    close()
                }
            }.also { _lockOpen = it }

        private var _musicNote: ImageVector? = null
        val MusicNote: ImageVector
            get() = _musicNote ?: icon("MusicNote") {
                fillPath() {
                    moveTo(12.0f, 3.0f)
                    verticalLineToRelative(10.55f)
                    curveToRelative(-0.59f, -0.34f, -1.27f, -0.55f, -2.0f, -0.55f)
                    curveToRelative(-2.21f, 0.0f, -4.0f, 1.79f, -4.0f, 4.0f)
                    reflectiveCurveToRelative(1.79f, 4.0f, 4.0f, 4.0f)
                    reflectiveCurveToRelative(4.0f, -1.79f, 4.0f, -4.0f)
                    verticalLineTo(7.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineTo(3.0f)
                    horizontalLineToRelative(-6.0f)
                    close()
                }
            }.also { _musicNote = it }

        private var _notificationsActive: ImageVector? = null
        val NotificationsActive: ImageVector
            get() = _notificationsActive ?: icon("NotificationsActive") {
                fillPath() {
                    moveTo(7.58f, 4.08f)
                    lineTo(6.15f, 2.65f)
                    curveTo(3.75f, 4.48f, 2.17f, 7.3f, 2.03f, 10.5f)
                    horizontalLineToRelative(2.0f)
                    curveToRelative(0.15f, -2.65f, 1.51f, -4.97f, 3.55f, -6.42f)
                    close()
                    moveTo(19.97f, 10.5f)
                    horizontalLineToRelative(2.0f)
                    curveToRelative(-0.15f, -3.2f, -1.73f, -6.02f, -4.12f, -7.85f)
                    lineToRelative(-1.42f, 1.43f)
                    curveToRelative(2.02f, 1.45f, 3.39f, 3.77f, 3.54f, 6.42f)
                    close()
                    moveTo(18.0f, 11.0f)
                    curveToRelative(0.0f, -3.07f, -1.64f, -5.64f, -4.5f, -6.32f)
                    lineTo(13.5f, 4.0f)
                    curveToRelative(0.0f, -0.83f, -0.67f, -1.5f, -1.5f, -1.5f)
                    reflectiveCurveToRelative(-1.5f, 0.67f, -1.5f, 1.5f)
                    verticalLineToRelative(0.68f)
                    curveTo(7.63f, 5.36f, 6.0f, 7.92f, 6.0f, 11.0f)
                    verticalLineToRelative(5.0f)
                    lineToRelative(-2.0f, 2.0f)
                    verticalLineToRelative(1.0f)
                    horizontalLineToRelative(16.0f)
                    verticalLineToRelative(-1.0f)
                    lineToRelative(-2.0f, -2.0f)
                    verticalLineToRelative(-5.0f)
                    close()
                    moveTo(12.0f, 22.0f)
                    curveToRelative(0.14f, 0.0f, 0.27f, -0.01f, 0.4f, -0.04f)
                    curveToRelative(0.65f, -0.14f, 1.18f, -0.58f, 1.44f, -1.18f)
                    curveToRelative(0.1f, -0.24f, 0.15f, -0.5f, 0.15f, -0.78f)
                    horizontalLineToRelative(-4.0f)
                    curveToRelative(0.01f, 1.1f, 0.9f, 2.0f, 2.01f, 2.0f)
                    close()
                }
            }.also { _notificationsActive = it }

        private var _notificationsOff: ImageVector? = null
        val NotificationsOff: ImageVector
            get() = _notificationsOff ?: icon("NotificationsOff") {
                fillPath() {
                    moveTo(20.0f, 18.69f)
                    lineTo(7.84f, 6.14f)
                    lineTo(5.27f, 3.49f)
                    lineTo(4.0f, 4.76f)
                    lineToRelative(2.8f, 2.8f)
                    verticalLineToRelative(0.01f)
                    curveToRelative(-0.52f, 0.99f, -0.8f, 2.16f, -0.8f, 3.42f)
                    verticalLineToRelative(5.0f)
                    lineToRelative(-2.0f, 2.0f)
                    verticalLineToRelative(1.0f)
                    horizontalLineToRelative(13.73f)
                    lineToRelative(2.0f, 2.0f)
                    lineTo(21.0f, 19.72f)
                    lineToRelative(-1.0f, -1.03f)
                    close()
                    moveTo(12.0f, 22.0f)
                    curveToRelative(1.11f, 0.0f, 2.0f, -0.89f, 2.0f, -2.0f)
                    horizontalLineToRelative(-4.0f)
                    curveToRelative(0.0f, 1.11f, 0.89f, 2.0f, 2.0f, 2.0f)
                    close()
                    moveTo(18.0f, 14.68f)
                    lineTo(18.0f, 11.0f)
                    curveToRelative(0.0f, -3.08f, -1.64f, -5.64f, -4.5f, -6.32f)
                    lineTo(13.5f, 4.0f)
                    curveToRelative(0.0f, -0.83f, -0.67f, -1.5f, -1.5f, -1.5f)
                    reflectiveCurveToRelative(-1.5f, 0.67f, -1.5f, 1.5f)
                    verticalLineToRelative(0.68f)
                    curveToRelative(-0.15f, 0.03f, -0.29f, 0.08f, -0.42f, 0.12f)
                    curveToRelative(-0.1f, 0.03f, -0.2f, 0.07f, -0.3f, 0.11f)
                    horizontalLineToRelative(-0.01f)
                    curveToRelative(-0.01f, 0.0f, -0.01f, 0.0f, -0.02f, 0.01f)
                    curveToRelative(-0.23f, 0.09f, -0.46f, 0.2f, -0.68f, 0.31f)
                    curveToRelative(0.0f, 0.0f, -0.01f, 0.0f, -0.01f, 0.01f)
                    lineTo(18.0f, 14.68f)
                    close()
                }
            }.also { _notificationsOff = it }

        private var _openInFull: ImageVector? = null
        val OpenInFull: ImageVector
            get() = _openInFull ?: icon("OpenInFull") {
                fillPath() {
                    moveTo(21.0f, 11.0f)
                    lineToRelative(0.0f, -8.0f)
                    lineToRelative(-8.0f, 0.0f)
                    lineToRelative(3.29f, 3.29f)
                    lineToRelative(-10.0f, 10.0f)
                    lineToRelative(-3.29f, -3.29f)
                    lineToRelative(0.0f, 8.0f)
                    lineToRelative(8.0f, 0.0f)
                    lineToRelative(-3.29f, -3.29f)
                    lineToRelative(10.0f, -10.0f)
                    close()
                }
            }.also { _openInFull = it }

        private var _palette: ImageVector? = null
        val Palette: ImageVector
            get() = _palette ?: icon("Palette") {
                fillPath() {
                    moveTo(12.0f, 2.0f)
                    curveTo(6.49f, 2.0f, 2.0f, 6.49f, 2.0f, 12.0f)
                    reflectiveCurveToRelative(4.49f, 10.0f, 10.0f, 10.0f)
                    curveToRelative(1.38f, 0.0f, 2.5f, -1.12f, 2.5f, -2.5f)
                    curveToRelative(0.0f, -0.61f, -0.23f, -1.2f, -0.64f, -1.67f)
                    curveToRelative(-0.08f, -0.1f, -0.13f, -0.21f, -0.13f, -0.33f)
                    curveToRelative(0.0f, -0.28f, 0.22f, -0.5f, 0.5f, -0.5f)
                    horizontalLineTo(16.0f)
                    curveToRelative(3.31f, 0.0f, 6.0f, -2.69f, 6.0f, -6.0f)
                    curveTo(22.0f, 6.04f, 17.51f, 2.0f, 12.0f, 2.0f)
                    close()
                    moveTo(17.5f, 13.0f)
                    curveToRelative(-0.83f, 0.0f, -1.5f, -0.67f, -1.5f, -1.5f)
                    curveToRelative(0.0f, -0.83f, 0.67f, -1.5f, 1.5f, -1.5f)
                    reflectiveCurveToRelative(1.5f, 0.67f, 1.5f, 1.5f)
                    curveTo(19.0f, 12.33f, 18.33f, 13.0f, 17.5f, 13.0f)
                    close()
                    moveTo(14.5f, 9.0f)
                    curveTo(13.67f, 9.0f, 13.0f, 8.33f, 13.0f, 7.5f)
                    curveTo(13.0f, 6.67f, 13.67f, 6.0f, 14.5f, 6.0f)
                    reflectiveCurveTo(16.0f, 6.67f, 16.0f, 7.5f)
                    curveTo(16.0f, 8.33f, 15.33f, 9.0f, 14.5f, 9.0f)
                    close()
                    moveTo(5.0f, 11.5f)
                    curveTo(5.0f, 10.67f, 5.67f, 10.0f, 6.5f, 10.0f)
                    reflectiveCurveTo(8.0f, 10.67f, 8.0f, 11.5f)
                    curveTo(8.0f, 12.33f, 7.33f, 13.0f, 6.5f, 13.0f)
                    reflectiveCurveTo(5.0f, 12.33f, 5.0f, 11.5f)
                    close()
                    moveTo(11.0f, 7.5f)
                    curveTo(11.0f, 8.33f, 10.33f, 9.0f, 9.5f, 9.0f)
                    reflectiveCurveTo(8.0f, 8.33f, 8.0f, 7.5f)
                    curveTo(8.0f, 6.67f, 8.67f, 6.0f, 9.5f, 6.0f)
                    reflectiveCurveTo(11.0f, 6.67f, 11.0f, 7.5f)
                    close()
                }
            }.also { _palette = it }

        private var _personSearch: ImageVector? = null
        val PersonSearch: ImageVector
            get() = _personSearch ?: icon("PersonSearch") {
                fillPath() {
                    moveTo(10.0f, 8.0f)
                    moveToRelative(-4.0f, 0.0f)
                    arcToRelative(4.0f, 4.0f, 0.0f, true, true, 8.0f, 0.0f)
                    arcToRelative(4.0f, 4.0f, 0.0f, true, true, -8.0f, 0.0f)
                }
                fillPath() {
                    moveTo(10.35f, 14.01f)
                    curveTo(7.62f, 13.91f, 2.0f, 15.27f, 2.0f, 18.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(9.54f)
                    curveTo(9.07f, 17.24f, 10.31f, 14.11f, 10.35f, 14.01f)
                    close()
                }
                fillPath() {
                    moveTo(19.43f, 18.02f)
                    curveTo(19.79f, 17.43f, 20.0f, 16.74f, 20.0f, 16.0f)
                    curveToRelative(0.0f, -2.21f, -1.79f, -4.0f, -4.0f, -4.0f)
                    reflectiveCurveToRelative(-4.0f, 1.79f, -4.0f, 4.0f)
                    curveToRelative(0.0f, 2.21f, 1.79f, 4.0f, 4.0f, 4.0f)
                    curveToRelative(0.74f, 0.0f, 1.43f, -0.22f, 2.02f, -0.57f)
                    lineTo(20.59f, 22.0f)
                    lineTo(22.0f, 20.59f)
                    lineTo(19.43f, 18.02f)
                    close()
                    moveTo(16.0f, 18.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, -0.9f, -2.0f, -2.0f)
                    curveToRelative(0.0f, -1.1f, 0.9f, -2.0f, 2.0f, -2.0f)
                    reflectiveCurveToRelative(2.0f, 0.9f, 2.0f, 2.0f)
                    curveTo(18.0f, 17.1f, 17.1f, 18.0f, 16.0f, 18.0f)
                    close()
                }
            }.also { _personSearch = it }

        private var _pictureInPictureAlt: ImageVector? = null
        val PictureInPictureAlt: ImageVector
            get() = _pictureInPictureAlt ?: icon("PictureInPictureAlt") {
                fillPath() {
                    moveTo(19.0f, 11.0f)
                    horizontalLineToRelative(-8.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineToRelative(8.0f)
                    verticalLineToRelative(-6.0f)
                    close()
                    moveTo(23.0f, 19.0f)
                    lineTo(23.0f, 4.98f)
                    curveTo(23.0f, 3.88f, 22.1f, 3.0f, 21.0f, 3.0f)
                    lineTo(3.0f, 3.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.88f, -2.0f, 1.98f)
                    lineTo(1.0f, 19.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(18.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    close()
                    moveTo(21.0f, 19.02f)
                    lineTo(3.0f, 19.02f)
                    lineTo(3.0f, 4.97f)
                    horizontalLineToRelative(18.0f)
                    verticalLineToRelative(14.05f)
                    close()
                }
            }.also { _pictureInPictureAlt = it }

        private var _public: ImageVector? = null
        val Public: ImageVector
            get() = _public ?: icon("Public") {
                fillPath() {
                    moveTo(12.0f, 2.0f)
                    curveTo(6.48f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
                    reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
                    reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
                    reflectiveCurveTo(17.52f, 2.0f, 12.0f, 2.0f)
                    close()
                    moveTo(11.0f, 19.93f)
                    curveToRelative(-3.95f, -0.49f, -7.0f, -3.85f, -7.0f, -7.93f)
                    curveToRelative(0.0f, -0.62f, 0.08f, -1.21f, 0.21f, -1.79f)
                    lineTo(9.0f, 15.0f)
                    verticalLineToRelative(1.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    verticalLineToRelative(1.93f)
                    close()
                    moveTo(17.9f, 17.39f)
                    curveToRelative(-0.26f, -0.81f, -1.0f, -1.39f, -1.9f, -1.39f)
                    horizontalLineToRelative(-1.0f)
                    verticalLineToRelative(-3.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    lineTo(8.0f, 12.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    lineTo(11.0f, 7.0f)
                    horizontalLineToRelative(2.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineToRelative(-0.41f)
                    curveToRelative(2.93f, 1.19f, 5.0f, 4.06f, 5.0f, 7.41f)
                    curveToRelative(0.0f, 2.08f, -0.8f, 3.97f, -2.1f, 5.39f)
                    close()
                }
            }.also { _public = it }

        private var _radar: ImageVector? = null
        val Radar: ImageVector
            get() = _radar ?: icon("Radar") {
                fillPath() {
                    moveTo(19.74f, 18.33f)
                    curveTo(21.15f, 16.6f, 22.0f, 14.4f, 22.0f, 12.0f)
                    curveToRelative(0.0f, -5.52f, -4.48f, -10.0f, -10.0f, -10.0f)
                    reflectiveCurveTo(2.0f, 6.48f, 2.0f, 12.0f)
                    reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
                    curveToRelative(2.4f, 0.0f, 4.6f, -0.85f, 6.33f, -2.26f)
                    curveToRelative(0.27f, -0.22f, 0.53f, -0.46f, 0.78f, -0.71f)
                    curveToRelative(0.03f, -0.03f, 0.05f, -0.06f, 0.07f, -0.08f)
                    curveTo(19.38f, 18.75f, 19.57f, 18.54f, 19.74f, 18.33f)
                    close()
                    moveTo(12.0f, 20.0f)
                    curveToRelative(-4.41f, 0.0f, -8.0f, -3.59f, -8.0f, -8.0f)
                    reflectiveCurveToRelative(3.59f, -8.0f, 8.0f, -8.0f)
                    reflectiveCurveToRelative(8.0f, 3.59f, 8.0f, 8.0f)
                    curveToRelative(0.0f, 1.85f, -0.63f, 3.54f, -1.69f, 4.9f)
                    lineToRelative(-1.43f, -1.43f)
                    curveToRelative(0.69f, -0.98f, 1.1f, -2.17f, 1.1f, -3.46f)
                    curveToRelative(0.0f, -3.31f, -2.69f, -6.0f, -6.0f, -6.0f)
                    reflectiveCurveToRelative(-6.0f, 2.69f, -6.0f, 6.0f)
                    reflectiveCurveToRelative(2.69f, 6.0f, 6.0f, 6.0f)
                    curveToRelative(1.3f, 0.0f, 2.51f, -0.42f, 3.49f, -1.13f)
                    lineToRelative(1.42f, 1.42f)
                    curveTo(15.54f, 19.37f, 13.85f, 20.0f, 12.0f, 20.0f)
                    close()
                    moveTo(13.92f, 12.51f)
                    curveToRelative(0.17f, -0.66f, 0.02f, -1.38f, -0.49f, -1.9f)
                    lineToRelative(-0.02f, -0.02f)
                    curveToRelative(-0.77f, -0.77f, -2.0f, -0.78f, -2.78f, -0.04f)
                    curveToRelative(-0.01f, 0.01f, -0.03f, 0.02f, -0.05f, 0.04f)
                    curveToRelative(-0.78f, 0.78f, -0.78f, 2.05f, 0.0f, 2.83f)
                    lineToRelative(0.02f, 0.02f)
                    curveToRelative(0.52f, 0.51f, 1.25f, 0.67f, 1.91f, 0.49f)
                    lineToRelative(1.51f, 1.51f)
                    curveToRelative(-0.6f, 0.36f, -1.29f, 0.58f, -2.04f, 0.58f)
                    curveToRelative(-2.21f, 0.0f, -4.0f, -1.79f, -4.0f, -4.0f)
                    reflectiveCurveToRelative(1.79f, -4.0f, 4.0f, -4.0f)
                    reflectiveCurveToRelative(4.0f, 1.79f, 4.0f, 4.0f)
                    curveToRelative(0.0f, 0.73f, -0.21f, 1.41f, -0.56f, 2.0f)
                    lineTo(13.92f, 12.51f)
                    close()
                }
            }.also { _radar = it }

        private var _restartAlt: ImageVector? = null
        val RestartAlt: ImageVector
            get() = _restartAlt ?: icon("RestartAlt") {
                fillPath() {
                    moveTo(12.0f, 5.0f)
                    verticalLineTo(2.0f)
                    lineTo(8.0f, 6.0f)
                    lineToRelative(4.0f, 4.0f)
                    verticalLineTo(7.0f)
                    curveToRelative(3.31f, 0.0f, 6.0f, 2.69f, 6.0f, 6.0f)
                    curveToRelative(0.0f, 2.97f, -2.17f, 5.43f, -5.0f, 5.91f)
                    verticalLineToRelative(2.02f)
                    curveToRelative(3.95f, -0.49f, 7.0f, -3.85f, 7.0f, -7.93f)
                    curveTo(20.0f, 8.58f, 16.42f, 5.0f, 12.0f, 5.0f)
                    close()
                }
                fillPath() {
                    moveTo(6.0f, 13.0f)
                    curveToRelative(0.0f, -1.65f, 0.67f, -3.15f, 1.76f, -4.24f)
                    lineTo(6.34f, 7.34f)
                    curveTo(4.9f, 8.79f, 4.0f, 10.79f, 4.0f, 13.0f)
                    curveToRelative(0.0f, 4.08f, 3.05f, 7.44f, 7.0f, 7.93f)
                    verticalLineToRelative(-2.02f)
                    curveTo(8.17f, 18.43f, 6.0f, 15.97f, 6.0f, 13.0f)
                    close()
                }
            }.also { _restartAlt = it }

        private var _restore: ImageVector? = null
        val Restore: ImageVector
            get() = _restore ?: icon("Restore") {
                fillPath() {
                    moveTo(13.0f, 3.0f)
                    curveToRelative(-4.97f, 0.0f, -9.0f, 4.03f, -9.0f, 9.0f)
                    lineTo(1.0f, 12.0f)
                    lineToRelative(3.89f, 3.89f)
                    lineToRelative(0.07f, 0.14f)
                    lineTo(9.0f, 12.0f)
                    lineTo(6.0f, 12.0f)
                    curveToRelative(0.0f, -3.87f, 3.13f, -7.0f, 7.0f, -7.0f)
                    reflectiveCurveToRelative(7.0f, 3.13f, 7.0f, 7.0f)
                    reflectiveCurveToRelative(-3.13f, 7.0f, -7.0f, 7.0f)
                    curveToRelative(-1.93f, 0.0f, -3.68f, -0.79f, -4.94f, -2.06f)
                    lineToRelative(-1.42f, 1.42f)
                    curveTo(8.27f, 19.99f, 10.51f, 21.0f, 13.0f, 21.0f)
                    curveToRelative(4.97f, 0.0f, 9.0f, -4.03f, 9.0f, -9.0f)
                    reflectiveCurveToRelative(-4.03f, -9.0f, -9.0f, -9.0f)
                    close()
                    moveTo(12.0f, 8.0f)
                    verticalLineToRelative(5.0f)
                    lineToRelative(4.28f, 2.54f)
                    lineToRelative(0.72f, -1.21f)
                    lineToRelative(-3.5f, -2.08f)
                    lineTo(13.5f, 8.0f)
                    lineTo(12.0f, 8.0f)
                    close()
                }
            }.also { _restore = it }

        private var _schedule: ImageVector? = null
        val Schedule: ImageVector
            get() = _schedule ?: icon("Schedule") {
                fillPath() {
                    moveTo(11.99f, 2.0f)
                    curveTo(6.47f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
                    reflectiveCurveToRelative(4.47f, 10.0f, 9.99f, 10.0f)
                    curveTo(17.52f, 22.0f, 22.0f, 17.52f, 22.0f, 12.0f)
                    reflectiveCurveTo(17.52f, 2.0f, 11.99f, 2.0f)
                    close()
                    moveTo(12.0f, 20.0f)
                    curveToRelative(-4.42f, 0.0f, -8.0f, -3.58f, -8.0f, -8.0f)
                    reflectiveCurveToRelative(3.58f, -8.0f, 8.0f, -8.0f)
                    reflectiveCurveToRelative(8.0f, 3.58f, 8.0f, 8.0f)
                    reflectiveCurveToRelative(-3.58f, 8.0f, -8.0f, 8.0f)
                    close()
                }
                fillPath() {
                    moveTo(12.5f, 7.0f)
                    horizontalLineTo(11.0f)
                    verticalLineToRelative(6.0f)
                    lineToRelative(5.25f, 3.15f)
                    lineToRelative(0.75f, -1.23f)
                    lineToRelative(-4.5f, -2.67f)
                    close()
                }
            }.also { _schedule = it }

        private var _shoppingBag: ImageVector? = null
        val ShoppingBag: ImageVector
            get() = _shoppingBag ?: icon("ShoppingBag") {
                fillPath() {
                    moveTo(18.0f, 6.0f)
                    horizontalLineToRelative(-2.0f)
                    curveToRelative(0.0f, -2.21f, -1.79f, -4.0f, -4.0f, -4.0f)
                    reflectiveCurveTo(8.0f, 3.79f, 8.0f, 6.0f)
                    horizontalLineTo(6.0f)
                    curveTo(4.9f, 6.0f, 4.0f, 6.9f, 4.0f, 8.0f)
                    verticalLineToRelative(12.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(12.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineTo(8.0f)
                    curveTo(20.0f, 6.9f, 19.1f, 6.0f, 18.0f, 6.0f)
                    close()
                    moveTo(10.0f, 10.0f)
                    curveToRelative(0.0f, 0.55f, -0.45f, 1.0f, -1.0f, 1.0f)
                    reflectiveCurveToRelative(-1.0f, -0.45f, -1.0f, -1.0f)
                    verticalLineTo(8.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineTo(10.0f)
                    close()
                    moveTo(12.0f, 4.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, 0.9f, 2.0f, 2.0f)
                    horizontalLineToRelative(-4.0f)
                    curveTo(10.0f, 4.9f, 10.9f, 4.0f, 12.0f, 4.0f)
                    close()
                    moveTo(16.0f, 10.0f)
                    curveToRelative(0.0f, 0.55f, -0.45f, 1.0f, -1.0f, 1.0f)
                    reflectiveCurveToRelative(-1.0f, -0.45f, -1.0f, -1.0f)
                    verticalLineTo(8.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineTo(10.0f)
                    close()
                }
            }.also { _shoppingBag = it }

        private var _simCard: ImageVector? = null
        val SimCard: ImageVector
            get() = _simCard ?: icon("SimCard") {
                fillPath() {
                    moveTo(19.99f, 4.0f)
                    curveToRelative(0.0f, -1.1f, -0.89f, -2.0f, -1.99f, -2.0f)
                    horizontalLineToRelative(-8.0f)
                    lineTo(4.0f, 8.0f)
                    verticalLineToRelative(12.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(12.01f)
                    curveToRelative(1.1f, 0.0f, 1.99f, -0.9f, 1.99f, -2.0f)
                    lineToRelative(-0.01f, -16.0f)
                    close()
                    moveTo(9.0f, 19.0f)
                    lineTo(7.0f, 19.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(17.0f, 19.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(9.0f, 15.0f)
                    lineTo(7.0f, 15.0f)
                    verticalLineToRelative(-4.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(4.0f)
                    close()
                    moveTo(13.0f, 19.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-4.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(4.0f)
                    close()
                    moveTo(13.0f, 13.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(2.0f)
                    close()
                    moveTo(17.0f, 15.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-4.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(4.0f)
                    close()
                }
            }.also { _simCard = it }

        private var _speed: ImageVector? = null
        val Speed: ImageVector
            get() = _speed ?: icon("Speed") {
                fillPath() {
                    moveTo(20.38f, 8.57f)
                    lineToRelative(-1.23f, 1.85f)
                    arcToRelative(8.0f, 8.0f, 0.0f, false, true, -0.22f, 7.58f)
                    lineTo(5.07f, 18.0f)
                    arcTo(8.0f, 8.0f, 0.0f, false, true, 15.58f, 6.85f)
                    lineToRelative(1.85f, -1.23f)
                    arcTo(10.0f, 10.0f, 0.0f, false, false, 3.35f, 19.0f)
                    arcToRelative(2.0f, 2.0f, 0.0f, false, false, 1.72f, 1.0f)
                    horizontalLineToRelative(13.85f)
                    arcToRelative(2.0f, 2.0f, 0.0f, false, false, 1.74f, -1.0f)
                    arcToRelative(10.0f, 10.0f, 0.0f, false, false, -0.27f, -10.44f)
                    close()
                    moveTo(10.59f, 15.41f)
                    arcToRelative(2.0f, 2.0f, 0.0f, false, false, 2.83f, 0.0f)
                    lineToRelative(5.66f, -8.49f)
                    lineToRelative(-8.49f, 5.66f)
                    arcToRelative(2.0f, 2.0f, 0.0f, false, false, 0.0f, 2.83f)
                    close()
                }
            }.also { _speed = it }

        private var _starBorder: ImageVector? = null
        val StarBorder: ImageVector
            get() = _starBorder ?: icon("StarBorder") {
                fillPath() {
                    moveTo(22.0f, 9.24f)
                    lineToRelative(-7.19f, -0.62f)
                    lineTo(12.0f, 2.0f)
                    lineTo(9.19f, 8.63f)
                    lineTo(2.0f, 9.24f)
                    lineToRelative(5.46f, 4.73f)
                    lineTo(5.82f, 21.0f)
                    lineTo(12.0f, 17.27f)
                    lineTo(18.18f, 21.0f)
                    lineToRelative(-1.63f, -7.03f)
                    lineTo(22.0f, 9.24f)
                    close()
                    moveTo(12.0f, 15.4f)
                    lineToRelative(-3.76f, 2.27f)
                    lineToRelative(1.0f, -4.28f)
                    lineToRelative(-3.32f, -2.88f)
                    lineToRelative(4.38f, -0.38f)
                    lineTo(12.0f, 6.1f)
                    lineToRelative(1.71f, 4.04f)
                    lineToRelative(4.38f, 0.38f)
                    lineToRelative(-3.32f, 2.88f)
                    lineToRelative(1.0f, 4.28f)
                    lineTo(12.0f, 15.4f)
                    close()
                }
            }.also { _starBorder = it }

        private var _stop: ImageVector? = null
        val Stop: ImageVector
            get() = _stop ?: icon("Stop") {
                fillPath() {
                    moveTo(6.0f, 6.0f)
                    horizontalLineToRelative(12.0f)
                    verticalLineToRelative(12.0f)
                    horizontalLineTo(6.0f)
                    close()
                }
            }.also { _stop = it }

        private var _timer: ImageVector? = null
        val Timer: ImageVector
            get() = _timer ?: icon("Timer") {
                fillPath() {
                    moveTo(9.0f, 1.0f)
                    horizontalLineToRelative(6.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(-6.0f)
                    close()
                }
                fillPath() {
                    moveTo(19.03f, 7.39f)
                    lineToRelative(1.42f, -1.42f)
                    curveToRelative(-0.43f, -0.51f, -0.9f, -0.99f, -1.41f, -1.41f)
                    lineToRelative(-1.42f, 1.42f)
                    curveTo(16.07f, 4.74f, 14.12f, 4.0f, 12.0f, 4.0f)
                    curveToRelative(-4.97f, 0.0f, -9.0f, 4.03f, -9.0f, 9.0f)
                    curveToRelative(0.0f, 4.97f, 4.02f, 9.0f, 9.0f, 9.0f)
                    reflectiveCurveToRelative(9.0f, -4.03f, 9.0f, -9.0f)
                    curveTo(21.0f, 10.88f, 20.26f, 8.93f, 19.03f, 7.39f)
                    close()
                    moveTo(13.0f, 14.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineTo(8.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineTo(14.0f)
                    close()
                }
            }.also { _timer = it }

        private var _touchApp: ImageVector? = null
        val TouchApp: ImageVector
            get() = _touchApp ?: icon("TouchApp") {
                fillPath() {
                    moveTo(9.0f, 11.24f)
                    verticalLineTo(7.5f)
                    curveTo(9.0f, 6.12f, 10.12f, 5.0f, 11.5f, 5.0f)
                    reflectiveCurveTo(14.0f, 6.12f, 14.0f, 7.5f)
                    verticalLineToRelative(3.74f)
                    curveToRelative(1.21f, -0.81f, 2.0f, -2.18f, 2.0f, -3.74f)
                    curveTo(16.0f, 5.01f, 13.99f, 3.0f, 11.5f, 3.0f)
                    reflectiveCurveTo(7.0f, 5.01f, 7.0f, 7.5f)
                    curveTo(7.0f, 9.06f, 7.79f, 10.43f, 9.0f, 11.24f)
                    close()
                    moveTo(18.84f, 15.87f)
                    lineToRelative(-4.54f, -2.26f)
                    curveToRelative(-0.17f, -0.07f, -0.35f, -0.11f, -0.54f, -0.11f)
                    horizontalLineTo(13.0f)
                    verticalLineToRelative(-6.0f)
                    curveTo(13.0f, 6.67f, 12.33f, 6.0f, 11.5f, 6.0f)
                    reflectiveCurveTo(10.0f, 6.67f, 10.0f, 7.5f)
                    verticalLineToRelative(10.74f)
                    curveToRelative(-3.6f, -0.76f, -3.54f, -0.75f, -3.67f, -0.75f)
                    curveToRelative(-0.31f, 0.0f, -0.59f, 0.13f, -0.79f, 0.33f)
                    lineToRelative(-0.79f, 0.8f)
                    lineToRelative(4.94f, 4.94f)
                    curveTo(9.96f, 23.83f, 10.34f, 24.0f, 10.75f, 24.0f)
                    horizontalLineToRelative(6.79f)
                    curveToRelative(0.75f, 0.0f, 1.33f, -0.55f, 1.44f, -1.28f)
                    lineToRelative(0.75f, -5.27f)
                    curveToRelative(0.01f, -0.07f, 0.02f, -0.14f, 0.02f, -0.2f)
                    curveTo(19.75f, 16.63f, 19.37f, 16.09f, 18.84f, 15.87f)
                    close()
                }
            }.also { _touchApp = it }

        private var _travelExplore: ImageVector? = null
        val TravelExplore: ImageVector
            get() = _travelExplore ?: icon("TravelExplore") {
                fillPath() {
                    moveTo(19.3f, 16.9f)
                    curveToRelative(0.4f, -0.7f, 0.7f, -1.5f, 0.7f, -2.4f)
                    curveToRelative(0.0f, -2.5f, -2.0f, -4.5f, -4.5f, -4.5f)
                    reflectiveCurveTo(11.0f, 12.0f, 11.0f, 14.5f)
                    reflectiveCurveToRelative(2.0f, 4.5f, 4.5f, 4.5f)
                    curveToRelative(0.9f, 0.0f, 1.7f, -0.3f, 2.4f, -0.7f)
                    lineToRelative(3.2f, 3.2f)
                    lineToRelative(1.4f, -1.4f)
                    lineTo(19.3f, 16.9f)
                    close()
                    moveTo(15.5f, 17.0f)
                    curveToRelative(-1.4f, 0.0f, -2.5f, -1.1f, -2.5f, -2.5f)
                    reflectiveCurveToRelative(1.1f, -2.5f, 2.5f, -2.5f)
                    reflectiveCurveToRelative(2.5f, 1.1f, 2.5f, 2.5f)
                    reflectiveCurveTo(16.9f, 17.0f, 15.5f, 17.0f)
                    close()
                    moveTo(12.0f, 20.0f)
                    verticalLineToRelative(2.0f)
                    curveTo(6.48f, 22.0f, 2.0f, 17.52f, 2.0f, 12.0f)
                    curveTo(2.0f, 6.48f, 6.48f, 2.0f, 12.0f, 2.0f)
                    curveToRelative(4.84f, 0.0f, 8.87f, 3.44f, 9.8f, 8.0f)
                    horizontalLineToRelative(-2.07f)
                    curveToRelative(-0.64f, -2.46f, -2.4f, -4.47f, -4.73f, -5.41f)
                    verticalLineTo(5.0f)
                    curveToRelative(0.0f, 1.1f, -0.9f, 2.0f, -2.0f, 2.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(2.0f)
                    curveToRelative(0.0f, 0.55f, -0.45f, 1.0f, -1.0f, 1.0f)
                    horizontalLineTo(8.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(3.0f)
                    horizontalLineTo(9.0f)
                    lineToRelative(-4.79f, -4.79f)
                    curveTo(4.08f, 10.79f, 4.0f, 11.38f, 4.0f, 12.0f)
                    curveTo(4.0f, 16.41f, 7.59f, 20.0f, 12.0f, 20.0f)
                    close()
                }
            }.also { _travelExplore = it }

        private var _tune: ImageVector? = null
        val Tune: ImageVector
            get() = _tune ?: icon("Tune") {
                fillPath() {
                    moveTo(3.0f, 17.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(6.0f)
                    verticalLineToRelative(-2.0f)
                    lineTo(3.0f, 17.0f)
                    close()
                    moveTo(3.0f, 5.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(10.0f)
                    lineTo(13.0f, 5.0f)
                    lineTo(3.0f, 5.0f)
                    close()
                    moveTo(13.0f, 21.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(8.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(-8.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineToRelative(2.0f)
                    close()
                    moveTo(7.0f, 9.0f)
                    verticalLineToRelative(2.0f)
                    lineTo(3.0f, 11.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(2.0f)
                    lineTo(9.0f, 9.0f)
                    lineTo(7.0f, 9.0f)
                    close()
                    moveTo(21.0f, 13.0f)
                    verticalLineToRelative(-2.0f)
                    lineTo(11.0f, 11.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(10.0f)
                    close()
                    moveTo(15.0f, 9.0f)
                    horizontalLineToRelative(2.0f)
                    lineTo(17.0f, 7.0f)
                    horizontalLineToRelative(4.0f)
                    lineTo(21.0f, 5.0f)
                    horizontalLineToRelative(-4.0f)
                    lineTo(17.0f, 3.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(6.0f)
                    close()
                }
            }.also { _tune = it }

        private var _verifiedUser: ImageVector? = null
        val VerifiedUser: ImageVector
            get() = _verifiedUser ?: icon("VerifiedUser") {
                fillPath() {
                    moveTo(12.0f, 1.0f)
                    lineTo(3.0f, 5.0f)
                    verticalLineToRelative(6.0f)
                    curveToRelative(0.0f, 5.55f, 3.84f, 10.74f, 9.0f, 12.0f)
                    curveToRelative(5.16f, -1.26f, 9.0f, -6.45f, 9.0f, -12.0f)
                    lineTo(21.0f, 5.0f)
                    lineToRelative(-9.0f, -4.0f)
                    close()
                    moveTo(10.0f, 17.0f)
                    lineToRelative(-4.0f, -4.0f)
                    lineToRelative(1.41f, -1.41f)
                    lineTo(10.0f, 14.17f)
                    lineToRelative(6.59f, -6.59f)
                    lineTo(18.0f, 9.0f)
                    lineToRelative(-8.0f, 8.0f)
                    close()
                }
            }.also { _verifiedUser = it }

        private var _warningAmber: ImageVector? = null
        val WarningAmber: ImageVector
            get() = _warningAmber ?: icon("WarningAmber") {
                fillPath() {
                    moveTo(12.0f, 5.99f)
                    lineTo(19.53f, 19.0f)
                    horizontalLineTo(4.47f)
                    lineTo(12.0f, 5.99f)
                    moveTo(12.0f, 2.0f)
                    lineTo(1.0f, 21.0f)
                    horizontalLineToRelative(22.0f)
                    lineTo(12.0f, 2.0f)
                    lineTo(12.0f, 2.0f)
                    close()
                }
                fillPath() {
                    moveTo(13.0f, 16.0f)
                    lineToRelative(-2.0f, 0.0f)
                    lineToRelative(0.0f, 2.0f)
                    lineToRelative(2.0f, 0.0f)
                    close()
                }
                fillPath() {
                    moveTo(13.0f, 10.0f)
                    lineToRelative(-2.0f, 0.0f)
                    lineToRelative(0.0f, 5.0f)
                    lineToRelative(2.0f, 0.0f)
                    close()
                }
            }.also { _warningAmber = it }

        private var _widgets: ImageVector? = null
        val Widgets: ImageVector
            get() = _widgets ?: icon("Widgets") {
                fillPath() {
                    moveTo(13.0f, 13.0f)
                    verticalLineToRelative(8.0f)
                    horizontalLineToRelative(8.0f)
                    verticalLineToRelative(-8.0f)
                    horizontalLineToRelative(-8.0f)
                    close()
                    moveTo(3.0f, 21.0f)
                    horizontalLineToRelative(8.0f)
                    verticalLineToRelative(-8.0f)
                    lineTo(3.0f, 13.0f)
                    verticalLineToRelative(8.0f)
                    close()
                    moveTo(3.0f, 3.0f)
                    verticalLineToRelative(8.0f)
                    horizontalLineToRelative(8.0f)
                    lineTo(11.0f, 3.0f)
                    lineTo(3.0f, 3.0f)
                    close()
                    moveTo(16.66f, 1.69f)
                    lineTo(11.0f, 7.34f)
                    lineTo(16.66f, 13.0f)
                    lineToRelative(5.66f, -5.66f)
                    lineToRelative(-5.66f, -5.65f)
                    close()
                }
            }.also { _widgets = it }

        private var _wifiOff: ImageVector? = null
        val WifiOff: ImageVector
            get() = _wifiOff ?: icon("WifiOff") {
                fillPath() {
                    moveTo(22.99f, 9.0f)
                    curveTo(19.15f, 5.16f, 13.8f, 3.76f, 8.84f, 4.78f)
                    lineToRelative(2.52f, 2.52f)
                    curveToRelative(3.47f, -0.17f, 6.99f, 1.05f, 9.63f, 3.7f)
                    lineToRelative(2.0f, -2.0f)
                    close()
                    moveTo(18.99f, 13.0f)
                    curveToRelative(-1.29f, -1.29f, -2.84f, -2.13f, -4.49f, -2.56f)
                    lineToRelative(3.53f, 3.53f)
                    lineToRelative(0.96f, -0.97f)
                    close()
                    moveTo(2.0f, 3.05f)
                    lineTo(5.07f, 6.1f)
                    curveTo(3.6f, 6.82f, 2.22f, 7.78f, 1.0f, 9.0f)
                    lineToRelative(1.99f, 2.0f)
                    curveToRelative(1.24f, -1.24f, 2.67f, -2.16f, 4.2f, -2.77f)
                    lineToRelative(2.24f, 2.24f)
                    curveTo(7.81f, 10.89f, 6.27f, 11.73f, 5.0f, 13.0f)
                    verticalLineToRelative(0.01f)
                    lineTo(6.99f, 15.0f)
                    curveToRelative(1.36f, -1.36f, 3.14f, -2.04f, 4.92f, -2.06f)
                    lineTo(18.98f, 20.0f)
                    lineToRelative(1.27f, -1.26f)
                    lineTo(3.29f, 1.79f)
                    lineTo(2.0f, 3.05f)
                    close()
                    moveTo(9.0f, 17.0f)
                    lineToRelative(3.0f, 3.0f)
                    lineToRelative(3.0f, -3.0f)
                    curveToRelative(-1.65f, -1.66f, -4.34f, -1.66f, -6.0f, 0.0f)
                    close()
                }
            }.also { _wifiOff = it }

        private var _zoomIn: ImageVector? = null
        val ZoomIn: ImageVector
            get() = _zoomIn ?: icon("ZoomIn") {
                fillPath() {
                    moveTo(15.5f, 14.0f)
                    horizontalLineToRelative(-0.79f)
                    lineToRelative(-0.28f, -0.27f)
                    curveTo(15.41f, 12.59f, 16.0f, 11.11f, 16.0f, 9.5f)
                    curveTo(16.0f, 5.91f, 13.09f, 3.0f, 9.5f, 3.0f)
                    reflectiveCurveTo(3.0f, 5.91f, 3.0f, 9.5f)
                    reflectiveCurveTo(5.91f, 16.0f, 9.5f, 16.0f)
                    curveToRelative(1.61f, 0.0f, 3.09f, -0.59f, 4.23f, -1.57f)
                    lineToRelative(0.27f, 0.28f)
                    verticalLineToRelative(0.79f)
                    lineToRelative(5.0f, 4.99f)
                    lineTo(20.49f, 19.0f)
                    lineToRelative(-4.99f, -5.0f)
                    close()
                    moveTo(9.5f, 14.0f)
                    curveTo(7.01f, 14.0f, 5.0f, 11.99f, 5.0f, 9.5f)
                    reflectiveCurveTo(7.01f, 5.0f, 9.5f, 5.0f)
                    reflectiveCurveTo(14.0f, 7.01f, 14.0f, 9.5f)
                    reflectiveCurveTo(11.99f, 14.0f, 9.5f, 14.0f)
                    close()
                }
                fillPath() {
                    moveTo(12.0f, 10.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineTo(9.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineTo(7.0f)
                    verticalLineTo(9.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineTo(7.0f)
                    horizontalLineToRelative(1.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(1.0f)
                    close()
                }
            }.also { _zoomIn = it }

        private var _zoomOut: ImageVector? = null
        val ZoomOut: ImageVector
            get() = _zoomOut ?: icon("ZoomOut") {
                fillPath() {
                    moveTo(15.5f, 14.0f)
                    horizontalLineToRelative(-0.79f)
                    lineToRelative(-0.28f, -0.27f)
                    curveTo(15.41f, 12.59f, 16.0f, 11.11f, 16.0f, 9.5f)
                    curveTo(16.0f, 5.91f, 13.09f, 3.0f, 9.5f, 3.0f)
                    reflectiveCurveTo(3.0f, 5.91f, 3.0f, 9.5f)
                    reflectiveCurveTo(5.91f, 16.0f, 9.5f, 16.0f)
                    curveToRelative(1.61f, 0.0f, 3.09f, -0.59f, 4.23f, -1.57f)
                    lineToRelative(0.27f, 0.28f)
                    verticalLineToRelative(0.79f)
                    lineToRelative(5.0f, 4.99f)
                    lineTo(20.49f, 19.0f)
                    lineToRelative(-4.99f, -5.0f)
                    close()
                    moveTo(9.5f, 14.0f)
                    curveTo(7.01f, 14.0f, 5.0f, 11.99f, 5.0f, 9.5f)
                    reflectiveCurveTo(7.01f, 5.0f, 9.5f, 5.0f)
                    reflectiveCurveTo(14.0f, 7.01f, 14.0f, 9.5f)
                    reflectiveCurveTo(11.99f, 14.0f, 9.5f, 14.0f)
                    close()
                    moveTo(7.0f, 9.0f)
                    horizontalLineToRelative(5.0f)
                    verticalLineToRelative(1.0f)
                    lineTo(7.0f, 10.0f)
                    close()
                }
            }.also { _zoomOut = it }

    }

    object Outlined {
        private var _autoAwesome: ImageVector? = null
        val AutoAwesome: ImageVector
            get() = _autoAwesome ?: icon("AutoAwesomeOutlined") {
                fillPath(evenOdd = true) {
                    moveTo(19.0f, 9.0f)
                    lineToRelative(1.25f, -2.75f)
                    lineTo(23.0f, 5.0f)
                    lineToRelative(-2.75f, -1.25f)
                    lineTo(19.0f, 1.0f)
                    lineToRelative(-1.25f, 2.75f)
                    lineTo(15.0f, 5.0f)
                    lineToRelative(2.75f, 1.25f)
                    lineTo(19.0f, 9.0f)
                    close()
                    moveTo(19.0f, 15.0f)
                    lineToRelative(-1.25f, 2.75f)
                    lineTo(15.0f, 19.0f)
                    lineToRelative(2.75f, 1.25f)
                    lineTo(19.0f, 23.0f)
                    lineToRelative(1.25f, -2.75f)
                    lineTo(23.0f, 19.0f)
                    lineToRelative(-2.75f, -1.25f)
                    lineTo(19.0f, 15.0f)
                    close()
                    moveTo(11.5f, 9.5f)
                    lineTo(9.0f, 4.0f)
                    lineTo(6.5f, 9.5f)
                    lineTo(1.0f, 12.0f)
                    lineToRelative(5.5f, 2.5f)
                    lineTo(9.0f, 20.0f)
                    lineToRelative(2.5f, -5.5f)
                    lineTo(17.0f, 12.0f)
                    lineTo(11.5f, 9.5f)
                    close()
                    moveTo(9.99f, 12.99f)
                    lineTo(9.0f, 15.17f)
                    lineToRelative(-0.99f, -2.18f)
                    lineTo(5.83f, 12.0f)
                    lineToRelative(2.18f, -0.99f)
                    lineTo(9.0f, 8.83f)
                    lineToRelative(0.99f, 2.18f)
                    lineTo(12.17f, 12.0f)
                    lineTo(9.99f, 12.99f)
                    close()
                }
            }.also { _autoAwesome = it }

        private var _history: ImageVector? = null
        val History: ImageVector
            get() = _history ?: icon("History") {
                fillPath() {
                    moveTo(13.0f, 3.0f)
                    curveToRelative(-4.97f, 0.0f, -9.0f, 4.03f, -9.0f, 9.0f)
                    lineTo(1.0f, 12.0f)
                    lineToRelative(3.89f, 3.89f)
                    lineToRelative(0.07f, 0.14f)
                    lineTo(9.0f, 12.0f)
                    lineTo(6.0f, 12.0f)
                    curveToRelative(0.0f, -3.87f, 3.13f, -7.0f, 7.0f, -7.0f)
                    reflectiveCurveToRelative(7.0f, 3.13f, 7.0f, 7.0f)
                    reflectiveCurveToRelative(-3.13f, 7.0f, -7.0f, 7.0f)
                    curveToRelative(-1.93f, 0.0f, -3.68f, -0.79f, -4.94f, -2.06f)
                    lineToRelative(-1.42f, 1.42f)
                    curveTo(8.27f, 19.99f, 10.51f, 21.0f, 13.0f, 21.0f)
                    curveToRelative(4.97f, 0.0f, 9.0f, -4.03f, 9.0f, -9.0f)
                    reflectiveCurveToRelative(-4.03f, -9.0f, -9.0f, -9.0f)
                    close()
                    moveTo(12.0f, 8.0f)
                    verticalLineToRelative(5.0f)
                    lineToRelative(4.25f, 2.52f)
                    lineToRelative(0.77f, -1.28f)
                    lineToRelative(-3.52f, -2.09f)
                    lineTo(13.5f, 8.0f)
                    close()
                }
            }.also { _history = it }

        private var _public: ImageVector? = null
        val Public: ImageVector
            get() = _public ?: icon("Public") {
                fillPath() {
                    moveTo(12.0f, 2.0f)
                    curveTo(6.48f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
                    reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
                    reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
                    reflectiveCurveTo(17.52f, 2.0f, 12.0f, 2.0f)
                    close()
                    moveTo(4.0f, 12.0f)
                    curveToRelative(0.0f, -0.61f, 0.08f, -1.21f, 0.21f, -1.78f)
                    lineTo(8.99f, 15.0f)
                    verticalLineToRelative(1.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    verticalLineToRelative(1.93f)
                    curveTo(7.06f, 19.43f, 4.0f, 16.07f, 4.0f, 12.0f)
                    close()
                    moveTo(17.89f, 17.4f)
                    curveToRelative(-0.26f, -0.81f, -1.0f, -1.4f, -1.9f, -1.4f)
                    horizontalLineToRelative(-1.0f)
                    verticalLineToRelative(-3.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(-6.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(2.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    lineTo(10.99f, 7.0f)
                    horizontalLineToRelative(2.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineToRelative(-0.41f)
                    curveTo(17.92f, 5.77f, 20.0f, 8.65f, 20.0f, 12.0f)
                    curveToRelative(0.0f, 2.08f, -0.81f, 3.98f, -2.11f, 5.4f)
                    close()
                }
            }.also { _public = it }

        private var _radar: ImageVector? = null
        val Radar: ImageVector
            get() = _radar ?: icon("Radar") {
                fillPath() {
                    moveTo(19.74f, 18.33f)
                    curveTo(21.15f, 16.6f, 22.0f, 14.4f, 22.0f, 12.0f)
                    curveToRelative(0.0f, -5.52f, -4.48f, -10.0f, -10.0f, -10.0f)
                    reflectiveCurveTo(2.0f, 6.48f, 2.0f, 12.0f)
                    reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
                    curveToRelative(2.4f, 0.0f, 4.6f, -0.85f, 6.33f, -2.26f)
                    curveToRelative(0.27f, -0.22f, 0.53f, -0.46f, 0.78f, -0.71f)
                    curveToRelative(0.03f, -0.03f, 0.05f, -0.06f, 0.07f, -0.08f)
                    curveTo(19.38f, 18.75f, 19.57f, 18.54f, 19.74f, 18.33f)
                    close()
                    moveTo(12.0f, 20.0f)
                    curveToRelative(-4.41f, 0.0f, -8.0f, -3.59f, -8.0f, -8.0f)
                    reflectiveCurveToRelative(3.59f, -8.0f, 8.0f, -8.0f)
                    reflectiveCurveToRelative(8.0f, 3.59f, 8.0f, 8.0f)
                    curveToRelative(0.0f, 1.85f, -0.63f, 3.54f, -1.69f, 4.9f)
                    lineToRelative(-1.43f, -1.43f)
                    curveToRelative(0.69f, -0.98f, 1.1f, -2.17f, 1.1f, -3.46f)
                    curveToRelative(0.0f, -3.31f, -2.69f, -6.0f, -6.0f, -6.0f)
                    reflectiveCurveToRelative(-6.0f, 2.69f, -6.0f, 6.0f)
                    reflectiveCurveToRelative(2.69f, 6.0f, 6.0f, 6.0f)
                    curveToRelative(1.3f, 0.0f, 2.51f, -0.42f, 3.49f, -1.13f)
                    lineToRelative(1.42f, 1.42f)
                    curveTo(15.54f, 19.37f, 13.85f, 20.0f, 12.0f, 20.0f)
                    close()
                    moveTo(13.92f, 12.51f)
                    curveToRelative(0.17f, -0.66f, 0.02f, -1.38f, -0.49f, -1.9f)
                    lineToRelative(-0.02f, -0.02f)
                    curveToRelative(-0.77f, -0.77f, -2.0f, -0.78f, -2.78f, -0.04f)
                    curveToRelative(-0.01f, 0.01f, -0.03f, 0.02f, -0.05f, 0.04f)
                    curveToRelative(-0.78f, 0.78f, -0.78f, 2.05f, 0.0f, 2.83f)
                    lineToRelative(0.02f, 0.02f)
                    curveToRelative(0.52f, 0.51f, 1.25f, 0.67f, 1.91f, 0.49f)
                    lineToRelative(1.51f, 1.51f)
                    curveToRelative(-0.6f, 0.36f, -1.29f, 0.58f, -2.04f, 0.58f)
                    curveToRelative(-2.21f, 0.0f, -4.0f, -1.79f, -4.0f, -4.0f)
                    reflectiveCurveToRelative(1.79f, -4.0f, 4.0f, -4.0f)
                    reflectiveCurveToRelative(4.0f, 1.79f, 4.0f, 4.0f)
                    curveToRelative(0.0f, 0.73f, -0.21f, 1.41f, -0.56f, 2.0f)
                    lineTo(13.92f, 12.51f)
                    close()
                }
            }.also { _radar = it }

    }

    object AutoMirrored {
        object Filled {
            private var _compareArrows: ImageVector? = null
            val CompareArrows: ImageVector
                get() = _compareArrows ?: icon("CompareArrows", autoMirror = true) {
                    fillPath() {
                        moveTo(9.01f, 14.0f)
                        horizontalLineTo(2.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(7.01f)
                        verticalLineToRelative(3.0f)
                        lineTo(13.0f, 15.0f)
                        lineToRelative(-3.99f, -4.0f)
                        verticalLineTo(14.0f)
                        close()
                        moveTo(14.99f, 13.0f)
                        verticalLineToRelative(-3.0f)
                        horizontalLineTo(22.0f)
                        verticalLineTo(8.0f)
                        horizontalLineToRelative(-7.01f)
                        verticalLineTo(5.0f)
                        lineTo(11.0f, 9.0f)
                        lineTo(14.99f, 13.0f)
                        close()
                    }
                }.also { _compareArrows = it }

            private var _factCheck: ImageVector? = null
            val FactCheck: ImageVector
                get() = _factCheck ?: icon("FactCheck", autoMirror = true) {
                    fillPath(evenOdd = true) {
                        moveTo(20.0f, 3.0f)
                        horizontalLineTo(4.0f)
                        curveTo(2.9f, 3.0f, 2.0f, 3.9f, 2.0f, 5.0f)
                        verticalLineToRelative(14.0f)
                        curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                        horizontalLineToRelative(16.0f)
                        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                        verticalLineTo(5.0f)
                        curveTo(22.0f, 3.9f, 21.1f, 3.0f, 20.0f, 3.0f)
                        close()
                        moveTo(10.0f, 17.0f)
                        horizontalLineTo(5.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(5.0f)
                        verticalLineTo(17.0f)
                        close()
                        moveTo(10.0f, 13.0f)
                        horizontalLineTo(5.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(5.0f)
                        verticalLineTo(13.0f)
                        close()
                        moveTo(10.0f, 9.0f)
                        horizontalLineTo(5.0f)
                        verticalLineTo(7.0f)
                        horizontalLineToRelative(5.0f)
                        verticalLineTo(9.0f)
                        close()
                        moveTo(14.82f, 15.0f)
                        lineTo(12.0f, 12.16f)
                        lineToRelative(1.41f, -1.41f)
                        lineToRelative(1.41f, 1.42f)
                        lineTo(17.99f, 9.0f)
                        lineToRelative(1.42f, 1.42f)
                        lineTo(14.82f, 15.0f)
                        close()
                    }
                }.also { _factCheck = it }

            private var _helpOutline: ImageVector? = null
            val HelpOutline: ImageVector
                get() = _helpOutline ?: icon("HelpOutline", autoMirror = true) {
                    fillPath() {
                        moveTo(11.0f, 18.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(-2.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(2.0f)
                        close()
                        moveTo(12.0f, 2.0f)
                        curveTo(6.48f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
                        reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
                        reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
                        reflectiveCurveTo(17.52f, 2.0f, 12.0f, 2.0f)
                        close()
                        moveTo(12.0f, 20.0f)
                        curveToRelative(-4.41f, 0.0f, -8.0f, -3.59f, -8.0f, -8.0f)
                        reflectiveCurveToRelative(3.59f, -8.0f, 8.0f, -8.0f)
                        reflectiveCurveToRelative(8.0f, 3.59f, 8.0f, 8.0f)
                        reflectiveCurveToRelative(-3.59f, 8.0f, -8.0f, 8.0f)
                        close()
                        moveTo(12.0f, 6.0f)
                        curveToRelative(-2.21f, 0.0f, -4.0f, 1.79f, -4.0f, 4.0f)
                        horizontalLineToRelative(2.0f)
                        curveToRelative(0.0f, -1.1f, 0.9f, -2.0f, 2.0f, -2.0f)
                        reflectiveCurveToRelative(2.0f, 0.9f, 2.0f, 2.0f)
                        curveToRelative(0.0f, 2.0f, -3.0f, 1.75f, -3.0f, 5.0f)
                        horizontalLineToRelative(2.0f)
                        curveToRelative(0.0f, -2.25f, 3.0f, -2.5f, 3.0f, -5.0f)
                        curveToRelative(0.0f, -2.21f, -1.79f, -4.0f, -4.0f, -4.0f)
                        close()
                    }
                }.also { _helpOutline = it }

            private var _listAlt: ImageVector? = null
            val ListAlt: ImageVector
                get() = _listAlt ?: icon("ListAlt", autoMirror = true) {
                    fillPath() {
                        moveTo(19.0f, 5.0f)
                        verticalLineToRelative(14.0f)
                        lineTo(5.0f, 19.0f)
                        lineTo(5.0f, 5.0f)
                        horizontalLineToRelative(14.0f)
                        moveToRelative(1.1f, -2.0f)
                        lineTo(3.9f, 3.0f)
                        curveToRelative(-0.5f, 0.0f, -0.9f, 0.4f, -0.9f, 0.9f)
                        verticalLineToRelative(16.2f)
                        curveToRelative(0.0f, 0.4f, 0.4f, 0.9f, 0.9f, 0.9f)
                        horizontalLineToRelative(16.2f)
                        curveToRelative(0.4f, 0.0f, 0.9f, -0.5f, 0.9f, -0.9f)
                        lineTo(21.0f, 3.9f)
                        curveToRelative(0.0f, -0.5f, -0.5f, -0.9f, -0.9f, -0.9f)
                        close()
                        moveTo(11.0f, 7.0f)
                        horizontalLineToRelative(6.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(-6.0f)
                        lineTo(11.0f, 7.0f)
                        close()
                        moveTo(11.0f, 11.0f)
                        horizontalLineToRelative(6.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(-6.0f)
                        verticalLineToRelative(-2.0f)
                        close()
                        moveTo(11.0f, 15.0f)
                        horizontalLineToRelative(6.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(-6.0f)
                        close()
                        moveTo(7.0f, 7.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(2.0f)
                        lineTo(7.0f, 9.0f)
                        close()
                        moveTo(7.0f, 11.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(2.0f)
                        lineTo(7.0f, 13.0f)
                        close()
                        moveTo(7.0f, 15.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineToRelative(2.0f)
                        lineTo(7.0f, 17.0f)
                        close()
                    }
                }.also { _listAlt = it }

            private var _menuBook: ImageVector? = null
            val MenuBook: ImageVector
                get() = _menuBook ?: icon("MenuBook", autoMirror = true) {
                    fillPath() {
                        moveTo(21.0f, 5.0f)
                        curveToRelative(-1.11f, -0.35f, -2.33f, -0.5f, -3.5f, -0.5f)
                        curveToRelative(-1.95f, 0.0f, -4.05f, 0.4f, -5.5f, 1.5f)
                        curveToRelative(-1.45f, -1.1f, -3.55f, -1.5f, -5.5f, -1.5f)
                        reflectiveCurveTo(2.45f, 4.9f, 1.0f, 6.0f)
                        verticalLineToRelative(14.65f)
                        curveToRelative(0.0f, 0.25f, 0.25f, 0.5f, 0.5f, 0.5f)
                        curveToRelative(0.1f, 0.0f, 0.15f, -0.05f, 0.25f, -0.05f)
                        curveTo(3.1f, 20.45f, 5.05f, 20.0f, 6.5f, 20.0f)
                        curveToRelative(1.95f, 0.0f, 4.05f, 0.4f, 5.5f, 1.5f)
                        curveToRelative(1.35f, -0.85f, 3.8f, -1.5f, 5.5f, -1.5f)
                        curveToRelative(1.65f, 0.0f, 3.35f, 0.3f, 4.75f, 1.05f)
                        curveToRelative(0.1f, 0.05f, 0.15f, 0.05f, 0.25f, 0.05f)
                        curveToRelative(0.25f, 0.0f, 0.5f, -0.25f, 0.5f, -0.5f)
                        verticalLineTo(6.0f)
                        curveTo(22.4f, 5.55f, 21.75f, 5.25f, 21.0f, 5.0f)
                        close()
                        moveTo(21.0f, 18.5f)
                        curveToRelative(-1.1f, -0.35f, -2.3f, -0.5f, -3.5f, -0.5f)
                        curveToRelative(-1.7f, 0.0f, -4.15f, 0.65f, -5.5f, 1.5f)
                        verticalLineTo(8.0f)
                        curveToRelative(1.35f, -0.85f, 3.8f, -1.5f, 5.5f, -1.5f)
                        curveToRelative(1.2f, 0.0f, 2.4f, 0.15f, 3.5f, 0.5f)
                        verticalLineTo(18.5f)
                        close()
                    }
                    fillPath() {
                        moveTo(17.5f, 10.5f)
                        curveToRelative(0.88f, 0.0f, 1.73f, 0.09f, 2.5f, 0.26f)
                        verticalLineTo(9.24f)
                        curveTo(19.21f, 9.09f, 18.36f, 9.0f, 17.5f, 9.0f)
                        curveToRelative(-1.7f, 0.0f, -3.24f, 0.29f, -4.5f, 0.83f)
                        verticalLineToRelative(1.66f)
                        curveTo(14.13f, 10.85f, 15.7f, 10.5f, 17.5f, 10.5f)
                        close()
                    }
                    fillPath() {
                        moveTo(13.0f, 12.49f)
                        verticalLineToRelative(1.66f)
                        curveToRelative(1.13f, -0.64f, 2.7f, -0.99f, 4.5f, -0.99f)
                        curveToRelative(0.88f, 0.0f, 1.73f, 0.09f, 2.5f, 0.26f)
                        verticalLineTo(11.9f)
                        curveToRelative(-0.79f, -0.15f, -1.64f, -0.24f, -2.5f, -0.24f)
                        curveTo(15.8f, 11.66f, 14.26f, 11.96f, 13.0f, 12.49f)
                        close()
                    }
                    fillPath() {
                        moveTo(17.5f, 14.33f)
                        curveToRelative(-1.7f, 0.0f, -3.24f, 0.29f, -4.5f, 0.83f)
                        verticalLineToRelative(1.66f)
                        curveToRelative(1.13f, -0.64f, 2.7f, -0.99f, 4.5f, -0.99f)
                        curveToRelative(0.88f, 0.0f, 1.73f, 0.09f, 2.5f, 0.26f)
                        verticalLineToRelative(-1.52f)
                        curveTo(19.21f, 14.41f, 18.36f, 14.33f, 17.5f, 14.33f)
                        close()
                    }
                }.also { _menuBook = it }

            private var _openInNew: ImageVector? = null
            val OpenInNew: ImageVector
                get() = _openInNew ?: icon("OpenInNew", autoMirror = true) {
                    fillPath() {
                        moveTo(19.0f, 19.0f)
                        horizontalLineTo(5.0f)
                        verticalLineTo(5.0f)
                        horizontalLineToRelative(7.0f)
                        verticalLineTo(3.0f)
                        horizontalLineTo(5.0f)
                        curveToRelative(-1.11f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                        verticalLineToRelative(14.0f)
                        curveToRelative(0.0f, 1.1f, 0.89f, 2.0f, 2.0f, 2.0f)
                        horizontalLineToRelative(14.0f)
                        curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                        verticalLineToRelative(-7.0f)
                        horizontalLineToRelative(-2.0f)
                        verticalLineToRelative(7.0f)
                        close()
                        moveTo(14.0f, 3.0f)
                        verticalLineToRelative(2.0f)
                        horizontalLineToRelative(3.59f)
                        lineToRelative(-9.83f, 9.83f)
                        lineToRelative(1.41f, 1.41f)
                        lineTo(19.0f, 6.41f)
                        verticalLineTo(10.0f)
                        horizontalLineToRelative(2.0f)
                        verticalLineTo(3.0f)
                        horizontalLineToRelative(-7.0f)
                        close()
                    }
                }.also { _openInNew = it }

            private var _showChart: ImageVector? = null
            val ShowChart: ImageVector
                get() = _showChart ?: icon("ShowChart", autoMirror = true) {
                    fillPath() {
                        moveTo(3.5f, 18.49f)
                        lineToRelative(6.0f, -6.01f)
                        lineToRelative(4.0f, 4.0f)
                        lineTo(22.0f, 6.92f)
                        lineToRelative(-1.41f, -1.41f)
                        lineToRelative(-7.09f, 7.97f)
                        lineToRelative(-4.0f, -4.0f)
                        lineTo(2.0f, 16.99f)
                        close()
                    }
                }.also { _showChart = it }

            private var _trendingDown: ImageVector? = null
            val TrendingDown: ImageVector
                get() = _trendingDown ?: icon("TrendingDown", autoMirror = true) {
                    fillPath() {
                        moveTo(16.0f, 18.0f)
                        lineToRelative(2.29f, -2.29f)
                        lineToRelative(-4.88f, -4.88f)
                        lineToRelative(-4.0f, 4.0f)
                        lineTo(2.0f, 7.41f)
                        lineTo(3.41f, 6.0f)
                        lineToRelative(6.0f, 6.0f)
                        lineToRelative(4.0f, -4.0f)
                        lineToRelative(6.3f, 6.29f)
                        lineTo(22.0f, 12.0f)
                        verticalLineToRelative(6.0f)
                        close()
                    }
                }.also { _trendingDown = it }

            private var _trendingUp: ImageVector? = null
            val TrendingUp: ImageVector
                get() = _trendingUp ?: icon("TrendingUp", autoMirror = true) {
                    fillPath() {
                        moveTo(16.0f, 6.0f)
                        lineToRelative(2.29f, 2.29f)
                        lineToRelative(-4.88f, 4.88f)
                        lineToRelative(-4.0f, -4.0f)
                        lineTo(2.0f, 16.59f)
                        lineTo(3.41f, 18.0f)
                        lineToRelative(6.0f, -6.0f)
                        lineToRelative(4.0f, 4.0f)
                        lineToRelative(6.3f, -6.29f)
                        lineTo(22.0f, 12.0f)
                        verticalLineTo(6.0f)
                        close()
                    }
                }.also { _trendingUp = it }

        }
    }
}
