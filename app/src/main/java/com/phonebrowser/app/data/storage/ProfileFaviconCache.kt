package com.phonebrowser.app.data.storage

import java.io.File
import java.util.Base64
import java.util.Locale
import java.util.UUID

/**
 * Per-profile isolated disk cache for proxy-fetched website favicons (PNG bytes only),
 * stored inside `filesDir/profile_browser_data/<sanitizedProfileId>/favicons/`.
 *
 * Safe to access from BOTH main process (`ProfileEditorScreen` / `BookmarkManagerSheet`)
 * and isolated `:browser0` process without cross-process singletons or cross-profile leakage.
 * Automatically purged by [ProfileBrowserDataStore.deleteAllForProfile].
 */
class ProfileFaviconCache(
    private val filesDir: File,
    private val profileId: String
) {
    private val ioLock = Any()

    private val faviconsDir: File
        get() = File(ProfileBrowserDataStore.profileDirFor(filesDir, profileId), DIR_NAME)

    fun saveDataUrl(rawUrl: String, dataUrl: String): ByteArray? {
        val bytes = decodePngDataUrl(dataUrl) ?: return null
        return if (savePngBytes(rawUrl, bytes)) bytes else null
    }

    fun savePngBytes(rawUrl: String, pngBytes: ByteArray): Boolean = synchronized(ioLock) {
        val hostKey = normalizeFaviconHost(rawUrl)
        if (hostKey.isEmpty() || !isValidPngBytes(pngBytes)) return false
        val target = fileForHostKey(hostKey)
        val parent = target.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val tmp = File(parent, "${target.name}.${UUID.randomUUID().toString().take(8)}.tmp")
        return try {
            tmp.writeBytes(pngBytes)
            if (!tmp.renameTo(target)) {
                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) {
                    target.writeBytes(pngBytes)
                }
            }
            pruneIfNeeded()
            true
        } catch (_: Exception) {
            false
        } finally {
            if (tmp.exists()) runCatching { tmp.delete() }
        }
    }

    fun loadPngBytes(rawUrl: String): ByteArray? = synchronized(ioLock) {
        val hostKey = normalizeFaviconHost(rawUrl)
        if (hostKey.isEmpty()) return null
        val target = fileForHostKey(hostKey)
        if (!target.isFile) return null
        return runCatching {
            val bytes = target.readBytes()
            if (isValidPngBytes(bytes)) bytes else null
        }.getOrNull()
    }

    fun hasCachedIcon(rawUrl: String): Boolean = synchronized(ioLock) {
        val hostKey = normalizeFaviconHost(rawUrl)
        if (hostKey.isEmpty()) return false
        fileForHostKey(hostKey).isFile
    }

    fun loadAllForHosts(urls: Collection<String>): Map<String, ByteArray> = synchronized(ioLock) {
        val out = LinkedHashMap<String, ByteArray>()
        for (url in urls) {
            val key = normalizeFaviconHost(url)
            if (key.isEmpty() || key in out) continue
            val target = fileForHostKey(key)
            if (target.isFile) {
                runCatching { target.readBytes() }
                    .getOrNull()
                    ?.takeIf(::isValidPngBytes)
                    ?.let { out[key] = it }
            }
        }
        out
    }

    private fun fileForHostKey(hostKey: String): File {
        val hash = ProfileBrowserDataStore.sha256Hex(hostKey).take(24)
        return File(faviconsDir, "$hash.png")
    }

    private fun pruneIfNeeded() {
        val files = faviconsDir.listFiles { f -> f.isFile && f.name.endsWith(".png") } ?: return
        if (files.size <= MAX_CACHED_ICONS) return
        files.sortedBy { it.lastModified() }
            .take(files.size - MAX_CACHED_ICONS)
            .forEach { runCatching { it.delete() } }
    }

    companion object {
        private const val DIR_NAME = "favicons"
        const val MAX_PNG_BYTES = 262_144 // 256 KB
        const val MIN_PNG_BYTES = 32
        const val MAX_CACHED_ICONS = 160

        private val PNG_MAGIC = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
        )

        fun normalizeFaviconHost(rawUrl: String): String {
            val host = ProfileBrowserDataStore.extractHost(rawUrl).lowercase(Locale.ROOT)
            if (host.isEmpty()) return ""
            return host.removePrefix("www.")
        }

        fun isValidPngBytes(bytes: ByteArray): Boolean {
            if (bytes.size !in MIN_PNG_BYTES..MAX_PNG_BYTES) return false
            for (i in PNG_MAGIC.indices) {
                if (bytes[i] != PNG_MAGIC[i]) return false
            }
            return true
        }

        fun decodePngDataUrl(dataUrl: String): ByteArray? {
            val trimmed = dataUrl.trim()
            if (!trimmed.startsWith("data:image/png;base64,", ignoreCase = true)) return null
            val b64 = trimmed.substringAfter(',').trim()
            if (b64.isEmpty() || b64.length > MAX_PNG_BYTES * 2) return null
            val decoded = runCatching { Base64.getDecoder().decode(b64) }.getOrNull() ?: return null
            return if (isValidPngBytes(decoded)) decoded else null
        }
    }
}
