package com.mineradio.mobile.ui

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.mineradio.mobile.model.FxSettings
import com.mineradio.mobile.model.TrackItem
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream

/**
 * Hosts the original CmzYa Sonic Workshop (Wallpaper Engine) WebGL visualization
 * from APK assets via an intercepted HTTPS origin so ES modules work cleanly offline.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun SonicWorkshopView(
    modifier: Modifier = Modifier,
    currentTrack: TrackItem?,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    fxSettings: FxSettings,
    spectrumProvider: () -> FloatArray
) {
    val context = LocalContext.current
    var pageReady by remember { mutableStateOf(false) }

    val webView = remember(context) {
        WebView(context).apply {
            setBackgroundColor(AndroidColor.BLACK)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                loadsImagesAutomatically = true
                mediaPlaybackRequiresUserGesture = false
                cacheMode = WebSettings.LOAD_DEFAULT
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            }
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val uri = request?.url ?: return null
                    if (uri.host != ASSET_HOST) return null
                    val relPath = uri.path?.trimStart('/').orEmpty()
                    if (!relPath.startsWith("sonic-workshop/")) return null
                    val mime = when {
                        relPath.endsWith(".html") -> "text/html"
                        relPath.endsWith(".js") -> "application/javascript"
                        relPath.endsWith(".css") -> "text/css"
                        relPath.endsWith(".json") -> "application/json"
                        else -> "application/octet-stream"
                    }
                    return runCatching {
                        val stream = context.assets.open(relPath)
                        WebResourceResponse(mime, "UTF-8", stream)
                    }.getOrElse {
                        WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    pageReady = true
                }
            }
            loadUrl(BRIDGE_URL)
        }
    }

    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }

    // Apply mobile-friendly properties tuned for HONOR 70 (Adreno 642L)
    LaunchedEffect(pageReady, fxSettings.intensity, fxSettings.speed, fxSettings.cinemaEnabled) {
        if (!pageReady) return@LaunchedEffect
        val props = JSONObject().apply {
            put("gridSize", 180) // Tuned for smooth mobile WebGL vs desktop 320
            put("audioIntensity", (fxSettings.intensity * 1.15f).coerceIn(0.3f, 2.2f))
            put("autoRotateEnabled", fxSettings.cinemaEnabled)
            put("autoRotateSpeed", (fxSettings.speed * 7f).coerceIn(1f, 18f))
            put("showPlayerController", false)
            put("showAlbumCover", true)
        }
        webView.evaluateJavascript("window.__mineradioApplyProperties && window.__mineradioApplyProperties($props);", null)
    }

    // Sync track metadata & thumbnail
    LaunchedEffect(pageReady, currentTrack?.id, isPlaying) {
        if (!pageReady) return@LaunchedEffect
        val media = JSONObject().apply {
            put("title", currentTrack?.name.orEmpty())
            put("artist", currentTrack?.artist.orEmpty())
            put("thumbnail", currentTrack?.coverUrl.orEmpty())
            put("isPlaying", isPlaying)
            put("position", positionMs / 1000.0)
            put("duration", durationMs / 1000.0)
        }
        webView.evaluateJavascript("window.__mineradioApplyMedia && window.__mineradioApplyMedia($media);", null)
    }

    // Push audio spectrum at ~30 FPS (lightweight, respects linkParticleToVolume setting)
    LaunchedEffect(pageReady, fxSettings.linkParticleToVolume, fxSettings.fixedParticleMultiplier) {
        if (!pageReady) return@LaunchedEffect
        val arr = DoubleArray(64)
        while (true) {
            if (fxSettings.linkParticleToVolume) {
                val src = spectrumProvider()
                val n = minOf(64, src.size)
                for (i in 0 until n) {
                    arr[i] = (src[i] * 0.65).coerceIn(0.0, 0.95)
                }
            } else {
                val fixed = (fxSettings.fixedParticleMultiplier * 0.24).coerceIn(0.0, 0.65)
                for (i in 0 until 64) {
                    arr[i] = fixed
                }
            }
            val jsonArr = JSONArray()
            for (v in arr) jsonArr.put(v)
            webView.evaluateJavascript("window.__mineradioApplyAudio && window.__mineradioApplyAudio($jsonArr);", null)
            delay(33)
        }
    }

    AndroidView(
        factory = { webView },
        modifier = modifier
    )
}

private const val ASSET_HOST = "sonic.mineradio.local"
private const val BRIDGE_URL = "https://$ASSET_HOST/sonic-workshop/mineradio-bridge.html"
