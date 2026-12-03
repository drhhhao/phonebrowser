package com.phonebrowser.app.proxy

import com.phonebrowser.app.data.model.ExitIpInfo
import com.phonebrowser.app.data.model.IpCheckChannel
import com.phonebrowser.app.data.model.ResolvedProxyEndpoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLSocketFactory

/**
 * Verifies a proxy endpoint through the EXACT UpstreamDialer used by browser profiles,
 * returning real exit IP, Country, City, Timezone, Latitude/Longitude, ISP, and tunnel latency.
 *
 * Uses a parallel dual-HTTPS GeoIP race (`ipwho.is` + `ipinfo.io`) for the default channel and
 * fallback chains so a single slow provider never stalls container launch, cancelling and closing
 * the slower socket immediately once the fastest valid response arrives.
 */
object ProxyChecker {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkEndpoint(
        endpoint: ResolvedProxyEndpoint,
        channel: IpCheckChannel = IpCheckChannel.IPWHO_IS
    ): ExitIpInfo = checkEndpointWithExecutor(
        endpoint = endpoint,
        channel = channel,
        queryChannel = { ep, ch, startMs, onSocketCreated ->
            when (ch) {
                IpCheckChannel.IPWHO_IS -> queryIpWhoIs(ep, startMs, onSocketCreated)
                IpCheckChannel.IP_API -> queryIpApi(ep, startMs, onSocketCreated)
                IpCheckChannel.IPINFO -> queryIpInfo(ep, startMs, onSocketCreated)
            }
        }
    )

    internal suspend fun checkEndpointWithExecutor(
        endpoint: ResolvedProxyEndpoint,
        channel: IpCheckChannel = IpCheckChannel.IPWHO_IS,
        queryChannel: suspend (
            endpoint: ResolvedProxyEndpoint,
            channel: IpCheckChannel,
            startMs: Long,
            onSocketCreated: (Socket) -> Unit
        ) -> ExitIpInfo
    ): ExitIpInfo = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        // Default channel (IPWHO_IS): race the 2 HTTPS GeoIP providers in parallel, fall back to IP_API.
        // Explicit non-default channel: honor the user's single-channel choice first, then race remaining
        // providers in parallel only if the explicit choice fails.
        val stages: List<List<IpCheckChannel>> = when (channel) {
            IpCheckChannel.IPWHO_IS -> listOf(
                listOf(IpCheckChannel.IPWHO_IS, IpCheckChannel.IPINFO),
                listOf(IpCheckChannel.IP_API)
            )
            IpCheckChannel.IP_API -> listOf(
                listOf(IpCheckChannel.IP_API),
                listOf(IpCheckChannel.IPWHO_IS, IpCheckChannel.IPINFO)
            )
            IpCheckChannel.IPINFO -> listOf(
                listOf(IpCheckChannel.IPINFO),
                listOf(IpCheckChannel.IPWHO_IS, IpCheckChannel.IP_API)
            )
        }

        var lastErr: String? = null
        for (stage in stages) {
            val (winner, stageErr) = raceStage(stage) { ch, registerSocket ->
                queryChannel(endpoint, ch, start, registerSocket)
            }
            if (winner != null && winner.isSuccess) {
                return@withContext winner
            }
            if (!stageErr.isNullOrBlank()) {
                lastErr = stageErr
            }
        }

        ExitIpInfo(
            checkedAt = System.currentTimeMillis(),
            error = lastErr ?: "代理连接检测失败"
        )
    }

    private suspend fun raceStage(
        channels: List<IpCheckChannel>,
        execute: suspend (IpCheckChannel, (Socket) -> Unit) -> ExitIpInfo
    ): Pair<ExitIpInfo?, String?> {
        if (channels.isEmpty()) return null to null
        if (channels.size == 1) {
            val trackedSockets = CopyOnWriteArrayList<Socket>()
            val cancelled = AtomicBoolean(false)
            val registerSocket: (Socket) -> Unit = { sock ->
                trackedSockets.add(sock)
                if (cancelled.get()) {
                    runCatching { sock.close() }
                    throw CancellationException("Proxy check cancelled")
                }
            }
            return try {
                val res = runCatching { execute(channels.first(), registerSocket) }
                val err = res.exceptionOrNull()
                if (err is CancellationException) throw err
                val info = res.getOrNull()
                if (info != null && info.isSuccess) {
                    info to null
                } else {
                    null to (err?.message ?: info?.error)
                }
            } catch (e: CancellationException) {
                cancelled.set(true)
                trackedSockets.forEach { runCatching { it.close() } }
                throw e
            } finally {
                trackedSockets.clear()
            }
        }

        // Detached SupervisorJob scope ensures the fastest valid GeoIP result returns immediately
        // without blocking on a losing worker stuck in native DNS/TCP connect, while still cancelling
        // every losing job and closing all its tracked sockets on completion or caller cancellation.
        val raceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val winner = CompletableDeferred<ExitIpInfo?>()
        val remaining = AtomicInteger(channels.size)
        val firstError = AtomicReference<String?>(null)
        val workerSockets = channels.map { CopyOnWriteArrayList<Socket>() }
        val workerCancelled = channels.map { AtomicBoolean(false) }

        fun closeWorkerSockets(index: Int) {
            workerCancelled[index].set(true)
            val socks = workerSockets[index]
            socks.forEach { sock -> runCatching { sock.close() } }
            socks.clear()
        }

        channels.forEachIndexed { idx, ch ->
            raceScope.launch {
                val registerSocket: (Socket) -> Unit = { sock ->
                    workerSockets[idx].add(sock)
                    if (workerCancelled[idx].get()) {
                        runCatching { sock.close() }
                        throw CancellationException("Proxy race worker cancelled")
                    }
                }
                val res = runCatching { execute(ch, registerSocket) }
                val info = res.getOrNull()
                if (info != null && info.isSuccess) {
                    if (winner.complete(info)) {
                        // Immediately close every losing worker's sockets so zero connections leak
                        for (other in channels.indices) {
                            if (other != idx) closeWorkerSockets(other)
                        }
                    }
                } else {
                    val err = res.exceptionOrNull()
                    if (err !is CancellationException) {
                        val msg = err?.message ?: info?.error
                        if (!msg.isNullOrBlank()) {
                            firstError.compareAndSet(null, msg)
                        }
                    }
                    if (remaining.decrementAndGet() == 0) {
                        winner.complete(null)
                    }
                }
            }
        }

        return try {
            val result = winner.await()
            result to firstError.get()
        } finally {
            for (idx in channels.indices) {
                closeWorkerSockets(idx)
            }
            raceScope.cancel()
        }
    }

    internal fun queryIpApi(
        endpoint: ResolvedProxyEndpoint,
        startMs: Long,
        onSocketCreated: (Socket) -> Unit
    ): ExitIpInfo {
        val body = httpGetThroughTunnel(
            endpoint = endpoint,
            host = "ip-api.com",
            port = 80,
            path = "/json/?fields=status,message,country,countryCode,regionName,city,lat,lon,timezone,isp,query",
            useTls = false,
            onSocketCreated = onSocketCreated
        )
        val obj = json.parseToJsonElement(body).jsonObject
        val status = obj["status"]?.jsonPrimitive?.content.orEmpty()
        if (status != "success") {
            error(obj["message"]?.jsonPrimitive?.content ?: "ip-api 返回失败")
        }
        val ip = obj["query"]?.jsonPrimitive?.content.orEmpty()
        if (ip.isBlank()) {
            error("ip-api 未返回有效 IP")
        }
        return ExitIpInfo(
            ip = ip,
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

    private fun queryIpWhoIs(
        endpoint: ResolvedProxyEndpoint,
        startMs: Long,
        onSocketCreated: (Socket) -> Unit
    ): ExitIpInfo {
        val body = httpGetThroughTunnel(
            endpoint = endpoint,
            host = "ipwho.is",
            port = 443,
            path = "/",
            useTls = true,
            onSocketCreated = onSocketCreated
        )
        val obj = json.parseToJsonElement(body).jsonObject
        val success = obj["success"]?.jsonPrimitive?.content?.toBooleanStrictOrNull()
        if (success == false) {
            error(obj["message"]?.jsonPrimitive?.content ?: "ipwho.is 返回失败")
        }
        val ip = obj["ip"]?.jsonPrimitive?.content.orEmpty()
        if (ip.isBlank()) {
            error("ipwho.is 未返回有效 IP")
        }
        val tzObj = obj["timezone"]?.jsonObject
        val connObj = obj["connection"]?.jsonObject
        return ExitIpInfo(
            ip = ip,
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

    private fun queryIpInfo(
        endpoint: ResolvedProxyEndpoint,
        startMs: Long,
        onSocketCreated: (Socket) -> Unit
    ): ExitIpInfo {
        val body = httpGetThroughTunnel(
            endpoint = endpoint,
            host = "ipinfo.io",
            port = 443,
            path = "/json",
            useTls = true,
            onSocketCreated = onSocketCreated
        )
        val obj = json.parseToJsonElement(body).jsonObject
        val ip = obj["ip"]?.jsonPrimitive?.content.orEmpty()
        if (ip.isBlank()) {
            error("ipinfo.io 未返回有效 IP")
        }
        val locParts = obj["loc"]?.jsonPrimitive?.content.orEmpty().split(',')
        val lat = locParts.getOrNull(0)?.trim()?.toDoubleOrNull() ?: 0.0
        val lng = locParts.getOrNull(1)?.trim()?.toDoubleOrNull() ?: 0.0
        val cc = obj["country"]?.jsonPrimitive?.content.orEmpty()
        return ExitIpInfo(
            ip = ip,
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

    internal fun httpGetThroughTunnel(
        endpoint: ResolvedProxyEndpoint,
        host: String,
        port: Int,
        path: String,
        useTls: Boolean,
        onSocketCreated: (Socket) -> Unit
    ): String {
        val rawSocket = UpstreamDialer.dial(
            endpoint = endpoint,
            targetHost = host,
            targetPort = port,
            connectTimeoutMs = 6_000,
            soTimeoutMs = 6_000,
            onSocketCreated = onSocketCreated
        )
        val socket = if (useTls) {
            try {
                (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(rawSocket, host, port, true).also {
                    onSocketCreated(it)
                }
            } catch (e: Throwable) {
                runCatching { rawSocket.close() }
                throw e
            }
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
            val statusLine = headers.lineSequence().firstOrNull().orEmpty().trim()
            val statusCode = statusLine.split(" ").getOrNull(1)?.toIntOrNull() ?: 0
            if (statusCode !in 200..299) {
                error("$host 返回 HTTP ${if (statusCode > 0) statusCode else statusLine.ifBlank { "异常" }}")
            }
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
