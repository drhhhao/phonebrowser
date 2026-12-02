package com.phonebrowser.app.browser

import java.net.URLDecoder
import java.util.Locale

/**
 * Parsed metadata for a non-browser external application launch request (e.g. Android `intent://`,
 * `tg://`, `market://`, `mailto:`). Pure Kotlin so it stays 100% JVM unit-testable.
 */
data class ExternalAppLaunchRequest(
    val rawUri: String,
    val scheme: String,
    val targetPackage: String? = null,
    val targetComponent: String? = null,
    val fallbackWebUrl: String? = null,
    val isHighRiskSystemTarget: Boolean = false
) {
    fun friendlyTargetName(): String {
        val pkg = targetPackage?.lowercase(Locale.ROOT)
        return when {
            pkg == "com.google.android.gms" -> "Google Play 服务"
            pkg == "com.google.android.gsf" -> "Google 服务框架"
            pkg == "com.android.vending" -> "Google Play 商店"
            pkg == "org.telegram.messenger" || scheme == "tg" -> "Telegram"
            pkg == "com.whatsapp" || scheme == "whatsapp" -> "WhatsApp"
            scheme == "market" -> "应用商店"
            scheme == "mailto" -> "邮件客户端"
            scheme == "tel" -> "电话拨号"
            scheme == "sms" || scheme == "smsto" -> "短信应用"
            !targetPackage.isNullOrBlank() -> targetPackage
            else -> "${scheme}:// 外部应用"
        }
    }

    fun targetIdentifierLine(): String {
        return when {
            !targetPackage.isNullOrBlank() -> targetPackage
            else -> rawUri.take(96)
        }
    }
}

object ExternalAppUriParser {

    private val BROWSER_INTERNAL_SCHEMES = setOf(
        "http",
        "https",
        "about",
        "data",
        "blob",
        "javascript",
        "moz-extension",
        "resource",
        "file",
        "view-source"
    )

    private val HIGH_RISK_SYSTEM_PACKAGES = setOf(
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.android.vending",
        "com.xiaomi.account",
        "com.huawei.hwid",
        "com.miui.securitycenter"
    )

    private val SCHEME_REGEX = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*):")

    fun extractScheme(rawUri: String): String? {
        val trimmed = rawUri.trim()
        if (trimmed.isEmpty()) return null
        return SCHEME_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.lowercase(Locale.ROOT)
    }

    /**
     * Returns `true` for standard browser-internal URIs that GeckoView must load normally.
     */
    fun isBrowserInternalUri(rawUri: String?): Boolean {
        if (rawUri.isNullOrBlank()) return true
        val scheme = extractScheme(rawUri) ?: return true
        return scheme in BROWSER_INTERNAL_SCHEMES
    }

    /**
     * Parses a navigation URI into an [ExternalAppLaunchRequest], or returns `null` if it is a
     * normal browser-internal URI that should be allowed directly in GeckoView.
     */
    fun parseExternalLaunch(rawUri: String?): ExternalAppLaunchRequest? {
        if (rawUri.isNullOrBlank()) return null
        val trimmed = rawUri.trim()
        val scheme = extractScheme(trimmed) ?: return null
        if (scheme in BROWSER_INTERNAL_SCHEMES) return null

        if (scheme != "intent") {
            return ExternalAppLaunchRequest(
                rawUri = trimmed,
                scheme = scheme,
                isHighRiskSystemTarget = scheme == "android-app" && trimmed.contains("com.google.android.gms", ignoreCase = true)
            )
        }

        val markerIdx = trimmed.indexOf("#Intent;")
        val authorityAndPath = if (markerIdx >= 0) {
            trimmed.substring(0, markerIdx)
        } else {
            trimmed
        }.replaceFirst(Regex("^intent://", RegexOption.IGNORE_CASE), "")

        var targetPackage: String? = null
        var targetComponent: String? = null
        var declaredScheme: String? = null
        var explicitFallback: String? = null

        if (markerIdx >= 0) {
            val paramBlock = trimmed.substring(markerIdx + "#Intent;".length)
            for (token in paramBlock.split(';')) {
                if (token == "end") break
                if (token.isEmpty()) continue
                val eq = token.indexOf('=')
                if (eq <= 0) continue
                val key = token.substring(0, eq)
                val value = token.substring(eq + 1)
                when (key) {
                    "package" -> if (value.isNotBlank()) targetPackage = value.trim()
                    "component" -> if (value.isNotBlank()) targetComponent = value.trim()
                    "scheme" -> if (value.isNotBlank()) declaredScheme = value.trim().lowercase(Locale.ROOT)
                    "S.browser_fallback_url" -> {
                        val decoded = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value).trim()
                        if (isSafeHttpUrl(decoded)) {
                            explicitFallback = decoded
                        }
                    }
                }
            }
        }

        if (targetPackage.isNullOrBlank() && !targetComponent.isNullOrBlank() && targetComponent.contains('/')) {
            targetPackage = targetComponent.substringBefore('/').takeIf { it.isNotBlank() }
        }

        val fallbackUrl = explicitFallback ?: synthesizeSafeWebFallback(declaredScheme, authorityAndPath)
        val highRisk = targetPackage?.lowercase(Locale.ROOT) in HIGH_RISK_SYSTEM_PACKAGES

        return ExternalAppLaunchRequest(
            rawUri = trimmed,
            scheme = "intent",
            targetPackage = targetPackage,
            targetComponent = targetComponent,
            fallbackWebUrl = fallbackUrl,
            isHighRiskSystemTarget = highRisk
        )
    }

    private fun synthesizeSafeWebFallback(declaredScheme: String?, hostAndPath: String): String? {
        if (declaredScheme != "https" && declaredScheme != "http") return null
        val cleaned = hostAndPath.trim().trimStart('/')
        if (cleaned.isEmpty() || cleaned.any { it.isWhitespace() || it.isISOControl() }) return null
        val candidate = "$declaredScheme://$cleaned"
        return candidate.takeIf(::isSafeHttpUrl)
    }

    internal fun isSafeHttpUrl(url: String): Boolean {
        val lower = url.trim().lowercase(Locale.ROOT)
        return (lower.startsWith("https://") || lower.startsWith("http://")) &&
            !lower.any { it.isISOControl() }
    }
}
