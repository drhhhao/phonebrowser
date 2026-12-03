package com.phonebrowser.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lean in-app Material Outlined icon registry containing ONLY the 48 icons actually used by
 * PhoneBrowser, eliminating the 34 MB / ~11,400-class `material-icons-extended` DEX bloat.
 * Paths match official Material Outlined 24dp vectors bit-for-bit.
 */
object AppIcons {

    private inline fun outlinedIcon(
        name: String,
        autoMirror: Boolean = false,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = autoMirror
    ).apply(block).build()

    private inline fun ImageVector.Builder.iconPath(
        fillAlpha: Float = 1f,
        pathBuilder: PathBuilder.() -> Unit
    ) {
        path(
            fill = SolidColor(Color.Black),
            fillAlpha = fillAlpha,
            stroke = null,
            strokeAlpha = 1f,
            strokeLineWidth = 1f,
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1f,
            pathFillType = PathFillType.NonZero,
            pathBuilder = pathBuilder
        )
    }

    private var _arrowBackIos: ImageVector? = null
    val ArrowBackIos: ImageVector
        get() {
            _arrowBackIos?.let { return it }
            return outlinedIcon("AppIcons.ArrowBackIos", autoMirror = true) {
                iconPath {
                    moveTo(17.51f, 3.87f)
                    lineTo(15.73f, 2.1f)
                    lineTo(5.84f, 12.0f)
                    lineToRelative(9.9f, 9.9f)
                    lineToRelative(1.77f, -1.77f)
                    lineTo(9.38f, 12.0f)
                    lineToRelative(8.13f, -8.13f)
                    close()
                }
            }.also { _arrowBackIos = it }
        }

    private var _arrowForward: ImageVector? = null
    val ArrowForward: ImageVector
        get() {
            _arrowForward?.let { return it }
            return outlinedIcon("AppIcons.ArrowForward", autoMirror = true) {
                iconPath {
                    moveTo(12.0f, 4.0f)
                    lineToRelative(-1.41f, 1.41f)
                    lineTo(16.17f, 11.0f)
                    horizontalLineTo(4.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(12.17f)
                    lineToRelative(-5.58f, 5.59f)
                    lineTo(12.0f, 20.0f)
                    lineToRelative(8.0f, -8.0f)
                    lineToRelative(-8.0f, -8.0f)
                    close()
                }
            }.also { _arrowForward = it }
        }

    private var _arrowForwardIos: ImageVector? = null
    val ArrowForwardIos: ImageVector
        get() {
            _arrowForwardIos?.let { return it }
            return outlinedIcon("AppIcons.ArrowForwardIos", autoMirror = true) {
                iconPath {
                    moveTo(6.23f, 20.23f)
                    lineToRelative(1.77f, 1.77f)
                    lineToRelative(10.0f, -10.0f)
                    lineToRelative(-10.0f, -10.0f)
                    lineToRelative(-1.77f, 1.77f)
                    lineToRelative(8.23f, 8.23f)
                    close()
                }
            }.also { _arrowForwardIos = it }
        }

    private var _openInNew: ImageVector? = null
    val OpenInNew: ImageVector
        get() {
            _openInNew?.let { return it }
            return outlinedIcon("AppIcons.OpenInNew", autoMirror = true) {
                iconPath {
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
        }

    private var _add: ImageVector? = null
    val Add: ImageVector
        get() {
            _add?.let { return it }
            return outlinedIcon("AppIcons.Add") {
                iconPath {
                    moveTo(19.0f, 13.0f)
                    horizontalLineToRelative(-6.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-6.0f)
                    horizontalLineTo(5.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(6.0f)
                    verticalLineTo(5.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineToRelative(6.0f)
                    verticalLineToRelative(2.0f)
                    close()
                }
            }.also { _add = it }
        }

    private var _bookmarkBorder: ImageVector? = null
    val BookmarkBorder: ImageVector
        get() {
            _bookmarkBorder?.let { return it }
            return outlinedIcon("AppIcons.BookmarkBorder") {
                iconPath {
                    moveTo(17.0f, 3.0f)
                    lineTo(7.0f, 3.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(16.0f)
                    lineToRelative(7.0f, -3.0f)
                    lineToRelative(7.0f, 3.0f)
                    lineTo(19.0f, 5.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(17.0f, 18.0f)
                    lineToRelative(-5.0f, -2.18f)
                    lineTo(7.0f, 18.0f)
                    lineTo(7.0f, 5.0f)
                    horizontalLineToRelative(10.0f)
                    verticalLineToRelative(13.0f)
                    close()
                }
            }.also { _bookmarkBorder = it }
        }

    private var _casino: ImageVector? = null
    val Casino: ImageVector
        get() {
            _casino?.let { return it }
            return outlinedIcon("AppIcons.Casino") {
                iconPath {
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
                    moveTo(19.0f, 19.0f)
                    lineTo(5.0f, 19.0f)
                    lineTo(5.0f, 5.0f)
                    horizontalLineToRelative(14.0f)
                    verticalLineToRelative(14.0f)
                    close()
                }
                iconPath {
                    moveTo(7.5f, 16.5f)
                    moveToRelative(-1.5f, 0.0f)
                    arcToRelative(1.5f, 1.5f, 0.0f, true, true, 3.0f, 0.0f)
                    arcToRelative(1.5f, 1.5f, 0.0f, true, true, -3.0f, 0.0f)
                }
                iconPath {
                    moveTo(7.5f, 7.5f)
                    moveToRelative(-1.5f, 0.0f)
                    arcToRelative(1.5f, 1.5f, 0.0f, true, true, 3.0f, 0.0f)
                    arcToRelative(1.5f, 1.5f, 0.0f, true, true, -3.0f, 0.0f)
                }
                iconPath {
                    moveTo(12.0f, 12.0f)
                    moveToRelative(-1.5f, 0.0f)
                    arcToRelative(1.5f, 1.5f, 0.0f, true, true, 3.0f, 0.0f)
                    arcToRelative(1.5f, 1.5f, 0.0f, true, true, -3.0f, 0.0f)
                }
                iconPath {
                    moveTo(16.5f, 16.5f)
                    moveToRelative(-1.5f, 0.0f)
                    arcToRelative(1.5f, 1.5f, 0.0f, true, true, 3.0f, 0.0f)
                    arcToRelative(1.5f, 1.5f, 0.0f, true, true, -3.0f, 0.0f)
                }
                iconPath {
                    moveTo(16.5f, 7.5f)
                    moveToRelative(-1.5f, 0.0f)
                    arcToRelative(1.5f, 1.5f, 0.0f, true, true, 3.0f, 0.0f)
                    arcToRelative(1.5f, 1.5f, 0.0f, true, true, -3.0f, 0.0f)
                }
            }.also { _casino = it }
        }

    private var _check: ImageVector? = null
    val Check: ImageVector
        get() {
            _check?.let { return it }
            return outlinedIcon("AppIcons.Check") {
                iconPath {
                    moveTo(9.0f, 16.17f)
                    lineTo(4.83f, 12.0f)
                    lineToRelative(-1.42f, 1.41f)
                    lineTo(9.0f, 19.0f)
                    lineTo(21.0f, 7.0f)
                    lineToRelative(-1.41f, -1.41f)
                    lineTo(9.0f, 16.17f)
                    close()
                }
            }.also { _check = it }
        }

    private var _chevronRight: ImageVector? = null
    val ChevronRight: ImageVector
        get() {
            _chevronRight?.let { return it }
            return outlinedIcon("AppIcons.ChevronRight") {
                iconPath {
                    moveTo(10.0f, 6.0f)
                    lineTo(8.59f, 7.41f)
                    lineTo(13.17f, 12.0f)
                    lineToRelative(-4.58f, 4.59f)
                    lineTo(10.0f, 18.0f)
                    lineToRelative(6.0f, -6.0f)
                    lineToRelative(-6.0f, -6.0f)
                    close()
                }
            }.also { _chevronRight = it }
        }

    private var _cleaningServices: ImageVector? = null
    val CleaningServices: ImageVector
        get() {
            _cleaningServices?.let { return it }
            return outlinedIcon("AppIcons.CleaningServices") {
                iconPath {
                    moveTo(16.0f, 11.0f)
                    horizontalLineToRelative(-1.0f)
                    verticalLineTo(3.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    horizontalLineToRelative(-2.0f)
                    curveTo(9.9f, 1.0f, 9.0f, 1.9f, 9.0f, 3.0f)
                    verticalLineToRelative(8.0f)
                    horizontalLineTo(8.0f)
                    curveToRelative(-2.76f, 0.0f, -5.0f, 2.24f, -5.0f, 5.0f)
                    verticalLineToRelative(7.0f)
                    horizontalLineToRelative(18.0f)
                    verticalLineToRelative(-7.0f)
                    curveTo(21.0f, 13.24f, 18.76f, 11.0f, 16.0f, 11.0f)
                    close()
                    moveTo(11.0f, 3.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(8.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineTo(3.0f)
                    close()
                    moveTo(19.0f, 21.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-3.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1.0f)
                    verticalLineToRelative(3.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-3.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1.0f)
                    verticalLineToRelative(3.0f)
                    horizontalLineTo(9.0f)
                    verticalLineToRelative(-3.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1.0f)
                    verticalLineToRelative(3.0f)
                    horizontalLineTo(5.0f)
                    verticalLineToRelative(-5.0f)
                    curveToRelative(0.0f, -1.65f, 1.35f, -3.0f, 3.0f, -3.0f)
                    horizontalLineToRelative(8.0f)
                    curveToRelative(1.65f, 0.0f, 3.0f, 1.35f, 3.0f, 3.0f)
                    verticalLineTo(21.0f)
                    close()
                }
            }.also { _cleaningServices = it }
        }

    private var _close: ImageVector? = null
    val Close: ImageVector
        get() {
            _close?.let { return it }
            return outlinedIcon("AppIcons.Close") {
                iconPath {
                    moveTo(19.0f, 6.41f)
                    lineTo(17.59f, 5.0f)
                    lineTo(12.0f, 10.59f)
                    lineTo(6.41f, 5.0f)
                    lineTo(5.0f, 6.41f)
                    lineTo(10.59f, 12.0f)
                    lineTo(5.0f, 17.59f)
                    lineTo(6.41f, 19.0f)
                    lineTo(12.0f, 13.41f)
                    lineTo(17.59f, 19.0f)
                    lineTo(19.0f, 17.59f)
                    lineTo(13.41f, 12.0f)
                    lineTo(19.0f, 6.41f)
                    close()
                }
            }.also { _close = it }
        }

    private var _contentCopy: ImageVector? = null
    val ContentCopy: ImageVector
        get() {
            _contentCopy?.let { return it }
            return outlinedIcon("AppIcons.ContentCopy") {
                iconPath {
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
        }

    private var _contentPaste: ImageVector? = null
    val ContentPaste: ImageVector
        get() {
            _contentPaste?.let { return it }
            return outlinedIcon("AppIcons.ContentPaste") {
                iconPath {
                    moveTo(19.0f, 2.0f)
                    horizontalLineToRelative(-4.18f)
                    curveTo(14.4f, 0.84f, 13.3f, 0.0f, 12.0f, 0.0f)
                    reflectiveCurveTo(9.6f, 0.84f, 9.18f, 2.0f)
                    lineTo(5.0f, 2.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(16.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(14.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    lineTo(21.0f, 4.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(12.0f, 2.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, 0.45f, 1.0f, 1.0f)
                    reflectiveCurveToRelative(-0.45f, 1.0f, -1.0f, 1.0f)
                    reflectiveCurveToRelative(-1.0f, -0.45f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(0.45f, -1.0f, 1.0f, -1.0f)
                    close()
                    moveTo(19.0f, 20.0f)
                    lineTo(5.0f, 20.0f)
                    lineTo(5.0f, 4.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(3.0f)
                    horizontalLineToRelative(10.0f)
                    lineTo(17.0f, 4.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(16.0f)
                    close()
                }
            }.also { _contentPaste = it }
        }

    private var _cookie: ImageVector? = null
    val Cookie: ImageVector
        get() {
            _cookie?.let { return it }
            return outlinedIcon("AppIcons.Cookie") {
                iconPath {
                    moveTo(10.5f, 8.5f)
                    moveToRelative(-1.5f, 0.0f)
                    arcToRelative(1.5f, 1.5f, 0.0f, true, true, 3.0f, 0.0f)
                    arcToRelative(1.5f, 1.5f, 0.0f, true, true, -3.0f, 0.0f)
                }
                iconPath {
                    moveTo(8.5f, 13.5f)
                    moveToRelative(-1.5f, 0.0f)
                    arcToRelative(1.5f, 1.5f, 0.0f, true, true, 3.0f, 0.0f)
                    arcToRelative(1.5f, 1.5f, 0.0f, true, true, -3.0f, 0.0f)
                }
                iconPath {
                    moveTo(15.0f, 15.0f)
                    moveToRelative(-1.0f, 0.0f)
                    arcToRelative(1.0f, 1.0f, 0.0f, true, true, 2.0f, 0.0f)
                    arcToRelative(1.0f, 1.0f, 0.0f, true, true, -2.0f, 0.0f)
                }
                iconPath {
                    moveTo(21.95f, 10.99f)
                    curveToRelative(-1.79f, -0.03f, -3.7f, -1.95f, -2.68f, -4.22f)
                    curveToRelative(-2.97f, 1.0f, -5.78f, -1.59f, -5.19f, -4.56f)
                    curveTo(7.11f, 0.74f, 2.0f, 6.41f, 2.0f, 12.0f)
                    curveToRelative(0.0f, 5.52f, 4.48f, 10.0f, 10.0f, 10.0f)
                    curveTo(17.89f, 22.0f, 22.54f, 16.92f, 21.95f, 10.99f)
                    close()
                    moveTo(12.0f, 20.0f)
                    curveToRelative(-4.41f, 0.0f, -8.0f, -3.59f, -8.0f, -8.0f)
                    curveToRelative(0.0f, -3.31f, 2.73f, -8.18f, 8.08f, -8.02f)
                    curveToRelative(0.42f, 2.54f, 2.44f, 4.56f, 4.99f, 4.94f)
                    curveToRelative(0.07f, 0.36f, 0.52f, 2.55f, 2.92f, 3.63f)
                    curveTo(19.7f, 16.86f, 16.06f, 20.0f, 12.0f, 20.0f)
                    close()
                }
            }.also { _cookie = it }
        }

    private var _deleteOutline: ImageVector? = null
    val DeleteOutline: ImageVector
        get() {
            _deleteOutline?.let { return it }
            return outlinedIcon("AppIcons.DeleteOutline") {
                iconPath {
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
                    horizontalLineToRelative(-3.5f)
                    close()
                }
            }.also { _deleteOutline = it }
        }

    private var _download: ImageVector? = null
    val Download: ImageVector
        get() {
            _download?.let { return it }
            return outlinedIcon("AppIcons.Download") {
                iconPath {
                    moveTo(19.0f, 9.0f)
                    horizontalLineToRelative(-4.0f)
                    lineTo(15.0f, 3.0f)
                    lineTo(9.0f, 3.0f)
                    verticalLineToRelative(6.0f)
                    lineTo(5.0f, 9.0f)
                    lineToRelative(7.0f, 7.0f)
                    lineToRelative(7.0f, -7.0f)
                    close()
                    moveTo(11.0f, 11.0f)
                    lineTo(11.0f, 5.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineToRelative(1.17f)
                    lineTo(12.0f, 13.17f)
                    lineTo(9.83f, 11.0f)
                    lineTo(11.0f, 11.0f)
                    close()
                    moveTo(5.0f, 18.0f)
                    horizontalLineToRelative(14.0f)
                    verticalLineToRelative(2.0f)
                    lineTo(5.0f, 20.0f)
                    close()
                }
            }.also { _download = it }
        }

    private var _edit: ImageVector? = null
    val Edit: ImageVector
        get() {
            _edit?.let { return it }
            return outlinedIcon("AppIcons.Edit") {
                iconPath {
                    moveTo(14.06f, 9.02f)
                    lineToRelative(0.92f, 0.92f)
                    lineTo(5.92f, 19.0f)
                    lineTo(5.0f, 19.0f)
                    verticalLineToRelative(-0.92f)
                    lineToRelative(9.06f, -9.06f)
                    moveTo(17.66f, 3.0f)
                    curveToRelative(-0.25f, 0.0f, -0.51f, 0.1f, -0.7f, 0.29f)
                    lineToRelative(-1.83f, 1.83f)
                    lineToRelative(3.75f, 3.75f)
                    lineToRelative(1.83f, -1.83f)
                    curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0.0f, -1.41f)
                    lineToRelative(-2.34f, -2.34f)
                    curveToRelative(-0.2f, -0.2f, -0.45f, -0.29f, -0.71f, -0.29f)
                    close()
                    moveTo(14.06f, 6.19f)
                    lineTo(3.0f, 17.25f)
                    lineTo(3.0f, 21.0f)
                    horizontalLineToRelative(3.75f)
                    lineTo(17.81f, 9.94f)
                    lineToRelative(-3.75f, -3.75f)
                    close()
                }
            }.also { _edit = it }
        }

    private var _errorOutline: ImageVector? = null
    val ErrorOutline: ImageVector
        get() {
            _errorOutline?.let { return it }
            return outlinedIcon("AppIcons.ErrorOutline") {
                iconPath {
                    moveTo(11.0f, 15.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-2.0f)
                    close()
                    moveTo(11.0f, 7.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineToRelative(-2.0f)
                    lineTo(11.0f, 7.0f)
                    close()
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
            }.also { _errorOutline = it }
        }

    private var _fileDownload: ImageVector? = null
    val FileDownload: ImageVector
        get() {
            _fileDownload?.let { return it }
            return outlinedIcon("AppIcons.FileDownload") {
                iconPath {
                    moveTo(18.0f, 15.0f)
                    verticalLineToRelative(3.0f)
                    horizontalLineTo(6.0f)
                    verticalLineToRelative(-3.0f)
                    horizontalLineTo(4.0f)
                    verticalLineToRelative(3.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(12.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineToRelative(-3.0f)
                    horizontalLineTo(18.0f)
                    close()
                    moveTo(17.0f, 11.0f)
                    lineToRelative(-1.41f, -1.41f)
                    lineTo(13.0f, 12.17f)
                    verticalLineTo(4.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(8.17f)
                    lineTo(8.41f, 9.59f)
                    lineTo(7.0f, 11.0f)
                    lineToRelative(5.0f, 5.0f)
                    lineTo(17.0f, 11.0f)
                    close()
                }
            }.also { _fileDownload = it }
        }

    private var _fileUpload: ImageVector? = null
    val FileUpload: ImageVector
        get() {
            _fileUpload?.let { return it }
            return outlinedIcon("AppIcons.FileUpload") {
                iconPath {
                    moveTo(18.0f, 15.0f)
                    verticalLineToRelative(3.0f)
                    horizontalLineTo(6.0f)
                    verticalLineToRelative(-3.0f)
                    horizontalLineTo(4.0f)
                    verticalLineToRelative(3.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(12.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineToRelative(-3.0f)
                    horizontalLineTo(18.0f)
                    close()
                    moveTo(7.0f, 9.0f)
                    lineToRelative(1.41f, 1.41f)
                    lineTo(11.0f, 7.83f)
                    verticalLineTo(16.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineTo(7.83f)
                    lineToRelative(2.59f, 2.58f)
                    lineTo(17.0f, 9.0f)
                    lineToRelative(-5.0f, -5.0f)
                    lineTo(7.0f, 9.0f)
                    close()
                }
            }.also { _fileUpload = it }
        }

    private var _folderOpen: ImageVector? = null
    val FolderOpen: ImageVector
        get() {
            _folderOpen?.let { return it }
            return outlinedIcon("AppIcons.FolderOpen") {
                iconPath {
                    moveTo(20.0f, 6.0f)
                    horizontalLineToRelative(-8.0f)
                    lineToRelative(-2.0f, -2.0f)
                    lineTo(4.0f, 4.0f)
                    curveToRelative(-1.1f, 0.0f, -1.99f, 0.9f, -1.99f, 2.0f)
                    lineTo(2.0f, 18.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(16.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    lineTo(22.0f, 8.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(20.0f, 18.0f)
                    lineTo(4.0f, 18.0f)
                    lineTo(4.0f, 8.0f)
                    horizontalLineToRelative(16.0f)
                    verticalLineToRelative(10.0f)
                    close()
                }
            }.also { _folderOpen = it }
        }

    private var _gppMaybe: ImageVector? = null
    val GppMaybe: ImageVector
        get() {
            _gppMaybe?.let { return it }
            return outlinedIcon("AppIcons.GppMaybe") {
                iconPath {
                    moveTo(12.0f, 2.0f)
                    lineTo(4.0f, 5.0f)
                    verticalLineToRelative(6.09f)
                    curveToRelative(0.0f, 5.05f, 3.41f, 9.76f, 8.0f, 10.91f)
                    curveToRelative(4.59f, -1.15f, 8.0f, -5.86f, 8.0f, -10.91f)
                    verticalLineTo(5.0f)
                    lineTo(12.0f, 2.0f)
                    close()
                    moveTo(18.0f, 11.09f)
                    curveToRelative(0.0f, 4.0f, -2.55f, 7.7f, -6.0f, 8.83f)
                    curveToRelative(-3.45f, -1.13f, -6.0f, -4.82f, -6.0f, -8.83f)
                    verticalLineToRelative(-4.7f)
                    lineToRelative(6.0f, -2.25f)
                    lineToRelative(6.0f, 2.25f)
                    verticalLineTo(11.09f)
                    close()
                }
                iconPath {
                    moveTo(11.0f, 14.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(-2.0f)
                    close()
                }
                iconPath {
                    moveTo(11.0f, 7.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(5.0f)
                    horizontalLineToRelative(-2.0f)
                    close()
                }
            }.also { _gppMaybe = it }
        }

    private var _history: ImageVector? = null
    val History: ImageVector
        get() {
            _history?.let { return it }
            return outlinedIcon("AppIcons.History") {
                iconPath {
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
        }

    private var _home: ImageVector? = null
    val Home: ImageVector
        get() {
            _home?.let { return it }
            return outlinedIcon("AppIcons.Home") {
                iconPath {
                    moveTo(12.0f, 5.69f)
                    lineToRelative(5.0f, 4.5f)
                    verticalLineTo(18.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(-6.0f)
                    horizontalLineTo(9.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineTo(7.0f)
                    verticalLineToRelative(-7.81f)
                    lineToRelative(5.0f, -4.5f)
                    moveTo(12.0f, 3.0f)
                    lineTo(2.0f, 12.0f)
                    horizontalLineToRelative(3.0f)
                    verticalLineToRelative(8.0f)
                    horizontalLineToRelative(6.0f)
                    verticalLineToRelative(-6.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(6.0f)
                    horizontalLineToRelative(6.0f)
                    verticalLineToRelative(-8.0f)
                    horizontalLineToRelative(3.0f)
                    lineTo(12.0f, 3.0f)
                    close()
                }
            }.also { _home = it }
        }

    private var _key: ImageVector? = null
    val Key: ImageVector
        get() {
            _key?.let { return it }
            return outlinedIcon("AppIcons.Key") {
                iconPath {
                    moveTo(21.0f, 10.0f)
                    horizontalLineToRelative(-8.35f)
                    curveTo(11.83f, 7.67f, 9.61f, 6.0f, 7.0f, 6.0f)
                    curveToRelative(-3.31f, 0.0f, -6.0f, 2.69f, -6.0f, 6.0f)
                    reflectiveCurveToRelative(2.69f, 6.0f, 6.0f, 6.0f)
                    curveToRelative(2.61f, 0.0f, 4.83f, -1.67f, 5.65f, -4.0f)
                    horizontalLineTo(13.0f)
                    lineToRelative(2.0f, 2.0f)
                    lineToRelative(2.0f, -2.0f)
                    lineToRelative(2.0f, 2.0f)
                    lineToRelative(4.0f, -4.04f)
                    lineTo(21.0f, 10.0f)
                    close()
                    moveTo(7.0f, 15.0f)
                    curveToRelative(-1.65f, 0.0f, -3.0f, -1.35f, -3.0f, -3.0f)
                    curveToRelative(0.0f, -1.65f, 1.35f, -3.0f, 3.0f, -3.0f)
                    reflectiveCurveToRelative(3.0f, 1.35f, 3.0f, 3.0f)
                    curveTo(10.0f, 13.65f, 8.65f, 15.0f, 7.0f, 15.0f)
                    close()
                }
            }.also { _key = it }
        }

    private var _keyboardArrowDown: ImageVector? = null
    val KeyboardArrowDown: ImageVector
        get() {
            _keyboardArrowDown?.let { return it }
            return outlinedIcon("AppIcons.KeyboardArrowDown") {
                iconPath {
                    moveTo(7.41f, 8.59f)
                    lineTo(12.0f, 13.17f)
                    lineToRelative(4.59f, -4.58f)
                    lineTo(18.0f, 10.0f)
                    lineToRelative(-6.0f, 6.0f)
                    lineToRelative(-6.0f, -6.0f)
                    lineToRelative(1.41f, -1.41f)
                    close()
                }
            }.also { _keyboardArrowDown = it }
        }

    private var _layers: ImageVector? = null
    val Layers: ImageVector
        get() {
            _layers?.let { return it }
            return outlinedIcon("AppIcons.Layers") {
                iconPath {
                    moveTo(11.99f, 18.54f)
                    lineToRelative(-7.37f, -5.73f)
                    lineTo(3.0f, 14.07f)
                    lineToRelative(9.0f, 7.0f)
                    lineToRelative(9.0f, -7.0f)
                    lineToRelative(-1.63f, -1.27f)
                    close()
                    moveTo(12.0f, 16.0f)
                    lineToRelative(7.36f, -5.73f)
                    lineTo(21.0f, 9.0f)
                    lineToRelative(-9.0f, -7.0f)
                    lineToRelative(-9.0f, 7.0f)
                    lineToRelative(1.63f, 1.27f)
                    lineTo(12.0f, 16.0f)
                    close()
                    moveTo(12.0f, 4.53f)
                    lineTo(17.74f, 9.0f)
                    lineTo(12.0f, 13.47f)
                    lineTo(6.26f, 9.0f)
                    lineTo(12.0f, 4.53f)
                    close()
                }
            }.also { _layers = it }
        }

    private var _libraryAdd: ImageVector? = null
    val LibraryAdd: ImageVector
        get() {
            _libraryAdd?.let { return it }
            return outlinedIcon("AppIcons.LibraryAdd") {
                iconPath {
                    moveTo(4.0f, 6.0f)
                    lineTo(2.0f, 6.0f)
                    verticalLineToRelative(14.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(14.0f)
                    verticalLineToRelative(-2.0f)
                    lineTo(4.0f, 20.0f)
                    lineTo(4.0f, 6.0f)
                    close()
                    moveTo(20.0f, 2.0f)
                    lineTo(8.0f, 2.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(12.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(12.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    lineTo(22.0f, 4.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(20.0f, 16.0f)
                    lineTo(8.0f, 16.0f)
                    lineTo(8.0f, 4.0f)
                    horizontalLineToRelative(12.0f)
                    verticalLineToRelative(12.0f)
                    close()
                    moveTo(13.0f, 14.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-3.0f)
                    horizontalLineToRelative(3.0f)
                    lineTo(18.0f, 9.0f)
                    horizontalLineToRelative(-3.0f)
                    lineTo(15.0f, 6.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(3.0f)
                    horizontalLineToRelative(-3.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(3.0f)
                    close()
                }
            }.also { _libraryAdd = it }
        }

    private var _lock: ImageVector? = null
    val Lock: ImageVector
        get() {
            _lock?.let { return it }
            return outlinedIcon("AppIcons.Lock") {
                iconPath {
                    moveTo(18.0f, 8.0f)
                    horizontalLineToRelative(-1.0f)
                    lineTo(17.0f, 6.0f)
                    curveToRelative(0.0f, -2.76f, -2.24f, -5.0f, -5.0f, -5.0f)
                    reflectiveCurveTo(7.0f, 3.24f, 7.0f, 6.0f)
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
                    moveTo(9.0f, 6.0f)
                    curveToRelative(0.0f, -1.66f, 1.34f, -3.0f, 3.0f, -3.0f)
                    reflectiveCurveToRelative(3.0f, 1.34f, 3.0f, 3.0f)
                    verticalLineToRelative(2.0f)
                    lineTo(9.0f, 8.0f)
                    lineTo(9.0f, 6.0f)
                    close()
                    moveTo(18.0f, 20.0f)
                    lineTo(6.0f, 20.0f)
                    lineTo(6.0f, 10.0f)
                    horizontalLineToRelative(12.0f)
                    verticalLineToRelative(10.0f)
                    close()
                    moveTo(12.0f, 17.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
                    reflectiveCurveToRelative(-2.0f, 0.9f, -2.0f, 2.0f)
                    reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
                    close()
                }
            }.also { _lock = it }
        }

    private var _monitorHeart: ImageVector? = null
    val MonitorHeart: ImageVector
        get() {
            _monitorHeart?.let { return it }
            return outlinedIcon("AppIcons.MonitorHeart") {
                iconPath {
                    moveTo(20.0f, 4.0f)
                    horizontalLineTo(4.0f)
                    curveTo(2.9f, 4.0f, 2.0f, 4.9f, 2.0f, 6.0f)
                    verticalLineToRelative(3.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineTo(6.0f)
                    horizontalLineToRelative(16.0f)
                    verticalLineToRelative(3.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineTo(6.0f)
                    curveTo(22.0f, 4.9f, 21.1f, 4.0f, 20.0f, 4.0f)
                    close()
                }
                iconPath {
                    moveTo(20.0f, 18.0f)
                    horizontalLineTo(4.0f)
                    verticalLineToRelative(-3.0f)
                    horizontalLineTo(2.0f)
                    verticalLineToRelative(3.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(16.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineToRelative(-3.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineTo(18.0f)
                    close()
                }
                iconPath {
                    moveTo(14.89f, 7.55f)
                    curveToRelative(-0.34f, -0.68f, -1.45f, -0.68f, -1.79f, 0.0f)
                    lineTo(10.0f, 13.76f)
                    lineToRelative(-1.11f, -2.21f)
                    curveTo(8.72f, 11.21f, 8.38f, 11.0f, 8.0f, 11.0f)
                    horizontalLineTo(2.0f)
                    verticalLineToRelative(2.0f)
                    horizontalLineToRelative(5.38f)
                    lineToRelative(1.72f, 3.45f)
                    curveTo(9.28f, 16.79f, 9.62f, 17.0f, 10.0f, 17.0f)
                    reflectiveCurveToRelative(0.72f, -0.21f, 0.89f, -0.55f)
                    lineTo(14.0f, 10.24f)
                    lineToRelative(1.11f, 2.21f)
                    curveTo(15.28f, 12.79f, 15.62f, 13.0f, 16.0f, 13.0f)
                    horizontalLineToRelative(6.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(-5.38f)
                    lineTo(14.89f, 7.55f)
                    close()
                }
            }.also { _monitorHeart = it }
        }

    private var _moreHoriz: ImageVector? = null
    val MoreHoriz: ImageVector
        get() {
            _moreHoriz?.let { return it }
            return outlinedIcon("AppIcons.MoreHoriz") {
                iconPath {
                    moveTo(6.0f, 10.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
                    reflectiveCurveToRelative(2.0f, -0.9f, 2.0f, -2.0f)
                    reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(18.0f, 10.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
                    reflectiveCurveToRelative(2.0f, -0.9f, 2.0f, -2.0f)
                    reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(12.0f, 10.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f)
                    reflectiveCurveToRelative(2.0f, -0.9f, 2.0f, -2.0f)
                    reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                }
            }.also { _moreHoriz = it }
        }

    private var _networkCheck: ImageVector? = null
    val NetworkCheck: ImageVector
        get() {
            _networkCheck?.let { return it }
            return outlinedIcon("AppIcons.NetworkCheck") {
                iconPath {
                    moveTo(15.9f, 5.0f)
                    curveToRelative(-0.17f, 0.0f, -0.32f, 0.09f, -0.41f, 0.23f)
                    lineToRelative(-0.07f, 0.15f)
                    lineToRelative(-5.18f, 11.65f)
                    curveToRelative(-0.16f, 0.29f, -0.26f, 0.61f, -0.26f, 0.96f)
                    curveToRelative(0.0f, 1.11f, 0.9f, 2.01f, 2.01f, 2.01f)
                    curveToRelative(0.96f, 0.0f, 1.77f, -0.68f, 1.96f, -1.59f)
                    lineToRelative(0.01f, -0.03f)
                    lineTo(16.4f, 5.5f)
                    curveToRelative(0.0f, -0.28f, -0.22f, -0.5f, -0.5f, -0.5f)
                    close()
                    moveTo(1.0f, 9.0f)
                    lineToRelative(2.0f, 2.0f)
                    curveToRelative(2.88f, -2.88f, 6.79f, -4.08f, 10.53f, -3.62f)
                    lineToRelative(1.19f, -2.68f)
                    curveTo(9.89f, 3.84f, 4.74f, 5.27f, 1.0f, 9.0f)
                    close()
                    moveTo(21.0f, 11.0f)
                    lineToRelative(2.0f, -2.0f)
                    curveToRelative(-1.64f, -1.64f, -3.55f, -2.82f, -5.59f, -3.57f)
                    lineToRelative(-0.53f, 2.82f)
                    curveToRelative(1.5f, 0.62f, 2.9f, 1.53f, 4.12f, 2.75f)
                    close()
                    moveTo(17.0f, 15.0f)
                    lineToRelative(2.0f, -2.0f)
                    curveToRelative(-0.8f, -0.8f, -1.7f, -1.42f, -2.66f, -1.89f)
                    lineToRelative(-0.55f, 2.92f)
                    curveToRelative(0.42f, 0.27f, 0.83f, 0.59f, 1.21f, 0.97f)
                    close()
                    moveTo(5.0f, 13.0f)
                    lineToRelative(2.0f, 2.0f)
                    curveToRelative(1.13f, -1.13f, 2.56f, -1.79f, 4.03f, -2.0f)
                    lineToRelative(1.28f, -2.88f)
                    curveToRelative(-2.63f, -0.08f, -5.3f, 0.87f, -7.31f, 2.88f)
                    close()
                }
            }.also { _networkCheck = it }
        }

    private var _northWest: ImageVector? = null
    val NorthWest: ImageVector
        get() {
            _northWest?.let { return it }
            return outlinedIcon("AppIcons.NorthWest") {
                iconPath {
                    moveTo(5.0f, 15.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineTo(8.41f)
                    lineTo(18.59f, 20.0f)
                    lineTo(20.0f, 18.59f)
                    lineTo(8.41f, 7.0f)
                    horizontalLineTo(15.0f)
                    verticalLineTo(5.0f)
                    horizontalLineTo(5.0f)
                    verticalLineTo(15.0f)
                    close()
                }
            }.also { _northWest = it }
        }

    private var _powerSettingsNew: ImageVector? = null
    val PowerSettingsNew: ImageVector
        get() {
            _powerSettingsNew?.let { return it }
            return outlinedIcon("AppIcons.PowerSettingsNew") {
                iconPath {
                    moveTo(13.0f, 3.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(10.0f)
                    horizontalLineToRelative(2.0f)
                    lineTo(13.0f, 3.0f)
                    close()
                    moveTo(17.83f, 5.17f)
                    lineToRelative(-1.42f, 1.42f)
                    curveTo(17.99f, 7.86f, 19.0f, 9.81f, 19.0f, 12.0f)
                    curveToRelative(0.0f, 3.87f, -3.13f, 7.0f, -7.0f, 7.0f)
                    reflectiveCurveToRelative(-7.0f, -3.13f, -7.0f, -7.0f)
                    curveToRelative(0.0f, -2.19f, 1.01f, -4.14f, 2.58f, -5.42f)
                    lineTo(6.17f, 5.17f)
                    curveTo(4.23f, 6.82f, 3.0f, 9.26f, 3.0f, 12.0f)
                    curveToRelative(0.0f, 4.97f, 4.03f, 9.0f, 9.0f, 9.0f)
                    reflectiveCurveToRelative(9.0f, -4.03f, 9.0f, -9.0f)
                    curveToRelative(0.0f, -2.74f, -1.23f, -5.18f, -3.17f, -6.83f)
                    close()
                }
            }.also { _powerSettingsNew = it }
        }

    private var _public: ImageVector? = null
    val Public: ImageVector
        get() {
            _public?.let { return it }
            return outlinedIcon("AppIcons.Public") {
                iconPath {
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
        }

    private var _radar: ImageVector? = null
    val Radar: ImageVector
        get() {
            _radar?.let { return it }
            return outlinedIcon("AppIcons.Radar") {
                iconPath {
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

    private var _refresh: ImageVector? = null
    val Refresh: ImageVector
        get() {
            _refresh?.let { return it }
            return outlinedIcon("AppIcons.Refresh") {
                iconPath {
                    moveTo(17.65f, 6.35f)
                    curveTo(16.2f, 4.9f, 14.21f, 4.0f, 12.0f, 4.0f)
                    curveToRelative(-4.42f, 0.0f, -7.99f, 3.58f, -7.99f, 8.0f)
                    reflectiveCurveToRelative(3.57f, 8.0f, 7.99f, 8.0f)
                    curveToRelative(3.73f, 0.0f, 6.84f, -2.55f, 7.73f, -6.0f)
                    horizontalLineToRelative(-2.08f)
                    curveToRelative(-0.82f, 2.33f, -3.04f, 4.0f, -5.65f, 4.0f)
                    curveToRelative(-3.31f, 0.0f, -6.0f, -2.69f, -6.0f, -6.0f)
                    reflectiveCurveToRelative(2.69f, -6.0f, 6.0f, -6.0f)
                    curveToRelative(1.66f, 0.0f, 3.14f, 0.69f, 4.22f, 1.78f)
                    lineTo(13.0f, 11.0f)
                    horizontalLineToRelative(7.0f)
                    verticalLineTo(4.0f)
                    lineToRelative(-2.35f, 2.35f)
                    close()
                }
            }.also { _refresh = it }
        }

    private var _search: ImageVector? = null
    val Search: ImageVector
        get() {
            _search?.let { return it }
            return outlinedIcon("AppIcons.Search") {
                iconPath {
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
            }.also { _search = it }
        }

    private var _settings: ImageVector? = null
    val Settings: ImageVector
        get() {
            _settings?.let { return it }
            return outlinedIcon("AppIcons.Settings") {
                iconPath {
                    moveTo(19.43f, 12.98f)
                    curveToRelative(0.04f, -0.32f, 0.07f, -0.64f, 0.07f, -0.98f)
                    curveToRelative(0.0f, -0.34f, -0.03f, -0.66f, -0.07f, -0.98f)
                    lineToRelative(2.11f, -1.65f)
                    curveToRelative(0.19f, -0.15f, 0.24f, -0.42f, 0.12f, -0.64f)
                    lineToRelative(-2.0f, -3.46f)
                    curveToRelative(-0.09f, -0.16f, -0.26f, -0.25f, -0.44f, -0.25f)
                    curveToRelative(-0.06f, 0.0f, -0.12f, 0.01f, -0.17f, 0.03f)
                    lineToRelative(-2.49f, 1.0f)
                    curveToRelative(-0.52f, -0.4f, -1.08f, -0.73f, -1.69f, -0.98f)
                    lineToRelative(-0.38f, -2.65f)
                    curveTo(14.46f, 2.18f, 14.25f, 2.0f, 14.0f, 2.0f)
                    horizontalLineToRelative(-4.0f)
                    curveToRelative(-0.25f, 0.0f, -0.46f, 0.18f, -0.49f, 0.42f)
                    lineToRelative(-0.38f, 2.65f)
                    curveToRelative(-0.61f, 0.25f, -1.17f, 0.59f, -1.69f, 0.98f)
                    lineToRelative(-2.49f, -1.0f)
                    curveToRelative(-0.06f, -0.02f, -0.12f, -0.03f, -0.18f, -0.03f)
                    curveToRelative(-0.17f, 0.0f, -0.34f, 0.09f, -0.43f, 0.25f)
                    lineToRelative(-2.0f, 3.46f)
                    curveToRelative(-0.13f, 0.22f, -0.07f, 0.49f, 0.12f, 0.64f)
                    lineToRelative(2.11f, 1.65f)
                    curveToRelative(-0.04f, 0.32f, -0.07f, 0.65f, -0.07f, 0.98f)
                    curveToRelative(0.0f, 0.33f, 0.03f, 0.66f, 0.07f, 0.98f)
                    lineToRelative(-2.11f, 1.65f)
                    curveToRelative(-0.19f, 0.15f, -0.24f, 0.42f, -0.12f, 0.64f)
                    lineToRelative(2.0f, 3.46f)
                    curveToRelative(0.09f, 0.16f, 0.26f, 0.25f, 0.44f, 0.25f)
                    curveToRelative(0.06f, 0.0f, 0.12f, -0.01f, 0.17f, -0.03f)
                    lineToRelative(2.49f, -1.0f)
                    curveToRelative(0.52f, 0.4f, 1.08f, 0.73f, 1.69f, 0.98f)
                    lineToRelative(0.38f, 2.65f)
                    curveToRelative(0.03f, 0.24f, 0.24f, 0.42f, 0.49f, 0.42f)
                    horizontalLineToRelative(4.0f)
                    curveToRelative(0.25f, 0.0f, 0.46f, -0.18f, 0.49f, -0.42f)
                    lineToRelative(0.38f, -2.65f)
                    curveToRelative(0.61f, -0.25f, 1.17f, -0.59f, 1.69f, -0.98f)
                    lineToRelative(2.49f, 1.0f)
                    curveToRelative(0.06f, 0.02f, 0.12f, 0.03f, 0.18f, 0.03f)
                    curveToRelative(0.17f, 0.0f, 0.34f, -0.09f, 0.43f, -0.25f)
                    lineToRelative(2.0f, -3.46f)
                    curveToRelative(0.12f, -0.22f, 0.07f, -0.49f, -0.12f, -0.64f)
                    lineToRelative(-2.11f, -1.65f)
                    close()
                    moveTo(17.45f, 11.27f)
                    curveToRelative(0.04f, 0.31f, 0.05f, 0.52f, 0.05f, 0.73f)
                    curveToRelative(0.0f, 0.21f, -0.02f, 0.43f, -0.05f, 0.73f)
                    lineToRelative(-0.14f, 1.13f)
                    lineToRelative(0.89f, 0.7f)
                    lineToRelative(1.08f, 0.84f)
                    lineToRelative(-0.7f, 1.21f)
                    lineToRelative(-1.27f, -0.51f)
                    lineToRelative(-1.04f, -0.42f)
                    lineToRelative(-0.9f, 0.68f)
                    curveToRelative(-0.43f, 0.32f, -0.84f, 0.56f, -1.25f, 0.73f)
                    lineToRelative(-1.06f, 0.43f)
                    lineToRelative(-0.16f, 1.13f)
                    lineToRelative(-0.2f, 1.35f)
                    horizontalLineToRelative(-1.4f)
                    lineToRelative(-0.19f, -1.35f)
                    lineToRelative(-0.16f, -1.13f)
                    lineToRelative(-1.06f, -0.43f)
                    curveToRelative(-0.43f, -0.18f, -0.83f, -0.41f, -1.23f, -0.71f)
                    lineToRelative(-0.91f, -0.7f)
                    lineToRelative(-1.06f, 0.43f)
                    lineToRelative(-1.27f, 0.51f)
                    lineToRelative(-0.7f, -1.21f)
                    lineToRelative(1.08f, -0.84f)
                    lineToRelative(0.89f, -0.7f)
                    lineToRelative(-0.14f, -1.13f)
                    curveToRelative(-0.03f, -0.31f, -0.05f, -0.54f, -0.05f, -0.74f)
                    reflectiveCurveToRelative(0.02f, -0.43f, 0.05f, -0.73f)
                    lineToRelative(0.14f, -1.13f)
                    lineToRelative(-0.89f, -0.7f)
                    lineToRelative(-1.08f, -0.84f)
                    lineToRelative(0.7f, -1.21f)
                    lineToRelative(1.27f, 0.51f)
                    lineToRelative(1.04f, 0.42f)
                    lineToRelative(0.9f, -0.68f)
                    curveToRelative(0.43f, -0.32f, 0.84f, -0.56f, 1.25f, -0.73f)
                    lineToRelative(1.06f, -0.43f)
                    lineToRelative(0.16f, -1.13f)
                    lineToRelative(0.2f, -1.35f)
                    horizontalLineToRelative(1.39f)
                    lineToRelative(0.19f, 1.35f)
                    lineToRelative(0.16f, 1.13f)
                    lineToRelative(1.06f, 0.43f)
                    curveToRelative(0.43f, 0.18f, 0.83f, 0.41f, 1.23f, 0.71f)
                    lineToRelative(0.91f, 0.7f)
                    lineToRelative(1.06f, -0.43f)
                    lineToRelative(1.27f, -0.51f)
                    lineToRelative(0.7f, 1.21f)
                    lineToRelative(-1.07f, 0.85f)
                    lineToRelative(-0.89f, 0.7f)
                    lineToRelative(0.14f, 1.13f)
                    close()
                    moveTo(12.0f, 8.0f)
                    curveToRelative(-2.21f, 0.0f, -4.0f, 1.79f, -4.0f, 4.0f)
                    reflectiveCurveToRelative(1.79f, 4.0f, 4.0f, 4.0f)
                    reflectiveCurveToRelative(4.0f, -1.79f, 4.0f, -4.0f)
                    reflectiveCurveToRelative(-1.79f, -4.0f, -4.0f, -4.0f)
                    close()
                    moveTo(12.0f, 14.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, -0.9f, -2.0f, -2.0f)
                    reflectiveCurveToRelative(0.9f, -2.0f, 2.0f, -2.0f)
                    reflectiveCurveToRelative(2.0f, 0.9f, 2.0f, 2.0f)
                    reflectiveCurveToRelative(-0.9f, 2.0f, -2.0f, 2.0f)
                    close()
                }
            }.also { _settings = it }
        }

    private var _smartphone: ImageVector? = null
    val Smartphone: ImageVector
        get() {
            _smartphone?.let { return it }
            return outlinedIcon("AppIcons.Smartphone") {
                iconPath {
                    moveTo(17.0f, 1.01f)
                    lineTo(7.0f, 1.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(18.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(10.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineTo(3.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -1.99f, -2.0f, -1.99f)
                    close()
                    moveTo(17.0f, 19.0f)
                    horizontalLineTo(7.0f)
                    verticalLineTo(5.0f)
                    horizontalLineToRelative(10.0f)
                    verticalLineToRelative(14.0f)
                    close()
                }
            }.also { _smartphone = it }
        }

    private var _star: ImageVector? = null
    val Star: ImageVector
        get() {
            _star?.let { return it }
            return outlinedIcon("AppIcons.Star") {
                iconPath {
                    moveTo(12.0f, 17.27f)
                    lineTo(18.18f, 21.0f)
                    lineToRelative(-1.64f, -7.03f)
                    lineTo(22.0f, 9.24f)
                    lineToRelative(-7.19f, -0.61f)
                    lineTo(12.0f, 2.0f)
                    lineTo(9.19f, 8.63f)
                    lineTo(2.0f, 9.24f)
                    lineToRelative(5.46f, 4.73f)
                    lineTo(5.82f, 21.0f)
                    lineTo(12.0f, 17.27f)
                    close()
                }
            }.also { _star = it }
        }

    private var _starOutline: ImageVector? = null
    val StarOutline: ImageVector
        get() {
            _starOutline?.let { return it }
            return outlinedIcon("AppIcons.StarOutline") {
                iconPath {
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
            }.also { _starOutline = it }
        }

    private var _stopCircle: ImageVector? = null
    val StopCircle: ImageVector
        get() {
            _stopCircle?.let { return it }
            return outlinedIcon("AppIcons.StopCircle") {
                iconPath {
                    moveTo(12.0f, 2.0f)
                    curveTo(6.48f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
                    curveToRelative(0.0f, 5.52f, 4.48f, 10.0f, 10.0f, 10.0f)
                    reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
                    curveTo(22.0f, 6.48f, 17.52f, 2.0f, 12.0f, 2.0f)
                    close()
                    moveTo(12.0f, 20.0f)
                    curveToRelative(-4.42f, 0.0f, -8.0f, -3.58f, -8.0f, -8.0f)
                    reflectiveCurveToRelative(3.58f, -8.0f, 8.0f, -8.0f)
                    reflectiveCurveToRelative(8.0f, 3.58f, 8.0f, 8.0f)
                    reflectiveCurveTo(16.42f, 20.0f, 12.0f, 20.0f)
                    close()
                    moveTo(16.0f, 16.0f)
                    horizontalLineTo(8.0f)
                    verticalLineTo(8.0f)
                    horizontalLineToRelative(8.0f)
                    verticalLineTo(16.0f)
                    close()
                }
            }.also { _stopCircle = it }
        }

    private var _swapVert: ImageVector? = null
    val SwapVert: ImageVector
        get() {
            _swapVert?.let { return it }
            return outlinedIcon("AppIcons.SwapVert") {
                iconPath {
                    moveTo(16.0f, 17.01f)
                    lineTo(16.0f, 10.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(7.01f)
                    horizontalLineToRelative(-3.0f)
                    lineTo(15.0f, 21.0f)
                    lineToRelative(4.0f, -3.99f)
                    horizontalLineToRelative(-3.0f)
                    close()
                    moveTo(9.0f, 3.0f)
                    lineTo(5.0f, 6.99f)
                    horizontalLineToRelative(3.0f)
                    lineTo(8.0f, 14.0f)
                    horizontalLineToRelative(2.0f)
                    lineTo(10.0f, 6.99f)
                    horizontalLineToRelative(3.0f)
                    lineTo(9.0f, 3.0f)
                    close()
                    moveTo(16.0f, 17.01f)
                    lineTo(16.0f, 10.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(7.01f)
                    horizontalLineToRelative(-3.0f)
                    lineTo(15.0f, 21.0f)
                    lineToRelative(4.0f, -3.99f)
                    horizontalLineToRelative(-3.0f)
                    close()
                    moveTo(9.0f, 3.0f)
                    lineTo(5.0f, 6.99f)
                    horizontalLineToRelative(3.0f)
                    lineTo(8.0f, 14.0f)
                    horizontalLineToRelative(2.0f)
                    lineTo(10.0f, 6.99f)
                    horizontalLineToRelative(3.0f)
                    lineTo(9.0f, 3.0f)
                    close()
                }
            }.also { _swapVert = it }
        }

    private var _sync: ImageVector? = null
    val Sync: ImageVector
        get() {
            _sync?.let { return it }
            return outlinedIcon("AppIcons.Sync") {
                iconPath {
                    moveTo(12.0f, 4.0f)
                    lineTo(12.0f, 1.0f)
                    lineTo(8.0f, 5.0f)
                    lineToRelative(4.0f, 4.0f)
                    lineTo(12.0f, 6.0f)
                    curveToRelative(3.31f, 0.0f, 6.0f, 2.69f, 6.0f, 6.0f)
                    curveToRelative(0.0f, 1.01f, -0.25f, 1.97f, -0.7f, 2.8f)
                    lineToRelative(1.46f, 1.46f)
                    curveTo(19.54f, 15.03f, 20.0f, 13.57f, 20.0f, 12.0f)
                    curveToRelative(0.0f, -4.42f, -3.58f, -8.0f, -8.0f, -8.0f)
                    close()
                    moveTo(12.0f, 18.0f)
                    curveToRelative(-3.31f, 0.0f, -6.0f, -2.69f, -6.0f, -6.0f)
                    curveToRelative(0.0f, -1.01f, 0.25f, -1.97f, 0.7f, -2.8f)
                    lineTo(5.24f, 7.74f)
                    curveTo(4.46f, 8.97f, 4.0f, 10.43f, 4.0f, 12.0f)
                    curveToRelative(0.0f, 4.42f, 3.58f, 8.0f, 8.0f, 8.0f)
                    verticalLineToRelative(3.0f)
                    lineToRelative(4.0f, -4.0f)
                    lineToRelative(-4.0f, -4.0f)
                    verticalLineToRelative(3.0f)
                    close()
                }
            }.also { _sync = it }
        }

    private var _systemUpdateAlt: ImageVector? = null
    val SystemUpdateAlt: ImageVector
        get() {
            _systemUpdateAlt?.let { return it }
            return outlinedIcon("AppIcons.SystemUpdateAlt") {
                iconPath {
                    moveTo(12.0f, 16.0f)
                    lineToRelative(4.0f, -4.0f)
                    horizontalLineToRelative(-3.0f)
                    lineTo(13.0f, 3.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(9.0f)
                    lineTo(8.0f, 12.0f)
                    lineToRelative(4.0f, 4.0f)
                    close()
                    moveTo(21.0f, 3.0f)
                    horizontalLineToRelative(-6.0f)
                    verticalLineToRelative(1.99f)
                    horizontalLineToRelative(6.0f)
                    verticalLineToRelative(14.03f)
                    lineTo(3.0f, 19.02f)
                    lineTo(3.0f, 4.99f)
                    horizontalLineToRelative(6.0f)
                    lineTo(9.0f, 3.0f)
                    lineTo(3.0f, 3.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(14.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(18.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    lineTo(23.0f, 5.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(12.0f, 16.0f)
                    lineToRelative(4.0f, -4.0f)
                    horizontalLineToRelative(-3.0f)
                    lineTo(13.0f, 3.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(9.0f)
                    lineTo(8.0f, 12.0f)
                    lineToRelative(4.0f, 4.0f)
                    close()
                    moveTo(21.0f, 3.0f)
                    horizontalLineToRelative(-6.0f)
                    verticalLineToRelative(1.99f)
                    horizontalLineToRelative(6.0f)
                    verticalLineToRelative(14.03f)
                    lineTo(3.0f, 19.02f)
                    lineTo(3.0f, 4.99f)
                    horizontalLineToRelative(6.0f)
                    lineTo(9.0f, 3.0f)
                    lineTo(3.0f, 3.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(14.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(18.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    lineTo(23.0f, 5.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                }
            }.also { _systemUpdateAlt = it }
        }

    private var _visibility: ImageVector? = null
    val Visibility: ImageVector
        get() {
            _visibility?.let { return it }
            return outlinedIcon("AppIcons.Visibility") {
                iconPath {
                    moveTo(12.0f, 6.0f)
                    curveToRelative(3.79f, 0.0f, 7.17f, 2.13f, 8.82f, 5.5f)
                    curveTo(19.17f, 14.87f, 15.79f, 17.0f, 12.0f, 17.0f)
                    reflectiveCurveToRelative(-7.17f, -2.13f, -8.82f, -5.5f)
                    curveTo(4.83f, 8.13f, 8.21f, 6.0f, 12.0f, 6.0f)
                    moveToRelative(0.0f, -2.0f)
                    curveTo(7.0f, 4.0f, 2.73f, 7.11f, 1.0f, 11.5f)
                    curveTo(2.73f, 15.89f, 7.0f, 19.0f, 12.0f, 19.0f)
                    reflectiveCurveToRelative(9.27f, -3.11f, 11.0f, -7.5f)
                    curveTo(21.27f, 7.11f, 17.0f, 4.0f, 12.0f, 4.0f)
                    close()
                    moveTo(12.0f, 9.0f)
                    curveToRelative(1.38f, 0.0f, 2.5f, 1.12f, 2.5f, 2.5f)
                    reflectiveCurveTo(13.38f, 14.0f, 12.0f, 14.0f)
                    reflectiveCurveToRelative(-2.5f, -1.12f, -2.5f, -2.5f)
                    reflectiveCurveTo(10.62f, 9.0f, 12.0f, 9.0f)
                    moveToRelative(0.0f, -2.0f)
                    curveToRelative(-2.48f, 0.0f, -4.5f, 2.02f, -4.5f, 4.5f)
                    reflectiveCurveTo(9.52f, 16.0f, 12.0f, 16.0f)
                    reflectiveCurveToRelative(4.5f, -2.02f, 4.5f, -4.5f)
                    reflectiveCurveTo(14.48f, 7.0f, 12.0f, 7.0f)
                    close()
                }
            }.also { _visibility = it }
        }

    private var _visibilityOff: ImageVector? = null
    val VisibilityOff: ImageVector
        get() {
            _visibilityOff?.let { return it }
            return outlinedIcon("AppIcons.VisibilityOff") {
                iconPath {
                    moveTo(12.0f, 6.0f)
                    curveToRelative(3.79f, 0.0f, 7.17f, 2.13f, 8.82f, 5.5f)
                    curveToRelative(-0.59f, 1.22f, -1.42f, 2.27f, -2.41f, 3.12f)
                    lineToRelative(1.41f, 1.41f)
                    curveToRelative(1.39f, -1.23f, 2.49f, -2.77f, 3.18f, -4.53f)
                    curveTo(21.27f, 7.11f, 17.0f, 4.0f, 12.0f, 4.0f)
                    curveToRelative(-1.27f, 0.0f, -2.49f, 0.2f, -3.64f, 0.57f)
                    lineToRelative(1.65f, 1.65f)
                    curveTo(10.66f, 6.09f, 11.32f, 6.0f, 12.0f, 6.0f)
                    close()
                    moveTo(10.93f, 7.14f)
                    lineTo(13.0f, 9.21f)
                    curveToRelative(0.57f, 0.25f, 1.03f, 0.71f, 1.28f, 1.28f)
                    lineToRelative(2.07f, 2.07f)
                    curveToRelative(0.08f, -0.34f, 0.14f, -0.7f, 0.14f, -1.07f)
                    curveTo(16.5f, 9.01f, 14.48f, 7.0f, 12.0f, 7.0f)
                    curveToRelative(-0.37f, 0.0f, -0.72f, 0.05f, -1.07f, 0.14f)
                    close()
                    moveTo(2.01f, 3.87f)
                    lineToRelative(2.68f, 2.68f)
                    curveTo(3.06f, 7.83f, 1.77f, 9.53f, 1.0f, 11.5f)
                    curveTo(2.73f, 15.89f, 7.0f, 19.0f, 12.0f, 19.0f)
                    curveToRelative(1.52f, 0.0f, 2.98f, -0.29f, 4.32f, -0.82f)
                    lineToRelative(3.42f, 3.42f)
                    lineToRelative(1.41f, -1.41f)
                    lineTo(3.42f, 2.45f)
                    lineTo(2.01f, 3.87f)
                    close()
                    moveTo(9.51f, 11.37f)
                    lineToRelative(2.61f, 2.61f)
                    curveToRelative(-0.04f, 0.01f, -0.08f, 0.02f, -0.12f, 0.02f)
                    curveToRelative(-1.38f, 0.0f, -2.5f, -1.12f, -2.5f, -2.5f)
                    curveToRelative(0.0f, -0.05f, 0.01f, -0.08f, 0.01f, -0.13f)
                    close()
                    moveTo(6.11f, 7.97f)
                    lineToRelative(1.75f, 1.75f)
                    curveToRelative(-0.23f, 0.55f, -0.36f, 1.15f, -0.36f, 1.78f)
                    curveToRelative(0.0f, 2.48f, 2.02f, 4.5f, 4.5f, 4.5f)
                    curveToRelative(0.63f, 0.0f, 1.23f, -0.13f, 1.77f, -0.36f)
                    lineToRelative(0.98f, 0.98f)
                    curveToRelative(-0.88f, 0.24f, -1.8f, 0.38f, -2.75f, 0.38f)
                    curveToRelative(-3.79f, 0.0f, -7.17f, -2.13f, -8.82f, -5.5f)
                    curveToRelative(0.7f, -1.43f, 1.72f, -2.61f, 2.93f, -3.53f)
                    close()
                }
            }.also { _visibilityOff = it }
        }

    internal val allIcons: Map<String, ImageVector>
        get() = mapOf(
            "ArrowBackIos" to ArrowBackIos,
            "ArrowForward" to ArrowForward,
            "ArrowForwardIos" to ArrowForwardIos,
            "OpenInNew" to OpenInNew,
            "Add" to Add,
            "BookmarkBorder" to BookmarkBorder,
            "Casino" to Casino,
            "Check" to Check,
            "ChevronRight" to ChevronRight,
            "CleaningServices" to CleaningServices,
            "Close" to Close,
            "ContentCopy" to ContentCopy,
            "ContentPaste" to ContentPaste,
            "Cookie" to Cookie,
            "DeleteOutline" to DeleteOutline,
            "Download" to Download,
            "Edit" to Edit,
            "ErrorOutline" to ErrorOutline,
            "FileDownload" to FileDownload,
            "FileUpload" to FileUpload,
            "FolderOpen" to FolderOpen,
            "GppMaybe" to GppMaybe,
            "History" to History,
            "Home" to Home,
            "Key" to Key,
            "KeyboardArrowDown" to KeyboardArrowDown,
            "Layers" to Layers,
            "LibraryAdd" to LibraryAdd,
            "Lock" to Lock,
            "MonitorHeart" to MonitorHeart,
            "MoreHoriz" to MoreHoriz,
            "NetworkCheck" to NetworkCheck,
            "NorthWest" to NorthWest,
            "PowerSettingsNew" to PowerSettingsNew,
            "Public" to Public,
            "Radar" to Radar,
            "Refresh" to Refresh,
            "Search" to Search,
            "Settings" to Settings,
            "Smartphone" to Smartphone,
            "Star" to Star,
            "StarOutline" to StarOutline,
            "StopCircle" to StopCircle,
            "SwapVert" to SwapVert,
            "Sync" to Sync,
            "SystemUpdateAlt" to SystemUpdateAlt,
            "Visibility" to Visibility,
            "VisibilityOff" to VisibilityOff
        )
}
