package com.mineradio.mobile.gl

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint

object LyricTextureHelper {

    fun renderLyricBitmap(text: String, translation: String = ""): Bitmap {
        val width = 1024
        val height = if (translation.isNotBlank()) 220 else 140
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)

        val mainPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 54f
        }

        val maxW = width - 80f
        while (mainPaint.measureText(text) > maxW && mainPaint.textSize > 24f) {
            mainPaint.textSize -= 2f
        }

        val mainY = if (translation.isNotBlank()) height * 0.44f else height * 0.62f
        canvas.drawText(text, width / 2f, mainY, mainPaint)

        if (translation.isNotBlank()) {
            val transPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(210, 255, 255, 255)
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                textSize = 32f
            }
            while (transPaint.measureText(translation) > maxW && transPaint.textSize > 18f) {
                transPaint.textSize -= 1.5f
            }
            canvas.drawText(translation, width / 2f, height * 0.78f, transPaint)
        }
        return bmp
    }
}
