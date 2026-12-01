package com.phonebrowser.app.browser

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.LocaleList
import android.os.Looper
import android.os.Process
import android.system.Os
import android.util.Log
import android.widget.Toast
import java.util.Locale
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBackIos
import androidx.compose.material.icons.automirrored.outlined.ArrowForwardIos
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sync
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.phonebrowser.app.data.model.DeviceTemplates
import com.phonebrowser.app.data.model.GeoSpoofMode
import com.phonebrowser.app.data.model.RuntimePayloadForExtension
import com.phonebrowser.app.data.model.SearchEngine
import com.phonebrowser.app.proxy.ControlStatusResponse
import com.phonebrowser.app.ui.components.AtelierMotion
import com.phonebrowser.app.ui.components.CompactTextField
import com.phonebrowser.app.ui.components.CountryFlagBadge
import com.phonebrowser.app.ui.components.CrosshairFrame
import com.phonebrowser.app.ui.components.DiamondDot
import com.phonebrowser.app.ui.components.InsetDivider
import com.phonebrowser.app.ui.components.LiquidGlassSurface
import com.phonebrowser.app.ui.components.SwissCard
import com.phonebrowser.app.ui.components.VertexPrimaryButton
import com.phonebrowser.app.ui.components.VertexSecondaryButton
import com.phonebrowser.app.ui.components.countryCodeToFlagEmoji
import com.phonebrowser.app.ui.components.springClickable
import com.phonebrowser.app.ui.theme.Alabaster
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
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebRequestError
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit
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
    val isLoading: Boolean = false
)

private data class StartPageBookmark(
    val code: String,
    val label: String,
    val url: String,
    val accent: Color
)

private data class PendingPermissionPrompt(
    val host: String,
    val title: String,
    val message: String,
    val result: GeckoResult<Int>
)

open class BrowserActivity : ComponentActivity() {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val controlHttp = OkHttpClient.Builder()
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
    private var proxyModeLabel: String = "直连"
    private var initialSavedCookies: String = ""
    private var initialStartUrl: String = "https://browserleaks.com/ip"
    private var initialExtraUrls: List<String> = emptyList()
    private var activeSearchEngine: SearchEngine = SearchEngine.GOOGLE
    private var showWindowNameInBar: Boolean = true

    private val tabs = mutableStateListOf<BrowserTabItem>()
    private var activeTabIndex by mutableIntStateOf(0)
    private var currentPayload by mutableStateOf<RuntimePayloadForExtension?>(null)
    private var liveStatus by mutableStateOf<ControlStatusResponse?>(null)
    private var isRotatingIp by mutableStateOf(false)
    private var isEngineReady by mutableStateOf(false)
    private var extensionApplied by mutableStateOf(false)
    private var extensionInitFailed by mutableStateOf(false)
    private var extensionInitError by mutableStateOf<String?>(null)
    private var cookieDialogText by mutableStateOf("")
    private var cookieStatusMsg by mutableStateOf<String?>(null)
    private var pendingPermissionPrompt by mutableStateOf<PendingPermissionPrompt?>(null)
    private var isBottomBarCollapsed by mutableStateOf(false)
    private var lastScrollY: Int = 0
    private var pendingStartUrlLoaded = false
    private var pendingNavigationUrl: String? = null
    private var shuttingDown = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private var extensionGuardRunnable: Runnable? = null
    private var extensionRetryRunnable: Runnable? = null

    private val closeSlotReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_CLOSE_SLOT) {
                shutdownProfileProcess()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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

        slotIndex = intent.getIntExtra(EXTRA_SLOT_INDEX, 0)
        profileId = intent.getStringExtra(EXTRA_PROFILE_ID).orEmpty()
        profileName = intent.getStringExtra(EXTRA_PROFILE_NAME).orEmpty().ifBlank { "环境" }
        profileColor = intent.getLongExtra(EXTRA_PROFILE_COLOR, 0xFF2563EB)
        initialStartUrl = intent.getStringExtra(EXTRA_START_URL).orEmpty().ifBlank { "https://browserleaks.com/ip" }
        initialExtraUrls = intent.getStringArrayListExtra(EXTRA_EXTRA_URLS)?.filter { it.isNotBlank() }.orEmpty()
        activeSearchEngine = runCatching {
            SearchEngine.valueOf(intent.getStringExtra(EXTRA_SEARCH_ENGINE).orEmpty())
        }.getOrDefault(SearchEngine.GOOGLE)
        showWindowNameInBar = intent.getBooleanExtra(EXTRA_SHOW_WINDOW_NAME, true)
        val configYamlPath = intent.getStringExtra(EXTRA_CONFIG_YAML_PATH).orEmpty()
        val payloadJsonStr = intent.getStringExtra(EXTRA_PAYLOAD_JSON).orEmpty()
        initialSavedCookies = intent.getStringExtra(EXTRA_SAVED_COOKIES_JSON).orEmpty()
        controlPort = intent.getIntExtra(EXTRA_CONTROL_PORT, -1)
        controlToken = intent.getStringExtra(EXTRA_CONTROL_TOKEN).orEmpty()
        proxyModeLabel = intent.getStringExtra(EXTRA_PROXY_MODE).orEmpty()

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
            latencyMs = initialLatency
        )

        @Suppress("DEPRECATION")
        setTaskDescription(ActivityManager.TaskDescription("PB · $profileName"))

        currentPayload?.effectiveTimezone?.takeIf { it.isNotBlank() }?.let { tz ->
            runCatching { Os.setenv("TZ", tz, true) }
        }

        // Isolate JVM & Android LocaleList inside :browser0 BEFORE GeckoRuntime starts
        // so the host phone's system locale (e.g. zh-CN) NEVER leaks into navigator.languages
        // or SpiderMonkey Intl (with intl.regional_prefs.use_os_locales=true)!
        val effLangs = currentPayload?.effectiveLanguages?.filter { it.isNotBlank() }.orEmpty()
        val displayLang = currentPayload?.effectiveDisplayLanguage?.takeIf { it.isNotBlank() }
        val orderedProcessLocales = buildList {
            if (displayLang != null) add(displayLang)
            effLangs.forEach { lang ->
                if (none { it.equals(lang, ignoreCase = true) }) add(lang)
            }
        }
        if (orderedProcessLocales.isNotEmpty()) {
            runCatching {
                val primary = Locale.forLanguageTag(orderedProcessLocales.first())
                Locale.setDefault(primary)
                val list = LocaleList.forLanguageTags(orderedProcessLocales.joinToString(","))
                LocaleList.setDefault(list)
                val cfg = resources.configuration
                cfg.setLocales(list)
                @Suppress("DEPRECATION")
                resources.updateConfiguration(cfg, resources.displayMetrics)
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val navUrl = intent.getStringExtra(EXTRA_NAVIGATE_URL)
        if (!navUrl.isNullOrBlank()) {
            if (extensionApplied) {
                loadUrlInActiveTab(navUrl)
            } else {
                pendingNavigationUrl = navUrl
            }
        }
    }

    private fun initGeckoRuntime(configYamlPath: String) {
        val builder = GeckoRuntimeSettings.Builder()
            .consoleOutput(true)
            .javaScriptEnabled(true)
            .automaticFontSizeAdjustment(false)
            .remoteDebuggingEnabled(false)

        val effLangs = currentPayload?.effectiveLanguages?.filter { it.isNotBlank() }.orEmpty()
        if (effLangs.isNotEmpty()) {
            builder.locales(effLangs.toTypedArray())
        }

        if (configYamlPath.isNotBlank()) {
            builder.configFilePath(configYamlPath)
        }

        val runtime = GeckoRuntime.create(this, builder.build())
        geckoRuntime = runtime
        installBuiltInFingerprintExtension(runtime)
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
                        if (nativeExtPort == p) nativeExtPort = null
                    }
                })
                pushConfigToExtension()
            }
        }, "phonebrowser")
    }

    private fun ensureBlankBootstrapSession() {
        if (tabs.isEmpty() && geckoRuntime != null) {
            // Open an empty GeckoSession with NO loadUri() (zero network traffic!) so GeckoView
            // fires browser-delayed-startup-finished and wakes already-installed extensions on 2nd+ launches.
            createNewTab(url = null, isStartPage = true, switchToIt = true)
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
                if (!pendingStartUrlLoaded) {
                    if (initialSavedCookies.isNotBlank()) {
                        sendImportCookies(initialSavedCookies)
                    }
                    openInitialTabIfNeeded()
                }
                pendingNavigationUrl?.let { queued ->
                    pendingNavigationUrl = null
                    loadUrlInActiveTab(queued)
                }
            }
            "COOKIES_EXPORTED" -> {
                if (obj.optBoolean("ok")) {
                    val cJson = obj.optString("cookiesJson", "[]")
                    val cnt = obj.optInt("count", 0)
                    cookieDialogText = cJson
                    cookieStatusMsg = "已提取 $cnt 条 Cookie"
                    persistCookiesToMainProcess(cJson)
                } else {
                    cookieStatusMsg = "导出失败: ${obj.optString("error")}"
                }
            }
            "COOKIES_IMPORTED" -> {
                if (obj.optBoolean("ok")) {
                    val cnt = obj.optInt("count", 0)
                    cookieStatusMsg = "已写入 $cnt 条 Cookie，刷新生效"
                } else {
                    cookieStatusMsg = "导入失败: ${obj.optString("error")}"
                }
            }
        }
    }

    private fun openInitialTabIfNeeded() {
        if (pendingStartUrlLoaded) return
        pendingStartUrlLoaded = true
        val existingBootstrap = tabs.firstOrNull()
        if (existingBootstrap != null && existingBootstrap.isStartPage && existingBootstrap.url.isBlank()) {
            loadUrlInActiveTab(initialStartUrl)
        } else {
            createNewTab(url = initialStartUrl, isStartPage = false, switchToIt = true)
        }
        initialExtraUrls.forEach { extraUrl ->
            createNewTab(url = extraUrl, isStartPage = false, switchToIt = false)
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
                if (!newUrl.isNullOrBlank() && newUrl != "about:blank") {
                    updateTab(tabId) { it.copy(url = newUrl, isStartPage = false) }
                }
            }

            override fun onCanGoBack(s: GeckoSession, canGoBack: Boolean) {
                updateTab(tabId) { it.copy(canGoBack = canGoBack) }
            }

            override fun onCanGoForward(s: GeckoSession, canGoForward: Boolean) {
                updateTab(tabId) { it.copy(canGoForward = canGoForward) }
            }

            override fun onNewSession(s: GeckoSession, uri: String): GeckoResult<GeckoSession> {
                val child = createChildSession(uri)
                return GeckoResult.fromValue(child)
            }

            override fun onLoadError(
                s: GeckoSession,
                uri: String?,
                error: WebRequestError
            ): GeckoResult<String>? {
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
                    <p class="tip">当前代理节点异常，系统已阻断直连以防真实 IP 泄漏。可点击底部「换 IP」切换新节点或刷新重试。</p>
                    </div></body></html>
                """.trimIndent()
                val encoded = android.util.Base64.encodeToString(html.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
                return GeckoResult.fromValue("data:text/html;charset=utf-8;base64,$encoded")
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onProgressChange(s: GeckoSession, progress: Int) {
                updateTab(tabId) { it.copy(progress = progress, isLoading = progress in 1..99) }
            }

            override fun onPageStart(s: GeckoSession, pageUrl: String) {
                if (pageUrl != "about:blank") {
                    isBottomBarCollapsed = false
                    lastScrollY = 0
                    updateTab(tabId) { it.copy(url = pageUrl, isStartPage = false, isLoading = true, progress = 12) }
                }
            }

            override fun onPageStop(s: GeckoSession, success: Boolean) {
                updateTab(tabId) { it.copy(isLoading = false, progress = 100) }
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(s: GeckoSession, title: String?) {
                if (!title.isNullOrBlank()) {
                    updateTab(tabId) { it.copy(title = title) }
                }
            }
        }

        session.scrollDelegate = object : GeckoSession.ScrollDelegate {
            override fun onScrollChanged(session: GeckoSession, scrollX: Int, scrollY: Int) {
                val cur = activeTab()
                if (cur?.id != tabId || cur.isStartPage) return
                val delta = scrollY - lastScrollY
                if (scrollY > 120 && delta > 32) {
                    isBottomBarCollapsed = true
                } else if (delta < -22 || scrollY < 40) {
                    isBottomBarCollapsed = false
                }
                lastScrollY = scrollY
            }
        }

        session.permissionDelegate = object : GeckoSession.PermissionDelegate {
            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission
            ): GeckoResult<Int> {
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

    private fun createNewTab(url: String?, isStartPage: Boolean = false, switchToIt: Boolean = true) {
        val runtime = geckoRuntime ?: return
        val ua = currentPayload?.fingerprint?.userAgent.orEmpty()
        val sessionSettings = GeckoSessionSettings.Builder()
            .usePrivateMode(false)
            .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
            .apply {
                if (ua.isNotBlank()) userAgentOverride(ua)
            }
            .build()

        val session = GeckoSession(sessionSettings)
        val tabId = UUID.randomUUID().toString()
        attachSessionDelegates(session, tabId)
        session.open(runtime)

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
            geckoViewRef?.setSession(session)
        }
        if (!isStartPage && normalized.isNotBlank()) {
            session.loadUri(normalized)
        }
    }

    private fun createChildSession(uri: String): GeckoSession {
        val runtime = geckoRuntime!!
        val ua = currentPayload?.fingerprint?.userAgent.orEmpty()
        val settings = GeckoSessionSettings.Builder()
            .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
            .apply { if (ua.isNotBlank()) userAgentOverride(ua) }
            .build()
        val child = GeckoSession(settings)
        val tabId = UUID.randomUUID().toString()
        attachSessionDelegates(child, tabId)
        tabs.add(BrowserTabItem(id = tabId, session = child, title = "新窗口", url = uri, isStartPage = false))
        activeTabIndex = tabs.lastIndex
        isBottomBarCollapsed = false
        geckoViewRef?.setSession(child)
        return child
    }

    private fun loadUrlInActiveTab(rawInput: String) {
        val cur = activeTab() ?: return
        val target = normalizeUrl(rawInput)
        isBottomBarCollapsed = false
        updateTab(cur.id) { it.copy(url = target, isStartPage = false, isLoading = true, progress = 10) }
        cur.session.loadUri(target)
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
            activeTabIndex = index
            isBottomBarCollapsed = false
            lastScrollY = 0
            geckoViewRef?.setSession(tabs[index].session)
        }
    }

    private fun closeTab(index: Int) {
        if (index !in tabs.indices) return
        val removed = tabs.removeAt(index)
        runCatching { removed.session.close() }
        if (tabs.isEmpty()) {
            createNewTab(url = null, isStartPage = true, switchToIt = true)
        } else {
            val nextIdx = index.coerceAtMost(tabs.lastIndex)
            switchToTab(nextIdx)
        }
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

    private suspend fun triggerDynamicIpRotate(reloadPage: Boolean) {
        if (controlPort <= 0 || isRotatingIp) return
        isRotatingIp = true
        val resp = withContext(Dispatchers.IO) {
            runCatching {
                val encId = URLEncoder.encode(profileId, "UTF-8")
                val req = Request.Builder()
                    .url("http://127.0.0.1:$controlPort/rotate?profileId=$encId")
                    .header("X-PB-Token", controlToken)
                    .post("".toRequestBody("application/json".toMediaType()))
                    .build()
                controlHttp.newCall(req).execute().use { r ->
                    json.decodeFromString<ControlStatusResponse>(r.body?.string().orEmpty())
                }
            }.getOrNull()
        }
        isRotatingIp = false

        if (resp != null) {
            liveStatus = resp
            if (!resp.updatedPayloadJson.isNullOrBlank()) {
                runCatching {
                    currentPayload = json.decodeFromString<RuntimePayloadForExtension>(resp.updatedPayloadJson)
                    pushConfigToExtension()
                }
            }
            if (resp.ok) {
                Toast.makeText(
                    this,
                    "已切换 IP · ${resp.exitIp} (${resp.countryCode})",
                    Toast.LENGTH_SHORT
                ).show()
                if (reloadPage && activeTab()?.isStartPage == false) {
                    activeTab()?.session?.reload()
                }
            } else {
                Toast.makeText(
                    this,
                    "换IP失败: ${resp.lastError ?: "请检查动态代理配置"}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun sendExportCookies() {
        val port = nativeExtPort
        if (port == null) {
            cookieStatusMsg = "指纹扩展尚未连接"
            return
        }
        cookieStatusMsg = "正在提取 Cookie..."
        port.postMessage(JSONObject().apply {
            put("type", "EXPORT_COOKIES")
            put("requestId", UUID.randomUUID().toString())
        })
    }

    private fun sendImportCookies(cookiesJson: String) {
        val port = nativeExtPort
        if (port == null) {
            cookieStatusMsg = "指纹扩展尚未连接"
            return
        }
        cookieStatusMsg = "正在写入 Cookie..."
        port.postMessage(JSONObject().apply {
            put("type", "IMPORT_COOKIES")
            put("requestId", UUID.randomUUID().toString())
            put("cookiesJson", cookiesJson)
        })
        persistCookiesToMainProcess(cookiesJson)
    }

    private fun persistCookiesToMainProcess(cookiesJson: String) {
        if (controlPort <= 0) return
        Thread {
            runCatching {
                val encId = URLEncoder.encode(profileId, "UTF-8")
                val req = Request.Builder()
                    .url("http://127.0.0.1:$controlPort/save_cookies?profileId=$encId")
                    .header("X-PB-Token", controlToken)
                    .post(cookiesJson.toRequestBody("application/json".toMediaType()))
                    .build()
                controlHttp.newCall(req).execute().close()
            }
        }.start()
    }

    private fun notifySlotClosedSync() {
        if (controlPort <= 0) return
        val t = Thread {
            runCatching {
                val encId = URLEncoder.encode(profileId, "UTF-8")
                val req = Request.Builder()
                    .url("http://127.0.0.1:$controlPort/slot_closed?profileId=$encId&slot=$slotIndex")
                    .header("X-PB-Token", controlToken)
                    .post("".toRequestBody("application/json".toMediaType()))
                    .build()
                controlHttp.newCall(req).execute().close()
            }
        }
        t.start()
        runCatching { t.join(1200) }
    }

    private fun shutdownProfileProcess() {
        if (shuttingDown) return
        shuttingDown = true
        pendingPermissionPrompt?.result?.complete(
            GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
        )
        pendingPermissionPrompt = null
        cancelExtensionBootTimers()
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(closeSlotReceiver) }
        tabs.forEach { runCatching { it.session.close() } }
        tabs.clear()
        notifySlotClosedSync()
        runCatching { geckoRuntime?.shutdown() }
        finishAndRemoveTask()
        Handler(Looper.getMainLooper()).postDelayed({
            Process.killProcess(Process.myPid())
        }, 250)
    }

    override fun onDestroy() {
        super.onDestroy()
        cancelExtensionBootTimers()
        mainHandler.removeCallbacksAndMessages(null)
        if (!shuttingDown) {
            notifySlotClosedSync()
            runCatching { geckoRuntime?.shutdown() }
            Process.killProcess(Process.myPid())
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
        var showTabsGrid by remember { mutableStateOf(false) }
        var showAddressOverlay by remember { mutableStateOf(false) }
        var showCookieDialog by remember { mutableStateOf(false) }
        var showCloseConfirm by remember { mutableStateOf(false) }
        var showCheckSitesInSheet by remember { mutableStateOf(false) }
        var showFpDetailsInSheet by remember { mutableStateOf(false) }

        val rotateAnim = remember { Animatable(0f) }

        LaunchedEffect(showInspector) {
            while (showInspector) {
                fetchControlStatus()?.let { liveStatus = it }
                delay(2000)
            }
        }

        BackHandler {
            when {
                showAddressOverlay -> showAddressOverlay = false
                showTabsGrid -> showTabsGrid = false
                showInspector -> showInspector = false
                tab != null && !tab.isStartPage && tab.canGoBack -> tab.session.goBack()
                else -> showCloseConfirm = true
            }
        }

        val quickBookmarks = remember {
            listOf(
                StartPageBookmark("BL", "BrowserLeaks", "https://browserleaks.com/ip", InkPrimary),
                StartPageBookmark("PS", "Pixelscan", "https://pixelscan.net", VertexSky),
                StartPageBookmark("IP", "Iphey", "https://iphey.com", DiamondEmerald),
                StartPageBookmark("CJ", "CreepJS", "https://abrahamjuliot.github.io/creepjs/", DiamondViolet),
                StartPageBookmark("WH", "Whoer", "https://whoer.net", VertexSky),
                StartPageBookmark("TT", "TikTok", "https://www.tiktok.com", InkPrimary),
                StartPageBookmark("AZ", "Amazon", "https://www.amazon.com", DiamondAmber),
                StartPageBookmark("G", "Google", "https://www.google.com", VertexSky)
            )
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
                                    geckoViewRef = gv
                                    activeTab()?.session?.let { gv.setSession(it) }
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
                            bookmarks = quickBookmarks,
                            onSelectUrl = { loadUrlInActiveTab(it) },
                            onOpenShield = { showInspector = true }
                        )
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
                                    Text(
                                        text = if (!isEngineReady) "正在启动独立隔离内核" else "正在注入指纹隔离层",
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
                isRotatingIp -> "..."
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
                            imageVector = Icons.Outlined.Lock,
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
                                        imageVector = Icons.Outlined.Lock,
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
                                    imageVector = if (tab?.isLoading == true) Icons.Outlined.Close else Icons.Outlined.Refresh,
                                    contentDescription = "刷新",
                                    tint = InkSecondary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }

                    // Native 5-Key Wireframe Bottom Toolbar (< | > | ⇄ Rotate IP | [3] Tabs | ⋯ Shield)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .padding(horizontal = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SafariToolbarIcon(
                            icon = Icons.AutoMirrored.Outlined.ArrowBackIos,
                            contentDescription = "后退",
                            enabled = tab != null && !tab.isStartPage && tab.canGoBack,
                            onClick = { tab?.session?.goBack() }
                        )
                        SafariToolbarIcon(
                            icon = Icons.AutoMirrored.Outlined.ArrowForwardIos,
                            contentDescription = "前进",
                            enabled = tab != null && !tab.isStartPage && tab.canGoForward,
                            onClick = { tab?.session?.goForward() }
                        )
                        // Center Quick Rotate IP Button with 360° spin feedback
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .springClickable(enabled = !isRotatingIp, haptic = true) {
                                    scope.launch {
                                        rotateAnim.snapTo(0f)
                                        rotateAnim.animateTo(360f, tween(620, easing = FastOutSlowInEasing))
                                    }
                                    scope.launch { triggerDynamicIpRotate(reloadPage = true) }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isRotatingIp) {
                                CircularProgressIndicator(
                                    color = VertexSky,
                                    strokeWidth = 1.8.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Sync,
                                    contentDescription = "一键换IP",
                                    tint = InkPrimary,
                                    modifier = Modifier
                                        .size(19.dp)
                                        .graphicsLayer { rotationZ = rotateAnim.value }
                                )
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
                            icon = Icons.Outlined.MoreHoriz,
                            contentDescription = "环境菜单",
                            enabled = true,
                            onClick = { showInspector = true }
                        )
                    }
                }
            }

            // ==================== 3. FULL-SCREEN ADDRESS INPUT OVERLAY ====================
            AnimatedVisibility(
                visible = showAddressOverlay,
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(140))
            ) {
                AddressSearchOverlay(
                    initialUrl = if (tab?.isStartPage == true) "" else tab?.url.orEmpty(),
                    bookmarks = quickBookmarks,
                    onSubmit = { target ->
                        keyboard?.hide()
                        showAddressOverlay = false
                        loadUrlInActiveTab(target)
                    },
                    onDismiss = {
                        keyboard?.hide()
                        showAddressOverlay = false
                    }
                )
            }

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
                            Icon(Icons.Outlined.Close, contentDescription = "关闭", tint = InkSecondary, modifier = Modifier.size(16.dp))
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

                                VertexPrimaryButton(
                                    text = if (isRotatingIp) "正在热切换 IP..." else "一键换 IP 并刷新",
                                    loading = isRotatingIp,
                                    icon = Icons.Outlined.Sync,
                                    onClick = { scope.launch { triggerDynamicIpRotate(reloadPage = true) } },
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
                                    Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = InkTertiary, modifier = Modifier.size(16.dp))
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

                    // 4-Tile Quick Action Bar (Cookie | Check Sites | Start Page | Close)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ShieldActionTile(
                            icon = Icons.Outlined.Cookie,
                            label = "Cookie",
                            modifier = Modifier.weight(1f)
                        ) {
                            showInspector = false
                            cookieStatusMsg = null
                            showCookieDialog = true
                        }
                        ShieldActionTile(
                            icon = Icons.Outlined.Radar,
                            label = "检测站",
                            highlighted = showCheckSitesInSheet,
                            modifier = Modifier.weight(1f)
                        ) {
                            showCheckSitesInSheet = !showCheckSitesInSheet
                        }
                        ShieldActionTile(
                            icon = Icons.Outlined.Home,
                            label = "起始页",
                            modifier = Modifier.weight(1f)
                        ) {
                            showInspector = false
                            val cur = activeTab()
                            if (cur != null) {
                                updateTab(cur.id) { it.copy(isStartPage = true, title = "新标签页") }
                                isBottomBarCollapsed = false
                            }
                        }
                        ShieldActionTile(
                            icon = Icons.Outlined.PowerSettingsNew,
                            label = "关闭",
                            isDanger = true,
                            modifier = Modifier.weight(1f)
                        ) {
                            showInspector = false
                            showCloseConfirm = true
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
                                    Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = InkTertiary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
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
                        "释放独立代理端口与隔离进程，本环境 Cookie 与登录态自动保留。",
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
        const val EXTRA_EXTRA_URLS = "extra_urls"
        const val EXTRA_SEARCH_ENGINE = "search_engine"
        const val EXTRA_SHOW_WINDOW_NAME = "show_window_name"
        const val EXTRA_NAVIGATE_URL = "navigate_url"
        const val EXTRA_CONFIG_YAML_PATH = "config_yaml_path"
        const val EXTRA_PAYLOAD_JSON = "payload_json"
        const val EXTRA_SAVED_COOKIES_JSON = "saved_cookies_json"
        const val EXTRA_CONTROL_PORT = "control_port"
        const val EXTRA_CONTROL_TOKEN = "control_token"
        const val EXTRA_EXIT_IP = "exit_ip"
        const val EXTRA_EXIT_COUNTRY = "exit_country"
        const val EXTRA_EXIT_CITY = "exit_city"
        const val EXTRA_EXIT_LATENCY = "exit_latency"
        const val EXTRA_PROXY_MODE = "proxy_mode"
    }
}

/**
 * Clean Pure-White Swiss Editorial Start Page with Crosshair-framed bookmark matrix & live flag pill.
 */
@Composable
private fun AtelierStartPageView(
    profileName: String,
    liveStatus: ControlStatusResponse?,
    proxyModeLabel: String,
    bookmarks: List<StartPageBookmark>,
    onSelectUrl: (String) -> Unit,
    onOpenShield: () -> Unit
) {
    val flag = remember(liveStatus?.countryCode) { countryCodeToFlagEmoji(liveStatus?.countryCode) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PaperWhite)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 18.dp, bottom = 128.dp),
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

            Spacer(Modifier.height(44.dp))

            // Editorial Serif Wordmark
            Text(
                text = "PhoneBrowser",
                fontFamily = AtelierSerifFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 31.sp,
                letterSpacing = (-0.6).sp,
                color = InkPrimary
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = "独立内核 · 静谧浏览",
                color = InkTertiary,
                fontSize = 12.5.sp,
                letterSpacing = 0.8.sp
            )

            Spacer(Modifier.height(30.dp))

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
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        bookmarks.chunked(4).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { bm ->
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .springClickable(haptic = true) { onSelectUrl(bm.url) },
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(52.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(Alabaster)
                                                .border(1.dp, SwissLine, RoundedCornerShape(14.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            DiamondDot(
                                                color = bm.accent,
                                                size = 5.dp,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(top = 7.dp, end = 7.dp)
                                            )
                                            Text(
                                                text = bm.code,
                                                color = InkPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = bm.label,
                                            color = InkSecondary,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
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
                                Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = InkTertiary, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Clean Pure-Light 2-Column Mobile Browser Multi-Tab Grid (Safari style).
 */
@Composable
private fun AtelierTabGridOverlay(
    profileName: String,
    liveStatus: ControlStatusResponse?,
    tabs: List<BrowserTabItem>,
    activeIndex: Int,
    onSelectTab: (Int) -> Unit,
    onCloseTab: (Int) -> Unit,
    onNewTab: () -> Unit,
    onDone: () -> Unit
) {
    val flag = remember(liveStatus?.countryCode) { countryCodeToFlagEmoji(liveStatus?.countryCode) }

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
                            // Card Title Bar
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 11.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                DiamondDot(
                                    color = if (isActive) VertexSky else if (item.isStartPage) DiamondAmber else InkTertiary,
                                    size = 5.5.dp
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = item.title.ifBlank { "新标签页" },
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
                                        imageVector = Icons.Outlined.Close,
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
                                        .border(0.6.dp, SwissLineSoft, RoundedCornerShape(12.dp))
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
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        repeat(4) {
                                            Box(
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(PaperWhite)
                                                    .border(0.6.dp, SwissLine, RoundedCornerShape(5.dp))
                                            )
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
                                        .border(0.6.dp, SwissLineSoft, RoundedCornerShape(12.dp))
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
                                            .background(if (isActive) VertexSkySoft else SwissLine)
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
                        Icon(Icons.Outlined.Add, contentDescription = "新标签", tint = InkPrimary, modifier = Modifier.size(19.dp))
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

@Composable
private fun AddressSearchOverlay(
    initialUrl: String,
    bookmarks: List<StartPageBookmark>,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf(initialUrl) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(60)
        runCatching { focusRequester.requestFocus() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF6FFFFFF))
            .statusBarsPadding()
            .imePadding()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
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
                    .border(1.dp, InkPrimary, CircleShape)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Search, contentDescription = null, tint = InkTertiary, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text("搜索或输入网址", color = InkTertiary, fontSize = 14.sp)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = InkPrimary, fontSize = 14.sp),
                        cursorBrush = SolidColor(VertexSky),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = {
                            if (query.isNotBlank()) onSubmit(query)
                        }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "清空",
                        tint = InkTertiary,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { query = "" }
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

        Text("快捷访问", color = InkTertiary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        SwissCard(shape = RoundedCornerShape(16.dp)) {
            bookmarks.forEachIndexed { idx, bm ->
                if (idx > 0) InsetDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSubmit(bm.url) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DiamondDot(color = bm.accent, size = 6.dp)
                        Text(bm.label, color = InkPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                    Text(
                        text = bm.url.removePrefix("https://").removePrefix("www.").trimEnd('/'),
                        color = InkTertiary,
                        fontFamily = AtelierMonoFamily,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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
