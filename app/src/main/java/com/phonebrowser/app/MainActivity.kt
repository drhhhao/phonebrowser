package com.phonebrowser.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.ui.components.FloatingGlassNavBar
import com.phonebrowser.app.ui.components.FloatingNavItem
import com.phonebrowser.app.ui.screens.MonitorScreen
import com.phonebrowser.app.ui.screens.ProfileEditorScreen
import com.phonebrowser.app.ui.screens.ProfilesScreen
import com.phonebrowser.app.ui.theme.PaperWhite
import com.phonebrowser.app.ui.theme.PhoneBrowserTheme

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
        runCatching { PhoneBrowserApp.instance.prerequisiteMonitor.refreshAsync() }
    }
}

@Composable
private fun PhoneBrowserRootApp(app: PhoneBrowserApp) {
    var bottomTab by remember { mutableIntStateOf(0) }
    var editingProfile by remember { mutableStateOf<BrowserProfile?>(null) }
    var isEditingMode by remember { mutableStateOf(false) }
    var scrollToPreProxySignal by remember { mutableIntStateOf(0) }

    val openPreProxySettings: () -> Unit = {
        isEditingMode = false
        editingProfile = null
        bottomTab = 1
        scrollToPreProxySignal += 1
    }

    val navItems = remember {
        listOf(
            FloatingNavItem("环境", Icons.Outlined.Layers),
            FloatingNavItem("监控", Icons.Outlined.MonitorHeart)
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
}
