package com.phonebrowser.app

import android.content.ComponentCallbacks2
import com.phonebrowser.app.browser.BrowserSessionLifecycleController
import com.phonebrowser.app.browser.BrowserSessionLifecycleController.SessionActivationDirective
import com.phonebrowser.app.browser.BrowserSessionLifecycleController.TabSnapshot
import com.phonebrowser.app.browser.BrowserSessionLifecycleController.TrimMemoryAction
import com.phonebrowser.app.browser.BrowserSlotCloseNotifier
import com.phonebrowser.app.browser.BrowserSlotManager
import com.phonebrowser.app.browser.RunningChildProcess
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.ProfileProxyBinding
import com.phonebrowser.app.data.model.ProxyBindingMode
import com.phonebrowser.app.data.model.WindowPreferences
import com.phonebrowser.app.data.model.WorkspaceContainerState
import com.phonebrowser.app.proxy.ControlStatusResponse
import com.phonebrowser.app.proxy.ProxyControlServer
import com.phonebrowser.app.proxy.ProxyManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class MemoryOptimizationStage1Test {

    // ==================== 1. BrowserSessionLifecycleController ====================

    @Test
    fun lifecycleDirectivesEnforceSingleActiveForegroundWebTabAndDeactivateStartPages() {
        val ctrl = BrowserSessionLifecycleController(maxLiveSessions = 2)
        ctrl.onTabActivated("t1")
        ctrl.onTabActivated("t2")

        val tabs = listOf(
            TabSnapshot("t1", isOpen = true, isStartPage = false, isPendingLazyRestore = false),
            TabSnapshot("t2", isOpen = true, isStartPage = false, isPendingLazyRestore = false),
            TabSnapshot("t3", isOpen = false, isStartPage = false, isPendingLazyRestore = true)
        )

        // Foreground t2 active -> ONLY t2 gets active=true & highPriority=true; closed t3 is skipped
        assertEquals(
            listOf(
                SessionActivationDirective("t1", active = false, highPriority = false),
                SessionActivationDirective("t2", active = true, highPriority = true)
            ),
            ctrl.computeForegroundDirectives(tabs, activeTabId = "t2")
        )

        // Switching to a Start Page tab -> ALL open sessions (including active start page) get active=false & PRIORITY_DEFAULT
        val withStartActive = listOf(
            TabSnapshot("t1", isOpen = true, isStartPage = false, isPendingLazyRestore = false),
            TabSnapshot("t-start", isOpen = true, isStartPage = true, isPendingLazyRestore = false)
        )
        assertEquals(
            listOf(
                SessionActivationDirective("t1", active = false, highPriority = false),
                SessionActivationDirective("t-start", active = false, highPriority = false)
            ),
            ctrl.computeForegroundDirectives(withStartActive, activeTabId = "t-start")
        )

        // Child session created via onNewSession (not open yet, pendingOpenTabId = child) -> child active, parent deactivated
        val withChild = listOf(
            TabSnapshot("t2", isOpen = true, isStartPage = false, isPendingLazyRestore = false),
            TabSnapshot("t-child", isOpen = false, isStartPage = false, isPendingLazyRestore = false)
        )
        assertEquals(
            listOf(
                SessionActivationDirective("t2", active = false, highPriority = false),
                SessionActivationDirective("t-child", active = true, highPriority = true)
            ),
            ctrl.computeForegroundDirectives(withChild, activeTabId = "t-child", pendingOpenTabId = "t-child")
        )
    }

    @Test
    fun backgroundDeactivationRespectsOnStartCancellationAndMediaPlaybackProtection() {
        val ctrl = BrowserSessionLifecycleController(maxLiveSessions = 2)
        val tabs = listOf(
            TabSnapshot("t1", isOpen = true, isStartPage = false, isPendingLazyRestore = false),
            TabSnapshot("t2", isOpen = true, isStartPage = false, isPendingLazyRestore = false)
        )

        // While in foreground, background deactivation directives are empty
        assertTrue(ctrl.computeBackgroundDeactivationDirectives(tabs).isEmpty())

        // onStop() with t2 playing media -> ONLY non-media t1 is deactivated; t2 stays untouched
        ctrl.setMediaPlaying("t2", true)
        ctrl.onActivityStopped()
        assertEquals(
            listOf(SessionActivationDirective("t1", active = false, highPriority = false)),
            ctrl.computeBackgroundDeactivationDirectives(tabs)
        )

        // When media pauses/stops while still in background -> BOTH t1 and t2 are eligible for deactivation
        ctrl.setMediaPlaying("t2", false)
        assertEquals(
            listOf(
                SessionActivationDirective("t1", active = false, highPriority = false),
                SessionActivationDirective("t2", active = false, highPriority = false)
            ),
            ctrl.computeBackgroundDeactivationDirectives(tabs)
        )

        // Returning via onStart() cancels background deactivation and restores active foreground t2
        ctrl.onActivityStarted()
        assertTrue(ctrl.computeBackgroundDeactivationDirectives(tabs).isEmpty())
        assertEquals(
            listOf(
                SessionActivationDirective("t1", active = false, highPriority = false),
                SessionActivationDirective("t2", active = true, highPriority = true)
            ),
            ctrl.computeForegroundDirectives(tabs, activeTabId = "t2")
        )
    }

    @Test
    fun lruCapEvictsOldestBackgroundTabProtectsActiveMediaAndParentOpenerAndHandlesTrimMemory() {
        val ctrl = BrowserSessionLifecycleController(maxLiveSessions = 2)
        ctrl.onTabActivated("t1") // seq 1 (oldest)
        ctrl.onTabActivated("t2") // seq 2
        ctrl.onTabActivated("t3") // seq 3 (active)

        val threeOpen = listOf(
            TabSnapshot("t1", isOpen = true, isStartPage = false, isPendingLazyRestore = false),
            TabSnapshot("t2", isOpen = true, isStartPage = false, isPendingLazyRestore = false),
            TabSnapshot("t3", isOpen = true, isStartPage = false, isPendingLazyRestore = false)
        )

        // 1. Standard cap = 2 -> evicts oldest LRU background tab t1
        assertEquals(listOf("t1"), ctrl.selectTabsToHibernate(threeOpen, activeTabId = "t3"))

        // 2. If t1 is playing media, t1 is protected and t2 is evicted instead
        ctrl.setMediaPlaying("t1", true)
        assertEquals(listOf("t2"), ctrl.selectTabsToHibernate(threeOpen, activeTabId = "t3"))
        ctrl.setMediaPlaying("t1", false)

        // 3. Re-touching t1 makes t2 the oldest LRU victim
        ctrl.onTabActivated("t1") // seq 4
        ctrl.onTabActivated("t3") // seq 5
        assertEquals(listOf("t2"), ctrl.selectTabsToHibernate(threeOpen, activeTabId = "t3"))

        // 4. Child window creation (pendingOpenTabIds = {t4}, protectedTabIds = {t4, t2}):
        //    t2 is protected as parent opener, t4 is active pending open -> t1 is evicted!
        val withChildPending = listOf(
            TabSnapshot("t1", isOpen = true, isStartPage = false, isPendingLazyRestore = false),
            TabSnapshot("t2", isOpen = true, isStartPage = false, isPendingLazyRestore = false),
            TabSnapshot("t4", isOpen = false, isStartPage = false, isPendingLazyRestore = false)
        )
        assertEquals(
            listOf("t1"),
            ctrl.selectTabsToHibernate(
                tabs = withChildPending,
                activeTabId = "t4",
                pendingOpenTabIds = setOf("t4"),
                protectedTabIds = setOf("t4", "t2")
            )
        )

        // 5. Trim memory cap override (maxLiveOverride = 1) hibernates ALL background non-media tabs
        assertEquals(
            listOf("t2", "t1"),
            ctrl.selectTabsToHibernate(threeOpen, activeTabId = "t3", maxLiveOverride = 1)
        )

        // 6. Never hibernates active tab even if maxLiveOverride = 1 and only 1 tab is open
        val singleOpen = listOf(
            TabSnapshot("t3", isOpen = true, isStartPage = false, isPendingLazyRestore = false)
        )
        assertTrue(ctrl.selectTabsToHibernate(singleOpen, activeTabId = "t3", maxLiveOverride = 1).isEmpty())

        // 7. onTrimMemory level classification
        @Suppress("DEPRECATION")
        run {
            assertEquals(TrimMemoryAction.CLEAR_FAVICONS_ONLY, ctrl.decideTrimMemoryAction(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
            assertEquals(TrimMemoryAction.CLEAR_FAVICONS_ONLY, ctrl.decideTrimMemoryAction(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE))
            assertEquals(TrimMemoryAction.CLEAR_FAVICONS_AND_HIBERNATE_BACKGROUND, ctrl.decideTrimMemoryAction(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW))
            assertEquals(TrimMemoryAction.CLEAR_FAVICONS_AND_HIBERNATE_BACKGROUND, ctrl.decideTrimMemoryAction(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL))
            assertEquals(TrimMemoryAction.CLEAR_FAVICONS_AND_HIBERNATE_BACKGROUND, ctrl.decideTrimMemoryAction(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND))
            assertEquals(TrimMemoryAction.CLEAR_FAVICONS_AND_HIBERNATE_BACKGROUND, ctrl.decideTrimMemoryAction(ComponentCallbacks2.TRIM_MEMORY_MODERATE))
            assertEquals(TrimMemoryAction.CLEAR_FAVICONS_AND_HIBERNATE_BACKGROUND, ctrl.decideTrimMemoryAction(ComponentCallbacks2.TRIM_MEMORY_COMPLETE))
            assertEquals(TrimMemoryAction.NONE, ctrl.decideTrimMemoryAction(0))
        }
    }

    // ==================== 2. ProxyEngineService Ordering & Option A Exit Policy ====================

    @Test
    fun proxyServiceStartsOnlyAfterTunnelCreationAndAutoStopsOnlyWhenWorkspaceIsCompletelyEmpty() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_stage1_proxy_lifecycle").toFile()
        val repo = createTestRepository(tempRoot)
        val platform = FakeSlotPlatformAdapter(
            filesDir = File(tempRoot, "files"),
            cacheDir = File(tempRoot, "cache")
        )
        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { ep, _ ->
                when (ep.username) {
                    "u-A" -> okExitIp("85.104.194.10", "TR")
                    "u-B" -> okExitIp("198.51.100.20", "US")
                    "u-broken" -> failExitIp("Upstream unreachable")
                    else -> okExitIp("203.0.113.30", "DE")
                }
            },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L
        )
        val sm = BrowserSlotManager(
            platform = platform,
            repository = repo,
            proxyManager = pm,
            gracefulShutdownTimeoutMs = 50L,
            shutdownPollIntervalMs = 5L,
            forceKillVerifyTimeoutMs = 30L,
            forceKillPollIntervalMs = 5L,
            postReleaseBrowserExitTimeoutMs = 150L,
            postReleasePollIntervalMs = 10L
        )

        val tunnelCountsWhenServiceStarted = CopyOnWriteArrayList<Int>()
        platform.onProxyServiceStarted = {
            tunnelCountsWhenServiceStarted.add(pm.snapshot.value.activeTunnels.size)
        }

        try {
            val profBroken = BrowserProfile(
                id = "p-broken", name = "Broken",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "h0", port = 1080, username = "u-broken", password = "pw"),
                preferences = WindowPreferences(stopOpenOnNetworkError = true)
            )
            val profA = BrowserProfile(
                id = "p-A", name = "A",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hA", port = 1080, username = "u-A", password = "pw")
            )
            val profB = BrowserProfile(
                id = "p-B", name = "B",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hB", port = 1080, username = "u-B", password = "pw")
            )
            val profC = BrowserProfile(
                id = "p-C", name = "C",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hC", port = 1080, username = "u-C", password = "pw")
            )
            listOf(profBroken, profA, profB, profC).forEach { repo.saveProfile(it) }

            // 1. Cold open fails in Phase 1 -> ProxyEngineService MUST NOT have started & controlServer MUST auto-stop!
            val brokenRes = sm.launchProfileInternal(profile = profBroken)
            assertTrue(brokenRes.isFailure)
            assertEquals("Failed Phase 1 cold open must never start ProxyEngineService", 0, platform.proxyServiceStartCalls.get())
            assertFalse(platform.isProxyServiceRunning)
            assertEquals("Control server must auto-stop after failed idle cold open", -1, pm.snapshot.value.controlPort)

            // 2. Cold open A succeeds -> ProxyEngineService starts AFTER tunnel creation with activeTunnels == 1 (never 0!)
            assertTrue(sm.launchProfileInternal(profile = profA).isSuccess)
            assertEquals(listOf(1), tunnelCountsWhenServiceStarted.toList())
            assertTrue(platform.isProxyServiceRunning)
            assertTrue(pm.snapshot.value.controlPort > 0)

            // 3. Switch A -> B -> A becomes SUSPENDED, B becomes ACTIVE; notification refresh sees activeTunnels == 1
            assertTrue(sm.launchProfileInternal(profile = profB).isSuccess)
            assertEquals(listOf(1, 1), tunnelCountsWhenServiceStarted.toList())
            assertEquals(WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profA.id))
            assertEquals(WorkspaceContainerState.ACTIVE, sm.getWorkspaceState(profB.id))

            // 4. Option A protection: close ACTIVE B while A is STILL SUSPENDED ->
            //    activeTunnels == 0 and :browser0 is dead, BUT ProxyEngineService & controlServer MUST STAY ALIVE!
            assertTrue(sm.closeProfileCompletely(profB.id).ok)
            assertEquals(0, pm.activeTunnelCount())
            assertEquals(WorkspaceContainerState.CLOSED, sm.getWorkspaceState(profB.id))
            assertEquals(WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profA.id))
            assertTrue("ProxyEngineService MUST stay alive while SUSPENDED container A exists", platform.isProxyServiceRunning)
            assertEquals(0, platform.proxyServiceStopCalls.get())
            assertTrue("ControlServer MUST stay alive while SUSPENDED container A exists", pm.snapshot.value.controlPort > 0)

            // 5. Close last SUSPENDED container A -> workspace now empty -> ProxyEngineService & ControlServer MUST STOP!
            assertTrue(sm.closeProfileCompletely(profA.id).ok)
            assertEquals(WorkspaceContainerState.CLOSED, sm.getWorkspaceState(profA.id))
            assertFalse("ProxyEngineService MUST auto-stop once workspace is completely empty", platform.isProxyServiceRunning)
            assertEquals(1, platform.proxyServiceStopCalls.get())
            assertEquals("ControlServer MUST auto-stop once workspace is completely empty", -1, pm.snapshot.value.controlPort)

            // 6. Launching new container C after idle auto-stop restarts both ControlServer and ProxyEngineService cleanly!
            assertTrue(sm.launchProfileInternal(profile = profC).isSuccess)
            assertTrue(platform.isProxyServiceRunning)
            assertTrue("ControlServer must bind a fresh port after restart", pm.snapshot.value.controlPort > 0)
            assertEquals(listOf(1, 1, 1), tunnelCountsWhenServiceStarted.toList())

            // 7. clearAllBrowserCachesSafely() empties workspace & stops idle ProxyEngineService + ControlServer
            sm.clearAllBrowserCachesSafely()
            assertFalse(platform.isProxyServiceRunning)
            assertEquals(-1, pm.snapshot.value.controlPort)
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    // ==================== 3. releaseSlot() Orphan Reaping & Real /slot_closed HTTP ====================

    @Test
    fun releaseSlotReapsLingeringCrashhelperAfterBrowser0ExitAndHonorsOptionAOverLoopbackHttp() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_stage1_release_reap").toFile()
        val repo = createTestRepository(tempRoot)
        val platform = FakeSlotPlatformAdapter(
            filesDir = File(tempRoot, "files"),
            cacheDir = File(tempRoot, "cache")
        )
        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { ep, _ ->
                if (ep.username == "u-A") okExitIp("85.104.194.10", "TR")
                else okExitIp("198.51.100.20", "US")
            },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L
        )
        val sm = BrowserSlotManager(
            platform = platform,
            repository = repo,
            proxyManager = pm,
            gracefulShutdownTimeoutMs = 50L,
            shutdownPollIntervalMs = 5L,
            forceKillVerifyTimeoutMs = 30L,
            forceKillPollIntervalMs = 5L,
            postReleaseBrowserExitTimeoutMs = 400L,
            postReleasePollIntervalMs = 10L
        )
        val http = OkHttpClient()

        try {
            val profA = BrowserProfile(
                id = "rel-A", name = "Rel-A",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hA", port = 1080, username = "u-A", password = "pw")
            )
            val profB = BrowserProfile(
                id = "rel-B", name = "Rel-B",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hB", port = 1080, username = "u-B", password = "pw")
            )
            repo.saveProfile(profA)
            repo.saveProfile(profB)

            // Case 1: Only A is open. User closes A from inside :browser0 via real POST /slot_closed.
            // :browser0 exits 30ms AFTER receiving 200 OK while :crashhelper & :media linger as orphans!
            assertTrue(sm.launchProfileInternal(profile = profA).isSuccess)
            val controlPort1 = pm.snapshot.value.controlPort
            assertTrue(controlPort1 > 0)

            platform.runningProcesses.clear()
            platform.runningProcesses.addAll(
                listOf(
                    RunningChildProcess(5001, "com.phonebrowser.app:browser0"),
                    RunningChildProcess(5002, "com.phonebrowser.app:crashhelper"),
                    RunningChildProcess(5003, "com.phonebrowser.app:media")
                )
            )
            val geckoTemp = File(platform.cacheDir, "gecko_temp").apply { mkdirs() }
            val tempArtifact = File(geckoTemp, "orphan.tmp").apply { writeText("junk") }

            // Simulate BrowserActivity calling POST /slot_closed, getting 200 OK, THEN killing :browser0
            val resp1 = http.newCall(
                Request.Builder()
                    .url("http://127.0.0.1:$controlPort1/slot_closed?profileId=${profA.id}&slot=0")
                    .header("X-PB-Token", pm.controlToken)
                    .post("".toRequestBody("application/json".toMediaType()))
                    .build()
            ).execute().use { resp ->
                assertEquals("POST /slot_closed MUST receive clean 200 OK before server stops", 200, resp.code)
                resp.body?.string().orEmpty()
            }
            assertTrue(resp1.contains("\"ok\":true"))
            assertFalse("Orphan cleanup must NOT kill :browser0 itself before it exits", platform.killedPids.contains(5001))

            // Now :browser0 finishes Process.killProcess(myPid()), leaving :crashhelper (5002) & :media (5003)
            delay(30L)
            platform.runningProcesses.removeIf { it.pid == 5001 }

            // Wait briefly for post-release cleanup to reap orphans, clean gecko_temp, and stop idle service + controlServer
            var ticks = 0
            while ((platform.isProxyServiceRunning || pm.snapshot.value.controlPort > 0 || platform.runningProcesses.isNotEmpty()) && ticks < 40) {
                delay(15L)
                ticks++
            }
            assertTrue("Lingering :crashhelper & :media MUST be reaped after :browser0 exits", platform.killedPids.containsAll(listOf(5002, 5003)))
            assertFalse(":browser0 pid must not have been force-killed", platform.killedPids.contains(5001))
            assertFalse("Shared gecko_temp must be cleaned once children reach 0", tempArtifact.exists())
            assertFalse("ProxyEngineService must auto-stop when 0 tunnels & 0 suspended containers remain", platform.isProxyServiceRunning)
            assertEquals("ControlServer must auto-stop when idle", -1, pm.snapshot.value.controlPort)

            // Case 2: A=SUSPENDED, B=ACTIVE. User closes B inside :browser0 -> :crashhelper IS reaped,
            //         but ProxyEngineService & ControlServer MUST STAY ALIVE because A is SUSPENDED!
            assertTrue(sm.launchProfileInternal(profile = profA).isSuccess)
            assertTrue(sm.launchProfileInternal(profile = profB).isSuccess)
            platform.killedPids.clear()
            platform.runningProcesses.clear()
            platform.runningProcesses.addAll(
                listOf(
                    RunningChildProcess(6001, "com.phonebrowser.app:browser0"),
                    RunningChildProcess(6002, "com.phonebrowser.app:crashhelper")
                )
            )
            // Simulate :browser0 exited and called releaseSlot(profB)
            platform.runningProcesses.removeIf { it.pid == 6001 }
            sm.releaseSlot(profB.id, 0)

            var ticks2 = 0
            while (platform.runningProcesses.isNotEmpty() && ticks2 < 40) {
                delay(15L)
                ticks2++
            }
            assertTrue("Orphan :crashhelper (6002) MUST be reaped even when a SUSPENDED container exists", platform.killedPids.contains(6002))
            assertEquals(WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profA.id))
            assertTrue("ProxyEngineService MUST stay alive while A is SUSPENDED", platform.isProxyServiceRunning)
            assertTrue("ControlServer MUST stay alive while A is SUSPENDED", pm.snapshot.value.controlPort > 0)

            // Case 3: Stale delayed releaseSlot for already-closed profB while profA is resumed ACTIVE
            //         MUST NOT kill profA's children or stop ProxyEngineService!
            assertTrue(sm.launchProfileInternal(profile = profA).isSuccess)
            val activePids = platform.runningProcesses.map { it.pid }
            platform.killedPids.clear()
            sm.releaseSlot(profB.id, 0)
            delay(80L)
            assertTrue("Stale releaseSlot MUST NOT kill any active process", platform.killedPids.isEmpty())
            assertEquals(activePids, platform.runningProcesses.map { it.pid })
            assertTrue(platform.isProxyServiceRunning)
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun rapidRelaunchDuringPostReleaseCleanupDoesNotKillNewBrowser0Children() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_stage1_rapid_relaunch").toFile()
        val repo = createTestRepository(tempRoot)
        val platform = FakeSlotPlatformAdapter(
            filesDir = File(tempRoot, "files"),
            cacheDir = File(tempRoot, "cache")
        )
        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { _, _ -> okExitIp("198.51.100.55", "US") },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L
        )
        val sm = BrowserSlotManager(
            platform = platform,
            repository = repo,
            proxyManager = pm,
            gracefulShutdownTimeoutMs = 50L,
            shutdownPollIntervalMs = 5L,
            forceKillVerifyTimeoutMs = 30L,
            forceKillPollIntervalMs = 5L,
            postReleaseBrowserExitTimeoutMs = 300L,
            postReleasePollIntervalMs = 15L
        )

        try {
            val profA = BrowserProfile(
                id = "race-A", name = "Race-A",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hA", port = 1080, username = "u-A", password = "pw")
            )
            repo.saveProfile(profA)
            assertTrue(sm.launchProfileInternal(profile = profA).isSuccess)

            // :browser0 hasn't exited yet when /slot_closed arrives, and user immediately taps Launch again!
            platform.runningProcesses.clear()
            platform.runningProcesses.add(RunningChildProcess(7001, "com.phonebrowser.app:browser0"))
            sm.releaseSlot(profA.id, 0)

            // Immediately re-launch profA while post-release cleanup is polling for old :browser0 exit
            val relaunchCount = AtomicInteger(0)
            val job = launch(Dispatchers.IO) {
                delay(5L)
                val res = sm.launchProfileInternal(profile = profA)
                if (res.isSuccess) relaunchCount.incrementAndGet()
            }
            job.join()
            delay(100L)

            assertEquals(1, relaunchCount.get())
            assertEquals(WorkspaceContainerState.ACTIVE, sm.getWorkspaceState(profA.id))
            assertTrue("New :browser0 and its children must stay alive", platform.runningProcesses.any { it.processName.endsWith(":browser0") })
            assertTrue(platform.isProxyServiceRunning)
            assertTrue(pm.snapshot.value.controlPort > 0)
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun unopenedStartPagePreservesLiveWebTabsAndTrimMemoryOverrideZeroHibernatesBackgroundTabs() {
        val ctrl = BrowserSessionLifecycleController(maxLiveSessions = 2)
        ctrl.onTabActivated("web-1")
        ctrl.onTabActivated("web-2")
        ctrl.onTabActivated("start-3")

        // 1. Two live web tabs + one unopened Start Page tab -> liveCount == 2 (at cap), so NO web tab is evicted!
        val twoWebPlusUnopenedStart = listOf(
            TabSnapshot("web-1", isOpen = true, isStartPage = false, isPendingLazyRestore = false),
            TabSnapshot("web-2", isOpen = true, isStartPage = false, isPendingLazyRestore = false),
            TabSnapshot("start-3", isOpen = false, isStartPage = true, isPendingLazyRestore = false)
        )
        assertTrue(
            "Opening an unopened Start Page must NOT evict live web tabs",
            ctrl.selectTabsToHibernate(twoWebPlusUnopenedStart, activeTabId = "start-3").isEmpty()
        )

        // 2. Under severe onTrimMemory (maxLiveOverride = 0) with unopened Start Page active,
        //    even a single open background web tab MUST be hibernated, while playing-media tabs remain protected!
        val singleBgWebWithStartActive = listOf(
            TabSnapshot("web-1", isOpen = true, isStartPage = false, isPendingLazyRestore = false),
            TabSnapshot("start-3", isOpen = false, isStartPage = true, isPendingLazyRestore = false)
        )
        assertEquals(
            listOf("web-1"),
            ctrl.selectTabsToHibernate(singleBgWebWithStartActive, activeTabId = "start-3", maxLiveOverride = 0)
        )

        // With active open web tab + background web tab + background media tab, maxLiveOverride = 0
        // hibernates ONLY the non-media background tab and protects BOTH active and media tabs.
        ctrl.setMediaPlaying("web-media", true)
        val mixedOpen = listOf(
            TabSnapshot("web-1", isOpen = true, isStartPage = false, isPendingLazyRestore = false),
            TabSnapshot("web-media", isOpen = true, isStartPage = false, isPendingLazyRestore = false),
            TabSnapshot("web-active", isOpen = true, isStartPage = false, isPendingLazyRestore = false)
        )
        assertEquals(
            listOf("web-1"),
            ctrl.selectTabsToHibernate(mixedOpen, activeTabId = "web-active", maxLiveOverride = 0)
        )

        // 3. Multi-tab background media: pausing one media tab while another continues playing
        //    makes the paused tab eligible for background deactivation while keeping the playing tab untouched.
        ctrl.setMediaPlaying("web-active", true)
        ctrl.onActivityStopped()
        assertEquals(
            listOf(SessionActivationDirective("web-1", active = false, highPriority = false)),
            ctrl.computeBackgroundDeactivationDirectives(mixedOpen)
        )
        ctrl.setMediaPlaying("web-active", false)
        assertTrue("Another tab is still playing media", ctrl.hasAnyPlayingMedia())
        assertEquals(
            listOf(
                SessionActivationDirective("web-1", active = false, highPriority = false),
                SessionActivationDirective("web-active", active = false, highPriority = false)
            ),
            ctrl.computeBackgroundDeactivationDirectives(mixedOpen)
        )
    }

    @Test
    fun closeProfileCompletelyReapsOrphanCrashhelperAfterLmkKilledBrowser0() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_stage1_lmk_orphan").toFile()
        val repo = createTestRepository(tempRoot)
        val platform = FakeSlotPlatformAdapter(
            filesDir = File(tempRoot, "files"),
            cacheDir = File(tempRoot, "cache")
        )
        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { _, _ -> okExitIp("198.51.100.77", "US") },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L
        )
        val sm = BrowserSlotManager(
            platform = platform,
            repository = repo,
            proxyManager = pm,
            gracefulShutdownTimeoutMs = 50L,
            shutdownPollIntervalMs = 5L,
            forceKillVerifyTimeoutMs = 30L,
            forceKillPollIntervalMs = 5L,
            launchGracePeriodMs = 0L
        )

        try {
            val profA = BrowserProfile(
                id = "lmk-A", name = "LMK-A",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hA", port = 1080, username = "u-A", password = "pw")
            )
            repo.saveProfile(profA)
            assertTrue(sm.launchProfileInternal(profile = profA).isSuccess)

            // Simulate Android LMK killing :browser0 while :crashhelper lingers as an orphan process
            platform.runningProcesses.clear()
            platform.runningProcesses.add(RunningChildProcess(8802, "com.phonebrowser.app:crashhelper"))
            val geckoTemp = File(platform.cacheDir, "gecko_temp").apply { mkdirs() }
            val leftover = File(geckoTemp, "lmk.tmp").apply { writeText("stale") }
            platform.killedPids.clear()

            // closeProfileCompletely() calls reconcileProcessState() which demotes A to SUSPENDED first;
            // even though isCurrentlyActive is now false, it MUST still reap orphan :crashhelper & stop service!
            val closeRes = sm.closeProfileCompletely(profA.id)
            assertTrue(closeRes.ok)
            assertTrue("Orphan :crashhelper (8802) MUST be reaped", platform.killedPids.contains(8802))
            assertTrue(platform.runningProcesses.isEmpty())
            assertFalse("gecko_temp MUST be cleaned once 0 Gecko children remain", leftover.exists())
            assertFalse("ProxyEngineService MUST stop when workspace is empty", platform.isProxyServiceRunning)
            assertEquals("ControlServer MUST stop when workspace is empty", -1, pm.snapshot.value.controlPort)
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun cancelledQueuedLaunchAfterFailedColdOpenStillStopsIdleControlServer() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_stage1_cancel_queue").toFile()
        val repo = createTestRepository(tempRoot)
        val platform = FakeSlotPlatformAdapter(
            filesDir = File(tempRoot, "files"),
            cacheDir = File(tempRoot, "cache")
        )
        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { _, _ ->
                delay(120L)
                failExitIp("Simulated network failure")
            },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L
        )
        val sm = BrowserSlotManager(
            platform = platform,
            repository = repo,
            proxyManager = pm,
            gracefulShutdownTimeoutMs = 50L,
            shutdownPollIntervalMs = 5L
        )

        try {
            val profBroken = BrowserProfile(
                id = "cancel-broken", name = "CancelBroken",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "h0", port = 1080, username = "u0", password = "pw"),
                preferences = WindowPreferences(stopOpenOnNetworkError = true)
            )
            repo.saveProfile(profBroken)

            val job1 = launch(Dispatchers.IO) {
                sm.launchProfileInternal(profile = profBroken)
            }
            // Wait until job1 holds launchMutex and starts controlServer
            delay(25L)
            assertTrue("ControlServer should be active during in-flight Phase 1", pm.snapshot.value.controlPort > 0)

            // Queue job2 waiting on launchMutex so pendingLaunchOps == 2 when job1 exits lock
            val job2 = launch(Dispatchers.IO) {
                sm.launchProfileInternal(profile = profBroken)
            }
            delay(20L)
            // Cancel job2 while still queued on launchMutex (never enters lock!)
            job2.cancel()
            job2.join()
            job1.join()

            assertEquals("ControlServer MUST stop once queued cancelled launch drains to idle", -1, pm.snapshot.value.controlPort)
            assertFalse(platform.isProxyServiceRunning)
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    // ==================== 4. Shutdown Hook, Direct /slot_closed & Reconcile Race ====================

    @Test
    fun slotCloseNotifierDeliversDirectHttpOnceAcrossShutdownHookAndNormalExitAndRejectsBadAuth() {
        val received = CopyOnWriteArrayList<Pair<String, Int>>()
        val server = ProxyControlServer(
            authToken = "sec-tok-99",
            onStatus = { ControlStatusResponse(ok = true, profileId = it) },
            onRotate = { ControlStatusResponse(ok = true, profileId = it) },
            onSaveCookies = { _, _ -> true },
            onSlotClosed = { pid, slot -> received.add(pid to slot) }
        )
        val port = server.start()
        try {
            // 1. Direct HttpURLConnection POST /slot_closed rejects invalid inputs & bad auth
            assertFalse(BrowserSlotCloseNotifier.postSlotClosedDirect(-1, "sec-tok-99", "p1", 0))
            assertFalse(BrowserSlotCloseNotifier.postSlotClosedDirect(port, "sec-tok-99", "", 0))
            assertFalse(BrowserSlotCloseNotifier.postSlotClosedDirect(port, "wrong-tok", "p1", 0))
            assertTrue(received.isEmpty())

            // 2. Armed shutdown hook fires direct HttpURLConnection POST /slot_closed exactly once,
            //    and subsequent normal notifyOnceOffMainThreadSync() is a no-op (no duplicate callback!)
            val hooks = CopyOnWriteArrayList<Thread>()
            val removedHooks = CopyOnWriteArrayList<Thread>()
            val notifierA = BrowserSlotCloseNotifier(
                registerRuntimeHook = { hooks.add(it) },
                unregisterRuntimeHook = { removedHooks.add(it) }
            )
            notifierA.armShutdownHook(port, "sec-tok-99", "prof-hook-1", 0)
            notifierA.armShutdownHook(port, "sec-tok-99", "prof-hook-1", 0) // idempotent arm
            assertEquals("armShutdownHook must register at most one hook", 1, hooks.size)

            // Simulate JVM executing the shutdown hook thread on System.exit(0)
            hooks.single().run()
            assertTrue(notifierA.hasNotified())
            assertEquals(listOf("prof-hook-1" to 0), received.toList())

            // Subsequent normal finalize path MUST NOT emit a second POST /slot_closed
            assertFalse(notifierA.notifyOnceOffMainThreadSync(port, "sec-tok-99", "prof-hook-1", 0))
            assertEquals(1, received.size)

            // 3. Normal onShutdown() path disarms hook, delivers POST /slot_closed once off main thread,
            //    and any racing hook execution afterwards is a no-op
            received.clear()
            hooks.clear()
            removedHooks.clear()
            val notifierB = BrowserSlotCloseNotifier(
                registerRuntimeHook = { hooks.add(it) },
                unregisterRuntimeHook = { removedHooks.add(it) }
            )
            notifierB.armShutdownHook(port, "sec-tok-99", "prof-normal-2", 0)
            assertEquals(1, hooks.size)
            val hookThread = hooks.single()

            notifierB.disarmShutdownHook()
            assertEquals(listOf(hookThread), removedHooks.toList())
            assertTrue(notifierB.notifyOnceOffMainThreadSync(port, "sec-tok-99", "prof-normal-2", 0))
            assertEquals(listOf("prof-normal-2" to 0), received.toList())

            // Even if hook thread somehow ran concurrently after normal path, AtomicBoolean prevents duplicate
            hookThread.run()
            assertEquals(1, received.size)
        } finally {
            server.stop()
        }
    }

    @Test
    fun reconcileProcessStateRacingAheadOfSlotClosedStillTransitionsToClosedReapsCrashhelperAndStopsService() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_stage1_reconcile_race").toFile()
        val repo = createTestRepository(tempRoot)
        val platform = FakeSlotPlatformAdapter(
            filesDir = File(tempRoot, "files"),
            cacheDir = File(tempRoot, "cache")
        )
        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { ep, _ ->
                if (ep.username == "u-A") okExitIp("85.104.194.10", "TR")
                else okExitIp("198.51.100.20", "US")
            },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L
        )
        val sm = BrowserSlotManager(
            platform = platform,
            repository = repo,
            proxyManager = pm,
            gracefulShutdownTimeoutMs = 50L,
            shutdownPollIntervalMs = 5L,
            forceKillVerifyTimeoutMs = 30L,
            forceKillPollIntervalMs = 5L,
            launchGracePeriodMs = 0L,
            postReleaseBrowserExitTimeoutMs = 300L,
            postReleasePollIntervalMs = 10L
        )

        try {
            val profA = BrowserProfile(
                id = "race-close-A", name = "RaceClose-A",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hA", port = 1080, username = "u-A", password = "pw")
            )
            val profB = BrowserProfile(
                id = "race-close-B", name = "RaceClose-B",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hB", port = 1080, username = "u-B", password = "pw")
            )
            repo.saveProfile(profA)
            repo.saveProfile(profB)

            // 1. Launch A, then simulate :browser0 exiting while :crashhelper lingers AND
            //    MainActivity.onResume()->reconcileProcessState() beats POST /slot_closed by 1ms!
            assertTrue(sm.launchProfileInternal(profile = profA).isSuccess)
            val controlPort = pm.snapshot.value.controlPort
            assertTrue(controlPort > 0)

            platform.runningProcesses.clear()
            platform.runningProcesses.add(RunningChildProcess(9102, "com.phonebrowser.app:crashhelper_disable_art_image_"))
            val geckoTemp = File(platform.cacheDir, "gecko_temp").apply { mkdirs() }
            val tempFile = File(geckoTemp, "race.tmp").apply { writeText("temp") }
            platform.killedPids.clear()

            // MainActivity.onResume() runs BEFORE /slot_closed arrives -> temporarily demotes A to SUSPENDED
            sm.reconcileProcessState(ignoreGracePeriod = true)
            assertEquals(WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profA.id))
            assertTrue("Option A keeps ProxyEngineService alive during tentative SUSPENDED", platform.isProxyServiceRunning)

            // 2ms later, :browser0's direct POST /slot_closed arrives over loopback HTTP!
            assertTrue(BrowserSlotCloseNotifier.postSlotClosedDirect(controlPort, pm.controlToken, profA.id, 0))

            var ticks = 0
            while ((platform.isProxyServiceRunning || pm.snapshot.value.controlPort > 0 || platform.runningProcesses.isNotEmpty()) && ticks < 40) {
                delay(15L)
                ticks++
            }
            assertEquals("Explicit /slot_closed must promote race-demoted container to CLOSED", WorkspaceContainerState.CLOSED, sm.getWorkspaceState(profA.id))
            assertTrue("Orphan :crashhelper MUST be reaped after race recovery", platform.killedPids.contains(9102))
            assertFalse("Shared gecko_temp MUST be cleaned", tempFile.exists())
            assertFalse("ProxyEngineService MUST stop once workspace is empty", platform.isProxyServiceRunning)
            assertEquals("ControlServer MUST stop once workspace is empty", -1, pm.snapshot.value.controlPort)

            // 2. Real LMK kill (NO /slot_closed), then launch B -> launchSeq advances;
            //    a stale/late /slot_closed(A) from old seq MUST NOT wipe LMK-suspended A!
            assertTrue(sm.launchProfileInternal(profile = profA).isSuccess)
            platform.runningProcesses.clear()
            sm.reconcileProcessState(ignoreGracePeriod = true)
            assertEquals(WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profA.id))

            assertTrue(sm.launchProfileInternal(profile = profB).isSuccess)
            assertEquals(WorkspaceContainerState.ACTIVE, sm.getWorkspaceState(profB.id))
            assertEquals(WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profA.id))

            sm.releaseSlot(profA.id, 0)
            delay(50L)
            assertEquals("Stale /slot_closed from older launchSeq MUST NOT wipe SUSPENDED A", WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profA.id))
            assertEquals(WorkspaceContainerState.ACTIVE, sm.getWorkspaceState(profB.id))

            // 3. Concurrent closeProfileCompletely(suspendedA) briefly holding launchMutex must NOT cause
            //    schedulePostReleaseCleanup() for closing active B to drop :crashhelper reaping!
            platform.runningProcesses.clear()
            platform.runningProcesses.addAll(
                listOf(
                    RunningChildProcess(9201, "com.phonebrowser.app:browser0"),
                    RunningChildProcess(9202, "com.phonebrowser.app:crashhelper_disable_art_image_")
                )
            )
            platform.killedPids.clear()
            sm.releaseSlot(profB.id, 0)
            val closeAJob = launch(Dispatchers.IO) {
                sm.closeProfileCompletely(profA.id)
            }
            delay(15L)
            platform.runningProcesses.removeIf { it.pid == 9201 }
            closeAJob.join()

            var ticks2 = 0
            while ((platform.isProxyServiceRunning || pm.snapshot.value.controlPort > 0 || platform.runningProcesses.isNotEmpty()) && ticks2 < 40) {
                delay(15L)
                ticks2++
            }
            assertEquals(WorkspaceContainerState.CLOSED, sm.getWorkspaceState(profA.id))
            assertEquals(WorkspaceContainerState.CLOSED, sm.getWorkspaceState(profB.id))
            assertTrue("Orphan :crashhelper (9202) MUST still be reaped despite concurrent closeProfileCompletely", platform.killedPids.contains(9202))
            assertFalse("ProxyEngineService MUST stop once both A and B are closed", platform.isProxyServiceRunning)
            assertEquals("ControlServer MUST stop once idle", -1, pm.snapshot.value.controlPort)
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun reconcileProcessStateImmediatelyReapsLmkOrphanCrashhelperAndMediaWhilePreservingOptionA() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_stage1_lmk_reconcile_reap").toFile()
        val repo = createTestRepository(tempRoot)
        val platform = FakeSlotPlatformAdapter(
            filesDir = File(tempRoot, "files"),
            cacheDir = File(tempRoot, "cache")
        )
        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { _, _ -> okExitIp("85.104.194.10", "TR") },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L
        )
        val sm = BrowserSlotManager(
            platform = platform,
            repository = repo,
            proxyManager = pm,
            gracefulShutdownTimeoutMs = 50L,
            shutdownPollIntervalMs = 5L,
            forceKillVerifyTimeoutMs = 30L,
            forceKillPollIntervalMs = 5L,
            launchGracePeriodMs = 0L,
            postReleaseBrowserExitTimeoutMs = 200L,
            postReleasePollIntervalMs = 10L
        )

        try {
            val profA = BrowserProfile(
                id = "lmk-reap-A", name = "LMK-Reap-A",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hA", port = 1080, username = "u-A", password = "pw")
            )
            repo.saveProfile(profA)
            assertTrue(sm.launchProfileInternal(profile = profA).isSuccess)

            // Simulate Android LMK killing :browser0 while :crashhelper and :media survive as orphans
            platform.runningProcesses.clear()
            platform.runningProcesses.addAll(
                listOf(
                    RunningChildProcess(9402, "com.phonebrowser.app:crashhelper_disable_art_image_"),
                    RunningChildProcess(9403, "com.phonebrowser.app:media")
                )
            )
            val geckoTemp = File(platform.cacheDir, "gecko_temp").apply { mkdirs() }
            val tempFile = File(geckoTemp, "lmk_orphan.tmp").apply { writeText("stale") }
            platform.killedPids.clear()

            // MainActivity.onResume() calls reconcileProcessState() -> must demote to SUSPENDED,
            // stop tunnel, AND reap orphan :crashhelper + :media while keeping Option A service alive!
            sm.reconcileProcessState(ignoreGracePeriod = true)
            assertEquals(WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profA.id))
            assertFalse("Tunnel must be stopped on LMK demotion", pm.hasActiveTunnel(profA.id))

            var ticks = 0
            while ((platform.runningProcesses.isNotEmpty() || tempFile.exists()) && ticks < 80) {
                delay(15L)
                ticks++
            }
            assertTrue("Orphan :crashhelper & :media MUST be reaped on reconcileProcessState()", platform.killedPids.containsAll(listOf(9402, 9403)))
            assertTrue(platform.runningProcesses.isEmpty())
            assertFalse("gecko_temp MUST be cleaned once 0 Gecko children remain", tempFile.exists())
            assertTrue("Option A MUST keep ProxyEngineService alive for LMK-suspended container", platform.isProxyServiceRunning)
            assertTrue("Option A MUST keep ControlServer alive for LMK-suspended container", pm.snapshot.value.controlPort > 0)
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun launchSeqCorrelatedSlotClosedRejectsStaleTunnelKillAndRecoversAcrossInterveningFailedLaunch() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_stage1_launch_seq").toFile()
        val repo = createTestRepository(tempRoot)
        val platform = FakeSlotPlatformAdapter(
            filesDir = File(tempRoot, "files"),
            cacheDir = File(tempRoot, "cache")
        )
        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { ep, _ ->
                if (ep.username == "u-broken") {
                    delay(80L)
                    failExitIp("Broken proxy")
                } else {
                    okExitIp("85.104.194.10", "TR")
                }
            },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L
        )
        val sm = BrowserSlotManager(
            platform = platform,
            repository = repo,
            proxyManager = pm,
            gracefulShutdownTimeoutMs = 50L,
            shutdownPollIntervalMs = 5L,
            forceKillVerifyTimeoutMs = 30L,
            forceKillPollIntervalMs = 5L,
            launchGracePeriodMs = 0L,
            postReleaseBrowserExitTimeoutMs = 200L,
            postReleasePollIntervalMs = 10L
        )

        try {
            val profA = BrowserProfile(
                id = "seq-A", name = "Seq-A",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hA", port = 1080, username = "u-A", password = "pw")
            )
            val profBroken = BrowserProfile(
                id = "seq-broken", name = "Seq-Broken",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.MANUAL, host = "hB", port = 1080, username = "u-broken", password = "pw"),
                preferences = WindowPreferences(stopOpenOnNetworkError = true)
            )
            repo.saveProfile(profA)
            repo.saveProfile(profBroken)

            // 1. Launch A (seq1), close A, immediately re-launch A (seq2).
            //    A stale HTTP POST /slot_closed carrying seq1 MUST NOT kill A's active seq2 tunnel or slot!
            assertTrue(sm.launchProfileInternal(profile = profA).isSuccess)
            val seq1 = platform.launchedSpecs.last().launchSeq
            assertTrue(seq1 > 0L)
            assertTrue(sm.closeProfileCompletely(profA.id).ok)

            assertTrue(sm.launchProfileInternal(profile = profA).isSuccess)
            val seq2 = platform.launchedSpecs.last().launchSeq
            assertTrue(seq2 > seq1)
            val controlPort = pm.snapshot.value.controlPort
            assertTrue(pm.hasActiveTunnel(profA.id))
            platform.killedPids.clear()

            assertTrue(BrowserSlotCloseNotifier.postSlotClosedDirect(controlPort, pm.controlToken, profA.id, 0, launchSeq = seq1))
            delay(60L)
            assertEquals("Stale launchSeq /slot_closed MUST NOT clear new active slot", WorkspaceContainerState.ACTIVE, sm.getWorkspaceState(profA.id))
            assertTrue("Stale launchSeq /slot_closed MUST NOT stop active tunnel", pm.hasActiveTunnel(profA.id))
            assertTrue("Stale launchSeq /slot_closed MUST NOT reap active children", platform.killedPids.isEmpty())

            // 2. Race: :browser0 exits cleanly, reconcileProcessState() demotes A to SUSPENDED,
            //    then a failed Phase 1 launch of profBroken bumps launchSeq BEFORE POST /slot_closed(A, seq2) arrives!
            //    Correlating by seq2 MUST still promote A to CLOSED and stop idle service!
            platform.runningProcesses.clear()
            sm.reconcileProcessState(ignoreGracePeriod = true)
            assertEquals(WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profA.id))

            assertTrue(sm.launchProfileInternal(profile = profBroken).isFailure)
            assertEquals(WorkspaceContainerState.SUSPENDED, sm.getWorkspaceState(profA.id))
            val controlPortAfterFail = pm.snapshot.value.controlPort
            assertTrue(controlPortAfterFail > 0)

            assertTrue(BrowserSlotCloseNotifier.postSlotClosedDirect(controlPortAfterFail, pm.controlToken, profA.id, 0, launchSeq = seq2))
            var ticks = 0
            while ((platform.isProxyServiceRunning || pm.snapshot.value.controlPort > 0) && ticks < 40) {
                delay(15L)
                ticks++
            }
            assertEquals("Exact launchSeq match MUST promote race-demoted A to CLOSED even after failed Phase 1 bumped launchSeq", WorkspaceContainerState.CLOSED, sm.getWorkspaceState(profA.id))
            assertFalse("ProxyEngineService MUST stop once workspace is empty", platform.isProxyServiceRunning)
            assertEquals("ControlServer MUST stop once workspace is empty", -1, pm.snapshot.value.controlPort)

            // 3. Active A closes cleanly while a slow failing Phase 1 launch of profBroken is in-flight
            //    (pendingLaunchOps == 1 skips releaseSlot's cleanup). When profBroken fails in Phase 1,
            //    its finally block MUST still reap A's orphan :crashhelper and stop idle service!
            assertTrue(sm.launchProfileInternal(profile = profA).isSuccess)
            val seq3 = platform.launchedSpecs.last().launchSeq
            val cp3 = pm.snapshot.value.controlPort
            platform.runningProcesses.clear()
            platform.runningProcesses.add(RunningChildProcess(9502, "com.phonebrowser.app:crashhelper_disable_art_image_"))
            platform.killedPids.clear()

            val brokenJob = launch(Dispatchers.IO) {
                sm.launchProfileInternal(profile = profBroken)
            }
            delay(20L) // profBroken is now inside slow Phase 1 with pendingLaunchOps == 1
            assertTrue(BrowserSlotCloseNotifier.postSlotClosedDirect(cp3, pm.controlToken, profA.id, 0, launchSeq = seq3))
            brokenJob.join()

            var ticks2 = 0
            while ((platform.isProxyServiceRunning || pm.snapshot.value.controlPort > 0 || platform.runningProcesses.isNotEmpty()) && ticks2 < 40) {
                delay(15L)
                ticks2++
            }
            assertEquals(WorkspaceContainerState.CLOSED, sm.getWorkspaceState(profA.id))
            assertTrue("Orphan :crashhelper (9502) MUST be reaped after failing Phase 1 drains", platform.killedPids.contains(9502))
            assertFalse("ProxyEngineService MUST stop after failing Phase 1 drains", platform.isProxyServiceRunning)
            assertEquals("ControlServer MUST stop after failing Phase 1 drains", -1, pm.snapshot.value.controlPort)
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun slotCloseNotifierBypassesBrokenSystemProxySelectorAndForwardsLaunchSeq() {
        val received = CopyOnWriteArrayList<Triple<String, Int, Long>>()
        val server = ProxyControlServer(
            authToken = "tok-noproxy",
            onStatus = { ControlStatusResponse(ok = true, profileId = it) },
            onRotate = { ControlStatusResponse(ok = true, profileId = it) },
            onSaveCookies = { _, _ -> true },
            onSlotClosed = { _, _ -> },
            onSlotClosedWithSeq = { pid, slot, seq -> received.add(Triple(pid, slot, seq)) }
        )
        val port = server.start()
        val originalSelector = ProxySelector.getDefault()
        try {
            // Install a broken default HTTP ProxySelector simulating a misconfigured system Wi-Fi HTTP proxy
            ProxySelector.setDefault(object : ProxySelector() {
                override fun select(uri: URI?): MutableList<Proxy> =
                    mutableListOf(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", 1)))

                override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
            })

            val ok = BrowserSlotCloseNotifier.postSlotClosedDirect(
                controlPort = port,
                controlToken = "tok-noproxy",
                profileId = "prof-direct-loopback",
                slotIndex = 0,
                launchSeq = 42L
            )
            assertTrue("POST /slot_closed MUST bypass system ProxySelector via Proxy.NO_PROXY", ok)
            assertEquals(listOf(Triple("prof-direct-loopback", 0, 42L)), received.toList())
        } finally {
            ProxySelector.setDefault(originalSelector)
            server.stop()
        }
    }
}
