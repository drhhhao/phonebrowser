package com.phonebrowser.app.proxy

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
    val updatedPayloadJson: String? = null
)

/**
 * Tiny authenticated loopback HTTP control plane (127.0.0.1:<ephemeralPort>)
 * allowing isolated :browser0/:browser1/:browser2 processes to:
 * - query live tunnel traffic & exit IP
 * - trigger instant dynamic IP hot-swap without restarting GeckoView
 * - persist exported cookies back into main SQLite DB
 * - notify slot release when a browser process closes
 */
class ProxyControlServer(
    val authToken: String,
    private val onStatus: (profileId: String) -> ControlStatusResponse,
    private val onRotate: (profileId: String) -> ControlStatusResponse,
    private val onSaveCookies: (profileId: String, cookiesJson: String) -> Boolean,
    private val onSlotClosed: (profileId: String, slotIndex: Int) -> Unit,
    private val onSaveBookmarks: (profileId: String, bookmarksJson: String) -> Boolean = { _, _ -> false }
) {
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private val executor: ExecutorService = Executors.newCachedThreadPool()

    var port: Int = -1
        private set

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
                executor.execute { handle(client) }
            }
        }
        return port
    }

    fun stop() {
        if (!running.getAndSet(false)) return
        runCatching { serverSocket?.close() }
        executor.shutdownNow()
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

            val responseBody = when {
                method == "GET" && path == "/status" ->
                    json.encodeToString(onStatus(profileId))
                method == "POST" && path == "/rotate" ->
                    json.encodeToString(onRotate(profileId))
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
                    onSlotClosed(profileId, slot)
                    """{"ok":true}"""
                }
                else -> """{"ok":false,"lastError":"Not found: $path"}"""
            }

            writeJson(s, 200, responseBody)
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
            else URLDecoder.decode(pair.substring(0, idx), "UTF-8") to
                URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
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
