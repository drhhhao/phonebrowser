package com.phonebrowser.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonebrowser.app.browser.QuickAccessEngine
import com.phonebrowser.app.data.model.BookmarkItem
import com.phonebrowser.app.data.model.BrowserHistoryEntry
import com.phonebrowser.app.data.model.RoxyUtils
import com.phonebrowser.app.data.model.SavedLoginEntry
import com.phonebrowser.app.data.storage.ProfileBrowserDataStore
import com.phonebrowser.app.ui.theme.Alabaster
import com.phonebrowser.app.ui.theme.AtelierMonoFamily
import com.phonebrowser.app.ui.theme.AtelierSerifFamily
import com.phonebrowser.app.ui.theme.DiamondAmber
import com.phonebrowser.app.ui.theme.DiamondAmberSoft
import com.phonebrowser.app.ui.theme.DiamondAmberText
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
private fun SheetHeaderRow(
    title: String,
    subtitle: String,
    badgeText: String? = null,
    badgeBg: Color = Alabaster,
    badgeFg: Color = InkSecondary,
    onDismiss: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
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
                    overflow = TextOverflow.Ellipsis
                )
                if (!badgeText.isNullOrBlank()) {
                    Surface(color = badgeBg, shape = CircleShape) {
                        Text(
                            text = badgeText,
                            color = badgeFg,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = InkTertiary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(Alabaster)
                .border(1.dp, SwissLine, CircleShape)
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.Close, contentDescription = "关闭", tint = InkSecondary, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun SheetSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(Alabaster)
            .border(1.dp, SwissLine, RoundedCornerShape(11.dp))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Search, contentDescription = null, tint = InkTertiary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(placeholder, color = InkTertiary, fontSize = 13.sp, maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = InkPrimary, fontSize = 13.sp),
                cursorBrush = SolidColor(VertexSky),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = "清空",
                tint = InkTertiary,
                modifier = Modifier
                    .size(15.dp)
                    .clickable { onValueChange("") }
            )
        }
    }
}

/**
 * Per-profile Browsing History bottom sheet (RoxyBrowser parity).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserHistorySheet(
    entries: List<BrowserHistoryEntry>,
    saveHistoryEnabled: Boolean,
    onOpenUrl: (String) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var search by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }

    val filtered = remember(entries, search) {
        if (search.isBlank()) entries
        else ProfileBrowserDataStore.rankHistorySuggestions(entries, search, limit = 200)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PaperWhite,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SheetHeaderRow(
                title = "浏览历史",
                subtitle = if (saveHistoryEnabled) "共 ${entries.size} 条环境记录" else "未开启历史记录",
                badgeText = if (saveHistoryEnabled) "记录中" else "已关闭",
                badgeBg = if (saveHistoryEnabled) DiamondEmeraldSoft else DiamondAmberSoft,
                badgeFg = if (saveHistoryEnabled) DiamondEmeraldText else DiamondAmberText,
                onDismiss = onDismiss
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    SheetSearchBar(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = "搜索标题或网址"
                    )
                }
                if (entries.isNotEmpty()) {
                    VertexSecondaryButton(
                        text = if (confirmClear) "确认清空" else "清空",
                        textColor = DiamondRose,
                        borderColor = DiamondRoseBorder,
                        containerColor = DiamondRoseSoft,
                        onClick = {
                            if (confirmClear) {
                                onClearAll()
                                confirmClear = false
                            } else {
                                confirmClear = true
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)
                    )
                }
            }

            if (filtered.isEmpty()) {
                SwissCard(shape = RoundedCornerShape(16.dp), containerColor = Alabaster) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Outlined.History, contentDescription = null, tint = InkTertiary, modifier = Modifier.size(24.dp))
                        Text(
                            text = if (entries.isEmpty()) "暂无浏览历史" else "无匹配历史记录",
                            color = InkSecondary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (saveHistoryEnabled) "访问网页后自动归档" else "可在窗口偏好中开启",
                            color = InkTertiary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                SwissCard(shape = RoundedCornerShape(16.dp)) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                    ) {
                        itemsIndexed(filtered, key = { _, item -> item.id }) { idx, item ->
                            if (idx > 0) InsetDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onOpenUrl(item.url)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = item.title.ifBlank { ProfileBrowserDataStore.extractHost(item.url) },
                                        color = InkPrimary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = item.url.removePrefix("https://").removePrefix("http://").removePrefix("www."),
                                            color = InkTertiary,
                                            fontFamily = AtelierMonoFamily,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Text(
                                            text = formatHistoryTime(item.visitedAt),
                                            color = InkTertiary,
                                            fontFamily = AtelierMonoFamily,
                                            fontSize = 10.5.sp,
                                            maxLines = 1
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .clickable { onDeleteEntry(item.id) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "删除记录",
                                        tint = InkTertiary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Custom Bookmarks Manager Sheet shared by BOTH ProfileEditorScreen (window + global tabs)
 * and BrowserActivity (in-browser bookmarking, opening, adding, batch importing, deleting).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarkManagerSheet(
    profileBookmarks: List<BookmarkItem>,
    globalBookmarks: List<BookmarkItem>,
    bookmarksEnabled: Boolean,
    allowEditGlobal: Boolean,
    currentPageTitle: String = "",
    currentPageUrl: String = "",
    initialShowAddForm: Boolean = false,
    loggedInSiteKeys: Set<String> = emptySet(),
    faviconLookup: (String) -> ImageBitmap? = { null },
    onRequestFavicon: (String) -> Unit = {},
    onOpenUrl: ((String) -> Unit)? = null,
    onUpdateProfileBookmarks: (List<BookmarkItem>) -> Unit,
    onUpdateGlobalBookmarks: ((List<BookmarkItem>) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var scopeTab by remember { mutableIntStateOf(0) } // 0 = 当前窗口, 1 = 全局书签
    var showAddForm by remember(initialShowAddForm) { mutableStateOf(initialShowAddForm) }
    var showImportForm by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var newUrl by remember { mutableStateOf("") }
    var importText by remember { mutableStateOf("") }
    var feedbackMsg by remember { mutableStateOf<String?>(null) }

    val activeList = if (scopeTab == 0) profileBookmarks else globalBookmarks
    val canEditActive = scopeTab == 0 || (allowEditGlobal && onUpdateGlobalBookmarks != null)
    val normalizedCurrentUrl = ProfileBrowserDataStore.normalizeBookmarkUrl(currentPageUrl)
    val isCurrentBookmarked = normalizedCurrentUrl.isNotBlank() && profileBookmarks.any {
        it.url.trimEnd('/').equals(normalizedCurrentUrl.trimEnd('/'), ignoreCase = true)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PaperWhite,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SheetHeaderRow(
                title = "自定义书签",
                subtitle = "窗口 ${profileBookmarks.size} · 全局 ${globalBookmarks.size}",
                badgeText = if (bookmarksEnabled) "仅自定义" else "已同步",
                badgeBg = if (bookmarksEnabled) VertexSkySoft else DiamondEmeraldSoft,
                badgeFg = if (bookmarksEnabled) VertexSky else DiamondEmeraldText,
                onDismiss = onDismiss
            )

            VertexSegmentedControl(
                options = listOf("当前窗口 (${profileBookmarks.size})", "全局书签 (${globalBookmarks.size})"),
                selectedIndex = scopeTab,
                onSelect = {
                    scopeTab = it
                    feedbackMsg = null
                }
            )

            // Quick Actions Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (normalizedCurrentUrl.isNotBlank() && scopeTab == 0) {
                    VertexSoftSkyButton(
                        text = if (isCurrentBookmarked) "取消收藏" else "收藏当前页",
                        icon = Icons.Outlined.Star,
                        onClick = {
                            val updated = if (isCurrentBookmarked) {
                                profileBookmarks.filterNot {
                                    it.url.trimEnd('/').equals(normalizedCurrentUrl.trimEnd('/'), ignoreCase = true)
                                }
                            } else {
                                ProfileBrowserDataStore.mergeBookmarks(
                                    listOf(
                                        BookmarkItem(
                                            title = currentPageTitle.ifBlank {
                                                ProfileBrowserDataStore.extractHost(normalizedCurrentUrl).removePrefix("www.")
                                            },
                                            url = normalizedCurrentUrl
                                        )
                                    ) + profileBookmarks,
                                    emptyList()
                                )
                            }
                            onUpdateProfileBookmarks(updated)
                            feedbackMsg = if (isCurrentBookmarked) "已移出书签" else "已收藏当前页"
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
                if (canEditActive) {
                    VertexSecondaryButton(
                        text = "添加",
                        icon = Icons.Outlined.Add,
                        onClick = {
                            showAddForm = !showAddForm
                            if (showAddForm) showImportForm = false
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    )
                    VertexSecondaryButton(
                        text = "批量导入",
                        icon = Icons.Outlined.FileDownload,
                        onClick = {
                            showImportForm = !showImportForm
                            if (showImportForm) showAddForm = false
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            if (feedbackMsg != null) {
                Text(
                    text = feedbackMsg!!,
                    color = VertexSky,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Add Single Bookmark Form (with live official icon preview)
            AnimatedVisibility(visible = showAddForm && canEditActive) {
                val previewNormalizedUrl = ProfileBrowserDataStore.normalizeBookmarkUrl(newUrl)
                val previewTitle = newTitle.trim().ifBlank {
                    ProfileBrowserDataStore.extractHost(previewNormalizedUrl).removePrefix("www.").ifBlank { "新快捷站点" }
                }
                val previewBuiltIn = if (previewNormalizedUrl.isNotBlank()) {
                    QuickAccessEngine.matchBuiltInBrand(previewNormalizedUrl)
                } else null
                val previewBitmap = if (previewNormalizedUrl.isNotBlank()) faviconLookup(previewNormalizedUrl) else null
                val previewMatched = previewBuiltIn != null || previewBitmap != null

                SwissCard(shape = RoundedCornerShape(15.dp), containerColor = Alabaster) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SiteBrandIcon(
                                url = previewNormalizedUrl,
                                title = previewTitle,
                                containerSize = 34.dp,
                                cornerRadius = 10.dp,
                                iconSize = 18.dp,
                                containerColor = PaperWhite,
                                faviconBitmap = previewBitmap,
                                onRequestFavicon = onRequestFavicon
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                Text(
                                    text = previewTitle,
                                    color = InkPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        previewNormalizedUrl.isBlank() -> "输入网址自动匹配图标"
                                        previewMatched -> "已匹配官网图标"
                                        else -> "保存后自动抓取图标"
                                    },
                                    color = if (previewMatched) DiamondEmeraldText else InkTertiary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (scopeTab == 0) {
                                Surface(
                                    color = DiamondEmeraldSoft,
                                    shape = CircleShape
                                ) {
                                    Text(
                                        text = "同步首页",
                                        color = DiamondEmeraldText,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp)
                                    )
                                }
                            }
                        }
                        InsetDivider(startIndent = 0.dp)
                        CompactTextField(
                            value = newTitle,
                            onValueChange = { newTitle = it },
                            label = "书签名称",
                            placeholder = "例如 GitHub"
                        )
                        CompactTextField(
                            value = newUrl,
                            onValueChange = { newUrl = it },
                            label = "网址 URL",
                            placeholder = "https://github.com"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (scopeTab == 0) "同步至起始页网格" else "全环境共享书签",
                                color = InkTertiary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            VertexPrimaryButton(
                                text = "保存书签",
                                onClick = {
                                    val url = ProfileBrowserDataStore.normalizeBookmarkUrl(newUrl)
                                    if (url.isEmpty()) {
                                        feedbackMsg = "请输入有效网址"
                                        return@VertexPrimaryButton
                                    }
                                    val title = newTitle.trim().ifBlank {
                                        ProfileBrowserDataStore.extractHost(url).removePrefix("www.")
                                    }
                                    val merged = ProfileBrowserDataStore.mergeBookmarks(
                                        activeList + BookmarkItem(title = title, url = url),
                                        emptyList()
                                    )
                                    if (scopeTab == 0) onUpdateProfileBookmarks(merged)
                                    else onUpdateGlobalBookmarks?.invoke(merged)
                                    onRequestFavicon(url)
                                    newTitle = ""
                                    newUrl = ""
                                    showAddForm = false
                                    feedbackMsg = "已添加书签"
                                }
                            )
                        }
                    }
                }
            }

            // Batch Import Form (supports HTML bookmarks / Title | URL / URL per line / JSON)
            AnimatedVisibility(visible = showImportForm && canEditActive) {
                SwissCard(shape = RoundedCornerShape(14.dp), containerColor = Alabaster) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactTextField(
                            value = importText,
                            onValueChange = { importText = it },
                            label = "书签文本或 HTML",
                            placeholder = "TikTok | https://www.tiktok.com\nhttps://sellercentral.amazon.com",
                            singleLine = false,
                            minLines = 4
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            VertexPrimaryButton(
                                text = "解析导入",
                                onClick = {
                                    val parsed = ProfileBrowserDataStore.parseBookmarksImport(importText)
                                    if (parsed.isEmpty()) {
                                        feedbackMsg = "未识别有效书签"
                                        return@VertexPrimaryButton
                                    }
                                    val merged = ProfileBrowserDataStore.mergeBookmarks(activeList + parsed, emptyList())
                                    if (scopeTab == 0) onUpdateProfileBookmarks(merged)
                                    else onUpdateGlobalBookmarks?.invoke(merged)
                                    importText = ""
                                    showImportForm = false
                                    feedbackMsg = "已导入 ${parsed.size} 条书签"
                                }
                            )
                        }
                    }
                }
            }

            if (activeList.isEmpty()) {
                SwissCard(shape = RoundedCornerShape(16.dp), containerColor = Alabaster) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 26.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Outlined.BookmarkBorder, contentDescription = null, tint = InkTertiary, modifier = Modifier.size(24.dp))
                        Text(
                            text = if (scopeTab == 0) "暂无窗口书签" else "暂无全局书签",
                            color = InkSecondary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (scopeTab == 0) "支持单条添加或批量导入" else "在窗口偏好中统一维护",
                            color = InkTertiary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                SwissCard(shape = RoundedCornerShape(16.dp)) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                    ) {
                        itemsIndexed(activeList, key = { _, bm -> bm.id }) { idx, bm ->
                            if (idx > 0) InsetDivider()
                            val bmSiteKey = QuickAccessEngine.siteKeyForUrl(bm.url)
                            val isLoggedIn = bmSiteKey.isNotEmpty() && bmSiteKey in loggedInSiteKeys
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = onOpenUrl != null) {
                                        onOpenUrl?.invoke(bm.url)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SiteBrandIcon(
                                    url = bm.url,
                                    title = bm.title,
                                    containerSize = 34.dp,
                                    cornerRadius = 10.dp,
                                    iconSize = 19.dp,
                                    faviconBitmap = faviconLookup(bm.url),
                                    onRequestFavicon = onRequestFavicon
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = bm.title,
                                        color = InkPrimary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = bm.url.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/'),
                                        color = InkTertiary,
                                        fontFamily = AtelierMonoFamily,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isLoggedIn) {
                                    Surface(
                                        color = DiamondEmeraldSoft,
                                        shape = CircleShape
                                    ) {
                                        Text(
                                            text = "已登录",
                                            color = DiamondEmeraldText,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (canEditActive) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                val updated = activeList.filterNot { it.id == bm.id }
                                                if (scopeTab == 0) onUpdateProfileBookmarks(updated)
                                                else onUpdateGlobalBookmarks?.invoke(updated)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "删除书签",
                                            tint = InkTertiary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Per-profile Saved Passwords & Account Credentials sheet (RoxyBrowser parity).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserPasswordsSheet(
    savedLogins: List<SavedLoginEntry>,
    forbidSavePassword: Boolean,
    accountLoginUrl: String,
    accountUsername: String,
    accountPassword: String,
    accountTotpSecret: String,
    onCopyText: (label: String, text: String) -> Unit,
    onAddLogin: (origin: String, username: String, password: String) -> Unit,
    onDeleteLogin: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var search by remember { mutableStateOf("") }
    var showAddForm by remember { mutableStateOf(false) }
    var newOrigin by remember { mutableStateOf("") }
    var newUser by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var showAccountPass by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val revealedIds = remember { mutableStateMapOf<String, Boolean>() }

    val filtered = remember(savedLogins, search) {
        val q = search.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) savedLogins
        else savedLogins.filter {
            it.origin.lowercase(Locale.ROOT).contains(q) ||
                it.username.lowercase(Locale.ROOT).contains(q)
        }
    }
    val hasProfileAccount = accountUsername.isNotBlank() || accountPassword.isNotBlank() || accountTotpSecret.isNotBlank()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PaperWhite,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SheetHeaderRow(
                title = "密码管理",
                subtitle = if (forbidSavePassword) "已禁止自动保存新密码" else "支持保存与自动填充",
                badgeText = if (forbidSavePassword) "已禁止" else "允许保存",
                badgeBg = if (forbidSavePassword) DiamondAmberSoft else DiamondEmeraldSoft,
                badgeFg = if (forbidSavePassword) DiamondAmberText else DiamondEmeraldText,
                onDismiss = onDismiss
            )

            // Pre-configured RoxyBrowser Platform Account Card (if configured in Profile Editor)
            if (hasProfileAccount) {
                val totpCode = remember(accountTotpSecret) { RoxyUtils.computeTotpCode(accountTotpSecret) }
                SwissCard(shape = RoundedCornerShape(14.dp), containerColor = Alabaster) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("窗口预设账号", color = InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            if (accountLoginUrl.isNotBlank()) {
                                Text(
                                    text = ProfileBrowserDataStore.extractHost(accountLoginUrl),
                                    color = InkTertiary,
                                    fontFamily = AtelierMonoFamily,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (accountUsername.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = accountUsername,
                                    color = InkSecondary,
                                    fontFamily = AtelierMonoFamily,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "复制账号",
                                    color = VertexSky,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { onCopyText("账号", accountUsername) }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (accountPassword.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (showAccountPass) accountPassword else "••••••••••••",
                                    color = InkSecondary,
                                    fontFamily = AtelierMonoFamily,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (showAccountPass) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = "显隐密码",
                                        tint = InkTertiary,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable { showAccountPass = !showAccountPass }
                                    )
                                    Text(
                                        text = "复制密码",
                                        color = VertexSky,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { onCopyText("密码", accountPassword) }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        if (totpCode != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "2FA · ${totpCode.take(3)} ${totpCode.drop(3)}",
                                    color = InkPrimary,
                                    fontFamily = AtelierMonoFamily,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "复制验证码",
                                    color = VertexSky,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { onCopyText("2FA", totpCode) }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    SheetSearchBar(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = "搜索站点或账号"
                    )
                }
                if (!forbidSavePassword) {
                    VertexSecondaryButton(
                        text = "新增",
                        icon = Icons.Outlined.Add,
                        onClick = { showAddForm = !showAddForm },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp)
                    )
                }
                if (savedLogins.isNotEmpty()) {
                    VertexSecondaryButton(
                        text = if (confirmClear) "确认清空" else "清空",
                        textColor = DiamondRose,
                        borderColor = DiamondRoseBorder,
                        containerColor = DiamondRoseSoft,
                        onClick = {
                            if (confirmClear) {
                                onClearAll()
                                confirmClear = false
                            } else {
                                confirmClear = true
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 9.dp)
                    )
                }
            }

            AnimatedVisibility(visible = showAddForm && !forbidSavePassword) {
                SwissCard(shape = RoundedCornerShape(14.dp), containerColor = Alabaster) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactTextField(
                            value = newOrigin,
                            onValueChange = { newOrigin = it },
                            label = "网站地址",
                            placeholder = "https://www.tiktok.com"
                        )
                        CompactTextField(
                            value = newUser,
                            onValueChange = { newUser = it },
                            label = "账号 / 邮箱",
                            placeholder = "user@example.com"
                        )
                        CompactTextField(
                            value = newPass,
                            onValueChange = { newPass = it },
                            label = "密码",
                            placeholder = "登录密码"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            VertexPrimaryButton(
                                text = "保存凭据",
                                onClick = {
                                    if (newOrigin.isNotBlank() && newPass.isNotEmpty()) {
                                        onAddLogin(newOrigin, newUser, newPass)
                                        newOrigin = ""
                                        newUser = ""
                                        newPass = ""
                                        showAddForm = false
                                    }
                                }
                            )
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                SwissCard(shape = RoundedCornerShape(16.dp), containerColor = Alabaster) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Outlined.Key, contentDescription = null, tint = InkTertiary, modifier = Modifier.size(22.dp))
                        Text(
                            text = if (savedLogins.isEmpty()) "暂无已保存密码" else "无匹配凭据",
                            color = InkSecondary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (forbidSavePassword) "可在偏好允许保存密码" else "网页登录时将提示保存",
                            color = InkTertiary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                SwissCard(shape = RoundedCornerShape(16.dp)) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                    ) {
                        itemsIndexed(filtered, key = { _, item -> item.id }) { idx, item ->
                            if (idx > 0) InsetDivider()
                            val revealed = revealedIds[item.id] == true
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = ProfileBrowserDataStore.extractHost(item.origin).ifBlank { item.origin },
                                        color = InkPrimary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.username.ifBlank { "（无用户名）" },
                                        color = InkSecondary,
                                        fontFamily = AtelierMonoFamily,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (revealed) item.password else "••••••••",
                                        color = InkTertiary,
                                        fontFamily = AtelierMonoFamily,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .clickable { revealedIds[item.id] = !revealed },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (revealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                            contentDescription = "显隐密码",
                                            tint = InkSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .clickable { onCopyText("密码", item.password) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ContentCopy,
                                            contentDescription = "复制密码",
                                            tint = VertexSky,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .clickable { onDeleteLogin(item.id) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "删除密码",
                                            tint = InkTertiary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatHistoryTime(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    val nowCal = Calendar.getInstance()
    val targetCal = Calendar.getInstance().apply { timeInMillis = epochMs }
    val sameDay = nowCal.get(Calendar.YEAR) == targetCal.get(Calendar.YEAR) &&
        nowCal.get(Calendar.DAY_OF_YEAR) == targetCal.get(Calendar.DAY_OF_YEAR)
    val pattern = if (sameDay) "HH:mm" else "MM-dd HH:mm"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(epochMs))
}
