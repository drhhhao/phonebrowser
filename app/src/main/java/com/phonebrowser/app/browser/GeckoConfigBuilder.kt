package com.phonebrowser.app.browser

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
import java.util.Locale
import java.util.Random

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

    // Real AOSP fonts (zero OEM brand fonts such as MiSans / SamsungOne / HarmonyOS Sans)
    private val optionalAospFonts = listOf(
        "Droid Sans",
        "Roboto Condensed",
        "Noto Sans",
        "Cutive Mono",
        "Coming Soon",
        "Dancing Script",
        "Carrois Gothic SC",
        "Noto Sans Devanagari",
        "Noto Sans Arabic",
        "Noto Sans Hebrew",
        "Noto Sans Thai",
        "Noto Sans Symbols",
        "Noto Sans Symbols2",
        "Noto Sans Canadian Aboriginal",
        "Noto Sans Gunjala Gondi",
        "Noto Sans Masaram Gondi",
        "Noto Serif Yezidi"
    )

    // Realistic mainstream Android mobile DPR buckets (produce 360-432px CSS viewports on 1080px displays)
    private val realisticMobileDprBuckets = listOf(
        "2.5",
        "2.625",
        "2.75",
        "2.8125",
        "3.0"
    )

    // Realistic Android temporary storage pool limits in KiB (per-origin quota = pool / 5 -> 4 GiB .. 12 GiB)
    private val realisticStorageQuotaKiB = listOf(
        20_971_520,
        31_457_280,
        41_943_040,
        52_428_800,
        62_914_560
    )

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
     * Resolves a BCP-47 tag (e.g. "tr-TR", "de-DE", "en-US") to the exact locale tag GeckoView 153
     * actually resolves in SpiderMonkey Intl when `intl.regional_prefs.use_os_locales = false`.
     * Aligning `navigator.language` / `Accept-Language` with this canonical locale eliminates
     * cross-API locale mismatches (e.g. `navigator.language = "tr-TR"` vs `Intl = "tr"`).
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
     * Aligns an ordered language list so the primary tag matches GeckoView's bundled Intl locale
     * (preventing navigator.language vs Intl.DateTimeFormat().resolvedOptions().locale mismatch).
     */
    fun alignLanguagesToGeckoLocales(rawLanguages: List<String>, displayLocale: String = ""): List<String> {
        val primarySeed = displayLocale.ifBlank { rawLanguages.firstOrNull().orEmpty() }.ifBlank { "en-US" }
        val canonicalPrimary = resolveGeckoCanonicalLocale(primarySeed)
        val out = mutableListOf(canonicalPrimary)
        val seen = HashSet<String>().apply { add(canonicalPrimary.lowercase(Locale.ROOT)) }
        for (raw in rawLanguages) {
            val clean = raw.trim()
            if (clean.isEmpty()) continue
            val lower = clean.lowercase(Locale.ROOT)
            if (seen.add(lower)) {
                out.add(clean)
            }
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

    internal fun buildFppOverrides(fp: FingerprintConfig): String? {
        val targets = mutableListOf<String>()
        if (fp.canvasMode == SpoofMode.NOISE) {
            targets.add("+CanvasRandomization")
        }
        if (fp.webglImageMode == SpoofMode.NOISE) {
            targets.add("+WebGLRandomization")
        }
        if (targets.isEmpty()) return null
        // Per-seed deterministic toggles of native Gecko C++ FPP targets so profiles on the same
        // physical device produce genuinely distinct Math, WebGL capability, Audio, and Touch profiles
        // with zero JS hooks.
        if (((fp.seed ushr 3) and 1L) == 1L) {
            targets.add("+JSMathFdlibm")
        }
        if (fp.webglImageMode == SpoofMode.NOISE && ((fp.seed ushr 5) and 1L) == 1L) {
            targets.add("+WebGLRenderCapability")
        }
        if (fp.audioMode == SpoofMode.NOISE && ((fp.seed ushr 9) and 1L) == 1L) {
            targets.add("+AudioContext")
            targets.add("+AudioSampleRate")
        }
        if (((fp.seed ushr 13) and 1L) == 1L) {
            targets.add("+MaxTouchPointsCollapse")
        }
        return (listOf("-AllTargets") + targets).joinToString(",")
    }

    internal data class FontMetricsProfile(
        val serifFamily: String,
        val monospaceFamily: String,
        val variableSizePx: Int,
        val fixedSizePx: Int
    )

    internal fun deriveFontMetricsProfile(fp: FingerprintConfig): FontMetricsProfile {
        val serifChoices = listOf("Noto Serif", "Droid Sans")
        val monoChoices = listOf("Droid Sans Mono", "Cutive Mono")
        val varSizes = listOf(15, 16, 17)
        val fixedSizes = listOf(12, 13, 14)
        val sIdx = ((fp.seed ushr 21) and 0x7FFFFFFFL).toInt() % serifChoices.size
        val mIdx = ((fp.seed ushr 23) and 0x7FFFFFFFL).toInt() % monoChoices.size
        val vIdx = ((fp.seed ushr 25) and 0x7FFFFFFFL).toInt() % varSizes.size
        val fIdx = ((fp.seed ushr 27) and 0x7FFFFFFFL).toInt() % fixedSizes.size
        return FontMetricsProfile(
            serifFamily = serifChoices[sIdx],
            monospaceFamily = monoChoices[mIdx],
            variableSizePx = varSizes[vIdx],
            fixedSizePx = fixedSizes[fIdx]
        )
    }

    internal fun buildFontWhitelist(fp: FingerprintConfig, primaryLocale: String?): String {
        val localeLower = primaryLocale.orEmpty().trim().lowercase(Locale.ROOT)
        val localeFonts = buildList {
            when {
                localeLower.startsWith("zh-tw") || localeLower.startsWith("zh-hk") -> add("Noto Sans CJK TC")
                localeLower.startsWith("zh") -> add("Noto Sans CJK SC")
                localeLower.startsWith("ja") -> add("Noto Sans CJK JP")
                localeLower.startsWith("ko") -> add("Noto Sans CJK KR")
            }
        }
        val metrics = deriveFontMetricsProfile(fp)
        val selected = LinkedHashSet<String>()
        selected.addAll(coreAospFonts)
        selected.add(metrics.serifFamily)
        selected.add(metrics.monospaceFamily)
        selected.addAll(localeFonts)

        val rng = Random(fp.seed xor 0x464F4E54_53454544L)
        val chosenOptional = mutableListOf<String>()
        for (font in optionalAospFonts) {
            if (rng.nextBoolean()) {
                chosenOptional.add(font)
            }
        }
        // Guarantee a realistic non-trivial subset (at least 4 optional AOSP fonts)
        if (chosenOptional.size < 4) {
            val remaining = optionalAospFonts.filterNot { it in chosenOptional }
            val shuffled = remaining.toMutableList()
            for (i in shuffled.lastIndex downTo 1) {
                val j = rng.nextInt(i + 1)
                val tmp = shuffled[i]
                shuffled[i] = shuffled[j]
                shuffled[j] = tmp
            }
            for (font in shuffled) {
                chosenOptional.add(font)
                if (chosenOptional.size >= 4) break
            }
        }
        selected.addAll(chosenOptional)
        return selected.joinToString(",")
    }

    internal fun deriveDevPixelsPerPx(fp: FingerprintConfig): String {
        if (!fp.followDeviceScreen && fp.devicePixelRatio in 1.0..5.0) {
            return fp.devicePixelRatio.toString()
        }
        val idx = ((fp.seed ushr 11) and 0x7FFFFFFFL).toInt() % realisticMobileDprBuckets.size
        return realisticMobileDprBuckets[idx]
    }

    internal fun deriveAudioSampleRate(fp: FingerprintConfig): Int {
        if (fp.audioMode != SpoofMode.NOISE) return 0
        return if (((fp.seed ushr 7) and 1L) == 0L) 44100 else 48000
    }

    internal fun deriveStorageQuotaFixedLimitKb(seed: Long): Int {
        val idx = ((seed ushr 17) and 0x7FFFFFFFL).toInt() % realisticStorageQuotaKiB.size
        return realisticStorageQuotaKiB[idx]
    }

    private fun collectPrefs(
        profile: BrowserProfile,
        payload: RuntimePayloadForExtension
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

        // 1b. Native C++ GeckoView 153 Fingerprinting Protection (FPP) for Canvas & WebGL
        // Runs 100% in C++ across Main Thread, iframes, OffscreenCanvas, and all 4 Worker types
        // (URL / Blob / Shared / ServiceWorker) with zero JS hook footprint.
        val fppOverrides = buildFppOverrides(fp)
        if (fppOverrides != null) {
            prefs["privacy.fingerprintingProtection"] = true
            prefs["privacy.fingerprintingProtection.pbmode"] = true
            prefs["privacy.fingerprintingProtection.overrides"] = fppOverrides
            prefs["privacy.fingerprintingProtection.remoteOverrides.enabled"] = false
            prefs["privacy.resistFingerprinting.randomization.canvas.use_siphash"] = true
            prefs["privacy.resistFingerprinting.randomization.daily_reset.enabled"] = false
            prefs["privacy.resistFingerprinting.randomization.daily_reset.private.enabled"] = false
        } else {
            prefs["privacy.fingerprintingProtection"] = false
            prefs["privacy.fingerprintingProtection.pbmode"] = false
            prefs["privacy.fingerprintingProtection.overrides"] = ""
        }
        prefs["privacy.resistFingerprinting"] = false
        prefs["privacy.trackingprotection.fingerprinting.enabled"] = false
        prefs["privacy.trackingprotection.enabled"] = false

        // 1c. Native C++ OS Font Whitelist + Per-Profile Generic Font Metrics
        // font.system.whitelist filters out OEM brand fonts (e.g. MiSans VF) at the gfxPlatformFontList
        // layer while layout.css.font-visibility=3 lets CSS @font-face local() load our whitelisted AOSP fonts.
        when (fp.fontsMode) {
            SpoofMode.NOISE -> {
                val metrics = deriveFontMetricsProfile(fp)
                prefs["font.system.whitelist"] = buildFontWhitelist(fp, primaryLocale)
                prefs["layout.css.font-visibility"] = 3
                prefs["layout.css.font-visibility.standard"] = 3
                prefs["layout.css.font-visibility.private"] = 3
                prefs["layout.css.font-visibility.trackingprotection"] = 3
                prefs["font.name.serif.x-western"] = metrics.serifFamily
                prefs["font.name.monospace.x-western"] = metrics.monospaceFamily
                prefs["font.size.variable.x-western"] = metrics.variableSizePx
                prefs["font.size.fixed.x-western"] = metrics.fixedSizePx
            }
            SpoofMode.BLOCK -> {
                val customList = fp.allowedFonts
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .ifEmpty { coreAospFonts }
                prefs["font.system.whitelist"] = customList.joinToString(",")
                prefs["layout.css.font-visibility"] = 3
                prefs["layout.css.font-visibility.standard"] = 3
                prefs["layout.css.font-visibility.private"] = 3
                prefs["layout.css.font-visibility.trackingprotection"] = 3
            }
            SpoofMode.REAL -> {
                prefs["font.system.whitelist"] = ""
                prefs["layout.css.font-visibility"] = 3
                prefs["layout.css.font-visibility.standard"] = 3
            }
        }

        // 1d. Native C++ Screen / DPR, Audio Sample Rate & Storage Quota Differentiation
        prefs["layout.css.devPixelsPerPx"] = deriveDevPixelsPerPx(fp)
        prefs["media.cubeb.force_sample_rate"] = deriveAudioSampleRate(fp)
        prefs["dom.quotaManager.temporaryStorage.fixedLimit"] = deriveStorageQuotaFixedLimitKb(fp.seed)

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
            prefs["intl.locale.requested"] = primaryLocale
            // Always keep use_os_locales = false on Android: Gecko's OSPreferences reads the host
            // device's immutable system Configuration (e.g. zh-Hans-CN), bypassing JVM Locale.setDefault.
            // Because primaryLocale & acceptLang are aligned to GeckoView's bundled multilocale.txt,
            // navigator.language and Intl.* resolvedOptions().locale match 100% with zero host leak.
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
                val geoJson = """{"location":{"lat":${payload.effectiveGeoLat},"lng":${payload.effectiveGeoLng}},"accuracy":${payload.effectiveGeoAccuracy}}"""
                prefs["geo.enabled"] = true
                prefs["geo.provider.network.url"] = "data:application/json,$geoJson"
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
        if (fp.webglImageMode == SpoofMode.NOISE && fp.webglMetadataMode != WebGlMetaMode.DISABLED) {
            val msaaChoices = listOf(2, 4)
            val msaaIdx = ((fp.seed ushr 19) and 0x7FFFFFFFL).toInt() % msaaChoices.size
            prefs["webgl.msaa-samples"] = msaaChoices[msaaIdx]
            prefs["webgl.default-antialias"] = true
        } else {
            prefs["webgl.msaa-samples"] = 4
            prefs["webgl.default-antialias"] = true
        }

        if (fp.hardwareConcurrency in 1..64) {
            prefs["dom.maxHardwareConcurrency"] = fp.hardwareConcurrency
        }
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
        prefs["places.history.enabled"] = winPrefs.saveHistory

        return prefs
    }

    fun buildYaml(
        profile: BrowserProfile,
        payload: RuntimePayloadForExtension,
        profileDir: File
    ): String {
        val prefs = collectPrefs(profile, payload)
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
        payload: RuntimePayloadForExtension
    ): String {
        val prefs = collectPrefs(profile, payload)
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

    fun writeConfigFile(
        filesDir: File,
        profile: BrowserProfile,
        payload: RuntimePayloadForExtension,
        profileDir: File
    ): File {
        if (!profileDir.exists()) profileDir.mkdirs()
        // Write user.js inside the isolated Gecko profile directory
        File(profileDir, "user.js").writeText(buildUserJs(profile, payload), Charsets.UTF_8)

        val dir = File(filesDir, "gecko_configs")
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, "${profile.id}.yaml")
        file.writeText(buildYaml(profile, payload, profileDir), Charsets.UTF_8)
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
