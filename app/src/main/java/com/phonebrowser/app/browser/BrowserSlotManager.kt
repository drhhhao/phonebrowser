package com.phonebrowser.app.browser

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.view.WindowManager
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.ContainerLaunchMode
import com.phonebrowser.app.data.model.ContainerListResponse
import com.phonebrowser.app.data.model.ContainerSummaryItem
import com.phonebrowser.app.data.model.ControlActionResponse
import com.phonebrowser.app.data.model.ExitIpInfo
import com.phonebrowser.app.data.model.IpCollisionConflict
import com.phonebrowser.app.data.model.IpCollisionLevel
import com.phonebrowser.app.data.model.ProxyBindingMode
import com.phonebrowser.app.data.model.RoxyUtils
import com.phonebrowser.app.data.model.RuntimePayloadForExtension
import com.phonebrowser.app.data.model.SwitchProgressState
import com.phonebrowser.app.data.model.SwitchStep
import com.phonebrowser.app.data.model.WindowPreferences
import com.phonebrowser.app.data.model.WorkspaceContainerState
import com.phonebrowser.app.data.model.WorkspaceEntry
import com.phonebrowser.app.data.model.WorkspaceIsolationReport
import com.phonebrowser.app.data.storage.ProfileBrowserDataStore
import com.phonebrowser.app.data.storage.ProfileRepository
import com.phonebrowser.app.proxy.ProxyEngineService
import com.phonebrowser.app.proxy.ProxyManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.random.Random

data class BrowserSlotState(
    val slotIndex: Int,
    val profileId: String? = null,
    val profileName: String? = null,
    val localPort: Int = -1
)

class IpCollisionException(
    val conflict: IpCollisionConflict
) : IllegalStateException(
    conflict.message.ifBlank {
        "多开同IP强阻断：${conflict.targetProfileName} 与 ${conflict.conflictingProfileName} 出口 IP 一致 (${conflict.collisionIp})"
    }
)

internal data class RunningChildProcess(
    val pid: Int,
    val processName: String
)

internal data class BrowserLaunchSpec(
    val profile: BrowserProfile,
    val payload: RuntimePayloadForExtension,
    val configFile: File,
    val profileDir: File,
    val startupCookiesToImport: String,
    val overrideUrl: String?,
    val controlPort: Int,
    val controlToken: String,
    val exitIp: ExitIpInfo?,
    val globalBookmarksJson: String,
    val customBookmarksJson: String,
    val payloadJson: String,
    val isWorkspaceResume: Boolean,
    val workspaceCount: Int,
    val launchSeq: Long = -1L
)

internal interface SlotPlatformAdapter {
    val packageName: String
    val filesDir: File
    val cacheDir: File
    fun listChildProcesses(): List<RunningChildProcess>
    fun killProcess(pid: Int)
    fun sendCloseSlotBroadcast(targetProfileId: String?, keepTabsForSuspend: Boolean)
    fun ensureProxyServiceStarted()
    fun stopProxyService()
    fun resolveHostPhysicalWidthPx(): Int
    fun bringBrowser0ToFront(callerContext: Context?, overrideUrl: String?)
    fun startBrowser0Activity(callerContext: Context?, launchSpec: BrowserLaunchSpec)
}

private class AndroidSlotPlatformAdapter(
    private val appContext: Context
) : SlotPlatformAdapter {
    override val packageName: String get() = appContext.packageName
    override val filesDir: File get() = appContext.filesDir
    override val cacheDir: File get() = appContext.cacheDir

    override fun listChildProcesses(): List<RunningChildProcess> {
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return emptyList()
        val prefix = "${appContext.packageName}:"
        val myPid = Process.myPid()
        return am.runningAppProcesses
            .orEmpty()
            .filter { proc ->
                proc.pid != myPid && proc.processName.startsWith(prefix)
            }
            .map { proc -> RunningChildProcess(pid = proc.pid, processName = proc.processName) }
    }

    override fun killProcess(pid: Int) {
        if (pid <= 0 || pid == Process.myPid()) return
        runCatching { Process.killProcess(pid) }
    }

    override fun sendCloseSlotBroadcast(targetProfileId: String?, keepTabsForSuspend: Boolean) {
        val closeIntent = Intent(BrowserActivity.ACTION_CLOSE_SLOT).apply {
            setPackage(appContext.packageName)
            if (!targetProfileId.isNullOrBlank()) {
                putExtra(BrowserActivity.EXTRA_TARGET_PROFILE_ID, targetProfileId)
            }
            putExtra(BrowserActivity.EXTRA_KEEP_TABS_FOR_SUSPEND, keepTabsForSuspend)
        }
        appContext.sendBroadcast(closeIntent)
    }

    override fun ensureProxyServiceStarted() {
        ProxyEngineService.ensureStarted(appContext)
    }

    override fun stopProxyService() {
        ProxyEngineService.stop(appContext)
    }

    override fun resolveHostPhysicalWidthPx(): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            val bounds = wm?.maximumWindowMetrics?.bounds
            if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
                return minOf(bounds.width(), bounds.height())
            }
        }
        val dm = appContext.resources.displayMetrics
        val shortEdge = minOf(dm.widthPixels, dm.heightPixels)
        return if (shortEdge > 0) shortEdge else GeckoConfigBuilder.DEFAULT_PHYSICAL_WIDTH_PX
    }

    override fun bringBrowser0ToFront(callerContext: Context?, overrideUrl: String?) {
        val ctx = callerContext ?: appContext
        val intent = Intent(ctx, BrowserSlot0Activity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            if (!overrideUrl.isNullOrBlank()) {
                putExtra(BrowserActivity.EXTRA_NAVIGATE_URL, overrideUrl)
            }
        }
        ctx.startActivity(intent)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE && callerContext is Activity) {
            @Suppress("DEPRECATION")
            callerContext.overridePendingTransition(0, 0)
        }
    }

    override fun startBrowser0Activity(callerContext: Context?, launchSpec: BrowserLaunchSpec) {
        val ctx = callerContext ?: appContext
        val refreshedProfile = launchSpec.profile
        val overrideUrl = launchSpec.overrideUrl
        val exitIp = launchSpec.exitIp
        val intent = Intent(ctx, BrowserSlot0Activity::class.java).apply {
            // CLEAR_TASK is critical for singleTask :browser0: if the old ActivityRecord lingered in
            // ATMS after Process.killProcess(), NEW_TASK alone would revive the stale container's
            // base Intent (and dead localPort) and route the new container into onNewIntent()!
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            putExtra(BrowserActivity.EXTRA_SLOT_INDEX, 0)
            putExtra(BrowserActivity.EXTRA_PROFILE_ID, refreshedProfile.id)
            putExtra(BrowserActivity.EXTRA_PROFILE_NAME, refreshedProfile.name)
            putExtra(BrowserActivity.EXTRA_PROFILE_COLOR, refreshedProfile.colorHex)
            putExtra(BrowserActivity.EXTRA_START_URL, overrideUrl?.takeIf { it.isNotBlank() } ?: refreshedProfile.startUrl)
            putExtra(BrowserActivity.EXTRA_OVERRIDE_URL, overrideUrl?.trim().orEmpty())
            putStringArrayListExtra(
                BrowserActivity.EXTRA_EXTRA_URLS,
                ArrayList(
                    if (overrideUrl.isNullOrBlank()) refreshedProfile.extraOpenUrls.filter { it.isNotBlank() }
                    else emptyList()
                )
            )
            putExtra(BrowserActivity.EXTRA_SEARCH_ENGINE, refreshedProfile.searchEngine.name)
            putExtra(BrowserActivity.EXTRA_SHOW_WINDOW_NAME, refreshedProfile.preferences.showWindowNameInBar)
            putExtra(BrowserActivity.EXTRA_CONFIG_YAML_PATH, launchSpec.configFile.absolutePath)
            putExtra(BrowserActivity.EXTRA_PROFILE_DIR_PATH, launchSpec.profileDir.absolutePath)
            putExtra(BrowserActivity.EXTRA_PAYLOAD_JSON, launchSpec.payloadJson)
            putExtra(BrowserActivity.EXTRA_SAVED_COOKIES_JSON, launchSpec.startupCookiesToImport)
            putExtra(BrowserActivity.EXTRA_CUSTOM_BOOKMARKS_JSON, launchSpec.customBookmarksJson)
            putExtra(BrowserActivity.EXTRA_GLOBAL_BOOKMARKS_JSON, launchSpec.globalBookmarksJson)
            putExtra(BrowserActivity.EXTRA_ACCOUNT_LOGIN_URL, refreshedProfile.platformLoginUrl)
            putExtra(BrowserActivity.EXTRA_ACCOUNT_USERNAME, refreshedProfile.accountUsername)
            putExtra(BrowserActivity.EXTRA_ACCOUNT_PASSWORD, refreshedProfile.accountPassword)
            putExtra(BrowserActivity.EXTRA_ACCOUNT_TOTP_SECRET, refreshedProfile.totpSecret)
            putExtra(BrowserActivity.EXTRA_CONTROL_PORT, launchSpec.controlPort)
            putExtra(BrowserActivity.EXTRA_CONTROL_TOKEN, launchSpec.controlToken)
            putExtra(BrowserActivity.EXTRA_LAUNCH_SEQ, launchSpec.launchSeq)
            putExtra(BrowserActivity.EXTRA_EXIT_IP, exitIp?.ip.orEmpty())
            putExtra(BrowserActivity.EXTRA_EXIT_COUNTRY, exitIp?.countryCode.orEmpty())
            putExtra(BrowserActivity.EXTRA_EXIT_CITY, exitIp?.city.orEmpty())
            putExtra(BrowserActivity.EXTRA_EXIT_LATENCY, exitIp?.latencyMs ?: -1L)
            putExtra(BrowserActivity.EXTRA_PROXY_MODE, refreshedProfile.proxyBinding.mode.label)
            putExtra(BrowserActivity.EXTRA_IS_WORKSPACE_RESUME, launchSpec.isWorkspaceResume)
            putExtra(BrowserActivity.EXTRA_WORKSPACE_COUNT, launchSpec.workspaceCount)
        }
        ctx.startActivity(intent)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE && callerContext is Activity) {
            @Suppress("DEPRECATION")
            callerContext.overridePendingTransition(0, 0)
        }
    }
}

/**
 * Manages the isolated GeckoView browser process (:browser0) and the 3-state Multi-Container
 * Workspace (`ACTIVE` / `SUSPENDED` / `CLOSED`).
 *
 * GeckoView bundles a single shared `:gpu` child service per Android UID; running two
 * GeckoRuntimes concurrently causes `:gpu` service contention and Binder exhaustion.
 * Therefore we enforce a rock-solid single-active-runtime model with Two-Phase Zero-Loss
 * hot-relay switching:
 * - Phase 1 pre-checks target container B (tunnel, exit IP, security guards, workspace exact-IP
 *   anti-collision hard block) BEFORE touching running container A.
 * - Phase 2 only executes after Phase 1 succeeds: cleanly suspends A (preserving tabs, cookies,
 *   and locked sticky session), waits up to 6.5s for ALL Gecko child processes (`:browser*`,
 *   `:tab*`, `:gpu*`, `:rdd*`, etc.) to terminate, cleans shared `gecko_temp` during the verified
 *   0-child-process gap, and boots B in a clean `:browser0` process.
 */
class BrowserSlotManager internal constructor(
    private val platform: SlotPlatformAdapter,
    private val repository: ProfileRepository,
    private val proxyManager: ProxyManager,
    private val gracefulShutdownTimeoutMs: Long = 6_500L,
    private val shutdownPollIntervalMs: Long = 30L,
    private val forceKillVerifyTimeoutMs: Long = 1_500L,
    private val forceKillPollIntervalMs: Long = 25L,
    private val launchGracePeriodMs: Long = 4_000L,
    private val postReleaseBrowserExitTimeoutMs: Long = 2_500L,
    private val postReleasePollIntervalMs: Long = 25L,
    private val clock: () -> Long = System::currentTimeMillis
) {

    constructor(
        appContext: Context,
        repository: ProfileRepository,
        proxyManager: ProxyManager
    ) : this(
        platform = AndroidSlotPlatformAdapter(appContext),
        repository = repository,
        proxyManager = proxyManager
    )

    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val launchMutex = Mutex()
    private val launchSeq = AtomicLong(0L)
    private val pendingLaunchOps = AtomicInteger(0)
    private val proxyServiceRequested = AtomicBoolean(false)
    private val workspaceLock = Any()
    private val suspendingProfileIds = ConcurrentHashMap.newKeySet<String>()
    private val autoDemotedFromActiveSeqs = ConcurrentHashMap<String, Long>()
    private val slotClosedSignals = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
    private val slotClosedAnySignal = AtomicReference<CompletableDeferred<Unit>?>(null)

    @Volatile
    private var lastLaunchStartedAtMs: Long = 0L

    @Volatile
    private var activeSlotLaunchSeq: Long = 0L

    private val _slots = MutableStateFlow(listOf(BrowserSlotState(0)))
    val slots: StateFlow<List<BrowserSlotState>> = _slots.asStateFlow()

    private val _workspace = MutableStateFlow<List<WorkspaceEntry>>(emptyList())
    val workspace: StateFlow<List<WorkspaceEntry>> = _workspace.asStateFlow()

    init {
        proxyManager.onSlotReleased = { profileId, slotIndex ->
            releaseSlot(profileId, slotIndex)
        }
        proxyManager.onSlotReleasedWithSeq = { profileId, slotIndex, callbackSeq ->
            releaseSlot(profileId, slotIndex, callbackSeq)
        }
        proxyManager.isProfileOpenInWorkspace = { profileId ->
            isProfileOpenOrSuspended(profileId)
        }
        proxyManager.onListContainers = { currentProfileId ->
            buildContainerListResponse(currentProfileId)
        }
        proxyManager.onWorkspaceClose = { profileId ->
            runBlocking { closeProfileCompletely(profileId) }
        }
        proxyManager.onSwitchContainer = { targetProfileId, forceCloseConflictId ->
            handleControlSwitchContainer(targetProfileId, forceCloseConflictId)
        }
        proxyManager.getWorkspaceCount = {
            _workspace.value.size
        }
    }

    fun resolveHostPhysicalWidthPx(): Int = platform.resolveHostPhysicalWidthPx()

    fun getProfileTabCount(profileId: String): Int {
        if (profileId.isBlank()) return 0
        return runCatching {
            ProfileBrowserDataStore(platform.filesDir, profileId).loadTabsSnapshot().tabs.size
        }.getOrDefault(0)
    }

    /**
     * Returns `true` iff any currently `ACTIVE` or `SUSPENDED` container (or live slot)
     * is bound to [nodeId] via [ProxyBindingMode.POOL_NODE].
     */
    fun isProxyNodeUsedByOpenContainer(nodeId: String): Boolean {
        if (nodeId.isBlank()) return false
        reconcileProcessState()
        val openIds = synchronized(workspaceLock) {
            (
                _workspace.value
                    .filter {
                        it.state == WorkspaceContainerState.ACTIVE ||
                            it.state == WorkspaceContainerState.SUSPENDED
                    }
                    .map { it.profileId } +
                    _slots.value.mapNotNull { it.profileId }
                ).toSet()
        }
        if (openIds.isEmpty()) return false
        return repository.profiles.value.any { profile ->
            profile.id in openIds &&
                profile.proxyBinding.mode == ProxyBindingMode.POOL_NODE &&
                profile.proxyBinding.poolNodeId == nodeId
        }
    }

    fun getRunningSlotForProfile(profileId: String): Int? {
        reconcileProcessState()
        return _slots.value.find { it.profileId == profileId }?.slotIndex
    }

    fun getWorkspaceState(profileId: String): WorkspaceContainerState {
        reconcileProcessState()
        return _workspace.value.find { it.profileId == profileId }?.state
            ?: WorkspaceContainerState.CLOSED
    }

    fun isProfileOpenOrSuspended(profileId: String): Boolean {
        reconcileProcessState()
        return synchronized(workspaceLock) {
            _workspace.value.any {
                it.profileId == profileId &&
                    (it.state == WorkspaceContainerState.ACTIVE || it.state == WorkspaceContainerState.SUSPENDED)
            } || _slots.value.any { it.profileId == profileId }
        }
    }

    fun canSafelyMutateProfileStorage(profileId: String): Boolean =
        !isProfileOpenOrSuspended(profileId)

    /**
     * Checks live `:browser0` process existence and self-heals stale `_slots` / `ACTIVE`
     * workspace state if Android LMK silently terminated `:browser0` without `onDestroy`.
     */
    fun reconcileProcessState(ignoreGracePeriod: Boolean = false) {
        if (isBrowser0ProcessAlive()) {
            // Process boot confirmed; clear launch grace window so any future LMK kill heals immediately
            lastLaunchStartedAtMs = 0L
            return
        }
        val launchedAt = lastLaunchStartedAtMs
        if (!ignoreGracePeriod && launchedAt > 0L && (clock() - launchedAt) < launchGracePeriodMs) {
            return
        }

        val orphanActiveIds = mutableListOf<String>()
        var seqAtReconcile = 0L
        var hadOrphanActive = false
        synchronized(workspaceLock) {
            val now = clock()
            seqAtReconcile = launchSeq.get()
            val slotIds = _slots.value.mapNotNull { it.profileId }
            val activeWorkspaceIds = _workspace.value
                .filter { it.state == WorkspaceContainerState.ACTIVE }
                .map { it.profileId }
            val allActive = (slotIds + activeWorkspaceIds).distinct()
            if (allActive.isNotEmpty()) {
                hadOrphanActive = true
                orphanActiveIds.addAll(allActive)
                val demotedSeq = activeSlotLaunchSeq.takeIf { it > 0L } ?: seqAtReconcile
                allActive.forEach { pid -> autoDemotedFromActiveSeqs[pid] = demotedSeq }
                _slots.value = listOf(BrowserSlotState(0))
                activeSlotLaunchSeq = 0L
                _workspace.value = _workspace.value.map { entry ->
                    if (entry.profileId in allActive && entry.state == WorkspaceContainerState.ACTIVE) {
                        entry.copy(
                            state = WorkspaceContainerState.SUSPENDED,
                            localPort = -1,
                            suspendedAt = now
                        )
                    } else {
                        entry
                    }
                }
                lastLaunchStartedAtMs = 0L
            }
        }

        if (hadOrphanActive) {
            orphanActiveIds.forEach { pid ->
                proxyManager.stopTunnel(pid)
            }
            // Reap lingering orphan Gecko child processes (:crashhelper / :media) left behind
            // after LMK/crash killed :browser0, while keeping ProxyEngineService & ControlServer
            // alive under Option A (because the demoted container is now SUSPENDED).
            schedulePostReleaseCleanup(seqAtReconcile)
        } else if (pendingLaunchOps.get() == 0 && !hasActiveSlotOrWorkspace() && hasAnyGeckoChildProcess()) {
            schedulePostReleaseCleanup(seqAtReconcile)
        }
    }

    /**
     * Option A keep-alive predicate for [ProxyEngineService] and [ProxyControlServer]:
     * keep them alive whenever any proxy tunnel is active, a `:browser0` process is alive or
     * launching, or any `ACTIVE`/`SUSPENDED` container remains in `_workspace` (so Android LMK
     * does not terminate the main process and lose in-memory suspended workspace state).
     */
    internal fun shouldKeepProxyServiceAlive(): Boolean {
        if (proxyManager.activeTunnelCount() > 0) return true
        if (pendingLaunchOps.get() > 0) return true
        if (isBrowser0ProcessAlive()) return true
        return synchronized(workspaceLock) {
            lastLaunchStartedAtMs > 0L ||
                _slots.value.any { it.profileId != null } ||
                _workspace.value.any {
                    it.state == WorkspaceContainerState.ACTIVE ||
                        it.state == WorkspaceContainerState.SUSPENDED
                }
        }
    }

    private fun hasActiveSlotOrWorkspace(): Boolean = synchronized(workspaceLock) {
        lastLaunchStartedAtMs > 0L ||
            _slots.value.any { it.profileId != null } ||
            _workspace.value.any { it.state == WorkspaceContainerState.ACTIVE }
    }

    private fun stopIdleProxyEngineIfSafe() {
        if (shouldKeepProxyServiceAlive()) return
        proxyManager.stopControlServerIfIdle()
        if (proxyServiceRequested.compareAndSet(true, false)) {
            platform.stopProxyService()
        }
    }

    fun releaseSlot(profileId: String, slotIndex: Int, callbackLaunchSeq: Long = -1L) {
        if (profileId.isBlank()) return
        var seqAtRelease = 0L
        var releasedActiveSlot = false
        var wasSuspending = false
        var isStaleCallback = false
        synchronized(workspaceLock) {
            seqAtRelease = launchSeq.get()
            val currentActiveSeq = activeSlotLaunchSeq
            val wasActiveInSlot = _slots.value.any { it.profileId == profileId }
            val wasActiveInWorkspace = _workspace.value.any {
                it.profileId == profileId && it.state == WorkspaceContainerState.ACTIVE
            }
            val matchesActiveSeq = callbackLaunchSeq <= 0L ||
                currentActiveSeq <= 0L ||
                callbackLaunchSeq == currentActiveSeq
            if ((wasActiveInSlot || wasActiveInWorkspace) && !matchesActiveSeq) {
                // Stale delayed /slot_closed from an older launch of this same profileId:
                // NEVER wipe the newly re-launched active slot, stop its tunnel, or wake shutdown!
                isStaleCallback = true
            } else {
                val autoDemotedSeq = autoDemotedFromActiveSeqs[profileId]
                val wasAutoDemotedForCurrentSeq = autoDemotedSeq != null &&
                    _workspace.value.any {
                        it.profileId == profileId && it.state == WorkspaceContainerState.SUSPENDED
                    } &&
                    if (callbackLaunchSeq > 0L) {
                        autoDemotedSeq == callbackLaunchSeq
                    } else {
                        autoDemotedSeq == seqAtRelease
                    }
                if (wasAutoDemotedForCurrentSeq) {
                    autoDemotedFromActiveSeqs.remove(profileId)
                }
                // Only clear slot if it still belongs to this exact profileId (prevents delayed close
                // callback from an old profile wiping out a newly launched profile's live slot state!)
                _slots.value = _slots.value.map { slot ->
                    if (slot.profileId == profileId) {
                        BrowserSlotState(slot.slotIndex)
                    } else slot
                }
                if (wasActiveInSlot) {
                    lastLaunchStartedAtMs = 0L
                    activeSlotLaunchSeq = 0L
                }
                val isCurrentlySuspending = suspendingProfileIds.contains(profileId)
                wasSuspending = if (isCurrentlySuspending && matchesActiveSeq) {
                    suspendingProfileIds.remove(profileId)
                } else {
                    false
                }
                if (wasSuspending) {
                    transitionToSuspendedLocked(profileId)
                } else if (wasActiveInSlot || wasActiveInWorkspace || wasAutoDemotedForCurrentSeq) {
                    releasedActiveSlot = true
                    // Explicit user close / non-suspend shutdown moves an ACTIVE container (including
                    // one that MainActivity.onResume()->reconcileProcessState() raced ahead and
                    // auto-demoted to SUSPENDED under the same launch) to CLOSED.
                    // Delayed /slot_closed callbacks arriving after a suspend handoff already moved the
                    // container to SUSPENDED (or from an older launchSeq) are safely ignored.
                    _workspace.value = _workspace.value.filterNot { it.profileId == profileId }
                } else {
                    isStaleCallback = true
                }
            }
        }
        if (isStaleCallback) return

        // Wake shutdownRunningBrowser0AndChildren() immediately upon valid /slot_closed arrival
        slotClosedSignals.remove(profileId)?.complete(Unit)
        slotClosedAnySignal.getAndSet(null)?.complete(Unit)

        if (wasSuspending) {
            proxyManager.stopTunnel(profileId)
        } else if (releasedActiveSlot) {
            proxyManager.stopTunnel(profileId)
            schedulePostReleaseCleanup(seqAtRelease)
        }
    }

    private fun schedulePostReleaseCleanup(seqAtRelease: Long) {
        managerScope.launch {
            val pollMs = postReleasePollIntervalMs.coerceAtLeast(1L)
            val maxPolls = (postReleaseBrowserExitTimeoutMs / pollMs).toInt().coerceAtLeast(1)
            // Wait briefly for :browser0 to finish Process.killProcess(myPid()) after /slot_closed
            // returns 200 OK; skips immediately with 0ms delay when :browser0 has already exited.
            var poll = 0
            while (poll < maxPolls && isBrowser0ProcessAlive()) {
                if (launchSeq.get() != seqAtRelease ||
                    pendingLaunchOps.get() > 0 ||
                    hasActiveSlotOrWorkspace()
                ) {
                    return@launch
                }
                delay(pollMs)
                poll++
            }

            if (launchSeq.get() != seqAtRelease ||
                pendingLaunchOps.get() > 0 ||
                hasActiveSlotOrWorkspace()
            ) {
                return@launch
            }
            launchMutex.withLock {
                if (launchSeq.get() != seqAtRelease || pendingLaunchOps.get() > 0) return@withLock
                if (hasActiveSlotOrWorkspace()) return@withLock
                if (isBrowser0ProcessAlive()) return@withLock

                reapLingeringGeckoChildren(
                    onlyIfBrowser0Dead = true,
                    expectedLaunchSeq = seqAtRelease
                )
                if (launchSeq.get() == seqAtRelease &&
                    pendingLaunchOps.get() == 0 &&
                    !hasActiveSlotOrWorkspace() &&
                    !hasAnyGeckoChildProcess()
                ) {
                    cleanSharedGeckoTempDir()
                }
                stopIdleProxyEngineIfSafe()
            }
        }
    }

    /**
     * Completely closes a container out of the workspace into `CLOSED`, releasing its locked IP
     * so closed-state IP rotation becomes allowed.
     *
     * - If the container is `ACTIVE`, gracefully shuts down `:browser0` & all Gecko child processes
     *   and cleans `gecko_temp` during the 0-process gap.
     * - If the container is `SUSPENDED`, removes it from workspace and stops any tunnel WITHOUT
     *   disturbing the currently active `:browser0` container.
     */
    suspend fun closeProfileCompletely(profileId: String): ControlActionResponse {
        if (profileId.isBlank()) {
            return ControlActionResponse(ok = false, profileId = profileId, lastError = "未指定容器 ID")
        }
        return launchMutex.withLock {
            reconcileProcessState()
            val isCurrentlyActive = synchronized(workspaceLock) {
                _slots.value.any { it.profileId == profileId } ||
                    _workspace.value.any { it.profileId == profileId && it.state == WorkspaceContainerState.ACTIVE }
            }

            if (isCurrentlyActive) {
                suspendingProfileIds.remove(profileId)
                shutdownRunningBrowser0AndChildren(
                    targetProfileId = profileId,
                    keepTabsForSuspend = false
                )
                lastLaunchStartedAtMs = 0L
                if (!hasAnyGeckoChildProcess()) {
                    cleanSharedGeckoTempDir()
                }
            }

            proxyManager.stopTunnel(profileId)
            if (repository.getProfile(profileId)?.preferences?.keepTabsOnClose == false) {
                runCatching { ProfileBrowserDataStore(platform.filesDir, profileId).clearTabsSnapshot() }
            }
            synchronized(workspaceLock) {
                suspendingProfileIds.remove(profileId)
                autoDemotedFromActiveSeqs.remove(profileId)
                if (_slots.value.any { it.profileId == profileId }) {
                    activeSlotLaunchSeq = 0L
                }
                _slots.value = _slots.value.map { slot ->
                    if (slot.profileId == profileId) BrowserSlotState(slot.slotIndex) else slot
                }
                _workspace.value = _workspace.value.filterNot { it.profileId == profileId }
            }
            // If :browser0 already exited earlier (e.g. Android LMK or crash before reconcileProcessState)
            // and no active browser slot remains, still reap any lingering orphan children (:crashhelper).
            if (!hasActiveSlotOrWorkspace() && !isBrowser0ProcessAlive() && hasAnyGeckoChildProcess()) {
                reapLingeringGeckoChildren(onlyIfBrowser0Dead = true)
                if (!hasAnyGeckoChildProcess()) {
                    cleanSharedGeckoTempDir()
                }
            }
            stopIdleProxyEngineIfSafe()
            ControlActionResponse(ok = true, profileId = profileId, message = "容器已关闭，已解除 IP 锁定")
        }
    }

    /**
     * Safely deletes a profile after closing `:browser0`, its tunnel, and its workspace entry.
     */
    suspend fun deleteProfileSafely(profileId: String) {
        closeProfileCompletely(profileId)
        repository.deleteProfile(profileId)
    }

    /**
     * Safely clears a profile's Gecko & session storage after closing `:browser0` and its workspace entry.
     */
    suspend fun clearProfileStorageSafely(profileId: String) {
        closeProfileCompletely(profileId)
        repository.clearProfileStorageDir(profileId)
    }

    /**
     * Safely clears all browser caches after closing any running `:browser0` and all workspace entries.
     */
    suspend fun clearAllBrowserCachesSafely() {
        launchMutex.withLock {
            val activeId = synchronized(workspaceLock) {
                _slots.value.firstOrNull { it.profileId != null }?.profileId
                    ?: _workspace.value.firstOrNull { it.state == WorkspaceContainerState.ACTIVE }?.profileId
            }
            if (activeId != null || hasAnyGeckoChildProcess()) {
                suspendingProfileIds.clear()
                shutdownRunningBrowser0AndChildren(targetProfileId = activeId, keepTabsForSuspend = false)
            }
            lastLaunchStartedAtMs = 0L
            proxyManager.stopAllTunnelsExcept(null)
            synchronized(workspaceLock) {
                autoDemotedFromActiveSeqs.clear()
                activeSlotLaunchSeq = 0L
                _slots.value = listOf(BrowserSlotState(0))
                _workspace.value = emptyList()
            }
            if (!hasAnyGeckoChildProcess()) {
                cleanSharedGeckoTempDir()
            }
            stopIdleProxyEngineIfSafe()
            repository.clearAllBrowserCaches()
        }
    }

    private fun listGeckoChildProcesses(): List<RunningChildProcess> =
        platform.listChildProcesses()

    private fun findBrowser0Pid(): Int? {
        val target = "${platform.packageName}:browser0"
        return listGeckoChildProcesses().firstOrNull { it.processName == target }?.pid
    }

    private fun isBrowser0ProcessAlive(): Boolean = findBrowser0Pid() != null

    private fun hasAnyGeckoChildProcess(): Boolean = listGeckoChildProcesses().isNotEmpty()

    /**
     * Launches (or brings to front / switches to) an isolated GeckoView process for [profile].
     * Serialized via [launchMutex] so rapid multi-taps can never race or leak tunnels.
     */
    suspend fun launchProfile(
        callerContext: Context,
        profile: BrowserProfile,
        overrideUrl: String? = null,
        launchMode: ContainerLaunchMode = ContainerLaunchMode.COLD_OPEN,
        forceCloseConflictProfileId: String? = null,
        onProgress: ((SwitchProgressState) -> Unit)? = null
    ): Result<Int> = launchProfileInternal(
        callerContext = callerContext,
        profile = profile,
        overrideUrl = overrideUrl,
        launchMode = launchMode,
        forceCloseConflictProfileId = forceCloseConflictProfileId,
        onProgress = onProgress
    )

    /**
     * Semantic alias for in-browser and home-screen multi-container switching.
     */
    suspend fun switchToProfile(
        callerContext: Context,
        profile: BrowserProfile,
        overrideUrl: String? = null,
        launchMode: ContainerLaunchMode = ContainerLaunchMode.COLD_OPEN,
        forceCloseConflictProfileId: String? = null,
        onProgress: ((SwitchProgressState) -> Unit)? = null
    ): Result<Int> = launchProfileInternal(
        callerContext = callerContext,
        profile = profile,
        overrideUrl = overrideUrl,
        launchMode = launchMode,
        forceCloseConflictProfileId = forceCloseConflictProfileId,
        onProgress = onProgress
    )

    internal suspend fun launchProfileInternal(
        callerContext: Context? = null,
        profile: BrowserProfile,
        overrideUrl: String? = null,
        launchMode: ContainerLaunchMode = ContainerLaunchMode.COLD_OPEN,
        forceCloseConflictProfileId: String? = null,
        onProgress: ((SwitchProgressState) -> Unit)? = null
    ): Result<Int> {
        val mySeq = launchSeq.incrementAndGet()
        pendingLaunchOps.incrementAndGet()
        return try {
            launchMutex.withLock {
                runCatching {
                        // If a newer launch request arrived while queued on launchMutex, supersede cleanly
                        if (launchSeq.get() != mySeq) return@runCatching -1

                val latestInputProfile = repository.getProfile(profile.id) ?: profile
                reconcileProcessState()

                // Fast path: if this exact profile is already running and alive, just bring it to front
                val existingSlot = _slots.value.find { it.profileId == latestInputProfile.id }?.slotIndex
                if (existingSlot != null && isBrowser0ProcessAlive()) {
                    platform.bringBrowser0ToFront(callerContext, overrideUrl)
                    updateWorkspaceLastActive(latestInputProfile.id)
                    return@runCatching 0
                }

                // Snapshot currently active container A (if any)
                val currentActiveEntry = _workspace.value.firstOrNull { it.state == WorkspaceContainerState.ACTIVE }
                val currentOccupiedSlot = _slots.value.firstOrNull { it.profileId != null }
                val currentActiveId = currentActiveEntry?.profileId ?: currentOccupiedSlot?.profileId
                val currentActiveProfile = currentActiveId?.let { repository.getProfile(it) }
                val fromId = currentActiveId.orEmpty()
                val fromName = currentActiveEntry?.profileName
                    ?: currentOccupiedSlot?.profileName
                    ?: currentActiveProfile?.name.orEmpty()
                val fromCc = currentActiveEntry?.lockedCountryCode
                    ?: currentActiveProfile?.proxyBinding?.lastExitIp?.countryCode.orEmpty()

                // Determine effective launch mode: any SUSPENDED workspace container MUST use WORKSPACE_RESUME
                val existingWorkspaceB = _workspace.value.find { it.profileId == latestInputProfile.id }
                val effectiveLaunchMode = if (existingWorkspaceB?.state == WorkspaceContainerState.SUSPENDED) {
                    ContainerLaunchMode.WORKSPACE_RESUME
                } else {
                    launchMode
                }

                // ==================== PHASE 1: PRE-CHECK B BEFORE TOUCHING A ====================
                onProgress?.invoke(
                    SwitchProgressState(
                        step = SwitchStep.PRECHECKING,
                        fromProfileId = fromId,
                        fromProfileName = fromName,
                        fromCountryCode = fromCc,
                        toProfileId = latestInputProfile.id,
                        toProfileName = latestInputProfile.name,
                        toCountryCode = latestInputProfile.proxyBinding.lastExitIp?.countryCode.orEmpty()
                    )
                )

                val controlPort = proxyManager.ensureControlServerStarted()

                val previousExitIp = latestInputProfile.proxyBinding.lastExitIp
                val prefs = latestInputProfile.preferences
                // Never allow forceCloseConflictProfileId to kill target B's own tunnel
                val effectiveForceCloseConflictId = forceCloseConflictProfileId
                    ?.takeIf { it.isNotBlank() && it != latestInputProfile.id }

                // Stop any stale orphan tunnel for target B (safe: fast-path already returned if B was live in :browser0)
                if (proxyManager.hasActiveTunnel(latestInputProfile.id)) {
                    proxyManager.stopTunnel(latestInputProfile.id)
                }

                // Prepare target B's tunnel concurrently without disturbing running container A's tunnel!
                // forceRotateDynamic = false preserves closed-state rotated IPs & suspended sticky sessions.
                // persistExitIp = false defers persisting lastExitIp until stopOpenOnIpChange/RegionChange
                // and exact-IP collision guards pass (prevents a blocked 1st launch from bypassing 2nd tap!).
                val (localPort, exitIp) = proxyManager.prepareProfileTunnel(
                    profile = latestInputProfile,
                    slotIndex = 0,
                    forceRotateDynamic = false,
                    persistExitIp = false
                )

                var phase3StateCommitted = false
                var progressTerminalEmitted = false
                try {
                    // If user tapped another profile during a slow residential proxy check, abort cleanly
                    if (launchSeq.get() != mySeq) {
                        proxyManager.stopTunnel(latestInputProfile.id)
                        return@runCatching -1
                    }

                    // Startup security guards on B (network error / IP change / region change) — zero-loss for A!
                    if (prefs.stopOpenOnNetworkError &&
                        latestInputProfile.proxyBinding.mode != ProxyBindingMode.DIRECT &&
                        (exitIp == null || !exitIp.isSuccess)
                    ) {
                        val msg = "网络异常已阻止打开：${exitIp?.error ?: "代理不可达"}"
                        progressTerminalEmitted = true
                        onProgress?.invoke(
                            SwitchProgressState(
                                step = SwitchStep.FAILED,
                                fromProfileId = fromId,
                                fromProfileName = fromName,
                                fromCountryCode = fromCc,
                                toProfileId = latestInputProfile.id,
                                toProfileName = latestInputProfile.name,
                                message = msg,
                                error = msg
                            )
                        )
                        error(msg)
                    }
                    if (prefs.stopOpenOnIpChange &&
                        previousExitIp?.isSuccess == true &&
                        exitIp?.isSuccess == true &&
                        previousExitIp.ip != exitIp.ip
                    ) {
                        val msg = "IP 变化已阻止打开：${previousExitIp.ip} → ${exitIp.ip}"
                        progressTerminalEmitted = true
                        onProgress?.invoke(
                            SwitchProgressState(
                                step = SwitchStep.FAILED,
                                fromProfileId = fromId,
                                fromProfileName = fromName,
                                fromCountryCode = fromCc,
                                toProfileId = latestInputProfile.id,
                                toProfileName = latestInputProfile.name,
                                toCountryCode = exitIp.countryCode,
                                message = msg,
                                error = msg
                            )
                        )
                        error(msg)
                    }
                    if (prefs.stopOpenOnRegionChange &&
                        previousExitIp?.isSuccess == true &&
                        exitIp?.isSuccess == true &&
                        previousExitIp.countryCode.isNotBlank() &&
                        exitIp.countryCode.isNotBlank() &&
                        !previousExitIp.countryCode.equals(exitIp.countryCode, ignoreCase = true)
                    ) {
                        val msg = "地区变化已阻止打开：${previousExitIp.countryCode} → ${exitIp.countryCode}"
                        progressTerminalEmitted = true
                        onProgress?.invoke(
                            SwitchProgressState(
                                step = SwitchStep.FAILED,
                                fromProfileId = fromId,
                                fromProfileName = fromName,
                                fromCountryCode = fromCc,
                                toProfileId = latestInputProfile.id,
                                toProfileName = latestInputProfile.name,
                                toCountryCode = exitIp.countryCode,
                                message = msg,
                                error = msg
                            )
                        )
                        error(msg)
                    }

                    // Multi-Container Workspace Exact-IP Hard Block Guard!
                    val verifiedIp = exitIp?.takeIf { it.isSuccess }?.ip?.trim().orEmpty()
                    val conflict = if (verifiedIp.isNotBlank()) {
                        findWorkspaceExactIpCollision(
                            targetProfile = latestInputProfile,
                            targetExitIp = verifiedIp,
                            targetCountryCode = exitIp?.countryCode.orEmpty(),
                            excludeProfileId = effectiveForceCloseConflictId
                        )
                    } else null

                    if (conflict != null) {
                        // Zero-loss invariant: catch block stops ONLY B's tunnel; NEVER touches running container A!
                        progressTerminalEmitted = true
                        onProgress?.invoke(
                            SwitchProgressState(
                                step = SwitchStep.BLOCKED,
                                fromProfileId = fromId,
                                fromProfileName = fromName,
                                fromCountryCode = fromCc,
                                toProfileId = latestInputProfile.id,
                                toProfileName = latestInputProfile.name,
                                toCountryCode = exitIp?.countryCode.orEmpty(),
                                message = conflict.message,
                                conflict = conflict,
                                error = conflict.message
                            )
                        )
                        throw IpCollisionException(conflict)
                    }

                    // Phase 1 guards all passed: persist verified exit IP onto target B now
                    if (exitIp != null && exitIp.isSuccess) {
                        repository.updateProfileExitIp(latestInputProfile.id, exitIp)
                    }

                    // Phase 1 succeeded: if caller asked to close a conflicting workspace container, handle it now
                    val closeCurrentInsteadOfSuspend = effectiveForceCloseConflictId != null &&
                        effectiveForceCloseConflictId == currentActiveId
                    if (effectiveForceCloseConflictId != null && !closeCurrentInsteadOfSuspend) {
                        proxyManager.stopTunnel(effectiveForceCloseConflictId)
                        if (repository.getProfile(effectiveForceCloseConflictId)?.preferences?.keepTabsOnClose == false) {
                            runCatching {
                                ProfileBrowserDataStore(platform.filesDir, effectiveForceCloseConflictId).clearTabsSnapshot()
                            }
                        }
                        synchronized(workspaceLock) {
                            autoDemotedFromActiveSeqs.remove(effectiveForceCloseConflictId)
                            _workspace.value = _workspace.value.filterNot { it.profileId == effectiveForceCloseConflictId }
                        }
                    }

                    // ==================== PHASE 2: GRACEFUL CLOSE A & FULL CHILD-PROCESS CLEANUP ====================
                    val needShutdownBrowser0 = (currentActiveId != null && currentActiveId != latestInputProfile.id) ||
                        isBrowser0ProcessAlive() ||
                        hasAnyGeckoChildProcess()

                    if (needShutdownBrowser0) {
                        onProgress?.invoke(
                            SwitchProgressState(
                                step = SwitchStep.SUSPENDING_CURRENT,
                                fromProfileId = fromId,
                                fromProfileName = fromName,
                                fromCountryCode = fromCc,
                                toProfileId = latestInputProfile.id,
                                toProfileName = latestInputProfile.name,
                                toCountryCode = exitIp?.countryCode.orEmpty()
                            )
                        )

                        val activeIdToSuspend = currentActiveId?.takeIf {
                            it != latestInputProfile.id && !closeCurrentInsteadOfSuspend
                        }
                        val shouldSuspendCurrent = activeIdToSuspend != null
                        if (activeIdToSuspend != null) {
                            suspendingProfileIds.add(activeIdToSuspend)
                        }

                        shutdownRunningBrowser0AndChildren(
                            targetProfileId = currentActiveId,
                            keepTabsForSuspend = shouldSuspendCurrent
                        )

                        // Stop A's tunnel while preserving B's newly prepared tunnel
                        proxyManager.stopAllTunnelsExcept(latestInputProfile.id)

                        synchronized(workspaceLock) {
                            if (currentActiveId != null && currentActiveId != latestInputProfile.id) {
                                suspendingProfileIds.remove(currentActiveId)
                                if (shouldSuspendCurrent) {
                                    transitionToSuspendedLocked(currentActiveId)
                                } else {
                                    autoDemotedFromActiveSeqs.remove(currentActiveId)
                                    _workspace.value = _workspace.value.filterNot { it.profileId == currentActiveId }
                                }
                            }
                            _slots.value = listOf(BrowserSlotState(0))
                            activeSlotLaunchSeq = 0L
                            lastLaunchStartedAtMs = 0L
                        }
                    }

                    // Verified 0-Gecko-process gap: safely clean shared cacheDir/gecko_temp
                    if (!hasAnyGeckoChildProcess()) {
                        cleanSharedGeckoTempDir()
                    }

                    if (launchSeq.get() != mySeq) {
                        proxyManager.stopTunnel(latestInputProfile.id)
                        return@runCatching -1
                    }

                    // COLD_OPEN-only mutations (NEVER run randomFingerprintOnLaunch or applyStartupCleanup on WORKSPACE_RESUME!)
                    val workingProfile = if (
                        effectiveLaunchMode == ContainerLaunchMode.COLD_OPEN &&
                        prefs.randomFingerprintOnLaunch
                    ) {
                        val currentSaved = repository.getProfile(latestInputProfile.id) ?: latestInputProfile
                        val randomized = currentSaved.copy(
                            fingerprint = currentSaved.fingerprint.copy(
                                seed = Random.nextLong(100_000_000L, Long.MAX_VALUE / 2)
                            )
                        )
                        repository.saveProfile(randomized)
                        randomized
                    } else {
                        repository.getProfile(latestInputProfile.id) ?: latestInputProfile
                    }

                    val profileDir = repository.getProfileGeckoDir(workingProfile.id)
                    val profileDataStore = ProfileBrowserDataStore(platform.filesDir, workingProfile.id)
                    if (effectiveLaunchMode == ContainerLaunchMode.COLD_OPEN) {
                        applyStartupCleanup(workingProfile.id, profileDir, profileDataStore, prefs)
                    }

                    // ==================== PHASE 3: LAUNCH FRESH :browser0 FOR B ====================
                    onProgress?.invoke(
                        SwitchProgressState(
                            step = SwitchStep.LAUNCHING_TARGET,
                            fromProfileId = fromId,
                            fromProfileName = fromName,
                            fromCountryCode = fromCc,
                            toProfileId = workingProfile.id,
                            toProfileName = workingProfile.name,
                            toCountryCode = exitIp?.countryCode.orEmpty()
                        )
                    )

                    val refreshedProfile = repository.getProfile(workingProfile.id) ?: workingProfile
                    val payload = proxyManager.buildRuntimePayload(refreshedProfile, exitIp, localPort)
                    val configFile = GeckoConfigBuilder.writeConfigFile(
                        filesDir = platform.filesDir,
                        profile = refreshedProfile,
                        payload = payload,
                        profileDir = profileDir,
                        physicalWidthPx = platform.resolveHostPhysicalWidthPx()
                    )

                    repository.markProfileOpened(refreshedProfile.id)

                    val now = clock()
                    lastLaunchStartedAtMs = now
                    val workspaceCountAfterLaunch: Int
                    synchronized(workspaceLock) {
                        activeSlotLaunchSeq = mySeq
                        _slots.value = listOf(
                            BrowserSlotState(
                                slotIndex = 0,
                                profileId = refreshedProfile.id,
                                profileName = refreshedProfile.name,
                                localPort = localPort
                            )
                        )
                        upsertActiveWorkspaceEntryLocked(
                            profile = refreshedProfile,
                            localPort = localPort,
                            exitIp = exitIp,
                            nowMs = now
                        )
                        workspaceCountAfterLaunch = _workspace.value.size
                    }
                    phase3StateCommitted = true

                    val clearCookieOnThisLaunch =
                        effectiveLaunchMode == ContainerLaunchMode.COLD_OPEN && prefs.clearCookieOnLaunch
                    val normalizedCookies = if (!clearCookieOnThisLaunch && refreshedProfile.savedCookiesJson.isNotBlank()) {
                        val parsed = RoxyUtils.detectAndNormalizeCookies(
                            refreshedProfile.savedCookiesJson,
                            refreshedProfile.platformLoginUrl.ifBlank { refreshedProfile.startUrl }
                        )
                        if (parsed.count > 0) parsed.normalizedJson else refreshedProfile.savedCookiesJson
                    } else ""
                    val startupCookiesToImport = if (
                        profileDataStore.shouldImportCookiesOnLaunch(
                            normalizedCookiesJson = normalizedCookies,
                            clearCookieOnLaunch = clearCookieOnThisLaunch,
                            geckoProfileDir = profileDir
                        )
                    ) normalizedCookies else ""

                    val launchSpec = BrowserLaunchSpec(
                        profile = refreshedProfile,
                        payload = payload,
                        configFile = configFile,
                        profileDir = profileDir,
                        startupCookiesToImport = startupCookiesToImport,
                        overrideUrl = overrideUrl,
                        controlPort = controlPort,
                        controlToken = proxyManager.controlToken,
                        exitIp = exitIp,
                        globalBookmarksJson = json.encodeToString(repository.globalBookmarks.value),
                        customBookmarksJson = json.encodeToString(refreshedProfile.customBookmarks),
                        payloadJson = json.encodeToString(payload),
                        isWorkspaceResume = effectiveLaunchMode == ContainerLaunchMode.WORKSPACE_RESUME,
                        workspaceCount = workspaceCountAfterLaunch,
                        launchSeq = mySeq
                    )
                    // Start/refresh foreground proxy service AFTER target tunnel is active and any
                    // prior tunnel was stopped in Phase 2, so the notification immediately reflects
                    // the live active tunnel count instead of flashing "0 个隧道".
                    proxyServiceRequested.set(true)
                    platform.ensureProxyServiceStarted()
                    platform.startBrowser0Activity(callerContext, launchSpec)

                    onProgress?.invoke(
                        SwitchProgressState(
                            step = SwitchStep.COMPLETED,
                            fromProfileId = fromId,
                            fromProfileName = fromName,
                            fromCountryCode = fromCc,
                            toProfileId = refreshedProfile.id,
                            toProfileName = refreshedProfile.name,
                            toCountryCode = exitIp?.countryCode.orEmpty()
                        )
                    )
                    0
                } catch (t: Throwable) {
                    // Transactional rollback: NEVER leak target B's tunnel or leave phantom ACTIVE slot/workspace!
                    proxyManager.stopTunnel(latestInputProfile.id)
                    if (phase3StateCommitted) {
                        synchronized(workspaceLock) {
                            if (_slots.value.any { it.profileId == latestInputProfile.id }) {
                                activeSlotLaunchSeq = 0L
                            }
                            _slots.value = _slots.value.map { slot ->
                                if (slot.profileId == latestInputProfile.id) BrowserSlotState(slot.slotIndex) else slot
                            }
                            _workspace.value = if (existingWorkspaceB != null) {
                                val restoredB = if (existingWorkspaceB.state == WorkspaceContainerState.ACTIVE) {
                                    existingWorkspaceB.copy(
                                        state = WorkspaceContainerState.SUSPENDED,
                                        localPort = -1,
                                        suspendedAt = clock()
                                    )
                                } else {
                                    existingWorkspaceB
                                }
                                _workspace.value.filterNot { it.profileId == latestInputProfile.id } + restoredB
                            } else {
                                _workspace.value.filterNot { it.profileId == latestInputProfile.id }
                            }
                            lastLaunchStartedAtMs = 0L
                        }
                    }
                    if (!progressTerminalEmitted && t !is IpCollisionException) {
                        val errMsg = t.message ?: "启动容器失败"
                        onProgress?.invoke(
                            SwitchProgressState(
                                step = SwitchStep.FAILED,
                                fromProfileId = fromId,
                                fromProfileName = fromName,
                                fromCountryCode = fromCc,
                                toProfileId = latestInputProfile.id,
                                toProfileName = latestInputProfile.name,
                                toCountryCode = exitIp?.countryCode.orEmpty(),
                                message = errMsg,
                                error = errMsg
                            )
                        )
                    }
                    throw t
                }
            }
            }
        } finally {
            // Once the last pending launch unwinds (whether rolled back, superseded, or cancelled
            // while queued on launchMutex), stop ProxyEngineService and ProxyControlServer if idle
            // and reap any orphan Gecko children left behind if an active container closed during Phase 1.
            if (pendingLaunchOps.decrementAndGet() == 0) {
                if (launchMutex.tryLock()) {
                    val needOrphanCleanup = try {
                        stopIdleProxyEngineIfSafe()
                        !hasActiveSlotOrWorkspace() && !isBrowser0ProcessAlive() && hasAnyGeckoChildProcess()
                    } finally {
                        launchMutex.unlock()
                    }
                    if (needOrphanCleanup) {
                        schedulePostReleaseCleanup(launchSeq.get())
                    }
                } else {
                    // Contended on launchMutex (e.g. concurrent cleanup/close): dispatch a follow-up pass
                    // so stopIdleProxyEngineIfSafe() and orphan reaping can never be lost.
                    schedulePostReleaseCleanup(launchSeq.get())
                }
            }
        }
    }

    /**
     * Builds the full multi-container switcher list + proactive anti-association collision hints
     * served over `GET /containers?currentProfileId=<id>` and consumed by Stage 3 UI.
     */
    fun buildContainerListResponse(currentProfileId: String): ContainerListResponse {
        reconcileProcessState()
        val workspaceEntries = synchronized(workspaceLock) { _workspace.value.toList() }
        val allProfiles = repository.profiles.value
        val profileById = allProfiles.associateBy { it.id }
        val workspaceById = workspaceEntries.associateBy { it.profileId }

        val isolationReport = buildWorkspaceIsolationReport(workspaceEntries)

        val sortedWorkspaceEntries = workspaceEntries.sortedWith(
            compareBy<WorkspaceEntry> { if (it.state == WorkspaceContainerState.ACTIVE) 0 else 1 }
                .thenByDescending { it.lastActiveAt }
        )

        val workspaceItems = sortedWorkspaceEntries.map { entry ->
            val profile = profileById[entry.profileId]
            val (colLevel, colHint, colPeer) = classifyCollisionAgainstPeers(
                selfProfileId = entry.profileId,
                selfExitIp = entry.lockedExitIp,
                selfIsDirect = entry.isDirect,
                peers = workspaceEntries
            )
            val savedTabCount = getProfileTabCount(entry.profileId)
            ContainerSummaryItem(
                profileId = entry.profileId,
                profileName = profile?.name ?: entry.profileName,
                groupName = profile?.groupName.orEmpty(),
                platform = profile?.platform.orEmpty(),
                colorHex = profile?.colorHex ?: 0xFF3B82F6,
                workspaceState = entry.state,
                exitIp = entry.lockedExitIp,
                countryCode = entry.lockedCountryCode,
                city = entry.lockedCity,
                latencyMs = entry.lockedLatencyMs,
                proxyMode = profile?.proxyBinding?.mode
                    ?: if (entry.isDirect) ProxyBindingMode.DIRECT else ProxyBindingMode.MANUAL,
                canRotateIpWhenClosed = false,
                collisionLevel = colLevel,
                collisionHint = colHint,
                collidingWithProfileId = colPeer?.profileId,
                collidingWithProfileName = colPeer?.let { profileById[it.profileId]?.name ?: it.profileName },
                lastActiveAt = entry.lastActiveAt,
                tabCount = savedTabCount.coerceAtLeast(1)
            )
        }

        val closedProfiles = allProfiles
            .filter { it.id !in workspaceById }
            .sortedByDescending { maxOf(it.lastOpenedAt, it.updatedAt) }

        val quickOpenItems = closedProfiles.map { profile ->
            val lastExit = profile.proxyBinding.lastExitIp?.takeIf { it.isSuccess }
            val selfIp = lastExit?.ip?.trim().orEmpty()
            val selfIsDirect = profile.proxyBinding.mode == ProxyBindingMode.DIRECT
            val (colLevel, colHint, colPeer) = classifyCollisionAgainstPeers(
                selfProfileId = profile.id,
                selfExitIp = selfIp,
                selfIsDirect = selfIsDirect,
                peers = workspaceEntries
            )
            ContainerSummaryItem(
                profileId = profile.id,
                profileName = profile.name,
                groupName = profile.groupName,
                platform = profile.platform,
                colorHex = profile.colorHex,
                workspaceState = WorkspaceContainerState.CLOSED,
                exitIp = selfIp,
                countryCode = lastExit?.countryCode.orEmpty(),
                city = lastExit?.city.orEmpty(),
                latencyMs = lastExit?.latencyMs ?: -1L,
                proxyMode = profile.proxyBinding.mode,
                canRotateIpWhenClosed = proxyManager.canRotateProfileIp(profile),
                collisionLevel = colLevel,
                collisionHint = colHint,
                collidingWithProfileId = colPeer?.profileId,
                collidingWithProfileName = colPeer?.let { profileById[it.profileId]?.name ?: it.profileName },
                lastActiveAt = profile.lastOpenedAt,
                tabCount = getProfileTabCount(profile.id)
            )
        }

        // Trigger rate-limited, strictly read-only background prewarm for ONLY the top 3 most
        // recent SUSPENDED containers (never CLOSED containers, never mutating API pools/IPs).
        val topSuspendedProfiles = sortedWorkspaceEntries
            .asSequence()
            .filter { it.state == WorkspaceContainerState.SUSPENDED }
            .mapNotNull { profileById[it.profileId] }
            .take(ProxyManager.MAX_PREWARM_CONTAINERS)
            .toList()
        if (topSuspendedProfiles.isNotEmpty()) {
            proxyManager.prewarmSuspendedContainers(topSuspendedProfiles)
        }

        return ContainerListResponse(
            ok = true,
            currentProfileId = currentProfileId,
            workspaceCount = workspaceItems.size,
            workspaceContainers = workspaceItems,
            quickOpenContainers = quickOpenItems,
            isolationReport = isolationReport
        )
    }

    fun getWorkspaceIsolationReport(): WorkspaceIsolationReport {
        reconcileProcessState()
        val entries = synchronized(workspaceLock) { _workspace.value.toList() }
        return buildWorkspaceIsolationReport(entries)
    }

    private fun buildWorkspaceIsolationReport(entries: List<WorkspaceEntry>): WorkspaceIsolationReport {
        val exactIds = LinkedHashSet<String>()
        val cidr24Ids = LinkedHashSet<String>()
        val directIds = entries.filter { it.isDirect }.map { it.profileId }

        for (i in entries.indices) {
            val a = entries[i]
            val ipA = a.lockedExitIp.trim()
            if (ipA.isBlank()) continue
            for (j in i + 1 until entries.size) {
                val b = entries[j]
                if (a.isDirect && b.isDirect) continue
                val ipB = b.lockedExitIp.trim()
                if (ipB.isBlank()) continue
                if (ipA == ipB) {
                    exactIds.add(a.profileId)
                    exactIds.add(b.profileId)
                } else if (ProfileRepository.isSameIpv4Cidr24(ipA, ipB)) {
                    cidr24Ids.add(a.profileId)
                    cidr24Ids.add(b.profileId)
                }
            }
        }

        val multiDirectIds = if (directIds.size >= 2) directIds else emptyList()
        val level = when {
            exactIds.isNotEmpty() -> IpCollisionLevel.EXACT_IP
            cidr24Ids.isNotEmpty() -> IpCollisionLevel.SAME_CIDR24
            multiDirectIds.isNotEmpty() -> IpCollisionLevel.MULTI_DIRECT
            else -> IpCollisionLevel.NONE
        }

        return WorkspaceIsolationReport(
            workspaceCount = entries.size,
            activeProfileId = entries.firstOrNull { it.state == WorkspaceContainerState.ACTIVE }?.profileId,
            suspendedCount = entries.count { it.state == WorkspaceContainerState.SUSPENDED },
            hasExactIpCollision = exactIds.isNotEmpty(),
            sameCidr24ProfileIds = cidr24Ids.toList(),
            directWorkspaceProfileIds = multiDirectIds,
            level = level,
            summary = level.label
        )
    }

    private fun classifyCollisionAgainstPeers(
        selfProfileId: String,
        selfExitIp: String,
        selfIsDirect: Boolean,
        peers: List<WorkspaceEntry>
    ): Triple<IpCollisionLevel, String, WorkspaceEntry?> {
        val cleanSelfIp = selfExitIp.trim()
        var cidrMatch: WorkspaceEntry? = null
        var directMatch: WorkspaceEntry? = null

        for (peer in peers) {
            if (peer.profileId == selfProfileId) continue
            if (peer.state != WorkspaceContainerState.ACTIVE && peer.state != WorkspaceContainerState.SUSPENDED) continue

            if (selfIsDirect && peer.isDirect) {
                if (directMatch == null) directMatch = peer
                continue
            }

            val peerIp = peer.lockedExitIp.trim()
            if (cleanSelfIp.isNotBlank() && peerIp.isNotBlank()) {
                if (cleanSelfIp == peerIp) {
                    return Triple(IpCollisionLevel.EXACT_IP, IpCollisionLevel.EXACT_IP.label, peer)
                }
                if (cidrMatch == null && ProfileRepository.isSameIpv4Cidr24(cleanSelfIp, peerIp)) {
                    cidrMatch = peer
                }
            }
        }

        if (cidrMatch != null) {
            return Triple(IpCollisionLevel.SAME_CIDR24, IpCollisionLevel.SAME_CIDR24.label, cidrMatch)
        }
        if (directMatch != null) {
            return Triple(IpCollisionLevel.MULTI_DIRECT, IpCollisionLevel.MULTI_DIRECT.label, directMatch)
        }
        return Triple(IpCollisionLevel.NONE, "", null)
    }

    private fun findWorkspaceExactIpCollision(
        targetProfile: BrowserProfile,
        targetExitIp: String,
        targetCountryCode: String,
        excludeProfileId: String?
    ): IpCollisionConflict? {
        val cleanTargetIp = targetExitIp.trim()
        if (cleanTargetIp.isBlank()) return null
        val targetIsDirect = targetProfile.proxyBinding.mode == ProxyBindingMode.DIRECT
        val entries = synchronized(workspaceLock) { _workspace.value.toList() }

        for (entry in entries) {
            if (entry.profileId == targetProfile.id) continue
            if (!excludeProfileId.isNullOrBlank() && entry.profileId == excludeProfileId) continue
            if (entry.state != WorkspaceContainerState.ACTIVE && entry.state != WorkspaceContainerState.SUSPENDED) continue
            // Multi-DIRECT is a non-blocking amber warning, NOT an exact-IP hard block
            if (targetIsDirect && entry.isDirect) continue

            val peerIp = entry.lockedExitIp.trim()
            if (peerIp.isNotBlank() && peerIp == cleanTargetIp) {
                val peerName = repository.getProfile(entry.profileId)?.name ?: entry.profileName
                val stateLabel = entry.state.label
                return IpCollisionConflict(
                    collisionIp = cleanTargetIp,
                    targetProfileId = targetProfile.id,
                    targetProfileName = targetProfile.name,
                    targetCountryCode = targetCountryCode,
                    conflictingProfileId = entry.profileId,
                    conflictingProfileName = peerName,
                    conflictingState = entry.state,
                    conflictingCountryCode = entry.lockedCountryCode,
                    message = "多开同IP强阻断：出口 $cleanTargetIp 与「$peerName」($stateLabel) 完全一致"
                )
            }
        }
        return null
    }

    private fun handleControlSwitchContainer(
        targetProfileId: String,
        forceCloseConflictId: String?
    ): ControlActionResponse {
        if (targetProfileId.isBlank()) {
            return ControlActionResponse(ok = false, profileId = targetProfileId, lastError = "未指定目标容器 ID")
        }
        val target = repository.getProfile(targetProfileId)
            ?: return ControlActionResponse(ok = false, profileId = targetProfileId, lastError = "目标容器不存在")

        val result = runBlocking {
            launchProfileInternal(
                callerContext = null,
                profile = target,
                forceCloseConflictProfileId = forceCloseConflictId
            )
        }
        return result.fold(
            onSuccess = { slotIdx ->
                if (slotIdx < 0) {
                    ControlActionResponse(
                        ok = false,
                        profileId = targetProfileId,
                        lastError = "切换请求已被新操作取代"
                    )
                } else {
                    ControlActionResponse(
                        ok = true,
                        profileId = targetProfileId,
                        message = "已切换至 ${target.name}"
                    )
                }
            },
            onFailure = { err ->
                val conflict = (err as? IpCollisionException)?.conflict
                ControlActionResponse(
                    ok = false,
                    profileId = targetProfileId,
                    conflict = conflict,
                    lastError = err.message ?: "切换容器失败"
                )
            }
        )
    }

    private suspend fun shutdownRunningBrowser0AndChildren(
        targetProfileId: String?,
        keepTabsForSuspend: Boolean
    ) {
        val closedSignal = CompletableDeferred<Unit>()
        val targetKey = targetProfileId?.takeIf { it.isNotBlank() }
        if (targetKey != null) {
            slotClosedSignals[targetKey] = closedSignal
        } else {
            slotClosedAnySignal.set(closedSignal)
        }

        try {
            platform.sendCloseSlotBroadcast(targetProfileId, keepTabsForSuspend)

            val pollMs = shutdownPollIntervalMs.coerceAtLeast(1L)
            val maxPolls = (gracefulShutdownTimeoutMs / pollMs).toInt().coerceAtLeast(1)
            // Wait up to gracefulShutdownTimeoutMs for :browser0 itself to flush tabs/cookies and exit,
            // waking IMMEDIATELY via closedSignal when /slot_closed arrives from BrowserActivity.
            for (i in 0 until maxPolls) {
                if (!isBrowser0ProcessAlive()) break
                val wokeBySignal = withTimeoutOrNull(pollMs) {
                    closedSignal.await()
                    true
                } == true
                if (wokeBySignal) {
                    // /slot_closed fires immediately before finishAndRemoveTask() + Process.killProcess(myPid()) in :browser0.
                    // Give up to 50 brief 10ms ticks (500ms max, 0ms if already dead) for clean task removal & process exit.
                    var settleTicks = 0
                    while (isBrowser0ProcessAlive() && settleTicks < 50) {
                        delay(10L)
                        settleTicks++
                    }
                    break
                }
            }

            reapLingeringGeckoChildren(onlyIfBrowser0Dead = false)
        } finally {
            if (targetKey != null) {
                slotClosedSignals.remove(targetKey, closedSignal)
            } else {
                slotClosedAnySignal.compareAndSet(closedSignal, null)
            }
        }
    }

    private suspend fun reapLingeringGeckoChildren(
        onlyIfBrowser0Dead: Boolean = false,
        expectedLaunchSeq: Long? = null
    ) {
        fun abortedByNewLaunch(): Boolean =
            expectedLaunchSeq != null &&
                (launchSeq.get() != expectedLaunchSeq || pendingLaunchOps.get() > 0 || hasActiveSlotOrWorkspace())

        val browser0Name = "${platform.packageName}:browser0"
        val pollMs = shutdownPollIntervalMs.coerceAtLeast(1L)

        if (abortedByNewLaunch()) return
        if (onlyIfBrowser0Dead && isBrowser0ProcessAlive()) return

        // Once :browser0 is dead, give at most one brief <=30ms beat ONLY if :gpu/:tab* are still
        // unbinding; immediately reap lingering cch+5 CEM helper processes (:crashhelper, :media, etc.).
        if (!isBrowser0ProcessAlive()) {
            val postBrowser0Children = listGeckoChildProcesses()
            val hasGpuOrTab = postBrowser0Children.any { proc ->
                proc.processName.contains(":gpu") || proc.processName.contains(":tab")
            }
            if (hasGpuOrTab) {
                delay(minOf(pollMs, 30L))
            }
        }

        if (abortedByNewLaunch()) return
        if (onlyIfBrowser0Dead && isBrowser0ProcessAlive()) return

        // Safety net: kill EVERY lingering Gecko child process (:browser*, :tab*, :gpu*, :rdd*, :crashhelper, etc.)
        val lingering = listGeckoChildProcesses().filterNot { onlyIfBrowser0Dead && it.processName == browser0Name }
        if (lingering.isNotEmpty()) {
            lingering.forEach { proc -> platform.killProcess(proc.pid) }
            val killPollMs = forceKillPollIntervalMs.coerceAtLeast(1L)
            val maxKillPolls = (forceKillVerifyTimeoutMs / killPollMs).toInt().coerceAtLeast(1)
            for (i in 0 until maxKillPolls) {
                if (abortedByNewLaunch() || (onlyIfBrowser0Dead && isBrowser0ProcessAlive())) return
                if (!hasAnyGeckoChildProcess()) break
                delay(killPollMs)
            }
            if (abortedByNewLaunch() || (onlyIfBrowser0Dead && isBrowser0ProcessAlive())) return
            // Final verification sweep if any child survived or respawned during first wave
            val survivors = listGeckoChildProcesses().filterNot { onlyIfBrowser0Dead && it.processName == browser0Name }
            if (survivors.isNotEmpty()) {
                survivors.forEach { proc -> platform.killProcess(proc.pid) }
                delay(killPollMs)
            }
        }
    }

    internal fun cleanSharedGeckoTempDir() {
        runCatching {
            val tempDir = File(platform.cacheDir, "gecko_temp")
            if (tempDir.isDirectory) {
                tempDir.listFiles()?.forEach { child ->
                    runCatching { child.deleteRecursively() }
                }
            }
        }
    }

    private fun updateWorkspaceLastActive(profileId: String) {
        val now = clock()
        synchronized(workspaceLock) {
            _workspace.value = _workspace.value.map { entry ->
                if (entry.profileId == profileId) {
                    entry.copy(lastActiveAt = now)
                } else entry
            }
        }
    }

    private fun transitionToSuspendedLocked(profileId: String) {
        val now = clock()
        autoDemotedFromActiveSeqs.remove(profileId)
        _workspace.value = _workspace.value.map { entry ->
            if (entry.profileId == profileId) {
                entry.copy(
                    state = WorkspaceContainerState.SUSPENDED,
                    localPort = -1,
                    suspendedAt = now
                )
            } else entry
        }
    }

    private fun upsertActiveWorkspaceEntryLocked(
        profile: BrowserProfile,
        localPort: Int,
        exitIp: ExitIpInfo?,
        nowMs: Long
    ) {
        autoDemotedFromActiveSeqs.clear()
        val existing = _workspace.value.find { it.profileId == profile.id }
        val verifiedExit = exitIp?.takeIf { it.isSuccess }
        val effectiveIp = verifiedExit?.ip?.trim().orEmpty()
            .ifBlank { existing?.lockedExitIp.orEmpty() }
        val effectiveCc = verifiedExit?.countryCode.orEmpty()
            .ifBlank { existing?.lockedCountryCode.orEmpty() }
        val effectiveCity = verifiedExit?.city.orEmpty()
            .ifBlank { existing?.lockedCity.orEmpty() }
        val effectiveLatency = verifiedExit?.latencyMs ?: existing?.lockedLatencyMs ?: -1L

        val activeEntry = WorkspaceEntry(
            profileId = profile.id,
            profileName = profile.name,
            state = WorkspaceContainerState.ACTIVE,
            slotIndex = 0,
            localPort = localPort,
            lockedExitIp = effectiveIp,
            lockedCountryCode = effectiveCc,
            lockedCity = effectiveCity,
            lockedLatencyMs = effectiveLatency,
            isDirect = profile.proxyBinding.mode == ProxyBindingMode.DIRECT,
            openedAt = existing?.openedAt ?: nowMs,
            lastActiveAt = nowMs,
            suspendedAt = 0L
        )

        val updatedList = _workspace.value
            .filterNot { it.profileId == profile.id }
            .map { entry ->
                if (entry.state == WorkspaceContainerState.ACTIVE) {
                    entry.copy(
                        state = WorkspaceContainerState.SUSPENDED,
                        localPort = -1,
                        suspendedAt = nowMs
                    )
                } else entry
            } + activeEntry
        _workspace.value = updatedList
    }

    private fun applyStartupCleanup(
        profileId: String,
        profileDir: File,
        profileDataStore: ProfileBrowserDataStore,
        prefs: WindowPreferences
    ) {
        if (prefs.clearCookieOnLaunch) {
            profileDataStore.clearCookieSyncState()
        }
        if (prefs.clearCacheOnLaunch) {
            File(platform.cacheDir, "$profileId/cache2").deleteRecursively()
            File(platform.cacheDir, "$profileId/startupCache").deleteRecursively()
            if (profileDir.exists()) {
                File(profileDir, "cache2").deleteRecursively()
                File(profileDir, "startupCache").deleteRecursively()
            }
        }
        if (!profileDir.exists()) return
        if (prefs.clearCookieOnLaunch) {
            listOf("cookies.sqlite", "cookies.sqlite-wal", "cookies.sqlite-shm").forEach {
                File(profileDir, it).delete()
            }
        }
        if (prefs.clearLocalStorageOnLaunch) {
            File(profileDir, "storage").deleteRecursively()
            listOf("webappsstore.sqlite", "webappsstore.sqlite-wal", "webappsstore.sqlite-shm").forEach {
                File(profileDir, it).delete()
            }
        }
    }
}
