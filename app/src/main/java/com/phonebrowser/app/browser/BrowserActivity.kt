package com.phonebrowser.app.browser

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.LocaleList
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.system.Os
import android.util.Log
import android.view.View
import android.widget.Toast
import java.util.Locale
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.phonebrowser.app.BuildConfig
import com.phonebrowser.app.data.model.BookmarkItem
import com.phonebrowser.app.data.model.BrowserHistoryEntry
import com.phonebrowser.app.data.model.ContainerListResponse
import com.phonebrowser.app.data.model.ControlActionResponse
import com.phonebrowser.app.data.model.DeviceTemplates
import com.phonebrowser.app.data.model.GeoSpoofMode
import com.phonebrowser.app.data.model.RuntimePayloadForExtension
import com.phonebrowser.app.data.model.SavedLoginEntry
import com.phonebrowser.app.data.model.SavedTabRecord
import com.phonebrowser.app.data.model.SearchEngine
import com.phonebrowser.app.data.storage.ProfileBrowserDataStore
import com.phonebrowser.app.data.storage.ProfileFaviconCache
import com.phonebrowser.app.proxy.ControlStatusResponse
import com.phonebrowser.app.ui.components.AtelierMotion
import com.phonebrowser.app.ui.components.BookmarkManagerSheet
import com.phonebrowser.app.ui.components.BrowserHistorySheet
import com.phonebrowser.app.ui.components.BrowserPasswordsSheet
import com.phonebrowser.app.ui.components.CompactTextField
import com.phonebrowser.app.ui.components.ContainerSwitcherSheet
import com.phonebrowser.app.ui.components.CountryFlagBadge
import com.phonebrowser.app.ui.components.CrosshairFrame
import com.phonebrowser.app.ui.components.DiamondDot
import com.phonebrowser.app.ui.components.InsetDivider
import com.phonebrowser.app.ui.components.LiquidGlassSurface
import com.phonebrowser.app.ui.components.SearchEngineMicroIcon
import com.phonebrowser.app.ui.components.SiteBrandIcon
import com.phonebrowser.app.ui.components.SwissCard
import com.phonebrowser.app.ui.components.VertexPrimaryButton
import com.phonebrowser.app.ui.components.VertexSecondaryButton
import com.phonebrowser.app.ui.components.builtInBrandDrawableRes
import com.phonebrowser.app.ui.components.countryCodeToFlagEmoji
import com.phonebrowser.app.ui.components.springClickable
import com.phonebrowser.app.ui.theme.Alabaster
import com.phonebrowser.app.ui.theme.AppIcons
import com.phonebrowser.app.ui.theme.AtelierMonoFamily
import com.phonebrowser.app.ui.theme.AtelierSerifFamily
import com.phonebrowser.app.ui.theme.DiamondAmber
import com.phonebrowser.app.ui.theme.DiamondEmerald
import com.phonebrowser.app.ui.theme.DiamondEmeraldSoft
import com.phonebrowser.app.ui.theme.DiamondEmeraldText
import com.phonebrowser.app.ui.theme.DiamondRose
import com.phonebrowser.app.ui.theme.DiamondRoseBorder
import com.phonebrowser.app.ui.theme.DiamondRoseSoft
import com.phonebrowser.app.ui.theme.DiamondViolet
import com.phonebrowser.app.ui.theme.InkPrimary
import com.phonebrowser.app.ui.theme.InkSecondary
import com.phonebrowser.app.ui.theme.InkTertiary
import com.phonebrowser.app.ui.theme.LiquidGlass
import com.phonebrowser.app.ui.theme.LiquidGlassBorder
import com.phonebrowser.app.ui.theme.LiquidGlassMid
import com.phonebrowser.app.ui.theme.LiquidGlassStrong
import com.phonebrowser.app.ui.theme.PaperWhite
import com.phonebrowser.app.ui.theme.PhoneBrowserTheme
import com.phonebrowser.app.ui.theme.SwissLine
import com.phonebrowser.app.ui.theme.SwissLineSoft
import com.phonebrowser.app.ui.theme.VertexSky
import com.phonebrowser.app.ui.theme.VertexSkySoft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.Autocomplete
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.MediaSession
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebRequestError
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

data class BrowserTabItem(
    val id: String = UUID.randomUUID().toString(),
    val session: GeckoSession,
    val title: String = "新标签页",
    val url: String = "",
    val isStartPage: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val sessionStateJson: String = "",
    val isPendingLazyRestore: Boolean = false
)

private data class PendingPermissionPrompt(
    val host: String,
    val title: String,
    val message: String,
    val result: GeckoResult<Int>
)

private data class PendingExternalAppPrompt(
    val request: ExternalAppLaunchRequest,
    val session: GeckoSession
)

private data class PendingLoginSavePrompt(
    val request: GeckoSession.PromptDelegate.AutocompleteRequest<Autocomplete.LoginSaveOption>,
    val option: Autocomplete.LoginSaveOption,
    val result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>
)

private data class PendingLoginSelectPrompt(
    val tabId: String,
    val originKey: String,
    val request: GeckoSession.PromptDelegate.AutocompleteRequest<Autocomplete.LoginSelectOption>,
    val result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>
)

open class BrowserActivity : ComponentActivity() {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val controlHttp = OkHttpClient.Builder()
        .proxy(java.net.Proxy.NO_PROXY)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private var geckoRuntime: GeckoRuntime? = null
    private var geckoViewRef: GeckoView? = null
    private var nativeExtPort: WebExtension.Port? = null

    private var slotIndex: Int = 0
    private var profileId: String = ""
    private var profileName: String = "环境"
    private var profileColor: Long = 0xFF2563EB
    private var controlPort: Int = -1
    private var controlToken: String = ""
    private var launchSeq: Long = -1L
    private var proxyModeLabel: String = "直连"
    private var initialSavedCookies: String = ""
    private var initialStartUrl: String = "https://browserleaks.com/ip"
    private var launchOverrideUrl: String = ""
    private var initialExtraUrls: List<String> = emptyList()
    private var activeSearchEngine: SearchEngine = SearchEngine.GOOGLE
    private var showWindowNameInBar: Boolean = true
    private var isWorkspaceResume: Boolean = false
    private var profileDirPath: String = ""
    private var accountLoginUrl: String = ""
    private var accountUsername: String = ""
    private var accountPassword: String = ""
    private var accountTotpSecret: String = ""
    private lateinit var dataStore: ProfileBrowserDataStore
    private lateinit var faviconCache: ProfileFaviconCache
    private lateinit var cookieSyncCoordinator: BrowserCookieSyncCoordinator

    private val tabs = mutableStateListOf<BrowserTabItem>()
    private val historyEntries = mutableStateListOf<BrowserHistoryEntry>()
    private val visitedUrlSet = HashSet<String>()
    private val profileBookmarks = mutableStateListOf<BookmarkItem>()
    private val globalBookmarks = mutableStateListOf<BookmarkItem>()
    private val savedLogins = mutableStateListOf<SavedLoginEntry>()
    private val faviconBitmaps = mutableStateMapOf<String, ImageBitmap>()
    private val requestedFaviconHosts = HashSet<String>()
    private var loggedInSiteKeys by mutableStateOf<Set<String>>(emptySet())
    private var latestCookieMetas: List<CookieMeta> = emptyList()
    private var activeTabIndex by mutableIntStateOf(0)
    private var currentPayload by mutableStateOf<RuntimePayloadForExtension?>(null)
    private var liveStatus by mutableStateOf<ControlStatusResponse?>(null)
    private var workspaceCount by mutableIntStateOf(1)
    private var resumeTick by mutableIntStateOf(0)
    private var isEngineReady by mutableStateOf(false)
    private var extensionApplied by mutableStateOf(false)
    private var extensionInitFailed by mutableStateOf(false)
    private var extensionInitError by mutableStateOf<String?>(null)
    private var isShuttingDownOverlay by mutableStateOf(false)
    private var cookieDialogText by mutableStateOf("")
    private var cookieStatusMsg by mutableStateOf<String?>(null)
    private var pendingPermissionPrompt by mutableStateOf<PendingPermissionPrompt?>(null)
    private var pendingExternalAppPrompt by mutableStateOf<PendingExternalAppPrompt?>(null)
    private var pendingLoginSavePrompt by mutableStateOf<PendingLoginSavePrompt?>(null)
    private var pendingLoginSelectPrompt by mutableStateOf<PendingLoginSelectPrompt?>(null)
    private val dismissedLoginSelectKeys = HashSet<String>()
    private var isBottomBarCollapsed by mutableStateOf(false)
    private var lastScrollY: Int = 0
    private var pendingStartUrlLoaded = false
    private var initialTabsReady = false
    private var pendingNavigationUrl: String? = null
    private var shuttingDown = false
    private val geckoShutdownStarted = AtomicBoolean(false)
    private val exitFinalized = AtomicBoolean(false)
    private val slotCloseNotifier = BrowserSlotCloseNotifier()
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var extensionGuardRunnable: Runnable? = null
    private var extensionRetryRunnable: Runnable? = null
    private var persistTabsRunnable: Runnable? = null
    private var proceedShutdownRunnable: Runnable? = null
    private var shutdownFallbackRunnable: Runnable? = null
    private var pendingExitCookieSyncRequestId: String? = null
    private var pendingExitCookieSyncCallback: ((String?) -> Unit)? = null
    private var exitCookieSyncTimeoutRunnable: Runnable? = null
    private var startupCookieImportFallbackRunnable: Runnable? = null
    private var cookieSummaryRefreshRunnable: Runnable? = null
    private val switchStateTracker = BrowserSwitchStateTracker(clockMs = SystemClock::elapsedRealtime)
    private var switchCookieExportTimeoutRunnable: Runnable? = null
    private var pendingSwitchCookieJoinCallback: ((savedToMain: Boolean) -> Unit)? = null
    private var switchCookieJoinTimeoutRunnable: Runnable? = null
    private val lifecycleController = BrowserSessionLifecycleController()
    private var backgroundDeactivateRunnable: Runnable? = null
    private var faviconsTrimmed = false

    private val keepTabsOnClose: Boolean get() = currentPayload?.preferences?.keepTabsOnClose ?: true
    private val saveHistoryEnabled: Boolean get() = currentPayload?.preferences?.saveHistory ?: true
    private val enableBookmarks: Boolean get() = currentPayload?.preferences?.enableBookmarks ?: false
    private val forbidSavePassword: Boolean get() = currentPayload?.preferences?.forbidSavePassword ?: true

    private val closeSlotReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_CLOSE_SLOT) {
                val targetProfileId = intent.getStringExtra(EXTRA_TARGET_PROFILE_ID).orEmpty()
                if (targetProfileId.isNotBlank() && profileId.isNotBlank() && targetProfileId != profileId) {
                    return
                }
                val preserveTabs = intent.getBooleanExtra(EXTRA_KEEP_TABS_FOR_SUSPEND, false)
                shutdownProfileProcess(forcePreserveTabs = preserveTabs)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0, 0xFFFAFAFA.toInt())
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0, 0xFFFAFAFA.toInt())
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT
            )
        )
        // Disable host Android/OEM Autofill Framework on :browser0 so credentials stay
        // strictly isolated inside each profile's GeckoView Autocomplete.StorageDelegate.
        window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS

        slotIndex = intent.getIntExtra(EXTRA_SLOT_INDEX, 0)
        profileId = intent.getStringExtra(EXTRA_PROFILE_ID).orEmpty()
        profileName = intent.getStringExtra(EXTRA_PROFILE_NAME).orEmpty().ifBlank { "环境" }
        profileColor = intent.getLongExtra(EXTRA_PROFILE_COLOR, 0xFF2563EB)
        initialStartUrl = intent.getStringExtra(EXTRA_START_URL).orEmpty().ifBlank { "https://browserleaks.com/ip" }
        launchOverrideUrl = intent.getStringExtra(EXTRA_OVERRIDE_URL).orEmpty()
        initialExtraUrls = intent.getStringArrayListExtra(EXTRA_EXTRA_URLS)?.filter { it.isNotBlank() }.orEmpty()
        activeSearchEngine = runCatching {
            SearchEngine.valueOf(intent.getStringExtra(EXTRA_SEARCH_ENGINE).orEmpty())
        }.getOrDefault(SearchEngine.GOOGLE)
        showWindowNameInBar = intent.getBooleanExtra(EXTRA_SHOW_WINDOW_NAME, true)
        isWorkspaceResume = intent.getBooleanExtra(EXTRA_IS_WORKSPACE_RESUME, false)
        workspaceCount = intent.getIntExtra(EXTRA_WORKSPACE_COUNT, 1).coerceAtLeast(1)
        val configYamlPath = intent.getStringExtra(EXTRA_CONFIG_YAML_PATH).orEmpty()
        profileDirPath = intent.getStringExtra(EXTRA_PROFILE_DIR_PATH).orEmpty()
        val payloadJsonStr = intent.getStringExtra(EXTRA_PAYLOAD_JSON).orEmpty()
        initialSavedCookies = intent.getStringExtra(EXTRA_SAVED_COOKIES_JSON).orEmpty()
        val customBookmarksJson = intent.getStringExtra(EXTRA_CUSTOM_BOOKMARKS_JSON).orEmpty()
        val globalBookmarksJson = intent.getStringExtra(EXTRA_GLOBAL_BOOKMARKS_JSON).orEmpty()
        accountLoginUrl = intent.getStringExtra(EXTRA_ACCOUNT_LOGIN_URL).orEmpty()
        accountUsername = intent.getStringExtra(EXTRA_ACCOUNT_USERNAME).orEmpty()
        accountPassword = intent.getStringExtra(EXTRA_ACCOUNT_PASSWORD).orEmpty()
        accountTotpSecret = intent.getStringExtra(EXTRA_ACCOUNT_TOTP_SECRET).orEmpty()
        controlPort = intent.getIntExtra(EXTRA_CONTROL_PORT, -1)
        controlToken = intent.getStringExtra(EXTRA_CONTROL_TOKEN).orEmpty()
        launchSeq = intent.getLongExtra(EXTRA_LAUNCH_SEQ, -1L)
        proxyModeLabel = intent.getStringExtra(EXTRA_PROXY_MODE).orEmpty()

        dataStore = ProfileBrowserDataStore(filesDir, profileId)
        faviconCache = ProfileFaviconCache(filesDir, profileId)
        cookieSyncCoordinator = BrowserCookieSyncCoordinator(initialSavedCookies)
        val loadedHistory = dataStore.loadHistory()
        historyEntries.clear()
        historyEntries.addAll(loadedHistory)
        visitedUrlSet.clear()
        loadedHistory.forEach { visitedUrlSet.add(it.url) }

        savedLogins.clear()
        savedLogins.addAll(dataStore.loadLogins())

        profileBookmarks.clear()
        if (customBookmarksJson.isNotBlank()) {
            runCatching { json.decodeFromString<List<BookmarkItem>>(customBookmarksJson) }
                .onSuccess { profileBookmarks.addAll(ProfileBrowserDataStore.mergeBookmarks(it, emptyList())) }
        }
        globalBookmarks.clear()
        if (globalBookmarksJson.isNotBlank()) {
            runCatching { json.decodeFromString<List<BookmarkItem>>(globalBookmarksJson) }
                .onSuccess { globalBookmarks.addAll(ProfileBrowserDataStore.mergeBookmarks(it, emptyList())) }
        }
        preloadCachedFaviconsAsync()

        val initialExitIp = intent.getStringExtra(EXTRA_EXIT_IP).orEmpty()
        val initialCountry = intent.getStringExtra(EXTRA_EXIT_COUNTRY).orEmpty()
        val initialCity = intent.getStringExtra(EXTRA_EXIT_CITY).orEmpty()
        val initialLatency = intent.getLongExtra(EXTRA_EXIT_LATENCY, -1L)

        runCatching {
            currentPayload = json.decodeFromString<RuntimePayloadForExtension>(payloadJsonStr)
        }
        liveStatus = ControlStatusResponse(
            ok = true,
            profileId = profileId,
            localPort = currentPayload?.localProxyPort ?: -1,
            exitIp = initialExitIp,
            countryCode = initialCountry,
            city = initialCity,
            timezone = currentPayload?.effectiveTimezone.orEmpty(),
            latencyMs = initialLatency,
            workspaceCount = workspaceCount
        )

        @Suppress("DEPRECATION")
        setTaskDescription(ActivityManager.TaskDescription("PB · $profileName"))

        currentPayload?.effectiveTimezone?.takeIf { it.isNotBlank() }?.let { tz ->
            runCatching { Os.setenv("TZ", tz, true) }
        }

        // Isolate JVM & Android LocaleList inside :browser0 BEFORE GeckoRuntime starts
        // so the host phone's system locale (e.g. zh-Hans-CN) NEVER leaks into navigator.languages
        // or SpiderMonkey Intl (Gecko LocaleService checks OSPreferences via LocaleList.getDefault()
        // even with intl.regional_prefs.use_os_locales=false whenever LanguagesMatch(appLocale, osLocale)
        // is true — keeping full regional tags like "tr-TR,tr,en-US" makes both navigator.language and
        // Intl resolve "tr-TR" identically to authentic Android Firefox / Fenix).
        val orderedProcessLocales = resolveOrderedProcessLocales()
        if (orderedProcessLocales.isNotEmpty()) {
            runCatching {
                GeckoConfigBuilder.writeActiveLocalesFile(filesDir, orderedProcessLocales)
                val primary = Locale.forLanguageTag(orderedProcessLocales.first())
                Locale.setDefault(primary)
                val list = LocaleList.forLanguageTags(orderedProcessLocales.joinToString(","))
                LocaleList.setDefault(list)
                val cfg = resources.configuration
                cfg.setLocales(list)
                @Suppress("DEPRECATION")
                resources.updateConfiguration(cfg, resources.displayMetrics)
                val appRes = applicationContext.resources
                if (appRes !== resources) {
                    val appCfg = appRes.configuration
                    appCfg.setLocales(list)
                    @Suppress("DEPRECATION")
                    appRes.updateConfiguration(appCfg, appRes.displayMetrics)
                }
            }
        }

        ContextCompat.registerReceiver(
            this,
            closeSlotReceiver,
            IntentFilter(ACTION_CLOSE_SLOT),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        initGeckoRuntime(configYamlPath)

        setContent {
            PhoneBrowserTheme {
                BrowserScreenContent()
            }
        }
    }

    private fun resolveOrderedProcessLocales(): List<String> {
        val effLangs = currentPayload?.effectiveLanguages?.filter { it.isNotBlank() }.orEmpty()
        val displayLang = currentPayload?.effectiveDisplayLanguage?.takeIf { it.isNotBlank() }.orEmpty()
        if (effLangs.isEmpty() && displayLang.isEmpty()) return emptyList()
        return GeckoConfigBuilder.alignLanguagesToGeckoLocales(effLangs, displayLang)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val navUrl = intent.getStringExtra(EXTRA_NAVIGATE_URL)
        if (!navUrl.isNullOrBlank()) {
            if (extensionApplied && initialTabsReady) {
                loadUrlInActiveTab(navUrl)
            } else {
                pendingNavigationUrl = navUrl
            }
        }
    }

    private fun initGeckoRuntime(configYamlPath: String) {
        val builder = GeckoRuntimeSettings.Builder()
            .consoleOutput(BuildConfig.DEBUG)
            .javaScriptEnabled(true)
            .automaticFontSizeAdjustment(false)
            .remoteDebuggingEnabled(false)
            .extensionsProcessEnabled(false)
            .loginAutofillEnabled(!forbidSavePassword)

        val orderedLocales = resolveOrderedProcessLocales()
        if (orderedLocales.isNotEmpty()) {
            builder.locales(orderedLocales.toTypedArray())
        }

        if (configYamlPath.isNotBlank()) {
            builder.configFilePath(configYamlPath)
        }

        val runtime = GeckoRuntime.create(applicationContext, builder.build())
        runtime.delegate = GeckoRuntime.Delegate {
            // Invoked on UI thread AFTER Gecko completes XPCOM profile-before-change &
            // flushes cookies.sqlite, LocalStorage, IndexedDB, and QuotaManager to disk.
            finalizeProcessExitAfterGeckoShutdown()
        }
        runtime.autocompleteStorageDelegate = object : Autocomplete.StorageDelegate {
            override fun onLoginFetch(domain: String): GeckoResult<Array<Autocomplete.LoginEntry>> {
                if (forbidSavePassword) {
                    return GeckoResult.fromValue(emptyArray())
                }
                val result = GeckoResult<Array<Autocomplete.LoginEntry>>()
                ioExecutor.execute {
                    val matched = dataStore.findMatchingLogins(
                        requestedDomain = domain,
                        profileLoginUrl = accountLoginUrl,
                        profileUsername = accountUsername,
                        profilePassword = accountPassword
                    )
                    result.complete(matched.map(::toGeckoLoginEntry).toTypedArray())
                }
                return result
            }

            override fun onLoginFetch(): GeckoResult<Array<Autocomplete.LoginEntry>> {
                if (forbidSavePassword) {
                    return GeckoResult.fromValue(emptyArray())
                }
                val result = GeckoResult<Array<Autocomplete.LoginEntry>>()
                ioExecutor.execute {
                    val matched = dataStore.findMatchingLogins(
                        requestedDomain = null,
                        profileLoginUrl = accountLoginUrl,
                        profileUsername = accountUsername,
                        profilePassword = accountPassword
                    )
                    result.complete(matched.map(::toGeckoLoginEntry).toTypedArray())
                }
                return result
            }

            override fun onLoginSave(login: Autocomplete.LoginEntry) {
                if (forbidSavePassword) return
                ioExecutor.execute {
                    val updated = dataStore.upsertLogin(
                        origin = login.origin,
                        username = login.username,
                        password = login.password,
                        formActionOrigin = login.formActionOrigin.orEmpty(),
                        httpRealm = login.httpRealm.orEmpty(),
                        guid = login.guid
                    )
                    mainHandler.post {
                        savedLogins.clear()
                        savedLogins.addAll(updated)
                        Toast.makeText(this@BrowserActivity, "已保存登录密码", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            override fun onLoginUsed(login: Autocomplete.LoginEntry, usedFields: Int) {
                val id = login.guid ?: return
                ioExecutor.execute {
                    val updated = dataStore.markLoginUsed(id)
                    mainHandler.post {
                        savedLogins.clear()
                        savedLogins.addAll(updated)
                    }
                }
            }
        }
        geckoRuntime = runtime
        installBuiltInFingerprintExtension(runtime)
    }

    private fun toGeckoLoginEntry(item: SavedLoginEntry): Autocomplete.LoginEntry {
        val builder = Autocomplete.LoginEntry.Builder()
            .guid(item.id)
            .origin(item.origin)
            .username(item.username)
            .password(item.password)
        if (item.httpRealm.isNotBlank()) {
            builder.httpRealm(item.httpRealm)
        } else {
            builder.formActionOrigin(item.formActionOrigin.ifBlank { item.origin })
        }
        return builder.build()
    }

    private fun cancelExtensionBootTimers() {
        extensionGuardRunnable?.let { mainHandler.removeCallbacks(it) }
        extensionRetryRunnable?.let { mainHandler.removeCallbacks(it) }
        extensionGuardRunnable = null
        extensionRetryRunnable = null
    }

    private fun attachBuiltInMessageDelegate(ext: WebExtension) {
        ext.setMessageDelegate(object : WebExtension.MessageDelegate {
            override fun onMessage(
                nativeApp: String,
                message: Any,
                sender: WebExtension.MessageSender
            ): GeckoResult<Any>? {
                val obj = message as? JSONObject ?: return null
                val type = obj.optString("type")
                if (type == "GET_CONFIG") {
                    val payload = currentPayload ?: return null
                    val payloadObj = JSONObject(
                        json.encodeToString(RuntimePayloadForExtension.serializer(), payload)
                    )
                    return GeckoResult.fromValue(JSONObject().put("payload", payloadObj))
                }
                handleExtensionMessage(obj)
                return GeckoResult.fromValue(JSONObject().put("ok", true))
            }

            override fun onConnect(port: WebExtension.Port) {
                nativeExtPort = port
                port.setDelegate(object : WebExtension.PortDelegate {
                    override fun onPortMessage(message: Any, p: WebExtension.Port) {
                        handleExtensionMessage(message)
                    }

                    override fun onDisconnect(p: WebExtension.Port) {
                        if (nativeExtPort == p) {
                            nativeExtPort = null
                            cookieSyncCoordinator.onPortDisconnected()
                            switchStateTracker.abortInFlightPreSwitchCookieExport()?.let {
                                switchCookieExportTimeoutRunnable?.let { r -> mainHandler.removeCallbacks(r) }
                                switchCookieExportTimeoutRunnable = null
                                val joinCb = pendingSwitchCookieJoinCallback
                                pendingSwitchCookieJoinCallback = null
                                switchCookieJoinTimeoutRunnable?.let { r -> mainHandler.removeCallbacks(r) }
                                switchCookieJoinTimeoutRunnable = null
                                joinCb?.invoke(false)
                            }
                        }
                    }
                })
                pushConfigToExtension()
                cookieSyncCoordinator.onPortConnected(shuttingDown)?.let { action ->
                    dispatchStartupCookieImport(action.requestId, action.cookiesJson)
                }
            }
        }, "phonebrowser")
    }

    private fun ensureBlankBootstrapSession() {
        if (tabs.isEmpty() && geckoRuntime != null) {
            // Open an empty GeckoSession with NO loadUri() (zero network traffic!) so GeckoView
            // fires browser-delayed-startup-finished and wakes already-installed extensions on 2nd+ launches.
            createNewTab(
                url = null,
                isStartPage = true,
                switchToIt = true,
                forceOpenStartPageSession = true
            )
        }
    }

    private fun installBuiltInFingerprintExtension(runtime: GeckoRuntime) {
        cancelExtensionBootTimers()
        extensionInitFailed = false
        extensionInitError = null

        runtime.webExtensionController
            .ensureBuiltIn(
                "resource://android/assets/fingerprint_ext/",
                "fingerprint-shield@phonebrowser.app"
            )
            .accept(
                { ext ->
                    if (ext != null) {
                        attachBuiltInMessageDelegate(ext)
                    }
                    isEngineReady = true
                    ensureBlankBootstrapSession()
                    pushConfigToExtension()
                },
                { err ->
                    Log.e("PhoneBrowser", "Failed to load built-in extension (fail-closed)", err)
                    cancelExtensionBootTimers()
                    extensionInitFailed = true
                    extensionInitError = err?.message ?: "指纹防护扩展加载失败"
                }
            )

        // Actively retry pushing config while waiting for CONFIG_APPLIED; if an existing profile's
        // cached addon state stalled after SIGKILL, force-reinstall the built-in extension at tick 4 (~2.4s).
        var retryTicks = 0
        val retryTask = object : Runnable {
            override fun run() {
                if (!extensionApplied && !extensionInitFailed && !shuttingDown) {
                    retryTicks++
                    ensureBlankBootstrapSession()
                    pushConfigToExtension()
                    if (retryTicks == 4) {
                        Log.w("PhoneBrowser", "Built-in extension silent after 2.4s; triggering installBuiltIn wake-up")
                        runtime.webExtensionController
                            .installBuiltIn("resource://android/assets/fingerprint_ext/")
                            .accept(
                                { ext ->
                                    if (ext != null) {
                                        attachBuiltInMessageDelegate(ext)
                                        pushConfigToExtension()
                                    }
                                },
                                { err ->
                                    Log.e("PhoneBrowser", "Fallback installBuiltIn failed", err)
                                }
                            )
                    }
                    mainHandler.postDelayed(this, 600)
                }
            }
        }
        extensionRetryRunnable = retryTask
        mainHandler.postDelayed(retryTask, 600)

        // Fail-closed security guard: NEVER open target URLs naked if the shield fails to initialize!
        val guardTask = Runnable {
            if (!extensionApplied && !shuttingDown) {
                cancelExtensionBootTimers()
                extensionInitFailed = true
                extensionInitError = "指纹隔离层初始化超时，已拦截首屏加载防止指纹泄漏"
            }
        }
        extensionGuardRunnable = guardTask
        mainHandler.postDelayed(guardTask, 12_000)
    }

    private fun pushConfigToExtension() {
        val port = nativeExtPort ?: return
        val payload = currentPayload ?: return
        try {
            val payloadJson = JSONObject(json.encodeToString(RuntimePayloadForExtension.serializer(), payload))
            val msg = JSONObject().apply {
                put("type", "SET_CONFIG")
                put("payload", payloadJson)
            }
            port.postMessage(msg)
        } catch (e: Exception) {
            Log.e("PhoneBrowser", "pushConfigToExtension error", e)
        }
    }

    private fun runIo(task: () -> Unit) {
        runCatching { ioExecutor.execute(task) }
    }

    private fun canSafelySyncCookiesToMainProcess(): Boolean {
        if (!::cookieSyncCoordinator.isInitialized) return false
        return cookieSyncCoordinator.canSafelySyncCookiesToMainProcess(
            extensionApplied = extensionApplied,
            hasPort = nativeExtPort != null,
            initialTabsReady = initialTabsReady
        )
    }

    private fun cancelStartupCookieImportFallback() {
        startupCookieImportFallbackRunnable?.let { mainHandler.removeCallbacks(it) }
        startupCookieImportFallbackRunnable = null
    }

    private fun scheduleStartupCookieImportFallback() {
        cancelStartupCookieImportFallback()
        if (pendingStartUrlLoaded || shuttingDown) return
        // Wait briefly for imported cookies to be committed into Gecko's cookie store
        // before loading the first page, with a bounded fallback so startup never stalls.
        val fallback = Runnable {
            startupCookieImportFallbackRunnable = null
            openInitialTabIfNeeded()
        }
        startupCookieImportFallbackRunnable = fallback
        mainHandler.postDelayed(fallback, 1500L)
    }

    private fun dispatchStartupCookieImport(requestId: String, cookiesJson: String) {
        val port = nativeExtPort
        if (port == null) {
            cookieSyncCoordinator.onStartupImportSendFailed(requestId)
            scheduleStartupCookieImportFallback()
            return
        }
        val posted = runCatching {
            port.postMessage(JSONObject().apply {
                put("type", "IMPORT_COOKIES")
                put("requestId", requestId)
                put("silent", true)
                put("cookiesJson", cookiesJson)
            })
            true
        }.getOrElse { e ->
            Log.e("PhoneBrowser", "Failed to post startup IMPORT_COOKIES", e)
            false
        }
        if (!posted) {
            cookieSyncCoordinator.onStartupImportSendFailed(requestId)
        }
        scheduleStartupCookieImportFallback()
    }

    private fun handleExtensionMessage(raw: Any) {
        val obj = raw as? JSONObject ?: return
        when (obj.optString("type")) {
            "EXT_READY" -> pushConfigToExtension()
            "CONFIG_APPLIED" -> {
                cancelExtensionBootTimers()
                extensionApplied = true
                isEngineReady = true
                extensionInitFailed = false
                extensionInitError = null
                when (val action = cookieSyncCoordinator.onConfigApplied(
                    hasPort = nativeExtPort != null,
                    initialTabsAlreadyStarted = pendingStartUrlLoaded
                )) {
                    BrowserCookieSyncCoordinator.ConfigAppliedAction.OpenTabsImmediately -> {
                        openInitialTabIfNeeded()
                        requestCookieSummary(debounced = false)
                    }
                    is BrowserCookieSyncCoordinator.ConfigAppliedAction.SendStartupImport -> {
                        dispatchStartupCookieImport(action.requestId, action.cookiesJson)
                    }
                    BrowserCookieSyncCoordinator.ConfigAppliedAction.DeferStartupImportUntilPortConnect -> {
                        scheduleStartupCookieImportFallback()
                    }
                    BrowserCookieSyncCoordinator.ConfigAppliedAction.Ignore -> Unit
                }
                if (initialTabsReady) {
                    pendingNavigationUrl?.let { queued ->
                        pendingNavigationUrl = null
                        loadUrlInActiveTab(queued)
                    }
                }
            }
            "COOKIES_EXPORTED" -> {
                val ok = obj.optBoolean("ok")
                val reqId = obj.optString("requestId")
                val silent = obj.optBoolean("silent", false)
                val cJson = obj.optString("cookiesJson", "[]")
                val cnt = obj.optInt("count", 0)

                if (pendingExitCookieSyncCallback != null &&
                    (pendingExitCookieSyncRequestId.isNullOrBlank() || pendingExitCookieSyncRequestId == reqId)
                ) {
                    val cb = pendingExitCookieSyncCallback
                    pendingExitCookieSyncCallback = null
                    pendingExitCookieSyncRequestId = null
                    exitCookieSyncTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
                    exitCookieSyncTimeoutRunnable = null
                    cb?.invoke(if (ok) cJson else null)
                    return
                }

                if (switchStateTracker.inFlightSwitchCookieExport &&
                    switchStateTracker.inFlightSwitchCookieExportRequestId == reqId
                ) {
                    switchCookieExportTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
                    switchCookieExportTimeoutRunnable = null
                    if (ok && cJson.isNotBlank() && canSafelySyncCookiesToMainProcess()) {
                        val submitted = runCatching {
                            ioExecutor.execute {
                                dataStore.markCookiesSynced(cJson)
                                val savedToMain = postCookiesToControlServerSync(cJson)
                                mainHandler.post {
                                    completeInFlightSwitchCookieExport(reqId, savedToMain)
                                }
                            }
                            true
                        }.getOrDefault(false)
                        if (!submitted) {
                            completeInFlightSwitchCookieExport(reqId, savedToMain = false)
                        }
                    } else {
                        completeInFlightSwitchCookieExport(reqId, savedToMain = false)
                    }
                    return
                }

                if (silent) {
                    if (ok && canSafelySyncCookiesToMainProcess()) {
                        markAndPersistCookiesAsync(cJson)
                    }
                    return
                }

                if (ok) {
                    cookieDialogText = cJson
                    cookieStatusMsg = "已提取 $cnt 条 Cookie"
                    if (canSafelySyncCookiesToMainProcess()) {
                        markAndPersistCookiesAsync(cJson)
                    }
                } else {
                    cookieStatusMsg = "导出失败: ${obj.optString("error")}"
                }
            }
            "COOKIES_IMPORTED" -> {
                val ok = obj.optBoolean("ok")
                val reqId = obj.optString("requestId")
                val silent = obj.optBoolean("silent", false)
                when (val startupRes = cookieSyncCoordinator.onStartupImportResponse(reqId, ok)) {
                    is BrowserCookieSyncCoordinator.StartupImportResult.Completed -> {
                        cancelStartupCookieImportFallback()
                        if (startupRes.ok && startupRes.cookiesJson.isNotBlank()) {
                            runIo { dataStore.markCookiesSynced(startupRes.cookiesJson) }
                        }
                        if (!pendingStartUrlLoaded) {
                            openInitialTabIfNeeded()
                        }
                        if (startupRes.ok) {
                            requestCookieSummary(debounced = false)
                        }
                        if (silent) return
                    }
                    BrowserCookieSyncCoordinator.StartupImportResult.Ignored -> {
                        val manualRes = cookieSyncCoordinator.onManualImportResponse(reqId, ok)
                        manualRes.payloadToPersist?.let { confirmedJson ->
                            markAndPersistCookiesAsync(confirmedJson)
                        }
                        if (ok) {
                            switchStateTracker.recordNavigation()
                            requestCookieSummary(debounced = false)
                        }
                    }
                }
                if (silent) return
                if (ok) {
                    val cnt = obj.optInt("count", 0)
                    cookieStatusMsg = "已写入 $cnt 条 Cookie，刷新生效"
                } else {
                    cookieStatusMsg = "导入失败: ${obj.optString("error")}"
                }
            }
            "COOKIE_SUMMARY" -> {
                if (!obj.optBoolean("ok")) return
                val arr = obj.optJSONArray("cookies") ?: return
                val parsed = ArrayList<CookieMeta>(arr.length())
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val exp = item.optDouble("expirationDate", 0.0)
                    parsed.add(
                        CookieMeta(
                            domain = item.optString("domain"),
                            name = item.optString("name"),
                            expirationDate = if (exp > 0.0) exp else null,
                            hasValue = item.optBoolean("hasValue", true)
                        )
                    )
                }
                latestCookieMetas = parsed
                recomputeLoggedInSiteKeys()
            }
            "FAVICON_FETCHED" -> {
                if (!obj.optBoolean("ok")) return
                val rawUrl = obj.optString("url")
                val dataUrl = obj.optString("dataUrl")
                val hostKey = obj.optString("host").ifBlank {
                    ProfileFaviconCache.normalizeFaviconHost(rawUrl)
                }
                if (hostKey.isBlank() || dataUrl.isBlank()) return
                runIo {
                    val savedBytes = faviconCache.saveDataUrl(rawUrl.ifBlank { "https://$hostKey" }, dataUrl)
                        ?: return@runIo
                    val bmp = runCatching {
                        BitmapFactory.decodeByteArray(savedBytes, 0, savedBytes.size)?.asImageBitmap()
                    }.getOrNull() ?: return@runIo
                    mainHandler.post {
                        if (!shuttingDown && !lifecycleController.isActivityStopped) {
                            faviconBitmaps[hostKey] = bmp
                        }
                    }
                }
            }
        }
    }

    private fun openInitialTabIfNeeded() {
        if (pendingStartUrlLoaded) return
        pendingStartUrlLoaded = true

        if (keepTabsOnClose || isWorkspaceResume) {
            val snapshot = dataStore.loadTabsSnapshot()
            if (snapshot.tabs.isNotEmpty()) {
                restoreSavedTabsSnapshot(snapshot)
                if (launchOverrideUrl.isNotBlank()) {
                    createNewTab(url = launchOverrideUrl, isStartPage = false, switchToIt = true)
                }
                initialTabsReady = true
                persistTabsNow(forcePreserveTabs = true)
                pendingNavigationUrl?.let { queued ->
                    pendingNavigationUrl = null
                    loadUrlInActiveTab(queued)
                }
                return
            }
        } else {
            runIo {
                if (runCatching { dataStore.clearTabsSnapshot(); true }.getOrDefault(false)) {
                    switchStateTracker.markTabsCleared()
                }
            }
        }

        val existingBootstrap = tabs.firstOrNull()
        if (existingBootstrap != null && existingBootstrap.isStartPage && existingBootstrap.url.isBlank()) {
            loadUrlInActiveTab(initialStartUrl)
        } else {
            createNewTab(url = initialStartUrl, isStartPage = false, switchToIt = true)
        }
        // Keep extra startup URLs lazily closed until selected, avoiding upfront multi-tab process spikes.
        initialExtraUrls.forEach { extraUrl ->
            createLazyPlaceholderTab(extraUrl)
        }
        initialTabsReady = true
        persistTabsNow(forcePreserveTabs = true)
        pendingNavigationUrl?.let { queued ->
            pendingNavigationUrl = null
            loadUrlInActiveTab(queued)
        }
    }

    private fun ensureSessionOpen(session: GeckoSession): Boolean {
        if (session.isOpen) return true
        val runtime = geckoRuntime ?: return false
        session.open(runtime)
        return true
    }

    private fun extractSessionStateCurrentUri(sessionState: GeckoSession.SessionState): String? {
        return runCatching {
            if (sessionState.isEmpty()) return null
            val idx = sessionState.currentIndex
            if (idx !in 0 until sessionState.size) return null
            sessionState[idx].uri
        }.getOrNull()
    }

    private fun restoreSavedTabsSnapshot(snapshot: com.phonebrowser.app.data.model.SavedTabsSnapshot) {
        val runtime = geckoRuntime ?: return
        if (snapshot.tabs.isEmpty()) {
            if (tabs.isEmpty()) {
                createNewTab(url = initialStartUrl, isStartPage = false, switchToIt = true)
            }
            return
        }
        val bootstrapTab = tabs.firstOrNull()?.takeIf { it.isStartPage && it.url.isBlank() }
        if (bootstrapTab != null) {
            lifecycleController.onTabRemoved(bootstrapTab.id)
            tabs.clear()
        }
        val targetIdx = snapshot.activeIndex.coerceIn(0, snapshot.tabs.lastIndex)
        val targetIsStart = snapshot.tabs[targetIdx].let { it.isStartPage || it.url.isBlank() }
        if (bootstrapTab != null && targetIsStart) {
            if (geckoViewRef?.session === bootstrapTab.session) {
                runCatching { geckoViewRef?.releaseSession() }
            }
            detachSessionDelegates(bootstrapTab.session)
            if (bootstrapTab.session.isOpen) {
                runCatching { bootstrapTab.session.close() }
            }
        }

        snapshot.tabs.forEachIndexed { idx, record ->
            val session = if (idx == targetIdx && bootstrapTab != null && !targetIsStart) {
                bootstrapTab.session
            } else {
                createConfiguredGeckoSession(runtime)
            }
            val tabId = record.id.ifBlank { UUID.randomUUID().toString() }
            attachSessionDelegates(session, tabId)
            if (idx != targetIdx) {
                lifecycleController.onTabCreatedInBackground(tabId)
            }
            // Keep inactive restored tabs lazily closed; switchToTab() opens only the active tab.
            val isStart = record.isStartPage || record.url.isBlank()
            val restoredTitle = when {
                isStart -> record.title.ifBlank { "新标签页" }
                record.title.isNotBlank() && record.title != "新标签页" && record.title != "加载中..." -> record.title
                else -> extractDisplayHost(record.url)
            }
            tabs.add(
                BrowserTabItem(
                    id = tabId,
                    session = session,
                    title = restoredTitle,
                    url = if (isStart) "" else record.url,
                    isStartPage = isStart,
                    sessionStateJson = record.sessionStateJson,
                    isPendingLazyRestore = !isStart && record.url.isNotBlank()
                )
            )
        }

        switchToTab(targetIdx)
    }

    private fun restoreTabIfPending(index: Int) {
        val tab = tabs.getOrNull(index) ?: return
        if (!tab.isPendingLazyRestore) return
        if (!ensureSessionOpen(tab.session)) return
        updateTab(tab.id) { it.copy(isPendingLazyRestore = false, isLoading = true, progress = 10) }

        val restored = if (tab.sessionStateJson.isNotBlank()) {
            runCatching {
                val parsedState = GeckoSession.SessionState.fromString(tab.sessionStateJson)
                val stateCurrentUri = parsedState?.let { extractSessionStateCurrentUri(it) }
                if (parsedState != null &&
                    parsedState.isNotEmpty() &&
                    ProfileBrowserDataStore.isSessionStateUriCompatibleWithTab(stateCurrentUri, tab.url)
                ) {
                    tab.session.restoreState(parsedState)
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
        } else {
            false
        }

        if (!restored && tab.url.isNotBlank()) {
            updateTab(tab.id) { it.copy(sessionStateJson = "") }
            tab.session.loadUri(normalizeUrl(tab.url))
        }
    }

    private fun createConfiguredGeckoSession(runtime: GeckoRuntime): GeckoSession {
        val ua = currentPayload?.fingerprint?.userAgent.orEmpty()
        val sessionSettings = GeckoSessionSettings.Builder()
            .usePrivateMode(false)
            .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
            .apply {
                if (ua.isNotBlank()) userAgentOverride(ua)
            }
            .build()
        return GeckoSession(sessionSettings)
    }

    private fun schedulePersistTabs(delayMs: Long = 350L) {
        if (!initialTabsReady || shuttingDown) return
        persistTabsRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable { persistTabsAsync() }
        persistTabsRunnable = r
        mainHandler.postDelayed(r, delayMs)
    }

    private fun captureSavedTabRecords(): Pair<List<SavedTabRecord>, Int> {
        val records = tabs.map { tab ->
            SavedTabRecord(
                id = tab.id,
                url = if (tab.isStartPage) "" else tab.url,
                title = tab.title,
                isStartPage = tab.isStartPage || tab.url.isBlank(),
                sessionStateJson = if (tab.isStartPage) "" else tab.sessionStateJson
            )
        }
        return records to activeTabIndex
    }

    private fun persistTabsAsync() {
        if (!initialTabsReady || shuttingDown) return
        if (tabs.isEmpty()) return
        val (records, activeIdx) = captureSavedTabRecords()
        if (switchStateTracker.shouldSkipSaveTabs(records, activeIdx)) return
        ioExecutor.execute {
            if (runCatching { dataStore.saveTabsSnapshot(records, activeIdx); true }.getOrDefault(false)) {
                switchStateTracker.markTabsSaved(records, activeIdx)
            }
        }
    }

    private fun persistTabsNow(forcePreserveTabs: Boolean = false) {
        if (!initialTabsReady) return
        persistTabsRunnable?.let { mainHandler.removeCallbacks(it) }
        persistTabsRunnable = null
        if (!keepTabsOnClose && !forcePreserveTabs) {
            if (switchStateTracker.shouldSkipClearTabs()) return
            val cleared = runCatching {
                ioExecutor.submit {
                    dataStore.clearTabsSnapshot()
                    switchStateTracker.markTabsCleared()
                }.get(600, TimeUnit.MILLISECONDS)
                true
            }.getOrDefault(false)
            if (!cleared) {
                runCatching {
                    dataStore.clearTabsSnapshot()
                    switchStateTracker.markTabsCleared()
                }
            }
            return
        }
        if (tabs.isEmpty()) return
        val (records, activeIdx) = captureSavedTabRecords()
        if (switchStateTracker.shouldSkipSaveTabs(records, activeIdx)) return
        val saved = runCatching {
            ioExecutor.submit {
                dataStore.saveTabsSnapshot(records, activeIdx)
                switchStateTracker.markTabsSaved(records, activeIdx)
            }.get(800, TimeUnit.MILLISECONDS)
            true
        }.getOrDefault(false)
        if (!saved) {
            runCatching {
                dataStore.saveTabsSnapshot(records, activeIdx)
                switchStateTracker.markTabsSaved(records, activeIdx)
            }
        }
    }

    private fun recordHistoryVisit(url: String, titleHint: String) {
        if (!saveHistoryEnabled) return
        if (!ProfileBrowserDataStore.isRecordableHistoryUrl(url)) return
        visitedUrlSet.add(url)
        runIo {
            val updated = dataStore.recordVisit(url, titleHint)
            mainHandler.post {
                historyEntries.clear()
                historyEntries.addAll(updated)
                visitedUrlSet.clear()
                updated.forEach { visitedUrlSet.add(it.url) }
            }
        }
    }

    private fun updateHistoryEntryTitle(url: String, title: String) {
        if (!saveHistoryEnabled) return
        if (!ProfileBrowserDataStore.isRecordableHistoryUrl(url) || title.isBlank()) return
        runIo {
            val updated = dataStore.updateHistoryTitle(url, title)
            mainHandler.post {
                historyEntries.clear()
                historyEntries.addAll(updated)
            }
        }
    }

    private fun isCurrentSessionForTab(tabId: String, session: GeckoSession): Boolean =
        tabs.firstOrNull { it.id == tabId }?.session === session

    private fun detachSessionDelegates(session: GeckoSession) {
        runCatching {
            session.navigationDelegate = null
            session.progressDelegate = null
            session.contentDelegate = null
            session.historyDelegate = null
            session.promptDelegate = null
            session.scrollDelegate = null
            session.permissionDelegate = null
            session.mediaSessionDelegate = null
        }
    }

    private fun buildTabSnapshots(): List<BrowserSessionLifecycleController.TabSnapshot> =
        tabs.map { tab ->
            BrowserSessionLifecycleController.TabSnapshot(
                id = tab.id,
                isOpen = tab.session.isOpen,
                isStartPage = tab.isStartPage,
                isPendingLazyRestore = tab.isPendingLazyRestore
            )
        }

    private fun applySessionActiveAndPriority(
        session: GeckoSession,
        active: Boolean,
        highPriority: Boolean
    ) {
        runCatching { session.setActive(active) }
        runCatching {
            session.setPriorityHint(
                if (highPriority) GeckoSession.PRIORITY_HIGH else GeckoSession.PRIORITY_DEFAULT
            )
        }
    }

    private fun syncSessionActiveAndPriorityStates(pendingOpenTabId: String? = null) {
        if (shuttingDown) return
        val directives = lifecycleController.computeForegroundDirectives(
            tabs = buildTabSnapshots(),
            activeTabId = activeTab()?.id,
            pendingOpenTabId = pendingOpenTabId
        )
        if (directives.isEmpty()) return
        val tabsById = tabs.associateBy { it.id }
        for (directive in directives) {
            val tab = tabsById[directive.tabId] ?: continue
            applySessionActiveAndPriority(
                session = tab.session,
                active = directive.active,
                highPriority = directive.highPriority
            )
        }
    }

    private fun cancelBackgroundDeactivation() {
        backgroundDeactivateRunnable?.let { mainHandler.removeCallbacks(it) }
        backgroundDeactivateRunnable = null
    }

    private fun scheduleBackgroundDeactivation() {
        cancelBackgroundDeactivation()
        if (shuttingDown || !lifecycleController.isActivityStopped) return
        val task = Runnable {
            backgroundDeactivateRunnable = null
            if (shuttingDown || !lifecycleController.isActivityStopped) return@Runnable
            val directives = lifecycleController.computeBackgroundDeactivationDirectives(buildTabSnapshots())
            val tabsById = tabs.associateBy { it.id }
            for (directive in directives) {
                val tab = tabsById[directive.tabId] ?: continue
                applySessionActiveAndPriority(
                    session = tab.session,
                    active = directive.active,
                    highPriority = directive.highPriority
                )
            }
        }
        backgroundDeactivateRunnable = task
        mainHandler.postDelayed(task, lifecycleController.backgroundDeactivateGraceMs)
    }

    private fun onTabMediaPlaybackChanged(tabId: String, playing: Boolean) {
        lifecycleController.setMediaPlaying(tabId, playing)
        if (!playing && lifecycleController.isActivityStopped && !shuttingDown && backgroundDeactivateRunnable == null) {
            scheduleBackgroundDeactivation()
        }
    }

    private fun hibernateTabById(tabId: String): Boolean {
        val runtime = geckoRuntime ?: return false
        val idx = tabs.indexOfFirst { it.id == tabId }
        if (idx < 0 || idx == activeTabIndex) return false
        val tab = tabs[idx]
        val oldSession = tab.session
        if (!oldSession.isOpen) return false
        if (geckoViewRef?.session === oldSession) return false
        if (lifecycleController.isMediaPlaying(tabId)) return false

        if (pendingExternalAppPrompt?.session === oldSession) {
            pendingExternalAppPrompt = null
        }
        pendingLoginSelectPrompt?.takeIf { it.tabId == tab.id }?.let { prev ->
            prev.result.complete(prev.request.dismiss())
            pendingLoginSelectPrompt = null
        }
        val freshSession = createConfiguredGeckoSession(runtime)
        attachSessionDelegates(freshSession, tab.id)
        val shouldLazyRestore = !tab.isStartPage && tab.url.isNotBlank()
        tabs[idx] = tab.copy(
            session = freshSession,
            canGoBack = false,
            canGoForward = false,
            isLoading = false,
            progress = 0,
            isPendingLazyRestore = shouldLazyRestore
        )
        detachSessionDelegates(oldSession)
        runCatching { oldSession.close() }
        lifecycleController.onTabHibernated(tab.id)
        return true
    }

    private fun enforceLiveSessionCap(
        pendingOpenTabIds: Set<String> = emptySet(),
        protectedTabIds: Set<String> = emptySet(),
        maxLiveOverride: Int? = null
    ) {
        if (shuttingDown) return
        val victims = lifecycleController.selectTabsToHibernate(
            tabs = buildTabSnapshots(),
            activeTabId = activeTab()?.id,
            pendingOpenTabIds = pendingOpenTabIds,
            protectedTabIds = protectedTabIds,
            maxLiveOverride = maxLiveOverride
        )
        var evictedAny = false
        for (victimId in victims) {
            if (hibernateTabById(victimId)) {
                evictedAny = true
            }
        }
        if (evictedAny) {
            schedulePersistTabs()
        }
    }

    private fun clearInMemoryFavicons() {
        if (faviconBitmaps.isNotEmpty() || requestedFaviconHosts.isNotEmpty()) {
            faviconBitmaps.clear()
            requestedFaviconHosts.clear()
            faviconsTrimmed = true
        }
    }

    private fun attachSessionDelegates(session: GeckoSession, tabId: String) {
        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                s: GeckoSession,
                newUrl: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                if (!isCurrentSessionForTab(tabId, s)) return
                if (!newUrl.isNullOrBlank() && newUrl != "about:blank") {
                    switchStateTracker.recordNavigation()
                    updateTab(tabId) { it.copy(url = newUrl, isStartPage = false, isPendingLazyRestore = false) }
                    schedulePersistTabs()
                }
            }

            override fun onCanGoBack(s: GeckoSession, canGoBack: Boolean) {
                if (!isCurrentSessionForTab(tabId, s)) return
                updateTab(tabId) { it.copy(canGoBack = canGoBack) }
            }

            override fun onCanGoForward(s: GeckoSession, canGoForward: Boolean) {
                if (!isCurrentSessionForTab(tabId, s)) return
                updateTab(tabId) { it.copy(canGoForward = canGoForward) }
            }

            override fun onLoadRequest(
                s: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny> {
                if (!isCurrentSessionForTab(tabId, s)) {
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                val parsed = ExternalAppUriParser.parseExternalLaunch(request.uri)
                    ?: return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                mainHandler.post {
                    if (pendingExternalAppPrompt?.request?.rawUri != parsed.rawUri) {
                        pendingExternalAppPrompt = PendingExternalAppPrompt(
                            request = parsed,
                            session = s
                        )
                    }
                }
                return GeckoResult.fromValue(AllowOrDeny.DENY)
            }

            override fun onNewSession(s: GeckoSession, uri: String): GeckoResult<GeckoSession> {
                if (!isCurrentSessionForTab(tabId, s)) {
                    return GeckoResult.fromValue(null)
                }
                val child = createChildSession(uri, parentTabId = tabId)
                return GeckoResult.fromValue(child)
            }

            override fun onLoadError(
                s: GeckoSession,
                uri: String?,
                error: WebRequestError
            ): GeckoResult<String>? {
                if (!isCurrentSessionForTab(tabId, s)) return null
                val safeUri = (uri ?: "").replace("<", "&lt;").replace(">", "&gt;")
                val html = """
                    <html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                    <style>body{background:#FAFAFA;color:#171717;font-family:-apple-system,sans-serif;padding:40px 22px;line-height:1.6}
                    .card{background:#FFFFFF;border:1px solid #E8E8E8;border-radius:18px;padding:22px;box-shadow:0 8px 24px rgba(0,0,0,.05)}
                    h2{font-family:Georgia,serif;color:#171717;margin-top:0;font-size:20px}
                    .url{color:#525252;font-size:13px;word-break:break-all}
                    .code{color:#E11D48;font-size:12px;font-family:monospace}
                    .tip{color:#047857;background:#ECFDF5;border-radius:10px;padding:10px 12px;font-size:12.5px;margin-top:14px}</style></head>
                    <body><div class="card">
                    <h2>连接已拦截（断网熔断保护）</h2>
                    <p class="url">$safeUri</p>
                    <p class="code">错误码 ${error.code} · 类别 ${error.category}</p>
                    <p class="tip">当前代理节点异常，系统已阻断直连以防真实 IP 泄漏。可刷新重试，或关闭容器后在首页切换 IP / 点击底部容器键切换其他容器。</p>
                    </div></body></html>
                """.trimIndent()
                val encoded = android.util.Base64.encodeToString(html.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
                return GeckoResult.fromValue("data:text/html;charset=utf-8;base64,$encoded")
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onProgressChange(s: GeckoSession, progress: Int) {
                if (!isCurrentSessionForTab(tabId, s)) return
                updateTab(tabId) { it.copy(progress = progress, isLoading = progress in 1..99) }
            }

            override fun onPageStart(s: GeckoSession, pageUrl: String) {
                if (!isCurrentSessionForTab(tabId, s)) return
                if (pageUrl != "about:blank" && ExternalAppUriParser.isBrowserInternalUri(pageUrl)) {
                    val wasStartPage = tabs.firstOrNull { it.id == tabId }?.isStartPage == true
                    switchStateTracker.recordNavigation()
                    isBottomBarCollapsed = false
                    lastScrollY = 0
                    dismissedLoginSelectKeys.removeAll { it.startsWith("$tabId|") }
                    pendingLoginSelectPrompt?.takeIf { it.tabId == tabId }?.let { prev ->
                        prev.result.complete(prev.request.dismiss())
                        pendingLoginSelectPrompt = null
                    }
                    updateTab(tabId) {
                        val isNewPage = it.isStartPage ||
                            !ProfileBrowserDataStore.isSessionStateUriCompatibleWithTab(it.url, pageUrl)
                        val nextTitle = if (isNewPage || it.title.isBlank() || it.title == "新标签页" || it.title == "加载中...") {
                            extractDisplayHost(pageUrl)
                        } else {
                            it.title
                        }
                        it.copy(
                            url = pageUrl,
                            title = nextTitle,
                            isStartPage = false,
                            isPendingLazyRestore = false,
                            isLoading = true,
                            progress = 12
                        )
                    }
                    if (wasStartPage && activeTab()?.id == tabId) {
                        geckoViewRef?.setSession(s)
                        syncSessionActiveAndPriorityStates()
                    }
                    schedulePersistTabs()
                }
            }

            override fun onPageStop(s: GeckoSession, success: Boolean) {
                if (!isCurrentSessionForTab(tabId, s)) return
                updateTab(tabId) { it.copy(isLoading = false, progress = 100) }
                schedulePersistTabs()
                if (success) {
                    switchStateTracker.recordNavigation()
                    requestCookieSummary(debounced = true)
                    tabs.firstOrNull { it.id == tabId }
                        ?.takeIf { !it.isStartPage && it.url.isNotBlank() }
                        ?.let { requestFaviconIfNeeded(it.url) }
                }
            }

            override fun onSessionStateChange(s: GeckoSession, sessionState: GeckoSession.SessionState) {
                if (!isCurrentSessionForTab(tabId, s)) return
                val currentUri = extractSessionStateCurrentUri(sessionState)
                if (!ProfileBrowserDataStore.isValidSessionStateUri(currentUri)) {
                    return
                }
                val serialized = runCatching { sessionState.toString() }.getOrNull().orEmpty()
                if (serialized.isNotBlank()) {
                    val currentTab = tabs.firstOrNull { it.id == tabId }
                    if (currentTab != null && !currentTab.isPendingLazyRestore && !currentTab.isStartPage) {
                        updateTab(tabId) { it.copy(sessionStateJson = serialized) }
                        schedulePersistTabs()
                    }
                }
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(s: GeckoSession, title: String?) {
                if (!isCurrentSessionForTab(tabId, s)) return
                if (!title.isNullOrBlank()) {
                    updateTab(tabId) { it.copy(title = title) }
                    val tabUrl = tabs.firstOrNull { it.id == tabId }?.url.orEmpty()
                    if (tabUrl.isNotBlank()) {
                        updateHistoryEntryTitle(tabUrl, title)
                    }
                    schedulePersistTabs()
                }
            }
        }

        session.historyDelegate = object : GeckoSession.HistoryDelegate {
            override fun onVisited(
                s: GeckoSession,
                url: String,
                lastUri: String?,
                flags: Int
            ): GeckoResult<Boolean> {
                if (!isCurrentSessionForTab(tabId, s) || !saveHistoryEnabled) {
                    return GeckoResult.fromValue(false)
                }
                val isTopLevel = (flags and GeckoSession.HistoryDelegate.VISIT_TOP_LEVEL) != 0
                val isUnrecoverableError = (flags and GeckoSession.HistoryDelegate.VISIT_UNRECOVERABLE_ERROR) != 0
                val isRedirectSource = (flags and (
                    GeckoSession.HistoryDelegate.VISIT_REDIRECT_SOURCE or
                        GeckoSession.HistoryDelegate.VISIT_REDIRECT_SOURCE_PERMANENT
                    )) != 0
                if (!isTopLevel || isUnrecoverableError || isRedirectSource || !ProfileBrowserDataStore.isRecordableHistoryUrl(url)) {
                    return GeckoResult.fromValue(false)
                }
                val currentTab = tabs.firstOrNull { it.id == tabId }
                val tabTitle = if (currentTab != null &&
                    ProfileBrowserDataStore.isSessionStateUriCompatibleWithTab(currentTab.url, url)
                ) currentTab.title else ""
                recordHistoryVisit(url, tabTitle)
                return GeckoResult.fromValue(true)
            }

            override fun getVisited(s: GeckoSession, urls: Array<out String>): GeckoResult<BooleanArray> {
                if (!isCurrentSessionForTab(tabId, s) || !saveHistoryEnabled) {
                    return GeckoResult.fromValue(BooleanArray(urls.size) { false })
                }
                val visited = BooleanArray(urls.size) { idx ->
                    visitedUrlSet.contains(urls[idx])
                }
                return GeckoResult.fromValue(visited)
            }
        }

        session.promptDelegate = object : GeckoSession.PromptDelegate {
            override fun onLoginSave(
                s: GeckoSession,
                request: GeckoSession.PromptDelegate.AutocompleteRequest<Autocomplete.LoginSaveOption>
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                val firstOption = request.options.firstOrNull()
                if (!isCurrentSessionForTab(tabId, s) || forbidSavePassword || firstOption == null) {
                    return GeckoResult.fromValue(request.dismiss())
                }
                val res = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                mainHandler.post {
                    pendingLoginSavePrompt?.let { prev ->
                        prev.result.complete(prev.request.dismiss())
                    }
                    pendingLoginSavePrompt = PendingLoginSavePrompt(
                        request = request,
                        option = firstOption,
                        result = res
                    )
                }
                return res
            }

            override fun onLoginSelect(
                s: GeckoSession,
                request: GeckoSession.PromptDelegate.AutocompleteRequest<Autocomplete.LoginSelectOption>
            ): GeckoResult<GeckoSession.PromptDelegate.PromptResponse> {
                if (!isCurrentSessionForTab(tabId, s) || forbidSavePassword || request.options.isEmpty()) {
                    return GeckoResult.fromValue(request.dismiss())
                }
                val originHost = ProfileBrowserDataStore.extractHost(
                    request.options.firstOrNull()?.value?.origin.orEmpty()
                )
                val originKey = "$tabId|$originHost"
                if (dismissedLoginSelectKeys.contains(originKey)) {
                    return GeckoResult.fromValue(request.dismiss())
                }
                val res = GeckoResult<GeckoSession.PromptDelegate.PromptResponse>()
                mainHandler.post {
                    pendingLoginSelectPrompt?.let { prev ->
                        prev.result.complete(prev.request.dismiss())
                    }
                    pendingLoginSelectPrompt = PendingLoginSelectPrompt(
                        tabId = tabId,
                        originKey = originKey,
                        request = request,
                        result = res
                    )
                }
                return res
            }
        }

        session.scrollDelegate = object : GeckoSession.ScrollDelegate {
            override fun onScrollChanged(session: GeckoSession, scrollX: Int, scrollY: Int) {
                val cur = activeTab()
                if (cur?.id != tabId || cur.session !== session || cur.isStartPage) return
                val delta = scrollY - lastScrollY
                if (scrollY > 120 && delta > 32) {
                    isBottomBarCollapsed = true
                } else if (delta < -22 || scrollY < 40) {
                    isBottomBarCollapsed = false
                }
                lastScrollY = scrollY
            }
        }

        session.mediaSessionDelegate = object : MediaSession.Delegate {
            override fun onPlay(s: GeckoSession, mediaSession: MediaSession) {
                if (!isCurrentSessionForTab(tabId, s)) return
                onTabMediaPlaybackChanged(tabId, playing = true)
            }

            override fun onPause(s: GeckoSession, mediaSession: MediaSession) {
                if (!isCurrentSessionForTab(tabId, s)) return
                onTabMediaPlaybackChanged(tabId, playing = false)
            }

            override fun onStop(s: GeckoSession, mediaSession: MediaSession) {
                if (!isCurrentSessionForTab(tabId, s)) return
                onTabMediaPlaybackChanged(tabId, playing = false)
            }

            override fun onDeactivated(s: GeckoSession, mediaSession: MediaSession) {
                if (!isCurrentSessionForTab(tabId, s)) return
                onTabMediaPlaybackChanged(tabId, playing = false)
            }
        }

        session.permissionDelegate = object : GeckoSession.PermissionDelegate {
            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission
            ): GeckoResult<Int> {
                if (!isCurrentSessionForTab(tabId, session)) {
                    return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                }
                val fp = currentPayload?.fingerprint
                return when (perm.permission) {
                    GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> {
                        if (fp?.geoMode == GeoSpoofMode.DENY) {
                            GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                        } else {
                            val res = GeckoResult<Int>()
                            val host = extractDisplayHost(perm.uri)
                            mainHandler.post {
                                pendingPermissionPrompt?.result?.complete(
                                    GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                                )
                                pendingPermissionPrompt = PendingPermissionPrompt(
                                    host = host,
                                    title = "位置权限请求",
                                    message = "$host 请求访问当前位置。",
                                    result = res
                                )
                            }
                            res
                        }
                    }
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE,
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE -> {
                        val forbidVideo = currentPayload?.preferences?.forbidVideo == true
                        GeckoResult.fromValue(
                            if (forbidVideo) GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                            else GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                        )
                    }
                    else -> GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                }
            }
        }
    }

    private fun createLazyPlaceholderTab(rawUrl: String) {
        val runtime = geckoRuntime ?: return
        if (rawUrl.isBlank()) return
        val normalized = normalizeUrl(rawUrl)
        val session = createConfiguredGeckoSession(runtime)
        val tabId = UUID.randomUUID().toString()
        attachSessionDelegates(session, tabId)
        lifecycleController.onTabCreatedInBackground(tabId)
        tabs.add(
            BrowserTabItem(
                id = tabId,
                session = session,
                title = extractDisplayHost(normalized),
                url = normalized,
                isStartPage = false,
                sessionStateJson = "",
                isPendingLazyRestore = true
            )
        )
    }

    private fun createNewTab(
        url: String?,
        isStartPage: Boolean = false,
        switchToIt: Boolean = true,
        forceOpenStartPageSession: Boolean = false
    ) {
        val runtime = geckoRuntime ?: return
        val session = createConfiguredGeckoSession(runtime)
        val tabId = UUID.randomUUID().toString()
        attachSessionDelegates(session, tabId)
        val shouldOpenNow = !isStartPage || forceOpenStartPageSession
        if (shouldOpenNow) {
            session.open(runtime)
        }

        val normalized = if (isStartPage || url.isNullOrBlank()) "" else normalizeUrl(url)
        val tab = BrowserTabItem(
            id = tabId,
            session = session,
            title = if (isStartPage) "新标签页" else "加载中...",
            url = normalized,
            isStartPage = isStartPage
        )
        tabs.add(tab)
        if (switchToIt) {
            activeTabIndex = tabs.lastIndex
            isBottomBarCollapsed = false
            lastScrollY = 0
            lifecycleController.onTabActivated(tabId)
            if (isStartPage) {
                runCatching { geckoViewRef?.releaseSession() }
            } else {
                geckoViewRef?.setSession(session)
            }
            syncSessionActiveAndPriorityStates()
            if (shouldOpenNow) {
                enforceLiveSessionCap()
            }
        } else {
            lifecycleController.onTabCreatedInBackground(tabId)
            if (shouldOpenNow) {
                applySessionActiveAndPriority(session, active = false, highPriority = false)
                enforceLiveSessionCap(protectedTabIds = setOf(tabId))
            }
        }
        if (!isStartPage && normalized.isNotBlank()) {
            session.loadUri(normalized)
        }
        schedulePersistTabs()
    }

    private fun createChildSession(uri: String, parentTabId: String): GeckoSession {
        val runtime = geckoRuntime!!
        val child = createConfiguredGeckoSession(runtime)
        val tabId = UUID.randomUUID().toString()
        attachSessionDelegates(child, tabId)
        tabs.add(BrowserTabItem(id = tabId, session = child, title = "新窗口", url = uri, isStartPage = false))
        activeTabIndex = tabs.lastIndex
        isBottomBarCollapsed = false
        lastScrollY = 0
        lifecycleController.onTabActivated(tabId)
        geckoViewRef?.setSession(child)
        syncSessionActiveAndPriorityStates(pendingOpenTabId = tabId)
        enforceLiveSessionCap(
            pendingOpenTabIds = setOf(tabId),
            protectedTabIds = setOf(tabId, parentTabId)
        )
        schedulePersistTabs()
        return child
    }

    private fun loadUrlInActiveTab(rawInput: String) {
        val cur = activeTab() ?: return
        if (!ensureSessionOpen(cur.session)) return
        val target = normalizeUrl(rawInput)
        isBottomBarCollapsed = false
        lastScrollY = 0
        dismissedLoginSelectKeys.removeAll { it.startsWith("${cur.id}|") }
        pendingLoginSelectPrompt?.takeIf { it.tabId == cur.id }?.let { prev ->
            prev.result.complete(prev.request.dismiss())
            pendingLoginSelectPrompt = null
        }
        updateTab(cur.id) {
            it.copy(
                url = target,
                title = extractDisplayHost(target),
                isStartPage = false,
                isPendingLazyRestore = false,
                isLoading = true,
                progress = 10
            )
        }
        lifecycleController.onTabActivated(cur.id)
        geckoViewRef?.setSession(cur.session)
        syncSessionActiveAndPriorityStates()
        enforceLiveSessionCap()
        cur.session.loadUri(target)
        switchStateTracker.recordNavigation()
        schedulePersistTabs()
    }

    private fun buildOpenTabRefs(): List<OpenTabRef> =
        tabs.mapIndexed { idx, item ->
            OpenTabRef(index = idx, url = item.url, isStartPage = item.isStartPage)
        }

    private fun openQuickAccessSite(targetUrl: String) {
        when (val action = QuickAccessEngine.resolveQuickAccessAction(
            targetUrl = targetUrl,
            openTabs = buildOpenTabRefs(),
            historyEntries = historyEntries.toList(),
            loggedInSiteKeys = loggedInSiteKeys
        )) {
            is QuickAccessAction.SwitchToTab -> switchToTab(action.tabIndex)
            is QuickAccessAction.LoadUrl -> loadUrlInActiveTab(action.url)
        }
    }

    private fun openHistoryUrl(historyUrl: String) {
        when (val action = QuickAccessEngine.resolveHistoryItemAction(
            historyUrl = historyUrl,
            openTabs = buildOpenTabRefs()
        )) {
            is QuickAccessAction.SwitchToTab -> switchToTab(action.tabIndex)
            is QuickAccessAction.LoadUrl -> loadUrlInActiveTab(action.url)
        }
    }

    private fun preloadCachedFaviconsAsync() {
        val urls = buildList {
            profileBookmarks.forEach { add(it.url) }
            globalBookmarks.forEach { add(it.url) }
            historyEntries.forEach { add(it.url) }
            tabs.forEach { if (!it.isStartPage && it.url.isNotBlank()) add(it.url) }
        }
        if (urls.isEmpty()) return
        runIo {
            val loaded = faviconCache.loadAllForHosts(urls)
            if (loaded.isEmpty()) return@runIo
            val decoded = LinkedHashMap<String, ImageBitmap>(loaded.size)
            for ((hostKey, bytes) in loaded) {
                runCatching {
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                }.getOrNull()?.let { decoded[hostKey] = it }
            }
            if (decoded.isNotEmpty()) {
                mainHandler.post {
                    if (!shuttingDown && !lifecycleController.isActivityStopped) {
                        decoded.forEach { (k, bmp) -> faviconBitmaps[k] = bmp }
                    }
                }
            }
        }
    }

    private fun lookupFaviconBitmap(rawUrl: String): ImageBitmap? {
        val hostKey = ProfileFaviconCache.normalizeFaviconHost(rawUrl)
        if (hostKey.isEmpty()) return null
        return faviconBitmaps[hostKey]
    }

    private fun requestFaviconIfNeeded(rawUrl: String) {
        if (shuttingDown || !extensionApplied || lifecycleController.isActivityStopped) return
        if (QuickAccessEngine.matchBuiltInBrand(rawUrl) != null) return
        val normalized = ProfileBrowserDataStore.normalizeBookmarkUrl(rawUrl)
        if (normalized.isBlank()) return
        val hostKey = ProfileFaviconCache.normalizeFaviconHost(normalized)
        if (hostKey.isBlank() || faviconBitmaps.containsKey(hostKey)) return
        if (!requestedFaviconHosts.add(hostKey)) return

        runIo {
            val cachedBytes = faviconCache.loadPngBytes(normalized)
            if (cachedBytes != null) {
                val bmp = runCatching {
                    BitmapFactory.decodeByteArray(cachedBytes, 0, cachedBytes.size)?.asImageBitmap()
                }.getOrNull()
                if (bmp != null) {
                    mainHandler.post {
                        if (!shuttingDown && !lifecycleController.isActivityStopped) {
                            faviconBitmaps[hostKey] = bmp
                        }
                    }
                    return@runIo
                }
            }
            mainHandler.post {
                val port = nativeExtPort ?: run {
                    requestedFaviconHosts.remove(hostKey)
                    return@post
                }
                if (shuttingDown || liveStatus?.lastError != null) {
                    requestedFaviconHosts.remove(hostKey)
                    return@post
                }
                runCatching {
                    port.postMessage(JSONObject().apply {
                        put("type", "FETCH_FAVICON")
                        put("requestId", UUID.randomUUID().toString())
                        put("host", hostKey)
                        put("url", normalized)
                    })
                }.onFailure {
                    requestedFaviconHosts.remove(hostKey)
                }
            }
        }
    }

    private fun recomputeLoggedInSiteKeys() {
        val knownUrls = buildList {
            profileBookmarks.forEach { add(it.url) }
            globalBookmarks.forEach { add(it.url) }
            historyEntries.forEach { add(it.url) }
            tabs.forEach { if (!it.isStartPage && it.url.isNotBlank()) add(it.url) }
        }
        loggedInSiteKeys = QuickAccessEngine.detectLoggedInSiteKeys(
            cookies = latestCookieMetas,
            knownUrls = knownUrls
        )
    }

    private fun requestCookieSummary(debounced: Boolean = false) {
        if (shuttingDown || !extensionApplied) return
        cookieSummaryRefreshRunnable?.let { mainHandler.removeCallbacks(it) }
        val task = Runnable {
            cookieSummaryRefreshRunnable = null
            val port = nativeExtPort ?: return@Runnable
            if (shuttingDown) return@Runnable
            runCatching {
                port.postMessage(JSONObject().apply {
                    put("type", "GET_COOKIE_SUMMARY")
                    put("requestId", UUID.randomUUID().toString())
                })
            }
        }
        if (debounced) {
            cookieSummaryRefreshRunnable = task
            mainHandler.postDelayed(task, 350L)
        } else {
            task.run()
        }
    }

    private fun updateTab(tabId: String, transform: (BrowserTabItem) -> BrowserTabItem) {
        val idx = tabs.indexOfFirst { it.id == tabId }
        if (idx >= 0) {
            tabs[idx] = transform(tabs[idx])
        }
    }

    private fun activeTab(): BrowserTabItem? = tabs.getOrNull(activeTabIndex)

    private fun switchToTab(index: Int) {
        if (index in tabs.indices) {
            pendingLoginSelectPrompt?.let { prev ->
                prev.result.complete(prev.request.dismiss())
                pendingLoginSelectPrompt = null
            }
            activeTabIndex = index
            isBottomBarCollapsed = false
            lastScrollY = 0
            val targetTab = tabs[index]
            lifecycleController.onTabActivated(targetTab.id)
            if (targetTab.isStartPage) {
                runCatching { geckoViewRef?.releaseSession() }
                syncSessionActiveAndPriorityStates()
            } else {
                ensureSessionOpen(targetTab.session)
                geckoViewRef?.setSession(targetTab.session)
                syncSessionActiveAndPriorityStates()
                restoreTabIfPending(index)
                enforceLiveSessionCap()
            }
            schedulePersistTabs()
        }
    }

    private fun closeTab(index: Int) {
        if (index !in tabs.indices) return
        val removed = tabs.removeAt(index)
        lifecycleController.onTabRemoved(removed.id)
        if (pendingExternalAppPrompt?.session === removed.session) {
            pendingExternalAppPrompt = null
        }
        pendingLoginSelectPrompt?.takeIf { it.tabId == removed.id }?.let { prev ->
            prev.result.complete(prev.request.dismiss())
            pendingLoginSelectPrompt = null
        }
        if (geckoViewRef?.session === removed.session) {
            runCatching { geckoViewRef?.releaseSession() }
        }
        detachSessionDelegates(removed.session)
        if (removed.session.isOpen) {
            runCatching { removed.session.close() }
        }
        if (tabs.isEmpty()) {
            createNewTab(url = null, isStartPage = true, switchToIt = true)
        } else {
            val nextIdx = index.coerceAtMost(tabs.lastIndex)
            switchToTab(nextIdx)
        }
        persistTabsNow(forcePreserveTabs = true)
    }

    private suspend fun fetchControlStatus(): ControlStatusResponse? = withContext(Dispatchers.IO) {
        if (controlPort <= 0) return@withContext null
        runCatching {
            val encId = URLEncoder.encode(profileId, "UTF-8")
            val req = Request.Builder()
                .url("http://127.0.0.1:$controlPort/status?profileId=$encId")
                .header("X-PB-Token", controlToken)
                .get()
                .build()
            controlHttp.newCall(req).execute().use { resp ->
                json.decodeFromString<ControlStatusResponse>(resp.body?.string().orEmpty())
            }
        }.getOrNull()
    }

    private suspend fun fetchContainerList(): ContainerListResponse? = withContext(Dispatchers.IO) {
        if (controlPort <= 0) return@withContext null
        runCatching {
            val encId = URLEncoder.encode(profileId, "UTF-8")
            val req = Request.Builder()
                .url("http://127.0.0.1:$controlPort/containers?currentProfileId=$encId")
                .header("X-PB-Token", controlToken)
                .get()
                .build()
            controlHttp.newCall(req).execute().use { resp ->
                json.decodeFromString<ContainerListResponse>(resp.body?.string().orEmpty())
            }
        }.getOrNull()
    }

    private suspend fun postWorkspaceClose(targetProfileId: String): ControlActionResponse? = withContext(Dispatchers.IO) {
        if (controlPort <= 0 || targetProfileId.isBlank()) return@withContext null
        runCatching {
            val encId = URLEncoder.encode(targetProfileId, "UTF-8")
            val req = Request.Builder()
                .url("http://127.0.0.1:$controlPort/workspace_close?profileId=$encId")
                .header("X-PB-Token", controlToken)
                .post("".toRequestBody("application/json".toMediaType()))
                .build()
            controlHttp.newCall(req).execute().use { resp ->
                json.decodeFromString<ControlActionResponse>(resp.body?.string().orEmpty())
            }
        }.getOrNull()
    }

    private fun startPreSwitchCookieExport() {
        val port = nativeExtPort ?: return
        if (!canSafelySyncCookiesToMainProcess()) return
        val reqId = "preswitch-${UUID.randomUUID()}"
        if (!switchStateTracker.tryBeginPreSwitchCookieExport(reqId)) return
        switchCookieExportTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        val timeout = Runnable {
            completeInFlightSwitchCookieExport(reqId, savedToMain = false)
        }
        switchCookieExportTimeoutRunnable = timeout
        mainHandler.postDelayed(timeout, 2_500L)

        runCatching {
            port.postMessage(JSONObject().apply {
                put("type", "EXPORT_COOKIES")
                put("requestId", reqId)
                put("silent", true)
            })
        }.onFailure {
            completeInFlightSwitchCookieExport(reqId, savedToMain = false)
        }
    }

    private fun completeInFlightSwitchCookieExport(reqId: String, savedToMain: Boolean) {
        if (!switchStateTracker.completePreSwitchCookieExport(reqId, savedToMain)) return
        switchCookieExportTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        switchCookieExportTimeoutRunnable = null
        val joinCb = pendingSwitchCookieJoinCallback
        pendingSwitchCookieJoinCallback = null
        switchCookieJoinTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        switchCookieJoinTimeoutRunnable = null
        joinCb?.invoke(savedToMain)
    }

    private fun launchContainerSwitch(targetProfileId: String) {
        if (shuttingDown || isFinishing || targetProfileId.isBlank() || targetProfileId == profileId) return
        if (initialTabsReady) {
            flushActiveSessionStates()
            persistTabsNow(forcePreserveTabs = true)
        }
        // Start cookie export BEFORE launching ContainerSwitchActivity so it overlaps in parallel with Phase 1
        startPreSwitchCookieExport()
        val switchIntent = Intent(this, ContainerSwitchActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(ContainerSwitchActivity.EXTRA_TARGET_PROFILE_ID, targetProfileId)
            putExtra(ContainerSwitchActivity.EXTRA_FROM_BROWSER, true)
        }
        runCatching {
            startActivity(switchIntent)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                @Suppress("DEPRECATION")
                overridePendingTransition(0, 0)
            }
        }.onFailure { err ->
            Toast.makeText(this, "无法启动容器切换：${err.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun sendExportCookies(silent: Boolean = false) {
        val port = nativeExtPort
        if (port == null) {
            if (!silent) cookieStatusMsg = "指纹扩展尚未连接"
            return
        }
        if (!silent) cookieStatusMsg = "正在提取 Cookie..."
        port.postMessage(JSONObject().apply {
            put("type", "EXPORT_COOKIES")
            put("requestId", UUID.randomUUID().toString())
            put("silent", silent)
        })
    }

    private fun sendImportCookies(
        cookiesJson: String,
        silent: Boolean = false
    ) {
        val port = nativeExtPort
        if (port == null) {
            if (!silent) cookieStatusMsg = "指纹扩展尚未连接"
            return
        }
        val reqId = cookieSyncCoordinator.registerManualImport(cookiesJson)
        if (!silent) cookieStatusMsg = "正在写入 Cookie..."
        val posted = runCatching {
            port.postMessage(JSONObject().apply {
                put("type", "IMPORT_COOKIES")
                put("requestId", reqId)
                put("silent", silent)
                put("cookiesJson", cookiesJson)
            })
            true
        }.getOrElse { e ->
            Log.e("PhoneBrowser", "Failed to post manual IMPORT_COOKIES", e)
            false
        }
        if (!posted) {
            cookieSyncCoordinator.onManualImportSendFailed(reqId)
            if (!silent) cookieStatusMsg = "导入失败: 扩展通道发送异常"
        }
    }

    private fun markAndPersistCookiesAsync(cookiesJson: String) {
        runIo {
            dataStore.markCookiesSynced(cookiesJson)
            postCookiesToControlServerSync(cookiesJson)
        }
    }

    private fun postCookiesToControlServerSync(cookiesJson: String): Boolean {
        if (controlPort <= 0) return false
        return runCatching {
            val encId = URLEncoder.encode(profileId, "UTF-8")
            val req = Request.Builder()
                .url("http://127.0.0.1:$controlPort/save_cookies?profileId=$encId")
                .header("X-PB-Token", controlToken)
                .post(cookiesJson.toRequestBody("application/json".toMediaType()))
                .build()
            controlHttp.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    private fun updateAndSyncProfileBookmarks(updated: List<BookmarkItem>) {
        val normalized = ProfileBrowserDataStore.mergeBookmarks(updated, emptyList())
        profileBookmarks.clear()
        profileBookmarks.addAll(normalized)
        recomputeLoggedInSiteKeys()
        preloadCachedFaviconsAsync()
        if (controlPort <= 0) return
        val payloadStr = json.encodeToString(normalized)
        ioExecutor.execute {
            runCatching {
                val encId = URLEncoder.encode(profileId, "UTF-8")
                val req = Request.Builder()
                    .url("http://127.0.0.1:$controlPort/save_bookmarks?profileId=$encId")
                    .header("X-PB-Token", controlToken)
                    .post(payloadStr.toRequestBody("application/json".toMediaType()))
                    .build()
                controlHttp.newCall(req).execute().close()
            }
        }
    }

    private fun exportCookiesForShutdown(timeoutMs: Long, onDone: (String?) -> Unit) {
        val port = nativeExtPort
        if (!canSafelySyncCookiesToMainProcess() || port == null) {
            onDone(null)
            return
        }
        val reqId = "exit-${UUID.randomUUID()}"
        pendingExitCookieSyncRequestId = reqId
        pendingExitCookieSyncCallback = onDone
        val timeoutTask = Runnable {
            val cb = pendingExitCookieSyncCallback
            pendingExitCookieSyncCallback = null
            pendingExitCookieSyncRequestId = null
            exitCookieSyncTimeoutRunnable = null
            cb?.invoke(null)
        }
        exitCookieSyncTimeoutRunnable = timeoutTask
        mainHandler.postDelayed(timeoutTask, timeoutMs)

        runCatching {
            port.postMessage(JSONObject().apply {
                put("type", "EXPORT_COOKIES")
                put("requestId", reqId)
                put("silent", true)
            })
        }.onFailure {
            mainHandler.removeCallbacks(timeoutTask)
            pendingExitCookieSyncCallback = null
            pendingExitCookieSyncRequestId = null
            exitCookieSyncTimeoutRunnable = null
            onDone(null)
        }
    }

    private fun flushActiveSessionStates() {
        switchStateTracker.recordSessionFlush()
        tabs.forEach { tab ->
            if (!tab.isStartPage && !tab.isPendingLazyRestore && tab.session.isOpen) {
                runCatching { tab.session.flushSessionState() }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        cancelBackgroundDeactivation()
        lifecycleController.onActivityStarted()
        if (!shuttingDown) {
            syncSessionActiveAndPriorityStates()
            if (faviconsTrimmed) {
                faviconsTrimmed = false
                preloadCachedFaviconsAsync()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!shuttingDown) {
            // Returning from a cancelled/blocked switch invalidates prior pre-switch flush/cookie marks
            switchStateTracker.onActivityResumed()
            resumeTick += 1
        }
    }

    override fun onPause() {
        super.onPause()
        if (!shuttingDown && initialTabsReady) {
            if (!switchStateTracker.isSessionRecentlyFlushedForPause()) {
                flushActiveSessionStates()
            }
            persistTabsNow(forcePreserveTabs = true)
        }
    }

    override fun onStop() {
        super.onStop()
        lifecycleController.onActivityStopped()
        if (!shuttingDown) {
            scheduleBackgroundDeactivation()
            if (initialTabsReady) {
                persistTabsNow(forcePreserveTabs = true)
            }
            if (canSafelySyncCookiesToMainProcess() &&
                !switchStateTracker.inFlightSwitchCookieExport &&
                !switchStateTracker.hasFreshPreSwitchCookieExport()
            ) {
                // Background safety-net cookie sync in case Android LMK terminates :browser0 while backgrounded
                sendExportCookies(silent = true)
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (shuttingDown) return
        when (lifecycleController.decideTrimMemoryAction(level)) {
            BrowserSessionLifecycleController.TrimMemoryAction.NONE -> Unit
            BrowserSessionLifecycleController.TrimMemoryAction.CLEAR_FAVICONS_ONLY -> {
                clearInMemoryFavicons()
            }
            BrowserSessionLifecycleController.TrimMemoryAction.CLEAR_FAVICONS_AND_HIBERNATE_BACKGROUND -> {
                clearInMemoryFavicons()
                enforceLiveSessionCap(maxLiveOverride = 0)
            }
        }
    }

    private fun notifySlotClosedSync() {
        slotCloseNotifier.notifyOnceOffMainThreadSync(
            controlPort = controlPort,
            controlToken = controlToken,
            profileId = profileId,
            slotIndex = slotIndex,
            launchSeq = launchSeq
        )
    }

    private fun launchExternalAppIntent(parsed: ExternalAppLaunchRequest) {
        val launchIntent = runCatching {
            if (parsed.scheme == "intent") {
                Intent.parseUri(parsed.rawUri, Intent.URI_INTENT_SCHEME).apply {
                    // Standard Chromium/Firefox intent:// hardening: clear explicit component & selector
                    // and strip URI grant flags while keeping package + BROWSABLE filter matching.
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    component = null
                    selector = null
                    flags = flags and (
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                            Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
                        ).inv()
                }
            } else {
                Intent(Intent.ACTION_VIEW, Uri.parse(parsed.rawUri)).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                }
            }
        }.getOrNull()

        if (launchIntent == null) {
            Toast.makeText(this, "无法解析该外部应用链接", Toast.LENGTH_SHORT).show()
            return
        }
        if (launchIntent.`package` == packageName) {
            Toast.makeText(this, "已拦截非法自跳转请求", Toast.LENGTH_SHORT).show()
            return
        }
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val launched = runCatching {
            startActivity(launchIntent)
            true
        }.getOrElse { false }

        if (!launched) {
            Toast.makeText(
                this,
                "未找到可处理的应用（${parsed.targetPackage ?: "${parsed.scheme}://"}）",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun dismissAllPendingPrompts() {
        pendingPermissionPrompt?.result?.complete(
            GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
        )
        pendingPermissionPrompt = null
        pendingExternalAppPrompt = null
        pendingLoginSavePrompt?.let { p -> p.result.complete(p.request.dismiss()) }
        pendingLoginSavePrompt = null
        pendingLoginSelectPrompt?.let { p -> p.result.complete(p.request.dismiss()) }
        pendingLoginSelectPrompt = null
    }

    private fun shutdownProfileProcess(forcePreserveTabs: Boolean = false) {
        if (shuttingDown) return
        shuttingDown = true
        isShuttingDownOverlay = true
        dismissAllPendingPrompts()
        cancelExtensionBootTimers()
        cancelStartupCookieImportFallback()
        cancelBackgroundDeactivation()
        cookieSummaryRefreshRunnable?.let { mainHandler.removeCallbacks(it) }
        cookieSummaryRefreshRunnable = null
        persistTabsRunnable?.let { mainHandler.removeCallbacks(it) }
        persistTabsRunnable = null
        runCatching { unregisterReceiver(closeSlotReceiver) }

        val shouldKeepTabs = keepTabsOnClose || forcePreserveTabs
        val recentlyFlushed = switchStateTracker.isSessionRecentlyFlushedForShutdown()

        // Step 1: Flush GeckoSession back/forward & form states + persist tabs snapshot (deduplicated)
        if (initialTabsReady) {
            if (shouldKeepTabs && !recentlyFlushed) {
                flushActiveSessionStates()
            }
            persistTabsNow(forcePreserveTabs = forcePreserveTabs)
        }

        fun runShutdownCookieExportAndClose(timeoutMs: Long) {
            exportCookiesForShutdown(timeoutMs = timeoutMs) { exportedCookiesJson ->
                if (!exportedCookiesJson.isNullOrBlank()) {
                    val scheduled = runCatching {
                        ioExecutor.execute {
                            dataStore.markCookiesSynced(exportedCookiesJson)
                            postCookiesToControlServerSync(exportedCookiesJson)
                            mainHandler.post {
                                beginGeckoRuntimeShutdown(fallbackTimeoutMs = 3000L)
                            }
                        }
                        true
                    }.getOrDefault(false)
                    if (!scheduled) {
                        beginGeckoRuntimeShutdown(fallbackTimeoutMs = 3000L)
                    }
                } else {
                    beginGeckoRuntimeShutdown(fallbackTimeoutMs = 3000L)
                }
            }
        }

        // Step 2: Skip settle delay (0ms) when launchContainerSwitch()/onPause() already flushed
        // right before switch; otherwise settle briefly (50ms) for final onSessionStateChange.
        // If pre-switch cookie export already persisted to SQLite within 5s (with no new navigation),
        // proceed at 0ms wait; if still in-flight, join cleanly capped at 800ms (with bounded retry on failure).
        val settleDelayMs = if (!shouldKeepTabs || !initialTabsReady || recentlyFlushed) 0L else 50L
        val proceedShutdown = Runnable {
            proceedShutdownRunnable = null
            if (geckoShutdownStarted.get()) return@Runnable
            if (shouldKeepTabs && initialTabsReady) {
                persistTabsNow(forcePreserveTabs = forcePreserveTabs)
            }
            if (!canSafelySyncCookiesToMainProcess()) {
                beginGeckoRuntimeShutdown(fallbackTimeoutMs = 3000L)
                return@Runnable
            }
            when (switchStateTracker.decideShutdownCookieAction()) {
                BrowserSwitchStateTracker.ShutdownCookieAction.SKIP_FRESH -> {
                    beginGeckoRuntimeShutdown(fallbackTimeoutMs = 3000L)
                }
                BrowserSwitchStateTracker.ShutdownCookieAction.JOIN_IN_FLIGHT -> {
                    var resumed = false
                    val finishJoin: (savedToMain: Boolean, timedOut: Boolean) -> Unit = { savedToMain, timedOut ->
                        if (!resumed) {
                            resumed = true
                            pendingSwitchCookieJoinCallback = null
                            switchCookieJoinTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
                            switchCookieJoinTimeoutRunnable = null
                            if (savedToMain || timedOut || !canSafelySyncCookiesToMainProcess()) {
                                beginGeckoRuntimeShutdown(fallbackTimeoutMs = 3000L)
                            } else {
                                // Pre-switch export failed early before 800ms cap: run one bounded fallback retry
                                runShutdownCookieExportAndClose(timeoutMs = 800L)
                            }
                        }
                    }
                    pendingSwitchCookieJoinCallback = { savedToMain -> finishJoin(savedToMain, false) }
                    val joinTimeout = Runnable {
                        switchStateTracker.abortInFlightPreSwitchCookieExport()
                        switchCookieExportTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
                        switchCookieExportTimeoutRunnable = null
                        finishJoin(false, true)
                    }
                    switchCookieJoinTimeoutRunnable = joinTimeout
                    mainHandler.postDelayed(joinTimeout, 800L)
                }
                BrowserSwitchStateTracker.ShutdownCookieAction.EXPORT_NOW -> {
                    runShutdownCookieExportAndClose(timeoutMs = 1200L)
                }
            }
        }
        if (settleDelayMs <= 0L) {
            proceedShutdown.run()
        } else {
            proceedShutdownRunnable = proceedShutdown
            mainHandler.postDelayed(proceedShutdown, settleDelayMs)
        }
    }

    private fun beginGeckoRuntimeShutdown(fallbackTimeoutMs: Long) {
        if (!geckoShutdownStarted.compareAndSet(false, true)) return
        proceedShutdownRunnable?.let { mainHandler.removeCallbacks(it) }
        proceedShutdownRunnable = null
        exitCookieSyncTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        exitCookieSyncTimeoutRunnable = null
        pendingExitCookieSyncCallback = null
        pendingExitCookieSyncRequestId = null
        switchCookieExportTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        switchCookieExportTimeoutRunnable = null
        switchCookieJoinTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        switchCookieJoinTimeoutRunnable = null
        pendingSwitchCookieJoinCallback = null

        runCatching { geckoViewRef?.releaseSession() }
        tabs.forEach {
            if (it.session.isOpen) {
                runCatching { it.session.close() }
            }
        }
        tabs.clear()
        val rt = geckoRuntime
        if (rt == null) {
            finalizeProcessExitAfterGeckoShutdown()
            return
        }
        // Arm a JVM shutdown-hook safety net right before Gecko shutdown begins so that even if
        // Gecko/ART terminates via System.exit(0) after XPCOM flush, POST /slot_closed still fires once.
        slotCloseNotifier.armShutdownHook(
            controlPort = controlPort,
            controlToken = controlToken,
            profileId = profileId,
            slotIndex = slotIndex,
            launchSeq = launchSeq
        )
        // Schedule generous fallback timeout while waiting for GeckoRuntime.Delegate.onShutdown()
        // (which fires as soon as Gecko finishes flushing cookies.sqlite / LocalStorage / IndexedDB).
        shutdownFallbackRunnable?.let { mainHandler.removeCallbacks(it) }
        val fallback = Runnable { finalizeProcessExitAfterGeckoShutdown() }
        shutdownFallbackRunnable = fallback
        mainHandler.postDelayed(fallback, fallbackTimeoutMs)
        runCatching { rt.shutdown() }.onFailure {
            finalizeProcessExitAfterGeckoShutdown()
        }
    }

    private fun finalizeProcessExitAfterGeckoShutdown() {
        if (!exitFinalized.compareAndSet(false, true)) return
        shutdownFallbackRunnable?.let { mainHandler.removeCallbacks(it) }
        shutdownFallbackRunnable = null
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { ioExecutor.submit {}.get(600, TimeUnit.MILLISECONDS) }
        runCatching { ioExecutor.shutdown() }
        // Notify main process BEFORE finishAndRemoveTask() so BrowserSlotManager commits CLOSED
        // before MainActivity.onResume() runs reconcileProcessState() and renders the list.
        // Keep the JVM shutdown hook armed until notifySlotClosedSync() finishes (AtomicBoolean
        // guarantees at-most-once delivery even if System.exit(0) races during ioExecutor drain).
        notifySlotClosedSync()
        slotCloseNotifier.disarmShutdownHook()
        runCatching { finishAndRemoveTask() }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
        Process.killProcess(Process.myPid())
    }

    override fun onDestroy() {
        super.onDestroy()
        cancelExtensionBootTimers()
        cancelStartupCookieImportFallback()
        cancelBackgroundDeactivation()
        cookieSummaryRefreshRunnable?.let { mainHandler.removeCallbacks(it) }
        cookieSummaryRefreshRunnable = null
        persistTabsRunnable?.let { mainHandler.removeCallbacks(it) }
        persistTabsRunnable = null
        proceedShutdownRunnable?.let { mainHandler.removeCallbacks(it) }
        proceedShutdownRunnable = null
        switchCookieExportTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        switchCookieExportTimeoutRunnable = null
        switchCookieJoinTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        switchCookieJoinTimeoutRunnable = null
        pendingSwitchCookieJoinCallback = null
        if (!shuttingDown) {
            shuttingDown = true
            dismissAllPendingPrompts()
            if (initialTabsReady) {
                persistTabsNow()
            }
            runCatching { unregisterReceiver(closeSlotReceiver) }
            // Never SIGKILL at 0ms — give GeckoRuntime up to 2.5s (or onShutdown callback) to flush SQLite/DOMStorage!
            beginGeckoRuntimeShutdown(fallbackTimeoutMs = 2500L)
        } else if (!geckoShutdownStarted.get()) {
            // Activity destroyed while shutdownProfileProcess() was still waiting on settle/cookie-export/join:
            // advance directly into GeckoRuntime shutdown so :browser0 never hangs after join callbacks were cleared.
            beginGeckoRuntimeShutdown(fallbackTimeoutMs = 2500L)
        }
    }

    private fun normalizeUrl(input: String): String {
        val t = input.trim()
        if (t.isEmpty()) return "https://browserleaks.com/ip"
        if (t.startsWith("http://", true) || t.startsWith("https://", true) || t.startsWith("about:", true)) {
            return t
        }
        if (t.contains(".") && !t.contains(" ")) {
            return "https://$t"
        }
        return activeSearchEngine.searchUrlTemplate.replace("%s", URLEncoder.encode(t, "UTF-8"))
    }

    private fun extractDisplayHost(url: String): String {
        if (url.isBlank()) return "搜索或输入网址"
        return runCatching {
            val host = Uri.parse(url).host.orEmpty()
            host.removePrefix("www.").ifBlank { url }
        }.getOrDefault(url)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun BrowserScreenContent() {
        val scope = rememberCoroutineScope()
        val haptic = LocalHapticFeedback.current
        val keyboard = LocalSoftwareKeyboardController.current
        val tab = activeTab()
        val st = liveStatus

        var showInspector by remember { mutableStateOf(false) }
        var showContainerSwitcher by remember { mutableStateOf(false) }
        var showTabsGrid by remember { mutableStateOf(false) }
        var showAddressOverlay by remember { mutableStateOf(false) }
        var showCookieDialog by remember { mutableStateOf(false) }
        var showHistorySheet by remember { mutableStateOf(false) }
        var showBookmarkSheet by remember { mutableStateOf(false) }
        var openBookmarkAddForm by remember { mutableStateOf(false) }
        var showPasswordSheet by remember { mutableStateOf(false) }
        var showCloseConfirm by remember { mutableStateOf(false) }
        var showCheckSitesInSheet by remember { mutableStateOf(false) }
        var showFpDetailsInSheet by remember { mutableStateOf(false) }

        LaunchedEffect(resumeTick) {
            fetchControlStatus()?.let {
                liveStatus = it
                if (it.workspaceCount > 0) {
                    workspaceCount = it.workspaceCount
                }
            }
        }

        LaunchedEffect(showInspector) {
            while (showInspector) {
                fetchControlStatus()?.let {
                    liveStatus = it
                    if (it.workspaceCount > 0) {
                        workspaceCount = it.workspaceCount
                    }
                }
                delay(2000)
            }
        }

        BackHandler {
            val activeLoginSelect = pendingLoginSelectPrompt
            when {
                activeLoginSelect != null -> {
                    dismissedLoginSelectKeys.add(activeLoginSelect.originKey)
                    activeLoginSelect.result.complete(activeLoginSelect.request.dismiss())
                    pendingLoginSelectPrompt = null
                }
                showAddressOverlay -> showAddressOverlay = false
                showTabsGrid -> showTabsGrid = false
                showContainerSwitcher -> showContainerSwitcher = false
                showHistorySheet -> showHistorySheet = false
                showBookmarkSheet -> showBookmarkSheet = false
                showPasswordSheet -> showPasswordSheet = false
                showInspector -> showInspector = false
                tab != null && !tab.isStartPage && tab.canGoBack -> tab.session.goBack()
                else -> showCloseConfirm = true
            }
        }

        LaunchedEffect(showAddressOverlay, tab?.isStartPage, extensionApplied) {
            if (extensionApplied && (showAddressOverlay || tab?.isStartPage == true)) {
                requestCookieSummary(debounced = false)
            }
        }

        val mergedCustomBookmarks = ProfileBrowserDataStore.mergeBookmarks(
            profileBookmarks.toList(),
            globalBookmarks.toList()
        )
        val quickSites = QuickAccessEngine.buildQuickAccessSites(
            enableCustomBookmarksOnly = enableBookmarks,
            profileBookmarks = profileBookmarks.toList(),
            globalBookmarks = globalBookmarks.toList()
        )
        val hasCustomAddedSites = mergedCustomBookmarks.isNotEmpty()
        val openTabSiteKeys = tabs
            .asSequence()
            .filter { !it.isStartPage && it.url.isNotBlank() }
            .map { QuickAccessEngine.siteKeyForUrl(it.url) }
            .filter { it.isNotEmpty() }
            .toSet()
        val openTabCanonicalUrls = tabs
            .asSequence()
            .filter { !it.isStartPage && it.url.isNotBlank() }
            .mapNotNull { ProfileBrowserDataStore.canonicalizeHttpUrlForMatch(it.url) }
            .toSet()
        val normalizedActiveUrl = if (tab != null && !tab.isStartPage) {
            ProfileBrowserDataStore.normalizeBookmarkUrl(tab.url)
        } else ""
        val isActivePageBookmarked = normalizedActiveUrl.isNotBlank() && profileBookmarks.any {
            it.url.trimEnd('/').equals(normalizedActiveUrl.trimEnd('/'), ignoreCase = true)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PaperWhite)
        ) {
            // ==================== 1. FULL-BLEED VIEWPORT (GECKOVIEW + START PAGE) ====================
            Column(modifier = Modifier.fillMaxSize()) {
                // Keep AndroidView attached so GeckoSession stays alive across Start Page <-> Web transitions
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (tab?.isStartPage != true) Modifier.statusBarsPadding() else Modifier)
                    ) {
                        // Ultra-thin 2dp Vertex Sky loading hairline at top edge
                        if (tab?.isLoading == true && !tab.isStartPage) {
                            LinearProgressIndicator(
                                progress = { (tab.progress / 100f).coerceIn(0.08f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp),
                                color = VertexSky,
                                trackColor = Color.Transparent
                            )
                        }
                        AndroidView(
                            factory = { ctx ->
                                GeckoView(ctx).also { gv ->
                                    gv.autofillEnabled = false
                                    gv.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
                                    geckoViewRef = gv
                                    activeTab()?.let { cur ->
                                        if (!cur.isStartPage && ensureSessionOpen(cur.session)) {
                                            gv.setSession(cur.session)
                                        }
                                        syncSessionActiveAndPriorityStates()
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(bottom = if (isBottomBarCollapsed) 56.dp else 108.dp)
                        )
                    }

                    // Figure 1 Architectural Start Page overlay when active tab is Start Page
                    if (tab?.isStartPage == true) {
                        AtelierStartPageView(
                            profileName = profileName,
                            liveStatus = st,
                            proxyModeLabel = proxyModeLabel,
                            searchEngine = activeSearchEngine,
                            sites = quickSites,
                            customBookmarksOnly = enableBookmarks,
                            hasCustomAddedSites = hasCustomAddedSites,
                            loggedInSiteKeys = loggedInSiteKeys,
                            openTabSiteKeys = openTabSiteKeys,
                            faviconLookup = ::lookupFaviconBitmap,
                            onRequestFavicon = ::requestFaviconIfNeeded,
                            onOpenSearch = { showAddressOverlay = true },
                            onSelectSite = { openQuickAccessSite(it) },
                            onAddQuickSite = {
                                openBookmarkAddForm = true
                                showBookmarkSheet = true
                            },
                            onManageBookmarks = {
                                openBookmarkAddForm = false
                                showBookmarkSheet = true
                            },
                            onOpenShield = { showInspector = true }
                        )
                    }

                    // Frosted Graceful Shutdown Overlay
                    if (isShuttingDownOverlay) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(LiquidGlassStrong),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(
                                    color = InkPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(26.dp)
                                )
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    text = "正在保存登录态与标签页",
                                    fontFamily = AtelierSerifFamily,
                                    color = InkPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    // Frosted Engine Boot Splash / Fail-Closed Anti-Leak Gate
                    if (!extensionApplied || !isEngineReady) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(LiquidGlassStrong),
                            contentAlignment = Alignment.Center
                        ) {
                            if (extensionInitFailed) {
                                SwissCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp),
                                    shape = RoundedCornerShape(18.dp),
                                    borderColor = DiamondRoseBorder
                                ) {
                                    Column(
                                        modifier = Modifier.padding(20.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "指纹防护层未就绪（已拦截访问）",
                                            fontFamily = AtelierSerifFamily,
                                            color = InkPrimary,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = extensionInitError ?: "为防止真实指纹与请求头泄漏，已阻止打开目标网页。",
                                            color = InkSecondary,
                                            fontSize = 12.5.sp,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            VertexPrimaryButton(
                                                text = "重试初始化",
                                                onClick = {
                                                    geckoRuntime?.let { installBuiltInFingerprintExtension(it) }
                                                }
                                            )
                                            VertexSecondaryButton(
                                                text = "关闭窗口",
                                                onClick = { shutdownProfileProcess() }
                                            )
                                        }
                                    }
                                }
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(
                                        color = InkPrimary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    val isPureMode = currentPayload?.fingerprint?.zeroJsHookMode != false
                                    val bootStatusText = when {
                                        !isEngineReady -> "正在启动独立隔离引擎"
                                        isPureMode -> "正在初始化隔离通道"
                                        else -> "正在加载隐私隔离脚本"
                                    }
                                    Text(
                                        text = bootStatusText,
                                        fontFamily = AtelierSerifFamily,
                                        color = InkPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ==================== 2. BOTTOM FLOATING LIQUID MILKY GLASS SAFARI BAR ====================
            val isStart = tab?.isStartPage == true
            val shieldCode = when {
                !st?.countryCode.isNullOrBlank() -> st!!.countryCode.uppercase().take(2)
                proxyModeLabel.contains("直连") -> "直连"
                else -> "代理"
            }
            val shieldColor = when {
                st?.lastError != null -> DiamondRose
                extensionApplied -> DiamondEmerald
                else -> DiamondAmber
            }
            val domainLabel = if (isStart) "搜索或输入网址" else extractDisplayHost(tab?.url.orEmpty())

            // Collapsed Mini-Pill (Safari scroll-collapse state)
            AnimatedVisibility(
                visible = isBottomBarCollapsed && !isStart && !showTabsGrid && !showAddressOverlay,
                enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
                exit = fadeOut(tween(150)) + slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 10.dp)
            ) {
                LiquidGlassSurface(
                    shape = CircleShape,
                    containerColor = LiquidGlassStrong,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .height(34.dp)
                        .springClickable(haptic = true) { isBottomBarCollapsed = false }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Lock,
                            contentDescription = null,
                            tint = InkTertiary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = domainLabel,
                            color = InkPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }

            // Full Floating Liquid Glass Safari Chrome
            AnimatedVisibility(
                visible = (!isBottomBarCollapsed || isStart) && !showTabsGrid && !showAddressOverlay,
                enter = fadeIn(tween(180)) + slideInVertically { it / 3 },
                exit = fadeOut(tween(150)) + slideOutVertically { it / 3 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
            ) {
                var dragAccum by remember { mutableFloatStateOf(0f) }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.35f to if (isStart) Color(0x55FFFFFF) else Color(0xEAFFFFFF),
                                1f to if (isStart) Color(0xBBFFFFFF) else Color(0xFAFFFFFF)
                            )
                        )
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp)
                        .padding(top = 6.dp, bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Floating Liquid Milky Glass Address Capsule (swipe left/right to switch tabs!)
                    LiquidGlassSurface(
                        shape = CircleShape,
                        containerColor = LiquidGlassStrong,
                        borderColor = Color(0x1A171717),
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .graphicsLayer {
                                translationX = (dragAccum * 0.45f).coerceIn(-48f, 48f)
                            }
                            .pointerInput(tabs.size, activeTabIndex) {
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        if (tabs.size > 1 && abs(dragAccum) > 42.dp.toPx()) {
                                            val nextIdx = if (dragAccum < 0) {
                                                (activeTabIndex + 1) % tabs.size
                                            } else {
                                                (activeTabIndex - 1 + tabs.size) % tabs.size
                                            }
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            switchToTab(nextIdx)
                                        }
                                        dragAccum = 0f
                                    },
                                    onDragCancel = { dragAccum = 0f },
                                    onHorizontalDrag = { _, dragAmount ->
                                        dragAccum += dragAmount
                                    }
                                )
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Left Environment Shield Pill (tap opens Shield Drawer)
                            Surface(
                                color = Alabaster,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, SwissLine),
                                modifier = Modifier
                                    .springClickable(haptic = true) { showInspector = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    val shieldFlag = remember(st?.countryCode) { countryCodeToFlagEmoji(st?.countryCode) }
                                    if (shieldFlag != null) {
                                        Text(text = shieldFlag, fontSize = 12.sp)
                                    } else {
                                        DiamondDot(color = shieldColor, size = 5.5.dp)
                                    }
                                    Text(
                                        text = shieldCode,
                                        color = InkPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }

                            // Center Centered Domain (tap opens Address/Search overlay)
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { showAddressOverlay = true }
                                    .padding(horizontal = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!isStart) {
                                    Icon(
                                        imageVector = AppIcons.Lock,
                                        contentDescription = null,
                                        tint = InkTertiary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                }
                                Text(
                                    text = if (showWindowNameInBar && !isStart) "$profileName · $domainLabel" else domainLabel,
                                    color = if (isStart) InkTertiary else InkPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = if (isStart) FontWeight.Normal else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Right Reload / Stop Button
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        val cur = activeTab() ?: return@clickable
                                        if (cur.isStartPage) {
                                            showAddressOverlay = true
                                        } else if (cur.isLoading) {
                                            cur.session.stop()
                                        } else {
                                            cur.session.reload()
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (tab?.isLoading == true) AppIcons.Close else AppIcons.Refresh,
                                    contentDescription = "刷新",
                                    tint = InkSecondary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }

                    // Native 5-Key Wireframe Bottom Toolbar (< | > | Stacked Containers | [3] Tabs | ⋯ Shield)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .padding(horizontal = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SafariToolbarIcon(
                            icon = AppIcons.ArrowBackIos,
                            contentDescription = "后退",
                            enabled = tab != null && !tab.isStartPage && tab.canGoBack,
                            onClick = { tab?.session?.goBack() }
                        )
                        SafariToolbarIcon(
                            icon = AppIcons.ArrowForwardIos,
                            contentDescription = "前进",
                            enabled = tab != null && !tab.isStartPage && tab.canGoForward,
                            onClick = { tab?.session?.goForward() }
                        )
                        // Center Multi-Container Switcher Button + Charcoal Count Badge (visible when >= 2 open)
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .springClickable(haptic = true) { showContainerSwitcher = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier.size(26.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = AppIcons.Layers,
                                    contentDescription = "切换容器",
                                    tint = InkPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                                if (workspaceCount >= 2) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 5.dp, y = (-3).dp)
                                            .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                                            .clip(CircleShape)
                                            .background(PaperWhite)
                                            .padding(1.5.dp)
                                            .clip(CircleShape)
                                            .background(InkPrimary)
                                            .padding(horizontal = 3.5.dp, vertical = 0.5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (workspaceCount > 99) "99" else "$workspaceCount",
                                            color = PaperWhite,
                                            fontFamily = AtelierMonoFamily,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            lineHeight = 10.sp,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                        // Authentic Mobile Browser Rounded-Square Tab Count Button [ 3 ]
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .springClickable(haptic = true) { showTabsGrid = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .border(1.5.dp, InkPrimary, RoundedCornerShape(6.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${tabs.size.coerceAtLeast(1)}",
                                    color = InkPrimary,
                                    fontFamily = AtelierMonoFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        SafariToolbarIcon(
                            icon = AppIcons.MoreHoriz,
                            contentDescription = "环境菜单",
                            enabled = true,
                            onClick = { showInspector = true }
                        )
                    }
                }
            }

            // ==================== 3. PULL-DOWN ADDRESS SEARCH SUGGESTION DRAWER ====================
            AddressSearchOverlay(
                visible = showAddressOverlay,
                initialUrl = if (tab?.isStartPage == true) "" else tab?.url.orEmpty(),
                sites = quickSites,
                customBookmarksOnly = enableBookmarks,
                historyEntries = historyEntries.toList(),
                saveHistoryEnabled = saveHistoryEnabled,
                loggedInSiteKeys = loggedInSiteKeys,
                openTabSiteKeys = openTabSiteKeys,
                openTabCanonicalUrls = openTabCanonicalUrls,
                faviconLookup = ::lookupFaviconBitmap,
                onRequestFavicon = ::requestFaviconIfNeeded,
                onSubmitQuery = { target ->
                    keyboard?.hide()
                    showAddressOverlay = false
                    loadUrlInActiveTab(target)
                },
                onSelectSite = { siteUrl ->
                    keyboard?.hide()
                    showAddressOverlay = false
                    openQuickAccessSite(siteUrl)
                },
                onSelectHistory = { historyUrl ->
                    keyboard?.hide()
                    showAddressOverlay = false
                    openHistoryUrl(historyUrl)
                },
                onManageBookmarks = {
                    keyboard?.hide()
                    showAddressOverlay = false
                    openBookmarkAddForm = false
                    showBookmarkSheet = true
                },
                onOpenHistory = {
                    keyboard?.hide()
                    showAddressOverlay = false
                    showHistorySheet = true
                },
                onDismiss = {
                    keyboard?.hide()
                    showAddressOverlay = false
                }
            )

            // ==================== 4. BLURRED SEA ARCHITECTURAL 2-COLUMN TAB GRID ====================
            AnimatedVisibility(
                visible = showTabsGrid,
                enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.94f, animationSpec = AtelierMotion.SheetSpring),
                exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.96f)
            ) {
                AtelierTabGridOverlay(
                    profileName = profileName,
                    liveStatus = st,
                    tabs = tabs,
                    activeIndex = activeTabIndex,
                    faviconLookup = ::lookupFaviconBitmap,
                    onRequestFavicon = ::requestFaviconIfNeeded,
                    onSelectTab = { idx ->
                        switchToTab(idx)
                        showTabsGrid = false
                    },
                    onCloseTab = { idx -> closeTab(idx) },
                    onNewTab = {
                        showTabsGrid = false
                        createNewTab(url = null, isStartPage = true, switchToIt = true)
                    },
                    onDone = { showTabsGrid = false }
                )
            }

            // ==================== 4b. NON-MODAL LOGIN AUTOFILL BAR (ABOVE IME, NEVER STEALS FOCUS) ====================
            pendingLoginSelectPrompt?.takeIf { !showTabsGrid && !showAddressOverlay }?.let { prompt ->
                LiquidGlassSurface(
                    shape = RoundedCornerShape(16.dp),
                    containerColor = PaperWhite,
                    borderColor = SwissLine,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Key,
                            contentDescription = null,
                            tint = VertexSky,
                            modifier = Modifier.size(16.dp)
                        )
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            prompt.request.options.forEach { option ->
                                val entry = option.value
                                Surface(
                                    color = VertexSkySoft,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, Color(0x332563EB)),
                                    modifier = Modifier.springClickable(haptic = true) {
                                        prompt.result.complete(prompt.request.confirm(option))
                                        pendingLoginSelectPrompt = null
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = entry.username.ifBlank { "已存账号" },
                                            color = InkPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "填充",
                                            color = VertexSky,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Alabaster)
                                .border(1.dp, SwissLine, CircleShape)
                                .clickable {
                                    dismissedLoginSelectKeys.add(prompt.originKey)
                                    prompt.result.complete(prompt.request.dismiss())
                                    pendingLoginSelectPrompt = null
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppIcons.Close,
                                contentDescription = "忽略填充",
                                tint = InkSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }

        // ==================== 5. LIQUID MILKY GLASS ENVIRONMENT SHIELD DRAWER ====================
        if (showInspector) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showInspector = false },
                sheetState = sheetState,
                containerColor = PaperWhite,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            ) {
                val p = currentPayload
                val fp = p?.fingerprint
                val isNative = fp?.let { DeviceTemplates.isFirefoxNativeConsistent(it) } ?: true

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Header: Monogram + Serif Profile Name + Close Circle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CountryFlagBadge(
                            countryCode = st?.countryCode,
                            statusColor = if (isNative) DiamondEmerald else DiamondAmber,
                            size = 42.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profileName,
                                fontFamily = AtelierSerifFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    isNative && fp?.zeroJsHookMode == true -> "零JS纯净 · 独立进程"
                                    isNative -> "同源全绿 · 独立进程"
                                    else -> "跨内核 · 独立进程"
                                },
                                color = if (isNative) DiamondEmeraldText else DiamondAmber,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Alabaster)
                                .border(1.dp, SwissLine, CircleShape)
                                .clickable { showInspector = false },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(AppIcons.Close, contentDescription = "关闭", tint = InkSecondary, modifier = Modifier.size(16.dp))
                        }
                    }

                    // Live IP & Traffic Telemetry Card with Vertex `+` Architectural Crosshairs
                    CrosshairFrame(modifier = Modifier.fillMaxWidth()) {
                        SwissCard(shape = RoundedCornerShape(16.dp)) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = st?.exitIp?.takeIf { it.isNotBlank() } ?: if (proxyModeLabel.contains("直连")) "直连模式" else "代理已就绪",
                                        fontFamily = AtelierMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp,
                                        color = InkPrimary
                                    )
                                    val latency = st?.latencyMs ?: -1L
                                    if (latency > 0) {
                                        Surface(
                                            color = DiamondEmeraldSoft,
                                            shape = CircleShape
                                        ) {
                                            Text(
                                                text = "${latency}ms",
                                                color = DiamondEmeraldText,
                                                fontFamily = AtelierMonoFamily,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }

                                val geoLine = listOfNotNull(
                                    st?.countryCode?.takeIf { it.isNotBlank() },
                                    st?.city?.takeIf { it.isNotBlank() },
                                    proxyModeLabel.takeIf { it.isNotBlank() }
                                ).joinToString(" · ")
                                if (geoLine.isNotBlank()) {
                                    Text(geoLine, color = InkSecondary, fontSize = 12.5.sp)
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "↑ ${formatBytes(st?.txBytes ?: 0)}  ↓ ${formatBytes(st?.rxBytes ?: 0)}",
                                        color = InkTertiary,
                                        fontFamily = AtelierMonoFamily,
                                        fontSize = 11.5.sp
                                    )
                                    Text(
                                        text = if (st?.killSwitch != false) "熔断保护中" else "未开熔断",
                                        color = if (st?.killSwitch != false) DiamondEmeraldText else DiamondAmber,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                if (!st?.lastError.isNullOrBlank()) {
                                    Text(
                                        text = st!!.lastError!!,
                                        color = DiamondRose,
                                        fontSize = 11.5.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Locked IP hint strip (IP rotation intentionally disabled during active session)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Alabaster)
                                        .border(1.dp, SwissLine, RoundedCornerShape(10.dp))
                                        .padding(horizontal = 11.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Lock,
                                            contentDescription = null,
                                            tint = InkTertiary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "IP锁定中 · 关闭后可换",
                                            color = InkSecondary,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        color = PaperWhite,
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, SwissLine)
                                    ) {
                                        Text(
                                            text = "已锁定",
                                            color = InkTertiary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                VertexPrimaryButton(
                                    text = if (workspaceCount >= 2) "切换容器 · 已开 $workspaceCount" else "切换容器",
                                    icon = AppIcons.Layers,
                                    onClick = {
                                        showInspector = false
                                        showContainerSwitcher = true
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(vertical = 12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    // Compact Expandable Fingerprint Snapshot Strip
                    if (p != null && fp != null) {
                        SwissCard(shape = RoundedCornerShape(14.dp), containerColor = Alabaster) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showFpDetailsInSheet = !showFpDetailsInSheet }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${fp.deviceModel} · ${fp.osType.label} ${fp.osVersion} · ${p.effectiveTimezone.substringAfter("/")}",
                                        color = InkPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(AppIcons.ChevronRight, contentDescription = null, tint = InkTertiary, modifier = Modifier.size(16.dp))
                                }

                                AnimatedVisibility(visible = showFpDetailsInSheet) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 14.dp).padding(bottom = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        InsetDivider(startIndent = 0.dp)
                                        Spacer(Modifier.height(2.dp))
                                        Text("Seed: #${fp.seed}  |  GPU: ${fp.webglRenderer}", color = InkSecondary, fontFamily = AtelierMonoFamily, fontSize = 11.5.sp)
                                        Text("语言: ${p.effectiveLanguages.joinToString()}  |  WebRTC: ${fp.webRtcMode.label}", color = InkSecondary, fontSize = 11.5.sp)
                                        Text(
                                            text = if (fp.zeroJsHookMode) {
                                                "模式: 强风控纯净 (零JS注入 · 仅C++原生防护)"
                                            } else {
                                                "Canvas: ${fp.canvasMode.label} · WebGL: ${fp.webglImageMode.label} · Audio: ${fp.audioMode.label}"
                                            },
                                            color = InkTertiary,
                                            fontSize = 11.5.sp
                                        )
                                        Text("端口: 127.0.0.1:${st?.localPort ?: -1}  |  活跃连接: ${st?.activeConnections ?: 0}", color = InkTertiary, fontFamily = AtelierMonoFamily, fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }
                    }

                    // 2x4 Quick Action Grid (History | Bookmarks | Passwords | Cookie / Star | Check Sites | Start Page | Close)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ShieldActionTile(
                                icon = AppIcons.History,
                                label = "历史",
                                modifier = Modifier.weight(1f)
                            ) {
                                showInspector = false
                                showHistorySheet = true
                            }
                            ShieldActionTile(
                                icon = AppIcons.BookmarkBorder,
                                label = "书签",
                                modifier = Modifier.weight(1f)
                            ) {
                                showInspector = false
                                openBookmarkAddForm = false
                                showBookmarkSheet = true
                            }
                            ShieldActionTile(
                                icon = AppIcons.Key,
                                label = "密码",
                                modifier = Modifier.weight(1f)
                            ) {
                                showInspector = false
                                showPasswordSheet = true
                            }
                            ShieldActionTile(
                                icon = AppIcons.Cookie,
                                label = "Cookie",
                                modifier = Modifier.weight(1f)
                            ) {
                                showInspector = false
                                cookieStatusMsg = null
                                showCookieDialog = true
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ShieldActionTile(
                                icon = if (isActivePageBookmarked) AppIcons.Star else AppIcons.StarOutline,
                                label = if (isActivePageBookmarked) "已收藏" else "收藏",
                                highlighted = isActivePageBookmarked,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (normalizedActiveUrl.isBlank()) {
                                    Toast.makeText(this@BrowserActivity, "当前页不可收藏", Toast.LENGTH_SHORT).show()
                                } else if (isActivePageBookmarked) {
                                    val updated = profileBookmarks.filterNot {
                                        it.url.trimEnd('/').equals(normalizedActiveUrl.trimEnd('/'), ignoreCase = true)
                                    }
                                    updateAndSyncProfileBookmarks(updated)
                                    Toast.makeText(this@BrowserActivity, "已取消收藏", Toast.LENGTH_SHORT).show()
                                } else {
                                    val title = tab?.title?.takeIf { it.isNotBlank() && it != "加载中..." }
                                        ?: ProfileBrowserDataStore.extractHost(normalizedActiveUrl).removePrefix("www.")
                                    val updated = listOf(BookmarkItem(title = title, url = normalizedActiveUrl)) + profileBookmarks.toList()
                                    updateAndSyncProfileBookmarks(updated)
                                    Toast.makeText(this@BrowserActivity, "已加入自定义书签", Toast.LENGTH_SHORT).show()
                                }
                            }
                            ShieldActionTile(
                                icon = AppIcons.Radar,
                                label = "检测站",
                                highlighted = showCheckSitesInSheet,
                                modifier = Modifier.weight(1f)
                            ) {
                                showCheckSitesInSheet = !showCheckSitesInSheet
                            }
                            ShieldActionTile(
                                icon = AppIcons.Home,
                                label = "起始页",
                                modifier = Modifier.weight(1f)
                            ) {
                                showInspector = false
                                val cur = activeTab()
                                if (cur != null) {
                                    updateTab(cur.id) {
                                        it.copy(isStartPage = true, title = "新标签页", isPendingLazyRestore = false)
                                    }
                                    isBottomBarCollapsed = false
                                    runCatching { geckoViewRef?.releaseSession() }
                                    syncSessionActiveAndPriorityStates()
                                    schedulePersistTabs()
                                }
                            }
                            ShieldActionTile(
                                icon = AppIcons.PowerSettingsNew,
                                label = "关闭容器",
                                isDanger = true,
                                modifier = Modifier.weight(1f)
                            ) {
                                showInspector = false
                                showCloseConfirm = true
                            }
                        }
                    }

                    // Expandable Fingerprint Audit Sites List
                    AnimatedVisibility(
                        visible = showCheckSitesInSheet,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        SwissCard(shape = RoundedCornerShape(14.dp)) {
                            DeviceTemplates.fingerprintCheckSites.forEachIndexed { idx, (label, siteUrl) ->
                                if (idx > 0) InsetDivider()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            showInspector = false
                                            showCheckSitesInSheet = false
                                            loadUrlInActiveTab(siteUrl)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(label, color = InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                    Icon(AppIcons.ChevronRight, contentDescription = null, tint = InkTertiary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // ==================== 5b. MULTI-CONTAINER WORKSPACE SWITCHER SHEET ====================
        if (showContainerSwitcher) {
            ContainerSwitcherSheet(
                currentProfileId = profileId,
                currentTabCount = tabs.size.coerceAtLeast(1),
                onFetchContainers = { fetchContainerList() },
                onCloseSuspendedContainer = { targetId -> postWorkspaceClose(targetId) },
                onWorkspaceCountChanged = { count -> workspaceCount = count.coerceAtLeast(1) },
                onSelectContainerToSwitch = { targetId -> launchContainerSwitch(targetId) },
                onShowMessage = { msg ->
                    Toast.makeText(this@BrowserActivity, msg, Toast.LENGTH_SHORT).show()
                },
                onDismiss = { showContainerSwitcher = false }
            )
        }

        // ==================== 6. LIVE COOKIE IMPORT / EXPORT DIALOG ====================
        if (showCookieDialog) {
            AlertDialog(
                onDismissRequest = { showCookieDialog = false },
                containerColor = PaperWhite,
                shape = RoundedCornerShape(20.dp),
                title = {
                    Text(
                        "Cookie 管理",
                        fontFamily = AtelierSerifFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = InkPrimary
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VertexSecondaryButton(
                                text = "提取当前",
                                onClick = { sendExportCookies() },
                                modifier = Modifier.weight(1f)
                            )
                            VertexSecondaryButton(
                                text = "复制 JSON",
                                onClick = {
                                    if (cookieDialogText.isNotBlank()) {
                                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("cookies", cookieDialogText))
                                        Toast.makeText(this@BrowserActivity, "已复制 Cookie", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (cookieStatusMsg != null) {
                            Text(cookieStatusMsg!!, color = VertexSky, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                        CompactTextField(
                            value = cookieDialogText,
                            onValueChange = { cookieDialogText = it },
                            label = "Cookie JSON 数组",
                            singleLine = false,
                            minLines = 5
                        )
                    }
                },
                confirmButton = {
                    VertexPrimaryButton(
                        text = "写入环境",
                        onClick = {
                            if (cookieDialogText.isNotBlank()) {
                                sendImportCookies(cookieDialogText)
                            }
                        }
                    )
                },
                dismissButton = {
                    TextButton(onClick = { showCookieDialog = false }) {
                        Text("关闭", color = InkSecondary)
                    }
                }
            )
        }

        // ==================== 6b. EXTERNAL APP LAUNCH GUARD ====================
        pendingExternalAppPrompt?.let { prompt ->
            val parsed = prompt.request
            AlertDialog(
                onDismissRequest = { pendingExternalAppPrompt = null },
                containerColor = PaperWhite,
                shape = RoundedCornerShape(20.dp),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "外部应用唤起",
                            fontFamily = AtelierSerifFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = InkPrimary
                        )
                        Surface(
                            color = DiamondRoseSoft,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(0.6.dp, DiamondRoseBorder)
                        ) {
                            Text(
                                text = if (parsed.isHighRiskSystemTarget) "高风险" else "脱离隔离",
                                color = DiamondRose,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            color = Alabaster,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.8.dp, SwissLine),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = parsed.friendlyTargetName(),
                                    color = InkPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = parsed.targetIdentifierLine(),
                                    fontFamily = AtelierMonoFamily,
                                    color = InkSecondary,
                                    fontSize = 11.5.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Surface(
                            color = DiamondRoseSoft,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.8.dp, DiamondRoseBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (parsed.isHighRiskSystemTarget) {
                                    "唤起本机系统服务将绕过独立代理，并可能读取真机硬件与本机账号导致强关联。"
                                } else {
                                    "跳出外部应用将脱离当前独立代理与指纹隔离环境，可能暴露真实网络。"
                                },
                                color = DiamondRose,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }

                        parsed.fallbackWebUrl?.let { fallbackUrl ->
                            VertexSecondaryButton(
                                text = "网页内打开（保持隔离）",
                                onClick = {
                                    pendingExternalAppPrompt = null
                                    prompt.session.loadUri(fallbackUrl)
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                },
                confirmButton = {
                    VertexPrimaryButton(
                        text = "保持隔离",
                        onClick = { pendingExternalAppPrompt = null }
                    )
                },
                dismissButton = {
                    TextButton(onClick = {
                        pendingExternalAppPrompt = null
                        launchExternalAppIntent(parsed)
                    }) {
                        Text(
                            "仍要唤起本机",
                            color = DiamondRose,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            )
        }

        // ==================== 7. SAFE SHUTDOWN CONFIRMATION ====================
        pendingPermissionPrompt?.let { prompt ->
            AlertDialog(
                onDismissRequest = {
                    prompt.result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                    pendingPermissionPrompt = null
                },
                containerColor = PaperWhite,
                shape = RoundedCornerShape(20.dp),
                title = {
                    Text(
                        prompt.title,
                        fontFamily = AtelierSerifFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = InkPrimary
                    )
                },
                text = {
                    Text(
                        prompt.message,
                        color = InkSecondary,
                        fontSize = 13.5.sp
                    )
                },
                confirmButton = {
                    VertexPrimaryButton(
                        text = "允许",
                        onClick = {
                            prompt.result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW)
                            pendingPermissionPrompt = null
                        }
                    )
                },
                dismissButton = {
                    TextButton(onClick = {
                        prompt.result.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                        pendingPermissionPrompt = null
                    }) {
                        Text("拒绝", color = InkSecondary)
                    }
                }
            )
        }

        // ==================== 6a. HISTORY / BOOKMARKS / PASSWORDS SHEETS ====================
        if (showHistorySheet) {
            BrowserHistorySheet(
                entries = historyEntries.toList(),
                saveHistoryEnabled = saveHistoryEnabled,
                onOpenUrl = { url -> loadUrlInActiveTab(url) },
                onDeleteEntry = { entryId ->
                    runIo {
                        val updated = dataStore.deleteHistoryEntry(entryId)
                        mainHandler.post {
                            historyEntries.clear()
                            historyEntries.addAll(updated)
                            visitedUrlSet.clear()
                            updated.forEach { visitedUrlSet.add(it.url) }
                        }
                    }
                },
                onClearAll = {
                    runIo {
                        dataStore.clearHistory()
                        mainHandler.post {
                            historyEntries.clear()
                            visitedUrlSet.clear()
                            Toast.makeText(this@BrowserActivity, "已清空本环境历史", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onDismiss = { showHistorySheet = false }
            )
        }

        if (showBookmarkSheet) {
            BookmarkManagerSheet(
                profileBookmarks = profileBookmarks.toList(),
                globalBookmarks = globalBookmarks.toList(),
                bookmarksEnabled = enableBookmarks,
                allowEditGlobal = false,
                currentPageTitle = if (tab?.isStartPage == true) "" else tab?.title.orEmpty(),
                currentPageUrl = normalizedActiveUrl,
                initialShowAddForm = openBookmarkAddForm,
                loggedInSiteKeys = loggedInSiteKeys,
                faviconLookup = ::lookupFaviconBitmap,
                onRequestFavicon = ::requestFaviconIfNeeded,
                onOpenUrl = { url -> openQuickAccessSite(url) },
                onUpdateProfileBookmarks = { updated -> updateAndSyncProfileBookmarks(updated) },
                onDismiss = {
                    showBookmarkSheet = false
                    openBookmarkAddForm = false
                }
            )
        }

        if (showPasswordSheet) {
            BrowserPasswordsSheet(
                savedLogins = savedLogins.toList(),
                forbidSavePassword = forbidSavePassword,
                accountLoginUrl = accountLoginUrl,
                accountUsername = accountUsername,
                accountPassword = accountPassword,
                accountTotpSecret = accountTotpSecret,
                onCopyText = { label, text ->
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText(label, text))
                    Toast.makeText(this@BrowserActivity, "已复制$label", Toast.LENGTH_SHORT).show()
                },
                onAddLogin = { origin, username, password ->
                    runIo {
                        val updated = dataStore.upsertLogin(origin = origin, username = username, password = password)
                        mainHandler.post {
                            savedLogins.clear()
                            savedLogins.addAll(updated)
                            Toast.makeText(this@BrowserActivity, "已保存凭据", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onDeleteLogin = { id ->
                    runIo {
                        val updated = dataStore.deleteLogin(id)
                        mainHandler.post {
                            savedLogins.clear()
                            savedLogins.addAll(updated)
                        }
                    }
                },
                onClearAll = {
                    runIo {
                        dataStore.clearLogins()
                        mainHandler.post {
                            savedLogins.clear()
                            Toast.makeText(this@BrowserActivity, "已清空本环境密码", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onDismiss = { showPasswordSheet = false }
            )
        }

        // ==================== 6c. NATIVE LOGIN SAVE / AUTOFILL PROMPTS ====================
        pendingLoginSavePrompt?.let { prompt ->
            val login = prompt.option.value
            val hostLabel = ProfileBrowserDataStore.extractHost(login.origin).ifBlank { login.origin }
            AlertDialog(
                onDismissRequest = {
                    prompt.result.complete(prompt.request.dismiss())
                    pendingLoginSavePrompt = null
                },
                containerColor = PaperWhite,
                shape = RoundedCornerShape(20.dp),
                title = {
                    Text(
                        "保存网站密码",
                        fontFamily = AtelierSerifFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = InkPrimary
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "是否将以下登录凭据保存在本独立环境中？",
                            color = InkSecondary,
                            fontSize = 13.sp
                        )
                        Surface(
                            color = Alabaster,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SwissLine),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = hostLabel,
                                    color = InkPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = login.username.ifBlank { "（无用户名）" },
                                    color = InkSecondary,
                                    fontFamily = AtelierMonoFamily,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "••••••••",
                                    color = InkTertiary,
                                    fontFamily = AtelierMonoFamily,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    VertexPrimaryButton(
                        text = "保存",
                        onClick = {
                            prompt.result.complete(prompt.request.confirm(prompt.option))
                            pendingLoginSavePrompt = null
                        }
                    )
                },
                dismissButton = {
                    TextButton(onClick = {
                        prompt.result.complete(prompt.request.dismiss())
                        pendingLoginSavePrompt = null
                    }) {
                        Text("暂不", color = InkSecondary)
                    }
                }
            )
        }

        if (showCloseConfirm) {
            AlertDialog(
                onDismissRequest = { showCloseConfirm = false },
                containerColor = PaperWhite,
                shape = RoundedCornerShape(20.dp),
                title = {
                    Text(
                        "关闭浏览器环境",
                        fontFamily = AtelierSerifFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = InkPrimary
                    )
                },
                text = {
                    Text(
                        if (keepTabsOnClose) {
                            "自动同步最新 Cookie、保留当前标签页与登录态，随后安全关闭隔离进程。"
                        } else {
                            "自动同步最新 Cookie 与本地登录态，随后安全关闭隔离进程。"
                        },
                        color = InkSecondary,
                        fontSize = 13.5.sp
                    )
                },
                confirmButton = {
                    VertexSecondaryButton(
                        text = "安全关闭",
                        textColor = DiamondRose,
                        borderColor = DiamondRoseBorder,
                        containerColor = DiamondRoseSoft,
                        onClick = {
                            showCloseConfirm = false
                            shutdownProfileProcess()
                        }
                    )
                },
                dismissButton = {
                    TextButton(onClick = { showCloseConfirm = false }) {
                        Text("继续浏览", color = InkSecondary)
                    }
                }
            )
        }
    }

    private fun formatBytes(bytes: Long): String = when {
        bytes < 1024 -> "${bytes}B"
        bytes < 1024 * 1024 -> "${"%.1f".format(bytes / 1024.0)}KB"
        else -> "${"%.2f".format(bytes / (1024.0 * 1024.0))}MB"
    }

    companion object {
        const val ACTION_CLOSE_SLOT = "com.phonebrowser.app.action.CLOSE_BROWSER_SLOT"
        const val EXTRA_SLOT_INDEX = "slot_index"
        const val EXTRA_PROFILE_ID = "profile_id"
        const val EXTRA_PROFILE_NAME = "profile_name"
        const val EXTRA_PROFILE_COLOR = "profile_color"
        const val EXTRA_START_URL = "start_url"
        const val EXTRA_OVERRIDE_URL = "override_url"
        const val EXTRA_EXTRA_URLS = "extra_urls"
        const val EXTRA_SEARCH_ENGINE = "search_engine"
        const val EXTRA_SHOW_WINDOW_NAME = "show_window_name"
        const val EXTRA_NAVIGATE_URL = "navigate_url"
        const val EXTRA_CONFIG_YAML_PATH = "config_yaml_path"
        const val EXTRA_PROFILE_DIR_PATH = "profile_dir_path"
        const val EXTRA_PAYLOAD_JSON = "payload_json"
        const val EXTRA_SAVED_COOKIES_JSON = "saved_cookies_json"
        const val EXTRA_CUSTOM_BOOKMARKS_JSON = "custom_bookmarks_json"
        const val EXTRA_GLOBAL_BOOKMARKS_JSON = "global_bookmarks_json"
        const val EXTRA_ACCOUNT_LOGIN_URL = "account_login_url"
        const val EXTRA_ACCOUNT_USERNAME = "account_username"
        const val EXTRA_ACCOUNT_PASSWORD = "account_password"
        const val EXTRA_ACCOUNT_TOTP_SECRET = "account_totp_secret"
        const val EXTRA_CONTROL_PORT = "control_port"
        const val EXTRA_CONTROL_TOKEN = "control_token"
        const val EXTRA_LAUNCH_SEQ = "launch_seq"
        const val EXTRA_EXIT_IP = "exit_ip"
        const val EXTRA_EXIT_COUNTRY = "exit_country"
        const val EXTRA_EXIT_CITY = "exit_city"
        const val EXTRA_EXIT_LATENCY = "exit_latency"
        const val EXTRA_PROXY_MODE = "proxy_mode"
        const val EXTRA_TARGET_PROFILE_ID = "target_profile_id"
        const val EXTRA_KEEP_TABS_FOR_SUSPEND = "keep_tabs_for_suspend"
        const val EXTRA_IS_WORKSPACE_RESUME = "is_workspace_resume"
        const val EXTRA_WORKSPACE_COUNT = "workspace_count"
    }
}

/**
 * Clean Pure-White Swiss Editorial Start Page with Center Hero Search Pill,
 * Crosshair-framed official-icon AI/Web matrix, direct custom add entry & live flag pill.
 */
@Composable
private fun AtelierStartPageView(
    profileName: String,
    liveStatus: ControlStatusResponse?,
    proxyModeLabel: String,
    searchEngine: SearchEngine,
    sites: List<QuickAccessSite>,
    customBookmarksOnly: Boolean,
    hasCustomAddedSites: Boolean,
    loggedInSiteKeys: Set<String>,
    openTabSiteKeys: Set<String>,
    faviconLookup: (String) -> ImageBitmap?,
    onRequestFavicon: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onSelectSite: (String) -> Unit,
    onAddQuickSite: () -> Unit,
    onManageBookmarks: () -> Unit,
    onOpenShield: () -> Unit
) {
    val flag = remember(liveStatus?.countryCode) { countryCodeToFlagEmoji(liveStatus?.countryCode) }
    val showTrailingAddTile = hasCustomAddedSites || (customBookmarksOnly && sites.isNotEmpty())

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PaperWhite)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 128.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Live Profile & Flag Status Pill
            val statusStr = buildString {
                append(profileName)
                val cc = liveStatus?.countryCode?.takeIf { it.isNotBlank() }
                val city = liveStatus?.city?.takeIf { it.isNotBlank() }
                if (cc != null) {
                    append(" · ")
                    append(cc)
                    if (city != null) append(" $city")
                }
                val lat = liveStatus?.latencyMs ?: -1L
                if (lat > 0) append(" · ${lat}ms")
            }
            Surface(
                color = Alabaster,
                shape = CircleShape,
                border = BorderStroke(1.dp, SwissLine),
                modifier = Modifier.springClickable(haptic = true, onClick = onOpenShield)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (flag != null) {
                        Text(text = flag, fontSize = 13.sp)
                    } else {
                        DiamondDot(color = DiamondEmerald, size = 6.dp)
                    }
                    Text(
                        text = statusStr,
                        color = InkPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(if (hasCustomAddedSites) 24.dp else 28.dp))

            // Editorial Serif Wordmark
            Text(
                text = "PhoneBrowser",
                fontFamily = AtelierSerifFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 31.sp,
                letterSpacing = (-0.6).sp,
                color = InkPrimary
            )

            Spacer(Modifier.height(18.dp))

            // Center Hero Search Pill (replaces subtitle, opens pull-down suggestion drawer)
            Surface(
                color = PaperWhite,
                shape = CircleShape,
                border = BorderStroke(1.dp, Color(0xFFDFDFDF)),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .springClickable(haptic = true, onClick = onOpenSearch)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 16.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.Search,
                        contentDescription = "搜索",
                        tint = InkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "搜索或输入网址",
                        color = InkTertiary,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        color = Alabaster,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, SwissLine)
                    ) {
                        Row(
                            modifier = Modifier
                                .height(30.dp)
                                .padding(horizontal = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            SearchEngineMicroIcon(engine = searchEngine, size = 13.dp)
                            Icon(
                                imageVector = AppIcons.ChevronRight,
                                contentDescription = null,
                                tint = InkTertiary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(if (hasCustomAddedSites) 20.dp else 22.dp))

            // Swiss Quick-Access Matrix framed with Vertex `+` crosshairs
            CrosshairFrame(modifier = Modifier.fillMaxWidth()) {
                SwissCard(
                    shape = RoundedCornerShape(22.dp),
                    containerColor = PaperWhite,
                    shadowElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 15.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(13.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (customBookmarksOnly) "自定义书签" else "快捷访问",
                                color = InkTertiary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            if (!customBookmarksOnly && !hasCustomAddedSites) {
                                Surface(
                                    color = VertexSkySoft,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, Color(0x242563EB)),
                                    modifier = Modifier.springClickable(haptic = true, onClick = onAddQuickSite)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 7.dp, end = 9.dp, top = 3.dp, bottom = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Add,
                                            contentDescription = "添加站点",
                                            tint = VertexSky,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "添加",
                                            color = VertexSky,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "管理 ›",
                                    color = VertexSky,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(onClick = onManageBookmarks)
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }

                        if (customBookmarksOnly && sites.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "暂无自定义书签",
                                    color = InkSecondary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                VertexSecondaryButton(
                                    text = "添加书签",
                                    icon = AppIcons.Add,
                                    onClick = onAddQuickSite
                                )
                            }
                        } else {
                            // Build 4-column rows including optional trailing dashed "添加" tile
                            val displayCells: List<QuickAccessSite?> = buildList {
                                addAll(sites.take(19))
                                if (showTrailingAddTile) add(null)
                            }
                            displayCells.chunked(4).forEach { rowCells ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowCells.forEach { cell ->
                                        if (cell == null) {
                                            // Dashed "+ 添加" tile (approved Board 1 Col 3)
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .springClickable(haptic = true, onClick = onAddQuickSite),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(52.dp)
                                                        .clip(RoundedCornerShape(15.dp))
                                                        .background(Color(0xFFFCFCFB))
                                                        .drawBehind {
                                                            drawRoundRect(
                                                                color = Color(0xFFD2D2CE),
                                                                cornerRadius = CornerRadius(15.dp.toPx(), 15.dp.toPx()),
                                                                style = Stroke(
                                                                    width = 1.dp.toPx(),
                                                                    pathEffect = PathEffect.dashPathEffect(
                                                                        floatArrayOf(4.dp.toPx(), 3.dp.toPx()),
                                                                        0f
                                                                    )
                                                                )
                                                            )
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = AppIcons.Add,
                                                        contentDescription = "添加",
                                                        tint = InkTertiary,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                                Spacer(Modifier.height(6.dp))
                                                Text(
                                                    text = "添加",
                                                    color = InkTertiary,
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        } else {
                                            val siteKey = QuickAccessEngine.siteKeyForUrl(cell.url)
                                            val showLoginPip = siteKey.isNotEmpty() &&
                                                (siteKey in loggedInSiteKeys || siteKey in openTabSiteKeys)
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .springClickable(haptic = true) { onSelectSite(cell.url) },
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                SiteBrandIcon(
                                                    url = cell.url,
                                                    title = cell.label,
                                                    containerSize = 52.dp,
                                                    cornerRadius = 15.dp,
                                                    iconSize = 26.dp,
                                                    showLoginPip = showLoginPip,
                                                    faviconBitmap = faviconLookup(cell.url),
                                                    onRequestFavicon = onRequestFavicon
                                                )
                                                Spacer(Modifier.height(6.dp))
                                                Text(
                                                    text = cell.label,
                                                    color = InkSecondary,
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    repeat(4 - rowCells.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        InsetDivider(startIndent = 0.dp)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenShield)
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DiamondDot(color = DiamondEmerald, size = 5.5.dp)
                                Text("实时出口", color = InkSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = liveStatus?.exitIp?.takeIf { it.isNotBlank() } ?: proxyModeLabel.ifBlank { "直连" },
                                    color = InkPrimary,
                                    fontFamily = AtelierMonoFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(Modifier.width(2.dp))
                                Icon(AppIcons.ChevronRight, contentDescription = null, tint = InkTertiary, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Clean Pure-Light 2-Column Mobile Browser Multi-Tab Grid (Safari style) with official site icons.
 */
@Composable
private fun AtelierTabGridOverlay(
    profileName: String,
    liveStatus: ControlStatusResponse?,
    tabs: List<BrowserTabItem>,
    activeIndex: Int,
    faviconLookup: (String) -> ImageBitmap?,
    onRequestFavicon: (String) -> Unit,
    onSelectTab: (Int) -> Unit,
    onCloseTab: (Int) -> Unit,
    onNewTab: () -> Unit,
    onDone: () -> Unit
) {
    val flag = remember(liveStatus?.countryCode) { countryCodeToFlagEmoji(liveStatus?.countryCode) }
    val miniBrandResIds = remember {
        QuickAccessEngine.defaultQuickAccessSites.mapNotNull { site ->
            QuickAccessEngine.matchBuiltInBrand(site.url)?.let(::builtInBrandDrawableRes)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF6F6F7))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (flag != null) {
                        Text(text = flag, fontSize = 15.sp)
                    } else {
                        DiamondDot(color = DiamondEmerald, size = 6.5.dp)
                    }
                    Text(
                        text = profileName,
                        fontFamily = AtelierSerifFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val ipTag = liveStatus?.exitIp?.takeIf { it.isNotBlank() }?.let {
                    "${liveStatus.countryCode.ifBlank { "IP" }} $it"
                } ?: "隔离中"
                Surface(
                    color = PaperWhite,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, SwissLine)
                ) {
                    Text(
                        text = ipTag,
                        color = InkSecondary,
                        fontFamily = AtelierMonoFamily,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // 2-Column Visual Tab Grid
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                itemsIndexed(tabs, key = { _, item -> item.id }) { idx, item ->
                    val isActive = idx == activeIndex
                    Surface(
                        color = PaperWhite,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(
                            width = if (isActive) 1.5.dp else 1.dp,
                            color = if (isActive) VertexSky else SwissLine
                        ),
                        shadowElevation = if (isActive) 8.dp else 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(198.dp)
                            .animateItem()
                            .springClickable(haptic = true) { onSelectTab(idx) }
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Card Title Bar with 18dp Official Site Icon
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SiteBrandIcon(
                                    url = item.url,
                                    title = item.title,
                                    containerSize = 18.dp,
                                    cornerRadius = 5.dp,
                                    iconSize = if (item.isStartPage) 11.dp else 12.dp,
                                    isStartPage = item.isStartPage,
                                    faviconBitmap = if (item.isStartPage) null else faviconLookup(item.url),
                                    onRequestFavicon = onRequestFavicon
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (item.isStartPage) "起始页" else item.title.ifBlank { "新标签页" },
                                    color = InkPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x10171717))
                                        .clickable { onCloseTab(idx) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Close,
                                        contentDescription = "关闭标签",
                                        tint = InkSecondary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }

                            // Card Miniature Preview Body
                            if (item.isStartPage) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp)
                                        .padding(bottom = 8.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Alabaster)
                                        .border(0.7.dp, SwissLineSoft, RoundedCornerShape(12.dp))
                                        .padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        "PhoneBrowser",
                                        fontFamily = AtelierSerifFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = InkPrimary
                                    )
                                    Spacer(Modifier.height(7.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.78f)
                                            .height(11.dp)
                                            .clip(CircleShape)
                                            .background(PaperWhite)
                                            .border(0.7.dp, SwissLine, CircleShape)
                                    )
                                    Spacer(Modifier.height(7.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        miniBrandResIds.chunked(4).forEach { rowRes ->
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                rowRes.forEach { resId ->
                                                    Box(
                                                        modifier = Modifier
                                                            .size(15.dp)
                                                            .clip(RoundedCornerShape(4.dp))
                                                            .background(PaperWhite)
                                                            .border(0.7.dp, SwissLine, RoundedCornerShape(4.dp)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Image(
                                                            painter = painterResource(id = resId),
                                                            contentDescription = null,
                                                            modifier = Modifier.size(8.5.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp)
                                        .padding(bottom = 8.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Alabaster)
                                        .border(0.7.dp, SwissLineSoft, RoundedCornerShape(12.dp))
                                        .padding(11.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text(
                                            text = runCatching { Uri.parse(item.url).host.orEmpty().removePrefix("www.") }.getOrDefault(item.url),
                                            color = InkTertiary,
                                            fontFamily = AtelierMonoFamily,
                                            fontSize = 10.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.title,
                                            color = InkPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.65f)
                                            .height(4.dp)
                                            .clip(CircleShape)
                                            .background(if (isActive) Color(0x3D2563EB) else SwissLine)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Safari-style Tab Control Bar (+ | N 个标签页 | 完成)
            Surface(
                color = PaperWhite,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                border = BorderStroke(1.dp, SwissLine),
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Alabaster)
                            .border(1.dp, SwissLine, CircleShape)
                            .springClickable(haptic = true, onClick = onNewTab),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(AppIcons.Add, contentDescription = "新标签", tint = InkPrimary, modifier = Modifier.size(19.dp))
                    }

                    Text(
                        text = "${tabs.size} 个标签页",
                        color = InkPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Text(
                        text = "完成",
                        color = VertexSky,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onDone)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

/**
 * Mobile-browser pull-down search suggestion drawer (approved Board 1 Col 4):
 * dimmed frosted backdrop + top-anchored rounded drawer + 32dp official site icons + status badges.
 */
@Composable
private fun AddressSearchOverlay(
    visible: Boolean,
    initialUrl: String,
    sites: List<QuickAccessSite>,
    customBookmarksOnly: Boolean,
    historyEntries: List<BrowserHistoryEntry>,
    saveHistoryEnabled: Boolean,
    loggedInSiteKeys: Set<String>,
    openTabSiteKeys: Set<String>,
    openTabCanonicalUrls: Set<String>,
    faviconLookup: (String) -> ImageBitmap?,
    onRequestFavicon: (String) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onSelectSite: (String) -> Unit,
    onSelectHistory: (String) -> Unit,
    onManageBookmarks: () -> Unit,
    onOpenHistory: () -> Unit,
    onDismiss: () -> Unit
) {
    // 1. Dimmed backdrop scrim (tap outside drawer to dismiss)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x2A171717))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
    }

    // 2. Smooth top-down pull-down rounded suggestion drawer
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            initialOffsetY = { -it },
            animationSpec = tween(220, easing = FastOutSlowInEasing)
        ) + fadeIn(tween(160)),
        exit = slideOutVertically(
            targetOffsetY = { -it },
            animationSpec = tween(170, easing = FastOutSlowInEasing)
        ) + fadeOut(tween(140))
    ) {
        var queryField by remember(initialUrl) {
            mutableStateOf(
                TextFieldValue(
                    text = initialUrl,
                    selection = TextRange(0, initialUrl.length)
                )
            )
        }
        var hasEditedQuery by remember(initialUrl) { mutableStateOf(false) }
        val query = queryField.text
        val effectiveFilterQuery = if (hasEditedQuery) query else ""
        val focusRequester = remember { FocusRequester() }
        var verticalDragAccum by remember { mutableFloatStateOf(0f) }
        val urlSelectionColors = remember {
            TextSelectionColors(
                handleColor = VertexSky,
                backgroundColor = VertexSky.copy(alpha = 0.22f)
            )
        }

        LaunchedEffect(initialUrl) {
            delay(80)
            runCatching { focusRequester.requestFocus() }
            if (initialUrl.isNotEmpty() && !hasEditedQuery) {
                queryField = TextFieldValue(
                    text = initialUrl,
                    selection = TextRange(0, initialUrl.length)
                )
            }
        }

        val historySuggestions = remember(historyEntries, effectiveFilterQuery, saveHistoryEnabled) {
            if (!saveHistoryEnabled) emptyList()
            else ProfileBrowserDataStore.rankHistorySuggestions(
                entries = historyEntries,
                rawQuery = effectiveFilterQuery,
                limit = if (effectiveFilterQuery.isBlank()) 4 else 6
            )
        }
        val filteredSites = remember(sites, effectiveFilterQuery) {
            val q = effectiveFilterQuery.trim().lowercase(Locale.ROOT)
            if (q.isEmpty()) sites.take(12)
            else sites.filter {
                it.label.lowercase(Locale.ROOT).contains(q) || it.url.lowercase(Locale.ROOT).contains(q)
            }.take(8)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Surface(
                color = Color(0xFCFFFFFF),
                shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
                border = BorderStroke(1.dp, SwissLine),
                shadowElevation = 16.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Input Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(CircleShape)
                                .background(Alabaster)
                                .border(1.2.dp, InkPrimary, CircleShape)
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(AppIcons.Search, contentDescription = null, tint = InkSecondary, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (query.isEmpty()) {
                                    Text("搜索或输入网址", color = InkTertiary, fontSize = 14.sp)
                                }
                                CompositionLocalProvider(LocalTextSelectionColors provides urlSelectionColors) {
                                    BasicTextField(
                                        value = queryField,
                                        onValueChange = { updated ->
                                            val textChanged = updated.text != queryField.text
                                            queryField = updated
                                            if (textChanged) {
                                                hasEditedQuery = true
                                            }
                                        },
                                        singleLine = true,
                                        textStyle = TextStyle(color = InkPrimary, fontSize = 14.sp),
                                        cursorBrush = SolidColor(VertexSky),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                        keyboardActions = KeyboardActions(onGo = {
                                            if (queryField.text.isNotBlank()) onSubmitQuery(queryField.text)
                                        }),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(focusRequester)
                                    )
                                }
                            }
                            if (query.isNotEmpty()) {
                                Icon(
                                    imageVector = AppIcons.Close,
                                    contentDescription = "清空",
                                    tint = InkTertiary,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable {
                                            queryField = TextFieldValue("")
                                            hasEditedQuery = false
                                        }
                                )
                            }
                        }
                        Text(
                            text = "取消",
                            color = InkSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clickable(onClick = onDismiss)
                                .padding(horizontal = 4.dp, vertical = 6.dp)
                        )
                    }

                    // Scrollable Suggestion Lists (hugs content when short, shrinks cleanly above IME)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(max = 500.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        if (historySuggestions.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (effectiveFilterQuery.isBlank()) "最近浏览" else "历史联想",
                                    color = InkTertiary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "全部历史 ›",
                                    color = VertexSky,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(onClick = onOpenHistory)
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                            SwissCard(shape = RoundedCornerShape(16.dp)) {
                                historySuggestions.forEachIndexed { idx, entry ->
                                    if (idx > 0) InsetDivider()
                                    val canonicalEntry = ProfileBrowserDataStore.canonicalizeHttpUrlForMatch(entry.url)
                                    val isExactOpen = canonicalEntry != null && canonicalEntry in openTabCanonicalUrls
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onSelectHistory(entry.url) }
                                            .padding(horizontal = 13.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        SiteBrandIcon(
                                            url = entry.url,
                                            title = entry.title,
                                            containerSize = 32.dp,
                                            cornerRadius = 9.dp,
                                            iconSize = 18.dp,
                                            faviconBitmap = faviconLookup(entry.url),
                                            onRequestFavicon = onRequestFavicon
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                        ) {
                                            Text(
                                                text = entry.title.ifBlank { ProfileBrowserDataStore.extractHost(entry.url) },
                                                color = InkPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = entry.url.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/'),
                                                color = InkTertiary,
                                                fontFamily = AtelierMonoFamily,
                                                fontSize = 10.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (isExactOpen) {
                                            Surface(
                                                color = VertexSkySoft,
                                                shape = CircleShape
                                            ) {
                                                Text(
                                                    text = "已打开",
                                                    color = VertexSky,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = AppIcons.NorthWest,
                                                contentDescription = null,
                                                tint = Color(0xFFB4B4B4),
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (filteredSites.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (customBookmarksOnly) "自定义书签" else "快捷访问",
                                    color = InkTertiary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "管理 ›",
                                    color = VertexSky,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(onClick = onManageBookmarks)
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                            SwissCard(shape = RoundedCornerShape(16.dp)) {
                                filteredSites.forEachIndexed { idx, site ->
                                    if (idx > 0) InsetDivider()
                                    val siteKey = QuickAccessEngine.siteKeyForUrl(site.url)
                                    val isOpen = siteKey.isNotEmpty() && siteKey in openTabSiteKeys
                                    val isLoggedIn = !isOpen && siteKey.isNotEmpty() && siteKey in loggedInSiteKeys
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onSelectSite(site.url) }
                                            .padding(horizontal = 13.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        SiteBrandIcon(
                                            url = site.url,
                                            title = site.label,
                                            containerSize = 32.dp,
                                            cornerRadius = 9.dp,
                                            iconSize = 18.dp,
                                            faviconBitmap = faviconLookup(site.url),
                                            onRequestFavicon = onRequestFavicon
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                        ) {
                                            Text(
                                                text = site.label,
                                                color = InkPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = site.url.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/'),
                                                color = InkTertiary,
                                                fontFamily = AtelierMonoFamily,
                                                fontSize = 10.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        when {
                                            isOpen -> {
                                                Surface(
                                                    color = VertexSkySoft,
                                                    shape = CircleShape
                                                ) {
                                                    Text(
                                                        text = "已打开",
                                                        color = VertexSky,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            isLoggedIn -> {
                                                Surface(
                                                    color = DiamondEmeraldSoft,
                                                    shape = CircleShape
                                                ) {
                                                    Text(
                                                        text = "已登录",
                                                        color = DiamondEmeraldText,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Bottom pull-up handle pill (swipe up or tap to collapse drawer)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                detectVerticalDragGestures(
                                    onDragEnd = {
                                        if (verticalDragAccum < -36.dp.toPx()) {
                                            onDismiss()
                                        }
                                        verticalDragAccum = 0f
                                    },
                                    onDragCancel = { verticalDragAccum = 0f },
                                    onVerticalDrag = { _, dragAmount ->
                                        verticalDragAccum += dragAmount
                                    }
                                )
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDismiss
                            )
                            .padding(top = 2.dp, bottom = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(36.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFDCDCD8))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SafariToolbarIcon(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) InkPrimary else Color(0xFFCCCCCC),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun ShieldActionTile(
    icon: ImageVector,
    label: String,
    highlighted: Boolean = false,
    isDanger: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = when {
        isDanger -> DiamondRoseSoft
        highlighted -> VertexSkySoft
        else -> Alabaster
    }
    val border = when {
        isDanger -> DiamondRoseBorder
        highlighted -> Color(0x402563EB)
        else -> SwissLine
    }
    val tint = when {
        isDanger -> DiamondRose
        highlighted -> VertexSky
        else -> InkPrimary
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(14.dp))
            .springClickable(haptic = true, onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(19.dp))
        Text(text = label, color = tint, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
    }
}
