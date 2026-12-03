package com.phonebrowser.app.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonebrowser.app.browser.BrowserSlotManager
import com.phonebrowser.app.data.model.LocaleCatalog
import com.phonebrowser.app.data.model.ProxyNode
import com.phonebrowser.app.data.model.ProxyProtocol
import com.phonebrowser.app.data.storage.ProfileRepository
import com.phonebrowser.app.proxy.DynamicIpFetcher
import com.phonebrowser.app.proxy.ProxyChecker
import com.phonebrowser.app.proxy.ProxyParser
import com.phonebrowser.app.ui.components.CompactTextField
import com.phonebrowser.app.ui.components.CountryFlagBadge
import com.phonebrowser.app.ui.components.DiamondDot
import com.phonebrowser.app.ui.components.DrawerCrosshairDivider
import com.phonebrowser.app.ui.components.DropdownSelector
import com.phonebrowser.app.ui.components.InsetDivider
import com.phonebrowser.app.ui.components.SwissCard
import com.phonebrowser.app.ui.components.VertexBottomSheetContainer
import com.phonebrowser.app.ui.components.VertexPrimaryButton
import com.phonebrowser.app.ui.components.VertexSearchField
import com.phonebrowser.app.ui.components.VertexSecondaryButton
import com.phonebrowser.app.ui.components.buildHighlightedText
import com.phonebrowser.app.ui.components.springClickable
import com.phonebrowser.app.ui.theme.Alabaster
import com.phonebrowser.app.ui.theme.AppIcons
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
import com.phonebrowser.app.ui.theme.SwissLineSoft
import com.phonebrowser.app.ui.theme.VertexSky
import com.phonebrowser.app.ui.theme.VertexSkySoft
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class ProxyNodeVisual(
    val countryCode: String?,
    val countryZh: String?,
    val headline: String,
    val latencyBadge: String,
    val ipOrHint: String,
    val gateway: String,
    val canRotate: Boolean,
    val isOnline: Boolean,
    val isError: Boolean,
    val isInferred: Boolean,
    val latencyMs: Long,
    val statusDotColor: Color
)

fun resolveProxyNodeVisual(node: ProxyNode): ProxyNodeVisual {
    val exit = node.lastExitIp
    val verifiedCc = exit?.countryCode?.trim()?.uppercase()?.takeIf { it.length == 2 }
    val inferredCc = if (verifiedCc == null) {
        LocaleCatalog.inferCountryCodeFromCredentials(node.username, node.password)
    } else null
    val cc = verifiedCc ?: inferredCc
    val countryZh = cc?.let { LocaleCatalog.findCountry(it)?.zhName }
    val isOnline = exit?.isSuccess == true
    val isError = exit?.error != null
    val isInferred = verifiedCc == null && inferredCc != null
    val canRotate = node.refreshUrl.isNotBlank() ||
        ProxyParser.hasEmbeddedSessionToken(node.username, node.password)

    val headline = when {
        isOnline -> listOfNotNull(
            countryZh ?: cc,
            exit?.city?.takeIf { it.isNotBlank() }
        ).joinToString(" · ").ifBlank { node.name }
        isError -> if (countryZh != null) "$countryZh · 异常" else "未知地区 · 异常"
        isInferred -> "$countryZh · 待测速"
        else -> "未检测地区 · 待测速"
    }

    val latencyBadge = when {
        isOnline -> "${exit?.latencyMs ?: 0}ms"
        isError -> if (exit?.error?.contains("超时", ignoreCase = true) == true ||
            exit?.error?.contains("timeout", ignoreCase = true) == true
        ) "超时" else "异常"
        else -> "待测速"
    }

    val ipOrHint = when {
        isOnline -> exit?.ip.orEmpty().ifBlank { "${node.host}:${node.port}" }
        isError -> exit?.error?.take(18) ?: "连接失败"
        isInferred -> "账密推断地区"
        else -> "点击测速识别地区"
    }

    val dotColor = when {
        isOnline && (exit?.latencyMs ?: 0L) >= 800L -> DiamondAmber
        isOnline -> DiamondEmerald
        isError -> DiamondRose
        else -> InkTertiary
    }

    return ProxyNodeVisual(
        countryCode = cc,
        countryZh = countryZh,
        headline = headline,
        latencyBadge = latencyBadge,
        ipOrHint = ipOrHint,
        gateway = "${node.host}:${node.port}",
        canRotate = canRotate,
        isOnline = isOnline,
        isError = isError,
        isInferred = isInferred,
        latencyMs = exit?.latencyMs ?: -1L,
        statusDotColor = dotColor
    )
}

fun matchesProxyNodeQuery(node: ProxyNode, visual: ProxyNodeVisual, query: String): Boolean {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return true
    return visual.headline.lowercase().contains(q) ||
        (visual.countryCode?.lowercase()?.contains(q) == true) ||
        (visual.countryZh?.lowercase()?.contains(q) == true) ||
        visual.ipOrHint.lowercase().contains(q) ||
        visual.gateway.lowercase().contains(q) ||
        node.name.lowercase().contains(q) ||
        node.protocol.label.lowercase().contains(q)
}

/**
 * Shared top information tier for two-tier node cards and node switcher rows.
 */
@Composable
fun ProxyNodeInfoBody(
    node: ProxyNode,
    visual: ProxyNodeVisual,
    highlightQuery: String = "",
    trailingContent: (@Composable () -> Unit)? = null
) {
    val badgeBg = when {
        visual.isError -> DiamondRoseSoft
        visual.isOnline && visual.latencyMs >= 800L -> DiamondAmberSoft
        visual.isOnline -> DiamondEmeraldSoft
        else -> Alabaster
    }
    val badgeBorder = when {
        visual.isError -> DiamondRoseBorder
        visual.isOnline && visual.latencyMs >= 800L -> Color(0x33EA580C)
        visual.isOnline -> Color(0x3310B981)
        else -> SwissLine
    }
    val badgeTextColor = when {
        visual.isError -> DiamondRose
        visual.isOnline && visual.latencyMs >= 800L -> DiamondAmberText
        visual.isOnline -> DiamondEmeraldText
        else -> InkTertiary
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        CountryFlagBadge(
            countryCode = visual.countryCode,
            statusColor = visual.statusDotColor,
            size = 40.dp
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text(
                    text = buildHighlightedText(visual.headline, highlightQuery),
                    color = if (visual.isError) DiamondRose else InkPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = badgeBg,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, badgeBorder)
                ) {
                    Text(
                        text = visual.latencyBadge,
                        color = badgeTextColor,
                        fontFamily = AtelierMonoFamily,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                if (trailingContent != null) {
                    trailingContent()
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Surface(
                    color = Alabaster,
                    shape = RoundedCornerShape(5.dp),
                    border = BorderStroke(1.dp, SwissLine)
                ) {
                    Text(
                        text = node.protocol.label,
                        color = InkSecondary,
                        fontFamily = AtelierMonoFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                    )
                }
                if (visual.canRotate) {
                    Surface(
                        color = VertexSkySoft,
                        shape = RoundedCornerShape(5.dp)
                    ) {
                        Text(
                            text = "动态",
                            color = VertexSky,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                        )
                    }
                }
                Text(
                    text = buildHighlightedText(visual.ipOrHint, highlightQuery),
                    color = when {
                        visual.isError -> DiamondRose
                        visual.isOnline -> InkPrimary
                        else -> InkTertiary
                    },
                    fontFamily = if (visual.isOnline) AtelierMonoFamily else null,
                    fontSize = 12.sp,
                    fontWeight = if (visual.isOnline) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = buildHighlightedText(visual.gateway, highlightQuery),
                color = InkTertiary,
                fontFamily = AtelierMonoFamily,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProxyLibrarySheet(
    repository: ProfileRepository,
    slotManager: BrowserSlotManager? = null,
    selectedNodeId: String? = null,
    onSelectNode: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val nodes by repository.proxyNodes.collectAsState()
    var showBatchImportDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val checkingNodeIds = remember { mutableStateMapOf<String, Boolean>() }

    val visuals = remember(nodes) {
        nodes.map { node -> node to resolveProxyNodeVisual(node) }
    }
    val filtered = remember(visuals, searchQuery) {
        visuals.filter { (node, visual) -> matchesProxyNodeQuery(node, visual, searchQuery) }
    }

    fun isNodeUsedByOpenContainer(targetNodeId: String): Boolean =
        slotManager?.isProxyNodeUsedByOpenContainer(targetNodeId) == true

    VertexBottomSheetContainer(
        title = "已有代理",
        countBadge = nodes.size.toString(),
        onDismiss = onDismiss
    ) { dismissAnimated ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VertexSecondaryButton(
                text = "粘贴剪贴板",
                icon = AppIcons.ContentPaste,
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                    val parsed = ProxyParser.parseBatch(text)
                    if (parsed.isEmpty()) {
                        Toast.makeText(context, "剪贴板无有效账密代理", Toast.LENGTH_SHORT).show()
                    } else {
                        repository.saveProxyNodes(parsed)
                        Toast.makeText(context, "已导入 ${parsed.size} 条代理", Toast.LENGTH_SHORT).show()
                    }
                },
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                modifier = Modifier.weight(1f)
            )
            VertexPrimaryButton(
                text = "批量粘贴账密",
                icon = AppIcons.Add,
                onClick = { showBatchImportDialog = true },
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                modifier = Modifier.weight(1f)
            )
        }

        if (nodes.isNotEmpty()) {
            VertexSearchField(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "搜国家、IP 或域名",
                matchCount = if (searchQuery.isNotBlank()) filtered.size else null,
                modifier = Modifier.padding(horizontal = 18.dp)
            )
            Spacer(Modifier.height(6.dp))
        }

        DrawerCrosshairDivider()

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.66f)
                .padding(horizontal = 18.dp, vertical = 8.dp)
        ) {
            if (nodes.isEmpty()) {
                SwissCard {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("暂无已保存代理", color = InkPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text("每行一条账密自动解析", color = InkSecondary, fontSize = 12.5.sp)
                        Spacer(Modifier.height(4.dp))
                        VertexPrimaryButton(
                            text = "粘贴账密导入",
                            onClick = { showBatchImportDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            } else if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("未找到匹配的代理节点", color = InkTertiary, fontSize = 13.5.sp)
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(filtered, key = { it.first.id }) { (node, visual) ->
                        val isChecking = checkingNodeIds[node.id] == true
                        val isSelected = node.id == selectedNodeId
                        val cardBorder = when {
                            isSelected -> InkPrimary
                            visual.isError -> DiamondRoseBorder
                            else -> SwissLine
                        }
                        val cardBg = when {
                            visual.isError && !isSelected -> DiamondRoseSoft.copy(alpha = 0.45f)
                            isSelected -> Color(0xFFFBFAF8)
                            else -> PaperWhite
                        }
                        val footerBg = when {
                            visual.isError -> DiamondRoseSoft.copy(alpha = 0.72f)
                            else -> Alabaster
                        }

                        SwissCard(
                            shape = RoundedCornerShape(15.dp),
                            containerColor = cardBg,
                            borderColor = cardBorder,
                            modifier = Modifier.animateItem(
                                fadeInSpec = tween(160),
                                placementSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                                fadeOutSpec = tween(120)
                            )
                        ) {
                            Column {
                                Box(modifier = Modifier.padding(horizontal = 13.dp, vertical = 12.dp)) {
                                    ProxyNodeInfoBody(
                                        node = node,
                                        visual = visual,
                                        highlightQuery = searchQuery
                                    )
                                }

                                HorizontalDivider(thickness = 0.7.dp, color = SwissLineSoft)

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(footerBg)
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (visual.canRotate) {
                                            Row(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(9.dp))
                                                    .background(PaperWhite)
                                                    .border(1.dp, SwissLine, RoundedCornerShape(9.dp))
                                                    .springClickable(enabled = !isChecking, haptic = true) {
                                                        if (isNodeUsedByOpenContainer(node.id)) {
                                                            Toast.makeText(
                                                                context,
                                                                "该节点正被已开容器使用，请先关闭容器",
                                                                Toast.LENGTH_LONG
                                                            ).show()
                                                            return@springClickable
                                                        }

                                                        scope.launch {
                                                            checkingNodeIds[node.id] = true
                                                            try {
                                                                val previousIp = node.lastExitIp
                                                                    ?.takeIf { it.isSuccess }
                                                                    ?.ip
                                                                    ?.trim()
                                                                    .orEmpty()
                                                                val usedWebhook = node.refreshUrl.isNotBlank()
                                                                var candidate = node
                                                                if (usedWebhook) {
                                                                    val hook = DynamicIpFetcher.triggerRefreshWebhook(node.refreshUrl)
                                                                    if (hook.isFailure) {
                                                                        Toast.makeText(
                                                                            context,
                                                                            "换 IP 接口调用失败: ${hook.exceptionOrNull()?.message ?: "请求异常"}",
                                                                            Toast.LENGTH_LONG
                                                                        ).show()
                                                                        return@launch
                                                                    }
                                                                    delay(1_200L)
                                                                } else {
                                                                    val (u, p, rot) = ProxyParser.rotateEmbeddedSession(node.username, node.password)
                                                                    if (!rot) {
                                                                        Toast.makeText(context, "该静态节点不支持一键换 IP", Toast.LENGTH_SHORT).show()
                                                                        return@launch
                                                                    }
                                                                    candidate = node.copy(username = u, password = p)
                                                                }

                                                                var info = ProxyChecker.checkEndpoint(candidate.toEndpoint())
                                                                val needWebhookRetry = usedWebhook && (
                                                                    !info.isSuccess ||
                                                                        (previousIp.isNotBlank() && info.ip.trim() == previousIp)
                                                                    )
                                                                if (needWebhookRetry) {
                                                                    delay(1_800L)
                                                                    info = ProxyChecker.checkEndpoint(candidate.toEndpoint())
                                                                    if (info.isSuccess &&
                                                                        previousIp.isNotBlank() &&
                                                                        info.ip.trim() == previousIp
                                                                    ) {
                                                                        Toast.makeText(
                                                                            context,
                                                                            "换 IP 接口已调用，但出口 IP 仍为 ${info.ip}",
                                                                            Toast.LENGTH_LONG
                                                                        ).show()
                                                                        return@launch
                                                                    }
                                                                }
                                                                if (!info.isSuccess) {
                                                                    Toast.makeText(
                                                                        context,
                                                                        "新 IP 检测失败（已保留原节点）: ${info.error ?: "不可达"}",
                                                                        Toast.LENGTH_LONG
                                                                    ).show()
                                                                    return@launch
                                                                }

                                                                if (repository.getProxyNode(node.id) == null) {
                                                                    return@launch
                                                                }
                                                                if (isNodeUsedByOpenContainer(node.id)) {
                                                                    Toast.makeText(
                                                                        context,
                                                                        "该节点正被已开容器使用，请先关闭容器",
                                                                        Toast.LENGTH_LONG
                                                                    ).show()
                                                                    return@launch
                                                                }

                                                                repository.saveProxyNode(candidate.copy(lastExitIp = info))
                                                                Toast.makeText(
                                                                    context,
                                                                    "已切换节点 IP · ${info.ip} (${info.countryCode})",
                                                                    Toast.LENGTH_SHORT
                                                                ).show()
                                                            } finally {
                                                                checkingNodeIds.remove(node.id)
                                                            }
                                                        }
                                                    }
                                                    .padding(horizontal = 9.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = AppIcons.Sync,
                                                    contentDescription = "换IP",
                                                    tint = InkSecondary,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = "换IP",
                                                    color = InkPrimary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }

                                        val nudgeSpeedTest = !visual.isOnline && !visual.isError && !isChecking
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(if (nudgeSpeedTest) VertexSkySoft else PaperWhite)
                                                .border(
                                                    1.dp,
                                                    if (nudgeSpeedTest) Color(0x332563EB) else SwissLine,
                                                    RoundedCornerShape(9.dp)
                                                )
                                                .springClickable(enabled = !isChecking, haptic = true) {
                                                    scope.launch {
                                                        checkingNodeIds[node.id] = true
                                                        val info = ProxyChecker.checkEndpoint(node.toEndpoint())
                                                        repository.saveProxyNode(node.copy(lastExitIp = info))
                                                        checkingNodeIds.remove(node.id)
                                                    }
                                                }
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (isChecking) "测中" else "测速",
                                                color = if (nudgeSpeedTest) VertexSky else InkPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .size(29.dp)
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(PaperWhite)
                                                .border(1.dp, SwissLine, RoundedCornerShape(9.dp))
                                                .clickable {
                                                    if (isNodeUsedByOpenContainer(node.id)) {
                                                        Toast.makeText(
                                                            context,
                                                            "该节点正被已开容器使用，请先关闭容器",
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    } else {
                                                        repository.deleteProxyNode(node.id)
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = AppIcons.DeleteOutline,
                                                contentDescription = "删除",
                                                tint = InkTertiary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }

                                    if (isSelected) {
                                        VertexPrimaryButton(
                                            text = "✓ 已选用",
                                            onClick = { dismissAnimated { onSelectNode(node.id); onDismiss() } },
                                            shape = CircleShape,
                                            contentPadding = PaddingValues(horizontal = 13.dp, vertical = 6.dp)
                                        )
                                    } else {
                                        VertexSecondaryButton(
                                            text = "选用",
                                            onClick = { dismissAnimated { onSelectNode(node.id); onDismiss() } },
                                            shape = CircleShape,
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        InsetDivider(startIndent = 0.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "支持账密与动态会话换IP",
                color = InkTertiary,
                fontSize = 12.sp
            )
            if (nodes.isNotEmpty()) {
                Text(
                    text = "全量测速",
                    color = VertexSky,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            scope.launch {
                                nodes.forEach { n ->
                                    checkingNodeIds[n.id] = true
                                    val info = ProxyChecker.checkEndpoint(n.toEndpoint())
                                    repository.saveProxyNode(n.copy(lastExitIp = info))
                                    checkingNodeIds.remove(n.id)
                                }
                                Toast.makeText(context, "已完成全量测速", Toast.LENGTH_SHORT).show()
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
        }
    }

    if (showBatchImportDialog) {
        var rawText by remember { mutableStateOf("") }
        var defaultProto by remember { mutableStateOf(ProxyProtocol.SOCKS5) }
        var groupName by remember { mutableStateOf("导入代理") }
        val previewList = remember(rawText, defaultProto, groupName) {
            ProxyParser.parseBatch(rawText, defaultProto, groupName)
        }

        AlertDialog(
            onDismissRequest = { showBatchImportDialog = false },
            containerColor = PaperWhite,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text("批量导入代理", fontFamily = AtelierSerifFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = InkPrimary)
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DropdownSelector(
                            label = "默认协议",
                            selectedText = defaultProto.label,
                            options = ProxyProtocol.entries.map { it to it.label },
                            onSelect = { defaultProto = it },
                            modifier = Modifier.weight(1f)
                        )
                        CompactTextField(groupName, { groupName = it }, "分组", modifier = Modifier.weight(1f))
                    }
                    CompactTextField(
                        value = rawText,
                        onValueChange = { rawText = it },
                        label = "每行一条账密自动解析",
                        placeholder = "socks5://user:pass@1.2.3.4:1080\n5.6.7.8:8080:user:pass",
                        singleLine = false,
                        minLines = 5
                    )
                    Text(
                        text = "已识别有效代理 ${previewList.size} 条",
                        color = if (previewList.isNotEmpty()) DiamondEmeraldText else InkTertiary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            },
            confirmButton = {
                VertexPrimaryButton(
                    text = "导入 (${previewList.size})",
                    enabled = previewList.isNotEmpty(),
                    onClick = {
                        repository.saveProxyNodes(previewList)
                        previewList.firstOrNull()?.let { onSelectNode(it.id) }
                        showBatchImportDialog = false
                        Toast.makeText(context, "已导入 ${previewList.size} 条代理", Toast.LENGTH_SHORT).show()
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { showBatchImportDialog = false }) { Text("取消", color = InkSecondary) }
            }
        )
    }
}

/**
 * Quick node selector drawer (Board 7C) showing country flags, Chinese region names, exit IP, and gateway.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProxyNodePickerSheet(
    nodes: List<ProxyNode>,
    selectedNodeId: String?,
    onSelectNode: (String) -> Unit,
    onOpenManage: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var query by remember { mutableStateOf("") }
    var pendingId by remember(selectedNodeId) { mutableStateOf(selectedNodeId) }

    val visuals = remember(nodes) {
        nodes.map { it to resolveProxyNodeVisual(it) }
    }
    val filtered = remember(visuals, query) {
        visuals.filter { (node, visual) -> matchesProxyNodeQuery(node, visual, query) }
    }

    VertexBottomSheetContainer(
        title = "切换节点",
        countBadge = nodes.size.toString(),
        onDismiss = onDismiss,
        sheetState = sheetState
    ) { dismissAnimated ->
        VertexSearchField(
            query = query,
            onQueryChange = { query = it },
            placeholder = "搜国家、IP 或域名",
            matchCount = if (query.isNotBlank()) filtered.size else null,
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
            if (filtered.isEmpty()) {
                item(key = "node_picker_empty") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("未找到匹配的代理节点", color = InkTertiary, fontSize = 13.5.sp)
                    }
                }
            } else {
                items(filtered, key = { "pick_${it.first.id}" }) { (node, visual) ->
                    val isSelected = pendingId == node.id
                    val bg by animateColorAsState(
                        targetValue = when {
                            isSelected -> Color(0xFFFBFAF8)
                            visual.isError -> DiamondRoseSoft.copy(alpha = 0.55f)
                            else -> PaperWhite
                        },
                        animationSpec = tween(150),
                        label = "pickNodeBg"
                    )
                    val border by animateColorAsState(
                        targetValue = when {
                            isSelected -> InkPrimary
                            visual.isError -> DiamondRoseBorder
                            else -> SwissLine
                        },
                        animationSpec = tween(150),
                        label = "pickNodeBorder"
                    )
                    val checkScale by animateFloatAsState(
                        targetValue = if (isSelected) 1f else 0.6f,
                        animationSpec = spring(dampingRatio = 0.68f, stiffness = 480f),
                        label = "pickNodeCheck"
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(
                                fadeInSpec = tween(160),
                                placementSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                                fadeOutSpec = tween(120)
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .background(bg)
                            .border(if (isSelected) 1.25.dp else 1.dp, border, RoundedCornerShape(14.dp))
                            .springClickable(pressedScale = 0.985f, haptic = true) {
                                pendingId = node.id
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch {
                                    delay(130)
                                    onSelectNode(node.id)
                                    dismissAnimated(onDismiss)
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 11.dp)
                    ) {
                        ProxyNodeInfoBody(
                            node = node,
                            visual = visual,
                            highlightQuery = query,
                            trailingContent = {
                                if (isSelected) {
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
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .border(1.2.dp, SwissLine, CircleShape)
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }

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
                Text("点选即绑定此窗口", color = InkTertiary, fontSize = 12.sp)
            }
            Text(
                text = "管理/导入 ›",
                color = VertexSky,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        dismissAnimated {
                            onOpenManage()
                            onDismiss()
                        }
                    }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
    }
}
