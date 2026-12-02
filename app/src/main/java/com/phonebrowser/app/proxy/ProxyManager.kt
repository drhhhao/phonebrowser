package com.phonebrowser.app.proxy

import com.phonebrowser.app.data.model.AutoOrCustomMode
import com.phonebrowser.app.data.model.BookmarkItem
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.DeviceTemplates
import com.phonebrowser.app.data.model.DisplayLanguageMode
import com.phonebrowser.app.data.model.ExitIpInfo
import com.phonebrowser.app.data.model.GeoSpoofMode
import com.phonebrowser.app.data.model.ProxyBindingMode
import com.phonebrowser.app.data.model.ResolvedProxyEndpoint
import com.phonebrowser.app.data.model.RoxyUtils
import com.phonebrowser.app.data.model.RuntimePayloadForExtension
import com.phonebrowser.app.data.model.SessionRotationMode
import com.phonebrowser.app.data.model.WebRtcMode
import com.phonebrowser.app.data.model.generateSessionToken
import com.phonebrowser.app.data.storage.ProfileBrowserDataStore
import com.phonebrowser.app.data.storage.ProfileRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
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
class ProxyManager(private val repository: ProfileRepository) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    private data class ProfileTunnelSession(
        val profileId: String,
        @Volatile var profileName: String,
        @Volatile var slotIndex: Int,
        val server: LocalSocks5Server,
        @Volatile var exitIp: ExitIpInfo?,
        @Volatile var autoRotateJob: Job? = null,
        @Volatile var nextAutoRotateAt: Long = 0L
    )

    private val sessions = ConcurrentHashMap<String, ProfileTunnelSession>()
    private val rotateMutexes = ConcurrentHashMap<String, Mutex>()
    private val logsBuffer = mutableListOf<RotationLogEntry>()
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    val controlToken: String = UUID.randomUUID().toString().replace("-", "")
    private var controlServer: ProxyControlServer? = null

    private val _snapshot = MutableStateFlow(ProxyEngineSnapshot())
    val snapshot: StateFlow<ProxyEngineSnapshot> = _snapshot.asStateFlow()

    // Callback notified when a browser slot shuts down
    @Volatile
    var onSlotReleased: ((profileId: String, slotIndex: Int) -> Unit)? = null

    @Synchronized
    fun ensureControlServerStarted(): Int {
        controlServer?.let { if (it.port > 0) return it.port }
        val srv = ProxyControlServer(
            authToken = controlToken,
            onStatus = { pid -> buildControlStatus(pid, updatedPayload = null) },
            onRotate = { pid ->
                runBlocking {
                    rotateActiveProfileIp(pid)
                }
            },
            onSaveCookies = { pid, cookiesJson ->
                val p = repository.getProfile(pid) ?: return@ProxyControlServer false
                repository.saveProfile(p.copy(savedCookiesJson = cookiesJson))
                appendLog(p.name, "已保存浏览器 Cookie (${cookiesJson.length} 字符)")
                true
            },
            onSlotClosed = { pid, slot ->
                stopTunnel(pid)
                onSlotReleased?.invoke(pid, slot)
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
            }
        )
        val p = srv.start()
        controlServer = srv
        refreshSnapshot()
        startMetricsTicker()
        return p
    }

    private var tickerStarted = false
    private fun startMetricsTicker() {
        if (tickerStarted) return
        tickerStarted = true
        scope.launch {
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
     */
    suspend fun resolveEndpoint(
        profile: BrowserProfile,
        forceRotateDynamic: Boolean = false
    ): Result<ResolvedProxyEndpoint> {
        val b = profile.proxyBinding
        return when (b.mode) {
            ProxyBindingMode.DIRECT -> Result.success(
                ResolvedProxyEndpoint(isDirect = true, sourceLabel = "直连")
            )
            ProxyBindingMode.MANUAL -> {
                var effectiveUser = b.username
                var effectivePass = b.password
                if (forceRotateDynamic) {
                    if (b.refreshUrl.isNotBlank()) {
                        DynamicIpFetcher.triggerRefreshWebhook(b.refreshUrl)
                    } else if (ProxyParser.hasEmbeddedSessionToken(effectiveUser, effectivePass)) {
                        val (newU, newP, rotated) = ProxyParser.rotateEmbeddedSession(effectiveUser, effectivePass)
                        if (rotated) {
                            effectiveUser = newU
                            effectivePass = newP
                            repository.saveProfile(
                                profile.copy(proxyBinding = b.copy(username = newU, password = newP))
                            )
                        }
                    }
                }
                if (b.host.isBlank() || b.port !in 1..65535) {
                    Result.failure(IllegalStateException("手动代理 Host 或端口未填写"))
                } else {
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
            }
            ProxyBindingMode.POOL_NODE -> {
                var node = repository.getProxyNode(b.poolNodeId)
                    ?: return Result.failure(IllegalStateException("绑定的代理池节点不存在"))
                if (forceRotateDynamic) {
                    if (node.refreshUrl.isNotBlank()) {
                        DynamicIpFetcher.triggerRefreshWebhook(node.refreshUrl)
                    } else if (ProxyParser.hasEmbeddedSessionToken(node.username, node.password)) {
                        val (newU, newP, rotated) = ProxyParser.rotateEmbeddedSession(node.username, node.password)
                        if (rotated) {
                            node = node.copy(username = newU, password = newP)
                            repository.saveProxyNode(node)
                        }
                    }
                }
                Result.success(node.toEndpoint())
            }
            ProxyBindingMode.DYNAMIC_TEMPLATE -> {
                val tpl = repository.getDynamicTemplate(b.dynamicTemplateId)
                    ?: return Result.failure(IllegalStateException("绑定的动态住宅模板不存在"))
                val needNewSession = forceRotateDynamic || b.templateSessionMode == SessionRotationMode.PER_LAUNCH
                var effectiveBinding = b
                if (needNewSession) {
                    val newSession = generateSessionToken(10)
                    effectiveBinding = b.copy(templateSessionId = newSession)
                    repository.saveProfile(profile.copy(proxyBinding = effectiveBinding))
                }
                val ep = ProxyParser.buildFromDynamicTemplate(tpl, effectiveBinding, forceNewSession = false)
                if (!ep.isValid) {
                    Result.failure(IllegalStateException("动态住宅模板缺少主机地址或端口"))
                } else {
                    Result.success(ep)
                }
            }
            ProxyBindingMode.DYNAMIC_API_POOL -> {
                val pool = repository.getDynamicApiPool(b.dynamicApiPoolId)
                    ?: return Result.failure(IllegalStateException("绑定的动态 API 提取池不存在"))
                val cached = pool.lastFetchedEndpoint
                val now = System.currentTimeMillis()
                val cacheValid = !forceRotateDynamic &&
                    !b.autoRotateOnLaunch &&
                    cached != null &&
                    cached.isValid &&
                    (cached.expiresAt == 0L || cached.expiresAt > now + 10_000L)

                if (cacheValid) {
                    Result.success(cached!!)
                } else {
                    val fetched = DynamicIpFetcher.fetchFromApiPool(pool)
                    fetched.onSuccess { ep ->
                        repository.saveDynamicApiPool(
                            pool.copy(lastFetchedEndpoint = ep, lastFetchedAt = now, lastError = null)
                        )
                    }.onFailure { err ->
                        repository.saveDynamicApiPool(pool.copy(lastError = err.message))
                    }
                    fetched
                }
            }
        }
    }

    /**
     * Prepares and starts a per-profile local SOCKS5 proxy tunnel before launching GeckoView.
     * Also verifies exit IP to populate Timezone/Geo/Language auto-matching.
     */
    suspend fun prepareProfileTunnel(
        profile: BrowserProfile,
        slotIndex: Int
    ): Pair<Int, ExitIpInfo?> {
        ensureControlServerStarted()
        val existing = sessions[profile.id]
        if (existing != null && existing.server.localPort > 0) {
            existing.slotIndex = slotIndex
            existing.profileName = profile.name
            refreshSnapshot()
            return existing.server.localPort to existing.exitIp
        }

        val resolved = resolveEndpoint(profile, forceRotateDynamic = profile.proxyBinding.autoRotateOnLaunch)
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
            val info = ProxyChecker.checkEndpoint(endpoint, profile.proxyBinding.checkChannel)
            if (info.isSuccess) {
                repository.updateProfileExitIp(profile.id, info)
                appendLog(profile.name, "隧道就绪 :$localPort -> ${info.ip} (${info.countryCode} ${info.city}, ${info.latencyMs}ms)")
            } else {
                appendLog(profile.name, "出口IP检测失败: ${info.error}", isError = true)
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

    private fun scheduleAutoRotationIfNeeded(profile: BrowserProfile, session: ProfileTunnelSession) {
        session.autoRotateJob?.cancel()
        val intervalSec = profile.proxyBinding.autoRotateIntervalSec
        val isDynamicCapable = profile.proxyBinding.mode in setOf(
            ProxyBindingMode.DYNAMIC_API_POOL,
            ProxyBindingMode.DYNAMIC_TEMPLATE
        ) || profile.proxyBinding.refreshUrl.isNotBlank()

        if (intervalSec >= 30 && isDynamicCapable) {
            session.nextAutoRotateAt = System.currentTimeMillis() + intervalSec * 1000L
            session.autoRotateJob = scope.launch {
                while (isActive && sessions.containsKey(profile.id)) {
                    delay(intervalSec * 1000L)
                    if (!sessions.containsKey(profile.id)) break
                    rotateActiveProfileIp(profile.id)
                    session.nextAutoRotateAt = System.currentTimeMillis() + intervalSec * 1000L
                    refreshSnapshot()
                }
            }
        } else {
            session.nextAutoRotateAt = 0L
        }
    }

    /**
     * Hot-swaps the active dynamic IP for a running (or idle) profile without restarting the browser.
     */
    suspend fun rotateActiveProfileIp(profileId: String): ControlStatusResponse {
        val mutex = rotateMutexes.computeIfAbsent(profileId) { Mutex() }
        return mutex.withLock {
            val profile = repository.getProfile(profileId)
                ?: return@withLock ControlStatusResponse(ok = false, profileId = profileId, lastError = "环境不存在")

            val resolved = resolveEndpoint(profile, forceRotateDynamic = true)
            if (resolved.isFailure) {
                val err = resolved.exceptionOrNull()?.message ?: "提取动态 IP 失败"
                appendLog(profile.name, "切换动态 IP 失败: $err", isError = true)
                return@withLock buildControlStatus(profileId, updatedPayload = null).copy(ok = false, lastError = err)
            }

            val newEndpoint = resolved.getOrThrow()
            val session = sessions[profileId]
            session?.server?.swapUpstream(newEndpoint, dropExistingConnections = true)

            val exitIp = ProxyChecker.checkEndpoint(newEndpoint, profile.proxyBinding.checkChannel)
            if (exitIp.isSuccess) {
                session?.exitIp = exitIp
                repository.updateProfileExitIp(profileId, exitIp)
                appendLog(
                    profile.name,
                    "已热切换动态 IP -> ${exitIp.ip} (${exitIp.countryCode} ${exitIp.city}, ${exitIp.latencyMs}ms)"
                )
            } else {
                appendLog(profile.name, "新动态 IP 连通性检测失败: ${exitIp.error}", isError = true)
            }

            val latestProfile = repository.getProfile(profileId) ?: profile
            val localPort = session?.server?.localPort ?: -1
            val payload = buildRuntimePayload(latestProfile, exitIp.takeIf { it.isSuccess }, localPort)
            refreshSnapshot()

            buildControlStatus(profileId, updatedPayload = json.encodeToString(payload)).copy(
                ok = exitIp.isSuccess,
                lastError = exitIp.error
            )
        }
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
        sessions.keys.toList().forEach { stopTunnel(it) }
        controlServer?.stop()
        controlServer = null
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
            updatedPayloadJson = updatedPayload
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
}
