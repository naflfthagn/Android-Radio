package com.mineradio.mobile.model

data class UserProfile(
    val userId: String,
    val nickname: String,
    val avatarUrl: String,
    val vipType: Int = 0
)

data class PlaylistItem(
    val id: String,
    val name: String,
    val coverUrl: String,
    val trackCount: Int,
    val subscribed: Boolean = false,
    val isLiked: Boolean = false
)

data class AlbumItem(
    val id: String,
    val name: String,
    val artist: String,
    val coverUrl: String,
    val size: Int
)

data class TrackItem(
    val id: String,
    val name: String,
    val artist: String,
    val album: String,
    val coverUrl: String,
    val durationMs: Long
)

data class LyricLine(
    val timeMs: Long,
    val text: String,
    val translation: String = ""
)

enum class VisualPreset(val shaderIndex: Int, val label: String) {
    SILK(0, "封面粒子"),
    TUNNEL(1, "滚筒隧道"),
    ORBIT(2, "星球"),
    VINYL(4, "唱片"),
    STAR_RIVER(5, "星河"),
    SONIC_WORKSHOP(8, "音域回响"),
    ECLIPSE(9, "月蚀圣环"),
    NEON_DRIZZLE(10, "雨幕霓虹"),
    PRISM_FLOCK(11, "折光蝶群"),
    ABYSSAL_BLOOM(12, "深海绽放")
}

data class AudioFeatures(
    val bass: Float = 0f,
    val mid: Float = 0f,
    val treble: Float = 0f,
    val beat: Float = 0f,
    val energy: Float = 0f
)

data class QrLoginState(
    val key: String = "",
    val qrBase64: String = "",
    val qrUrl: String = "",
    val code: Int = 0,
    val message: String = "点击生成登录二维码",
    val cookie: String = ""
)

/** 网易云返回的官方人机验证入口；只保留打开验证页所需的信息，不持久化 token。 */
data class SecurityVerification(
    val url: String,
    val type: Int = 0,
    val blockText: String = ""
)
