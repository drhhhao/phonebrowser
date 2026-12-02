package com.phonebrowser.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SystemUpdateAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonebrowser.app.ui.theme.Alabaster
import com.phonebrowser.app.ui.theme.AtelierMonoFamily
import com.phonebrowser.app.ui.theme.DiamondAmber
import com.phonebrowser.app.ui.theme.DiamondAmberSoft
import com.phonebrowser.app.ui.theme.DiamondAmberText
import com.phonebrowser.app.ui.theme.DiamondEmerald
import com.phonebrowser.app.ui.theme.DiamondEmeraldSoft
import com.phonebrowser.app.ui.theme.DiamondEmeraldText
import com.phonebrowser.app.ui.theme.DiamondRose
import com.phonebrowser.app.ui.theme.DiamondRoseBorder
import com.phonebrowser.app.ui.theme.DiamondRoseSoft
import com.phonebrowser.app.ui.theme.InkPrimary
import com.phonebrowser.app.ui.theme.InkSecondary
import com.phonebrowser.app.ui.theme.InkTertiary
import com.phonebrowser.app.ui.theme.PaperWhite
import com.phonebrowser.app.ui.theme.SwissLine
import com.phonebrowser.app.ui.theme.SwissLineSoft
import com.phonebrowser.app.ui.theme.VertexSky
import com.phonebrowser.app.ui.theme.VertexSkySoft
import com.phonebrowser.app.update.AppReleaseInfo
import com.phonebrowser.app.update.AppUpdateUiState
import com.phonebrowser.app.update.ChangelogCategory
import com.phonebrowser.app.update.ChangelogSection
import com.phonebrowser.app.update.UpdateSheetPhase
import com.phonebrowser.app.update.abbreviateSha256
import com.phonebrowser.app.update.formatUpdateBytes
import com.phonebrowser.app.update.formatUpdateEta
import com.phonebrowser.app.update.formatUpdateSpeed

private val ProgressTrackBg = Color(0xFFE8EDF7)
private val EmeraldCardBorder = Color(0x3310B981)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppUpdateSheet(
    state: AppUpdateUiState,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: () -> Unit,
    onRemindLater: () -> Unit,
    onSkipVersion: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onDismiss: () -> Unit
) {
    val release = state.availableRelease ?: return

    val sheetTitle = when (state.phase) {
        UpdateSheetPhase.AVAILABLE -> "发现新版本"
        UpdateSheetPhase.DOWNLOADING, UpdateSheetPhase.VERIFYING -> "正在更新"
        UpdateSheetPhase.READY_TO_INSTALL -> "更新已就绪"
        UpdateSheetPhase.FAILED -> "下载未完成"
    }

    // Lock body height across A -> B -> C states so header & version card never jump
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val lockedBodyHeight = (screenHeightDp * 0.62f).dp.coerceIn(440.dp, 570.dp)

    VertexBottomSheetContainer(
        title = sheetTitle,
        onDismiss = onDismiss,
        headerTrailing = if (state.phase == UpdateSheetPhase.AVAILABLE) {
            {
                Surface(
                    color = Alabaster,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, SwissLine),
                    modifier = Modifier
                        .clip(CircleShape)
                        .springClickable(onClick = onOpenInBrowser)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            tint = InkSecondary,
                            modifier = Modifier.size(12.5.dp)
                        )
                        Text(
                            text = "浏览器打开",
                            color = InkSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        } else {
            null
        }
    ) { dismissAnimated ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(lockedBodyHeight)
        ) {
            // 1. Version upgrade overview bar
            VersionOverviewCard(
                currentVersionName = state.currentVersionName,
                release = release,
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            Spacer(Modifier.height(10.dp))
            DrawerCrosshairDivider()
            Spacer(Modifier.height(10.dp))

            // 2. Scrollable grouped changelog section (fills flexible space smoothly)
            ChangelogCardSection(
                release = release,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            )

            Spacer(Modifier.height(12.dp))

            // 3. Bottom action dock (smooth crossfade without vertical layout jumps)
            AnimatedContent(
                targetState = state.phase,
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 14.dp),
                label = "updateSheetBottomDock"
            ) { phase ->
                when (phase) {
                    UpdateSheetPhase.AVAILABLE -> {
                        AvailableActionDock(
                            canDownloadInApp = release.canDownloadInApp,
                            onPrimaryClick = {
                                if (release.canDownloadInApp) onStartDownload() else onOpenInBrowser()
                            },
                            onRemindLater = { dismissAnimated(onRemindLater) },
                            onSkipVersion = { dismissAnimated(onSkipVersion) }
                        )
                    }

                    UpdateSheetPhase.DOWNLOADING -> {
                        DownloadingActionDock(
                            state = state,
                            onCancelDownload = onCancelDownload,
                            onOpenInBrowser = onOpenInBrowser
                        )
                    }

                    UpdateSheetPhase.VERIFYING -> {
                        VerifyingActionDock(
                            state = state,
                            onCancelDownload = onCancelDownload,
                            onOpenInBrowser = onOpenInBrowser
                        )
                    }

                    UpdateSheetPhase.READY_TO_INSTALL -> {
                        ReadyToInstallActionDock(
                            state = state,
                            onInstall = onInstall,
                            onRemindLater = { dismissAnimated(onRemindLater) },
                            onOpenInBrowser = onOpenInBrowser
                        )
                    }

                    UpdateSheetPhase.FAILED -> {
                        FailedActionDock(
                            state = state,
                            onRetry = onStartDownload,
                            onOpenInBrowser = onOpenInBrowser,
                            onRemindLater = { dismissAnimated(onRemindLater) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VersionOverviewCard(
    currentVersionName: String,
    release: AppReleaseInfo,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Alabaster,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, SwissLine),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    Text(
                        text = "v${currentVersionName.removePrefix("v")}",
                        color = InkSecondary,
                        fontFamily = AtelierMonoFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                    Text(
                        text = "→",
                        color = InkTertiary,
                        fontSize = 13.sp
                    )
                    Text(
                        text = "v${release.versionName.removePrefix("v")}",
                        color = InkPrimary,
                        fontFamily = AtelierMonoFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (release.isPreRelease) {
                    Surface(
                        color = DiamondAmberSoft,
                        shape = CircleShape
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            DiamondDot(color = DiamondAmber, size = 4.8.dp)
                            Text(
                                text = "测试版",
                                color = DiamondAmberText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    Surface(
                        color = PaperWhite,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, SwissLine)
                    ) {
                        Text(
                            text = "正式版",
                            color = InkSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            val metaParts = buildList {
                if (release.publishedDate.isNotBlank()) add(release.publishedDate)
                if (release.apkSizeBytes > 0L) add(release.formattedSize)
                if (release.abiLabel.isNotBlank()) add(release.abiLabel)
            }
            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString(" · "),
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

@Composable
private fun ChangelogCardSection(
    release: AppReleaseInfo,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp)
                .padding(bottom = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "更新内容",
                color = InkTertiary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "${release.totalChangeCount} 项变更",
                color = InkTertiary,
                fontFamily = AtelierMonoFamily,
                fontSize = 11.5.sp
            )
        }

        Surface(
            color = PaperWhite,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, SwissLine),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    release.changelogSections.forEach { section ->
                        ChangelogGroupBlock(section)
                    }
                    Spacer(Modifier.height(6.dp))
                }

                // Bottom soft fade cue whenever more changelog items exist below
                if (scrollState.canScrollForward) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(26.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, PaperWhite)
                                )
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun ChangelogGroupBlock(section: ChangelogSection) {
    val (badgeBg, badgeFg, dotColor) = when (section.category) {
        ChangelogCategory.ADDED -> Triple(VertexSkySoft, VertexSky, VertexSky)
        ChangelogCategory.CHANGED -> Triple(DiamondEmeraldSoft, DiamondEmeraldText, DiamondEmerald)
        ChangelogCategory.FIXED -> Triple(DiamondAmberSoft, DiamondAmberText, DiamondAmber)
        ChangelogCategory.OTHER -> Triple(Alabaster, InkSecondary, InkTertiary)
    }

    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = badgeBg,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = section.category.label,
                    color = badgeFg,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(1.dp)
                    .background(SwissLineSoft)
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            section.items.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(modifier = Modifier.padding(top = 7.dp)) {
                        DiamondDot(color = dotColor, size = 4.6.dp)
                    }
                    Text(
                        text = item,
                        color = InkPrimary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun AvailableActionDock(
    canDownloadInApp: Boolean,
    onPrimaryClick: () -> Unit,
    onRemindLater: () -> Unit,
    onSkipVersion: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        VertexPrimaryButton(
            text = if (canDownloadInApp) "立即更新" else "前往发布页下载",
            icon = if (canDownloadInApp) Icons.Outlined.Download else Icons.AutoMirrored.Outlined.OpenInNew,
            onClick = onPrimaryClick,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        )

        SecondaryLinkPairRow(
            leftText = "稍后提醒",
            leftColor = InkSecondary,
            onLeftClick = onRemindLater,
            rightText = "跳过此版本",
            rightColor = InkTertiary,
            onRightClick = onSkipVersion
        )
    }
}

@Composable
private fun DownloadingActionDock(
    state: AppUpdateUiState,
    onCancelDownload: () -> Unit,
    onOpenInBrowser: () -> Unit
) {
    val animatedProgress by animateFloatAsState(
        targetValue = state.progressFraction,
        animationSpec = tween(durationMillis = 160),
        label = "apkDownloadProgress"
    )
    val speedText = formatUpdateSpeed(state.speedBytesPerSec)
    val etaText = formatUpdateEta(state.downloadedBytes, state.totalBytes, state.speedBytesPerSec)
    val rightMeta = listOf(speedText, etaText).filter { it.isNotEmpty() }.joinToString(" · ")

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            color = Alabaster,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, SwissLine),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 13.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DiamondDot(color = VertexSky, size = 5.5.dp)
                        Text(
                            text = "正在下载安装包",
                            color = InkPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = if (state.totalBytes > 0L) "${state.progressPercent}%" else "下载中",
                        color = VertexSky,
                        fontFamily = AtelierMonoFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (state.totalBytes > 0L) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.5.dp)
                            .clip(CircleShape)
                            .background(ProgressTrackBg)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(animatedProgress.coerceIn(0.02f, 1f))
                                .clip(CircleShape)
                                .background(VertexSky)
                        )
                    }
                } else {
                    IndeterminateSkyTrack()
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val leftSize = if (state.totalBytes > 0L) {
                        "${formatUpdateBytes(state.downloadedBytes)} / ${formatUpdateBytes(state.totalBytes)}"
                    } else {
                        formatUpdateBytes(state.downloadedBytes)
                    }
                    Text(
                        text = leftSize,
                        color = InkSecondary,
                        fontFamily = AtelierMonoFamily,
                        fontSize = 11.5.sp,
                        maxLines = 1
                    )
                    if (rightMeta.isNotEmpty()) {
                        Text(
                            text = rightMeta,
                            color = InkTertiary,
                            fontFamily = AtelierMonoFamily,
                            fontSize = 11.5.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            VertexSecondaryButton(
                text = "取消下载",
                onClick = onCancelDownload,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(11.dp),
                contentPadding = PaddingValues(vertical = 10.dp)
            )
            VertexSecondaryButton(
                text = "浏览器打开",
                icon = Icons.AutoMirrored.Outlined.OpenInNew,
                onClick = onOpenInBrowser,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(11.dp),
                contentPadding = PaddingValues(vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun VerifyingActionDock(
    state: AppUpdateUiState,
    onCancelDownload: () -> Unit,
    onOpenInBrowser: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            color = Alabaster,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, SwissLine),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 13.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DiamondDot(color = VertexSky, size = 5.5.dp)
                        Text(
                            text = "校验文件完整性",
                            color = InkPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = "SHA-256",
                        color = VertexSky,
                        fontFamily = AtelierMonoFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                IndeterminateSkyTrack()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val sizeLabel = if (state.totalBytes > 0L) {
                        "${formatUpdateBytes(state.downloadedBytes)} / ${formatUpdateBytes(state.totalBytes)}"
                    } else {
                        formatUpdateBytes(state.downloadedBytes)
                    }
                    Text(
                        text = sizeLabel,
                        color = InkSecondary,
                        fontFamily = AtelierMonoFamily,
                        fontSize = 11.5.sp,
                        maxLines = 1
                    )
                    Text(
                        text = "比对摘要中",
                        color = InkTertiary,
                        fontSize = 11.5.sp,
                        maxLines = 1
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            VertexSecondaryButton(
                text = "取消下载",
                onClick = onCancelDownload,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(11.dp),
                contentPadding = PaddingValues(vertical = 10.dp)
            )
            VertexSecondaryButton(
                text = "浏览器打开",
                icon = Icons.AutoMirrored.Outlined.OpenInNew,
                onClick = onOpenInBrowser,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(11.dp),
                contentPadding = PaddingValues(vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun ReadyToInstallActionDock(
    state: AppUpdateUiState,
    onInstall: () -> Unit,
    onRemindLater: () -> Unit,
    onOpenInBrowser: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Surface(
            color = DiamondEmeraldSoft,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, EmeraldCardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DiamondDot(color = DiamondEmerald, size = 5.5.dp)
                        Text(
                            text = if (state.sha256MatchedExpected) "SHA-256 已校验" else "安装包已就绪",
                            color = DiamondEmeraldText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = formatUpdateBytes(state.totalBytes.coerceAtLeast(state.downloadedBytes)),
                        color = DiamondEmeraldText,
                        fontFamily = AtelierMonoFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = abbreviateSha256(state.verifiedSha256).ifEmpty { "已完成完整性读取" },
                        color = InkSecondary,
                        fontFamily = AtelierMonoFamily,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Text(
                        text = if (state.needsUnknownSourcesPermission) "需开启未知来源" else "安装包完整",
                        color = DiamondEmeraldText,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }

        VertexPrimaryButton(
            text = if (state.needsUnknownSourcesPermission) "授权并安装" else "立即安装",
            icon = Icons.Outlined.SystemUpdateAlt,
            onClick = onInstall,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        )

        SecondaryLinkPairRow(
            leftText = "稍后安装",
            leftColor = InkSecondary,
            onLeftClick = onRemindLater,
            rightText = "浏览器打开",
            rightColor = InkTertiary,
            onRightClick = onOpenInBrowser
        )
    }
}

@Composable
private fun FailedActionDock(
    state: AppUpdateUiState,
    onRetry: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onRemindLater: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            color = DiamondRoseSoft,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, DiamondRoseBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        DiamondDot(color = DiamondRose, size = 5.5.dp)
                        Text(
                            text = state.errorTitle ?: "下载未完成",
                            color = DiamondRose,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        color = PaperWhite,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, DiamondRoseBorder)
                    ) {
                        Text(
                            text = state.errorCode ?: "ERROR",
                            color = DiamondRose,
                            fontFamily = AtelierMonoFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = state.errorDetail ?: "可重试下载或改用浏览器",
                    color = InkSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            VertexPrimaryButton(
                text = "重试下载",
                icon = Icons.Outlined.Refresh,
                onClick = onRetry,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(11.dp),
                contentPadding = PaddingValues(vertical = 10.dp)
            )
            VertexSecondaryButton(
                text = "浏览器打开",
                icon = Icons.AutoMirrored.Outlined.OpenInNew,
                onClick = onOpenInBrowser,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(11.dp),
                contentPadding = PaddingValues(vertical = 10.dp)
            )
        }

        Text(
            text = "稍后提醒",
            color = InkTertiary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onRemindLater)
                .padding(horizontal = 14.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun SecondaryLinkPairRow(
    leftText: String,
    leftColor: Color,
    onLeftClick: () -> Unit,
    rightText: String,
    rightColor: Color,
    onRightClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onLeftClick)
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = leftText,
                color = leftColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(12.dp)
                .background(SwissLine)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onRightClick)
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = rightText,
                color = rightColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun IndeterminateSkyTrack() {
    val transition = rememberInfiniteTransition(label = "verifySweep")
    val offset by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "verifySweepOffset"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(4.5.dp)
            .clip(CircleShape)
            .background(ProgressTrackBg)
    ) {
        val barFraction = 0.36f
        val startFraction = (offset * (1f - barFraction)).coerceIn(0f, 1f - barFraction)
        Row(modifier = Modifier.fillMaxSize()) {
            if (startFraction > 0.001f) {
                Spacer(Modifier.weight(startFraction))
            }
            Box(
                modifier = Modifier
                    .weight(barFraction)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(VertexSky)
            )
            val tail = (1f - startFraction - barFraction).coerceAtLeast(0f)
            if (tail > 0.001f) {
                Spacer(Modifier.weight(tail))
            }
        }
    }
}
