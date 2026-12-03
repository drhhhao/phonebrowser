package com.phonebrowser.app.proxy

import com.phonebrowser.app.data.model.ContainerListResponse
import com.phonebrowser.app.data.model.ControlActionResponse
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Serializable
data class ControlStatusResponse(
    val ok: Boolean,
    val profileId: String = "",
    val localPort: Int = -1,
    val upstreamDisplay: String = "",
    val exitIp: String = "",
    val countryCode: String = "",
    val city: String = "",
    val timezone: String = "",
    val isp: String = "",
    val latencyMs: Long = -1,
    val txBytes: Long = 0,
    val rxBytes: Long = 0,
    val activeConnections: Int = 0,
    val killSwitch: Boolean = true,
    val lastError: String? = null,
    val updatedPayloadJson: String? = null,
    val workspaceCount: Int = 1
)

/**
 * Tiny authenticated loopback HTTP control plane (127.0.0.1:<ephemeralPort>)
 * allowing isolated :browser0 processes to:
 * - query live tunnel traffic & exit IP
 * - query multi-container workspace & quick-open list with anti-association collision hints
 * - close suspended containers out of the workspace or request hot-relay container switching
 * - persist exported cookies & bookmarks back into main SQLite DB
 * - notify slot release when a browser process closes
 */
class ProxyControlServer(
    val authToken: String,
    private val onStatus: (profileId: String) -> ControlStatusResponse,
    private val onRotate: (profileId: String) -> ControlStatusResponse,
    private val onSaveCookies: (profileId: String, cookiesJson: String) -> Boolean,
    private val onSlotClosed: (profileId: String, slotIndex: Int) -> Unit,
    private val onSaveBookmarks: (profileId: String, bookmarksJson: String) -> Boolean = { _, _ -> false },
    private val onListContainers: (currentProfileId: String) -> ContainerListResponse = { currentId ->
        ContainerListResponse(ok = false, currentProfileId = currentId, lastError = "Not configured")
    },
    private val onWorkspaceClose: (profileId: String) -> ControlActionResponse = { pid ->
        ControlActionResponse(ok = false, profileId = pid, lastError = "Not configured")
    },
    private val onSwitchContainer: (targetProfileId: String, forceCloseConflictId: String?) -> ControlActionResponse = { tid, _ ->
        ControlActionResponse(ok = false, profileId = tid, lastError = "Not configured")
    },
    private val onSlotClosedWithSeq: ((profileId: String, slotIndex: Int, launchSeq: Long) -> Unit)? = null
) {
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private val executor: ExecutorService = Executors.newCachedThreadPool()

    var port: Int = -1
        private set

    val isRunning: Boolean
        get() = running.get()

    fun start(): Int {
        if (running.getAndSet(true)) return port
        val ss = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
        serverSocket = ss
        port = ss.localPort
        executor.execute {
            while (running.get()) {
                val client = try {
                    ss.accept()
                } catch (_: Exception) {
                    break
                }
                if (!running.get()) {
                    runCatching { client.close() }
                    break
                }
                runCatching { executor.execute { handle(client) } }.onFailure {
                    runCatching { client.close() }
                }
            }
        }
        return port
    }

    fun stop() {
        if (!running.getAndSet(false)) return
        runCatching { serverSocket?.close() }
        // Graceful shutdown (instead of shutdownNow) lets any in-flight 200 OK loopback response
        // such as POST /slot_closed finish writing before the worker thread exits cleanly.
        executor.shutdown()
    }

    private fun handle(socket: Socket) {
        socket.use { s ->
            s.soTimeout = 25_000
            val input = BufferedInputStream(s.getInputStream())
            val requestLine = readAsciiLine(input) ?: return
            val parts = requestLine.split(" ")
            val method = parts.getOrNull(0).orEmpty()
            val fullPath = parts.getOrNull(1).orEmpty()

            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = readAsciiLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase()] =
                        line.substring(colon + 1).trim()
                }
            }

            if (headers["x-pb-token"] != authToken) {
                writeJson(s, 403, """{"ok":false,"lastError":"Forbidden"}""")
                return
            }

            // Read exact UTF-8 byte length (prevents 25s timeout hang on multibyte Unicode/CJK cookies!)
            val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
            val body = if (contentLength > 0 && contentLength <= 4_000_000) {
                val raw = ByteArray(contentLength)
                var read = 0
                while (read < contentLength) {
                    val n = input.read(raw, read, contentLength - read)
                    if (n <= 0) break
                    read += n
                }
                String(raw, 0, read, StandardCharsets.UTF_8)
            } else ""

            val path = fullPath.substringBefore('?')
            val query = parseQuery(fullPath.substringAfter('?', ""))
            val profileId = query["profileId"].orEmpty()

            val responseBody = runCatching {
                when {
                    method == "GET" && path == "/status" ->
                        json.encodeToString(onStatus(profileId))
                    method == "GET" && path == "/containers" -> {
                        val currentId = query["currentProfileId"].orEmpty().ifBlank { profileId }
                        json.encodeToString(onListContainers(currentId))
                    }
                    method == "POST" && path == "/rotate" ->
                        json.encodeToString(onRotate(profileId))
                    method == "POST" && path == "/workspace_close" ->
                        json.encodeToString(onWorkspaceClose(profileId))
                    method == "POST" && path == "/switch_container" -> {
                        val targetId = query["targetProfileId"].orEmpty().ifBlank { profileId }
                        val forceCloseConflictId = query["forceCloseConflictId"]?.takeIf { it.isNotBlank() }
                        json.encodeToString(onSwitchContainer(targetId, forceCloseConflictId))
                    }
                    method == "POST" && path == "/save_cookies" -> {
                        val ok = onSaveCookies(profileId, body)
                        """{"ok":$ok}"""
                    }
                    method == "POST" && path == "/save_bookmarks" -> {
                        val ok = onSaveBookmarks(profileId, body)
                        """{"ok":$ok}"""
                    }
                    method == "POST" && path == "/slot_closed" -> {
                        val slot = query["slot"]?.toIntOrNull() ?: -1
                        val launchSeq = query["launchSeq"]?.toLongOrNull() ?: -1L
                        val withSeq = onSlotClosedWithSeq
                        if (withSeq != null) {
                            withSeq(profileId, slot, launchSeq)
                        } else {
                            onSlotClosed(profileId, slot)
                        }
                        """{"ok":true}"""
                    }
                    else -> json.encodeToString(
                        ControlActionResponse(ok = false, profileId = profileId, lastError = "Not found: $path")
                    )
                }
            }.getOrElse { err ->
                json.encodeToString(
                    ControlActionResponse(
                        ok = false,
                        profileId = profileId,
                        lastError = err.message ?: "Internal control server error"
                    )
                )
            }

            runCatching { writeJson(s, 200, responseBody) }
        }
    }

    private fun readAsciiLine(input: BufferedInputStream): String? {
        val out = ByteArrayOutputStream(128)
        var gotAny = false
        while (out.size() < 16_384) {
            val b = input.read()
            if (b == -1) return if (gotAny) out.toString(StandardCharsets.US_ASCII.name()) else null
            gotAny = true
            if (b == '\n'.code) break
            if (b != '\r'.code) out.write(b)
        }
        return out.toString(StandardCharsets.US_ASCII.name())
    }

    private fun parseQuery(qs: String): Map<String, String> {
        if (qs.isBlank()) return emptyMap()
        return qs.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null
            else {
                val rawKey = pair.substring(0, idx)
                val rawVal = pair.substring(idx + 1)
                val key = runCatching { URLDecoder.decode(rawKey, "UTF-8") }.getOrDefault(rawKey)
                val value = runCatching { URLDecoder.decode(rawVal, "UTF-8") }.getOrDefault(rawVal)
                key to value
            }
        }.toMap()
    }

    private fun writeJson(socket: Socket, code: Int, body: String) {
        val bodyBytes = body.toByteArray(StandardCharsets.UTF_8)
        val statusText = if (code == 200) "OK" else "Forbidden"
        val header = buildString {
            append("HTTP/1.1 ").append(code).append(" ").append(statusText).append("\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ").append(bodyBytes.size).append("\r\n")
            append("Connection: close\r\n\r\n")
        }
        val out = socket.getOutputStream()
        out.write(header.toByteArray(StandardCharsets.US_ASCII))
        out.write(bodyBytes)
        out.flush()
    }
}
