package com.phonebrowser.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonebrowser.app.data.model.IpCollisionConflict
import com.phonebrowser.app.data.model.WorkspaceContainerState
import com.phonebrowser.app.ui.theme.Alabaster
import com.phonebrowser.app.ui.theme.AppIcons
import com.phonebrowser.app.ui.theme.AtelierMonoFamily
import com.phonebrowser.app.ui.theme.AtelierSerifFamily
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
import com.phonebrowser.app.ui.theme.VertexSky
import com.phonebrowser.app.ui.theme.VertexSkySoft

/**
 * Shared Atelier Vertex exact-IP collision hard-block bottom sheet (Screen 4).
 * Reused by both [com.phonebrowser.app.browser.ContainerSwitchActivity] and Home [ProfilesScreen].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IpCollisionBlockSheet(
    conflict: IpCollisionConflict,
    targetProxyLabel: String = "目标容器",
    conflictingTabCount: Int = 0,
    reassuranceText: String = "当前容器运行不受影响",
    secondaryButtonText: String = "返回当前容器",
    onForceCloseAndSwitch: () -> Unit,
    onReturnToCurrent: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val collisionCc = conflict.targetCountryCode
        .ifBlank { conflict.conflictingCountryCode }
        .trim()
        .uppercase()
        .take(2)
    val isConflictingActive = conflict.conflictingState == WorkspaceContainerState.ACTIVE

    ModalBottomSheet(
        onDismissRequest = onReturnToCurrent,
        sheetState = sheetState,
        containerColor = PaperWhite,
        scrimColor = Color(0x6B171717),
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 11.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFDCDCD8))
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header: Rose shield icon + Serif title + subtitle + 强阻断 badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(DiamondRoseSoft)
                        .border(1.dp, DiamondRoseBorder, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.GppMaybe,
                        contentDescription = null,
                        tint = DiamondRose,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "拦截同 IP 关联",
                        fontFamily = AtelierSerifFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "与工作台容器出口一致",
                        color = DiamondRose,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    color = DiamondRoseSoft,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, DiamondRoseBorder)
                ) {
                    Text(
                        text = "强阻断",
                        color = DiamondRose,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Rose CrosshairFrame card showing colliding IP + target vs conflicting peer
            CrosshairFrame(
                modifier = Modifier.fillMaxWidth(),
                tickColor = Color(0xFFF4A5B5)
            ) {
                SwissCard(
                    shape = RoundedCornerShape(16.dp),
                    borderColor = DiamondRoseBorder,
                    shadowElevation = 1.dp
                ) {
                    // Top Rose IP Band
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DiamondRoseSoft)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DiamondDot(color = DiamondRose, size = 5.5.dp)
                            Text(
                                text = "碰撞出口 IP",
                                color = DiamondRose,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)
                        ) {
                            Text(
                                text = conflict.collisionIp,
                                color = InkPrimary,
                                fontFamily = AtelierMonoFamily,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (collisionCc.length == 2) {
                                Surface(
                                    color = PaperWhite,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, SwissLine)
                                ) {
                                    Text(
                                        text = collisionCc,
                                        color = InkSecondary,
                                        fontFamily = AtelierMonoFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(thickness = 0.8.dp, color = DiamondRoseBorder)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PaperWhite)
                            .padding(horizontal = 13.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Row 1: Target container (拟开启)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CountryFlagBadge(
                                countryCode = conflict.targetCountryCode.ifBlank { collisionCc.ifBlank { null } },
                                size = 34.dp
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = conflict.targetProfileName.ifBlank { "目标容器" },
                                    color = InkPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$targetProxyLabel · 准备开启",
                                    color = InkTertiary,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                color = Alabaster,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, SwissLine)
                            ) {
                                Text(
                                    text = "拟开启",
                                    color = InkSecondary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        // Link Divider: 出口 IP 完全一致
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                thickness = 0.8.dp,
                                color = DiamondRoseBorder
                            )
                            Surface(
                                color = DiamondRoseSoft,
                                shape = CircleShape,
                                border = BorderStroke(0.8.dp, DiamondRoseBorder)
                            ) {
                                Text(
                                    text = "出口 IP 完全一致",
                                    color = DiamondRose,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                thickness = 0.8.dp,
                                color = DiamondRoseBorder
                            )
                        }

                        // Row 2: Conflicting container (使用中 / 已挂起)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CountryFlagBadge(
                                countryCode = conflict.conflictingCountryCode.ifBlank { collisionCc.ifBlank { null } },
                                statusColor = if (isConflictingActive) DiamondEmerald else VertexSky,
                                size = 34.dp
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = conflict.conflictingProfileName.ifBlank { "工作台容器" },
                                    color = InkPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val peerMeta = if (conflictingTabCount > 0) {
                                    "${conflict.conflictingState.label} · $conflictingTabCount 标签"
                                } else {
                                    "${conflict.conflictingState.label} · IP已锁定"
                                }
                                Text(
                                    text = peerMeta,
                                    color = InkTertiary,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                color = if (isConflictingActive) DiamondEmeraldSoft else VertexSkySoft,
                                shape = CircleShape,
                                border = BorderStroke(
                                    1.dp,
                                    if (isConflictingActive) Color(0x3310B981) else Color(0x282563EB)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    DiamondDot(
                                        color = if (isConflictingActive) DiamondEmerald else VertexSky,
                                        size = 4.8.dp
                                    )
                                    Text(
                                        text = conflict.conflictingState.label,
                                        color = if (isConflictingActive) DiamondEmeraldText else VertexSky,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Single-line reassurance strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(Alabaster)
                    .border(1.dp, SwissLine, RoundedCornerShape(11.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                DiamondDot(color = DiamondEmerald, size = 5.5.dp)
                Spacer(Modifier.width(7.dp))
                Text(
                    text = reassuranceText,
                    color = InkSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Action Buttons
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VertexPrimaryButton(
                    text = "关闭冲突容器并切换",
                    onClick = onForceCloseAndSwitch,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                VertexSecondaryButton(
                    text = secondaryButtonText,
                    onClick = onReturnToCurrent,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(vertical = 11.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
