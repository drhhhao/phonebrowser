package com.phonebrowser.app.proxy

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.phonebrowser.app.data.model.ProxyProtocol
import com.phonebrowser.app.data.model.ResolvedProxyEndpoint
import java.io.IOException
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

enum class PrerequisiteStatus {
    CHECKING,
    READY_VPN,
    READY_CHAINED_PROXY,
    READY_VPN_AND_CHAINED,
    READY_SYSTEM_TUNNEL,
    FAILED_NO_NETWORK,
    FAILED_NO_PROXY,
    FAILED_RELAY_DETECTED_OFF,
    FAILED_VPN_BYPASSED,
    FAILED_CHAINED_INVALID,
    FAILED_CHAINED_UNREACHABLE,
    FAILED_CHAINED_CONFLICT_WITH_VPN
}

enum class VpnCheckState {
    ACTIVE,
    SYSTEM_TUNNEL,
    BYPASSED,
    INACTIVE
}

enum class ChainedCheckState {
    CONNECTED,
    DISABLED,
    DETECTED_OFF,
    INVALID_URL,
    UNREACHABLE
}

data class ProxyPrerequisiteState(
    val status: PrerequisiteStatus = PrerequisiteStatus.CHECKING,
    val vpnState: VpnCheckState = VpnCheckState.INACTIVE,
    val chainedState: ChainedCheckState = ChainedCheckState.DISABLED,
    val chainedUrl: String = "",
    val chainedPortLabel: String = "",
    val chainedLatencyMs: Long = -1L,
    val detailMessage: String = "正在检测代理前置条件",
    val checkedAt: Long = 0L
) {
    val isChecking: Boolean
        get() = status == PrerequisiteStatus.CHECKING

    val isSatisfied: Boolean
        get() = status == PrerequisiteStatus.READY_VPN ||
            status == PrerequisiteStatus.READY_CHAINED_PROXY ||
            status == PrerequisiteStatus.READY_VPN_AND_CHAINED ||
            status == PrerequisiteStatus.READY_SYSTEM_TUNNEL

    val canOneTapEnableChained: Boolean
        get() = status == PrerequisiteStatus.FAILED_RELAY_DETECTED_OFF

    val canOneTapDisableChainedForVpn: Boolean
        get() = status == PrerequisiteStatus.FAILED_CHAINED_CONFLICT_WITH_VPN

    /** Concise status pill label (2-4 chars for badges, short phrase for top bar). */
    val topBarPillText: String
        get() = when (status) {
            PrerequisiteStatus.CHECKING -> "检测代理中"
            PrerequisiteStatus.READY_VPN -> "前置就绪 · VPN"
            PrerequisiteStatus.READY_CHAINED_PROXY -> "前置就绪 · 链式"
            PrerequisiteStatus.READY_VPN_AND_CHAINED -> "前置就绪 · 双重"
            PrerequisiteStatus.READY_SYSTEM_TUNNEL -> "前置就绪 · 隧道"
            PrerequisiteStatus.FAILED_NO_NETWORK -> "网络未连接"
            PrerequisiteStatus.FAILED_RELAY_DETECTED_OFF -> "待启链式 · 点击"
            PrerequisiteStatus.FAILED_VPN_BYPASSED -> "VPN 已绕过"
            PrerequisiteStatus.FAILED_CHAINED_INVALID,
            PrerequisiteStatus.FAILED_CHAINED_UNREACHABLE,
            PrerequisiteStatus.FAILED_CHAINED_CONFLICT_WITH_VPN -> "链式异常 · 点击"
            PrerequisiteStatus.FAILED_NO_PROXY -> "未开代理 · 点击"
        }

    /** Short badge text (2-4 chars). */
    val shortBadgeText: String
        get() = when {
            isChecking -> "检测中"
            isSatisfied -> "已通过"
            else -> "未满足"
        }

    /** Compact single-line subtitle (<= 12 Chinese chars). */
    val shortSubtitle: String
        get() = when (status) {
            PrerequisiteStatus.CHECKING -> "正在检测网络状态"
            PrerequisiteStatus.READY_VPN -> "系统 VPN 已生效"
            PrerequisiteStatus.READY_CHAINED_PROXY ->
                if (chainedLatencyMs > 0) "链式代理可达 · ${chainedLatencyMs}ms" else "链式代理已连通"
            PrerequisiteStatus.READY_VPN_AND_CHAINED -> "VPN 与链式均已就绪"
            PrerequisiteStatus.READY_SYSTEM_TUNNEL -> "系统隧道代理已生效"
            PrerequisiteStatus.FAILED_NO_NETWORK -> "请检查手机网络连接"
            PrerequisiteStatus.FAILED_RELAY_DETECTED_OFF ->
                if (chainedPortLabel.isNotBlank()) "本机 $chainedPortLabel 在线可开启" else "本机中转在线可开启"
            PrerequisiteStatus.FAILED_VPN_BYPASSED -> "VPN 未代理本应用"
            PrerequisiteStatus.FAILED_CHAINED_INVALID -> "中转地址格式无效"
            PrerequisiteStatus.FAILED_CHAINED_UNREACHABLE -> "链式代理端口不可达"
            PrerequisiteStatus.FAILED_CHAINED_CONFLICT_WITH_VPN -> "链式异常，可改用 VPN"
            PrerequisiteStatus.FAILED_NO_PROXY -> "请开启 VPN 或链式代理"
        }

    /** Compact single-line alert message for ProfilesScreen / ProfileEditorScreen. */
    val alertStripText: String
        get() = when (status) {
            PrerequisiteStatus.FAILED_NO_NETWORK -> "手机未联网，无法连接落地 IP"
            PrerequisiteStatus.FAILED_RELAY_DETECTED_OFF ->
                if (chainedPortLabel.isNotBlank()) "检测到本机 $chainedPortLabel，可一键开启" else "检测到本机中转端口，可一键开启"
            PrerequisiteStatus.FAILED_VPN_BYPASSED -> "VPN 未代理本应用，请检查分流"
            PrerequisiteStatus.FAILED_CHAINED_INVALID -> "链式代理地址格式无效，请修正"
            PrerequisiteStatus.FAILED_CHAINED_UNREACHABLE -> "链式代理不可达，无法连落地 IP"
            PrerequisiteStatus.FAILED_CHAINED_CONFLICT_WITH_VPN -> "链式代理异常，可改用系统 VPN"
            PrerequisiteStatus.FAILED_NO_PROXY -> "未开启手机代理，无法连落地 IP"
            else -> detailMessage
        }
}

/**
 * Snapshot of OS network state abstracted so unit tests can evaluate every decision branch
 * deterministically without Android framework stubs.
 */
data class SystemNetworkSnapshot(
    val hasInternet: Boolean,
    val activeNetworkIsVpn: Boolean,
    val anySystemVpnPresent: Boolean,
    val hasTunnelInterface: Boolean
)

data class EndpointProbeResult(
    val reachable: Boolean,
    val latencyMs: Long = -1L,
    val error: String? = null
)

/**
 * Pure, testable evaluator verifying whether the device satisfies the proxy prerequisite
 * required to connect to overseas landing IPs (either System VPN or Chained Relay Proxy).
 */
class ProxyPrerequisiteChecker(
    private val chainedProxyProber: (ResolvedProxyEndpoint) -> EndpointProbeResult = ::defaultChainedProxyProbe,
    private val loopbackPortProber: (host: String, port: Int) -> Boolean = ::defaultLoopbackTcpProbe,
    private val directTunnelProber: () -> Boolean = ::defaultDirectOverseasProbe
) {

    fun evaluate(
        network: SystemNetworkSnapshot,
        preProxyEnabled: Boolean,
        preProxyUrl: String,
        nowMs: Long = System.currentTimeMillis()
    ): ProxyPrerequisiteState {
        val trimmedUrl = preProxyUrl.trim()
        val parsedNode = if (trimmedUrl.isNotBlank()) {
            ProxyParser.parseLine(trimmedUrl, ProxyProtocol.SOCKS5)
        } else {
            null
        }
        val parsedEndpoint = parsedNode?.toEndpoint()?.takeIf { it.isValid && !it.isDirect }
        val portLabel = parsedEndpoint?.let { ":${it.port}" }.orEmpty()

        // 1. Chained proxy is explicitly enabled -> UpstreamDialer WILL route landing IPs through it!
        //    Therefore it MUST be valid & reachable even if System VPN is also enabled.
        if (preProxyEnabled) {
            val vpnState = when {
                network.activeNetworkIsVpn -> VpnCheckState.ACTIVE
                network.anySystemVpnPresent -> VpnCheckState.BYPASSED
                else -> VpnCheckState.INACTIVE
            }

            if (parsedEndpoint == null) {
                return ProxyPrerequisiteState(
                    status = if (network.activeNetworkIsVpn) {
                        PrerequisiteStatus.FAILED_CHAINED_CONFLICT_WITH_VPN
                    } else {
                        PrerequisiteStatus.FAILED_CHAINED_INVALID
                    },
                    vpnState = vpnState,
                    chainedState = ChainedCheckState.INVALID_URL,
                    chainedUrl = trimmedUrl,
                    chainedPortLabel = portLabel,
                    detailMessage = if (network.activeNetworkIsVpn) {
                        "已开启链式代理但地址无效，会阻断当前 VPN，请关闭链式或修正地址"
                    } else {
                        "链式代理中转地址格式无效，请检查协议、主机与端口"
                    },
                    checkedAt = nowMs
                )
            }

            // Localhost relay doesn't strictly require ConnectivityManager activeNetwork to probe port,
            // though outbound forwarding still requires internet. Always run the probe to give exact reason.
            val probe = chainedProxyProber(parsedEndpoint)
            if (probe.reachable) {
                val combinedStatus = if (network.activeNetworkIsVpn) {
                    PrerequisiteStatus.READY_VPN_AND_CHAINED
                } else {
                    PrerequisiteStatus.READY_CHAINED_PROXY
                }
                val latPart = if (probe.latencyMs > 0) " (${probe.latencyMs}ms)" else ""
                return ProxyPrerequisiteState(
                    status = combinedStatus,
                    vpnState = vpnState,
                    chainedState = ChainedCheckState.CONNECTED,
                    chainedUrl = trimmedUrl,
                    chainedPortLabel = portLabel,
                    chainedLatencyMs = probe.latencyMs,
                    detailMessage = if (network.activeNetworkIsVpn) {
                        "系统 VPN 与链式代理 $portLabel 均已连通$latPart，可正常连接落地 IP"
                    } else {
                        "链式代理 ${parsedEndpoint.host}:${parsedEndpoint.port} 已连通$latPart，可正常连接落地 IP"
                    },
                    checkedAt = nowMs
                )
            }

            // Chained proxy enabled but unreachable
            return if (network.activeNetworkIsVpn) {
                ProxyPrerequisiteState(
                    status = PrerequisiteStatus.FAILED_CHAINED_CONFLICT_WITH_VPN,
                    vpnState = VpnCheckState.ACTIVE,
                    chainedState = ChainedCheckState.UNREACHABLE,
                    chainedUrl = trimmedUrl,
                    chainedPortLabel = portLabel,
                    detailMessage = "系统 VPN 已开启，但链式代理 ${parsedEndpoint.host}:${parsedEndpoint.port} 不可达（${probe.error ?: "连接失败"}），请关闭链式代理改用 VPN",
                    checkedAt = nowMs
                )
            } else if (!network.hasInternet) {
                ProxyPrerequisiteState(
                    status = PrerequisiteStatus.FAILED_NO_NETWORK,
                    vpnState = VpnCheckState.INACTIVE,
                    chainedState = ChainedCheckState.UNREACHABLE,
                    chainedUrl = trimmedUrl,
                    chainedPortLabel = portLabel,
                    detailMessage = "手机当前无可用网络连接，请检查 Wi-Fi 或移动数据",
                    checkedAt = nowMs
                )
            } else {
                ProxyPrerequisiteState(
                    status = PrerequisiteStatus.FAILED_CHAINED_UNREACHABLE,
                    vpnState = vpnState,
                    chainedState = ChainedCheckState.UNREACHABLE,
                    chainedUrl = trimmedUrl,
                    chainedPortLabel = portLabel,
                    detailMessage = "链式代理 ${parsedEndpoint.host}:${parsedEndpoint.port} 不可达：${probe.error ?: "端口未响应"}",
                    checkedAt = nowMs
                )
            }
        }

        // 2. Chained proxy is OFF -> check System VPN / Tunnel
        if (network.activeNetworkIsVpn) {
            return ProxyPrerequisiteState(
                status = PrerequisiteStatus.READY_VPN,
                vpnState = VpnCheckState.ACTIVE,
                chainedState = ChainedCheckState.DISABLED,
                chainedUrl = trimmedUrl,
                chainedPortLabel = portLabel,
                detailMessage = "系统 VPN 已开启，可直接连接落地 IP",
                checkedAt = nowMs
            )
        }

        if (!network.hasInternet) {
            return ProxyPrerequisiteState(
                status = PrerequisiteStatus.FAILED_NO_NETWORK,
                vpnState = VpnCheckState.INACTIVE,
                chainedState = ChainedCheckState.DISABLED,
                chainedUrl = trimmedUrl,
                chainedPortLabel = portLabel,
                detailMessage = "手机当前无可用网络连接，请检查 Wi-Fi 或移动数据",
                checkedAt = nowMs
            )
        }

        // 3. Another Android VPN exists on the system, but NOT on this app's activeNetwork -> split-tunnel bypass
        if (network.anySystemVpnPresent) {
            return ProxyPrerequisiteState(
                status = PrerequisiteStatus.FAILED_VPN_BYPASSED,
                vpnState = VpnCheckState.BYPASSED,
                chainedState = ChainedCheckState.DISABLED,
                chainedUrl = trimmedUrl,
                chainedPortLabel = portLabel,
                detailMessage = "检测到系统 VPN，但 PhoneBrowser 被分应用代理绕过，请放行本应用或改用链式代理",
                checkedAt = nowMs
            )
        }

        // 4. Root / Magisk TUN VPN (no Android VpnService, but tun/wg interface is up) -> verify overseas reachability
        if (network.hasTunnelInterface && directTunnelProber()) {
            return ProxyPrerequisiteState(
                status = PrerequisiteStatus.READY_SYSTEM_TUNNEL,
                vpnState = VpnCheckState.SYSTEM_TUNNEL,
                chainedState = ChainedCheckState.DISABLED,
                chainedUrl = trimmedUrl,
                chainedPortLabel = portLabel,
                detailMessage = "检测到系统隧道代理已生效，可正常连接落地 IP",
                checkedAt = nowMs
            )
        }

        // 5. Neither VPN nor Chained Proxy is active -> check if configured local relay port is already listening!
        if (parsedEndpoint != null && isLoopbackHost(parsedEndpoint.host)) {
            if (loopbackPortProber(parsedEndpoint.host, parsedEndpoint.port)) {
                return ProxyPrerequisiteState(
                    status = PrerequisiteStatus.FAILED_RELAY_DETECTED_OFF,
                    vpnState = VpnCheckState.INACTIVE,
                    chainedState = ChainedCheckState.DETECTED_OFF,
                    chainedUrl = trimmedUrl,
                    chainedPortLabel = portLabel,
                    detailMessage = "检测到本机中转端口 ${parsedEndpoint.host}:${parsedEndpoint.port} 正在运行，开启「链式代理」即可连接落地 IP",
                    checkedAt = nowMs
                )
            }
        }

        // 6. Plain direct network without any proxy
        return ProxyPrerequisiteState(
            status = PrerequisiteStatus.FAILED_NO_PROXY,
            vpnState = VpnCheckState.INACTIVE,
            chainedState = ChainedCheckState.DISABLED,
            chainedUrl = trimmedUrl,
            chainedPortLabel = portLabel,
            detailMessage = "手机未开启 VPN，也未启用链式代理，无法连接海外落地 IP",
            checkedAt = nowMs
        )
    }

    companion object {
        private val PROBE_TARGETS = listOf(
            "connectivitycheck.gstatic.com" to 443,
            "www.cloudflare.com" to 443
        )

        private val TUNNEL_IFACE_PREFIXES = listOf(
            "tun", "tap", "ppp", "wg", "utun", "ipsec", "meta", "sing"
        )

        fun isLoopbackHost(host: String): Boolean {
            val h = host.trim().lowercase().removeSurrounding("[", "]")
            return h == "127.0.0.1" || h == "localhost" || h == "::1"
        }

        @Suppress("DEPRECATION")
        fun inspectAndroidNetwork(
            context: Context,
            callbackDetectedVpn: Boolean = false
        ): SystemNetworkSnapshot {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return SystemNetworkSnapshot(
                    hasInternet = false,
                    activeNetworkIsVpn = false,
                    anySystemVpnPresent = false,
                    hasTunnelInterface = hasActiveTunnelNetworkInterface()
                )

            val active = cm.activeNetwork
            val activeCaps = active?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }
            val activeIsVpn = activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            val hasInternet = activeCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

            val anySystemVpn = activeIsVpn || callbackDetectedVpn || runCatching {
                cm.allNetworks.any { net ->
                    cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
                }
            }.getOrDefault(false)

            val hasTunnelIface = if (!activeIsVpn && !anySystemVpn) {
                hasActiveTunnelNetworkInterface()
            } else {
                false
            }

            return SystemNetworkSnapshot(
                hasInternet = hasInternet || activeIsVpn,
                activeNetworkIsVpn = activeIsVpn,
                anySystemVpnPresent = anySystemVpn,
                hasTunnelInterface = hasTunnelIface
            )
        }

        fun hasActiveTunnelNetworkInterface(): Boolean {
            return runCatching {
                val ifaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching false
                while (ifaces.hasMoreElements()) {
                    val iface = ifaces.nextElement()
                    if (!iface.isUp || iface.isLoopback) continue
                    val name = iface.name.orEmpty().lowercase()
                    if (TUNNEL_IFACE_PREFIXES.any { name.startsWith(it) }) {
                        if (iface.inetAddresses.hasMoreElements()) {
                            return@runCatching true
                        }
                    }
                }
                false
            }.getOrDefault(false)
        }

        fun defaultLoopbackTcpProbe(host: String, port: Int): Boolean {
            return runCatching {
                Socket().use { s ->
                    s.connect(InetSocketAddress(host, port), 300)
                }
                true
            }.getOrDefault(false)
        }

        fun defaultDirectOverseasProbe(): Boolean {
            return runCatching {
                val (host, port) = PROBE_TARGETS.first()
                Socket().use { raw ->
                    raw.connect(InetSocketAddress(host, port), 2_500)
                    raw.soTimeout = 2_500
                    val ssl = (SSLSocketFactory.getDefault() as SSLSocketFactory)
                        .createSocket(raw, host, port, true) as SSLSocket
                    ssl.use {
                        it.soTimeout = 2_500
                        it.startHandshake()
                    }
                }
                true
            }.getOrDefault(false)
        }

        fun defaultChainedProxyProbe(endpoint: ResolvedProxyEndpoint): EndpointProbeResult {
            val start = System.currentTimeMillis()
            val tcpTimeout = if (isLoopbackHost(endpoint.host)) 1_500 else 3_500

            // Fast TCP reachability check first so dead ports fail immediately instead of retrying targets
            try {
                Socket().use { s ->
                    s.connect(InetSocketAddress(endpoint.host, endpoint.port), tcpTimeout)
                }
            } catch (e: IOException) {
                return EndpointProbeResult(
                    reachable = false,
                    error = "中转端口未监听或无法连接"
                )
            }

            var lastErr: String? = null
            for ((targetHost, targetPort) in PROBE_TARGETS) {
                try {
                    val rawSocket = UpstreamDialer.dial(
                        endpoint = endpoint,
                        targetHost = targetHost,
                        targetPort = targetPort,
                        connectTimeoutMs = 4_000,
                        soTimeoutMs = 4_000,
                        preProxyOverride = null
                    )
                    val ssl = (SSLSocketFactory.getDefault() as SSLSocketFactory)
                        .createSocket(rawSocket, targetHost, targetPort, true) as SSLSocket
                    ssl.use {
                        it.soTimeout = 4_000
                        it.startHandshake()
                    }
                    val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                    return EndpointProbeResult(reachable = true, latencyMs = latency)
                } catch (e: Exception) {
                    val msg = e.message.orEmpty()
                    lastErr = msg.ifBlank { "中转握手失败" }
                    // Fail fast on explicit auth/protocol errors
                    if (msg.contains("认证失败") || msg.contains("407") || msg.contains("拒绝认证")) {
                        break
                    }
                }
            }

            return EndpointProbeResult(
                reachable = false,
                error = lastErr ?: "中转代理无法连通外网"
            )
        }
    }
}
