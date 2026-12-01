package com.phonebrowser.app.proxy

import com.phonebrowser.app.data.model.ExitIpInfo
import com.phonebrowser.app.data.model.IpCheckChannel
import com.phonebrowser.app.data.model.ResolvedProxyEndpoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import javax.net.ssl.SSLSocketFactory

/**
 * Verifies a proxy endpoint through the EXACT UpstreamDialer used by browser profiles,
 * returning real exit IP, Country, City, Timezone, Latitude/Longitude, ISP, and tunnel latency.
 */
object ProxyChecker {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkEndpoint(
        endpoint: ResolvedProxyEndpoint,
        channel: IpCheckChannel = IpCheckChannel.IPWHO_IS
    ): ExitIpInfo =
        withContext(Dispatchers.IO) {
            val start = System.currentTimeMillis()
            val orderedChannels = listOf(channel) + IpCheckChannel.entries.filter { it != channel }
            var lastErr: String? = null

            for (ch in orderedChannels) {
                val res = runCatching {
                    when (ch) {
                        IpCheckChannel.IPWHO_IS -> queryIpWhoIs(endpoint, start)
                        IpCheckChannel.IP_API -> queryIpApi(endpoint, start)
                        IpCheckChannel.IPINFO -> queryIpInfo(endpoint, start)
                    }
                }
                if (res.isSuccess && res.getOrThrow().isSuccess) {
                    return@withContext res.getOrThrow()
                }
                lastErr = res.exceptionOrNull()?.message ?: lastErr
            }

            ExitIpInfo(
                checkedAt = System.currentTimeMillis(),
                error = lastErr ?: "代理连接检测失败"
            )
        }

    private fun queryIpApi(endpoint: ResolvedProxyEndpoint, startMs: Long): ExitIpInfo {
        val body = httpGetThroughTunnel(
            endpoint = endpoint,
            host = "ip-api.com",
            port = 80,
            path = "/json/?fields=status,message,country,countryCode,regionName,city,lat,lon,timezone,isp,query",
            useTls = false
        )
        val obj = json.parseToJsonElement(body).jsonObject
        val status = obj["status"]?.jsonPrimitive?.content.orEmpty()
        if (status != "success") {
            error(obj["message"]?.jsonPrimitive?.content ?: "ip-api 返回失败")
        }
        return ExitIpInfo(
            ip = obj["query"]?.jsonPrimitive?.content.orEmpty(),
            countryCode = obj["countryCode"]?.jsonPrimitive?.content.orEmpty(),
            countryName = obj["country"]?.jsonPrimitive?.content.orEmpty(),
            region = obj["regionName"]?.jsonPrimitive?.content.orEmpty(),
            city = obj["city"]?.jsonPrimitive?.content.orEmpty(),
            timezone = obj["timezone"]?.jsonPrimitive?.content.orEmpty(),
            latitude = obj["lat"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
            longitude = obj["lon"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
            isp = obj["isp"]?.jsonPrimitive?.content.orEmpty(),
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1),
            checkedAt = System.currentTimeMillis()
        )
    }

    private fun queryIpWhoIs(endpoint: ResolvedProxyEndpoint, startMs: Long): ExitIpInfo {
        val body = httpGetThroughTunnel(
            endpoint = endpoint,
            host = "ipwho.is",
            port = 443,
            path = "/",
            useTls = true
        )
        val obj = json.parseToJsonElement(body).jsonObject
        val tzObj = obj["timezone"]?.jsonObject
        val connObj = obj["connection"]?.jsonObject
        return ExitIpInfo(
            ip = obj["ip"]?.jsonPrimitive?.content.orEmpty(),
            countryCode = obj["country_code"]?.jsonPrimitive?.content.orEmpty(),
            countryName = obj["country"]?.jsonPrimitive?.content.orEmpty(),
            region = obj["region"]?.jsonPrimitive?.content.orEmpty(),
            city = obj["city"]?.jsonPrimitive?.content.orEmpty(),
            timezone = tzObj?.get("id")?.jsonPrimitive?.content.orEmpty(),
            latitude = obj["latitude"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
            longitude = obj["longitude"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
            isp = connObj?.get("isp")?.jsonPrimitive?.content.orEmpty(),
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1),
            checkedAt = System.currentTimeMillis()
        )
    }

    private fun queryIpInfo(endpoint: ResolvedProxyEndpoint, startMs: Long): ExitIpInfo {
        val body = httpGetThroughTunnel(
            endpoint = endpoint,
            host = "ipinfo.io",
            port = 443,
            path = "/json",
            useTls = true
        )
        val obj = json.parseToJsonElement(body).jsonObject
        val locParts = obj["loc"]?.jsonPrimitive?.content.orEmpty().split(',')
        val lat = locParts.getOrNull(0)?.trim()?.toDoubleOrNull() ?: 0.0
        val lng = locParts.getOrNull(1)?.trim()?.toDoubleOrNull() ?: 0.0
        val cc = obj["country"]?.jsonPrimitive?.content.orEmpty()
        return ExitIpInfo(
            ip = obj["ip"]?.jsonPrimitive?.content.orEmpty(),
            countryCode = cc,
            countryName = cc,
            region = obj["region"]?.jsonPrimitive?.content.orEmpty(),
            city = obj["city"]?.jsonPrimitive?.content.orEmpty(),
            timezone = obj["timezone"]?.jsonPrimitive?.content.orEmpty(),
            latitude = lat,
            longitude = lng,
            isp = obj["org"]?.jsonPrimitive?.content.orEmpty(),
            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1),
            checkedAt = System.currentTimeMillis()
        )
    }

    private fun httpGetThroughTunnel(
        endpoint: ResolvedProxyEndpoint,
        host: String,
        port: Int,
        path: String,
        useTls: Boolean
    ): String {
        val rawSocket = UpstreamDialer.dial(
            endpoint = endpoint,
            targetHost = host,
            targetPort = port,
            connectTimeoutMs = 6_000,
            soTimeoutMs = 6_000
        )
        val socket = if (useTls) {
            (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(rawSocket, host, port, true)
        } else {
            rawSocket
        }

        socket.use { s ->
            val req = buildString {
                append("GET ").append(path).append(" HTTP/1.1\r\n")
                append("Host: ").append(host).append("\r\n")
                append("User-Agent: Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 Chrome/130.0.0.0 Mobile Safari/537.36\r\n")
                append("Accept: application/json\r\n")
                append("Connection: close\r\n\r\n")
            }
            s.getOutputStream().write(req.toByteArray(StandardCharsets.US_ASCII))
            s.getOutputStream().flush()

            val input = BufferedInputStream(s.getInputStream())
            val rawResp = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                rawResp.write(buf, 0, n)
                if (rawResp.size() > 256_000) break
            }
            val fullText = rawResp.toString(StandardCharsets.UTF_8.name())
            val sep = fullText.indexOf("\r\n\r\n")
            if (sep < 0) error("无效 HTTP 响应")
            val headers = fullText.substring(0, sep)
            val bodyPart = fullText.substring(sep + 4)
            return if (headers.contains("transfer-encoding: chunked", ignoreCase = true)) {
                decodeChunked(bodyPart)
            } else {
                bodyPart.trim()
            }
        }
    }

    private fun decodeChunked(input: String): String {
        val sb = StringBuilder()
        var idx = 0
        while (idx < input.length) {
            val crlf = input.indexOf("\r\n", idx)
            if (crlf < 0) break
            val sizeHex = input.substring(idx, crlf).trim().substringBefore(";")
            val size = sizeHex.toIntOrNull(16) ?: break
            if (size == 0) break
            val dataStart = crlf + 2
            val dataEnd = (dataStart + size).coerceAtMost(input.length)
            sb.append(input.substring(dataStart, dataEnd))
            idx = dataEnd + 2
        }
        return sb.toString().trim()
    }
}
