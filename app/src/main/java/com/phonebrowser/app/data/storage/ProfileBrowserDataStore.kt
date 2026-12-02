package com.phonebrowser.app.data.storage

import com.phonebrowser.app.data.model.BookmarkItem
import com.phonebrowser.app.data.model.BrowserHistoryEntry
import com.phonebrowser.app.data.model.RoxyUtils
import com.phonebrowser.app.data.model.SavedLoginEntry
import com.phonebrowser.app.data.model.SavedTabRecord
import com.phonebrowser.app.data.model.SavedTabsSnapshot
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

@Serializable
data class CookieSyncState(
    val lastSyncedCookiesHash: String = "",
    val lastSyncedAt: Long = 0L
)

/**
 * Isolated per-profile on-disk browser state store rooted at
 * `filesDir/profile_browser_data/<sanitizedProfileId>/`.
 *
 * Safe to use inside BOTH the main UI process and the isolated `:browser0` GeckoView
 * process without touching main-process singletons or cross-process SQLite locks.
 * All writes use temp-file + atomic rename so abrupt process termination never corrupts JSON.
 */
class ProfileBrowserDataStore(
    private val filesDir: File,
    private val profileId: String
) {
    private val ioLock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val profileDataDir: File
        get() = profileDirFor(filesDir, profileId)

    private val tabsFile: File get() = File(profileDataDir, FILE_TABS)
    private val historyFile: File get() = File(profileDataDir, FILE_HISTORY)
    private val loginsFile: File get() = File(profileDataDir, FILE_LOGINS)
    private val cookieSyncFile: File get() = File(profileDataDir, FILE_COOKIE_SYNC)

    // ==================== 1. SAVED TABS (keepTabsOnClose) ====================

    fun loadTabsSnapshot(): SavedTabsSnapshot = synchronized(ioLock) {
        val raw = readTextSafe(tabsFile) ?: return SavedTabsSnapshot()
        val parsed = runCatching { json.decodeFromString<SavedTabsSnapshot>(raw) }.getOrNull()
            ?: return SavedTabsSnapshot()
        if (parsed.tabs.isEmpty()) return SavedTabsSnapshot()
        val clampedIdx = parsed.activeIndex.coerceIn(0, parsed.tabs.lastIndex)
        parsed.copy(activeIndex = clampedIdx)
    }

    fun saveTabsSnapshot(
        tabs: List<SavedTabRecord>,
        activeIndex: Int,
        nowMs: Long = System.currentTimeMillis()
    ): SavedTabsSnapshot = synchronized(ioLock) {
        val cleaned = tabs.take(MAX_SAVED_TABS).map { tab ->
            val safeState = if (tab.sessionStateJson.length > MAX_SESSION_STATE_CHARS) "" else tab.sessionStateJson
            val trimmedTitle = tab.title.trim()
            val resolvedTitle = when {
                tab.isStartPage -> trimmedTitle.ifBlank { "新标签页" }
                trimmedTitle.isNotBlank() && trimmedTitle != "新标签页" && trimmedTitle != "加载中..." -> trimmedTitle
                else -> extractHost(tab.url).removePrefix("www.").ifBlank { "标签页" }
            }
            tab.copy(
                url = tab.url.trim(),
                title = resolvedTitle,
                sessionStateJson = safeState
            )
        }
        if (cleaned.isEmpty()) {
            clearTabsSnapshot()
            return SavedTabsSnapshot(activeIndex = 0, tabs = emptyList(), updatedAt = nowMs)
        }
        val snapshot = SavedTabsSnapshot(
            activeIndex = activeIndex.coerceIn(0, cleaned.lastIndex),
            tabs = cleaned,
            updatedAt = nowMs
        )
        writeTextAtomic(tabsFile, json.encodeToString(snapshot))
        snapshot
    }

    fun clearTabsSnapshot() = synchronized(ioLock) {
        runCatching { if (tabsFile.exists()) tabsFile.delete() }
    }

    // ==================== 2. BROWSING HISTORY (saveHistory) ====================

    fun loadHistory(): List<BrowserHistoryEntry> = synchronized(ioLock) {
        val raw = readTextSafe(historyFile) ?: return emptyList()
        runCatching { json.decodeFromString<List<BrowserHistoryEntry>>(raw) }
            .getOrDefault(emptyList())
            .sortedByDescending { it.visitedAt }
    }

    fun recordVisit(
        rawUrl: String,
        rawTitle: String = "",
        visitedAt: Long = System.currentTimeMillis()
    ): List<BrowserHistoryEntry> = synchronized(ioLock) {
        val url = rawUrl.trim()
        if (!isRecordableHistoryUrl(url)) return loadHistory()

        val current = loadHistory().toMutableList()
        val existingIdx = current.indexOfFirst { it.url.equals(url, ignoreCase = false) }
        val cleanTitle = rawTitle.trim()

        if (existingIdx >= 0) {
            val old = current.removeAt(existingIdx)
            val resolvedTitle = when {
                cleanTitle.isNotBlank() && cleanTitle != "加载中..." && cleanTitle != "新标签页" -> cleanTitle
                old.title.isNotBlank() -> old.title
                else -> extractHost(url).ifBlank { url }
            }
            current.add(
                0,
                old.copy(
                    title = resolvedTitle,
                    visitedAt = visitedAt,
                    visitCount = (old.visitCount + 1).coerceAtLeast(1)
                )
            )
        } else {
            val resolvedTitle = when {
                cleanTitle.isNotBlank() && cleanTitle != "加载中..." && cleanTitle != "新标签页" -> cleanTitle
                else -> extractHost(url).ifBlank { url }
            }
            current.add(
                0,
                BrowserHistoryEntry(
                    id = UUID.randomUUID().toString(),
                    url = url,
                    title = resolvedTitle,
                    visitedAt = visitedAt,
                    visitCount = 1
                )
            )
        }

        val capped = current.sortedByDescending { it.visitedAt }.take(MAX_HISTORY_ENTRIES)
        writeTextAtomic(historyFile, json.encodeToString(capped))
        capped
    }

    fun updateHistoryTitle(rawUrl: String, rawTitle: String): List<BrowserHistoryEntry> = synchronized(ioLock) {
        val url = rawUrl.trim()
        val title = rawTitle.trim()
        if (!isRecordableHistoryUrl(url) || title.isBlank() || title == "加载中..." || title == "新标签页") {
            return loadHistory()
        }
        val current = loadHistory().toMutableList()
        val idx = current.indexOfFirst { it.url == url }
        if (idx < 0 || current[idx].title == title) return current
        current[idx] = current[idx].copy(title = title)
        writeTextAtomic(historyFile, json.encodeToString(current))
        current
    }

    fun deleteHistoryEntry(entryId: String): List<BrowserHistoryEntry> = synchronized(ioLock) {
        val updated = loadHistory().filterNot { it.id == entryId }
        writeTextAtomic(historyFile, json.encodeToString(updated))
        updated
    }

    fun clearHistory() = synchronized(ioLock) {
        runCatching { if (historyFile.exists()) historyFile.delete() }
    }

    fun queryHistorySuggestions(query: String, limit: Int = 8): List<BrowserHistoryEntry> {
        val entries = loadHistory()
        return rankHistorySuggestions(entries, query, limit)
    }

    // ==================== 3. SAVED LOGINS / PASSWORDS ====================

    fun loadLogins(): List<SavedLoginEntry> = synchronized(ioLock) {
        val raw = readTextSafe(loginsFile) ?: return emptyList()
        runCatching { json.decodeFromString<List<SavedLoginEntry>>(raw) }
            .getOrDefault(emptyList())
            .sortedByDescending { maxOf(it.lastUsedAt, it.updatedAt) }
    }

    fun upsertLogin(
        origin: String,
        username: String,
        password: String,
        formActionOrigin: String = "",
        httpRealm: String = "",
        guid: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ): List<SavedLoginEntry> = synchronized(ioLock) {
        val normalizedOrigin = extractOrigin(origin)
        val cleanUser = username.trim()
        if (normalizedOrigin.isBlank() || password.isEmpty()) return loadLogins()

        val normalizedAction = if (formActionOrigin.isNotBlank()) extractOrigin(formActionOrigin) else normalizedOrigin
        val current = loadLogins().toMutableList()
        val existingIdx = current.indexOfFirst { existing ->
            (!guid.isNullOrBlank() && existing.id == guid) ||
                (extractOrigin(existing.origin).equals(normalizedOrigin, ignoreCase = true) &&
                    existing.username.equals(cleanUser, ignoreCase = false))
        }

        if (existingIdx >= 0) {
            val old = current.removeAt(existingIdx)
            current.add(
                0,
                old.copy(
                    origin = normalizedOrigin,
                    formActionOrigin = normalizedAction,
                    httpRealm = httpRealm.trim(),
                    username = cleanUser,
                    password = password,
                    updatedAt = nowMs
                )
            )
        } else {
            current.add(
                0,
                SavedLoginEntry(
                    id = guid?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString(),
                    origin = normalizedOrigin,
                    formActionOrigin = normalizedAction,
                    httpRealm = httpRealm.trim(),
                    username = cleanUser,
                    password = password,
                    createdAt = nowMs,
                    updatedAt = nowMs,
                    lastUsedAt = 0L
                )
            )
        }

        val capped = current.take(MAX_LOGIN_ENTRIES)
        writeTextAtomic(loginsFile, json.encodeToString(capped))
        capped
    }

    fun markLoginUsed(idOrGuid: String, nowMs: Long = System.currentTimeMillis()): List<SavedLoginEntry> = synchronized(ioLock) {
        if (idOrGuid.isBlank()) return loadLogins()
        val current = loadLogins().toMutableList()
        val idx = current.indexOfFirst { it.id == idOrGuid }
        if (idx < 0) return current
        current[idx] = current[idx].copy(lastUsedAt = nowMs)
        writeTextAtomic(loginsFile, json.encodeToString(current))
        current
    }

    fun deleteLogin(id: String): List<SavedLoginEntry> = synchronized(ioLock) {
        val updated = loadLogins().filterNot { it.id == id }
        writeTextAtomic(loginsFile, json.encodeToString(updated))
        updated
    }

    fun clearLogins() = synchronized(ioLock) {
        runCatching { if (loginsFile.exists()) loginsFile.delete() }
    }

    fun findMatchingLogins(
        requestedDomain: String?,
        profileLoginUrl: String = "",
        profileUsername: String = "",
        profilePassword: String = ""
    ): List<SavedLoginEntry> {
        val saved = loadLogins()
        val candidates = mutableListOf<SavedLoginEntry>()
        candidates.addAll(saved)

        // Include pre-configured RoxyBrowser profile account credentials if configured & not already duplicated
        if (profileUsername.isNotBlank() && profilePassword.isNotBlank() && profileLoginUrl.isNotBlank()) {
            val profileOrigin = extractOrigin(profileLoginUrl)
            if (profileOrigin.isNotBlank()) {
                val duplicate = candidates.any {
                    extractOrigin(it.origin).equals(profileOrigin, ignoreCase = true) &&
                        it.username == profileUsername.trim()
                }
                if (!duplicate) {
                    candidates.add(
                        SavedLoginEntry(
                            id = "profile-account-${sha256Hex("$profileOrigin|$profileUsername").take(12)}",
                            origin = profileOrigin,
                            formActionOrigin = profileOrigin,
                            username = profileUsername.trim(),
                            password = profilePassword,
                            createdAt = 0L,
                            updatedAt = 0L
                        )
                    )
                }
            }
        }

        val domainFilter = requestedDomain?.trim().orEmpty()
        if (domainFilter.isBlank()) return candidates
        return candidates.filter { matchesDomain(it.origin, domainFilter) }
    }

    // ==================== 4. COOKIE SYNC STATE ====================

    fun loadCookieSyncState(): CookieSyncState = synchronized(ioLock) {
        val raw = readTextSafe(cookieSyncFile) ?: return CookieSyncState()
        runCatching { json.decodeFromString<CookieSyncState>(raw) }.getOrDefault(CookieSyncState())
    }

    fun markCookiesSynced(cookiesJson: String, nowMs: Long = System.currentTimeMillis()) = synchronized(ioLock) {
        val hash = canonicalCookiesHash(cookiesJson)
        val state = CookieSyncState(lastSyncedCookiesHash = hash, lastSyncedAt = nowMs)
        writeTextAtomic(cookieSyncFile, json.encodeToString(state))
    }

    fun clearCookieSyncState() = synchronized(ioLock) {
        runCatching { if (cookieSyncFile.exists()) cookieSyncFile.delete() }
    }

    fun shouldImportCookiesOnLaunch(
        normalizedCookiesJson: String,
        clearCookieOnLaunch: Boolean,
        geckoProfileDir: File
    ): Boolean {
        if (clearCookieOnLaunch) return false
        val trimmed = normalizedCookiesJson.trim()
        if (trimmed.isEmpty() || trimmed == "[]") return false
        val state = loadCookieSyncState()
        if (state.lastSyncedCookiesHash.isBlank()) return true
        val currentHash = canonicalCookiesHash(trimmed)
        if (currentHash != state.lastSyncedCookiesHash) return true
        val cookiesDb = File(geckoProfileDir, "cookies.sqlite")
        if (!cookiesDb.exists() || cookiesDb.length() == 0L) return true
        return false
    }

    // ==================== INTERNAL ATOMIC IO ====================

    private fun readTextSafe(file: File): String? {
        if (!file.isFile) return null
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    private fun writeTextAtomic(target: File, content: String) {
        val parent = target.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val tmp = File(parent, "${target.name}.${UUID.randomUUID().toString().take(8)}.tmp")
        try {
            tmp.writeText(content, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                // On Windows / certain Android FS edge cases, target must be deleted before rename
                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) {
                    target.writeText(content, Charsets.UTF_8)
                }
            }
        } finally {
            if (tmp.exists()) runCatching { tmp.delete() }
        }
    }

    companion object {
        private const val ROOT_DIR_NAME = "profile_browser_data"
        private const val FILE_TABS = "tabs.json"
        private const val FILE_HISTORY = "history.json"
        private const val FILE_LOGINS = "logins.json"
        private const val FILE_COOKIE_SYNC = "cookie_sync_state.json"

        const val MAX_SAVED_TABS = 50
        const val MAX_SESSION_STATE_CHARS = 512_000
        const val MAX_HISTORY_ENTRIES = 1000
        const val MAX_LOGIN_ENTRIES = 500

        private val bookmarkJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        internal fun sanitizeProfileId(profileId: String): String {
            val cleaned = profileId.trim().replace(Regex("[^A-Za-z0-9._-]"), "_")
            return cleaned.ifBlank { "default" }
        }

        fun profileDirFor(filesDir: File, profileId: String): File {
            return File(File(filesDir, ROOT_DIR_NAME), sanitizeProfileId(profileId))
        }

        /**
         * Deletes ALL stored tabs, history, logins, and cookie sync metadata for a deleted profile.
         */
        fun deleteAllForProfile(filesDir: File, profileId: String) {
            runCatching {
                val dir = profileDirFor(filesDir, profileId)
                if (dir.exists()) dir.deleteRecursively()
            }
        }

        /**
         * Clears volatile session artifacts (tabs + cookie sync marker) when a profile's Gecko
         * storage dir is wiped, while preserving saved logins and history unless explicitly cleared.
         */
        fun clearSessionArtifactsForProfile(filesDir: File, profileId: String) {
            runCatching {
                val dir = profileDirFor(filesDir, profileId)
                File(dir, FILE_TABS).delete()
                File(dir, FILE_COOKIE_SYNC).delete()
            }
        }

        fun clearAllSessionArtifacts(filesDir: File) {
            runCatching {
                val root = File(filesDir, ROOT_DIR_NAME)
                root.listFiles()?.forEach { child ->
                    if (child.isDirectory) {
                        File(child, FILE_TABS).delete()
                        File(child, FILE_COOKIE_SYNC).delete()
                    }
                }
            }
        }

        fun isRecordableHistoryUrl(rawUrl: String): Boolean {
            val u = rawUrl.trim()
            if (u.isEmpty()) return false
            val lower = u.lowercase(Locale.ROOT)
            return lower.startsWith("http://") || lower.startsWith("https://")
        }

        /**
         * Returns true iff [rawUri] is a real `http://` or `https://` URL with a valid host
         * (rejecting blank strings, `about:blank`, `data:`, `javascript:`, `file:`, etc.).
         */
        fun isValidSessionStateUri(rawUri: String?): Boolean {
            return canonicalizeHttpUrlForMatch(rawUri) != null
        }

        /**
         * Verifies that a restored GeckoView `SessionState`'s current entry URI is a real `http(s)`
         * URL matching [expectedTabUrl], preventing blank or stale session states from clobbering
         * the tab's persisted URL on restore.
         */
        fun isSessionStateUriCompatibleWithTab(
            stateCurrentUri: String?,
            expectedTabUrl: String
        ): Boolean {
            val canonicalState = canonicalizeHttpUrlForMatch(stateCurrentUri) ?: return false
            val canonicalTab = canonicalizeHttpUrlForMatch(expectedTabUrl) ?: return false
            return canonicalState == canonicalTab
        }

        internal fun canonicalizeHttpUrlForMatch(rawUrl: String?): String? {
            val u = rawUrl?.trim().orEmpty()
            if (u.isEmpty()) return null
            val schemeSep = u.indexOf("://")
            if (schemeSep <= 0) return null
            val scheme = u.substring(0, schemeSep).lowercase(Locale.ROOT)
            if (scheme != "http" && scheme != "https") return null

            val rest = u.substring(schemeSep + 3)
            if (rest.isEmpty()) return null

            var authEnd = rest.length
            for (i in rest.indices) {
                val ch = rest[i]
                if (ch == '/' || ch == '?' || ch == '#') {
                    authEnd = i
                    break
                }
            }
            val rawAuthority = rest.substring(0, authEnd)
            if (rawAuthority.isEmpty() || rawAuthority.any { it.isWhitespace() }) return null
            val tail = rest.substring(authEnd)

            val atIdx = rawAuthority.lastIndexOf('@')
            val userInfo = if (atIdx >= 0) rawAuthority.substring(0, atIdx + 1) else ""
            val hostPort = if (atIdx >= 0) rawAuthority.substring(atIdx + 1) else rawAuthority
            if (hostPort.isEmpty()) return null

            val host: String
            val portStr: String?
            if (hostPort.startsWith("[")) {
                val closeBracket = hostPort.indexOf(']')
                if (closeBracket <= 1) return null
                host = hostPort.substring(0, closeBracket + 1).lowercase(Locale.ROOT)
                val afterBracket = hostPort.substring(closeBracket + 1)
                portStr = when {
                    afterBracket.isEmpty() -> null
                    afterBracket.startsWith(":") -> afterBracket.substring(1)
                    else -> return null
                }
            } else {
                val colonIdx = hostPort.lastIndexOf(':')
                if (colonIdx >= 0) {
                    host = hostPort.substring(0, colonIdx).lowercase(Locale.ROOT)
                    portStr = hostPort.substring(colonIdx + 1)
                } else {
                    host = hostPort.lowercase(Locale.ROOT)
                    portStr = null
                }
                if (host.contains(':')) return null
            }
            if (host.isEmpty()) return null

            val normalizedPort = if (portStr != null) {
                if (portStr.isEmpty()) null else {
                    val portNum = portStr.toIntOrNull() ?: return null
                    if (portNum !in 1..65535) return null
                    val isDefault = (scheme == "https" && portNum == 443) || (scheme == "http" && portNum == 80)
                    if (isDefault) null else ":$portNum"
                }
            } else {
                null
            }

            val hashIdx = tail.indexOf('#')
            val beforeHash = if (hashIdx >= 0) tail.substring(0, hashIdx) else tail
            val fragment = if (hashIdx >= 0) tail.substring(hashIdx + 1) else ""

            val queryIdx = beforeHash.indexOf('?')
            val rawPath = if (queryIdx >= 0) beforeHash.substring(0, queryIdx) else beforeHash
            val query = if (queryIdx >= 0) beforeHash.substring(queryIdx + 1) else null

            val normalizedPath = if (rawPath.isEmpty()) "/" else rawPath

            return buildString {
                append(scheme)
                append("://")
                append(userInfo)
                append(host)
                if (normalizedPort != null) append(normalizedPort)
                append(normalizedPath)
                if (query != null) {
                    append('?')
                    append(query)
                }
                if (fragment.isNotEmpty()) {
                    append('#')
                    append(fragment)
                }
            }
        }

        fun rankHistorySuggestions(
            entries: List<BrowserHistoryEntry>,
            rawQuery: String,
            limit: Int = 8
        ): List<BrowserHistoryEntry> {
            if (entries.isEmpty() || limit <= 0) return emptyList()
            val q = rawQuery.trim().lowercase(Locale.ROOT)
            if (q.isEmpty()) {
                return entries.sortedByDescending { it.visitedAt }.take(limit)
            }
            return entries
                .mapNotNull { entry ->
                    val titleLower = entry.title.lowercase(Locale.ROOT)
                    val urlLower = entry.url.lowercase(Locale.ROOT)
                    val hostLower = extractHost(entry.url).lowercase(Locale.ROOT)
                    val score = when {
                        hostLower.startsWith(q) -> 400
                        titleLower.startsWith(q) -> 350
                        urlLower.startsWith(q) -> 300
                        hostLower.contains(q) -> 220
                        titleLower.contains(q) -> 180
                        urlLower.contains(q) -> 120
                        else -> 0
                    }
                    if (score == 0) null else (entry to score)
                }
                .sortedWith(
                    compareByDescending<Pair<BrowserHistoryEntry, Int>> { it.second }
                        .thenByDescending { it.first.visitCount }
                        .thenByDescending { it.first.visitedAt }
                )
                .take(limit)
                .map { it.first }
        }

        fun extractHost(rawUrlOrOrigin: String): String {
            val s = rawUrlOrOrigin.trim()
            if (s.isEmpty()) return ""
            val withScheme = if (s.contains("://")) s else "https://$s"
            val parsedHost = runCatching { URI(withScheme).host }.getOrNull()
            if (!parsedHost.isNullOrBlank()) {
                return parsedHost.trim('[', ']').lowercase(Locale.ROOT)
            }
            return s.removePrefix("https://")
                .removePrefix("http://")
                .substringBefore('/')
                .substringBefore('?')
                .substringBefore('#')
                .substringBefore(':')
                .trim('[', ']')
                .lowercase(Locale.ROOT)
        }

        fun extractOrigin(rawUrlOrOrigin: String): String {
            val s = rawUrlOrOrigin.trim()
            if (s.isEmpty()) return ""
            val withScheme = if (s.contains("://")) s else "https://$s"
            val uri = runCatching { URI(withScheme) }.getOrNull() ?: return ""
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return ""
            if (scheme != "http" && scheme != "https") return ""
            val host = uri.host?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() } ?: return ""
            val port = uri.port
            val isDefaultPort = (scheme == "https" && port == 443) || (scheme == "http" && port == 80)
            return if (port > 0 && !isDefaultPort) "$scheme://$host:$port" else "$scheme://$host"
        }

        /**
         * Matches a saved login origin against GeckoView's `onLoginFetch(domain)` query.
         * GeckoView queries by eTLD+1 base domain (e.g. "tiktok.com") or IP/host; this ensures
         * `https://www.tiktok.com` and `https://accounts.tiktok.com` match `"tiktok.com"`,
         * while unrelated lookalikes like `evil-tiktok.com` NEVER match.
         */
        fun matchesDomain(entryOrigin: String, requestedDomain: String): Boolean {
            val entryHost = extractHost(entryOrigin).removePrefix(".")
            val reqHost = extractHost(requestedDomain).removePrefix(".")
            if (entryHost.isEmpty() || reqHost.isEmpty()) return false
            if (entryHost == reqHost) return true
            if (entryHost.endsWith(".$reqHost")) return true
            if (reqHost.endsWith(".$entryHost")) return true
            return false
        }

        fun normalizeBookmarkUrl(raw: String): String {
            val t = raw.trim()
            if (t.isEmpty()) return ""
            val lower = t.lowercase(Locale.ROOT)
            if (lower.startsWith("javascript:") || lower.startsWith("data:") || lower.startsWith("about:")) {
                return ""
            }
            if (lower.startsWith("http://") || lower.startsWith("https://")) {
                return t
            }
            if (t.contains(".") && !t.contains(" ")) {
                return "https://$t"
            }
            return ""
        }

        fun mergeBookmarks(
            profileBookmarks: List<BookmarkItem>,
            globalBookmarks: List<BookmarkItem>
        ): List<BookmarkItem> {
            val seen = HashSet<String>()
            val out = mutableListOf<BookmarkItem>()
            for (item in profileBookmarks + globalBookmarks) {
                val url = normalizeBookmarkUrl(item.url)
                if (url.isEmpty()) continue
                val key = url.trimEnd('/').lowercase(Locale.ROOT)
                if (seen.add(key)) {
                    val title = item.title.trim().ifBlank { extractHost(url).removePrefix("www.").ifBlank { url } }
                    out.add(item.copy(title = title, url = url))
                }
            }
            return out
        }

        /**
         * Parses bookmarks from:
         * 1. JSON array of BookmarkItem (`[{"title":"...","url":"..."}]`)
         * 2. Netscape / Chrome / Firefox exported HTML bookmarks (`<A HREF="...">Title</A>`)
         * 3. Line-based text: `Title | URL`, `Title, https://...`, or plain `https://...` per line
         */
        fun parseBookmarksImport(raw: String): List<BookmarkItem> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return emptyList()

            // 1. JSON array
            if (trimmed.startsWith("[")) {
                val parsed = runCatching { bookmarkJson.decodeFromString<List<BookmarkItem>>(trimmed) }.getOrNull()
                if (!parsed.isNullOrEmpty()) {
                    return mergeBookmarks(parsed, emptyList())
                }
            }

            // 2. HTML bookmarks (<A HREF="...">Title</A>)
            val anchorRegex = Regex(
                """<a\b[^>]*\bhref\s*=\s*["']([^"']+)["'][^>]*>(.*?)</a>""",
                setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
            )
            val htmlMatches = anchorRegex.findAll(trimmed).mapNotNull { m ->
                val url = normalizeBookmarkUrl(m.groupValues[1])
                if (url.isEmpty()) return@mapNotNull null
                val rawTitle = m.groupValues[2].replace(Regex("<[^>]+>"), "").trim()
                val title = rawTitle.ifBlank { extractHost(url).removePrefix("www.") }
                BookmarkItem(title = title, url = url)
            }.toList()
            if (htmlMatches.isNotEmpty()) {
                return mergeBookmarks(htmlMatches, emptyList())
            }

            // 3. Plain lines (`Title | URL`, `Title\tURL`, `Title, URL`, or raw URL)
            val items = trimmed.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .mapNotNull { line ->
                    val sepIdx = when {
                        line.contains("|") -> line.indexOf('|')
                        line.contains("\t") -> line.indexOf('\t')
                        line.contains(", http", ignoreCase = true) -> line.indexOf(',')
                        else -> -1
                    }
                    if (sepIdx > 0) {
                        val left = line.substring(0, sepIdx).trim()
                        val right = line.substring(sepIdx + 1).trim()
                        val url = normalizeBookmarkUrl(right)
                        if (url.isNotEmpty()) {
                            BookmarkItem(title = left.ifBlank { extractHost(url).removePrefix("www.") }, url = url)
                        } else {
                            val leftUrl = normalizeBookmarkUrl(left)
                            if (leftUrl.isNotEmpty()) {
                                BookmarkItem(title = right.ifBlank { extractHost(leftUrl).removePrefix("www.") }, url = leftUrl)
                            } else null
                        }
                    } else {
                        val url = normalizeBookmarkUrl(line)
                        if (url.isNotEmpty()) {
                            BookmarkItem(title = extractHost(url).removePrefix("www.").ifBlank { url }, url = url)
                        } else null
                    }
                }
                .toList()
            return mergeBookmarks(items, emptyList())
        }

        fun buildBookmarkMonogram(title: String, url: String): String {
            val clean = title.trim().ifBlank { extractHost(url).removePrefix("www.") }
            if (clean.isEmpty()) return "BM"
            val first = clean.first()
            if (first.code > 127) {
                return clean.take(1)
            }
            val words = clean.split(Regex("[\\s._-]+")).filter { it.isNotBlank() }
            return if (words.size >= 2) {
                "${words[0].first().uppercaseChar()}${words[1].first().uppercaseChar()}"
            } else {
                clean.take(2).uppercase(Locale.ROOT)
            }
        }

        fun sha256Hex(content: String): String {
            val md = MessageDigest.getInstance("SHA-256")
            val digest = md.digest(content.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
        }

        fun canonicalCookiesHash(rawCookiesJson: String): String {
            val trimmed = rawCookiesJson.trim()
            if (trimmed.isEmpty()) return ""
            val parsed = RoxyUtils.detectAndNormalizeCookies(trimmed)
            val canonical = if (parsed.count > 0) parsed.normalizedJson else trimmed
            return sha256Hex(canonical)
        }
    }
}
