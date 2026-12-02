package com.phonebrowser.app

import com.phonebrowser.app.browser.BuiltInSiteBrand
import com.phonebrowser.app.browser.CookieMeta
import com.phonebrowser.app.browser.OpenTabRef
import com.phonebrowser.app.browser.QuickAccessAction
import com.phonebrowser.app.browser.QuickAccessEngine
import com.phonebrowser.app.data.model.BookmarkItem
import com.phonebrowser.app.data.model.BrowserHistoryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickAccessEngineTest {

    @Test
    fun defaultQuickAccessSites_hasExpectedEightAiAndMainstreamEntriesInOrder() {
        val labels = QuickAccessEngine.defaultQuickAccessSites.map { it.label }
        assertEquals(
            listOf("ChatGPT", "Grok", "Claude", "Gemini", "Google", "Perplexity", "DeepSeek", "YouTube"),
            labels
        )
        // Ensure direct app workspace URLs rather than marketing homepages
        assertEquals("https://chatgpt.com/", QuickAccessEngine.defaultQuickAccessSites[0].url)
        assertEquals("https://grok.com/", QuickAccessEngine.defaultQuickAccessSites[1].url)
        assertEquals("https://claude.ai/new", QuickAccessEngine.defaultQuickAccessSites[2].url)
        assertEquals("https://gemini.google.com/app", QuickAccessEngine.defaultQuickAccessSites[3].url)
        assertEquals("https://chat.deepseek.com/", QuickAccessEngine.defaultQuickAccessSites[6].url)
    }

    @Test
    fun matchBuiltInBrand_distinguishesGeminiFromGoogleAndCreepJsFromGitHub() {
        assertEquals(BuiltInSiteBrand.CHATGPT, QuickAccessEngine.matchBuiltInBrand("https://chatgpt.com/c/123"))
        assertEquals(BuiltInSiteBrand.CHATGPT, QuickAccessEngine.matchBuiltInBrand("https://chat.openai.com/"))
        assertEquals(BuiltInSiteBrand.GROK, QuickAccessEngine.matchBuiltInBrand("https://grok.com/"))
        assertEquals(BuiltInSiteBrand.CLAUDE, QuickAccessEngine.matchBuiltInBrand("https://claude.ai/chats"))
        assertEquals(BuiltInSiteBrand.GEMINI, QuickAccessEngine.matchBuiltInBrand("https://gemini.google.com/app"))
        assertEquals(BuiltInSiteBrand.GOOGLE, QuickAccessEngine.matchBuiltInBrand("https://www.google.com/"))
        assertEquals(BuiltInSiteBrand.GOOGLE, QuickAccessEngine.matchBuiltInBrand("https://www.google.co.jp/"))
        assertEquals(BuiltInSiteBrand.PERPLEXITY, QuickAccessEngine.matchBuiltInBrand("https://www.perplexity.ai/"))
        assertEquals(BuiltInSiteBrand.DEEPSEEK, QuickAccessEngine.matchBuiltInBrand("https://chat.deepseek.com/"))
        assertEquals(BuiltInSiteBrand.YOUTUBE, QuickAccessEngine.matchBuiltInBrand("https://m.youtube.com/watch?v=1"))
        assertEquals(BuiltInSiteBrand.GITHUB, QuickAccessEngine.matchBuiltInBrand("https://github.com/owner/repo"))
        assertEquals(BuiltInSiteBrand.X, QuickAccessEngine.matchBuiltInBrand("https://twitter.com/home"))
        assertEquals(BuiltInSiteBrand.NOTION, QuickAccessEngine.matchBuiltInBrand("https://www.notion.so/workspace"))
        assertEquals(
            BuiltInSiteBrand.SHIELD_WEB,
            QuickAccessEngine.matchBuiltInBrand("https://abrahamjuliot.github.io/creepjs/")
        )
        assertEquals(BuiltInSiteBrand.SHIELD_WEB, QuickAccessEngine.matchBuiltInBrand("https://browserleaks.com/ip"))
        assertNull(QuickAccessEngine.matchBuiltInBrand("https://sellercentral.amazon.com/home"))
    }

    @Test
    fun buildQuickAccessSites_appendsCustomBookmarksWithoutDuplicatingDefaultEntry() {
        val custom = listOf(
            BookmarkItem(title = "ChatGPT Dup", url = "https://chatgpt.com"),
            BookmarkItem(title = "My GPT", url = "https://chatgpt.com/g/g-custom-1"),
            BookmarkItem(title = "GitHub", url = "https://github.com")
        )
        val merged = QuickAccessEngine.buildQuickAccessSites(
            enableCustomBookmarksOnly = false,
            profileBookmarks = custom,
            globalBookmarks = emptyList()
        )
        assertEquals(10, merged.size) // 8 defaults + My GPT + GitHub (ChatGPT Dup deduplicated)
        assertEquals("My GPT", merged[8].label)
        assertEquals("GitHub", merged[9].label)

        val customOnly = QuickAccessEngine.buildQuickAccessSites(
            enableCustomBookmarksOnly = true,
            profileBookmarks = custom,
            globalBookmarks = emptyList()
        )
        assertEquals(3, customOnly.size)
    }

    @Test
    fun siteKeyForUrl_keepsMultiAppSubdomainsSeparateWhileUnifyingAliases() {
        assertEquals("gemini.google.com", QuickAccessEngine.siteKeyForUrl("https://gemini.google.com/app"))
        assertEquals("google.com", QuickAccessEngine.siteKeyForUrl("https://www.google.com/"))
        assertEquals("chatgpt.com", QuickAccessEngine.siteKeyForUrl("https://chat.openai.com/c/abc"))
        assertEquals("x.com", QuickAccessEngine.siteKeyForUrl("https://mobile.twitter.com/home"))
        assertEquals("sellercentral.amazon.com", QuickAccessEngine.siteKeyForUrl("https://sellercentral.amazon.com/home"))
        assertEquals("amazon.com", QuickAccessEngine.siteKeyForUrl("https://www.amazon.com/"))
    }

    @Test
    fun detectLoggedInSiteKeys_ignoresAnonymousCookiesAndDetectsAuthenticSessions() {
        val now = 2_000_000_000.0
        val cookies = listOf(
            // Anonymous / WAF / Analytics cookies should NOT trigger logged-in state
            CookieMeta(domain = ".chatgpt.com", name = "__cf_bm", expirationDate = now + 3600),
            CookieMeta(domain = ".chatgpt.com", name = "oai-did", expirationDate = now + 3600),
            CookieMeta(domain = ".google.com", name = "NID", expirationDate = now + 3600),
            CookieMeta(domain = ".youtube.com", name = "YSC", expirationDate = now + 3600),
            CookieMeta(domain = ".perplexity.ai", name = "cf_clearance", expirationDate = now + 3600),
            CookieMeta(domain = ".sellercentral.amazon.com", name = "_ga", expirationDate = now + 3600),
            // Expired auth cookie should NOT trigger
            CookieMeta(domain = ".grok.com", name = "sso", expirationDate = now - 60),
            // Real active auth cookies SHOULD trigger
            CookieMeta(domain = ".chatgpt.com", name = "__Secure-next-auth.session-token.0", expirationDate = now + 86400),
            CookieMeta(domain = ".claude.ai", name = "sessionKey", expirationDate = now + 86400),
            CookieMeta(domain = ".google.com", name = "__Secure-1PSID", expirationDate = now + 86400),
            CookieMeta(domain = ".amazon.com", name = "sess-at-main", expirationDate = now + 86400)
        )

        val loggedIn = QuickAccessEngine.detectLoggedInSiteKeys(
            cookies = cookies,
            knownUrls = listOf("https://sellercentral.amazon.com/home", "https://example.org/"),
            nowEpochSec = now
        )

        assertTrue("chatgpt.com" in loggedIn)
        assertTrue("claude.ai" in loggedIn)
        assertTrue("google.com" in loggedIn)
        assertTrue("gemini.google.com" in loggedIn) // Google session covers Gemini
        assertTrue("sellercentral.amazon.com" in loggedIn) // Custom site matched via .amazon.com sess-at-main
        assertFalse("grok.com" in loggedIn) // Expired
        assertFalse("youtube.com" in loggedIn) // Only YSC anonymous cookie
        assertFalse("perplexity.ai" in loggedIn) // Only cf_clearance
        assertFalse("example.org" in loggedIn)
    }

    @Test
    fun resolveQuickAccessAction_prefersExistingOpenTabAndDoesNotCollideGoogleWithGemini() {
        val openTabs = listOf(
            OpenTabRef(index = 0, url = "", isStartPage = true),
            OpenTabRef(index = 1, url = "https://chatgpt.com/auth/login", isStartPage = false),
            OpenTabRef(index = 2, url = "https://chatgpt.com/c/67b4-9a1e", isStartPage = false),
            OpenTabRef(index = 3, url = "https://gemini.google.com/app/abc", isStartPage = false)
        )

        // Prefers non-auth content tab (index 2) over login tab (index 1)
        val chatGptAction = QuickAccessEngine.resolveQuickAccessAction(
            targetUrl = "https://chatgpt.com/",
            openTabs = openTabs,
            historyEntries = emptyList(),
            loggedInSiteKeys = setOf("chatgpt.com")
        )
        assertEquals(QuickAccessAction.SwitchToTab(2), chatGptAction)

        // Clicking Google MUST NOT switch to open Gemini tab
        val googleAction = QuickAccessEngine.resolveQuickAccessAction(
            targetUrl = "https://www.google.com/",
            openTabs = openTabs,
            historyEntries = emptyList(),
            loggedInSiteKeys = setOf("google.com", "gemini.google.com")
        )
        assertEquals(QuickAccessAction.LoadUrl("https://www.google.com/", usedLoggedInHistory = false), googleAction)

        // Clicking Gemini switches to Gemini tab (index 3)
        val geminiAction = QuickAccessEngine.resolveQuickAccessAction(
            targetUrl = "https://gemini.google.com/app",
            openTabs = openTabs,
            historyEntries = emptyList(),
            loggedInSiteKeys = setOf("gemini.google.com")
        )
        assertEquals(QuickAccessAction.SwitchToTab(3), geminiAction)
    }

    @Test
    fun resolveQuickAccessAction_jumpsToLoggedInHistorySubpathAndSkipsLoginPages() {
        val history = listOf(
            BrowserHistoryEntry(url = "https://claude.ai/login?next=%2Fchats", title = "Login", visitedAt = 3000L),
            BrowserHistoryEntry(url = "https://claude.ai/chat/9988-abcd", title = "Claude Chat", visitedAt = 2000L),
            BrowserHistoryEntry(url = "https://www.google.com/search?q=old", title = "Search", visitedAt = 2500L),
            BrowserHistoryEntry(url = "https://sellercentral.amazon.com/home", title = "Seller Home", visitedAt = 1800L)
        )

        // When logged in to Claude with no open tab, skips /login and lands on logged-in /chat/9988-abcd
        val claudeAction = QuickAccessEngine.resolveQuickAccessAction(
            targetUrl = "https://claude.ai/new",
            openTabs = listOf(OpenTabRef(0, "", true)),
            historyEntries = history,
            loggedInSiteKeys = setOf("claude.ai", "google.com", "sellercentral.amazon.com")
        )
        assertEquals(
            QuickAccessAction.LoadUrl("https://claude.ai/chat/9988-abcd", usedLoggedInHistory = true),
            claudeAction
        )

        // When NOT logged in to Claude, ignores history and opens direct workspace URL
        val claudeLoggedOut = QuickAccessEngine.resolveQuickAccessAction(
            targetUrl = "https://claude.ai/new",
            openTabs = listOf(OpenTabRef(0, "", true)),
            historyEntries = history,
            loggedInSiteKeys = emptySet()
        )
        assertEquals(
            QuickAccessAction.LoadUrl("https://claude.ai/new", usedLoggedInHistory = false),
            claudeLoggedOut
        )

        // Google keeps clean logged-in home instead of jumping to an old /search query
        val googleAction = QuickAccessEngine.resolveQuickAccessAction(
            targetUrl = "https://www.google.com/",
            openTabs = listOf(OpenTabRef(0, "", true)),
            historyEntries = history,
            loggedInSiteKeys = setOf("google.com")
        )
        assertEquals(
            QuickAccessAction.LoadUrl("https://www.google.com/", usedLoggedInHistory = false),
            googleAction
        )

        // Custom site with login cookie jumps straight to logged-in /home dashboard
        val sellerAction = QuickAccessEngine.resolveQuickAccessAction(
            targetUrl = "https://sellercentral.amazon.com",
            openTabs = listOf(OpenTabRef(0, "", true)),
            historyEntries = history,
            loggedInSiteKeys = setOf("sellercentral.amazon.com")
        )
        assertEquals(
            QuickAccessAction.LoadUrl("https://sellercentral.amazon.com/home", usedLoggedInHistory = true),
            sellerAction
        )
    }

    @Test
    fun resolveQuickAccessAction_preservesDeepCustomBookmarkInsteadOfHijacking() {
        val openTabs = listOf(
            OpenTabRef(index = 0, url = "https://github.com/other/project", isStartPage = false)
        )
        val history = listOf(
            BrowserHistoryEntry(url = "https://github.com/dashboard", title = "GitHub", visitedAt = 5000L)
        )

        val deepAction = QuickAccessEngine.resolveQuickAccessAction(
            targetUrl = "https://github.com/myorg/myrepo",
            openTabs = openTabs,
            historyEntries = history,
            loggedInSiteKeys = setOf("github.com")
        )
        assertEquals(
            QuickAccessAction.LoadUrl("https://github.com/myorg/myrepo", usedLoggedInHistory = false),
            deepAction
        )
    }
}
