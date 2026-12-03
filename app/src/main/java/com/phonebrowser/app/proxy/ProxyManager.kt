package com.phonebrowser.app.proxy

import com.phonebrowser.app.data.model.AutoOrCustomMode
import com.phonebrowser.app.data.model.BookmarkItem
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.ContainerListResponse
import com.phonebrowser.app.data.model.ControlActionResponse
import com.phonebrowser.app.data.model.DeviceTemplates
import com.phonebrowser.app.data.model.DisplayLanguageMode
import com.phonebrowser.app.data.model.DynamicApiPool
import com.phonebrowser.app.data.model.ExitIpInfo
import com.phonebrowser.app.data.model.GeoSpoofMode
import com.phonebrowser.app.data.model.IpCheckChannel
import com.phonebrowser.app.data.model.ProfileProxyBinding
import com.phonebrowser.app.data.model.ProxyBindingMode
import com.phonebrowser.app.data.model.ProxyNode
import com.phonebrowser.app.data.model.ResolvedProxyEndpoint
import com.phonebrowser.app.data.model.RoxyUtils
import com.phonebrowser.app.data.model.RuntimePayloadForExtension
import com.phonebrowser.app.data.model.WebRtcMode
import com.phonebrowser.app.data.model.generateSessionToken
import com.phonebrowser.app.data.storage.ProfileBrowserDataStore
import com.phonebrowser.app.data.storage.ProfileRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

data class ActiveTunnelInfo(
    val profileId: String,
    val profileName: String,
    val slotIndex: Int,
    val traffic: TunnelTrafficSnapshot,
    val exitIp: ExitIpInfo?,
    val nextAutoRotateAt: Long
)

data class RotationLogEntry(
    val timeLabel: String,
    val profileName: String,
    val message: String,
    val isError: Boolean = false
)

data class ProxyEngineSnapshot(
    val controlPort: Int = -1,
    val activeTunnels: List<ActiveTunnelInfo> = emptyList(),
    val logs: List<RotationLogEntry> = emptyList()
)

/**
 * Central proxy & dynamic IP runtime coordinator living in the main app process.
 */
class ProxyManager internal constructor(
    private val repository: ProfileRepository,
    private val endpointChecker: suspend (ResolvedProxyEndpoint, IpCheckChannel) -> ExitIpInfo =
        { ep, ch -> ProxyChecker.checkEndpoint(ep, ch) },
    private val refreshWebhookTrigger: suspend (String) -> Result<String> =
        { url -> DynamicIpFetcher.triggerRefreshWebhook(url) },
    private val apiPoolFetcher: suspend (DynamicApiPool) -> Result<ResolvedProxyEndpoint> =
        { pool -> DynamicIpFetcher.fetchFromApiPool(pool) },
    private val webhookPostDelayMs: Long = 1_200L,
    private val webhookRetryDelayMs: Long = 1_800L,
    private val clock: () -> Long = System::currentTimeMillis,
    private val precheckCacheTtlMs: Long = DEFAULT_PRECHECK_CACHE_TTL_MS,
    private val prewarmMinIntervalMs: Long = DEFAULT_PREWARM_MIN_INTERVAL_MS
) {

    constructor(repository: ProfileRepository) : this(
        repository = repository,
        endpointChecker = { ep, ch -> ProxyChecker.checkEndpoint(ep, ch) },
        refreshWebhookTrigger = { url -> DynamicIpFetcher.triggerRefreshWebhook(url) },
        apiPoolFetcher = { pool -> DynamicIpFetcher.fetchFromApiPool(pool) },
        webhookPostDelayMs = 1_200L,
        webhookRetryDelayMs = 1_800L,
        clock = System::currentTimeMillis,
        precheckCacheTtlMs = DEFAULT_PRECHECK_CACHE_TTL_MS,
        prewarmMinIntervalMs = DEFAULT_PREWARM_MIN_INTERVAL_MS
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    private data class PrecheckCacheKey(
        val profileId: String,
        val endpointSignature: String,
        val checkChannel: IpCheckChannel,
        val networkEpoch: Long
    )

    private data class PrecheckCacheEntry(
        val exitIp: ExitIpInfo,
        val cachedAtMs: Long
    )

    private data class ProfileTunnelSession(
        val profileId: String,
        @Volatile var profileName: String,
        @Volatile var slotIndex: Int,
        val server: LocalSocks5Server,
        @Volatile var exitIp: ExitIpInfo?,
        @Volatile var autoRotateJob: Job? = null,
        @Volatile var nextAutoRotateAt: Long = 0L
    )

    private data class RotationCandidate(
        val endpoint: ResolvedProxyEndpoint,
        val expectedMode: ProxyBindingMode,
        val applyBindingPatch: (ProfileProxyBinding) -> ProfileProxyBinding,
        val usedWebhook: Boolean = false,
        val previousIp: String = "",
        val fetchedApiPool: DynamicApiPool? = null
    )

    private val sessions = ConcurrentHashMap<String, ProfileTunnelSession>()
    private val rotateMutexes = ConcurrentHashMap<String, Mutex>()
    private val networkEpoch = AtomicLong(1L)
    private val profileMutationGens = ConcurrentHashMap<String, AtomicLong>()
    private val precheckCache = ConcurrentHashMap<PrecheckCacheKey, PrecheckCacheEntry>()
    private val inFlightPrewarms = ConcurrentHashMap<PrecheckCacheKey, Deferred<ExitIpInfo?>>()
    private val lastPrewarmAttemptAtMs = ConcurrentHashMap<String, Long>()
    private val logsBuffer = mutableListOf<RotationLogEntry>()
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    val controlToken: String = UUID.randomUUID().toString().replace("-", "")
    @Volatile
    private var controlServer: ProxyControlServer? = null

    private val _snapshot = MutableStateFlow(ProxyEngineSnapshot())
    val snapshot: StateFlow<ProxyEngineSnapshot> = _snapshot.asStateFlow()

    init {
        repository.onProxyConfigMutated = { mutatedProfileId ->
            if (mutatedProfileId == null) {
                bumpNetworkEpoch()
            } else {
                invalidatePrecheckCache(mutatedProfileId)
            }
        }
    }

    /**
     * Increments [networkEpoch] and drops all short-TTL precheck cache entries + in-flight prewarms.
     * Invoked whenever network/VPN/chained-proxy prerequisites or shared proxy records change.
     */
    fun bumpNetworkEpoch(): Long {
        val next = networkEpoch.incrementAndGet()
        precheckCache.clear()
        lastPrewarmAttemptAtMs.clear()
        cancelAllPrewarms()
        return next
    }

    fun currentNetworkEpoch(): Long = networkEpoch.get()

    /**
     * Invalidates short-TTL precheck cache entries for [profileId] (or globally when null).
     */
    fun invalidatePrecheckCache(profileId: String? = null) {
        if (profileId.isNullOrBlank()) {
            bumpNetworkEpoch()
            return
        }
        profileMutationGens.computeIfAbsent(profileId) { AtomicLong(0L) }.incrementAndGet()
        precheckCache.keys.removeIf { it.profileId == profileId }
        lastPrewarmAttemptAtMs.remove(profileId)
        inFlightPrewarms.entries.forEach { (key, deferred) ->
            if (key.profileId == profileId) {
                if (inFlightPrewarms.remove(key, deferred)) {
                    deferred.cancel()
                }
            }
        }
    }

    private fun cancelAllPrewarms() {
        val snapshot = inFlightPrewarms.entries.toList()
        inFlightPrewarms.clear()
        snapshot.forEach { (_, deferred) -> deferred.cancel() }
    }

    private fun profileMutationGen(profileId: String): Long =
        profileMutationGens.computeIfAbsent(profileId) { AtomicLong(0L) }.get()

    private fun buildPrecheckCacheKey(
        profileId: String,
        endpoint: ResolvedProxyEndpoint,
        checkChannel: IpCheckChannel,
        epoch: Long
    ): PrecheckCacheKey = PrecheckCacheKey(
        profileId = profileId,
        endpointSignature = computeEndpointSignature(endpoint, UpstreamDialer.globalPreProxy),
        checkChannel = checkChannel,
        networkEpoch = epoch
    )

    private fun getFreshPrecheckCache(key: PrecheckCacheKey, nowMs: Long): ExitIpInfo? {
        if (precheckCacheTtlMs <= 0L) return null
        val entry = precheckCache[key] ?: return null
        val age = nowMs - entry.cachedAtMs
        if (age in 0L until precheckCacheTtlMs && entry.exitIp.isSuccess) {
            return entry.exitIp
        }
        precheckCache.remove(key, entry)
        return null
    }

    private fun storePrecheckCacheIfUnchanged(
        key: PrecheckCacheKey,
        expectedEpoch: Long,
        expectedProfileGen: Long,
        exitIp: ExitIpInfo
    ) {
        if (!exitIp.isSuccess || precheckCacheTtlMs <= 0L) return
        if (networkEpoch.get() != expectedEpoch) return
        if (profileMutationGen(key.profileId) != expectedProfileGen) return
        val now = clock()
        if (precheckCache.size > 32) {
            precheckCache.entries.removeIf { (_, v) -> (now - v.cachedAtMs) !in 0L until precheckCacheTtlMs }
        }
        precheckCache[key] = PrecheckCacheEntry(exitIp = exitIp, cachedAtMs = now)
    }

    private suspend fun awaitCoalescedPrewarm(
        key: PrecheckCacheKey,
        expectedEpoch: Long,
        expectedProfileGen: Long
    ): ExitIpInfo? {
        val inFlight = inFlightPrewarms[key] ?: return null
        val res = runCatching { inFlight.await() }.getOrNull() ?: return null
        if (!res.isSuccess) return null
        if (networkEpoch.get() != expectedEpoch) return null
        if (profileMutationGen(key.profileId) != expectedProfileGen) return null
        // Strictly require a fresh, un-invalidated cache entry under the current clock
        return getFreshPrecheckCache(key, clock())
    }

    /**
     * Strictly read-only endpoint resolution used ONLY by background prewarming.
     * NEVER mutates SQLite, NEVER triggers webhooks, NEVER generates sticky session tokens,
     * and NEVER fetches from a `DYNAMIC_API_POOL` (zero quota consumption).
     */
    internal fun resolveExistingEndpointReadOnly(profile: BrowserProfile): ResolvedProxyEndpoint? {
        val b = profile.proxyBinding
        return when (b.mode) {
            ProxyBindingMode.DIRECT -> ResolvedProxyEndpoint(isDirect = true, sourceLabel = "直连")
            ProxyBindingMode.MANUAL -> {
                if (b.host.isBlank() || b.port !in 1..65535) null
                else ResolvedProxyEndpoint(
                    protocol = b.protocol,
                    host = b.host.trim(),
                    port = b.port,
                    username = b.username,
                    password = b.password,
                    refreshUrl = b.refreshUrl,
                    isDirect = false,
                    sourceLabel = "手动:${b.host}:${b.port}"
                )
            }
            ProxyBindingMode.POOL_NODE -> {
                val node = repository.getProxyNode(b.poolNodeId) ?: return null
                val (effectiveUser, effectivePass) = resolveEffectivePoolCredentials(b, node)
                node.toEndpoint().copy(username = effectiveUser, password = effectivePass)
                    .takeIf { it.isValid }
            }
            ProxyBindingMode.DYNAMIC_TEMPLATE -> {
                if (b.templateSessionId.isBlank()) return null
                val tpl = repository.getDynamicTemplate(b.dynamicTemplateId) ?: return null
                ProxyParser.buildFromDynamicTemplate(
                    template = tpl,
                    binding = b,
                    forceNewSession = false,
                    lockSession = true
                ).takeIf { it.isValid }
            }
            ProxyBindingMode.DYNAMIC_API_POOL -> {
                val pool = repository.getDynamicApiPool(b.dynamicApiPoolId) ?: return null
                val pinnedMatchesPool = b.pinnedEndpointPoolId.isBlank() || b.pinnedEndpointPoolId == pool.id
                val pinned = if (pinnedMatchesPool) b.pinnedEndpoint else null
                val now = clock()
                if (pinned != null &&
                    pinned.isValid &&
                    (pinned.expiresAt == 0L || pinned.expiresAt > now + 10_000L)
                ) {
                    pinned
                } else {
                    null
                }
            }
        }
    }

    /**
     * Triggers rate-limited background exit-IP prechecks for up to [maxCount] recently-active
     * `SUSPENDED` workspace containers (strictly read-only: never touches `CLOSED` containers,
     * never rotates IPs, and never fetches from `DYNAMIC_API_POOL`).
     *
     * Returns the list of launched prewarm jobs (primarily useful for deterministic tests).
     */
    internal fun prewarmSuspendedContainers(
        suspendedProfiles: List<BrowserProfile>,
        maxCount: Int = MAX_PREWARM_CONTAINERS
    ): List<Deferred<ExitIpInfo?>> {
        if (suspendedProfiles.isEmpty() || maxCount <= 0 || precheckCacheTtlMs <= 0L) {
            return emptyList()
        }
        val launched = mutableListOf<Deferred<ExitIpInfo?>>()
        val now = clock()
        for (profile in suspendedProfiles.take(maxCount)) {
            val prevAttempt = lastPrewarmAttemptAtMs[profile.id]
            if (prevAttempt != null && (now - prevAttempt) in 0L until prewarmMinIntervalMs) {
                continue
            }
            val endpoint = resolveExistingEndpointReadOnly(profile) ?: continue
            if (!endpoint.isValid) continue

            val startEpoch = networkEpoch.get()
            val startGen = profileMutationGen(profile.id)
            val key = buildPrecheckCacheKey(profile.id, endpoint, profile.proxyBinding.checkChannel, startEpoch)
            if (getFreshPrecheckCache(key, now) != null) continue
            if (inFlightPrewarms.containsKey(key)) continue

            lastPrewarmAttemptAtMs[profile.id] = now
            lateinit var deferred: Deferred<ExitIpInfo?>
            deferred = scope.async(start = CoroutineStart.LAZY) {
                try {
                    val info = runCatching {
                        endpointChecker(endpoint, profile.proxyBinding.checkChannel)
                    }.getOrNull()
                    if (info != null && info.isSuccess) {
                        storePrecheckCacheIfUnchanged(key, startEpoch, startGen, info)
                        info
                    } else {
                        null
                    }
                } finally {
                    inFlightPrewarms.remove(key, deferred)
                }
            }
            if (inFlightPrewarms.putIfAbsent(key, deferred) == null) {
                deferred.start()
                launched.add(deferred)
            } else {
                deferred.cancel()
            }
        }
        return launched
    }

    // Callback notified when a browser slot shuts down
    @Volatile
    var onSlotReleased: ((profileId: String, slotIndex: Int) -> Unit)? = null

    @Volatile
    internal var onSlotReleasedWithSeq: ((profileId: String, slotIndex: Int, launchSeq: Long) -> Unit)? = null

    // Hard guard wired by BrowserSlotManager: returns true if profile is ACTIVE or SUSPENDED in workspace
    @Volatile
    var isProfileOpenInWorkspace: ((profileId: String) -> Boolean)? = null

    // Multi-container IPC callbacks wired by BrowserSlotManager
    @Volatile
    var onListContainers: ((currentProfileId: String) -> ContainerListResponse)? = null

    @Volatile
    var onWorkspaceClose: ((profileId: String) -> ControlActionResponse)? = null

    @Volatile
    var onSwitchContainer: ((targetProfileId: String, forceCloseConflictId: String?) -> ControlActionResponse)? = null

    @Volatile
    var getWorkspaceCount: (() -> Int)? = null

    fun canRotateProfileIp(profile: BrowserProfile): Boolean =
        canRotateProfileIp(profile, repository)

    fun hasActiveTunnel(profileId: String): Boolean = sessions.containsKey(profileId)

    fun activeTunnelCount(): Int = sessions.size

    @Synchronized
    fun ensureControlServerStarted(): Int {
        controlServer?.let { if (it.isRunning && it.port > 0) return it.port }
        val srv = ProxyControlServer(
            authToken = controlToken,
            onStatus = { pid -> buildControlStatus(pid, updatedPayload = null) },
            onRotate = { pid ->
                runBlocking {
                    rotateClosedProfileIp(pid)
                }
            },
            onSaveCookies = { pid, cookiesJson ->
                val p = repository.getProfile(pid) ?: return@ProxyControlServer false
                repository.saveProfile(p.copy(savedCookiesJson = cookiesJson))
                appendLog(p.name, "已保存浏览器 Cookie (${cookiesJson.length} 字符)")
                true
            },
            onSlotClosed = { pid, slot ->
                val handler = onSlotReleased
                if (handler != null) {
                    handler.invoke(pid, slot)
                } else {
                    stopTunnel(pid)
                }
            },
            onSlotClosedWithSeq = { pid, slot, launchSeq ->
                val seqHandler = onSlotReleasedWithSeq
                val legacyHandler = onSlotReleased
                when {
                    seqHandler != null -> seqHandler.invoke(pid, slot, launchSeq)
                    legacyHandler != null -> legacyHandler.invoke(pid, slot)
                    else -> stopTunnel(pid)
                }
            },
            onSaveBookmarks = { pid, bookmarksJson ->
                val p = repository.getProfile(pid) ?: return@ProxyControlServer false
                val parsed = runCatching {
                    json.decodeFromString<List<BookmarkItem>>(bookmarksJson)
                }.getOrNull() ?: return@ProxyControlServer false
                val normalized = ProfileBrowserDataStore.mergeBookmarks(parsed, emptyList())
                repository.saveProfile(p.copy(customBookmarks = normalized))
                appendLog(p.name, "已同步自定义书签 (${normalized.size} 条)")
                true
            },
            onListContainers = { currentId ->
                onListContainers?.invoke(currentId)
                    ?: ContainerListResponse(ok = false, currentProfileId = currentId, lastError = "容器工作台未就绪")
            },
            onWorkspaceClose = { pid ->
                onWorkspaceClose?.invoke(pid)
                    ?: ControlActionResponse(ok = false, profileId = pid, lastError = "容器工作台未就绪")
            },
            onSwitchContainer = { targetId, forceCloseConflictId ->
                onSwitchContainer?.invoke(targetId, forceCloseConflictId)
                    ?: ControlActionResponse(ok = false, profileId = targetId, lastError = "容器工作台未就绪")
            }
        )
        val p = srv.start()
        controlServer = srv
        refreshSnapshot()
        startMetricsTicker()
        return p
    }

    @Synchronized
    fun stopControlServerIfIdle(): Boolean {
        if (sessions.isNotEmpty()) return false
        val srv = controlServer ?: return false
        controlServer = null
        srv.stop()
        metricsTickerJob?.cancel()
        metricsTickerJob = null
        cancelAllPrewarms()
        refreshSnapshot()
        return true
    }

    private var metricsTickerJob: Job? = null
    private fun startMetricsTicker() {
        if (metricsTickerJob?.isActive == true) return
        metricsTickerJob = scope.launch {
            while (isActive) {
                delay(2000)
                if (sessions.isNotEmpty()) {
                    refreshSnapshot()
                }
            }
        }
    }

    /**
     * Resolves a profile's upstream proxy endpoint according to its binding mode.
     *
     * By default ([forceRotateDynamic] = false), launch/check resolution strictly preserves
     * sticky sessions, per-profile `POOL_NODE` overrides, and per-profile `DYNAMIC_API_POOL`
     * `pinnedEndpoint` values (ignoring legacy `autoRotateOnLaunch = true`) so closed-state
     * rotated IPs and suspended container IPs never mutate unexpectedly on launch.
     */
    suspend fun resolveEndpoint(
        profile: BrowserProfile,
        forceRotateDynamic: Boolean = false
    ): Result<ResolvedProxyEndpoint> {
        if (forceRotateDynamic) {
            invalidatePrecheckCache(profile.id)
        }
        val b = profile.proxyBinding
        return when (b.mode) {
            ProxyBindingMode.DIRECT -> Result.success(
                ResolvedProxyEndpoint(isDirect = true, sourceLabel = "直连")
            )
            ProxyBindingMode.MANUAL -> {
                if (b.host.isBlank() || b.port !in 1..65535) {
                    return Result.failure(IllegalStateException("手动代理 Host 或端口未填写"))
                }
                var effectiveUser = b.username
                var effectivePass = b.password
                if (forceRotateDynamic) {
                    if (b.refreshUrl.isNotBlank()) {
                        val hook = refreshWebhookTrigger(b.refreshUrl)
                        if (hook.isFailure) {
                            return Result.failure(
                                hook.exceptionOrNull() ?: IllegalStateException("换 IP Webhook 调用失败")
                            )
                        }
                    } else if (ProxyParser.hasEmbeddedSessionToken(effectiveUser, effectivePass)) {
                        val (newU, newP, rotated) = rotateEmbeddedSessionDistinct(effectiveUser, effectivePass)
                        if (rotated) {
                            effectiveUser = newU
                            effectivePass = newP
                            persistBindingPatchIfSaved(
                                profileId = profile.id,
                                expectedMode = ProxyBindingMode.MANUAL,
                                matches = { persisted ->
                                    persisted.host == b.host && persisted.port == b.port
                                }
                            ) { persisted ->
                                persisted.copy(username = newU, password = newP)
                            }
                        }
                    }
                }
                Result.success(
                    ResolvedProxyEndpoint(
                        protocol = b.protocol,
                        host = b.host.trim(),
                        port = b.port,
                        username = effectiveUser,
                        password = effectivePass,
                        refreshUrl = b.refreshUrl,
                        isDirect = false,
                        sourceLabel = "手动:${b.host}:${b.port}"
                    )
                )
            }
            ProxyBindingMode.POOL_NODE -> {
                val node = repository.getProxyNode(b.poolNodeId)
                    ?: return Result.failure(IllegalStateException("绑定的代理池节点不存在"))
                var (effectiveUser, effectivePass) = resolveEffectivePoolCredentials(b, node)
                if (forceRotateDynamic) {
                    if (node.refreshUrl.isNotBlank()) {
                        val hook = refreshWebhookTrigger(node.refreshUrl)
                        if (hook.isFailure) {
                            return Result.failure(
                                hook.exceptionOrNull() ?: IllegalStateException("换 IP Webhook 调用失败")
                            )
                        }
                    } else if (ProxyParser.hasEmbeddedSessionToken(effectiveUser, effectivePass)) {
                        val (newU, newP, rotated) = rotateEmbeddedSessionDistinct(
                            effectiveUser,
                            effectivePass,
                            avoidUser = node.username,
                            avoidPass = node.password
                        )
                        if (rotated) {
                            val overrideUser = if (ProxyParser.hasEmbeddedSessionToken(effectiveUser, "")) newU else ""
                            val overridePass = if (ProxyParser.hasEmbeddedSessionToken("", effectivePass)) newP else ""
                            effectiveUser = newU
                            effectivePass = newP
                            persistBindingPatchIfSaved(
                                profileId = profile.id,
                                expectedMode = ProxyBindingMode.POOL_NODE,
                                matches = { persisted -> persisted.poolNodeId == node.id }
                            ) { persisted ->
                                persisted.copy(
                                    poolSessionOverrideUser = overrideUser,
                                    poolSessionOverridePass = overridePass,
                                    poolSessionOverrideNodeId = node.id
                                )
                            }
                        }
                    }
                }
                Result.success(node.toEndpoint().copy(username = effectiveUser, password = effectivePass))
            }
            ProxyBindingMode.DYNAMIC_TEMPLATE -> {
                val tpl = repository.getDynamicTemplate(b.dynamicTemplateId)
                    ?: return Result.failure(IllegalStateException("绑定的动态住宅模板不存在"))
                val needNewSession = forceRotateDynamic || b.templateSessionId.isBlank()
                var effectiveBinding = b
                if (needNewSession) {
                    var newSession = generateSessionToken(10)
                    if (newSession == b.templateSessionId) {
                        newSession = generateSessionToken(10)
                    }
                    effectiveBinding = b.copy(templateSessionId = newSession)
                    persistBindingPatchIfSaved(
                        profileId = profile.id,
                        expectedMode = ProxyBindingMode.DYNAMIC_TEMPLATE,
                        matches = { persisted ->
                            persisted.dynamicTemplateId == b.dynamicTemplateId &&
                                (forceRotateDynamic || persisted.templateSessionId.isBlank())
                        }
                    ) { persisted ->
                        persisted.copy(templateSessionId = newSession)
                    }
                }
                val ep = ProxyParser.buildFromDynamicTemplate(
                    template = tpl,
                    binding = effectiveBinding,
                    forceNewSession = false,
                    lockSession = true
                )
                if (!ep.isValid) {
                    Result.failure(IllegalStateException("动态住宅模板缺少主机地址或端口"))
                } else {
                    Result.success(ep)
                }
            }
            ProxyBindingMode.DYNAMIC_API_POOL -> {
                val pool = repository.getDynamicApiPool(b.dynamicApiPoolId)
                    ?: return Result.failure(IllegalStateException("绑定的动态 API 提取池不存在"))
                val pinnedMatchesPool = b.pinnedEndpointPoolId.isBlank() || b.pinnedEndpointPoolId == pool.id
                val pinned = if (pinnedMatchesPool) b.pinnedEndpoint else null
                val now = clock()
                if (pinned != null &&
                    !forceRotateDynamic &&
                    pinned.isValid &&
                    (pinned.expiresAt == 0L || pinned.expiresAt > now + 10_000L)
                ) {
                    Result.success(pinned)
                } else {
                    val fetched = apiPoolFetcher(pool)
                    fetched.onSuccess { ep ->
                        // Patch ONLY already-persisted profiles bound to this pool; NEVER save unsaved editor drafts!
                        persistBindingPatchIfSaved(
                            profileId = profile.id,
                            expectedMode = ProxyBindingMode.DYNAMIC_API_POOL,
                            matches = { persisted -> persisted.dynamicApiPoolId == pool.id }
                        ) { persisted ->
                            persisted.copy(
                                pinnedEndpoint = ep,
                                pinnedEndpointPoolId = pool.id
                            )
                        }
                        // Record health metadata only; NEVER overwrite shared lastFetchedEndpoint for sibling profiles
                        repository.saveDynamicApiPool(
                            pool.copy(lastFetchedAt = now, lastError = null)
                        )
                    }.onFailure { err ->
                        repository.saveDynamicApiPool(pool.copy(lastError = err.message))
                    }
                    fetched
                }
            }
        }
    }

    private fun persistBindingPatchIfSaved(
        profileId: String,
        expectedMode: ProxyBindingMode,
        matches: (ProfileProxyBinding) -> Boolean = { true },
        patch: (ProfileProxyBinding) -> ProfileProxyBinding
    ) {
        val persisted = repository.getProfile(profileId) ?: return
        if (persisted.proxyBinding.mode != expectedMode) return
        if (!matches(persisted.proxyBinding)) return
        repository.saveProfile(
            persisted.copy(proxyBinding = patch(persisted.proxyBinding))
        )
    }

    /**
     * Prepares and starts a per-profile local SOCKS5 proxy tunnel before launching GeckoView.
     * Also verifies exit IP to populate Timezone/Geo/Language auto-matching.
     *
     * Does NOT auto-rotate on launch by default so closed-state rotated IPs and suspended
     * container sticky sessions remain locked and never trip `stopOpenOnIpChange`.
     * When [persistExitIp] is false, callers (such as [BrowserSlotManager]) defer writing
     * `lastExitIp` until startup IP/region/collision guards have all passed.
     */
    suspend fun prepareProfileTunnel(
        profile: BrowserProfile,
        slotIndex: Int,
        forceRotateDynamic: Boolean = false,
        persistExitIp: Boolean = true
    ): Pair<Int, ExitIpInfo?> {
        ensureControlServerStarted()
        val existing = sessions[profile.id]
        if (existing != null && existing.server.localPort > 0) {
            existing.slotIndex = slotIndex
            existing.profileName = profile.name
            refreshSnapshot()
            return existing.server.localPort to existing.exitIp
        }

        val resolved = resolveEndpoint(profile, forceRotateDynamic = forceRotateDynamic)
        val endpoint = resolved.getOrElse { err ->
            appendLog(profile.name, "代理初始化失败（Kill Switch 保护中）: ${err.message}", isError = true)
            ResolvedProxyEndpoint(isDirect = false, host = "", port = 0, sourceLabel = "未就绪")
        }

        val server = LocalSocks5Server(
            initialEndpoint = endpoint,
            killSwitchEnabled = profile.proxyBinding.killSwitch,
            blockLocalTargets = profile.fingerprint.portScanProtection,
            allowedLocalPorts = RoxyUtils.parsePortWhiteList(profile.fingerprint.portScanWhiteList)
        )
        val localPort = server.start()

        val exitInfo = if (endpoint.isValid) {
            val cacheEpoch = networkEpoch.get()
            val cacheGen = profileMutationGen(profile.id)
            val cacheKey = buildPrecheckCacheKey(profile.id, endpoint, profile.proxyBinding.checkChannel, cacheEpoch)
            val cached = if (!forceRotateDynamic) getFreshPrecheckCache(cacheKey, clock()) else null
            val info = if (cached != null) {
                appendLog(profile.name, "命中预检缓存 :$localPort -> ${cached.ip} (${cached.countryCode} ${cached.city})")
                cached
            } else {
                val coalesced = if (!forceRotateDynamic) {
                    awaitCoalescedPrewarm(cacheKey, cacheEpoch, cacheGen)
                } else null
                if (coalesced != null) {
                    appendLog(profile.name, "复用进行中预检 :$localPort -> ${coalesced.ip} (${coalesced.countryCode} ${coalesced.city})")
                    coalesced
                } else {
                    val checked = endpointChecker(endpoint, profile.proxyBinding.checkChannel)
                    if (checked.isSuccess) {
                        storePrecheckCacheIfUnchanged(cacheKey, cacheEpoch, cacheGen, checked)
                        appendLog(profile.name, "隧道就绪 :$localPort -> ${checked.ip} (${checked.countryCode} ${checked.city}, ${checked.latencyMs}ms)")
                    } else {
                        appendLog(profile.name, "出口IP检测失败: ${checked.error}", isError = true)
                    }
                    checked
                }
            }
            if (info.isSuccess && persistExitIp) {
                repository.updateProfileExitIp(profile.id, info)
            }
            info
        } else {
            null
        }

        val session = ProfileTunnelSession(
            profileId = profile.id,
            profileName = profile.name,
            slotIndex = slotIndex,
            server = server,
            exitIp = exitInfo
        )
        sessions[profile.id] = session
        scheduleAutoRotationIfNeeded(profile, session)
        refreshSnapshot()
        return localPort to exitInfo
    }

    /**
     * Runtime periodic IP rotation is intentionally disabled to prevent mid-session IP jumps
     * and risk-control bans. `autoRotateIntervalSec` is retained in the schema for compatibility.
     */
    @Suppress("UNUSED_PARAMETER")
    private fun scheduleAutoRotationIfNeeded(profile: BrowserProfile, session: ProfileTunnelSession) {
        session.autoRotateJob?.cancel()
        session.autoRotateJob = null
        session.nextAutoRotateAt = 0L
    }

    /**
     * Backward-compatible entry point delegating to [rotateClosedProfileIp].
     * Strictly rejects ACTIVE or SUSPENDED containers.
     */
    suspend fun rotateActiveProfileIp(profileId: String): ControlStatusResponse =
        rotateClosedProfileIp(profileId)

    /**
     * Rotates the upstream dynamic IP for a strictly CLOSED container.
     *
     * Guarantees:
     * 1. Rejects any container that is ACTIVE or SUSPENDED in the workspace (or has a live tunnel).
     * 2. Rejects DIRECT and static proxy nodes cleanly instead of fake-succeeding.
     * 3. Never mutates shared `ProxyNode` records or sibling profiles' `DYNAMIC_API_POOL` endpoints.
     * 4. Verifies connectivity (and webhook IP change with 1 retry) BEFORE persisting to SQLite.
     */
    suspend fun rotateClosedProfileIp(profileId: String): ControlStatusResponse {
        val mutex = rotateMutexes.computeIfAbsent(profileId) { Mutex() }
        return mutex.withLock {
            val profile = repository.getProfile(profileId)
                ?: return@withLock ControlStatusResponse(ok = false, profileId = profileId, lastError = "环境不存在")

            // 1. Hard guard: strictly forbid IP rotation while container is ACTIVE or SUSPENDED
            val openInWorkspace = isProfileOpenInWorkspace?.invoke(profileId) ?: false
            if (openInWorkspace || sessions.containsKey(profileId)) {
                val err = "容器处于运行或挂起状态，IP 已锁定；请先关闭容器后再切换 IP"
                appendLog(profile.name, "已拦截换 IP：$err", isError = true)
                return@withLock buildControlStatus(profileId, updatedPayload = null).copy(
                    ok = false,
                    lastError = err
                )
            }

            // 2. Capability check: reject DIRECT and static proxy modes cleanly
            if (!canRotateProfileIp(profile)) {
                val err = when (profile.proxyBinding.mode) {
                    ProxyBindingMode.DIRECT -> "直连模式不支持一键换 IP"
                    ProxyBindingMode.MANUAL, ProxyBindingMode.POOL_NODE ->
                        "静态代理节点不支持一键换 IP，请在操作菜单中更换代理节点"
                    else -> "当前代理配置不支持一键换 IP"
                }
                appendLog(profile.name, "无法换 IP：$err", isError = true)
                return@withLock buildControlStatus(profileId, updatedPayload = null).copy(
                    ok = false,
                    lastError = err
                )
            }

            // 3. Build candidate rotated endpoint WITHOUT persisting credentials yet
            invalidatePrecheckCache(profileId)
            val candidateResult = buildClosedRotationCandidate(profile)
            if (candidateResult.isFailure) {
                val err = candidateResult.exceptionOrNull()?.message ?: "提取动态 IP 失败"
                appendLog(profile.name, "换 IP 失败: $err", isError = true)
                return@withLock buildControlStatus(profileId, updatedPayload = null).copy(
                    ok = false,
                    lastError = err
                )
            }
            val candidate = candidateResult.getOrThrow()

            // 4. Verify connectivity BEFORE persisting to SQLite
            if (candidate.usedWebhook && webhookPostDelayMs > 0L) {
                delay(webhookPostDelayMs)
            }
            var exitIp = endpointChecker(candidate.endpoint, profile.proxyBinding.checkChannel)

            val needWebhookRetry = candidate.usedWebhook && (
                !exitIp.isSuccess ||
                    (candidate.previousIp.isNotBlank() && exitIp.ip.trim() == candidate.previousIp.trim())
                )
            if (needWebhookRetry) {
                if (webhookRetryDelayMs > 0L) {
                    delay(webhookRetryDelayMs)
                }
                exitIp = endpointChecker(candidate.endpoint, profile.proxyBinding.checkChannel)
                if (exitIp.isSuccess &&
                    candidate.previousIp.isNotBlank() &&
                    exitIp.ip.trim() == candidate.previousIp.trim()
                ) {
                    val err = "换 IP 接口已调用，但出口 IP 仍为 ${exitIp.ip}（请稍后重试或检查节点冷却时间）"
                    appendLog(profile.name, err, isError = true)
                    refreshSnapshot()
                    return@withLock buildControlStatus(profileId, updatedPayload = null).copy(
                        ok = false,
                        exitIp = exitIp.ip,
                        countryCode = exitIp.countryCode,
                        city = exitIp.city,
                        lastError = err
                    )
                }
            }

            if (!exitIp.isSuccess) {
                val err = exitIp.error ?: "新动态 IP 连通性检测失败"
                appendLog(profile.name, "新动态 IP 检测失败（已保留原凭证）: $err", isError = true)
                refreshSnapshot()
                return@withLock buildControlStatus(profileId, updatedPayload = null).copy(
                    ok = false,
                    lastError = err
                )
            }

            // 5. Re-verify invariants before persisting (guards against mid-flight container open,
            //    profile deletion, or proxy-mode change while network verification was running!)
            val latestProfile = repository.getProfile(profileId)
            if (latestProfile == null) {
                val err = "环境已不存在，已放弃写入新 IP"
                appendLog(profile.name, err, isError = true)
                refreshSnapshot()
                return@withLock ControlStatusResponse(ok = false, profileId = profileId, lastError = err)
            }
            val openNow = isProfileOpenInWorkspace?.invoke(profileId) ?: false
            if (openNow || sessions.containsKey(profileId)) {
                val err = "检测期间容器已启动，已放弃切换 IP 以保持当前会话 IP 锁定"
                appendLog(latestProfile.name, err, isError = true)
                refreshSnapshot()
                return@withLock buildControlStatus(profileId, updatedPayload = null).copy(
                    ok = false,
                    lastError = err
                )
            }
            if (latestProfile.proxyBinding.mode != candidate.expectedMode) {
                val err = "检测期间代理模式已变更，已放弃写入旧模式凭证"
                appendLog(latestProfile.name, err, isError = true)
                refreshSnapshot()
                return@withLock buildControlStatus(profileId, updatedPayload = null).copy(
                    ok = false,
                    lastError = err
                )
            }

            val persistedProfile = latestProfile.copy(
                proxyBinding = candidate.applyBindingPatch(latestProfile.proxyBinding).copy(lastExitIp = exitIp)
            )
            repository.saveProfile(persistedProfile)
            invalidatePrecheckCache(profileId)
            candidate.fetchedApiPool?.let { pool ->
                val latestPool = repository.getDynamicApiPool(pool.id) ?: pool
                repository.saveDynamicApiPool(latestPool.copy(lastFetchedAt = clock(), lastError = null))
            }
            appendLog(
                persistedProfile.name,
                "已关闭态切换 IP -> ${exitIp.ip} (${exitIp.countryCode} ${exitIp.city}, ${exitIp.latencyMs}ms)"
            )

            val payload = buildRuntimePayload(persistedProfile, exitIp, -1)
            refreshSnapshot()

            buildControlStatus(profileId, updatedPayload = json.encodeToString(payload)).copy(
                ok = true,
                lastError = null
            )
        }
    }

    private suspend fun buildClosedRotationCandidate(profile: BrowserProfile): Result<RotationCandidate> {
        val b = profile.proxyBinding
        val previousIp = b.lastExitIp?.takeIf { it.isSuccess }?.ip?.trim().orEmpty()
        return when (b.mode) {
            ProxyBindingMode.DIRECT ->
                Result.failure(IllegalStateException("直连模式不支持一键换 IP"))

            ProxyBindingMode.MANUAL -> {
                if (b.host.isBlank() || b.port !in 1..65535) {
                    return Result.failure(IllegalStateException("手动代理 Host 或端口未填写"))
                }
                when {
                    b.refreshUrl.isNotBlank() -> {
                        val hook = refreshWebhookTrigger(b.refreshUrl)
                        if (hook.isFailure) {
                            return Result.failure(
                                hook.exceptionOrNull() ?: IllegalStateException("换 IP Webhook 调用失败")
                            )
                        }
                        val ep = ResolvedProxyEndpoint(
                            protocol = b.protocol,
                            host = b.host.trim(),
                            port = b.port,
                            username = b.username,
                            password = b.password,
                            refreshUrl = b.refreshUrl,
                            isDirect = false,
                            sourceLabel = "手动:${b.host}:${b.port}"
                        )
                        Result.success(
                            RotationCandidate(
                                endpoint = ep,
                                expectedMode = ProxyBindingMode.MANUAL,
                                applyBindingPatch = { latest -> latest },
                                usedWebhook = true,
                                previousIp = previousIp
                            )
                        )
                    }
                    ProxyParser.hasEmbeddedSessionToken(b.username, b.password) -> {
                        val (newU, newP, rotated) = rotateEmbeddedSessionDistinct(b.username, b.password)
                        if (!rotated) {
                            return Result.failure(IllegalStateException("未能生成新的动态会话凭证"))
                        }
                        val ep = ResolvedProxyEndpoint(
                            protocol = b.protocol,
                            host = b.host.trim(),
                            port = b.port,
                            username = newU,
                            password = newP,
                            refreshUrl = b.refreshUrl,
                            isDirect = false,
                            sourceLabel = "手动:${b.host}:${b.port}"
                        )
                        Result.success(
                            RotationCandidate(
                                endpoint = ep,
                                expectedMode = ProxyBindingMode.MANUAL,
                                applyBindingPatch = { latest -> latest.copy(username = newU, password = newP) }
                            )
                        )
                    }
                    else -> Result.failure(IllegalStateException("静态手动代理不支持一键换 IP"))
                }
            }

            ProxyBindingMode.POOL_NODE -> {
                val node = repository.getProxyNode(b.poolNodeId)
                    ?: return Result.failure(IllegalStateException("绑定的代理池节点不存在"))
                val (currentUser, currentPass) = resolveEffectivePoolCredentials(b, node)
                when {
                    node.refreshUrl.isNotBlank() -> {
                        val hook = refreshWebhookTrigger(node.refreshUrl)
                        if (hook.isFailure) {
                            return Result.failure(
                                hook.exceptionOrNull() ?: IllegalStateException("换 IP Webhook 调用失败")
                            )
                        }
                        val ep = node.toEndpoint().copy(username = currentUser, password = currentPass)
                        Result.success(
                            RotationCandidate(
                                endpoint = ep,
                                expectedMode = ProxyBindingMode.POOL_NODE,
                                applyBindingPatch = { latest -> latest },
                                usedWebhook = true,
                                previousIp = previousIp
                            )
                        )
                    }
                    ProxyParser.hasEmbeddedSessionToken(currentUser, currentPass) ||
                        ProxyParser.hasEmbeddedSessionToken(node.username, node.password) -> {
                        val seedUser = if (ProxyParser.hasEmbeddedSessionToken(currentUser, currentPass)) currentUser else node.username
                        val seedPass = if (ProxyParser.hasEmbeddedSessionToken(currentUser, currentPass)) currentPass else node.password
                        val (newU, newP, rotated) = rotateEmbeddedSessionDistinct(
                            seedUser,
                            seedPass,
                            avoidUser = node.username,
                            avoidPass = node.password
                        )
                        if (!rotated) {
                            return Result.failure(IllegalStateException("未能生成新的代理池会话凭证"))
                        }
                        val overrideUser = if (ProxyParser.hasEmbeddedSessionToken(seedUser, "")) newU else ""
                        val overridePass = if (ProxyParser.hasEmbeddedSessionToken("", seedPass)) newP else ""
                        val ep = node.toEndpoint().copy(username = newU, password = newP)
                        Result.success(
                            RotationCandidate(
                                endpoint = ep,
                                expectedMode = ProxyBindingMode.POOL_NODE,
                                applyBindingPatch = { latest ->
                                    latest.copy(
                                        poolSessionOverrideUser = overrideUser,
                                        poolSessionOverridePass = overridePass,
                                        poolSessionOverrideNodeId = node.id
                                    )
                                }
                            )
                        )
                    }
                    else -> Result.failure(IllegalStateException("静态代理池节点不支持一键换 IP"))
                }
            }

            ProxyBindingMode.DYNAMIC_TEMPLATE -> {
                val tpl = repository.getDynamicTemplate(b.dynamicTemplateId)
                    ?: return Result.failure(IllegalStateException("绑定的动态住宅模板不存在"))
                var newSession = generateSessionToken(10)
                if (newSession == b.templateSessionId) {
                    newSession = generateSessionToken(10)
                }
                val candidateBinding = b.copy(templateSessionId = newSession)
                val ep = ProxyParser.buildFromDynamicTemplate(
                    template = tpl,
                    binding = candidateBinding,
                    forceNewSession = false,
                    lockSession = true
                )
                if (!ep.isValid) {
                    Result.failure(IllegalStateException("动态住宅模板缺少主机地址或端口"))
                } else {
                    Result.success(
                        RotationCandidate(
                            endpoint = ep,
                            expectedMode = ProxyBindingMode.DYNAMIC_TEMPLATE,
                            applyBindingPatch = { latest -> latest.copy(templateSessionId = newSession) }
                        )
                    )
                }
            }

            ProxyBindingMode.DYNAMIC_API_POOL -> {
                val pool = repository.getDynamicApiPool(b.dynamicApiPoolId)
                    ?: return Result.failure(IllegalStateException("绑定的动态 API 提取池不存在"))
                val fetched = apiPoolFetcher(pool)
                if (fetched.isFailure) {
                    val err = fetched.exceptionOrNull() ?: IllegalStateException("提取动态 API 代理失败")
                    repository.saveDynamicApiPool(pool.copy(lastError = err.message))
                    return Result.failure(err)
                }
                val ep = fetched.getOrThrow()
                if (!ep.isValid) {
                    return Result.failure(IllegalStateException("API 返回的代理地址无效"))
                }
                Result.success(
                    RotationCandidate(
                        endpoint = ep,
                        expectedMode = ProxyBindingMode.DYNAMIC_API_POOL,
                        applyBindingPatch = { latest ->
                            latest.copy(
                                pinnedEndpoint = ep,
                                pinnedEndpointPoolId = pool.id
                            )
                        },
                        fetchedApiPool = pool
                    )
                )
            }
        }
    }

    private fun rotateEmbeddedSessionDistinct(
        username: String,
        password: String,
        avoidUser: String? = null,
        avoidPass: String? = null
    ): Triple<String, String, Boolean> {
        var last = ProxyParser.rotateEmbeddedSession(username, password)
        repeat(8) {
            if (last.third &&
                (last.first != username || last.second != password) &&
                (avoidUser == null || last.first != avoidUser || last.second != avoidPass)
            ) {
                return last
            }
            last = ProxyParser.rotateEmbeddedSession(username, password)
        }
        return last
    }

    fun stopTunnel(profileId: String) {
        val removed = sessions.remove(profileId) ?: return
        removed.autoRotateJob?.cancel()
        removed.server.stop()
        appendLog(removed.profileName, "已关闭独立代理端口 :${removed.server.localPort}")
        refreshSnapshot()
    }

    fun stopAllTunnelsExcept(keepProfileId: String?) {
        sessions.keys.toList()
            .filter { it != keepProfileId }
            .forEach { stopTunnel(it) }
    }

    fun stopAllTunnels() {
        cancelAllPrewarms()
        sessions.keys.toList().forEach { stopTunnel(it) }
        synchronized(this) {
            controlServer?.stop()
            controlServer = null
            metricsTickerJob?.cancel()
            metricsTickerJob = null
        }
        refreshSnapshot()
    }

    fun buildRuntimePayload(
        profile: BrowserProfile,
        exitIp: ExitIpInfo?,
        localPort: Int
    ): RuntimePayloadForExtension {
        val fp = profile.fingerprint
        val effectiveTz = when (fp.timezoneMode) {
            AutoOrCustomMode.FOLLOW_IP -> exitIp?.timezone?.takeIf { it.isNotBlank() } ?: fp.timezoneId
            AutoOrCustomMode.CUSTOM -> fp.timezoneId
        }
        val effectiveLangs = when (fp.languageMode) {
            AutoOrCustomMode.FOLLOW_IP -> {
                val cc = exitIp?.countryCode.orEmpty()
                if (cc.isNotBlank()) DeviceTemplates.languagesForCountry(cc) else fp.languages
            }
            AutoOrCustomMode.CUSTOM -> fp.languages.ifEmpty { listOf("en-US", "en") }
        }
        val (effectiveLat, effectiveLng) = when (fp.geoMode) {
            GeoSpoofMode.FOLLOW_IP -> {
                if (exitIp != null && exitIp.isSuccess && (exitIp.latitude != 0.0 || exitIp.longitude != 0.0)) {
                    DeviceTemplates.jitterCoordinates(exitIp.latitude, exitIp.longitude, fp.seed)
                } else {
                    fp.geoLatitude to fp.geoLongitude
                }
            }
            else -> fp.geoLatitude to fp.geoLongitude
        }
        val effectivePublicIp = when (fp.webRtcMode) {
            WebRtcMode.REPLACE -> fp.webRtcPublicIpOverride.ifBlank { exitIp?.ip.orEmpty() }
            else -> exitIp?.ip.orEmpty()
        }
        val rawEffectiveDisplayLanguage = when (fp.displayLanguageMode) {
            DisplayLanguageMode.FOLLOW_IP -> {
                val cc = exitIp?.countryCode.orEmpty()
                if (cc.isNotBlank()) DeviceTemplates.languagesForCountry(cc).firstOrNull().orEmpty()
                else effectiveLangs.firstOrNull().orEmpty().ifBlank { fp.displayLanguage }
            }
            DisplayLanguageMode.FOLLOW_LANGUAGE -> effectiveLangs.firstOrNull().orEmpty()
            DisplayLanguageMode.CUSTOM -> fp.displayLanguage.ifBlank { "en-US" }
        }
        val alignedLangs = com.phonebrowser.app.browser.GeckoConfigBuilder.alignLanguagesToGeckoLocales(
            effectiveLangs,
            rawEffectiveDisplayLanguage
        )
        val effectiveDisplayLanguage = alignedLangs.firstOrNull().orEmpty()

        return RuntimePayloadForExtension(
            profileId = profile.id,
            profileName = profile.name,
            fingerprint = fp,
            effectiveTimezone = effectiveTz,
            effectiveLanguages = alignedLangs,
            effectiveGeoLat = effectiveLat,
            effectiveGeoLng = effectiveLng,
            effectiveGeoAccuracy = fp.geoAccuracyMeters,
            effectivePublicIp = effectivePublicIp,
            localProxyPort = localPort,
            effectiveDisplayLanguage = effectiveDisplayLanguage,
            preferences = profile.preferences
        )
    }

    private fun buildControlStatus(profileId: String, updatedPayload: String?): ControlStatusResponse {
        val session = sessions[profileId]
        val profile = repository.getProfile(profileId)
        val exit = session?.exitIp ?: profile?.proxyBinding?.lastExitIp
        val traffic = session?.server?.snapshot()
        val liveWorkspaceCount = getWorkspaceCount?.invoke()
            ?.coerceAtLeast(if (session != null) 1 else 0)
            ?: if (session != null) 1 else 0
        return ControlStatusResponse(
            ok = true,
            profileId = profileId,
            localPort = traffic?.localPort ?: -1,
            upstreamDisplay = traffic?.upstreamDisplay ?: "未启动",
            exitIp = exit?.ip.orEmpty(),
            countryCode = exit?.countryCode.orEmpty(),
            city = exit?.city.orEmpty(),
            timezone = exit?.timezone.orEmpty(),
            isp = exit?.isp.orEmpty(),
            latencyMs = exit?.latencyMs ?: -1,
            txBytes = traffic?.txBytes ?: 0,
            rxBytes = traffic?.rxBytes ?: 0,
            activeConnections = traffic?.activeConnections ?: 0,
            killSwitch = traffic?.killSwitchEnabled ?: (profile?.proxyBinding?.killSwitch ?: true),
            lastError = traffic?.lastError ?: exit?.error,
            updatedPayloadJson = updatedPayload,
            workspaceCount = liveWorkspaceCount
        )
    }

    private fun appendLog(profileName: String, message: String, isError: Boolean = false) {
        synchronized(logsBuffer) {
            logsBuffer.add(
                0,
                RotationLogEntry(
                    timeLabel = timeFormat.format(Date()),
                    profileName = profileName,
                    message = message,
                    isError = isError
                )
            )
            if (logsBuffer.size > 80) {
                logsBuffer.removeAt(logsBuffer.lastIndex)
            }
        }
    }

    fun refreshSnapshot() {
        val tunnels = sessions.values.map { s ->
            ActiveTunnelInfo(
                profileId = s.profileId,
                profileName = s.profileName,
                slotIndex = s.slotIndex,
                traffic = s.server.snapshot(),
                exitIp = s.exitIp,
                nextAutoRotateAt = s.nextAutoRotateAt
            )
        }.sortedBy { it.slotIndex }
        val logsCopy = synchronized(logsBuffer) { logsBuffer.toList() }
        _snapshot.value = ProxyEngineSnapshot(
            controlPort = controlServer?.port ?: -1,
            activeTunnels = tunnels,
            logs = logsCopy
        )
    }

    companion object {
        const val DEFAULT_PRECHECK_CACHE_TTL_MS = 25_000L
        const val DEFAULT_PREWARM_MIN_INTERVAL_MS = 12_000L
        const val MAX_PREWARM_CONTAINERS = 3

        internal fun computeEndpointSignature(
            endpoint: ResolvedProxyEndpoint,
            preProxy: ResolvedProxyEndpoint?
        ): String {
            val prePart = preProxy?.takeIf { it.isValid && !it.isDirect }?.let {
                "${it.protocol.name}:${it.host.trim().lowercase()}:${it.port}:${it.username}:${it.password}"
            }.orEmpty()
            return if (endpoint.isDirect) {
                "DIRECT|pre=$prePart"
            } else {
                "${endpoint.protocol.name}|${endpoint.host.trim().lowercase()}|${endpoint.port}|" +
                    "${endpoint.username}|${endpoint.password}|${endpoint.refreshUrl}|pre=$prePart"
            }
        }

        internal fun resolveEffectivePoolCredentials(
            binding: ProfileProxyBinding,
            node: ProxyNode
        ): Pair<String, String> {
            val overrideMatchesNode = binding.poolSessionOverrideNodeId == node.id ||
                (binding.poolSessionOverrideNodeId.isBlank() &&
                    ProxyParser.hasEmbeddedSessionToken(node.username, node.password))
            val effectiveUser = if (overrideMatchesNode && binding.poolSessionOverrideUser.isNotBlank()) {
                binding.poolSessionOverrideUser
            } else {
                node.username
            }
            val effectivePass = if (overrideMatchesNode && binding.poolSessionOverridePass.isNotBlank()) {
                binding.poolSessionOverridePass
            } else {
                node.password
            }
            return effectiveUser to effectivePass
        }

        /**
         * Returns `true` iff [profile] has a dynamic-capable proxy binding that supports
         * closed-state one-tap IP rotation.
         *
         * - `DIRECT` -> `false`
         * - `DYNAMIC_TEMPLATE`, `DYNAMIC_API_POOL` -> `true`
         * - `MANUAL` -> `true` iff `refreshUrl` is non-blank or credentials embed a session token (`-sid-`, `-session-`, etc.)
         * - `POOL_NODE` -> `true` iff the bound pool node has `refreshUrl` or embeds a session token
         */
        fun canRotateProfileIp(
            profile: BrowserProfile,
            repository: ProfileRepository
        ): Boolean = canRotateProfileIp(profile) { nodeId -> repository.getProxyNode(nodeId) }

        fun canRotateProfileIp(
            profile: BrowserProfile,
            poolNodeLookup: (String?) -> ProxyNode?
        ): Boolean {
            val b = profile.proxyBinding
            return when (b.mode) {
                ProxyBindingMode.DIRECT -> false
                ProxyBindingMode.DYNAMIC_TEMPLATE,
                ProxyBindingMode.DYNAMIC_API_POOL -> true
                ProxyBindingMode.MANUAL ->
                    b.refreshUrl.isNotBlank() || ProxyParser.hasEmbeddedSessionToken(b.username, b.password)
                ProxyBindingMode.POOL_NODE -> {
                    val node = poolNodeLookup(b.poolNodeId) ?: return false
                    val (effUser, effPass) = resolveEffectivePoolCredentials(b, node)
                    node.refreshUrl.isNotBlank() ||
                        ProxyParser.hasEmbeddedSessionToken(node.username, node.password) ||
                        ProxyParser.hasEmbeddedSessionToken(effUser, effPass)
                }
            }
        }
    }
}
