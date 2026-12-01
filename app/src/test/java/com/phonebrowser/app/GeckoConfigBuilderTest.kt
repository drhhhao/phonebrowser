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
        assertTrue(yaml.contains("privacy.fingerprintingProtection: true"))
        assertTrue(yaml.contains("+CanvasRandomization"))
        assertTrue(yaml.contains("+WebGLRandomization"))
        assertTrue(yaml.contains("font.system.whitelist:"))
        assertFalse("Font whitelist must never expose MiSans OEM fonts", yaml.contains("MiSans"))
        assertFalse("Turkish locale font whitelist must not expose Noto Sans CJK SC", yaml.contains("Noto Sans CJK SC"))
        assertTrue(yaml.contains("layout.css.font-visibility: 3"))
        assertTrue(yaml.contains("layout.css.font-visibility.standard: 3"))
        assertTrue(yaml.contains("font.name.monospace.x-western:"))
        assertTrue(yaml.contains("font.size.variable.x-western:"))
        assertTrue(yaml.contains("intl.accept_languages: \"tr, tr-TR, en-US\""))
        assertTrue(yaml.contains("intl.locale.requested: \"tr\""))
        assertTrue(yaml.contains("intl.regional_prefs.use_os_locales: false"))
        assertTrue("Zero-JS pure mode must NOT enable Mozilla geo.prompt.testing automation flag", yaml.contains("geo.prompt.testing: false"))
        assertTrue("Zero-JS pure mode must NOT auto-grant geolocation prompt", yaml.contains("geo.prompt.testing.allow: false"))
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
        assertTrue(yaml.contains("privacy.fingerprintingProtection: true"))
        assertTrue(yaml.contains("geo.provider.network.url:"))
        assertTrue(yaml.contains("geo.prompt.testing: false"))
    }

    @Test
    fun differentiatesMultiProfileEngineSignalsBySeedAndFlagsIosInStrictMode() {
        val fpA = FingerprintConfig(seed = 111_111_111_111L, zeroJsHookMode = true)
        val fpB = FingerprintConfig(seed = 222_222_222_222L, zeroJsHookMode = true)
        val fontsA = GeckoConfigBuilder.buildFontWhitelist(fpA, "en-US")
        val fontsB = GeckoConfigBuilder.buildFontWhitelist(fpB, "en-US")
        assertTrue("Different seeds should produce distinct AOSP font subsets", fontsA != fontsB)
        assertFalse(fontsA.contains("MiSans"))
        assertFalse(fontsA.contains("Noto Sans CJK SC"))
        val fontsZh = GeckoConfigBuilder.buildFontWhitelist(fpA, "zh-CN")
        assertTrue("Chinese locale should include Noto Sans CJK SC", fontsZh.contains("Noto Sans CJK SC"))

        // FPP should disable cleanly when both Canvas and WebGL image modes are REAL
        val realFp = FingerprintConfig(
            canvasMode = com.phonebrowser.app.data.model.SpoofMode.REAL,
            webglImageMode = com.phonebrowser.app.data.model.SpoofMode.REAL,
            audioMode = com.phonebrowser.app.data.model.SpoofMode.REAL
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
        assertTrue(realYaml.contains("privacy.fingerprintingProtection: false"))
        assertTrue(realYaml.contains("media.cubeb.force_sample_rate: 0"))

        // iPhone/iOS template must be flagged as a high-risk trap and rejected in strict mode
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
        assertTrue(yaml.contains("intl.accept_languages: \"fr, en-US, en\""))
        assertTrue(yaml.contains("dom.webgpu.enabled: false"))
        assertTrue(yaml.contains("layers.acceleration.disabled: true"))
        assertTrue(yaml.contains("gfx.webrender.software: true"))
        assertTrue(yaml.contains("media.volume_scale: \"0.0\""))
        assertTrue(yaml.contains("media.autoplay.default: 5"))
        assertTrue(yaml.contains("permissions.default.image: 2"))
        assertTrue(yaml.contains("signon.rememberSignons: false"))
        assertTrue(yaml.contains("places.history.enabled: false"))
    }
}
