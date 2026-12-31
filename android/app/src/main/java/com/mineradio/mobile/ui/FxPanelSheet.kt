package com.mineradio.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mineradio.mobile.model.FxSettings

/**
 * PC-style FX console sheet: 5 tabs covering Particles, Motion/Camera, Lyrics Stage, UI, and Playlist Shelf.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FxPanelSheet(
    fx: FxSettings,
    onChange: (FxSettings) -> Unit,
    onReset: () -> Unit,
    onResetCamera: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tab by remember { mutableIntStateOf(0) } // 0=粒子, 1=动效, 2=歌词, 3=界面, 4=歌单架

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xDC0E1424),
        contentColor = Color.White,
        scrimColor = Color(0x22000000) // Light scrim so changes remain clearly visible in real time
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.56f)
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "视觉与界面参数",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onReset) {
                    Icon(Icons.Default.RestartAlt, contentDescription = "恢复默认", tint = Color(0xFF9FB4D6))
                }
            }

            TabRow(
                selectedTabIndex = tab,
                containerColor = Color(0xFF0A0F1B),
                contentColor = Color.White,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[tab]),
                        color = Color(0xFF67EFFF)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
            ) {
                listOf("粒子", "动效", "歌词", "界面", "歌单架").forEachIndexed { idx, label ->
                    Tab(
                        selected = tab == idx,
                        onClick = { tab = idx },
                        text = { Text(label, fontSize = 12.sp, maxLines = 1) }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (tab) {
                    0 -> {
                        FxSlider("律动强度", fx.intensity, 0.2f..2.0f) { onChange(fx.copy(intensity = it)) }
                        FxSlider("立体深度", fx.depth, 0.0f..2.0f) { onChange(fx.copy(depth = it)) }
                        FxSlider("粒子大小", fx.pointScale, 0.5f..2.2f) { onChange(fx.copy(pointScale = it)) }
                        FxSlider("动画速度", fx.speed, 0.2f..2.5f) { onChange(fx.copy(speed = it)) }
                        FxSlider("扭曲度", fx.twist, 0.0f..1.5f) { onChange(fx.copy(twist = it)) }
                        FxSlider("色彩增益", fx.colorBoost, 0.5f..2.0f) { onChange(fx.copy(colorBoost = it)) }
                        FxSlider("离散度", fx.scatter, 0.0f..1.2f) { onChange(fx.copy(scatter = it)) }
                        FxSlider("粒子不透明度", fx.alpha, 0.2f..1.0f) { onChange(fx.copy(alpha = it)) }
                        FxToggle("辉光叠加（Bloom）", fx.bloomEnabled) { onChange(fx.copy(bloomEnabled = it)) }
                        if (fx.bloomEnabled) {
                            FxSlider("辉光强度", fx.bloomStrength, 0.0f..1.2f) { onChange(fx.copy(bloomStrength = it)) }
                        }
                    }
                    1 -> {
                        FxToggle("电影镜头微晃", fx.cinemaEnabled) { onChange(fx.copy(cinemaEnabled = it)) }
                        if (fx.cinemaEnabled) {
                            FxSlider("晃动幅度", fx.cinemaShake, 0.0f..1.5f) { onChange(fx.copy(cinemaShake = it)) }
                        }
                        FxToggle("背景星河层", fx.backgroundStarRiver) { onChange(fx.copy(backgroundStarRiver = it)) }
                        if (fx.backgroundStarRiver) {
                            FxSlider("背景星河亮度", fx.starRiverOpacity, 0.0f..1.0f) { onChange(fx.copy(starRiverOpacity = it)) }
                        }
                        FxSlider("唱片旋转速度", fx.vinylSpinSpeed, 0.1f..1.5f) { onChange(fx.copy(vinylSpinSpeed = it)) }
                        FxSlider("点击涟漪强度", fx.rippleStrength, 0.2f..1.8f) { onChange(fx.copy(rippleStrength = it)) }
                        TextButton(onClick = onResetCamera) {
                            Text("回正镜头视角", color = Color(0xFF67EFFF))
                        }
                    }
                    2 -> {
                        FxToggle("显示 3D 歌词舞台", fx.lyricEnabled) { onChange(fx.copy(lyricEnabled = it)) }
                        if (fx.lyricEnabled) {
                            FxSlider("歌词大小", fx.lyricScale, 0.5f..1.6f) { onChange(fx.copy(lyricScale = it)) }
                            FxSlider("垂直位置", fx.lyricOffsetY, -2.8f..1.2f) { onChange(fx.copy(lyricOffsetY = it)) }
                            FxSlider("前后景深", fx.lyricOffsetZ, -0.5f..2.8f) { onChange(fx.copy(lyricOffsetZ = it)) }
                            FxSlider("歌词不透明度", fx.lyricOpacity, 0.1f..1.0f) { onChange(fx.copy(lyricOpacity = it)) }
                            FxToggle("上下漂浮动画", fx.lyricVerticalFloat) { onChange(fx.copy(lyricVerticalFloat = it)) }
                            FxToggle("歌词星河粒子", fx.lyricStarRiver) { onChange(fx.copy(lyricStarRiver = it)) }
                            if (fx.lyricStarRiver) {
                                FxSlider("歌词星河亮度", fx.lyricRiverOpacity, 0.0f..1.0f) { onChange(fx.copy(lyricRiverOpacity = it)) }
                            }
                        }
                    }
                    3 -> {
                        FxSlider("控制栏暗场遮罩", fx.hudGradientOpacity, 0.0f..1.0f) { onChange(fx.copy(hudGradientOpacity = it)) }
                        FxToggle("显示顶部预设切换栏", fx.showPresetBar) { onChange(fx.copy(showPresetBar = it)) }
                    }
                    else -> {
                        FxSlider("歌单架展开高度", fx.shelfHeightFraction, 0.45f..0.95f) { onChange(fx.copy(shelfHeightFraction = it)) }
                        FxSlider("歌单架背景不透明度", fx.shelfBgOpacity, 0.40f..0.98f) { onChange(fx.copy(shelfBgOpacity = it)) }
                        FxSlider("曲目行间距", fx.shelfRowGapDp, 4f..18f, digits = 0, suffix = "dp") { onChange(fx.copy(shelfRowGapDp = it)) }
                        FxToggle("显示歌单/专辑曲目数", fx.shelfShowCounts) { onChange(fx.copy(shelfShowCounts = it)) }
                        FxToggle("曲目副标题显示专辑名", fx.shelfShowAlbumName) { onChange(fx.copy(shelfShowAlbumName = it)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FxSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    digits: Int = 2,
    suffix: String = "",
    onValueChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x55182238))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = Color(0xFFDCE7FA), fontSize = 13.sp)
            Text(
                text = "%.${digits}f%s".format(value, suffix),
                color = Color(0xFF67EFFF),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFF7BE8FF),
                activeTrackColor = Color(0xFF4F9CFF),
                inactiveTrackColor = Color(0x33FFFFFF)
            )
        )
    }
}

@Composable
private fun FxToggle(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x55182238))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color(0xFFDCE7FA), fontSize = 13.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF3A7AFE),
                uncheckedThumbColor = Color(0xFFD0D8E8),
                uncheckedTrackColor = Color(0xFF374258),
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}
