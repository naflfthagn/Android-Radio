package com.mineradio.mobile

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.mineradio.mobile.audio.AudioAnalyzer
import com.mineradio.mobile.gl.MineradioGLSurfaceView
import com.mineradio.mobile.gl.MineradioRenderer
import com.mineradio.mobile.lyrics.LrcParser
import com.mineradio.mobile.model.AlbumItem
import com.mineradio.mobile.model.FxSettings
import com.mineradio.mobile.model.FxSettingsStore
import com.mineradio.mobile.model.LyricLine
import com.mineradio.mobile.model.PlaylistItem
import com.mineradio.mobile.model.TrackItem
import com.mineradio.mobile.model.UserProfile
import com.mineradio.mobile.model.VisualPreset
import com.mineradio.mobile.net.NeteaseApi
import com.mineradio.mobile.ui.LoginScreen
import com.mineradio.mobile.ui.OfficialWebSession
import com.mineradio.mobile.ui.PlayerScreen
import com.mineradio.mobile.ui.runApiCall
import com.mineradio.mobile.ui.userFacingMessage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    companion object {
        private const val SETTINGS_PREFS = "mineradio_settings"
        private const val PREF_AUTO_PLAY_NEXT = "auto_play_next"
    }

    private lateinit var api: NeteaseApi
    private var renderer: MineradioRenderer? = null
    private var glView: MineradioGLSurfaceView? = null
    private lateinit var audio: AudioAnalyzer
    private var latestFxSettings = FxSettings()
    private val latestSpectrum = FloatArray(64)
    private var playbackEndedHandler: (() -> Unit)? = null
    private var appInForeground by mutableStateOf(false)

    private fun ensureGlStage(): MineradioGLSurfaceView {
        val existing = glView
        if (existing != null) return existing
        val r = MineradioRenderer().apply { fxSettings = latestFxSettings }
        val v = MineradioGLSurfaceView(this, r)
        renderer = r
        glView = v
        return v
    }

    private fun releaseGlStage() {
        glView?.onPause()
        glView = null
        renderer = null
    }

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) audio.attachVisualizerIfPermitted()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        api = NeteaseApi(applicationContext)
        audio = AudioAnalyzer(
            context = applicationContext,
            onFeatures = { features -> renderer?.audioFeatures = features },
            onPlaybackChanged = { playing -> renderer?.isPlaying = playing },
            onTrackEnded = { playbackEndedHandler?.invoke() },
            onSpectrum = { bins ->
                val n = minOf(latestSpectrum.size, bins.size)
                System.arraycopy(bins, 0, latestSpectrum, 0, n)
            }
        )

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }

        setContent {
            val scope = rememberCoroutineScope()
            val settingsPrefs = remember { getSharedPreferences(SETTINGS_PREFS, MODE_PRIVATE) }
            var autoPlayNext by remember {
                mutableStateOf(settingsPrefs.getBoolean(PREF_AUTO_PLAY_NEXT, true))
            }
            var fxSettings by remember {
                mutableStateOf(FxSettingsStore.load(applicationContext).also { latestFxSettings = it })
            }
            var playbackRequestId by remember { mutableIntStateOf(0) }
            var loggedIn by remember { mutableStateOf(false) }
            var guestMode by remember { mutableStateOf(false) }
            var profile by remember { mutableStateOf<UserProfile?>(null) }
            var playlists by remember { mutableStateOf<List<PlaylistItem>>(emptyList()) }
            var albums by remember { mutableStateOf<List<AlbumItem>>(emptyList()) }
            var queue by remember { mutableStateOf<List<TrackItem>>(emptyList()) }
            var currentIdx by remember { mutableIntStateOf(-1) }
            var searchResults by remember { mutableStateOf<List<TrackItem>>(emptyList()) }
            var libraryDetailTitle by remember { mutableStateOf("") }
            var libraryDetailTracks by remember { mutableStateOf<List<TrackItem>>(emptyList()) }
            var libraryLoading by remember { mutableStateOf(false) }
            var libraryError by remember { mutableStateOf("") }
            var libraryDetailError by remember { mutableStateOf("") }
            var searchLoading by remember { mutableStateOf(false) }
            var searchPerformed by remember { mutableStateOf(false) }
            var searchError by remember { mutableStateOf("") }
            var libraryRequestId by remember { mutableIntStateOf(0) }
            var libraryDetailRequestId by remember { mutableIntStateOf(0) }
            var searchRequestId by remember { mutableIntStateOf(0) }
            var preset by remember { mutableStateOf(VisualPreset.SILK) }
            var lyrics by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
            var lastLyricIdx by remember { mutableIntStateOf(-2) }
            var positionMs by remember { mutableLongStateOf(0L) }
            var durationMs by remember { mutableLongStateOf(0L) }
            var isPlaying by remember { mutableStateOf(false) }
            var statusHint by remember { mutableStateOf("轻触画布产生涟漪 · 拖动旋转 · 双指缩放") }

            fun loadUserLibrary(user: UserProfile?) {
                if (user == null) return
                val requestId = ++libraryRequestId
                scope.launch {
                    libraryLoading = true
                    libraryError = ""
                    val failures = mutableListOf<String>()
                    val playlistResult = runApiCall { api.getUserPlaylists(user.userId) }
                    if (requestId != libraryRequestId) return@launch
                    playlistResult.onSuccess { playlists = it }.onFailure {
                        failures += it.userFacingMessage("获取歌单失败，请稍后重试")
                    }
                    val albumResult = runApiCall { api.getSubscribedAlbums() }
                    if (requestId != libraryRequestId) return@launch
                    albumResult.onSuccess { albums = it }.onFailure {
                        failures += it.userFacingMessage("获取收藏专辑失败，请稍后重试")
                    }
                    if (queue.isEmpty()) {
                        val dailyResult = runApiCall { api.getDailyRecommendations() }
                        if (requestId != libraryRequestId) return@launch
                        dailyResult.onSuccess { if (it.isNotEmpty()) queue = it }.onFailure {
                            failures += it.userFacingMessage("获取每日推荐失败，请稍后重试")
                        }
                    }
                    libraryLoading = false
                    // 保留已成功加载的部分；其余接口失败时明确提示，不再伪装成“空歌单”。
                    libraryError = failures.firstOrNull().orEmpty()
                }
            }

            fun playTrackAt(index: Int, sourceList: List<TrackItem>) {
                if (sourceList.isEmpty()) return
                val safeIdx = ((index % sourceList.size) + sourceList.size) % sourceList.size
                val track = sourceList[safeIdx]
                val requestId = ++playbackRequestId
                queue = sourceList
                currentIdx = safeIdx
                statusHint = "正在加载 ${track.name}..."
                lyrics = emptyList()
                lastLyricIdx = -2
                renderer?.enqueueLyric(track.name, track.artist)
                scope.launch {
                    val urlResult = runApiCall { api.getSongUrl(track.id) }
                    if (requestId != playbackRequestId) return@launch
                    val url = urlResult.getOrNull().orEmpty()
                    if (urlResult.isFailure) {
                        statusHint = urlResult.exceptionOrNull()
                            ?.userFacingMessage("获取播放地址失败，请稍后重试")
                            ?: "获取播放地址失败，请稍后重试"
                    } else if (url.isNotBlank()) {
                        audio.playUrl(url)
                        statusHint = "正在播放"
                    } else {
                        statusHint = "该歌曲暂无播放地址（可能需要会员或登录）"
                    }
                    val cover = runCatching { api.fetchBitmap(track.coverUrl) }.getOrNull()
                    if (requestId != playbackRequestId) return@launch
                    cover?.let { renderer?.enqueueCoverBitmap(it) }
                    runCatching { api.getLyric(track.id) }.onSuccess { (lrc, tlyric) ->
                        if (requestId != playbackRequestId) return@launch
                        lyrics = LrcParser.parse(lrc, tlyric)
                        lastLyricIdx = -2
                    }
                }
            }

            // ExoPlayer reports natural completion on the main thread. Keep the
            // handler fresh so it sees the latest queue, index and switch value.
            playbackEndedHandler = {
                if (autoPlayNext && currentIdx in queue.indices) {
                    playTrackAt(currentIdx + 1, queue)
                }
            }

            // Try restoring existing cookie session on startup
            LaunchedEffect(Unit) {
                val restored = api.loginStatus()
                if (restored != null) {
                    profile = restored
                    loggedIn = true
                    loadUserLibrary(restored)
                }
            }

            // Sync playback position & 3D lyrics stage
            LaunchedEffect(loggedIn, guestMode, lyrics) {
                while (loggedIn || guestMode) {
                    isPlaying = audio.player.isPlaying
                    positionMs = audio.player.currentPosition.coerceAtLeast(0L)
                    durationMs = audio.player.duration.takeIf { it > 0 } ?: 0L
                    if (lyrics.isNotEmpty()) {
                        val (idx, progress) = LrcParser.activeLineAndProgress(lyrics, positionMs)
                        renderer?.lyricProgress = progress
                        if (idx != lastLyricIdx && idx in lyrics.indices) {
                            lastLyricIdx = idx
                            val line = lyrics[idx]
                            renderer?.enqueueLyric(line.text, line.translation)
                        }
                    }
                    delay(80)
                }
            }

            if (!loggedIn && !guestMode) {
                LoginScreen(
                    api = api,
                    isAppForeground = appInForeground,
                    onLoginSuccess = { p ->
                        profile = p
                        ensureGlStage()
                        loggedIn = true
                        guestMode = false
                        loadUserLibrary(p)
                    },
                    onSkipAsGuest = {
                        ensureGlStage()
                        guestMode = true
                        renderer?.enqueueLyric("AndroidRadio", "轻触画布产生涟漪 · 双击回正视角")
                    }
                )
            } else {
                val activeGlView = remember { ensureGlStage() }
                val currentTrack = queue.getOrNull(currentIdx)
                PlayerScreen(
                    glView = activeGlView,
                    profile = profile,
                    currentTrack = currentTrack,
                    isPlaying = isPlaying,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    preset = preset,
                    playlists = playlists,
                    albums = albums,
                    queueTracks = queue,
                    searchResults = searchResults,
                    libraryDetailTitle = libraryDetailTitle,
                    libraryDetailTracks = libraryDetailTracks,
                    libraryLoading = libraryLoading,
                    isGuest = guestMode && !loggedIn,
                    libraryError = libraryError,
                    libraryDetailError = libraryDetailError,
                    searchLoading = searchLoading,
                    searchPerformed = searchPerformed,
                    searchError = searchError,
                    statusHint = statusHint,
                    autoPlayNext = autoPlayNext,
                    fxSettings = fxSettings,
                    spectrumProvider = { latestSpectrum },
                    onFxSettingsChange = { updated ->
                        fxSettings = updated
                        latestFxSettings = updated
                        renderer?.fxSettings = updated
                        FxSettingsStore.save(applicationContext, updated)
                    },
                    onPresetSelected = {
                        preset = it
                        renderer?.currentPreset = it
                    },
                    onTogglePlay = { audio.togglePlayPause() },
                    onPrev = { playTrackAt(currentIdx - 1, queue) },
                    onNext = { playTrackAt(currentIdx + 1, queue) },
                    onSeek = { audio.seekTo(it) },
                    onSearch = { q ->
                        val query = q.trim()
                        val requestId = ++searchRequestId
                        searchError = ""
                        if (query.isEmpty()) {
                            searchLoading = false
                            searchPerformed = false
                            searchResults = emptyList()
                        } else {
                            scope.launch {
                                searchLoading = true
                                searchPerformed = false
                                searchResults = emptyList()
                                val result = runApiCall { api.searchSongs(query) }
                                if (requestId != searchRequestId) return@launch
                                searchLoading = false
                                searchPerformed = true
                                result.onSuccess { searchResults = it }.onFailure { err ->
                                    searchError = err.userFacingMessage("搜索歌曲失败，请稍后重试")
                                }
                            }
                        }
                    },
                    onRefreshLibrary = { loadUserLibrary(profile) },
                    onAutoPlayNextChange = { enabled ->
                        autoPlayNext = enabled
                        settingsPrefs.edit().putBoolean(PREF_AUTO_PLAY_NEXT, enabled).apply()
                    },
                    onLoginRequested = {
                        releaseGlStage()
                        guestMode = false
                    },
                    onOpenPlaylist = { pl ->
                        val requestId = ++libraryDetailRequestId
                        libraryDetailTitle = pl.name
                        libraryDetailTracks = emptyList()
                        libraryDetailError = ""
                        scope.launch {
                            libraryLoading = true
                            try {
                                val result = runApiCall {
                                    api.getPlaylistTracks(pl.id, limit = 200, offset = 0)
                                }
                                if (requestId != libraryDetailRequestId) return@launch
                                result.onSuccess { libraryDetailTracks = it }.onFailure { err ->
                                    libraryDetailError = err.userFacingMessage("获取歌单曲目失败，请稍后重试")
                                }
                            } finally {
                                if (requestId == libraryDetailRequestId) libraryLoading = false
                            }
                        }
                    },
                    onOpenAlbum = { album ->
                        val requestId = ++libraryDetailRequestId
                        libraryDetailTitle = album.name
                        libraryDetailTracks = emptyList()
                        libraryDetailError = ""
                        scope.launch {
                            libraryLoading = true
                            try {
                                val result = runApiCall { api.getAlbumTracks(album.id) }
                                if (requestId != libraryDetailRequestId) return@launch
                                result.onSuccess { libraryDetailTracks = it }.onFailure { err ->
                                    libraryDetailError = err.userFacingMessage("获取专辑曲目失败，请稍后重试")
                                }
                            } finally {
                                if (requestId == libraryDetailRequestId) libraryLoading = false
                            }
                        }
                    },
                    onCloseLibraryDetail = {
                        libraryDetailRequestId++
                        libraryDetailTitle = ""
                        libraryDetailTracks = emptyList()
                        libraryDetailError = ""
                        libraryLoading = false
                    },
                    onSelectTrack = { track, list ->
                        val idx = list.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                        playTrackAt(idx, list)
                    },
                    onLogout = {
                        playbackRequestId++
                        libraryRequestId++
                        libraryDetailRequestId++
                        searchRequestId++
                        scope.launch {
                            api.logout()
                            // Also forget the browser session used by official-web login.
                            OfficialWebSession.clearCookies()
                            audio.player.pause()
                            releaseGlStage()
                            profile = null
                            loggedIn = false
                            guestMode = false
                            playlists = emptyList()
                            albums = emptyList()
                            queue = emptyList()
                            libraryDetailTitle = ""
                            libraryDetailTracks = emptyList()
                            libraryError = ""
                            libraryDetailError = ""
                            libraryLoading = false
                            searchResults = emptyList()
                            searchError = ""
                            searchPerformed = false
                            searchLoading = false
                            currentIdx = -1
                        }
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        appInForeground = true
        glView?.onResume()
    }

    override fun onPause() {
        appInForeground = false
        glView?.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        playbackEndedHandler = null
        audio.release()
        super.onDestroy()
    }
}
