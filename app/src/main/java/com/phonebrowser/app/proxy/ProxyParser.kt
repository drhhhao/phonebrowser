package com.phonebrowser.app.proxy

import com.phonebrowser.app.data.model.DynamicProxyTemplate
import com.phonebrowser.app.data.model.ProfileProxyBinding
import com.phonebrowser.app.data.model.ProxyNode
import com.phonebrowser.app.data.model.ProxyProtocol
import com.phonebrowser.app.data.model.ResolvedProxyEndpoint
import com.phonebrowser.app.data.model.SessionRotationMode
import com.phonebrowser.app.data.model.generateSessionToken
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import kotlin.random.Random

object ProxyParser {

    // Matches common dynamic residential sticky session tokens inside username or password:
    // e.g. -sid-1f5wc15D (ArxLabs), -session-abc12345 (BrightData/Decodo), -sessid-xyz (Oxylabs/Luna), _session-xyz (IPRoyal)
    private val embeddedSessionRegex = Regex(
        pattern = """([-_](?:sid|session|sessid|sess)[-_])([A-Za-z0-9]{4,32})""",
        option = RegexOption.IGNORE_CASE
    )

    fun hasEmbeddedSessionToken(username: String, password: String): Boolean {
        return embeddedSessionRegex.containsMatchIn(username) ||
            embeddedSessionRegex.containsMatchIn(password)
    }

    /**
     * Rotates any embedded sticky session token inside username or password while preserving
     * its exact length and alphanumeric casing pattern (e.g. -sid-1f5wc15D -> -sid-9kP2mX7q).
     * Returns Triple(newUsername, newPassword, rotated).
     */
    fun rotateEmbeddedSession(username: String, password: String): Triple<String, String, Boolean> {
        var rotated = false
        val newUser = embeddedSessionRegex.replace(username) { m ->
            rotated = true
            m.groupValues[1] + generateMixedAlnum(m.groupValues[2].length)
        }
        val newPass = embeddedSessionRegex.replace(password) { m ->
            rotated = true
            m.groupValues[1] + generateMixedAlnum(m.groupValues[2].length)
        }
        return Triple(newUser, newPass, rotated)
    }

    private fun generateMixedAlnum(length: Int): String {
        val chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        return (1..length.coerceIn(6, 24)).map { chars[Random.nextInt(chars.length)] }.joinToString("")
    }

    /**
     * Parses a single line in any popular proxy format:
     * 1. socks5://user:pass@host:port[|refreshUrl]
     * 2. http://user:pass@host:port
     * 3. host:port:user:pass  (e.g. us.arxlabs.io:3010:user-region-TR-sid-xxx-t-30:pass)
     * 4. user:pass@host:port
     * 5. host:port
     * 6. CSV: protocol,host,port,user,pass[,name[,refreshUrl]]
     */
    fun parseLine(
        rawLine: String,
        defaultProtocol: ProxyProtocol = ProxyProtocol.SOCKS5,
        groupName: String = "导入代理池"
    ): ProxyNode? {
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("//")) return null

        var mainPart = trimmed
        var refreshUrl = ""
        val pipeIdx = trimmed.indexOf('|')
        if (pipeIdx > 0) {
            mainPart = trimmed.substring(0, pipeIdx).trim()
            refreshUrl = trimmed.substring(pipeIdx + 1).trim()
        }

        var remark = ""
        val remarkIdx = mainPart.indexOf(" #")
        if (remarkIdx > 0) {
            remark = mainPart.substring(remarkIdx + 2).trim()
            mainPart = mainPart.substring(0, remarkIdx).trim()
        }

        // Format 6: CSV (only check first column has no scheme so refreshUrl column can contain https://)
        if (mainPart.contains(",") && !mainPart.substringBefore(",").contains("://")) {
            val cols = mainPart.split(",").map { it.trim() }
            if (cols.size >= 3) {
                val proto = parseProtocol(cols[0], defaultProtocol)
                val host = cols[1]
                val port = cols[2].toIntOrNull()
                if (host.isNotBlank() && port != null && port in 1..65535) {
                    val user = cols.getOrNull(3).orEmpty()
                    val pass = cols.getOrNull(4).orEmpty()
                    val name = cols.getOrNull(5)?.takeIf { it.isNotBlank() } ?: "$host:$port"
                    val csvRefresh = cols.getOrNull(6).orEmpty().ifBlank { refreshUrl }
                    return ProxyNode(
                        name = name,
                        groupName = groupName,
                        protocol = proto,
                        host = host,
                        port = port,
                        username = user,
                        password = pass,
                        refreshUrl = csvRefresh,
                        isDynamic = csvRefresh.isNotBlank() || hasEmbeddedSessionToken(user, pass),
                        notes = remark
                    )
                }
            }
        }

        // Format 1 & 2: URI with scheme
        if (mainPart.contains("://")) {
            return runCatching {
                val uri = URI(mainPart)
                val proto = parseProtocol(uri.scheme.orEmpty(), defaultProtocol)
                val host = uri.host ?: return null
                val port = uri.port
                if (port !in 1..65535) return null
                val userInfo = uri.rawUserInfo.orEmpty()
                val (user, pass) = if (userInfo.contains(":")) {
                    val idx = userInfo.indexOf(':')
                    urlDecode(userInfo.substring(0, idx)) to urlDecode(userInfo.substring(idx + 1))
                } else {
                    urlDecode(userInfo) to ""
                }
                ProxyNode(
                    name = remark.ifBlank { "${proto.label}-$host:$port" },
                    groupName = groupName,
                    protocol = proto,
                    host = host,
                    port = port,
                    username = user,
                    password = pass,
                    refreshUrl = refreshUrl,
                    isDynamic = refreshUrl.isNotBlank() || hasEmbeddedSessionToken(user, pass)
                )
            }.getOrNull()
        }

        // Format 4: user:pass@host:port
        if (mainPart.contains("@")) {
            val atIdx = mainPart.lastIndexOf('@')
            val authPart = mainPart.substring(0, atIdx)
            val hostPort = mainPart.substring(atIdx + 1)
            val hp = splitHostPort(hostPort) ?: return null
            val (user, pass) = if (authPart.contains(":")) {
                val colon = authPart.indexOf(':')
                authPart.substring(0, colon) to authPart.substring(colon + 1)
            } else {
                authPart to ""
            }
            return ProxyNode(
                name = remark.ifBlank { "${defaultProtocol.label}-${hp.first}:${hp.second}" },
                groupName = groupName,
                protocol = defaultProtocol,
                host = hp.first,
                port = hp.second,
                username = user,
                password = pass,
                refreshUrl = refreshUrl,
                isDynamic = refreshUrl.isNotBlank() || hasEmbeddedSessionToken(user, pass)
            )
        }

        // Format 3 & 5: host:port[:user:pass]
        val parts = mainPart.split(":")
        if (parts.size == 2) {
            val host = parts[0].trim()
            val port = parts[1].trim().toIntOrNull() ?: return null
            if (host.isBlank() || port !in 1..65535) return null
            return ProxyNode(
                name = remark.ifBlank { "${defaultProtocol.label}-$host:$port" },
                groupName = groupName,
                protocol = defaultProtocol,
                host = host,
                port = port,
                refreshUrl = refreshUrl,
                isDynamic = refreshUrl.isNotBlank()
            )
        }
        if (parts.size >= 4) {
            val host = parts[0].trim()
            val port = parts[1].trim().toIntOrNull() ?: return null
            if (host.isBlank() || port !in 1..65535) return null
            val user = parts[2].trim()
            val pass = parts.subList(3, parts.size).joinToString(":").trim()
            return ProxyNode(
                name = remark.ifBlank { "${defaultProtocol.label}-$host:$port" },
                groupName = groupName,
                protocol = defaultProtocol,
                host = host,
                port = port,
                username = user,
                password = pass,
                refreshUrl = refreshUrl,
                isDynamic = refreshUrl.isNotBlank() || hasEmbeddedSessionToken(user, pass)
            )
        }

        return null
    }

    fun parseBatch(
        text: String,
        defaultProtocol: ProxyProtocol = ProxyProtocol.SOCKS5,
        groupName: String = "导入代理池"
    ): List<ProxyNode> {
        return text.lineSequence()
            .mapNotNull { parseLine(it, defaultProtocol, groupName) }
            .toList()
    }

    /**
     * Expands a DynamicProxyTemplate with per-profile country/city/session/ttl parameters.
     *
     * When [lockSession] is true (and [forceNewSession] is false), the persisted
     * `binding.templateSessionId` is strictly honored even for `SessionRotationMode.ROTATING`
     * so closed-state rotated endpoints and suspended workspace sessions never jump IP on launch
     * or resume.
     */
    fun buildFromDynamicTemplate(
        template: DynamicProxyTemplate,
        binding: ProfileProxyBinding,
        forceNewSession: Boolean = false,
        lockSession: Boolean = false
    ): ResolvedProxyEndpoint {
        val country = binding.templateCountry.ifBlank { template.defaultCountry }.lowercase()
        val city = binding.templateCity.trim().lowercase().replace(" ", "_")
        val ttl = binding.templateTtlMinutes.coerceAtLeast(1).toString()
        val session = when {
            forceNewSession -> generateSessionToken(8)
            !lockSession && binding.templateSessionMode == SessionRotationMode.ROTATING ->
                generateSessionToken(8)
            binding.templateSessionId.isBlank() -> generateSessionToken(8)
            else -> binding.templateSessionId
        }
        val rand8 = generateSessionToken(8)

        fun expand(pattern: String): String {
            return pattern
                .replace("{user}", template.baseUsername)
                .replace("{country}", country)
                .replace("{COUNTRY}", country.uppercase())
                .replace("{city}", city)
                .replace("{session}", session)
                .replace("{ttl}", ttl)
                .replace("{rand8}", rand8)
        }

        val resolvedUser = expand(template.usernamePattern)
        val resolvedPass = expand(template.password)
        val expiresAt = if (binding.templateSessionMode == SessionRotationMode.STICKY) {
            System.currentTimeMillis() + binding.templateTtlMinutes.coerceAtLeast(1) * 60_000L
        } else 0L

        return ResolvedProxyEndpoint(
            protocol = template.protocol,
            host = template.host.trim(),
            port = template.port,
            username = resolvedUser,
            password = resolvedPass,
            isDirect = false,
            sourceLabel = "${template.name} (${country.uppercase()}/$session)",
            resolvedAt = System.currentTimeMillis(),
            expiresAt = expiresAt
        )
    }

    private fun parseProtocol(raw: String, fallback: ProxyProtocol): ProxyProtocol {
        return when (raw.trim().lowercase()) {
            "socks", "socks5", "socks5h" -> ProxyProtocol.SOCKS5
            "http" -> ProxyProtocol.HTTP
            "https" -> ProxyProtocol.HTTPS
            else -> fallback
        }
    }

    private fun splitHostPort(hostPort: String): Pair<String, Int>? {
        val idx = hostPort.lastIndexOf(':')
        if (idx <= 0) return null
        val host = hostPort.substring(0, idx).trim().removeSurrounding("[", "]")
        val port = hostPort.substring(idx + 1).trim().toIntOrNull() ?: return null
        if (host.isBlank() || port !in 1..65535) return null
        return host to port
    }

    private fun urlDecode(s: String): String =
        runCatching { URLDecoder.decode(s, StandardCharsets.UTF_8.name()) }.getOrDefault(s)
}
