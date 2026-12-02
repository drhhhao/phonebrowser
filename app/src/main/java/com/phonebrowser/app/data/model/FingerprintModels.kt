package com.phonebrowser.app.data.model

import kotlinx.serialization.Serializable
import java.util.UUID
import kotlin.random.Random

@Serializable
enum class ProxyProtocol(val label: String) {
    SOCKS5("SOCKS5"),
    HTTP("HTTP"),
    HTTPS("HTTPS")
}

@Serializable
enum class ProxyBindingMode(val label: String) {
    DIRECT("直连（无代理）"),
    MANUAL("手动代理"),
    POOL_NODE("代理池节点"),
    DYNAMIC_TEMPLATE("动态住宅模板"),
    DYNAMIC_API_POOL("动态 API 提取池")
}

@Serializable
enum class SessionRotationMode(val label: String) {
    STICKY("粘性会话（固定时长）"),
    PER_LAUNCH("每次启动换IP"),
    ROTATING("实时轮换")
}

@Serializable
enum class OsType(val label: String) {
    ANDROID("Android"),
    IOS("iOS (模拟)")
}

@Serializable
enum class SpoofMode(val label: String) {
    NOISE("噪点伪装"),
    REAL("真实"),
    BLOCK("屏蔽")
}

@Serializable
enum class WebGlMetaMode(val label: String) {
    CUSTOM("自定义机型GPU"),
    REAL("真实"),
    DISABLED("关闭WebGL")
}

@Serializable
enum class AutoOrCustomMode(val label: String) {
    FOLLOW_IP("跟随代理IP"),
    CUSTOM("自定义")
}

@Serializable
enum class GeoSpoofMode(val label: String) {
    FOLLOW_IP("跟随代理IP"),
    CUSTOM("自定义经纬度"),
    ASK("询问"),
    DENY("禁止")
}

@Serializable
enum class WebRtcMode(val label: String) {
    REPLACE("替换（隐藏内网）"),
    PROXY_ONLY("仅走代理"),
    DISABLED("禁用"),
    REAL("真实")
}

@Serializable
enum class ApiResponseFormat(val label: String) {
    TEXT_LINES("纯文本（每行一个 ip:port）"),
    JSON_PATH("JSON 字段路径")
}

@Serializable
enum class ProxyIpType(val label: String) {
    IPV4("IPv4"),
    IPV6("IPv6")
}

@Serializable
enum class IpCheckChannel(val label: String) {
    IPWHO_IS("ipwho.is"),
    IP_API("ip-api.com"),
    IPINFO("ipinfo.io")
}

@Serializable
enum class DisplayLanguageMode(val label: String) {
    FOLLOW_IP("随IP"),
    FOLLOW_LANGUAGE("随语言"),
    CUSTOM("自定义")
}

@Serializable
enum class WebGpuMode(val label: String) {
    MATCH_WEBGL("随WebGL"),
    REAL("真实"),
    DISABLED("禁用")
}

@Serializable
enum class BluetoothMode(val label: String) {
    DISABLED("禁用"),
    REAL("真实")
}

@Serializable
enum class AutoOrCustomTextMode(val label: String) {
    AUTO("自动"),
    CUSTOM("自定义")
}

@Serializable
enum class ImageBlockMode(val label: String) {
    OFF("关闭"),
    BLOCK_ALL("全禁"),
    BY_SIZE("按大小")
}

@Serializable
enum class SearchEngine(val label: String, val searchUrlTemplate: String) {
    GOOGLE("Google", "https://www.google.com/search?q=%s"),
    BING("Microsoft Bing", "https://www.bing.com/search?q=%s"),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    YAHOO("Yahoo", "https://search.yahoo.com/search?p=%s"),
    YANDEX("Yandex", "https://yandex.com/search/?text=%s"),
    BAIDU("百度", "https://www.baidu.com/s?wd=%s")
}

@Serializable
data class ExitIpInfo(
    val ip: String = "",
    val countryCode: String = "",
    val countryName: String = "",
    val region: String = "",
    val city: String = "",
    val timezone: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val isp: String = "",
    val latencyMs: Long = -1,
    val checkedAt: Long = 0L,
    val error: String? = null
) {
    val isSuccess: Boolean get() = ip.isNotBlank() && error == null
}

@Serializable
data class ResolvedProxyEndpoint(
    val protocol: ProxyProtocol = ProxyProtocol.SOCKS5,
    val host: String = "",
    val port: Int = 0,
    val username: String = "",
    val password: String = "",
    val refreshUrl: String = "",
    val isDirect: Boolean = false,
    val sourceLabel: String = "",
    val resolvedAt: Long = System.currentTimeMillis(),
    val expiresAt: Long = 0L
) {
    val isValid: Boolean get() = isDirect || (host.isNotBlank() && port in 1..65535)

    fun maskedDisplay(): String {
        if (isDirect) return "直连 (Direct)"
        val auth = if (username.isNotBlank()) "${username.take(6)}***@" else ""
        return "${protocol.name.lowercase()}://$auth$host:$port"
    }
}

@Serializable
data class ProfileProxyBinding(
    val mode: ProxyBindingMode = ProxyBindingMode.DIRECT,
    val protocol: ProxyProtocol = ProxyProtocol.SOCKS5,
    val host: String = "",
    val port: Int = 1080,
    val username: String = "",
    val password: String = "",
    val refreshUrl: String = "",
    val poolNodeId: String? = null,
    val dynamicTemplateId: String? = null,
    val templateCountry: String = "us",
    val templateCity: String = "",
    val templateSessionMode: SessionRotationMode = SessionRotationMode.STICKY,
    val templateSessionId: String = generateSessionToken(),
    val templateTtlMinutes: Int = 30,
    val dynamicApiPoolId: String? = null,
    val autoRotateOnLaunch: Boolean = true,
    val autoRotateIntervalSec: Int = 0,
    val killSwitch: Boolean = true,
    val remoteDns: Boolean = true,
    val disableQuic: Boolean = true,
    val ipType: ProxyIpType = ProxyIpType.IPV4,
    val checkChannel: IpCheckChannel = IpCheckChannel.IPWHO_IS,
    val lastExitIp: ExitIpInfo? = null
)

@Serializable
data class FingerprintConfig(
    val seed: Long = Random.nextLong(100_000_000L, Long.MAX_VALUE / 2),
    val templateId: String = "firefox_native_pixel",
    val osType: OsType = OsType.ANDROID,
    val osVersion: String = "15",
    val deviceBrand: String = "Google",
    val deviceModel: String = "Pixel 8",
    val browserEngineLabel: String = "Firefox ${DeviceTemplates.FIREFOX_MAJOR_VERSION} 全绿",
    val userAgent: String = DeviceTemplates.buildFirefoxAndroidUa("15"),
    val clientHintsEnabled: Boolean = false,
    val chUaBrands: String = "",
    val chUaFullVersion: String = DeviceTemplates.FIREFOX_ENGINE_VERSION,
    val chUaPlatform: String = "Android",
    val chUaPlatformVersion: String = "15.0.0",
    val chUaModel: String = "Pixel 8",
    val chUaMobile: Boolean = true,
    val chUaArch: String = "arm",
    val chUaBitness: String = "64",
    val platform: String = "Linux armv81",
    val vendor: String = "",
    val followDeviceScreen: Boolean = true,
    val screenWidth: Int = 412,
    val screenHeight: Int = 915,
    val devicePixelRatio: Double = 2.625,
    val colorDepth: Int = 24,
    val hardwareConcurrency: Int = 8,
    val deviceMemoryGb: Int = 8,
    val maxTouchPoints: Int = 5,
    val canvasMode: SpoofMode = SpoofMode.NOISE,
    val webglImageMode: SpoofMode = SpoofMode.NOISE,
    val webglMetadataMode: WebGlMetaMode = WebGlMetaMode.REAL,
    val webglVendor: String = "ARM",
    val webglRenderer: String = "Mali-G715",
    val audioMode: SpoofMode = SpoofMode.NOISE,
    val clientRectsMode: SpoofMode = SpoofMode.NOISE,
    val mediaDevicesMode: SpoofMode = SpoofMode.NOISE,
    val fontsMode: SpoofMode = SpoofMode.NOISE,
    val allowedFonts: List<String> = listOf(
        "Roboto", "Noto Sans", "Noto Serif", "Droid Sans", "Droid Sans Mono", "Noto Color Emoji"
    ),
    val timezoneMode: AutoOrCustomMode = AutoOrCustomMode.FOLLOW_IP,
    val timezoneId: String = "America/New_York",
    val languageMode: AutoOrCustomMode = AutoOrCustomMode.FOLLOW_IP,
    val languages: List<String> = listOf("en-US", "en"),
    val geoMode: GeoSpoofMode = GeoSpoofMode.FOLLOW_IP,
    val geoLatitude: Double = 40.7128,
    val geoLongitude: Double = -74.0060,
    val geoAccuracyMeters: Double = 25.0,
    val webRtcMode: WebRtcMode = WebRtcMode.PROXY_ONLY,
    val webRtcPublicIpOverride: String = "",
    val gyroscopeEnabled: Boolean = false,
    val accelerometerEnabled: Boolean = false,
    val batterySpoofEnabled: Boolean = false,
    val batteryLevel: Double = 0.78,
    val batteryCharging: Boolean = false,
    val doNotTrack: Boolean = false,
    val portScanProtection: Boolean = true,
    val portScanWhiteList: String = "",
    val speechVoicesMode: SpoofMode = SpoofMode.NOISE,
    val displayLanguageMode: DisplayLanguageMode = DisplayLanguageMode.FOLLOW_IP,
    val displayLanguage: String = "en-US",
    val webGpuMode: WebGpuMode = WebGpuMode.MATCH_WEBGL,
    val deviceNameMode: AutoOrCustomTextMode = AutoOrCustomTextMode.AUTO,
    val deviceName: String = "",
    val macAddressMode: AutoOrCustomTextMode = AutoOrCustomTextMode.AUTO,
    val macAddress: String = "",
    val bluetoothMode: BluetoothMode = BluetoothMode.DISABLED,
    val hardwareAcceleration: Boolean = true,
    val zeroJsHookMode: Boolean = true
)

@Serializable
data class WindowPreferences(
    val showWindowNameInBar: Boolean = true,
    val randomFingerprintOnLaunch: Boolean = false,
    val stopOpenOnNetworkError: Boolean = true,
    val stopOpenOnIpChange: Boolean = false,
    val stopOpenOnRegionChange: Boolean = false,
    val forbidAudio: Boolean = false,
    val imageBlockMode: ImageBlockMode = ImageBlockMode.OFF,
    val imageBlockThresholdKb: Int = 200,
    val forbidVideo: Boolean = false,
    val clearCacheOnLaunch: Boolean = false,
    val clearCookieOnLaunch: Boolean = false,
    val clearLocalStorageOnLaunch: Boolean = false,
    val forbidSavePassword: Boolean = true,
    val keepTabsOnClose: Boolean = true,
    val saveHistory: Boolean = true,
    val enableBookmarks: Boolean = false
)

@Serializable
data class BookmarkItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val url: String = "",
    val folder: String = ""
)

@Serializable
data class SavedTabRecord(
    val id: String = UUID.randomUUID().toString(),
    val url: String = "",
    val title: String = "新标签页",
    val isStartPage: Boolean = false,
    val sessionStateJson: String = "",
    val lastAccessedAt: Long = System.currentTimeMillis()
)

@Serializable
data class SavedTabsSnapshot(
    val activeIndex: Int = 0,
    val tabs: List<SavedTabRecord> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class BrowserHistoryEntry(
    val id: String = UUID.randomUUID().toString(),
    val url: String = "",
    val title: String = "",
    val visitedAt: Long = System.currentTimeMillis(),
    val visitCount: Int = 1
)

@Serializable
data class SavedLoginEntry(
    val id: String = UUID.randomUUID().toString(),
    val origin: String = "",
    val formActionOrigin: String = "",
    val httpRealm: String = "",
    val username: String = "",
    val password: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val lastUsedAt: Long = 0L
)

@Serializable
data class BrowserProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val groupName: String = "默认分组",
    val platform: String = "通用",
    val tags: List<String> = emptyList(),
    val notes: String = "",
    val startUrl: String = "https://browserleaks.com/ip",
    val extraOpenUrls: List<String> = emptyList(),
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val platformLoginUrl: String = "",
    val accountUsername: String = "",
    val accountPassword: String = "",
    val totpSecret: String = "",
    val savedCookiesJson: String = "",
    val customBookmarks: List<BookmarkItem> = emptyList(),
    val colorHex: Long = 0xFF3B82F6,
    val proxyBinding: ProfileProxyBinding = ProfileProxyBinding(),
    val fingerprint: FingerprintConfig = FingerprintConfig(),
    val preferences: WindowPreferences = WindowPreferences(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = 0L
)

@Serializable
data class ProxyNode(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val groupName: String = "默认代理池",
    val protocol: ProxyProtocol = ProxyProtocol.SOCKS5,
    val host: String,
    val port: Int,
    val username: String = "",
    val password: String = "",
    val refreshUrl: String = "",
    val isDynamic: Boolean = false,
    val notes: String = "",
    val lastExitIp: ExitIpInfo? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toEndpoint(): ResolvedProxyEndpoint = ResolvedProxyEndpoint(
        protocol = protocol,
        host = host,
        port = port,
        username = username,
        password = password,
        refreshUrl = refreshUrl,
        isDirect = false,
        sourceLabel = "代理池:$name"
    )
}

@Serializable
data class DynamicProxyTemplate(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val providerName: String,
    val protocol: ProxyProtocol = ProxyProtocol.SOCKS5,
    val host: String,
    val port: Int,
    /**
     * Supports placeholders:
     * {user}, {country}, {COUNTRY}, {city}, {session}, {ttl}, {rand8}
     */
    val usernamePattern: String,
    val baseUsername: String = "",
    val password: String = "",
    val defaultCountry: String = "us",
    val defaultTtlMinutes: Int = 30,
    val notes: String = "",
    val isBuiltIn: Boolean = false
)

@Serializable
data class DynamicApiPool(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val apiUrl: String,
    val protocol: ProxyProtocol = ProxyProtocol.SOCKS5,
    val responseFormat: ApiResponseFormat = ApiResponseFormat.TEXT_LINES,
    val jsonHostPath: String = "data.0.ip",
    val jsonPortPath: String = "data.0.port",
    val jsonUserPath: String = "",
    val jsonPassPath: String = "",
    val defaultUsername: String = "",
    val defaultPassword: String = "",
    val ttlSeconds: Int = 300,
    val autoRotateOnError: Boolean = true,
    val lastFetchedEndpoint: ResolvedProxyEndpoint? = null,
    val lastFetchedAt: Long = 0L,
    val lastError: String? = null
)

@Serializable
data class RuntimePayloadForExtension(
    val profileId: String,
    val profileName: String,
    val fingerprint: FingerprintConfig,
    val effectiveTimezone: String,
    val effectiveLanguages: List<String>,
    val effectiveGeoLat: Double,
    val effectiveGeoLng: Double,
    val effectiveGeoAccuracy: Double,
    val effectivePublicIp: String,
    val localProxyPort: Int,
    val effectiveDisplayLanguage: String = "",
    val preferences: WindowPreferences = WindowPreferences()
)

@Serializable
data class AppBackupBundle(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val profiles: List<BrowserProfile> = emptyList(),
    val proxyNodes: List<ProxyNode> = emptyList(),
    val dynamicTemplates: List<DynamicProxyTemplate> = emptyList(),
    val dynamicApiPools: List<DynamicApiPool> = emptyList(),
    val globalBookmarks: List<BookmarkItem> = emptyList()
)

fun generateSessionToken(length: Int = 10): String {
    val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
    return (1..length).map { chars[Random.nextInt(chars.length)] }.joinToString("")
}
