package com.phonebrowser.app.proxy

import com.phonebrowser.app.data.model.ApiResponseFormat
import com.phonebrowser.app.data.model.DynamicApiPool
import com.phonebrowser.app.data.model.ResolvedProxyEndpoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object DynamicIpFetcher {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Fetches a fresh dynamic proxy endpoint from the configured API URL.
     */
    suspend fun fetchFromApiPool(pool: DynamicApiPool): Result<ResolvedProxyEndpoint> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(pool.apiUrl.isNotBlank()) { "API 提取链接不能为空" }
                val request = Request.Builder()
                    .url(pool.apiUrl.trim())
                    .header("User-Agent", "PhoneBrowser-DynamicProxy/1.0")
                    .get()
                    .build()
                val bodyText = client.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        error("API 返回 HTTP ${resp.code}")
                    }
                    resp.body?.string()?.trim().orEmpty()
                }
                require(bodyText.isNotBlank()) { "API 返回内容为空" }

                val endpoint = when (pool.responseFormat) {
                    ApiResponseFormat.TEXT_LINES -> parseTextEndpoint(bodyText, pool)
                    ApiResponseFormat.JSON_PATH -> parseJsonEndpoint(bodyText, pool)
                }

                val expiresAt = if (pool.ttlSeconds > 0) {
                    System.currentTimeMillis() + pool.ttlSeconds * 1000L
                } else 0L

                endpoint.copy(
                    sourceLabel = "动态API:${pool.name}",
                    resolvedAt = System.currentTimeMillis(),
                    expiresAt = expiresAt
                )
            }
        }

    /**
     * Calls a 4G/5G/rotating proxy vendor's webhook URL to rotate the upstream IP.
     */
    suspend fun triggerRefreshWebhook(refreshUrl: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(refreshUrl.isNotBlank()) { "未配置换IP链接" }
                val req = Request.Builder().url(refreshUrl.trim()).get().build()
                client.newCall(req).execute().use { resp ->
                    val text = resp.body?.string()?.take(200).orEmpty()
                    if (!resp.isSuccessful) error("换IP接口返回 HTTP ${resp.code}: $text")
                    text.ifBlank { "HTTP ${resp.code} OK" }
                }
            }
        }

    internal fun parseTextEndpoint(bodyText: String, pool: DynamicApiPool): ResolvedProxyEndpoint {
        val parsed = ProxyParser.parseBatch(bodyText, defaultProtocol = pool.protocol).firstOrNull()
            ?: error("无法从 API 响应解析代理节点，返回示例: ${bodyText.take(120)}")
        return ResolvedProxyEndpoint(
            protocol = parsed.protocol,
            host = parsed.host,
            port = parsed.port,
            username = parsed.username.ifBlank { pool.defaultUsername },
            password = parsed.password.ifBlank { pool.defaultPassword },
            refreshUrl = parsed.refreshUrl,
            isDirect = false
        )
    }

    internal fun parseJsonEndpoint(bodyText: String, pool: DynamicApiPool): ResolvedProxyEndpoint {
        val root = json.parseToJsonElement(bodyText)
        val hostRaw = extractJsonPath(root, pool.jsonHostPath)
            ?: error("JSON 路径 '${pool.jsonHostPath}' 未匹配到 Host")
        // Support combined "host:port" in jsonHostPath when jsonPortPath is blank
        val (host, port) = if (pool.jsonPortPath.isBlank() && hostRaw.contains(":")) {
            val idx = hostRaw.lastIndexOf(':')
            hostRaw.substring(0, idx) to (hostRaw.substring(idx + 1).toIntOrNull()
                ?: error("无法解析端口: $hostRaw"))
        } else {
            val portStr = extractJsonPath(root, pool.jsonPortPath)
                ?: error("JSON 路径 '${pool.jsonPortPath}' 未匹配到 Port")
            hostRaw to (portStr.toIntOrNull() ?: error("端口不是有效数字: $portStr"))
        }

        val user = if (pool.jsonUserPath.isNotBlank()) {
            extractJsonPath(root, pool.jsonUserPath).orEmpty().ifBlank { pool.defaultUsername }
        } else pool.defaultUsername
        val pass = if (pool.jsonPassPath.isNotBlank()) {
            extractJsonPath(root, pool.jsonPassPath).orEmpty().ifBlank { pool.defaultPassword }
        } else pool.defaultPassword

        require(host.isNotBlank() && port in 1..65535) { "解析出的代理地址无效: $host:$port" }
        return ResolvedProxyEndpoint(
            protocol = pool.protocol,
            host = host.trim(),
            port = port,
            username = user,
            password = pass,
            isDirect = false
        )
    }

    internal fun extractJsonPath(element: JsonElement, path: String): String? {
        if (path.isBlank()) return null
        var current: JsonElement = element
        val segments = path.split(".").filter { it.isNotBlank() }
        for (seg in segments) {
            current = when (current) {
                is JsonObject -> current[seg] ?: return null
                is JsonArray -> {
                    val idx = seg.toIntOrNull() ?: return null
                    current.getOrNull(idx) ?: return null
                }
                else -> return null
            }
        }
        return (current as? JsonPrimitive)?.contentOrNull
    }
}
