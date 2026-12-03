package com.phonebrowser.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.ui.components.AppUpdateSheet
import com.phonebrowser.app.ui.components.FloatingGlassNavBar
import com.phonebrowser.app.ui.components.FloatingNavItem
import com.phonebrowser.app.ui.screens.MonitorScreen
import com.phonebrowser.app.ui.screens.ProfileEditorScreen
import com.phonebrowser.app.ui.screens.ProfilesScreen
import com.phonebrowser.app.ui.theme.AppIcons
import com.phonebrowser.app.ui.theme.PaperWhite
import com.phonebrowser.app.ui.theme.PhoneBrowserTheme
import com.phonebrowser.app.update.InstallLaunchResult

class MainActivity : ComponentActivity() {

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Foreground proxy notification optional on Android 13+ */ }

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

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val app = PhoneBrowserApp.instance

        setContent {
            PhoneBrowserTheme {
                PhoneBrowserRootApp(app)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        runCatching { PhoneBrowserApp.instance.slotManager.reconcileProcessState() }
        runCatching { PhoneBrowserApp.instance.prerequisiteMonitor.refreshAsync() }
        runCatching { PhoneBrowserApp.instance.updateManager.onHostResumed(this) }
    }
}

@Composable
private fun PhoneBrowserRootApp(app: PhoneBrowserApp) {
    val context = LocalContext.current
    var bottomTab by remember { mutableIntStateOf(0) }
    var editingProfile by remember { mutableStateOf<BrowserProfile?>(null) }
    var isEditingMode by remember { mutableStateOf(false) }
    var scrollToPreProxySignal by remember { mutableIntStateOf(0) }
    val updateState by app.updateManager.state.collectAsState()

    LaunchedEffect(Unit) {
        app.updateManager.maybeAutoCheckOnLaunch()
    }

    val openPreProxySettings: () -> Unit = {
        isEditingMode = false
        editingProfile = null
        bottomTab = 1
        scrollToPreProxySignal += 1
    }

    val navItems = remember {
        listOf(
            FloatingNavItem("环境", AppIcons.Layers),
            FloatingNavItem("监控", AppIcons.MonitorHeart)
        )
    }

    BackHandler(enabled = isEditingMode) {
        isEditingMode = false
        editingProfile = null
    }

    AnimatedContent(
        targetState = isEditingMode,
        transitionSpec = {
            if (targetState) {
                (slideInHorizontally(
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 360f),
                    initialOffsetX = { (it * 0.25f).toInt() }
                ) + fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(
                        animationSpec = spring(dampingRatio = 0.90f, stiffness = 360f),
                        targetOffsetX = { -(it * 0.12f).toInt() }
                    ) + fadeOut(tween(180)))
            } else {
                (slideInHorizontally(
                    animationSpec = spring(dampingRatio = 0.90f, stiffness = 360f),
                    initialOffsetX = { -(it * 0.12f).toInt() }
                ) + fadeIn(tween(200))) togetherWith
                    (slideOutHorizontally(
                        animationSpec = spring(dampingRatio = 0.88f, stiffness = 360f),
                        targetOffsetX = { (it * 0.25f).toInt() }
                    ) + fadeOut(tween(180)))
            }
        },
        modifier = Modifier
            .fillMaxSize()
            .background(PaperWhite),
        label = "rootEditorTransition"
    ) { editing ->
        if (editing) {
            ProfileEditorScreen(
                initialProfile = editingProfile,
                repository = app.repository,
                proxyManager = app.proxyManager,
                slotManager = app.slotManager,
                prerequisiteMonitor = app.prerequisiteMonitor,
                onOpenPreProxySettings = openPreProxySettings,
                onBack = {
                    isEditingMode = false
                    editingProfile = null
                },
                onSaved = {
                    isEditingMode = false
                    editingProfile = null
                    bottomTab = 0
                }
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PaperWhite)
            ) {
                AnimatedContent(
                    targetState = bottomTab,
                    transitionSpec = {
                        fadeIn(tween(200)) togetherWith fadeOut(tween(150))
                    },
                    modifier = Modifier.fillMaxSize(),
                    label = "mainTabTransition"
                ) { tab ->
                    when (tab) {
                        0 -> ProfilesScreen(
                            repository = app.repository,
                            proxyManager = app.proxyManager,
                            slotManager = app.slotManager,
                            prerequisiteMonitor = app.prerequisiteMonitor,
                            onOpenPreProxySettings = openPreProxySettings,
                            onCreateProfile = {
                                editingProfile = null
                                isEditingMode = true
                            },
                            onEditProfile = { p ->
                                editingProfile = p
                                isEditingMode = true
                            }
                        )
                        1 -> MonitorScreen(
                            repository = app.repository,
                            proxyManager = app.proxyManager,
                            slotManager = app.slotManager,
                            prerequisiteMonitor = app.prerequisiteMonitor,
                            updateManager = app.updateManager,
                            scrollToPreProxySignal = scrollToPreProxySignal
                        )
                    }
                }

                // Figure 1 Floating Liquid Milky Glass 2-Tab Pill + Create Window FAB (Option B)
                FloatingGlassNavBar(
                    items = navItems,
                    selectedIndex = bottomTab,
                    onSelect = { bottomTab = it },
                    onPrimaryAction = {
                        editingProfile = null
                        isEditingMode = true
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }

    if (updateState.showSheet && updateState.availableRelease != null && !isEditingMode) {
        AppUpdateSheet(
            state = updateState,
            onStartDownload = { app.updateManager.startDownload() },
            onCancelDownload = { app.updateManager.cancelDownload() },
            onInstall = {
                when (app.updateManager.installDownloadedApk(context)) {
                    InstallLaunchResult.LAUNCHED -> Unit
                    InstallLaunchResult.NEEDS_PERMISSION -> {
                        Toast.makeText(context, "请开启「安装未知应用」权限后返回继续", Toast.LENGTH_LONG).show()
                    }
                    InstallLaunchResult.FILE_MISSING -> {
                        Toast.makeText(context, "安装包已失效，请重新下载", Toast.LENGTH_SHORT).show()
                    }
                    InstallLaunchResult.FAILED -> {
                        Toast.makeText(context, "唤起系统安装器失败，可尝试浏览器下载", Toast.LENGTH_LONG).show()
                    }
                }
            },
            onRemindLater = { app.updateManager.remindLater() },
            onSkipVersion = {
                app.updateManager.skipCurrentAvailableVersion()
                Toast.makeText(context, "已跳过当前版本提醒", Toast.LENGTH_SHORT).show()
            },
            onOpenInBrowser = {
                if (!app.updateManager.openReleaseInBrowser(context)) {
                    Toast.makeText(context, "未找到可用系统浏览器", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { app.updateManager.remindLater() }
        )
    }
}
