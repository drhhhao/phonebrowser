package com.phonebrowser.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape

// === Atelier Vertex · Quiet Luxury Daylight Palette ===
val PaperWhite = Color(0xFFFFFFFF)
val Alabaster = Color(0xFFFAFAFA)
val WarmSand = Color(0xFFF6F4F0)
val WarmMist = Color(0xFFF3F1ED)

// Figure 1 Liquid Milky Frosted Glass
val LiquidGlass = Color(0xCCFFFFFF)          // 80% white milky glass
val LiquidGlassMid = Color(0xD9FFFFFF)       // 85% white milky glass
val LiquidGlassStrong = Color(0xEBFFFFFF)    // 92% fallback / sheet glass
val LiquidGlassBorder = Color(0xE8FFFFFF)    // Crisp specular white rim
val CloudSelected = Color(0x10171717)        // 6% subtle cloud tint + dot

// Typography & Ink
val InkPrimary = Color(0xFF171717)           // Vertex charcoal ink & primary CTA
val InkSecondary = Color(0xFF525252)         // Warm neutral secondary
val InkTertiary = Color(0xFF8C8C8C)          // Group headers, placeholders, timestamps

// Swiss Hairlines & Architectural Micro-elements
val SwissLine = Color(0xFFE8E8E8)
val SwissLineSoft = Color(0xFFF1F1F1)
val CrosshairInk = Color(0xFFBDBDBD)
val HatchInk = Color(0x0A171717)             // 4% diagonal hatch stripes

// Restrained Semantic Accents (Vertex Sky & Diamond Micro-Markers)
val VertexSky = Color(0xFF2563EB)
val VertexSkySoft = Color(0x162563EB)

val DiamondEmerald = Color(0xFF10B981)
val DiamondEmeraldSoft = Color(0x1810B981)
val DiamondEmeraldText = Color(0xFF047857)

val DiamondAmber = Color(0xFFEA580C)
val DiamondAmberSoft = Color(0x18EA580C)
val DiamondAmberText = Color(0xFFB45309)

val DiamondRose = Color(0xFFE11D48)
val DiamondRoseSoft = Color(0xFFFFF4F5)
val DiamondRoseBorder = Color(0xFFFECDD3)

val DiamondViolet = Color(0xFF7C3AED)
val DiamondVioletSoft = Color(0x167C3AED)

// Legacy aliases kept mapped to Atelier Vertex light tokens for safety
val BgPrimary = PaperWhite
val BgSurface = Alabaster
val BgCard = PaperWhite
val BgInput = Alabaster
val AccentBlue = InkPrimary
val AccentCyan = VertexSky
val StatusGreen = DiamondEmerald
val StatusAmber = DiamondAmber
val StatusRed = DiamondRose
val TextPrimary = InkPrimary
val TextSecondary = InkSecondary
val BorderSubtle = SwissLine

// Three-Track Editorial Typography
val AtelierSerifFamily = FontFamily.Serif
val AtelierSansFamily = FontFamily.SansSerif
val AtelierMonoFamily = FontFamily.Monospace

val AtelierTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = AtelierSerifFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.6).sp,
        color = InkPrimary
    ),
    headlineMedium = TextStyle(
        fontFamily = AtelierSerifFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp,
        color = InkPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = AtelierSerifFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp,
        color = InkPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = AtelierSansFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        color = InkPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = AtelierSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = InkPrimary
    ),
    bodySmall = TextStyle(
        fontFamily = AtelierSansFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = InkSecondary
    ),
    labelMedium = TextStyle(
        fontFamily = AtelierSansFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = InkSecondary
    ),
    labelSmall = TextStyle(
        fontFamily = AtelierSansFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        color = InkTertiary
    )
)

val AtelierShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private val AtelierLightColorScheme = lightColorScheme(
    primary = InkPrimary,
    onPrimary = PaperWhite,
    primaryContainer = Alabaster,
    onPrimaryContainer = InkPrimary,
    secondary = VertexSky,
    onSecondary = PaperWhite,
    secondaryContainer = VertexSkySoft,
    onSecondaryContainer = VertexSky,
    tertiary = DiamondEmerald,
    onTertiary = PaperWhite,
    background = PaperWhite,
    onBackground = InkPrimary,
    surface = PaperWhite,
    onSurface = InkPrimary,
    surfaceVariant = Alabaster,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = PaperWhite,
    surfaceContainerLow = Alabaster,
    surfaceContainer = WarmSand,
    surfaceContainerHigh = WarmMist,
    error = DiamondRose,
    onError = PaperWhite,
    outline = SwissLine,
    outlineVariant = SwissLineSoft
)

@Composable
fun PhoneBrowserTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AtelierLightColorScheme,
        typography = AtelierTypography,
        shapes = AtelierShapes,
        content = content
    )
}
