package com.phonebrowser.app.update

import java.util.Locale

/**
 * SemVer 2.0.0 version representation supporting comparison between stable
 * and pre-release tags (e.g., `1.1.0-beta.2 < 1.1.0-beta.10 < 1.1.0`).
 */
data class SemanticVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: List<String> = emptyList()
) : Comparable<SemanticVersion> {

    val isPreRelease: Boolean
        get() = preRelease.isNotEmpty()

    override fun compareTo(other: SemanticVersion): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)

        val aEmpty = preRelease.isEmpty()
        val bEmpty = other.preRelease.isEmpty()
        if (aEmpty && bEmpty) return 0
        if (aEmpty) return 1
        if (bEmpty) return -1

        val count = minOf(preRelease.size, other.preRelease.size)
        for (i in 0 until count) {
            val aId = preRelease[i]
            val bId = other.preRelease[i]
            if (aId == bId) continue
            val aNum = aId.toLongOrNull()
            val bNum = bId.toLongOrNull()
            return when {
                aNum != null && bNum != null -> aNum.compareTo(bNum)
                aNum != null -> -1 // Numeric identifiers have lower precedence than non-numeric
                bNum != null -> 1
                else -> aId.compareTo(bId)
            }
        }
        return preRelease.size.compareTo(other.preRelease.size)
    }

    override fun toString(): String {
        val base = "$major.$minor.$patch"
        return if (preRelease.isEmpty()) base else "$base-${preRelease.joinToString(".")}"
    }
}

enum class ChangelogCategory(val label: String) {
    ADDED("新增"),
    CHANGED("优化"),
    FIXED("修复"),
    OTHER("变更")
}

data class ChangelogSection(
    val category: ChangelogCategory,
    val items: List<String>
)

data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseTitle: String,
    val publishedDate: String,
    val isPreRelease: Boolean,
    val htmlUrl: String,
    val apkName: String?,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long,
    val sha256SumsUrl: String?,
    val inlineSha256: String?,
    val rawNotes: String,
    val changelogSections: List<ChangelogSection>,
    val abiLabel: String = "arm64-v8a"
) {
    val totalChangeCount: Int
        get() = changelogSections.sumOf { it.items.size }

    val formattedSize: String
        get() = formatUpdateBytes(apkSizeBytes)

    val canDownloadInApp: Boolean
        get() = !apkDownloadUrl.isNullOrBlank()
}

enum class UpdateSheetPhase {
    AVAILABLE,
    DOWNLOADING,
    VERIFYING,
    READY_TO_INSTALL,
    FAILED
}

data class AppUpdateUiState(
    val currentVersionName: String,
    val autoCheckEnabled: Boolean = true,
    val includePreRelease: Boolean = false,
    val skippedTag: String = "",
    val isChecking: Boolean = false,
    val hasCheckedOnce: Boolean = false,
    val lastCheckError: String? = null,
    val availableRelease: AppReleaseInfo? = null,
    val showSheet: Boolean = false,
    val phase: UpdateSheetPhase = UpdateSheetPhase.AVAILABLE,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val verifiedSha256: String? = null,
    val sha256MatchedExpected: Boolean = false,
    val downloadedApkPath: String? = null,
    val errorTitle: String? = null,
    val errorCode: String? = null,
    val errorDetail: String? = null,
    val needsUnknownSourcesPermission: Boolean = false
) {
    val hasUpdate: Boolean
        get() = availableRelease != null

    val progressFraction: Float
        get() = if (totalBytes > 0L) {
            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val progressPercent: Int
        get() = (progressFraction * 100f).toInt().coerceIn(0, 100)
}

sealed class ManualCheckResult {
    data class UpdateAvailable(val release: AppReleaseInfo) : ManualCheckResult()
    data object UpToDate : ManualCheckResult()
    data object NoReleasePublished : ManualCheckResult()
    data class Failed(val message: String) : ManualCheckResult()
}

fun formatUpdateBytes(bytes: Long): String {
    if (bytes <= 0L) return "未知大小"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
        bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
        bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
        else -> "$bytes B"
    }
}

fun formatUpdateSpeed(bytesPerSec: Long): String {
    if (bytesPerSec <= 0L) return ""
    val kb = 1024.0
    val mb = kb * 1024.0
    return when {
        bytesPerSec >= mb -> String.format(Locale.US, "%.1f MB/s", bytesPerSec / mb)
        bytesPerSec >= kb -> String.format(Locale.US, "%.0f KB/s", bytesPerSec / kb)
        else -> "$bytesPerSec B/s"
    }
}

fun formatUpdateEta(downloadedBytes: Long, totalBytes: Long, speedBytesPerSec: Long): String {
    if (totalBytes <= downloadedBytes || speedBytesPerSec <= 0L) return ""
    val remainingSec = ((totalBytes - downloadedBytes) / speedBytesPerSec).coerceAtLeast(1L)
    return when {
        remainingSec < 60L -> "约 ${remainingSec}s"
        remainingSec < 3600L -> {
            val mins = remainingSec / 60L
            val secs = remainingSec % 60L
            if (secs > 0L) "约 ${mins}m${secs}s" else "约 ${mins}m"
        }
        else -> "约 ${remainingSec / 3600L}h"
    }
}

fun abbreviateSha256(hex: String?): String {
    val clean = hex?.trim().orEmpty()
    if (clean.length <= 18) return clean
    return "${clean.take(8)}…${clean.takeLast(8)}"
}
