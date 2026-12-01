package com.phonebrowser.app.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonebrowser.app.data.storage.ProfileRepository
import com.phonebrowser.app.proxy.ChainedCheckState
import com.phonebrowser.app.proxy.ProxyPrerequisiteMonitor
import com.phonebrowser.app.proxy.ProxyPrerequisiteState
import com.phonebrowser.app.proxy.VpnCheckState
import com.phonebrowser.app.ui.theme.Alabaster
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
import com.phonebrowser.app.ui.theme.SwissLine
import com.phonebrowser.app.ui.theme.VertexSky
import com.phonebrowser.app.ui.theme.VertexSkySoft
import kotlinx.coroutines.launch

/**
 * Single-line Atelier Vertex alert strip shown when the phone proxy prerequisite is not met.
 */
@Composable
fun ProxyPrerequisiteAlertStrip(
    state: ProxyPrerequisiteState,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.isSatisfied || state.isChecking) return

    val actionLabel = when {
        state.canOneTapEnableChained -> "一键开启 ›"
        state.canOneTapDisableChainedForVpn -> "改用 VPN ›"
        else -> "去处理 ›"
    }

    Surface(
        color = DiamondRoseSoft,
        shape = RoundedCornerShape(11.dp),
        border = BorderStroke(1.dp, DiamondRoseBorder),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .clickable(onClick = onActionClick)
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
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            ) {
                DiamondDot(color = DiamondRose, size = 6.dp)
                Text(
                    text = state.alertStripText,
                    color = DiamondRose,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = actionLabel,
                color = DiamondRose,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

/**
 * Atelier Vertex bottom sheet displaying live System VPN + Chained Relay Proxy prerequisite status.
 * Used both as an inspection/quick-fix sheet and as a launch pre-flight gate.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProxyPrerequisiteSheet(
    repository: ProfileRepository,
    prerequisiteMonitor: ProxyPrerequisiteMonitor,
    launchProfileName: String? = null,
    onDismiss: () -> Unit,
    onOpenPreProxySettings: (() -> Unit)? = null,
    onContinueLaunch: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by prerequisiteMonitor.state.collectAsState()
    val preProxyUrl by repository.preProxyUrl.collectAsState()
    var working by remember { mutableStateOf(false) }

    val isLaunchGate = launchProfileName != null && onContinueLaunch != null

    VertexBottomSheetContainer(
        title = "代理前置检测",
        countBadge = state.shortBadgeText,
        headerSubtitle = state.shortSubtitle,
        onDismiss = onDismiss
    ) { dismissAnimated ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Diagnosis summary card
            val summaryBg = when {
                state.isChecking -> VertexSkySoft
                state.isSatisfied -> DiamondEmeraldSoft
                else -> DiamondRoseSoft
            }
            val summaryBorder = when {
                state.isChecking -> Color(0x282563EB)
                state.isSatisfied -> Color(0x3310B981)
                else -> DiamondRoseBorder
            }
            val summaryDot = when {
                state.isChecking -> VertexSky
                state.isSatisfied -> DiamondEmerald
                else -> DiamondRose
            }
            val summaryTextColor = when {
                state.isChecking -> VertexSky
                state.isSatisfied -> DiamondEmeraldText
                else -> DiamondRose
            }

            Surface(
                color = summaryBg,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, summaryBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DiamondDot(
                        color = summaryDot,
                        size = 6.dp,
                        modifier = Modifier.padding(top = 5.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        if (isLaunchGate && !state.isSatisfied) {
                            Text(
                                text = "启动「$launchProfileName」前需开启手机代理",
                                color = summaryTextColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = state.detailMessage,
                            color = summaryTextColor,
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp
                        )
                    }
                }
            }

            // Two-path verification checklist (VPN + Chained Proxy)
            SwissCard(shape = RoundedCornerShape(15.dp)) {
                // Path 1: System VPN
                val (vpnBadge, vpnBg, vpnFg, vpnDot) = when (state.vpnState) {
                    VpnCheckState.ACTIVE -> Quad("已开启", DiamondEmeraldSoft, DiamondEmeraldText, DiamondEmerald)
                    VpnCheckState.SYSTEM_TUNNEL -> Quad("已隧道", DiamondEmeraldSoft, DiamondEmeraldText, DiamondEmerald)
                    VpnCheckState.BYPASSED -> Quad("已绕过", DiamondAmberSoft, DiamondAmberText, DiamondAmber)
                    VpnCheckState.INACTIVE -> Quad("未开启", Alabaster, InkTertiary, InkTertiary)
                }
                PrerequisitePathRow(
                    title = "系统 VPN",
                    subtitle = "全局或分应用代理",
                    badgeText = vpnBadge,
                    badgeBg = vpnBg,
                    badgeFg = vpnFg,
                    dotColor = vpnDot
                )

                InsetDivider()

                // Path 2: Chained Relay Proxy
                val displayRelay = state.chainedUrl.ifBlank {
                    preProxyUrl.ifBlank { ProfileRepository.DEFAULT_PRE_PROXY_URL }
                }
                val (chainedBadge, chainedBg, chainedFg, chainedDot) = when (state.chainedState) {
                    ChainedCheckState.CONNECTED -> {
                        val txt = if (state.chainedLatencyMs > 0) "已连通 ${state.chainedLatencyMs}ms" else "已连通"
                        Quad(txt, DiamondEmeraldSoft, DiamondEmeraldText, DiamondEmerald)
                    }
                    ChainedCheckState.DETECTED_OFF -> Quad("可启用", VertexSkySoft, VertexSky, VertexSky)
                    ChainedCheckState.INVALID_URL -> Quad("格式错", DiamondRoseSoft, DiamondRose, DiamondRose)
                    ChainedCheckState.UNREACHABLE -> Quad("不可达", DiamondRoseSoft, DiamondRose, DiamondRose)
                    ChainedCheckState.DISABLED -> Quad("未开启", Alabaster, InkTertiary, InkTertiary)
                }
                PrerequisitePathRow(
                    title = "链式代理",
                    subtitle = displayRelay,
                    subtitleMonospace = true,
                    badgeText = chainedBadge,
                    badgeBg = chainedBg,
                    badgeFg = chainedFg,
                    dotColor = chainedDot
                )
            }

            // Smart 1-tap primary action when applicable
            when {
                state.canOneTapEnableChained -> {
                    VertexPrimaryButton(
                        text = if (isLaunchGate) "开启链式并启动" else "一键开启链式代理",
                        loading = working,
                        onClick = {
                            scope.launch {
                                working = true
                                val targetUrl = preProxyUrl.ifBlank { ProfileRepository.DEFAULT_PRE_PROXY_URL }
                                repository.updatePreProxySettings(true, targetUrl)
                                val next = prerequisiteMonitor.checkNow(showCheckingIndicator = true)
                                working = false
                                if (next.isSatisfied) {
                                    Toast.makeText(context, "链式代理已连通", Toast.LENGTH_SHORT).show()
                                    if (isLaunchGate) {
                                        dismissAnimated { onContinueLaunch.invoke() }
                                    }
                                } else {
                                    Toast.makeText(context, next.shortSubtitle, Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 11.dp)
                    )
                }
                state.canOneTapDisableChainedForVpn -> {
                    VertexPrimaryButton(
                        text = if (isLaunchGate) "关闭链式改用 VPN" else "关闭链式代理",
                        loading = working,
                        onClick = {
                            scope.launch {
                                working = true
                                repository.updatePreProxySettings(false, preProxyUrl)
                                val next = prerequisiteMonitor.checkNow(showCheckingIndicator = true)
                                working = false
                                if (next.isSatisfied) {
                                    Toast.makeText(context, "已切回系统 VPN", Toast.LENGTH_SHORT).show()
                                    if (isLaunchGate) {
                                        dismissAnimated { onContinueLaunch.invoke() }
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 11.dp)
                    )
                }
                state.isSatisfied && isLaunchGate -> {
                    VertexPrimaryButton(
                        text = "前置已通过，立即启动",
                        onClick = { dismissAnimated { onContinueLaunch.invoke() } },
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 11.dp)
                    )
                }
            }

            // Secondary row: Re-check + Go to Pre-Proxy config
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val hasPrimaryAbove = state.canOneTapEnableChained ||
                    state.canOneTapDisableChainedForVpn ||
                    (state.isSatisfied && isLaunchGate)

                if (hasPrimaryAbove) {
                    VertexSoftSkyButton(
                        text = if (working || state.isChecking) "检测中..." else "重新检测",
                        loading = working || state.isChecking,
                        icon = Icons.Outlined.NetworkCheck,
                        onClick = {
                            scope.launch {
                                working = true
                                val next = prerequisiteMonitor.checkNow(showCheckingIndicator = true)
                                working = false
                                if (next.isSatisfied && isLaunchGate) {
                                    dismissAnimated { onContinueLaunch.invoke() }
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 10.dp)
                    )
                } else {
                    VertexPrimaryButton(
                        text = if (working || state.isChecking) "检测中..." else "重新检测",
                        loading = working || state.isChecking,
                        icon = Icons.Outlined.NetworkCheck,
                        onClick = {
                            scope.launch {
                                working = true
                                val next = prerequisiteMonitor.checkNow(showCheckingIndicator = true)
                                working = false
                                if (next.isSatisfied && isLaunchGate) {
                                    dismissAnimated { onContinueLaunch.invoke() }
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 10.dp)
                    )
                }

                if (onOpenPreProxySettings != null) {
                    VertexSecondaryButton(
                        text = "配置链式代理",
                        icon = Icons.Outlined.Settings,
                        onClick = { dismissAnimated { onOpenPreProxySettings() } },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 10.dp)
                    )
                }
            }

            if (isLaunchGate && !state.isSatisfied) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    TextButton(
                        onClick = { dismissAnimated { onContinueLaunch.invoke() } },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "忽略检测，仍然启动",
                            color = InkTertiary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}

@Composable
private fun PrerequisitePathRow(
    title: String,
    subtitle: String,
    badgeText: String,
    badgeBg: Color,
    badgeFg: Color,
    dotColor: Color,
    subtitleMonospace: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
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
                text = title,
                color = InkPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                color = InkTertiary,
                fontFamily = if (subtitleMonospace) AtelierMonoFamily else null,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Surface(
            color = badgeBg,
            shape = CircleShape,
            border = if (badgeBg == Alabaster) BorderStroke(1.dp, SwissLine) else null
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                DiamondDot(color = dotColor, size = 5.dp)
                Text(
                    text = badgeText,
                    color = badgeFg,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
