package com.phonebrowser.app.proxy

import com.phonebrowser.app.data.model.ProxyProtocol
import com.phonebrowser.app.data.model.ResolvedProxyEndpoint
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.Base64
import javax.net.ssl.SSLSocketFactory

/**
 * Isolated per-connection upstream dialer supporting:
 * - Direct TCP (only when explicitly configured as DIRECT)
 * - Upstream SOCKS5 (RFC 1928 + RFC 1929 Username/Password auth, remote DNS ATYP=0x03)
 * - Upstream HTTP / HTTPS CONNECT proxy (Basic Proxy-Authorization, remote DNS)
 * - Optional Pre-Proxy / Chained Relay (for regions where residential gateways block direct client IPs)
 * - Clear HTTP error body surfacing (e.g. 403 forbidden client IP) & automatic SOCKS5->HTTP fallback on HTTP-only ports
 */
object UpstreamDialer {

    @Volatile
    var globalPreProxy: ResolvedProxyEndpoint? = null

    fun dial(
        endpoint: ResolvedProxyEndpoint,
        targetHost: String,
        targetPort: Int,
        connectTimeoutMs: Int = 12_000,
        soTimeoutMs: Int = 0,
        preProxyOverride: ResolvedProxyEndpoint? = globalPreProxy,
        onSocketCreated: ((Socket) -> Unit)? = null
    ): Socket {
        if (endpoint.isDirect) {
            val s = Socket()
            try {
                onSocketCreated?.invoke(s)
                s.connect(InetSocketAddress(targetHost, targetPort), connectTimeoutMs)
                s.tcpNoDelay = true
                if (soTimeoutMs > 0) s.soTimeout = soTimeoutMs
                return s
            } catch (e: Throwable) {
                runCatching { s.close() }
                throw e
            }
        }
        if (!endpoint.isValid) {
            throw IOException("Kill Switch 拦截：上游代理未配置或无效")
        }

        // Open TCP transport to proxy server either directly or chained through optional Pre-Proxy
        val activePreProxy = preProxyOverride?.takeIf {
            it.isValid && !it.isDirect && !(it.host == endpoint.host && it.port == endpoint.port)
        }

        fun openTransport(): Socket {
            return if (activePreProxy != null) {
                dial(
                    endpoint = activePreProxy,
                    targetHost = endpoint.host,
                    targetPort = endpoint.port,
                    connectTimeoutMs = connectTimeoutMs,
                    soTimeoutMs = connectTimeoutMs,
                    preProxyOverride = null,
                    onSocketCreated = onSocketCreated
                )
            } else {
                val s = Socket()
                try {
                    onSocketCreated?.invoke(s)
                    s.connect(InetSocketAddress(endpoint.host, endpoint.port), connectTimeoutMs)
                    s.tcpNoDelay = true
                    s.soTimeout = connectTimeoutMs
                    s
                } catch (e: Throwable) {
                    runCatching { s.close() }
                    throw e
                }
            }
        }

        return when (endpoint.protocol) {
            ProxyProtocol.SOCKS5 -> {
                try {
                    dialViaSocks5(openTransport(), endpoint, targetHost, targetPort, connectTimeoutMs, soTimeoutMs)
                } catch (e: HttpProxyDetectedException) {
                    // Port only speaks HTTP CONNECT (returned 400/405/407 to SOCKS5 greeting) -> auto-fallback!
                    dialViaHttpConnect(
                        rawSocket = openTransport(),
                        endpoint = endpoint,
                        targetHost = targetHost,
                        targetPort = targetPort,
                        useTlsToProxy = false,
                        connectTimeoutMs = connectTimeoutMs,
                        soTimeoutMs = soTimeoutMs,
                        onSocketCreated = onSocketCreated
                    )
                }
            }
            ProxyProtocol.HTTP -> dialViaHttpConnect(
                rawSocket = openTransport(),
                endpoint = endpoint,
                targetHost = targetHost,
                targetPort = targetPort,
                useTlsToProxy = false,
                connectTimeoutMs = connectTimeoutMs,
                soTimeoutMs = soTimeoutMs,
                onSocketCreated = onSocketCreated
            )
            ProxyProtocol.HTTPS -> dialViaHttpConnect(
                rawSocket = openTransport(),
                endpoint = endpoint,
                targetHost = targetHost,
                targetPort = targetPort,
                useTlsToProxy = true,
                connectTimeoutMs = connectTimeoutMs,
                soTimeoutMs = soTimeoutMs,
                onSocketCreated = onSocketCreated
            )
        }
    }

    private class HttpProxyDetectedException(message: String) : IOException(message)

    private fun dialViaSocks5(
        socket: Socket,
        endpoint: ResolvedProxyEndpoint,
        targetHost: String,
        targetPort: Int,
        connectTimeoutMs: Int,
        soTimeoutMs: Int
    ): Socket {
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = connectTimeoutMs

            val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
            val output = socket.getOutputStream()

            val hasAuth = endpoint.username.isNotEmpty() || endpoint.password.isNotEmpty()
            if (hasAuth) {
                output.write(byteArrayOf(0x05, 0x02, 0x00, 0x02))
            } else {
                output.write(byteArrayOf(0x05, 0x01, 0x00))
            }
            output.flush()

            val ver = try {
                input.readUnsignedByte()
            } catch (e: java.io.EOFException) {
                // Some HTTP-only proxies close immediately upon receiving binary SOCKS5 bytes
                throw HttpProxyDetectedException("EOF on SOCKS5 greeting")
            }
            if (ver != 0x05) {
                if (ver == 'H'.code) {
                    // Read remaining HTTP response so we either auto-fallback or show exact 403 reason
                    val rest = ByteArray(512)
                    val n = runCatching { input.read(rest) }.getOrDefault(0).coerceAtLeast(0)
                    val full = "H" + String(rest, 0, n, StandardCharsets.UTF_8)
                    val firstLine = full.lineSequence().firstOrNull().orEmpty().trim()
                    val body = full.substringAfter("\r\n\r\n", "").trim().take(180)
                    if (firstLine.contains(" 403 ") || body.contains("forbidden", true)) {
                        throw IOException("代理服务器拒绝当前来源IP ($firstLine): ${body.ifBlank { "请开启前置中转或切换海外网络" }}")
                    }
                    if (firstLine.contains(" 400 ") || firstLine.contains(" 405 ") || firstLine.contains(" 407 ")) {
                        throw HttpProxyDetectedException(firstLine)
                    }
                    throw IOException("上游返回 HTTP 响应 ($firstLine): $body")
                }
                throw IOException("上游非 SOCKS5 协议 (ver=$ver)")
            }

            val method = input.readUnsignedByte()
            if (method == 0xFF) throw IOException("上游 SOCKS5 拒绝认证方式")

            if (method == 0x02) {
                val uBytes = endpoint.username.toByteArray(StandardCharsets.UTF_8)
                val pBytes = endpoint.password.toByteArray(StandardCharsets.UTF_8)
                if (uBytes.size > 255 || pBytes.size > 255) {
                    throw IOException("SOCKS5 账号或密码长度超过 255 字节")
                }
                val authBuf = ByteArrayOutputStream()
                authBuf.write(0x01)
                authBuf.write(uBytes.size)
                authBuf.write(uBytes)
                authBuf.write(pBytes.size)
                authBuf.write(pBytes)
                output.write(authBuf.toByteArray())
                output.flush()

                val authVer = input.readUnsignedByte()
                val authStatus = input.readUnsignedByte()
                if (authVer != 0x01 || authStatus != 0x00) {
                    throw IOException("上游 SOCKS5 账号密码认证失败 (status=$authStatus)")
                }
            } else if (method != 0x00) {
                throw IOException("不支持的上游 SOCKS5 认证方式: $method")
            }

            // Always prefer ATYP=0x03 (domain name) unless targetHost is literal IPv4 -> remote DNS!
            val req = ByteArrayOutputStream()
            req.write(0x05) // VER
            req.write(0x01) // CMD = CONNECT
            req.write(0x00) // RSV

            val literalIpv4 = parseLiteralIpv4(targetHost)
            if (literalIpv4 != null) {
                req.write(0x01)
                req.write(literalIpv4)
            } else {
                val hostBytes = targetHost.toByteArray(StandardCharsets.UTF_8)
                if (hostBytes.size > 255) throw IOException("目标域名过长: $targetHost")
                req.write(0x03)
                req.write(hostBytes.size)
                req.write(hostBytes)
            }
            req.write((targetPort shr 8) and 0xFF)
            req.write(targetPort and 0xFF)
            output.write(req.toByteArray())
            output.flush()

            val repVer = input.readUnsignedByte()
            val repCode = input.readUnsignedByte()
            input.readUnsignedByte() // RSV
            val repAtyp = input.readUnsignedByte()
            if (repVer != 0x05 || repCode != 0x00) {
                throw IOException("上游 SOCKS5 连接目标失败 (code=0x${repCode.toString(16)})")
            }

            when (repAtyp) {
                0x01 -> input.readFully(ByteArray(4))
                0x03 -> {
                    val len = input.readUnsignedByte()
                    input.readFully(ByteArray(len))
                }
                0x04 -> input.readFully(ByteArray(16))
                else -> throw IOException("上游 SOCKS5 返回未知地址类型: $repAtyp")
            }
            input.readFully(ByteArray(2)) // BND.PORT

            socket.soTimeout = soTimeoutMs
            return socket
        } catch (e: Exception) {
            runCatching { socket.close() }
            throw e
        }
    }

    private fun dialViaHttpConnect(
        rawSocket: Socket,
        endpoint: ResolvedProxyEndpoint,
        targetHost: String,
        targetPort: Int,
        useTlsToProxy: Boolean,
        connectTimeoutMs: Int,
        soTimeoutMs: Int,
        onSocketCreated: ((Socket) -> Unit)? = null
    ): Socket {
        var socket: Socket = rawSocket
        try {
            rawSocket.tcpNoDelay = true
            rawSocket.soTimeout = connectTimeoutMs

            if (useTlsToProxy) {
                socket = (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(
                    rawSocket,
                    endpoint.host,
                    endpoint.port,
                    true
                )
                onSocketCreated?.invoke(socket)
            }

            val hostHeader = if (targetHost.contains(":")) "[$targetHost]:$targetPort" else "$targetHost:$targetPort"
            val sb = StringBuilder()
            sb.append("CONNECT ").append(hostHeader).append(" HTTP/1.1\r\n")
            sb.append("Host: ").append(hostHeader).append("\r\n")
            sb.append("Proxy-Connection: keep-alive\r\n")
            if (endpoint.username.isNotEmpty() || endpoint.password.isNotEmpty()) {
                val creds = "${endpoint.username}:${endpoint.password}"
                val encoded = Base64.getEncoder().encodeToString(creds.toByteArray(StandardCharsets.UTF_8))
                sb.append("Proxy-Authorization: Basic ").append(encoded).append("\r\n")
            }
            sb.append("\r\n")

            val output = socket.getOutputStream()
            output.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
            output.flush()

            val input = socket.getInputStream()
            val headerBytes = ByteArrayOutputStream()
            var state = 0
            while (headerBytes.size() < 16_384) {
                val b = input.read()
                if (b == -1) throw IOException("上游 HTTP 代理在 CONNECT 握手期间断开")
                headerBytes.write(b)
                state = when (state) {
                    0 -> if (b == '\r'.code) 1 else 0
                    1 -> if (b == '\n'.code) 2 else if (b == '\r'.code) 1 else 0
                    2 -> if (b == '\r'.code) 3 else 0
                    3 -> if (b == '\n'.code) 4 else if (b == '\r'.code) 1 else 0
                    else -> 4
                }
                if (state == 4) break
            }

            val statusLine = headerBytes.toString(StandardCharsets.US_ASCII.name())
                .lineSequence()
                .firstOrNull()
                .orEmpty()
            val parts = statusLine.split(" ")
            val statusCode = parts.getOrNull(1)?.toIntOrNull() ?: 0
            if (statusCode != 200) {
                val errBody = ByteArray(256)
                val n = runCatching {
                    socket.soTimeout = 1000
                    input.read(errBody)
                }.getOrDefault(0).coerceAtLeast(0)
                val detail = if (n > 0) " · " + String(errBody, 0, n, StandardCharsets.UTF_8).trim() else ""
                throw IOException("上游 HTTP 代理 CONNECT 失败: $statusLine$detail")
            }

            socket.soTimeout = soTimeoutMs
            return socket
        } catch (e: Exception) {
            runCatching { socket.close() }
            throw e
        }
    }

    private fun parseLiteralIpv4(host: String): ByteArray? {
        val parts = host.split(".")
        if (parts.size != 4) return null
        val bytes = ByteArray(4)
        for (i in 0 until 4) {
            val v = parts[i].toIntOrNull() ?: return null
            if (v !in 0..255) return null
            bytes[i] = v.toByte()
        }
        return bytes
    }

    fun isLocalOrPrivateTarget(host: String): Boolean {
        val lower = host.trim().lowercase().removeSurrounding("[", "]")
        if (lower == "localhost" || lower.endsWith(".localhost") || lower == "::1" || lower == "0.0.0.0" || lower == "::") {
            return true
        }
        if (lower.startsWith("fe80:") || lower.startsWith("fc") || lower.startsWith("fd")) {
            return true
        }
        val unwrapped = if (lower.startsWith("::ffff:")) lower.removePrefix("::ffff:") else lower
        val ipv4 = parseLiteralIpv4(unwrapped) ?: return false
        val a = ipv4[0].toInt() and 0xFF
        val b = ipv4[1].toInt() and 0xFF
        return a == 127 ||
            a == 10 ||
            a == 0 ||
            (a == 169 && b == 254) ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168)
    }
}
