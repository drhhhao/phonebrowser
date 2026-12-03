package com.phonebrowser.app.data.storage

import android.content.Context
import com.phonebrowser.app.browser.GeckoConfigBuilder
import com.phonebrowser.app.data.model.AppBackupBundle
import com.phonebrowser.app.data.model.BookmarkItem
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.DeviceTemplates
import com.phonebrowser.app.data.model.DynamicApiPool
import com.phonebrowser.app.data.model.DynamicProxyTemplate
import com.phonebrowser.app.data.model.ExitIpInfo
import com.phonebrowser.app.data.model.FingerprintConfig
import com.phonebrowser.app.data.model.HardwareFingerprintBucket
import com.phonebrowser.app.data.model.ProfileProxyBinding
import com.phonebrowser.app.data.model.ProxyBindingMode
import com.phonebrowser.app.data.model.ProxyNode
import com.phonebrowser.app.data.model.ProxyProtocol
import com.phonebrowser.app.data.model.SpoofMode
import com.phonebrowser.app.data.model.WebGlMetaMode
import com.phonebrowser.app.data.model.generateSessionToken
import com.phonebrowser.app.proxy.ProxyParser
import com.phonebrowser.app.proxy.UpstreamDialer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import kotlin.random.Random

internal interface ProfilePersistenceBackend {
    fun loadAllProfiles(): List<BrowserProfile>
    fun upsertProfile(profile: BrowserProfile)
    fun deleteProfile(id: String)

    fun loadAllProxyNodes(): List<ProxyNode>
    fun upsertProxyNode(node: ProxyNode)
    fun deleteProxyNode(id: String)

    fun loadAllDynamicTemplates(): List<DynamicProxyTemplate>
    fun upsertDynamicTemplate(template: DynamicProxyTemplate)
    fun deleteDynamicTemplate(id: String)

    fun loadAllDynamicApiPools(): List<DynamicApiPool>
    fun upsertDynamicApiPool(pool: DynamicApiPool)
    fun deleteDynamicApiPool(id: String)

    fun getBooleanSetting(key: String, defaultValue: Boolean): Boolean
    fun getStringSetting(key: String, defaultValue: String?): String?
    fun putPreProxySettings(enabled: Boolean, rawUrl: String)
    fun putGlobalBookmarksJson(rawJson: String)
}

private class SqliteProfilePersistenceBackend(appContext: Context) : ProfilePersistenceBackend {
    private val db = AppDatabaseHelper(appContext)
    private val prefs = appContext.getSharedPreferences("pb_global_settings", Context.MODE_PRIVATE)

    override fun loadAllProfiles(): List<BrowserProfile> = db.loadAllProfiles()
    override fun upsertProfile(profile: BrowserProfile) = db.upsertProfile(profile)
    override fun deleteProfile(id: String) = db.deleteProfile(id)

    override fun loadAllProxyNodes(): List<ProxyNode> = db.loadAllProxyNodes()
    override fun upsertProxyNode(node: ProxyNode) = db.upsertProxyNode(node)
    override fun deleteProxyNode(id: String) = db.deleteProxyNode(id)

    override fun loadAllDynamicTemplates(): List<DynamicProxyTemplate> = db.loadAllDynamicTemplates()
    override fun upsertDynamicTemplate(template: DynamicProxyTemplate) = db.upsertDynamicTemplate(template)
    override fun deleteDynamicTemplate(id: String) = db.deleteDynamicTemplate(id)

    override fun loadAllDynamicApiPools(): List<DynamicApiPool> = db.loadAllDynamicApiPools()
    override fun upsertDynamicApiPool(pool: DynamicApiPool) = db.upsertDynamicApiPool(pool)
    override fun deleteDynamicApiPool(id: String) = db.deleteDynamicApiPool(id)

    override fun getBooleanSetting(key: String, defaultValue: Boolean): Boolean =
        prefs.getBoolean(key, defaultValue)

    override fun getStringSetting(key: String, defaultValue: String?): String? =
        prefs.getString(key, defaultValue)

    override fun putPreProxySettings(enabled: Boolean, rawUrl: String) {
        prefs.edit()
            .putBoolean("pre_proxy_enabled", enabled)
            .putString("pre_proxy_url", rawUrl)
            .apply()
    }

    override fun putGlobalBookmarksJson(rawJson: String) {
        prefs.edit()
            .putString("global_bookmarks_json", rawJson)
            .apply()
    }
}

class ProfileRepository internal constructor(
    private val backend: ProfilePersistenceBackend,
    private val filesDir: File,
    private val cacheDir: File,
    seedDefaults: Boolean = false
) {

    constructor(appContext: Context) : this(
        backend = SqliteProfilePersistenceBackend(appContext),
        filesDir = appContext.filesDir,
        cacheDir = appContext.cacheDir,
        seedDefaults = true
    )

    val prettyJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val _profiles = MutableStateFlow<List<BrowserProfile>>(emptyList())
    val profiles: StateFlow<List<BrowserProfile>> = _profiles.asStateFlow()

    private val _proxyNodes = MutableStateFlow<List<ProxyNode>>(emptyList())
    val proxyNodes: StateFlow<List<ProxyNode>> = _proxyNodes.asStateFlow()

    private val _dynamicTemplates = MutableStateFlow<List<DynamicProxyTemplate>>(emptyList())
    val dynamicTemplates: StateFlow<List<DynamicProxyTemplate>> = _dynamicTemplates.asStateFlow()

    private val _dynamicApiPools = MutableStateFlow<List<DynamicApiPool>>(emptyList())
    val dynamicApiPools: StateFlow<List<DynamicApiPool>> = _dynamicApiPools.asStateFlow()

    private val _preProxyEnabled = MutableStateFlow(false)
    val preProxyEnabled: StateFlow<Boolean> = _preProxyEnabled.asStateFlow()
    private val _preProxyUrl = MutableStateFlow(DEFAULT_PRE_PROXY_URL)
    val preProxyUrl: StateFlow<String> = _preProxyUrl.asStateFlow()
    private val _globalBookmarks = MutableStateFlow<List<BookmarkItem>>(emptyList())
    val globalBookmarks: StateFlow<List<BookmarkItem>> = _globalBookmarks.asStateFlow()

    /**
     * Notified whenever pre-proxy settings, shared proxy nodes/templates/API pools, or a profile's
     * proxy binding configuration changes (`profileId == null` means global invalidation).
     */
    @Volatile
    var onProxyConfigMutated: ((profileId: String?) -> Unit)? = null

    init {
        loadPreProxySettings()
        loadGlobalBookmarks()
        reloadAll()
        if (seedDefaults) {
            ensureDefaultsSeeded()
        }
        upgradeLegacyAndroidProfiles()
    }

    /**
     * Automatically upgrades existing Android profiles created from legacy Chrome-UA templates,
     * older GeckoView versions (e.g. Firefox 136), non-frozen Android 13/14/15 Firefox UAs
     * (now caught by `isFirefoxNativeConsistent` requiring Mozilla's frozen `Android 10; Mobile;`
     * token), or legacy high-risk defaults (fake Battery API / synthetic sensors / mismatched
     * custom screen & GPU) while preserving seed, proxy, and cookies.
     */
    private fun upgradeLegacyAndroidProfiles() {
        val current = _profiles.value
        var changed = false
        for (p in current) {
            val fp = p.fingerprint
            if (fp.osType != com.phonebrowser.app.data.model.OsType.ANDROID) continue

            val needsEngineMigration = !DeviceTemplates.isFirefoxNativeConsistent(fp) &&
                (fp.userAgent.contains("Chrome/") ||
                    fp.userAgent.contains("Firefox/") ||
                    fp.clientHintsEnabled ||
                    fp.vendor.isNotEmpty() ||
                    !DeviceTemplates.isGeckoSupportedAndroidGpu(fp.webglRenderer))

            val hasLegacyRiskBundle = fp.batterySpoofEnabled &&
                fp.gyroscopeEnabled &&
                fp.accelerometerEnabled &&
                !fp.followDeviceScreen

            if (needsEngineMigration || hasLegacyRiskBundle || fp.batterySpoofEnabled) {
                val nextFp = if (needsEngineMigration || hasLegacyRiskBundle) {
                    DeviceTemplates.upgradeAndroidToFirefoxNative(fp)
                } else {
                    fp.copy(batterySpoofEnabled = false)
                }
                val upgraded = p.copy(
                    fingerprint = nextFp,
                    updatedAt = System.currentTimeMillis()
                )
                backend.upsertProfile(upgraded)
                changed = true
            }
        }
        if (changed) {
            _profiles.value = backend.loadAllProfiles()
        }
    }

    private fun loadPreProxySettings() {
        val enabled = backend.getBooleanSetting("pre_proxy_enabled", false)
        val raw = normalizePreProxyUrl(backend.getStringSetting("pre_proxy_url", null))
        _preProxyEnabled.value = enabled
        _preProxyUrl.value = raw
        syncPreProxyToDialer(enabled, raw)
    }

    fun updatePreProxySettings(enabled: Boolean, rawUrl: String) {
        val normalized = normalizePreProxyUrl(rawUrl)
        val changed = _preProxyEnabled.value != enabled || _preProxyUrl.value != normalized
        backend.putPreProxySettings(enabled, normalized)
        _preProxyEnabled.value = enabled
        _preProxyUrl.value = normalized
        syncPreProxyToDialer(enabled, normalized)
        if (changed) {
            onProxyConfigMutated?.invoke(null)
        }
    }

    private fun syncPreProxyToDialer(enabled: Boolean, rawUrl: String) {
        if (!enabled || rawUrl.isBlank()) {
            UpstreamDialer.globalPreProxy = null
            return
        }
        val parsed = ProxyParser.parseLine(rawUrl, ProxyProtocol.SOCKS5)
        UpstreamDialer.globalPreProxy = parsed?.toEndpoint()
    }

    private fun loadGlobalBookmarks() {
        val raw = backend.getStringSetting("global_bookmarks_json", null).orEmpty()
        val parsed = if (raw.isBlank()) {
            emptyList()
        } else {
            runCatching { prettyJson.decodeFromString<List<BookmarkItem>>(raw) }.getOrDefault(emptyList())
        }
        _globalBookmarks.value = ProfileBrowserDataStore.mergeBookmarks(parsed, emptyList())
    }

    fun saveGlobalBookmarks(bookmarks: List<BookmarkItem>) {
        val normalized = ProfileBrowserDataStore.mergeBookmarks(bookmarks, emptyList())
        backend.putGlobalBookmarksJson(prettyJson.encodeToString(normalized))
        _globalBookmarks.value = normalized
    }

    fun reloadAll() {
        _profiles.value = backend.loadAllProfiles()
        _proxyNodes.value = backend.loadAllProxyNodes()
        _dynamicTemplates.value = backend.loadAllDynamicTemplates()
        _dynamicApiPools.value = backend.loadAllDynamicApiPools()
    }

    private fun ensureDefaultsSeeded() {
        if (_dynamicTemplates.value.isEmpty()) {
            DeviceTemplates.builtInDynamicProxyTemplates.forEach { backend.upsertDynamicTemplate(it) }
            _dynamicTemplates.value = backend.loadAllDynamicTemplates()
        }
        if (_profiles.value.isEmpty()) {
            // Seed 2 starter demo profiles so the user immediately sees RoxyBrowser/AdsPower layout
            val tpl1 = DeviceTemplates.findById("firefox_native_pixel")
            val tpl2 = DeviceTemplates.findById("galaxy_s24_ultra")
            val p1 = BrowserProfile(
                name = "美区-TikTok-01",
                groupName = "社媒矩阵",
                platform = "TikTok",
                tags = listOf("主力", "原生一致"),
                startUrl = "https://browserleaks.com/ip",
                colorHex = 0xFF3B82F6,
                fingerprint = DeviceTemplates.applyTemplate(FingerprintConfig(), tpl1, regenerateSeed = true)
            )
            val p2 = BrowserProfile(
                name = "跨境-Amazon-02",
                groupName = "电商店铺",
                platform = "Amazon",
                tags = listOf("S24U", "防关联"),
                startUrl = "https://iphey.com",
                colorHex = 0xFF10B981,
                fingerprint = DeviceTemplates.applyTemplate(FingerprintConfig(), tpl2, regenerateSeed = true)
            )
            saveProfile(p1)
            saveProfile(p2)
        }
    }

    fun getProfile(id: String): BrowserProfile? = _profiles.value.find { it.id == id }

    fun saveProfile(profile: BrowserProfile) {
        val previous = getProfile(profile.id)
        val updated = profile.copy(updatedAt = System.currentTimeMillis())
        backend.upsertProfile(updated)
        _profiles.value = backend.loadAllProfiles()
        if (previous != null &&
            previous.proxyBinding.copy(lastExitIp = null) != updated.proxyBinding.copy(lastExitIp = null)
        ) {
            onProxyConfigMutated?.invoke(updated.id)
        }
    }

    fun updateProfileExitIp(profileId: String, exitIp: ExitIpInfo) {
        val existing = getProfile(profileId) ?: return
        val updated = existing.copy(
            proxyBinding = existing.proxyBinding.copy(lastExitIp = exitIp),
            updatedAt = System.currentTimeMillis()
        )
        backend.upsertProfile(updated)
        _profiles.value = backend.loadAllProfiles()
    }

    fun markProfileOpened(profileId: String) {
        val existing = getProfile(profileId) ?: return
        backend.upsertProfile(existing.copy(lastOpenedAt = System.currentTimeMillis()))
        _profiles.value = backend.loadAllProfiles()
    }

    fun allocateAntiCollisionFingerprint(
        targetGroupName: String,
        baseFingerprint: FingerprintConfig = FingerprintConfig(),
        physicalWidthPx: Int = GeckoConfigBuilder.DEFAULT_PHYSICAL_WIDTH_PX
    ): FingerprintConfig = allocateAntiCollisionFingerprint(
        existingProfiles = _profiles.value,
        targetGroupName = targetGroupName,
        baseFingerprint = baseFingerprint,
        physicalWidthPx = physicalWidthPx
    )

    fun cloneProfile(
        source: BrowserProfile,
        physicalWidthPx: Int = GeckoConfigBuilder.DEFAULT_PHYSICAL_WIDTH_PX
    ): BrowserProfile {
        val existing = _profiles.value
        val referenceProfiles = if (existing.any { it.id == source.id }) existing else existing + source
        val usedCredentials = HashSet<Pair<String, String>>()
        val usedSessions = HashSet<String>()
        referenceProfiles.forEach { seedUsedCredentials(it.proxyBinding, usedCredentials, usedSessions) }

        val isolatedBinding = isolateProxyBindingForNewProfile(
            templateBinding = source.proxyBinding,
            usedCredentials = usedCredentials,
            usedTemplateSessions = usedSessions
        )
        val allocatedFp = allocateAntiCollisionFingerprint(
            existingProfiles = referenceProfiles,
            targetGroupName = source.groupName,
            baseFingerprint = source.fingerprint,
            physicalWidthPx = physicalWidthPx
        )
        val now = System.currentTimeMillis()
        val cloned = source.copy(
            id = UUID.randomUUID().toString(),
            name = "${source.name}-副本",
            savedCookiesJson = "",
            proxyBinding = isolatedBinding,
            fingerprint = allocatedFp,
            createdAt = now,
            updatedAt = now,
            lastOpenedAt = 0L
        )
        saveProfile(cloned)
        return cloned
    }

    fun batchCreateProfiles(
        prefix: String,
        count: Int,
        groupName: String,
        platform: String,
        proxyBindingTemplate: ProfileProxyBinding,
        startUrl: String,
        physicalWidthPx: Int = GeckoConfigBuilder.DEFAULT_PHYSICAL_WIDTH_PX
    ): List<BrowserProfile> {
        val colors = listOf(0xFF3B82F6, 0xFF10B981, 0xFFF59E0B, 0xFF8B5CF6, 0xFFEC4899, 0xFF06B6D4)
        val created = mutableListOf<BrowserProfile>()
        val runningProfiles = _profiles.value.toMutableList()
        val usedCredentials = HashSet<Pair<String, String>>()
        val usedSessions = HashSet<String>()
        runningProfiles.forEach { seedUsedCredentials(it.proxyBinding, usedCredentials, usedSessions) }
        seedUsedCredentials(proxyBindingTemplate, usedCredentials, usedSessions)

        for (i in 1..count.coerceIn(1, 50)) {
            val isolatedBinding = isolateProxyBindingForNewProfile(
                templateBinding = proxyBindingTemplate,
                usedCredentials = usedCredentials,
                usedTemplateSessions = usedSessions
            )
            val allocatedFp = allocateAntiCollisionFingerprint(
                existingProfiles = runningProfiles,
                targetGroupName = groupName,
                baseFingerprint = FingerprintConfig(),
                physicalWidthPx = physicalWidthPx
            )
            val profile = BrowserProfile(
                name = "$prefix-${i.toString().padStart(2, '0')}",
                groupName = groupName,
                platform = platform,
                startUrl = startUrl,
                colorHex = colors[(i - 1) % colors.size],
                proxyBinding = isolatedBinding,
                fingerprint = allocatedFp
            )
            backend.upsertProfile(profile)
            created.add(profile)
            runningProfiles.add(profile)
        }
        _profiles.value = backend.loadAllProfiles()
        return created
    }

    private fun seedUsedCredentials(
        binding: ProfileProxyBinding,
        usedCredentials: MutableSet<Pair<String, String>>,
        usedTemplateSessions: MutableSet<String>
    ) {
        if (binding.templateSessionId.isNotBlank()) {
            usedTemplateSessions.add(binding.templateSessionId)
        }
        if (binding.username.isNotBlank() || binding.password.isNotBlank()) {
            usedCredentials.add(binding.username to binding.password)
        }
        if (binding.poolSessionOverrideUser.isNotBlank() || binding.poolSessionOverridePass.isNotBlank()) {
            usedCredentials.add(binding.poolSessionOverrideUser to binding.poolSessionOverridePass)
        }
        if (binding.mode == ProxyBindingMode.POOL_NODE) {
            val node = getProxyNode(binding.poolNodeId)
            if (node != null && (node.username.isNotBlank() || node.password.isNotBlank())) {
                usedCredentials.add(node.username to node.password)
            }
        }
    }

    private fun isolateProxyBindingForNewProfile(
        templateBinding: ProfileProxyBinding,
        usedCredentials: MutableSet<Pair<String, String>>,
        usedTemplateSessions: MutableSet<String>
    ): ProfileProxyBinding {
        var newTemplateSession = generateSessionToken()
        for (attempt in 0 until 12) {
            if (newTemplateSession !in usedTemplateSessions) break
            newTemplateSession = generateSessionToken()
        }
        usedTemplateSessions.add(newTemplateSession)

        val clearedBase = templateBinding.copy(
            templateSessionId = newTemplateSession,
            autoRotateOnLaunch = false,
            rotateOnLaunchEnabled = false,
            lastExitIp = null,
            poolSessionOverrideUser = "",
            poolSessionOverridePass = "",
            poolSessionOverrideNodeId = "",
            pinnedEndpoint = null,
            pinnedEndpointPoolId = ""
        )

        return when (templateBinding.mode) {
            ProxyBindingMode.MANUAL -> {
                if (ProxyParser.hasEmbeddedSessionToken(templateBinding.username, templateBinding.password)) {
                    val (newUser, newPass) = rotateUniqueEmbeddedCredentials(
                        templateBinding.username,
                        templateBinding.password,
                        usedCredentials
                    )
                    clearedBase.copy(username = newUser, password = newPass)
                } else {
                    clearedBase
                }
            }
            ProxyBindingMode.POOL_NODE -> {
                val node = getProxyNode(templateBinding.poolNodeId)
                if (node != null && ProxyParser.hasEmbeddedSessionToken(node.username, node.password)) {
                    val (newUser, newPass) = rotateUniqueEmbeddedCredentials(
                        node.username,
                        node.password,
                        usedCredentials
                    )
                    val overrideUser = if (ProxyParser.hasEmbeddedSessionToken(node.username, "")) newUser else ""
                    val overridePass = if (ProxyParser.hasEmbeddedSessionToken("", node.password)) newPass else ""
                    clearedBase.copy(
                        poolSessionOverrideUser = overrideUser,
                        poolSessionOverridePass = overridePass,
                        poolSessionOverrideNodeId = node.id
                    )
                } else {
                    clearedBase
                }
            }
            ProxyBindingMode.DIRECT,
            ProxyBindingMode.DYNAMIC_TEMPLATE,
            ProxyBindingMode.DYNAMIC_API_POOL -> clearedBase
        }
    }

    private fun rotateUniqueEmbeddedCredentials(
        baseUser: String,
        basePass: String,
        usedCredentials: MutableSet<Pair<String, String>>
    ): Pair<String, String> {
        var bestUser = baseUser
        var bestPass = basePass
        repeat(16) {
            val (u, p, rotated) = ProxyParser.rotateEmbeddedSession(baseUser, basePass)
            if (rotated) {
                bestUser = u
                bestPass = p
                if ((u to p) !in usedCredentials) {
                    usedCredentials.add(u to p)
                    return u to p
                }
            }
        }
        usedCredentials.add(bestUser to bestPass)
        return bestUser to bestPass
    }

    fun deleteProfile(id: String) {
        backend.deleteProfile(id)
        clearProfileStorageDir(id)
        ProfileBrowserDataStore.deleteAllForProfile(filesDir, id)
        _profiles.value = backend.loadAllProfiles()
        onProxyConfigMutated?.invoke(id)
    }

    fun getProfileGeckoDir(profileId: String): File {
        val dir = File(filesDir, "gecko_profiles/$profileId")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun clearProfileStorageDir(profileId: String) {
        val dir = File(filesDir, "gecko_profiles/$profileId")
        if (dir.exists()) dir.deleteRecursively()
        val cfg = File(filesDir, "gecko_configs/$profileId.yaml")
        if (cfg.exists()) cfg.delete()
        val profileCacheDir = File(cacheDir, profileId)
        if (profileCacheDir.exists()) profileCacheDir.deleteRecursively()
        ProfileBrowserDataStore.clearSessionArtifactsForProfile(filesDir, profileId)
    }

    fun clearAllBrowserCaches() {
        File(filesDir, "gecko_profiles").deleteRecursively()
        File(filesDir, "gecko_configs").deleteRecursively()
        cacheDir.listFiles()?.forEach { child ->
            if (child.isDirectory && child.name != "gecko_temp") {
                child.deleteRecursively()
            }
        }
        ProfileBrowserDataStore.clearAllSessionArtifacts(filesDir)
    }

    /**
     * Legacy name-valued collision map retained for backward UI compatibility.
     * Prefer [getIpCollisionByIdMap] for exact ID-keyed anti-association logic.
     */
    fun getIpCollisionMap(): Map<String, List<String>> {
        val grouped = _profiles.value
            .filter { it.proxyBinding.lastExitIp?.isSuccess == true }
            .groupBy { it.proxyBinding.lastExitIp!!.ip.trim() }
        return grouped
            .filter { it.key.isNotBlank() && it.value.size > 1 }
            .mapValues { entry -> entry.value.map { it.name } }
    }

    /**
     * Exact exit IP collision map keyed by IP -> list of colliding profile IDs.
     * Safe even when multiple profiles share identical display names.
     */
    fun getIpCollisionByIdMap(): Map<String, List<String>> =
        getIpCollisionByIdMap(_profiles.value)

    fun getSameCidr24ProfileIds(
        targetIp: String,
        excludeProfileId: String? = null,
        excludeExactIpMatch: Boolean = true
    ): List<String> = getSameCidr24ProfileIds(
        targetIp = targetIp,
        profiles = _profiles.value,
        excludeProfileId = excludeProfileId,
        excludeExactIpMatch = excludeExactIpMatch
    )

    fun getSameCidr24Groups(): Map<String, List<String>> =
        getSameCidr24Groups(_profiles.value)

    fun getMultiDirectProfileIds(): List<String> =
        getMultiDirectProfileIds(_profiles.value)

    // --- Proxy Nodes ---
    fun saveProxyNode(node: ProxyNode) {
        val previous = getProxyNode(node.id)
        backend.upsertProxyNode(node)
        _proxyNodes.value = backend.loadAllProxyNodes()
        if (previous == null || previous.copy(lastExitIp = null) != node.copy(lastExitIp = null)) {
            onProxyConfigMutated?.invoke(null)
        }
    }

    fun saveProxyNodes(nodes: List<ProxyNode>) {
        nodes.forEach { backend.upsertProxyNode(it) }
        _proxyNodes.value = backend.loadAllProxyNodes()
        if (nodes.isNotEmpty()) {
            onProxyConfigMutated?.invoke(null)
        }
    }

    fun deleteProxyNode(id: String) {
        backend.deleteProxyNode(id)
        _proxyNodes.value = backend.loadAllProxyNodes()
        onProxyConfigMutated?.invoke(null)
    }

    fun getProxyNode(id: String?): ProxyNode? = id?.let { target -> _proxyNodes.value.find { it.id == target } }

    // --- Dynamic Templates ---
    fun saveDynamicTemplate(template: DynamicProxyTemplate) {
        val previous = getDynamicTemplate(template.id)
        backend.upsertDynamicTemplate(template)
        _dynamicTemplates.value = backend.loadAllDynamicTemplates()
        if (previous != template) {
            onProxyConfigMutated?.invoke(null)
        }
    }

    fun deleteDynamicTemplate(id: String) {
        backend.deleteDynamicTemplate(id)
        _dynamicTemplates.value = backend.loadAllDynamicTemplates()
        onProxyConfigMutated?.invoke(null)
    }

    fun getDynamicTemplate(id: String?): DynamicProxyTemplate? =
        id?.let { target -> _dynamicTemplates.value.find { it.id == target } }

    // --- Dynamic API Pools ---
    fun saveDynamicApiPool(pool: DynamicApiPool) {
        val previous = getDynamicApiPool(pool.id)
        backend.upsertDynamicApiPool(pool)
        _dynamicApiPools.value = backend.loadAllDynamicApiPools()
        if (previous == null ||
            previous.copy(lastFetchedAt = 0L, lastError = null) != pool.copy(lastFetchedAt = 0L, lastError = null)
        ) {
            onProxyConfigMutated?.invoke(null)
        }
    }

    fun deleteDynamicApiPool(id: String) {
        backend.deleteDynamicApiPool(id)
        _dynamicApiPools.value = backend.loadAllDynamicApiPools()
        onProxyConfigMutated?.invoke(null)
    }

    fun getDynamicApiPool(id: String?): DynamicApiPool? =
        id?.let { target -> _dynamicApiPools.value.find { it.id == target } }

    // --- Full Backup & Restore ---
    fun exportBackupJson(): String {
        val bundle = AppBackupBundle(
            profiles = _profiles.value,
            proxyNodes = _proxyNodes.value,
            dynamicTemplates = _dynamicTemplates.value,
            dynamicApiPools = _dynamicApiPools.value,
            globalBookmarks = _globalBookmarks.value
        )
        return prettyJson.encodeToString(bundle)
    }

    fun importBackupJson(rawJson: String): Result<Int> = runCatching {
        val bundle = prettyJson.decodeFromString<AppBackupBundle>(rawJson)
        bundle.dynamicTemplates.forEach { backend.upsertDynamicTemplate(it) }
        bundle.dynamicApiPools.forEach { backend.upsertDynamicApiPool(it) }
        bundle.proxyNodes.forEach { backend.upsertProxyNode(it) }
        bundle.profiles.forEach { backend.upsertProfile(it) }
        if (bundle.globalBookmarks.isNotEmpty()) {
            saveGlobalBookmarks(
                ProfileBrowserDataStore.mergeBookmarks(_globalBookmarks.value, bundle.globalBookmarks)
            )
        }
        reloadAll()
        onProxyConfigMutated?.invoke(null)
        bundle.profiles.size + bundle.proxyNodes.size
    }

    companion object {
        const val DEFAULT_PRE_PROXY_URL = "socks5://127.0.0.1:7890"

        fun normalizePreProxyUrl(raw: String?): String {
            return raw?.trim()?.ifBlank { DEFAULT_PRE_PROXY_URL } ?: DEFAULT_PRE_PROXY_URL
        }

        fun computeHardwareBucket(
            fp: FingerprintConfig,
            physicalWidthPx: Int = GeckoConfigBuilder.DEFAULT_PHYSICAL_WIDTH_PX
        ): HardwareFingerprintBucket {
            return HardwareFingerprintBucket(
                dprBucket = GeckoConfigBuilder.deriveDevPixelsPerPx(fp, physicalWidthPx),
                cpuCores = GeckoConfigBuilder.deriveHardwareConcurrency(fp),
                audioSampleRate = GeckoConfigBuilder.deriveAudioSampleRate(fp),
                webglMsaaSamples = GeckoConfigBuilder.deriveWebGlMsaaSamples(fp)
            )
        }

        /**
         * Allocates a `(DeviceTemplate, seed)` combination occupying the least-used
         * `(DPR bucket, CPU cores, Audio sample rate, WebGL MSAA)` 4-tuple across
         * [existingProfiles] (prioritizing [targetGroupName] first, then global profiles,
         * then device model diversity) to maximize multi-container hardware separation.
         */
        fun allocateAntiCollisionFingerprint(
            existingProfiles: List<BrowserProfile>,
            targetGroupName: String,
            baseFingerprint: FingerprintConfig = FingerprintConfig(),
            physicalWidthPx: Int = GeckoConfigBuilder.DEFAULT_PHYSICAL_WIDTH_PX,
            random: Random = Random.Default
        ): FingerprintConfig {
            val androidTemplates = DeviceTemplates.allDevices.filter {
                DeviceTemplates.isAllowedInStrictMode(it)
            }
            if (androidTemplates.isEmpty()) {
                return DeviceTemplates.applyTemplate(
                    baseFingerprint,
                    DeviceTemplates.randomAndroidDevice(),
                    regenerateSeed = true
                )
            }

            val sameGroupProfiles = existingProfiles.filter { it.groupName == targetGroupName }
            val groupBucketCounts = HashMap<HardwareFingerprintBucket, Int>()
            val globalBucketCounts = HashMap<HardwareFingerprintBucket, Int>()
            val groupTemplateCounts = HashMap<String, Int>()
            val globalTemplateCounts = HashMap<String, Int>()
            val usedSeeds = HashSet<Long>(existingProfiles.size * 2)

            for (p in existingProfiles) {
                val bucket = computeHardwareBucket(p.fingerprint, physicalWidthPx)
                globalBucketCounts[bucket] = (globalBucketCounts[bucket] ?: 0) + 1
                globalTemplateCounts[p.fingerprint.templateId] =
                    (globalTemplateCounts[p.fingerprint.templateId] ?: 0) + 1
                usedSeeds.add(p.fingerprint.seed)
            }
            for (p in sameGroupProfiles) {
                val bucket = computeHardwareBucket(p.fingerprint, physicalWidthPx)
                groupBucketCounts[bucket] = (groupBucketCounts[bucket] ?: 0) + 1
                groupTemplateCounts[p.fingerprint.templateId] =
                    (groupTemplateCounts[p.fingerprint.templateId] ?: 0) + 1
            }

            val audioOptions = if (baseFingerprint.audioMode == SpoofMode.NOISE) listOf(44100, 48000) else listOf(0)
            val msaaOptions = if (baseFingerprint.webglImageMode == SpoofMode.NOISE &&
                baseFingerprint.webglMetadataMode != WebGlMetaMode.DISABLED
            ) listOf(2, 4) else listOf(4)

            val candidateBuckets = ArrayList<HardwareFingerprintBucket>()
            if (baseFingerprint.followDeviceScreen) {
                val dprOptions = GeckoConfigBuilder.deriveRealisticMobileDprBuckets(physicalWidthPx)
                    .ifEmpty { listOf("-1.0") }
                val cpuOptions = androidTemplates.map { it.cpuCores }.distinct().sorted()
                for (dpr in dprOptions) {
                    for (cpu in cpuOptions) {
                        for (audio in audioOptions) {
                            for (msaa in msaaOptions) {
                                candidateBuckets.add(HardwareFingerprintBucket(dpr, cpu, audio, msaa))
                            }
                        }
                    }
                }
            } else {
                // When followDeviceScreen is false, DeviceTemplates.applyTemplate sets BOTH
                // devicePixelRatio = template.dpr and hardwareConcurrency = template.cpuCores.
                val dprCpuPairs = androidTemplates
                    .map { tpl ->
                        val effDpr = if (tpl.dpr in 1.0..5.0) tpl.dpr.toString()
                        else GeckoConfigBuilder.deriveRealisticMobileDprBuckets(physicalWidthPx).firstOrNull() ?: "-1.0"
                        effDpr to tpl.cpuCores
                    }
                    .distinct()
                for ((dpr, cpu) in dprCpuPairs) {
                    for (audio in audioOptions) {
                        for (msaa in msaaOptions) {
                            candidateBuckets.add(HardwareFingerprintBucket(dpr, cpu, audio, msaa))
                        }
                    }
                }
            }

            // Pick the least-occupied 4-tuple bucket (same group first, then global, random tie-break)
            val shuffledBuckets = candidateBuckets.shuffled(random)
            val targetBucket = shuffledBuckets.minWith(
                compareBy<HardwareFingerprintBucket>(
                    { groupBucketCounts[it] ?: 0 },
                    { globalBucketCounts[it] ?: 0 }
                )
            )

            val eligibleTemplates = androidTemplates.filter { tpl ->
                tpl.cpuCores == targetBucket.cpuCores &&
                    (baseFingerprint.followDeviceScreen || tpl.dpr.toString() == targetBucket.dprBucket)
            }.ifEmpty {
                androidTemplates.filter { it.cpuCores == targetBucket.cpuCores }.ifEmpty { androidTemplates }
            }
            val chosenTemplate = eligibleTemplates.shuffled(random).minWith(
                compareBy(
                    { groupTemplateCounts[it.id] ?: 0 },
                    { globalTemplateCounts[it.id] ?: 0 }
                )
            )

            val appliedBase = DeviceTemplates.applyTemplate(baseFingerprint, chosenTemplate, regenerateSeed = false)

            // Search for a fresh unique seed that deterministically maps to targetBucket
            repeat(512) {
                val candidateSeed = random.nextLong(100_000_000L, Long.MAX_VALUE / 2)
                if (candidateSeed in usedSeeds) return@repeat
                val candidateFp = appliedBase.copy(seed = candidateSeed)
                if (computeHardwareBucket(candidateFp, physicalWidthPx) == targetBucket) {
                    return candidateFp
                }
            }

            // Defensive fallback: sample 64 candidates and choose the lowest-collision one
            var bestFp = appliedBase.copy(seed = random.nextLong(100_000_000L, Long.MAX_VALUE / 2))
            var bestScore = Long.MAX_VALUE
            repeat(64) {
                val tpl = androidTemplates[random.nextInt(androidTemplates.size)]
                val seed = random.nextLong(100_000_000L, Long.MAX_VALUE / 2)
                if (seed in usedSeeds) return@repeat
                val fp = DeviceTemplates.applyTemplate(baseFingerprint, tpl, regenerateSeed = false).copy(seed = seed)
                val b = computeHardwareBucket(fp, physicalWidthPx)
                val score = (groupBucketCounts[b] ?: 0) * 1_000_000L +
                    (globalBucketCounts[b] ?: 0) * 1_000L +
                    (groupTemplateCounts[tpl.id] ?: 0) * 10L +
                    (globalTemplateCounts[tpl.id] ?: 0)
                if (score < bestScore) {
                    bestScore = score
                    bestFp = fp
                }
            }
            return bestFp
        }

        /**
         * Extracts the IPv4 `/24` prefix (e.g. `"85.104.194"` for `"85.104.194.216"`).
         * Returns `null` for IPv6, hostnames, blank strings, or malformed IPv4 octets.
         */
        fun extractIpv4Cidr24Prefix(rawIp: String?): String? {
            val trimmed = rawIp?.trim().orEmpty()
            if (trimmed.isEmpty() || trimmed.contains(':')) return null
            val parts = trimmed.split('.')
            if (parts.size != 4) return null
            val octets = IntArray(4)
            for (i in 0 until 4) {
                val seg = parts[i]
                if (seg.isEmpty() || seg.length > 3 || (seg.length > 1 && seg[0] == '0') || !seg.all { it in '0'..'9' }) {
                    return null
                }
                val num = seg.toIntOrNull() ?: return null
                if (num !in 0..255) return null
                octets[i] = num
            }
            return "${octets[0]}.${octets[1]}.${octets[2]}"
        }

        /**
         * Returns `true` iff both [ipA] and [ipB] are valid IPv4 addresses belonging to the same `/24` C-segment.
         */
        fun isSameIpv4Cidr24(ipA: String?, ipB: String?): Boolean {
            val prefixA = extractIpv4Cidr24Prefix(ipA) ?: return false
            val prefixB = extractIpv4Cidr24Prefix(ipB) ?: return false
            return prefixA == prefixB
        }

        /**
         * Exact exit IP collision map keyed by IP -> list of colliding profile IDs.
         */
        fun getIpCollisionByIdMap(profiles: List<BrowserProfile>): Map<String, List<String>> {
            val grouped = profiles
                .filter { it.proxyBinding.lastExitIp?.isSuccess == true }
                .groupBy { it.proxyBinding.lastExitIp!!.ip.trim() }
            return grouped
                .filter { it.key.isNotBlank() && it.value.size > 1 }
                .mapValues { entry -> entry.value.map { it.id } }
        }

        /**
         * Returns profile IDs in [profiles] whose verified IPv4 exit IP shares the same `/24` C-segment
         * as [targetIp]. When [excludeExactIpMatch] is true, profiles with the exact same IP are excluded
         * so callers can distinguish non-blocking `/24` warnings from exact-IP hard blocks.
         */
        fun getSameCidr24ProfileIds(
            targetIp: String,
            profiles: List<BrowserProfile>,
            excludeProfileId: String? = null,
            excludeExactIpMatch: Boolean = true
        ): List<String> {
            val targetTrimmed = targetIp.trim()
            val targetPrefix = extractIpv4Cidr24Prefix(targetTrimmed) ?: return emptyList()
            return profiles.mapNotNull { profile ->
                if (excludeProfileId != null && profile.id == excludeProfileId) return@mapNotNull null
                val peerIp = profile.proxyBinding.lastExitIp?.takeIf { it.isSuccess }?.ip?.trim().orEmpty()
                if (peerIp.isBlank()) return@mapNotNull null
                if (excludeExactIpMatch && peerIp == targetTrimmed) return@mapNotNull null
                val peerPrefix = extractIpv4Cidr24Prefix(peerIp) ?: return@mapNotNull null
                if (peerPrefix == targetPrefix) profile.id else null
            }
        }

        /**
         * Groups profile IDs by IPv4 `/24` CIDR (e.g. `"85.104.194.0/24"`) for all subnets
         * occupied by at least 2 profiles.
         */
        fun getSameCidr24Groups(profiles: List<BrowserProfile>): Map<String, List<String>> {
            val grouped = profiles
                .mapNotNull { p ->
                    val ip = p.proxyBinding.lastExitIp?.takeIf { it.isSuccess }?.ip?.trim().orEmpty()
                    val prefix = extractIpv4Cidr24Prefix(ip) ?: return@mapNotNull null
                    "$prefix.0/24" to p.id
                }
                .groupBy({ it.first }, { it.second })
            return grouped.filter { it.value.size > 1 }
        }

        /**
         * Returns IDs of profiles configured as `DIRECT` when 2 or more profiles share direct host networking.
         */
        fun getMultiDirectProfileIds(profiles: List<BrowserProfile>): List<String> {
            val directIds = profiles
                .filter { it.proxyBinding.mode == ProxyBindingMode.DIRECT }
                .map { it.id }
            return if (directIds.size >= 2) directIds else emptyList()
        }
    }
}
