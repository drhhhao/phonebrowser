package com.phonebrowser.app.browser

import com.phonebrowser.app.data.model.BookmarkItem
import com.phonebrowser.app.data.model.BrowserHistoryEntry
import com.phonebrowser.app.data.storage.ProfileBrowserDataStore
import java.net.URI
import java.util.Locale

enum class BuiltInSiteBrand {
    CHATGPT,
    GROK,
    CLAUDE,
    GEMINI,
    GOOGLE,
    PERPLEXITY,
    DEEPSEEK,
    YOUTUBE,
    GITHUB,
    X,
    NOTION,
    SHIELD_WEB
}

data class QuickAccessSite(
    val label: String,
    val url: String,
    val isBuiltIn: Boolean = false
)

data class OpenTabRef(
    val index: Int,
    val url: String,
    val isStartPage: Boolean
)

data class CookieMeta(
    val domain: String,
    val name: String,
    val expirationDate: Double? = null,
    val hasValue: Boolean = true
)

sealed class QuickAccessAction {
    data class SwitchToTab(val tabIndex: Int) : QuickAccessAction()
    data class LoadUrl(val url: String, val usedLoggedInHistory: Boolean = false) : QuickAccessAction()
}

/**
 * Pure JVM-testable engine powering:
 * 1. Default AI / mainstream quick-access catalog & custom bookmark merging
 * 2. Official built-in brand icon matching
 * 3. Site-family identity & conservative auth-cookie login-state detection
 * 4. 3-layer smart direct navigation (App workspace URL -> Existing open tab -> Logged-in history page)
 */
object QuickAccessEngine {

    val defaultQuickAccessSites: List<QuickAccessSite> = listOf(
        QuickAccessSite(label = "ChatGPT", url = "https://chatgpt.com/", isBuiltIn = true),
        QuickAccessSite(label = "Grok", url = "https://grok.com/", isBuiltIn = true),
        QuickAccessSite(label = "Claude", url = "https://claude.ai/new", isBuiltIn = true),
        QuickAccessSite(label = "Gemini", url = "https://gemini.google.com/app", isBuiltIn = true),
        QuickAccessSite(label = "Google", url = "https://www.google.com/", isBuiltIn = true),
        QuickAccessSite(label = "Perplexity", url = "https://www.perplexity.ai/", isBuiltIn = true),
        QuickAccessSite(label = "DeepSeek", url = "https://chat.deepseek.com/", isBuiltIn = true),
        QuickAccessSite(label = "YouTube", url = "https://www.youtube.com/", isBuiltIn = true)
    )

    fun buildQuickAccessSites(
        enableCustomBookmarksOnly: Boolean,
        profileBookmarks: List<BookmarkItem>,
        globalBookmarks: List<BookmarkItem>
    ): List<QuickAccessSite> {
        val mergedCustom = ProfileBrowserDataStore.mergeBookmarks(profileBookmarks, globalBookmarks)
        if (enableCustomBookmarksOnly) {
            return mergedCustom.map { QuickAccessSite(label = it.title, url = it.url, isBuiltIn = false) }
        }
        val out = mutableListOf<QuickAccessSite>()
        val seenKeys = HashSet<String>()
        defaultQuickAccessSites.forEach { site ->
            out.add(site)
            seenKeys.add(dedupKeyForQuickAccess(site.url))
        }
        mergedCustom.forEach { bm ->
            val key = dedupKeyForQuickAccess(bm.url)
            if (seenKeys.add(key)) {
                out.add(QuickAccessSite(label = bm.title, url = bm.url, isBuiltIn = false))
            }
        }
        return out
    }

    internal fun dedupKeyForQuickAccess(rawUrl: String): String {
        val normalized = ProfileBrowserDataStore.normalizeBookmarkUrl(rawUrl)
        if (normalized.isEmpty()) return rawUrl.trim().lowercase(Locale.ROOT)
        val siteKey = siteKeyForUrl(normalized)
        val path = extractNormalizedPath(normalized)
        if (isGenericEntryPath(path)) {
            return "entry:$siteKey"
        }
        return "$siteKey$path"
    }

    fun matchBuiltInBrand(rawUrl: String): BuiltInSiteBrand? {
        val host = ProfileBrowserDataStore.extractHost(rawUrl).lowercase(Locale.ROOT)
        if (host.isEmpty()) return null
        val path = extractNormalizedPath(rawUrl)

        return when {
            host == "chatgpt.com" || host.endsWith(".chatgpt.com") ||
                host == "chat.openai.com" || host == "openai.com" || host.endsWith(".openai.com") ->
                BuiltInSiteBrand.CHATGPT

            host == "grok.com" || host.endsWith(".grok.com") ||
                host == "x.ai" || host.endsWith(".x.ai") ->
                BuiltInSiteBrand.GROK

            host == "claude.ai" || host.endsWith(".claude.ai") ||
                host == "anthropic.com" || host.endsWith(".anthropic.com") ->
                BuiltInSiteBrand.CLAUDE

            host == "gemini.google.com" ->
                BuiltInSiteBrand.GEMINI

            host == "google.com" || host == "www.google.com" || host == "m.google.com" ||
                isRegionalGoogleSearchHost(host) ->
                BuiltInSiteBrand.GOOGLE

            host == "perplexity.ai" || host.endsWith(".perplexity.ai") ->
                BuiltInSiteBrand.PERPLEXITY

            host == "deepseek.com" || host.endsWith(".deepseek.com") ->
                BuiltInSiteBrand.DEEPSEEK

            host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtu.be" ->
                BuiltInSiteBrand.YOUTUBE

            host == "abrahamjuliot.github.io" && path.contains("creepjs") ->
                BuiltInSiteBrand.SHIELD_WEB

            host == "browserleaks.com" || host.endsWith(".browserleaks.com") ||
                host == "pixelscan.net" || host.endsWith(".pixelscan.net") ||
                host == "iphey.com" || host.endsWith(".iphey.com") ||
                host == "whoer.net" || host.endsWith(".whoer.net") ->
                BuiltInSiteBrand.SHIELD_WEB

            host == "github.com" || host.endsWith(".github.com") ->
                BuiltInSiteBrand.GITHUB

            host == "x.com" || host.endsWith(".x.com") ||
                host == "twitter.com" || host.endsWith(".twitter.com") ->
                BuiltInSiteBrand.X

            host == "notion.so" || host.endsWith(".notion.so") ||
                host == "notion.site" || host.endsWith(".notion.site") ->
                BuiltInSiteBrand.NOTION

            else -> null
        }
    }

    private fun isRegionalGoogleSearchHost(host: String): Boolean {
        val stripped = host.removePrefix("www.").removePrefix("m.")
        return stripped == "google.com" ||
            stripped.startsWith("google.co.") ||
            stripped.startsWith("google.com.")
    }

    /**
     * Computes a stable site-family key so distinct products on the same root domain
     * (e.g. `gemini.google.com` vs `www.google.com`, `sellercentral.amazon.com` vs `amazon.com`)
     * NEVER collide, while canonical aliases (`chat.openai.com` <-> `chatgpt.com`,
     * `twitter.com` <-> `x.com`, `m.youtube.com` <-> `youtube.com`) unify cleanly.
     */
    fun siteKeyForUrl(rawUrl: String): String {
        val host = ProfileBrowserDataStore.extractHost(rawUrl).lowercase(Locale.ROOT)
        if (host.isEmpty()) return ""
        val stripped = host
            .removePrefix("www.")
            .removePrefix("m.")
            .removePrefix("mobile.")

        return when {
            stripped == "chatgpt.com" || stripped.endsWith(".chatgpt.com") || stripped == "chat.openai.com" ->
                "chatgpt.com"
            stripped == "grok.com" || stripped.endsWith(".grok.com") ->
                "grok.com"
            stripped == "claude.ai" || stripped.endsWith(".claude.ai") ->
                "claude.ai"
            stripped == "gemini.google.com" ->
                "gemini.google.com"
            isRegionalGoogleSearchHost(host) ->
                "google.com"
            stripped == "perplexity.ai" || stripped.endsWith(".perplexity.ai") ->
                "perplexity.ai"
            stripped == "deepseek.com" || stripped == "chat.deepseek.com" ->
                "chat.deepseek.com"
            stripped == "youtube.com" || stripped == "youtu.be" ->
                "youtube.com"
            stripped == "x.com" || stripped == "twitter.com" ->
                "x.com"
            stripped == "notion.so" || stripped.endsWith(".notion.so") ->
                "notion.so"
            else -> stripped
        }
    }

    fun isBuiltInFallbackLetter(title: String, url: String): String {
        val cleanTitle = title.trim()
        if (cleanTitle.isNotEmpty()) {
            val ch = cleanTitle.first()
            return if (ch.code > 127) ch.toString() else ch.uppercaseChar().toString()
        }
        val host = ProfileBrowserDataStore.extractHost(url)
            .removePrefix("www.")
            .removePrefix("m.")
        val ch = host.firstOrNull { it.isLetterOrDigit() } ?: 'W'
        return ch.uppercaseChar().toString()
    }

    // ==================== LOGIN COOKIE DETECTION ====================

    private val googleAuthCookieNames = setOf(
        "sid", "hsid", "ssid", "apisid", "sapisid",
        "__secure-1psid", "__secure-3psid", "__secure-1papisid", "__secure-3papisid"
    )

    private val chatGptAuthCookieNames = setOf(
        "__secure-next-auth.session-token",
        "__secure-next-auth.session-token.0",
        "__secure-next-auth.session-token.1",
        "next-auth.session-token",
        "_puid"
    )

    private val grokAuthCookieNames = setOf("sso", "sso-rw", "x-userid", "auth_token")
    private val claudeAuthCookieNames = setOf("sessionkey", "lastactiveorg")
    private val youtubeAuthCookieNames = googleAuthCookieNames + setOf("login_info")
    private val perplexityAuthCookieNames = setOf(
        "__secure-next-auth.session-token",
        "__secure-next-auth.session-token.0",
        "next-auth.session-token"
    )
    private val deepSeekAuthCookieNames = setOf("ds_session_id", "usertoken", "deepseek_session")
    private val githubAuthCookieNames = setOf("user_session", "dotcom_user", "__host-user_session_same_site")
    private val xAuthCookieNames = setOf("auth_token", "twid")
    private val notionAuthCookieNames = setOf("token_v2", "notion_user_id")

    private val nonAuthCookieNames = setOf(
        "_ga", "_gid", "_gat", "_fbp", "_fbc", "_gcl_au",
        "__cf_bm", "cf_clearance", "__cflb", "_cfuvid",
        "consent", "socs", "aec", "nid", "pref", "ysc", "visitor_info1_live", "gps",
        "ak_bmsc", "bm_sz", "bm_sv", "_abck", "aws-waf-token", "hwwafsesid",
        "csrftoken", "csrf_token", "xsrf-token", "_csrf",
        "lang", "locale", "language", "theme", "tz", "timezone",
        "oai-did", "oai-hlib", "pplx.visitor-id", "intercom-device-id",
        "optanonconsent", "cookieconsent_status"
    )

    private val genericAuthNameTokens = listOf(
        "session-token", "session_token", "sessionid", "session_id", "sessionkey",
        "phpsessid", "jsessionid", "connect.sid", "auth_token", "authtoken",
        "access_token", "refresh_token", "id_token", "logged_in", "login_info",
        "remember_user", "remember_token", "user_session", "dotcom_user",
        "at-main", "sess-at-main", "x-main", "sessionid_ss", "sid_tt", "token_v2"
    )

    fun detectLoggedInSiteKeys(
        cookies: List<CookieMeta>,
        knownUrls: Collection<String> = emptyList(),
        nowEpochSec: Double = System.currentTimeMillis() / 1000.0
    ): Set<String> {
        if (cookies.isEmpty()) return emptySet()
        val activeCookies = cookies.filter { c ->
            c.hasValue &&
                c.name.isNotBlank() &&
                c.domain.isNotBlank() &&
                (c.expirationDate == null || c.expirationDate <= 0.0 || c.expirationDate > nowEpochSec)
        }
        if (activeCookies.isEmpty()) return emptySet()

        val result = LinkedHashSet<String>()

        for (cookie in activeCookies) {
            val cleanDomain = cookie.domain.trim().trimStart('.').lowercase(Locale.ROOT)
            val nameLower = cookie.name.trim().lowercase(Locale.ROOT)

            if ((cleanDomain == "chatgpt.com" || cleanDomain.endsWith(".chatgpt.com") ||
                    cleanDomain == "openai.com" || cleanDomain.endsWith(".openai.com")) &&
                (nameLower in chatGptAuthCookieNames || nameLower.startsWith("__secure-next-auth.session-token"))
            ) {
                result.add("chatgpt.com")
            }

            if ((cleanDomain == "grok.com" || cleanDomain.endsWith(".grok.com") ||
                    cleanDomain == "x.ai" || cleanDomain.endsWith(".x.ai")) &&
                nameLower in grokAuthCookieNames
            ) {
                result.add("grok.com")
            }

            if ((cleanDomain == "claude.ai" || cleanDomain.endsWith(".claude.ai")) &&
                nameLower in claudeAuthCookieNames
            ) {
                result.add("claude.ai")
            }

            if ((cleanDomain == "google.com" || cleanDomain.endsWith(".google.com")) &&
                nameLower in googleAuthCookieNames
            ) {
                result.add("google.com")
                result.add("gemini.google.com")
            }

            if ((cleanDomain == "youtube.com" || cleanDomain.endsWith(".youtube.com")) &&
                nameLower in youtubeAuthCookieNames
            ) {
                result.add("youtube.com")
            }

            if ((cleanDomain == "perplexity.ai" || cleanDomain.endsWith(".perplexity.ai")) &&
                (nameLower in perplexityAuthCookieNames || nameLower.startsWith("__secure-next-auth.session-token"))
            ) {
                result.add("perplexity.ai")
            }

            if ((cleanDomain == "deepseek.com" || cleanDomain.endsWith(".deepseek.com")) &&
                (nameLower in deepSeekAuthCookieNames || nameLower.startsWith("intercom-session-"))
            ) {
                result.add("chat.deepseek.com")
            }

            if ((cleanDomain == "github.com" || cleanDomain.endsWith(".github.com")) &&
                nameLower in githubAuthCookieNames
            ) {
                result.add("github.com")
            }

            if ((cleanDomain == "x.com" || cleanDomain.endsWith(".x.com") ||
                    cleanDomain == "twitter.com" || cleanDomain.endsWith(".twitter.com")) &&
                nameLower in xAuthCookieNames
            ) {
                result.add("x.com")
            }

            if ((cleanDomain == "notion.so" || cleanDomain.endsWith(".notion.so") ||
                    cleanDomain == "notion.site" || cleanDomain.endsWith(".notion.site")) &&
                nameLower in notionAuthCookieNames
            ) {
                result.add("notion.so")
            }
        }

        // Evaluate custom / non-flagship domains from known quick-access / history URLs
        val flagshipKeys = setOf(
            "chatgpt.com", "grok.com", "claude.ai", "gemini.google.com",
            "google.com", "perplexity.ai", "chat.deepseek.com", "youtube.com",
            "github.com", "x.com", "notion.so"
        )
        for (url in knownUrls) {
            val host = ProfileBrowserDataStore.extractHost(url)
            if (host.isEmpty()) continue
            val siteKey = siteKeyForUrl(url)
            if (siteKey.isEmpty() || siteKey in flagshipKeys || siteKey in result) continue
            val hasCustomAuth = activeCookies.any { cookie ->
                cookieDomainMatchesHost(cookie.domain, host) && isLikelyGenericAuthCookie(cookie.name)
            }
            if (hasCustomAuth) {
                result.add(siteKey)
            }
        }

        return result
    }

    internal fun cookieDomainMatchesHost(cookieDomain: String, targetHost: String): Boolean {
        val cDomain = cookieDomain.trim().trimStart('.').lowercase(Locale.ROOT)
        val tHost = targetHost.trim().trimStart('.').lowercase(Locale.ROOT)
        if (cDomain.isEmpty() || tHost.isEmpty()) return false
        return tHost == cDomain || tHost.endsWith(".$cDomain")
    }

    internal fun isLikelyGenericAuthCookie(rawName: String): Boolean {
        val name = rawName.trim().lowercase(Locale.ROOT)
        if (name.isEmpty() || name in nonAuthCookieNames) return false
        if (name.startsWith("_ga") || name.startsWith("_gid") || name.startsWith("__utm")) return false
        if (name.contains("csrf") || name.contains("xsrf") || name.contains("consent")) return false
        return genericAuthNameTokens.any { token -> name == token || name.contains(token) }
    }

    // ==================== 3-LAYER DIRECT NAVIGATION ====================

    private val authPathSegments = listOf(
        "/login", "/signin", "/sign-in", "/signup", "/sign-up",
        "/auth", "/oauth", "/sso", "/logout", "/signout", "/sign-out",
        "/register", "/verify", "/challenge", "/checkpoint", "/cdn-cgi",
        "/servicelogin", "/accounts/", "/consent", "/callback", "/error"
    )

    private val authHostPrefixes = listOf(
        "accounts.", "auth.", "auth0.", "login.", "signin.", "sso.", "id."
    )

    private val cleanHomeOnlySiteKeys = setOf("google.com", "youtube.com")

    fun isAuthOrTransientUrl(rawUrl: String): Boolean {
        val host = ProfileBrowserDataStore.extractHost(rawUrl).lowercase(Locale.ROOT)
        if (host.isEmpty()) return true
        if (authHostPrefixes.any { host.startsWith(it) }) return true

        val path = extractNormalizedPath(rawUrl)
        if (authPathSegments.any { seg -> path == seg || path.startsWith("$seg/") || path.contains(seg) }) {
            return true
        }
        // Ephemeral search queries
        if (path == "/search" || path.startsWith("/search/") || path == "/results") {
            return true
        }
        return false
    }

    private fun isGenericEntryPath(normalizedPath: String): Boolean {
        return normalizedPath.isEmpty() ||
            normalizedPath == "/" ||
            normalizedPath == "/new" ||
            normalizedPath == "/app" ||
            normalizedPath == "/home" ||
            normalizedPath == "/index.html"
    }

    internal fun extractNormalizedPath(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
        val rawPath = runCatching { URI(withScheme).path }.getOrNull().orEmpty()
        return rawPath.lowercase(Locale.ROOT).trimEnd('/')
    }

    /**
     * Finds the best existing open tab matching a quick-access target URL.
     * - For root/entry shortcuts: matches any open tab in the same site family, preferring non-auth content tabs.
     * - For deep-linked custom bookmarks (e.g. `github.com/org/repo`): requires canonical URL or path prefix match.
     */
    fun findMatchingOpenTabIndex(
        targetUrl: String,
        openTabs: List<OpenTabRef>
    ): Int? {
        val normalizedTarget = ProfileBrowserDataStore.normalizeBookmarkUrl(targetUrl).ifBlank { targetUrl.trim() }
        val targetSiteKey = siteKeyForUrl(normalizedTarget)
        if (targetSiteKey.isEmpty()) return null

        val targetPath = extractNormalizedPath(normalizedTarget)
        val isEntryShortcut = isGenericEntryPath(targetPath)
        val canonicalTarget = ProfileBrowserDataStore.canonicalizeHttpUrlForMatch(normalizedTarget)

        val matchingTabs = openTabs.filter { tab ->
            if (tab.isStartPage || tab.url.isBlank()) return@filter false
            if (isEntryShortcut) {
                siteKeyForUrl(tab.url) == targetSiteKey
            } else {
                val canonicalTab = ProfileBrowserDataStore.canonicalizeHttpUrlForMatch(tab.url)
                (canonicalTarget != null && canonicalTab == canonicalTarget) ||
                    (siteKeyForUrl(tab.url) == targetSiteKey &&
                        extractNormalizedPath(tab.url).startsWith(targetPath))
            }
        }
        if (matchingTabs.isEmpty()) return null

        val nonAuthTab = matchingTabs.lastOrNull { !isAuthOrTransientUrl(it.url) }
        return (nonAuthTab ?: matchingTabs.last()).index
    }

    /**
     * Resolves a click on any quick-access site using the confirmed 3-layer direct strategy:
     * 1. Layer 2: If an open tab already exists for this site, switch directly to it.
     * 2. Layer 3: If this profile has active login cookies for this site AND history has a recent
     *    non-login in-app workspace URL for it (for entry shortcuts on non-search/video sites), jump straight there.
     * 3. Layer 1: Otherwise load the direct app workspace URL so existing Gecko cookies auto-enter logged-in state.
     */
    fun resolveQuickAccessAction(
        targetUrl: String,
        openTabs: List<OpenTabRef>,
        historyEntries: List<BrowserHistoryEntry>,
        loggedInSiteKeys: Set<String>
    ): QuickAccessAction {
        val normalizedTarget = ProfileBrowserDataStore.normalizeBookmarkUrl(targetUrl).ifBlank { targetUrl.trim() }

        // Layer 2: Switch directly to an existing open tab for this site
        findMatchingOpenTabIndex(normalizedTarget, openTabs)?.let { tabIdx ->
            return QuickAccessAction.SwitchToTab(tabIdx)
        }

        // Layer 3: Logged-in Cookie present + recent non-login in-app history page
        val siteKey = siteKeyForUrl(normalizedTarget)
        val targetPath = extractNormalizedPath(normalizedTarget)
        if (siteKey.isNotEmpty() &&
            siteKey in loggedInSiteKeys &&
            isGenericEntryPath(targetPath) &&
            siteKey !in cleanHomeOnlySiteKeys
        ) {
            val loggedInHistoryCandidate = historyEntries
                .asSequence()
                .filter { entry ->
                    siteKeyForUrl(entry.url) == siteKey &&
                        !isAuthOrTransientUrl(entry.url) &&
                        ProfileBrowserDataStore.isRecordableHistoryUrl(entry.url)
                }
                .firstOrNull { entry ->
                    val entryPath = extractNormalizedPath(entry.url)
                    entryPath.isNotEmpty() && entryPath != targetPath
                }

            if (loggedInHistoryCandidate != null) {
                return QuickAccessAction.LoadUrl(
                    url = loggedInHistoryCandidate.url,
                    usedLoggedInHistory = true
                )
            }
        }

        // Layer 1: Direct app workspace entry URL
        return QuickAccessAction.LoadUrl(
            url = normalizedTarget,
            usedLoggedInHistory = false
        )
    }

    /**
     * Resolves a click on a "Recently Visited" history item:
     * if that exact canonical URL is already open in a tab, switch directly to it; otherwise load it.
     */
    fun resolveHistoryItemAction(
        historyUrl: String,
        openTabs: List<OpenTabRef>
    ): QuickAccessAction {
        val targetCanonical = ProfileBrowserDataStore.canonicalizeHttpUrlForMatch(historyUrl)
        if (targetCanonical != null) {
            val exactMatch = openTabs.lastOrNull { tab ->
                !tab.isStartPage &&
                    ProfileBrowserDataStore.canonicalizeHttpUrlForMatch(tab.url) == targetCanonical
            }
            if (exactMatch != null) {
                return QuickAccessAction.SwitchToTab(exactMatch.index)
            }
        }
        return QuickAccessAction.LoadUrl(url = historyUrl, usedLoggedInHistory = false)
    }
}
