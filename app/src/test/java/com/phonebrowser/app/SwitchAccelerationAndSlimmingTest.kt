package com.phonebrowser.app

import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.unit.dp
import com.phonebrowser.app.browser.BrowserSlotManager
import com.phonebrowser.app.browser.BrowserSwitchStateTracker
import com.phonebrowser.app.browser.GeckoConfigBuilder
import com.phonebrowser.app.browser.IpCollisionException
import com.phonebrowser.app.browser.RunningChildProcess
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.DynamicApiPool
import com.phonebrowser.app.data.model.ExitIpInfo
import com.phonebrowser.app.data.model.IpCheckChannel
import com.phonebrowser.app.data.model.ProfileProxyBinding
import com.phonebrowser.app.data.model.ProxyBindingMode
import com.phonebrowser.app.data.model.ProxyProtocol
import com.phonebrowser.app.data.model.ResolvedProxyEndpoint
import com.phonebrowser.app.data.model.SavedTabRecord
import com.phonebrowser.app.data.model.WindowPreferences
import com.phonebrowser.app.data.model.WorkspaceContainerState
import com.phonebrowser.app.proxy.ProxyChecker
import com.phonebrowser.app.proxy.ProxyManager
import com.phonebrowser.app.proxy.UpstreamDialer
import com.phonebrowser.app.ui.theme.AppIcons
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class SwitchAccelerationAndSlimmingTest {

    @Test
    fun precheckCacheHitsWithinTtlExpiresAt25sAndInvalidatesOnEndpointOrNetworkEpochChange() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_precheck_cache").toFile()
        val repo = createTestRepository(tempRoot)
        val nowMs = AtomicLong(1_700_000_000_000L)
        val checkCalls = AtomicInteger(0)
        val currentIp = ConcurrentHashMap(mapOf("user-A" to okExitIp("85.104.194.10", "TR", "Istanbul")))

        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { ep, _ ->
                checkCalls.incrementAndGet()
                currentIp[ep.username] ?: okExitIp("198.51.100.9", "US")
            },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L,
            clock = { nowMs.get() },
            precheckCacheTtlMs = 25_000L,
            prewarmMinIntervalMs = 12_000L
        )

        try {
            val profile = BrowserProfile(
                id = "cache-A",
                name = "Cache-A",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL,
                    host = "proxy.example.test",
                    port = 1080,
                    username = "user-A",
                    password = "pw"
                )
            )
            repo.saveProfile(profile)

            // 1. Cold check -> invokes endpointChecker once & populates 25s cache
            val (port1, exit1) = pm.prepareProfileTunnel(profile, slotIndex = 0, persistExitIp = false)
            assertTrue(port1 > 0)
            assertEquals("85.104.194.10", exit1?.ip)
            assertEquals(1, checkCalls.get())
            pm.stopTunnel(profile.id)

            // 2. Within 25s TTL (+24_999ms) -> cache HIT, zero extra endpointChecker calls!
            nowMs.addAndGet(24_999L)
            val (port2, exit2) = pm.prepareProfileTunnel(profile, slotIndex = 0, persistExitIp = false)
            assertTrue(port2 > 0)
            assertEquals("85.104.194.10", exit2?.ip)
            assertEquals("Must hit short-TTL cache within 25s", 1, checkCalls.get())
            pm.stopTunnel(profile.id)

            // 3. Past 25s TTL (+1ms => total 25_000ms) -> cache EXPIRED, must re-check live!
            nowMs.addAndGet(1L)
            currentIp["user-A"] = okExitIp("85.104.194.22", "TR", "Ankara")
            val (_, exit3) = pm.prepareProfileTunnel(profile, slotIndex = 0, persistExitIp = false)
            assertEquals("85.104.194.22", exit3?.ip)
            assertEquals("Expired cache at 25s MUST trigger live check", 2, checkCalls.get())
            pm.stopTunnel(profile.id)

            // 4. Within TTL, bumpNetworkEpoch() -> MUST invalidate immediately!
            nowMs.addAndGet(5_000L)
            pm.bumpNetworkEpoch()
            val (_, exit4) = pm.prepareProfileTunnel(profile, slotIndex = 0, persistExitIp = false)
            assertEquals("85.104.194.22", exit4?.ip)
            assertEquals("networkEpoch bump MUST invalidate cache", 3, checkCalls.get())
            pm.stopTunnel(profile.id)

            // 5. Within TTL, mutating proxyBinding on profile (username/host) -> MUST invalidate!
            nowMs.addAndGet(2_000L)
            currentIp["user-A-new"] = okExitIp("198.51.100.77", "US", "Miami")
            val edited = profile.copy(
                proxyBinding = profile.proxyBinding.copy(username = "user-A-new")
            )
            repo.saveProfile(edited)
            val (_, exit5) = pm.prepareProfileTunnel(edited, slotIndex = 0, persistExitIp = false)
            assertEquals("198.51.100.77", exit5?.ip)
            assertEquals("Edited endpoint MUST invalidate cache", 4, checkCalls.get())
            pm.stopTunnel(profile.id)

            // 6. Within TTL, changing UpstreamDialer.globalPreProxy -> endpointSignature mismatch invalidates!
            nowMs.addAndGet(1_000L)
            val prevPreProxy = UpstreamDialer.globalPreProxy
            try {
                UpstreamDialer.globalPreProxy = ResolvedProxyEndpoint(
                    protocol = ProxyProtocol.SOCKS5,
                    host = "127.0.0.1",
                    port = 7890,
                    isDirect = false
                )
                pm.prepareProfileTunnel(edited, slotIndex = 0, persistExitIp = false)
                assertEquals("Changing globalPreProxy MUST invalidate signature", 5, checkCalls.get())
                pm.stopTunnel(profile.id)
            } finally {
                UpstreamDialer.globalPreProxy = prevPreProxy
            }
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun prewarmOnlyTargetsTopThreeSuspendedContainersNeverMutatesApiPoolsAndStillEnforcesAllGuards() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_prewarm_guards").toFile()
        val repo = createTestRepository(tempRoot)
        val filesDir = File(tempRoot, "files")
        val cacheDir = File(tempRoot, "cache")
        val platform = FakeSlotPlatformAdapter(filesDir = filesDir, cacheDir = cacheDir)
        val nowMs = AtomicLong(1_700_000_000_000L)

        val checkedUsers = CopyOnWriteArrayList<String>()
        val apiPoolFetchCalls = AtomicInteger(0)
        val ipByUser = ConcurrentHashMap(
            mapOf(
                "u-active" to okExitIp("85.104.194.10", "TR"),
                "u-s1" to okExitIp("198.51.100.11", "US"),
                "u-s2" to okExitIp("198.51.100.12", "DE"),
                "u-s3" to okExitIp("198.51.100.13", "GB"),
                "u-s4-oldest" to okExitIp("198.51.100.14", "FR"),
                "u-closed" to okExitIp("198.51.100.15", "JP"),
                "u-guard-ip" to okExitIp("9.9.9.9", "US"),
                "u-collide" to okExitIp("85.104.194.10", "TR") // Same IP as ACTIVE!
            )
        )

        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { ep, _ ->
                checkedUsers.add(ep.username)
                ipByUser[ep.username] ?: okExitIp("198.51.100.99", "US")
            },
            apiPoolFetcher = {
                apiPoolFetchCalls.incrementAndGet()
                Result.success(
                    ResolvedProxyEndpoint(
                        protocol = ProxyProtocol.SOCKS5,
                        host = "api.proxy.test",
                        port = 1080,
                        username = "u-api-fetched",
                        password = "pw",
                        isDirect = false
                    )
                )
            },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L,
            clock = { nowMs.get() },
            precheckCacheTtlMs = 25_000L,
            prewarmMinIntervalMs = 12_000L
        )
        val sm = BrowserSlotManager(
            platform = platform,
            repository = repo,
            proxyManager = pm,
            gracefulShutdownTimeoutMs = 50L,
            shutdownPollIntervalMs = 5L,
            forceKillVerifyTimeoutMs = 30L,
            forceKillPollIntervalMs = 5L,
            clock = { nowMs.get() }
        )

        try {
            fun manualProf(
                id: String,
                user: String,
                prefs: WindowPreferences = WindowPreferences(),
                lastIp: ExitIpInfo? = null
            ) = BrowserProfile(
                id = id,
                name = id,
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL,
                    host = "$id.proxy.test",
                    port = 1080,
                    username = user,
                    password = "pw",
                    lastExitIp = lastIp
                ),
                preferences = prefs
            )

            val pS4Oldest = manualProf("p-s4", "u-s4-oldest")
            val pS3 = manualProf("p-s3", "u-s3")
            val pS2 = manualProf("p-s2", "u-s2")
            val pS1 = manualProf("p-s1", "u-s1")
            val pActive = manualProf("p-active", "u-active")
            val pClosed = manualProf("p-closed", "u-closed")

            val apiPool = DynamicApiPool(id = "pool-1", name = "Pool1", apiUrl = "https://api.test/get")
            repo.saveDynamicApiPool(apiPool)
            val pUnpinnedApi = BrowserProfile(
                id = "p-api-unpinned",
                name = "UnpinnedApi",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.DYNAMIC_API_POOL,
                    dynamicApiPoolId = apiPool.id,
                    pinnedEndpoint = null
                )
            )
            val pIpGuard = manualProf(
                id = "p-ip-guard",
                user = "u-guard-ip",
                prefs = WindowPreferences(stopOpenOnIpChange = true),
                lastIp = okExitIp("1.1.1.1", "US")
            )
            val pCollide = manualProf("p-collide", "u-collide")

            listOf(pS4Oldest, pS3, pS2, pS1, pActive, pClosed, pUnpinnedApi, pIpGuard, pCollide)
                .forEach { repo.saveProfile(it) }

            // Open in order so SUSPENDED recency order is: pS1 (newest), pS2, pS3, pS4Oldest (oldest); pActive is ACTIVE
            for (p in listOf(pS4Oldest, pS3, pS2, pS1, pActive)) {
                nowMs.addAndGet(1_000L)
                assertTrue(sm.launchProfileInternal(profile = p).isSuccess)
            }

            // Advance past 25s TTL so all prior launch caches expire cleanly before testing prewarm
            nowMs.addAndGet(30_000L)
            checkedUsers.clear()

            // Verify read-only prewarm on unpinned DYNAMIC_API_POOL NEVER invokes apiPoolFetcher!
            val unpinnedJobs = pm.prewarmSuspendedContainers(listOf(pUnpinnedApi))
            assertTrue("Unpinned DYNAMIC_API_POOL must be skipped by read-only prewarm", unpinnedJobs.isEmpty())
            assertEquals("Prewarm must NEVER fetch from dynamic API pool", 0, apiPoolFetchCalls.get())

            // Trigger GET /containers -> should prewarm ONLY top 3 most recent SUSPENDED (pS1, pS2, pS3)
            val resp = sm.buildContainerListResponse(pActive.id)
            assertTrue(resp.ok)

            // Wait briefly for the 3 background prewarm checks to complete
            var waited = 0
            while (checkedUsers.size < 3 && waited < 40) {
                delay(15L)
                waited++
            }
            assertEquals(
                "Only top 3 most recent SUSPENDED containers may be prewarmed (never ACTIVE, 4th SUSPENDED, or CLOSED)",
                setOf("u-s1", "u-s2", "u-s3"),
                checkedUsers.toSet()
            )
            assertFalse("Oldest 4th SUSPENDED container must not be prewarmed", checkedUsers.contains("u-s4-oldest"))
            assertFalse("CLOSED container must NEVER be prewarmed", checkedUsers.contains("u-closed"))
            assertFalse("ACTIVE container must not be prewarmed", checkedUsers.contains("u-active"))

            // Rate-limit: immediate second GET /containers within 12s must NOT re-check!
            nowMs.addAndGet(3_000L)
            sm.buildContainerListResponse(pActive.id)
            delay(50L)
            assertEquals("Rate-limited repeat GET /containers must not fire duplicate checks", 3, checkedUsers.size)

            // Resuming prewarmed SUSPENDED pS1 uses the cached prewarm result with ZERO additional network check!
            val checksBeforeResume = checkedUsers.size
            val resumeRes = sm.launchProfileInternal(profile = pS1)
            assertTrue(resumeRes.isSuccess)
            assertEquals("Switching to prewarmed pS1 must hit 25s cache (0 extra checks)", checksBeforeResume, checkedUsers.size)
            assertEquals(WorkspaceContainerState.ACTIVE, sm.getWorkspaceState(pS1.id))

            // Switch back to pActive so pActive (85.104.194.10) is ACTIVE again
            assertTrue(sm.launchProfileInternal(profile = pActive).isSuccess)

            // Populate cache for pIpGuard and pCollide, then verify BOTH security guards STILL block!
            val prewarmGuardJobs = pm.prewarmSuspendedContainers(listOf(pIpGuard, pCollide), maxCount = 2)
            prewarmGuardJobs.forEach { it.await() }
            val checksBeforeGuards = checkedUsers.size

            val ipChangeRes = sm.launchProfileInternal(profile = pIpGuard)
            assertTrue("stopOpenOnIpChange MUST still block even on precheck cache hit", ipChangeRes.isFailure)
            assertTrue(ipChangeRes.exceptionOrNull()?.message.orEmpty().contains("IP 变化"))
            assertEquals("Cache hit used while guard still blocked", checksBeforeGuards, checkedUsers.size)

            val collisionRes = sm.launchProfileInternal(profile = pCollide)
            assertTrue("Exact-IP collision guard MUST still hard-block even on precheck cache hit", collisionRes.isFailure)
            assertTrue(collisionRes.exceptionOrNull() is IpCollisionException)
            assertEquals("Cache hit used while exact-IP guard still blocked", checksBeforeGuards, checkedUsers.size)
            assertEquals("Active container must remain untouched after collision block", WorkspaceContainerState.ACTIVE, sm.getWorkspaceState(pActive.id))
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun proxyCheckerRacesDualHttpsProvidersCancelsSlowSocketAndHonorsExplicitSingleChannel() = runBlocking {
        val dummyEndpoint = ResolvedProxyEndpoint(
            protocol = ProxyProtocol.SOCKS5,
            host = "127.0.0.1",
            port = 1080,
            isDirect = false
        )

        // 1. Default channel (IPWHO_IS) races IPWHO_IS & IPINFO in parallel -> fastest wins immediately
        //    and slower worker's socket is closed!
        val slowSocketClosed = AtomicBoolean(false)
        val slowFakeSocket = object : Socket() {
            override fun close() {
                slowSocketClosed.set(true)
                super.close()
            }
        }
        val slowStarted = CompletableDeferred<Unit>()
        val startedChannels = CopyOnWriteArrayList<IpCheckChannel>()

        val t0 = System.nanoTime()
        val fastResult = ProxyChecker.checkEndpointWithExecutor(
            endpoint = dummyEndpoint,
            channel = IpCheckChannel.IPWHO_IS
        ) { _, ch, _, registerSocket ->
            startedChannels.add(ch)
            when (ch) {
                IpCheckChannel.IPWHO_IS -> {
                    registerSocket(slowFakeSocket)
                    slowStarted.complete(Unit)
                    delay(5_000L) // very slow provider
                    okExitIp("1.1.1.1", "US")
                }
                IpCheckChannel.IPINFO -> {
                    slowStarted.await()
                    delay(20L)
                    okExitIp("85.104.194.216", "TR", "Istanbul", "Europe/Istanbul")
                }
                IpCheckChannel.IP_API -> error("IP_API should not be called when HTTPS race succeeded")
            }
        }
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L

        assertTrue(fastResult.isSuccess)
        assertEquals("85.104.194.216", fastResult.ip)
        assertEquals(setOf(IpCheckChannel.IPWHO_IS, IpCheckChannel.IPINFO), startedChannels.toSet())
        assertTrue("Race must return immediately on fastest HTTPS response (took ${elapsedMs}ms)", elapsedMs < 1_500L)
        assertTrue("Losing worker's socket MUST be closed immediately to prevent connection leak", slowSocketClosed.get())

        // 2. When one HTTPS provider fails immediately, the parallel peer still succeeds without calling IP_API
        val stage2Channels = CopyOnWriteArrayList<IpCheckChannel>()
        val oneFailRes = ProxyChecker.checkEndpointWithExecutor(
            endpoint = dummyEndpoint,
            channel = IpCheckChannel.IPWHO_IS
        ) { _, ch, _, _ ->
            stage2Channels.add(ch)
            when (ch) {
                IpCheckChannel.IPWHO_IS -> error("ipwho.is HTTP 429")
                IpCheckChannel.IPINFO -> {
                    delay(25L)
                    okExitIp("198.51.100.44", "DE", "Frankfurt")
                }
                IpCheckChannel.IP_API -> error("IP_API should not run when IPINFO succeeds")
            }
        }
        assertTrue(oneFailRes.isSuccess)
        assertEquals("198.51.100.44", oneFailRes.ip)
        assertFalse(stage2Channels.contains(IpCheckChannel.IP_API))

        // 3. When BOTH HTTPS providers fail, falls back cleanly to IP_API
        val fallbackRes = ProxyChecker.checkEndpointWithExecutor(
            endpoint = dummyEndpoint,
            channel = IpCheckChannel.IPWHO_IS
        ) { _, ch, _, _ ->
            when (ch) {
                IpCheckChannel.IPWHO_IS -> error("ipwho.is timeout")
                IpCheckChannel.IPINFO -> failExitIp("ipinfo rate limited")
                IpCheckChannel.IP_API -> okExitIp("203.0.113.88", "GB", "London")
            }
        }
        assertTrue(fallbackRes.isSuccess)
        assertEquals("203.0.113.88", fallbackRes.ip)

        // 4. Explicit non-default channel (IP_API) is honored FIRST alone (never racing other channels unless it fails)
        val explicitCalls = CopyOnWriteArrayList<IpCheckChannel>()
        val explicitRes = ProxyChecker.checkEndpointWithExecutor(
            endpoint = dummyEndpoint,
            channel = IpCheckChannel.IP_API
        ) { _, ch, _, _ ->
            explicitCalls.add(ch)
            okExitIp("198.51.100.5", "JP", "Tokyo")
        }
        assertTrue(explicitRes.isSuccess)
        assertEquals(listOf(IpCheckChannel.IP_API), explicitCalls.toList())

        // 5. All channels fail -> returns error ExitIpInfo
        val allFail = ProxyChecker.checkEndpointWithExecutor(
            endpoint = dummyEndpoint,
            channel = IpCheckChannel.IPINFO
        ) { _, ch, _, _ ->
            error("${ch.label} unreachable")
        }
        assertFalse(allFail.isSuccess)
        assertNotNull(allFail.error)
    }

    @Test
    fun slotClosedDeferredWakesShutdownImmediatelyAndReapsAllChildrenBeforeTempCleanup() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_slot_closed_wakeup").toFile()
        val repo = createTestRepository(tempRoot)
        val filesDir = File(tempRoot, "files")
        val cacheDir = File(tempRoot, "cache")
        val platform = FakeSlotPlatformAdapter(filesDir = filesDir, cacheDir = cacheDir)

        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { ep, _ ->
                if (ep.username == "uA") okExitIp("85.104.194.10", "TR")
                else okExitIp("198.51.100.20", "US")
            },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L
        )
        // Deliberately huge 2_000ms shutdownPollIntervalMs: without CompletableDeferred wakeup,
        // graceful shutdown would wait >= 2_000ms for the next poll!
        val sm = BrowserSlotManager(
            platform = platform,
            repository = repo,
            proxyManager = pm,
            gracefulShutdownTimeoutMs = 6_000L,
            shutdownPollIntervalMs = 2_000L,
            forceKillVerifyTimeoutMs = 500L,
            forceKillPollIntervalMs = 20L
        )

        try {
            val profA = BrowserProfile(
                id = "wake-A",
                name = "Wake-A",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hA", port = 1080, username = "uA", password = "pw")
            )
            val profB = BrowserProfile(
                id = "wake-B",
                name = "Wake-B",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hB", port = 1080, username = "uB", password = "pw")
            )
            repo.saveProfile(profA)
            repo.saveProfile(profB)

            assertTrue(sm.launchProfileInternal(profile = profA).isSuccess)

            // Keep processes alive on close broadcast, simulating realistic Android behavior:
            // :browser0 finishes flushing in 30ms, posts /slot_closed, then exits while :crashhelper & :media linger as cch+5 CEM.
            platform.autoExitChildrenOnCloseBroadcast = false
            platform.runningProcesses.clear()
            platform.runningProcesses.addAll(
                listOf(
                    RunningChildProcess(4001, "com.phonebrowser.app:browser0"),
                    RunningChildProcess(4002, "com.phonebrowser.app:crashhelper"),
                    RunningChildProcess(4003, "com.phonebrowser.app:media")
                )
            )
            val geckoTemp = File(platform.cacheDir, "gecko_temp").apply { mkdirs() }
            val tempFile = File(geckoTemp, "leftover.tmp").apply { writeText("junk") }

            val wakeupJob = launch(Dispatchers.IO) {
                while (platform.closeBroadcasts.isEmpty()) {
                    delay(5L)
                }
                delay(30L)
                // Simulate :browser0 posting /slot_closed and exiting while CEM children remain
                platform.runningProcesses.removeIf { it.pid == 4001 }
                sm.releaseSlot(profA.id, 0)
            }

            val t0 = System.nanoTime()
            val switchRes = sm.launchProfileInternal(profile = profB)
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
            wakeupJob.join()

            assertTrue(switchRes.isSuccess)
            assertTrue(
                "/slot_closed CompletableDeferred MUST wake shutdown far faster than 2000ms poll interval (took ${elapsedMs}ms)",
                elapsedMs < 1_000L
            )
            assertTrue(
                "Lingering CEM children (:crashhelper & :media) MUST be reaped before gecko_temp cleanup",
                platform.killedPids.containsAll(listOf(4002, 4003))
            )
            assertFalse("Shared gecko_temp MUST be cleaned once 0 Gecko children remain", tempFile.exists())
            assertEquals(WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profA.id))
            assertEquals(WorkspaceContainerState.ACTIVE, sm.getWorkspaceState(profB.id))
            assertTrue(
                "active_locales.txt must be written for target container",
                GeckoConfigBuilder.readActiveLocalesFile(platform.filesDir).isNotEmpty()
            )
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun appIconsSmokeCheckAndGeckoInProcessWebExtensionPrefDualWrite() {
        val icons = AppIcons.allIcons
        assertEquals("Expected all 48 in-app Material Outlined icons", 48, icons.size)

        val expectedAutoMirrored = setOf("ArrowBackIos", "ArrowForward", "ArrowForwardIos", "OpenInNew")
        for ((name, vec) in icons) {
            assertEquals("$name width must be 24dp", 24.dp, vec.defaultWidth)
            assertEquals("$name height must be 24dp", 24.dp, vec.defaultHeight)
            assertEquals("$name viewportWidth must be 24f", 24f, vec.viewportWidth, 0.001f)
            assertEquals("$name viewportHeight must be 24f", 24f, vec.viewportHeight, 0.001f)
            assertEquals(
                "$name autoMirror flag mismatch",
                name in expectedAutoMirrored,
                vec.autoMirror
            )
            assertTrue("$name must contain at least one vector path", vec.root.size >= 1)
            val firstPath = vec.root[0] as? VectorPath
            assertNotNull("$name first node must be a VectorPath", firstPath)
            assertTrue("$name pathData must be non-empty", firstPath!!.pathData.isNotEmpty())
        }

        // Verify singleton caching returns identical instances on repeated access
        assertSame(AppIcons.Layers, AppIcons.Layers)
        assertSame(AppIcons.ArrowBackIos, AppIcons.ArrowBackIos)

        // Verify GeckoConfigBuilder dual-writes extensions.webextensions.remote = false in BOTH YAML & user.js
        val profile = BrowserProfile(id = "ext-proc-check", name = "ExtProcCheck")
        val tempRoot = kotlin.io.path.createTempDirectory("pb_ext_pref").toFile()
        try {
            val repo = createTestRepository(tempRoot)
            val pm = ProxyManager(repo)
            val payload = pm.buildRuntimePayload(profile, okExitIp("198.51.100.1", "US"), 10808)
            val yaml = GeckoConfigBuilder.buildYaml(profile, payload, File(tempRoot, "profile"))
            val userJs = GeckoConfigBuilder.buildUserJs(profile, payload)
            assertTrue("YAML must disable separate extensions process", yaml.contains("extensions.webextensions.remote: false"))
            assertTrue("user.js must dual-write extensions.webextensions.remote = false", userJs.contains("""user_pref("extensions.webextensions.remote", false);"""))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun unrelatedDelayedSlotClosedMustNotPrematurelyWakeOrKillActiveContainerShutdown() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_slot_closed_wrong_id").toFile()
        val repo = createTestRepository(tempRoot)
        val filesDir = File(tempRoot, "files")
        val cacheDir = File(tempRoot, "cache")
        val platform = FakeSlotPlatformAdapter(filesDir = filesDir, cacheDir = cacheDir)

        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { ep, _ ->
                if (ep.username == "uA") okExitIp("85.104.194.10", "TR")
                else okExitIp("198.51.100.20", "US")
            },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L
        )
        val sm = BrowserSlotManager(
            platform = platform,
            repository = repo,
            proxyManager = pm,
            gracefulShutdownTimeoutMs = 3_000L,
            shutdownPollIntervalMs = 500L,
            forceKillVerifyTimeoutMs = 300L,
            forceKillPollIntervalMs = 20L
        )

        try {
            val profA = BrowserProfile(
                id = "active-A",
                name = "Active-A",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hA", port = 1080, username = "uA", password = "pw")
            )
            val profB = BrowserProfile(
                id = "target-B",
                name = "Target-B",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hB", port = 1080, username = "uB", password = "pw")
            )
            repo.saveProfile(profA)
            repo.saveProfile(profB)

            assertTrue(sm.launchProfileInternal(profile = profA).isSuccess)

            platform.autoExitChildrenOnCloseBroadcast = false
            platform.runningProcesses.clear()
            platform.runningProcesses.add(RunningChildProcess(4101, "com.phonebrowser.app:browser0"))

            val helperJob = launch(Dispatchers.IO) {
                while (platform.closeBroadcasts.isEmpty()) {
                    delay(5L)
                }
                // 20ms in: a delayed /slot_closed arrives for an UNRELATED stale profile!
                // Must NOT wake shutdown for active-A or force-kill pid 4101!
                delay(20L)
                sm.releaseSlot("stale-previous-profile", 0)

                // Keep :browser0 alive for 180ms while active-A flushes SQLite/tabs/cookies
                delay(180L)
                assertFalse(
                    ":browser0 (4101) MUST NOT be force-killed while active-A is still flushing after an unrelated /slot_closed",
                    platform.killedPids.contains(4101)
                )

                // Now active-A finishes cleanly and sends its own /slot_closed
                platform.runningProcesses.removeIf { it.pid == 4101 }
                sm.releaseSlot(profA.id, 0)
            }

            val t0 = System.nanoTime()
            val switchRes = sm.launchProfileInternal(profile = profB)
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
            helperJob.join()

            assertTrue(switchRes.isSuccess)
            assertFalse("Active :browser0 should exit gracefully, never SIGKILLed early", platform.killedPids.contains(4101))
            assertTrue("Should still wake immediately on matching active-A /slot_closed (took ${elapsedMs}ms)", elapsedMs < 1_000L)
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun browserSwitchStateTrackerDeduplicatesTabsAndInvalidatesPreSwitchStateOnResumeOrNavigation() {
        val nowMs = AtomicLong(10_000L)
        val tracker = BrowserSwitchStateTracker(clockMs = { nowMs.get() })

        val tab1 = SavedTabRecord(id = "t1", url = "https://example.com", title = "Example", isStartPage = false, sessionStateJson = "{s1}")
        val tab1Updated = tab1.copy(sessionStateJson = "{s2}")

        // 1. Tab snapshot deduplication (simulating launchContainerSwitch -> onPause -> onStop -> shutdownProfileProcess)
        assertFalse(tracker.shouldSkipSaveTabs(listOf(tab1), 0))
        tracker.markTabsSaved(listOf(tab1), 0)
        repeat(4) {
            assertTrue("Unchanged tab snapshot must be deduplicated", tracker.shouldSkipSaveTabs(listOf(tab1), 0))
        }
        assertFalse("Changed sessionStateJson must trigger write", tracker.shouldSkipSaveTabs(listOf(tab1Updated), 0))
        assertFalse("Changed activeIndex must trigger write", tracker.shouldSkipSaveTabs(listOf(tab1), 1))

        // Clear-snapshot deduplication and transition back to saved
        assertFalse(tracker.shouldSkipClearTabs())
        tracker.markTabsCleared()
        assertTrue(tracker.shouldSkipClearTabs())
        assertFalse("After clear, saving previous tab1 must NOT be skipped", tracker.shouldSkipSaveTabs(listOf(tab1), 0))

        // 2. Pre-switch cookie export overlap + join + failure + resume invalidation
        tracker.recordSessionFlush()
        assertTrue(tracker.isSessionRecentlyFlushedForPause())
        assertTrue(tracker.isSessionRecentlyFlushedForShutdown())

        assertTrue(tracker.tryBeginPreSwitchCookieExport("req-1"))
        assertFalse("Duplicate begin while in-flight must be ignored", tracker.tryBeginPreSwitchCookieExport("req-2"))
        assertEquals(BrowserSwitchStateTracker.ShutdownCookieAction.JOIN_IN_FLIGHT, tracker.decideShutdownCookieAction())

        // Failed pre-switch export (savedToMain = false) must NEVER be treated as fresh
        assertTrue(tracker.completePreSwitchCookieExport("req-1", savedToMain = false))
        assertFalse(tracker.hasFreshPreSwitchCookieExport())
        assertEquals(BrowserSwitchStateTracker.ShutdownCookieAction.EXPORT_NOW, tracker.decideShutdownCookieAction())

        // Successful pre-switch export -> SKIP_FRESH within 5s
        assertTrue(tracker.tryBeginPreSwitchCookieExport("req-3"))
        nowMs.addAndGet(100L)
        assertTrue(tracker.completePreSwitchCookieExport("req-3", savedToMain = true))
        assertTrue(tracker.hasFreshPreSwitchCookieExport())
        assertEquals(BrowserSwitchStateTracker.ShutdownCookieAction.SKIP_FRESH, tracker.decideShutdownCookieAction())

        // Returning to BrowserActivity after a blocked/failed switch (onResume) MUST invalidate pre-switch state!
        nowMs.addAndGet(500L)
        tracker.onActivityResumed()
        assertFalse("onResume must invalidate prior pre-switch cookie export", tracker.hasFreshPreSwitchCookieExport())
        assertFalse("onResume must invalidate prior session flush mark", tracker.isSessionRecentlyFlushedForShutdown())
        assertEquals(BrowserSwitchStateTracker.ShutdownCookieAction.EXPORT_NOW, tracker.decideShutdownCookieAction())

        // Post-navigation invalidation while export is in-flight or fresh
        assertTrue(tracker.tryBeginPreSwitchCookieExport("req-4"))
        nowMs.addAndGet(50L)
        tracker.recordNavigation()
        assertEquals(
            "New navigation after pre-switch export started must force fresh export",
            BrowserSwitchStateTracker.ShutdownCookieAction.EXPORT_NOW,
            tracker.decideShutdownCookieAction()
        )
        assertEquals("req-4", tracker.abortInFlightPreSwitchCookieExport())
        assertNull(tracker.abortInFlightPreSwitchCookieExport())
        assertFalse(tracker.inFlightSwitchCookieExport)

        // Fresh export expires past 5_000ms
        assertTrue(tracker.tryBeginPreSwitchCookieExport("req-5"))
        assertTrue(tracker.completePreSwitchCookieExport("req-5", savedToMain = true))
        nowMs.addAndGet(5_001L)
        assertFalse(tracker.hasFreshPreSwitchCookieExport())
        assertEquals(BrowserSwitchStateTracker.ShutdownCookieAction.EXPORT_NOW, tracker.decideShutdownCookieAction())
    }

    @Test
    fun deleteProfileInvalidatesCacheCoalesceRejectsExpiredEntryAndProxyCheckerSurfacesHttpErrors() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_cache_hygiene").toFile()
        val repo = createTestRepository(tempRoot)
        val nowMs = AtomicLong(1_700_000_000_000L)
        val checkCalls = AtomicInteger(0)
        val gate = CompletableDeferred<Unit>()

        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { ep, _ ->
                val callNum = checkCalls.incrementAndGet()
                if (callNum == 1 && ep.username == "u-slow") {
                    gate.await()
                }
                okExitIp("198.51.100.$callNum", "US", "New York")
            },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L,
            clock = { nowMs.get() },
            precheckCacheTtlMs = 25_000L,
            prewarmMinIntervalMs = 12_000L
        )

        try {
            // 1. deleteProfile() must invalidate cached precheck entry
            val pDel = BrowserProfile(
                id = "del-prof",
                name = "DelProf",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "h", port = 1080, username = "u-del", password = "pw")
            )
            repo.saveProfile(pDel)
            pm.prepareProfileTunnel(pDel, slotIndex = 0, persistExitIp = false)
            pm.stopTunnel(pDel.id)
            assertEquals(1, checkCalls.get())

            repo.deleteProfile(pDel.id)
            repo.saveProfile(pDel)
            pm.prepareProfileTunnel(pDel, slotIndex = 0, persistExitIp = false)
            pm.stopTunnel(pDel.id)
            assertEquals("deleteProfile must invalidate precheck cache", 2, checkCalls.get())

            // 2. Coalesced prewarm whose cache entry is invalidated/expired must NOT return stale result
            checkCalls.set(0)
            val pSlow = BrowserProfile(
                id = "slow-prof",
                name = "SlowProf",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "h", port = 1080, username = "u-slow", password = "pw")
            )
            repo.saveProfile(pSlow)
            val prewarmJobs = pm.prewarmSuspendedContainers(listOf(pSlow))
            assertEquals(1, prewarmJobs.size)

            val launchDeferred = async(Dispatchers.IO) {
                pm.prepareProfileTunnel(pSlow, slotIndex = 0, persistExitIp = false)
            }
            delay(40L)
            // Bump epoch while prewarm is in-flight -> coalesced await must reject & trigger a fresh live check
            pm.bumpNetworkEpoch()
            gate.complete(Unit)
            val (_, exitAfterBump) = launchDeferred.await()
            pm.stopTunnel(pSlow.id)
            assertTrue(exitAfterBump?.isSuccess == true)
            assertTrue("Epoch bump during coalesced prewarm must trigger fresh check", checkCalls.get() >= 2)

            // 3. ProxyChecker surfaces non-2xx HTTP 429 and blank-IP JSON responses cleanly over real loopback proxy
            val fakeProxy = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
            val reqCounter = AtomicInteger(0)
            val serverJob = launch(Dispatchers.IO) {
                repeat(2) {
                    val client = runCatching { fakeProxy.accept() }.getOrNull() ?: return@launch
                    val seq = reqCounter.incrementAndGet()
                    launch(Dispatchers.IO) {
                        client.use { s ->
                            val input = s.getInputStream()
                            val buf = ByteArray(1024)
                            input.read(buf) // CONNECT request
                            val out = s.getOutputStream()
                            out.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
                            out.flush()
                            input.read(buf) // GET /json request
                            val resp = if (seq == 1) {
                                "HTTP/1.1 429 Too Many Requests\r\nContent-Type: text/plain\r\nConnection: close\r\n\r\nrate limited"
                            } else {
                                "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nConnection: close\r\n\r\n{\"status\":\"success\",\"query\":\"\"}"
                            }
                            out.write(resp.toByteArray(StandardCharsets.US_ASCII))
                            out.flush()
                        }
                    }
                }
            }
            try {
                val ep = ResolvedProxyEndpoint(
                    protocol = ProxyProtocol.HTTP,
                    host = "127.0.0.1",
                    port = fakeProxy.localPort,
                    isDirect = false
                )
                val http429Err = runCatching {
                    ProxyChecker.queryIpApi(ep, System.currentTimeMillis()) {}
                }.exceptionOrNull()
                assertNotNull(http429Err)
                assertTrue(
                    "HTTP 429 should be surfaced clearly (got: ${http429Err?.message})",
                    http429Err?.message.orEmpty().contains("HTTP 429")
                )

                val blankIpErr = runCatching {
                    ProxyChecker.queryIpApi(ep, System.currentTimeMillis()) {}
                }.exceptionOrNull()
                assertNotNull(blankIpErr)
                assertTrue(
                    "Blank IP response should be surfaced clearly (got: ${blankIpErr?.message})",
                    blankIpErr?.message.orEmpty().contains("未返回有效 IP")
                )
            } finally {
                runCatching { fakeProxy.close() }
                serverJob.cancel()
            }
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }
}
