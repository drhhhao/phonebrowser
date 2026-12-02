package com.phonebrowser.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phonebrowser.app.data.model.DeviceTemplates
import com.phonebrowser.app.data.model.MobileDeviceTemplate
import com.phonebrowser.app.ui.components.DiamondDot
import com.phonebrowser.app.ui.components.InsetDivider
import com.phonebrowser.app.ui.components.SwissCard
import com.phonebrowser.app.ui.components.VertexSecondaryButton
import com.phonebrowser.app.ui.theme.Alabaster
import com.phonebrowser.app.ui.theme.AtelierMonoFamily
import com.phonebrowser.app.ui.theme.AtelierSerifFamily
import com.phonebrowser.app.ui.theme.DiamondAmber
import com.phonebrowser.app.ui.theme.DiamondAmberSoft
import com.phonebrowser.app.ui.theme.DiamondAmberText
import com.phonebrowser.app.ui.theme.DiamondEmerald
import com.phonebrowser.app.ui.theme.DiamondEmeraldSoft
import com.phonebrowser.app.ui.theme.DiamondEmeraldText
import com.phonebrowser.app.ui.theme.InkPrimary
import com.phonebrowser.app.ui.theme.InkSecondary
import com.phonebrowser.app.ui.theme.InkTertiary
import com.phonebrowser.app.ui.theme.PaperWhite
import com.phonebrowser.app.ui.theme.SwissLine
import com.phonebrowser.app.ui.theme.VertexSky

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceModelPickerSheet(
    selectedTemplateId: String,
    onSelect: (MobileDeviceTemplate) -> Unit,
    onRandomDevice: () -> Unit,
    onDismiss: () -> Unit,
    pureModeEnabled: Boolean = false
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var selectedBrand by remember { mutableStateOf("全部") }

    val brands = remember {
        listOf("全部") + DeviceTemplates.allDevices.map { it.brand }.distinct()
    }
    val filtered = remember(searchQuery, selectedBrand) {
        val q = searchQuery.trim().lowercase()
        DeviceTemplates.allDevices.filter { tpl ->
            val brandOk = selectedBrand == "全部" || tpl.brand.equals(selectedBrand, ignoreCase = true)
            val queryOk = q.isEmpty() ||
                tpl.brand.lowercase().contains(q) ||
                tpl.model.lowercase().contains(q) ||
                tpl.gpuRenderer.lowercase().contains(q) ||
                tpl.displayName.lowercase().contains(q)
            brandOk && queryOk
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = PaperWhite,
        scrimColor = Color(0x47171717),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "选择模拟机型",
                        fontFamily = AtelierSerifFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = InkPrimary
                    )
                    Text(
                        text = "${DeviceTemplates.allDevices.size}",
                        color = InkTertiary,
                        fontFamily = AtelierMonoFamily,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Alabaster)
                        .border(1.dp, SwissLine, CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = "关闭", tint = InkSecondary, modifier = Modifier.size(16.dp))
                }
            }

            // Search bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Alabaster)
                    .border(1.dp, SwissLine, RoundedCornerShape(11.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Search, contentDescription = null, tint = InkTertiary, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (searchQuery.isEmpty()) {
                        Text("搜索品牌、型号或 GPU", color = InkTertiary, fontSize = 13.sp)
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(color = InkPrimary, fontSize = 13.sp),
                        cursorBrush = SolidColor(VertexSky),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = "清除",
                        tint = InkTertiary,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { searchQuery = "" }
                    )
                }
            }

            // Brand filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                brands.forEach { brand ->
                    val active = brand == selectedBrand
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) InkPrimary else Alabaster)
                            .border(1.dp, if (active) InkPrimary else SwissLine, CircleShape)
                            .clickable { selectedBrand = brand }
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = brand,
                            color = if (active) PaperWhite else InkSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }

            // Device list
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(filtered, key = { it.id }) { tpl ->
                    val isDisabled = pureModeEnabled && !DeviceTemplates.isAllowedInStrictMode(tpl)
                    val isSelected = tpl.id == selectedTemplateId && !isDisabled
                    SwissCard(
                        shape = RoundedCornerShape(14.dp),
                        borderColor = when {
                            isDisabled -> Color(0xFFEFEFEF)
                            isSelected -> InkPrimary
                            else -> SwissLine
                        },
                        containerColor = when {
                            isDisabled -> Alabaster
                            isSelected -> Alabaster
                            else -> PaperWhite
                        },
                        shadowElevation = if (isDisabled) 0.dp else 2.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (isDisabled) {
                                        Modifier
                                    } else {
                                        Modifier.clickable {
                                            onSelect(tpl)
                                            onDismiss()
                                        }
                                    }
                                )
                                .padding(horizontal = 13.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        when {
                                            isDisabled -> Color(0xFFF2F2F4)
                                            isSelected -> InkPrimary
                                            else -> Alabaster
                                        }
                                    )
                                    .border(
                                        1.dp,
                                        when {
                                            isDisabled -> Color(0xFFEAEAEA)
                                            isSelected -> InkPrimary
                                            else -> SwissLine
                                        },
                                        RoundedCornerShape(10.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Smartphone,
                                    contentDescription = null,
                                    tint = when {
                                        isDisabled -> Color(0xFFBDBDBD)
                                        isSelected -> PaperWhite
                                        else -> InkPrimary
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(11.dp))
                            Column(
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${tpl.brand} ${tpl.model}",
                                        color = if (isDisabled) Color(0xFFA3A3A3) else InkPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isDisabled) {
                                        Surface(
                                            color = Color(0xFFEFEFF1),
                                            shape = CircleShape
                                        ) {
                                            Text(
                                                text = "已禁用",
                                                color = Color(0xFF7A7A7A),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    } else {
                                        Surface(
                                            color = if (tpl.isNativeConsistent) DiamondEmeraldSoft else DiamondAmberSoft,
                                            shape = CircleShape
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                DiamondDot(
                                                    color = if (tpl.isNativeConsistent) DiamondEmerald else DiamondAmber,
                                                    size = 4.5.dp
                                                )
                                                Text(
                                                    text = if (tpl.isNativeConsistent) "全绿" else "跨内核",
                                                    color = if (tpl.isNativeConsistent) DiamondEmeraldText else DiamondAmberText,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                                if (isDisabled) {
                                    Text(
                                        text = "强风控禁跨内核",
                                        color = Color(0xFFB3B3B3),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else {
                                    Text(
                                        text = "${tpl.osType.label} ${tpl.osVersion} · ${tpl.screenWidth}×${tpl.screenHeight} · ${tpl.cpuCores}核 · ${tpl.gpuRenderer}",
                                        color = InkTertiary,
                                        fontFamily = AtelierMonoFamily,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (isDisabled) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFF2F2F4)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = "已禁用",
                                        tint = Color(0xFFB0B0B0),
                                        modifier = Modifier.size(11.5.dp)
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) InkPrimary else Color.Transparent)
                                        .border(1.dp, if (isSelected) InkPrimary else SwissLine, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(Icons.Outlined.Check, contentDescription = null, tint = PaperWhite, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            InsetDivider(startIndent = 0.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    DiamondDot(color = DiamondEmerald, size = 5.5.dp)
                    Text(
                        text = if (pureModeEnabled) "纯净模式仅限安卓" else "安卓机型同源全绿",
                        color = DiamondEmeraldText,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                VertexSecondaryButton(
                    text = "随机机型",
                    icon = Icons.Outlined.Casino,
                    onClick = {
                        onRandomDevice()
                        onDismiss()
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}
