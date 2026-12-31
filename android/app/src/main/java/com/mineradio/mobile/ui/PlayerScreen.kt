package com.mineradio.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.mineradio.mobile.gl.MineradioGLSurfaceView
import com.mineradio.mobile.model.AlbumItem
import com.mineradio.mobile.model.FxSettings
import com.mineradio.mobile.model.PlaylistItem
import com.mineradio.mobile.model.TrackItem
import com.mineradio.mobile.model.UserProfile
import com.mineradio.mobile.model.VisualPreset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    glView: MineradioGLSurfaceView,
    profile: UserProfile?,
    currentTrack: TrackItem?,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    preset: VisualPreset,
    playlists: List<PlaylistItem>,
    albums: List<AlbumItem>,
    queueTracks: List<TrackItem>,
    searchResults: List<TrackItem>,
    libraryDetailTitle: String,
    libraryDetailTracks: List<TrackItem>,
    libraryLoading: Boolean,
    isGuest: Boolean,
    libraryError: String,
    libraryDetailError: String,
    searchLoading: Boolean,
    searchPerformed: Boolean,
    searchError: String,
    statusHint: String,
    autoPlayNext: Boolean,
    fxSettings: FxSettings,
    spectrumProvider: () -> FloatArray,
    onFxSettingsChange: (FxSettings) -> Unit,
    onPresetSelected: (VisualPreset) -> Unit,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onSearch: (String) -> Unit,
    onRefreshLibrary: () -> Unit,
    onAutoPlayNextChange: (Boolean) -> Unit,
    onLoginRequested: () -> Unit,
    onOpenPlaylist: (PlaylistItem) -> Unit,
    onOpenAlbum: (AlbumItem) -> Unit,
    onCloseLibraryDetail: () -> Unit,
    onSelectTrack: (TrackItem, List<TrackItem>) -> Unit,
    onLogout: () -> Unit
) {
    var showSearchDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showFxPanel by remember { mutableStateOf(false) }
    var showLibrarySheet by remember { mutableStateOf(false) }
    var libraryTab by remember { mutableIntStateOf(0) } // 0=创建/喜欢, 1=收藏歌单, 2=收藏专辑, 3=队列
    var searchQuery by remember { mutableStateOf("") }

    val createdPlaylists = remember(playlists) {
        playlists.filter { !it.subscribed }
            .sortedByDescending { it.isLiked }
    }
    val subscribedPlaylists = remember(playlists) {
        playlists.filter { it.subscribed }
    }

    val isSonicWorkshop = preset == VisualPreset.SONIC_WORKSHOP
    LaunchedEffect(isSonicWorkshop) {
        if (isSonicWorkshop) glView.onPause() else glView.onResume()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (isSonicWorkshop) {
            SonicWorkshopView(
                modifier = Modifier.fillMaxSize(),
                currentTrack = currentTrack,
                isPlaying = isPlaying,
                positionMs = positionMs,
                durationMs = durationMs,
                fxSettings = fxSettings,
                spectrumProvider = spectrumProvider
            )
        } else {
            // Full-screen OpenGL ES 3.0 visual stage
            AndroidView(
                factory = { glView },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Subtle top gradient for legibility
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF06080F).copy(alpha = (fxSettings.hudGradientOpacity * 0.92f).coerceIn(0f, 1f)),
                            Color.Transparent
                        )
                    )
                )
        )

        // Subtle bottom gradient for controls
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(210.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color(0xFF06080F).copy(alpha = fxSettings.hudGradientOpacity.coerceIn(0f, 1f))
                        )
                    )
                )
        )

        // Top HUD
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                    text = currentTrack?.name ?: "AndroidRadio 视觉舞台",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = currentTrack?.artist ?: (profile?.nickname ?: statusHint),
                        color = Color(0xFFB5C7E6),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { showSearchDialog = true }) {
                    Icon(Icons.Default.Search, contentDescription = "搜索", tint = Color.White)
                }
                IconButton(onClick = {
                    showLibrarySheet = true
                    onCloseLibraryDetail()
                }) {
                    Icon(Icons.Default.LibraryMusic, contentDescription = "音乐库菜单", tint = Color.White)
                }
                IconButton(onClick = { showFxPanel = true }) {
                    Icon(Icons.Default.Tune, contentDescription = "视觉参数", tint = Color(0xFF7BE8FF))
                }
                IconButton(onClick = { showSettingsDialog = true }) {
                    Icon(Icons.Default.Settings, contentDescription = "设置", tint = Color.White)
                }
                if (isGuest) {
                    TextButton(onClick = onLoginRequested) {
                        Text("登录", color = Color(0xFF7BE8FF), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    IconButton(onClick = onLogout) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "切换账号", tint = Color(0xFF9FB4D6))
                    }
                }
            }

            // Visual preset switcher
            if (fxSettings.showPresetBar) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VisualPreset.entries.forEach { item ->
                        FilterChip(
                            selected = item == preset,
                            onClick = { onPresetSelected(item) },
                            label = { Text(item.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color(0x55161D30),
                                labelColor = Color(0xFFCEDCF5),
                                selectedContainerColor = Color(0xAA3A7AFE),
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
            }
        }

        // Bottom Transport Bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            val safeDuration = durationMs.coerceAtLeast(1L)
            Slider(
                value = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f),
                onValueChange = { frac -> onSeek((frac * safeDuration).toLong()) },
                colors = SliderDefaults.colors(
                    thumbColor = Color(0xFF7BE8FF),
                    activeTrackColor = Color(0xFF5CA8FF),
                    inactiveTrackColor = Color(0x44FFFFFF)
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatMs(positionMs), color = Color(0xFFAABBD6), fontSize = 11.sp)
                Text(formatMs(durationMs), color = Color(0xFFAABBD6), fontSize = 11.sp)
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPrev) {
                    Icon(
                        Icons.Default.SkipPrevious,
                        contentDescription = "上一首",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(Modifier.width(18.dp))
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(Color(0xCC3A7AFE))
                        .clickable(onClick = onTogglePlay),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "暂停" else "播放",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(Modifier.width(18.dp))
                IconButton(onClick = onNext) {
                    Icon(
                        Icons.Default.SkipNext,
                        contentDescription = "下一首",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }
    }

    // Search Dialog
    if (showSearchDialog) {
        AlertDialog(
            onDismissRequest = { showSearchDialog = false },
            containerColor = Color(0xFF121826),
            title = { Text("搜索网易云歌曲", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("歌名 / 歌手") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onSearch(searchQuery) }) {
                            Icon(Icons.Default.Search, contentDescription = "搜索", tint = Color(0xFF67EFFF))
                        }
                    }
                    when {
                        searchLoading -> Box(
                            modifier = Modifier.fillMaxWidth().height(280.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = Color(0xFF67EFFF))
                        }
                        searchError.isNotEmpty() -> Box(
                            modifier = Modifier.fillMaxWidth().height(280.dp).padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(searchError, color = Color(0xFFFF9AAA), fontSize = 13.sp, textAlign = TextAlign.Center)
                        }
                        searchPerformed && searchResults.isEmpty() -> Box(
                            modifier = Modifier.fillMaxWidth().height(280.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("未找到相关歌曲，请换个关键词试试", color = Color(0xFF8EA1C2), fontSize = 13.sp)
                        }
                        searchResults.isNotEmpty() -> LazyColumn(modifier = Modifier.height(280.dp)) {
                            items(searchResults, key = { it.id }) { track ->
                                TrackRow(
                                    track = track,
                                    rowGapDp = fxSettings.shelfRowGapDp,
                                    showAlbum = fxSettings.shelfShowAlbumName
                                ) {
                                    onSelectTrack(track, searchResults)
                                    showSearchDialog = false
                                }
                            }
                        }
                        else -> Box(
                            modifier = Modifier.fillMaxWidth().height(280.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("输入歌名或歌手开始搜索", color = Color(0xFF8EA1C2), fontSize = 13.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSearchDialog = false }) {
                    Text("关闭", color = Color(0xFF67EFFF))
                }
            }
        )
    }

    // Settings Dialog
    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            containerColor = Color(0xFF121826),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = null,
                        tint = Color(0xFF67EFFF)
                    )
                    Text("设置", color = Color.White)
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "调试选项",
                        color = Color(0xFF67EFFF),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF1A2234))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "自动连播",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "歌曲播完后自动接续队列下一首；关闭后停在当前歌曲末尾。",
                                color = Color(0xFF9FB4D6),
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = autoPlayNext,
                            onCheckedChange = onAutoPlayNextChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Color(0xFF3A7AFE),
                                uncheckedThumbColor = Color(0xFFD0D8E8),
                                uncheckedTrackColor = Color(0xFF374258),
                                uncheckedBorderColor = Color.Transparent
                            )
                        )
                    }
                    Text(
                        text = if (autoPlayNext) {
                            "连播已开启，队列末首播完后会回到第一首。"
                        } else {
                            "连播已关闭，可随时回来重新开启。"
                        },
                        color = Color(0xFF8094B5),
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )

                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "粒子驱动",
                        color = Color(0xFF67EFFF),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF1A2234))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "粒子波动跟随设备音量",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = if (fxSettings.linkParticleToVolume) {
                                    "已开启：波动幅度随音频频谱与设备音量实时变化。"
                                } else {
                                    "已关闭：忽略设备音量，粒子效果仅乘以固定倍率。"
                                },
                                color = Color(0xFF9FB4D6),
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = fxSettings.linkParticleToVolume,
                            onCheckedChange = { enabled ->
                                onFxSettingsChange(fxSettings.copy(linkParticleToVolume = enabled))
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Color(0xFF3A7AFE),
                                uncheckedThumbColor = Color(0xFFD0D8E8),
                                uncheckedTrackColor = Color(0xFF374258),
                                uncheckedBorderColor = Color.Transparent
                            )
                        )
                    }
                    if (!fxSettings.linkParticleToVolume) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF1A2234))
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("固定粒子倍率", color = Color.White, fontSize = 13.sp)
                                Text(
                                    text = "%.2f×".format(fxSettings.fixedParticleMultiplier),
                                    color = Color(0xFF67EFFF),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Slider(
                                value = fxSettings.fixedParticleMultiplier.coerceIn(0f, 2f),
                                onValueChange = { v ->
                                    onFxSettingsChange(fxSettings.copy(fixedParticleMultiplier = v))
                                },
                                valueRange = 0f..2f,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFF7BE8FF),
                                    activeTrackColor = Color(0xFF4F9CFF),
                                    inactiveTrackColor = Color(0x33FFFFFF)
                                )
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettingsDialog = false }) {
                    Text("完成", color = Color(0xFF67EFFF))
                }
            }
        )
    }

    // FX Parameter Console Sheet
    if (showFxPanel) {
        FxPanelSheet(
            fx = fxSettings,
            onChange = onFxSettingsChange,
            onReset = { onFxSettingsChange(FxSettings()) },
            onResetCamera = { glView.renderer.resetCamera() },
            onDismiss = { showFxPanel = false }
        )
    }

    // Full Library Menu Bottom Sheet
    if (showLibrarySheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                showLibrarySheet = false
                onCloseLibraryDetail()
            },
            sheetState = sheetState,
            containerColor = Color(0xFF0E1424).copy(alpha = fxSettings.shelfBgOpacity.coerceIn(0.4f, 0.98f)),
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(fxSettings.shelfHeightFraction.coerceIn(0.45f, 0.95f))
                    .padding(horizontal = 16.dp)
            ) {
                if (libraryDetailTitle.isNotEmpty()) {
                    // Drill-down view for a selected playlist or album
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onCloseLibraryDetail) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Color.White)
                        }
                        Text(
                            text = libraryDetailTitle,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (libraryDetailTracks.isNotEmpty()) {
                            Button(
                                onClick = {
                                    onSelectTrack(libraryDetailTracks.first(), libraryDetailTracks)
                                    showLibrarySheet = false
                                    onCloseLibraryDetail()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3A7AFE))
                            ) {
                                Text("播放全部", color = Color.White, fontSize = 12.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (libraryLoading) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color(0xFF67EFFF))
                        }
                    } else if (libraryDetailError.isNotEmpty()) {
                        ErrorState(libraryDetailError, actionLabel = "返回重试", onAction = onCloseLibraryDetail)
                    } else if (libraryDetailTracks.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("暂无曲目", color = Color(0xFF8EA1C2))
                        }
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            items(libraryDetailTracks, key = { it.id }) { track ->
                                TrackRow(
                                    track = track,
                                    rowGapDp = fxSettings.shelfRowGapDp,
                                    showAlbum = fxSettings.shelfShowAlbumName
                                ) {
                                    onSelectTrack(track, libraryDetailTracks)
                                    showLibrarySheet = false
                                    onCloseLibraryDetail()
                                }
                            }
                        }
                    }
                } else {
                    // Main Library Menu Tabs
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "我的音乐库",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        if (!isGuest) {
                            IconButton(onClick = onRefreshLibrary) {
                                Icon(Icons.Default.Refresh, contentDescription = "刷新音乐库", tint = Color(0xFF9FB4D6))
                            }
                        }
                    }

                    TabRow(
                        selectedTabIndex = libraryTab,
                        containerColor = Color(0xFF0A0F1B),
                        contentColor = Color.White,
                        indicator = { tabPositions ->
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(tabPositions[libraryTab]),
                                color = Color(0xFF67EFFF)
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                    ) {
                        Tab(
                            selected = libraryTab == 0,
                            onClick = { libraryTab = 0 },
                            text = { Text("创建(${createdPlaylists.size})", fontSize = 12.sp, maxLines = 1) }
                        )
                        Tab(
                            selected = libraryTab == 1,
                            onClick = { libraryTab = 1 },
                            text = { Text("收藏(${subscribedPlaylists.size})", fontSize = 12.sp, maxLines = 1) }
                        )
                        Tab(
                            selected = libraryTab == 2,
                            onClick = { libraryTab = 2 },
                            text = { Text("专辑(${albums.size})", fontSize = 12.sp, maxLines = 1) }
                        )
                        Tab(
                            selected = libraryTab == 3,
                            onClick = { libraryTab = 3 },
                            text = { Text("队列(${queueTracks.size})", fontSize = 12.sp, maxLines = 1) }
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    when {
                        libraryLoading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color(0xFF67EFFF))
                        }
                        libraryTab == 3 -> {
                            if (queueTracks.isEmpty()) {
                                EmptyHint("当前播放队列为空")
                            } else {
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    items(queueTracks, key = { it.id }) { track ->
                                        TrackRow(
                                            track = track,
                                            rowGapDp = fxSettings.shelfRowGapDp,
                                            showAlbum = fxSettings.shelfShowAlbumName
                                        ) {
                                            onSelectTrack(track, queueTracks)
                                            showLibrarySheet = false
                                        }
                                    }
                                }
                            }
                        }
                        isGuest -> GuestLibraryState(onLoginRequested)
                        libraryError.isNotEmpty() -> ErrorState(
                            libraryError,
                            actionLabel = "重新加载",
                            onAction = onRefreshLibrary
                        )
                        libraryTab == 0 -> {
                            if (createdPlaylists.isEmpty()) {
                                EmptyHint("暂无创建或喜欢的歌单")
                            } else {
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    items(createdPlaylists, key = { it.id }) { pl ->
                                        PlaylistRow(
                                            pl = pl,
                                            rowGapDp = fxSettings.shelfRowGapDp,
                                            showCount = fxSettings.shelfShowCounts
                                        ) { onOpenPlaylist(pl) }
                                    }
                                }
                            }
                        }
                        libraryTab == 1 -> {
                            if (subscribedPlaylists.isEmpty()) {
                                EmptyHint("暂无收藏的歌单")
                            } else {
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    items(subscribedPlaylists, key = { it.id }) { pl ->
                                        PlaylistRow(
                                            pl = pl,
                                            rowGapDp = fxSettings.shelfRowGapDp,
                                            showCount = fxSettings.shelfShowCounts
                                        ) { onOpenPlaylist(pl) }
                                    }
                                }
                            }
                        }
                        libraryTab == 2 -> {
                            if (albums.isEmpty()) {
                                EmptyHint("暂无收藏的专辑")
                            } else {
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    items(albums, key = { it.id }) { album ->
                                        AlbumRow(
                                            album = album,
                                            rowGapDp = fxSettings.shelfRowGapDp,
                                            showCount = fxSettings.shelfShowCounts
                                        ) { onOpenAlbum(album) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyHint(text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = Color(0xFF8EA1C2), fontSize = 13.sp)
    }
}

@Composable
private fun GuestLibraryState(onLoginRequested: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("当前为访客模式", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = "登录网易云账号后，可同步歌单、收藏与每日推荐",
                color = Color(0xFF9FB4D6),
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onLoginRequested,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3A7AFE))
            ) {
                Text("去登录", color = Color.White)
            }
        }
    }
}

@Composable
private fun ErrorState(message: String, actionLabel: String, onAction: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = message,
                color = Color(0xFFFF9AAA),
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3A7AFE))
            ) {
                Text(actionLabel, color = Color.White)
            }
        }
    }
}

@Composable
private fun PlaylistRow(
    pl: PlaylistItem,
    rowGapDp: Float = 10f,
    showCount: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = rowGapDp.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CoverThumbnail(
            url = pl.coverUrl,
            size = 42.dp,
            cornerRadius = 10.dp,
            placeholderBg = if (pl.isLiked) Color(0x44FF5A79) else Color(0x334066A8),
            placeholderIcon = if (pl.isLiked) Icons.Default.Favorite else Icons.Default.LibraryMusic,
            placeholderTint = if (pl.isLiked) Color(0xFFFF6B8B) else Color(0xFF7BE8FF)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = pl.name,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = if (pl.isLiked) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = buildString {
                if (pl.isLiked) append("我喜欢的音乐")
                if (showCount) {
                    if (isNotEmpty()) append(" · ")
                    append("${pl.trackCount} 首")
                }
            }
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    color = Color(0xFF9FB4D6),
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun AlbumRow(
    album: AlbumItem,
    rowGapDp: Float = 10f,
    showCount: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = rowGapDp.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CoverThumbnail(
            url = album.coverUrl,
            size = 42.dp,
            cornerRadius = 10.dp,
            placeholderBg = Color(0x336C5CE7),
            placeholderIcon = Icons.Default.Album,
            placeholderTint = Color(0xFFC3B5FF)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = album.name,
                color = Color.White,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (showCount) "${album.artist} · ${album.size} 首" else album.artist,
                color = Color(0xFF9FB4D6),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TrackRow(
    track: TrackItem,
    rowGapDp: Float = 9f,
    showAlbum: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = rowGapDp.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CoverThumbnail(
            url = track.coverUrl,
            size = 40.dp,
            cornerRadius = 8.dp
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.name,
                color = Color.White,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (showAlbum && track.album.isNotBlank()) "${track.artist} · ${track.album}" else track.artist,
                color = Color(0xFF9FB4D6),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
