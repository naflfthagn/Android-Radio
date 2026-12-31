package com.mineradio.mobile.gl

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RadialGradient
import android.graphics.Shader
import android.opengl.GLES30
import android.opengl.GLUtils
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

object CoverTextureHelper {

    fun createTexture(): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        return ids[0]
    }

    fun uploadBitmap(textureId: Int, bitmap: Bitmap) {
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
    }

    fun uploadSolidColor(textureId: Int, color: Int) {
        val bmp = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        uploadBitmap(textureId, bmp)
        bmp.recycle()
    }

    fun createDotTexture(): Int {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.shader = RadialGradient(
            size / 2f, size / 2f, size / 2f - 1f,
            intArrayOf(
                Color.argb(245, 255, 255, 255),
                Color.argb(200, 255, 255, 255),
                Color.argb(56, 255, 255, 255),
                Color.argb(0, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.42f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
        val id = createTexture()
        uploadBitmap(id, bmp)
        bmp.recycle()
        return id
    }

    /**
     * Generates a compact edge/luminance texture (R=depth approx, G=Sobel edge, B=fg mask, A=lum).
     */
    fun buildEdgeBitmap(source: Bitmap, targetSize: Int = 128): Bitmap {
        val scaled = Bitmap.createScaledBitmap(source, targetSize, targetSize, true)
        val pixels = IntArray(targetSize * targetSize)
        scaled.getPixels(pixels, 0, targetSize, 0, 0, targetSize, targetSize)
        val lum = FloatArray(targetSize * targetSize)
        for (i in pixels.indices) {
            val c = pixels[i]
            lum[i] = (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f
        }
        val out = IntArray(targetSize * targetSize)
        for (y in 0 until targetSize) {
            for (x in 0 until targetSize) {
                val idx = y * targetSize + x
                val xm = (x - 1).coerceAtLeast(0)
                val xp = (x + 1).coerceAtMost(targetSize - 1)
                val ym = (y - 1).coerceAtLeast(0)
                val yp = (y + 1).coerceAtMost(targetSize - 1)
                val gx = -lum[ym * targetSize + xm] + lum[ym * targetSize + xp] -
                    2f * lum[y * targetSize + xm] + 2f * lum[y * targetSize + xp] -
                    lum[yp * targetSize + xm] + lum[yp * targetSize + xp]
                val gy = -lum[ym * targetSize + xm] - 2f * lum[ym * targetSize + x] - lum[ym * targetSize + xp] +
                    lum[yp * targetSize + xm] + 2f * lum[yp * targetSize + x] + lum[yp * targetSize + xp]
                val edge = min(1f, sqrt(gx * gx + gy * gy) * 1.4f)
                val l = lum[idx]
                val depth = (0.5f + (l - 0.5f) * 0.7f).coerceIn(0f, 1f)
                val fg = if (abs(x - targetSize / 2f) < targetSize * 0.36f && abs(y - targetSize / 2f) < targetSize * 0.36f) 220 else 90
                out[idx] = Color.argb(
                    (l * 255f).toInt().coerceIn(0, 255),
                    (depth * 255f).toInt().coerceIn(0, 255),
                    (edge * 255f).toInt().coerceIn(0, 255),
                    fg
                )
            }
        }
        val result = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        result.setPixels(out, 0, targetSize, 0, 0, targetSize, targetSize)
        if (scaled !== source) scaled.recycle()
        return result
    }
}
