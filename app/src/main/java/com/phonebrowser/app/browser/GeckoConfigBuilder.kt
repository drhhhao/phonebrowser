package com.phonebrowser.app.browser

import com.phonebrowser.app.BuildConfig
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.FingerprintConfig
import com.phonebrowser.app.data.model.GeoSpoofMode
import com.phonebrowser.app.data.model.ImageBlockMode
import com.phonebrowser.app.data.model.RuntimePayloadForExtension
import com.phonebrowser.app.data.model.SpoofMode
import com.phonebrowser.app.data.model.WebGlMetaMode
import com.phonebrowser.app.data.model.WebGpuMode
import com.phonebrowser.app.data.model.WebRtcMode
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.UUID

/**
 * Builds BOTH:
 * 1. GeckoView's startup YAML config (geckoview-config.yaml) with env.TZ, --profile, and prefs
 * 2. Firefox's native user.js inside the isolated profileDir so fresh ports/prefs ALWAYS override
 *    any persisted prefs.js values from previous launches.
 */
object GeckoConfigBuilder {

    private val coreAospFonts = listOf(
        "Roboto",
        "Noto Serif",
        "Droid Sans Mono",
        "Noto Color Emoji"
    )

    // Official GeckoView 153 Android defaults (verified in omni.ja arm64-v8a/greprefs.js):
    // keeping standard AOSP families & default sizes (16 / 12 / 0) avoids Rare Device /
    // fontPreferences & getComputedStyle(html).fontSize anomalies while layout.css.font-visibility=1
    // + sans-serif="Roboto" continues blocking OEM fonts (MiSans / MI Lan Pro VF) with zero tofu.
    private const val DEFAULT_AOSP_SERIF_FAMILY = "Noto Serif"
    private const val DEFAULT_AOSP_MONO_FAMILY = "Droid Sans Mono"
    private const val DEFAULT_FONT_VARIABLE_SIZE_PX = 16
    private const val DEFAULT_FONT_MONOSPACE_SIZE_PX = 12
    private const val DEFAULT_FONT_MINIMUM_SIZE_PX = 0
    private val fontLangGroups = listOf("x-western", "x-unicode")

    internal const val ACTIVE_LOCALES_FILE = "active_locales.txt"

    // Mainstream Android smartphone CSS viewport width bounds: live Fingerprint.com verification
    // on 1080x2400 confirmed 360x800 (3.0), 378x840 (2.8571), and 396x880 (2.7273) all pass with
    // Rare Device = Not detected, whereas 414x920 (2.6087) and 486x1080 (2.2222) trigger Rare Device.
    internal const val DEFAULT_PHYSICAL_WIDTH_PX = 1080
    internal const val MIN_REALISTIC_VIEWPORT_WIDTH_PX = 360
    internal const val MAX_REALISTIC_VIEWPORT_WIDTH_PX = 410

    private fun formatDprForApd(apd: Int): String {
        if (60 % apd == 0) return "${60 / apd}.0"
        return String.format(Locale.ROOT, "%.4f", 60.0 / apd).trimEnd('0').trimEnd('.')
    }

    /**
     * Computes exact integer app-units-per-device-pixel (`apd`, DPR = `60.0 / apd`) buckets for the
     * host device's physical portrait width so every resulting CSS viewport stays strictly inside
     * the empirically verified non-rare Android phone range (`360..410 CSS px`) with zero Gecko
     * quantization drift.
     *
     * On a `1080px` screen this yields 3 verified mainstream Android buckets:
     * `3.0` (`360px`), `2.8571` (`378px`), `2.7273` (`396px`).
     */
    internal fun deriveRealisticMobileDprBuckets(
        physicalWidthPx: Int = DEFAULT_PHYSICAL_WIDTH_PX
    ): List<String> {
        val effectiveWidth = if (physicalWidthPx > 0) physicalWidthPx else DEFAULT_PHYSICAL_WIDTH_PX
        val buckets = mutableListOf<String>()
        for (apd in 10..60) {
            val dpr = 60.0 / apd
            if (dpr !in 1.5..4.5) continue
            val cssWidth = Math.round(effectiveWidth * apd / 60.0).toInt()
            if (cssWidth in MIN_REALISTIC_VIEWPORT_WIDTH_PX..MAX_REALISTIC_VIEWPORT_WIDTH_PX) {
                buckets.add(formatDprForApd(apd))
            }
        }
        return buckets
    }

    internal val realisticMobileDprBuckets: List<String> =
        deriveRealisticMobileDprBuckets(DEFAULT_PHYSICAL_WIDTH_PX)

    // Gecko caps per-origin quota at min(fixedLimit * 1024 / 5, 10 GiB).
    // Sampling continuously in 15_000_000..52_400_000 KiB (~2.86..9.99 GiB per-origin) avoids
    // hitting the 10 GiB ceiling and yields realistic non-round storage quotas per profile.
    internal const val STORAGE_QUOTA_MIN_KIB = 15_000_000
    internal const val STORAGE_QUOTA_MAX_KIB = 52_400_000

    private val fallbackHardwareConcurrencyChoices = listOf(4, 6, 8)

    private fun mixSeed(seed: Long, salt: Long): Long {
        var z = seed + salt + -7046029254386353131L // SplitMix64 golden ratio increment
        z = (z xor (z ushr 30)) * -4658895280553007687L
        z = (z xor (z ushr 27)) * -7723592293110705685L
        return z xor (z ushr 31)
    }

    private fun seedIndex(seed: Long, salt: Long, size: Int): Int {
        return ((mixSeed(seed, salt) ushr 1) % size.toLong()).toInt()
    }

    // Exact locales bundled in GeckoView 153 omni.ja (res/multilocale.txt)
    private val geckoBundledLocales: Map<String, String> = listOf(
        "ach", "an", "ar", "ast", "az", "be", "bg", "bn", "br", "bs", "ca", "cak", "cs", "cy",
        "da", "de", "dsb", "el", "en-CA", "en-GB", "en-US", "eo", "es-AR", "es-CL", "es-ES",
        "es-MX", "et", "eu", "fa", "ff", "fi", "fr", "fy-NL", "ga-IE", "gd", "gl", "gn", "gu-IN",
        "he", "hi-IN", "hr", "hsb", "hu", "hy-AM", "ia", "id", "is", "it", "ja", "ka", "kab",
        "kk", "km", "kn", "ko", "lij", "lo", "lt", "ltg", "lv", "meh", "mix", "ml", "mr", "ms",
        "my", "nb-NO", "ne-NP", "nl", "nn-NO", "oc", "pa-IN", "pl", "pt-BR", "pt-PT", "rm", "ro",
        "ru", "sk", "sl", "son", "sq", "sr", "sv-SE", "ta", "te", "th", "tl", "tr", "trs", "uk",
        "ur", "uz", "vi", "wo", "xh", "zam", "zh-CN", "zh-TW"
    ).associateBy { it.lowercase(Locale.ROOT) }

    /**
     * Resolves a BCP-47 tag (e.g. "tr-TR", "de-DE", "en-US") to the bundled canonical locale in
     * GeckoView 153's `multilocale.txt` for `intl.locale.requested` (e.g. `"tr"` for `"tr-TR"`).
     */
    fun resolveGeckoCanonicalLocale(rawTag: String): String {
        val clean = rawTag.trim().replace('_', '-')
        if (clean.isEmpty()) return "en-US"
        geckoBundledLocales[clean.lowercase(Locale.ROOT)]?.let { return it }
        val base = clean.substringBefore('-').lowercase(Locale.ROOT)
        geckoBundledLocales[base]?.let { return it }
        return when (base) {
            "en" -> if (clean.endsWith("-AU", true) || clean.endsWith("-NZ", true) || clean.endsWith("-SG", true)) "en-GB" else "en-US"
            "es" -> "es-ES"
            "pt" -> "pt-BR"
            "zh" -> if (clean.endsWith("-HK", true) || clean.endsWith("-MO", true) || clean.endsWith("-TW", true)) "zh-TW" else "zh-CN"
            "sv" -> "sv-SE"
            "nb", "no" -> "nb-NO"
            "nn" -> "nn-NO"
            "hi" -> "hi-IN"
            "fil" -> "tl"
            else -> "en-US"
        }
    }

    /**
     * Normalizes and orders a profile's language list while preserving the full regional BCP-47
     * primary tag (e.g. `"tr-TR"`, `"de-DE"`, `"en-US"`) just like authentic Firefox for Android
     * (Fenix). Paired with [resolveGeckoCanonicalLocale] in `intl.locale.requested`,
     * `intl.regional_prefs.use_os_locales = false`, and process `LocaleList.setDefault(...)` before
     * `GeckoRuntime.create()`, `navigator.language`, `Accept-Language`, and SpiderMonkey `Intl` all
     * resolve identically to `"tr-TR"` without host-locale leaks.
     */
    fun alignLanguagesToGeckoLocales(rawLanguages: List<String>, displayLocale: String = ""): List<String> {
        fun cleanTag(raw: String): String = raw.trim().replace('_', '-')
        val rawCleaned = rawLanguages.map(::cleanTag).filter { it.isNotEmpty() }
        val primarySeed = cleanTag(displayLocale)
            .ifBlank { rawCleaned.firstOrNull().orEmpty() }
            .ifBlank { "en-US" }

        val out = mutableListOf<String>()
        val seen = HashSet<String>()
        fun addUnique(tag: String) {
            if (tag.isNotEmpty() && seen.add(tag.lowercase(Locale.ROOT))) {
                out.add(tag)
            }
        }

        addUnique(primarySeed)
        val baseLang = primarySeed.substringBefore('-')
        if (baseLang.isNotEmpty() &&
            !baseLang.equals(primarySeed, ignoreCase = true) &&
            rawCleaned.none { it.equals(baseLang, ignoreCase = true) }
        ) {
            addUnique(baseLang)
        }
        for (tag in rawCleaned) {
            addUnique(tag)
        }
        return out
    }

    internal fun deriveAppVersionOverride(userAgent: String): String {
        val ua = userAgent.trim()
        if (ua.isEmpty()) return "5.0 (Android 10)"
        if (ua.contains("Firefox/") && ua.contains("Android")) {
            val androidToken = Regex("""Android\s+[0-9.]+""").find(ua)?.value ?: "Android 10"
            return "5.0 ($androidToken)"
        }
        return ua.removePrefix("Mozilla/").ifBlank { "5.0 (Android 10)" }
    }

    /**
     * Stock GeckoView 153's FPP (`nsRFPService::GetBrowsingSessionKey`) stores session keys only in
     * RAM (fresh UUID per `:browser0` restart), injects 13% rgba pixel noise flagged red by CreepJS,
     * and (with `+WebGLRenderCapability`) contradicts genuine Adreno limits. Keep stock FPP off so
     * Canvas & WebGL hashes stay 100% restart-stable with zero CreepJS noise red flags.
     */
    @Suppress("UNUSED_PARAMETER")
    internal fun buildFppOverrides(fp: FingerprintConfig): String? = null

    internal data class FontMetricsProfile(
        val serifFamily: String,
        val monospaceFamily: String,
        val variableSizePx: Int,
        val monospaceSizePx: Int,
        val minimumSizePx: Int
    )

    @Suppress("UNUSED_PARAMETER")
    internal fun deriveFontMetricsProfile(fp: FingerprintConfig): FontMetricsProfile {
        return FontMetricsProfile(
            serifFamily = DEFAULT_AOSP_SERIF_FAMILY,
            monospaceFamily = DEFAULT_AOSP_MONO_FAMILY,
            variableSizePx = DEFAULT_FONT_VARIABLE_SIZE_PX,
            monospaceSizePx = DEFAULT_FONT_MONOSPACE_SIZE_PX,
            minimumSizePx = DEFAULT_FONT_MINIMUM_SIZE_PX
        )
    }

    internal fun deriveDevPixelsPerPx(
        fp: FingerprintConfig,
        physicalWidthPx: Int = DEFAULT_PHYSICAL_WIDTH_PX
    ): String {
        if (!fp.followDeviceScreen && fp.devicePixelRatio in 1.0..5.0) {
            return fp.devicePixelRatio.toString()
        }
        val buckets = deriveRealisticMobileDprBuckets(physicalWidthPx)
        if (buckets.isEmpty()) return "-1.0"
        return buckets[seedIndex(fp.seed, 0x201L, buckets.size)]
    }

    internal fun deriveAudioSampleRate(fp: FingerprintConfig): Int {
        if (fp.audioMode != SpoofMode.NOISE) return 0
        return if (seedIndex(fp.seed, 0x301L, 2) == 0) 44100 else 48000
    }

    internal fun deriveStorageQuotaFixedLimitKb(seed: Long): Int {
        val span = (STORAGE_QUOTA_MAX_KIB - STORAGE_QUOTA_MIN_KIB + 1).toLong()
        var kib = STORAGE_QUOTA_MIN_KIB + ((mixSeed(seed, 0x401L) ushr 1) % span).toInt()
        if (kib % 1024 == 0) {
            kib = if (kib + 37 <= STORAGE_QUOTA_MAX_KIB) kib + 37 else kib - 37
        }
        return kib
    }

    internal fun deriveHardwareConcurrency(fp: FingerprintConfig): Int {
        return if (fp.hardwareConcurrency in 1..64) {
            fp.hardwareConcurrency
        } else {
            fallbackHardwareConcurrencyChoices[seedIndex(fp.seed, 0x501L, fallbackHardwareConcurrencyChoices.size)]
        }
    }

    internal fun deriveWebGlMsaaSamples(fp: FingerprintConfig): Int {
        return if (fp.webglImageMode == SpoofMode.NOISE && fp.webglMetadataMode != WebGlMetaMode.DISABLED) {
            if (seedIndex(fp.seed, 0x601L, 2) == 0) 2 else 4
        } else {
            4
        }
    }

    // Authentic Android Firefox defaults to prefers-reduced-motion: no-preference (0).
    // Explicitly emitting 0 also clears stale `1` values persisted in older profiles' prefs.js.
    @Suppress("UNUSED_PARAMETER")
    internal fun derivePrefersReducedMotion(seed: Long): Int = 0

    private fun collectPrefs(
        profile: BrowserProfile,
        payload: RuntimePayloadForExtension,
        physicalWidthPx: Int = DEFAULT_PHYSICAL_WIDTH_PX,
        isDebugBuild: Boolean = BuildConfig.DEBUG
    ): LinkedHashMap<String, Any> {
        val fp = profile.fingerprint
        val binding = profile.proxyBinding
        val alignedLanguages = alignLanguagesToGeckoLocales(
            payload.effectiveLanguages,
            payload.effectiveDisplayLanguage
        )
        val acceptLang = alignedLanguages.joinToString(", ")
        val primaryLocale = alignedLanguages.firstOrNull()?.takeIf { it.isNotBlank() }
        val isFirefoxUa = fp.userAgent.contains("Firefox/")
        val prefs = LinkedHashMap<String, Any>()

        // 1. Proxy & Zero-Leak Network Stack (route through profile's LocalSocks5Server)
        if (payload.localProxyPort in 1..65535) {
            prefs["network.proxy.type"] = 1
            prefs["network.proxy.socks"] = "127.0.0.1"
            prefs["network.proxy.socks_port"] = payload.localProxyPort
            prefs["network.proxy.socks_version"] = 5
            prefs["network.proxy.socks_remote_dns"] = binding.remoteDns
            prefs["network.proxy.no_proxies_on"] = ""
            prefs["network.proxy.allow_hijacking_localhost"] = false
            prefs["network.proxy.share_proxy_settings"] = false
        } else {
            prefs["network.proxy.type"] = 0
        }

        // Prevent DNS / UDP / HTTP3 leaks
        prefs["network.http.http3.enabled"] = !binding.disableQuic
        prefs["network.dns.disablePrefetch"] = true
        prefs["network.prefetch-next"] = false
        prefs["network.trr.mode"] = 5

        // 1b. Disable stock GeckoView ephemeral RAM-key FPP randomization (explicitly written so
        // stale prefs.js entries from older launches are always cleared)
        val fppOverrides = buildFppOverrides(fp)
        if (fppOverrides != null) {
            prefs["privacy.fingerprintingProtection"] = true
            prefs["privacy.fingerprintingProtection.pbmode"] = true
            prefs["privacy.fingerprintingProtection.overrides"] = fppOverrides
        } else {
            prefs["privacy.fingerprintingProtection"] = false
            prefs["privacy.fingerprintingProtection.pbmode"] = false
            prefs["privacy.fingerprintingProtection.overrides"] = ""
        }
        prefs["privacy.fingerprintingProtection.remoteOverrides.enabled"] = false
        prefs["privacy.resistFingerprinting"] = false
        prefs["privacy.trackingprotection.fingerprinting.enabled"] = false
        prefs["privacy.trackingprotection.enabled"] = false

        // 1c. Native C++ OS Font Visibility (Base=1) + Per-Profile Generic Font Metrics
        // Keep font.system.whitelist="" in NOISE mode so gfxUserFontSet.cpp enables src: local()
        // (restoring CreepJS 7/51) while layout.css.font-visibility=1 blocks all OEM fonts (MiSans,
        // MI Lan Pro VF) at User=3 and retains all 170+ Base AOSP/Noto scripts (zero tofu!).
        when (fp.fontsMode) {
            SpoofMode.NOISE -> {
                val metrics = deriveFontMetricsProfile(fp)
                prefs["font.system.whitelist"] = ""
                prefs["layout.css.font-visibility"] = 1
                // Belt-and-suspenders against MIUI miui_fonts.xml (lang=zh -> MiSansL3.otf)
                prefs["font.name.sans-serif.zh-CN"] = "Roboto"
                for (langGroup in fontLangGroups) {
                    // Always force sans-serif to Roboto so MIUI's miui_fonts.xml cannot alias to MI Lan Pro VF
                    prefs["font.name.sans-serif.$langGroup"] = "Roboto"
                    prefs["font.name.serif.$langGroup"] = metrics.serifFamily
                    prefs["font.name.monospace.$langGroup"] = metrics.monospaceFamily
                    prefs["font.size.variable.$langGroup"] = metrics.variableSizePx
                    prefs["font.size.monospace.$langGroup"] = metrics.monospaceSizePx
                    prefs["font.minimum-size.$langGroup"] = metrics.minimumSizePx
                }
            }
            SpoofMode.BLOCK -> {
                val customList = fp.allowedFonts
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .ifEmpty { coreAospFonts }
                val hasRoboto = customList.any { it.equals("Roboto", ignoreCase = true) }
                prefs["font.system.whitelist"] = customList.joinToString(",")
                prefs["layout.css.font-visibility"] = 1
                prefs["font.name.sans-serif.zh-CN"] = if (hasRoboto) "Roboto" else ""
                for (langGroup in fontLangGroups) {
                    prefs["font.name.sans-serif.$langGroup"] = if (hasRoboto) "Roboto" else ""
                    prefs["font.name.serif.$langGroup"] = ""
                    prefs["font.name.monospace.$langGroup"] = ""
                    prefs["font.size.variable.$langGroup"] = 16
                    prefs["font.size.monospace.$langGroup"] = 12
                    prefs["font.minimum-size.$langGroup"] = 0
                }
            }
            SpoofMode.REAL -> {
                prefs["font.system.whitelist"] = ""
                prefs["layout.css.font-visibility"] = 3
                prefs["font.name.sans-serif.zh-CN"] = ""
                for (langGroup in fontLangGroups) {
                    prefs["font.name.sans-serif.$langGroup"] = ""
                    prefs["font.name.serif.$langGroup"] = ""
                    prefs["font.name.monospace.$langGroup"] = ""
                    prefs["font.size.variable.$langGroup"] = 16
                    prefs["font.size.monospace.$langGroup"] = 12
                    prefs["font.minimum-size.$langGroup"] = 0
                }
            }
        }

        // 1d. Native C++ Screen / DPR, Audio Sample Rate, Storage Quota & Reduced Motion
        prefs["layout.css.devPixelsPerPx"] = deriveDevPixelsPerPx(fp, physicalWidthPx)
        prefs["media.cubeb.force_sample_rate"] = deriveAudioSampleRate(fp)
        prefs["dom.quotaManager.temporaryStorage.fixedLimit"] = deriveStorageQuotaFixedLimitKb(fp.seed)
        prefs["ui.prefersReducedMotion"] = derivePrefersReducedMotion(fp.seed)

        // 2. Identity & Locale at engine C++ layer (always active, including in zeroJsHookMode)
        // Aligns userAgent, appVersion, platform, and oscpu across HTTP headers, window, iframes, and all Workers.
        if (fp.userAgent.isNotBlank()) {
            prefs["general.useragent.override"] = fp.userAgent
            prefs["general.appversion.override"] = deriveAppVersionOverride(fp.userAgent)
        }
        if (fp.platform.isNotBlank()) {
            prefs["general.platform.override"] = fp.platform
            if (isFirefoxUa) {
                prefs["general.oscpu.override"] = fp.platform
            }
        }
        if (acceptLang.isNotBlank()) {
            prefs["intl.accept_languages"] = acceptLang
        }
        if (primaryLocale != null) {
            prefs["intl.locale.requested"] = resolveGeckoCanonicalLocale(primaryLocale)
            // Keep use_os_locales = false; BrowserActivity sets process LocaleList.setDefault()
            // before GeckoRuntime.create(), so Gecko's LocaleService matches OSPreferences against
            // the bundled appLocale (e.g. LanguagesMatch("tr", "tr-TR") == true -> Intl = "tr-TR"),
            // matching official Android Firefox (Fenix) with zero host-locale leakage.
            prefs["intl.regional_prefs.use_os_locales"] = false
        }
        prefs["privacy.donottrackheader.enabled"] = fp.doNotTrack
        prefs["dom.webdriver.enabled"] = false

        // 3. WebRTC Anti-Leak Policy (enforced at C++ ICE layer, preventing TUN/VPN NIC leakage in getStats())
        when (fp.webRtcMode) {
            WebRtcMode.DISABLED -> {
                prefs["media.peerconnection.enabled"] = false
            }
            WebRtcMode.PROXY_ONLY -> {
                prefs["media.peerconnection.enabled"] = true
                prefs["media.peerconnection.ice.proxy_only"] = true
                prefs["media.peerconnection.ice.proxy_only_if_behind_proxy"] = true
                prefs["media.peerconnection.ice.default_address_only"] = true
                prefs["media.peerconnection.ice.no_host"] = true
                prefs["media.peerconnection.ice.relay_only"] = true
                prefs["media.peerconnection.ice.obfuscate_host_addresses"] = true
            }
            WebRtcMode.REPLACE -> {
                prefs["media.peerconnection.enabled"] = true
                // Enforce proxy_only + relay_only at C++ ICE layer so system VPN/TUN interfaces
                // (e.g. 198.18.0.1) are never enumerated into RTCPeerConnection.getStats() local-candidate entries.
                prefs["media.peerconnection.ice.proxy_only"] = true
                prefs["media.peerconnection.ice.proxy_only_if_behind_proxy"] = true
                prefs["media.peerconnection.ice.default_address_only"] = true
                prefs["media.peerconnection.ice.no_host"] = true
                prefs["media.peerconnection.ice.relay_only"] = true
                prefs["media.peerconnection.ice.obfuscate_host_addresses"] = true
            }
            WebRtcMode.REAL -> {
                prefs["media.peerconnection.enabled"] = true
                prefs["media.peerconnection.ice.proxy_only"] = false
                prefs["media.peerconnection.ice.proxy_only_if_behind_proxy"] = false
                prefs["media.peerconnection.ice.default_address_only"] = false
                prefs["media.peerconnection.ice.no_host"] = false
                prefs["media.peerconnection.ice.relay_only"] = false
                prefs["media.peerconnection.ice.obfuscate_host_addresses"] = true
            }
        }

        // 4. Native Geolocation Provider (never enable Mozilla's automation test-harness flag!)
        when (fp.geoMode) {
            GeoSpoofMode.DENY -> {
                prefs["geo.enabled"] = false
                prefs["geo.prompt.testing"] = false
                prefs["geo.prompt.testing.allow"] = false
            }
            GeoSpoofMode.ASK -> {
                prefs["geo.enabled"] = true
                prefs["geo.prompt.testing"] = false
                prefs["geo.prompt.testing.allow"] = false
            }
            GeoSpoofMode.FOLLOW_IP, GeoSpoofMode.CUSTOM -> {
                // Percent-encode JSON quotes (%22) so GeckoView's $MOZ_DEFAULT_PREFS serializer
                // never emits unescaped quotes inside pref("geo.provider.network.url", "...").
                val geoJsonEncoded = "{%22location%22:{%22lat%22:${payload.effectiveGeoLat},%22lng%22:${payload.effectiveGeoLng}},%22accuracy%22:${payload.effectiveGeoAccuracy}}"
                prefs["geo.enabled"] = true
                prefs["geo.provider.network.url"] = "data:application/json,$geoJsonEncoded"
                // Never enable geo.prompt.testing=true (causes Permissions.query('geolocation') to return 'granted'
                // on brand-new origins); BrowserActivity's PermissionDelegate handles real prompt UI.
                prefs["geo.prompt.testing"] = false
                prefs["geo.prompt.testing.allow"] = false
            }
        }

        // 5. WebGL & Hardware Engine Prefs (explicitly reset stale overrides in REAL mode!)
        when (fp.webglMetadataMode) {
            WebGlMetaMode.DISABLED -> {
                prefs["webgl.disabled"] = true
            }
            WebGlMetaMode.CUSTOM -> {
                prefs["webgl.disabled"] = false
                prefs["webgl.enable-debug-renderer-info"] = true
                prefs["webgl.override-unmasked-vendor"] = fp.webglVendor
                prefs["webgl.override-unmasked-renderer"] = fp.webglRenderer
            }
            WebGlMetaMode.REAL -> {
                prefs["webgl.disabled"] = false
                prefs["webgl.enable-debug-renderer-info"] = true
                prefs["webgl.override-unmasked-vendor"] = ""
                prefs["webgl.override-unmasked-renderer"] = ""
            }
        }
        // Vary WebGL MSAA samples deterministically per profile seed when WebGL image noise is enabled
        // so WebGL shader/antialiasing rendering differs at the C++ engine layer without JS hooks.
        prefs["webgl.msaa-samples"] = deriveWebGlMsaaSamples(fp)
        prefs["webgl.default-antialias"] = true

        prefs["dom.maxHardwareConcurrency"] = deriveHardwareConcurrency(fp)
        // Standard Android Firefox has dom.battery.enabled = false (navigator.getBattery === undefined).
        // Never expose Battery API on Firefox UA so anti-bot detectors cannot flag a non-standard Firefox build.
        prefs["dom.battery.enabled"] = !isFirefoxUa && fp.batterySpoofEnabled

        // 6. WebGPU, Hardware Acceleration & Window Preferences (always reset stale prefs)
        // Stock Firefox Android Release does not expose a working WebGPU adapter; keep dom.webgpu.enabled=false
        // unless explicitly requested via WebGpuMode.REAL so navigator.gpu isn't an adapter-less stub.
        prefs["dom.webgpu.enabled"] = fp.webGpuMode == WebGpuMode.REAL
        prefs["layers.acceleration.disabled"] = !fp.hardwareAcceleration
        prefs["gfx.webrender.software"] = !fp.hardwareAcceleration

        val winPrefs = payload.preferences
        prefs["media.volume_scale"] = if (winPrefs.forbidAudio) "0.0" else "1.0"
        if (winPrefs.forbidVideo) {
            prefs["media.autoplay.default"] = 5
            prefs["media.autoplay.blocking_policy"] = 2
        } else {
            prefs["media.autoplay.default"] = 1
            prefs["media.autoplay.blocking_policy"] = 0
        }
        prefs["permissions.default.image"] = if (winPrefs.imageBlockMode == ImageBlockMode.BLOCK_ALL) 2 else 1
        prefs["signon.rememberSignons"] = !winPrefs.forbidSavePassword
        prefs["signon.autofillForms"] = !winPrefs.forbidSavePassword
        prefs["places.history.enabled"] = winPrefs.saveHistory
        // Keep built-in WebExtension in-process (mirrors GeckoRuntimeSettings.Builder.extensionsProcessEnabled(false))
        // so Gecko skips spawning a separate :tab extension process while preserving 100% webRequestBlocking & cookies APIs.
        prefs["extensions.webextensions.remote"] = false

        // 7. Process & Memory Hygiene (dual-written to YAML & user.js so stale prefs.js never lingers)
        // Disable speculative prelaunched/kept-alive idle content, extension & privilegedabout child processes.
        prefs["dom.ipc.processPrelaunch.enabled"] = false
        prefs["dom.ipc.keepProcessesAlive.web"] = 0
        prefs["dom.ipc.keepProcessesAlive.extension"] = 0
        prefs["dom.ipc.keepProcessesAlive.privilegedabout"] = 0
        // Disable Gecko logcat console forwarding in Release builds; explicitly set true in Debug
        // so switching between debug and release builds never leaves stale values in prefs.js.
        prefs["consoleservice.logcat"] = isDebugBuild
        prefs["devtools.console.stdout.chrome"] = isDebugBuild
        // Disable C++ AppShutdown::MaybeFastShutdown (_exit(0)) so GeckoRuntime.shutdown() returns
        // cleanly from GeckoLoader.nativeRun() and invokes GeckoRuntime.Delegate.onShutdown() after
        // XPCOM flush, allowing BrowserActivity to send POST /slot_closed and finishAndRemoveTask().
        prefs["toolkit.shutdown.fastShutdownStage"] = 0

        return prefs
    }

    fun buildYaml(
        profile: BrowserProfile,
        payload: RuntimePayloadForExtension,
        profileDir: File,
        physicalWidthPx: Int = DEFAULT_PHYSICAL_WIDTH_PX,
        isDebugBuild: Boolean = BuildConfig.DEBUG
    ): String {
        val prefs = collectPrefs(profile, payload, physicalWidthPx, isDebugBuild)
        val sb = StringBuilder()
        sb.appendLine("# Auto-generated per-profile GeckoView engine config")
        sb.appendLine("env:")
        sb.appendLine("  TZ: ${yamlString(payload.effectiveTimezone)}")
        sb.appendLine()
        sb.appendLine("args:")
        sb.appendLine("  - \"--profile\"")
        sb.appendLine("  - ${yamlString(profileDir.absolutePath)}")
        sb.appendLine()
        sb.appendLine("prefs:")
        for ((k, v) in prefs) {
            val formatted = when (v) {
                is String -> yamlString(v)
                else -> v.toString()
            }
            sb.appendLine("  $k: $formatted")
        }
        return sb.toString()
    }

    fun buildUserJs(
        profile: BrowserProfile,
        payload: RuntimePayloadForExtension,
        physicalWidthPx: Int = DEFAULT_PHYSICAL_WIDTH_PX,
        isDebugBuild: Boolean = BuildConfig.DEBUG
    ): String {
        val prefs = collectPrefs(profile, payload, physicalWidthPx, isDebugBuild)
        val sb = StringBuilder()
        sb.appendLine("// Auto-generated per-profile Gecko user.js (overrides stale prefs.js)")
        for ((k, v) in prefs) {
            val formatted = when (v) {
                is String -> yamlString(v)
                else -> v.toString()
            }
            sb.appendLine("user_pref(${yamlString(k)}, $formatted);")
        }
        return sb.toString()
    }

    fun writeActiveLocalesFile(filesDir: File, locales: List<String>) {
        val cleaned = locales.map { it.trim().replace('_', '-') }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return
        val dir = File(filesDir, "gecko_configs")
        if (!dir.exists()) dir.mkdirs()
        writeTextAtomic(File(dir, ACTIVE_LOCALES_FILE), cleaned.joinToString(","))
    }

    private fun writeTextAtomic(target: File, content: String) {
        val parent = target.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val tmp = File(parent, "${target.name}.${UUID.randomUUID().toString().take(8)}.tmp")
        try {
            tmp.writeText(content, Charsets.UTF_8)
            val movedAtomically = runCatching {
                Files.move(
                    tmp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
                true
            }.getOrDefault(false)
            if (!movedAtomically && !tmp.renameTo(target)) {
                val movedReplace = runCatching {
                    Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                    true
                }.getOrDefault(false)
                if (!movedReplace) {
                    if (target.exists()) target.delete()
                    if (!tmp.renameTo(target)) {
                        target.writeText(content, Charsets.UTF_8)
                    }
                }
            }
        } finally {
            if (tmp.exists()) runCatching { tmp.delete() }
        }
    }

    fun readActiveLocalesFile(filesDir: File): List<String> {
        val file = File(File(filesDir, "gecko_configs"), ACTIVE_LOCALES_FILE)
        if (!file.isFile) return emptyList()
        return file.readText(Charsets.UTF_8)
            .split(',')
            .map { it.trim().replace('_', '-') }
            .filter { it.isNotEmpty() }
    }

    fun writeConfigFile(
        filesDir: File,
        profile: BrowserProfile,
        payload: RuntimePayloadForExtension,
        profileDir: File,
        physicalWidthPx: Int = DEFAULT_PHYSICAL_WIDTH_PX,
        isDebugBuild: Boolean = BuildConfig.DEBUG
    ): File {
        if (!profileDir.exists()) profileDir.mkdirs()
        // Write user.js inside the isolated Gecko profile directory
        File(profileDir, "user.js").writeText(
            buildUserJs(profile, payload, physicalWidthPx, isDebugBuild),
            Charsets.UTF_8
        )

        val dir = File(filesDir, "gecko_configs")
        if (!dir.exists()) dir.mkdirs()
        // Persist active profile locales before :browser0 and its :tab_* content child processes boot,
        // so PhoneBrowserApp.onCreate() applies LocaleList.setDefault() in every Gecko child process.
        val orderedLocales = alignLanguagesToGeckoLocales(
            payload.effectiveLanguages,
            payload.effectiveDisplayLanguage
        )
        writeActiveLocalesFile(filesDir, orderedLocales)

        val file = File(dir, "${profile.id}.yaml")
        file.writeText(
            buildYaml(profile, payload, profileDir, physicalWidthPx, isDebugBuild),
            Charsets.UTF_8
        )
        return file
    }

    internal fun yamlString(raw: String): String {
        val escaped = raw
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "")
        return "\"$escaped\""
    }
}
