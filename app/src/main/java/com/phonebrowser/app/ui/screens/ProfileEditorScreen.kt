package com.phonebrowser.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonebrowser.app.browser.BrowserSlotManager
import com.phonebrowser.app.browser.GeckoConfigBuilder
import com.phonebrowser.app.data.model.AutoOrCustomMode
import com.phonebrowser.app.data.model.AutoOrCustomTextMode
import com.phonebrowser.app.data.model.BluetoothMode
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.DeviceTemplates
import com.phonebrowser.app.data.model.DisplayLanguageMode
import com.phonebrowser.app.data.model.FingerprintConfig
import com.phonebrowser.app.data.model.GeoSpoofMode
import com.phonebrowser.app.data.model.ImageBlockMode
import com.phonebrowser.app.data.model.IpCheckChannel
import com.phonebrowser.app.data.model.LocaleCatalog
import com.phonebrowser.app.data.model.OsType
import com.phonebrowser.app.data.model.ProxyBindingMode
import com.phonebrowser.app.data.model.ProxyIpType
import com.phonebrowser.app.data.model.ProxyNode
import com.phonebrowser.app.data.model.ProxyProtocol
import com.phonebrowser.app.data.model.RoxyUtils
import com.phonebrowser.app.data.model.SearchEngine
import com.phonebrowser.app.data.model.SpoofMode
import com.phonebrowser.app.data.model.WebGlMetaMode
import com.phonebrowser.app.data.model.WebGpuMode
import com.phonebrowser.app.data.model.WebRtcMode
import com.phonebrowser.app.data.storage.ProfileRepository
import com.phonebrowser.app.proxy.ProxyChecker
import com.phonebrowser.app.proxy.ProxyManager
import com.phonebrowser.app.proxy.ProxyParser
import com.phonebrowser.app.proxy.ProxyPrerequisiteMonitor
import com.phonebrowser.app.ui.components.BookmarkManagerSheet
import com.phonebrowser.app.ui.components.BrowserLanguagePickerSheet
import com.phonebrowser.app.ui.components.CompactTextField
import com.phonebrowser.app.ui.components.CountryFlagBadge
import com.phonebrowser.app.ui.components.DiamondDot
import com.phonebrowser.app.ui.components.DisplayLanguagePickerSheet
import com.phonebrowser.app.ui.components.GroupPickerSheet
import com.phonebrowser.app.ui.components.InlineMiniSegmented
import com.phonebrowser.app.ui.components.InsetDivider
import com.phonebrowser.app.ui.components.InsetDropdownRow
import com.phonebrowser.app.ui.components.InsetSegmentedRow
import com.phonebrowser.app.ui.components.InsetSwitchRow
import com.phonebrowser.app.ui.components.InsetTextInputRow
import com.phonebrowser.app.ui.components.ProxyPrerequisiteAlertStrip
import com.phonebrowser.app.ui.components.ProxyPrerequisiteSheet
import com.phonebrowser.app.ui.components.SearchEngineBrandIcon
import com.phonebrowser.app.ui.components.SearchEnginePickerSheet
import com.phonebrowser.app.ui.components.SwissCard
import com.phonebrowser.app.ui.components.SwissGroupHeader
import com.phonebrowser.app.ui.components.SwissHatchDivider
import com.phonebrowser.app.ui.components.TimezonePickerSheet
import com.phonebrowser.app.ui.components.VertexPrimaryButton
import com.phonebrowser.app.ui.components.VertexSecondaryButton
import com.phonebrowser.app.ui.components.VertexSegmentedControl
import com.phonebrowser.app.ui.components.VertexSoftSkyButton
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
import kotlinx.coroutines.launch
import kotlin.random.Random

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileEditorScreen(
    initialProfile: BrowserProfile?,
    repository: ProfileRepository,
    proxyManager: ProxyManager,
    slotManager: BrowserSlotManager? = null,
    prerequisiteMonitor: ProxyPrerequisiteMonitor,
    onOpenPreProxySettings: () -> Unit,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val allProfiles by repository.profiles.collectAsState()
    val proxyNodes by repository.proxyNodes.collectAsState()
    val globalBookmarks by repository.globalBookmarks.collectAsState()
    val prereqState by prerequisiteMonitor.state.collectAsState()

    val isCreateMode = initialProfile == null
    val hostPhysicalWidthPx = remember(context, slotManager) {
        slotManager?.resolveHostPhysicalWidthPx()
            ?: run {
                val dm = context.resources.displayMetrics
                minOf(dm.widthPixels, dm.heightPixels).takeIf { it > 0 }
                    ?: GeckoConfigBuilder.DEFAULT_PHYSICAL_WIDTH_PX
            }
    }

    var draft by remember(initialProfile?.id) {
        mutableStateOf(
            initialProfile ?: BrowserProfile(
                name = "新窗口-${(100..999).random()}",
                fingerprint = repository.allocateAntiCollisionFingerprint(
                    targetGroupName = "默认分组",
                    baseFingerprint = FingerprintConfig(),
                    physicalWidthPx = hostPhysicalWidthPx
                )
            )
        )
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var summaryExpanded by remember { mutableStateOf(false) }
    var uaExpanded by remember { mutableStateOf(false) }
    var identityExpanded by remember { mutableStateOf(false) }
    var passwordVisible by remember { mutableStateOf(false) }
    var showAddTagDialog by remember { mutableStateOf(false) }
    var showGroupSheet by remember { mutableStateOf(false) }
    var showSearchEngineSheet by remember { mutableStateOf(false) }
    var showTimezoneSheet by remember { mutableStateOf(false) }
    var showBrowserLangSheet by remember { mutableStateOf(false) }
    var showDisplayLangSheet by remember { mutableStateOf(false) }
    var showDeviceSheet by remember { mutableStateOf(false) }
    var showProxyLibrarySheet by remember { mutableStateOf(false) }
    var showProxyNodePickerSheet by remember { mutableStateOf(false) }
    var showPrerequisiteSheet by remember { mutableStateOf(false) }
    var showBookmarkSheet by remember { mutableStateOf(false) }

    var testingProxy by remember { mutableStateOf(false) }
    var proxyTestOk by remember { mutableStateOf<Boolean?>(null) }
    var proxyTestLeft by remember { mutableStateOf<String?>(null) }
    var proxyTestRight by remember { mutableStateOf<String?>(null) }

    val diceRotation = remember { Animatable(0f) }
    val tabs = remember { listOf("基础", "代理", "账号", "指纹", "偏好") }
    val groupsWithCounts = remember(allProfiles, draft.groupName) {
        val currentDraftGroup = draft.groupName.trim().takeIf { it.isNotBlank() }
        val names = (listOf("默认分组", "社媒矩阵", "跨境电商") +
            allProfiles.map { it.groupName.ifBlank { "默认分组" } } +
            listOfNotNull(currentDraftGroup)).distinct()
        names.map { name ->
            name to allProfiles.count { it.groupName.ifBlank { "默认分组" } == name }
        }
    }

    val randomizeAllAction = {
        scope.launch {
            diceRotation.snapTo(0f)
            diceRotation.animateTo(360f, tween(520, easing = FastOutSlowInEasing))
        }
        val allocated = repository.allocateAntiCollisionFingerprint(
            targetGroupName = draft.groupName.ifBlank { "默认分组" },
            baseFingerprint = draft.fingerprint,
            physicalWidthPx = hostPhysicalWidthPx
        )
        draft = draft.copy(
            fingerprint = allocated.copy(
                deviceName = RoxyUtils.generateDeviceName(allocated.deviceModel, allocated.seed),
                macAddress = RoxyUtils.generateMacAddress(allocated.seed)
            )
        )
        Toast.makeText(context, "已随机 ${allocated.deviceBrand} ${allocated.deviceModel}", Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PaperWhite)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // ==================== TOP BAR ====================
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onBack)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = AppIcons.ArrowBackIos,
                    contentDescription = "返回",
                    tint = InkPrimary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "返回",
                    color = InkPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Text(
                text = if (isCreateMode) "创建窗口" else "编辑窗口",
                fontFamily = AtelierSerifFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 17.5.sp,
                color = InkPrimary
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Alabaster)
                        .border(1.dp, SwissLine, CircleShape)
                        .springClickable(haptic = true) { randomizeAllAction() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.Casino,
                        contentDescription = "随机指纹",
                        tint = InkPrimary,
                        modifier = Modifier
                            .size(17.dp)
                            .graphicsLayer { rotationZ = diceRotation.value }
                    )
                }

                VertexPrimaryButton(
                    text = if (isCreateMode) "创建" else "保存",
                    onClick = {
                        if (draft.name.isBlank()) {
                            Toast.makeText(context, "请填写窗口名称", Toast.LENGTH_SHORT).show()
                            return@VertexPrimaryButton
                        }
                        repository.saveProfile(draft)
                        Toast.makeText(
                            context,
                            if (isCreateMode) "已创建独立窗口" else "已保存窗口配置",
                            Toast.LENGTH_SHORT
                        ).show()
                        onSaved()
                    },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        // ==================== SCROLLABLE CONTENT ====================
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Collapsible RoxyBrowser Summary Card with Vertex `+` Architectural Crosshairs
            RoxySummaryCard(
                draft = draft,
                proxyNodes = proxyNodes,
                expanded = summaryExpanded,
                onToggle = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    summaryExpanded = !summaryExpanded
                },
                onRandomize = randomizeAllAction
            )

            // 2. 5-Section Sliding Segmented Control
            VertexSegmentedControl(
                options = tabs,
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it }
            )

            // 3. Tab Body
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                label = "editorTabContent"
            ) { tab ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (tab) {
                        // ==================== TAB 0: BASIC + OS & DEVICE ====================
                        0 -> {
                            Column {
                                SwissGroupHeader("基础信息")
                                SwissCard {
                                    InsetTextInputRow(
                                        label = "窗口名称",
                                        value = draft.name,
                                        onValueChange = { draft = draft.copy(name = it) },
                                        placeholder = "例如 美区-TikTok-01"
                                    )
                                    InsetDivider()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { showGroupSheet = true }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "所属分组",
                                            color = InkSecondary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = draft.groupName.ifBlank { "默认分组" },
                                                color = InkPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Icon(
                                                imageVector = AppIcons.ChevronRight,
                                                contentDescription = "选择分组",
                                                tint = InkTertiary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    InsetDivider()
                                    // Tags row
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "标签",
                                            color = InkSecondary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.width(56.dp)
                                        )
                                        FlowRow(
                                            modifier = Modifier.weight(1f),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            draft.tags.forEach { tag ->
                                                Row(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(Alabaster)
                                                        .border(1.dp, SwissLine, RoundedCornerShape(8.dp))
                                                        .clickable {
                                                            draft = draft.copy(tags = draft.tags.filterNot { it == tag })
                                                        }
                                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(tag, color = InkPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                                                    Icon(AppIcons.Close, contentDescription = "移除", tint = InkTertiary, modifier = Modifier.size(11.dp))
                                                }
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(PaperWhite)
                                                    .border(1.dp, SwissLine, RoundedCornerShape(8.dp))
                                                    .clickable { showAddTagDialog = true }
                                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                                            ) {
                                                Text("+ 添加", color = InkSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                                            }
                                        }
                                    }
                                    InsetDivider()
                                    InsetTextInputRow(
                                        label = "备注",
                                        value = draft.notes,
                                        onValueChange = { draft = draft.copy(notes = it) },
                                        placeholder = "选填"
                                    )
                                }
                            }

                            // Device & Kernel Section (absorbs former Templates tab)
                            val fp = draft.fingerprint
                            val isNativeGreen = DeviceTemplates.isFirefoxNativeConsistent(fp)
                            val versionChips = if (fp.osType == OsType.ANDROID) {
                                listOf("15", "14", "13")
                            } else {
                                listOf("18.1", "17.6")
                            }

                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 4.dp, bottom = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("设备与内核", color = InkTertiary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    Text(
                                        "内置 ${DeviceTemplates.allDevices.size} 款真机库",
                                        color = VertexSky,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                SwissCard {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("浏览器内核", color = InkSecondary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                "Firefox ${DeviceTemplates.FIREFOX_ENGINE_VERSION.substringBefore('.')}",
                                                color = InkPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Surface(
                                                color = if (isNativeGreen) DiamondEmeraldSoft else DiamondAmberSoft,
                                                shape = CircleShape
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    DiamondDot(
                                                        color = if (isNativeGreen) DiamondEmerald else DiamondAmber,
                                                        size = 5.dp
                                                    )
                                                    Text(
                                                        text = if (isNativeGreen) "原生全绿" else "跨内核",
                                                        color = if (isNativeGreen) DiamondEmeraldText else DiamondAmberText,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (!isNativeGreen) {
                                        InsetDivider()
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(DiamondAmberSoft)
                                                .clickable {
                                                    draft = draft.copy(fingerprint = DeviceTemplates.upgradeAndroidToFirefoxNative(fp))
                                                    Toast.makeText(context, "已切回原生全绿", Toast.LENGTH_SHORT).show()
                                                }
                                                .padding(horizontal = 14.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("非同源 UA，建议切回", color = DiamondAmberText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                            Text("一键恢复 ›", color = DiamondAmberText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }

                                    InsetDivider()
                                    InsetSegmentedRow(
                                        label = "操作系统",
                                        subtitle = if (fp.zeroJsHookMode) "强风控禁跨内核" else null,
                                        options = listOf(
                                            OsType.ANDROID to "Android",
                                            OsType.IOS to "iOS 模拟"
                                        ),
                                        selected = fp.osType,
                                        disabledValues = if (fp.zeroJsHookMode) setOf(OsType.IOS) else emptySet(),
                                        onSelect = { newOs ->
                                            if (fp.zeroJsHookMode && newOs == OsType.IOS) return@InsetSegmentedRow
                                            val fallbackTpl = if (newOs == OsType.ANDROID) {
                                                DeviceTemplates.allDevices.first { it.osType == OsType.ANDROID }
                                            } else {
                                                DeviceTemplates.allDevices.first { it.osType == OsType.IOS }
                                            }
                                            draft = draft.copy(
                                                fingerprint = DeviceTemplates.applyTemplate(fp, fallbackTpl, regenerateSeed = false)
                                            )
                                        }
                                    )
                                    InsetDivider()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("系统版本", color = InkPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                        InlineMiniSegmented(
                                            options = versionChips.map { it to it },
                                            selected = fp.osVersion,
                                            onSelect = { newVer ->
                                                val newUa = if (fp.osType == OsType.ANDROID) {
                                                    DeviceTemplates.buildFirefoxAndroidUa(newVer)
                                                } else {
                                                    fp.userAgent
                                                }
                                                draft = draft.copy(
                                                    fingerprint = fp.copy(
                                                        osVersion = newVer,
                                                        chUaPlatformVersion = if (newVer.contains('.')) "$newVer.0" else "$newVer.0.0",
                                                        userAgent = newUa
                                                    )
                                                )
                                            }
                                        )
                                    }
                                    InsetDivider()
                                    // Hero Device Picker Row -> opens DeviceModelPickerSheet
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { showDeviceSheet = true }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Alabaster)
                                                .border(1.dp, SwissLine, RoundedCornerShape(10.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(AppIcons.Smartphone, contentDescription = null, tint = InkPrimary, modifier = Modifier.size(18.dp))
                                        }
                                        Spacer(Modifier.width(11.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = "${fp.deviceBrand} ${fp.deviceModel}",
                                                    color = InkPrimary,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                Surface(
                                                    color = if (isNativeGreen) DiamondEmeraldSoft else DiamondAmberSoft,
                                                    shape = CircleShape
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                    ) {
                                                        DiamondDot(color = if (isNativeGreen) DiamondEmerald else DiamondAmber, size = 4.5.dp)
                                                        Text(
                                                            text = if (isNativeGreen) "全绿" else "跨内核",
                                                            color = if (isNativeGreen) DiamondEmeraldText else DiamondAmberText,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                }
                                            }
                                            Spacer(Modifier.height(2.dp))
                                            val screenSummary = if (fp.followDeviceScreen) "真机视口" else "${fp.screenWidth}×${fp.screenHeight}"
                                            val gpuSummaryRow = when (fp.webglMetadataMode) {
                                                WebGlMetaMode.REAL -> "真机GPU"
                                                WebGlMetaMode.DISABLED -> "WebGL关"
                                                WebGlMetaMode.CUSTOM -> fp.webglRenderer
                                            }
                                            Text(
                                                text = "$screenSummary · ${fp.hardwareConcurrency}核 · $gpuSummaryRow",
                                                color = InkTertiary,
                                                fontFamily = AtelierMonoFamily,
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text("更换", color = VertexSky, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                        Icon(AppIcons.ChevronRight, contentDescription = null, tint = VertexSky, modifier = Modifier.size(16.dp))
                                    }
                                    InsetDivider()
                                    // User-Agent compact row
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { uaExpanded = !uaExpanded }
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("User-Agent", color = InkSecondary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f).padding(start = 12.dp),
                                        ) {
                                            Text(
                                                text = fp.userAgent,
                                                color = InkTertiary,
                                                fontFamily = AtelierMonoFamily,
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.End,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Icon(
                                                imageVector = AppIcons.Refresh,
                                                contentDescription = "刷新UA",
                                                tint = InkSecondary,
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clickable {
                                                        val dev = DeviceTemplates.randomAndroidDevice()
                                                        draft = draft.copy(
                                                            fingerprint = fp.copy(
                                                                userAgent = dev.userAgent,
                                                                osType = dev.osType,
                                                                osVersion = dev.osVersion
                                                            )
                                                        )
                                                    }
                                            )
                                            Text(if (uaExpanded) "收起" else "展开", color = InkSecondary, fontSize = 12.sp)
                                        }
                                    }
                                    AnimatedVisibility(visible = uaExpanded) {
                                        Column(modifier = Modifier.padding(horizontal = 14.dp).padding(bottom = 12.dp)) {
                                            CompactTextField(
                                                value = fp.userAgent,
                                                onValueChange = { draft = draft.copy(fingerprint = fp.copy(userAgent = it)) },
                                                label = "自定义 User-Agent",
                                                singleLine = false,
                                                minLines = 2
                                            )
                                        }
                                    }
                                }
                            }

                            // Launch Configuration
                            Column {
                                SwissGroupHeader("启动配置")
                                SwissCard {
                                    InsetTextInputRow(
                                        label = "默认网址",
                                        value = draft.startUrl,
                                        onValueChange = { draft = draft.copy(startUrl = it) },
                                        placeholder = "https://browserleaks.com/ip",
                                        monospace = true,
                                        trailing = {
                                            Text(
                                                text = "+ 添加",
                                                color = VertexSky,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable {
                                                        draft = draft.copy(extraOpenUrls = draft.extraOpenUrls + "https://")
                                                    }
                                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        }
                                    )
                                    draft.extraOpenUrls.forEachIndexed { idx, extraUrl ->
                                        InsetDivider()
                                        InsetTextInputRow(
                                            label = "附加页 ${idx + 1}",
                                            value = extraUrl,
                                            onValueChange = { newVal ->
                                                val list = draft.extraOpenUrls.toMutableList()
                                                list[idx] = newVal
                                                draft = draft.copy(extraOpenUrls = list)
                                            },
                                            placeholder = "https://...",
                                            monospace = true,
                                            trailing = {
                                                Icon(
                                                    imageVector = AppIcons.DeleteOutline,
                                                    contentDescription = "删除",
                                                    tint = InkTertiary,
                                                    modifier = Modifier
                                                        .size(17.dp)
                                                        .clickable {
                                                            val list = draft.extraOpenUrls.toMutableList()
                                                            list.removeAt(idx)
                                                            draft = draft.copy(extraOpenUrls = list)
                                                        }
                                                )
                                            }
                                        )
                                    }
                                    InsetDivider()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { showSearchEngineSheet = true }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "搜索引擎",
                                            color = InkSecondary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            SearchEngineBrandIcon(engine = draft.searchEngine, size = 20.dp)
                                            Text(
                                                text = draft.searchEngine.label,
                                                color = InkPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Icon(
                                                imageVector = AppIcons.ChevronRight,
                                                contentDescription = null,
                                                tint = InkTertiary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // ==================== TAB 1: PROXY (DIRECT / PASTE CREDENTIALS / SAVED NODE) ====================
                        1 -> {
                            val b = draft.proxyBinding
                            val proxyModeIndex = when (b.mode) {
                                ProxyBindingMode.DIRECT -> 0
                                ProxyBindingMode.POOL_NODE -> 2
                                else -> 1
                            }

                            VertexSegmentedControl(
                                options = listOf("直连", "自定义", "已有代理"),
                                selectedIndex = proxyModeIndex,
                                onSelect = { idx ->
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val newMode = when (idx) {
                                        0 -> ProxyBindingMode.DIRECT
                                        2 -> ProxyBindingMode.POOL_NODE
                                        else -> ProxyBindingMode.MANUAL
                                    }
                                    if (newMode != b.mode) {
                                        proxyTestOk = null
                                        proxyTestLeft = null
                                        proxyTestRight = null
                                        draft = draft.copy(
                                            proxyBinding = b.copy(
                                                mode = newMode,
                                                poolSessionOverrideUser = "",
                                                poolSessionOverridePass = "",
                                                poolSessionOverrideNodeId = "",
                                                pinnedEndpoint = null,
                                                pinnedEndpointPoolId = "",
                                                lastExitIp = null
                                            )
                                        )
                                    }
                                }
                            )

                            SwissCard {
                                when (b.mode) {
                                    ProxyBindingMode.DIRECT -> {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 16.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            DiamondDot(color = InkTertiary, size = 6.dp)
                                            Text(
                                                text = "直连本机，仅指纹隔离",
                                                color = InkSecondary,
                                                fontSize = 13.sp
                                            )
                                        }
                                    }

                                    ProxyBindingMode.POOL_NODE -> {
                                        val selectedNode = proxyNodes.find { it.id == b.poolNodeId }
                                        val selectedVisual = selectedNode?.let { resolveProxyNodeVisual(it) }
                                        if (selectedNode != null && selectedVisual != null) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(11.dp)
                                            ) {
                                                CountryFlagBadge(
                                                    countryCode = selectedVisual.countryCode,
                                                    statusColor = selectedVisual.statusDotColor,
                                                    size = 40.dp
                                                )
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Text(
                                                            text = selectedVisual.headline,
                                                            color = if (selectedVisual.isError) DiamondRose else InkPrimary,
                                                            fontSize = 14.5.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        VertexSoftSkyButton(
                                                            text = "管理/导入",
                                                            onClick = { showProxyLibrarySheet = true },
                                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                                                        )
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
                                                                text = selectedNode.protocol.label,
                                                                color = InkSecondary,
                                                                fontFamily = AtelierMonoFamily,
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                                            )
                                                        }
                                                        if (selectedVisual.canRotate) {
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
                                                        val summaryIpLatency = if (selectedVisual.isOnline) {
                                                            "${selectedVisual.ipOrHint} · ${selectedVisual.latencyBadge}"
                                                        } else {
                                                            selectedVisual.ipOrHint
                                                        }
                                                        Text(
                                                            text = summaryIpLatency,
                                                            color = when {
                                                                selectedVisual.isError -> DiamondRose
                                                                selectedVisual.isOnline && selectedVisual.latencyMs < 800L -> DiamondEmeraldText
                                                                selectedVisual.isOnline -> DiamondAmberText
                                                                else -> InkTertiary
                                                            },
                                                            fontFamily = if (selectedVisual.isOnline) AtelierMonoFamily else null,
                                                            fontSize = 11.5.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    Text(
                                                        text = selectedVisual.gateway,
                                                        color = InkTertiary,
                                                        fontFamily = AtelierMonoFamily,
                                                        fontSize = 11.5.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        } else {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                    Text("代理节点", color = InkSecondary, fontSize = 12.sp)
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        text = if (proxyNodes.isEmpty()) "暂无节点，点右侧导入" else "请选择已有节点",
                                                        color = if (proxyNodes.isEmpty()) DiamondRose else InkPrimary,
                                                        fontSize = 13.5.sp,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                }
                                                VertexSoftSkyButton(
                                                    text = "管理/导入",
                                                    onClick = { showProxyLibrarySheet = true },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                        if (proxyNodes.isNotEmpty()) {
                                            InsetDivider()
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { showProxyNodePickerSheet = true }
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "切换节点",
                                                    color = InkSecondary,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                                    modifier = Modifier.padding(start = 12.dp)
                                                ) {
                                                    if (selectedVisual != null) {
                                                        CountryFlagBadge(
                                                            countryCode = selectedVisual.countryCode,
                                                            size = 20.dp
                                                        )
                                                    }
                                                    Text(
                                                        text = selectedVisual?.headline ?: "选择已有节点",
                                                        color = InkPrimary,
                                                        fontSize = 13.5.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    Icon(
                                                        imageVector = AppIcons.ChevronRight,
                                                        contentDescription = null,
                                                        tint = InkTertiary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    else -> {
                                        var quickPaste by remember { mutableStateOf("") }
                                        InsetTextInputRow(
                                            label = "快捷粘贴",
                                            value = quickPaste,
                                            onValueChange = { quickPaste = it },
                                            placeholder = "host:port:user:pass",
                                            monospace = true,
                                            trailing = {
                                                VertexSecondaryButton(
                                                    text = "解析",
                                                    onClick = {
                                                        val parsed = ProxyParser.parseLine(quickPaste, b.protocol)
                                                        if (parsed != null) {
                                                            draft = draft.copy(
                                                                proxyBinding = b.copy(
                                                                    mode = ProxyBindingMode.MANUAL,
                                                                    protocol = parsed.protocol,
                                                                    host = parsed.host,
                                                                    port = parsed.port,
                                                                    username = parsed.username,
                                                                    password = parsed.password,
                                                                    refreshUrl = parsed.refreshUrl.ifBlank { b.refreshUrl }
                                                                )
                                                            )
                                                            quickPaste = ""
                                                            Toast.makeText(context, "已解析 ${parsed.host}:${parsed.port}", Toast.LENGTH_SHORT).show()
                                                        } else {
                                                            Toast.makeText(context, "未能识别格式", Toast.LENGTH_SHORT).show()
                                                        }
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                                                )
                                            }
                                        )
                                        InsetDivider()
                                        InsetSegmentedRow(
                                            label = "代理协议",
                                            options = ProxyProtocol.entries.map { it to it.label },
                                            selected = b.protocol,
                                            onSelect = { draft = draft.copy(proxyBinding = b.copy(mode = ProxyBindingMode.MANUAL, protocol = it)) }
                                        )
                                        InsetDivider()
                                        InsetSegmentedRow(
                                            label = "IP 类型",
                                            options = ProxyIpType.entries.map { it to it.label },
                                            selected = b.ipType,
                                            onSelect = { draft = draft.copy(proxyBinding = b.copy(mode = ProxyBindingMode.MANUAL, ipType = it)) }
                                        )
                                        InsetDivider()
                                        InsetTextInputRow(
                                            label = "主机地址",
                                            value = b.host,
                                            onValueChange = { draft = draft.copy(proxyBinding = b.copy(mode = ProxyBindingMode.MANUAL, host = it)) },
                                            placeholder = "1.2.3.4 或域名",
                                            monospace = true
                                        )
                                        InsetDivider()
                                        InsetTextInputRow(
                                            label = "端口",
                                            value = if (b.port > 0) b.port.toString() else "",
                                            onValueChange = { draft = draft.copy(proxyBinding = b.copy(mode = ProxyBindingMode.MANUAL, port = it.filter(Char::isDigit).toIntOrNull() ?: 0)) },
                                            placeholder = "1080",
                                            monospace = true
                                        )
                                        InsetDivider()
                                        InsetTextInputRow(
                                            label = "用户名",
                                            value = b.username,
                                            onValueChange = { draft = draft.copy(proxyBinding = b.copy(mode = ProxyBindingMode.MANUAL, username = it)) },
                                            placeholder = "选填",
                                            monospace = true
                                        )
                                        InsetDivider()
                                        InsetTextInputRow(
                                            label = "密码",
                                            value = b.password,
                                            onValueChange = { draft = draft.copy(proxyBinding = b.copy(mode = ProxyBindingMode.MANUAL, password = it)) },
                                            placeholder = "选填",
                                            monospace = true
                                        )
                                        InsetDivider()
                                        InsetTextInputRow(
                                            label = "刷新链接",
                                            value = b.refreshUrl,
                                            onValueChange = { draft = draft.copy(proxyBinding = b.copy(mode = ProxyBindingMode.MANUAL, refreshUrl = it)) },
                                            placeholder = "4G/5G Webhook 选填",
                                            monospace = true
                                        )
                                    }
                                }

                                InsetDivider()
                                InsetDropdownRow(
                                    label = "查询渠道",
                                    selectedText = b.checkChannel.label,
                                    options = IpCheckChannel.entries.map { it to it.label },
                                    onSelect = { draft = draft.copy(proxyBinding = b.copy(checkChannel = it)) }
                                )

                                // Check Proxy Button & Result Bar
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (b.mode != ProxyBindingMode.DIRECT && !prereqState.isSatisfied && !prereqState.isChecking) {
                                        ProxyPrerequisiteAlertStrip(
                                            state = prereqState,
                                            onActionClick = { showPrerequisiteSheet = true }
                                        )
                                    }

                                    VertexSoftSkyButton(
                                        text = if (testingProxy) "检测中..." else "检查代理",
                                        loading = testingProxy,
                                        icon = AppIcons.NetworkCheck,
                                        onClick = {
                                            scope.launch {
                                                testingProxy = true
                                                proxyTestOk = null
                                                proxyTestLeft = null
                                                proxyTestRight = null
                                                val ep = proxyManager.resolveEndpoint(draft, forceRotateDynamic = false)
                                                if (ep.isFailure) {
                                                    proxyTestOk = false
                                                    proxyTestLeft = ep.exceptionOrNull()?.message ?: "代理无效"
                                                } else {
                                                    val info = ProxyChecker.checkEndpoint(ep.getOrThrow(), b.checkChannel)
                                                    if (info.isSuccess) {
                                                        draft = draft.copy(proxyBinding = draft.proxyBinding.copy(lastExitIp = info))
                                                        proxyTestOk = true
                                                        val loc = listOf(info.countryCode, info.city).filter { it.isNotBlank() }.joinToString(" · ")
                                                        proxyTestLeft = "${info.ip}" + if (loc.isNotBlank()) " · $loc" else ""
                                                        proxyTestRight = "${info.latencyMs}ms"
                                                    } else {
                                                        proxyTestOk = false
                                                        val prereqNow = prerequisiteMonitor.checkNow(showCheckingIndicator = false)
                                                        val errBase = info.error ?: "连接失败"
                                                        proxyTestLeft = if (b.mode != ProxyBindingMode.DIRECT && !prereqNow.isSatisfied) {
                                                            "$errBase（${prereqNow.shortSubtitle}）"
                                                        } else {
                                                            errBase
                                                        }
                                                    }
                                                }
                                                testingProxy = false
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    val existingExit = draft.proxyBinding.lastExitIp
                                    val showResultOk = proxyTestOk ?: (existingExit?.isSuccess == true)
                                    val displayLeft = proxyTestLeft ?: existingExit?.takeIf { it.isSuccess }?.let { ex ->
                                        val loc = listOf(ex.countryCode, ex.city).filter { it.isNotBlank() }.joinToString(" · ")
                                        "${ex.ip}" + if (loc.isNotBlank()) " · $loc" else ""
                                    }
                                    val displayRight = proxyTestRight ?: existingExit?.takeIf { it.isSuccess && it.latencyMs > 0 }?.let { "${it.latencyMs}ms" }

                                    if (!displayLeft.isNullOrBlank()) {
                                        Surface(
                                            color = if (showResultOk) DiamondEmeraldSoft else DiamondRoseSoft,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(
                                                1.dp,
                                                if (showResultOk) Color(0x3310B981) else DiamondRoseBorder
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 11.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    DiamondDot(
                                                        color = if (showResultOk) DiamondEmerald else DiamondRose,
                                                        size = 6.dp
                                                    )
                                                    Text(
                                                        text = displayLeft,
                                                        color = if (showResultOk) DiamondEmeraldText else DiamondRose,
                                                        fontFamily = AtelierMonoFamily,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (!displayRight.isNullOrBlank()) {
                                                    Text(
                                                        text = displayRight,
                                                        color = DiamondEmeraldText,
                                                        fontFamily = AtelierMonoFamily,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            SwissHatchDivider()

                            Column {
                                SwissGroupHeader("防泄漏保护")
                                SwissCard {
                                    InsetSwitchRow(
                                        title = "断网熔断",
                                        subtitle = "代理失效不走直连",
                                        checked = b.killSwitch,
                                        onCheckedChange = { draft = draft.copy(proxyBinding = b.copy(killSwitch = it)) }
                                    )
                                    InsetDivider()
                                    InsetSwitchRow(
                                        title = "远端 DNS",
                                        checked = b.remoteDns,
                                        onCheckedChange = { draft = draft.copy(proxyBinding = b.copy(remoteDns = it)) }
                                    )
                                    InsetDivider()
                                    InsetSwitchRow(
                                        title = "禁用 QUIC",
                                        checked = b.disableQuic,
                                        onCheckedChange = { draft = draft.copy(proxyBinding = b.copy(disableQuic = it)) }
                                    )
                                }
                            }
                        }

                        // ==================== TAB 2: ACCOUNT & COOKIE ====================
                        2 -> {
                            val platforms = listOf(
                                "TikTok" to "https://www.tiktok.com/login",
                                "Amazon" to "https://www.amazon.com/ap/signin",
                                "Facebook" to "https://www.facebook.com",
                                "Instagram" to "https://www.instagram.com/accounts/login/",
                                "X" to "https://x.com/i/flow/login",
                                "Google" to "https://accounts.google.com",
                                "Shopee" to "https://shopee.com",
                                "自定义" to ""
                            )

                            Column {
                                SwissGroupHeader("账号平台")
                                SwissCard {
                                    FlowRow(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        platforms.forEach { (plat, defaultLoginUrl) ->
                                            val active = draft.platform.equals(plat, ignoreCase = true)
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(if (active) InkPrimary else Alabaster)
                                                    .border(1.dp, if (active) InkPrimary else SwissLine, CircleShape)
                                                    .clickable {
                                                        draft = draft.copy(
                                                            platform = plat,
                                                            platformLoginUrl = if (draft.platformLoginUrl.isBlank() && defaultLoginUrl.isNotBlank()) {
                                                                defaultLoginUrl
                                                            } else if (defaultLoginUrl.isNotBlank()) {
                                                                defaultLoginUrl
                                                            } else {
                                                                draft.platformLoginUrl
                                                            }
                                                        )
                                                    }
                                                    .padding(horizontal = 11.dp, vertical = 5.dp)
                                            ) {
                                                Text(
                                                    text = plat,
                                                    color = if (active) PaperWhite else InkSecondary,
                                                    fontSize = 12.sp,
                                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                                                )
                                            }
                                        }
                                    }
                                    InsetDivider()
                                    InsetTextInputRow(
                                        label = "登录网址",
                                        value = draft.platformLoginUrl,
                                        onValueChange = { draft = draft.copy(platformLoginUrl = it) },
                                        placeholder = "https://...",
                                        monospace = true
                                    )
                                }
                            }

                            Column {
                                SwissGroupHeader("登录凭据")
                                SwissCard {
                                    InsetTextInputRow(
                                        label = "登录账号",
                                        value = draft.accountUsername,
                                        onValueChange = { draft = draft.copy(accountUsername = it) },
                                        placeholder = "邮箱或用户名"
                                    )
                                    InsetDivider()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "登录密码",
                                            color = InkSecondary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.width(88.dp)
                                        )
                                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                                            if (draft.accountPassword.isEmpty()) {
                                                Text("选填", color = InkTertiary, fontSize = 13.5.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                                            }
                                            BasicTextField(
                                                value = draft.accountPassword,
                                                onValueChange = { draft = draft.copy(accountPassword = it) },
                                                singleLine = true,
                                                visualTransformation = if (passwordVisible) androidx.compose.ui.text.input.VisualTransformation.None
                                                else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                                textStyle = TextStyle(
                                                    color = InkPrimary,
                                                    fontSize = 13.5.sp,
                                                    fontFamily = AtelierMonoFamily,
                                                    textAlign = TextAlign.End
                                                ),
                                                cursorBrush = SolidColor(VertexSky),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Icon(
                                            imageVector = if (passwordVisible) AppIcons.VisibilityOff else AppIcons.Visibility,
                                            contentDescription = "显隐密码",
                                            tint = InkTertiary,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clickable { passwordVisible = !passwordVisible }
                                        )
                                    }
                                    InsetDivider()
                                    val totpPreview = remember(draft.totpSecret) {
                                        RoxyUtils.computeTotpCode(draft.totpSecret)
                                    }
                                    InsetTextInputRow(
                                        label = "2FA 密钥",
                                        value = draft.totpSecret,
                                        onValueChange = { draft = draft.copy(totpSecret = it) },
                                        placeholder = "Base32 密钥选填",
                                        monospace = true,
                                        trailing = if (totpPreview != null) {
                                            {
                                                Surface(
                                                    color = VertexSkySoft,
                                                    shape = RoundedCornerShape(7.dp),
                                                    modifier = Modifier.clickable {
                                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                        cm.setPrimaryClip(ClipData.newPlainText("2fa_code", totpPreview))
                                                        Toast.makeText(context, "已复制验证码 $totpPreview", Toast.LENGTH_SHORT).show()
                                                    }
                                                ) {
                                                    Text(
                                                        text = "${totpPreview.take(3)} ${totpPreview.drop(3)}",
                                                        color = VertexSky,
                                                        fontFamily = AtelierMonoFamily,
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                        } else null
                                    )
                                }
                            }

                            // Cookie Import Card
                            val cookieParse = remember(draft.savedCookiesJson, draft.platformLoginUrl, draft.startUrl) {
                                RoxyUtils.detectAndNormalizeCookies(
                                    draft.savedCookiesJson,
                                    draft.platformLoginUrl.ifBlank { draft.startUrl }
                                )
                            }
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 4.dp, bottom = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Cookie 导入", color = InkTertiary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    Text("启动自动注入", color = InkTertiary, fontSize = 11.5.sp)
                                }
                                SwissCard {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                listOf("JSON", "Netscape", "Name=Value").forEach { fmt ->
                                                    val matched = cookieParse.count > 0 && cookieParse.formatLabel == fmt
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(7.dp))
                                                            .background(if (matched) InkPrimary else Alabaster)
                                                            .border(1.dp, if (matched) InkPrimary else SwissLine, RoundedCornerShape(7.dp))
                                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                                    ) {
                                                        Text(
                                                            text = fmt,
                                                            color = if (matched) PaperWhite else InkSecondary,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = when {
                                                    cookieParse.count > 0 -> "已识别 ${cookieParse.count} 条"
                                                    cookieParse.error != null -> cookieParse.error!!
                                                    else -> "未导入"
                                                },
                                                color = when {
                                                    cookieParse.count > 0 -> DiamondEmeraldText
                                                    cookieParse.error != null -> DiamondRose
                                                    else -> InkTertiary
                                                },
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }

                                        CompactTextField(
                                            value = draft.savedCookiesJson,
                                            onValueChange = { draft = draft.copy(savedCookiesJson = it) },
                                            label = "Cookie 内容",
                                            placeholder = "[{\"domain\":\".tiktok.com\",\"name\":\"sid\",\"value\":\"...\"}]",
                                            singleLine = false,
                                            minLines = 5
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("自动识别多格式", color = InkTertiary, fontSize = 11.5.sp)
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                VertexSecondaryButton(
                                                    text = "清空",
                                                    onClick = { draft = draft.copy(savedCookiesJson = "") },
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                )
                                                VertexSoftSkyButton(
                                                    text = "粘贴导入",
                                                    icon = AppIcons.ContentPaste,
                                                    onClick = {
                                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                        val pasted = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                                        if (pasted.isBlank()) {
                                                            Toast.makeText(context, "剪贴板为空", Toast.LENGTH_SHORT).show()
                                                        } else {
                                                            val res = RoxyUtils.detectAndNormalizeCookies(
                                                                pasted,
                                                                draft.platformLoginUrl.ifBlank { draft.startUrl }
                                                            )
                                                            draft = draft.copy(
                                                                savedCookiesJson = if (res.count > 0) res.normalizedJson else pasted
                                                            )
                                                            Toast.makeText(
                                                                context,
                                                                if (res.count > 0) "已识别 ${res.formatLabel} (${res.count} 条)" else "已粘贴原始内容",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // ==================== TAB 3: FULL ROXYBROWSER FINGERPRINT ====================
                        3 -> {
                            val fp = draft.fingerprint

                            // Card 0: Risk-Control Countermeasure Mode (Zero-JS-Hook Pure Mode)
                            Column {
                                SwissGroupHeader("风控对抗模式")
                                SwissCard {
                                    InsetSwitchRow(
                                        title = "强风控纯净模式",
                                        subtitle = if (fp.zeroJsHookMode) "零JS注入 · 过CF推荐" else "启用JS防关联噪点",
                                        checked = fp.zeroJsHookMode,
                                        onCheckedChange = { enabled ->
                                            if (enabled) {
                                                var nextFp = fp
                                                val switchedFromIos = fp.osType == OsType.IOS ||
                                                    (!DeviceTemplates.isFirefoxNativeConsistent(fp) && fp.userAgent.contains("iPhone", ignoreCase = true))
                                                if (switchedFromIos) {
                                                    val androidDev = DeviceTemplates.randomAndroidDevice()
                                                    nextFp = DeviceTemplates.applyTemplate(nextFp, androidDev, regenerateSeed = false)
                                                }
                                                if (nextFp.canvasMode == SpoofMode.BLOCK) {
                                                    nextFp = nextFp.copy(canvasMode = SpoofMode.NOISE)
                                                }
                                                draft = draft.copy(fingerprint = nextFp.copy(zeroJsHookMode = true))
                                                if (switchedFromIos) {
                                                    Toast.makeText(context, "纯净模式已切回安卓同源", Toast.LENGTH_SHORT).show()
                                                }
                                            } else {
                                                draft = draft.copy(fingerprint = fp.copy(zeroJsHookMode = false))
                                            }
                                        }
                                    )
                                    AnimatedVisibility(visible = fp.zeroJsHookMode) {
                                        Column {
                                            InsetDivider()
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(DiamondEmeraldSoft)
                                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    DiamondDot(color = DiamondEmerald, size = 5.dp)
                                                    Text(
                                                        text = "C++ 原生防关联",
                                                        color = DiamondEmeraldText,
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                }
                                                Text(
                                                    text = "零JS注入",
                                                    color = DiamondEmeraldText,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Card 1: Localization & Network
                            Column {
                                SwissGroupHeader("本地化与网络")
                                SwissCard {
                                    InsetSegmentedRow(
                                        label = "时区",
                                        options = listOf(
                                            AutoOrCustomMode.FOLLOW_IP to "随IP",
                                            AutoOrCustomMode.CUSTOM to "自定义"
                                        ),
                                        selected = fp.timezoneMode,
                                        onSelect = { draft = draft.copy(fingerprint = fp.copy(timezoneMode = it)) }
                                    )
                                    AnimatedVisibility(visible = fp.timezoneMode == AutoOrCustomMode.CUSTOM) {
                                        val tzItem = LocaleCatalog.findTimezone(fp.timezoneId)
                                        Column {
                                            InsetDivider()
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { showTimezoneSheet = true }
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "IANA 时区",
                                                    color = InkSecondary,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                                    modifier = Modifier.padding(start = 12.dp)
                                                ) {
                                                    if (tzItem != null) {
                                                        CountryFlagBadge(countryCode = tzItem.countryCode, size = 20.dp)
                                                    }
                                                    Text(
                                                        text = LocaleCatalog.timezoneDisplayLabel(fp.timezoneId),
                                                        color = InkPrimary,
                                                        fontSize = 13.5.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    Icon(
                                                        imageVector = AppIcons.ChevronRight,
                                                        contentDescription = null,
                                                        tint = InkTertiary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    InsetDivider()
                                    InsetSegmentedRow(
                                        label = "语言",
                                        options = listOf(
                                            AutoOrCustomMode.FOLLOW_IP to "随IP",
                                            AutoOrCustomMode.CUSTOM to "自定义"
                                        ),
                                        selected = fp.languageMode,
                                        onSelect = { draft = draft.copy(fingerprint = fp.copy(languageMode = it)) }
                                    )
                                    AnimatedVisibility(visible = fp.languageMode == AutoOrCustomMode.CUSTOM) {
                                        val primaryLangCode = LocaleCatalog.extractPrimaryLanguageCodes(fp.languages).firstOrNull()
                                        val primaryLangItem = primaryLangCode?.let { LocaleCatalog.findLanguage(it) }
                                        Column {
                                            InsetDivider()
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { showBrowserLangSheet = true }
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "语言列表",
                                                    color = InkSecondary,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                                    modifier = Modifier.padding(start = 12.dp)
                                                ) {
                                                    if (primaryLangItem != null) {
                                                        CountryFlagBadge(countryCode = primaryLangItem.countryCode, size = 20.dp)
                                                    }
                                                    Text(
                                                        text = LocaleCatalog.formatLanguageSummary(fp.languages),
                                                        color = InkPrimary,
                                                        fontSize = 13.5.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    Icon(
                                                        imageVector = AppIcons.ChevronRight,
                                                        contentDescription = null,
                                                        tint = InkTertiary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    InsetDivider()
                                    InsetSegmentedRow(
                                        label = "界面语言",
                                        options = listOf(
                                            DisplayLanguageMode.FOLLOW_IP to "随IP",
                                            DisplayLanguageMode.FOLLOW_LANGUAGE to "随语言",
                                            DisplayLanguageMode.CUSTOM to "自定义"
                                        ),
                                        selected = fp.displayLanguageMode,
                                        onSelect = { draft = draft.copy(fingerprint = fp.copy(displayLanguageMode = it)) }
                                    )
                                    AnimatedVisibility(visible = fp.displayLanguageMode == DisplayLanguageMode.CUSTOM) {
                                        val uiLangItem = LocaleCatalog.findLanguage(fp.displayLanguage)
                                        Column {
                                            InsetDivider()
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { showDisplayLangSheet = true }
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "UI 语言",
                                                    color = InkSecondary,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                                    modifier = Modifier.padding(start = 12.dp)
                                                ) {
                                                    if (uiLangItem != null) {
                                                        CountryFlagBadge(countryCode = uiLangItem.countryCode, size = 20.dp)
                                                    }
                                                    Text(
                                                        text = LocaleCatalog.formatDisplayLanguageLabel(fp.displayLanguage),
                                                        color = InkPrimary,
                                                        fontSize = 13.5.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    Icon(
                                                        imageVector = AppIcons.ChevronRight,
                                                        contentDescription = null,
                                                        tint = InkTertiary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    InsetDivider()
                                    InsetSegmentedRow(
                                        label = "地理位置",
                                        options = listOf(
                                            GeoSpoofMode.ASK to "询问",
                                            GeoSpoofMode.FOLLOW_IP to "随IP",
                                            GeoSpoofMode.CUSTOM to "自定义",
                                            GeoSpoofMode.DENY to "禁止"
                                        ),
                                        selected = fp.geoMode,
                                        onSelect = { draft = draft.copy(fingerprint = fp.copy(geoMode = it)) }
                                    )
                                    AnimatedVisibility(visible = fp.geoMode == GeoSpoofMode.CUSTOM) {
                                        Column {
                                            InsetDivider()
                                            InsetTextInputRow(
                                                label = "纬度 Lat",
                                                value = fp.geoLatitude.toString(),
                                                onValueChange = { draft = draft.copy(fingerprint = fp.copy(geoLatitude = it.toDoubleOrNull() ?: fp.geoLatitude)) },
                                                monospace = true
                                            )
                                            InsetDivider()
                                            InsetTextInputRow(
                                                label = "经度 Lng",
                                                value = fp.geoLongitude.toString(),
                                                onValueChange = { draft = draft.copy(fingerprint = fp.copy(geoLongitude = it.toDoubleOrNull() ?: fp.geoLongitude)) },
                                                monospace = true
                                            )
                                            InsetDivider()
                                            InsetTextInputRow(
                                                label = "精度 (米)",
                                                value = fp.geoAccuracyMeters.toString(),
                                                onValueChange = { draft = draft.copy(fingerprint = fp.copy(geoAccuracyMeters = it.toDoubleOrNull() ?: 25.0)) },
                                                monospace = true
                                            )
                                        }
                                    }

                                    InsetDivider()
                                    InsetSegmentedRow(
                                        label = "WebRTC",
                                        options = listOf(
                                            WebRtcMode.REPLACE to "替换",
                                            WebRtcMode.PROXY_ONLY to "仅代理",
                                            WebRtcMode.DISABLED to "禁用",
                                            WebRtcMode.REAL to "真实"
                                        ),
                                        selected = fp.webRtcMode,
                                        onSelect = { draft = draft.copy(fingerprint = fp.copy(webRtcMode = it)) }
                                    )
                                    AnimatedVisibility(visible = fp.webRtcMode == WebRtcMode.REPLACE) {
                                        Column {
                                            InsetDivider()
                                            InsetTextInputRow(
                                                label = "公网 IP",
                                                value = fp.webRtcPublicIpOverride,
                                                onValueChange = { draft = draft.copy(fingerprint = fp.copy(webRtcPublicIpOverride = it)) },
                                                placeholder = "留空随代理",
                                                monospace = true
                                            )
                                        }
                                    }
                                }
                            }

                            // Card 2: Rendering & Media
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 4.dp, end = 2.dp, bottom = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "渲染与媒体",
                                        color = InkTertiary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        letterSpacing = 0.2.sp
                                    )
                                    if (fp.zeroJsHookMode) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            DiamondDot(color = DiamondEmerald, size = 4.5.dp)
                                            Text(
                                                text = "5项原生 · 4项仅JS",
                                                color = DiamondEmeraldText,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = "全量生效",
                                            color = InkTertiary,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                                SwissCard {
                                    // Tier 1: 3 Full C++ Native items
                                    val webglMetaSummary = when (fp.webglMetadataMode) {
                                        WebGlMetaMode.REAL -> "跟随真机硬件"
                                        WebGlMetaMode.CUSTOM -> "${fp.webglVendor} · ${fp.webglRenderer}"
                                        WebGlMetaMode.DISABLED -> "已关闭 WebGL"
                                    }
                                    InsetSegmentedRow(
                                        label = "WebGL 元数据",
                                        subtitle = if (fp.zeroJsHookMode) null else webglMetaSummary,
                                        subtitleContent = if (fp.zeroJsHookMode) {
                                            {
                                                TierDotSubtitle(
                                                    dotColor = DiamondEmerald,
                                                    textColor = DiamondEmeraldText,
                                                    text = "原生 · $webglMetaSummary"
                                                )
                                            }
                                        } else null,
                                        options = listOf(
                                            WebGlMetaMode.REAL to "真实",
                                            WebGlMetaMode.CUSTOM to "机型GPU",
                                            WebGlMetaMode.DISABLED to "关闭"
                                        ),
                                        selected = fp.webglMetadataMode,
                                        onSelect = { draft = draft.copy(fingerprint = fp.copy(webglMetadataMode = it)) }
                                    )
                                    AnimatedVisibility(visible = fp.webglMetadataMode == WebGlMetaMode.CUSTOM) {
                                        Column {
                                            InsetDivider()
                                            InsetTextInputRow(
                                                label = "Vendor",
                                                value = fp.webglVendor,
                                                onValueChange = { draft = draft.copy(fingerprint = fp.copy(webglVendor = it)) },
                                                monospace = true
                                            )
                                            InsetDivider()
                                            InsetTextInputRow(
                                                label = "Renderer",
                                                value = fp.webglRenderer,
                                                onValueChange = { draft = draft.copy(fingerprint = fp.copy(webglRenderer = it)) },
                                                monospace = true
                                            )
                                        }
                                    }
                                    InsetDivider()
                                    InsetSegmentedRow(
                                        label = "WebGPU",
                                        subtitleContent = if (fp.zeroJsHookMode) {
                                            {
                                                TierDotSubtitle(
                                                    dotColor = DiamondEmerald,
                                                    textColor = DiamondEmeraldText,
                                                    text = "原生生效"
                                                )
                                            }
                                        } else null,
                                        options = listOf(
                                            WebGpuMode.MATCH_WEBGL to "随WebGL",
                                            WebGpuMode.REAL to "真实",
                                            WebGpuMode.DISABLED to "禁用"
                                        ),
                                        selected = fp.webGpuMode,
                                        onSelect = { draft = draft.copy(fingerprint = fp.copy(webGpuMode = it)) }
                                    )
                                    InsetDivider()
                                    InsetSegmentedRow(
                                        label = "字体",
                                        subtitleContent = if (fp.zeroJsHookMode) {
                                            {
                                                TierDotSubtitle(
                                                    dotColor = DiamondEmerald,
                                                    textColor = DiamondEmeraldText,
                                                    text = "原生 · 拦OEM度量"
                                                )
                                            }
                                        } else null,
                                        options = listOf(
                                            SpoofMode.NOISE to "防指纹",
                                            SpoofMode.REAL to "真实",
                                            SpoofMode.BLOCK to "自定义"
                                        ),
                                        selected = fp.fontsMode,
                                        onSelect = { draft = draft.copy(fingerprint = fp.copy(fontsMode = it)) }
                                    )
                                    AnimatedVisibility(visible = fp.fontsMode == SpoofMode.BLOCK) {
                                        Column(modifier = Modifier.padding(horizontal = 14.dp).padding(bottom = 12.dp)) {
                                            CompactTextField(
                                                value = fp.allowedFonts.joinToString(", "),
                                                onValueChange = { raw ->
                                                    val list = raw.split(",").map { it.trim() }.filter { it.isNotBlank() }
                                                    draft = draft.copy(fingerprint = fp.copy(allowedFonts = list))
                                                },
                                                label = "允许字体列表",
                                                singleLine = false,
                                                minLines = 2
                                            )
                                        }
                                    }

                                    // Tier 2: 2 Partial C++ Native items
                                    InsetDivider()
                                    InsetSegmentedRow(
                                        label = "WebGL 图像",
                                        subtitleContent = if (fp.zeroJsHookMode) {
                                            {
                                                TierDotSubtitle(
                                                    dotColor = DiamondAmber,
                                                    textColor = DiamondAmberText,
                                                    text = "仅MSAA · 像素需JS"
                                                )
                                            }
                                        } else null,
                                        options = listOf(SpoofMode.NOISE to "噪点", SpoofMode.REAL to "真实"),
                                        selected = if (fp.webglImageMode == SpoofMode.BLOCK) SpoofMode.NOISE else fp.webglImageMode,
                                        onSelect = { draft = draft.copy(fingerprint = fp.copy(webglImageMode = it)) }
                                    )
                                    InsetDivider()
                                    InsetSegmentedRow(
                                        label = "AudioContext",
                                        subtitleContent = if (fp.zeroJsHookMode) {
                                            {
                                                TierDotSubtitle(
                                                    dotColor = DiamondAmber,
                                                    textColor = DiamondAmberText,
                                                    text = "仅采样率 · 波形需JS"
                                                )
                                            }
                                        } else null,
                                        options = listOf(SpoofMode.NOISE to "噪点", SpoofMode.REAL to "真实"),
                                        selected = if (fp.audioMode == SpoofMode.BLOCK) SpoofMode.NOISE else fp.audioMode,
                                        onSelect = { draft = draft.copy(fingerprint = fp.copy(audioMode = it)) }
                                    )

                                    // Tier 3: 4 Pure-Mode Inactive (JS-only) items
                                    if (fp.zeroJsHookMode) {
                                        HorizontalDivider(thickness = 0.6.dp, color = SwissLine)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Color(0xFFF5F5F7))
                                                .padding(horizontal = 14.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(
                                                    imageVector = AppIcons.Lock,
                                                    contentDescription = null,
                                                    tint = InkTertiary,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Text(
                                                    text = "纯净未启用",
                                                    color = InkTertiary,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                            Text(
                                                text = "仅JS生效",
                                                color = Color(0xFFA3A3A3),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        HorizontalDivider(thickness = 0.6.dp, color = SwissLineSoft)
                                    } else {
                                        InsetDivider()
                                    }

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(if (fp.zeroJsHookMode) Alabaster else PaperWhite)
                                    ) {
                                        InsetSegmentedRow(
                                            label = "Canvas",
                                            subtitle = if (fp.zeroJsHookMode) "像素噪点需JS" else null,
                                            enabled = !fp.zeroJsHookMode,
                                            options = listOf(
                                                SpoofMode.NOISE to "噪点",
                                                SpoofMode.REAL to "真实",
                                                SpoofMode.BLOCK to "屏蔽"
                                            ),
                                            selected = fp.canvasMode,
                                            onSelect = {
                                                if (!fp.zeroJsHookMode) {
                                                    draft = draft.copy(fingerprint = fp.copy(canvasMode = it))
                                                }
                                            }
                                        )
                                        InsetDivider()
                                        InsetSegmentedRow(
                                            label = "ClientRects",
                                            subtitle = if (fp.zeroJsHookMode) "随视口与字体" else null,
                                            enabled = !fp.zeroJsHookMode,
                                            options = listOf(SpoofMode.NOISE to "噪点", SpoofMode.REAL to "真实"),
                                            selected = if (fp.clientRectsMode == SpoofMode.BLOCK) SpoofMode.NOISE else fp.clientRectsMode,
                                            onSelect = {
                                                if (!fp.zeroJsHookMode) {
                                                    draft = draft.copy(fingerprint = fp.copy(clientRectsMode = it))
                                                }
                                            }
                                        )
                                        InsetDivider()
                                        InsetSegmentedRow(
                                            label = "SpeechVoices",
                                            subtitle = if (fp.zeroJsHookMode) "纯净跳过JS" else null,
                                            enabled = !fp.zeroJsHookMode,
                                            options = listOf(SpoofMode.NOISE to "噪点", SpoofMode.REAL to "真实"),
                                            selected = if (fp.speechVoicesMode == SpoofMode.BLOCK) SpoofMode.NOISE else fp.speechVoicesMode,
                                            onSelect = {
                                                if (!fp.zeroJsHookMode) {
                                                    draft = draft.copy(fingerprint = fp.copy(speechVoicesMode = it))
                                                }
                                            }
                                        )
                                        InsetDivider()
                                        InsetSegmentedRow(
                                            label = "媒体设备",
                                            subtitle = if (fp.zeroJsHookMode) "保持原生空ID" else null,
                                            enabled = !fp.zeroJsHookMode,
                                            options = listOf(SpoofMode.NOISE to "噪点", SpoofMode.REAL to "真实"),
                                            selected = if (fp.mediaDevicesMode == SpoofMode.BLOCK) SpoofMode.NOISE else fp.mediaDevicesMode,
                                            onSelect = {
                                                if (!fp.zeroJsHookMode) {
                                                    draft = draft.copy(fingerprint = fp.copy(mediaDevicesMode = it))
                                                }
                                            }
                                        )
                                    }
                                }
                            }

                            // Card 3: Hardware & Device Identity
                            Column {
                                SwissGroupHeader("硬件与设备身份")
                                SwissCard {
                                    val screenMode = if (fp.followDeviceScreen) 0 else 1
                                    InsetSegmentedRow(
                                        label = "屏幕分辨率",
                                        subtitle = if (fp.followDeviceScreen) "跟随真机视口" else "${fp.screenWidth}×${fp.screenHeight} · ${fp.devicePixelRatio}x",
                                        options = listOf(0 to "随真机", 1 to "自定义"),
                                        selected = screenMode,
                                        onSelect = { m ->
                                            draft = draft.copy(fingerprint = fp.copy(followDeviceScreen = (m == 0)))
                                        }
                                    )
                                    AnimatedVisibility(visible = !fp.followDeviceScreen) {
                                        Column {
                                            InsetDivider()
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                CompactTextField(fp.screenWidth.toString(), { draft = draft.copy(fingerprint = fp.copy(screenWidth = it.filter(Char::isDigit).toIntOrNull() ?: 412)) }, "CSS 宽", modifier = Modifier.weight(1f))
                                                CompactTextField(fp.screenHeight.toString(), { draft = draft.copy(fingerprint = fp.copy(screenHeight = it.filter(Char::isDigit).toIntOrNull() ?: 915)) }, "CSS 高", modifier = Modifier.weight(1f))
                                                CompactTextField(fp.devicePixelRatio.toString(), { draft = draft.copy(fingerprint = fp.copy(devicePixelRatio = it.toDoubleOrNull() ?: 3.0)) }, "DPR", modifier = Modifier.weight(0.8f))
                                            }
                                        }
                                    }
                                    InsetDivider()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("硬件并发", color = InkPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                        InlineMiniSegmented(
                                            options = listOf(4 to "4", 6 to "6", 8 to "8 核", 12 to "12"),
                                            selected = fp.hardwareConcurrency,
                                            onSelect = { draft = draft.copy(fingerprint = fp.copy(hardwareConcurrency = it)) }
                                        )
                                    }
                                    InsetDivider()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("设备内存", color = InkPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                        InlineMiniSegmented(
                                            options = listOf(4 to "4G", 6 to "6G", 8 to "8G", 12 to "12G"),
                                            selected = fp.deviceMemoryGb,
                                            onSelect = { draft = draft.copy(fingerprint = fp.copy(deviceMemoryGb = it)) }
                                        )
                                    }
                                    InsetDivider()
                                    val effectiveDeviceName = if (fp.deviceNameMode == AutoOrCustomTextMode.AUTO) {
                                        RoxyUtils.generateDeviceName(fp.deviceModel, fp.seed)
                                    } else fp.deviceName.ifBlank { RoxyUtils.generateDeviceName(fp.deviceModel, fp.seed) }
                                    InsetSegmentedRow(
                                        label = "设备名称",
                                        subtitle = effectiveDeviceName,
                                        options = listOf(
                                            AutoOrCustomTextMode.AUTO to "自动",
                                            AutoOrCustomTextMode.CUSTOM to "自定义"
                                        ),
                                        selected = fp.deviceNameMode,
                                        onSelect = { m ->
                                            draft = draft.copy(
                                                fingerprint = fp.copy(
                                                    deviceNameMode = m,
                                                    deviceName = if (m == AutoOrCustomTextMode.CUSTOM && fp.deviceName.isBlank()) effectiveDeviceName else fp.deviceName
                                                )
                                            )
                                        }
                                    )
                                    AnimatedVisibility(visible = fp.deviceNameMode == AutoOrCustomTextMode.CUSTOM) {
                                        Column {
                                            InsetDivider()
                                            InsetTextInputRow(
                                                label = "名称值",
                                                value = fp.deviceName,
                                                onValueChange = { draft = draft.copy(fingerprint = fp.copy(deviceName = it)) },
                                                monospace = true
                                            )
                                        }
                                    }
                                    InsetDivider()
                                    val effectiveMac = if (fp.macAddressMode == AutoOrCustomTextMode.AUTO) {
                                        fp.macAddress.ifBlank { RoxyUtils.generateMacAddress(fp.seed) }
                                    } else fp.macAddress.ifBlank { RoxyUtils.generateMacAddress(fp.seed) }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text("MAC 地址", color = InkPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                            Spacer(Modifier.height(2.dp))
                                            Text(effectiveMac, color = InkTertiary, fontFamily = AtelierMonoFamily, fontSize = 11.5.sp)
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = AppIcons.Refresh,
                                                contentDescription = "重随MAC",
                                                tint = InkSecondary,
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clickable {
                                                        draft = draft.copy(
                                                            fingerprint = fp.copy(macAddress = RoxyUtils.generateMacAddress())
                                                        )
                                                    }
                                            )
                                            InlineMiniSegmented(
                                                options = listOf(
                                                    AutoOrCustomTextMode.AUTO to "自动",
                                                    AutoOrCustomTextMode.CUSTOM to "自定义"
                                                ),
                                                selected = fp.macAddressMode,
                                                onSelect = { m ->
                                                    draft = draft.copy(
                                                        fingerprint = fp.copy(
                                                            macAddressMode = m,
                                                            macAddress = if (fp.macAddress.isBlank()) effectiveMac else fp.macAddress
                                                        )
                                                    )
                                                }
                                            )
                                        }
                                    }
                                    AnimatedVisibility(visible = fp.macAddressMode == AutoOrCustomTextMode.CUSTOM) {
                                        Column {
                                            InsetDivider()
                                            InsetTextInputRow(
                                                label = "MAC 值",
                                                value = fp.macAddress,
                                                onValueChange = { draft = draft.copy(fingerprint = fp.copy(macAddress = it)) },
                                                monospace = true
                                            )
                                        }
                                    }
                                    InsetDivider()
                                    InsetSegmentedRow(
                                        label = "蓝牙",
                                        options = listOf(BluetoothMode.DISABLED to "禁用", BluetoothMode.REAL to "真实"),
                                        selected = fp.bluetoothMode,
                                        onSelect = { draft = draft.copy(fingerprint = fp.copy(bluetoothMode = it)) }
                                    )
                                    InsetDivider()
                                    InsetSegmentedRow(
                                        label = "电池状态",
                                        subtitle = if (fp.batterySpoofEnabled) {
                                            "${(fp.batteryLevel * 100).toInt()}% · ${if (fp.batteryCharging) "充电中" else "放电中"}"
                                        } else {
                                            "Firefox 原生关"
                                        },
                                        options = listOf(false to "原生关", true to "模拟"),
                                        selected = fp.batterySpoofEnabled,
                                        onSelect = { draft = draft.copy(fingerprint = fp.copy(batterySpoofEnabled = it)) }
                                    )
                                    AnimatedVisibility(visible = fp.batterySpoofEnabled) {
                                        Column {
                                            InsetDivider()
                                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text("模拟电量", color = InkSecondary, fontSize = 13.sp)
                                                    Text(
                                                        "${(fp.batteryLevel * 100).toInt()}%",
                                                        color = InkPrimary,
                                                        fontFamily = AtelierMonoFamily,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                                Slider(
                                                    value = fp.batteryLevel.toFloat(),
                                                    onValueChange = { draft = draft.copy(fingerprint = fp.copy(batteryLevel = it.toDouble())) },
                                                    valueRange = 0.1f..1.0f,
                                                    colors = SliderDefaults.colors(
                                                        thumbColor = InkPrimary,
                                                        activeTrackColor = InkPrimary,
                                                        inactiveTrackColor = SwissLine
                                                    )
                                                )
                                            }
                                            InsetDivider()
                                            InsetSwitchRow(
                                                title = "充电中",
                                                checked = fp.batteryCharging,
                                                onCheckedChange = { draft = draft.copy(fingerprint = fp.copy(batteryCharging = it)) }
                                            )
                                        }
                                    }
                                }
                            }

                            // Card 4: Privacy & Advanced
                            Column {
                                SwissGroupHeader("隐私与高级")
                                SwissCard {
                                    InsetSwitchRow(
                                        title = "Do Not Track",
                                        checked = fp.doNotTrack,
                                        onCheckedChange = { draft = draft.copy(fingerprint = fp.copy(doNotTrack = it)) }
                                    )
                                    InsetDivider()
                                    InsetSwitchRow(
                                        title = "端口扫描保护",
                                        subtitle = if (fp.portScanProtection && fp.portScanWhiteList.isNotBlank()) "放行 ${fp.portScanWhiteList}" else null,
                                        checked = fp.portScanProtection,
                                        onCheckedChange = { draft = draft.copy(fingerprint = fp.copy(portScanProtection = it)) }
                                    )
                                    AnimatedVisibility(visible = fp.portScanProtection) {
                                        Column {
                                            InsetDivider()
                                            InsetTextInputRow(
                                                label = "放行端口",
                                                value = fp.portScanWhiteList,
                                                onValueChange = { draft = draft.copy(fingerprint = fp.copy(portScanWhiteList = it)) },
                                                placeholder = "如 8080, 9222",
                                                monospace = true
                                            )
                                        }
                                    }
                                    InsetDivider()
                                    InsetSwitchRow(
                                        title = "硬件加速",
                                        checked = fp.hardwareAcceleration,
                                        onCheckedChange = { draft = draft.copy(fingerprint = fp.copy(hardwareAcceleration = it)) }
                                    )
                                    InsetDivider()
                                    InsetSwitchRow(
                                        title = "合成传感器",
                                        subtitle = "关闭即用真机",
                                        checked = fp.gyroscopeEnabled && fp.accelerometerEnabled,
                                        onCheckedChange = { enabled ->
                                            draft = draft.copy(
                                                fingerprint = fp.copy(
                                                    gyroscopeEnabled = enabled,
                                                    accelerometerEnabled = enabled
                                                )
                                            )
                                        }
                                    )
                                    InsetDivider()
                                    InsetTextInputRow(
                                        label = "指纹种子 Seed",
                                        value = fp.seed.toString(),
                                        onValueChange = { raw -> raw.toLongOrNull()?.let { v -> draft = draft.copy(fingerprint = fp.copy(seed = v)) } },
                                        monospace = true,
                                        trailing = {
                                            Icon(
                                                imageVector = AppIcons.Refresh,
                                                contentDescription = "刷新种子",
                                                tint = InkSecondary,
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clickable {
                                                        draft = draft.copy(
                                                            fingerprint = fp.copy(seed = Random.nextLong(100_000_000L, Long.MAX_VALUE / 2))
                                                        )
                                                    }
                                            )
                                        }
                                    )
                                    InsetDivider()
                                    InsetSwitchRow(
                                        title = "Client Hints",
                                        subtitle = "Firefox 原生关",
                                        checked = fp.clientHintsEnabled,
                                        onCheckedChange = { draft = draft.copy(fingerprint = fp.copy(clientHintsEnabled = it)) }
                                    )
                                    AnimatedVisibility(visible = fp.clientHintsEnabled) {
                                        Column {
                                            InsetDivider()
                                            InsetTextInputRow("Brands", fp.chUaBrands, { draft = draft.copy(fingerprint = fp.copy(chUaBrands = it)) }, monospace = true)
                                            InsetDivider()
                                            InsetTextInputRow("Platform", fp.chUaPlatform, { draft = draft.copy(fingerprint = fp.copy(chUaPlatform = it)) })
                                            InsetDivider()
                                            InsetTextInputRow("Version", fp.chUaPlatformVersion, { draft = draft.copy(fingerprint = fp.copy(chUaPlatformVersion = it)) }, monospace = true)
                                            InsetDivider()
                                            InsetTextInputRow("Model", fp.chUaModel, { draft = draft.copy(fingerprint = fp.copy(chUaModel = it)) })
                                        }
                                    }
                                    InsetDivider()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { identityExpanded = !identityExpanded }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("UA 与底层明细", color = InkPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                        Text(if (identityExpanded) "收起" else "展开 ›", color = InkTertiary, fontSize = 12.sp)
                                    }
                                    AnimatedVisibility(visible = identityExpanded) {
                                        Column {
                                            InsetDivider()
                                            InsetTextInputRow("品牌", fp.deviceBrand, { draft = draft.copy(fingerprint = fp.copy(deviceBrand = it)) })
                                            InsetDivider()
                                            InsetTextInputRow("型号", fp.deviceModel, { draft = draft.copy(fingerprint = fp.copy(deviceModel = it)) })
                                            InsetDivider()
                                            InsetTextInputRow("系统版本", fp.osVersion, { draft = draft.copy(fingerprint = fp.copy(osVersion = it)) }, monospace = true)
                                            InsetDivider()
                                            InsetTextInputRow("Platform", fp.platform, { draft = draft.copy(fingerprint = fp.copy(platform = it)) }, monospace = true)
                                            InsetDivider()
                                            InsetTextInputRow("Vendor", fp.vendor, { draft = draft.copy(fingerprint = fp.copy(vendor = it)) }, monospace = true)
                                            InsetDivider()
                                            InsetTextInputRow("触控点", fp.maxTouchPoints.toString(), { draft = draft.copy(fingerprint = fp.copy(maxTouchPoints = it.filter(Char::isDigit).toIntOrNull() ?: 5)) }, monospace = true)
                                        }
                                    }
                                }
                            }
                        }

                        // ==================== TAB 4: ROXYBROWSER WINDOW PREFERENCES ====================
                        4 -> {
                            val prefs = draft.preferences
                            Column {
                                SwissGroupHeader("窗口与安全拦截")
                                SwissCard {
                                    InsetSwitchRow(
                                        title = "地址栏显示窗口名",
                                        checked = prefs.showWindowNameInBar,
                                        onCheckedChange = { draft = draft.copy(preferences = prefs.copy(showWindowNameInBar = it)) }
                                    )
                                    InsetDivider()
                                    InsetSwitchRow(
                                        title = "启动随机指纹",
                                        checked = prefs.randomFingerprintOnLaunch,
                                        onCheckedChange = { draft = draft.copy(preferences = prefs.copy(randomFingerprintOnLaunch = it)) }
                                    )
                                    InsetDivider()
                                    InsetSwitchRow(
                                        title = "网络异常停止打开",
                                        checked = prefs.stopOpenOnNetworkError,
                                        onCheckedChange = { draft = draft.copy(preferences = prefs.copy(stopOpenOnNetworkError = it)) }
                                    )
                                    InsetDivider()
                                    InsetSwitchRow(
                                        title = "IP 变化停止打开",
                                        checked = prefs.stopOpenOnIpChange,
                                        onCheckedChange = { draft = draft.copy(preferences = prefs.copy(stopOpenOnIpChange = it)) }
                                    )
                                    InsetDivider()
                                    InsetSwitchRow(
                                        title = "地区变化停止打开",
                                        checked = prefs.stopOpenOnRegionChange,
                                        onCheckedChange = { draft = draft.copy(preferences = prefs.copy(stopOpenOnRegionChange = it)) }
                                    )
                                }
                            }

                            Column {
                                SwissGroupHeader("媒体与省流")
                                SwissCard {
                                    InsetSwitchRow(
                                        title = "禁止播放声音",
                                        checked = prefs.forbidAudio,
                                        onCheckedChange = { draft = draft.copy(preferences = prefs.copy(forbidAudio = it)) }
                                    )
                                    InsetDivider()
                                    InsetSegmentedRow(
                                        label = "禁止加载图片",
                                        subtitle = if (prefs.imageBlockMode == ImageBlockMode.BY_SIZE) "阈值 > ${prefs.imageBlockThresholdKb} KB" else null,
                                        options = ImageBlockMode.entries.map { it to it.label },
                                        selected = prefs.imageBlockMode,
                                        onSelect = { draft = draft.copy(preferences = prefs.copy(imageBlockMode = it)) }
                                    )
                                    AnimatedVisibility(visible = prefs.imageBlockMode == ImageBlockMode.BY_SIZE) {
                                        Column {
                                            InsetDivider()
                                            InsetTextInputRow(
                                                label = "大小阈值",
                                                value = prefs.imageBlockThresholdKb.toString(),
                                                onValueChange = { raw ->
                                                    val kb = raw.filter(Char::isDigit).toIntOrNull() ?: 200
                                                    draft = draft.copy(preferences = prefs.copy(imageBlockThresholdKb = kb.coerceAtLeast(1)))
                                                },
                                                monospace = true,
                                                trailing = { Text("KB", color = InkTertiary, fontSize = 12.sp) }
                                            )
                                        }
                                    }
                                    InsetDivider()
                                    InsetSwitchRow(
                                        title = "禁止加载视频",
                                        checked = prefs.forbidVideo,
                                        onCheckedChange = { draft = draft.copy(preferences = prefs.copy(forbidVideo = it)) }
                                    )
                                }
                            }

                            Column {
                                SwissGroupHeader("启动自动清理")
                                SwissCard {
                                    InsetSwitchRow(
                                        title = "清理缓存",
                                        checked = prefs.clearCacheOnLaunch,
                                        onCheckedChange = { draft = draft.copy(preferences = prefs.copy(clearCacheOnLaunch = it)) }
                                    )
                                    InsetDivider()
                                    InsetSwitchRow(
                                        title = "清理 Cookie",
                                        checked = prefs.clearCookieOnLaunch,
                                        onCheckedChange = { draft = draft.copy(preferences = prefs.copy(clearCookieOnLaunch = it)) }
                                    )
                                    InsetDivider()
                                    InsetSwitchRow(
                                        title = "清理 LocalStorage",
                                        checked = prefs.clearLocalStorageOnLaunch,
                                        onCheckedChange = { draft = draft.copy(preferences = prefs.copy(clearLocalStorageOnLaunch = it)) }
                                    )
                                }
                            }

                            Column {
                                SwissGroupHeader("隐私与本地数据")
                                SwissCard {
                                    InsetSwitchRow(
                                        title = "禁止保存密码",
                                        subtitle = "关闭后支持保存填充",
                                        checked = prefs.forbidSavePassword,
                                        onCheckedChange = { draft = draft.copy(preferences = prefs.copy(forbidSavePassword = it)) }
                                    )
                                    InsetDivider()
                                    InsetSwitchRow(
                                        title = "保留标签页",
                                        subtitle = "重启恢复上次标签",
                                        checked = prefs.keepTabsOnClose,
                                        onCheckedChange = { draft = draft.copy(preferences = prefs.copy(keepTabsOnClose = it)) }
                                    )
                                    InsetDivider()
                                    InsetSwitchRow(
                                        title = "记录浏览历史",
                                        subtitle = "保存历史与地址联想",
                                        checked = prefs.saveHistory,
                                        onCheckedChange = { draft = draft.copy(preferences = prefs.copy(saveHistory = it)) }
                                    )
                                    InsetDivider()
                                    InsetSwitchRow(
                                        title = "加载自定义书签",
                                        subtitle = "起始页与地址栏加载",
                                        checked = prefs.enableBookmarks,
                                        onCheckedChange = { draft = draft.copy(preferences = prefs.copy(enableBookmarks = it)) }
                                    )
                                    AnimatedVisibility(visible = prefs.enableBookmarks) {
                                        Column {
                                            InsetDivider()
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { showBookmarkSheet = true }
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(end = 10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = "管理自定义书签",
                                                        color = InkPrimary,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "窗口 ${draft.customBookmarks.size} · 全局 ${globalBookmarks.size}",
                                                        color = InkTertiary,
                                                        fontSize = 11.5.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Text(
                                                        text = "编辑",
                                                        color = VertexSky,
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Icon(
                                                        imageVector = AppIcons.ChevronRight,
                                                        contentDescription = null,
                                                        tint = VertexSky,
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

            Spacer(Modifier.height(28.dp))
        }
    }

    // Add Tag Dialog
    if (showAddTagDialog) {
        var newTagText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddTagDialog = false },
            containerColor = PaperWhite,
            shape = RoundedCornerShape(18.dp),
            title = { Text("添加标签", fontFamily = AtelierSerifFamily, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = InkPrimary) },
            text = {
                CompactTextField(
                    value = newTagText,
                    onValueChange = { newTagText = it },
                    label = "标签名 (2~6字)",
                    placeholder = "例如 主力"
                )
            },
            confirmButton = {
                VertexPrimaryButton(
                    text = "添加",
                    onClick = {
                        val t = newTagText.trim()
                        if (t.isNotEmpty() && t !in draft.tags) {
                            draft = draft.copy(tags = draft.tags + t)
                        }
                        showAddTagDialog = false
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { showAddTagDialog = false }) { Text("取消", color = InkSecondary) }
            }
        )
    }

    if (showDeviceSheet) {
        DeviceModelPickerSheet(
            selectedTemplateId = draft.fingerprint.templateId,
            pureModeEnabled = draft.fingerprint.zeroJsHookMode,
            onSelect = { tpl ->
                if (draft.fingerprint.zeroJsHookMode && !DeviceTemplates.isAllowedInStrictMode(tpl)) return@DeviceModelPickerSheet
                draft = draft.copy(
                    fingerprint = DeviceTemplates.applyTemplate(draft.fingerprint, tpl, regenerateSeed = false)
                )
            },
            onRandomDevice = {
                val allocated = repository.allocateAntiCollisionFingerprint(
                    targetGroupName = draft.groupName.ifBlank { "默认分组" },
                    baseFingerprint = draft.fingerprint,
                    physicalWidthPx = hostPhysicalWidthPx
                )
                draft = draft.copy(fingerprint = allocated)
                Toast.makeText(context, "已选用 ${allocated.deviceBrand} ${allocated.deviceModel}", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showDeviceSheet = false }
        )
    }

    if (showProxyLibrarySheet) {
        ProxyLibrarySheet(
            repository = repository,
            slotManager = slotManager,
            selectedNodeId = draft.proxyBinding.poolNodeId,
            onSelectNode = { nodeId ->
                val changed = draft.proxyBinding.mode != ProxyBindingMode.POOL_NODE ||
                    draft.proxyBinding.poolNodeId != nodeId
                if (changed) {
                    proxyTestOk = null
                    proxyTestLeft = null
                    proxyTestRight = null
                }
                draft = draft.copy(
                    proxyBinding = draft.proxyBinding.copy(
                        mode = ProxyBindingMode.POOL_NODE,
                        poolNodeId = nodeId,
                        poolSessionOverrideUser = if (changed) "" else draft.proxyBinding.poolSessionOverrideUser,
                        poolSessionOverridePass = if (changed) "" else draft.proxyBinding.poolSessionOverridePass,
                        poolSessionOverrideNodeId = if (changed) "" else draft.proxyBinding.poolSessionOverrideNodeId,
                        pinnedEndpoint = if (changed) null else draft.proxyBinding.pinnedEndpoint,
                        pinnedEndpointPoolId = if (changed) "" else draft.proxyBinding.pinnedEndpointPoolId,
                        lastExitIp = if (changed) null else draft.proxyBinding.lastExitIp
                    )
                )
            },
            onDismiss = { showProxyLibrarySheet = false }
        )
    }

    if (showProxyNodePickerSheet) {
        ProxyNodePickerSheet(
            nodes = proxyNodes,
            selectedNodeId = draft.proxyBinding.poolNodeId,
            onSelectNode = { nodeId ->
                val changed = draft.proxyBinding.mode != ProxyBindingMode.POOL_NODE ||
                    draft.proxyBinding.poolNodeId != nodeId
                if (changed) {
                    proxyTestOk = null
                    proxyTestLeft = null
                    proxyTestRight = null
                }
                draft = draft.copy(
                    proxyBinding = draft.proxyBinding.copy(
                        mode = ProxyBindingMode.POOL_NODE,
                        poolNodeId = nodeId,
                        poolSessionOverrideUser = if (changed) "" else draft.proxyBinding.poolSessionOverrideUser,
                        poolSessionOverridePass = if (changed) "" else draft.proxyBinding.poolSessionOverridePass,
                        poolSessionOverrideNodeId = if (changed) "" else draft.proxyBinding.poolSessionOverrideNodeId,
                        pinnedEndpoint = if (changed) null else draft.proxyBinding.pinnedEndpoint,
                        pinnedEndpointPoolId = if (changed) "" else draft.proxyBinding.pinnedEndpointPoolId,
                        lastExitIp = if (changed) null else draft.proxyBinding.lastExitIp
                    )
                )
            },
            onOpenManage = {
                showProxyNodePickerSheet = false
                showProxyLibrarySheet = true
            },
            onDismiss = { showProxyNodePickerSheet = false }
        )
    }

    if (showPrerequisiteSheet) {
        ProxyPrerequisiteSheet(
            repository = repository,
            prerequisiteMonitor = prerequisiteMonitor,
            onDismiss = { showPrerequisiteSheet = false },
            onOpenPreProxySettings = {
                showPrerequisiteSheet = false
                onOpenPreProxySettings()
            }
        )
    }

    if (showGroupSheet) {
        GroupPickerSheet(
            groupsWithCounts = groupsWithCounts,
            selectedGroup = draft.groupName.ifBlank { "默认分组" },
            onSelectGroup = { draft = draft.copy(groupName = it) },
            onDismiss = { showGroupSheet = false }
        )
    }

    if (showSearchEngineSheet) {
        SearchEnginePickerSheet(
            selectedEngine = draft.searchEngine,
            onSelect = { draft = draft.copy(searchEngine = it) },
            onDismiss = { showSearchEngineSheet = false }
        )
    }

    if (showTimezoneSheet) {
        TimezonePickerSheet(
            selectedTimezoneId = draft.fingerprint.timezoneId,
            onSelect = { tzId ->
                draft = draft.copy(fingerprint = draft.fingerprint.copy(timezoneId = tzId))
            },
            onDismiss = { showTimezoneSheet = false }
        )
    }

    if (showBrowserLangSheet) {
        BrowserLanguagePickerSheet(
            initialLanguages = draft.fingerprint.languages,
            onConfirm = { normalized ->
                draft = draft.copy(fingerprint = draft.fingerprint.copy(languages = normalized))
            },
            onDismiss = { showBrowserLangSheet = false }
        )
    }

    if (showDisplayLangSheet) {
        DisplayLanguagePickerSheet(
            selectedCode = draft.fingerprint.displayLanguage,
            onSelect = { code ->
                draft = draft.copy(fingerprint = draft.fingerprint.copy(displayLanguage = code))
            },
            onRestoreFollowIp = {
                draft = draft.copy(
                    fingerprint = draft.fingerprint.copy(displayLanguageMode = DisplayLanguageMode.FOLLOW_IP)
                )
            },
            onDismiss = { showDisplayLangSheet = false }
        )
    }

    if (showBookmarkSheet) {
        BookmarkManagerSheet(
            profileBookmarks = draft.customBookmarks,
            globalBookmarks = globalBookmarks,
            bookmarksEnabled = draft.preferences.enableBookmarks,
            allowEditGlobal = true,
            onUpdateProfileBookmarks = { updated ->
                draft = draft.copy(customBookmarks = updated)
            },
            onUpdateGlobalBookmarks = { updated ->
                repository.saveGlobalBookmarks(updated)
            },
            onDismiss = { showBookmarkSheet = false }
        )
    }
}

/**
 * RoxyBrowser-style collapsible summary card framed with Vertex `+` architectural crosshairs.
 */
@Composable
private fun RoxySummaryCard(
    draft: BrowserProfile,
    proxyNodes: List<ProxyNode>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onRandomize: () -> Unit
) {
    val fp = draft.fingerprint
    val b = draft.proxyBinding
    val isNative = DeviceTemplates.isFirefoxNativeConsistent(fp)
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "summaryChevron"
    )
    val poolCc = if (b.mode == ProxyBindingMode.POOL_NODE) {
        proxyNodes.find { it.id == b.poolNodeId }?.let { resolveProxyNodeVisual(it).countryCode }
    } else null
    val proxyLabel = when (b.mode) {
        ProxyBindingMode.DIRECT -> "直连"
        ProxyBindingMode.MANUAL -> b.host.ifBlank { "自定义代理" }
        ProxyBindingMode.POOL_NODE -> if (poolCc != null) "$poolCc 已有代理" else "已有代理"
        else -> b.host.ifBlank { "代理" }
    }

    SwissCard(
        shape = RoundedCornerShape(14.dp),
        containerColor = if (expanded) Alabaster else PaperWhite,
        showCrosshairs = true
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    DiamondDot(
                        color = if (isNative) DiamondEmerald else DiamondAmber,
                        size = 6.dp
                    )
                    val shieldLabel = when {
                        isNative && fp.zeroJsHookMode -> "纯净零Hook"
                        isNative -> "全绿防护"
                        else -> "跨内核"
                    }
                    Text(
                        text = "${fp.deviceModel} | $proxyLabel | $shieldLabel",
                        color = InkPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = AppIcons.KeyboardArrowDown,
                    contentDescription = "展开概要",
                    tint = InkTertiary,
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = chevronRotation }
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .padding(bottom = 13.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InsetDivider(startIndent = 0.dp)
                    Spacer(Modifier.height(2.dp))
                    SummaryPairRow("内核", "Firefox ${DeviceTemplates.FIREFOX_MAJOR_VERSION}", "系统", "${fp.osType.label} ${fp.osVersion}")
                    val tzLabel = if (fp.timezoneMode == AutoOrCustomMode.FOLLOW_IP) "随IP" else fp.timezoneId.substringAfter("/")
                    val langLabel = fp.languages.firstOrNull() ?: "en-US"
                    SummaryPairRow("本地化", "$tzLabel · $langLabel", "WebRTC", fp.webRtcMode.label.take(2))
                    val gpuSummary = when (fp.webglMetadataMode) {
                        WebGlMetaMode.REAL -> "真机GPU"
                        WebGlMetaMode.DISABLED -> "已禁用"
                        WebGlMetaMode.CUSTOM -> fp.webglRenderer.take(12)
                    }
                    val canvasGlSummary = if (fp.zeroJsHookMode) "原生防关联" else "${fp.canvasMode.label.take(2)} · ${fp.webglImageMode.label.take(2)}"
                    SummaryPairRow("GPU", gpuSummary, "Canvas/GL", canvasGlSummary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Seed", color = InkTertiary, fontSize = 12.sp)
                            Text(
                                "#${fp.seed.toString().takeLast(6)}",
                                color = InkPrimary,
                                fontFamily = AtelierMonoFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onRandomize)
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Icon(AppIcons.Refresh, contentDescription = null, tint = VertexSky, modifier = Modifier.size(13.dp))
                                Text("一键随机", color = VertexSky, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryPairRow(
    k1: String,
    v1: String,
    k2: String,
    v2: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(k1, color = InkTertiary, fontSize = 12.sp)
            Text(v1, color = InkPrimary, fontFamily = AtelierMonoFamily, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(k2, color = InkTertiary, fontSize = 12.sp)
            Text(v2, color = InkPrimary, fontFamily = AtelierMonoFamily, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun TierDotSubtitle(
    dotColor: Color,
    textColor: Color,
    text: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        DiamondDot(color = dotColor, size = 4.5.dp)
        Text(
            text = text,
            color = textColor,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
