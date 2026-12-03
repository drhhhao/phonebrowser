package com.phonebrowser.app

import com.phonebrowser.app.browser.BrowserSlotManager
import com.phonebrowser.app.browser.IpCollisionException
import com.phonebrowser.app.browser.RunningChildProcess
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.ContainerListResponse
import com.phonebrowser.app.data.model.ControlActionResponse
import com.phonebrowser.app.data.model.ExitIpInfo
import com.phonebrowser.app.data.model.FingerprintConfig
import com.phonebrowser.app.data.model.IpCollisionLevel
import com.phonebrowser.app.data.model.ProfileProxyBinding
import com.phonebrowser.app.data.model.ProxyBindingMode
import com.phonebrowser.app.data.model.ProxyNode
import com.phonebrowser.app.data.model.SavedTabRecord
import com.phonebrowser.app.data.model.SwitchStep
import com.phonebrowser.app.data.model.WindowPreferences
import com.phonebrowser.app.data.model.WorkspaceContainerState
import com.phonebrowser.app.data.storage.ProfileBrowserDataStore
import com.phonebrowser.app.proxy.ControlStatusResponse
import com.phonebrowser.app.proxy.ProxyManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

class WorkspaceSlotManagerTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun buildHarness(
        tempRoot: File,
        ipByHostOrUser: Map<String, ExitIpInfo>,
        directExitIp: ExitIpInfo = okExitIp("203.0.113.50", "CN", "Shanghai", "Asia/Shanghai"),
        nowMs: AtomicLong = AtomicLong(1_700_000_000_000L)
    ): Triple<com.phonebrowser.app.data.storage.ProfileRepository, ProxyManager, Pair<BrowserSlotManager, FakeSlotPlatformAdapter>> {
        val repo = createTestRepository(tempRoot)
        val filesDir = File(tempRoot, "files")
        val cacheDir = File(tempRoot, "cache")
        val platform = FakeSlotPlatformAdapter(filesDir = filesDir, cacheDir = cacheDir)
        val ipMap = ConcurrentHashMap(ipByHostOrUser)

        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { ep, _ ->
                if (ep.isDirect) directExitIp
                else ipMap[ep.username] ?: ipMap[ep.host] ?: okExitIp("198.51.100.1", "US")
            },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L,
            clock = { nowMs.get() }
        )
        val sm = BrowserSlotManager(
            platform = platform,
            repository = repo,
            proxyManager = pm,
            gracefulShutdownTimeoutMs = 50L,
            shutdownPollIntervalMs = 5L,
            forceKillVerifyTimeoutMs = 30L,
            forceKillPollIntervalMs = 5L,
            launchGracePeriodMs = 4_000L,
            clock = { nowMs.get() }
        )
        return Triple(repo, pm, sm to platform)
    }

    @Test
    fun fullWorkspaceThreeStateLifecycleAndWorkspaceResumeSkipsCleanupAndRandomFp() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_ws_lifecycle").toFile()
        val (repo, pm, pair) = buildHarness(
            tempRoot,
            mapOf(
                "user-A" to okExitIp("85.104.194.10", "TR", "Istanbul", "Europe/Istanbul"),
                "user-B" to okExitIp("198.51.100.20", "US", "New York", "America/New_York")
            )
        )
        val (sm, platform) = pair

        try {
            val profileA = BrowserProfile(
                id = "prof-A",
                name = "TR-Container",
                fingerprint = FingerprintConfig(seed = 111_222_333L),
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL,
                    host = "tr.proxy.test",
                    port = 1080,
                    username = "user-A",
                    password = "pw"
                ),
                preferences = WindowPreferences(
                    randomFingerprintOnLaunch = true,
                    clearCacheOnLaunch = true,
                    clearCookieOnLaunch = true,
                    clearLocalStorageOnLaunch = true,
                    keepTabsOnClose = false
                )
            )
            val profileB = BrowserProfile(
                id = "prof-B",
                name = "US-Container",
                fingerprint = FingerprintConfig(seed = 444_555_666L),
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL,
                    host = "us.proxy.test",
                    port = 1080,
                    username = "user-B",
                    password = "pw"
                )
            )
            repo.saveProfile(profileA)
            repo.saveProfile(profileB)

            // Seed cacheDir/<id>/cache2 and profileDir/cache2 + startupCache to verify COLD_OPEN cleanup fix
            val aCache2 = File(platform.cacheDir, "${profileA.id}/cache2").apply { mkdirs() }
            File(aCache2, "entry.bin").writeText("cached")
            val aGeckoDir = repo.getProfileGeckoDir(profileA.id)
            File(aGeckoDir, "startupCache").apply { mkdirs() }.let { File(it, "sc.bin").writeText("sc") }
            File(aGeckoDir, "cookies.sqlite").writeText("old-cookies")

            assertEquals(WorkspaceContainerState.CLOSED, sm.getWorkspaceState(profileA.id))

            // 1. CLOSED -> ACTIVE (COLD_OPEN): cleans cacheDir/<id>/cache2, startupCache, cookies & randomizes seed
            val resA = sm.launchProfileInternal(profile = profileA)
            assertTrue(resA.isSuccess)
            assertEquals(WorkspaceContainerState.ACTIVE, sm.getWorkspaceState(profileA.id))
            assertFalse("COLD_OPEN clearCacheOnLaunch MUST delete cacheDir/<id>/cache2", aCache2.exists())
            assertFalse("COLD_OPEN clearCacheOnLaunch MUST delete startupCache", File(aGeckoDir, "startupCache").exists())
            assertFalse("COLD_OPEN clearCookieOnLaunch MUST delete cookies.sqlite", File(aGeckoDir, "cookies.sqlite").exists())
            val seedAfterColdOpen = repo.getProfile(profileA.id)!!.fingerprint.seed
            assertNotEquals("COLD_OPEN with randomFingerprintOnLaunch must randomize seed", 111_222_333L, seedAfterColdOpen)
            assertFalse("Cold open launchSpec must mark isWorkspaceResume=false", platform.launchedSpecs.last().isWorkspaceResume)

            // Recreate active session artifacts (simulating live browsing inside A) + orphan gecko_temp file
            aCache2.mkdirs()
            File(aCache2, "live_cache.bin").writeText("keep-on-resume")
            File(aGeckoDir, "cookies.sqlite").writeText("live-session-cookies")
            val geckoTemp = File(platform.cacheDir, "gecko_temp").apply { mkdirs() }
            val orphanZip = File(geckoTemp, "orphan_ext.zip").apply { writeText("146MB-junk") }

            // 2. Switch A -> B: A becomes SUSPENDED (keeps tabs via EXTRA_KEEP_TABS_FOR_SUSPEND=true!), gecko_temp cleaned, B becomes ACTIVE
            val progressSteps = mutableListOf<SwitchStep>()
            val resB = sm.launchProfileInternal(
                profile = profileB,
                onProgress = { progressSteps.add(it.step) }
            )
            assertTrue(resB.isSuccess)
            assertEquals(
                listOf(SwitchStep.PRECHECKING, SwitchStep.SUSPENDING_CURRENT, SwitchStep.LAUNCHING_TARGET, SwitchStep.COMPLETED),
                progressSteps
            )
            assertEquals(WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profileA.id))
            assertEquals(WorkspaceContainerState.ACTIVE, sm.getWorkspaceState(profileB.id))
            assertEquals(2, platform.launchedSpecs.last().workspaceCount)
            assertFalse("Shared gecko_temp MUST be cleaned during 0-Gecko-process gap", orphanZip.exists())

            // Verify targeted ACTION_CLOSE_SLOT broadcast preserved A's tabs despite keepTabsOnClose=false
            val closeRec = platform.closeBroadcasts.last()
            assertEquals(profileA.id, closeRec.targetProfileId)
            assertTrue("Suspending A MUST set keepTabsForSuspend=true", closeRec.keepTabsForSuspend)

            // Verify delayed /slot_closed arriving late for already-SUSPENDED A NEVER wipes A from workspace!
            sm.releaseSlot(profileA.id, 0)
            assertEquals("Late /slot_closed must not wipe SUSPENDED A", WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profileA.id))

            // 3. Switch back B -> A: A is SUSPENDED -> MUST auto-promote to WORKSPACE_RESUME!
            val resResumeA = sm.launchProfileInternal(profile = profileA)
            assertTrue(resResumeA.isSuccess)
            assertEquals(WorkspaceContainerState.ACTIVE, sm.getWorkspaceState(profileA.id))
            assertEquals(WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profileB.id))
            assertTrue("Resuming SUSPENDED A must set isWorkspaceResume=true", platform.launchedSpecs.last().isWorkspaceResume)
            assertEquals("WORKSPACE_RESUME MUST NOT re-randomize fingerprint seed", seedAfterColdOpen, repo.getProfile(profileA.id)!!.fingerprint.seed)
            assertTrue("WORKSPACE_RESUME MUST NOT clear cache2", File(aCache2, "live_cache.bin").exists())
            assertTrue("WORKSPACE_RESUME MUST NOT clear cookies.sqlite", File(aGeckoDir, "cookies.sqlite").exists())

            // 4. Close SUSPENDED B completely -> B becomes CLOSED while A stays ACTIVE untouched!
            val closeB = sm.closeProfileCompletely(profileB.id)
            assertTrue(closeB.ok)
            assertEquals(WorkspaceContainerState.CLOSED, sm.getWorkspaceState(profileB.id))
            assertEquals(WorkspaceContainerState.ACTIVE, sm.getWorkspaceState(profileA.id))
            assertTrue("Active A tunnel must stay intact when closing suspended B", pm.hasActiveTunnel(profileA.id))

            // 5. Close ACTIVE A completely -> A becomes CLOSED, tunnel stopped, slot cleared
            val closeA = sm.closeProfileCompletely(profileA.id)
            assertTrue(closeA.ok)
            assertEquals(WorkspaceContainerState.CLOSED, sm.getWorkspaceState(profileA.id))
            assertFalse(pm.hasActiveTunnel(profileA.id))
            assertNull(sm.getRunningSlotForProfile(profileA.id))
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun exactIpCollisionHardBlocksWithoutTouchingActiveContainerAndForceCloseConflictResolvesIt() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_ip_hard_block").toFile()
        val (repo, pm, pair) = buildHarness(
            tempRoot,
            mapOf(
                "user-A" to okExitIp("85.104.194.216", "TR", "Istanbul", "Europe/Istanbul"),
                "user-B" to okExitIp("85.104.194.216", "TR", "Istanbul", "Europe/Istanbul"), // EXACT COLLISION WITH A!
                "user-C" to okExitIp("198.51.100.77", "US", "New York", "America/New_York"),
                "user-D" to okExitIp("198.51.100.77", "US", "New York", "America/New_York")  // EXACT COLLISION WITH SUSPENDED C!
            )
        )
        val (sm, platform) = pair

        try {
            val profA = BrowserProfile(
                id = "p-A", name = "Shop-A",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "h1", port = 1080, username = "user-A", password = "pw")
            )
            val profB = BrowserProfile(
                id = "p-B", name = "Shop-B",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "h2", port = 1080, username = "user-B", password = "pw")
            )
            val profC = BrowserProfile(
                id = "p-C", name = "Shop-C",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "h3", port = 1080, username = "user-C", password = "pw")
            )
            val profD = BrowserProfile(
                id = "p-D", name = "Shop-D",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "h4", port = 1080, username = "user-D", password = "pw")
            )
            listOf(profA, profB, profC, profD).forEach { repo.saveProfile(it) }

            // Launch C then switch to A so workspace has: A=ACTIVE (85.104.194.216), C=SUSPENDED (198.51.100.77)
            assertTrue(sm.launchProfileInternal(profile = profC).isSuccess)
            assertTrue(sm.launchProfileInternal(profile = profA).isSuccess)
            val broadcastsBeforeCollision = platform.closeBroadcasts.size
            val launchesBeforeCollision = platform.launchedSpecs.size

            // 1. Attempt to switch to B (collides with ACTIVE A) -> MUST hard-block WITHOUT touching A!
            val blockedSteps = mutableListOf<SwitchStep>()
            val blockedB = sm.launchProfileInternal(
                profile = profB,
                onProgress = { blockedSteps.add(it.step) }
            )
            assertTrue(blockedB.isFailure)
            val exB = blockedB.exceptionOrNull() as? IpCollisionException
            assertNotNull("Must fail with typed IpCollisionException", exB)
            assertEquals("85.104.194.216", exB!!.conflict.collisionIp)
            assertEquals("p-A", exB.conflict.conflictingProfileId)
            assertEquals(WorkspaceContainerState.ACTIVE, exB.conflict.conflictingState)
            assertEquals(listOf(SwitchStep.PRECHECKING, SwitchStep.BLOCKED), blockedSteps)

            // Zero-loss assertions: A is STILL ACTIVE, A's tunnel alive, B's tunnel stopped, zero close broadcasts sent!
            assertEquals(broadcastsBeforeCollision, platform.closeBroadcasts.size)
            assertEquals(launchesBeforeCollision, platform.launchedSpecs.size)
            assertEquals(WorkspaceContainerState.ACTIVE, sm.getWorkspaceState(profA.id))
            assertTrue(pm.hasActiveTunnel(profA.id))
            assertFalse("Blocked target B's tunnel MUST be cleaned up", pm.hasActiveTunnel(profB.id))
            assertEquals(WorkspaceContainerState.CLOSED, sm.getWorkspaceState(profB.id))

            // 2. Attempt to switch to D (collides with SUSPENDED C) -> hard-block WITHOUT touching A or C!
            val blockedD = sm.launchProfileInternal(profile = profD)
            assertTrue(blockedD.isFailure)
            val exD = blockedD.exceptionOrNull() as IpCollisionException
            assertEquals("p-C", exD.conflict.conflictingProfileId)
            assertEquals(WorkspaceContainerState.SUSPENDED, exD.conflict.conflictingState)
            assertEquals(WorkspaceContainerState.ACTIVE, sm.getWorkspaceState(profA.id))
            assertEquals(WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profC.id))

            // 3. Resolve D's conflict by force-closing SUSPENDED C -> C becomes CLOSED, A becomes SUSPENDED, D becomes ACTIVE!
            val resolvedD = sm.launchProfileInternal(profile = profD, forceCloseConflictProfileId = profC.id)
            assertTrue(resolvedD.isSuccess)
            assertEquals(WorkspaceContainerState.CLOSED, sm.getWorkspaceState(profC.id))
            assertEquals(WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profA.id))
            assertEquals(WorkspaceContainerState.ACTIVE, sm.getWorkspaceState(profD.id))

            // 4. Switch to B while force-closing ACTIVE D? First switch back to A, then open B with forceCloseConflictProfileId = A.id
            assertTrue(sm.launchProfileInternal(profile = profA).isSuccess)
            val resolvedB = sm.launchProfileInternal(profile = profB, forceCloseConflictProfileId = profA.id)
            assertTrue(resolvedB.isSuccess)
            assertEquals("Force-closed active A must transition to CLOSED (not SUSPENDED)", WorkspaceContainerState.CLOSED, sm.getWorkspaceState(profA.id))
            assertFalse("Force-closing active A must NOT keep tabs for suspend", platform.closeBroadcasts.last().keepTabsForSuspend)
            assertEquals(WorkspaceContainerState.ACTIVE, sm.getWorkspaceState(profB.id))
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun sameCidr24AndMultiDirectAreNonBlockingWarningsWhileProxyMatchingDirectIsHardBlocked() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_warnings_vs_block").toFile()
        val (repo, pm, pair) = buildHarness(
            tempRoot,
            mapOf(
                "cidr-1" to okExitIp("85.104.194.10", "TR"),
                "cidr-2" to okExitIp("85.104.194.20", "TR"),
                "leaked-proxy" to okExitIp("203.0.113.50", "CN") // Same as directExitIp!
            ),
            directExitIp = okExitIp("203.0.113.50", "CN")
        )
        val (sm, _) = pair

        try {
            val c1 = BrowserProfile(
                id = "c1", name = "Cidr-1",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "h1", port = 1080, username = "cidr-1", password = "pw")
            )
            val c2 = BrowserProfile(
                id = "c2", name = "Cidr-2",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "h2", port = 1080, username = "cidr-2", password = "pw")
            )
            val d1 = BrowserProfile(id = "d1", name = "Direct-1", proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.DIRECT))
            val d2 = BrowserProfile(id = "d2", name = "Direct-2", proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.DIRECT))
            val leaked = BrowserProfile(
                id = "leaked", name = "Leaked-Proxy",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "h3", port = 1080, username = "leaked-proxy", password = "pw")
            )
            listOf(c1, c2, d1, d2, leaked).forEach { repo.saveProfile(it) }

            // 1. Same /24 C-segment MUST succeed (non-blocking amber warning!)
            assertTrue(sm.launchProfileInternal(profile = c1).isSuccess)
            assertTrue(sm.launchProfileInternal(profile = c2).isSuccess)
            val cidrReport = sm.getWorkspaceIsolationReport()
            assertEquals(IpCollisionLevel.SAME_CIDR24, cidrReport.level)
            assertEquals(setOf("c1", "c2"), cidrReport.sameCidr24ProfileIds.toSet())
            assertFalse(cidrReport.hasExactIpCollision)

            // Close both so we test pure multi-DIRECT next
            sm.closeProfileCompletely("c1")
            sm.closeProfileCompletely("c2")

            // 2. Multi-DIRECT MUST succeed (non-blocking amber warning!)
            assertTrue(sm.launchProfileInternal(profile = d1).isSuccess)
            assertTrue(sm.launchProfileInternal(profile = d2).isSuccess)
            val directReport = sm.getWorkspaceIsolationReport()
            assertEquals(IpCollisionLevel.MULTI_DIRECT, directReport.level)
            assertEquals(setOf("d1", "d2"), directReport.directWorkspaceProfileIds.toSet())

            // 3. A proxy container unexpectedly exiting via the SAME IP as a DIRECT workspace container MUST hard-block!
            val leakedRes = sm.launchProfileInternal(profile = leaked)
            assertTrue(leakedRes.isFailure)
            assertTrue(leakedRes.exceptionOrNull() is IpCollisionException)
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun phase2KillsAllLingeringGeckoChildProcessesAndReconcilesLmkDeath() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_child_cleanup").toFile()
        val nowMs = AtomicLong(1_700_000_000_000L)
        val (repo, pm, pair) = buildHarness(
            tempRoot,
            mapOf(
                "uA" to okExitIp("1.1.1.1", "US"),
                "uB" to okExitIp("2.2.2.2", "DE")
            ),
            nowMs = nowMs
        )
        val (sm, platform) = pair

        try {
            val profA = BrowserProfile(
                id = "pA", name = "A",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hA", port = 1080, username = "uA", password = "pw")
            )
            val profB = BrowserProfile(
                id = "pB", name = "B",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hB", port = 1080, username = "uB", password = "pw")
            )
            repo.saveProfile(profA)
            repo.saveProfile(profB)

            // Launch A, then simulate multiple lingering Gecko child processes that ignore graceful shutdown
            assertTrue(sm.launchProfileInternal(profile = profA).isSuccess)
            platform.autoExitChildrenOnCloseBroadcast = false
            platform.runningProcesses.clear()
            platform.runningProcesses.addAll(
                listOf(
                    RunningChildProcess(3001, "com.phonebrowser.app:browser0"),
                    RunningChildProcess(3002, "com.phonebrowser.app:tab0"),
                    RunningChildProcess(3003, "com.phonebrowser.app:gpu"),
                    RunningChildProcess(3004, "com.phonebrowser.app:rdd"),
                    RunningChildProcess(3005, "com.phonebrowser.app:socket")
                )
            )
            val geckoTemp = File(platform.cacheDir, "gecko_temp").apply { mkdirs() }
            val tempArtifact = File(geckoTemp, "stale_temp.zip").apply { writeText("junk") }

            // Switch A -> B: MUST force-kill EVERY lingering child PID before cleaning gecko_temp & launching B!
            val resB = sm.launchProfileInternal(profile = profB)
            assertTrue(resB.isSuccess)
            assertTrue(
                "All 5 lingering Gecko child PIDs must be killed",
                platform.killedPids.containsAll(listOf(3001, 3002, 3003, 3004, 3005))
            )
            assertFalse("gecko_temp must be cleaned once child count reaches 0", tempArtifact.exists())

            // Verify Android LMK recovery:
            // First confirm :browser0 boot observed (reconcile while alive clears grace window), then simulate LMK kill
            sm.reconcileProcessState()
            assertEquals(WorkspaceContainerState.ACTIVE, sm.getWorkspaceState(profB.id))

            platform.simulateAllProcessesKilledByLmk()
            sm.reconcileProcessState()
            assertEquals("LMK-killed ACTIVE container heals to SUSPENDED", WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profB.id))
            assertNull("Stale slot cleared after LMK death", sm.getRunningSlotForProfile(profB.id))
            assertFalse("Orphan tunnel stopped after LMK death", pm.hasActiveTunnel(profB.id))

            // Destructive guard: deleteProfileSafely closes container out of workspace and removes data cleanly
            sm.deleteProfileSafely(profB.id)
            assertEquals(WorkspaceContainerState.CLOSED, sm.getWorkspaceState(profB.id))
            assertNull(repo.getProfile(profB.id))
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun proxyControlServerSupportsContainersWorkspaceCloseSwitchContainerAndAuthGuard() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_ctrl_multi").toFile()
        val (repo, pm, pair) = buildHarness(
            tempRoot,
            mapOf(
                "uA" to okExitIp("85.104.194.10", "TR", "Istanbul"),
                "h2" to okExitIp("198.51.100.20", "US", "New York"),
                "uC" to okExitIp("85.104.194.10", "TR", "Istanbul"), // Collides with A!
                "h4" to okExitIp("85.104.194.99", "TR", "Istanbul")  // Same /24 as A!
            )
        )
        val (sm, _) = pair
        val client = OkHttpClient()

        try {
            val profA = BrowserProfile(
                id = "ctrl-A", name = "Active-TR",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL, host = "h1", port = 1080,
                    username = "uA", password = "pw",
                    lastExitIp = okExitIp("85.104.194.10", "TR", "Istanbul")
                )
            )
            val profB = BrowserProfile(
                id = "ctrl-B", name = "Suspended-US",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL, host = "h2", port = 1080,
                    username = "uB-sid-1234abcd", password = "pw",
                    lastExitIp = okExitIp("198.51.100.20", "US", "New York")
                )
            )
            val profC = BrowserProfile(
                id = "ctrl-C", name = "Closed-Collide",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL, host = "h3", port = 1080,
                    username = "uC", password = "pw",
                    lastExitIp = okExitIp("85.104.194.10", "TR", "Istanbul")
                )
            )
            val profD = BrowserProfile(
                id = "ctrl-D", name = "Closed-SameCidr",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL, host = "h4", port = 1080,
                    username = "uD-sid-5678efgh", password = "pw",
                    lastExitIp = okExitIp("85.104.194.99", "TR", "Istanbul")
                )
            )
            listOf(profA, profB, profC, profD).forEach { repo.saveProfile(it) }

            // Put B in SUSPENDED and A in ACTIVE
            assertTrue(sm.launchProfileInternal(profile = profB).isSuccess)
            assertTrue(sm.launchProfileInternal(profile = profA).isSuccess)
            val port = pm.ensureControlServerStarted()

            // 1. Unauthorized GET /containers MUST return 403
            client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$port/containers?currentProfileId=ctrl-A")
                    .header("X-PB-Token", "bad-token")
                    .get()
                    .build()
            ).execute().use { resp ->
                assertEquals(403, resp.code)
            }

            // 2. Authorized GET /containers returns workspace + quick-open + collision previews
            val listResp = client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$port/containers?currentProfileId=ctrl-A")
                    .header("X-PB-Token", pm.controlToken)
                    .get()
                    .build()
            ).execute().use { resp ->
                assertEquals(200, resp.code)
                json.decodeFromString<ContainerListResponse>(resp.body?.string().orEmpty())
            }
            assertTrue(listResp.ok)
            assertEquals(2, listResp.workspaceCount)
            assertEquals(listOf("ctrl-A", "ctrl-B"), listResp.workspaceContainers.map { it.profileId })
            assertEquals(WorkspaceContainerState.ACTIVE, listResp.workspaceContainers[0].workspaceState)
            assertEquals(WorkspaceContainerState.SUSPENDED, listResp.workspaceContainers[1].workspaceState)
            assertEquals(IpCollisionLevel.NONE, listResp.isolationReport.level)

            val itemC = listResp.quickOpenContainers.first { it.profileId == "ctrl-C" }
            assertEquals(IpCollisionLevel.EXACT_IP, itemC.collisionLevel)
            assertEquals("ctrl-A", itemC.collidingWithProfileId)
            assertFalse("Static closed container C cannot rotate", itemC.canRotateIpWhenClosed)

            val itemD = listResp.quickOpenContainers.first { it.profileId == "ctrl-D" }
            assertEquals(IpCollisionLevel.SAME_CIDR24, itemD.collisionLevel)
            assertTrue("Embedded -sid- closed container D can rotate", itemD.canRotateIpWhenClosed)

            // 3. POST /rotate on SUSPENDED ctrl-B MUST be rejected!
            val rotSuspended = client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$port/rotate?profileId=ctrl-B")
                    .header("X-PB-Token", pm.controlToken)
                    .post("".toRequestBody("application/json".toMediaType()))
                    .build()
            ).execute().use { resp ->
                json.decodeFromString<ControlStatusResponse>(resp.body?.string().orEmpty())
            }
            assertFalse("Suspended container B MUST be rejected from /rotate", rotSuspended.ok)

            // 4. POST /workspace_close on SUSPENDED ctrl-B moves B to CLOSED without disturbing ACTIVE A
            val closeBResp = client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$port/workspace_close?profileId=ctrl-B")
                    .header("X-PB-Token", pm.controlToken)
                    .post("".toRequestBody("application/json".toMediaType()))
                    .build()
            ).execute().use { resp ->
                json.decodeFromString<ControlActionResponse>(resp.body?.string().orEmpty())
            }
            assertTrue(closeBResp.ok)
            assertEquals(WorkspaceContainerState.CLOSED, sm.getWorkspaceState("ctrl-B"))
            assertEquals(WorkspaceContainerState.ACTIVE, sm.getWorkspaceState("ctrl-A"))

            // 4b. Once B is CLOSED out of workspace, closed-state IP rotation for B now succeeds!
            val rotClosedB = pm.rotateClosedProfileIp("ctrl-B")
            assertTrue("Closed container B must now be allowed to rotate IP: ${rotClosedB.lastError}", rotClosedB.ok)
            assertNotEquals("uB-sid-1234abcd", repo.getProfile("ctrl-B")!!.proxyBinding.username)

            // 5. POST /switch_container to colliding ctrl-C returns typed conflict JSON and preserves A!
            val collideSwitchResp = client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$port/switch_container?targetProfileId=ctrl-C")
                    .header("X-PB-Token", pm.controlToken)
                    .post("".toRequestBody("application/json".toMediaType()))
                    .build()
            ).execute().use { resp ->
                json.decodeFromString<ControlActionResponse>(resp.body?.string().orEmpty())
            }
            assertFalse(collideSwitchResp.ok)
            val conflict = collideSwitchResp.conflict
            assertNotNull("Conflict details must be returned over IPC", conflict)
            assertEquals("85.104.194.10", conflict!!.collisionIp)
            assertEquals("ctrl-A", conflict.conflictingProfileId)
            assertEquals(WorkspaceContainerState.ACTIVE, sm.getWorkspaceState("ctrl-A"))

            // 6. POST /switch_container with forceCloseConflictId=ctrl-A succeeds and closes A!
            val forceSwitchResp = client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$port/switch_container?targetProfileId=ctrl-C&forceCloseConflictId=ctrl-A")
                    .header("X-PB-Token", pm.controlToken)
                    .post("".toRequestBody("application/json".toMediaType()))
                    .build()
            ).execute().use { resp ->
                json.decodeFromString<ControlActionResponse>(resp.body?.string().orEmpty())
            }
            assertTrue(forceSwitchResp.ok)
            assertEquals(WorkspaceContainerState.CLOSED, sm.getWorkspaceState("ctrl-A"))
            assertEquals(WorkspaceContainerState.ACTIVE, sm.getWorkspaceState("ctrl-C"))
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun phase1NetworkErrorPreservesActiveContainerAndClosedRotatedProfileDoesNotTripStopOpenOnIpChange() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_phase1_guards").toFile()
        val (repo, pm, pair) = buildHarness(
            tempRoot,
            mapOf(
                "user-A" to okExitIp("85.104.194.10", "TR"),
                "broken-B" to failExitIp("Upstream SOCKS5 unreachable"),
                "h-rot" to okExitIp("198.51.100.88", "US")
            )
        )
        val (sm, platform) = pair

        try {
            val profA = BrowserProfile(
                id = "guard-A", name = "Active-A",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hA", port = 1080, username = "user-A", password = "pw")
            )
            val profB = BrowserProfile(
                id = "guard-B", name = "Broken-B",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hB", port = 1080, username = "broken-B", password = "pw"),
                preferences = WindowPreferences(stopOpenOnNetworkError = true)
            )
            val profC = BrowserProfile(
                id = "guard-C", name = "Rotated-C",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL,
                    host = "h-rot",
                    port = 1080,
                    username = "acct-sid-OLD12345",
                    password = "pw",
                    autoRotateOnLaunch = true, // legacy true flag
                    lastExitIp = okExitIp("198.51.100.1", "US")
                ),
                preferences = WindowPreferences(stopOpenOnIpChange = true, stopOpenOnNetworkError = true)
            )
            listOf(profA, profB, profC).forEach { repo.saveProfile(it) }

            // Launch A
            assertTrue(sm.launchProfileInternal(profile = profA).isSuccess)
            val broadcastsBefore = platform.closeBroadcasts.size

            // Re-launching already-active A takes fast path (bringBrowser0ToFront, no close broadcast, workspace count stays 1)
            assertTrue(sm.launchProfileInternal(profile = profA, overrideUrl = "https://example.com").isSuccess)
            assertEquals(broadcastsBefore, platform.closeBroadcasts.size)
            assertEquals(listOf("https://example.com"), platform.bringToFrontUrls.toList())
            assertEquals(1, sm.workspace.value.size)

            // Switching to broken B fails in Phase 1 -> A stays ACTIVE untouched, B's tunnel stopped!
            val failB = sm.launchProfileInternal(profile = profB)
            assertTrue(failB.isFailure)
            assertTrue(failB.exceptionOrNull()?.message.orEmpty().contains("网络异常"))
            assertEquals(broadcastsBefore, platform.closeBroadcasts.size)
            assertEquals(WorkspaceContainerState.ACTIVE, sm.getWorkspaceState(profA.id))
            assertTrue(pm.hasActiveTunnel(profA.id))
            assertFalse(pm.hasActiveTunnel(profB.id))

            // Rotate closed C (changes lastExitIp to 198.51.100.88 & username), then launch passing STALE profC object!
            val rotC = pm.rotateClosedProfileIp(profC.id)
            assertTrue(rotC.ok)
            val rotatedUser = repo.getProfile(profC.id)!!.proxyBinding.username
            assertNotEquals("acct-sid-OLD12345", rotatedUser)

            val launchC = sm.launchProfileInternal(profile = profC) // stale snapshot before rotation!
            assertTrue("Closed-state rotated profile must NOT trip stopOpenOnIpChange: ${launchC.exceptionOrNull()}", launchC.isSuccess)
            assertEquals(rotatedUser, repo.getProfile(profC.id)!!.proxyBinding.username)
            assertEquals(WorkspaceContainerState.ACTIVE, sm.getWorkspaceState(profC.id))
            assertEquals(WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profA.id))
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun stopOpenOnIpChangeAndRegionChangeRemainEnforcedAcrossRepeatedAttempts() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_repeat_guards").toFile()
        val (repo, pm, pair) = buildHarness(
            tempRoot,
            mapOf(
                "user-ip-changed" to okExitIp("9.9.9.9", "US", "Los Angeles"),
                "user-region-changed" to okExitIp("198.51.100.55", "RU", "Moscow")
            )
        )
        val (sm, _) = pair
        try {
            val ipGuardProfile = BrowserProfile(
                id = "ip-guard",
                name = "IpGuard",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL,
                    host = "h1",
                    port = 1080,
                    username = "user-ip-changed",
                    password = "pw",
                    lastExitIp = okExitIp("1.1.1.1", "US", "New York")
                ),
                preferences = WindowPreferences(stopOpenOnIpChange = true)
            )
            val regionGuardProfile = BrowserProfile(
                id = "region-guard",
                name = "RegionGuard",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL,
                    host = "h2",
                    port = 1080,
                    username = "user-region-changed",
                    password = "pw",
                    lastExitIp = okExitIp("198.51.100.10", "US", "New York")
                ),
                preferences = WindowPreferences(stopOpenOnRegionChange = true)
            )
            repo.saveProfile(ipGuardProfile)
            repo.saveProfile(regionGuardProfile)

            // 1st attempt MUST block and MUST NOT overwrite reference lastExitIp in SQLite!
            val ipAttempt1 = sm.launchProfileInternal(profile = ipGuardProfile)
            assertTrue(ipAttempt1.isFailure)
            assertTrue(ipAttempt1.exceptionOrNull()?.message.orEmpty().contains("IP 变化"))
            assertEquals("Reference IP must stay 1.1.1.1 after blocked launch", "1.1.1.1", repo.getProfile(ipGuardProfile.id)!!.proxyBinding.lastExitIp?.ip)

            // 2nd attempt MUST STILL block (never bypassed by premature updateProfileExitIp!)
            val ipAttempt2 = sm.launchProfileInternal(profile = ipGuardProfile)
            assertTrue("2nd attempt MUST still enforce stopOpenOnIpChange", ipAttempt2.isFailure)
            assertTrue(ipAttempt2.exceptionOrNull()?.message.orEmpty().contains("IP 变化"))

            // Same for stopOpenOnRegionChange across repeated attempts
            val regAttempt1 = sm.launchProfileInternal(profile = regionGuardProfile)
            assertTrue(regAttempt1.isFailure)
            assertEquals("US", repo.getProfile(regionGuardProfile.id)!!.proxyBinding.lastExitIp?.countryCode)
            val regAttempt2 = sm.launchProfileInternal(profile = regionGuardProfile)
            assertTrue("2nd attempt MUST still enforce stopOpenOnRegionChange", regAttempt2.isFailure)
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun phase3StartActivityFailureRollsBackTunnelSlotAndWorkspaceCleanly() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_phase3_rollback").toFile()
        val (repo, pm, pair) = buildHarness(
            tempRoot,
            mapOf(
                "uA" to okExitIp("85.104.194.10", "TR"),
                "uB" to okExitIp("198.51.100.20", "US")
            )
        )
        val (sm, platform) = pair
        try {
            val profA = BrowserProfile(
                id = "rb-A", name = "A",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hA", port = 1080, username = "uA", password = "pw")
            )
            val profB = BrowserProfile(
                id = "rb-B", name = "B",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hB", port = 1080, username = "uB", password = "pw")
            )
            repo.saveProfile(profA)
            repo.saveProfile(profB)

            // 1. Cold open B fails when startBrowser0Activity throws SecurityException (BAL)
            platform.onStartBrowser0 = { throw SecurityException("Background Activity Launch blocked") }
            val stepsCold = mutableListOf<SwitchStep>()
            val coldRes = sm.launchProfileInternal(profile = profB, onProgress = { stepsCold.add(it.step) })
            assertTrue(coldRes.isFailure)
            assertTrue(stepsCold.contains(SwitchStep.FAILED))
            assertFalse("B tunnel MUST be stopped on Phase 3 failure", pm.hasActiveTunnel(profB.id))
            assertNull("Slot must be empty on Phase 3 failure", sm.getRunningSlotForProfile(profB.id))
            assertEquals("Cold-open B must roll back to CLOSED", WorkspaceContainerState.CLOSED, sm.getWorkspaceState(profB.id))

            // 2. Launch B cleanly, switch to A (B becomes SUSPENDED), then fail resuming B -> B must roll back to SUSPENDED!
            platform.onStartBrowser0 = null
            assertTrue(sm.launchProfileInternal(profile = profB).isSuccess)
            assertTrue(sm.launchProfileInternal(profile = profA).isSuccess)
            assertEquals(WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profB.id))

            platform.onStartBrowser0 = { throw SecurityException("BAL blocked on resume") }
            val resumeRes = sm.launchProfileInternal(profile = profB)
            assertTrue(resumeRes.isFailure)
            assertFalse("Resumed B tunnel MUST be stopped on Phase 3 failure", pm.hasActiveTunnel(profB.id))
            assertNull("Slot must be empty after failed resume", sm.slots.value.first().profileId)
            assertEquals("Suspended B must roll back to SUSPENDED (not ACTIVE or CLOSED)", WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profB.id))
            assertEquals(WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profA.id))
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun concurrentSupersedingSelfForceCloseGuardPollingBreakAndLiveRenameWorkCleanly() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_concurrent_supersede").toFile()
        val repo = createTestRepository(tempRoot)
        val filesDir = File(tempRoot, "files")
        val cacheDir = File(tempRoot, "cache")
        val platform = FakeSlotPlatformAdapter(filesDir = filesDir, cacheDir = cacheDir)

        val slowCheckStarted = CompletableDeferred<Unit>()
        val releaseSlowCheck = CompletableDeferred<Unit>()

        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { ep, _ ->
                if (ep.username == "slow-B") {
                    slowCheckStarted.complete(Unit)
                    releaseSlowCheck.await()
                    okExitIp("198.51.100.20", "US")
                } else if (ep.username == "user-A") {
                    okExitIp("85.104.194.10", "TR")
                } else {
                    okExitIp("203.0.113.30", "DE")
                }
            },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L
        )
        val sm = BrowserSlotManager(
            platform = platform,
            repository = repo,
            proxyManager = pm,
            gracefulShutdownTimeoutMs = 6500L, // Real production timeout: verifies break avoids 65 polls!
            shutdownPollIntervalMs = 100L,
            forceKillVerifyTimeoutMs = 1500L,
            forceKillPollIntervalMs = 80L
        )
        val client = OkHttpClient()

        try {
            val profA = BrowserProfile(
                id = "sup-A", name = "OldName-A",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hA", port = 1080, username = "user-A", password = "pw")
            )
            val profB = BrowserProfile(
                id = "sup-B", name = "Slow-B",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hB", port = 1080, username = "slow-B", password = "pw")
            )
            val profC = BrowserProfile(
                id = "sup-C", name = "Fast-C",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL, host = "hC", port = 1080, username = "fast-C", password = "pw",
                    lastExitIp = okExitIp("85.104.194.10", "TR")
                )
            )
            listOf(profA, profB, profC).forEach { repo.saveProfile(it) }

            // 1. Self forceCloseConflictProfileId == profA.id MUST NOT stop A's own tunnel!
            assertTrue(sm.launchProfileInternal(profile = profA, forceCloseConflictProfileId = profA.id).isSuccess)
            assertTrue("Target A's own tunnel must stay alive", pm.hasActiveTunnel(profA.id))

            // 2. Rename active A -> GET /containers must expose live renamed collidingWithProfileName for closed C!
            repo.saveProfile(repo.getProfile(profA.id)!!.copy(name = "Renamed-A"))
            val containerList = sm.buildContainerListResponse(profA.id)
            val closedC = containerList.quickOpenContainers.first { it.profileId == profC.id }
            assertEquals("Renamed-A", closedC.collidingWithProfileName)

            // 3. Concurrent rapid multi-tap superseding via POST /switch_container (B slow, then C supersedes B!)
            val port = pm.ensureControlServerStarted()
            val callsBeforeSwitch = platform.listChildProcessCalls.get()

            val switchBDeferred = async(Dispatchers.IO) {
                client.newCall(
                    Request.Builder()
                        .url("http://127.0.0.1:$port/switch_container?targetProfileId=${profB.id}")
                        .header("X-PB-Token", pm.controlToken)
                        .post("".toRequestBody("application/json".toMediaType()))
                        .build()
                ).execute().use { resp ->
                    json.decodeFromString<ControlActionResponse>(resp.body?.string().orEmpty())
                }
            }

            // Wait until B is blocked inside slow ProxyChecker, then fire C to supersede B!
            slowCheckStarted.await()
            val switchCDeferred = async(Dispatchers.IO) {
                sm.launchProfileInternal(profile = profC)
            }
            // Wait briefly for C to increment launchSeq before releasing B's check
            kotlinx.coroutines.delay(40)
            releaseSlowCheck.complete(Unit)

            val respB = switchBDeferred.await()
            val resC = switchCDeferred.await()

            assertFalse("Superseded /switch_container MUST return ok=false (not fake ok=true!)", respB.ok)
            assertTrue(resC.isSuccess)
            assertEquals(WorkspaceContainerState.ACTIVE, sm.getWorkspaceState(profC.id))
            assertEquals(WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profA.id))
            assertEquals(WorkspaceContainerState.CLOSED, sm.getWorkspaceState(profB.id))
            assertFalse("Superseded B's tunnel MUST be stopped with zero leak", pm.hasActiveTunnel(profB.id))
            assertTrue("Winning C's tunnel must be active", pm.hasActiveTunnel(profC.id))

            // 4. Graceful shutdown broke out of 65-iteration poll loop immediately instead of spinning 65x!
            val totalChildProcessPolls = platform.listChildProcessCalls.get() - callsBeforeSwitch
            assertTrue(
                "Polling loop must break on 1st empty check rather than spinning 65 times (got $totalChildProcessPolls calls)",
                totalChildProcessPolls < 20
            )
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun tabCountAndLiveWorkspaceCountPropagateThroughControlStatusAndContainers() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_tab_ws_counts").toFile()
        val (repo, pm, pair) = buildHarness(
            tempRoot,
            mapOf(
                "user-A" to okExitIp("85.104.194.10", "TR"),
                "user-B" to okExitIp("198.51.100.20", "US"),
                "user-C" to okExitIp("203.0.113.30", "DE")
            )
        )
        val (sm, platform) = pair
        val client = OkHttpClient()

        try {
            val profA = BrowserProfile(
                id = "cnt-A", name = "Active-A",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hA", port = 1080, username = "user-A", password = "pw")
            )
            val profB = BrowserProfile(
                id = "cnt-B", name = "Suspended-B",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hB", port = 1080, username = "user-B", password = "pw")
            )
            val profC = BrowserProfile(
                id = "cnt-C", name = "Closed-C",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hC", port = 1080, username = "user-C", password = "pw")
            )
            listOf(profA, profB, profC).forEach { repo.saveProfile(it) }

            // Blank & missing snapshot returns 0 from getProfileTabCount
            assertEquals(0, sm.getProfileTabCount(""))
            assertEquals(0, sm.getProfileTabCount(profA.id))
            assertEquals(0, sm.getProfileTabCount(profB.id))

            // Seed 3 saved tabs for B and 2 saved tabs for closed C; leave A with no snapshot
            ProfileBrowserDataStore(platform.filesDir, profB.id).saveTabsSnapshot(
                tabs = listOf(
                    SavedTabRecord(url = "https://a.example.com", title = "Tab 1"),
                    SavedTabRecord(url = "https://b.example.com", title = "Tab 2"),
                    SavedTabRecord(url = "https://c.example.com", title = "Tab 3")
                ),
                activeIndex = 1
            )
            ProfileBrowserDataStore(platform.filesDir, profC.id).saveTabsSnapshot(
                tabs = listOf(
                    SavedTabRecord(url = "https://d.example.com", title = "Tab D1"),
                    SavedTabRecord(url = "https://e.example.com", title = "Tab D2")
                ),
                activeIndex = 0
            )
            assertEquals(3, sm.getProfileTabCount(profB.id))
            assertEquals(2, sm.getProfileTabCount(profC.id))

            // Launch B first -> workspaceCount == 1 via GET /status
            assertTrue(sm.launchProfileInternal(profile = profB).isSuccess)
            val port = pm.ensureControlServerStarted()
            val status1 = client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$port/status?profileId=${profB.id}")
                    .header("X-PB-Token", pm.controlToken)
                    .get()
                    .build()
            ).execute().use { resp ->
                json.decodeFromString<ControlStatusResponse>(resp.body?.string().orEmpty())
            }
            assertTrue(status1.ok)
            assertEquals(1, status1.workspaceCount)

            // Switch to A -> B suspended, A active -> workspaceCount == 2 via GET /status
            assertTrue(sm.launchProfileInternal(profile = profA).isSuccess)
            val status2 = client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$port/status?profileId=${profA.id}")
                    .header("X-PB-Token", pm.controlToken)
                    .get()
                    .build()
            ).execute().use { resp ->
                json.decodeFromString<ControlStatusResponse>(resp.body?.string().orEmpty())
            }
            assertEquals(2, status2.workspaceCount)

            // Verify GET /containers tabCount for ACTIVE (min 1 even without snapshot), SUSPENDED (3), and CLOSED (2)
            val containers = client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$port/containers?currentProfileId=${profA.id}")
                    .header("X-PB-Token", pm.controlToken)
                    .get()
                    .build()
            ).execute().use { resp ->
                json.decodeFromString<ContainerListResponse>(resp.body?.string().orEmpty())
            }
            val itemA = containers.workspaceContainers.first { it.profileId == profA.id }
            val itemB = containers.workspaceContainers.first { it.profileId == profB.id }
            val itemC = containers.quickOpenContainers.first { it.profileId == profC.id }
            assertEquals("Active container with no snapshot defaults to minimum 1 tab", 1, itemA.tabCount)
            assertEquals("Suspended container reports exact saved tabCount", 3, itemB.tabCount)
            assertEquals("Closed container reports exact saved tabCount", 2, itemC.tabCount)

            // Close suspended B -> GET /status workspaceCount immediately drops back to 1
            assertTrue(sm.closeProfileCompletely(profB.id).ok)
            val statusAfterClose = client.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$port/status?profileId=${profA.id}")
                    .header("X-PB-Token", pm.controlToken)
                    .get()
                    .build()
            ).execute().use { resp ->
                json.decodeFromString<ControlStatusResponse>(resp.body?.string().orEmpty())
            }
            assertEquals(1, statusAfterClose.workspaceCount)
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun proxyNodeOpenContainerGuardAndCloseClearsTabsWhenKeepTabsDisabled() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_node_guard_tabs").toFile()
        val (repo, pm, pair) = buildHarness(
            tempRoot,
            mapOf(
                "node-user-1" to okExitIp("85.104.194.10", "TR"),
                "other-user" to okExitIp("198.51.100.20", "US")
            )
        )
        val (sm, platform) = pair

        try {
            val poolNode = ProxyNode(
                id = "pool-node-1",
                name = "TR-Node",
                host = "tr.proxy.test",
                port = 1080,
                username = "node-user-1",
                password = "pw",
                isDynamic = true
            )
            repo.saveProxyNode(poolNode)

            val profPoolNoKeepTabs = BrowserProfile(
                id = "p-pool-nokeep",
                name = "Pool-NoKeepTabs",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.POOL_NODE, poolNodeId = poolNode.id),
                preferences = WindowPreferences(keepTabsOnClose = false)
            )
            val profOtherKeepTabs = BrowserProfile(
                id = "p-other-keep",
                name = "Other-KeepTabs",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL,
                    host = "us.proxy.test",
                    port = 1080,
                    username = "other-user",
                    password = "pw"
                ),
                preferences = WindowPreferences(keepTabsOnClose = true)
            )
            repo.saveProfile(profPoolNoKeepTabs)
            repo.saveProfile(profOtherKeepTabs)

            assertEquals(platform.resolveHostPhysicalWidthPx(), sm.resolveHostPhysicalWidthPx())
            assertFalse("Blank nodeId is never in use", sm.isProxyNodeUsedByOpenContainer(""))
            assertFalse("Node bound only to CLOSED container must not be blocked", sm.isProxyNodeUsedByOpenContainer(poolNode.id))

            // Launch pool profile -> ACTIVE -> node MUST be guarded
            assertTrue(sm.launchProfileInternal(profile = profPoolNoKeepTabs).isSuccess)
            assertTrue("Node bound to ACTIVE container must be guarded", sm.isProxyNodeUsedByOpenContainer(poolNode.id))

            // Simulate live tabs persisted during suspend
            ProfileBrowserDataStore(platform.filesDir, profPoolNoKeepTabs.id).saveTabsSnapshot(
                tabs = listOf(
                    SavedTabRecord(url = "https://one.example.com", title = "One"),
                    SavedTabRecord(url = "https://two.example.com", title = "Two")
                ),
                activeIndex = 0
            )
            ProfileBrowserDataStore(platform.filesDir, profOtherKeepTabs.id).saveTabsSnapshot(
                tabs = listOf(SavedTabRecord(url = "https://keep.example.com", title = "Keep")),
                activeIndex = 0
            )

            // Switch to other profile -> pool profile becomes SUSPENDED -> node MUST STILL be guarded and tabs preserved!
            assertTrue(sm.launchProfileInternal(profile = profOtherKeepTabs).isSuccess)
            assertEquals(WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profPoolNoKeepTabs.id))
            assertTrue("Node bound to SUSPENDED container must STILL be guarded", sm.isProxyNodeUsedByOpenContainer(poolNode.id))
            assertEquals("Suspended container keeps tabs snapshot while suspended", 2, sm.getProfileTabCount(profPoolNoKeepTabs.id))

            // Explicitly close SUSPENDED pool profile (keepTabsOnClose=false) -> node released AND tabs.json cleared!
            assertTrue(sm.closeProfileCompletely(profPoolNoKeepTabs.id).ok)
            assertFalse("Node must be released once bound container closes", sm.isProxyNodeUsedByOpenContainer(poolNode.id))
            assertEquals("Explicit close with keepTabsOnClose=false must clear tabs snapshot", 0, sm.getProfileTabCount(profPoolNoKeepTabs.id))

            // Explicitly close other profile (keepTabsOnClose=true) -> tabs.json preserved!
            assertTrue(sm.closeProfileCompletely(profOtherKeepTabs.id).ok)
            assertEquals("Explicit close with keepTabsOnClose=true must preserve tabs snapshot", 1, sm.getProfileTabCount(profOtherKeepTabs.id))
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }
}
