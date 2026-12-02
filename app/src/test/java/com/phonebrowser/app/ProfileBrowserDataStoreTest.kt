package com.phonebrowser.app

import com.phonebrowser.app.data.model.AppBackupBundle
import com.phonebrowser.app.data.model.BookmarkItem
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.SavedTabRecord
import com.phonebrowser.app.data.storage.ProfileBrowserDataStore
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ProfileBrowserDataStoreTest {

    private fun withTempDir(block: (File) -> Unit) {
        val dir = kotlin.io.path.createTempDirectory("pb_data_store_test").toFile()
        try {
            block(dir)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun persistsAndRestoresTabsWithClampingCapsCorruptionRecoveryAndIsolation() = withTempDir { root ->
        val storeA = ProfileBrowserDataStore(root, "profile-A")
        val storeB = ProfileBrowserDataStore(root, "profile-B")

        assertTrue(storeA.loadTabsSnapshot().tabs.isEmpty())

        val tabs = listOf(
            SavedTabRecord(
                id = "t1",
                url = "https://www.tiktok.com/explore",
                title = "TikTok Explore",
                isStartPage = false,
                sessionStateJson = """{"entries":[{"url":"https://www.tiktok.com/explore"}]}"""
            ),
            SavedTabRecord(
                id = "t2",
                url = "",
                title = "新标签页",
                isStartPage = true,
                sessionStateJson = ""
            ),
            SavedTabRecord(
                id = "t3",
                url = "https://sellercentral.amazon.com",
                title = "",
                isStartPage = false,
                sessionStateJson = "x".repeat(ProfileBrowserDataStore.MAX_SESSION_STATE_CHARS + 50)
            )
        )
        // Out-of-bounds active index must clamp cleanly
        storeA.saveTabsSnapshot(tabs, activeIndex = 99)

        val restoredA = storeA.loadTabsSnapshot()
        assertEquals(3, restoredA.tabs.size)
        assertEquals(2, restoredA.activeIndex)
        assertEquals("TikTok Explore", restoredA.tabs[0].title)
        assertTrue(restoredA.tabs[0].sessionStateJson.contains("tiktok.com"))
        assertTrue(restoredA.tabs[1].isStartPage)
        // Blank title falls back to host; oversized SessionState is dropped safely
        assertEquals("sellercentral.amazon.com", restoredA.tabs[2].title)
        assertEquals("", restoredA.tabs[2].sessionStateJson)

        // Strict isolation: Profile B sees zero tabs from Profile A
        assertTrue(storeB.loadTabsSnapshot().tabs.isEmpty())

        // > MAX_SAVED_TABS must be capped
        val manyTabs = (1..75).map { i ->
            SavedTabRecord(id = "tab-$i", url = "https://example.com/$i", title = "Tab $i")
        }
        storeA.saveTabsSnapshot(manyTabs, activeIndex = 10)
        assertEquals(ProfileBrowserDataStore.MAX_SAVED_TABS, storeA.loadTabsSnapshot().tabs.size)

        // Corrupt JSON file must degrade gracefully to empty instead of throwing
        File(ProfileBrowserDataStore.profileDirFor(root, "profile-A"), "tabs.json").writeText("{corrupt_json!!!")
        assertTrue(storeA.loadTabsSnapshot().tabs.isEmpty())

        // Clearing tabs snapshot works cleanly
        storeA.saveTabsSnapshot(tabs.take(1), activeIndex = 0)
        assertEquals(1, storeA.loadTabsSnapshot().tabs.size)
        storeA.clearTabsSnapshot()
        assertTrue(storeA.loadTabsSnapshot().tabs.isEmpty())

        // Placeholder titles ("新标签页" / "加载中...") on non-start-page tabs normalize to host
        storeA.saveTabsSnapshot(
            listOf(
                SavedTabRecord(id = "p1", url = "https://httpbin.org/cookies", title = "新标签页", isStartPage = false),
                SavedTabRecord(id = "p2", url = "https://www.example.com/a", title = "加载中...", isStartPage = false)
            ),
            activeIndex = 0
        )
        val normalizedTitles = storeA.loadTabsSnapshot()
        assertEquals("httpbin.org", normalizedTitles.tabs[0].title)
        assertEquals("example.com", normalizedTitles.tabs[1].title)

        // Path traversal profileId stays safely under profile_browser_data/
        val traversalDir = ProfileBrowserDataStore.profileDirFor(root, "../../evil/id")
        assertTrue(traversalDir.canonicalPath.startsWith(File(root, "profile_browser_data").canonicalPath))
    }

    @Test
    fun recordsHistoryDeduplicatesUpdatesTitlesRanksSuggestionsAndIsolatesProfiles() = withTempDir { root ->
        val storeA = ProfileBrowserDataStore(root, "prof-hist-a")
        val storeB = ProfileBrowserDataStore(root, "prof-hist-b")

        // Non-http(s) URLs must be ignored
        storeA.recordVisit("about:blank", "Blank", 1000L)
        storeA.recordVisit("javascript:alert(1)", "XSS", 1001L)
        storeA.recordVisit("data:text/html,hi", "Data", 1002L)
        assertTrue(storeA.loadHistory().isEmpty())

        // Record real visits
        storeA.recordVisit("https://github.com/trending", "加载中...", 2000L)
        storeA.recordVisit("https://www.amazon.com/dp/123", "Amazon Product", 3000L)
        storeA.recordVisit("https://github.com/trending", "Trending on GitHub", 4000L)

        val entries = storeA.loadHistory()
        assertEquals(2, entries.size)
        assertEquals("https://github.com/trending", entries[0].url)
        assertEquals("Trending on GitHub", entries[0].title)
        assertEquals(2, entries[0].visitCount)
        assertEquals(4000L, entries[0].visitedAt)

        // Updating title later updates matching entry while ignoring placeholder titles
        storeA.updateHistoryTitle("https://www.amazon.com/dp/123", "加载中...")
        assertEquals("Amazon Product", storeA.loadHistory()[1].title)
        storeA.updateHistoryTitle("https://www.amazon.com/dp/123", "Amazon Wireless Mouse")
        assertEquals("Amazon Wireless Mouse", storeA.loadHistory()[1].title)

        // Address bar ranking: host prefix outranks substring match
        storeA.recordVisit("https://docs.example.com/github-guide", "Guide", 5000L)
        val suggestions = storeA.queryHistorySuggestions("git", limit = 5)
        assertEquals(2, suggestions.size)
        assertEquals("https://github.com/trending", suggestions[0].url)
        assertEquals("https://docs.example.com/github-guide", suggestions[1].url)

        // Blank query returns most recent first
        val recent = storeA.queryHistorySuggestions("", limit = 2)
        assertEquals(2, recent.size)
        assertEquals("https://docs.example.com/github-guide", recent[0].url)

        // Profile isolation
        assertTrue(storeB.loadHistory().isEmpty())

        // Delete single entry & clear all
        val toDeleteId = entries[0].id
        storeA.deleteHistoryEntry(toDeleteId)
        assertFalse(storeA.loadHistory().any { it.id == toDeleteId })
        storeA.clearHistory()
        assertTrue(storeA.loadHistory().isEmpty())
    }

    @Test
    fun parsesMergesAndNormalizesCustomBookmarksAcrossFormats() {
        // Normalization rejects dangerous schemes and adds https:// for bare domains
        assertEquals("https://sellercentral.amazon.com", ProfileBrowserDataStore.normalizeBookmarkUrl("sellercentral.amazon.com"))
        assertEquals("", ProfileBrowserDataStore.normalizeBookmarkUrl("javascript:void(0)"))
        assertEquals("", ProfileBrowserDataStore.normalizeBookmarkUrl("about:config"))
        assertEquals("", ProfileBrowserDataStore.normalizeBookmarkUrl("not a url"))

        // HTML Netscape bookmark import
        val html = """
            <!DOCTYPE NETSCAPE-Bookmark-file-1>
            <DL><p>
              <DT><A HREF="https://www.tiktok.com/creator-center">TikTok Creator</A>
              <DT><A HREF="https://sellercentral.amazon.com/">Amazon Seller</A>
              <DT><A HREF="javascript:alert(1)">Bad Bookmark</A>
            </DL><p>
        """.trimIndent()
        val fromHtml = ProfileBrowserDataStore.parseBookmarksImport(html)
        assertEquals(2, fromHtml.size)
        assertEquals("TikTok Creator", fromHtml[0].title)
        assertEquals("https://www.tiktok.com/creator-center", fromHtml[0].url)
        assertEquals("Amazon Seller", fromHtml[1].title)

        // Pipe/line-based text import
        val lines = """
            # Comment line
            Shopee 卖家 | https://seller.shopee.com
            iphey.com
            X Studio, https://studio.x.com
        """.trimIndent()
        val fromLines = ProfileBrowserDataStore.parseBookmarksImport(lines)
        assertEquals(3, fromLines.size)
        assertEquals("Shopee 卖家", fromLines[0].title)
        assertEquals("https://iphey.com", fromLines[1].url)
        assertEquals("X Studio", fromLines[2].title)

        // Merge deduplicates case-insensitively with trailing-slash normalization (profile wins over global)
        val merged = ProfileBrowserDataStore.mergeBookmarks(
            profileBookmarks = listOf(BookmarkItem(title = "My Amazon", url = "https://www.amazon.com/")),
            globalBookmarks = listOf(
                BookmarkItem(title = "Global Amazon", url = "https://www.amazon.com"),
                BookmarkItem(title = "Pixelscan", url = "https://pixelscan.net")
            )
        )
        assertEquals(2, merged.size)
        assertEquals("My Amazon", merged[0].title)
        assertEquals("Pixelscan", merged[1].title)

        // Monogram generation
        assertEquals("亚", ProfileBrowserDataStore.buildBookmarkMonogram("亚马逊卖家", "https://amazon.com"))
        assertEquals("SC", ProfileBrowserDataStore.buildBookmarkMonogram("Seller Central", "https://sellercentral.amazon.com"))
        assertEquals("PI", ProfileBrowserDataStore.buildBookmarkMonogram("Pixelscan", "https://pixelscan.net"))
    }

    @Test
    fun storesMatchesDeduplicatesAndIsolatesSavedLoginsSafely() = withTempDir { root ->
        val storeA = ProfileBrowserDataStore(root, "prof-login-a")
        val storeB = ProfileBrowserDataStore(root, "prof-login-b")

        // Origin extraction & anti-phishing domain matching
        assertEquals("https://www.tiktok.com", ProfileBrowserDataStore.extractOrigin("https://www.tiktok.com/login?next=/home"))
        assertEquals("http://127.0.0.1:8080", ProfileBrowserDataStore.extractOrigin("http://127.0.0.1:8080/admin"))
        assertEquals("https://example.com", ProfileBrowserDataStore.extractOrigin("https://example.com:443/path"))
        assertTrue(ProfileBrowserDataStore.matchesDomain("https://www.tiktok.com", "tiktok.com"))
        assertTrue(ProfileBrowserDataStore.matchesDomain("https://accounts.tiktok.com", "tiktok.com"))
        assertTrue(ProfileBrowserDataStore.matchesDomain("http://127.0.0.1:8080", "127.0.0.1"))
        assertFalse("Lookalike domain must NEVER match", ProfileBrowserDataStore.matchesDomain("https://evil-tiktok.com", "tiktok.com"))
        assertFalse("Suffix spoofing must NEVER match", ProfileBrowserDataStore.matchesDomain("https://tiktok.com.evil.com", "tiktok.com"))

        // Upsert + dedupe password update
        storeA.upsertLogin("https://www.tiktok.com/login", "alice@example.com", "oldPass", nowMs = 1000L)
        storeA.upsertLogin("https://www.tiktok.com", "alice@example.com", "newPass123", nowMs = 2000L)
        storeA.upsertLogin("https://sellercentral.amazon.com", "shop@example.com", "amzPass", nowMs = 2500L)

        val allA = storeA.loadLogins()
        assertEquals(2, allA.size)
        val tiktokLogin = allA.first { it.origin == "https://www.tiktok.com" }
        assertEquals("newPass123", tiktokLogin.password)

        // eTLD+1 query matches subdomain login AND merges non-duplicate profile preset account
        val matchedTikTok = storeA.findMatchingLogins(
            requestedDomain = "tiktok.com",
            profileLoginUrl = "https://www.tiktok.com/login",
            profileUsername = "preset@example.com",
            profilePassword = "presetPassword"
        )
        assertEquals(2, matchedTikTok.size)
        assertTrue(matchedTikTok.any { it.username == "alice@example.com" && it.password == "newPass123" })
        assertTrue(matchedTikTok.any { it.username == "preset@example.com" && it.password == "presetPassword" && it.origin == "https://www.tiktok.com" })

        // Duplicate preset account (same origin + username) is NOT duplicated
        val dedupedPreset = storeA.findMatchingLogins(
            requestedDomain = "tiktok.com",
            profileLoginUrl = "https://www.tiktok.com/login",
            profileUsername = "alice@example.com",
            profilePassword = "stalePresetPassword"
        )
        assertEquals(1, dedupedPreset.size)
        assertEquals("newPass123", dedupedPreset[0].password)

        // Profile isolation
        assertTrue(storeB.loadLogins().isEmpty())

        // Mark used + delete + clear
        storeA.markLoginUsed(tiktokLogin.id, nowMs = 9999L)
        assertEquals(9999L, storeA.loadLogins().first { it.id == tiktokLogin.id }.lastUsedAt)
        storeA.deleteLogin(tiktokLogin.id)
        assertEquals(1, storeA.loadLogins().size)
        storeA.clearLogins()
        assertTrue(storeA.loadLogins().isEmpty())
    }

    @Test
    fun smartCookieImportAvoidsStaleOverwriteAndRespectsCleanupAndBackupRestore() = withTempDir { root ->
        val store = ProfileBrowserDataStore(root, "prof-cookie-sync")
        val geckoDir = File(root, "gecko_profiles/prof-cookie-sync").apply { mkdirs() }
        val cookiesDb = File(geckoDir, "cookies.sqlite")

        val exportedByExtension = """
            [
              {
                "domain": ".tiktok.com",
                "name": "sessionid",
                "value": "live_token_v1",
                "path": "/",
                "secure": true,
                "httpOnly": true,
                "sameSite": "no_restriction",
                "expirationDate": 1893456000.0
              }
            ]
        """.trimIndent()
        val normalizedByRoxy = """[{"domain":".tiktok.com","name":"sessionid","value":"live_token_v1","path":"/","secure":true,"httpOnly":true,"sameSite":"no_restriction","expirationDate":1893456000}]"""

        // Canonical hash MUST match regardless of 2-space JS formatting vs compact JSON vs float expirationDate
        assertEquals(
            ProfileBrowserDataStore.canonicalCookiesHash(exportedByExtension),
            ProfileBrowserDataStore.canonicalCookiesHash(normalizedByRoxy)
        )

        // 1. First launch (never synced before) -> MUST import
        assertTrue(store.shouldImportCookiesOnLaunch(normalizedByRoxy, clearCookieOnLaunch = false, geckoProfileDir = geckoDir))

        // 2. After sync on exit AND cookies.sqlite exists -> MUST NOT re-import stale copy over live Gecko cookies
        store.markCookiesSynced(exportedByExtension)
        cookiesDb.writeText("sqlite-header-bytes")
        assertFalse(store.shouldImportCookiesOnLaunch(normalizedByRoxy, clearCookieOnLaunch = false, geckoProfileDir = geckoDir))

        // 3. If user manually pastes NEW cookies in Profile Editor -> hash changed -> MUST import
        val editedCookies = """[{"domain":".tiktok.com","name":"sessionid","value":"manual_token_v2","secure":true}]"""
        assertTrue(store.shouldImportCookiesOnLaunch(editedCookies, clearCookieOnLaunch = false, geckoProfileDir = geckoDir))

        // 4. If cookies.sqlite is missing (backup restored to fresh phone / cache cleared) -> MUST re-import
        cookiesDb.delete()
        assertTrue(store.shouldImportCookiesOnLaunch(normalizedByRoxy, clearCookieOnLaunch = false, geckoProfileDir = geckoDir))

        // 5. If clearCookieOnLaunch is enabled -> NEVER re-import saved cookies
        assertFalse(store.shouldImportCookiesOnLaunch(normalizedByRoxy, clearCookieOnLaunch = true, geckoProfileDir = geckoDir))

        // 6. clearSessionArtifactsForProfile clears tabs & cookie sync marker while keeping saved logins & history
        store.saveTabsSnapshot(listOf(SavedTabRecord(url = "https://example.com", title = "Example")), 0)
        store.recordVisit("https://example.com", "Example")
        store.upsertLogin("https://example.com", "bob", "secret")
        ProfileBrowserDataStore.clearSessionArtifactsForProfile(root, "prof-cookie-sync")
        assertTrue(store.loadTabsSnapshot().tabs.isEmpty())
        assertEquals("", store.loadCookieSyncState().lastSyncedCookiesHash)
        assertEquals(1, store.loadHistory().size)
        assertEquals(1, store.loadLogins().size)

        // 7. deleteAllForProfile removes everything for this profile
        ProfileBrowserDataStore.deleteAllForProfile(root, "prof-cookie-sync")
        assertTrue(store.loadHistory().isEmpty())
        assertTrue(store.loadLogins().isEmpty())
    }

    @Test
    fun legacyProfileAndBackupJsonDeserializeWithoutNewBookmarkFields() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val legacyProfileJson = """
            {
              "id": "legacy-1",
              "name": "Old Profile",
              "startUrl": "https://browserleaks.com/ip"
            }
        """.trimIndent()
        val profile = json.decodeFromString<BrowserProfile>(legacyProfileJson)
        assertEquals("Old Profile", profile.name)
        assertTrue(profile.customBookmarks.isEmpty())

        val legacyBackupJson = """
            {
              "version": 1,
              "profiles": [$legacyProfileJson]
            }
        """.trimIndent()
        val bundle = json.decodeFromString<AppBackupBundle>(legacyBackupJson)
        assertEquals(1, bundle.profiles.size)
        assertTrue(bundle.globalBookmarks.isEmpty())
    }

    @Test
    fun validatesAndMatchesSessionStateUrisAgainstPersistedTabUrls() {
        // Reject blank, internal, non-http(s), and malformed URIs
        assertFalse(ProfileBrowserDataStore.isValidSessionStateUri(null))
        assertFalse(ProfileBrowserDataStore.isValidSessionStateUri(""))
        assertFalse(ProfileBrowserDataStore.isValidSessionStateUri("   "))
        assertFalse(ProfileBrowserDataStore.isValidSessionStateUri("about:blank"))
        assertFalse(ProfileBrowserDataStore.isValidSessionStateUri("ABOUT:BLANK"))
        assertFalse(ProfileBrowserDataStore.isValidSessionStateUri("about:newtab"))
        assertFalse(ProfileBrowserDataStore.isValidSessionStateUri("javascript:void(0)"))
        assertFalse(ProfileBrowserDataStore.isValidSessionStateUri("data:text/html;charset=utf-8;base64,PGh0bWw+"))
        assertFalse(ProfileBrowserDataStore.isValidSessionStateUri("file:///data/local/tmp/a.html"))
        assertFalse(ProfileBrowserDataStore.isValidSessionStateUri("moz-extension://abc/page.html"))
        assertFalse(ProfileBrowserDataStore.isValidSessionStateUri("https://"))
        assertFalse(ProfileBrowserDataStore.isValidSessionStateUri("https://:443/login"))
        assertFalse(ProfileBrowserDataStore.isValidSessionStateUri("https://example.com:99999/login"))
        assertFalse(ProfileBrowserDataStore.isValidSessionStateUri("https://bad host.com/path"))
        assertFalse(ProfileBrowserDataStore.isValidSessionStateUri("http://a:b:8080/path"))

        // Accept valid http(s) URIs including IPv6, custom ports, and unescaped query chars
        assertTrue(ProfileBrowserDataStore.isValidSessionStateUri("https://www.tiktok.com/explore"))
        assertTrue(ProfileBrowserDataStore.isValidSessionStateUri("http://127.0.0.1:8080/admin"))
        assertTrue(ProfileBrowserDataStore.isValidSessionStateUri("https://[::1]:8443/test"))
        assertTrue(ProfileBrowserDataStore.isValidSessionStateUri("https://www.amazon.com/s?k=phone case&ref=nb|1"))

        // Compatible URL matches (exact, root trailing slash, case-insensitive scheme/host, default ports)
        assertTrue(
            ProfileBrowserDataStore.isSessionStateUriCompatibleWithTab(
                stateCurrentUri = "https://www.tiktok.com/explore",
                expectedTabUrl = "https://www.tiktok.com/explore"
            )
        )
        assertTrue(
            ProfileBrowserDataStore.isSessionStateUriCompatibleWithTab(
                stateCurrentUri = "https://example.com/",
                expectedTabUrl = "https://example.com"
            )
        )
        assertTrue(
            ProfileBrowserDataStore.isSessionStateUriCompatibleWithTab(
                stateCurrentUri = "https://example.com/?a=1",
                expectedTabUrl = "https://example.com?a=1"
            )
        )
        assertTrue(
            ProfileBrowserDataStore.isSessionStateUriCompatibleWithTab(
                stateCurrentUri = "https://example.com/#top",
                expectedTabUrl = "https://example.com#top"
            )
        )
        assertTrue(
            ProfileBrowserDataStore.isSessionStateUriCompatibleWithTab(
                stateCurrentUri = "HTTPS://Example.COM:443/Path?x=1#",
                expectedTabUrl = "https://example.com/Path?x=1"
            )
        )
        assertTrue(
            ProfileBrowserDataStore.isSessionStateUriCompatibleWithTab(
                stateCurrentUri = "http://example.com:80/",
                expectedTabUrl = "http://example.com"
            )
        )
        assertTrue(
            ProfileBrowserDataStore.isSessionStateUriCompatibleWithTab(
                stateCurrentUri = "https://[::1]:443/home",
                expectedTabUrl = "https://[::1]/home"
            )
        )
        assertTrue(
            ProfileBrowserDataStore.isSessionStateUriCompatibleWithTab(
                stateCurrentUri = "https://www.amazon.com/s?k=phone case&ref=nb|1",
                expectedTabUrl = "https://www.amazon.com/s?k=phone case&ref=nb|1"
            )
        )

        // Reject blank, about:blank, non-http(s), or stale mismatched URLs
        assertFalse(
            ProfileBrowserDataStore.isSessionStateUriCompatibleWithTab(
                stateCurrentUri = "about:blank",
                expectedTabUrl = "https://www.tiktok.com/"
            )
        )
        assertFalse(
            ProfileBrowserDataStore.isSessionStateUriCompatibleWithTab(
                stateCurrentUri = "",
                expectedTabUrl = "https://www.tiktok.com/"
            )
        )
        assertFalse(
            ProfileBrowserDataStore.isSessionStateUriCompatibleWithTab(
                stateCurrentUri = "https://www.google.com/",
                expectedTabUrl = "https://www.tiktok.com/"
            )
        )
        assertFalse(
            ProfileBrowserDataStore.isSessionStateUriCompatibleWithTab(
                stateCurrentUri = "https://example.com/page1",
                expectedTabUrl = "https://example.com/page2"
            )
        )
        assertFalse(
            ProfileBrowserDataStore.isSessionStateUriCompatibleWithTab(
                stateCurrentUri = "https://example.com/Path",
                expectedTabUrl = "https://example.com/path"
            )
        )
        assertFalse(
            ProfileBrowserDataStore.isSessionStateUriCompatibleWithTab(
                stateCurrentUri = "https://example.com/search?q=old",
                expectedTabUrl = "https://example.com/search?q=new"
            )
        )
        assertFalse(
            ProfileBrowserDataStore.isSessionStateUriCompatibleWithTab(
                stateCurrentUri = "http://example.com/",
                expectedTabUrl = "https://example.com/"
            )
        )
        assertFalse(
            ProfileBrowserDataStore.isSessionStateUriCompatibleWithTab(
                stateCurrentUri = "http://127.0.0.1:8080/",
                expectedTabUrl = "http://127.0.0.1:9090/"
            )
        )
        assertFalse(
            ProfileBrowserDataStore.isSessionStateUriCompatibleWithTab(
                stateCurrentUri = "https://app.example.com/#/orders",
                expectedTabUrl = "https://app.example.com/#/settings"
            )
        )
        assertFalse(
            ProfileBrowserDataStore.isSessionStateUriCompatibleWithTab(
                stateCurrentUri = "https://example.com/",
                expectedTabUrl = "about:blank"
            )
        )
    }

    @Test
    fun cookieImportDecisionIgnoresEmptyPayloadsAndHandlesUnparseableStringsSafely() = withTempDir { root ->
        val store = ProfileBrowserDataStore(root, "prof-cookie-edge")
        val geckoDir = File(root, "gecko_profiles/prof-cookie-edge").apply { mkdirs() }

        assertFalse(store.shouldImportCookiesOnLaunch("", clearCookieOnLaunch = false, geckoProfileDir = geckoDir))
        assertFalse(store.shouldImportCookiesOnLaunch("   ", clearCookieOnLaunch = false, geckoProfileDir = geckoDir))
        assertFalse(store.shouldImportCookiesOnLaunch("[]", clearCookieOnLaunch = false, geckoProfileDir = geckoDir))
        assertFalse(store.shouldImportCookiesOnLaunch("  []  ", clearCookieOnLaunch = false, geckoProfileDir = geckoDir))

        // Invalid/unparseable cookie payload still hashes deterministically without crashing
        val h1 = ProfileBrowserDataStore.canonicalCookiesHash("{corrupt}")
        val h2 = ProfileBrowserDataStore.canonicalCookiesHash("  {corrupt}  ")
        assertTrue(h1.isNotBlank())
        assertEquals(h1, h2)
    }
}
