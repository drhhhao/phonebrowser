package com.phonebrowser.app

import android.content.Context
import com.phonebrowser.app.browser.BrowserLaunchSpec
import com.phonebrowser.app.browser.GeckoConfigBuilder
import com.phonebrowser.app.browser.RunningChildProcess
import com.phonebrowser.app.browser.SlotPlatformAdapter
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.DynamicApiPool
import com.phonebrowser.app.data.model.DynamicProxyTemplate
import com.phonebrowser.app.data.model.ExitIpInfo
import com.phonebrowser.app.data.model.ProxyNode
import com.phonebrowser.app.data.storage.ProfilePersistenceBackend
import com.phonebrowser.app.data.storage.ProfileRepository
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

internal class InMemoryProfilePersistenceBackend : ProfilePersistenceBackend {
    private val profiles = LinkedHashMap<String, BrowserProfile>()
    private val proxyNodes = LinkedHashMap<String, ProxyNode>()
    private val dynamicTemplates = LinkedHashMap<String, DynamicProxyTemplate>()
    private val dynamicApiPools = LinkedHashMap<String, DynamicApiPool>()
    private val boolSettings = HashMap<String, Boolean>()
    private val stringSettings = HashMap<String, String>()

    @Synchronized
    override fun loadAllProfiles(): List<BrowserProfile> =
        profiles.values.sortedByDescending { it.updatedAt }

    @Synchronized
    override fun upsertProfile(profile: BrowserProfile) {
        profiles[profile.id] = profile
    }

    @Synchronized
    override fun deleteProfile(id: String) {
        profiles.remove(id)
    }

    @Synchronized
    override fun loadAllProxyNodes(): List<ProxyNode> =
        proxyNodes.values.sortedByDescending { it.createdAt }

    @Synchronized
    override fun upsertProxyNode(node: ProxyNode) {
        proxyNodes[node.id] = node
    }

    @Synchronized
    override fun deleteProxyNode(id: String) {
        proxyNodes.remove(id)
    }

    @Synchronized
    override fun loadAllDynamicTemplates(): List<DynamicProxyTemplate> =
        dynamicTemplates.values.toList()

    @Synchronized
    override fun upsertDynamicTemplate(template: DynamicProxyTemplate) {
        dynamicTemplates[template.id] = template
    }

    @Synchronized
    override fun deleteDynamicTemplate(id: String) {
        dynamicTemplates.remove(id)
    }

    @Synchronized
    override fun loadAllDynamicApiPools(): List<DynamicApiPool> =
        dynamicApiPools.values.toList()

    @Synchronized
    override fun upsertDynamicApiPool(pool: DynamicApiPool) {
        dynamicApiPools[pool.id] = pool
    }

    @Synchronized
    override fun deleteDynamicApiPool(id: String) {
        dynamicApiPools.remove(id)
    }

    @Synchronized
    override fun getBooleanSetting(key: String, defaultValue: Boolean): Boolean =
        boolSettings[key] ?: defaultValue

    @Synchronized
    override fun getStringSetting(key: String, defaultValue: String?): String? =
        stringSettings[key] ?: defaultValue

    @Synchronized
    override fun putPreProxySettings(enabled: Boolean, rawUrl: String) {
        boolSettings["pre_proxy_enabled"] = enabled
        stringSettings["pre_proxy_url"] = rawUrl
    }

    @Synchronized
    override fun putGlobalBookmarksJson(rawJson: String) {
        stringSettings["global_bookmarks_json"] = rawJson
    }
}

internal data class CloseBroadcastRecord(
    val targetProfileId: String?,
    val keepTabsForSuspend: Boolean
)

internal class FakeSlotPlatformAdapter(
    override val filesDir: File,
    override val cacheDir: File,
    override val packageName: String = "com.phonebrowser.app",
    private val physicalWidthPx: Int = GeckoConfigBuilder.DEFAULT_PHYSICAL_WIDTH_PX
) : SlotPlatformAdapter {

    private val nextPid = AtomicInteger(2000)
    val runningProcesses = CopyOnWriteArrayList<RunningChildProcess>()
    val closeBroadcasts = CopyOnWriteArrayList<CloseBroadcastRecord>()
    val killedPids = CopyOnWriteArrayList<Int>()
    val launchedSpecs = CopyOnWriteArrayList<BrowserLaunchSpec>()
    val bringToFrontUrls = CopyOnWriteArrayList<String?>()
    val listChildProcessCalls = AtomicInteger(0)
    val proxyServiceStartCalls = AtomicInteger(0)
    val proxyServiceStopCalls = AtomicInteger(0)

    @Volatile
    var isProxyServiceRunning: Boolean = false

    @Volatile
    var onProxyServiceStarted: (() -> Unit)? = null

    @Volatile
    var onProxyServiceStopped: (() -> Unit)? = null

    /**
     * When true, `sendCloseSlotBroadcast` simulates graceful exit of all Gecko child processes.
     * When false, processes linger so force-kill cleanup can be tested explicitly.
     */
    @Volatile
    var autoExitChildrenOnCloseBroadcast: Boolean = true

    /**
     * Optional hook executed when `sendCloseSlotBroadcast` fires (e.g., to simulate `/slot_closed` callback
     * or partial child-process exit where `:gpu` / `:tab0` linger).
     */
    @Volatile
    var onCloseBroadcast: ((targetProfileId: String?, keepTabsForSuspend: Boolean) -> Unit)? = null

    /**
     * Optional hook executed inside `startBrowser0Activity` (e.g., to simulate Android BAL SecurityException).
     */
    @Volatile
    var onStartBrowser0: ((BrowserLaunchSpec) -> Unit)? = null

    /**
     * Optional hook executed right before `startBrowser0Activity` spawns simulated child processes.
     */
    @Volatile
    var spawnChildrenOnLaunch: Boolean = true

    override fun listChildProcesses(): List<RunningChildProcess> {
        listChildProcessCalls.incrementAndGet()
        return runningProcesses.toList()
    }

    override fun killProcess(pid: Int) {
        killedPids.add(pid)
        runningProcesses.removeIf { it.pid == pid }
    }

    override fun sendCloseSlotBroadcast(targetProfileId: String?, keepTabsForSuspend: Boolean) {
        closeBroadcasts.add(CloseBroadcastRecord(targetProfileId, keepTabsForSuspend))
        onCloseBroadcast?.invoke(targetProfileId, keepTabsForSuspend)
        if (autoExitChildrenOnCloseBroadcast) {
            runningProcesses.clear()
        }
    }

    override fun ensureProxyServiceStarted() {
        proxyServiceStartCalls.incrementAndGet()
        isProxyServiceRunning = true
        onProxyServiceStarted?.invoke()
    }

    override fun stopProxyService() {
        proxyServiceStopCalls.incrementAndGet()
        isProxyServiceRunning = false
        onProxyServiceStopped?.invoke()
    }

    override fun resolveHostPhysicalWidthPx(): Int = physicalWidthPx

    override fun bringBrowser0ToFront(callerContext: Context?, overrideUrl: String?) {
        bringToFrontUrls.add(overrideUrl)
    }

    override fun startBrowser0Activity(callerContext: Context?, launchSpec: BrowserLaunchSpec) {
        onStartBrowser0?.invoke(launchSpec)
        launchedSpecs.add(launchSpec)
        if (spawnChildrenOnLaunch) {
            runningProcesses.clear()
            runningProcesses.add(RunningChildProcess(nextPid.incrementAndGet(), "$packageName:browser0"))
            runningProcesses.add(RunningChildProcess(nextPid.incrementAndGet(), "$packageName:tab0"))
            runningProcesses.add(RunningChildProcess(nextPid.incrementAndGet(), "$packageName:gpu"))
        }
    }

    fun simulateAllProcessesKilledByLmk() {
        runningProcesses.clear()
    }
}

internal fun createTestRepository(tempRoot: File): ProfileRepository {
    val filesDir = File(tempRoot, "files").apply { mkdirs() }
    val cacheDir = File(tempRoot, "cache").apply { mkdirs() }
    return ProfileRepository(
        backend = InMemoryProfilePersistenceBackend(),
        filesDir = filesDir,
        cacheDir = cacheDir,
        seedDefaults = false
    )
}

internal fun okExitIp(
    ip: String,
    cc: String = "US",
    city: String = "New York",
    tz: String = "America/New_York",
    latencyMs: Long = 120L
): ExitIpInfo = ExitIpInfo(
    ip = ip,
    countryCode = cc,
    countryName = cc,
    city = city,
    timezone = tz,
    latitude = 40.7128,
    longitude = -74.0060,
    isp = "TestISP",
    latencyMs = latencyMs,
    checkedAt = System.currentTimeMillis(),
    error = null
)

internal fun failExitIp(error: String = "Proxy timeout"): ExitIpInfo = ExitIpInfo(
    checkedAt = System.currentTimeMillis(),
    error = error
)
