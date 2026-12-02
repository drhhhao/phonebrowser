package com.phonebrowser.app.browser

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.view.WindowManager
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.ProxyBindingMode
import com.phonebrowser.app.data.model.RoxyUtils
import com.phonebrowser.app.data.storage.ProfileBrowserDataStore
import com.phonebrowser.app.data.storage.ProfileRepository
import com.phonebrowser.app.proxy.ProxyEngineService
import com.phonebrowser.app.proxy.ProxyManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

data class BrowserSlotState(
    val slotIndex: Int,
    val profileId: String? = null,
    val profileName: String? = null,
    val localPort: Int = -1
)

/**
 * Manages the isolated GeckoView browser process (:browser0).
 *
 * GeckoView bundles a single shared `:gpu` child service per Android UID; running two
 * GeckoRuntimes concurrently causes `:gpu` service contention and Binder exhaustion.
 * Therefore we enforce a rock-solid single-active-runtime model with automatic 1-tap
 * graceful handoff: launching Profile B while Profile A is open cleanly shuts down A's
 * isolated `:browser0` process (preserving A's on-disk `--profile` dir & cookies) and
 * immediately boots B in a fresh `:browser0` process with B's own `--profile`, TZ,
 * locale, fingerprint seed, and local SOCKS5 proxy port.
 */
class BrowserSlotManager(
    private val appContext: Context,
    private val repository: ProfileRepository,
    private val proxyManager: ProxyManager
) {
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }
    private val launchMutex = Mutex()
    private val launchSeq = AtomicLong(0L)

    private val _slots = MutableStateFlow(listOf(BrowserSlotState(0)))
    val slots: StateFlow<List<BrowserSlotState>> = _slots.asStateFlow()

    init {
        proxyManager.onSlotReleased = { profileId, slotIndex ->
            releaseSlot(profileId, slotIndex)
        }
    }

    fun getRunningSlotForProfile(profileId: String): Int? =
        _slots.value.find { it.profileId == profileId }?.slotIndex

    @Synchronized
    fun releaseSlot(profileId: String, slotIndex: Int) {
        if (profileId.isBlank()) return
        // Only clear slot if it still belongs to this exact profileId (prevents delayed close
        // callback from an old profile wiping out a newly launched profile's live slot state!)
        _slots.value = _slots.value.map { slot ->
            if (slot.profileId == profileId) {
                BrowserSlotState(slot.slotIndex)
            } else slot
        }
    }

    private fun findBrowser0Pid(): Int? {
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return null
        val target = "${appContext.packageName}:browser0"
        return am.runningAppProcesses?.firstOrNull { it.processName == target }?.pid
    }

    private fun isBrowser0ProcessAlive(): Boolean = findBrowser0Pid() != null

    /**
     * Launches (or brings to front) an isolated GeckoView process for [profile].
     * Serialized via [launchMutex] so rapid multi-taps can never race or leak tunnels.
     */
    suspend fun launchProfile(
        callerContext: Context,
        profile: BrowserProfile,
        overrideUrl: String? = null
    ): Result<Int> {
        val mySeq = launchSeq.incrementAndGet()
        return launchMutex.withLock {
            runCatching {
                // If a newer launch request arrived while queued on launchMutex, supersede cleanly
                if (launchSeq.get() != mySeq) return@runCatching -1

                // If this exact profile is already running and alive, just bring it to front
                val existingSlot = getRunningSlotForProfile(profile.id)
                if (existingSlot != null && isBrowser0ProcessAlive()) {
                    val intent = Intent(callerContext, BrowserSlot0Activity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                        if (!overrideUrl.isNullOrBlank()) {
                            putExtra(BrowserActivity.EXTRA_NAVIGATE_URL, overrideUrl)
                        }
                    }
                    callerContext.startActivity(intent)
                    return@runCatching 0
                }

                // If a different profile is currently running in :browser0, gracefully shut it down first
                val currentOccupied = _slots.value.firstOrNull { it.profileId != null }
                if (currentOccupied != null || isBrowser0ProcessAlive()) {
                    proxyManager.stopAllTunnelsExcept(profile.id)
                    val closeIntent = Intent(BrowserActivity.ACTION_CLOSE_SLOT).apply {
                        setPackage(appContext.packageName)
                    }
                    appContext.sendBroadcast(closeIntent)
                    // Wait up to 5.0s for :browser0 to flush tabs, sync cookies, and cleanly shut down GeckoRuntime
                    repeat(50) {
                        if (!isBrowser0ProcessAlive()) return@repeat
                        delay(100)
                    }
                    // Safety net: if a frozen webpage prevented :browser0 from exiting, terminate only :browser0
                    findBrowser0Pid()?.let { stuckPid ->
                        runCatching { Process.killProcess(stuckPid) }
                        repeat(10) {
                            if (!isBrowser0ProcessAlive()) return@repeat
                            delay(80)
                        }
                    }
                    currentOccupied?.profileId?.let { releaseSlot(it, 0) }
                }

                if (launchSeq.get() != mySeq) return@runCatching -1

                val controlPort = proxyManager.ensureControlServerStarted()
                ProxyEngineService.ensureStarted(appContext)

                val previousExitIp = profile.proxyBinding.lastExitIp
                val prefs = profile.preferences
                val workingProfile = if (prefs.randomFingerprintOnLaunch) {
                    val randomized = profile.copy(
                        fingerprint = profile.fingerprint.copy(
                            seed = Random.nextLong(100_000_000L, Long.MAX_VALUE / 2)
                        )
                    )
                    repository.saveProfile(randomized)
                    randomized
                } else {
                    profile
                }

                val profileDir = repository.getProfileGeckoDir(workingProfile.id)
                val profileDataStore = ProfileBrowserDataStore(appContext.filesDir, workingProfile.id)
                applyStartupCleanup(profileDir, profileDataStore, prefs)

                val (localPort, exitIp) = proxyManager.prepareProfileTunnel(workingProfile, 0)
                // If user tapped another profile during a slow residential proxy check, abort cleanly
                if (launchSeq.get() != mySeq) {
                    proxyManager.stopTunnel(workingProfile.id)
                    return@runCatching -1
                }

                // RoxyBrowser startup security guards (network error / IP change / region change)
                if (prefs.stopOpenOnNetworkError &&
                    workingProfile.proxyBinding.mode != ProxyBindingMode.DIRECT &&
                    (exitIp == null || !exitIp.isSuccess)
                ) {
                    proxyManager.stopTunnel(workingProfile.id)
                    error("网络异常已阻止打开：${exitIp?.error ?: "代理不可达"}")
                }
                if (prefs.stopOpenOnIpChange &&
                    previousExitIp?.isSuccess == true &&
                    exitIp?.isSuccess == true &&
                    previousExitIp.ip != exitIp.ip
                ) {
                    proxyManager.stopTunnel(workingProfile.id)
                    error("IP 变化已阻止打开：${previousExitIp.ip} → ${exitIp.ip}")
                }
                if (prefs.stopOpenOnRegionChange &&
                    previousExitIp?.isSuccess == true &&
                    exitIp?.isSuccess == true &&
                    previousExitIp.countryCode.isNotBlank() &&
                    exitIp.countryCode.isNotBlank() &&
                    !previousExitIp.countryCode.equals(exitIp.countryCode, ignoreCase = true)
                ) {
                    proxyManager.stopTunnel(workingProfile.id)
                    error("地区变化已阻止打开：${previousExitIp.countryCode} → ${exitIp.countryCode}")
                }

                val refreshedProfile = repository.getProfile(workingProfile.id) ?: workingProfile
                val payload = proxyManager.buildRuntimePayload(refreshedProfile, exitIp, localPort)
                val configFile = GeckoConfigBuilder.writeConfigFile(
                    filesDir = appContext.filesDir,
                    profile = refreshedProfile,
                    payload = payload,
                    profileDir = profileDir,
                    physicalWidthPx = resolveHostPhysicalWidthPx()
                )

                repository.markProfileOpened(refreshedProfile.id)

                _slots.value = listOf(
                    BrowserSlotState(
                        slotIndex = 0,
                        profileId = refreshedProfile.id,
                        profileName = refreshedProfile.name,
                        localPort = localPort
                    )
                )

                val normalizedCookies = if (!prefs.clearCookieOnLaunch && refreshedProfile.savedCookiesJson.isNotBlank()) {
                    val parsed = RoxyUtils.detectAndNormalizeCookies(
                        refreshedProfile.savedCookiesJson,
                        refreshedProfile.platformLoginUrl.ifBlank { refreshedProfile.startUrl }
                    )
                    if (parsed.count > 0) parsed.normalizedJson else refreshedProfile.savedCookiesJson
                } else ""
                val startupCookiesToImport = if (
                    profileDataStore.shouldImportCookiesOnLaunch(
                        normalizedCookiesJson = normalizedCookies,
                        clearCookieOnLaunch = prefs.clearCookieOnLaunch,
                        geckoProfileDir = profileDir
                    )
                ) normalizedCookies else ""

                val intent = Intent(callerContext, BrowserSlot0Activity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    putExtra(BrowserActivity.EXTRA_SLOT_INDEX, 0)
                    putExtra(BrowserActivity.EXTRA_PROFILE_ID, refreshedProfile.id)
                    putExtra(BrowserActivity.EXTRA_PROFILE_NAME, refreshedProfile.name)
                    putExtra(BrowserActivity.EXTRA_PROFILE_COLOR, refreshedProfile.colorHex)
                    putExtra(BrowserActivity.EXTRA_START_URL, overrideUrl?.takeIf { it.isNotBlank() } ?: refreshedProfile.startUrl)
                    putExtra(BrowserActivity.EXTRA_OVERRIDE_URL, overrideUrl?.trim().orEmpty())
                    putStringArrayListExtra(
                        BrowserActivity.EXTRA_EXTRA_URLS,
                        ArrayList(
                            if (overrideUrl.isNullOrBlank()) refreshedProfile.extraOpenUrls.filter { it.isNotBlank() }
                            else emptyList()
                        )
                    )
                    putExtra(BrowserActivity.EXTRA_SEARCH_ENGINE, refreshedProfile.searchEngine.name)
                    putExtra(BrowserActivity.EXTRA_SHOW_WINDOW_NAME, refreshedProfile.preferences.showWindowNameInBar)
                    putExtra(BrowserActivity.EXTRA_CONFIG_YAML_PATH, configFile.absolutePath)
                    putExtra(BrowserActivity.EXTRA_PROFILE_DIR_PATH, profileDir.absolutePath)
                    putExtra(BrowserActivity.EXTRA_PAYLOAD_JSON, json.encodeToString(payload))
                    putExtra(BrowserActivity.EXTRA_SAVED_COOKIES_JSON, startupCookiesToImport)
                    putExtra(BrowserActivity.EXTRA_CUSTOM_BOOKMARKS_JSON, json.encodeToString(refreshedProfile.customBookmarks))
                    putExtra(BrowserActivity.EXTRA_GLOBAL_BOOKMARKS_JSON, json.encodeToString(repository.globalBookmarks.value))
                    putExtra(BrowserActivity.EXTRA_ACCOUNT_LOGIN_URL, refreshedProfile.platformLoginUrl)
                    putExtra(BrowserActivity.EXTRA_ACCOUNT_USERNAME, refreshedProfile.accountUsername)
                    putExtra(BrowserActivity.EXTRA_ACCOUNT_PASSWORD, refreshedProfile.accountPassword)
                    putExtra(BrowserActivity.EXTRA_ACCOUNT_TOTP_SECRET, refreshedProfile.totpSecret)
                    putExtra(BrowserActivity.EXTRA_CONTROL_PORT, controlPort)
                    putExtra(BrowserActivity.EXTRA_CONTROL_TOKEN, proxyManager.controlToken)
                    putExtra(BrowserActivity.EXTRA_EXIT_IP, exitIp?.ip.orEmpty())
                    putExtra(BrowserActivity.EXTRA_EXIT_COUNTRY, exitIp?.countryCode.orEmpty())
                    putExtra(BrowserActivity.EXTRA_EXIT_CITY, exitIp?.city.orEmpty())
                    putExtra(BrowserActivity.EXTRA_EXIT_LATENCY, exitIp?.latencyMs ?: -1L)
                    putExtra(BrowserActivity.EXTRA_PROXY_MODE, refreshedProfile.proxyBinding.mode.label)
                }
                callerContext.startActivity(intent)
                0
            }
        }
    }

    private fun resolveHostPhysicalWidthPx(): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val wm = appContext.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            val bounds = wm?.maximumWindowMetrics?.bounds
            if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
                return minOf(bounds.width(), bounds.height())
            }
        }
        val dm = appContext.resources.displayMetrics
        val shortEdge = minOf(dm.widthPixels, dm.heightPixels)
        return if (shortEdge > 0) shortEdge else GeckoConfigBuilder.DEFAULT_PHYSICAL_WIDTH_PX
    }

    private fun applyStartupCleanup(
        profileDir: File,
        profileDataStore: ProfileBrowserDataStore,
        prefs: com.phonebrowser.app.data.model.WindowPreferences
    ) {
        if (prefs.clearCookieOnLaunch) {
            profileDataStore.clearCookieSyncState()
        }
        if (!profileDir.exists()) return
        if (prefs.clearCacheOnLaunch) {
            File(profileDir, "cache2").deleteRecursively()
            File(profileDir, "startupCache").deleteRecursively()
        }
        if (prefs.clearCookieOnLaunch) {
            listOf("cookies.sqlite", "cookies.sqlite-wal", "cookies.sqlite-shm").forEach {
                File(profileDir, it).delete()
            }
        }
        if (prefs.clearLocalStorageOnLaunch) {
            File(profileDir, "storage").deleteRecursively()
            listOf("webappsstore.sqlite", "webappsstore.sqlite-wal", "webappsstore.sqlite-shm").forEach {
                File(profileDir, it).delete()
            }
        }
    }
}
