package com.phonebrowser.app

import com.phonebrowser.app.browser.GeckoConfigBuilder
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.DeviceTemplates
import com.phonebrowser.app.data.model.FingerprintConfig
import com.phonebrowser.app.data.model.GeoSpoofMode
import com.phonebrowser.app.data.model.ImageBlockMode
import com.phonebrowser.app.data.model.OsType
import com.phonebrowser.app.data.model.ProfileProxyBinding
import com.phonebrowser.app.data.model.RuntimePayloadForExtension
import com.phonebrowser.app.data.model.WebGlMetaMode
import com.phonebrowser.app.data.model.WebGpuMode
import com.phonebrowser.app.data.model.WebRtcMode
import com.phonebrowser.app.data.model.WindowPreferences
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GeckoConfigBuilderTest {

    @Test
    fun allAndroidTemplatesAreFirefoxNativeConsistent() {
        val ver = DeviceTemplates.FIREFOX_ENGINE_VERSION
        val expectedFrozenUa = "Mozilla/5.0 (Android 10; Mobile; rv:$ver) Gecko/$ver Firefox/$ver"
        val androidTemplates = DeviceTemplates.allDevices.filter { it.osType == OsType.ANDROID }
        assertTrue("Expected at least 15 Android templates", androidTemplates.size >= 15)
        assertEquals("Android templates should have balanced 4-core devices", 6, androidTemplates.count { it.cpuCores == 4 })
        assertEquals("Android templates should have balanced 6-core devices", 6, androidTemplates.count { it.cpuCores == 6 })
        assertEquals("Android templates should have balanced 8-core devices", 6, androidTemplates.count { it.cpuCores == 8 })

        for (tpl in androidTemplates) {
            assertTrue("${tpl.id} must be native consistent", tpl.isNativeConsistent)
            assertEquals("${tpl.id} UA must use Mozilla frozen Android 10 token", expectedFrozenUa, tpl.userAgent)
            assertFalse("${tpl.id} must not spoof Chrome UA", tpl.userAgent.contains("Chrome/"))
            assertEquals("${tpl.id} vendor must be empty for Gecko", "", tpl.vendor)
            assertEquals("${tpl.id} platform must be Linux armv81", "Linux armv81", tpl.platform)
            assertEquals("${tpl.id} must not send Client Hints", "", tpl.chUaBrands)
            assertTrue("${tpl.id} CPU cores must be 4..8", tpl.cpuCores in 4..8)
            assertEquals("${tpl.id} maxTouchPoints must match native Android Gecko", 5, tpl.maxTouchPoints)
            assertFalse("${tpl.id} GPU must not leak desktop ANGLE prefix", tpl.gpuRenderer.startsWith("ANGLE ("))
            assertTrue("${tpl.id} GPU must be in Gecko allowlist (Mali/Adreno)", DeviceTemplates.isGeckoSupportedAndroidGpu(tpl.gpuRenderer))

            val applied = DeviceTemplates.applyTemplate(FingerprintConfig(), tpl, regenerateSeed = true)
            assertTrue("${tpl.id} applied config must pass consistency check", DeviceTemplates.isFirefoxNativeConsistent(applied))
            assertTrue("${tpl.id} should default to zeroJsHookMode = true", applied.zeroJsHookMode)
            assertFalse("${tpl.id} clientHintsEnabled must be false", applied.clientHintsEnabled)
            assertTrue("${tpl.id} should default to followDeviceScreen", applied.followDeviceScreen)
            assertEquals("${tpl.id} should default to REAL WebGL metadata", WebGlMetaMode.REAL, applied.webglMetadataMode)
            assertFalse("${tpl.id} must not enable fake battery on Android", applied.batterySpoofEnabled)
            assertTrue("${tpl.id} must have zero high-risk spoof traps", DeviceTemplates.detectHighRiskSpoofTraps(applied).isEmpty())
        }

        // Verify default FingerprintConfig is hardened, frozen Android 10 UA, and zeroJsHookMode = true
        val defaultFp = FingerprintConfig()
        assertEquals(expectedFrozenUa, defaultFp.userAgent)
        assertTrue(defaultFp.zeroJsHookMode)
        assertTrue(DeviceTemplates.isFirefoxNativeConsistent(defaultFp))
        assertTrue(defaultFp.followDeviceScreen)
        assertEquals(WebGlMetaMode.REAL, defaultFp.webglMetadataMode)
        assertFalse(defaultFp.batterySpoofEnabled)
        assertFalse(defaultFp.gyroscopeEnabled)
        assertFalse(defaultFp.accelerometerEnabled)
        assertTrue(DeviceTemplates.detectHighRiskSpoofTraps(defaultFp).isEmpty())

        // Verify legacy Android Chrome profile auto-upgrade preserves seed & fixes high-risk spoof traps
        val legacy = FingerprintConfig(
            seed = 987654321L,
            osType = OsType.ANDROID,
            osVersion = "14",
            userAgent = "Mozilla/5.0 (Linux; Android 14; SM-A556E) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/129.0.6668.70 Mobile Safari/537.36",
            clientHintsEnabled = true,
            chUaBrands = "\"Google Chrome\";v=\"129\"",
            vendor = "Google Inc.",
            followDeviceScreen = false,
            screenWidth = 384,
            screenHeight = 832,
            maxTouchPoints = 10,
            webglMetadataMode = WebGlMetaMode.CUSTOM,
            webglVendor = "Samsung Electronics Co., Ltd.",
            webglRenderer = "ANGLE (Samsung Xclipse 530)",
            batterySpoofEnabled = true,
            gyroscopeEnabled = true,
            accelerometerEnabled = true,
            zeroJsHookMode = false
        )
        assertEquals(3, DeviceTemplates.detectHighRiskSpoofTraps(legacy).size)

        val upgraded = DeviceTemplates.upgradeAndroidToFirefoxNative(legacy)
        assertTrue(DeviceTemplates.isFirefoxNativeConsistent(upgraded))
        assertEquals(987654321L, upgraded.seed)
        assertEquals(384, upgraded.screenWidth)
        assertEquals(832, upgraded.screenHeight)
        assertTrue(upgraded.followDeviceScreen)
        assertTrue(upgraded.zeroJsHookMode)
        assertEquals(WebGlMetaMode.REAL, upgraded.webglMetadataMode)
        assertFalse(upgraded.batterySpoofEnabled)
        assertFalse(upgraded.gyroscopeEnabled)
        assertFalse(upgraded.accelerometerEnabled)
        assertEquals("ARM", upgraded.webglVendor)
        assertEquals("Mali-G68", upgraded.webglRenderer)
        assertEquals(expectedFrozenUa, upgraded.userAgent)
        assertTrue(DeviceTemplates.detectHighRiskSpoofTraps(upgraded).isEmpty())
    }

    @Test
    fun enforcesFrozenAndroid10UaAndUpgradesStaleFirefoxProfilesWithZeroJsHookMode() {
        val ver = DeviceTemplates.FIREFOX_ENGINE_VERSION
        val expectedFrozenUa = "Mozilla/5.0 (Android 10; Mobile; rv:$ver) Gecko/$ver Firefox/$ver"

        // All Android OS versions must emit Mozilla's frozen Android 10 UA token
        assertEquals(expectedFrozenUa, DeviceTemplates.buildFirefoxAndroidUa())
        for (osVer in listOf("10", "13", "14", "15", "16", "")) {
            assertEquals(expectedFrozenUa, DeviceTemplates.buildFirefoxAndroidUa(osVer))
        }

        // Stale non-frozen Android 15 / Android 14 Firefox UAs must be flagged and upgraded
        for (staleOs in listOf("14", "15")) {
            val staleFp = FingerprintConfig(
                seed = 123456789L,
                osType = OsType.ANDROID,
                osVersion = staleOs,
                userAgent = "Mozilla/5.0 (Android $staleOs; Mobile; rv:$ver) Gecko/$ver Firefox/$ver",
                zeroJsHookMode = false
            )
            assertFalse("Non-frozen Android $staleOs Firefox UA must fail consistency check", DeviceTemplates.isFirefoxNativeConsistent(staleFp))
            val traps = DeviceTemplates.detectHighRiskSpoofTraps(staleFp)
            assertTrue("Must warn about non-frozen Android $staleOs UA", traps.any { it.contains("Android 10") })

            val upgraded = DeviceTemplates.upgradeAndroidToFirefoxNative(staleFp)
            assertEquals(123456789L, upgraded.seed)
            assertEquals(staleOs, upgraded.osVersion)
            assertEquals(expectedFrozenUa, upgraded.userAgent)
            assertTrue("Upgrade must enable zeroJsHookMode", upgraded.zeroJsHookMode)
            assertTrue(DeviceTemplates.isFirefoxNativeConsistent(upgraded))
            assertTrue(DeviceTemplates.detectHighRiskSpoofTraps(upgraded).isEmpty())
        }

        // Verify RuntimePayloadForExtension serializes zeroJsHookMode = true with encodeDefaults = true
        // and GeckoConfigBuilder preserves all C++-layer anti-leak prefs in pure mode
        val pureFp = FingerprintConfig()
        assertTrue(pureFp.zeroJsHookMode)
        val profile = BrowserProfile(
            id = "prof-cf-pure",
            name = "CF-Pure",
            proxyBinding = ProfileProxyBinding(remoteDns = true, disableQuic = true, killSwitch = true),
            fingerprint = pureFp
        )
        val payload = RuntimePayloadForExtension(
            profileId = profile.id,
            profileName = profile.name,
            fingerprint = pureFp,
            effectiveTimezone = "Europe/Istanbul",
            effectiveLanguages = listOf("tr-TR", "tr", "en-US"),
            effectiveGeoLat = 41.0082,
            effectiveGeoLng = 28.9784,
            effectiveGeoAccuracy = 25.0,
            effectivePublicIp = "85.104.194.216",
            localProxyPort = 25501
        )
        val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val payloadJson = json.encodeToString(RuntimePayloadForExtension.serializer(), payload)
        assertTrue("Serialized payload must include zeroJsHookMode:true for background.js", payloadJson.contains("\"zeroJsHookMode\":true"))

        val yaml = GeckoConfigBuilder.buildYaml(profile, payload, File("/tmp/gecko/prof-cf-pure"))
        val userJs = GeckoConfigBuilder.buildUserJs(profile, payload)
        assertTrue(yaml.contains("TZ: \"Europe/Istanbul\""))
        assertTrue(yaml.contains("general.useragent.override: \"$expectedFrozenUa\""))
        assertTrue(yaml.contains("general.appversion.override: \"5.0 (Android 10)\""))
        assertTrue(yaml.contains("general.platform.override: \"Linux armv81\""))
        assertTrue(yaml.contains("general.oscpu.override: \"Linux armv81\""))
        assertTrue(yaml.contains("network.proxy.socks_port: 25501"))
        assertTrue(yaml.contains("network.proxy.socks_remote_dns: true"))
        assertTrue(yaml.contains("network.http.http3.enabled: false"))
        assertTrue(yaml.contains("dom.webdriver.enabled: false"))
        assertTrue(yaml.contains("dom.battery.enabled: false"))
        assertTrue(yaml.contains("dom.webgpu.enabled: false"))
        assertTrue(yaml.contains("media.peerconnection.ice.proxy_only: true"))
        assertTrue(yaml.contains("media.peerconnection.ice.no_host: true"))
        assertTrue(yaml.contains("media.peerconnection.ice.relay_only: true"))
        assertTrue(yaml.contains("media.peerconnection.ice.proxy_only_if_behind_proxy: true"))

        // RECHECK #2, #3, #5: Stock ephemeral RAM-key FPP must be explicitly disabled in YAML & user.js
        assertTrue(yaml.contains("privacy.fingerprintingProtection: false"))
        assertTrue(yaml.contains("privacy.fingerprintingProtection.pbmode: false"))
        assertTrue(yaml.contains("privacy.fingerprintingProtection.overrides: \"\""))
        assertTrue(userJs.contains("user_pref(\"privacy.fingerprintingProtection\", false);"))
        assertTrue(userJs.contains("user_pref(\"privacy.fingerprintingProtection.overrides\", \"\");"))
        assertFalse(yaml.contains("+WebGLRenderCapability"))
        assertFalse(yaml.contains("+JSMathFdlibm"))
        assertFalse(yaml.contains("+CanvasRandomization"))
        assertFalse(yaml.contains("+WebGLRandomization"))

        // RECHECK #3 & #4: Empty whitelist (re-enables local() -> 7/51) + font-visibility=1 (blocks OEM, zero tofu)
        assertTrue(yaml.contains("font.system.whitelist: \"\""))
        assertTrue(yaml.contains("layout.css.font-visibility: 1"))
        assertFalse("Non-existent sub-pref must be removed", yaml.contains("layout.css.font-visibility.standard"))
        assertFalse("Non-existent sub-pref must be removed", yaml.contains("layout.css.font-visibility.private"))
        assertFalse("Non-existent sub-pref must be removed", yaml.contains("layout.css.font-visibility.trackingprotection"))
        assertFalse("Dead pref font.size.fixed must not be emitted", yaml.contains("font.size.fixed."))
        assertFalse("Must never expose MiSans OEM fonts", yaml.contains("MiSans"))
        assertFalse("Must never expose MI Lan Pro OEM fonts", yaml.contains("MI Lan Pro"))

        // RECHECK2: Official Android Firefox font defaults (16 / 12 / 0 / Droid Sans Mono) + OEM guard
        assertFalse("Dead pref font.size-adjust.* must not be emitted", yaml.contains("font.size-adjust."))
        assertTrue(yaml.contains("font.name.sans-serif.zh-CN: \"Roboto\""))
        for (langGroup in listOf("x-western", "x-unicode")) {
            assertTrue(yaml.contains("font.name.sans-serif.$langGroup: \"Roboto\""))
            assertTrue(yaml.contains("font.name.serif.$langGroup: \"Noto Serif\""))
            assertTrue(yaml.contains("font.name.monospace.$langGroup: \"Droid Sans Mono\""))
            assertTrue(yaml.contains("font.size.variable.$langGroup: 16"))
            assertTrue(yaml.contains("font.size.monospace.$langGroup: 12"))
            assertTrue(yaml.contains("font.minimum-size.$langGroup: 0"))
            assertTrue(userJs.contains("user_pref(\"font.name.monospace.$langGroup\", \"Droid Sans Mono\");"))
            assertTrue(userJs.contains("user_pref(\"font.size.variable.$langGroup\", 16);"))
            assertTrue(userJs.contains("user_pref(\"font.size.monospace.$langGroup\", 12);"))
            assertTrue(userJs.contains("user_pref(\"font.minimum-size.$langGroup\", 0);"))
        }
        assertFalse("Must never emit non-default Cutive Mono", yaml.contains("Cutive Mono"))
        assertTrue(yaml.contains("ui.prefersReducedMotion: 0"))
        assertTrue(userJs.contains("user_pref(\"ui.prefersReducedMotion\", 0);"))
        assertTrue(yaml.contains("webgl.msaa-samples:"))
        assertTrue(yaml.contains("webgl.default-antialias: true"))

        // RECHECK #7: Fenix-authentic Turkish regional locale alignment
        assertTrue(yaml.contains("intl.accept_languages: \"tr-TR, tr, en-US\""))
        assertTrue(yaml.contains("intl.locale.requested: \"tr\""))
        assertTrue(yaml.contains("intl.regional_prefs.use_os_locales: false"))
        assertTrue("Zero-JS pure mode must NOT enable Mozilla geo.prompt.testing automation flag", yaml.contains("geo.prompt.testing: false"))
        assertTrue("Zero-JS pure mode must NOT auto-grant geolocation prompt", yaml.contains("geo.prompt.testing.allow: false"))
        assertTrue(
            "geo.provider.network.url must percent-encode JSON quotes to avoid MOZ_DEFAULT_PREFS parse warning",
            yaml.contains("geo.provider.network.url: \"data:application/json,{%22location%22:")
        )
        assertFalse("geo.provider.network.url must not contain escaped quotes", yaml.contains("\\\"location\\\""))
    }

    @Test
    fun enforcesZeroLeakEnginePrefsForRealHardwareAndFirefoxBattery() {
        val fp = FingerprintConfig(
            userAgent = DeviceTemplates.buildFirefoxAndroidUa("15"),
            webglMetadataMode = WebGlMetaMode.REAL,
            webglVendor = "ARM",
            webglRenderer = "Mali-G715",
            batterySpoofEnabled = true, // Even if forced true on Firefox UA, GeckoConfigBuilder MUST disable Battery API!
            hardwareAcceleration = true
        )
        assertTrue(DeviceTemplates.detectHighRiskSpoofTraps(fp).any { it.contains("Battery") })

        val profile = BrowserProfile(id = "prof-hardened", name = "Hardened", fingerprint = fp)
        val payload = RuntimePayloadForExtension(
            profileId = profile.id,
            profileName = profile.name,
            fingerprint = fp,
            effectiveTimezone = "America/New_York",
            effectiveLanguages = listOf("en-US", "en"),
            effectiveGeoLat = 40.7128,
            effectiveGeoLng = -74.0060,
            effectiveGeoAccuracy = 25.0,
            effectivePublicIp = "198.51.100.99",
            localProxyPort = 24569
        )

        val yaml = GeckoConfigBuilder.buildYaml(profile, payload, File("/tmp/gecko/prof-hardened"))
        val userJs = GeckoConfigBuilder.buildUserJs(profile, payload)

        // Firefox MUST NEVER expose dom.battery.enabled
        assertTrue(yaml.contains("dom.battery.enabled: false"))
        assertTrue(userJs.contains("user_pref(\"dom.battery.enabled\", false);"))

        // REAL WebGL mode MUST explicitly clear stale custom overrides in user.js
        assertTrue(yaml.contains("webgl.override-unmasked-vendor: \"\""))
        assertTrue(yaml.contains("webgl.override-unmasked-renderer: \"\""))
        assertTrue(userJs.contains("user_pref(\"webgl.override-unmasked-vendor\", \"\");"))
        assertTrue(userJs.contains("user_pref(\"webgl.override-unmasked-renderer\", \"\");"))

        // Hardware acceleration reset prevents stale software-render flags from persisting
        assertTrue(yaml.contains("layers.acceleration.disabled: false"))
        assertTrue(yaml.contains("gfx.webrender.software: false"))
    }

    @Test
    fun generatesSafeAntiLeakGeckoConfigYaml() {
        val fp = FingerprintConfig(
            userAgent = "Mozilla/5.0 (Linux; Android 15; Pixel 9 Pro) Chrome/131.0.0.0 Mobile Safari/537.36",
            webglMetadataMode = WebGlMetaMode.CUSTOM,
            webglVendor = "Qualcomm",
            webglRenderer = "Adreno (TM) 750",
            webRtcMode = WebRtcMode.REPLACE,
            geoMode = GeoSpoofMode.FOLLOW_IP
        )
        val profile = BrowserProfile(
            id = "prof-123",
            name = "US-Test",
            proxyBinding = ProfileProxyBinding(remoteDns = true, disableQuic = true, killSwitch = true),
            fingerprint = fp
        )
        val payload = RuntimePayloadForExtension(
            profileId = profile.id,
            profileName = profile.name,
            fingerprint = fp,
            effectiveTimezone = "America/New_York",
            effectiveLanguages = listOf("en-US", "en"),
            effectiveGeoLat = 40.7128,
            effectiveGeoLng = -74.0060,
            effectiveGeoAccuracy = 25.0,
            effectivePublicIp = "198.51.100.77",
            localProxyPort = 24567
        )

        val yaml = GeckoConfigBuilder.buildYaml(profile, payload, File("/data/user/0/com.phonebrowser.app/files/gecko_profiles/prof-123"))

        assertTrue(yaml.contains("TZ: \"America/New_York\""))
        assertTrue(yaml.contains("network.proxy.socks_port: 24567"))
        assertTrue(yaml.contains("network.proxy.socks_remote_dns: true"))
        assertTrue(yaml.contains("network.http.http3.enabled: false"))
        assertTrue(yaml.contains("media.peerconnection.ice.no_host: true"))
        assertTrue(yaml.contains("media.peerconnection.ice.proxy_only: true"))
        assertTrue(yaml.contains("webgl.override-unmasked-vendor: \"Qualcomm\""))
        assertTrue(yaml.contains("webgl.override-unmasked-renderer: \"Adreno (TM) 750\""))
        assertTrue(yaml.contains("privacy.fingerprintingProtection: false"))
        assertTrue(yaml.contains("privacy.fingerprintingProtection.overrides: \"\""))
        assertTrue(yaml.contains("geo.provider.network.url:"))
        assertTrue(yaml.contains("geo.prompt.testing: false"))
    }

    @Test
    fun differentiatesMultiProfileEngineSignalsBySeedAndResetsRealAndBlockBranches() {
        // 1. Realistic integer-apd mobile DPR buckets strictly inside 360..410 CSS px viewport width
        // On a 1080px phone: apd = 20..22 -> 360 / 378 / 396 CSS px (drops 342px, 414x920, and 486x1080 Rare Device buckets)
        assertEquals(
            listOf("3.0", "2.8571", "2.7273"),
            GeckoConfigBuilder.realisticMobileDprBuckets
        )
        for (hostWidth in listOf(720, 1080, 1220, 1440)) {
            val buckets = GeckoConfigBuilder.deriveRealisticMobileDprBuckets(hostWidth)
            assertTrue("Host width $hostWidth must produce at least 3 realistic DPR buckets", buckets.size >= 3)
            for (dprStr in buckets) {
                val dpr = dprStr.toDouble()
                val apd = Math.round(60.0 / dpr).toInt()
                val cssWidth = Math.round(hostWidth * apd / 60.0).toInt()
                assertTrue(
                    "Host $hostWidth DPR $dprStr (apd=$apd) must stay in 360..410 CSS px (got $cssWidth)",
                    cssWidth in 360..410
                )
            }
        }
        // Extreme width without any realistic phone bucket falls back cleanly to native density (-1.0)
        assertEquals("-1.0", GeckoConfigBuilder.deriveDevPixelsPerPx(FingerprintConfig(seed = 123456L), physicalWidthPx = 4000))

        val seenDprs = HashSet<String>()
        val seenQuotas = HashSet<Int>()
        val seenSampleRates = HashSet<Int>()
        val seenMsaa = HashSet<Int>()
        val seenReducedMotion = HashSet<Int>()

        for (i in 1L..200L) {
            val seed = i * 9_824_516_531L + 100_000_000L
            val fp = FingerprintConfig(seed = seed, zeroJsHookMode = true)
            val dprStr = GeckoConfigBuilder.deriveDevPixelsPerPx(fp)
            seenDprs.add(dprStr)
            val apd = Math.round(60.0 / dprStr.toDouble()).toInt()
            assertTrue("1080px DPR $dprStr must quantize cleanly to integer apd in 20..22 (got $apd)", apd in 20..22)
            val cssWidth1080 = Math.round(1080.0 * apd / 60.0).toInt()
            assertTrue("1080px CSS viewport width must be strictly in 360..410 (got $cssWidth1080)", cssWidth1080 in 360..410)

            val quotaKiB = GeckoConfigBuilder.deriveStorageQuotaFixedLimitKb(seed)
            assertTrue(
                "Storage quota $quotaKiB must stay within 15_000_000..52_400_000 KiB (<= 10 GiB cap)",
                quotaKiB in GeckoConfigBuilder.STORAGE_QUOTA_MIN_KIB..GeckoConfigBuilder.STORAGE_QUOTA_MAX_KIB
            )
            assertTrue("Storage quota $quotaKiB must be non-round (not a multiple of 1024 KiB)", quotaKiB % 1024 != 0)
            seenQuotas.add(quotaKiB)

            // Font metrics stay strictly aligned to stock Android GeckoView 153 defaults (16 / 12 / 0)
            val metrics = GeckoConfigBuilder.deriveFontMetricsProfile(fp)
            assertEquals("Noto Serif", metrics.serifFamily)
            assertEquals("Droid Sans Mono", metrics.monospaceFamily)
            assertEquals(16, metrics.variableSizePx)
            assertEquals(12, metrics.monospaceSizePx)
            assertEquals(0, metrics.minimumSizePx)

            seenSampleRates.add(GeckoConfigBuilder.deriveAudioSampleRate(fp))
            seenMsaa.add(GeckoConfigBuilder.deriveWebGlMsaaSamples(fp))
            seenReducedMotion.add(GeckoConfigBuilder.derivePrefersReducedMotion(seed))
        }

        assertEquals("All 3 empirically verified 1080p mobile DPR buckets must be reachable", 3, seenDprs.size)
        assertTrue("Continuous storage quota must produce high uniqueness (got ${seenQuotas.size}/200)", seenQuotas.size >= 195)
        assertEquals(setOf(44100, 48000), seenSampleRates)
        assertEquals(setOf(2, 4), seenMsaa)
        assertEquals("prefersReducedMotion must stay off (0) like authentic Android Firefox", setOf(0), seenReducedMotion)

        // 2. REAL mode must cleanly reset EVERY font, FPP, audio & WebGL override in YAML and user.js
        val realFp = FingerprintConfig(
            canvasMode = com.phonebrowser.app.data.model.SpoofMode.REAL,
            webglImageMode = com.phonebrowser.app.data.model.SpoofMode.REAL,
            audioMode = com.phonebrowser.app.data.model.SpoofMode.REAL,
            fontsMode = com.phonebrowser.app.data.model.SpoofMode.REAL
        )
        val realProfile = BrowserProfile(id = "prof-real", name = "Real", fingerprint = realFp)
        val realPayload = RuntimePayloadForExtension(
            profileId = realProfile.id,
            profileName = realProfile.name,
            fingerprint = realFp,
            effectiveTimezone = "America/New_York",
            effectiveLanguages = listOf("en-US", "en"),
            effectiveGeoLat = 40.71,
            effectiveGeoLng = -74.0,
            effectiveGeoAccuracy = 25.0,
            effectivePublicIp = "198.51.100.10",
            localProxyPort = 24570
        )
        val realYaml = GeckoConfigBuilder.buildYaml(realProfile, realPayload, File("/tmp/gecko/prof-real"))
        val realUserJs = GeckoConfigBuilder.buildUserJs(realProfile, realPayload)
        assertTrue(realYaml.contains("privacy.fingerprintingProtection: false"))
        assertTrue(realYaml.contains("privacy.fingerprintingProtection.pbmode: false"))
        assertTrue(realYaml.contains("privacy.fingerprintingProtection.overrides: \"\""))
        assertTrue(realYaml.contains("media.cubeb.force_sample_rate: 0"))
        assertTrue(realYaml.contains("font.system.whitelist: \"\""))
        assertTrue(realYaml.contains("layout.css.font-visibility: 3"))
        assertTrue(realUserJs.contains("user_pref(\"font.name.sans-serif.zh-CN\", \"\");"))
        for (langGroup in listOf("x-western", "x-unicode")) {
            assertTrue(realUserJs.contains("user_pref(\"font.name.sans-serif.$langGroup\", \"\");"))
            assertTrue(realUserJs.contains("user_pref(\"font.name.serif.$langGroup\", \"\");"))
            assertTrue(realUserJs.contains("user_pref(\"font.name.monospace.$langGroup\", \"\");"))
            assertTrue(realUserJs.contains("user_pref(\"font.size.variable.$langGroup\", 16);"))
            assertTrue(realUserJs.contains("user_pref(\"font.size.monospace.$langGroup\", 12);"))
            assertTrue(realUserJs.contains("user_pref(\"font.minimum-size.$langGroup\", 0);"))
        }

        // 3. BLOCK mode keeps custom font whitelist + font-visibility=1 and resets metric prefs
        val blockFp = FingerprintConfig(
            fontsMode = com.phonebrowser.app.data.model.SpoofMode.BLOCK,
            allowedFonts = listOf("Roboto", "Noto Serif", "Droid Sans Mono")
        )
        val blockProfile = BrowserProfile(id = "prof-block", name = "Block", fingerprint = blockFp)
        val blockYaml = GeckoConfigBuilder.buildYaml(blockProfile, realPayload.copy(fingerprint = blockFp), File("/tmp/gecko/prof-block"))
        assertTrue(blockYaml.contains("font.system.whitelist: \"Roboto,Noto Serif,Droid Sans Mono\""))
        assertTrue(blockYaml.contains("layout.css.font-visibility: 1"))
        assertTrue(blockYaml.contains("font.name.sans-serif.zh-CN: \"Roboto\""))
        assertTrue(blockYaml.contains("font.minimum-size.x-unicode: 0"))

        // 4. Fenix-authentic regional locale alignment + active_locales.txt persistence for :tab_* child processes
        assertEquals(listOf("tr-TR", "tr", "en-US"), GeckoConfigBuilder.alignLanguagesToGeckoLocales(listOf("tr-TR", "tr", "en-US")))
        assertEquals("tr", GeckoConfigBuilder.resolveGeckoCanonicalLocale("tr-TR"))
        assertEquals(listOf("de-DE", "de", "en-US"), GeckoConfigBuilder.alignLanguagesToGeckoLocales(listOf("de-DE", "de", "en-US")))
        assertEquals("de", GeckoConfigBuilder.resolveGeckoCanonicalLocale("de-DE"))
        assertEquals(listOf("en-US", "en"), GeckoConfigBuilder.alignLanguagesToGeckoLocales(listOf("en-US", "en")))
        assertEquals("en-US", GeckoConfigBuilder.resolveGeckoCanonicalLocale("en-US"))

        val tempFilesDir = kotlin.io.path.createTempDirectory("pb_gecko_cfg_test").toFile()
        try {
            val trProfileDir = File(tempFilesDir, "gecko_profiles/prof-tr")
            val trPayload = realPayload.copy(
                profileId = "prof-tr",
                effectiveLanguages = listOf("tr-TR", "tr", "en-US"),
                effectiveDisplayLanguage = "tr-TR"
            )
            GeckoConfigBuilder.writeConfigFile(tempFilesDir, realProfile.copy(id = "prof-tr"), trPayload, trProfileDir)
            assertEquals(listOf("tr-TR", "tr", "en-US"), GeckoConfigBuilder.readActiveLocalesFile(tempFilesDir))

            val usProfileDir = File(tempFilesDir, "gecko_profiles/prof-us")
            GeckoConfigBuilder.writeConfigFile(tempFilesDir, realProfile.copy(id = "prof-us"), realPayload, usProfileDir)
            assertEquals(listOf("en-US", "en"), GeckoConfigBuilder.readActiveLocalesFile(tempFilesDir))
        } finally {
            tempFilesDir.deleteRecursively()
        }

        // 5. iPhone/iOS template must be flagged as a high-risk trap and rejected in strict mode
        val iosTpl = DeviceTemplates.findById("iphone_16_pro")
        assertFalse(DeviceTemplates.isAllowedInStrictMode(iosTpl))
        val iosFp = DeviceTemplates.applyTemplate(FingerprintConfig(), iosTpl)
        assertTrue(DeviceTemplates.detectHighRiskSpoofTraps(iosFp).any { it.contains("iPhone") })
    }

    @Test
    fun writesRoxyPreferencesAndAdvancedHardwarePrefs() {
        val fp = FingerprintConfig(
            webGpuMode = WebGpuMode.DISABLED,
            hardwareAcceleration = false
        )
        val prefs = WindowPreferences(
            forbidAudio = true,
            forbidVideo = true,
            imageBlockMode = ImageBlockMode.BLOCK_ALL,
            forbidSavePassword = true,
            saveHistory = false
        )
        val profile = BrowserProfile(
            id = "prof-roxy",
            name = "Roxy-Test",
            fingerprint = fp,
            preferences = prefs
        )
        val payload = RuntimePayloadForExtension(
            profileId = profile.id,
            profileName = profile.name,
            fingerprint = fp,
            effectiveTimezone = "America/Los_Angeles",
            effectiveLanguages = listOf("en-US", "en"),
            effectiveGeoLat = 34.05,
            effectiveGeoLng = -118.24,
            effectiveGeoAccuracy = 25.0,
            effectivePublicIp = "198.51.100.88",
            localProxyPort = 24568,
            effectiveDisplayLanguage = "fr-FR",
            preferences = prefs
        )

        val yaml = GeckoConfigBuilder.buildYaml(profile, payload, File("/tmp/gecko/prof-roxy"))
        assertTrue(yaml.contains("intl.locale.requested: \"fr\""))
        assertTrue(yaml.contains("intl.accept_languages: \"fr-FR, fr, en-US, en\""))
        assertTrue(yaml.contains("dom.webgpu.enabled: false"))
        assertTrue(yaml.contains("layers.acceleration.disabled: true"))
        assertTrue(yaml.contains("gfx.webrender.software: true"))
        assertTrue(yaml.contains("media.volume_scale: \"0.0\""))
        assertTrue(yaml.contains("media.autoplay.default: 5"))
        assertTrue(yaml.contains("permissions.default.image: 2"))
        assertTrue(yaml.contains("signon.rememberSignons: false"))
        assertTrue(yaml.contains("signon.autofillForms: false"))
        assertTrue(yaml.contains("places.history.enabled: false"))

        // Reverse-state reset (Hard Invariant #4): enabling password saving & history MUST overwrite stale prefs.js via YAML + user.js
        val enabledPrefs = prefs.copy(forbidSavePassword = false, saveHistory = true)
        val enabledYaml = GeckoConfigBuilder.buildYaml(
            profile.copy(preferences = enabledPrefs),
            payload.copy(preferences = enabledPrefs),
            File("/tmp/gecko/prof-roxy")
        )
        val enabledUserJs = GeckoConfigBuilder.buildUserJs(
            profile.copy(preferences = enabledPrefs),
            payload.copy(preferences = enabledPrefs)
        )
        assertTrue(enabledYaml.contains("signon.rememberSignons: true"))
        assertTrue(enabledYaml.contains("signon.autofillForms: true"))
        assertTrue(enabledYaml.contains("places.history.enabled: true"))
        assertTrue(enabledUserJs.contains("user_pref(\"signon.rememberSignons\", true);"))
        assertTrue(enabledUserJs.contains("user_pref(\"signon.autofillForms\", true);"))
        assertTrue(enabledUserJs.contains("user_pref(\"places.history.enabled\", true);"))
    }

    @Test
    fun dualWritesIpcMemoryHygienePrefsAndBuildAwareLogcatConsolePrefs() {
        val fp = FingerprintConfig()
        val profile = BrowserProfile(id = "prof-mem", name = "MemTest", fingerprint = fp)
        val payload = RuntimePayloadForExtension(
            profileId = profile.id,
            profileName = profile.name,
            fingerprint = fp,
            effectiveTimezone = "America/New_York",
            effectiveLanguages = listOf("en-US", "en"),
            effectiveGeoLat = 40.71,
            effectiveGeoLng = -74.0,
            effectiveGeoAccuracy = 25.0,
            effectivePublicIp = "198.51.100.42",
            localProxyPort = 24599
        )

        val releaseYaml = GeckoConfigBuilder.buildYaml(
            profile = profile,
            payload = payload,
            profileDir = File("/tmp/gecko/prof-mem"),
            isDebugBuild = false
        )
        val releaseUserJs = GeckoConfigBuilder.buildUserJs(
            profile = profile,
            payload = payload,
            isDebugBuild = false
        )

        // All 4 idle child-process prelaunch/keep-alive prefs MUST be dual-written
        assertTrue(releaseYaml.contains("dom.ipc.processPrelaunch.enabled: false"))
        assertTrue(releaseYaml.contains("dom.ipc.keepProcessesAlive.web: 0"))
        assertTrue(releaseYaml.contains("dom.ipc.keepProcessesAlive.extension: 0"))
        assertTrue(releaseYaml.contains("dom.ipc.keepProcessesAlive.privilegedabout: 0"))
        assertTrue(releaseUserJs.contains("""user_pref("dom.ipc.processPrelaunch.enabled", false);"""))
        assertTrue(releaseUserJs.contains("""user_pref("dom.ipc.keepProcessesAlive.web", 0);"""))
        assertTrue(releaseUserJs.contains("""user_pref("dom.ipc.keepProcessesAlive.extension", 0);"""))
        assertTrue(releaseUserJs.contains("""user_pref("dom.ipc.keepProcessesAlive.privilegedabout", 0);"""))

        // Release builds MUST disable Gecko logcat console output in BOTH YAML and user.js
        assertTrue(releaseYaml.contains("consoleservice.logcat: false"))
        assertTrue(releaseYaml.contains("devtools.console.stdout.chrome: false"))
        assertTrue(releaseYaml.contains("toolkit.shutdown.fastShutdownStage: 0"))
        assertTrue(releaseUserJs.contains("""user_pref("consoleservice.logcat", false);"""))
        assertTrue(releaseUserJs.contains("""user_pref("devtools.console.stdout.chrome", false);"""))
        assertTrue(releaseUserJs.contains("""user_pref("toolkit.shutdown.fastShutdownStage", 0);"""))

        // Debug builds MUST explicitly write true in BOTH YAML and user.js (prevents stale prefs.js across builds)
        val debugYaml = GeckoConfigBuilder.buildYaml(
            profile = profile,
            payload = payload,
            profileDir = File("/tmp/gecko/prof-mem"),
            isDebugBuild = true
        )
        val debugUserJs = GeckoConfigBuilder.buildUserJs(
            profile = profile,
            payload = payload,
            isDebugBuild = true
        )
        assertTrue(debugYaml.contains("dom.ipc.processPrelaunch.enabled: false"))
        assertTrue(debugYaml.contains("dom.ipc.keepProcessesAlive.web: 0"))
        assertTrue(debugYaml.contains("dom.ipc.keepProcessesAlive.extension: 0"))
        assertTrue(debugYaml.contains("dom.ipc.keepProcessesAlive.privilegedabout: 0"))
        assertTrue(debugYaml.contains("consoleservice.logcat: true"))
        assertTrue(debugYaml.contains("devtools.console.stdout.chrome: true"))
        assertTrue(debugYaml.contains("toolkit.shutdown.fastShutdownStage: 0"))
        assertTrue(debugUserJs.contains("""user_pref("consoleservice.logcat", true);"""))
        assertTrue(debugUserJs.contains("""user_pref("devtools.console.stdout.chrome", true);"""))
        assertTrue(debugUserJs.contains("""user_pref("toolkit.shutdown.fastShutdownStage", 0);"""))

        // writeConfigFile must persist both files with matching debug/release flags
        val tempDir = kotlin.io.path.createTempDirectory("pb_gecko_mem_cfg").toFile()
        try {
            val profileDir = File(tempDir, "gecko_profiles/prof-mem")
            val yamlFile = GeckoConfigBuilder.writeConfigFile(
                filesDir = tempDir,
                profile = profile,
                payload = payload,
                profileDir = profileDir,
                isDebugBuild = false
            )
            val diskYaml = yamlFile.readText(Charsets.UTF_8)
            val diskUserJs = File(profileDir, "user.js").readText(Charsets.UTF_8)
            assertTrue(diskYaml.contains("dom.ipc.processPrelaunch.enabled: false"))
            assertTrue(diskYaml.contains("consoleservice.logcat: false"))
            assertTrue(diskUserJs.contains("""user_pref("dom.ipc.keepProcessesAlive.privilegedabout", 0);"""))
            assertTrue(diskUserJs.contains("""user_pref("devtools.console.stdout.chrome", false);"""))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
