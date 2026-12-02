package com.phonebrowser.app.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.Locale

/**
 * Pure Kotlin parser for GitHub Releases API payloads, SemVer comparisons,
 * SHA256SUMS manifests, and Markdown changelog grouping.
 */
object AppUpdateParser {

    private val json = Json { ignoreUnknownKeys = true }

    private val semVerRegex = Regex(
        """^[vV]?(\d+)\.(\d+)(?:\.(\d+))?(?:-([0-9A-Za-z.-]+))?(?:\+[0-9A-Za-z.-]+)?$"""
    )

    private val inlineSha256Regex = Regex(
        """(?i)SHA-?256[^0-9a-f]{1,24}([0-9a-f]{64})"""
    )

    private val sha256LineRegex = Regex(
        """(?i)^\s*([0-9a-f]{64})\s+\*?(.+?)\s*$"""
    )

    private val pureSha256Regex = Regex("""(?i)^\s*([0-9a-f]{64})\s*$""")

    private val markdownLinkRegex = Regex("""\[([^\]]+)]\([^)]+\)""")
    private val markdownBoldRegex = Regex("""\*\*(.+?)\*\*|__(.+?)__""")
    private val markdownCodeRegex = Regex("""`([^`]+)`""")
    private val headingPrefixRegex = Regex("""^#{1,6}\s+(.+)$""")
    private val bulletPrefixRegex = Regex("""^\s*[-*•]\s+(.+)$""")
    private val numberedPrefixRegex = Regex("""^\s*\d+[.)]\s+(.+)$""")
    private val htmlCommentRegex = Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL)

    fun parseVersion(raw: String?): SemanticVersion? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val match = semVerRegex.matchEntire(trimmed) ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: return null
        val patch = match.groupValues[3].ifEmpty { "0" }.toIntOrNull() ?: return null
        val preRaw = match.groupValues[4]
        val preIds = if (preRaw.isEmpty()) {
            emptyList()
        } else {
            preRaw.split('.').filter { it.isNotEmpty() }
        }
        return SemanticVersion(major, minor, patch, preIds)
    }

    fun isRemoteNewer(currentVersionName: String, remoteTagOrVersion: String): Boolean {
        val current = parseVersion(currentVersionName) ?: return false
        val remote = parseVersion(remoteTagOrVersion) ?: return false
        return remote > current
    }

    fun parseLatestReleaseFromSingleJson(
        body: String,
        preferredAbi: String = "arm64-v8a"
    ): AppReleaseInfo? {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        return parseReleaseObject(root, preferredAbi)
    }

    fun parseLatestReleaseFromListJson(
        body: String,
        includePreRelease: Boolean,
        preferredAbi: String = "arm64-v8a"
    ): AppReleaseInfo? {
        val array = runCatching { json.parseToJsonElement(body).jsonArray }.getOrNull() ?: return null
        return selectBestRelease(array, includePreRelease, preferredAbi)
    }

    private fun selectBestRelease(
        array: JsonArray,
        includePreRelease: Boolean,
        preferredAbi: String
    ): AppReleaseInfo? {
        val candidates = array.mapNotNull { elem ->
            val obj = runCatching { elem.jsonObject }.getOrNull() ?: return@mapNotNull null
            val release = parseReleaseObject(obj, preferredAbi) ?: return@mapNotNull null
            if (!includePreRelease && release.isPreRelease) return@mapNotNull null
            val ver = parseVersion(release.tagName) ?: parseVersion(release.versionName) ?: return@mapNotNull null
            ver to release
        }
        return candidates.maxByOrNull { it.first }?.second
    }

    private fun parseReleaseObject(obj: JsonObject, preferredAbi: String): AppReleaseInfo? {
        val isDraft = obj["draft"]?.jsonPrimitive?.booleanOrNull ?: false
        if (isDraft) return null

        val tagName = obj["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        if (tagName.isEmpty()) return null

        val parsedVer = parseVersion(tagName)
        val versionName = parsedVer?.toString() ?: tagName.removePrefix("v").removePrefix("V")
        val isPreRelease = (obj["prerelease"]?.jsonPrimitive?.booleanOrNull ?: false) ||
            (parsedVer?.isPreRelease == true)
        val releaseTitle = obj["name"]?.jsonPrimitive?.contentOrNull?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "PhoneBrowser $tagName"
        val htmlUrl = obj["html_url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            .ifEmpty { "https://github.com/drhhhao/phonebrowser/releases/tag/$tagName" }
        val publishedRaw = obj["published_at"]?.jsonPrimitive?.contentOrNull
            ?: obj["created_at"]?.jsonPrimitive?.contentOrNull
            ?: ""
        val publishedDate = publishedRaw.take(10).takeIf { it.matches(Regex("""\d{4}-\d{2}-\d{2}""")) }
            ?: ""
        val rawBody = obj["body"]?.jsonPrimitive?.contentOrNull.orEmpty()

        val assets = runCatching { obj["assets"]?.jsonArray }.getOrNull() ?: JsonArray(emptyList())
        val selectedApk = selectApkAsset(assets, preferredAbi)
        val sha256Asset = selectSha256Asset(assets)

        val apkName = selectedApk?.get("name")?.jsonPrimitive?.contentOrNull
        val apkDownloadUrl = selectedApk?.get("browser_download_url")?.jsonPrimitive?.contentOrNull
        val apkSizeBytes = selectedApk?.get("size")?.jsonPrimitive?.longOrNull ?: 0L
        val sha256SumsUrl = sha256Asset?.get("browser_download_url")?.jsonPrimitive?.contentOrNull
        val inlineSha256 = extractInlineSha256(rawBody)
        val abiLabel = detectAbiLabel(apkName, preferredAbi)

        return AppReleaseInfo(
            tagName = tagName,
            versionName = versionName,
            releaseTitle = releaseTitle,
            publishedDate = publishedDate,
            isPreRelease = isPreRelease,
            htmlUrl = htmlUrl,
            apkName = apkName,
            apkDownloadUrl = apkDownloadUrl,
            apkSizeBytes = apkSizeBytes,
            sha256SumsUrl = sha256SumsUrl,
            inlineSha256 = inlineSha256,
            rawNotes = rawBody,
            changelogSections = parseChangelogSections(rawBody),
            abiLabel = abiLabel
        )
    }

    private fun selectApkAsset(assets: JsonArray, preferredAbi: String): JsonObject? {
        val apkAssets = assets.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
            .filter { asset ->
                val name = asset["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val url = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                name.endsWith(".apk", ignoreCase = true) && url.startsWith("https://", ignoreCase = true)
            }
        if (apkAssets.isEmpty()) return null

        val lowerPreferred = preferredAbi.lowercase(Locale.US)
        apkAssets.firstOrNull {
            it["name"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase(Locale.US).contains(lowerPreferred)
        }?.let { return it }

        val otherAbis = listOf("armeabi-v7a", "x86_64", "x86")
        apkAssets.firstOrNull { asset ->
            val lower = asset["name"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase(Locale.US)
            otherAbis.none { abi -> lower.contains(abi) }
        }?.let { return it }

        return apkAssets.first()
    }

    private fun selectSha256Asset(assets: JsonArray): JsonObject? {
        return assets.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
            .firstOrNull { asset ->
                val name = asset["name"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase(Locale.US)
                val url = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                (name == "sha256sums.txt" || name.contains("sha256")) &&
                    url.startsWith("https://", ignoreCase = true)
            }
    }

    private fun detectAbiLabel(apkName: String?, fallback: String): String {
        val lower = apkName?.lowercase(Locale.US).orEmpty()
        return when {
            lower.contains("arm64-v8a") -> "arm64-v8a"
            lower.contains("armeabi-v7a") -> "armeabi-v7a"
            lower.contains("x86_64") -> "x86_64"
            lower.contains("universal") -> "universal"
            else -> fallback
        }
    }

    fun extractInlineSha256(releaseBody: String): String? {
        if (releaseBody.isBlank()) return null
        return inlineSha256Regex.find(releaseBody)?.groupValues?.getOrNull(1)?.lowercase(Locale.US)
    }

    fun parseSha256ForFile(sha256SumsText: String, targetFileName: String?): String? {
        val lines = sha256SumsText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
        if (lines.isEmpty()) return null

        val targetBase = targetFileName?.substringAfterLast('/')?.substringAfterLast('\\')
            ?.lowercase(Locale.US)

        val pairs = lines.mapNotNull { line ->
            val m = sha256LineRegex.matchEntire(line) ?: return@mapNotNull null
            val hash = m.groupValues[1].lowercase(Locale.US)
            val file = m.groupValues[2].trim().substringAfterLast('/').substringAfterLast('\\')
                .lowercase(Locale.US)
            hash to file
        }

        if (!targetBase.isNullOrEmpty()) {
            pairs.firstOrNull { it.second == targetBase }?.let { return it.first }
        }
        if (pairs.size == 1) return pairs.first().first

        if (lines.size == 1) {
            pureSha256Regex.matchEntire(lines.first())?.groupValues?.getOrNull(1)
                ?.let { return it.lowercase(Locale.US) }
        }
        return null
    }

    fun parseChangelogSections(rawBody: String): List<ChangelogSection> {
        val stripped = htmlCommentRegex.replace(rawBody, "").replace("\r\n", "\n").trim()
        if (stripped.isEmpty()) {
            return listOf(ChangelogSection(ChangelogCategory.OTHER, listOf("包含功能优化与稳定性改进")))
        }

        val grouped = linkedMapOf<ChangelogCategory, MutableList<String>>()
        var currentCategory = ChangelogCategory.OTHER
        var insideArtifactsSection = false

        fun addItem(category: ChangelogCategory, rawText: String) {
            val cleaned = cleanMarkdownInline(rawText)
            if (cleaned.isEmpty()) return
            if (cleaned.startsWith("Full Changelog:", ignoreCase = true)) return
            val list = grouped.getOrPut(category) { mutableListOf() }
            if (list.none { it == cleaned }) {
                list.add(cleaned)
            }
        }

        val lines = stripped.lines()
        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
                insideArtifactsSection = false
                continue
            }

            // Detect markdown headings like "### Added", "### Fixed", "### Release Artifacts"
            val headingMatch = headingPrefixRegex.matchEntire(trimmed)
            if (headingMatch != null) {
                val headingTitle = headingMatch.groupValues[1].trim()
                if (isArtifactsHeading(headingTitle)) {
                    insideArtifactsSection = true
                    continue
                }
                insideArtifactsSection = false
                currentCategory = classifyHeading(headingTitle)
                continue
            }

            if (insideArtifactsSection) continue
            if (trimmed.startsWith("|") && trimmed.endsWith("|")) continue // Markdown metadata table

            val bulletMatch = bulletPrefixRegex.matchEntire(rawLine)
            if (bulletMatch != null) {
                val indent = rawLine.takeWhile { it == ' ' || it == '\t' }.length
                val content = bulletMatch.groupValues[1].trim()
                val inferredCategory = if (currentCategory == ChangelogCategory.OTHER) {
                    inferCategoryFromBulletPrefix(content)
                } else {
                    currentCategory
                }
                // Flatten indented sub-bullets cleanly without losing important specifics
                val cleaned = cleanMarkdownInline(content)
                if (cleaned.isNotEmpty()) {
                    if (indent >= 2) {
                        val list = grouped.getOrPut(inferredCategory) { mutableListOf() }
                        val prev = list.lastOrNull()
                        // If parent bullet was a short colon header (e.g. "外部应用唤起拦截："),
                        // replace/enrich it or list concise sub-points cleanly.
                        if (prev != null && (prev.endsWith("：") || prev.endsWith(":"))) {
                            list[list.lastIndex] = "${prev.trimEnd('：', ':')} — $cleaned"
                        } else {
                            addItem(inferredCategory, content)
                        }
                    } else {
                        addItem(inferredCategory, content)
                    }
                }
                continue
            }

            val numberedMatch = numberedPrefixRegex.matchEntire(rawLine)
            if (numberedMatch != null) {
                addItem(currentCategory, numberedMatch.groupValues[1])
                continue
            }

            // Plain paragraph text line (not a table or Full Changelog link)
            if (!trimmed.startsWith("**Full Changelog**", ignoreCase = true) &&
                !trimmed.startsWith("Full Changelog", ignoreCase = true)
            ) {
                addItem(currentCategory, trimmed)
            }
        }

        val orderedCategories = listOf(
            ChangelogCategory.ADDED,
            ChangelogCategory.CHANGED,
            ChangelogCategory.FIXED,
            ChangelogCategory.OTHER
        )
        val sections = orderedCategories.mapNotNull { cat ->
            val items = grouped[cat]?.filter { it.isNotBlank() }.orEmpty()
            if (items.isEmpty()) null else ChangelogSection(cat, items)
        }

        return sections.ifEmpty {
            listOf(ChangelogSection(ChangelogCategory.OTHER, listOf("包含功能优化与稳定性改进")))
        }
    }

    private fun isArtifactsHeading(title: String): Boolean {
        val lower = title.lowercase(Locale.US)
        return lower.contains("release artifacts") ||
            lower.contains("checksum") ||
            lower.contains("下载校验") ||
            lower.contains("构建产物")
    }

    private fun classifyHeading(title: String): ChangelogCategory {
        val lower = title.lowercase(Locale.US).trim()
        if (lower.contains("what's changed") ||
            lower.contains("whats changed") ||
            lower == "changelog" ||
            lower == "更新内容" ||
            lower == "更新日志"
        ) {
            return ChangelogCategory.OTHER
        }
        return when {
            lower.contains("added") ||
                lower.contains("feature") ||
                lower.contains("new") ||
                lower.contains("新增") ||
                lower.contains("新功能") -> ChangelogCategory.ADDED

            lower.contains("fixed") ||
                lower.contains("fix") ||
                lower.contains("bug") ||
                lower.contains("修复") -> ChangelogCategory.FIXED

            lower.contains("changed") ||
                lower.contains("improv") ||
                lower.contains("perf") ||
                lower.contains("refactor") ||
                lower.contains("optim") ||
                lower.contains("优化") ||
                lower.contains("改进") ||
                lower.contains("调整") -> ChangelogCategory.CHANGED

            else -> ChangelogCategory.OTHER
        }
    }

    private fun inferCategoryFromBulletPrefix(text: String): ChangelogCategory {
        val lower = text.trimStart('*', '`', ' ').lowercase(Locale.US)
        return when {
            lower.startsWith("feat") || lower.startsWith("新增") || lower.startsWith("add ") -> ChangelogCategory.ADDED
            lower.startsWith("fix") || lower.startsWith("修复") -> ChangelogCategory.FIXED
            lower.startsWith("perf") || lower.startsWith("refactor") || lower.startsWith("优化") || lower.startsWith("改进") -> ChangelogCategory.CHANGED
            else -> ChangelogCategory.OTHER
        }
    }

    private fun cleanMarkdownInline(text: String): String {
        var result = text.trim()
        // Strip GitHub PR/author suffix like " by @user in https://github.com/..."
        result = result.replace(Regex("""\s+by\s+@[\w-]+\s+in\s+https?://\S+$"""), "")
        result = markdownLinkRegex.replace(result) { it.groupValues[1] }
        result = markdownBoldRegex.replace(result) { m ->
            m.groupValues[1].ifEmpty { m.groupValues[2] }
        }
        result = markdownCodeRegex.replace(result) { it.groupValues[1] }
        result = result.replace(Regex("""\s+"""), " ").trim()
        return result
    }
}
