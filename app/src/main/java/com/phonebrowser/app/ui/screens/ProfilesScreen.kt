package com.phonebrowser.app.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.phonebrowser.app.browser.BrowserSlotManager
import com.phonebrowser.app.browser.ContainerSwitchActivity
import com.phonebrowser.app.browser.IpCollisionException
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.IpCollisionConflict
import com.phonebrowser.app.data.model.ProfileProxyBinding
import com.phonebrowser.app.data.model.ProxyBindingMode
import com.phonebrowser.app.data.model.WorkspaceContainerState
import com.phonebrowser.app.data.model.WorkspaceEntry
import com.phonebrowser.app.data.storage.ProfileRepository
import com.phonebrowser.app.proxy.ProxyChecker
import com.phonebrowser.app.proxy.ProxyManager
import com.phonebrowser.app.proxy.ProxyParser
import com.phonebrowser.app.proxy.ProxyPrerequisiteMonitor
import com.phonebrowser.app.ui.components.AtelierMotion
import com.phonebrowser.app.ui.components.CompactTextField
import com.phonebrowser.app.ui.components.CountryFlagBadge
import com.phonebrowser.app.ui.components.DiamondDot
import com.phonebrowser.app.ui.components.DropdownSelector
import com.phonebrowser.app.ui.components.IpCollisionBlockSheet
import com.phonebrowser.app.ui.components.ProfileActionSheet
import com.phonebrowser.app.ui.components.ProxyPrerequisiteAlertStrip
import com.phonebrowser.app.ui.components.ProxyPrerequisiteSheet
import com.phonebrowser.app.ui.components.SwissCard
import com.phonebrowser.app.ui.components.SwissHatchDivider
import com.phonebrowser.app.ui.components.VertexPrimaryButton
import com.phonebrowser.app.ui.components.VertexSecondaryButton
import com.phonebrowser.app.ui.components.VertexSoftSkyButton
import com.phonebrowser.app.ui.components.countryCodeToFlagEmoji
import com.phonebrowser.app.ui.components.springClickable
import com.phonebrowser.app.ui.theme.Alabaster
import com.phonebrowser.app.ui.theme.AppIcons
import com.phonebrowser.app.ui.theme.AtelierMonoFamily
import com.phonebrowser.app.ui.theme.AtelierSerifFamily
import com.phonebrowser.app.ui.theme.CloudSelected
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun ProfilesScreen(
    repository: ProfileRepository,
    proxyManager: ProxyManager,
    slotManager: BrowserSlotManager,
    prerequisiteMonitor: ProxyPrerequisiteMonitor,
    onOpenPreProxySettings: () -> Unit,
    onCreateProfile: () -> Unit,
    onEditProfile: (BrowserProfile) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val profiles by repository.profiles.collectAsState()
    val slots by slotManager.slots.collectAsState()
    val workspace by slotManager.workspace.collectAsState()
    val proxyNodes by repository.proxyNodes.collectAsState()
    val prereqState by prerequisiteMonitor.state.collectAsState()
    val preProxyUrl by repository.preProxyUrl.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf("全部") }
    var showBatchDialog by remember { mutableStateOf(false) }
    var showPrerequisiteSheet by remember { mutableStateOf(false) }
    var pendingLaunchProfile by remember { mutableStateOf<BrowserProfile?>(null) }
    var blockedConflict by remember { mutableStateOf<IpCollisionConflict?>(null) }
    var swapNodeTargetProfile by remember { mutableStateOf<BrowserProfile?>(null) }
    var showSwapNodePicker by remember { mutableStateOf(false) }
    var showSwapProxyLibrary by remember { mutableStateOf(false) }
    val busyMap = remember { mutableStateMapOf<String, String>() }

    val groups = remember(profiles) {
        listOf("全部") + profiles.map { it.groupName.ifBlank { "默认分组" } }.distinct()
    }
    val collisionByIdMap = remember(profiles) { repository.getIpCollisionByIdMap() }
    val workspaceById = remember(workspace) { workspace.associateBy { it.profileId } }

    val runningSlotState = slots.firstOrNull { it.profileId != null }
    val activeWorkspaceEntry = workspace.firstOrNull { it.state == WorkspaceContainerState.ACTIVE }
    val activeProfileId = activeWorkspaceEntry?.profileId ?: runningSlotState?.profileId
    val runningProfile = remember(profiles, activeProfileId) {
        activeProfileId?.let { pid -> profiles.find { it.id == pid } }
    }
    val suspendedCount = remember(workspace) {
        workspace.count { it.state == WorkspaceContainerState.SUSPENDED }
    }

    fun resolveWorkspaceState(profileId: String): WorkspaceContainerState {
        if (profileId == activeProfileId) return WorkspaceContainerState.ACTIVE
        return workspaceById[profileId]?.state ?: WorkspaceContainerState.CLOSED
    }

    fun canRotateProfileWhenClosed(profile: BrowserProfile): Boolean =
        proxyManager.canRotateProfileIp(profile)

    fun canSwapStaticNodeWhenClosed(profile: BrowserProfile, canRotate: Boolean): Boolean =
        !canRotate && (
            profile.proxyBinding.mode == ProxyBindingMode.MANUAL ||
                profile.proxyBinding.mode == ProxyBindingMode.POOL_NODE
            )

    // Featured 3-card Vertex Stacked Deck (running profile first, then suspended, then remaining profiles)
    val deckProfiles = remember(profiles, activeProfileId, workspace) {
        if (profiles.isEmpty()) emptyList()
        else {
            val suspendedIds = workspace
                .filter { it.state == WorkspaceContainerState.SUSPENDED }
                .sortedByDescending { it.lastActiveAt }
                .map { it.profileId }
            val ordered = buildList {
                runningProfile?.let { add(it) }
                suspendedIds.forEach { sid ->
                    if (sid != runningProfile?.id) {
                        profiles.find { it.id == sid }?.let { add(it) }
                    }
                }
                val addedIds = map { it.id }.toSet()
                profiles.forEach { if (it.id !in addedIds) add(it) }
            }
            ordered.take(3)
        }
    }
    var deckFrontIndex by remember(deckProfiles.map { it.id }) { mutableIntStateOf(0) }
    LaunchedEffect(runningProfile?.id) {
        if (runningProfile != null) deckFrontIndex = 0
    }

    val filtered = remember(profiles, searchQuery, selectedGroup) {
        profiles.filter { p ->
            val groupMatch = selectedGroup == "全部" || p.groupName == selectedGroup
            val q = searchQuery.trim().lowercase()
            val queryMatch = q.isEmpty() ||
                p.name.lowercase().contains(q) ||
                p.platform.lowercase().contains(q) ||
                p.fingerprint.deviceBrand.lowercase().contains(q) ||
                p.fingerprint.deviceModel.lowercase().contains(q) ||
                p.proxyBinding.lastExitIp?.ip?.contains(q) == true ||
                p.proxyBinding.lastExitIp?.countryCode?.lowercase()?.contains(q) == true
            groupMatch && queryMatch
        }
    }

    val isSearchingOrFiltering = searchQuery.isNotBlank() || selectedGroup != "全部"
    val deckIds = remember(deckProfiles) { deckProfiles.map { it.id }.toSet() }
    val listProfiles = remember(filtered, isSearchingOrFiltering, deckIds) {
        if (isSearchingOrFiltering || profiles.size <= 3) filtered
        else filtered.filter { it.id !in deckIds }
    }

    val executeLaunchProfile: (BrowserProfile) -> Unit = { profile ->
        slotManager.reconcileProcessState()
        val liveActiveId = slotManager.workspace.value
            .firstOrNull { it.state == WorkspaceContainerState.ACTIVE }?.profileId
            ?: slotManager.slots.value.firstOrNull { it.profileId != null }?.profileId
        if (liveActiveId != null && liveActiveId != profile.id) {
            // Another container is currently ACTIVE: hand off to foreground hot-relay transition Activity
            val switchIntent = Intent(context, ContainerSwitchActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(ContainerSwitchActivity.EXTRA_TARGET_PROFILE_ID, profile.id)
                putExtra(ContainerSwitchActivity.EXTRA_FROM_BROWSER, false)
            }
            context.startActivity(switchIntent)
        } else {
            scope.launch {
                busyMap[profile.id] = "启动中"
                val res = slotManager.launchProfile(context, profile)
                busyMap.remove(profile.id)
                res.onFailure { err ->
                    if (err is IpCollisionException) {
                        blockedConflict = err.conflict
                    } else {
                        Toast.makeText(context, err.message ?: "启动失败", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    val launchProfileAction: (BrowserProfile) -> Unit = { profile ->
        if (slotManager.getRunningSlotForProfile(profile.id) != null) {
            executeLaunchProfile(profile)
        } else {
            scope.launch {
                busyMap[profile.id] = "检测中"
                val check = prerequisiteMonitor.checkNow(showCheckingIndicator = false)
                busyMap.remove(profile.id)
                if (!check.isSatisfied) {
                    pendingLaunchProfile = profile
                    showPrerequisiteSheet = true
                } else {
                    executeLaunchProfile(profile)
                }
            }
        }
    }

    val closeContainerAction: (BrowserProfile) -> Unit = { profile ->
        scope.launch {
            busyMap[profile.id] = "关闭中"
            val res = slotManager.closeProfileCompletely(profile.id)
            busyMap.remove(profile.id)
            val msg = if (res.ok) "已关闭 ${profile.name}，可安全换 IP"
            else res.lastError ?: "关闭容器失败"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val rotateProfileAction: (BrowserProfile) -> Unit = { profile ->
        scope.launch {
            busyMap[profile.id] = "换IP"
            val resp = proxyManager.rotateClosedProfileIp(profile.id)
            busyMap.remove(profile.id)
            val msg = if (resp.ok) "已切换 ${resp.exitIp} (${resp.countryCode})"
            else "换IP失败: ${resp.lastError}"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val clearCacheAction: (BrowserProfile) -> Unit = { profile ->
        scope.launch {
            slotManager.clearProfileStorageSafely(profile.id)
            Toast.makeText(context, "已清空独立缓存", Toast.LENGTH_SHORT).show()
        }
    }

    val deleteProfileAction: (BrowserProfile) -> Unit = { profile ->
        scope.launch {
            slotManager.deleteProfileSafely(profile.id)
            Toast.makeText(context, "已删除环境", Toast.LENGTH_SHORT).show()
        }
    }

    val applySwappedProxyNode: (BrowserProfile, String) -> Unit = { target, nodeId ->
        if (slotManager.isProfileOpenOrSuspended(target.id)) {
            Toast.makeText(context, "容器已开启或挂起，请先关闭容器后再更换节点", Toast.LENGTH_LONG).show()
        } else {
            val latest = repository.getProfile(target.id) ?: target
            val updated = latest.copy(
                proxyBinding = latest.proxyBinding.copy(
                    mode = ProxyBindingMode.POOL_NODE,
                    poolNodeId = nodeId,
                    poolSessionOverrideUser = "",
                    poolSessionOverridePass = "",
                    poolSessionOverrideNodeId = "",
                    pinnedEndpoint = null,
                    pinnedEndpointPoolId = "",
                    lastExitIp = null
                )
            )
            repository.saveProfile(updated)
            val chosenNode = repository.getProxyNode(nodeId)
            val nodeHeadline = chosenNode?.let { resolveProxyNodeVisual(it).headline } ?: "代理节点"
            Toast.makeText(context, "已更换为 $nodeHeadline", Toast.LENGTH_SHORT).show()
        }
    }

    val checkProfileAction: (BrowserProfile) -> Unit = { profile ->
        scope.launch {
            busyMap[profile.id] = "检测中"
            val ep = proxyManager.resolveEndpoint(profile, forceRotateDynamic = false)
            if (ep.isFailure) {
                Toast.makeText(context, "代理无效: ${ep.exceptionOrNull()?.message}", Toast.LENGTH_SHORT).show()
            } else {
                val info = ProxyChecker.checkEndpoint(ep.getOrThrow(), profile.proxyBinding.checkChannel)
                repository.updateProfileExitIp(profile.id, info)
                val msg = if (info.isSuccess) "${info.ip} · ${info.countryCode} ${info.city} (${info.latencyMs}ms)"
                else "检测失败: ${info.error}"
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
            busyMap.remove(profile.id)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(PaperWhite),
        contentPadding = PaddingValues(bottom = 104.dp)
    ) {
        // ==================== 1. PURE WHITE EDITORIAL HEADER + SILKY SWIPEABLE STACKED DECK ====================
        item(key = "atelier_header_deck") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PaperWhite)
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(top = 10.dp, bottom = 16.dp)
            ) {
                // Top Status Pill + Circular Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val hasActive = runningProfile != null
                    val statusText = remember(runningProfile, suspendedCount, prereqState) {
                        when {
                            runningProfile != null && suspendedCount > 0 ->
                                "1 运行中 · $suspendedCount 挂起"
                            runningProfile != null -> {
                                val ex = runningProfile.proxyBinding.lastExitIp
                                val flag = countryCodeToFlagEmoji(resolveProfileCountryCode(runningProfile))
                                val region = ex?.countryCode?.takeIf { it.isNotBlank() } ?: "隔离中"
                                val lat = ex?.latencyMs?.takeIf { it > 0 }?.let { " ${it}ms" } ?: ""
                                if (flag != null) "1 运行中 · $flag $region$lat" else "1 运行中 · $region$lat"
                            }
                            suspendedCount > 0 ->
                                "$suspendedCount 挂起 · 就绪"
                            else ->
                                prereqState.topBarPillText
                        }
                    }
                    val pillBg = when {
                        hasActive -> Alabaster
                        suspendedCount > 0 -> VertexSkySoft
                        prereqState.isChecking -> VertexSkySoft
                        prereqState.isSatisfied -> DiamondEmeraldSoft
                        else -> DiamondRoseSoft
                    }
                    val pillBorder = when {
                        hasActive -> SwissLine
                        suspendedCount > 0 -> Color(0x282563EB)
                        prereqState.isChecking -> Color(0x282563EB)
                        prereqState.isSatisfied -> Color(0x3310B981)
                        else -> DiamondRoseBorder
                    }
                    val pillDotColor = when {
                        hasActive -> DiamondEmerald
                        suspendedCount > 0 -> VertexSky
                        prereqState.isChecking -> VertexSky
                        prereqState.isSatisfied -> DiamondEmerald
                        else -> DiamondRose
                    }
                    val pillTextColor = when {
                        hasActive -> InkPrimary
                        suspendedCount > 0 -> VertexSky
                        prereqState.isChecking -> VertexSky
                        prereqState.isSatisfied -> DiamondEmeraldText
                        else -> DiamondRose
                    }
                    Surface(
                        color = pillBg,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, pillBorder),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(end = 8.dp)
                            .clip(CircleShape)
                            .clickable {
                                pendingLaunchProfile = null
                                showPrerequisiteSheet = true
                                prerequisiteMonitor.refreshAsync(showCheckingIndicator = false)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DiamondDot(
                                color = pillDotColor,
                                size = 6.dp
                            )
                            Text(
                                text = statusText,
                                color = pillTextColor,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Alabaster)
                                .border(1.dp, SwissLine, CircleShape)
                                .springClickable(haptic = true) { showBatchDialog = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppIcons.LibraryAdd,
                                contentDescription = "批量创建",
                                tint = InkPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Editorial Serif Brand Title + Count Pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "PhoneBrowser",
                        fontFamily = AtelierSerifFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 29.sp,
                        letterSpacing = (-0.6).sp,
                        color = InkPrimary
                    )
                    Surface(
                        color = Alabaster,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, SwissLine)
                    ) {
                        Text(
                            text = "${profiles.size} 环境",
                            color = InkSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                if (!prereqState.isSatisfied && !prereqState.isChecking) {
                    ProxyPrerequisiteAlertStrip(
                        state = prereqState,
                        onActionClick = {
                            when {
                                prereqState.canOneTapEnableChained -> {
                                    scope.launch {
                                        val targetUrl = preProxyUrl.ifBlank { ProfileRepository.DEFAULT_PRE_PROXY_URL }
                                        repository.updatePreProxySettings(true, targetUrl)
                                        val next = prerequisiteMonitor.checkNow(showCheckingIndicator = true)
                                        if (next.isSatisfied) {
                                            Toast.makeText(context, "已开启链式代理", Toast.LENGTH_SHORT).show()
                                        } else {
                                            pendingLaunchProfile = null
                                            showPrerequisiteSheet = true
                                        }
                                    }
                                }
                                prereqState.canOneTapDisableChainedForVpn -> {
                                    scope.launch {
                                        repository.updatePreProxySettings(false, preProxyUrl)
                                        val next = prerequisiteMonitor.checkNow(showCheckingIndicator = true)
                                        if (next.isSatisfied) {
                                            Toast.makeText(context, "已切回系统 VPN", Toast.LENGTH_SHORT).show()
                                        } else {
                                            pendingLaunchProfile = null
                                            showPrerequisiteSheet = true
                                        }
                                    }
                                }
                                else -> {
                                    pendingLaunchProfile = null
                                    showPrerequisiteSheet = true
                                }
                            }
                        }
                    )
                    Spacer(Modifier.height(12.dp))
                } else {
                    Spacer(Modifier.height(2.dp))
                }

                // Spacious, Swipeable, 120Hz Silky Stacked Profile Deck
                if (deckProfiles.isEmpty()) {
                    SwissCard(shape = RoundedCornerShape(18.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "创建第一个独立环境",
                                    color = InkPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = "独立内核与指纹隔离",
                                    color = InkSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            VertexPrimaryButton(
                                text = "新建环境",
                                onClick = onCreateProfile
                            )
                        }
                    }
                } else {
                    VertexStackedProfileDeck(
                        profiles = deckProfiles,
                        frontIndex = deckFrontIndex.coerceIn(0, deckProfiles.lastIndex),
                        activeProfileId = activeProfileId,
                        workspaceById = workspaceById,
                        collisionByIdMap = collisionByIdMap,
                        busyMap = busyMap,
                        canRotateLookup = { p -> canRotateProfileWhenClosed(p) },
                        canSwapStaticLookup = { p, canRot -> canSwapStaticNodeWhenClosed(p, canRot) },
                        tabCountLookup = { pid -> slotManager.getProfileTabCount(pid).coerceAtLeast(1) },
                        onChangeFront = { idx ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            deckFrontIndex = idx
                        },
                        onLaunch = launchProfileAction,
                        onCloseContainer = closeContainerAction,
                        onRotateIp = rotateProfileAction,
                        onSwapProxyNode = { p ->
                            swapNodeTargetProfile = p
                            showSwapNodePicker = true
                            showSwapProxyLibrary = false
                        },
                        onCheckIp = checkProfileAction,
                        onEdit = onEditProfile,
                        onClone = { p ->
                            repository.cloneProfile(
                                source = p,
                                physicalWidthPx = slotManager.resolveHostPhysicalWidthPx()
                            )
                            Toast.makeText(context, "已复制并刷新指纹种子", Toast.LENGTH_SHORT).show()
                        },
                        onClearCache = clearCacheAction,
                        onDelete = deleteProfileAction
                    )
                }
            }
        }

        // ==================== 2. SWISS HATCH ARCHITECTURAL BAND ====================
        item(key = "swiss_hatch") {
            SwissHatchDivider()
        }

        // ==================== 3. SEARCH & FIGURE-1 FILTER PILLS ====================
        item(key = "search_and_filters") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(top = 14.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Alabaster)
                        .border(1.dp, SwissLine, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = AppIcons.Search,
                        contentDescription = null,
                        tint = InkTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "搜索环境、国家或设备",
                                color = InkTertiary,
                                fontSize = 13.5.sp
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(color = InkPrimary, fontSize = 13.5.sp),
                            cursorBrush = SolidColor(VertexSky),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            imageVector = AppIcons.Close,
                            contentDescription = "清除",
                            tint = InkTertiary,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { searchQuery = "" }
                        )
                    }
                }

                // Figure 1 Style Group Filter Pills (cloud highlight + tiny black dot)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    groups.forEach { grp ->
                        val active = selectedGroup == grp
                        val bg by animateColorAsState(
                            targetValue = if (active) CloudSelected else Color.Transparent,
                            label = "grpBg"
                        )
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(bg)
                                .border(
                                    width = 1.dp,
                                    color = if (active) Color(0x16171717) else SwissLine,
                                    shape = CircleShape
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedGroup = grp
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = grp,
                                color = if (active) InkPrimary else InkSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                            )
                            if (active) {
                                Box(
                                    modifier = Modifier
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(InkPrimary)
                                )
                            }
                        }
                    }
                }

                // Single-line compact IP Collision Alert Strip (ID-keyed & strictly targets CLOSED dynamic profiles)
                if (collisionByIdMap.isNotEmpty()) {
                    val profilesById = remember(profiles) { profiles.associateBy { it.id } }
                    val prioritizedEntry = collisionByIdMap.entries.firstOrNull { (_, ids) ->
                        ids.any { id ->
                            val p = profilesById[id] ?: return@any false
                            resolveWorkspaceState(p.id) == WorkspaceContainerState.CLOSED &&
                                canRotateProfileWhenClosed(p)
                        }
                    } ?: collisionByIdMap.entries.first()
                    val collidingProfiles = prioritizedEntry.value.mapNotNull { profilesById[it] }
                    Surface(
                        color = DiamondRoseSoft,
                        shape = RoundedCornerShape(11.dp),
                        border = BorderStroke(1.dp, DiamondRoseBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                DiamondDot(color = DiamondRose, size = 6.dp)
                                Text(
                                    text = "${prioritizedEntry.value.size} 个环境共享出口 IP",
                                    color = DiamondRose,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "一键换 IP ›",
                                color = DiamondRose,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        val closedRotatable = collidingProfiles.lastOrNull { p ->
                                            resolveWorkspaceState(p.id) == WorkspaceContainerState.CLOSED &&
                                                canRotateProfileWhenClosed(p)
                                        }
                                        if (closedRotatable != null) {
                                            if (closedRotatable.id !in busyMap) {
                                                rotateProfileAction(closedRotatable)
                                            }
                                        } else {
                                            val anyRotatable = collidingProfiles.any { canRotateProfileWhenClosed(it) }
                                            val guidance = if (anyRotatable) {
                                                "冲突动态容器正在运行或挂起，请先关闭容器后再换 IP"
                                            } else {
                                                "冲突容器均为静态或直连代理，请在关闭态通过「⋯」更换代理节点"
                                            }
                                            Toast.makeText(context, guidance, Toast.LENGTH_LONG).show()
                                        }
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        // ==================== 4. FLAG + CUSTOM TITLE + THREE-STATE PROFILE LIST ====================
        if (filtered.isEmpty() && profiles.isNotEmpty()) {
            item(key = "empty_filter") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("无匹配环境", color = InkTertiary, fontSize = 13.5.sp)
                }
            }
        } else if (listProfiles.isNotEmpty()) {
            items(listProfiles, key = { it.id }) { profile ->
                val wsState = resolveWorkspaceState(profile.id)
                val wsEntry = workspaceById[profile.id]
                val busyLabel = busyMap[profile.id]
                val canRotate = remember(profile, proxyNodes) { canRotateProfileWhenClosed(profile) }
                val canSwapStatic = remember(profile, canRotate) { canSwapStaticNodeWhenClosed(profile, canRotate) }
                val tabCount = remember(profile.id, wsEntry?.suspendedAt, wsState) {
                    if (wsState == WorkspaceContainerState.SUSPENDED) {
                        slotManager.getProfileTabCount(profile.id).coerceAtLeast(1)
                    } else 0
                }
                val isColliding = profile.proxyBinding.lastExitIp
                    ?.takeIf { it.isSuccess }
                    ?.ip
                    ?.trim()
                    ?.let { ip -> collisionByIdMap[ip]?.contains(profile.id) == true } == true

                SwissProfileRowCard(
                    profile = profile,
                    workspaceState = wsState,
                    workspaceEntry = wsEntry,
                    tabCount = tabCount,
                    canRotateIpWhenClosed = canRotate,
                    canSwapStaticProxyNode = canSwapStatic,
                    busyLabel = busyLabel,
                    isIpColliding = isColliding,
                    onCardClick = { onEditProfile(profile) },
                    onLaunch = { launchProfileAction(profile) },
                    onCloseContainer = { closeContainerAction(profile) },
                    onRotateIp = { rotateProfileAction(profile) },
                    onSwapProxyNode = {
                        swapNodeTargetProfile = profile
                        showSwapNodePicker = true
                        showSwapProxyLibrary = false
                    },
                    onCheckIp = { checkProfileAction(profile) },
                    onClone = {
                        repository.cloneProfile(
                            source = profile,
                            physicalWidthPx = slotManager.resolveHostPhysicalWidthPx()
                        )
                        Toast.makeText(context, "已复制并刷新指纹种子", Toast.LENGTH_SHORT).show()
                    },
                    onClearCache = { clearCacheAction(profile) },
                    onDelete = { deleteProfileAction(profile) },
                    modifier = Modifier
                        .animateItem()
                        .padding(horizontal = 18.dp, vertical = 5.dp)
                )
            }

            item(key = "home_rotation_rule_strip") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Alabaster)
                        .border(1.dp, SwissLine, RoundedCornerShape(10.dp))
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DiamondDot(color = InkPrimary, size = 5.dp)
                        Text(
                            text = "关闭态仅动态代理可换 IP",
                            color = InkSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "静态进「⋯」换节点",
                        color = InkTertiary,
                        fontSize = 10.5.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }

    // ==================== BATCH CREATE DIALOG ====================
    if (showBatchDialog) {
        var prefix by remember { mutableStateOf("TikTok-US") }
        var countText by remember { mutableStateOf("5") }
        var groupName by remember { mutableStateOf("社媒矩阵") }
        var platform by remember { mutableStateOf("TikTok") }
        var startUrl by remember { mutableStateOf("https://browserleaks.com/ip") }
        var selectedMode by remember { mutableStateOf(ProxyBindingMode.DIRECT) }
        var manualProxyLine by remember { mutableStateOf("") }
        var selectedNodeId by remember { mutableStateOf(proxyNodes.firstOrNull()?.id) }

        AlertDialog(
            onDismissRequest = { showBatchDialog = false },
            containerColor = PaperWhite,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    "批量创建环境",
                    fontFamily = AtelierSerifFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = InkPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompactTextField(prefix, { prefix = it }, "名称前缀", modifier = Modifier.weight(1.5f))
                        CompactTextField(countText, { countText = it.filter(Char::isDigit) }, "数量", modifier = Modifier.weight(0.7f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CompactTextField(groupName, { groupName = it }, "分组", modifier = Modifier.weight(1f))
                        CompactTextField(platform, { platform = it }, "平台", modifier = Modifier.weight(1f))
                    }
                    CompactTextField(startUrl, { startUrl = it }, "启动页 URL")
                    DropdownSelector(
                        label = "代理模式",
                        selectedText = when (selectedMode) {
                            ProxyBindingMode.DIRECT -> "直连"
                            ProxyBindingMode.MANUAL -> "粘贴账密代理"
                            ProxyBindingMode.POOL_NODE -> "已有代理节点"
                            else -> "直连"
                        },
                        options = listOf(
                            ProxyBindingMode.DIRECT to "直连",
                            ProxyBindingMode.MANUAL to "粘贴账密代理",
                            ProxyBindingMode.POOL_NODE to "已有代理节点"
                        ),
                        selectedValue = selectedMode,
                        onSelect = { selectedMode = it }
                    )
                    if (selectedMode == ProxyBindingMode.MANUAL) {
                        CompactTextField(
                            value = manualProxyLine,
                            onValueChange = { manualProxyLine = it },
                            label = "代理账密",
                            placeholder = "host:port:user:pass"
                        )
                    }
                    if (selectedMode == ProxyBindingMode.POOL_NODE) {
                        if (proxyNodes.isNotEmpty()) {
                            DropdownSelector(
                                label = "选择节点",
                                selectedText = proxyNodes.find { it.id == selectedNodeId }
                                    ?.let { resolveProxyNodeVisual(it).headline }
                                    ?: "选择已有节点",
                                options = proxyNodes.map { node ->
                                    val v = resolveProxyNodeVisual(node)
                                    node.id to "${v.headline} · ${v.gateway}"
                                },
                                selectedValue = selectedNodeId,
                                onSelect = { selectedNodeId = it }
                            )
                        } else {
                            Text("暂无已保存节点，可先导入或选粘贴账密", color = InkTertiary, fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = {
                VertexPrimaryButton(
                    text = "批量生成",
                    onClick = {
                        val count = countText.toIntOrNull()?.coerceIn(1, 50) ?: 5
                        val binding = when (selectedMode) {
                            ProxyBindingMode.MANUAL -> {
                                val parsed = ProxyParser.parseLine(manualProxyLine)
                                if (parsed != null) {
                                    ProfileProxyBinding(
                                        mode = ProxyBindingMode.MANUAL,
                                        protocol = parsed.protocol,
                                        host = parsed.host,
                                        port = parsed.port,
                                        username = parsed.username,
                                        password = parsed.password,
                                        refreshUrl = parsed.refreshUrl
                                    )
                                } else {
                                    ProfileProxyBinding(mode = ProxyBindingMode.DIRECT)
                                }
                            }
                            ProxyBindingMode.POOL_NODE -> ProfileProxyBinding(
                                mode = ProxyBindingMode.POOL_NODE,
                                poolNodeId = selectedNodeId
                            )
                            else -> ProfileProxyBinding(mode = ProxyBindingMode.DIRECT)
                        }
                        repository.batchCreateProfiles(
                            prefix = prefix.ifBlank { "Profile" },
                            count = count,
                            groupName = groupName.ifBlank { "默认分组" },
                            platform = platform.ifBlank { "通用" },
                            proxyBindingTemplate = binding,
                            startUrl = startUrl.ifBlank { "https://browserleaks.com/ip" },
                            physicalWidthPx = slotManager.resolveHostPhysicalWidthPx()
                        )
                        showBatchDialog = false
                        Toast.makeText(context, "已生成 $count 个独立环境", Toast.LENGTH_SHORT).show()
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { showBatchDialog = false }) {
                    Text("取消", color = InkSecondary)
                }
            }
        )
    }

    if (showPrerequisiteSheet) {
        ProxyPrerequisiteSheet(
            repository = repository,
            prerequisiteMonitor = prerequisiteMonitor,
            launchProfileName = pendingLaunchProfile?.name,
            onDismiss = {
                showPrerequisiteSheet = false
                pendingLaunchProfile = null
            },
            onOpenPreProxySettings = {
                showPrerequisiteSheet = false
                pendingLaunchProfile = null
                onOpenPreProxySettings()
            },
            onContinueLaunch = pendingLaunchProfile?.let { target ->
                {
                    showPrerequisiteSheet = false
                    pendingLaunchProfile = null
                    executeLaunchProfile(target)
                }
            }
        )
    }

    blockedConflict?.let { conflict ->
        val targetProf = remember(conflict.targetProfileId, profiles) {
            repository.getProfile(conflict.targetProfileId)
        }
        val targetCanRotate = remember(targetProf, proxyNodes) {
            targetProf?.let { canRotateProfileWhenClosed(it) } ?: false
        }
        val targetProxyLabel = targetProf?.let { resolveProxyTypeDisplay(it, targetCanRotate) } ?: "目标容器"
        val peerTabs = remember(conflict.conflictingProfileId) {
            slotManager.getProfileTabCount(conflict.conflictingProfileId).coerceAtLeast(1)
        }

        IpCollisionBlockSheet(
            conflict = conflict,
            targetProxyLabel = targetProxyLabel,
            conflictingTabCount = peerTabs,
            reassuranceText = "当前容器运行不受影响",
            secondaryButtonText = if (activeProfileId != null) "返回当前容器" else "暂不开启",
            onForceCloseAndSwitch = {
                blockedConflict = null
                val target = repository.getProfile(conflict.targetProfileId) ?: return@IpCollisionBlockSheet
                scope.launch {
                    busyMap[target.id] = "切换中"
                    val res = slotManager.launchProfile(
                        callerContext = context,
                        profile = target,
                        forceCloseConflictProfileId = conflict.conflictingProfileId
                    )
                    busyMap.remove(target.id)
                    res.onFailure { err ->
                        if (err is IpCollisionException) {
                            blockedConflict = err.conflict
                        } else {
                            Toast.makeText(context, err.message ?: "启动失败", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            },
            onReturnToCurrent = { blockedConflict = null }
        )
    }

    swapNodeTargetProfile?.let { target ->
        if (showSwapProxyLibrary) {
            ProxyLibrarySheet(
                repository = repository,
                slotManager = slotManager,
                selectedNodeId = target.proxyBinding.poolNodeId,
                onSelectNode = { nodeId ->
                    applySwappedProxyNode(target, nodeId)
                },
                onDismiss = {
                    showSwapProxyLibrary = false
                    swapNodeTargetProfile = null
                }
            )
        } else if (showSwapNodePicker) {
            ProxyNodePickerSheet(
                nodes = proxyNodes,
                selectedNodeId = target.proxyBinding.poolNodeId,
                onSelectNode = { nodeId ->
                    applySwappedProxyNode(target, nodeId)
                },
                onOpenManage = {
                    showSwapNodePicker = false
                    showSwapProxyLibrary = true
                },
                onDismiss = {
                    showSwapNodePicker = false
                    if (!showSwapProxyLibrary) {
                        swapNodeTargetProfile = null
                    }
                }
            )
        }
    }
}

private fun circularMod(value: Float, count: Int): Float {
    if (count <= 0) return 0f
    val c = count.toFloat()
    val m = value % c
    return if (m < 0f) m + c else m
}

private fun circularIndex(rounded: Int, count: Int): Int {
    if (count <= 0) return 0
    return ((rounded % count) + count) % count
}

private fun smoothStep(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

/**
 * Infinite Circular Rolodex (Turntable) Stacked Profile Deck:
 * - Unbounded wheelPos drives continuous 1:1 vertical AND horizontal circular rotation.
 * - Cards stay 100% solid opaque along a smooth over-the-top physical shuffle arc (zero flash/fade-out).
 * - Spine and full card contents crossfade smoothly with zero blank frames.
 */
@Composable
private fun VertexStackedProfileDeck(
    profiles: List<BrowserProfile>,
    frontIndex: Int,
    activeProfileId: String?,
    workspaceById: Map<String, WorkspaceEntry>,
    collisionByIdMap: Map<String, List<String>>,
    busyMap: Map<String, String>,
    canRotateLookup: (BrowserProfile) -> Boolean,
    canSwapStaticLookup: (BrowserProfile, Boolean) -> Boolean,
    tabCountLookup: (String) -> Int,
    onChangeFront: (Int) -> Unit,
    onLaunch: (BrowserProfile) -> Unit,
    onCloseContainer: (BrowserProfile) -> Unit,
    onRotateIp: (BrowserProfile) -> Unit,
    onSwapProxyNode: (BrowserProfile) -> Unit,
    onCheckIp: (BrowserProfile) -> Unit,
    onEdit: (BrowserProfile) -> Unit,
    onClone: (BrowserProfile) -> Unit,
    onClearCache: (BrowserProfile) -> Unit,
    onDelete: (BrowserProfile) -> Unit
) {
    val count = profiles.size
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val cardHeight = 128.dp
    val spineStep = 44.dp
    val spineStepPx = with(density) { spineStep.toPx() }
    val dragStepPx = with(density) { 88.dp.toPx() }
    val apexY = with(density) { -14.dp.toPx() }
    val horizArcPx = with(density) { 36.dp.toPx() }
    val cameraDist = 16f * density.density

    val totalDeckHeight = cardHeight + spineStep * (count - 1).coerceAtLeast(0)
    val settleSpring = remember { spring<Float>(dampingRatio = 0.86f, stiffness = 270f) }

    val wheelPos = remember(profiles.map { it.id }) { Animatable(frontIndex.toFloat()) }
    var isDragging by remember { mutableStateOf(false) }
    var activeDragAxis by remember { mutableIntStateOf(0) } // 0=none, 1=vertical, 2=horizontal
    var horizontalDir by remember { mutableStateOf(-1f) }
    var dragTiltX by remember { mutableStateOf(0f) }

    val currentFront by rememberUpdatedState(frontIndex)
    val currentOnChange by rememberUpdatedState(onChangeFront)

    val animateToCard: (Int) -> Unit = remember(count) {
        { targetIdx ->
            if (count > 0) {
                val safeTarget = targetIdx.coerceIn(0, count - 1)
                val curRounded = wheelPos.value.roundToInt()
                val curIdx = circularIndex(curRounded, count)
                var delta = safeTarget - curIdx
                if (delta > count / 2) delta -= count
                if (delta < -count / 2) delta += count
                if (safeTarget != currentFront) {
                    currentOnChange(safeTarget)
                }
                scope.launch {
                    wheelPos.animateTo(
                        targetValue = (curRounded + delta).toFloat(),
                        animationSpec = settleSpring
                    )
                }
            }
        }
    }

    LaunchedEffect(frontIndex, count) {
        if (count > 0 && !isDragging) {
            val curRounded = wheelPos.value.roundToInt()
            val curIdx = circularIndex(curRounded, count)
            if (curIdx != frontIndex) {
                var delta = frontIndex - curIdx
                if (delta > count / 2) delta -= count
                if (delta < -count / 2) delta += count
                wheelPos.animateTo(
                    targetValue = (curRounded + delta).toFloat(),
                    animationSpec = settleSpring
                )
            }
        }
    }

    val currentVisualFront = if (count > 0) circularIndex(wheelPos.value.roundToInt(), count) else 0

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(totalDeckHeight)
                .pointerInput(count) {
                    if (count <= 1) return@pointerInput
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val down = event.changes.firstOrNull { it.pressed }
                            if (event.type != PointerEventType.Press || down == null) continue

                            val pointerId = down.id
                            val startPos = down.position
                            var lockedAxis = 0 // 0=undecided, 1=vertical, 2=horizontal
                            val startWheel = wheelPos.value
                            val startIdx = circularIndex(startWheel.roundToInt(), count)
                            val velocityTracker = VelocityTracker()
                            velocityTracker.addPosition(down.uptimeMillis, down.position)
                            val touchSlop = viewConfiguration.touchSlop

                            while (true) {
                                val moveEvent = awaitPointerEvent()
                                val change = moveEvent.changes.firstOrNull { it.id == pointerId }
                                    ?: moveEvent.changes.firstOrNull()
                                    ?: break

                                if (!change.pressed) {
                                    if (lockedAxis != 0) {
                                        val vel = velocityTracker.calculateVelocity()
                                        val curWheel = wheelPos.value
                                        var targetStep = curWheel.roundToInt()
                                        val curIdxAtRelease = circularIndex(targetStep, count)
                                        val mainVel = if (lockedAxis == 1) -vel.y else -vel.x
                                        if (curIdxAtRelease == startIdx && abs(mainVel) > 550f) {
                                            targetStep += if (mainVel > 0f) 1 else -1
                                        }
                                        val finalIdx = circularIndex(targetStep, count)
                                        isDragging = false
                                        activeDragAxis = 0
                                        dragTiltX = 0f
                                        if (finalIdx != currentFront) {
                                            currentOnChange(finalIdx)
                                        }
                                        scope.launch {
                                            wheelPos.animateTo(
                                                targetValue = targetStep.toFloat(),
                                                animationSpec = settleSpring
                                            )
                                        }
                                    } else {
                                        isDragging = false
                                        activeDragAxis = 0
                                        dragTiltX = 0f
                                    }
                                    break
                                }

                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                val totalDx = change.position.x - startPos.x
                                val totalDy = change.position.y - startPos.y

                                if (lockedAxis == 0) {
                                    if (abs(totalDy) > touchSlop && abs(totalDy) >= abs(totalDx)) {
                                        lockedAxis = 1
                                        isDragging = true
                                        activeDragAxis = 1
                                    } else if (abs(totalDx) > touchSlop && abs(totalDx) > abs(totalDy)) {
                                        lockedAxis = 2
                                        isDragging = true
                                        activeDragAxis = 2
                                    }
                                }

                                if (lockedAxis == 1) {
                                    change.consume()
                                    val deltaY = change.position.y - change.previousPosition.y
                                    val nextWheel = wheelPos.value - deltaY / dragStepPx
                                    scope.launch {
                                        wheelPos.snapTo(nextWheel)
                                    }
                                    val hoveredIdx = circularIndex(nextWheel.roundToInt(), count)
                                    if (hoveredIdx != currentFront) {
                                        currentOnChange(hoveredIdx)
                                    }
                                } else if (lockedAxis == 2) {
                                    change.consume()
                                    val deltaX = change.position.x - change.previousPosition.x
                                    if (abs(deltaX) > 0.5f) {
                                        horizontalDir = if (deltaX < 0f) -1f else 1f
                                    }
                                    val nextWheel = wheelPos.value - deltaX / dragStepPx
                                    dragTiltX = (totalDx * 0.16f).coerceIn(-18f, 18f)
                                    scope.launch {
                                        wheelPos.snapTo(nextWheel)
                                    }
                                    val hoveredIdx = circularIndex(nextWheel.roundToInt(), count)
                                    if (hoveredIdx != currentFront) {
                                        currentOnChange(hoveredIdx)
                                    }
                                }
                            }
                        }
                    }
                },
            contentAlignment = Alignment.TopCenter
        ) {
            profiles.forEachIndexed { idx, profile ->
                val d = if (count <= 1) 0f else circularMod(idx - wheelPos.value, count)
                val isDominantFront = idx == currentVisualFront
                val wsEntry = workspaceById[profile.id]
                val wsState = if (profile.id == activeProfileId) {
                    WorkspaceContainerState.ACTIVE
                } else {
                    wsEntry?.state ?: WorkspaceContainerState.CLOSED
                }
                val isLive = wsState == WorkspaceContainerState.ACTIVE
                val isSuspended = wsState == WorkspaceContainerState.SUSPENDED
                val isColliding = profile.proxyBinding.lastExitIp
                    ?.takeIf { it.isSuccess }
                    ?.ip
                    ?.trim()
                    ?.let { ip -> collisionByIdMap[ip]?.contains(profile.id) == true } == true
                val canRotate = canRotateLookup(profile)
                val canSwapStatic = canSwapStaticLookup(profile, canRotate)
                val busyLabel = busyMap[profile.id]
                val countryCode = wsEntry?.lockedCountryCode?.trim()?.uppercase()?.takeIf { it.length == 2 }
                    ?: resolveProfileCountryCode(profile)
                val flagEmoji = remember(countryCode) { countryCodeToFlagEmoji(countryCode) }
                val deviceDisplay = buildDeviceDisplay(profile)
                val tabCount = remember(profile.id, wsEntry?.suspendedAt, wsState) {
                    if (isSuspended) tabCountLookup(profile.id) else 0
                }

                val frontSlotY = (count - 1).coerceAtLeast(0) * spineStepPx
                val backScale = 1.0f - (count - 1).coerceAtLeast(0) * 0.055f

                val cardY: Float
                val cardScale: Float
                val cardZ: Float
                val cardRotX: Float
                val cardShiftX: Float

                if (d <= (count - 1).toFloat() || count <= 1) {
                    val slotPos = (count - 1).coerceAtLeast(0) - d
                    cardY = slotPos * spineStepPx
                    cardScale = (1.0f - d * 0.055f).coerceIn(0.84f, 1.0f)
                    cardZ = count - d
                    cardRotX = 0f
                    cardShiftX = 0f
                } else {
                    // Continuous solid over-the-top physical shuffle arc (zero teleport & zero fade-out)
                    val wrapT = (count - d).coerceIn(0f, 1f)
                    val split = 0.54f
                    if (wrapT < split) {
                        val p = smoothStep(wrapT / split)
                        cardY = frontSlotY + (apexY - frontSlotY) * p
                        cardScale = 1.0f + (0.915f - 1.0f) * p
                        cardZ = count + 1.0f
                    } else {
                        val p = smoothStep((wrapT - split) / (1f - split))
                        cardY = apexY + (0f - apexY) * p
                        cardScale = 0.915f + (backScale - 0.915f) * p
                        cardZ = 0.2f
                    }
                    val arcSin = sin(wrapT * PI).toFloat()
                    cardRotX = -arcSin * 7.5f
                    cardShiftX = if (activeDragAxis == 2) arcSin * horizArcPx * horizontalDir else 0f
                }

                // Continuous frontness (1f at front -> 0f at back) driving single-header morph (zero blank frames & zero double text)
                val distFromFront = if (count <= 1) 0f else minOf(d, count - d)
                val frontness = smoothStep((1f - distFromFront).coerceIn(0f, 1f))
                val bottomAlpha = smoothStep(((frontness - 0.32f) / 0.58f).coerceIn(0f, 1f))
                val inlineDeviceAlpha = smoothStep(((0.45f - frontness) / 0.40f).coerceIn(0f, 1f))
                val stackedDeviceAlpha = smoothStep(((frontness - 0.35f) / 0.50f).coerceIn(0f, 1f))
                val menuAlpha = smoothStep(((frontness - 0.50f) / 0.45f).coerceIn(0f, 1f))

                val activeBorderTarget = when {
                    isLive -> Color(0x6610B981)
                    isSuspended -> Color(0x4D2563EB)
                    isColliding -> DiamondRoseBorder
                    isDragging -> Color(0x662563EB)
                    else -> Color(0xFFDADADA)
                }
                val cardBorder = lerp(SwissLine, activeBorderTarget, frontness)
                val cardBg = lerp(Alabaster, PaperWhite, frontness)
                val cardElevation = (1f + 11f * frontness).dp

                var menuExpanded by remember { mutableStateOf(false) }
                val interactiveEnabled = frontness > 0.6f

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(cardHeight)
                        .zIndex(cardZ)
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0.5f, 0f)
                            cameraDistance = cameraDist
                            scaleX = cardScale
                            scaleY = cardScale
                            translationY = cardY
                            translationX = cardShiftX + (if (isDominantFront && activeDragAxis == 2) dragTiltX else 0f)
                            rotationX = cardRotX
                            rotationZ = if (isDominantFront && activeDragAxis == 2) (dragTiltX / 12f) else 0f
                            alpha = 1f
                        }
                        .shadow(
                            elevation = cardElevation,
                            shape = RoundedCornerShape(18.dp),
                            ambientColor = Color(0x18000000),
                            spotColor = Color(0x22000000)
                        )
                        .clip(RoundedCornerShape(18.dp))
                        .background(cardBg)
                        .border(1.dp, cardBorder, RoundedCornerShape(18.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (isDominantFront) onEdit(profile) else animateToCard(idx)
                        }
                ) {
                    val topPad = (10f + 3f * frontness).dp
                    val flagBoxSize = (24f + 18f * frontness).dp
                    val flagBoxRadius = (7f + 5f * frontness).dp

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 15.dp, end = 15.dp, top = topPad, bottom = 13.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Single persistent header row: Flag + Title NEVER vanish or double-expose
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(flagBoxSize)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(flagBoxRadius))
                                        .background(if (frontness > 0.5f) Alabaster else PaperWhite)
                                        .border(1.dp, SwissLine, RoundedCornerShape(flagBoxRadius)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (flagEmoji != null) {
                                        Text(
                                            text = flagEmoji,
                                            fontSize = (13f + 8f * frontness).sp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = AppIcons.Public,
                                            contentDescription = null,
                                            tint = InkSecondary,
                                            modifier = Modifier.size((13f + 7f * frontness).dp)
                                        )
                                    }
                                }
                                if ((isLive || isSuspended || isColliding) && menuAlpha > 0.05f) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(10.dp)
                                            .graphicsLayer { alpha = menuAlpha }
                                            .clip(CircleShape)
                                            .background(PaperWhite),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        DiamondDot(
                                            color = when {
                                                isLive -> DiamondEmerald
                                                isSuspended -> VertexSky
                                                else -> DiamondRose
                                            },
                                            size = 5.5.dp
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.width((8f + 4f * frontness).dp))

                            Column(
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = profile.name,
                                    color = InkPrimary,
                                    fontSize = (13.5f + 1.5f * frontness).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.graphicsLayer {
                                        translationY = (1f - frontness) * with(density) { 6.dp.toPx() }
                                    }
                                )
                                Text(
                                    text = deviceDisplay,
                                    color = InkSecondary,
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.graphicsLayer { alpha = stackedDeviceAlpha }
                                )
                            }

                            Box(contentAlignment = Alignment.CenterEnd) {
                                if (inlineDeviceAlpha > 0.02f) {
                                    Text(
                                        text = deviceDisplay,
                                        color = InkTertiary,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.graphicsLayer { alpha = inlineDeviceAlpha }
                                    )
                                }
                                if (menuAlpha > 0.02f) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.graphicsLayer { alpha = menuAlpha }
                                    ) {
                                        when (wsState) {
                                            WorkspaceContainerState.ACTIVE -> {
                                                HomeStateBadge(
                                                    text = "运行中",
                                                    bg = DiamondEmeraldSoft,
                                                    border = Color(0x3310B981),
                                                    dot = DiamondEmerald,
                                                    fg = DiamondEmeraldText
                                                )
                                                Spacer(Modifier.width(6.dp))
                                            }
                                            WorkspaceContainerState.SUSPENDED -> {
                                                HomeStateBadge(
                                                    text = "已挂起",
                                                    bg = VertexSkySoft,
                                                    border = Color(0x282563EB),
                                                    dot = VertexSky,
                                                    fg = VertexSky
                                                )
                                            }
                                            WorkspaceContainerState.CLOSED -> {
                                                HomeNeutralBadge(text = "已关闭")
                                                Spacer(Modifier.width(6.dp))
                                            }
                                        }
                                        if (!isSuspended) {
                                            Icon(
                                                imageVector = AppIcons.MoreHoriz,
                                                contentDescription = "更多",
                                                tint = InkTertiary,
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .clickable(enabled = interactiveEnabled) { menuExpanded = true }
                                                    .padding(1.dp)
                                            )
                                            if (menuExpanded) {
                                                ProfileActionSheet(
                                                    profile = profile,
                                                    countryCode = resolveProfileCountryCode(profile),
                                                    workspaceState = wsState,
                                                    canRotateIpWhenClosed = canRotate,
                                                    canSwapStaticProxyNode = canSwapStatic,
                                                    onDismiss = { menuExpanded = false },
                                                    onRotateIp = if (wsState == WorkspaceContainerState.CLOSED && canRotate) {
                                                        { onRotateIp(profile) }
                                                    } else null,
                                                    onSwapProxyNode = if (wsState == WorkspaceContainerState.CLOSED && canSwapStatic) {
                                                        { onSwapProxyNode(profile) }
                                                    } else null,
                                                    onEdit = { onEdit(profile) },
                                                    onCheckIp = { onCheckIp(profile) },
                                                    onClone = { onClone(profile) },
                                                    onClearCache = { onClearCache(profile) },
                                                    onDelete = { onDelete(profile) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Bottom Row (IP / Tabs + 3-state CTA) fades in cleanly as card arrives at front
                        if (bottomAlpha > 0.02f) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer { alpha = bottomAlpha },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val lockedIp = wsEntry?.lockedExitIp?.takeIf { it.isNotBlank() }
                                val exit = profile.proxyBinding.lastExitIp?.takeIf { it.isSuccess }
                                val effectiveIp = lockedIp ?: exit?.ip
                                val ipInfoAnnotated = when {
                                    isSuspended -> buildCardSubtitleAnnotated(
                                        prefix = "$tabCount 标签 · ",
                                        monoTail = effectiveIp ?: if (profile.proxyBinding.mode == ProxyBindingMode.DIRECT) "本机出口" else "已锁定",
                                        tailIsMono = !effectiveIp.isNullOrBlank()
                                    )
                                    profile.proxyBinding.mode == ProxyBindingMode.DIRECT ->
                                        AnnotatedString("直连 · 本机出口")
                                    !effectiveIp.isNullOrBlank() -> buildCardSubtitleAnnotated(
                                        prefix = "${resolveProxyTypeDisplay(profile, canRotate)} · ",
                                        monoTail = effectiveIp,
                                        tailIsMono = true
                                    )
                                    else -> AnnotatedString(resolveProxyTypeDisplay(profile, canRotate))
                                }
                                Text(
                                    text = ipInfoAnnotated,
                                    color = if (isColliding) DiamondRose else InkTertiary,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    when (wsState) {
                                        WorkspaceContainerState.ACTIVE -> {
                                            VertexPrimaryButton(
                                                text = busyLabel ?: "进入",
                                                enabled = interactiveEnabled,
                                                loading = busyLabel != null,
                                                onClick = { onLaunch(profile) },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 15.dp, vertical = 7.dp)
                                            )
                                        }
                                        WorkspaceContainerState.SUSPENDED -> {
                                            VertexSecondaryButton(
                                                text = if (busyLabel == "关闭中") "关闭中" else "关闭",
                                                enabled = interactiveEnabled && busyLabel == null,
                                                onClick = { onCloseContainer(profile) },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 7.dp)
                                            )
                                            VertexSoftSkyButton(
                                                text = if (busyLabel != null && busyLabel != "关闭中") busyLabel else "切入",
                                                enabled = interactiveEnabled,
                                                loading = busyLabel != null && busyLabel != "关闭中",
                                                onClick = { onLaunch(profile) },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp)
                                            )
                                        }
                                        WorkspaceContainerState.CLOSED -> {
                                            if (canRotate) {
                                                RotatePillButton(
                                                    busy = busyLabel == "换IP",
                                                    enabled = interactiveEnabled && busyLabel == null,
                                                    onClick = { onRotateIp(profile) }
                                                )
                                            }
                                            VertexPrimaryButton(
                                                text = if (busyLabel != null && busyLabel != "换IP") busyLabel else "打开",
                                                enabled = interactiveEnabled && busyLabel != "换IP",
                                                loading = busyLabel != null && busyLabel != "换IP",
                                                onClick = { onLaunch(profile) },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Spacer(Modifier.height(1.dp))
                        }
                    }
                }
            }
        }

        // Right-edge minimal vertical rail indicator
        if (count > 1) {
            Spacer(Modifier.width(8.dp))
            Column(
                verticalArrangement = Arrangement.spacedBy(5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                repeat(count) { idx ->
                    val selected = idx == currentVisualFront
                    val pillHeight by animateDpAsState(
                        targetValue = if (selected) 22.dp else 5.dp,
                        animationSpec = AtelierMotion.PillSpring,
                        label = "railH_$idx"
                    )
                    val pillColor by animateColorAsState(
                        targetValue = if (selected) InkPrimary else SwissLine,
                        label = "railC_$idx"
                    )
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(pillHeight)
                            .clip(CircleShape)
                            .background(pillColor)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (!selected) animateToCard(idx)
                            }
                    )
                }
            }
        }
    }
}

/**
 * Clean 3-state Swiss Profile Row Card (Screen 5A):
 * - ACTIVE (`运行中`): emerald accent, charcoal `进入` + `⋯`, no rotate IP.
 * - SUSPENDED (`已挂起`): sky accent, `N 标签 · IP`, `关闭` + sky `切入`, no `⋯` / rotate IP.
 * - CLOSED + dynamic-capable: neutral `已关闭`, compact `⟳ 换IP` pill + `打开` + `⋯`.
 * - CLOSED + static or DIRECT: neutral `已关闭`, `打开` + `⋯`, no rotate IP.
 */
@Composable
private fun SwissProfileRowCard(
    profile: BrowserProfile,
    workspaceState: WorkspaceContainerState,
    workspaceEntry: WorkspaceEntry?,
    tabCount: Int,
    canRotateIpWhenClosed: Boolean,
    canSwapStaticProxyNode: Boolean,
    busyLabel: String?,
    isIpColliding: Boolean,
    onCardClick: () -> Unit,
    onLaunch: () -> Unit,
    onCloseContainer: () -> Unit,
    onRotateIp: () -> Unit,
    onSwapProxyNode: () -> Unit,
    onCheckIp: () -> Unit,
    onClone: () -> Unit,
    onClearCache: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val countryCode = workspaceEntry?.lockedCountryCode?.trim()?.uppercase()?.takeIf { it.length == 2 }
        ?: resolveProfileCountryCode(profile)
    val isActive = workspaceState == WorkspaceContainerState.ACTIVE
    val isSuspended = workspaceState == WorkspaceContainerState.SUSPENDED
    val isClosed = workspaceState == WorkspaceContainerState.CLOSED

    val lockedIp = workspaceEntry?.lockedExitIp?.takeIf { it.isNotBlank() }
    val verifiedIp = profile.proxyBinding.lastExitIp?.takeIf { it.isSuccess }?.ip?.takeIf { it.isNotBlank() }
    val effectiveIp = lockedIp ?: verifiedIp
    val proxyTypeLabel = resolveProxyTypeDisplay(profile, canRotateIpWhenClosed)

    val subtitleAnnotated = when {
        isSuspended -> buildCardSubtitleAnnotated(
            prefix = "${tabCount.coerceAtLeast(1)} 标签 · ",
            monoTail = effectiveIp ?: if (profile.proxyBinding.mode == ProxyBindingMode.DIRECT) "本机出口" else "已锁定",
            tailIsMono = !effectiveIp.isNullOrBlank()
        )
        profile.proxyBinding.mode == ProxyBindingMode.DIRECT ->
            AnnotatedString("直连 · 本机出口")
        !effectiveIp.isNullOrBlank() -> buildCardSubtitleAnnotated(
            prefix = "$proxyTypeLabel · ",
            monoTail = effectiveIp,
            tailIsMono = true
        )
        else -> AnnotatedString("$proxyTypeLabel · 待检测")
    }

    SwissCard(
        shape = RoundedCornerShape(15.dp),
        containerColor = if (isActive) Color(0xFFFBFEFC) else PaperWhite,
        borderColor = when {
            isActive -> Color(0x5710B981)
            isSuspended -> Color(0x422563EB)
            isIpColliding -> DiamondRoseBorder
            else -> SwissLine
        },
        shadowElevation = 1.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onCardClick)
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CountryFlagBadge(
                countryCode = countryCode,
                statusColor = when {
                    isActive -> DiamondEmerald
                    isSuspended -> VertexSky
                    isIpColliding -> DiamondRose
                    else -> null
                },
                size = 36.dp
            )
            Spacer(Modifier.width(9.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = profile.name,
                        color = InkPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    when (workspaceState) {
                        WorkspaceContainerState.ACTIVE -> HomeStateBadge(
                            text = "运行中",
                            bg = DiamondEmeraldSoft,
                            border = Color(0x3310B981),
                            dot = DiamondEmerald,
                            fg = DiamondEmeraldText
                        )
                        WorkspaceContainerState.SUSPENDED -> HomeStateBadge(
                            text = "已挂起",
                            bg = VertexSkySoft,
                            border = Color(0x282563EB),
                            dot = VertexSky,
                            fg = VertexSky
                        )
                        WorkspaceContainerState.CLOSED -> HomeNeutralBadge(text = "已关闭")
                    }
                }
                Text(
                    text = subtitleAnnotated,
                    color = if (isIpColliding && isClosed) DiamondRose else InkTertiary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (workspaceState) {
                    WorkspaceContainerState.ACTIVE -> {
                        VertexPrimaryButton(
                            text = busyLabel ?: "进入",
                            loading = busyLabel != null,
                            onClick = onLaunch,
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    WorkspaceContainerState.SUSPENDED -> {
                        VertexSecondaryButton(
                            text = if (busyLabel == "关闭中") "关闭中" else "关闭",
                            enabled = busyLabel == null,
                            onClick = onCloseContainer,
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp)
                        )
                        VertexSoftSkyButton(
                            text = if (busyLabel != null && busyLabel != "关闭中") busyLabel else "切入",
                            enabled = busyLabel == null,
                            loading = busyLabel != null && busyLabel != "关闭中",
                            onClick = onLaunch,
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    WorkspaceContainerState.CLOSED -> {
                        if (canRotateIpWhenClosed) {
                            RotatePillButton(
                                busy = busyLabel == "换IP",
                                enabled = busyLabel == null,
                                onClick = onRotateIp
                            )
                        }
                        VertexSecondaryButton(
                            text = if (busyLabel != null && busyLabel != "换IP") busyLabel else "打开",
                            enabled = busyLabel == null,
                            onClick = onLaunch,
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(
                                horizontal = if (canRotateIpWhenClosed) 9.dp else 11.dp,
                                vertical = 6.dp
                            )
                        )
                    }
                }

                if (!isSuspended) {
                    Icon(
                        imageVector = AppIcons.MoreHoriz,
                        contentDescription = "更多",
                        tint = InkTertiary,
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .clickable { menuExpanded = true }
                            .padding(1.dp)
                    )
                    if (menuExpanded) {
                        ProfileActionSheet(
                            profile = profile,
                            countryCode = countryCode,
                            workspaceState = workspaceState,
                            canRotateIpWhenClosed = canRotateIpWhenClosed,
                            canSwapStaticProxyNode = canSwapStaticProxyNode,
                            onDismiss = { menuExpanded = false },
                            onRotateIp = if (isClosed && canRotateIpWhenClosed) onRotateIp else null,
                            onSwapProxyNode = if (isClosed && canSwapStaticProxyNode) onSwapProxyNode else null,
                            onEdit = onCardClick,
                            onCheckIp = onCheckIp,
                            onClone = onClone,
                            onClearCache = onClearCache,
                            onDelete = onDelete
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeStateBadge(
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
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.5.dp)
        ) {
            DiamondDot(color = dot, size = 4.2.dp)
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
private fun HomeNeutralBadge(text: String) {
    Surface(
        color = Alabaster,
        shape = CircleShape,
        border = BorderStroke(0.8.dp, SwissLine)
    ) {
        Text(
            text = text,
            color = InkTertiary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 5.5.dp, vertical = 1.5.dp)
        )
    }
}

@Composable
private fun RotatePillButton(
    busy: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val rotation = remember { Animatable(0f) }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(Alabaster)
            .border(1.dp, SwissLine, RoundedCornerShape(9.dp))
            .springClickable(enabled = enabled && !busy, haptic = true) {
                scope.launch {
                    rotation.snapTo(0f)
                    rotation.animateTo(360f, tween(580, easing = FastOutSlowInEasing))
                }
                onClick()
            }
            .padding(horizontal = 7.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (busy) {
            CircularProgressIndicator(
                color = VertexSky,
                strokeWidth = 1.6.dp,
                modifier = Modifier.size(12.dp)
            )
        } else {
            Icon(
                imageVector = AppIcons.Sync,
                contentDescription = "换IP",
                tint = InkSecondary,
                modifier = Modifier
                    .size(12.5.dp)
                    .graphicsLayer { rotationZ = rotation.value }
            )
        }
        Text(
            text = "换IP",
            color = InkPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

private fun buildCardSubtitleAnnotated(
    prefix: String,
    monoTail: String,
    tailIsMono: Boolean
): AnnotatedString = buildAnnotatedString {
    append(prefix)
    if (tailIsMono) {
        withStyle(SpanStyle(fontFamily = AtelierMonoFamily)) {
            append(monoTail)
        }
    } else {
        append(monoTail)
    }
}

private fun resolveProxyTypeDisplay(profile: BrowserProfile, canRotate: Boolean): String = when (profile.proxyBinding.mode) {
    ProxyBindingMode.DIRECT -> "直连"
    ProxyBindingMode.DYNAMIC_TEMPLATE,
    ProxyBindingMode.DYNAMIC_API_POOL -> "动态住宅"
    ProxyBindingMode.MANUAL,
    ProxyBindingMode.POOL_NODE -> if (canRotate) "动态住宅" else "静态节点"
}

/**
 * Resolves the active ISO-2 country code for a profile:
 * 1) Verified exit IP countryCode (highest priority)
 * 2) Configured Dynamic Residential template countryCode
 * 3) null for Direct / undetected proxies (renders clean globe icon)
 */
private fun resolveProfileCountryCode(profile: BrowserProfile): String? {
    val exitCc = profile.proxyBinding.lastExitIp?.countryCode?.trim()?.uppercase()
    if (!exitCc.isNullOrBlank() && exitCc.length == 2) return exitCc
    return null
}

/**
 * Concise simulated device name shown cleanly beneath the custom profile title.
 */
private fun buildDeviceDisplay(profile: BrowserProfile): String {
    val fp = profile.fingerprint
    val brand = fp.deviceBrand.trim()
    val model = fp.deviceModel.trim()
    return when {
        brand.isNotBlank() && model.isNotBlank() && !model.startsWith(brand, ignoreCase = true) ->
            "$brand $model"
        model.isNotBlank() -> model
        brand.isNotBlank() -> brand
        else -> fp.osType.label
    }
}
