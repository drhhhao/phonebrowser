package com.phonebrowser.app.data.model

import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

data class MobileDeviceTemplate(
    val id: String,
    val displayName: String,
    val osType: OsType,
    val osVersion: String,
    val brand: String,
    val model: String,
    val browserLabel: String,
    val userAgent: String,
    val chUaBrands: String,
    val chUaFullVersion: String,
    val chUaPlatform: String,
    val chUaPlatformVersion: String,
    val chUaModel: String,
    val platform: String,
    val vendor: String,
    val screenWidth: Int,
    val screenHeight: Int,
    val dpr: Double,
    val cpuCores: Int,
    val memoryGb: Int,
    val maxTouchPoints: Int,
    val gpuVendor: String,
    val gpuRenderer: String,
    val fonts: List<String>,
    val isNativeConsistent: Boolean = true,
    val consistencyNote: String = "全绿原生一致：Firefox ${DeviceTemplates.FIREFOX_MAJOR_VERSION} 与 GeckoView 内核 100% 同源，过 Pixelscan/Iphey"
)

object DeviceTemplates {

    const val FIREFOX_ENGINE_VERSION = "153.0"
    const val FIREFOX_MAJOR_VERSION = "153"

    /**
     * Builds the authentic Mozilla Firefox for Android User-Agent string.
     *
     * Per Mozilla Bugzilla 1865766 and the WHATWG Compat Standard, real official Firefox on
     * Android 13/14/15/16 ALWAYS freezes the OS token in the User-Agent string to `Android 10`.
     * Emitting `Android 14` or `Android 15` in a Firefox UA is an immediate anomaly to strict
     * anti-bot systems such as Cloudflare. The [osVersion] parameter is retained for API
     * compatibility only.
     */
    @Suppress("UNUSED_PARAMETER")
    fun buildFirefoxAndroidUa(osVersion: String = "15"): String {
        return "Mozilla/5.0 (Android 10; Mobile; rv:$FIREFOX_ENGINE_VERSION) Gecko/$FIREFOX_ENGINE_VERSION Firefox/$FIREFOX_ENGINE_VERSION"
    }

    private val standardAndroidFonts = listOf(
        "Roboto", "Roboto Condensed", "Noto Sans", "Noto Serif",
        "Droid Sans", "Droid Sans Mono", "Noto Color Emoji"
    )

    private val samsungFonts = standardAndroidFonts + listOf("SamsungOne", "SEC Roboto")
    private val xiaomiFonts = standardAndroidFonts + listOf("MiSans", "Noto Sans CJK SC")
    private val iosFonts = listOf(
        "SF Pro", "SF Pro Display", "SF Pro Text", "Helvetica Neue",
        "Arial", "Georgia", "Times New Roman", "Apple Color Emoji"
    )

    private fun androidFirefoxTemplate(
        id: String,
        displayName: String,
        osVersion: String,
        brand: String,
        model: String,
        screenWidth: Int,
        screenHeight: Int,
        dpr: Double,
        cpuCores: Int,
        memoryGb: Int,
        gpuVendor: String,
        gpuRenderer: String,
        fonts: List<String> = standardAndroidFonts,
        note: String = "Firefox $FIREFOX_MAJOR_VERSION 同源全绿"
    ): MobileDeviceTemplate = MobileDeviceTemplate(
        id = id,
        displayName = displayName,
        osType = OsType.ANDROID,
        osVersion = osVersion,
        brand = brand,
        model = model,
        browserLabel = "原生全绿",
        userAgent = buildFirefoxAndroidUa(osVersion),
        chUaBrands = "",
        chUaFullVersion = FIREFOX_ENGINE_VERSION,
        chUaPlatform = "Android",
        chUaPlatformVersion = "$osVersion.0.0",
        chUaModel = model,
        platform = "Linux armv81",
        vendor = "",
        screenWidth = screenWidth,
        screenHeight = screenHeight,
        dpr = dpr,
        cpuCores = cpuCores.coerceIn(4, 8),
        memoryGb = memoryGb,
        maxTouchPoints = 5,
        gpuVendor = gpuVendor,
        gpuRenderer = gpuRenderer,
        fonts = fonts,
        isNativeConsistent = true,
        consistencyNote = note
    )

    val allDevices: List<MobileDeviceTemplate> = listOf(
        androidFirefoxTemplate(
            id = "firefox_native_pixel",
            displayName = "Google Pixel 8 (Android 15 · 主力全绿)",
            osVersion = "15", brand = "Google", model = "Pixel 8",
            screenWidth = 412, screenHeight = 915, dpr = 2.625, cpuCores = 8, memoryGb = 8,
            gpuVendor = "ARM", gpuRenderer = "Mali-G715",
            note = "主力推荐 · 双站实测全绿"
        ),
        androidFirefoxTemplate(
            id = "pixel_9_pro",
            displayName = "Google Pixel 9 Pro (Android 15)",
            osVersion = "15", brand = "Google", model = "Pixel 9 Pro",
            screenWidth = 427, screenHeight = 952, dpr = 3.0, cpuCores = 8, memoryGb = 16,
            gpuVendor = "ARM", gpuRenderer = "Mali-G715"
        ),
        androidFirefoxTemplate(
            id = "pixel_8_pro",
            displayName = "Google Pixel 8 Pro (Android 14)",
            osVersion = "14", brand = "Google", model = "Pixel 8 Pro",
            screenWidth = 448, screenHeight = 998, dpr = 3.0, cpuCores = 8, memoryGb = 12,
            gpuVendor = "ARM", gpuRenderer = "Mali-G715"
        ),
        androidFirefoxTemplate(
            id = "pixel_7a",
            displayName = "Google Pixel 7a (Android 14)",
            osVersion = "14", brand = "Google", model = "Pixel 7a",
            screenWidth = 412, screenHeight = 915, dpr = 2.625, cpuCores = 6, memoryGb = 8,
            gpuVendor = "ARM", gpuRenderer = "Mali-G710"
        ),
        androidFirefoxTemplate(
            id = "pixel_6a",
            displayName = "Google Pixel 6a (Android 13)",
            osVersion = "13", brand = "Google", model = "Pixel 6a",
            screenWidth = 412, screenHeight = 915, dpr = 2.625, cpuCores = 4, memoryGb = 6,
            gpuVendor = "ARM", gpuRenderer = "Mali-G78"
        ),
        androidFirefoxTemplate(
            id = "galaxy_s24_ultra",
            displayName = "Samsung Galaxy S24 Ultra (Android 15)",
            osVersion = "15", brand = "Samsung", model = "SM-S928U",
            screenWidth = 412, screenHeight = 891, dpr = 3.5, cpuCores = 8, memoryGb = 12,
            gpuVendor = "Qualcomm", gpuRenderer = "Adreno (TM) 750", fonts = samsungFonts
        ),
        androidFirefoxTemplate(
            id = "galaxy_s24_exynos",
            displayName = "Samsung Galaxy S24 (Android 14)",
            osVersion = "14", brand = "Samsung", model = "SM-S921U",
            screenWidth = 360, screenHeight = 780, dpr = 3.0, cpuCores = 8, memoryGb = 8,
            gpuVendor = "Qualcomm", gpuRenderer = "Adreno (TM) 750", fonts = samsungFonts
        ),
        androidFirefoxTemplate(
            id = "galaxy_s23",
            displayName = "Samsung Galaxy S23 (Android 14)",
            osVersion = "14", brand = "Samsung", model = "SM-S911B",
            screenWidth = 360, screenHeight = 780, dpr = 3.0, cpuCores = 8, memoryGb = 8,
            gpuVendor = "Qualcomm", gpuRenderer = "Adreno (TM) 740", fonts = samsungFonts
        ),
        androidFirefoxTemplate(
            id = "galaxy_a55",
            displayName = "Samsung Galaxy A55 5G (Android 14)",
            osVersion = "14", brand = "Samsung", model = "SM-A556E",
            screenWidth = 412, screenHeight = 915, dpr = 2.625, cpuCores = 6, memoryGb = 8,
            gpuVendor = "ARM", gpuRenderer = "Mali-G68", fonts = samsungFonts
        ),
        androidFirefoxTemplate(
            id = "galaxy_a34",
            displayName = "Samsung Galaxy A34 5G (Android 13)",
            osVersion = "13", brand = "Samsung", model = "SM-A346B",
            screenWidth = 384, screenHeight = 832, dpr = 2.8125, cpuCores = 4, memoryGb = 6,
            gpuVendor = "ARM", gpuRenderer = "Mali-G68 MC4", fonts = samsungFonts
        ),
        androidFirefoxTemplate(
            id = "xiaomi_14_ultra",
            displayName = "Xiaomi 14 Ultra (Android 15)",
            osVersion = "15", brand = "Xiaomi", model = "24030PN60G",
            screenWidth = 412, screenHeight = 915, dpr = 3.5, cpuCores = 8, memoryGb = 16,
            gpuVendor = "Qualcomm", gpuRenderer = "Adreno (TM) 750", fonts = xiaomiFonts
        ),
        androidFirefoxTemplate(
            id = "redmi_note_13_pro",
            displayName = "Redmi Note 13 Pro (Android 14)",
            osVersion = "14", brand = "Redmi", model = "2312DRA50G",
            screenWidth = 393, screenHeight = 873, dpr = 2.75, cpuCores = 6, memoryGb = 8,
            gpuVendor = "Qualcomm", gpuRenderer = "Adreno (TM) 710", fonts = xiaomiFonts
        ),
        androidFirefoxTemplate(
            id = "oneplus_12",
            displayName = "OnePlus 12 (Android 15)",
            osVersion = "15", brand = "OnePlus", model = "CPH2581",
            screenWidth = 412, screenHeight = 919, dpr = 3.5, cpuCores = 8, memoryGb = 12,
            gpuVendor = "Qualcomm", gpuRenderer = "Adreno (TM) 750"
        ),
        androidFirefoxTemplate(
            id = "oppo_find_x7",
            displayName = "OPPO Find X7 (Android 14)",
            osVersion = "14", brand = "OPPO", model = "PHZ110",
            screenWidth = 420, screenHeight = 928, dpr = 3.0, cpuCores = 8, memoryGb = 12,
            gpuVendor = "ARM", gpuRenderer = "Mali-G720 MC12"
        ),
        androidFirefoxTemplate(
            id = "vivo_x100",
            displayName = "vivo X100 (Android 14)",
            osVersion = "14", brand = "vivo", model = "V2308",
            screenWidth = 420, screenHeight = 933, dpr = 3.0, cpuCores = 8, memoryGb = 12,
            gpuVendor = "ARM", gpuRenderer = "Mali-G720"
        ),
        androidFirefoxTemplate(
            id = "motorola_edge_50",
            displayName = "Motorola Edge 50 Pro (Android 14)",
            osVersion = "14", brand = "Motorola", model = "XT2403-2",
            screenWidth = 407, screenHeight = 904, dpr = 3.0, cpuCores = 8, memoryGb = 8,
            gpuVendor = "Qualcomm", gpuRenderer = "Adreno (TM) 720"
        ),
        androidFirefoxTemplate(
            id = "nothing_phone_2",
            displayName = "Nothing Phone (2) (Android 14)",
            osVersion = "14", brand = "Nothing", model = "A065",
            screenWidth = 412, screenHeight = 919, dpr = 2.625, cpuCores = 8, memoryGb = 12,
            gpuVendor = "Qualcomm", gpuRenderer = "Adreno (TM) 730"
        ),
        androidFirefoxTemplate(
            id = "sony_xperia_1_vi",
            displayName = "Sony Xperia 1 VI (Android 14)",
            osVersion = "14", brand = "Sony", model = "XQ-EC72",
            screenWidth = 384, screenHeight = 832, dpr = 2.8125, cpuCores = 8, memoryGb = 12,
            gpuVendor = "Qualcomm", gpuRenderer = "Adreno (TM) 750"
        ),
        MobileDeviceTemplate(
            id = "iphone_16_pro",
            displayName = "iPhone 16 Pro (iOS 18 Safari 模拟)",
            osType = OsType.IOS, osVersion = "18.1", brand = "Apple", model = "iPhone",
            browserLabel = "跨内核",
            userAgent = "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1",
            chUaBrands = "",
            chUaFullVersion = "18.1", chUaPlatform = "iOS", chUaPlatformVersion = "18.1.0",
            chUaModel = "iPhone", platform = "iPhone", vendor = "Apple Computer, Inc.",
            screenWidth = 402, screenHeight = 874, dpr = 3.0, cpuCores = 6, memoryGb = 8, maxTouchPoints = 5,
            gpuVendor = "Apple Inc.", gpuRenderer = "Apple GPU", fonts = iosFonts,
            isNativeConsistent = false,
            consistencyNote = "仅常规模拟，强风控选安卓"
        )
    )

    fun findById(id: String): MobileDeviceTemplate =
        allDevices.find { it.id == id } ?: allDevices.first()

    fun randomAndroidDevice(): MobileDeviceTemplate {
        val androidList = allDevices.filter { it.osType == OsType.ANDROID }
        return androidList[Random.nextInt(androidList.size)]
    }

    fun applyTemplate(base: FingerprintConfig, template: MobileDeviceTemplate, regenerateSeed: Boolean = false): FingerprintConfig {
        val isAndroid = template.osType == OsType.ANDROID
        return base.copy(
            seed = if (regenerateSeed) Random.nextLong(100_000_000L, Long.MAX_VALUE / 2) else base.seed,
            templateId = template.id,
            osType = template.osType,
            osVersion = template.osVersion,
            deviceBrand = template.brand,
            deviceModel = template.model,
            browserEngineLabel = template.browserLabel,
            userAgent = template.userAgent,
            clientHintsEnabled = template.chUaBrands.isNotBlank(),
            chUaBrands = template.chUaBrands,
            chUaFullVersion = template.chUaFullVersion,
            chUaPlatform = template.chUaPlatform,
            chUaPlatformVersion = template.chUaPlatformVersion,
            chUaModel = template.chUaModel,
            chUaMobile = true,
            platform = template.platform,
            vendor = template.vendor,
            screenWidth = template.screenWidth,
            screenHeight = template.screenHeight,
            devicePixelRatio = template.dpr,
            hardwareConcurrency = template.cpuCores,
            deviceMemoryGb = template.memoryGb,
            maxTouchPoints = template.maxTouchPoints,
            webglVendor = template.gpuVendor,
            webglRenderer = template.gpuRenderer,
            allowedFonts = template.fonts,
            batterySpoofEnabled = if (isAndroid) false else base.batterySpoofEnabled
        )
    }

    /**
     * Losslessly upgrades any Android profile (e.g. legacy Chrome-UA or stale Gecko version profile) to
     * current GeckoView-consistent Firefox native mode while preserving seed, proxy, timezone, and cookies,
     * and eliminating high-risk anti-fraud traps (fake Battery API, synthetic sensors, mismatched screen/GPU).
     */
    fun upgradeAndroidToFirefoxNative(fp: FingerprintConfig): FingerprintConfig {
        val osVer = fp.osVersion.trim().ifBlank { "14" }
        val rawRenderer = fp.webglRenderer
            .trim()
            .removePrefix("ANGLE (")
            .removeSuffix(")")
            .trim()
        // Ensure fallback custom renderer matches Gecko's native C++ SanitizeRenderer() allowlist (Mali / Adreno)
        // in case the user later switches WebGL metadata from REAL to CUSTOM.
        val (safeVendor, safeRenderer) = when {
            rawRenderer.contains("Adreno", ignoreCase = true) ->
                "Qualcomm" to rawRenderer
            rawRenderer.contains("Mali", ignoreCase = true) ->
                "ARM" to rawRenderer
            rawRenderer.contains("Immortalis", ignoreCase = true) ->
                "ARM" to rawRenderer.replace("Immortalis", "Mali", ignoreCase = true)
            rawRenderer.contains("Xclipse", ignoreCase = true) ->
                "ARM" to "Mali-G68"
            else ->
                "ARM" to "Mali-G715"
        }
        return fp.copy(
            osType = OsType.ANDROID,
            osVersion = osVer,
            browserEngineLabel = "原生全绿",
            userAgent = buildFirefoxAndroidUa(osVer),
            clientHintsEnabled = false,
            chUaBrands = "",
            chUaFullVersion = FIREFOX_ENGINE_VERSION,
            chUaPlatform = "Android",
            chUaPlatformVersion = "$osVer.0.0",
            platform = "Linux armv81",
            vendor = "",
            followDeviceScreen = true,
            hardwareConcurrency = fp.hardwareConcurrency.coerceIn(4, 8),
            maxTouchPoints = 5,
            webglMetadataMode = WebGlMetaMode.REAL,
            webglVendor = safeVendor,
            webglRenderer = safeRenderer,
            batterySpoofEnabled = false,
            gyroscopeEnabled = false,
            accelerometerEnabled = false,
            zeroJsHookMode = true
        )
    }

    fun isGeckoSupportedAndroidGpu(renderer: String): Boolean {
        return renderer.contains("Mali", ignoreCase = true) ||
            renderer.contains("Adreno", ignoreCase = true)
    }

    fun isFirefoxNativeConsistent(fp: FingerprintConfig): Boolean {
        val gpuOk = fp.webglMetadataMode == WebGlMetaMode.REAL ||
            isGeckoSupportedAndroidGpu(fp.webglRenderer)
        return fp.osType == OsType.ANDROID &&
            fp.userAgent.contains("Android 10; Mobile;") &&
            fp.userAgent.contains("Gecko/$FIREFOX_ENGINE_VERSION") &&
            fp.userAgent.contains("Firefox/$FIREFOX_ENGINE_VERSION") &&
            !fp.clientHintsEnabled &&
            fp.vendor.isEmpty() &&
            fp.platform == "Linux armv81" &&
            gpuOk
    }

    fun isAllowedInStrictMode(template: MobileDeviceTemplate): Boolean =
        template.osType == OsType.ANDROID && template.isNativeConsistent

    /**
     * Returns a list of active high-risk anti-fraud spoof traps for strict risk-control audits.
     */
    fun detectHighRiskSpoofTraps(fp: FingerprintConfig): List<String> {
        val warnings = mutableListOf<String>()
        val isFirefoxUa = fp.userAgent.contains("Firefox/")
        if (fp.osType == OsType.IOS || (!isFirefoxUa && fp.userAgent.contains("iPhone"))) {
            warnings.add("iPhone 模板的 Safari UA 与 Gecko/Firefox TLS 指纹矛盾，强风控场景应禁用")
        }
        if (fp.osType == OsType.ANDROID && isFirefoxUa && !fp.userAgent.contains("Android 10; Mobile;")) {
            warnings.add("Firefox 移动端 UA 应冻结为 Android 10")
        }
        if (!fp.followDeviceScreen) {
            warnings.add("自定义屏幕易与真实视口及 CSS 媒体查询矛盾")
        }
        if (fp.webglMetadataMode == WebGlMetaMode.CUSTOM) {
            warnings.add("自定义 GPU 文字列易与底层 WebGL 硬件能力冲突")
        }
        if (isFirefoxUa && fp.batterySpoofEnabled) {
            warnings.add("Android Firefox 原生关闭 Battery API，开启易暴露篡改")
        }
        if (fp.gyroscopeEnabled || fp.accelerometerEnabled) {
            warnings.add("合成传感器缺少硬件信任标记，强风控建议用真机原生传感器")
        }
        return warnings
    }

    val builtInDynamicProxyTemplates: List<DynamicProxyTemplate> = listOf(
        DynamicProxyTemplate(
            id = "tpl_arxlabs",
            name = "ArxLabs 动态住宅",
            providerName = "ArxLabs",
            protocol = ProxyProtocol.SOCKS5,
            host = "us.arxlabs.io",
            port = 3010,
            usernamePattern = "{user}-region-{COUNTRY}-sid-{session}-t-{ttl}",
            defaultCountry = "tr",
            defaultTtlMinutes = 30,
            notes = "同时支持 SOCKS5/HTTP，自动切换 -sid- 会话标识实现秒级换 IP",
            isBuiltIn = true
        ),
        DynamicProxyTemplate(
            id = "tpl_brightdata",
            name = "BrightData 动态住宅",
            providerName = "BrightData",
            protocol = ProxyProtocol.HTTP,
            host = "brd.superproxy.io",
            port = 22225,
            usernamePattern = "{user}-country-{country}-session-{session}",
            defaultCountry = "us",
            defaultTtlMinutes = 30,
            notes = "填写 brd-customer-xxx-zone-residential 作为基础用户名",
            isBuiltIn = true
        ),
        DynamicProxyTemplate(
            id = "tpl_oxylabs",
            name = "Oxylabs 动态住宅",
            providerName = "Oxylabs",
            protocol = ProxyProtocol.SOCKS5,
            host = "pr.oxylabs.io",
            port = 7777,
            usernamePattern = "customer-{user}-cc-{country}-sessid-{session}-sesstime-{ttl}",
            defaultCountry = "us",
            defaultTtlMinutes = 10,
            notes = "支持按国家与 sesstime 分钟级粘性会话",
            isBuiltIn = true
        ),
        DynamicProxyTemplate(
            id = "tpl_iproyal",
            name = "IPRoyal 住宅代理",
            providerName = "IPRoyal",
            protocol = ProxyProtocol.SOCKS5,
            host = "geo.iproyal.com",
            port = 12321,
            usernamePattern = "{user}",
            defaultCountry = "us",
            defaultTtlMinutes = 30,
            notes = "IPRoyal 通常在密码中携带 _country-us_session-xxx_lifetime-30m",
            isBuiltIn = true
        ),
        DynamicProxyTemplate(
            id = "tpl_lunaproxy",
            name = "LunaProxy / 922S5 动态住宅",
            providerName = "LunaProxy",
            protocol = ProxyProtocol.SOCKS5,
            host = "pr.lunaproxy.com",
            port = 12233,
            usernamePattern = "user-{user}-region-{country}-sessid-{session}-sesstime-{ttl}",
            defaultCountry = "us",
            defaultTtlMinutes = 30,
            notes = "适配 LunaProxy / 922S5 常见动态住宅网关格式",
            isBuiltIn = true
        ),
        DynamicProxyTemplate(
            id = "tpl_decodo",
            name = "Decodo (Smartproxy) 动态住宅",
            providerName = "Decodo",
            protocol = ProxyProtocol.SOCKS5,
            host = "gate.decodo.com",
            port = 7000,
            usernamePattern = "user-{user}-country-{country}-session-{session}-sessionduration-{ttl}",
            defaultCountry = "us",
            defaultTtlMinutes = 30,
            notes = "自动按环境分配独立粘性 session",
            isBuiltIn = true
        )
    )

    val commonTimezones: List<String> = listOf(
        "America/New_York",
        "America/Los_Angeles",
        "America/Chicago",
        "Europe/London",
        "Europe/Berlin",
        "Europe/Paris",
        "Europe/Istanbul",
        "Asia/Tokyo",
        "Asia/Singapore",
        "Asia/Hong_Kong",
        "Asia/Seoul",
        "Asia/Shanghai",
        "Australia/Sydney",
        "America/Sao_Paulo",
        "Asia/Dubai"
    )

    val commonCountries: List<Pair<String, String>> = listOf(
        "us" to "美国 (US)",
        "tr" to "土耳其 (TR)",
        "gb" to "英国 (GB)",
        "de" to "德国 (DE)",
        "fr" to "法国 (FR)",
        "jp" to "日本 (JP)",
        "sg" to "新加坡 (SG)",
        "hk" to "香港 (HK)",
        "kr" to "韩国 (KR)",
        "ca" to "加拿大 (CA)",
        "au" to "澳大利亚 (AU)",
        "br" to "巴西 (BR)",
        "id" to "印尼 (ID)",
        "th" to "泰国 (TH)",
        "vn" to "越南 (VN)",
        "my" to "马来西亚 (MY)"
    )

    fun languagesForCountry(countryCode: String): List<String> = when (countryCode.uppercase()) {
        "US" -> listOf("en-US", "en")
        "TR" -> listOf("tr-TR", "tr", "en-US")
        "GB" -> listOf("en-GB", "en")
        "CA" -> listOf("en-CA", "en", "fr-CA")
        "AU" -> listOf("en-AU", "en")
        "DE" -> listOf("de-DE", "de", "en-US")
        "FR" -> listOf("fr-FR", "fr", "en-US")
        "ES" -> listOf("es-ES", "es", "en-US")
        "IT" -> listOf("it-IT", "it", "en-US")
        "JP" -> listOf("ja-JP", "ja", "en-US")
        "KR" -> listOf("ko-KR", "ko", "en-US")
        "TW" -> listOf("zh-TW", "zh", "en-US")
        "HK" -> listOf("zh-HK", "zh-TW", "en-GB")
        "CN" -> listOf("zh-CN", "zh", "en-US")
        "SG" -> listOf("en-SG", "en", "zh-SG")
        "BR" -> listOf("pt-BR", "pt", "en-US")
        "ID" -> listOf("id-ID", "id", "en-US")
        "TH" -> listOf("th-TH", "th", "en-US")
        "VN" -> listOf("vi-VN", "vi", "en-US")
        "MY" -> listOf("ms-MY", "ms", "en-MY")
        "RU" -> listOf("ru-RU", "ru", "en-US")
        else -> listOf("en-US", "en")
    }

    /**
     * Deterministically jitters an IP city's lat/lng by ~300m–2.5km based on profile seed
     * so multiple profiles in the same city do not share exact GPS coordinates.
     */
    fun jitterCoordinates(lat: Double, lng: Double, seed: Long): Pair<Double, Double> {
        val rng = Random(seed xor 0x5F3759DFL)
        val distanceDeg = 0.003 + rng.nextDouble() * 0.018
        val angle = rng.nextDouble() * Math.PI * 2.0
        val newLat = (lat + distanceDeg * cos(angle)).coerceIn(-89.9, 89.9)
        val newLng = (lng + distanceDeg * sin(angle)).coerceIn(-179.9, 179.9)
        return newLat to newLng
    }

    val fingerprintCheckSites: List<Pair<String, String>> = listOf(
        "BrowserLeaks IP & WebRTC" to "https://browserleaks.com/ip",
        "BrowserLeaks Canvas/WebGL" to "https://browserleaks.com/canvas",
        "Iphey 环境一致性检测" to "https://iphey.com",
        "Pixelscan 反检测评分" to "https://pixelscan.net",
        "CreepJS 深度指纹检测" to "https://abrahamjuliot.github.io/creepjs/",
        "Whoer 匿名度与DNS检测" to "https://whoer.net"
    )
}
