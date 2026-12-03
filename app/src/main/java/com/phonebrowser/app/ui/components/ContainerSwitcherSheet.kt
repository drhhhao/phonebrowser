package com.phonebrowser.app.ui.components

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonebrowser.app.data.model.ContainerListResponse
import com.phonebrowser.app.data.model.ContainerSummaryItem
import com.phonebrowser.app.data.model.ControlActionResponse
import com.phonebrowser.app.data.model.IpCollisionLevel
import com.phonebrowser.app.data.model.LocaleCatalog
import com.phonebrowser.app.data.model.ProxyBindingMode
import com.phonebrowser.app.data.model.WorkspaceContainerState
import com.phonebrowser.app.ui.theme.Alabaster
import com.phonebrowser.app.ui.theme.AppIcons
import com.phonebrowser.app.ui.theme.AtelierMonoFamily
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
import kotlinx.coroutines.launch

/**
 * In-browser Multi-Container Switcher Sheet (Screen 2).
 *
 * Pure UI + callbacks so it is 100% safe to run inside the isolated `:browser0` process
 * without ever touching main-process singletons (Red Line #1).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContainerSwitcherSheet(
    currentProfileId: String,
    currentTabCount: Int,
    onFetchContainers: suspend () -> ContainerListResponse?,
    onCloseSuspendedContainer: suspend (profileId: String) -> ControlActionResponse?,
    onWorkspaceCountChanged: (Int) -> Unit,
    onSelectContainerToSwitch: (targetProfileId: String) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var response by remember { mutableStateOf<ContainerListResponse?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var switchingDispatched by remember { mutableStateOf(false) }
    val closingIds = remember { mutableStateMapOf<String, Boolean>() }

    suspend fun reloadList(showLoading: Boolean = false) {
        if (showLoading) loading = true
        loadError = null
        val resp = onFetchContainers()
        loading = false
        if (resp == null || !resp.ok) {
            loadError = resp?.lastError ?: "无法连接主进程工作台"
        } else {
            response = resp
            onWorkspaceCountChanged(resp.workspaceCount.coerceAtLeast(1))
        }
    }

    LaunchedEffect(Unit) {
        reloadList(showLoading = true)
    }

    val workspaceContainers = response?.workspaceContainers.orEmpty()
    val quickOpenContainers = response?.quickOpenContainers.orEmpty()
    val filteredQuickOpen = remember(quickOpenContainers, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            quickOpenContainers
        } else {
            quickOpenContainers.filter { item ->
                val zhCountry = item.countryCode.takeIf { it.length == 2 }
                    ?.let { LocaleCatalog.findCountry(it)?.zhName?.lowercase() }
                    .orEmpty()
                item.profileName.lowercase().contains(q) ||
                    item.countryCode.lowercase().contains(q) ||
                    zhCountry.contains(q) ||
                    item.city.lowercase().contains(q) ||
                    item.exitIp.lowercase().contains(q) ||
                    item.groupName.lowercase().contains(q) ||
                    item.platform.lowercase().contains(q)
            }
        }
    }

    val healthLevel = response?.isolationReport?.level ?: IpCollisionLevel.NONE

    VertexBottomSheetContainer(
        title = "多开工作台",
        headerSubtitle = "独立进程 · 隔离热切",
        subtitleMonospace = false,
        headerTrailing = {
            if (response != null) {
                IsolationHealthPill(level = healthLevel)
            }
        },
        onDismiss = onDismiss,
        sheetState = sheetState
    ) { dismissAnimated ->
        DrawerCrosshairDivider()

        when {
            loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            color = InkPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "读取工作台状态",
                            color = InkTertiary,
                            fontSize = 12.5.sp
                        )
                    }
                }
            }

            loadError != null && response == null -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = loadError ?: "读取容器列表失败",
                        color = DiamondRose,
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    VertexSecondaryButton(
                        text = "重试",
                        onClick = { scope.launch { reloadList(showLoading = true) } }
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.74f),
                    contentPadding = PaddingValues(top = 10.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Section 1: Workspace Active & Suspended Containers
                    item(key = "ws_sec_hdr") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = "已开容器",
                                    color = InkSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${workspaceContainers.size}",
                                    color = InkPrimary,
                                    fontFamily = AtelierMonoFamily,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "点卡片热切",
                                color = InkTertiary,
                                fontSize = 11.5.sp,
                                maxLines = 1
                            )
                        }
                    }

                    items(workspaceContainers, key = { "ws_${it.profileId}" }) { item ->
                        val isActive = item.workspaceState == WorkspaceContainerState.ACTIVE ||
                            item.profileId == currentProfileId
                        val displayTabCount = if (item.profileId == currentProfileId) {
                            currentTabCount.coerceAtLeast(1)
                        } else {
                            item.tabCount.coerceAtLeast(1)
                        }
                        val isClosing = closingIds[item.profileId] == true

                        WorkspaceContainerCard(
                            item = item,
                            isActive = isActive,
                            tabCount = displayTabCount,
                            isClosing = isClosing,
                            onCardClick = {
                                if (switchingDispatched) return@WorkspaceContainerCard
                                if (isActive) {
                                    switchingDispatched = true
                                    dismissAnimated(onDismiss)
                                } else {
                                    switchingDispatched = true
                                    onSelectContainerToSwitch(item.profileId)
                                    onDismiss()
                                }
                            },
                            onCloseSuspended = {
                                if (isActive || isClosing) return@WorkspaceContainerCard
                                scope.launch {
                                    closingIds[item.profileId] = true
                                    val res = onCloseSuspendedContainer(item.profileId)
                                    closingIds.remove(item.profileId)
                                    if (res?.ok == true) {
                                        onShowMessage("已关闭 ${item.profileName}")
                                        reloadList(showLoading = false)
                                    } else {
                                        onShowMessage(res?.lastError ?: "关闭容器失败")
                                    }
                                }
                            },
                            modifier = Modifier.padding(horizontal = 18.dp)
                        )
                    }

                    // Swiss Hatch Architectural Band
                    item(key = "switcher_hatch") {
                        Spacer(Modifier.height(4.dp))
                        SwissHatchDivider()
                        Spacer(Modifier.height(2.dp))
                    }

                    // Section 2: Quick Open Closed Containers
                    item(key = "qo_sec_hdr") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "快速新开",
                                color = InkSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "点击预检加入",
                                color = InkTertiary,
                                fontSize = 11.5.sp,
                                maxLines = 1
                            )
                        }
                    }

                    item(key = "qo_search") {
                        VertexSearchField(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            placeholder = "搜索容器或国家",
                            matchCount = if (searchQuery.isNotBlank()) filteredQuickOpen.size else null,
                            modifier = Modifier.padding(horizontal = 18.dp)
                        )
                    }

                    item(key = "qo_list_card") {
                        if (quickOpenContainers.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "全部容器均已在工作台打开",
                                    color = InkTertiary,
                                    fontSize = 12.5.sp
                                )
                            }
                        } else if (filteredQuickOpen.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "未找到匹配容器",
                                    color = InkTertiary,
                                    fontSize = 12.5.sp
                                )
                            }
                        } else {
                            SwissCard(
                                shape = RoundedCornerShape(15.dp),
                                shadowElevation = 1.dp,
                                modifier = Modifier.padding(horizontal = 18.dp)
                            ) {
                                filteredQuickOpen.forEachIndexed { idx, item ->
                                    if (idx > 0) InsetDivider(startIndent = 12.dp)
                                    QuickOpenContainerRow(
                                        item = item,
                                        searchQuery = searchQuery,
                                        onClick = {
                                            if (switchingDispatched) return@QuickOpenContainerRow
                                            switchingDispatched = true
                                            onSelectContainerToSwitch(item.profileId)
                                            onDismiss()
                                        }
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

@Composable
private fun IsolationHealthPill(level: IpCollisionLevel) {
    val (bg, border, dot, fg) = when (level) {
        IpCollisionLevel.NONE -> QuadTint(
            DiamondEmeraldSoft,
            Color(0x3310B981),
            DiamondEmerald,
            DiamondEmeraldText
        )
        IpCollisionLevel.SAME_CIDR24,
        IpCollisionLevel.MULTI_DIRECT -> QuadTint(
            DiamondAmberSoft,
            Color(0x47EA580C),
            DiamondAmber,
            DiamondAmberText
        )
        IpCollisionLevel.EXACT_IP -> QuadTint(
            DiamondRoseSoft,
            DiamondRoseBorder,
            DiamondRose,
            DiamondRose
        )
    }
    Surface(
        color = bg,
        shape = CircleShape,
        border = BorderStroke(1.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            DiamondDot(color = dot, size = 5.dp)
            Text(
                text = level.label,
                color = fg,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WorkspaceContainerCard(
    item: ContainerSummaryItem,
    isActive: Boolean,
    tabCount: Int,
    isClosing: Boolean,
    onCardClick: () -> Unit,
    onCloseSuspended: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isAmberWarn = !isActive && (
        item.collisionLevel == IpCollisionLevel.SAME_CIDR24 ||
            item.collisionLevel == IpCollisionLevel.MULTI_DIRECT
        )
    val isRoseWarn = !isActive && item.collisionLevel == IpCollisionLevel.EXACT_IP

    val cardBg = when {
        isActive -> Color(0xFFFBFEFC)
        isRoseWarn -> DiamondRoseSoft.copy(alpha = 0.4f)
        isAmberWarn -> Color(0xFFFFFCF9)
        else -> PaperWhite
    }
    val cardBorder = when {
        isActive -> Color(0x5710B981)
        isRoseWarn -> DiamondRoseBorder
        isAmberWarn -> Color(0x47EA580C)
        else -> SwissLine
    }

    SwissCard(
        shape = RoundedCornerShape(15.dp),
        containerColor = cardBg,
        borderColor = cardBorder,
        shadowElevation = 1.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !isClosing, onClick = onCardClick)
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CountryFlagBadge(
                countryCode = item.countryCode.ifBlank { null },
                statusColor = if (isActive) DiamondEmerald else VertexSky,
                size = 38.dp
            )

            Spacer(Modifier.width(10.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = item.profileName,
                        color = InkPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isActive) {
                        StateDiamondChip(
                            text = "使用中",
                            bg = DiamondEmeraldSoft,
                            border = Color(0x3310B981),
                            dot = DiamondEmerald,
                            fg = DiamondEmeraldText
                        )
                    } else {
                        StateDiamondChip(
                            text = "已挂起",
                            bg = VertexSkySoft,
                            border = Color(0x282563EB),
                            dot = VertexSky,
                            fg = VertexSky
                        )
                    }
                    if (isAmberWarn) {
                        MicroTagChip(
                            text = item.collisionLevel.label,
                            bg = DiamondAmberSoft,
                            border = Color(0x38EA580C),
                            fg = DiamondAmberText
                        )
                    } else if (isRoseWarn) {
                        MicroTagChip(
                            text = "同IP",
                            bg = DiamondRoseSoft,
                            border = DiamondRoseBorder,
                            fg = DiamondRose
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val ipText = item.exitIp.ifBlank {
                        if (item.proxyMode == ProxyBindingMode.DIRECT) "直连出口" else "已锁定"
                    }
                    Text(
                        text = ipText,
                        color = InkSecondary,
                        fontFamily = AtelierMonoFamily,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "|",
                        color = SwissLine,
                        fontSize = 11.sp
                    )
                    Text(
                        text = "$tabCount 标签",
                        color = InkTertiary,
                        fontFamily = AtelierMonoFamily,
                        fontSize = 11.5.sp,
                        maxLines = 1
                    )
                }
            }

            if (isActive) {
                Icon(
                    imageVector = AppIcons.Check,
                    contentDescription = "使用中",
                    tint = DiamondEmeraldText,
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .size(18.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Alabaster)
                        .border(1.dp, SwissLine, RoundedCornerShape(9.dp))
                        .springClickable(enabled = !isClosing, haptic = true, onClick = onCloseSuspended),
                    contentAlignment = Alignment.Center
                ) {
                    if (isClosing) {
                        CircularProgressIndicator(
                            color = VertexSky,
                            strokeWidth = 1.8.dp,
                            modifier = Modifier.size(14.dp)
                        )
                    } else {
                        Icon(
                            imageVector = AppIcons.PowerSettingsNew,
                            contentDescription = "关闭容器",
                            tint = InkSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickOpenContainerRow(
    item: ContainerSummaryItem,
    searchQuery: String,
    onClick: () -> Unit
) {
    val isExactCollision = item.collisionLevel == IpCollisionLevel.EXACT_IP
    val isAmberWarn = item.collisionLevel == IpCollisionLevel.SAME_CIDR24 ||
        item.collisionLevel == IpCollisionLevel.MULTI_DIRECT

    val rowBg = if (isExactCollision) DiamondRoseSoft.copy(alpha = 0.58f) else PaperWhite
    val proxyLabel = when (item.proxyMode) {
        ProxyBindingMode.DIRECT -> "直连"
        ProxyBindingMode.DYNAMIC_TEMPLATE,
        ProxyBindingMode.DYNAMIC_API_POOL -> "动态住宅"
        ProxyBindingMode.MANUAL,
        ProxyBindingMode.POOL_NODE -> if (item.canRotateIpWhenClosed) "动态住宅" else "静态节点"
    }
    val ipPart = when {
        item.proxyMode == ProxyBindingMode.DIRECT -> "本机出口"
        item.exitIp.isNotBlank() -> item.exitIp
        else -> "待检测"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CountryFlagBadge(
            countryCode = item.countryCode.ifBlank { null },
            statusColor = when {
                isExactCollision -> DiamondRose
                isAmberWarn -> DiamondAmber
                else -> null
            },
            size = 34.dp
        )

        Spacer(Modifier.width(10.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = buildHighlightedText(item.profileName, searchQuery),
                    color = InkPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isExactCollision) {
                    MicroTagChip(
                        text = "同IP",
                        bg = DiamondRoseSoft,
                        border = DiamondRoseBorder,
                        fg = DiamondRose
                    )
                } else if (isAmberWarn) {
                    MicroTagChip(
                        text = item.collisionLevel.label,
                        bg = DiamondAmberSoft,
                        border = Color(0x38EA580C),
                        fg = DiamondAmberText
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = proxyLabel,
                    color = InkTertiary,
                    fontSize = 11.5.sp,
                    maxLines = 1
                )
                Text(
                    text = "·",
                    color = InkTertiary,
                    fontSize = 11.5.sp
                )
                Text(
                    text = ipPart,
                    color = if (isExactCollision) DiamondRose else InkTertiary,
                    fontFamily = if (item.proxyMode != ProxyBindingMode.DIRECT && item.exitIp.isNotBlank()) AtelierMonoFamily else null,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (isExactCollision) DiamondRoseSoft else Alabaster)
                .border(
                    1.dp,
                    if (isExactCollision) DiamondRoseBorder else SwissLine,
                    RoundedCornerShape(8.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = AppIcons.Add,
                contentDescription = "加入工作台",
                tint = if (isExactCollision) DiamondRose else InkSecondary,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
private fun StateDiamondChip(
    text: String,
    bg: Color,
    border: Color,
    dot: Color,
    fg: Color
) {
    Surface(
        color = bg,
        shape = CircleShape,
        border = BorderStroke(0.8.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.5.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.5.dp)
        ) {
            DiamondDot(color = dot, size = 4.5.dp)
            Text(
                text = text,
                color = fg,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MicroTagChip(
    text: String,
    bg: Color,
    border: Color,
    fg: Color
) {
    Surface(
        color = bg,
        shape = CircleShape,
        border = BorderStroke(0.8.dp, border)
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

private data class QuadTint(
    val bg: Color,
    val border: Color,
    val dot: Color,
    val fg: Color
)
