package com.phonebrowser.app.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.nio.ByteBuffer
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

data class CookieParseResult(
    val formatLabel: String,
    val normalizedJson: String,
    val count: Int,
    val error: String? = null
)

@Serializable
private data class NormalizedCookieItem(
    val domain: String,
    val name: String,
    val value: String,
    val path: String = "/",
    val secure: Boolean = true,
    val httpOnly: Boolean = false,
    val sameSite: String = "no_restriction",
    val expirationDate: Long? = null
)

object RoxyUtils {

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    fun generateDeviceName(model: String, seed: Long): String {
        val clean = model.trim()
            .replace(Regex("[^A-Za-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "Device" }
            .take(12)
        val suffix = ((seed xor 0x9E3779B9L) and 0xFFFFL)
            .toString(16)
            .uppercase()
            .padStart(4, '0')
        return "$clean-$suffix"
    }

    fun generateMacAddress(seed: Long? = null): String {
        val rng = if (seed != null) Random(seed xor 0xA5A55A5AL) else Random.Default
        val bytes = ByteArray(6) { rng.nextInt(0, 256).toByte() }
        // Locally administered unicast MAC: bit 1 = 1, bit 0 = 0
        bytes[0] = ((bytes[0].toInt() and 0xFC) or 0x02).toByte()
        return bytes.joinToString(":") { "%02X".format(it.toInt() and 0xFF) }
    }

    fun parsePortWhiteList(raw: String): Set<Int> {
        if (raw.isBlank()) return emptySet()
        return raw.split(',', ';', ' ', '\n', '\t')
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..65535 }
            .toSet()
    }

    fun computeTotpCode(
        base32Secret: String,
        epochSeconds: Long = System.currentTimeMillis() / 1000L
    ): String? {
        val cleaned = base32Secret.trim()
            .replace(" ", "")
            .replace("-", "")
            .trimEnd('=')
            .uppercase()
        if (cleaned.length < 8) return null
        val keyBytes = decodeBase32(cleaned) ?: return null
        if (keyBytes.isEmpty()) return null

        return runCatching {
            val counter = epochSeconds / 30L
            val msg = ByteBuffer.allocate(8).putLong(counter).array()
            val mac = Mac.getInstance("HmacSHA1")
            mac.init(SecretKeySpec(keyBytes, "HmacSHA1"))
            val hash = mac.doFinal(msg)
            val offset = hash[hash.size - 1].toInt() and 0x0F
            val binary = ((hash[offset].toInt() and 0x7F) shl 24) or
                ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                (hash[offset + 3].toInt() and 0xFF)
            val otp = binary % 1_000_000
            otp.toString().padStart(6, '0')
        }.getOrNull()
    }

    private fun decodeBase32(input: String): ByteArray? {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        var buffer = 0
        var bitsLeft = 0
        val out = ArrayList<Byte>(input.length * 5 / 8 + 1)
        for (ch in input) {
            val valIdx = alphabet.indexOf(ch)
            if (valIdx < 0) return null
            buffer = (buffer shl 5) or valIdx
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                out.add(((buffer shr bitsLeft) and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }

    fun detectAndNormalizeCookies(raw: String, fallbackDomain: String = ""): CookieParseResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return CookieParseResult("未导入", "", 0, null)
        }

        // 1. JSON Array
        if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            val parsedJson = runCatching {
                val elem = json.parseToJsonElement(trimmed)
                val arr = when (elem) {
                    is JsonArray -> elem.toList()
                    is JsonObject -> listOf(elem)
                    else -> emptyList()
                }
                val normalized = arr.mapNotNull { item ->
                    val obj = item.jsonObject
                    val name = (obj["name"] as? JsonPrimitive)?.content.orEmpty()
                    val value = (obj["value"] as? JsonPrimitive)?.content ?: ""
                    val domain = (obj["domain"] as? JsonPrimitive)?.content.orEmpty()
                        .ifBlank { resolveFallbackDomain(fallbackDomain) }
                    if (name.isBlank() || domain.isBlank()) return@mapNotNull null
                    val path = (obj["path"] as? JsonPrimitive)?.content.orEmpty().ifBlank { "/" }
                    val secure = (obj["secure"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: true
                    val httpOnly = (obj["httpOnly"] as? JsonPrimitive)?.content?.toBooleanStrictOrNull() ?: false
                    val sameSite = (obj["sameSite"] as? JsonPrimitive)?.content.orEmpty().ifBlank { "no_restriction" }
                    val exp = (obj["expirationDate"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong()
                    NormalizedCookieItem(domain, name, value, path, secure, httpOnly, sameSite, exp)
                }
                normalized
            }
            if (parsedJson.isSuccess) {
                val list = parsedJson.getOrThrow()
                if (list.isNotEmpty()) {
                    return CookieParseResult(
                        formatLabel = "JSON",
                        normalizedJson = json.encodeToString(list),
                        count = list.size
                    )
                }
            }
            return CookieParseResult("JSON", trimmed, 0, "JSON 格式无效或缺少字段")
        }

        // 2. Netscape 7-column format (tab-separated)
        val lines = trimmed.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.toList()
        val netscapeItems = lines.mapNotNull { line ->
            val cols = line.split('\t')
            if (cols.size < 7) return@mapNotNull null
            val domain = cols[0].trim()
            val path = cols[2].trim().ifBlank { "/" }
            val secure = cols[3].trim().equals("TRUE", ignoreCase = true)
            val exp = cols[4].trim().toLongOrNull()?.takeIf { it > 0 }
            val name = cols[5].trim()
            val value = cols[6]
            if (domain.isBlank() || name.isBlank()) null
            else NormalizedCookieItem(domain, name, value, path, secure, false, "no_restriction", exp)
        }
        if (netscapeItems.isNotEmpty()) {
            return CookieParseResult(
                formatLabel = "Netscape",
                normalizedJson = json.encodeToString(netscapeItems),
                count = netscapeItems.size
            )
        }

        // 3. Name=Value; Name2=Value2
        val domain = resolveFallbackDomain(fallbackDomain)
        val pairs = trimmed.split(';', '\n')
            .mapNotNull { segment ->
                val eq = segment.indexOf('=')
                if (eq <= 0) return@mapNotNull null
                val name = segment.substring(0, eq).trim()
                val value = segment.substring(eq + 1).trim()
                if (name.isBlank()) null
                else NormalizedCookieItem(domain = domain, name = name, value = value)
            }
        if (pairs.isNotEmpty()) {
            return CookieParseResult(
                formatLabel = "Name=Value",
                normalizedJson = json.encodeToString(pairs),
                count = pairs.size
            )
        }

        return CookieParseResult("未知格式", trimmed, 0, "未识别 Cookie 格式")
    }

    private fun resolveFallbackDomain(rawUrlOrDomain: String): String {
        val s = rawUrlOrDomain.trim()
        if (s.isBlank()) return ".example.com"
        val host = s.removePrefix("https://").removePrefix("http://")
            .substringBefore('/').substringBefore(':').trim()
        if (host.isBlank()) return ".example.com"
        return if (host.startsWith(".")) host else ".$host"
    }
}
