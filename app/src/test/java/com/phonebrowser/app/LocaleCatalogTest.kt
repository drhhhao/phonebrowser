package com.phonebrowser.app

import com.phonebrowser.app.data.model.LocaleCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocaleCatalogTest {

    @Test
    fun multilingualSearchMatchesChineseNativeEnglishAndCodes() {
        val trCountries = LocaleCatalog.searchCountries("土耳其")
        assertTrue(trCountries.any { it.code == "tr" })

        val jpNative = LocaleCatalog.searchCountries("日本")
        assertTrue(jpNative.any { it.code == "jp" })

        val turkiyeCountries = LocaleCatalog.searchCountries("Türkiye")
        assertTrue(turkiyeCountries.any { it.code == "tr" })

        val cnLangs = LocaleCatalog.searchLanguages("中文")
        assertTrue(cnLangs.any { it.code == "zh-CN" })
        assertTrue(cnLangs.any { it.code == "zh-HK" })
        assertTrue(cnLangs.any { it.code == "zh-TW" })

        val jpLangs = LocaleCatalog.searchLanguages("日本語")
        assertTrue(jpLangs.any { it.code == "ja-JP" })

        val krLangs = LocaleCatalog.searchLanguages("한국어")
        assertTrue(krLangs.any { it.code == "ko-KR" })

        val trLangs = LocaleCatalog.searchLanguages("Türkçe")
        assertTrue(trLangs.any { it.code == "tr-TR" })
    }

    @Test
    fun timezoneSearchMatchesCityCountryUtcAndSameRegionRecommendations() {
        val turkeyTz = LocaleCatalog.searchTimezones("土耳其")
        assertEquals("Europe/Istanbul", turkeyTz.firstOrNull()?.id)

        val utcPlus9 = LocaleCatalog.searchTimezones("UTC+9")
        assertTrue(utcPlus9.any { it.id == "Asia/Tokyo" })
        assertTrue(utcPlus9.any { it.id == "Asia/Seoul" })

        val minus5 = LocaleCatalog.searchTimezones("-5")
        assertTrue(minus5.any { it.id == "America/New_York" })

        val recs = LocaleCatalog.sameRegionOffsetRecommendations(turkeyTz)
        assertTrue(recs.isNotEmpty())
        assertTrue(recs.none { it.id == "Europe/Istanbul" })
    }

    @Test
    fun acceptLanguageNormalizationAndExtractionRoundTripsCleanly() {
        val normalized = LocaleCatalog.normalizeAcceptLanguages(listOf("en-US", "zh-CN", "zh-HK"))
        assertEquals(listOf("en-US", "en", "zh-CN", "zh", "zh-HK"), normalized)

        val extracted = LocaleCatalog.extractPrimaryLanguageCodes(normalized)
        assertEquals(listOf("en-US", "zh-CN", "zh-HK"), extracted)

        assertEquals("简体中文 · zh-CN", LocaleCatalog.formatDisplayLanguageLabel("中文"))
    }

    @Test
    fun credentialCountryInferenceDetectsValidIsoAndIgnoresNoise() {
        assertEquals(
            "TR",
            LocaleCatalog.inferCountryCodeFromCredentials("user123-region-TR-sid-abc", "pass")
        )
        assertEquals(
            "JP",
            LocaleCatalog.inferCountryCodeFromCredentials("user123", "pass_country-jp_session-xyz")
        )
        assertEquals(
            "GB",
            LocaleCatalog.inferCountryCodeFromCredentials("cust-cc-uk-sid-1", "pass")
        )
        assertEquals(
            null,
            LocaleCatalog.inferCountryCodeFromCredentials("plain_username", "plain_password")
        )
    }
}
