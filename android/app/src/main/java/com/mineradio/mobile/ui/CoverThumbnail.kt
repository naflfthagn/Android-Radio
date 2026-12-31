package com.mineradio.mobile.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

private object CoverThumbnailLoader {
    private val cache = object : LruCache<String, Bitmap>(80) {}
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    fun thumbnailUrl(raw: String, sizePx: Int = 120): String {
        val url = raw.trim().replace("http://", "https://")
        if (url.isEmpty()) return ""
        return if (url.contains("music.126.net") && !url.contains("param=")) {
            val sep = if (url.contains("?")) "&" else "?"
            "$url${sep}param=${sizePx}y${sizePx}"
        } else {
            url
        }
    }

    fun getCached(url: String): Bitmap? = cache.get(url)

    suspend fun load(rawUrl: String): Bitmap? {
        val url = thumbnailUrl(rawUrl)
        if (url.isEmpty()) return null
        cache.get(url)?.let { if (!it.isRecycled) return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder().url(url).build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    resp.body?.byteStream()?.use { stream ->
                        val opts = BitmapFactory.Options().apply {
                            inPreferredConfig = Bitmap.Config.RGB_565 // Half RAM & faster upload for opaque covers
                        }
                        BitmapFactory.decodeStream(stream, null, opts)
                    }
                }
            }.getOrNull()?.also { bmp ->
                cache.put(url, bmp)
            }
        }
    }
}

@Composable
internal fun CoverThumbnail(
    url: String,
    size: Dp = 40.dp,
    cornerRadius: Dp = 8.dp,
    placeholderBg: Color = Color(0x334066A8),
    placeholderIcon: ImageVector = Icons.Default.MusicNote,
    placeholderTint: Color = Color(0xFF7BE8FF)
) {
    val key = remember(url) { CoverThumbnailLoader.thumbnailUrl(url) }
    var imageBitmap by remember(key) {
        mutableStateOf<ImageBitmap?>(CoverThumbnailLoader.getCached(key)?.asImageBitmap())
    }

    LaunchedEffect(key) {
        if (key.isEmpty() || imageBitmap != null) return@LaunchedEffect
        CoverThumbnailLoader.load(key)?.let { bmp ->
            imageBitmap = bmp.asImageBitmap()
        }
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(placeholderBg),
        contentAlignment = Alignment.Center
    ) {
        val bmp = imageBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = placeholderIcon,
                contentDescription = null,
                tint = placeholderTint,
                modifier = Modifier.size(size * 0.5f)
            )
        }
    }
}
