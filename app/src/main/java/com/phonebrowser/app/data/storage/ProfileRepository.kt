package com.phonebrowser.app.data.storage

import android.content.Context
import com.phonebrowser.app.data.model.AppBackupBundle
import com.phonebrowser.app.data.model.BookmarkItem
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.DeviceTemplates
import com.phonebrowser.app.data.model.DynamicApiPool
import com.phonebrowser.app.data.model.DynamicProxyTemplate
import com.phonebrowser.app.data.model.ExitIpInfo
import com.phonebrowser.app.data.model.FingerprintConfig
import com.phonebrowser.app.data.model.ProfileProxyBinding
import com.phonebrowser.app.data.model.ProxyNode
import com.phonebrowser.app.data.model.ProxyProtocol
import com.phonebrowser.app.data.model.ResolvedProxyEndpoint
import com.phonebrowser.app.data.model.generateSessionToken
import com.phonebrowser.app.proxy.UpstreamDialer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class ProfileRepository(private val appContext: Context) {

    private val db = AppDatabaseHelper(appContext)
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

    private val prefs = appContext.getSharedPreferences("pb_global_settings", Context.MODE_PRIVATE)
    private val _preProxyEnabled = MutableStateFlow(false)
    val preProxyEnabled: StateFlow<Boolean> = _preProxyEnabled.asStateFlow()
    private val _preProxyUrl = MutableStateFlow(DEFAULT_PRE_PROXY_URL)
    val preProxyUrl: StateFlow<String> = _preProxyUrl.asStateFlow()
    private val _globalBookmarks = MutableStateFlow<List<BookmarkItem>>(emptyList())
    val globalBookmarks: StateFlow<List<BookmarkItem>> = _globalBookmarks.asStateFlow()

    init {
        loadPreProxySettings()
        loadGlobalBookmarks()
        reloadAll()
        ensureDefaultsSeeded()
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
                db.upsertProfile(upgraded)
                changed = true
            }
        }
        if (changed) {
            _profiles.value = db.loadAllProfiles()
        }
    }

    private fun loadPreProxySettings() {
        val enabled = prefs.getBoolean("pre_proxy_enabled", false)
        val raw = normalizePreProxyUrl(prefs.getString("pre_proxy_url", null))
        _preProxyEnabled.value = enabled
        _preProxyUrl.value = raw
        syncPreProxyToDialer(enabled, raw)
    }

    fun updatePreProxySettings(enabled: Boolean, rawUrl: String) {
        val normalized = normalizePreProxyUrl(rawUrl)
        prefs.edit()
            .putBoolean("pre_proxy_enabled", enabled)
            .putString("pre_proxy_url", normalized)
            .apply()
        _preProxyEnabled.value = enabled
        _preProxyUrl.value = normalized
        syncPreProxyToDialer(enabled, normalized)
    }

    private fun syncPreProxyToDialer(enabled: Boolean, rawUrl: String) {
        if (!enabled || rawUrl.isBlank()) {
            UpstreamDialer.globalPreProxy = null
            return
        }
        val parsed = com.phonebrowser.app.proxy.ProxyParser.parseLine(rawUrl, ProxyProtocol.SOCKS5)
        UpstreamDialer.globalPreProxy = parsed?.toEndpoint()
    }

    private fun loadGlobalBookmarks() {
        val raw = prefs.getString("global_bookmarks_json", null).orEmpty()
        val parsed = if (raw.isBlank()) {
            emptyList()
        } else {
            runCatching { prettyJson.decodeFromString<List<BookmarkItem>>(raw) }.getOrDefault(emptyList())
        }
        _globalBookmarks.value = ProfileBrowserDataStore.mergeBookmarks(parsed, emptyList())
    }

    fun saveGlobalBookmarks(bookmarks: List<BookmarkItem>) {
        val normalized = ProfileBrowserDataStore.mergeBookmarks(bookmarks, emptyList())
        prefs.edit()
            .putString("global_bookmarks_json", prettyJson.encodeToString(normalized))
            .apply()
        _globalBookmarks.value = normalized
    }

    fun reloadAll() {
        _profiles.value = db.loadAllProfiles()
        _proxyNodes.value = db.loadAllProxyNodes()
        _dynamicTemplates.value = db.loadAllDynamicTemplates()
        _dynamicApiPools.value = db.loadAllDynamicApiPools()
    }

    private fun ensureDefaultsSeeded() {
        if (_dynamicTemplates.value.isEmpty()) {
            DeviceTemplates.builtInDynamicProxyTemplates.forEach { db.upsertDynamicTemplate(it) }
            _dynamicTemplates.value = db.loadAllDynamicTemplates()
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
        val updated = profile.copy(updatedAt = System.currentTimeMillis())
        db.upsertProfile(updated)
        _profiles.value = db.loadAllProfiles()
    }

    fun updateProfileExitIp(profileId: String, exitIp: ExitIpInfo) {
        val existing = getProfile(profileId) ?: return
        val updated = existing.copy(
            proxyBinding = existing.proxyBinding.copy(lastExitIp = exitIp),
            updatedAt = System.currentTimeMillis()
        )
        db.upsertProfile(updated)
        _profiles.value = db.loadAllProfiles()
    }

    fun markProfileOpened(profileId: String) {
        val existing = getProfile(profileId) ?: return
        db.upsertProfile(existing.copy(lastOpenedAt = System.currentTimeMillis()))
        _profiles.value = db.loadAllProfiles()
    }

    fun cloneProfile(source: BrowserProfile): BrowserProfile {
        val device = DeviceTemplates.randomAndroidDevice()
        val cloned = source.copy(
            id = UUID.randomUUID().toString(),
            name = "${source.name}-副本",
            savedCookiesJson = "",
            proxyBinding = source.proxyBinding.copy(
                templateSessionId = generateSessionToken(),
                lastExitIp = null
            ),
            fingerprint = DeviceTemplates.applyTemplate(source.fingerprint, device, regenerateSeed = true),
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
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
        startUrl: String
    ): List<BrowserProfile> {
        val colors = listOf(0xFF3B82F6, 0xFF10B981, 0xFFF59E0B, 0xFF8B5CF6, 0xFFEC4899, 0xFF06B6D4)
        val created = mutableListOf<BrowserProfile>()
        for (i in 1..count.coerceIn(1, 50)) {
            val device = DeviceTemplates.randomAndroidDevice()
            val profile = BrowserProfile(
                name = "$prefix-${i.toString().padStart(2, '0')}",
                groupName = groupName,
                platform = platform,
                startUrl = startUrl,
                colorHex = colors[(i - 1) % colors.size],
                proxyBinding = proxyBindingTemplate.copy(
                    templateSessionId = generateSessionToken(),
                    lastExitIp = null
                ),
                fingerprint = DeviceTemplates.applyTemplate(FingerprintConfig(), device, regenerateSeed = true)
            )
            db.upsertProfile(profile)
            created.add(profile)
        }
        _profiles.value = db.loadAllProfiles()
        return created
    }

    fun deleteProfile(id: String) {
        db.deleteProfile(id)
        clearProfileStorageDir(id)
        ProfileBrowserDataStore.deleteAllForProfile(appContext.filesDir, id)
        _profiles.value = db.loadAllProfiles()
    }

    fun getProfileGeckoDir(profileId: String): File {
        val dir = File(appContext.filesDir, "gecko_profiles/$profileId")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun clearProfileStorageDir(profileId: String) {
        val dir = File(appContext.filesDir, "gecko_profiles/$profileId")
        if (dir.exists()) dir.deleteRecursively()
        val cfg = File(appContext.filesDir, "gecko_configs/$profileId.yaml")
        if (cfg.exists()) cfg.delete()
        val cacheDir = File(appContext.cacheDir, profileId)
        if (cacheDir.exists()) cacheDir.deleteRecursively()
        ProfileBrowserDataStore.clearSessionArtifactsForProfile(appContext.filesDir, profileId)
    }

    fun clearAllBrowserCaches() {
        File(appContext.filesDir, "gecko_profiles").deleteRecursively()
        File(appContext.filesDir, "gecko_configs").deleteRecursively()
        appContext.cacheDir.listFiles()?.forEach { child ->
            if (child.isDirectory && child.name != "gecko_temp") {
                child.deleteRecursively()
            }
        }
        ProfileBrowserDataStore.clearAllSessionArtifacts(appContext.filesDir)
    }

    /**
     * Detects exit IP collisions across different profiles (anti-association warning).
     */
    fun getIpCollisionMap(): Map<String, List<String>> {
        val grouped = _profiles.value
            .filter { it.proxyBinding.lastExitIp?.isSuccess == true }
            .groupBy { it.proxyBinding.lastExitIp!!.ip }
        return grouped
            .filter { it.value.size > 1 }
            .mapValues { entry -> entry.value.map { it.name } }
    }

    // --- Proxy Nodes ---
    fun saveProxyNode(node: ProxyNode) {
        db.upsertProxyNode(node)
        _proxyNodes.value = db.loadAllProxyNodes()
    }

    fun saveProxyNodes(nodes: List<ProxyNode>) {
        nodes.forEach { db.upsertProxyNode(it) }
        _proxyNodes.value = db.loadAllProxyNodes()
    }

    fun deleteProxyNode(id: String) {
        db.deleteProxyNode(id)
        _proxyNodes.value = db.loadAllProxyNodes()
    }

    fun getProxyNode(id: String?): ProxyNode? = id?.let { target -> _proxyNodes.value.find { it.id == target } }

    // --- Dynamic Templates ---
    fun saveDynamicTemplate(template: DynamicProxyTemplate) {
        db.upsertDynamicTemplate(template)
        _dynamicTemplates.value = db.loadAllDynamicTemplates()
    }

    fun deleteDynamicTemplate(id: String) {
        db.deleteDynamicTemplate(id)
        _dynamicTemplates.value = db.loadAllDynamicTemplates()
    }

    fun getDynamicTemplate(id: String?): DynamicProxyTemplate? =
        id?.let { target -> _dynamicTemplates.value.find { it.id == target } }

    // --- Dynamic API Pools ---
    fun saveDynamicApiPool(pool: DynamicApiPool) {
        db.upsertDynamicApiPool(pool)
        _dynamicApiPools.value = db.loadAllDynamicApiPools()
    }

    fun deleteDynamicApiPool(id: String) {
        db.deleteDynamicApiPool(id)
        _dynamicApiPools.value = db.loadAllDynamicApiPools()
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
        bundle.dynamicTemplates.forEach { db.upsertDynamicTemplate(it) }
        bundle.dynamicApiPools.forEach { db.upsertDynamicApiPool(it) }
        bundle.proxyNodes.forEach { db.upsertProxyNode(it) }
        bundle.profiles.forEach { db.upsertProfile(it) }
        if (bundle.globalBookmarks.isNotEmpty()) {
            saveGlobalBookmarks(
                ProfileBrowserDataStore.mergeBookmarks(_globalBookmarks.value, bundle.globalBookmarks)
            )
        }
        reloadAll()
        bundle.profiles.size + bundle.proxyNodes.size
    }

    companion object {
        const val DEFAULT_PRE_PROXY_URL = "socks5://127.0.0.1:7890"

        fun normalizePreProxyUrl(raw: String?): String {
            return raw?.trim()?.ifBlank { DEFAULT_PRE_PROXY_URL } ?: DEFAULT_PRE_PROXY_URL
        }
    }
}
