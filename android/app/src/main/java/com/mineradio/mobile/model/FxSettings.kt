package com.mineradio.mobile.model

import android.content.Context
import org.json.JSONObject

/**
 * Adjustable visual, motion, lyric stage, UI, and playlist-shelf parameters.
 * Modeled after Mineradio PC's `fxDefaults` (00-state/04-fx-defaults.js).
 */
data class FxSettings(
    // ---- 粒子 (Particles) ----
    val intensity: Float = 0.92f,
    val depth: Float = 1.0f,
    val pointScale: Float = 1.15f,
    val speed: Float = 1.0f,
    val twist: Float = 0.0f,
    val colorBoost: Float = 1.15f,
    val scatter: Float = 0.0f,
    val alpha: Float = 0.96f,
    val bloomEnabled: Boolean = true,
    val bloomStrength: Float = 0.48f,

    // ---- 动效与镜头 (Motion & Camera) ----
    val cinemaEnabled: Boolean = true,
    val cinemaShake: Float = 0.50f,
    val backgroundStarRiver: Boolean = true,
    val starRiverOpacity: Float = 0.36f,
    val vinylSpinSpeed: Float = 0.42f,
    val rippleStrength: Float = 1.0f,
    val linkParticleToVolume: Boolean = true,
    val fixedParticleMultiplier: Float = 0.85f,

    // ---- 歌词舞台 (Lyrics Stage) ----
    val lyricEnabled: Boolean = true,
    val lyricScale: Float = 1.0f,
    val lyricOffsetY: Float = -1.65f,
    val lyricOffsetZ: Float = 1.55f,
    val lyricOpacity: Float = 0.96f,
    val lyricVerticalFloat: Boolean = true,
    val lyricStarRiver: Boolean = true,
    val lyricRiverOpacity: Float = 0.65f,

    // ---- 界面 (UI) ----
    val hudGradientOpacity: Float = 0.78f,
    val showPresetBar: Boolean = true,

    // ---- 歌单架 (Playlist Shelf) ----
    val shelfHeightFraction: Float = 0.82f,
    val shelfBgOpacity: Float = 0.94f,
    val shelfRowGapDp: Float = 10f,
    val shelfShowCounts: Boolean = true,
    val shelfShowAlbumName: Boolean = true
)

object FxSettingsStore {
    private const val PREFS = "mineradio_fx_settings"
    private const val KEY_JSON = "fx_json"

    fun load(context: Context): FxSettings {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_JSON, null) ?: return FxSettings()
        return runCatching {
            val j = JSONObject(raw)
            val d = FxSettings()
            FxSettings(
                intensity = j.f("intensity", d.intensity).coerceIn(0.2f, 2.0f),
                depth = j.f("depth", d.depth).coerceIn(0.0f, 2.0f),
                pointScale = j.f("pointScale", d.pointScale).coerceIn(0.5f, 2.2f),
                speed = j.f("speed", d.speed).coerceIn(0.2f, 2.5f),
                twist = j.f("twist", d.twist).coerceIn(0.0f, 1.5f),
                colorBoost = j.f("colorBoost", d.colorBoost).coerceIn(0.5f, 2.0f),
                scatter = j.f("scatter", d.scatter).coerceIn(0.0f, 1.2f),
                alpha = j.f("alpha", d.alpha).coerceIn(0.2f, 1.0f),
                bloomEnabled = j.optBoolean("bloomEnabled", d.bloomEnabled),
                bloomStrength = j.f("bloomStrength", d.bloomStrength).coerceIn(0.0f, 1.2f),

                cinemaEnabled = j.optBoolean("cinemaEnabled", d.cinemaEnabled),
                cinemaShake = j.f("cinemaShake", d.cinemaShake).coerceIn(0.0f, 1.5f),
                backgroundStarRiver = j.optBoolean("backgroundStarRiver", d.backgroundStarRiver),
                starRiverOpacity = j.f("starRiverOpacity", d.starRiverOpacity).coerceIn(0.0f, 1.0f),
                vinylSpinSpeed = j.f("vinylSpinSpeed", d.vinylSpinSpeed).coerceIn(0.1f, 1.5f),
                rippleStrength = j.f("rippleStrength", d.rippleStrength).coerceIn(0.2f, 1.8f),
                linkParticleToVolume = j.optBoolean("linkParticleToVolume", d.linkParticleToVolume),
                fixedParticleMultiplier = j.f("fixedParticleMultiplier", d.fixedParticleMultiplier).coerceIn(0.0f, 2.0f),

                lyricEnabled = j.optBoolean("lyricEnabled", d.lyricEnabled),
                lyricScale = j.f("lyricScale", d.lyricScale).coerceIn(0.5f, 1.6f),
                lyricOffsetY = j.f("lyricOffsetY", d.lyricOffsetY).coerceIn(-2.8f, 1.2f),
                lyricOffsetZ = j.f("lyricOffsetZ", d.lyricOffsetZ).coerceIn(-0.5f, 2.8f),
                lyricOpacity = j.f("lyricOpacity", d.lyricOpacity).coerceIn(0.1f, 1.0f),
                lyricVerticalFloat = j.optBoolean("lyricVerticalFloat", d.lyricVerticalFloat),
                lyricStarRiver = j.optBoolean("lyricStarRiver", d.lyricStarRiver),
                lyricRiverOpacity = j.f("lyricRiverOpacity", d.lyricRiverOpacity).coerceIn(0.0f, 1.0f),

                hudGradientOpacity = j.f("hudGradientOpacity", d.hudGradientOpacity).coerceIn(0.0f, 1.0f),
                showPresetBar = j.optBoolean("showPresetBar", d.showPresetBar),

                shelfHeightFraction = j.f("shelfHeightFraction", d.shelfHeightFraction).coerceIn(0.45f, 0.95f),
                shelfBgOpacity = j.f("shelfBgOpacity", d.shelfBgOpacity).coerceIn(0.40f, 0.98f),
                shelfRowGapDp = j.f("shelfRowGapDp", d.shelfRowGapDp).coerceIn(4f, 18f),
                shelfShowCounts = j.optBoolean("shelfShowCounts", d.shelfShowCounts),
                shelfShowAlbumName = j.optBoolean("shelfShowAlbumName", d.shelfShowAlbumName)
            )
        }.getOrDefault(FxSettings())
    }

    fun save(context: Context, fx: FxSettings) {
        val j = JSONObject().apply {
            put("intensity", fx.intensity.toDouble())
            put("depth", fx.depth.toDouble())
            put("pointScale", fx.pointScale.toDouble())
            put("speed", fx.speed.toDouble())
            put("twist", fx.twist.toDouble())
            put("colorBoost", fx.colorBoost.toDouble())
            put("scatter", fx.scatter.toDouble())
            put("alpha", fx.alpha.toDouble())
            put("bloomEnabled", fx.bloomEnabled)
            put("bloomStrength", fx.bloomStrength.toDouble())

            put("cinemaEnabled", fx.cinemaEnabled)
            put("cinemaShake", fx.cinemaShake.toDouble())
            put("backgroundStarRiver", fx.backgroundStarRiver)
            put("starRiverOpacity", fx.starRiverOpacity.toDouble())
            put("vinylSpinSpeed", fx.vinylSpinSpeed.toDouble())
            put("rippleStrength", fx.rippleStrength.toDouble())
            put("linkParticleToVolume", fx.linkParticleToVolume)
            put("fixedParticleMultiplier", fx.fixedParticleMultiplier.toDouble())

            put("lyricEnabled", fx.lyricEnabled)
            put("lyricScale", fx.lyricScale.toDouble())
            put("lyricOffsetY", fx.lyricOffsetY.toDouble())
            put("lyricOffsetZ", fx.lyricOffsetZ.toDouble())
            put("lyricOpacity", fx.lyricOpacity.toDouble())
            put("lyricVerticalFloat", fx.lyricVerticalFloat)
            put("lyricStarRiver", fx.lyricStarRiver)
            put("lyricRiverOpacity", fx.lyricRiverOpacity.toDouble())

            put("hudGradientOpacity", fx.hudGradientOpacity.toDouble())
            put("showPresetBar", fx.showPresetBar)

            put("shelfHeightFraction", fx.shelfHeightFraction.toDouble())
            put("shelfBgOpacity", fx.shelfBgOpacity.toDouble())
            put("shelfRowGapDp", fx.shelfRowGapDp.toDouble())
            put("shelfShowCounts", fx.shelfShowCounts)
            put("shelfShowAlbumName", fx.shelfShowAlbumName)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_JSON, j.toString())
            .apply()
    }

    private fun JSONObject.f(key: String, fallback: Float): Float {
        val v = optDouble(key, fallback.toDouble())
        return if (v.isFinite()) v.toFloat() else fallback
    }
}
