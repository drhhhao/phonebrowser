package com.phonebrowser.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.LocaleCatalog
import com.phonebrowser.app.data.model.ProxyBindingMode
import com.phonebrowser.app.data.model.SearchEngine
import com.phonebrowser.app.data.model.WorkspaceContainerState
import com.phonebrowser.app.ui.theme.Alabaster
import com.phonebrowser.app.ui.theme.AppIcons
import com.phonebrowser.app.ui.theme.AtelierMonoFamily
import com.phonebrowser.app.ui.theme.AtelierSansFamily
import com.phonebrowser.app.ui.theme.AtelierSerifFamily
import com.phonebrowser.app.ui.theme.CrosshairInk
import com.phonebrowser.app.ui.theme.DiamondEmerald
import com.phonebrowser.app.ui.theme.DiamondEmeraldSoft
import com.phonebrowser.app.ui.theme.DiamondEmeraldText
import com.phonebrowser.app.ui.theme.DiamondRose
import com.phonebrowser.app.ui.theme.DiamondRoseBorder
import com.phonebrowser.app.ui.theme.DiamondRoseSoft
import com.phonebrowser.app.ui.theme.InkPrimary
import com.phonebrowser.app.ui.theme.InkSecondary
import com.phonebrowser.app.ui.theme.InkTertiary
import com.phonebrowser.app.ui.theme.PaperWhite
import com.phonebrowser.app.ui.theme.SwissLine
import com.phonebrowser.app.ui.theme.VertexSky
import com.phonebrowser.app.ui.theme.VertexSkySoft
import com.phonebrowser.app.ui.theme.WarmSand
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class VertexSheetOption<T>(
    val value: T,
    val title: String,
    val subtitle: String? = null,
    val badge: String? = null,
    val countryCode: String? = null,
    val searchKeywords: String = ""
)

fun SearchEngine.domainHint(): String = when (this) {
    SearchEngine.GOOGLE -> "google.com"
    SearchEngine.BING -> "bing.com"
    SearchEngine.DUCKDUCKGO -> "duckduckgo.com"
    SearchEngine.YAHOO -> "search.yahoo.com"
    SearchEngine.YANDEX -> "yandex.com"
    SearchEngine.BAIDU -> "baidu.com"
}

/**
 * Custom recognizable brand badge for every supported SearchEngine.
 */
@Composable
fun SearchEngineBrandIcon(
    engine: SearchEngine,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val cornerRadius = if (size >= 30.dp) 10.dp else 6.dp
    val shape = RoundedCornerShape(cornerRadius)
    val bgColor = when (engine) {
        SearchEngine.GOOGLE -> PaperWhite
        SearchEngine.BING -> Color(0xFFEEF8F7)
        SearchEngine.DUCKDUCKGO -> Color(0xFFDE5833)
        SearchEngine.YAHOO -> Color(0xFF6001D2)
        SearchEngine.YANDEX -> Color(0xFFFC3F1D)
        SearchEngine.BAIDU -> Color(0xFFEEF3FF)
    }
    val borderColor = when (engine) {
        SearchEngine.GOOGLE -> SwissLine
        SearchEngine.BING -> Color(0xFFCDE8E4)
        SearchEngine.DUCKDUCKGO -> Color(0xFFC84927)
        SearchEngine.YAHOO -> Color(0xFF4F01AD)
        SearchEngine.YANDEX -> Color(0xFFDF3214)
        SearchEngine.BAIDU -> Color(0xFFD3E0FF)
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(size * 0.19f)) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f

            when (engine) {
                SearchEngine.GOOGLE -> {
                    val strokeW = w * 0.21f
                    val inset = strokeW / 2f
                    val arcSize = Size(w - strokeW, h - strokeW)
                    val topLeft = Offset(inset, inset)
                    // Top red
                    drawArc(
                        color = Color(0xFFEA4335),
                        startAngle = 205f,
                        sweepAngle = 115f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                    )
                    // Left yellow
                    drawArc(
                        color = Color(0xFFFBBC05),
                        startAngle = 145f,
                        sweepAngle = 62f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                    )
                    // Bottom green
                    drawArc(
                        color = Color(0xFF34A853),
                        startAngle = 44f,
                        sweepAngle = 104f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                    )
                    // Right blue arc
                    drawArc(
                        color = Color(0xFF4285F4),
                        startAngle = -6f,
                        sweepAngle = 54f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                    )
                    // Horizontal crossbar of 'G'
                    drawLine(
                        color = Color(0xFF4285F4),
                        start = Offset(cx + w * 0.02f, cy + strokeW * 0.08f),
                        end = Offset(w - inset * 0.45f, cy + strokeW * 0.08f),
                        strokeWidth = strokeW * 0.94f,
                        cap = StrokeCap.Butt
                    )
                }

                SearchEngine.BING -> {
                    val leftRibbon = Path().apply {
                        moveTo(w * 0.20f, h * 0.06f)
                        lineTo(w * 0.44f, h * 0.20f)
                        lineTo(w * 0.44f, h * 0.72f)
                        lineTo(w * 0.20f, h * 0.88f)
                        close()
                    }
                    val upperWing = Path().apply {
                        moveTo(w * 0.48f, h * 0.37f)
                        lineTo(w * 0.86f, h * 0.51f)
                        lineTo(w * 0.72f, h * 0.68f)
                        lineTo(w * 0.46f, h * 0.55f)
                        close()
                    }
                    val bottomHook = Path().apply {
                        moveTo(w * 0.20f, h * 0.88f)
                        lineTo(w * 0.72f, h * 0.68f)
                        lineTo(w * 0.86f, h * 0.51f)
                        lineTo(w * 0.86f, h * 0.71f)
                        lineTo(w * 0.44f, h * 0.96f)
                        close()
                    }
                    drawPath(leftRibbon, Color(0xFF008373))
                    drawPath(upperWing, Color(0xFF00B4D8))
                    drawPath(bottomHook, Color(0xFF0078D4))
                }

                SearchEngine.DUCKDUCKGO -> {
                    // Duck white head & neck
                    drawCircle(
                        color = PaperWhite,
                        radius = w * 0.28f,
                        center = Offset(cx - w * 0.06f, h * 0.36f)
                    )
                    drawRoundRect(
                        color = PaperWhite,
                        topLeft = Offset(cx - w * 0.28f, h * 0.38f),
                        size = Size(w * 0.42f, h * 0.50f),
                        cornerRadius = CornerRadius(w * 0.16f, w * 0.16f)
                    )
                    // Golden orange-yellow beak
                    val beak = Path().apply {
                        moveTo(cx + w * 0.10f, h * 0.34f)
                        lineTo(w * 0.90f, h * 0.40f)
                        lineTo(w * 0.84f, h * 0.51f)
                        lineTo(cx + w * 0.08f, h * 0.48f)
                        close()
                    }
                    drawPath(beak, Color(0xFFFCD34D))
                    // Eye
                    drawCircle(
                        color = Color(0xFF1E293B),
                        radius = w * 0.055f,
                        center = Offset(cx + w * 0.04f, h * 0.31f)
                    )
                    // Green bowtie
                    val bowLeft = Path().apply {
                        moveTo(cx - w * 0.08f, h * 0.78f)
                        lineTo(cx - w * 0.24f, h * 0.70f)
                        lineTo(cx - w * 0.24f, h * 0.86f)
                        close()
                    }
                    val bowRight = Path().apply {
                        moveTo(cx - w * 0.08f, h * 0.78f)
                        lineTo(cx + w * 0.08f, h * 0.70f)
                        lineTo(cx + w * 0.08f, h * 0.86f)
                        close()
                    }
                    drawPath(bowLeft, Color(0xFF22C55E))
                    drawPath(bowRight, Color(0xFF22C55E))
                }

                SearchEngine.YAHOO -> {
                    rotate(degrees = -8f, pivot = Offset(cx, cy)) {
                        val strokeW = w * 0.15f
                        // Left arm of 'y'
                        drawLine(
                            color = PaperWhite,
                            start = Offset(w * 0.12f, h * 0.24f),
                            end = Offset(w * 0.36f, h * 0.64f),
                            strokeWidth = strokeW,
                            cap = StrokeCap.Round
                        )
                        // Right arm + descender of 'y'
                        drawLine(
                            color = PaperWhite,
                            start = Offset(w * 0.58f, h * 0.24f),
                            end = Offset(w * 0.24f, h * 0.90f),
                            strokeWidth = strokeW,
                            cap = StrokeCap.Round
                        )
                        // Exclamation mark '!'
                        drawLine(
                            color = PaperWhite,
                            start = Offset(w * 0.79f, h * 0.18f),
                            end = Offset(w * 0.75f, h * 0.58f),
                            strokeWidth = strokeW * 0.95f,
                            cap = StrokeCap.Round
                        )
                        drawCircle(
                            color = PaperWhite,
                            radius = strokeW * 0.56f,
                            center = Offset(w * 0.73f, h * 0.78f)
                        )
                    }
                }

                SearchEngine.YANDEX -> {
                    val strokeW = w * 0.15f
                    // Right vertical spine
                    drawLine(
                        color = PaperWhite,
                        start = Offset(w * 0.67f, h * 0.13f),
                        end = Offset(w * 0.67f, h * 0.87f),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                    // Upper bowl of 'Я'
                    val loop = Path().apply {
                        moveTo(w * 0.67f, h * 0.13f)
                        lineTo(w * 0.42f, h * 0.13f)
                        cubicTo(
                            w * 0.18f, h * 0.13f,
                            w * 0.18f, h * 0.53f,
                            w * 0.42f, h * 0.53f
                        )
                        lineTo(w * 0.67f, h * 0.53f)
                    }
                    drawPath(loop, PaperWhite, style = Stroke(width = strokeW, cap = StrokeCap.Round))
                    // Left diagonal leg of 'Я'
                    drawLine(
                        color = PaperWhite,
                        start = Offset(w * 0.46f, h * 0.54f),
                        end = Offset(w * 0.22f, h * 0.87f),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                }

                SearchEngine.BAIDU -> {
                    val pawBlue = Color(0xFF2932E1)
                    // 4 oval toe pads
                    drawOval(pawBlue, Offset(w * 0.08f, h * 0.25f), Size(w * 0.18f, h * 0.24f))
                    drawOval(pawBlue, Offset(w * 0.29f, h * 0.09f), Size(w * 0.19f, h * 0.25f))
                    drawOval(pawBlue, Offset(w * 0.52f, h * 0.09f), Size(w * 0.19f, h * 0.25f))
                    drawOval(pawBlue, Offset(w * 0.74f, h * 0.25f), Size(w * 0.18f, h * 0.24f))
                    // Main rounded bear palm
                    val palm = Path().apply {
                        moveTo(cx, h * 0.42f)
                        cubicTo(w * 0.76f, h * 0.42f, w * 0.86f, h * 0.62f, w * 0.82f, h * 0.78f)
                        cubicTo(w * 0.78f, h * 0.90f, w * 0.62f, h * 0.92f, cx, h * 0.87f)
                        cubicTo(w * 0.38f, h * 0.92f, w * 0.22f, h * 0.90f, w * 0.18f, h * 0.78f)
                        cubicTo(w * 0.14f, h * 0.62f, w * 0.24f, h * 0.42f, cx, h * 0.42f)
                        close()
                    }
                    drawPath(palm, pawBlue)
                }
            }
        }
    }
}

/**
 * Shared Atelier Vertex bottom drawer container with animated expandable drag handle,
 * editorial serif header, crosshair hairline rule, and adaptive scrim.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VertexBottomSheetContainer(
    title: String,
    countBadge: String? = null,
    onDismiss: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    headerLeading: (@Composable () -> Unit)? = null,
    headerSubtitle: String? = null,
    subtitleMonospace: Boolean = true,
    headerTrailing: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.(dismissAnimated: (() -> Unit) -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    var handleTouched by remember { mutableStateOf(false) }
    val isDragging = handleTouched || sheetState.targetValue != sheetState.currentValue

    val handleWidth by animateDpAsState(
        targetValue = if (isDragging) 52.dp else 38.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "drawerHandleWidth"
    )
    val handleColor by animateColorAsState(
        targetValue = if (isDragging) Color(0xFF9E9E9A) else Color(0xFFDCDCD8),
        animationSpec = tween(140),
        label = "drawerHandleColor"
    )

    val dismissAnimated: (() -> Unit) -> Unit = { afterHide ->
        scope.launch {
            runCatching { sheetState.hide() }
            afterHide()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PaperWhite,
        scrimColor = Color(0x5C171717),
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val anyDown = event.changes.any { it.pressed }
                                if (handleTouched != anyDown) {
                                    handleTouched = anyDown
                                }
                            }
                        }
                    }
                    .padding(top = 11.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(handleWidth)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(handleColor)
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 4.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (headerLeading != null) {
                        headerLeading()
                    }
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = title,
                                fontFamily = AtelierSerifFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 19.sp,
                                color = InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (!countBadge.isNullOrBlank()) {
                                Surface(
                                    color = Alabaster,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, SwissLine)
                                ) {
                                    Text(
                                        text = countBadge,
                                        color = InkTertiary,
                                        fontFamily = AtelierMonoFamily,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        if (!headerSubtitle.isNullOrBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = headerSubtitle,
                                color = InkTertiary,
                                fontFamily = if (subtitleMonospace) AtelierMonoFamily else AtelierSansFamily,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    headerTrailing?.invoke(this)
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Alabaster)
                            .border(1.dp, SwissLine, CircleShape)
                            .springClickable { dismissAnimated(onDismiss) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.Close,
                            contentDescription = "关闭",
                            tint = InkSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            content(dismissAnimated)
        }
    }
}

/**
 * Hairline divider with subtle Atelier architectural `+` crosshairs at both edges.
 */
@Composable
fun DrawerCrosshairDivider(modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
    ) {
        val w = size.width
        val cy = size.height / 2f
        val stroke = 1.dp.toPx()
        drawLine(SwissLine, Offset(0f, cy), Offset(w, cy), strokeWidth = stroke)
        val arm = 3.5.dp.toPx()
        listOf(18.dp.toPx(), w - 18.dp.toPx()).forEach { cx ->
            drawLine(CrosshairInk, Offset(cx - arm, cy), Offset(cx + arm, cy), stroke)
            drawLine(CrosshairInk, Offset(cx, cy - arm), Offset(cx, cy + arm), stroke)
        }
    }
}

/**
 * Atelier search input with animated VertexSky focus rim, outer halo, hit counter pill, and clear button.
 */
@Composable
fun VertexSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    matchCount: Int? = null,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val active = focused || query.isNotBlank()

    val fillColor by animateColorAsState(
        targetValue = if (active) PaperWhite else WarmSand,
        animationSpec = tween(150),
        label = "searchFill"
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) VertexSky else SwissLine,
        animationSpec = tween(150),
        label = "searchBorder"
    )
    val haloColor by animateColorAsState(
        targetValue = if (active) Color(0x1E2563EB) else Color.Transparent,
        animationSpec = tween(150),
        label = "searchHalo"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .border(3.dp, haloColor, RoundedCornerShape(15.dp))
            .padding(2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(fillColor)
                .border(if (active) 1.25.dp else 1.dp, borderColor, RoundedCornerShape(13.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = AppIcons.Search,
                contentDescription = null,
                tint = if (active) VertexSky else InkTertiary,
                modifier = Modifier.size(17.dp)
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        color = InkTertiary,
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = InkPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    cursorBrush = SolidColor(VertexSky),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focused = it.isFocused }
                )
            }

            AnimatedVisibility(
                visible = query.isNotBlank() && matchCount != null,
                enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.85f),
                exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.85f)
            ) {
                Surface(
                    color = VertexSkySoft,
                    shape = CircleShape
                ) {
                    Text(
                        text = "命中 ${matchCount ?: 0}",
                        color = VertexSky,
                        fontFamily = AtelierMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = query.isNotEmpty(),
                enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.8f),
                exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.8f)
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Alabaster)
                        .border(1.dp, SwissLine, CircleShape)
                        .clickable { onQueryChange("") },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = "清空",
                        tint = InkSecondary,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}

/**
 * Highlights all case-insensitive occurrences of [query] with Atelier VertexSky tint.
 */
fun buildHighlightedText(text: String, query: String): AnnotatedString {
    val q = query.trim()
    if (q.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        val lowerText = text.lowercase()
        val lowerQ = q.lowercase()
        var start = 0
        while (start < lowerText.length) {
            val idx = lowerText.indexOf(lowerQ, startIndex = start)
            if (idx < 0) break
            addStyle(
                style = SpanStyle(
                    background = Color(0x242563EB),
                    color = Color(0xFF1D4ED8),
                    fontWeight = FontWeight.SemiBold
                ),
                start = idx,
                end = idx + q.length
            )
            start = idx + q.length.coerceAtLeast(1)
        }
    }
}

@Composable
private fun FilterPillRow(
    categories: List<String>,
    selectedCategory: String,
    onSelectCategory: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        categories.forEach { cat ->
            val active = cat == selectedCategory
            val bg by animateColorAsState(
                targetValue = if (active) InkPrimary else Alabaster,
                animationSpec = tween(160),
                label = "catPillBg"
            )
            val border by animateColorAsState(
                targetValue = if (active) InkPrimary else SwissLine,
                animationSpec = tween(160),
                label = "catPillBorder"
            )
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(bg)
                    .border(1.dp, border, CircleShape)
                    .springClickable(haptic = true) { onSelectCategory(cat) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = cat,
                    color = if (active) PaperWhite else InkSecondary,
                    fontSize = 12.5.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                )
                if (active) {
                    Text(
                        text = "·",
                        color = PaperWhite,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun VertexSheetOptionCard(
    title: AnnotatedString,
    subtitle: AnnotatedString? = null,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
    priorityIndex: Int? = null,
    multiSelectAddMode: Boolean = false,
    leading: (@Composable () -> Unit)? = null
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) Color(0xFFFBFAF8) else PaperWhite,
        animationSpec = tween(160),
        label = "optBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) InkPrimary else SwissLine,
        animationSpec = tween(160),
        label = "optBorder"
    )
    val checkScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0.6f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 480f),
        label = "checkScale"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(if (selected) 1.25.dp else 1.dp, borderColor, RoundedCornerShape(14.dp))
            .springClickable(pressedScale = 0.985f, haptic = true, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        if (leading != null) {
            leading()
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = InkPrimary,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null && subtitle.text.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = InkTertiary,
                    fontFamily = AtelierMonoFamily,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (!badge.isNullOrBlank()) {
            Surface(
                color = if (selected) VertexSkySoft else Alabaster,
                shape = RoundedCornerShape(7.dp),
                border = BorderStroke(1.dp, if (selected) Color(0x332563EB) else SwissLine)
            ) {
                Text(
                    text = badge,
                    color = if (selected) VertexSky else InkSecondary,
                    fontFamily = AtelierMonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
        }

        if (priorityIndex != null && selected) {
            Surface(
                color = InkPrimary,
                shape = CircleShape,
                modifier = Modifier.graphicsLayer {
                    scaleX = checkScale
                    scaleY = checkScale
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "#$priorityIndex",
                        color = PaperWhite,
                        fontFamily = AtelierMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        imageVector = AppIcons.Check,
                        contentDescription = null,
                        tint = PaperWhite,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        } else if (selected) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer {
                        scaleX = checkScale
                        scaleY = checkScale
                    }
                    .clip(CircleShape)
                    .background(InkPrimary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Check,
                    contentDescription = null,
                    tint = PaperWhite,
                    modifier = Modifier.size(13.dp)
                )
            }
        } else if (multiSelectAddMode) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Alabaster)
                    .border(1.dp, SwissLine, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Add,
                    contentDescription = "添加",
                    tint = InkSecondary,
                    modifier = Modifier.size(13.dp)
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .border(1.2.dp, SwissLine, CircleShape)
            )
        }
    }
}

@Composable
private fun DrawerSectionHeader(left: String, right: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = left,
            color = InkTertiary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium
        )
        if (!right.isNullOrBlank()) {
            Text(
                text = right,
                color = InkTertiary,
                fontFamily = AtelierMonoFamily,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun DrawerFooterBar(
    hint: String,
    rightActionLabel: String? = null,
    onRightAction: (() -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        InsetDivider(startIndent = 0.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DiamondDot(color = VertexSky, size = 5.dp)
                Text(
                    text = hint,
                    color = InkTertiary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!rightActionLabel.isNullOrBlank()) {
                Text(
                    text = rightActionLabel,
                    color = if (onRightAction != null) VertexSky else InkTertiary,
                    fontFamily = AtelierMonoFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = if (onRightAction != null) {
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onRightAction)
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    } else Modifier
                )
            }
        }
    }
}

/**
 * Generic bottom drawer option selector supporting adaptive height and automatic search for >=6 options.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> VertexOptionPickerSheet(
    title: String,
    options: List<VertexSheetOption<T>>,
    selectedValue: T?,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    searchable: Boolean = options.size >= 6,
    searchPlaceholder: String = "搜索选项",
    footerHint: String = "点选即生效",
    footerRightLabel: String? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var query by remember { mutableStateOf("") }
    var pendingSelected by remember(selectedValue) { mutableStateOf(selectedValue) }

    val filtered = remember(options, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) options
        else options.filter { opt ->
            opt.title.lowercase().contains(q) ||
                (opt.subtitle?.lowercase()?.contains(q) == true) ||
                (opt.badge?.lowercase()?.contains(q) == true) ||
                opt.searchKeywords.lowercase().contains(q)
        }
    }

    VertexBottomSheetContainer(
        title = title,
        countBadge = options.size.toString(),
        onDismiss = onDismiss,
        sheetState = sheetState
    ) { dismissAnimated ->
        if (searchable) {
            VertexSearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = searchPlaceholder,
                matchCount = if (query.isNotBlank()) filtered.size else null,
                modifier = Modifier.padding(horizontal = 18.dp)
            )
            Spacer(Modifier.height(6.dp))
        }
        DrawerCrosshairDivider()

        val listModifier = if (searchable) {
            Modifier.fillMaxWidth().fillMaxHeight(0.68f)
        } else {
            Modifier.fillMaxWidth().heightIn(max = 420.dp)
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = listModifier.padding(vertical = 36.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("未找到匹配选项", color = InkTertiary, fontSize = 13.5.sp)
            }
        } else {
            LazyColumn(
                modifier = listModifier,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = filtered,
                    key = { it.value.toString() + "::" + it.title }
                ) { opt ->
                    val isSelected = pendingSelected == opt.value
                    VertexSheetOptionCard(
                        title = buildHighlightedText(opt.title, query),
                        subtitle = opt.subtitle?.let { buildHighlightedText(it, query) },
                        badge = opt.badge,
                        selected = isSelected,
                        leading = opt.countryCode?.let { cc ->
                            { CountryFlagBadge(countryCode = cc, size = 36.dp) }
                        },
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(160),
                            placementSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                            fadeOutSpec = tween(120)
                        ),
                        onClick = {
                            if (pendingSelected != opt.value || options.size <= 1) {
                                pendingSelected = opt.value
                            }
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            scope.launch {
                                delay(130)
                                onSelect(opt.value)
                                dismissAnimated(onDismiss)
                            }
                        }
                    )
                }
            }
        }

        DrawerFooterBar(
            hint = footerHint,
            rightActionLabel = if (query.isNotBlank()) "清空筛选" else footerRightLabel,
            onRightAction = if (query.isNotBlank()) {
                { query = "" }
            } else null
        )
    }
}

/**
 * Search Engine bottom drawer featuring recognizable brand icons & domain hints.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchEnginePickerSheet(
    selectedEngine: SearchEngine,
    onSelect: (SearchEngine) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var pendingEngine by remember(selectedEngine) { mutableStateOf(selectedEngine) }

    VertexBottomSheetContainer(
        title = "搜索引擎",
        countBadge = SearchEngine.entries.size.toString(),
        onDismiss = onDismiss,
        sheetState = sheetState
    ) { dismissAnimated ->
        DrawerCrosshairDivider()
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(SearchEngine.entries, key = { it.name }) { engine ->
                val isSelected = pendingEngine == engine
                VertexSheetOptionCard(
                    title = AnnotatedString(engine.label),
                    subtitle = AnnotatedString(engine.domainHint()),
                    selected = isSelected,
                    leading = { SearchEngineBrandIcon(engine = engine, size = 36.dp) },
                    modifier = Modifier.animateItem(
                        fadeInSpec = tween(160),
                        placementSpec = spring(dampingRatio = 0.85f, stiffness = 420f)
                    ),
                    onClick = {
                        pendingEngine = engine
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        scope.launch {
                            delay(130)
                            onSelect(engine)
                            dismissAnimated(onDismiss)
                        }
                    }
                )
            }
        }
        DrawerFooterBar(
            hint = "默认新标签页引擎",
            rightActionLabel = "点选收起"
        )
    }
}

/**
 * Searchable IANA Timezone drawer with continent pills, flag badges, live UTC offsets, and same-offset recommendations.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimezonePickerSheet(
    selectedTimezoneId: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var query by remember { mutableStateOf("") }
    var selectedRegion by remember { mutableStateOf("常用") }
    var pendingId by remember(selectedTimezoneId) { mutableStateOf(selectedTimezoneId) }

    val categories = remember { listOf("常用") + LocaleCatalog.regions }
    val matched = remember(query, selectedRegion) {
        LocaleCatalog.searchTimezones(query, selectedRegion)
    }
    val sameOffsetRecs = remember(query, matched) {
        if (query.isNotBlank()) LocaleCatalog.sameRegionOffsetRecommendations(matched) else emptyList()
    }

    VertexBottomSheetContainer(
        title = "选择时区",
        countBadge = LocaleCatalog.timezones.size.toString(),
        onDismiss = onDismiss,
        sheetState = sheetState
    ) { dismissAnimated ->
        VertexSearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = "搜城市、国家、IANA 或 UTC",
            matchCount = if (query.isNotBlank()) matched.size else null,
            modifier = Modifier.padding(horizontal = 18.dp)
        )
        Spacer(Modifier.height(6.dp))
        AnimatedVisibility(
            visible = query.isBlank(),
            enter = expandVertically(tween(180)) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
        ) {
            Column {
                FilterPillRow(
                    categories = categories,
                    selectedCategory = selectedRegion,
                    onSelectCategory = { selectedRegion = it }
                )
                Spacer(Modifier.height(6.dp))
            }
        }
        DrawerCrosshairDivider()

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.72f),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (query.isNotBlank()) {
                item(key = "tz_header_res") {
                    DrawerSectionHeader(
                        left = "检索结果",
                        right = "中 / 英 / UTC"
                    )
                }
            }
            if (matched.isEmpty()) {
                item(key = "tz_empty") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("试试搜 东京 · 土耳其 · UTC+9", color = InkTertiary, fontSize = 13.sp)
                    }
                }
            } else {
                items(matched, key = { "tz_${it.id}" }) { tz ->
                    val offset = LocaleCatalog.formatUtcOffset(tz.id)
                    VertexSheetOptionCard(
                        title = buildHighlightedText("${tz.cityZh} · ${tz.countryZh}", query),
                        subtitle = buildHighlightedText("${tz.id} · ${tz.nativeOrEn}", query),
                        badge = offset,
                        selected = pendingId.equals(tz.id, ignoreCase = true),
                        leading = { CountryFlagBadge(countryCode = tz.countryCode, size = 36.dp) },
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(160),
                            placementSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                            fadeOutSpec = tween(120)
                        ),
                        onClick = {
                            pendingId = tz.id
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            scope.launch {
                                delay(130)
                                onSelect(tz.id)
                                dismissAnimated(onDismiss)
                            }
                        }
                    )
                }
            }

            if (sameOffsetRecs.isNotEmpty()) {
                item(key = "tz_header_rec") {
                    Spacer(Modifier.height(4.dp))
                    DrawerSectionHeader(left = "同区推荐", right = "相近时差")
                }
                items(sameOffsetRecs, key = { "tz_rec_${it.id}" }) { tz ->
                    val offset = LocaleCatalog.formatUtcOffset(tz.id)
                    VertexSheetOptionCard(
                        title = AnnotatedString("${tz.cityZh} · ${tz.countryZh}"),
                        subtitle = AnnotatedString(tz.id),
                        badge = offset,
                        selected = pendingId.equals(tz.id, ignoreCase = true),
                        leading = { CountryFlagBadge(countryCode = tz.countryCode, size = 36.dp) },
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(160),
                            placementSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                            fadeOutSpec = tween(120)
                        ),
                        onClick = {
                            pendingId = tz.id
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            scope.launch {
                                delay(130)
                                onSelect(tz.id)
                                dismissAnimated(onDismiss)
                            }
                        }
                    )
                }
            }
        }

        DrawerFooterBar(
            hint = if (query.isNotBlank()) "大洲栏已收起，聚焦结果" else "点选即同步至浏览器内核",
            rightActionLabel = if (query.isNotBlank()) "清空筛选" else "IANA TZDB",
            onRightAction = if (query.isNotBlank()) {
                { query = "" }
            } else null
        )
    }
}

/**
 * Searchable Export Country drawer supporting Chinese, native name, English, and ISO-2 codes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountryPickerSheet(
    selectedCountryCode: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var query by remember { mutableStateOf("") }
    var selectedRegion by remember { mutableStateOf("热门") }
    var pendingCode by remember(selectedCountryCode) { mutableStateOf(selectedCountryCode.lowercase()) }

    val categories = remember { listOf("热门") + LocaleCatalog.regions }
    val matched = remember(query, selectedRegion) {
        LocaleCatalog.searchCountries(query, selectedRegion)
    }

    VertexBottomSheetContainer(
        title = "出口国家",
        countBadge = LocaleCatalog.countries.size.toString(),
        onDismiss = onDismiss,
        sheetState = sheetState
    ) { dismissAnimated ->
        VertexSearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = "搜国家、本地名或 ISO 码",
            matchCount = if (query.isNotBlank()) matched.size else null,
            modifier = Modifier.padding(horizontal = 18.dp)
        )
        Spacer(Modifier.height(6.dp))
        AnimatedVisibility(
            visible = query.isBlank(),
            enter = expandVertically(tween(180)) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
        ) {
            Column {
                FilterPillRow(
                    categories = categories,
                    selectedCategory = selectedRegion,
                    onSelectCategory = { selectedRegion = it }
                )
                Spacer(Modifier.height(6.dp))
            }
        }
        DrawerCrosshairDivider()

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.72f),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (matched.isEmpty()) {
                item(key = "country_empty") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("试试搜 日本 · Türkiye · US", color = InkTertiary, fontSize = 13.sp)
                    }
                }
            } else {
                items(matched, key = { "c_${it.code}" }) { c ->
                    val subtitleText = if (c.nativeName.equals(c.enName, ignoreCase = true)) {
                        c.nativeName
                    } else {
                        "${c.nativeName} · ${c.enName}"
                    }
                    VertexSheetOptionCard(
                        title = buildHighlightedText(c.zhName, query),
                        subtitle = buildHighlightedText(subtitleText, query),
                        badge = c.code.uppercase(),
                        selected = pendingCode.equals(c.code, ignoreCase = true),
                        leading = { CountryFlagBadge(countryCode = c.code, size = 36.dp) },
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(160),
                            placementSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                            fadeOutSpec = tween(120)
                        ),
                        onClick = {
                            pendingCode = c.code
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            scope.launch {
                                delay(130)
                                onSelect(c.code)
                                dismissAnimated(onDismiss)
                            }
                        }
                    )
                }
            }
        }

        DrawerFooterBar(
            hint = "支持搜 日本 / Japan / JP",
            rightActionLabel = if (query.isNotBlank()) "清空筛选" else "ISO 3166",
            onRightAction = if (query.isNotBlank()) {
                { query = "" }
            } else null
        )
    }
}

/**
 * Multi-select Browser Language drawer with charcoal priority pills and sticky Accept-Language summary footer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserLanguagePickerSheet(
    initialLanguages: List<String>,
    onConfirm: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    var query by remember { mutableStateOf("") }
    var orderedCodes by remember(initialLanguages) {
        mutableStateOf(LocaleCatalog.extractPrimaryLanguageCodes(initialLanguages))
    }

    val matched = remember(query) { LocaleCatalog.searchLanguages(query) }
    val normalizedPreview = remember(orderedCodes) {
        if (orderedCodes.isEmpty()) emptyList() else LocaleCatalog.normalizeAcceptLanguages(orderedCodes)
    }

    fun toggleLanguage(code: String) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val existingIdx = orderedCodes.indexOfFirst { it.equals(code, ignoreCase = true) }
        orderedCodes = if (existingIdx >= 0) {
            orderedCodes.toMutableList().apply { removeAt(existingIdx) }
        } else {
            orderedCodes + code
        }
    }

    VertexBottomSheetContainer(
        title = "浏览器语言",
        countBadge = LocaleCatalog.languages.size.toString(),
        onDismiss = onDismiss,
        sheetState = sheetState
    ) { dismissAnimated ->
        VertexSearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = "搜 中文 / 日本語 / en-US",
            matchCount = if (query.isNotBlank()) matched.size else null,
            modifier = Modifier.padding(horizontal = 18.dp)
        )
        Spacer(Modifier.height(8.dp))

        // Priority ordered selection strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (orderedCodes.isEmpty()) {
                    Text(
                        text = "请点击下方语言添加",
                        color = DiamondRose,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else {
                    orderedCodes.forEachIndexed { idx, code ->
                        val item = LocaleCatalog.findLanguage(code)
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(InkPrimary)
                                .clickable { toggleLanguage(code) }
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x2EFFFFFF)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    color = PaperWhite,
                                    fontFamily = AtelierMonoFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = item?.zhName ?: code,
                                color = PaperWhite,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                            Icon(
                                imageVector = AppIcons.Close,
                                contentDescription = "移除",
                                tint = Color(0xCCFFFFFF),
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
            Text(
                text = "按序生效",
                color = InkTertiary,
                fontSize = 11.5.sp
            )
        }

        Spacer(Modifier.height(6.dp))
        DrawerCrosshairDivider()

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.62f),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "lang_header") {
                DrawerSectionHeader(
                    left = if (query.isBlank()) "多语种选择" else "多选追加",
                    right = "Accept-Language"
                )
            }
            if (matched.isEmpty()) {
                item(key = "lang_empty") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("未找到对应语种", color = InkTertiary, fontSize = 13.sp)
                    }
                }
            } else {
                items(matched, key = { "lang_${it.code}" }) { item ->
                    val idx = orderedCodes.indexOfFirst { it.equals(item.code, ignoreCase = true) }
                    val isSelected = idx >= 0
                    VertexSheetOptionCard(
                        title = buildHighlightedText(item.zhName, query),
                        subtitle = buildHighlightedText("${item.code} · ${item.nativeName}", query),
                        selected = isSelected,
                        priorityIndex = if (isSelected) idx + 1 else null,
                        multiSelectAddMode = !isSelected,
                        leading = { CountryFlagBadge(countryCode = item.countryCode, size = 36.dp) },
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(160),
                            placementSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                            fadeOutSpec = tween(120)
                        ),
                        onClick = { toggleLanguage(item.code) }
                    )
                }
            }
        }

        // Sticky confirm bar
        InsetDivider(startIndent = 0.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(
                    text = if (orderedCodes.isEmpty()) "请至少选 1 项" else "已选 ${orderedCodes.size} 项",
                    color = if (orderedCodes.isEmpty()) DiamondRose else InkPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (normalizedPreview.isEmpty()) "navigator.languages" else normalizedPreview.joinToString(", "),
                    color = InkTertiary,
                    fontFamily = AtelierMonoFamily,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            VertexPrimaryButton(
                text = "完成",
                enabled = orderedCodes.isNotEmpty(),
                onClick = {
                    onConfirm(LocaleCatalog.normalizeAcceptLanguages(orderedCodes))
                    dismissAnimated(onDismiss)
                },
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 9.dp)
            )
        }
    }
}

/**
 * Single-select UI Display Language drawer with Chinese / native script / BCP-47 real-time search.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisplayLanguagePickerSheet(
    selectedCode: String,
    onSelect: (String) -> Unit,
    onRestoreFollowIp: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var query by remember { mutableStateOf("") }
    var pendingCode by remember(selectedCode) {
        mutableStateOf(LocaleCatalog.findLanguage(selectedCode)?.code ?: selectedCode)
    }

    val matched = remember(query) { LocaleCatalog.searchLanguages(query) }
    val popularList = remember { LocaleCatalog.languages.filter { it.popular } }

    VertexBottomSheetContainer(
        title = "界面语言",
        countBadge = LocaleCatalog.languages.size.toString(),
        onDismiss = onDismiss,
        sheetState = sheetState
    ) { dismissAnimated ->
        VertexSearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = "搜 中文 / 日本語 / Türkçe",
            matchCount = if (query.isNotBlank()) matched.size else null,
            modifier = Modifier.padding(horizontal = 18.dp)
        )
        Spacer(Modifier.height(6.dp))
        DrawerCrosshairDivider()

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.68f),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val primaryList = if (query.isBlank()) popularList else matched
            item(key = "ui_lang_sec1") {
                DrawerSectionHeader(
                    left = if (query.isBlank()) "常用语种" else "检索结果",
                    right = if (query.isBlank()) "点选即用" else "中 / 本地语 / BCP-47"
                )
            }
            if (primaryList.isEmpty()) {
                item(key = "ui_lang_empty") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("未找到对应界面语言", color = InkTertiary, fontSize = 13.sp)
                    }
                }
            } else {
                items(primaryList, key = { "ui_${it.code}" }) { item ->
                    VertexSheetOptionCard(
                        title = buildHighlightedText(item.zhName, query),
                        subtitle = buildHighlightedText("${item.nativeName} · ${item.code}", query),
                        badge = item.code,
                        selected = pendingCode.equals(item.code, ignoreCase = true),
                        leading = { CountryFlagBadge(countryCode = item.countryCode, size = 36.dp) },
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(160),
                            placementSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                            fadeOutSpec = tween(120)
                        ),
                        onClick = {
                            pendingCode = item.code
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            scope.launch {
                                delay(130)
                                onSelect(item.code)
                                dismissAnimated(onDismiss)
                            }
                        }
                    )
                }
            }

            if (query.isBlank()) {
                val rest = LocaleCatalog.languages.filterNot { it.popular }
                if (rest.isNotEmpty()) {
                    item(key = "ui_lang_sec2") {
                        Spacer(Modifier.height(4.dp))
                        DrawerSectionHeader(left = "全部语种", right = "ISO 639")
                    }
                    items(rest, key = { "ui_all_${it.code}" }) { item ->
                        VertexSheetOptionCard(
                            title = AnnotatedString(item.zhName),
                            subtitle = AnnotatedString("${item.nativeName} · ${item.code}"),
                            badge = item.code,
                            selected = pendingCode.equals(item.code, ignoreCase = true),
                            leading = { CountryFlagBadge(countryCode = item.countryCode, size = 36.dp) },
                            modifier = Modifier.animateItem(
                                fadeInSpec = tween(160),
                                placementSpec = spring(dampingRatio = 0.85f, stiffness = 420f)
                            ),
                            onClick = {
                                pendingCode = item.code
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch {
                                    delay(130)
                                    onSelect(item.code)
                                    dismissAnimated(onDismiss)
                                }
                            }
                        )
                    }
                }
            }
        }

        DrawerFooterBar(
            hint = "自动写入标准语言码",
            rightActionLabel = "恢复随IP",
            onRightAction = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onRestoreFollowIp()
                dismissAnimated(onDismiss)
            }
        )
    }
}

/**
 * Searchable Group Picker drawer allowing instant creation of a brand-new group when query does not match.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupPickerSheet(
    groupsWithCounts: List<Pair<String, Int>>,
    selectedGroup: String,
    onSelectGroup: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var query by remember { mutableStateOf("") }
    var pendingGroup by remember(selectedGroup) { mutableStateOf(selectedGroup.ifBlank { "默认分组" }) }

    val trimmed = query.trim()
    val exactExists = remember(trimmed, groupsWithCounts) {
        trimmed.isNotEmpty() && groupsWithCounts.any { it.first.equals(trimmed, ignoreCase = true) }
    }
    val filtered = remember(trimmed, groupsWithCounts) {
        if (trimmed.isEmpty()) groupsWithCounts
        else groupsWithCounts.filter { it.first.contains(trimmed, ignoreCase = true) }
    }
    val totalProfiles = remember(groupsWithCounts) { groupsWithCounts.sumOf { it.second } }

    VertexBottomSheetContainer(
        title = "所属分组",
        countBadge = groupsWithCounts.size.toString(),
        onDismiss = onDismiss,
        sheetState = sheetState
    ) { dismissAnimated ->
        VertexSearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = "搜索或输入新分组名",
            modifier = Modifier.padding(horizontal = 18.dp)
        )
        Spacer(Modifier.height(6.dp))
        DrawerCrosshairDivider()

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 430.dp)
                .padding(horizontal = 18.dp, vertical = 8.dp)
        ) {
            AnimatedVisibility(
                visible = trimmed.isNotEmpty() && !exactExists,
                enter = expandVertically(tween(180)) + fadeIn(tween(150)),
                exit = shrinkVertically(tween(150)) + fadeOut(tween(110))
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(VertexSkySoft)
                            .border(1.2.dp, Color(0x402563EB), RoundedCornerShape(14.dp))
                            .springClickable(haptic = true) {
                                pendingGroup = trimmed
                                scope.launch {
                                    delay(100)
                                    onSelectGroup(trimmed)
                                    dismissAnimated(onDismiss)
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(VertexSky),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppIcons.Add,
                                contentDescription = null,
                                tint = PaperWhite,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "创建并使用「$trimmed」",
                                color = VertexSky,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "新建分组",
                                color = VertexSky.copy(alpha = 0.78f),
                                fontSize = 11.5.sp
                            )
                        }
                        Text(
                            text = "创建 ›",
                            color = VertexSky,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                item(key = "grp_hdr") {
                    DrawerSectionHeader(left = "已有分组", right = "按环境数")
                }
                items(filtered, key = { "grp_${it.first}" }) { (grp, count) ->
                    val isSelected = pendingGroup == grp
                    VertexSheetOptionCard(
                        title = buildHighlightedText(grp, trimmed),
                        subtitle = AnnotatedString("$count 环境"),
                        selected = isSelected,
                        leading = {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) InkPrimary else Alabaster)
                                    .border(1.dp, if (isSelected) InkPrimary else SwissLine, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = AppIcons.FolderOpen,
                                    contentDescription = null,
                                    tint = if (isSelected) PaperWhite else InkSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(160),
                            placementSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                            fadeOutSpec = tween(120)
                        ),
                        onClick = {
                            pendingGroup = grp
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            scope.launch {
                                delay(130)
                                onSelectGroup(grp)
                                dismissAnimated(onDismiss)
                            }
                        }
                    )
                }
            }
        }

        DrawerFooterBar(
            hint = "输入新名即可建分组",
            rightActionLabel = "共 $totalProfiles 环境"
        )
    }
}

/**
 * Bottom action drawer replacing the old left-edge DropdownMenu on Home Profile cards (`...`).
 * Conditionally surfaces closed-state dynamic IP rotation or static proxy node swap per workspace state.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileActionSheet(
    profile: BrowserProfile,
    countryCode: String?,
    workspaceState: WorkspaceContainerState = WorkspaceContainerState.CLOSED,
    canRotateIpWhenClosed: Boolean = false,
    canSwapStaticProxyNode: Boolean = false,
    onDismiss: () -> Unit,
    onRotateIp: (() -> Unit)? = null,
    onSwapProxyNode: (() -> Unit)? = null,
    onEdit: () -> Unit,
    onCheckIp: () -> Unit,
    onClone: () -> Unit,
    onClearCache: () -> Unit,
    onDelete: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val proxyTypeLabel = when (profile.proxyBinding.mode) {
        ProxyBindingMode.DIRECT -> "直连"
        ProxyBindingMode.DYNAMIC_TEMPLATE,
        ProxyBindingMode.DYNAMIC_API_POOL -> "动态住宅"
        ProxyBindingMode.MANUAL,
        ProxyBindingMode.POOL_NODE -> if (canRotateIpWhenClosed) "动态住宅" else "静态节点"
    }
    val ipOrMode = if (profile.proxyBinding.mode == ProxyBindingMode.DIRECT) {
        "本机出口"
    } else {
        profile.proxyBinding.lastExitIp?.takeIf { it.isSuccess }?.ip
            ?: when (profile.proxyBinding.mode) {
                ProxyBindingMode.MANUAL -> profile.proxyBinding.host.ifBlank { "待检测" }
                ProxyBindingMode.POOL_NODE -> "代理池"
                else -> "待检测"
            }
    }

    val isClosed = workspaceState == WorkspaceContainerState.CLOSED

    VertexBottomSheetContainer(
        title = profile.name,
        headerSubtitle = "$proxyTypeLabel · $ipOrMode",
        subtitleMonospace = true,
        headerLeading = {
            CountryFlagBadge(
                countryCode = countryCode,
                statusColor = when (workspaceState) {
                    WorkspaceContainerState.ACTIVE -> DiamondEmerald
                    WorkspaceContainerState.SUSPENDED -> VertexSky
                    WorkspaceContainerState.CLOSED -> null
                },
                size = 38.dp
            )
        },
        headerTrailing = {
            val (pillBg, pillBorder, pillFg, pillLabel) = when (workspaceState) {
                WorkspaceContainerState.ACTIVE -> QuadBadge(
                    DiamondEmeraldSoft,
                    Color(0x3310B981),
                    DiamondEmeraldText,
                    "运行中"
                )
                WorkspaceContainerState.SUSPENDED -> QuadBadge(
                    VertexSkySoft,
                    Color(0x332563EB),
                    VertexSky,
                    "已挂起"
                )
                WorkspaceContainerState.CLOSED -> QuadBadge(
                    Alabaster,
                    SwissLine,
                    InkTertiary,
                    "已关闭"
                )
            }
            Surface(
                color = pillBg,
                shape = CircleShape,
                border = BorderStroke(1.dp, pillBorder)
            ) {
                Text(
                    text = pillLabel,
                    color = pillFg,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        },
        onDismiss = onDismiss,
        sheetState = sheetState
    ) { dismissAnimated ->
        DrawerCrosshairDivider()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isClosed && canRotateIpWhenClosed && onRotateIp != null) {
                ProfileActionRow(
                    icon = AppIcons.Sync,
                    title = "一键换 IP",
                    subtitle = "关闭态安全轮换",
                    featured = true,
                    featuredBadge = "关闭态",
                    onClick = { dismissAnimated { onDismiss(); onRotateIp() } }
                )
            } else if (isClosed && !canRotateIpWhenClosed && canSwapStaticProxyNode && onSwapProxyNode != null) {
                ProfileActionRow(
                    icon = AppIcons.SwapVert,
                    title = "更换代理节点",
                    subtitle = "从代理池重选节点",
                    featured = true,
                    featuredBadge = "静态专属",
                    onClick = { dismissAnimated { onDismiss(); onSwapProxyNode() } }
                )
            }

            ProfileActionRow(
                icon = AppIcons.Edit,
                title = "编辑配置",
                subtitle = "修改代理、指纹与偏好",
                onClick = { dismissAnimated { onDismiss(); onEdit() } }
            )
            ProfileActionRow(
                icon = AppIcons.NetworkCheck,
                title = "检测出口 IP",
                subtitle = "实测连通性与延迟",
                onClick = { dismissAnimated { onDismiss(); onCheckIp() } }
            )
            ProfileActionRow(
                icon = AppIcons.ContentCopy,
                title = "复制环境",
                subtitle = "克隆并刷新指纹种子",
                onClick = { dismissAnimated { onDismiss(); onClone() } }
            )
            ProfileActionRow(
                icon = AppIcons.Refresh,
                title = "清空缓存",
                subtitle = "释放独立内核缓存",
                onClick = { dismissAnimated { onDismiss(); onClearCache() } }
            )
            ProfileActionRow(
                icon = AppIcons.DeleteOutline,
                title = "删除环境",
                subtitle = "移除独立配置与数据",
                isDanger = true,
                onClick = { dismissAnimated { onDismiss(); onDelete() } }
            )
        }
        Spacer(Modifier.height(6.dp))
    }
}

private data class QuadBadge(
    val bg: Color,
    val border: Color,
    val fg: Color,
    val label: String
)

@Composable
private fun ProfileActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    featured: Boolean = false,
    featuredBadge: String? = null,
    isDanger: Boolean = false,
    onClick: () -> Unit
) {
    val bgColor = when {
        isDanger -> DiamondRoseSoft
        featured -> Color(0xFFF6F9FF)
        else -> PaperWhite
    }
    val borderColor = when {
        isDanger -> DiamondRoseBorder
        featured -> Color(0x422563EB)
        else -> SwissLine
    }
    val titleColor = when {
        isDanger -> DiamondRose
        else -> InkPrimary
    }
    val subColor = when {
        isDanger -> DiamondRose.copy(alpha = 0.78f)
        featured -> InkSecondary
        else -> InkTertiary
    }
    val iconBg = when {
        isDanger -> PaperWhite
        featured -> VertexSkySoft
        else -> Alabaster
    }
    val iconBorder = when {
        isDanger -> DiamondRoseBorder
        featured -> Color(0x2A2563EB)
        else -> SwissLine
    }
    val iconTint = when {
        isDanger -> DiamondRose
        featured -> VertexSky
        else -> InkSecondary
    }
    val chevronTint = when {
        isDanger -> DiamondRose.copy(alpha = 0.65f)
        featured -> VertexSky
        else -> InkTertiary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .springClickable(pressedScale = 0.985f, haptic = true, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBg)
                .border(1.dp, iconBorder, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(17.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    color = titleColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!featuredBadge.isNullOrBlank()) {
                    Surface(
                        color = VertexSkySoft,
                        shape = CircleShape,
                        border = BorderStroke(0.8.dp, Color(0x282563EB))
                    ) {
                        Text(
                            text = featuredBadge,
                            color = VertexSky,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(1.dp))
            Text(
                text = subtitle,
                color = subColor,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = AppIcons.ChevronRight,
            contentDescription = null,
            tint = chevronTint,
            modifier = Modifier.size(17.dp)
        )
    }
}
