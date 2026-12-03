package com.phonebrowser.app.browser

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonebrowser.app.PhoneBrowserApp
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.IpCollisionConflict
import com.phonebrowser.app.data.model.ProxyBindingMode
import com.phonebrowser.app.data.model.SwitchProgressState
import com.phonebrowser.app.data.model.SwitchStep
import com.phonebrowser.app.data.model.WorkspaceContainerState
import com.phonebrowser.app.ui.components.AtelierMotion
import com.phonebrowser.app.ui.components.CountryFlagBadge
import com.phonebrowser.app.ui.components.CrosshairFrame
import com.phonebrowser.app.ui.components.DiamondDot
import com.phonebrowser.app.ui.components.IpCollisionBlockSheet
import com.phonebrowser.app.ui.components.SwissCard
import com.phonebrowser.app.ui.components.VertexPrimaryButton
import com.phonebrowser.app.ui.components.VertexSecondaryButton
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
import com.phonebrowser.app.ui.theme.PhoneBrowserTheme
import com.phonebrowser.app.ui.theme.SwissLine
import com.phonebrowser.app.ui.theme.SwissLineSoft
import com.phonebrowser.app.ui.theme.VertexSky
import com.phonebrowser.app.ui.theme.VertexSkySoft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Main-process foreground hot-relay transition host (Screens 3, 4 & 6).
 *
 * Lives in the main process (NO `android:process`) so it can safely coordinate
 * [BrowserSlotManager.switchToProfile] without violating Red Line #1 AND reliably
 * launch the fresh [BrowserSlot0Activity] from foreground on Android 14–16 (no BAL block).
 */
class ContainerSwitchActivity : ComponentActivity() {

    private var targetProfileId by mutableStateOf("")
    private var overrideUrl by mutableStateOf("")
    private var forceCloseConflictId by mutableStateOf("")
    private var fromBrowser by mutableStateOf(true)
    private var switchAttemptNonce by mutableIntStateOf(0)

    private var isSwitching by mutableStateOf(true)
    private var progressState by mutableStateOf(SwitchProgressState(step = SwitchStep.PRECHECKING))
    private var fromIpDisplay by mutableStateOf("")
    private var targetIpDisplay by mutableStateOf("")
    private var blockedConflict by mutableStateOf<IpCollisionConflict?>(null)
    private var errorMessage by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0, ALABASTER_BG_COLOR)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0, ALABASTER_BG_COLOR)
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT
            )
        )

        readIntentExtras(intent)
        if (targetProfileId.isBlank()) {
            finishCleanly()
            return
        }

        setContent {
            PhoneBrowserTheme {
                ContainerSwitchContent()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!isSwitching) {
            readIntentExtras(intent)
            if (targetProfileId.isBlank()) {
                finishCleanly()
            } else {
                blockedConflict = null
                errorMessage = null
                switchAttemptNonce += 1
            }
        }
    }

    private fun readIntentExtras(src: Intent?) {
        targetProfileId = src?.getStringExtra(EXTRA_TARGET_PROFILE_ID).orEmpty()
        overrideUrl = src?.getStringExtra(EXTRA_OVERRIDE_URL).orEmpty()
        forceCloseConflictId = src?.getStringExtra(EXTRA_FORCE_CLOSE_CONFLICT_ID).orEmpty()
        fromBrowser = src?.getBooleanExtra(EXTRA_FROM_BROWSER, true) ?: true
    }

    private fun finishCleanly() {
        runCatching { finishAndRemoveTask() }.onFailure { finish() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0, ALABASTER_BG_COLOR)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    private fun returnToCallerCleanly() {
        if (fromBrowser) {
            val app = PhoneBrowserApp.instance
            val stillHasActive = app.slotManager.slots.value.any { it.profileId != null }
            if (stillHasActive) {
                runCatching {
                    val backIntent = Intent(this, BrowserSlot0Activity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                    }
                    startActivity(backIntent)
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        @Suppress("DEPRECATION")
                        overridePendingTransition(0, 0)
                    }
                }
            }
        }
        finishCleanly()
    }

    private fun resolveProxyTypeLabel(profile: BrowserProfile, canRotate: Boolean): String = when (profile.proxyBinding.mode) {
        ProxyBindingMode.DIRECT -> "直连"
        ProxyBindingMode.DYNAMIC_TEMPLATE,
        ProxyBindingMode.DYNAMIC_API_POOL -> "动态住宅"
        ProxyBindingMode.MANUAL,
        ProxyBindingMode.POOL_NODE -> if (canRotate) "动态住宅" else "静态节点"
    }

    @Composable
    private fun ContainerSwitchContent() {
        val app = PhoneBrowserApp.instance

        BackHandler(enabled = isSwitching) {
            // Protect active hot-relay transition from partial cancellation
        }
        BackHandler(enabled = !isSwitching && blockedConflict == null) {
            returnToCallerCleanly()
        }

        LaunchedEffect(targetProfileId, forceCloseConflictId, switchAttemptNonce) {
            if (targetProfileId.isBlank()) {
                finishCleanly()
                return@LaunchedEffect
            }

            isSwitching = true
            blockedConflict = null
            errorMessage = null

            val targetProfile = app.repository.getProfile(targetProfileId)
            if (targetProfile == null) {
                isSwitching = false
                errorMessage = "目标容器不存在或已被删除"
                return@LaunchedEffect
            }

            val currentActive = app.slotManager.workspace.value
                .firstOrNull { it.state == WorkspaceContainerState.ACTIVE }
            val fromProfile = currentActive?.profileId?.let { app.repository.getProfile(it) }

            val initialFromId = currentActive?.profileId.orEmpty()
            val initialFromName = currentActive?.profileName
                ?: fromProfile?.name.orEmpty()
            val initialFromCc = currentActive?.lockedCountryCode
                ?.ifBlank { fromProfile?.proxyBinding?.lastExitIp?.countryCode.orEmpty() }
                .orEmpty()
            fromIpDisplay = currentActive?.lockedExitIp
                ?.ifBlank { fromProfile?.proxyBinding?.lastExitIp?.ip.orEmpty() }
                ?.ifBlank { if (fromProfile?.proxyBinding?.mode == ProxyBindingMode.DIRECT) "直连出口" else "" }
                .orEmpty()

            val targetInitialExit = targetProfile.proxyBinding.lastExitIp?.takeIf { it.isSuccess }
            targetIpDisplay = targetInitialExit?.ip.orEmpty()
                .ifBlank { if (targetProfile.proxyBinding.mode == ProxyBindingMode.DIRECT) "直连出口" else "预检中..." }

            progressState = SwitchProgressState(
                step = SwitchStep.PRECHECKING,
                fromProfileId = initialFromId,
                fromProfileName = initialFromName,
                fromCountryCode = initialFromCc,
                toProfileId = targetProfile.id,
                toProfileName = targetProfile.name,
                toCountryCode = targetInitialExit?.countryCode.orEmpty()
            )

            val result = withContext(Dispatchers.IO) {
                app.slotManager.switchToProfile(
                    callerContext = this@ContainerSwitchActivity,
                    profile = targetProfile,
                    overrideUrl = overrideUrl.takeIf { it.isNotBlank() },
                    forceCloseConflictProfileId = forceCloseConflictId.takeIf { it.isNotBlank() },
                    onProgress = { state ->
                        val refreshedIp = state.conflict?.collisionIp?.takeIf { it.isNotBlank() }
                            ?: app.repository.getProfile(targetProfile.id)
                                ?.proxyBinding?.lastExitIp
                                ?.takeIf { it.isSuccess }
                                ?.ip
                                ?.takeIf { it.isNotBlank() }
                        runOnUiThread {
                            progressState = state
                            if (!refreshedIp.isNullOrBlank()) {
                                targetIpDisplay = refreshedIp
                            }
                        }
                    }
                )
            }

            result.fold(
                onSuccess = {
                    isSwitching = false
                    finishCleanly()
                },
                onFailure = { err ->
                    isSwitching = false
                    if (err is IpCollisionException) {
                        blockedConflict = err.conflict
                    } else {
                        errorMessage = err.message ?: "切换容器失败"
                    }
                }
            )
        }

        val stepIndex = when (progressState.step) {
            SwitchStep.PRECHECKING, SwitchStep.BLOCKED, SwitchStep.FAILED -> 1
            SwitchStep.SUSPENDING_CURRENT -> 2
            SwitchStep.LAUNCHING_TARGET, SwitchStep.COMPLETED -> 3
        }
        val targetProgress = when (progressState.step) {
            SwitchStep.PRECHECKING -> 0.30f
            SwitchStep.SUSPENDING_CURRENT -> 0.66f
            SwitchStep.LAUNCHING_TARGET -> 0.94f
            SwitchStep.COMPLETED -> 1.0f
            SwitchStep.BLOCKED, SwitchStep.FAILED -> 0.30f
        }
        val animatedProgress by animateFloatAsState(
            targetValue = targetProgress,
            animationSpec = AtelierMotion.SheetSpring,
            label = "relayProgress"
        )
        val footerHint = when (progressState.step) {
            SwitchStep.PRECHECKING -> "预检防关联 · 约 2 秒"
            SwitchStep.SUSPENDING_CURRENT -> "隔离切换中 · 约 2 秒"
            SwitchStep.LAUNCHING_TARGET, SwitchStep.COMPLETED -> "即将进入目标容器"
            SwitchStep.BLOCKED -> "已拦截同 IP 关联"
            SwitchStep.FAILED -> "当前容器运行不受影响"
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Alabaster)
        ) {
            // Subtle architectural Swiss grid backdrop
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stepPx = 28.dp.toPx()
                val stroke = 0.8.dp.toPx()
                val gridColor = Color(0x07171717)
                var x = 0f
                while (x <= size.width) {
                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), stroke)
                    x += stepPx
                }
                var y = 0f
                while (y <= size.height) {
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), stroke)
                    y += stepPx
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Kicker Pill
                Surface(
                    color = PaperWhite,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, SwissLine),
                    shadowElevation = 1.dp,
                    modifier = Modifier.padding(top = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        DiamondDot(
                            color = if (errorMessage != null) DiamondRose else InkPrimary,
                            size = 5.5.dp
                        )
                        Text(
                            text = "独立进程热接力",
                            color = InkPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }

                // Center Crosshair Transition Card (or Failure Card)
                if (errorMessage != null) {
                    RelayFailureCard(
                        errorMessage = errorMessage.orEmpty(),
                        returnLabel = if (fromBrowser) "返回当前容器" else "返回",
                        onRetry = {
                            errorMessage = null
                            switchAttemptNonce += 1
                        },
                        onReturn = { returnToCallerCleanly() }
                    )
                } else {
                    CrosshairFrame(modifier = Modifier.fillMaxWidth()) {
                        SwissCard(
                            shape = RoundedCornerShape(20.dp),
                            containerColor = PaperWhite,
                            borderColor = SwissLine,
                            shadowElevation = 3.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                // Dual-flag handoff header
                                val hasFromNode = progressState.fromProfileId.isNotBlank() &&
                                    progressState.fromProfileId != progressState.toProfileId
                                if (hasFromNode) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        // Source container node
                                        HandoffContainerNode(
                                            countryCode = progressState.fromCountryCode.ifBlank { null },
                                            name = progressState.fromProfileName.ifBlank { "当前容器" },
                                            roleLabel = if (stepIndex >= 2) "已挂起" else "挂起中",
                                            ipDisplay = fromIpDisplay,
                                            isTarget = false,
                                            muted = stepIndex >= 2,
                                            focusRing = false,
                                            modifier = Modifier.weight(1f)
                                        )

                                        // Center animated bridge + STEP X/3
                                        HandoffBridge(
                                            stepIndex = stepIndex,
                                            modifier = Modifier.padding(top = 14.dp, start = 4.dp, end = 4.dp)
                                        )

                                        // Target container node
                                        HandoffContainerNode(
                                            countryCode = progressState.toCountryCode.ifBlank { null },
                                            name = progressState.toProfileName.ifBlank { "目标容器" },
                                            roleLabel = "目标容器",
                                            ipDisplay = targetIpDisplay,
                                            isTarget = true,
                                            muted = false,
                                            focusRing = stepIndex >= 2,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                } else {
                                    // Cold open with no active source container
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        HandoffContainerNode(
                                            countryCode = progressState.toCountryCode.ifBlank { null },
                                            name = progressState.toProfileName.ifBlank { "目标容器" },
                                            roleLabel = "目标容器",
                                            ipDisplay = targetIpDisplay,
                                            isTarget = true,
                                            muted = false,
                                            focusRing = stepIndex >= 2,
                                            modifier = Modifier.fillMaxWidth(0.7f)
                                        )
                                        Text(
                                            text = "STEP $stepIndex/3",
                                            color = InkTertiary,
                                            fontFamily = AtelierMonoFamily,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }

                                HorizontalDivider(thickness = 0.8.dp, color = SwissLineSoft)

                                // 3 Progress Steps
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    RelayStepRow(
                                        label = "预检目标代理与IP",
                                        state = when {
                                            progressState.step == SwitchStep.BLOCKED -> RelayStepVisualState.BLOCKED
                                            stepIndex > 1 -> RelayStepVisualState.DONE
                                            stepIndex == 1 -> RelayStepVisualState.RUNNING
                                            else -> RelayStepVisualState.WAITING
                                        },
                                        doneText = "已通过",
                                        runningText = "检测中",
                                        waitingText = "待执行",
                                        blockedText = "已阻断"
                                    )
                                    RelayStepRow(
                                        label = "保存会话并清场子进程",
                                        state = when {
                                            stepIndex > 2 -> RelayStepVisualState.DONE
                                            stepIndex == 2 -> RelayStepVisualState.RUNNING
                                            else -> RelayStepVisualState.WAITING
                                        },
                                        doneText = "已清场",
                                        runningText = "执行中",
                                        waitingText = "待执行"
                                    )
                                    RelayStepRow(
                                        label = "启动独立指纹引擎",
                                        state = when {
                                            progressState.step == SwitchStep.COMPLETED -> RelayStepVisualState.DONE
                                            stepIndex == 3 -> RelayStepVisualState.RUNNING
                                            else -> RelayStepVisualState.WAITING
                                        },
                                        doneText = "已就绪",
                                        runningText = "拉起中",
                                        waitingText = "待执行"
                                    )
                                }

                                // Thin Charcoal Progress Hairline
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(CircleShape)
                                        .background(SwissLineSoft)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(animatedProgress.coerceIn(0.08f, 1f))
                                            .height(3.dp)
                                            .clip(CircleShape)
                                            .background(InkPrimary)
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Footer Hint
                Row(
                    modifier = Modifier.padding(bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DiamondDot(color = InkTertiary, size = 5.dp)
                    Text(
                        text = footerHint,
                        color = InkTertiary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }

            // Screen 4: Shared Exact-IP Collision Hard-Block Bottom Sheet
            blockedConflict?.let { conflict ->
                val targetProf = remember(conflict.targetProfileId) {
                    app.repository.getProfile(conflict.targetProfileId)
                }
                val targetCanRotate = remember(targetProf) {
                    targetProf?.let { app.proxyManager.canRotateProfileIp(it) } ?: false
                }
                val targetProxyLabel = targetProf?.let { resolveProxyTypeLabel(it, targetCanRotate) } ?: "目标容器"
                val peerTabCount = remember(conflict.conflictingProfileId) {
                    app.slotManager.getProfileTabCount(conflict.conflictingProfileId).coerceAtLeast(1)
                }

                IpCollisionBlockSheet(
                    conflict = conflict,
                    targetProxyLabel = targetProxyLabel,
                    conflictingTabCount = peerTabCount,
                    reassuranceText = "当前容器运行不受影响",
                    secondaryButtonText = if (fromBrowser) "返回当前容器" else "暂不开启",
                    onForceCloseAndSwitch = {
                        val conflictId = conflict.conflictingProfileId
                        blockedConflict = null
                        errorMessage = null
                        forceCloseConflictId = conflictId
                        switchAttemptNonce += 1
                    },
                    onReturnToCurrent = {
                        blockedConflict = null
                        returnToCallerCleanly()
                    }
                )
            }
        }
    }

    companion object {
        private const val ALABASTER_BG_COLOR = 0xFFFAFAFA.toInt()
        const val EXTRA_TARGET_PROFILE_ID = "extra_target_profile_id"
        const val EXTRA_OVERRIDE_URL = "extra_override_url"
        const val EXTRA_FORCE_CLOSE_CONFLICT_ID = "extra_force_close_conflict_id"
        const val EXTRA_FROM_BROWSER = "extra_from_browser"
    }
}

private enum class RelayStepVisualState {
    WAITING,
    RUNNING,
    DONE,
    BLOCKED
}

@Composable
private fun HandoffContainerNode(
    countryCode: String?,
    name: String,
    roleLabel: String,
    ipDisplay: String,
    isTarget: Boolean,
    muted: Boolean,
    focusRing: Boolean,
    modifier: Modifier = Modifier
) {
    val nodeAlpha by animateFloatAsState(
        targetValue = if (muted) 0.72f else 1f,
        animationSpec = tween(220),
        label = "handoffNodeAlpha"
    )
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .then(
                    if (focusRing) {
                        Modifier
                            .border(4.dp, Color(0x0F171717), RoundedCornerShape(18.dp))
                            .padding(3.dp)
                            .border(1.5.dp, InkPrimary, RoundedCornerShape(15.dp))
                    } else {
                        Modifier.padding(3.dp)
                    }
                )
                .alpha(nodeAlpha)
        ) {
            CountryFlagBadge(
                countryCode = countryCode,
                statusColor = if (isTarget) DiamondEmerald else VertexSky,
                size = 50.dp
            )
        }

        Text(
            text = name,
            color = if (muted) InkSecondary else InkPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )

        Surface(
            color = if (isTarget) DiamondEmeraldSoft else VertexSkySoft,
            shape = CircleShape
        ) {
            Text(
                text = roleLabel,
                color = if (isTarget) DiamondEmeraldText else VertexSky,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.5.dp)
            )
        }

        if (ipDisplay.isNotBlank()) {
            Text(
                text = ipDisplay,
                color = InkTertiary,
                fontFamily = AtelierMonoFamily,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun HandoffBridge(
    stepIndex: Int,
    modifier: Modifier = Modifier
) {
    val leftDone = stepIndex >= 2
    val rightDone = stepIndex >= 3

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            BridgeSegment(solid = leftDone)
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Alabaster)
                    .border(1.dp, SwissLine, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.ArrowForward,
                    contentDescription = null,
                    tint = InkPrimary,
                    modifier = Modifier.size(13.dp)
                )
            }
            BridgeSegment(solid = rightDone)
        }

        Text(
            text = "STEP $stepIndex/3",
            color = InkTertiary,
            fontFamily = AtelierMonoFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun BridgeSegment(solid: Boolean) {
    Canvas(modifier = Modifier.width(18.dp).height(2.dp)) {
        val cy = size.height / 2f
        if (solid) {
            drawLine(
                color = InkPrimary,
                start = Offset(0f, cy),
                end = Offset(size.width, cy),
                strokeWidth = 1.6.dp.toPx()
            )
        } else {
            drawLine(
                color = Color(0xFFD0D0CC),
                start = Offset(0f, cy),
                end = Offset(size.width, cy),
                strokeWidth = 1.4.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            )
        }
    }
}

@Composable
private fun RelayStepRow(
    label: String,
    state: RelayStepVisualState,
    doneText: String,
    runningText: String,
    waitingText: String,
    blockedText: String = "已阻断"
) {
    val bg by animateColorAsState(
        targetValue = when (state) {
            RelayStepVisualState.RUNNING -> Alabaster
            RelayStepVisualState.BLOCKED -> DiamondRoseSoft
            else -> Color.Transparent
        },
        animationSpec = tween(180),
        label = "stepRowBg"
    )
    val border by animateColorAsState(
        targetValue = when (state) {
            RelayStepVisualState.RUNNING -> SwissLine
            RelayStepVisualState.BLOCKED -> DiamondRoseBorder
            else -> Color.Transparent
        },
        animationSpec = tween(180),
        label = "stepRowBorder"
    )
    val labelColor by animateColorAsState(
        targetValue = when (state) {
            RelayStepVisualState.RUNNING -> InkPrimary
            RelayStepVisualState.DONE -> InkPrimary
            RelayStepVisualState.BLOCKED -> DiamondRose
            RelayStepVisualState.WAITING -> InkTertiary
        },
        animationSpec = tween(180),
        label = "stepLabelColor"
    )
    val stateText = when (state) {
        RelayStepVisualState.DONE -> doneText
        RelayStepVisualState.RUNNING -> runningText
        RelayStepVisualState.BLOCKED -> blockedText
        RelayStepVisualState.WAITING -> waitingText
    }
    val stateColor = when (state) {
        RelayStepVisualState.DONE -> DiamondEmeraldText
        RelayStepVisualState.RUNNING -> VertexSky
        RelayStepVisualState.BLOCKED -> DiamondRose
        RelayStepVisualState.WAITING -> InkTertiary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when (state) {
            RelayStepVisualState.DONE -> {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(DiamondEmeraldSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.Check,
                        contentDescription = null,
                        tint = DiamondEmeraldText,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            RelayStepVisualState.RUNNING -> {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(VertexSkySoft),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = VertexSky,
                        strokeWidth = 1.8.dp,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            RelayStepVisualState.BLOCKED -> {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(PaperWhite)
                        .border(1.dp, DiamondRoseBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.ErrorOutline,
                        contentDescription = null,
                        tint = DiamondRose,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            RelayStepVisualState.WAITING -> {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .border(1.dp, SwissLine, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFD4D4D4))
                    )
                }
            }
        }

        Text(
            text = label,
            color = labelColor,
            fontSize = 13.5.sp,
            fontWeight = if (state == RelayStepVisualState.RUNNING) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Text(
            text = stateText,
            color = stateColor,
            fontSize = 12.sp,
            fontWeight = if (state == RelayStepVisualState.WAITING) FontWeight.Normal else FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun RelayFailureCard(
    errorMessage: String,
    returnLabel: String,
    onRetry: () -> Unit,
    onReturn: () -> Unit
) {
    CrosshairFrame(
        modifier = Modifier.fillMaxWidth(),
        tickColor = Color(0xFFF4A5B5)
    ) {
        SwissCard(
            shape = RoundedCornerShape(20.dp),
            containerColor = PaperWhite,
            borderColor = DiamondRoseBorder,
            shadowElevation = 3.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(DiamondRoseSoft)
                        .border(1.dp, DiamondRoseBorder, RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.ErrorOutline,
                        contentDescription = null,
                        tint = DiamondRose,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Text(
                    text = "切换未完成",
                    fontFamily = AtelierSerifFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = InkPrimary
                )

                Text(
                    text = errorMessage,
                    color = InkSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Alabaster)
                        .border(1.dp, SwissLine, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    DiamondDot(color = DiamondEmerald, size = 5.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "当前容器运行不受影响",
                        color = InkSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VertexPrimaryButton(
                        text = returnLabel,
                        onClick = onReturn,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    VertexSecondaryButton(
                        text = "重试切换",
                        onClick = onRetry,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(vertical = 11.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
