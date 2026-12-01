package com.phonebrowser.app.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sync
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.phonebrowser.app.browser.BrowserSlotManager
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.ProfileProxyBinding
import com.phonebrowser.app.data.model.ProxyBindingMode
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
import com.phonebrowser.app.ui.components.ProfileActionSheet
import com.phonebrowser.app.ui.components.ProxyPrerequisiteAlertStrip
import com.phonebrowser.app.ui.components.ProxyPrerequisiteSheet
import com.phonebrowser.app.ui.components.SwissCard
import com.phonebrowser.app.ui.components.SwissHatchDivider
import com.phonebrowser.app.ui.components.VertexPrimaryButton
import com.phonebrowser.app.ui.components.VertexSecondaryButton
import com.phonebrowser.app.ui.components.countryCodeToFlagEmoji
import com.phonebrowser.app.ui.components.springClickable
import com.phonebrowser.app.ui.theme.Alabaster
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
    val proxyNodes by repository.proxyNodes.collectAsState()
    val prereqState by prerequisiteMonitor.state.collectAsState()
    val preProxyUrl by repository.preProxyUrl.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var selectedGroup by remember { mutableStateOf("全部") }
    var showBatchDialog by remember { mutableStateOf(false) }
    var showPrerequisiteSheet by remember { mutableStateOf(false) }
    var pendingLaunchProfile by remember { mutableStateOf<BrowserProfile?>(null) }
    val busyMap = remember { mutableStateMapOf<String, String>() }

    val groups = remember(profiles) {
        listOf("全部") + profiles.map { it.groupName.ifBlank { "默认分组" } }.distinct()
    }
    val collisionMap = remember(profiles) { repository.getIpCollisionMap() }

    val runningSlotState = slots.firstOrNull { it.profileId != null }
    val runningProfile = remember(profiles, runningSlotState?.profileId) {
        runningSlotState?.profileId?.let { pid -> profiles.find { it.id == pid } }
    }

    // Featured 3-card Vertex Stacked Deck (running profile first, then top profiles)
    val deckProfiles = remember(profiles, runningProfile?.id) {
        if (profiles.isEmpty()) emptyList()
        else {
            val ordered = buildList {
                runningProfile?.let { add(it) }
                profiles.forEach { if (it.id != runningProfile?.id) add(it) }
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
        scope.launch {
            busyMap[profile.id] = "启动中"
            val res = slotManager.launchProfile(context, profile)
            busyMap.remove(profile.id)
            res.onFailure { err ->
                Toast.makeText(context, err.message ?: "启动失败", Toast.LENGTH_LONG).show()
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
                if (!check.isSatisfied) {
                    busyMap.remove(profile.id)
                    pendingLaunchProfile = profile
                    showPrerequisiteSheet = true
                } else {
                    busyMap[profile.id] = "启动中"
                    val res = slotManager.launchProfile(context, profile)
                    busyMap.remove(profile.id)
                    res.onFailure { err ->
                        Toast.makeText(context, err.message ?: "启动失败", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    val rotateProfileAction: (BrowserProfile) -> Unit = { profile ->
        scope.launch {
            busyMap[profile.id] = "换IP"
            val resp = proxyManager.rotateActiveProfileIp(profile.id)
            busyMap.remove(profile.id)
            val msg = if (resp.ok) "已切换 ${resp.exitIp} (${resp.countryCode})"
            else "换IP失败: ${resp.lastError}"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val checkProfileAction: (BrowserProfile) -> Unit = { profile ->
        scope.launch {
            busyMap[profile.id] = "检测中"
            val ep = proxyManager.resolveEndpoint(profile, forceRotateDynamic = false)
            if (ep.isFailure) {
                Toast.makeText(context, "代理无效: ${ep.exceptionOrNull()?.message}", Toast.LENGTH_SHORT).show()
            } else {
                val info = ProxyChecker.checkEndpoint(ep.getOrThrow())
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
                    val statusText = remember(runningProfile, prereqState) {
                        if (runningProfile != null) {
                            val ex = runningProfile.proxyBinding.lastExitIp
                            val flag = countryCodeToFlagEmoji(resolveProfileCountryCode(runningProfile))
                            val region = ex?.countryCode?.takeIf { it.isNotBlank() } ?: "隔离中"
                            val lat = ex?.latencyMs?.takeIf { it > 0 }?.let { " ${it}ms" } ?: ""
                            if (flag != null) "1 运行中 · $flag $region$lat" else "1 运行中 · $region$lat"
                        } else {
                            prereqState.topBarPillText
                        }
                    }
                    val pillBg = when {
                        runningProfile != null -> Alabaster
                        prereqState.isChecking -> VertexSkySoft
                        prereqState.isSatisfied -> DiamondEmeraldSoft
                        else -> DiamondRoseSoft
                    }
                    val pillBorder = when {
                        runningProfile != null -> SwissLine
                        prereqState.isChecking -> Color(0x282563EB)
                        prereqState.isSatisfied -> Color(0x3310B981)
                        else -> DiamondRoseBorder
                    }
                    val pillDotColor = when {
                        runningProfile != null -> DiamondEmerald
                        prereqState.isChecking -> VertexSky
                        prereqState.isSatisfied -> DiamondEmerald
                        else -> DiamondRose
                    }
                    val pillTextColor = when {
                        runningProfile != null -> InkPrimary
                        prereqState.isChecking -> VertexSky
                        prereqState.isSatisfied -> DiamondEmeraldText
                        else -> DiamondRose
                    }
                    Surface(
                        color = pillBg,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, pillBorder),
                        modifier = Modifier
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
                                fontWeight = FontWeight.Medium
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
                                imageVector = Icons.Outlined.LibraryAdd,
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
                        runningProfileId = runningProfile?.id,
                        collisionMap = collisionMap,
                        busyMap = busyMap,
                        onChangeFront = { idx ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            deckFrontIndex = idx
                        },
                        onLaunch = launchProfileAction,
                        onRotateIp = rotateProfileAction,
                        onCheckIp = checkProfileAction,
                        onEdit = onEditProfile,
                        onClone = { p ->
                            repository.cloneProfile(p)
                            Toast.makeText(context, "已复制并刷新指纹种子", Toast.LENGTH_SHORT).show()
                        },
                        onClearCache = { p ->
                            repository.clearProfileStorageDir(p.id)
                            Toast.makeText(context, "已清空独立缓存", Toast.LENGTH_SHORT).show()
                        },
                        onDelete = { p ->
                            proxyManager.stopTunnel(p.id)
                            repository.deleteProfile(p.id)
                        }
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
                        imageVector = Icons.Outlined.Search,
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
                            imageVector = Icons.Outlined.Close,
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

                // Single-line compact IP Collision Alert Strip
                if (collisionMap.isNotEmpty()) {
                    val first = collisionMap.entries.first()
                    val collidingProfiles = profiles.filter { p -> p.name in first.value }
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
                                    text = "${first.value.size} 个环境共享出口 IP",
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
                                        val target = collidingProfiles.lastOrNull()
                                        if (target != null) rotateProfileAction(target)
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        // ==================== 4. FLAG + CUSTOM TITLE + DEVICE PROFILE LIST ====================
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
                val isRunning = runningSlotState?.profileId == profile.id
                val busyLabel = busyMap[profile.id]
                val isColliding = profile.proxyBinding.lastExitIp?.ip?.let { collisionMap.containsKey(it) } == true

                SwissProfileRowCard(
                    profile = profile,
                    isRunning = isRunning,
                    busyLabel = busyLabel,
                    isIpColliding = isColliding,
                    onCardClick = { onEditProfile(profile) },
                    onLaunch = { launchProfileAction(profile) },
                    onRotateIp = { rotateProfileAction(profile) },
                    onCheckIp = { checkProfileAction(profile) },
                    onClone = {
                        repository.cloneProfile(profile)
                        Toast.makeText(context, "已复制并刷新指纹种子", Toast.LENGTH_SHORT).show()
                    },
                    onClearCache = {
                        repository.clearProfileStorageDir(profile.id)
                        Toast.makeText(context, "已清空独立缓存", Toast.LENGTH_SHORT).show()
                    },
                    onDelete = {
                        proxyManager.stopTunnel(profile.id)
                        repository.deleteProfile(profile.id)
                    },
                    modifier = Modifier
                        .animateItem()
                        .padding(horizontal = 18.dp, vertical = 5.dp)
                )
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
                            startUrl = startUrl.ifBlank { "https://browserleaks.com/ip" }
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
    runningProfileId: String?,
    collisionMap: Map<String, List<String>>,
    busyMap: Map<String, String>,
    onChangeFront: (Int) -> Unit,
    onLaunch: (BrowserProfile) -> Unit,
    onRotateIp: (BrowserProfile) -> Unit,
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
                val isLive = profile.id == runningProfileId
                val isColliding = profile.proxyBinding.lastExitIp?.ip?.let { collisionMap.containsKey(it) } == true
                val busyLabel = busyMap[profile.id]
                val countryCode = resolveProfileCountryCode(profile)
                val flagEmoji = remember(countryCode) { countryCodeToFlagEmoji(countryCode) }
                val deviceDisplay = buildDeviceDisplay(profile)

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
                                            imageVector = Icons.Outlined.Public,
                                            contentDescription = null,
                                            tint = InkSecondary,
                                            modifier = Modifier.size((13f + 7f * frontness).dp)
                                        )
                                    }
                                }
                                if ((isLive || isColliding) && menuAlpha > 0.05f) {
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
                                            color = if (isLive) DiamondEmerald else DiamondRose,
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
                                        if (isLive) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "运行中",
                                                    color = DiamondEmeraldText,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .size(5.dp)
                                                        .clip(CircleShape)
                                                        .background(DiamondEmerald)
                                                )
                                            }
                                            Spacer(Modifier.width(8.dp))
                                        }
                                        Icon(
                                            imageVector = Icons.Outlined.MoreHoriz,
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
                                                onDismiss = { menuExpanded = false },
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

                        // Bottom Row (IP + Rotate + Launch CTA) fades in cleanly as card arrives at front
                        if (bottomAlpha > 0.02f) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer { alpha = bottomAlpha },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val exit = profile.proxyBinding.lastExitIp
                                val ipInfo = when {
                                    exit?.isSuccess == true ->
                                        "${exit.ip}" + if (exit.latencyMs > 0) " · ${exit.latencyMs}ms" else ""
                                    profile.proxyBinding.mode == ProxyBindingMode.DIRECT -> "直连模式"
                                    else -> profile.proxyBinding.mode.shortLabel()
                                }
                                Text(
                                    text = ipInfo,
                                    color = if (isColliding) DiamondRose else InkTertiary,
                                    fontFamily = AtelierMonoFamily,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 10.dp)
                                )

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (profile.proxyBinding.mode != ProxyBindingMode.DIRECT) {
                                        RotateIconChip(
                                            busy = busyLabel == "换IP",
                                            onClick = { if (interactiveEnabled) onRotateIp(profile) }
                                        )
                                    }
                                    VertexPrimaryButton(
                                        text = busyLabel ?: if (isLive) "切回" else "启动",
                                        enabled = interactiveEnabled,
                                        loading = busyLabel != null && busyLabel != "换IP",
                                        onClick = { onLaunch(profile) },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                                    )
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
 * Clean 3-element Swiss Profile Row Card:
 * Left: National Flag Badge | Middle: Custom Name + Simulated Device | Right: Rotate + Launch CTA.
 */
@Composable
private fun SwissProfileRowCard(
    profile: BrowserProfile,
    isRunning: Boolean,
    busyLabel: String?,
    isIpColliding: Boolean,
    onCardClick: () -> Unit,
    onLaunch: () -> Unit,
    onRotateIp: () -> Unit,
    onCheckIp: () -> Unit,
    onClone: () -> Unit,
    onClearCache: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val countryCode = resolveProfileCountryCode(profile)

    SwissCard(
        shape = RoundedCornerShape(15.dp),
        borderColor = when {
            isRunning -> Color(0x5510B981)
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
                .padding(horizontal = 13.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CountryFlagBadge(
                countryCode = countryCode,
                statusColor = when {
                    isRunning -> DiamondEmerald
                    isIpColliding -> DiamondRose
                    else -> null
                },
                size = 42.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = profile.name,
                    color = InkPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildDeviceDisplay(profile),
                    color = InkTertiary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (profile.proxyBinding.mode != ProxyBindingMode.DIRECT) {
                    RotateIconChip(
                        busy = busyLabel == "换IP",
                        onClick = onRotateIp
                    )
                }

                if (isRunning) {
                    VertexPrimaryButton(
                        text = busyLabel ?: "切回",
                        loading = busyLabel != null && busyLabel != "换IP",
                        onClick = onLaunch,
                        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp)
                    )
                } else {
                    VertexSecondaryButton(
                        text = busyLabel ?: "启动",
                        enabled = busyLabel == null,
                        onClick = onLaunch,
                        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp)
                    )
                }

                Icon(
                    imageVector = Icons.Outlined.MoreHoriz,
                    contentDescription = "更多",
                    tint = InkTertiary,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .clickable { menuExpanded = true }
                        .padding(2.dp)
                )
                if (menuExpanded) {
                    ProfileActionSheet(
                        profile = profile,
                        countryCode = countryCode,
                        onDismiss = { menuExpanded = false },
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

@Composable
private fun RotateIconChip(
    busy: Boolean,
    onClick: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val rotation = remember { Animatable(0f) }

    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(Alabaster)
            .border(1.dp, SwissLine, RoundedCornerShape(9.dp))
            .springClickable(enabled = !busy, haptic = true) {
                scope.launch {
                    rotation.snapTo(0f)
                    rotation.animateTo(360f, tween(580, easing = FastOutSlowInEasing))
                }
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        if (busy) {
            CircularProgressIndicator(
                color = VertexSky,
                strokeWidth = 1.8.dp,
                modifier = Modifier.size(14.dp)
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.Sync,
                contentDescription = "换IP",
                tint = InkSecondary,
                modifier = Modifier
                    .size(15.dp)
                    .graphicsLayer { rotationZ = rotation.value }
            )
        }
    }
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

private fun ProxyBindingMode.shortLabel(): String = when (this) {
    ProxyBindingMode.DIRECT -> "直连"
    ProxyBindingMode.MANUAL -> "手动代理"
    ProxyBindingMode.POOL_NODE -> "已有代理"
    else -> "代理"
}
