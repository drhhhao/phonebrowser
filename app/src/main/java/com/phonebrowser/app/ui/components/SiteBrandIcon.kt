package com.phonebrowser.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonebrowser.app.R
import com.phonebrowser.app.browser.BuiltInSiteBrand
import com.phonebrowser.app.browser.QuickAccessEngine
import com.phonebrowser.app.data.model.SearchEngine
import com.phonebrowser.app.ui.theme.Alabaster
import com.phonebrowser.app.ui.theme.AtelierSerifFamily
import com.phonebrowser.app.ui.theme.DiamondEmerald
import com.phonebrowser.app.ui.theme.InkPrimary
import com.phonebrowser.app.ui.theme.PaperWhite
import com.phonebrowser.app.ui.theme.SwissLine
import com.phonebrowser.app.ui.theme.WarmSand

@DrawableRes
fun builtInBrandDrawableRes(brand: BuiltInSiteBrand): Int = when (brand) {
    BuiltInSiteBrand.CHATGPT -> R.drawable.ic_site_chatgpt
    BuiltInSiteBrand.GROK -> R.drawable.ic_site_grok
    BuiltInSiteBrand.CLAUDE -> R.drawable.ic_site_claude
    BuiltInSiteBrand.GEMINI -> R.drawable.ic_site_gemini
    BuiltInSiteBrand.GOOGLE -> R.drawable.ic_site_google
    BuiltInSiteBrand.PERPLEXITY -> R.drawable.ic_site_perplexity
    BuiltInSiteBrand.DEEPSEEK -> R.drawable.ic_site_deepseek
    BuiltInSiteBrand.YOUTUBE -> R.drawable.ic_site_youtube
    BuiltInSiteBrand.GITHUB -> R.drawable.ic_site_github
    BuiltInSiteBrand.X -> R.drawable.ic_site_x
    BuiltInSiteBrand.NOTION -> R.drawable.ic_site_notion
    BuiltInSiteBrand.SHIELD_WEB -> R.drawable.ic_site_shield_web
}

/**
 * Unified Atelier Vertex website icon container used across:
 * - Start Page 2x4+ quick-access matrix (`52.dp`, R15)
 * - Bookmark Manager Sheet list & live preview (`34.dp`, R10)
 * - Pull-Down Search Suggestion Drawer (`32.dp`, R9)
 * - Multi-Tab Switcher Card Headers (`18.dp`, R5)
 *
 * Resolution order:
 * 1. Built-in high-precision official VectorDrawable (zero network)
 * 2. Per-profile proxy-fetched & cached official favicon PNG (`faviconBitmap`)
 * 3. WarmSand serif initial fallback
 */
@Composable
fun SiteBrandIcon(
    url: String,
    title: String = "",
    containerSize: Dp = 32.dp,
    cornerRadius: Dp = 9.dp,
    iconSize: Dp = (containerSize * 0.56f),
    isStartPage: Boolean = false,
    showLoginPip: Boolean = false,
    containerColor: Color = Alabaster,
    faviconBitmap: ImageBitmap? = null,
    onRequestFavicon: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val builtInBrand = if (isStartPage) null else QuickAccessEngine.matchBuiltInBrand(url)

    // Lazily request proxy-routed favicon when neither built-in nor cached yet
    LaunchedEffect(url, builtInBrand, faviconBitmap, isStartPage) {
        if (!isStartPage && builtInBrand == null && faviconBitmap == null && url.isNotBlank()) {
            onRequestFavicon?.invoke(url)
        }
    }

    val shape = RoundedCornerShape(cornerRadius)
    val useFallbackLetter = !isStartPage && builtInBrand == null && faviconBitmap == null
    val resolvedBg = if (useFallbackLetter) WarmSand else containerColor

    Box(modifier = modifier.size(containerSize)) {
        Box(
            modifier = Modifier
                .size(containerSize)
                .clip(shape)
                .background(resolvedBg)
                .border(
                    width = if (containerSize <= 20.dp) 0.7.dp else 1.dp,
                    color = SwissLine,
                    shape = shape
                ),
            contentAlignment = Alignment.Center
        ) {
            when {
                isStartPage -> {
                    Image(
                        painter = painterResource(id = R.drawable.ic_site_startpage),
                        contentDescription = "起始页",
                        modifier = Modifier.size(iconSize)
                    )
                }
                builtInBrand != null -> {
                    Image(
                        painter = painterResource(id = builtInBrandDrawableRes(builtInBrand)),
                        contentDescription = title.ifBlank { builtInBrand.name },
                        modifier = Modifier.size(iconSize)
                    )
                }
                faviconBitmap != null -> {
                    Image(
                        bitmap = faviconBitmap,
                        contentDescription = title.ifBlank { url },
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(iconSize)
                            .clip(RoundedCornerShape((cornerRadius * 0.45f).coerceAtLeast(2.dp)))
                    )
                }
                else -> {
                    val letter = QuickAccessEngine.isBuiltInFallbackLetter(title, url)
                    val fontSize = when {
                        containerSize >= 48.dp -> 16.sp
                        containerSize >= 30.dp -> 13.sp
                        else -> 9.5.sp
                    }
                    Text(
                        text = letter,
                        fontFamily = AtelierSerifFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = fontSize,
                        color = InkPrimary,
                        maxLines = 1
                    )
                }
            }
        }

        // Restrained Emerald login-state diamond pip at top-right corner (approved Board 1 Col 2/3)
        if (showLoginPip) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 2.5.dp, y = (-2.5).dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(PaperWhite),
                contentAlignment = Alignment.Center
            ) {
                DiamondDot(color = DiamondEmerald, size = 5.5.dp)
            }
        }
    }
}

/**
 * Compact search-engine micro-mark shown inside the Start Page hero search capsule.
 */
@Composable
fun SearchEngineMicroIcon(
    engine: SearchEngine,
    size: Dp = 14.dp
) {
    if (engine == SearchEngine.GOOGLE) {
        Image(
            painter = painterResource(id = R.drawable.ic_site_google),
            contentDescription = engine.label,
            modifier = Modifier.size(size)
        )
    } else {
        val glyph = when (engine) {
            SearchEngine.BING -> "B"
            SearchEngine.DUCKDUCKGO -> "D"
            SearchEngine.YAHOO -> "Y!"
            SearchEngine.YANDEX -> "Я"
            SearchEngine.BAIDU -> "百"
            SearchEngine.GOOGLE -> "G"
        }
        Box(
            modifier = Modifier
                .size(size + 2.dp)
                .clip(CircleShape)
                .background(WarmSand),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = glyph,
                fontFamily = AtelierSerifFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = InkPrimary,
                maxLines = 1
            )
        }
    }
}
