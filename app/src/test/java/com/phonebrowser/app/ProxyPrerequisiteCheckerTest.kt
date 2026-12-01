package com.phonebrowser.app

import com.phonebrowser.app.data.model.ProxyProtocol
import com.phonebrowser.app.data.model.ResolvedProxyEndpoint
import com.phonebrowser.app.data.storage.ProfileRepository
import com.phonebrowser.app.proxy.ChainedCheckState
import com.phonebrowser.app.proxy.EndpointProbeResult
import com.phonebrowser.app.proxy.PrerequisiteStatus
import com.phonebrowser.app.proxy.ProxyPrerequisiteChecker
import com.phonebrowser.app.proxy.SystemNetworkSnapshot
import com.phonebrowser.app.proxy.UpstreamDialer
import com.phonebrowser.app.proxy.VpnCheckState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

class ProxyPrerequisiteCheckerTest {

    private val plainOnlineNetwork = SystemNetworkSnapshot(
        hasInternet = true,
        activeNetworkIsVpn = false,
        anySystemVpnPresent = false,
        hasTunnelInterface = false
    )

    private val vpnActiveNetwork = SystemNetworkSnapshot(
        hasInternet = true,
        activeNetworkIsVpn = true,
        anySystemVpnPresent = true,
        hasTunnelInterface = false
    )

    private val vpnBypassedNetwork = SystemNetworkSnapshot(
        hasInternet = true,
        activeNetworkIsVpn = false,
        anySystemVpnPresent = true,
        hasTunnelInterface = false
    )

    private val offlineNetwork = SystemNetworkSnapshot(
        hasInternet = false,
        activeNetworkIsVpn = false,
        anySystemVpnPresent = false,
        hasTunnelInterface = false
    )

    @Test
    fun passesWhenSystemVpnIsActiveAndChainedProxyIsOff() {
        val checker = ProxyPrerequisiteChecker(
            chainedProxyProber = { error("Should not probe chained proxy when disabled") },
            loopbackPortProber = { _, _ -> false },
            directTunnelProber = { false }
        )

        val result = checker.evaluate(
            network = vpnActiveNetwork,
            preProxyEnabled = false,
            preProxyUrl = ProfileRepository.DEFAULT_PRE_PROXY_URL
        )

        assertTrue(result.isSatisfied)
        assertEquals(PrerequisiteStatus.READY_VPN, result.status)
        assertEquals(VpnCheckState.ACTIVE, result.vpnState)
        assertEquals(ChainedCheckState.DISABLED, result.chainedState)
    }

    @Test
    fun passesWhenChainedProxyIsEnabledAndReachableWithoutVpn() {
        var probedEndpoint: ResolvedProxyEndpoint? = null
        val checker = ProxyPrerequisiteChecker(
            chainedProxyProber = { ep ->
                probedEndpoint = ep
                EndpointProbeResult(reachable = true, latencyMs = 88L)
            },
            loopbackPortProber = { _, _ -> false },
            directTunnelProber = { false }
        )

        val result = checker.evaluate(
            network = plainOnlineNetwork,
            preProxyEnabled = true,
            preProxyUrl = "socks5://127.0.0.1:7891"
        )

        assertTrue(result.isSatisfied)
        assertEquals(PrerequisiteStatus.READY_CHAINED_PROXY, result.status)
        assertEquals(VpnCheckState.INACTIVE, result.vpnState)
        assertEquals(ChainedCheckState.CONNECTED, result.chainedState)
        assertEquals(88L, result.chainedLatencyMs)
        assertEquals("127.0.0.1", probedEndpoint?.host)
        assertEquals(7891, probedEndpoint?.port)
    }

    @Test
    fun passesWhenBothVpnAndChainedProxyAreWorking() {
        val checker = ProxyPrerequisiteChecker(
            chainedProxyProber = { EndpointProbeResult(reachable = true, latencyMs = 54L) },
            loopbackPortProber = { _, _ -> false },
            directTunnelProber = { false }
        )

        val result = checker.evaluate(
            network = vpnActiveNetwork,
            preProxyEnabled = true,
            preProxyUrl = ProfileRepository.DEFAULT_PRE_PROXY_URL
        )

        assertTrue(result.isSatisfied)
        assertEquals(PrerequisiteStatus.READY_VPN_AND_CHAINED, result.status)
        assertEquals(VpnCheckState.ACTIVE, result.vpnState)
        assertEquals(ChainedCheckState.CONNECTED, result.chainedState)
    }

    @Test
    fun failsWithConflictWhenVpnIsActiveButEnabledChainedProxyIsDead() {
        val checker = ProxyPrerequisiteChecker(
            chainedProxyProber = { EndpointProbeResult(reachable = false, error = "端口未监听") },
            loopbackPortProber = { _, _ -> false },
            directTunnelProber = { false }
        )

        val result = checker.evaluate(
            network = vpnActiveNetwork,
            preProxyEnabled = true,
            preProxyUrl = ProfileRepository.DEFAULT_PRE_PROXY_URL
        )

        assertFalse(result.isSatisfied)
        assertEquals(PrerequisiteStatus.FAILED_CHAINED_CONFLICT_WITH_VPN, result.status)
        assertTrue(result.canOneTapDisableChainedForVpn)
        assertEquals(VpnCheckState.ACTIVE, result.vpnState)
        assertEquals(ChainedCheckState.UNREACHABLE, result.chainedState)
    }

    @Test
    fun failsWhenChainedProxyUrlIsInvalid() {
        val checker = ProxyPrerequisiteChecker(
            chainedProxyProber = { error("Should not probe invalid endpoint") },
            loopbackPortProber = { _, _ -> false },
            directTunnelProber = { false }
        )

        val result = checker.evaluate(
            network = plainOnlineNetwork,
            preProxyEnabled = true,
            preProxyUrl = "not-a-valid-proxy"
        )

        assertFalse(result.isSatisfied)
        assertEquals(PrerequisiteStatus.FAILED_CHAINED_INVALID, result.status)
        assertEquals(ChainedCheckState.INVALID_URL, result.chainedState)
    }

    @Test
    fun failsWhenChainedProxyIsUnreachableWithoutVpn() {
        val checker = ProxyPrerequisiteChecker(
            chainedProxyProber = { EndpointProbeResult(reachable = false, error = "连接超时") },
            loopbackPortProber = { _, _ -> false },
            directTunnelProber = { false }
        )

        val result = checker.evaluate(
            network = plainOnlineNetwork,
            preProxyEnabled = true,
            preProxyUrl = ProfileRepository.DEFAULT_PRE_PROXY_URL
        )

        assertFalse(result.isSatisfied)
        assertEquals(PrerequisiteStatus.FAILED_CHAINED_UNREACHABLE, result.status)
        assertEquals(ChainedCheckState.UNREACHABLE, result.chainedState)
    }

    @Test
    fun detectsListeningLocalRelayPortWhenChainedProxyIsOff() {
        val checker = ProxyPrerequisiteChecker(
            chainedProxyProber = { error("Should not probe when disabled") },
            loopbackPortProber = { host, port -> host == "127.0.0.1" && port == 7890 },
            directTunnelProber = { false }
        )

        val result = checker.evaluate(
            network = plainOnlineNetwork,
            preProxyEnabled = false,
            preProxyUrl = ProfileRepository.DEFAULT_PRE_PROXY_URL
        )

        assertFalse(result.isSatisfied)
        assertEquals(PrerequisiteStatus.FAILED_RELAY_DETECTED_OFF, result.status)
        assertTrue(result.canOneTapEnableChained)
        assertEquals(ChainedCheckState.DETECTED_OFF, result.chainedState)
        assertEquals(":7890", result.chainedPortLabel)
    }

    @Test
    fun failsWhenNeitherVpnNorChainedProxyIsEnabled() {
        val checker = ProxyPrerequisiteChecker(
            chainedProxyProber = { error("Should not probe when disabled") },
            loopbackPortProber = { _, _ -> false },
            directTunnelProber = { false }
        )

        val result = checker.evaluate(
            network = plainOnlineNetwork,
            preProxyEnabled = false,
            preProxyUrl = ProfileRepository.DEFAULT_PRE_PROXY_URL
        )

        assertFalse(result.isSatisfied)
        assertEquals(PrerequisiteStatus.FAILED_NO_PROXY, result.status)
    }

    @Test
    fun detectsSplitTunnelVpnBypass() {
        val checker = ProxyPrerequisiteChecker(
            chainedProxyProber = { error("Should not probe when disabled") },
            loopbackPortProber = { _, _ -> false },
            directTunnelProber = { false }
        )

        val result = checker.evaluate(
            network = vpnBypassedNetwork,
            preProxyEnabled = false,
            preProxyUrl = ProfileRepository.DEFAULT_PRE_PROXY_URL
        )

        assertFalse(result.isSatisfied)
        assertEquals(PrerequisiteStatus.FAILED_VPN_BYPASSED, result.status)
        assertEquals(VpnCheckState.BYPASSED, result.vpnState)
    }

    @Test
    fun passesWhenRootTunnelInterfaceReachesOverseas() {
        val rootTunNetwork = SystemNetworkSnapshot(
            hasInternet = true,
            activeNetworkIsVpn = false,
            anySystemVpnPresent = false,
            hasTunnelInterface = true
        )
        val checker = ProxyPrerequisiteChecker(
            chainedProxyProber = { error("Should not probe when disabled") },
            loopbackPortProber = { _, _ -> false },
            directTunnelProber = { true }
        )

        val result = checker.evaluate(
            network = rootTunNetwork,
            preProxyEnabled = false,
            preProxyUrl = ProfileRepository.DEFAULT_PRE_PROXY_URL
        )

        assertTrue(result.isSatisfied)
        assertEquals(PrerequisiteStatus.READY_SYSTEM_TUNNEL, result.status)
        assertEquals(VpnCheckState.SYSTEM_TUNNEL, result.vpnState)
    }

    @Test
    fun failsWhenDeviceIsOffline() {
        val checker = ProxyPrerequisiteChecker(
            chainedProxyProber = { EndpointProbeResult(reachable = false) },
            loopbackPortProber = { _, _ -> false },
            directTunnelProber = { false }
        )

        val result = checker.evaluate(
            network = offlineNetwork,
            preProxyEnabled = false,
            preProxyUrl = ProfileRepository.DEFAULT_PRE_PROXY_URL
        )

        assertFalse(result.isSatisfied)
        assertEquals(PrerequisiteStatus.FAILED_NO_NETWORK, result.status)
    }

    @Test
    fun defaultPreProxyUrlNormalizesBlankAndPreservesEditedPort() {
        assertEquals("socks5://127.0.0.1:7890", ProfileRepository.DEFAULT_PRE_PROXY_URL)
        assertEquals("socks5://127.0.0.1:7890", ProfileRepository.normalizePreProxyUrl(null))
        assertEquals("socks5://127.0.0.1:7890", ProfileRepository.normalizePreProxyUrl(""))
        assertEquals("socks5://127.0.0.1:7890", ProfileRepository.normalizePreProxyUrl("   "))
        assertEquals("socks5://127.0.0.1:10808", ProfileRepository.normalizePreProxyUrl("  socks5://127.0.0.1:10808  "))
    }

    @Test
    fun loopbackTcpProbeDetectsListeningAndClosedPorts() {
        val ss = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = ss.localPort
        try {
            assertTrue(ProxyPrerequisiteChecker.defaultLoopbackTcpProbe("127.0.0.1", port))
        } finally {
            ss.close()
        }
        assertFalse(ProxyPrerequisiteChecker.defaultLoopbackTcpProbe("127.0.0.1", port))
    }

    @Test
    fun socks5DialerFallsBackToHttpConnectWhenProxyClosesOnBinaryGreeting() {
        val pool = Executors.newCachedThreadPool()
        val echoServer = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        pool.execute {
            while (!echoServer.isClosed) {
                runCatching {
                    echoServer.accept().use { s ->
                        s.getOutputStream().write("OK_HTTP_FALLBACK".toByteArray())
                        s.getOutputStream().flush()
                    }
                }
            }
        }
        // Proxy that drops connection on binary SOCKS5 byte 0x05, but accepts HTTP CONNECT
        val httpOnlyProxy = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        pool.execute {
            while (!httpOnlyProxy.isClosed) {
                runCatching {
                    val client = httpOnlyProxy.accept()
                    pool.execute {
                        client.use { c ->
                            val first = c.getInputStream().read()
                            if (first == 0x05) {
                                // Simulate strict HTTP proxy immediately closing on SOCKS5 greeting
                                return@execute
                            }
                            val reader = c.getInputStream().bufferedReader()
                            val rest = reader.readLine().orEmpty()
                            val firstLine = first.toChar() + rest
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                            }
                            if (firstLine.startsWith("CONNECT ")) {
                                c.getOutputStream().write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray())
                                c.getOutputStream().flush()
                                Socket("127.0.0.1", echoServer.localPort).use { up ->
                                    up.getInputStream().copyTo(c.getOutputStream())
                                }
                            }
                        }
                    }
                }
            }
        }

        try {
            val endpoint = ResolvedProxyEndpoint(
                protocol = ProxyProtocol.SOCKS5,
                host = "127.0.0.1",
                port = httpOnlyProxy.localPort,
                isDirect = false
            )
            UpstreamDialer.dial(
                endpoint = endpoint,
                targetHost = "example.com",
                targetPort = 443,
                connectTimeoutMs = 3_000,
                soTimeoutMs = 3_000,
                preProxyOverride = null
            ).use { sock ->
                val text = String(sock.getInputStream().readBytes())
                assertEquals("OK_HTTP_FALLBACK", text)
            }
        } finally {
            runCatching { httpOnlyProxy.close() }
            runCatching { echoServer.close() }
            pool.shutdownNow()
        }
    }
}
