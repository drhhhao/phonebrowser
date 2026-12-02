package com.phonebrowser.app

import com.phonebrowser.app.browser.GeckoConfigBuilder
import com.phonebrowser.app.data.model.AppBackupBundle
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.DeviceTemplates
import com.phonebrowser.app.data.model.FingerprintConfig
import com.phonebrowser.app.data.model.OsType
import com.phonebrowser.app.data.model.ProfileProxyBinding
import com.phonebrowser.app.data.model.ProxyProtocol
import com.phonebrowser.app.data.model.ResolvedProxyEndpoint
import com.phonebrowser.app.data.model.RuntimePayloadForExtension
import com.phonebrowser.app.data.model.generateSessionToken
import com.phonebrowser.app.proxy.ControlStatusResponse
import com.phonebrowser.app.proxy.LocalSocks5Server
import com.phonebrowser.app.proxy.ProxyControlServer
import com.phonebrowser.app.proxy.ProxyParser
import com.phonebrowser.app.proxy.UpstreamDialer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class StressEngineTest {

    private fun startEchoServer(tag: String): Pair<ServerSocket, Thread> {
        val ss = ServerSocket(0, 128, InetAddress.getByName("127.0.0.1"))
        val pool = Executors.newCachedThreadPool()
        val acceptThread = Thread {
            while (!ss.isClosed) {
                val sock = try { ss.accept() } catch (_: Exception) { break }
                pool.execute {
                    sock.use { s ->
                        val inp = s.getInputStream()
                        val out = s.getOutputStream()
                        val buf = ByteArray(8192)
                        val prefix = "$tag:".toByteArray(StandardCharsets.UTF_8)
                        var sentPrefix = false
                        while (true) {
                            val n = try { inp.read(buf) } catch (_: Exception) { -1 }
                            if (n <= 0) break
                            if (!sentPrefix) {
                                out.write(prefix)
                                sentPrefix = true
                            }
                            out.write(buf, 0, n)
                            out.flush()
                        }
                    }
                }
            }
            pool.shutdownNow()
        }.apply { isDaemon = true; start() }
        return ss to acceptThread
    }

    private fun socks5Connect(socksPort: Int, targetHost: String, targetPort: Int): Pair<Int, Socket> {
        val s = Socket("127.0.0.1", socksPort)
        s.soTimeout = 5000
        val out = s.getOutputStream()
        val inp = DataInputStream(BufferedInputStream(s.getInputStream()))
        out.write(byteArrayOf(0x05, 0x01, 0x00))
        out.flush()
        assertEquals(0x05, inp.readUnsignedByte())
        assertEquals(0x00, inp.readUnsignedByte())

        val hostBytes = targetHost.toByteArray(StandardCharsets.UTF_8)
        out.write(byteArrayOf(0x05, 0x01, 0x00, 0x03, hostBytes.size.toByte()))
        out.write(hostBytes)
        out.write((targetPort shr 8) and 0xFF)
        out.write(targetPort and 0xFF)
        out.flush()

        assertEquals(0x05, inp.readUnsignedByte())
        val rep = inp.readUnsignedByte()
        inp.readUnsignedByte() // RSV
        val atyp = inp.readUnsignedByte()
        when (atyp) {
            0x01 -> inp.readFully(ByteArray(4))
            0x03 -> inp.readFully(ByteArray(inp.readUnsignedByte()))
            0x04 -> inp.readFully(ByteArray(16))
        }
        inp.readFully(ByteArray(2))
        return rep to s
    }

    @Test
    fun stress50ConcurrentTunnelsThroughLocalSocks5Server() {
        val (echo, _) = startEchoServer("ECHO")
        val proxy = LocalSocks5Server(
            initialEndpoint = ResolvedProxyEndpoint(isDirect = true),
            killSwitchEnabled = true,
            blockLocalTargets = false
        )
        try {
            val port = proxy.start()
            val pool = Executors.newFixedThreadPool(25)
            val payload = "PhoneBrowserStressPayload_0123456789_".repeat(200) // ~7.4KB per client
            val expected = "ECHO:$payload"

            val tasks = (1..50).map { idx ->
                Callable {
                    val (rep, sock) = socks5Connect(port, "127.0.0.1", echo.localPort)
                    sock.use { s ->
                        assertEquals("Client $idx connect failed", 0x00, rep)
                        s.getOutputStream().write(payload.toByteArray(StandardCharsets.UTF_8))
                        s.getOutputStream().flush()
                        s.shutdownOutput()
                        val got = s.getInputStream().readBytes().toString(StandardCharsets.UTF_8)
                        assertEquals("Client $idx mismatch", expected, got)
                    }
                    true
                }
            }
            val results = pool.invokeAll(tasks, 20, TimeUnit.SECONDS)
            pool.shutdownNow()
            assertEquals(50, results.count { it.get() })

            // Allow finally blocks to finish decrementing activeConnections
            Thread.sleep(250)
            val snap = proxy.snapshot()
            assertEquals("Zero leaked active connections expected", 0, snap.activeConnections)
            assertEquals(50L, snap.totalConnections)
            assertTrue("TX bytes should be recorded", snap.txBytes >= 50L * payload.length)
            assertTrue("RX bytes should be recorded", snap.rxBytes >= 50L * expected.length)
        } finally {
            proxy.stop()
            echo.close()
        }
    }

    @Test
    fun stress20RapidAtomicHotSwapsAndKillSwitchIsolation() {
        val (echo, _) = startEchoServer("UP")
        val proxy = LocalSocks5Server(
            initialEndpoint = ResolvedProxyEndpoint(isDirect = true),
            killSwitchEnabled = true,
            blockLocalTargets = false
        )
        try {
            val port = proxy.start()
            for (round in 1..20) {
                if (round % 2 == 1) {
                    // Valid direct endpoint
                    proxy.swapUpstream(ResolvedProxyEndpoint(isDirect = true), dropExistingConnections = true)
                    val (rep, sock) = socks5Connect(port, "127.0.0.1", echo.localPort)
                    sock.use { s ->
                        assertEquals("Round $round valid swap should succeed", 0x00, rep)
                        val msg = "round-$round"
                        s.getOutputStream().write(msg.toByteArray())
                        s.getOutputStream().flush()
                        s.shutdownOutput()
                        assertEquals("UP:$msg", s.getInputStream().readBytes().toString(StandardCharsets.UTF_8))
                    }
                } else {
                    // Broken/unreachable proxy -> Kill Switch MUST fail closed (0x04/0x05), NEVER leak!
                    proxy.swapUpstream(
                        ResolvedProxyEndpoint(
                            protocol = ProxyProtocol.SOCKS5,
                            host = "127.0.0.1",
                            port = 1, // unreachable
                            isDirect = false
                        ),
                        dropExistingConnections = true
                    )
                    val (rep, sock) = socks5Connect(port, "127.0.0.1", echo.localPort)
                    sock.close()
                    assertNotEquals("Round $round Kill Switch MUST reject dead proxy!", 0x00, rep)
                }
            }
            Thread.sleep(200)
            assertEquals(0, proxy.snapshot().activeConnections)
        } finally {
            proxy.stop()
            echo.close()
        }
    }

    @Test
    fun stressProxyControlServerUnicodeCookiesAndAuthUnderConcurrency() {
        val savedCookies = AtomicReference<String>("")
        val rotateCount = AtomicInteger(0)
        val token = "stress-secret-token-998877"
        val srv = ProxyControlServer(
            authToken = token,
            onStatus = { pid -> ControlStatusResponse(ok = true, profileId = pid, exitIp = "85.104.194.216") },
            onRotate = { pid ->
                rotateCount.incrementAndGet()
                ControlStatusResponse(ok = true, profileId = pid, exitIp = "95.10.182.229")
            },
            onSaveCookies = { _, body ->
                savedCookies.set(body)
                true
            },
            onSlotClosed = { _, _ -> }
        )
        try {
            val port = srv.start()
            val unicodePayload = """[{"domain":".example.com","name":"中文键_Türkçe","value":"测试值_İğüşıöç_🔥🚀"}]"""
            val unicodeBytes = unicodePayload.toByteArray(StandardCharsets.UTF_8)
            assertTrue("Payload must have multibyte UTF-8 chars", unicodeBytes.size > unicodePayload.length)

            val startMs = System.currentTimeMillis()
            val pool = Executors.newFixedThreadPool(15)
            val tasks = (1..30).map { i ->
                Callable {
                    when (i % 3) {
                        0 -> {
                            // Multibyte UTF-8 Cookie POST
                            val conn = URL("http://127.0.0.1:$port/save_cookies?profileId=p1").openConnection() as HttpURLConnection
                            conn.requestMethod = "POST"
                            conn.setRequestProperty("X-PB-Token", token)
                            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                            conn.doOutput = true
                            conn.connectTimeout = 3000
                            conn.readTimeout = 3000
                            conn.outputStream.use { it.write(unicodeBytes) }
                            assertEquals(200, conn.responseCode)
                            conn.inputStream.bufferedReader().readText()
                            conn.disconnect()
                        }
                        1 -> {
                            // Forbidden request (bad token)
                            val conn = URL("http://127.0.0.1:$port/status?profileId=p1").openConnection() as HttpURLConnection
                            conn.setRequestProperty("X-PB-Token", "wrong-token")
                            conn.connectTimeout = 3000
                            conn.readTimeout = 3000
                            assertEquals(403, conn.responseCode)
                            conn.disconnect()
                        }
                        else -> {
                            // Authorized rotate
                            val conn = URL("http://127.0.0.1:$port/rotate?profileId=p1").openConnection() as HttpURLConnection
                            conn.requestMethod = "POST"
                            conn.setRequestProperty("X-PB-Token", token)
                            conn.doOutput = true
                            conn.connectTimeout = 3000
                            conn.readTimeout = 3000
                            conn.outputStream.use { it.write(ByteArray(0)) }
                            assertEquals(200, conn.responseCode)
                            conn.inputStream.bufferedReader().readText()
                            conn.disconnect()
                        }
                    }
                    true
                }
            }
            val results = pool.invokeAll(tasks, 10, TimeUnit.SECONDS)
            pool.shutdownNow()
            val elapsed = System.currentTimeMillis() - startMs

            assertEquals(30, results.count { it.get() })
            assertTrue("30 concurrent control calls including UTF-8 cookies must finish fast (was ${elapsed}ms)", elapsed < 4000)
            assertEquals(unicodePayload, savedCookies.get())
            assertEquals(10, rotateCount.get())
        } finally {
            srv.stop()
        }
    }

    @Test
    fun stressAll18AndroidTemplatesAnd200BatchProfilesUniqueness() {
        val androidTemplates = DeviceTemplates.allDevices.filter { it.osType == OsType.ANDROID }
        assertEquals(18, androidTemplates.size)

        // Verify Gecko YAML + user.js generation for ALL 18 Android models
        for (tpl in androidTemplates) {
            val fp = DeviceTemplates.applyTemplate(FingerprintConfig(), tpl, regenerateSeed = true)
            val profile = BrowserProfile(
                name = "Stress-${tpl.model}",
                proxyBinding = ProfileProxyBinding(remoteDns = true, disableQuic = true, killSwitch = true),
                fingerprint = fp
            )
            val payload = RuntimePayloadForExtension(
                profileId = profile.id,
                profileName = profile.name,
                fingerprint = fp,
                effectiveTimezone = "Europe/Istanbul",
                effectiveLanguages = listOf("tr-TR", "tr", "en-US"),
                effectiveGeoLat = 41.0082,
                effectiveGeoLng = 28.9784,
                effectiveGeoAccuracy = 25.0,
                effectivePublicIp = "85.104.194.216",
                localProxyPort = 34567
            )
            val yaml = GeckoConfigBuilder.buildYaml(profile, payload, File("/tmp/gecko/${profile.id}"))
            val userJs = GeckoConfigBuilder.buildUserJs(profile, payload)

            val ver = DeviceTemplates.FIREFOX_ENGINE_VERSION
            assertTrue("${tpl.id} must default to zeroJsHookMode", fp.zeroJsHookMode)
            assertTrue("${tpl.id} yaml must disable ephemeral RAM-key FPP for restart stability", yaml.contains("privacy.fingerprintingProtection: false"))
            assertTrue("${tpl.id} yaml must clear FPP overrides", yaml.contains("privacy.fingerprintingProtection.overrides: \"\""))
            assertTrue("${tpl.id} yaml must align appVersion to Android 10", yaml.contains("general.appversion.override: \"5.0 (Android 10)\""))
            assertTrue("${tpl.id} yaml must keep empty font.system.whitelist for src:local()", yaml.contains("font.system.whitelist: \"\""))
            assertTrue("${tpl.id} yaml must enforce Base=1 font-visibility", yaml.contains("layout.css.font-visibility: 1"))
            assertTrue("${tpl.id} yaml must force Roboto sans-serif on x-western", yaml.contains("font.name.sans-serif.x-western: \"Roboto\""))
            assertTrue("${tpl.id} yaml must force Roboto sans-serif on x-unicode", yaml.contains("font.name.sans-serif.x-unicode: \"Roboto\""))
            assertTrue("${tpl.id} yaml must emit monospace & minimum-size prefs", yaml.contains("font.size.monospace.x-unicode:") && yaml.contains("font.minimum-size.x-unicode:"))
            assertTrue("${tpl.id} yaml must preserve Fenix-authentic tr-TR accept_languages", yaml.contains("intl.accept_languages: \"tr-TR, tr, en-US\""))
            assertTrue("${tpl.id} yaml must use bundled tr canonical locale", yaml.contains("intl.locale.requested: \"tr\""))
            assertTrue("${tpl.id} yaml must enable WebRTC proxy_only", yaml.contains("media.peerconnection.ice.proxy_only: true"))
            assertTrue("${tpl.id} yaml must keep REAL GPU by default", yaml.contains("webgl.override-unmasked-vendor: \"\""))
            assertTrue("${tpl.id} yaml must keep REAL renderer by default", yaml.contains("webgl.override-unmasked-renderer: \"\""))
            assertTrue("${tpl.id} yaml must disable non-standard Firefox battery API", yaml.contains("dom.battery.enabled: false"))
            assertTrue("${tpl.id} yaml must use frozen Android 10 Firefox $ver UA", yaml.contains("Android 10; Mobile; rv:$ver) Gecko/$ver Firefox/$ver"))
            assertTrue("${tpl.id} userJs must clear stale unmasked renderer", userJs.contains("user_pref(\"webgl.override-unmasked-renderer\", \"\");"))
            assertTrue("${tpl.id} userJs must clear stale FPP flag", userJs.contains("user_pref(\"privacy.fingerprintingProtection\", false);"))
        }

        // Verify 200 batch-generated profiles have zero seed/session collision & clean JSON backup round-trip
        val seeds = HashSet<Long>()
        val sessions = HashSet<String>()
        val batch = (1..200).map { i ->
            val dev = DeviceTemplates.randomAndroidDevice()
            val fp = DeviceTemplates.applyTemplate(FingerprintConfig(), dev, regenerateSeed = true)
            val sid = generateSessionToken(10)
            seeds.add(fp.seed)
            sessions.add(sid)
            BrowserProfile(
                name = "Batch-$i",
                proxyBinding = ProfileProxyBinding(templateSessionId = sid),
                fingerprint = fp
            )
        }
        assertEquals("200 batch seeds must be unique", 200, seeds.size)
        assertEquals("200 batch session tokens must be unique", 200, sessions.size)

        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val encoded = json.encodeToString(AppBackupBundle(profiles = batch))
        assertTrue("Encoded backup must preserve zeroJsHookMode:true", encoded.contains("\"zeroJsHookMode\":true"))
        val decoded = json.decodeFromString<AppBackupBundle>(encoded)
        assertEquals(200, decoded.profiles.size)
        assertTrue(decoded.profiles.all { DeviceTemplates.isFirefoxNativeConsistent(it.fingerprint) && it.fingerprint.zeroJsHookMode })
    }

    @Test
    fun stressLocalAndIpv6PortScanProtection() {
        val mustBlock = listOf(
            "127.0.0.1", "127.255.255.254", "localhost", "sub.localhost",
            "0.0.0.0", "::1", "[::1]", "::",
            "10.0.0.1", "10.255.0.1",
            "192.168.0.1", "192.168.100.55",
            "172.16.0.1", "172.31.255.254",
            "169.254.169.254",
            "fe80::1", "[fe80::1]", "fc00::1", "fd12:3456::1",
            "::ffff:127.0.0.1", "::ffff:192.168.1.1", "::ffff:10.0.0.5"
        )
        for (target in mustBlock) {
            assertTrue("MUST block local/LAN/IPv6 private target: $target", UpstreamDialer.isLocalOrPrivateTarget(target))
        }

        val mustAllow = listOf(
            "85.104.194.216", "1.1.1.1", "8.8.8.8", "172.15.0.1", "172.32.0.1",
            "192.167.1.1", "browserleaks.com", "pixelscan.net", "iphey.com", "us.arxlabs.io"
        )
        for (target in mustAllow) {
            assertFalse("MUST allow public target: $target", UpstreamDialer.isLocalOrPrivateTarget(target))
        }
    }

    @Test
    fun stressProxyParserFuzzingAnd50Rotations() {
        val messyBatch = """
            # comment line
            
            us.arxlabs.io:3010:t5z91184249-region-TR-sid-1f5wc15D-t-30:h2d4xajk
            socks5://user-session-abcd1234:pass@gate.decodo.com:7000
            http://1.2.3.4:8080|https://api.4gproxy.io/rotate?id=99
            bad_no_port
            1.2.3.4:99999
            1.2.3.4:0
            1.2.3.4:-5
            SOCKS5,5.6.7.8,1080,myuser-sessid-xyz999,mypass,csv-node,https://refresh.me/ok
        """.trimIndent()

        val parsed = ProxyParser.parseBatch(messyBatch)
        assertEquals("Should parse exactly 4 valid lines and skip 4 malformed/empty lines", 4, parsed.size)

        // 50 consecutive session rotations on ArxLabs format must produce 50 unique usernames
        val seen = HashSet<String>()
        var curUser = "t5z91184249-region-TR-sid-1f5wc15D-t-30"
        for (i in 1..50) {
            assertTrue(ProxyParser.hasEmbeddedSessionToken(curUser, "h2d4xajk"))
            val (nextU, _, rotated) = ProxyParser.rotateEmbeddedSession(curUser, "h2d4xajk")
            assertTrue("Rotation $i failed", rotated)
            assertTrue("Must preserve region-TR and -t-30", nextU.startsWith("t5z91184249-region-TR-sid-") && nextU.endsWith("-t-30"))
            assertTrue("Rotation $i collided: $nextU", seen.add(nextU))
            curUser = nextU
        }
        assertEquals(50, seen.size)
    }
}
