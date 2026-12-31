package com.mineradio.mobile.net

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.mineradio.mobile.model.AlbumItem
import com.mineradio.mobile.model.PlaylistItem
import com.mineradio.mobile.model.QrLoginState
import com.mineradio.mobile.model.SecurityVerification
import com.mineradio.mobile.model.TrackItem
import com.mineradio.mobile.model.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Pure client-direct NetEase Cloud Music API client.
 * Communicates directly with music.163.com / interfacepc.music.163.com — no PC or backend needed.
 */
class NeteaseApi(context: Context) {
    private val prefs = context.getSharedPreferences("mineradio_netease_direct", Context.MODE_PRIVATE)
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val cookieMap = mutableMapOf<String, String>()
    private val deviceId: String

    init {
        deviceId = prefs.getString("device_id", null) ?: NeteaseCrypto.randomHex(32).also {
            prefs.edit().putString("device_id", it).apply()
        }
        loadCookies()
    }

    var cookie: String
        get() = buildCookieHeader()
        set(value) {
            cookieMap.clear()
            parseCookieStringInto(value, cookieMap)
            saveCookies()
        }

    private fun loadCookies() {
        val raw = prefs.getString("cookie", "").orEmpty()
        parseCookieStringInto(raw, cookieMap)
    }

    private fun saveCookies() {
        prefs.edit().putString("cookie", buildCookieHeader()).apply()
    }

    private fun parseCookieStringInto(raw: String, out: MutableMap<String, String>) {
        raw.split(";").forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                val k = part.substring(0, idx).trim()
                val v = part.substring(idx + 1).trim()
                if (k.isNotEmpty() && v.isNotEmpty()) out[k] = v
            }
        }
    }

    private fun captureSetCookies(headers: List<String>) {
        var changed = false
        for (h in headers) {
            val pair = h.substringBefore(";").trim()
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val k = pair.substring(0, idx).trim()
                val v = pair.substring(idx + 1).trim()
                if (k.isNotEmpty()) {
                    if (v.isEmpty()) cookieMap.remove(k) else cookieMap[k] = v
                    changed = true
                }
            }
        }
        if (changed) saveCookies()
    }

    private fun buildCookieHeader(): String {
        val merged = linkedMapOf<String, String>()
        merged["os"] = "pc"
        merged["appver"] = "3.1.17.204416"
        merged["osver"] = "Microsoft-Windows-10-Professional-build-19045-64bit"
        merged["channel"] = "netease"
        merged["deviceId"] = deviceId
        merged["__remember_me"] = "true"
        merged["ntes_kaola_ad"] = "1"
        merged.putAll(cookieMap)
        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun weapiPost(apiPath: String, payload: JSONObject): JSONObject {
        val csrf = cookieMap["__csrf"].orEmpty()
        payload.put("csrf_token", csrf)
        val enc = NeteaseCrypto.weapi(payload.toString())
        val targetUrl = "https://music.163.com/weapi/${apiPath.removePrefix("/api/")}"
        val form = FormBody.Builder()
            .add("params", enc.params)
            .add("encSecKey", enc.encSecKey)
            .build()
        val req = Request.Builder()
            .url(targetUrl)
            .header("User-Agent", WEAPI_UA)
            .header("Referer", "https://music.163.com")
            .header("Origin", "https://music.163.com")
            .header("Cookie", buildCookieHeader())
            .post(form)
            .build()
        client.newCall(req).execute().use { resp ->
            captureSetCookies(resp.headers("Set-Cookie"))
            return parseJsonResponse(resp)
        }
    }

    private fun eapiPost(apiPath: String, payload: JSONObject): JSONObject {
        val csrf = cookieMap["__csrf"].orEmpty()
        val now = System.currentTimeMillis()
        val headerObj = JSONObject().apply {
            put("osver", "Microsoft-Windows-10-Professional-build-19045-64bit")
            put("deviceId", deviceId)
            put("os", "pc")
            put("appver", "3.1.17.204416")
            put("versioncode", "140")
            put("mobilename", "")
            put("buildver", (now / 1000L).toString())
            put("resolution", "1920x1080")
            put("__csrf", csrf)
            put("channel", "netease")
            put("requestId", "${now}_${(1000..9999).random()}")
            cookieMap["MUSIC_U"]?.let { put("MUSIC_U", it) }
        }
        payload.put("header", headerObj)
        payload.put("e_r", false)
        val params = NeteaseCrypto.eapi(apiPath, payload.toString())
        val targetUrl = "https://interfacepc.music.163.com/eapi/${apiPath.removePrefix("/api/")}"
        val form = FormBody.Builder()
            .add("params", params)
            .build()
        val req = Request.Builder()
            .url(targetUrl)
            .header("User-Agent", EAPI_UA)
            .header("Referer", "https://music.163.com")
            .header("Cookie", buildCookieHeader())
            .post(form)
            .build()
        client.newCall(req).execute().use { resp ->
            captureSetCookies(resp.headers("Set-Cookie"))
            return parseJsonResponse(resp)
        }
    }

    private fun parseJsonResponse(resp: Response): JSONObject {
        val body = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) {
            throw IllegalStateException("网易云请求失败（HTTP ${resp.code}），请稍后重试")
        }
        if (body.isBlank()) {
            throw IllegalStateException("网易云返回空响应（HTTP ${resp.code}），请稍后重试或改用扫码登录")
        }
        return runCatching { JSONObject(body) }.getOrElse {
            throw IllegalStateException("网易云返回数据格式异常，请稍后重试", it)
        }
    }

    /** 将网易云业务错误码转成可操作的中文提示，避免把失败当成空列表或空播放地址。 */
    private fun errorMessage(json: JSONObject, fallback: String): String {
        val serverMessage = json.optString("message").ifBlank { json.optString("msg") }
        return when (json.optInt("code", 0)) {
            502 -> "账号或密码错误"
            -462 -> "网易云要求完成安全验证，请改用“网页”登录并在官方页面完成验证"
            else -> serverMessage.ifBlank { fallback }
        }
    }

    /** -462 的 data 中有网易云签发的一次性官方验证地址；不能由客户端自行拼造或重复使用旧地址。 */
    private fun verificationRequiredOrNull(json: JSONObject): SecurityVerificationRequiredException? {
        if (json.optInt("code", 0) != -462) return null
        val data = json.optJSONObject("data")
            ?: runCatching { JSONObject(json.optString("data")) }.getOrNull()
            ?: return null
        val url = data.optString("url").trim().ifBlank { data.optString("verifyUrl").trim() }
        if (!url.startsWith("https://", ignoreCase = true)) return null
        val verification = SecurityVerification(
            url = url,
            type = data.optInt("verifyType", json.optInt("verifyType", 0)),
            blockText = data.optString("blockText").ifBlank { json.optString("message") }
        )
        return SecurityVerificationRequiredException(verification)
    }

    private fun requireSuccess(json: JSONObject, fallback: String): JSONObject {
        if (json.optInt("code", 0) != 200) {
            throw IllegalStateException(errorMessage(json, fallback))
        }
        return json
    }

    // ---- Auth: QR Code ----
    suspend fun createQrLogin(): QrLoginState = withContext(Dispatchers.IO) {
        val res = eapiPost("/api/login/qrcode/unikey", JSONObject().put("type", 3))
        val key = res.optString("unikey").ifBlank {
            res.optJSONObject("data")?.optString("unikey").orEmpty()
        }
        if (key.isEmpty()) {
            throw IllegalStateException(errorMessage(res, "获取登录二维码失败"))
        }
        val qrUrl = "https://music.163.com/login?codekey=$key"
        QrLoginState(
            key = key,
            qrBase64 = "",
            qrUrl = qrUrl,
            code = 801,
            message = "请使用网易云音乐 App 扫码登录"
        )
    }

    suspend fun checkQrLogin(key: String): QrLoginState = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("key", key)
            .put("type", 3)
        val json = eapiPost("/api/login/qrcode/client/login", payload)
        val code = json.optInt("code", 0)
        val msg = json.optString("message", "")
        if (code == -462) {
            throw (verificationRequiredOrNull(json)
                ?: IllegalStateException(errorMessage(json, "网易云要求完成安全验证，请稍后重试")))
        }
        if (code !in 800..803) {
            throw IllegalStateException(errorMessage(json, "获取扫码状态失败，请刷新二维码重试"))
        }
        QrLoginState(
            key = key,
            code = code,
            message = when (code) {
                800 -> "二维码已过期，请重新获取"
                801 -> "等待扫码..."
                802 -> "已扫码，请在手机上确认登录"
                803 -> "登录成功"
                else -> msg.ifEmpty { "状态: $code" }
            },
            cookie = if (code == 803) buildCookieHeader() else ""
        )
    }

    // ---- Auth: Account / Password ----
    suspend fun loginByPassword(
        account: String,
        password: String,
        countryCode: String = "86"
    ): Result<UserProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = account.trim()
            val isEmail = trimmed.contains("@")
            val json = if (isEmail) {
                val payload = JSONObject()
                    .put("type", "0")
                    .put("https", "true")
                    .put("username", trimmed)
                    .put("password", NeteaseCrypto.md5(password))
                    .put("rememberLogin", "true")
                eapiPost("/api/w/login", payload)
            } else {
                val payload = JSONObject()
                    .put("type", "1")
                    .put("https", "true")
                    .put("phone", trimmed)
                    .put("countrycode", countryCode.ifBlank { "86" })
                    .put("password", NeteaseCrypto.md5(password))
                    .put("remember", "true")
                    .put("secureCaptcha", "")
                weapiPost("/api/w/login/cellphone", payload)
            }
            val code = json.optInt("code", 0)
            if (code == -462) {
                throw (verificationRequiredOrNull(json)
                    ?: IllegalStateException(errorMessage(json, "网易云要求完成安全验证，请打开官方 App 完成验证后重试")))
            }
            if (code != 200) {
                throw IllegalStateException(errorMessage(json, "登录失败，请稍后重试或改用扫码登录"))
            }
            if (cookieMap["MUSIC_U"].isNullOrBlank()) {
                throw IllegalStateException("未获取到登录凭证，请改用扫码登录")
            }
            parseProfile(json.optJSONObject("profile"))
                ?: throw IllegalStateException("登录成功但未获取到用户资料，请重试或改用扫码登录")
        }
    }

    suspend fun loginStatus(): UserProfile? = withContext(Dispatchers.IO) {
        if (cookieMap["MUSIC_U"].isNullOrBlank()) return@withContext null
        runCatching {
            val json = weapiPost("/api/w/nuser/account/get", JSONObject())
            if (json.optInt("code") != 200) return@runCatching null
            parseProfile(json.optJSONObject("profile"))
        }.getOrNull()
    }

    /**
     * Import the complete cookie jar produced by the official H5 login page, then ask NetEase
     * who owns that session. Only a server-confirmed profile is accepted. If validation fails,
     * restore the previous native session so a transient network error cannot corrupt it.
     */
    suspend fun loginWithWebSession(rawWebCookies: String): UserProfile = withContext(Dispatchers.IO) {
        val incoming = linkedMapOf<String, String>()
        parseCookieStringInto(rawWebCookies, incoming)
        val token = incoming["MUSIC_U"]
        if (token.isNullOrBlank() || token.equals("deleted", ignoreCase = true)) {
            throw IllegalStateException("登录页尚未完成登录，请继续在官方页面完成验证")
        }
        // Some web login variants omit __csrf from the readable/native cookie snapshot. Keep a
        // stable local token so WEAPI's csrf_token and cookie agree, as browsers do.
        if (incoming["__csrf"].isNullOrBlank()) {
            incoming["__csrf"] = NeteaseCrypto.randomHex(64)
        }
        val previous = cookieMap.toMap()
        try {
            cookieMap.clear()
            cookieMap.putAll(incoming)
            saveCookies()
            val json = weapiPost("/api/w/nuser/account/get", JSONObject())
            val code = json.optInt("code", 0)
            if (code != 200) {
                throw IllegalStateException(errorMessage(json, "同步网易云登录状态失败，请重试"))
            }
            parseProfile(json.optJSONObject("profile"))
                ?: throw IllegalStateException("已获取登录凭证，但未获取到用户资料，请重试")
        } catch (error: Throwable) {
            cookieMap.clear()
            cookieMap.putAll(previous)
            saveCookies()
            throw error
        }
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        runCatching { weapiPost("/api/logout", JSONObject()) }
        cookieMap.clear()
        saveCookies()
    }

    // ---- Library & Discovery ----
    suspend fun getUserPlaylists(uid: String): List<PlaylistItem> = withContext(Dispatchers.IO) {
        val all = mutableListOf<PlaylistItem>()
        var offset = 0
        val pageSize = 100
        while (offset < 2000) {
            val payload = JSONObject()
                .put("uid", uid)
                .put("limit", pageSize)
                .put("offset", offset)
                .put("includeVideo", true)
            val json = requireSuccess(weapiPost("/api/user/playlist", payload), "获取歌单失败，请稍后重试")
            val arr = json.optJSONArray("playlist") ?: break
            if (arr.length() == 0) break
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val specialType = o.optInt("specialType", 0)
                val creatorUid = o.optJSONObject("creator")?.optString("userId").orEmpty()
                val subscribed = o.optBoolean("subscribed", creatorUid.isNotEmpty() && creatorUid != uid)
                all.add(
                    PlaylistItem(
                        id = o.optString("id"),
                        name = o.optString("name"),
                        coverUrl = o.optString("coverImgUrl").replace("http://", "https://"),
                        trackCount = o.optInt("trackCount", 0),
                        subscribed = subscribed,
                        isLiked = specialType == 5 || (offset == 0 && i == 0 && !subscribed)
                    )
                )
            }
            if (!json.optBoolean("more", false)) break
            offset += arr.length()
        }
        all
    }

    suspend fun getSubscribedAlbums(): List<AlbumItem> = withContext(Dispatchers.IO) {
        val all = mutableListOf<AlbumItem>()
        var offset = 0
        val pageSize = 100
        while (offset < 2000) {
            val payload = JSONObject()
                .put("limit", pageSize)
                .put("offset", offset)
                .put("total", true)
            val json = requireSuccess(weapiPost("/api/album/sublist", payload), "获取收藏专辑失败，请稍后重试")
            val arr = json.optJSONArray("data") ?: break
            if (arr.length() == 0) break
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val artistsArr = o.optJSONArray("artists")
                val artistNames = buildList {
                    if (artistsArr != null) {
                        for (j in 0 until artistsArr.length()) {
                            val name = artistsArr.optJSONObject(j)?.optString("name").orEmpty()
                            if (name.isNotBlank()) add(name)
                        }
                    }
                }.joinToString(" / ")
                all.add(
                    AlbumItem(
                        id = o.optString("id"),
                        name = o.optString("name"),
                        artist = artistNames,
                        coverUrl = o.optString("picUrl").replace("http://", "https://"),
                        size = o.optInt("size", 0)
                    )
                )
            }
            if (!json.optBoolean("hasMore", false)) break
            offset += arr.length()
        }
        all
    }

    suspend fun getAlbumTracks(albumId: String): List<TrackItem> = withContext(Dispatchers.IO) {
        val json = requireSuccess(
            weapiPost("/api/v1/album/$albumId", JSONObject()),
            "获取专辑曲目失败，请稍后重试"
        )
        val fallbackCover = json.optJSONObject("album")
            ?.optString("picUrl")
            .orEmpty()
            .replace("http://", "https://")
        parseTracksFromArray(json.optJSONArray("songs")).map { track ->
            if (track.coverUrl.isBlank() && fallbackCover.isNotBlank()) {
                track.copy(coverUrl = fallbackCover)
            } else {
                track
            }
        }
    }

    suspend fun getPlaylistTracks(playlistId: String, limit: Int = 60, offset: Int = 0): List<TrackItem> =
        withContext(Dispatchers.IO) {
            val detail = requireSuccess(
                eapiPost(
                    "/api/v6/playlist/detail",
                    JSONObject()
                        .put("id", playlistId)
                        .put("n", 100000)
                        .put("s", 8)
                ),
                "获取歌单详情失败，请稍后重试"
            )
            val trackIds = detail.optJSONObject("playlist")?.optJSONArray("trackIds")
                ?: return@withContext emptyList()
            val end = minOf(trackIds.length(), offset + limit)
            if (offset >= end) return@withContext emptyList()
            val idsArray = JSONArray()
            for (i in offset until end) {
                val id = trackIds.getJSONObject(i).optLong("id")
                idsArray.put(JSONObject().put("id", id))
            }
            val songsResp = requireSuccess(
                // 网易云当前要求歌曲详情走 weapi；与播放列表详情（eapi）分开，避免混淆两套协议。
                weapiPost("/api/v3/song/detail", JSONObject().put("c", idsArray.toString())),
                "获取歌单歌曲失败，请稍后重试"
            )
            parseTracksFromArray(songsResp.optJSONArray("songs"))
        }

    suspend fun getDailyRecommendations(): List<TrackItem> = withContext(Dispatchers.IO) {
        val json = requireSuccess(
            weapiPost("/api/v3/discovery/recommend/songs", JSONObject()),
            "获取每日推荐失败，请稍后重试"
        )
        val arr = json.optJSONObject("data")?.optJSONArray("dailySongs")
        parseTracksFromArray(arr)
    }

    suspend fun searchSongs(keywords: String, limit: Int = 30): List<TrackItem> = withContext(Dispatchers.IO) {
        if (keywords.isBlank()) return@withContext emptyList()
        val payload = JSONObject()
            .put("s", keywords.trim())
            .put("type", 1)
            .put("limit", limit)
            .put("offset", 0)
            .put("total", true)
        val json = requireSuccess(eapiPost("/api/cloudsearch/pc", payload), "搜索歌曲失败，请稍后重试")
        val arr = json.optJSONObject("result")?.optJSONArray("songs")
        parseTracksFromArray(arr)
    }

    // ---- Playback & Lyrics ----
    suspend fun getSongUrl(trackId: String, level: String = "standard"): String = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("ids", "[$trackId]")
            .put("level", level)
            .put("encodeType", "flac")
        val json = requireSuccess(
            eapiPost("/api/song/enhance/player/url/v1", payload),
            "获取播放地址失败，请稍后重试"
        )
        val url = json.optJSONArray("data")?.optJSONObject(0)?.optString("url").orEmpty()
        url.replace("http://", "https://")
    }

    suspend fun getLyric(trackId: String): Pair<String, String> = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("id", trackId)
            .put("tv", -1)
            .put("lv", -1)
            .put("rv", -1)
            .put("kv", -1)
            .put("_nmclfl", 1)
        val json = requireSuccess(eapiPost("/api/song/lyric", payload), "获取歌词失败")
        val lrc = json.optJSONObject("lrc")?.optString("lyric").orEmpty()
        val tlyric = json.optJSONObject("tlyric")?.optString("lyric").orEmpty()
        lrc to tlyric
    }

    suspend fun fetchBitmap(url: String): Bitmap? = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext null
        runCatching {
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.byteStream()?.let { BitmapFactory.decodeStream(it) }
            }
        }.getOrNull()
    }

    private fun parseProfile(p: JSONObject?): UserProfile? {
        if (p == null) return null
        val uid = p.optString("userId")
        if (uid.isBlank() || uid == "0") return null
        return UserProfile(
            userId = uid,
            nickname = p.optString("nickname"),
            avatarUrl = p.optString("avatarUrl").replace("http://", "https://"),
            vipType = p.optInt("vipType", 0)
        )
    }

    private fun parseTracksFromArray(arr: JSONArray?): List<TrackItem> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val song = arr.optJSONObject(i) ?: continue
                val artistsArr = song.optJSONArray("ar") ?: song.optJSONArray("artists")
                val artistNames = buildList {
                    if (artistsArr != null) {
                        for (j in 0 until artistsArr.length()) {
                            val name = artistsArr.optJSONObject(j)?.optString("name").orEmpty()
                            if (name.isNotBlank()) add(name)
                        }
                    }
                }.joinToString(" / ")
                val album = song.optJSONObject("al") ?: song.optJSONObject("album")
                add(
                    TrackItem(
                        id = song.optString("id"),
                        name = song.optString("name"),
                        artist = artistNames,
                        album = album?.optString("name").orEmpty(),
                        coverUrl = album?.optString("picUrl").orEmpty().replace("http://", "https://"),
                        durationMs = song.optLong("dt", song.optLong("duration", 0L))
                    )
                )
            }
        }
    }

    companion object {
        private const val WEAPI_UA =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36 Edg/124.0.0.0"
        private const val EAPI_UA =
            "Mozilla/5.0 (Windows NT 10.0; WOW64) AppleWebKit/537.36 (KHTML, like Gecko) Safari/537.36 Chrome/91.0.4472.164 NeteaseMusicDesktop/3.1.29.205117"
    }
}
