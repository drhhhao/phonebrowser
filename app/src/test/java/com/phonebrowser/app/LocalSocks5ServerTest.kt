package com.phonebrowser.app

import com.phonebrowser.app.data.model.ProxyProtocol
import com.phonebrowser.app.data.model.ResolvedProxyEndpoint
import com.phonebrowser.app.proxy.LocalSocks5Server
import com.phonebrowser.app.proxy.UpstreamDialer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors

class LocalSocks5ServerTest {

    @Test
    fun killSwitchBlocksTrafficWhenUpstreamIsMissing() {
        val server = LocalSocks5Server(
            initialEndpoint = ResolvedProxyEndpoint(isDirect = false, host = "", port = 0),
            killSwitchEnabled = true,
            blockLocalTargets = false
        )
        val port = server.start()
        try {
            Socket("127.0.0.1", port).use { sock ->
                sock.soTimeout = 3000
                val out = sock.getOutputStream()
                val inp = DataInputStream(sock.getInputStream())

                // SOCKS5 greeting
                out.write(byteArrayOf(0x05, 0x01, 0x00))
                out.flush()
                assertEquals(0x05, inp.readUnsignedByte())
                assertEquals(0x00, inp.readUnsignedByte())

                // Request CONNECT example.com:80
                val domain = "example.com".toByteArray(StandardCharsets.UTF_8)
                out.write(byteArrayOf(0x05, 0x01, 0x00, 0x03, domain.size.toByte()) + domain + byteArrayOf(0x00, 80))
                out.flush()

                assertEquals(0x05, inp.readUnsignedByte())
                val replyCode = inp.readUnsignedByte()
                // Must fail (non-zero) because Kill Switch forbids direct fallback
                assertTrue("Kill switch must reject invalid upstream", replyCode != 0x00)
            }
        } finally {
            server.stop()
        }
    }

    @Test
    fun portScanProtectionBlocksLoopbackAndPrivateTargets() {
        assertTrue(UpstreamDialer.isLocalOrPrivateTarget("127.0.0.1"))
        assertTrue(UpstreamDialer.isLocalOrPrivateTarget("localhost"))
        assertTrue(UpstreamDialer.isLocalOrPrivateTarget("192.168.1.10"))
        assertTrue(UpstreamDialer.isLocalOrPrivateTarget("10.0.0.1"))
        assertTrue(UpstreamDialer.isLocalOrPrivateTarget("172.16.5.2"))
        assertFalse(UpstreamDialer.isLocalOrPrivateTarget("8.8.8.8"))
        assertFalse(UpstreamDialer.isLocalOrPrivateTarget("browserleaks.com"))

        val server = LocalSocks5Server(
            initialEndpoint = ResolvedProxyEndpoint(isDirect = true),
            killSwitchEnabled = true,
            blockLocalTargets = true
        )
        val port = server.start()
        try {
            Socket("127.0.0.1", port).use { sock ->
                sock.soTimeout = 3000
                val out = sock.getOutputStream()
                val inp = DataInputStream(sock.getInputStream())
                out.write(byteArrayOf(0x05, 0x01, 0x00))
                out.flush()
                inp.readUnsignedByte(); inp.readUnsignedByte()

                // Try scanning 127.0.0.1:22
                out.write(byteArrayOf(0x05, 0x01, 0x00, 0x01, 127, 0, 0, 1, 0, 22))
                out.flush()
                assertEquals(0x05, inp.readUnsignedByte())
                assertEquals(0x02, inp.readUnsignedByte()) // Connection not allowed by ruleset
            }
        } finally {
            server.stop()
        }
    }

    @Test
    fun relaysThroughUpstreamHttpConnectAndSupportsAtomicHotSwap() {
        val pool = Executors.newCachedThreadPool()
        // Fake target echo server returning banner A
        val echoA = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        pool.execute {
            while (!echoA.isClosed) {
                runCatching {
                    echoA.accept().use { s ->
                        s.getOutputStream().write("HELLO_FROM_A".toByteArray())
                        s.getOutputStream().flush()
                    }
                }
            }
        }
        // Fake HTTP CONNECT upstream proxy pointing to echoA
        val httpProxyA = startMiniHttpConnectProxy(pool, echoA.localPort, expectedAuth = "u1:p1")

        val server = LocalSocks5Server(
            initialEndpoint = ResolvedProxyEndpoint(
                protocol = ProxyProtocol.HTTP,
                host = "127.0.0.1",
                port = httpProxyA.localPort,
                username = "u1",
                password = "p1",
                isDirect = false
            ),
            killSwitchEnabled = true,
            blockLocalTargets = false
        )
        val localPort = server.start()
        try {
            val respA = readViaLocalSocks5(localPort, "test-target.invalid", 80)
            assertEquals("HELLO_FROM_A", respA)
            assertTrue(server.snapshot().rxBytes >= 12)

            // Now hot-swap upstream to a second proxy/target B without restarting LocalSocks5Server!
            val echoB = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
            pool.execute {
                while (!echoB.isClosed) {
                    runCatching {
                        echoB.accept().use { s ->
                            s.getOutputStream().write("HELLO_FROM_B".toByteArray())
                            s.getOutputStream().flush()
                        }
                    }
                }
            }
            val httpProxyB = startMiniHttpConnectProxy(pool, echoB.localPort, expectedAuth = "u2:p2")
            server.swapUpstream(
                ResolvedProxyEndpoint(
                    protocol = ProxyProtocol.HTTP,
                    host = "127.0.0.1",
                    port = httpProxyB.localPort,
                    username = "u2",
                    password = "p2",
                    isDirect = false
                )
            )
            val respB = readViaLocalSocks5(localPort, "test-target.invalid", 80)
            assertEquals("HELLO_FROM_B", respB)

            runCatching { echoB.close() }
            runCatching { httpProxyB.close() }
        } finally {
            server.stop()
            runCatching { echoA.close() }
            runCatching { httpProxyA.close() }
            pool.shutdownNow()
        }
    }

    private fun readViaLocalSocks5(localPort: Int, targetHost: String, targetPort: Int): String {
        Socket("127.0.0.1", localPort).use { s ->
            s.soTimeout = 4000
            val out = s.getOutputStream()
            val inp = DataInputStream(s.getInputStream())
            out.write(byteArrayOf(0x05, 0x01, 0x00))
            out.flush()
            assertEquals(0x05, inp.readUnsignedByte())
            assertEquals(0x00, inp.readUnsignedByte())

            val hb = targetHost.toByteArray(StandardCharsets.UTF_8)
            out.write(byteArrayOf(0x05, 0x01, 0x00, 0x03, hb.size.toByte()) + hb + byteArrayOf((targetPort shr 8).toByte(), targetPort.toByte()))
            out.flush()
            assertEquals(0x05, inp.readUnsignedByte())
            assertEquals(0x00, inp.readUnsignedByte())
            inp.readUnsignedByte() // rsv
            val atyp = inp.readUnsignedByte()
            if (atyp == 0x01) inp.readFully(ByteArray(4))
            inp.readFully(ByteArray(2))

            return String(inp.readBytes(), StandardCharsets.UTF_8)
        }
    }

    private fun startMiniHttpConnectProxy(
        pool: java.util.concurrent.ExecutorService,
        redirectTargetPort: Int,
        expectedAuth: String
    ): ServerSocket {
        val ss = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val expectedHeader = "Basic " + java.util.Base64.getEncoder().encodeToString(expectedAuth.toByteArray())
        pool.execute {
            while (!ss.isClosed) {
                runCatching {
                    val c = ss.accept()
                    pool.execute {
                        c.use { client ->
                            val reader = client.getInputStream().bufferedReader()
                            val first = reader.readLine() ?: return@execute
                            var authOk = false
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                                if (line.startsWith("Proxy-Authorization:", true) && line.contains(expectedHeader)) {
                                    authOk = true
                                }
                            }
                            if (!first.startsWith("CONNECT ") || !authOk) {
                                client.getOutputStream().write("HTTP/1.1 407 Proxy Auth Required\r\n\r\n".toByteArray())
                                return@execute
                            }
                            client.getOutputStream().write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray())
                            client.getOutputStream().flush()
                            Socket("127.0.0.1", redirectTargetPort).use { up ->
                                up.getInputStream().copyTo(client.getOutputStream())
                            }
                        }
                    }
                }
            }
        }
        return ss
    }
}
