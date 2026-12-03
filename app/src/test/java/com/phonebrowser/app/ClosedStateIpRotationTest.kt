package com.phonebrowser.app

import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.DeviceTemplates
import com.phonebrowser.app.data.model.DynamicApiPool
import com.phonebrowser.app.data.model.ExitIpInfo
import com.phonebrowser.app.data.model.ProfileProxyBinding
import com.phonebrowser.app.data.model.ProxyBindingMode
import com.phonebrowser.app.data.model.ProxyNode
import com.phonebrowser.app.data.model.ProxyProtocol
import com.phonebrowser.app.data.model.ResolvedProxyEndpoint
import com.phonebrowser.app.data.model.SessionRotationMode
import com.phonebrowser.app.proxy.ControlStatusResponse
import com.phonebrowser.app.proxy.ProxyManager
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class ClosedStateIpRotationTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test
    fun canRotateProfileIpClassifiesDirectStaticAndDynamicAccurately() {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_can_rotate").toFile()
        try {
            val repo = createTestRepository(tempRoot)
            val staticPoolNode = ProxyNode(
                id = "node-static",
                name = "Static US",
                host = "198.51.100.10",
                port = 1080,
                username = "alice",
                password = "secret"
            )
            val sidPoolNode = ProxyNode(
                id = "node-sid",
                name = "ArxLabs Dynamic",
                host = "us.arxlabs.io",
                port = 3010,
                username = "acct-region-TR-sid-1f5wc15D-t-30",
                password = "pw",
                isDynamic = true
            )
            val webhookPoolNode = ProxyNode(
                id = "node-hook",
                name = "4G Mobile",
                host = "203.0.113.5",
                port = 8080,
                refreshUrl = "https://4g.example.com/rotate?id=1",
                isDynamic = true
            )
            repo.saveProxyNodes(listOf(staticPoolNode, sidPoolNode, webhookPoolNode))

            val directProfile = BrowserProfile(
                name = "Direct",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.DIRECT)
            )
            val staticManualProfile = BrowserProfile(
                name = "StaticManual",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL,
                    host = "198.51.100.20",
                    port = 1080,
                    username = "bob",
                    password = "pw"
                )
            )
            val sidManualProfile = BrowserProfile(
                name = "SidManual",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL,
                    host = "us.arxlabs.io",
                    port = 3010,
                    username = "user-session-abcd1234",
                    password = "pw"
                )
            )
            val webhookManualProfile = BrowserProfile(
                name = "HookManual",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL,
                    host = "203.0.113.9",
                    port = 1080,
                    refreshUrl = "https://vendor.example.com/rotate"
                )
            )
            val staticPoolProfile = BrowserProfile(
                name = "StaticPool",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.POOL_NODE, poolNodeId = staticPoolNode.id)
            )
            val sidPoolProfile = BrowserProfile(
                name = "SidPool",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.POOL_NODE, poolNodeId = sidPoolNode.id)
            )
            val webhookPoolProfile = BrowserProfile(
                name = "HookPool",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.POOL_NODE, poolNodeId = webhookPoolNode.id)
            )
            val missingPoolProfile = BrowserProfile(
                name = "MissingPool",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.POOL_NODE, poolNodeId = "non-existent")
            )
            val templateProfile = BrowserProfile(
                name = "DynTpl",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.DYNAMIC_TEMPLATE, dynamicTemplateId = "tpl_arxlabs")
            )
            val apiPoolProfile = BrowserProfile(
                name = "DynApi",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.DYNAMIC_API_POOL, dynamicApiPoolId = "pool-1")
            )

            assertFalse(ProxyManager.canRotateProfileIp(directProfile, repo))
            assertFalse(ProxyManager.canRotateProfileIp(staticManualProfile, repo))
            assertFalse(ProxyManager.canRotateProfileIp(staticPoolProfile, repo))
            assertFalse(ProxyManager.canRotateProfileIp(missingPoolProfile, repo))

            assertTrue(ProxyManager.canRotateProfileIp(sidManualProfile, repo))
            assertTrue(ProxyManager.canRotateProfileIp(webhookManualProfile, repo))
            assertTrue(ProxyManager.canRotateProfileIp(sidPoolProfile, repo))
            assertTrue(ProxyManager.canRotateProfileIp(webhookPoolProfile, repo))
            assertTrue(ProxyManager.canRotateProfileIp(templateProfile, repo))
            assertTrue(ProxyManager.canRotateProfileIp(apiPoolProfile, repo))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun rejectsRotationForActiveAndSuspendedContainersIncludingControlServerPostRotate() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_guard_rotate").toFile()
        val repo = createTestRepository(tempRoot)
        val openProfiles = HashSet<String>()
        val checkerCalls = AtomicInteger(0)

        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { _, _ ->
                checkerCalls.incrementAndGet()
                okExitIp("85.104.194.222", "TR", "Istanbul", "Europe/Istanbul")
            },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L
        )
        pm.isProfileOpenInWorkspace = { pid -> pid in openProfiles }

        val profile = BrowserProfile(
            id = "p-dyn",
            name = "Dynamic-TR",
            proxyBinding = ProfileProxyBinding(
                mode = ProxyBindingMode.MANUAL,
                host = "us.arxlabs.io",
                port = 3010,
                username = "acct-region-TR-sid-1f5wc15D-t-30",
                password = "pw",
                lastExitIp = okExitIp("85.104.194.111", "TR", "Istanbul", "Europe/Istanbul")
            )
        )
        repo.saveProfile(profile)

        val port = pm.ensureControlServerStarted()
        val client = OkHttpClient()
        try {
            // 1. Mark profile open/active in workspace -> both direct call & POST /rotate MUST reject
            openProfiles.add(profile.id)

            val directRes = pm.rotateClosedProfileIp(profile.id)
            assertFalse("Active container MUST be rejected from rotating IP", directRes.ok)
            assertTrue(directRes.lastError.orEmpty().contains("关闭容器"))
            assertEquals("Checker must NOT be called when rejected", 0, checkerCalls.get())
            assertEquals("acct-region-TR-sid-1f5wc15D-t-30", repo.getProfile(profile.id)!!.proxyBinding.username)

            val req = Request.Builder()
                .url("http://127.0.0.1:$port/rotate?profileId=${profile.id}")
                .header("X-PB-Token", pm.controlToken)
                .post("".toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                assertEquals(200, resp.code)
                val body = json.decodeFromString<ControlStatusResponse>(resp.body?.string().orEmpty())
                assertFalse("POST /rotate MUST reject open/suspended container", body.ok)
                assertTrue(body.lastError.orEmpty().contains("关闭容器"))
            }

            // 2. Even if workspace callback returns false, an active tunnel session MUST also reject rotation
            openProfiles.clear()
            pm.prepareProfileTunnel(profile, 0)
            val duringTunnelRes = pm.rotateActiveProfileIp(profile.id)
            assertFalse("Container with active SOCKS5 tunnel MUST reject rotation", duringTunnelRes.ok)

            // 3. Stop tunnel & container CLOSED -> rotation now succeeds and persists verified IP
            pm.stopTunnel(profile.id)
            val closedRes = pm.rotateClosedProfileIp(profile.id)
            assertTrue("Closed dynamic container rotation must succeed: ${closedRes.lastError}", closedRes.ok)
            assertEquals("85.104.194.222", closedRes.exitIp)
            val updated = repo.getProfile(profile.id)!!
            assertNotEquals("acct-region-TR-sid-1f5wc15D-t-30", updated.proxyBinding.username)
            assertEquals("85.104.194.222", updated.proxyBinding.lastExitIp?.ip)
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun verifyBeforePersistKeepsOriginalCredentialsWhenConnectivityCheckFails() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_verify_persist").toFile()
        val repo = createTestRepository(tempRoot)
        val shouldFailCheck = AtomicBoolean(true)

        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { _, _ ->
                if (shouldFailCheck.get()) failExitIp("SOCKS5 upstream refused")
                else okExitIp("91.198.174.192", "DE", "Berlin", "Europe/Berlin")
            },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L
        )
        try {
            val originalExit = okExitIp("85.104.194.10", "TR", "Istanbul", "Europe/Istanbul")
            val profile = BrowserProfile(
                id = "p-verify",
                name = "VerifyBeforePersist",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL,
                    host = "us.arxlabs.io",
                    port = 3010,
                    username = "acct-region-TR-sid-ORIG1234-t-30",
                    password = "pw",
                    lastExitIp = originalExit
                )
            )
            repo.saveProfile(profile)

            // 1. Failed connectivity check MUST leave original credentials and original lastExitIp untouched!
            val failRes = pm.rotateClosedProfileIp(profile.id)
            assertFalse(failRes.ok)
            assertTrue(failRes.lastError.orEmpty().contains("SOCKS5 upstream refused"))
            val afterFail = repo.getProfile(profile.id)!!
            assertEquals("acct-region-TR-sid-ORIG1234-t-30", afterFail.proxyBinding.username)
            assertEquals("85.104.194.10", afterFail.proxyBinding.lastExitIp?.ip)

            // 2. Subsequent successful check persists both new credentials and new exit IP
            shouldFailCheck.set(false)
            val okRes = pm.rotateClosedProfileIp(profile.id)
            assertTrue(okRes.ok)
            val afterOk = repo.getProfile(profile.id)!!
            assertNotEquals("acct-region-TR-sid-ORIG1234-t-30", afterOk.proxyBinding.username)
            assertEquals("91.198.174.192", afterOk.proxyBinding.lastExitIp?.ip)
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun webhookRotationInspectsResultRetriesOnceOnUnchangedIpAndFailsCleanlyOnError() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_webhook").toFile()
        val repo = createTestRepository(tempRoot)
        var webhookResult: Result<String> = Result.failure(IllegalStateException("HTTP 503 Gateway Timeout"))
        val checkResponses = ArrayDeque<ExitIpInfo>()

        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { _, _ ->
                checkResponses.removeFirstOrNull() ?: okExitIp("10.0.0.1")
            },
            refreshWebhookTrigger = { webhookResult },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L
        )
        try {
            val profile = BrowserProfile(
                id = "p-hook",
                name = "4G-Hook",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL,
                    host = "203.0.113.5",
                    port = 8080,
                    refreshUrl = "https://4g.vendor/rotate?id=7",
                    lastExitIp = okExitIp("198.51.100.1", "US")
                )
            )
            repo.saveProfile(profile)

            // 1. Webhook failure aborts immediately without mutating DB
            val failHook = pm.rotateClosedProfileIp(profile.id)
            assertFalse(failHook.ok)
            assertTrue(failHook.lastError.orEmpty().contains("503"))
            assertEquals("198.51.100.1", repo.getProfile(profile.id)!!.proxyBinding.lastExitIp?.ip)

            // 2. Webhook succeeds, 1st check still returns old IP, 2nd retry check returns NEW IP -> succeeds!
            webhookResult = Result.success("OK")
            checkResponses.addLast(okExitIp("198.51.100.1", "US"))
            checkResponses.addLast(okExitIp("198.51.100.2", "US"))
            val retryOk = pm.rotateClosedProfileIp(profile.id)
            assertTrue("Should succeed after retry check sees new IP: ${retryOk.lastError}", retryOk.ok)
            assertEquals("198.51.100.2", retryOk.exitIp)
            assertEquals("198.51.100.2", repo.getProfile(profile.id)!!.proxyBinding.lastExitIp?.ip)

            // 3. Webhook succeeds, BOTH 1st check and retry return unchanged IP -> reports failure honestly!
            checkResponses.addLast(okExitIp("198.51.100.2", "US"))
            checkResponses.addLast(okExitIp("198.51.100.2", "US"))
            val unchangedRes = pm.rotateClosedProfileIp(profile.id)
            assertFalse("Unchanged IP after retry must NOT fake-succeed", unchangedRes.ok)
            assertTrue(unchangedRes.lastError.orEmpty().contains("198.51.100.2"))
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun sharedPoolNodeAndDynamicApiPoolRotationsAreStrictlyIsolatedPerProfile() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_shared_isolation").toFile()
        val repo = createTestRepository(tempRoot)

        val sharedNode = ProxyNode(
            id = "shared-node-1",
            name = "Shared-ArxLabs",
            host = "us.arxlabs.io",
            port = 3010,
            username = "acct-region-US-sid-BASE1111-t-30",
            password = "pw",
            isDynamic = true
        )
        val otherNode = ProxyNode(
            id = "other-node-2",
            name = "Other-Static",
            host = "198.51.100.77",
            port = 1080,
            username = "staticUser",
            password = "staticPass",
            isDynamic = false
        )
        repo.saveProxyNodes(listOf(sharedNode, otherNode))

        val sharedApiPool = DynamicApiPool(
            id = "shared-api-pool",
            name = "SharedApiPool",
            apiUrl = "https://api.example.com/get",
            protocol = ProxyProtocol.SOCKS5,
            ttlSeconds = 600,
            lastFetchedEndpoint = ResolvedProxyEndpoint(
                protocol = ProxyProtocol.SOCKS5,
                host = "198.51.100.250",
                port = 9999,
                sourceLabel = "legacy-shared"
            )
        )
        repo.saveDynamicApiPool(sharedApiPool)

        val fetchSeq = AtomicInteger(0)
        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { ep, _ ->
                // Return deterministic IP derived from username or host
                val suffix = (ep.username.hashCode().and(0x7F) + 10)
                if (ep.host.startsWith("203.0.113.")) okExitIp(ep.host, "US")
                else okExitIp("198.51.100.$suffix", "US")
            },
            apiPoolFetcher = {
                val n = fetchSeq.incrementAndGet()
                Result.success(
                    ResolvedProxyEndpoint(
                        protocol = ProxyProtocol.SOCKS5,
                        host = "203.0.113.$n",
                        port = 10000 + n,
                        sourceLabel = "动态API:SharedApiPool",
                        expiresAt = System.currentTimeMillis() + 600_000L
                    )
                )
            },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L
        )

        try {
            // --- Part 1: Shared POOL_NODE isolation ---
            val poolProfA = BrowserProfile(
                id = "pool-A",
                name = "Pool-A",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.POOL_NODE, poolNodeId = sharedNode.id)
            )
            val poolProfB = BrowserProfile(
                id = "pool-B",
                name = "Pool-B",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.POOL_NODE, poolNodeId = sharedNode.id)
            )
            repo.saveProfile(poolProfA)
            repo.saveProfile(poolProfB)

            val epBBefore = pm.resolveEndpoint(repo.getProfile("pool-B")!!, forceRotateDynamic = false).getOrThrow()
            assertEquals("acct-region-US-sid-BASE1111-t-30", epBBefore.username)

            val rotA = pm.rotateClosedProfileIp("pool-A")
            assertTrue(rotA.ok)

            // Shared ProxyNode in DB MUST NOT be mutated!
            val nodeAfter = repo.getProxyNode(sharedNode.id)!!
            assertEquals("acct-region-US-sid-BASE1111-t-30", nodeAfter.username)

            // Profile A now resolves to its own per-profile override
            val updatedA = repo.getProfile("pool-A")!!
            assertNotEquals("acct-region-US-sid-BASE1111-t-30", updatedA.proxyBinding.poolSessionOverrideUser)
            assertEquals(sharedNode.id, updatedA.proxyBinding.poolSessionOverrideNodeId)
            val epAAfter = pm.resolveEndpoint(updatedA, forceRotateDynamic = false).getOrThrow()
            assertEquals(updatedA.proxyBinding.poolSessionOverrideUser, epAAfter.username)

            // Profile B MUST still resolve to untouched credentials!
            val epBAfter = pm.resolveEndpoint(repo.getProfile("pool-B")!!, forceRotateDynamic = false).getOrThrow()
            assertEquals("acct-region-US-sid-BASE1111-t-30", epBAfter.username)
            assertNotEquals(epAAfter.username, epBAfter.username)

            // If Profile A is later reassigned to otherNode, stale poolSessionOverride from sharedNode MUST be ignored
            val reassignedA = updatedA.copy(proxyBinding = updatedA.proxyBinding.copy(poolNodeId = otherNode.id))
            val epReassignedA = pm.resolveEndpoint(reassignedA, forceRotateDynamic = false).getOrThrow()
            assertEquals("staticUser", epReassignedA.username)
            assertFalse("Static otherNode must NOT be rotatable even if stale override field existed", ProxyManager.canRotateProfileIp(reassignedA, repo))

            // --- Part 2: Shared DYNAMIC_API_POOL isolation ---
            val apiProfA = BrowserProfile(
                id = "api-A",
                name = "Api-A",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.DYNAMIC_API_POOL, dynamicApiPoolId = sharedApiPool.id)
            )
            val apiProfB = BrowserProfile(
                id = "api-B",
                name = "Api-B",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.DYNAMIC_API_POOL, dynamicApiPoolId = sharedApiPool.id)
            )
            repo.saveProfile(apiProfA)
            repo.saveProfile(apiProfB)

            // Resolving A and B fetches INDEPENDENT endpoints (never reusing pool.lastFetchedEndpoint 198.51.100.250!)
            val apiEpA1 = pm.resolveEndpoint(repo.getProfile("api-A")!!, forceRotateDynamic = false).getOrThrow()
            val apiEpB1 = pm.resolveEndpoint(repo.getProfile("api-B")!!, forceRotateDynamic = false).getOrThrow()
            assertEquals("203.0.113.1", apiEpA1.host)
            assertEquals("203.0.113.2", apiEpB1.host)
            assertEquals("203.0.113.1", repo.getProfile("api-A")!!.proxyBinding.pinnedEndpoint?.host)
            assertEquals("203.0.113.2", repo.getProfile("api-B")!!.proxyBinding.pinnedEndpoint?.host)

            // Rotating A updates ONLY A's pinnedEndpoint -> B remains strictly on 203.0.113.2
            val rotApiA = pm.rotateClosedProfileIp("api-A")
            assertTrue(rotApiA.ok)
            assertEquals("203.0.113.3", repo.getProfile("api-A")!!.proxyBinding.pinnedEndpoint?.host)
            assertEquals("203.0.113.2", repo.getProfile("api-B")!!.proxyBinding.pinnedEndpoint?.host)
            assertEquals("203.0.113.2", pm.resolveEndpoint(repo.getProfile("api-B")!!, forceRotateDynamic = false).getOrThrow().host)
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun dynamicApiPoolVerifyBeforePersistPreservesPreviousPinnedEndpointOnFailure() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_api_verify_persist").toFile()
        val repo = createTestRepository(tempRoot)
        val pool = DynamicApiPool(
            id = "pool-verify",
            name = "VerifyPool",
            apiUrl = "https://api.example.com/get",
            protocol = ProxyProtocol.SOCKS5,
            ttlSeconds = 600
        )
        repo.saveDynamicApiPool(pool)

        val originalEndpoint = ResolvedProxyEndpoint(
            protocol = ProxyProtocol.SOCKS5,
            host = "203.0.113.10",
            port = 10010,
            sourceLabel = "动态API:VerifyPool",
            expiresAt = System.currentTimeMillis() + 600_000L
        )
        val profile = BrowserProfile(
            id = "api-v1",
            name = "Api-Verify",
            proxyBinding = ProfileProxyBinding(
                mode = ProxyBindingMode.DYNAMIC_API_POOL,
                dynamicApiPoolId = pool.id,
                pinnedEndpoint = originalEndpoint,
                pinnedEndpointPoolId = pool.id,
                lastExitIp = okExitIp("203.0.113.10", "US")
            )
        )
        repo.saveProfile(profile)

        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { ep, _ ->
                if (ep.host == "203.0.113.99") failExitIp("Dead API endpoint")
                else okExitIp(ep.host, "US")
            },
            apiPoolFetcher = {
                Result.success(
                    ResolvedProxyEndpoint(
                        protocol = ProxyProtocol.SOCKS5,
                        host = "203.0.113.99",
                        port = 10099,
                        sourceLabel = "动态API:VerifyPool",
                        expiresAt = System.currentTimeMillis() + 600_000L
                    )
                )
            },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L
        )
        try {
            val res = pm.rotateClosedProfileIp(profile.id)
            assertFalse(res.ok)
            assertTrue(res.lastError.orEmpty().contains("Dead API endpoint"))
            val after = repo.getProfile(profile.id)!!
            assertEquals("Previous pinnedEndpoint MUST be preserved on check failure", "203.0.113.10", after.proxyBinding.pinnedEndpoint?.host)
            assertEquals("Previous lastExitIp MUST be preserved on check failure", "203.0.113.10", after.proxyBinding.lastExitIp?.ip)
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun legacyAutoRotateOnLaunchJsonPreservesClosedRotatedEndpointAndDisablesPeriodicRotation() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_legacy_compat").toFile()
        val repo = createTestRepository(tempRoot)

        val tpl = DeviceTemplates.builtInDynamicProxyTemplates.first { it.id == "tpl_arxlabs" }
            .copy(baseUsername = "demoacct", password = "pw")
        repo.saveDynamicTemplate(tpl)

        // Legacy SQLite JSON written by older version: has autoRotateOnLaunch=true, autoRotateIntervalSec=30,
        // and NONE of the newly added ProfileProxyBinding fields (verifies Hard Invariant #6!)
        val legacyJson = """
            {
              "id": "legacy-p1",
              "name": "Legacy-TR",
              "proxyBinding": {
                "mode": "DYNAMIC_TEMPLATE",
                "dynamicTemplateId": "tpl_arxlabs",
                "templateCountry": "tr",
                "templateSessionMode": "PER_LAUNCH",
                "templateSessionId": "locked0001",
                "autoRotateOnLaunch": true,
                "autoRotateIntervalSec": 30
              }
            }
        """.trimIndent()

        val decoded = json.decodeFromString<BrowserProfile>(legacyJson)
        assertTrue("Legacy field preserved for compatibility", decoded.proxyBinding.autoRotateOnLaunch)
        assertFalse("New opt-in field defaults to false", decoded.proxyBinding.rotateOnLaunchEnabled)
        assertEquals("", decoded.proxyBinding.poolSessionOverrideUser)
        assertEquals(null, decoded.proxyBinding.pinnedEndpoint)
        repo.saveProfile(decoded)

        val seenUsernames = mutableListOf<String>()
        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { ep, _ ->
                seenUsernames.add(ep.username)
                okExitIp("85.104.194.88", "TR", "Istanbul", "Europe/Istanbul")
            },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L
        )
        try {
            // Step 1: Rotate while closed -> gets fresh session ID
            val rotRes = pm.rotateClosedProfileIp(decoded.id)
            assertTrue(rotRes.ok)
            val rotatedSessionId = repo.getProfile(decoded.id)!!.proxyBinding.templateSessionId
            assertNotEquals("locked0001", rotatedSessionId)
            val rotatedUsername = seenUsernames.last()

            // Step 2: Prepare tunnel on launch -> MUST NOT re-rotate even though legacy autoRotateOnLaunch == true!
            val freshProfile = repo.getProfile(decoded.id)!!
            val (port, exitIp) = pm.prepareProfileTunnel(freshProfile, 0)
            assertTrue(port > 0)
            assertNotNull(exitIp)
            assertEquals("Launch MUST keep the closed-state rotated session", rotatedSessionId, repo.getProfile(decoded.id)!!.proxyBinding.templateSessionId)
            assertEquals("Launch MUST dial the exact rotated username", rotatedUsername, seenUsernames.last())

            // Step 3: Periodic runtime auto-rotation MUST be disabled (nextAutoRotateAt == 0L)
            val tunnelInfo = pm.snapshot.value.activeTunnels.first { it.profileId == decoded.id }
            assertEquals("Runtime periodic auto-rotation must be disabled", 0L, tunnelInfo.nextAutoRotateAt)
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun staticAndDirectProfilesAreRejectedCleanlyWithoutFakeSuccess() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_static_reject").toFile()
        val repo = createTestRepository(tempRoot)
        val checkerCalls = AtomicInteger(0)
        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { _, _ ->
                checkerCalls.incrementAndGet()
                okExitIp("1.1.1.1")
            }
        )
        try {
            val directP = BrowserProfile(
                id = "p-direct",
                name = "Direct",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.DIRECT)
            )
            val staticP = BrowserProfile(
                id = "p-static",
                name = "Static",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL,
                    host = "198.51.100.1",
                    port = 1080,
                    username = "staticUser",
                    password = "staticPass"
                )
            )
            repo.saveProfile(directP)
            repo.saveProfile(staticP)

            val r1 = pm.rotateClosedProfileIp(directP.id)
            assertFalse(r1.ok)
            assertTrue(r1.lastError.orEmpty().contains("直连"))

            val r2 = pm.rotateClosedProfileIp(staticP.id)
            assertFalse(r2.ok)
            assertTrue(r2.lastError.orEmpty().contains("静态"))

            assertEquals("Static/Direct rejection must never hit ProxyChecker", 0, checkerCalls.get())
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun dynamicTemplateRotatingModeHonorsLockedSessionAcrossRotateLaunchAndResume() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_tpl_rotating").toFile()
        val repo = createTestRepository(tempRoot)
        val tpl = DeviceTemplates.builtInDynamicProxyTemplates.first { it.id == "tpl_arxlabs" }
            .copy(baseUsername = "rotacct", password = "pw")
        repo.saveDynamicTemplate(tpl)

        val profile = BrowserProfile(
            id = "tpl-rot-1",
            name = "Rotating-Template",
            proxyBinding = ProfileProxyBinding(
                mode = ProxyBindingMode.DYNAMIC_TEMPLATE,
                dynamicTemplateId = tpl.id,
                templateCountry = "tr",
                templateSessionMode = SessionRotationMode.ROTATING,
                templateSessionId = "initial999"
            )
        )
        repo.saveProfile(profile)

        val checkedUsernames = mutableListOf<String>()
        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { ep, _ ->
                checkedUsernames.add(ep.username)
                okExitIp("85.104.194.55", "TR", "Istanbul", "Europe/Istanbul")
            },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L
        )
        try {
            val rot = pm.rotateClosedProfileIp(profile.id)
            assertTrue("Closed rotation for ROTATING template must succeed: ${rot.lastError}", rot.ok)
            val persisted = repo.getProfile(profile.id)!!
            val savedSid = persisted.proxyBinding.templateSessionId
            assertNotEquals("initial999", savedSid)
            assertTrue(
                "Verified username must embed the exact persisted templateSessionId ($savedSid), got ${checkedUsernames.last()}",
                checkedUsernames.last().contains("-sid-$savedSid-")
            )

            // Launch & resume resolution MUST preserve the exact locked session (no mid-session IP jump!)
            val epLaunch = pm.resolveEndpoint(persisted, forceRotateDynamic = false).getOrThrow()
            val epResume = pm.resolveEndpoint(persisted, forceRotateDynamic = false).getOrThrow()
            assertEquals(checkedUsernames.last(), epLaunch.username)
            assertEquals(checkedUsernames.last(), epResume.username)
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun rotateClosedProfileIpAbortsWithoutPersistingWhenContainerOpensDeletedOrChangesModeMidFlight() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_toctou_rotate").toFile()
        val repo = createTestRepository(tempRoot)
        val openSet = HashSet<String>()
        var checkStarted = CompletableDeferred<Unit>()
        var allowCheckFinish = CompletableDeferred<Unit>()

        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { _, _ ->
                checkStarted.complete(Unit)
                allowCheckFinish.await()
                okExitIp("91.198.174.100", "DE", "Frankfurt")
            },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L
        )
        pm.isProfileOpenInWorkspace = { pid -> pid in openSet }

        try {
            // Case 1: Container opens mid-flight while endpointChecker is running -> MUST abort without persisting!
            val p1 = BrowserProfile(
                id = "race-open",
                name = "RaceOpen",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL,
                    host = "us.arxlabs.io",
                    port = 3010,
                    username = "acct-sid-ORIG1111",
                    password = "pw",
                    lastExitIp = okExitIp("85.104.194.1", "TR")
                )
            )
            repo.saveProfile(p1)
            val rotJob1 = async { pm.rotateClosedProfileIp(p1.id) }
            checkStarted.await()
            openSet.add(p1.id) // Container became ACTIVE/SUSPENDED mid-flight!
            allowCheckFinish.complete(Unit)
            val res1 = rotJob1.await()
            assertFalse("Mid-flight container open MUST abort persisting rotated credentials", res1.ok)
            assertEquals("acct-sid-ORIG1111", repo.getProfile(p1.id)!!.proxyBinding.username)
            assertEquals("85.104.194.1", repo.getProfile(p1.id)!!.proxyBinding.lastExitIp?.ip)

            // Case 2: Profile deleted mid-flight -> MUST NOT resurrect deleted profile!
            openSet.clear()
            checkStarted = CompletableDeferred()
            allowCheckFinish = CompletableDeferred()
            val p2 = p1.copy(id = "race-delete", name = "RaceDelete")
            repo.saveProfile(p2)
            val rotJob2 = async { pm.rotateClosedProfileIp(p2.id) }
            checkStarted.await()
            repo.deleteProfile(p2.id)
            allowCheckFinish.complete(Unit)
            val res2 = rotJob2.await()
            assertFalse("Deleted profile rotation must return ok=false", res2.ok)
            assertEquals("Deleted profile must NEVER be resurrected into SQLite", null, repo.getProfile(p2.id))

            // Case 3: Concurrent unrelated edit (killSwitch toggled) during rotation is preserved!
            checkStarted = CompletableDeferred()
            allowCheckFinish = CompletableDeferred()
            val p3 = p1.copy(id = "race-patch", name = "RacePatch")
            repo.saveProfile(p3)
            val rotJob3 = async { pm.rotateClosedProfileIp(p3.id) }
            checkStarted.await()
            repo.saveProfile(repo.getProfile(p3.id)!!.copy(proxyBinding = p3.proxyBinding.copy(killSwitch = false)))
            allowCheckFinish.complete(Unit)
            val res3 = rotJob3.await()
            assertTrue("Rotation with unrelated concurrent edit must succeed: ${res3.lastError}", res3.ok)
            val savedP3 = repo.getProfile(p3.id)!!
            assertFalse("Concurrent killSwitch edit must be preserved", savedP3.proxyBinding.killSwitch)
            assertNotEquals("acct-sid-ORIG1111", savedP3.proxyBinding.username)
            assertEquals("91.198.174.100", savedP3.proxyBinding.lastExitIp?.ip)

            // Case 4: Proxy mode changed mid-flight -> abort without clobbering new mode!
            checkStarted = CompletableDeferred()
            allowCheckFinish = CompletableDeferred()
            val p4 = p1.copy(id = "race-mode", name = "RaceMode")
            repo.saveProfile(p4)
            val rotJob4 = async { pm.rotateClosedProfileIp(p4.id) }
            checkStarted.await()
            repo.saveProfile(repo.getProfile(p4.id)!!.copy(proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.DIRECT)))
            allowCheckFinish.complete(Unit)
            val res4 = rotJob4.await()
            assertFalse("Mode change mid-flight must abort rotation", res4.ok)
            assertEquals(ProxyBindingMode.DIRECT, repo.getProfile(p4.id)!!.proxyBinding.mode)
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun resolveEndpointDoesNotSaveUnsavedEditorDraftOrClobberExistingProfile() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_draft_resolve").toFile()
        val repo = createTestRepository(tempRoot)
        val pool = DynamicApiPool(
            id = "pool-draft",
            name = "DraftPool",
            apiUrl = "https://api.example.com/get",
            protocol = ProxyProtocol.SOCKS5,
            ttlSeconds = 600
        )
        repo.saveDynamicApiPool(pool)

        val pm = ProxyManager(
            repository = repo,
            apiPoolFetcher = {
                Result.success(
                    ResolvedProxyEndpoint(
                        protocol = ProxyProtocol.SOCKS5,
                        host = "203.0.113.42",
                        port = 10800,
                        sourceLabel = "动态API:DraftPool"
                    )
                )
            }
        )
        try {
            // 1. Testing an UNSAVED new draft in ProfileEditorScreen MUST NOT insert a phantom profile into SQLite
            val unsavedDraft = BrowserProfile(
                id = "unsaved-draft-1",
                name = "UnsavedDraft",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.DYNAMIC_API_POOL,
                    dynamicApiPoolId = pool.id
                )
            )
            val ep1 = pm.resolveEndpoint(unsavedDraft, forceRotateDynamic = false)
            assertTrue(ep1.isSuccess)
            assertEquals("203.0.113.42", ep1.getOrThrow().host)
            assertEquals("Unsaved draft MUST NOT be persisted into repository", null, repo.getProfile(unsavedDraft.id))

            // 2. Testing an edited draft of an EXISTING MANUAL profile switched to DYNAMIC_API_POOL MUST NOT overwrite DB
            val existingManual = BrowserProfile(
                id = "existing-manual-1",
                name = "SavedManual",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL,
                    host = "198.51.100.5",
                    port = 1080
                )
            )
            repo.saveProfile(existingManual)
            val editedDraft = existingManual.copy(
                name = "UnsavedRenamed",
                proxyBinding = existingManual.proxyBinding.copy(
                    mode = ProxyBindingMode.DYNAMIC_API_POOL,
                    dynamicApiPoolId = pool.id
                )
            )
            val ep2 = pm.resolveEndpoint(editedDraft, forceRotateDynamic = false)
            assertTrue(ep2.isSuccess)
            val stillSaved = repo.getProfile(existingManual.id)!!
            assertEquals("SavedManual", stillSaved.name)
            assertEquals(ProxyBindingMode.MANUAL, stillSaved.proxyBinding.mode)
            assertEquals(null, stillSaved.proxyBinding.pinnedEndpoint)
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun webhookRetriesOnceOnTransientFirstCheckFailureAndPoolNodePasswordUpdatesPropagate() = runBlocking {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_webhook_retry_pool").toFile()
        val repo = createTestRepository(tempRoot)

        val checkResponses = ArrayDeque<ExitIpInfo>().apply {
            addLast(failExitIp("4G modem reconnecting"))
            addLast(okExitIp("198.51.100.77", "US", "Miami"))
            addLast(okExitIp("198.51.100.88", "US", "Dallas"))
        }
        val pm = ProxyManager(
            repository = repo,
            endpointChecker = { _, _ -> checkResponses.removeFirstOrNull() ?: okExitIp("198.51.100.99") },
            refreshWebhookTrigger = { Result.success("OK") },
            webhookPostDelayMs = 0L,
            webhookRetryDelayMs = 0L
        )
        try {
            // 1. Webhook transient 1st check failure -> retries once and succeeds!
            val hookProfile = BrowserProfile(
                id = "hook-transient",
                name = "4G-Transient",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL,
                    host = "203.0.113.9",
                    port = 8080,
                    refreshUrl = "https://4g.vendor/rotate",
                    lastExitIp = okExitIp("198.51.100.1", "US")
                )
            )
            repo.saveProfile(hookProfile)
            val hookRes = pm.rotateClosedProfileIp(hookProfile.id)
            assertTrue("Webhook should recover after 1st transient reconnect failure: ${hookRes.lastError}", hookRes.ok)
            assertEquals("198.51.100.77", hookRes.exitIp)

            // 2. POOL_NODE with -sid- ONLY in username: rotating leaves poolSessionOverridePass empty so password updates propagate!
            val poolNode = ProxyNode(
                id = "node-user-sid",
                name = "UserSidNode",
                host = "us.arxlabs.io",
                port = 3010,
                username = "acct-sid-BASE1234-t-30",
                password = "oldPassword",
                isDynamic = true
            )
            val staticNode = ProxyNode(
                id = "node-pure-static",
                name = "PureStatic",
                host = "198.51.100.12",
                port = 1080,
                username = "plainUser",
                password = "plainPassword",
                isDynamic = false
            )
            repo.saveProxyNodes(listOf(poolNode, staticNode))

            val poolProf = BrowserProfile(
                id = "prof-pool-pass",
                name = "PoolPass",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.POOL_NODE, poolNodeId = poolNode.id)
            )
            repo.saveProfile(poolProf)

            val rotRes = pm.rotateClosedProfileIp(poolProf.id)
            assertTrue(rotRes.ok)
            val afterRot = repo.getProfile(poolProf.id)!!
            assertTrue(afterRot.proxyBinding.poolSessionOverrideUser.isNotBlank())
            assertEquals("Unchanged password should not be frozen in override", "", afterRot.proxyBinding.poolSessionOverridePass)

            // Update password on shared ProxyNode -> profile inherits new password while keeping its isolated session username!
            repo.saveProxyNode(poolNode.copy(password = "rotatedMasterPass"))
            val resolved = pm.resolveEndpoint(afterRot, forceRotateDynamic = false).getOrThrow()
            assertEquals(afterRot.proxyBinding.poolSessionOverrideUser, resolved.username)
            assertEquals("rotatedMasterPass", resolved.password)

            // 3. Static POOL_NODE with leftover override and BLANK poolSessionOverrideNodeId MUST NOT be hijacked!
            val staticWithLeftover = BrowserProfile(
                id = "prof-static-leftover",
                name = "StaticLeftover",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.POOL_NODE,
                    poolNodeId = staticNode.id,
                    poolSessionOverrideUser = "stale-sid-ABCD1234",
                    poolSessionOverrideNodeId = "" // blank!
                )
            )
            assertFalse("Static node must NOT become rotatable via blank-nodeId override", ProxyManager.canRotateProfileIp(staticWithLeftover, repo))
            val staticEp = pm.resolveEndpoint(staticWithLeftover, forceRotateDynamic = false).getOrThrow()
            assertEquals("plainUser", staticEp.username)
        } finally {
            pm.stopAllTunnels()
            tempRoot.deleteRecursively()
        }
    }
}
