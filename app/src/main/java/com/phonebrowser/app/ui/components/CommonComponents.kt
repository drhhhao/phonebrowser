package com.phonebrowser.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonebrowser.app.ui.theme.Alabaster
import com.phonebrowser.app.ui.theme.AtelierMonoFamily
import com.phonebrowser.app.ui.theme.AtelierSansFamily
import com.phonebrowser.app.ui.theme.CloudSelected
import com.phonebrowser.app.ui.theme.CrosshairInk
import com.phonebrowser.app.ui.theme.DiamondAmber
import com.phonebrowser.app.ui.theme.DiamondEmerald
import com.phonebrowser.app.ui.theme.DiamondRose
import com.phonebrowser.app.ui.theme.DiamondViolet
import com.phonebrowser.app.ui.theme.HatchInk
import com.phonebrowser.app.ui.theme.InkPrimary
import com.phonebrowser.app.ui.theme.InkSecondary
import com.phonebrowser.app.ui.theme.InkTertiary
import com.phonebrowser.app.ui.theme.LiquidGlass
import com.phonebrowser.app.ui.theme.LiquidGlassBorder
import com.phonebrowser.app.ui.theme.LiquidGlassStrong
import com.phonebrowser.app.ui.theme.PaperWhite
import com.phonebrowser.app.ui.theme.SwissLine
import com.phonebrowser.app.ui.theme.SwissLineSoft
import com.phonebrowser.app.ui.theme.VertexSky
import com.phonebrowser.app.ui.theme.VertexSkySoft

/**
 * Shared spring physics matching the V3 Atelier Vertex motion spec (120Hz graphicsLayer-friendly).
 */
object AtelierMotion {
    val DeckSpring = spring<Float>(dampingRatio = 0.80f, stiffness = 340f)
    val DeckDpSpring = spring<Dp>(dampingRatio = 0.80f, stiffness = 340f)
    val PillSpring = spring<Dp>(dampingRatio = 0.82f, stiffness = 420f)
    val PressSpring = spring<Float>(dampingRatio = 0.75f, stiffness = 580f)
    val SheetSpring = spring<Float>(dampingRatio = 0.86f, stiffness = 340f)
}

/**
 * Subtle tactile press micro-scale with optional haptic click.
 */
fun Modifier.springClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.965f,
    haptic: Boolean = false,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val hapticFeedback = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = AtelierMotion.PressSpring,
        label = "pressScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled
        ) {
            if (haptic) {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onClick()
        }
}

/**
 * Vertex signature micro-diamond indicator (◆).
 */
@Composable
fun DiamondDot(
    color: Color,
    size: Dp = 6.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w / 2f, 0f)
            lineTo(w, h / 2f)
            lineTo(w / 2f, h)
            lineTo(0f, h / 2f)
            close()
        }
        drawPath(path, color = color)
    }
}

/**
 * Vertex signature 45° ultra-light diagonal hatched architectural divider band.
 */
@Composable
fun SwissHatchDivider(
    modifier: Modifier = Modifier,
    height: Dp = 11.dp,
    showCrosshairs: Boolean = true
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val strokePx = 1.dp.toPx()
            // Top & bottom hairline borders
            drawLine(SwissLine, Offset(0f, 0f), Offset(w, 0f), strokeWidth = strokePx)
            drawLine(SwissLine, Offset(0f, h), Offset(w, h), strokeWidth = strokePx)
            // 45° diagonal hatch stripes
            val step = 8.dp.toPx()
            var x = -h
            while (x < w + h) {
                drawLine(
                    color = HatchInk,
                    start = Offset(x, h),
                    end = Offset(x + h, 0f),
                    strokeWidth = strokePx
                )
                x += step
            }
            if (showCrosshairs) {
                val arm = 4.dp.toPx()
                val cxLeft = 18.dp.toPx()
                val cxRight = w - 18.dp.toPx()
                listOf(cxLeft, cxRight).forEach { cx ->
                    drawLine(CrosshairInk, Offset(cx - arm, 0f), Offset(cx + arm, 0f), strokePx)
                    drawLine(CrosshairInk, Offset(cx, -arm), Offset(cx, arm), strokePx)
                }
            }
        }
    }
}

/**
 * Draws subtle Vertex architectural `+` corner crosshairs around a card frame.
 */
@Composable
fun CrosshairFrame(
    modifier: Modifier = Modifier,
    tickSize: Dp = 8.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.drawBehind {
            val arm = (tickSize / 2).toPx()
            val strokePx = 1.dp.toPx()
            val corners = listOf(
                Offset(0f, 0f),
                Offset(size.width, 0f),
                Offset(0f, size.height),
                Offset(size.width, size.height)
            )
            corners.forEach { pt ->
                drawLine(CrosshairInk, Offset(pt.x - arm, pt.y), Offset(pt.x + arm, pt.y), strokePx)
                drawLine(CrosshairInk, Offset(pt.x, pt.y - arm), Offset(pt.x, pt.y + arm), strokePx)
            }
        },
        content = content
    )
}

/**
 * Figure 1 Liquid Milky Frosted Glass surface:
 * Translucent milky white fill + crisp 1dp specular white rim + soft airy shadow.
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    containerColor: Color = LiquidGlass,
    borderColor: Color = LiquidGlassBorder,
    shadowElevation: Dp = 10.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .shadow(
                elevation = shadowElevation,
                shape = shape,
                ambientColor = Color(0x18171717),
                spotColor = Color(0x1F171717)
            )
            .clip(shape)
            .background(containerColor)
            .border(1.dp, borderColor, shape),
        content = content
    )
}

/**
 * Vertex pure-white Swiss hairline card with optional architectural `+` corner ticks.
 */
@Composable
fun SwissCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    containerColor: Color = PaperWhite,
    borderColor: Color = SwissLine,
    shadowElevation: Dp = 2.dp,
    showCrosshairs: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val cardBody: @Composable () -> Unit = {
        Surface(
            color = containerColor,
            shape = shape,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = shadowElevation,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(content = content)
        }
    }
    if (showCrosshairs) {
        CrosshairFrame(modifier = modifier.fillMaxWidth()) {
            cardBody()
        }
    } else {
        Box(modifier = modifier.fillMaxWidth()) {
            cardBody()
        }
    }
}

@Composable
fun SwissGroupHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        color = InkTertiary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp,
        modifier = modifier.padding(start = 4.dp, bottom = 6.dp)
    )
}

@Composable
fun InsetDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = 14.dp
) {
    HorizontalDivider(
        modifier = modifier.padding(start = startIndent),
        thickness = 0.6.dp,
        color = SwissLineSoft
    )
}

/**
 * Vertex solid charcoal primary CTA button (#171717) with tactile spring scale.
 */
@Composable
fun VertexPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
    shape: Shape = RoundedCornerShape(10.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
) {
    val bg by animateColorAsState(
        targetValue = if (enabled) InkPrimary else Color(0xFFD4D4D4),
        label = "primaryBtnBg"
    )
    Box(
        modifier = modifier
            .springClickable(enabled = enabled && !loading, haptic = true, onClick = onClick)
            .clip(shape)
            .background(bg)
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (loading) {
                CircularProgressIndicator(
                    color = PaperWhite,
                    strokeWidth = 1.8.dp,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = PaperWhite,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = text,
                color = PaperWhite,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

/**
 * Vertex pure-white bordered secondary CTA button.
 */
@Composable
fun VertexSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    textColor: Color = InkPrimary,
    borderColor: Color = SwissLine,
    containerColor: Color = PaperWhite,
    icon: ImageVector? = null,
    shape: Shape = RoundedCornerShape(10.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
) {
    Box(
        modifier = modifier
            .springClickable(enabled = enabled, onClick = onClick)
            .clip(shape)
            .background(containerColor)
            .border(1.dp, borderColor, shape)
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) textColor else InkTertiary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = text,
                color = if (enabled) textColor else InkTertiary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

/**
 * Soft Vertex Sky action pill (e.g., "检测代理连通性", "测速").
 */
@Composable
fun VertexSoftSkyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
    shape: Shape = RoundedCornerShape(10.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 9.dp)
) {
    Box(
        modifier = modifier
            .springClickable(enabled = enabled && !loading, haptic = true, onClick = onClick)
            .clip(shape)
            .background(VertexSkySoft)
            .border(1.dp, Color(0x282563EB), shape)
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (loading) {
                CircularProgressIndicator(
                    color = VertexSky,
                    strokeWidth = 1.8.dp,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = VertexSky,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = text,
                color = VertexSky,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

/**
 * Smooth iOS-style sliding segmented control (used for RoxyBrowser 4-tab bar & Proxy 3-tab bar).
 */
@Composable
fun VertexSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (options.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val safeIndex = selectedIndex.coerceIn(0, options.lastIndex)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFF3F3F5))
            .border(1.dp, SwissLineSoft, RoundedCornerShape(12.dp))
            .padding(3.dp)
    ) {
        val segmentWidth = maxWidth / options.size
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * safeIndex,
            animationSpec = AtelierMotion.PillSpring,
            label = "segmentSlide"
        )

        // Sliding white elevated pill thumb
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .shadow(
                    elevation = 2.dp,
                    shape = RoundedCornerShape(9.dp),
                    ambientColor = Color(0x16000000),
                    spotColor = Color(0x16000000)
                )
                .clip(RoundedCornerShape(9.dp))
                .background(PaperWhite)
                .border(0.6.dp, Color(0x12000000), RoundedCornerShape(9.dp))
        )

        Row(modifier = Modifier.fillMaxSize()) {
            options.forEachIndexed { idx, label ->
                val active = idx == safeIndex
                val textColor by animateColorAsState(
                    targetValue = if (active) InkPrimary else InkSecondary,
                    label = "segText"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (idx != safeIndex) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(idx)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = textColor,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * RoxyBrowser-style inline mini segmented toggle embedded directly in setting rows.
 * Replaces clumsy dropdowns for 2-3 option fingerprint & rotation settings.
 */
@Composable
fun <T> InlineMiniSegmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    disabledValues: Set<T> = emptySet()
) {
    val haptic = LocalHapticFeedback.current
    val compact = options.size >= 4
    val trackBg = if (enabled) Color(0xFFF3F3F5) else Color(0xFFEFEFF1)
    val trackBorder = if (enabled) SwissLineSoft else Color(0xFFE6E6E8)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(trackBg)
            .border(0.6.dp, trackBorder, RoundedCornerShape(9.dp))
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            val itemDisabled = value in disabledValues
            val interactive = enabled && !itemDisabled
            val bg by animateColorAsState(
                targetValue = when {
                    !enabled && active -> Color(0xFFF7F7F8)
                    active -> PaperWhite
                    else -> Color.Transparent
                },
                label = "miniSegBg"
            )
            val fg by animateColorAsState(
                targetValue = when {
                    !enabled && active -> Color(0xFFA0A0A0)
                    !enabled -> Color(0xFFC2C2C2)
                    itemDisabled -> Color(0xFFBDBDBD)
                    active -> InkPrimary
                    else -> InkSecondary
                },
                label = "miniSegFg"
            )
            Box(
                modifier = Modifier
                    .then(
                        when {
                            active && enabled -> Modifier.shadow(
                                elevation = 1.5.dp,
                                shape = RoundedCornerShape(7.dp),
                                ambientColor = Color(0x18000000),
                                spotColor = Color(0x18000000)
                            )
                            else -> Modifier
                        }
                    )
                    .clip(RoundedCornerShape(7.dp))
                    .background(bg)
                    .then(
                        if (active && !enabled) {
                            Modifier.border(0.6.dp, Color(0xFFE4E4E6), RoundedCornerShape(7.dp))
                        } else {
                            Modifier
                        }
                    )
                    .then(
                        if (interactive) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (!active) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(value)
                                }
                            }
                        } else {
                            Modifier
                        }
                    )
                    .padding(
                        horizontal = if (compact) 6.5.dp else 10.dp,
                        vertical = if (compact) 4.5.dp else 5.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (enabled && itemDisabled) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = Color(0xFFBDBDBD),
                            modifier = Modifier.size(10.dp)
                        )
                    }
                    Text(
                        text = label,
                        color = fg,
                        fontSize = if (compact) 11.sp else 12.sp,
                        fontWeight = when {
                            active && enabled -> FontWeight.SemiBold
                            active && !enabled -> FontWeight.Medium
                            else -> FontWeight.Normal
                        },
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Refined iOS-style pill toggle switch with spring thumb & Vertex Sky active state.
 */
@Composable
fun IosToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) VertexSky else Color(0xFFE2E2E6),
        label = "switchTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 21.dp else 2.dp,
        animationSpec = AtelierMotion.PillSpring,
        label = "switchThumb"
    )

    Box(
        modifier = modifier
            .width(46.dp)
            .height(27.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(23.dp)
                .shadow(
                    elevation = 2.dp,
                    shape = CircleShape,
                    ambientColor = Color(0x28000000),
                    spotColor = Color(0x28000000)
                )
                .clip(CircleShape)
                .background(PaperWhite)
        )
    }
}

/**
 * Clean inset row with inline segmented toggle (RoxyBrowser fingerprint / proxy row).
 */
@Composable
fun <T> InsetSegmentedRow(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    disabledValues: Set<T> = emptySet(),
    subtitleContent: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (!enabled) Modifier.background(Alabaster) else Modifier)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = label,
                color = if (enabled) InkPrimary else Color(0xFFA3A3A3),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitleContent != null) {
                Spacer(Modifier.height(2.dp))
                subtitleContent()
            } else if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = if (enabled) InkTertiary else Color(0xFFB3B3B3),
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        InlineMiniSegmented(
            options = options,
            selected = selected,
            onSelect = onSelect,
            enabled = enabled,
            disabledValues = disabledValues
        )
    }
}

/**
 * Clean inset toggle row. Keep subtitle null unless truly necessary (<= 10 chars).
 */
@Composable
fun InsetSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                color = InkPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = InkTertiary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IosToggleSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * Clean inset text input row (iOS / RoxyBrowser table row style, zero bulky outline box).
 */
@Composable
fun InsetTextInputRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    monospace: Boolean = false,
    singleLine: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = InkSecondary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.width(88.dp)
        )
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterEnd
        ) {
            if (value.isEmpty() && placeholder.isNotBlank()) {
                Text(
                    text = placeholder,
                    color = InkTertiary,
                    fontSize = 13.5.sp,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                textStyle = TextStyle(
                    color = InkPrimary,
                    fontSize = 13.5.sp,
                    fontFamily = if (monospace) AtelierMonoFamily else AtelierSansFamily,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.End
                ),
                cursorBrush = SolidColor(VertexSky),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

/**
 * Clean inset selector row opening an Atelier Vertex bottom drawer (with optional auto search).
 */
@Composable
fun <T> InsetDropdownRow(
    label: String,
    selectedText: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    sheetTitle: String = label,
    searchable: Boolean? = null,
    searchPlaceholder: String = "搜索$label",
    selectedValue: T? = null,
    leadingContent: (@Composable () -> Unit)? = null
) {
    var expanded by remember { mutableStateOf(false) }
    val resolvedSelected = selectedValue ?: options.find { it.second == selectedText }?.first

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { expanded = true }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = InkSecondary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 12.dp)
        ) {
            if (leadingContent != null) {
                leadingContent()
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text = selectedText,
                color = InkPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.width(3.dp))
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = InkTertiary,
                modifier = Modifier.size(16.dp)
            )
        }
    }

    if (expanded) {
        VertexOptionPickerSheet(
            title = sheetTitle,
            options = options.map { (value, display) ->
                VertexSheetOption(value = value, title = display)
            },
            selectedValue = resolvedSelected,
            searchable = searchable ?: (options.size >= 6),
            searchPlaceholder = searchPlaceholder,
            onSelect = onSelect,
            onDismiss = { expanded = false }
        )
    }
}

/**
 * Converts an ISO 3166-1 alpha-2 country code (e.g. "US", "JP", "TR") into its Unicode flag emoji.
 * Returns null if the code is not a valid 2-letter ASCII country code.
 */
fun countryCodeToFlagEmoji(countryCode: String?): String? {
    val cc = countryCode?.trim()?.uppercase() ?: return null
    if (cc.length != 2 || cc[0] !in 'A'..'Z' || cc[1] !in 'A'..'Z') return null
    val first = 0x1F1E6 + (cc[0] - 'A')
    val second = 0x1F1E6 + (cc[1] - 'A')
    return String(Character.toChars(first)) + String(Character.toChars(second))
}

/**
 * Clean square country-flag badge used in every profile container & browser shield header.
 * Displays the crisp national flag emoji when a country code is known, or a minimalist
 * wireframe globe for Direct / undetected proxies.
 */
@Composable
fun CountryFlagBadge(
    countryCode: String?,
    statusColor: Color? = null,
    size: Dp = 42.dp,
    modifier: Modifier = Modifier
) {
    val flag = remember(countryCode) { countryCodeToFlagEmoji(countryCode) }
    val cornerRadius = if (size >= 30.dp) 12.dp else 6.dp
    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(cornerRadius))
                .background(Alabaster)
                .border(1.dp, SwissLine, RoundedCornerShape(cornerRadius)),
            contentAlignment = Alignment.Center
        ) {
            if (flag != null) {
                Text(
                    text = flag,
                    fontSize = (size.value * 0.50f).sp
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Public,
                    contentDescription = "直连",
                    tint = InkSecondary,
                    modifier = Modifier.size(size * 0.48f)
                )
            }
        }
        if (statusColor != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = (-2).dp)
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(PaperWhite),
                contentAlignment = Alignment.Center
            ) {
                DiamondDot(color = statusColor, size = 6.dp)
            }
        }
    }
}

/**
 * Platform monogram tile (quiet luxury alabaster rounded square + subtle micro-diamond).
 */
@Composable
fun PlatformAvatar(
    platform: String,
    accentColor: Color,
    isLive: Boolean = false,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val letters = remember(platform) {
        val clean = platform.trim().uppercase()
        when {
            clean.contains("TIKTOK") -> "TT"
            clean.contains("AMAZON") -> "AZ"
            clean.contains("INSTAGRAM") || clean == "IG" -> "IG"
            clean.contains("FACEBOOK") || clean == "FB" -> "FB"
            clean.contains("TWITTER") || clean == "X" -> "X"
            clean.contains("GOOGLE") -> "G"
            clean.contains("SHOPEE") -> "SP"
            clean.length >= 2 && clean[0] in 'A'..'Z' && clean[1] in 'A'..'Z' -> clean.take(2)
            else -> "PB"
        }
    }
    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(11.dp))
                .background(Alabaster)
                .border(1.dp, SwissLine, RoundedCornerShape(11.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = letters,
                color = InkPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp
            )
        }
        // Subtle diamond indicator at top-right corner
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = 2.dp, y = (-2).dp)
                .size(11.dp)
                .clip(CircleShape)
                .background(PaperWhite),
            contentAlignment = Alignment.Center
        ) {
            DiamondDot(
                color = if (isLive) DiamondEmerald else accentColor,
                size = 6.dp
            )
        }
    }
}

/**
 * Maps a profile's platform/index into a refined Vertex micro-diamond color.
 */
fun profileDiamondColor(platform: String, colorHex: Long): Color {
    val p = platform.lowercase()
    return when {
        p.contains("tiktok") -> DiamondEmerald
        p.contains("amazon") || p.contains("shopee") -> DiamondAmber
        p.contains("instagram") -> DiamondRose
        p.contains("facebook") || p.contains("google") -> VertexSky
        p.contains("x") || p.contains("twitter") -> DiamondViolet
        else -> {
            val raw = Color(colorHex)
            if (raw.alpha < 0.5f) VertexSky else raw
        }
    }
}

data class FloatingNavItem(
    val label: String,
    val icon: ImageVector
)

/**
 * Figure 1 Signature Floating Liquid Milky Glass Bottom Navigation Bar (Option B):
 * Compact frosted white 2-tab pill paired with standalone circular `+` Create Window FAB.
 */
@Composable
fun FloatingGlassNavBar(
    items: List<FloatingNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onPrimaryAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val safeIndex = selectedIndex.coerceIn(0, items.lastIndex)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val pillModifier = if (onPrimaryAction != null) {
                Modifier.width(196.dp).height(58.dp)
            } else {
                Modifier.fillMaxWidth().height(62.dp)
            }

            LiquidGlassSurface(
                shape = CircleShape,
                containerColor = LiquidGlassStrong,
                borderColor = Color(0x18171717),
                shadowElevation = 14.dp,
                modifier = pillModifier
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(5.dp)
                ) {
                    val itemWidth = maxWidth / items.size
                    val slideX by animateDpAsState(
                        targetValue = itemWidth * safeIndex,
                        animationSpec = AtelierMotion.PillSpring,
                        label = "dockSlide"
                    )

                    // Figure 1 cloud highlight pill
                    Box(
                        modifier = Modifier
                            .offset(x = slideX)
                            .width(itemWidth)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(CloudSelected)
                    )

                    Row(modifier = Modifier.fillMaxSize()) {
                        items.forEachIndexed { idx, item ->
                            val active = idx == safeIndex
                            val tint by animateColorAsState(
                                targetValue = if (active) InkPrimary else InkTertiary,
                                label = "dockTint"
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        if (idx != safeIndex) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelect(idx)
                                        }
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label,
                                    tint = tint,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.height(3.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = item.label,
                                        color = tint,
                                        fontSize = 11.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1
                                    )
                                    if (active) {
                                        Spacer(Modifier.width(3.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(3.5.dp)
                                                .clip(CircleShape)
                                                .background(InkPrimary)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (onPrimaryAction != null) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .shadow(
                            elevation = 12.dp,
                            shape = CircleShape,
                            ambientColor = Color(0x30000000),
                            spotColor = Color(0x30000000)
                        )
                        .clip(CircleShape)
                        .background(InkPrimary)
                        .springClickable(haptic = true, onClick = onPrimaryAction),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "创建窗口",
                        tint = PaperWhite,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

// === Restyled Atelier Vertex Dialog & General Helpers (100% compatible with existing callers) ===

@Composable
fun SectionCard(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = InkTertiary,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = subtitle,
                    color = InkTertiary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        SwissCard {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content
            )
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    bgColor: Color,
    textColor: Color = InkPrimary,
    modifier: Modifier = Modifier
) {
    Surface(
        color = bgColor,
        shape = CircleShape,
        modifier = modifier
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun LabeledSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = InkPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = InkTertiary, fontSize = 11.sp)
            }
        }
        IosToggleSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun <T> DropdownSelector(
    label: String,
    selectedText: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    selectedValue: T? = null
) {
    var expanded by remember { mutableStateOf(false) }
    val resolvedSelected = selectedValue ?: options.find { it.second == selectedText }?.first

    Column(modifier = modifier.fillMaxWidth()) {
        Text(label, color = InkTertiary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(5.dp))
        Surface(
            color = Alabaster,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, SwissLine),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = selectedText,
                    color = InkPrimary,
                    fontSize = 13.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    tint = InkTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }

    if (expanded) {
        VertexOptionPickerSheet(
            title = label,
            options = options.map { (value, display) ->
                VertexSheetOption(value = value, title = display)
            },
            selectedValue = resolvedSelected,
            searchable = options.size >= 6,
            searchPlaceholder = "搜索$label",
            onSelect = onSelect,
            onDismiss = { expanded = false }
        )
    }
}

@Composable
fun CompactTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String = "",
    singleLine: Boolean = true,
    minLines: Int = 1,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 12.sp) },
        placeholder = if (placeholder.isNotBlank()) {
            { Text(placeholder, fontSize = 12.5.sp, color = InkTertiary) }
        } else null,
        singleLine = singleLine,
        minLines = minLines,
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = InkPrimary,
            unfocusedBorderColor = SwissLine,
            focusedContainerColor = PaperWhite,
            unfocusedContainerColor = Alabaster,
            focusedLabelColor = InkPrimary,
            unfocusedLabelColor = InkTertiary,
            cursorColor = VertexSky
        ),
        modifier = modifier.fillMaxWidth()
    )
}

fun formatByteCount(bytes: Long): String = when {
    bytes < 1024 -> "${bytes}B"
    bytes < 1024 * 1024 -> "${"%.1f".format(bytes / 1024.0)}KB"
    else -> "${"%.2f".format(bytes / (1024.0 * 1024.0))}MB"
}
