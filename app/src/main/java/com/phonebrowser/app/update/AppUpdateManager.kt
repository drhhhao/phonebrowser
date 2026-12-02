package com.phonebrowser.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.phonebrowser.app.BuildConfig
import com.phonebrowser.app.data.model.ProxyProtocol
import com.phonebrowser.app.data.model.ResolvedProxyEndpoint
import com.phonebrowser.app.proxy.UpstreamDialer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

enum class InstallLaunchResult {
    LAUNCHED,
    NEEDS_PERMISSION,
    FILE_MISSING,
    FAILED
}

/**
 * Main-process application update manager powered by GitHub Releases (`drhhhao/phonebrowser`).
 *
 * Strictly initialized only inside the main UI process (`PhoneBrowserApp`), never touched
 * from `:browser*` child processes.
 */
class AppUpdateManager(
    private val appContext: Context,
    private val githubRepo: String = BuildConfig.GITHUB_REPO,
    private val currentVersionName: String = BuildConfig.VERSION_NAME
) {
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val coldStartChecked = AtomicBoolean(false)

    @Volatile
    private var downloadJob: Job? = null

    @Volatile
    private var activeDownloadCall: Call? = null

    private val _state = MutableStateFlow(
        AppUpdateUiState(
            currentVersionName = currentVersionName,
            autoCheckEnabled = prefs.getBoolean(KEY_AUTO_CHECK, true),
            includePreRelease = prefs.getBoolean(KEY_INCLUDE_PRERELEASE, false),
            skippedTag = prefs.getString(KEY_SKIPPED_TAG, "").orEmpty()
        )
    )
    val state: StateFlow<AppUpdateUiState> = _state.asStateFlow()

    fun setAutoCheckEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CHECK, enabled).apply()
        _state.update { it.copy(autoCheckEnabled = enabled) }
    }

    fun setIncludePreRelease(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_INCLUDE_PRERELEASE, enabled).apply()
        _state.update { cur ->
            val keepAvailable = cur.availableRelease?.takeIf { enabled || !it.isPreRelease }
            cur.copy(
                includePreRelease = enabled,
                availableRelease = keepAvailable,
                showSheet = if (keepAvailable == null) false else cur.showSheet
            )
        }
    }

    /**
     * Triggered once per cold launch from MainActivity. Respects the user's auto-check toggle,
     * 6-hour cooldown, and skipped version tag. Never surfaces intrusive error popups.
     */
    fun maybeAutoCheckOnLaunch() {
        if (!coldStartChecked.compareAndSet(false, true)) return
        val cur = _state.value
        if (!cur.autoCheckEnabled) return

        val lastCheck = prefs.getLong(KEY_LAST_AUTO_CHECK_MS, 0L)
        val now = System.currentTimeMillis()
        if (lastCheck > 0L && (now - lastCheck) < AUTO_CHECK_COOLDOWN_MS) return

        scope.launch {
            runCheck(manual = false)
        }
    }

    /**
     * User-initiated manual check from MonitorScreen. Bypasses 6-hour cooldown and skipped tag.
     */
    suspend fun checkNowManual(): ManualCheckResult = withContext(Dispatchers.IO) {
        runCheck(manual = true)
    }

    fun openUpdateSheet() {
        val cur = _state.value
        if (cur.availableRelease == null) return
        _state.update { it.copy(showSheet = true) }
    }

    fun remindLater() {
        _state.update { it.copy(showSheet = false, needsUnknownSourcesPermission = false) }
    }

    fun skipCurrentAvailableVersion() {
        val tag = _state.value.availableRelease?.tagName ?: return
        prefs.edit().putString(KEY_SKIPPED_TAG, tag).apply()
        _state.update {
            it.copy(
                skippedTag = tag,
                showSheet = false,
                needsUnknownSourcesPermission = false
            )
        }
    }

    fun openReleaseInBrowser(context: Context): Boolean {
        val url = _state.value.availableRelease?.htmlUrl
            ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
            ?: "https://github.com/$githubRepo/releases"
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun startDownload() {
        val release = _state.value.availableRelease ?: return
        val downloadUrl = release.apkDownloadUrl
        if (downloadUrl.isNullOrBlank()) {
            _state.update {
                it.copy(
                    phase = UpdateSheetPhase.FAILED,
                    errorTitle = "未找到安装包资源",
                    errorCode = "NO APK",
                    errorDetail = "请改用浏览器前往发布页下载"
                )
            }
            return
        }

        if (_state.value.phase == UpdateSheetPhase.DOWNLOADING ||
            _state.value.phase == UpdateSheetPhase.VERIFYING
        ) {
            return
        }

        downloadJob?.cancel()
        downloadJob = scope.launch {
            executeDownloadAndVerify(release, downloadUrl)
        }
    }

    fun cancelDownload() {
        activeDownloadCall?.cancel()
        activeDownloadCall = null
        downloadJob?.cancel()
        downloadJob = null

        val release = _state.value.availableRelease
        if (release != null) {
            runCatching { partFileFor(release).delete() }
        }
        _state.update {
            it.copy(
                phase = UpdateSheetPhase.AVAILABLE,
                downloadedBytes = 0L,
                totalBytes = release?.apkSizeBytes ?: 0L,
                speedBytesPerSec = 0L,
                errorTitle = null,
                errorCode = null,
                errorDetail = null,
                needsUnknownSourcesPermission = false
            )
        }
    }

    fun installDownloadedApk(context: Context): InstallLaunchResult {
        val path = _state.value.downloadedApkPath ?: return InstallLaunchResult.FILE_MISSING
        val apkFile = File(path)
        if (!apkFile.isFile || apkFile.length() <= 0L) {
            _state.update {
                it.copy(
                    phase = UpdateSheetPhase.AVAILABLE,
                    downloadedApkPath = null,
                    verifiedSha256 = null,
                    sha256MatchedExpected = false
                )
            }
            return InstallLaunchResult.FILE_MISSING
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            _state.update { it.copy(needsUnknownSourcesPermission = true) }
            val launchedSettings = runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            return if (launchedSettings) InstallLaunchResult.NEEDS_PERMISSION else InstallLaunchResult.FAILED
        }

        _state.update { it.copy(needsUnknownSourcesPermission = false) }
        return runCatching {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            InstallLaunchResult.LAUNCHED
        }.getOrDefault(InstallLaunchResult.FAILED)
    }

    /**
     * Called from MainActivity.onResume() so returning from Android's "Install unknown apps"
     * settings screen immediately continues the installation smoothly.
     */
    fun onHostResumed(context: Context) {
        val cur = _state.value
        if (!cur.needsUnknownSourcesPermission) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            context.packageManager.canRequestPackageInstalls()
        ) {
            _state.update { it.copy(needsUnknownSourcesPermission = false) }
            if (cur.phase == UpdateSheetPhase.READY_TO_INSTALL && !cur.downloadedApkPath.isNullOrBlank()) {
                installDownloadedApk(context)
            }
        }
    }

    private suspend fun runCheck(manual: Boolean): ManualCheckResult {
        if (_state.value.isChecking) {
            return ManualCheckResult.Failed("正在检查更新，请稍候")
        }

        _state.update { it.copy(isChecking = true, lastCheckError = null) }
        val includePre = _state.value.includePreRelease
        val preferredAbi = Build.SUPPORTED_ABIS.firstOrNull()?.takeIf { it.isNotBlank() } ?: "arm64-v8a"
        val endpoint = if (includePre) {
            "https://api.github.com/repos/$githubRepo/releases?per_page=15"
        } else {
            "https://api.github.com/repos/$githubRepo/releases/latest"
        }

        return try {
            val (code, body) = executeGetString(endpoint, timeoutSec = 15L)

            if (code == 404) {
                prefs.edit().putLong(KEY_LAST_AUTO_CHECK_MS, System.currentTimeMillis()).apply()
                _state.update {
                    it.copy(
                        isChecking = false,
                        hasCheckedOnce = true,
                        availableRelease = null,
                        lastCheckError = null
                    )
                }
                return ManualCheckResult.NoReleasePublished
            }

            if (code == 403 || code == 429) {
                val msg = "请求过于频繁，请稍后重试"
                _state.update {
                    it.copy(
                        isChecking = false,
                        hasCheckedOnce = true,
                        lastCheckError = if (manual) msg else null
                    )
                }
                return ManualCheckResult.Failed(msg)
            }

            if (code !in 200..299) {
                val msg = "服务响应异常 (HTTP $code)"
                _state.update {
                    it.copy(
                        isChecking = false,
                        hasCheckedOnce = true,
                        lastCheckError = if (manual) msg else null
                    )
                }
                return ManualCheckResult.Failed(msg)
            }

            prefs.edit().putLong(KEY_LAST_AUTO_CHECK_MS, System.currentTimeMillis()).apply()

            val release = if (includePre) {
                AppUpdateParser.parseLatestReleaseFromListJson(body, includePreRelease = true, preferredAbi = preferredAbi)
            } else {
                AppUpdateParser.parseLatestReleaseFromSingleJson(body, preferredAbi = preferredAbi)
            }

            if (release == null) {
                _state.update {
                    it.copy(
                        isChecking = false,
                        hasCheckedOnce = true,
                        availableRelease = null,
                        lastCheckError = null
                    )
                }
                return ManualCheckResult.NoReleasePublished
            }

            val hasNewer = AppUpdateParser.isRemoteNewer(currentVersionName, release.tagName)
            if (!hasNewer) {
                _state.update {
                    it.copy(
                        isChecking = false,
                        hasCheckedOnce = true,
                        availableRelease = null,
                        lastCheckError = null
                    )
                }
                return ManualCheckResult.UpToDate
            }

            val skipped = _state.value.skippedTag
            val shouldPopSheet = manual || release.tagName != skipped
            val existingSameRelease = _state.value.availableRelease?.tagName == release.tagName
            val existingPhase = if (existingSameRelease) _state.value.phase else UpdateSheetPhase.AVAILABLE

            _state.update { cur ->
                cur.copy(
                    isChecking = false,
                    hasCheckedOnce = true,
                    availableRelease = release,
                    lastCheckError = null,
                    showSheet = cur.showSheet || shouldPopSheet,
                    phase = existingPhase,
                    totalBytes = if (existingSameRelease && cur.totalBytes > 0L) cur.totalBytes else release.apkSizeBytes,
                    downloadedBytes = if (existingSameRelease) cur.downloadedBytes else 0L,
                    verifiedSha256 = if (existingSameRelease) cur.verifiedSha256 else null,
                    sha256MatchedExpected = if (existingSameRelease) cur.sha256MatchedExpected else false,
                    downloadedApkPath = if (existingSameRelease) cur.downloadedApkPath else null,
                    errorTitle = null,
                    errorCode = null,
                    errorDetail = null
                )
            }
            ManualCheckResult.UpdateAvailable(release)
        } catch (ce: CancellationException) {
            _state.update { it.copy(isChecking = false) }
            throw ce
        } catch (e: Exception) {
            val friendly = classifyNetworkError(e).first
            _state.update {
                it.copy(
                    isChecking = false,
                    hasCheckedOnce = true,
                    lastCheckError = if (manual) friendly else null
                )
            }
            ManualCheckResult.Failed(friendly)
        }
    }

    private suspend fun executeDownloadAndVerify(release: AppReleaseInfo, downloadUrl: String) {
        val dir = updatesDir()
        if (!dir.exists()) dir.mkdirs()

        val finalFile = finalFileFor(release)
        val partFile = partFileFor(release)

        try {
            // Fast path: reuse verified APK already cached on disk for the exact same tag
            if (finalFile.isFile && finalFile.length() > 0L &&
                (release.apkSizeBytes <= 0L || finalFile.length() == release.apkSizeBytes)
            ) {
                _state.update {
                    it.copy(
                        phase = UpdateSheetPhase.VERIFYING,
                        downloadedBytes = finalFile.length(),
                        totalBytes = finalFile.length(),
                        speedBytesPerSec = 0L,
                        errorTitle = null,
                        errorCode = null,
                        errorDetail = null
                    )
                }
                val localHash = computeFileSha256(finalFile)
                val expectedHash = resolveExpectedSha256(release)
                if (expectedHash == null || localHash.equals(expectedHash, ignoreCase = true)) {
                    _state.update {
                        it.copy(
                            phase = UpdateSheetPhase.READY_TO_INSTALL,
                            verifiedSha256 = localHash,
                            sha256MatchedExpected = expectedHash != null,
                            downloadedApkPath = finalFile.absolutePath,
                            showSheet = true
                        )
                    }
                    return
                } else {
                    finalFile.delete()
                }
            }

            // Clean up old versions so ~200MB APKs never accumulate in cache
            cleanupStaleFiles(dir, keepName = finalFile.name)
            if (partFile.exists()) partFile.delete()

            val requiredSpace = release.apkSizeBytes.coerceAtLeast(32L * 1024 * 1024) + (32L * 1024 * 1024)
            if (dir.usableSpace in 1 until requiredSpace) {
                _state.update {
                    it.copy(
                        phase = UpdateSheetPhase.FAILED,
                        errorTitle = "存储空间不足",
                        errorCode = "NO SPACE",
                        errorDetail = "请清理空间后重试或用浏览器"
                    )
                }
                return
            }

            _state.update {
                it.copy(
                    phase = UpdateSheetPhase.DOWNLOADING,
                    downloadedBytes = 0L,
                    totalBytes = release.apkSizeBytes,
                    speedBytesPerSec = 0L,
                    verifiedSha256 = null,
                    sha256MatchedExpected = false,
                    downloadedApkPath = null,
                    errorTitle = null,
                    errorCode = null,
                    errorDetail = null,
                    needsUnknownSourcesPermission = false
                )
            }

            val request = Request.Builder()
                .url(downloadUrl)
                .header("User-Agent", "PhoneBrowser-Android/$currentVersionName")
                .header("Accept", "application/octet-stream")
                .get()
                .build()

            val response = executeWithPreProxyFallback(
                request = request,
                readTimeoutSec = 60L,
                trackAsDownloadCall = true
            )
            response.use { resp ->
                if (!resp.isSuccessful) {
                    _state.update {
                        it.copy(
                            phase = UpdateSheetPhase.FAILED,
                            errorTitle = "下载失败，服务异常",
                            errorCode = "HTTP ${resp.code}",
                            errorDetail = "可重试下载或改用浏览器"
                        )
                    }
                    return
                }

                val body = resp.body ?: throw IOException("响应体为空")
                val contentLength = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes
                _state.update { it.copy(totalBytes = contentLength) }

                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                var windowBytes = 0L
                var windowStartMs = System.currentTimeMillis()
                var lastEmitMs = windowStartMs
                var smoothedSpeed = 0L

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            windowBytes += read

                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= 150L) {
                                val elapsedMs = (now - windowStartMs).coerceAtLeast(1L)
                                val instantSpeed = (windowBytes * 1000L) / elapsedMs
                                smoothedSpeed = if (smoothedSpeed == 0L) {
                                    instantSpeed
                                } else {
                                    (smoothedSpeed * 7L + instantSpeed * 3L) / 10L
                                }
                                if (elapsedMs >= 1000L) {
                                    windowBytes = 0L
                                    windowStartMs = now
                                }
                                lastEmitMs = now
                                _state.update {
                                    it.copy(
                                        downloadedBytes = downloaded,
                                        totalBytes = if (contentLength > 0L) contentLength else downloaded,
                                        speedBytesPerSec = smoothedSpeed
                                    )
                                }
                            }
                        }
                        output.flush()
                    }
                }

                if (contentLength > 0L && downloaded != contentLength) {
                    partFile.delete()
                    _state.update {
                        it.copy(
                            phase = UpdateSheetPhase.FAILED,
                            errorTitle = "安装包下载不完整",
                            errorCode = "INCOMPLETE",
                            errorDetail = "可重试下载或改用浏览器"
                        )
                    }
                    return
                }

                val computedSha256 = digest.digest().joinToString("") { "%02x".format(it) }
                _state.update {
                    it.copy(
                        phase = UpdateSheetPhase.VERIFYING,
                        downloadedBytes = downloaded,
                        totalBytes = if (contentLength > 0L) contentLength else downloaded,
                        speedBytesPerSec = 0L
                    )
                }

                val expectedSha256 = resolveExpectedSha256(release)
                if (expectedSha256 != null && !computedSha256.equals(expectedSha256, ignoreCase = true)) {
                    partFile.delete()
                    _state.update {
                        it.copy(
                            phase = UpdateSheetPhase.FAILED,
                            errorTitle = "安装包校验不通过",
                            errorCode = "SHA-256",
                            errorDetail = "文件可能受损，请重试下载"
                        )
                    }
                    return
                }

                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }

                _state.update {
                    it.copy(
                        phase = UpdateSheetPhase.READY_TO_INSTALL,
                        verifiedSha256 = computedSha256,
                        sha256MatchedExpected = expectedSha256 != null,
                        downloadedApkPath = finalFile.absolutePath,
                        showSheet = true,
                        errorTitle = null,
                        errorCode = null,
                        errorDetail = null
                    )
                }
            }
        } catch (ce: CancellationException) {
            runCatching { partFile.delete() }
            throw ce
        } catch (e: Exception) {
            runCatching { partFile.delete() }
            // Ignore errors caused by explicit user cancellation
            if (_state.value.phase == UpdateSheetPhase.AVAILABLE) return
            val (title, code) = classifyNetworkError(e)
            _state.update {
                it.copy(
                    phase = UpdateSheetPhase.FAILED,
                    speedBytesPerSec = 0L,
                    errorTitle = title,
                    errorCode = code,
                    errorDetail = "可重试下载或改用浏览器"
                )
            }
        } finally {
            activeDownloadCall = null
        }
    }

    private fun resolveExpectedSha256(release: AppReleaseInfo): String? {
        release.inlineSha256?.takeIf { it.length == 64 }?.let { return it }
        val sumsUrl = release.sha256SumsUrl ?: return null
        return runCatching {
            val (code, text) = executeGetString(sumsUrl, timeoutSec = 15L)
            if (code in 200..299) {
                AppUpdateParser.parseSha256ForFile(text, release.apkName)
            } else {
                null
            }
        }.getOrNull()
    }

    private fun executeGetString(url: String, timeoutSec: Long): Pair<Int, String> {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "PhoneBrowser-Android/$currentVersionName")
            .get()
            .build()

        executeWithPreProxyFallback(request, readTimeoutSec = timeoutSec).use { resp ->
            return resp.code to (resp.body?.string().orEmpty())
        }
    }

    /**
     * Routes through the user's configured Chained Pre-Proxy when enabled (critical for
     * reaching GitHub without global VPN), and falls back once to direct/system VPN if the
     * local pre-proxy port is unreachable.
     */
    private fun executeWithPreProxyFallback(
        request: Request,
        readTimeoutSec: Long,
        trackAsDownloadCall: Boolean = false
    ): Response {
        val preProxy = UpstreamDialer.globalPreProxy?.takeIf { it.isValid && !it.isDirect }
        if (preProxy != null) {
            try {
                val proxyClient = buildOkHttpClient(preProxy, readTimeoutSec)
                val call = proxyClient.newCall(request)
                if (trackAsDownloadCall) activeDownloadCall = call
                return call.execute()
            } catch (e: ConnectException) {
                // Local pre-proxy port not listening right now -> fall back to system network / VPN
            }
        }
        val directClient = buildOkHttpClient(preProxy = null, readTimeoutSec = readTimeoutSec)
        val call = directClient.newCall(request)
        if (trackAsDownloadCall) activeDownloadCall = call
        return call.execute()
    }

    private fun buildOkHttpClient(preProxy: ResolvedProxyEndpoint?, readTimeoutSec: Long): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSec, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)

        if (preProxy != null) {
            val addr = InetSocketAddress(preProxy.host, preProxy.port)
            when (preProxy.protocol) {
                ProxyProtocol.SOCKS5 -> {
                    builder.proxy(Proxy(Proxy.Type.SOCKS, addr))
                }
                ProxyProtocol.HTTP, ProxyProtocol.HTTPS -> {
                    builder.proxy(Proxy(Proxy.Type.HTTP, addr))
                    if (preProxy.username.isNotEmpty() || preProxy.password.isNotEmpty()) {
                        val cred = Credentials.basic(preProxy.username, preProxy.password)
                        builder.proxyAuthenticator { _, response ->
                            response.request.newBuilder()
                                .header("Proxy-Authorization", cred)
                                .build()
                        }
                    }
                }
            }
        }
        return builder.build()
    }

    private fun updatesDir(): File = File(appContext.cacheDir, "app_updates")

    private fun finalFileFor(release: AppReleaseInfo): File {
        val safeTag = release.tagName.replace(Regex("[^0-9A-Za-z._-]"), "_")
        return File(updatesDir(), "PhoneBrowser-$safeTag.apk")
    }

    private fun partFileFor(release: AppReleaseInfo): File {
        val safeTag = release.tagName.replace(Regex("[^0-9A-Za-z._-]"), "_")
        return File(updatesDir(), "PhoneBrowser-$safeTag.apk.part")
    }

    private fun cleanupStaleFiles(dir: File, keepName: String) {
        dir.listFiles()?.forEach { f ->
            if (f.name != keepName) {
                runCatching { f.delete() }
            }
        }
    }

    private fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(32 * 1024)
            while (true) {
                val n = fis.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun classifyNetworkError(e: Exception): Pair<String, String> = when (e) {
        is SocketTimeoutException -> "下载中断，网络超时" to "TIMEOUT"
        is UnknownHostException -> "无法连接更新服务器" to "DNS ERR"
        is ConnectException -> "网络连接被拒绝" to "CONN ERR"
        else -> "网络请求中断" to "NET ERR"
    }

    companion object {
        private const val PREFS_NAME = "pb_app_update_prefs"
        private const val KEY_AUTO_CHECK = "auto_check_enabled"
        private const val KEY_INCLUDE_PRERELEASE = "include_prerelease"
        private const val KEY_SKIPPED_TAG = "skipped_tag"
        private const val KEY_LAST_AUTO_CHECK_MS = "last_auto_check_ms"
        private const val AUTO_CHECK_COOLDOWN_MS = 6L * 60 * 60 * 1000 // 6 hours
    }
}
