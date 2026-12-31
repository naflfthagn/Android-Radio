package com.mineradio.mobile.net

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.math.BigInteger
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random

object NeteaseCrypto {
    private const val PRESET_KEY = "0CoJUm6Qyw8W8jud"
    private const val IV = "0102030405060708"
    private const val EAPI_KEY = "e82ckenh8dichen8"
    private const val BASE62 = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"

    // RSA 1024-bit public key (modulus & exponent extracted from NeteaseCloudMusicApi PUBLIC KEY)
    private const val RSA_EXPONENT_HEX = "10001"
    private const val RSA_MODULUS_HEX =
        "e0b509f6259df8642dbc35662901477df22677ec152b5ff68ace615bb7b72515" +
        "2b3ab17a876aea8a5aa76d2e417629ec4ee341f56135fccf695280104e0312ec" +
        "bda92557c93870114af6c9d05c4f7f0c3685b7a46bee255932575cce10b424d8" +
        "13cfe4875d3e82047b97ddef52741d546b8e289dc6935b3ece0462db0a22b8e7"

    data class WeapiResult(val params: String, val encSecKey: String)

    fun md5(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun randomHex(length: Int): String {
        val chars = "0123456789abcdef"
        return buildString(length) {
            repeat(length) { append(chars[Random.nextInt(chars.length)]) }
        }
    }

    private fun randomSecretKey16(): String = buildString(16) {
        repeat(16) { append(BASE62[Random.nextInt(BASE62.length)]) }
    }

    private fun aesCbcBase64(plain: ByteArray, key: String): String {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES"),
            IvParameterSpec(IV.toByteArray(Charsets.UTF_8))
        )
        val encrypted = cipher.doFinal(plain)
        return Base64.encodeToString(encrypted, Base64.NO_WRAP)
    }

    private fun aesEcbHexUpper(plain: ByteArray, key: String): String {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES")
        )
        val encrypted = cipher.doFinal(plain)
        return encrypted.joinToString("") { "%02X".format(it) }
    }

    /**
     * Exact equivalent of NeteaseCloudMusicApi rsaEncrypt(str, publicKey) with 'NONE' padding.
     */
    private fun rsaEncryptRaw(text: String): String {
        val reversed = text.reversed().toByteArray(Charsets.UTF_8)
        val n = BigInteger(RSA_MODULUS_HEX, 16)
        val e = BigInteger(RSA_EXPONENT_HEX, 16)
        val m = BigInteger(1, reversed)
        val c = m.modPow(e, n)
        val hex = c.toString(16)
        return if (hex.length >= 256) hex else "0".repeat(256 - hex.length) + hex
    }

    fun weapi(jsonText: String): WeapiResult {
        val secretKey = randomSecretKey16()
        val firstPass = aesCbcBase64(jsonText.toByteArray(Charsets.UTF_8), PRESET_KEY)
        val secondPass = aesCbcBase64(firstPass.toByteArray(Charsets.UTF_8), secretKey)
        val encSecKey = rsaEncryptRaw(secretKey)
        return WeapiResult(params = secondPass, encSecKey = encSecKey)
    }

    fun eapi(apiPath: String, jsonText: String): String {
        val message = "nobody${apiPath}use${jsonText}md5forencrypt"
        val digest = md5(message)
        val payload = "$apiPath-36cd479b6b5-$jsonText-36cd479b6b5-$digest"
        return aesEcbHexUpper(payload.toByteArray(Charsets.UTF_8), EAPI_KEY)
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? = runCatching {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to 1
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val rowOffset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[rowOffset + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
            }
        }
        Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        }
    }.getOrNull()
}
