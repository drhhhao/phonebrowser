package com.phonebrowser.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonebrowser.app.browser.BrowserSlotManager
import com.phonebrowser.app.browser.ContainerSwitchActivity
import com.phonebrowser.app.browser.IpCollisionException
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.DeviceTemplates
import com.phonebrowser.app.data.model.IpCollisionConflict
import com.phonebrowser.app.data.model.ProxyBindingMode
import com.phonebrowser.app.data.model.ProxyProtocol
import com.phonebrowser.app.data.model.WorkspaceContainerState
import com.phonebrowser.app.data.storage.ProfileRepository
import com.phonebrowser.app.proxy.ProxyEngineService
import com.phonebrowser.app.proxy.ProxyManager
import com.phonebrowser.app.proxy.ProxyParser
import com.phonebrowser.app.proxy.ProxyPrerequisiteMonitor
import com.phonebrowser.app.update.AppUpdateManager
import com.phonebrowser.app.update.ManualCheckResult
import com.phonebrowser.app.update.UpdateSheetPhase
import com.phonebrowser.app.ui.components.CompactTextField
import com.phonebrowser.app.ui.components.CrosshairFrame
import com.phonebrowser.app.ui.components.DiamondDot
import com.phonebrowser.app.ui.components.InsetDivider
import com.phonebrowser.app.ui.components.InsetDropdownRow
import com.phonebrowser.app.ui.components.InsetSwitchRow
import com.phonebrowser.app.ui.components.IpCollisionBlockSheet
import com.phonebrowser.app.ui.components.ProxyPrerequisiteSheet
import com.phonebrowser.app.ui.components.SwissCard
import com.phonebrowser.app.ui.components.SwissGroupHeader
import com.phonebrowser.app.ui.components.SwissHatchDivider
import com.phonebrowser.app.ui.components.VertexPrimaryButton
import com.phonebrowser.app.ui.components.VertexSecondaryButton
import com.phonebrowser.app.ui.components.VertexSoftSkyButton
import com.phonebrowser.app.ui.components.formatByteCount
import com.phonebrowser.app.ui.components.springClickable
import com.phonebrowser.app.ui.theme.Alabaster
import com.phonebrowser.app.ui.theme.AppIcons
import com.phonebrowser.app.ui.theme.AtelierMonoFamily
import com.phonebrowser.app.ui.theme.AtelierSerifFamily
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

@Composable
fun MonitorScreen(
    repository: ProfileRepository,
    proxyManager: ProxyManager,
    slotManager: BrowserSlotManager,
    prerequisiteMonitor: ProxyPrerequisiteMonitor,
    updateManager: AppUpdateManager,
    scrollToPreProxySignal: Int = 0
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val snapshot by proxyManager.snapshot.collectAsState()
    val slots by slotManager.slots.collectAsState()
    val profiles by repository.profiles.collectAsState()
    val preProxyEnabled by repository.preProxyEnabled.collectAsState()
    val preProxyUrl by repository.preProxyUrl.collectAsState()
    val prereqState by prerequisiteMonitor.state.collectAsState()
    val updateState by updateManager.state.collectAsState()

    var preProxyInput by remember(preProxyUrl) {
        mutableStateOf(preProxyUrl.ifBlank { ProfileRepository.DEFAULT_PRE_PROXY_URL })
    }
    var checkingPrereq by remember { mutableStateOf(false) }
    var launchingAudit by remember { mutableStateOf(false) }
    var showPrerequisiteSheet by remember { mutableStateOf(false) }
    var pendingAuditLaunch by remember { mutableStateOf<Pair<BrowserProfile, String>?>(null) }
    var blockedAuditConflict by remember { mutableStateOf<Pair<IpCollisionConflict, String>?>(null) }

    val executeAuditLaunch: (BrowserProfile, String) -> Unit = { chosen, siteUrl ->
        slotManager.reconcileProcessState()
        val liveActiveId = slotManager.workspace.value
            .firstOrNull { it.state == WorkspaceContainerState.ACTIVE }?.profileId
            ?: slotManager.slots.value.firstOrNull { it.profileId != null }?.profileId
        if (liveActiveId != null && liveActiveId != chosen.id) {
            val switchIntent = Intent(context, ContainerSwitchActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(ContainerSwitchActivity.EXTRA_TARGET_PROFILE_ID, chosen.id)
                putExtra(ContainerSwitchActivity.EXTRA_OVERRIDE_URL, siteUrl)
                putExtra(ContainerSwitchActivity.EXTRA_FROM_BROWSER, false)
            }
            context.startActivity(switchIntent)
        } else {
            scope.launch {
                launchingAudit = true
                try {
                    val res = slotManager.launchProfile(context, chosen, overrideUrl = siteUrl)
                    res.onFailure { err ->
                        if (err is IpCollisionException) {
                            blockedAuditConflict = err.conflict to siteUrl
                        } else {
                            Toast.makeText(context, err.message ?: "启动失败", Toast.LENGTH_LONG).show()
                        }
                    }
                } finally {
                    launchingAudit = false
                }
            }
        }
    }
    var selectedAuditProfileId by remember(profiles) { mutableStateOf(profiles.firstOrNull()?.id.orEmpty()) }
    var showImportBackupDialog by remember { mutableStateOf(false) }
    var backupImportText by remember { mutableStateOf("") }

    LaunchedEffect(scrollToPreProxySignal) {
        if (scrollToPreProxySignal > 0) {
            listState.animateScrollToItem(5)
        }
    }

    val savePreProxyAction: () -> Unit = {
        val candidate = preProxyInput.trim().ifBlank { ProfileRepository.DEFAULT_PRE_PROXY_URL }
        val parsed = ProxyParser.parseLine(candidate, ProxyProtocol.SOCKS5)
        if (parsed == null) {
            Toast.makeText(context, "地址格式无效，例：${ProfileRepository.DEFAULT_PRE_PROXY_URL}", Toast.LENGTH_SHORT).show()
        } else {
            preProxyInput = candidate
            repository.updatePreProxySettings(true, candidate)
            scope.launch {
                checkingPrereq = true
                val res = prerequisiteMonitor.checkNow(showCheckingIndicator = true)
                checkingPrereq = false
                val msg = if (res.isSatisfied) {
                    if (res.chainedLatencyMs > 0) "已保存并连通 (${res.chainedLatencyMs}ms)" else "已保存并连通"
                } else {
                    "已保存，${res.shortSubtitle}"
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val activeSlot = slots.firstOrNull { it.profileId != null }
    val runningCount = slots.count { it.profileId != null }
    val totalTrafficBytes = snapshot.activeTunnels.sumOf { it.traffic.txBytes + it.traffic.rxBytes }
    val activeLocalPort = snapshot.activeTunnels.firstOrNull()?.traffic?.localPort ?: snapshot.controlPort

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(PaperWhite)
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 104.dp)
    ) {
        // Editorial Serif Top Bar + Engine Ready Pill
        item(key = "monitor_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "监控",
                    fontFamily = AtelierSerifFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 28.sp,
                    letterSpacing = (-0.5).sp,
                    color = InkPrimary
                )
                val ready = snapshot.controlPort > 0 || runningCount > 0
                Surface(
                    color = if (ready) DiamondEmeraldSoft else Alabaster,
                    shape = CircleShape
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        DiamondDot(color = if (ready) DiamondEmerald else InkTertiary, size = 5.5.dp)
                        Text(
                            text = if (ready) "引擎就绪" else "待机中",
                            color = if (ready) DiamondEmeraldText else InkSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // Vertex 2-Column Bento Metric Box with `+` Crosshairs & Sparkline
        item(key = "bento_metrics") {
            Box(modifier = Modifier.padding(horizontal = 18.dp)) {
                CrosshairFrame(modifier = Modifier.fillMaxWidth()) {
                    SwissCard(shape = RoundedCornerShape(16.dp)) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            // Left Metric: Isolated Process Slot
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("隔离进程", color = InkTertiary, fontSize = 11.5.sp)
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text(
                                        text = "$runningCount",
                                        fontFamily = AtelierMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 22.sp,
                                        color = InkPrimary
                                    )
                                    Text(
                                        text = " /${slots.size.coerceAtLeast(1)}",
                                        fontFamily = AtelierMonoFamily,
                                        fontSize = 13.sp,
                                        color = InkTertiary,
                                        modifier = Modifier.padding(bottom = 2.dp)
                                    )
                                }
                                Text(
                                    text = activeSlot?.profileName ?: "空闲可用",
                                    color = InkSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Vertical Hairline Divider
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(94.dp)
                                    .background(SwissLine)
                            )

                            // Right Metric: Live Tunnel Traffic + Vertex Sky Sparkline
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("隧道流量", color = InkTertiary, fontSize = 11.5.sp)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = formatByteCount(totalTrafficBytes),
                                        fontFamily = AtelierMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp,
                                        color = InkPrimary
                                    )
                                    MiniSkySparkline(
                                        active = totalTrafficBytes > 0,
                                        modifier = Modifier.size(width = 34.dp, height = 16.dp)
                                    )
                                }
                                Text(
                                    text = if (activeLocalPort > 0) "端口 :$activeLocalPort" else "无活跃端口",
                                    color = InkTertiary,
                                    fontFamily = AtelierMonoFamily,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "monitor_hatch") {
            Spacer(Modifier.height(14.dp))
            SwissHatchDivider(showCrosshairs = false)
            Spacer(Modifier.height(14.dp))
        }

        // Active Tunnels Section
        item(key = "active_tunnels") {
            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                SwissGroupHeader("活跃隧道")
                if (snapshot.activeTunnels.isEmpty()) {
                    SwissCard {
                        Text(
                            text = "暂无活跃隧道",
                            color = InkTertiary,
                            fontSize = 12.5.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        snapshot.activeTunnels.forEach { t ->
                            SwissCard(shape = RoundedCornerShape(15.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = t.profileName,
                                            color = InkPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sub = t.exitIp?.takeIf { it.isSuccess }?.let { ex ->
                                            "${ex.ip} · ${ex.countryCode} ${ex.latencyMs}ms"
                                        } ?: "127.0.0.1:${t.traffic.localPort}"
                                        Text(
                                            text = sub,
                                            color = InkTertiary,
                                            fontFamily = AtelierMonoFamily,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    VertexSecondaryButton(
                                        text = "断开",
                                        textColor = DiamondRose,
                                        borderColor = DiamondRoseBorder,
                                        containerColor = DiamondRoseSoft,
                                        onClick = {
                                            scope.launch {
                                                slotManager.closeProfileCompletely(t.profileId)
                                                Toast.makeText(context, "已关闭 ${t.profileName} 并断开隧道", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Fingerprint Self-Audit (migrated from Templates)
        item(key = "fingerprint_audit") {
            Spacer(Modifier.height(14.dp))
            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                SwissGroupHeader("指纹自检")
                SwissCard(showCrosshairs = true) {
                    if (profiles.isEmpty()) {
                        Text(
                            text = "请先创建环境",
                            color = InkTertiary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    } else {
                        val chosen = profiles.find { it.id == selectedAuditProfileId } ?: profiles.first()
                        InsetDropdownRow(
                            label = "测试环境",
                            selectedText = chosen.name,
                            selectedValue = chosen.id,
                            options = profiles.map { it.id to it.name },
                            onSelect = { selectedAuditProfileId = it }
                        )
                        InsetDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            DeviceTemplates.fingerprintCheckSites.forEach { (label, siteUrl) ->
                                val shortName = when {
                                    label.contains("Canvas/WebGL") -> "Canvas/GL"
                                    else -> label.substringBefore(" ")
                                }
                                VertexSecondaryButton(
                                    text = shortName,
                                    enabled = !launchingAudit,
                                    onClick = {
                                        if (launchingAudit) return@VertexSecondaryButton
                                        scope.launch {
                                            launchingAudit = true
                                            val check = try {
                                                prerequisiteMonitor.checkNow(showCheckingIndicator = false)
                                            } finally {
                                                launchingAudit = false
                                            }
                                            if (!check.isSatisfied) {
                                                pendingAuditLaunch = chosen to siteUrl
                                                showPrerequisiteSheet = true
                                                return@launch
                                            }
                                            executeAuditLaunch(chosen, siteUrl)
                                        }
                                    },
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pre-Proxy / Chained Relay & Prerequisite Check Section
        item(key = "pre_proxy") {
            Spacer(Modifier.height(14.dp))
            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "前置中转",
                        color = InkTertiary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.2.sp
                    )
                    val badgeBg = when {
                        checkingPrereq || prereqState.isChecking -> VertexSkySoft
                        prereqState.isSatisfied -> DiamondEmeraldSoft
                        else -> DiamondRoseSoft
                    }
                    val badgeFg = when {
                        checkingPrereq || prereqState.isChecking -> VertexSky
                        prereqState.isSatisfied -> DiamondEmeraldText
                        else -> DiamondRose
                    }
                    val badgeDot = when {
                        checkingPrereq || prereqState.isChecking -> VertexSky
                        prereqState.isSatisfied -> DiamondEmerald
                        else -> DiamondRose
                    }
                    Surface(
                        color = badgeBg,
                        shape = CircleShape,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                pendingAuditLaunch = null
                                showPrerequisiteSheet = true
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            DiamondDot(color = badgeDot, size = 4.8.dp)
                            Text(
                                text = prereqState.shortBadgeText,
                                color = badgeFg,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                SwissCard {
                    // Row 1: Prerequisite verification status + manual re-check button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                pendingAuditLaunch = null
                                showPrerequisiteSheet = true
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "代理前置条件",
                                color = InkPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = prereqState.shortSubtitle,
                                color = when {
                                    checkingPrereq || prereqState.isChecking -> VertexSky
                                    prereqState.isSatisfied -> DiamondEmeraldText
                                    else -> DiamondRose
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        VertexSoftSkyButton(
                            text = if (checkingPrereq || prereqState.isChecking) "检测中" else "检测",
                            loading = checkingPrereq || prereqState.isChecking,
                            icon = AppIcons.NetworkCheck,
                            onClick = {
                                scope.launch {
                                    checkingPrereq = true
                                    val res = prerequisiteMonitor.checkNow(showCheckingIndicator = true)
                                    checkingPrereq = false
                                    Toast.makeText(
                                        context,
                                        if (res.isSatisfied) "前置通过：${res.shortSubtitle}" else "未满足：${res.shortSubtitle}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    InsetDivider()

                    // Row 2: Chained relay toggle
                    InsetSwitchRow(
                        title = "链式代理",
                        subtitle = "无需全局 VPN",
                        checked = preProxyEnabled,
                        onCheckedChange = { enabled ->
                            val candidate = preProxyInput.trim().ifBlank { ProfileRepository.DEFAULT_PRE_PROXY_URL }
                            if (enabled && ProxyParser.parseLine(candidate, ProxyProtocol.SOCKS5) == null) {
                                Toast.makeText(context, "中转地址格式无效，请检查", Toast.LENGTH_SHORT).show()
                                return@InsetSwitchRow
                            }
                            preProxyInput = candidate
                            repository.updatePreProxySettings(enabled, candidate)
                            scope.launch {
                                checkingPrereq = true
                                val res = prerequisiteMonitor.checkNow(showCheckingIndicator = true)
                                checkingPrereq = false
                                val msg = if (enabled) {
                                    if (res.isSatisfied) {
                                        if (res.chainedLatencyMs > 0) "已开启链式代理 (${res.chainedLatencyMs}ms)" else "已开启链式代理"
                                    } else {
                                        "已开启，但${res.shortSubtitle}"
                                    }
                                } else {
                                    if (res.isSatisfied) "已关闭链式，当前使用系统 VPN" else "已关闭链式代理"
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    )

                    InsetDivider()

                    // Row 3: Editable default transit address (pre-filled with socks5://127.0.0.1:7890)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "中转地址",
                                color = InkSecondary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (preProxyInput.trim() != ProfileRepository.DEFAULT_PRE_PROXY_URL) {
                                    Text(
                                        text = "恢复默认",
                                        color = InkTertiary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                preProxyInput = ProfileRepository.DEFAULT_PRE_PROXY_URL
                                            }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                                VertexSecondaryButton(
                                    text = "保存",
                                    onClick = savePreProxyAction,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Alabaster)
                                .border(1.dp, SwissLine, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (preProxyInput.isEmpty()) {
                                Text(
                                    text = ProfileRepository.DEFAULT_PRE_PROXY_URL,
                                    color = InkTertiary,
                                    fontFamily = AtelierMonoFamily,
                                    fontSize = 13.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = preProxyInput,
                                onValueChange = { preProxyInput = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = InkPrimary,
                                    fontSize = 13.5.sp,
                                    fontFamily = AtelierMonoFamily,
                                    fontWeight = FontWeight.Medium
                                ),
                                cursorBrush = SolidColor(VertexSky),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { savePreProxyAction() }),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // Backup & System Maintenance (2x2 Grid)
        item(key = "maintenance") {
            Spacer(Modifier.height(14.dp))
            Column(
                modifier = Modifier.padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SwissGroupHeader("备份与维护")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VertexSecondaryButton(
                        text = "导出备份",
                        icon = AppIcons.FileUpload,
                        onClick = {
                            val jsonStr = repository.exportBackupJson()
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("phonebrowser_backup", jsonStr))
                            Toast.makeText(context, "已复制配置备份", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 10.dp)
                    )
                    VertexSecondaryButton(
                        text = "恢复备份",
                        icon = AppIcons.FileDownload,
                        onClick = {
                            backupImportText = ""
                            showImportBackupDialog = true
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 10.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VertexSecondaryButton(
                        text = "清空缓存",
                        icon = AppIcons.CleaningServices,
                        onClick = {
                            scope.launch {
                                slotManager.clearAllBrowserCachesSafely()
                                Toast.makeText(context, "已安全关闭容器并清空全部缓存", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 10.dp)
                    )
                    VertexSecondaryButton(
                        text = "停止隧道",
                        icon = AppIcons.StopCircle,
                        textColor = DiamondRose,
                        borderColor = DiamondRoseBorder,
                        containerColor = DiamondRoseSoft,
                        onClick = {
                            scope.launch {
                                val idsToClose = (
                                    slotManager.workspace.value.map { it.profileId } +
                                        slots.mapNotNull { it.profileId } +
                                        snapshot.activeTunnels.map { it.profileId }
                                    ).distinct()
                                idsToClose.forEach { pid ->
                                    slotManager.closeProfileCompletely(pid)
                                }
                                ProxyEngineService.stopAll(context)
                                Toast.makeText(context, "已安全关闭容器并停止全部隧道", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 10.dp)
                    )
                }
            }
        }

        // App Version & Update Card (aligned with Atelier Vertex proof)
        item(key = "app_update_section") {
            Spacer(Modifier.height(14.dp))
            val available = updateState.availableRelease
            val (badgeBg, badgeDot, badgeFg, badgeText) = when {
                updateState.isChecking -> QuadStatus(VertexSkySoft, VertexSky, VertexSky, "检测中")
                available != null -> QuadStatus(VertexSkySoft, VertexSky, VertexSky, "有新版")
                else -> QuadStatus(DiamondEmeraldSoft, DiamondEmerald, DiamondEmeraldText, "最新版")
            }

            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "版本与更新",
                        color = InkTertiary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.2.sp
                    )
                    Surface(
                        color = badgeBg,
                        shape = CircleShape,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                if (available != null) {
                                    updateManager.openUpdateSheet()
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            DiamondDot(color = badgeDot, size = 4.8.dp)
                            Text(
                                text = badgeText,
                                color = badgeFg,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }

                val cardBorder = if (available != null) Color(0x472563EB) else SwissLine
                SwissCard(borderColor = cardBorder) {
                    // Row 1: Current version + status subtitle + check/view update button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = available != null) {
                                updateManager.openUpdateSheet()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "PhoneBrowser",
                                    color = InkPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Text(
                                    text = "v${updateState.currentVersionName.removePrefix("v")}",
                                    color = InkTertiary,
                                    fontFamily = AtelierMonoFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                            val subtitleText = when {
                                updateState.isChecking -> "正在检测新版本"
                                available != null && updateState.phase == UpdateSheetPhase.DOWNLOADING ->
                                    "正在下载 ${updateState.progressPercent}%"
                                available != null && updateState.phase == UpdateSheetPhase.VERIFYING ->
                                    "校验安装包中"
                                available != null && updateState.phase == UpdateSheetPhase.READY_TO_INSTALL ->
                                    "新版已就绪，待安装"
                                available != null ->
                                    "可升级至 ${available.tagName}"
                                else -> "已是最新版本"
                            }
                            val subtitleColor = when {
                                updateState.isChecking -> VertexSky
                                available != null && updateState.phase == UpdateSheetPhase.READY_TO_INSTALL -> DiamondEmeraldText
                                available != null -> VertexSky
                                else -> InkTertiary
                            }
                            Text(
                                text = subtitleText,
                                color = subtitleColor,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (available != null) {
                            val btnLabel = when (updateState.phase) {
                                UpdateSheetPhase.DOWNLOADING -> "${updateState.progressPercent}%"
                                UpdateSheetPhase.VERIFYING -> "校验中"
                                UpdateSheetPhase.READY_TO_INSTALL -> "去安装"
                                else -> "查看更新"
                            }
                            VertexSoftSkyButton(
                                text = btnLabel,
                                icon = AppIcons.SystemUpdateAlt,
                                onClick = { updateManager.openUpdateSheet() },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            )
                        } else {
                            VertexSecondaryButton(
                                text = if (updateState.isChecking) "检测中" else "检查更新",
                                enabled = !updateState.isChecking,
                                icon = AppIcons.Refresh,
                                onClick = {
                                    scope.launch {
                                        when (val res = updateManager.checkNowManual()) {
                                            is ManualCheckResult.UpdateAvailable -> {
                                                // Sheet opens automatically
                                            }
                                            ManualCheckResult.UpToDate -> {
                                                Toast.makeText(context, "当前已是最新版本", Toast.LENGTH_SHORT).show()
                                            }
                                            ManualCheckResult.NoReleasePublished -> {
                                                Toast.makeText(context, "当前仓库暂无已发布版本", Toast.LENGTH_SHORT).show()
                                            }
                                            is ManualCheckResult.Failed -> {
                                                Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    InsetDivider()

                    // Row 2: Auto-check switch
                    InsetSwitchRow(
                        title = "自动检测更新",
                        subtitle = "启动静默检查更新",
                        checked = updateState.autoCheckEnabled,
                        onCheckedChange = { enabled ->
                            updateManager.setAutoCheckEnabled(enabled)
                        }
                    )

                    InsetDivider()

                    // Row 3: Include Pre-release switch
                    InsetSwitchRow(
                        title = "接收测试版",
                        subtitle = "包含预发布版本",
                        checked = updateState.includePreRelease,
                        onCheckedChange = { enabled ->
                            updateManager.setIncludePreRelease(enabled)
                            Toast.makeText(
                                context,
                                if (enabled) "已开启测试版通道，可点检查更新" else "已切回正式版通道",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    )
                }
            }
        }

        // Compact Runtime Logs Card
        item(key = "logs_section") {
            Spacer(Modifier.height(14.dp))
            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                SwissGroupHeader("运行日志")
                SwissCard {
                    if (snapshot.logs.isEmpty()) {
                        Text(
                            text = "暂无运行记录",
                            color = InkTertiary,
                            fontSize = 12.5.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    } else {
                        snapshot.logs.take(12).forEachIndexed { idx, log ->
                            if (idx > 0) InsetDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${log.profileName} · ${log.message}",
                                    color = if (log.isError) DiamondRose else InkPrimary,
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 10.dp)
                                )
                                Text(
                                    text = log.timeLabel.take(5),
                                    color = InkTertiary,
                                    fontFamily = AtelierMonoFamily,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showImportBackupDialog) {
        AlertDialog(
            onDismissRequest = { showImportBackupDialog = false },
            containerColor = PaperWhite,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    "恢复配置备份",
                    fontFamily = AtelierSerifFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = InkPrimary
                )
            },
            text = {
                CompactTextField(
                    value = backupImportText,
                    onValueChange = { backupImportText = it },
                    label = "粘贴备份 JSON",
                    singleLine = false,
                    minLines = 6
                )
            },
            confirmButton = {
                VertexPrimaryButton(
                    text = "确认恢复",
                    onClick = {
                        val res = repository.importBackupJson(backupImportText)
                        if (res.isSuccess) {
                            Toast.makeText(context, "已恢复 ${res.getOrNull()} 条记录", Toast.LENGTH_SHORT).show()
                            showImportBackupDialog = false
                        } else {
                            Toast.makeText(context, "格式错误: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { showImportBackupDialog = false }) {
                    Text("取消", color = InkSecondary)
                }
            }
        )
    }

    if (showPrerequisiteSheet) {
        val pending = pendingAuditLaunch
        ProxyPrerequisiteSheet(
            repository = repository,
            prerequisiteMonitor = prerequisiteMonitor,
            launchProfileName = pending?.first?.name,
            onDismiss = {
                showPrerequisiteSheet = false
                pendingAuditLaunch = null
            },
            onContinueLaunch = pending?.let { (chosen, siteUrl) ->
                {
                    showPrerequisiteSheet = false
                    pendingAuditLaunch = null
                    executeAuditLaunch(chosen, siteUrl)
                }
            }
        )
    }

    blockedAuditConflict?.let { (conflict, siteUrl) ->
        val targetProf = remember(conflict.targetProfileId, profiles) {
            repository.getProfile(conflict.targetProfileId)
        }
        val targetCanRotate = remember(targetProf) {
            targetProf?.let { proxyManager.canRotateProfileIp(it) } ?: false
        }
        val targetProxyLabel = when (targetProf?.proxyBinding?.mode) {
            ProxyBindingMode.DIRECT -> "直连"
            ProxyBindingMode.DYNAMIC_TEMPLATE,
            ProxyBindingMode.DYNAMIC_API_POOL -> "动态住宅"
            ProxyBindingMode.MANUAL,
            ProxyBindingMode.POOL_NODE -> if (targetCanRotate) "动态住宅" else "静态节点"
            null -> "目标容器"
        }
        val peerTabs = remember(conflict.conflictingProfileId) {
            slotManager.getProfileTabCount(conflict.conflictingProfileId).coerceAtLeast(1)
        }

        IpCollisionBlockSheet(
            conflict = conflict,
            targetProxyLabel = targetProxyLabel,
            conflictingTabCount = peerTabs,
            reassuranceText = "当前容器运行不受影响",
            secondaryButtonText = "暂不开启",
            onForceCloseAndSwitch = {
                blockedAuditConflict = null
                val target = repository.getProfile(conflict.targetProfileId) ?: return@IpCollisionBlockSheet
                scope.launch {
                    val res = slotManager.launchProfile(
                        callerContext = context,
                        profile = target,
                        overrideUrl = siteUrl,
                        forceCloseConflictProfileId = conflict.conflictingProfileId
                    )
                    res.onFailure { err ->
                        if (err is IpCollisionException) {
                            blockedAuditConflict = err.conflict to siteUrl
                        } else {
                            Toast.makeText(context, err.message ?: "启动失败", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            },
            onReturnToCurrent = { blockedAuditConflict = null }
        )
    }
}

private data class QuadStatus(
    val bg: Color,
    val dot: Color,
    val fg: Color,
    val label: String
)

@Composable
private fun MiniSkySparkline(
    active: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val points = if (active) {
            listOf(0.75f, 0.55f, 0.65f, 0.35f, 0.45f, 0.12f)
        } else {
            listOf(0.62f, 0.58f, 0.60f, 0.56f, 0.59f, 0.55f)
        }
        val stepX = size.width / (points.size - 1)
        val path = Path().apply {
            points.forEachIndexed { i, yRatio ->
                val x = i * stepX
                val y = yRatio * size.height
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        drawPath(
            path = path,
            color = if (active) VertexSky else SwissLine,
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}
