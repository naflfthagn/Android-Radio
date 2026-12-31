package com.mineradio.mobile.gl

import android.graphics.Bitmap
import android.graphics.Color
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import com.mineradio.mobile.model.AudioFeatures
import com.mineradio.mobile.model.FxSettings
import com.mineradio.mobile.model.VisualPreset
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class MineradioRenderer : GLSurfaceView.Renderer {

    private data class Ripple(var x: Float = 0f, var y: Float = 0f, var age: Float = -10f, var str: Float = 0f)

    private class ParticleUniforms(program: Int, isBloom: Boolean) {
        val mvp = GLES30.glGetUniformLocation(program, "uMVP")
        val mv = GLES30.glGetUniformLocation(program, "uMV")
        val time = GLES30.glGetUniformLocation(program, "uTime")
        val bass = GLES30.glGetUniformLocation(program, "uBass")
        val mid = GLES30.glGetUniformLocation(program, "uMid")
        val treble = GLES30.glGetUniformLocation(program, "uTreble")
        val beat = GLES30.glGetUniformLocation(program, "uBeat")
        val energy = GLES30.glGetUniformLocation(program, "uEnergy")
        val burstAmt = GLES30.glGetUniformLocation(program, "uBurstAmt")
        val preset = GLES30.glGetUniformLocation(program, "uPreset")
        val intensity = GLES30.glGetUniformLocation(program, "uIntensity")
        val depth = GLES30.glGetUniformLocation(program, "uDepth")
        val pointScale = GLES30.glGetUniformLocation(program, "uPointScale")
        val speed = GLES30.glGetUniformLocation(program, "uSpeed")
        val twist = GLES30.glGetUniformLocation(program, "uTwist")
        val vinylSpin = GLES30.glGetUniformLocation(program, "uVinylSpin")
        val colorBoost = GLES30.glGetUniformLocation(program, "uColorBoost")
        val scatter = GLES30.glGetUniformLocation(program, "uScatter")
        val hasCover = GLES30.glGetUniformLocation(program, "uHasCover")
        val pixel = GLES30.glGetUniformLocation(program, "uPixel")
        val colorMixT = GLES30.glGetUniformLocation(program, "uColorMixT")
        val alpha = GLES30.glGetUniformLocation(program, "uAlpha")
        val bloomSize = GLES30.glGetUniformLocation(program, "uBloomSize")
        val bloomStrength = if (isBloom) GLES30.glGetUniformLocation(program, "uBloomStrength") else -1
        val rippleCount = GLES30.glGetUniformLocation(program, "uRippleCount")
        val ripples = GLES30.glGetUniformLocation(program, "uRipples")
        val coverTex = GLES30.glGetUniformLocation(program, "uCoverTex")
        val prevCoverTex = GLES30.glGetUniformLocation(program, "uPrevCoverTex")
        val edgeTex = GLES30.glGetUniformLocation(program, "uEdgeTex")
        val dotTex = GLES30.glGetUniformLocation(program, "uDotTex")
    }

    private class StarRiverUniforms(program: Int) {
        val mvp = GLES30.glGetUniformLocation(program, "uMVP")
        val mv = GLES30.glGetUniformLocation(program, "uMV")
        val time = GLES30.glGetUniformLocation(program, "uTime")
        val bass = GLES30.glGetUniformLocation(program, "uBass")
        val treble = GLES30.glGetUniformLocation(program, "uTreble")
        val beat = GLES30.glGetUniformLocation(program, "uBeat")
        val energy = GLES30.glGetUniformLocation(program, "uEnergy")
        val pixel = GLES30.glGetUniformLocation(program, "uPixel")
        val pointScale = GLES30.glGetUniformLocation(program, "uPointScale")
        val alpha = GLES30.glGetUniformLocation(program, "uAlpha")
        val tintColor = GLES30.glGetUniformLocation(program, "uTintColor")
        val dotTex = GLES30.glGetUniformLocation(program, "uDotTex")
    }

    private class LyricRiverUniforms(program: Int) {
        val mvp = GLES30.glGetUniformLocation(program, "uMVP")
        val mv = GLES30.glGetUniformLocation(program, "uMV")
        val time = GLES30.glGetUniformLocation(program, "uTime")
        val pixel = GLES30.glGetUniformLocation(program, "uPixel")
        val bass = GLES30.glGetUniformLocation(program, "uBass")
        val beat = GLES30.glGetUniformLocation(program, "uBeat")
        val width = GLES30.glGetUniformLocation(program, "uWidth")
        val height = GLES30.glGetUniformLocation(program, "uHeight")
        val opacity = GLES30.glGetUniformLocation(program, "uOpacity")
        val colorA = GLES30.glGetUniformLocation(program, "uColorA")
        val colorB = GLES30.glGetUniformLocation(program, "uColorB")
        val map = GLES30.glGetUniformLocation(program, "uMap")
    }

    private class LyricUniforms(program: Int) {
        val mvp = GLES30.glGetUniformLocation(program, "uMVP")
        val time = GLES30.glGetUniformLocation(program, "uTime")
        val progress = GLES30.glGetUniformLocation(program, "uProgress")
        val opacity = GLES30.glGetUniformLocation(program, "uOpacity")
        val activeMix = GLES30.glGetUniformLocation(program, "uActiveMix")
        val beat = GLES30.glGetUniformLocation(program, "uBeat")
        val baseColor = GLES30.glGetUniformLocation(program, "uBaseColor")
        val hiColor = GLES30.glGetUniformLocation(program, "uHiColor")
        val glowColor = GLES30.glGetUniformLocation(program, "uGlowColor")
        val map = GLES30.glGetUniformLocation(program, "uMap")
    }

    // Programs & cached uniform locations (zero per-frame glGetUniformLocation JNI calls)
    private var particleProgram = 0
    private var bloomProgram = 0
    private var starRiverProgram = 0
    private var lyricProgram = 0
    private var lyricRiverProgram = 0

    private lateinit var particleU: ParticleUniforms
    private lateinit var bloomU: ParticleUniforms
    private lateinit var starRiverU: StarRiverUniforms
    private lateinit var lyricRiverU: LyricRiverUniforms
    private lateinit var lyricU: LyricUniforms

    // Static GPU VBOs (zero per-frame CPU->GPU vertex copy on Adreno GPUs)
    private var particleCount = 0
    private var particlePosVbo = 0
    private var particleUvVbo = 0
    private var particleRandVbo = 0

    private val starRiverCount = 1400
    private var starSeedVbo = 0
    private var starLaneVbo = 0
    private var starDepthVbo = 0

    private val lyricRiverCount = 420
    private var lyricRiverSeedVbo = 0
    private var lyricRiverLaneVbo = 0
    private var lyricRiverDepthVbo = 0

    private var lyricQuadPosVbo = 0
    private var lyricQuadUvVbo = 0

    // Textures
    private var dotTexId = 0
    private var coverTexId = 0
    private var prevCoverTexId = 0
    private var edgeTexId = 0
    private var lyricTexId = 0
    private var hasCover = 0f
    private var hasLyricTex = false
    private var colorMixT = 1f
    private var lyricAspect = 7.2f

    // CPU-side copies to restore textures if EGL context is ever recreated
    private var currentCoverBitmap: Bitmap? = null
    private var previousCoverBitmap: Bitmap? = null
    private var currentEdgeBitmap: Bitmap? = null
    private var currentLyricBitmap: Bitmap? = null

    // Matrices
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val lyricModelMatrix = FloatArray(16)
    private val lyricMvMatrix = FloatArray(16)
    private val lyricMvpMatrix = FloatArray(16)

    // Dynamic state (thread-safe updates from UI/Audio threads)
    @Volatile var audioFeatures = AudioFeatures()
    @Volatile var fxSettings = FxSettings()
    @Volatile var currentPreset = VisualPreset.SILK
    @Volatile var isPlaying = false
    @Volatile var lyricProgress = 0f

    private var smoothBass = 0f
    private var smoothMid = 0f
    private var smoothTreble = 0f
    private var smoothBeat = 0f
    private var smoothEnergy = 0f
    private var timeSec = 0f
    private var vinylSpin = 0f
    private var lastFrameMs = 0L
    private var pixelRatio = 1.18f

    // Camera orbit (touch controlled)
    @Volatile private var targetTheta = 0f
    @Volatile private var targetPhi = 0f
    @Volatile private var targetRadius = 6.2f
    private var orbitTheta = 0f
    private var orbitPhi = 0f
    private var orbitRadius = 6.2f

    // Ripples
    private val ripples = Array(12) { Ripple() }
    private val rippleUniformArray = FloatArray(12 * 4)
    private var rippleCursor = 0

    // Pending texture tasks on GL thread
    private val glTasks = ConcurrentLinkedQueue<() -> Unit>()

    fun enqueueCoverBitmap(bitmap: Bitmap) {
        glTasks.add {
            if (bitmap.isRecycled) return@add
            val outgoingEdge = currentEdgeBitmap
            val outgoingPrevious = previousCoverBitmap
            val outgoingCurrent = currentCoverBitmap
            val nextEdge = CoverTextureHelper.buildEdgeBitmap(bitmap, 128)

            val tmp = prevCoverTexId
            prevCoverTexId = coverTexId
            coverTexId = tmp
            CoverTextureHelper.uploadBitmap(coverTexId, bitmap)
            CoverTextureHelper.uploadBitmap(edgeTexId, nextEdge)

            previousCoverBitmap = outgoingCurrent
            currentCoverBitmap = bitmap
            currentEdgeBitmap = nextEdge
            if (outgoingPrevious != null && outgoingPrevious !== outgoingCurrent &&
                outgoingPrevious !== bitmap && !outgoingPrevious.isRecycled
            ) {
                outgoingPrevious.recycle()
            }
            if (outgoingEdge != null && outgoingEdge !== nextEdge && !outgoingEdge.isRecycled) {
                outgoingEdge.recycle()
            }
            hasCover = 1f
            colorMixT = 0f
        }
    }

    fun enqueueLyric(text: String, translation: String) {
        glTasks.add {
            if (text.isBlank()) {
                hasLyricTex = false
                currentLyricBitmap?.takeUnless { it.isRecycled }?.recycle()
                currentLyricBitmap = null
                return@add
            }
            val bmp = LyricTextureHelper.renderLyricBitmap(text, translation)
            lyricAspect = bmp.width.toFloat() / bmp.height.toFloat()
            CoverTextureHelper.uploadBitmap(lyricTexId, bmp)
            val outgoingLyric = currentLyricBitmap
            currentLyricBitmap = bmp
            if (outgoingLyric != null && outgoingLyric !== bmp && !outgoingLyric.isRecycled) {
                outgoingLyric.recycle()
            }
            hasLyricTex = true
        }
    }

    fun addOrbitDelta(dTheta: Float, dPhi: Float) {
        targetTheta += dTheta
        targetPhi = (targetPhi + dPhi).coerceIn(-1.1f, 1.1f)
    }

    fun addZoomDelta(scaleFactor: Float) {
        targetRadius = (targetRadius / scaleFactor).coerceIn(3.2f, 11.5f)
    }

    fun resetCamera() {
        targetTheta = 0f
        targetPhi = 0f
        targetRadius = 6.2f
    }

    fun triggerRipple(worldX: Float, worldY: Float, strength: Float = 0.85f) {
        glTasks.add {
            val r = ripples[rippleCursor % ripples.size]
            r.x = worldX.coerceIn(-2.5f, 2.5f)
            r.y = worldY.coerceIn(-2.5f, 2.5f)
            r.age = 0f
            r.str = strength.coerceIn(0.2f, 1.4f)
            rippleCursor++
        }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.02f, 0.03f, 0.06f, 1f)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)

        particleProgram = Shaders.compileProgram(Shaders.COVER_PARTICLE_VS, Shaders.COVER_PARTICLE_FS)
        bloomProgram = Shaders.compileProgram(Shaders.COVER_PARTICLE_VS, Shaders.COVER_BLOOM_FS)
        starRiverProgram = Shaders.compileProgram(Shaders.STAR_RIVER_VS, Shaders.STAR_RIVER_FS)
        lyricProgram = Shaders.compileProgram(Shaders.LYRIC_QUAD_VS, Shaders.LYRIC_QUAD_FS)
        lyricRiverProgram = Shaders.compileProgram(Shaders.LYRIC_RIVER_VS, Shaders.LYRIC_RIVER_FS)

        particleU = ParticleUniforms(particleProgram, isBloom = false)
        bloomU = ParticleUniforms(bloomProgram, isBloom = true)
        starRiverU = StarRiverUniforms(starRiverProgram)
        lyricRiverU = LyricRiverUniforms(lyricRiverProgram)
        lyricU = LyricUniforms(lyricProgram)

        dotTexId = CoverTextureHelper.createDotTexture()
        coverTexId = CoverTextureHelper.createTexture().also {
            CoverTextureHelper.uploadSolidColor(it, Color.rgb(28, 28, 44))
        }
        prevCoverTexId = CoverTextureHelper.createTexture().also {
            CoverTextureHelper.uploadSolidColor(it, Color.rgb(28, 28, 44))
        }
        edgeTexId = CoverTextureHelper.createTexture().also {
            CoverTextureHelper.uploadSolidColor(it, Color.argb(128, 128, 0, 128))
        }
        lyricTexId = CoverTextureHelper.createTexture()
        hasCover = 0f
        hasLyricTex = false
        colorMixT = 1f

        buildCoverGeometry(grid = 109) // ~11,881 particles, stored directly in GPU VBOs
        buildStarRiverGeometry()
        buildLyricGeometry()
        restoreCachedTextures()

        lastFrameMs = SystemClock.elapsedRealtime()
    }

    private fun restoreCachedTextures() {
        val cover = currentCoverBitmap?.takeUnless { it.isRecycled }
        if (cover == null) {
            hasCover = 0f
            colorMixT = 1f
        } else {
            CoverTextureHelper.uploadBitmap(coverTexId, cover)
            val previous = previousCoverBitmap?.takeUnless { it.isRecycled }
            if (previous == null) {
                colorMixT = 1f
            } else {
                CoverTextureHelper.uploadBitmap(prevCoverTexId, previous)
            }
            val edge = currentEdgeBitmap?.takeUnless { it.isRecycled }
                ?: CoverTextureHelper.buildEdgeBitmap(cover, 128).also { currentEdgeBitmap = it }
            CoverTextureHelper.uploadBitmap(edgeTexId, edge)
            hasCover = 1f
        }
        val lyric = currentLyricBitmap?.takeUnless { it.isRecycled }
        if (lyric == null) {
            hasLyricTex = false
        } else {
            CoverTextureHelper.uploadBitmap(lyricTexId, lyric)
            lyricAspect = lyric.width.toFloat() / lyric.height.toFloat()
            hasLyricTex = true
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / max(1, height).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 46f, aspect, 0.1f, 100f)
        // Cap point-size scaling for 1080x2400 OLED @ 120Hz (Adreno 642L fillrate budget)
        pixelRatio = (min(width, height) / 760f).coerceIn(0.85f, 1.30f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = SystemClock.elapsedRealtime()
        val dt = ((now - lastFrameMs) / 1000f).coerceIn(0.001f, 0.05f)
        lastFrameMs = now
        timeSec += dt

        while (true) {
            val task = glTasks.poll() ?: break
            task()
        }

        val fx = fxSettings
        val k = min(1f, dt * 11f)
        if (fx.linkParticleToVolume) {
            val f = audioFeatures
            smoothBass += (f.bass - smoothBass) * k
            smoothMid += (f.mid - smoothMid) * k
            smoothTreble += (f.treble - smoothTreble) * k
            smoothBeat += (f.beat - smoothBeat) * min(1f, dt * 16f)
            smoothEnergy += (f.energy - smoothEnergy) * k
        } else {
            val m = fx.fixedParticleMultiplier.coerceIn(0f, 2f)
            smoothBass += (m * 0.55f - smoothBass) * k
            smoothMid += (m * 0.50f - smoothMid) * k
            smoothTreble += (m * 0.40f - smoothTreble) * k
            smoothBeat += (m * 0.25f - smoothBeat) * k
            smoothEnergy += (m * 0.55f - smoothEnergy) * k
        }

        if (isPlaying) vinylSpin += dt * fx.vinylSpinSpeed
        if (colorMixT < 1f) colorMixT = min(1f, colorMixT + dt * 1.15f)

        var activeRipples = 0
        for (i in ripples.indices) {
            val r = ripples[i]
            if (r.age >= 0f && r.age <= 2.1f) {
                r.age += dt
                val base = activeRipples * 4
                rippleUniformArray[base] = r.x
                rippleUniformArray[base + 1] = r.y
                rippleUniformArray[base + 2] = r.age
                rippleUniformArray[base + 3] = r.str
                activeRipples++
            }
        }

        // Faster orbit easing (11f vs 6f) for noticeably lower touch drag latency
        val camEase = min(1f, dt * 11f)
        orbitTheta += (targetTheta - orbitTheta) * camEase
        orbitPhi += (targetPhi - orbitPhi) * camEase
        orbitRadius += (targetRadius - orbitRadius) * camEase

        val shakeAmp = if (fx.cinemaEnabled) fx.cinemaShake else 0f
        val cinemaYaw = sin(timeSec * 0.16f) * 0.18f * shakeAmp
        val cinemaPitch = cos(timeSec * 0.12f) * 0.10f * shakeAmp
        val totalTheta = orbitTheta + cinemaYaw
        val totalPhi = (orbitPhi + cinemaPitch).coerceIn(-1.2f, 1.2f)
        val r = orbitRadius - smoothBeat * (0.10f + 0.14f * shakeAmp)

        val camX = r * cos(totalPhi) * sin(totalTheta)
        val camY = r * sin(totalPhi)
        val camZ = r * cos(totalPhi) * cos(totalTheta)

        Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, 0f, 0f, 0f, 0f, 1f, 0f)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.multiplyMM(mvMatrix, 0, viewMatrix, 0, modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, projMatrix, 0, mvMatrix, 0)

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

        if (fx.backgroundStarRiver && fx.starRiverOpacity > 0.005f) {
            drawStarRiver(fx)
        }
        if (fx.bloomEnabled && fx.bloomStrength > 0.005f) {
            drawCoverParticles(bloomProgram, bloomU, activeRipples, isBloom = true, fx = fx)
        }
        drawCoverParticles(particleProgram, particleU, activeRipples, isBloom = false, fx = fx)
        if (hasLyricTex && fx.lyricEnabled) {
            drawLyricStage(fx)
        }
    }

    private fun drawStarRiver(fx: FxSettings) {
        val u = starRiverU
        GLES30.glUseProgram(starRiverProgram)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glUniformMatrix4fv(u.mvp, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(u.mv, 1, false, mvMatrix, 0)
        GLES30.glUniform1f(u.time, timeSec)
        GLES30.glUniform1f(u.bass, smoothBass)
        GLES30.glUniform1f(u.treble, smoothTreble)
        GLES30.glUniform1f(u.beat, smoothBeat)
        GLES30.glUniform1f(u.energy, smoothEnergy)
        GLES30.glUniform1f(u.pixel, pixelRatio)
        GLES30.glUniform1f(u.pointScale, (fx.pointScale / 1.15f).coerceIn(0.6f, 1.8f))
        val starAlpha = if (currentPreset == VisualPreset.STAR_RIVER) 0f else fx.starRiverOpacity
        GLES30.glUniform1f(u.alpha, starAlpha)
        GLES30.glUniform3f(u.tintColor, 0.56f, 0.72f, 0.96f)
        bindTex(0, dotTexId, u.dotTex)

        bindVboAttrib(0, 1, starSeedVbo)
        bindVboAttrib(1, 1, starLaneVbo)
        bindVboAttrib(2, 1, starDepthVbo)
        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, starRiverCount)
        disableAttribs(0, 1, 2)
    }

    private fun drawCoverParticles(
        program: Int,
        u: ParticleUniforms,
        activeRipples: Int,
        isBloom: Boolean,
        fx: FxSettings
    ) {
        GLES30.glUseProgram(program)
        if (isBloom) {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        } else {
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        }

        GLES30.glUniformMatrix4fv(u.mvp, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(u.mv, 1, false, mvMatrix, 0)
        GLES30.glUniform1f(u.time, timeSec)
        GLES30.glUniform1f(u.bass, smoothBass)
        GLES30.glUniform1f(u.mid, smoothMid)
        GLES30.glUniform1f(u.treble, smoothTreble)
        GLES30.glUniform1f(u.beat, smoothBeat)
        GLES30.glUniform1f(u.energy, smoothEnergy)
        GLES30.glUniform1f(u.burstAmt, 0f)
        GLES30.glUniform1f(u.preset, currentPreset.shaderIndex.toFloat())
        GLES30.glUniform1f(u.intensity, fx.intensity)
        GLES30.glUniform1f(u.depth, fx.depth)
        GLES30.glUniform1f(u.pointScale, fx.pointScale)
        GLES30.glUniform1f(u.speed, fx.speed)
        GLES30.glUniform1f(u.twist, fx.twist)
        GLES30.glUniform1f(u.vinylSpin, vinylSpin)
        GLES30.glUniform1f(u.colorBoost, fx.colorBoost)
        GLES30.glUniform1f(u.scatter, fx.scatter)
        GLES30.glUniform1f(u.hasCover, hasCover)
        GLES30.glUniform1f(u.pixel, pixelRatio)
        GLES30.glUniform1f(u.colorMixT, colorMixT)
        GLES30.glUniform1f(u.alpha, fx.alpha)
        GLES30.glUniform1f(u.bloomSize, if (isBloom) 2.25f else 1.0f)
        if (isBloom && u.bloomStrength >= 0) {
            GLES30.glUniform1f(u.bloomStrength, fx.bloomStrength)
        }
        GLES30.glUniform1i(u.rippleCount, activeRipples)
        GLES30.glUniform4fv(u.ripples, 12, rippleUniformArray, 0)

        bindTex(0, coverTexId, u.coverTex)
        bindTex(1, prevCoverTexId, u.prevCoverTex)
        bindTex(2, edgeTexId, u.edgeTex)
        bindTex(3, dotTexId, u.dotTex)

        bindVboAttrib(0, 3, particlePosVbo)
        bindVboAttrib(1, 2, particleUvVbo)
        bindVboAttrib(2, 1, particleRandVbo)
        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, particleCount)
        disableAttribs(0, 1, 2)
    }

    private fun drawLyricStage(fx: FxSettings) {
        Matrix.setIdentityM(lyricModelMatrix, 0)
        val floatY = fx.lyricOffsetY + if (fx.lyricVerticalFloat) sin(timeSec * 0.9f) * 0.05f else 0f
        Matrix.translateM(lyricModelMatrix, 0, 0f, floatY, fx.lyricOffsetZ)
        Matrix.multiplyMM(lyricMvMatrix, 0, viewMatrix, 0, lyricModelMatrix, 0)
        Matrix.multiplyMM(lyricMvpMatrix, 0, projMatrix, 0, lyricMvMatrix, 0)

        if (fx.lyricStarRiver && fx.lyricRiverOpacity > 0.005f) {
            val ru = lyricRiverU
            GLES30.glUseProgram(lyricRiverProgram)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
            GLES30.glUniformMatrix4fv(ru.mvp, 1, false, lyricMvpMatrix, 0)
            GLES30.glUniformMatrix4fv(ru.mv, 1, false, lyricMvMatrix, 0)
            GLES30.glUniform1f(ru.time, timeSec)
            GLES30.glUniform1f(ru.pixel, pixelRatio)
            GLES30.glUniform1f(ru.bass, smoothBass)
            GLES30.glUniform1f(ru.beat, smoothBeat)
            GLES30.glUniform1f(ru.width, 3.8f * fx.lyricScale)
            GLES30.glUniform1f(ru.height, 0.56f * fx.lyricScale)
            GLES30.glUniform1f(ru.opacity, fx.lyricRiverOpacity)
            GLES30.glUniform3f(ru.colorA, 0.56f, 0.95f, 0.88f)
            GLES30.glUniform3f(ru.colorB, 1.0f, 0.94f, 0.78f)
            bindTex(0, dotTexId, ru.map)
            bindVboAttrib(0, 1, lyricRiverSeedVbo)
            bindVboAttrib(1, 1, lyricRiverLaneVbo)
            bindVboAttrib(2, 1, lyricRiverDepthVbo)
            GLES30.glDrawArrays(GLES30.GL_POINTS, 0, lyricRiverCount)
            disableAttribs(0, 1, 2)
        }

        val quadH = 0.62f * fx.lyricScale
        val quadW = (quadH * lyricAspect).coerceIn(1.2f, 6.2f)
        Matrix.scaleM(lyricModelMatrix, 0, quadW / 2f, quadH / 2f, 1f)
        Matrix.multiplyMM(lyricMvMatrix, 0, viewMatrix, 0, lyricModelMatrix, 0)
        Matrix.multiplyMM(lyricMvpMatrix, 0, projMatrix, 0, lyricMvMatrix, 0)

        val lu = lyricU
        GLES30.glUseProgram(lyricProgram)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glUniformMatrix4fv(lu.mvp, 1, false, lyricMvpMatrix, 0)
        GLES30.glUniform1f(lu.time, timeSec)
        GLES30.glUniform1f(lu.progress, lyricProgress)
        GLES30.glUniform1f(lu.opacity, fx.lyricOpacity)
        GLES30.glUniform1f(lu.activeMix, 1f)
        GLES30.glUniform1f(lu.beat, smoothBeat)
        GLES30.glUniform3f(lu.baseColor, 0.80f, 0.93f, 1.0f)
        GLES30.glUniform3f(lu.hiColor, 1.0f, 0.94f, 0.72f)
        GLES30.glUniform3f(lu.glowColor, 0.60f, 1.0f, 0.88f)
        bindTex(0, lyricTexId, lu.map)
        bindVboAttrib(0, 3, lyricQuadPosVbo)
        bindVboAttrib(1, 2, lyricQuadUvVbo)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        disableAttribs(0, 1)
    }

    private fun buildCoverGeometry(grid: Int) {
        val planeSize = 4.6f
        val count = grid * grid
        val pos = FloatArray(count * 3)
        val uvs = FloatArray(count * 2)
        val rands = FloatArray(count)
        val step = 1f / grid
        val rng = Random(42)
        for (i in 0 until count) {
            val gx = i % grid
            val gy = i / grid
            val px = gx.toFloat() / (grid - 1)
            val py = gy.toFloat() / (grid - 1)
            pos[i * 3] = (px - 0.5f) * planeSize
            pos[i * 3 + 1] = (py - 0.5f) * planeSize
            pos[i * 3 + 2] = 0f
            uvs[i * 2] = (gx + 0.5f) * step
            uvs[i * 2 + 1] = 1f - (gy + 0.5f) * step
            rands[i] = rng.nextFloat()
        }
        particleCount = count
        particlePosVbo = uploadStaticVbo(pos)
        particleUvVbo = uploadStaticVbo(uvs)
        particleRandVbo = uploadStaticVbo(rands)
    }

    private fun buildStarRiverGeometry() {
        val rng = Random(1337)
        starSeedVbo = uploadStaticVbo(FloatArray(starRiverCount) { rng.nextFloat() * 1000f + it * 0.37f })
        starLaneVbo = uploadStaticVbo(FloatArray(starRiverCount) { rng.nextFloat() })
        starDepthVbo = uploadStaticVbo(FloatArray(starRiverCount) { rng.nextFloat() })
    }

    private fun buildLyricGeometry() {
        val rng = Random(99)
        lyricRiverSeedVbo = uploadStaticVbo(FloatArray(lyricRiverCount) { rng.nextFloat() * 1000f })
        lyricRiverLaneVbo = uploadStaticVbo(FloatArray(lyricRiverCount) { rng.nextFloat() })
        lyricRiverDepthVbo = uploadStaticVbo(FloatArray(lyricRiverCount) { rng.nextFloat() })

        lyricQuadPosVbo = uploadStaticVbo(
            floatArrayOf(
                -1f, -1f, 0f,
                1f, -1f, 0f,
                -1f, 1f, 0f,
                1f, 1f, 0f
            )
        )
        lyricQuadUvVbo = uploadStaticVbo(
            floatArrayOf(
                0f, 1f,
                1f, 1f,
                0f, 0f,
                1f, 0f
            )
        )
    }

    private fun uploadStaticVbo(data: FloatArray): Int {
        val buf = toFloatBuffer(data)
        val ids = IntArray(1)
        GLES30.glGenBuffers(1, ids, 0)
        val vbo = ids[0]
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.size * 4, buf, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        return vbo
    }

    private fun bindTex(unit: Int, texId: Int, location: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glUniform1i(location, unit)
    }

    private fun bindVboAttrib(index: Int, size: Int, vbo: Int) {
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glEnableVertexAttribArray(index)
        GLES30.glVertexAttribPointer(index, size, GLES30.GL_FLOAT, false, 0, 0)
    }

    private fun disableAttribs(vararg indices: Int) {
        indices.forEach { GLES30.glDisableVertexAttribArray(it) }
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    private fun toFloatBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(data)
            .apply { position(0) }
}
