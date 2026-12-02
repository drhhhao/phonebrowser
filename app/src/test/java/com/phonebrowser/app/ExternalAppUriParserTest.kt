package com.phonebrowser.app

import com.phonebrowser.app.browser.ExternalAppUriParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalAppUriParserTest {

    @Test
    fun allowsAllBrowserInternalSchemes() {
        val internalUris = listOf(
            "https://accounts.google.com/signup",
            "http://example.com/test",
            "about:blank",
            "data:text/html;charset=utf-8,<h1>Hi</h1>",
            "blob:https://example.com/1234",
            "javascript:void(0)",
            "moz-extension://abcdef/page.html",
            "view-source:https://example.com",
            "",
            "   "
        )
        for (uri in internalUris) {
            assertTrue("Should treat '$uri' as browser internal", ExternalAppUriParser.isBrowserInternalUri(uri))
            assertNull("Should not intercept browser internal '$uri'", ExternalAppUriParser.parseExternalLaunch(uri))
        }
    }

    @Test
    fun parsesRealGoogleGmsDeviceVerificationIntentUri() {
        val googleIntentUri =
            "intent://accounts.google.com/devicephoneverification/begin?hl=en&flow=browser&plt=TOKEN123&dsh=S-123:456" +
                "#Intent;package=com.google.android.gms;action=android.intent.action.VIEW;" +
                "component=com.google.android.gms/.auth.aang.impl.deeplink.DeepLinkActivity;scheme=https;end;"

        assertFalse(ExternalAppUriParser.isBrowserInternalUri(googleIntentUri))
        val parsed = ExternalAppUriParser.parseExternalLaunch(googleIntentUri)
        assertNotNull(parsed)
        parsed!!
        assertEquals("intent", parsed.scheme)
        assertEquals("com.google.android.gms", parsed.targetPackage)
        assertEquals("com.google.android.gms/.auth.aang.impl.deeplink.DeepLinkActivity", parsed.targetComponent)
        assertEquals("Google Play 服务", parsed.friendlyTargetName())
        assertTrue("GMS must be flagged as high-risk system target", parsed.isHighRiskSystemTarget)
        assertEquals(
            "https://accounts.google.com/devicephoneverification/begin?hl=en&flow=browser&plt=TOKEN123&dsh=S-123:456",
            parsed.fallbackWebUrl
        )
    }

    @Test
    fun prefersExplicitBrowserFallbackUrlAndRejectsUnsafeSchemes() {
        val safeUri =
            "intent://open/chat#Intent;package=org.telegram.messenger;scheme=tg;" +
                "S.browser_fallback_url=https%3A%2F%2Ft.me%2Fphonebrowser;end"
        val safeParsed = ExternalAppUriParser.parseExternalLaunch(safeUri)!!
        assertEquals("org.telegram.messenger", safeParsed.targetPackage)
        assertEquals("Telegram", safeParsed.friendlyTargetName())
        assertFalse(safeParsed.isHighRiskSystemTarget)
        assertEquals("https://t.me/phonebrowser", safeParsed.fallbackWebUrl)

        // Malicious javascript: or file: fallback URL MUST be discarded
        val maliciousUri =
            "intent://open#Intent;package=com.evil.app;scheme=evil;" +
                "S.browser_fallback_url=javascript%3Aalert(1);end"
        val maliciousParsed = ExternalAppUriParser.parseExternalLaunch(maliciousUri)!!
        assertNull("Unsafe javascript: fallback must be rejected", maliciousParsed.fallbackWebUrl)

        val fileFallbackUri =
            "intent://open#Intent;package=com.evil.app;scheme=evil;" +
                "S.browser_fallback_url=file%3A%2F%2F%2Fetc%2Fhosts;end"
        val fileParsed = ExternalAppUriParser.parseExternalLaunch(fileFallbackUri)!!
        assertNull("Unsafe file: fallback must be rejected", fileParsed.fallbackWebUrl)
    }

    @Test
    fun parsesCommonThirdPartyExternalSchemes() {
        val tg = ExternalAppUriParser.parseExternalLaunch("tg://resolve?domain=example")!!
        assertEquals("tg", tg.scheme)
        assertEquals("Telegram", tg.friendlyTargetName())
        assertFalse(tg.isHighRiskSystemTarget)
        assertNull(tg.fallbackWebUrl)

        val mail = ExternalAppUriParser.parseExternalLaunch("mailto:test@example.com")!!
        assertEquals("mailto", mail.scheme)
        assertEquals("邮件客户端", mail.friendlyTargetName())

        val market = ExternalAppUriParser.parseExternalLaunch("market://details?id=com.example.app")!!
        assertEquals("market", market.scheme)
        assertEquals("应用商店", market.friendlyTargetName())
    }
}
