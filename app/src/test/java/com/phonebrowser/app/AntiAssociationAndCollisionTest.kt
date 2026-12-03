package com.phonebrowser.app

import com.phonebrowser.app.browser.GeckoConfigBuilder
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.FingerprintConfig
import com.phonebrowser.app.data.model.ProfileProxyBinding
import com.phonebrowser.app.data.model.ProxyBindingMode
import com.phonebrowser.app.data.model.ProxyNode
import com.phonebrowser.app.data.model.ResolvedProxyEndpoint
import com.phonebrowser.app.data.storage.ProfileRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AntiAssociationAndCollisionTest {

    @Test
    fun cloneAndBatchCreateRotateEmbeddedSessionsIndependentlyWithoutMutatingSharedPoolNode() {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_clone_batch_proxy").toFile()
        try {
            val repo = createTestRepository(tempRoot)

            // 1. MANUAL proxy with embedded -sid- token
            val sourceManual = BrowserProfile(
                id = "src-manual",
                name = "TR-Main",
                groupName = "社媒矩阵",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL,
                    host = "us.arxlabs.io",
                    port = 3010,
                    username = "acct-region-TR-sid-ORIG8888-t-30",
                    password = "pw",
                    lastExitIp = okExitIp("85.104.194.10", "TR"),
                    pinnedEndpoint = ResolvedProxyEndpoint(host = "1.2.3.4", port = 1080)
                )
            )
            repo.saveProfile(sourceManual)

            val clonedManual = repo.cloneProfile(sourceManual)
            assertNotEquals(sourceManual.id, clonedManual.id)
            assertNotEquals(sourceManual.proxyBinding.username, clonedManual.proxyBinding.username)
            assertTrue(clonedManual.proxyBinding.username.startsWith("acct-region-TR-sid-"))
            assertTrue(clonedManual.proxyBinding.username.endsWith("-t-30"))
            assertNull("Clone must clear lastExitIp", clonedManual.proxyBinding.lastExitIp)
            assertNull("Clone must clear pinnedEndpoint", clonedManual.proxyBinding.pinnedEndpoint)
            assertFalse("Clone must not auto-rotate on launch", clonedManual.proxyBinding.rotateOnLaunchEnabled)

            // Batch create 15 MANUAL profiles -> ALL 15 MUST have distinct -sid- usernames (and != template!)
            val manualBatch = repo.batchCreateProfiles(
                prefix = "TK",
                count = 15,
                groupName = "社媒矩阵",
                platform = "TikTok",
                proxyBindingTemplate = sourceManual.proxyBinding,
                startUrl = "https://example.com"
            )
            assertEquals(15, manualBatch.size)
            val manualUsers = manualBatch.map { it.proxyBinding.username }.toSet()
            assertEquals("All 15 batch MANUAL profiles must have unique rotated -sid- usernames", 15, manualUsers.size)
            assertFalse("Batch profiles must not reuse template's original -sid-", sourceManual.proxyBinding.username in manualUsers)

            // 2. Shared POOL_NODE with embedded -session- token -> per-profile overrides, NEVER mutates shared node!
            val sharedNode = ProxyNode(
                id = "pool-shared-sid",
                name = "Decodo-Shared",
                host = "gate.decodo.com",
                port = 7000,
                username = "user-demo-country-us-session-BASE0001",
                password = "pw",
                isDynamic = true
            )
            repo.saveProxyNode(sharedNode)

            val sourcePoolProfile = BrowserProfile(
                id = "src-pool",
                name = "US-Pool-01",
                groupName = "电商店铺",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.POOL_NODE,
                    poolNodeId = sharedNode.id,
                    poolSessionOverrideUser = "user-demo-country-us-session-SRC11111",
                    poolSessionOverridePass = "pw",
                    poolSessionOverrideNodeId = sharedNode.id,
                    lastExitIp = okExitIp("198.51.100.5", "US")
                )
            )
            repo.saveProfile(sourcePoolProfile)

            val clonedPool = repo.cloneProfile(sourcePoolProfile)
            assertEquals(sharedNode.id, clonedPool.proxyBinding.poolSessionOverrideNodeId)
            assertTrue(clonedPool.proxyBinding.poolSessionOverrideUser.startsWith("user-demo-country-us-session-"))
            assertNotEquals(sharedNode.username, clonedPool.proxyBinding.poolSessionOverrideUser)
            assertNotEquals(sourcePoolProfile.proxyBinding.poolSessionOverrideUser, clonedPool.proxyBinding.poolSessionOverrideUser)
            assertEquals("Shared ProxyNode MUST remain untouched", "user-demo-country-us-session-BASE0001", repo.getProxyNode(sharedNode.id)!!.username)

            val poolBatch = repo.batchCreateProfiles(
                prefix = "AMZ",
                count = 12,
                groupName = "电商店铺",
                platform = "Amazon",
                proxyBindingTemplate = ProfileProxyBinding(mode = ProxyBindingMode.POOL_NODE, poolNodeId = sharedNode.id),
                startUrl = "https://amazon.com"
            )
            val poolOverrides = poolBatch.map { it.proxyBinding.poolSessionOverrideUser }.toSet()
            assertEquals("All 12 batch POOL_NODE profiles must have unique per-profile overrides", 12, poolOverrides.size)
            assertFalse(sharedNode.username in poolOverrides)
            assertEquals("Shared ProxyNode MUST still remain untouched", "user-demo-country-us-session-BASE0001", repo.getProxyNode(sharedNode.id)!!.username)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun antiCollisionBucketAllocatorAchievesZeroCollisionsAcrossAll36Hardware4Tuples() {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_bucket_alloc").toFile()
        try {
            val repo = createTestRepository(tempRoot)

            // On 1080p: 3 DPR buckets * 3 CPU cores (4/6/8) * 2 Audio rates (44100/48000) * 2 MSAA (2/4) = 36 distinct 4-tuples
            val first36 = repo.batchCreateProfiles(
                prefix = "Matrix",
                count = 36,
                groupName = "主力矩阵",
                platform = "TikTok",
                proxyBindingTemplate = ProfileProxyBinding(mode = ProxyBindingMode.DIRECT),
                startUrl = "https://browserleaks.com",
                physicalWidthPx = 1080
            )
            assertEquals(36, first36.size)

            val buckets36 = first36.map { ProfileRepository.computeHardwareBucket(it.fingerprint, 1080) }
            assertEquals(
                "36 batch profiles in the same group must occupy ALL 36 distinct (DPR, CPU, Audio, MSAA) 4-tuples with zero collisions",
                36,
                buckets36.toSet().size
            )
            assertEquals("All 36 seeds must be unique", 36, first36.map { it.fingerprint.seed }.toSet().size)

            // Adding a 2nd wave of 36 profiles in the same group must balance EVERY bucket to exact count == 2!
            val second36 = repo.batchCreateProfiles(
                prefix = "Matrix2",
                count = 36,
                groupName = "主力矩阵",
                platform = "TikTok",
                proxyBindingTemplate = ProfileProxyBinding(mode = ProxyBindingMode.DIRECT),
                startUrl = "https://browserleaks.com",
                physicalWidthPx = 1080
            )
            val all72Counts = (first36 + second36)
                .map { ProfileRepository.computeHardwareBucket(it.fingerprint, 1080) }
                .groupingBy { it }
                .eachCount()
            assertEquals(36, all72Counts.size)
            assertTrue("Every 4-tuple bucket must be perfectly balanced at count == 2 (got $all72Counts)", all72Counts.values.all { it == 2 })

            // Cloning a single profile into a fresh group MUST land in a different 4-tuple bucket from source
            val solo = BrowserProfile(id = "solo-1", name = "Solo", groupName = "单测分组")
            repo.saveProfile(solo)
            val clone = repo.cloneProfile(solo, physicalWidthPx = 1080)
            assertNotEquals(
                ProfileRepository.computeHardwareBucket(solo.fingerprint, 1080),
                ProfileRepository.computeHardwareBucket(clone.fingerprint, 1080)
            )
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun ipCollisionByIdMapHandlesDuplicateProfileNamesAndCidr24AndMultiDirectChecks() {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_ip_collision").toFile()
        try {
            val repo = createTestRepository(tempRoot)

            // Two profiles with the EXACT SAME display name "Shop-01" but one collides and one does NOT!
            val p1 = BrowserProfile(
                id = "id-1",
                name = "Shop-01",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL,
                    lastExitIp = okExitIp("85.104.194.10", "TR")
                )
            )
            val p2 = BrowserProfile(
                id = "id-2",
                name = "Shop-02",
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL,
                    lastExitIp = okExitIp("85.104.194.10", "TR")
                )
            )
            val p3DuplicateNameDifferentIp = BrowserProfile(
                id = "id-3",
                name = "Shop-01", // Duplicate name!
                proxyBinding = ProfileProxyBinding(
                    mode = ProxyBindingMode.MANUAL,
                    lastExitIp = okExitIp("85.104.194.25", "TR") // Same /24, different exact IP
                )
            )
            val p4Direct = BrowserProfile(
                id = "id-4",
                name = "Direct-1",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.DIRECT)
            )
            val p5Direct = BrowserProfile(
                id = "id-5",
                name = "Direct-2",
                proxyBinding = ProfileProxyBinding(mode = ProxyBindingMode.DIRECT)
            )
            listOf(p1, p2, p3DuplicateNameDifferentIp, p4Direct, p5Direct).forEach { repo.saveProfile(it) }

            // ID-keyed collision map MUST contain ONLY id-1 and id-2 (NEVER id-3 despite duplicate name "Shop-01"!)
            val byId = repo.getIpCollisionByIdMap()
            assertEquals(1, byId.size)
            assertEquals(setOf("id-1", "id-2"), byId["85.104.194.10"]?.toSet())

            // IPv4 /24 helper checks
            assertTrue(ProfileRepository.isSameIpv4Cidr24("85.104.194.10", "85.104.194.25"))
            assertTrue(ProfileRepository.isSameIpv4Cidr24("85.104.194.10", "85.104.194.10"))
            assertFalse(ProfileRepository.isSameIpv4Cidr24("85.104.194.10", "85.104.195.10"))
            assertFalse(ProfileRepository.isSameIpv4Cidr24("2001:db8::1", "2001:db8::2"))
            assertFalse(ProfileRepository.isSameIpv4Cidr24("999.104.194.10", "999.104.194.25"))
            assertFalse(ProfileRepository.isSameIpv4Cidr24("not-an-ip", "85.104.194.10"))
            assertFalse(ProfileRepository.isSameIpv4Cidr24("", "85.104.194.10"))
            assertNull(ProfileRepository.extractIpv4Cidr24Prefix("1.2.3"))
            assertNull(ProfileRepository.extractIpv4Cidr24Prefix("1.2.3.256"))

            // getSameCidr24ProfileIds excludes exact match by default
            val cidrPeersForP1 = repo.getSameCidr24ProfileIds(
                targetIp = "85.104.194.10",
                excludeProfileId = "id-1",
                excludeExactIpMatch = true
            )
            assertEquals(listOf("id-3"), cidrPeersForP1)

            val allCidrPeersForP1 = repo.getSameCidr24ProfileIds(
                targetIp = "85.104.194.10",
                excludeProfileId = "id-1",
                excludeExactIpMatch = false
            )
            assertEquals(setOf("id-2", "id-3"), allCidrPeersForP1.toSet())

            // Multi-DIRECT detection
            assertEquals(setOf("id-4", "id-5"), repo.getMultiDirectProfileIds().toSet())
            assertEquals(emptyList<String>(), ProfileRepository.getMultiDirectProfileIds(listOf(p1, p4Direct)))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun atomicActiveLocalesFileWriteLeavesZeroTempFilesAndPersistsCleanly() {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_atomic_locales").toFile()
        try {
            GeckoConfigBuilder.writeActiveLocalesFile(tempRoot, listOf("tr-TR", "tr", "en-US"))
            assertEquals(listOf("tr-TR", "tr", "en-US"), GeckoConfigBuilder.readActiveLocalesFile(tempRoot))

            GeckoConfigBuilder.writeActiveLocalesFile(tempRoot, listOf("de_DE", "de", "en-US"))
            assertEquals(listOf("de-DE", "de", "en-US"), GeckoConfigBuilder.readActiveLocalesFile(tempRoot))

            val cfgDir = File(tempRoot, "gecko_configs")
            val leftoverTmp = cfgDir.listFiles()?.filter { it.name.endsWith(".tmp") }.orEmpty()
            assertTrue("Atomic write must leave zero .tmp files", leftoverTmp.isEmpty())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun antiCollisionAllocatorHandlesCustomScreenDprAndRejectsLeadingZeroIpv4() {
        val tempRoot = kotlin.io.path.createTempDirectory("pb_custom_dpr_alloc").toFile()
        try {
            val repo = createTestRepository(tempRoot)

            // 1. Custom screen (followDeviceScreen = false) cloning & allocation must cleanly hit distinct buckets
            val customSource = BrowserProfile(
                id = "custom-src",
                name = "CustomScreen-01",
                groupName = "自定义组",
                fingerprint = FingerprintConfig(
                    followDeviceScreen = false,
                    devicePixelRatio = 2.625,
                    hardwareConcurrency = 6
                )
            )
            repo.saveProfile(customSource)
            val clones = (1..8).map { repo.cloneProfile(customSource, physicalWidthPx = 1080) }
            val allCustomBuckets = (listOf(customSource) + clones).map {
                ProfileRepository.computeHardwareBucket(it.fingerprint, 1080)
            }
            assertEquals(
                "All 9 custom-screen profiles in group must occupy 9 distinct 4-tuple buckets",
                9,
                allCustomBuckets.toSet().size
            )

            // 2. Instance convenience method repository.allocateAntiCollisionFingerprint spreads single-created profiles
            val singleFp = repo.allocateAntiCollisionFingerprint(targetGroupName = "单建组", physicalWidthPx = 1080)
            val pA = BrowserProfile(id = "single-1", name = "S1", groupName = "单建组", fingerprint = singleFp)
            repo.saveProfile(pA)
            val singleFp2 = repo.allocateAntiCollisionFingerprint(targetGroupName = "单建组", physicalWidthPx = 1080)
            assertNotEquals(
                ProfileRepository.computeHardwareBucket(pA.fingerprint, 1080),
                ProfileRepository.computeHardwareBucket(singleFp2, 1080)
            )

            // 3. IPv4 /24 parser rejects leading zeros while accepting valid zero octets
            assertNull(ProfileRepository.extractIpv4Cidr24Prefix("085.104.194.10"))
            assertNull(ProfileRepository.extractIpv4Cidr24Prefix("85.004.194.10"))
            assertEquals("0.0.0", ProfileRepository.extractIpv4Cidr24Prefix("0.0.0.0"))
            assertEquals("85.0.194", ProfileRepository.extractIpv4Cidr24Prefix("85.0.194.10"))
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
